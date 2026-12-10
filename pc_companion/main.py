"""Entry point for ReaMix PC Companion with single-instance lock & studio-dark QSS theme."""

from __future__ import annotations

import sys
from pathlib import Path

# Ensure pc_companion root is importable regardless of working directory
ROOT_DIR = Path(__file__).resolve().parent
if str(ROOT_DIR) not in sys.path:
    sys.path.insert(0, str(ROOT_DIR))

from PyQt6.QtNetwork import QLocalServer, QLocalSocket
from PyQt6.QtWidgets import QApplication

from ui.main_window import MainWindow, load_companion_window_icon

SINGLE_INSTANCE_KEY = "ReaMixPCCompanion_SingleInstance_v1"

STUDIO_DARK_QSS = """
QMainWindow, QWidget {
    background-color: #111318;
    color: #E8EEF5;
    font-family: "Segoe UI", "Inter", sans-serif;
    font-size: 13px;
}

QLabel {
    background-color: transparent;
}

QLabel#appTitle {
    font-size: 20px;
    font-weight: 700;
    color: #FFFFFF;
}

QLabel#appSubtitle {
    font-size: 11px;
    color: #8F9BB0;
}

QLabel#sectionTitle {
    font-size: 11px;
    font-weight: 700;
    color: #00E5FF;
    letter-spacing: 0.8px;
}

QLabel#subHeading {
    font-size: 14px;
    font-weight: 600;
    color: #FFFFFF;
}

QLabel#fieldLabel {
    font-size: 11.5px;
    font-weight: 600;
    color: #A8B3C7;
}

QLabel#bodyText {
    font-size: 12.5px;
    color: #D0D8E5;
}

QLabel#mutedHint {
    font-size: 11.5px;
    color: #8B96AA;
}

QLabel#footerStatus {
    font-size: 11.5px;
    color: #8F9BB0;
    padding: 4px 6px;
    background-color: #161A22;
    border: 1px solid #262C36;
    border-radius: 6px;
}

QLabel#endpointReadout {
    font-family: "Consolas", "Cascadia Mono", monospace;
    font-size: 14px;
    font-weight: 700;
    color: #00E5FF;
    background-color: #111318;
    border: 1px solid #2C3442;
    border-radius: 6px;
    padding: 6px 12px;
}

QFrame#card {
    background-color: #1B1F27;
    border: 1px solid #2A313D;
    border-radius: 10px;
}

QFrame#innerPanel {
    background-color: #141820;
    border: 1px solid #262C36;
    border-radius: 8px;
}

QFrame#qrContainer {
    background-color: #FFFFFF;
    border: 2px solid #00E5FF;
    border-radius: 10px;
}

QFrame#statusPill {
    background-color: #1B1F27;
    border: 1px solid #2A313D;
    border-radius: 8px;
}

QLabel#pillTitle {
    font-size: 9.5px;
    font-weight: 700;
    color: #8B96AA;
}

QLabel#pillValue {
    font-family: "Consolas", "Cascadia Mono", monospace;
    font-size: 11.5px;
    font-weight: 700;
    color: #E8EEF5;
}

QFrame#warningBanner {
    background-color: rgba(255, 179, 0, 0.14);
    border: 1px solid #FFB300;
    border-radius: 8px;
}

QLabel#warningBannerText {
    color: #FFCA28;
    font-weight: 600;
    font-size: 12px;
    background-color: transparent;
}

QTabWidget::pane {
    border: 1px solid #262C36;
    border-radius: 8px;
    background-color: #141820;
    top: -1px;
}

QTabBar::tab {
    background-color: #1B1F27;
    color: #9AA5B8;
    border: 1px solid #262C36;
    border-bottom: none;
    border-top-left-radius: 7px;
    border-top-right-radius: 7px;
    padding: 8px 18px;
    margin-right: 4px;
    font-weight: 600;
}

QTabBar::tab:selected {
    background-color: #262C36;
    color: #00E5FF;
    border-color: #00E5FF;
}

QTabBar::tab:hover:!selected {
    background-color: #222832;
    color: #FFFFFF;
}

QLineEdit, QSpinBox, QComboBox {
    background-color: #262C36;
    color: #FFFFFF;
    border: 1px solid #364050;
    border-radius: 6px;
    padding: 6px 10px;
    selection-background-color: #00E5FF;
    selection-color: #0B0E14;
}

QLineEdit:focus, QSpinBox:focus, QComboBox:focus {
    border: 1px solid #00E5FF;
}

QComboBox QAbstractItemView {
    background-color: #1B1F27;
    color: #E8EEF5;
    border: 1px solid #364050;
    selection-background-color: rgba(0, 229, 255, 0.25);
    selection-color: #00E5FF;
}

QCheckBox {
    spacing: 8px;
    color: #D8E0EC;
    background-color: transparent;
}

QCheckBox::indicator {
    width: 16px;
    height: 16px;
    border-radius: 4px;
    border: 1px solid #485468;
    background-color: #262C36;
}

QCheckBox::indicator:checked {
    background-color: #00E5FF;
    border-color: #00E5FF;
}

QPushButton#primaryButton {
    background-color: #00E5FF;
    color: #0B1218;
    border: none;
    border-radius: 7px;
    padding: 8px 16px;
    font-weight: 700;
}

QPushButton#primaryButton:hover {
    background-color: #33ECFF;
}

QPushButton#primaryButton:disabled {
    background-color: #2A3540;
    color: #6B768A;
}

QPushButton#secondaryButton {
    background-color: #262C36;
    color: #E8EEF5;
    border: 1px solid #394456;
    border-radius: 7px;
    padding: 7px 14px;
    font-weight: 600;
}

QPushButton#secondaryButton:hover {
    border-color: #00E5FF;
    color: #00E5FF;
}

QPushButton#secondaryButton:disabled {
    color: #647082;
    border-color: #262C36;
}

QPushButton#dangerButton {
    background-color: rgba(255, 82, 82, 0.16);
    color: #FF6B6B;
    border: 1px solid #FF5252;
    border-radius: 7px;
    padding: 7px 14px;
    font-weight: 700;
}

QPushButton#dangerButton:hover {
    background-color: rgba(255, 82, 82, 0.28);
    color: #FFFFFF;
}

QPushButton#dangerButton:disabled {
    background-color: #1E222A;
    color: #647082;
    border-color: #323946;
}

QProgressBar {
    background-color: #262C36;
    border: 1px solid #364050;
    border-radius: 5px;
    text-align: center;
    color: #FFFFFF;
    height: 18px;
}

QProgressBar::chunk {
    background-color: #00E5FF;
    border-radius: 4px;
}

QMenu {
    background-color: #1B1F27;
    color: #E8EEF5;
    border: 1px solid #364050;
}

QMenu::item:selected {
    background-color: rgba(0, 229, 255, 0.22);
    color: #00E5FF;
}
"""


def _notify_existing_instance() -> bool:
    """Checks if another ReaMix PC Companion instance is running and asks it to show its window."""
    sock = QLocalSocket()
    sock.connectToServer(SINGLE_INSTANCE_KEY)
    if sock.waitForConnected(250):
        sock.write(b"SHOW")
        sock.flush()
        sock.waitForBytesWritten(250)
        sock.disconnectFromServer()
        return True
    return False


def main() -> int:
    app = QApplication(sys.argv)
    app.setApplicationName("ReaMix PC Companion")
    app.setWindowIcon(load_companion_window_icon())
    app.setQuitOnLastWindowClosed(False)
    app.setStyleSheet(STUDIO_DARK_QSS)

    if _notify_existing_instance():
        return 0

    # Start single-instance local IPC server
    QLocalServer.removeServer(SINGLE_INSTANCE_KEY)
    ipc_server = QLocalServer()
    ipc_server.listen(SINGLE_INSTANCE_KEY)

    start_minimized = "--minimized" in sys.argv
    window = MainWindow(start_minimized=start_minimized)

    def _on_new_ipc_connection() -> None:
        client = ipc_server.nextPendingConnection()
        if client is not None:
            client.waitForReadyRead(200)
            client.readAll()
            client.disconnectFromServer()
        window.bring_to_front()

    ipc_server.newConnection.connect(_on_new_ipc_connection)

    if not start_minimized:
        window.show()

    exit_code = app.exec()
    ipc_server.close()
    return exit_code


if __name__ == "__main__":
    raise SystemExit(main())
