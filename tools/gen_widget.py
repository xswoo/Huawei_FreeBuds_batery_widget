"""
Single source of truth for the widget's look.

Generates, from the same shapes and numbers:
  - Android resources: earbud/logo/card vectors, animated orbit + centre-star drawables,
    the widget layout, colours, and the number font (NumberFont.kt)
  - design/preview.html: a PC preview that draws exactly the same shapes and runs the same
    animations, so the design can be judged before anything goes to the phone. Variants
    (earbud style, font) can be switched there; the ones picked below go to the phone.

Run from the project root:  python tools/gen_widget.py
"""
import json
import math
import random
import re
from pathlib import Path

PROJECT = Path(__file__).resolve().parent.parent
RES = PROJECT / "app" / "src" / "main" / "res"
DRAW, LAYOUT = RES / "drawable", RES / "layout"
KOTLIN = PROJECT / "app" / "src" / "main" / "java" / "com" / "ava" / "budswidget"
PREVIEW = PROJECT / "design" / "preview.html"
EARBUD_SVG = PROJECT / "design" / "earbud.svg"

# ============================================================ chosen variants (what the phone gets)
BUD_STYLE = "white"         # "white" | "outline"
FONT = "classic"           # see FONTS

# ============================================================ design parameters (dp)
CARD_W, CARD_H, CARD_R = 180, 180, 38      # square: a 2x2 cell is square on most launchers
CARD_TOP, CARD_MID, CARD_BOTTOM = "#6A4565", "#573A53", "#462E45"   # opacity is a user setting

# earbud artwork: the user's SVG (116x141 viewBox), cropped to the drawing
BUD_VX, BUD_VY, BUD_VW, BUD_VH = 24.4, 0.4, 75.6, 106.4
BUD_H = 50
BUD_W = round(BUD_H * BUD_VW / BUD_VH, 1)

# combined mode: one ellipse around both buds, two stars exactly opposite each other
C_BOX_W, C_BOX_H = 180, 140
C_CX, C_CY, C_RX, C_RY = 90, 70, 78, 44
COMB_BUD_DX, COMB_BUD_CY = 38, 72
COMB_STARS = [-104, 76]
COMB_STAR = 5.0

# separate mode: a circle around each bud, logo on top, pink star between
S_BOX, S_R = 92, 37
LEFT_X, RIGHT_X, ORBIT_Y = 47, 133, 84
SEP_STAR = 4.6
SEP_LEFT_START, SEP_RIGHT_START = -100, 112
SPARKLE = 22
LOGO, LOGO_Y = 30, 24
PINK = "#FFF2A9E8"

# orbit: the line itself is invisible; tiny sparks twinkle along it, the star leaves a fine trail
TRAIL_LEN, TRAIL_STEPS, TRAIL_STEP_ALPHA, TRAIL_WIDTH = 0.12, 8, 0.12, 0.5
TWINKLES = {"c": 12, "l": 5, "r": 5}

NUM_Y, NUM_H = 148, 20

# round variant: circular card, no numbers; each earbud is its own charge gauge (white fills from the bottom).
# Content moves down to the circle's centre since the number row is gone.
ROUND = dict(LOGO=34, LOGO_Y=30, STAR=18, EMPTY_ALPHA=0.42, NUM_H=15, NUM_DX=36, NUM_BOX=72, TW_R=80,
             SIZES=dict(big=dict(BUD_H=76, BUD_DX=37, CY=90, CY_NUM=86, NUM_Y=140),
                        small=dict(BUD_H=54, BUD_DX=30, CY=90, CY_NUM=86, NUM_Y=134)))
TEXT_COLOR = "#FFF7EEF5"
DIVIDER = "#33FFFFFF"

LEVELS = 10
# The user can make the stars faster or slower: drawables exist for a geometric ladder of speeds and the
# widget shows step (charge level + speed setting). SPEED_DEFAULT reproduces the original 14s .. 3.2s range.
SPEED_RANGE = 8                          # speed setting 0..8
SPEED_DEFAULT = 4
STEPS = LEVELS + SPEED_RANGE
SPEED_RATIO = (3200 / 14000) ** (1 / (LEVELS - 1))

def step_duration(k):                    # k = 0 (slowest) .. STEPS-1 (fastest)
    return round(14000 * SPEED_RATIO ** (k - SPEED_DEFAULT))

def duration(level):                    # level 0 = 0-10% ... level 9 = 91-100%
    return 14000 - level * 1200         # 14s .. 3.2s per revolution

# ============================================================ fonts
CLASSIC = {
    "0": ["01110", "10001", "10011", "10101", "11001", "10001", "01110"],
    "1": ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    "2": ["01110", "10001", "00001", "00010", "00100", "01000", "11111"],
    "3": ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    "4": ["00010", "00110", "01010", "10010", "11111", "00010", "00010"],
    "5": ["11111", "10000", "11110", "00001", "00001", "10001", "01110"],
    "6": ["00110", "01000", "10000", "11110", "10001", "10001", "01110"],
    "7": ["11111", "00001", "00010", "00100", "01000", "01000", "01000"],
    "8": ["01110", "10001", "10001", "01110", "10001", "10001", "01110"],
    "9": ["01110", "10001", "10001", "01111", "00001", "00010", "01100"],
    "%": ["11000", "11001", "00010", "00100", "01000", "10011", "00011"],
    "-": ["000", "000", "000", "111", "000", "000", "000"],
}

ROUNDED = {
    "0": ["011110", "100001", "100001", "100001", "100001", "100001", "100001", "100001", "011110"],
    "1": ["001100", "011100", "000100", "000100", "000100", "000100", "000100", "000100", "011111"],
    "2": ["011110", "100001", "000001", "000001", "000010", "000100", "001000", "010000", "111111"],
    "3": ["011110", "100001", "000001", "000001", "001110", "000001", "000001", "100001", "011110"],
    "4": ["000010", "000110", "001010", "010010", "100010", "111111", "000010", "000010", "000010"],
    "5": ["111111", "100000", "100000", "111110", "000001", "000001", "000001", "100001", "011110"],
    "6": ["011110", "100000", "100000", "111110", "100001", "100001", "100001", "100001", "011110"],
    "7": ["111111", "000001", "000010", "000010", "000100", "000100", "001000", "001000", "001000"],
    "8": ["011110", "100001", "100001", "100001", "011110", "100001", "100001", "100001", "011110"],
    "9": ["011110", "100001", "100001", "100001", "011111", "000001", "000001", "000001", "011110"],
    "%": ["00000", "00000", "11000", "11001", "00010", "00100", "01000", "10011", "00011"],
    "-": ["0000", "0000", "0000", "0000", "1111", "0000", "0000", "0000", "0000"],
}

def _circle(cx, cy, r):
    k = 0.5523 * r
    return (f"M{cx - r:.2f},{cy:.2f} C{cx - r:.2f},{cy - k:.2f} {cx - k:.2f},{cy - r:.2f} {cx:.2f},{cy - r:.2f} "
            f"C{cx + k:.2f},{cy - r:.2f} {cx + r:.2f},{cy - k:.2f} {cx + r:.2f},{cy:.2f} "
            f"C{cx + r:.2f},{cy + k:.2f} {cx + k:.2f},{cy + r:.2f} {cx:.2f},{cy + r:.2f} "
            f"C{cx - k:.2f},{cy + r:.2f} {cx - r:.2f},{cy + k:.2f} {cx - r:.2f},{cy:.2f} Z")

# Thin line digits in a 10 x 16 box (absolute M/L/C/Z only), stroked with round caps.
LINES = {
    "0": (10, "M5,0 C8.3,0 10,3.6 10,8 C10,12.4 8.3,16 5,16 C1.7,16 0,12.4 0,8 C0,3.6 1.7,0 5,0 Z"),
    "1": (6, "M1.2,3.4 L5,0 L5,16"),
    "2": (10, "M0.6,3.6 C1,1.4 2.8,0 5,0 C7.6,0 9.6,1.8 9.6,4.4 C9.6,6.6 8.4,8 6.4,9.8 L0.4,16 L10,16"),
    "3": (10, "M0.8,2.4 C1.8,0.8 3.4,0 5.2,0 C7.8,0 9.4,1.7 9.4,4 C9.4,6.4 7.6,7.6 5,7.6 L4,7.6 "
              "M5,7.6 C8,7.6 10,9.4 10,11.8 C10,14.4 7.9,16 5,16 C2.8,16 1.1,15 0.2,13.2"),
    "4": (10, "M7.4,16 L7.4,0 L0,11.4 L10,11.4"),
    "5": (10, "M9.2,0 L1.4,0 L0.6,7.4 C1.8,6.3 3.3,5.8 5,5.8 C7.9,5.8 10,7.9 10,10.8 C10,13.9 7.8,16 4.9,16 C2.8,16 1,14.9 0.2,13.2"),
    "6": (10, "M8.6,1.2 C7.6,0.4 6.4,0 5.2,0 C2,0 0,3.4 0,8.6 C0,13.3 2,16 5,16 C7.9,16 10,13.9 10,10.9 "
              "C10,8 7.9,5.9 5.2,5.9 C2.8,5.9 0.8,7.4 0.1,9.6"),
    "7": (10, "M0,0 L10,0 L3.6,16"),
    "8": (10, "M5,7.4 C2.6,7.4 0.8,6 0.8,3.7 C0.8,1.5 2.6,0 5,0 C7.4,0 9.2,1.5 9.2,3.7 C9.2,6 7.4,7.4 5,7.4 Z "
              "M5,7.4 C7.9,7.4 10,9.2 10,11.7 C10,14.3 7.9,16 5,16 C2.1,16 0,14.3 0,11.7 C0,9.2 2.1,7.4 5,7.4 Z"),
    "9": (10, "M1.4,14.8 C2.4,15.6 3.6,16 4.8,16 C8,16 10,12.6 10,7.4 C10,2.7 8,0 5,0 C2.1,0 0,2.1 0,5.1 "
              "C0,8 2.1,10.1 4.8,10.1 C7.2,10.1 9.2,8.6 9.9,6.4"),
    "%": (8, _circle(1.9, 7.4, 1.7) + " " + _circle(6.1, 14.1, 1.7) + " M7.4,5.6 L0.6,15.9"),
    "-": (8, "M1,9.5 L7,9.5"),
}
LINE_H, LINE_GAP, LINE_STROKE = 16, 3.6, 0.8

FONTS = {
    "classic": dict(kind="dots", glyphs=CLASSIC, rows=7, radius=0.44, ghost=0.0, label="Класичний Nothing"),
    "classicthin": dict(kind="dots", glyphs=CLASSIC, rows=7, radius=0.36, ghost=0.0, label="Класичний тонший"),
    "thinline": dict(kind="lines", label="A · Тонкі лінії"),
    "thindots": dict(kind="dots", glyphs=ROUNDED, rows=9, radius=0.27, ghost=0.0, label="B · Тонкі точки"),
    "nothing": dict(kind="dots", glyphs=ROUNDED, rows=9, radius=0.26, ghost=0.09, label="C · Тонка сітка Nothing"),
    "rounded": dict(kind="dots", glyphs=ROUNDED, rows=9, radius=0.40, ghost=0.0, label="D · Як було"),
}

# ============================================================ shapes
# A shape is a dict: d (path), fill / stroke (colour "#AARRGGBB" or gradient), stroke_width, cap, even_odd, name.
# Gradients: ("linear", x1, y1, x2, y2, [(offset, colour), ...]) or ("radial", cx, cy, r, stops)

def _earbud_paths():
    d = re.search(r' d="([^"]+)"', EARBUD_SVG.read_text(encoding="utf-8")).group(1)
    subs = [s.strip() + " Z" for s in d.split("Z") if s.strip()]
    outer = max(subs, key=len)          # the body outline is the longest sub-path
    return d, outer

def bud_shapes(style):
    full, outer = _earbud_paths()
    if style == "outline":
        return [dict(d=full, fill="#F2FFFFFF", even_odd=True)]
    # white: solid silhouette with the drawing's lines barely visible on it
    return [dict(d=outer, fill="#FFF9F6FA"), dict(d=full, fill="#2E4A3650", even_odd=True)]

RADIUS = "@android:dimen/system_app_widget_background_radius"   # the launcher's own widget corner radius

def card_shape_xml(solid):
    """Card background as a shape: it stretches to any cell size and keeps true round corners."""
    corners = f'<corners android:radius="{RADIUS}" />'
    if solid:   # plain white, tinted at runtime with the colour the user picks
        return f'{HEADER}<shape xmlns:android="http://schemas.android.com/apk/res/android">{corners}<solid android:color="#FFFFFFFF" /></shape>\n'
    return f'''{HEADER}<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item><shape>{corners}
        <gradient android:angle="270" android:startColor="#FF{CARD_TOP[1:]}" android:centerColor="#FF{CARD_MID[1:]}" android:endColor="#FF{CARD_BOTTOM[1:]}" /></shape></item>
    <item><shape>{corners}
        <gradient android:type="radial" android:centerX="0.22" android:centerY="0" android:gradientRadius="90%"
            android:startColor="#1FFFFFFF" android:endColor="#00FFFFFF" /></shape></item>
    <item><shape>{corners}
        <stroke android:width="0.8dp" android:color="#1AFFFFFF" /></shape></item>
</layer-list>
'''

def round_card_xml(solid):
    """The round card: same gradient / flat colour as the square one, as an oval."""
    if solid:
        return f'{HEADER}<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="oval"><solid android:color="#FFFFFFFF" /></shape>\n'
    return f'''{HEADER}<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item><shape android:shape="oval">
        <gradient android:angle="270" android:startColor="#FF{CARD_TOP[1:]}" android:centerColor="#FF{CARD_MID[1:]}" android:endColor="#FF{CARD_BOTTOM[1:]}" /></shape></item>
    <item><shape android:shape="oval">
        <gradient android:type="radial" android:centerX="0.25" android:centerY="0.05" android:gradientRadius="90%"
            android:startColor="#1FFFFFFF" android:endColor="#00FFFFFF" /></shape></item>
    <item><shape android:shape="oval">
        <stroke android:width="0.8dp" android:color="#1AFFFFFF" /></shape></item>
</layer-list>
'''

def card_shapes(w, h, r):
    def rr(i):
        q = r - i
        return (f"M{r},{i} H{w - r} A{q},{q} 0 0,1 {w - i},{r} V{h - r} A{q},{q} 0 0,1 {w - r},{h - i} "
                f"H{r} A{q},{q} 0 0,1 {i},{h - r} V{r} A{q},{q} 0 0,1 {r},{i} Z")
    return [
        dict(d=rr(0), fill=("linear", 0, 0, w, h, [(0, "#FF" + CARD_TOP[1:]), (0.5, "#FF" + CARD_MID[1:]), (1, "#FF" + CARD_BOTTOM[1:])])),
        dict(d=rr(0), fill=("radial", w * 0.22, 0, w * 0.9, [(0, "#1FFFFFFF"), (1, "#00FFFFFF")])),
        dict(d=rr(0.5), stroke="#1AFFFFFF", stroke_width=0.8),
    ]

def four_point(s, cx=0, cy=0, k_ratio=0.12):
    k = s * k_ratio
    p = lambda x, y: f"{cx + x:.2f},{cy + y:.2f}"
    return (f"M{p(0, -s)} C{p(k, -k)} {p(k, -k)} {p(s, 0)} C{p(k, k)} {p(k, k)} {p(0, s)} "
            f"C{p(-k, k)} {p(-k, k)} {p(-s, 0)} C{p(-k, -k)} {p(-k, -k)} {p(0, -s)} Z")

def disc(r, cx=0, cy=0):
    return f"M{cx - r:.2f},{cy} a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0 a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0"

def soft_glow_stops(core=0.15, halo=0.42, core_a=1.0, halo_a=0.5, white=0.13, n=14):
    """Gaussian falloff (no visible disc edge): a blown-out white core melting into a soft pink halo."""
    pink = (0xF2, 0xA9, 0xE8)
    stops = []
    for i in range(n + 1):
        t = i / n
        a = min(1.0, core_a * math.exp(-(t / core) ** 2) + halo_a * math.exp(-(t / halo) ** 2))
        a *= 1 - t ** 4                                   # land exactly on zero at the rim
        w = math.exp(-(t / white) ** 2)                   # how white (vs pink) the light is here
        rgb = "".join(f"{round(255 * w + c * (1 - w)):02X}" for c in pink)
        stops.append((round(t, 3), f"#{round(a * 255):02X}{rgb}"))
    return stops

def star_glow(s):
    g = round(s * 2.6, 2)
    return dict(d=disc(g), fill=("radial", 0, 0, g, soft_glow_stops()))

def star_body(s):
    return dict(d=four_point(s), fill="#FFFFFFFF")

def twinkle_shapes(size):
    g = round(size * 2.2, 2)
    return [dict(d=disc(g), fill=("radial", 0, 0, g, soft_glow_stops(core_a=0.8, halo_a=0.35, n=10))),
            dict(d=four_point(size, k_ratio=0.1), fill="#FFFFFFFF")]

def sparkle_glow():
    return dict(d=disc(12, 12, 12), fill=("radial", 12, 12, 10, [(0, "#E6F2A9E8"), (0.3, "#8CF2A9E8"), (0.6, "#26F2A9E8"), (1, "#00F2A9E8")]))

def sparkle_body():
    return dict(d=four_point(7.2, 12, 12, k_ratio=0.15), fill=PINK)

HUAWEI = ("M3.67 6.14S1.82 7.91 1.72 9.78v.35c.08 1.51 1.22 2.4 1.22 2.4 1.83 1.79 6.26 4.04 7.3 4.55 0 0 .06.03.1-.01l.02-.04v-.04"
          "C7.52 10.8 3.67 6.14 3.67 6.14zM9.65 18.6c-.02-.08-.1-.08-.1-.08l-7.38.26c.8 1.43 2.15 2.53 3.56 2.2.96-.25 3.16-1.78 3.88-2.3"
          ".06-.05.04-.09.04-.09zm.08-.78C6.49 15.63.21 12.28.21 12.28c-.15.46-.2.9-.21 1.3v.07c0 1.07.4 1.82.4 1.82.8 1.69 2.34 2.2 2.34 2.2"
          ".7.3 1.4.31 1.4.31.12.02 4.4 0 5.54 0 .05 0 .08-.05.08-.05v-.06c0-.03-.03-.05-.03-.05zM9.06 3.19a3.42 3.42 0 00-2.57 3.15v.41"
          "c.03.6.16 1.05.16 1.05.66 2.9 3.86 7.65 4.55 8.65.05.05.1.03.1.03a.1.1 0 00.06-.1c1.06-10.6-1.11-13.42-1.11-13.42-.32.02-1.19.23"
          "-1.19.23zm8.299 2.27s-.49-1.8-2.44-2.28c0 0-.57-.14-1.17-.22 0 0-2.18 2.81-1.12 13.43.01.07.06.08.06.08.07.03.1-.03.1-.03"
          ".72-1.03 3.9-5.76 4.55-8.64 0 0 .36-1.4.02-2.34zm-2.92 13.07s-.07 0-.09.05c0 0-.01.07.03.1.7.51 2.85 2 3.88 2.3 0 0 .16.05.43.06"
          "h.14c.69-.02 1.9-.37 3-2.26l-7.4-.25zm7.83-8.41c.14-2.06-1.94-3.97-1.94-3.98 0 0-3.85 4.66-6.67 10.8 0 0-.03.08.02.13l.04.01h.06"
          "c1.06-.53 5.46-2.77 7.28-4.54 0 0 1.15-.93 1.21-2.42zm1.52 2.14s-6.28 3.37-9.52 5.55c0 0-.05.04-.03.11 0 0 .03.06.07.06 1.16 0 "
          "5.56 0 5.67-.02 0 0 .57-.02 1.27-.29 0 0 1.56-.5 2.37-2.27 0 0 .73-1.45.17-3.14z")

LOGO_PAD = 1.5                # small top logo: no glow, so only a hair of padding
LOGO_BOX = LOGO * (24 + 2 * LOGO_PAD) / 24
def _glow_layers(max_w=4.4, n=14, inner=0.9):
    """Many thin stacked outline strokes: their overlap builds a smooth falloff instead of visible rings.
    Pink further out, whiter close to the edge."""
    out = []
    for i in range(n):
        t = i / (n - 1)                       # 0 = widest/faintest ... 1 = thinnest/brightest
        # the innermost layer still sits a little outside the edge (inner), so the outline stays sharp
        w = max_w * (1 - t) + inner * t
        a = 0.045 + 0.085 * t ** 2
        rgb = "E896DC"                        # one saturated pink: the pale body stands out crisply against it
        out.append((round(w, 3), f"#{round(a * 255):02X}{rgb}"))
    return out

LOGO_GLOW = _glow_layers()
LOGO_FILL = "#FFEFB6E8"       # the small logo: plain soft pink
BIG_FILL = "#FFFFE8F9"        # the big idle logo: pale-hot core under its glow

# Petals are pushed apart along their own direction from the fan's root, and slightly slimmed,
# so the gaps between them read clearly even when the logo is small.
PETAL_SPREAD, PETAL_SHRINK = 0.0, 1.0        # 0 / 1 = the original Huawei proportions
FAN_ROOT = (12.0, 19.5)

# idle mode (no earbud connected): just the logo, large and glowing, with the whole card glittering
BIG_LOGO = 84                 # dp on the 180dp card; the preview also shows the other proposals
BIG_LOGO_OPTIONS = [64, 84, 104]
BIG_GLOW_K = 0.55            # narrow enough that the gaps between petals stay crisp
BIG_PAD = 1.6
BIG_LOGO_Y = 86
BIG_LOGO_MIN, BIG_LOGO_MAX = 50, 124     # size slider range (dp on the 180dp card)
BIG_GLOWS = [0.0, 0.3, 0.5, 0.75, 1.05]  # glow slider: halo width per step (0 = no glow)
BIG_GLOW_DEFAULT = 2
FIELD_TWINKLES = 38

def normalize_path(d):
    """Re-emit SVG path data with every number separated, expanding compact arc flags
    ("a3.42 3.42 0 00-2.57 ...") that Android's VectorDrawable parser rejects."""
    num = re.compile(r"[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")
    counts = dict(m=2, l=2, h=1, v=1, c=6, s=4, q=4, t=2, a=7, z=0)
    sep = " ,\t\n"
    out, i, cmd = [], 0, None
    while i < len(d):
        ch = d[i]
        if ch.isalpha():
            cmd = ch; out.append(ch); i += 1; continue
        if ch in sep:
            i += 1; continue
        for k in range(counts[cmd.lower()]):
            while d[i] in sep:
                i += 1
            if cmd.lower() == "a" and k in (3, 4):        # flags are single characters
                out.append(d[i]); i += 1
            else:
                m = num.match(d, i); out.append(m.group()); i = m.end()
    return " ".join(out)

def split_petals(d):
    """Split the logo into its sub-paths (the petals). Each comes back with an absolute start,
    so it can be drawn on its own, plus the centre of its bounding box."""
    toks = normalize_path(d).split()
    counts = dict(m=2, l=2, h=1, v=1, c=6, s=4, q=4, t=2, a=7, z=0)
    petals, cur, start, cmd, i = [], (0.0, 0.0), (0.0, 0.0), None, 0
    while i < len(toks):
        if toks[i].isalpha():
            cmd = toks[i]; i += 1
            if cmd in "zZ":
                petals[-1]["out"].append("Z"); cur = start
                continue
        n = counts[cmd.lower()]
        raw = toks[i:i + n]; a = [float(x) for x in raw]; i += n
        rel, c = cmd.islower(), cmd.lower()
        ox, oy = cur if rel else (0.0, 0.0)
        if c == "m":
            x, y = a[0] + ox, a[1] + oy
            petals.append(dict(out=[f"M {x:.3f} {y:.3f}"], pts=[(x, y)]))
            cur = start = (x, y)
            cmd = "l" if rel else "L"                      # implicit line-to after a move
            continue
        petals[-1]["out"].append(cmd + " " + " ".join(raw))
        pts = {"l": [(0, 1)], "t": [(0, 1)], "c": [(0, 1), (2, 3), (4, 5)], "s": [(0, 1), (2, 3)],
               "q": [(0, 1), (2, 3)], "a": [(5, 6)]}.get(c)
        if c == "h":
            end = (a[0] + ox, cur[1])
        elif c == "v":
            end = (cur[0], a[0] + oy)
        else:
            for px, py in pts:
                petals[-1]["pts"].append((a[px] + ox, a[py] + oy))
            end = (a[pts[-1][0]] + ox, a[pts[-1][1]] + oy)
        petals[-1]["pts"].append(end)
        cur = end
    out = []
    for p in petals:
        xs, ys = [q[0] for q in p["pts"]], [q[1] for q in p["pts"]]
        out.append((" ".join(p["out"]), (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2))
    return out

def petal_transforms():
    res = []
    for d, cx, cy in split_petals(HUAWEI):
        dx, dy = cx - FAN_ROOT[0], cy - FAN_ROOT[1]
        L = math.hypot(dx, dy) or 1
        res.append((d, cx, cy, round(PETAL_SPREAD * dx / L, 3), round(PETAL_SPREAD * dy / L, 3)))
    return res

def logo_layers_unused(glow_k, fill):
    """Layers of (shape-without-d) drawn for every petal: halo strokes first (all petals), then bodies."""
    layers = [dict(stroke=c, stroke_width=round(w * glow_k, 3), join="round") for w, c in LOGO_GLOW] if glow_k else []
    return layers + [dict(fill=fill)]

def logo_layers(glow_k, fill):
    return [dict(stroke=c, stroke_width=round(w * glow_k, 3), join="round") for w, c in LOGO_GLOW] if glow_k else []

def logo_body_fill(fill):
    # soft light from the fan's root: white-hot at the base, the configured tint at the petal tips
    if fill != BIG_FILL:
        return fill
    return ("radial", FAN_ROOT[0], FAN_ROOT[1], 17, [(0, "#FFFFFFFF"), (0.5, "#FFFFF3FC"), (1, "#FFFCDDF5")])

def logo_vd(pad, glow_k, fill):
    # The whole mark is one path per layer: a single stroke never doubles up where petals sit close,
    # so the glow stays smooth in the gaps (separate per-petal halos made blotches there).
    d = normalize_path(HUAWEI)
    body = "".join(vd_path(dict(layer, d=d)) for layer in logo_layers(glow_k, fill) + [dict(fill=logo_body_fill(fill))])
    box = 24 + 2 * pad
    return vd_vector(box, box, box, box, f'\n    <group android:translateX="{pad}" android:translateY="{pad}">{body}\n    </group>')

def logo_svg(pad, glow_k, fill, defs, uid):
    d = normalize_path(HUAWEI)
    shapes = [dict(layer, d=d) for layer in logo_layers(glow_k, fill) + [dict(fill=logo_body_fill(fill))]]
    return f'<g transform="translate({pad},{pad})">' + svg_shapes(shapes, defs, uid) + "</g>"

def field_twinkles():
    """Tiny sparks scattered over the whole card for the idle (logo-only) state."""
    rnd = random.Random(41)
    out, tries = [], 0
    while len(out) < FIELD_TWINKLES and tries < 5000:
        tries += 1
        x, y = rnd.uniform(14, CARD_W - 14), rnd.uniform(14, CARD_H - 14)
        if any(math.hypot(x - o["x"], y - o["y"]) < 15 for o in out):
            continue                                       # keep them evenly spread
        t0 = rnd.uniform(0.0, 0.72)
        peak = round(rnd.uniform(0.6, 1.0), 2)
        frames = [(0, 0), (round(t0, 3), 0), (round(t0 + 0.06, 3), peak), (round(t0 + 0.14, 3), round(peak * 0.85, 2)), (round(t0 + 0.26, 3), 0), (1, 0)]
        out.append(dict(x=round(x, 2), y=round(y, 2), size=round(rnd.uniform(1.2, 2.2), 2),
                        dur=rnd.randint(2400, 6000), frames=frames))
    return out

# ============================================================ animation specs (shared by phone + preview)
STAR_FLICKER = [  # per star index: scale wobble and glow flicker
    dict(scale=(1700, [(0, 1), (0.2, 1.14), (0.36, 0.94), (0.6, 1.1), (0.8, 0.97), (1, 1)]),
         glow=(1300, [(0, 1), (0.25, 0.72), (0.5, 1), (0.72, 0.82), (1, 1)])),
    dict(scale=(2100, [(0, 1), (0.25, 0.95), (0.45, 1.12), (0.7, 0.96), (0.85, 1.08), (1, 1)]),
         glow=(1500, [(0, 0.85), (0.3, 1), (0.55, 0.7), (0.8, 1), (1, 0.85)])),
]
SPARKLE_PULSE = dict(glow=(2800, [(0, 0.55), (0.5, 1), (1, 0.55)]), scale=(2800, [(0, 0.94), (0.5, 1.04), (1, 0.94)]))

def ellipse_path(cx, cy, rx, ry, start_deg):
    a = math.radians(start_deg)
    x0, y0 = cx + rx * math.cos(a), cy + ry * math.sin(a)
    x1, y1 = 2 * cx - x0, 2 * cy - y0
    return f"M{x0:.2f},{y0:.2f} A{rx},{ry} 0 1,1 {x1:.2f},{y1:.2f} A{rx},{ry} 0 1,1 {x0:.2f},{y0:.2f}"

def trails():
    return [(round(TRAIL_LEN * (i + 1) / TRAIL_STEPS, 4), TRAIL_STEP_ALPHA) for i in range(TRAIL_STEPS)]

def twinkles(key, cx, cy, rx, ry):
    """Tiny sparks sitting on the (invisible) orbit, each flashing on its own rhythm."""
    rnd = random.Random({"c": 5, "l": 13, "r": 29}[key])
    n = TWINKLES[key]
    out = []
    for i in range(n):
        ang = 2 * math.pi * (i + rnd.uniform(0.2, 0.8)) / n
        t0 = rnd.uniform(0.0, 0.75)
        peak = round(rnd.uniform(0.75, 1.0), 2)
        frames = [(0, 0), (round(t0, 3), 0), (round(t0 + 0.07, 3), peak), (round(t0 + 0.2, 3), 0), (1, 0)]
        out.append(dict(x=round(cx + rx * math.cos(ang), 2), y=round(cy + ry * math.sin(ang), 2),
                        size=round(rnd.uniform(1.0, 1.7), 2), dur=rnd.randint(2600, 5200), frames=frames))
    return out

def round_twinkle_spec():
    """The idle field twinkles, only those inside the round card."""
    tw = [t for t in field_twinkles() if math.hypot(t["x"] - CARD_W / 2, t["y"] - CARD_H / 2) <= ROUND["TW_R"]]
    return dict(w=CARD_W, h=CARD_H, star=1, twinkles=tw, stars=[])

def idle_spec():
    return dict(w=CARD_W, h=CARD_H, star=1, twinkles=field_twinkles(), stars=[])

def orbits():
    h = S_BOX / 2
    return {
        "c": dict(w=C_BOX_W, h=C_BOX_H, star=COMB_STAR, twinkles=twinkles("c", C_CX, C_CY, C_RX, C_RY),
                  stars=[ellipse_path(C_CX, C_CY, C_RX, C_RY, a) for a in COMB_STARS]),
        "l": dict(w=S_BOX, h=S_BOX, star=SEP_STAR, twinkles=twinkles("l", h, h, S_R, S_R),
                  stars=[ellipse_path(h, h, S_R, S_R, SEP_LEFT_START)]),
        "r": dict(w=S_BOX, h=S_BOX, star=SEP_STAR, twinkles=twinkles("r", h, h, S_R, S_R),
                  stars=[ellipse_path(h, h, S_R, S_R, SEP_RIGHT_START)]),
    }

# ============================================================ VectorDrawable output
HEADER = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/gen_widget.py — do not edit by hand. -->\n'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"'
LINEAR = "@android:anim/linear_interpolator"

def vd_paint(attr, spec):
    if isinstance(spec, str):
        return f' android:{attr}="{spec}"', ""
    if spec[0] == "linear":
        _, x1, y1, x2, y2, stops = spec
        head = f'android:type="linear" android:startX="{x1}" android:startY="{y1}" android:endX="{x2}" android:endY="{y2}"'
    else:
        _, cx, cy, r, stops = spec
        head = f'android:type="radial" android:centerX="{cx}" android:centerY="{cy}" android:gradientRadius="{r}"'
    items = "".join(f'\n                <item android:offset="{o}" android:color="{c}" />' for o, c in stops)
    return "", f'\n            <aapt:attr name="android:{attr}">\n                <gradient {head}>{items}\n                </gradient>\n            </aapt:attr>'

def vd_path(sh, extra=""):
    attrs, children = f' android:pathData="{sh["d"]}"', ""
    if sh.get("name"):
        attrs = f' android:name="{sh["name"]}"' + attrs
    if "fill" in sh:
        a, c = vd_paint("fillColor", sh["fill"]); attrs += a; children += c
    if sh.get("even_odd"):
        attrs += ' android:fillType="evenOdd"'
    if "stroke" in sh:
        a, c = vd_paint("strokeColor", sh["stroke"]); attrs += a; children += c
        attrs += f' android:strokeWidth="{sh.get("stroke_width", 1)}" android:strokeLineCap="{sh.get("cap", "round")}" android:strokeLineJoin="{sh.get("join", "miter")}"'
    attrs += extra
    return f"\n        <path{attrs}>{children}\n        </path>" if children else f"\n        <path{attrs} />"

def vd_vector_body(w, h, vw, vh, body, ns=True):
    return (f'<vector {NS if ns else ""}\n    android:width="{w}dp" android:height="{h}dp" '
            f'android:viewportWidth="{vw}" android:viewportHeight="{vh}">{body}\n</vector>\n')

def vd_vector(w, h, vw, vh, body):
    return HEADER + vd_vector_body(w, h, vw, vh, body)

def kf_anim(prop, dur, frames, kind="floatType"):
    kf = "".join(f'<keyframe android:fraction="{t}" android:value="{v}" />' for t, v in frames)
    return (f'<objectAnimator android:duration="{dur}" android:repeatCount="infinite">'
            f'<propertyValuesHolder android:propertyName="{prop}" android:valueType="{kind}">{kf}</propertyValuesHolder></objectAnimator>')

def kf_scale(dur, frames):
    kf = "".join(f'<keyframe android:fraction="{t}" android:value="{v}" />' for t, v in frames)
    pvh = lambda p: f'<propertyValuesHolder android:propertyName="{p}" android:valueType="floatType">{kf}</propertyValuesHolder>'
    return f'<objectAnimator android:duration="{dur}" android:repeatCount="infinite">{pvh("scaleX")}{pvh("scaleY")}</objectAnimator>'

def avd(w, h, body, targets):
    tx = "".join(f'\n    <target android:name="{n}">\n        <aapt:attr name="android:animation">\n            {a}\n'
                 f'        </aapt:attr>\n    </target>' for n, a in targets)
    vec = vd_vector_body(w, h, w, h, body, ns=False)
    return f'{HEADER}<animated-vector {NS}>\n    <aapt:attr name="android:drawable">\n{vec}    </aapt:attr>{tx}\n</animated-vector>\n'

def orbit_avd(spec, dur):
    body, targets = "", []
    for i, tw in enumerate(spec["twinkles"]):
        glow, star = twinkle_shapes(tw["size"])
        body += (f'\n        <group android:translateX="{tw["x"]}" android:translateY="{tw["y"]}">'
                 f'\n        <group android:name="tw{i}" android:scaleX="0.2" android:scaleY="0.2">'
                 + vd_path(dict(glow, name=f"tw{i}g"), ' android:fillAlpha="0"')
                 + vd_path(dict(star, name=f"tw{i}s"), ' android:fillAlpha="0"') + "\n        </group>\n        </group>")
        scale_frames = [(t, round(0.2 + 0.8 * a, 3)) for t, a in tw["frames"]]
        targets += [(f"tw{i}", kf_scale(tw["dur"], scale_frames)),
                    (f"tw{i}g", kf_anim("fillAlpha", tw["dur"], tw["frames"])),
                    (f"tw{i}s", kf_anim("fillAlpha", tw["dur"], tw["frames"]))]
    for si, mpath in enumerate(spec["stars"]):
        for ti, (frac, alpha) in enumerate(trails()):
            n = f"s{si}t{ti}"
            body += vd_path(dict(d=mpath, stroke="#FFFCEFFA", stroke_width=TRAIL_WIDTH, cap="butt", name=n),
                            f' android:strokeAlpha="{alpha}" android:trimPathStart="{1 - frac:.4f}" android:trimPathEnd="1"')
            targets.append((n, f'<objectAnimator android:propertyName="trimPathOffset" android:valueFrom="0" android:valueTo="1" '
                               f'android:valueType="floatType" android:duration="{dur}" android:repeatCount="infinite" android:interpolator="{LINEAR}" />'))
        fl = STAR_FLICKER[si % len(STAR_FLICKER)]
        body += (f'\n        <group android:name="s{si}">\n        <group android:name="s{si}k">'
                 + vd_path(dict(star_glow(spec["star"]), name=f"s{si}g")) + vd_path(star_body(spec["star"]))
                 + "\n        </group>\n        </group>")
        targets += [(f"s{si}", f'<objectAnimator android:propertyXName="translateX" android:propertyYName="translateY" '
                               f'android:pathData="{mpath}" android:duration="{dur}" android:repeatCount="infinite" android:interpolator="{LINEAR}" />'),
                    (f"s{si}k", kf_scale(*fl["scale"])),
                    (f"s{si}g", kf_anim("fillAlpha", *fl["glow"]))]
    return avd(spec["w"], spec["h"], body, targets)

def orbit_static(spec):
    """Power-saving twin of an orbit: the same stars and trails frozen at their start, no animation."""
    body = ""
    for mpath in spec["stars"]:
        x0, y0 = (float(v) for v in re.match(r"M\s*([-\d.]+)[ ,]([-\d.]+)", mpath).groups())
        for frac, alpha in trails():
            body += vd_path(dict(d=mpath, stroke="#FFFCEFFA", stroke_width=TRAIL_WIDTH, cap="butt"),
                            f' android:strokeAlpha="{alpha}" android:trimPathStart="{1 - frac:.4f}" android:trimPathEnd="1"')
        body += (f'\n    <group android:translateX="{x0:.2f}" android:translateY="{y0:.2f}">'
                 + vd_path(star_glow(spec["star"])) + vd_path(star_body(spec["star"])) + "\n    </group>")
    return vd_vector(spec["w"], spec["h"], spec["w"], spec["h"], body)

def sparkle_static():
    return vd_vector(24, 24, 24, 24, vd_path(sparkle_glow(), ' android:fillAlpha="0.8"') + vd_path(sparkle_body()))

def sparkle_avd():
    body = ('\n        <group android:name="k" android:pivotX="12" android:pivotY="12">'
            + vd_path(dict(sparkle_glow(), name="glow")) + vd_path(sparkle_body()) + "\n        </group>")
    return avd(24, 24, body, [("glow", kf_anim("fillAlpha", *SPARKLE_PULSE["glow"])), ("k", kf_scale(*SPARKLE_PULSE["scale"]))])

def bud_vector(style, mirror):
    body = "".join(vd_path(s) for s in bud_shapes(style))
    body = f'\n    <group android:translateX="{-BUD_VX}" android:translateY="{-BUD_VY}">{body}\n    </group>'
    if mirror:
        body = f'\n    <group android:scaleX="-1" android:pivotX="{BUD_VW / 2}">{body}\n    </group>'
    return vd_vector(BUD_W, BUD_H, BUD_VW, BUD_VH, body)

# ============================================================ layout output
SCALES = list(range(55, 125, 5))        # percent of the design size

def scaled_layout(xml, k):
    return re.sub(r'"(-?\d+(?:\.\d+)?)dp"', lambda m: f'"{float(m.group(1)) * k:.2f}dp"', xml)

def widget_sizes_kotlin():
    rrows = ",\n".join(f"        Triple(R.layout.widget_round_s{sc}, {CARD_W * sc / 100:.1f}f, {CARD_H * sc / 100:.1f}f)" for sc in SCALES)
    G, big, small = ROUND, ROUND["SIZES"]["big"], ROUND["SIZES"]["small"]
    rconst = "\n".join(f"    const val {k} = {v}f" for k, v in [
        ("R_STAR", G["STAR"]), ("R_EMPTY_ALPHA", G["EMPTY_ALPHA"]), ("R_NUM_ROW", G["NUM_H"] + 6), ("BUD_ASPECT", round(BUD_VW / BUD_VH, 5)),
        ("R_BIG_H", big["BUD_H"]), ("R_BIG_DX", big["BUD_DX"]), ("R_BIG_CY", big["CY"]), ("R_BIG_CY_NUM", big["CY_NUM"]), ("R_BIG_NUM_Y", big["NUM_Y"]),
        ("R_SMALL_H", small["BUD_H"]), ("R_SMALL_DX", small["BUD_DX"]), ("R_SMALL_CY", small["CY"]), ("R_SMALL_CY_NUM", small["CY_NUM"]), ("R_SMALL_NUM_Y", small["NUM_Y"])])
    rows = ",\n".join(f"        Triple(R.layout.widget_buds_s{sc}, {CARD_W * sc / 100:.1f}f, {CARD_H * sc / 100:.1f}f)" for sc in SCALES)
    return f'''package com.ava.budswidget

// Generated by tools/gen_widget.py — do not edit by hand.
/** Uniformly scaled copies of the widget layout: (layout, width dp, height dp). */
object WidgetSizes {{
    val layouts = listOf(
{rows},
    )

    /** Round version: same scales, its own layouts. */
    val roundLayouts = listOf(
{rrows},
    )

    const val CARD_W = {CARD_W}f
    const val LEVELS = {LEVELS}
    const val STEPS = {STEPS}
    const val SPEED_MAX = {SPEED_RANGE}
    const val SPEED_DEFAULT = {SPEED_DEFAULT}
    const val BIG_PAD = {BIG_PAD}f
    const val BIG_LOGO_MIN = {BIG_LOGO_MIN}
    const val BIG_LOGO_MAX = {BIG_LOGO_MAX}
    const val BIG_LOGO_DEFAULT = {BIG_LOGO}
    const val GLOW_STEPS = {len(BIG_GLOWS)}
    const val GLOW_DEFAULT = {BIG_GLOW_DEFAULT}
{rconst}
}}
'''

def layout_xml():
    def bars(prefix, w, h):
        return "".join(
            f'\n            <ProgressBar android:id="@+id/pb_{prefix}{i}" style="@style/Orbit" android:indeterminateDrawable="@drawable/orbit_{prefix}{i}" '
            f'android:layout_width="{w}dp" android:layout_height="{h}dp" android:layout_gravity="center" />' for i in range(STEPS)) + (
            f'\n            <ImageView android:id="@+id/st_{prefix}" android:src="@drawable/orbit_{prefix}_static" android:visibility="gone" '
            f'android:layout_width="{w}dp" android:layout_height="{h}dp" android:layout_gravity="center" />')

    def circle(side, cx, bud_id, src):
        return (f'\n            <FrameLayout android:layout_width="{S_BOX}dp" android:layout_height="{S_BOX}dp" '
                f'android:layout_marginStart="{cx - S_BOX / 2:g}dp" android:layout_marginTop="{ORBIT_Y - S_BOX / 2:g}dp">'
                f'\n            <ImageView android:id="@+id/{bud_id}" android:layout_width="{BUD_W}dp" android:layout_height="{BUD_H}dp" '
                f'android:layout_gravity="center" android:src="@drawable/{src}" />{bars(side, S_BOX, S_BOX)}\n            </FrameLayout>')

    bx = lambda cx: f"{cx - BUD_W / 2:g}"
    by = f"{COMB_BUD_CY - BUD_H / 2:g}"
    num = lambda id_: (f'<FrameLayout android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1">\n'
                       f'                <ImageView android:id="@+id/{id_}" android:layout_width="wrap_content" android:layout_height="{NUM_H}dp" '
                       f'android:layout_gravity="center" android:adjustViewBounds="true" android:scaleType="fitCenter" />\n            </FrameLayout>')
    row_h = NUM_H + 6
    BIG_BOX = BIG_LOGO_MAX * (24 + 2 * BIG_PAD) / 24       # the size slider shrinks it with padding
    return f'''{HEADER}<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root" android:layout_width="match_parent" android:layout_height="match_parent">
    <ImageView android:id="@+id/card_bg" android:layout_width="match_parent" android:layout_height="match_parent"
        android:scaleType="fitXY" android:src="@drawable/card_bg" />
    <ImageView android:id="@+id/card_solid" android:layout_width="match_parent" android:layout_height="match_parent"
        android:scaleType="fitXY" android:src="@drawable/card_solid" android:visibility="gone" />
    <FrameLayout android:layout_width="{CARD_W}dp" android:layout_height="{CARD_H}dp" android:layout_gravity="center">

        <FrameLayout android:id="@+id/comb_container" android:layout_width="match_parent" android:layout_height="match_parent">
            <ImageView android:id="@+id/bud_l_comb" android:layout_width="{BUD_W}dp" android:layout_height="{BUD_H}dp"
                android:layout_marginStart="{bx(CARD_W / 2 - COMB_BUD_DX)}dp" android:layout_marginTop="{by}dp" android:src="@drawable/bud_left" />
            <ImageView android:id="@+id/bud_r_comb" android:layout_width="{BUD_W}dp" android:layout_height="{BUD_H}dp"
                android:layout_marginStart="{bx(CARD_W / 2 + COMB_BUD_DX)}dp" android:layout_marginTop="{by}dp" android:src="@drawable/bud_right" />
            <FrameLayout android:layout_width="{C_BOX_W}dp" android:layout_height="{C_BOX_H}dp">{bars("c", C_BOX_W, C_BOX_H)}
            </FrameLayout>
        </FrameLayout>

        <FrameLayout android:id="@+id/sep_container" android:layout_width="match_parent" android:layout_height="match_parent"
            android:visibility="gone">
            <ImageView android:layout_width="{LOGO_BOX:g}dp" android:layout_height="{LOGO_BOX:g}dp"
                android:layout_marginStart="{CARD_W / 2 - LOGO_BOX / 2:g}dp" android:layout_marginTop="{LOGO_Y - LOGO_BOX / 2:g}dp"
                android:src="@drawable/logo" />{circle("l", LEFT_X, "bud_l_sep", "bud_left")}{circle("r", RIGHT_X, "bud_r_sep", "bud_right")}
            <ProgressBar android:id="@+id/pulse" style="@style/Pulse" android:indeterminateDrawable="@drawable/sparkle_pulse"
                android:layout_width="{SPARKLE}dp" android:layout_height="{SPARKLE}dp"
                android:layout_marginStart="{CARD_W / 2 - SPARKLE / 2:g}dp" android:layout_marginTop="{ORBIT_Y - SPARKLE / 2:g}dp" />
            <ImageView android:id="@+id/pulse_static" android:src="@drawable/sparkle_static" android:visibility="gone"
                android:layout_width="{SPARKLE}dp" android:layout_height="{SPARKLE}dp"
                android:layout_marginStart="{CARD_W / 2 - SPARKLE / 2:g}dp" android:layout_marginTop="{ORBIT_Y - SPARKLE / 2:g}dp" />
        </FrameLayout>

        <FrameLayout android:id="@+id/idle_container" android:layout_width="match_parent" android:layout_height="match_parent"
            android:visibility="gone">
            <ProgressBar android:id="@+id/idle_tw" style="@style/Orbit" android:indeterminateDrawable="@drawable/idle_twinkles"
                android:layout_width="match_parent" android:layout_height="match_parent" />
            <ImageView android:id="@+id/idle_logo" android:layout_width="{BIG_BOX:g}dp" android:layout_height="{BIG_BOX:g}dp"
                android:layout_marginStart="{CARD_W / 2 - BIG_BOX / 2:g}dp" android:layout_marginTop="{BIG_LOGO_Y - BIG_BOX / 2:g}dp"
                android:scaleType="fitCenter" android:src="@drawable/logo_big_g{BIG_GLOW_DEFAULT}" />
        </FrameLayout>

        <LinearLayout android:id="@+id/num_row" android:layout_width="match_parent" android:layout_height="{row_h}dp"
            android:layout_marginTop="{NUM_Y - row_h / 2:g}dp" android:gravity="center_vertical" android:orientation="horizontal">
            {num("pct_left")}
            <ImageView android:id="@+id/divider" android:layout_width="0.8dp" android:layout_height="{NUM_H + 4}dp" android:src="@color/divider" />
            {num("pct_right")}
        </LinearLayout>
    </FrameLayout>
</FrameLayout>
'''

def round_layout_xml():
    """Round widget. Buds are runtime-drawn gauge bitmaps; their size and the vertical position of
    buds + star are set at runtime (bud size option, number row shown or not)."""
    G, s = ROUND, ROUND["SIZES"]["big"]
    bh = s["BUD_H"]; bw = round(bh * BUD_VW / BUD_VH, 2)
    lb = G["LOGO"] * (24 + 2 * LOGO_PAD) / 24
    BIG_BOX = BIG_LOGO_MAX * (24 + 2 * BIG_PAD) / 24
    st, nh, nb = G["STAR"], G["NUM_H"], G["NUM_BOX"]
    row_h = nh + 6
    c = CARD_W / 2
    bud = lambda id_, cx: (f'\n            <ImageView android:id="@+id/{id_}" android:layout_width="{bw}dp" android:layout_height="{bh}dp" '
                           f'android:layout_marginStart="{cx - bw / 2:g}dp" android:layout_marginTop="{s["CY"] - bh / 2:g}dp" android:scaleType="fitCenter" />')
    num = lambda id_, cx: (f'\n                <FrameLayout android:layout_width="{nb}dp" android:layout_height="match_parent" android:layout_marginStart="{cx - nb / 2:g}dp">'
                           f'<ImageView android:id="@+id/{id_}" android:layout_width="wrap_content" android:layout_height="{nh}dp" '
                           f'android:layout_gravity="center" android:adjustViewBounds="true" android:scaleType="fitCenter" /></FrameLayout>')
    return f'''{HEADER}<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root" android:layout_width="match_parent" android:layout_height="match_parent">
    <FrameLayout android:layout_width="{CARD_W}dp" android:layout_height="{CARD_H}dp" android:layout_gravity="center">
        <ImageView android:id="@+id/card_bg" android:layout_width="match_parent" android:layout_height="match_parent"
            android:scaleType="fitXY" android:src="@drawable/round_bg" />
        <ImageView android:id="@+id/card_solid" android:layout_width="match_parent" android:layout_height="match_parent"
            android:scaleType="fitXY" android:src="@drawable/round_solid" android:visibility="gone" />
        <ProgressBar android:id="@+id/r_tw" style="@style/Orbit" android:indeterminateDrawable="@drawable/round_twinkles"
            android:layout_width="match_parent" android:layout_height="match_parent" />

        <FrameLayout android:id="@+id/idle_container" android:layout_width="match_parent" android:layout_height="match_parent"
            android:visibility="gone">
            <ImageView android:id="@+id/idle_logo" android:layout_width="{BIG_BOX:g}dp" android:layout_height="{BIG_BOX:g}dp"
                android:layout_gravity="center" android:scaleType="fitCenter" android:src="@drawable/logo_big_g{BIG_GLOW_DEFAULT}" />
        </FrameLayout>

        <FrameLayout android:id="@+id/r_content" android:layout_width="match_parent" android:layout_height="match_parent">
            <ImageView android:layout_width="{lb:g}dp" android:layout_height="{lb:g}dp"
                android:layout_marginStart="{c - lb / 2:g}dp" android:layout_marginTop="{G["LOGO_Y"] - lb / 2:g}dp"
                android:src="@drawable/logo" />{bud("r_bud_l", c - s["BUD_DX"])}{bud("r_bud_r", c + s["BUD_DX"])}
            <ProgressBar android:id="@+id/pulse" style="@style/Pulse" android:indeterminateDrawable="@drawable/sparkle_pulse"
                android:layout_width="{st}dp" android:layout_height="{st}dp"
                android:layout_marginStart="{c - st / 2:g}dp" android:layout_marginTop="{s["CY"] - st / 2:g}dp" />
            <ImageView android:id="@+id/pulse_static" android:src="@drawable/sparkle_static" android:visibility="gone"
                android:layout_width="{st}dp" android:layout_height="{st}dp"
                android:layout_marginStart="{c - st / 2:g}dp" android:layout_marginTop="{s["CY"] - st / 2:g}dp" />
            <FrameLayout android:id="@+id/r_nums" android:layout_width="match_parent" android:layout_height="{row_h}dp"
                android:layout_marginTop="{s["NUM_Y"] - row_h / 2:g}dp">{num("r_pct_l", c - G["NUM_DX"])}{num("r_pct_r", c + G["NUM_DX"])}{num("r_pct_c", c)}
                <ImageView android:id="@+id/r_div" android:layout_width="0.8dp" android:layout_height="{nh + 2}dp"
                    android:layout_marginStart="{c - 0.4:g}dp" android:layout_gravity="center_vertical" android:src="@color/divider" />
            </FrameLayout>
        </FrameLayout>
    </FrameLayout>
</FrameLayout>
'''

def styles_xml():
    return f'''{HEADER}<resources>
    <!-- ProgressBars whose indeterminate drawable is an animated vector: the platform starts
         it automatically, which is what lets the animation run inside a widget. -->
    <style name="Orbit">
        <item name="android:indeterminate">true</item>
        <item name="android:indeterminateOnly">true</item>
        <item name="android:visibility">gone</item>
    </style>
    <style name="Pulse">
        <item name="android:indeterminate">true</item>
        <item name="android:indeterminateOnly">true</item>
    </style>
</resources>
'''

def number_font_kotlin():
    f = FONTS[FONT]
    dots = f.get("glyphs", ROUNDED)
    dot_rows = ",\n".join(f"        '{k}' to listOf({', '.join(json.dumps(r) for r in v)})" for k, v in dots.items())
    line_rows = ",\n".join(f"        '{k}' to ({w}f to {json.dumps(p)})" for k, (w, p) in LINES.items())
    return f'''package com.ava.budswidget

// Generated by tools/gen_widget.py — do not edit by hand.
object NumberFont {{
    const val LINES = {"true" if f["kind"] == "lines" else "false"}

    const val ROWS = {f.get("rows", 9)}
    const val DOT_RADIUS = {f.get("radius", 0.3)}f
    const val GHOST_ALPHA = {f.get("ghost", 0.0)}f
    val dots: Map<Char, List<String>> = mapOf(
{dot_rows},
    )

    const val LINE_H = {LINE_H}f
    const val LINE_GAP = {LINE_GAP}f
    const val LINE_STROKE = {LINE_STROKE}f
    val lines: Map<Char, Pair<Float, String>> = mapOf(
{line_rows},
    )
}}
'''

def colors_xml():
    return (f'{HEADER}<resources>\n    <color name="dot_text">{TEXT_COLOR}</color>\n    <color name="divider">{DIVIDER}</color>\n'
            f'    <color name="accent">{PINK}</color>\n</resources>\n')

# ============================================================ preview output
def svg_color(c):
    return f"#{c[3:]}", round(int(c[1:3], 16) / 255, 3)

def svg_paint(spec, attr, defs, uid):
    if isinstance(spec, str):
        col, a = svg_color(spec)
        return f' {attr}="{col}" {attr}-opacity="{a}"'
    gid = f"g{uid[0]}"; uid[0] += 1
    if spec[0] == "linear":
        _, x1, y1, x2, y2, stops = spec
        open_, close = f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">', "</linearGradient>"
    else:
        _, cx, cy, r, stops = spec
        open_, close = f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{cx}" cy="{cy}" r="{r}">', "</radialGradient>"
    st = "".join(f'<stop offset="{o}" stop-color="{svg_color(c)[0]}" stop-opacity="{svg_color(c)[1]}"/>' for o, c in stops)
    defs.append(open_ + st + close)
    return f' {attr}="url(#{gid})"'

def svg_shapes(shapes, defs, uid):
    out = ""
    for sh in shapes:
        a = f' d="{sh["d"]}"'
        a += svg_paint(sh["fill"], "fill", defs, uid) if "fill" in sh else ' fill="none"'
        if sh.get("even_odd"):
            a += ' fill-rule="evenodd"'
        if "stroke" in sh:
            a += (svg_paint(sh["stroke"], "stroke", defs, uid) +
                  f' stroke-width="{sh.get("stroke_width", 1)}" stroke-linecap="{sh.get("cap", "round")}" stroke-linejoin="{sh.get("join", "miter")}"')
        out += f"<path{a}/>"
    return out

def preview_html():
    defs, uid = [], [0]
    orb = dict(orbits(), i=idle_spec(), rt=round_twinkle_spec())
    tw_svg = {}
    for k, o in orb.items():
        for i, tw in enumerate(o["twinkles"]):
            g, s = twinkle_shapes(tw["size"])
            tw_svg[f"{k}{i}"] = [svg_shapes([g], defs, uid), svg_shapes([s], defs, uid)]
    data = dict(
        CARD_W=CARD_W, CARD_H=CARD_H, BUD_W=BUD_W, BUD_H=BUD_H, BUD_VX=BUD_VX, BUD_VY=BUD_VY, BUD_VW=BUD_VW, BUD_VH=BUD_VH,
        C_BOX_W=C_BOX_W, C_BOX_H=C_BOX_H, COMB_BUD_DX=COMB_BUD_DX, COMB_BUD_CY=COMB_BUD_CY,
        S_BOX=S_BOX, LEFT_X=LEFT_X, RIGHT_X=RIGHT_X, ORBIT_Y=ORBIT_Y, SPARKLE=SPARKLE, ROUND=ROUND, LOGO=LOGO, LOGO_Y=LOGO_Y, LOGO_PAD=LOGO_PAD, BIG_LOGO=BIG_LOGO, BIG_LOGO_OPTIONS=BIG_LOGO_OPTIONS, BIG_PAD=BIG_PAD, BIG_LOGO_Y=BIG_LOGO_Y,
        NUM_Y=NUM_Y, NUM_H=NUM_H, TEXT=svg_color(TEXT_COLOR), DIVIDER=svg_color(DIVIDER), TRAIL_WIDTH=TRAIL_WIDTH,
        trails=trails(), orbits=orb, fonts={k: {kk: vv for kk, vv in v.items()} for k, v in FONTS.items()}, font=FONT,
        lines={k: [w, p] for k, (w, p) in LINES.items()}, LINE_H=LINE_H, LINE_GAP=LINE_GAP, LINE_STROKE=LINE_STROKE,
        budStyle=BUD_STYLE, durations=[step_duration(i + SPEED_DEFAULT) for i in range(LEVELS)],
        flicker=STAR_FLICKER, pulse=SPARKLE_PULSE,
        svg=dict(buds={s: svg_shapes(bud_shapes(s), defs, uid) for s in ("white", "outline")},
                 logo=logo_svg(LOGO_PAD, 0, LOGO_FILL, defs, uid), logoBig=logo_svg(BIG_PAD, BIG_GLOWS[BIG_GLOW_DEFAULT], BIG_FILL, defs, uid),
                 sparkleGlow=svg_shapes([sparkle_glow()], defs, uid), sparkleBody=svg_shapes([sparkle_body()], defs, uid),
                 card=svg_shapes(card_shapes(CARD_W, CARD_H, CARD_R), defs, uid),
                 starGlow={k: svg_shapes([star_glow(v["star"])], defs, uid) for k, v in orb.items()},
                 starBody={k: svg_shapes([star_body(v["star"])], defs, uid) for k, v in orb.items()},
                 twinkles=tw_svg),
    )
    template = (PROJECT / "tools" / "preview_template.html").read_text(encoding="utf-8")
    return template.replace("/*DATA*/null", json.dumps(data)).replace("<!--DEFS-->", "".join(defs))

# ============================================================ main
def main():
    for f in list(DRAW.glob("orbit_*.xml")) + [DRAW / "sparkle.xml", KOTLIN / "DotGlyphs.kt"]:
        if f.exists():
            f.unlink()
    for name, spec in orbits().items():
        for k in range(STEPS):
            (DRAW / f"orbit_{name}{k}.xml").write_text(orbit_avd(spec, step_duration(k)), encoding="utf-8")
    # the artwork shows the right bud; the left one is its mirror image
    (DRAW / "bud_right.xml").write_text(bud_vector(BUD_STYLE, True), encoding="utf-8")
    (DRAW / "bud_left.xml").write_text(bud_vector(BUD_STYLE, False), encoding="utf-8")
    # the other style too: the app lets the user switch between white and outline earbuds
    (DRAW / "bud_right_outline.xml").write_text(bud_vector("outline", True), encoding="utf-8")
    (DRAW / "bud_left_outline.xml").write_text(bud_vector("outline", False), encoding="utf-8")
    (DRAW / "sparkle_pulse.xml").write_text(sparkle_avd(), encoding="utf-8")
    (DRAW / "logo.xml").write_text(logo_vd(LOGO_PAD, 0, LOGO_FILL), encoding="utf-8")
    for name, spec in orbits().items():
        (DRAW / f"orbit_{name}_static.xml").write_text(orbit_static(spec), encoding="utf-8")
    (DRAW / "sparkle_static.xml").write_text(sparkle_static(), encoding="utf-8")
    for f in DRAW.glob("logo_big*.xml"):
        f.unlink()
    for i, gk in enumerate(BIG_GLOWS):
        (DRAW / f"logo_big_g{i}.xml").write_text(logo_vd(BIG_PAD, gk, BIG_FILL), encoding="utf-8")
    (DRAW / "idle_twinkles.xml").write_text(orbit_avd(idle_spec(), 1000), encoding="utf-8")
    # plain white card, tinted at runtime with the colour the user picks
    (DRAW / "card_solid.xml").write_text(card_shape_xml(solid=True), encoding="utf-8")
    (DRAW / "card_bg.xml").write_text(card_shape_xml(solid=False), encoding="utf-8")
    (LAYOUT / "widget_buds.xml").write_text(layout_xml(), encoding="utf-8")
    (DRAW / "round_bg.xml").write_text(round_card_xml(solid=False), encoding="utf-8")
    (DRAW / "round_solid.xml").write_text(round_card_xml(solid=True), encoding="utf-8")
    (DRAW / "round_twinkles.xml").write_text(orbit_avd(round_twinkle_spec(), 1000), encoding="utf-8")
    (LAYOUT / "widget_round.xml").write_text(round_layout_xml(), encoding="utf-8")
    for f in LAYOUT.glob("widget_round_s*.xml"):
        f.unlink()
    for sc in SCALES:
        (LAYOUT / f"widget_round_s{sc}.xml").write_text(scaled_layout(round_layout_xml(), sc / 100), encoding="utf-8")
    # The same layout uniformly scaled: launchers give a 2x2 cell anywhere from ~110 to ~200dp
    # (it depends on display size / density), so Android picks the largest copy that fits.
    for f in LAYOUT.glob("widget_buds_s*.xml"):
        f.unlink()
    for sc in SCALES:
        (LAYOUT / f"widget_buds_s{sc}.xml").write_text(scaled_layout(layout_xml(), sc / 100), encoding="utf-8")
    (KOTLIN / "WidgetSizes.kt").write_text(widget_sizes_kotlin(), encoding="utf-8")
    (RES / "values" / "colors.xml").write_text(colors_xml(), encoding="utf-8")
    (RES / "values" / "styles.xml").write_text(styles_xml(), encoding="utf-8")
    (KOTLIN / "NumberFont.kt").write_text(number_font_kotlin(), encoding="utf-8")
    PREVIEW.parent.mkdir(exist_ok=True)
    PREVIEW.write_text(preview_html(), encoding="utf-8")
    print("generated drawables, layout, font and", PREVIEW.relative_to(PROJECT))

if __name__ == "__main__":
    main()
