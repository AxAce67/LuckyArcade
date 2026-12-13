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
STOOL_TOP = 0.8  # a tall bar stool, so a seated player looks straight at the screen

BODY = (34, 20, 64)
CYAN = (60, 220, 255)
PINK = (255, 70, 170)
YELLOW = (255, 220, 70)
BLACK = (14, 12, 18)


def side_art():
    """The side: a night sky with stars, a striped setting sun over dark hills, a neon grid floor running off to it,
    ARCADE written down the top, and neon edging."""
    w, h = FACE + 0.4 - BACK, MARQUEE[1]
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
    d.rectangle([0, 0, pw - 1, ph - 1], outline=CYAN + (255,), width=6)
    return img, uv


def marquee():
    w, h = 2 * HALF, MARQUEE[1] - MARQUEE[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=BLACK + (255,))
    d.rounded_rectangle([6, 6, pw - 7, ph - 7], radius=10, outline=CYAN + (255,), width=4)
    d.rounded_rectangle([14, 14, pw - 15, ph - 15], radius=6, outline=PINK + (255,), width=3)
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
    """Under the panel: purple with neon lines, INSERT COIN, and a chrome door with two glowing red coin slots."""
    w, h = 2 * HALF, PANEL[0]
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
    return img


def rounded(m, cx, y0, y1, cz, r, t):
    """A short round-ish column: two crossing boxes and a middle one, so its corners are cut."""
    # (Each a hair taller than the last, so their tops and bottoms never share a plane and flicker.)
    m.box(cx - r, y0, cz - r * 0.6, cx + r, y1, cz + r * 0.6, t)
    m.box(cx - r * 0.6, y0 - 0.002, cz - r, cx + r * 0.6, y1 + 0.002, cz + r, t)
    m.box(cx - r * 0.85, y0 - 0.001, cz - r * 0.85, cx + r * 0.85, y1 + 0.001, cz + r * 0.85, t)


def build():
    m = Model(8, 0, 1.25, 0.5, oy=8)
    t = m.t
    body = t("body", tex("retro_body", gloss(BODY, 16, 1)))
    black = t("black", tex("retro_black", bezel()))
    cyan = t("cyan", tex("retro_cyan", solid(CYAN, 16, 3)))
    pink = t("pink", tex("retro_pink", solid(PINK, 16, 3)))
    red = t("red", tex("retro_red", gloss((220, 40, 40), 16, 5)))
    steel = t("steel", tex("retro_chrome", chrome(32)))
    img, side_uv = side_art()
    side = t("side", tex("retro_side", img))
    img, mq_uv = marquee()
    mq = t("marquee", tex("retro_marquee", img))
    img, panel_uv = panel_art()
    panel = t("panel", tex("retro_panel", img))
    img, front_uv = panel_front()
    front = t("front", tex("retro_panel_front", img))
    img, door_uv = coin_door()
    door = t("door", tex("retro_door", img))
    seat = t("seat", tex("retro_seat", gloss((200, 30, 60), 16, 7)))
    slot = t("slot", tex("retro_slot", solid((255, 60, 50), 16, 3)))
    grille = t("grille", tex("retro_grille", speaker()))

    # The body: from the back up to under the marquee, as deep as the screen's face.
    # (Its face sits well back from the screen: the map in an invisible frame lies close to the wall, and two surfaces
    # that near each other flicker.)
    m.box(-HALF, 0, BACK, HALF, MARQUEE[1], FACE - 0.1, body,
          faces={"east": (side, side_uv), "west": (side, side_uv), "south": black})
    # The bezel round the screen: strips left, right, under and over it, standing just proud of the face.
    m.box(-HALF, SCREEN[0] - 0.06, FACE - 0.1, HALF, SCREEN[0], FACE + 0.03, black)
    m.box(-HALF, SCREEN[1], FACE - 0.1, HALF, SCREEN[1] + 0.06, FACE + 0.03, black)
    for x0 in (-HALF, 0.5):
        m.box(x0, SCREEN[0], FACE - 0.1, x0 + (HALF - 0.5), SCREEN[1], FACE + 0.03, black)
    # A dark back behind the screen, further in still.
    m.box(-0.5, SCREEN[0], FACE - 0.12, 0.5, SCREEN[1], FACE - 0.1, black, skip=("up", "down", "east", "west", "north"))
    # Neon edges along the front of the sides.
    for x0 in (-HALF - 0.01, HALF - 0.02):
        m.box(x0, 0, FACE - 0.05, x0 + 0.03, MARQUEE[1], FACE, cyan)
        m.box(x0, 0, BACK - 0.01, x0 + 0.03, MARQUEE[1], BACK + 0.04, pink)
    # A neon frame round the screen, standing out of the bezel.
    n = 0.025
    for x0, y0, x1, y1 in ((-0.5 - n, SCREEN[0] - n, 0.5 + n, SCREEN[0]), (-0.5 - n, SCREEN[1], 0.5 + n, SCREEN[1] + n),
                           (-0.5 - n, SCREEN[0], -0.5, SCREEN[1]), (0.5, SCREEN[0], 0.5 + n, SCREEN[1])):
        # (Only in front of the bezel: going through it, its sides lay on the bezel's and flickered.)
        m.box(x0, y0, FACE + 0.03, x1, y1, FACE + 0.05, cyan)
    # The marquee, leaning out a little over the screen, lit (its words are a display in front).
    m.box(-HALF, MARQUEE[0], FACE - 0.15, HALF, MARQUEE[1], FACE + 0.08, black, faces={"south": (mq, mq_uv)})
    m.box(-HALF - 0.02, MARQUEE[1], BACK, HALF + 0.02, MARQUEE[1] + 0.04, FACE + 0.1, pink)
    # The control panel jutting out under the screen, the coin door under it.
    m.box(-HALF, 0, FACE - 0.1, HALF, PANEL[0], FACE + 0.08, body, faces={"south": (door, door_uv)})
    m.box(-HALF, PANEL[0] - 0.04, FACE - 0.1, HALF, PANEL[1] - 0.04, PANEL_Z, body,
          faces={"up": (panel, panel_uv), "south": (front, front_uv)})
    # The neon strip along its front edge stands a hair in front of it (on the same plane the two would flicker).
    m.box(-HALF - 0.005, PANEL[0] - 0.05, PANEL_Z, HALF + 0.005, PANEL[0] - 0.01, PANEL_Z + 0.012, cyan)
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
    # Over the screen, under the marquee: a speaker grille between two little lamps.
    m.box(-0.42, SPEAKER[0], FACE + 0.031, 0.42, SPEAKER[1], FACE + 0.045, grille)
    for x, col in ((-0.5, cyan), (0.5, pink)):
        m.box(x - 0.03, SPEAKER[0] + 0.01, FACE + 0.031, x + 0.03, SPEAKER[1] - 0.01, FACE + 0.06, col)
    # Neon along the top and bottom of each side, joining the front and back edges.
    for x0 in (-HALF - 0.01, HALF - 0.02):
        m.box(x0, MARQUEE[1] - 0.03, BACK + 0.04, x0 + 0.03, MARQUEE[1], FACE - 0.05, cyan)
        m.box(x0, 0, BACK + 0.04, x0 + 0.03, 0.03, FACE - 0.05, pink)
    # The stool in front: a round-ish seat on a chrome pole and a foot.
    # A thick round cushion with a chrome band under it, a pole, a foot ring and a round foot.
    rounded(m, 0, STOOL_TOP - 0.14, STOOL_TOP - 0.11, STOOL_Z, 0.2, steel)
    rounded(m, 0, STOOL_TOP - 0.11, STOOL_TOP - 0.02, STOOL_Z, 0.21, seat)
    rounded(m, 0, STOOL_TOP - 0.02, STOOL_TOP, STOOL_Z, 0.17, seat)
    m.box(-0.03, 0.03, STOOL_Z - 0.03, 0.03, STOOL_TOP - 0.14, STOOL_Z + 0.03, steel)
    rounded(m, 0, 0.3, 0.33, STOOL_Z, 0.13, steel)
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
