"""Builds the prize counter's model in the bundled resource pack: a glass case for the best prizes, a ticket eater
beside it, a pegboard wall with lit shelves, and a marquee with bulbs over it.

Run from the repository root: python3 tools/draw-counter.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in PrizeCounter.java: x to its right, y up, z out of its front. The model
is drawn at 8 pixels a block round (0, 1.5, -0.5) and shown at scale 2.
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

# As in PrizeCounter.java.
DESK_Z = 0.1
SHELF_Z = -1.05
SHELF_Y = (0.75, 1.35, 1.95)
CASE_X1 = 0.75  # the glass case runs from the left end to here; the ticket eater stands right of it
HALF = 1.3
CASE_BOTTOM = 0.55
TOP = 1.0
WALL_Z = -1.25
MARQUEE = (2.75, 3.35)

PURPLE = (104, 46, 168)
NAVY = (26, 20, 56)
GOLD = (255, 200, 60)
PINK = (255, 92, 170)
WHITE = (250, 248, 255)


def desk_front():
    """Navy with a gold band, pink neon stripes and little stars."""
    w, h = 2 * HALF, CASE_BOTTOM
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=NAVY + (255,))
    rnd = random.Random(3)
    for _ in range(40):
        x, y = rnd.uniform(0, pw), rnd.uniform(ph * 0.25, ph * 0.85)
        r = rnd.choice((1, 1, 2))
        d.ellipse([x - r, y - r, x + r, y + r], fill=(GOLD if rnd.random() < 0.5 else WHITE) + (255,))
    d.rectangle([0, 0, pw, ph * 0.12], fill=GOLD + (255,))
    for y in (ph * 0.2, ph * 0.9):
        d.line([(0, y), (pw, y)], fill=PINK + (255,), width=3)
    f = font(int(ph * 0.42))
    text = "PRIZES"
    tw = d.textlength(text, font=f)
    d.text(((pw - tw) / 2, ph * 0.3), text, font=f, fill=GOLD + (255,), stroke_width=2, stroke_fill=(120, 60, 10, 255))
    return img, uv


def velvet():
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(5)
    for y in range(16):
        for x in range(16):
            v = rnd.randint(-10, 10)
            img.putpixel((x, y), (150 + v, 20 + v // 2, 50 + v // 2, 255))
    return img


def glass(size=32):
    """See-through but for a thin bright edge (as on the crane)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(img).rectangle([0, 0, size - 1, size - 1], outline=(225, 240, 255, 255))
    return img


def pegboard():
    img = Image.new("RGBA", (64, 64), (236, 226, 246, 255))
    d = ImageDraw.Draw(img)
    for i in range(8):
        for j in range(8):
            cx, cy = 4 + i * 8, 4 + j * 8
            d.ellipse([cx - 1, cy - 1, cx + 1, cy + 1], fill=(180, 166, 200, 255))
    return img


def marquee():
    w, h = 2.8, MARQUEE[1] - MARQUEE[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rounded_rectangle([0, 0, pw - 1, ph - 1], radius=16, fill=PURPLE + (255,))
    d.rounded_rectangle([10, 10, pw - 11, ph - 11], radius=10, fill=NAVY + (255,), outline=GOLD + (255,), width=3)
    n = 22
    for i in range(n):
        x = 12 + i * (pw - 24) / (n - 1)
        for y in (5, ph - 6):
            d.ellipse([x - 3, y - 3, x + 3, y + 3], fill=(GOLD if i % 2 == 0 else WHITE) + (255,))
    for y in range(14, int(ph) - 14, 14):
        for x in (5, pw - 6):
            d.ellipse([x - 3, y - 3, x + 3, y + 3], fill=GOLD + (255,))
    return img, uv


def eater_front():
    """The ticket eater's face: a red LED window reading TICKETS, a slot with a little arrow, a coin-op look."""
    w, h = 0.5, 1.3
    img, d, (pw, ph), uv = picture(w, h, 256)
    d.rectangle([0, 0, pw, ph], fill=(210, 36, 60, 255))
    d.rectangle([0, 0, pw, ph * 0.04], fill=GOLD + (255,))
    # LED window.
    x0, y0, x1, y1 = pw * 0.12, ph * 0.1, pw * 0.88, ph * 0.24
    d.rectangle([x0, y0, x1, y1], fill=(16, 8, 10, 255), outline=(240, 240, 240, 255), width=2)
    f = font(int((y1 - y0) * 0.5))
    tw = d.textlength("TICKETS", font=f)
    d.text(((pw - tw) / 2, y0 + (y1 - y0) * 0.22), "TICKETS", font=f, fill=(255, 70, 60, 255))
    # The slot, and an arrow into it.
    sy = ph * 0.42
    d.rectangle([pw * 0.2, sy, pw * 0.8, sy + ph * 0.025], fill=(10, 10, 12, 255), outline=(200, 200, 210, 255))
    cx = pw / 2
    d.polygon([(cx - 10, sy - 26), (cx + 10, sy - 26), (cx, sy - 8)], fill=GOLD + (255,))
    # Gold stars low down.
    for k, (sx, syy) in enumerate(((0.3, 0.7), (0.65, 0.8), (0.45, 0.9))):
        r = 8
        pts = []
        for i in range(10):
            a = math.pi / 2 + i * math.pi / 5
            rr = r if i % 2 == 0 else r * 0.45
            pts.append((pw * sx + rr * math.cos(a), ph * syy - rr * math.sin(a)))
        d.polygon(pts, fill=GOLD + (255,))
    return img, uv


def build():
    m = Model(8, 0, 1.5, -0.5, oy=8)
    t = m.t
    navy = t("navy", tex("counter_navy", solid(NAVY, 16, 3)))
    purple = t("purple", tex("counter_purple", gloss(PURPLE, 16, 2)))
    gold = t("gold", tex("counter_gold", gloss(GOLD, 16, 3)))
    img, front_uv = desk_front()
    front = t("front", tex("counter_front", img))
    vel = t("velvet", tex("counter_velvet", velvet()))
    gl = t("glass", tex("counter_glass", glass(), clear=True))
    peg = t("peg", tex("counter_pegboard", pegboard()))
    shelf = t("shelf", tex("counter_shelf", solid(WHITE, 16, 4)))
    light = t("light", tex("counter_light", solid((255, 246, 200), 16, 2)))
    img, mq_uv = marquee()
    mq = t("marquee", tex("counter_marquee", img))
    img, eater_uv = eater_front()
    eater = t("eater", tex("counter_eater", img))
    red = t("red", tex("counter_red", gloss((210, 36, 60), 16, 4)))
    steel = t("steel", tex("counter_chrome", chrome(32)))

    z0, z1 = DESK_Z - 0.275, DESK_Z + 0.275
    # The desk's lower cabinet, with "PRIZES" on its front, and a gold kick strip at the floor.
    m.box(-HALF, 0.05, z0, HALF, CASE_BOTTOM, z1, navy, faces={"south": (front, front_uv)})
    m.box(-HALF - 0.01, 0, z0 - 0.01, HALF + 0.01, 0.05, z1 + 0.01, gold)
    # The glass case on top of it (left of the ticket eater): velvet floor, gold posts and frame, clear panes.
    m.box(-HALF, CASE_BOTTOM, z0, CASE_X1, CASE_BOTTOM + 0.02, z1, gold, faces={"up": vel})
    for x in (-HALF, CASE_X1 - 0.03):
        for z in (z0, z1 - 0.03):
            m.box(x, CASE_BOTTOM, z, x + 0.03, TOP, z + 0.03, gold)
    m.box(-HALF, TOP - 0.03, z0, CASE_X1, TOP, z0 + 0.03, gold)
    m.box(-HALF, TOP - 0.03, z1 - 0.03, CASE_X1, TOP, z1, gold)
    m.box(-HALF, TOP - 0.03, z0, -HALF + 0.03, TOP, z1, gold)
    m.box(CASE_X1 - 0.03, TOP - 0.03, z0, CASE_X1, TOP, z1, gold)
    m.box(-HALF + 0.03, CASE_BOTTOM + 0.02, z1 - 0.012, CASE_X1 - 0.03, TOP - 0.03, z1 - 0.008, gl,
          skip=("up", "down", "east", "west"))
    m.box(-HALF + 0.03, CASE_BOTTOM + 0.02, z0 + 0.008, CASE_X1 - 0.03, TOP - 0.03, z0 + 0.012, gl,
          skip=("up", "down", "east", "west"))
    for x in (-HALF + 0.01, CASE_X1 - 0.02):
        m.box(x, CASE_BOTTOM + 0.02, z0 + 0.03, x + 0.004, TOP - 0.03, z1 - 0.03, gl, skip=("up", "down", "north", "south"))
    m.box(-HALF + 0.03, TOP - 0.012, z0 + 0.03, CASE_X1 - 0.03, TOP - 0.008, z1 - 0.03, gl,
          skip=("north", "south", "east", "west"))
    # The ticket eater: a red cabinet with its LED window and slot, a chrome top.
    ex0, ex1 = CASE_X1 + 0.05, HALF
    m.box(ex0, CASE_BOTTOM, z0 + 0.05, ex1, 1.35, z1 - 0.02, red, faces={"south": (eater, eater_uv)})
    m.box(ex0 - 0.01, 1.35, z0 + 0.04, ex1 + 0.01, 1.39, z1 - 0.01, steel)
    m.box(ex0 + 0.1, 1.39, z0 + 0.15, ex1 - 0.1, 1.45, z1 - 0.12, gold)  # a light on top
    # The back wall: pegboard, purple posts at the sides.
    m.box(-HALF - 0.1, 0, WALL_Z - 0.08, HALF + 0.1, MARQUEE[0], WALL_Z, purple, faces={"south": peg})
    for x in (-HALF - 0.2, HALF + 0.05):
        m.box(x, 0, WALL_Z - 0.1, x + 0.15, MARQUEE[1], WALL_Z + 0.1, purple)
        m.box(x - 0.01, MARQUEE[1], WALL_Z - 0.11, x + 0.16, MARQUEE[1] + 0.06, WALL_Z + 0.11, gold)
    # Shelves: white boards with a gold lip, and a warm light strip under each.
    for y in SHELF_Y:
        m.box(-HALF, y - 0.05, WALL_Z, HALF, y, SHELF_Z + 0.2, shelf)
        m.box(-HALF, y - 0.06, SHELF_Z + 0.2, HALF, y + 0.02, SHELF_Z + 0.22, gold)
        m.box(-HALF + 0.05, y - 0.07, WALL_Z, HALF - 0.05, y - 0.05, WALL_Z + 0.06, light)
    # The marquee over it all.
    m.box(-1.4, MARQUEE[0], WALL_Z - 0.06, 1.4, MARQUEE[1], WALL_Z + 0.04, purple, faces={"south": (mq, mq_uv)})
    m.save("counter_booth")


if __name__ == "__main__":
    build()
    print("counter model written")
