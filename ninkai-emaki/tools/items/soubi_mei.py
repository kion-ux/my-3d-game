"""銘のある得物五振り: 燠火(火・刀) 忘れ潮(水・小太刀) 野分(風・長巻) 雪起こし(雷・忍刀) 山眠(土・大太刀)。
刃・柄・鍔・鞘の組み方は buki_models の物を使い、姿と肌だけを一振りずつ変える。
python3 tools/items/soubi_mei.py [名前…] [--view 絵.png]"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))
import buki_models as B  # noqa: E402
from buki_models import *  # noqa: E402,F403
from buki_models import HIP_L, KODA_WAIST, KUROGANE, NIN_BACK, OO_BACK, P_, V, Yaiba, _C, _S  # noqa: E402
from nk.model import Model  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import fbm, layer, ramp  # noqa: E402

NAMES = ('okibi', 'wasurejio', 'nowaki', 'yukiokoshi', 'yamanemuri')
DO = (0x3A1A10, 0x9A4A26, 0xF0A868)              # 素銅
GIN = (0x4A5260, 0xA8B4C2, 0xFFFFFF)             # 銀
SEIDOU = (0x1C2E28, 0x4C7464, 0xBEE0C8)          # 青銅


def lit(c, r, m, k):
    """光る所。k=0..1 の強さが色と量になる"""
    k = np.clip(k, 0, 1)
    c.glow[m] = ramp(r)(k)[m]
    c.ga[m] = np.maximum(c.ga, k)[m]


class Mei(Yaiba):
    """肌に描き足しのある刃。hada(c, s, r, e, bw, ha, tip) を地の上へ重ねる"""
    hada = None
    steps = ()

    @property
    def mat(self):
        base, y = Yaiba.mat.fget(self), self

        @layer
        def f(c):
            s = y.z0 - c.P[..., 2]
            w, bw = np.maximum(y.width(s), .02), y.body(s)
            v = y.mune(s) - c.P[..., 1]
            tip = s > y.L - y.kis
            e = (w - v) / bw
            y.hada(c, s, v / bw, e, bw, e < y.hamon(s) * np.where(tip, .85, 1.0), tip)
        return base + f() if y.hada else base


def crack(c, k, seed, w=.05):
    """炭の割れ目: 雑音の谷を細く拾う"""
    n = c.n3(k, seed, 2)
    return np.abs(n - .5) < w


# ================================================================ 燠火: 焼け残った炭の肌の刀
def _okibi(c, s, r, e, bw, ha, tip):
    ji = ~ha
    c.fill((0x0A0709, 0x241A1C, 0x6E5C58), ji, None)
    c.tone[ji] = np.clip(.42 + (c.n3(1.9, 4, 2) - .5) * .9 + (1 - r) * .12, .08, .8)[ji]
    line = np.abs(e - OKIBI.hamon(s))
    hot = np.clip(1 - line * bw / .34, 0, 1)
    ember = np.clip(.55 + .75 * (c.n3(.55, 11, 2) - .4) * 2, .15, 1)
    lit(c, (0x7A1606, 0xF0560E, 0xFFD87A), (hot > .05) & ji, hot * ember)
    k = crack(c, 1.25, 23, .045) & ji & (e < .74) & (s > .6)
    lit(c, (0x5A1006, 0xE24A0C, 0xFFB650), k, np.clip(1.15 - e, .25, 1) * ember)
    c.fill((0x6A3A34, 0xD8B4A4, 0xFFF6EC), ha, None)
    c.tone[ha] = np.clip(.62 + .5 * (1 - e / .4), 0, 1)[ha]


OKIBI = Mei(17.4, 1.62, 1.12, .48, 1.7, z0=-1.45, kis=2.7, wave='choji', seed=9)
OKIBI.hada = _okibi
EBI_ITO = ito_mat((0x1C0A08, 0x5A2016, 0xC07050), .48)


def okibi_tsuka(m, b):
    tsuka(b, -.55, 6.9, .58, .76, EBI_ITO, turns=4.3, wid=.86, core=samegawa(.30))
    fuchi(b, -1.0, .72, .96, .55, steel(DO, tone=.42))
    kashira(b, 6.9, .70, .94, .62, steel(DO, tone=.42))

    @layer
    def sumi(c):
        """菊炭の切り口: 中から放つ割れ目が熾きている"""
        x, y = c.P[..., 0], c.P[..., 1]
        a, q = np.arctan2(y, x), np.hypot(x, y)
        c.base((0x0C090B, 0x2A2224, 0x7C6E6A), .48)
        c.tone += (c.n3(2.4, 3, 2) - .5) * .5 - .16 * ((q * 2.6) % 1 < .16)
        t = (a / (2 * math.pi) * 11 + .32 * (c.n3(.9, 8) - .5) * 2 + .06 * q) % 1
        d = np.abs(t - .5) * q * 2 * math.pi / 11
        m = (d < .055 + .05 * (q - .9)) & (q > .9)
        lit(c, (0x6A1406, 0xF2600E, 0xFFDC84), m, np.clip(1.25 - .38 * (q - .9), .2, 1))
    R = lambda a: 1.96 + .10 * _S(a * 3 + .6) + .05 * _S(a * 7)
    tsuba(b, -1.2, R, .42, lambda x, y: np.zeros_like(x, bool), mat=sumi(), rim=steel((0x0C090B, 0x2C2224, 0x80706C), tone=.44), inner=(.72, .98))
    for s in (1, -1):                                        # 目貫: 火箸の先で拾った燠ひとつ
        b.lathe([(.01, .20), (.20, .12), (.25, 0)], glow((0xFF7A1E), None, .85), center=(s * .62, 0, 3.0), axis='x', segs=7, density=8, two_sided=True, rot=(0, 0, 0 if s > 0 else 180), pivot=(s * .62, 0, 3.0), name='oki')


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9))
def okibi():
    m = Model('item/okibi', 6, seed=61, max_size=1024)
    b = m.bone('root')
    okibi_tsuka(m, b)
    habaki(b, OKIBI, -1.4, 1.05, steel(DO, tone=.54))
    OKIBI.add(b, 20)
    m.locator('tip', 'root', OKIBI.at(OKIBI.L - .1, .3))
    return m


@layer
def yakesugi(c):
    """焼杉の鞘: 亀甲に割れた炭。鯉口のそばだけ、割れ目がまだ赤い"""
    c.base((0x0B090B, 0x2A2426, 0x8A7E7C), .46)
    z = -c.P[..., 2]
    q = np.stack([c.P[..., 0] * 1.3, c.P[..., 1] * 1.3, z * .62], -1)
    n = fbm(q, 1.0, 77, 2)
    c.tone += (n - .5) * .9 + .10 * _S(z * 3.1 + n * 9)
    m = np.abs(n - .5) < .035
    c.tone[m] -= .30
    lit(c, (0x5A1006, 0xE24A0C, 0xFFB650), m & (z < 8.5), np.clip(1.0 - (z - 1.2) / 7.2, 0, 1) * .9)
    c.edge = .5


def okibi_saya(m, b):
    pad = (.38, .32)
    at = saya(b, OKIBI, yakesugi(), pad=pad, koi=steel(DO, tone=.46), kojiri=steel(DO, tone=.46), extra=.9)
    sageo(m, b, 'e', at, OKIBI, pad, (0x2A0C08, 0x8A3418, 0xE88850), 1.6, side=1, wraps=3, tail=3)


wear('okibi_saya', *HIP_L, 61)(okibi_saya)


@wear('okibi_osame', *HIP_L, 61)
def _ok(m, b):
    okibi_saya(m, b)
    okibi_tsuka(m, b)


# ================================================================ 忘れ潮: 波を閉じ込めた小太刀
def _shio(c, s, r, e, bw, ha, tip):
    ji = ~ha
    c.fill((0x0E2C3E, 0x3E88A0, 0xD4F6F6), ji, None)
    c.tone[ji] = np.clip(.36 + .22 * _S(s * 1.7 + r * 5.0 + 1.2 * _S(s * .8)) + (c.n3(1.2, 6) - .5) * .25, .05, .9)[ji]
    c.fill((0x7AB6C4, 0xD8F4F4, 0xFFFFFF), ha, None)
    # 刃文が波頭になり、しぶきの粒が地へ飛ぶ
    d = (e - SHIO.hamon(s)) * bw
    crest = np.clip(1 - np.abs(d) / .13, 0, 1)
    lit(c, (0x1E6C8E, 0x76DCEA, 0xF2FFFF), crest > .1, crest * .85)
    n = c.n3(3.4, 31)
    lit(c, (0x1E6C8E, 0x76DCEA, 0xF2FFFF), (n > .83) & (d > .1) & (d < .55), .7 * (1 - d / .6))


SHIO = Mei(12.0, 1.50, 1.08, .46, 1.35, z0=-1.45, kis=2.3, wave='toran', seed=4, power=1.5)
SHIO.hada = _shio
ASAGI_ITO = ito_mat((0x12343C, 0x3C8C94, 0xC2ECE6), .52)
KAI = (0x8C6A5E, 0xF0DCC8, 0xFFFFFF)


def shio_tsuka(m, b, hang=True):
    tsuka(b, -.55, 5.9, .57, .75, ASAGI_ITO, turns=3.7, wid=.86, core=samegawa(.66))
    fuchi(b, -1.0, .71, .95, .55, steel(GIN, tone=.46))
    # 柄頭: 巻貝
    pr = [(.62, .86, 5.85), (.76, .98, 6.05), (.74, .92, 6.4), (.66, .80, 6.55), (.64, .78, 6.62), (.54, .64, 6.9), (.44, .50, 7.0), (.42, .48, 7.07), (.30, .34, 7.32), (.18, .20, 7.42), (.02, .02, 7.75)]

    @layer
    def makigai(c):
        c.base(KAI, .56)
        a = np.arctan2(c.P[..., 1], c.P[..., 0]) / (2 * math.pi)
        c.tone += .22 * _S((c.P[..., 2] * 2.4 + a) * 2 * math.pi) + (c.n3(2, 5) - .5) * .2
        c.fill((0x6A3A30, 0xC88470, 0xF6CDB8), ((c.P[..., 2] * 2.4 + a) % 1) < .22, None)
    oval(b, pr, makigai(), segs=12, name='kai', density=8)

    @layer
    def nami(c):
        x, y = c.P[..., 0], c.P[..., 1]
        c.base(GIN, .50)
        q, a = np.hypot(x, y), np.arctan2(y, x)
        w = (q * 2.1 + .55 * _S(a * 2 + .4) - a / math.pi) % 1
        c.tone += .30 * _S(w * 2 * math.pi)
        c.fill((0x0E2C3E, 0x2E7490, 0x9ADCE4), w < .30, .5)
        lit(c, (0x1E6C8E, 0x76DCEA, 0xF2FFFF), np.abs(w - .32) < .05, np.full_like(q, .55))
    # 鍔: 二つの波が互いを追う（巴の片割れのように左右で高さが違う）
    R = lambda a: 1.62 + .34 * abs(_S(a + .35)) ** 1.6 + .20 * _S(a * 2 + .9)
    tsuba(b, -1.2, R, .30, lambda x, y: np.zeros_like(x, bool), mat=nami(), rim=steel(GIN, tone=.60), inner=(.72, .98))
    for sx, a0 in ((1, .5), (-1, .5 + math.pi)):              # 波頭が鍔から起き上がって巻く
        p = V(_C(a0) * 1.55, _S(a0) * 1.65, -1.2)
        o = norm(V(_C(a0), _S(a0), 0))
        t = V(-o[1], o[0], 0)
        b.tube([p, p + o * .55 + V(0, 0, -.35), p + o * .80 + t * .5 + V(0, 0, -.55), p + o * .45 + t * .85 + V(0, 0, -.5)], [.26, .22, .16, .05], steel(GIN, tone=.62), segs=6, n=8, density=8, name='namigashira')
    for s in (1, -1):
        menuki(b, 2.2 if s > 0 else 3.3, s, steel(GIN, tone=.7), rx=.55, kind='tama')
    if hang:                                                  # 珊瑚の玉ふたつ
        prev, p = 'root' if 'root' in m.bones else 'e', V(0, -.7, 6.2)
        for i in range(3):
            q = p + V(0, -1.05, .25)
            h = m.bone(f'sango{i}', prev, p, dyn=dict(stiff=.10, damp=.86, grav=.8, drag=.7, limit=[80, 50, 80]))
            h.tube([p, q], [.09, .09], rope('ai', .4, .5), segs=4, n=2, density=6, name='himo')
            if i:
                r = .34 if i == 1 else .26
                h.lathe([(.02, r), (r * .75, r * .66), (r, 0), (r * .75, -r * .66), (.02, -r)], lacquer((0x7A1C18, 0xDC5A48, 0xFFC4B0), tone=.55), center=q, segs=9, density=8, name='sango')
            prev, p = h.name, q


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .95))
def wasurejio():
    m = Model('item/wasurejio', 6, seed=62, max_size=1024)
    b = m.bone('root')
    shio_tsuka(m, b)
    habaki(b, SHIO, -1.4, 1.0, steel(GIN, tone=.56))
    SHIO.add(b, 16)
    m.locator('tip', 'root', SHIO.at(SHIO.L - .1, .3))
    return m


@layer
def shio_nuri(c):
    """藍から白へぼかした漆に、引き潮の砂の筋。青貝の粒"""
    z = -c.P[..., 2]
    lacquer((0x0A1C34, 0x1E5478, 0x8CD0E0), tone=.42, at=.3)(c)
    k = np.clip((z - 5.5) / 7.0, 0, 1)
    w = z + .5 * _S(np.where(np.abs(c.P[..., 0]) > .2, c.P[..., 1], c.P[..., 0]) * 2.6 + z * .5)
    m = ((w / 1.15) % 1 < .10 + .42 * k) & (z > 4.6)
    c.fill((0x9AB8B8, 0xE4F0EA, 0xFFFFFF), m, None)
    n = c.n3(5.0, 40)
    c.fill((0x3A8CA0, 0x9AF0E8, 0xFFFFFF), n > .84, .66)


def shio_saya(m, b):
    pad = (.36, .30)
    at = saya(b, SHIO, shio_nuri(), pad=pad, koi=steel(GIN, tone=.52), kojiri=steel(GIN, tone=.52), extra=.8)
    sageo(m, b, 'e', at, SHIO, pad, 'asagi' if 'asagi' in PALETTE else 'ai', 1.4, side=1, wraps=3, tail=2)


wear('wasurejio_saya', *KODA_WAIST, 62)(shio_saya)


@wear('wasurejio_osame', *KODA_WAIST, 62)
def _sh(m, b):
    shio_saya(m, b)
    shio_tsuka(m, b, hang=False)


# ================================================================ 野分: 風穴の開いた長巻
def _nowaki(c, s, r, e, bw, ha, tip):
    ji = ~ha
    c.fill((0x26443A, 0x7EAA96, 0xF2FFF6), ji, None)
    c.tone[ji] = np.clip(.44 + .26 * _S(s * 2.2 - r * 7 + 1.6 * _S(s * .6)) + (c.n3(1.3, 9) - .5) * .2, .05, .92)[ji]
    c.fill((0x9EC4B2, 0xE8F8EE, 0xFFFFFF), ha, None)
    # 風穴: 流れる形の透かし三つ
    for s0, l in ((2.0, 3.2), (6.0, 3.0), (9.8, 2.2)):
        q = (s - s0) / l
        mid = .30 + .10 * q
        half = .13 * np.clip(np.sin(np.clip(q, 0, 1) * math.pi) ** .7, 0, 1) * (1 - .35 * q)
        d = np.abs(r - mid)
        hole = (q > 0) & (q < 1) & (d < half)
        rim_ = (q > -.04) & (q < 1.04) & (d < half + .055) & ~hole
        lit(c, (0x2E7A62, 0xA6EED0, 0xFFFFFF), rim_, np.full_like(s, .6))
        c.a[hole] = 0


NOWAKI = Mei(15.2, 1.95, 2.25, .50, 4.4, z0=-15.4, kis=4.6, wave='notare', seed=6, shinogi=.34, power=2.2, swell=.35)
NOWAKI.hada = _nowaki
YANAGI = (0x1E3A30, 0x5E9A80, 0xD6F4E2)


def nowaki_shaft(m, b):
    # 長い柄: 白木を薄緑の絹で二か所巻く
    oval(b, [(.60, .74, -14.4), (.68, .84, -10), (.70, .88, 0), (.68, .84, 10), (.60, .74, 16.4)], wood((0x6A5236, 0xD0B484, 0xFFF4D6), tone=.52), segs=12, density=5, name='tsuka')
    for z0, z1 in ((-13.6, -8.2), (-3.2, 5.6)):
        tsuka(b, z0, z1, .72, .90, ito_mat((0x16302A, 0x4C8A72, 0xC6EEDA), .50), turns=(z1 - z0) / 1.75, wid=.94, core=samegawa(.46), waist=.02)
        for z in (z0 - .1, z1 + .1):
            oval(b, [(.70, .88, z - .28), (.86, 1.04, z - .16), (.88, 1.06, z), (.86, 1.04, z + .16), (.70, .88, z + .28)], steel(GIN, tone=.52), segs=12, name='wa')
    oval(b, [(.62, .78, 15.8), (.82, .98, 16.0), (.78, .92, 17.0), (.50, .56, 18.2), (.01, .01, 19.2)], steel(SEIDOU, tone=.50), segs=12, name='ishi')

    @layer
    def uzu(c):
        x, y = c.P[..., 0], c.P[..., 1]
        q, a = np.hypot(x, y), np.arctan2(y, x)
        c.base(SEIDOU, .5)
        c.tone += (c.n3(1.8, 3, 2) - .5) * .35
        w = (a / (2 * math.pi) * 5 + q * .95) % 1
        c.a[(w > .30) & (w < .30 + .42 * np.clip((q - .95) / .4, 0, 1)) & (q > 1.0) & (q < 1.72)] = 0
        lit(c, (0x2E7A62, 0xA6EED0, 0xFFFFFF), np.abs(w - .27) < .05, np.where(q > 1.0, .5, 0))
    tsuba(b, -14.7, lambda a: 1.98 + .10 * np.abs(_S(a * 2.5 + .4)), .30, lambda x, y: np.zeros_like(x, bool), mat=uzu(), rim=steel(SEIDOU, tone=.58), inner=(.76, .94))


def fukinagashi(m, base, p0, back=1.0, n=5):
    """吹き流し: 裂けた薄絹が二すじ、羽根が三枚"""
    @layer
    def kinu(c, k=0):
        c.base((0x3E7A66, 0xA8DCC4, 0xFFFFFF) if k == 0 else (0x8EA89C, 0xEAF6EE, 0xFFFFFF), .58)
        c.tone += .12 * _S(c.V * 7 + c.U * 3) + (c.n3(3, 5) - .5) * .12
        c.a[np.abs(c.U - .5) > .5 - .10 * (c.n3(1.6, 8 + k) > .55)] = 0
    for t, (sx, k) in enumerate(((.62, 0), (-.62, 1))):
        prev, p = base, V(p0) + V(sx, -.35, 0)
        for i in range(n - t):
            l = 1.75
            q = p + V(sx * .06, -.12 * (i + 1), l * back)
            h = m.bone(f'{base}_naga{t}{i}', prev, p, dyn=dict(stiff=.05, damp=.90, grav=.42, drag=1.35, limit=[75, 60, 40]))
            w0, w1 = .62 - .05 * i, .62 - .05 * (i + 1)
            u = V(0, 1, 0)
            h.surface(np.array([[p - u * w0, p + u * w0], [(p + q) / 2 - u * (w0 + w1) / 2 + V(.05 * (-1) ** i, 0, 0), (p + q) / 2 + u * (w0 + w1) / 2 + V(.05 * (-1) ** i, 0, 0)], [q - u * w1, q + u * w1]], float), kinu(k=k), density=6, two_sided=True, name='kinu')
            prev, p = h.name, q
    for i, (a, l) in enumerate(((-2.2, 3.0), (-1.57, 3.7), (-.9, 2.9))):
        d = V(_C(a), _S(a), 0)
        p = V(p0) + d * .8
        h = m.bone(f'{base}_hane{i}', base, p, dyn=dict(stiff=.22, damp=.80, grav=.3, drag=1.0, limit=[50, 50, 20]))

        @layer
        def hane(c):
            c.base((0x6A7A70, 0xE6ECE4, 0xFFFFFF), .60)
            c.tone += .20 * _S(c.V * 40 + np.abs(c.U - .5) * 18) * .5
            c.fill((0x1A2A26, 0x3A5850, 0x7A9C90), c.V > .74, None)
            c.fill((0x4A4034, 0x9A8A70, 0xE8DCC0), np.abs(c.U - .5) < .05, .5)
        h.petal(p, p + d * .9 + V(0, 0, l * back), 1.0, hane(), normal=tuple(d), curl=.35, cup=.12, n=5, density=8, name='hane')


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .82), fixed=P_(0, 0, 0, 0, 90, 45, 1.3, True))
def nowaki():
    m = Model('item/nowaki', 6, seed=63, max_size=1024)
    b = m.bone('root')
    nowaki_shaft(m, b)
    habaki(b, NOWAKI, -14.9, 1.4, steel(SEIDOU, tone=.6))
    NOWAKI.add(b, 20)
    fukinagashi(m, 'root', (0, 0, -14.0))
    m.locator('tip', 'root', NOWAKI.at(NOWAKI.L - .1, .3))
    m.locator('ishi', 'root', (0, 0, 19.0))
    return m


NOWAKI_BACK = (*B.CHEST, (1.6, 13.4, 3.8), (-.46, .88, .03), (.88, .46, 0))


@wear('nowaki_osame', *NOWAKI_BACK, 63, size=1024)
def _no(m, b):
    nowaki_shaft(m, b)
    saya(b, NOWAKI, lacquer((0x10241E, 0x2E5A4A, 0x9ED0B8), tone=.42), z0=-15.3, pad=(.36, .30), koi=steel(GIN, tone=.5), kojiri=steel(GIN, tone=.5), extra=.6, n=11)
    fukinagashi(m, 'e', (0, 0, -14.0), n=4)


# ================================================================ 雪起こし: 稲妻の棟を持つ直刀
class Inazuma(Mei):
    """棟が三度、段になって欠ける。切っ先へ向かうほど細く鋭い"""
    CUT = ((4.4, .30), (8.0, .30), (11.2, .26))

    def notch(self, s):
        s = np.asarray(s, float)
        d = np.zeros_like(s)
        for a, h in self.CUT:
            d = d + h * np.clip((s - a) / .30, 0, 1) - h * .62 * np.clip((s - a - .30) / 3.0, 0, 1)
        return d

    def mune(self, s):
        return super().mune(s) + .18 - self.notch(s)

    def body(self, s):
        return super().body(s) + .18 - self.notch(s)


def _yuki(c, s, r, e, bw, ha, tip):
    ji = ~ha
    c.fill((0x1A1A3C, 0x54568E, 0xD8DCFF), ji, None)
    c.tone[ji] = np.clip(.38 + (c.n3(1.0, 14, 2) - .5) * .5 + .16 * (r < .2), .05, .9)[ji]
    c.fill((0xA8B0D8, 0xEAEEFF, 0xFFFFFF), ha, None)
    # 折れ線の刃文が、青白く光る
    z = np.abs(((s / 1.45) % 1) - .5) * 2
    z = np.where((s / 1.45) % 2 < 1, z, 1 - z)
    d = np.abs(e - (.24 + .30 * z)) * bw
    k = np.clip(1 - d / .15, 0, 1) * (s < YUKI.L - .8)
    lit(c, (0x4A3AC0, 0xB8ACFF, 0xFFFFF0), k > .08, k)
    d2 = np.abs(e - (.52 + .24 * (1 - z))) * bw
    k2 = np.clip(1 - d2 / .07, 0, 1) * ((s * .37) % 1 < .5) * (s < YUKI.L - 2)
    lit(c, (0x3A2A90, 0x8E7CF0, 0xF6E48A), k2 > .1, k2 * .7)


YUKI = Inazuma(14.6, 1.44, 1.02, .46, .10, z0=-1.45, kis=2.6, wave='suguha', seed=3)
YUKI.hada = _yuki
SHIRO_ITO = ito_mat((0x5A5E80, 0xCED4EA, 0xFFFFFF), .54)


def yuki_tsuka(m, b, hang=True):
    tsuka(b, -.55, 6.5, .58, .78, SHIRO_ITO, turns=4, wid=.86, core=samegawa(.22))
    fuchi(b, -1.0, .72, .98, .55, steel((0x1C1C34, 0x4A4C78, 0xC0C4F0), tone=.48))
    kashira(b, 6.5, .70, .96, .62, steel((0x1C1C34, 0x4A4C78, 0xC0C4F0), tone=.48))
    b.torus((0, 0, 7.25), .30, .10, steel(GIN, tone=.6), axis='x', segs=8, ring=4, density=6)

    @layer
    def raimon(c):
        """雷文: 四隅の角ばった渦"""
        x, y = c.P[..., 0], c.P[..., 1]
        c.base((0x14142A, 0x3A3C64, 0xA8ACE0), .48)
        c.tone += (c.n3(1.6, 2, 2) - .5) * .3
        u, v = np.abs(x) - 1.30, np.abs(y) - 1.30
        k = np.maximum(np.abs(u), np.abs(v))
        g = (np.abs(k - .52) < .075) | (np.abs(k - .20) < .075) & ~((u > 0) & (np.abs(v) < .1)) | (np.abs(v) < .06) & (u > .2) & (u < .52)
        lit(c, (0x4A3AC0, 0xB8ACFF, 0xFFFFF0), g, np.full_like(x, .7))
        c.a[(np.abs(x) < .20) & (np.abs(np.abs(y) - 1.45) < .26) | (np.abs(y) < .20) & (np.abs(np.abs(x) - 1.45) < .26)] = 0
    tsuba(b, -1.2, sq(9, 2.02), .32, lambda x, y: np.zeros_like(x, bool), mat=raimon(), rim=steel(GIN, tone=.56), inner=(.74, 1.02))
    for s in (1, -1):
        menuki(b, 2.4 if s > 0 else 3.6, s, steel(GIN, tone=.75), rx=.56)
    if hang:                                                  # 紙垂: 稲妻形に折った白紙
        prev, p = 'root' if 'root' in m.bones else 'e', V(0, -.25, 7.25)

        @layer
        def kami(c):
            c.base((0xA8ACC4, 0xF2F4FF, 0xFFFFFF), .66)
            c.tone += .10 * (c.V - .5) + (c.n3(2, 4) - .5) * .08
        for i in range(3):
            o = .34 * (1 if i % 2 else -1)
            q = p + V(0, -1.05, 0)
            h = m.bone(f'shide{i}', prev, p, dyn=dict(stiff=.10, damp=.87, grav=.55, drag=1.1, limit=[75, 60, 60]))
            z = V(0, 0, 1)
            h.surface(np.array([[p + z * (o - .42), p + z * (o + .42)], [q + z * (o - .42), q + z * (o + .42)]], float), kami(), density=6, two_sided=True, name='shide')
            prev, p = h.name, q


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9))
def yukiokoshi():
    m = Model('item/yukiokoshi', 6, seed=64, max_size=1024)
    b = m.bone('root')
    yuki_tsuka(m, b)
    habaki(b, YUKI, -1.4, 1.0, steel(GIN, tone=.58))
    YUKI.add(b, 44)
    m.locator('tip', 'root', YUKI.at(YUKI.L - .1, .3))
    return m


@layer
def yuki_nuri(c):
    """夜の紺漆に、背の側だけ雪が積もる"""
    lacquer((0x0C0C22, 0x262A52, 0x8A90C8), tone=.42, at=.3)(c)
    k = c.P[..., 1] - (YUKI.mune(np.clip(-c.P[..., 2] - 1.2, 0, YUKI.L)) - .30 + (c.n3(1.1, 5, 2) - .5) * 1.1)
    c.fill((0x9AA4CC, 0xEEF2FF, 0xFFFFFF), k > 0, None)
    c.tone[k > 0] = np.clip(.5 + k * .5, 0, 1)[k > 0]
    c.fill((0x9AA4CC, 0xEEF2FF, 0xFFFFFF), c.n3(3.6, 21) > .86, .7)


def yuki_saya(m, b):
    pad = (.42, .36)
    at = saya(b, YUKI, yuki_nuri(), pad=pad, koi=steel(GIN, tone=.5), kojiri=steel(GIN, tone=.5), extra=1.2, n=16)
    sageo(m, b, 'e', at, YUKI, pad, 'fuji' if 'fuji' in PALETTE else 'ai', 2.0, side=1, wraps=4, tail=3)


wear('yukiokoshi_saya', *NIN_BACK, 64)(yuki_saya)


@wear('yukiokoshi_osame', *NIN_BACK, 64)
def _yu(m, b):
    yuki_saya(m, b)
    yuki_tsuka(m, b, hang=False)


# ================================================================ 山眠: 冬山をそのまま鍛えた大太刀
def _yama(c, s, r, e, bw, ha, tip):
    ji = ~ha
    c.fill((0x1E1B1A, 0x5E5650, 0xC8BCA8), ji, None)
    n = c.n3(1.0, 8, 3)
    c.tone[ji] = np.clip(.42 + (n - .5) * 1.0 + .14 * ((s * .8 + n * 3) % 1 < .12) * -1, .06, .86)[ji]
    # 刃文は連なる峰。峰の上へ、墨の遠山がもう一重
    far = YAMA.hamon(s + 2.7) * 1.2 + .22
    m = (e < far) & ji
    c.tone[m] = np.clip(c.tone + .20, 0, 1)[m]
    c.tone[np.abs(e - far) * bw < .07] = .14
    c.fill((0x8E8878, 0xE2DCCB, 0xFFFFFF), ha, None)
    snow = ha & (e > YAMA.hamon(s) - .10)
    c.fill((0xB0B4B8, 0xF6F6F2, 0xFFFFFF), snow, .85)
    # 棟を這う苔と、岩の奥で眠る琥珀の筋
    c.fill((0x1E3418, 0x567A34, 0xB4D070), r < .16 + .22 * (c.n3(1.3, 17, 2) - .35), None)
    k = crack(c, .8, 40, .022) & ji & (r > .3) & (s > 2) & (s < YAMA.L - 5)
    lit(c, (0x5A3208, 0xC8842A, 0xFFE09A), k, np.full_like(s, .55))


class Yama(Mei):
    def hamon(self, s):
        """峰の連なり: 高さの違う三角"""
        t = np.asarray(s, float) / 3.1 + .3
        i = np.floor(t)
        h = .5 + .5 * np.sin(i * 12.9898 + 4.1) ** 2
        k = 1 - np.abs(t - i - (.42 + .16 * np.sin(i * 7.3))) / .60
        return .16 + .30 * h * np.clip(k, 0, 1) + .03 * np.sin(s * 5.1)


YAMA = Yama(26.4, 2.35, 1.95, .86, 2.2, z0=-1.9, kis=4.0, wave='suguha', seed=5)
YAMA.hada = _yama
KOKE_ITO = ito_mat((0x141A0E, 0x40502A, 0x9CB070), .48)
IWA = (0x24201E, 0x6A6058, 0xD2C6B2)


def yama_tsuka(m, b):
    tsuka(b, -.6, 10.4, .72, .92, KOKE_ITO, turns=5.4, wid=1.0, core=samegawa(.36))
    fuchi(b, -1.2, .88, 1.14, .70, steel(KUROGANE, tone=.44))

    @layer
    def iwa(c):
        c.base(IWA, .46)
        c.tone += (c.n3(1.1, 5, 3) - .5) * .95
        c.fill((0x1E3418, 0x567A34, 0xB4D070), (c.n3(.9, 19, 2) > .60) & (c.P[..., 1] > -.4), None)
    # 柄頭: 削り残した石ひとつ
    oval(b, [(.80, 1.00, 10.3), (1.02, 1.24, 10.6), (1.10, 1.20, 11.2), (.92, 1.12, 11.8), (.52, .60, 12.25), (.01, .01, 12.35)], iwa(), segs=7, smooth=False, name='ishi', density=7)
    R = lambda a: 2.30 + .22 * _S(a * 2.7 + 1) + .16 * _S(a * 5.3) + .10 * _S(a * 9 + 2)
    tsuba(b, -1.5, lambda a: R(a if a >= 0 else a + 2 * math.pi) if abs((a % (2 * math.pi))) > .35 else R(.35) + (R(2 * math.pi - .001) - R(.35)) * (1 - (a % (2 * math.pi)) / .35), .62, lambda x, y: np.zeros_like(x, bool), mat=iwa(), rim=iwa(), inner=(.88, 1.16), segs=26)
    for s in (1, -1):
        menuki(b, 3.4 if s > 0 else 5.4, s, gold(tone=.55), rx=.70)


def shime(m, b, base):
    """鍔元の注連: 藁縄を三巻きして、端を垂らす"""
    ry, rx = YAMA.w0 / 2 + .24, YAMA.th / 2 + .22
    for i in range(3):
        z = -3.9 - i * .52
        cy = float(YAMA.mune(-1.9 - z) - YAMA.body(-1.9 - z) / 2)
        a = [V(rx * _C(t), cy + ry * _S(t), z + .10 * _S(t)) for t in np.linspace(0, 2 * math.pi, 15)]
        b.tube(a, [.25, .25], rope((0x5A4420, 0xC2A25C, 0xFFF0B8), pitch=.62, tone=.52), segs=5, n=18, density=6, cap=False, name='shime')
    for t, (sx, n) in enumerate(((1, 3), (-1, 2))):
        prev, p = base, V(sx * (rx + .12), -.7, -4.3)
        for i in range(n):
            q = p + V(sx * .10, -1.15, .12)
            h = m.bone(f'{base}_wara{t}{i}', prev, p, dyn=dict(stiff=.12, damp=.84, grav=.7, drag=.8, limit=[80, 50, 70]))
            h.tube([p, q], [.19, .17], rope((0x5A4420, 0xC2A25C, 0xFFF0B8), pitch=.62, tone=.52), segs=4, n=2, density=6, name='nawa')
            if i == n - 1:
                h.lathe([(.17, .05), (.24, -.2), (.42, -1.1), (.30, -1.2)], straw((0x5A4420, 0xC2A25C, 0xFFF0B8), bind=0), center=q, segs=7, density=6, name='wara')
            prev, p = h.name, q


def koke(b, y, spots):
    """棟に生えた苔の小山"""
    rnd = np.random.default_rng(5)

    @layer
    def moss(c):
        c.base((0x1E3418, 0x5A8036, 0xC0DC7C), .48)
        c.tone += (c.n3(4.0, 3) - .5) * .8 + .15 * (c.N[..., 1] if hasattr(c, 'N') else 0)
    for s in spots:
        p = y.at(s) + V(0, -.06, 0)
        w = rnd.uniform(.30, .46)
        b.lathe([(.02, w * .7), (w * .6, w * .55), (w, .05), (w * .8, -.12)], moss(), center=p, segs=7, density=7, name='koke', square=0)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .85), fixed=P_(0, 0, 0, 0, 90, 45, 1.25, True))
def yamanemuri():
    m = Model('item/yamanemuri', 6, seed=65, max_size=1024)
    b = m.bone('root')
    yama_tsuka(m, b)
    habaki(b, YAMA, -1.8, 1.5, steel(KUROGANE, tone=.5))
    YAMA.add(b, 26, density=7)
    koke(b, YAMA, (5.2, 5.9, 9.4, 13.8, 14.5, 15.0, 20.2))
    shime(m, b, 'root')
    m.locator('tip', 'root', YAMA.at(YAMA.L - .1, .3))
    return m


@layer
def kawa(c):
    """木の皮を巻いた鞘。藤蔓で締める"""
    wood((0x1E140E, 0x5A4028, 0xB08C5C), tone=.44)(c)
    z = -c.P[..., 2]
    n = c.n3(.8, 9, 2)
    c.tone += (n - .5) * .7 - .22 * ((z * .55 + n * 2.0) % 1 < .10)
    c.fill((0x1E3418, 0x567A34, 0xB4D070), (n > .62) & (c.P[..., 1] > YAMA.mune(np.clip(z - 2, 0, 26)) - .8), None)


def yama_saya(m, b):
    pad = (.42, .34)
    at = saya(b, YAMA, kawa(), pad=pad, koi=steel(KUROGANE, tone=.5), kojiri=steel(KUROGANE, tone=.5), extra=.9, n=16)
    for s in (3.0, 10.4, 11.2, 18.4):
        q0, q1 = at(s), at(s + .55)
        w, t = float(YAMA.body(s)) / 2 + pad[1], YAMA.th / 2 + pad[0]
        oval(b, [(t * k, w * k, z, q0[1]) for k, z in ((1.0, q1[2]), (1.16, q1[2] + .1), (1.16, q0[2] - .1), (1.0, q0[2]))], rope((0x2E2010, 0x7A5C30, 0xD0B070), pitch=.6, tone=.5, along='x'), name='tsuru')


wear('yamanemuri_saya', *OO_BACK, 65, size=1024)(yama_saya)


@wear('yamanemuri_osame', *OO_BACK, 65, size=1024)
def _ya(m, b):
    yama_saya(m, b)
    yama_tsuka(m, b)


if __name__ == '__main__':
    B.CLOSE.update(nowaki=(0, 0, -16), yamanemuri=(0, 0, -3))
    for D in (B.ITEMS, B.WEAR, B.PARTS):                      # 自分の五振りだけを書き出す
        for n in [n for n in D if not n.startswith(NAMES)]:
            del D[n]
    B.main(sys.argv[1:])
