"""Builds the whack-a-mole models in the bundled resource pack: the cabinet, the moles (plain, golden, and hit), and
the hammer.

Run from the repository root: python3 tools/draw-mole.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in MoleMachine.java: x to its right, y up, z out of its front. The cabinet
is drawn at 16 pixels a block round (0, 1, CAB_Z) and shown at scale 1. A mole is drawn round its bottom centre, the
hammer round the end of its handle (where it turns).
"""
import importlib.util
import math
import os
import random
from PIL import Image, ImageDraw

spec = importlib.util.spec_from_file_location("crane", os.path.join(os.path.dirname(__file__), "draw-crane.py"))
crane = importlib.util.module_from_spec(spec)
spec.loader.exec_module(crane)
Model, tex, picture, gloss, solid, stars, font, chrome = (crane.Model, crane.tex, crane.picture, crane.gloss, crane.solid,
                                                          crane.stars, crane.font, crane.chrome)

# As in MoleMachine.java.
TOP = 0.9
GAP = 0.46
MID_Z = -0.25
MOLE = 0.28
HOLE = 0.3
HALF, BACK, FRONT = 0.9, -0.95, 0.35
BOARD_TOP = 2.0
CAB_Z = -0.3

RED = (214, 48, 52)
RED_DARK = (150, 28, 34)
YELLOW = (255, 204, 60)
GRASS = (104, 178, 70)
BROWN = (128, 82, 50)
BROWN_LIGHT = (176, 124, 82)
PINK = (244, 140, 160)
DARK = (24, 20, 18)


def holes():
    for i in range(9):
        yield (i % 3 - 1) * GAP, MID_Z + (i // 3 - 1) * GAP * 0.85


def top_art():
    """The top: grass with nine round holes cut out (see-through), each with a dirt ring."""
    w, d_ = 2 * HALF - 0.1, FRONT - 0.02 - (BACK + 0.08)
    img, d, (pw, ph), uv = picture(w, d_, 512)
    rnd = random.Random(3)
    d.rectangle([0, 0, pw, ph], fill=GRASS + (255,))
    for _ in range(2500):  # blades of grass
        x, y = rnd.randrange(pw), rnd.randrange(ph)
        v = rnd.randint(-28, 22)
        d.line([(x, y), (x + rnd.randint(-1, 1), y - rnd.randint(2, 5))], fill=(104 + v, 178 + v, 70 + v // 2, 255))
    sx, sz = pw / w, ph / d_
    for hx, hz in holes():
        cx, cy = (hx + w / 2) * sx, (hz - (BACK + 0.08)) * sz
        r = HOLE / 2 * sx
        d.ellipse([cx - r - 10, cy - r - 10, cx + r + 10, cy + r + 10], fill=(118, 78, 46, 255))
        d.ellipse([cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4], fill=(84, 54, 32, 255))
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(0, 0, 0, 0))
    return img, uv


def front_art():
    """The front: red with yellow stars and a yellow band, "WHACK!" on it."""
    w, h = 2 * HALF, TOP - 0.05
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(ph):
        k = 1.1 - 0.3 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    stars(d, (12, 12, pw - 12, ph - 12), YELLOW + (255,), 14, 6, (5, 10))
    band = (int(ph * 0.3), int(ph * 0.62))
    d.rectangle([0, band[0], pw, band[1]], fill=YELLOW + (255,))
    d.rectangle([0, band[0], pw, band[0] + 4], fill=RED_DARK + (255,))
    d.rectangle([0, band[1] - 4, pw, band[1]], fill=RED_DARK + (255,))
    f = font(int((band[1] - band[0]) * 0.75))
    t = "WHACK!"
    tw = d.textlength(t, font=f)
    d.text(((pw - tw) / 2, band[0] + (band[1] - band[0]) * 0.08), t, font=f, fill=RED + (255,),
           stroke_width=3, stroke_fill=(255, 255, 255, 255))
    d.rectangle([0, ph - 10, pw, ph], fill=DARK + (255,))
    return img, uv


def side_art():
    w, h = FRONT - BACK, TOP - 0.05
    img, d, (pw, ph), uv = picture(w, h, 256)
    for y in range(ph):
        k = 1.1 - 0.3 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    stars(d, (8, 8, pw - 8, ph - 8), YELLOW + (255,), 6, 8, (4, 8))
    d.rectangle([0, ph - 6, pw, ph], fill=DARK + (255,))
    return img, uv


def board_art():
    """The backboard: sky, clouds and green hills, with a dark panel in the middle for the score (a text display)."""
    w, h = 2 * HALF, BOARD_TOP - TOP
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(ph):
        t = y / ph
        c = tuple(int(a * (1 - t) + b * t) for a, b in zip((96, 170, 255), (190, 230, 255)))
        d.line([(0, y), (pw, y)], fill=c + (255,))
    rnd = random.Random(5)
    for _ in range(4):
        cx, cy = rnd.uniform(40, pw - 40), rnd.uniform(20, ph * 0.3)
        for dx, r in ((-18, 14), (0, 20), (20, 15)):
            d.ellipse([cx + dx - r, cy - r, cx + dx + r, cy + r], fill=(255, 255, 255, 255))
    d.ellipse([pw - 70, 12, pw - 22, 60], fill=(255, 220, 80, 255))
    for i, (cx, r, col) in enumerate(((pw * 0.2, pw * 0.35, (88, 170, 70)), (pw * 0.75, pw * 0.4, (70, 150, 60)))):
        d.ellipse([cx - r, ph * 0.72, cx + r, ph * 0.72 + 2 * r], fill=col + (255,))
    d.rectangle([0, ph * 0.88, pw, ph], fill=(70, 150, 60, 255))
    d.rounded_rectangle([pw * 0.1, ph * 0.1, pw * 0.9, ph * 0.8], radius=18, fill=(30, 26, 40, 255),
                        outline=YELLOW + (255,), width=5)
    return img, uv


def cabinet():
    m = Model(16, 0, 1.0, CAB_Z, oy=8)
    t = m.t
    body = t("body", tex("mole_body", gloss(RED, 32, 3)))
    yellow = t("yellow", tex("mole_yellow", gloss(YELLOW, 32, 4)))
    dark = t("dark", tex("mole_dark", solid(DARK, 16, 2)))
    hole = t("hole", tex("mole_hole", solid((14, 10, 8), 16, 2)))
    img, front_uv = front_art()
    front = t("front", tex("mole_front", img))
    img, side_uv = side_art()
    side = t("side", tex("mole_side", img))
    img, top_uv = top_art()
    top = t("top", tex("mole_top", img, clear=True))
    img, board_uv = board_art()
    board = t("board", tex("mole_board", img))
    # The body under the top, a dark kick plate.
    # (No top face: it would cover the wells under the holes.)
    m.box(-HALF, 0.05, BACK, HALF, TOP - 0.05, FRONT, body,
          faces={"south": (front, front_uv), "east": (side, side_uv), "west": (side, side_uv)}, skip=("up",))
    m.box(-HALF + 0.02, 0, BACK + 0.02, HALF - 0.02, 0.05, FRONT - 0.02, dark)
    # The top: grass with the holes cut out, a yellow rim round it.
    m.box(-HALF + 0.05, TOP - 0.05, BACK + 0.08, HALF - 0.05, TOP, FRONT - 0.02, body,
          faces={"up": (top, top_uv)}, skip=("down",))
    m.box(-HALF, TOP - 0.05, FRONT - 0.04, HALF, TOP + 0.04, FRONT + 0.02, yellow)
    for x in (-HALF, HALF - 0.06):
        m.box(x, TOP - 0.05, BACK, x + 0.06, TOP + 0.04, FRONT - 0.04, yellow)
    # Under each hole, a dark well for the mole to hide in: four walls seen from inside, and a floor. The walls go
    # right up to the top's surface, or the cabinet's inside shows (and the ground through it) between them and it.
    r = HOLE / 2
    for hx, hz in holes():
        y0 = TOP - 0.5
        m.box(hx - r, y0, hz - r, hx + r, y0 + 0.01, hz + r, hole)
        m.box(hx - r, y0, hz - r, hx - r + 0.005, TOP - 0.002, hz + r, hole)
        m.box(hx + r - 0.005, y0, hz - r, hx + r, TOP - 0.002, hz + r, hole)
        m.box(hx - r, y0, hz - r, hx + r, TOP - 0.002, hz - r + 0.005, hole)
        m.box(hx - r, y0, hz + r - 0.005, hx + r, TOP - 0.002, hz + r, hole)
    # The backboard, on two posts, with a yellow frame.
    m.box(-HALF, TOP - 0.05, BACK, HALF, BOARD_TOP, BACK + 0.08, body, faces={"south": (board, board_uv)})
    m.box(-HALF - 0.02, BOARD_TOP, BACK - 0.01, HALF + 0.02, BOARD_TOP + 0.06, BACK + 0.09, yellow)
    m.save("mole_cabinet")


def face(kind):
    """The mole's face, drawn on its front: eyes (or crosses when hit), a pink nose, whiskers, buck teeth."""
    s = 64
    img = Image.new("RGBA", (s, s), BROWN + (255,))
    d = ImageDraw.Draw(img)
    d.ellipse([12, 30, 52, 62], fill=BROWN_LIGHT + (255,))  # muzzle
    if kind == "hit":
        for cx in (20, 44):
            d.line([(cx - 6, 14), (cx + 6, 26)], fill=DARK + (255,), width=4)
            d.line([(cx - 6, 26), (cx + 6, 14)], fill=DARK + (255,), width=4)
    else:
        for cx in (20, 44):
            d.ellipse([cx - 6, 12, cx + 6, 28], fill=DARK + (255,))
            d.ellipse([cx - 3, 14, cx + 1, 19], fill=(255, 255, 255, 255))
    d.ellipse([25, 30, 39, 42], fill=PINK + (255,))
    d.rectangle([28, 48, 31, 56], fill=(255, 255, 255, 255))
    d.rectangle([33, 48, 36, 56], fill=(255, 255, 255, 255))
    for y, dy in ((38, -3), (44, 0)):
        d.line([(4, y + dy), (18, y)], fill=DARK + (255,), width=1)
        d.line([(46, y), (60, y + dy)], fill=DARK + (255,), width=1)
    return img


def mole(name, kind, gold):
    """A round-topped mole, its bottom centre at the model's centre; the face towards the front (+z)."""
    m = Model(16)
    fur_colour = (220, 170, 40) if gold else BROWN
    fur = m.t("fur", tex(name + "_fur", gloss(fur_colour, 16, 9)))
    f = face(kind)
    if gold:
        f = Image.blend(f.convert("RGB"), Image.new("RGB", f.size, (240, 190, 40)), 0.35).convert("RGBA")
    front = m.t("face", tex(name + "_face", f))
    w = MOLE / 2
    m.box(-w, 0, -w, w, MOLE * 0.8, w, fur, faces={"south": front})
    m.box(-w + 0.03, MOLE * 0.8, -w + 0.03, w - 0.03, MOLE, w - 0.03, fur)  # rounded top
    for x in (-w + 0.02, w - 0.08):  # little paws on the rim
        m.box(x, MOLE * 0.25, w, x + 0.06, MOLE * 0.35, w + 0.04, m.t("paw", tex("mole_paw", solid(PINK, 16, 3))))
    if gold:  # a crown
        crown = m.t("crown", tex("mole_crown", gloss((255, 214, 60), 16, 2)))
        m.box(-0.07, MOLE, -0.07, 0.07, MOLE + 0.04, 0.07, crown)
        for x in (-0.07, -0.015, 0.04):
            m.box(x, MOLE + 0.04, -0.01, x + 0.03, MOLE + 0.08, 0.02, crown)
    m.save(name)


def hammer():
    """A squeaky toy hammer: the handle runs back (-z) from the model's centre, where it is held and turns; the head
    is across it at the end, red with yellow faces."""
    m = Model(16)
    handle = m.t("handle", tex("mole_handle", gloss((250, 220, 120), 16, 4)))
    red = m.t("red", tex("mole_hammer", gloss(RED, 16, 5)))
    yellow = m.t("yellow", tex("mole_yellow", gloss(YELLOW, 32, 4)))
    m.box(-0.02, -0.02, -0.34, 0.02, 0.02, 0, handle)
    # The head stands upright across the end of the handle; its bottom (yellow) is what hits.
    m.box(-0.065, -0.1, -0.425, 0.065, 0.1, -0.295, red, faces={"up": yellow, "down": yellow})
    m.save("mole_hammer")


if __name__ == "__main__":
    cabinet()
    mole("mole", "normal", False)
    mole("mole_hit", "hit", False)
    mole("mole_gold", "normal", True)
    mole("mole_gold_hit", "hit", True)
    hammer()
    print("mole models written")
