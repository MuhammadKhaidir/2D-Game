#!/usr/bin/env python3
"""
Zombie berotot (tier atas): frame zombie biasa, tanpa baju (celana doang), badan & lengan dilebarin + garis otot.
Jalankan dari folder 2DGame: python3 tools/generate_zombie_berotot.py
"""
import numpy as np
from PIL import Image

from generate_zombie import SKIN, build

HEAD_H = 12                                   # tinggi kepala di frame player (kepala gak ikut dibesarin)
LINE = (58, 80, 52)


def buff(img, direction, dead):
    a = np.array(img)
    ys, xs = np.where(a[:, :, 3] > 0)
    top, bottom = ys.min(), ys.max()
    cx = int(np.median(xs[ys < top + 6]))
    out = np.zeros_like(a)
    for y in range(64):
        rel = y - top
        if dead:
            extra = 4                          # mayat rebahan: tebalin rata
        elif rel < HEAD_H:
            extra = 0
        elif rel < HEAD_H + 6:
            extra = 8                          # bahu + dada
        elif y > bottom - 6:
            extra = 2                          # betis / kaki
        else:
            extra = 5                          # perut + paha
        x = 0
        while x < 64:
            if a[y, x, 3] == 0:
                x += 1
                continue
            end = x
            while end < 64 and a[y, end, 3] > 0:
                end += 1
            w = end - x
            e = extra if w > 2 else 0
            start = x - e // 2
            for i in range(w + e):             # garis tepi tetap 1 px, cuma bagian dalam yang dilebarin
                if i == 0:
                    src = x
                elif i == w + e - 1:
                    src = end - 1
                else:
                    src = x + 1 + int((i - 0.5) * (w - 2) / (w + e - 2)) if w > 2 else x
                if 0 <= start + i < 64:
                    out[y, start + i] = a[y, src]
            x = end

    if not dead:                               # garis otot, cuma ditimpa di atas kulit
        n = top + HEAD_H
        if direction == "Front":
            pts = [(dx, n + 3) for dx in (-4, -3, -2, -1, 1, 2, 3, 4)]        # bawah dada
            pts += [(0, n + i) for i in range(1, 8)]                          # garis tengah
            pts += [(dx, n + 5) for dx in (-2, -1, 1, 2)]                     # sixpack
        elif direction == "Back":
            pts = [(0, n + i) for i in range(0, 7)] + [(-4, n + 2), (-3, n + 3), (3, n + 3), (4, n + 2)]
        else:
            s = 1 if direction == "Right" else -1
            pts = [(s * dx, n + 3) for dx in (1, 2, 3)]
        skin = {c for c in SKIN[1:]}
        for dx, y in pts:
            x = cx + dx
            if 0 <= x < 64 and 0 <= y < 64 and tuple(int(v) for v in out[y, x, :3]) in skin and out[y, x, 3]:
                out[y, x, :3] = LINE
    return Image.fromarray(out)


if __name__ == "__main__":
    build("zombie_berotot_sheet.png", post=buff, pants_only=True)
