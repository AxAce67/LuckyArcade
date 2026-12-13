"""Builds the shooting gallery's models in the bundled resource pack: the booth, the counter's cork guns, the targets
(duck, bullseye, star, gold star) and the cork.

Run from the repository root: python3 tools/draw-shooting.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in ShootingGallery.java: x to its right, y up, z out of its front. The
booth is drawn at 8 pixels a block round (0, 1.5, BOOTH_Z) and shown at scale 2. A target is drawn one block high
with its hinge (the bottom middle of the plate) at the centre, shown at its row's size; it lies back when hit.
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

# As in ShootingGallery.java.
COUNTER_Z = 0.35
COUNTER_TOP = 1.0
LANE_Z = -1.7
ROW_Y = (1.1, 1.75, 2.35)
ROW_SIZE = (0.54, 0.45, 0.33)
STICK = 0.12
FLOOR = 0.55
HALF = 1.6
BACK = -2.75
FRONT = 0.1
ROOF = 2.85
BOOTH_Z = -1.2

RED = (206, 40, 46)
WHITE = (248, 244, 236)
WOOD = (150, 98, 58)
WOOD_DARK = (96, 60, 36)
YELLOW = (255, 206, 64)
DARK = (28, 22, 24)


def planks(w, h, seed, colour=WOOD):
    img, d, (pw, ph), uv = picture(w, h, 256)
    rnd = random.Random(seed)
    rows = max(2, int(h / 0.25))
    for i in range(rows):
        y0, y1 = i * ph / rows, (i + 1) * ph / rows
        v = rnd.randint(-14, 14)
        d.rectangle([0, y0, pw, y1], fill=tuple(max(0, min(255, c + v)) for c in colour) + (255,))
        d.line([(0, y1 - 1), (pw, y1 - 1)], fill=tuple(int(c * 0.6) for c in colour) + (255,), width=2)
        for _ in range(int(pw / 30)):
            x = rnd.uniform(0, pw)
            d.line([(x, y0 + 2), (x + rnd.uniform(10, 40), y0 + 2)], fill=tuple(int(c * 0.85) for c in colour) + (255,))
    return img, uv


def curtain():
    """The back wall: a deep red curtain in folds, a string of bulbs along the top, a dark panel for the score."""
    w, h = 2 * HALF, ROOF
    img, d, (pw, ph), uv = picture(w, h, 512)
    for x in range(pw):
        k = 0.7 + 0.3 * (0.5 + 0.5 * math.cos(x / pw * 2 * math.pi * 9))
        d.line([(x, 0), (x, ph)], fill=(int(150 * k), int(20 * k), int(36 * k), 255))
    # Bulbs on a wire.
    n = 16
    for i in range(n):
        x = 10 + i * (pw - 20) / (n - 1)
        y = 14 + 6 * math.sin(i / (n - 1) * math.pi)
        d.ellipse([x - 4, y - 4, x + 4, y + 4], fill=(YELLOW if i % 2 == 0 else WHITE) + (255,))
    d.line([(10, 10), (pw - 10, 10)], fill=DARK + (255,), width=1)
    return img, uv


def stripes_vertical(w, h, n, a, b):
    img, d, (pw, ph), uv = picture(w, h, 256)
    for i in range(n):
        d.rectangle([i * pw / n, 0, (i + 1) * pw / n, ph], fill=(a if i % 2 == 0 else b) + (255,))
    return img, uv


def candy():
    """A post wrapped in red and white."""
    img = Image.new("RGBA", (32, 32), WHITE + (255,))
    d = ImageDraw.Draw(img)
    for k in range(-32, 64, 12):
        d.polygon([(0, k), (32, k - 16), (32, k - 10), (0, k + 6)], fill=RED + (255,))
    return img


def valance():
    """The front edge of the awning: red and white stripes ending in scallops (cut out below)."""
    w, h = 2 * HALF + 0.2, 0.28
    img, d, (pw, ph), uv = picture(w, h, 512)
    n = 12
    sw = pw / n
    for i in range(n):
        col = (RED if i % 2 == 0 else WHITE) + (255,)
        d.rectangle([i * sw, 0, (i + 1) * sw, ph * 0.55], fill=col)
        d.ellipse([i * sw, ph * 0.1, (i + 1) * sw, ph * 0.98], fill=col)
    return img, uv


def sign_art():
    w, h = 2.4, 0.5
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rounded_rectangle([0, 0, pw - 1, ph - 1], radius=14, fill=RED + (255,))
    d.rounded_rectangle([8, 8, pw - 9, ph - 9], radius=10, fill=(40, 16, 24, 255), outline=YELLOW + (255,), width=3)
    n = 20
    for i in range(n):
        x = 14 + i * (pw - 28) / (n - 1)
        for y in (4, ph - 5):
            d.ellipse([x - 3, y - 3, x + 3, y + 3], fill=(YELLOW if i % 2 == 0 else WHITE) + (255,))
    return img, uv


def board_art():
    w, h = 1.9, 0.4
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rounded_rectangle([0, 0, pw - 1, ph - 1], radius=12, fill=(30, 14, 20, 255), outline=YELLOW + (255,), width=4)
    return img, uv


def counter_front():
    w, h = 2 * HALF, COUNTER_TOP
    img, d, (pw, ph), uv = picture(w, h, 512)
    n = 8
    for i in range(n):
        d.rectangle([i * pw / n, 0, (i + 1) * pw / n, ph], fill=(RED if i % 2 == 0 else WHITE) + (255,))
    d.rectangle([0, 0, pw, ph * 0.1], fill=WOOD_DARK + (255,))
    d.rectangle([0, ph * 0.93, pw, ph], fill=DARK + (255,))
    # A round target badge in the middle.
    cx, cy, r = pw / 2, ph * 0.5, ph * 0.28
    for k, col in enumerate((RED, WHITE, RED, WHITE, RED)):
        rr = r * (1 - k * 0.18)
        d.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], fill=col + (255,), outline=WOOD_DARK + (255,) if k == 0 else None,
                  width=3 if k == 0 else 1)
    return img, uv


def booth():
    m = Model(8, 0, 1.5, BOOTH_Z, oy=8)
    t = m.t
    wood = t("wood", tex("shooting_wood", planks(1, 1, 1)[0]))
    dark = t("dark", tex("shooting_dark", solid(DARK, 16, 2)))
    steel = t("steel", tex("shooting_chrome", chrome(32)))
    img, back_uv = curtain()
    back = t("back", tex("shooting_curtain", img))
    img, side_uv = planks(-BACK + FRONT, ROOF, 2)
    side = t("side", tex("shooting_side", img))
    img, floor_uv = planks(2 * HALF, -BACK + FRONT, 3, WOOD_DARK)
    floor = t("floor", tex("shooting_floor", img))
    img, roof_uv = stripes_vertical(2 * HALF + 0.2, -BACK + 0.55, 12, RED, WHITE)
    roof = t("roof", tex("shooting_roof", img))
    img, val_uv = valance()
    val = t("valance", tex("shooting_valance", img))
    post = t("post", tex("shooting_post", candy()))
    img, sign_uv = sign_art()
    sign = t("sign", tex("shooting_sign", img))
    img, counter_uv = counter_front()
    cfront = t("counter", tex("shooting_counter", img))
    img, top_uv = planks(2 * HALF, 0.4, 4, (196, 140, 86))
    ctop = t("ctop", tex("shooting_counter_top", img))

    # Floor of the booth (the targets stand over it), back wall, side walls.
    m.box(-HALF + 0.05, 0, BACK + 0.1, HALF - 0.05, FLOOR, FRONT, wood, faces={"up": (floor, floor_uv)})
    m.box(-HALF, 0, BACK, HALF, ROOF, BACK + 0.1, wood, faces={"south": (back, back_uv)})
    for x in (-HALF - 0.05, HALF - 0.05):
        m.box(x, 0, BACK, x + 0.1, ROOF, FRONT, wood, faces={"east": (side, side_uv), "west": (side, side_uv)})
    # Candy-striped posts at the front corners.
    for x in (-HALF - 0.08, HALF - 0.08):
        m.box(x, 0, FRONT, x + 0.16, ROOF + 0.05, FRONT + 0.16, post)
    # The awning: a striped roof reaching out over the counter, its scalloped edge, and the sign over it.
    # (The scalloped edge stands just in front of the roof's edge and covers it, so the two don't flicker.)
    m.box(-HALF - 0.1, ROOF, BACK - 0.05, HALF + 0.1, ROOF + 0.05, COUNTER_Z + 0.2, roof,
          faces={"up": (roof, roof_uv), "down": (roof, roof_uv)}, skip=("south",))
    m.box(-HALF - 0.1, ROOF - 0.28, COUNTER_Z + 0.2, HALF + 0.1, ROOF + 0.05, COUNTER_Z + 0.21, val,
          faces={"south": (val, val_uv), "north": (val, val_uv)}, skip=("up", "down", "east", "west"))
    # A board hanging under it on two chains, for the price and the score (the text is a display in front).
    img, board_uv = board_art()
    board = t("board", tex("shooting_board", img))
    m.box(-0.95, 2.12, COUNTER_Z + 0.13, 0.95, 2.52, COUNTER_Z + 0.15, dark, faces={"south": (board, board_uv)})
    for x in (-0.7, 0.7):
        m.box(x - 0.01, 2.52, COUNTER_Z + 0.135, x + 0.01, ROOF - 0.2, COUNTER_Z + 0.145, steel)
    m.box(-1.2, ROOF + 0.05, COUNTER_Z + 0.05, 1.2, ROOF + 0.55, COUNTER_Z + 0.15, dark, faces={"south": (sign, sign_uv)})
    # A shelf with a rail under each row of targets.
    for y, s in zip(ROW_Y, ROW_SIZE):
        top = y - s / 2 - STICK
        m.box(-HALF + 0.05, top - 0.05, LANE_Z - 0.1, HALF - 0.05, top, LANE_Z + 0.12, wood)
        m.box(-HALF + 0.05, top, LANE_Z - 0.02, HALF - 0.05, top + 0.02, LANE_Z + 0.02, steel)
    # Along each side wall: two shelves of plush bears (in front of and behind the targets' lane), and a string
    # of bulbs under the roof.
    shelf = t("shelf", tex("shooting_shelf", planks(1, 1, 9, (196, 140, 86))[0]))
    bulb_y = t("bulb_y", tex("shooting_bulb_yellow", solid(YELLOW, 16, 4)))
    bulb_w = t("bulb_w", tex("shooting_bulb_white", solid((255, 250, 235), 16, 4)))
    furs = [t("fur%d" % i, tex("shooting_fur_%d" % i, solid(c, 16, 10, i))) for i, c in
            enumerate(((240, 150, 180), (130, 180, 240), (250, 214, 90), (170, 120, 80)))]
    snout = t("snout", tex("shooting_snout", solid((250, 236, 210), 16, 4)))
    for side in (-1, 1):
        wall = side * (HALF - 0.05)
        inner = wall - side * 0.18
        for z0, z1 in ((-0.1 - 1.2, -0.1), (BACK + 0.15, BACK + 0.75)):
            for y in (1.45, 2.1):
                x0, x1 = sorted((wall, inner))
                m.box(x0, y - 0.03, z0, x1, y, z1, shelf)
                n = max(1, int((z1 - z0) / 0.3))
                for k in range(n):
                    bz = z0 + (k + 0.5) * (z1 - z0) / n
                    bx = (wall + inner) / 2
                    fur = furs[(k + int(y * 10) + (side > 0)) % len(furs)]
                    m.box(bx - 0.06, y, bz - 0.07, bx + 0.06, y + 0.13, bz + 0.07, fur)  # body
                    m.box(bx - 0.05, y + 0.13, bz - 0.05, bx + 0.05, y + 0.23, bz + 0.05, fur)  # head
                    for e in (-0.035, 0.035):
                        m.box(bx - 0.015, y + 0.22, bz + e - 0.015, bx + 0.015, y + 0.26, bz + e + 0.015, fur)  # ears
                    # The snout towards the middle of the booth.
                    sx = bx - side * 0.05
                    m.box(min(sx, sx - side * 0.025), y + 0.15, bz - 0.02, max(sx, sx - side * 0.025), y + 0.19, bz + 0.02, snout)
        x0, x1 = sorted((wall, wall - side * 0.04))
        for k in range(10):
            z = BACK + 0.25 + k * (FRONT - BACK - 0.3) / 9
            m.box(x0, ROOF - 0.12, z - 0.025, x1, ROOF - 0.07, z + 0.025, bulb_y if k % 2 == 0 else bulb_w)
    # The counter.
    m.box(-HALF, 0, COUNTER_Z - 0.2, HALF, COUNTER_TOP - 0.06, COUNTER_Z + 0.2, wood,
          faces={"south": (cfront, counter_uv)})
    m.box(-HALF - 0.03, COUNTER_TOP - 0.06, COUNTER_Z - 0.23, HALF + 0.03, COUNTER_TOP, COUNTER_Z + 0.23, ctop,
          faces={"up": (ctop, top_uv)})
    m.save("shooting_booth")


def grain(base, seed):
    """Varnished wood: long dark lines of grain on a warm base, lighter towards the top."""
    img = Image.new("RGBA", (32, 32))
    rnd = random.Random(seed)
    for y in range(32):
        light = 1.12 - y / 31 * 0.25
        for x in range(32):
            img.putpixel((x, y), tuple(max(0, min(255, int(c * light) + rnd.randint(-4, 4))) for c in base) + (255,))
    d = ImageDraw.Draw(img)
    for _ in range(9):
        y = rnd.randint(0, 31)
        d.line([(0, y), (31, y + rnd.randint(-2, 2))], fill=tuple(int(c * 0.72) for c in base) + (255,))
    return img


def gun():
    """A cork gun lying on the counter, its muzzle pointing back (-z): a varnished stock with a shaped butt, a blued
    barrel with brass bands, a trigger in its guard, a sight, and a cork pushed in the muzzle."""
    m = Model(16)
    wood = m.t("wood", tex("shooting_gun_wood", grain((168, 96, 48), 7)))
    steel = m.t("steel", tex("shooting_gun_steel", gloss((52, 56, 70), 16, 4)))
    brass = m.t("brass", tex("shooting_gun_brass", gloss((214, 170, 70), 16, 8)))
    corkt = m.t("cork", tex("shooting_cork", gloss((214, 170, 110), 16, 5)))
    dark = m.t("dark", tex("shooting_gun_dark", solid((30, 24, 20), 16, 2)))
    # The stock: butt (dropping a little), its plate, the narrow wrist, and the forend under the barrel.
    m.box(-0.035, -0.07, 0.19, 0.035, 0.045, 0.32, wood)
    m.box(-0.036, -0.071, 0.32, 0.036, 0.046, 0.33, dark)
    m.box(-0.026, -0.035, 0.08, 0.026, 0.04, 0.19, wood)
    m.box(-0.028, -0.02, -0.24, 0.028, 0.03, -0.03, wood)
    # The action, and the barrel with its bands, muzzle ring, sight and the cork.
    m.box(-0.031, -0.02, -0.04, 0.031, 0.055, 0.085, steel)
    m.box(-0.018, 0.03, -0.37, 0.018, 0.064, -0.04, steel)
    for z in (-0.2, -0.3):
        m.box(-0.022, 0.026, z, 0.022, 0.068, z + 0.014, brass)
    m.box(-0.023, 0.025, -0.385, 0.023, 0.069, -0.367, brass)
    m.box(-0.004, 0.064, -0.36, 0.004, 0.08, -0.35, brass)
    m.box(-0.006, 0.055, 0.05, 0.006, 0.07, 0.07, steel)  # the rear sight
    m.box(-0.012, 0.035, -0.4, 0.012, 0.059, -0.385, corkt)
    # The trigger guard (a loop under the action) and the trigger in it.
    m.box(-0.008, -0.06, 0.0, 0.008, -0.05, 0.09, brass)
    m.box(-0.008, -0.06, -0.005, 0.008, -0.02, 0.005, brass)
    m.box(-0.004, -0.045, 0.035, 0.004, -0.02, 0.045, steel)
    m.save("shooting_gun")


def cork():
    m = Model(16)
    c = m.t("cork", "luckyarcade:item/shooting_cork")
    m.box(-0.025, -0.025, -0.035, 0.025, 0.025, 0.035, c)
    m.save("shooting_cork")


def plate_texture(kind):
    """A target's face on a 64 square, see-through round its shape."""
    s = 64
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if kind == "duck":
        y = (250, 214, 60, 255)
        d.ellipse([6, 26, 50, 62], fill=y)  # body
        d.ellipse([30, 6, 56, 32], fill=y)  # head
        d.polygon([(54, 16), (63, 20), (54, 24)], fill=(255, 140, 30, 255))  # beak
        d.ellipse([44, 12, 49, 17], fill=DARK + (255,))
        d.polygon([(6, 34), (0, 24), (14, 32)], fill=y)  # tail
        for k, col in enumerate((RED, WHITE, RED)):
            r = 11 - k * 4
            d.ellipse([24 - r, 44 - r, 24 + r, 44 + r], fill=col + (255,))
    elif kind == "ring":
        for k, col in enumerate((WHITE, RED, WHITE, RED, WHITE, RED)):
            r = 31 - k * 5
            d.ellipse([32 - r, 32 - r, 32 + r, 32 + r], fill=col + (255,))
        d.ellipse([0, 0, 63, 63], outline=WOOD_DARK + (255,), width=2)
    else:
        col = {"star": (70, 140, 240), "gold": (255, 200, 40)}[kind]
        pts = []
        for i in range(10):
            a = math.pi / 2 + i * math.pi / 5
            r = 31 if i % 2 == 0 else 13
            pts.append((32 + r * math.cos(a), 34 - r * math.sin(a)))
        d.polygon(pts, fill=col + (255,), outline=(255, 255, 255, 255))
        light = tuple(min(255, c + 70) for c in col)
        d.ellipse([26, 24, 36, 34], fill=light + (255,))
    return img


def target(name, kind, wide=1.0):
    """A flat target plate one block high, its hinge (bottom middle) at the centre. The stick under it is a block."""
    m = Model(16)
    face = m.t("face", tex("shooting_" + kind, plate_texture(kind), clear=True))
    w = 0.5 * wide
    m.box(-w, 0, -0.03, w, 1, 0.03, face, faces={"north": face, "south": face},
          skip=("up", "down", "east", "west"))
    m.save(name)


if __name__ == "__main__":
    booth()
    gun()
    cork()
    target("shooting_duck", "duck", 1.0)
    target("shooting_ring", "ring")
    target("shooting_star", "star")
    target("shooting_gold", "gold")
    print("shooting models written")
