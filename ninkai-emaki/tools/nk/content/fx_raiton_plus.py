"""雷遁の追加の術の器物。

    tools/dev/heavy.sh python3 tools/nk/content/fx_raiton_plus.py [名前…] [--view 出力先]

ten_no_te   天元: 雲から降りる天の碁打ちの手。白磁の手、雷文の狩衣の袖、朱の袖括り。原点は手首、正面(-Z)が指先。
goke        天元: 碁笥（黒と白の石の器）。
ikazuchi_torii  千里矢: 稲妻で描いた鳥居。注連縄と紙垂、金の額。
raigasa     雷受け傘: 番傘。蛇の目の輪が稲妻に折れる。
inazuma_guruma  稲妻車: 矢羽の歯が渡る雷の車輪。
dendendaiko  雷でんでん: 柄つきの小太鼓。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves, add, both
from nk.fxkit import *
from nk import paint as P
from nk.mathx import bezier, euler, fbm, norm, smoothstep
from nk.model import Model, V
from nk.paint import L, layer

# 雷文: 角ばった渦。碁盤の目と同じ、直角だけでできた稲妻
P.TILES['raimon'] = ['#########.', '#.......#.', '#.#####.#.', '#.#...#.#.', '#.#.#.#.#.', '#.#.###.#.', '#.#.....#.', '#.#######.', '#.........', '##########']

# 白磁の肌。影は藍、照りは月の白
JIKI = P.Ramp(0x3E4C86, 0xB9C6E4, 0xFBFDFF, steps=14)
KON = P.Ramp(0x070A1E, 0x18224E, 0x3E57A0, steps=12)
GIN = P.Ramp(0x3A4A86, 0x8FA6DE, 0xEAF2FF, steps=10)


# ================================================================ 天元: 天の手
def finger(m, name, parent, at, lens, r, mat, nail, taper=.80):
    """-Z へ伸びる指。骨は 名_1..3。丸みのある箱の節を重ね、節ごとに少し細る"""
    x, y, z = at
    p = parent
    for i, l in enumerate(lens):
        b = m.bone(f'{name}_{i + 1}', p, (x, y, z))
        r0, r1 = r * taper ** (i / 3), r * taper ** ((i + 1) / 3)
        last = i == len(lens) - 1
        s = [(z + r0 * .70, y, r0 * .70, r0 * .70, r0 * .66, .12, x), (z + r0 * .30, y, r0 * 1.02, r0 * 1.00, r0 * .90, .16, x), (z - l * .22, y - .05 * r0, r0 * 1.0, r0 * .92, r0 * .98, .16, x), (z - l * .62, y - .06 * r0, r1 * .98, r1 * .88, r1 * 1.04, .16, x)]
        if last:
            s += [(z - l * .84, y - .10 * r1, r1 * .92, r1 * .78, r1 * .94, .12, x), (z - l * .97, y - .16 * r1, r1 * .62, r1 * .46, r1 * .62, .05, x), (z - l * 1.03, y - .2 * r1, r1 * .22, r1 * .14, r1 * .24, 0, x)]
        else:
            s += [(z - l * .92, y, r1 * 1.0, r1 * .96, r1 * .92, .16, x), (z - l * 1.02, y, r1 * .74, r1 * .72, r1 * .68, .12, x)]
        crease = groove([(x - r1 * .8, y + r1 * .9, z - l * .96), (x, y + r1 * 1.05, z - l * .985), (x + r1 * .8, y + r1 * .9, z - l * .96)], .28, .16, .10, both=False) if not last else L()
        loft(b, sorted(s, key=lambda q: q[0]), mat + crease, segs=12, density=3, name='yubi')
        if last:
            dome(b, (x, y + r1 * .74, z - l * .74), (0, 1, -.20), r1 * .66, l * .25, nail, up=(0, 0, 1), bulge=.32, seg=4, density=4, name='tsume')
        p, z = b.name, z - l
    return p


@layer
def hada(c, seed=0):
    """白磁の肌: 上を向く面は月の白、下は藍に沈む。筆の細い筋が指の向きに走る"""
    c.base(JIKI, .5)
    c.tone[:] = .55 + .15 * c.WN[..., 1] - .10 * np.abs(c.WN[..., 0]) + (c.n3((.35, .35, .10), seed, 2) - .5) * .16
    q = (c.P[..., 0] * .9 + c.P[..., 1] * .7 + c.n3(.12, seed + 3) * 3) % 1
    c.tone += np.where(q < .10, -.06, 0)
    c.edge, c.ao = .9, .75


@layer
def raimon(c, k=1, r=GIN, tone=.55, keep=None):
    """雷文を銀糸で織り出す。keep=残す割合の式(0..1)"""
    m = P.tile_mask(c, 'raimon', 0, 0, k)
    if keep is not None:
        m &= keep(c)
    c.fill(r, m, tone)


@layer
def raimon_ori(c, pitch=30, r=GIN):
    """袖の織り: 大きな雷文を、間をあけて互い違いに銀糸で織り出す。模様の座標は軸と周"""
    k = 2
    u, v = np.floor(c.X * c.dens).astype(int), np.floor(c.Y * c.dens).astype(int)
    if c.wpx < c.hpx:
        u, v = v, u
    n = pitch // 2
    iu, iv = u // n, v // n
    mu, mv = u % n, v % n
    t = np.array([[ch == '#' for ch in row] for row in P.TILES['raimon']])
    on = ((iu + iv) % 2 == 0) & (mu < 10) & (mv < 10)
    m = on & t[np.minimum(mv, 9), np.minimum(mu, 9)]
    c.fill(r, m, .50)


TILT = -40          # 腕の傾き(度)。指先が前へ下がる
_R = euler((TILT, 0, 0))
OROSHI = V(0, -1, 0) @ _R      # 世界の真下を、腕の座標で書いた向き


@layer
def kuroishi(c):
    """那智黒: 藍を含んだ墨色。磨いた肌に、天の光が丸く一つ、縁に細く映る"""
    c.base(P.Ramp(0x0A0C1A, 0x2A3052, 0xE4EEFF, steps=18), .30)
    up, a = c.WN[..., 1], np.arctan2(c.WN[..., 0], c.WN[..., 2])
    side = np.hypot(c.WN[..., 0], c.WN[..., 2])
    c.tone[:] = .22 + .12 * np.abs(up) + (c.n3((.25, .25, .25), 3, 2) - .5) * .04
    # 映り込み: 肩に弓なりの白い光、その内に淡い空、反対の肩に細い返し
    for a0, wd, r0, rw, k in ((-2.3, .62, .40, .10, .66), (-2.0, 1.1, .30, .22, .12), (.8, .9, .58, .07, .26)):
        d = np.abs((a - a0 + np.pi) % (2 * np.pi) - np.pi)
        c.tone += k * smoothstep(wd, wd * .72, d) * smoothstep(rw, rw * .6, np.abs(side - r0))
    c.tone += .13 * smoothstep(.80, .97, side)
    c.edge, c.ao = 0, .4


@layer
def shiroishi(c):
    """蛤の白: 乳白の肌に、貝の縞が弓なりに細く走る"""
    c.base(P.Ramp(0x6C6F96, 0xDDD9D2, 0xFFFFFF, steps=16), .6)
    up = np.clip(c.WN[..., 1], -1, 1)
    u = np.hypot(c.WN[..., 0] + .34, c.WN[..., 2] + .30)
    c.tone[:] = .52 + .20 * up - .10 * np.hypot(c.WN[..., 0], c.WN[..., 2]) ** 2
    q = (c.P[..., 0] * .30 + .010 * c.P[..., 2] ** 2 + c.n3(.05, 9) * .7) % 1
    c.tone += (np.where(q < .22, -.075, 0) + np.where((q > .5) & (q < .62), -.03, 0)) * smoothstep(.25, .55, np.abs(up))
    c.tone += .3 * smoothstep(.26, .12, u) * (up > .3)
    c.edge, c.ao = 0, .4


def lens(b, r, h, mat, center=(0, 0, 0), segs=32, density=2, n=7):
    """碁石: 両面が丸く張り、縁は細く丸い"""
    a = np.linspace(-90, 90, 2 * n + 1)
    b.lathe([(max(.05, r * math.cos(math.radians(t)) ** .62), h * math.copysign(abs(math.sin(math.radians(t))) ** 1.15, t)) for t in a[::-1]], mat, center=center, segs=segs, density=density, name='ishi')


def ishi(name, mat):
    m = Model('jutsu/' + name, density=2, seed=44, max_size=512)
    lens(m.bone('ishi', None, (0, 0, 0)), 24, 9.2, mat, segs=36, density=2)
    return m


def ten_no_te():
    m = Model('jutsu/ten_no_te', density=2, seed=361, max_size=1024)
    root = m.bone('root', None, (0, 0, 0))
    ude = m.bone('ude', 'root', (0, 0, 0), rot=(TILT, 0, 0))
    te = m.bone('te', 'ude', (0, 0, 2))
    skin = hada()
    nail = hada(4) + add(.16) + add(lambda c: .14 * smoothstep(.5, .1, c.V))
    # 掌: 手の甲は低い山、筋が四本走る
    tendon = L(*[groove([(x * .62, 4.6, -3), (x * .84, 5.4, -14), (x, 5.2, -23)], .34, -.10, -.08, both=False).fns[0] for x in (-8.4, -2.8, 2.9, 8.2)])
    knuckle = L(*[shade_at((x, 5.2, -24.5), 2.6, .10, both=False).fns[0] for x in (-8.4, -2.8, 2.9, 8.2)])
    loft(te, [(-27.0, .1, 10.6, 3.0, 2.8, .30, -.2), (-24.5, .2, 12.0, 4.5, 3.9, .30, -.1), (-20, .3, 12.0, 5.0, 4.5, .26), (-13, .2, 11.2, 4.9, 5.0, .22), (-6, 0, 9.4, 4.8, 5.0, .16), (-1, 0, 7.4, 5.0, 4.8, .10), (5, 0, 6.8, 5.4, 5.2, .08)], skin + tendon + knuckle, segs=18, density=2, name='kou')
    dome(te, (-6.6, -4.2, -9.5), (-.25, -1, .05), 4.2, 7.6, skin, up=(0, 0, -1), bulge=2.0, roll=12, seg=5, density=2, name='boshikyuu')
    dome(te, (6.6, -4.3, -11), (.25, -1, 0), 3.2, 7.4, skin, up=(0, 0, -1), bulge=1.4, roll=-8, seg=5, density=2, name='shoushikyuu')
    finger(m, 'hito', 'te', (-8.4, .5, -24.0), (12.6, 8.6, 6.9), 3.05, skin, nail)
    finger(m, 'naka', 'te', (-2.8, .7, -25.0), (14.2, 9.8, 7.3), 3.15, skin, nail)
    finger(m, 'kusuri', 'te', (2.9, .5, -24.4), (13.0, 9.0, 7.0), 2.95, skin, nail)
    finger(m, 'ko', 'te', (8.2, .0, -22.6), (10.2, 6.8, 6.0), 2.55, skin, nail)
    # 親指: 掌の付け根の横から。骨の向きは動きで開く
    oya = m.bone('oya_0', 'te', (-8.0, -1.4, -6.5), rot=(0, 34, 18))
    finger(m, 'oya', 'oya_0', (-8.0, -1.4, -6.5), (10.8, 9.0, 7.0), 3.5, skin, nail, taper=.74)
    # 前腕。袖の中へ消える
    loft(ude, [(1, 0, 6.6, 5.2, 5.0, .06), (6, 0, 6.6, 5.6, 5.4, .06), (16, 0, 7.6, 6.6, 6.4, .06), (34, 0, 9.2, 8.0, 7.8, .06)], skin, segs=14, density=1.5, name='ude')
    # 手首の数珠: 水晶に似た小さな碁石を白黒交互に
    for i in range(14):
        a = 2 * math.pi * i / 14
        d = V(math.cos(a), math.sin(a), 0)
        dome(ude, V(0, 0, 4.4) + d * V(7.6, 6.6, 0), d, 1.5, 1.5, (P.porcelain() if i % 2 else P.lacquer('kuro', .4)), up=(0, 0, 1), bulge=1.3, seg=3, density=3, name='tama')

    # ---- 狩衣の袖。腕の軸(+Z)に沿う大きな袋が、世界の真下へ垂れる。段の境は軸と平行なので、横へ揺れても裂けない
    N, H, Z0, Z1, DROP = 6, 5, 13.0, 168.0, 47.0
    wide = lambda t: 14.5 + 5 * t
    side_ = lambda c: c.s if c.surf else c.s
    cloth_ = P.cloth(KON, fold=.55, weave=.15, tone=.48, freq=.10, slant=.05) + add(lambda c: .16 * c.WN[..., 1] + .05) + raimon_ori() + L(lambda c: setattr(c, 'ao', .35))
    lining = P.cloth('shiro', fold=.5, tone=.46, freq=.2, weave=.1)
    q = math.radians(98)
    ts = np.linspace(0, 1, N + 1)
    zz = lambda t: Z0 + (Z1 - Z0) * t

    def rim_(t, out=1.0, n=12):
        return [V(math.sin(a) * wide(t) * out, 1 + math.cos(a) * 13.5 * out, zz(t)) for a in np.linspace(-q, q, n + 1)]
    sode = m.bone('sode', 'ude', (0, 0, 13))
    sode.surface(np.array([rim_(t) for t in ts]), cloth_, two_sided=True, smooth=False, density=1, name='sode')

    def edge_(t, k, s):
        """垂れの段の境。k=0 が腕の脇、k=H が袖の底（左右が合わさる）"""
        u = k / H
        x = wide(t) * math.sin(q) * (1 + .10 * math.sin(math.pi * u)) * (1 - smoothstep(.45, 1, u) ** 1.5 * .93)
        fold = 1.5 * math.sin(t * 15 + 1.3 * s) * u
        return V(s * (x + fold), 1 + math.cos(q) * 13.5, zz(t)) + OROSHI * DROP * u
    par = 'sode'
    for k in range(H):
        piv = V(0, 1 + math.cos(q) * 13.5, 60) + OROSHI * DROP * k / H
        b = m.bone(f'tamoto_{k + 1}', par, tuple(piv), dyn=dict(stiff=.24 - .02 * k, damp=.88, grav=.0, drag=.6, limit=[.6, .6, 11]))
        par = b.name
        hem = P.hem(r=GIN, width=1.6, sides='b') if k == H - 1 else L()
        for s in (1, -1):
            b.surface(np.array([[edge_(t, k + e, s) for t in ts] for e in (0, 1)]), cloth_ + hem, two_sided=True, smooth=False, density=1, name='tamoto')
            # 袖口: 白い裏地と、縁を縫うように出入りする朱の緒（袖括り）
            a0, a1 = edge_(0, k, s), edge_(0, k + 1, s)
            inn = V(-s * 1.4, 0, 14)
            b.surface(np.array([[a0 + V(0, 0, -.2), a0 + inn], [a1 + V(0, 0, -.2), a1 + (inn if k < H - 1 else V(0, 1.5, 14))]]), lining, two_sided=True, smooth=False, density=1, name='ura', occlude=False)
            for e in range(2):
                p0, p1 = (a0 + (a1 - a0) * ((e + w) / 2) + V(s * .8, 0, 2.6) for w in (.10, .74))
                b.tube([p0, (p0 + p1) / 2 + V(s * .6, 0, 0), p1], [.9, 1.15, .9], P.rope('shu', pitch=1.2, tone=.56), segs=6, n=3, density=2, smooth=False, name='himo')
    sode.tube(rim_(0, 1.02), [.8] * 5, P.cloth(GIN, tone=.6, fold=.1), segs=5, n=16, density=1.5, smooth=False, name='fuchi')
    # 緒の余りが二筋、袖の底から長く垂れて房になる
    for s in (1, -1):
        p = f'tamoto_{H}'
        o = edge_(0, H, s) + V(0, 0, 2.4 + s * .9)
        pts = [o + OROSHI * 6 * i for i in range(5)]
        for i in range(4):
            b = m.bone(f'fusa{"_r" if s > 0 else "_l"}{i + 1}', p, tuple(pts[i]), dyn=dict(stiff=.10, damp=.88, grav=.0, drag=.6, limit=[26, 14, 26]))
            p = b.name
            b.tube([pts[i], pts[i + 1]], [.8, .8], P.rope('shu', pitch=1.2, tone=.56), segs=6, n=1, density=2, smooth=False, name='himo')
        for w in range(9):
            a = 2 * math.pi * w / 9
            b.tube([pts[4] - OROSHI * .6, pts[4] + OROSHI * 3 + V(math.cos(a) * 1.4, 0, math.sin(a) * 1.4), pts[4] + OROSHI * 9 + V(math.cos(a) * 1.9, 0, math.sin(a) * 1.9)], [.7, .8, .5], P.hair('shu', tone=.55), segs=4, n=3, density=2, smooth=False, name='fusa')
    # 指に挟んだ最後の一手。那智黒の大石（打った後は別に描くので、この骨は隠す）
    k = m.bone('ishi', 'te', (-5.6, -2.2, -54.5), rot=(0, 0, 0))
    lens(k, 8.6, 3.3, kuroishi(), center=(-5.6, -2.2, -54.5), segs=28, density=3)
    m.locator('ishi_o', 'te', (-5.6, -2.2, -54.5))
    m.locator('ishi_hira', 'te', (-5.6, 8.0, -53.5))
    m.locator('yubi', 'naka_3', (-2.8, .7, -56))
    return m


def pose(k, t, ease='smooth', hito=(0, 0, 0), naka=(0, 0, 0), kusuri=(0, 0, 0), ko=(0, 0, 0), oya=(0, 0, 0), **o):
    """指ごとに三つの節の曲げ(度, 正=掌の側へ)"""
    ch = {}
    for n, v in dict(hito=hito, naka=naka, kusuri=kusuri, ko=ko, oya=oya).items():
        for i, x in enumerate(v):
            ch[f'{n}_{i + 1}'] = (-x, 0, 0) if not isinstance(x, tuple) else x
    return k.k(t, ease, **ch, **o)


# 碁石を挟む指: 中指が上、人差し指の爪が下。ほかの指は扇のように反らす
MOTSU = dict(hito=((-17, -2, 0), 16, 9), naka=((5, 3, 0), 10, 6), kusuri=((-1, -5, 0), 22, 14), ko=((10, -13, 0), 18, 10), oya=((-8, -8, 0), 22, 18))
UTSU = dict(hito=((3, -4, 0), 8, 4), naka=((-13, 2, 0), 7, 4), kusuri=((8, -6, 0), 10, 6), ko=((18, -16, 0), 8, 4), oya=((0, 6, 0), 10, 8))
HIRAKU = dict(hito=((6, 5, 0), 12, 8), naka=((4, 1, 0), 14, 10), kusuri=((0, -4, 0), 20, 12), ko=((4, -9, 0), 22, 14), oya=((0, 0, 0), 16, 12))


def ten_no_te_clips():
    """0 雲の上 → 16 降りて止まる → 34 まで静止（息だけ） → 41.6 振りかぶり → 45 打つ → 余韻、雲へ帰る。原点の移動は px"""
    c = Moves('ten_no_te/utsu', 110, 'hold', (0, 4))
    pose(c, 0, root_pos=(0, 150, 120), root=(-10, 6, 0), te=(26, 0, -10), **MOTSU)
    pose(c, 15, 'out_cubic', root_pos=(0, 38, -2), root=(3, 0, 0), te=(-10, 0, 3), **MOTSU)
    pose(c, 23, 'inout_sine', root_pos=(0, 42, 0), root=(0, 0, 0), te=(0, 0, 0), **MOTSU)
    pose(c, 34, 'inout_sine', root_pos=(0, 43.4, .4), root=(-.6, 0, 0), te=(1.5, 0, 0), **MOTSU)
    # 手首から振りかぶって、打つ。当たる時、石は盤と平ら（手首を反らし、中指で押さえる）
    pose(c, 41.6, 'inout_sine', root_pos=(0, 64, 8), root=(-6, 0, 0), te=(64, 0, 0), **MOTSU)
    pose(c, 45, 'in_cubic', root_pos=(0, -20, -6), root=(6, 0, 0), te=(34, 0, 0), **UTSU)
    pose(c, 47, 'out_cubic', root_pos=(0, -21.5, -6), root=(7, 0, 0), te=(31, 0, 0), **UTSU)
    pose(c, 60, 'inout_sine', root_pos=(0, -20, -5.5), root=(6, 0, 0), te=(33, 0, 0), **UTSU)
    # 指をほどいて、袖を引くように帰る
    pose(c, 76, 'inout_sine', root_pos=(0, 24, 10), root=(0, -3, 0), te=(16, 0, 6), **HIRAKU)
    pose(c, 110, 'in_quad', root_pos=(0, 150, 130), root=(-12, -10, 0), te=(40, 0, 14), **HIRAKU)
    return [c]


# ================================================================ 天元: 碁笥
def goke(name, stones):
    """丸く張った木の器。蓋は横に置く。中には石が山になっている"""
    m = Model('jutsu/' + name, density=4, seed=19, max_size=512)
    b = m.bone('utsuwa', None, (0, 0, 0))
    ki = P.wood('kuri', axis='x', tone=.34, grain=1.2) + add(lambda c: .16 * c.WN[..., 1] + .18 * np.exp(-((c.V - .30) / .10) ** 2))
    b.lathe([(4.6, 9.6), (5.6, 9.2), (7.4, 7.2), (8.0, 4.6), (7.2, 2.0), (5.2, .3), (4.6, 0)], ki, segs=20, density=4, caps=(False, True), name='dou')
    b.lathe([(4.6, 9.6), (4.3, 9.0), (4.6, 7.4), (5.8, 5.6)], P.lacquer('kuro', .30), segs=20, two_sided=True, density=2, name='uchi')
    f = m.bone('futa', None, (13, 0, 4))
    f.lathe([(.2, 4.4), (2.4, 4.1), (4.6, 3.0), (6.0, 1.2), (6.1, .2)], ki, center=(14, 0, 4), segs=20, density=4, name='futa')
    ishi = m.bone('ishi', 'utsuwa', (0, 7, 0))
    rng = np.random.default_rng(7)
    mat = (P.lacquer('kuro', .42) + add(lambda c: .5 * (np.hypot(c.U - .34, c.V - .30) < .13))) if stones == 'kuro' else P.porcelain(.72)
    for i in range(26):
        r = 3.7 * math.sqrt((i + .5) / 26)
        a = i * 2.39996
        dome(ishi, (math.cos(a) * r, 7.6 + 1.5 * (1 - (r / 3.8) ** 2) + rng.uniform(-.2, .2), math.sin(a) * r), (rng.uniform(-.3, .3), 1, rng.uniform(-.3, .3)), 1.15, 1.15, mat, up=(0, 0, 1), bulge=.55, seg=3, density=4, name='ishi')
    return m


# ================================================================ 千里矢: 雷の鳥居
RAI = P.Ramp(0x141C6E, 0x5E86FF, 0xFFFFFF, steps=14)
KAMI = P.Ramp(0x6C74B0, 0xDCE4FA, 0xFFFFFF, steps=8)


@layer
def inazuma(c, seed=0, core=1.0):
    """稲妻の胴: 正面は白く飛び、横へ回るほど青、縁は藍。折れ目ごとに、筆の割れのような細い筋"""
    c.base(RAI, .6)
    n = np.abs(c.WN[..., 2])
    c.tone[:] = .16 + .80 * core * n ** 1.6 + .10 * np.abs(c.WN[..., 1])
    q = c.n3((.22, .05, .22), seed, 2)
    c.tone -= .26 * smoothstep(.60, .74, q) * (1 - .6 * n ** 4)
    c.edge, c.ao = -.35, .3


@layer
def kasuri(c):
    """和紙の紙垂: 白。折り目の陰だけ藍"""
    c.base(KAMI, .7)
    c.tone[:] = .66 + .24 * np.abs(c.WN[..., 2]) - .22 * np.exp(-((c.V - .04) / .10) ** 2)
    c.edge, c.ao = .2, .5


def ore(b, pts, rad, mat, segs=6, squash=1.0, up=(0, 0, 1), name='ore', density=2):
    """折れ線に沿った角ばった管。折れ目は留め継ぎで、太さを保ったまま尖る。rad=点ごとの半径 か (横, 奥)"""
    p = np.asarray(pts, float)
    n = len(p)
    rows = []
    for i in range(n):
        a = norm(p[i] - p[max(0, i - 1)]) if i else norm(p[1] - p[0])
        e = norm(p[min(n - 1, i + 1)] - p[i]) if i < n - 1 else a
        t = norm(a + e)
        k = 1 / max(.5, float(np.dot(t, e)))
        q = norm(np.cross(V(up), t))
        w = norm(np.cross(t, q))
        rx, rz = rad[i] if isinstance(rad[i], (tuple, list)) else (rad[i], rad[i] * squash)
        rows.append([p[i] + q * (math.cos(2 * math.pi * j / segs + math.pi / segs) * rx * k) + w * (math.sin(2 * math.pi * j / segs + math.pi / segs) * rz) for j in range(segs + 1)])
    G = np.array(rows)
    if np.dot(np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0]), G[0, 0] - p[0]) < 0:
        G = G[:, ::-1]
    G = np.concatenate([np.repeat(p[None, :1], G.shape[1], 1), G, np.repeat(p[None, -1:], G.shape[1], 1)])
    return b.surface(G, mat, two_sided=False, smooth=False, density=density, name=name)


def torii():
    """稲妻で描いた明神鳥居。高さ 64px・幅 78px。柱は地へ刺さる二本の雷、笠木は両端が天へ跳ねる雷。原点は柱の間の地面"""
    m = Model('jutsu/ikazuchi_torii', density=2, seed=77, max_size=512)
    rng = np.random.default_rng(12)
    ne = m.bone('ne', None, (0, 0, 0))
    mat = inazuma(1)

    def hashira(sx, name):
        b = m.bone(name, 'ne', (sx * 24, 0, 0))
        # 転び: 上へ行くほど内へ寄る。五つに折れて落ちる
        q = [(sx * 24.4, -3, 0), (sx * 25.4, 7, .6), (sx * 21.8, 10.5, -.5), (sx * 23.6, 24, .4), (sx * 19.8, 27.5, -.6), (sx * 22.0, 41, .5), (sx * 18.6, 44, -.3), (sx * 19.8, 56, 0)]
        ore(b, q, [(.5, .5), (3.0, 2.8), (3.3, 2.9), (3.2, 2.9), (3.5, 3.0), (3.3, 3.0), (3.5, 3.1), (3.0, 3.0)], mat, name='hashira')
        # 柱から外へ割れる枝
        for y, dx, dy in ((26, 7.5, 5.5), (43, 6.0, 6.5)):
            ore(b, [(sx * 21.5, y, 0), (sx * (21.5 + dx * .55), y - 1.4, .4), (sx * (21.5 + dx * .62), y - dy * .8, .2), (sx * (21.5 + dx), y - dy * 1.5, 0)], [(1.5, 1.4), (1.2, 1.1), (.9, .8), (.1, .1)], mat, name='eda', segs=4)
        # 根元で地を割る短い雷
        for a, l in ((.4, 8), (2.2, 6.5), (4.1, 7.5), (5.4, 6)):
            x0, z0 = math.cos(a), math.sin(a)
            ore(b, [(sx * 24.4 + x0 * 1.5, 1.2, z0 * 1.5), (sx * 24.4 + x0 * l * .5 + z0 * 1.2, 1.6, z0 * l * .5 - x0 * 1.2), (sx * 24.4 + x0 * l, .2, z0 * l)], [(1.2, 1.0), (.9, .7), (.08, .08)], mat, name='ne', segs=4, up=(0, 1, .01))
        return b

    hashira(1, 'hashira_r')
    hashira(-1, 'hashira_l')
    # 貫: 柱を突き抜ける横の雷
    b = m.bone('nuki', 'ne', (0, 45, 0))
    ore(b, [(-29, 45.6, 0), (-20, 44.2, .3), (-15, 46.4, -.3), (-3, 44.6, .3), (2, 46.6, -.2), (14, 44.6, .3), (19, 46.2, -.2), (29, 45.0, 0)], [(.3, .3)] + [(2.3, 2.3)] * 6 + [(.3, .3)], mat, name='nuki', up=(0, 0, 1))
    # 額束と、金の雷文の額
    ore(b, [(0, 46, 0), (.8, 50, .3), (-.6, 52.5, -.2), (0, 57, 0)], [(1.9, 1.9)] * 4, mat, name='tsuka', segs=4)
    b.cbox((0, 51.2, -2.6), (7.2, 9.6, 1.3), P.lacquer('kuro', .30), name='gaku')
    b.cbox((0, 51.2, 2.6), (7.2, 9.6, 1.3), P.lacquer('kuro', .30), name='gaku')
    for z in (-3.5, 3.5):
        ore(b, [(1.6, 54.8, z), (-1.3, 51.8, z), (1.2, 50.8, z), (-1.4, 47.4, z)], [(.75, .3), (.95, .3), (.95, .3), (.1, .1)], gaku_kin(), name='monji', segs=4, density=4)
    # 島木と笠木: 反りを、折れながら登る雷で描く
    b = m.bone('kasagi', 'ne', (0, 57, 0))
    sm = [(-31, 60.4, 0), (-21, 56.8, .2), (-16, 58.4, -.2), (-4, 56.0, .2), (3, 57.6, -.2), (15, 56.6, .2), (20, 58.6, -.2), (31, 60.0, 0)]
    ore(b, sm, [(.6, .6)] + [(2.0, 2.7)] * 6 + [(.6, .6)], mat, name='shimaki')
    ks = [(-43, 73.0, 0), (-37, 65.8, .2), (-34, 67.4, -.1), (-22, 61.4, .3), (-18, 63.2, -.3), (-3, 60.4, .3), (4, 62.2, -.3), (17, 61.0, .3), (22, 64.0, -.3), (33, 65.6, .2), (36, 68.6, -.1), (43, 74.2, 0)]
    ore(b, ks, [(.12, .12), (1.8, 2.6), (2.6, 3.4), (2.9, 3.9), (3.0, 4.0), (2.9, 4.0), (3.0, 4.0), (2.9, 4.0), (3.0, 3.9), (2.6, 3.4), (1.8, 2.6), (.12, .12)], mat, name='kasagi')
    for x, dx in ((-28, -4.5), (10, 3.8), (27, 4.8)):
        ore(b, [(x, 65, 0), (x + dx * .4, 69.4, .3), (x - dx * .1, 70.4, .2), (x + dx, 77.5, 0)], [(1.3, 1.2), (1.1, 1.0), (.9, .8), (.06, .06)], mat, name='toge', segs=4)
    # 注連縄: 二本の稲妻をよった縄。紙垂は揺れ骨
    n = m.bone('nawa', 'ne', (0, 43, 0))
    N = 40
    for ph in (0, math.pi):
        path = []
        for i in range(N + 1):
            t = i / N
            x = -20.5 + 41 * t
            r = .9 + 1.5 * math.sin(math.pi * t)
            a = t * 2 * math.pi * 5 + ph
            path.append((x, 42.6 - 6.4 * math.sin(math.pi * t) + r * .72 * math.cos(a), -.2 + r * .72 * math.sin(a)))
        ore(n, path, [.55 + 1.15 * math.sin(math.pi * i / N) for i in range(N + 1)], nawa(), segs=5, name='nawa', density=2, up=(0, .01, 1))
    for i, x in enumerate((-13, -4.6, 4.6, 13)):
        t = (x + 20.5) / 41
        y = 42.6 - 6.4 * math.sin(math.pi * t) - 1.2
        sd = m.bone(f'shide_{i + 1}', 'nawa', (x, y, 0), dyn=dict(stiff=.22, damp=.84, grav=.08, drag=.7, limit=[60, 20, 30]))
        s0 = 1
        w, h = 3.4, 4.2
        for j in range(4):
            x0 = x + s0 * (j * 1.7 - 1.7) - w / 2
            y0 = y + .8 - j * (h - .5)
            z0 = -.35 * j if j % 2 else .35 * j
            sd.surface([[(x0 + w, y0, z0), (x0, y0, z0)], [(x0 + w + s0 * .7, y0 - h, z0 + .3), (x0 + s0 * .7, y0 - h, z0 + .3)]], kasuri(), two_sided=True, smooth=False, density=3, name='shide')
    m.locator('ana', 'ne', (0, 22, 0))
    return m


@layer
def nawa(c):
    c.base(P.Ramp(0x2A3270, 0xAEBCEC, 0xFFFFFF, steps=8), .6)
    c.tone[:] = .52 + .30 * c.WN[..., 1] + .14 * np.abs(c.WN[..., 2]) + (c.n3((.5, .5, .5), 5, 2) - .5) * .3


@layer
def gaku_kin(c):
    c.base(P.Ramp(0x6A3E12, 0xE0A63A, 0xFFF3B8, steps=8), .7)
    c.tone[:] = .45 + .5 * np.abs(c.WN[..., 2])


def torii_clips():
    """tatsu 0-10: 地から雷が二本立ち、貫が走り、笠木が真ん中から両端へ跳ねる / nukeru 0-14: 苦無が抜けて、縄が跳ね、柱がしなる / hajikeru 0-18: 来た順に爆ぜる"""
    a = Moves('ikazuchi_torii/tatsu', 30, 'hold', (0, 0))
    a.k(0, hashira_r_scl=(1.9, .02, 1.9), hashira_l_scl=(1.9, .02, 1.9), nuki_scl=(.01, .01, .01), kasagi_scl=(.01, .01, .01), nawa_scl=(.01, .01, .01), kasagi_pos=(0, 0, 0))
    a.k(1.2, hashira_l_scl=(1.9, .02, 1.9))
    a.k(2.4, 'out_expo', hashira_r_scl=(1.15, 1.10, 1.15))
    a.k(3.4, 'out_expo', hashira_l_scl=(1.15, 1.10, 1.15))
    a.k(5.2, 'inout_sine', hashira_r_scl=(1, 1, 1), hashira_l_scl=(1, 1, 1))
    a.k(2.5, nuki_scl=(.01, .01, .01)).k(2.6, nuki_scl=(.02, 1, 1)).k(4.4, 'out_expo', nuki_scl=(1.12, 1, 1)).k(6, 'inout_sine', nuki_scl=(1, 1, 1))
    a.k(3.5, kasagi_scl=(.01, .01, .01)).k(3.6, kasagi_scl=(.02, .6, 1), kasagi_pos=(0, 3, 0)).k(5.8, 'out_expo', kasagi_scl=(1.10, 1.14, 1), kasagi_pos=(0, 1, 0)).k(7.6, 'inout_sine', kasagi_scl=(1, 1, 1), kasagi_pos=(0, 0, 0))
    a.k(5.9, nawa_scl=(.01, .01, .01)).k(6, nawa_scl=(1, .02, 1)).k(8.6, 'out_back', nawa_scl=(1, 1, 1))
    b = Moves('ikazuchi_torii/nukeru', 30, 'hold', (0, 0))
    b.k(0, nawa=(0, 0, 0), kasagi_pos=(0, 0, 0), hashira_r=(0, 0, 0), hashira_l=(0, 0, 0), nuki_pos=(0, 0, 0))
    b.k(1.2, 'out_expo', nawa=(-74, 0, 0), kasagi_pos=(0, 5.5, -2.5), hashira_r=(-5, 0, -7), hashira_l=(-5, 0, 7), nuki_pos=(0, 2, -3))
    b.k(4, 'inout_sine', nawa=(-96, 0, 0), kasagi_pos=(0, -.8, 0), hashira_r=(1.5, 0, 2), hashira_l=(1.5, 0, -2), nuki_pos=(0, -.4, 0))
    b.k(8, 'inout_sine', nawa=(-40, 0, 0), kasagi_pos=(0, .3, 0), hashira_r=(-.5, 0, -.6), hashira_l=(-.5, 0, .6), nuki_pos=(0, .2, 0))
    b.k(14, 'inout_sine', nawa=(-8, 0, 0), kasagi_pos=(0, 0, 0), hashira_r=(0, 0, 0), hashira_l=(0, 0, 0), nuki_pos=(0, 0, 0))
    d = Moves('ikazuchi_torii/hajikeru', 20, 'hold', (0, 0))
    o = (0, 0, 0)
    d.k(0, hashira_r=o, hashira_l=o, hashira_r_pos=o, hashira_l_pos=o, kasagi=o, kasagi_pos=o, nuki=o, nuki_pos=o, nawa=o, nawa_pos=o, ne_scl=(1, 1, 1))
    d.k(1.4, 'out_quad', ne_scl=(1.10, 1.08, 1.4))
    d.k(5, 'out_expo', hashira_r=(-10, 20, -34), hashira_l=(-10, -20, 34), hashira_r_pos=(17, 6, -4), hashira_l_pos=(-17, 6, -4), kasagi=(38, 0, 9), kasagi_pos=(0, 25, -10), nuki=(-60, 0, -13), nuki_pos=(0, 8, -18), nawa=(-120, 0, 10), nawa_pos=(0, 6, -14))
    d.k(18, 'out_sine', hashira_r=(-24, 34, -62), hashira_l=(-24, -34, 62), hashira_r_pos=(28, 4, -8), hashira_l_pos=(-28, 4, -8), kasagi=(80, 0, 24), kasagi_pos=(4, 32, -16), nuki=(-130, 0, -30), nuki_pos=(-3, 4, -28), nawa=(-170, 0, 24), nawa_pos=(0, 0, -22))
    return [a, b, d]


# ================================================================ 雷受け傘
AI = P.Ramp(0x080B22, 0x1D2A66, 0x4C6BC0, steps=12)
SHIRO = P.Ramp(0x8E94BC, 0xEDE9DE, 0xFFFFFF, steps=8)
SHU = P.Ramp(0x4A0E12, 0xC2382A, 0xFF9A70, steps=8)
ABURA = P.Ramp(0x3A2210, 0xC08C48, 0xFFE9B4, steps=14)
TAKE = P.Ramp(0x3C2A12, 0xB08A48, 0xF4DDA0, steps=10)
HONE, HANKEI, ITADAKI = 16, 23.0, 25.0          # 模型の骨の数 / 傘の半径 / 頂の高さ(px)


def kasa_y(r):
    """傘の面の高さ。頂から緩く張って、縁で少し垂れる"""
    return ITADAKI - .20 * r - .0062 * r * r


def _kasa_polar(c):
    r = np.hypot(c.P[..., 0], c.P[..., 2])
    t = np.degrees(np.arctan2(c.P[..., 0], -c.P[..., 2])) / (180 / HONE)     # 一枚の中で -1..1
    return r, t


@layer
def kasa_omote(c):
    """紺の油紙。蛇の目の白い輪は、骨ごとに折れて稲妻になる。縁に朱の一筋。骨の峰が細く光る"""
    r, t = _kasa_polar(c)
    c.base(AI, .42)
    c.tone[:] = .40 + .16 * c.WN[..., 1] + (c.n3((.30, .30, .30), 4, 2) - .5) * .16 - .18 * np.abs(t) ** 3
    q = 1 - np.abs(((t + 1) * 1.0) % 2 - 1)                    # 山がひとつ
    ori = np.where(t < .15, (t + 1) / 1.15, 1 - (t - .15) / .85)   # 片寄った山: のこぎりの稲妻
    wa = (r > 9.4 + 3.4 * ori) & (r < 13.4 + 3.4 * ori)
    c.fill(SHIRO, wa, .66)
    c.fill(SHIRO, (r > 14.7 + 3.4 * ori) & (r < 15.3 + 3.4 * ori), .50)
    c.fill(SHU, (r > 21.2) & (r < 22.2), .55)
    c.fill(P.Ramp(0x07070D, 0x15151F, 0x3A3A52, steps=6), r < 4.2, .5)
    c.fill(SHU, (r > 4.2) & (r < 4.9), .55)
    mine = np.minimum(np.abs(np.abs(t) - 1), np.minimum(np.abs(t), np.abs(np.abs(t) - .5))) * r * math.pi / HONE
    c.tone += np.where(mine < .30, .13, 0) - np.where((mine > .30) & (mine < .62), .07, 0)
    c.edge, c.ao = 0, .3


@layer
def kasa_ura(c):
    """内側: 明かりの透ける飴色の油紙。竹の小骨の影、五色のかがり糸"""
    r, t = _kasa_polar(c)
    c.base(ABURA, .6)
    c.tone[:] = .44 + .26 * (r / HANKEI) + (c.n3((.35, .35, .35), 9, 2) - .5) * .14
    ori = np.where(t < .15, (t + 1) / 1.15, 1 - (t - .15) / .85)
    c.tone += np.where((r > 9.4 + 3.4 * ori) & (r < 13.4 + 3.4 * ori), .20, 0)          # 蛇の目が透ける
    mine = np.minimum(np.abs(np.abs(t) - 1), np.minimum(np.abs(t), np.abs(np.abs(t) - .5))) * r * math.pi / HONE
    c.tone -= np.where(mine < .5, .22, 0)
    k = np.floor((t + 1) * 4).astype(int) % 4
    for i, rp in enumerate((SHU, P.Ramp(0x10205C, 0x3A62D0, 0xA8C8FF, steps=6), P.Ramp(0x6A4A10, 0xE8B43C, 0xFFF0B0, steps=6), SHIRO)):
        c.fill(rp, (r > 6.0 + .45 * (k % 2)) & (r < 7.3 + .45 * (k % 2)) & (k == i), .6)
    c.edge, c.ao = 0, .4


def bangasa():
    """番傘。原点は握り(+Y が頂)。骨 h_1..16 が頂から放射に開く（回すと閉じる）。玉は骨の先 r=23 に溜まる"""
    m = Model('jutsu/raigasa', density=3, seed=61, max_size=512)
    e = m.bone('e', None, (0, 0, 0))
    e.tube([(0, -7.5, 0), (0, ITADAKI - 1, 0)], [.80, .72], take(), segs=8, n=2, name='e')
    e.lathe([(.95, 3.6), (1.05, 3.2), (1.05, -3.2), (.95, -3.6)], tou(), segs=8, name='nigiri', density=4)
    e.lathe([(.2, ITADAKI + 2.4), (.9, ITADAKI + 2.0), (1.0, ITADAKI + .8), (2.6, ITADAKI + .1), (3.3, ITADAKI - .9)], P.lacquer('kuro', .34), segs=12, name='kashira', density=4)
    ro = m.bone('rokuro', 'e', (0, 13.4, 0))
    ro.lathe([(.8, 14.6), (1.7, 14.2), (1.7, 12.6), (.8, 12.2)], P.lacquer('kuro', .36), segs=12, name='rokuro', density=4)
    a = 180 / HONE
    for i in range(HONE):
        y = m.bone(f'y_{i + 1}', 'e', (0, ITADAKI, 0), rot=(0, 360 / HONE * i, 0))
        h = m.bone(f'h_{i + 1}', y.name, (0, ITADAKI - .2, -.8))
        rs = [.8, 5, 9.5, 14, 18.5, HANKEI]
        row = lambda r, dy, k: [(math.sin(math.radians(a * u)) * r, kasa_y(r) + dy - (.10 * abs(math.sin(math.pi * u)) * r / HANKEI), -math.cos(math.radians(a * u)) * r) for u in k]
        k = (1, .5, 0, -.5, -1)
        h.surface([row(r, .16, k) for r in rs], kasa_omote(), two_sided=False, smooth=True, name='omote')
        h.surface([row(r, -.10, k[::-1]) for r in rs], kasa_ura(), two_sided=False, smooth=True, name='ura')
        # 親骨と、下ろくろから出る小骨
        h.tube([(0, kasa_y(r) - .42, -r) for r in (1.2, 12, HANKEI + 1.0)], [.34, .34, .26], take(), segs=4, n=3, name='hone', density=2)
        m.bone(f'k_{i + 1}', y.name, (0, 13.6, -1.2)).tube([(0, 13.9, -1.6), (0, kasa_y(11) - .6, -11)], [.24, .24], take(), segs=4, n=1, name='kobone', density=2)
        h.cbox((0, kasa_y(HANKEI) - .35, -HANKEI - .7), (.9, .9, .8), P.lacquer('kuro', .4), name='saki')
        if i % 2 == 0:
            m.locator(f'saki_{i // 2 + 1}', h.name, (0, kasa_y(HANKEI) - .5, -HANKEI - 1))
    m.locator('itadaki', 'e', (0, ITADAKI + 2.4, 0))
    return m


@layer
def take(c):
    c.base(TAKE, .55)
    c.tone[:] = .46 + .20 * c.WN[..., 1] + .14 * np.abs(c.WN[..., 0]) + (c.n3((.8, .12, .8), 3, 2) - .5) * .22
    c.edge, c.ao = .2, .5


@layer
def tou(c):
    """籐を巻いた握り"""
    c.base(P.Ramp(0x1C0E0C, 0x6A2E1E, 0xC88050, steps=8), .5)
    c.tone[:] = .42 + .30 * ((c.P[..., 1] * 1.1 + np.arctan2(c.P[..., 0], c.P[..., 2]) / 6.283) % 1 > .35) + .12 * c.WN[..., 0]


def bangasa_clips():
    """hiraku 0-6: 閉じた傘がパッと開き、張りすぎて戻る / tojiru 0-5: 骨が柄へ畳まれる"""
    def tojita(k):
        """k=0 開 … 1 閉"""
        ch = {}
        for i in range(HONE):
            ch[f'h_{i + 1}'] = (-68 * k, 0, 0)
            ch[f'h_{i + 1}_scl'] = (1 - .70 * max(0, k) ** 1.4, 1, 1)
            ch[f'k_{i + 1}_pos'] = (0, -4.6 * k, 0)
            ch[f'k_{i + 1}_scl'] = (1, 1 - .5 * max(0, k), 1 - .94 * max(0, k) ** .8)
        ch['rokuro_pos'] = (0, -4.6 * k, 0)
        return ch
    a = Moves('raigasa/hiraku', 14, 'hold', (0, 0))
    a.k(0, **tojita(1)).k(1.2, 'in_quad', **tojita(.86)).k(3.6, 'out_expo', **tojita(-.10)).k(5.4, 'inout_sine', **tojita(.04)).k(8, 'inout_sine', **tojita(0))
    b = Moves('raigasa/tojiru', 12, 'hold', (0, 0))
    b.k(0, **tojita(0)).k(1.0, 'out_quad', **tojita(-.08)).k(4.0, 'in_cubic', **tojita(1.03)).k(6, 'out_quad', **tojita(1))
    return [a, b]


# ================================================================ 稲妻車
def guruma():
    """体を包む雷の車輪。軸は X、原点は輪の中心、半径 19px。左右二本の折れた輪を、矢羽の歯が渡す。上が -Z へ動く向きに回る"""
    m = Model('jutsu/inazuma_guruma', density=2, seed=83, max_size=512)
    rng = np.random.default_rng(9)
    w = m.bone('wa', None, (0, 0, 0))
    mat = inazuma(3)
    pt = lambda x, r, a: (x, math.cos(math.radians(a)) * r, -math.sin(math.radians(a)) * r)
    N = 11
    for sx in (-1, 1):
        q = []
        for i in range(N * 2):
            q.append(pt(sx * (5.6 + .5 * (i % 2)), 16.4 if i % 2 else 19.4, 360 / (N * 2) * (i + (.34 if i % 2 else 0)) + rng.uniform(-2, 2)))
        q += [q[0], q[1]]
        ore(w, q, [(1.55, 1.5)] * len(q), mat, segs=5, up=(1, 0, 0), name='rin')
        # 内へ折れこむ輻（や）: 中ほどで途切れて、体は見える
        for i in range(5):
            a = 72 * i + (14 if sx > 0 else 40)
            ore(w, [pt(sx * 5.4, 17, a), pt(sx * 5.2, 13.6, a + 9), pt(sx * 5.0, 13.0, a - 1), pt(sx * 4.6, 8.4, a + 7)], [(1.2, 1.2), (1.0, 1.0), (.9, .9), (.08, .08)], mat, segs=4, up=(1, 0, 0), name='ya')
    for i in range(N):
        a = 360 / N * (i + .5)
        # 矢羽の歯: 真ん中が先に地を噛む
        ore(w, [pt(-8.6, 17.6, a - 13), pt(-5.0, 19.4, a - 3), pt(0, 20.6, a + 7), pt(5.0, 19.4, a - 3), pt(8.6, 17.6, a - 13)], [(.1, .1), (1.5, 1.5), (1.9, 1.8), (1.5, 1.5), (.1, .1)], mat, segs=5, up=(0, .01, 1), name='ha')
        # 後ろへ流れる棘
        L = 5.4 + 2.6 * (i % 2)
        ore(w, [pt(0, 20.2, a + 5), pt(.8, 22.6, a - 5), pt(-.5, 23.2, a - 9), pt(0, 20.6 + L, a - 22)], [(1.5, 1.5), (1.1, 1.1), (.9, .9), (.06, .06)], mat, segs=4, up=(1, 0, 0), name='toge')
    return m


# ================================================================ 雷でんでん
AKA = P.Ramp(0x2A070A, 0xA32A22, 0xFF8A60, steps=10)
KAWA = P.Ramp(0x8A6E48, 0xEADBB6, 0xFFFBEA, steps=10)


@layer
def dai_kawa(c):
    """張り紙: 生成りの皮に、藍の角ばった渦（折れながら巻く雷）"""
    x, y = c.P[..., 0], c.P[..., 1] - 10.6
    r, a = np.hypot(x, y), np.arctan2(y, x)
    c.base(KAWA, .7)
    c.tone[:] = .66 + (c.n3((.7, .7, .7), 3, 2) - .5) * .12 - .20 * np.clip(r / 4.6, 0, 1) ** 4
    for k in range(2):
        u = ((a + k * math.pi) / (2 * math.pi)) % 1
        kaku = np.maximum(np.abs(x), np.abs(y)) * 1.02                     # 角ばった渦 = 雷文
        mid = .35 + 3.0 * u
        c.fill(P.Ramp(0x0C1040, 0x243BA4, 0x6C90F0, steps=6), (np.abs(kaku - mid) < .24 + .20 * u) & (r < 4.0), .5)
    c.fill(AKA, r > 4.25, .6)
    c.edge, c.ao = 0, .3


@layer
def dai_dou(c):
    c.base(AKA, .55)
    c.tone[:] = .42 + .30 * c.WN[..., 1] + (c.n3((.4, .4, .4), 5, 2) - .5) * .14
    z = c.P[..., 2]
    c.fill(P.Ramp(0x5A3A10, 0xE0A63A, 0xFFF3B8, steps=6), np.abs(np.abs(z) - 1.35) < .28, .6)
    c.edge, c.ao = .1, .5


@layer
def himo_(c):
    c.base(AKA, .7)
    c.tone[:] = .55 + .35 * (((c.P[..., 0] * 1.6 + c.P[..., 1]) % 1) > .5)


@layer
def dai_tama(c):
    c.base(P.Ramp(0x3A2A6A, 0xB9C0F4, 0xFFFFFF, steps=8), .7)
    c.tone[:] = .58 + .34 * c.WN[..., 1] + .10 * np.abs(c.WN[..., 0])


def dendendaiko():
    """柄つきの小太鼓。原点は握り、太鼓の中心は 10.6px 上、面は ±Z。紐の先の玉は himo_r / himo_l を Y で回すと皮を打つ"""
    m = Model('jutsu/dendendaiko', density=4, seed=91, max_size=256)
    e = m.bone('e', None, (0, 0, 0))
    e.tube([(0, -4.6, 0), (0, 6.6, 0)], [.62, .56], take(), segs=8, n=2, name='e')
    e.lathe([(.74, 2.0), (.80, 1.6), (.80, -2.6), (.74, -3.0)], tou(), segs=8, name='nigiri')
    e.tube([(0, 15.0, 0), (0, 16.4, 0)], [.56, .30], take(), segs=8, n=1, name='saki')
    t = m.bone('taiko', 'e', (0, 10.6, 0))
    R, D = 4.6, 1.7
    ring = [(math.cos(2 * math.pi * i / 16), math.sin(2 * math.pi * i / 16)) for i in range(17)]
    t.surface([[(x * R * k, 10.6 + y * R * k, z) for x, y in ring[::-1]] for k, z in ((1, -D), (1.07, -D * .5), (1.07, D * .5), (1, D))], dai_dou(), two_sided=True, smooth=True, name='dou')
    for z, rr in ((-D, ring), (D, ring[::-1])):
        t.surface([[(x * R * k, 10.6 + y * R * k, z * (1 + .10 * (1 - k))) for x, y in rr] for k in (.02, .5, 1)], dai_kawa(), two_sided=True, smooth=False, name='kawa')
    for i in range(12):
        a = 2 * math.pi * (i + .5) / 12
        for z in (-1.35, 1.35):
            t.cbox((math.cos(a) * 4.95, 10.6 + math.sin(a) * 4.95, z), (.5, .5, .5), P.metal('gold') if hasattr(P, 'metal') else gaku_kin(), name='byou')
    for sx, n in ((1, 'himo_r'), (-1, 'himo_l')):
        b = m.bone(n, 'taiko', (sx * 4.9, 10.6, 0))
        b.tube([(sx * 4.9, 10.6, 0), (sx * 8.6, 10.6, 0)], [.20, .20], himo_(), segs=4, n=3, name='himo')
        b.tube([(sx * 8.4, 10.6, 0), (sx * 8.7, 10.6, 0), (sx * 9.4, 10.6, 0), (sx * 10.1, 10.6, 0), (sx * 10.4, 10.6, 0)], [.15, .80, 1.1, .80, .1], dai_tama(), segs=8, n=4, name='tama')
        m.locator('tama_' + n[-1], n, (sx * 9.4, 10.6, 0))
    # 柄の尻の房
    f = m.bone('fusa', 'e', (0, -4.6, 0), dyn=dict(stiff=.2, damp=.85, grav=.2, drag=.6, limit=[60, 20, 60]))
    f.tube([(0, -4.6, 0), (0, -6.0, 0), (0, -9.4, 0)], [.22, .62, .80], himo_(), segs=6, n=2, name='fusa')
    m.locator('men', 'taiko', (0, 10.6, 0))
    return m


# 皮を打つ拍。前半は「デン・デン・デンデン」、だんだん詰まって連打になる（Dendendaiko.UCHI と同じ並び）
DEN = (4, 8, 12, 14, 18, 21, 24, 26, 29, 31, 33, 35, 37, 39, 41, 43, 45, 47, 49)


def dendendaiko_clips():
    a = Moves('dendendaiko/furu', 60, 'hold', (0, 0))
    a.k(0, e=(0, 0, 0), himo_r=(0, 0, -50), himo_l=(0, 0, 50))
    a.k(2.2, 'inout_sine', e=(0, -34, 0), himo_r=(0, 60, -20), himo_l=(0, 60, 20))
    for i, t in enumerate(DEN):
        s = 1 if i % 2 == 0 else -1
        a.k(t, 'in_quad' if i < 4 else 'inout_sine', e=(0, 52 * s, 0), himo_r=(0, 152 * s, 0), himo_l=(0, 152 * s, 0), taiko=(0, 0, 0))
        nx = DEN[i + 1] if i + 1 < len(DEN) else t + 4
        if nx - t > 2.5:
            a.k(t + .9, 'out_quad', e=(0, 46 * s, 0), himo_r=(0, 112 * s, 0), himo_l=(0, 112 * s, 0))
    a.k(56, 'out_sine', e=(0, 0, 0), himo_r=(0, 0, -60), himo_l=(0, 0, 60))
    # 放す時: デデン！
    b = Moves('dendendaiko/shime', 24, 'hold', (0, 0))
    b.k(0, e=(0, 40, 0), himo_r=(0, 90, 0), himo_l=(0, 90, 0)).k(2, 'in_quad', e=(0, -60, 0), himo_r=(0, -152, 0), himo_l=(0, -152, 0)).k(4, 'in_quad', e=(0, 64, 0), himo_r=(0, 152, 0), himo_l=(0, 152, 0))
    b.k(5.4, 'out_quad', himo_r=(0, 96, 0), himo_l=(0, 96, 0), e=(0, 58, 0)).k(12, 'out_sine', himo_r=(0, 20, -70), himo_l=(0, 20, 70), e=(0, 10, 0)).k(24, 'inout_sine', himo_r=(0, 0, -82), himo_l=(0, 0, 82), e=(0, 0, 0))
    return [a, b]


BEASTS = {'ishi_kuro': (lambda: ishi('ishi_kuro', kuroishi()), lambda: [], None, 'raiton'), 'ishi_shiro': (lambda: ishi('ishi_shiro', shiroishi()), lambda: [], None, 'raiton'), 'ten_no_te': (ten_no_te, ten_no_te_clips, None, 'raiton'), 'goke_kuro': (lambda: goke('goke_kuro', 'kuro'), lambda: [], None, 'raiton'), 'goke_shiro': (lambda: goke('goke_shiro', 'shiro'), lambda: [], None, 'raiton'),
          'ikazuchi_torii': (torii, torii_clips, None, 'raiton'), 'raigasa': (bangasa, bangasa_clips, None, 'raiton'),
          'inazuma_guruma': (guruma, lambda: [], None, 'raiton'), 'dendendaiko': (dendendaiko, dendendaiko_clips, None, 'raiton')}


def view(name, out, cams=((35, 12), (150, 14), (0, -38)), poses=(None,), zoom=1.0, size=(640, 520)):
    """色つきの模型を、そのままの絵で回して見る"""
    from nk import render as R
    build, clips = BEASTS[name][:2]
    m = build()
    m.finish()
    me = R.Mesh(m)
    lo, hi = R.bounds(me)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .72 / zoom
    bg = (R.rgb(0x1A2040), R.rgb(0x0C1024))
    ims = [R.render([(me,)], R.Cam(y, p, d, c, 34), size, ground=False, bg=bg) for y, p in cams]
    R.grid(ims, len(cams), f'{out}/{name}_turn.png')
    for k in clips():
        js = k.clip()
        ts = [0, 8, 16, 30, 42, 45, 62, 90] if name == 'ten_no_te' else [k.length * q for q in (0, .06, .10, .15, .2, .3, .5, .9)]
        me2, ps, _ = R._frames(me, js, ts)
        ims = [R.label(R.render([(me2, q)], R.Cam(18, -12, d * .9, c, 34), (480, 400), ground=False, bg=bg), f't={t:.1f}', fill=(230, 220, 200)) for t, q in zip(ts, ps)]
        R.grid(ims, 4, f'{out}/{name}_{k.path.split("/")[-1]}.png')
    print('view', name, m.count() if hasattr(m, 'count') else '')


if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.view = lambda n, o: view(n, o)
    B.main(sys.argv[1:])
