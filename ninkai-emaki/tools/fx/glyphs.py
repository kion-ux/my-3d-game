#!/usr/bin/env python3
"""印と系統の漢字を、手で打った筆順データから筆文字として描く。フォントは使わない。

出力: textures/fx/glyph.png + glyph.json（8x4コマ、1コマ128px）。
FORMATS.md §5 の ramp 形式。B(侵食の順番)に筆順を入れてあるので、erode を 1→0 に動かすと書き順どおりに現れる。
並びは GLYPHS の順。Java 側 FxGlyph.ORDER と必ず揃える。
"""
import json
import pathlib
import sys

import numpy as np
from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/ninkai/textures/fx"
N, SS = 128, 3

# 1画 = 点列(0..100 の枠、y は下向き) + 筆の種類
#   h=横画 v=縦画(止め) n=縦画(抜き) l=左払い r=右払い d=点 k=はね で終わる画
G = {
"子": ["h 25,18 73,17 48,39", "k 48,38 54,60 52,89 37,80", "h 9,53 91,50"],
"丑": ["v 24,21 73,20 67,82", "v 42,21 36,83", "h 17,51 84,49", "h 8,84 93,82"],
"寅": ["d 50,3 51,14", "d 15,17 12,32", "l 16,19 87,18 78,32", "h 28,34 73,33", "v 28,46 29,77", "v 28,47 74,45 73,77", "v 50,34 50,75",
       "h 29,60 73,60", "h 29,75 73,75", "l 38,80 32,88 15,97", "r 62,80 72,87 87,97"],
"卯": ["l 42,10 32,18 18,22", "k 20,21 20,67 43,55", "l 41,26 39,60 13,95", "k 58,18 87,17 85,71 73,65", "n 58,17 58,97"],
"辰": ["h 18,13 85,12", "l 20,14 20,50 7,94", "h 33,30 77,29", "h 28,46 91,45", "k 41,47 41,91 60,79", "l 84,53 75,62 62,68", "r 54,46 67,73 95,92"],
"巳": ["v 22,18 77,17 75,49", "h 24,47 75,47", "k 23,18 22,76 32,88 82,88 88,69"],
"午": ["l 37,6 30,22 14,39", "h 30,24 82,23", "h 8,55 93,52", "n 54,24 54,98"],
"未": ["h 23,28 79,27", "h 9,50 92,48", "v 50,4 50,96", "l 48,51 34,71 8,89", "r 52,51 66,71 95,88"],
"申": ["v 21,24 23,71", "v 21,25 80,23 78,71", "h 23,46 79,46", "h 23,68 78,68", "n 50,3 50,99"],
"酉": ["h 11,13 90,12", "v 17,34 19,94", "v 17,35 85,33 83,94", "l 40,14 39,42 28,60", "k 60,14 60,50 66,57 78,53", "h 31,70 71,70", "h 20,89 82,89"],
"戌": ["h 17,27 89,25", "l 21,27 21,60 7,96", "h 31,50 51,49", "k 56,5 62,55 88,93 92,73", "l 83,41 66,70 37,95", "d 71,5 83,16"],
"亥": ["d 49,3 52,15", "h 9,24 91,23", "k 48,26 27,47 56,45", "l 64,37 43,62 13,79", "l 79,49 53,78 19,98", "r 55,71 72,82 91,97"],
"合": ["l 50,4 33,29 5,47", "r 50,5 68,29 96,46", "h 32,47 69,46", "v 25,60 28,95", "v 25,61 76,59 73,95", "h 28,90 73,90"],
"封": ["h 11,20 52,19", "v 31,5 31,44", "h 5,45 57,43", "h 12,63 51,62", "v 31,46 31,88", "h 5,91 57,84", "h 58,32 97,31", "k 82,6 82,91 69,83", "d 63,47 70,62"],
"解": ["l 24,3 18,14 6,27", "l 21,14 42,13 32,28", "l 16,30 16,66 5,95", "k 16,31 47,30 46,91 37,87", "h 17,48 45,48", "h 17,65 45,65", "n 31,31 31,84",
       "k 56,12 93,11 89,41 79,37", "l 73,12 67,30 53,43", "l 63,47 60,55 53,63", "h 60,59 94,58", "h 51,75 99,74", "n 77,46 77,98"],
"爆": ["d 7,34 12,49", "l 39,27 36,36 31,44", "l 22,8 22,50 3,94", "r 24,55 32,68 41,82", "v 54,5 55,31", "v 54,6 87,5 86,31", "h 55,18 86,18", "h 55,30 86,30",
       "h 48,43 94,42", "v 61,34 61,54", "v 80,34 80,54", "h 42,56 99,54", "l 58,57 52,66 43,73", "r 83,57 90,65 99,71", "k 70,60 70,96 62,90",
       "d 52,73 58,79", "l 62,82 55,88 45,94", "l 89,69 85,74 79,78", "r 76,78 86,86 97,93"],
"忍": ["k 24,12 74,11 67,50 55,44", "l 47,12 41,32 17,52", "d 30,30 42,41", "d 18,65 10,85", "k 34,57 38,84 52,92 77,88 75,72", "d 48,55 57,68", "d 78,59 93,77"],
"止": ["v 52,6 52,86", "h 54,43 84,41", "v 24,38 24,86", "h 5,89 95,87"],
"無": ["l 28,5 22,17 9,31", "h 24,18 87,17", "h 15,41 85,40", "v 28,20 29,65", "v 44,20 44,65", "v 60,20 60,65", "v 76,20 75,65", "h 5,66 95,65",
       "d 18,76 7,96", "d 38,76 43,92", "d 58,76 65,92", "d 78,74 94,94"],
"火": ["d 17,33 26,53", "l 82,27 76,40 66,51", "l 50,6 48,50 8,94", "r 50,50 66,74 96,93"],
"風": ["l 19,10 19,54 5,96", "k 19,11 81,9 82,68 94,93 97,72", "l 64,17 52,24 34,28", "v 31,40 32,63", "v 31,41 69,40 68,63", "h 33,61 68,61", "v 50,25 50,84",
       "h 27,87 73,82", "d 62,71 76,90"],
"雷": ["h 22,7 79,6", "d 12,21 7,39", "l 12,22 91,20 84,37", "v 50,8 50,46", "d 26,30 39,33", "d 24,41 37,44", "d 62,30 77,32", "d 62,41 77,44",
       "v 23,54 25,96", "v 23,55 77,54 75,96", "v 50,55 50,91", "h 25,73 75,73", "h 25,92 75,92"],
"土": ["h 21,39 79,37", "v 50,6 50,86", "h 7,89 93,87"],
"水": ["k 50,5 50,94 37,84", "l 11,35 41,32 9,80", "l 86,20 74,34 60,43", "r 53,40 70,66 96,85"],
"木": ["h 9,32 91,30", "v 50,4 50,97", "l 48,33 34,60 6,82", "r 52,33 68,60 95,81"],
"影": ["v 13,5 14,29", "v 13,6 51,5 50,29", "h 14,17 50,17", "h 14,28 50,28", "d 31,30 34,38", "h 5,41 61,39", "v 16,50 17,69", "v 16,51 51,50 50,69", "h 17,68 50,68",
       "k 33,69 33,97 24,91", "l 18,76 14,84 6,93", "d 46,76 59,91", "l 91,6 80,21 65,32", "l 93,33 81,50 65,62", "l 97,60 82,82 61,97"],
"氷": ["k 50,5 50,94 37,84", "d 21,12 34,27", "l 11,42 39,39 8,82", "l 86,23 74,36 60,45", "r 53,42 70,67 96,86"],
"砂": ["h 7,16 47,14", "l 29,16 22,38 6,62", "v 20,46 21,86", "v 20,47 43,46 42,86", "h 21,83 42,83", "v 72,4 72,59", "l 57,25 54,38 47,52", "d 84,20 95,45", "l 93,47 77,78 45,97"],
}
GLYPHS = list("子丑寅卯辰巳午未申酉戌亥合封解爆忍止無火風雷土水木影氷砂")


def spline(p, corner):
    """角はほぼ直線、払いは滑らかに"""
    p = np.array(p, float)
    out = []
    n = len(p)
    if corner or n < 3:
        for a, b in zip(p[:-1], p[1:]):
            k = max(2, int(np.hypot(*(b - a)) * 2))
            out += [a + (b - a) * t for t in np.linspace(0, 1, k, endpoint=False)]
    else:
        q = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
        for i in range(1, n):
            a, b, c, d = q[i - 1:i + 3]
            k = max(2, int(np.hypot(*(c - b)) * 2))
            for t in np.linspace(0, 1, k, endpoint=False):
                out.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    out.append(p[-1])
    return np.array(out)


def width(kind, t, w):
    if kind == "h":
        return w * (0.62 + 0.42 * np.exp(-(t / 0.10) ** 2) + 0.62 * np.exp(-((t - 0.95) / 0.10) ** 2))
    if kind == "v":
        return w * (0.92 + 0.35 * np.exp(-(t / 0.08) ** 2) + 0.25 * np.exp(-((t - 1) / 0.07) ** 2))
    if kind == "n":
        return w * (1.0 + 0.3 * np.exp(-(t / 0.08) ** 2)) * np.clip((1.03 - t) / 0.35, 0.05, 1)
    if kind == "l":
        return w * (1.12 + 0.25 * np.exp(-(t / 0.08) ** 2)) * np.clip((1.02 - t) / 0.62, 0.06, 1) ** 0.8
    if kind == "r":
        return w * np.where(t < 0.74, 0.34 + 1.35 * (t / 0.74) ** 1.4, 1.69 * np.clip((1.01 - t) / 0.27, 0.05, 1))
    if kind == "d":
        return w * (0.35 + 1.25 * np.sin(np.pi * np.clip(t * 0.78 + 0.08, 0, 1)) ** 0.8)
    return w * (0.95 + 0.3 * np.exp(-(t / 0.07) ** 2)) * np.clip((1.02 - t) / 0.17, 0.08, 1)


def draw(ch, rng):
    S = N * SS
    strokes = [(s.split()[0], [tuple(map(float, q.split(","))) for q in s.split()[1:]]) for s in G[ch]]
    base = 11.8 - 0.32 * min(len(strokes), 19)
    ink = np.zeros((S, S))
    heat = np.zeros((S, S))
    order = np.zeros((S, S))
    yy, xx = np.mgrid[0:S, 0:S]
    lens = [len(spline(p, k in "hvk")) for k, p in strokes]
    total, done = sum(lens), 0
    for (kind, pts), ln in zip(strokes, lens):
        path = spline(pts, kind in "hvk")
        # 手の震え
        path = path + np.stack([np.interp(np.arange(len(path)), np.linspace(0, len(path), 6), rng.normal(0, 0.55, 6)) for _ in range(2)], 1)
        t = np.linspace(0, 1, len(path))
        w = width(kind, t, base) * 0.5
        px = path * (S * 0.86 / 100) + S * 0.07
        w = w * (S * 0.86 / 100)
        # 毛筋: 筆を横切る位置ごとに濃さが違い、画の終わりほど掠れる
        hair = np.convolve(rng.random(64), [0.25, 0.5, 0.25], "same")
        dry = rng.uniform(0.45, 0.95)
        best = np.full((S, S), 9e9)
        for i in range(0, len(px)):
            j = min(i + 1, len(px) - 1)
            r = w[i]
            x0, y0 = px[i]
            lo = lambda v: max(0, int(v - r - 3))
            hi = lambda v: min(S, int(v + r + 4))
            sl = (slice(lo(y0), hi(y0)), slice(lo(x0), hi(x0)))
            dx, dy = xx[sl] - x0, yy[sl] - y0
            # 45度に寝かせた楕円の筆先
            u, v = (dx + dy) * 0.7071, (dy - dx) * 0.7071
            d = np.sqrt((u / 0.80) ** 2 + (v / 1.08) ** 2)
            a, b = px[max(0, j - 2)], px[j]
            tx, ty = b - a
            tl = np.hypot(tx, ty) or 1
            cross = np.clip((dx * -ty + dy * tx) / tl / max(r, 1), -1, 1)
            h = hair[((cross * 0.5 + 0.5) * 63).astype(int)]
            cov = d <= r
            thin = np.clip((t[i] - 0.35) / 0.65, 0, 1) * dry * (0 if kind == "d" else 1)
            solid = cov & (h > thin * 0.62)
            ink[sl] = np.where(solid, 1, ink[sl])
            near = np.where(cov, d / max(r, 1), 9)
            upd = cov & (near < best[sl])
            best[sl] = np.where(upd, near, best[sl])
            heat[sl] = np.where(upd, 0.95 - 0.5 * near ** 2 + (h - 0.5) * 0.35, heat[sl])
            order[sl] = np.where(cov & (order[sl] == 0), 1 - 0.92 * (done + i) / total, order[sl])
        done += ln
    # 筆を置いた所の飛沫
    for k, (kind, pts) in enumerate(strokes):
        if rng.random() < 0.45:
            c = np.array(pts[0 if rng.random() < .5 else -1]) * (S * 0.86 / 100) + S * 0.07 + rng.normal(0, S * 0.035, 2)
            m = (xx - c[0]) ** 2 + (yy - c[1]) ** 2 < (S * rng.uniform(0.004, 0.010)) ** 2
            ink[m] = 1
            heat[m] = 0.6
            order[m] = np.maximum(order[m], 0.08 + 0.9 * (1 - (k + .5) / len(strokes)))
    f = lambda a: a.reshape(N, SS, N, SS).mean((1, 3))
    A = f(ink)
    k = np.maximum(A, 1e-4)
    H, O = f(heat * ink) / k, f(order * ink) / k
    A = np.where(A > 0.42, 1, np.where(A > 0.2, 0.5, 0))
    img = np.zeros((N, N, 4))
    m = A > 0
    img[..., 0] = np.where(m, np.clip(H, 0.12, 1), 0)
    img[..., 2] = np.where(m, np.clip(O, 0.05, 1), 0)
    img[..., 3] = A
    return (img * 255).round().astype(np.uint8)


def main():
    rng = np.random.default_rng(20241)
    sheet = np.zeros((4 * N, 8 * N, 4), np.uint8)
    for i, ch in enumerate(GLYPHS):
        sheet[i // 8 * N:i // 8 * N + N, i % 8 * N:i % 8 * N + N] = draw(ch, rng)
    Image.fromarray(sheet).save(OUT / "glyph.png", optimize=True)
    (OUT / "glyph.json").write_text(json.dumps({"cols": 8, "rows": 4, "frames": 32, "fps": 20, "loop": False, "mode": "ramp", "filter": "nearest"}))
    if len(sys.argv) > 1:  # 下見用: 和紙に墨で刷る
        a = sheet[..., 3:] / 255
        c = np.array([0x14, 0x13, 0x18]) + sheet[..., :1] / 255 * 40
        Image.fromarray((np.array([0xE9, 0xDE, 0xC4]) * (1 - a) + c * a).astype(np.uint8)).save(sys.argv[1])


if __name__ == "__main__":
    main()
