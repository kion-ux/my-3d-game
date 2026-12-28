"""繰音のS級「天の十指」の大きな手 yasha/te_r・te_l。古い木彫りの、糸で動く手。

    tools/dev/heavy.sh python3 tools/nk/content/fx_yasha_kuri.py [te_r te_l] [--view 出力先] [--quick]

原点は手首。束縛姿勢では五本の指がみな真下(-Y)へ伸び、掌は正面(-Z)を向く。指は f0(親指)〜f4(小指) の三節 a b c。
どの指を立て、どれを握るかは client.yasha.kurine.Te が毎フレーム決める。指先の locator は saki0〜4。
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(HERE, '../..')))
sys.path.insert(0, os.path.abspath(os.path.join(HERE, '../../items')))

from nk.content import fx_beasts as B  # noqa: E402
from nk.content.fx_beasts import Moves  # noqa: E402
from nk.mathx import fbm, noise, smoothstep  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import cloth, flat, gold, hem, lacquer, layer, rope, steel, wagara, wood  # noqa: E402

TAU = 2 * math.pi
HINOKI = (0x24140C, 0x7A4E2C, 0xD8AA70)                                    # 手脂で飴色になった檜
KINPAKU = (0x4E3212, 0xA67A30, 0xF2D48A)                                   # 煤けた金箔
SUSU = (0x0E0907, 0x32221A, 0x7C5C44)                                      # 節の奥の煤
KIN = (0x7A4A12, 0xD79E2E, 0xFFE89A)
KUROU = (0x07060A, 0x1A171E, 0x5A5260)
SHUI = (0x4A0A10, 0xB01E24, 0xF26A50)


@layer
def ki_hada(c, seed=0, tone=.50, haku=.20):
    """木彫りの肌: 鑿の面、縦の木目、乾いた割れ。所々に、剥げ残った金箔"""
    c.base(HINOKI, tone)
    p = c.P
    n = noise(p * np.array([.16, .05, .16]), 1, c.seed_mat + seed)
    ring = np.sin((n * 13 + p[..., 0] * .10 + p[..., 2] * .14) * TAU * .5)
    c.tone += .085 * ring + (fbm(p * np.array([.9, .12, .9]), 1, c.seed_mat + seed + 2, 2) - .5) * .20
    c.tone += (np.floor(noise(p * .21, 1, c.seed_mat + seed + 3) * 6) / 6 - .42) * .20     # 鑿
    k = noise(p * np.array([.55, .045, .55]), 1, c.seed_mat + seed + 11)
    c.tone = np.where(np.abs(k - .5) < .012, c.tone - .30, c.tone)                         # 割れ
    g = fbm(p * .15, 1, c.seed_mat + seed + 21, 3)
    g = g + (noise(p * 1.1, 1, c.seed_mat + seed + 6) - .5) * .10                          # 剥げの縁は細かく欠ける
    m = g > .66 - .22 * haku
    e = (g > .640 - .22 * haku) & ~m
    if m.any():
        c.fill(KINPAKU, m, .46 + (noise(p * .7, 1, c.seed_mat + 5) - .5) * .30 + .12 * ring)
    c.tone[e] -= .11
    c.edge = 1.1


@layer
def shimon(c, at, r, seed=0):
    """指の腹の、渦の彫り"""
    q = c.P - V(at)
    d = np.sqrt(q[..., 0] ** 2 + (q[..., 1] * .72) ** 2)
    m = (d < r) & (c.P[..., 2] < at[2] + 1.5)
    w = np.sin((d * 1.05 + np.arctan2(q[..., 0], q[..., 1]) / TAU) * TAU)
    c.tone = np.where(m & (w > .45), c.tone - .17, c.tone)


def _oval(cx, cz, w, z0, z1, y, seg=16, p=2.5):
    """丸みのある四角の断面。w=半幅 z0=掌の側(-Z)の厚み z1=甲の側"""
    out = []
    for j in range(seg + 1):
        a = TAU * j / seg
        s, c = math.sin(a), math.cos(a)
        x = math.copysign(abs(s) ** (2 / p), s) * w
        z = math.copysign(abs(c) ** (2 / p), c) * (z1 if c > 0 else z0)
        out.append((cx + x, y, cz + z))
    return out


def fushi(m, b, o, d, L, r0, r1, seed, last=False, s=1):
    """指の一節。o から d（単位ベクトル）へ長さ L。両端が膨らみ、腹は柔らかい"""
    ex = V(1, 0, 0) - d * d[0]
    ex /= np.linalg.norm(ex)
    ez = np.cross(ex, d) * -1
    if ez[2] < 0:
        ez = -ez
    g = []
    prof = ((.06, .70), (.13, .93), (.24, 1.0), (.42, .93), (.60, .92), (.80, 1.0), (.92, .95), (.985, .72)) if not last else ((.06, .70), (.13, .92), (.26, .98), (.46, .95), (.66, .97), (.82, .90), (.93, .68), (.985, .36), (1.0, .04))
    for u, k in prof:
        r = (r0 + (r1 - r0) * u) * k
        pad = 1 + (.10 if not last else .18) * math.sin(math.pi * min(1, max(0, (u - .1) / .85)))
        row = []
        for j in range(13):
            a = TAU * j / 12
            q = o + d * (L * u) + ex * (math.sin(a) * r) + ez * (math.cos(a) * r * (.88 if math.cos(a) > 0 else .92 * pad))
            row.append(tuple(q))
        g.append(row if s > 0 else row)
    mat = ki_hada(seed, .52)
    if last:
        mat = mat + shimon(tuple(o + d * (L * .62) - ez * r1), r1 * 1.05, seed)
    b.surface(np.array(g), mat, two_sided=True, name='fushi')
    if last:                                                                # 爪: 金の薄板
        N = []
        for u in (.44, .56, .70, .84, .93):
            r = (r0 + (r1 - r0) * u) * (.98 if u < .8 else .86 if u < .9 else .70)
            w = .74 if .5 < u < .9 else .58
            N.append([tuple(o + d * (L * u) + ex * (math.sin(a) * r * w) + ez * (r * .90 * math.cos(a * .8) + .42)) for a in np.linspace(-1.0, 1.0, 6)])
        b.surface(np.array(N), gold(tone=.62) + hem('kin', .3, sides='tb', line=False), two_sided=True, name='tsume')


def tama(b, o, r, d, ring=True):
    """節の珠: 黒漆の玉と、金の軸"""
    b.lathe([(.05, r)] + [(r * math.sin(a), r * math.cos(a)) for a in np.linspace(.35, math.pi - .35, 6)] + [(.05, -r)], lacquer(KUROU, tone=.42, at=.3), center=tuple(o), segs=10, name='tama')
    if ring:
        b.lathe([(.05, r * 1.16), (r * .30, r * 1.13), (r * .38, r * .92), (r * .38, -r * .92), (r * .30, -r * 1.13), (.05, -r * 1.16)], gold(tone=.58), center=tuple(o), axis='x', segs=8, name='jiku')


YUBI = (  # 付け根(右手), 向き, 三節の長さ, 半径
    ((16.0, -13.0, -3.0), (.62, -.77, -.14), (15.5, 13.0, 12.0), 5.5),
    ((14.6, -37.0, -.4), (0, -1, 0), (18.5, 13.5, 11.5), 4.7),
    ((4.9, -39.0, -.2), (0, -1, 0), (20.5, 15.0, 12.0), 4.9),
    ((-4.8, -38.0, -.2), (0, -1, 0), (19.0, 14.0, 11.6), 4.7),
    ((-13.8, -34.5, -.4), (0, -1, 0), (15.0, 11.0, 10.4), 4.1))


def te(name, s):
    m = Model('yasha/' + name, density=2.2, seed=401 + s, max_size=1024)
    t = m.bone('te', None, (0, 0, 0))
    # 掌と甲
    G = []
    for y, w, z0, z1, cx in ((1.5, 8.6, 6.0, 5.8, 0), (-3, 9.4, 6.6, 6.0, .3), (-9, 12.8, 7.6, 6.3, .8), (-16, 16.6, 8.0, 6.4, .8), (-23, 18.4, 7.4, 6.2, .5), (-30, 19.2, 6.6, 5.9, .3), (-36, 19.4, 6.2, 5.6, .2), (-39.5, 18.4, 4.9, 4.4, .2), (-41, 15.4, 2.6, 2.4, .2)):
        G.append(_oval(cx * s, 0, w, z0, z1, y, 24, 2.7))
    t.surface(np.array(G), tenohira(s), two_sided=True, name='tenohira')
    # 親指の付け根の膨らみ・小指側の膨らみ・指の付け根の肉
    for c, q in (((8.6 * s, -15, -6.4), (8.4, 11.5, 4.2)), ((-9.6 * s, -18, -5.6), (6.6, 12.5, 3.6)), ((10.2 * s, -34, -5.0), (6.4, 5.0, 3.2)), ((0, -35, -5.0), (6.4, 5.0, 3.2)), ((-10.4 * s, -33, -4.7), (6.0, 4.8, 3.0))):
        E = [[(c[0] + q[0] * math.sin(a) * math.sin(b), c[1] + q[1] * math.cos(b), c[2] - q[2] * math.cos(a) * math.sin(b)) for a in np.linspace(-1.5, 1.5, 9)] for b in np.linspace(.12, math.pi - .12, 8)]
        t.surface(np.array(E), ki_hada(31, .56), two_sided=True, name='niku')
    for i in range(1, 5):                                                   # 甲の筋: 手首から指へ、浮き彫りの腱
        (x, y, z), _, _, r = YUBI[i]
        t.tube([(x * .30 * s, -6, 5.2), (x * .72 * s, -22, 6.4), (x * s, y + 3, 5.6)], [1.0, 1.35, 1.1], ki_hada(40 + i, .60), segs=5, n=6, name='suji')
        tama(t, V(x * s, y + 1.4, 3.2), 3.0, V(0, -1, 0), False)
    # 甲の糸巻き: 四つ手の枠に、赤い糸
    for r in (45, -45):
        t.cbox((0, -20, 9.2 + (r > 0) * .5), (2.2, 21, 1.8), lacquer(SHUI, tone=.5, at=.3), rot=(0, 0, r), name='waku')
        for e in (-1, 1):
            t.cbox((0, -20 + e * 9.4, 10.0), (3.4, 1.8, 3.2), lacquer(KUROU, tone=.5, at=.3), rot=(0, 0, r), pivot=(0, -20, 9.2), name='waku')
    for q, k in ((7.4, 0), (6.2, .9), (4.8, 1.6)):
        t.torus((0, -20, 9.4 + k * .5), q, 1.25, rope(SHUI, pitch=1.6), segs=20, ring=5, axis='z', name='maki')
    t.lathe([(.05, 3.6), (1.6, 3.2), (2.3, 2.0), (2.6, 0)], gold(tone=.62), center=(0, -20, 9.6), axis='z', segs=10, two_sided=True, name='jiku')
    # 手首: 黒漆の玉、金の輪、朱の組紐
    tama(t, V(0, 3.5, 0), 7.6, V(0, -1, 0))
    t.torus((0, 3.6, 0), 9.6, 1.9, gold(tone=.55), segs=24, ring=6, axis='y', squash=1.0, name='wa')
    t.torus((0, 7.2, 0), 10.0, 1.5, rope(SHUI, pitch=1.8), segs=24, ring=5, axis='y', name='himo')
    # 指
    for i, (o, d, L, r) in enumerate(YUBI):
        o, d = V(o[0] * s, o[1], o[2]), V(d[0] * s, d[1], d[2])
        d = d / np.linalg.norm(d)
        p, at = 'te', o
        for j, n in enumerate('abc'):
            b = m.bone(f'f{i}{n}', p, tuple(at))
            rr = r * (1, .90, .82)[j]
            tama(b, at, rr * .86, d)
            fushi(m, b, at, d, L[j], rr, rr * .93, 50 + i * 3 + j, j == 2, s)
            if j == 0:                                                      # 指の付け根に巻いた赤い糸と、金の指輪
                for q in (.44, .52, .60):
                    _wa(b, at + d * (L[0] * q), d, r * .99, .62, rope(SHUI, pitch=1.2))
                _wa(b, at + d * (L[0] * .70), d, r * 1.02, .8, gold(tone=.6))
            p, at = f'f{i}{n}', at + d * L[j]
        m.locator(f'saki{i}', p, tuple(at))
        m.locator(f'ito{i}', f'f{i}a', tuple(o + d * (L[0] * .70)))
    # 黒衣の袖: 手首から上へ広がり、闇へ消える
    e = m.bone('sode', None, (0, 6, 0))
    for k, (out, col) in enumerate(((0, .40), (-1.6, .30))):
        S = []
        for y, w in ((8.5, 14.5), (13, 15.6), (26, 19), (44, 24), (64, 30), (86, 37), (110, 45)):
            w += out
            S.append([(w * math.sin(a) * (1 + .055 * math.sin(a * 7 + y * .03)), y + (2.4 * math.sin(a * 3 + 1) if y < 9 else 0), w * .74 * math.cos(a) * (1 + .055 * math.sin(a * 7 + y * .03))) for a in np.linspace(0, TAU, 29)])
        e.surface(np.array(S[::-1]), sode(k == 1), density=1.4, two_sided=True, name='sode')
    return m


@layer
def sode(c, ura=False):
    """黒い袖。口は朱と金の縁、上へ行くほど闇に透ける。表には金糸の七つ星"""
    cloth(KUROU if not ura else (0x30060C, 0x7A1420, 0xC84438), fold=.7, tone=.42, freq=.16)(c)
    y = c.P[..., 1]
    a = np.arctan2(c.P[..., 0], c.P[..., 2])
    if not ura:
        c.fill(SHUI, y < 12.4, .52)
        c.fill(KIN, (y > 12.4) & (y < 13.6), .58)
        r = np.hypot(c.P[..., 0], c.P[..., 2])
        hoshi = ((-.62, 30), (-.36, 34), (-.16, 32), (.04, 37), (.10, 46), (.36, 50), (.52, 43))
        for i, (q, h) in enumerate(hoshi):
            d = np.hypot((a - q) * r, y - h)
            c.fill(KIN, d < (2.6 if i in (0, 6) else 2.0), .66)
            if i:
                q0, h0 = hoshi[i - 1]
                A, Q = np.stack([(a - q0) * r, y - h0], -1), np.array([(q - q0) * 26, h - h0])
                u = np.clip((A @ Q) / (Q @ Q), 0, 1)
                dd = np.linalg.norm(A - u[..., None] * Q, axis=-1)
                c.fill(KIN, (dd < .55) & (u > .1) & (u < .9), .50)
    c.tone -= .16 * smoothstep(30, 100, y)
    n = noise(np.stack([a * 9, y * .06, y * 0], -1), 1, 7) * .7 + noise(c.P * .6, 1, 9) * .3
    c.a = np.where(smoothstep(58, 108, y) > n, 0, c.a)


def _wa(b, c, d, R, r, mat):
    """d を軸にした輪"""
    e = np.cross(d, V(0, 0, 1))
    e /= np.linalg.norm(e)
    f = np.cross(d, e)
    b.tube([tuple(c + e * (R * math.cos(a)) + f * (R * .93 * math.sin(a))) for a in np.linspace(0, TAU, 13)], [r] * 13, mat, segs=5, n=16, cap=False, name='wa')


@layer
def tenohira(c, s):
    """掌の三つの筋と、甲の木目"""
    ki_hada(30, .50, .30)(c)
    x, y, z = c.P[..., 0] * s, c.P[..., 1], c.P[..., 2]
    pal = z < 0
    for f, a, b in ((lambda t: (16 - 25 * t, -25 - 9 * math.sin(t * 2.2)), 0, 1), (lambda t: (17 - 27 * t, -23 + 3 * t), 0, .92), (lambda t: (15 - 9.5 * math.sin(t * 2.4), -23 + 21 * t), 0, 1)):
        pts = np.array([f(u) for u in np.linspace(a, b, 14)])
        d = np.full(x.shape, 99.0)
        for i in range(13):
            A, Q = np.stack([x - pts[i][0], y - pts[i][1]], -1), pts[i + 1] - pts[i]
            u = np.clip((A @ Q) / (Q @ Q), 0, 1)
            d = np.minimum(d, np.linalg.norm(A - u[..., None] * Q, axis=-1))
        c.tone = np.where(pal & (d < .55), c.tone - .28, np.where(pal & (d < 1.2), c.tone + .10, c.tone))


def te_clips(n):
    def f():
        # 指をひとつずつ握って開く。絵を確かめるためだけの動き
        a = Moves(n + '/nigiru', 40, 'loop', (4, 4))
        for i in range(5):
            for q, g in zip('abc', (58, 74, 52) if i else (22, 40, 40)):
                a.k(0, **{f'f{i}{q}': (0, 0, 0)}).k(6 + 3 * i, 'inout_sine', **{f'f{i}{q}': (0, 0, 0)}).k(16 + 3 * i, 'inout_sine', **{f'f{i}{q}': (g, 0, 0)}).k(40, 'inout_sine', **{f'f{i}{q}': (0, 0, 0)})
        return [a]
    return f


TE_IRO = [0, 0x120A06, .3, 0x4A2E1A, .55, 0x96683C, .8, 0xD8AC6C, 1, 0xFFF0C8]
BEASTS = {'te_r': (lambda: te('te_r', 1), te_clips('te_r'), None, TE_IRO), 'te_l': (lambda: te('te_l', -1), te_clips('te_l'), None, TE_IRO)}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
