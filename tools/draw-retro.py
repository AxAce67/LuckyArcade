"""Builds the video game cabinet's model in the bundled resource pack: an upright cabinet with a lit marquee, a bezel
round the screen (the screen itself is a map in an item frame), a control panel with a stick and two buttons, a coin
door, and a stool in front.

Run from the repository root: python3 tools/draw-retro.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in RetroMachine.java: x to its right, y up, z out of its front, the base
block's centre at x = z = 0. The screen fills the block in front of the cabinet at height 1 to 2 (x -0.5 to 0.5, its
face at z = 0.5). The model is drawn at 8 pixels a block round (0, 1.25, 0.5) and shown at scale 2.
"""
import importlib.util
import math
import os
import random
from PIL import Image, ImageDraw

spec = importlib.util.spec_from_file_location("crane", os.path.join(os.path.dirname(__file__), "draw-crane.py"))
crane = importlib.util.module_from_spec(spec)
spec.loader.exec_module(crane)
Model, tex, picture, gloss, solid, font, chrome = (crane.Model, crane.tex, crane.picture, crane.gloss, crane.solid,
                                                   crane.font, crane.chrome)

HALF = 0.62  # half the cabinet's width (the screen is 1 block, the sides stand outside it)
BACK = -0.45
FACE = 0.5  # the screen's face
SCREEN = (1.0, 2.0)
MARQUEE = (2.1, 2.55)
ROOF = 2.6
SIDE = 0.05  # the side panels' thickness; everything else stands between them
INNER = HALF - SIDE
# The profile of the sides, front edge by height: a kick plate, the lower front with the coin door, a 45 degree apron up
# to the control panel's front, the panel, the screen set back between the sides, and the marquee leaning out over it.
KICK = (0.1, 0.62)
LOWER_Z = 0.6
APRON = (0.45, 0.82)  # the apron runs from the lower front at this first height up to the panel's front at the second
PANEL_SIDE_Z = 0.97
PANEL_SIDE_TOP = 0.98
SCREEN_SIDE_Z = 0.62
MARQUEE_Z = 0.78
DOOR_Z = 0.58
PANEL = (0.86, 1.0)  # the control panel's front and back heights
PANEL_Z = 0.95
CONTROLS_AT = 0.6  # how far from the back of the panel's top to its front the stick and buttons stand
STOOL_Z = 1.35
# As in RetroMachine.java: the stick (nearer the front: from the stool a stick further back stood in front of the bottom
# of the screen), the two buttons, the coin slot, and the speaker between the screen and the marquee.
TOP = PANEL[1] - 0.04
STICK_X, STICK_Z = -HALF + 0.3 * 2 * HALF, FACE - 0.1 + 0.8 * (PANEL_Z - (FACE - 0.1))
BUTTON_X = (-HALF + 0.62 * 2 * HALF, -HALF + 0.78 * 2 * HALF)
BUTTON_Z = FACE - 0.1 + CONTROLS_AT * (PANEL_Z - (FACE - 0.1))
# (The back of the panel's top lies under the bezel: the coin slot goes at the front, where it shows.)
COIN_X, COIN_Z = -HALF + 0.92 * 2 * HALF, FACE - 0.1 + 0.8 * (PANEL_Z - (FACE - 0.1))
SPEAKER = (2.03, 2.095)
BEZEL = (0.9, 2.08)
# The stool's top, where a seated player's hips are (the seat a little under it, as in RetroMachine.java): at this height
# their eyes are level with the middle of the screen and their legs reach forward under the control panel.
STOOL_TOP = 0.65

BODY = (34, 20, 64)
CYAN = (60, 220, 255)
PINK = (255, 70, 170)
YELLOW = (255, 220, 70)
BLACK = (14, 12, 18)


def side_art():
    """The side: a night sky with stars, a striped setting sun over dark hills, a neon grid floor running off to it,
    ARCADE written down the top, and neon edging."""
    w, h = PANEL_SIDE_Z - BACK, ROOF
    img, d, (pw, ph), uv = picture(w, h, 512)
    horizon = ph * 0.62
    for y in range(int(horizon)):
        t = y / horizon
        d.line([(0, y), (pw, y)], fill=(int(30 + 90 * t), int(14 + 20 * t), int(80 + 70 * t), 255))
    rnd = random.Random(8)
    for _ in range(70):
        x, y = rnd.uniform(0, pw), rnd.uniform(ph * 0.12, horizon * 0.7)
        r = rnd.choice((1, 1, 2))
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, 255))
    # The sun: orange to pink down it, cut by dark stripes in its lower half.
    sx, sy, sr = pw * 0.5, horizon, pw * 0.3
    for y in range(int(sy - sr), int(sy)):
        t = (y - (sy - sr)) / sr
        half = math.sqrt(max(0, sr * sr - (y - sy) ** 2))
        if t > 0.5 and int((t - 0.5) * 30) % 3 == 0:
            continue
        d.line([(sx - half, y), (sx + half, y)], fill=(255, int(200 - 130 * t), int(60 + 110 * t), 255))
    # Dark hills against it.
    hills = [(0, horizon)]
    for k in range(9):
        hills.append((k * pw / 8, horizon - (rnd.uniform(0.03, 0.09) if k % 2 else 0.01) * ph))
    hills.append((pw, horizon))
    d.polygon(hills, fill=(40, 16, 60, 255))
    # The floor: deep purple with a neon grid running to the horizon.
    d.rectangle([0, horizon, pw, ph], fill=(26, 8, 44, 255))
    for k in range(-8, 9):
        d.line([(pw / 2 + k * pw * 0.03, horizon), (pw / 2 + k * pw * 0.22, ph)], fill=PINK + (255,), width=3)
    y, step = horizon, ph * 0.012
    while y < ph:
        d.line([(0, y), (pw, y)], fill=PINK + (255,), width=3)
        step *= 1.45
        y += step
    d.line([(0, horizon), (pw, horizon)], fill=CYAN + (255,), width=4)
    # ARCADE across the top, in neon.
    f = font(int(ph * 0.075))
    text = "ARCADE"
    tw = d.textlength(text, font=f)
    d.text(((pw - tw) / 2, ph * 0.03), text, font=f, fill=CYAN + (255,), stroke_width=3, stroke_fill=PINK + (255,))
    return img, uv


def marquee():
    """The backlit marquee: a glowing purple night, a neon horizon, and ARCADE in big chrome letters with a pink glow."""
    w, h = 2 * INNER, MARQUEE[1] - MARQUEE[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(40 + 80 * t), int(10 + 20 * t), int(90 + 60 * t), 255))
    rnd = random.Random(3)
    for _ in range(40):
        x, y = rnd.uniform(0, pw), rnd.uniform(0, ph * 0.6)
        d.point((x, y), fill=(255, 255, 255, 255))
    # A sun sinking behind the horizon, and the horizon's neon line.
    hz = ph * 0.78
    d.pieslice([pw * 0.5 - ph * 0.5, hz - ph * 0.5, pw * 0.5 + ph * 0.5, hz + ph * 0.5], 180, 360, fill=(255, 120, 90, 255))
    for k in range(3):
        y = hz - ph * (0.08 + 0.1 * k)
        d.rectangle([0, y, pw, y + 2 + k], fill=(60 + 20 * k, 16, 100, 255))
    d.rectangle([0, hz, pw, ph], fill=(24, 6, 40, 255))
    for k in range(-10, 11):
        d.line([(pw / 2 + k * 12, hz), (pw / 2 + k * 60, ph)], fill=PINK + (200,), width=2)
    d.line([(0, hz), (pw, hz)], fill=CYAN + (255,), width=3)
    # The name: glow, then chrome letters with a dark edge.
    f = font(int(ph * 0.62))
    text = "ARCADE"
    tw = d.textlength(text, font=f)
    x, y = (pw - tw) / 2, ph * 0.02
    for r, a in ((9, 60), (6, 90), (3, 140)):
        d.text((x, y), text, font=f, fill=PINK + (a,), stroke_width=r, stroke_fill=PINK + (a,))
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).text((x, y), text, font=f, fill=(255, 255, 255, 255), stroke_width=2, stroke_fill=(40, 10, 60, 255))
    # Chrome: light at the top of the letters, a dark band across the middle, warm low down.
    grad = Image.new("RGBA", img.size, (0, 0, 0, 0))
    gd = ImageDraw.Draw(grad)
    top, bottom = y + ph * 0.12, y + ph * 0.75
    for yy in range(int(top), int(bottom) + 1):
        t = (yy - top) / max(1, bottom - top)
        c = (235, 245, 255) if t < 0.45 else (70, 60, 120) if t < 0.52 else (255, int(200 - 80 * (t - 0.52) / 0.48), 120)
        gd.line([(0, yy), (img.width, yy)], fill=c + (255,))
    mask = layer.split()[3]
    chrome_letters = Image.composite(grad, layer, mask.point(lambda v: 255 if v > 0 else 0))
    # Keep the dark edge where the letters' outline was drawn.
    edge = layer.copy()
    img.alpha_composite(Image.composite(chrome_letters, edge, ImageDraw_mask(layer)))
    # A thin chrome frame round the lit panel.
    d.rectangle([0, 0, pw - 1, ph - 1], outline=(200, 200, 215, 255), width=4)
    return img, uv


def ImageDraw_mask(layer):
    """Where the letters are white (their inside, not their dark edge)."""
    r, g, b, a = layer.split()
    return r.point(lambda v: 255 if v > 200 else 0)


def bezel_art():
    """The glass round the screen, printed: black fading to purple, a fine pink line round the opening, chevrons at the
    sides pointing in. (Under the screen it is hidden by the panel.) Covers x -INNER..INNER, y BEZEL[0]..BEZEL[1]."""
    w, h = 2 * INNER, BEZEL[1] - BEZEL[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(16 + 20 * t), 10, int(26 + 40 * t), 255))

    def px(x):
        return (x + INNER) / (2 * INNER) * pw

    def py(y):
        return (BEZEL[1] - y) / (BEZEL[1] - BEZEL[0]) * ph

    # The pink line just outside the neon frame.
    d.rectangle([px(-0.545), py(SCREEN[1] + 0.045), px(0.545), py(SCREEN[0] - 0.045)], outline=PINK + (255,), width=2)
    # Chevrons down each side.
    for k in range(8):
        y = py(SCREEN[0] + 0.1 + k * 0.11)
        for x0, sgn in ((px(-0.56), 1), (px(0.56), -1)):
            d.line([(x0, y - 5), (x0 + sgn * 6, y), (x0, y + 5)], fill=CYAN + (255,), width=2)
    return img, uv


def bezel():
    """Black, a little purple towards the bottom."""
    img = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            img.putpixel((x, y), (14 + y // 4, 12, 18 + y // 2, 255))
    return img


def panel_art():
    """The panel's top, from just inside the cabinet (the top of the picture) to its front edge."""
    w, h = 2 * HALF, PANEL_Z - (FACE - 0.1)
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=(24, 24, 32, 255))
    cy = ph * CONTROLS_AT
    # Rings round where the stick and the buttons stand, and a little 1P label.
    # (The stick stands further forward than the buttons, at 0.8.)
    for cx, at, col in ((0.3, 0.8, (230, 50, 50)), (0.62, CONTROLS_AT, CYAN), (0.78, CONTROLS_AT, PINK)):
        x, y = cx * pw, ph * at
        r = ph * (0.17 if at > CONTROLS_AT else 0.2)
        d.ellipse([x - r, y - r, x + r, y + r], outline=col + (255,), width=3)
    f = font(int(ph * 0.14))
    d.text((pw * 0.06, cy - ph * 0.08), "1P", font=f, fill=YELLOW + (255,))
    return img, uv


def panel_front():
    """The panel's front edge: the five games as little pictures in a row (its bottom is behind the neon strip)."""
    w, h = 2 * HALF, PANEL[1] - PANEL[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=(24, 20, 44, 255))
    size = ph * 0.6
    y0 = ph * 0.08
    gap = (pw - 5 * size) / 6
    for k, draw in enumerate((icon_snake, icon_merge, icon_bricks, icon_blocks, icon_dodge)):
        x0 = gap + k * (size + gap)
        d.rectangle([x0, y0, x0 + size, y0 + size], fill=(8, 8, 14, 255), outline=(90, 90, 120, 255), width=2)
        draw(d, x0 + 3, y0 + 3, size - 6)
    return img, uv


def icon_snake(d, x, y, s):
    c = s / 6
    for i, (cx, cy) in enumerate(((1, 1), (2, 1), (3, 1), (4, 1), (4, 2), (4, 3), (3, 3), (2, 3))):
        d.rectangle([x + cx * c, y + cy * c, x + (cx + 1) * c - 1, y + (cy + 1) * c - 1], fill=(150, 255, 120, 255) if i == 0 else (80, 220, 90, 255))
    d.ellipse([x + 1.2 * c, y + 4.2 * c, x + 1.9 * c, y + 4.9 * c], fill=(230, 40, 40, 255))


def icon_merge(d, x, y, s):
    c = s / 2
    for k, (col, n) in enumerate((((238, 228, 218), "2"), ((237, 224, 200), "4"), ((242, 177, 121), "8"), ((246, 124, 95), "16"))):
        tx, ty = x + (k % 2) * c, y + (k // 2) * c
        d.rectangle([tx + 1, ty + 1, tx + c - 2, ty + c - 2], fill=col + (255,))
        f = font(int(c * 0.5))
        tw = d.textlength(n, font=f)
        d.text((tx + (c - tw) / 2, ty + c * 0.2), n, font=f, fill=(90, 80, 70, 255))


def icon_bricks(d, x, y, s):
    c = s / 4
    for row, col in enumerate(((230, 40, 40), (255, 140, 40), (255, 214, 60))):
        for k in range(4):
            d.rectangle([x + k * c + 1, y + row * c * 0.6 + 1, x + (k + 1) * c - 1, y + (row + 1) * c * 0.6 - 1], fill=col + (255,))
    d.rectangle([x + s * 0.45, y + s * 0.65, x + s * 0.55, y + s * 0.75], fill=(255, 255, 255, 255))
    d.rectangle([x + s * 0.3, y + s * 0.9, x + s * 0.7, y + s], fill=(245, 245, 245, 255))


def icon_blocks(d, x, y, s):
    c = s / 4
    for cx, cy, col in ((1, 0, (160, 80, 240)), (0, 1, (160, 80, 240)), (1, 1, (160, 80, 240)), (2, 1, (160, 80, 240)),
                        (0, 3, (60, 220, 255)), (1, 3, (60, 220, 255)), (2, 3, (60, 220, 255)), (3, 3, (60, 220, 255)),
                        (3, 2, (255, 214, 60)), (2, 2, (255, 214, 60))):
        d.rectangle([x + cx * c + 1, y + cy * c + 1, x + (cx + 1) * c - 1, y + (cy + 1) * c - 1], fill=col + (255,))


def icon_dodge(d, x, y, s):
    for rx, ry, r in ((0.2, 0.15, 0.12), (0.7, 0.3, 0.1), (0.4, 0.5, 0.09)):
        d.ellipse([x + (rx - r) * s, y + (ry - r) * s, x + (rx + r) * s, y + (ry + r) * s], fill=(140, 110, 90, 255))
    d.polygon([(x + s * 0.5, y + s * 0.7), (x + s * 0.35, y + s), (x + s * 0.65, y + s)], fill=CYAN + (255,))


def coin_door():
    """The lower front: purple, INSERT COIN, and a chrome door with two glowing red coin slots."""
    w, h = 2 * INNER, APRON[0] + 0.02 - KICK[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(70 - 40 * t), int(30 - 14 * t), int(130 - 70 * t), 255))
    d.rectangle([0, 0, pw, 8], fill=PINK + (255,))
    for k, col in enumerate((CYAN, PINK)):
        y = ph * (0.12 + 0.05 * k)
        d.line([(0, y), (pw, y)], fill=col + (255,), width=4)
    f = font(int(ph * 0.09))
    text = "INSERT COIN"
    tw = d.textlength(text, font=f)
    d.text(((pw - tw) / 2, ph * 0.22), text, font=f, fill=YELLOW + (255,), stroke_width=2, stroke_fill=(90, 40, 0, 255))
    dx0, dx1, dy0, dy1 = pw * 0.3, pw * 0.7, ph * 0.36, ph * 0.8
    d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=8, fill=(160, 160, 172, 255), outline=(230, 230, 240, 255), width=4)
    for k in range(2):
        x = dx0 + (dx1 - dx0) * (0.3 + 0.4 * k)
        d.rounded_rectangle([x - 16, dy0 + 18, x + 16, dy0 + 78], radius=4, fill=(255, 60, 50, 255), outline=(255, 190, 170, 255), width=3)
        d.rectangle([x - 3, dy0 + 28, x + 3, dy0 + 68], fill=(20, 6, 6, 255))
    d.rectangle([0, ph - 10, pw, ph], fill=CYAN + (255,))
    return img, uv


def speaker():
    """A dark grille of little holes."""
    img = Image.new("RGBA", (64, 8))
    for y in range(8):
        for x in range(64):
            hole = x % 3 == 1 and y % 3 == 1
            img.putpixel((x, y), (6, 6, 10, 255) if hole else (46, 44, 58, 255))
    # Both dimensions must be multiples of 16 to preserve four mip levels in the block atlas.
    return img.resize((128, 16), Image.Resampling.NEAREST)


def rounded(m, cx, y0, y1, cz, r, t):
    """A short round-ish column: two crossing boxes and a middle one, so its corners are cut."""
    # (Each a hair taller than the last, so their tops and bottoms never share a plane and flicker.)
    m.box(cx - r, y0, cz - r * 0.6, cx + r, y1, cz + r * 0.6, t)
    m.box(cx - r * 0.6, y0 - 0.002, cz - r, cx + r * 0.6, y1 + 0.002, cz + r, t)
    m.box(cx - r * 0.85, y0 - 0.001, cz - r * 0.85, cx + r * 0.85, y1 + 0.001, cz + r * 0.85, t)


def side_uv(uv, z0, z1, y0, y1, east):
    """The part of the side art for a side piece from z0 to z1 and y0 to y1. The art runs back to front left to right;
    seen from the east the front is on the left, so there it is read the other way (else ARCADE would be mirrored)."""
    U, V = uv[2], uv[3]
    w = PANEL_SIDE_Z - BACK

    def u(z):
        return round((z - BACK) / w * U, 4)

    def v(y):
        return round((ROOF - y) / ROOF * V, 4)

    return [u(z1), v(y1), u(z0), v(y0)] if east else [u(z0), v(y1), u(z1), v(y0)]


def sub_uv(uv, x0, x1, y0, y1, left, right, bottom, top):
    """The part of a picture covering left..right, bottom..top for a face from x0..x1, y0..y1."""
    U, V = uv[2], uv[3]
    return [round((x0 - left) / (right - left) * U, 4), round((top - y1) / (top - bottom) * V, 4),
            round((x1 - left) / (right - left) * U, 4), round((top - y0) / (top - bottom) * V, 4)]


def build():
    m = Model(8, 0, 1.25, 0.5, oy=8)
    t = m.t
    body = t("body", tex("retro_body", gloss(BODY, 16, 1)))
    black = t("black", tex("retro_black", bezel()))
    cyan = t("cyan", tex("retro_cyan", solid(CYAN, 16, 3)))
    pink = t("pink", tex("retro_pink", solid(PINK, 16, 3)))
    steel = t("steel", tex("retro_chrome", chrome(32)))
    img, art_uv = side_art()
    side = t("side", tex("retro_side", img))
    img, mq_uv = marquee()
    mq = t("marquee", tex("retro_marquee", img))
    img, bz_uv = bezel_art()
    bz = t("bezel", tex("retro_bezel", img))
    img, panel_uv = panel_art()
    panel = t("panel", tex("retro_panel", img))
    img, front_uv = panel_front()
    front = t("front", tex("retro_panel_front", img))
    img, door_uv = coin_door()
    door = t("door", tex("retro_door", img))
    seat = t("seat", tex("retro_seat", gloss((200, 30, 60), 16, 7)))
    slot = t("slot", tex("retro_slot", solid((255, 60, 50), 16, 3)))
    grille = t("grille", tex("retro_grille", speaker()))

    # The sides: one panel each side, cut to the cabinet's profile, the art across them, neon along their front edges.
    slope_c = ((LOWER_Z + PANEL_SIDE_Z) / 2, (APRON[0] + APRON[1]) / 2)
    slope_len = (PANEL_SIDE_Z - LOWER_Z) * math.sqrt(2)
    pieces = ((0, KICK[0], KICK[1]), (KICK[0], APRON[1], LOWER_Z), (APRON[1], PANEL_SIDE_TOP, PANEL_SIDE_Z),
              (PANEL_SIDE_TOP, MARQUEE[0], SCREEN_SIDE_Z), (MARQUEE[0], ROOF, MARQUEE_Z))
    for sgn in (-1, 1):
        x0, x1 = (HALF - SIDE, HALF) if sgn > 0 else (-HALF, -HALF + SIDE)
        face = "east" if sgn > 0 else "west"
        for y0, y1, z1 in pieces:
            m.box(x0, y0, BACK, x1, y1, z1, body, faces={face: (side, side_uv(art_uv, BACK, z1, y0, y1, sgn > 0))})
            # Neon down the front edge, standing just outside the side (on its plane it would flicker).
            nx0, nx1 = (HALF, HALF + 0.012) if sgn > 0 else (-HALF - 0.012, -HALF)
            m.box(nx0, y0, z1 - 0.03, nx1, y1, z1, cyan)
        # The apron's slope on the side: a slab turned 45 degrees, its underside on the slope (a hair thinner than the
        # side, so no face shares the side's plane), and a little block filling the corner it leaves.
        m.box(x0 + 0.002, slope_c[1], slope_c[0] - slope_len / 2 + 0.003, x1 - 0.002, slope_c[1] + 0.2,
              slope_c[0] + slope_len / 2 - 0.003, body, rot=("x", -45, (0, slope_c[1], slope_c[0])),
              faces={face: (side, side_uv(art_uv, LOWER_Z, PANEL_SIDE_Z, APRON[0], APRON[1], sgn > 0))})
        m.box(x0 + 0.002, APRON[1] - 0.09, LOWER_Z, x1 - 0.002, APRON[1], LOWER_Z + 0.09, body)
        nx0, nx1 = (HALF, HALF + 0.012) if sgn > 0 else (-HALF - 0.012, -HALF)
        m.box(nx0, slope_c[1] - 0.015, slope_c[0] - slope_len / 2, nx1, slope_c[1], slope_c[0] + slope_len / 2, cyan,
              rot=("x", -45, (0, slope_c[1], slope_c[0])))
        # Neon along the tops of the steps: the panel's and the marquee's undersides, and pink along the back edge.
        m.box(nx0, PANEL_SIDE_TOP - 0.015, SCREEN_SIDE_Z, nx1, PANEL_SIDE_TOP, PANEL_SIDE_Z, cyan)
        m.box(nx0, MARQUEE[0], SCREEN_SIDE_Z, nx1, MARQUEE[0] + 0.015, MARQUEE_Z, cyan)
        m.box(nx0, ROOF - 0.015, BACK, nx1, ROOF, MARQUEE_Z, cyan)
        m.box(nx0, 0, BACK, nx1, ROOF, BACK + 0.03, pink)

    # The body between the sides: from the back to just behind the screen.
    m.box(-INNER, KICK[0], BACK, INNER, MARQUEE[0], FACE - 0.1, body, skip=("east", "west"), faces={"south": black})
    # The kick plate at the bottom, a neon line along its top.
    m.box(-INNER, 0, BACK, INNER, KICK[0], KICK[1] - 0.02, black, skip=("east", "west"))
    m.box(-INNER, KICK[0] - 0.012, KICK[1] - 0.02, INNER, KICK[0], KICK[1] - 0.008, pink)
    # The lower front with the coin door, up to where the apron starts.
    m.box(-INNER, KICK[0], FACE - 0.1, INNER, APRON[0] + 0.02, DOOR_Z, body, skip=("east", "west"), faces={"south": (door, door_uv)})
    # The apron: a slab at 45 degrees from the lower front up to the panel's front, and the corner it leaves filled.
    m.box(-INNER, slope_c[1], slope_c[0] - slope_len / 2 + 0.003, INNER, slope_c[1] + 0.2, slope_c[0] + slope_len / 2 - 0.003,
          body, skip=("east", "west"), rot=("x", -45, (0, slope_c[1], slope_c[0])))
    m.box(-INNER, APRON[1] - 0.09, LOWER_Z, INNER, APRON[1], LOWER_Z + 0.09, body, skip=("east", "west"))
    # The control panel.
    m.box(-INNER, PANEL[0] - 0.04, FACE - 0.1, INNER, PANEL[1] - 0.04, PANEL_Z, body, skip=("east", "west"),
          faces={"up": (panel, panel_uv), "south": (front, front_uv)})
    # The bezel round the screen: strips left, right, under and over it, standing just proud of the face, printed.
    for x0, y0, x1, y1 in ((-INNER, BEZEL[0], INNER, SCREEN[0]), (-INNER, SCREEN[1], INNER, BEZEL[1]),
                           (-INNER, SCREEN[0], -0.5, SCREEN[1]), (0.5, SCREEN[0], INNER, SCREEN[1])):
        m.box(x0, y0, FACE - 0.1, x1, y1, FACE + 0.03, black, skip=("east", "west"),
              faces={"south": (bz, sub_uv(bz_uv, x0, x1, y0, y1, -INNER, INNER, BEZEL[0], BEZEL[1]))})
    # A dark back behind the screen, further in still.
    m.box(-0.5, SCREEN[0], FACE - 0.12, 0.5, SCREEN[1], FACE - 0.1, black, skip=("up", "down", "east", "west", "north"))
    # A neon frame round the screen, standing out of the bezel.
    n = 0.025
    for x0, y0, x1, y1 in ((-0.5 - n, SCREEN[0] - n, 0.5 + n, SCREEN[0]), (-0.5 - n, SCREEN[1], 0.5 + n, SCREEN[1] + n),
                           (-0.5 - n, SCREEN[0], -0.5, SCREEN[1]), (0.5, SCREEN[0], 0.5 + n, SCREEN[1])):
        # (Only in front of the bezel: going through it, its sides lay on the bezel's and flickered.)
        m.box(x0, y0, FACE + 0.03, x1, y1, FACE + 0.05, cyan)
    # Over the screen, under the marquee: a speaker grille between two little lamps.
    m.box(-0.42, SPEAKER[0], FACE + 0.031, 0.42, SPEAKER[1], FACE + 0.045, grille)
    for x, col in ((-0.49, cyan), (0.49, pink)):
        m.box(x - 0.03, SPEAKER[0] + 0.01, FACE + 0.031, x + 0.03, SPEAKER[1] - 0.01, FACE + 0.06, col)
    # The marquee, leaning out over the screen, lit; the roof over it, a chrome trim along its front.
    m.box(-INNER, MARQUEE[0], FACE - 0.1, INNER, MARQUEE[1], MARQUEE_Z - 0.02, black, skip=("east", "west"),
          faces={"south": (mq, mq_uv)})
    m.box(-INNER, MARQUEE[1], BACK, INNER, ROOF, MARQUEE_Z, body, skip=("east", "west"))
    m.box(-INNER, MARQUEE[1] - 0.012, MARQUEE_Z - 0.02, INNER, MARQUEE[1], MARQUEE_Z, steel, skip=("east", "west"))
    m.box(-INNER, MARQUEE[0], MARQUEE_Z - 0.02, INNER, MARQUEE[0] + 0.012, MARQUEE_Z, steel, skip=("east", "west"))

    top = PANEL[1] - 0.04
    pz = FACE - 0.1 + CONTROLS_AT * (PANEL_Z - (FACE - 0.1))
    # The stick's dust cover and the buttons' chrome rings; the stick and the button caps are models of their own,
    # moved as the player presses keys (retro_stick, retro_button_cyan, retro_button_pink).
    rounded(m, STICK_X, top, top + 0.01, STICK_Z, 0.04, black)
    for x in BUTTON_X:
        rounded(m, x, top, top + 0.012, pz, 0.045, steel)
    # A coin slot at the front right of the panel: a chrome plate with a lit red slot.
    m.box(COIN_X - 0.05, top, COIN_Z - 0.035, COIN_X + 0.05, top + 0.01, COIN_Z + 0.035, steel)
    m.box(COIN_X - 0.025, top + 0.001, COIN_Z - 0.008, COIN_X + 0.025, top + 0.012, COIN_Z + 0.008, slot)
    # The stool in front: a thick round cushion with a chrome band under it, a pole, a foot ring and a round foot.
    rounded(m, 0, STOOL_TOP - 0.14, STOOL_TOP - 0.11, STOOL_Z, 0.2, steel)
    rounded(m, 0, STOOL_TOP - 0.11, STOOL_TOP - 0.02, STOOL_Z, 0.21, seat)
    rounded(m, 0, STOOL_TOP - 0.02, STOOL_TOP, STOOL_Z, 0.17, seat)
    m.box(-0.03, 0.03, STOOL_Z - 0.03, 0.03, STOOL_TOP - 0.14, STOOL_Z + 0.03, steel)
    rounded(m, 0, 0.25, 0.28, STOOL_Z, 0.13, steel)
    rounded(m, 0, 0, 0.03, STOOL_Z, 0.17, steel)
    m.save("retro_cabinet")


# The moving parts, drawn 8 times their size (shown at scale 1/8) round where they pivot: the stick at the bottom of
# its shaft, a button cap at the top of its ring.
PART = 8


def stick():
    m = Model(16)
    red = m.t("red", tex("retro_red", gloss((220, 40, 40), 16, 5)))
    steel = m.t("steel", tex("retro_chrome", chrome(32)))
    k = PART
    m.box(-0.008 * k, 0, -0.008 * k, 0.008 * k, 0.05 * k, 0.008 * k, steel)
    rounded(m, 0, 0.04 * k, 0.085 * k, 0, 0.03 * k, red)
    m.box(-0.019 * k, 0.033 * k, -0.019 * k, 0.019 * k, 0.092 * k, 0.019 * k, red)
    m.save("retro_stick")


def button(name, colour):
    m = Model(16)
    cap = m.t("cap", tex("retro_" + name, solid(colour, 16, 3)))
    k = PART
    rounded(m, 0, 0, 0.028 * k, 0, 0.033 * k, cap)
    m.save("retro_button_" + name)


def coin():
    m = Model(16)
    gold = m.t("gold", tex("retro_coin", gloss((255, 200, 60), 16, 9)))
    k = PART
    # Standing on its edge, facing the front, to drop into the slot.
    m.box(-0.022 * k, -0.022 * k, -0.004 * k, 0.022 * k, 0.022 * k, 0.004 * k, gold)
    m.box(-0.015 * k, -0.03 * k, -0.0035 * k, 0.015 * k, 0.03 * k, 0.0035 * k, gold)
    m.box(-0.03 * k, -0.015 * k, -0.0036 * k, 0.03 * k, 0.015 * k, 0.0036 * k, gold)
    m.save("retro_coin")


if __name__ == "__main__":
    build()
    stick()
    button("cyan", CYAN)
    button("pink", PINK)
    coin()
    print("retro model written")
