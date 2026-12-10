"""Bundled/auto-downloaded ADB manager and silent background USB reverse-tunnel daemon."""

from __future__ import annotations

import io
import os
import re
import shutil
import subprocess
import sys
import threading
import time
import zipfile
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, Optional

import requests

CREATE_NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0x08000000)

PLATFORM_TOOLS_URL = "https://dl.google.com/android/repository/platform-tools-latest-windows.zip"
REQUIRED_ADB_FILES = {
    "adb.exe",
    "adbwinapi.dll",
    "adbwinusbapi.dll",
}


@dataclass
class AdbDeviceInfo:
    serial: str
    state: str  # "device", "unauthorized", "offline", etc.
    model: str = ""

    @property
    def display_name(self) -> str:
        return self.model if self.model else self.serial


@dataclass
class UsbTunnelStatus:
    adb_available: bool
    adb_path: Optional[str] = None
    state: str = "no_adb"  # "no_adb", "paused", "no_device", "unauthorized", "connected", "error"
    device_label: str = ""
    serial: str = ""
    port: int = 8080
    detail: str = ""


def get_local_adb_install_dir() -> Path:
    local_app_data = os.environ.get("LOCALAPPDATA") or str(Path.home() / "AppData" / "Local")
    return Path(local_app_data) / "ReaMixCompanion" / "platform-tools"


def resolve_adb_executable() -> Optional[Path]:
    """
    Smart ADB resolution order:
    1. Bundled adb/adb.exe next to app or inside PyInstaller sys._MEIPASS/adb
    2. Auto-installed %LOCALAPPDATA%\\ReaMixCompanion\\platform-tools\\adb.exe
    3. System PATH (shutil.which("adb"))
    """
    candidates: list[Path] = []
    meipass = getattr(sys, "_MEIPASS", None)
    if meipass:
        candidates.append(Path(meipass) / "adb" / "adb.exe")

    if getattr(sys, "frozen", False):
        exe_dir = Path(sys.executable).resolve().parent
        candidates.append(exe_dir / "adb" / "adb.exe")

    here = Path(__file__).resolve().parent.parent
    candidates.append(here / "adb" / "adb.exe")
    candidates.append(get_local_adb_install_dir() / "adb.exe")

    for cand in candidates:
        if cand.is_file():
            return cand

    which_adb = shutil.which("adb")
    if which_adb:
        return Path(which_adb)

    return None


def install_platform_tools_adb(
    progress_callback: Optional[Callable[[int, int, str], None]] = None,
) -> tuple[bool, str, Optional[Path]]:
    """
    Downloads Google's official Windows platform-tools zip and extracts ONLY
    adb.exe, AdbWinApi.dll, and AdbWinUsbApi.dll into %LOCALAPPDATA%\\ReaMixCompanion\\platform-tools\\.
    """
    install_dir = get_local_adb_install_dir()
    install_dir.mkdir(parents=True, exist_ok=True)

    try:
        if progress_callback:
            progress_callback(0, 100, "Connecting to dl.google.com...")

        with requests.get(PLATFORM_TOOLS_URL, stream=True, timeout=30) as resp:
            resp.raise_for_status()
            total = int(resp.headers.get("content-length", 0))
            buf = io.BytesIO()
            downloaded = 0

            for chunk in resp.iter_content(chunk_size=65536):
                if not chunk:
                    continue
                buf.write(chunk)
                downloaded += len(chunk)
                if progress_callback:
                    mb = downloaded / (1024 * 1024)
                    if total > 0:
                        total_mb = total / (1024 * 1024)
                        progress_callback(downloaded, total, f"Downloading ADB tools ({mb:.1f} / {total_mb:.1f} MB)...")
                    else:
                        progress_callback(downloaded, 0, f"Downloading ADB tools ({mb:.1f} MB)...")

        if progress_callback:
            progress_callback(95, 100, "Extracting ADB binaries...")

        buf.seek(0)
        extracted: set[str] = set()
        with zipfile.ZipFile(buf) as zf:
            for member in zf.infolist():
                filename = Path(member.filename).name
                if filename.lower() in REQUIRED_ADB_FILES:
                    target_path = install_dir / filename
                    with zf.open(member) as src, open(target_path, "wb") as dst:
                        shutil.copyfileobj(src, dst)
                    extracted.add(filename.lower())

        adb_exe = install_dir / "adb.exe"
        if not adb_exe.is_file():
            return False, "Downloaded archive did not contain adb.exe.", None

        if progress_callback:
            progress_callback(100, 100, "USB Driver Tools (ADB) installed successfully.")

        return True, f"Installed ADB tools ({len(extracted)} files) to {install_dir}.", adb_exe
    except Exception as exc:
        return False, f"Failed to install ADB tools: {exc}", None


def parse_adb_devices_output(stdout: str) -> list[AdbDeviceInfo]:
    """Parses `adb devices -l` output into structured device objects."""
    devices: list[AdbDeviceInfo] = []
    for raw_line in (stdout or "").splitlines():
        line = raw_line.strip()
        if not line or line.lower().startswith("list of devices") or line.startswith("*"):
            continue
        parts = line.split()
        if len(parts) < 2:
            continue
        serial = parts[0]
        state = parts[1]
        model = ""
        m = re.search(r"\bmodel:([^\s]+)", line)
        if m:
            model = m.group(1).replace("_", " ")
        devices.append(AdbDeviceInfo(serial=serial, state=state, model=model))
    return devices


def run_adb_command(adb_path: Path, args: list[str], timeout: float = 5.0) -> tuple[int, str, str]:
    """Executes an ADB command silently with CREATE_NO_WINDOW."""
    proc = subprocess.run(
        [str(adb_path), *args],
        capture_output=True,
        text=True,
        errors="replace",
        timeout=timeout,
        creationflags=CREATE_NO_WINDOW,
    )
    return proc.returncode, proc.stdout or "", proc.stderr or ""


class UsbTunnelDaemon:
    """
    Silent background daemon checking `adb devices -l` every 2 seconds.
    Automatically runs `adb -s <serial> reverse tcp:<port> tcp:<port>` whenever
    an authorized Android device is connected or the configured port changes.
    """

    def __init__(
        self,
        port: int = 8080,
        auto_enable: bool = True,
        on_status_changed: Optional[Callable[[UsbTunnelStatus], None]] = None,
    ) -> None:
        self._port = int(port)
        self._auto_enable = bool(auto_enable)
        self._on_status_changed = on_status_changed
        self._stop_event = threading.Event()
        self._wakeup_event = threading.Event()
        self._lock = threading.Lock()
        self._active_tunnels: dict[str, int] = {}
        self._last_status: Optional[UsbTunnelStatus] = None
        self._thread: Optional[threading.Thread] = None

    def start(self) -> None:
        if self._thread is not None and self._thread.is_alive():
            return
        self._stop_event.clear()
        self._thread = threading.Thread(target=self._run_loop, name="ReaMixUsbTunnelDaemon", daemon=True)
        self._thread.start()

    def stop(self) -> None:
        self._stop_event.set()
        self._wakeup_event.set()
        if self._thread is not None and self._thread.is_alive():
            self._thread.join(timeout=2.0)

    def set_port(self, port: int) -> None:
        with self._lock:
            new_port = max(1, min(65535, int(port)))
            if new_port != self._port:
                self._port = new_port
                self._active_tunnels.clear()
        self._wakeup_event.set()

    def set_auto_enable(self, enabled: bool) -> None:
        with self._lock:
            self._auto_enable = bool(enabled)
            if not enabled:
                self._active_tunnels.clear()
        self._wakeup_event.set()

    def reconnect_now(self) -> None:
        with self._lock:
            self._active_tunnels.clear()
        self._wakeup_event.set()

    def _emit(self, status: UsbTunnelStatus) -> None:
        if status != self._last_status:
            self._last_status = status
            if self._on_status_changed:
                self._on_status_changed(status)

    def _poll_once(self) -> UsbTunnelStatus:
        with self._lock:
            port = self._port
            auto_enable = self._auto_enable

        adb_path = resolve_adb_executable()
        if adb_path is None:
            return UsbTunnelStatus(
                adb_available=False,
                state="no_adb",
                port=port,
                detail="ADB tools not installed yet.",
            )

        if not auto_enable:
            return UsbTunnelStatus(
                adb_available=True,
                adb_path=str(adb_path),
                state="paused",
                port=port,
                detail="Auto-Enable USB Tunnel is turned off.",
            )

        try:
            code, stdout, stderr = run_adb_command(adb_path, ["devices", "-l"], timeout=4.0)
            if code != 0:
                return UsbTunnelStatus(
                    adb_available=True,
                    adb_path=str(adb_path),
                    state="error",
                    port=port,
                    detail=(stderr or stdout).strip() or "ADB returned an error.",
                )

            devices = parse_adb_devices_output(stdout)
            authorized = [d for d in devices if d.state == "device"]
            unauthorized = [d for d in devices if d.state == "unauthorized"]

            # Prune disconnected serials
            connected_serials = {d.serial for d in authorized}
            with self._lock:
                for stale in list(self._active_tunnels.keys()):
                    if stale not in connected_serials:
                        del self._active_tunnels[stale]

            if authorized:
                # Ensure reverse tunnel is active for every authorized device
                primary = authorized[0]
                for dev in authorized:
                    with self._lock:
                        tunneled_port = self._active_tunnels.get(dev.serial)
                    if tunneled_port != port:
                        r_code, _, r_err = run_adb_command(
                            adb_path,
                            ["-s", dev.serial, "reverse", f"tcp:{port}", f"tcp:{port}"],
                            timeout=4.0,
                        )
                        if r_code == 0:
                            with self._lock:
                                self._active_tunnels[dev.serial] = port
                        else:
                            return UsbTunnelStatus(
                                adb_available=True,
                                adb_path=str(adb_path),
                                state="error",
                                device_label=dev.display_name,
                                serial=dev.serial,
                                port=port,
                                detail=f"ADB reverse failed: {r_err.strip() or 'Unknown error'}",
                            )

                return UsbTunnelStatus(
                    adb_available=True,
                    adb_path=str(adb_path),
                    state="connected",
                    device_label=primary.display_name,
                    serial=primary.serial,
                    port=port,
                    detail=f"USB Tunnel Active ({primary.display_name}) • tcp:{port}",
                )

            if unauthorized:
                dev = unauthorized[0]
                return UsbTunnelStatus(
                    adb_available=True,
                    adb_path=str(adb_path),
                    state="unauthorized",
                    device_label=dev.display_name,
                    serial=dev.serial,
                    port=port,
                    detail="Tap 'Allow USB Debugging' on your phone/tablet screen.",
                )

            return UsbTunnelStatus(
                adb_available=True,
                adb_path=str(adb_path),
                state="no_device",
                port=port,
                detail="Plug in your Android device with USB Debugging enabled.",
            )
        except Exception as exc:
            return UsbTunnelStatus(
                adb_available=True,
                adb_path=str(adb_path),
                state="error",
                port=port,
                detail=f"USB check error: {exc}",
            )

    def _run_loop(self) -> None:
        while not self._stop_event.is_set():
            status = self._poll_once()
            self._emit(status)
            self._wakeup_event.wait(timeout=2.0)
            self._wakeup_event.clear()
