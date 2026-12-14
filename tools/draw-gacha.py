"""Builds the capsule machine's models in the bundled resource pack: the machine (a stand on chrome legs, a base with
the handle, the coin slot and the prize door, a clear case with chamfered chrome corners packed two thirds full of
capsules, a domed lid with a CAPSULE header), its handle, and a capsule in each colour.

Run from the repository root: python3 tools/draw-gacha.py
Needs Pillow (10.1 or newer). Uses the helpers in draw-crane.py.

Layout is the machine's frame in blocks, as in GachaMachine.java: x to its right, y up, z out of its front. The machine
is drawn at 16 pixels a block round (0, CAB_Y, 0) and shown at scale 1. The handle is drawn round its axle, a capsule
round its middle.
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

# As in GachaMachine.java.
HALF, BACK, FRONT = 0.42, -0.42, 0.42
LEGS = 0.34  # the stand's top, where the base starts
BASE_TOP = 1.14
STRIP = (1.0, 1.1)  # the price strip across the top of the base's front (a text display shows on it)
CASE = (1.2, 1.86)
CASE_HALF = 0.38
HEAP = 0.38  # how high the capsules are packed in the case
LID = 1.9
HANDLE_Y = 0.8
CHUTE = (0.44, 0.64)  # the prize door, bottom and top
TRAY_Z = 0.6
COIN_X = 0.27
CAB_Y = 1.1
CAP_R = 0.068

RED = (226, 40, 52)
RED_DARK = (150, 20, 32)
WHITE = (246, 246, 248)
YELLOW = (255, 210, 60)
BLACK = (14, 14, 18)
# Capsule colours by tier, as in GachaMachine.java.
TIERS = {"white": (236, 236, 240), "blue": (60, 140, 255), "purple": (170, 80, 230), "gold": (255, 196, 40),
         "rainbow": None}
# How often each shows in the case (as the odds, roughly).
LOOKS = (("white", 45), ("blue", 30), ("purple", 15), ("gold", 7), ("rainbow", 3))


def front_art():
    """The base's front: glossy red with a soft white wave, a plate round the handle, the prize door below, the coin
    slot on a chrome plate to the right, a dark strip at the top for the price."""
    w, h = 2 * HALF, BASE_TOP - LEGS
    img, d, (pw, ph), uv = picture(w, h, 512)
    for y in range(int(ph)):
        k = 1.15 - 0.35 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    sx = pw / w

    def px(x):
        return (x + HALF) * sx

    def py(y):
        return (BASE_TOP - y) * sx

    # A white wave low across the front.
    # The price strip.
    d.rounded_rectangle([px(-HALF + 0.04), py(STRIP[1]), px(HALF - 0.04), py(STRIP[0])], radius=8, fill=(20, 16, 24, 255),
                        outline=YELLOW + (255,), width=3)
    # The handle's plate: chrome, with arrows round it.
    cx, cy, r = px(-0.04), py(HANDLE_Y), 0.17 * sx
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(206, 208, 216, 255), outline=(120, 122, 132, 255), width=4)
    d.ellipse([cx - r * 0.7, cy - r * 0.7, cx + r * 0.7, cy + r * 0.7], outline=(160, 162, 172, 255), width=2)
    for k in range(3):
        a = math.radians(60 - k * 120)
        ax, ay = cx + r * 1.22 * math.cos(a), cy - r * 1.22 * math.sin(a)
        d.polygon([(ax - 7, ay - 9), (ax + 9, ay), (ax - 7, ay + 9)], fill=YELLOW + (255,))
    # The coin plate on the right.
    x0, x1, y0, y1 = px(COIN_X - 0.08), px(COIN_X + 0.08), py(HANDLE_Y + 0.12), py(HANDLE_Y - 0.12)
    d.rounded_rectangle([x0, y0, x1, y1], radius=8, fill=(196, 198, 206, 255), outline=(110, 112, 122, 255), width=3)
    d.rounded_rectangle([(x0 + x1) / 2 - 4, y0 + 14, (x0 + x1) / 2 + 4, y0 + 50], radius=3, fill=(16, 16, 20, 255))
    d.ellipse([(x0 + x1) / 2 - 9, y1 - 30, (x0 + x1) / 2 + 9, y1 - 12], fill=RED_DARK + (255,))
    # The prize door: a dark opening under a clear flap, framed in yellow.
    dx0, dx1 = px(-0.2), px(0.12)
    d.rounded_rectangle([dx0 - 6, py(CHUTE[1]) - 6, dx1 + 6, py(CHUTE[0]) + 6], radius=14, fill=YELLOW + (255,))
    d.rounded_rectangle([dx0, py(CHUTE[1]), dx1, py(CHUTE[0])], radius=10, fill=(16, 14, 20, 255))
    d.rectangle([dx0 + 6, py(CHUTE[1]) + 6, dx1 - 6, py(CHUTE[1]) + 22], fill=(170, 200, 230, 120))
    return img, uv


def side_art():
    w, h = FRONT - BACK, BASE_TOP - LEGS
    img, d, (pw, ph), uv = picture(w, h, 256)
    for y in range(int(ph)):
        k = 1.15 - 0.35 * y / ph
        d.line([(0, y), (pw, y)], fill=tuple(min(255, int(c * k)) for c in RED) + (255,))
    # Capsules drawn on the side.
    rnd = random.Random(9)
    for _ in range(7):
        x, y, r = rnd.uniform(25, pw - 25), rnd.uniform(25, ph - 25), rnd.uniform(12, 20)
        col = TIERS[rnd.choice(("blue", "purple", "gold", "white"))]
        d.pieslice([x - r, y - r, x + r, y + r], 180, 360, fill=col + (255,))
        d.pieslice([x - r, y - r, x + r, y + r], 0, 180, fill=WHITE + (255,))
        d.line([(x - r, y), (x + r, y)], fill=(120, 120, 130, 255), width=2)
    return img, uv


def header_art():
    """The header on the lid: white, CAPSULE in red with capsules either side."""
    w, h = 0.64, 0.14
    img, d, (pw, ph), uv = picture(w, h, 512)
    d.rounded_rectangle([0, 0, pw - 1, ph - 1], radius=int(ph * 0.4), fill=WHITE + (255,), outline=RED_DARK + (255,), width=4)
    f = font(int(ph * 0.66))
    t = "CAPSULE"
    tw = d.textlength(t, font=f)
    d.text(((pw - tw) / 2, ph * 0.1), t, font=f, fill=RED + (255,))
    for x, col in ((ph * 0.6, TIERS["blue"]), (pw - ph * 0.6, TIERS["gold"])):
        r = ph * 0.3
        d.pieslice([x - r, ph / 2 - r, x + r, ph / 2 + r], 180, 360, fill=col + (255,))
        d.pieslice([x - r, ph / 2 - r, x + r, ph / 2 + r], 0, 180, fill=(220, 220, 228, 255))
    return img, uv


def rainbow(size=32):
    img = Image.new("RGBA", (size, size))
    cols = [(255, 70, 70), (255, 160, 40), (255, 230, 60), (80, 220, 90), (60, 160, 255), (170, 90, 240)]
    for y in range(size):
        c = cols[y * len(cols) // size]
        for x in range(size):
            img.putpixel((x, y), c + (255,))
    return img


def cap_tex(colour, pale=False):
    """A capsule's half: the colour, glossy, a bright highlight. {pale}: the see-through-looking top, the colour mixed
    with white."""
    if colour is not None and pale:
        colour = tuple(int(c * 0.45 + 255 * 0.55) for c in colour)
    img = rainbow() if colour is None else gloss(colour, 16, 11)
    img = img.resize((16, 16))
    d = ImageDraw.Draw(img)
    d.rectangle([3, 3, 6, 5], fill=(255, 255, 255, 255))
    return img


def capsule_boxes(m, x, y, z, r, top, bottom, band, turn=0):
    """A capsule round (x, y, z), nearly round: a box and the same box turned 45 degrees, coloured top, white bottom,
    a band where they close, little caps top and bottom. {turn} turns all of it about y (22.5 at most each way, so
    capsules in a heap don't all line up)."""
    rot = ("y", turn, (x, y, z)) if turn else None
    # Two boxes crossed, one long in x and one in z: together an octagon, round enough at this size.
    for wx, wz in ((r, r * 0.62), (r * 0.62, r)):
        m.box(x - wx, y + 0.003, z - wz, x + wx, y + r * 0.92, z + wz, top, rot=rot)
        m.box(x - wx, y - r * 0.92, z - wz, x + wx, y - 0.003, z + wz, bottom, rot=rot)
    m.box(x - r - 0.004, y - 0.005, z - r * 0.62, x + r + 0.004, y + 0.005, z + r * 0.62, band, rot=rot)
    m.box(x - r * 0.62, y - 0.005, z - r - 0.004, x + r * 0.62, y + 0.005, z + r + 0.004, band, rot=rot)
    m.box(x - r * 0.62, y + r * 0.92, z - r * 0.62, x + r * 0.62, y + r * 1.12, z + r * 0.62, top)
    m.box(x - r * 0.62, y - r * 1.12, z - r * 0.62, x + r * 0.62, y - r * 0.92, z + r * 0.62, bottom)


def heap():
    """Where the capsules lie in the case: layers packed side by side, each layer set into the gaps of the one under
    it, up to HEAP, the top layer thinner and higher in the middle."""
    rnd = random.Random(21)
    out = []
    step = CAP_R * 2 + 0.012
    inner = CASE_HALF - CAP_R - 0.015
    y = CASE[0] + 0.012 + CAP_R * 1.1
    layer = 0
    while y < CASE[0] + HEAP:
        off = step / 2 if layer % 2 else 0
        n = int((2 * inner - off) / step) + 1
        for i in range(n):
            for j in range(n):
                x = -inner + off + i * step + rnd.uniform(-0.01, 0.01)
                z = -inner + off + j * step + rnd.uniform(-0.01, 0.01)
                if abs(x) > inner or abs(z) > inner:
                    continue
                top_layer = y + step * 0.8 >= CASE[0] + HEAP
                if top_layer and math.hypot(x, z) > inner * (0.95 - 0.3 * rnd.random()):
                    continue
                out.append((x, y + rnd.uniform(-0.008, 0.008), z))
        y += step * 0.78
        layer += 1
    return out


def machine():
    m = Model(16, 0, CAB_Y, 0, oy=8)
    t = m.t
    red = t("red", tex("gacha_red", gloss(RED, 16, 2)))
    white = t("white", tex("gacha_white", gloss(WHITE, 16, 3)))
    steel = t("steel", tex("gacha_chrome", chrome(32)))
    black = t("black", tex("gacha_black", solid(BLACK, 16, 2)))
    gl = t("glass", tex("gacha_glass", glass(32), clear=True))
    img, front_uv = front_art()
    front = t("front", tex("gacha_front", img))
    img, side_uv = side_art()
    side = t("side", tex("gacha_side", img))
    img, header_uv = header_art()
    header = t("header", tex("gacha_header", img))
    band = t("band", tex("gacha_band", solid((200, 200, 210), 16, 2)))
    tops = {name: t("top_" + name, tex("gacha_top_" + name, cap_tex(colour, True))) for name, colour in TIERS.items()}
    bottoms = {name: t("cap_" + name, tex("gacha_cap_" + name, cap_tex(colour))) for name, colour in TIERS.items()}
    east_uv = [side_uv[2], side_uv[1], side_uv[0], side_uv[3]]

    # The stand: a dark foot, four chrome legs, a chrome ring under the base.
    m.box(-HALF + 0.02, 0, BACK + 0.02, HALF - 0.02, 0.05, FRONT - 0.02, black)
    for x in (-HALF + 0.05, HALF - 0.11):
        for z in (BACK + 0.05, FRONT - 0.11):
            m.box(x, 0.05, z, x + 0.06, LEGS, z + 0.06, steel)
    m.box(-HALF + 0.05, 0.16, BACK + 0.07, HALF - 0.05, 0.19, BACK + 0.1, steel)
    m.box(-HALF + 0.05, 0.16, FRONT - 0.1, HALF - 0.05, 0.19, FRONT - 0.07, steel)
    m.box(-HALF, LEGS - 0.03, BACK, HALF, LEGS, FRONT, steel)
    # The base.
    m.box(-HALF, LEGS, BACK, HALF, BASE_TOP, FRONT, red,
          faces={"south": (front, front_uv), "west": (side, side_uv), "east": (side, east_uv)})
    # The prize door: set in, a flap over its top, a tray in front.
    m.box(-0.2, CHUTE[0], FRONT - 0.12, 0.12, CHUTE[1], FRONT + 0.001, black, skip=("south",))
    m.box(-0.22, CHUTE[0] - 0.05, FRONT, 0.14, CHUTE[0], TRAY_Z + 0.02, steel)
    m.box(-0.22, CHUTE[0], TRAY_Z, 0.14, CHUTE[0] + 0.06, TRAY_Z + 0.02, steel)
    for x in (-0.22, 0.12):
        m.box(x, CHUTE[0], FRONT, x + 0.02, CHUTE[0] + 0.06, TRAY_Z, steel)
    # The coin slot's lip.
    m.box(COIN_X - 0.03, HANDLE_Y + 0.02, FRONT, COIN_X + 0.03, HANDLE_Y + 0.1, FRONT + 0.015, steel)
    # Chrome trim round the top of the base, the case's floor white.
    m.box(-HALF - 0.01, BASE_TOP, BACK - 0.01, HALF + 0.01, CASE[0], FRONT + 0.01, steel)
    m.box(-CASE_HALF, CASE[0], -CASE_HALF, CASE_HALF, CASE[0] + 0.012, CASE_HALF, white)
    # The case: four glass sides, chrome posts at the corners turned 45 degrees so the corners look cut.
    g = CASE_HALF
    m.box(-g, CASE[0], g - 0.004, g, CASE[1], g, gl, skip=("up", "down"))
    m.box(-g, CASE[0], -g, g, CASE[1], -g + 0.004, gl, skip=("up", "down"))
    m.box(-g, CASE[0], -g, -g + 0.004, CASE[1], g, gl, skip=("up", "down"))
    m.box(g - 0.004, CASE[0], -g, g, CASE[1], g, gl, skip=("up", "down"))
    for x in (-g, g):
        for z in (-g, g):
            m.box(x - 0.035, CASE[0], z - 0.035, x + 0.035, CASE[1], z + 0.035, steel, rot=("y", 45, (x, CASE[0], z)))
    # The capsules packed inside.
    rnd = random.Random(5)
    names = [n for n, k in LOOKS for _ in range(k)]
    for x, y, z in heap():
        turn = rnd.choice((0, 22.5, -22.5))
        look = rnd.choice(names)
        capsule_boxes(m, x, y, z, CAP_R, tops[look], bottoms[look], band, turn)
    # The lid: a chrome rim, a red dome in steps (each with a turned copy to round it), a white knob.
    m.box(-HALF - 0.01, CASE[1], -HALF - 0.01, HALF + 0.01, LID, HALF + 0.01, steel)
    for y0, y1, r in ((LID, LID + 0.08, 0.4), (LID + 0.08, LID + 0.15, 0.33), (LID + 0.15, LID + 0.2, 0.24),
                      (LID + 0.2, LID + 0.23, 0.14)):
        m.box(-r, y0, -r * 0.7, r, y1, r * 0.7, red)
        m.box(-r * 0.7, y0, -r, r * 0.7, y1 - 0.002, r, red)
    m.box(-0.05, LID + 0.23, -0.05, 0.05, LID + 0.29, 0.05, white)
    # The header, standing on the lid's front.
    m.box(-0.32, LID + 0.02, 0.36, 0.32, LID + 0.16, 0.39, white, faces={"south": (header, header_uv)})
    m.save("gacha_machine")


def handle():
    """The handle: a chrome hub with a bar across it ending in two big yellow knobs, turning about its axle (z, out of
    the front) at the centre."""
    m = Model(16)
    steel = m.t("steel", tex("gacha_chrome", chrome(32)))
    knob = m.t("knob", tex("gacha_knob", gloss((250, 210, 60), 16, 7)))
    m.box(-0.08, -0.08, 0, 0.08, 0.08, 0.03, steel)
    m.box(-0.06, -0.06, 0.03, 0.06, 0.06, 0.05, steel, rot=("z", 45, (0, 0, 0.04)))
    m.box(-0.15, -0.03, 0.03, 0.15, 0.03, 0.08, steel)
    for x in (-0.22, 0.13):
        m.box(x, -0.05, 0.015, x + 0.09, 0.05, 0.11, knob)
        m.box(x + 0.01, -0.04, 0.005, x + 0.08, 0.04, 0.12, knob, rot=("z", 45, (x + 0.045, 0, 0.06)))
    m.save("gacha_handle")


def capsule(name, colour):
    """A loose capsule, round its middle (for the ones that move: on top of the heap and the one that comes out)."""
    m = Model(16)
    top = m.t("top", tex("gacha_top_" + name, cap_tex(colour, True)))
    bottom = m.t("bottom", tex("gacha_cap_" + name, cap_tex(colour)))
    band = m.t("band", tex("gacha_band", solid((200, 200, 210), 16, 2)))
    capsule_boxes(m, 0, 0, 0, CAP_R, top, bottom, band)
    m.save("gacha_capsule_" + name)


if __name__ == "__main__":
    machine()
    handle()
    for name, colour in TIERS.items():
        capsule(name, colour)
    print("gacha models written, %d capsules in the case" % len(heap()))
