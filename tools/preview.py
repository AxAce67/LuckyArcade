"""Draws the pack's models to a picture, to check how a machine looks without starting the game.

Run from the repository root: python3 tools/preview.py out.png name[@x,y,z[,scale[,rx]]] ...
Each name is a model in the bundled pack; @ puts its centre at a point of the machine's frame (blocks) and scales it
(models drawn at 8 pixels a block are shown at scale 2), and rx turns it about x in degrees. The view is from the front
and a little to the right and above; add --side for one from the right, --top from above, --back from behind.
Faces are drawn far to near, so overlapping ones may show a little wrong; it is for a look, not a proof.
"""
import json
import math
import os
import sys
from PIL import Image, ImageDraw

ROOT = "paper/src/main/resources/pack/assets/luckyarcade"
TEXTURES = {}


def texture(path):
    if path not in TEXTURES:
        name = path.split(":")[1]
        TEXTURES[path] = Image.open(os.path.join(ROOT, "textures", name + ".png")).convert("RGBA")
    return TEXTURES[path]


def rot(p, axis, deg, origin):
    a = math.radians(deg)
    x, y, z = (p[i] - origin[i] for i in range(3))
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        y, z = y * c - z * s, y * s + z * c
    elif axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


def corners(f, t, face):
    x0, y0, z0 = f
    x1, y1, z1 = t
    return {
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }[face]


def quads(name, at, scale, rx):
    model = json.load(open(os.path.join(ROOT, "models/item", name + ".json")))
    tex = model["textures"]
    out = []
    for e in model["elements"]:
        for face, spec in e["faces"].items():
            pts = corners(e["from"], e["to"], face)
            if "rotation" in e:
                r = e["rotation"]
                pts = [rot(p, r["axis"], r["angle"], r["origin"]) for p in pts]
            # Model pixels to blocks round the model's centre, then scaled, turned and put in place.
            world = []
            for p in pts:
                q = ((p[0] - 8) / 16 * scale, (p[1] - 8) / 16 * scale, (p[2] - 8) / 16 * scale)
                if rx:
                    q = rot(q, "x", rx, (0, 0, 0))
                world.append((q[0] + at[0], q[1] + at[1], q[2] + at[2]))
            key = spec["texture"].lstrip("#")
            out.append((world, texture(tex[key]), spec.get("uv", [0, 0, 16, 16])))
    return out


def view(p, yaw, pitch, dist, target):
    x, y, z = (p[i] - target[i] for i in range(3))
    a = math.radians(yaw)
    x, z = x * math.cos(a) - z * math.sin(a), x * math.sin(a) + z * math.cos(a)
    b = math.radians(pitch)
    y, z = y * math.cos(b) - z * math.sin(b), y * math.sin(b) + z * math.cos(b)
    return x, y, dist - z


def main():
    args = sys.argv[1:]
    out = args.pop(0)
    yaw, pitch = -25, 15
    if "--side" in args:
        args.remove("--side")
        yaw = -80
    if "--top" in args:
        args.remove("--top")
        yaw, pitch = -10, 60
    if "--back" in args:
        args.remove("--back")
        yaw = 155
    all_quads = []
    for a in args:
        name, _, place = a.partition("@")
        vals = [float(v) for v in place.split(",")] if place else []
        at = tuple(vals[:3]) if len(vals) >= 3 else (0, 1, 0)
        scale = vals[3] if len(vals) >= 4 else 1
        rx = vals[4] if len(vals) >= 5 else 0
        all_quads += quads(name, at, scale, rx)
    xs = [p[0] for q in all_quads for p in q[0]]
    ys = [p[1] for q in all_quads for p in q[0]]
    zs = [p[2] for q in all_quads for p in q[0]]
    target = ((min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2, (min(zs) + max(zs)) / 2)
    size = max(max(xs) - min(xs), max(ys) - min(ys), max(zs) - min(zs))
    dist = size * 1.5
    W = 900
    f = W * 0.95
    img = Image.new("RGBA", (W, W), (150, 190, 230, 255))
    ImageDraw.Draw(img).rectangle([0, W * 0.62, W, W], fill=(96, 140, 70, 255))
    drawn = []
    for world, tex, uv in all_quads:
        v = [view(p, yaw, pitch, dist, target) for p in world]
        # Facing away: not drawn.
        ax, ay = v[1][0] - v[0][0], v[1][1] - v[0][1]
        bx, by = v[3][0] - v[0][0], v[3][1] - v[0][1]
        pr = [(W / 2 + p[0] * f / p[2], W / 2 - p[1] * f / p[2]) for p in v]
        cross = (pr[1][0] - pr[0][0]) * (pr[3][1] - pr[0][1]) - (pr[1][1] - pr[0][1]) * (pr[3][0] - pr[0][0])
        if cross <= 0:
            continue
        depth = sum(p[2] for p in v) / 4
        drawn.append((depth, pr, tex, uv))
    drawn.sort(key=lambda d: -d[0])
    for depth, pr, tex, uv in drawn:
        u0, v0, u1, v1 = uv
        tw, th = tex.size
        sx0, sx1 = sorted((u0 * tw / 16, u1 * tw / 16))
        sy0, sy1 = sorted((v0 * th / 16, v1 * th / 16))
        crop = tex.crop((int(sx0), int(sy0), max(int(sx0) + 1, int(math.ceil(sx1))), max(int(sy0) + 1, int(math.ceil(sy1)))))
        if u0 > u1:
            crop = crop.transpose(Image.FLIP_LEFT_RIGHT)
        if v0 > v1:
            crop = crop.transpose(Image.FLIP_TOP_BOTTOM)
        x0 = max(0, int(min(p[0] for p in pr)) - 1)
        y0 = max(0, int(min(p[1] for p in pr)) - 1)
        x1 = min(W, int(max(p[0] for p in pr)) + 2)
        y1 = min(W, int(max(p[1] for p in pr)) + 2)
        if x1 <= x0 or y1 <= y0:
            continue
        cw, ch = crop.size
        local = [(p[0] - x0, p[1] - y0) for p in pr]
        coeffs = perspective(local, [(0, 0), (cw, 0), (cw, ch), (0, ch)])
        if coeffs is None:
            continue
        patch = crop.transform((x1 - x0, y1 - y0), Image.PERSPECTIVE, coeffs, Image.NEAREST)
        mask = Image.new("L", patch.size, 0)
        ImageDraw.Draw(mask).polygon(local, fill=255)
        alpha = Image.composite(patch.getchannel("A"), mask, mask)
        alpha = Image.eval(alpha, lambda a: a)
        m2 = Image.new("L", patch.size, 0)
        m2.paste(patch.getchannel("A"), mask=mask)
        img.paste(patch, (x0, y0), m2)
    img.convert("RGB").save(out)


def perspective(dst, src):
    """Coefficients for Image.transform: for each output pixel in dst's quad, where to read in src's."""
    import numpy as np
    A, B = [], []
    for (x, y), (u, v) in zip(dst, src):
        A.append([x, y, 1, 0, 0, 0, -u * x, -u * y])
        A.append([0, 0, 0, x, y, 1, -v * x, -v * y])
        B += [u, v]
    try:
        return list(np.linalg.solve(np.array(A, float), np.array(B, float)))
    except np.linalg.LinAlgError:
        return None


if __name__ == "__main__":
    main()
