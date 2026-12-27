"""砂遁の追加の術の模型: 玻璃の原の大鏡 ほか。

    tools/dev/heavy.sh python3 tools/nk/content/fx_saton_plus.py [hari_kagami …] [--view 出力先] [--quick]
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves
from nk.fxkit import GREY, base, loft, strokes
from nk.model import Model, V
from nk.paint import cloth, dirt, gold, grad, lacquer, layer, noise, rope, steel, stone, wood


def _r(c):
    return np.hypot(c.P[..., 0], c.P[..., 1])


# ================================================================ 玻璃の原: 砂鉄の大鏡
KUBOMI = .00105                                                            # 凹み。z=-k r^2 で縁が前へ出る


def _z(r):
    return -KUBOMI * r * r


@layer
def kyoumen(c, tone=.62, seed=0):
    """磨いた面: 中心へ明るく、放射の研ぎ目と、ゆるく曲がった映り込み"""
    c.base(GREY, tone)
    r, a = _r(c), np.arctan2(c.P[..., 0], c.P[..., 1])
    togi = noise(np.stack([a * 90, r * .02, a * 0], -1), 1, 5 + seed)
    obi = np.sin(r * .055 + 2.0 * np.sin(a * 1.0 + .6)) * .5 + .5
    c.tone = tone + .12 * (togi - .5) + .16 * obi ** 3 + .10 * np.clip(1 - r / 150, 0, 1)
    c.edge = .4


@layer
def ura(c, tone=.24, seed=0):
    """鏡の背: 鋳出した風と芒。三重の界線"""
    c.base(GREY, tone)
    r, a = _r(c), np.arctan2(c.P[..., 0], c.P[..., 1])
    for q in (34, 74, 82, 128, 136):
        c.tone = np.where(np.abs(r - q) < 1.0, tone + .26, np.where(np.abs(r - q - 1.6) < .7, tone - .12, c.tone))
    k = (a * 14 / math.pi + .020 * r + .35 * np.sin(r * .05)) % 1
    on = ((r > 38) & (r < 71)) | ((r > 86) & (r < 125))
    c.tone = np.where(on & (np.abs(k - .5) < .09), tone + .22, np.where(on & (np.abs(k - .62) < .04), tone - .10, c.tone))
    c.tone += .06 * (c.n3(.3, seed, 2) - .5)
    c.edge = .6


@layer
def happa(c, tone=.5):
    """鍛えた葉: 根は黒く、先へ向かって白く冴える"""
    c.base(GREY, tone)
    c.tone = tone * (.45 + .75 * (1 - c.V) ** .8) + .05 * (noise(np.stack([c.U * 9, c.V * 1.5, c.U * 0], -1), 1, 3) - .5)
    c.edge = .5


def _sector(r0, r1, w0, w1, nr=4, na=4, lift=0.0, back=False, round_=0.0):
    """+Y を向いた扇形の板。w=半角(度)。front は -Z"""
    g = []
    for i in range(nr + 1):
        t = 1 - i / nr
        row = []
        for j in range(na + 1):
            u = 1 - 2 * j / na
            r = r0 + (r1 - r0) * t
            r -= round_ * u * u * t                                         # 先を丸く
            a = math.radians((w0 + (w1 - w0) * t) * u)
            row.append((r * math.sin(a), r * math.cos(a), _z(r) + lift))
        g.append(row if not back else row[::-1])
    return np.array(g)


def hari_kagami():
    """凹んだ大鏡。原点は中心、正面(-Z)が鏡の面。八枚の内の花弁 a0〜7、その先に二枚ずつ外の花弁 b、間から芒の葉の光背 h0〜15。
    半径 214px。16px を 1.6 ブロックで描くと差し渡し 43 ブロック"""
    m = Model('jutsu/hari_kagami', density=.5, seed=201, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    h = m.bone('hub', 'root', (0, 0, 0))
    h.lathe([(25, 4), (22, 1.5), (18, 0), (13, -3.6), (7, -6), (0, -6.5)], kyoumen(.70), segs=20, axis='z')
    h.lathe([(0, 12.5), (9, 12), (18, 10), (26, 7), (25, 4)], ura(.26), segs=20, axis='z')
    h.torus((0, 0, 1.5), 24.2, 1.5, steel(tone=.40), segs=24, axis='z')
    for i in range(8):
        a = 45 * i
        s = m.bone(f'as{i}', 'hub', (0, 0, 0), rot=(0, 0, a))
        p = m.bone(f'a{i}', f'as{i}', (0, 23, _z(23) + 2))
        p.surface(_sector(22, 78, 21.8, 21.8, 5, 6), kyoumen(.60, i), two_sided=False)
        p.surface(_sector(22, 78, 21.8, 21.8, 5, 6, 2.6, True), ura(.24, i), two_sided=False)
        for s_ in (-1, 1):                                                  # 板の厚み
            e = [(22 + (78 - 22) * t) for t in np.linspace(1, 0, 6)]
            an = math.radians(21.8 * s_)
            g = np.array([[(q * math.sin(an), q * math.cos(an), _z(q)), (q * math.sin(an), q * math.cos(an), _z(q) + 2.6)] for q in e])
            p.surface(g, steel(tone=.34), two_sided=True)
        p.tube([(-26, 72.5, _z(77) - .6), (0, 78.4, _z(78) - .6), (26, 72.5, _z(77) - .6)], 1.5, steel(tone=.44), segs=5, n=7)
        for j, u in enumerate((-1, 1)):
            bs = m.bone(f'bs{i}{j}', f'a{i}', (0, 0, 0), rot=(0, 0, 11.25 * u))
            q = m.bone(f'b{i}{j}', f'bs{i}{j}', (0, 77, _z(77) + 1))
            q.surface(_sector(77, 142, 11.0, 11.0, 5, 4, 0, False, 7), kyoumen(.54, 9 + 2 * i + j), two_sided=False)
            q.surface(_sector(77, 142, 11.0, 11.0, 5, 4, 2.4, True, 7), ura(.22, 9 + i), two_sided=False)
            rim = [(r_ * math.sin(math.radians(k)), r_ * math.cos(math.radians(k)), _z(142) - .4) for k in np.linspace(-11, 11, 7) for r_ in (142 - 7 * (k / 11) ** 2,)]
            q.tube(rim, 2.4, steel(tone=.40), segs=5, n=8)
            for s_ in (-1, 1):
                an = math.radians(11.0 * s_)
                e = [77, 100, 120, 135]
                q.surface(np.array([[(k * math.sin(an), k * math.cos(an), _z(k)), (k * math.sin(an), k * math.cos(an), _z(k) + 2.4)] for k in e[::-1]]), steel(tone=.30), two_sided=True)
    # 光背: 芒の葉。根から先へ、同じ向きになびく
    for i in range(16):
        a = 22.5 * i + 11.25
        long_ = i % 2 == 0
        m.bone(f'hs{i}', 'hub', (0, 0, 0), rot=(0, 0, a))
        p = m.bone(f'h{i}', f'hs{i}', (0, 118, _z(118) + 6))
        L, W, S = (112, 9.5, 46) if long_ else (70, 7.6, 26)
        N = 9
        for side in (1, -1):
            g = []
            for k in range(N + 1):
                t = 1 - k / N
                cx, y = S * t ** 1.9, 118 + L * (t - .10 * t * t)
                w = W * (1 - t) ** .75 * (.55 + 1.2 * t) if t < .98 else 0
                z = _z(118) + 6 - 20 * t * t
                g.append([(cx + side * w, y, z + 1.6), (cx, y, z - 1.4)] if side > 0 else [(cx, y, z - 1.4), (cx - w, y, z + 1.6)])
            p.surface(np.array(g), happa(.66 if side > 0 else .40), two_sided=True, smooth=False)
    m.locator('shin', 'hub', (0, 0, -30))
    return m


def hari_kagami_clips():
    # 開く: 内の花弁が起き、追って外の花弁、最後に光背が滑り出て行き過ぎる
    o = Moves('hari_kagami/hiraku', 40, 'hold', (0, 4))
    o.k(0, hub=(0, 0, -150), hub_scl=(.55, .55, .55)).k(14, 'out_cubic', hub=(0, 0, -14), hub_scl=(1.04, 1.04, 1.04)).k(20, 'inout_sine', hub=(0, 0, 0), hub_scl=(1, 1, 1)).k(40, 'inout_sine', hub=(0, 0, 9))
    for i in range(8):
        t = 1 + .8 * i
        o.k(0, **{f'a{i}': (-104, 0, 0)}).k(t, **{f'a{i}': (-104, 0, 0)}).k(t + 6, 'out_cubic', **{f'a{i}': (9, 0, 0)}).k(t + 9, 'inout_sine', **{f'a{i}': (-3, 0, 0)}).k(t + 12, 'inout_sine', **{f'a{i}': (0, 0, 0)}).k(40, **{f'a{i}': (0, 0, 0)})
        for j in (0, 1):
            u = t + 4.5 + 1.4 * j
            o.k(0, **{f'b{i}{j}': (-128, 0, 0)}).k(u, **{f'b{i}{j}': (-128, 0, 0)}).k(u + 6, 'out_cubic', **{f'b{i}{j}': (12, 0, 0)}).k(u + 9, 'inout_sine', **{f'b{i}{j}': (-4, 0, 0)}).k(u + 12, 'inout_sine', **{f'b{i}{j}': (0, 0, 0)}).k(40, **{f'b{i}{j}': (0, 0, 0)})
    for i in range(16):
        t = 13 + .45 * i
        o.k(0, **{f'h{i}': (0, 0, 62), f'h{i}_pos': (0, -52, 8), f'h{i}_scl': (.2, .2, .2)}).k(t, **{f'h{i}': (0, 0, 62), f'h{i}_pos': (0, -52, 8), f'h{i}_scl': (.2, .2, .2)})
        o.k(t + 6, 'out_cubic', **{f'h{i}': (0, 0, -9), f'h{i}_pos': (0, 6, 0), f'h{i}_scl': (1.04, 1.04, 1.04)}).k(t + 11, 'inout_sine', **{f'h{i}': (0, 0, 2), f'h{i}_pos': (0, 0, 0), f'h{i}_scl': (1, 1, 1)}).k(40, 'inout_sine', **{f'h{i}': (0, 0, 0)})
    # 光を絞る: 花弁が一斉に前へ傾いて深くなり、光背は風を受けて一周ごとになびく
    s = Moves('hari_kagami/shiboru', 60, 'hold', (3, 4))
    s.k(0, hub=(0, 0, 9)).k(10, 'inout_cubic', hub=(0, 0, 2)).k(60, 'linear', hub=(0, 0, 46))
    for i in range(8):
        s.k(0, **{f'a{i}': (0, 0, 0)}).k(2, **{f'a{i}': (4, 0, 0)}).k(9 + .3 * i, 'out_back', **{f'a{i}': (-13, 0, 0)}).k(60, 'inout_sine', **{f'a{i}': (-11, 0, 0)})
        for j in (0, 1):
            s.k(0, **{f'b{i}{j}': (0, 0, 0)}).k(3, **{f'b{i}{j}': (6, 0, 0)}).k(11 + .3 * i, 'out_back', **{f'b{i}{j}': (-17, 0, 0)}).k(60, 'inout_sine', **{f'b{i}{j}': (-14, 0, 0)})
    for i in range(16):
        for k in range(7):
            s.k(10 * k, 'inout_sine', **{f'h{i}': (0, 0, 0 if k == 0 else -8 + 9 * math.sin(k * 1.9 + i * .78))})
    # 地平に座る: ゆったり開ききった姿。葉だけが夕風に揺れる
    y = Moves('hari_kagami/yuuhi', 80, 'loop', (4, 4))
    for i in range(16):
        y.wave(f'h{i}', (0, 0, 7), 1, i / 16, n=6)
    # 割れる: 一音の輪が届く。花弁が一枚ずつ、回りながら離れる
    w = Moves('hari_kagami/wareru', 50, 'hold', (0, 2))
    g = np.random.default_rng(4)
    for i in range(8):
        t = g.uniform(0, 5)
        w.k(0, **{f'a{i}': (0, 0, 0), f'a{i}_pos': (0, 0, 0)}).k(t, **{f'a{i}': (0, 0, 0), f'a{i}_pos': (0, 0, 0)}).k(50, 'out_quad', **{f'a{i}': (g.uniform(-70, 70), g.uniform(-60, 60), g.uniform(-30, 30)), f'a{i}_pos': (g.uniform(-14, 14), g.uniform(24, 60), g.uniform(-50, 20))})
        for j in (0, 1):
            t = g.uniform(0, 4)
            w.k(0, **{f'b{i}{j}': (0, 0, 0), f'b{i}{j}_pos': (0, 0, 0)}).k(t, **{f'b{i}{j}': (0, 0, 0), f'b{i}{j}_pos': (0, 0, 0)}).k(50, 'out_quad', **{f'b{i}{j}': (g.uniform(-120, 120), g.uniform(-90, 90), g.uniform(-40, 40)), f'b{i}{j}_pos': (g.uniform(-24, 24), g.uniform(36, 90), g.uniform(-40, 40))})
    for i in range(16):
        w.k(0, **{f'h{i}': (0, 0, 0), f'h{i}_pos': (0, 0, 0)}).k(50, 'out_quad', **{f'h{i}': (g.uniform(-60, 60), g.uniform(-60, 60), g.uniform(-60, 60)), f'h{i}_pos': (g.uniform(-20, 20), g.uniform(40, 100), g.uniform(-30, 30))})
    return [o, s, y, w]


def hari_ichirin():
    """手の中の一輪。原点=つまむ所。+Y が花の側。長さ約 13px"""
    m = Model('jutsu/hari_ichirin', density=4, seed=207, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    r.tube([(0, -4.4, 0), (.2, -1, 0), (-.1, 3, 0), (.3, 7.2, 0)], [.26, .22, .2], kyoumen(.52), segs=5, n=8)
    r.petal((0, 1.4, 0), (2.6, 3.0, .5), 1.0, kyoumen(.42), normal=(-.4, 1, 0), curl=-.5, cup=.25, two_sided=True)
    r.petal((0, 3.4, 0), (-2.2, 5.0, -.6), .9, kyoumen(.42), normal=(.4, 1, 0), curl=-.5, cup=.25, two_sided=True)
    h = m.bone('hana', 'root', (.3, 7.2, 0), rot=(-22, 0, -8))
    n = 5
    for i in range(n):
        a = 2 * math.pi * i / n
        for s in (-1, 1):                                                   # 花びらは中筋で折れた二枚の面
            g = []
            for q, y, w, d in ((3.9, 4.2, 0, 0), (2.5, 3.3, .50, .2), (1.5, 2.0, .63, .2), (.45, .2, .63, .1)):
                b = a + s * w
                mid = ((q - d) * math.cos(a) + .3, 7.2 + y - d, (q - d) * math.sin(a))
                e = (q * math.cos(b) + .3, 7.2 + y, q * math.sin(b))
                g.append([mid, e] if s > 0 else [e, mid])
            h.surface(np.array(g), kyoumen(.62 if s > 0 else .74, i), two_sided=True, smooth=False)
    h.tube([(.3, 7.6, 0), (.3, 10.0, 0)], [.24, .34], kyoumen(.95), segs=5, n=3)
    m.locator('hana', 'hana', (.3, 9.6, 0))
    return m


# ================================================================ 釣鐘落とし
KANE = [(21, 95), (27, 90.5), (29.6, 84), (30.6, 70), (31.8, 52), (33.4, 32), (35.6, 16), (38.6, 5), (40, 0)]   # 鐘の輪郭（半径, 高さ）
ATSUMI = 4.6


def _kr(y):
    q = KANE[::-1]
    return float(np.interp(y, [b for _, b in q], [a for a, _ in q]))


@layer
def kane(c, tone=.40, seed=0, ura=False):
    """砂鉄の鋳肌。縦帯と横帯、池の間に渦の雲、草の間に風になびく砂丘の草"""
    c.base(GREY, tone if not ura else tone * .5)
    y, a = c.P[..., 1], np.arctan2(c.P[..., 0], -c.P[..., 2])
    c.tone += .10 * (c.n3(.35, seed, 3) - .5) + .05 * (c.n3(1.4, seed + 3, 2) - .5)
    if ura:
        c.tone += .05 * np.sin(y * .9)
        return
    c.tone = c.tone + .05 * np.clip((y - 10) / 80, 0, 1)
    def suji(on, d):                                                        # 盛り上がった筋: 上が明るく下が暗い
        c.tone = np.where(on, c.tone + d, c.tone)
    for h in (88, 66, 63.4, 40, 37.4, 20, 17.4):
        suji(np.abs(y - h) < .75, .20)
        suji(np.abs(y - h + 1.5) < .7, -.13)
    s = a * 33
    for k in range(-2, 3):                                                  # 縦帯は四方
        d = np.abs(((a - k * math.pi / 2 + math.pi) % (2 * math.pi)) - math.pi) * 33
        on = (y > 20) & (y < 66)
        suji(on & (np.abs(d - 4.6) < .7), .18)
        suji(on & (np.abs(d - 5.9) < .6), -.11)
    # 池の間の雲: 渦を巻く砂の煙。隣り合う渦を尾でつなぐ
    dd = np.abs(((a + math.pi / 4) % (math.pi / 2)) - math.pi / 4) * 33     # 縦帯からの隔たり
    pool = (y > 42) & (y < 61.5) & (dd > 7.5) & (dd < 52)
    u = ((a % (math.pi / 2)) - math.pi / 4) * 33
    for cx, cy, r, t in ((-9, 53, 6.4, 1), (5, 48, 5.2, -1), (13, 56, 4.2, 1)):
        q, w = np.hypot(u - cx, y - cy), np.arctan2(y - cy, (u - cx) * t)
        v = (q / 2.5 - w / (2 * math.pi)) % 1
        m = pool & (q < r)
        suji(m & (np.abs(v - .5) < .17), .22)
        suji(m & (np.abs(v - .80) < .10), -.10)
        tail = pool & (np.abs(y - cy + r * .86 - .8 * np.sin((u - cx) * .4)) < .6) & ((u - cx) * t > -1) & ((u - cx) * t < 13)
        suji(tail, .20)
    # 草の間: 同じ風に倒れる草
    g = (s % 7.2) / 7.2
    h = (y - 3) / 13
    blade = np.zeros(y.shape, bool)
    for o, tall, w in ((.18, 1.0, .055), (.42, .72, .05), (.66, .88, .05)):
        x = (g - o - .34 * h ** 2 + .5) % 1 - .5
        blade |= (np.abs(x) < w * (1.15 - h / tall)) & (h > 0) & (h < tall)
    suji(blade & (y < 16.4), .20)
    # 撞座: 砂紋の三重の輪（前と後ろ）
    for q0 in (0, math.pi):
        q = np.hypot((((a - q0 + math.pi) % (2 * math.pi)) - math.pi) * 34, y - 28.5)
        c.tone = np.where(q < 8, tone + .06, c.tone)
        for r in (2.2, 4.6, 7.2):
            suji(np.abs(q - r) < .62, .24)
    c.edge = .7


def _ring(y0, y1, a0, a1, n, m, lift=0.0, inner=False):
    g = []
    for i in range(m + 1):
        y = y1 + (y0 - y1) * i / m
        r = _kr(y) - (ATSUMI if inner else 0) + lift
        row = [(r * math.sin(math.radians(a)), y, -r * math.cos(math.radians(a))) for a in np.linspace(a0, a1, n + 1)]
        g.append(row[::-1] if not inner else row)
    return np.array(g)


def tsurigane():
    """砂鉄の大釣鐘。原点は口の中心（地面）、-Z が撞座。高さ 112px=7 ブロック。壁は 8×3 の欠片、肩は 4 つ、上に波の竜頭"""
    m = Model('jutsu/tsurigane', density=1, seed=211, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    k = m.bone('kane', 'root', (0, 60, 0))
    dan = ((0, 31), (31, 61), (61, 88))
    for j, (y0, y1) in enumerate(dan):
        for i in range(8):
            a0 = 45 * i - 22.5 + (22.5 if j == 1 else 0)
            mid = math.radians(a0 + 22.5)
            ym = (y0 + y1) / 2
            b = m.bone(f'w{j}{i}', 'kane', (_kr(ym) * math.sin(mid), ym, -_kr(ym) * math.cos(mid)))
            b.surface(_ring(y0, y1, a0, a0 + 45, 5, 4), kane(.42, 3), two_sided=False)
            b.surface(_ring(y0, y1, a0, a0 + 45, 4, 2, 0, True), kane(.40, 5, ura=True), two_sided=False)
            for a in (a0, a0 + 45):                                          # 割れ口
                w = math.radians(a)
                b.surface(np.array([[(q * math.sin(w), y, -q * math.cos(w)) for q in (_kr(y), _kr(y) - ATSUMI)] for y in (y1, (y0 + y1) / 2, y0)]), steel(tone=.56), two_sided=True)
            if j == 0:                                                       # 駒の爪: 口の厚い縁
                b.tube([(41.0 * math.sin(math.radians(a)), 1.4, -41.0 * math.cos(math.radians(a))) for a in np.linspace(a0, a0 + 45, 5)], 2.0, steel(tone=.42), segs=6, n=6)
                b.surface(np.array([[(q * math.sin(math.radians(a)), .0, -q * math.cos(math.radians(a))) for a in np.linspace(a0, a0 + 45, 5)] for q in (40.5, 40 - ATSUMI)]), steel(tone=.30), two_sided=True)
            if j == 2:                                                       # 乳: 砂の粒のように丸い
                for u in range(3):
                    for v in range(2):
                        a = math.radians(a0 + 7.5 + 15 * u)
                        y = 70.4 + 10.6 * v
                        q = _kr(y)
                        b.tube([(q * math.sin(a), y, -q * math.cos(a)), ((q + 3.4) * math.sin(a), y + .3, -(q + 3.4) * math.cos(a))], [1.9, 2.3, .7], steel(tone=.50), segs=6, n=3)
    for i in range(4):                                                       # 肩
        a0 = 90 * i
        mid = math.radians(a0 + 45)
        b = m.bone(f'k{i}', 'kane', (12 * math.sin(mid), 92, -12 * math.cos(mid)))
        g = [[(q * math.sin(math.radians(a)), y, -q * math.cos(math.radians(a))) for a in np.linspace(a0, a0 + 90, 7)] for q, y in ((0, 96.5), (12, 96), (21, 95), (27, 90.5), (29.0, 88))]
        b.surface(np.array(g), kane(.44, 7), two_sided=True)
    t = m.bone('ryuuzu', 'kane', (0, 96, 0))                                # 竜頭: 二つの砂の波が向き合って輪になる
    for s in (-1, 1):
        t.tube([(s * 11, 95, 0), (s * 13.5, 103, 0), (s * 9, 111, 0), (s * 1.5, 112.5, 0), (s * -1.0, 109, 0)], [4.0, 3.4, 2.9, 2.2, .8], steel(tone=.44, period=9), segs=7, n=12)
        t.tube([(s * 12.6, 103, 0), (s * 17.5, 107, 0), (s * 17, 112, 0), (s * 14, 111.5, 0)], [1.8, 1.4, .9, .3], steel(tone=.50), segs=5, n=8)
        t.tube([(s * 10.6, 109, 0), (s * 13.5, 114, 0), (s * 11, 117, 0), (s * 8.8, 115.5, 0)], [1.6, 1.2, .8, .3], steel(tone=.50), segs=5, n=8)
    m.locator('tsukiza', 'kane', (0, 28.5, -36))
    m.locator('waa', 'ryuuzu', (0, 110, 0))
    return m


def tsurigane_clips():
    g = np.random.default_rng(9)
    pcs = [f'w{j}{i}' for j in range(3) for i in range(8)] + [f'k{i}' for i in range(4)] + ['ryuuzu']
    # 固まる: 渦を巻いてきた欠片が、下の段から順にはまる
    a = Moves('tsurigane/katamaru', 14, 'hold', (0, 2))
    for n, b in enumerate(pcs):
        t = 1 + .28 * n
        q = g.uniform(0, 6.28)
        far = (90 * math.cos(q), g.uniform(-10, 60), 90 * math.sin(q))
        rot = tuple(g.uniform(-160, 160, 3))
        a.k(0, **{b: rot, b + '_pos': far, b + '_scl': (.15, .15, .15)}).k(max(.1, t - 1), **{b: rot, b + '_pos': far, b + '_scl': (.15, .15, .15)})
        a.k(t + 3.6, 'in_quad', **{b: (0, 0, 0), b + '_pos': (0, 0, 0), b + '_scl': (1.06, 1.06, 1.06)}).k(t + 5, 'out_quad', **{b + '_scl': (1, 1, 1)})
    # 着地のたわみ
    o = Moves('tsurigane/ochiru', 12, 'hold', (0, 2))
    o.k(0, kane_scl=(1.06, .90, 1.06)).k(2, 'out_quad', kane_scl=(.98, 1.04, .98)).k(5, 'inout_sine', kane_scl=(1.01, .99, 1.01)).k(9, 'inout_sine', kane_scl=(1, 1, 1))
    # 鳴る: 撞座から反対側へ波が二度走る。壁が膨らんで戻る
    out = [a, o]
    for name, amp, tilt in (('naru', 2.6, 3.0), ('naru_b', 4.2, 6.0)):
        w = Moves('tsurigane/' + name, 26, 'hold', (0, 2))
        w.k(0, kane=(0, 0, 0)).k(2, 'out_quad', kane=(tilt, 0, 0)).k(7, 'inout_sine', kane=(-tilt * .6, 0, 0)).k(13, 'inout_sine', kane=(tilt * .3, 0, 0)).k(20, 'inout_sine', kane=(0, 0, 0))
        for j in range(3):
            for i in range(8):
                an = math.radians(45 * i + (22.5 if j == 1 else 0))
                d = math.hypot(math.sin(an / 2) * 2.2, abs(j - .6) * .7)       # 撞座からの遠さ
                x, z = math.sin(an), -math.cos(an)
                w.k(0, **{f'w{j}{i}_pos': (0, 0, 0)}).k(d * 1.6 + .1, **{f'w{j}{i}_pos': (0, 0, 0)})
                for n, (t, v) in enumerate(((1.2, 1), (2.9, -.7), (4.8, .7), (6.9, -.45), (9.2, .4), (11.8, -.22), (15, 0))):
                    w.k(d * 1.6 + t, 'inout_sine', **{f'w{j}{i}_pos': (x * amp * v, 0, z * amp * v)})
        out.append(w)
    # 割れる: 撞かれた面から先に、向こうへ弾け飛ぶ
    b = Moves('tsurigane/wareru', 34, 'hold', (0, 2))
    for n in pcs:
        if n[0] == 'w':
            j, i = int(n[1]), int(n[2])
            an = math.radians(45 * i + (22.5 if j == 1 else 0))
            x, z = math.sin(an), -math.cos(an)
            late = 1.2 * (1 + math.cos(an + math.pi))
        else:
            x, z, late, j = g.uniform(-.5, .5), g.uniform(-.2, .8), 1.6, 3
        far = (x * g.uniform(50, 110), g.uniform(10, 50) + 14 * j, z * g.uniform(40, 80) + 55)
        rot = tuple(g.uniform(-200, 200, 3))
        b.k(0, **{n: (0, 0, 0), n + '_pos': (0, 0, 0), n + '_scl': (1, 1, 1)}).k(late + .1, **{n: (0, 0, 0), n + '_pos': (x * 2, 0, z * 2)})
        b.k(34, 'out_quad', **{n: rot, n + '_pos': far, n + '_scl': (.72, .72, .72)})
    out.append(b)
    return out


@layer
def koguchi(c, tone=.62):
    """丸太の木口: 年輪と割れ"""
    c.base(GREY, tone)
    q = np.hypot(c.P[..., 0], c.P[..., 1])
    c.tone += .10 * np.sin(q * 3.6 + .8 * c.n3(.5, 3)) - .10 * (q > 7.0)
    w = np.arctan2(c.P[..., 0], c.P[..., 1])
    for k, l in ((.4, 6), (2.3, 4.6), (4.4, 5.2)):
        c.tone = np.where((np.abs(((w - k + math.pi) % (2 * math.pi)) - math.pi) * q < .30) & (q < l) & (q > .8), .30, c.tone)


def shumoku():
    """撞木。原点は丸太の中心、-Z が撞く側。長さ 100px"""
    m = Model('jutsu/shumoku', density=1, seed=213, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    b = m.bone('maruta', 'root', (0, 0, 0))
    bark = [(8.2, 0), (9.0, 4), (9.3, 26), (9.6, 50), (9.4, 74), (9.0, 96), (8.0, 100)]
    ki = wood(GREY, axis='z', tone=.44, seed=5)
    b.lathe([(q, y - 50) for q, y in bark[::-1]], ki, segs=10, axis='z', smooth=True)
    for z, f in ((-50, 1), (50, -1)):
        ring = [(8.2 * math.cos(a) * f, 8.2 * math.sin(a), z) for a in np.linspace(0, 2 * math.pi, 11)]
        b.surface(np.array([ring, [(0, 0, z - 1.4 * f)] * 11]), koguchi(.66), two_sided=True)
    for i, z in enumerate((-46, -24, 24, 46)):
        t = m.bone(f'wa{i}', 'maruta', (0, 0, z))
        t.torus((0, 0, z), 9.4, 1.5 if i in (1, 2) else 1.9, steel(tone=.34) if i in (0, 3) else rope(GREY, tone=.60), segs=14, axis='z')
        if i in (1, 2):
            t.torus((0, 0, z + 2.6), 9.4, 1.4, rope(GREY, tone=.52), segs=14, axis='z')
            t.torus((0, 11.6, z + 1), 2.6, 1.0, steel(tone=.40), segs=8, axis='x')
    # 枝を払った跡
    for (x, y, z, dx, dy) in ((8.4, 3.2, -8, .9, .4), (-8.0, 4.0, 12, -.9, .45), (3.0, -8.8, 34, .3, -.95)):
        b.tube([(x, y, z), (x + 3.4 * dx, y + 3.4 * dy, z - 1)], [2.6, 1.9], wood(GREY, axis='y', tone=.36, seed=8), segs=6, n=2)
    for i in range(5):                                                       # 引き綱の房
        a = 2 * math.pi * i / 5
        f = m.bone(f'fusa{i}', 'maruta', (0, -9, 24))
        f.tube([(math.cos(a) * 1.4, -9, 24 + math.sin(a) * 1.4), (math.cos(a) * 2.2, -16, 24 + math.sin(a) * 2.2), (math.cos(a) * 2.6, -24, 24 + math.sin(a) * 2.6)], [.9, .8, .3], rope(GREY, tone=.56), segs=4, n=4)
    m.locator('ushiro', 'maruta', (0, 0, 52))
    m.locator('fr', 'maruta', (0, 13.6, -23))
    m.locator('bk', 'maruta', (0, 13.6, 25))
    return m


# ================================================================ 砂の小城
@layer
def nureta(c, tone=.5, seed=0, yubi=0.0):
    """湿った砂を桶で抜いた肌: 粒、横の締まり筋、所々の欠け。yubi=指で押した縦の溝"""
    c.base('suna', tone)
    y = c.P[..., 1]
    c.tone += .05 * np.sin(y * 1.9 + .8 * c.n3(.4, seed)) + .10 * (c.n3(.9, seed + 3, 2) - .5) + (c.rng.random((c.h, c.w)) - .5) * .10
    c.tone = np.where(c.n3(.55, seed + 9) > .80, c.tone - .16, c.tone)
    if yubi:
        a = np.arctan2(c.P[..., 0], c.P[..., 2])
        c.tone -= yubi * .16 * (np.abs(((a * 7) % 1) - .5) < .20)
    c.edge = .5


@layer
def kai(c, col='hone', tone=.62):
    """二枚貝の殻: 放射の筋と、年ごとの輪"""
    c.base(col, tone)
    c.tone += .10 * np.sin(c.U * 34) + .07 * np.sin(c.V * 16)


def _oke(b, x, z, r0, r1, y0, h, mat, segs=12, lip=1.0, top=True):
    """桶を伏せて抜いた砂の台。r0=裾 r1=上"""
    prof = ([(.05, y0 + h + .1)] if top else []) + [(r1 - .6, y0 + h), (r1, y0 + h - .6), (r0 + (r1 - r0) * .52, y0 + h * .5), (r0, y0 + 1.6), (r0 + lip, y0 + 1.3), (r0 + lip * .8, y0)]
    b.lathe(prof, mat, center=(x, 0, z), segs=segs)


def _kai(b, c, n, r, col='hone', tone=.62, seed=0):
    """壁に押しつけた貝。c=中心 n=外向き"""
    c, n = np.array(c, float), np.array(n, float) / np.linalg.norm(n)
    side = np.cross((0, 1, 0), n)
    side /= np.linalg.norm(side)
    up = np.cross(n, side)
    g = []
    for q in (0, .55, 1):
        g.append([tuple(c + side * r * q * math.sin(a) + up * r * (q * math.cos(a) * .95 - .55) + n * (1.1 * (1 - q * q) + .25)) for a in np.linspace(1.25, -1.25, 7)])
    b.surface(np.array(g), kai(col, tone), two_sided=True)


def sunanoshiro():
    """砂の小城。原点は地面の中心、-Z が門。高さ 40px=2.5 ブロック"""
    m = Model('jutsu/sunanoshiro', density=2, seed=231, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    d = m.bone('dai', 'root', (0, 0, 0))
    _oke(d, 0, 0, 15.5, 12.6, 0, 13, nureta(.50, 1), 16, 1.3)
    n = m.bone('ni', 'dai', (0, 13, 0))
    _oke(n, 0, 0, 10.0, 8.0, 13, 10, nureta(.54, 2), 14, .9)
    s = m.bone('san', 'ni', (0, 23, 0))
    _oke(s, .4, 0, 5.4, 4.2, 23, 7, nureta(.58, 3), 10, .7)
    s.lathe([(.3, 33.4), (2.0, 31.6), (3.6, 30)], nureta(.62, 4), center=(.4, 0, 0), segs=8)
    for i, a in enumerate(np.linspace(0, 2 * math.pi, 9)[:-1]):               # 指でつまんだ狭間
        for b, q, y, w in ((d, 11.6, 13, 1.9), (n, 7.2, 23, 1.4)):
            x, z = q * math.sin(a + .39), -q * math.cos(a + .39)
            b.lathe([(.05, y + 2.4), (w * .35, y + 2.2), (w * .8, y + 1.4), (w, y - .2)], nureta(.56, 5 + i), center=(x, 0, z), segs=6)
    for i, (x, z, h) in enumerate(((13.5, -11.5, 15), (-13.5, -11.5, 14), (14.5, 9.5, 12), (-14.0, 10.5, 13))):    # 茶碗で抜いた隅の櫓
        t = m.bone(f'yagura{i}', 'root', (x, 0, z))
        _oke(t, x, z, 4.9, 3.7, 0, h, nureta(.52, 11 + i), 10, .7)
        t.lathe([(.2, h + 4.6), (1.6, h + 2.4), (3.9, h - .3)], nureta(.60, 21 + i), center=(x, 0, z), segs=8)
    w = m.bone('hei', 'root', (0, 0, 0))                                      # 掌で寄せた低い塀
    for a, b_ in (((13.5, -11.5), (5.2, -16.5)), ((-13.5, -11.5), (-5.2, -16.5)), ((13.5, -11.5), (14.5, 9.5)), ((-13.5, -11.5), (-14, 10.5)), ((14.5, 9.5), (-14, 10.5))):
        a, b_ = np.array(a), np.array(b_)
        L = max(3, int(np.linalg.norm(b_ - a) / 4))
        nrm = np.array([(b_ - a)[1], -(b_ - a)[0]]) / np.linalg.norm(b_ - a) * 1.7
        rows = []
        for (q, y) in ((-1.25, 0), (-.8, 4.6), (0, 6.2), (.8, 4.6), (1.25, 0)):
            rows.append([((a + (b_ - a) * u / L + nrm * q)[0], max(0, y + (.8 * math.sin(u * 2.3 + a[0]) if y > 1 else 0)), (a + (b_ - a) * u / L + nrm * q)[1]) for u in range(L + 1)])
        w.surface(np.array(rows), nureta(.50, 31, .6), two_sided=True)
    g = m.bone('mon', 'root', (0, 0, -16))                                    # 門: 指で掘った穴と、小枝の扉枠
    arch = [(4.6 * math.cos(a), 1.0 + 7.6 * math.sin(a)) for a in np.linspace(0, math.pi, 9)]
    g.surface(np.array([[(x * k, y * k if y > 1.2 else y * k, -15.7 - .9 * (k > .9)) for x, y in arch] for k in (.02, .96)]), stone('sumi', .10), two_sided=True)
    g.tube([(x * 1.16, y * 1.10 - 1.0, -16.4) for x, y in arch], 1.35, nureta(.60, 41), segs=6, n=10)
    for x, l in ((-5.6, 10.5), (5.6, 11.2)):
        g.tube([(x, -.5, -17.4), (x * 1.02, l, -17.0)], .62, wood('ki', tone=.42, seed=3), segs=5, n=3)
    g.tube([(-7.2, 9.2, -17.6), (0, 9.9, -17.8), (7.0, 9.4, -17.5)], .56, wood('ki', tone=.46, seed=4), segs=5, n=4)
    k = m.bone('kazari', 'root', (0, 0, 0))                                   # 貝の飾り
    for i in range(9):
        a = -1.9 + 3.8 * i / 8
        if abs(a) < .42:
            continue
        _kai(k, (15.0 * math.sin(a), 6.4 + 1.2 * (i % 2), -15.0 * math.cos(a)), (math.sin(a), .1, -math.cos(a)), 2.7 + .5 * (i % 3), ('hone', 'E7A6A0', 'hone')[i % 3], .64)
    for i in range(6):
        a = 2 * math.pi * i / 6 + .5
        _kai(k, (9.6 * math.sin(a), 18.4, -9.6 * math.cos(a)), (math.sin(a), .1, -math.cos(a)), 1.9, ('E7A6A0', 'hone')[i % 2], .66)
    k.tube([(-1.2, 11.9, -15.4), (.4, 13.6, -15.0), (1.9, 12.4, -15.2), (.9, 11.2, -15.6), (.1, 12.0, -15.8)], [1.5, 1.3, 1.0, .7, .3], kai('hone', .66), segs=6, n=12)   # 門の上の巻貝
    h = m.bone('hata', 'san', (.4, 33, 0))                                    # 小枝の旗竿に、葉の旗
    h.tube([(.4, 31, 0), (.7, 37, .2), (.2, 43.6, 0)], [.55, .5, .36], wood('ki', tone=.40, seed=6), segs=5, n=6)
    h.tube([(.6, 38.4, .1), (2.6, 40.6, .3)], [.34, .2], wood('ki', tone=.44, seed=7), segs=4, n=2)
    f = m.bone('ha', 'hata', (.3, 42.4, 0))
    leaf = [[(.3 + u * 9.5, 42.4 + v * 2.7 * math.sin(math.pi * min(1, u * .92 + .05)) - .5 * u, .9 * math.sin(u * 5)) for u in np.linspace(0, 1, 8)] for v in (1, .02, -.02, -1)]
    f.surface(np.array(leaf), cloth('matsu', .5, tone=.56), two_sided=True)
    m.locator('mon', 'mon', (0, 1, -19))
    m.locator('hata', 'hata', (.2, 43, 0))
    m.locator('tento', 'san', (.4, 31, 0))
    return m


def shiro_clips():
    # 桶が抜ける: 下から上へ、ぽこ、ぽこ、と現れて弾む
    a = Moves('sunanoshiro/nuku', 16, 'hold', (0, 2))
    for i, b in enumerate(('hei', 'dai', 'yagura0', 'yagura1', 'yagura2', 'yagura3', 'ni', 'mon', 'kazari', 'san', 'hata')):
        t = (0, 0, 1.5, 2.2, 3.0, 3.6, 4, 5, 6, 7, 9.5)[i]
        a.k(0, **{b + '_scl': (.9, .01, .9)}).k(t + .01, **{b + '_scl': (.9, .01, .9)}).k(t + 2.2, 'out_quad', **{b + '_scl': (.92, 1.18, .92)}).k(t + 4, 'inout_sine', **{b + '_scl': (1.05, .93, 1.05)}).k(t + 6, 'inout_sine', **{b + '_scl': (1, 1, 1)})
    w = Moves('sunanoshiro/hatameku', 24, 'loop', (4, 4))
    w.wave('ha', (4, 16, 6), 2).wave('hata', (1.5, 0, 2.5), 1, .2)
    return [a, w]


def suna_hei():
    """指ほどの砂の兵。頭 6・胴 6・笠。16px で作り、描く時に 0.3 ブロックほどへ縮める。-Z が正面"""
    m = Model('jutsu/suna_hei', density=2, seed=237, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    b = m.bone('karada', 'root', (0, 3, 0))
    b.lathe([(1.6, 9.4), (2.6, 8.2), (3.3, 5.4), (3.0, 3.2), (1.6, 2.4)], nureta(.50, 3), segs=8)
    b.torus((0, 5.4, 0), 3.15, .5, nureta(.36, 4), segs=8, ring=4, axis='y')
    for x in (-1.5, 1.5):
        b.lathe([(1.2, 3.4), (1.3, 1.4), (1.7, 0)], nureta(.44, 5), center=(x, 0, -.2), segs=6)
    h = m.bone('atama', 'karada', (0, 9, 0))
    h.lathe([(.8, 14.6), (2.5, 13.2), (2.9, 11.4), (2.2, 9.6), (1.0, 9)], nureta(.60, 6), segs=8)
    for x in (-1.05, 1.05):
        h.cbox((x, 11.7, -2.75), (.75, 1.1, .5), stone('sumi', .12))
    h.lathe([(.2, 16.8), (2.2, 15.4), (5.4, 13.1), (5.5, 12.7)], nureta(.42, 7), segs=9)
    h.lathe([(5.4, 12.7), (.4, 14.6)], nureta(.30, 8), segs=9)
    for s, n in ((-1, 'te_r'), (1, 'te_l')):
        t = m.bone(n, 'karada', (s * 2.8, 8, 0))
        t.tube([(s * 2.6, 7.9, 0), (s * 3.9, 6.6, -1.2), (s * 3.4, 6.0, -3.2)], [1.05, 1.0, .9], nureta(.52, 9), segs=5, n=4)
    m.locator('te', 'te_r', (-3.4, 6.0, -3.4))
    return m


def hei_clips():
    t = Moves('suna_hei/tatsu', 40, 'loop', (2, 2)).wave('karada', (1.5, 0, 0), 2).wave('atama', (0, 14, 0), 1, .2)
    a = Moves('suna_hei/aruku', 8, 'loop', (1, 1)).wave('karada', (0, 6, 9), 1).wave('te_r', (34, 0, 0), 1, .0).wave('te_l', (-34, 0, 0), 1, .0).wave('atama', (0, -5, -6), 1)
    h = Moves('suna_hei/hiku', 10, 'hold', (1, 1))
    h.k(0, karada=(0, 0, 0), te_r=(0, 0, 0), te_l=(0, 0, 0)).k(6, 'out_quad', karada=(-10, -26, 0), te_r=(20, -34, 0), te_l=(26, 8, 0), atama=(6, 22, 0)).k(10, karada=(-11, -28, 0), te_r=(20, -36, 0), te_l=(26, 8, 0), atama=(6, 24, 0))
    b = Moves('suna_hei/banzai', 10, 'loop', (1, 1))
    b.cyc('te_r', [(0, 60, 0, -10), (.4, 118, 0, -16), (.7, 110, 0, -14)]).cyc('te_l', [(0, 60, 0, 10), (.4, 118, 0, 16), (.7, 110, 0, 14)]).cyc('atama', [(0, 0, 0, 0), (.4, 14, 0, 0), (.7, 10, 0, 0)]).cyc('karada', [(0, -6, 0, 0), (.4, 6, 0, 0), (.7, 4, 0, 0)])
    q = Moves('suna_hei/tsuku', 6, 'loop', (1, 1)).cyc('karada', [(0, 4, -14, 0), (.4, -20, 16, 0), (.7, -6, 0, 0)]).cyc('te_r', [(0, -20, 0, 0), (.4, 30, 0, 0), (.7, 6, 0, 0)]).cyc('te_l', [(0, 20, 0, 0), (.4, -6, 0, 0), (.7, 8, 0, 0)])
    return [t, a, h, b, q]


# ================================================================ 砂蜥蜴
@layer
def uroko(c, tone=.5, seed=0):
    """砂の鱗: 粒のそろった細かな凹凸に、背を渡る暗い帯"""
    c.base(GREY, tone)
    x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
    a = np.arctan2(x, y - 3)
    c.tone += .07 * np.sin(z * 3.1) * np.sin(a * 9 + z * 1.5) + .05 * (c.n3(.5, seed) - .5)
    top = np.clip(np.cos(a), 0, 1)
    c.tone -= .20 * top * (np.sin(z * .62 + .9 * np.abs(a)) > .35)
    c.tone += .16 * np.clip(-np.cos(a), 0, 1)
    c.edge = .4


def _ashi(m, name, parent, x, z, s, back):
    k = m.bone(name, parent, (x, 3.6, z))
    k.tube([(x, 3.6, z), (x + s * 4.2, 4.8, z + (1.8 if back else -1.4))], [1.5, 1.05], uroko(.46, 3), segs=6, n=3)
    f = m.bone(name + '2', name, (x + s * 4.2, 4.8, z + (1.8 if back else -1.4)))
    e = (x + s * 6.0, .5, z + (-.8 if back else -3.2))
    f.tube([(x + s * 4.2, 4.8, z + (1.8 if back else -1.4)), (x + s * 5.4, 2.4, z + (1.6 if back else -2.0)), e], [1.05, .85, .75], uroko(.50, 4), segs=6, n=4)
    for i, a in enumerate((-.9, -.45, 0, .45, .9)):                            # 五本の細い指
        w = a + (0 if s > 0 else math.pi) * 0
        dx, dz = s * math.cos(w) * 2.5, -abs(math.cos(w * .4)) * .8 + math.sin(w) * 2.4
        f.tube([e, (e[0] + dx * .6, .55, e[2] + dz * .6), (e[0] + dx, .2, e[2] + dz)], [.42, .36, .15], uroko(.40, 5), segs=4, n=3)


def _o(m, parent, z0, L, r0, seed=0):
    """尾。骨を五つ"""
    p = parent
    for i in range(5):
        a, b = z0 + L * i / 5, z0 + L * (i + 1) / 5
        n = m.bone(f'o{i}', p, (0, 3.2 - .4 * i, a))
        q = lambda t: r0 * (1 - t) ** .8 + .12
        n.tube([(0, 3.2 - .4 * i, a - .3), (0, 3.2 - .4 * (i + 1), b)], [q(i / 5), q((i + 1) / 5)], uroko(.48, seed + i), segs=7, n=4)
        p = f'o{i}'
    return p


def suna_tokage():
    """砂の蜥蜴。頭から尾まで 52px。-Z が頭"""
    m = Model('jutsu/suna_tokage', density=2, seed=241, max_size=512)
    m.bone('root', None, (0, 0, 0))
    k = m.bone('koshi', 'root', (0, 3.4, 6))
    k.tube([(0, 3.4, 9.4), (0, 3.7, 6), (0, 4.1, 1.6)], [2.7, 3.1, 3.5], uroko(.50, 1), segs=9, n=6, squash=.86)
    h = m.bone('mune', 'koshi', (0, 4.0, 1.8))
    h.tube([(0, 4.1, 2.2), (0, 4.2, -3), (0, 4.4, -8.4)], [3.5, 3.5, 2.5], uroko(.50, 2), segs=9, n=6, squash=.86)
    n = m.bone('kubi', 'mune', (0, 4.4, -8))
    n.tube([(0, 4.4, -7.6), (0, 4.9, -11), (0, 5.0, -12.6)], [2.5, 2.2, 2.7], uroko(.52, 3), segs=8, n=5)
    a = m.bone('atama', 'kubi', (0, 5, -12))
    a.tube([(0, 5.0, -11.6), (0, 5.4, -14.2), (0, 5.0, -17.2), (0, 4.4, -19.6)], [2.5, 3.0, 2.1, .9], uroko(.56, 4), segs=8, n=8, squash=.80)
    for s in (-1, 1):
        a.lathe([(.2, 7.7), (.95, 7.2), (1.15, 6.4), (.9, 5.6)], stone(GREY, .10), center=(s * 2.1, 0, -14.8), segs=6)
        a.tube([(s * 1.4, 7.0, -13.2), (s * 2.4, 7.7, -12.0), (s * 2.9, 7.3, -10.4)], [.6, .5, .15], uroko(.66, 6), segs=4, n=4)      # 目の後ろの砂の角
        _ashi(m, 'mae_' + 'rl'[s > 0], 'mune', s * 2.6, -5.4, s, False)
        _ashi(m, 'ato_' + 'rl'[s > 0], 'koshi', s * 2.4, 6.4, s, True)
    for i in range(7):                                                        # 背びれ: 風に削れた砂の稜
        z = -7 + 2.5 * i
        (h if z < 1.6 else k).horn([(0, 6.6 + .4 * math.sin(i), z), (0, 8.6 + .8 * math.sin(i * 1.4), z + 1.6)], .9, uroko(.64, 8), segs=4)
    _o(m, 'koshi', 8.6, 24, 2.7, 10)
    m.locator('kuchi', 'atama', (0, 4.2, -20))
    m.locator('ne', 'koshi', (0, 3.2, 9))
    return m


def tokage_clips():
    c = Moves('suna_tokage/hashiru', 8, 'loop', (1, 2))
    c.wave('koshi', (0, 15, 0), 1, 0).wave('mune', (0, -24, 0), 1, .06).wave('kubi', (0, 10, 0), 1, .12).wave('atama', (0, 9, 0), 1, .16)
    for i in range(5):
        c.wave(f'o{i}', (0, 15 + 4 * i, 0), 1, .10 + .11 * i)
    c.wave('root_pos', (0, .5, 0), 2, .1, (0, .3, 0))
    for n, ph, s in (('mae_r', 0, -1), ('ato_l', .04, 1), ('mae_l', .5, 1), ('ato_r', .54, -1)):
        # 前へ振り出し、着いて、後ろへ掻く
        c.cyc(n, [(0, 0, -42 * s, 14 * s), (.25, 0, 0, 26 * s), (.5, 0, 44 * s, 4 * s), (.75, 0, 4 * s, -6 * s)], ph)
        c.cyc(n + '2', [(0, 0, 0, -12 * s), (.25, 0, 0, 26 * s), (.5, 0, 0, 6 * s), (.75, 0, 0, -4 * s)], ph)
    return [c]


def tokage_o():
    """切り離した尾。根元が原点側"""
    m = Model('jutsu/tokage_o', density=2, seed=243, max_size=256)
    m.bone('root', None, (0, 0, 0))
    _o(m, 'root', 0, 24, 2.7, 10)
    m['o0'].surface(np.array([[(2.85 * math.sin(a), 3.2 + 2.85 * math.cos(a), -.35) for a in np.linspace(0, 2 * math.pi, 9)], [(0, 3.2, -1.2)] * 9]), uroko(.74, 3), two_sided=True)
    return m


def o_clips():
    c = Moves('tokage_o/haneru', 12, 'loop', (1, 2))
    for i in range(5):
        c.wave(f'o{i}', (10 + 5 * i, 24 + 9 * i, 0), 1, .13 * i, n=10)
    c.cyc('root', [(0, 0, 0, 0), (.3, -8, 46, 10), (.6, 6, -34, -12), (.8, -4, 14, 4)])
    c.cyc('root_pos', [(0, 0, 0, 0), (.15, 0, 4.5, 0), (.34, 0, 0, 0), (.62, 0, 6.5, 0), (.86, 0, 0, 0)])
    return [c]


SOU = [0, 0x120E0C, .5, 0x9A8468, 1, 0xFFF8E4]
KAGAMI = [0, 0x0A0A12, .25, 0x23242E, .5, 0x6E6A70, .75, 0xE8D9B8, 1, 0xFFFFFF]
HARI = [0, 0x3E6E74, .35, 0x9FD4CE, .7, 0xE6FBF4, 1, 0xFFFFFF]
SUNA_IRO = [0, 0x4A3018, .35, 0xA87C46, .65, 0xE2BC7C, 1, 0xFFF2CC]
KANE_IRO = [0, 0x07070B, .3, 0x1E2029, .55, 0x474A56, .8, 0x9298A6, 1, 0xEEF2F8]
KI_IRO = [0, 0x1E120C, .4, 0x6A4A30, .7, 0xB08A5C, 1, 0xF0DCB0]
BEASTS = {'tsurigane': (tsurigane, tsurigane_clips, None, KANE_IRO), 'sunanoshiro': (sunanoshiro, shiro_clips, None, SOU), 'suna_hei': (suna_hei, hei_clips, None, SOU), 'suna_tokage': (suna_tokage, tokage_clips, None, SUNA_IRO), 'tokage_o': (tokage_o, o_clips, None, SUNA_IRO), 'shumoku': (shumoku, lambda: [], None, KI_IRO), 'hari_kagami': (hari_kagami, hari_kagami_clips, None, KAGAMI), 'hari_ichirin': (hari_ichirin, lambda: [], None, HARI)}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
