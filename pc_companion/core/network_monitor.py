"""Active LAN IPv4 discovery, REAPER WebRC/Bridge health poller, Windows Firewall & Autostart helpers."""

from __future__ import annotations

import ctypes
import json
import re
import socket
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Optional

import requests

from .reaper_configurator import FIREWALL_RULE_NAME

CREATE_NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0x08000000)

VIRTUAL_ADAPTER_KEYWORDS = (
    "vethernet",
    "wsl",
    "hyper-v",
    "virtualbox",
    "vbox",
    "vmware",
    "vmnet",
    "docker",
    "loopback",
    "tailscale",
    "zerotier",
    "hamachi",
    "radmin",
    "nordlynx",
    "wireguard",
    "tap-windows",
    "bluetooth",
    "teredo",
    "isatap",
)

RUN_REG_KEY = r"Software\Microsoft\Windows\CurrentVersion\Run"
RUN_REG_VALUE = "ReaMixPCCompanion"


@dataclass
class NetworkInterfaceInfo:
    name: str
    ipv4: str
    is_virtual: bool

    @property
    def label(self) -> str:
        tag = " [Virtual]" if self.is_virtual else ""
        return f"{self.ipv4}  —  {self.name}{tag}"


@dataclass
class ReaperHealthStatus:
    webrc_online: bool = False
    bridge_online: bool = False
    bridge_version: Optional[str] = None
    bpm: Optional[float] = None
    port: int = 8080
    auth_error: bool = False
    error_detail: str = ""


def _is_virtual_adapter(name: str, ip: str) -> bool:
    lower = name.lower()
    if any(kw in lower for kw in VIRTUAL_ADAPTER_KEYWORDS):
        return True
    if ip.startswith("127.") or ip.startswith("169.254."):
        return True
    return False


def get_primary_outbound_ipv4() -> Optional[str]:
    """Determines the OS default outbound LAN IPv4 without transmitting any packets."""
    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            sock.connect(("8.8.8.8", 80))
            ip = sock.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
        finally:
            sock.close()
    except Exception:
        pass
    return None


def list_local_ipv4_interfaces(include_virtual: bool = False) -> list[NetworkInterfaceInfo]:
    """
    Lists active local IPv4 network adapters on Windows using ipconfig (zero extra deps),
    with automatic fallback to socket enumeration. Filters out WSL/Hyper-V/VirtualBox
    adapters by default unless include_virtual=True.
    """
    found: list[NetworkInterfaceInfo] = []
    seen_ips: set[str] = set()
    primary_ip = get_primary_outbound_ipv4()

    if sys.platform == "win32":
        try:
            proc = subprocess.run(
                ["ipconfig"],
                capture_output=True,
                text=True,
                errors="replace",
                timeout=4,
                creationflags=CREATE_NO_WINDOW,
            )
            current_adapter = "Network Adapter"
            for raw_line in (proc.stdout or "").splitlines():
                line = raw_line.rstrip()
                if not line:
                    continue
                if not line.startswith(" ") and line.endswith(":"):
                    current_adapter = line[:-1].strip()
                    continue
                if "ipv4" in line.lower() or "ip address" in line.lower():
                    m = re.search(r"(\d{1,3}(?:\.\d{1,3}){3})", line)
                    if m:
                        ip = m.group(1)
                        if ip.startswith("127.") or ip in seen_ips:
                            continue
                        seen_ips.add(ip)
                        found.append(
                            NetworkInterfaceInfo(
                                name=current_adapter,
                                ipv4=ip,
                                is_virtual=_is_virtual_adapter(current_adapter, ip),
                            )
                        )
        except Exception:
            pass

    if primary_ip and primary_ip not in seen_ips:
        seen_ips.add(primary_ip)
        found.insert(0, NetworkInterfaceInfo(name="Primary LAN Adapter", ipv4=primary_ip, is_virtual=False))

    if not found:
        try:
            host_ips = socket.gethostbyname_ex(socket.gethostname())[2]
            for ip in host_ips:
                if not ip.startswith("127.") and ip not in seen_ips:
                    seen_ips.add(ip)
                    found.append(NetworkInterfaceInfo(name="Local Network", ipv4=ip, is_virtual=False))
        except Exception:
            pass

    # Sort: non-virtual first, primary outbound IP at top
    found.sort(key=lambda item: (item.is_virtual, item.ipv4 != primary_ip, item.name.lower()))

    if include_virtual:
        return found

    non_virtual = [i for i in found if not i.is_virtual]
    return non_virtual if non_virtual else found


def poll_reaper_health(
    port: int,
    username: str = "",
    password: str = "",
    timeout: float = 1.2,
) -> ReaperHealthStatus:
    """
    Polls REAPER locally via http://127.0.0.1:<port>/_/TRANSPORT;GET/EXTSTATE/ReaMix/state
    and decodes both WebRC availability and ReaMix Bridge version/BPM telemetry.
    """
    url = f"http://127.0.0.1:{int(port)}/_/TRANSPORT;GET/EXTSTATE/ReaMix/state"
    auth = (username, password) if (username or password) else None
    try:
        resp = requests.get(url, auth=auth, timeout=timeout)
        if resp.status_code == 401:
            return ReaperHealthStatus(
                webrc_online=True,
                port=int(port),
                auth_error=True,
                error_detail="WebRC reachable, but HTTP Basic Auth credentials did not match.",
            )
        if resp.status_code != 200:
            return ReaperHealthStatus(
                webrc_online=False,
                port=int(port),
                error_detail=f"HTTP {resp.status_code}",
            )

        body = resp.text or ""
        has_transport = False
        bridge_online = False
        bridge_ver: Optional[str] = None
        bpm: Optional[float] = None

        for raw_line in body.splitlines():
            parts = raw_line.rstrip("\r").split("\t")
            if not parts:
                continue
            tag = parts[0].upper()
            if tag == "TRANSPORT":
                has_transport = True
            elif tag == "EXTSTATE" and len(parts) >= 4 and parts[1].lower() == "reamix" and parts[2].lower() == "state":
                val = "\t".join(parts[3:]).strip()
                if val.startswith("{"):
                    try:
                        data = json.loads(val)
                        bridge_online = str(data.get("status", "")).lower() == "online"
                        v = data.get("v")
                        bridge_ver = str(v).strip() if v else None
                        raw_bpm = data.get("bpm")
                        if isinstance(raw_bpm, (int, float)) and raw_bpm > 0:
                            bpm = float(raw_bpm)
                    except Exception:
                        pass
                else:
                    kv = {}
                    for pair in val.split(";"):
                        if "=" in pair:
                            k, v = pair.split("=", 1)
                            kv[k.strip().lower()] = v.strip()
                    bridge_online = kv.get("status", "").lower() == "online"
                    bridge_ver = kv.get("v") or None
                    try:
                        if "bpm" in kv:
                            bpm = float(kv["bpm"])
                    except ValueError:
                        pass

        return ReaperHealthStatus(
            webrc_online=has_transport or ("TRANSPORT" in body),
            bridge_online=bridge_online,
            bridge_version=bridge_ver,
            bpm=bpm,
            port=int(port),
        )
    except Exception as exc:
        return ReaperHealthStatus(
            webrc_online=False,
            bridge_online=False,
            port=int(port),
            error_detail=str(exc),
        )


def add_windows_firewall_rule(port: int, rule_name: str = FIREWALL_RULE_NAME) -> tuple[bool, str]:
    """
    Adds a Private-network inbound TCP Windows Firewall rule via UAC elevation (ShellExecuteW 'runas'),
    removing any older rule with the same name first so normal app usage does not require Admin privileges.
    """
    if sys.platform != "win32":
        return False, "Windows Firewall helper is only supported on Windows."

    safe_port = max(1, min(65535, int(port)))
    cmd_args = (
        f'/c netsh advfirewall firewall delete rule name="{rule_name}" >nul 2>&1 & '
        f'netsh advfirewall firewall add rule name="{rule_name}" '
        f"dir=in action=allow protocol=TCP localport={safe_port} profile=private"
    )
    try:
        rc = ctypes.windll.shell32.ShellExecuteW(None, "runas", "cmd.exe", cmd_args, None, 0)
        if rc > 32:
            return True, f"Requested Windows Firewall rule '{rule_name}' for Private TCP port {safe_port}."
        return False, "UAC elevation was cancelled or denied."
    except Exception as exc:
        return False, f"Failed to add Windows Firewall rule: {exc}"


def remove_windows_firewall_rule(rule_name: str = FIREWALL_RULE_NAME) -> tuple[bool, str]:
    """Removes the named Windows Firewall rule via UAC elevation."""
    if sys.platform != "win32":
        return False, "Windows Firewall helper is only supported on Windows."

    args = f'advfirewall firewall delete rule name="{rule_name}"'
    try:
        rc = ctypes.windll.shell32.ShellExecuteW(None, "runas", "netsh.exe", args, None, 0)
        if rc > 32:
            return True, f"Requested removal of Windows Firewall rule '{rule_name}'."
        return False, "UAC elevation was cancelled or denied."
    except Exception as exc:
        return False, f"Failed to remove Windows Firewall rule: {exc}"


def get_windows_autostart_enabled() -> bool:
    if sys.platform != "win32":
        return False
    try:
        import winreg

        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_REG_KEY, 0, winreg.KEY_READ) as key:
            val, _ = winreg.QueryValueEx(key, RUN_REG_VALUE)
            return bool(str(val).strip())
    except OSError:
        return False


def set_windows_autostart_enabled(enabled: bool) -> tuple[bool, str]:
    """Enables or disables starting ReaMix PC Companion with Windows via HKCU Run registry key."""
    if sys.platform != "win32":
        return False, "Windows Startup option is only supported on Windows."

    try:
        import winreg

        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_REG_KEY, 0, winreg.KEY_SET_VALUE) as key:
            if enabled:
                if getattr(sys, "frozen", False):
                    cmd = f'"{Path(sys.executable).resolve()}" --minimized'
                else:
                    main_py = Path(__file__).resolve().parent.parent / "main.py"
                    pyw = Path(sys.executable).with_name("pythonw.exe")
                    launcher = pyw if pyw.is_file() else Path(sys.executable)
                    cmd = f'"{launcher}" "{main_py}" --minimized'
                winreg.SetValueEx(key, RUN_REG_VALUE, 0, winreg.REG_SZ, cmd)
                return True, "ReaMix PC Companion will start automatically with Windows."
            else:
                try:
                    winreg.DeleteValue(key, RUN_REG_VALUE)
                except FileNotFoundError:
                    pass
                return True, "Removed ReaMix PC Companion from Windows startup."
    except Exception as exc:
        return False, f"Could not update Windows startup setting: {exc}"
