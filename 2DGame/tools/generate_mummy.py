#!/usr/bin/env python3
"""
Sprite mummy dari frame badan PLAYER (jalan, serang ke-3 / ke-4, mati): seluruh badan dililit perban.
Layout sheet sama dengan zombie_sheet.png. Jalankan dari folder 2DGame: python3 tools/generate_mummy.py
"""
import os
import numpy as np
from PIL import Image

from generate_zombie import ASET, DIRS, load, ramp

WRAP = [(96, 82, 58), (142, 126, 92), (180, 164, 124), (210, 196, 156), (232, 222, 188)]
GAP, HOLE, EYE = (104, 88, 62), (40, 30, 24), (90, 255, 190)


def mummify(name, direction):
    a = load(name)
    out = a.copy()
    ys, xs = np.where(a[:, :, 3] > 0)
    top, bottom = ys.min(), ys.max()
    cx = int(np.median(xs[ys < top + 6]))
    eyes = []
    for y, x in zip(ys, xs):
        r, g, b = (int(v) for v in a[y, x, :3])
        if r > 225 and g > 225 and b > 225:
            eyes.append((y, x))
        if r + g + b <= 90:
            continue                                        # garis tepi
        color = ramp((r, g, b), WRAP, 60, 235)
        dx, dy = x - cx, y - top
        if (dy * 3 + (dx if (dy // 6) % 2 else -dx)) % 9 < 3:   # sela lilitan, arahnya selang-seling
            color = GAP
        out[y, x, :3] = color
    if not name.startswith("Char"):                          # celah gelap di muka, matanya nyala
        for ey in {y for y, _ in eyes}:
            row = [x for y, x in eyes if y == ey]
            for x in range(min(row) - 2, max(row) + 3):
                if a[ey, x, 3] > 0 and int(a[ey, x, :3].sum()) > 90:
                    out[ey, x, :3] = HOLE
        for y, x in eyes:
            out[y, x, :3] = EYE
        # ujung perban lepas, menjuntai di sisi belakang badan
        hip = bottom - 9
        row = np.where(a[hip, :, 3] > 0)[0]
        if len(row):
            side = 1 if direction == "Left" else -1
            edge = row.max() if side > 0 else row.min()
            for i, (away, down) in enumerate(((1, 0), (2, 1), (2, 2), (1, 3), (1, 4), (2, 5))):
                x, y = edge + side * away, hip + down
                if 0 <= x < 64:
                    out[y, x] = (*WRAP[3 if i % 3 else 1], 255)
    return Image.fromarray(out)


sheet = Image.new("RGBA", (17 * 64, 4 * 64), (0, 0, 0, 0))
for row, d in enumerate(DIRS):
    names  = [f"{d}Walk{i}" for i in range(1, 7)]
    names += [f"{d} ({i})" for i in range(1, 9)]
    names += [f"Char{d}Dead ({i})" for i in range(1, 4)]
    for col, n in enumerate(names):
        sheet.alpha_composite(mummify(n, d), (col * 64, row * 64))
sheet.save(os.path.join(ASET, "mummy_sheet.png"))
print("ok", sheet.size)
