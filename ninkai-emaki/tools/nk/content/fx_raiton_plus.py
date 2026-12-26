"""雷遁の追加の術の器物。

    tools/dev/heavy.sh python3 tools/nk/content/fx_raiton_plus.py [名前…] [--view 出力先]

ten_no_te   天元: 雲から降りる天の碁打ちの手。白磁の手、雷文の狩衣の袖、朱の袖括り。原点は手首、正面(-Z)が指先。
goke        天元: 碁笥（黒と白の石の器）。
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
    m.locator('ishi', 'te', (-5.6, -2.0, -53.5))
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
    """0 雲の上 → 16 降りて止まる → 40 まで静止（息だけ） → 47 振りかぶり → 50 打つ → 余韻、雲へ帰る。原点の移動は px"""
    c = Moves('ten_no_te/utsu', 110, 'hold', (0, 4))
    pose(c, 0, root_pos=(0, 92, 96), root=(-10, 6, 0), te=(26, 0, -10), **MOTSU)
    pose(c, 15, 'out_cubic', root_pos=(0, -3, -2), root=(3, 0, 0), te=(-10, 0, 3), **MOTSU)
    pose(c, 23, 'inout_sine', root_pos=(0, 0, 0), root=(0, 0, 0), te=(0, 0, 0), **MOTSU)
    pose(c, 34, 'inout_sine', root_pos=(0, 1.0, .4), root=(-.6, 0, 0), te=(1.5, 0, 0), **MOTSU)
    # 振りかぶって、打つ
    pose(c, 42, 'inout_sine', root_pos=(0, 9, 5), root=(-5, 0, 0), te=(24, 0, 0), **MOTSU)
    pose(c, 45, 'in_cubic', root_pos=(0, -15, -7), root=(6, 0, 0), te=(-30, 0, 0), **UTSU)
    pose(c, 48, 'out_cubic', root_pos=(0, -18, -8), root=(7, 0, 0), te=(-34, 0, 0), **UTSU)
    pose(c, 62, 'inout_sine', root_pos=(0, -16, -7), root=(6, 0, 0), te=(-28, 0, 0), **UTSU)
    # 指をほどいて、袖を引くように帰る
    pose(c, 76, 'inout_sine', root_pos=(0, 2, 6), root=(0, -3, 0), te=(8, 0, 6), **HIRAKU)
    pose(c, 110, 'in_quad', root_pos=(0, 96, 110), root=(-12, -10, 0), te=(34, 0, 14), **HIRAKU)
    return [c]


# ================================================================ 天元: 碁笥
def goke(name, stones):
    """丸く張った木の器。蓋は横に置く。中には石が山になっている"""
    m = Model('jutsu/' + name, density=4, seed=19, max_size=512)
    b = m.bone('utsuwa', None, (0, 0, 0))
    ki = P.wood('kuri', axis='x', tone=.52, grain=1.1) + add(lambda c: .16 * c.WN[..., 1] + .18 * np.exp(-((c.V - .30) / .10) ** 2))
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


BEASTS = {'ten_no_te': (ten_no_te, ten_no_te_clips, None, 'raiton'), 'goke_kuro': (lambda: goke('goke_kuro', 'kuro'), lambda: [], None, 'raiton'), 'goke_shiro': (lambda: goke('goke_shiro', 'shiro'), lambda: [], None, 'raiton')}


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
        ts = [0, 8, 16, 30, 42, 45, 62, 90]
        me2, ps, _ = R._frames(me, js, ts)
        ims = [R.label(R.render([(me2, q)], R.Cam(18, -12, d * .9, c, 34), (480, 400), ground=False, bg=bg), f't={t:.1f}', fill=(230, 220, 200)) for t, q in zip(ts, ps)]
        R.grid(ims, 4, f'{out}/{name}_{k.path.split("/")[-1]}.png')
    print('view', name, m.count() if hasattr(m, 'count') else '')


if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.view = lambda n, o: view(n, o)
    B.main(sys.argv[1:])
