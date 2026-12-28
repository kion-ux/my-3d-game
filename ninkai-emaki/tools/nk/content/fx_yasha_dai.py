"""大鐘坊のS級の模型: 北斗七重塔 yasha/nanatsu、除夜鯨音の撞木の鯨 yasha/geigyo

    tools/dev/heavy.sh python3 tools/nk/content/fx_yasha_dai.py [nanatsu …] [--view 出力先] [--quick]
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(HERE, '../..')))
sys.path.insert(0, os.path.abspath(os.path.join(HERE, '../../items')))

from yasha_models import DOU, KANE_R, ROKU, SUMIK, nami_mon, seidou  # noqa: E402
from nk.content import fx_beasts as B  # noqa: E402
from nk.content.fx_beasts import Moves  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import flat, glow, layer, rope, steel, wood  # noqa: E402

TAU = 2 * math.pi

# ================================================================ 北斗七重塔: 鐘が七つ積み上がった塔
TOU_K = [1.30 * (1 - .085 * i) for i in range(7)]                          # 重ねるほど細る
KOSHI = 9.0                                                                # 鐘の下の、灯の入った木の胴
TOU_Y = [KOSHI * TOU_K[0]]                                                 # 鐘の口の高さ
for _i in range(6):
    TOU_Y.append(TOU_Y[-1] + 27.6 * TOU_K[_i] + KOSHI * TOU_K[_i + 1])
TOU_TOP = TOU_Y[6] + 29.6 * TOU_K[6]


@layer
def kanehada(c, y0, k, seed=0):
    """鐘の肌を、その重の大きさで"""
    p = c.P
    c.P = (p - np.array([0, y0, 0])) / k
    seidou(seed)(c)
    nami_mon()(c)
    c.P = p


@layer
def kawara(c, seed=0):
    """青銅の屋根。隅へ流れる丸瓦の筋と、軒の丸い端"""
    c.base(DOU, .46)
    a = np.arctan2(c.P[..., 0], c.P[..., 2])
    q = (a * 40 / TAU) % 1
    c.tone += .20 * np.cos((q - .5) * TAU) * -1 + (c.n3(.5, seed, 3) - .5) * .22
    c.fill(ROKU, (c.n3(.22, seed + 4, 3) > .56) & (q > .22), None)
    c.edge = 1.2


@layer
def taruki(c):
    """軒の裏: 並ぶ垂木と、暗がり"""
    c.base(SUMIK, .30)
    a = np.arctan2(c.P[..., 0], c.P[..., 2])
    c.tone += np.where((a * 56 / TAU) % 1 < .5, .22, -.14)


@layer
def koushi(c, y0, k):
    """灯の入った格子の胴"""
    c.base(SUMIK, .40)
    a = (np.arctan2(c.P[..., 0], c.P[..., 2]) * 8 / TAU) % 1
    v = (c.P[..., 1] - y0) / (KOSHI * k)
    win = (np.abs(a - .5) < .34) & (v > .22) & (v < .82)
    bar = (((a * 9) % 1) < .24) | (np.abs(v - .52) < .05)
    m = win & ~bar
    c.fill((0x9A4A10, 0xF0A848, 0xFFE8B0), m, .72)


def noki(y0, k, up=True):
    """八角の軒。隅が反り上がる"""
    g = []
    for i in range(4):
        v = i / 3
        row = []
        for j in range(17):
            a = TAU * j / 16
            corner = 0.0 if j % 2 else 1.0
            octa = math.cos(math.pi / 8) / math.cos(((a + math.pi / 8) % (math.pi / 4)) - math.pi / 8)
            r = k * (11.0 + 19.0 * v) * (1 + (octa - 1) * v)
            y = y0 + k * ((4.2 if up else 1.4) * (1 - v) ** 1.6 - (1.2 if up else 2.4) * v + 3.6 * corner * v ** 2.2)
            row.append((r * math.sin(a), y, r * math.cos(a)))
        g.append(row if up else row[::-1])
    return np.array(g[::-1])


def nanatsu():
    """鐘を七つ重ねた塔。原点は根元の中心。鐘の口が、そのまま各重の軒になる"""
    m = Model('yasha/nanatsu', density=.75, seed=301, max_size=1024)
    m.bone('root', None, (0, 0, 0))
    d = m.bone('dai', 'root', (0, 0, 0))
    d.lathe([(.1, .5), (15, .5), (19, -.5), (20, -3), (17, -5), (.1, -5.4)], steel(tone=.34), segs=16, smooth=False)
    for i in range(7):
        k, y = TOU_K[i], TOU_Y[i]
        s = m.bone(f's{i}', 'root', (0, y - KOSHI * k, 0))
        s.lathe([(9.2 * k, y + 1), (9.2 * k, y - KOSHI * k)], koushi(y - KOSHI * k, k), segs=8, smooth=False)
        for j in range(8):                                                  # 灯の入った窓
            for u in (-1, 1):
                a0, a1 = TAU * (j + .5) / 8 + u * .05, TAU * (j + .5) / 8 + u * .26
                q = 9.2 * k * math.cos(math.pi / 8) / math.cos(.17) + .12
                s.surface(np.array([[(q * math.sin(a), y - KOSHI * k * h, q * math.cos(a)) for a in ((a0, a1) if u > 0 else (a1, a0))] for h in (.24, .74)]), flat((0xC06818, 0xF6B850, 0xFFF0C0), .7) + glow(0xFFC468, amount=1.0), two_sided=True)
        s.torus((0, y - KOSHI * k + .8, 0), 10.2 * k, .9 * k, wood(SUMIK, axis='x', tone=.42), axis='y', segs=8, ring=4)
        s.lathe([(q * k, y + h * k) for q, h in KANE_R[:1:-1]], kanehada(y, k, i), segs=14, density=.8)
        s.surface(noki(y, k), kawara(i), two_sided=False)
        s.surface(noki(y, k, False), taruki(), two_sided=False)
        for j in range(8):                                                  # 隅木と、金の先
            a = TAU * j / 8
            e = V(math.sin(a), 0, math.cos(a))
            tip = 30.0 * k
            s.tube([e * (12 * k) + V(0, y + 2.6 * k, 0), e * (22 * k) + V(0, y + .8 * k, 0), e * (tip + 1.5 * k) + V(0, y + 3.2 * k, 0)], [1.3 * k, 1.2 * k, .5 * k], seidou(12, .3), segs=4, n=4)
            if j % 2 == i % 2:                                              # 風鐸
                f = m.bone(f'f{i}{j // 2}', f's{i}', tuple(e * tip + V(0, y + 1.6 * k, 0)))
                o = e * tip + V(0, y + 1.6 * k, 0)
                f.tube([o, o + V(0, -2.2 * k, 0)], [.22 * k, .22 * k], steel(tone=.4), segs=4, n=2)
                f.lathe([(.3 * k, -2.0 * k), (1.1 * k, -2.6 * k), (1.35 * k, -5.0 * k), (1.9 * k, -5.8 * k)], seidou(14, .3), center=tuple(o), segs=6)
        for h in (3.9, 22.9):
            r = float(np.interp(h, [b for _, b in KANE_R], [a for a, _ in KANE_R])) * k
            s.torus((0, y + h * k, 0), r + .1, .55 * k, seidou(7, .16), axis='y', segs=14, ring=3)
    # 相輪
    t = m.bone('sourin', 's6', (0, TOU_TOP, 0))
    y = TOU_TOP - 1
    t.lathe([(.6, y + 60), (1.0, y + 56), (1.0, y + 8), (5, y + 7), (6.4, y + 3), (7.4, y)], seidou(20, .2), segs=8)
    for i in range(9):
        t.torus((0, y + 13 + 4.1 * i, 0), 5.6 - .34 * i, .62, seidou(21 + i, .34), axis='y', segs=8, ring=3)
    for j in range(4):                                                      # 水煙: 音の輪の形
        a = TAU * j / 4
        t.tube([(1.0 * math.sin(a), y + 50, 1.0 * math.cos(a)), (4.6 * math.sin(a), y + 53, 4.6 * math.cos(a)), (3.4 * math.sin(a), y + 57.5, 3.4 * math.cos(a)), (.6 * math.sin(a), y + 58, .6 * math.cos(a))], [.8, .7, .5, .2], seidou(33, .4), segs=4, n=7)
    t.lathe([(.05, y + 66), (1.7, y + 62.6), (1.9, y + 61), (.6, y + 59)], flat((0xB87020, 0xF4C060, 0xFFF2C8), .7) + glow(0xFFD890, amount=1.0), segs=8)
    m.locator('ne', 'root', (0, 0, 0))
    m.locator('saki', 'sourin', (0, y + 62, 0))
    return m


def _sori(M, t, ease, deg, lead=0.0):
    """塔をしならせる。deg=根元から先までの曲がり（正で前 -Z へ）。曲がりは上ほど強い"""
    ch = {}
    pos = np.zeros(3)
    prev = V(0, 0, 0)
    ang = 0.0
    for i in range(7):
        y = TOU_Y[i] - KOSHI * TOU_K[i]
        base = V(0, y, 0)
        seg = y - (TOU_Y[i - 1] - KOSHI * TOU_K[i - 1] if i else 0)
        pos = pos + V(0, seg * math.cos(ang), -seg * math.sin(ang))
        ang += math.radians(deg) * (1 + .22 * i) / 11.6
        ch[f's{i}'] = (-math.degrees(ang), 0, 0)
        ch[f's{i}_pos'] = tuple(pos - base)
    M.k(t, ease, **ch)


def nanatsu_clips():
    # 積む: 下の重から順に落ちてきて、はまるたびに沈む。35 tick
    a = Moves('nanatsu/tsumu', 44, 'hold', (0, 3))
    for i in range(7):
        t = 5 + 4.2 * i
        n = f's{i}'
        a.k(0, **{n: (0, 160, 0), n + '_pos': (0, 150, 0), n + '_scl': (.02, .02, .02)}).k(max(.1, t - 5), **{n: (0, 160, 0), n + '_pos': (0, 150, 0), n + '_scl': (.02, .02, .02)})
        a.k(max(.2, t - 4.4), 'linear', **{n + '_scl': (.9, 1.2, .9)})
        a.k(t, 'in_quad', **{n: (0, 0, 0), n + '_pos': (0, 0, 0), n + '_scl': (1.10, .80, 1.10)}).k(t + 2, 'out_quad', **{n + '_scl': (.97, 1.05, .97)}).k(t + 4, 'inout_sine', **{n + '_scl': (1, 1, 1)})
        for j in range(4):
            a.k(0, **{f'f{i}{j}': (0, 0, 0)}).k(t, **{f'f{i}{j}': (0, 0, 0)}).k(t + 2, 'out_quad', **{f'f{i}{j}': (26, 0, 18)}).k(t + 5, 'inout_sine', **{f'f{i}{j}': (-18, 0, -12)}).k(t + 9, 'inout_sine', **{f'f{i}{j}': (8, 0, 6)}).k(t + 13, 'inout_sine', **{f'f{i}{j}': (0, 0, 0)})
    # 担がれて揺れる
    y = Moves('nanatsu/yureru', 48, 'loop', (4, 4))
    for n in range(13):
        s = math.sin(TAU * n / 12)
        _sori(y, 48 * n / 12, 'inout_sine', 9 * s)
    for i in range(7):
        for j in range(4):
            y.wave(f'f{i}{j}', (16, 0, 10), 2, .07 * i + .1 * j, n=8)
    # 振り下ろす: 26 で地を打つ。先が遅れて付いてくる
    f = Moves('nanatsu/furu', 34, 'hold', (3, 1))
    for t, e, g in ((0, 'linear', 0), (8, 'inout_sine', 16), (14, 'inout_sine', 24), (20, 'in_quad', -34), (24.5, 'linear', -42), (26, 'in_quad', 4), (28, 'out_quad', -6), (31, 'inout_sine', 2), (34, 'inout_sine', 0)):
        _sori(f, t, e, g)
    for i in range(7):
        for j in range(4):
            f.k(0, **{f'f{i}{j}': (0, 0, 0)}).k(14, **{f'f{i}{j}': (-30, 0, 0)}).k(24, **{f'f{i}{j}': (80, 0, 0)}).k(26.4, 'out_quad', **{f'f{i}{j}': (-70, 0, 20)}).k(34, 'inout_sine', **{f'f{i}{j}': (-88, 0, 0)})
    # 崩れる: 寝た塔が、重ごとに外れて転がる（+Z が上）
    b = Moves('nanatsu/kuzure', 60, 'hold', (1, 2))
    g = np.random.default_rng(5)
    for i in range(7):
        n = f's{i}'
        sx = 1 if i % 2 else -1
        out, along, roll = sx * g.uniform(16, 40), 10 * i + g.uniform(-4, 8), sx * g.uniform(150, 330)
        t = .6 * i
        b.k(0, **{n: (0, 0, 0), n + '_pos': (0, 0, 0)}).k(t + .1, **{n: (0, 0, 0), n + '_pos': (0, 0, 0)})
        b.k(t + 7, 'out_quad', **{n: (g.uniform(-14, 14), roll * .4, sx * -10), n + '_pos': (out * .4, along * .6, 16)})
        b.k(t + 14, 'in_quad', **{n: (0, roll * .66, sx * -18), n + '_pos': (out * .7, along * .9, 0)})
        b.k(t + 19, 'out_quad', **{n: (g.uniform(-6, 6), roll * .8, sx * -24), n + '_pos': (out * .85, along, 5)})
        b.k(t + 24, 'in_quad', **{n: (0, roll * .92, sx * -26), n + '_pos': (out * .95, along, 0)}).k(56, 'out_quad', **{n: (0, roll, sx * -28), n + '_pos': (out, along, 0)})
    return [a, y, f, b]


# ================================================================ 除夜鯨音: 撞木でできた鯨
GEI = [(30, -150), (35, -138), (39, -112), (41, -78), (41, -36), (38, 6), (31.5, 46), (23, 84), (15, 116), (9, 140)]   # (半径, z)。-Z が撞く側
KIRE = (-150, -78, -36, 6, 46, 84, 116, 140)


def _gr(z):
    return float(np.interp(z, [b for _, b in GEI], [a for a, _ in GEI]))


@layer
def keyaki(c, seed=0, tone=.42):
    """煤けた欅の丸太。長い木目、割れ目、腹には鑿で彫った畝"""
    c.base((0x1C140E, 0x5A3E28, 0xB08A5C), tone)
    a, z = np.arctan2(c.P[..., 0], c.P[..., 1]), c.P[..., 2]
    g = c.n3(.05, seed, 3)
    me = np.sin((a * 9 + g * 6 + .012 * z) * 3.0)
    c.tone += .14 * me + (c.n3(.35, seed + 2, 2) - .5) * .22
    c.tone = np.where((np.abs(((a * 5.1 + g * 2.2) % 1) - .5) < .035) & (c.n3(.06, seed + 7) > .52), .10, c.tone)
    une = (np.abs(a) > 2.05) & (z < 46)                                     # 腹の畝
    c.tone = np.where(une, tone - .02 + .24 * np.cos(a * 34), c.tone)
    c.edge = 1.0


@layer
def nenrin(c, tone=.60):
    """撞き続けて擦れた木口: 年輪と、鐘に当たって光る真ん中"""
    c.base((0x2A1A10, 0x8A6238, 0xE8C48A), tone)
    r = np.hypot(c.P[..., 0], c.P[..., 1])
    c.tone += .15 * np.sin(r * 1.15 + c.n3(.08, 3) * 7) + .20 * np.clip(1 - r / 13, 0, 1) - .16 * np.clip((r - 22) / 8, 0, 1)
    a = np.arctan2(c.P[..., 0], c.P[..., 1])
    c.tone = np.where((np.abs(((a * .96 + 1.1) % 1) - .5) < .012 + .010 * r / 30) & (r > 5), .12, c.tone)


def _tsutsu(z0, z1, a0, a1, n=5, seg=18, k=1.0, down=0.0):
    """丸太の一節。a は真上から測った角（度）"""
    g = []
    for i in range(n + 1):
        z = z1 + (z0 - z1) * i / n
        r = _gr(z) * k
        g.append([(r * math.sin(math.radians(a)), r * .94 * math.cos(math.radians(a)) - down, z) for a in np.linspace(a1, a0, seg + 1)])
    return np.array(g)


def geigyo():
    """撞木の鯨。原点は胴の中ほど、-Z が撞く木口。長さ 310px"""
    m = Model('yasha/geigyo', density=.62, seed=317, max_size=1024)
    m.bone('root', None, (0, 0, 0))
    m.bone('b2', 'root', (0, 0, -15))
    m.bone('b1', 'b2', (0, 0, -36))
    m.bone('b0', 'b1', (0, 0, -78))
    m.bone('b3', 'b2', (0, 0, 6))
    m.bone('b4', 'b3', (0, 0, 46))
    m.bone('b5', 'b4', (0, 0, 84))
    m.bone('b6', 'b5', (0, 0, 116))
    for i in range(1, 7):
        b = m[f'b{i}']
        z0, z1 = KIRE[i], KIRE[i + 1]
        b.surface(_tsutsu(z0 - 3, z1 + 1, -180, 180, 4, 22), keyaki(i), two_sided=False)
        # 節の継ぎ目: 鉄の箍と、撞木を吊っていた綱
        r = _gr(z0)
        b.torus((0, 0, z0), r * .985, 2.1, steel((0x101216, 0x33373E, 0x8A929C), tone=.42), segs=22, ring=5, axis='z')
        if i in (1, 3, 5):
            for q in (5, 9.4, 13.8):
                b.torus((0, 0, z0 + q), _gr(z0 + q) * .985, 2.6, rope((0x4A3218, 0xA47E48, 0xEACB90), pitch=2.4, tone=.5), segs=22, ring=5, axis='z')
            for s in (-1, 1):                                               # 垂れる綱と房
                n = f'tsuna{i}' + 'lr'[s > 0]
                x, y = s * _gr(z0 + 9) * .96, -6
                t = m.bone(n, f'b{i}', (x, y, z0 + 9))
                t.tube([(x, y, z0 + 9), (x * 1.07, y - 16, z0 + 11), (x * 1.04, y - 32, z0 + 12)], [2.4, 2.2, 2.0], rope((0x4A3218, 0xA47E48, 0xEACB90), pitch=2.2, tone=.5), segs=6, n=5)
                t2 = m.bone(n + '2', n, (x * 1.04, y - 32, z0 + 12))
                t2.tube([(x * 1.04, y - 32, z0 + 12), (x * 1.04, y - 36, z0 + 12), (x * 1.02, y - 46, z0 + 12.6)], [3.4, 4.2, 5.0], rope((0x4A3218, 0xA47E48, 0xEACB90), pitch=5, tone=.44), segs=7, n=4)
    # 頭: 上は一本の丸太、下は開く顎
    h = m['b0']
    h.surface(_tsutsu(-150, -74, -122, 122, 6, 18), keyaki(9, .44), two_sided=False)
    h.surface(np.array([[(26 * math.sin(a) * q, 26 * math.cos(a) * q * .9 - 2, -120 - 0 * q) for a in np.linspace(0, TAU, 13)] for q in (1, 0)]), flat((0x0A0504, 0x1E0E08, 0x3A1C10), .3), two_sided=True)
    f = [[(_gr(-150) * q * math.sin(math.radians(a)), max(_gr(-150) * q * .94 * math.cos(math.radians(a)), -16.0), -150 - 2.4 * (1 - q ** 2)) for a in np.linspace(180, -180, 25)] for q in (1, .55, 0.02)]
    h.surface(np.array(f), nenrin(), two_sided=True)
    h.torus((0, 0, -147), _gr(-147) * .98, 2.2, steel((0x101216, 0x33373E, 0x8A929C), tone=.46), segs=22, ring=5, axis='z', arc=(0, 360))
    j = m.bone('ago', 'b0', (0, -18, -84))
    g = []
    for i in range(7):
        z = -78 + (-146 + 78) * i / 6
        r = _gr(z) * (1.0 - .10 * (i / 6) ** 2)
        g.append([(r * math.sin(math.radians(a)), r * .94 * math.cos(math.radians(a)), z) for a in np.linspace(120, 240, 13)])
    j.surface(np.array(g), keyaki(11, .40), two_sided=True)
    lip = [g[i][0] for i in range(1, 7)] + [g[6][k] for k in range(2, 11, 2)] + [g[i][12] for i in range(6, 0, -1)]
    j.tube(lip, [2.0] * len(lip), wood(SUMIK, axis='x', tone=.56), segs=5, n=24)
    for s in (-1, 1):                                                       # 目: 金の大鋲
        x = s * 38.0
        h.lathe([(.05, 3.4), (3.0, 2.6), (4.8, 0), (5.6, -1.2)], flat((0x7A4A12, 0xE8AC48, 0xFFF4CC), .72) + glow(0xFFD078, amount=.9), center=(x, 3, -100), axis='x' , segs=10, rot=(0, 0, 0) if s > 0 else (0, 180, 0), pivot=(x, 3, -100))
        h.tube([(x * .97, 9.5, -110), (x * 1.045, 11.6, -100), (x * 1.0, 9.0, -88)], [1.6, 2.4, 1.2], wood(SUMIK, axis='x', tone=.30), segs=5, n=7)
        for i in range(5):                                                  # 頭の鋲
            h.lathe([(.05, 1.6), (1.4, 1.1), (1.9, 0)], steel((0x101216, 0x33373E, 0x8A929C), tone=.6), center=(s * (_gr(-138 + 11 * i) * math.sin(.75)), _gr(-138 + 11 * i) * .94 * math.cos(.75), -138 + 11 * i), segs=6)
        # 胸びれ: 櫂のように削った板。二つ折れ
        n = 'hire_' + 'lr'[s > 0]
        p = m.bone(n, 'b1', (s * 36, -14, -62))

        def ita(z0, w0, z1, w1, z2, w2, x0, x1, x2, y0, y1, y2, th=2.4):
            top = [[(s * x0, y0 + th, z0 - w0), (s * x0, y0 + th * 1.3, z0), (s * x0, y0 + th, z0 + w0)], [(s * x1, y1 + th * .8, z1 - w1), (s * x1, y1 + th, z1), (s * x1, y1 + th * .8, z1 + w1)], [(s * x2, y2 + th * .4, z2 - w2), (s * x2, y2 + th * .5, z2), (s * x2, y2 + th * .4, z2 + w2)]]
            bot = [[(a, b - 2 * th * (.8 if i else 1), c) for a, b, c in row] for i, row in enumerate(top)]
            return np.array(top), np.array(bot)
        up, lo = ita(-60, 13, -50, 14, -36, 12, 34, 56, 78, -14, -20, -28)
        for q in (up, lo):
            p.surface(q, wood((0x1C140E, 0x5A3E28, 0xB08A5C), axis='x', tone=.50, seed=3), two_sided=True)
        for e in (0, 2):
            p.surface(np.array([up[:, e], lo[:, e]]), wood(SUMIK, axis='x', tone=.60), two_sided=True)
        p2 = m.bone(n + '2', n, (s * 78, -28, -36))
        up, lo = ita(-36, 12, -18, 9, 4, 2.4, 78, 98, 118, -28, -35, -41, 1.8)
        for q in (up, lo):
            p2.surface(q, wood((0x1C140E, 0x5A3E28, 0xB08A5C), axis='x', tone=.50, seed=4), two_sided=True)
        for e in (0, 2):
            p2.surface(np.array([up[:, e], lo[:, e]]), wood(SUMIK, axis='x', tone=.60), two_sided=True)
        # 尾びれ
        o = m.bone('o_' + 'lr'[s > 0], 'b6', (s * 4, 0, 136))
        T = [[(s * 3, 2.4, 130), (s * 3, 3.0, 142), (s * 3, 2.0, 152)], [(s * 26, 3.4, 138), (s * 26, 4.0, 150), (s * 26, 3, 160)], [(s * 50, 5, 153), (s * 50, 5.4, 162), (s * 50, 5, 169)], [(s * 68, 7.4, 172), (s * 68, 7.6, 175), (s * 68, 7.4, 178)]]
        L_ = [[(a, b - 4.6 * (1 - i * .28), c) for a, b, c in r] for i, r in enumerate(T)]
        for q in (np.array(T), np.array(L_)):
            o.surface(q, wood((0x1C140E, 0x5A3E28, 0xB08A5C), axis='x', tone=.50, seed=6), two_sided=True)
        for e in (0, 2):
            o.surface(np.array([np.array(T)[:, e], np.array(L_)[:, e]]), wood(SUMIK, axis='x', tone=.60), two_sided=True)
    m.locator('kuchi', 'b0', (0, -4, -152))
    m.locator('shio', 'b0', (0, 38, -96))
    return m


def geigyo_clips():
    # 泳ぐ: 背が大きくうねり、尾が遅れて煽る。40 tick
    s = Moves('geigyo/oyogu', 40, 'loop', (6, 6))
    s.wave('b2', (5, 0, 0), 1, 0).wave('b1', (-4, 0, 0), 1, .06).wave('b0', (-5, 0, 0), 1, .10)
    for i, b in enumerate(('b3', 'b4', 'b5', 'b6')):
        s.wave(b, (6 + 3.5 * i, 0, 0), 1, .10 + .09 * i)
    s.wave('root_pos', (0, 7, 0), 1, .02).wave('ago', (-3, 0, 0), 1, .2, (-5, 0, 0))
    for q, m in (('r', 1), ('l', -1)):
        s.wave('hire_' + q, (6, 0, 20 * m), 1, .22, (0, 0, 4 * m)).wave('hire_' + q + '2', (0, 0, 22 * m), 1, .34).wave('o_' + q, (0, 0, 16 * m), 1, .52)
        for i in (1, 3, 5):
            s.wave(f'tsuna{i}{q}', (15, 0, 5 * m), 1, .2 + .06 * i, (22, 0, 0)).wave(f'tsuna{i}{q}2', (18, 0, 0), 1, .32 + .06 * i, (14, 0, 0))
    # 撞く: 引いて、背を丸め、木口から真っ直ぐに。18 で当たる
    t = Moves('geigyo/tsuku', 44, 'hold', (5, 4))
    pose = lambda a: dict(b1=(a[0], 0, 0), b0=(a[1], 0, 0), b3=(a[2], 0, 0), b4=(a[2] * 1.2, 0, 0), b5=(a[2] * 1.4, 0, 0), b6=(a[2] * 1.7, 0, 0), ago=(a[3], 0, 0), root_pos=(0, a[4], a[5]))
    t.k(0, **pose((0, 0, 0, -5, 0, 0))).k(11, 'inout_sine', **pose((-9, -10, 13, -34, 10, 60))).k(14, 'inout_sine', **pose((-10, -11, 15, -36, 11, 66)))
    t.k(18, 'in_expo', **pose((1, 2, -9, 0, 0, -14))).k(21, 'out_quad', **pose((3, 4, 11, 0, 3, 10))).k(27, 'inout_sine', **pose((-2, -2, -6, -8, 0, 26))).k(44, 'inout_sine', **pose((0, 0, 0, -5, 0, 20)))
    for q, m in (('r', 1), ('l', -1)):
        t.k(0, **{'hire_' + q: (0, 0, 0), 'hire_' + q + '2': (0, 0, 0), 'o_' + q: (0, 0, 0)}).k(13, 'inout_sine', **{'hire_' + q: (0, 20 * m, 40 * m), 'hire_' + q + '2': (0, 0, 26 * m), 'o_' + q: (0, 0, 18 * m)})
        t.k(18, 'in_quad', **{'hire_' + q: (0, -50 * m, -14 * m), 'hire_' + q + '2': (0, -20 * m, -20 * m), 'o_' + q: (0, 0, -26 * m)}).k(26, 'out_quad', **{'hire_' + q: (0, -20 * m, 16 * m), 'hire_' + q + '2': (0, 0, 16 * m), 'o_' + q: (0, 0, 14 * m)}).k(44, 'inout_sine', **{'hire_' + q: (0, 0, 0), 'hire_' + q + '2': (0, 0, 0), 'o_' + q: (0, 0, 0)})
    return [s, t]


KANE_IRO = [0, 0x120E0A, .3, 0x3A2E1E, .55, 0x7A6840, .8, 0xC8AC6C, 1, 0xFFF2C8]
BEASTS = {'nanatsu': (nanatsu, nanatsu_clips, None, KANE_IRO), 'geigyo': (geigyo, geigyo_clips, None, KANE_IRO)}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
