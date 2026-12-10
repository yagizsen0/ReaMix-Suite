"""
Pixel-Accurate High-Resolution Android UI Screenshot Renderer for ReaMix Remote.

Faithfully renders the exact Kotlin Jetpack Compose dark studio console screens
using the identical StudioColors palette (#111318, #1B1F27, #262C36, #00E5FF, #00E676,
#FFB300, #E53935, #FF1744) and exact RBJ EQ biquad transfer math from EqMath.kt:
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
)

REPO_ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = REPO_ROOT / "branding" / "screenshots"
WEB_SHOTS_DIR = (
    REPO_ROOT.parent / "biberzahi-portfolio" / "public" / "images" / "projects" / "screenshots"
)

# Exact StudioColors palette from ui/theme/Theme.kt
BG = QColor("#111318")
STRIP = QColor("#1B1F27")
ELEV = QColor("#262C36")
SLOT = QColor("#0E1116")
BORDER = QColor("#323B49")
TXT_PRI = QColor("#ECEFF4")
TXT_SEC = QColor("#9AA6B8")
TXT_MUT = QColor("#677387")
CYAN = QColor("#00E5FF")
GREEN = QColor("#00E676")
AMBER = QColor("#FFB300")
RED = QColor("#E53935")
CRIMSON = QColor("#FF1744")


def font(size: int, bold: bool = False, mono: bool = False) -> QFont:
    f = QFont("Consolas" if mono else "Segoe UI", size)
    f.setWeight(QFont.Weight.Bold if bold else QFont.Weight.Medium)
    return f


def draw_rounded_box(
    p: QPainter,
    rect: QRectF,
    radius: float,
    fill: QColor | QBrush,
    border: QColor | None = None,
    border_w: float = 1.5,
) -> None:
    p.setBrush(QBrush(fill) if isinstance(fill, QColor) else fill)
    if border is not None:
        p.setPen(QPen(border, border_w))
    else:
        p.setPen(Qt.PenStyle.NoPen)
    p.drawRoundedRect(rect, radius, radius)


def draw_top_transport_bar(
    p: QPainter,
    width: int,
    active_mode: str = "MIXER",
    timecode: str = "01:42.385",
    bars_beats: str = "BAR 44.3.00",
) -> None:
    """Renders exact TopTransportBar matching TopTransportBar.kt."""
    draw_rounded_box(p, QRectF(0, 0, width, 74), 0, STRIP)
    p.setPen(QPen(BORDER, 1.5))
    p.drawLine(0, 74, width, 74)

    # Connection badge (USB • 3 ms)
    draw_rounded_box(p, QRectF(16, 15, 134, 44), 8, QColor(0, 229, 255, 38), CYAN, 1.6)
    p.setBrush(QBrush(GREEN))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(32, 37), 5, 5)
    p.setPen(CYAN)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(44, 15, 102, 44), Qt.AlignmentFlag.AlignVCenter, "USB • 3 ms")

    # Mode switcher (Mixer | Timeline)
    draw_rounded_box(p, QRectF(162, 15, 184, 44), 8, SLOT, BORDER, 1.2)
    m_active = active_mode == "MIXER"
    if m_active:
        draw_rounded_box(p, QRectF(166, 19, 86, 36), 6, QColor(0, 229, 255, 52), CYAN, 1.2)
    else:
        draw_rounded_box(p, QRectF(256, 19, 86, 36), 6, QColor(0, 229, 255, 52), CYAN, 1.2)
    p.setFont(font(11, True, True))
    p.setPen(CYAN if m_active else TXT_SEC)
    p.drawText(QRectF(166, 19, 86, 36), Qt.AlignmentFlag.AlignCenter, "Mixer")
    p.setPen(CYAN if not m_active else TXT_SEC)
    p.drawText(QRectF(256, 19, 86, 36), Qt.AlignmentFlag.AlignCenter, "Timeline")

    # Digital Timecode (MM:SS.mmm primary + Bars.Beats secondary)
    draw_rounded_box(p, QRectF(360, 12, 194, 50), 8, SLOT, BORDER, 1.2)
    p.setPen(CYAN)
    p.setFont(font(15, True, True))
    p.drawText(QRectF(368, 13, 178, 28), Qt.AlignmentFlag.AlignCenter, timecode)
    p.setPen(TXT_SEC)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(368, 41, 178, 18), Qt.AlignmentFlag.AlignCenter, bars_beats)

    # Transport buttons: Start, Play (green), Pause, Stop, Rec, RPT, CLK (crisp vector shapes)
    btns = [
        ("START", False, ELEV, TXT_PRI),
        ("PLAY", True, QColor(0, 230, 118, 56), GREEN),
        ("PAUSE", False, ELEV, TXT_PRI),
        ("STOP", False, ELEV, TXT_PRI),
        ("REC", False, ELEV, CRIMSON),
        ("RPT", True, QColor(0, 229, 255, 45), CYAN),
        ("CLK", True, QColor(255, 179, 0, 45), AMBER),
    ]
    bx = 570
    for kind, active, bg, fg in btns:
        bw = 54 if kind in ("RPT", "CLK") else 46
        draw_rounded_box(p, QRectF(bx, 15, bw, 44), 7, bg, fg if active else BORDER, 1.4)
        cx, cy = bx + bw / 2.0, 37.0
        if kind == "START":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawRect(QRectF(cx - 8, cy - 7, 3, 14))
            tri = QPainterPath()
            tri.moveTo(cx + 8, cy - 7)
            tri.lineTo(cx + 8, cy + 7)
            tri.lineTo(cx - 4, cy)
            tri.closeSubpath()
            p.drawPath(tri)
        elif kind == "PLAY":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            tri = QPainterPath()
            tri.moveTo(cx - 5, cy - 8)
            tri.lineTo(cx - 5, cy + 8)
            tri.lineTo(cx + 8, cy)
            tri.closeSubpath()
            p.drawPath(tri)
        elif kind == "PAUSE":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawRoundedRect(QRectF(cx - 6, cy - 7, 4.5, 14), 1, 1)
            p.drawRoundedRect(QRectF(cx + 1.5, cy - 7, 4.5, 14), 1, 1)
        elif kind == "STOP":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawRoundedRect(QRectF(cx - 6.5, cy - 6.5, 13, 13), 2, 2)
        elif kind == "REC":
            p.setBrush(QBrush(fg))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawEllipse(QPointF(cx, cy), 7, 7)
        else:
            p.setPen(fg)
            p.setFont(font(10, True, True))
            p.drawText(QRectF(bx, 15, bw, 44), Qt.AlignmentFlag.AlignCenter, kind)
        bx += bw + 8

    # BPM Badge
    draw_rounded_box(p, QRectF(bx + 6, 15, 112, 44), 7, ELEV, BORDER, 1.2)
    p.setPen(AMBER)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(bx + 6, 15, 112, 44), Qt.AlignmentFlag.AlignCenter, "124.0 BPM")

    # Right utility buttons: Markers, + Track, Pin MST
    ux = width - 310
    for lbl, col in [("Markers", TXT_PRI), ("+ Track", CYAN), ("MST Pin", AMBER)]:
        draw_rounded_box(p, QRectF(ux, 15, 92, 44), 7, ELEV, col if lbl != "Markers" else BORDER, 1.3)
        p.setPen(col)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(ux, 15, 92, 44), Qt.AlignmentFlag.AlignCenter, lbl)
        ux += 100


def render_android_mixer() -> QImage:
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    draw_top_transport_bar(p, W, active_mode="MIXER")

    tracks = [
        ("#1", "Lead Vocal", "#E53935", "FX", "S2", "IN 1", 0.0, False, False, True, 0.72, 0.80, "+1.2 dB", True),
        ("#2", "Kick Bus", "#FB8C00", "FX", "S1", "IN 2", 0.0, False, False, False, 0.68, 0.85, "0.0 dB", False),
        ("#3", "Snare Top", "#FDD835", "FX", "S2", "IN 3", -0.15, False, False, False, 0.63, 0.74, "-1.8 dB", False),
        ("#4", "Overheads", "#43A047", "FX", "", "IN 3/4", 0.0, False, False, False, 0.56, 0.62, "-4.5 dB", False),
        ("#5", "Bass DI", "#00ACC1", "FX", "S1", "IN 5", 0.0, False, True, False, 0.70, 0.78, "0.0 dB", False),
        ("#6", "Elec Gtr L", "#1E88E5", "FX", "S1", "IN 6", -0.65, False, False, False, 0.58, 0.68, "-3.6 dB", False),
        ("#7", "Elec Gtr R", "#3949AB", "FX", "S1", "IN 7", 0.65, False, False, False, 0.58, 0.66, "-3.6 dB", False),
        ("#8", "Prophet Pad", "#8E24AA", "FX", "S2", "MIDI: Ch1", 0.12, True, False, False, 0.46, 0.08, "-9.2 dB", False),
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
        is_master: bool = False,
    ) -> None:
        y = 88.0
        h = H - 102.0
        col = QColor(color_hex)
        bg = QColor("#1F242E") if is_master else STRIP
        bdr = CYAN if selected else (QColor(255, 179, 0, 150) if is_master else BORDER)
        draw_rounded_box(p, QRectF(x, y, w, h), 9, bg, bdr, 2.0 if selected else 1.2)

        # Top color stripe
        draw_rounded_box(p, QRectF(x + 1, y + 1, w - 2, 8), 4, col)

        # Track num + FX/Send pills
        p.setPen(AMBER if is_master else TXT_SEC)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(x + 8, y + 14, 42, 20), Qt.AlignmentFlag.AlignVCenter, idx_lbl)

        rx = x + w - 8
        if send_lbl:
            rx -= 28
            draw_rounded_box(p, QRectF(rx, y + 15, 26, 17), 3, QColor(0, 229, 255, 42))
            p.setPen(CYAN)
            p.setFont(font(8, True, True))
            p.drawText(QRectF(rx, y + 15, 26, 17), Qt.AlignmentFlag.AlignCenter, send_lbl)
            rx -= 4
        if fx_lbl:
            rx -= 28
            draw_rounded_box(p, QRectF(rx, y + 15, 26, 17), 3, QColor(0, 230, 118, 45))
            p.setPen(GREEN)
            p.setFont(font(8, True, True))
            p.drawText(QRectF(rx, y + 15, 26, 17), Qt.AlignmentFlag.AlignCenter, fx_lbl)

        # Track Name box
        draw_rounded_box(p, QRectF(x + 6, y + 38, w - 12, 34), 5, SLOT)
        p.setPen(CYAN if selected else TXT_PRI)
        p.setFont(font(11, True))
        p.drawText(QRectF(x + 10, y + 38, w - 20, 34), Qt.AlignmentFlag.AlignCenter, name)

        # Pan bar
        pan_y = y + 82
        pan_lbl = "C" if abs(pan) < 0.02 else (f"L{int(abs(pan)*100)}" if pan < 0 else f"R{int(pan*100)}")
        draw_rounded_box(p, QRectF(x + 8, pan_y, w - 16, 26), 5, SLOT, BORDER, 1.0)
        mid_x = x + w / 2.0
        bar_w = (w - 24) / 2.0
        p.setPen(QPen(TXT_MUT, 1.5))
        p.drawLine(QPointF(mid_x, pan_y + 4), QPointF(mid_x, pan_y + 22))
        if abs(pan) >= 0.02:
            px1 = mid_x if pan > 0 else mid_x + pan * bar_w
            pw = abs(pan) * bar_w
            draw_rounded_box(p, QRectF(px1, pan_y + 7, pw, 12), 2, CYAN)
        p.setPen(TXT_PRI)
        p.setFont(font(8, True, True))
        p.drawText(QRectF(x + 8, pan_y, w - 16, 26), Qt.AlignmentFlag.AlignCenter, pan_lbl)

        # M / S / R buttons
        btn_y = y + 116
        bw = (w - 24) / 3.0
        btn_specs = [
            ("M", muted, RED),
            ("S", solo, AMBER),
            ("SEL" if is_master else "R", selected if is_master else armed, CYAN if is_master else CRIMSON),
        ]
        for bi, (blbl, act, acol) in enumerate(btn_specs):
            bx = x + 8 + bi * (bw + 4)
            draw_rounded_box(p, QRectF(bx, btn_y, bw, 32), 5, acol if act else ELEV, acol if act else BORDER, 1.2)
            p.setPen(QColor("#0D1016") if act else TXT_SEC)
            p.setFont(font(9 if len(blbl) > 1 else 11, True, True))
            p.drawText(QRectF(bx, btn_y, bw, 32), Qt.AlignmentFlag.AlignCenter, blbl)

        # Input Chip (non-Master)
        fader_top = y + 188
        if in_lbl is not None:
            iy = y + 154
            ibdr = CRIMSON if armed else QColor(0, 229, 255, 130)
            ibg = QColor(255, 23, 68, 42) if armed else SLOT
            itxt = QColor("#FFCDD2") if armed else CYAN
            draw_rounded_box(p, QRectF(x + 8, iy, w - 16, 24), 4, ibg, ibdr, 1.2)
            p.setPen(itxt)
            p.setFont(font(9, True, True))
            p.drawText(QRectF(x + 8, iy, w - 16, 24), Qt.AlignmentFlag.AlignCenter, in_lbl)
        else:
            fader_top = y + 160

        # Vertical Fader + dB ticks + VU meter
        fader_bot = y + h - 54
        fader_h = fader_bot - fader_top
        slot_x = x + w * 0.44

        # dB ticks
        tick_labels = ["+12", "+6", "0", "-6", "-12", "-24", "-48"]
        p.setFont(font(7, False, True))
        for ti, tlbl in enumerate(tick_labels):
            ty = fader_top + (ti / (len(tick_labels) - 1)) * fader_h
            is_zero = tlbl == "0"
            p.setPen(QPen(CYAN if is_zero else TXT_MUT, 1.4 if is_zero else 1.0))
            p.drawLine(QPointF(slot_x - 16, ty), QPointF(slot_x - 6, ty))
            p.setPen(CYAN if is_zero else TXT_MUT)
            p.drawText(QRectF(x + 5, ty - 7, slot_x - x - 23, 14), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, tlbl)

        # Recessed fader track
        draw_rounded_box(p, QRectF(slot_x - 4, fader_top, 8, fader_h), 4, SLOT, BORDER, 1.0)
        cap_y = fader_bot - fader_norm * fader_h
        # Glowing active fill below cap
        accent = AMBER if is_master else CYAN
        draw_rounded_box(p, QRectF(slot_x - 2, cap_y, 4, fader_bot - cap_y), 2, accent)

        # Metallic console fader cap
        cap_w, cap_h = 44.0, 26.0
        cap_grad = QLinearGradient(slot_x, cap_y - cap_h / 2, slot_x, cap_y + cap_h / 2)
        cap_grad.setColorAt(0.0, QColor("#E4EBF3"))
        cap_grad.setColorAt(0.48, QColor("#AEB9C8"))
        cap_grad.setColorAt(0.52, QColor("#8D99AA"))
        cap_grad.setColorAt(1.0, QColor("#D2DCE7"))
        draw_rounded_box(p, QRectF(slot_x - cap_w / 2, cap_y - cap_h / 2, cap_w, cap_h), 5, cap_grad, QColor("#0B0E14"), 1.5)
        p.setPen(QPen(QColor("#111318"), 2.4))
        p.drawLine(QPointF(slot_x - cap_w / 2 + 5, cap_y), QPointF(slot_x + cap_w / 2 - 5, cap_y))
        p.setPen(QPen(accent, 1.4))
        p.drawLine(QPointF(slot_x - 10, cap_y), QPointF(slot_x + 10, cap_y))

        # Vertical VU Meter next to fader
        vu_x = x + w - 24
        vu_w = 14.0
        draw_rounded_box(p, QRectF(vu_x, fader_top, vu_w, fader_h), 3, SLOT, BORDER, 1.0)
        if meter_norm > 0.02:
            m_h = meter_norm * (fader_h - 4)
            vu_grad = QLinearGradient(vu_x, fader_bot, vu_x, fader_top)
            vu_grad.setColorAt(0.0, GREEN)
            vu_grad.setColorAt(0.68, GREEN)
            vu_grad.setColorAt(0.84, AMBER)
            vu_grad.setColorAt(1.0, RED)
            draw_rounded_box(p, QRectF(vu_x + 2, fader_bot - 2 - m_h, vu_w - 4, m_h), 2, vu_grad)
            # Peak hold bar
            peak_y = max(fader_top + 4, fader_bot - 2 - (meter_norm + 0.04) * (fader_h - 4))
            draw_rounded_box(p, QRectF(vu_x + 2, peak_y, vu_w - 4, 3), 1, AMBER if meter_norm > 0.72 else GREEN)

        # Bottom dB readout
        draw_rounded_box(p, QRectF(x + 8, y + h - 42, w - 16, 32), 5, SLOT, CYAN if selected else BORDER, 1.2)
        p.setPen(AMBER if db_text.startswith("+") else TXT_PRI)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(x + 8, y + h - 42, w - 16, 32), Qt.AlignmentFlag.AlignCenter, db_text)

    sx = 14.0
    strip_w = 148.0
    for tr in tracks:
        draw_strip(sx, strip_w, *tr, is_master=False)
        sx += strip_w + 8.0

    # Gold separator + Pinned MASTER Fader docked right
    p.setPen(QPen(QColor(255, 179, 0, 120), 2.5))
    p.drawLine(W - 184, 88, W - 184, H - 14)
    draw_strip(
        W - 174.0,
        160.0,
        "MST",
        "MASTER",
        "#FFB300",
        "FX",
        "",
        None,
        0.0,
        False,
        False,
        False,
        0.70,
        0.82,
        "0.0 dB",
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

    # 1. Header bar
    draw_rounded_box(p, QRectF(18, 14, W - 36, 62), 10, STRIP, BORDER, 1.3)
    p.setBrush(QBrush(RED))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(42, 45), 8, 8)
    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(62, 20, 500, 18), Qt.AlignmentFlag.AlignVCenter, "TRACK #1 LEAD VOCAL • FX 1")
    p.setPen(TXT_PRI)
    p.setFont(font(15, True))
    p.drawText(QRectF(62, 38, 500, 28), Qt.AlignmentFlag.AlignVCenter, "VST: ReaEQ (Cockos)")

    draw_rounded_box(p, QRectF(W - 220, 25, 86, 40), 7, QColor(0, 230, 118, 48), GREEN, 1.4)
    p.setBrush(QBrush(GREEN))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(W - 200, 45), 4.5, 4.5)
    p.setPen(GREEN)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(W - 190, 25, 50, 40), Qt.AlignmentFlag.AlignVCenter, "ON")
    draw_rounded_box(p, QRectF(W - 124, 25, 44, 40), 7, ELEV, BORDER, 1.2)
    p.setPen(CYAN)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(W - 124, 25, 44, 40), Qt.AlignmentFlag.AlignCenter, "SYNC")
    draw_rounded_box(p, QRectF(W - 72, 25, 42, 40), 7, ELEV, BORDER, 1.2)
    p.setPen(TXT_PRI)
    p.setFont(font(13, True))
    p.drawText(QRectF(W - 72, 25, 42, 40), Qt.AlignmentFlag.AlignCenter, "×")

    # 2. Preset bar + View switcher + Wet slider
    draw_rounded_box(p, QRectF(18, 86, 600, 42), 8, SLOT, BORDER, 1.2)
    draw_rounded_box(p, QRectF(24, 91, 34, 32), 6, ELEV)
    draw_rounded_box(p, QRectF(578, 91, 34, 32), 6, ELEV)
    p.setPen(TXT_PRI)
    p.setFont(font(12, True, True))
    p.drawText(QRectF(24, 91, 34, 32), Qt.AlignmentFlag.AlignCenter, "<")
    p.drawText(QRectF(578, 91, 34, 32), Qt.AlignmentFlag.AlignCenter, ">")
    p.drawText(QRectF(66, 86, 504, 42), Qt.AlignmentFlag.AlignCenter, "Preset: Vocal Air & Presence")

    draw_rounded_box(p, QRectF(634, 86, 286, 42), 8, SLOT, BORDER, 1.2)
    draw_rounded_box(p, QRectF(639, 90, 138, 34), 6, QColor(0, 229, 255, 52), CYAN, 1.2)
    p.setFont(font(11, True, True))
    p.setPen(CYAN)
    p.drawText(QRectF(639, 90, 138, 34), Qt.AlignmentFlag.AlignCenter, "EQ Graph")
    p.setPen(TXT_SEC)
    p.drawText(QRectF(781, 90, 134, 34), Qt.AlignmentFlag.AlignCenter, "All Params")

    draw_rounded_box(p, QRectF(936, 86, W - 954, 42), 8, ELEV, BORDER, 1.2)
    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(950, 86, 46, 42), Qt.AlignmentFlag.AlignVCenter, "WET")
    draw_rounded_box(p, QRectF(1002, 104, 330, 6), 3, CYAN)
    p.setBrush(QBrush(CYAN))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(1330, 107), 9, 9)
    p.setPen(CYAN)
    p.drawText(QRectF(1344, 86, 70, 42), Qt.AlignmentFlag.AlignCenter, "100%")

    # 3. Interactive EQ Graph Canvas (20 Hz..24 kHz, ±12 dB)
    gx, gy, gw, gh = 18.0, 140.0, W - 36.0, 348.0
    draw_rounded_box(p, QRectF(gx, gy, gw, gh), 12, SLOT, BORDER, 1.4)

    lp, rp, tp, bp = gx + 54, gx + gw - 24, gy + 24, gy + gh - 34
    plot_w, plot_h = rp - lp, bp - tp

    def freq_to_x(hz: float) -> float:
        return lp + (math.log(hz / 20.0) / math.log(24000.0 / 20.0)) * plot_w

    def db_to_y(db: float) -> float:
        clamped = max(-12.0, min(12.0, db))
        return tp + ((12.0 - clamped) / 24.0) * plot_h

    # Grid lines
    for db in (12, 9, 6, 3, 0, -3, -6, -9, -12):
        yy = db_to_y(db)
        p.setPen(QPen(TXT_SEC if db == 0 else QColor(50, 59, 73, 120), 1.6 if db == 0 else 1.0))
        p.drawLine(QPointF(lp, yy), QPointF(rp, yy))
        if db % 6 == 0:
            p.setPen(TXT_SEC)
            p.setFont(font(9, False, True))
            lbl = f"+{db}" if db > 0 else f"{db}"
            p.drawText(QRectF(gx + 4, yy - 9, 44, 18), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, lbl)

    for hz, flbl in [(20, "20"), (50, "50"), (100, "100"), (200, "200"), (300, "300"), (500, "500"), (1000, "1k"), (2000, "2k"), (3000, "3k"), (5000, "5k"), (10000, "10k"), (20000, "20k")]:
        xx = freq_to_x(hz)
        decade = hz in (100, 1000, 10000)
        p.setPen(QPen(QColor(68, 80, 98, 180 if decade else 95), 1.3 if decade else 0.9))
        p.drawLine(QPointF(xx, tp), QPointF(xx, bp))
        p.setPen(TXT_SEC)
        p.setFont(font(9, False, True))
        p.drawText(QRectF(xx - 20, bp + 6, 40, 20), Qt.AlignmentFlag.AlignCenter, flbl)

    bands = [
        (0, "HP", 85.0, 0.0, 1.40, "#00E5FF", True),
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
    p.setBrush(QBrush(QColor(0, 230, 118, 38)))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawPath(sel_fill)
    p.setBrush(Qt.BrushStyle.NoBrush)
    p.setPen(QPen(QColor(0, 230, 118, 170), 2.0))
    p.drawPath(sel_path)

    # Combined frequency response curve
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
    fill_grad.setColorAt(0.0, QColor(0, 229, 255, 68))
    fill_grad.setColorAt(0.5, QColor(0, 229, 255, 16))
    fill_grad.setColorAt(1.0, QColor(0, 229, 255, 54))
    p.setBrush(QBrush(fill_grad))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawPath(comb_fill)
    p.setBrush(Qt.BrushStyle.NoBrush)
    p.setPen(QPen(CYAN, 3.2, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap, Qt.PenJoinStyle.RoundJoin))
    p.drawPath(comb_path)

    # Draggable colored EQ Band Nodes
    for bidx, btype, bhz, bgain, bbw, bhex, _ in bands:
        cx = freq_to_x(bhz)
        cy = db_to_y(0.0 if btype == "HP" else bgain)
        ncol = QColor(bhex)
        is_sel = bidx == sel_idx
        rad = 18.0 if is_sel else 14.0
        if is_sel:
            p.setBrush(QBrush(QColor(ncol.red(), ncol.green(), ncol.blue(), 75)))
            p.setPen(Qt.PenStyle.NoPen)
            p.drawEllipse(QPointF(cx, cy), rad + 8, rad + 8)
        p.setBrush(QBrush(ncol))
        p.setPen(QPen(QColor("#FFFFFF") if is_sel else ncol, 2.5 if is_sel else 1.5))
        p.drawEllipse(QPointF(cx, cy), rad, rad)
        p.setPen(QColor("#0B0E14"))
        p.setFont(font(11, True, True))
        p.drawText(QRectF(cx - rad, cy - rad, rad * 2, rad * 2), Qt.AlignmentFlag.AlignCenter, str(bidx + 1))

    # Top-right ±12 dB pill + Floating live readout pill
    draw_rounded_box(p, QRectF(gx + gw - 96, gy + 12, 80, 30), 6, ELEV, BORDER, 1.2)
    p.setPen(CYAN)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(gx + gw - 96, gy + 12, 80, 30), Qt.AlignmentFlag.AlignCenter, "±12 dB")

    draw_rounded_box(p, QRectF(W / 2 - 210, gy + 12, 420, 32), 7, QColor(17, 21, 29, 232), CYAN, 1.4)
    p.setPen(TXT_PRI)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(W / 2 - 210, gy + 12, 420, 32), Qt.AlignmentFlag.AlignCenter, "Band 3 • 2.85 kHz • +4.2 dB • 1.25 oct")

    # 4. Band Selector Chips Row + Pinned "+ Add" button
    cy_row = 502.0
    cx_chip = 18.0
    for bidx, btype, _, _, _, bhex, _ in bands:
        ncol = QColor(bhex)
        is_sel = bidx == sel_idx
        draw_rounded_box(
            p,
            QRectF(cx_chip, cy_row, 108, 38),
            8,
            QColor(ncol.red(), ncol.green(), ncol.blue(), 56) if is_sel else ELEV,
            ncol if is_sel else BORDER,
            1.8 if is_sel else 1.2,
        )
        p.setBrush(QBrush(ncol))
        p.setPen(Qt.PenStyle.NoPen)
        p.drawEllipse(QPointF(cx_chip + 18, cy_row + 19), 5.5, 5.5)
        p.setPen(QColor("#FFFFFF") if is_sel else TXT_SEC)
        p.setFont(font(11, True, True))
        p.drawText(QRectF(cx_chip + 30, cy_row, 70, 38), Qt.AlignmentFlag.AlignVCenter, f"{bidx + 1} {btype}")
        cx_chip += 118.0

    draw_rounded_box(p, QRectF(W - 122, cy_row, 104, 38), 8, QColor(0, 229, 255, 45), CYAN, 1.5)
    p.setPen(CYAN)
    p.setFont(font(11, True, True))
    p.drawText(QRectF(W - 122, cy_row, 104, 38), Qt.AlignmentFlag.AlignCenter, "+ Add")

    # 5. Selected Band Controls Card
    draw_rounded_box(p, QRectF(18, 552, W - 36, 240), 11, ELEV, BORDER, 1.3)

    # Top button strip inside card: BAND 3 ON | Reset | Delete | Filter Types
    draw_rounded_box(p, QRectF(34, 566, 126, 36), 7, QColor(0, 230, 118, 56), GREEN, 1.5)
    p.setPen(GREEN)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(34, 566, 126, 36), Qt.AlignmentFlag.AlignCenter, "BAND 3 ON")

    draw_rounded_box(p, QRectF(170, 566, 94, 36), 7, STRIP, BORDER, 1.2)
    p.setPen(TXT_SEC)
    p.drawText(QRectF(170, 566, 94, 36), Qt.AlignmentFlag.AlignCenter, "Reset")

    draw_rounded_box(p, QRectF(274, 566, 102, 36), 7, QColor(229, 57, 53, 38), RED, 1.3)
    p.setPen(RED)
    p.drawText(QRectF(274, 566, 102, 36), Qt.AlignmentFlag.AlignCenter, "× Delete")

    tx = 408.0
    for ftype in ["Band", "Low Shelf", "High Shelf", "High Pass", "Low Pass", "Notch"]:
        act = ftype == "Band"
        tw = 104.0
        draw_rounded_box(p, QRectF(tx, 566, tw, 36), 6, QColor(0, 229, 255, 52) if act else STRIP, CYAN if act else BORDER, 1.3)
        p.setPen(CYAN if act else TXT_SEC)
        p.setFont(font(10, True))
        p.drawText(QRectF(tx, 566, tw, 36), Qt.AlignmentFlag.AlignCenter, ftype)
        tx += tw + 10.0

    # Three precision sliders: FREQ, GAIN (with 0 dB notch), BW
    sliders = [
        ("FREQ", 0.70, "2.85 kHz", None),
        ("GAIN", (4.2 - (-24.0)) / 36.0, "+4.2 dB", 24.0 / 36.0),
        ("BW", (1.25 - 0.05) / 3.95, "1.25 oct", None),
    ]
    sy = 622.0
    for slbl, sfrac, sval, notch in sliders:
        p.setPen(TXT_SEC)
        p.setFont(font(11, True, True))
        p.drawText(QRectF(36, sy, 68, 36), Qt.AlignmentFlag.AlignVCenter, slbl)

        bar_x, bar_w = 114.0, W - 266.0
        draw_rounded_box(p, QRectF(bar_x, sy + 14, bar_w, 8), 4, SLOT)
        draw_rounded_box(p, QRectF(bar_x, sy + 14, bar_w * sfrac, 8), 4, GREEN)
        if notch is not None:
            nx = bar_x + bar_w * notch
            p.setPen(QPen(TXT_SEC, 2.0))
            p.drawLine(QPointF(nx, sy + 5), QPointF(nx, sy + 31))
        thumb_x = bar_x + bar_w * sfrac
        p.setBrush(QBrush(GREEN))
        p.setPen(QPen(QColor("#0B0E14"), 2.0))
        p.drawEllipse(QPointF(thumb_x, sy + 18), 11, 11)

        p.setPen(TXT_PRI)
        p.setFont(font(12, True, True))
        p.drawText(QRectF(W - 140, sy, 108, 36), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, sval)
        sy += 54.0

    p.end()
    return img


def render_android_timeline() -> QImage:
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    draw_top_transport_bar(p, W, active_mode="TIMELINE", timecode="01:04.000", bars_beats="BAR 34.1.00")

    # Timeline Utility Bar
    draw_rounded_box(p, QRectF(14, 84, W - 28, 48), 8, STRIP, BORDER, 1.2)
    t_btns = [
        ("Loop In", CYAN),
        ("Loop Out", CYAN),
        ("Clear Loop", TXT_SEC),
        ("Zoom -", TXT_PRI),
        ("Zoom +", TXT_PRI),
        ("Fit Project", TXT_PRI),
        ("Follow ON", GREEN),
        ("Refresh", CYAN),
    ]
    tx = 24.0
    for lbl, col in t_btns:
        bw = 110.0
        draw_rounded_box(p, QRectF(tx, 92, bw, 32), 6, ELEV, col if col != TXT_PRI else BORDER, 1.2)
        p.setPen(col)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(tx, 92, bw, 32), Qt.AlignmentFlag.AlignCenter, lbl)
        tx += bw + 10.0

    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(W - 320, 84, 294, 48), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, "LOOP: 00:48.0 — 01:20.0")

    # Timeline Workspace Frame
    hdr_w = 224.0
    tl_x = 14.0 + hdr_w
    tl_y = 144.0
    tl_w = W - 28.0 - hdr_w
    tl_h = H - tl_y - 16.0
    ruler_h = 68.0
    total_sec = 140.0

    def sec_to_x(sec: float) -> float:
        return tl_x + (sec / total_sec) * tl_w

    draw_rounded_box(p, QRectF(14, tl_y, W - 28, tl_h), 10, SLOT, BORDER, 1.3)

    # Top-left Track Header Corner
    draw_rounded_box(p, QRectF(14, tl_y, hdr_w, ruler_h), 0, STRIP, BORDER, 1.0)
    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(26, tl_y, hdr_w - 20, ruler_h), Qt.AlignmentFlag.AlignVCenter, "TRACKS (6)")

    # Top Interactive Ruler (Regions + Time ticks + Markers)
    draw_rounded_box(p, QRectF(tl_x, tl_y, tl_w, ruler_h), 0, QColor("#151922"), BORDER, 1.0)

    # Regions bar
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
        p.setPen(QColor("#FFFFFF"))
        p.setFont(font(9, True))
        p.drawText(QRectF(rx1 + 8, tl_y + 4, rx2 - rx1 - 12, 22), Qt.AlignmentFlag.AlignVCenter, rname)

    # Time ticks every 10s (stop before far right border so last label never clips)
    for sec in range(0, int(total_sec), 10):
        xx = sec_to_x(sec)
        p.setPen(QPen(BORDER, 1.0))
        p.drawLine(QPointF(xx, tl_y + 28), QPointF(xx, tl_y + tl_h))
        mm, ss = sec // 60, sec % 60
        p.setPen(TXT_SEC)
        p.setFont(font(9, False, True))
        p.drawText(QRectF(xx + 4, tl_y + 30, 54, 18), Qt.AlignmentFlag.AlignVCenter, f"{mm:02d}:{ss:02d}")

    # Markers flags
    for m_id, m_name, m_sec, m_col in [(1, "Drop", 48, "#FFB300"), (2, "Solo", 92, "#00E5FF")]:
        mx = sec_to_x(m_sec)
        p.setPen(QPen(QColor(m_col), 1.6))
        p.drawLine(QPointF(mx, tl_y + 48), QPointF(mx, tl_y + tl_h))
        draw_rounded_box(p, QRectF(mx, tl_y + 48, 62, 18), 3, QColor(m_col))
        p.setPen(QColor("#0B0E14"))
        p.setFont(font(8, True, True))
        p.drawText(QRectF(mx + 4, tl_y + 48, 56, 18), Qt.AlignmentFlag.AlignVCenter, f"M{m_id} {m_name}")

    # Track Lanes & Media Item Clips
    lanes = [
        (1, "Lead Vocal", "#E53935", False, False, [(16, 30, "Vox_Verse1_Take4.wav", False), (48, 32, "Vox_Chorus1_Main.wav", False), (84, 26, "Vox_Bridge_Comp.wav", False)]),
        (2, "Drums Kit", "#FB8C00", False, False, [(0, 16, "Drums_Intro.wav", False), (16, 64, "Drums_MainGroove.wav", False), (80, 52, "Drums_BridgeOut.wav", False)]),
        (3, "Bass DI", "#00ACC1", False, True, [(16, 64, "Bass_P_Track03.wav", False), (80, 32, "Bass_Bridge.wav", False)]),
        (4, "Elec Gtr L", "#1E88E5", False, False, [(48, 32, "GtrL_Chorus_Amp.wav", False), (80, 32, "GtrL_Bridge_Clean.wav", False), (112, 22, "GtrL_Outro.wav", False)]),
        (5, "Elec Gtr R", "#3949AB", False, False, [(48, 32, "GtrR_Chorus_Amp.wav", False), (80, 32, "GtrR_Bridge_Muted.wav", True)]),
        (6, "Synth Pad", "#8E24AA", True, False, [(0, 48, "Prophet_IntroPad.mid", False), (80, 54, "Prophet_Finale.mid", False)]),
    ]
    lane_h = (tl_h - ruler_h) / len(lanes)

    for li, (t_idx, t_name, t_col, is_m, is_s, clips) in enumerate(lanes):
        ly = tl_y + ruler_h + li * lane_h
        col = QColor(t_col)

        # Sticky left header
        draw_rounded_box(p, QRectF(14, ly, hdr_w, lane_h), 0, STRIP if li % 2 == 0 else QColor("#181C24"), BORDER, 1.0)
        draw_rounded_box(p, QRectF(15, ly + 2, 6, lane_h - 4), 2, col)
        p.setPen(TXT_SEC)
        p.setFont(font(9, True, True))
        p.drawText(QRectF(28, ly + 10, 36, 20), Qt.AlignmentFlag.AlignVCenter, f"#{t_idx}")
        p.setPen(TXT_PRI)
        p.setFont(font(11, True))
        p.drawText(QRectF(28, ly + 32, 130, 26), Qt.AlignmentFlag.AlignVCenter, t_name)

        # Compact M/S buttons on sticky track header
        draw_rounded_box(p, QRectF(162, ly + 24, 28, 28), 5, RED if is_m else ELEV, RED if is_m else BORDER, 1.1)
        p.setPen(QColor("#0B0E14") if is_m else TXT_SEC)
        p.setFont(font(9, True, True))
        p.drawText(QRectF(162, ly + 24, 28, 28), Qt.AlignmentFlag.AlignCenter, "M")

        draw_rounded_box(p, QRectF(195, ly + 24, 28, 28), 5, AMBER if is_s else ELEV, AMBER if is_s else BORDER, 1.1)
        p.setPen(QColor("#0B0E14") if is_s else TXT_SEC)
        p.drawText(QRectF(195, ly + 24, 28, 28), Qt.AlignmentFlag.AlignCenter, "S")

        # Lane separator
        p.setPen(QPen(BORDER, 1.0))
        p.drawLine(QPointF(tl_x, ly + lane_h), QPointF(tl_x + tl_w, ly + lane_h))

        # Media item clips with stylized waveform lines
        for c_start, c_len, c_name, c_muted in clips:
            cx1, cx2 = sec_to_x(c_start), sec_to_x(c_start + c_len)
            clip_rect = QRectF(cx1 + 2, ly + 8, max(20.0, cx2 - cx1 - 4), lane_h - 16)
            fill_col = QColor(col.red(), col.green(), col.blue(), 65 if c_muted else 135)
            draw_rounded_box(p, clip_rect, 6, fill_col, col if not c_muted else TXT_MUT, 1.3)

            # Stylized waveform inside clip
            mid_y = clip_rect.center().y() + 6
            p.setPen(QPen(QColor(255, 255, 255, 55 if c_muted else 115), 1.3))
            wx = clip_rect.left() + 8
            k = 0
            while wx < clip_rect.right() - 8:
                amp = (math.sin(k * 0.7 + li) * 0.5 + 0.5) * (clip_rect.height() * 0.28)
                p.drawLine(QPointF(wx, mid_y - amp), QPointF(wx, mid_y + amp))
                wx += 5
                k += 1

            p.setPen(TXT_MUT if c_muted else QColor("#FFFFFF"))
            p.setFont(font(9, True))
            tag = f"[M] {c_name}" if c_muted else c_name
            p.drawText(QRectF(clip_rect.left() + 8, clip_rect.top() + 3, clip_rect.width() - 14, 18), Qt.AlignmentFlag.AlignVCenter, tag)

    # Active Cyan Loop Selection Overlay (48s..80s) + Draggable L/R handles
    lx1, lx2 = sec_to_x(48), sec_to_x(80)
    draw_rounded_box(p, QRectF(lx1, tl_y + ruler_h, lx2 - lx1, tl_h - ruler_h), 0, QColor(0, 229, 255, 32))
    p.setPen(QPen(CYAN, 2.2))
    p.drawLine(QPointF(lx1, tl_y), QPointF(lx1, tl_y + tl_h))
    p.drawLine(QPointF(lx2, tl_y), QPointF(lx2, tl_y + tl_h))
    draw_rounded_box(p, QRectF(lx1 - 8, tl_y + 24, 16, 22), 4, CYAN)
    draw_rounded_box(p, QRectF(lx2 - 8, tl_y + 24, 16, 22), 4, CYAN)

    # Real-time Bright Playhead Line (at 64s)
    ph_x = sec_to_x(64)
    p.setPen(QPen(QColor("#FFFFFF"), 2.6))
    p.drawLine(QPointF(ph_x, tl_y), QPointF(ph_x, tl_y + tl_h))
    tri = QPainterPath()
    tri.moveTo(ph_x - 9, tl_y)
    tri.lineTo(ph_x + 9, tl_y)
    tri.lineTo(ph_x, tl_y + 13)
    tri.closeSubpath()
    p.setBrush(QBrush(CYAN))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawPath(tri)

    p.end()
    return img


def render_android_inputs_qr() -> QImage:
    """Renders dual-panel showcase: Track Input Picker (left) + Connection & QR Quick-Connect (right)."""
    W, H = 1440, 810
    img = QImage(W, H, QImage.Format.Format_ARGB32)
    img.fill(BG)
    p = QPainter(img)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)

    # --- Left Panel: Track Input Picker Sheet (MIDI + Audio Mono/Stereo/None) ---
    lx, ly, lw, lh = 22.0, 22.0, 748.0, H - 44.0
    draw_rounded_box(p, QRectF(lx, ly, lw, lh), 14, STRIP, BORDER, 1.5)

    p.setBrush(QBrush(QColor("#8E24AA")))
    p.setPen(Qt.PenStyle.NoPen)
    p.drawEllipse(QPointF(lx + 30, ly + 42), 8, 8)
    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 48, ly + 18, 420, 18), Qt.AlignmentFlag.AlignVCenter, "TRACK #8 RECORDING INPUT")
    p.setPen(TXT_PRI)
    p.setFont(font(16, True))
    p.drawText(QRectF(lx + 48, ly + 36, 420, 26), Qt.AlignmentFlag.AlignVCenter, "Prophet Pad")
    p.setPen(CYAN)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 48, ly + 64, 520, 20), Qt.AlignmentFlag.AlignVCenter, "Active: MIDI: Arturia KeyLab 61 (Ch 1)")

    # Segmented tabs: Mono | Stereo | MIDI (active) | None
    tab_y = ly + 98
    draw_rounded_box(p, QRectF(lx + 18, tab_y, lw - 36, 44), 9, SLOT, BORDER, 1.2)
    tab_w = (lw - 48) / 4.0
    for ti, tlbl in enumerate(["Mono", "Stereo", "MIDI", "None"]):
        tx = lx + 24 + ti * tab_w
        act = tlbl == "MIDI"
        if act:
            draw_rounded_box(p, QRectF(tx, tab_y + 4, tab_w - 4, 36), 7, QColor(0, 229, 255, 56), CYAN, 1.3)
        p.setPen(CYAN if act else TXT_SEC)
        p.setFont(font(11, True, True))
        p.drawText(QRectF(tx, tab_y + 4, tab_w - 4, 36), Qt.AlignmentFlag.AlignCenter, tlbl)

    # MIDI Channel selector grid
    ch_y = tab_y + 58
    draw_rounded_box(p, QRectF(lx + 18, ch_y, lw - 36, 150), 10, ELEV, BORDER, 1.2)
    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 32, ch_y + 10, 200, 20), Qt.AlignmentFlag.AlignVCenter, "MIDI CHANNEL")
    p.setPen(CYAN)
    p.drawText(QRectF(lx + lw - 180, ch_y + 10, 148, 20), Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter, "Channel 1")

    chips = ["All Channels"] + [f"Ch {i}" for i in range(1, 17)]
    cx, cy_c = lx + 32, ch_y + 40
    for chip in chips:
        cw = 114.0 if chip == "All Channels" else 62.0
        if cx + cw > lx + lw - 28:
            cx = lx + 32
            cy_c += 34.0
        act = chip == "Ch 1"
        draw_rounded_box(p, QRectF(cx, cy_c, cw, 28), 6, QColor(0, 229, 255, 58) if act else STRIP, CYAN if act else BORDER, 1.2)
        p.setPen(CYAN if act else TXT_SEC)
        p.setFont(font(9, True, True))
        p.drawText(QRectF(cx, cy_c, cw, 28), Qt.AlignmentFlag.AlignCenter, chip)
        cx += cw + 7.0

    # MIDI Device Options List
    dev_y = ch_y + 168
    p.setPen(TXT_SEC)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(lx + 22, dev_y, 260, 20), Qt.AlignmentFlag.AlignVCenter, "MIDI INPUT DEVICE")

    midi_rows = [
        ("ALL", "All MIDI Inputs", "Receives from every enabled MIDI port (Ch 1 • 6113)", False),
        ("VKB", "Virtual MIDI Keyboard", "REAPER built-in virtual keyboard (Ch 1 • 6081)", False),
        ("M1", "Arturia KeyLab 61", "MIDI Port #0 (Ch 1 • 4097)", True),
        ("M2", "Focusrite Scarlett 4i4 MIDI", "MIDI Port #1 (Ch 1 • 4129)", False),
    ]
    ry = dev_y + 28
    for badge, title, sub, active in midi_rows:
        draw_rounded_box(
            p,
            QRectF(lx + 18, ry, lw - 36, 72),
            9,
            QColor(0, 229, 255, 42) if active else ELEV,
            CYAN if active else BORDER,
            1.8 if active else 1.2,
        )
        draw_rounded_box(p, QRectF(lx + 30, ry + 18, 54, 36), 6, QColor(0, 229, 255, 60) if active else SLOT)
        p.setPen(CYAN if active else TXT_SEC)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(lx + 30, ry + 18, 54, 36), Qt.AlignmentFlag.AlignCenter, badge)
        p.setPen(QColor("#FFFFFF") if active else TXT_PRI)
        p.setFont(font(13, True))
        p.drawText(QRectF(lx + 96, ry + 12, lw - 180, 24), Qt.AlignmentFlag.AlignVCenter, title)
        p.setPen(TXT_MUT)
        p.setFont(font(9, False, True))
        p.drawText(QRectF(lx + 96, ry + 38, lw - 180, 20), Qt.AlignmentFlag.AlignVCenter, sub)
        if active:
            p.setPen(CYAN)
            p.setFont(font(16, True))
            p.drawText(QRectF(lx + lw - 66, ry, 40, 72), Qt.AlignmentFlag.AlignCenter, "✓")
        ry += 82.0

    # --- Right Panel: QR Quick-Connect & Connection Settings Card ---
    rx, ry0, rw, rh = 792.0, 22.0, W - 814.0, H - 44.0
    draw_rounded_box(p, QRectF(rx, ry0, rw, rh), 14, STRIP, BORDER, 1.5)

    # Top branding header with real ReaMix logo
    logo_path = REPO_ROOT / "branding" / "reamix_logo.png"
    if logo_path.is_file():
        logo_q = QImage(str(logo_path)).scaled(46, 46, Qt.AspectRatioMode.KeepAspectRatio, Qt.TransformationMode.SmoothTransformation)
        p.drawImage(QPointF(rx + 22, ry0 + 20), logo_q)
    p.setPen(TXT_PRI)
    p.setFont(font(15, True))
    p.drawText(QRectF(rx + 80, ry0 + 20, rw - 100, 24), Qt.AlignmentFlag.AlignVCenter, "Quick-Connect & Pairing")
    p.setPen(TXT_SEC)
    p.setFont(font(10, False, True))
    p.drawText(QRectF(rx + 80, ry0 + 44, rw - 100, 20), Qt.AlignmentFlag.AlignVCenter, "ReaMix Remote  •  QR & USB Mode")

    # Prominent "Scan PC QR Code" button
    draw_rounded_box(p, QRectF(rx + 20, ry0 + 84, rw - 40, 48), 9, QColor(0, 229, 255, 48), CYAN, 1.6)
    p.setPen(CYAN)
    p.setFont(font(13, True))
    p.drawText(QRectF(rx + 20, ry0 + 84, rw - 40, 48), Qt.AlignmentFlag.AlignCenter, "Scan PC QR Code")

    # Cyan QR Viewfinder Preview Box
    vf_y = ry0 + 148
    vf_h = 330.0
    draw_rounded_box(p, QRectF(rx + 20, vf_y, rw - 40, vf_h), 12, QColor("#0B0E14"), BORDER, 1.3)
    frame_s = 216.0
    fx = rx + (rw - frame_s) / 2.0
    fy = vf_y + 40.0
    draw_rounded_box(p, QRectF(fx, fy, frame_s, frame_s), 10, QColor("#141922"), QColor(0, 229, 255, 95), 1.4)

    # Stylized QR pattern inside viewfinder
    qr_m = 28.0
    qr_inner = frame_s - qr_m * 2
    draw_rounded_box(p, QRectF(fx + qr_m, fy + qr_m, qr_inner, qr_inner), 6, QColor("#FFFFFF"))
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
                p.setBrush(QBrush(QColor("#0B0E14")))
                p.setPen(Qt.PenStyle.NoPen)
                p.drawRect(QRectF(fx + qr_m + gx_i * cell + 2, fy + qr_m + gy_i * cell + 2, cell - 1, cell - 1))

    # Corner viewfinder brackets + cyan scan line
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
    p.setPen(QPen(QColor(0, 229, 255, 220), 2.5))
    p.drawLine(QPointF(fx + 10, fy + frame_s * 0.48), QPointF(fx + frame_s - 10, fy + frame_s * 0.48))

    p.setPen(CYAN)
    p.setFont(font(10, True, True))
    p.drawText(QRectF(rx + 30, vf_y + vf_h - 46, rw - 60, 32), Qt.AlignmentFlag.AlignCenter, "reamix://connect?host=192.168.1.42&port=8080")

    # Auto-filled Host / Port & Connected diagnostic banner
    fy2 = vf_y + vf_h + 18
    draw_rounded_box(p, QRectF(rx + 20, fy2, rw - 170, 56), 8, ELEV, CYAN, 1.3)
    p.setPen(CYAN)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(rx + 32, fy2 + 6, 200, 16), Qt.AlignmentFlag.AlignVCenter, "HOST IP ADDRESS")
    p.setPen(TXT_PRI)
    p.setFont(font(13, True, True))
    p.drawText(QRectF(rx + 32, fy2 + 24, 240, 26), Qt.AlignmentFlag.AlignVCenter, "192.168.1.42")

    draw_rounded_box(p, QRectF(rx + rw - 140, fy2, 120, 56), 8, ELEV, BORDER, 1.2)
    p.setPen(TXT_SEC)
    p.setFont(font(9, True, True))
    p.drawText(QRectF(rx + rw - 128, fy2 + 6, 96, 16), Qt.AlignmentFlag.AlignVCenter, "PORT")
    p.setPen(TXT_PRI)
    p.setFont(font(13, True, True))
    p.drawText(QRectF(rx + rw - 128, fy2 + 24, 96, 26), Qt.AlignmentFlag.AlignVCenter, "8080")

    # Green Connected Feedback Banner
    by2 = fy2 + 72
    draw_rounded_box(p, QRectF(rx + 20, by2, rw - 40, 56), 9, QColor(0, 230, 118, 36), GREEN, 1.4)
    p.setPen(GREEN)
    p.setFont(font(11, True))
    p.drawText(QRectF(rx + 34, by2 + 6, rw - 68, 22), Qt.AlignmentFlag.AlignVCenter, "✓ Connected to 192.168.1.42:8080 (14 ms)")
    p.setPen(TXT_PRI)
    p.setFont(font(10, False, True))
    p.drawText(QRectF(rx + 34, by2 + 28, rw - 68, 22), Qt.AlignmentFlag.AlignVCenter, "REAPER WebRC Online  •  ReaMix Bridge v2.6 Active")

    # Mode selector pills (Wi-Fi / USB ADB / USB Tether)
    my = by2 + 72
    mw = (rw - 56) / 3.0
    for mi, (mlbl, act) in enumerate([("Wi-Fi LAN", True), ("USB (ADB)", False), ("USB Tether", False)]):
        mx = rx + 20 + mi * (mw + 8)
        draw_rounded_box(p, QRectF(mx, my, mw, 44), 8, QColor(0, 229, 255, 48) if act else ELEV, CYAN if act else BORDER, 1.4)
        p.setPen(CYAN if act else TXT_SEC)
        p.setFont(font(10, True, True))
        p.drawText(QRectF(mx, my, mw, 44), Qt.AlignmentFlag.AlignCenter, mlbl)

    p.end()
    return img


def save_qimage(qimg: QImage, name: str) -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    png_path = OUT_DIR / f"{name}.png"
    qimg.save(str(png_path), "PNG")

    if WEB_SHOTS_DIR.parent.parent.parent.exists():
        WEB_SHOTS_DIR.mkdir(parents=True, exist_ok=True)
        pil_img = Image.open(png_path).convert("RGB")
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
    save_qimage(render_android_mixer(), "android-mixer")
    save_qimage(render_android_reaeq(), "android-reaeq")
    save_qimage(render_android_timeline(), "android-timeline")
    save_qimage(render_android_inputs_qr(), "android-inputs-qr")
    del app
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
