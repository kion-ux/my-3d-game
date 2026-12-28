"""十指の繰音（七忍夜叉・禄存）と、六体の傀儡の動き。
繰音は走らない。小さな摺り足で、指だけがいつも動いている。何かを打つ時も、打つのは指の先の糸で、腕は合図を出すだけ。
傀儡は、頭と手首と膝の糸で吊られている。先に糸が張り、次に手首、肘、肩、最後に体が付いてくる。踵は地に着かない。糸を切られると、上から順に落ちる。"""
import math

from ..anim import Clip
from ..ken import A, B

TAU = 2 * math.pi
ASHI = dict(foot_r=(2.0, 0, -1.2, 0, 6), foot_l=(-2.0, 0, 1.0, 0, 10), knee_r=(3,), knee_l=(3,))
ASHI2 = dict(foot_r=(2.6, 0, -5.6, 0, 6), foot_l=(-2.8, 0, 4.6, -24, 26), knee_r=(6,), knee_l=(6,))
ASHI3 = dict(foot_l=(-2.6, 0, -5.6, 0, 6), foot_r=(2.8, 0, 4.6, -24, 26), knee_r=(6,), knee_l=(6,))
SOROE = dict(foot_r=(1.7, 0, 0, 0, 4), foot_l=(-1.7, 0, 0, 0, 4), knee_r=(2,), knee_l=(2,))


def te(r=None, l=None):
    """(肩, 肘, 手)。左は左右を返した値で書く"""
    d = {}
    if r:
        d.update(arm_r=r[0], forearm_r=(r[1], 0, 0) if not isinstance(r[1], tuple) else r[1], hand_r=r[2] if len(r) > 2 else (0, 0, 0))
    if l:
        a, f = l[0], l[1] if isinstance(l[1], tuple) else (l[1], 0, 0)
        h = l[2] if len(l) > 2 else (0, 0, 0)
        d.update(arm_l=(a[0], -a[1], -a[2]), forearm_l=(f[0], -f[1], -f[2]), hand_l=(h[0], -h[1], -h[2]))
    return d


AYA = ((30, 0, 12), 74, (-26, 0, 0))                                      # 胸の前で、指を下へ垂らして操る
AYA_H = ((66, 0, 16), 52, (-30, 0, 0))
AYA_L = ((8, 0, 14), 62, (-16, 0, 0))
HIRAKI = ((58, 0, 62), 24, (-30, 0, 0))                                   # 両腕を開いて張る
TEN = ((158, 0, 18), 16, (24, 0, 0))                                      # 天へ
KOSHI = ((14, 0, 4), 92, (-10, 0, -10))
KAMAE = B(-4, -4, 0, 1.4, .3)


def yubi(c, t0, t1, every=3.0, amp=9, arms='rl', base=AYA, seed=0):
    """指先の細かい動きを手首と肘に載せる"""
    n = int((t1 - t0) / every)
    for i in range(n + 1):
        t = t0 + every * i
        for s in arms:
            ph = i * 2.4 + (1.3 if s == 'l' else 0) + seed
            a, f, h = base
            v = (h[0] + amp * math.sin(ph), 0, amp * .5 * math.cos(ph * 1.3))
            g = f + amp * .4 * math.sin(ph * .7 + 1)
            c.set(t, 'inout_sine', **({'hand_r': v, 'forearm_r': (g, 0, 0)} if s == 'r' else {'hand_l': (v[0], 0, -v[2]), 'forearm_l': (g, 0, 0)}))


# ================================================================ 繰音
def kuri_tatsu():
    """立ち姿。両手を帯の前に重ね、指だけが休まない。首を少し傾けて聞いている"""
    c = Clip('player/kuri_tatsu', 96, loop='loop', fade=(8, 8))
    c.set(0, **te(((26, 0, -16), 78, (-14, 0, 0)), ((22, 0, -18), 82, (-14, 0, 0))), **SOROE)
    for i in range(5):
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        c.set(24 * i, 'inout_sine', look=(-3 + a, 4 * z, 7 + 1.5 * a), **B(2 * z, 1 + .7 * a, .8 * a, .3 - .15 * a, 0))
    yubi(c, 0, 96, 4, 7, base=((26, 0, -16), 80, (-14, 0, 0)))
    return c


def kuri_kamae():
    """構え。腰を低く、両手は胸の前。十本の指が、見えない重さを吊っている"""
    c = Clip('player/kuri_kamae', 64, loop='loop', fade=(6, 6))
    c.set(0, **te(AYA, AYA), **ASHI2)
    for i in range(5):
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        c.set(16 * i, 'inout_sine', arm_r=(30 + 9 * a, 0, 12 + 4 * z), arm_l=(30 - 9 * a, 0, -12 + 4 * z), look=(-4, 5 * z, 4 * a), **B(-10 + 6 * a, -8, 2 * a, 3.4 + .5 * z, .5, .5 * a))
    yubi(c, 0, 64, 3.2, 13)
    return c


def kuri_aruku():
    """摺り足。上体は少しも揺れず、羽織の裾だけが遅れる。二歩で 20 tick"""
    c = Clip('player/kuri_aruku', 20, loop='loop', fade=(5, 5), speed=1.0)
    c.set(0, **te(AYA, AYA), look=(-3, 0, 2), knee_r=(4,), knee_l=(4,))
    for i in range(5):
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        c.set(5 * i, 'inout_sine', **B(4 * z, -7, 0, 2.2 + .15 * abs(z), .2))
    yubi(c, 0, 20, 2.5, 9)
    n = 12
    for i in range(n + 1):
        t = 20 * i / n
        for s, ph in (('r', 0), ('l', .5)):
            u = (i / n + ph) % 1
            if u < .58:
                z, y, r = -4.6 + 9.2 * u / .58, 0, 0
            else:
                w = (u - .58) / .42
                z, y, r = 4.6 - 9.2 * (w * w * (3 - 2 * w)), .7 * math.sin(math.pi * w), -10 * math.sin(math.pi * w)
            c.set(t, 'linear', **{'foot_' + s: ((1.6 if s == 'r' else -1.6), y, z, r, 4)})
    c.ev([0, 'sound:yasha.kuri.ashi@foot_r'], [10, 'sound:yasha.kuri.ashi@foot_l'])
    return c


def kuri_rei():
    """礼。両膝をついて三つ指をつき、深く。頭が上がる時には、もう糸が張っている"""
    c = Clip('player/kuri_rei', 60, fade=(5, 6))
    HZ = dict(foot_r=(2.0, 0, 3.4, -66, 4), foot_l=(-2.0, 0, 3.4, -66, 4), knee_r=(8,), knee_l=(8,))
    c.set(0, **te(((26, 0, -16), 78), ((22, 0, -18), 82)), look=(-3, 0, 4), **SOROE, **B(0, 0, 0, .3, 0))
    c.set(12, 'inout_sine', **te(((34, 0, 0), 40), ((34, 0, 0), 40)), look=(0, 0, 0), **HZ, **B(0, -8, 0, 7.2, -1.0))
    c.set(22, 'inout_sine', **te(((78, 0, -8), 14, (-40, 0, 0)), ((78, 0, -8), 14, (-40, 0, 0))), look=(-44, 0, 0), **B(0, -62, 0, 8.2, -2.0))
    c.set(34, 'inout_sine', **te(((80, 0, -8), 12, (-40, 0, 0)), ((80, 0, -8), 12, (-40, 0, 0))), look=(-50, 0, 0), **B(0, -66, 0, 8.4, -2.2))
    c.set(46, 'out_cubic', **te(((40, 0, 22), 60, (-20, 0, 0)), ((40, 0, 22), 60, (-20, 0, 0))), look=(4, 0, 8), **HZ, **B(0, -6, 0, 6.6, -1.0))
    c.set(60, 'inout_sine', **te(AYA, AYA), look=(-4, 5, 0), **ASHI2, **B(-10, -8, 0, 3.4, .5))
    c.ev([24, 'sound:yasha.kuri.rei'], [46, 'sound:yasha.kuri.itohari'])
    return c


def uchi(name, h, L, W, H, F, feet=(ASHI2, ASHI3), end=None, look=(-4, 0, 0), ev=(), fade=(3, 5)):
    """一打の組み立て。W 溜め / H 糸が当たる / F 行き過ぎ。(右手, 左手, 体)。腰→胸→腕→手首の順に遅れて走る"""
    c = Clip('player/' + name, L, fade=fade)
    e = end or (AYA, AYA, B(-10, -8, 0, 3.4, .5))
    c.set(0, look=look, **te(*e[:2]), **e[2], **feet[0])
    t1 = h * .58
    c.set(t1, 'out_cubic', **te(*W[:2]), **W[2])
    c.set(t1 + (h - t1) * .35, 'inout_sine', **te(*W[:2]), **{k: v for k, v in W[2].items()})
    for k, dt in (('hips', -1.4), ('hips_pos', -1.4), ('torso', -1.0), ('chest', -.6)):
        c.set(max(t1 + .5, h + dt), 'out_quart', **{k: H[2][k]})
    c.set(h, 'out_expo', **te(*H[:2]))
    c.set(h - .6, 'out_quad', **feet[1])
    c.set(h + 3.0, 'out_cubic', **te(*F[:2]), **F[2])
    c.set(h + 5.5, 'inout_sine', **te(*F[:2]), **F[2])
    c.set(L, 'inout_sine', **te(*e[:2]), **e[2], look=look, **feet[0])
    c.ev([max(0, h - 5), 'sound:yasha.kuri.itohari'], [h - 1, 'sound:yasha.kuri.furu'], *ev)
    return c


def kuri_harai():
    """右から左へ、五本の糸で薙ぐ"""
    return uchi('kuri_harai', 11, 28, (((62, 0, 88), 20, (0, 40, 0)), AYA_L, B(-52, -4, -4, 4.4, .2)), (((78, 0, 8), 6, (-10, 0, 0)), AYA_L, B(12, -12, 2, 4.6, 2.0)), (((70, 0, -44), 22, (-20, -30, 0)), ((10, 0, 34), 30), B(50, -10, 6, 4.0, 2.2)))


def kuri_kaesu():
    """返す手で、左から"""
    return uchi('kuri_kaesu', 10, 27, (AYA_L, ((62, 0, 88), 20, (0, 40, 0)), B(52, -4, 4, 4.4, .2)), (AYA_L, ((78, 0, 8), 6, (-10, 0, 0)), B(-12, -12, -2, 4.6, 2.0)), (((10, 0, 34), 30), ((70, 0, -44), 22, (-20, -30, 0)), B(-50, -10, -6, 4.0, 2.2)), feet=(ASHI3, ASHI2))


def kuri_oroshi():
    """両手を頭の上から打ち下ろす。十本が一度に落ちる"""
    return uchi('kuri_oroshi', 13, 32, (((160, 0, 14), 34, (30, 0, 0)), ((160, 0, 14), 34, (30, 0, 0)), B(0, 16, 0, .8, -.8)), (((70, 0, 6), 6, (-40, 0, 0)), ((70, 0, 6), 6, (-40, 0, 0)), B(0, -26, 0, 5.4, 2.4)), (((34, 0, 10), 8, (-30, 0, 0)), ((34, 0, 10), 8, (-30, 0, 0)), B(0, -38, 0, 6.6, 2.8)), look=(-8, 0, 0))


def kuri_tsuki():
    """右の五指を揃えて突き出す。糸が針になる"""
    return uchi('kuri_tsuki', 12, 28, (((40, 0, 30), 110, (20, 0, 0)), ((70, 0, 6), 10, (-10, 0, 0)), B(-48, -2, 0, 4.4, -.4)), (((90, 0, 2), 0, (-4, 0, 0)), ((-10, 0, 26), 60), B(26, -14, 0, 5.0, 3.6)), (((88, 0, 4), 4, (-10, 0, 0)), ((-20, 0, 30), 60), B(32, -16, 0, 5.2, 3.8)))


def kuri_hiku():
    """張った糸を、体ごと後ろへ引く。引かれた物が背から来る"""
    return uchi('kuri_hiku', 14, 32, (((92, 0, 16), 4, (-10, 0, 0)), ((92, 0, 16), 4, (-10, 0, 0)), B(0, -22, 0, 4.0, 3.0)), (((44, 0, 40), 112, (20, 0, 0)), ((44, 0, 40), 112, (20, 0, 0)), B(0, 14, 0, 4.8, -2.4)), (((30, 0, 52), 118, (24, 0, 0)), ((30, 0, 52), 118, (24, 0, 0)), B(0, 20, 0, 4.4, -2.8)), feet=(ASHI2, ASHI2))


def kuri_ashi():
    """しゃがみながら、地を這う糸で足を払う"""
    return uchi('kuri_ashi', 13, 32, (((30, 0, 80), 10, (0, 30, 0)), ((40, 0, 30), 70), B(-60, -8, -8, 5.6, 0)), (((40, 0, 10), 0, (-30, 0, 0)), ((30, 0, 40), 60), B(6, -34, 2, 9.6, 1.8)), (((40, 0, -40), 14, (-30, 0, 0)), ((20, 0, 54), 40), B(54, -34, 8, 9.2, 1.8)), look=(-14, 0, 0))


def kuri_mawari():
    """一回りして、裾と糸を一緒に広げる"""
    c = uchi('kuri_mawari', 15, 34, (((40, 0, -40), 70), ((40, 0, -40), 70), B(-40, 0, 0, 3.0, 0)), (HIRAKI, HIRAKI, B(0, -6, 0, 4.4, .8)), (HIRAKI, HIRAKI, B(24, -4, 0, 4.0, .8)), feet=(SOROE, SOROE))
    c.set(0, root=(0, 0, 0))
    c.set(6, 'in_quad', root=(0, -30, 0))
    c.set(18, 'out_cubic', root=(0, 330, 0))
    c.set(22, 'inout_sine', root=(0, 360, 0))
    return c


# ---- 返しと遠間
def kuri_itobarai():
    """弾かれた手を、そのまま払い返す"""
    return uchi('kuri_itobarai', 9, 30, (((70, 0, -46), 60, (-20, 0, 0)), ((20, 0, 30), 60), B(46, 0, 0, 4.0, -.8)), (((82, 0, 40), 4, (0, 20, 0)), ((10, 0, 40), 50), B(-16, -10, 0, 4.8, 1.8)), (((60, 0, 92), 10, (0, 30, 0)), ((0, 0, 44), 40), B(-54, -6, -4, 4.2, 1.6)))


def kuri_migawari():
    """身代わり。指を鳴らし、自分の居た所へ傀儡を落とす。体は糸に引かれて後ろへ飛ぶ"""
    c = Clip('player/kuri_migawari', 26, fade=(2, 5))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **KAMAE)
    c.set(3, 'out_quad', **te(((90, 0, -10), 70, (30, 0, 0)), ((60, 0, 40), 60)), **B(10, 8, 0, 2.0, -1.0))
    c.set(6, 'out_expo', **te(((150, 0, 30), 10), ((150, 0, 30), 10)), look=(10, 0, 0), **B(0, 26, 0, -1.5, -2.0), foot_r=(1.6, 3.6, -3.0, -40, 0), foot_l=(-1.6, 2.8, -1.0, -40, 0))
    c.set(16, 'inout_sine', **te(((130, 0, 40), 20), ((130, 0, 40), 20)), look=(4, 0, 0), **B(0, 18, 0, -1.0, -1.2), foot_r=(1.8, 2.4, 1.0, -40, 0), foot_l=(-1.8, 3.0, 2.0, -40, 0))
    c.set(26, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **B(-10, -8, 0, 3.4, .5))
    c.ev([3, 'sound:yasha.kuri.yubi'], [6, 'sound:yasha.kuri.itohari'])
    return c


def kuri_tsuri():
    """糸吊り。相手の手首に掛けた糸を、つまんで持ち上げる"""
    c = Clip('player/kuri_tsuri', 46, fade=(3, 6))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **KAMAE)
    c.set(7, 'out_cubic', **te(((96, 0, 10), 4, (-20, 0, 0)), KOSHI), **B(20, -12, 0, 4.0, 1.6))
    c.set(11, 'inout_sine', **te(((92, 0, 10), 10, (-30, 0, 0)), KOSHI), **B(18, -10, 0, 4.0, 1.4))
    c.set(15, 'out_back', **te(((150, 0, 20), 26, (10, 0, 0)), KOSHI), look=(8, 0, 6), **B(-8, 10, 0, 1.6, -.4))
    for i in range(5):
        c.set(19 + 4 * i, 'inout_sine', arm_r=(150 + 5 * (-1) ** i, 0, 20 + 4 * (i % 2)))
    c.set(46, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0), **B(-10, -8, 0, 3.4, .5))
    c.ev([6, 'sound:yasha.kuri.furu'], [13, 'sound:yasha.kuri.itohari'])
    return c


def kuri_furiko():
    """傀儡振り。両手で弧を描いて、吊った傀儡を大きく振り下ろす"""
    c = Clip('player/kuri_furiko', 48, fade=(4, 6))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **KAMAE)
    c.set(12, 'inout_sine', **te(((130, 0, 70), 20), ((100, 0, -40), 40)), look=(4, -14, 0), **B(-54, 10, -10, 3.0, -1.0))
    c.set(17, 'inout_sine', **te(((140, 0, 72), 20), ((108, 0, -40), 40)), look=(4, -16, 0), **B(-58, 12, -12, 3.0, -1.2))
    c.set(25, 'in_quad', **te(((66, 0, 10), 10), ((60, 0, 20), 30)), look=(-6, 0, 0), **B(0, -16, 0, 5.6, 1.4))
    c.set(31, 'out_cubic', **te(((100, 0, -46), 30), ((120, 0, 70), 16)), look=(2, 12, 0), **B(56, 4, 10, 3.6, 1.0))
    c.set(48, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0), **B(-10, -8, 0, 3.4, .5))
    c.ev([10, 'sound:yasha.kuri.itohari'], [23, 'sound:yasha.kuri.furiko'])
    return c


def kuri_utsu():
    """拍子木を打つ。袂から出した二本を、顔の横で"""
    c = Clip('player/kuri_utsu', 24, fade=(3, 4))
    HR, HL = ((100, 0, -22), 70, (0, 0, 0)), ((100, 0, -22), 70, (0, 0, 0))
    c.set(0, **te(AYA, AYA), look=(-2, 0, 4), **SOROE, **B(0, 0, 0, .6, 0))
    c.set(5, 'out_cubic', **te(((104, 0, 30), 60), ((104, 0, 30), 60)), **B(0, 6, 0, .4, -.4))
    c.set(8, 'in_expo', **te(HR, HL), **B(0, -3, 0, .9, .3))
    c.set(11, 'out_cubic', **te(((104, 0, 4), 64), ((104, 0, 4), 64)), **B(0, 0, 0, .6, 0))
    c.set(24, 'inout_sine', **te(AYA, AYA), look=(-2, 0, 4), **SOROE, **B(0, 0, 0, .6, 0))
    c.ev([8, 'sound:yasha.kuri.ki'])
    return c


def kuri_ayatsuru():
    """まぎれている間の、指だけの動き。歩みはそのまま、両手の先だけが糸を手繰る。黒衣の中でこれをするのは本人だけ"""
    c = Clip('player/kuri_ayatsuru', 44, fade=(5, 6))
    c.set(0, **te(AYA, AYA), look=(-10, 0, 4))
    yubi(c, 2, 42, 2.5, 20)
    c.set(44, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0))
    return c


# ---- 大技
def kuri_ayatori():
    """綾取り。両手の間に張った糸を、四度掛け替える。川・舟・箒・橋"""
    c = Clip('player/kuri_ayatori', 128, fade=(5, 6))
    K = [(((64, 0, 6), 62, (0, 0, 0)), ((64, 0, 6), 62, (0, 0, 0)), B(0, -4, 0, 2.4, .3)), (((92, 0, 26), 40, (0, 0, 30)), ((50, 0, 26), 70, (0, 0, -30)), B(10, 0, 8, 2.6, .2)),
         (((50, 0, 26), 70, (0, 0, -30)), ((110, 0, 20), 30, (0, 0, 30)), B(-14, 2, -8, 2.6, .2)), (((86, 0, 56), 20, (0, 40, 0)), ((86, 0, 56), 20, (0, 40, 0)), B(0, 6, 0, 1.4, -.2))]
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI, **KAMAE)
    for i, (r, l, b) in enumerate(K):
        t = 10 + 27 * i
        c.set(t, 'out_back', **te(((r[0][0] - 10, 0, r[0][2] - 18), r[1] + 20), ((l[0][0] - 10, 0, l[0][2] - 18), l[1] + 20)), **b)
        c.set(t + 6, 'out_back', **te(r, l), look=(-6 + 3 * (i % 2), (-1) ** i * 6, (-1) ** i * 5))
        c.set(t + 17, 'inout_sine', **te(r, l), **b)
        c.set(t + 20, 'out_expo', **te(((r[0][0], 0, r[0][2] + 20), max(0, r[1] - 26)), ((l[0][0], 0, l[0][2] + 20), max(0, l[1] - 26))), **B(0, 10, 0, 2.0, -.6))
        c.ev([t + 2, 'sound:yasha.kuri.yubi'], [t + 6, 'sound:yasha.kuri.itohari'])
    c.set(128, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0), **B(-10, -8, 0, 3.4, .5))
    return c


def kuri_maku():
    """幕引き。舞台の端の幕を両手でつかみ、小走りに引いて行く"""
    c = Clip('player/kuri_maku', 60, loop='hold', fade=(4, 6))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **KAMAE)
    c.set(10, 'out_cubic', **te(((120, 0, 60), 20), ((110, 0, -30), 30)), look=(2, -20, 0), **B(-60, 4, -6, 2.6, -.6))
    c.set(18, 'inout_sine', **te(((126, 0, 64), 16), ((114, 0, -34), 26)), look=(2, -24, 0), **B(-66, 6, -8, 2.6, -.8))
    c.set(28, 'out_quart', **te(((112, 0, -40), 24), ((120, 0, 64), 16)), look=(0, 16, 0), **B(62, -4, 8, 3.8, 1.4))
    c.set(60, 'inout_sine', **te(((108, 0, -38), 26), ((116, 0, 60), 18)), look=(0, 12, 0), **B(56, -4, 6, 3.4, 1.2))
    c.ev([20, 'sound:yasha.kuri.maku'])
    return c


def kuri_hayagawari():
    """早替わり。袖で顔を隠して一回り。回り切った時には、別の誰か"""
    c = Clip('player/kuri_hayagawari', 30, fade=(3, 5))
    c.set(0, root=(0, 0, 0), **te(AYA, AYA), look=(-4, 0, 0), **SOROE, **B(0, 0, 0, .6, 0))
    c.set(7, 'out_cubic', root=(0, -24, 0), **te(((100, 0, -40), 84), ((60, 0, -30), 90)), look=(-12, 0, 0), **B(0, -6, 0, 3.6, 0))
    c.set(19, 'inout_cubic', root=(0, 384, 0), **te(((104, 0, -40), 84), ((64, 0, -30), 90)), **B(0, -4, 0, 2.2, 0))
    c.set(24, 'out_back', root=(0, 360, 0), **te(HIRAKI, HIRAKI), look=(4, 0, 6), **B(0, 10, 0, .4, -.2))
    c.set(30, 'inout_sine', root=(0, 360, 0), **te(((20, 0, 20), 30), ((20, 0, 20), 30)), look=(-2, 0, 3), **B(0, 0, 0, .6, 0))
    c.ev([7, 'sound:yasha.kuri.furu'], [18, 'sound:yasha.kuri.ki'])
    return c


def kuri_naraku():
    """奈落。片足を上げて舞台を踏み抜く。踏むたびに、どこかの床が落ちる"""
    c = Clip('player/kuri_naraku', 96, fade=(4, 6))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI, **KAMAE)
    for i in range(4):
        t, r = 8 + 20 * i, i % 2 == 0
        up, dn = ('r', 'l') if r else ('l', 'r')
        s = 1 if r else -1
        c.set(t, 'out_cubic', **{'foot_' + up: (s * 3.4, 6.6, -4.6, 10, 12)}, **te(((70, 0, 50), 60), ((70, 0, 50), 60)), **B(s * 14, 8, -s * 8, 1.0, -.4))
        c.set(t + 6, 'in_quart', **{'foot_' + up: (s * 3.6, 0, -4.2, 0, 16)}, **te(((40, 0, 40), 30, (-40, 0, 0)), ((40, 0, 40), 30, (-40, 0, 0))), **B(s * 6, -14, s * 3, 5.8, .8))
        c.set(t + 12, 'inout_sine', **{'foot_' + up: (s * 3.0, 0, -2.4, 0, 14), 'foot_' + dn: (-s * 2.6, 0, 1.6, 0, 16)}, **B(0, -8, 0, 4.0, .4))
        c.ev([t + 6, 'sound:yasha.kuri.fumu'])
    c.set(96, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **B(-10, -8, 0, 3.4, .5))
    return c


def kuri_ten():
    """天の十指。両手を高く上げ、降りてくる大きな手に、自分の指を重ねる"""
    c = Clip('player/kuri_ten', 200, loop='hold', fade=(6, 8))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **SOROE, **B(0, -4, 0, 1.4, 0))
    c.set(16, 'inout_sine', **te(((40, 0, -14), 100), ((40, 0, -14), 100)), look=(-26, 0, 0), **B(0, -14, 0, 3.4, .4))
    c.set(40, 'inout_cubic', **te(TEN, TEN), look=(36, 0, 0), **B(0, 18, 0, .2, -.6))
    for i in range(20):
        a = math.sin(i * 1.7)
        c.set(48 + 7 * i, 'inout_sine', arm_r=(158 + 6 * a, 0, 18 + 5 * a), arm_l=(158 - 6 * a, 0, -18 + 5 * a), look=(30 + 6 * a, 4 * a, 0), **B(3 * a, 16 + 2 * a, 2 * a, .4, -.5))
    yubi(c, 40, 196, 3, 18, base=TEN)
    c.set(200, 'inout_sine', **te(TEN, TEN))
    c.ev([38, 'sound:yasha.kuri.itohari'])
    return c


def kuri_te_utsu():
    """上げた両手を、ぱんと打ち合わせる（天の手と一緒に）"""
    c = Clip('player/kuri_te_utsu', 40, fade=(3, 6))
    c.set(0, **te(TEN, TEN), look=(30, 0, 0), **SOROE, **B(0, 16, 0, .4, -.5))
    c.set(9, 'out_cubic', **te(((120, 0, 84), 10), ((120, 0, 84), 10)), look=(10, 0, 0), **B(0, 14, 0, 1.0, -.6))
    c.set(15, 'inout_sine', **te(((122, 0, 88), 10), ((122, 0, 88), 10)), **B(0, 16, 0, 1.0, -.8))
    c.set(18, 'in_expo', **te(((94, 0, -14), 22), ((94, 0, -14), 22)), look=(-6, 0, 0), **B(0, -14, 0, 3.0, 1.0))
    c.set(26, 'inout_sine', **te(((92, 0, -13), 24), ((92, 0, -13), 24)), **B(0, -10, 0, 2.6, .8))
    c.set(40, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **B(-10, -8, 0, 3.4, .5))
    c.ev([18, 'sound:yasha.kuri.ki'])
    return c


def kuri_kuzure():
    """糸が切れた。膝から落ち、両手の糸の端を見つめる"""
    c = Clip('player/kuri_kuzure', 64, loop='hold', fade=(2, 8))
    HZ = dict(foot_r=(2.6, 0, 3.8, -60, 10), foot_l=(-2.4, 0, 1.4, -20, 14), knee_r=(10,), knee_l=(14,))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **KAMAE)
    c.set(4, 'out_expo', **te(((120, 0, 50), 20), ((120, 0, 50), 20)), look=(16, 0, 10), **B(8, 20, 6, 1.4, -1.6))
    c.set(14, 'in_quad', **te(((20, 0, 20), 30), ((20, 0, 20), 30)), look=(-10, 0, 0), **HZ, **B(-6, -16, -4, 8.0, .2))
    c.set(24, 'out_cubic', **te(((44, 0, -4), 70, (10, 0, 0)), ((44, 0, -4), 70, (10, 0, 0))), look=(-30, 0, 6), **B(0, -24, 0, 8.6, .2))
    for i in range(5):
        c.set(30 + 7 * i, 'inout_sine', **B(0, -24 + 1.6 * (i % 2), 0, 8.6 - .3 * (i % 2), .2))
    c.ev([2, 'sound:yasha.kuri.kireru'], [14, 'sound:yasha.kuri.hiza'])
    return c


def kuri_miageru():
    """段の変わり目。頭巾の垂れに指をかけ、ゆっくり跳ね上げる"""
    c = Clip('player/kuri_miageru', 80, fade=(6, 8))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **ASHI, **KAMAE)
    c.set(18, 'inout_sine', **te(((60, 0, -10), 100, (10, 0, 0)), KOSHI), look=(-26, 0, -4), **B(6, -10, 0, 1.4, .2))
    c.set(34, 'inout_sine', **te(((88, 0, -16), 112, (20, 0, 0)), KOSHI), look=(-22, 0, -4), **B(8, -8, 0, 1.2, .2))
    c.set(42, 'out_expo', **te(((150, 0, 20), 60, (30, 0, 0)), KOSHI), look=(10, 0, 8), **B(-6, 10, 0, .4, -.4))
    c.set(58, 'inout_sine', **te(((144, 0, 24), 56, (20, 0, 0)), KOSHI), look=(4, 0, 10), **B(-4, 6, 0, .4, -.3))
    c.set(80, 'inout_sine', **te(AYA, AYA), look=(-4, 5, 0), **ASHI2, **B(-10, -8, 0, 3.4, .5))
    c.ev([40, 'sound:yasha.kuri.furu'])
    return c


def kuri_warau():
    """袖で口元を隠して、くすりと笑う"""
    c = Clip('player/kuri_warau', 46, fade=(5, 6))
    c.set(0, **te(AYA, AYA), look=(-4, 0, 0), **SOROE, **B(0, 0, 0, .6, 0))
    c.set(9, 'inout_sine', **te(((72, 0, -30), 118, (0, 0, 0)), KOSHI), look=(-8, 8, 10), **B(12, -4, 3, .8, 0))
    for i in range(5):
        c.set(13 + 4 * i, 'inout_sine', **B(12, -4 - 2.4 * (i % 2), 3, .8 + .35 * (i % 2), 0))
    c.set(46, 'inout_sine', **te(AYA, AYA), look=(-4, 0, 0), **ASHI2, **B(-10, -8, 0, 3.4, .5))
    c.ev([11, 'sound:yasha.kuri.warau'])
    return c


def kuri_ichi():
    """最後の一糸。右手の小指に残った一本だけを、静かに引く"""
    c = Clip('player/kuri_ichi', 120, loop='hold', fade=(8, 8))
    c.set(0, **te(((20, 0, 20), 30), ((20, 0, 20), 30)), look=(-14, 0, 0), **SOROE, **B(0, -4, 0, .6, 0))
    c.set(24, 'inout_sine', **te(((82, 0, 6), 24, (-20, 0, 0)), ((10, 0, 12), 40)), look=(-2, 0, 5), **B(16, -4, 0, .8, .2))
    for i in range(12):
        c.set(32 + 7.5 * i, 'inout_sine', arm_r=(82 + 1.6 * (-1) ** i, 0, 6), **B(16 + (i % 2), -4, 0, .8, .2))
    return c


def kuri_wakare():
    """別れ。糸を一本ずつ指から外して枠に巻き、頭巾を取って、また三つ指をつく"""
    c = Clip('player/kuri_wakare', 130, loop='hold', fade=(8, 8))
    c.set(0, **te(((44, 0, -4), 70), ((44, 0, -4), 70)), look=(-30, 0, 6), **SOROE, **B(0, -16, 0, 1.6, .2))
    for i in range(6):
        a = i * math.pi / 2
        c.set(10 + 7 * i, 'inout_sine', arm_r=(60 + 14 * math.sin(a), 0, -14 + 12 * math.cos(a)), forearm_r=(78, 0, 0), arm_l=(52, 0, 6), forearm_l=(74, 0, 0), look=(-24, 0, 5), **B(0, -8, 0, 1.0, 0))
    c.set(60, 'inout_sine', **te(((26, 0, -16), 78), ((22, 0, -18), 82)), look=(-2, 0, 6), **B(0, 2, 0, .4, 0))
    HZ = dict(foot_r=(2.0, 0, 3.4, -66, 4), foot_l=(-2.0, 0, 3.4, -66, 4), knee_r=(8,), knee_l=(8,))
    c.set(84, 'inout_sine', **te(((34, 0, 0), 40), ((34, 0, 0), 40)), look=(0, 0, 0), **HZ, **B(0, -8, 0, 7.2, -1.0))
    c.set(100, 'inout_sine', **te(((78, 0, -8), 14, (-40, 0, 0)), ((78, 0, -8), 14, (-40, 0, 0))), look=(-46, 0, 0), **B(0, -62, 0, 8.2, -2.0))
    c.set(130, 'inout_sine', **te(((80, 0, -8), 12, (-40, 0, 0)), ((80, 0, -8), 12, (-40, 0, 0))), look=(-50, 0, 0), **B(0, -65, 0, 8.4, -2.2))
    c.ev([12, 'sound:yasha.kuri.maki'], [100, 'sound:yasha.kuri.rei'])
    return c


# ================================================================ 傀儡
TSURI = dict(foot_r=(2.0, 1.0, .6, -36, 8), foot_l=(-2.0, 1.0, .2, -36, 8), knee_r=(10,), knee_l=(10,))                    # 踵の浮いた、吊られた足


def ito_kick(c, t, k=1.0):
    """糸が張って、体が跳ね上がる"""
    c.set(t, 'out_back', hips_pos=A(0, 1.6 * k, 0))


def kugutsu_tatsu():
    """吊られて立つ。首が据わらず、右の手首だけが少し高い"""
    c = Clip('player/kugutsu_tatsu', 80, loop='loop', fade=(6, 6))
    c.set(0, **TSURI, forearm_r=(34, 0, 0), forearm_l=(20, 0, 0))
    for i in range(5):
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        c.set(20 * i, 'inout_sine', arm_r=(18 + 5 * a, 0, 26 + 3 * z), arm_l=(6 - 4 * a, 0, -20 + 3 * z), hand_r=(-40 + 8 * z, 0, 0), hand_l=(-30 - 8 * z, 0, 0), head=(16 + 4 * a, 5 * z, 12 + 5 * a), hips=(0, 4 * z, 3 * a), chest=(-6, 2 * a, -4 * a), hips_pos=(.6 * a, .4 * z, 0))
    return c


def kugutsu_kamae():
    """糸の張った構え。首がすっと立ち、かたかたと小さく震える"""
    c = Clip('player/kugutsu_kamae', 40, loop='loop', fade=(3, 4))
    c.set(0, **TSURI, arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0))
    for i in range(11):
        q = (-1) ** i
        c.set(4 * i, 'linear', head=(-2 + 1.6 * q, 2.0 * q, 0), hand_r=(-10 + 5 * q, 0, 0), hand_l=(-10 - 5 * q, 0, 0), hips_pos=(0, .5 + .25 * q, 0), chest=(-4 + q, 0, q))
    return c


def kugutsu_aruku():
    """糸に運ばれる歩み。爪先が床を引っかく。二歩で 14 tick"""
    c = Clip('player/kugutsu_aruku', 14, loop='loop', fade=(3, 4), speed=1.0)
    c.set(0, arm_r=(50, 0, 34), forearm_r=(58, 0, 0), arm_l=(40, 0, -34), forearm_l=(64, 0, 0), knee_r=(8,), knee_l=(8,))
    for i in range(5):
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        c.set(3.5 * i, 'inout_quad', hips=(-6, 8 * z, 6 * a), chest=(-8, -9 * z, -5 * a), head=(6 * abs(a), 0, 9 * a), hips_pos=(.8 * a, .8 + 1.0 * abs(a), 0), hand_r=(-30 + 20 * a, 0, 0), hand_l=(-30 - 20 * a, 0, 0))
    n = 8
    for i in range(n + 1):
        t = 14 * i / n
        for s, ph in (('r', 0), ('l', .5)):
            u = (i / n + ph) % 1
            z = -5.4 + 10.8 * u / .5 if u < .5 else 5.4 - 10.8 * (u - .5) / .5
            y = .7 if u < .5 else .7 + 3.6 * math.sin(math.pi * (u - .5) / .5)
            c.set(t, 'linear', **{'foot_' + s: ((2.0 if s == 'r' else -2.0), y, z, -34 if u < .5 else -52, 8)})
    c.ev([0, 'sound:yasha.kuri.kata@foot_r'], [7, 'sound:yasha.kuri.kata@foot_l'])
    return c


def kugutsu_kuzure():
    """糸が切れた。手首、肘、膝、腰、最後に頭。木の音を立てて座り込み、動かなくなる"""
    c = Clip('player/kugutsu_kuzure', 60, loop='hold', fade=(1, 6))
    c.set(0, arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), head=(-2, 0, 0), chest=(-4, 0, 0), hips=(0, 0, 0), hips_pos=(0, .5, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0), **TSURI)
    c.set(3, 'out_quad', hand_r=(-70, 0, 0), hand_l=(-70, 0, 0), head=(20, 0, 14))
    c.set(6, 'in_quad', forearm_r=(8, 0, 0), forearm_l=(6, 0, 0), arm_r=(20, 0, 20), arm_l=(10, 0, -16))
    c.set(11, 'in_quad', hips_pos=(0, -9.4, 1.6), hips=(14, 6, 5), chest=(-26, 0, 4), foot_r=(4.4, .4, -7.4, 58, 24), foot_l=(-3.8, .4, -6.0, 50, 30), knee_r=(24,), knee_l=(22,), arm_r=(-14, 0, 24), arm_l=(4, 0, -26))
    c.set(14, 'out_quad', hips_pos=(0, -8.8, 1.6), head=(-10, 0, 6), chest=(-18, 0, 4))
    c.set(18, 'in_quad', hips_pos=(0, -9.6, 1.6), head=(-46, 8, 14), chest=(-32, 0, 6))
    c.set(24, 'out_sine', head=(-40, 8, 12), chest=(-29, 0, 6))
    c.set(30, 'inout_sine', head=(-44, 8, 13), chest=(-31, 0, 6))
    c.set(60, 'linear', head=(-44, 8, 13))
    c.ev([2, 'sound:yasha.kuri.kireru'], [11, 'sound:yasha.kuri.taoreru'], [18, 'sound:yasha.kuri.kata'])
    return c


def kugutsu_okiru():
    """糸が掛け直される。頭から順に吊り上がる"""
    c = Clip('player/kugutsu_okiru', 24, fade=(3, 4))
    c.set(0, hips_pos=(0, -9.6, 1.6), head=(-44, 8, 13), chest=(-31, 0, 6), hips=(14, 6, 5), arm_r=(-14, 0, 24), arm_l=(4, 0, -26), forearm_r=(8, 0, 0), forearm_l=(6, 0, 0), foot_r=(4.4, .4, -7.4, 58, 24), foot_l=(-3.8, .4, -6.0, 50, 30), knee_r=(24,), knee_l=(22,))
    c.set(5, 'out_back', head=(24, 0, 0))
    c.set(11, 'out_back', hips_pos=(0, 2.6, 0), chest=(8, 0, 0), hips=(0, 0, 0), **TSURI)
    c.set(15, 'out_back', arm_r=(90, 0, 50), arm_l=(90, 0, -50), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0))
    c.set(24, 'inout_sine', hips_pos=(0, .5, 0), head=(-2, 0, 0), chest=(-4, 0, 0), arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0))
    c.ev([2, 'sound:yasha.kuri.itohari'], [14, 'sound:yasha.kuri.kata'])
    return c


def musha_oroshi():
    """荒武者。大太刀を頭の真後ろまで担ぎ、かくんと一度止まってから、落とす"""
    c = Clip('player/musha_oroshi', 46, fade=(3, 5))
    AS = dict(foot_r=(4.4, .3, 2.4, -20, 24), foot_l=(-3.6, .2, -4.4, 0, 12), knee_r=(14,), knee_l=(12,))
    c.set(0, arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.set(8, 'out_back', arm_r=(150, 0, 16), forearm_r=(50, 0, 0), arm_l=(140, 0, 6), forearm_l=(60, 0, 0), **AS, **B(-10, 14, 0, -.4, -.8))
    c.set(12, 'linear', **B(-10, 14, 0, -.4, -.8))
    c.set(16, 'out_back', arm_r=(176, 0, 12), forearm_r=(76, 0, 0), arm_l=(166, 0, 10), forearm_l=(84, 0, 0), **B(-14, 24, 0, -1.0, -1.6))
    c.set(20, 'linear', arm_r=(176, 0, 12), arm_l=(166, 0, 10), forearm_r=(76, 0, 0), forearm_l=(84, 0, 0), **B(-14, 24, 0, -1.0, -1.6))
    c.set(23, 'in_quart', arm_r=(62, 0, 0), forearm_r=(6, 0, 0), arm_l=(60, 0, 14), forearm_l=(16, 0, 0), look=(-10, 0, 0), **B(6, -36, 0, 5.8, 3.0), foot_r=(3.4, 0, -5.6, 0, 14))
    c.set(25, 'out_quad', arm_r=(48, 0, 0), arm_l=(46, 0, 14), **B(6, -44, 0, 7.0, 3.2))
    c.set(36, 'linear', arm_r=(48, 0, 0), arm_l=(46, 0, 14), **B(6, -43, 0, 6.8, 3.2))
    c.set(46, 'out_back', arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.ev([4, 'sound:yasha.kuri.kata'], [15, 'sound:yasha.kuri.karakuri'], [21, 'sound:buki.swing_kanabou'], [23, 'fx:core/land_dust@root'])
    return c


def musha_nagi():
    """荒武者の横薙ぎ。体が腰から一回り、独楽のように"""
    c = Clip('player/musha_nagi', 44, fade=(3, 5))
    c.set(0, root=(0, 0, 0), arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.set(10, 'out_back', arm_r=(80, 0, 96), forearm_r=(10, 0, 0), arm_l=(80, 0, 40), forearm_l=(70, 0, 0), **B(-70, 0, -8, 1.6, 0))
    c.set(16, 'linear', root=(0, 0, 0), arm_r=(80, 0, 100), **B(-76, 0, -8, 1.8, 0))
    c.set(26, 'inout_cubic', root=(0, 360, 0), arm_r=(82, 0, 60), arm_l=(74, 0, 34), **B(24, -8, 6, 3.0, .8))
    c.set(34, 'out_sine', root=(0, 376, 0), arm_r=(70, 0, 40), **B(50, -8, 6, 3.0, .8))
    c.set(44, 'inout_sine', root=(0, 360, 0), arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), **B(0, 0, 0, 0, 0))
    c.ev([8, 'sound:yasha.kuri.karakuri'], [18, 'sound:buki.swing_kanabou'])
    return c


def kugutsu_uchi():
    """どの傀儡でも同じ、いちばん短い一打。腕が先に跳ね上がり、体が後から放り込まれる"""
    c = Clip('player/kugutsu_uchi', 28, fade=(2, 5))
    c.set(0, arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.set(5, 'out_back', arm_r=(166, 0, 40), forearm_r=(40, 0, 0), arm_l=(20, 0, -60), forearm_l=(30, 0, 0), look=(6, 0, 10), **B(-34, 14, -6, -1.4, -.6), foot_r=(2.4, 4.4, 2.0, -40, 0), foot_l=(-2.4, 3.0, -1.0, -40, 0))
    c.set(9, 'linear', arm_r=(170, 0, 44), **B(-36, 15, -6, -1.6, -.6))
    c.set(12, 'in_quart', arm_r=(64, 0, -24), forearm_r=(6, 0, 0), arm_l=(-10, 0, -50), look=(-6, 0, 0), **B(34, -24, 6, 4.0, 2.4), foot_r=(3.0, 0, -5.0, 0, 12), foot_l=(-2.8, 0, 3.8, -20, 20))
    c.set(17, 'out_quad', arm_r=(48, 0, -46), **B(44, -28, 8, 4.4, 2.6))
    c.set(28, 'out_back', arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.ev([3, 'sound:yasha.kuri.kata'], [10, 'sound:buki.swing_katana'])
    return c


def hana_mai():
    """花笠。傘を前へ開いて、三度まわる舞。傘の縁が刃になる"""
    c = Clip('player/hana_mai', 62, fade=(4, 5))
    KASA = dict(arm_r=(92, 0, 30), forearm_r=(10, 0, 0), hand_r=(0, 0, 0))
    c.set(0, root=(0, 0, 0), arm_r=(40, 0, 20), forearm_r=(60, 0, 0), arm_l=(30, 0, -30), forearm_l=(60, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.set(10, 'inout_sine', arm_r=(70, 0, -20), forearm_r=(70, 0, 0), arm_l=(120, 0, -60), forearm_l=(30, 0, 0), look=(-6, 0, 14), **B(-30, 8, 10, 1.0, 0))
    c.set(16, 'inout_sine', **B(-34, 8, 12, 1.4, 0))
    c.set(20, 'in_quad', root=(0, 90, 0), **KASA, arm_l=(100, 0, -90), forearm_l=(20, 0, 0), **B(0, -4, 0, 1.0, 0))
    for i in range(5):
        c.set(26 + 6 * i, 'linear', root=(0, 90 + 180 * (i + 1), 0), hips_pos=(0, .8 + 1.2 * (i % 2), 0), arm_r=(92 - 16 * (i % 2), 0, 40), look=(-2, 0, 10 * (-1) ** i))
    c.set(56, 'out_sine', root=(0, 1080, 0), arm_r=(60, 0, 24), forearm_r=(50, 0, 0))
    c.set(62, 'inout_sine', root=(0, 1080, 0), arm_r=(40, 0, 20), forearm_r=(60, 0, 0), arm_l=(30, 0, -30), forearm_l=(60, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.ev([10, 'sound:yasha.kuri.kasa'], [20, 'sound:yasha.kuri.mai'], [32, 'sound:yasha.kuri.mai'], [44, 'sound:yasha.kuri.mai'])
    return c


def kitsune_tobi():
    """白狐。糸に吊られて頭の上を飛び越え、背から二本を交わす"""
    c = Clip('player/kitsune_tobi', 34, fade=(2, 4))
    c.set(0, arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.set(5, 'out_cubic', arm_r=(-30, 0, 30), arm_l=(-30, 0, -30), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0), **B(0, -30, 0, 6.0, .6))
    c.set(9, 'out_expo', arm_r=(150, 0, 60), arm_l=(150, 0, -60), **B(0, 24, 0, -2, 0), foot_r=(2.0, 5.0, 2.0, -50, 0), foot_l=(-2.0, 3.4, 4.0, -50, 0))
    c.set(17, 'inout_sine', arm_r=(120, 0, 90), arm_l=(120, 0, -90), look=(-30, 0, 0), **B(0, -16, 0, -3, 0), foot_r=(2.4, 7.0, -1.0, 10, 0), foot_l=(-2.4, 7.0, -1.0, 10, 0))
    c.set(22, 'in_quart', arm_r=(80, 0, -30), forearm_r=(10, 0, 0), arm_l=(80, 0, 30), forearm_l=(10, 0, 0), look=(-6, 0, 0), **B(0, -24, 0, 5.0, 2.4), foot_r=(3.0, 0, -5.0, 0, 10), foot_l=(-3.0, 0, 3.6, -20, 20))
    c.set(26, 'out_cubic', arm_r=(60, 0, -60), arm_l=(60, 0, 60), **B(0, -30, 0, 5.6, 2.6))
    c.set(34, 'inout_sine', arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.ev([2, 'sound:yasha.kuri.kon'], [8, 'sound:yasha.kuri.itohari'], [20, 'sound:buki.swing_katana'])
    return c


def okina_suzu():
    """翁。足を踏み、鈴を三度振る。三度目の輪が大きい"""
    c = Clip('player/okina_suzu', 78, fade=(4, 6))
    K = dict(arm_r=(70, 0, 20), forearm_r=(50, 0, 0), arm_l=(40, 0, -26), forearm_l=(70, 0, 0))
    c.set(0, **K, look=(-2, 0, 0), **TSURI, **B(0, -4, 0, .6, 0))
    for i in range(3):
        t, big = 8 + 20 * i, i == 2
        s = (-1) ** i
        c.set(t, 'inout_sine', arm_r=(130 + 20 * big, 0, 30), forearm_r=(30, 0, 0), look=(6, 0, 8 * s), foot_r=(2.6, 4.0 if s > 0 else .4, -2.6, 0, 14), foot_l=(-2.6, .4 if s > 0 else 4.0, -2.6, 0, 14), **B(-10 * s, 8, 6 * s, .4, 0))
        c.set(t + 8, 'in_quart', arm_r=(84, 0, 10), forearm_r=(14, 0, 0), hand_r=(-20, 0, 0), look=(-8, 0, 0), foot_r=(2.6, 0, -2.6, 0, 14), foot_l=(-2.6, 0, -1.0, 0, 14), **B(4 * s, -10, 0, 2.6 + 1.4 * big, .4))
        for j in range(3):
            c.set(t + 10 + 2 * j, 'linear', hand_r=(-20 + 22 * (-1) ** j, 0, 0))
        c.ev([t + 8, 'sound:yasha.kuri.suzu'], [t + 8, 'sound:yasha.kuri.fumu'])
    c.set(78, 'inout_sine', **K, look=(-2, 0, 0), hand_r=(0, 0, 0), **TSURI, **B(0, -4, 0, .6, 0))
    return c


def oni_uchi():
    """赤鬼。金棒を両手で振りかぶり、跳ねて、地面ごと打つ"""
    c = Clip('player/oni_uchi', 54, fade=(3, 6))
    c.set(0, arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.set(9, 'out_back', arm_r=(120, 0, 60), forearm_r=(70, 0, 0), arm_l=(110, 0, -10), forearm_l=(80, 0, 0), **B(-40, 6, -8, 3.6, 0), foot_r=(5.0, 0, 1.4, 0, 26), foot_l=(-5.0, 0, -2.0, 0, 20))
    c.set(18, 'inout_sine', arm_r=(168, 0, 30), forearm_r=(70, 0, 0), arm_l=(160, 0, 0), forearm_l=(80, 0, 0), look=(8, 0, 0), **B(-20, 26, 0, 5.4, -1.0))
    c.set(23, 'out_cubic', **B(-10, 28, 0, -5.0, -1.0), foot_r=(4.4, 5.6, 2.0, -30, 20), foot_l=(-4.4, 5.6, 0, -30, 20))
    c.set(28, 'in_quart', arm_r=(56, 0, 0), forearm_r=(4, 0, 0), arm_l=(54, 0, 10), forearm_l=(14, 0, 0), look=(-12, 0, 0), **B(0, -46, 0, 8.4, 3.0), foot_r=(5.0, 0, -4.0, 0, 20), foot_l=(-5.0, 0, 2.6, -10, 24))
    c.set(31, 'out_quad', **B(0, -42, 0, 7.6, 3.0))
    c.set(42, 'linear', arm_r=(56, 0, 0), arm_l=(54, 0, 10), **B(0, -43, 0, 7.8, 3.0))
    c.set(54, 'out_back', arm_r=(58, 0, 34), forearm_r=(64, 0, 0), arm_l=(44, 0, -34), forearm_l=(70, 0, 0), look=(-2, 0, 0), **TSURI, **B(0, 0, 0, 0, 0))
    c.ev([6, 'sound:yasha.kuri.karakuri'], [20, 'sound:yasha.kuri.oni'], [28, 'fx:core/land_dust@root'])
    return c


def cha_hakobu():
    """茶運び。盆を捧げたまま、床を滑るように進む。首だけが、こくりこくりと動く"""
    c = Clip('player/cha_hakobu', 24, loop='loop', fade=(4, 4), speed=1.0)
    c.set(0, arm_r=(62, 0, -8), forearm_r=(26, 0, 0), hand_r=(10, 0, 0), arm_l=(62, 0, 8), forearm_l=(26, 0, 0), hand_l=(10, 0, 0), knee_r=(2,), knee_l=(2,))
    for i in range(5):
        a = math.sin(i * math.pi / 2)
        c.set(6 * i, 'inout_sine', head=(-10 * abs(a), 0, 0), hips_pos=(0, .25 * abs(a), 0), hips=(0, 3 * a, 0))
    n = 8
    for i in range(n + 1):
        u = i / n
        for s, ph in (('r', 0), ('l', .5)):
            w = (u + ph) % 1
            c.set(24 * u, 'linear', **{'foot_' + s: ((1.5 if s == 'r' else -1.5), .3 if w > .5 else 0, -2.0 + 4.0 * w / .5 if w < .5 else 2.0 - 4.0 * (w - .5) / .5, 0, 2)})
    c.ev([0, 'sound:yasha.kuri.zenmai'])
    return c


def cha_sasu():
    """茶を差し出して、首をかしげる。蓋が、かたかた鳴る"""
    c = Clip('player/cha_sasu', 30, loop='hold', fade=(3, 4))
    c.set(0, arm_r=(62, 0, -8), forearm_r=(26, 0, 0), arm_l=(62, 0, 8), forearm_l=(26, 0, 0), head=(0, 0, 0), **SOROE, **B(0, 0, 0, 0, 0))
    c.set(6, 'out_back', arm_r=(84, 0, -8), forearm_r=(8, 0, 0), arm_l=(84, 0, 8), forearm_l=(8, 0, 0), head=(-14, 0, 20), **B(0, -22, 0, 1.6, .8))
    for i in range(8):
        c.set(9 + 2.5 * i, 'linear', head=(-14, 0, 20 + 3 * (-1) ** i), hand_r=(4 * (-1) ** i, 0, 0), hand_l=(-4 * (-1) ** i, 0, 0))
    c.ev([5, 'sound:yasha.kuri.kata'], [10, 'sound:yasha.kuri.futa'])
    return c


# ================================================================ 得物「十指」（使う人の動き）
def jusshi_tame_hold():
    """両手を前へ開き、指を一本ずつ折る。折るたびに糸が一人へ掛かる"""
    from .clips_weapons import CR, _loop
    c = _loop('jusshi_tame_hold', 24, dict(hips=(0, 0, 0), hips_pos=(0, -5.4, .8), torso=(-6, 0, 0), chest=(-4, 0, 0), **CR('r', (.46, .10, -.86), 46, 34), **CR('l', (.46, .10, -.86), 46, 34), look=(0, 0, 0)), 'neko', fade=(4, 2), sway=.8)
    for i in range(9):
        c.set(3 * i, 'inout_sine', hand_r=(-16 + 12 * math.sin(i * 1.57), 0, 8 * math.cos(i * 1.57)), hand_l=(-16 + 12 * math.cos(i * 1.57), 0, -8 * math.sin(i * 1.57)))
    return c


def jusshi_tame():
    """手繰り: 掛けた糸をいちど緩め、体ごと後ろへ引き、最後に両手を高く吊り上げる"""
    from . import clips_gou as gou
    from .clips_weapons import CR, FP, KG
    L, h = 34, 7
    c = gou.Clip('player/jusshi_tame', L, mask='full', fade=(1, 5), step=.25)
    c.set(0, **{**KG, 'hips': (0, 0, 0), 'hips_pos': (0, -5.4, .8), 'torso': (-6, 0, 0), 'chest': (-4, 0, 0), 'look': (0, 0, 0)}, footw_r=(1,), footw_l=(1,), leg_r=(0, 0, 4), shin_r=(-20, 0, 0), leg_l=(0, 0, -4), shin_l=(-20, 0, 0))
    X = lambda k, s: tuple((v[0] * (1 if s == 'r' else -1), v[1], v[2]) if isinstance(v, tuple) else v for v in FP[k])
    for s in 'rl':
        c.set(0, **CR(s, (.46, .10, -.86), 46, 34))
        c.set(2.4, 'out_quad', **CR(s, (.20, .06, -.97), 12, 40))
        c.set(h, 'in_quart', **CR(s, (.66, -.30, .62), 104, 26))
        c.set(h + 4.5, 'out_back', **CR(s, (.52, .84, -.12), 44, 40))
        c.set(h + 14, 'inout_sine', **CR(s, (.50, .86, -.12), 46, 40))
        c.view(s, [(0, *X('neko', s)), (2.4, *X('tsuki', s), 'out_quad'), (h, *X('tsuki_w', s), 'in_quart'), (h + 4.5, *X('sak_w', s), 'out_cubic'), (h + 14, *X('sak_w', s), 'linear'), (L - 1, *X('neko', s), 'inout_sine')])
    c.set(2.4, 'out_quad', hips_pos=(0, -5.8, -1.6), chest=(-16, 0, 0))
    c.set(h, 'in_quart', hips_pos=(0, -6.6, 2.4), hips=(8, 0, 0), chest=(14, 0, 0), torso=(6, 0, 0))
    c.set(h + 4.5, 'out_cubic', hips_pos=(0, -2.6, .6), hips=(0, 0, 0), chest=(20, 0, 0), torso=(6, 0, 0), look=(12, 0, 0))
    c.set(h + 14, 'inout_sine', hips_pos=(0, -2.8, .6), chest=(18, 0, 0))
    c.set(L, 'inout_sine', **KG, look=(0, 0, 0))
    gou.lift(c)
    c.ev([h, 'hit'], [h, 'fx:core/step_dust@root'], [h - 1, 'sound:yasha.kuri.itohari'])
    c.cam(rot=[[0, 0, 0, 0], [h, 2.4, 0, 0, 'in_quad'], [h + 4, -2.2, 0, 0, 'out_quad'], [L, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [h, 0, -2, 4, 'in_quad'], [L, 0, 0, 0, 'inout_sine']])
    return c


ALL = [kuri_tatsu, kuri_kamae, kuri_aruku, kuri_rei, kuri_harai, kuri_kaesu, kuri_oroshi, kuri_tsuki, kuri_hiku, kuri_ashi, kuri_mawari, kuri_itobarai, kuri_migawari, kuri_tsuri, kuri_furiko, kuri_utsu, kuri_ayatsuru, kuri_ayatori, kuri_maku,
       kuri_hayagawari, kuri_naraku, kuri_ten, kuri_te_utsu, kuri_kuzure, kuri_miageru, kuri_warau, kuri_ichi, kuri_wakare, kugutsu_tatsu, kugutsu_kamae, kugutsu_aruku, kugutsu_kuzure, kugutsu_okiru,
       kugutsu_uchi, musha_oroshi, musha_nagi, hana_mai, kitsune_tobi, okina_suzu, oni_uchi, cha_hakobu, cha_sasu, jusshi_tame_hold, jusshi_tame]


def clips():
    return {f.__name__: f() for f in ALL}
