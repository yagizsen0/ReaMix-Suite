"""QR code payload builder and high-contrast QPixmap renderer for ReaMix Quick-Connect."""

from __future__ import annotations

import io
from urllib.parse import quote

import qrcode
from PIL import Image


def build_connect_uri(
    host: str,
    port: int = 8080,
    username: str = "",
    password: str = "",
    usb_port: int | None = None,
) -> str:
    """
    Builds canonical ReaMix Quick-Connect URI:
    reamix://connect?host=<ip>&port=<port>&user=<urlEncodedUser>&pass=<urlEncodedPass>&usbPort=<port>
    """
    clean_host = host.strip()
    safe_port = max(1, min(65535, int(port)))
    safe_usb_port = max(1, min(65535, int(usb_port if usb_port is not None else safe_port)))
    encoded_host = quote(clean_host, safe=".:[]")
    encoded_user = quote(username.strip(), safe="")
    encoded_pass = quote(password, safe="")
    return (
        f"reamix://connect?host={encoded_host}&port={safe_port}"
        f"&user={encoded_user}&pass={encoded_pass}&usbPort={safe_usb_port}"
    )


def generate_qr_pil_image(payload: str, box_size: int = 8, border: int = 3) -> Image.Image:
    """Generates a crisp high-contrast black-on-white QR code PIL Image."""
    qr = qrcode.QRCode(
        version=None,
        error_correction=qrcode.constants.ERROR_CORRECT_M,
        box_size=box_size,
        border=border,
    )
    qr.add_data(payload)
    qr.make(fit=True)
    img = qr.make_image(fill_color="#0B0E14", back_color="#FFFFFF")
    return img.convert("RGB")


def generate_qr_qpixmap(payload: str, target_size_px: int = 230):
    """Generates a scaled high-contrast PyQt6 QPixmap ready for display in a QLabel."""
    from PyQt6.QtCore import Qt
    from PyQt6.QtGui import QPixmap

    pil_img = generate_qr_pil_image(payload)
    buf = io.BytesIO()
    pil_img.save(buf, format="PNG")
    pixmap = QPixmap()
    pixmap.loadFromData(buf.getvalue(), "PNG")
    return pixmap.scaled(
        target_size_px,
        target_size_px,
        Qt.AspectRatioMode.KeepAspectRatio,
        Qt.TransformationMode.FastTransformation,
    )
