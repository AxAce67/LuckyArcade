"""Builds the crane game's models in the bundled resource pack: the cabinet, the bridge the claw runs on, the
trolley, the claw's head and one of its three arms.

Run from the repository root: python3 tools/draw-crane.py
Needs Pillow (10.1 or newer, for its built-in font). Writes model JSON and textures.

Layout is the machine's own frame, in blocks, as in CraneMachine.java: x to its right, y up, z out of its front
(players stand at +z). Models are seen from their south side (+z), which faces the front.

The cabinet is too big for a model at 16 pixels a block (models must fit within -16 to 32), so it is drawn at 8 a
block and shown at scale 2, its bottom centre on (0, 0, CAB_Z). The moving parts are drawn at 16 a block round their
own centre (8, 8, 8), which is where CraneMachine puts them: the arm's centre is its hinge.
"""
import json
import math
import os
import random
from PIL import Image, ImageDraw, ImageFont

ROOT = "paper/src/main/resources/pack/assets/luckyarcade"
MODELS = ROOT + "/models/item"
TEXTURES = ROOT + "/textures/item"
DISPLAY = {"fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}

# As in CraneMachine.java.
FLOOR = 0.8
CEILING = 2.05
CHUTE_X, CHUTE_Z, CHUTE = -0.55, -0.27, 0.4
BUTTON_1, BUTTON_2 = -0.2, 0.2
BUTTON_Z = 0.31
# The case: x from -HALF to HALF, z from BACK to FRONT.
HALF, BACK, FRONT = 0.95, -1.75, 0.15
GLASS_TOP = 2.25
ROOF_TOP = 2.8
DECK_FRONT = 0.42
CAB_Z = -0.675  # middle of the cabinet in z; CraneMachine puts the cabinet's bottom centre here

PINK = (236, 92, 150)
PINK_DARK = (176, 52, 104)
WHITE = (246, 244, 248)
YELLOW = (255, 206, 64)
CYAN = (70, 200, 236)
ORANGE = (255, 150, 40)
DARK = (34, 30, 40)


def font(size):
    return ImageFont.load_default(size=size)


def tex(name, img, clear=False):
    """Saves a texture. Unless it is meant to be see-through, any pixel drawn at all is made solid: a half-clear
    pixel would be a hole in the cabinet."""
    if not clear:
        img = img.copy()
        img.putalpha(img.getchannel("A").point(lambda v: 255 if v else 0))
    img.save(os.path.join(TEXTURES, name + ".png"))
    return "luckyarcade:item/" + name


class Model:
    """Elements in blocks, turned into model pixels: k pixels a block, (cx, cy, cz) in blocks at pixel (8, oy, 8)."""

    def __init__(self, k, cx=0.0, cy=0.0, cz=0.0, oy=8.0):
        self.k, self.c, self.oy = k, (cx, cy, cz), oy
        self.textures = {}
        self.elements = []

    def t(self, key, path):
        self.textures[key] = path
        return key

    def p(self, v, axis):
        base = 8 if axis != 1 else self.oy
        return round((v - self.c[axis]) * self.k + base, 3)

    def box(self, x0, y0, z0, x1, y1, z1, t, faces=None, skip=(), rot=None):
        """t: texture key for every face; faces: {face: key or (key, uv)} to override."""
        out = {}
        for n in ("north", "south", "east", "west", "up", "down"):
            if n in skip:
                continue
            f = (faces or {}).get(n, t)
            key, uv = (f, [0, 0, 16, 16]) if isinstance(f, str) else f
            out[n] = {"uv": list(uv), "texture": "#" + key}
        e = {"from": [self.p(x0, 0), self.p(y0, 1), self.p(z0, 2)], "to": [self.p(x1, 0), self.p(y1, 1), self.p(z1, 2)],
             "faces": out}
        if rot:
            axis, angle, origin = rot
            e["rotation"] = {"axis": axis, "angle": angle,
                             "origin": [self.p(origin[0], 0), self.p(origin[1], 1), self.p(origin[2], 2)]}
        for v in e["from"] + e["to"]:
            assert -16 <= v <= 32, e
        self.elements.append(e)

    def save(self, name):
        first = next(iter(self.textures.values()))
        model = {"textures": dict(self.textures, particle=first), "display": DISPLAY, "elements": self.elements}
        with open(os.path.join(MODELS, name + ".json"), "w") as f:
            json.dump(model, f, separators=(",", ":"))


# --- Textures ------------------------------------------------------------------------------------------

def solid(colour, size=16, noise=3, seed=1):
    img = Image.new("RGBA", (size, size))
    rnd = random.Random(seed)
    for y in range(size):
        for x in range(size):
            n = rnd.randint(-noise, noise)
            img.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in colour) + (255,))
    return img


def gloss(base, size=64, seed=1):
    """Lacquered paint: a soft light band from above and a little noise."""
    img = Image.new("RGBA", (size, size))
    rnd = random.Random(seed)
    for y in range(size):
        for x in range(size):
            t = y / (size - 1)
            k = 0.86 + 0.28 * math.exp(-((t - 0.25) ** 2) / 0.03)
            n = rnd.randint(-3, 3)
            img.putpixel((x, y), tuple(max(0, min(255, int(c * k + n))) for c in base) + (255,))
    return img


def chrome(size=32, vertical=False):
    img = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            t = (y if vertical else x) / (size - 1)
            v = int(150 + 100 * abs(math.sin(t * math.pi * 1.4 + 0.3)))
            img.putpixel((x, y), (v, v, min(255, v + 10), 255))
    return img


def glass(size=64, seed=1):
    """Clear: fully see-through but for a thin bright edge (no half-clear pixels, so things behind always show; no
    streaks either, which turn into steps when stretched over a big pane)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, size - 1, size - 1], outline=(220, 240, 255, 255))
    return img


def picture(w, h, size=256):
    """A blank picture w by h (any units) on the top of a square texture; returns it, a drawer and the uv."""
    if w >= h:
        pw, ph = size, max(1, round(size * h / w))
    else:
        pw, ph = max(1, round(size * w / h)), size
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    # "RGBA": half-clear colours blend over what is there, instead of punching holes in it.
    return img, ImageDraw.Draw(img, "RGBA"), (pw, ph), [0, 0, 16 * pw / size, 16 * ph / size]


def stars(d, box, colour, n, seed, r=(3, 7)):
    rnd = random.Random(seed)
    x0, y0, x1, y1 = box
    for _ in range(n):
        cx, cy, s = rnd.uniform(x0, x1), rnd.uniform(y0, y1), rnd.uniform(*r)
        pts = []
        for i in range(10):
            a = math.pi / 2 + i * math.pi / 5
            rr = s if i % 2 == 0 else s * 0.45
            pts.append((cx + rr * math.cos(a), cy - rr * math.sin(a)))
        d.polygon(pts, fill=colour)


def stripes(d, box, a, b, width, slant):
    x0, y0, x1, y1 = box
    i = 0
    for x in range(int(x0 - (y1 - y0)), int(x1), width):
        d.polygon([(x, y1), (x + width, y1), (x + width + slant, y0), (x + slant, y0)], fill=a if i % 2 == 0 else b)
        i += 1


def front_art():
    """The front of the cabinet under the glass: pink and white, the prize door on the left, a coin plate on the
    right, a line of stars."""
    w, h = 2 * HALF, FLOOR
    img, d, (pw, ph), uv = picture(w, h, 512)
    sx = pw / w
    d.rectangle([0, 0, pw, ph], fill=PINK + (255,))
    for y in range(ph):  # light from above
        k = 1.12 - 0.3 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in PINK) + (255,))
    d.rectangle([0, 0, pw, int(ph * 0.12)], fill=WHITE + (255,))
    d.rectangle([0, int(ph * 0.12), pw, int(ph * 0.15)], fill=PINK_DARK + (255,))
    d.rectangle([0, ph - int(ph * 0.08), pw, ph], fill=DARK + (255,))
    stars(d, (10, ph * 0.3, pw - 10, ph * 0.85), (255, 255, 255, 60), 22, 4)

    def px(x):
        return (x + HALF) * sx

    def py(y):
        return (FLOOR - y) * sx

    # The prize door: a dark opening with a clear flap and a yellow frame, "PRIZE" above it.
    x0, x1, y0, y1 = px(CHUTE_X - 0.2), px(CHUTE_X + 0.2), py(0.44), py(0.12)
    d.rounded_rectangle([x0 - 8, y0 - 8, x1 + 8, y1 + 8], radius=10, fill=YELLOW + (255,))
    d.rounded_rectangle([x0, y0, x1, y1], radius=6, fill=(14, 12, 18, 255))
    d.rectangle([x0 + 6, y0 + 6, x1 - 6, y0 + 10], fill=(90, 90, 110, 255))
    f = font(22)
    t = "PRIZE"
    tw = d.textlength(t, font=f)
    d.text(((x0 + x1) / 2 - tw / 2, y0 - 36), t, font=f, fill=WHITE + (255,), stroke_width=2, stroke_fill=PINK_DARK + (255,))
    # The coin plate on the right.
    cx0, cx1, cy0, cy1 = px(0.45), px(0.75), py(0.5), py(0.16)
    d.rounded_rectangle([cx0, cy0, cx1, cy1], radius=8, fill=(190, 192, 200, 255), outline=(120, 122, 130, 255), width=3)
    d.rectangle([(cx0 + cx1) / 2 - 3, cy0 + 16, (cx0 + cx1) / 2 + 3, cy0 + 44], fill=(20, 20, 24, 255))
    d.rounded_rectangle([cx0 + 16, cy1 - 44, cx1 - 16, cy1 - 14], radius=4, fill=(30, 30, 36, 255))
    return img, uv


def side_art(seed):
    w, h = -BACK + 0.2, FLOOR
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rectangle([0, 0, pw, ph], fill=PINK + (255,))
    stripes(d, (0, ph * 0.15, pw, ph * 0.9), PINK + (255,), (246, 120, 172, 255), 28, 24)
    d.rectangle([0, 0, pw, int(ph * 0.12)], fill=WHITE + (255,))
    d.rectangle([0, int(ph * 0.12), pw, int(ph * 0.15)], fill=PINK_DARK + (255,))
    d.rectangle([0, ph - int(ph * 0.08), pw, ph], fill=DARK + (255,))
    stars(d, (20, ph * 0.3, pw - 20, ph * 0.8), (255, 255, 255, 140), 9, seed, (5, 10))
    return img, uv


def deck_art():
    """The top of the control deck: a number in a ring beside each button, in the button's colour."""
    w, h = 1.24, DECK_FRONT - FRONT - 0.05
    img, d, (pw, ph), uv = picture(w, h, 256)
    d.rectangle([0, 0, pw, ph], fill=(40, 36, 48, 255))
    d.rectangle([0, 0, pw, 3], fill=(200, 200, 210, 255))
    sx = pw / w
    f = font(18)
    for bx, colour, label in ((BUTTON_1, CYAN, "1"), (BUTTON_2, ORANGE, "2")):
        cx = (bx + 0.62 - 0.17) * sx  # left of the button
        cy = ph * 0.55
        d.ellipse([cx - 11, cy - 11, cx + 11, cy + 11], outline=colour + (255,), width=3)
        tw = d.textlength(label, font=f)
        d.text((cx - tw / 2, cy - 11), label, font=f, fill=colour + (255,))
    return img, uv


def floor_art():
    """The floor inside: soft blue felt with dots, the chute's hole black."""
    w, d_ = 2 * (HALF - 0.02), FRONT - 0.02 - (BACK + 0.02)
    img, d, (pw, ph), uv = picture(w, d_, 256)
    rnd = random.Random(7)
    d.rectangle([0, 0, pw, ph], fill=(120, 190, 236, 255))
    for _ in range(900):
        x, y = rnd.randrange(pw), rnd.randrange(ph)
        v = rnd.randint(-14, 14)
        d.point((x, y), fill=(120 + v, 190 + v, 236 + v // 2, 255))
    for i in range(14):
        for j in range(14):
            if (i + j) % 2 == 0:
                cx, cy = (i + 0.5) * pw / 14, (j + 0.5) * ph / 14
                d.ellipse([cx - 3, cy - 3, cx + 3, cy + 3], fill=(255, 255, 255, 120))
    sx, sz = pw / w, ph / d_

    def px(x):
        return (x + HALF - 0.02) * sx

    def pz(z):
        return (z - (BACK + 0.02)) * sz

    d.rectangle([px(CHUTE_X - CHUTE / 2), pz(CHUTE_Z - CHUTE / 2), px(CHUTE_X + CHUTE / 2), pz(CHUTE_Z + CHUTE / 2)],
                fill=(10, 8, 14, 255))
    return img, uv


def back_art():
    """The back wall inside: a bright pattern that makes depth easy to read."""
    w, h = 2 * (HALF - 0.02), GLASS_TOP - FLOOR
    img, d, (pw, ph), uv = picture(w, h, 256)
    for y in range(ph):
        t = y / ph
        c = tuple(int(a * (1 - t) + b * t) for a, b in zip((255, 160, 210), (150, 110, 240)))
        d.line([(0, y), (pw, y)], fill=c + (255,))
    for i in range(0, pw + ph, 24):  # a grid of light lines, so the eye can measure the depth
        d.line([(i, 0), (i, ph)], fill=(255, 255, 255, 70), width=1)
    for j in range(0, ph, 24):
        d.line([(0, j), (pw, j)], fill=(255, 255, 255, 70), width=1)
    stars(d, (10, 10, pw - 10, ph - 10), (255, 255, 255, 170), 16, 9, (4, 9))
    return img, uv


def marquee_art():
    """The lit sign over the glass: a bright panel with bulbs round it. The words are a text display in front."""
    w, h = 2 * HALF + 0.04, ROOF_TOP - GLASS_TOP - 0.1
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(ph):
        t = y / ph
        c = tuple(int(a * (1 - t) + b * t) for a, b in zip((255, 120, 180), (200, 60, 140)))
        d.line([(0, y), (pw, y)], fill=c + (255,))
    d.rounded_rectangle([14, 10, pw - 15, ph - 11], radius=12, fill=(60, 16, 60, 255), outline=WHITE + (255,), width=3)
    n = 22
    for i in range(n):
        x = 8 + i * (pw - 16) / (n - 1)
        for y in (4, ph - 5):
            col = YELLOW if i % 2 == 0 else WHITE
            d.ellipse([x - 3, y - 3, x + 3, y + 3], fill=col + (255,))
    return img, uv


def roof_side_art():
    w, h = -BACK + 0.27, ROOF_TOP - GLASS_TOP - 0.1
    img, d, (pw, ph), uv = picture(w, h, 256)
    d.rectangle([0, 0, pw, ph], fill=PINK + (255,))
    for i in range(12):
        x = 6 + i * (pw - 12) / 11
        d.ellipse([x - 3, ph / 2 - 3, x + 3, ph / 2 + 3], fill=(YELLOW if i % 2 == 0 else WHITE) + (255,))
    return img, uv


def ceiling_art():
    """A light ceiling with a grid of small round lamps."""
    img = Image.new("RGBA", (64, 64), (226, 222, 232, 255))
    d = ImageDraw.Draw(img)
    for i in range(4):
        for j in range(4):
            cx, cy = 8 + i * 16, 8 + j * 16
            d.ellipse([cx - 3, cy - 3, cx + 3, cy + 3], fill=(255, 252, 220, 255), outline=(190, 186, 196, 255))
    return img


def chute_wall(text=True):
    """Clear plastic with a yellow top edge, and "GET!" on the one facing the players."""
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 63, 63], outline=(230, 240, 255, 255))
    d.rectangle([0, 0, 63, 7], fill=YELLOW + (255,))
    if not text:
        return img
    f = font(14)
    tw = d.textlength("GET!", font=f)
    d.text((32 - tw / 2, 24), "GET!", font=f, fill=(255, 80, 120, 255), stroke_width=1, stroke_fill=WHITE + (255,))
    return img


def button_top(colour, arrow):
    """A button's top: its colour, a highlight, and a white arrow ("right" or "back": back is the top of the
    texture, which faces the back of the machine)."""
    s = 64
    img = Image.new("RGBA", (s, s), colour + (255,))
    d = ImageDraw.Draw(img)
    light = tuple(min(255, c + 60) for c in colour) + (255,)
    d.ellipse([6, 6, 30, 22], fill=light)
    white = (255, 255, 255, 255)
    if arrow == "right":
        d.rectangle([14, 28, 36, 36], fill=white)
        d.polygon([(34, 18), (52, 32), (34, 46)], fill=white)
    else:
        d.rectangle([28, 28, 36, 50], fill=white)
        d.polygon([(18, 30), (32, 12), (46, 30)], fill=white)
    return img


# --- Cabinet ---------------------------------------------------------------------------------------------

def cabinet():
    m = Model(8, 0, 0, CAB_Z, oy=0)
    t = m.t
    body = t("body", tex("crane_body", gloss(PINK, 32, 3)))
    white = t("white", tex("crane_white", gloss(WHITE, 32, 4)))
    dark = t("dark", tex("crane_dark", solid(DARK, 16, 2)))
    steel = t("steel", tex("crane_chrome", chrome(32)))
    steel_v = t("steel_v", tex("crane_chrome_v", chrome(32, vertical=True)))
    glass_k = t("glass", tex("crane_glass", glass(64), clear=True))
    img, front_uv = front_art()
    front = t("front", tex("crane_front", img))
    img, side_uv = side_art(5)
    side = t("side", tex("crane_side", img))
    img, deck_uv = deck_art()
    deck = t("deck", tex("crane_deck", img))
    img, floor_uv = floor_art()
    floor = t("floor", tex("crane_floor", img))
    img, back_uv = back_art()
    back = t("back", tex("crane_back", img))
    img, marquee_uv = marquee_art()
    marquee = t("marquee", tex("crane_marquee", img))
    img, roof_side_uv = roof_side_art()
    roof_side = t("roof_side", tex("crane_roof_side", img))
    ceiling = t("ceiling", tex("crane_ceiling", ceiling_art()))
    chute = t("chute", tex("crane_chute", chute_wall(), clear=True))
    chute_side = t("chute_side", tex("crane_chute_side", chute_wall(False), clear=True))

    # Lower cabinet, with a dark kick plate.
    m.box(-HALF, 0.05, BACK, HALF, FLOOR, FRONT + 0.05, body,
          faces={"south": (front, front_uv), "east": (side, side_uv), "west": (side, side_uv)})
    m.box(-HALF + 0.02, 0, BACK + 0.02, HALF - 0.02, 0.05, FRONT + 0.03, dark)
    # A white band round the top of the cabinet, under the glass.
    # (Below the case floor, so the felt, the chute's hole and the claw's mark on it show.)
    m.box(-HALF - 0.01, FLOOR - 0.06, BACK - 0.01, HALF + 0.01, FLOOR - 0.002, FRONT + 0.06, white)
    # The control deck sticking out in front, its two dome buttons on top.
    # (Thin, so it doesn't hide the prize door and the coin plate under it.)
    m.box(-0.62, FLOOR - 0.08, FRONT + 0.05, 0.62, FLOOR - 0.02, DECK_FRONT, dark, faces={"up": (deck, deck_uv)})
    m.box(-0.63, FLOOR - 0.085, DECK_FRONT - 0.01, 0.63, FLOOR - 0.015, DECK_FRONT + 0.01, steel)
    # The chrome rings the buttons sit in (the buttons are their own models, so they can be pressed in and lit).
    for bx in (BUTTON_1, BUTTON_2):
        for r in (0, 45):
            m.box(bx - 0.08, FLOOR - 0.02, BUTTON_Z - 0.08, bx + 0.08, FLOOR + 0.005, BUTTON_Z + 0.08, steel,
                  rot=("y", r, (bx, FLOOR, BUTTON_Z)) if r else None)
    # The case: floor, back wall, the glass, four posts.
    m.box(-HALF + 0.02, FLOOR, BACK + 0.02, HALF - 0.02, FLOOR + 0.01, FRONT - 0.02, floor,
          faces={"up": (floor, floor_uv)}, skip=("down",))
    m.box(-HALF + 0.02, FLOOR, BACK, HALF - 0.02, GLASS_TOP, BACK + 0.02, body,
          faces={"south": (back, back_uv)})
    m.box(-HALF, FLOOR, FRONT - 0.01, HALF, GLASS_TOP, FRONT, glass_k, skip=("up", "down", "east", "west"))
    for x in (-HALF, HALF - 0.01):
        m.box(x, FLOOR, BACK, x + 0.01, GLASS_TOP, FRONT, glass_k, skip=("up", "down", "north", "south"))
    for x in (-HALF - 0.02, HALF - 0.04):
        for z in (BACK - 0.02, FRONT - 0.04):
            m.box(x, FLOOR, z, x + 0.06, GLASS_TOP, z + 0.06, steel_v)
    # Roof: a chrome band, the sign box with its bulbs, a light panel underneath.
    m.box(-HALF - 0.02, GLASS_TOP, BACK - 0.02, HALF + 0.02, GLASS_TOP + 0.1, FRONT + 0.08, steel,
          faces={"down": ceiling})
    m.box(-HALF - 0.02, GLASS_TOP + 0.1, BACK - 0.02, HALF + 0.02, ROOF_TOP, FRONT + 0.1, body,
          faces={"south": (marquee, marquee_uv), "east": (roof_side, roof_side_uv), "west": (roof_side, roof_side_uv),
                 "up": white})
    # Rails the bridge runs on, along each side.
    for x in (-HALF + 0.05, HALF - 0.09):
        m.box(x, CEILING + 0.07, BACK + 0.04, x + 0.04, CEILING + 0.11, FRONT - 0.04, steel)
    # The chute: clear walls on its two inner sides with a yellow top, round the hole in the floor.
    x0, x1 = CHUTE_X - CHUTE / 2, CHUTE_X + CHUTE / 2
    z0, z1 = CHUTE_Z - CHUTE / 2, CHUTE_Z + CHUTE / 2
    m.box(x1, FLOOR, z0, x1 + 0.015, FLOOR + 0.24, z1, chute_side, skip=("up", "down"))
    m.box(x0, FLOOR, z0 - 0.015, x1 + 0.015, FLOOR + 0.24, z0, chute_side, faces={"south": chute}, skip=("up", "down"))
    m.save("crane_cabinet")


# --- Moving parts ----------------------------------------------------------------------------------------

def bridge():
    """The bar across the case that runs back and forth on the rails, the trolley running along it."""
    m = Model(16)
    steel = m.t("steel", tex("crane_chrome", chrome(32)))
    dark = m.t("dark", tex("crane_dark", solid(DARK, 16, 2)))
    m.box(-HALF + 0.04, -0.025, -0.035, HALF - 0.04, 0.025, 0.035, steel)
    for x in (-HALF + 0.04, HALF - 0.1):  # the wheel blocks on each rail
        m.box(x, -0.04, -0.06, x + 0.06, 0.05, 0.06, dark)
    m.save("crane_bridge")


def trolley():
    m = Model(16)
    yellow = m.t("yellow", tex("crane_yellow", gloss(YELLOW, 32, 6)))
    dark = m.t("dark", tex("crane_dark", solid(DARK, 16, 2)))
    steel = m.t("steel", tex("crane_chrome", chrome(32)))
    m.box(-0.1, -0.05, -0.08, 0.1, 0.05, 0.08, yellow)
    m.box(-0.06, 0.05, -0.05, 0.06, 0.08, 0.05, dark)  # the motor on top
    m.box(-0.03, -0.08, -0.03, 0.03, -0.05, 0.03, steel)  # where the cable comes out
    m.save("crane_trolley")


def head():
    """The claw's body: a round hub (two boxes at 45 degrees), a dome cap, a ring the arms hang from."""
    m = Model(16)
    yellow = m.t("yellow", tex("crane_yellow", gloss(YELLOW, 32, 6)))
    steel = m.t("steel", tex("crane_chrome", chrome(32)))
    white = m.t("white", tex("crane_white", gloss(WHITE, 32, 4)))
    for r in (0, 45):
        m.box(-0.07, -0.04, -0.07, 0.07, 0.05, 0.07, yellow, rot=("y", r, (0, 0, 0)) if r else None)
    m.box(-0.05, 0.05, -0.05, 0.05, 0.08, 0.05, white)
    m.box(-0.025, 0.08, -0.025, 0.025, 0.1, 0.025, steel)
    for r in (0, 45):
        m.box(-0.085, -0.07, -0.085, 0.085, -0.04, 0.085, steel, rot=("y", r, (0, 0, 0)) if r else None)
    m.save("crane_head")


def arm():
    """One arm, hanging from its hinge at the centre; +z is outwards. It bends in at the tip, with a rubber pad."""
    m = Model(16)
    steel = m.t("steel", tex("crane_chrome_v", chrome(32, vertical=True)))
    dark = m.t("dark", tex("crane_dark", solid(DARK, 16, 2)))
    yellow = m.t("yellow", tex("crane_yellow", gloss(YELLOW, 32, 6)))
    m.box(-0.025, -0.025, -0.025, 0.025, 0.025, 0.025, yellow)  # the hinge
    m.box(-0.012, -0.2, -0.012, 0.012, -0.01, 0.012, steel)
    m.box(-0.014, -0.29, -0.012, 0.014, -0.18, 0.012, steel, rot=("x", 45, (0, -0.19, 0)))
    m.box(-0.02, -0.3, -0.11, 0.02, -0.26, -0.07, dark)  # the pad, where the tip ends
    m.save("crane_arm")


def button(n, colour, arrow):
    """A round arcade button (an octagon of two boxes) with a dome, its base on the centre (8, 8, 8)."""
    m = Model(16)
    top = m.t("top", tex("crane_button_%d" % n, button_top(colour, arrow)))
    side = m.t("side", tex("crane_button_%d_side" % n, gloss(colour, 16, 8)))
    for r in (0, 45):  # the second a hair lower, so the two tops don't flicker
        m.box(-0.065, 0, -0.065, 0.065, 0.04 if r == 0 else 0.039, 0.065, side, rot=("y", r, (0, 0, 0)) if r else None)
    m.box(-0.052, 0.04, -0.052, 0.052, 0.058, 0.052, side, faces={"up": top})
    m.save("crane_button_%d" % n)


def mark():
    """The mark on the floor under the claw: a red ring with a cross, the rest see-through (no half-clear pixels)."""
    s = 64
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    red = (235, 40, 70, 255)
    d.ellipse([4, 4, s - 5, s - 5], outline=red, width=5)
    d.rectangle([s // 2 - 2, 14, s // 2 + 1, s - 15], fill=red)
    d.rectangle([14, s // 2 - 2, s - 15, s // 2 + 1], fill=red)
    m = Model(16)
    k = m.t("mark", tex("crane_mark", img, clear=True))
    m.box(-0.1, 0, -0.1, 0.1, 0.002, 0.1, k, skip=("north", "south", "east", "west", "down"))
    m.save("crane_mark")


if __name__ == "__main__":
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    cabinet()
    bridge()
    trolley()
    head()
    arm()
    mark()
    button(1, CYAN, "right")
    button(2, ORANGE, "back")
    print("crane models written")
