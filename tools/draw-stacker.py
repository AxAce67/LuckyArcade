"""Builds the stacking game's models in the bundled resource pack: a tall cabinet with a dark lamp board (the lamps
themselves are blocks the plugin lights), a marquee, a control shelf, and its two buttons (STOP and TAKE).

Run from the repository root: python3 tools/draw-stacker.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in StackerMachine.java: x to its right, y up, z out of its front. The
cabinet is drawn at 8 pixels a block round (0, CAB_Y, 0) and shown at scale 2; a button is drawn at 16 a block round
the middle of its bottom.
"""
import importlib.util
import math
import os
import random
from PIL import Image, ImageDraw

spec = importlib.util.spec_from_file_location("crane", os.path.join(os.path.dirname(__file__), "draw-crane.py"))
crane = importlib.util.module_from_spec(spec)
spec.loader.exec_module(crane)
Model, tex, picture, gloss, solid, font, chrome, stars = (crane.Model, crane.tex, crane.picture, crane.gloss, crane.solid,
                                                          crane.font, crane.chrome, crane.stars)

# As in StackerMachine.java.
HALF, BACK, FRONT = 0.62, -0.45, 0.35
SHELF = (0.92, 1.02)
SHELF_Z = 0.72
BOARD = (1.06, 2.88)  # the lamp board, from its bottom to its top
BOARD_Z = FRONT - 0.04
COLS, ROWS, CELL = 7, 15, 0.11
GRID_Y = 1.13
MINOR = 11  # the default minor-prize row (1-based)
MARQUEE = (2.95, 3.4)
STOP_X, TAKE_X, BUTTON_Z = 0.0, 0.38, 0.52
CAB_Y = 1.7

BODY = (26, 30, 70)
BODY_LIGHT = (60, 70, 150)
CYAN = (60, 220, 255)
PINK = (255, 70, 170)
YELLOW = (255, 214, 60)
RED = (235, 50, 60)
GREEN = (70, 220, 110)
BLACK = (12, 12, 18)


def board_art():
    """The board behind the lamps: black, a faint square under each lamp, a gold band and a star by the minor-prize
    row, a crown by the top row, row lines down the sides."""
    w, h = 2 * (HALF - 0.08), BOARD[1] - BOARD[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=BLACK + (255,))
    sx = pw / w

    def px(x):
        return (x + w / 2) * sx

    def py(y):
        return (BOARD[1] - y) * sx

    gx0 = -COLS * CELL / 2
    for r in range(ROWS):
        y0, y1 = GRID_Y + r * CELL, GRID_Y + (r + 1) * CELL
        if r == MINOR - 1 or r == ROWS - 1:
            col = YELLOW if r == MINOR - 1 else PINK
            d.rectangle([px(gx0 - 0.02), py(y1 + 0.004), px(-gx0 + 0.02), py(y0 - 0.004)], fill=col + (90,))
        for c in range(COLS):
            x0 = gx0 + c * CELL
            d.rectangle([px(x0 + 0.006), py(y1 - 0.006), px(x0 + CELL - 0.006), py(y0 + 0.006)], fill=(30, 30, 42, 255))
    # Marks on the right of the two prize rows: a star for the minor prize, a crown for the top.
    mx = px(-gx0 + 0.065)
    ry = py(GRID_Y + (MINOR - 0.5) * CELL)
    s = CELL * sx * 0.42
    pts = []
    for i in range(10):
        a = math.pi / 2 + i * math.pi / 5
        rr = s if i % 2 == 0 else s * 0.45
        pts.append((mx + rr * math.cos(a), ry - rr * math.sin(a)))
    d.polygon(pts, fill=YELLOW + (255,))
    cy = py(GRID_Y + (ROWS - 0.5) * CELL)
    d.polygon([(mx - s, cy + s * 0.7), (mx - s, cy - s * 0.4), (mx - s * 0.5, cy + s * 0.1), (mx, cy - s * 0.8),
               (mx + s * 0.5, cy + s * 0.1), (mx + s, cy - s * 0.4), (mx + s, cy + s * 0.7)], fill=PINK + (255,))
    # Little ticks down the left, one a row, longer every fifth.
    for r in range(ROWS + 1):
        y = py(GRID_Y + r * CELL)
        d.line([(px(gx0 - 0.06), y), (px(gx0 - (0.025 if r % 5 else 0.045)), y)], fill=CYAN + (255,), width=2)
    d.rectangle([0, 0, pw - 1, ph - 1], outline=CYAN + (255,), width=3)
    return img, uv


def marquee_art():
    """The lit sign on top: a dark blue night, blocks stacked into a tower, and the name."""
    w, h = 2 * HALF, MARQUEE[1] - MARQUEE[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(20 + 50 * t), int(24 + 30 * t), int(90 + 70 * t), 255))
    rnd = random.Random(4)
    for _ in range(30):
        d.point((rnd.uniform(0, pw), rnd.uniform(0, ph)), fill=(255, 255, 255, 255))
    # A little tower of lit squares at each end, narrowing upwards.
    sq = ph * 0.13
    for x0 in (pw * 0.04, pw * 0.96 - 3 * sq):
        for r, n in enumerate((3, 3, 2, 2, 1)):
            for k in range(n):
                xx = x0 + (3 - n) * sq / 2 + k * sq
                yy = ph * 0.9 - (r + 1) * sq
                col = (CYAN, CYAN, GREEN, GREEN, YELLOW)[r]
                d.rectangle([xx + 1, yy + 1, xx + sq - 1, yy + sq - 1], fill=col + (255,))
    f = font(int(ph * 0.5))
    text = "STACK UP!"
    tw = d.textlength(text, font=f)
    x, y = (pw - tw) / 2, ph * 0.18
    for r, a in ((8, 60), (5, 100), (2, 160)):
        d.text((x, y), text, font=f, fill=CYAN + (a,), stroke_width=r, stroke_fill=CYAN + (a,))
    d.text((x, y), text, font=f, fill=(255, 255, 255, 255), stroke_width=2, stroke_fill=(20, 30, 90, 255))
    d.rectangle([0, 0, pw - 1, ph - 1], outline=(200, 200, 215, 255), width=4)
    return img, uv


def front_art():
    """The lower front: deep blue with rising squares, a ticket mouth, a kick plate."""
    w, h = 2 * HALF, SHELF[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        k = 1.15 - 0.4 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in BODY) + (255,))
    sx = pw / w
    # A tower of lit blocks on the left, narrowing as it climbs, a crown on top: what the game is about.
    s = int(ph * 0.075)
    cols = (CYAN, CYAN, GREEN, GREEN, YELLOW, YELLOW, PINK)
    for r, n in enumerate((3, 3, 2, 2, 2, 1, 1)):
        y = ph * 0.88 - (r + 1) * s
        for k in range(n):
            x = pw * 0.12 + k * s + (3 - n) * s / 2
            d.rounded_rectangle([x + 2, y + 2, x + s - 2, y + s - 2], radius=4, fill=cols[r] + (255,))
            d.rectangle([x + 6, y + 6, x + s - 10, y + 10], fill=(255, 255, 255, 110))
    cx, cy = pw * 0.12 + 1.5 * s, ph * 0.88 - 7 * s - 22
    d.polygon([(cx - 18, cy + 18), (cx - 18, cy - 4), (cx - 9, cy + 6), (cx, cy - 12), (cx + 9, cy + 6), (cx + 18, cy - 4),
               (cx + 18, cy + 18)], fill=YELLOW + (255,))
    # The words, beside it.
    f = font(int(ph * 0.08))
    d.text((pw * 0.33, ph * 0.3), "STACK TO", font=f, fill=(255, 255, 255, 255))
    d.text((pw * 0.33, ph * 0.4), "THE TOP!", font=f, fill=YELLOW + (255,), stroke_width=2, stroke_fill=(150, 90, 0, 255))
    f2 = font(int(ph * 0.045))
    d.text((pw * 0.62, ph * 0.3), "YELLOW ROW", font=f2, fill=YELLOW + (255,))
    d.text((pw * 0.62, ph * 0.36), "= MINOR PRIZE", font=f2, fill=(255, 255, 255, 255))
    d.text((pw * 0.62, ph * 0.45), "PINK ROW", font=f2, fill=PINK + (255,))
    d.text((pw * 0.62, ph * 0.51), "= MAJOR PRIZE", font=f2, fill=(255, 255, 255, 255))
    # The ticket mouth, low and to the right.
    x0, x1 = (0.15 + HALF) * sx, (0.5 + HALF) * sx
    y0, y1 = (SHELF[0] - 0.27) * sx, (SHELF[0] - 0.15) * sx
    d.rounded_rectangle([x0 - 6, y0 - 6, x1 + 6, y1 + 6], radius=6, fill=(190, 192, 200, 255))
    d.rectangle([x0, y0, x1, y1], fill=(10, 10, 14, 255))
    f = font(18)
    d.text((x0, y0 - 30), "TICKETS", font=f, fill=YELLOW + (255,))
    d.rectangle([0, ph - ph * 0.1, pw, ph], fill=BLACK + (255,))
    return img, uv


def side_art():
    w, h = -BACK + FRONT, MARQUEE[1]
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        c = tuple(int(a * (1 - t) + b * t) for a, b in zip(BODY_LIGHT, BODY))
        d.line([(0, y), (pw, y)], fill=c + (255,))
    # A column of squares climbing the side, lighter higher up.
    sq = pw * 0.16
    for r in range(int(ph / sq)):
        y = ph - (r + 1) * sq - ph * 0.04
        for k in range(3 if r < 6 else 2 if r < 11 else 1):
            x = pw * 0.5 - sq * 1.5 + k * sq + (r >= 6) * sq * 0.5 + (r >= 11) * sq * 0.5
            d.rectangle([x + 3, y + 3, x + sq - 3, y + sq - 3], outline=CYAN + (120 + min(135, r * 8),), width=3)
    d.rectangle([0, ph - ph * 0.03, pw, ph], fill=BLACK + (255,))
    return img, uv


def shelf_art():
    """The shelf's top: dark, a ring round each button and its word."""
    w, h = 2 * HALF, SHELF_Z - (FRONT - 0.02)
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=(22, 22, 30, 255))
    sx = pw / w
    f = font(int(ph * 0.17))
    for bx, r, col, word in ((STOP_X, 0.12, RED, "STOP"), (TAKE_X, 0.075, GREEN, "TAKE")):
        x, y = (bx + HALF) * sx, (BUTTON_Z - (FRONT - 0.02)) * sx
        rr = (r + 0.02) * sx
        d.ellipse([x - rr, y - rr, x + rr, y + rr], outline=col + (255,), width=4)
        tw = d.textlength(word, font=f)
        d.text((x - tw / 2, y + rr + 2), word, font=f, fill=col + (255,))
    d.rectangle([0, 0, pw, 3], fill=(200, 200, 210, 255))
    return img, uv


def cabinet():
    m = Model(8, 0, CAB_Y, 0, oy=8)
    t = m.t
    body = t("body", tex("stack_body", gloss(BODY, 16, 2)))
    black = t("black", tex("stack_black", solid(BLACK, 16, 2)))
    steel = t("steel", tex("stack_chrome", chrome(32)))
    cyan = t("cyan", tex("stack_cyan", solid(CYAN, 16, 3)))
    pink = t("pink", tex("stack_pink", solid(PINK, 16, 3)))
    img, uv = side_art()
    side = t("side", tex("stack_side", img))
    side_uv = uv
    img, front_uv = front_art()
    front = t("front", tex("stack_front", img))
    img, board_uv = board_art()
    board = t("board", tex("stack_board", img))
    img, mq_uv = marquee_art()
    mq = t("marquee", tex("stack_marquee", img))
    img, shelf_uv = shelf_art()
    shelf = t("shelf", tex("stack_shelf", img))
    def sides(y0, y1):
        """The side art's part between two heights (it covers 0 to the marquee's top), mirrored on the east."""
        v0 = (MARQUEE[1] - y1) / MARQUEE[1] * side_uv[3]
        v1 = (MARQUEE[1] - y0) / MARQUEE[1] * side_uv[3]
        return {"west": (side, [0, v0, side_uv[2], v1]), "east": (side, [side_uv[2], v0, 0, v1])}

    # The body: the lower part with the front art, the upper part plain behind the board.
    m.box(-HALF, 0, BACK, HALF, SHELF[0], FRONT, body, faces=dict(sides(0, SHELF[0]), south=(front, front_uv)))
    m.box(-HALF, SHELF[0], BACK, HALF, MARQUEE[0], FRONT, body, faces=sides(SHELF[0], MARQUEE[0]), skip=("down",))
    # The lamp board, set into the front above the shelf, framed in chrome.
    bw = HALF - 0.08
    m.box(-bw, BOARD[0], BOARD_Z, bw, BOARD[1], FRONT + 0.004, black, faces={"south": (board, board_uv)})
    m.box(-bw - 0.03, BOARD[1], BOARD_Z, bw + 0.03, BOARD[1] + 0.03, FRONT + 0.03, steel)
    for x in (-bw - 0.03, bw):
        m.box(x, BOARD[0], BOARD_Z, x + 0.03, BOARD[1], FRONT + 0.03, steel)
    # Neon down the front edges.
    for x in (-HALF - 0.005, HALF - 0.025):
        m.box(x, SHELF[1], FRONT, x + 0.03, MARQUEE[0], FRONT + 0.03, cyan)
    for x in (-HALF - 0.005, HALF - 0.025):
        m.box(x, 0.08, BACK - 0.005, x + 0.03, MARQUEE[0], BACK + 0.025, pink)
    # The shelf with the buttons, a pink strip along its front.
    m.box(-HALF, SHELF[0], FRONT - 0.02, HALF, SHELF[1], SHELF_Z, body, faces={"up": (shelf, shelf_uv)})
    m.box(-HALF, SHELF[0] - 0.02, SHELF_Z, HALF, SHELF[0] + 0.02, SHELF_Z + 0.01, pink)
    # The shelf's underside slopes back into the body.
    m.box(-HALF + 0.02, SHELF[0] - 0.2, FRONT, HALF - 0.02, SHELF[0], FRONT + 0.12, body)
    # The marquee box, leaning out a little, with chrome round it.
    m.box(-HALF - 0.02, MARQUEE[0], BACK - 0.02, HALF + 0.02, MARQUEE[1], FRONT + 0.08, body,
          faces={"south": (mq, mq_uv)})
    m.box(-HALF - 0.04, MARQUEE[1], BACK - 0.04, HALF + 0.04, MARQUEE[1] + 0.04, FRONT + 0.1, steel)
    m.box(-HALF - 0.04, MARQUEE[0] - 0.03, FRONT + 0.06, HALF + 0.04, MARQUEE[0], FRONT + 0.1, steel)
    # A dark kick plate.
    m.box(-HALF + 0.02, 0, FRONT, HALF - 0.02, 0.08, FRONT + 0.02, black)
    m.save("stack_cabinet")


def button(name, colour, r):
    """A dome button, the middle of its bottom at the model's centre, with a chrome ring round it."""
    m = Model(16)
    cap = m.t("cap", tex("stack_" + name, gloss(colour, 16, 6)))
    ring = m.t("ring", tex("stack_chrome", chrome(32)))
    # Each layer is two boxes crossed (an octagon), so it reads as round.
    for (rr, y0, y1, t) in ((r + 0.015, 0, 0.02, ring), (r, 0.02, 0.07, cap), (r * 0.7, 0.07, 0.09, cap)):
        for wx, wz in ((rr, rr * 0.62), (rr * 0.62, rr)):
            m.box(-wx, y0, -wz, wx, y1, wz, t)
    m.save("stack_button_" + name)


if __name__ == "__main__":
    cabinet()
    button("stop", RED, 0.11)
    button("take", GREEN, 0.065)
    print("stacker models written")
