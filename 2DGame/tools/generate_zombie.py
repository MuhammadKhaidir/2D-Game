#!/usr/bin/env python3
"""
Bikin src/Aset/zombie_sheet.png dari frame PLAYER (badan + baju), jadi gerakannya sama persis dengan player.
Sheet: sel 64x64 | baris: 0 down, 1 up, 2 left, 3 right | kolom: walk(6) | attack3(4) | attack4(4) | dead(3)
Jalankan dari folder 2DGame: python3 tools/generate_zombie.py
"""
import os
import numpy as np
from PIL import Image

ASET = os.path.join(os.path.dirname(__file__), "..", "src", "Aset")
DIRS = ["Front", "Back", "Left", "Right"]
SKIN = [(46, 66, 46), (74, 102, 66), (104, 134, 84), (134, 162, 104), (164, 188, 128)]
RAG  = [(30, 28, 30), (56, 48, 44), (82, 72, 58), (108, 98, 78)]
PANTS = [(24, 28, 44), (40, 48, 72), (58, 70, 98), (80, 94, 122)]
BLOOD, BLOOD_D, EYE = (122, 24, 28), (74, 14, 20), (255, 72, 48)


def load(name):
    return np.array(Image.open(os.path.join(ASET, name + ".png")).convert("RGBA"))


def ramp(rgb, table, lo, hi):
    lum = 0.3 * rgb[0] + 0.59 * rgb[1] + 0.11 * rgb[2]
    t = min(max((lum - lo) / (hi - lo), 0.0), 0.999)
    return table[int(t * len(table))]


def zombify(body_name, cloth_name, front, pants_only=False):
    body, cloth = load(body_name), load(cloth_name)
    out = body.copy()
    ys, xs = np.where(body[:, :, 3] > 0)
    top = ys.min()
    cx = int(np.median(xs[ys < top + 6]))      # tengah kepala: patokan luka biar gak loncat antar frame
    for y, x in zip(ys, xs):
        r, g, b = (int(v) for v in body[y, x, :3])
        if r > 225 and g > 225 and b > 225:    # putih mata
            out[y, x, :3] = EYE
        elif r + g + b > 90:                   # kulit (garis tepi gelap dibiarkan)
            out[y, x, :3] = ramp((r, g, b), SKIN, 60, 235)
    if pants_only:
        # celana = bagian baju di sisi kaki: diukur dari tengah baju merah, jadi jalan juga buat mayat rebahan
        c = cloth[:, :, :3].astype(int)
        solid = (cloth[:, :, 3] > 0) & (c.sum(axis=2) > 90)
        red = solid & (c[:, :, 0] > c[:, :, 1] + 30)
        if red.any() and (solid & ~red).any():
            mid = np.array(np.where(red)).mean(axis=1)
            axis = np.array(np.where(solid & ~red)).mean(axis=1) - mid
            axis /= np.linalg.norm(axis) or 1.0
    for y, x in zip(*np.where(cloth[:, :, 3] > 0)):
        if pants_only and red.any() and np.dot((y, x) - mid, axis) < 2.0:
            continue
        if pants_only and (not body_name.startswith("Char") or body_name.endswith("(1)")) and y < ys.max() - 8:
            continue                           # berdiri: celana mulai dari pinggang
        r, g, b = (int(v) for v in cloth[y, x, :3])
        if pants_only:                         # celana doang: buang baju merah, garis tepi baju & sepatu
            feet = y > ys.max() - 3 and not body_name.startswith("Char")
            if r > g + 30 or r + g + b <= 90 or feet:
                continue
            out[y, x] = (*ramp((r, g, b), PANTS, 40, 200), 255)
            continue
        if (x * 7 + y * 13) % 19 < 2 and r + g + b > 90:
            continue                           # baju bolong, kulit kelihatan
        out[y, x] = (*(ramp((r, g, b), RAG, 30, 210) if r + g + b > 90 else (r, g, b)), 255)
    wounds = [(3, 3, BLOOD), (4, 3, BLOOD), (4, 4, BLOOD_D), (-3, 19, BLOOD), (-2, 19, BLOOD_D), (-2, 20, BLOOD)]
    if front:
        wounds += [(-1, 11, BLOOD_D), (0, 11, BLOOD_D), (0, 12, BLOOD)]   # mulut berdarah
    for dx, dy, color in wounds:
        y, x = top + dy, cx + dx
        if 0 <= y < 64 and 0 <= x < 64 and out[y, x, 3] > 0 and int(out[y, x, :3].sum()) > 90:
            out[y, x, :3] = color
    return Image.fromarray(out)


def build(out_name, post=None, pants_only=False):
    sheet = Image.new("RGBA", (17 * 64, 4 * 64), (0, 0, 0, 0))
    for row, d in enumerate(DIRS):
        front = d == "Front"
        spec  = [(f"{d}Walk{i}", f"Cloth{d}Walk ({i})", front) for i in range(1, 7)]
        spec += [(f"{d} ({i})", f"BaseCloth{d} ({i})", front) for i in range(1, 9)]
        spec += [(f"Char{d}Dead ({i})", f"CharDead{d}Cloth ({i})", False) for i in range(1, 4)]
        for col, (body, cloth, mouth) in enumerate(spec):
            f = zombify(body, cloth, mouth, pants_only)
            if post:
                f = post(f, d, col >= 14)
            sheet.alpha_composite(f, (col * 64, row * 64))
    sheet.save(os.path.join(ASET, out_name))
    print("ok", out_name, sheet.size)


if __name__ == "__main__":
    build("zombie_sheet.png")
