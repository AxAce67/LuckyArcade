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
STOOL_TOP = 0.8  # a tall bar stool, so a seated player looks straight at the screen

BODY = (34, 20, 64)
CYAN = (60, 220, 255)
PINK = (255, 70, 170)
YELLOW = (255, 220, 70)
BLACK = (14, 12, 18)


def side_art():
    """The side: deep purple, a cyan and pink neon zigzag, a grid of stars."""
    w, h = FACE + 0.4 - BACK, MARQUEE[1]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(120 - 70 * t), int(50 - 20 * t), int(190 - 80 * t), 255))
    rnd = random.Random(8)
    for _ in range(90):
        x, y = rnd.uniform(0, pw), rnd.uniform(0, ph * 0.55)
        r = rnd.choice((1, 1, 2))
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, 255))
    # Two neon zigzags across the middle, and a sunset of stripes low down.
    pts = []
    for i in range(9):
        pts.append((i * pw / 8, ph * (0.6 if i % 2 == 0 else 0.48)))
    d.line(pts, fill=CYAN + (255,), width=10)
    d.line([(x, y + 26) for x, y in pts], fill=PINK + (255,), width=10)
    for k in range(5):
        y = ph * (0.78 + k * 0.04)
        d.rectangle([0, y, pw, y + ph * 0.018], fill=(255, 150 - k * 20, 60 + k * 20, 255))
    # Neon edging all round.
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
    img, door_uv = coin_door()
    door = t("door", tex("retro_door", img))
    seat = t("seat", tex("retro_seat", gloss((200, 30, 60), 16, 7)))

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
    m.box(-HALF, PANEL[0] - 0.04, FACE - 0.1, HALF, PANEL[1] - 0.04, PANEL_Z, body, faces={"up": (panel, panel_uv)})
    # The neon strip along its front edge stands a hair in front of it (on the same plane the two would flicker).
    m.box(-HALF - 0.005, PANEL[0] - 0.05, PANEL_Z, HALF + 0.005, PANEL[0] - 0.01, PANEL_Z + 0.012, cyan)
    top = PANEL[1] - 0.04
    pz = FACE - 0.1 + CONTROLS_AT * (PANEL_Z - (FACE - 0.1))
    # The stick: a black dust cover, a thin shaft and a smaller round red ball. Short, and nearer the front edge than
    # the buttons: from the stool a taller one stood in front of the bottom of the screen.
    sx = -HALF + 0.3 * 2 * HALF
    sz = FACE - 0.1 + 0.8 * (PANEL_Z - (FACE - 0.1))
    rounded(m, sx, top, top + 0.01, sz, 0.04, black)
    m.box(sx - 0.008, top, sz - 0.008, sx + 0.008, top + 0.05, sz + 0.008, steel)
    rounded(m, sx, top + 0.04, top + 0.085, sz, 0.03, red)
    m.box(sx - 0.019, top + 0.033, sz - 0.019, sx + 0.019, top + 0.092, sz + 0.019, red)
    # Two round buttons in chrome rings.
    for frac, col in ((0.62, cyan), (0.78, pink)):
        bx = -HALF + frac * 2 * HALF
        rounded(m, bx, top, top + 0.012, pz, 0.045, steel)
        rounded(m, bx, top + 0.012, top + 0.04, pz, 0.033, col)
    # The stool in front: a round-ish seat on a chrome pole and a foot.
    # A thick round cushion with a chrome band under it, a pole, a foot ring and a round foot.
    rounded(m, 0, STOOL_TOP - 0.14, STOOL_TOP - 0.11, STOOL_Z, 0.2, steel)
    rounded(m, 0, STOOL_TOP - 0.11, STOOL_TOP - 0.02, STOOL_Z, 0.21, seat)
    rounded(m, 0, STOOL_TOP - 0.02, STOOL_TOP, STOOL_Z, 0.17, seat)
    m.box(-0.03, 0.03, STOOL_Z - 0.03, 0.03, STOOL_TOP - 0.14, STOOL_Z + 0.03, steel)
    rounded(m, 0, 0.3, 0.33, STOOL_Z, 0.13, steel)
    rounded(m, 0, 0, 0.03, STOOL_Z, 0.17, steel)
    m.save("retro_cabinet")


if __name__ == "__main__":
    build()
    print("retro model written")
