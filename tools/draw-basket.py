"""Builds the basketball machine's models in the bundled resource pack: the cabinet (lane, nets, back panel, marquee),
the hoop with its backboard, and the ball.

Run from the repository root: python3 tools/draw-basket.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in BasketMachine.java: x to its right, y up, z out of its front. The
cabinet is drawn at 8 pixels a block round (0, 1.5, -1.4) and shown at scale 2. The hoop is drawn at 16 pixels a block
with the rim's centre at the model's centre; the ball is one block across, shown at the ball's size.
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

# As in BasketMachine.java.
HALF = 0.95
FRONT = 0.45
BACK = -3.25
LANE = 0.85
NET_TOP = 2.35
PANEL_TOP = 3.1
MARQUEE = (3.1, 3.6)
BOARD_HALF = 0.5
BOARD = (-0.2, 0.5)  # bottom and top of the backboard, from the rim
BOARD_BACK = 0.27  # the board's face is this far behind the rim's centre
RIM_R = 0.23

ORANGE = (240, 120, 30)
BLACK = (24, 22, 28)
NAVY = (22, 30, 70)
WHITE = (250, 250, 250)
YELLOW = (255, 210, 60)


def cabinet_front():
    """The front under the ball tray: navy with orange flames of light and a big ball, BASKET across it."""
    w, h = 2 * HALF, LANE
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=NAVY + (255,))
    for i in range(14):
        x = i * pw / 13
        d.polygon([(x - 18, ph), (x + 18, ph), (x, ph * (0.45 + 0.15 * (i % 3)))], fill=(255, 140 + 20 * (i % 3), 40, 255))
    cx, cy, r = pw * 0.18, ph * 0.42, ph * 0.3
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=ORANGE + (255,), outline=BLACK + (255,), width=3)
    d.line([(cx - r, cy), (cx + r, cy)], fill=BLACK + (255,), width=3)
    d.line([(cx, cy - r), (cx, cy + r)], fill=BLACK + (255,), width=3)
    d.arc([cx - r * 1.6, cy - r, cx - r * 0.4, cy + r], -60, 60, fill=BLACK + (255,), width=3)
    d.arc([cx + r * 0.4, cy - r, cx + r * 1.6, cy + r], 120, 240, fill=BLACK + (255,), width=3)
    f = font(int(ph * 0.3))
    tw = d.textlength("BASKET", font=f)
    d.text((pw * 0.6 - tw / 2, ph * 0.22), "BASKET", font=f, fill=YELLOW + (255,), stroke_width=3, stroke_fill=BLACK + (255,))
    d.rectangle([0, 0, pw, ph * 0.06], fill=ORANGE + (255,))
    return img, uv


def side():
    """The cabinet's side: navy with an orange stripe running up towards the back."""
    w, h = FRONT - BACK, LANE
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=NAVY + (255,))
    d.polygon([(0, ph * 0.75), (pw, ph * 0.25), (pw, ph * 0.4), (0, ph * 0.9)], fill=ORANGE + (255,))
    d.rectangle([0, 0, pw, ph * 0.06], fill=ORANGE + (255,))
    return img, uv


def court():
    """The lane: light wood boards with a painted key and a free-throw line."""
    w, h = 2 * HALF, FRONT - BACK
    img, d, (pw, ph), uv = picture(w, h, 512)
    rnd = random.Random(4)
    n = 10
    for i in range(n):
        x0, x1 = i * pw / n, (i + 1) * pw / n
        v = rnd.randint(-10, 10)
        d.rectangle([x0, 0, x1, ph], fill=(222 + v, 170 + v, 110 + v, 255))
        d.line([(x1 - 1, 0), (x1 - 1, ph)], fill=(170, 120, 70, 255))
    # The key at the far end (the top of the picture), and a ramp of dark rubber near the front for the balls.
    kx0, kx1 = pw * 0.3, pw * 0.7
    d.rectangle([kx0, 0, kx1, ph * 0.3], fill=(220, 90, 40, 255), outline=WHITE + (255,), width=3)
    d.arc([kx0, ph * 0.3 - (kx1 - kx0) / 2, kx1, ph * 0.3 + (kx1 - kx0) / 2], 0, 180, fill=WHITE + (255,), width=3)
    d.rectangle([0, ph * 0.86, pw, ph], fill=(40, 40, 46, 255))
    return img, uv


def net(size=64):
    """A see-through net: dark diamond mesh."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    step = 8
    for k in range(-size, 2 * size, step):
        d.line([(k, 0), (k + size, size)], fill=(30, 30, 36, 255))
        d.line([(k, size), (k + size, 0)], fill=(30, 30, 36, 255))
    return img


def back_panel():
    """Behind the hoop: dark with rays of light, and an LED panel for the score up top (text is a display)."""
    w, h = 2 * HALF, PANEL_TOP - LANE
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=(18, 18, 34, 255))
    cx, cy = pw / 2, ph * 0.42
    for i in range(16):
        a = i * math.pi / 8
        b = a + math.pi / 20
        d.polygon([(cx, cy), (cx + pw * math.cos(a), cy + pw * math.sin(a)), (cx + pw * math.cos(b), cy + pw * math.sin(b))],
                  fill=(30, 36, 80, 255))
    # LED panel.
    ly0, ly1 = ph * 0.02, ph * 0.14
    d.rounded_rectangle([pw * 0.14, ly0, pw * 0.86, ly1], radius=6, fill=(8, 8, 10, 255), outline=ORANGE + (255,), width=3)
    return img, uv


def marquee():
    w, h = 2 * HALF + 0.1, MARQUEE[1] - MARQUEE[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rounded_rectangle([0, 0, pw - 1, ph - 1], radius=14, fill=ORANGE + (255,))
    d.rounded_rectangle([9, 9, pw - 10, ph - 10], radius=8, fill=NAVY + (255,), outline=YELLOW + (255,), width=3)
    n = 18
    for i in range(n):
        x = 12 + i * (pw - 24) / (n - 1)
        for y in (4, ph - 5):
            d.ellipse([x - 3, y - 3, x + 3, y + 3], fill=(YELLOW if i % 2 == 0 else WHITE) + (255,))
    return img, uv


def cabinet():
    m = Model(8, 0, 1.5, -1.4, oy=8)
    t = m.t
    navy = t("navy", tex("basket_navy", solid(NAVY, 16, 3)))
    orange = t("orange", tex("basket_orange", gloss(ORANGE, 16, 2)))
    black = t("black", tex("basket_black", solid(BLACK, 16, 2)))
    steel = t("steel", tex("basket_chrome", chrome(32)))
    img, front_uv = cabinet_front()
    front = t("front", tex("basket_front", img))
    img, side_uv = side()
    sidet = t("side", tex("basket_side", img))
    img, court_uv = court()
    courtt = t("court", tex("basket_court", img))
    nett = t("net", tex("basket_net", net(), clear=True))
    img, panel_uv = back_panel()
    panel = t("panel", tex("basket_panel", img))
    img, mq_uv = marquee()
    mq = t("marquee", tex("basket_marquee", img))

    # The cabinet under the lane, its front and sides, the lane on top.
    m.box(-HALF, 0, BACK, HALF, LANE, FRONT, navy,
          faces={"south": (front, front_uv), "east": (sidet, side_uv), "west": (sidet, side_uv), "up": (courtt, court_uv)})
    # A lip at the front that keeps the balls in, and a chrome rail along the top of each side.
    m.box(-HALF, LANE, FRONT - 0.06, HALF, LANE + 0.12, FRONT, orange)
    for x in (-HALF, HALF - 0.04):
        m.box(x, LANE, BACK, x + 0.04, LANE + 0.06, FRONT, steel)
    # Nets on both sides, from the lane up, with black posts at the front and the back.
    for x in (-HALF, HALF):
        m.box(x - 0.005, LANE + 0.06, BACK + 0.1, x + 0.005, NET_TOP, FRONT - 0.3, nett,
              skip=("up", "down", "north", "south"), faces={"east": nett, "west": nett})
        for z in (FRONT - 0.34, BACK + 0.06):
            m.box(x - 0.04, LANE, z, x + 0.04, NET_TOP + 0.04, z + 0.08, black)
        m.box(x - 0.03, NET_TOP, BACK + 0.06, x + 0.03, NET_TOP + 0.04, FRONT - 0.3, black)
    # The back panel behind the hoop, with the score panel at its top, and the marquee over it.
    m.box(-HALF - 0.05, LANE, BACK - 0.05, HALF + 0.05, PANEL_TOP, BACK + 0.05, navy, faces={"south": (panel, panel_uv)})
    m.box(-HALF - 0.1, MARQUEE[0], BACK - 0.03, HALF + 0.1, MARQUEE[1], BACK + 0.08, orange, faces={"south": (mq, mq_uv)})
    m.save("basket_cabinet")


def hoop():
    """The backboard with its orange square, the rim (a ring of short pieces) and a white net hanging from it."""
    m = Model(16)
    board = Image.new("RGBA", (64, 64), WHITE + (255,))
    d = ImageDraw.Draw(board)
    d.rectangle([0, 0, 63, 63], outline=ORANGE + (255,), width=3)
    d.rectangle([22, 34, 42, 54], outline=ORANGE + (255,), width=3)
    bt = m.t("board", tex("basket_board", board))
    edge = m.t("edge", tex("basket_board_edge", solid((210, 210, 216), 16, 3)))
    rim = m.t("rim", tex("basket_rim", gloss(ORANGE, 16, 6)))
    nimg = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    nd = ImageDraw.Draw(nimg)
    for k in range(-32, 64, 6):
        nd.line([(k, 0), (k + 32, 32)], fill=(245, 245, 245, 255))
        nd.line([(k, 32), (k + 32, 0)], fill=(245, 245, 245, 255))
    nt = m.t("net", tex("basket_hoop_net", nimg, clear=True))
    # Board (its face towards the front) and the bracket out to the rim.
    m.box(-BOARD_HALF, BOARD[0], -BOARD_BACK - 0.04, BOARD_HALF, BOARD[1], -BOARD_BACK, edge, faces={"south": bt})
    m.box(-0.04, -0.03, -BOARD_BACK, 0.04, 0.0, -RIM_R, rim)
    # The rim: a ring of small beads close enough to read as one hoop (no turned elements needed).
    n = 28
    for i in range(n):
        a = i * 2 * math.pi / n
        cx, cz = RIM_R * math.sin(a), RIM_R * math.cos(a)
        m.box(cx - 0.028, -0.015, cz - 0.028, cx + 0.028, 0.015, cz + 0.028, rim)
    # The net: four panels narrowing downwards (straight, but see-through, so it reads as a net).
    r0, r1, h = RIM_R - 0.02, RIM_R * 0.6, 0.3
    for x in (-r0, r0):
        m.box(x - 0.002, -h, -r0, x + 0.002, -0.01, r0, nt, skip=("up", "down", "north", "south"), faces={"east": nt, "west": nt})
    for z in (-r0, r0):
        m.box(-r0, -h, z - 0.002, r0, -0.01, z + 0.002, nt, skip=("up", "down", "east", "west"), faces={"north": nt, "south": nt})
    m.save("basket_hoop")


def ball():
    """A ball one block across: a rounded cube of three crossing boxes, orange with black seams."""
    m = Model(16)
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(2)
    for y in range(16):
        for x in range(16):
            v = rnd.randint(-8, 8)
            img.putpixel((x, y), (ORANGE[0] + v // 2, ORANGE[1] + v, ORANGE[2] + v // 2, 255))
    d = ImageDraw.Draw(img)
    d.line([(0, 7), (15, 7)], fill=BLACK + (255,))
    d.line([(7, 0), (7, 15)], fill=BLACK + (255,))
    bt = m.t("ball", tex("basket_ball", img))
    a, b = 0.5, 0.33
    m.box(-a, -b, -b, a, b, b, bt)
    m.box(-b, -a, -b, b, a, b, bt)
    m.box(-b, -b, -a, b, b, a, bt)
    m.save("basket_ball")


if __name__ == "__main__":
    cabinet()
    hoop()
    ball()
    print("basket models written")
