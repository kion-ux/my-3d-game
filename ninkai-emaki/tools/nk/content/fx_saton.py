"""砂遁の道具の模型: 鹿威し・砂時計（枯山水 砂津波）。

    tools/dev/heavy.sh python3 tools/nk/content/fx_saton.py [shishi|sunadokei …] [--view 出力先] [--quick]
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves
from nk.fxkit import GREY, base, strokes
from nk.model import Model, V
from nk.paint import cloth, dirt, gold, grad, lacquer, layer, rope, steel, stone, wood


TAKE = (0x3C4420, 0x8E9A4E, 0xDCE09A)


@layer
def take(c, r=TAKE, tone=.55, node=7.0, axis=0, off=0.0, seed=0):
    """竹の幹: 縦の細い筋、節の白い粉と濃い輪"""
    c.base(r, tone)
    t = (c.P[..., axis] + off) / node
    f = np.abs(t - np.round(t)) * node
    c.tone += .10 * np.sin(c.P[..., 1 if axis == 0 else 0] * 5.3 + c.P[..., 2] * 3.1) * .5
    c.tone = np.where(f < .30, c.tone - .30, np.where(f < .95, c.tone + .20, c.tone))


# ================================================================ 鹿威し
def shishi():
    """石を打つ竹筒。水の代わりに砂を受ける。原点は地面、筒は X 軸に沿い、口は -X。16px=1ブロック"""
    m = Model('jutsu/shishi', density=2, seed=31, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    ki = wood('ki', axis='y', tone=.36, seed=3) + dirt(height=3)
    for s in (-1, 1):
        r.tube([(1.5, -2, s * 4.0), (1.4, 8, s * 3.9), (1.6, 17.5, s * 4.1)], .85, take(TAKE, .42, 6, 1, 1.0 * s), segs=7)
    r.tube([(1.5, 13.2, -5.4), (1.5, 13.2, 5.4)], .5, ki, segs=6)
    # 打たれる石と、砂を受ける鉢
    ishi = stone('ishi', .50, seed=7) + grad(-.12)
    r.lathe([(0, 5.4), (3.0, 5.1), (4.6, 3.6), (5.4, 1.2), (5.8, -1.5)], ishi, center=(14.0, 0, 0), segs=9, smooth=False)
    r.lathe([(0, 3.6), (4.6, 3.4), (5.3, 5.6), (6.6, 5.4), (7.4, 2.6), (7.6, -1.5)], stone('ishi', .44, seed=9) + grad(-.14), center=(-15.0, 0, 0), segs=11, smooth=False)
    # 砂を注ぐ筧
    r.tube([(-7.5, -2, -10.5), (-7.4, 12, -10.4), (-7.6, 26, -10.6)], 1.05, take(TAKE, .40, 7, 1), segs=7)
    r.tube([(-7.6, 23.6, -13.0), (-8.6, 23.0, -6), (-9.6, 22.0, 0.4)], .80, take(TAKE, .50, 6, 2), segs=7)
    t = m.bone('take', 'root', (1.5, 13.2, 0))
    t.tube([(13.6, 13.0, 0), (6, 13.1, 0), (-4, 13.2, 0), (-10.0, 13.3, 0)], 2.0, take(TAKE, .60, 7.4, 0, 1.2), segs=9)
    # 斜めに削いだ口
    t.surface(np.array([[(-10.0, 13.3 + 2.0 * math.cos(a), 2.0 * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 10)],
                        [(-13.0 - 1.6 * math.cos(a + math.pi), 13.3 + 2.0 * math.cos(a), 2.0 * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 10)]]), take(TAKE, .62, 7.4, 0, 1.2), two_sided=True)
    t.torus((5.2, 13.1, 0), 2.1, .35, rope('wara', tone=.45), segs=10, axis='x')
    m.locator('kuchi', 'take', (-13.6, 13.3, 0))
    m.locator('utsu', 'root', (14, 5.6, 0))
    return m


def shishi_clips():
    # 口が重くなって傾き、砂をこぼし、軽くなって戻り、石を打つ（24 tick）
    c = Moves('shishi/utsu', 44, 'hold', (0, 2))
    c.k(0, take=(0, 0, -21)).k(9, 'inout_sine', take=(0, 0, -18)).k(13, 'in_cubic', take=(0, 0, 33)).k(14.5, 'out_quad', take=(0, 0, 28)).k(18, 'inout_sine', take=(0, 0, 31))
    c.k(24, 'in_quad', take=(0, 0, -23)).k(26, 'out_quad', take=(0, 0, -17)).k(28.4, 'in_quad', take=(0, 0, -22.4)).k(30, 'out_quad', take=(0, 0, -20.6)).k(32, take=(0, 0, -21)).k(44, take=(0, 0, -21))
    return [c]


# ================================================================ 砂時計
def sunadokei():
    """漆の枠と金の金具。硝子と砂は Java が描く。原点は中心、上下対称。56px で高さ 14 ブロックになる大きさで使う"""
    m = Model('jutsu/sunadokei', density=2, seed=41, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    shu, kuro, kin = lacquer('shu', tone=.46, seed=2), lacquer('sumi', tone=.40, seed=5), gold()
    for s in (1, -1):
        P = [(0, 29.4), (9, 29.4), (14.2, 28.8), (15.6, 27.6), (15.6, 25.8), (14.4, 24.8), (11.8, 24.2), (11.0, 22.8), (7.0, 22.2), (0, 22.2)]
        r.lathe([(a, y * s) for a, y in (P if s > 0 else P[::-1])], shu, segs=16, smooth=False)
        r.torus((0, 26.7 * s, 0), 15.6, .75, kin, segs=20, axis='y')
        r.torus((0, 23.2 * s, 0), 11.2, .55, kin, segs=18, axis='y')
        for i in range(8):
            a = math.pi / 4 * i + math.pi / 8
            r.lathe([(0, 1.0), (1.0, .7), (1.5, 0), (1.0, -.7), (0, -1.0)], kin, center=(math.cos(a) * 12.0, 29.4 * s, math.sin(a) * 12.0), segs=7)
    for i in range(4):
        a = math.pi / 2 * i + math.pi / 4
        x, z = math.cos(a) * 12.4, math.sin(a) * 12.4
        r.lathe([(1.0, 24.8), (1.5, 22.6), (1.1, 20.8), (1.7, 17.0), (1.9, 11.0), (1.2, 5.4), (1.9, 3.4), (1.2, 1.7), (2.3, 0), (1.2, -1.7), (1.9, -3.4), (1.2, -5.4), (1.9, -11.0), (1.7, -17.0), (1.1, -20.8), (1.5, -22.6), (1.0, -24.8)], kuro, center=(x, 0, z), segs=8)
        r.torus((x, 0, z), 2.3, .45, kin, segs=10, axis='y')
        for y in (4.4, -4.4, 19.6, -19.6):
            r.torus((x, y, z), 1.35, .32, kin, segs=8, axis='y')
    # くびれを締める真田の輪
    r.torus((0, 0, 0), 3.0, .8, rope('shu', tone=.5), segs=14, axis='y')
    r.torus((0, 0, 0), 3.7, .35, kin, segs=14, axis='y')
    return m


# ================================================================ 黒鉄の大太刀
def _ha(c, u):
    """刀身: U=棟→刃 V=根元→先。鎬地は黒く、平地は木目の鍛え肌、刃文は大のたれに足が入る"""
    z = -c.P[..., 2]
    hada = np.sin(z * .9 + 2.2 * np.sin(u * 9 + z * .23)) * np.sin(u * 26 + 1.7 * np.sin(z * .5))
    c.tone = np.where(u < .40, .17 + .03 * hada, .30 + .055 * hada)
    c.tone = np.where(np.abs(u - .41) < .025, .52, c.tone)
    ha = .72 + .055 * np.sin(z * .42) + .035 * np.sin(z * .97 + 1.3)
    ashi = ((z * .8) % 1 < .24) & (u > ha - .06) & (u < ha + .05)
    c.tone = np.where(u > ha, .74 + .10 * (u - ha) / .28, c.tone)
    c.tone = np.where(np.abs(u - ha) < .022, .93, c.tone)
    c.tone = np.where(ashi, c.tone * .72 + .10, c.tone)
    c.tone = np.where(u > .955, 1.0, c.tone)


@layer
def yaiba(c, flip=False):
    c.base(GREY, .5)
    _ha(c, 1 - c.U if flip else c.U)


def _sori(z, k=7.0):
    """反り。根元と先で高い"""
    t = np.clip((-z - 10) / 94, 0, 1)
    return k * (t ** 2) * .9


def kurogane():
    """大太刀の刀身。-Z が先、刃は下(-Y)。16px を 2 ブロックで描くと全長 14 ブロック"""
    m = Model('jutsu/kurogane', density=2, seed=52, max_size=1024)
    m.bone('root', None, (0, 0, 0))
    b = m.bone('ha', 'root', (0, 0, -10))
    n = 26
    zs = np.concatenate([np.linspace(-10, -88, n - 7), np.linspace(-91, -104, 8)[:7], [-105.5]])
    back, rid, cut, th = [], [], [], []
    for z in zs:
        y = _sori(z)
        w = 8.6 - 1.5 * (-z - 10) / 94
        tip = np.clip((-z - 89) / 16.5, 0, 1)
        top, low = y + w * .5, y - w * .5
        low = low + (top - low) * tip ** 1.9 * .96
        back.append((0, top, z)); cut.append((0, low, z)); rid.append((0, top - (top - low) * .40, z))
        th.append(1.45 * (1 - .75 * tip))
    back, rid, cut, th = map(np.array, (back, rid, cut, th))
    X = V(1, 0, 0)
    for s in (1, -1):
        g = np.stack([back + X * s * th[:, None] * .62, rid + X * s * th[:, None], (rid + cut) / 2 + X * s * th[:, None] * .62, cut], 1)
        nn = np.cross(g[1, 0] - g[0, 0], g[0, 1] - g[0, 0])
        b.surface(g if nn[0] * s > 0 else g[:, ::-1], yaiba(flip=nn[0] * s <= 0), two_sided=False, smooth=False, name='ha')
    g = np.stack([back + X * th[:, None] * .62, back - X * th[:, None] * .62], 1)
    b.surface(g if np.cross(g[1, 0] - g[0, 0], g[0, 1] - g[0, 0])[1] > 0 else g[:, ::-1], base(.36) + strokes(4, .10, .5, seed=4), two_sided=False, smooth=False, name='mune')
    for i, z in enumerate((-12, -34, -58, -82, -105.5)):
        m.locator(f'ha{i}', 'ha', (0, _sori(z), z))
    m.locator('saki', 'ha', (0, _sori(-105), -105.5))
    return m


def kurogane_tsuka():
    """柄・鍔・鎺。素の絵の色で描く"""
    m = Model('jutsu/kurogane_tsuka', density=2, seed=53, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    tetsu, kin = steel('kuro', tone=.5, seed=4), gold()
    r.lathe([(1.85, 8.4), (1.6, 3), (1.75, -4), (1.5, -11)], cloth('washi', tone=.42, fold=.2, seed=2), segs=10, axis='z')
    # 菱に巻いた柄糸
    for k in (0, 1):
        q = [(1.75 * math.cos(a), 1.75 * math.sin(a), 10.0 - 17.6 * i / 48) for i in range(49) for a in [(1 if k else -1) * i / 48 * 2 * math.pi * 2.5 + k * math.pi]]
        r.tube(q, .52, cloth('enji', tone=.42, fold=.3, seed=6), segs=5)
    r.lathe([(2.0, -10.2), (2.2, -11.4), (1.9, -12.4), (0, -12.6)], tetsu, segs=10, axis='z')
    r.lathe([(2.1, 8.8), (2.3, 8.4), (2.1, 7.6)], tetsu, segs=10, axis='z')
    # 鍔: 木瓜形、縁は金
    A = np.linspace(0, 2 * math.pi, 33)
    R = [6.6 + .75 * abs(math.cos(2 * a)) ** .6 for a in A]
    for z, up in ((-8.7, 1), (-9.9, -1)):
        g = np.array([[(q * math.cos(a), q * math.sin(a), z) for a, q in zip(A, R)], [(1.2 * math.cos(a), 1.2 * math.sin(a), z) for a in A]])
        nn = np.cross(g[1, 0] - g[0, 0], g[0, 1] - g[0, 0])
        r.surface(g if nn[2] * up > 0 else g[:, ::-1], steel('kuro', tone=.42, seed=9, angle=70), two_sided=False, smooth=False, name='tsuba')
    r.tube([(q * math.cos(a), q * math.sin(a), -9.3) for a, q in zip(A, R)], .75, kin, segs=6)
    for i in range(4):
        a = math.pi / 4 + math.pi / 2 * i
        r.torus((4.4 * math.cos(a), 4.4 * math.sin(a), -9.3), 1.0, .40, kin, segs=8, axis='z')
    # 鎺
    r.taper((-1.4, -5.9, -14.8), (1.4, 5.7, -9.6), kin, top=(.7, 1), bottom=(.5, 1))
    return m


def kurogane_clips():
    """鍛え(15, 23, 31): 塊が打たれるたびに薄く長く伸びる"""
    c = Moves('kurogane/tanren', 38, 'hold', (0, 2))
    c.k(0, ha_scl=(1.2, .5, .05)).k(13.5, 'inout_sine', ha_scl=(1.9, 1.05, .20)).k(15, 'in_quad', ha_scl=(2.0, 1.10, .20)).k(15.8, 'out_cubic', ha_scl=(1.55, 1.20, .42)).k(17.5, 'out_quad', ha_scl=(1.6, 1.10, .40)).k(22.8, 'inout_sine', ha_scl=(1.6, 1.10, .42))
    c.k(23.8, 'out_cubic', ha_scl=(1.22, 1.14, .74)).k(25.5, 'out_quad', ha_scl=(1.26, 1.06, .71)).k(30.8, 'inout_sine', ha_scl=(1.26, 1.06, .72)).k(31.8, 'out_cubic', ha_scl=(.96, 1.05, 1.03)).k(34, 'out_quad', ha_scl=(1, 1, 1)).k(38, ha_scl=(1, 1, 1))
    return [c]


# ================================================================ 砂の守人・埴輪
SUYAKI = (0x6A3524, 0xC07A4C, 0xF2C894)
BENI = (0x5E1A14, 0xA63A26, 0xDB7A54)
YAMI = (0x050304, 0x0E0908, 0x1C1210)


def _hibi(c, seed, th=.010, f=(.055, .075, .055)):
    """素焼きの細いひび。1 のところが割れ目"""
    n = c.n3(f, seed, 3)
    g = c.n3((.05, .05, .05), seed + 7, 2)
    return (np.abs(n - .5) < th) & (g > .56)


@layer
def suyaki(c, tone=.52, seed=0, hake=1.0, dan=None, hibi=1.0):
    """素焼きの肌: 縦の刷毛目、焼きむら、粘土の輪積みの段、ひび。dan=横に刻む線の高さ"""
    c.base(SUYAKI, tone)
    P = c.P
    a = np.arctan2(P[..., 0], -P[..., 2])
    c.tone += (.045 * np.sin(a * 46 + 2.5 * np.sin(P[..., 1] * .21)) + .03 * np.sin(a * 91)) * hake
    c.tone += (c.n3((.05, .04, .05), seed + 3, 2) - .5) * .22
    c.tone += (c.n3((.6, .6, .6), seed + 5, 1) - .5) * .08
    for y in dan or ():
        d = P[..., 1] - y
        c.tone = np.where(np.abs(d) < .6, .20, np.where((d >= .6) & (d < 1.6), c.tone + .13, c.tone))
    if hibi:
        h = _hibi(c, seed + 11, .010 * hibi)
        c.tone = np.where(h, .06, np.where(np.roll(h, 1, 0), c.tone + .14, c.tone))


@layer
def koumen(c, seed=0):
    """顔: 頬の三本の線刻と、丸くはいた朱"""
    P = c.P
    x, y = np.abs(P[..., 0]), P[..., 1]
    front = P[..., 2] < -2
    r = np.hypot(x - 6.4, (y - 87.4) * 1.05)
    c.fill(BENI, front & (r < 2.3) & (c.n3((1.3, 1.3, 1.3), 5, 1) > .22))
    for k in range(3):
        d = np.hypot(x - 2.2, y - 92.5) - (7.6 + 1.5 * k)
        c.tone = np.where(front & (np.abs(d) < .42) & (y < 88.8 - .2 * k) & (x > 4.6 - .8 * k), .16, c.tone)


@layer
def yoroi(c, seed=0):
    """短甲: 横矧ぎの板、鋲、三角の線刻、胸の朱の帯"""
    P = c.P
    a, y = np.arctan2(P[..., 0], -P[..., 2]), P[..., 1]
    for k, y0 in enumerate((50.5, 57, 63.5, 70)):
        d = y - y0
        c.tone = np.where(np.abs(d) < .55, .17, np.where((d > 0) & (d < 1.7), c.tone + .16, c.tone))
        u = (a * 14 / (2 * math.pi) / 1.0 + (k % 2) * .5) % 1 - .5
        c.tone = np.where(np.hypot(u * 6.2, d - 3.6) < 1.0, .88, np.where(np.hypot(u * 6.2, d - 2.8) < 1.15, .32, c.tone))
    # 三角の鋸歯の帯
    u = (a * 14 / (2 * math.pi)) % 1
    tri = (y > 71.5) & (y < 76.8) & (np.abs(u - .5) * 2 < (76.8 - y) / 5.3)
    c.fill(BENI, tri)
    c.tone = np.where((y > 71.5) & (y < 76.8) & (np.abs(np.abs(u - .5) * 2 - (76.8 - y) / 5.3) < .16), .18, c.tone)
    c.tone = np.where((np.abs(P[..., 0]) < .5) & (P[..., 2] < 0) & (y < 71), .14, c.tone)


@layer
def yami(c):
    """中の闇"""
    c.base(YAMI, .35)
    c.tone += (c.n3((.3, .3, .3), 3, 1) - .5) * .3


def _rad(prof, y):
    ys = [q[1] for q in prof][::-1]
    return float(np.interp(y, ys, [q[0] for q in prof][::-1]))


def _kakera(bone, prof, ang, y, size, seed, lift, mat, name, thick=0.0, tall=1.0, cz=0.0):
    """回転体の肌に貼りつく、縁のぎざぎざの欠片。ang=0 正面、正が右(+X)。thick>0 で縁に厚み"""
    rg = np.random.default_rng(seed)
    n = 13
    rs = size * (0.78 + .34 * rg.random(n))
    rings = []
    for k, L in ((0.0, lift), (.5, lift), (1.0, lift)) + (((1.0, lift - thick),) if thick else ()):
        row = []
        for i in range(n + 1):
            t = 2 * math.pi * i / n
            q = rs[i % n] * k
            yy = y + math.sin(t) * q * tall
            r = _rad(prof, yy) + L
            a = math.radians(ang) + math.cos(t) * q / max(r, 1)
            row.append((r * math.sin(a), yy, -r * math.cos(a) + cz))
        rings.append(row)
    g = np.array(rings)
    v = np.cross(g[2, 1] - g[1, 1], g[1, 2] - g[1, 1])
    o = np.array([g[1, 1][0], 0, g[1, 1][2] - cz])
    bone.surface(g if v @ o < 0 else g[:, ::-1], mat, two_sided=False, smooth=False, name=name, occlude=False)


KURA = [(12.4, 79.5), (14.6, 75), (15.4, 69), (15.0, 62), (13.2, 54), (13.0, 47)]
KUSA = [(13.4, 49), (15.2, 44), (18.6, 34.5)]
KABU = [(0, 111.2), (4.2, 110.2), (8.0, 106.8), (10.2, 102), (10.9, 97)]
KAO = [(8.6, 99), (9.1, 93), (8.9, 87), (7.6, 82), (6.8, 78)]


def ana(bone, prof, x0, y0, r, tall=1.0, rim=.42, lift=.20):
    """顔の丸い穴。肌の丸みに沿わせ、縁をわずかに盛る"""
    def at(a, k, L):
        x, y = x0 + r * k * math.cos(a), y0 + r * k * tall * math.sin(a)
        q = _rad(prof, y) + L
        return x, y, -math.sqrt(max(q * q - x * x, .1))
    A = np.linspace(0, 2 * math.pi, 15)
    bone.surface(np.array([[at(a, k, lift) for a in A] for k in (0, .55, 1)]), yami(), two_sided=True, smooth=False, name='ana', occlude=False)
    if rim:
        bone.tube([at(a, 1.08, .05) for a in A], rim, suyaki(.70, 45, hibi=0), segs=5, cap=False)


def haniwa():
    """高さ七ブロックの埴輪の武人。衝角のある冑、短甲、草摺、足結の袴、環頭の直刀。目と口は丸い穴。16px=1ブロック"""
    m = Model('jutsu/haniwa', density=1, seed=61, max_size=512)
    root = m.bone('root', None, (0, 0, 0))
    hips = m.bone('hips', 'root', (0, 40, 0))
    # 脚: 膝の下で紐を結んだ、風船のような袴
    for s, q in ((1, 'r'), (-1, 'l')):
        g = m.bone('leg_' + q, 'hips', (8.2 * s, 41, 0))
        g.lathe([(7.2, 43), (8.4, 35), (8.8, 27), (7.6, 20.5), (5.6, 17.6)], suyaki(.50, 3 + s, dan=(34, 27)), center=(8.2 * s, 0, 0), segs=12)
        g.torus((8.2 * s, 17.4, 0), 5.9, 1.25, suyaki(.66, 9), segs=12, axis='y')
        g.lathe([(5.8, 16.8), (7.2, 11), (7.6, 5.5), (7.0, 3.5)], suyaki(.48, 5 + s, dan=(10.5,)), center=(8.2 * s, 0, 0), segs=12)
        g.taper((8.2 * s - 5.4, 0, -11.5), (8.2 * s + 5.4, 5.2, 6.6), suyaki(.44, 7) + dirt(height=3), top=(.82, .84), density=1)
        for z in (-1, 1):
            g.tube([(8.2 * s, 17.4, -6.4), (8.2 * s + 2.2 * z, 15.4, -8.4), (8.2 * s + 3.4 * z, 12.4, -8.6)], [1.0, .9, .6], suyaki(.68, 8, hibi=0), segs=5)
    # 草摺
    k = m.bone('kusazuri', 'hips', (0, 48, 0))
    k.lathe(KUSA, suyaki(.54, 21, dan=(44.6, 39.6)), segs=18, caps=(False, yami()))
    k.lathe([(18.6, 34.5), (17.0, 34.6), (12.0, 47)], yami(), segs=18)
    # 胴
    t = m.bone('torso', 'hips', (0, 47, 0))
    t.lathe(KURA, suyaki(.56, 31) + yoroi(), segs=20)
    t.lathe([(6.4, 82.5), (9.6, 81.2), (12.6, 79.3)], suyaki(.60, 33), segs=16)
    t.torus((0, 48.2, 0), 13.3, 1.5, suyaki(.40, 35), segs=20, axis='y')
    # 首
    h = m.bone('head', 'torso', (0, 80, 0))
    h.lathe(KAO, suyaki(.62, 41, hake=.5, hibi=.8) + koumen(), segs=16)
    face = lambda y: -_rad(KAO, y)
    ana(h, KAO, 3.7, 91.0, 2.0, 1.08), ana(h, KAO, -3.7, 91.0, 2.0, 1.08), ana(h, KAO, 0, 84.8, 1.75, .92)
    h.taper((-1.1, 87.6, face(89) - 1.9), (1.1, 93.6, face(89) + .8), suyaki(.70, 47, hibi=0), top=(.7, .35), shift=(0, .7))
    # 冑: 前へ衝角が張り出す。錣は後ろと脇だけ
    h.lathe(KABU, suyaki(.50, 51, dan=(97.9, 102.6)), segs=18)
    h.lathe([(10.9, 97), (9.0, 97.3)], suyaki(.30, 52), segs=18)
    prow = [(0, 111.4, -1.0), (0, 107.6, -8.6), (0, 101.6, -12.8), (0, 96.4, -14.2)]
    g = np.array([[(w, y - .2, z + 5.5) for (_, y, z), w in zip(prow, (1.2, 5.0, 7.4, 8.4))], prow, [(-w, y - .2, z + 5.5) for (_, y, z), w in zip(prow, (1.2, 5.0, 7.4, 8.4))]])
    h.surface(g, suyaki(.58, 53, dan=(98,)), two_sided=True, smooth=False, name='shoukaku')
    h.lathe([(10.8, 97.6), (11.8, 92), (13.6, 86.5)], suyaki(.46, 54, dan=(94.6, 90.4)), segs=14, arc=(62, 298), two_sided=True)
    h.tube([(0, 110.6, -.5), (0, 114.6, .4), (0, 118.0, 3.4)], [1.1, 1.0, .5], suyaki(.60, 55, hibi=0), segs=6)
    # みずら
    for s in (1, -1):
        h.tube([(8.8 * s, 95, -3.4), (11.4 * s, 91.5, -4.6), (11.8 * s, 86.4, -4.8), (10.8 * s, 82.0, -4.6)], [1.7, 2.3, 2.5, 1.9], suyaki(.40, 57 + s), segs=7)
        h.torus((11.6 * s, 88.4, -4.8), 2.5, .6, suyaki(.70, 58, hibi=0), segs=9, axis='y')
    # 腕
    for s, q in ((1, 'r'), (-1, 'l')):
        a = m.bone('arm_' + q, 'torso', (15.0 * s, 74.5, 0))
        a.tube([(14.0 * s, 74.5, 0), (18.4 * s, 71, 0), (19.6 * s, 64, -.4), (19.6 * s, 58, -.8)], [4.8, 5.0, 4.5, 4.2], suyaki(.52, 61 + s), segs=10)
        f = m.bone('forearm_' + q, 'arm_' + q, (19.6 * s, 58, -.8))
        a.tube([(19.6 * s, 58.6, -.8), (19.6 * s, 57.2, -.8)], [4.1, 3.9], yami(), segs=10)
        f.tube([(19.6 * s, 59.4, -.8), (19.4 * s, 52, -2.0), (18.8 * s, 45, -3.6)], [4.5, 4.7, 3.9], suyaki(.56, 63 + s), segs=10)
        for y, r in ((55.5, 4.9), (51.5, 5.0), (47.8, 4.5)):
            f.torus((19.5 * s - .1 * s * (58 - y) * .2, y, -.8 - (58 - y) * .2), r, .7, suyaki(.38, 65), segs=10, axis='y')
        f.tube([(18.8 * s, 45.6, -3.4), (18.4 * s, 41.5, -4.4), (18.0 * s, 37.6, -5.0)], [3.4, 4.2, 3.0], suyaki(.62, 67 + s, hibi=.6), segs=9)
    # 肩甲（左は欠ける）
    for s, q in ((1, 'r'), (-1, 'l')):
        b = m['arm_' + q] if s > 0 else m.bone('kake_2', 'arm_l', (-15, 76, 0))
        for i in range(3):
            y = 77.4 - 4.4 * i
            b.lathe([(1.2 if i == 0 else 5.6 + i * .6, y + 2.2), (6.3 + .7 * i, y - 1.0), (7.2 + .7 * i, y - 4.0)], suyaki(.60 - .05 * i, 71 + i, dan=(y - 3.0,)), center=((17.0 + .9 * i) * s, 0, -.2 * i), segs=12, two_sided=True)
    # 直刀: 腰の鞘と、手に抜いた身
    sy = m.bone('saya', 'hips', (-15.5, 48, 0), rot=(0, 0, 0))
    path = [(-15.8, 50, -9), (-18.4, 44, 4), (-21.0, 38, 17), (-23.4, 32.4, 29)]
    sy.tube(path, [2.3, 2.3, 2.2, 2.0], suyaki(.40, 81), segs=7, squash=1.5)
    for q in (.06, .5, .95):
        p = [np.interp(q * 3, range(4), [c[i] for c in path]) for i in range(3)]
        sy.torus(p, 2.9, .8, suyaki(.72, 82, hibi=0), segs=9, axis='z', squash=1.35)
    tk = m.bone('ken_koshi', 'saya', (-15.8, 50, -9))
    d = V(-15.8, 50, -9) - V(-18.4, 44, 4)
    d = d / np.linalg.norm(d)
    o = V(-15.8, 50, -9)
    tk.tube([o, o + d * 9], 1.5, suyaki(.62, 83), segs=7)
    tk.torus(o + d * 11.6, 2.5, .85, suyaki(.74, 84, hibi=0), segs=10, axis='x')
    ke = m.bone('ken', 'forearm_r', (18.2, 39.8, -4.6))
    # 手の中の柄。身は前(-Z)へ伸びる
    ke.tube([(18.2, 39.8, 1.4), (18.2, 39.8, -8.6)], 1.5, suyaki(.62, 83), segs=7)
    ke.torus((18.2, 39.8, 4.0), 2.6, .85, suyaki(.74, 84, hibi=0), segs=10, axis='x')
    ke.taper((15.9, 35.4, -10.4), (20.5, 44.2, -8.6), suyaki(.40, 85))
    for sx in (1, -1):
        w = [(3.4, -10.4), (3.5, -30), (3.4, -50), (0.4, -58)]
        g = np.array([[(18.2, 39.8 + a, z) for a, z in w], [(18.2 + sx * 1.25, 39.8 + a * .15, z if i < 3 else -57) for i, (a, z) in enumerate(w)], [(18.2, 39.8 - a, z if i < 3 else -54.5) for i, (a, z) in enumerate(w)]])
        nn = np.cross(g[1, 0] - g[0, 0], g[0, 1] - g[0, 0])
        ke.surface(g if nn[0] * sx < 0 else g[:, ::-1], suyaki(.66, 86, hake=0, hibi=1.2), two_sided=False, smooth=False, name='mi')
    # 欠け: 下に闇の穴、上に肌と同じ欠片が乗っている。体力が減ると欠片の骨を隠す
    for name, bone, prof, ang, y, size, seed, tall, mat in (
            ('kake_1', 'torso', KURA, 34, 56.5, 6.6, 5, .92, suyaki(.56, 31) + yoroi()), ('kake_3', 'head', KABU, -58, 103.4, 5.0, 8, .8, suyaki(.50, 51, dan=(97.9, 102.6))),
            ('kake_5', 'torso', KURA, -30, 68.0, 7.4, 12, 1.0, suyaki(.56, 31) + yoroi()), ('kake_4', 'kusazuri', KUSA, 62, 41.5, 5.4, 17, .9, suyaki(.54, 21, dan=(44.6, 39.6)))):
        b = m[bone]
        _kakera(b, prof, ang, y, size * .96, seed, .22, yami(), 'yami', tall=tall)
        k = m.bone(name, bone, (0, y, 0))
        _kakera(k, prof, ang, y, size, seed, .75, mat, name, thick=.75, tall=tall)
        r = _rad(prof, y) + .6
        m.locator('ana_' + name[-1], bone, (r * math.sin(math.radians(ang)), y, -r * math.cos(math.radians(ang))))
    m.locator('ana_2', 'arm_l', (-18, 74, 0))
    m.locator('kuchi', 'head', (0, 85, -10))
    m.locator('kao', 'head', (0, 90, -10))
    m.locator('te_r', 'forearm_r', (18, 38, -5))
    m.locator('te_l', 'forearm_l', (-18, 38, -5))
    m.locator('saki', 'ken', (18.2, 39.8, -58))
    m.locator('moto', 'ken', (18.2, 39.8, -10))
    m.locator('ashi_r', 'leg_r', (8.2, 0, -3))
    m.locator('ashi_l', 'leg_l', (-8.2, 0, -3))
    return m


def odori():
    """手のひらほどの踊る埴輪。筒の体に丸い目と口、片手を上げ、片手を腰へ回す。高さ 16px"""
    m = Model('jutsu/haniwa_odori', density=2, seed=77, max_size=256)
    root = m.bone('root', None, (0, 0, 0))
    b = m.bone('dou', 'root', (0, 0, 0))
    b.lathe([(2.9, 7.4), (3.3, 5), (3.5, 2.6), (4.1, 0)], suyaki(.55, 91, dan=(2.4,), hibi=.5), segs=12, caps=(False, yami()))
    h = m.bone('atama', 'dou', (0, 7.2, 0))
    prof = [(0, 14.8), (1.7, 14.4), (2.9, 12.8), (3.1, 10.4), (2.95, 7.6), (2.3, 5.6)]
    h.lathe(prof, suyaki(.62, 93, hake=.5, hibi=.4), segs=12)
    ana(h, prof, 1.2, 11.5, .62, 1.12, 0, .10), ana(h, prof, -1.2, 11.5, .62, 1.12, 0, .10), ana(h, prof, 0, 9.3, .60, 1.0, 0, .10)
    for s in (1, -1):
        h.tube([(2.9 * s, 11.6, 0), (3.7 * s, 10.6, 0), (3.6 * s, 9.2, 0)], [.6, .75, .55], suyaki(.42, 95), segs=6)
    h.taper((-.35, 10.0, -3.6), (.35, 11.5, -2.8), suyaki(.72, 96, hibi=0), top=(.7, .4))
    ar = m.bone('te_r', 'dou', (2.8, 6.2, 0))
    ar.tube([(2.6, 6.2, 0), (4.6, 6.8, -.2), (5.6, 8.6, -.3), (5.4, 10.8, -.3)], [1.0, .95, .85, .6], suyaki(.58, 97, hibi=.4), segs=7)
    al = m.bone('te_l', 'dou', (-2.8, 6.2, 0))
    al.tube([(-2.6, 6.2, 0), (-4.8, 6.0, -.2), (-5.4, 4.2, -.8), (-3.8, 2.9, -2.2)], [1.0, .95, .85, .6], suyaki(.58, 98, hibi=.4), segs=7)
    return m


def haniwa_clips():
    out = []

    def mv(name, n, loop='once', fade=(3, 6)):
        c = Moves('haniwa/' + name, n, loop, fade)
        out.append(c)
        return c
    # 立ち姿: ゆっくり息をして、ときどき首をかしげる
    c = mv('idle', 120, 'loop', (6, 6))
    c.wave('torso', (1.0, 0, 0), 3).wave('hips_pos', (0, .5, 0), 3, .1).wave('arm_r', (2, 0, 1.2), 3, .15, (3, 0, 5)).wave('arm_l', (2, 0, -1.2), 3, .15, (3, 0, -5)).wave('forearm_r', (2, 0, 0), 3, .25, (12, 0, 0)).wave('forearm_l', (2, 0, 0), 3, .25, (12, 0, 0))
    c.k(0, head=(0, 0, 0)).k(34, head=(0, 0, 0)).k(42, 'inout_sine', head=(-2, 8, 13)).k(70, head=(-2, 8, 13)).k(78, 'inout_sine', head=(0, -10, -3)).k(104, head=(0, -10, -3)).k(114, 'inout_sine', head=(0, 0, 0)).k(120, head=(0, 0, 0))
    # 歩み: 膝の無い脚で、体ごと左右へ揺れる
    c = mv('walk', 40, 'loop', (6, 6))
    c.cyc('leg_r', [(0, 25, 0, 0), (.25, 4, 0, 0), (.5, -23, 0, 0), (.75, 8, 0, 4)]).cyc('leg_l', [(0, 25, 0, 0), (.25, 4, 0, 0), (.5, -23, 0, 0), (.75, 8, 0, -4)], .5)
    c.cyc('hips', [(0, -3, -5, 0), (.22, -2, 0, -7), (.5, -3, 5, 0), (.72, -2, 0, 7)]).cyc('hips_pos', [(0, 0, -3.4, 0), (.08, 0, -4.2, 0), (.25, 1.6, 0, 0), (.5, 0, -3.4, 0), (.58, 0, -4.2, 0), (.75, -1.6, 0, 0)])
    c.cyc('torso', [(0, -3, 8, 0), (.25, -1, 0, 4), (.5, -3, -8, 0), (.75, -1, 0, -4)]).cyc('head', [(0, 5, -4, 0), (.08, 0, -3, 0), (.25, 3, 0, 5), (.5, 5, 4, 0), (.58, 0, 3, 0), (.75, 3, 0, -5)])
    c.cyc('arm_r', [(0, -20, 0, 6), (.5, 22, 0, 6)], .04).cyc('arm_l', [(0, 22, 0, -6), (.5, -20, 0, -6)], .04).cyc('forearm_r', [(0, 10, 0, 0), (.5, 34, 0, 0)], .08).cyc('forearm_l', [(0, 34, 0, 0), (.5, 10, 0, 0)], .08)
    # 起き上がる: 砂山から目だけのぞき(8〜22)、左右を見て、両手をついて一息に立つ(24〜38)、身震い(40〜52)
    c = mv('okiru', 66, 'once', (0, 8))
    c.k(0, root_pos=(0, -124, 0), hips=(0, 0, 0), head=(0, 0, 0)).k(6, root_pos=(0, -118, 0)).k(12, 'out_back', root_pos=(0, -66, 0)).k(21, root_pos=(0, -67, 0)).k(25, 'inout_sine', root_pos=(0, -78, 0)).k(34, 'out_cubic', root_pos=(0, 7, 0)).k(37.5, 'in_quad', root_pos=(0, 0, 0)).k(66, root_pos=(0, 0, 0))
    c.k(12, head=(0, 0, 0)).k(15, 'out_cubic', head=(4, 30, 6)).k(17.5, head=(4, 30, 6)).k(20, 'out_cubic', head=(4, -28, -8)).k(22.5, head=(4, -28, -8)).k(25, 'inout_sine', head=(-14, 0, 0)).k(32, 'out_cubic', head=(20, 0, 0)).k(37.5, head=(10, 0, 0)).k(39, 'out_quad', head=(-14, 0, 0))
    for i, t in enumerate((42, 44.5, 47, 49.5, 52)):
        q = (1, -1, .8, -.6, .3)[i]
        c.k(t, 'inout_sine', head=(-4, 20 * q, 5 * q), torso=(-2, -11 * q, 0))
    c.k(57, 'out_back', head=(0, 6, 15), torso=(0, 0, 0)).k(66, 'inout_sine', head=(0, 0, 0), torso=(0, 0, 0))
    c.s(0, arm=(160, 0, 14), forearm=(20, 0, 0)).s(24, arm=(160, 0, 14), forearm=(24, 0, 0)).s(28, 'inout_sine', arm=(120, 0, 44), forearm=(50, 0, 0)).s(34, 'out_cubic', arm=(24, 0, 52), forearm=(40, 0, 0)).s(38, 'in_quad', arm=(2, 0, 20), forearm=(16, 0, 0)).s(46, 'inout_sine', arm=(6, 0, 30), forearm=(26, 0, 0)).s(57, 'inout_sine', arm=(3, 0, 5), forearm=(12, 0, 0)).s(66, arm=(3, 0, 5), forearm=(12, 0, 0))
    c.k(25, hips=(0, 0, 0)).k(30, 'inout_sine', hips=(-10, 0, 0)).k(37.5, 'out_quad', hips=(-6, 0, 0), hips_pos=(0, 0, 0)).k(39, 'out_quad', hips=(-3, 0, 0), hips_pos=(0, -7, 0)).k(44, 'inout_sine', hips=(0, 0, 0), hips_pos=(0, 0, 0))
    c.s(34, leg=(0, 0, 0)).s(39, 'out_quad', leg=(8, 0, 9)).s(44, 'inout_sine', leg=(0, 0, 0))
    # 両腕の叩きつけ: 当たり 16
    c = mv('tataku', 40)
    c.k(0, torso=(0, 0, 0), head=(0, 0, 0), hips=(0, 0, 0), hips_pos=(0, 0, 0)).s(0, arm=(3, 0, 5), forearm=(12, 0, 0), leg=(0, 0, 0))
    c.s(9, 'out_cubic', arm=(168, 0, 8), forearm=(26, 0, 0), leg=(-4, 0, 3)).k(9, 'out_cubic', torso=(16, 0, 0), head=(12, 0, 0), hips=(6, 0, 0), hips_pos=(0, 2, 3))
    c.s(13, arm=(176, 0, 8), forearm=(34, 0, 0), leg=(-4, 0, 3)).k(13, torso=(19, 0, 0), head=(16, 0, 0), hips=(7, 0, 0), hips_pos=(0, 2.6, 3.4))
    c.s(16, 'in_cubic', arm=(56, 0, 2), forearm=(4, 0, 0), leg=(26, 0, 7)).k(16, 'in_cubic', torso=(-46, 0, 0), head=(26, 0, 0), hips=(-26, 0, 0), hips_pos=(0, -9, -6))
    c.s(18, 'out_quad', arm=(48, 0, 4), forearm=(8, 0, 0), leg=(29, 0, 8)).k(18, 'out_quad', torso=(-50, 0, 0), head=(20, 0, 0), hips=(-28, 0, 0), hips_pos=(0, -11, -6))
    c.s(26, arm=(50, 0, 4), forearm=(8, 0, 0), leg=(28, 0, 8)).k(26, torso=(-48, 0, 0), head=(30, 0, 8), hips=(-27, 0, 0), hips_pos=(0, -10, -6))
    c.s(40, 'inout_sine', arm=(3, 0, 5), forearm=(12, 0, 0), leg=(0, 0, 0)).k(40, 'inout_sine', torso=(0, 0, 0), head=(0, 0, 0), hips=(0, 0, 0), hips_pos=(0, 0, 0))
    # 低い声: 胸いっぱいに吸って、筒の体を鳴らす。当たり 18
    c = mv('koe', 44)
    c.k(0, torso=(0, 0, 0), head=(0, 0, 0), torso_scl=(1, 1, 1), hips_pos=(0, 0, 0)).s(0, arm=(3, 0, 5), forearm=(12, 0, 0))
    c.k(13, 'inout_sine', torso=(13, 0, 0), head=(20, 0, 0), torso_scl=(1.08, 1.02, 1.08), hips_pos=(0, 1.5, 2)).s(13, 'inout_sine', arm=(-14, 0, 26), forearm=(34, 0, 0))
    c.k(18, 'in_cubic', torso=(-15, 0, 0), head=(-1, 0, 0), torso_scl=(.95, .99, .95), hips_pos=(0, -4, -3)).s(18, 'in_cubic', arm=(-26, 0, 38), forearm=(10, 0, 0))
    for i in range(7):
        q = 1 if i % 2 else -1
        c.k(19.5 + 1.6 * i, torso=(-15, 0, 1.2 * q * (1 - i / 9)), head=(0, 2.6 * q * (1 - i / 9), 0), torso_scl=(.97 + .02 * q, 1, .97 + .02 * q), hips_pos=(0, -4, -3))
    c.s(31, arm=(-24, 0, 34), forearm=(10, 0, 0)).k(44, 'inout_sine', torso=(0, 0, 0), head=(0, 0, 0), torso_scl=(1, 1, 1), hips_pos=(0, 0, 0)).s(44, 'inout_sine', arm=(3, 0, 5), forearm=(12, 0, 0))
    # 直刀の一薙ぎ: 抜く(8〜12)、溜める(18)、薙ぐ。当たり 21
    c = mv('nagu', 54)
    c.k(0, ken=(-101.8, 55.5, 25.3)).k(54, ken=(-101.8, 55.5, 25.3))
    c.k(0, torso=(0, 0, 0), head=(0, 0, 0), hips=(0, 0, 0), hips_pos=(0, 0, 0), arm_r=(3, 0, 5), forearm_r=(12, 0, 0), arm_l=(3, 0, -5), forearm_l=(12, 0, 0)).s(0, leg=(0, 0, 0))
    c.k(8, 'inout_sine', torso=(-6, 34, 0), head=(-8, -10, 0), arm_r=(42, 46, -12), forearm_r=(52, 0, 0), arm_l=(-12, 0, -14))
    c.k(12, 'out_cubic', torso=(2, 10, 0), head=(4, 0, 0), arm_r=(74, 0, 30), forearm_r=(28, 0, 0), arm_l=(8, 0, -26))
    c.k(18, 'out_cubic', torso=(4, -50, 0), head=(0, 44, 0), hips=(0, -16, 0), hips_pos=(0, -3, 2), arm_r=(62, -34, 58), forearm_r=(26, 0, 0), arm_l=(38, 0, -30), forearm_l=(30, 0, 0)).s(18, leg=(4, 0, 6))
    c.k(21, 'in_quad', torso=(-10, 26, 0), head=(-2, -22, 0), hips=(-4, 12, 0), hips_pos=(0, -7, -5), arm_r=(70, 14, 22), forearm_r=(6, 0, 0), arm_l=(-10, 0, -44), forearm_l=(24, 0, 0)).s(21, leg=(10, 0, 9))
    c.k(25, 'out_cubic', torso=(-6, 62, 0), head=(-2, -46, 0), hips=(-4, 26, 0), hips_pos=(0, -6, -5), arm_r=(64, 56, 0), forearm_r=(10, 0, 0), arm_l=(-22, 0, -40)).s(25, leg=(8, 0, 9))
    c.k(34, torso=(-5, 65, 0), head=(-2, -40, 6), hips=(-4, 27, 0), hips_pos=(0, -5.6, -5), arm_r=(62, 58, 0), forearm_r=(12, 0, 0), arm_l=(-20, 0, -38)).s(34, leg=(8, 0, 9))
    c.k(45, 'inout_sine', torso=(-4, 30, 0), head=(-8, -10, 0), hips=(0, 0, 0), hips_pos=(0, 0, 0), arm_r=(42, 46, -12), forearm_r=(52, 0, 0), arm_l=(-8, 0, -12)).s(45, leg=(0, 0, 0))
    c.k(54, 'inout_sine', torso=(0, 0, 0), head=(0, 0, 0), arm_r=(3, 0, 5), forearm_r=(12, 0, 0), arm_l=(3, 0, -5), forearm_l=(12, 0, 0))
    # 崩れる: ぴたりと止まって首をかしげ、下から順に砂へ沈む
    c = mv('death', 34, 'hold', (3, 0))
    c.k(0, root_pos=(0, 0, 0), head=(0, 0, 0), torso=(0, 0, 0), hips=(0, 0, 0), torso_pos=(0, 0, 0), head_pos=(0, 0, 0)).s(0, arm=(3, 0, 5), forearm=(12, 0, 0), leg=(0, 0, 0))
    c.k(6, 'out_back', head=(-6, 0, 18), torso=(-4, 0, 0)).k(12, head=(-6, 0, 18), root_pos=(0, 0, 0), torso=(-4, 0, 0), hips=(0, 0, 0)).s(12, arm=(3, 0, 5))
    c.k(22, 'in_quad', root_pos=(0, -52, 0), hips=(6, 0, 7), torso=(8, 0, -8)).k(30, 'in_quad', root_pos=(0, -108, 0), hips=(10, 0, 10), torso=(12, 0, -14)).k(34, root_pos=(0, -122, 0))
    c.s(20, 'inout_sine', arm=(30, 0, 60)).s(30, arm=(60, 0, 90)).k(24, head=(-4, 6, 22), head_pos=(0, 0, 0)).k(32, 'in_quad', head=(-20, 10, 34), head_pos=(0, -10, 0))
    # 踊り
    c = Moves('haniwa_odori/odoru', 40, 'loop', (2, 2))
    c.cyc('dou', [(0, 0, 0, 9), (.25, 0, 18, 0), (.5, 0, 0, -9), (.75, 0, -18, 0)]).cyc('dou_pos', [(0, 1.0, 0, 0), (.125, .6, 1.5, 0), (.25, 0, 0, 0), (.375, -.6, 1.5, 0), (.5, -1.0, 0, 0), (.625, -.6, 1.5, 0), (.75, 0, 0, 0), (.875, .6, 1.5, 0)])
    c.cyc('atama', [(0, 0, 0, -10), (.5, 0, 0, 10)], .05)
    c.k(0, te_r=(0, 0, 0), te_l=(0, 0, 0)).k(16, te_r=(0, 0, 16), te_l=(0, 0, 12)).k(20, 'inout_sine', te_r=(0, 0, -96), te_l=(0, 0, -104)).k(36, te_r=(0, 0, -112), te_l=(0, 0, -92)).k(40, 'inout_sine', te_r=(0, 0, 0), te_l=(0, 0, 0))
    out.append(c)
    return out


SOU = [0, 0x120E0C, .5, 0x9A8468, 1, 0xFFF8E4]
KURO = [0, 0x07070C, .25, 0x1C1E28, .5, 0x4A5060, .75, 0xB8C2D0, 1, 0xFFFFFF]
BEASTS = {'shishi': (shishi, shishi_clips, None, SOU), 'sunadokei': (sunadokei, lambda: [], None, SOU),
          'kurogane': (kurogane, kurogane_clips, None, KURO), 'kurogane_tsuka': (kurogane_tsuka, lambda: [], None, SOU),
          'haniwa': (haniwa, lambda: haniwa_clips()[:-1], None, SOU), 'haniwa_odori': (odori, lambda: haniwa_clips()[-1:], None, SOU)}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
