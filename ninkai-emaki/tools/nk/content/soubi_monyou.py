"""属性の羽織の織り柄。体の模型(soubi_haori.py)と裾の布(tools/items/soubi_nuno.py)が同じ式で塗るので、柄は肩から裾まで続く。

座標は 1px 単位で、s=背の中心から脇を回って前の襟先までの距離（本人の右が正）、y=地面からの高さ。
ひと筆ずつの線(stroke)を置き、画素ごとに一番近い線を選ぶ。線の上には「光の走る位相」を持たせ、発光の絵を何枚も作って、糸の上を光が流れるように見せる。
"""
import math

import numpy as np

from ..paint import noise, ramp, rgb
from .. import paint as P

P.PALETTE.update({
    'ha_homura': (0x1A0A10, 0x4A1218, 0x8C2A22), 'ha_homura2': (0x7A1C10, 0xD8541A, 0xFFB04A), 'ito_homura': (0xA84A12, 0xF2A83A, 0xFFF0B8),
    'ha_mio': (0x0E1638, 0x1E3A78, 0x4478B4), 'ha_mio2': (0x1C5A92, 0x4AA2C8, 0xA8E4EC), 'ito_mio': (0x7AA8CC, 0xC8E4F0, 0xFFFFFF),
    'ha_hayate': (0x5C7A6C, 0xA4C0AC, 0xE2EEDC), 'ha_hayate2': (0x2C5A48, 0x4E8C6C, 0x8CC09C), 'ito_hayate': (0x1E4A3C, 0x2E6A52, 0x5E9C7C),
    'ha_ikazuchi': (0x140E2A, 0x33265E, 0x66509A), 'ha_ikazuchi2': (0x2A2050, 0x54448C, 0x8E7CC4), 'ito_ikazuchi': (0xC09A3A, 0xF4DC78, 0xFFFDE4),
    'ha_iwao': (0x2A1E18, 0x5A4430, 0x927250), 'ha_iwao2': (0x4A3824, 0x86683E, 0xC0A06A), 'ito_iwao': (0x8C7238, 0xD2B468, 0xF6E8B4),
})
ELS = ('homura', 'mio', 'hayate', 'ikazuchi', 'iwao')
KANJI = dict(zip(ELS, '火水風雷土'))
GLOW = {'homura': (0xC83208, 0xFFA030, 0xFFF0B0), 'mio': (0x1450B0, 0x38B4F0, 0xD8FAFF), 'hayate': (0x1E8A5A, 0x7CECB0, 0xF0FFE8),
        'ikazuchi': (0x6A4AE0, 0xF0D870, 0xFFFFF0), 'iwao': (0x7A4A10, 0xD89A38, 0xFFE8A0)}
FRAMES = 12
# 火の舌: (中心, 根の高さ, 丈, 幅)。裾から立つ列と、袖口と腰から立つ列
SHITA = ((0.6, .4, 15.5, 2.5), (-4.6, 0, 12.5, 2.2), (5.6, -.6, 13.5, 2.3), (-9.4, .2, 14, 2.4), (10.2, 0, 11.5, 2.1), (-14, 0, 10, 1.8), (14.6, .4, 12.5, 2.0),
         (-2.6, 11.4, 8.6, 1.6), (3.9, 11.8, 10.4, 1.9), (-6.6, 12.6, 10.2, 1.8), (8.2, 12.6, 9.0, 1.8), (-11.6, 12.8, 8.0, 1.7), (12.4, 12.4, 10.2, 1.7), (-16, 12.6, 9, 1.6), (17, 12.6, 7.5, 1.6))


def _path(fn, n=60):
    t = np.linspace(0, 1, n)
    x, y = fn(t)
    return np.stack([x, y, t], 1)


def _strokes(el):
    """[(点(n,3)=s,y,位相), 太さ(根元, 先), 位相の始め]"""
    out = []
    r = np.random.default_rng(sum(map(ord, el)))
    if el == 'homura':
        # 裾から立つ火の舌。先が互い違いに巻く
        for i, (cx, base, h, w) in enumerate(SHITA):
            k = 1 if i % 2 else -1
            for e in (1, -1):
                out.append((_path(lambda t: (cx + k * (1.5 * np.sin(t * 3.4) * t + .9 * t * t) + e * w * (1 - t) ** .75 * (1 + .25 * np.sin(t * 7)), base + h * t)), (.34, .24), i * .13))
            out.append((_path(lambda t: (cx + k * (1.3 * np.sin(t * 3.2) * t + .2) , base + h * .62 * t)), (.22, .14), i * .13 + .3))
    elif el == 'mio':
        # 観世水。三筋ずつ束ねた流れと、所々の渦
        for j in range(8):
            y0 = 1.6 + j * 3.1
            for q in range(3):
                d = q * .82
                out.append((_path(lambda t: (-17 + 34 * t, y0 + d + 1.15 * np.sin(t * 9.4 + j * 1.9) * (1 - .16 * q)), 200), (.27 if q == 1 else .2, .2), j * .37 + q * .08))
        for cx, cy in ((-3.2, 16.6), (6.6, 9.6), (-9.6, 7.0), (12.4, 18.0), (2.2, 3.2), (-13.2, 20.4)):
            out.append((_path(lambda t: (cx + 1.9 * t ** .8 * np.cos(t * 13), cy + 1.25 * t ** .8 * np.sin(t * 13)), 90), (.24, .24), cx * .1))
    elif el == 'hayate':
        # 吹き抜ける風。長い筋の先が巻く
        for i in range(12):
            y0 = 1.5 + i * 2.15
            x0, ln, cr, sg = -16 + (i * 7.3) % 15, 9 + (i * 3.7) % 7, 1.0 + (i % 3) * .42, 1 if i % 2 else -1

            def f(t):
                a = np.clip(t / .62, 0, 1)
                b = np.clip((t - .62) / .38, 0, 1)
                x = x0 + ln * a
                y = y0 + .9 * np.sin(a * 3.2 + i)
                ang = b * 8.2
                rr = cr * (1 - .72 * b)
                ye = y0 + .9 * math.sin(3.2 + i)
                return np.where(b > 0, x0 + ln + rr * np.sin(ang), x), np.where(b > 0, ye + sg * (cr - rr * np.cos(ang)), y)
            out.append((_path(f, 120), (.16, .36), i * .21))
            out.append((_path(lambda t: (x0 + 14 + 8 * t, y0 + .7 + .5 * np.sin(t * 4 + i)), 50), (.12, .2), i * .21 + .45))
    elif el == 'ikazuchi':
        # 肩から裾へ落ちる稲妻と枝
        for i, x0 in enumerate((-14.6, -10.4, -6.0, -1.8, 2.8, 7.2, 11.6, 15.4)):
            pts, x, y, sg = [], x0, 25.8 + (i % 3) * .7, 1 if i % 2 else -1
            while y > -.5:                              # 長い斜めと、短い返し。角を立てる
                pts.append((x, y))
                x += sg * r.uniform(1.6, 2.3)
                y -= r.uniform(2.7, 3.6)
                pts.append((x, y))
                x -= sg * r.uniform(.9, 1.3)
                y -= r.uniform(-.15, .1)
                if (x - x0) * sg > .9:
                    sg = -sg
            p = np.array(pts)
            seg = np.concatenate([np.linspace(p[a], p[a + 1], 9)[:-1] for a in range(len(p) - 1)])
            out.append((np.concatenate([seg, np.linspace(0, 1, len(seg))[:, None]], 1), (.36, .2), i * .37))
            for b in range(3, len(p) - 2, 6):
                q = p[b]
                d = 1 if (b // 5 + i) % 2 else -1
                br = np.array([q, q + (d * 1.2, -1.2), q + (d * .7, -1.25), q + (d * 1.9, -2.7)])
                sg2 = np.concatenate([np.linspace(br[a], br[a + 1], 7) for a in range(3)])
                out.append((np.concatenate([sg2, np.linspace(b / len(p), b / len(p) + .2, len(sg2))[:, None]], 1), (.2, .1), i * .37))
    else:
        # 重なる山の稜線
        for j in range(9):
            x = np.linspace(-17.5, 17.5, 420)
            y = ridge(x, j)
            see = np.all([y > ridge(x, q) + .05 for q in range(j)] or [x == x], 0)
            t = (x + 17.5) / 35
            out.append((np.stack([x, y, t], 1)[see], (.24, .24), j * .19))
            for q in np.arange(-17 + (j % 2) * .9, 17, 1.9):       # 山肌の皺
                y0 = float(ridge(np.array(q), j))
                if all(y0 - .5 > ridge(np.array(q), z) + .3 for z in range(j)):
                    d = .5 if (q * 7) % 2 < 1 else -.5
                    out.append((np.stack([q + d * np.linspace(0, 1, 8), y0 - .55 - 1.0 * np.linspace(0, 1, 8), np.full(8, (q + 17.5) / 35)], 1), (.13, .05), j * .19))
    return out


def ridge(s, j):
    """j 枚目の山の稜線の高さ"""
    a = np.abs(((s * .118 + j * .417 + .2) % 1) - .5) * 2
    b = np.abs(((s * .31 + j * .61) % 1) - .5) * 2
    return -.6 + j * 2.9 + 3.6 * (1 - a) ** 1.25 + 1.0 * (1 - b) + .18 * np.sin(s * 2.9 + j)


_CACHE = {}


def weave(el, s, y):
    """→ (線の濃さ 0..1, 位相 0..1, 線からの距離)。s,y は同じ形の配列"""
    if el not in _CACHE:
        _CACHE[el] = _strokes(el)
    sh = np.shape(s)
    p = np.stack([np.ravel(s), np.ravel(y)], 1)
    best, ph, dist = np.zeros(len(p)), np.zeros(len(p)), np.full(len(p), 9.)
    for pts, (w0, w1), off in _CACHE[el]:
        lo, hi = pts[:, :2].min(0) - .8, pts[:, :2].max(0) + .8
        idx = np.nonzero(((p >= lo) & (p <= hi)).all(1))[0]
        if not len(idx):
            continue
        d = np.hypot(p[idx, None, 0] - pts[None, :, 0], p[idx, None, 1] - pts[None, :, 1])
        k = d.argmin(1)
        dd, t = d[np.arange(len(idx)), k], pts[k, 2]
        dist[idx] = np.minimum(dist[idx], dd)
        w = w0 + (w1 - w0) * t
        m = np.clip((w - dd) / .1 + .5, 0, 1)
        on = m > best[idx]
        best[idx[on]] = m[on]
        ph[idx[on]] = (t[on] + off) % 1
    return best.reshape(sh), ph.reshape(sh), dist.reshape(sh)


def region(el, s, y):
    """地の色を替える所 0/1 と、濃淡の足し前"""
    if el == 'homura':
        m = np.zeros(np.shape(s), bool)
        for i, (cx, base, h, w) in enumerate(SHITA):
            k = 1 if i % 2 else -1
            t = np.clip((y - base) / h, 0, 1)
            m |= (np.abs(s - cx - k * (1.5 * np.sin(t * 3.4) * t + .9 * t * t)) < w * (1 - t) ** .75 * (1 + .25 * np.sin(t * 7))) & (t < 1)
        low = np.where(y > 12.4, y - 12.4, y)
        return m | (y < 1.2) | (np.abs(y - 13.1) < .7), np.clip(.24 - low * .032, -.16, .24)
    if el == 'mio':
        return y < 7.0 + 1.15 * np.sin((s + 17) / 34 * 9.4 + 2 * 1.9), np.clip(.10 - y * .012, -.1, .1)
    if el == 'hayate':
        return y < 3.2 + 1.2 * np.sin(s * .42 + .6), np.zeros(np.shape(s))
    if el == 'ikazuchi':
        n = noise(np.stack([s * .34, y * .52, s * 0], -1), 2, 31)
        return n > .56, np.zeros(np.shape(s))
    j, top = np.full(np.shape(s), 9.), np.full(np.shape(s), 30.)
    for q in range(8, -1, -1):
        h = ridge(s, q)
        j, top = np.where(y < h, q, j), np.where(y < h, h, top)
    return j % 2 == 0, np.clip(.16 - (top - y) * .085, -.2, .16)


def frames(raw, el, n=FRAMES):
    """raw=(…,4) の R に位相、A に強さ → 発光の絵 n 枚。光の波がひとつ、糸に沿って流れる"""
    ph, a = raw[..., 0], raw[..., 3]
    r = [rgb(v) for v in GLOW[el]]
    for k in range(n):
        d = (ph - k / n) % 1
        b = np.exp(-((np.minimum(d, 1 - d)) / (.09 if el == 'ikazuchi' else .16)) ** 2)
        v = (.16 if el != 'ikazuchi' else .10) + .84 * b
        c = np.where(v[..., None] < .55, r[0] + (r[1] - r[0]) * (v[..., None] / .55), r[1] + (r[2] - r[1]) * ((v[..., None] - .55) / .45))
        o = np.zeros(raw.shape)
        o[..., :3] = c * (a > 0)[..., None]
        o[..., 3] = a * np.clip(.25 + .75 * v, 0, 1)
        yield np.round(o * 31) / 31 if el else o


def colour(ph, a, el, k=0):
    """下見用: k こま目の色"""
    raw = np.zeros(np.shape(ph) + (4,))
    raw[..., 0], raw[..., 3] = ph, a
    for i, o in enumerate(frames(raw, el)):
        if i == k:
            return o
