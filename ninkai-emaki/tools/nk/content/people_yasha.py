"""七忍夜叉だけが身に着ける物。篠突: 雨笠と長蓑。"""
import math

import numpy as np

from ..model import V
from ..paint import *
from . import people_face as F
from .people import part
from .people_armor import solo
from .people_top import ragged, wound

# ---- 篠突の顔: 重く閉じた瞼、外へ流れる眉、片目を通る古傷、濡れた髪筋、こけた頬
F.EYES['shino'] = (['sttq.', 'tooqt', 'KqoqK', 'xKKKx', '.stss'], 6)
F.BLINK['shino'] = (['sttq.', 'tqqqs', 'sttts', 'KKKKx', 's.sts'], 6)
F.EYES['shino_aku'] = (['sttqq', 'toqqs', 'KKKKK', 'KwHiw', '.tIis', '..tt.'], 6)
F.BROWS['shino'] = ['..bBBb', 'BBb...']
F.MOUTHS['shino'] = ['.MMMM.', 's....s']
F.MARKS['shino_kizu'] = F._m((2, '......Tx........'), (3, '......Tx........'), (4, '.....Tx.........'), (10, '....Tx..........'), (11, '....Tx..........'), (12, '...Tx...........'), (13, '...ox...........'))
F.MARKS['shino_kami'] = F._m((0, '...B........B...'), (1, '..bB........Bb..'), (2, '..B........bB...'), (3, '..b........B....'), (4, '.b.........Bb...'), (5, '............BB..'), (6, '.............bB.'),
                             (7, '..............B.'), (8, '..............B.'), (9, '..............b.'), (10, '.............bb.'), (11, '.............b..'))
F.MARKS['shino_hoho'] = F._m((3, '....qttttttq....'), (6, '.......oo.......'), (7, '.......o........'), (8, '......qo.q......'), (9, '......to.t......'), (10, '......to.t......'), (11, 'tq....tsst....qt'),
                             (12, 'stq..t....t..qts'), (13, 'sstqt......tqtss'), (14, 'ssttq......qttss'), (15, 'sssttqqqqqqttsss'))

F_ = lambda a: (abs(math.sin(a)) ** 4.2 + abs(math.cos(a)) ** 4.2) ** (-1 / 4.2)


def _ring(y, r, z=.88, n=16, a0=14, a1=346, jit=0, d=.5):
    return [V(-r * math.sin(a) * F_(a), y - (d if (i + jit) % 2 else 0), -r * math.cos(a) * F_(a) * z + .2) for i, a in enumerate(np.radians(np.linspace(a0, a1, n + 1)))]


@part('outer/yasha_mino', drop=['nawa_ushiro*'])
def x_mino(k):
    """雨に濡れた長蓑。肩は薄く三段、裾は膝まで届き、七枚に裂けて別々に重く揺れる"""
    m = k.m
    k.nomirror = True
    st = lambda s, t=.5, d=2.4: straw('c.straw', seed=s, bind=0, tone=t) + grad(-.20) + hole(ragged(d, 2.4, 3 + s))
    m['chest'].surface([_ring(25.2, 3.3), _ring(24.5, 5.3), _ring(21.6, 6.9, jit=1, d=.9)], st(1, .60), smooth=False, name='mino')
    m['chest'].lathe([(3.3, 25.9), (4.0, 25.3), (3.7, 24.5)], rope('c.cord', along='x', pitch=1.1), center=(0, 0, .2), segs=14, square=.3, name='minoeri')
    m['chest'].surface([_ring(23.0, 6.0), _ring(20.8, 6.7), _ring(17.0, 7.2, jit=1, d=1.0)], st(2, .52), smooth=False, name='mino')
    # 裾: 前二枚・横二枚・後ろ三枚。二節の骨で重く揺れる
    cuts = ((16, 66), (66, 122), (122, 160), (160, 200), (200, 238), (238, 294), (294, 344))
    for q, (a0, a1) in enumerate(cuts):
        am = math.radians((a0 + a1) / 2)
        n = 4 if a1 - a0 > 45 else 3
        long = (4.4, 5.6, 3.4, 2.4, 3.6, 5.2, 4.8)[q]
        p1 = V(-6.4 * math.sin(am) * F_(am), 18.2, -5.4 * math.cos(am) * F_(am) + .2)
        p2 = V(-7.2 * math.sin(am) * F_(am), 11.6, -6.1 * math.cos(am) * F_(am) + .2)
        d = dict(stiff=.30, damp=.74, grav=.6, drag=.42, limit=[26, 10, 18])
        b1 = m.bone(f'mino_{"abcdefg"[q]}_1', 'torso', p1, dyn=dict(d))
        b2 = m.bone(f'mino_{"abcdefg"[q]}_2', b1.name, p2, dyn=dict(d, stiff=.22, limit=[36, 10, 24]))
        g = lambda y, r, j=0, dd=.5: _ring(y, r, n=n, a0=a0 - 2, a1=a1 + 2, jit=j, d=dd)
        b1.surface([g(18.8, 6.3), g(15.4, 6.9), g(11.4, 7.25)], st(5 + q, .49, 1.0), smooth=False, name='mino')
        b2.surface([g(11.9, 7.2), g(8.6, 7.6), g(long, 7.9, q % 2, 1.5)], st(15 + q, .43, 3.0), smooth=False, name='mino')
    # 肩に残る銀の雨の筋（麻緒の結び）
    for s in (1, -1):
        m['chest'].tube([(s * 1.0, 24.6, -3.9), (s * .7, 23.2, -4.6), (s * .5, 20.6, -4.9)], [.22, .24, .16], rope('c.cord', pitch=1.0), segs=5, n=5, name='minohimo')
    m['chest'].cbox((0, 24.3, -4.3), (1.6, .8, .7), rope('c.cord', along='x'), name='minohimo')


@solo('head/yasha_kasa', drop=['hair_top*', 'topknot*'])
def h_kasa(k):
    """雨笠。身の丈より広く見える薄い円盤。前が深く下がり、目元は影に沈む。縁から麻緒が垂れる"""
    h = k.m['head']
    R = 13.0
    lean = dict(rot=(-8, 0, 0), pivot=(0, 32.5, 0))         # 前へ傾ける

    def ami(c):
        """放射と輪で編んだ菅。古びて縁ほど濃く濡れる"""
        r = np.hypot(c.P[..., 0], c.P[..., 2])
        a = np.arctan2(c.P[..., 0], c.P[..., 2])
        c.base('c.straw', .62)
        c.tone += .10 * (np.sin(a * 48) > .3) - .13 * (np.abs((r / 1.55) % 1 - .5) > .40)
        c.tone -= .30 * np.clip((r - 7.2) / 5, 0, 1) ** 1.4
        c.tone += (c.n3(.8, 6) - .5) * .16
    prof = [(.25, 36.2), (1.4, 35.8), (4.6, 34.0), (8.6, 31.9), (R, 30.0)]
    for a in (0, 120, 240):
        h.lathe(prof, L(ami), segs=6, arc=(a, a + 120), smooth=False, name='hat', center=(0, 0, .1), **lean)
        h.lathe([(R, 30.0), (R + .10, 29.72), (R - .3, 29.65), (8.2, 31.4), (4.6, 32.7), (3.6, 32.9)], straw('c.straw', tone=.24, bind=1.8), segs=6, arc=(a, a + 120), smooth=False, name='hatunder', center=(0, 0, .1), **lean)
    h.lathe([(1.7, 35.95), (1.9, 35.6), (1.2, 36.35)], rope('c.cord', along='x'), segs=10, smooth=False, name='hatband', center=(0, 0, .1), **lean)
    for s in (1, -1):
        h.tube([(s * 4.5, 32.4, -.8), (s * 4.5, 27.4, -1.4), (s * 3.0, 24.2, -3.2), (s * .3, 23.4, -4.2)], .17, rope('c.cord'), segs=4, n=6, smooth=False, name='hatcord')
    h.cbox((0, 23.2, -4.3), (.8, .8, .5), rope('c.cord'), name='hatcord')
    # 顎紐の結び余りが胸へ流れる
    b = k.m.bone('kasa_himo_1', 'head', (0, 23.0, -4.4), dyn=dict(stiff=.12, damp=.84, grav=.7, drag=.6, limit=[60, 30, 60]))
    b.tube([(0, 23.0, -4.4), (.2, 20.8, -4.7)], [.17, .14], rope('c.cord'), segs=4, n=3, name='hatcord')


# ================================================================ 大鐘坊
# 笑い皺に埋もれた目、毛虫のような眉、額に撞き胼胝の輪、赤い団子鼻、割れた頬傷、歯の欠けた大口
F.EYES['dai'] = (['.sss.', 'KKKKs', 'qHDwK', 'tqKKq', '.tsst'], 7)
F.BLINK['dai'] = (['.sss.', 'sssss', 'KKKKK', 'q...q', '.tsst'], 7)
F.BROWS['dai'] = ['.BBBBb', 'BBBBBB', 'Bb.bB.']
F.MOUTHS['dai'] = ['mm....mm', 'MTTMTTTM', '.MRRRRM.', '..mMMm..']
F.MARKS['dai_tako'] = F._m((1, '......qttq......'), (2, '.....qtxxtq.....'), (3, '.....txoOxt.....'.replace('O', 'o')), (4, '.....qtxxtq.....'), (5, '......qttq......'))
F.MARKS['dai_hana'] = F._m((9, '......oxxo......'), (10, '.....oxxxxo.....'), (11, '.....txxxxt.....'), (12, '......qttq......'))
F.MARKS['dai_shiwa'] = F._m((6, 't..............t'), (7, 'qt............tq'), (8, 'tq............qt'), (9, 'q.tt........tt.q'), (10, '...qt......tq...'), (11, '....q......q....'))
F.MARKS['dai_kizu'] = F._m((9, '............xo..'), (10, '...........xo...'), (11, '...........xq...'), (12, '..........xo....'))


def _bead(b, p, r, mat, name='juzu'):
    b.lathe([(.02, r), (r * .62, r * .80), (r, r * .28), (r, -r * .28), (r * .62, -r * .80), (.02, -r)], mat, center=tuple(p), segs=7, smooth=False, name=name)


@solo('neck/yasha_juzu')
def n_juzu(k):
    """頭ほどもある木の数珠を襷に。粒は左肩から右の腰へ渡り、前の垂れは歩くたびに腹を打つ。耳には布の栓"""
    m = k.m
    mat = lambda i: lacquer('c.wood', tone=.40 + .06 * (i % 3)) if i % 5 else brass(tone=.46)
    # 首まわり
    R = 1.42
    for i in range(9):
        a = math.radians(-150 + 300 * i / 8 + 180)
        x, z = 5.6 * math.sin(a), 4.2 * math.cos(a)
        _bead(m['chest'], (x, 25.2 - .9 * (1 if z < 0 else 0) - .25 * abs(z), z), R, mat(i))
    # 前へ垂れる二房。三節で揺れる
    for s, dx in ((1, 3.0), (-1, -3.0)):
        prev, p = 'chest', V(dx, 23.2, -4.4)
        for j in range(3):
            q = V(dx * (1 - .30 * (j + 1)), 23.2 - 2.75 * (j + 1), -4.6 - .28 * j)
            b = m.bone(f'juzu_{"r" if s > 0 else "l"}{j}', prev, p, dyn=dict(stiff=.20, damp=.78, grav=.8, drag=.35, limit=[40, 16, 26]))
            _bead(b, (p + q) / 2, 1.5, mat(j + (s > 0)))
            prev, p = b.name, q
        if s > 0:
            b = m.bone('juzu_fusa', prev, p, dyn=dict(stiff=.12, damp=.82, grav=.8, drag=.5, limit=[60, 30, 50]))
            _bead(b, p + V(-.5, -.9, 0), 1.9, brass(tone=.50))
            for q in (-1, 0, 1):
                b.tube([tuple(p + V(-.5 + q * .5, -2.4, 0)), tuple(p + V(-.5 + q * .8, -5.8, -.1 + .2 * q))], [.40, .52], rope('c.cord', along='y', pitch=.9), segs=4, n=3, smooth=False, name='fusa')
    for s in (1, -1):                                               # 耳栓: 丸めた布の端が出ている
        m['head'].cbox((s * 4.45, 28.2, .3), (1.0, 1.6, 1.6), cloth('c.wrap', fold=.8), rot=(12, 0, s * 8), name='mimi')
        m['head'].cbox((s * 4.9, 27.2, .6), (.35, 1.8, .8), cloth('c.wrap', fold=.8, tone=.42), rot=(0, 0, s * 16), name='mimi')


@solo('beard/yasha_dai')
def h_dai(k):
    """鉄の刷毛のような髭。縄で二筋に括り、先に小さな鈴"""
    m = k.m
    h = lambda i: hair('c.beard', .46 + .04 * (i % 3), seed=40 + i, flow=.3)
    b = m['head']
    b.taper((-4.5, 21.6, -5.5), (4.5, 24.5, -2.4), h(1), top=(.96, .86), bottom=(.78, .70), name='beard')
    for s in (1, -1):
        b.box((s * 3.5, 24.0, -4.5), (s * 4.55, 29.0, -.9), h(3), name='whisker') if s > 0 else b.box((-4.55, 24.0, -4.5), (-3.5, 29.0, -.9), h(4), name='whisker')
        b.tube([(s * .3, 25.9, -4.3), (s * 2.0, 25.8, -4.7), (s * 3.9, 24.6, -4.9), (s * 5.4, 25.8, -4.3)], [.26, .46, .44, .05], h(5), segs=5, n=5, smooth=False, name='mustache')
        t = m.bone('hige_r1' if s > 0 else 'hige_l1', 'head', (s * 1.9, 22.4, -4.6), dyn=dict(stiff=.22, damp=.76, grav=.6, drag=.5, limit=[50, 20, 34]))
        t.tube([(s * 1.9, 23.8, -4.4), (s * 2.3, 20.8, -5.4), (s * 2.0, 18.2, -5.2)], [1.75, 1.35, .82], h(6 + (s > 0)), segs=6, n=4, smooth=False, name='beard')
        t.cbox((s * 2.05, 18.6, -5.2), (2.0, 1.0, 2.0), rope('c.cord', along='x'), rot=(6, 0, 0), name='himo')
        u = m.bone('hige_r2' if s > 0 else 'hige_l2', t.name, (s * 2.0, 18.0, -5.2), dyn=dict(stiff=.14, damp=.8, grav=.7, drag=.5, limit=[60, 30, 44]))
        u.tube([(s * 2.0, 18.2, -5.2), (s * 1.9, 16.0, -5.0)], [1.05, .30], h(8), segs=5, n=3, smooth=False, name='beard')
        _bead(u, (s * 1.9, 15.5, -5.0), .78, brass(tone=.60), 'suzu')


@part('outer/yasha_kesa', drop=[])
def x_kesa(k):
    """継ぎ接ぎの大袈裟。左の肩から右の腰へ、分厚い布が幾重にも。裾は前後に重く垂れる"""
    m = k.m
    k.nomirror = True

    def tsugi(seed, d=2.0):
        """色の違う端切れを刺し子で継いだ布"""
        def f(c):
            cloth('c.accent', fold=.55, slant=.5, seed=seed)(c)
            u, v = c.P[..., 0] * .8 + c.P[..., 1] * .6 + c.P[..., 2] * .5, c.P[..., 1] * .8 - c.P[..., 0] * .6
            i, j = np.floor(u / 3.1 + seed), np.floor(v / 2.7 + .5 * np.floor(u / 3.1))
            n = np.abs(np.sin(i * 12.99 + j * 78.23 + seed) * 43758.5) % 1
            c.tone += (n - .5) * .34
            c.fill('c.trim', n > .86, None)
            c.fill('c.cloth2', n < .14, None)
            e = np.minimum(np.abs(u / 3.1 + seed - np.round(u / 3.1 + seed)) * 3.1, np.abs(v / 2.7 - np.round(v / 2.7)) * 2.7)
            c.tone[(e < .22) & (np.floor((u + v) * 2.2) % 2 == 0)] += .26
        return L(f) + hole(ragged(d, 1.3, 3 + seed))
    c, t = m['chest'], m['torso']
    # 肩から腰へ: 三重に折れた帯
    for q, (x0, x1, zf, i) in enumerate(((-4.6, .9, 2.95, 1), (-3.9, 1.7, 3.35, 2), (-3.0, 2.0, 3.72, 3))):
        for s in (-1, 1):
            a, b = sorted((s * (zf - .42), s * zf))
            c.box((x0, 15.4 - q * .6, a), (x1, 26.0 - q * .3, b), tsugi(i, 0) + hem('c.trim', .45, sides='lr', line=False), rot=(0, 0, 31), pivot=(-.6, 19.6, 0), name='kesa')
    c.taper((-6.6, 23.2, -3.6), (-1.6, 25.6, 3.6), tsugi(4, 0), top=(.80, .84), name='kesa')
    # 左肩の垂れ
    b = m.bone('kesa_kata', 'chest', (-6.6, 24.6, 0), dyn=dict(stiff=.34, damp=.72, grav=.6, drag=.4, limit=[14, 8, 24]))
    b.taper((-8.9, 16.6, -3.5), (-6.2, 25.0, 3.5), tsugi(5, 1.4), top=(.55, .82), bottom=(1.05, 1.08), name='kesa')
    # 裾: 前・横・後ろ
    for n, p, a, e, sd in (('mae', (1.2, 13.4, -3.2), (-2.2, 2.6, -3.9), (4.0, 14.4, -3.2), 6), ('yoko', (4.4, 13.2, 0), (3.6, 4.0, -3.0), (4.5, 14.2, 3.2), 7), ('ato', (-.4, 13.4, 3.2), (-3.6, 1.8, 3.2), (3.4, 14.4, 3.9), 8)):
        h = m.bone('kesa_' + n, 'torso', p, dyn=dict(stiff=.26, damp=.76, grav=.7, drag=.4, limit=[34, 10, 18]))
        h.taper(a, e, tsugi(sd, 2.2), bottom=(1.10, 1.2), name='kesa')
    # 腰の荒縄
    for y, r in ((12.6, .95), (13.9, .85)):
        t.lathe([(4.75, y - r), (4.75 + r * .8, y - r * .5), (4.75 + r * .8, y + r * .5), (4.75, y + r)], rope('c.straw', along='x', pitch=1.5, tone=.5), segs=12, square=.62, smooth=False, name='nawa')


@part('gear/yasha_kusari')
def g_kusari(k):
    """鐘を負う鎖。両の肩から脇へ、太い環が二筋"""
    m = k.m
    pts = [V(3.6, 25.4, 2.6), V(3.7, 26.2, 0), V(3.7, 24.8, -3.4), V(4.3, 22.0, -4.0), V(5.0, 19.0, -3.2), V(5.2, 17.6, -.4), V(4.6, 17.2, 2.6)]
    P_ = np.array(pts)
    seg = np.linalg.norm(np.diff(P_, axis=0), axis=1)
    cum = np.r_[0, np.cumsum(seg)]
    n = 13
    for i in range(n):
        d = cum[-1] * (i + .5) / n
        q = V(*(np.interp(d, cum, P_[:, a]) for a in range(3)))
        g = V(*(np.interp(min(d + .4, cum[-1]), cum, P_[:, a]) - np.interp(max(d - .4, 0), cum, P_[:, a]) for a in range(3)))
        g = g / np.linalg.norm(g)
        yaw, pit = math.degrees(math.atan2(g[0], g[2])), math.degrees(math.asin(-g[1]))
        m['chest'].cbox(tuple(q), (1.35, .55, 1.9) if i % 2 else (.55, 1.35, 1.9), steel('c.metal', tone=.50), rot=(pit, yaw, 0), name='kusari')


# ================================================================ 繰音
# 人形のように整った顔。細く笑う目、紅をさした小さな口、目尻の朱。頬の一粒の黒子
F.EYES['kuri'] = (['KKKKs', 'qKKKK', '.sqqs'], 7)
F.BLINK['kuri'] = (['sssss', 'KKKKK', '.sqqs'], 7)
F.EYES['kuri_aku'] = (['.KKKK', 'KHIiK', 'KIiiK', '.wiI.'], 6)
F.BROWS['kuri'] = ['.bBB.']
F.MOUTHS['kuri'] = ['mRRm', '.RR.']
F.MARKS['kuri_beni'] = F._m((6, '.x............x.'), (7, 'x..............x'), (12, '....x...........'))
# 傀儡の顎: 口の両脇から落ちる二本の継ぎ目と、額の割れ
F.MARKS['ningyo'] = F._m((11, '.....o....o.....'), (12, '.....o....o.....'), (13, '.....o....o.....'), (14, '.....o....o.....'), (15, '.....o....o.....'))
F.MARKS['ningyo_hibi'] = F._m((0, '...........K....'), (1, '..........K.....'), (2, '..........KK....'), (3, '...........K....'))
# 隈取: 荒武者の紅の筋。筋の形は自作（目尻から二筋、頬に渦、顎に一文字）
F.MARKS['kuri_kuma'] = F._m((2, '..xx........xx..'), (3, '.xx..........xx.'), (4, 'xx............xx'), (8, 'x..............x'), (9, 'xx............xx'), (10, '.xxx........xxx.'), (11, 'x..xx......xx..x'), (12, 'xx..x......x..xx'), (14, '....xxxxxxxx....'))
F.EYES['karakuri'] = (['KKKKK', 'KwwHK', 'KwKwK', 'KwwwK', '.KKK.'], 6)
F.BLINK['karakuri'] = (['KKKKK', 'sssss', 'KKKKK', 'sssss', '.KKK.'], 6)
F.MOUTHS['ningyo'] = ['.RR.', 'mKKm']
F.MOUTHS['ningyo_araburu'] = ['KKKKKK', 'KTTTTK', 'KRRRRK', '.KKKK.']

STRIPES = ('#17151A', '#B4552C', '#33533C')                                            # 定式幕の三色: 黒・柿・萌葱


def maku(w=1.6, axis=0, seed=0):
    """縦縞の幕。柿・萌葱・黒が同じ幅で繰り返す"""
    def f(c):
        cloth('#2A2624', fold=.35, seed=seed)(c)
        i = np.floor((c.P[..., axis] + (c.P[..., 2] if axis == 0 else 0) * .9) / w).astype(int) % 3
        t = c.tone.copy()
        for j, q in enumerate(STRIPES):
            c.fill(q, i == j, None)
        c.tone[:] = t
    return L(f)


def _usumono(eye=False):
    """薄物。黒い絽の織り。目の高さだけ糸を抜いてあり、そこから瞳の光がのぞく"""
    def f(c):
        cloth('c.cloth2', fold=.42, tone=.40, slant=.1)(c)
        c.tone[(c.iy % 3 == 0)] += .07                                        # 絽の透かし
        c.tone[(c.iy % 3 == 0) & (c.ix % 4 == 1)] += .07
        x, y = np.abs(c.P[..., 0]), c.P[..., 1]
        d = np.hypot(x / 3.6, (y - 27.2) / 4.2)                               # 奥の顔が、ほんのり白い
        c.tone += .13 * np.clip(1.15 - d, 0, 1)
    k_ = L(f)
    return k_ + hole(lambda c: ~((np.abs(c.P[..., 1] - 28.1) < .42) & (np.abs(np.abs(c.P[..., 0]) - 2.0) < 1.35) & (c.ix % 3 != 0))) if eye else k_


def _zukin(k, up):
    """黒衣の頭巾。額の黒塗りの板から顔の前へ絽の垂れ。後ろは二筋に割れた長い垂れで、朱の裏。大きな真鍮の糸針が二本、後ろで斜めに交わる"""
    h = k.m['head']
    mt = lambda s, d=0.: cloth('c.cloth2', fold=.8, seed=s, slant=.35, tone=.45 - d)
    # 頭: 後ろへ少し流れる柔らかい頭巾。上から三段
    h.taper((-4.45, 27.6, -3.4), (4.45, 31.6, 4.5), {'d': None, 'u': None, '*': mt(1)}, top=(.97, .97), name='zukin')
    h.taper((-4.32, 31.5, -3.9), (4.32, 33.2, 4.4), {'d': None, '*': mt(2)}, top=(.74, .74), shift=(0, .7), name='zukin')
    h.taper((-3.1, 33.0, -1.9), (3.1, 34.1, 4.0), {'d': None, '*': mt(3)}, top=(.56, .62), shift=(0, .8), name='zukin')
    for s in (1, -1):                                                         # 頬を包んで、顎へすぼまる
        h.taper((s * 3.85, 23.6, -3.7), (s * 4.55, 31.4, 3.9), mt(4) + hem('c.accent', .4, sides='b', line=False), bottom=(.8, .82), name='zukin') if s > 0 else h.taper((-4.55, 23.6, -3.7), (-3.85, 31.4, 3.9), mt(4) + hem('c.accent', .4, sides='b', line=False), bottom=(.8, .82), name='zukin')
    h.taper((-3.9, 23.8, 3.4), (3.9, 28.4, 4.5), mt(5), bottom=(.82, .9), name='zukin')
    # 額の板。真ん中が少し張り出した三枚
    h.cbox((0, 32.0, -5.35), (4.2, 1.1, 1.0), lacquer('c.lacquer', tone=.44), name='ita')
    for s in (1, -1):
        h.cbox((s * 3.5, 31.95, -4.85), (3.3, 1.0, .9), lacquer('c.lacquer', tone=.44), rot=(0, s * 18, 0), name='ita')
        h.cbox((s * 4.95, 31.9, -4.2), (.55, 1.4, 1.4), brass(tone=.52), rot=(45, 0, 0), name='byou')
        h.cbox((s * 5.2, 31.9, -4.2), (.3, .6, .6), flat('c.accent', .52), rot=(45, 0, 0), name='byou')
    h.cbox((0, 32.0, -5.95), (1.0, 1.0, .35), brass(tone=.60), rot=(0, 0, 45), name='kazari')
    # 糸針 二本
    for s, a in ((1, 34), (-1, -34)):
        o = V(0, 30.2, 5.3 + .35 * (s > 0))
        d = V(math.sin(math.radians(a)), math.cos(math.radians(a)), 0)
        h.tube([tuple(o - d * 8.6), tuple(o - d * 2), tuple(o + d * 6.4)], [.10, .34, .40], brass(tone=.56), segs=6, n=5, name='hari')
        h.torus(tuple(o + d * 7.2), .95, .24, brass(tone=.60), segs=10, ring=4, axis='z', name='hari')
        h.lathe([(.52, -1.0), (.86, -.4), (.86, .5), (.52, 1.1)], rope('c.accent' if s > 0 else 'c.trim', pitch=.5, along='y'), center=tuple(o + d * 3.6), segs=8, smooth=False, name='hari_ito')
        t = k.m.bone('fusa_r' if s > 0 else 'fusa_l', 'head', tuple(o + d * 7.2), dyn=dict(stiff=.07, damp=.84, grav=.7, drag=.6, limit=[80, 40, 80]))
        q = o + d * 7.2
        t.tube([tuple(q - V(0, .8, 0)), tuple(q + V(s * .3, -3.0, .2))], .12, flat('c.accent' if s > 0 else 'c.trim', .5), segs=3, n=2, smooth=False, name='himo')
        t.taper(tuple(q + V(s * .3 - .55, -6.6, -.35)), tuple(q + V(s * .3 + .55, -3.0, .75)), hair('c.accent' if s > 0 else 'c.trim', tone=.52), top=(.5, .5), name='fusa')
    # 後ろの垂れ 二筋
    for s in (1, -1):
        n = 'r' if s > 0 else 'l'
        b = k.m.bone('zukin_%s1' % n, 'head', (s * 2.0, 27.8, 4.5), dyn=dict(stiff=.20, damp=.80, grav=.7, drag=.6, limit=[46, 10, 20]))
        b2 = k.m.bone('zukin_%s2' % n, b.name, (s * 2.3, 21.6, 5.1), dyn=dict(stiff=.12, damp=.82, grav=.7, drag=.7, limit=[58, 12, 28]))
        row = lambda y, x0, x1, z, dz=0.: [(s * x0, y, z + dz), (s * (x0 + x1) / 2, y - .25, z + .45 + dz), (s * x1, y, z - .2 + dz)]
        w0 = [row(28.2, .15, 4.1, 4.5), row(25.0, .25, 4.4, 4.9), row(21.6, .35, 4.6, 5.2)]
        w1 = [row(21.8, .35, 4.6, 5.2), row(17.6, .5, 4.5, 5.6), row(13.6, .9, 4.1, 6.0), [(s * 1.6, 11.9, 6.1), (s * 2.4, 10.6, 6.5), (s * 3.4, 11.9, 6.0)]]
        for bb, w, e in ((b, w0, 0), (b2, w1, .45)):
            m1 = mt(6 + (s > 0)) + (hem('c.accent', e) if e else hem('c.accent', .0))
            fr, bk = (w, [r[::-1] for r in w]) if s > 0 else ([r[::-1] for r in w], w)
            bb.surface(fr, m1, smooth=False, two_sided=False, name='zukin')
            bb.surface([[(x, y, z - .12) for x, y, z in r] for r in bk], cloth('c.accent', fold=.5, tone=.42), smooth=False, two_sided=False, name='ura')
    if not up:
        a = k.m.bone('tare_1', 'head', (0, 31.8, -5.4), dyn=dict(stiff=.34, damp=.74, grav=.8, drag=.5, limit=[30, 6, 8]))
        X = (-4.35, -2.2, 0, 2.2, 4.35)
        Z = lambda z, c: [z + c * (x / 4.35) ** 2 for x in X]
        rw = lambda y, z, c, w=1.0, sag=0.: [(x * w, y - sag * (1 - (x / 4.35) ** 2), zz) for x, zz in zip(X, Z(z, c))]
        a.surface([rw(31.9, -5.75, 1.3), rw(29.8, -5.85, 1.5), rw(27.0, -5.8, 1.6)], _usumono(True), smooth=False, name='tare')
        b = k.m.bone('tare_2', a.name, (0, 27.0, -5.5), dyn=dict(stiff=.24, damp=.78, grav=.8, drag=.6, limit=[38, 6, 12]))
        b.surface([rw(27.0, -5.8, 1.6), rw(24.4, -5.7, 1.5, .98, .3), rw(22.0, -5.6, 1.3, .92, 1.3)], _usumono() + hem('c.accent', .5), smooth=False, name='tare')
        for s in (1, -1):                                                     # 垂れの裾の、小さな鈴
            b.lathe([(.02, .5), (.42, .3), (.5, -.1), (.02, -.55)], brass(tone=.6), center=(s * 3.9, 21.7, -4.4), segs=6, smooth=False, name='suzu')
    else:                                                                                             # 頭の上へ跳ね上げた垂れ
        X = (-4.3, -2.2, 0, 2.2, 4.3)
        rw = lambda y, z, w=1.0, up_=.7: [(x * w, y + up_ * (1 - (x / 4.3) ** 2), z) for x in X]
        h.surface([rw(32.6, -5.6), rw(34.0, -3.4), rw(34.8, -.4), rw(34.9, 2.6)], _usumono(), smooth=False, name='tare')
        a = k.m.bone('tare_1', 'head', (0, 34.9, 2.6), dyn=dict(stiff=.24, damp=.76, grav=.7, drag=.6, limit=[40, 8, 14]))
        a.surface([rw(34.9, 2.6), rw(33.6, 5.4, 1.04), rw(30.8, 6.9, 1.06, .2)], _usumono() + hem('c.accent', .5), smooth=False, name='tare')
        # 頭巾からこぼれた前髪。真ん中で分かれ、頬の横へ細く落ちる
        for s in (1, -1):
            for x0, x1, y1, z, r in ((.2, 1.9, 29.9, -4.35, 10), (1.6, 3.2, 29.0, -4.45, 16), (2.8, 4.15, 27.4, -4.4, 6)):
                h.taper((min(s * x0, s * x1), y1, z - .35), (max(s * x0, s * x1), 32.2, z + .35), hair('c.hair', tone=.46), bottom=(.35, .7), rot=(0, 0, s * r * .5), name='maegami')
            b = k.m.bone('bin_r' if s > 0 else 'bin_l', 'head', (s * 3.85, 28.0, -4.2), dyn=dict(stiff=.16, damp=.80, grav=.6, drag=.6, limit=[40, 20, 30]))
            b.taper((s * 3.85 - .55, 22.6, -4.6), (s * 3.85 + .55, 28.6, -3.8), hair('c.hair', tone=.46), bottom=(.3, .6), name='bin')


solo('head/yasha_kurogo', drop=['hair_*', 'ears', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*'])(lambda k: _zukin(k, False))
solo('head/yasha_kurogo_age', drop=['hair_crown', 'hair_top', 'hair_back', 'ears', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*'])(lambda k: _zukin(k, True))


@part('arm/yasha_jusshi')
def r_jusshi(k):
    """糸の手甲「十指」。黒漆の甲に真鍮の輪が五つ、指ごとの爪から朱と藤の糸が垂れる"""
    f, h = k.m['forearm_r'], k.m['hand_r']
    f.box((4, 14.95, -2), (8, 19.6, 2), wound('c.cloth2'), inflate=.16, name='maki')
    for y in (15.5, 17.0, 18.5):
        f.box((4, y, -2), (8, y + .45, 2), rope('c.accent', along='x'), inflate=.26, name='maki')
    h.box((4, 12.9, -2), (8, 16, 2), cloth('c.cloth2', fold=.4, tone=.46) + hem('c.accent', .4, sides='b', line=False), inflate=.10, name='tebukuro')
    h.box((8.0, 12.3, -1.9), (8.5, 15.6, 1.9), lacquer('c.lacquer', tone=.42) + rivets([(.4, .4), (2.8, .4)], 'c.fitting'), name='kou')
    h.taper((7.9, 14.4, -2.15), (8.7, 16.4, 2.15), lacquer('c.accent', tone=.5), top=(.6, .8), name='kou')
    for q in range(5):                                                        # 指の輪と爪
        z = -1.85 + q * .92
        h.box((6.6 if q else 4.6, 11.7, z - .34), (8.3 if q else 6.2, 12.7, z + .34), brass(tone=.52), name='wa')
        h.taper((7.0 if q else 5.0, 10.4, z - .26), (8.0 if q else 6.0, 11.8, z + .26), brass(tone=.60), bottom=(.25, .5), name='tsume')

    def late():
        for q in range(5):
            z = -1.85 + q * .92
            x = 7.5 if q else 5.5
            b = k.m.bone(f'ito_{q}', 'hand_r', (x, 10.6, z), dyn=dict(stiff=.05, damp=.88, grav=.6, drag=.85, limit=[80, 50, 80]))
            n = (5.0, 7.4, 6.2, 8.0, 5.6)[q]
            b.tube([(x, 10.6, z), (x + .2, 10.6 - n * .5, z + .2), (x - .1, 10.6 - n, z + .3)], [.11, .10, .07], flat('c.accent' if q % 2 == 0 else 'c.trim', .58), segs=3, n=3, smooth=False, name='ito')
    k.late.append(late)


@part('outer/yasha_makuura', drop=['nawa_ushiro*'])
def x_makuura(k):
    """黒衣の長羽織。表は艶のない黒、裏は定式幕の三色。動いて翻った時だけ、舞台の色が見える"""
    m = k.m
    k.nomirror = True
    kuro = lambda s, d=0.: cloth('c.cloth', fold=.75, seed=s, slant=.3, tone=.46 - d)
    c = m['chest']
    c.surface([_ring(25.0, 3.6, d=0), _ring(24.3, 5.2, d=0), _ring(20.6, 5.55, d=0), _ring(16.4, 5.5, d=0)], kuro(1), smooth=False, name='haori')
    c.lathe([(3.4, 25.9), (4.1, 25.2), (3.9, 24.2)], cloth('c.accent', fold=.3), center=(0, 0, .2), segs=14, square=.3, name='eri')
    for s in (1, -1):                                                         # 前の襟は裏を見せて折り返し、定式幕の縞が出る
        x0, x1 = sorted((s * .7, s * 2.9))
        c.taper((x0, 14.2, -3.75), (x1, 25.2, -3.1), maku(.74, seed=s) + hem('c.accent', .35, sides='lr', line=False), top=(.72, .8), rot=(0, 0, s * -6), name='eri')
        sh = m.bone('kata_r' if s > 0 else 'kata_l', 'chest', (s * 4.4, 25.0, 0), dyn=dict(stiff=.4, damp=.7, grav=.5, drag=.3, limit=[10, 6, 22]))
        q0, q1 = sorted((s * 3.6, s * 9.2))                                   # 肩へ張り出す短い肩衣
        sh.taper((q0, 22.4, -3.2), (q1, 25.7, 3.4), kuro(30 + s) + hem('c.accent', .4, sides='b', line=False), top=(.78, .72), shift=(-s * .7, 0), rot=(0, 0, s * -9), pivot=(s * 4.4, 25.0, 0), name='kataginu')
    # 背の襷。朱の太紐が肩から脇へ交わり、真ん中で大きく結ぶ
    for s in (1, -1):
        c.tube([(s * 3.9, 25.7, -1.8), (s * 4.1, 26.2, .6), (s * 3.2, 24.6, 3.4), (0, 20.6, 4.0), (-s * 3.6, 16.6, 3.2), (-s * 5.2, 16.4, 0)], .46, rope('c.accent', pitch=.8, along='y', tone=.5), segs=6, n=16, smooth=False, name='tasuki')
        w = m.bone('musubi_r' if s > 0 else 'musubi_l', 'chest', (0, 20.6, 4.3), dyn=dict(stiff=.22, damp=.74, grav=.6, drag=.5, limit=[26, 20, 34]))
        w.torus((s * 2.0, 20.9, 4.7), 1.55, .40, rope('c.accent', pitch=.8, along='y', tone=.5), segs=10, ring=5, axis='z', name='tasuki')
        w.tube([(s * .3, 20.4, 4.5), (s * 1.2, 16.4, 5.4), (s * 1.6, 11.6, 6.6)], [.40, .36, .30], rope('c.accent', pitch=.8, along='y', tone=.5), segs=5, n=6, smooth=False, name='tasuki')
        w.taper((s * 1.6 - .7, 9.4, 5.9), (s * 1.6 + .7, 12.0, 7.3), hair('c.accent', tone=.52), top=(.5, .5), name='fusa')
    # 裾 六枚。表と裏の二枚重ねで、翻ると縞
    cuts = ((14, 62), (62, 120), (120, 180), (180, 240), (240, 298), (298, 346))
    for q, (a0, a1) in enumerate(cuts):
        am = math.radians((a0 + a1) / 2)
        n = 4
        long = (3.2, 2.4, 1.4, 1.4, 2.4, 3.2)[q]
        px = lambda r, y, z=.88: V(-r * math.sin(am) * F_(am), y, -r * z * math.cos(am) * F_(am) + .2)
        d = dict(stiff=.18, damp=.80, grav=.55, drag=.62, limit=[48, 14, 26])
        b1 = m.bone(f'haori_{"abcdef"[q]}_1', 'torso', px(5.4, 16.6), dyn=dict(d))
        b2 = m.bone(f'haori_{"abcdef"[q]}_2', b1.name, px(6.2, 9.8), dyn=dict(d, stiff=.12, limit=[60, 16, 34]))
        g = lambda y, r: _ring(y, r, n=n, a0=a0 - 1, a1=a1 + 1, d=0)
        b1.surface([g(17.2, 5.5), g(13.4, 5.95), g(9.6, 6.45)], kuro(3 + q), smooth=False, two_sided=False, name='haori')
        b2.surface([g(9.8, 6.42), g(6.2, 6.95), g(long, 7.5)], kuro(9 + q) + hem('c.accent', .45), smooth=False, two_sided=False, name='haori')
        r = lambda y, rr: [p for p in _ring(y, rr, n=n, a0=a0 - 1, a1=a1 + 1, d=0)][::-1]
        b1.surface([r(17.2, 5.38), r(13.4, 5.83), r(9.6, 6.33)], maku(1.5, seed=q), smooth=False, two_sided=False, name='ura')
        b2.surface([r(9.8, 6.30), r(6.2, 6.83), r(long + .1, 7.38)], maku(1.5, seed=q), smooth=False, two_sided=False, name='ura')
    # 細い筒袖に、紐の襷
    for s in (1, -1):
        a = m['arm_r' if s > 0 else 'arm_l']
        a.box((s * 4, 18.6, -2), (s * 8, 24, 2), kuro(20 + s), inflate=.42, name='sode') if s > 0 else a.box((-8, 18.6, -2), (-4, 24, 2), kuro(19), inflate=.42, name='sode')


@solo('gear/yasha_itomaki')
def g_itomaki(k):
    """背の糸枠。黒塗りの背負い木に大きな四つ手の糸巻きが二つ、羽のように開く。真ん中に人形の操り板"""
    m = k.m
    b = m['chest']
    b.box((-1.0, 15.0, 3.6), (1.0, 27.4, 4.6), lacquer('c.lacquer', tone=.40), name='waku')
    for y in (17.2, 24.6):
        b.box((-4.4, y, 3.4), (4.4, y + .8, 4.2), lacquer('c.lacquer', tone=.44), name='waku')
    for s in (1, -1):
        o = V(s * 7.6, 25.6, 6.0)
        b.tube([(s * 1.0, 24.9, 4.3), (s * 4.4, 25.4, 5.2), tuple(o + V(0, 0, .8))], [.55, .5, .45], lacquer('c.lacquer', tone=.46), segs=6, n=5, name='ude')
        w = m.bone('waku_r' if s > 0 else 'waku_l', 'chest', tuple(o), dyn=dict(stiff=.42, damp=.62, grav=.2, drag=.2, limit=[10, 10, 22]))
        for q in range(2):                                                    # 四つ手の枠。前後二枚
            z = -.95 + q * 1.9
            for r in (45, -45):
                w.cbox(tuple(o + V(0, 0, z)), (.75, 8.8, .5), lacquer('c.accent' if q == 0 else 'c.lacquer', tone=.5), rot=(0, 0, r), pivot=tuple(o), name='itowaku')
        for r in range(4):
            a = math.radians(45 + 90 * r)
            p = o + V(math.cos(a) * 3.9, math.sin(a) * 3.9, 0)
            w.cbox(tuple(p), (.62, .62, 3.1), lacquer('c.lacquer', tone=.5), rot=(0, 0, 45), name='itowaku')
        pts = [tuple(o + V(math.cos(a) * r_, math.sin(a) * r_, 0)) for a, r_ in ((math.radians(45 + 22.5 * j), 3.72 if j % 4 == 0 else 3.1 if j % 2 else 2.72) for j in range(17))]
        for z, c_ in ((-.55, 'c.accent' if s > 0 else 'c.trim'), (0, 'c.accent' if s > 0 else 'c.trim'), (.55, 'c.trim' if s > 0 else 'c.accent')):
            w.tube([(p[0], p[1], p[2] + z) for p in pts], .46, rope(c_, pitch=.5, along='y'), segs=5, n=17, smooth=False, cap=False, name='ito')
        w.cbox(tuple(o), (1.3, 1.3, 2.8), brass(tone=.52), rot=(0, 0, 45), name='jiku')
        t = m.bone('himo_r' if s > 0 else 'himo_l', w.name, tuple(o + V(s * 2.4, -2.6, 0)), dyn=dict(stiff=.06, damp=.86, grav=.6, drag=.8, limit=[80, 50, 80]))
        for j in range(3):
            q = o + V(s * (2.0 + j * .5), -2.6, -.5 + j * .5)
            t.tube([tuple(q), tuple(q + V(s * .3, -4 - j, .4)), tuple(q + V(0, -9.0 - j * 1.6, .8))], [.13, .12, .08], flat('c.accent' if (j + (s > 0)) % 2 else 'c.trim', .56), segs=3, n=4, smooth=False, name='ito')
    # 手板（十字の操り板）を二枚、腰の後ろに差す
    for s, r in ((1, 24), (-1, -30)):
        b.cbox((s * 2.2, 18.4, 5.2), (.7, 7.6, .5), wood('c.wood', tone=.5), rot=(0, 0, r), name='teita')
        b.cbox((s * 2.2 + s * .9, 20.2, 5.2), (4.6, .7, .5), wood('c.wood', tone=.56), rot=(0, 0, r), name='teita')


@part('gear/kugutsu_tsugite')
def g_tsugite(k):
    """傀儡の継手。肘・膝・手首に木の玉、首に合わせ目。糸を結ぶ真鍮の環が、手の甲と膝と頭に"""
    m = k.m

    def tama(b, c, r):
        m[b].lathe([(.02, r), (r * .62, r * .80), (r, r * .26), (r, -r * .26), (r * .62, -r * .80), (.02, -r)], wood('c.wood', tone=.56, grain=.6), center=c, segs=8, smooth=False, name='tama')
        m[b].lathe([(r * 1.03, .22), (r * 1.06, 0), (r * 1.03, -.22)], flat('c.lacquer', .34), center=c, segs=8, smooth=False, name='mizo')
    tama('forearm_r', (6, 18.2, 0), 2.45)
    tama('shin_r', (2, 6.4, 0), 2.45)
    m['hand_r'].torus((8.35, 14.2, 0), .75, .16, brass(tone=.6), segs=8, ring=4, axis='x', name='kan')
    m['shin_r'].torus((2, 7.6, -2.6), .7, .15, brass(tone=.6), segs=8, ring=4, axis='z', name='kan')


@solo('gear/kugutsu_kubi')
def g_kubi(k):
    """頭の環と、背から生えた三本の操り竹（切られた後も体に残る）"""
    m = k.m
    m['head'].torus((0, 33.4, 0), .9, .18, brass(tone=.6), segs=8, ring=4, axis='z', name='kan')
    for s, y in ((0, 22.4), (1, 19.0), (-1, 19.0)):
        m['chest'].tube([(s * 2.2, y, 2.4), (s * 3.0, y - 1.6, 5.4)], [.34, .26], wood('c.straw', tone=.54), segs=5, n=3, name='take')
        m['chest'].cbox((s * 3.0, y - 1.6, 5.4), (.8, .8, .5), rope('c.cord', along='x'), name='take')


@solo('te/yasha_hanagasa')
def te_hanagasa(k):
    """花笠の持つ傘。朱と生成りの蛇の目に、紙の桜が縁をぐるりと巡る"""
    m = k.m
    b = m['hand_r']
    o = V(6, 12.4, -1.0)
    ax = lambda t, r=0, a=0: (o[0] + r * math.sin(a), o[1] + r * math.cos(a), o[2] - t)
    b.tube([ax(-7), ax(15)], [.42, .38], lacquer('c.lacquer', tone=.42), segs=6, n=2, name='e')
    n = 16
    for q in range(n):                                                        # 傘の骨と紙
        a0, a1 = 2 * math.pi * q / n, 2 * math.pi * (q + 1) / n
        for j, (r0, t0, r1, t1) in enumerate(((.6, 15.6, 4.2, 14.4), (4.2, 14.4, 7.6, 12.6), (7.6, 12.6, 10.4, 10.4))):
            c_ = paper('c.accent', tone=.52) if j != 1 else paper('c.inner', tone=.60)
            b.surface([[ax(t0, r0, a0), ax(t0, r0, a1)], [ax(t1, r1, a0), ax(t1, r1, a1)]], c_, smooth=False, name='kami')
        b.tube([ax(15.5, .5, a0), ax(12.5, 7.6, a0), ax(10.2, 10.6, a0)], [.12, .14, .12], wood('c.straw', tone=.5), segs=3, n=3, smooth=False, name='hone')
        a = a0 + math.pi / n
        b.cbox(ax(10.5, 10.2, a), (1.5, 1.5, .5), flat('#F2B8C4', .60), rot=(0, 0, 45 * (q % 2) - math.degrees(a)), name='hana')
        b.cbox(ax(10.8, 10.2, a), (.5, .5, .4), flat('#E8C24A', .6), name='hana')
    b.cbox(ax(16.0), (1.2, 1.2, 1.0), lacquer('c.lacquer', tone=.45), rot=(0, 0, 45), name='ishizuki')


@solo('te/yasha_kiba')
def te_kiba(k):
    """白狐の両手に、細く反った短い刃"""
    for s, hand in ((1, 'hand_r'), (-1, 'hand_l')):
        b = k.m[hand]
        x = s * 6
        b.box((x - .5, 12.0, -1.6), (x + .5, 13.0, 1.8), rope('c.cord', along='x'), name='tsuka')
        b.box((x - .7, 11.7, -2.1), (x + .7, 13.3, -1.6), brass(tone=.5), name='tsuba')
        b.blade((x, 12.5, -2.0), (x, 14.2, -11.5), 1.25, .28, steel('c.blade', angle=80, tone=.62), curve=.9, edge=(0, -1, 0))


@solo('te/yasha_kagurasuzu')
def te_suzu(k):
    """翁の鈴。三段に十二の金の鈴、柄から五色の布"""
    b = k.m['hand_r']
    b.tube([(6, 12.4, 3.0), (6, 12.6, -6.4)], [.45, .36], lacquer('c.accent', tone=.5), segs=6, n=3, name='e')
    for z, r, n in ((-3.0, 2.5, 6), (-4.8, 1.7, 4), (-6.4, .8, 2)):
        for q in range(n):
            a = 2 * math.pi * q / n + z
            c_ = (6 + r * math.sin(a), 12.55 + r * math.cos(a), z)
            b.lathe([(.02, .85), (.55, .62), (.85, .1), (.62, -.55), (.02, -.8)], brass(tone=.62), center=c_, segs=6, smooth=False, name='suzu')
            b.tube([(6, 12.55, z), c_], .12, brass(tone=.45), segs=3, n=2, name='eda')
    for q, col in enumerate(('#B23A2C', '#E0B040', '#3E6A4A', '#5A4A86', '#E8E2D2')):
        t = k.m.bone(f'gosiki_{q}', 'hand_r', (6, 12.2, 2.8), dyn=dict(stiff=.08, damp=.84, grav=.6, drag=.7, limit=[70, 40, 70]))
        x = 5.2 + q * .4
        t.surface([[(x - .35, 12.2, 2.8), (x + .35, 12.2, 2.8)], [(x - .4 + (q - 2) * .3, 8.6, 3.4), (x + .4 + (q - 2) * .3, 8.6, 3.4)], [(x - .45 + (q - 2) * .6, 5.0, 3.9), (x + .45 + (q - 2) * .6, 5.0, 3.9)]], cloth(col, fold=.4), smooth=False, name='nuno')


@solo('mask/yasha_okina', drop=['hair_bangs'])
def m_okina(k):
    """翁の面。深い笑い皺、丸い飾り眉、切り離された顎と長い白髭"""
    h = k.m['head']

    def men(c):
        porcelain(tone=.50)(c)
        c.fill('#E2C79A', np.ones(c.tone.shape, bool), None)
        if c.face != 'n':
            return
        x, y = np.abs(c.P[..., 0]), c.P[..., 1]
        for r in (0, .85, 1.7):                                               # 額と頬の皺
            c.tone[np.abs(y - (30.9 - r * .8) + .10 * x) < .16] -= .16
        c.tone[(np.abs(np.hypot(x - 3.2, (y - 27.2) * .8) - 1.4) < .16) & (y < 27.6)] -= .18
        c.put('#1A1210', (np.abs(y - 28.6 - .35 * np.sin(np.clip((x - .8) / 2.4, 0, 1) * np.pi)) < .24) & (x > .8) & (x < 3.2))
        c.put('#1A1210', (np.abs(y - 25.6) < .30) & (x < 2.0))
        c.put('#F0E8D4', (np.abs(y - 25.75) < .14) & (x < 1.5) & (np.floor(x * 2) % 2 == 0))
    h.taper((-4.1, 25.4, -5.35), (4.1, 32.2, -4.2), L(men), top=(.90, .8), bottom=(.96, .9), density={'n': 5, '*': 2}, name='men')
    h.taper((-.8, 26.6, -6.2), (.8, 29.0, -5.2), L(men), top=(.5, .4), name='hana')
    j = k.m.bone('ago_1', 'head', (0, 25.3, -4.6), dyn=dict(stiff=.5, damp=.5, grav=.5, drag=.1, limit=[16, 2, 2]))
    j.taper((-2.7, 23.4, -5.5), (2.7, 25.2, -4.0), L(men), bottom=(.7, .7), name='ago')
    j.tube([(0, 23.8, -5.2), (.2, 20.0, -5.9), (0, 15.4, -5.6)], [1.5, 1.1, .2], hair('c.beard', tone=.6), segs=6, n=6, smooth=False, name='hige')
    for s in (1, -1):
        h.cbox((s * 2.3, 31.4, -5.2), (1.5, 1.5, .9), fur('c.beard', tone=.62, length=.6), name='mayu')
        h.box((s * 4.0, 27.6, -4.6), (s * 4.5, 28.4, 4.4), rope('c.cord', along='x'), name='himo') if s > 0 else h.box((-4.5, 27.6, -4.6), (-4.0, 28.4, 4.4), rope('c.cord', along='x'), name='himo')


@solo('te/yasha_chadai')
def te_chadai(k):
    """茶運びの盆。両手で捧げ、湯気の立つ茶碗がひとつ。蓋の下は、茶ではない"""
    m = k.m
    b = m['chest']
    b.box((-4.4, 17.6, -11.2), (4.4, 18.2, -4.8), lacquer('c.accent', tone=.46) + hem('c.fitting', .4, sides='tblr', line=False), name='bon')
    for s in (1, -1):
        b.box((s * 4.1, 18.0, -11.2), (s * 4.4, 18.8, -4.8), lacquer('c.accent', tone=.5), name='bon') if s > 0 else b.box((-4.4, 18.0, -11.2), (-4.1, 18.8, -4.8), lacquer('c.accent', tone=.5), name='bon')
    b.lathe([(1.0, 18.2), (1.2, 18.6), (2.0, 19.4), (2.35, 20.8), (2.15, 20.8), (1.8, 19.7), (.02, 19.5)], porcelain(tone=.56), center=(0, 0, -8), segs=10, smooth=False, name='chawan')
    b.lathe([(2.45, 20.8), (2.0, 21.3), (.7, 21.6), (.6, 22.1), (.02, 22.2)], lacquer('c.lacquer', tone=.42), center=(0, 0, -8), segs=10, smooth=False, name='futa')
