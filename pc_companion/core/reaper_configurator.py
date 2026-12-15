"""Safe line-preserving REAPER WebRC & ReaMix Bridge configurator with timestamped backups."""

from __future__ import annotations

import json
import re
import shutil
import sys
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from typing import Optional

from .reaper_locator import is_reaper_running

BRIDGE_VERSION = "2.10"
FIREWALL_RULE_NAME = "ReaMix Remote (REAPER WebRC)"

STARTUP_BEGIN_MARKER = "-- BEGIN REAMIX_BRIDGE_AUTOSTART"
STARTUP_END_MARKER = "-- END REAMIX_BRIDGE_AUTOSTART"

STARTUP_BLOCK = (
    f"{STARTUP_BEGIN_MARKER}\n"
    "do\n"
    "  local p = reaper.GetResourcePath() .. \"/Scripts/ReaMix/ReaMix_Bridge.lua\"\n"
    "  local f = io.open(p, \"r\")\n"
    "  if f then f:close(); dofile(p) end\n"
    "end\n"
    f"{STARTUP_END_MARKER}"
)

CSURF_LINE_RE = re.compile(r"^(csurf_(\d+))=(.*)$", re.IGNORECASE)
CSURF_CNT_RE = re.compile(r"^csurf_cnt=(\d+)\s*$", re.IGNORECASE)
HTTP_CSURF_RE = re.compile(r"^HTTP\s+\d+\s+(\d+)\b", re.IGNORECASE)
SECTION_RE = re.compile(r"^\s*\[([^\]]+)\]\s*$")


@dataclass
class ConfigResult:
    ok: bool
    message: str
    backup_dir: Optional[Path] = None
    configured_port: Optional[int] = None


def resolve_bundled_bridge_script() -> Path:
    """Resolves bundled ReaMix_Bridge.lua whether running from source or PyInstaller bundle."""
    candidates: list[Path] = []
    meipass = getattr(sys, "_MEIPASS", None)
    if meipass:
        candidates.append(Path(meipass) / "assets" / "ReaMix_Bridge.lua")
        candidates.append(Path(meipass) / "ReaMix_Bridge.lua")

    here = Path(__file__).resolve()
    # pc_companion/core/reaper_configurator.py -> pc_companion/assets/ReaMix_Bridge.lua
    candidates.append(here.parent.parent / "assets" / "ReaMix_Bridge.lua")
    # Fallback to repo root reaper_script/ReaMix_Bridge.lua
    candidates.append(here.parent.parent.parent / "reaper_script" / "ReaMix_Bridge.lua")

    for cand in candidates:
        if cand.is_file():
            return cand

    raise FileNotFoundError("Bundled ReaMix_Bridge.lua was not found in pc_companion/assets/.")


def build_http_csurf_value(port: int, username: str = "", password: str = "") -> str:
    """Builds REAPER's exact HTTP WebRC csurf value string."""
    safe_port = max(1, min(65535, int(port)))
    clean_user = username.strip().replace("'", "").replace("\r", "").replace("\n", "")
    clean_pass = password.replace("'", "").replace("\r", "").replace("\n", "")
    auth = f"{clean_user}:{clean_pass}" if (clean_user or clean_pass) else ""
    return f"HTTP 0 {safe_port} '{auth}' 'index.html' 0 ''"


def _detect_newline(raw_text: str) -> str:
    if "\r\n" in raw_text:
        return "\r\n"
    if "\n" in raw_text:
        return "\n"
    return "\r\n" if sys.platform == "win32" else "\n"


def _read_text_preserve_encoding(path: Path) -> tuple[str, str]:
    """Reads text file while returning (content, encoding) so encoding is preserved on write."""
    raw_bytes = path.read_bytes()
    if raw_bytes.startswith(b"\xef\xbb\xbf"):
        return raw_bytes.decode("utf-8-sig"), "utf-8-sig"
    try:
        return raw_bytes.decode("utf-8"), "utf-8"
    except UnicodeDecodeError:
        return raw_bytes.decode("cp1252", errors="replace"), "cp1252"


def _write_text_exact(path: Path, text: str, encoding: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(text.encode(encoding))


def _find_reaper_section_bounds(lines: list[str]) -> tuple[Optional[int], int]:
    """
    Finds the [reaper] section header index and exclusive end index inside lines.
    Returns (section_header_idx, end_idx).
    """
    start_idx: Optional[int] = None
    for idx, line in enumerate(lines):
        m = SECTION_RE.match(line)
        if m:
            sec_name = m.group(1).strip().lower()
            if start_idx is None:
                if sec_name == "reaper":
                    start_idx = idx
            else:
                return start_idx, idx
    return start_idx, len(lines)


def upsert_webrc_in_reaper_ini_text(
    ini_text: str,
    port: int,
    username: str = "",
    password: str = "",
    previous_reamix_port: Optional[int] = None,
) -> tuple[str, str]:
    """
    Line-preserving reaper.ini WebRC updater (NEVER uses configparser).
    - Preserves comments, blank lines, ordering, and newline style.
    - Updates an existing HTTP control surface matching target port or previous ReaMix port
      (or updates the first existing HTTP surface to avoid duplicates).
    - Otherwise appends csurf_{cnt}=HTTP 0 {port} '{auth}' 'index.html' 0 '' and increments csurf_cnt.
    Returns (updated_text, written_csurf_value).
    """
    nl = _detect_newline(ini_text)
    had_trailing_nl = ini_text.endswith("\n") or ini_text.endswith("\r")
    lines = ini_text.splitlines() if ini_text else []

    new_value = build_http_csurf_value(port, username, password)
    sec_start, sec_end = _find_reaper_section_bounds(lines)

    if sec_start is None:
        if lines and lines[-1].strip() != "":
            lines.append("")
        lines.append("[reaper]")
        lines.append("csurf_cnt=1")
        lines.append(f"csurf_0={new_value}")
        out = nl.join(lines) + nl
        return out, new_value

    # Scan [reaper] section for csurf_cnt and csurf_N entries
    csurf_cnt_line_idx: Optional[int] = None
    csurf_cnt_val: Optional[int] = None
    csurf_entries: list[tuple[int, int, str]] = []  # (line_idx, csurf_num, value)

    for idx in range(sec_start + 1, sec_end):
        line = lines[idx]
        m_cnt = CSURF_CNT_RE.match(line)
        if m_cnt:
            csurf_cnt_line_idx = idx
            csurf_cnt_val = int(m_cnt.group(1))
            continue
        m_entry = CSURF_LINE_RE.match(line)
        if m_entry:
            csurf_entries.append((idx, int(m_entry.group(2)), m_entry.group(3)))

    # Locate an existing HTTP surface to update without duplicating
    target_match: Optional[tuple[int, int, str]] = None
    prev_port_match: Optional[tuple[int, int, str]] = None
    any_http_match: Optional[tuple[int, int, str]] = None

    for entry in csurf_entries:
        _, _, val = entry
        m_http = HTTP_CSURF_RE.match(val.strip())
        if m_http:
            entry_port = int(m_http.group(1))
            if entry_port == port and target_match is None:
                target_match = entry
            if previous_reamix_port is not None and entry_port == previous_reamix_port and prev_port_match is None:
                prev_port_match = entry
            if any_http_match is None:
                any_http_match = entry

    existing = target_match or prev_port_match or any_http_match

    if existing is not None:
        line_idx, num, _ = existing
        lines[line_idx] = f"csurf_{num}={new_value}"
        # Ensure csurf_cnt is at least num + 1
        min_cnt = max(num + 1, len(csurf_entries))
        if csurf_cnt_line_idx is not None and csurf_cnt_val is not None:
            if csurf_cnt_val < min_cnt:
                lines[csurf_cnt_line_idx] = f"csurf_cnt={min_cnt}"
        elif csurf_cnt_line_idx is None:
            lines.insert(line_idx, f"csurf_cnt={min_cnt}")
    else:
        existing_max_idx = max((n for _, n, _ in csurf_entries), default=-1)
        next_idx = max(csurf_cnt_val if csurf_cnt_val is not None else 0, existing_max_idx + 1)
        new_cnt = next_idx + 1
        new_line = f"csurf_{next_idx}={new_value}"

        if csurf_entries:
            insert_at = csurf_entries[-1][0] + 1
            lines.insert(insert_at, new_line)
            if csurf_cnt_line_idx is not None:
                lines[csurf_cnt_line_idx] = f"csurf_cnt={new_cnt}"
            else:
                lines.insert(csurf_entries[0][0], f"csurf_cnt={new_cnt}")
        elif csurf_cnt_line_idx is not None:
            lines[csurf_cnt_line_idx] = f"csurf_cnt={new_cnt}"
            lines.insert(csurf_cnt_line_idx + 1, new_line)
        else:
            # Insert at end of [reaper] section before trailing blank lines
            insert_at = sec_end
            while insert_at > sec_start + 1 and lines[insert_at - 1].strip() == "":
                insert_at -= 1
            lines.insert(insert_at, f"csurf_cnt={new_cnt}")
            lines.insert(insert_at + 1, new_line)

    out = nl.join(lines)
    if had_trailing_nl or not ini_text:
        out += nl
    return out, new_value


def remove_webrc_from_reaper_ini_text(
    ini_text: str,
    target_port: Optional[int] = None,
) -> tuple[str, bool]:
    """
    Removes ReaMix's HTTP csurf entry from [reaper], cleanly re-indexes remaining
    csurf_N entries (0..M-1), and updates csurf_cnt while preserving all other lines.
    Returns (updated_text, removed_any).
    """
    if not ini_text:
        return ini_text, False

    nl = _detect_newline(ini_text)
    had_trailing_nl = ini_text.endswith("\n") or ini_text.endswith("\r")
    lines = ini_text.splitlines()

    sec_start, sec_end = _find_reaper_section_bounds(lines)
    if sec_start is None:
        return ini_text, False

    csurf_cnt_line_idx: Optional[int] = None
    csurf_entries: list[tuple[int, int, str]] = []

    for idx in range(sec_start + 1, sec_end):
        line = lines[idx]
        if CSURF_CNT_RE.match(line):
            csurf_cnt_line_idx = idx
            continue
        m_entry = CSURF_LINE_RE.match(line)
        if m_entry:
            csurf_entries.append((idx, int(m_entry.group(2)), m_entry.group(3)))

    if not csurf_entries:
        return ini_text, False

    remove_line_idx: Optional[int] = None
    fallback_http_idx: Optional[int] = None
    for line_idx, _, val in csurf_entries:
        m_http = HTTP_CSURF_RE.match(val.strip())
        if m_http:
            entry_port = int(m_http.group(1))
            if target_port is not None and entry_port == target_port:
                remove_line_idx = line_idx
                break
            if fallback_http_idx is None:
                fallback_http_idx = line_idx

    if remove_line_idx is None:
        remove_line_idx = fallback_http_idx

    if remove_line_idx is None:
        return ini_text, False

    remaining_entries = [entry for entry in csurf_entries if entry[0] != remove_line_idx]
    remaining_entries.sort(key=lambda e: e[1])

    # Rebuild lines inside [reaper]: remove target line, re-index remaining csurf lines in place
    reindexed_map: dict[int, str] = {}
    for new_num, (orig_line_idx, _, val) in enumerate(remaining_entries):
        reindexed_map[orig_line_idx] = f"csurf_{new_num}={val}"

    new_lines: list[str] = []
    for idx, line in enumerate(lines):
        if idx == remove_line_idx:
            continue
        if idx == csurf_cnt_line_idx:
            new_lines.append(f"csurf_cnt={len(remaining_entries)}")
        elif idx in reindexed_map:
            new_lines.append(reindexed_map[idx])
        else:
            new_lines.append(line)

    out = nl.join(new_lines)
    if had_trailing_nl:
        out += nl
    return out, True


def upsert_startup_lua_text(existing_text: str) -> str:
    """
    Inserts or updates the delimited ReaMix Bridge autostart block in Scripts/__startup.lua,
    strictly preserving all existing user startup Lua code.
    """
    nl = _detect_newline(existing_text) if existing_text else ("\r\n" if sys.platform == "win32" else "\n")
    block_with_nl = STARTUP_BLOCK.replace("\n", nl)

    pattern = re.compile(
        re.escape(STARTUP_BEGIN_MARKER) + r".*?" + re.escape(STARTUP_END_MARKER),
        re.DOTALL,
    )

    if pattern.search(existing_text):
        updated = pattern.sub(lambda _: block_with_nl, existing_text, count=1)
        if not updated.endswith(nl):
            updated += nl
        return updated

    if not existing_text or existing_text.strip() == "":
        return block_with_nl + nl

    trimmed = existing_text.rstrip("\r\n")
    return trimmed + nl + nl + block_with_nl + nl


def remove_startup_lua_block_text(existing_text: str) -> tuple[str, bool]:
    """
    Removes ONLY the delimited ReaMix Bridge autostart block from __startup.lua,
    leaving all user Lua code completely untouched.
    Returns (updated_text, removed).
    """
    if not existing_text:
        return existing_text, False

    pattern = re.compile(
        r"(?:\r?\n)*" + re.escape(STARTUP_BEGIN_MARKER) + r".*?" + re.escape(STARTUP_END_MARKER) + r"(?:\r?\n)?",
        re.DOTALL,
    )
    if not pattern.search(existing_text):
        return existing_text, False

    nl = _detect_newline(existing_text)
    cleaned = pattern.sub(nl, existing_text, count=1).strip("\r\n")
    if not cleaned:
        return "", True
    return cleaned + nl, True


def create_timestamped_backup(resource_path: Path) -> Path:
    """Copies existing reaper.ini, reaper-kb.ini, and Scripts/__startup.lua into ReaMix_Backups/<YYYYMMDD_HHMMSS>/."""
    stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    backup_dir = resource_path / "ReaMix_Backups" / stamp
    backup_dir.mkdir(parents=True, exist_ok=True)

    targets = [
        (resource_path / "reaper.ini", backup_dir / "reaper.ini"),
        (resource_path / "reaper-kb.ini", backup_dir / "reaper-kb.ini"),
        (resource_path / "Scripts" / "__startup.lua", backup_dir / "Scripts" / "__startup.lua"),
    ]
    for src, dst in targets:
        if src.is_file():
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(src, dst)

    return backup_dir


def read_install_manifest(resource_path: Path) -> Optional[dict]:
    manifest_path = resource_path / "Scripts" / "ReaMix" / "reamix_install.json"
    if not manifest_path.is_file():
        return None
    try:
        return json.loads(manifest_path.read_text(encoding="utf-8"))
    except Exception:
        return None


def apply_reaper_configuration(
    resource_path: Path,
    port: int = 8080,
    username: str = "",
    password: str = "",
    enable_webrc: bool = True,
    enable_bridge_autostart: bool = True,
    bridge_source_path: Optional[Path] = None,
    check_running: bool = True,
) -> ConfigResult:
    """
    Applies one-click REAPER WebRC + ReaMix Bridge configuration safely with:
    1. Running REAPER process guard (blocks reaper.ini writes while REAPER is open).
    2. Timestamped backups into <resource_path>/ReaMix_Backups/<YYYYMMDD_HHMMSS>/.
    3. Line-preserving reaper.ini edit (no configparser).
    4. Zero-SWS Scripts/__startup.lua delimited block + ReaMix_Bridge.lua v2.8 install.
    """
    resource_path = Path(resource_path)
    if not resource_path.is_dir():
        return ConfigResult(False, f"REAPER resource directory does not exist: {resource_path}")

    if check_running and enable_webrc and is_reaper_running():
        return ConfigResult(
            False,
            "REAPER is currently running. Please close REAPER before applying settings so REAPER does not overwrite reaper.ini.",
        )

    backup_dir = create_timestamped_backup(resource_path)
    manifest = read_install_manifest(resource_path) or {}
    prev_port = manifest.get("port")
    csurf_written: Optional[str] = None
    actions_done: list[str] = []

    try:
        if enable_webrc:
            ini_path = resource_path / "reaper.ini"
            if ini_path.is_file():
                ini_text, encoding = _read_text_preserve_encoding(ini_path)
            else:
                ini_text, encoding = "", "utf-8"

            updated_ini, csurf_written = upsert_webrc_in_reaper_ini_text(
                ini_text=ini_text,
                port=port,
                username=username,
                password=password,
                previous_reamix_port=int(prev_port) if isinstance(prev_port, int) else None,
            )
            _write_text_exact(ini_path, updated_ini, encoding)
            actions_done.append(f"WebRC enabled on port {port}")

        if enable_bridge_autostart:
            src_lua = bridge_source_path or resolve_bundled_bridge_script()
            dst_dir = resource_path / "Scripts" / "ReaMix"
            dst_dir.mkdir(parents=True, exist_ok=True)
            dst_lua = dst_dir / "ReaMix_Bridge.lua"
            shutil.copy2(src_lua, dst_lua)

            startup_path = resource_path / "Scripts" / "__startup.lua"
            if startup_path.is_file():
                existing_startup, s_enc = _read_text_preserve_encoding(startup_path)
            else:
                existing_startup, s_enc = "", "utf-8"

            updated_startup = upsert_startup_lua_text(existing_startup)
            _write_text_exact(startup_path, updated_startup, s_enc)
            actions_done.append(f"ReaMix Bridge v{BRIDGE_VERSION} auto-start configured")

        # Write tracking manifest
        manifest_dir = resource_path / "Scripts" / "ReaMix"
        manifest_dir.mkdir(parents=True, exist_ok=True)
        manifest_data = {
            "port": int(port),
            "bridgeVersion": BRIDGE_VERSION,
            "csurfValue": csurf_written or manifest.get("csurfValue", ""),
            "firewallRuleName": FIREWALL_RULE_NAME,
            "configuredAt": datetime.now().isoformat(timespec="seconds"),
        }
        (manifest_dir / "reamix_install.json").write_text(
            json.dumps(manifest_data, indent=2),
            encoding="utf-8",
        )

        summary = "; ".join(actions_done) if actions_done else "No options selected."
        return ConfigResult(
            ok=True,
            message=f"Configuration applied successfully ({summary}). Backup saved to {backup_dir.name}.",
            backup_dir=backup_dir,
            configured_port=int(port),
        )
    except Exception as exc:
        return ConfigResult(
            ok=False,
            message=f"Failed to apply configuration: {exc}",
            backup_dir=backup_dir,
        )


def uninstall_reaper_configuration(
    resource_path: Path,
    check_running: bool = True,
) -> ConfigResult:
    """
    Cleanly reverts ReaMix configuration from REAPER:
    - Requires REAPER to be closed.
    - Creates a timestamped backup first.
    - Removes ONLY the delimited ReaMix block from Scripts/__startup.lua.
    - Removes ReaMix HTTP entry from reaper.ini and re-indexes remaining csurf_N entries.
    - Deletes Scripts/ReaMix/ReaMix_Bridge.lua and reamix_install.json.
    """
    resource_path = Path(resource_path)
    if not resource_path.is_dir():
        return ConfigResult(False, f"REAPER resource directory does not exist: {resource_path}")

    if check_running and is_reaper_running():
        return ConfigResult(
            False,
            "REAPER is currently running. Please close REAPER before restoring defaults.",
        )

    backup_dir = create_timestamped_backup(resource_path)
    manifest = read_install_manifest(resource_path) or {}
    target_port = manifest.get("port")
    reverted: list[str] = []

    try:
        # 1. Remove delimited autostart block from __startup.lua
        startup_path = resource_path / "Scripts" / "__startup.lua"
        if startup_path.is_file():
            content, enc = _read_text_preserve_encoding(startup_path)
            cleaned, removed = remove_startup_lua_block_text(content)
            if removed:
                _write_text_exact(startup_path, cleaned, enc)
                reverted.append("removed __startup.lua autostart block")

        # 2. Remove HTTP entry from reaper.ini and re-index remaining csurf entries
        ini_path = resource_path / "reaper.ini"
        if ini_path.is_file():
            ini_text, enc = _read_text_preserve_encoding(ini_path)
            updated_ini, removed = remove_webrc_from_reaper_ini_text(
                ini_text,
                target_port=int(target_port) if isinstance(target_port, int) else None,
            )
            if removed:
                _write_text_exact(ini_path, updated_ini, enc)
                reverted.append("removed WebRC entry from reaper.ini")

        # 3. Delete ReaMix_Bridge.lua and manifest
        bridge_lua = resource_path / "Scripts" / "ReaMix" / "ReaMix_Bridge.lua"
        if bridge_lua.is_file():
            bridge_lua.unlink()
            reverted.append("deleted ReaMix_Bridge.lua")

        manifest_file = resource_path / "Scripts" / "ReaMix" / "reamix_install.json"
        if manifest_file.is_file():
            manifest_file.unlink()

        detail = ", ".join(reverted) if reverted else "nothing to remove (already clean)"
        return ConfigResult(
            ok=True,
            message=f"REAPER defaults restored ({detail}). Backup saved to {backup_dir.name}.",
            backup_dir=backup_dir,
        )
    except Exception as exc:
        return ConfigResult(
            ok=False,
            message=f"Uninstall failed: {exc}",
            backup_dir=backup_dir,
        )
