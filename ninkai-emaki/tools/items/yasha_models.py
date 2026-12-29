"""七忍夜叉の得物。刃・柄・鍔・鞘の組み方は buki_models の物を使う。
手の中の模型は root(刃と柄) と saya(納めた時の鞘) を分けて持ち、描く側が見せる骨を選ぶ。
python3 tools/items/yasha_models.py [名前…] [--view 絵.png]"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))
import buki_models as B  # noqa: E402
from buki_models import *  # noqa: E402,F403
from buki_models import HIPS, P_, Yaiba, _C, _S  # noqa: E402
from nk.mathx import fbm  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer  # noqa: E402

B.ITEMS.clear(); B.WEAR.clear(); B.PARTS.clear()

# ================================================================ 篠突の長刀「雨止み」
AMA = (0x141A24, 0x34465A, 0x9FC4D2)                  # 雨空
GINB = (0x3E4650, 0x9AA8B4, 0xF4FAFF)                 # いぶし銀
AMAYAMI = Yaiba(29.0, 1.42, 1.02, .46, 2.3, z0=-1.45, kis=2.6, wave='suguha', seed=6, hi=True, power=1.9)
AMA_ITO = ito_mat((0x10161E, 0x2A3644, 0x7C95A4), .50)
HOLD_AMA = (*HIPS, (-2.6, 14.0, -8.4), (-.27, -.13, .954), (.05, .99, .14))


def ama_tsuka(m, b):
    """細く長い柄。藍鼠の糸、銀の雨粒の目貫"""
    tsuka(b, -.55, 9.6, .54, .70, AMA_ITO, turns=6, wid=.84)
    fuchi(b, -1.0, .68, .88, .55, steel(GINB, tone=.46))
    kashira(b, 9.6, .66, .86, .7, steel(GINB, tone=.46))

    def ame(x, y):                                        # 雨脚の透かし: 斜めの細い筋を抜く
        r = np.hypot(x, y)
        q = ((x + y * .22) / .46) % 1
        return (r > 1.02) & (r < 1.66) & (q < .34) & (np.sin(y * 3.1 + np.floor((x + y * .22) / .46) * 2.4) > -.35)
    tsuba(b, -1.2, lambda a: 1.98, .26, ame, rim=steel(GINB, tone=.52), inner=(.68, .92))
    for s in (1, -1):
        menuki(b, 3.0 if s > 0 else 5.4, s, steel(GINB, tone=.70), rx=.50)


@layer
def ama_nuri(c):
    """濡れた黒漆に、銀の雨脚が長く流れる"""
    lacquer((0x0A0D14, 0x1C2430, 0x6E8898), tone=.40, at=.30)(c)
    z = -c.P[..., 2]
    x = np.where(np.abs(c.P[..., 0]) > .2, c.P[..., 1], c.P[..., 0])
    k = np.floor((x + z * .05) / .30)
    ph = np.sin(k * 12.9898) * 43758.5453
    ph = ph - np.floor(ph)
    run = (z / 5.4 + ph) % 1
    m = (z > 3) & (run < .30) & (ph > .38)
    c.fill('gin' if False else GINB, m, None)
    c.tone[m] = (.42 + .5 * run / .30)[m]


def ama_saya(m, b, tail=3):
    pad = (.34, .28)
    at = saya(b, AMAYAMI, ama_nuri(), pad=pad, koi=steel(GINB, tone=.48), kojiri=steel(GINB, tone=.52), extra=.9, n=16)
    sageo(m, b, b.name, at, AMAYAMI, pad, (0x2C4A5A, 0x7FB0C0, 0xE0F4FA), 2.2, side=1, wraps=4, tail=tail)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9), fixed=P_(0, 0, 0, 0, 90, 45, 1.3, True))
def amayami():
    m = Model('item/amayami', 6, seed=61, max_size=1024)
    b = m.bone('root')
    t = m.bone('tsuka', 'root')
    ama_tsuka(m, t)
    h = m.bone('ha', 'root')
    habaki(h, AMAYAMI, -1.4, 1.05)
    AMAYAMI.add(h, 26, density=6)
    m.locator('tip', 'root', AMAYAMI.at(AMAYAMI.L - .1, .3))
    return m


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9))
def amayami_osame():
    m = Model('item/amayami_osame', 5, seed=61, max_size=1024)
    b = m.bone('root')
    ama_tsuka(m, b)
    ama_saya(m, b)
    return m


wear('amayami_saya', *HOLD_AMA, 61, size=1024)(ama_saya)


@wear('amayami_osame', *HOLD_AMA, 61, size=1024)
def _ama(m, b):
    ama_saya(m, b)
    ama_tsuka(m, b)


wear('amayami_tsuka', *HOLD_AMA, 61, size=1024)(ama_tsuka)

# ================================================================ 大鐘坊の釣鐘と、撞木の大槌「百八」
DOU = (0x1C1712, 0x5A4A30, 0xB89A5C)                  # 青銅の地
ROKU = (0x1E3A34, 0x4E8072, 0xA4D0B8)                 # 緑青
SUMIK = (0x120E0C, 0x3A2A1E, 0x86684A)                # 煤けた欅
KANE_R = [(11.3, 0.0), (11.7, .9), (11.2, 2.4), (10.5, 3.6), (10.1, 8.0), (9.75, 14.0), (9.4, 20.0), (8.9, 24.4), (7.7, 27.2), (5.6, 28.8), (2.6, 29.7), (.05, 29.9)]
KANE_H = 30.0


def kane_r(y):
    return float(np.interp(y, [q[1] for q in KANE_R], [q[0] for q in KANE_R]))


@layer
def seidou(c, seed=0, wear=0.0):
    """打たれ続けた青銅。地は褐色、窪みと肩から緑青が垂れ、出た所だけ擦れて光る"""
    P_3 = c.P
    c.base(DOU, .56)
    n = fbm(P_3, .34, 5 + seed, 3)
    a = np.arctan2(P_3[..., 0], P_3[..., 2])
    run = np.sin(a * 23 + np.sin(a * 7) * 2 + n * 3) * .5 + .5             # 雨の垂れた筋
    y = P_3[..., 1]
    c.tone += (n - .5) * .42 + (c.n3(2.4, 9 + seed) - .5) * .14
    m = (n * .62 + run * .30 + .20 * np.clip((y - 14) / 16, 0, 1) - .16 * np.clip((6 - y) / 6, 0, 1)) > .60 + wear
    c.fill(ROKU, m, None)
    c.edge = 1.6


@layer
def nami_mon(c):
    """鋳出しの文様: 音が水に広がるように、幾つもの輪が重なり合う"""
    a = np.arctan2(c.P[..., 0], -c.P[..., 2])
    u, v = a * 9.6, c.P[..., 1]
    best = np.full(u.shape, 99.)
    for k in range(-4, 5):
        for j, cy in enumerate((13.6, 19.4)):
            cx = (k + .5 * j) * 7.54
            best = np.minimum(best, np.hypot(u - cx, (v - cy) * 1.05))
    r = np.abs(((best / 1.15) % 1) - .5)
    on = (v > 10.0) & (v < 22.6) & (best < 4.4)
    c.tone[on & (r < .17)] += .24
    c.tone[on & (r > .40)] -= .20


def kane_body(m, b, crack=True, boss=True, segs=20):
    """丈三十。口は y=0、撞座は前と後ろ。乳は四面に二十七ずつ、合わせて百八"""
    b.lathe(KANE_R[:1:-1], seidou() + nami_mon(), segs=segs, density=2.6, smooth=True, name='kane')
    b.lathe(KANE_R[2::-1], seidou(3, .1), segs=segs, density=3, smooth=False, name='kuchi')
    b.lathe([(11.3, 0.0), (9.3, 2.2)], seidou(4), segs=segs, density=3, smooth=False, name='kuchi')
    b.lathe([(9.3, 2.2), (8.8, 9.0), (8.2, 18.0), (6.6, 25.2), (.05, 26.4)], flat((0x070504, 0x14100C, 0x2A2016), .35), segs=segs, density=1.4, smooth=True, name='naka')
    for y, t in ((3.9, .34), (9.4, .26), (22.9, .30), (26.0, .24)):
        b.torus((0, y, 0), kane_r(y) + .06, t, seidou(7, .16), axis='y', segs=segs, ring=5, density=3, name='obi')
    for k in range(4):                                              # 縦の帯
        a = math.radians(45 + 90 * k)
        pts = [(math.sin(a) * (kane_r(y) + .02), y, math.cos(a) * (kane_r(y) + .02)) for y in (4.0, 12, 22.6)]
        b.tube(pts, .30, seidou(8, .16), segs=4, n=3, smooth=False, density=3, name='obi')
    if boss:
        for k in range(4):
            for i in range(9):
                for j in range(3):
                    a = math.radians(90 * k + (i - 4) * 9.0)
                    y = 24.9 - j * 1.02 - .16
                    y = (25.15, 24.3, 23.6)[j]
                    r = kane_r(y)
                    o = V(math.sin(a) * r, y, -math.cos(a) * r)
                    n = V(math.sin(a), .16, -math.cos(a))
                    b.tube([o - n * .05, o + n * .62], [.34, .14], seidou(9, .3), segs=4, n=2, density=3, name='chi')
    for s in (1, -1):                                               # 撞座: 三重の輪。使い込まれて、そこだけ金色に擦れている
        r = kane_r(7.0)
        for R, t in ((2.35, .24), (1.5, .22), (.62, .34)):
            b.torus((0, 6.7, s * (r + .02)), R, t, brass(tone=.60), axis='z', segs=14, ring=4, density=3.4, name='tsukiza')
        b.lathe([(.02, .30), (1.9, .10), (2.3, 0)], brass(tone=.50), center=(0, 6.7, s * (r - .02)), axis='z', segs=12, density=3, rot=(0, 0, 0) if s > 0 else (0, 180, 0), pivot=(0, 6.7, 0) if s < 0 else (0, 0, 0), name='tsukiza') if s > 0 else None
    # 竜頭の代わりに、綱を二本撚り合わせた形の大きな耳
    for s in (1, -1):
        b.tube([(s * 3.4, 28.6, 0), (s * 3.7, 31.4, .5 * s), (s * 2.2, 33.9, .7 * s), (0, 34.9, 0), (-s * 1.0, 34.6, -.4 * s)], [1.05, .95, .90, .85, .3], seidou(11, .22) + rope(DOU, pitch=1.5, tone=.46), segs=7, n=9, density=3, name='mimi')
    if crack:
        h = m.bone('hibi', b.name)

        def on(pts, w):
            G = [V(math.sin(a) * (kane_r(y) + .10), y, -math.cos(a) * (kane_r(y) + .10)) for a, y in pts]
            h.tube(G, w, flat((0x9A4A10, 0xF0B050, 0xFFF4D0), .7) + glow(0xFFCE78, amount=1.0), segs=4, n=len(G) * 2, smooth=False, density=3, name='hibi')
        on([(.42, .4), (.50, 3.2), (.36, 6.4), (.52, 10.2), (.40, 14.0), (.58, 18.4), (.50, 22.0)], [.34, .30, .26, .24, .20, .14, .04])
        on([(.36, 6.4), (.12, 8.8), (-.02, 12.2), (-.16, 13.6)], [.20, .16, .12, .03])
        on([(.52, 10.2), (.78, 12.0), (.86, 15.6)], [.18, .13, .03])
        on([(.50, 3.2), (.74, 4.8), (.96, 5.0)], [.16, .12, .03])


def tsurigane():
    m = Model('yasha/tsurigane', 3, seed=71, max_size=1024)
    b = m.bone('root')
    kane_body(m, b)
    m.locator('mimi', 'root', (0, 34.4, 0))
    m.locator('tsukiza', 'root', (0, 6.7, -kane_r(7.0)))
    return m


@layer
def kiguchi(c):
    """槌の打ち面: 年輪と、鐘の撞座の輪の跡"""
    r = np.hypot(c.P[..., 0], c.P[..., 2] + 20.4)
    c.base(SUMIK, .46)
    c.tone += .16 * np.sin(r * 7 + c.n3(.6, 3) * 5) * .5 + (c.n3(1.8, 4) - .5) * .16
    c.fill(DOU, (np.abs(r - 2.35) < .30) | (np.abs(r - 1.25) < .22), .56)


def hyakuhachi_body(m, b, tail=True):
    # 柄: 樫。握りに麻を巻く
    rod(b, [(.70, -23.6), (.82, -20), (.86, -6), (.90, 6), (.84, 12.6)], B.kashi(), density=4, name='bou')
    rod(b, [(.98, -1.6), (1.06, -1.2), (1.04, 9.4), (.96, 9.8)], rope((0x2A2018, 0x6E5A40, 0xB8A078), pitch=.9, tone=.46, along='y'), density=5, name='maki')
    rod(b, [(.9, 12.2), (1.25, 12.6), (1.25, 13.6), (.8, 14.2), (.01, 14.3)], TETSU, density=5, name='ishi')
    # 頭: 鐘を撞く丸太を切って挿げた物。軸は y
    R = 4.3
    pr = [(.05, 9.1), (R - .5, 9.1), (R - .1, 8.7), (R, 7.6), (R + .10, 0), (R, -7.6), (R - .1, -8.7), (R - .5, -9.1), (.05, -9.1)]
    c0 = (0, 0, -20.4)
    b.lathe(pr[2:7], wood(SUMIK, axis='y', tone=.44, grain=1.3), center=c0, segs=12, density=3, smooth=False, name='atama')
    b.lathe(pr[:3], kiguchi(), center=c0, segs=12, density=4, smooth=False, name='kiguchi')
    b.lathe(pr[6:], kiguchi(), center=c0, segs=12, density=4, smooth=False, name='kiguchi')
    for y in (6.3, -6.3):
        b.lathe([(R + .05, y - 1.0), (R + .42, y - .8), (R + .42, y + .8), (R + .05, y + 1.0)], steel(KUROGANE, tone=.44), center=c0, segs=12, density=4, smooth=False, name='taga')
        for i in range(6):
            a = math.radians(60 * i + 15)
            b.cbox((math.sin(a) * (R + .46), y, -20.4 + math.cos(a) * (R + .46)), (.62, .62, .62), steel(KUROGANE, tone=.66), rot=(0, 60 * i + 60, 0), density=4, name='byou')
    for y in (1.5, .5, -.5, -1.5):                                  # 吊っていた頃の綱
        b.torus((0, y, -20.4), R + .28, .50, rope((0x5A4226, 0xA88A58, 0xE4CE9A), pitch=1.1, tone=.50), axis='y', segs=14, ring=5, density=4, name='tsuna')
    if not tail:
        return
    prev, p = b.name, V(R + .3, -.4, -20.4)
    for s, x in (('a', 1), ('b', -1)):
        prev, p = b.name, V(x * (R + .5), 0, -20.4)
        for i in range(2):
            q = p + V(0, -3.0, 0)
            h = m.bone(f'{b.name}_tsuna_{s}{i}', prev, p, dyn=dict(stiff=.10, damp=.86, grav=.9, drag=.6, limit=[80, 40, 80]))
            h.tube([tuple(p), tuple((p + q) / 2 + V(.1 * x, 0, 0)), tuple(q)], [.46, .44, .40] if i == 0 else [.40, .42, .62], rope((0x5A4226, 0xA88A58, 0xE4CE9A), pitch=1.0, tone=.50, along='y'), segs=5, n=3, density=4, name='tsuna')
            prev, p = h.name, q


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .74), fixed=P_(0, 0, 0, 0, 90, 45, 1.2, True))
def hyakuhachi():
    m = Model('item/hyakuhachi', 4, seed=73, max_size=1024)
    b = m.bone('root')
    hyakuhachi_body(m, b)
    m.locator('tip', 'root', (0, 0, -20.4))
    return m


@wear('hyakuhachi_osame', *B.CHEST, (-6.6, 9.0, 5.2), (.55, .83, .06), (-.83, .55, 0), 73, size=1024)
def _hyaku(m, b):
    hyakuhachi_body(m, b)


@wear('tsurigane_seoi', *B.CHEST, (0, 6.2, 13.6), (0, .10, 1), (0, 1, -.10), 71, size=1024)
def _seoi(m, b):
    """背に負った姿。二筋の鎖が胸を襷に渡る"""
    e = m.bone('kane', b.name)
    kane_body(m, e, segs=16)


B.PARTS['tsurigane'] = tsurigane

# ================================================================ 繰音の糸の手甲「十指」
KUROU = (0x0C0A10, 0x26222C, 0x7A7288)               # 黒漆
SHUI = (0x5A1010, 0xB8322A, 0xFF9A84)                 # 朱の糸
FUJI = (0x3A2A5C, 0x8E7AB0, 0xE0D4F4)                 # 藤の糸


def jusshi_arm(m, b, x, y0=12.0, s=1, w=2.0, tail=True):
    """腕ひとつ分。黒漆の甲に真鍮の糸巻きがひとつ、五つの指輪の先に針の爪。爪の付け根から細い糸が垂れる"""
    ura = cloth((0x100E14, 0x2A2630, 0x6A6476), fold=.4, tone=.46)
    b.box((x - w - .14, y0 + .2, -2.14), (x + w + .14, y0 + 5.6, 2.14), ura + stitch(SHUI, inset=.4), density=5, name='nuno')
    for q in range(4):                                     # 手首に巻いた糸
        b.box((x - w - .30, y0 + 3.5 + q * .52, -2.30), (x + w + .30, y0 + 3.92 + q * .52, 2.30), rope(SHUI if q % 2 == 0 else FUJI, pitch=.6, along='x'), density=6, name='ito')
    G = [[(x - w - .1, y, -2.30), (x - w * .5, y, -2.30 - k * .85), (x, y, -2.30 - k), (x + w * .5, y, -2.30 - k * .85), (x + w + .1, y, -2.30)] for y, k in ((y0 + 3.4, .30), (y0 + 2.4, .62), (y0 + 1.0, .60), (y0 - .1, .34))]
    b.surface(G, lacquer(KUROU, tone=.42, at=.3) + hem('kin', .22, sides='tb', line=False), smooth=False, density=6, name='kou')
    # 甲の糸巻き。小さな四つ手の枠
    c = (x, y0 + 1.7, -3.05)
    for r in (45, -45):
        b.cbox(c, (.34, 3.0, .30), lacquer(SHUI, tone=.5, at=.3), rot=(0, 0, r), density=7, name='waku')
    b.torus((x, y0 + 1.7, -3.06), .92, .22, rope(FUJI, pitch=.4), segs=12, ring=4, density=8, name='maki')
    b.lathe([(.02, .30), (.30, .20), (.40, 0)], gold(tone=.62), center=(x, y0 + 1.7, -3.2), axis='z', segs=8, density=8, two_sided=True, name='jiku')
    from nk.mathx import bezier
    for i in range(5):                                     # 指輪と針の爪
        q = (i - 2) / 2
        cx, cz = x + q * (w - .34), -1.75 if i else -.2
        b.torus((cx, y0 - .15, cz), .42, .14, gold(tone=.58), segs=8, ring=4, axis='y', density=8, name='wa')
        L = (2.6, 3.3, 3.7, 3.4, 2.8)[i]
        P = bezier([V(cx, y0 - .1, cz - .5), V(cx + q * .1, y0 - 1.1, cz - 1.1), V(cx + q * .2, y0 - L * .7, cz - .9), V(cx + q * .24, y0 - L, cz + .1)], 6)
        b.tube([tuple(v) for v in P], [.24, .23, .21, .18, .14, .09, .02], gold(tone=.60), segs=5, n=7, density=8, smooth=False, name='tsume')
        if tail:
            n = (4.6, 6.4, 5.4, 7.0, 5.0)[i]
            e = V(*P[2])
            h = m.bone(f'{b.name}_ito{i}', b.name, tuple(e), dyn=dict(stiff=.04, damp=.88, grav=.6, drag=.85, limit=[80, 50, 80]))
            h.tube([tuple(e), tuple(e + V(.15 * s, -n * .5, .3)), tuple(e + V(-.1 * s, -n, .5))], [.07, .06, .04], flat(SHUI if i % 2 == 0 else FUJI, .60), segs=3, n=4, density=8, smooth=False, name='ito')


def jusshi_wear(left_only=False):
    m = Model('wear/jusshi', 5, seed=83, max_size=1024)
    m.bone('forearm_r', None, (6, 18, 0))
    m.bone('forearm_l', None, (-6, 18, 0))
    for q, s in (('r', 1), ('l', -1)):
        jusshi_arm(m, m.bone(f'jusshi_{q}_wide', 'forearm_' + q, (6 * s, 15, 0)), 6 * s, s=s)
        jusshi_arm(m, m.bone(f'jusshi_{q}_slim', 'forearm_' + q, (5.5 * s, 15, 0)), 5.5 * s, s=s, w=1.5)
    return m


B.WEAR['jusshi'] = jusshi_wear


@item(ground=P_(0, 2, 0, -90, 0, 0, .7, True), fixed=P_(0, 0, 0, 0, 180, 0, .95, True))
def jusshi():
    """置いた姿: 一対を少しずらして並べる。腕に着けた姿は wear/jusshi"""
    m = Model('item/jusshi', 5, seed=83, max_size=1024)
    m.bone('root')
    jusshi_arm(m, m.bone('a', 'root', (3.2, 0, 0), rot=(0, 0, -8)), 3.2, y0=1.0, s=1)
    jusshi_arm(m, m.bone('b', 'root', (-3.2, 0, 0), rot=(0, 0, 8)), -3.2, y0=1.0, s=-1)
    return m


@wear('jusshi_osame', *HIPS, (0, 10.6, 4.6), (0, .10, .995), (0, .995, -.10), 83)
def _jus(m, b):
    """腰の後ろに一対を吊る"""
    for i, x in enumerate((2.5, -2.5)):
        jusshi_arm(m, m.bone(f'k{i}', 'e', (x, 0, 0), rot=(0, 0, -6 if i else 6)), x, y0=-2.0, s=1 if i == 0 else -1, w=1.8, tail=False)



# ================================================================ 硯海の大筆「硯海」
TAKE_ = (0x4A3416, 0xA8823E, 0xEBD79A)               # 煤竹
KE = (0x8C8474, 0xDCD5C4, 0xFFFDF4)                    # 羊毛
SUMI_ = (0x07070A, 0x1C1B22, 0x5C5A68)                 # 墨
GYOKU = (0x3C5A4A, 0x8FB09A, 0xE6F6E8)                 # 青田石
KOKIN = (0x3C2A10, 0x8A6A2C, 0xE2C470)                 # 古びた真鍮


@layer
def susudake(c, seed=0):
    """囲炉裏で百年いぶされた竹。節ごとに煤の濃淡、縦に彫った字が一行、墨が染みている"""
    c.base(TAKE_, .50)
    z = c.P[..., 2]
    c.tone += (c.n3((1.6, 1.6, .16), seed, 2) - .5) * .30
    for q in (-10.2, -3.6, 4.6, 12.4):                                         # 節の下が黒ずむ
        c.tone -= .26 * np.exp(-np.abs(z - q) * .9) * (z > q - .2)
    a = np.degrees(np.arctan2(c.P[..., 0], c.P[..., 1]))
    row = np.floor(z * 1.6).astype(int)
    h = ((row * 7919 + 31) % 97) / 97.0
    m = (np.abs(a) < 26 * (.55 + .45 * h)) & ((z * 1.6) % 1 < .58) & ((row % 6) != 5) & (z > -12) & (z < -5)
    c.fill(SUMI_, m, .42)


def ho_mat(sumi=0.0, seed=0):
    """穂の毛。先へ行くほど墨を含む。sumi=墨の上がり具合"""
    def f(c):
        z = -c.P[..., 2]
        c.base(KE, .56)
        a = np.arctan2(c.P[..., 0], c.P[..., 1])
        suji = c.n3((5.0, 5.0, .22), seed, 2)
        c.tone += (suji - .5) * .62 - .10 * np.sin(a * 22 + z * .1)
        n = c.n3((2.6, 2.6, .30), seed + 5, 2)
        y = 24.0 - sumi * 4.0 + (n - .5) * 7.0
        w = (z > y - 2.4) & (z <= y)
        c.tone[w] -= .26
        m = z > y
        t = c.tone.copy()
        c.fill(SUMI_, m, None)
        c.tone[:] = np.where(m, .40 + (suji - .5) * .5 + .16 * (np.sin(a * 2.0 + .6) > .55), t)
    from nk.paint import L
    return L(f)


def kenkai_body(m, b, tail=True, lite=False):
    """身の丈の筆。煤竹の軸、古い真鍮の口、頭ほどもある羊毛の穂。尻に朱の紐と青田石の印"""
    seg = 10 if lite else 14
    rod(b, [(1.02, -13.6), (1.10, -10.4), (1.26, -10.2), (1.12, -9.8), (1.08, -3.8), (1.22, -3.6), (1.10, -3.2), (1.04, 4.4), (1.18, 4.6), (1.05, 5.0), (.98, 12.2), (1.12, 12.4), (.99, 12.8), (.94, 17.6)], susudake(seed=3), segs=seg, density=4, smooth=False, name='jiku')
    rod(b, [(1.16, -1.8), (1.26, -1.4), (1.24, 3.4), (1.14, 3.8)], rope((0x101628, 0x2B3A60, 0x7A8CB8), pitch=.8, tone=.48, along='y'), segs=seg, density=5, name='maki')
    rod(b, [(.96, 17.2), (1.35, 17.6), (1.35, 18.6), (.9, 19.2), (.01, 19.3)], steel(KOKIN, tone=.52), segs=seg, density=5, name='shiri')
    # 口金: 蓮の花びらの縁
    rod(b, [(2.0, -17.6), (2.95, -16.9), (2.85, -15.6), (2.1, -14.2), (1.45, -13.2), (1.05, -12.8)], steel(KOKIN, tone=.50), segs=seg, density=5, name='kuchi')
    for i in range(8):
        a = math.radians(45 * i)
        d = V(math.cos(a), math.sin(a), 0)
        b.petal(tuple(d * 2.1 + V(0, 0, -14.6)), tuple(d * 3.75 + V(0, 0, -19.0)), 2.3, steel(KOKIN, tone=.60), normal=tuple(d), curl=0, n=3, cup=.2, density=5, name='hasu')
    b.torus((0, 0, -13.6), 1.62, .34, rope('shu', pitch=.6, tone=.5), axis='z', segs=12, ring=5, density=5, name='himo')
    # 穂: 芯の三節と、外の毛束
    R = lambda q: float(np.interp(-q, (16.6, 18.2, 20.6, 23.2, 26.0, 29.0, 31.6, 33.6), (2.1, 3.2, 4.0, 4.05, 3.45, 2.35, 1.1, .05)))
    Z = [-16.8, -21.8, -27.0, -33.6]
    prev = b.name
    bn = []
    for i in range(3):
        h = m.bone(f'{b.name}_ho{i + 1}', prev, (0, 0, Z[i]), dyn=dict(stiff=.40 - .09 * i, damp=.70, grav=.06, drag=.75, limit=[32, 32, 12]))
        prev = h.name
        bn.append(h)
        zs = np.linspace(Z[i] + (.0 if i == 0 else .5), Z[i + 1] - (.8 if i < 2 else 0), 5 if i < 2 else 6)
        rod(h, [(max(.02, R(q) * (.95 if i else 1)), q) for q in zs[::-1]], ho_mat(1, 4 + i), segs=seg, density=3, name='ho')
    rnd = np.random.RandomState(9)
    for i, z0, k, L_, w in ((0, -17.4, 9 if not lite else 6, 9.8, 3.4), (1, -22.0, 8 if not lite else 5, 8.6, 3.0)):
        for j in range(k):
            a = 2 * math.pi * (j + .5 * i + .3 * rnd.rand()) / k
            d, side = V(math.cos(a), math.sin(a), 0), V(-math.sin(a), math.cos(a), 0)
            L = L_ + 2.2 * rnd.rand()
            f = m.bone(f'{b.name}_ke{i}_{j}', bn[i].name, tuple(d * (R(z0) - .2) + V(0, 0, z0)), dyn=dict(stiff=.26 - .05 * i, damp=.72, grav=.10, drag=.9, limit=[36, 36, 10]))
            g = []
            for q in np.linspace(0, 1, 6):
                zz = z0 - L * q
                r = max(R(zz) + .30 + .55 * math.sin(q * 3.1), .3)
                ww = w / 2 * float(np.interp(q, (0, .2, .55, .85, 1), (.7, 1, .85, .42, .03)))
                c = d * r + V(0, 0, zz) + side * .6 * math.sin(q * 2.4 + j)
                g.append([tuple(c - side * ww - d * .14 * ww), tuple(c + d * .2), tuple(c + side * ww - d * .14 * ww)])
            f.surface(g, ho_mat(1, 9 + j), density=3, two_sided=True, smooth=False, name='ke')
    if not tail:
        return
    p = V(0, -.4, 19.2)
    h1 = m.bone(f'{b.name}_himo1', b.name, tuple(p), dyn=dict(stiff=.07, damp=.86, grav=.8, drag=.6, limit=[85, 40, 85]))
    h1.tube([tuple(p), tuple(p + V(.2, -2.4, .3)), tuple(p + V(0, -4.6, .4))], [.26, .24, .22], rope('shu', pitch=.6, tone=.5), segs=5, n=4, density=4, name='himo')
    h2 = m.bone(f'{b.name}_himo2', h1.name, tuple(p + V(0, -4.6, .4)), dyn=dict(stiff=.07, damp=.86, grav=.9, drag=.6, limit=[85, 40, 85]))
    o = p + V(0, -6.4, .4)
    h2.cbox(tuple(o), (1.7, 2.6, 1.7), stone(GYOKU, tone=.56, crack=.3), density=5, name='in')
    h2.cbox(tuple(o + V(0, -1.45, 0)), (1.72, .4, 1.72), flat('shu', .5), density=5, name='in')
    h2.taper(tuple(o + V(-.7, 1.2, -.7)), tuple(o + V(.7, 2.2, .7)), stone(GYOKU, tone=.62, crack=.2), top=(.5, .5), density=5, name='in')
    for x in (-.4, .4):
        h2.taper(tuple(o + V(x - .3, -5.6, -.3)), tuple(o + V(x + .3, -1.7, .3)), hair('shu', tone=.52), top=(.6, .6), density=4, name='fusa')


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .66), fixed=P_(0, 0, 0, 0, 90, 45, 1.0, True))
def kenkai():
    m = Model('item/kenkai', 3, seed=91, max_size=1024)
    kenkai_body(m, m.bone('root'))
    m.locator('tip', 'root_ho3', (0, 0, -33.0))
    m.locator('kubi', 'root', (0, 0, -16))
    return m


@wear('kenkai_osame', *B.CHEST, (-5.4, 9.6, 5.0), (.55, .83, .06), (-.83, .55, 0), 91, size=1024)
def _ken(m, b):
    kenkai_body(m, b, lite=True)


# ================================================================ 玉緒の手筒「宵花火」
MOU = (0x4E3A12, 0xB08A34, 0xF0DC92)                   # 孟宗竹
SARASHI = (0x9A8E78, 0xEEE6D2, 0xFFFFF6)
HINOKO = (0x7A1408, 0xF0601A, 0xFFE27A)
KUROG = (0x0C0C10, 0x35343C, 0x8C8A98)


@layer
def mousou(c, seed=0):
    """孟宗竹。口へ近づくほど、火に焼けて炭の色になる"""
    c.base(MOU, .54)
    z = -c.P[..., 2]
    c.tone += (c.n3((1.3, 1.3, .14), seed, 2) - .5) * .26
    for q in (4.2, 13.4, 22.0):
        c.tone -= .24 * np.exp(-np.abs(z - q) * .9)
    n = (c.n3((.8, .8, .4), seed + 5, 2) - .5) * 6
    m = z + n > 24.0
    c.fill((0x050406, 0x17131A, 0x4A424E), m, None)
    e = (z + n > 23.2) & ~m
    c.fill((0x2A1408, 0x7A3C18, 0xC87838), e, .5)


def yoihanabi_body(m, b, tail=True, lite=False):
    """片手で抱える、太い手筒。孟宗竹に荒縄を固く巻き、口には菊の花びらに裂けた鉄の輪。奥で熾火が息をしている"""
    seg = 10 if lite else 14
    # 柄: 黒漆の樫に朱の糸。尻に真鍮の輪
    rod(b, [(.82, -4.4), (.92, -3.4), (.84, 1.0), (.80, 5.0), (.98, 7.4)], lacquer((0x0A080C, 0x241C22, 0x6A5C68), tone=.44), segs=8, density=5, name='tsuka')
    rod(b, [(.96, -2.6), (1.04, -2.2), (1.0, 4.4), (.92, 4.8)], rope('shu', pitch=.72, tone=.52, along='y'), segs=8, density=5, name='maki')
    rod(b, [(.9, 7.0), (1.4, 7.5), (1.4, 8.3), (.9, 8.9), (.01, 9.0)], brass(tone=.54), segs=8, density=5, name='shiri')
    b.torus((0, 0, 10.0), 1.2, .26, brass(tone=.60), axis='x', segs=10, ring=5, density=5, name='wa')
    # 筒
    rod(b, [(2.35, -27.0), (2.75, -26.4), (2.62, -25.4), (2.62, -22.4), (2.82, -22.0), (2.62, -21.6), (2.60, -13.8), (2.82, -13.4), (2.60, -13.0), (2.58, -5.6), (2.2, -4.6), (.9, -3.9)], mousou(seed=3), segs=seg, density=4, smooth=False, name='tsutsu')
    b.lathe([(1.90, 27.1), (1.70, 20.5)], flat((0x050304, 0x140C0E, 0x3A2A2A), .34), axis='z', segs=seg, density=4, smooth=False, two_sided=True, name='ana')
    b.lathe([(1.75, 21.0), (.01, 21.2)], ember(tone=.70), axis='z', segs=seg, density=4, smooth=False, two_sided=True, name='okibi')
    # 荒縄: 手元と真ん中に太く二か所、間は細い筋
    for z0, z1, k in ((-6.2, -11.8, 'wara'), (-15.0, -20.4, 'wara')):
        rod(b, [(2.62, z1), (2.98, z1 + .5), (2.98, z0 - .5), (2.62, z0)], rope(k, pitch=.92, tone=.54, along='y'), segs=seg, density=4, name='nawa')
    for z in (-12.6, -21.0):
        b.torus((0, 0, z), 2.74, .30, rope('shu', pitch=.6, tone=.52), axis='z', segs=seg, ring=5, density=5, name='himo')
    # 口: 火で花に裂けた鉄の輪
    rod(b, [(2.62, -26.2), (3.02, -25.8), (3.02, -24.4), (2.62, -24.0)], steel(KUROG, tone=.46), segs=seg, density=5, name='kuchi')
    for i in range(9 if not lite else 7):
        a = 2 * math.pi * i / (9 if not lite else 7)
        d = V(math.cos(a), math.sin(a), 0)
        b.petal(tuple(d * 2.78 + V(0, 0, -25.6)), tuple(d * (4.7 + .5 * (i % 2)) + V(0, 0, -30.4 + .7 * (i % 2))), 1.75, steel(KUROG, tone=.52), normal=tuple(d), curl=.18, n=4, cup=.22, density=5, name='hana')
        if not lite:
            b.petal(tuple(d * 2.70 + V(0, 0, -26.0)), tuple(d * (4.1 + .4 * (i % 2)) + V(0, 0, -29.4 + .6 * (i % 2))), .9, brass(tone=.62), normal=tuple(-d), curl=-.1, n=3, cup=.1, density=5, name='hana')
    # 抱える時の、横の把手
    b.tube([(0, 2.4, -7.4), (0, 5.0, -8.4), (0, 5.2, -11.4), (0, 2.6, -12.4)], .62, rope('shu', pitch=.8, tone=.5), segs=6, n=9, density=5, smooth=False, name='totte')
    # 晒の帯に、煤けた火の粉よけ
    rod(b, [(2.64, -14.6), (2.72, -14.2), (2.72, -12.9), (2.64, -12.6)], bandage(SARASHI, tone=.58), segs=seg, density=5, name='sarashi')
    if not tail:
        return
    # 尻の輪から、火縄と小さな玉
    p = V(0, -1.2, 10.0)
    h1 = m.bone(f'{b.name}_hinawa1', b.name, tuple(p), dyn=dict(stiff=.06, damp=.86, grav=.8, drag=.6, limit=[85, 40, 85]))
    h1.tube([tuple(p + V(0, .3, 0)), tuple(p + V(.3, -2.4, .4)), tuple(p + V(0, -4.8, .5))], [.24, .22, .20], rope(SARASHI, pitch=.5, tone=.56), segs=5, n=4, density=4, name='himo')
    h2 = m.bone(f'{b.name}_hinawa2', h1.name, tuple(p + V(0, -4.8, .5)), dyn=dict(stiff=.06, damp=.86, grav=.9, drag=.5, limit=[85, 40, 85]))
    o = p + V(0, -6.4, .5)
    h2.lathe([(.02, 1.5), (.85, 1.2), (1.45, .4), (1.45, -.4), (.85, -1.2), (.02, -1.5)], paper((0x4A3618, 0xB08A4E, 0xE8CC94), tone=.56), center=tuple(o), segs=8, density=5, smooth=False, name='tama')
    h2.lathe([(1.50, .34), (1.54, 0), (1.50, -.34)], cloth('shu', tone=.54, fold=.1), center=tuple(o), segs=8, density=5, smooth=False, name='tama')
    for x in (-.4, .4):
        h2.taper(tuple(o + V(x - .3, -5.4, -.3)), tuple(o + V(x + .3, -1.4, .3)), hair('shu', tone=.54), top=(.6, .6), density=4, name='fusa')


@item(fp=P_(-1.6, 1.0, 0, 30, 24, 0, .72), fixed=P_(0, 0, 0, 0, 90, 45, 1.1, True))
def yoihanabi():
    m = Model('item/yoihanabi', 3, seed=95, max_size=1024)
    yoihanabi_body(m, m.bone('root'))
    m.locator('tip', 'root', (0, 0, -30.0))
    m.locator('kuchi', 'root', (0, 0, -27.5))
    return m


@wear('yoihanabi_osame', *B.CHEST, (4.6, 11.0, 5.2), (-.62, .78, .06), (.78, .62, 0), 95, size=1024)
def _yoi(m, b):
    yoihanabi_body(m, b, lite=True)


# ================================================================ 名無の忍刀「名無し」
YORU = (0x0A0D18, 0x2A3350, 0x8FA2D4)                 # 夜の水
HAIN = (0x34353E, 0x6E7180, 0xC4C8D6)                 # 灰の鉄
HOSHI7 = ('#9FE0FF', '#FFD08A', '#FF9EB8', '#C8B6FF', '#FFA45C', '#A8E8B8', '#F2F6FF')
HAI_ITO = ito_mat((0x23242C, 0x565966, 0xA8AEC0), .50)
MASU = ((-1.28, .20), (-.82, .72), (-.18, .92), (.30, 1.20), (.42, .46), (1.22, .50), (1.30, 1.22))    # 鍔に抜いた七つ星


class Mizuba(Yaiba):
    """水に映った夜空を鍛えた刃。地は夜の水、沸の代わりに星が散り、焼きの境が天の川になる"""

    @property
    def mat(self):
        y, base = self, Yaiba.mat.fget(self)

        @layer
        def f(c):
            base(c)
            s = y.z0 - c.P[..., 2]
            v = y.mune(s) - c.P[..., 1]
            bw = y.body(s)
            e = (np.maximum(y.width(s), .02) - v) / bw
            hw = y.hamon(s)
            ji = e > hw + .02
            c.fill(YORU, ji, None)
            c.tone[ji] = np.clip(c.tone[ji] * .86 + .02, .10, .92)
            u = np.floor(s * 7 + .01) * 12.9898 + np.floor(v * 7 + .01) * 78.233
            h = np.sin(u) * 43758.5453
            h = h - np.floor(h)
            kawa = np.exp(-((e - hw - .10) / .11) ** 2)
            c.put('#9FB4F0', ji & (h > .968 - kawa * .12))
            c.put('#F8FBFF', ji & (h > .990 - kawa * .035))
        return f()


NANA = Mizuba(15.2, 1.40, 1.20, .44, .06, z0=-1.45, kis=2.0, wave='suguha', seed=9, shinogi=.36)


def nana_tsuka(m, b, himo=True):
    """鍔も柄も、どこにでもある旅の拵え。違うのは、柄の尻に結んだ七色の紐だけ"""
    tsuka(b, -.55, 6.4, .56, .74, HAI_ITO, turns=4, wid=.90, core=samegawa(.30))
    fuchi(b, -1.0, .70, .94, .55, steel(HAIN, tone=.44))
    kashira(b, 6.4, .68, .92, .60, steel(HAIN, tone=.44))
    b.torus((0, 0, 7.15), .30, .10, steel(HAIN, tone=.56), axis='x', segs=8, ring=4, density=6)

    def ana(x, y):
        o = np.zeros_like(x, bool)
        for q, (a, d) in enumerate(MASU):
            o |= np.hypot(x - a, y - d + .02) < (.20 if q != 3 else .15)
        return o
    tsuba(b, -1.2, sq(4.2, 1.80, 1.70), .30, ana, rim=steel(HAIN, tone=.52), inner=(.70, .96))
    if not himo:
        return
    p = V(0, -.30, 7.15)
    for q in range(7):
        a = 2 * math.pi * q / 6 if q < 6 else 0
        o = p + (V(math.cos(a) * .22, math.sin(a) * .16, .06) if q < 6 else V(0, -.05, .12))
        l = 2.7 + (q * 5 % 4) * .42 if q < 6 else 3.6
        col = rope(HOSHI7[q] if q < 6 else (0x9298A8, 0xE8ECF6, 0xFFFFFF), pitch=.42, tone=.54 if q < 6 else .66)
        h = m.bone(f'{b.name}_himo{q}', b.name, tuple(o), dyn=dict(stiff=.07, damp=.85, grav=.8, drag=.7, limit=[85, 45, 85]))
        x = math.cos(a) * .35 if q < 6 else 0
        h.tube([tuple(o), tuple(o + V(x * .6, -l * .5, .35)), tuple(o + V(x, -l, .30))], [.15, .15, .12], col, segs=4, n=4, density=5, smooth=False, name='himo')
        if q == 6:                                        # 白い紐だけ、まだ続きがある
            e = o + V(x, -l, .30)
            h2 = m.bone(f'{b.name}_himo7', h.name, tuple(e), dyn=dict(stiff=.06, damp=.86, grav=.8, drag=.7, limit=[85, 45, 85]))
            h2.tube([tuple(e), tuple(e + V(.1, -1.8, .15)), tuple(e + V(0, -3.6, .2))], [.13, .13, .10], col, segs=4, n=4, density=5, smooth=False, name='himo')
        else:
            h.cbox(tuple(o + V(x * .5, -l * .42, .33)), (.42, .38, .42), col, rot=(0, 0, q * 23), density=5, name='musubi')


def nana_saya(m, b, tail=3):
    pad = (.36, .30)
    at = saya(b, NANA, lacquer((0x0B0C12, 0x20222E, 0x6A7088), tone=.36, at=.32), pad=pad, koi=steel(HAIN, tone=.46), kojiri=steel(HAIN, tone=.46), extra=1.0, n=12)
    sageo(m, b, b.name, at, NANA, pad, (0x3A3C48, 0x8A8FA0, 0xD8DCEA), 2.2, side=1, wraps=3, tail=tail)
    rx, ry = NANA.th / 2 + pad[0] + .10, NANA.w0 / 2 + pad[1] + .10
    for q in range(7):                                    # 鞘に結んだ七つの紐
        c = at(6.0 + q * 1.05)
        col = rope(HOSHI7[q], pitch=.42, tone=.52)
        b.tube([tuple(c + V(rx * _C(t), ry * _S(t), .05 * _S(t * 2))) for t in np.linspace(0, 2 * math.pi, 13)], [.17, .17], col, segs=4, n=14, density=5, cap=False, name='musubi')
        b.cbox(tuple(c + V(rx + .10, .25 * (-1) ** q, 0)), (.36, .56, .50), col, rot=(18 * (-1) ** q, 0, 0), density=5, name='musubi')


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9))
def nanashi():
    m = Model('item/nanashi', 7, seed=131, max_size=1024)
    b = m.bone('root')
    t = m.bone('tsuka', 'root')
    nana_tsuka(m, t)
    h = m.bone('ha', 'root')
    habaki(h, NANA, -1.4, 1.0, steel((0x3A3C46, 0x9094A4, 0xF0F3FA), tone=.55))
    NANA.add(h, 22, density=9)
    m.locator('tip', 'root', NANA.at(NANA.L - .1, .3))
    return m


HOLD_NANA = (*HIPS, (6.0, 14.6, 4.0), (-.965, -.25, .06), (.22, -.97, .1))
wear('nanashi_saya', *HOLD_NANA, 131, size=1024)(nana_saya)


@wear('nanashi_osame', *HOLD_NANA, 131, size=1024)
def _nana(m, b):
    nana_saya(m, b)
    nana_tsuka(m, b)


if __name__ == '__main__':
    B.main(sys.argv[1:])
