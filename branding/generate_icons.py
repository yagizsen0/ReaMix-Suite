"""
Unified ReaMix Logo & Multi-Platform Icon Generator.

Renders the master geometric studio-console emblem deterministically at 4x supersampled
resolution using Pillow + PyQt6 QPainter (matching branding/reamix_logo.svg identically)
and deploys every required icon asset across:
  1. branding/ (1024px & 512px PNGs + master SVG)
  2. Android APK (app/src/main/res/ adaptive XMLs, monochrome, mdpi..xxxhdpi PNGs, in-app logo)
  3. Windows PC Companion (pc_companion/assets/ multi-res .ico, 512px .png, 64px tray .png)
  4. www.biberzahi.com website (public/images/projects/reamix_logo.png & .svg)
"""

from __future__ import annotations

import math
import shutil
import sys
from pathlib import Path

from PIL import Image, ImageDraw
from PyQt6.QtCore import QPointF, QRectF, Qt
from PyQt6.QtGui import (
    QBrush,
    QColor,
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
ANDROID_RES = REPO_ROOT / "app" / "src" / "main" / "res"
PC_ASSETS = REPO_ROOT / "pc_companion" / "assets"
BIBERZAHI_WEB_PROJECTS = (
    REPO_ROOT.parent / "biberzahi-portfolio" / "public" / "images" / "projects"
)


def render_master_logo_qimage(size: int = 1024, circular_mask: bool = False, tray_boost: bool = False) -> QImage:
    """Renders the exact ReaMix master emblem at `size x size` with crisp Qt antialiasing."""
    img = QImage(size, size, QImage.Format.Format_ARGB32_Premultiplied)
    img.fill(Qt.GlobalColor.transparent)

    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)
    p.setRenderHint(QPainter.RenderHint.SmoothPixmapTransform, True)

    scale = size / 1024.0
    p.scale(scale, scale)

    if circular_mask:
        clip_path = QPainterPath()
        clip_path.addEllipse(QRectF(24, 24, 976, 976))
        p.setClipPath(clip_path)

    # 1. Rounded-square studio chassis
    bg_grad = QLinearGradient(0, 0, 1024, 1024)
    bg_grad.setColorAt(0.0, QColor("#1E242E"))
    bg_grad.setColorAt(0.5, QColor("#141820"))
    bg_grad.setColorAt(1.0, QColor("#0D1016"))

    rim_grad = QLinearGradient(0, 0, 1024, 1024)
    rim_grad.setColorAt(0.0, QColor("#3E4B5E"))
    rim_grad.setColorAt(0.45, QColor("#252C38"))
    rim_grad.setColorAt(1.0, QColor(0, 229, 255, 130))

    chassis_rect = QRectF(32, 32, 960, 960)
    chassis_radius = 480.0 if circular_mask else 216.0
    p.setBrush(QBrush(bg_grad))
    p.setPen(QPen(QBrush(rim_grad), 24.0 if tray_boost else 18.0))
    p.drawRoundedRect(chassis_rect, chassis_radius, chassis_radius)

    # 2. Subtle cyan radial ambient studio glow
    glow = QRadialGradient(QPointF(490, 470), 460)
    glow.setColorAt(0.0, QColor(0, 229, 255, 44))
    glow.setColorAt(0.7, QColor(0, 191, 165, 12))
    glow.setColorAt(1.0, QColor(0, 0, 0, 0))
    p.setBrush(QBrush(glow))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawRoundedRect(QRectF(56, 56, 912, 912), 456.0 if circular_mask else 192.0, 456.0 if circular_mask else 192.0)

    # 3. Left dB tick marks (skip at tiny tray sizes for cleaner silhouette)
    if not tray_boost:
        ticks = [
            (184, 268, 226, "#4B596E"),
            (198, 358, 226, "#4B596E"),
            (170, 446, 226, "#00E5FF"),
            (198, 538, 226, "#4B596E"),
            (184, 628, 226, "#4B596E"),
            (198, 718, 226, "#4B596E"),
        ]
        for x1, y, x2, col in ticks:
            p.setPen(QPen(QColor(col), 12.0, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
            p.drawLine(QPointF(x1, y), QPointF(x2, y))

    # 4. Recessed vertical fader slot
    p.setBrush(QBrush(QColor("#090C11")))
    p.setPen(QPen(QColor("#2B3444"), 8.0))
    p.drawRoundedRect(QRectF(318, 210, 60, 604), 30, 30)

    # 5. Illuminated cyan-to-teal active level bar
    fader_grad = QLinearGradient(348, 452, 348, 800)
    fader_grad.setColorAt(0.0, QColor("#00E5FF"))
    fader_grad.setColorAt(1.0, QColor("#00BFA5"))
    p.setBrush(QBrush(fader_grad))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawRoundedRect(QRectF(330, 452, 36, 348), 18, 18)

    # 6. Brushed metallic studio fader cap
    cap_grad = QLinearGradient(348, 382, 348, 510)
    cap_grad.setColorAt(0.0, QColor("#F2F6FA"))
    cap_grad.setColorAt(0.48, QColor("#CFD8E3"))
    cap_grad.setColorAt(0.52, QColor("#AAB6C5"))
    cap_grad.setColorAt(1.0, QColor("#DCE4EE"))
    p.setBrush(QBrush(cap_grad))
    p.setPen(QPen(QColor("#0D1118"), 10.0))
    p.drawRoundedRect(QRectF(248, 382, 200, 128), 26, 26)

    # Center unity groove + cyan indicator
    p.setPen(Qt.PenStyle.NoPen)
    p.setBrush(QBrush(QColor("#111318")))
    p.drawRoundedRect(QRectF(268, 438, 160, 16), 8, 8)
    p.setBrush(QBrush(QColor("#00E5FF")))
    p.drawRoundedRect(QRectF(294, 442, 108, 8), 4, 4)

    # 7. Dual cyan-teal wireless/audio signal arcs radiating right
    arc_grad = QLinearGradient(500, 240, 820, 680)
    arc_grad.setColorAt(0.0, QColor("#00E5FF"))
    arc_grad.setColorAt(1.0, QColor("#00BFA5"))

    arc_w = 54.0 if tray_boost else 46.0
    pen_inner = QPen(QBrush(arc_grad), arc_w, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap)
    p.setPen(pen_inner)
    p.setBrush(Qt.BrushStyle.NoBrush)

    # Inner arc centered around (374, 430), radius 196, angle -36..+36 deg
    r1 = 196.0
    p.drawArc(QRectF(374 - r1, 430 - r1, r1 * 2, r1 * 2), int(-36 * 16), int(72 * 16))

    # Outer arc centered around (374, 430), radius 312, angle -37..+37 deg
    r2 = 312.0
    arc_grad2 = QLinearGradient(560, 210, 840, 640)
    arc_grad2.setColorAt(0.0, QColor(0, 229, 255, 228))
    arc_grad2.setColorAt(1.0, QColor(0, 191, 165, 228))
    pen_outer = QPen(QBrush(arc_grad2), arc_w, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap)
    p.setPen(pen_outer)
    p.drawArc(QRectF(374 - r2, 430 - r2, r2 * 2, r2 * 2), int(-37 * 16), int(74 * 16))

    # 8. Lower-right studio VU signal bars (clean breathing room beneath signal arcs)
    p.setPen(Qt.PenStyle.NoPen)
    p.setBrush(QBrush(QColor("#00E676")))
    p.drawRoundedRect(QRectF(532, 740, 52, 68), 14, 14)
    p.setBrush(QBrush(QColor("#00BFA5")))
    p.drawRoundedRect(QRectF(612, 704, 52, 104), 14, 14)
    p.setBrush(QBrush(QColor("#00E5FF")))
    p.drawRoundedRect(QRectF(692, 668, 52, 140), 14, 14)

    p.end()
    return img


def qimage_to_pil(qimg: QImage) -> Image.Image:
    converted = qimg.convertToFormat(QImage.Format.Format_RGBA8888)
    ptr = converted.bits()
    ptr.setsize(converted.sizeInBytes())
    return Image.frombytes("RGBA", (converted.width(), converted.height()), bytes(ptr))


def write_android_adaptive_vectors() -> None:
    """Writes Android adaptive icon XML layers (background, safe-zone foreground, monochrome)."""
    bg_xml = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="0"
                android:startY="0"
                android:endX="108"
                android:endY="108">
                <item android:offset="0.0" android:color="#1E242E" />
                <item android:offset="0.5" android:color="#141820" />
                <item android:offset="1.0" android:color="#0D1016" />
            </gradient>
        </aapt:attr>
    </path>
    <path
        android:fillColor="#00E5FF"
        android:fillAlpha="0.10"
        android:pathData="M54,18a36,36 0,1 0,0 72a36,36 0,1 0,0 -72z" />
</vector>
"""

    # Safe-zone compliant (all artwork comfortably within center 66x66dp of 108x108dp viewport: 21..87)
    fg_xml = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <!-- Subtle dB ticks left of fader -->
    <path
        android:strokeColor="#4B596E"
        android:strokeWidth="1.2"
        android:strokeLineCap="round"
        android:pathData="M29,34h3.5 M30,42h2.5 M30,58h2.5 M29,66h3.5 M30,74h2.5" />
    <path
        android:strokeColor="#00E5FF"
        android:strokeWidth="1.4"
        android:strokeLineCap="round"
        android:pathData="M28,50h4.5" />

    <!-- Recessed vertical fader track -->
    <path
        android:fillColor="#090C11"
        android:strokeColor="#2B3444"
        android:strokeWidth="0.9"
        android:pathData="M40.5,27h5a2.5,2.5 0,0 1,2.5 2.5v49a2.5,2.5 0,0 1,-2.5 2.5h-5a2.5,2.5 0,0 1,-2.5 -2.5v-49a2.5,2.5 0,0 1,2.5 -2.5z" />

    <!-- Cyan-to-Teal illuminated level bar -->
    <path android:pathData="M41.5,50h3a1.5,1.5 0,0 1,1.5 1.5v27a1.5,1.5 0,0 1,-1.5 1.5h-3a1.5,1.5 0,0 1,-1.5 -1.5v-27a1.5,1.5 0,0 1,1.5 -1.5z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="43"
                android:startY="50"
                android:endX="43"
                android:endY="80">
                <item android:offset="0.0" android:color="#00E5FF" />
                <item android:offset="1.0" android:color="#00BFA5" />
            </gradient>
        </aapt:attr>
    </path>

    <!-- Brushed metallic fader cap -->
    <path
        android:strokeColor="#0D1118"
        android:strokeWidth="1.0"
        android:pathData="M35.5,43.5h15a2.5,2.5 0,0 1,2.5 2.5v7.5a2.5,2.5 0,0 1,-2.5 2.5h-15a2.5,2.5 0,0 1,-2.5 -2.5v-7.5a2.5,2.5 0,0 1,2.5 -2.5z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="43"
                android:startY="43.5"
                android:endX="43"
                android:endY="56">
                <item android:offset="0.0" android:color="#F2F6FA" />
                <item android:offset="0.5" android:color="#C9D3DF" />
                <item android:offset="1.0" android:color="#DCE4EE" />
            </gradient>
        </aapt:attr>
    </path>

    <!-- Fader cap unity center line -->
    <path
        android:fillColor="#111318"
        android:pathData="M35.5,49h15v1.6h-15z" />
    <path
        android:fillColor="#00E5FF"
        android:pathData="M38,49.4h10v0.8h-10z" />

    <!-- Dual geometric cyan-teal signal arcs -->
    <path
        android:strokeWidth="3.8"
        android:strokeLineCap="round"
        android:pathData="M57.5,39 A15.5,15.5 0,0 1,57.5 60.5">
        <aapt:attr name="android:strokeColor">
            <gradient
                android:type="linear"
                android:startX="56"
                android:startY="38"
                android:endX="72"
                android:endY="62">
                <item android:offset="0.0" android:color="#00E5FF" />
                <item android:offset="1.0" android:color="#00BFA5" />
            </gradient>
        </aapt:attr>
    </path>
    <path
        android:strokeWidth="3.8"
        android:strokeLineCap="round"
        android:pathData="M65.5,32 A24.5,24.5 0,0 1,65.5 67.5">
        <aapt:attr name="android:strokeColor">
            <gradient
                android:type="linear"
                android:startX="64"
                android:startY="31"
                android:endX="82"
                android:endY="68">
                <item android:offset="0.0" android:color="#00E5FF" />
                <item android:offset="1.0" android:color="#00BFA5" />
            </gradient>
        </aapt:attr>
    </path>

    <!-- Lower-right VU bars -->
    <path
        android:fillColor="#00E676"
        android:pathData="M58.5,73.5h3a1,1 0,0 1,1 1v5a1,1 0,0 1,-1 1h-3a1,1 0,0 1,-1 -1v-5a1,1 0,0 1,1 -1z" />
    <path
        android:fillColor="#00BFA5"
        android:pathData="M65.5,70h3a1,1 0,0 1,1 1v8.5a1,1 0,0 1,-1 1h-3a1,1 0,0 1,-1 -1v-8.5a1,1 0,0 1,1 -1z" />
    <path
        android:fillColor="#00E5FF"
        android:pathData="M72.5,66.5h3a1,1 0,0 1,1 1v12a1,1 0,0 1,-1 1h-3a1,1 0,0 1,-1 -1v-12a1,1 0,0 1,1 -1z" />
</vector>
"""

    mono_xml = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <!-- Fader track -->
    <path
        android:strokeColor="#FFFFFF"
        android:strokeWidth="3.2"
        android:strokeLineCap="round"
        android:pathData="M43,29v12 M43,58v20" />
    <!-- Fader cap -->
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M35.5,43.5h15a2.5,2.5 0,0 1,2.5 2.5v7.5a2.5,2.5 0,0 1,-2.5 2.5h-15a2.5,2.5 0,0 1,-2.5 -2.5v-7.5a2.5,2.5 0,0 1,2.5 -2.5z" />
    <!-- Signal arcs -->
    <path
        android:strokeColor="#FFFFFF"
        android:strokeWidth="3.8"
        android:strokeLineCap="round"
        android:pathData="M57.5,39 A15.5,15.5 0,0 1,57.5 60.5" />
    <path
        android:strokeColor="#FFFFFF"
        android:strokeWidth="3.8"
        android:strokeLineCap="round"
        android:pathData="M65.5,32 A24.5,24.5 0,0 1,65.5 67.5" />
    <!-- VU bars -->
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M58,73.5h4v7h-4z M65,70h4v10.5h-4z M72,66.5h4v14h-4z" />
</vector>
"""

    adaptive_xml = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
"""

    (ANDROID_RES / "drawable").mkdir(parents=True, exist_ok=True)
    (ANDROID_RES / "mipmap-anydpi-v26").mkdir(parents=True, exist_ok=True)

    (ANDROID_RES / "drawable" / "ic_launcher_background.xml").write_text(bg_xml, encoding="utf-8")
    (ANDROID_RES / "drawable" / "ic_launcher_foreground.xml").write_text(fg_xml, encoding="utf-8")
    (ANDROID_RES / "drawable" / "ic_launcher_monochrome.xml").write_text(mono_xml, encoding="utf-8")
    (ANDROID_RES / "mipmap-anydpi-v26" / "ic_launcher.xml").write_text(adaptive_xml, encoding="utf-8")
    (ANDROID_RES / "mipmap-anydpi-v26" / "ic_launcher_round.xml").write_text(adaptive_xml, encoding="utf-8")


def main() -> int:
    app = QGuiApplication(sys.argv)
    BRANDING_DIR.mkdir(parents=True, exist_ok=True)
    PC_ASSETS.mkdir(parents=True, exist_ok=True)

    # 1. Master 1024px & 512px PNGs
    master_1024 = qimage_to_pil(render_master_logo_qimage(1024, circular_mask=False))
    master_round_1024 = qimage_to_pil(render_master_logo_qimage(1024, circular_mask=True))
    tray_512 = qimage_to_pil(render_master_logo_qimage(512, circular_mask=False, tray_boost=True))

    master_1024.save(BRANDING_DIR / "reamix_logo_1024.png", "PNG", optimize=True)
    master_512 = master_1024.resize((512, 512), Image.Resampling.LANCZOS)
    master_512.save(BRANDING_DIR / "reamix_logo.png", "PNG", optimize=True)

    # 2. Android Adaptive Icons + PNG Fallbacks (mdpi..xxxhdpi) + in-app drawable
    write_android_adaptive_vectors()

    android_densities = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, px in android_densities.items():
        out_dir = ANDROID_RES / folder
        out_dir.mkdir(parents=True, exist_ok=True)
        master_1024.resize((px, px), Image.Resampling.LANCZOS).save(out_dir / "ic_launcher.png", "PNG", optimize=True)
        master_round_1024.resize((px, px), Image.Resampling.LANCZOS).save(
            out_dir / "ic_launcher_round.png", "PNG", optimize=True
        )

    nodpi_dir = ANDROID_RES / "drawable-nodpi"
    nodpi_dir.mkdir(parents=True, exist_ok=True)
    master_1024.resize((256, 256), Image.Resampling.LANCZOS).save(
        nodpi_dir / "reamix_logo.png", "PNG", optimize=True
    )

    # 3. Windows PC Companion assets: multi-resolution .ico (16..256), 512px .png, 64px tray .png
    ico_sizes = [(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)]
    master_1024.save(PC_ASSETS / "reamix_logo.ico", format="ICO", sizes=ico_sizes)
    master_512.save(PC_ASSETS / "reamix_logo.png", "PNG", optimize=True)
    tray_512.resize((64, 64), Image.Resampling.LANCZOS).save(PC_ASSETS / "reamix_tray.png", "PNG", optimize=True)

    # 4. Website assets (www.biberzahi.com)
    if BIBERZAHI_WEB_PROJECTS.parent.parent.exists():
        BIBERZAHI_WEB_PROJECTS.mkdir(parents=True, exist_ok=True)
        master_512.save(BIBERZAHI_WEB_PROJECTS / "reamix_logo.png", "PNG", optimize=True)
        svg_src = BRANDING_DIR / "reamix_logo.svg"
        if svg_src.is_file():
            shutil.copy2(svg_src, BIBERZAHI_WEB_PROJECTS / "reamix_logo.svg")

    print("GENERATED_ALL_ICONS_OK")
    print(f"  Master PNG:  {BRANDING_DIR / 'reamix_logo.png'}")
    print(f"  Windows ICO: {PC_ASSETS / 'reamix_logo.ico'}")
    print(f"  Android res: {ANDROID_RES}")
    print(f"  Web assets:  {BIBERZAHI_WEB_PROJECTS}")
    del app
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
