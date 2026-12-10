"""Unit tests for ReaMix PC Companion core modules."""

from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path

# Allow running from repo root or pc_companion/
PC_COMPANION_ROOT = Path(__file__).resolve().parent.parent
if str(PC_COMPANION_ROOT) not in sys.path:
    sys.path.insert(0, str(PC_COMPANION_ROOT))

from core.adb_manager import parse_adb_devices_output
from core.qr_generator import build_connect_uri, generate_qr_pil_image
from core.reaper_configurator import (
    STARTUP_BEGIN_MARKER,
    STARTUP_END_MARKER,
    apply_reaper_configuration,
    remove_startup_lua_block_text,
    remove_webrc_from_reaper_ini_text,
    uninstall_reaper_configuration,
    upsert_startup_lua_text,
    upsert_webrc_in_reaper_ini_text,
)


class TestReaperConfigurator(unittest.TestCase):
    def test_reaper_ini_insert_update_and_uninstall_preserves_lines(self) -> None:
        original_ini = (
            "; User comment at top\r\n"
            "[REAPER]\r\n"
            "lasttheme=Default_7.0.ReaperThemeZip\r\n"
            "csurf_cnt=2\r\n"
            "csurf_0=OSC 'TouchOSC' 1 8000 '192.168.1.2' 9000\r\n"
            "csurf_1=MCU 0 1 0 0\r\n"
            "\r\n"
            "[mididevcache]\r\n"
            "dev0=Oxygen Pro\r\n"
        )

        # 1. Insert new HTTP WebRC control surface at csurf_2 -> csurf_cnt=3
        updated, written = upsert_webrc_in_reaper_ini_text(original_ini, port=8080)
        self.assertEqual(written, "HTTP 0 8080 '' 'index.html' 0 ''")
        self.assertIn("; User comment at top\r\n", updated)
        self.assertIn("lasttheme=Default_7.0.ReaperThemeZip\r\n", updated)
        self.assertIn("csurf_cnt=3\r\n", updated)
        self.assertIn("csurf_0=OSC 'TouchOSC' 1 8000 '192.168.1.2' 9000\r\n", updated)
        self.assertIn("csurf_1=MCU 0 1 0 0\r\n", updated)
        self.assertIn("csurf_2=HTTP 0 8080 '' 'index.html' 0 ''\r\n", updated)
        self.assertIn("[mididevcache]\r\ndev0=Oxygen Pro\r\n", updated)

        # 2. Updating port & credentials reuses csurf_2 without creating duplicates
        updated2, written2 = upsert_webrc_in_reaper_ini_text(
            updated,
            port=8090,
            username="studio",
            password="secret",
            previous_reamix_port=8080,
        )
        self.assertEqual(written2, "HTTP 0 8090 'studio:secret' 'index.html' 0 ''")
        self.assertIn("csurf_cnt=3\r\n", updated2)
        self.assertIn("csurf_2=HTTP 0 8090 'studio:secret' 'index.html' 0 ''\r\n", updated2)
        self.assertNotIn("csurf_3=", updated2)

        # 3. Put HTTP in the middle and verify uninstall re-indexes remaining entries cleanly
        middle_http_ini = (
            "[reaper]\r\n"
            "csurf_cnt=3\r\n"
            "csurf_0=OSC 'A'\r\n"
            "csurf_1=HTTP 0 8090 'studio:secret' 'index.html' 0 ''\r\n"
            "csurf_2=MCU 0 1 0 0\r\n"
            "otherkey=42\r\n"
        )
        cleaned, removed = remove_webrc_from_reaper_ini_text(middle_http_ini, target_port=8090)
        self.assertTrue(removed)
        self.assertIn("csurf_cnt=2\r\n", cleaned)
        self.assertIn("csurf_0=OSC 'A'\r\n", cleaned)
        self.assertIn("csurf_1=MCU 0 1 0 0\r\n", cleaned)
        self.assertNotIn("csurf_2=", cleaned)
        self.assertNotIn("HTTP 0 8090", cleaned)
        self.assertIn("otherkey=42\r\n", cleaned)

    def test_startup_lua_preserves_existing_user_scripts(self) -> None:
        user_lua = "-- User custom startup script\nreaper.ShowConsoleMsg('Hello')\n"

        # Insert delimited block
        with_block = upsert_startup_lua_text(user_lua)
        self.assertIn("-- User custom startup script", with_block)
        self.assertIn("reaper.ShowConsoleMsg('Hello')", with_block)
        self.assertEqual(with_block.count(STARTUP_BEGIN_MARKER), 1)
        self.assertEqual(with_block.count(STARTUP_END_MARKER), 1)

        # Idempotent re-insert produces no duplicate block
        with_block_twice = upsert_startup_lua_text(with_block)
        self.assertEqual(with_block_twice.count(STARTUP_BEGIN_MARKER), 1)
        self.assertEqual(with_block_twice.count(STARTUP_END_MARKER), 1)

        # Remove ONLY the ReaMix block; user script remains intact
        restored, removed = remove_startup_lua_block_text(with_block_twice)
        self.assertTrue(removed)
        self.assertNotIn(STARTUP_BEGIN_MARKER, restored)
        self.assertNotIn(STARTUP_END_MARKER, restored)
        self.assertIn("-- User custom startup script", restored)
        self.assertIn("reaper.ShowConsoleMsg('Hello')", restored)

    def test_end_to_end_apply_backup_and_uninstall(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            rp = Path(tmp)
            (rp / "reaper.ini").write_text("[reaper]\r\nzoom=10\r\n", encoding="utf-8")
            (rp / "Scripts").mkdir(parents=True)
            (rp / "Scripts" / "__startup.lua").write_text("-- existing user hook\n", encoding="utf-8")

            res = apply_reaper_configuration(
                resource_path=rp,
                port=8081,
                username="mix",
                password="p@ss",
                enable_webrc=True,
                enable_bridge_autostart=True,
                check_running=False,
            )
            self.assertTrue(res.ok, res.message)
            self.assertIsNotNone(res.backup_dir)
            self.assertTrue((res.backup_dir / "reaper.ini").is_file())
            self.assertTrue((res.backup_dir / "Scripts" / "__startup.lua").is_file())
            self.assertTrue((rp / "Scripts" / "ReaMix" / "ReaMix_Bridge.lua").is_file())
            self.assertTrue((rp / "Scripts" / "ReaMix" / "reamix_install.json").is_file())

            ini_after = (rp / "reaper.ini").read_text(encoding="utf-8")
            self.assertIn("csurf_0=HTTP 0 8081 'mix:p@ss' 'index.html' 0 ''", ini_after)
            self.assertIn("zoom=10", ini_after)

            # Uninstall cleanly reverts everything
            un_res = uninstall_reaper_configuration(rp, check_running=False)
            self.assertTrue(un_res.ok, un_res.message)
            self.assertFalse((rp / "Scripts" / "ReaMix" / "ReaMix_Bridge.lua").exists())

            ini_reverted = (rp / "reaper.ini").read_text(encoding="utf-8")
            self.assertNotIn("HTTP 0 8081", ini_reverted)
            self.assertIn("csurf_cnt=0", ini_reverted)
            self.assertIn("zoom=10", ini_reverted)

            startup_reverted = (rp / "Scripts" / "__startup.lua").read_text(encoding="utf-8")
            self.assertNotIn(STARTUP_BEGIN_MARKER, startup_reverted)
            self.assertIn("-- existing user hook", startup_reverted)


class TestQrAndAdbHelpers(unittest.TestCase):
    def test_qr_connect_uri_and_image_generation(self) -> None:
        uri = build_connect_uri("192.168.1.42", 8080, "mix user", "p@ss&w=1", usb_port=8080)
        self.assertEqual(
            uri,
            "reamix://connect?host=192.168.1.42&port=8080&user=mix%20user&pass=p%40ss%26w%3D1&usbPort=8080",
        )
        img = generate_qr_pil_image(uri)
        self.assertGreater(img.width, 100)
        self.assertEqual(img.width, img.height)

    def test_parse_adb_devices_output(self) -> None:
        sample = (
            "List of devices attached\n"
            "R5CT1234ABC            device product:b0qxxx model:SM_S908B device:b0q transport_id:1\n"
            "ZX1G223344             unauthorized usb:1-2 transport_id:2\n"
        )
        devices = parse_adb_devices_output(sample)
        self.assertEqual(len(devices), 2)
        self.assertEqual(devices[0].serial, "R5CT1234ABC")
        self.assertEqual(devices[0].state, "device")
        self.assertEqual(devices[0].model, "SM S908B")
        self.assertEqual(devices[1].state, "unauthorized")


if __name__ == "__main__":
    unittest.main()
