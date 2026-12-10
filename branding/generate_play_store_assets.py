"""
Google Play Console Graphic Asset Generator for ReaMix Remote.

Produces ready-to-upload Play Console assets inside branding/play_store/:
  - ic_play_store_512.png        (512x512 32-bit PNG, unified ReaMix logo)
  - feature_graphic_1024x500.png (1024x500 32-bit studio-dark Play Store banner)
  - screenshots/phone/           (1440x810 landscape phone screenshots)
  - screenshots/tablet/          (1920x1200 16:10 studio-framed tablet screenshots)
"""

from __future__ import annotations

import shutil
import sys
from pathlib import Path

from PIL import Image
from PyQt6.QtCore import QPointF, QRectF, Qt
from PyQt6.QtGui import (
    QBrush,
    QColor,
    QFont,
    QFontDatabase,
    QGuiApplication,
    QImage,
    QLinearGradient,
    QPainter,
    QPainterPath,
    QPen,
    QRadialGradient,
)

REPO_ROOT = Path(__file__).resolve().parent.parent
BRANDING_DIR = REPO_ROOT / "branding"
SHOTS_SRC = BRANDING_DIR / "screenshots"
PLAY_DIR = BRANDING_DIR / "play_store"
PHONE_DIR = PLAY_DIR / "screenshots" / "phone"
TABLET_DIR = PLAY_DIR / "screenshots" / "tablet"


def register_windows_fonts() -> None:
    fonts_dir = Path(r"C:\Windows\Fonts")
    for fname in ("segoeui.ttf", "segoeuib.ttf", "seguisb.ttf", "consola.ttf", "consolab.ttf"):
        fpath = fonts_dir / fname
        if fpath.is_file():
            QFontDatabase.addApplicationFont(str(fpath))


def qfont(size: int, bold: bool = False, mono: bool = False) -> QFont:
    f = QFont("Consolas" if mono else "Segoe UI", size)
    f.setWeight(QFont.Weight.Bold if bold else QFont.Weight.Medium)
    return f


def generate_play_icon() -> Path:
    src = BRANDING_DIR / "reamix_logo_1024.png"
    if not src.is_file():
        src = BRANDING_DIR / "reamix_logo.png"
    out = PLAY_DIR / "ic_play_store_512.png"
    img = Image.open(src).convert("RGBA").resize((512, 512), Image.Resampling.LANCZOS)
    img.save(out, "PNG", optimize=True)
    print(f"GENERATED: {out} (512x512 RGBA)")
    return out


def generate_feature_graphic() -> Path:
    W, H = 1024, 500
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(QColor("#0D1016"))
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)
    p.setRenderHint(QPainter.RenderHint.SmoothPixmapTransform, True)

    # Background deep studio gradient + subtle cyan radial ambient glow
    bg_grad = QLinearGradient(0, 0, W, H)
    bg_grad.setColorAt(0.0, QColor("#0B0D12"))
    bg_grad.setColorAt(0.55, QColor("#121722"))
    bg_grad.setColorAt(1.0, QColor("#0B0E14"))
    p.fillRect(0, 0, W, H, bg_grad)

    glow1 = QRadialGradient(QPointF(210, 210), 340)
    glow1.setColorAt(0.0, QColor(0, 229, 255, 42))
    glow1.setColorAt(1.0, QColor(0, 229, 255, 0))
    p.fillRect(0, 0, W, H, glow1)

    glow2 = QRadialGradient(QPointF(830, 320), 360)
    glow2.setColorAt(0.0, QColor(0, 191, 165, 36))
    glow2.setColorAt(1.0, QColor(0, 191, 165, 0))
    p.fillRect(0, 0, W, H, glow2)

    # Subtle console engineering grid lines
    p.setPen(QPen(QColor(255, 255, 255, 11), 1.0))
    for gx in range(0, W, 48):
        p.drawLine(gx, 0, gx, H)
    for gy in range(0, H, 48):
        p.drawLine(0, gy, W, gy)

    # Top-left accent rail
    rail_grad = QLinearGradient(0, 0, W, 0)
    rail_grad.setColorAt(0.0, QColor("#00E5FF"))
    rail_grad.setColorAt(0.45, QColor("#00BFA5"))
    rail_grad.setColorAt(1.0, QColor(0, 191, 165, 0))
    p.fillRect(0, 0, W, 4, rail_grad)

    # --- Left Column: Unified Logo + Title + Tagline + Feature Pills ---
    logo_path = BRANDING_DIR / "reamix_logo.png"
    if logo_path.is_file():
        logo_q = QImage(str(logo_path)).scaled(
            84, 84, Qt.AspectRatioMode.KeepAspectRatio, Qt.TransformationMode.SmoothTransformation
        )
        # Subtle cyan bezel behind logo
        p.setBrush(QBrush(QColor("#141923")))
        p.setPen(QPen(QColor(0, 229, 255, 115), 1.6))
        p.drawRoundedRect(QRectF(48, 56, 94, 94), 18, 18)
        p.drawImage(QPointF(53, 61), logo_q)

    # Publisher kicker
    p.setPen(QColor("#00E5FF"))
    p.setFont(qfont(10, True, True))
    p.drawText(QRectF(158, 66, 360, 22), Qt.AlignmentFlag.AlignVCenter, "BIBERZAHI RECORDS  •  COCKOS REAPER")

    # Main Title
    p.setPen(QColor("#FFFFFF"))
    p.setFont(qfont(34, True))
    p.drawText(QRectF(156, 86, 400, 56), Qt.AlignmentFlag.AlignVCenter, "ReaMix Remote")

    # Tagline
    p.setPen(QColor("#DCE4F0"))
    p.setFont(qfont(17, True))
    p.drawText(QRectF(50, 174, 460, 34), Qt.AlignmentFlag.AlignVCenter, "Wireless & USB Studio Mixer for REAPER")

    # Sub-description
    p.setPen(QColor("#96A4B8"))
    p.setFont(qfont(11, False))
    p.drawText(
        QRectF(50, 214, 445, 76),
        Qt.TextFlag.TextWordWrap,
        "Multi-touch console faders, live peak-hold VU meters, desktop-calibrated ReaEQ graph, timeline scrubbing, audio/MIDI input routing & 1-second QR pairing.",
    )

    # Studio Feature Chips (2x2 clean grid)
    chips = [
        ("MULTI-TOUCH MIXER", "#00E5FF"),
        ("LIVE REAEQ & FX", "#00E676"),
        ("TIMELINE & LOOP", "#FFB300"),
        ("WI-FI QR & USB ~3ms", "#00E5FF"),
    ]
    cx0, cy0 = 50.0, 312.0
    for idx, (label, hex_col) in enumerate(chips):
        col = QColor(hex_col)
        bx = cx0 + (idx % 2) * 204.0
        by = cy0 + (idx // 2) * 44.0
        p.setBrush(QBrush(QColor(col.red(), col.green(), col.blue(), 26)))
        p.setPen(QPen(QColor(col.red(), col.green(), col.blue(), 135), 1.3))
        p.drawRoundedRect(QRectF(bx, by, 192, 34), 7, 7)
        p.setBrush(QBrush(col))
        p.setPen(Qt.PenStyle.NoPen)
        p.drawEllipse(QPointF(bx + 15, by + 17), 3.8, 3.8)
        p.setPen(QColor("#EAF2FA"))
        p.setFont(qfont(9, True, True))
        p.drawText(QRectF(bx + 26, by, 160, 34), Qt.AlignmentFlag.AlignVCenter, label)

    # Bottom mini footer badge
    p.setPen(QColor("#6E7C92"))
    p.setFont(qfont(9, True, True))
    p.drawText(QRectF(50, 446, 440, 24), Qt.AlignmentFlag.AlignVCenter, "ANDROID 8.0+  •  ZERO ADS  •  LOCAL LAN & USB ONLY")

    # --- Right Column: Layered Framed Preview of Real Mixer + ReaEQ Screens ---
    def draw_device_preview(shot_file: Path, rect: QRectF, angle: float, accent: QColor) -> None:
        if not shot_file.is_file():
            return
        p.save()
        center = rect.center()
        p.translate(center)
        p.rotate(angle)
        local = QRectF(-rect.width() / 2, -rect.height() / 2, rect.width(), rect.height())

        # Drop shadow
        p.setBrush(QBrush(QColor(0, 0, 0, 145)))
        p.setPen(Qt.PenStyle.NoPen)
        p.drawRoundedRect(local.translated(8, 12), 14, 14)

        # Device bezel
        p.setBrush(QBrush(QColor("#1A202B")))
        p.setPen(QPen(accent, 2.0))
        p.drawRoundedRect(local, 14, 14)

        # Clipped screenshot inside bezel
        inner = local.adjusted(7, 7, -7, -7)
        clip = QPainterPath()
        clip.addRoundedRect(inner, 9, 9)
        p.setClipPath(clip)
        shot_q = QImage(str(shot_file)).scaled(
            int(inner.width() * 2),
            int(inner.height() * 2),
            Qt.AspectRatioMode.KeepAspectRatioByExpanding,
            Qt.TransformationMode.SmoothTransformation,
        )
        p.drawImage(inner, shot_q)
        p.restore()

    # Back card: Live ReaEQ graph (top-right, slight tilt)
    draw_device_preview(
        SHOTS_SRC / "android-reaeq.png",
        QRectF(535, 36, 448, 252),
        angle=-2.8,
        accent=QColor(0, 230, 118, 175),
    )
    # Front card: Studio Mixer Console (lower-right, slight counter tilt)
    draw_device_preview(
        SHOTS_SRC / "android-mixer.png",
        QRectF(508, 212, 476, 268),
        angle=2.0,
        accent=QColor(0, 229, 255, 220),
    )

    p.end()
    out = PLAY_DIR / "feature_graphic_1024x500.png"
    img.save(str(out), "PNG")
    # Re-save via Pillow optimize
    Image.open(out).convert("RGB").save(out, "PNG", optimize=True)
    print(f"GENERATED: {out} (1024x500)")
    return out


def organize_screenshots() -> None:
    PHONE_DIR.mkdir(parents=True, exist_ok=True)
    TABLET_DIR.mkdir(parents=True, exist_ok=True)

    mapping = [
        ("android-mixer.png", "01-mixer.png", "01-mixer-tablet.png", "Studio Mixer Console  •  Multi-Touch Faders & Live VU Meters"),
        ("android-reaeq.png", "02-reaeq.png", "02-reaeq-tablet.png", "Live ReaEQ Frequency Graph  •  Add/Delete Band & FX Control"),
        ("android-timeline.png", "03-timeline.png", "03-timeline-tablet.png", "Interactive Arrangement Timeline  •  Markers, Regions & Loop"),
        ("android-inputs-qr.png", "04-inputs-qr.png", "04-inputs-qr-tablet.png", "Audio/MIDI Input Selection  •  1-Second QR & USB Pairing"),
    ]

    for src_name, phone_name, tablet_name, caption in mapping:
        src_path = SHOTS_SRC / src_name
        if not src_path.is_file():
            raise FileNotFoundError(f"Missing source screenshot: {src_path}")

        # 1. Phone screenshot (direct 1440x810 16:9 PNG)
        phone_out = PHONE_DIR / phone_name
        shutil.copy2(src_path, phone_out)
        print(f"COPIED PHONE SHOT: {phone_out}")

        # 2. Tablet screenshot (1920x1200 16:10 studio-framed Play Store tablet slot)
        TW, TH = 1920, 1200
        timg = QImage(TW, TH, QImage.Format.Format_ARGB32)
        timg.fill(QColor("#0B0E14"))
        p = QPainter(timg)
        p.setRenderHint(QPainter.RenderHint.Antialiasing, True)
        p.setRenderHint(QPainter.RenderHint.SmoothPixmapTransform, True)

        bg_g = QLinearGradient(0, 0, TW, TH)
        bg_g.setColorAt(0.0, QColor("#0B0E14"))
        bg_g.setColorAt(1.0, QColor("#141A26"))
        p.fillRect(0, 0, TW, TH, bg_g)

        # Header caption bar
        p.setPen(QColor("#00E5FF"))
        p.setFont(qfont(14, True, True))
        p.drawText(QRectF(72, 34, TW - 144, 30), Qt.AlignmentFlag.AlignCenter, "REAMIX REMOTE FOR COCKOS REAPER")
        p.setPen(QColor("#EEF3F8"))
        p.setFont(qfont(26, True))
        p.drawText(QRectF(72, 66, TW - 144, 46), Qt.AlignmentFlag.AlignCenter, caption)

        # Framed 16:9 tablet viewport (1728x972 centered)
        fw, fh = 1728.0, 972.0
        fx, fy = (TW - fw) / 2.0, 146.0
        bezel = QRectF(fx - 12, fy - 12, fw + 24, fh + 24)
        p.setBrush(QBrush(QColor("#1A212D")))
        p.setPen(QPen(QColor(0, 229, 255, 130), 2.5))
        p.drawRoundedRect(bezel, 22, 22)

        inner = QRectF(fx, fy, fw, fh)
        clip = QPainterPath()
        clip.addRoundedRect(inner, 14, 14)
        p.setClipPath(clip)
        shot_q = QImage(str(src_path)).scaled(
            int(fw), int(fh), Qt.AspectRatioMode.KeepAspectRatio, Qt.TransformationMode.SmoothTransformation
        )
        p.drawImage(inner, shot_q)
        p.end()

        tablet_out = TABLET_DIR / tablet_name
        timg.save(str(tablet_out), "PNG")
        Image.open(tablet_out).convert("RGB").save(tablet_out, "PNG", optimize=True)
        print(f"GENERATED TABLET SHOT: {tablet_out} (1920x1200)")


def main() -> int:
    PLAY_DIR.mkdir(parents=True, exist_ok=True)
    app = QGuiApplication(sys.argv)
    register_windows_fonts()
    generate_play_icon()
    generate_feature_graphic()
    organize_screenshots()
    del app
    print("PLAY_STORE_ASSETS_OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
