"""Builds the medal pusher's models in the bundled resource pack: the cabinet (a base with the win tray, the table
behind a glass front, side walls, a back wall with the slot's screen, a roof and a marquee), the pusher plate,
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
ROOF = (1.74, 1.82)
MARQUEE = (1.82, 2.26)
# On the back wall, bottom to top: the launcher's rail, then the slot's screen.
RAIL_Y = 1.33
# The pocket slides on its own rail, under the launcher (as in PusherMachine.java).
POCKET_Y = 1.1
POCKET_Z = -0.72
# The screen: a line of text along its top, three reel windows under it, and the CHANCE lamps (spins waiting) in a
# column either side (as in PusherMachine.java).
SCREEN = (1.40, 1.71)
INFO = (1.655, 1.70)
REEL_X, REEL_W, REEL_Y = (-0.21, 0, 0.21), 0.09, (1.425, 1.645)
LAMP_X, LAMP_Y, LAMP_R = 0.45, (1.46, 1.515, 1.57), 0.018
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
    f = font(int(sx * 0.09))
    d.text((pw / 2, py(TRAY_Y + 0.3)), "WIN", font=f, fill=GOLD + (255,), anchor="mm", stroke_width=3,
           stroke_fill=GOLD_DARK + (255,))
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
    """The back wall over the plate: a night sky with stars and, at the top, the slot's screen: dark glass in a chrome
    frame, an info band along its top, three cream reel windows in a gold frame, and three lamp sockets down either
    side under the word CHANCE."""
    w, h = 2 * (HALF - WALL), ROOF[0] - FIELD_Y
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(30 + 30 * t), int(20 + 30 * t), int(80 + 60 * t), 255))
    sx = pw / w

    def px(x):
        return (x + w / 2) * sx

    def py(y):
        return (ROOF[0] - y) * sx

    stars(d, (10, py(SCREEN[0] - 0.04), pw - 10, ph - 10), (255, 255, 255, 160), 16, 5, (2, 4))
    # The screen.
    d.rounded_rectangle([px(-0.6), py(SCREEN[1]), px(0.6), py(SCREEN[0])], radius=12, fill=(10, 8, 30, 255),
                        outline=(210, 215, 230, 255), width=6)
    d.rounded_rectangle([px(-0.6) + 6, py(SCREEN[1]) + 6, px(0.6) - 6, py(SCREEN[0]) - 6], radius=8,
                        outline=PINK + (255,), width=2)
    # The info band.
    d.rectangle([px(-0.55), py(INFO[1]), px(0.55), py(INFO[0])], fill=(30, 24, 70, 255))
    # The reels: a gold frame round three cream windows, shaded top and bottom like turning drums.
    d.rounded_rectangle([px(REEL_X[0] - REEL_W - 0.025), py(REEL_Y[1] + 0.008), px(REEL_X[2] + REEL_W + 0.025),
                         py(REEL_Y[0] - 0.008)], radius=8, fill=GOLD_DARK + (255,), outline=GOLD + (255,), width=4)
    for x in REEL_X:
        x0, x1 = px(x - REEL_W), px(x + REEL_W)
        y0, y1 = py(REEL_Y[1]), py(REEL_Y[0])
        for y in range(int(y0), int(y1) + 1):
            t = (y - y0) / (y1 - y0)
            k = 1 - 0.45 * (2 * t - 1) ** 2  # brightest in the middle
            d.line([(x0, y), (x1, y)], fill=(int(250 * k), int(244 * k), int(225 * k), 255))
        # A thin red line across the middle: where the symbols stop.
        mid = py((REEL_Y[0] + REEL_Y[1]) / 2)
        d.line([(x0, mid), (x0 + 8, mid)], fill=(220, 40, 60, 255), width=3)
        d.line([(x1 - 8, mid), (x1, mid)], fill=(220, 40, 60, 255), width=3)
    # The CHANCE lamps' sockets, three down either side.
    f = font(int(sx * 0.032))
    for side in (-1, 1):
        cx = px(side * LAMP_X)
        d.text((cx, py(LAMP_Y[-1] + 0.05)), "CHANCE", font=f, fill=GOLD + (255,), anchor="mm")
        for y in LAMP_Y:
            r = (LAMP_R + 0.008) * sx
            d.ellipse([cx - r, py(y) - r, cx + r, py(y) + r], fill=(60, 40, 10, 255), outline=GOLD + (255,), width=3)
    return img, uv


def inner_art():
    """The side walls inside: deep blue, a neon strip down the front, gold coins rising."""
    w, h = PLATE_BACK * -1 + GLASS_Z, ROOF[0] - FIELD_Y
    img, d, (pw, ph), uv = picture(w, h, 256)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(24 + 20 * t), int(28 + 30 * t), int(90 + 50 * t), 255))
    # Two thin gold lines along the wall, low and high.
    for y in (ph * 0.82, ph * 0.86):
        d.rectangle([0, y, pw, y + 1], fill=GOLD + (200,))
    return img, uv


def chute_art():
    """The slot past the table's front edge, sloping down to the tray: dark, lit gold arrows pointing down it."""
    img = Image.new("RGBA", (128, 64), (16, 14, 26, 255))
    d = ImageDraw.Draw(img)
    for y in range(64):
        k = 1 - y / 64 * 0.6
        d.line([(0, y), (127, y)], fill=(int(40 * k), int(34 * k), int(60 * k), 255))
    for k in range(6):
        x = 11 + k * 21
        for j, a in ((0, 255), (1, 140)):
            y = 14 + j * 22
            d.polygon([(x - 8, y), (x + 8, y), (x, y + 12)], fill=GOLD + (a,))
    return img


def gutter_art():
    """The gutters at the sides, where medals are lost: dark red stripes."""
    img = Image.new("RGBA", (32, 32), (40, 8, 14, 255))
    d = ImageDraw.Draw(img)
    for k in range(-32, 32, 8):
        d.polygon([(k, 32), (k + 4, 32), (k + 36, 0), (k + 32, 0)], fill=(110, 20, 30, 255))
    return img


def ceiling_art():
    """Under the roof: dark, with two long light strips across."""
    img = Image.new("RGBA", (64, 64), NAVY + (255,))
    d = ImageDraw.Draw(img)
    for row in (20, 44):
        d.rectangle([2, row - 2, 61, row + 1], fill=(200, 210, 240, 255))
        d.rectangle([2, row - 1, 61, row], fill=(255, 255, 255, 255))
    return img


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
    img, inner_uv = inner_art()
    inner = t("inner", tex("pusher_inner", img))
    ceiling = t("ceiling", tex("pusher_ceiling", ceiling_art()))
    chute = t("chute", tex("pusher_chute", chute_art()))
    gutter = t("gutter", tex("pusher_gutter", gutter_art()))

    def sides(y0, y1):
        v0 = (ROOF[1] - y1) / ROOF[1] * side_uv[3]
        v1 = (ROOF[1] - y0) / ROOF[1] * side_uv[3]
        return {"west": (side, [0, v0, side_uv[2], v1]), "east": (side, [side_uv[2], v0, 0, v1])}

    # The base, the table on top of it.
    m.box(-HALF, 0, BACK, HALF, FIELD_Y, FRONT, navy, faces=dict(sides(0, FIELD_Y), south=(front, front_uv)))
    m.box(-FIELD_HALF, FIELD_Y, PLATE_BACK, FIELD_HALF, FIELD_Y + 0.01, EDGE_Z, navy, faces={"up": (table, table_uv)})
    # The gutters either side and the drop beyond the front edge: dark.
    for x0, x1 in ((-HALF + WALL, -FIELD_HALF), (FIELD_HALF, HALF - WALL)):
        m.box(x0, FIELD_Y - 0.1, PLATE_BACK, x1, FIELD_Y - 0.03, GLASS_Z, black, faces={"up": gutter})
    # Past the front edge: a chute sloping down into the base, arrows lit down it; a gold lip at the edge.
    m.box(-FIELD_HALF, FIELD_Y - 0.15, EDGE_Z, FIELD_HALF, FIELD_Y - 0.13, GLASS_Z + 0.04, black, faces={"up": chute},
          rot=("x", 22.5, (0, FIELD_Y - 0.13, EDGE_Z)))
    m.box(-FIELD_HALF, FIELD_Y - 0.13, EDGE_Z, FIELD_HALF, FIELD_Y - 0.01, EDGE_Z + 0.015, black)
    m.box(-FIELD_HALF, FIELD_Y - 0.02, EDGE_Z - 0.01, FIELD_HALF, FIELD_Y + 0.015, EDGE_Z + 0.01, gold)
    # The side walls, from the table up to the roof.
    for x, face in ((-HALF, "east"), (HALF - WALL, "west")):
        faces = sides(FIELD_Y, ROOF[0])
        faces[face] = (inner, inner_uv if face == "east" else [inner_uv[2], inner_uv[1], inner_uv[0], inner_uv[3]])
        m.box(x, FIELD_Y, BACK, x + WALL, ROOF[0], FRONT, navy, faces=faces)
        # A neon strip down the inside, just behind the glass.
        nx = x + WALL if face == "east" else x - 0.012
        m.box(nx, FIELD_Y + 0.02, GLASS_Z - 0.06, nx + 0.012, ROOF[0] - 0.02, GLASS_Z - 0.03, cyan)
    # The back wall with its picture, and the box behind it the plate comes out of.
    m.box(-HALF + WALL, FIELD_Y, BACK, HALF - WALL, ROOF[0], PLATE_BACK, navy, faces={"south": (back, back_uv)})
    # The launcher's rail, across the back wall.
    m.box(-FIELD_HALF, RAIL_Y - 0.015, PLATE_BACK, FIELD_HALF, RAIL_Y + 0.015, PLATE_BACK + 0.04, steel)
    # The pocket's rail: a thin chrome bar from the back wall, across, just under where the pocket rides.
    m.box(-FIELD_HALF, POCKET_Y - 0.075, PLATE_BACK, FIELD_HALF, POCKET_Y - 0.055, POCKET_Z + 0.02, steel)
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
    m.box(-HALF - 0.02, ROOF[0], BACK, HALF + 0.02, ROOF[1], FRONT + 0.04, steel, faces={"down": ceiling})
    m.box(-HALF, MARQUEE[0], -0.25, HALF, MARQUEE[1], FRONT, navy, faces={"south": (mq, mq_uv)})
    m.box(-HALF - 0.02, MARQUEE[1], -0.27, HALF + 0.02, MARQUEE[1] + 0.03, FRONT + 0.02, steel)
    m.save("pusher_cabinet")


def plate():
    """The pusher plate: as wide as the table, coming out of the back wall; pink, yellow arrows on top pointing
    forward, a chrome bumper on its front."""
    m = Model(16)
    img = Image.new("RGBA", (64, 64), PINK + (255,))
    d = ImageDraw.Draw(img)
    for k in range(4):
        x = 8 + k * 16
        d.polygon([(x - 5, 40), (x + 5, 40), (x + 5, 26), (x + 9, 26), (x, 14), (x - 9, 26), (x - 5, 26)], fill=GOLD + (255,))
    top = m.t("top", tex("pusher_plate_top", img))
    pink = m.t("pink", tex("pusher_plate", gloss(PINK, 16, 6)))
    steel = m.t("steel", tex("pusher_chrome", chrome(32)))
    m.box(-FIELD_HALF + 0.005, 0, -0.5, FIELD_HALF - 0.005, 0.12, -0.025, pink, faces={"up": top})
    m.box(-FIELD_HALF + 0.005, 0, -0.025, FIELD_HALF - 0.005, 0.12, 0, steel)
    m.save("pusher_plate")


def launcher():
    """The launcher: a gold funnel on a chrome carriage, riding the rail, with a red lamp on top; the spout's tip at
    the centre."""
    m = Model(16)
    steel = m.t("steel", tex("pusher_chrome", chrome(32)))
    gold = m.t("gold", tex("pusher_gold", gloss(GOLD, 16, 3)))
    red = m.t("red", tex("pusher_lamp", solid((255, 60, 60), 16, 3)))
    m.box(-0.1, 0.02, -0.08, 0.1, 0.07, 0.03, steel)
    m.box(-0.08, 0.07, -0.07, 0.08, 0.17, 0.03, gold)
    m.box(-0.05, -0.04, -0.04, 0.05, 0.02, 0.02, gold)
    m.box(-0.025, 0.17, -0.045, 0.025, 0.21, 0.005, red)
    m.save("pusher_launcher")


def pocket():
    """The pocket: a gold cup with a dark mouth and an aqua rim, its middle at the model's centre, riding the rail."""
    m = Model(16)
    gold = m.t("gold", tex("pusher_gold", gloss(GOLD, 16, 3)))
    dark = m.t("dark", tex("pusher_black", solid(BLACK, 16, 2)))
    aqua = m.t("aqua", tex("pusher_cyan", solid(CYAN, 16, 3)))
    w, d = 0.08, 0.06
    m.box(-w, -0.05, -d, w, 0.03, d, gold, faces={"up": dark})
    for x0, x1, z0, z1 in ((-w - 0.01, w + 0.01, -d - 0.01, -d), (-w - 0.01, w + 0.01, d, d + 0.01),
                           (-w - 0.01, -w, -d, d), (w, w + 0.01, -d, d)):
        m.box(x0, 0.02, z0, x1, 0.045, z1, aqua)
    m.box(-0.02, -0.07, -0.02, 0.02, -0.05, 0.02, gold)
    m.save("pusher_pocket")


def coin_tex():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], fill=GOLD + (255,))
    d.ellipse([2, 2, 13, 13], outline=GOLD_DARK + (255,))
    d.rectangle([6, 5, 9, 10], fill=(255, 240, 160, 255))
    return img


def pile(n):
    """{n} medals lying in a little heap, round the middle of its bottom; each a gold disc (two boxes crossed, an
    octagon)."""
    m = Model(16)
    coin = m.t("coin", tex("pusher_coin", coin_tex()))
    edge = m.t("edge", tex("pusher_edge", solid(GOLD_DARK, 16, 4)))
    spots = [(0, 0, 0), (0.035, 0.018, -0.03), (-0.03, 0.036, 0.025), (0.01, 0.054, 0.01)]
    r = 0.068
    for k in range(n):
        x, y, z = spots[k]
        # The second box is a little thinner, so the two tops never lie in one plane (they would flicker).
        for wx, wz, t in ((r, r * 0.62, 0), (r * 0.62, r, 0.003)):
            m.box(x - wx, y + t, z - wz, x + wx, y + 0.018 - t, z + wz, edge, faces={"up": coin, "down": coin})
    m.save("pusher_pile_%d" % n)


if __name__ == "__main__":
    cabinet()
    plate()
    launcher()
    pocket()
    for n in range(1, 5):
        pile(n)
    print("pusher models written")
