"""熔遁の術だけが使う絵と彫刻。

    python3 tools/fx/yoton.py [名前…] [--view 出力.png]

模様 textures/fx/tile（R=熱 G=加算 B=侵食順 A=濃さ、上下左右で継ぎ目なし）
  you_hada   … 冷えた熔岩の皮。縄のような皺と、灼けた割れ目
  you_nagare … 伸びて流れる熔岩。u が流れの向き。黒い殻の切れ端が筋になって運ばれる
  you_kuti   … 殻の割れ口。v=0 が表（黒い）、v=1 が底（灼けている）
  hai        … 舞い落ちる灰の片（1枚絵）
  kama_ude   … 地獄釜の鬼の腕。捩れた鋳鉄の筋と、灼けた合わせ目。u が肩から手首
  kama_ato   … 地獄釜が帰った跡（1枚絵）
  you_funen  … 噴煙。u が風の向き。下から火に照らされた塊が、横へ千切れて流れる
彫刻 fx_mesh/yoton（x y z u v 陰 を4頂点で1面）
  kazan      … 大噴火の山。殻の板に分かれ、割れ目から中の熔岩が覗く
  dan_1〜3   … 火山弾・熔岩弾の殻
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from tiles import N, X, Y, even, fbm, norm, perlin, smooth, worley  # noqa: E402

BASE = os.path.join(HERE, '..', '..', 'src/main/resources/assets/ninkai')
FX = os.path.join(BASE, 'textures/fx')
MESH = os.path.join(BASE, 'fx_mesh/yoton')


def tile(name, h, order, alpha=1.0, glow=None):
    glow = smooth(h, .50, .66) if glow is None else glow  # 灼けた所は夜でも暗くならない
    a = np.zeros((N, N, 4))
    for c, v in enumerate((h, glow, order, alpha)):
        a[..., c] = v
    Image.fromarray((np.clip(a, 0, 1) * 255).round().astype(np.uint8)).save(os.path.join(FX, 'tile', name + '.png'), optimize=True)
    json.dump({'tile': True, 'mode': 'ramp', 'filter': 'linear'}, open(os.path.join(FX, 'tile', name + '.json'), 'w'))
    return h


def wrap(a, ax, k):
    return np.roll(a, k, ax)


def you_hada():
    r = np.random.default_rng(401)
    x, y = X + fbm(r, 5, 5, 4) * .030, Y + fbm(r, 5, 5, 4) * .030
    f1, f2, ident, rx, ry = worley(r, 5, .95, x, y)
    e = f2 - f1
    g1, g2, *_ = worley(r, 12, .95, X + fbm(r, 9, 9, 3) * .016, Y + fbm(r, 9, 9, 3) * .016)
    # 縄状の皺: 板ごとに向きの違う、弓なりの畝
    an = np.random.default_rng(7).random(25)[ident % 25] * 2 * np.pi
    along, across = rx * np.cos(an) + ry * np.sin(an), -rx * np.sin(an) + ry * np.cos(an)
    ph = (along + across ** 2 * .9 + fbm(r, 8, 8, 3) * .07) * 30
    rope = .5 + .5 * np.sin(ph)
    tone = np.random.default_rng(8).uniform(-.05, .06, 25)[ident % 25]
    grain = norm(fbm(r, 26, 26, 3, .6))
    big = norm(fbm(r, 3, 3, 4))
    m = .21 + tone + .12 * rope ** 1.6 + .12 * (grain - .5) + .12 * (big - .5)
    m += .10 * np.exp(-((e - .10) / .03) ** 2)            # 欠けた角の明線
    m *= .35 + .65 * smooth(e, .02, .10)                    # 継ぎ目へ落ちる影
    life = np.random.default_rng(9).random((25, 25))
    # 灼けている継ぎ目は三分の一ほど。残りは黒いまま塞がっている
    alive = smooth(norm(fbm(r, 4, 4, 3)), .46, .74)
    seam = np.exp(-(e / (.020 + .050 * alive)) ** 1.5) * alive
    halo = np.exp(-(e / .13)) * .30 * alive
    fine = np.exp(-((g2 - g1) / .030) ** 1.4) * smooth(e, .05, .16) * smooth(norm(fbm(r, 4, 4, 3)), .68, .9)
    h = np.maximum(np.clip(m, .03, .44) + halo, np.maximum(seam, fine * .58))
    h = np.round(np.clip(h, 0, 1) * 36) / 36
    return tile('you_hada', h, even(-e + .25 * fbm(r, 6, 6, 4) * .4), 1)


def you_nagare():
    r = np.random.default_rng(402)
    y = Y + fbm(r, 2, 4, 3) * .055 + fbm(r, 6, 9, 3) * .022
    a = fbm(r, 2, 9, 4, .55, X, y)
    b = fbm(r, 3, 22, 3, .55, X, y)
    base = norm(a + .45 * b)
    # 流れに引き伸ばされた殻の切れ端
    x2, y2 = X + fbm(r, 4, 6, 3) * .03, y
    f1, f2, ident, rx, ry = worley(r, 3, .95, x2, y2, 1, 4)
    e = f2 - f1
    live = np.random.default_rng(3).random(36)[ident % 36]
    scab = smooth(e, .10, .22) * (live > .40)
    ropes = .5 + .5 * np.sin((rx + ry ** 2 * 1.8) * 26)
    hot = .52 + .42 * base ** 1.2
    dark = .11 + .10 * ropes + .06 * (norm(b) - .5)
    lip = np.exp(-((e - .10) / .035) ** 2) * (live > .40) * .22
    h = hot * (1 - scab) + dark * scab + lip
    h = np.round(np.clip(h, 0, 1) * 40) / 40
    return tile('you_nagare', h, even(base * .6 + .7 * (1 - scab) + .2 * fbm(r, 5, 5, 3)), 1)


def you_kuti():
    r = np.random.default_rng(403)
    v = Y
    w = fbm(r, 6, 3, 4) * .10
    strata = .5 + .5 * np.sin((v * 7 + w * 9) * 2 * np.pi)
    chips = norm(fbm(r, 14, 8, 3, .6))
    h = .10 + .07 * strata + .08 * (chips - .5) + .92 * smooth(v + w, .34, 1.02) ** 1.5
    # 縦の割れ
    f1, f2, *_ = worley(r, 9, .9, X + w * .3, Y * 0 + .5, 1, 1)
    h -= .16 * np.exp(-((f2 - f1) / .06) ** 2) * (1 - v)
    h = np.round(np.clip(h, .02, 1) * 40) / 40
    return tile('you_kuti', h, even(v + .4 * fbm(r, 7, 7, 3)), 1)


def you_funen():
    """塊ごとに、下の縁が火に照り、上は灰の光を受ける。u の向きへ引き伸ばす"""
    r = np.random.default_rng(404)
    x, y = X + fbm(r, 3, 5, 4) * .07, Y + fbm(r, 3, 5, 4) * .05
    h = 0
    for n, sy, w in ((3, 2, 1.0), (6, 2, .52), (12, 2, .26), (24, 2, .10)):
        f1, *_ = worley(r, n, .95, x, y, 1, sy)
        h = h + w * np.sqrt(np.clip(1 - (f1 / .88) ** 2, 0, 1))
    dy, dx = np.roll(h, -2, 0) - np.roll(h, 2, 0), np.roll(h, -2, 1) - np.roll(h, 2, 1)
    light = norm(dy * 3.0 + dx * 1.0 + h * .8)
    s = np.floor(light * 6) / 5.6 * .62 + light * .38
    # 塊の谷は墨で沈む
    ink = smooth(norm(h), .10, .42)
    return tile('you_funen', np.clip(.08 + .84 * s * (.35 + .65 * ink), 0, 1), even(h + .45 * fbm(r, 3, 6, 4)), 1, 0)


def hai():
    """灰の片。薄く欠けた形が8種、回りながら落ちる"""
    S, K, r = 32, 4, np.random.default_rng(31)
    out = np.zeros((S * 2, S * 4, 4))
    y, x = (np.mgrid[0:S * K, 0:S * K] + .5) / (S * K) * 2 - 1
    for f in range(8):
        a, d = np.arctan2(y, x * (1.2 + .5 * r.random())), np.hypot(x * (1.2 + .5 * r.random()), y)
        edge = .62 + sum(r.uniform(-.16, .16) * np.cos(a * k + r.random() * 7) for k in (1, 2, 3, 5, 7))
        m = (d < edge).astype(float)
        tone = .45 + .30 * (x * .4 - y * .6) + .16 * np.sin((x * r.uniform(-1, 1) + y) * 9 + r.random() * 6)
        box = lambda v: v.reshape(S, K, S, K).mean((1, 3))
        q = box(m)
        out[f // 4 * S:f // 4 * S + S, f % 4 * S:f % 4 * S + S] = np.stack([box(tone * m) / np.maximum(q, 1e-3), np.zeros((S, S)), np.clip(1 - box(d), .05, 1), np.where(q > .45, 1, 0)], -1)
    Image.fromarray((np.clip(out, 0, 1) * 255).astype(np.uint8)).save(os.path.join(FX, 'hai.png'), optimize=True)
    json.dump({'cols': 4, 'rows': 2, 'frames': 8, 'fps': 9, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(FX, 'hai.json'), 'w'), separators=(',', ':'))


def kama_ude():
    """地獄釜の鬼の腕。捩れた鋳鉄の筋が束になり、束の間だけが灼けている。u=肩から手首、v=周"""
    r = np.random.default_rng(411)
    w = fbm(r, 4, 5, 4) * .06
    ph = Y * 6 + X * 2 + w * 5
    k = ph - np.floor(ph)
    ident = np.floor(ph).astype(int) % 6
    body = np.sin(np.clip(k, 0, 1) * np.pi) ** .7
    fine = .5 + .5 * np.sin((Y * 24 + X * 5 + w * 9) * 2 * np.pi)
    grain = norm(fbm(r, 18, 26, 3, .6))
    h = .07 + .24 * body * (.8 + .06 * ident) + .05 * fine * body + .10 * (grain - .5)
    h += .05 * smooth(np.sin((X * 8 + fbm(r, 3, 3, 3) * .4) * 2 * np.pi), .75, 1)      # 節の輪
    live = norm(fbm(r, 5, 3, 4))
    seam = np.minimum(k, 1 - k)
    hot = (seam < .10 + .07 * live) & (live > .40)
    h = np.where(hot, .56 + .34 * np.clip(1 - seam / .15, 0, 1) * live, h)
    h = np.round(np.clip(h, .02, 1) * 40) / 40
    return tile('kama_ude', h, even(live * .6 + body * .4 + .3 * grain), 1)


def kama_ato():
    """地獄釜の跡（地面へ落とす1枚絵）。鍔の輪の凹み、中の焼け、三方の角の跡、残り火"""
    n = 256
    r = np.random.default_rng(412)
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    q = lambda f: f[:n, :n] if f.shape[0] >= n else np.kron(f, np.ones((n // f.shape[0],) * 2))[:n, :n]
    n1, n2 = q(norm(fbm(r, 4, 4, 4))), q(norm(fbm(r, 11, 11, 4)))
    d, a = np.hypot(x, y) + (n1 - .5) * .05, np.arctan2(x, y)
    inside = smooth(.80 - d, 0, .05)
    groove = np.exp(-((d - .78) / .045) ** 2)
    outer = np.exp(-((d - .88) / .05) ** 2)
    f1, f2, *_ = worley(np.random.default_rng(413), 7, .95)
    crack = q(np.clip(1 - (f2 - f1) / .06, 0, 1))
    h = .20 + .14 * (n2 - .5) + .10 * outer - .16 * groove - .05 * inside
    ember = np.maximum(crack * inside * smooth(n1, .45, .62), groove * smooth(n1, .52, .66) * .9)
    h = np.where(ember > .45, .54 + .30 * ember, h)
    al = np.clip(inside * (.72 + .25 * n2) + groove + outer * smooth(n2, .35, .6) * .8, 0, 1)
    for k in range(3):                                                    # 噴きこぼれた筋
        b = np.angle(np.exp(1j * (a - k * 2 * np.pi / 3)))
        s_ = smooth(.17 - np.abs(b) + (n1 - .5) * .12, 0, .05) * smooth(d, .74, .80) * smooth(.99 - d, 0, .06)
        al = np.maximum(al, s_)
        h = np.where((s_ > .5) & (groove < .5), .16 + .12 * n2, h)
    al *= smooth(1.0 - d, 0, .05)
    out = np.stack([np.clip(h, 0, 1), smooth(h, .5, .6), np.clip(.15 + .7 * n2 + .15 * (1 - inside), .05, 1), np.where(al > .35, np.clip(al * 1.2, 0, 1), 0)], -1)
    Image.fromarray((np.clip(out, 0, 1) * 255).astype(np.uint8)).save(os.path.join(FX, 'kama_ato.png'), optimize=True)
    json.dump({'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(FX, 'kama_ato.json'), 'w'), separators=(',', ':'))


# ---------------------------------------------------------------- 彫刻

SUN = np.array([-.52, .66, .54])
SUN = SUN / np.linalg.norm(SUN)


class Hori:
    """面を板(group)と素材(0=表 1=割れ口 2=内壁)に分けて積む"""

    def __init__(self):
        self.g, self.f = [], []

    def quad(self, g, m, q, uv, sh):
        self.f.append((g, m, np.array(q, float), np.array(uv, float), sh))

    def write(self, name, unit=256, **more):
        os.makedirs(MESH, exist_ok=True)
        parts = {}
        for g, m, q, uv, sh in self.f:
            v = parts.setdefault((g, m), [])
            sh = np.broadcast_to(sh, 4)
            for i in range(4):
                v += [*(int(round(c * unit)) for c in q[i]), int(round(uv[i, 0] * 1000)), int(round(uv[i, 1] * 1000)), int(round(float(np.clip(sh[i], 0, 1)) * 255))]
        json.dump({'groups': [[round(float(c), 3) for c in g] for g in self.g], 'parts': [{'g': g, 'm': m, 'v': v} for (g, m), v in sorted(parts.items())], **more}, open(f'{MESH}/{name}.json', 'w'), separators=(',', ':'))
        print(name, len(self.g), '板', len(self.f), '面', os.path.getsize(f'{MESH}/{name}.json') // 1024, 'KB')


# 大噴火の山。Java の Kazan と同じ式（高さ H、裾 R、火口 RIM）
H, R, RIM = 15.0, 22.0, 3.0


def cone(r):
    return H * np.clip((R - r) / (R - RIM), 0, 1.0) ** 1.9


GULLY = [38, -42, 100, -112, 172]  # 熔岩の下る谷。+Z（術者の側）から右回りの度


def kazan(seed=77):
    rng = np.random.default_rng(seed)
    A = 72
    rings = np.array([1.2, 2.1, 3.0, 3.9, 4.9, 6.0, 7.2, 8.5, 9.9, 11.4, 13.0, 14.7, 16.5, 18.4, 20.3, 22.4])
    nr = len(rings)
    th = np.arange(A) * 2 * np.pi / A
    T, RR = np.meshgrid(th, rings, indexing='ij')
    T = T + rng.uniform(-.30, .30, T.shape) * 2 * np.pi / A * np.clip((RR - 2) / 6, 0, 1)
    step = np.gradient(rings)
    RR = RR + rng.uniform(-.24, .24, RR.shape) * step[None, :] * (RR > 3.4)
    # 尾根と谷
    rib = sum(a * np.cos(k * T + p + .10 * RR) for k, a, p in ((7, .45, 1.1), (11, .32, 2.4), (17, .22, .3), (29, .10, 4.0)))
    slope = np.clip((RR - 2.6) / 4, 0, 1) * np.clip((R - RR) / 9, 0, 1)
    h = cone(RR) + rib * slope * 1.35
    for g in GULLY:
        # 谷は下るにつれて少し曲がる
        a = np.radians(g) + .10 * np.sin(RR * .35 + g)
        w = (.75 + .055 * RR)
        dist = np.abs((T - a + np.pi) % (2 * np.pi) - np.pi) * RR
        h -= 1.15 * np.exp(-(dist / w) ** 2) * np.clip((RR - 2.4) / 1.4, 0, 1) * np.clip((21 - RR) / 5, 0, 1)
    # 重なった熔岩の段々
    q = h * .62 + .8 * np.sin(T * 3 + 1) + .5 * np.sin(T * 5 + RR * .4)
    saw = q - np.floor(q)
    h += (smooth(saw, 0, .30) * 1.0 - saw * .9) * 1.35 * slope
    # 縁は欠けて不揃い、火口は栓で塞がっている
    lip = np.exp(-((RR - 3.1) / .8) ** 2) * (.5 * np.sin(T * 4 + .6) + .45 * np.sin(T * 9 + 2) + .3)
    h += lip
    h = np.where(RR < 2.6, H - .15 - .30 * rng.random(RR.shape), h)
    h = np.where(RR > 21.4, -1.3, h)
    P = np.stack([np.sin(T) * RR, h, np.cos(T) * RR], -1)
    # 板の割り付け: 斜面に沿って長い不揃いな割れ
    seeds = []
    for r0, k in ((1.0, 2), (3.7, 7), (6.6, 9), (10.0, 12), (14.2, 14), (19.4, 16)):
        o = rng.random() * 6.28
        for i in range(k):
            seeds.append((r0 + rng.uniform(-.8, .8) * (r0 > 2), o + (i + rng.uniform(-.28, .28)) * 2 * np.pi / k))
    seeds = np.array(seeds)
    own = np.zeros((A, nr - 1), int)
    for i in range(A):
        for j in range(nr - 1):
            t, r0 = th[i] + np.pi / A, (rings[j] + rings[j + 1]) / 2
            wob = .5 * np.sin(t * 13 + r0) + .4 * np.sin(t * 5 - r0 * 1.7)
            da = np.abs((seeds[:, 1] - t + np.pi) % (2 * np.pi) - np.pi) * (r0 + .3)
            d = np.hypot((seeds[:, 0] - r0 - wob) * .74, da)
            if j < 2:
                d = np.where(seeds[:, 0] < 2.4, d * .3, 99)
            else:
                d = np.where(seeds[:, 0] < 2.4, 99, d)
            own[i, j] = int(np.argmin(d))
    # 板ごとの高さの差
    lift = np.random.default_rng(12).uniform(-.45, .70, len(seeds))
    lift[seeds[:, 0] < 2.4] = 0
    out = Hori()
    names = {}
    quads = []
    for i in range(A):
        for j in range(nr - 1):
            i1 = (i + 1) % A
            quads.append((own[i, j], [P[i, j], P[i, j + 1], P[i1, j + 1], P[i1, j]], i, j))
    cen = {}
    for g, q, *_ in quads:
        cen.setdefault(g, []).append(np.mean(q, 0))
    keys = sorted(cen)
    for g in keys:
        names[g] = len(out.g)
        out.g.append(np.mean(cen[g], 0))
    # 面の陰: 彫りの向き＋谷の暗さ
    lap = h - (np.roll(h, 1, 0) + np.roll(h, -1, 0)) / 2
    occ = np.clip(.80 + .55 * lap, .42, 1.08)

    def shade(q, n):
        s = max(-.35, float(n @ SUN))
        return np.clip(.40 + .66 * s + .10 * n[1], .16, 1.1)

    for g, q, i, j in quads:
        q = np.array(q)
        n = np.cross(q[1] - q[3], q[2] - q[0])
        n = n / (np.linalg.norm(n) + 1e-9)
        if n[1] < 0:
            n = -n
        up = np.array([0, lift[g] * np.clip((21 - rings[j]) / 5, 0, 1), 0])
        i1 = (i + 1) % A
        o = [occ[i, j], occ[i, j + 1], occ[i1, j + 1], occ[i1, j]]
        s = shade(q, n)
        uv = [(math.atan2(p[0], p[2]) * 1.0, 0) for p in q]
        # 絵は上から見た平面と斜面の長さで貼る（1枚=7ブロック）
        k = 7.0
        ring = [rings[j], rings[j + 1], rings[j + 1], rings[j]]
        a = [i, i, i + 1, i + 1]
        rep = 2 * np.pi * 9 / k  # 一周の繰り返し（整数に丸める）
        rep = round(rep)
        uv = [(a[t] / A * rep, ring[t] * 1.15 / k) for t in range(4)]
        qq = q + up
        out.quad(names[g], 0, qq, uv, [s * v for v in o])
        # 隣が別の板なら、割れ口の壁を下ろす
        deep = 1.5
        inn = -n * .9 * deep + np.array([0, -.5, 0]) * deep
        for (a0, b0), (ni, nj) in (((0, 1), (i - 1, j)), ((1, 2), (i, j + 1)), ((2, 3), (i + 1, j)), ((3, 0), (i, j - 1))):
            ni %= A
            if nj < 0 or nj >= nr - 1 or own[ni, nj] == g:
                continue
            pa, pb = qq[a0], qq[b0]
            L = np.linalg.norm(pb - pa) / 3
            c = np.mean(qq, 0)
            o2 = (pa + pb) / 2 - c
            out.quad(names[g], 1, [pa, pb, pb + inn - o2 * .10, pa + inn - o2 * .10], [(0, .03), (L, .03), (L, .97), (0, .97)], .62 + .38 * max(0, float((o2 / (np.linalg.norm(o2) + 1e-9)) @ SUN)))
    # 火口の内壁（栓が飛んだ後に覗く）
    G = len(out.g)
    out.g.append(np.array([0, H - 1.5, 0]))
    B = 36
    prof = [(3.0, H + .1), (2.7, H - 1.2), (2.25, H - 2.6), (1.7, H - 4.0)]
    for i in range(B):
        for j in range(3):
            pts = []
            for ii, jj in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                an = ii % B * 2 * np.pi / B
                rr, y = prof[jj]
                rr *= 1 + .06 * math.sin(an * 7 + jj)
                pts.append([math.sin(an) * rr, y, math.cos(an) * rr])
            out.quad(G, 2, pts, [(i / 6, .12 + j * .29), ((i + 1) / 6, .12 + j * .29), ((i + 1) / 6, .12 + (j + 1) * .29), (i / 6, .12 + (j + 1) * .29)], .9)
    # 谷を下る川の寝床: 谷ごとに、下る向き27点 × 幅5点の面の高さ
    tri = []
    for g, m, q, uv, sh in out.f:
        if m == 0:
            tri += [q[[0, 1, 2]], q[[0, 2, 3]]]
    tri = np.array(tri)
    a, b, c = tri[:, 0], tri[:, 1], tri[:, 2]
    det = (b[:, 0] - a[:, 0]) * (c[:, 2] - a[:, 2]) - (c[:, 0] - a[:, 0]) * (b[:, 2] - a[:, 2])
    ok = np.abs(det) > 1e-6
    a, b, c, det = a[ok], b[ok], c[ok], det[ok]

    def top(x, z):
        u = ((x - a[:, 0]) * (c[:, 2] - a[:, 2]) - (c[:, 0] - a[:, 0]) * (z - a[:, 2])) / det
        v = ((b[:, 0] - a[:, 0]) * (z - a[:, 2]) - (x - a[:, 0]) * (b[:, 2] - a[:, 2])) / det
        y = np.where((u > -.01) & (v > -.01) & (u + v < 1.01), a[:, 1] + u * (b[:, 1] - a[:, 1]) + v * (c[:, 1] - a[:, 1]), -9)
        return float(y.max())
    kawa = []
    for g in GULLY:
        bed = []
        for i in range(27):
            r = 2.7 + (19.9 - 2.7) * i / 26
            an = math.radians(g) + .10 * math.sin(r * .35 + g)
            for j in range(5):
                w = (j - 2) / 2 * (.85 + .075 * r)
                bed.append(round(top(math.sin(an) * r + math.cos(an) * w, math.cos(an) * r - math.sin(an) * w), 2))
        kawa += bed
    out.write('kazan', kawa=kawa)
    return out


def dan(name, seed, plates=9):
    """火山弾: 殻の板が中の熔岩を包む。半径およそ1"""
    rng = np.random.default_rng(seed)
    n = 5
    faces = [((0, 0, 1), (1, 0, 0), (0, 1, 0)), ((0, 0, -1), (-1, 0, 0), (0, 1, 0)), ((1, 0, 0), (0, 0, -1), (0, 1, 0)), ((-1, 0, 0), (0, 0, 1), (0, 1, 0)), ((0, 1, 0), (1, 0, 0), (0, 0, -1)), ((0, -1, 0), (1, 0, 0), (0, 0, 1))]
    bumps = rng.normal(size=(9, 3))
    bumps /= np.linalg.norm(bumps, axis=1)[:, None]
    amp = rng.uniform(-.22, .20, 9)

    def rock(d):
        rr = .93 + sum(a * np.exp(-((1 - d @ b) / .30) ** 2) for a, b in zip(amp, bumps))
        return d * (rr + .05 * math.sin(d[0] * 9 + seed) * math.sin(d[1] * 11) + .04 * math.sin(d[2] * 17))
    seeds = rng.normal(size=(plates, 3))
    seeds /= np.linalg.norm(seeds, axis=1)[:, None]
    out = Hori()
    for s in seeds:
        out.g.append(s)
    cells = {}
    for f, (c, a, b) in enumerate(faces):
        c, a, b = (np.array(v, float) for v in (c, a, b))
        for j in range(n):
            for i in range(n):
                q = []
                for u, v in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                    d = c + a * math.tan((u / n * 2 - 1) * math.pi / 4) + b * math.tan((v / n * 2 - 1) * math.pi / 4)
                    q.append(d / np.linalg.norm(d))
                m = np.mean(q, 0)
                m /= np.linalg.norm(m)
                cells[(f, i, j)] = (int(np.argmax(seeds @ m + .10 * np.sin(m @ np.array([7, 9, 5]) + np.arange(plates)))), q, m)
    keyed = {}
    for k, (g, q, m) in cells.items():
        for t in range(4):
            e = frozenset((tuple(np.round(q[t], 4)), tuple(np.round(q[(t + 1) % 4], 4))))
            keyed.setdefault(e, []).append(g)
    for (f, i, j), (g, q, m) in cells.items():
        p = [rock(d) for d in q]
        nn = np.cross(p[1] - p[3], p[2] - p[0])
        nn /= np.linalg.norm(nn) + 1e-9
        if nn @ m < 0:
            nn = -nn
        s = np.clip(.66 + .34 * float(nn @ SUN), .3, 1)
        out.quad(g, 0, p, [((f * .37 + (i + a) / n * .5), (f * .23 + (j + b) / n * .5)) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], s)
        for t in range(4):
            e = frozenset((tuple(np.round(q[t], 4)), tuple(np.round(q[(t + 1) % 4], 4))))
            if len(set(keyed[e])) > 1:
                a, b = p[t], p[(t + 1) % 4]
                out.quad(g, 1, [a, b, b * .72, a * .72], [(0, .03), (.3, .03), (.3, .97), (0, .97)], .85)
    out.write(name)
    return out


def view(o, path, size=900, yaw=20, pitch=14, gap=0.0, grow=1.0):
    """割り付けと陰の下見"""
    a, b = math.radians(yaw), math.radians(pitch)
    f = -np.array([math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b)])
    x = np.cross(f, [0, 1, 0])
    x /= np.linalg.norm(x)
    y = np.cross(x, f)
    P = np.concatenate([t[2] for t in o.f])
    c = (P.min(0) + P.max(0)) / 2
    s = size * .47 / np.abs(np.stack([(P - c) @ x, (P - c) @ y])).max()
    img, zb = np.full((size, size, 3), (.60, .66, .74)), np.full((size, size), 1e9)
    hada = np.asarray(Image.open(os.path.join(FX, 'tile/you_hada.png')), float)[..., 0] / 255
    kuti = np.asarray(Image.open(os.path.join(FX, 'tile/you_kuti.png')), float)[..., 0] / 255
    st = np.array([0, .14, .28, .42, .50, .60, .72, .85, 1])
    col = np.array([(8, 7, 11), (27, 24, 32), (66, 60, 64), (126, 116, 110), (90, 32, 24), (160, 28, 8), (224, 76, 16), (255, 168, 60), (255, 242, 200)]) / 255
    for g, m, q, uv, sh in o.f:
        q = q + np.array(o.g[g]) * gap * np.array([1, .2, 1])
        S = np.stack([size / 2 + (q - c) @ x * s, size / 2 - (q - c) @ y * s, (q - c) @ f], 1)
        sh = np.broadcast_to(sh, 4)
        for tri in ((0, 1, 2), (0, 2, 3)):
            A, B, C = S[list(tri)]
            x0, x1, y0, y1 = int(max(0, min(A[0], B[0], C[0]))), int(min(size - 1, max(A[0], B[0], C[0]) + 1)), int(max(0, min(A[1], B[1], C[1]))), int(min(size - 1, max(A[1], B[1], C[1]) + 1))
            det = (B[0] - A[0]) * (C[1] - A[1]) - (C[0] - A[0]) * (B[1] - A[1])
            if x1 < x0 or y1 < y0 or abs(det) < 1e-6:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
            u, v = ((gx - A[0]) * (C[1] - A[1]) - (C[0] - A[0]) * (gy - A[1])) / det, ((B[0] - A[0]) * (gy - A[1]) - (gx - A[0]) * (B[1] - A[1])) / det
            w = 1 - u - v
            z = w * A[2] + u * B[2] + v * C[2]
            ok = (u >= 0) & (v >= 0) & (w >= 0) & (z < zb[gy, gx])
            if not ok.any():
                continue
            t = list(tri)
            U, V = (w * uv[t[0], k] + u * uv[t[1], k] + v * uv[t[2], k] for k in (0, 1))
            tex = hada if m == 0 else kuti
            h = tex[(V * 256).astype(int) % 256, (U * 256).astype(int) % 256]
            shd = w * sh[t[0]] + u * sh[t[1]] + v * sh[t[2]]
            rgb = np.stack([np.interp(h, st, col[:, k]) for k in range(3)], -1)
            glow = smooth(h, .45, .6)[..., None]
            rgb = rgb * (shd[..., None] * (1 - glow) + glow)
            zb[gy[ok], gx[ok]] = z[ok]
            img[gy[ok], gx[ok]] = rgb[ok]
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8)).save(path)


if __name__ == '__main__':
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    out = sys.argv[sys.argv.index('--view') + 1] if '--view' in sys.argv else None
    if out:
        args = [a for a in args if a != out]
    jobs = {'you_hada': you_hada, 'you_nagare': you_nagare, 'you_kuti': you_kuti, 'you_funen': you_funen, 'hai': hai, 'kama_ude': kama_ude, 'kama_ato': kama_ato, 'kazan': kazan, 'dan_1': lambda: dan('dan_1', 5), 'dan_2': lambda: dan('dan_2', 11, 8), 'dan_3': lambda: dan('dan_3', 23, 10)}
    for k, f in jobs.items():
        if not args or k in args:
            o = f()
            if out and isinstance(o, Hori):
                view(o, out.replace('.png', f'_{k}.png'))
