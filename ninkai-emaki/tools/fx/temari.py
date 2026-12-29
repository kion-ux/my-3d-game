"""手毬の肌（忍法・千糸の手毬）。球の上で一本ずつ糸を引いて、正距円筒の一枚絵にする。
  py.sh tools/fx/temari.py [見本.png]
kiku=二極に菊かがり、asanoha=二十の三角に麻の葉、hosi=十二の星つむぎ。u=ぐるり v=下の極→上の極（FxDraw.sphere と同じ）"""
import math
import os
import sys

import numpy as np
from PIL import Image

W, H = 1024, 512
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/fx_mesh/temari')
R = np.random.default_rng(77)
hx = lambda s: np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float) / 255


def tama():
    u, v = np.meshgrid((np.arange(W) + .5) / W, 1 - (np.arange(H) + .5) / H)
    a, t = u * 2 * math.pi, (v - .5) * math.pi
    return np.stack([np.sin(a) * np.cos(t), np.sin(t), np.cos(a) * np.cos(t)], -1)


P = tama()


def ang(c):
    return np.arccos(np.clip(P @ (np.asarray(c, float) / np.linalg.norm(c)), -1, 1))


def ito(q, along, seed=0):
    """糸の丸み。q=糸を横切る座標（1で一本） along=糸に沿う座標（撚り目）"""
    f = q - np.floor(q)
    maru = np.sqrt(np.clip(1 - (2 * f - 1) ** 2, 0, 1))
    yori = .5 + .5 * np.sin((along * 1.0 + f * .9) * 2 * math.pi)
    return .34 + .60 * maru + .13 * yori * maru - .10 * (f > .86)


def jimaki(col, kage):
    """地巻き: 四方八方へ細く巻いた下糸"""
    c = np.zeros((H, W, 3))
    best = np.full((H, W), -1.)
    for i in range(46):
        n = R.normal(size=3)
        n /= np.linalg.norm(n)
        d = P @ n
        w = R.uniform(.05, .13)
        m = np.abs(d - R.uniform(-.7, .7)) < w
        rank = R.random()
        s = ito(d / .0105, np.arctan2(P @ np.cross(n, [.3, .5, .81]), P @ np.cross(n, [.7, -.4, .2])) * 26)
        e = m & (rank > best)
        best[e] = rank
        k = col * R.uniform(.86, 1.12) + (kage - col) * .15 * R.random()
        c[e] = (k * s[..., None])[e]
    e = best < 0
    c[e] = (col * ito(P[..., 1] / .0105, P[..., 0] * 20)[..., None])[e]
    return c


def oku(c, m, col, s):
    """糸を置く。まわりに細い影を落とす"""
    g = np.asarray(m, float)
    b = g.copy()
    for ax, n in ((0, 1), (1, 1), (0, 2), (1, 2)):
        b = np.maximum(b, np.maximum(np.roll(g, n, ax), np.roll(g, -n, ax)) * (.8 if n == 1 else .5))
    c *= (1 - .55 * np.clip(b - g, 0, 1))[..., None]
    c[m] = (col * s[..., None])[m] if col.ndim == 1 else (col * s[..., None])[m]


def giza(th, ph, n, sida, uchi, haba, iro, futo, seed=0):
    """千鳥かがり: 内(uchi)と外(uchi+sida)を行き来する糸を、外へ外へ重ねる → (範囲, 色, 丸み, 段)"""
    x = np.abs(((ph / (2 * math.pi) * n + seed) % 1) - .5) * 2          # 1=内の角 0=外の角
    t = th - uchi - sida * (1 - x)
    m = (t > 0) & (t < haba)
    k = np.floor(t / futo).astype(int)
    col = iro[np.clip((k * len(iro) // max(1, int(round(haba / futo)))), 0, len(iro) - 1)]
    return m, col, ito(t / futo, x * 7 * sida + k * .37), k


def kiku(c, pole, side, n, iroA, iroB, uchi, sida, haba, futo):
    """菊かがり。半目ずらした二組を、段ごとに上下を入れ替えて編む"""
    pole = np.asarray(pole, float) / np.linalg.norm(pole)
    e1 = np.cross(pole, side)
    e1 /= np.linalg.norm(e1)
    e2 = np.cross(pole, e1)
    th, ph = ang(pole), np.arctan2(P @ e2, P @ e1)
    A, B = giza(th, ph, n, sida, uchi, haba, iroA, futo), giza(th, ph, n, sida, uchi, haba, iroB, futo, .5)
    ue = (A[3] // 3 + (((ph / (2 * math.pi) * n * 2) // 1).astype(int))) % 2 == 0
    for (m, col, s, k), up in ((A, ~ue), (B, ue), (A, ue & B[0]), (B, ~ue & A[0])):
        oku(c, m & (up | True) if up is not None and False else m & up, col, s)
    # 芯の小さな輪
    for r, col in ((.030, iroA[-1]), (.058, iroB[0])):
        oku(c, np.abs(th - r) < .011, col, ito((th - r) / .022 + .5, ph * 5))
    return th, ph


def sen(c, a, b, futo, col, hon=1):
    """a から b へ大円に沿う糸を hon 本"""
    a, b = np.asarray(a, float) / np.linalg.norm(a), np.asarray(b, float) / np.linalg.norm(b)
    n = np.cross(a, b)
    L = math.acos(np.clip(a @ b, -1, 1))
    n /= np.linalg.norm(n)
    d, e = P @ n, np.cross(n, a)
    s = np.arctan2(P @ e, P @ a)
    m = (np.abs(d) < futo * hon / 2) & (s > -futo * .5) & (s < L + futo * .5)
    oku(c, m, col, ito(d / futo + hon / 2, s / futo * .35))


def nijuu():
    g = (1 + 5 ** .5) / 2
    v = np.array([(0, s, t * g) for s in (-1, 1) for t in (-1, 1)] + [(s, t * g, 0) for s in (-1, 1) for t in (-1, 1)] + [(t * g, 0, s) for s in (-1, 1) for t in (-1, 1)], float)
    v /= np.linalg.norm(v[0])
    q = math.atan2(1, g)       # 頂点のひとつを極へ
    M = np.array([[1, 0, 0], [0, math.cos(q), -math.sin(q)], [0, math.sin(q), math.cos(q)]])
    v = v @ M
    l = 2 * math.sin(.5 * math.acos(1 / 5 ** .5)) + .02
    E_ = [(i, j) for i in range(12) for j in range(i + 1, 12) if np.linalg.norm(v[i] - v[j]) < l]
    F = [(i, j, k) for i, j in E_ for k in range(j + 1, 12) if (i, k) in E_ and (j, k) in E_]
    return v, E_, F


def f_kiku():
    beni, kin, siro, moe, asagi, sumi = map(hx, ('b01c2c', 'f0b838', 'fff4dc', '6d9e3c', '3f8fa6', '3a0c1c'))
    c = jimaki(hx('8e1226'), sumi)
    # 地割りの金糸
    ph = np.arctan2(P[..., 0], P[..., 2])
    for i in range(8):
        a = i * math.pi / 8
        n = np.array([math.cos(a), 0, -math.sin(a)])
        d = P @ n
        oku(c, np.abs(d) < .008, kin, ito(d / .016 + .5, np.arcsin(P[..., 1]) * 30))
    for s in (1, -1):
        kiku(c, (0, s, 0), (0, 0, 1), 8, np.array([siro, siro, hx('ffc8c0'), hx('f07a70'), beni, kin]), np.array([kin, hx('f8d880'), moe, hx('3e6e30'), hx('24482a'), siro]), .10, .80, .30, .0145)
    th = np.arcsin(P[..., 1])
    # 帯: 幾筋もの糸に、金の千鳥
    m = np.abs(th) < .17
    k = np.floor((th + .17) / .0155).astype(int)
    iro = np.array([kin, hx('24304e'), hx('24304e'), asagi, siro, siro, asagi, hx('24304e'), hx('24304e'), hx('24304e'), hx('24304e'), hx('24304e'), hx('24304e'), asagi, siro, siro, asagi, hx('24304e'), hx('24304e'), hx('24304e'), hx('24304e'), kin])
    oku(c, m, iro[np.clip(k, 0, len(iro) - 1)], ito((th + .17) / .0155, ph * 28))
    x = np.abs(((ph / (2 * math.pi) * 32) % 1) - .5) * 2
    for s in (0, .5):
        x = np.abs(((ph / (2 * math.pi) * 32 + s) % 1) - .5) * 2
        d = th - (x - .5) * .24
        oku(c, np.abs(d) < .0125, kin, ito(d / .025 + .5, x * 5))
    return c


def f_asanoha():
    ai, kin, siro, momo, fuji = map(hx, ('1c2a5e', 'f2c04c', 'fff6e2', 'f28aa0', '9a78c8'))
    c = jimaki(hx('1a2656'), hx('0a0c22'))
    v, E_, F = nijuu()
    # 各三角を四つに割って、麻の葉を通す
    T = []
    for f in F:
        a, b, d = (v[i] for i in f)
        n = lambda x: x / np.linalg.norm(x)
        ab, bd, da = n(a + b), n(b + d), n(d + a)
        T += [(a, ab, da), (ab, b, bd), (da, bd, d), (ab, bd, da)]
    for t in T:
        g = sum(t) / np.linalg.norm(sum(t))
        for i in range(3):
            sen(c, t[i], g, .017, siro if i else momo, 1)
            m = t[i] + t[(i + 1) % 3]
            sen(c, g, m, .015, momo)
    for t in T:
        for i in range(3):
            sen(c, t[i], t[(i + 1) % 3], .018, kin, 1)
    for f in F:
        for i in range(3):
            sen(c, v[f[i]], v[f[(i + 1) % 3]], .017, hx('e2482e'), 3)
    for p in v:
        th = ang(p)
        for r, col in ((.02, kin), (.045, siro), (.070, hx('e2482e')), (.095, kin)):
            oku(c, np.abs(th - r) < .0125, col, ito((th - r) / .025 + .5, th * 0 + P[..., 0] * 30))
    return c


def f_hosi():
    kin, siro = hx('f6c448'), hx('fff4dc')
    c = jimaki(hx('4a1450'), hx('14061e'))
    v, E_, F = nijuu()
    for i, j in E_:
        sen(c, v[i], v[j], .013, kin, 2)
    for f in F:
        g = v[list(f)].sum(0)
        for i in f:
            sen(c, g, v[i], .012, hx('c88a2c'))
    kumi = [('fff4dc', 'ffc4c4', 'f4707c', 'c81e3c', '7e0e2c', 'f6c448'), ('fff4dc', 'ffe08a', 'f8a83c', 'e2602a', '96281c', 'fff4dc'), ('fff4dc', 'b8e4d8', '58b0a8', '1e7288', '143e62', 'f6c448'), ('fff4dc', 'e0c8f4', 'a884d8', '6a46a8', '38206c', 'f6c448'), ('fff4dc', 'dcec9c', '98c04c', '4c8a3c', '1e4e30', 'f6c448')]
    # 向かい合う花は同じ色
    iro, n = {}, 0
    for i in range(12):
        o = next(j for j in range(12) if v[i] @ v[j] < -.99)
        iro[i] = iro.get(o, n % 5)
        n += o not in iro
    for i in range(12):
        j = next(b if a == i else a for a, b in E_ if i in (a, b))
        side = v[j] - v[i] * (v[i] @ v[j])
        k = np.array([hx(s) for s in kumi[iro[i]]])
        kiku(c, v[i], np.cross(v[i], side), 5, k, k[[5, 0, 1, 2, 3, 4]], .045, .225, .285, .0125)
    return c


def f_maki(h=96, w=768):
    """体に巻きつく糸の束。色糸を十二筋、撚りを見せて並べる。帯の縁は数本ほつれる"""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    n = 14
    q = y / h * n + .10 * np.sin(x / w * 2 * math.pi * 3) + .06 * np.sin(x / w * 2 * math.pi * 7 + 1)
    k = np.clip(np.floor(q).astype(int), 0, n - 1)
    iro = np.array([hx(s) for s in ('fff4dc', 'f6c448', 'c81e3c', 'f4707c', 'fff4dc', '1e7288', '58b0a8', 'fff4dc', 'f6c448', '6a46a8', 'a884d8', 'fff4dc', 'c81e3c', 'f6c448')])
    c = iro[k] * ito(q, x / 11)[..., None]
    a = np.ones((h, w))
    for e, f in ((0, 0.), (1, 2.), (n - 2, 4.), (n - 1, 1.)):
        a[(k == e) & (np.sin(x / w * 2 * math.pi * 2 + f) + .6 * np.sin(x / w * 2 * math.pi * 5 + f * 2) > .75)] = 0
    return np.dstack([np.clip(c, 0, 1) ** .94, a])


def main():
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray((f_maki() * 255).astype(np.uint8)).save(f'{OUT}/maki.png', optimize=True)
    mi = []
    for na, f in (('kiku', f_kiku), ('asanoha', f_asanoha), ('hosi', f_hosi)):
        c = f()
        # 糸の浮きに合わせた、わずかな斑
        g = 1 + .05 * np.sin(P[..., 0] * 9 + P[..., 1] * 7) * np.cos(P[..., 2] * 8)
        im = Image.fromarray((np.clip(c * g[..., None], 0, 1) ** .94 * 255).astype(np.uint8))
        q = im.quantize(256, dither=Image.Dither.NONE).convert('RGBA')
        q.quantize(256).save(f'{OUT}/{na}.png', optimize=True)
        mi.append(np.asarray(im))
        print(na, os.path.getsize(f'{OUT}/{na}.png') // 1024, 'KB')
    if len(sys.argv) > 1:   # 見本: 球に貼って上と横から
        N = 360
        y, x = np.mgrid[1:-1:N * 1j, -1:1:N * 1j]
        z = np.sqrt(np.clip(1 - x * x - y * y, 0, 1))
        rows = []
        for t in (.12, .75, 1.5):
            ct, st = math.cos(t), math.sin(t)
            Y, Z = y * ct + z * st, z * ct - y * st
            u = (np.arctan2(x, Z) / (2 * math.pi)) % 1
            w = np.arcsin(np.clip(Y, -1, 1)) / math.pi + .5
            li = np.clip(.45 + .6 * (x * -.4 + y * .6 + z * .65), 0, 1.2)
            rows.append(np.concatenate([np.where((x * x + y * y < 1)[..., None], m[np.clip(((1 - w) * H).astype(int), 0, H - 1), np.clip((u * W).astype(int), 0, W - 1)] * li[..., None], 40) for m in mi], 1))
        Image.fromarray(np.clip(np.concatenate(rows, 0), 0, 255).astype(np.uint8)).save(sys.argv[1])


main()
