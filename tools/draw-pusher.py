"""Builds the medal pusher's models in the bundled resource pack: the cabinet (a base with the win tray, the table
behind a glass front, side walls, a back wall with the chance lamps' strip, a roof and a marquee), the pusher plate,
the launcher that drops medals, and piles of one to four medals.

Run from the repository root: python3 tools/draw-pusher.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in PusherMachine.java: x to its right, y up, z out of its front. The cabinet
is drawn at 8 pixels a block round (0, CAB_Y, CAB_Z) and shown at scale 2. The plate is drawn at 16 a block round the
middle of its front's bottom edge, the launcher round its spout, a pile round the middle of its bottom.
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

# As in PusherMachine.java.
HALF, BACK, FRONT = 0.78, -1.2, 0.5
FIELD_Y = 0.95
FIELD_HALF = 0.6
WALL = 0.06
EDGE_Z = 0.27  # the table's front edge
PLATE_BACK = -0.85  # the back wall's face; the plate slides out of it
GLASS_Z = 0.48
ROOF = (1.88, 1.96)
MARQUEE = (1.96, 2.4)
LAMP_Y = 1.3
TRAY_Y = 0.42
CAB_Y, CAB_Z = 1.2, -0.35

NAVY = (20, 26, 64)
BLUE = (40, 70, 170)
GOLD = (255, 200, 50)
GOLD_DARK = (190, 130, 20)
PINK = (255, 70, 160)
CYAN = (70, 220, 255)
FELT = (40, 110, 200)
BLACK = (12, 12, 18)


def front_art():
    """The base's front: navy with gold coins raining, the win tray's mouth, a gold strip at the top."""
    w, h = 2 * HALF, FIELD_Y
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=tuple(int(a * (1 - t) + b * t) for a, b in zip(BLUE, NAVY)) + (255,))
    rnd = random.Random(9)
    for _ in range(26):
        x, y, r = rnd.uniform(0, pw), rnd.uniform(ph * 0.1, ph * 0.85), rnd.uniform(7, 15)
        d.ellipse([x - r, y - r * 0.8, x + r, y + r * 0.8], fill=GOLD + (200,), outline=GOLD_DARK + (220,), width=2)
    sx = pw / w

    def py(y):
        return (FIELD_Y - y) * sx

    # The tray's mouth, wide, with a gold frame and WIN over it.
    d.rounded_rectangle([0.25 * sx, py(TRAY_Y + 0.22), (2 * HALF - 0.25) * sx, py(TRAY_Y - 0.02)], radius=14,
                        fill=GOLD + (255,))
    d.rounded_rectangle([0.3 * sx, py(TRAY_Y + 0.17), (2 * HALF - 0.3) * sx, py(TRAY_Y + 0.03)], radius=10,
                        fill=(14, 12, 20, 255))
    d.rectangle([0, 0, pw, py(FIELD_Y - 0.06)], fill=GOLD + (255,))
    d.rectangle([0, ph * 0.94, pw, ph], fill=BLACK + (255,))
    return img, uv


def table_art():
    """The table: blue felt with gold lines across, the side lanes darker (their medals fall in the gutters)."""
    w, h = 2 * FIELD_HALF, EDGE_Z - PLATE_BACK
    img, d, (pw, ph), uv = picture(w, h, 512)
    rnd = random.Random(2)
    d.rectangle([0, 0, pw, ph], fill=FELT + (255,))
    for _ in range(1500):
        x, y = rnd.randrange(pw), rnd.randrange(ph)
        v = rnd.randint(-12, 12)
        d.point((x, y), fill=(FELT[0] + v, FELT[1] + v, FELT[2] + v, 255))
    lane = pw / 6
    for x0 in (0, pw - lane):
        d.rectangle([x0, 0, x0 + lane, ph], fill=(24, 60, 130, 255))
    for k in range(1, 6):
        d.line([(k * lane, 0), (k * lane, ph)], fill=(255, 255, 255, 40), width=2)
    d.rectangle([0, ph - 8, pw, ph], fill=GOLD + (255,))
    return img, uv


def back_art():
    """The back wall over the plate: a night sky, a gold strip with CHANCE where the lamps sit, coins and stars."""
    w, h = 2 * FIELD_HALF, ROOF[0] - FIELD_Y
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(30 + 30 * t), int(20 + 30 * t), int(80 + 60 * t), 255))
    stars(d, (10, 10, pw - 10, ph * 0.3), (255, 255, 255, 200), 14, 5, (3, 6))
    sx = pw / w

    def py(y):
        return (ROOF[0] - y) * sx

    d.rectangle([0, py(LAMP_Y + 0.09), pw, py(LAMP_Y - 0.09)], fill=(30, 20, 10, 255), outline=GOLD + (255,), width=4)
    f = font(int(sx * 0.1))
    t = "CHANCE"
    tw = d.textlength(t, font=f)
    d.text(((pw - tw) / 2, py(LAMP_Y + 0.27)), t, font=f, fill=GOLD + (255,), stroke_width=3, stroke_fill=(120, 40, 10, 255))
    return img, uv


def marquee_art():
    w, h = 2 * HALF, MARQUEE[1] - MARQUEE[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(140 + 60 * t), int(20 + 10 * t), int(90 + 20 * t), 255))
    rnd = random.Random(1)
    for _ in range(14):
        x, y, r = rnd.uniform(0, pw), rnd.uniform(0, ph), rnd.uniform(8, 16)
        d.ellipse([x - r, y - r, x + r, y + r], fill=GOLD + (120,))
    f = font(int(ph * 0.5))
    t = "MEDAL FALL"
    tw = d.textlength(t, font=f)
    x, y = (pw - tw) / 2, ph * 0.2
    for r, a in ((8, 60), (4, 120)):
        d.text((x, y), t, font=f, fill=GOLD + (a,), stroke_width=r, stroke_fill=GOLD + (a,))
    d.text((x, y), t, font=f, fill=(255, 250, 220, 255), stroke_width=3, stroke_fill=GOLD_DARK + (255,))
    d.rectangle([0, 0, pw - 1, ph - 1], outline=(220, 220, 230, 255), width=4)
    return img, uv


def side_art():
    w, h = FRONT - BACK, ROOF[1]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=tuple(int(a * (1 - t) + b * t) for a, b in zip(BLUE, NAVY)) + (255,))
    rnd = random.Random(12)
    for _ in range(14):
        x, y, r = rnd.uniform(0, pw), rnd.uniform(ph * 0.5, ph * 0.95), rnd.uniform(6, 12)
        d.ellipse([x - r, y - r * 0.8, x + r, y + r * 0.8], fill=GOLD + (180,))
    return img, uv


def cabinet():
    m = Model(8, 0, CAB_Y, CAB_Z, oy=8)
    t = m.t
    navy = t("navy", tex("pusher_navy", gloss(NAVY, 16, 2)))
    gold = t("gold", tex("pusher_gold", gloss(GOLD, 16, 3)))
    steel = t("steel", tex("pusher_chrome", chrome(32)))
    black = t("black", tex("pusher_black", solid(BLACK, 16, 2)))
    cyan = t("cyan", tex("pusher_cyan", solid(CYAN, 16, 3)))
    pink = t("pink", tex("pusher_pink", solid(PINK, 16, 3)))
    gl = t("glass", tex("pusher_glass", glass(32), clear=True))
    img, front_uv = front_art()
    front = t("front", tex("pusher_front", img))
    img, table_uv = table_art()
    table = t("table", tex("pusher_table", img))
    img, back_uv = back_art()
    back = t("back", tex("pusher_back", img))
    img, mq_uv = marquee_art()
    mq = t("marquee", tex("pusher_marquee", img))
    img, side_uv = side_art()
    side = t("side", tex("pusher_side", img))

    def sides(y0, y1):
        v0 = (ROOF[1] - y1) / ROOF[1] * side_uv[3]
        v1 = (ROOF[1] - y0) / ROOF[1] * side_uv[3]
        return {"west": (side, [0, v0, side_uv[2], v1]), "east": (side, [side_uv[2], v0, 0, v1])}

    # The base, the table on top of it.
    m.box(-HALF, 0, BACK, HALF, FIELD_Y, FRONT, navy, faces=dict(sides(0, FIELD_Y), south=(front, front_uv)))
    m.box(-FIELD_HALF, FIELD_Y, PLATE_BACK, FIELD_HALF, FIELD_Y + 0.01, EDGE_Z, navy, faces={"up": (table, table_uv)})
    # The gutters either side and the drop beyond the front edge: dark.
    for x0, x1 in ((-HALF + WALL, -FIELD_HALF), (FIELD_HALF, HALF - WALL)):
        m.box(x0, FIELD_Y - 0.1, PLATE_BACK, x1, FIELD_Y + 0.005, GLASS_Z, black)
    m.box(-FIELD_HALF, FIELD_Y - 0.1, EDGE_Z, FIELD_HALF, FIELD_Y + 0.005, GLASS_Z, black)
    m.box(-FIELD_HALF, FIELD_Y - 0.02, EDGE_Z - 0.01, FIELD_HALF, FIELD_Y + 0.015, EDGE_Z + 0.01, gold)
    # The side walls, from the table up to the roof.
    for x in (-HALF, HALF - WALL):
        m.box(x, FIELD_Y, BACK, x + WALL, ROOF[0], FRONT, navy, faces=sides(FIELD_Y, ROOF[0]))
    # The back wall with its picture, and the box behind it the plate comes out of.
    m.box(-HALF + WALL, FIELD_Y, BACK, HALF - WALL, ROOF[0], PLATE_BACK, navy, faces={"south": (back, back_uv)})
    # The launcher's rail, across the back wall.
    m.box(-FIELD_HALF, 1.58, PLATE_BACK, FIELD_HALF, 1.61, PLATE_BACK + 0.04, steel)
    # The glass front, framed; neon up its edges.
    m.box(-HALF + WALL, FIELD_Y + 0.02, GLASS_Z, HALF - WALL, ROOF[0], GLASS_Z + 0.01, gl)
    for x in (-HALF - 0.005, HALF - 0.025):
        m.box(x, FIELD_Y, FRONT, x + 0.03, ROOF[0], FRONT + 0.03, cyan)
    m.box(-HALF, FIELD_Y - 0.03, FRONT, HALF, FIELD_Y + 0.02, FRONT + 0.03, pink)
    # The win tray: a gold scoop sticking out of the base.
    m.box(-0.5, TRAY_Y - 0.04, FRONT, 0.5, TRAY_Y, FRONT + 0.2, gold)
    m.box(-0.5, TRAY_Y, FRONT + 0.18, 0.5, TRAY_Y + 0.08, FRONT + 0.2, gold)
    for x in (-0.5, 0.48):
        m.box(x, TRAY_Y, FRONT, x + 0.02, TRAY_Y + 0.08, FRONT + 0.2, gold)
    # The roof and the marquee.
    m.box(-HALF - 0.02, ROOF[0], BACK, HALF + 0.02, ROOF[1], FRONT + 0.04, steel)
    m.box(-HALF, MARQUEE[0], -0.25, HALF, MARQUEE[1], FRONT, navy, faces={"south": (mq, mq_uv)})
    m.box(-HALF - 0.02, MARQUEE[1], -0.27, HALF + 0.02, MARQUEE[1] + 0.03, FRONT + 0.02, steel)
    m.save("pusher_cabinet")


def plate():
    """The pusher plate: as wide as the table, coming out of the back wall; its front a chrome bumper."""
    m = Model(16)
    navy = m.t("navy", tex("pusher_plate", gloss((60, 70, 120), 16, 6)))
    steel = m.t("steel", tex("pusher_chrome", chrome(32)))
    m.box(-FIELD_HALF + 0.005, 0, -0.5, FIELD_HALF - 0.005, 0.1, -0.02, navy)
    m.box(-FIELD_HALF + 0.005, 0, -0.02, FIELD_HALF - 0.005, 0.1, 0, steel)
    m.save("pusher_plate")


def launcher():
    """The launcher: a chrome funnel with a gold spout, riding the rail; the spout's tip at the centre."""
    m = Model(16)
    steel = m.t("steel", tex("pusher_chrome", chrome(32)))
    gold = m.t("gold", tex("pusher_gold", gloss(GOLD, 16, 3)))
    m.box(-0.08, 0.08, -0.12, 0.08, 0.2, 0.02, steel)
    m.box(-0.04, 0, -0.06, 0.04, 0.08, 0.02, gold)
    m.save("pusher_launcher")


def coin_tex():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], fill=GOLD + (255,))
    d.rectangle([2, 2, 13, 13], outline=GOLD_DARK + (255,))
    d.rectangle([6, 5, 9, 10], fill=(255, 240, 160, 255))
    return img


def pile(n):
    """{n} medals lying in a little heap, round the middle of its bottom; each a gold disc (a box and the same box
    turned 45 degrees)."""
    m = Model(16)
    coin = m.t("coin", tex("pusher_coin", coin_tex()))
    edge = m.t("edge", tex("pusher_edge", solid(GOLD_DARK, 16, 4)))
    spots = [(0, 0, 0), (0.035, 0.022, -0.03), (-0.03, 0.044, 0.025), (0.01, 0.066, 0.01)]
    r = 0.065
    for k in range(n):
        x, y, z = spots[k]
        for rot in (None, ("y", 45, (x, y, z))):
            m.box(x - r, y, z - r, x + r, y + 0.02, z + r, edge, faces={"up": coin, "down": coin}, rot=rot)
    m.save("pusher_pile_%d" % n)


if __name__ == "__main__":
    cabinet()
    plate()
    launcher()
    for n in range(1, 5):
        pile(n)
    print("pusher models written")
