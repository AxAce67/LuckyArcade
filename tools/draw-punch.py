"""Builds the punching machine's models in the bundled resource pack: the cabinet (a wide foot, a column with two
power meters, a round score dial on top) and the pad on its swinging arm.

Run from the repository root: python3 tools/draw-punch.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in PunchMachine.java: x to its right, y up, z out of its front. The cabinet
is drawn at 8 pixels a block round (0, CAB_Y, 0) and shown at scale 2. The pad is drawn at 16 a block round its hinge,
hanging straight down.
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

# As in PunchMachine.java.
HALF, BACK, FRONT = 0.42, -0.5, 0.15
FOOT = 0.85
FOOT_HALF, FOOT_FRONT = 0.55, 0.32
DIAL = (2.02, 2.78)
DIAL_HALF = 0.5
DIAL_Z = 0.22
HINGE = (1.97, 0.22)
METER_X = 0.3
METER_Y, SEG, SEGS = 0.98, 0.08, 12
CAB_Y = 1.4

RED = (220, 36, 40)
RED_DARK = (130, 16, 22)
YELLOW = (255, 210, 50)
BLACK = (14, 12, 16)
WHITE = (245, 245, 245)
STEEL = (150, 156, 168)


def foot_art():
    """The foot's front: red with a yellow lightning bolt, POWER across it, a black kick plate."""
    w, h = 2 * FOOT_HALF, FOOT
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        k = 1.15 - 0.35 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    # Rays from the middle.
    cx, cy = pw / 2, ph * 0.45
    for k in range(18):
        a0, a1 = k * math.pi / 9, k * math.pi / 9 + math.pi / 18
        d.polygon([(cx, cy), (cx + 600 * math.cos(a0), cy + 600 * math.sin(a0)), (cx + 600 * math.cos(a1), cy + 600 * math.sin(a1))],
                  fill=(255, 255, 255, 28))
    f = font(int(ph * 0.24))
    t = "POWER"
    tw = d.textlength(t, font=f)
    d.text(((pw - tw) / 2, ph * 0.3), t, font=f, fill=YELLOW + (255,), stroke_width=4, stroke_fill=RED_DARK + (255,))
    d.rectangle([0, ph * 0.9, pw, ph], fill=BLACK + (255,))
    d.rectangle([0, 0, pw, 6], fill=YELLOW + (255,))
    return img, uv


def column_art():
    """The column's front behind the pad: dark, a black slot down each side for the meter's lamps, with MAX at the top."""
    w, h = 2 * HALF, DIAL[0] - FOOT
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        t = y / ph
        d.line([(0, y), (pw, y)], fill=(int(40 + 30 * t), 22, 30, 255))
    sx = pw / w
    for mx in (-METER_X, METER_X):
        x0, x1 = (mx - 0.06 + HALF) * sx, (mx + 0.06 + HALF) * sx
        y0, y1 = (DIAL[0] - (METER_Y + SEGS * SEG + 0.02)) * sx, (DIAL[0] - (METER_Y - 0.02)) * sx
        d.rounded_rectangle([x0, y0, x1, y1], radius=6, fill=BLACK + (255,), outline=STEEL + (255,), width=3)
        f = font(int(sx * 0.055))
        tw = d.textlength("MAX", font=f)
        d.text(((x0 + x1) / 2 - tw / 2, y0 - sx * 0.075), "MAX", font=f, fill=YELLOW + (255,))
    # A target behind where the pad hangs.
    cx, cy = pw / 2, (DIAL[0] - 1.45) * sx
    for r, col in ((0.2, WHITE), (0.15, RED), (0.1, WHITE), (0.05, RED)):
        d.ellipse([cx - r * sx, cy - r * sx, cx + r * sx, cy + r * sx], fill=col + (110,))
    return img, uv


def dial_art():
    """The score dial: a black face with a ring of ticks, red to the right, and POWER under where the number goes."""
    w = 2 * DIAL_HALF
    h = DIAL[1] - DIAL[0]
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=(40, 40, 46, 255))
    cx, cy, r = pw / 2, ph * 0.56, min(pw, ph) * 0.46
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=BLACK + (255,), outline=STEEL + (255,), width=8)
    for k in range(31):
        a = math.radians(210 - k * 8)
        r0 = r * (0.8 if k % 5 == 0 else 0.86)
        col = RED if k > 22 else YELLOW if k > 14 else WHITE
        d.line([(cx + r0 * math.cos(a), cy - r0 * math.sin(a)), (cx + r * 0.93 * math.cos(a), cy - r * 0.93 * math.sin(a))],
               fill=col + (255,), width=5 if k % 5 == 0 else 3)
    f = font(int(ph * 0.09))
    t = "POWER"
    tw = d.textlength(t, font=f)
    d.text((cx - tw / 2, cy + r * 0.45), t, font=f, fill=YELLOW + (255,))
    return img, uv


def side_art():
    w, h = FOOT_FRONT - BACK, FOOT
    img, d, (pw, ph), uv = picture(w, h, 256)
    for y in range(int(ph)):
        k = 1.15 - 0.35 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    stars(d, (10, 20, pw - 10, ph - 30), YELLOW + (255,), 6, 3, (5, 9))
    d.rectangle([0, ph * 0.9, pw, ph], fill=BLACK + (255,))
    return img, uv


def cabinet():
    m = Model(8, 0, CAB_Y, 0, oy=8)
    t = m.t
    red = t("red", tex("punch_red", gloss(RED, 16, 2)))
    dark = t("dark", tex("punch_dark", gloss((50, 26, 34), 16, 3)))
    black = t("black", tex("punch_black", solid(BLACK, 16, 2)))
    steel = t("steel", tex("punch_chrome", chrome(32)))
    yellow = t("yellow", tex("punch_yellow", solid(YELLOW, 16, 3)))
    img, foot_uv = foot_art()
    foot = t("foot", tex("punch_foot", img))
    img, col_uv = column_art()
    col = t("column", tex("punch_column", img))
    img, dial_uv = dial_art()
    dial = t("dial", tex("punch_dial", img))
    img, side_uv = side_art()
    side = t("side", tex("punch_side", img))
    east_uv = [side_uv[2], side_uv[1], side_uv[0], side_uv[3]]
    # The foot: wide and deep, so the machine stands firm.
    m.box(-FOOT_HALF, 0, BACK, FOOT_HALF, FOOT, FOOT_FRONT, red,
          faces={"south": (foot, foot_uv), "west": (side, side_uv), "east": (side, east_uv)})
    m.box(-FOOT_HALF - 0.02, FOOT, BACK - 0.02, FOOT_HALF + 0.02, FOOT + 0.05, FOOT_FRONT + 0.02, steel)
    # The column.
    m.box(-HALF, FOOT + 0.05, BACK, HALF, DIAL[0], FRONT, dark, faces={"south": (col, col_uv)})
    # Yellow trims up the column's front edges.
    for x in (-HALF - 0.01, HALF - 0.03):
        m.box(x, FOOT + 0.05, FRONT - 0.02, x + 0.04, DIAL[0], FRONT + 0.02, yellow)
    # The hinge's bracket, a steel block the arm hangs from.
    m.box(-0.12, HINGE[0] - 0.08, FRONT - 0.01, 0.12, HINGE[0] + 0.05, HINGE[1] + 0.05, steel)
    # The dial: a deep box with the face on its front, an octagon outline from boxes turned 45 degrees at its corners.
    m.box(-DIAL_HALF, DIAL[0], BACK + 0.05, DIAL_HALF, DIAL[1], DIAL_Z, black, faces={"south": (dial, dial_uv)})
    m.box(-DIAL_HALF - 0.03, DIAL[1], BACK + 0.02, DIAL_HALF + 0.03, DIAL[1] + 0.04, DIAL_Z + 0.03, steel)
    m.box(-DIAL_HALF - 0.03, DIAL[0] - 0.04, BACK + 0.02, DIAL_HALF + 0.03, DIAL[0], DIAL_Z + 0.03, steel)
    for x in (-DIAL_HALF - 0.03, DIAL_HALF):
        m.box(x, DIAL[0], BACK + 0.02, x + 0.03, DIAL[1], DIAL_Z + 0.03, steel)
    # A crown of lamps over the dial.
    for k in range(7):
        x = -0.42 + k * 0.14
        m.box(x - 0.04, DIAL[1] + 0.04, DIAL_Z - 0.1, x + 0.04, DIAL[1] + 0.1, DIAL_Z - 0.02, yellow if k % 2 == 0 else red)
    m.save("punch_cabinet")


def pad():
    """The pad on its arm, hanging from the hinge (the model's centre): the arm goes forward, then down to a padded
    target facing the front."""
    m = Model(16)
    steel = m.t("steel", tex("punch_chrome", chrome(32)))
    img = Image.new("RGBA", (64, 64))
    d = ImageDraw.Draw(img)
    for y in range(64):
        k = 1.12 - 0.3 * y / 64
        d.line([(0, y), (64, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    for r, col in ((26, WHITE), (20, RED), (13, WHITE), (6, YELLOW)):
        d.ellipse([32 - r, 32 - r, 32 + r, 32 + r], fill=col + (255,))
    face = m.t("face", tex("punch_pad_face", img))
    leather = m.t("leather", tex("punch_pad", gloss(RED_DARK, 16, 4)))
    m.box(-0.03, -0.04, -0.03, 0.03, 0.04, 0.3, steel)  # forward from the hinge
    m.box(-0.03, -0.3, 0.24, 0.03, -0.04, 0.3, steel)  # down to the pad
    m.box(-0.21, -0.74, 0.22, 0.21, -0.26, 0.38, leather, faces={"south": face})
    m.box(-0.18, -0.71, 0.38, 0.18, -0.29, 0.41, leather, faces={"south": face})
    m.save("punch_pad")


if __name__ == "__main__":
    cabinet()
    pad()
    print("punch models written")
