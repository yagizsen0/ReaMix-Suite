"""REAPER installation & resource directory locator and process guard."""

from __future__ import annotations

import os
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Optional

CREATE_NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0x08000000)


@dataclass
class ReaperInstallInfo:
    resource_path: Path
    executable_path: Optional[Path]
    is_portable: bool

    @property
    def is_valid(self) -> bool:
        return self.resource_path.is_dir() and (
            (self.resource_path / "reaper.ini").is_file()
            or (self.resource_path / "reaper.exe").is_file()
        )


def detect_default_resource_path() -> Optional[Path]:
    """Auto-detects standard Windows %APPDATA%\\REAPER resource directory."""
    appdata = os.environ.get("APPDATA")
    if appdata:
        candidate = Path(appdata) / "REAPER"
        if candidate.is_dir():
            return candidate
    fallback = Path.home() / "AppData" / "Roaming" / "REAPER"
    if fallback.is_dir():
        return fallback
    return None


def validate_reaper_directory(path: str | Path) -> tuple[bool, str, bool]:
    """
    Validates a REAPER resource or portable install directory.
    Returns (is_valid, message, is_portable).
    """
    p = Path(path)
    if not p.exists() or not p.is_dir():
        return False, "Selected folder does not exist.", False

    has_ini = (p / "reaper.ini").is_file()
    has_exe = (p / "reaper.exe").is_file()

    if has_exe and has_ini:
        return True, "Portable REAPER installation detected.", True
    if has_exe:
        return True, "Portable REAPER folder detected (reaper.ini will be created on first launch or apply).", True
    if has_ini:
        return True, "Standard REAPER resource folder detected.", False

    return False, "Folder does not contain reaper.ini or reaper.exe.", False


def detect_reaper_executable(resource_path: Optional[Path] = None) -> Optional[Path]:
    """Locates reaper.exe for launching REAPER after configuration."""
    candidates: list[Path] = []

    if resource_path is not None:
        portable_exe = Path(resource_path) / "reaper.exe"
        if portable_exe.is_file():
            return portable_exe

    # Standard Windows install paths
    for env_key in ("ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"):
        base = os.environ.get(env_key)
        if not base:
            continue
        candidates.extend([
            Path(base) / "REAPER (x64)" / "reaper.exe",
            Path(base) / "REAPER" / "reaper.exe",
            Path(base) / "Programs" / "REAPER" / "reaper.exe",
        ])

    for cand in candidates:
        if cand.is_file():
            return cand

    # Check Windows registry uninstall keys safely
    if sys.platform == "win32":
        try:
            import winreg

            reg_roots = [
                (winreg.HKEY_LOCAL_MACHINE, r"SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall"),
                (winreg.HKEY_LOCAL_MACHINE, r"SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall"),
                (winreg.HKEY_CURRENT_USER, r"SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall"),
            ]
            for root, subkey in reg_roots:
                try:
                    with winreg.OpenKey(root, subkey) as key:
                        idx = 0
                        while True:
                            try:
                                name = winreg.EnumKey(key, idx)
                                idx += 1
                            except OSError:
                                break
                            if "reaper" not in name.lower():
                                continue
                            try:
                                with winreg.OpenKey(key, name) as app_key:
                                    for val_name in ("InstallLocation", "DisplayIcon"):
                                        try:
                                            val, _ = winreg.QueryValueEx(app_key, val_name)
                                            cleaned = str(val).strip().strip('"').split(",")[0]
                                            p = Path(cleaned)
                                            if p.is_file() and p.name.lower() == "reaper.exe":
                                                return p
                                            if p.is_dir() and (p / "reaper.exe").is_file():
                                                return p / "reaper.exe"
                                        except OSError:
                                            continue
                            except OSError:
                                continue
                except OSError:
                    continue
        except Exception:
            pass

    return None


def discover_reaper_install(preferred_path: Optional[str | Path] = None) -> Optional[ReaperInstallInfo]:
    """Finds the active REAPER installation, preferring user-specified path if valid."""
    if preferred_path:
        ok, _, is_portable = validate_reaper_directory(preferred_path)
        if ok:
            rp = Path(preferred_path)
            return ReaperInstallInfo(
                resource_path=rp,
                executable_path=detect_reaper_executable(rp),
                is_portable=is_portable,
            )

    default_rp = detect_default_resource_path()
    if default_rp is not None:
        ok, _, is_portable = validate_reaper_directory(default_rp)
        if ok:
            return ReaperInstallInfo(
                resource_path=default_rp,
                executable_path=detect_reaper_executable(default_rp),
                is_portable=is_portable,
            )

    exe = detect_reaper_executable(None)
    if exe is not None and (exe.parent / "reaper.ini").is_file():
        return ReaperInstallInfo(
            resource_path=exe.parent,
            executable_path=exe,
            is_portable=True,
        )

    return None


def is_reaper_running() -> bool:
    """
    Returns True if reaper.exe is currently running on Windows.
    Uses tasklist with CREATE_NO_WINDOW so no console window flashes.
    """
    if sys.platform != "win32":
        return False
    try:
        proc = subprocess.run(
            ["tasklist", "/FI", "IMAGENAME eq reaper.exe", "/NH"],
            capture_output=True,
            text=True,
            errors="replace",
            timeout=3,
            creationflags=CREATE_NO_WINDOW,
        )
        output = (proc.stdout or "").lower()
        return "reaper.exe" in output
    except Exception:
        return False


def launch_reaper(resource_path: Optional[Path] = None) -> tuple[bool, str]:
    """Launches REAPER cleanly in a detached process."""
    exe = detect_reaper_executable(resource_path)
    if exe is None or not exe.is_file():
        return False, "Could not locate reaper.exe automatically. Please launch REAPER manually."
    try:
        detached = getattr(subprocess, "DETACHED_PROCESS", 0x00000008)
        subprocess.Popen(
            [str(exe)],
            cwd=str(exe.parent),
            creationflags=detached,
            close_fds=True,
        )
        return True, f"Launched {exe.name}."
    except Exception as exc:
        return False, f"Failed to launch REAPER: {exc}"
