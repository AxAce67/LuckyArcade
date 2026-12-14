"""Builds the air hockey table's models in the bundled resource pack: the table (a body on legs, the playing surface
with its lines and air holes, rails with a goal slot at each end), the puck, and a red and a blue mallet.

Run from the repository root: python3 tools/draw-hockey.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in HockeyMachine.java: x across the table, y up, z along it (the red
player at +z, the blue at -z). The table is drawn at 16 pixels a block round (0, CAB_Y, 0) and shown at scale 1; the
puck and the mallets round the middle of their bottom.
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

# As in Hockey.java and HockeyMachine.java.
HALF_W, HALF_L = 0.55, 1.0
GOAL = 0.22
PUCK, MALLET = 0.065, 0.1
SURFACE = 0.86
RAIL = 0.07
BODY = (0.45, SURFACE)
CAB_Y = 0.5

RED = (232, 44, 56)
BLUE = (40, 110, 240)
NAVY = (18, 24, 60)
CYAN = (70, 220, 255)
WHITE = (240, 246, 252)
BLACK = (12, 12, 18)


def surface_art():
    """The playing surface: pale ice blue, a grid of air holes, a red centre line and circle, a blue line and a goal
    crease at each end (red end at the bottom of the picture, which is +z)."""
    w, h = 2 * HALF_W, 2 * HALF_L
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=(228, 240, 250, 255))
    sx = pw / w

    def p(x, z):
        return ((x + HALF_W) * sx, (z + HALF_L) * sx)

    for i in range(1, 22):
        for j in range(1, 40):
            x, y = i * pw / 22, j * ph / 40
            d.ellipse([x - 1.2, y - 1.2, x + 1.2, y + 1.2], fill=(150, 170, 190, 255))
    cx, cy = p(0, 0)
    d.line([(0, cy), (pw, cy)], fill=RED + (255,), width=5)
    r = 0.18 * sx
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=RED + (255,), width=4)
    for zz, col in ((-0.5, BLUE), (0.5, RED)):
        y = p(0, zz)[1]
        d.line([(0, y), (pw, y)], fill=col + (200,), width=4)
    for zz, col in ((-HALF_L, BLUE), (HALF_L, RED)):
        gx, gy = p(0, zz)
        rr = 0.26 * sx
        d.arc([gx - rr, gy - rr, gx + rr, gy + rr], 180 if zz > 0 else 0, 360 if zz > 0 else 180, fill=col + (255,), width=4)
    return img, uv


def side_art(colour_left, colour_right):
    """The body's long side: navy, neon stripes in the two players' colours, AIR HOCKEY across."""
    w, h = 2 * HALF_L + 2 * RAIL, BODY[1] - BODY[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=NAVY + (255,))
    d.rectangle([0, ph * 0.15, pw / 2, ph * 0.25], fill=colour_left + (255,))
    d.rectangle([pw / 2, ph * 0.15, pw, ph * 0.25], fill=colour_right + (255,))
    f = font(int(ph * 0.45))
    t = "AIR HOCKEY"
    tw = d.textlength(t, font=f)
    d.text(((pw - tw) / 2, ph * 0.33), t, font=f, fill=WHITE + (255,), stroke_width=3, stroke_fill=CYAN + (255,))
    d.rectangle([0, ph * 0.9, pw, ph], fill=CYAN + (255,))
    return img, uv


def end_art(colour):
    w, h = 2 * HALF_W + 2 * RAIL, BODY[1] - BODY[0]
    img, d, (pw, ph), uv = picture(w, h, 256)
    d.rectangle([0, 0, pw, ph], fill=NAVY + (255,))
    # The puck's return slot in the middle.
    d.rounded_rectangle([pw * 0.38, ph * 0.3, pw * 0.62, ph * 0.6], radius=6, fill=BLACK + (255,), outline=colour + (255,), width=3)
    d.rectangle([0, ph * 0.9, pw, ph], fill=colour + (255,))
    return img, uv


def table():
    m = Model(16, 0, CAB_Y, 0, oy=8)
    t = m.t
    navy = t("navy", tex("hockey_navy", gloss(NAVY, 16, 2)))
    steel = t("steel", tex("hockey_chrome", chrome(32)))
    black = t("black", tex("hockey_black", solid(BLACK, 16, 2)))
    red = t("red", tex("hockey_red", gloss(RED, 16, 3)))
    blue = t("blue", tex("hockey_blue", gloss(BLUE, 16, 4)))
    img, top_uv = surface_art()
    top = t("top", tex("hockey_surface", img))
    img, west_uv = side_art(BLUE, RED)
    west = t("west", tex("hockey_side_w", img))
    img, east_uv = side_art(RED, BLUE)
    east = t("east", tex("hockey_side_e", img))
    img, south_uv = end_art(RED)
    south = t("south", tex("hockey_end_red", img))
    img, north_uv = end_art(BLUE)
    north = t("north", tex("hockey_end_blue", img))
    W, L = HALF_W + RAIL, HALF_L + RAIL
    # The body, with the surface on top.
    m.box(-W, BODY[0], -L, W, SURFACE, L, navy,
          faces={"up": (top, [top_uv[0], top_uv[1], top_uv[2], top_uv[3]]), "west": (west, west_uv), "east": (east, east_uv),
                 "south": (south, south_uv), "north": (north, north_uv)})
    # Four legs.
    for x in (-W + 0.04, W - 0.14):
        for z in (-L + 0.04, L - 0.14):
            m.box(x, 0, z, x + 0.1, BODY[0], z + 0.1, steel)
    # Rails: along the sides, and across each end either side of the goal slot, in the end's colour.
    for x in (-W, HALF_W):
        m.box(x, SURFACE, -L, x + RAIL, SURFACE + 0.07, L, steel)
    for z0, z1, col in ((-L, -HALF_L, blue), (HALF_L, L, red)):
        m.box(-HALF_W, SURFACE, z0, -GOAL, SURFACE + 0.07, z1, col)
        m.box(GOAL, SURFACE, z0, HALF_W, SURFACE + 0.07, z1, col)
        # The slot: dark, a little lower.
        m.box(-GOAL, SURFACE - 0.06, z0, GOAL, SURFACE - 0.001, z1, black)
    m.save("hockey_table")


def disc(m, r, y0, y1, key):
    for rot in (None, ("y", 45, (0, 0, 0))):
        m.box(-r, y0, -r, r, y1, r, key, rot=rot)


def puck():
    m = Model(16)
    red = m.t("puck", tex("hockey_puck", gloss((250, 70, 40), 16, 5)))
    disc(m, PUCK, 0, 0.022, red)
    m.save("hockey_puck")


def mallet(name, colour):
    m = Model(16)
    c = m.t("c", tex("hockey_" + name, gloss(colour, 16, 6)))
    w = m.t("w", tex("hockey_white", gloss(WHITE, 16, 7)))
    disc(m, MALLET, 0, 0.035, c)
    disc(m, MALLET * 0.75, 0.035, 0.05, w)
    disc(m, 0.03, 0.05, 0.11, c)
    disc(m, 0.045, 0.11, 0.15, c)
    m.save("hockey_mallet_" + name)


if __name__ == "__main__":
    table()
    puck()
    mallet("red", RED)
    mallet("blue", BLUE)
    print("hockey models written")
