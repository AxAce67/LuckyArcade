"""Builds the hammer game's models in the bundled resource pack: the cabinet (a base with the swing gauge, a strike pad
in front, a tall tower with a rail and a bell on top), the puck that runs up the rail, and the mallet.

Run from the repository root: python3 tools/draw-hammer.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in HammerMachine.java: x to its right, y up, z out of its front. The
cabinet is drawn at 8 pixels a block round (0, CAB_Y, 0) and shown at scale 2. The puck is drawn at 16 a block round
its middle, the mallet round the end of its handle (where it is held and turns).
"""
import importlib.util
import math
import os
import random
from PIL import Image, ImageDraw

spec = importlib.util.spec_from_file_location("crane", os.path.join(os.path.dirname(__file__), "draw-crane.py"))
crane = importlib.util.module_from_spec(spec)
spec.loader.exec_module(crane)
Model, tex, picture, gloss, solid, font, chrome, stars, stripes = (crane.Model, crane.tex, crane.picture, crane.gloss,
                                                                   crane.solid, crane.font, crane.chrome, crane.stars,
                                                                   crane.stripes)

# As in HammerMachine.java.
HALF, BACK, FRONT = 0.6, -0.5, 0.1
BASE_TOP = 1.5
STEP = (0.18, 0.72)  # the pad's step: its height and how far out it comes
PAD_Z = 0.42
GAUGE_Y, GAUGE_CELL, CELLS = 1.3, 0.07, 15
TOWER = (BASE_TOP, 3.9)
TOWER_HALF, TOWER_Z = 0.3, (-0.4, -0.12)
RAIL_Z = -0.1
LAMP_X, LAMP_Y, LAMP_STEP, LAMPS = 0.2, 1.62, 0.11, 20
BELL_Y = 3.98
CAB_Y = 2.1

RED = (214, 40, 46)
YELLOW = (255, 208, 60)
CREAM = (250, 236, 200)
BLUE = (40, 90, 200)
NAVY = (22, 34, 80)
BLACK = (14, 14, 18)
WOOD = (176, 120, 70)


def base_art():
    """The base's front: circus stripes, a dark panel for the score (a text display), and the gauge's slot."""
    w, h = 2 * HALF, BASE_TOP - STEP[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    stripes(d, (0, 0, pw, ph), RED + (255,), CREAM + (255,), 34, 0)
    sx = pw / w

    def py(y):
        return (BASE_TOP - y) * sx

    # The gauge's slot, black with a gold rim.
    gx = CELLS * GAUGE_CELL / 2 + 0.03
    d.rounded_rectangle([(HALF - gx) * sx, py(GAUGE_Y + 0.07), (HALF + gx) * sx, py(GAUGE_Y - 0.07)], radius=6,
                        fill=BLACK + (255,), outline=YELLOW + (255,), width=4)
    # The score panel.
    d.rounded_rectangle([0.1 * sx, py(1.12), (2 * HALF - 0.1) * sx, py(0.42)], radius=14, fill=NAVY + (255,),
                        outline=YELLOW + (255,), width=5)
    stars(d, (0.14 * sx, py(1.08), (2 * HALF - 0.14) * sx, py(0.46)), (255, 255, 255, 40), 12, 2, (4, 8))
    return img, uv


def tower_art():
    """The tower's front: deep blue, numbers up the side by tens, a red band at the top under the bell."""
    w, h = 2 * TOWER_HALF, TOWER[1] - TOWER[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(30 + 30 * (1 - t)), int(40 + 40 * (1 - t)), int(110 + 80 * (1 - t)), 255))
    sx = pw / w

    def py(y):
        return (TOWER[1] - y) * sx

    # The rail down the middle.
    d.rectangle([pw / 2 - 0.035 * sx, 0, pw / 2 + 0.035 * sx, ph], fill=(170, 176, 190, 255))
    f = font(int(sx * 0.07))
    for k in range(1, 11):
        y = py(LAMP_Y + (k * 2 - 0.5) * LAMP_STEP)
        label = str(k * 10)
        tw = d.textlength(label, font=f)
        col = RED if k == 10 else YELLOW
        d.text((pw * 0.5 - 0.075 * sx - tw, y - sx * 0.04), label, font=f, fill=col + (255,), stroke_width=1, stroke_fill=BLACK + (255,))
    d.rectangle([0, 0, pw, py(TOWER[1] - 0.12)], fill=RED + (255,))
    return img, uv


def pad_art():
    """The strike pad's top: a red and white target."""
    img = Image.new("RGBA", (64, 64), (90, 90, 100, 255))
    d = ImageDraw.Draw(img)
    for r, col in ((30, CREAM), (24, RED), (17, CREAM), (10, RED), (4, YELLOW)):
        d.ellipse([32 - r, 32 - r, 32 + r, 32 + r], fill=col + (255,))
    return img


def cabinet():
    m = Model(8, 0, CAB_Y, 0, oy=8)
    t = m.t
    red = t("red", tex("hammer_red", gloss(RED, 16, 2)))
    navy = t("navy", tex("hammer_navy", gloss(NAVY, 16, 3)))
    yellow = t("yellow", tex("hammer_yellow", gloss(YELLOW, 16, 4)))
    steel = t("steel", tex("hammer_chrome", chrome(32)))
    black = t("black", tex("hammer_black", solid(BLACK, 16, 2)))
    gold = t("gold", tex("hammer_gold", gloss((240, 186, 40), 16, 5)))
    img, base_uv = base_art()
    base = t("base", tex("hammer_base", img))
    img, tower_uv = tower_art()
    tower = t("tower", tex("hammer_tower", img))
    pad = t("pad", tex("hammer_pad", pad_art()))
    # The base, its front on the stripes, a gold trim round its top.
    m.box(-HALF, STEP[0], BACK, HALF, BASE_TOP, FRONT, red, faces={"south": (base, base_uv)})
    m.box(-HALF, 0, BACK, HALF, STEP[0], FRONT, navy)
    m.box(-HALF - 0.03, BASE_TOP, BACK - 0.03, HALF + 0.03, BASE_TOP + 0.05, FRONT + 0.03, yellow)
    # The step out front with the pad on it.
    m.box(-0.42, 0, FRONT, 0.42, STEP[0], STEP[1], navy)
    m.box(-0.44, STEP[0] - 0.02, STEP[1] - 0.02, 0.44, STEP[0] + 0.01, STEP[1] + 0.02, yellow)
    m.box(-0.22, STEP[0], PAD_Z - 0.22, 0.22, STEP[0] + 0.05, PAD_Z + 0.22, black, faces={"up": pad})
    # The tower and its rail, with a gold frame up each side.
    m.box(-TOWER_HALF, TOWER[0], TOWER_Z[0], TOWER_HALF, TOWER[1], TOWER_Z[1], navy, faces={"south": (tower, tower_uv)})
    for x in (-TOWER_HALF - 0.04, TOWER_HALF):
        m.box(x, TOWER[0], TOWER_Z[0] - 0.02, x + 0.04, TOWER[1] + 0.04, TOWER_Z[1] + 0.03, gold)
    m.box(-0.03, TOWER[0], TOWER_Z[1], 0.03, TOWER[1] - 0.12, TOWER_Z[1] + 0.025, steel)
    # The bell's arm and the bell: a gold dome under a cap.
    m.box(-0.36, TOWER[1], TOWER_Z[0] - 0.02, 0.36, TOWER[1] + 0.06, TOWER_Z[1] + 0.03, gold)
    m.box(-0.04, TOWER[1] + 0.06, -0.3, 0.04, BELL_Y + 0.26, -0.22, steel)
    m.box(-0.17, BELL_Y + 0.02, -0.17 - 0.09, 0.17, BELL_Y + 0.16, 0.17 - 0.09, gold)
    m.box(-0.13, BELL_Y + 0.16, -0.13 - 0.09, 0.13, BELL_Y + 0.24, 0.13 - 0.09, gold)
    m.box(-0.2, BELL_Y, -0.2 - 0.09, 0.2, BELL_Y + 0.03, 0.2 - 0.09, gold)
    m.save("hammer_cabinet")


def puck():
    m = Model(16)
    red = m.t("red", tex("hammer_puck", gloss((255, 70, 60), 16, 6)))
    steel = m.t("steel", tex("hammer_chrome", chrome(32)))
    m.box(-0.09, -0.06, -0.04, 0.09, 0.06, 0.08, red)
    m.box(-0.1, -0.02, -0.05, 0.1, 0.02, 0.09, steel)
    m.save("hammer_puck")


def mallet():
    """A big wooden mallet: the handle runs back (-z) from the model's centre, where it is held and turns; the head is
    across it at the end, its striking face downwards."""
    m = Model(16)
    wood = m.t("wood", tex("hammer_wood", gloss(WOOD, 16, 8)))
    head = m.t("head", tex("hammer_head", gloss(RED, 16, 9)))
    band = m.t("band", tex("hammer_chrome", chrome(32)))
    m.box(-0.025, -0.025, -0.62, 0.025, 0.025, 0.05, wood)
    # The head stands across the handle, its ends the striking faces: the bottom one comes down on the pad.
    m.box(-0.13, -0.2, -0.78, 0.13, 0.2, -0.56, head)
    for y in (-0.21, 0.15):
        m.box(-0.14, y, -0.79, 0.14, y + 0.06, -0.55, band)
    m.save("hammer_mallet")


if __name__ == "__main__":
    cabinet()
    puck()
    mallet()
    print("hammer models written")
