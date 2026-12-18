"""
Pixel-Accurate High-Resolution Android UI Screenshot Renderer for ReaMix Remote v2.0.0.

Faithfully renders the v2.0.0 Analog Studio Mixing Console (SSL / Neve / API hardware aesthetic)
using the exact StudioColors palette from ui/theme/Theme.kt & ui/theme/AnalogHardware.kt
and exact RBJ EQ biquad transfer math from EqMath.kt:
  - android-mixer.png
  - android-reaeq.png
  - android-timeline.png
  - android-inputs-qr.png
"""

from __future__ import annotations

import math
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
OUT_DIR = REPO_ROOT / "branding" / "screenshots"
DOCS_IMG_DIR = REPO_ROOT / "docs" / "images"
WEB_SHOTS_DIR = (
    REPO_ROOT.parent / "biberzahi-portfolio" / "public" / "images" / "projects" / "screenshots"
)

# Exact v2.0.0 Analog Studio Console Palette (ui/theme/Theme.kt)
BG = QColor("#14161A")
CHASSIS_HI = QColor("#2D3138")
CHASSIS_MID = QColor("#22252A")
STRIP = QColor("#1A1D21")
MASTER_WELL = QColor("#1F2228")
ELEV = QColor("#262A31")
BORDER = QColor("#343942")
OUTER_SHADOW = QColor("#0B0C0E")
SLOT = QColor("#090A0C")

WALNUT_HI = QColor("#5D3824")
WALNUT_MID = QColor("#4A2C1D")
WALNUT_DARK = QColor("#2E1910")
WALNUT_EDGE = QColor("#1C0E08")
BRASS = QColor("#8B6B3F")

TXT_PRI = QColor("#E6E2D8")
TXT_SEC = QColor("#A8ACB4")
TXT_MUT = QColor("#6E737D")

CYAN = QColor("#29B6F6")
PHOSPHOR = QColor("#26E5C8")
GREEN = QColor("#00E676")
AMBER = QColor("#FFB300")
LED_AMBER = QColor("#FFB74D")
RED = QColor("#E53935")
CRIMSON = QColor("#FF1744")

METER_GREEN_OFF = QColor("#1A261E")
METER_YELLOW_OFF = QColor("#292416")
METER_RED_OFF = QColor("#2B1618")


def font(size: int | float, bold: bool = False, mono: bool = False) -> QFont:
    f = QFont("Consolas" if mono else "Segoe UI", int(round(size)))
    f.setWeight(QFont.Weight.Bold if bold else QFont.Weight.Medium)
    return f


def draw_rounded_box(
    p: QPainter,
    rect: QRectF,
    radius: float,
    fill: QColor | QBrush,
    border: QColor | None = None,
    border_w: float = 1.4,
) -> None:
    p.setBrush(QBrush(fill) if isinstance(fill, QColor) else fill)
    if border is not None:
        p.setPen(QPen(border, border_w))
    else:
        p.setPen(Qt.PenStyle.NoPen)
    p.drawRoundedRect(rect, radius, radius)


def draw_brushed_metal(
    p: QPainter,
    rect: QRectF,
    radius: float = 7.0,
    top_col: QColor = CHASSIS_HI,
    mid_col: QColor = CHASSIS_MID,
    bot_col: QColor = STRIP,
    accent_border: QColor | None = None,
) -> None:
    grad = QLinearGradient(rect.left(), rect.top(), rect.left(), rect.bottom())
    grad.setColorAt(0.0, top_col)
    grad.setColorAt(0.28, mid_col)
    grad.setColorAt(1.0, bot_col)
    draw_rounded_box(p, rect, radius, QBrush(grad))

    # Subtle brushed aluminum horizontal sheen
    p.save()
    clip_path = QPainterPath()
    clip_path.addRoundedRect(rect, radius, radius)
    p.setClipPath(clip_path)
    p.setPen(QPen(QColor(255, 255, 255, 5), 1.0))
    y = rect.top() + 3.0
    step = 6.0
    while y < rect.bottom():
        p.drawLine(QPointF(rect.left() + 1, y), QPointF(rect.right() - 1, y))
        y += step
    p.restore()

    # Engraved top metallic highlight & bottom outer shadow
    hi_col = QColor(accent_border if accent_border is not None else BORDER)
    hi_col.setAlpha(215 if accent_border is not None else 185)
    p.setPen(QPen(hi_col, 1.2))
    p.drawLine(QPointF(rect.left() + radius, rect.top() + 0.8), QPointF(rect.right() - radius, rect.top() + 0.8))

    p.setPen(QPen(QColor(11, 12, 14, 235), 1.5))
    p.drawLine(QPointF(rect.left() + radius, rect.bottom() - 0.8), QPointF(rect.right() - radius, rect.bottom() - 0.8))

    # Outer metallic seam
    bdr = accent_border if accent_border is not None else QColor(52, 57, 66, 200)
    p.setBrush(Qt.BrushStyle.NoBrush)
    p.setPen(QPen(bdr, 1.8 if accent_border is not None else 1.1))
    p.drawRoundedRect(rect, radius, radius)


def draw_recessed_glass(
    p: QPainter,
    rect: QRectF,
    radius: float = 5.5,
    border: QColor = BORDER,
    border_w: float = 1.2,
) -> None:
    grad = QLinearGradient(rect.left(), rect.top(), rect.left(), rect.bottom())
    grad.setColorAt(0.0, QColor("#050608"))
    grad.setColorAt(0.55, SLOT)
    grad.setColorAt(1.0, QColor("#101318"))
    draw_rounded_box(p, rect, radius, QBrush(grad), border, border_w)
    # Subtle glass top reflection
    p.setPen(QPen(QColor(255, 255, 255, 16), 1.0))
    p.drawLine(QPointF(rect.left() + radius, rect.top() + 2.0), QPointF(rect.right() - radius, rect.top() + 2.0))


def draw_walnut_cheek(p: QPainter, rect: QRectF, is_left: bool) -> None:
    grad = QLinearGradient(rect.left(), rect.top(), rect.right(), rect.top())
    if is_left:
        grad.setColorAt(0.00, WALNUT_EDGE)
        grad.setColorAt(0.32, WALNUT_HI)
        grad.setColorAt(0.72, WALNUT_MID)
        grad.setColorAt(0.92, WALNUT_DARK)
        grad.setColorAt(1.00, OUTER_SHADOW)
    else:
        grad.setColorAt(0.00, OUTER_SHADOW)
        grad.setColorAt(0.08, WALNUT_DARK)
        grad.setColorAt(0.28, WALNUT_MID)
        grad.setColorAt(0.68, WALNUT_HI)
        grad.setColorAt(1.00, WALNUT_EDGE)
    p.setBrush(QBrush(grad))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawRect(rect)

    # Organic vertical woodgrain lines
    for idx, frac in enumerate((0.22, 0.44, 0.63, 0.81)):
        gx = rect.left() + rect.width() * frac
        col = QColor(28, 14, 8, 115) if idx % 2 == 0 else QColor(139, 107, 63, 45)
        p.setPen(QPen(col, 1.1))
        p.drawLine(QPointF(gx, rect.top()), QPointF(gx, rect.bottom()))

    # Inner brass-tinted bevel seam
    seam_x = rect.right() - 1.0 if is_left else rect.left() + 1.0
    p.setPen(QPen(QColor(139, 107, 63, 95), 1.2))
    p.drawLine(QPointF(seam_x, rect.top()), QPointF(seam_x, rect.bottom()))


def draw_hex_screw(p: QPainter, cx: float, cy: float, r: float = 4.5) -> None:
    p.setPen(Qt.PenStyle.NoPen)
    p.setBrush(QBrush(OUTER_SHADOW))
    p.drawEllipse(QPointF(cx, cy), r, r)
    grad = QLinearGradient(cx - r, cy - r, cx + r, cy + r)
    grad.setColorAt(0.0, QColor("#747A86"))
    grad.setColorAt(1.0, QColor("#2A2E35"))
    p.setBrush(QBrush(grad))
    p.drawEllipse(QPointF(cx, cy), r * 0.86, r * 0.86)
    p.setBrush(QBrush(QColor("#14161A")))
    p.drawEllipse(QPointF(cx, cy), r * 0.36, r * 0.36)
    p.setPen(QPen(QColor("#090A0C"), 1.2))
    p.drawLine(QPointF(cx - r * 0.44, cy - r * 0.44), QPointF(cx + r * 0.44, cy + r * 0.44))


def draw_led_dot(p: QPainter, cx: float, cy: float, r: float, color: QColor, is_lit: bool) -> None:
    p.setPen(Qt.PenStyle.NoPen)
    if is_lit:
        glow = QRadialGradient(cx, cy, r * 2.4)
        gcol = QColor(color)
        gcol.setAlpha(155)
        glow.setColorAt(0.0, gcol)
        glow.setColorAt(1.0, QColor(color.red(), color.green(), color.blue(), 0))
        p.setBrush(QBrush(glow))
        p.drawEllipse(QPointF(cx, cy), r * 2.4, r * 2.4)
        p.setBrush(QBrush(OUTER_SHADOW))
        p.drawEllipse(QPointF(cx, cy), r, r)
        p.setBrush(QBrush(color))
        p.drawEllipse(QPointF(cx, cy), r * 0.78, r * 0.78)
        p.setBrush(QBrush(QColor(255, 255, 255, 185)))
        p.drawEllipse(QPointF(cx - r * 0.25, cy - r * 0.25), r * 0.28, r * 0.28)
    else:
        p.setBrush(QBrush(OUTER_SHADOW))
        p.drawEllipse(QPointF(cx, cy), r, r)
        dim = QColor(color)
        dim.setAlpha(48)
        p.setBrush(QBrush(dim))
        p.drawEllipse(QPointF(cx, cy), r * 0.76, r * 0.76)


def draw_backlit_btn(
    p: QPainter,
    rect: QRectF,
    label: str,
    is_active: bool,
    active_col: QColor,
    font_size: int = 10,
    inactive_text_col: QColor | None = None,
    inactive_border_col: QColor | None = None,
) -> None:
    if is_active:
        # Soft radial halo around lit SSL cap
        halo = QColor(active_col)
        halo.setAlpha(74)
        draw_rounded_box(p, rect.adjusted(-2.2, -2.2, 2.2, 2.2), 6.5, halo)
        grad = QLinearGradient(rect.left(), rect.top(), rect.left(), rect.bottom())
        top_lit = QColor(
            min(255, active_col.red() + 72),
            min(255, active_col.green() + 72),
            min(255, active_col.blue() + 72),
        )
        bot_lit = QColor(
            int(active_col.red() * 0.72),
            int(active_col.green() * 0.72),
            int(active_col.blue() * 0.72),
        )
        grad.setColorAt(0.0, top_lit)
        grad.setColorAt(0.24, active_col)
        grad.setColorAt(1.0, bot_lit)
        draw_rounded_box(p, rect, 4.5, QBrush(grad), active_col, 1.3)
        p.setPen(QColor("#0A0B0E"))
    else:
        grad = QLinearGradient(rect.left(), rect.top(), rect.left(), rect.bottom())
        grad.setColorAt(0.0, QColor("#2D3138"))
        grad.setColorAt(0.5, QColor("#21242A"))
        grad.setColorAt(1.0, QColor("#16181C"))
        draw_rounded_box(
            p,
            rect,
            4.5,
            QBrush(grad),
            inactive_border_col if inactive_border_col is not None else BORDER,
            1.25 if inactive_border_col is not None else 1.1,
        )
        p.setPen(inactive_text_col if inactive_text_col is not None else TXT_SEC)

    p.setFont(font(font_size, True, True))
    p.drawText(rect, Qt.AlignmentFlag.AlignCenter, label)


def draw_rotary_pan_knob(
    p: QPainter,
    cx: float,
    cy: float,
    radius: float,
    pan: float,
    accent: QColor,
) -> None:
    # 11 silkscreen radial ticks (-135° .. +135°)
    for i in range(-5, 6):
        deg = -90.0 + i * 27.0
        rad = math.radians(deg)
        is_major = i in (-5, 0, 5)
        r_in = radius + 2.5
        r_out = radius + (6.8 if is_major else 4.5)
        tick_col = LED_AMBER if i == 0 else (TXT_SEC if is_major else TXT_MUT)
        p.setPen(QPen(tick_col, 1.8 if i == 0 else 1.1, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
        p.drawLine(
            QPointF(cx + math.cos(rad) * r_in, cy + math.sin(rad) * r_in),
            QPointF(cx + math.cos(rad) * r_out, cy + math.sin(rad) * r_out),
        )

    # Center-out active LED arc
    if abs(pan) >= 0.02:
        arc_r = radius + 3.5
        arc_rect = QRectF(cx - arc_r, cy - arc_r, arc_r * 2, arc_r * 2)
        p.setPen(QPen(accent, 2.5, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
        # Qt drawArc uses 1/16 degree CCW from 3 o'clock (90° = 12 o'clock)
        p.drawArc(arc_rect, int(90 * 16), int(-pan * 135.0 * 16))

    # Drop shadow
    p.setPen(Qt.PenStyle.NoPen)
    p.setBrush(QBrush(QColor(0, 0, 0, 145)))
    p.drawEllipse(QPointF(cx, cy + 2.2), radius * 1.03, radius * 1.03)

    # Knurled dark outer skirt
    skirt_grad = QLinearGradient(cx - radius, cy - radius, cx + radius, cy + radius)
    skirt_grad.setColorAt(0.0, QColor("#30353E"))
    skirt_grad.setColorAt(1.0, QColor("#121418"))
    p.setBrush(QBrush(skirt_grad))
    p.drawEllipse(QPointF(cx, cy), radius, radius)

    # Fine knurling notches
    p.setPen(QPen(QColor(255, 255, 255, 26), 1.0))
    for k in range(18):
        ang = math.radians(k * 20.0)
        p.drawLine(
            QPointF(cx + math.cos(ang) * (radius * 0.80), cy + math.sin(ang) * (radius * 0.80)),
            QPointF(cx + math.cos(ang) * (radius * 0.96), cy + math.sin(ang) * (radius * 0.96)),
        )

    # Brushed metallic center cap
    cap_r = radius * 0.72
    cap_grad = QLinearGradient(cx, cy - cap_r, cx, cy + cap_r)
    cap_grad.setColorAt(0.0, QColor("#535A67"))
    cap_grad.setColorAt(1.0, QColor("#21252D"))
    p.setBrush(QBrush(cap_grad))
    p.setPen(QPen(QColor(255, 255, 255, 42), 1.0))
    p.drawEllipse(QPointF(cx, cy), cap_r, cap_r)

    # Crisp white pointer line
    ptr_rad = math.radians(-90.0 + pan * 135.0)
    p.setPen(QPen(QColor("#F4F1EA"), 2.4, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
    p.drawLine(
        QPointF(cx + math.cos(ptr_rad) * (cap_r * 0.24), cy + math.sin(ptr_rad) * (cap_r * 0.24)),
        QPointF(cx + math.cos(ptr_rad) * (radius * 0.92), cy + math.sin(ptr_rad) * (radius * 0.92)),
    )


def draw_top_meter_bridge(
    p: QPainter,
    width: int,
    active_mode: str = "MIXER",
    timecode: str = "01:42.385",
    bars_beats: str = "BAR 44.3.00",
) -> None:
    """Renders v2.0.0 Brushed-Aluminum Console Meter Bridge matching TransportBar.kt."""
    bar_h = 78.0
    draw_brushed_metal(p, QRectF(0, 0, width, bar_h), 0.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    # Bottom metallic console lip
    p.setPen(QPen(OUTER_SHADOW, 2.2))
    p.drawLine(0, int(bar_h), width, int(bar_h))

    # Corner Rack Hex Screws
    draw_hex_screw(p, 10, 10, 4.0)
    draw_hex_screw(p, 10, bar_h - 10, 4.0)
    draw_hex_screw(p, width - 10, 10, 4.0)
    draw_hex_screw(p, width - 10, bar_h - 10, 4.0)

    # Connection hardware status badge (USB • 3 ms)
    draw_recessed_glass(p, QRectF(22, 16, 134, 46), 6.0, CYAN, 1.4)
    draw_led_dot(p, 38, 39, 5.2, GREEN, True)
    p.setPen(CYAN)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(50, 16, 102, 46), Qt.AlignmentFlag.AlignVCenter, "USB • 3 ms")

    # Rack-mount Mode Switcher (MIXER | TIMELINE | DECK)
    draw_recessed_glass(p, QRectF(164, 16, 200, 46), 6.0, BORDER, 1.2)
    draw_backlit_btn(p, QRectF(168, 21, 58, 36), "MIXER", active_mode == "MIXER", LED_AMBER, 9)
    draw_backlit_btn(p, QRectF(228, 21, 72, 36), "TIMELINE", active_mode == "TIMELINE", LED_AMBER, 9)
    draw_backlit_btn(p, QRectF(302, 21, 58, 36), "DECK", active_mode == "DECK", LED_AMBER, 9)

    # Smoked-Glass Meter Bridge Timecode Display (Warm Amber / Emerald LED)
    draw_recessed_glass(p, QRectF(372, 12, 198, 54), 7.0, BORDER, 1.4)
    p.setPen(CRIMSON if active_mode == "DECK" else (GREEN if active_mode == "MIXER" else LED_AMBER))
    p.setFont(font(16, True, True))
    p.drawText(QRectF(378, 14, 186, 30), Qt.AlignmentFlag.AlignCenter, timecode)
    p.setPen(QColor(255, 183, 77, 195))
    p.setFont(font(9, True, True))
    p.drawText(QRectF(378, 44, 186, 18), Qt.AlignmentFlag.AlignCenter, bars_beats)

    # Chunky Tape-Machine Hardware Transport Keys with Individual Round LED Dots
    btns = [
        ("START", False, TXT_PRI, BORDER),
        ("PLAY", True, GREEN, GREEN),
        ("PAUSE", False, AMBER, BORDER),
        ("STOP", False, TXT_PRI, BORDER),
        ("REC", False, CRIMSON, BORDER),
        ("RPT", True, CYAN, CYAN),
        ("CLK", True, LED_AMBER, LED_AMBER),
    ]
    bx = 582.0
    for kind, active, led_col, bdr_col in btns:
        bw = 54.0 if kind in ("RPT", "CLK") else 46.0
        rect = QRectF(bx, 15, bw, 48)
        draw_brushed_metal(
            p,
            rect,
            5.5,
            QColor("#343942") if active else QColor("#2D3138"),
            QColor("#242830") if active else QColor("#202329"),
            QColor("#17191E"),
            bdr_col if active else None,
        )
        # Individual top-center round hardware LED dot
        draw_led_dot(p, bx + bw / 2.0, 23.0, 3.2, led_col, active)
        cx, cy = bx + bw / 2.0, 44.0
        fg = led_col if active else (CRIMSON if kind == "REC" else TXT_PRI)
        if kind == "START":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawRect(QRectF(cx - 7, cy - 6, 2.8, 12))
            tri = QPainterPath()
            tri.moveTo(cx + 7, cy - 6)
            tri.lineTo(cx + 7, cy + 6)
            tri.lineTo(cx - 3.5, cy)
            tri.closeSubpath()
            p.drawPath(tri)
        elif kind == "PLAY":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            tri = QPainterPath()
            tri.moveTo(cx - 4.5, cy - 7)
            tri.lineTo(cx - 4.5, cy + 7)
            tri.lineTo(cx + 7.5, cy)
            tri.closeSubpath()
            p.drawPath(tri)
        elif kind == "PAUSE":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawRoundedRect(QRectF(cx - 5.5, cy - 6, 4.0, 12), 1, 1)
            p.drawRoundedRect(QRectF(cx + 1.5, cy - 6, 4.0, 12), 1, 1)
        elif kind == "STOP":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawRoundedRect(QRectF(cx - 5.5, cy - 5.5, 11, 11), 1.5, 1.5)
        elif kind == "REC":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawEllipse(QPointF(cx, cy), 6.2, 6.2)
        else:
            p.setPen(fg if active else TXT_SEC)
            p.setFont(font(9, True, True))
            p.drawText(QRectF(bx, 31, bw, 28), Qt.AlignmentFlag.AlignCenter, kind)
        bx += bw + 7.0

    # Smoked-Glass Digital BPM Window
    draw_recessed_glass(p, QRectF(bx + 6, 15, 110, 48), 6.0, BORDER, 1.2)
    p.setPen(LED_AMBER)
    p.setFont(font(12, True, True))
    p.drawText(QRectF(bx + 6, 15, 110, 30), Qt.AlignmentFlag.AlignCenter, "124.0")
    p.setPen(TXT_MUT)
    p.setFont(font(7, True, True))
    p.drawText(QRectF(bx + 6, 43, 110, 16), Qt.AlignmentFlag.AlignCenter, "BPM  4/4")

    # Right rack utility keys: MARKERS, + TRACK, MST PIN
    ux = width - 318.0
    for lbl, col, is_act in [("MARKERS", TXT_PRI, False), ("+ TRACK", CYAN, False), ("MST PIN", LED_AMBER, True)]:
        draw_brushed_metal(
            p,
            QRectF(ux, 15, 92, 48),
            5.5,
            QColor("#323740"),
            QColor("#22252A"),
            QColor("#17191E"),
            col if is_act else None,
        )
        if is_act:
            draw_led_dot(p, ux + 46, 23, 3.0, col, True)
            p.setPen(col)
            p.setFont(font(9, True, True))
            p.drawText(QRectF(ux, 31, 92, 28), Qt.AlignmentFlag.AlignCenter, lbl)
        else:
            p.setPen(col)
            p.setFont(font(9, True, True))
            p.drawText(QRectF(ux, 15, 92, 48), Qt.AlignmentFlag.AlignCenter, lbl)
        ux += 98.0


def draw_3d_fader(
    p: QPainter,
    x: float,
    w: float,
    slot_x: float,
    fader_top: float,
    fader_bot: float,
    fader_norm: float,
    is_master: bool,
) -> None:
    fader_h = fader_bot - fader_top

    # Silkscreen scale ticks (Left labels + mirrored right ticks, highlighted 0 dB Unity)
    tick_specs = [
        ("+12", 1.000, False),
        ("+6", 0.875, False),
        ("0", 0.720, True),
        ("-6", 0.575, False),
        ("-12", 0.445, False),
        ("-24", 0.275, False),
        ("-48", 0.120, False),
        ("-∞", 0.000, False),
    ]
    p.setFont(font(7, True, True))
    for tlbl, norm, is_zero in tick_specs:
        ty = fader_bot - norm * fader_h
        tick_col = LED_AMBER if is_zero else TXT_MUT
        tick_w = 2.0 if is_zero else 1.0
        p.setPen(QPen(tick_col, tick_w))
        p.drawLine(QPointF(slot_x - 16, ty), QPointF(slot_x - 7, ty))
        p.drawLine(QPointF(slot_x + 7, ty), QPointF(slot_x + 16, ty))
        p.setPen(LED_AMBER if is_zero else TXT_SEC)
        p.drawText(
            QRectF(x + 3, ty - 7, slot_x - x - 23, 14),
            Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter,
            tlbl,
        )

    # Recessed metallic fader dust-slot
    draw_rounded_box(p, QRectF(slot_x - 5.2, fader_top - 2, 10.4, fader_h + 4), 4.5, BORDER)
    draw_rounded_box(p, QRectF(slot_x - 3.6, fader_top, 7.2, fader_h), 3.5, QColor("#050608"))
    # Subtle warm highlight along right inner lip
    p.setPen(QPen(QColor(255, 255, 255, 26), 1.0))
    p.drawLine(QPointF(slot_x + 3.6, fader_top + 2), QPointF(slot_x + 3.6, fader_bot - 2))

    # Sculpted 3D Concave Console Fader Cap
    cap_y = fader_bot - fader_norm * fader_h
    cap_w, cap_h = 42.0, 34.0
    cap_rect = QRectF(slot_x - cap_w / 2.0, cap_y - cap_h / 2.0, cap_w, cap_h)

    # Soft downward cast shadow onto brushed faceplate
    draw_rounded_box(p, cap_rect.translated(1.5, 4.5), 5.0, QColor(0, 0, 0, 145))

    # Sculpted concave vertical metallic gradient (Anodized Crimson Red for Master, Graphite Silver for Channels)
    cap_grad = QLinearGradient(cap_rect.left(), cap_rect.top(), cap_rect.left(), cap_rect.bottom())
    if is_master:
        cap_grad.setColorAt(0.00, QColor("#FF6659"))
        cap_grad.setColorAt(0.16, QColor("#D32F2F"))
        cap_grad.setColorAt(0.47, QColor("#8E1616"))
        cap_grad.setColorAt(0.53, QColor("#A61C1C"))
        cap_grad.setColorAt(0.84, QColor("#D32F2F"))
        cap_grad.setColorAt(1.00, QColor("#5D0C0C"))
    else:
        cap_grad.setColorAt(0.00, QColor("#E2DFD7"))
        cap_grad.setColorAt(0.16, QColor("#9FA5B0"))
        cap_grad.setColorAt(0.47, QColor("#515762"))
        cap_grad.setColorAt(0.53, QColor("#676E7B"))
        cap_grad.setColorAt(0.84, QColor("#989EA9"))
        cap_grad.setColorAt(1.00, QColor("#3C4049"))

    draw_rounded_box(p, cap_rect, 4.5, QBrush(cap_grad), QColor("#0B0C0E"), 1.5)

    # Top chamfer highlight
    p.setPen(QPen(QColor(255, 255, 255, 135), 1.3))
    p.drawLine(QPointF(cap_rect.left() + 4, cap_rect.top() + 1.4), QPointF(cap_rect.right() - 4, cap_rect.top() + 1.4))

    # Tactile horizontal grip ridges above and below concave center
    for dy in (-10.0, -6.5, 6.5, 10.0):
        p.setPen(QPen(QColor(0, 0, 0, 95), 1.2))
        p.drawLine(QPointF(cap_rect.left() + 5, cap_y + dy), QPointF(cap_rect.right() - 5, cap_y + dy))
        p.setPen(QPen(QColor(255, 255, 255, 50), 0.9))
        p.drawLine(QPointF(cap_rect.left() + 5, cap_y + dy + 1.1), QPointF(cap_rect.right() - 5, cap_y + dy + 1.1))

    # Dark concave index groove + crisp white center pointer line
    p.setPen(QPen(QColor("#121418"), 4.0))
    p.drawLine(QPointF(cap_rect.left() + 3, cap_y), QPointF(cap_rect.right() - 3, cap_y))
    p.setPen(QPen(QColor("#F7F4EC"), 2.0))
    p.drawLine(QPointF(cap_rect.left() + 4, cap_y), QPointF(cap_rect.right() - 4, cap_y))


def draw_led_vu_ladder(
    p: QPainter,
    vu_x: float,
    vu_w: float,
    fader_top: float,
    fader_bot: float,
    meter_norm: float,
    clipping: bool = False,
) -> None:
    """20-segment discrete LED ladder with dark glass sockets, Peak Hold, and CLIP LED."""
    # Recessed dark meter housing
    draw_recessed_glass(p, QRectF(vu_x, fader_top, vu_w, fader_bot - fader_top), 3.0, BORDER, 1.0)

    # Top latching red CLIP LED
    clip_h = 8.0
    clip_rect = QRectF(vu_x + 2.0, fader_top + 2.5, vu_w - 4.0, clip_h)
    if clipping:
        draw_rounded_box(p, clip_rect.adjusted(-1, -1, 1, 1), 2.5, QColor(255, 23, 68, 95))
        draw_rounded_box(p, clip_rect, 1.8, CRIMSON)
    else:
        draw_rounded_box(p, clip_rect, 1.8, METER_RED_OFF)

    # 20 discrete LED blocks
    seg_count = 20
    gap = 2.0
    segs_top = fader_top + clip_h + 6.0
    segs_h = fader_bot - 3.0 - segs_top
    seg_h = (segs_h - gap * (seg_count - 1)) / seg_count
    lit_count = int(round(meter_norm * seg_count))
    peak_idx = min(seg_count - 1, lit_count + 1) if lit_count > 1 else -1

    for i in range(seg_count):
        # i = 0 bottom .. 19 top
        frac = (i + 1) / seg_count
        if frac > 0.85:
            lit_c, off_c = CRIMSON, METER_RED_OFF
        elif frac > 0.65:
            lit_c, off_c = QColor("#FFC400"), METER_YELLOW_OFF
        else:
            lit_c, off_c = GREEN, METER_GREEN_OFF

        sy = fader_bot - 3.0 - (i + 1) * seg_h - i * gap
        srect = QRectF(vu_x + 2.2, sy, vu_w - 4.4, seg_h)
        is_lit = i < lit_count or i == peak_idx
        if is_lit:
            draw_rounded_box(p, srect, 1.3, lit_c)
            # Subtle specular LED lens highlight
            p.setPen(QPen(QColor(255, 255, 255, 110), 0.9))
            p.drawLine(QPointF(srect.left() + 1, srect.top() + 1), QPointF(srect.right() - 1, srect.top() + 1))
        else:
            draw_rounded_box(p, srect, 1.3, off_c)


def render_android_mixer() -> QImage:
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    draw_top_meter_bridge(p, W, active_mode="MIXER")

    # Authentic Walnut Wood Side-Cheeks docked at far left & far right borders
    cheek_w = 12.0
    draw_walnut_cheek(p, QRectF(0, 78, cheek_w, H - 78), is_left=True)
    draw_walnut_cheek(p, QRectF(W - cheek_w, 78, cheek_w, H - 78), is_left=False)

    tracks = [
        ("CH 01", "Lead Vocal", "#E53935", "FX", "S2", "IN 1", 0.0, False, False, True, 0.76, 0.82, "+1.2 dB", True, False),
        ("CH 02", "Kick Bus", "#FB8C00", "FX", "S1", "IN 2", 0.0, False, False, False, 0.72, 0.88, "0.0 dB", False, False),
        ("CH 03", "Snare Top", "#FDD835", "FX", "S2", "IN 3", -0.18, False, False, False, 0.66, 0.76, "-1.8 dB", False, False),
        ("CH 04", "Overheads", "#43A047", "FX", "", "IN 3/4", 0.0, False, False, False, 0.58, 0.64, "-4.5 dB", False, False),
        ("CH 05", "Bass DI", "#00ACC1", "FX", "S1", "IN 5", 0.0, False, True, False, 0.72, 0.80, "0.0 dB", False, False),
        ("CH 06", "Elec Gtr L", "#1E88E5", "FX", "S1", "IN 6", -0.65, False, False, False, 0.60, 0.68, "-3.6 dB", False, False),
        ("CH 07", "Elec Gtr R", "#3949AB", "FX", "S1", "IN 7", 0.65, False, False, False, 0.60, 0.66, "-3.6 dB", False, False),
        ("CH 08", "Prophet Pad", "#8E24AA", "FX", "S2", "MIDI: Ch1", 0.14, True, False, False, 0.46, 0.10, "-9.2 dB", False, False),
    ]

    def draw_strip(
        x: float,
        w: float,
        idx_lbl: str,
        name: str,
        color_hex: str,
        fx_lbl: str,
        send_lbl: str,
        in_lbl: str | None,
        pan: float,
        muted: bool,
        solo: bool,
        armed: bool,
        fader_norm: float,
        meter_norm: float,
        db_text: str,
        selected: bool,
        clipping: bool,
        is_master: bool = False,
    ) -> None:
        y = 88.0
        h = H - 98.0
        col = QColor(color_hex)

        # Brushed Gunmetal Channel Strip Well
        draw_brushed_metal(
            p,
            QRectF(x, y, w, h),
            7.0,
            QColor("#2F333B") if is_master else CHASSIS_HI,
            QColor("#23272E") if is_master else CHASSIS_MID,
            MASTER_WELL if is_master else STRIP,
            CYAN if selected else (QColor(139, 107, 63, 210) if is_master else None),
        )

        # Console Scribble Strip Header
        draw_rounded_box(p, QRectF(x + 2, y + 2, w - 4, 7), 3.0, col)
        p.setPen(LED_AMBER if is_master else TXT_SEC)
        p.setFont(font(8, True, True))
        p.drawText(QRectF(x + 8, y + 12, 54, 18), Qt.AlignmentFlag.AlignVCenter, idx_lbl)

        rx = x + w - 7
        if send_lbl:
            rx -= 26
            draw_rounded_box(p, QRectF(rx, y + 13, 24, 16), 3, QColor(41, 182, 246, 48), CYAN, 0.9)
            p.setPen(CYAN)
            p.setFont(font(7, True, True))
            p.drawText(QRectF(rx, y + 13, 24, 16), Qt.AlignmentFlag.AlignCenter, send_lbl)
            rx -= 3
        if fx_lbl:
            rx -= 26
            draw_rounded_box(p, QRectF(rx, y + 13, 24, 16), 3, QColor(0, 230, 118, 48), GREEN, 0.9)
            p.setPen(GREEN)
            p.setFont(font(7, True, True))
            p.drawText(QRectF(rx, y + 13, 24, 16), Qt.AlignmentFlag.AlignCenter, fx_lbl)

        # Recessed OLED / Tape Scribble Strip Nameplate
        draw_recessed_glass(p, QRectF(x + 6, y + 32, w - 12, 30), 4.5, CYAN if selected else BORDER, 1.1)
        p.setPen(CYAN if selected else (LED_AMBER if is_master else TXT_PRI))
        p.setFont(font(10, True))
        p.drawText(QRectF(x + 9, y + 32, w - 18, 30), Qt.AlignmentFlag.AlignCenter, name)

        # Analog Rotary Pan Potentiometer + Value Readout
        knob_cy = y + 92.0
        knob_cx = x + w * 0.36
        draw_rotary_pan_knob(p, knob_cx, knob_cy, 18.0, pan, LED_AMBER if is_master else CYAN)

        pan_lbl = "C" if abs(pan) < 0.02 else (f"L{int(abs(pan)*100)}" if pan < 0 else f"R{int(pan*100)}")
        p.setPen(TXT_MUT)
        p.setFont(font(7, True, True))
        p.drawText(QRectF(x + w * 0.56, y + 73, w * 0.38, 14), Qt.AlignmentFlag.AlignCenter, "PAN")
        draw_recessed_glass(p, QRectF(x + w * 0.56, y + 87, w * 0.38, 22), 4.0, BORDER, 1.0)
        p.setPen(LED_AMBER if abs(pan) < 0.02 else CYAN)
        p.setFont(font(8, True, True))
        p.drawText(QRectF(x + w * 0.56, y + 87, w * 0.38, 22), Qt.AlignmentFlag.AlignCenter, pan_lbl)

        # SSL-style Backlit Hardware Pushbuttons (M / S / R)
        btn_y = y + 123.0
        bw = (w - 22.0) / 3.0
        btn_specs = [
            ("M", muted, RED),
            ("S", solo, AMBER),
            ("SEL" if is_master else "R", selected if is_master else armed, CYAN if is_master else CRIMSON),
        ]
        for bi, (blbl, act, acol) in enumerate(btn_specs):
            bx = x + 7.0 + bi * (bw + 4.0)
            draw_backlit_btn(p, QRectF(bx, btn_y, bw, 30.0), blbl, act, acol, 8 if len(blbl) > 1 else 10)

        # Recessed Input Patch Chip (non-Master)
        fader_top = y + 194.0
        if in_lbl is not None:
            iy = y + 160.0
            ibdr = CRIMSON if armed else QColor(41, 182, 246, 135)
            draw_recessed_glass(p, QRectF(x + 7, iy, w - 14, 24), 4.0, ibdr, 1.2)
            draw_led_dot(p, x + 17, iy + 12, 3.0, CRIMSON if armed else CYAN, True)
            p.setPen(QColor("#FFCDD2") if armed else CYAN)
            p.setFont(font(8, True, True))
            p.drawText(QRectF(x + 23, iy, w - 32, 24), Qt.AlignmentFlag.AlignCenter, in_lbl)
        else:
            fader_top = y + 166.0

        # 3D Sculpted Console Fader + 20-Segment LED Ladder VU Meter
        fader_bot = y + h - 50.0
        slot_x = x + w * 0.45
        draw_3d_fader(p, x, w, slot_x, fader_top, fader_bot, fader_norm, is_master)

        vu_x = x + w - 23.0
        vu_w = 15.0
        draw_led_vu_ladder(p, vu_x, vu_w, fader_top, fader_bot, meter_norm, clipping)

        # Smoked-Glass Digital dB Readout
        draw_recessed_glass(p, QRectF(x + 7, y + h - 38, w - 14, 30), 4.5, CYAN if selected else BORDER, 1.2)
        p.setPen(LED_AMBER if (db_text.startswith("+") or is_master) else TXT_PRI)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(x + 7, y + h - 38, w - 14, 30), Qt.AlignmentFlag.AlignCenter, db_text)

    sx = cheek_w + 10.0
    strip_w = 144.0
    for tr in tracks:
        draw_strip(sx, strip_w, *tr, is_master=False)
        sx += strip_w + 7.5

    # Engraved Warm Brass Master Bus Divider Rail
    div_x = W - cheek_w - 182.0
    p.setPen(QPen(OUTER_SHADOW, 3.0))
    p.drawLine(QPointF(div_x - 2, 88), QPointF(div_x - 2, H - 10))
    p.setPen(QPen(BRASS, 2.2))
    p.drawLine(QPointF(div_x, 88), QPointF(div_x, H - 10))

    # Pinned MASTER Bus Strip with Anodized Crimson Red Fader Cap
    draw_strip(
        W - cheek_w - 172.0,
        162.0,
        "MASTER",
        "MAIN L/R",
        "#FFB300",
        "FX",
        "",
        None,
        0.0,
        False,
        False,
        False,
        0.72,
        0.84,
        "0.0 dB",
        False,
        False,
        is_master=True,
    )

    p.end()
    return img


def eval_biquad_db(band_type: str, f0: float, gain_db: float, bw_oct: float, eval_hz: float) -> float:
    """Exact mirror of EqMath.kt monotonic RBJ shelf + peaking + HPF biquad at 48 kHz."""
    sr = 48000.0
    w0 = 2.0 * math.pi * f0 / sr
    cos_w0 = math.cos(w0)
    sin_w0 = max(1e-7, math.sin(w0))
    a_gain = 10.0 ** (gain_db / 40.0)
    alpha_bw = sin_w0 * math.sinh((math.log(2.0) / 2.0) * bw_oct * (w0 / sin_w0))

    if band_type == "PK":
        b0 = 1.0 + alpha_bw * a_gain
        b1 = -2.0 * cos_w0
        b2 = 1.0 - alpha_bw * a_gain
        a0 = 1.0 + alpha_bw / a_gain
        a1 = -2.0 * cos_w0
        a2 = 1.0 - alpha_bw / a_gain
    elif band_type == "LS":
        slope = max(0.15, min(1.0, 0.70 / max(0.25, bw_oct)))
        alpha = (sin_w0 / 2.0) * math.sqrt(max(0.0, (a_gain + 1.0 / a_gain) * (1.0 / slope - 1.0) + 2.0))
        tsa = 2.0 * math.sqrt(a_gain) * alpha
        b0 = a_gain * ((a_gain + 1.0) - (a_gain - 1.0) * cos_w0 + tsa)
        b1 = 2.0 * a_gain * ((a_gain - 1.0) - (a_gain + 1.0) * cos_w0)
        b2 = a_gain * ((a_gain + 1.0) - (a_gain - 1.0) * cos_w0 - tsa)
        a0 = (a_gain + 1.0) + (a_gain - 1.0) * cos_w0 + tsa
        a1 = -2.0 * ((a_gain - 1.0) + (a_gain + 1.0) * cos_w0)
        a2 = (a_gain + 1.0) + (a_gain - 1.0) * cos_w0 - tsa
    elif band_type == "HS":
        slope = max(0.15, min(1.0, 0.70 / max(0.25, bw_oct)))
        alpha = (sin_w0 / 2.0) * math.sqrt(max(0.0, (a_gain + 1.0 / a_gain) * (1.0 / slope - 1.0) + 2.0))
        tsa = 2.0 * math.sqrt(a_gain) * alpha
        b0 = a_gain * ((a_gain + 1.0) + (a_gain - 1.0) * cos_w0 + tsa)
        b1 = -2.0 * a_gain * ((a_gain - 1.0) + (a_gain + 1.0) * cos_w0)
        b2 = a_gain * ((a_gain + 1.0) + (a_gain - 1.0) * cos_w0 - tsa)
        a0 = (a_gain + 1.0) - (a_gain - 1.0) * cos_w0 + tsa
        a1 = 2.0 * ((a_gain - 1.0) - (a_gain + 1.0) * cos_w0)
        a2 = (a_gain + 1.0) - (a_gain - 1.0) * cos_w0 - tsa
    else:  # HP
        q = 1.0 / (2.0 * math.sinh((math.log(2.0) / 2.0) * bw_oct))
        alpha_hp = sin_w0 / (2.0 * max(0.35, min(12.0, q)))
        b0 = (1.0 + cos_w0) / 2.0
        b1 = -(1.0 + cos_w0)
        b2 = (1.0 + cos_w0) / 2.0
        a0 = 1.0 + alpha_hp
        a1 = -2.0 * cos_w0
        a2 = 1.0 - alpha_hp

    b0, b1, b2, a1, a2 = b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0
    w = 2.0 * math.pi * eval_hz / sr
    nr = b0 + b1 * math.cos(w) + b2 * math.cos(2 * w)
    ni = -(b1 * math.sin(w) + b2 * math.sin(2 * w))
    dr = 1.0 + a1 * math.cos(w) + a2 * math.cos(2 * w)
    di = -(a1 * math.sin(w) + a2 * math.sin(2 * w))
    mag = math.sqrt((nr * nr + ni * ni) / max(1e-20, dr * dr + di * di))
    return max(-24.0, min(24.0, 20.0 * math.log10(max(1e-6, mag))))


def render_android_reaeq() -> QImage:
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    # 1. 19-Inch Outboard Rack Brushed Aluminum Faceplate Header
    draw_brushed_metal(p, QRectF(18, 14, W - 36, 66), 9.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    draw_hex_screw(p, 30, 26, 4.2)
    draw_hex_screw(p, 30, 68, 4.2)
    draw_hex_screw(p, W - 30, 26, 4.2)
    draw_hex_screw(p, W - 30, 68, 4.2)

    p.setBrush(QBrush(RED))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(54, 47), 7.5, 7.5)
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(72, 20, 500, 18), Qt.AlignmentFlag.AlignVCenter, "TRACK #1 LEAD VOCAL  •  OUTBOARD RACK FX 1")
    p.setPen(TXT_PRI)
    p.setFont(font(15, True))
    p.drawText(QRectF(72, 40, 500, 28), Qt.AlignmentFlag.AlignVCenter, "VST: ReaEQ (Cockos)")

    # Rack Power / Bypass toggle with LED Jewel + Sync + Close
    draw_recessed_glass(p, QRectF(W - 236, 26, 92, 42), 6.0, GREEN, 1.4)
    draw_led_dot(p, W - 214, 47, 5.0, GREEN, True)
    p.setPen(GREEN)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(W - 200, 26, 52, 42), Qt.AlignmentFlag.AlignVCenter, "ACTIVE")

    draw_brushed_metal(p, QRectF(W - 134, 26, 48, 42), 6.0, CHASSIS_HI, ELEV, STRIP)
    p.setPen(CYAN)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(W - 134, 26, 48, 42), Qt.AlignmentFlag.AlignCenter, "SYNC")

    draw_brushed_metal(p, QRectF(W - 78, 26, 36, 42), 6.0, CHASSIS_HI, ELEV, STRIP)
    p.setPen(TXT_PRI)
    p.setFont(font(14, True))
    p.drawText(QRectF(W - 78, 26, 36, 42), Qt.AlignmentFlag.AlignCenter, "×")

    # 2. Preset Strip + View Mode + Wet Rack Control
    draw_recessed_glass(p, QRectF(18, 90, 594, 42), 7.0, BORDER, 1.2)
    draw_brushed_metal(p, QRectF(24, 95, 34, 32), 5.0, CHASSIS_HI, ELEV, STRIP)
    draw_brushed_metal(p, QRectF(572, 95, 34, 32), 5.0, CHASSIS_HI, ELEV, STRIP)
    p.setPen(TXT_PRI)
    p.setFont(font(12, True, True))
    p.drawText(QRectF(24, 95, 34, 32), Qt.AlignmentFlag.AlignCenter, "<")
    p.drawText(QRectF(572, 95, 34, 32), Qt.AlignmentFlag.AlignCenter, ">")
    p.setPen(LED_AMBER)
    p.drawText(QRectF(66, 90, 498, 42), Qt.AlignmentFlag.AlignCenter, "PRESET: Vocal Air & Presence")

    draw_recessed_glass(p, QRectF(626, 90, 290, 42), 7.0, BORDER, 1.2)
    draw_backlit_btn(p, QRectF(631, 95, 138, 32), "EQ GRAPH", True, CYAN, 10)
    draw_backlit_btn(p, QRectF(773, 95, 138, 32), "ALL PARAMS", False, CYAN, 10)

    draw_brushed_metal(p, QRectF(930, 90, W - 948, 42), 7.0, CHASSIS_HI, ELEV, STRIP)
    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(944, 90, 46, 42), Qt.AlignmentFlag.AlignVCenter, "MIX")
    draw_recessed_glass(p, QRectF(994, 107, 336, 8), 4.0, BORDER, 0.8)
    draw_rounded_box(p, QRectF(995, 108, 332, 6), 3.0, PHOSPHOR)
    p.setBrush(QBrush(QColor("#E2DFD7")))
    p.setPen(QPen(OUTER_SHADOW, 2.0))
    p.drawEllipse(QPointF(1326, 111), 9.5, 9.5)
    p.setPen(LED_AMBER)
    p.drawText(QRectF(1342, 90, 72, 42), Qt.AlignmentFlag.AlignCenter, "100%")

    # 3. Smoked Dark CRT Glass EQ Analyzer (20 Hz..24 kHz, ±12 dB)
    gx, gy, gw, gh = 18.0, 144.0, W - 36.0, 344.0
    crt_grad = QLinearGradient(gx, gy, gx, gy + gh)
    crt_grad.setColorAt(0.0, QColor("#06080A"))
    crt_grad.setColorAt(0.5, QColor("#090C10"))
    crt_grad.setColorAt(1.0, QColor("#0E1217"))
    draw_rounded_box(p, QRectF(gx, gy, gw, gh), 11.0, QBrush(crt_grad), BORDER, 1.8)
    # Subtle smoked-glass CRT reflection sheen
    p.setPen(QPen(QColor(255, 255, 255, 16), 1.2))
    p.drawLine(QPointF(gx + 14, gy + 2.5), QPointF(gx + gw - 14, gy + 2.5))

    lp, rp, tp, bp = gx + 54, gx + gw - 42, gy + 24, gy + gh - 34
    plot_w, plot_h = rp - lp, bp - tp

    def freq_to_x(hz: float) -> float:
        return lp + (math.log(hz / 20.0) / math.log(24000.0 / 20.0)) * plot_w

    def db_to_y(db: float) -> float:
        clamped = max(-12.0, min(12.0, db))
        return tp + ((12.0 - clamped) / 24.0) * plot_h

    def dbfs_to_y(dbfs: float) -> float:
        clamped = max(-90.0, min(0.0, dbfs))
        return bp - ((clamped + 90.0) / 90.0) * plot_h

    # Warm CRT Graticule Grid + Warm Amber 0 dB Unity Reference Line
    for db in (12, 9, 6, 3, 0, -3, -6, -9, -12):
        yy = db_to_y(db)
        if db == 0:
            p.setPen(QPen(QColor(255, 183, 77, 165), 1.8))
        else:
            p.setPen(QPen(QColor(139, 107, 63, 48), 1.0))
        p.drawLine(QPointF(lp, yy), QPointF(rp, yy))
        if db % 6 == 0:
            p.setPen(LED_AMBER if db == 0 else TXT_SEC)
            p.setFont(font(9, db == 0, True))
            lbl = f"+{db}" if db > 0 else f"{db}"
            p.drawText(QRectF(gx + 4, yy - 9, 44, 18), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, lbl)

    # Right-edge independent RTA dBFS scale markings (0, -30, -60, -90)
    for dbfs in (0, -30, -60, -90):
        ry = dbfs_to_y(float(dbfs))
        p.setPen(QColor(212, 168, 86, 190))
        p.setFont(font(8, False, True))
        p.drawText(QRectF(rp + 5, ry - 8, 34, 16), Qt.AlignmentFlag.AlignLeft | Qt.AlignmentFlag.AlignVCenter, f"{dbfs}")

    for hz, flbl in [
        (20, "20"), (50, "50"), (100, "100"), (200, "200"), (300, "300"),
        (500, "500"), (1000, "1k"), (2000, "2k"), (3000, "3k"),
        (5000, "5k"), (10000, "10k"), (20000, "20k"),
    ]:
        xx = freq_to_x(hz)
        decade = hz in (100, 1000, 10000)
        p.setPen(QPen(QColor(168, 172, 180, 75 if decade else 32), 1.3 if decade else 0.9))
        p.drawLine(QPointF(xx, tp), QPointF(xx, bp))
        p.setPen(TXT_SEC)
        p.setFont(font(9, False, True))
        p.drawText(QRectF(xx - 20, bp + 6, 40, 20), Qt.AlignmentFlag.AlignCenter, flbl)

    # 2.5. Universal 4096-pt 64-band Real-Time Spectrum Analyzer (RTA) with +3 dB/oct Tilt & Peak Hold
    rta_trace = QPainterPath()
    rta_fill = QPainterPath()
    rta_peak = QPainterPath()
    rta_pts: list[tuple[float, float, float]] = []
    for bi in range(64):
        bhz = 20.0 * (1000.0 ** (bi / 63.0))
        # Realistic studio vocal + mix spectrum shape (fundamental ~180Hz, presence ~2.8kHz, air ~9kHz)
        base_dbfs = -44.0 - 2.6 * math.log2(max(bhz, 20.0) / 200.0)
        vocal_body = 14.0 * math.exp(-((math.log2(bhz / 210.0)) ** 2) / 0.55)
        low_cut_roll = -26.0 * (1.0 / (1.0 + (bhz / 72.0) ** 3.2))
        presence = 15.5 * math.exp(-((math.log2(bhz / 2850.0)) ** 2) / 0.65)
        air = 10.5 * math.exp(-((math.log2(bhz / 9200.0)) ** 2) / 0.85)
        ripple = 2.8 * math.sin(bi * 0.92) + 1.9 * math.cos(bi * 1.75)
        raw_db = base_dbfs + vocal_body + low_cut_roll + presence + air + ripple
        tilted_db = raw_db + 3.0 * math.log2(bhz / 1000.0)
        peak_db = tilted_db + 4.8 + 1.6 * abs(math.sin(bi * 0.6))
        rta_pts.append((freq_to_x(bhz), dbfs_to_y(tilted_db), dbfs_to_y(peak_db)))

    for idx_r, (rx, ry, rpy) in enumerate(rta_pts):
        if idx_r == 0:
            rta_trace.moveTo(rx, ry)
            rta_fill.moveTo(rx, bp)
            rta_fill.lineTo(rx, ry)
            rta_peak.moveTo(rx, rpy)
        else:
            px_r, py_r, ppy_r = rta_pts[idx_r - 1]
            rta_trace.quadTo(px_r, py_r, (px_r + rx) * 0.5, (py_r + ry) * 0.5)
            rta_fill.quadTo(px_r, py_r, (px_r + rx) * 0.5, (py_r + ry) * 0.5)
            rta_peak.quadTo(px_r, ppy_r, (px_r + rx) * 0.5, (ppy_r + rpy) * 0.5)
    last_rx, last_ry, last_rpy = rta_pts[-1]
    rta_trace.lineTo(last_rx, last_ry)
    rta_fill.lineTo(last_rx, last_ry)
    rta_fill.lineTo(last_rx, bp)
    rta_fill.closeSubpath()
    rta_peak.lineTo(last_rx, last_rpy)

    rta_grad = QLinearGradient(0, tp, 0, bp)
    rta_grad.setColorAt(0.0, QColor(41, 182, 246, 74))
    rta_grad.setColorAt(0.6, QColor(41, 182, 246, 26))
    rta_grad.setColorAt(1.0, QColor(41, 182, 246, 4))
    p.setBrush(QBrush(rta_grad))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawPath(rta_fill)
    p.setBrush(Qt.BrushStyle.NoBrush)
    p.setPen(QPen(QColor(41, 182, 246, 98), 1.3))
    p.drawPath(rta_peak)
    p.setPen(QPen(QColor(41, 182, 246, 195), 2.0))
    p.drawPath(rta_trace)

    bands = [
        (0, "HP", 85.0, 0.0, 1.40, "#29B6F6", True),
        (1, "PK", 320.0, -3.4, 1.15, "#FFB300", True),
        (2, "PK", 2850.0, 4.2, 1.25, "#00E676", True),
        (3, "HS", 8800.0, 3.6, 1.10, "#FF4081", True),
    ]
    sel_idx = 2

    # Selected band highlight curve (Band 3 — green)
    zero_y = db_to_y(0.0)
    sel_b = bands[sel_idx]
    sel_path = QPainterPath()
    sel_fill = QPainterPath()
    steps = 220
    for i in range(steps):
        hz = 20.0 * ((24000.0 / 20.0) ** (i / (steps - 1)))
        xx = freq_to_x(hz)
        yy = db_to_y(eval_biquad_db(sel_b[1], sel_b[2], sel_b[3], sel_b[4], hz))
        if i == 0:
            sel_path.moveTo(xx, yy)
            sel_fill.moveTo(xx, zero_y)
            sel_fill.lineTo(xx, yy)
        else:
            sel_path.lineTo(xx, yy)
            sel_fill.lineTo(xx, yy)
    sel_fill.lineTo(rp, zero_y)
    sel_fill.closeSubpath()
    p.setBrush(QBrush(QColor(0, 230, 118, 36)))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawPath(sel_fill)
    p.setBrush(Qt.BrushStyle.NoBrush)
    p.setPen(QPen(QColor(0, 230, 118, 175), 2.0))
    p.drawPath(sel_path)

    # Combined CRT Phosphor Teal Frequency Response Curve (with soft outer bloom pass)
    comb_path = QPainterPath()
    comb_fill = QPainterPath()
    for i in range(steps):
        hz = 20.0 * ((24000.0 / 20.0) ** (i / (steps - 1)))
        total_db = sum(eval_biquad_db(b[1], b[2], b[3], b[4], hz) for b in bands if b[6])
        xx = freq_to_x(hz)
        yy = db_to_y(total_db)
        if i == 0:
            comb_path.moveTo(xx, yy)
            comb_fill.moveTo(xx, zero_y)
            comb_fill.lineTo(xx, yy)
        else:
            comb_path.lineTo(xx, yy)
            comb_fill.lineTo(xx, yy)
    comb_fill.lineTo(rp, zero_y)
    comb_fill.closeSubpath()
    fill_grad = QLinearGradient(0, tp, 0, bp)
    fill_grad.setColorAt(0.0, QColor(38, 229, 200, 72))
    fill_grad.setColorAt(0.5, QColor(38, 229, 200, 14))
    fill_grad.setColorAt(1.0, QColor(38, 229, 200, 56))
    p.setBrush(QBrush(fill_grad))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawPath(comb_fill)
    # Soft CRT phosphor glow pass
    p.setBrush(Qt.BrushStyle.NoBrush)
    p.setPen(QPen(QColor(38, 229, 200, 62), 9.0, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap, Qt.PenJoinStyle.RoundJoin))
    p.drawPath(comb_path)
    p.setPen(QPen(PHOSPHOR, 3.0, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap, Qt.PenJoinStyle.RoundJoin))
    p.drawPath(comb_path)

    # Draggable Colored Hardware Band Nodes
    for bidx, btype, bhz, bgain, bbw, bhex, _ in bands:
        cx = freq_to_x(bhz)
        cy = db_to_y(0.0 if btype == "HP" else bgain)
        ncol = QColor(bhex)
        is_sel = bidx == sel_idx
        rad = 18.0 if is_sel else 14.0
        if is_sel:
            p.setBrush(QBrush(QColor(ncol.red(), ncol.green(), ncol.blue(), 80)))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawEllipse(QPointF(cx, cy), rad + 9, rad + 9)
        p.setBrush(QBrush(ncol))
        p.setPen(QPen(QColor("#F7F4EC") if is_sel else OUTER_SHADOW, 2.5 if is_sel else 1.8))
        p.drawEllipse(QPointF(cx, cy), rad, rad)
        p.setPen(QColor("#0A0B0E"))
        p.setFont(font(11, True, True))
        p.drawText(QRectF(cx - rad, cy - rad, rad * 2, rad * 2), Qt.AlignmentFlag.AlignCenter, str(bidx + 1))

    # Top-right Rack Toggle Pills (RTA ON, POST, +3dB/o, ±12 dB) + Smoked-Glass Floating Live Readout
    pills_eq = [
        ("RTA ON", CYAN, True, 76),
        ("POST", TXT_PRI, False, 58),
        ("+3dB/o", LED_AMBER, True, 74),
        ("±12 dB", LED_AMBER, False, 76),
    ]
    px_eq = gx + gw - 16
    for plbl, pcol, active_pill, pw in reversed(pills_eq):
        px_eq -= pw
        bg_p = QColor(pcol.red(), pcol.green(), pcol.blue(), 42) if active_pill else QColor("#1A1E25")
        bdr_p = QColor(pcol.red(), pcol.green(), pcol.blue(), 185) if active_pill else BORDER
        draw_rounded_box(p, QRectF(px_eq, gy + 12, pw, 28), 5.0, bg_p, bdr_p, 1.2)
        p.setPen(pcol)
        p.setFont(font(9, True, True))
        p.drawText(QRectF(px_eq, gy + 12, pw, 28), Qt.AlignmentFlag.AlignCenter, plbl)
        px_eq -= 7

    draw_recessed_glass(p, QRectF(W / 2 - 245, gy + 12, 430, 30), 6.0, QColor(255, 183, 77, 175), 1.3)
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(W / 2 - 245, gy + 12, 430, 30), Qt.AlignmentFlag.AlignCenter, "BAND 3  •  2.85 kHz  •  +4.2 dB  •  1.25 oct")

    # 4. Backlit Band Selector Rack Keys + Pinned "+ ADD" Key
    cy_row = 500.0
    cx_chip = 18.0
    for bidx, btype, _, _, _, bhex, _ in bands:
        ncol = QColor(bhex)
        is_sel = bidx == sel_idx
        draw_brushed_metal(
            p,
            QRectF(cx_chip, cy_row, 114, 38),
            6.5,
            QColor("#343942") if is_sel else CHASSIS_HI,
            QColor("#242830") if is_sel else CHASSIS_MID,
            STRIP,
            ncol if is_sel else None,
        )
        draw_led_dot(p, cx_chip + 19, cy_row + 19, 4.8, ncol, True)
        p.setPen(QColor("#F7F4EC") if is_sel else TXT_SEC)
        p.setFont(font(11, True, True))
        p.drawText(QRectF(cx_chip + 31, cy_row, 76, 38), Qt.AlignmentFlag.AlignVCenter, f"{bidx + 1} {btype}")
        cx_chip += 124.0

    draw_backlit_btn(
        p,
        QRectF(W - 126, cy_row, 108, 38),
        "+ ADD",
        False,
        CYAN,
        11,
        inactive_text_col=CYAN,
        inactive_border_col=CYAN,
    )

    # 5. Selected Band Brushed Aluminum Rack Module (Controls + Knurled Rotary Knobs)
    draw_brushed_metal(p, QRectF(18, 550, W - 36, 242), 10.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    draw_hex_screw(p, 30, 562, 4.0)
    draw_hex_screw(p, W - 30, 562, 4.0)
    draw_hex_screw(p, 30, 780, 4.0)
    draw_hex_screw(p, W - 30, 780, 4.0)

    # Top row inside band rack module
    draw_backlit_btn(p, QRectF(46, 566, 126, 34), "BAND 3 ON", True, GREEN, 10)
    draw_backlit_btn(p, QRectF(182, 566, 92, 34), "RESET", False, TXT_SEC, 10)
    draw_backlit_btn(
        p,
        QRectF(284, 566, 104, 34),
        "× DELETE",
        False,
        RED,
        10,
        inactive_text_col=RED,
        inactive_border_col=RED,
    )

    tx = 414.0
    for ftype in ["BAND", "LOW SHELF", "HIGH SHELF", "HIGH PASS", "LOW PASS", "NOTCH"]:
        act = ftype == "BAND"
        tw = 104.0
        draw_backlit_btn(p, QRectF(tx, 566, tw, 34), ftype, act, CYAN, 9)
        tx += tw + 9.0

    # Three Hardware Rack Controls (FREQ, GAIN with 0 dB Unity notch, BW) + Smoked-Glass Value Windows
    sliders = [
        ("FREQ", 0.70, "2.85 kHz", None, PHOSPHOR),
        ("GAIN", (4.2 - (-24.0)) / 36.0, "+4.2 dB", 24.0 / 36.0, GREEN),
        ("BW / Q", (1.25 - 0.05) / 3.95, "1.25 oct", None, LED_AMBER),
    ]
    sy = 620.0
    for slbl, sfrac, sval, notch, scol in sliders:
        p.setPen(TXT_SEC)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(46, sy, 76, 36), Qt.AlignmentFlag.AlignVCenter, slbl)

        bar_x, bar_w = 132.0, W - 310.0
        draw_recessed_glass(p, QRectF(bar_x, sy + 13, bar_w, 10), 4.5, BORDER, 1.0)
        draw_rounded_box(p, QRectF(bar_x + 2, sy + 15, (bar_w - 4) * sfrac, 6), 3.0, scol)
        if notch is not None:
            nx = bar_x + bar_w * notch
            p.setPen(QPen(LED_AMBER, 2.2))
            p.drawLine(QPointF(nx, sy + 5), QPointF(nx, sy + 31))

        # Sculpted metallic slider cap
        thumb_x = bar_x + bar_w * sfrac
        trect = QRectF(thumb_x - 10, sy + 7, 20, 22)
        tgrad = QLinearGradient(trect.left(), trect.top(), trect.left(), trect.bottom())
        tgrad.setColorAt(0.0, QColor("#E2DFD7"))
        tgrad.setColorAt(0.5, QColor("#8D939E"))
        tgrad.setColorAt(1.0, QColor("#4A4F59"))
        draw_rounded_box(p, trect, 4.0, QBrush(tgrad), OUTER_SHADOW, 1.5)
        p.setPen(QPen(QColor("#14161A"), 2.0))
        p.drawLine(QPointF(thumb_x, sy + 10), QPointF(thumb_x, sy + 26))

        # Smoked-Glass Digital Value Window
        draw_recessed_glass(p, QRectF(W - 162, sy + 2, 118, 32), 5.0, BORDER, 1.1)
        p.setPen(LED_AMBER if slbl != "GAIN" else GREEN)
        p.setFont(font(11, True, True))
        p.drawText(QRectF(W - 162, sy + 2, 118, 32), Qt.AlignmentFlag.AlignCenter, sval)
        sy += 54.0

    p.end()
    return img


def render_android_timeline() -> QImage:
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    draw_top_meter_bridge(p, W, active_mode="TIMELINE", timecode="01:04.000", bars_beats="BAR 34.1.00")

    # Brushed Aluminum Timeline Tape-Deck Utility Bar
    draw_brushed_metal(p, QRectF(14, 86, W - 28, 48), 7.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    t_btns = [
        ("LOOP IN", CYAN, False),
        ("LOOP OUT", CYAN, False),
        ("CLEAR", TXT_SEC, False),
        ("ZOOM -", TXT_PRI, False),
        ("ZOOM +", TXT_PRI, False),
        ("FIT ALL", TXT_PRI, False),
        ("FOLLOW", GREEN, True),
        ("REFRESH", CYAN, False),
    ]
    tx = 24.0
    for lbl, col, active in t_btns:
        bw = 104.0
        draw_backlit_btn(
            p,
            QRectF(tx, 94, bw, 32),
            lbl,
            active,
            col,
            9,
            inactive_text_col=col if not active else None,
            inactive_border_col=QColor(41, 182, 246, 140) if (not active and col == CYAN) else None,
        )
        tx += bw + 9.0

    draw_recessed_glass(p, QRectF(W - 286, 94, 260, 32), 5.0, BORDER, 1.1)
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(W - 286, 94, 260, 32), Qt.AlignmentFlag.AlignCenter, "LOOP  00:48.0 — 01:20.0")

    # Timeline Workspace Frame
    hdr_w = 224.0
    tl_x = 14.0 + hdr_w
    tl_y = 146.0
    tl_w = W - 28.0 - hdr_w
    tl_h = H - tl_y - 14.0
    ruler_h = 68.0
    total_sec = 140.0

    def sec_to_x(sec: float) -> float:
        return tl_x + (sec / total_sec) * tl_w

    draw_recessed_glass(p, QRectF(14, tl_y, W - 28, tl_h), 9.0, BORDER, 1.4)

    # Top-left Brushed Track Header Corner
    draw_brushed_metal(p, QRectF(14, tl_y, hdr_w, ruler_h), 0.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(26, tl_y, hdr_w - 20, ruler_h), Qt.AlignmentFlag.AlignVCenter, "TRACKS (6)  •  TAPE VIEW")

    # Top Interactive Ruler (Regions + Time ticks + Markers)
    draw_rounded_box(p, QRectF(tl_x, tl_y, tl_w, ruler_h), 0, QColor("#15181E"), BORDER, 1.0)

    regions = [
        ("Intro", 0, 16, "#00897B"),
        ("Verse 1", 16, 48, "#1E88E5"),
        ("Chorus 1", 48, 80, "#E53935"),
        ("Bridge", 80, 112, "#8E24AA"),
        ("Outro", 112, 136, "#607D8B"),
    ]
    for rname, rs, re, rcol in regions:
        rx1, rx2 = sec_to_x(rs), sec_to_x(re)
        draw_rounded_box(p, QRectF(rx1 + 1, tl_y + 4, rx2 - rx1 - 2, 22), 4, QColor(rcol))
        p.setPen(QColor("#F7F4EC"))
        p.setFont(font(9, True))
        p.drawText(QRectF(rx1 + 8, tl_y + 4, rx2 - rx1 - 12, 22), Qt.AlignmentFlag.AlignVCenter, rname)

    for sec in range(0, int(total_sec), 10):
        xx = sec_to_x(sec)
        p.setPen(QPen(QColor(52, 57, 66, 145), 1.0))
        p.drawLine(QPointF(xx, tl_y + 28), QPointF(xx, tl_y + tl_h))
        mm, ss = sec // 60, sec % 60
        p.setPen(TXT_SEC)
        p.setFont(font(9, False, True))
        p.drawText(QRectF(xx + 4, tl_y + 30, 54, 18), Qt.AlignmentFlag.AlignVCenter, f"{mm:02d}:{ss:02d}")

    for m_id, m_name, m_sec, m_col in [(1, "Drop", 48, "#FFB300"), (2, "Solo", 92, "#29B6F6")]:
        mx = sec_to_x(m_sec)
        p.setPen(QPen(QColor(m_col), 1.6))
        p.drawLine(QPointF(mx, tl_y + 48), QPointF(mx, tl_y + tl_h))
        draw_rounded_box(p, QRectF(mx, tl_y + 48, 64, 18), 3, QColor(m_col))
        p.setPen(QColor("#0A0B0E"))
        p.setFont(font(8, True, True))
        p.drawText(QRectF(mx + 4, tl_y + 48, 56, 18), Qt.AlignmentFlag.AlignVCenter, f"M{m_id} {m_name}")

    lanes = [
        (1, "Lead Vocal", "#E53935", False, False, 1, [(16, 30, "Vox_Verse1_Take4.wav", False, "+2.5 dB"), (48, 32, "Vox_Chorus1_Main.wav", False, ""), (84, 26, "Vox_Bridge_Comp.wav", False, "")]),
        (2, "Drums Kit", "#FB8C00", False, False, 2, [(0, 16, "Drums_Intro.wav", False, ""), (16, 64, "Drums_MainGroove.wav", False, "+1.2 dB"), (80, 52, "Drums_BridgeOut.wav", False, "")]),
        (3, "Bass DI", "#00ACC1", False, True, 1, [(16, 64, "Bass_P_Track03.wav", False, ""), (80, 32, "Bass_Bridge.wav", False, "")]),
        (4, "Elec Gtr L", "#1E88E5", False, False, 2, [(48, 32, "GtrL_Chorus_Amp.wav", False, ""), (80, 32, "GtrL_Bridge_Clean.wav", False, ""), (112, 22, "GtrL_Outro.wav", False, "")]),
        (5, "Elec Gtr R", "#3949AB", False, False, 2, [(48, 32, "GtrR_Chorus_Amp.wav", False, ""), (80, 32, "GtrR_Bridge_Muted.wav", True, "")]),
        (6, "Synth Pad", "#8E24AA", True, False, 0, [(0, 48, "Prophet_IntroPad.mid", False, ""), (80, 54, "Prophet_Finale.mid", False, "")]),
    ]
    lane_h = (tl_h - ruler_h) / len(lanes)

    for li, (t_idx, t_name, t_col, is_m, is_s, ch_mode, clips) in enumerate(lanes):
        ly = tl_y + ruler_h + li * lane_h
        col = QColor(t_col)

        # Brushed Gunmetal Sticky Left Track Header
        draw_brushed_metal(
            p,
            QRectF(14, ly, hdr_w, lane_h),
            0.0,
            QColor("#2A2E35") if li % 2 == 0 else QColor("#24282E"),
            QColor("#202329") if li % 2 == 0 else QColor("#1B1E23"),
            STRIP,
        )
        draw_rounded_box(p, QRectF(15, ly + 2, 6, lane_h - 4), 2, col)
        p.setPen(TXT_SEC)
        p.setFont(font(8, True, True))
        p.drawText(QRectF(28, ly + 10, 44, 18), Qt.AlignmentFlag.AlignVCenter, f"CH {t_idx:02d}")
        p.setPen(TXT_PRI)
        p.setFont(font(11, True))
        p.drawText(QRectF(28, ly + 32, 126, 26), Qt.AlignmentFlag.AlignVCenter, t_name)

        # SSL Backlit Compact M / S buttons
        draw_backlit_btn(p, QRectF(160, ly + 26, 28, 28), "M", is_m, RED, 9)
        draw_backlit_btn(p, QRectF(193, ly + 26, 28, 28), "S", is_s, AMBER, 9)

        p.setPen(QPen(QColor(52, 57, 66, 140), 1.0))
        p.drawLine(QPointF(tl_x, ly + lane_h), QPointF(tl_x + tl_w, ly + lane_h))

        for c_start, c_len, c_name, c_muted, gain_tag in clips:
            cx1, cx2 = sec_to_x(c_start), sec_to_x(c_start + c_len)
            clip_rect = QRectF(cx1 + 2, ly + 6, max(20.0, cx2 - cx1 - 4), lane_h - 12)
            hdr_h = 20.0
            body_top = clip_rect.top() + hdr_h
            body_h = max(8.0, clip_rect.height() - hdr_h - 2.0)

            fill_col = QColor(col.red(), col.green(), col.blue(), 44 if c_muted else 88)
            draw_rounded_box(p, clip_rect, 6, fill_col, col if not c_muted else TXT_MUT, 1.3)
            # Dark clip header bar + colored top trim
            draw_rounded_box(p, QRectF(clip_rect.left() + 1, clip_rect.top() + 1, clip_rect.width() - 2, hdr_h), 5, QColor(12, 15, 20, 175 if c_muted else 210))
            draw_rounded_box(p, QRectF(clip_rect.left() + 1, clip_rect.top() + 1, clip_rect.width() - 2, 3.0), 1.5, col if not c_muted else TXT_MUT)

            wave_col = QColor(168, 176, 188, 95) if c_muted else QColor(
                min(255, int(224 * 0.78 + col.red() * 0.22)),
                min(255, int(232 * 0.78 + col.green() * 0.22)),
                min(255, int(244 * 0.78 + col.blue() * 0.22)),
                238,
            )

            p.save()
            body_clip = QPainterPath()
            body_clip.addRect(QRectF(clip_rect.left() + 2, body_top, clip_rect.width() - 4, body_h))
            p.setClipPath(body_clip)

            if ch_mode == 0:
                # MIDI Note Preview Bars
                note_col = QColor(240, 244, 248, 110 if c_muted else 225)
                for ni in range(18):
                    nx = clip_rect.left() + 6 + (ni / 18.0) * (clip_rect.width() - 16)
                    nw = max(8.0, (clip_rect.width() / 22.0) * (0.7 if ni % 3 else 1.2))
                    pitch_frac = ((ni * 5 + li * 3) % 11) / 11.0
                    ny = body_top + 3 + (1.0 - pitch_frac) * (body_h - 10)
                    draw_rounded_box(p, QRectF(nx, ny, nw, 5.5), 1.5, note_col, col, 0.7)
            else:
                # Crisp REAPER-Style High-Res Bipolar Mono or Stacked Stereo L/R Waveforms
                def draw_bipolar_wave_lane(lane_y: float, lane_height: float, seed_off: float) -> None:
                    mid_y = lane_y + lane_height * 0.5
                    half_h = lane_height * 0.45
                    p.setPen(QPen(QColor(255, 255, 255, 42 if not c_muted else 20), 0.8))
                    p.drawLine(QPointF(clip_rect.left() + 2, mid_y), QPointF(clip_rect.right() - 2, mid_y))
                    p.setPen(QPen(wave_col, 1.35))
                    wx = clip_rect.left() + 3.0
                    k = 0
                    while wx < clip_rect.right() - 3.0:
                        # Realistic transient + envelope modulation (drums have sharp spikes, vocals swell)
                        env = 0.32 + 0.68 * abs(math.sin(k * 0.08 + li * 1.3 + seed_off))
                        transient = 1.0 if (li == 1 and k % 9 == 0) else (0.72 + 0.28 * math.sin(k * 0.53 + seed_off))
                        pos_pk = min(1.0, env * transient * (0.65 + 0.35 * abs(math.sin(k * 0.91 + seed_off))))
                        neg_pk = min(1.0, env * transient * (0.58 + 0.42 * abs(math.cos(k * 0.77 + seed_off * 1.4))))
                        p.drawLine(QPointF(wx, mid_y - pos_pk * half_h), QPointF(wx, mid_y + neg_pk * half_h))
                        wx += 1.6
                        k += 1

                if ch_mode == 2:
                    half_b = body_h * 0.5
                    draw_bipolar_wave_lane(body_top, half_b - 0.5, 0.0)
                    draw_bipolar_wave_lane(body_top + half_b + 0.5, half_b - 0.5, 1.7)
                    p.setPen(QPen(QColor(0, 0, 0, 120), 0.9))
                    p.drawLine(QPointF(clip_rect.left() + 2, body_top + half_b), QPointF(clip_rect.right() - 2, body_top + half_b))
                else:
                    draw_bipolar_wave_lane(body_top, body_h, 0.4)

            p.restore()

            p.setPen(TXT_MUT if c_muted else QColor("#F7F4EC"))
            p.setFont(font(8, True))
            tag = f"[M] {c_name}" if c_muted else c_name
            if gain_tag:
                tag = f"{tag} [{gain_tag}]"
            p.drawText(QRectF(clip_rect.left() + 7, clip_rect.top() + 3, clip_rect.width() - 42, 16), Qt.AlignmentFlag.AlignVCenter, tag)
            p.setPen(TXT_SEC)
            p.setFont(font(7, True, True))
            p.drawText(QRectF(clip_rect.right() - 36, clip_rect.top() + 3, 30, 16), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, "MIDI" if ch_mode == 0 else "WAV")

    # Active Cyan Loop Selection Overlay (48s..80s)
    lx1, lx2 = sec_to_x(48), sec_to_x(80)
    draw_rounded_box(p, QRectF(lx1, tl_y + ruler_h, lx2 - lx1, tl_h - ruler_h), 0, QColor(41, 182, 246, 28))
    p.setPen(QPen(CYAN, 2.2))
    p.drawLine(QPointF(lx1, tl_y), QPointF(lx1, tl_y + tl_h))
    p.drawLine(QPointF(lx2, tl_y), QPointF(lx2, tl_y + tl_h))
    draw_rounded_box(p, QRectF(lx1 - 8, tl_y + 24, 16, 22), 4, CYAN)
    draw_rounded_box(p, QRectF(lx2 - 8, tl_y + 24, 16, 22), 4, CYAN)

    # Glowing Crimson / Amber Tape-Deck Playhead Needle (at 64s)
    ph_x = sec_to_x(64)
    p.setPen(QPen(QColor(255, 23, 68, 72), 8.0))
    p.drawLine(QPointF(ph_x, tl_y), QPointF(ph_x, tl_y + tl_h))
    p.setPen(QPen(CRIMSON, 2.6))
    p.drawLine(QPointF(ph_x, tl_y), QPointF(ph_x, tl_y + tl_h))
    tri = QPainterPath()
    tri.moveTo(ph_x - 10, tl_y)
    tri.lineTo(ph_x + 10, tl_y)
    tri.lineTo(ph_x, tl_y + 14)
    tri.closeSubpath()
    p.setBrush(QBrush(LED_AMBER))
    p.setPen(QPen(CRIMSON, 1.5))
    p.drawPath(tri)

    p.end()
    return img


def render_android_inputs_qr() -> QImage:
    """Renders dual-panel v2.0.0 Brushed Rack Showcase: Track Input Picker (left) + QR Quick-Connect (right)."""
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    # --- Left Panel: Track Input Picker Rack Module ---
    lx, ly, lw, lh = 22.0, 22.0, 748.0, H - 44.0
    draw_brushed_metal(p, QRectF(lx, ly, lw, lh), 12.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    draw_hex_screw(p, lx + 14, ly + 14, 4.2)
    draw_hex_screw(p, lx + lw - 14, ly + 14, 4.2)
    draw_hex_screw(p, lx + 14, ly + lh - 14, 4.2)
    draw_hex_screw(p, lx + lw - 14, ly + lh - 14, 4.2)

    p.setBrush(QBrush(QColor("#8E24AA")))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(lx + 38, ly + 44), 8, 8)
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 56, ly + 18, 420, 18), Qt.AlignmentFlag.AlignVCenter, "CH 08  •  RECORDING INPUT PATCHBAY")
    p.setPen(TXT_PRI)
    p.setFont(font(16, True))
    p.drawText(QRectF(lx + 56, ly + 38, 420, 26), Qt.AlignmentFlag.AlignVCenter, "Prophet Pad")
    p.setPen(CYAN)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 56, ly + 66, 540, 20), Qt.AlignmentFlag.AlignVCenter, "Active: MIDI: Arturia KeyLab 61 (Ch 1)")

    # Segmented Rack Mode Tabs: MONO | STEREO | MIDI (active) | NONE
    tab_y = ly + 100
    draw_recessed_glass(p, QRectF(lx + 20, tab_y, lw - 40, 44), 7.0, BORDER, 1.2)
    tab_w = (lw - 52) / 4.0
    for ti, tlbl in enumerate(["MONO", "STEREO", "MIDI", "NONE"]):
        tx = lx + 26 + ti * tab_w
        act = tlbl == "MIDI"
        draw_backlit_btn(p, QRectF(tx, tab_y + 5, tab_w - 4, 34), tlbl, act, CYAN, 10)

    # MIDI Channel selector rack bay
    ch_y = tab_y + 56
    draw_recessed_glass(p, QRectF(lx + 20, ch_y, lw - 40, 114), 8.0, BORDER, 1.2)
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 34, ch_y + 10, 220, 20), Qt.AlignmentFlag.AlignVCenter, "MIDI CHANNEL ROUTING")
    p.setPen(CYAN)
    p.drawText(QRectF(lx + lw - 184, ch_y + 10, 148, 20), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, "CHANNEL 1")

    chips = ["ALL CH"] + [f"CH {i}" for i in range(1, 17)]
    cx, cy_c = lx + 34, ch_y + 38
    for chip in chips:
        cw = 92.0 if chip == "ALL CH" else 63.0
        if cx + cw > lx + lw - 30:
            cx = lx + 34
            cy_c += 35.0
        act = chip == "CH 1"
        draw_backlit_btn(p, QRectF(cx, cy_c, cw, 28), chip, act, CYAN, 9)
        cx += cw + 7.0

    # MIDI Input Device Bays
    dev_y = ch_y + 132
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 24, dev_y, 260, 20), Qt.AlignmentFlag.AlignVCenter, "MIDI INPUT DEVICE")

    midi_rows = [
        ("ALL", "All MIDI Inputs", "Receives from every enabled MIDI port (Ch 1 • 6113)", False),
        ("VKB", "Virtual MIDI Keyboard", "REAPER built-in virtual keyboard (Ch 1 • 6081)", False),
        ("M1", "Arturia KeyLab 61", "MIDI Port #0 (Ch 1 • 4097)", True),
        ("M2", "Focusrite Scarlett 4i4 MIDI", "MIDI Port #1 (Ch 1 • 4129)", False),
    ]
    ry = dev_y + 28
    for badge, title, sub, active in midi_rows:
        draw_brushed_metal(
            p,
            QRectF(lx + 20, ry, lw - 40, 80),
            8.0,
            QColor("#323842") if active else CHASSIS_HI,
            QColor("#252B34") if active else ELEV,
            STRIP,
            CYAN if active else None,
        )
        draw_recessed_glass(p, QRectF(lx + 32, ry + 22, 54, 36), 5.0, CYAN if active else BORDER, 1.1)
        p.setPen(CYAN if active else TXT_SEC)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(lx + 32, ry + 22, 54, 36), Qt.AlignmentFlag.AlignCenter, badge)
        p.setPen(QColor("#F7F4EC") if active else TXT_PRI)
        p.setFont(font(13, True))
        p.drawText(QRectF(lx + 98, ry + 16, lw - 186, 24), Qt.AlignmentFlag.AlignVCenter, title)
        p.setPen(TXT_MUT)
        p.setFont(font(9, False, True))
        p.drawText(QRectF(lx + 98, ry + 42, lw - 186, 20), Qt.AlignmentFlag.AlignVCenter, sub)
        draw_led_dot(p, lx + lw - 46, ry + 40, 5.5, CYAN, active)
        ry += 91.0

    # --- Right Panel: QR Quick-Connect & Connection Settings Rack Module ---
    rx, ry0, rw, rh = 792.0, 22.0, W - 814.0, H - 44.0
    draw_brushed_metal(p, QRectF(rx, ry0, rw, rh), 12.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    draw_hex_screw(p, rx + 14, ry0 + 14, 4.2)
    draw_hex_screw(p, rx + rw - 14, ry0 + 14, 4.2)
    draw_hex_screw(p, rx + 14, ry0 + rh - 14, 4.2)
    draw_hex_screw(p, rx + rw - 14, ry0 + rh - 14, 4.2)

    logo_path = REPO_ROOT / "branding" / "reamix_logo.png"
    if logo_path.is_file():
        logo_q = QImage(str(logo_path)).scaled(
            46, 46, Qt.AspectRatioMode.KeepAspectRatio, Qt.TransformationMode.SmoothTransformation
        )
        p.drawImage(QPointF(rx + 28, ry0 + 22), logo_q)
    p.setPen(TXT_PRI)
    p.setFont(font(15, True))
    p.drawText(QRectF(rx + 86, ry0 + 20, rw - 106, 24), Qt.AlignmentFlag.AlignVCenter, "Quick-Connect & Pairing")
    p.setPen(LED_AMBER)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(rx + 86, ry0 + 46, rw - 106, 20), Qt.AlignmentFlag.AlignVCenter, "REAMIX REMOTE v2.0.0  •  ANALOG CONSOLE")

    # Prominent Backlit "SCAN PC QR CODE" Hardware Button
    draw_backlit_btn(p, QRectF(rx + 22, ry0 + 84, rw - 44, 48), "SCAN PC QR CODE", True, CYAN, 12)

    # Smoked-Glass QR Viewfinder Window
    vf_y = ry0 + 146
    vf_h = 330.0
    draw_recessed_glass(p, QRectF(rx + 22, vf_y, rw - 44, vf_h), 10.0, BORDER, 1.4)
    frame_s = 216.0
    fx = rx + (rw - frame_s) / 2.0
    fy = vf_y + 38.0
    draw_rounded_box(p, QRectF(fx, fy, frame_s, frame_s), 9.0, QColor("#12151B"), QColor(41, 182, 246, 110), 1.4)

    qr_m = 28.0
    qr_inner = frame_s - qr_m * 2
    draw_rounded_box(p, QRectF(fx + qr_m, fy + qr_m, qr_inner, qr_inner), 5.0, QColor("#F5F3EE"))
    cell = qr_inner / 15.0
    for gx_i in range(15):
        for gy_i in range(15):
            in_finder = (
                (gx_i < 4 and gy_i < 4)
                or (gx_i >= 11 and gy_i < 4)
                or (gx_i < 4 and gy_i >= 11)
            )
            bit = in_finder or (((gx_i * 7 + gy_i * 13 + gx_i * gy_i) % 3) == 0)
            if (gx_i in (1, 2) and gy_i in (1, 2)) or (gx_i in (12, 13) and gy_i in (1, 2)) or (gx_i in (1, 2) and gy_i in (12, 13)):
                bit = False
            if (gx_i == 2 and gy_i == 2) or (gx_i == 12 and gy_i == 2) or (gx_i == 2 and gy_i == 12):
                bit = True
            if bit:
                p.setBrush(QBrush(QColor("#090A0C")))
                p.setPen(Qt.PenStyle.NoPen)
                p.drawRect(QRectF(fx + qr_m + gx_i * cell + 2, fy + qr_m + gy_i * cell + 2, cell - 1, cell - 1))

    clen = 28.0
    p.setPen(QPen(CYAN, 4.0, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
    p.drawLine(QPointF(fx, fy + clen), QPointF(fx, fy))
    p.drawLine(QPointF(fx, fy), QPointF(fx + clen, fy))
    p.drawLine(QPointF(fx + frame_s - clen, fy), QPointF(fx + frame_s, fy))
    p.drawLine(QPointF(fx + frame_s, fy), QPointF(fx + frame_s, fy + clen))
    p.drawLine(QPointF(fx, fy + frame_s - clen), QPointF(fx, fy + frame_s))
    p.drawLine(QPointF(fx, fy + frame_s), QPointF(fx + clen, fy + frame_s))
    p.drawLine(QPointF(fx + frame_s - clen, fy + frame_s), QPointF(fx + frame_s, fy + frame_s))
    p.drawLine(QPointF(fx + frame_s, fy + frame_s), QPointF(fx + frame_s, fy + frame_s - clen))
    p.setPen(QPen(PHOSPHOR, 2.5))
    p.drawLine(QPointF(fx + 10, fy + frame_s * 0.48), QPointF(fx + frame_s - 10, fy + frame_s * 0.48))

    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(rx + 30, vf_y + vf_h - 46, rw - 60, 32), Qt.AlignmentFlag.AlignCenter, "reamix://connect?host=192.168.1.42&port=8080")

    # Smoked-Glass Host IP & Port Readout Bays
    fy2 = vf_y + vf_h + 18
    draw_recessed_glass(p, QRectF(rx + 22, fy2, rw - 174, 56), 7.0, CYAN, 1.3)
    p.setPen(LED_AMBER)
    p.setFont(font(8, True, True))
    p.drawText(QRectF(rx + 34, fy2 + 6, 200, 16), Qt.AlignmentFlag.AlignVCenter, "HOST IP ADDRESS")
    p.setPen(TXT_PRI)
    p.setFont(font(13, True, True))
    p.drawText(QRectF(rx + 34, fy2 + 24, 240, 26), Qt.AlignmentFlag.AlignVCenter, "192.168.1.42")

    draw_recessed_glass(p, QRectF(rx + rw - 142, fy2, 120, 56), 7.0, BORDER, 1.2)
    p.setPen(TXT_SEC)
    p.setFont(font(8, True, True))
    p.drawText(QRectF(rx + rw - 130, fy2 + 6, 96, 16), Qt.AlignmentFlag.AlignVCenter, "PORT")
    p.setPen(LED_AMBER)
    p.setFont(font(13, True, True))
    p.drawText(QRectF(rx + rw - 130, fy2 + 24, 96, 26), Qt.AlignmentFlag.AlignVCenter, "8080")

    # Smoked-Glass Emerald Connected Banner with Hardware LED
    by2 = fy2 + 72
    draw_recessed_glass(p, QRectF(rx + 22, by2, rw - 44, 56), 7.5, GREEN, 1.4)
    draw_led_dot(p, rx + 42, by2 + 28, 5.5, GREEN, True)
    p.setPen(GREEN)
    p.setFont(font(11, True))
    p.drawText(QRectF(rx + 58, by2 + 6, rw - 90, 22), Qt.AlignmentFlag.AlignVCenter, "Connected to 192.168.1.42:8080 (14 ms)")
    p.setPen(TXT_PRI)
    p.setFont(font(10, False, True))
    p.drawText(QRectF(rx + 58, by2 + 28, rw - 90, 22), Qt.AlignmentFlag.AlignVCenter, "REAPER WebRC Online  •  ReaMix Bridge v2.7 Active")

    # Rack Mode Switches (WI-FI LAN / USB ADB / USB TETHER)
    my = by2 + 72
    mw = (rw - 60) / 3.0
    for mi, (mlbl, act) in enumerate([("WI-FI LAN", True), ("USB (ADB)", False), ("USB TETHER", False)]):
        mx = rx + 22 + mi * (mw + 8)
        draw_backlit_btn(p, QRectF(mx, my, mw, 44), mlbl, act, CYAN, 10)

    p.end()
    return img


def render_android_dynamics() -> QImage:
    """Renders the v2.2.1 Graphical Dynamics Visualizer (Compressor oscilloscope + transfer curve + GR meter + knobs)."""
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    # 1. 19-Inch Outboard Rack Faceplate Header
    draw_brushed_metal(p, QRectF(18, 14, W - 36, 66), 9.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    draw_hex_screw(p, 30, 26, 4.2)
    draw_hex_screw(p, 30, 68, 4.2)
    draw_hex_screw(p, W - 30, 26, 4.2)
    draw_hex_screw(p, W - 30, 68, 4.2)

    p.setBrush(QBrush(AMBER))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(54, 47), 7.5, 7.5)
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(72, 20, 560, 18), Qt.AlignmentFlag.AlignVCenter, "TRACK #2 DRUMS BUS  •  OUTBOARD DYNAMICS FX 2")
    p.setPen(TXT_PRI)
    p.setFont(font(15, True))
    p.drawText(QRectF(72, 40, 560, 28), Qt.AlignmentFlag.AlignVCenter, "VST: ReaComp (Cockos)  —  Bus Compressor")

    draw_recessed_glass(p, QRectF(W - 236, 26, 92, 42), 6.0, GREEN, 1.4)
    draw_led_dot(p, W - 214, 47, 5.0, GREEN, True)
    p.setPen(GREEN)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(W - 200, 26, 52, 42), Qt.AlignmentFlag.AlignVCenter, "ACTIVE")
    draw_brushed_metal(p, QRectF(W - 134, 26, 48, 42), 6.0, CHASSIS_HI, ELEV, STRIP)
    p.setPen(CYAN)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(W - 134, 26, 48, 42), Qt.AlignmentFlag.AlignCenter, "SYNC")
    draw_brushed_metal(p, QRectF(W - 78, 26, 36, 42), 6.0, CHASSIS_HI, ELEV, STRIP)
    p.setPen(TXT_PRI)
    p.setFont(font(14, True))
    p.drawText(QRectF(W - 78, 26, 36, 42), Qt.AlignmentFlag.AlignCenter, "×")

    # 2. Preset Strip + VISUALIZER | ALL PARAMS Switcher
    draw_recessed_glass(p, QRectF(18, 90, 620, 42), 7.0, BORDER, 1.2)
    p.setPen(LED_AMBER)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(40, 90, 576, 42), Qt.AlignmentFlag.AlignCenter, "PRESET: SSL Punchy Drum Bus (4:1)")

    draw_recessed_glass(p, QRectF(654, 90, 310, 42), 7.0, BORDER, 1.2)
    draw_backlit_btn(p, QRectF(659, 95, 148, 32), "VISUALIZER", True, LED_AMBER, 10)
    draw_backlit_btn(p, QRectF(811, 95, 148, 32), "ALL PARAMS", False, CYAN, 10)

    draw_recessed_glass(p, QRectF(980, 90, W - 998, 42), 7.0, QColor(255, 183, 77, 155), 1.2)
    p.setPen(LED_AMBER)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(980, 90, W - 998, 42), Qt.AlignmentFlag.AlignCenter, "COMPRESSOR  •  GR: -5.4 dB  •  IN: -11.2 dB")

    # 3. Main Visualizer Deck: Left Scrolling Oscilloscope + Middle Transfer Curve + Right 16-Seg GR Meter
    deck_y, deck_h = 146.0, 356.0
    osc_rect = QRectF(18, deck_y, 820, deck_h)
    curve_rect = QRectF(852, deck_y, 444, deck_h)
    gr_rect = QRectF(1310, deck_y, 112, deck_h)

    # 3A. Scrolling Input + Gain Reduction Oscilloscope with Draggable Threshold Line
    draw_recessed_glass(p, osc_rect, 10.0, BORDER, 1.6)
    ol, or_, ot, ob = osc_rect.left() + 48, osc_rect.right() - 18, osc_rect.top() + 28, osc_rect.bottom() - 22
    ow, oh = or_ - ol, ob - ot

    def dyn_db_y(db: float) -> float:
        return ot + ((0.0 - max(-60.0, min(0.0, db))) / 60.0) * oh

    for db in (0, -12, -24, -36, -48, -60):
        yy = dyn_db_y(float(db))
        p.setPen(QPen(QColor(139, 107, 63, 45), 1.0))
        p.drawLine(QPointF(ol, yy), QPointF(or_, yy))
        p.setPen(TXT_SEC)
        p.setFont(font(8, False, True))
        p.drawText(QRectF(osc_rect.left() + 4, yy - 8, 38, 16), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, f"{db}")

    # Input envelope history (teal/cyan) & Gain Reduction drop-down history (amber/red from top)
    in_fill = QPainterPath()
    gr_fill = QPainterPath()
    gr_trace = QPainterPath()
    n_pts = 110
    thresh_db = -18.0
    for i in range(n_pts):
        xx = ol + (i / (n_pts - 1)) * ow
        # Realistic drum hits crossing -18 dB threshold
        beat = abs(math.sin(i * 0.24)) ** 3.0
        in_db = -36.0 + 28.0 * beat + 4.0 * math.sin(i * 0.7)
        gr_db = -max(0.0, (in_db - thresh_db) * 0.72)
        iy = dyn_db_y(in_db)
        gy_ = dyn_db_y(gr_db)
        if i == 0:
            in_fill.moveTo(xx, ob)
            in_fill.lineTo(xx, iy)
            gr_fill.moveTo(xx, ot)
            gr_fill.lineTo(xx, gy_)
            gr_trace.moveTo(xx, gy_)
        else:
            in_fill.lineTo(xx, iy)
            gr_fill.lineTo(xx, gy_)
            gr_trace.lineTo(xx, gy_)
    in_fill.lineTo(or_, ob)
    in_fill.closeSubpath()
    gr_fill.lineTo(or_, ot)
    gr_fill.closeSubpath()

    p.setBrush(QBrush(QColor(41, 182, 246, 54)))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawPath(in_fill)
    p.setBrush(QBrush(QColor(255, 179, 0, 72)))
    p.drawPath(gr_fill)
    p.setBrush(Qt.BrushStyle.NoBrush)
    p.setPen(QPen(AMBER, 2.2))
    p.drawPath(gr_trace)

    # Draggable Horizontal Threshold Line at -18.0 dB
    ty = dyn_db_y(thresh_db)
    p.setPen(QPen(CRIMSON, 2.0, Qt.PenStyle.DashLine))
    p.drawLine(QPointF(ol, ty), QPointF(or_, ty))
    draw_rounded_box(p, QRectF(or_ - 134, ty - 13, 128, 26), 5.0, QColor(255, 23, 68, 225), QColor("#FF8A80"), 1.2)
    p.setPen(QColor("#FFFFFF"))
    p.setFont(font(9, True, True))
    p.drawText(QRectF(or_ - 134, ty - 13, 128, 26), Qt.AlignmentFlag.AlignCenter, "THRESH -18.0 dB")

    p.setPen(TXT_SEC)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(ol, osc_rect.top() + 6, 360, 18), Qt.AlignmentFlag.AlignVCenter, "LIVE WAVEFORM & GAIN REDUCTION (6s) — DRAG THRESHOLD")

    # 3B. Interactive Transfer Curve (Input dB vs Output dB, -60..0 dB)
    draw_recessed_glass(p, curve_rect, 10.0, BORDER, 1.6)
    cl, cr, ct, cb = curve_rect.left() + 44, curve_rect.right() - 20, curve_rect.top() + 30, curve_rect.bottom() - 32
    cw, ch = cr - cl, cb - ct

    def tx_db(db: float) -> float:
        return cl + ((db + 60.0) / 60.0) * cw

    def ty_db(db: float) -> float:
        return cb - ((db + 60.0) / 60.0) * ch

    for db in (-60, -48, -36, -24, -12, 0):
        xx, yy = tx_db(float(db)), ty_db(float(db))
        p.setPen(QPen(QColor(139, 107, 63, 45), 1.0))
        p.drawLine(QPointF(xx, ct), QPointF(xx, cb))
        p.drawLine(QPointF(cl, yy), QPointF(cr, yy))
        if db in (-60, -36, -12, 0):
            p.setPen(TXT_SEC)
            p.setFont(font(8, False, True))
            p.drawText(QRectF(xx - 16, cb + 6, 32, 16), Qt.AlignmentFlag.AlignCenter, f"{db}")
            p.drawText(QRectF(curve_rect.left() + 4, yy - 8, 34, 16), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, f"{db}")

    # 1:1 Unity reference diagonal
    p.setPen(QPen(QColor(168, 172, 180, 90), 1.3, Qt.PenStyle.DashLine))
    p.drawLine(QPointF(tx_db(-60), ty_db(-60)), QPointF(tx_db(0), ty_db(0)))

    # Soft-knee 4:1 compressor transfer curve (-18 dB threshold, 6 dB knee)
    tcurve = QPainterPath()
    ratio, knee = 4.0, 6.0
    for idx_c in range(121):
        in_d = -60.0 + idx_c * 0.5
        diff = in_d - thresh_db
        if 2.0 * diff < -knee:
            out_d = in_d
        elif 2.0 * diff > knee:
            out_d = thresh_db + diff / ratio
        else:
            x_k = diff + knee * 0.5
            out_d = in_d + (1.0 / ratio - 1.0) * (x_k * x_k) / (2.0 * knee)
        px_c, py_c = tx_db(in_d), ty_db(out_d)
        if idx_c == 0:
            tcurve.moveTo(px_c, py_c)
        else:
            tcurve.lineTo(px_c, py_c)
    p.setPen(QPen(QColor(38, 229, 200, 68), 8.0))
    p.drawPath(tcurve)
    p.setPen(QPen(PHOSPHOR, 2.8))
    p.drawPath(tcurve)

    # Live glowing input operating dot (-11.2 dB -> -16.3 dB)
    dot_x, dot_y = tx_db(-11.2), ty_db(-16.3)
    draw_led_dot(p, dot_x, dot_y, 7.5, AMBER, True)
    p.setPen(TXT_SEC)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(cl, curve_rect.top() + 6, cw, 18), Qt.AlignmentFlag.AlignVCenter, "TRANSFER CURVE (4.0:1  •  6 dB KNEE)")

    # 3C. 16-Segment Gain Reduction LED Ladder Meter
    draw_recessed_glass(p, gr_rect, 10.0, BORDER, 1.6)
    p.setPen(AMBER)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(gr_rect.left(), gr_rect.top() + 8, gr_rect.width(), 18), Qt.AlignmentFlag.AlignCenter, "GR METER")
    seg_top = gr_rect.top() + 34
    seg_h = (gr_rect.height() - 78) / 16.0
    lit_segs = 6  # -5.4 dB
    for s in range(16):
        sy = seg_top + s * seg_h
        is_lit = s < lit_segs
        scol = CRIMSON if s >= 10 else (AMBER if s >= 4 else LED_AMBER)
        fill = scol if is_lit else QColor(scol.red(), scol.green(), scol.blue(), 34)
        draw_rounded_box(p, QRectF(gr_rect.left() + 20, sy + 1.5, gr_rect.width() - 40, seg_h - 4.0), 2.5, fill)
    p.setPen(AMBER)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(gr_rect.left(), gr_rect.bottom() - 32, gr_rect.width(), 24), Qt.AlignmentFlag.AlignCenter, "-5.4 dB")

    # 4. Bottom Analog Rotary Knob Bank (6 Dynamics Controls)
    draw_brushed_metal(p, QRectF(18, 518, W - 36, 274), 10.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    draw_hex_screw(p, 30, 530, 4.0)
    draw_hex_screw(p, W - 30, 530, 4.0)
    draw_hex_screw(p, 30, 780, 4.0)
    draw_hex_screw(p, W - 30, 780, 4.0)

    knobs = [
        ("THRESHOLD", "-18.0 dB", 0.35, CRIMSON),
        ("RATIO", "4.0 : 1", -0.20, AMBER),
        ("ATTACK", "10.0 ms", -0.45, CYAN),
        ("RELEASE", "120 ms", -0.10, CYAN),
        ("KNEE", "6.0 dB", 0.15, PHOSPHOR),
        ("MAKEUP", "+3.2 dB", 0.28, GREEN),
    ]
    kw = (W - 96) / len(knobs)
    for ki, (klbl, kval, knorm, kcol) in enumerate(knobs):
        kcx = 48 + ki * kw + kw * 0.5
        kcy = 638.0
        p.setPen(TXT_SEC)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(kcx - 80, 544, 160, 22), Qt.AlignmentFlag.AlignCenter, klbl)
        draw_rotary_pan_knob(p, kcx, kcy, 40.0, knorm, kcol)
        draw_recessed_glass(p, QRectF(kcx - 64, 718, 128, 36), 5.5, QColor(kcol.red(), kcol.green(), kcol.blue(), 155), 1.2)
        p.setPen(kcol)
        p.setFont(font(11, True, True))
        p.drawText(QRectF(kcx - 64, 718, 128, 36), Qt.AlignmentFlag.AlignCenter, kval)

    p.end()
    return img


def render_android_deck() -> QImage:
    """Renders v2.3.0 Analog Studio Stream Deck & Solo Recording Booth (`DeckScreen.kt`)."""
    W, H = 1600, 900
    img = QImage(W, H, QImage.Format.Format_RGBA8888)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)
    p.setRenderHint(QPainter.RenderHint.TextAntialiasing, True)

    draw_top_meter_bridge(p, W, active_mode="DECK", timecode="00:24.812", bars_beats="BAR 13.2.00")

    # Live Recording Quick-Bar below Meter Bridge
    qbar = QRectF(0, 80, W, 42)
    draw_rounded_box(p, qbar, 0.0, QColor("#1F0E12"), QColor(255, 23, 68, 210), 1.4)
    draw_led_dot(p, 26, 101, 5.2, CRIMSON, True)
    p.setPen(CRIMSON)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(40, 80, 195, 42), Qt.AlignmentFlag.AlignVCenter, "REC 00:24.812")
    p.setPen(CYAN)
    p.drawText(QRectF(230, 80, 120, 42), Qt.AlignmentFlag.AlignVCenter, "• TAKE #3")
    p.setPen(TXT_SEC)
    p.drawText(QRectF(352, 80, 100, 42), Qt.AlignmentFlag.AlignVCenter, "• 1 ARM")

    chips = [
        ("SAVE", GREEN, 1138, 92),
        ("NEW TAKE", CYAN, 1240, 120),
        ("RETAKE", LED_AMBER, 1370, 102),
        ("DISCARD", RED, 1482, 104),
    ]
    for lbl, col, cx, cw in chips:
        r = QRectF(cx, 87, cw, 28)
        draw_rounded_box(p, r, 5.0, QColor(col.red(), col.green(), col.blue(), 48), col, 1.3)
        p.setPen(col)
        p.setFont(font(9.5, True, True))
        p.drawText(r, Qt.AlignmentFlag.AlignCenter, lbl)

    # Walnut Wood Side-Cheeks (far left & right)
    draw_walnut_cheek(p, QRectF(0, 124, 14, H - 124), is_left=True)
    draw_walnut_cheek(p, QRectF(W - 14, 124, 14, H - 124), is_left=False)

    # LEFT COLUMN (34%): Booth Tally, Armed Track, Stereo LED VU, Quick Faders
    left_rect = QRectF(24, 136, 514, H - 148)
    draw_brushed_metal(p, left_rect, 10.0, CHASSIS_HI, CHASSIS_MID, STRIP)

    # 1. Smoked-Glass Booth Tally LED Window
    tally_rect = QRectF(left_rect.left() + 14, left_rect.top() + 14, left_rect.width() - 28, 152)
    draw_recessed_glass(p, tally_rect, 8.0, CRIMSON, 1.8)
    draw_hex_screw(p, tally_rect.left() + 14, tally_rect.top() + 16, 4.0)
    draw_led_dot(p, tally_rect.left() + 34, tally_rect.top() + 26, 6.2, CRIMSON, True)
    p.setPen(CRIMSON)
    p.setFont(font(12, True, True))
    p.drawText(QRectF(tally_rect.left() + 48, tally_rect.top() + 12, 260, 28), Qt.AlignmentFlag.AlignVCenter, "● REC • TAKE #3")

    # WAKE pill
    wake_r = QRectF(tally_rect.right() - 86, tally_rect.top() + 13, 74, 24)
    draw_rounded_box(p, wake_r, 5.0, QColor(0, 230, 118, 42), GREEN, 1.2)
    p.setPen(GREEN)
    p.setFont(font(8.5, True, True))
    p.drawText(wake_r, Qt.AlignmentFlag.AlignCenter, "☀ WAKE")

    p.setPen(CRIMSON)
    p.setFont(font(30, True, True))
    p.drawText(QRectF(tally_rect.left() + 16, tally_rect.top() + 44, tally_rect.width() - 32, 60), Qt.AlignmentFlag.AlignVCenter, "00:24.812")
    p.setPen(TXT_SEC)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(tally_rect.left() + 16, tally_rect.bottom() - 36, 220, 26), Qt.AlignmentFlag.AlignVCenter, "BAR 13.2.00")
    p.setPen(CYAN)
    p.drawText(QRectF(tally_rect.right() - 160, tally_rect.bottom() - 36, 144, 26), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, "124.0 BPM")

    # 2. Active Record-Armed Track Panel + Stereo LED VU
    arm_rect = QRectF(left_rect.left() + 14, tally_rect.bottom() + 14, left_rect.width() - 28, 168)
    draw_recessed_glass(p, arm_rect, 8.0, QColor("#E91E63"), 1.6)
    draw_rounded_box(p, QRectF(arm_rect.left() + 12, arm_rect.top() + 14, 6, 32), 3.0, QColor("#E91E63"))
    p.setPen(TXT_PRI)
    p.setFont(font(13, True, True))
    p.drawText(QRectF(arm_rect.left() + 26, arm_rect.top() + 14, 240, 32), Qt.AlignmentFlag.AlignVCenter, "#1 Lead Vocal  ▾")

    # Input Chip, Monitor Cycle, Arm Button
    in_r = QRectF(arm_rect.left() + 14, arm_rect.top() + 58, 118, 30)
    draw_rounded_box(p, in_r, 5.0, QColor(41, 182, 246, 40), CYAN, 1.3)
    p.setPen(CYAN)
    p.setFont(font(9.5, True, True))
    p.drawText(in_r, Qt.AlignmentFlag.AlignCenter, "⇥ IN 1 (MIC)")

    mon_r = QRectF(in_r.right() + 10, arm_rect.top() + 58, 134, 30)
    draw_rounded_box(p, mon_r, 5.0, QColor(255, 183, 77, 45), LED_AMBER, 1.3)
    draw_led_dot(p, mon_r.left() + 14, mon_r.center().y(), 4.0, LED_AMBER, True)
    p.setPen(LED_AMBER)
    p.drawText(QRectF(mon_r.left() + 24, mon_r.top(), mon_r.width() - 28, mon_r.height()), Qt.AlignmentFlag.AlignVCenter, "MON: AUTO")

    draw_backlit_btn(p, QRectF(arm_rect.right() - 52, arm_rect.top() + 14, 38, 32), "R", True, CRIMSON, 11)

    # Horizontal Stereo Segmented LED VU Meter
    vu_y = arm_rect.bottom() - 54
    p.setPen(TXT_MUT)
    p.setFont(font(8.5, True, True))
    p.drawText(QRectF(arm_rect.left() + 12, vu_y, 44, 38), Qt.AlignmentFlag.AlignVCenter, "IN VU")
    vu_box = QRectF(arm_rect.left() + 58, vu_y, arm_rect.width() - 122, 38)
    draw_rounded_box(p, vu_box, 4.0, SLOT, BORDER, 1.0)
    segs = 24
    seg_w = (vu_box.width() - 10 - (segs - 1) * 3.0) / segs
    for row_i, lit_n in enumerate((19, 17)):
        sy = vu_box.top() + 5 + row_i * 15
        for s in range(segs):
            frac = (s + 1) / segs
            if frac > 0.88:
                col_on, col_off = CRIMSON, METER_RED_OFF
            elif frac > 0.72:
                col_on, col_off = AMBER, METER_YELLOW_OFF
            else:
                col_on, col_off = GREEN, METER_GREEN_OFF
            is_on = s < lit_n or s == lit_n + 1
            draw_rounded_box(p, QRectF(vu_box.left() + 5 + s * (seg_w + 3.0), sy, seg_w, 11), 1.5, col_on if is_on else col_off)
    clip_r = QRectF(vu_box.right() + 8, vu_y + 7, 46, 24)
    draw_rounded_box(p, clip_r, 4.0, METER_RED_OFF, BORDER, 1.0)
    p.setPen(TXT_MUT)
    p.setFont(font(8, True, True))
    p.drawText(clip_r, Qt.AlignmentFlag.AlignCenter, "CLIP")

    # 3. Quick Horizontal Analog Faders (Armed Track + Master Monitor)
    def draw_h_fader(rect: QRectF, title: str, db_txt: str, pos: float, is_master: bool) -> None:
        draw_recessed_glass(p, rect, 7.0, BORDER, 1.2)
        p.setPen(QColor("#FF6659") if is_master else TXT_SEC)
        p.setFont(font(9.5, True, True))
        p.drawText(QRectF(rect.left() + 12, rect.top() + 8, 260, 22), Qt.AlignmentFlag.AlignVCenter, title)
        p.setPen(LED_AMBER if is_master else TXT_PRI)
        p.drawText(QRectF(rect.right() - 110, rect.top() + 8, 98, 22), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, db_txt)

        tr_l, tr_r = rect.left() + 26, rect.right() - 26
        tr_y = rect.top() + 56
        draw_rounded_box(p, QRectF(tr_l, tr_y - 4, tr_r - tr_l, 8), 3.0, QColor("#040507"))
        unity_x = tr_l + 0.716 * (tr_r - tr_l)
        p.setPen(QPen(LED_AMBER, 1.6))
        p.drawLine(QPointF(unity_x, tr_y - 16), QPointF(unity_x, tr_y + 16))
        cx = tr_l + pos * (tr_r - tr_l)
        fill_col = QColor("#D32F2F") if is_master else CYAN
        draw_rounded_box(p, QRectF(tr_l, tr_y - 4, cx - tr_l, 8), 3.0, QColor(fill_col.red(), fill_col.green(), fill_col.blue(), 175))
        cap = QRectF(cx - 18, tr_y - 15, 36, 30)
        cap_g = QLinearGradient(cap.left(), cap.top(), cap.left(), cap.bottom())
        if is_master:
            cap_g.setColorAt(0.0, QColor("#FF6659"))
            cap_g.setColorAt(0.5, QColor("#D32F2F"))
            cap_g.setColorAt(1.0, QColor("#5D0C0C"))
        else:
            cap_g.setColorAt(0.0, QColor("#DDDAD1"))
            cap_g.setColorAt(0.5, QColor("#9399A3"))
            cap_g.setColorAt(1.0, QColor("#474C55"))
        draw_rounded_box(p, cap, 4.0, QBrush(cap_g), OUTER_SHADOW, 1.0)
        p.setPen(QPen(QColor("#FFFFFF"), 2.0))
        p.drawLine(QPointF(cx, cap.top() + 3), QPointF(cx, cap.bottom() - 3))

    f1_rect = QRectF(left_rect.left() + 14, arm_rect.bottom() + 16, left_rect.width() - 28, 94)
    draw_h_fader(f1_rect, "TRACK #1 LEVEL  (LEAD VOCAL)", "-1.8 dB", 0.67, False)
    f2_rect = QRectF(left_rect.left() + 14, f1_rect.bottom() + 12, left_rect.width() - 28, 94)
    draw_h_fader(f2_rect, "MASTER MONITOR", "0.0 dB", 0.716, True)

    # Booth Quick Tip Footer inside left column
    tip_rect = QRectF(left_rect.left() + 14, f2_rect.bottom() + 14, left_rect.width() - 28, left_rect.bottom() - f2_rect.bottom() - 28)
    draw_recessed_glass(p, tip_rect, 7.0, BORDER, 1.0)
    p.setPen(TXT_MUT)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(tip_rect.left() + 12, tip_rect.top() + 10, tip_rect.width() - 24, 22), Qt.AlignmentFlag.AlignVCenter, "STUDIO DECK v2.3.0  •  BRIDGE v2.11")
    p.setPen(TXT_SEC)
    p.setFont(font(9.5, False))
    p.drawText(
        QRectF(tip_rect.left() + 12, tip_rect.top() + 34, tip_rect.width() - 24, 56),
        Qt.AlignmentFlag.AlignLeft | Qt.TextFlag.TextWordWrap,
        "Zero-popup solo take stacking, synced Metronome / Pre-Roll / Record Mode LEDs & 12 customizable SWS/REAPER macro pads.",
    )

    # Vertical divider rail
    p.setPen(QPen(BORDER, 2.0))
    p.drawLine(550, 136, 550, H - 12)

    # RIGHT COLUMN (66%): Page Tabs + Illuminated Hardware Pad Matrix
    right_l = 564.0
    right_w = W - 24.0 - right_l

    # Page Tabs Bar (REC BOOTH | SESSION | CUSTOM)
    tabs_bar = QRectF(right_l, 136, right_w, 56)
    draw_brushed_metal(p, tabs_bar, 8.0, CHASSIS_HI, CHASSIS_MID, STRIP)
    tab_defs = [
        ("REC BOOTH", CRIMSON, True),
        ("SESSION", LED_AMBER, False),
        ("CUSTOM (12 PADS)", CYAN, False),
    ]
    tw = (tabs_bar.width() - 24) / 3.0
    for idx, (tlbl, tcol, tsel) in enumerate(tab_defs):
        tr = QRectF(tabs_bar.left() + 8 + idx * (tw + 4), tabs_bar.top() + 8, tw, 40)
        bg_c = QColor(tcol.red(), tcol.green(), tcol.blue(), 52) if tsel else SLOT
        draw_rounded_box(p, tr, 6.0, bg_c, tcol if tsel else BORDER, 1.5 if tsel else 1.0)
        draw_led_dot(p, tr.left() + 20, tr.center().y(), 4.5, tcol, tsel)
        p.setPen(tcol if tsel else TXT_SEC)
        p.setFont(font(11, True, True))
        p.drawText(QRectF(tr.left() + 30, tr.top(), tr.width() - 36, tr.height()), Qt.AlignmentFlag.AlignCenter, tlbl)

    def draw_deck_pad(rect: QRectF, symbol: str, title: str, subtitle: str, accent: QColor, active: bool, hero: bool) -> None:
        if active:
            draw_rounded_box(p, rect.adjusted(-3, -3, 3, 3), 12.0, QColor(accent.red(), accent.green(), accent.blue(), 64))
        outer_g = QLinearGradient(rect.left(), rect.top(), rect.left(), rect.bottom())
        outer_g.setColorAt(0.0, QColor("#2B2F37"))
        outer_g.setColorAt(0.5, QColor("#191C21"))
        outer_g.setColorAt(1.0, QColor("#0E1014"))
        draw_rounded_box(p, rect, 10.0, QBrush(outer_g), accent if (active or hero) else BORDER, 2.0 if active else (1.5 if hero else 1.1))

        inner = rect.adjusted(5, 5, -5, -5)
        in_g = QLinearGradient(inner.left(), inner.top(), inner.left(), inner.bottom())
        if active:
            in_g.setColorAt(0.0, QColor(accent.red(), accent.green(), accent.blue(), 95))
            in_g.setColorAt(0.55, QColor(accent.red(), accent.green(), accent.blue(), 42))
            in_g.setColorAt(1.0, QColor("#101318"))
        elif hero:
            in_g.setColorAt(0.0, QColor(accent.red(), accent.green(), accent.blue(), 50))
            in_g.setColorAt(1.0, QColor("#0E1014"))
        else:
            in_g.setColorAt(0.0, QColor("#232730"))
            in_g.setColorAt(1.0, QColor("#0F1115"))
        draw_rounded_box(p, inner, 7.0, QBrush(in_g), QColor(accent.red(), accent.green(), accent.blue(), 170) if active else QColor(255, 255, 255, 16), 1.0)

        draw_led_dot(p, inner.right() - 14, inner.top() + 14, 5.2 if hero else 4.4, accent, active or hero)

        # Icon glyph
        p.setPen(accent if (active or hero) else QColor(accent.red(), accent.green(), accent.blue(), 225))
        p.setFont(font(22 if hero else 18, True))
        p.drawText(QRectF(inner.left(), inner.top() + (16 if hero else 14), inner.width(), 38), Qt.AlignmentFlag.AlignCenter, symbol)

        # Label
        p.setPen(QColor("#FFFFFF") if active else TXT_PRI)
        p.setFont(font(12 if hero else 11, True, True))
        p.drawText(QRectF(inner.left() + 6, inner.top() + (62 if hero else 58), inner.width() - 12, 26), Qt.AlignmentFlag.AlignCenter, title)

        # Subtitle
        if subtitle:
            p.setPen(accent if active else TXT_SEC)
            p.setFont(font(9.5, True, True))
            p.drawText(QRectF(inner.left() + 6, inner.bottom() - 32, inner.width() - 12, 22), Qt.AlignmentFlag.AlignCenter, subtitle)

    # HERO RECORDING ROW (4 tall pads)
    hero_y = tabs_bar.bottom() + 12
    hero_h = 138.0
    hero_gap = 10.0
    hero_w = (right_w - hero_gap * 3) / 4.0
    hero_specs = [
        ("●", "RECORD", "TAKE #3", CRIMSON, True),
        ("✓", "STOP & SAVE", "NO PC POPUP", GREEN, True),
        ("⧉", "SAVE & NEW TAKE", "ROLL #4", CYAN, True),
        ("↺", "DELETE & RETAKE", "RESTART #3", AMBER, False),
    ]
    for i, (sym, lbl, sub, col, act) in enumerate(hero_specs):
        r = QRectF(right_l + i * (hero_w + hero_gap), hero_y, hero_w, hero_h)
        draw_deck_pad(r, sym, lbl, sub, col, act, hero=True)

    # 4 x 3 CONTROL PAD GRID
    grid_y = hero_y + hero_h + 12
    grid_h = H - 14 - grid_y
    pad_gap = 10.0
    pad_w = (right_w - pad_gap * 3) / 4.0
    pad_h = (grid_h - pad_gap * 2) / 3.0

    ctrl_specs = [
        ("▶", "PLAY / STOP", "SPACE", GREEN, False),
        ("↻", "LOOP", "ON", CYAN, True),
        ("◷", "METRONOME", "CLICK ON", LED_AMBER, True),
        ("⏱", "PRE-ROLL", "REC ON", CYAN, True),
        ("▤", "REC MODE", "TIME PUNCH", LED_AMBER, True),
        ("⏮", "PREV TAKE", "COMPING", CYAN, False),
        ("⏭", "NEXT TAKE", "COMPING", CYAN, False),
        ("✕", "DEL TAKE", "CONFIRM", RED, False),
        ("◀", "◀ MARKER", "JUMP PREV", TXT_PRI, False),
        ("⚑", "+ MARKER", "DROP HERE", GREEN, False),
        ("▶", "MARKER ▶", "JUMP NEXT", TXT_PRI, False),
        ("↶", "UNDO", "CTRL+Z", LED_AMBER, False),
    ]
    for idx, (sym, lbl, sub, col, act) in enumerate(ctrl_specs):
        row = idx // 4
        col_i = idx % 4
        r = QRectF(right_l + col_i * (pad_w + pad_gap), grid_y + row * (pad_h + pad_gap), pad_w, pad_h)
        draw_deck_pad(r, sym, lbl, sub, col, act, hero=False)

    p.end()
    return img


def render_feature_banner(mixer_img: QImage, eq_img: QImage) -> QImage:
    """Renders 1024x500 Analog Console hero banner for docs/images/banner.png."""
    W, H = 1024, 500
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)
    p.setRenderHint(QPainter.RenderHint.SmoothPixmapTransform, True)

    # Brushed gunmetal studio backdrop with warm console glow
    bg_grad = QLinearGradient(0, 0, W, H)
    bg_grad.setColorAt(0.0, QColor("#181B20"))
    bg_grad.setColorAt(0.55, QColor("#121519"))
    bg_grad.setColorAt(1.0, QColor("#0B0D10"))
    p.fillRect(0, 0, W, H, QBrush(bg_grad))

    # Subtle studio grid lines
    p.setPen(QPen(QColor(255, 255, 255, 8), 1.0))
    for gx in range(0, W, 36):
        p.drawLine(gx, 0, gx, H)
    for gy in range(0, H, 36):
        p.drawLine(0, gy, W, gy)

    # Top anodized cyan-to-amber studio accent rail
    top_grad = QLinearGradient(0, 0, W, 0)
    top_grad.setColorAt(0.0, PHOSPHOR)
    top_grad.setColorAt(0.5, CYAN)
    top_grad.setColorAt(1.0, LED_AMBER)
    p.fillRect(0, 0, W, 4, QBrush(top_grad))

    # Left-side walnut accent trim strip
    draw_walnut_cheek(p, QRectF(0, 4, 8, H - 4), is_left=True)

    # App Logo Badge
    logo_path = REPO_ROOT / "branding" / "reamix_logo.png"
    draw_brushed_metal(p, QRectF(42, 46, 94, 94), 20.0, CHASSIS_HI, CHASSIS_MID, STRIP, CYAN)
    if logo_path.is_file():
        logo_q = QImage(str(logo_path)).scaled(
            74, 74, Qt.AspectRatioMode.KeepAspectRatio, Qt.TransformationMode.SmoothTransformation
        )
        p.drawImage(QPointF(52, 56), logo_q)

    # Eyebrow + Title
    p.setPen(LED_AMBER)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(154, 54, 340, 20), Qt.AlignmentFlag.AlignVCenter, "BIBERZAHI RECORDS  •  COCKOS REAPER")
    p.setPen(TXT_PRI)
    p.setFont(font(30, True))
    p.drawText(QRectF(152, 74, 360, 46), Qt.AlignmentFlag.AlignVCenter, "ReaMix Remote")
    p.setPen(CYAN)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(154, 122, 340, 20), Qt.AlignmentFlag.AlignVCenter, "v2.3.0  •  ANALOG CONSOLE & STUDIO DECK")

    # Tagline & description
    p.setPen(TXT_PRI)
    p.setFont(font(16, True))
    p.drawText(QRectF(44, 174, 446, 30), Qt.AlignmentFlag.AlignVCenter, "Wireless & USB Analog Console for REAPER")
    p.setPen(TXT_SEC)
    p.setFont(font(11, False))
    p.drawText(
        QRectF(44, 210, 444, 68),
        Qt.AlignmentFlag.AlignLeft | Qt.TextFlag.TextWordWrap,
        "Studio Deck & Save-and-New-Take comping, 4096-pt Live RTA behind every EQ, Dynamics Visualizers, HD Waveforms & 1-second QR/USB pairing.",
    )

    # 2x2 Hardware LED Feature Pills
    pills = [
        (44, 304, "STUDIO DECK & TAKES", CRIMSON),
        (246, 304, "4096-PT RTA & EQ", CYAN),
        (44, 356, "HD STEREO WAVEFORMS", LED_AMBER),
        (246, 356, "WI-FI QR & USB ~3ms", PHOSPHOR),
    ]
    for px, py, plbl, pcol in pills:
        draw_recessed_glass(p, QRectF(px, py, 190, 40), 7.0, QColor(pcol.red(), pcol.green(), pcol.blue(), 150), 1.3)
        draw_led_dot(p, px + 18, py + 20, 4.2, pcol, True)
        p.setPen(TXT_PRI)
        p.setFont(font(9, True, True))
        p.drawText(QRectF(px + 32, py, 150, 40), Qt.AlignmentFlag.AlignVCenter, plbl)

    # Footer metadata
    p.setPen(TXT_MUT)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(44, 434, 440, 22), Qt.AlignmentFlag.AlignVCenter, "ANDROID 8.0+   •   ZERO ADS   •   LOCAL LAN & USB ONLY")

    # Right-side angled device frames showcasing real v2.0.0 EQ & Mixer screenshots
    def draw_device_shot(shot: QImage, cx: float, cy: float, w: float, h: float, angle: float, bdr_col: QColor) -> None:
        p.save()
        p.translate(cx, cy)
        p.rotate(angle)
        frame = QRectF(-w / 2.0, -h / 2.0, w, h)
        # Drop shadow
        draw_rounded_box(p, frame.translated(6, 10), 16.0, QColor(0, 0, 0, 170))
        # Metallic tablet bezel
        draw_rounded_box(p, frame, 14.0, QColor("#0E1014"), bdr_col, 2.2)
        inner = frame.adjusted(7, 7, -7, -7)
        clip = QPainterPath()
        clip.addRoundedRect(inner, 9.0, 9.0)
        p.setClipPath(clip)
        scaled = shot.scaled(
            int(inner.width()),
            int(inner.height()),
            Qt.AspectRatioMode.IgnoreAspectRatio,
            Qt.TransformationMode.SmoothTransformation,
        )
        p.drawImage(inner.topLeft(), scaled)
        p.restore()

    draw_device_shot(eq_img, 762, 162, 466, 262, -2.8, PHOSPHOR)
    draw_device_shot(mixer_img, 744, 344, 490, 276, 1.8, LED_AMBER)

    p.end()
    return img


def save_qimage(qimg: QImage, name: str) -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    png_path = OUT_DIR / f"{name}.png"
    qimg.save(str(png_path), "PNG")

    pil_img = Image.open(png_path).convert("RGB")
    if DOCS_IMG_DIR.exists():
        pil_img.save(DOCS_IMG_DIR / f"{name}.png", "PNG", optimize=True)

    if WEB_SHOTS_DIR.parent.parent.parent.exists():
        WEB_SHOTS_DIR.mkdir(parents=True, exist_ok=True)
        pil_img.save(WEB_SHOTS_DIR / f"{name}.png", "PNG", optimize=True)
        pil_img.save(WEB_SHOTS_DIR / f"{name}.webp", "WEBP", quality=90, method=6)
    print(f"RENDERED: {png_path} ({qimg.width()}x{qimg.height()})")


def main() -> int:
    app = QGuiApplication(sys.argv)
    fonts_dir = Path(r"C:\Windows\Fonts")
    for fname in ("segoeui.ttf", "segoeuib.ttf", "seguisb.ttf", "consola.ttf", "consolab.ttf", "seguisym.ttf"):
        fpath = fonts_dir / fname
        if fpath.is_file():
            QFontDatabase.addApplicationFont(str(fpath))
    mixer_img = render_android_mixer()
    deck_img = render_android_deck()
    eq_img = render_android_reaeq()
    dynamics_img = render_android_dynamics()
    timeline_img = render_android_timeline()
    inputs_img = render_android_inputs_qr()

    save_qimage(mixer_img, "android-mixer")
    save_qimage(deck_img, "android-deck")
    save_qimage(eq_img, "android-reaeq")
    save_qimage(dynamics_img, "android-dynamics")
    save_qimage(timeline_img, "android-timeline")
    save_qimage(inputs_img, "android-inputs-qr")

    banner_img = render_feature_banner(deck_img, eq_img)
    if DOCS_IMG_DIR.exists():
        banner_path = DOCS_IMG_DIR / "banner.png"
        banner_img.save(str(banner_path), "PNG")
        Image.open(banner_path).convert("RGB").save(banner_path, "PNG", optimize=True)
        print(f"RENDERED: {banner_path} ({banner_img.width()}x{banner_img.height()})")
    del app
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
