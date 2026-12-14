"""Builds the capsule machine's models in the bundled resource pack: the machine (a base with a handle plate and a
prize chute, a clear case of capsules on top, a dome lid), its handle, and a capsule in each colour.

Run from the repository root: python3 tools/draw-gacha.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in GachaMachine.java: x to its right, y up, z out of its front. The machine
is drawn at 16 pixels a block round (0, CAB_Y, 0) and shown at scale 1. The handle is drawn round its axle, a capsule
round its middle.
"""
import importlib.util
import math
import os
import random
from PIL import Image, ImageDraw

spec = importlib.util.spec_from_file_location("crane", os.path.join(os.path.dirname(__file__), "draw-crane.py"))
crane = importlib.util.module_from_spec(spec)
spec.loader.exec_module(crane)
Model, tex, picture, gloss, solid, font, chrome, stars, glass = (crane.Model, crane.tex, crane.picture, crane.gloss,
                                                                 crane.solid, crane.font, crane.chrome, crane.stars,
                                                                 crane.glass)

# As in GachaMachine.java.
HALF, BACK, FRONT = 0.4, -0.4, 0.4
BASE_TOP = 1.0
CASE = (1.04, 1.74)
CASE_HALF = 0.37
HANDLE_Y = 0.68
CHUTE = (0.18, 0.42)  # the chute's opening, bottom and top
TRAY_Z = 0.58
CAB_Y = 1.0

RED = (226, 40, 52)
WHITE = (246, 246, 248)
YELLOW = (255, 210, 60)
BLACK = (14, 14, 18)
# Capsule colours by tier, as in GachaMachine.java.
TIERS = {"white": (236, 236, 240), "blue": (60, 140, 255), "purple": (170, 80, 230), "gold": (255, 196, 40),
         "rainbow": None}


def front_art():
    """The base's front: red with white polka dots, a plate round the handle, the chute below, a price strip."""
    w, h = 2 * HALF, BASE_TOP
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        k = 1.12 - 0.3 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    rnd = random.Random(6)
    for _ in range(40):
        x, y, r = rnd.uniform(0, pw), rnd.uniform(0, ph), rnd.uniform(6, 14)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, 60))
    sx = pw / w

    def py(y):
        return (BASE_TOP - y) * sx

    # The handle's plate: a chrome disc with arrows round it.
    cx, cy, r = pw / 2, py(HANDLE_Y), 0.19 * sx
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(200, 202, 210, 255), outline=(120, 122, 130, 255), width=4)
    for k in range(3):
        a = math.radians(90 - k * 120)
        ax, ay = cx + r * 1.2 * math.cos(a), cy - r * 1.2 * math.sin(a)
        d.polygon([(ax, ay - 8), (ax + 10, ay), (ax, ay + 8)], fill=YELLOW + (255,))
    # The chute's opening.
    d.rounded_rectangle([cx - 0.17 * sx, py(CHUTE[1]), cx + 0.17 * sx, py(CHUTE[0])], radius=16, fill=(16, 14, 20, 255),
                        outline=YELLOW + (255,), width=5)
    # A strip at the top: capsules in a row.
    d.rectangle([0, 0, pw, py(BASE_TOP - 0.12)], fill=WHITE + (255,))
    for k, col in enumerate(("white", "blue", "purple", "gold", "rainbow")):
        x = pw * (0.12 + k * 0.19)
        c = TIERS[col] or (255, 90, 160)
        d.ellipse([x - 14, 6, x + 14, 34], fill=c + (255,), outline=(60, 60, 70, 255), width=2)
    return img, uv


def side_art():
    w, h = FRONT - BACK, BASE_TOP
    img, d, (pw, ph), uv = picture(w, h, 256)
    for y in range(int(ph)):
        k = 1.12 - 0.3 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    stars(d, (10, 30, pw - 10, ph - 10), (255, 255, 255, 130), 7, 9, (5, 10))
    d.rectangle([0, 0, pw, ph * 0.12], fill=WHITE + (255,))
    return img, uv


def machine():
    m = Model(16, 0, CAB_Y, 0, oy=8)
    t = m.t
    red = t("red", tex("gacha_red", gloss(RED, 16, 2)))
    white = t("white", tex("gacha_white", gloss(WHITE, 16, 3)))
    steel = t("steel", tex("gacha_chrome", chrome(32)))
    black = t("black", tex("gacha_black", solid(BLACK, 16, 2)))
    gl = t("glass", tex("gacha_glass", glass(32), clear=True))
    img, front_uv = front_art()
    front = t("front", tex("gacha_front", img))
    img, side_uv = side_art()
    side = t("side", tex("gacha_side", img))
    east_uv = [side_uv[2], side_uv[1], side_uv[0], side_uv[3]]
    # The base.
    m.box(-HALF, 0, BACK, HALF, BASE_TOP, FRONT, red,
          faces={"south": (front, front_uv), "west": (side, side_uv), "east": (side, east_uv)})
    # The chute: a dark mouth in the front, and a little tray sticking out under it.
    m.box(-0.16, CHUTE[0], FRONT - 0.15, 0.16, CHUTE[1] - 0.02, FRONT + 0.001, black, skip=("south",))
    m.box(-0.2, CHUTE[0] - 0.06, FRONT, 0.2, CHUTE[0], TRAY_Z + 0.02, steel)
    m.box(-0.2, CHUTE[0], TRAY_Z, 0.2, CHUTE[0] + 0.06, TRAY_Z + 0.02, steel)
    for x in (-0.2, 0.18):
        m.box(x, CHUTE[0], FRONT, x + 0.02, CHUTE[0] + 0.06, TRAY_Z, steel)
    # Chrome rims round the case's bottom and top; the case clear; a dome lid.
    m.box(-HALF - 0.01, BASE_TOP, BACK - 0.01, HALF + 0.01, CASE[0], FRONT + 0.01, steel)
    m.box(-CASE_HALF, CASE[0], -CASE_HALF, CASE_HALF, CASE[1], CASE_HALF, gl, skip=("down",))
    m.box(-HALF - 0.01, CASE[1], BACK - 0.01, HALF + 0.01, CASE[1] + 0.05, FRONT + 0.01, steel)
    m.box(-0.3, CASE[1] + 0.05, -0.3, 0.3, CASE[1] + 0.14, 0.3, red)
    m.box(-0.2, CASE[1] + 0.14, -0.2, 0.2, CASE[1] + 0.2, 0.2, red)
    m.box(-0.06, CASE[1] + 0.2, -0.06, 0.06, CASE[1] + 0.26, 0.06, white)
    # Its floor, under the capsules: white.
    m.box(-CASE_HALF, CASE[0], -CASE_HALF, CASE_HALF, CASE[0] + 0.01, CASE_HALF, white)
    m.save("gacha_machine")


def handle():
    """The handle: a chrome hub with a bar across it, turning about its axle (z, out of the front) at the centre."""
    m = Model(16)
    steel = m.t("steel", tex("gacha_chrome", chrome(32)))
    red = m.t("red", tex("gacha_knob", gloss((250, 210, 60), 16, 7)))
    m.box(-0.07, -0.07, 0, 0.07, 0.07, 0.04, steel)
    m.box(-0.16, -0.035, 0.03, 0.16, 0.035, 0.09, steel)
    for x in (-0.2, 0.13):
        m.box(x, -0.045, 0.02, x + 0.07, 0.045, 0.1, red)
    m.save("gacha_handle")


def rainbow(size=32):
    img = Image.new("RGBA", (size, size))
    cols = [(255, 70, 70), (255, 160, 40), (255, 230, 60), (80, 220, 90), (60, 160, 255), (170, 90, 240)]
    for y in range(size):
        c = cols[y * len(cols) // size]
        for x in range(size):
            img.putpixel((x, y), c + (255,))
    return img


def capsule(name, colour):
    """A capsule round its middle: coloured top, white bottom, a band where they close; nearly round, from a box and
    the same box turned 45 degrees."""
    m = Model(16)
    top = m.t("top", tex("gacha_cap_" + name, rainbow() if colour is None else gloss(colour, 16, 11)))
    bottom = m.t("bottom", tex("gacha_white", gloss(WHITE, 16, 3)))
    band = m.t("band", tex("gacha_band", solid((200, 200, 210), 16, 2)))
    r = 0.085
    for rot in (None, ("y", 45, (0, 0, 0))):
        m.box(-r, 0.004, -r, r, r * 0.95, r, top, rot=rot)
        m.box(-r, -r * 0.95, -r, r, -0.004, r, bottom, rot=rot)
    m.box(-r - 0.004, -0.006, -r - 0.004, r + 0.004, 0.006, r + 0.004, band)
    m.box(-r * 0.7, r * 0.95, -r * 0.7, r * 0.7, r * 1.15, r * 0.7, top)
    m.box(-r * 0.7, -r * 1.15, -r * 0.7, r * 0.7, -r * 0.95, r * 0.7, bottom)
    m.save("gacha_capsule_" + name)


if __name__ == "__main__":
    machine()
    handle()
    for name, colour in TIERS.items():
        capsule(name, colour)
    print("gacha models written")
