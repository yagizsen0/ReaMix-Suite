"""
Programmatic Real PyQt6 Screenshot Capture for ReaMix PC Companion.

Instantiates the actual MainWindow from pc_companion/ui/main_window.py off-screen
(WA_DontShowOnScreen with native Windows DirectWrite typography), injects realistic
live studio telemetry states, and captures crisp PNGs + WebP copies into
branding/screenshots/ and the biberzahi.com web assets folder.
"""

from __future__ import annotations

import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
PC_DIR = REPO_ROOT / "pc_companion"
if str(PC_DIR) not in sys.path:
    sys.path.insert(0, str(PC_DIR))

from PIL import Image
from PyQt6.QtCore import Qt
from PyQt6.QtGui import QFontDatabase
from PyQt6.QtWidgets import QApplication

from core.adb_manager import UsbTunnelStatus
from core.network_monitor import NetworkInterfaceInfo, ReaperHealthStatus
from main import STUDIO_DARK_QSS
from ui.main_window import MainWindow, load_companion_window_icon

OUT_DIR = REPO_ROOT / "branding" / "screenshots"
DOCS_IMG_DIR = REPO_ROOT / "docs" / "images"
WEB_SHOTS_DIR = (
    REPO_ROOT.parent / "biberzahi-portfolio" / "public" / "images" / "projects" / "screenshots"
)


def register_windows_fonts() -> None:
    """Register standard Windows TTF fonts as fallback when running under offscreen QPA."""
    fonts_dir = Path(r"C:\Windows\Fonts")
    for fname in ("segoeui.ttf", "segoeuib.ttf", "seguisb.ttf", "consola.ttf", "consolab.ttf", "seguisym.ttf"):
        fpath = fonts_dir / fname
        if fpath.is_file():
            QFontDatabase.addApplicationFont(str(fpath))


def save_pixmap_and_webp(qpixmap, name: str) -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    png_path = OUT_DIR / f"{name}.png"
    qpixmap.save(str(png_path), "PNG")

    pil_img = Image.open(png_path).convert("RGBA")
    if DOCS_IMG_DIR.exists():
        pil_img.convert("RGB").save(DOCS_IMG_DIR / f"{name}.png", "PNG", optimize=True)

    if WEB_SHOTS_DIR.parent.parent.parent.exists():
        WEB_SHOTS_DIR.mkdir(parents=True, exist_ok=True)
        pil_img.save(WEB_SHOTS_DIR / f"{name}.png", "PNG", optimize=True)
        pil_img.convert("RGB").save(WEB_SHOTS_DIR / f"{name}.webp", "WEBP", quality=92, method=6)
    print(f"CAPTURED: {png_path} ({qpixmap.width()}x{qpixmap.height()})")


def main() -> int:
    app = QApplication(sys.argv)
    register_windows_fonts()
    app.setWindowIcon(load_companion_window_icon())
    app.setStyleSheet(STUDIO_DARK_QSS)

    win = MainWindow(start_minimized=False)
    # Render off-screen with native DirectWrite fonts (zero visible popup window)
    win.setAttribute(Qt.WidgetAttribute.WA_DontShowOnScreen, True)

    # Stop all background polling/daemons and drain initial async results first
    win._health_timer.stop()
    win._usb_daemon.stop()
    try:
        win.usb_status_signal.disconnect()
    except Exception:
        pass
    if win._health_thread is not None:
        if win._health_thread.isRunning():
            win._health_thread.quit()
            win._health_thread.wait(3000)
    app.processEvents()

    win.resize(920, 700)

    # Inject realistic studio demo telemetry
    win.resource_path_edit.setText(r"C:\Users\Studio\AppData\Roaming\REAPER")
    win.path_validation_lbl.setText("Standard REAPER resource folder detected.")
    win.path_validation_lbl.setStyleSheet("color: #00C853;")
    win.port_spin.setValue(8080)
    win.username_edit.setText("")
    win.password_edit.setText("")
    win.setup_feedback_lbl.setText(
        "Configuration applied successfully (WebRC enabled on port 8080; ReaMix Bridge v2.11 auto-start configured). "
        "Backup saved to 20261218_210000."
    )
    win.footer_status.setText("REAPER WebRC Online on :8080  •  ReaMix Bridge v2.11 Active  •  USB Tunnel Ready")

    # Apply live green/cyan status pills (with REAPER guard banner hidden)
    demo_health = ReaperHealthStatus(
        webrc_online=True,
        bridge_online=True,
        bridge_version="2.11",
        bpm=124.0,
        port=8080,
    )
    win._on_health_poll_result(False, demo_health)

    demo_usb = UsbTunnelStatus(
        adb_available=True,
        adb_path=r"C:\Users\Studio\AppData\Local\ReaMixCompanion\platform-tools\adb.exe",
        state="connected",
        device_label="Galaxy S24 Ultra",
        serial="R5CT1234ABC",
        port=8080,
        detail="USB Tunnel Active (Galaxy S24 Ultra) • tcp:8080 (~3 ms RTT)",
    )
    win._on_usb_status_updated(demo_usb)

    # Override LAN adapter combo with clean studio LAN IP for QR code
    win._interfaces = [
        NetworkInterfaceInfo("Wi-Fi — Studio 5GHz", "192.168.1.42", False),
        NetworkInterfaceInfo("Ethernet — Control Room", "192.168.1.100", False),
    ]
    win.iface_combo.blockSignals(True)
    win.iface_combo.clear()
    for iface in win._interfaces:
        win.iface_combo.addItem(iface.label, iface.ipv4)
    win.iface_combo.setCurrentIndex(0)
    win.iface_combo.blockSignals(False)
    win._refresh_qr_code()

    # 1. Capture Dashboard / Setup Tab
    win.tabs.setCurrentIndex(0)
    win.show()
    app.processEvents()
    app.processEvents()
    save_pixmap_and_webp(win.grab(), "pc-companion-dashboard")

    # 2. Capture Connect / QR Tab (with live green WebRC + Bridge + Cyan USB status pills visible at top)
    win.tabs.setCurrentIndex(1)
    app.processEvents()
    app.processEvents()
    save_pixmap_and_webp(win.grab(), "pc-companion-qr-usb")

    win.tray_icon.hide()
    win.close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
