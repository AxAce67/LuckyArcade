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
STOOL_Z = 1.55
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
        d.line([(0, y), (pw, y)], fill=(int(34 + 50 * t), int(20 + 10 * t), int(64 + 40 * (1 - t)), 255))
    rnd = random.Random(8)
    for _ in range(60):
        x, y = rnd.uniform(0, pw), rnd.uniform(0, ph * 0.6)
        d.point((x, y), fill=(255, 255, 255, 255))
    pts = []
    for i in range(9):
        pts.append((i * pw / 8, ph * (0.62 if i % 2 == 0 else 0.5)))
    d.line(pts, fill=CYAN + (255,), width=6)
    d.line([(x, y + 16) for x, y in pts], fill=PINK + (255,), width=6)
    return img, uv


def marquee():
    w, h = 2 * HALF, MARQUEE[1] - MARQUEE[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=BLACK + (255,))
    d.rounded_rectangle([6, 6, pw - 7, ph - 7], radius=10, outline=CYAN + (255,), width=4)
    d.rounded_rectangle([14, 14, pw - 15, ph - 15], radius=6, outline=PINK + (255,), width=3)
    return img, uv


def bezel():
    """Black glossy frame with a thin neon line round the screen's opening."""
    img = Image.new("RGBA", (32, 32), BLACK + (255,))
    return img


def panel_art():
    w, h = 2 * HALF, PANEL_Z - FACE
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=(24, 24, 32, 255))
    # Rings round where the stick and the buttons stand.
    for cx, col in ((0.3, (200, 40, 40)), (0.62, CYAN), (0.78, PINK)):
        x = cx * pw
        r = ph * 0.28
        d.ellipse([x - r, ph * 0.5 - r, x + r, ph * 0.5 + r], outline=col + (255,), width=3)
    d.rectangle([0, ph - 6, pw, ph], fill=CYAN + (255,))
    return img, uv


def coin_door():
    w, h = 2 * HALF, PANEL[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=BODY + (255,))
    dx0, dx1, dy0, dy1 = pw * 0.32, pw * 0.68, ph * 0.18, ph * 0.62
    d.rounded_rectangle([dx0, dy0, dx1, dy1], radius=6, fill=(150, 150, 160, 255), outline=(220, 220, 230, 255), width=3)
    for k in range(2):
        x = dx0 + (dx1 - dx0) * (0.3 + 0.4 * k)
        d.rectangle([x - 10, dy0 + 20, x + 10, dy0 + 60], fill=(40, 10, 10, 255), outline=(255, 80, 60, 255), width=2)
        d.rectangle([x - 3, dy0 + 28, x + 3, dy0 + 52], fill=(10, 10, 10, 255))
    d.rectangle([0, 0, pw, 6], fill=PINK + (255,))
    return img, uv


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
    # The marquee, leaning out a little over the screen, lit (its words are a display in front).
    m.box(-HALF, MARQUEE[0], FACE - 0.15, HALF, MARQUEE[1], FACE + 0.08, black, faces={"south": (mq, mq_uv)})
    m.box(-HALF - 0.02, MARQUEE[1], BACK, HALF + 0.02, MARQUEE[1] + 0.04, FACE + 0.1, pink)
    # The control panel jutting out under the screen, the coin door under it.
    m.box(-HALF, 0, FACE - 0.1, HALF, PANEL[0], FACE + 0.08, body, faces={"south": (door, door_uv)})
    m.box(-HALF, PANEL[0] - 0.04, FACE - 0.1, HALF, PANEL[1] - 0.04, PANEL_Z, body, faces={"up": (panel, panel_uv)})
    # The neon strip along its front edge stands a hair in front of it (on the same plane the two would flicker).
    m.box(-HALF - 0.005, PANEL[0] - 0.05, PANEL_Z, HALF + 0.005, PANEL[0] - 0.01, PANEL_Z + 0.012, cyan)
    top = PANEL[1] - 0.04
    pz = (FACE + PANEL_Z) / 2
    # The stick: a shaft and a red ball, and two buttons.
    sx = -HALF + 0.3 * 2 * HALF
    m.box(sx - 0.015, top, pz - 0.015, sx + 0.015, top + 0.12, pz + 0.015, steel)
    m.box(sx - 0.045, top + 0.1, pz - 0.045, sx + 0.045, top + 0.19, pz + 0.045, red)
    for frac, col in ((0.62, cyan), (0.78, pink)):
        bx = -HALF + frac * 2 * HALF
        m.box(bx - 0.04, top, pz - 0.04, bx + 0.04, top + 0.03, pz + 0.04, col)
    # The stool in front: a round-ish seat on a chrome pole and a foot.
    for w, y0, y1 in ((0.17, STOOL_TOP - 0.1, STOOL_TOP - 0.02), (0.13, STOOL_TOP - 0.02, STOOL_TOP)):
        m.box(-w, y0, STOOL_Z - w, w, y1, STOOL_Z + w, seat)
    m.box(-0.03, 0.03, STOOL_Z - 0.03, 0.03, STOOL_TOP - 0.1, STOOL_Z + 0.03, steel)
    m.box(-0.12, 0.3, STOOL_Z - 0.12, 0.12, 0.33, STOOL_Z + 0.12, steel)  # a foot ring
    m.box(-0.15, 0, STOOL_Z - 0.15, 0.15, 0.03, STOOL_Z + 0.15, steel)
    m.save("retro_cabinet")


if __name__ == "__main__":
    build()
    print("retro model written")
