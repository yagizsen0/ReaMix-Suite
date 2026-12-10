"""Main Studio-Dark Dashboard Window & System Tray for ReaMix PC Companion."""

from __future__ import annotations

import json
import os
import subprocess
import sys
from pathlib import Path
from typing import Optional

from PyQt6.QtCore import QObject, QThread, QTimer, Qt, pyqtSignal
from PyQt6.QtGui import QAction, QBrush, QCloseEvent, QColor, QIcon, QPainter, QPen, QPixmap
from PyQt6.QtWidgets import (
    QApplication,
    QCheckBox,
    QComboBox,
    QFileDialog,
    QFrame,
    QGridLayout,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QMainWindow,
    QMenu,
    QMessageBox,
    QProgressBar,
    QPushButton,
    QSpinBox,
    QSystemTrayIcon,
    QTabWidget,
    QVBoxLayout,
    QWidget,
)

from core.adb_manager import (
    UsbTunnelDaemon,
    UsbTunnelStatus,
    install_platform_tools_adb,
    resolve_adb_executable,
)
from core.network_monitor import (
    NetworkInterfaceInfo,
    ReaperHealthStatus,
    add_windows_firewall_rule,
    get_windows_autostart_enabled,
    list_local_ipv4_interfaces,
    poll_reaper_health,
    remove_windows_firewall_rule,
    set_windows_autostart_enabled,
)
from core.qr_generator import build_connect_uri, generate_qr_qpixmap
from core.reaper_configurator import (
    BRIDGE_VERSION,
    apply_reaper_configuration,
    read_install_manifest,
    uninstall_reaper_configuration,
)
from core.reaper_locator import (
    discover_reaper_install,
    is_reaper_running,
    launch_reaper,
    validate_reaper_directory,
)

APP_TITLE = "ReaMix PC Companion"
APP_VERSION = "1.0.0"


def get_settings_path() -> Path:
    local_app_data = os.environ.get("LOCALAPPDATA") or str(Path.home() / "AppData" / "Local")
    folder = Path(local_app_data) / "ReaMixCompanion"
    folder.mkdir(parents=True, exist_ok=True)
    return folder / "settings.json"


def resolve_asset_file(filename: str) -> Optional[Path]:
    """Resolves a bundled asset from PyInstaller sys._MEIPASS/assets or source pc_companion/assets."""
    candidates: list[Path] = []
    meipass = getattr(sys, "_MEIPASS", None)
    if meipass:
        candidates.append(Path(meipass) / "assets" / filename)
    if getattr(sys, "frozen", False):
        candidates.append(Path(sys.executable).resolve().parent / "assets" / filename)
    candidates.append(Path(__file__).resolve().parent.parent / "assets" / filename)
    for cand in candidates:
        if cand.is_file():
            return cand
    return None


def load_companion_window_icon() -> QIcon:
    """Loads the unified multi-resolution ReaMix icon (reamix_logo.ico -> reamix_logo.png -> vector fallback)."""
    for name in ("reamix_logo.ico", "reamix_logo.png"):
        path = resolve_asset_file(name)
        if path is not None:
            icon = QIcon(str(path))
            if not icon.isNull():
                return icon
    return create_companion_icon(64)


def load_companion_tray_icon() -> QIcon:
    """Loads the high-contrast ReaMix tray icon (reamix_tray.png -> reamix_logo.ico -> fallback)."""
    for name in ("reamix_tray.png", "reamix_logo.ico", "reamix_logo.png"):
        path = resolve_asset_file(name)
        if path is not None:
            icon = QIcon(str(path))
            if not icon.isNull():
                return icon
    return create_companion_icon(64)


def load_companion_logo_pixmap(size: int = 42) -> QPixmap:
    """Loads the high-res unified ReaMix PNG scaled smoothly for the dashboard header."""
    path = resolve_asset_file("reamix_logo.png")
    if path is not None:
        pix = QPixmap(str(path))
        if not pix.isNull():
            return pix.scaled(
                size,
                size,
                Qt.AspectRatioMode.KeepAspectRatio,
                Qt.TransformationMode.SmoothTransformation,
            )
    return create_companion_icon(size).pixmap(size, size)


def create_companion_icon(size: int = 64) -> QIcon:
    """Programmatically paints a crisp studio-dark cyan mixer fader icon."""
    pix = QPixmap(size, size)
    pix.fill(Qt.GlobalColor.transparent)
    p = QPainter(pix)
    p.setRenderHint(QPainter.RenderHint.Antialiasing)

    # Rounded dark studio plate
    p.setBrush(QBrush(QColor("#1B1F27")))
    p.setPen(QPen(QColor("#00E5FF"), max(2, size // 20)))
    pad = max(3, size // 14)
    p.drawRoundedRect(pad, pad, size - pad * 2, size - pad * 2, size // 5, size // 5)

    # Three vertical console fader tracks + glowing cyan caps
    track_xs = [size * 0.28, size * 0.50, size * 0.72]
    cap_ys = [size * 0.36, size * 0.62, size * 0.44]
    top_y = size * 0.22
    bot_y = size * 0.78

    for x, cap_y in zip(track_xs, cap_ys):
        p.setPen(QPen(QColor("#394354"), max(2, size // 18), Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
        p.drawLine(int(x), int(top_y), int(x), int(bot_y))
        p.setPen(QPen(QColor("#00E5FF"), max(2, size // 18), Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
        p.drawLine(int(x), int(cap_y), int(x), int(bot_y))
        cap_w = max(8, int(size * 0.16))
        cap_h = max(5, int(size * 0.11))
        p.setBrush(QBrush(QColor("#E8EEF5")))
        p.setPen(QPen(QColor("#00E5FF"), 1))
        p.drawRoundedRect(int(x - cap_w / 2), int(cap_y - cap_h / 2), cap_w, cap_h, 2, 2)

    p.end()
    return QIcon(pix)


class HealthPollWorker(QObject):
    """Runs REAPER process check + localhost WebRC/Bridge health probe off the GUI thread."""

    finished = pyqtSignal(bool, object)

    def __init__(self, port: int, username: str, password: str) -> None:
        super().__init__()
        self._port = port
        self._username = username
        self._password = password

    def run(self) -> None:
        running = is_reaper_running()
        health = poll_reaper_health(self._port, self._username, self._password, timeout=1.0)
        self.finished.emit(running, health)


class AdbInstallWorker(QThread):
    """Downloads & extracts official Google Windows Platform-Tools ADB binaries in background."""

    progress = pyqtSignal(int, int, str)
    done = pyqtSignal(bool, str, str)

    def run(self) -> None:
        ok, msg, path = install_platform_tools_adb(
            progress_callback=lambda cur, total, text: self.progress.emit(cur, total, text)
        )
        self.done.emit(ok, msg, str(path) if path else "")


class StatusPill(QFrame):
    """Compact studio status badge with illuminated LED dot + title + live text."""

    def __init__(self, title: str, initial_text: str, dot_color: str = "#6B768A") -> None:
        super().__init__()
        self.setObjectName("statusPill")
        layout = QHBoxLayout(self)
        layout.setContentsMargins(10, 7, 12, 7)
        layout.setSpacing(8)

        self._dot = QLabel()
        self._dot.setFixedSize(10, 10)
        layout.addWidget(self._dot)

        text_col = QVBoxLayout()
        text_col.setContentsMargins(0, 0, 0, 0)
        text_col.setSpacing(1)

        self._title_lbl = QLabel(title.upper())
        self._title_lbl.setObjectName("pillTitle")
        self._value_lbl = QLabel(initial_text)
        self._value_lbl.setObjectName("pillValue")

        text_col.addWidget(self._title_lbl)
        text_col.addWidget(self._value_lbl)
        layout.addLayout(text_col)
        layout.addStretch(1)

        self.set_state(initial_text, dot_color)

    def set_state(self, text: str, dot_color: str) -> None:
        self._value_lbl.setText(text)
        self._dot.setStyleSheet(
            f"background-color: {dot_color}; border-radius: 5px; border: 1px solid rgba(255,255,255,0.22);"
        )


class MainWindow(QMainWindow):
    """ReaMix PC Companion Main Dashboard."""

    usb_status_signal = pyqtSignal(object)

    def __init__(self, start_minimized: bool = False) -> None:
        super().__init__()
        self.setWindowTitle(f"{APP_TITLE}  •  v{APP_VERSION}")
        self.setMinimumSize(780, 620)
        self.resize(840, 680)

        self._app_icon = load_companion_window_icon()
        self._tray_icon_gfx = load_companion_tray_icon()
        self.setWindowIcon(self._app_icon)

        self._settings = self._load_settings()
        self._is_quitting = False
        self._reaper_running = False
        self._last_health = ReaperHealthStatus()
        self._last_usb_status = UsbTunnelStatus(adb_available=resolve_adb_executable() is not None)
        self._interfaces: list[NetworkInterfaceInfo] = []
        self._health_thread: Optional[QThread] = None
        self._health_worker: Optional[HealthPollWorker] = None
        self._adb_install_thread: Optional[AdbInstallWorker] = None

        self._init_ui()
        self._init_tray()
        self._populate_initial_state()

        # Connect USB daemon signal safely to GUI thread
        self.usb_status_signal.connect(self._on_usb_status_updated)
        self._usb_daemon = UsbTunnelDaemon(
            port=self.port_spin.value(),
            auto_enable=self.auto_usb_checkbox.isChecked(),
            on_status_changed=lambda st: self.usb_status_signal.emit(st),
        )
        self._usb_daemon.start()

        # Periodic 1.5s REAPER process + WebRC + Bridge health poll
        self._health_timer = QTimer(self)
        self._health_timer.setInterval(1500)
        self._health_timer.timeout.connect(self._poll_health_async)
        self._health_timer.start()
        self._poll_health_async()

        if start_minimized:
            QTimer.singleShot(0, self.hide)

    # --- Settings Persistence ---

    def _load_settings(self) -> dict:
        path = get_settings_path()
        if path.is_file():
            try:
                return json.loads(path.read_text(encoding="utf-8"))
            except Exception:
                pass
        return {}

    def _save_settings(self) -> None:
        data = {
            "resource_path": self.resource_path_edit.text().strip(),
            "port": self.port_spin.value(),
            "username": self.username_edit.text().strip(),
            "password": self.password_edit.text(),
            "enable_webrc": self.chk_webrc.isChecked(),
            "enable_bridge": self.chk_bridge.isChecked(),
            "enable_firewall": self.chk_firewall.isChecked(),
            "auto_usb_tunnel": self.auto_usb_checkbox.isChecked(),
            "minimize_to_tray": self.chk_minimize_tray.isChecked(),
            "show_virtual_adapters": self.chk_show_virtual.isChecked(),
            "selected_ip": self._current_selected_ip(),
        }
        try:
            get_settings_path().write_text(json.dumps(data, indent=2), encoding="utf-8")
        except Exception:
            pass

    # --- UI Construction ---

    def _init_ui(self) -> None:
        central = QWidget()
        self.setCentralWidget(central)
        root = QVBoxLayout(central)
        root.setContentsMargins(16, 14, 16, 14)
        root.setSpacing(12)

        # App Header with unified ReaMix logo
        header_row = QHBoxLayout()
        header_row.setSpacing(12)

        logo_lbl = QLabel()
        logo_lbl.setFixedSize(44, 44)
        logo_lbl.setPixmap(load_companion_logo_pixmap(44))
        header_row.addWidget(logo_lbl)

        title_col = QVBoxLayout()
        title_col.setSpacing(2)
        title_lbl = QLabel("ReaMix PC Companion")
        title_lbl.setObjectName("appTitle")
        subtitle_lbl = QLabel(
            f"One-Click REAPER WebRC Configurator  •  ReaMix Bridge v{BRIDGE_VERSION}  •  QR & USB Pairing"
        )
        subtitle_lbl.setObjectName("appSubtitle")
        title_col.addWidget(title_lbl)
        title_col.addWidget(subtitle_lbl)
        header_row.addLayout(title_col)
        header_row.addStretch(1)

        self.quick_launch_btn = QPushButton("Launch REAPER")
        self.quick_launch_btn.setObjectName("secondaryButton")
        self.quick_launch_btn.clicked.connect(self._on_launch_reaper)
        header_row.addWidget(self.quick_launch_btn)
        root.addLayout(header_row)

        # Top Live Status Bar (3 illuminated studio pills)
        status_row = QHBoxLayout()
        status_row.setSpacing(10)
        self.pill_webrc = StatusPill("REAPER WebRC", "Checking...", "#6B768A")
        self.pill_bridge = StatusPill("ReaMix Bridge", "Waiting for REAPER", "#FFB300")
        self.pill_usb = StatusPill("USB Mode", "Checking ADB...", "#6B768A")
        status_row.addWidget(self.pill_webrc, 1)
        status_row.addWidget(self.pill_bridge, 1)
        status_row.addWidget(self.pill_usb, 1)
        root.addLayout(status_row)

        # Running REAPER Guard Banner (hidden when REAPER is closed)
        self.reaper_guard_banner = QFrame()
        self.reaper_guard_banner.setObjectName("warningBanner")
        guard_layout = QHBoxLayout(self.reaper_guard_banner)
        guard_layout.setContentsMargins(12, 8, 12, 8)
        self.guard_label = QLabel(
            "REAPER is currently running. Please close REAPER before applying settings "
            "(REAPER overwrites reaper.ini when closing)."
        )
        self.guard_label.setObjectName("warningBannerText")
        self.guard_label.setWordWrap(True)
        guard_layout.addWidget(self.guard_label)
        self.reaper_guard_banner.setVisible(False)
        root.addWidget(self.reaper_guard_banner)

        # Tabs
        self.tabs = QTabWidget()
        self.tabs.addTab(self._build_setup_tab(), "Setup && Status")
        self.tabs.addTab(self._build_qr_tab(), "Connect / QR")
        self.tabs.addTab(self._build_usb_tab(), "USB Mode")
        self.tabs.addTab(self._build_settings_tab(), "Settings")
        root.addWidget(self.tabs, 1)

        # Bottom status line
        self.footer_status = QLabel("Ready. Configure REAPER in one click or scan the QR code from ReaMix Remote.")
        self.footer_status.setObjectName("footerStatus")
        root.addWidget(self.footer_status)

    def _build_setup_tab(self) -> QWidget:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.setContentsMargins(12, 12, 12, 12)
        layout.setSpacing(12)

        # Card 1: REAPER Resource Folder & WebRC Settings
        card = QFrame()
        card.setObjectName("card")
        c_layout = QVBoxLayout(card)
        c_layout.setContentsMargins(16, 14, 16, 14)
        c_layout.setSpacing(10)

        sec_title = QLabel("ONE-CLICK REAPER CONFIGURATION")
        sec_title.setObjectName("sectionTitle")
        c_layout.addWidget(sec_title)

        # Resource folder row
        path_lbl = QLabel("REAPER Resource Folder (Standard %APPDATA%\\REAPER or Portable Install)")
        path_lbl.setObjectName("fieldLabel")
        c_layout.addWidget(path_lbl)

        path_row = QHBoxLayout()
        self.resource_path_edit = QLineEdit()
        self.resource_path_edit.setPlaceholderText(r"C:\Users\<You>\AppData\Roaming\REAPER")
        self.resource_path_edit.textChanged.connect(self._validate_resource_path_ui)
        path_row.addWidget(self.resource_path_edit, 1)

        browse_btn = QPushButton("Browse Portable...")
        browse_btn.setObjectName("secondaryButton")
        browse_btn.clicked.connect(self._on_browse_reaper_folder)
        path_row.addWidget(browse_btn)

        autodetect_btn = QPushButton("Auto-Detect")
        autodetect_btn.setObjectName("secondaryButton")
        autodetect_btn.clicked.connect(self._on_autodetect_reaper)
        path_row.addWidget(autodetect_btn)
        c_layout.addLayout(path_row)

        self.path_validation_lbl = QLabel("")
        self.path_validation_lbl.setObjectName("mutedHint")
        c_layout.addWidget(self.path_validation_lbl)

        # Port + Credentials grid
        grid = QGridLayout()
        grid.setHorizontalSpacing(12)
        grid.setVerticalSpacing(6)

        port_lbl = QLabel("WebRC Port")
        port_lbl.setObjectName("fieldLabel")
        user_lbl = QLabel("Username (Optional)")
        user_lbl.setObjectName("fieldLabel")
        pass_lbl = QLabel("Password (Optional)")
        pass_lbl.setObjectName("fieldLabel")

        self.port_spin = QSpinBox()
        self.port_spin.setRange(1, 65535)
        self.port_spin.setValue(8080)
        self.port_spin.valueChanged.connect(self._on_connection_params_changed)

        self.username_edit = QLineEdit()
        self.username_edit.setPlaceholderText("Leave empty for no auth")
        self.username_edit.textChanged.connect(self._on_connection_params_changed)

        self.password_edit = QLineEdit()
        self.password_edit.setPlaceholderText("Leave empty for no auth")
        self.password_edit.setEchoMode(QLineEdit.EchoMode.Password)
        self.password_edit.textChanged.connect(self._on_connection_params_changed)

        grid.addWidget(port_lbl, 0, 0)
        grid.addWidget(user_lbl, 0, 1)
        grid.addWidget(pass_lbl, 0, 2)
        grid.addWidget(self.port_spin, 1, 0)
        grid.addWidget(self.username_edit, 1, 1)
        grid.addWidget(self.password_edit, 1, 2)
        grid.setColumnStretch(0, 1)
        grid.setColumnStretch(1, 2)
        grid.setColumnStretch(2, 2)
        c_layout.addLayout(grid)

        # Checkboxes
        self.chk_webrc = QCheckBox("Enable REAPER WebRC (safe line-preserving reaper.ini update)")
        self.chk_webrc.setChecked(True)
        self.chk_bridge = QCheckBox(
            f"Auto-Start ReaMix Bridge v{BRIDGE_VERSION} (Zero-SWS via Scripts\\__startup.lua)"
        )
        self.chk_bridge.setChecked(True)
        self.chk_firewall = QCheckBox("Allow Port in Windows Firewall (Private LAN — prompts UAC once)")
        self.chk_firewall.setChecked(True)

        c_layout.addWidget(self.chk_webrc)
        c_layout.addWidget(self.chk_bridge)
        c_layout.addWidget(self.chk_firewall)

        # Action Buttons
        btn_row = QHBoxLayout()
        btn_row.setSpacing(10)

        self.apply_btn = QPushButton("Apply Configuration to REAPER")
        self.apply_btn.setObjectName("primaryButton")
        self.apply_btn.setMinimumHeight(40)
        self.apply_btn.clicked.connect(self._on_apply_configuration)
        btn_row.addWidget(self.apply_btn, 2)

        self.launch_reaper_btn = QPushButton("Launch REAPER")
        self.launch_reaper_btn.setObjectName("secondaryButton")
        self.launch_reaper_btn.setMinimumHeight(40)
        self.launch_reaper_btn.clicked.connect(self._on_launch_reaper)
        btn_row.addWidget(self.launch_reaper_btn, 1)

        self.uninstall_btn = QPushButton("Uninstall / Revert")
        self.uninstall_btn.setObjectName("dangerButton")
        self.uninstall_btn.setMinimumHeight(40)
        self.uninstall_btn.clicked.connect(self._on_uninstall_configuration)
        btn_row.addWidget(self.uninstall_btn, 1)

        c_layout.addLayout(btn_row)
        layout.addWidget(card)

        # Card 2: Operation Summary & Safety Guarantee
        info_card = QFrame()
        info_card.setObjectName("card")
        ic_layout = QVBoxLayout(info_card)
        ic_layout.setContentsMargins(16, 12, 16, 12)
        ic_layout.setSpacing(6)

        info_hdr = QLabel("SAFETY & BACKUP STATUS")
        info_hdr.setObjectName("sectionTitle")
        ic_layout.addWidget(info_hdr)

        self.setup_feedback_lbl = QLabel(
            "Timestamped backups of reaper.ini and Scripts\\__startup.lua are automatically created inside "
            "ReaMix_Backups\\ before any file is modified. Existing REAPER preferences and user startup scripts "
            "are strictly preserved."
        )
        self.setup_feedback_lbl.setObjectName("mutedHint")
        self.setup_feedback_lbl.setWordWrap(True)
        ic_layout.addWidget(self.setup_feedback_lbl)
        layout.addWidget(info_card)

        layout.addStretch(1)
        return page

    def _build_qr_tab(self) -> QWidget:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.setContentsMargins(12, 12, 12, 12)
        layout.setSpacing(12)

        card = QFrame()
        card.setObjectName("card")
        c_layout = QVBoxLayout(card)
        c_layout.setContentsMargins(16, 14, 16, 14)
        c_layout.setSpacing(12)

        title = QLabel("CONNECT MOBILE — QR CODE QUICK-PAIRING")
        title.setObjectName("sectionTitle")
        c_layout.addWidget(title)

        # IPv4 interface selector row
        iface_row = QHBoxLayout()
        iface_lbl = QLabel("PC LAN Address:")
        iface_lbl.setObjectName("fieldLabel")
        iface_row.addWidget(iface_lbl)

        self.iface_combo = QComboBox()
        self.iface_combo.currentIndexChanged.connect(self._refresh_qr_code)
        iface_row.addWidget(self.iface_combo, 1)

        refresh_net_btn = QPushButton("Refresh IPs")
        refresh_net_btn.setObjectName("secondaryButton")
        refresh_net_btn.clicked.connect(self._refresh_network_interfaces)
        iface_row.addWidget(refresh_net_btn)
        c_layout.addLayout(iface_row)

        self.chk_show_virtual = QCheckBox("Show virtual adapters (WSL, Hyper-V, VirtualBox, VPN)")
        self.chk_show_virtual.toggled.connect(self._refresh_network_interfaces)
        c_layout.addWidget(self.chk_show_virtual)

        # QR + Instructions side-by-side
        body_row = QHBoxLayout()
        body_row.setSpacing(20)

        qr_col = QVBoxLayout()
        qr_col.setAlignment(Qt.AlignmentFlag.AlignCenter)
        qr_col.setSpacing(8)

        self.qr_frame = QFrame()
        self.qr_frame.setObjectName("qrContainer")
        qf_layout = QVBoxLayout(self.qr_frame)
        qf_layout.setContentsMargins(10, 10, 10, 10)
        self.qr_label = QLabel("Generating QR...")
        self.qr_label.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.qr_label.setFixedSize(230, 230)
        qf_layout.addWidget(self.qr_label)
        qr_col.addWidget(self.qr_frame, alignment=Qt.AlignmentFlag.AlignCenter)

        endpoint_row = QHBoxLayout()
        endpoint_row.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.endpoint_lbl = QLabel("127.0.0.1:8080")
        self.endpoint_lbl.setObjectName("endpointReadout")
        endpoint_row.addWidget(self.endpoint_lbl)

        copy_btn = QPushButton("Copy")
        copy_btn.setObjectName("secondaryButton")
        copy_btn.clicked.connect(self._on_copy_endpoint)
        endpoint_row.addWidget(copy_btn)
        qr_col.addLayout(endpoint_row)

        body_row.addLayout(qr_col)

        guide_col = QVBoxLayout()
        guide_col.setSpacing(10)
        guide_hdr = QLabel("Instant 1-Second Pairing")
        guide_hdr.setObjectName("subHeading")
        guide_col.addWidget(guide_hdr)

        guide_text = QLabel(
            "1. Ensure your Android device and this PC are on the same Wi-Fi LAN.\n\n"
            "2. Launch REAPER (verify the green WebRC & Bridge badges above).\n\n"
            "3. Open ReaMix Remote on Android → Connection & Settings → tap\n"
            "   \"Scan PC QR Code\".\n\n"
            "4. Point your camera at the QR code to auto-fill IP, Port, and\n"
            "   optional credentials, test the connection, and jump straight to\n"
            "   the Mixer console."
        )
        guide_text.setObjectName("bodyText")
        guide_text.setWordWrap(True)
        guide_col.addWidget(guide_text)
        guide_col.addStretch(1)

        body_row.addLayout(guide_col, 1)
        c_layout.addLayout(body_row)

        layout.addWidget(card)
        layout.addStretch(1)
        return page

    def _build_usb_tab(self) -> QWidget:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.setContentsMargins(12, 12, 12, 12)
        layout.setSpacing(12)

        card = QFrame()
        card.setObjectName("card")
        c_layout = QVBoxLayout(card)
        c_layout.setContentsMargins(16, 14, 16, 14)
        c_layout.setSpacing(10)

        title = QLabel("ZERO-FRICTION USB LOW-LATENCY MODE (~2–5 ms RTT)")
        title.setObjectName("sectionTitle")
        c_layout.addWidget(title)

        self.adb_status_lbl = QLabel("Checking ADB installation...")
        self.adb_status_lbl.setObjectName("bodyText")
        self.adb_status_lbl.setWordWrap(True)
        c_layout.addWidget(self.adb_status_lbl)

        # One-click ADB download button + progress bar (shown when ADB missing)
        self.install_adb_btn = QPushButton("Install USB Driver Tools (ADB) — 7 MB")
        self.install_adb_btn.setObjectName("primaryButton")
        self.install_adb_btn.setMinimumHeight(38)
        self.install_adb_btn.clicked.connect(self._on_install_adb)
        c_layout.addWidget(self.install_adb_btn)

        self.adb_progress_bar = QProgressBar()
        self.adb_progress_bar.setRange(0, 100)
        self.adb_progress_bar.setVisible(False)
        c_layout.addWidget(self.adb_progress_bar)

        self.adb_progress_lbl = QLabel("")
        self.adb_progress_lbl.setObjectName("mutedHint")
        self.adb_progress_lbl.setVisible(False)
        c_layout.addWidget(self.adb_progress_lbl)

        # Auto-tunnel toggle + Reconnect Now button
        ctrl_row = QHBoxLayout()
        self.auto_usb_checkbox = QCheckBox("Auto-Enable USB Tunnel (silent background plug-and-play)")
        self.auto_usb_checkbox.setChecked(True)
        self.auto_usb_checkbox.toggled.connect(self._on_auto_usb_toggled)
        ctrl_row.addWidget(self.auto_usb_checkbox, 1)

        self.reconnect_usb_btn = QPushButton("Reconnect USB Now")
        self.reconnect_usb_btn.setObjectName("secondaryButton")
        self.reconnect_usb_btn.clicked.connect(self._on_reconnect_usb_now)
        ctrl_row.addWidget(self.reconnect_usb_btn)
        c_layout.addLayout(ctrl_row)

        # Live USB device status panel
        self.usb_detail_frame = QFrame()
        self.usb_detail_frame.setObjectName("innerPanel")
        uf_layout = QVBoxLayout(self.usb_detail_frame)
        uf_layout.setContentsMargins(12, 10, 12, 10)
        self.usb_device_title = QLabel("No USB Device Detected")
        self.usb_device_title.setObjectName("subHeading")
        self.usb_device_detail = QLabel("Connect your Android phone or tablet via USB cable with USB Debugging enabled.")
        self.usb_device_detail.setObjectName("mutedHint")
        self.usb_device_detail.setWordWrap(True)
        uf_layout.addWidget(self.usb_device_title)
        uf_layout.addWidget(self.usb_device_detail)
        c_layout.addWidget(self.usb_detail_frame)

        tips = QLabel(
            "How USB Low-Latency Mode works:\n"
            "• ReaMix PC Companion monitors USB devices silently every 2 seconds (no CMD window flashes).\n"
            "• When an authorized Android device is plugged in, it runs `adb reverse tcp:<port> tcp:<port>` automatically.\n"
            "• On ReaMix Remote (Android), select USB (ADB) mode for ultra-low latency with zero Wi-Fi jitter."
        )
        tips.setObjectName("mutedHint")
        tips.setWordWrap(True)
        c_layout.addWidget(tips)

        layout.addWidget(card)
        layout.addStretch(1)
        return page

    def _build_settings_tab(self) -> QWidget:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.setContentsMargins(12, 12, 12, 12)
        layout.setSpacing(12)

        # Background & System Tray Card
        tray_card = QFrame()
        tray_card.setObjectName("card")
        tc_layout = QVBoxLayout(tray_card)
        tc_layout.setContentsMargins(16, 14, 16, 14)
        tc_layout.setSpacing(10)

        sec = QLabel("DESKTOP & SYSTEM TRAY PREFERENCES")
        sec.setObjectName("sectionTitle")
        tc_layout.addWidget(sec)

        self.chk_minimize_tray = QCheckBox("Minimize to System Tray on Close (keeps USB Auto-Tunnel active)")
        self.chk_minimize_tray.setChecked(True)
        self.chk_minimize_tray.toggled.connect(lambda _: self._save_settings())
        tc_layout.addWidget(self.chk_minimize_tray)

        self.chk_win_startup = QCheckBox("Start ReaMix Companion with Windows (minimized to tray)")
        self.chk_win_startup.setChecked(get_windows_autostart_enabled())
        self.chk_win_startup.toggled.connect(self._on_win_startup_toggled)
        tc_layout.addWidget(self.chk_win_startup)

        layout.addWidget(tray_card)

        # Maintenance & Firewall Card
        maint_card = QFrame()
        maint_card.setObjectName("card")
        mc_layout = QVBoxLayout(maint_card)
        mc_layout.setContentsMargins(16, 14, 16, 14)
        mc_layout.setSpacing(10)

        sec2 = QLabel("FIREWALL & BACKUPS")
        sec2.setObjectName("sectionTitle")
        mc_layout.addWidget(sec2)

        fw_row = QHBoxLayout()
        fw_add_btn = QPushButton("Add Windows Firewall Rule")
        fw_add_btn.setObjectName("secondaryButton")
        fw_add_btn.clicked.connect(self._on_add_firewall_clicked)
        fw_row.addWidget(fw_add_btn)

        fw_del_btn = QPushButton("Remove Windows Firewall Rule")
        fw_del_btn.setObjectName("secondaryButton")
        fw_del_btn.clicked.connect(self._on_remove_firewall_clicked)
        fw_row.addWidget(fw_del_btn)

        open_bkp_btn = QPushButton("Open ReaMix Backups Folder")
        open_bkp_btn.setObjectName("secondaryButton")
        open_bkp_btn.clicked.connect(self._on_open_backups_folder)
        fw_row.addWidget(open_bkp_btn)
        mc_layout.addLayout(fw_row)

        ver_lbl = QLabel(
            f"ReaMix PC Companion v{APP_VERSION}  •  Bundled ReaMix_Bridge.lua v{BRIDGE_VERSION}\n"
            "Matches ReaMix Remote Android (Mixer, Timeline, ReaEQ v2.5+, Track Inputs, USB Mode, QR Quick-Connect)."
        )
        ver_lbl.setObjectName("mutedHint")
        ver_lbl.setWordWrap(True)
        mc_layout.addWidget(ver_lbl)

        layout.addWidget(maint_card)
        layout.addStretch(1)
        return page

    def _init_tray(self) -> None:
        self.tray_icon = QSystemTrayIcon(self._tray_icon_gfx, self)
        self.tray_icon.setToolTip(f"{APP_TITLE} — Starting...")

        menu = QMenu()
        act_open = QAction("Open Dashboard", self)
        act_open.triggered.connect(self.bring_to_front)
        menu.addAction(act_open)

        self.tray_usb_status_action = QAction("USB Tunnel: Checking...", self)
        self.tray_usb_status_action.setEnabled(False)
        menu.addAction(self.tray_usb_status_action)

        menu.addSeparator()

        act_reconnect = QAction("Reconnect USB Now", self)
        act_reconnect.triggered.connect(self._on_reconnect_usb_now)
        menu.addAction(act_reconnect)

        act_launch = QAction("Launch REAPER", self)
        act_launch.triggered.connect(self._on_launch_reaper)
        menu.addAction(act_launch)

        menu.addSeparator()

        act_exit = QAction("Exit", self)
        act_exit.triggered.connect(self.quit_application)
        menu.addAction(act_exit)

        self.tray_icon.setContextMenu(menu)
        self.tray_icon.activated.connect(self._on_tray_activated)
        self.tray_icon.show()

    def _populate_initial_state(self) -> None:
        saved_path = self._settings.get("resource_path", "")
        install = discover_reaper_install(saved_path or None)
        if saved_path:
            self.resource_path_edit.setText(saved_path)
        elif install is not None:
            self.resource_path_edit.setText(str(install.resource_path))

        # Check manifest for previously configured port if settings had none
        manifest_port = None
        if self.resource_path_edit.text().strip():
            manifest = read_install_manifest(Path(self.resource_path_edit.text().strip()))
            if manifest and isinstance(manifest.get("port"), int):
                manifest_port = manifest["port"]

        port_val = int(self._settings.get("port", manifest_port or 8080))
        self.port_spin.setValue(max(1, min(65535, port_val)))
        self.username_edit.setText(str(self._settings.get("username", "")))
        self.password_edit.setText(str(self._settings.get("password", "")))
        self.chk_webrc.setChecked(bool(self._settings.get("enable_webrc", True)))
        self.chk_bridge.setChecked(bool(self._settings.get("enable_bridge", True)))
        self.chk_firewall.setChecked(bool(self._settings.get("enable_firewall", True)))
        self.auto_usb_checkbox.setChecked(bool(self._settings.get("auto_usb_tunnel", True)))
        self.chk_minimize_tray.setChecked(bool(self._settings.get("minimize_to_tray", True)))
        self.chk_show_virtual.setChecked(bool(self._settings.get("show_virtual_adapters", False)))

        self._validate_resource_path_ui()
        self._refresh_network_interfaces()
        self._update_adb_presence_ui()

    # --- Event Handlers & Live Updaters ---

    def bring_to_front(self) -> None:
        self.showNormal()
        self.raise_()
        self.activateWindow()

    def _on_tray_activated(self, reason: QSystemTrayIcon.ActivationReason) -> None:
        if reason in (
            QSystemTrayIcon.ActivationReason.Trigger,
            QSystemTrayIcon.ActivationReason.DoubleClick,
        ):
            self.bring_to_front()

    def closeEvent(self, event: QCloseEvent) -> None:
        self._save_settings()
        if not self._is_quitting and self.chk_minimize_tray.isChecked() and self.tray_icon.isVisible():
            event.ignore()
            self.hide()
            self.tray_icon.showMessage(
                APP_TITLE,
                "ReaMix PC Companion is still running in the System Tray (USB Auto-Tunnel active).",
                QSystemTrayIcon.MessageIcon.Information,
                2500,
            )
            return

        self._shutdown_workers()
        event.accept()

    def quit_application(self) -> None:
        self._is_quitting = True
        self._save_settings()
        self._shutdown_workers()
        self.tray_icon.hide()
        QApplication.quit()

    def _shutdown_workers(self) -> None:
        self._health_timer.stop()
        if hasattr(self, "_usb_daemon"):
            self._usb_daemon.stop()
        if self._health_thread is not None and self._health_thread.isRunning():
            self._health_thread.quit()
            self._health_thread.wait(1000)

    def _validate_resource_path_ui(self) -> None:
        path_str = self.resource_path_edit.text().strip()
        if not path_str:
            self.path_validation_lbl.setText("No REAPER folder selected. Click Auto-Detect or Browse Portable.")
            self.path_validation_lbl.setStyleSheet("color: #FFB300;")
            return
        ok, msg, _ = validate_reaper_directory(path_str)
        self.path_validation_lbl.setText(msg)
        self.path_validation_lbl.setStyleSheet("color: #00C853;" if ok else "color: #FF5252;")

    def _on_browse_reaper_folder(self) -> None:
        start_dir = self.resource_path_edit.text().strip() or str(Path.home())
        chosen = QFileDialog.getExistingDirectory(self, "Select REAPER Resource or Portable Folder", start_dir)
        if chosen:
            self.resource_path_edit.setText(chosen)
            self._save_settings()

    def _on_autodetect_reaper(self) -> None:
        install = discover_reaper_install(None)
        if install is not None:
            self.resource_path_edit.setText(str(install.resource_path))
            self._save_settings()
            self.footer_status.setText(f"Auto-detected REAPER at {install.resource_path}")
        else:
            QMessageBox.warning(
                self,
                "REAPER Not Found",
                "Could not auto-detect %APPDATA%\\REAPER.\nPlease click 'Browse Portable...' to select your REAPER folder.",
            )

    def _on_connection_params_changed(self) -> None:
        port = self.port_spin.value()
        if hasattr(self, "_usb_daemon"):
            self._usb_daemon.set_port(port)
        self._refresh_qr_code()
        self._save_settings()

    def _on_apply_configuration(self) -> None:
        path_str = self.resource_path_edit.text().strip()
        ok_dir, dir_msg, _ = validate_reaper_directory(path_str)
        if not ok_dir:
            QMessageBox.warning(self, "Invalid REAPER Folder", dir_msg)
            return

        if self.chk_webrc.isChecked() and is_reaper_running():
            QMessageBox.warning(
                self,
                "Close REAPER First",
                "REAPER is currently running.\n\n"
                "Please close REAPER before applying settings so REAPER does not overwrite reaper.ini.",
            )
            return

        port = self.port_spin.value()
        result = apply_reaper_configuration(
            resource_path=Path(path_str),
            port=port,
            username=self.username_edit.text().strip(),
            password=self.password_edit.text(),
            enable_webrc=self.chk_webrc.isChecked(),
            enable_bridge_autostart=self.chk_bridge.isChecked(),
            check_running=True,
        )

        self.setup_feedback_lbl.setText(result.message)
        self.footer_status.setText(result.message)
        self._save_settings()

        if not result.ok:
            QMessageBox.critical(self, "Configuration Failed", result.message)
            return

        fw_note = ""
        if self.chk_firewall.isChecked():
            fw_ok, fw_msg = add_windows_firewall_rule(port)
            fw_note = f"\n\nFirewall: {fw_msg}" if fw_msg else ""
            if not fw_ok:
                self.footer_status.setText(fw_msg)

        QMessageBox.information(
            self,
            "REAPER Configured",
            f"{result.message}{fw_note}\n\nYou can now click 'Launch REAPER' and scan the QR code from ReaMix Remote.",
        )

    def _on_uninstall_configuration(self) -> None:
        path_str = self.resource_path_edit.text().strip()
        if not path_str or not Path(path_str).is_dir():
            QMessageBox.warning(self, "Invalid REAPER Folder", "Please select a valid REAPER folder first.")
            return

        if is_reaper_running():
            QMessageBox.warning(
                self,
                "Close REAPER First",
                "REAPER is currently running. Please close REAPER before restoring defaults.",
            )
            return

        answer = QMessageBox.question(
            self,
            "Restore REAPER Defaults?",
            "This will cleanly remove:\n"
            "• ReaMix Bridge autostart block from Scripts\\__startup.lua (user scripts preserved)\n"
            "• ReaMix HTTP WebRC surface from reaper.ini (other control surfaces preserved)\n"
            "• Scripts\\ReaMix\\ReaMix_Bridge.lua\n"
            "• Windows Firewall rule 'ReaMix Remote (REAPER WebRC)'\n\n"
            "A timestamped backup will be saved first. Continue?",
            QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
        )
        if answer != QMessageBox.StandardButton.Yes:
            return

        result = uninstall_reaper_configuration(Path(path_str), check_running=True)
        self.setup_feedback_lbl.setText(result.message)
        self.footer_status.setText(result.message)
        if result.ok:
            remove_windows_firewall_rule()
            QMessageBox.information(self, "Defaults Restored", result.message)
        else:
            QMessageBox.critical(self, "Uninstall Failed", result.message)

    def _on_launch_reaper(self) -> None:
        rp = Path(self.resource_path_edit.text().strip()) if self.resource_path_edit.text().strip() else None
        ok, msg = launch_reaper(rp)
        self.footer_status.setText(msg)
        if not ok:
            QMessageBox.warning(self, "Launch REAPER", msg)

    # --- Network & QR ---

    def _current_selected_ip(self) -> str:
        idx = self.iface_combo.currentIndex()
        if 0 <= idx < len(self._interfaces):
            return self._interfaces[idx].ipv4
        return "127.0.0.1"

    def _refresh_network_interfaces(self) -> None:
        prev_ip = self._current_selected_ip() if self._interfaces else self._settings.get("selected_ip", "")
        self._interfaces = list_local_ipv4_interfaces(include_virtual=self.chk_show_virtual.isChecked())

        self.iface_combo.blockSignals(True)
        self.iface_combo.clear()
        select_idx = 0
        for idx, info in enumerate(self._interfaces):
            self.iface_combo.addItem(info.label, info.ipv4)
            if info.ipv4 == prev_ip:
                select_idx = idx
        if self._interfaces:
            self.iface_combo.setCurrentIndex(select_idx)
        self.iface_combo.blockSignals(False)

        self._refresh_qr_code()

    def _refresh_qr_code(self) -> None:
        ip = self._current_selected_ip()
        port = self.port_spin.value()
        uri = build_connect_uri(
            host=ip,
            port=port,
            username=self.username_edit.text().strip(),
            password=self.password_edit.text(),
            usb_port=port,
        )
        self.endpoint_lbl.setText(f"{ip}:{port}")
        try:
            pixmap = generate_qr_qpixmap(uri, target_size_px=230)
            self.qr_label.setPixmap(pixmap)
        except Exception as exc:
            self.qr_label.setText(f"QR Error:\n{exc}")

    def _on_copy_endpoint(self) -> None:
        endpoint = self.endpoint_lbl.text()
        QApplication.clipboard().setText(endpoint)
        self.footer_status.setText(f"Copied {endpoint} to clipboard.")

    # --- USB / ADB ---

    def _update_adb_presence_ui(self) -> None:
        adb = resolve_adb_executable()
        if adb is not None:
            self.adb_status_lbl.setText(f"ADB Ready: {adb}")
            self.adb_status_lbl.setStyleSheet("color: #00C853;")
            self.install_adb_btn.setVisible(False)
            self.reconnect_usb_btn.setEnabled(True)
        else:
            self.adb_status_lbl.setText(
                "Android USB Driver Tools (ADB) are not installed yet. Click below to download official "
                "Google Platform-Tools (only adb.exe + DLLs) automatically."
            )
            self.adb_status_lbl.setStyleSheet("color: #FFB300;")
            self.install_adb_btn.setVisible(True)
            self.reconnect_usb_btn.setEnabled(False)

    def _on_install_adb(self) -> None:
        if self._adb_install_thread is not None and self._adb_install_thread.isRunning():
            return
        self.install_adb_btn.setEnabled(False)
        self.adb_progress_bar.setVisible(True)
        self.adb_progress_bar.setValue(0)
        self.adb_progress_lbl.setVisible(True)
        self.adb_progress_lbl.setText("Starting download...")

        self._adb_install_thread = AdbInstallWorker(self)
        self._adb_install_thread.progress.connect(self._on_adb_install_progress)
        self._adb_install_thread.done.connect(self._on_adb_install_done)
        self._adb_install_thread.start()

    def _on_adb_install_progress(self, cur: int, total: int, text: str) -> None:
        if total > 0:
            pct = max(0, min(100, int((cur * 100) / total)))
            self.adb_progress_bar.setValue(pct)
        self.adb_progress_lbl.setText(text)

    def _on_adb_install_done(self, ok: bool, msg: str, path: str) -> None:
        self.install_adb_btn.setEnabled(True)
        self.adb_progress_bar.setVisible(False)
        self.adb_progress_lbl.setText(msg)
        self.footer_status.setText(msg)
        self._update_adb_presence_ui()
        if ok:
            self.auto_usb_checkbox.setChecked(True)
            self._usb_daemon.set_auto_enable(True)
            self._usb_daemon.reconnect_now()
        else:
            QMessageBox.critical(self, "ADB Download Failed", msg)

    def _on_auto_usb_toggled(self, checked: bool) -> None:
        if hasattr(self, "_usb_daemon"):
            self._usb_daemon.set_auto_enable(checked)
        self._save_settings()

    def _on_reconnect_usb_now(self) -> None:
        if hasattr(self, "_usb_daemon"):
            self._usb_daemon.reconnect_now()
            self.footer_status.setText("Checking USB devices and refreshing ADB reverse tunnel...")

    def _on_usb_status_updated(self, status: UsbTunnelStatus) -> None:
        self._last_usb_status = status
        self._update_adb_presence_ui()

        if status.state == "connected":
            label = f"USB Tunnel Active ({status.device_label})"
            self.pill_usb.set_state(f"Connected • {status.device_label}", "#00E5FF")
            self.usb_device_title.setText(label)
            self.usb_device_title.setStyleSheet("color: #00E5FF; font-weight: bold;")
            self.usb_device_detail.setText(status.detail)
            self.tray_usb_status_action.setText(f"USB: {status.device_label} (tcp:{status.port})")
        elif status.state == "unauthorized":
            self.pill_usb.set_state("Allow USB Debugging", "#FFB300")
            self.usb_device_title.setText("USB Device Unauthorized")
            self.usb_device_title.setStyleSheet("color: #FFB300; font-weight: bold;")
            self.usb_device_detail.setText("Tap 'Allow USB Debugging' on your phone/tablet screen.")
            self.tray_usb_status_action.setText("USB: Unauthorized (check phone)")
        elif status.state == "no_adb":
            self.pill_usb.set_state("ADB Not Installed", "#6B768A")
            self.usb_device_title.setText("USB Driver Tools Not Installed")
            self.usb_device_title.setStyleSheet("color: #FFB300; font-weight: bold;")
            self.usb_device_detail.setText("Click 'Install USB Driver Tools (ADB) — 7 MB' above to enable plug-and-play USB mode.")
            self.tray_usb_status_action.setText("USB: ADB Not Installed")
        elif status.state == "paused":
            self.pill_usb.set_state("Auto-Tunnel Paused", "#6B768A")
            self.usb_device_title.setText("USB Auto-Tunnel Paused")
            self.usb_device_title.setStyleSheet("color: #9AA5B8; font-weight: bold;")
            self.usb_device_detail.setText(status.detail)
            self.tray_usb_status_action.setText("USB: Paused")
        elif status.state == "error":
            self.pill_usb.set_state("USB Error", "#FF5252")
            self.usb_device_title.setText("USB Tunnel Error")
            self.usb_device_title.setStyleSheet("color: #FF5252; font-weight: bold;")
            self.usb_device_detail.setText(status.detail)
            self.tray_usb_status_action.setText("USB: Error")
        else:
            self.pill_usb.set_state("No USB Device", "#6B768A")
            self.usb_device_title.setText("No USB Device Detected")
            self.usb_device_title.setStyleSheet("color: #9AA5B8; font-weight: bold;")
            self.usb_device_detail.setText(status.detail)
            self.tray_usb_status_action.setText("USB: No Device")

        self._update_tray_tooltip()

    # --- Health Polling ---

    def _poll_health_async(self) -> None:
        if self._health_thread is not None and self._health_thread.isRunning():
            return
        self._health_thread = QThread(self)
        self._health_worker = HealthPollWorker(
            port=self.port_spin.value(),
            username=self.username_edit.text().strip(),
            password=self.password_edit.text(),
        )
        self._health_worker.moveToThread(self._health_thread)
        self._health_thread.started.connect(self._health_worker.run)
        self._health_worker.finished.connect(self._on_health_poll_result)
        self._health_worker.finished.connect(self._health_thread.quit)
        self._health_thread.start()

    def _on_health_poll_result(self, running: bool, health: ReaperHealthStatus) -> None:
        self._reaper_running = running
        self._last_health = health

        # Running Process Guard UI
        self.reaper_guard_banner.setVisible(running)
        self.apply_btn.setEnabled(not running or not self.chk_webrc.isChecked())
        self.uninstall_btn.setEnabled(not running)

        # WebRC Pill
        if health.webrc_online and health.auth_error:
            self.pill_webrc.set_state(f"Auth Mismatch • Port {health.port}", "#FFB300")
        elif health.webrc_online:
            self.pill_webrc.set_state(f"Online • Port {health.port}", "#00C853")
        else:
            self.pill_webrc.set_state("Offline", "#FF5252")

        # Bridge Pill
        if health.bridge_online:
            ver = f"v{health.bridge_version}" if health.bridge_version else "Legacy"
            bpm_str = f" • {health.bpm:.1f} BPM" if health.bpm is not None else ""
            self.pill_bridge.set_state(f"Active • {ver}{bpm_str}", "#00C853")
        elif health.webrc_online:
            self.pill_bridge.set_state("Waiting for Bridge Script", "#FFB300")
        else:
            self.pill_bridge.set_state("Waiting for REAPER", "#FFB300")

        self._update_tray_tooltip()

    def _update_tray_tooltip(self) -> None:
        webrc_str = f"WebRC Online (:{self._last_health.port})" if self._last_health.webrc_online else "WebRC Offline"
        usb_str = (
            f"USB Active ({self._last_usb_status.device_label})"
            if self._last_usb_status.state == "connected"
            else "USB Idle"
        )
        self.tray_icon.setToolTip(f"{APP_TITLE}\n{webrc_str} | {usb_str}")

    # --- Settings Tab Handlers ---

    def _on_win_startup_toggled(self, checked: bool) -> None:
        ok, msg = set_windows_autostart_enabled(checked)
        self.footer_status.setText(msg)
        if not ok:
            self.chk_win_startup.blockSignals(True)
            self.chk_win_startup.setChecked(not checked)
            self.chk_win_startup.blockSignals(False)
            QMessageBox.warning(self, "Windows Startup", msg)

    def _on_add_firewall_clicked(self) -> None:
        _, msg = add_windows_firewall_rule(self.port_spin.value())
        self.footer_status.setText(msg)

    def _on_remove_firewall_clicked(self) -> None:
        _, msg = remove_windows_firewall_rule()
        self.footer_status.setText(msg)

    def _on_open_backups_folder(self) -> None:
        rp = Path(self.resource_path_edit.text().strip()) if self.resource_path_edit.text().strip() else None
        if rp is None or not rp.is_dir():
            QMessageBox.information(self, "Backups Folder", "Select a valid REAPER folder first.")
            return
        bkp = rp / "ReaMix_Backups"
        bkp.mkdir(parents=True, exist_ok=True)
        if sys.platform == "win32":
            os.startfile(str(bkp))
        else:
            subprocess.Popen(["xdg-open", str(bkp)])
