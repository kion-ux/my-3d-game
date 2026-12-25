"""社(やしろ)と鳴り物。鳥居（小・中・大。柱・貫・笠木・額が隣を見てつながる）、注連縄、絵馬掛け、賽銭箱、狛犬、狐の像、石の台座、太鼓、鐘、鈴緒。"""

import numpy as np

from art.form import *  # noqa: F403
from art.gen import Y as TURN
from art.gen import v
from art.mat import *  # noqa: F403
from art.model import _path
from art.tex import Tex
from blocks.akari import KARA, item, moji, shirushi, show, stamp
from blocks.kabe import zai

P = 'ninkai:block/yashiro/'
DOU = (0x1A231F, 0x455A4B, 0x8DA385)                  # 古びた梵鐘の、緑がかった銅
A = 'ninkai:block/akari/'
G = 'ninkai:block/tategu/'
TAU = 2 * np.pi
TX = dict(v=P + 'shu', y=P + 'shu_y', k=P + 'kuro', g=A + 'kin', s=A + 'mikage', w=A + 'ki', x=A + 'ki_y', t=A + 'tetsu', b=A + 'seidou', n=P + 'nawa', p=P + 'shide', r=P + 'wara', u=A + 'urushi')


def mesh(particle, *keys, **tx):
    return Mesh({**{k: TX[k] for k in keys}, **tx, 'particle': particle}, render='cutout')


# ---- 絵 --------------------------------------------------------------------------
def nawa_tex(name, a, b=None, pitch=8):
    """縄の撚り。横が長さ、縦が周り"""
    t = Tex(32, 32, a, seed=400, tone=.50, steps=14)
    f = np.mod((t.X + t.Y * (pitch / 8) * 1.0) / pitch, 1)
    if b:
        t.fill(b, np.mod((t.X + t.Y) / (pitch * 2), 1) < .5)
    t.tone += .16 * np.sin(np.pi * f) - .10 - np.where(f < .13, .22, 0)
    t.tone += t.noise(5, 2.2, 1) * .09
    t.save(P + name)


def tomoe(n, S=8):
    """太鼓の三つ巴: 頭と、縁に沿って細る尾"""
    y, x = (np.mgrid[0:n * S, 0:n * S] + .5) / (n * S) * 2 - 1
    d, a = np.hypot(x, y), np.arctan2(y, x)
    m = np.zeros((n * S, n * S), bool)
    for k in range(3):
        c = TAU * k / 3 + .5
        th = np.mod(a - c, TAU)
        out = .77 + .20 * np.clip(th / .7, 0, 1) ** .7
        m |= np.hypot(x - .50 * np.cos(c), y - .50 * np.sin(c)) < .27
        m |= (th < 1.95) & (d < out) & (d > out - .46 * np.clip(1 - th / 1.95, 0, 1) ** .9)
    return m.reshape(n, S, n, S).mean((1, 3)) > .5


def textures():
    for v_, n in ((True, 'shu'), (False, 'shu_y')):
        t = zai('shunuri', .52, amp=.035, vertical=v_, seed=401)
        t.tone += t.noise(14, 14, 7) * .045
        t.save(P + n)
    t = Tex(32, 32, 'k_sumi', seed=402, tone=.24, steps=14)
    t.tone += t.noise(26, 7, 1) * .07 + np.where(np.mod(t.Y, 16) == 1, .14, 0)
    t.save(P + 'kuro')
    nawa_tex('nawa', 'k_wara')
    nawa_tex('kouhaku', 'enshu', 'kinari')
    t = Tex(32, 32, 'k_wara', seed=403, tone=.54, steps=14)                     # 藁の束: 縦の筋
    t.tone += t.noise(1.6, 20, 1) * .16 + t.noise(8, 8, 2) * .05
    t.save(P + 'wara')
    t = Tex(32, 32, 'kami', seed=404, tone=.62, steps=16)
    paper(t, .02, 5)
    t.save(P + 'shide')
    # 白い石（狐）と、彫りの影
    t = Tex(32, 32, 'shirakawa', seed=405, tone=.50, steps=14)
    t.tone += t.noise(11, 10, 1) * .06 + t.noise(4, 3, 2) * .05 - np.clip(t.noise(5, 24, 8), 0, 1) * .10
    for _ in range(3):
        walk(t, *t.inner(5), 5, -.12, None, .9, .06)
    t.save(P + 'shiroishi')
    t = Tex(32, 32, 'mikage', seed=406, tone=.50, steps=16)
    t.tone += t.noise(10, 10, 1) * .09 + t.noise(3.4, 3, 2) * .10 + np.where(t.noise(2.2, 2.2, 61) > .62, .13, 0) - np.clip(t.noise(5, 24, 8), 0, 1) * .12
    t.save(P + 'koma')
    t = Tex(32, 32, 'mikage', seed=407, tone=.12, steps=14)
    t.save(P + 'hori')
    # 奉納の台座
    t = Tex(64, 64, 'mikage', seed=408, tone=.50, wrap=False, steps=14)
    t.tone += t.noise(20, 18, 1) * .05 + t.noise(6, 5, 2) * .05
    for i, c in enumerate('奉納'):
        m = np.zeros((64, 64), bool)
        stamp(m, moji(c, 27), 32, 15 + i * 28)
        t.fill('mikage', m, .10)
        t.tone[t.shift(m, -1, -1) & ~m] += .14
    t.keep[:] = True
    t.save(P + 'hounou')
    # 額: 黒地に金の「結」
    for n, sz in (('gaku', 44),):
        t = Tex(64, 64, 'k_sumi', seed=409, tone=.26, wrap=False, steps=14)
        t.tone += t.noise(24, 6, 1) * .06
        e = np.minimum(np.minimum(t.X, 63 - t.X), np.minimum(t.Y, 63 - t.Y))
        t.fill('kin', e < 6, .56)
        t.edges(e < 6, .14, -.18)
        t.tone[(e >= 6) & (e < 8)] -= .12
        t.fill('shunuri', (e >= 2) & (e < 4), .5)
        m = np.zeros((64, 64), bool)
        stamp(m, moji('結', sz), 32, 32)
        t.drop(m, 1, -.12)
        t.fill('kin', m, .66)
        t.keep[:] = True
        t.save(P + n)
    # 太鼓の皮と胴
    for n, mark in (('kawa', None), ('kawa_tomoe', 'tomoe')):
        t = Tex(64, 64, 'kinari', seed=410, tone=.56, wrap=False, steps=16)
        d = np.hypot(t.X - 31.5, t.Y - 31.5)
        t.tone += t.noise(18, 18, 1) * .06 + t.noise(6, 6, 2) * .03 - np.clip((d - 20) / 12, 0, 1) * .20
        wear = np.exp(-(d / 10) ** 2)
        t.tone -= wear * (.10 + .10 * (t.noise(4, 4, 3) > .1))
        if mark:
            m = np.zeros((64, 64), bool)
            stamp(m, tomoe(42), 32, 32)
            t.fill('sumi', m, .30)
            t.tone[m] += (t.noise(7, 7, 5) * .10 + wear * .16)[m]
        t.keep[:] = True
        t.save(P + n)
    t = Tex(32, 32, 'nure', seed=411, tone=.52, steps=14)                       # 欅の胴: 杢目に漆の艶
    grain(t, np.ones((32, 32), bool), 0, 32, 5, .10, (), 3, 30)
    t.tone += np.where(np.mod(t.Y, 16) == 5, .14, 0)
    t.save(P + 'keyaki')
    t = Tex(32, 32, 'nure', seed=415, tone=.56, steps=14)
    t.tone += t.noise(24, 3, 1) * .10 + t.noise(12, 1.6, 2) * .07 - np.where(np.mod(t.Y, 16) == 0, .16, 0)
    t.save(P + 'keyaki_y')
    # 梵鐘: 横=一周(正面が中央)、縦=高さ
    for n, w, h in (('bonshou', 128, 64), ('hanshou', 64, 32)):
        t = Tex(w, h, DOU, seed=412, tone=.44, steps=16)
        t.tone += t.noise(22, 14, 1) * .07
        q = h / 64
        x = np.mod(t.X, w / 4)
        c = w / 8
        obi = np.zeros((h, w), bool)
        for a, b in ((2, 5), (25, 28), (42, 45), (57, 61)):
            obi |= (t.Y >= a * q) & (t.Y < max(b * q, a * q + 1))
        obi |= ((np.minimum(x, w / 4 - x) < 2.6 * q) & (t.Y >= 2 * q) & (t.Y < 45 * q))
        t.tone[obi] += .10
        t.edges(obi, .13, -.18)
        for i in range(3):                                                       # 乳
            for j in range(3):
                m = np.hypot(np.mod(t.X - w / 8 - (i - 1) * 7.6 * q + w / 8, w / 4) - w / 8, t.Y - (10 + j * 5.4) * q) < 1.9 * max(q, .62)
                t.tone[m] += .16
                t.tone[t.shift(m, 1, 1) & ~m] -= .14
        if n == 'bonshou':
            for cx in (0, w / 2):                                                # 撞座の蓮
                dx, dy = t.dx(cx), t.Y + .5 - 50
                d, a = np.hypot(dx, dy), np.arctan2(dy, dx)
                m = d < 6.2 + .7 * np.cos(a * 8)
                t.tone[m] += .12 + .10 * np.cos(a[m] * 8)
                t.tone[(d < 2.4)] += .10
                t.tone[m & (abs(d - 3) < .6)] -= .2
        t.tone += t.noise(3, 26 * q, 9) * .06 + t.noise(5, 5, 5) * .05                 # 雨の筋と、角にのぞく地金
        m = (t.noise(4, 9 * q, 4) * .6 + t.noise(2.4, 3, 6) * .5 > .52) & ~obi
        t.fill('k_rokushou', m, np.clip(t.tone + .04, .1, .8))
        m = obi & (t.noise(5, 4, 8) > .38)
        t.fill(KARA, m, np.clip(t.tone + .02, .1, .9))
        t.keep[:] = True
        t.save(P + n)
    t = Tex(32, 32, DOU, seed=414, tone=.50, steps=14)
    t.tone += t.noise(11, 12, 1) * .08 + t.noise(4, 4, 2) * .06
    t.fill(KARA, t.noise(6, 7, 3) > .5, .52)
    t.save(P + 'dou')
    # 絵馬 8 枚（各 16x16 画素、64x32）
    t = Tex(64, 32, 'hinoki', seed=413, tone=.60, wrap=False, steps=14)
    r = np.random.default_rng(3)
    t.a[:] = 0
    for i in range(8):
        X0, Y0 = i % 4 * 16, i // 4 * 16
        x, y = t.X - X0, t.Y - Y0
        cell = (x >= 0) & (x < 16) & (y >= 0) & (y < 16)
        m = cell & (y >= np.maximum(0, abs(x - 7.5) * .62 - .8))
        t.a[m] = 1
        t.tone[m] += (t.noise(12, 3, 20 + i) * .07)[m] + r.uniform(-.06, .04)
        t.tone[m & (y >= 14)] -= .16
        t.tone[m & ((x < 1) | (x >= 15))] -= .10
        k = lambda q: m & q
        if i in (0, 5):                                                          # 日の出と山
            t.fill('enshu', k(np.hypot(x - 8, y - 7) < 3.2), .55)
            t.fill('kon', k(y > 11 - 3 * np.exp(-((x - 5) / 3) ** 2)) & (y < 14), .42)
        elif i in (1, 6):                                                        # 鳥居
            t.fill('enshu', k(((y >= 4) & (y < 6) & (x > 2) & (x < 14)) | ((y >= 7.5) & (y < 8.6) & (x > 3) & (x < 13)) | ((y >= 5) & (y < 14) & ((abs(x - 5) < 1) | (abs(x - 11) < 1)))), .5)
        elif i == 2:                                                             # 狐の面
            t.fill('kinari', k((np.hypot((x - 8) / 1, (y - 9) / 1.1) < 4) | ((abs(abs(x - 8) - 3) < 1.2) & (y > 3.5) & (y < 7))), .72)
            t.fill('enshu', k((abs(abs(x - 8) - 1.6) < .9) & (abs(y - 8.4) < .7)), .5)
            t.fill('sumi', k(np.hypot(x - 8, y - 12) < .9), .3)
        elif i == 3:                                                             # 馬の影
            t.fill('sumi', k(((abs(x - 8) < 3.6) & (abs(y - 8.5) < 1.7)) | ((abs(x - 4.2 + (y - 6) * -.3) < 1.2) & (y > 4) & (y < 8)) | ((x > 2) & (x < 5) & (abs(y - 5) < 1)) | ((abs(np.mod(x - 5, 5)) < 1.2) & (x > 4.5) & (x < 12) & (y > 9) & (y < 13.6))), .34)
        else:                                                                    # 願いごとの筆
            for j, cx in enumerate((4, 7.5, 11)):
                t.fill('sumi', k((abs(x - cx) < .9) & (y > 5) & (y < 11 + j % 2 * 2) & (np.mod(y * 1.7 + j + i, 3) > .8)), .34)
    t.keep[:] = True
    t.save(P + 'ema')


# ---- 鳥居 ------------------------------------------------------------------------
SIZE = {  # 柱の半径, 貫(高さ,奥行), 島木(高さ,奥行), 笠木(高さ,奥行), 反り, 面の数
    'ko': dict(r=2.5, nuki=(2.6, 1.8), shima=(2.0, 4.0), kasa=(2.4, 5.4), lift=2.6, n=10, ja='小鳥居', en='Small Torii'),
    'chu': dict(r=4.5, nuki=(4.2, 2.8), shima=(3.6, 6.6), kasa=(4.4, 9.0), lift=5.0, n=12, ja='鳥居', en='Torii'),
    'dai': dict(r=7.3, nuki=(6.8, 4.6), shima=(5.4, 10.6), kasa=(6.8, 14.6), lift=8.0, n=16, ja='大鳥居', en='Great Torii'),
}


def lift(s, L):
    """端から s ブロックの所の反り"""
    return L * np.clip((2 - np.asarray(s, float)) / 2, 0, 1) ** 2.3


def t_post(z, base):
    r = z['r']
    m = mesh(TX['v'], 'v', 'k', 's', 'g')
    lathe(m, [(r, 16, 0), (r, 0, 16)], 'v', z['n'], u=(0, 16 * max(1, round(r * TAU / 16))))
    disc(m, r, 16, 'k', z['n'])
    if base:                                                            # 亀腹の石、黒い根巻
        n = z['n']
        h = 6 + r * .5
        lathe(m, [(r + .45, h, 1), (r + .45, 0, 1 + h)], 'k', n, u=(0, 16))
        lathe(m, [(r, h + .02, 0), (r + .45, h, .6)], 'k', n, u=(0, 16))
        lathe(m, [(r + .55, h - .1, 2), (r + .55, h - .9, 3)], 'g', n, u=(0, 16))
        lathe(m, [(r + .45, 2.4 + r * .1), (r + 1.2, 2.1 + r * .1), (r + 1.9, 1.0), (r + 2.0, 0)], 's', n, u=(0, 32))
    return m


def t_nuki(z, x0, x1):
    h, d = z['nuki']
    m = mesh(TX['y'], 'v', 'y', 'k', 'g')
    obox(m, ((x0 + x1) / 2, 8, 8), (x1 - x0, h, d), 'y', off=((x0 + x1) / 2 - 8, 0), skip=('west',) if x0 <= 0 else ())
    return m


def t_arm(z, nose):
    """柱から東へ出る貫。nose=反対側へ突き抜けた木鼻"""
    h, d = z['nuki']
    r = z['r']
    x1 = 8 + r + 1.2 + h * .75 if nose else 16
    m = mesh(TX['y'], 'v', 'y', 'k', 'g')
    if nose or x1 > 8 + r:
        a = 8 + r * .8
        obox(m, ((a + x1) / 2, 8, 8), (x1 - a, h, d), 'y', off=((a + x1) / 2 - 8, 0), skip=('west',) if nose else ('west', 'east'))
        if nose:
            obox(m, (x1 + .1, 8, 8), (.35, h + .5, d + .5), 'k')
    w = max(.7, r * .22)                                                 # 楔
    obox(m, (8 + r + w * .6, 8 + h / 2 + w * .30, 8), (w * 2.0, w, d * .8), 'v', rot(z=-14))
    return m


def t_kasagi(z, lf, rt):
    """笠木と島木。lf/rt=左(+x)/右(-x)の端までの距離。左右 0 が端"""
    (h1, d1), (h2, d2), L = z['shima'], z['kasa'], z['lift']
    m = mesh(TX['y'], 'y', 'k', 'g', 'v')
    dy = lambda x: float(lift(lf + (16 - x) / 16, L) + lift(rt + x / 16, L))
    e = h2 * .45
    xs = list(np.linspace(0, 16, 5))
    ends = (rt == 0, lf == 0)
    k = d1 / 2
    beam(m, xs, dy, [(8 - k, 0, 'y'), (8 - k, h1, None), (8 + k, h1, 'y'), (8 + k, 0, 'y')], 'y', 'y', .28, ends)
    xk = list(xs)
    if ends[0]:
        xk[0] = -e
    if ends[1]:
        xk[-1] = 16 + e
    q = d2 / 2
    beam(m, xk, dy, [(8 - q, h1 + .02, 'y'), (8 - q, h1 + h2 * .62, 'k'), (8 - q - .35, h1 + h2 * .62, 'k'), (8 - q - .35, h1 + h2 * .80, 'k'), (8, h1 + h2 + d2 * .12, 'k'), (8 + q + .35, h1 + h2 * .80, 'k'),
                     (8 + q + .35, h1 + h2 * .62, 'k'), (8 + q, h1 + h2 * .62, 'y'), (8 + q, h1 + .02, 'y')], 'y', 'k', .42, ends)
    for on, x, s in ((ends[1], 16 + e, 1), (ends[0], -e, -1)):           # 小口の金の飾り
        if on and h2 > 3:
            y = h1 + h2 * .36 + dy(x)
            obox(m, (x + s * .42 * (h2 * .36), y, 8), (.4, h2 * .30, d2 * .42), 'g', rot(z=-s * 22))
    return m


def t_daiwa(z):
    """柱の頭の台輪。反りの分の隙間も埋める"""
    r = z['r']
    m = mesh(TX['v'], 'v', 'k')
    lathe(m, [(r, z['lift'] * .36 + .6, 0), (r, -.4, 2)], 'v', z['n'], u=(0, 16))
    lathe(m, [(r + .7, .5, 1), (r + .7, -1.0, 2.5)], 'k', z['n'], u=(0, 16))
    disc(m, r + .7, -1.0, 'k', z['n'], up=False)
    disc(m, r + .7, .5, 'k', z['n'])
    return m


def t_gaku(z):
    """額束と額"""
    k = z['r'] / 4.5
    m = mesh(TX['v'], 'v', 'y', 'g', 'u', q=P + 'gaku')
    obox(m, (8, 8, 8), (3.4 * k, 16, 2.4 * k), 'v', skip=())
    w, h = 9.4 * k if k < 1.2 else 13.5, 11.5 if k < 1.2 else 15.0
    for s in (-1, 1):
        R = rot(x=5) if s < 0 else rot(y=180) @ rot(x=5)
        d = 1.2 * k + .75
        c = np.array([8, 8.2, 8 + s * d])
        obox(m, c, (w, h, .9), {'north': 'q', 'all': 'u'}, R, uv={'north': (0, 0, 16, 16)})
        o = lambda x, y, zz: R @ np.array([x, y, zz]) + c
        obox(m, o(0, h / 2 + .5, -.1), (w + 2.2, 1.1, 1.6), 'v', R)
        obox(m, o(0, -h / 2 - .4, -.1), (w + 1.2, .9, 1.4), 'v', R)
        for g in (-1, 1):
            obox(m, o(g * (w / 2 + .4), 0, -.1), (.9, h, 1.4), 'v', R)
            obox(m, o(g * (w / 2 + .9), h / 2 + .6, -.2), (.6, 1.4, 1.8), 'g', R)
    return m


# ---- 注連縄 ----------------------------------------------------------------------
def shide(m, x, y, z, k=1., R=None, tex='p'):
    """紙垂: 互い違いに折れて垂れる紙"""
    R = np.eye(3) if R is None else R
    o = np.array([x, y, z])
    w, h = 1.9 * k, 1.75 * k
    for i in range(4):
        dx = (-.55 + (i % 2) * 1.1) * k + i * .35 * k
        z0, z1 = (.25 if i % 2 else -.25) * k, (-.25 if i % 2 else .25) * k
        a = [np.array(q) for q in ((dx + w / 2, -i * h * .92, z0), (dx - w / 2, -i * h * .92, z0), (dx + w / 2 + .30 * k, -(i + 1) * h, z1), (dx - w / 2 + .30 * k, -(i + 1) * h, z1))]
        pt = [R @ q + o for q in a]
        sheet(m, [[pt[0], pt[1]], [pt[2], pt[3]]], tex, (0, i * 2, w, i * 2 + 2), tone=(1., .90)[i % 2] if i % 2 else None)
    return m


def shimenawa(lf, rt, big):
    m = mesh(TX['n'], 'n', 'p', 'r')
    y0, L = (12.0, 2.6) if not big else (9.6, 3.6)
    s = lambda x: (lf + (16 - x) / 16, rt + x / 16)
    y = lambda x: y0 + float(lift(s(x)[0], L) + lift(s(x)[1], L))
    k = lambda x: 1 - min(1., float(lift(s(x)[0], 1) + lift(s(x)[1], 1))) * (.55 if big else .25)
    R = 3.9 if big else 1.35
    xs = np.linspace(0, 16, 9)
    n = 10 if big else 7
    # 二本の太縄を撚り合わせる
    ph = 16 / (1 if big else 2)
    for a in (0, np.pi):
        pts = [(x, y(x) + R * k(x) * .42 * np.sin(TAU * x / ph + a), 8 + R * k(x) * .42 * np.cos(TAU * x / ph + a)) for x in np.linspace(0, 16, 17)]
        tube(m, pts, [R * k(x) * .72 for x in np.linspace(0, 16, 17)], 'n', n, ends=False, vs=1.2)
    for on, x, d in ((lf == 0, 16, 1), (rt == 0, 0, -1)):                # 端: 巻き止めと切り藁
        if on:
            r = R * k(x)
            tube(m, [(x - d * 1.4 * r, y(x), 8), (x - d * .5 * r, y(x) + .1, 8)], r * 1.28, 'n', n)
            tube(m, [(x - d * .5 * r, y(x) + .1, 8), (x + d * .9 * r, y(x) + .3 * r, 8), (x + d * 2.0 * r, y(x) + .1 * r, 8)], [r * .95, r * 1.05, r * 1.35], 'r', n)
    for x in ((4, 12) if not big else (3.2, 12.8)):
        c = y(x) - R * k(x) * .9
        shide(m, x, c + .2, 8 - (0 if not big else R * .7), 1.0 if not big else 1.5)
        if big:
            shide(m, x, c + .2, 8 + R * .7, 1.5, rot(y=180))
    if big:                                                              # 〆の子: 藁の房
        c = y(8) - R * k(8) * .7
        lathe(m, [(1.3, c, 0), (1.5, c - 1.2, 1.2), (2.2, c - 3.0, 3), (3.0, c - 7.6, 8)], 'r', 9)
        disc(m, 3.0, c - 7.6, 'r', 9, up=False, tone=.7)
        lathe(m, [(1.75, c - 1.0, 1), (1.75, c - 1.9, 2)], 'n', 9)
    else:
        for x in (0.0001, 8):
            if x < 1 and rt == 0:
                continue
            c = y(x) - R * .6
            for j in (-1, 0, 1):
                tube(m, [(x + j * .3, c, 8), (x + j * .8, c - 2.2, 8 + .2 * j), (x + j * 1.2, c - 4.4, 8)], [.34, .30, .14], 'r', 4, False)
    return m


# ---- 絵馬掛け・賽銭箱 --------------------------------------------------------------
def emakake(lf, rt, seed):
    m = mesh(TX['w'], 'w', 'x', 'g', 'n', 't', e=P + 'ema', h=A + 'hiwada', c=A + 'hiwada_kuchi', s=A + 'mikage')
    r = np.random.default_rng(50 + seed)
    for on, x in ((lf, 14.6), (rt, 1.4)):
        if not on:
            obox(m, (x, 12, 8), (1.8, 24, 1.8), 'w')
            obox(m, (x, .8, 8), (3.4, 1.6, 3.4), 's', taper=.85)
            obox(m, (x, 21.6, 8), (1.4, 1.4, 6.4), 'w')
    x0, x1 = (0 if rt else 1.4), (16 if lf else 14.6)
    for y in (18.6, 10.4, 3.4):
        obox(m, ((x0 + x1) / 2, y, 8), (x1 - x0, 1.0, .9), 'x')
    for s in (-1, 1):                                                    # 小さな切妻屋根
        a0, a1 = (-.0 if rt else -1.6), (16 if lf else 17.6)
        R = rot(x=s * 30)
        obox(m, ((a0 + a1) / 2, 24.2, 8 + s * 3.0), (a1 - a0, .9, 7.4), {'up': 'h', 'all': 'c'}, R)
    obox(m, (((-1.6 if not rt else 0) + (17.6 if not lf else 16)) / 2, 26.1, 8), ((17.6 if not lf else 16) - (-1.6 if not rt else 0), 1.3, 1.6), 'x')
    for y in (18.6, 10.4):
        for side in (-1, 1):
            xs = np.array([2.9, 8.0, 13.1]) + r.uniform(-.5, .5, 3)
            for x in xs:
                if r.random() < .10:
                    continue
                for lay in range(1 + (r.random() < .45)):
                    i = int(r.integers(8))
                    u0, v0 = i % 4 * 4, i // 4 * 8
                    R = rot(z=r.uniform(-9, 9), x=side * (5 + lay * 3))
                    c = np.array([x + lay * r.uniform(-.9, .9), y - .3 - lay * .5, 8 + side * (.75 + lay * .45)])
                    w, h = 4.5, 3.9
                    pt = lambda a, b: R @ np.array([a, b, 0]) + c
                    q = [[pt(w / 2, -.9), pt(-w / 2, -.9)], [pt(w / 2, -.9 - h), pt(-w / 2, -.9 - h)]] if side < 0 else [[pt(-w / 2, -.9), pt(w / 2, -.9)], [pt(-w / 2, -.9 - h), pt(w / 2, -.9 - h)]]
                    sheet(m, q, 'e', (u0, v0, u0 + 4, v0 + 8))
                    tube(m, [pt(-.9, -1.1), pt(0, .6), pt(.9, -1.1)], .13, 'n', 3, False)
    return m


def saisen(lf, rt):
    """賽銭箱: 上は斜めの桟。左右へ継げる"""
    m = mesh(P + 'keyaki_y', 'g', w=P + 'keyaki', x=P + 'keyaki_y', t=P + 'kuro', q=P + 'saisen')
    x0, x1 = (0 if rt else .8), (16 if lf else 15.2)
    c, w = (x0 + x1) / 2, x1 - x0
    z0, z1, y0, y1 = 2.0, 14.0, 1.8, 11.0
    obox(m, (c, (y0 + y1) / 2, 8), (w, y1 - y0, z1 - z0), {'north': 'x', 'south': 'x', 'all': 'x'}, off=(c - 8, 0), skip=[s for s, on in (('east', lf), ('west', rt), ('up', True)) if on])
    for z, y in ((z0, -1), (z1, 1)):                                     # 上下の框
        obox(m, (c, y1 + .1, z), (w + (0 if lf and rt else .6), 1.6, 1.5), 'x', off=(c - 8, 0))
        obox(m, (c, y0 + .5, z), (w + (0 if lf and rt else .6), 1.4, 1.2), 'x', off=(c - 8, 3))
    n = 5
    for i in range(n):                                                   # 桟
        z = z0 + 1.5 + (z1 - z0 - 3) * (i + .5) / n
        obox(m, (c, y1 + .1, z), (w, .95, .95), 'x', rot(x=45), off=(c - 8, i))
    obox(m, (c, y1 - 1.6, 8), (w - .4, .1, z1 - z0 - .4), 't', faces=('up',), tone=.5)
    for on, x, s in ((lf, x1, 1), (rt, x0, -1)):
        if not on:
            for z in (z0, z1):
                obox(m, (x, 6.2, z), (1.7, 12.4, 1.7), 'w')
                obox(m, (x, .5, z), (2.3, 1.0, 2.3), 'x')
                for y in (3.0, 10.4):
                    obox(m, (x, y, z), (2.0, 1.5, 2.0), 'g')
            obox(m, (x, y1 + .1, 8), (1.4, 1.5, z1 - z0), 'w')
    obox(m, (8, 6.3, z0 - .25), (6.2, 6.2, .5), {'north': 'q', 'all': 'g'}, uv={'north': (0, 0, 16, 16)})
    return m


# ---- 石の像 ----------------------------------------------------------------------
def daiza():
    m = mesh(TX['s'], 's', q=P + 'hounou')
    slab(m, 7.8, 7.8, 0, 2.2, 's', 4)
    prism(m, [(6.15, 3.3), (7.5, 2.2)], 's', 4)
    prism(m, [(6.2, 12.4), (6.2, 3.0)], 's', 4, faces=(1, 3))
    prism(m, [(6.2, 12.4, 1), (6.2, 3.0, 15)], 'q', 4, faces=(0, 2), us=1.2)
    prism(m, [(7.6, 14.0), (7.0, 13.2), (6.2, 12.4)], 's', 4)
    slab(m, 7.6, 7.6, 14.0, 16, 's', 4)
    return m


def swirl(m, c, d, r, tex, spin=1, w=.62):
    """巻き毛: 石に彫った渦。c=中心 d=外向き"""
    d = np.array(d, float) / np.linalg.norm(d)
    a = np.cross(d, (0, 1, 0))
    a = a / np.linalg.norm(a) if np.linalg.norm(a) > .1 else np.array([1., 0, 0])
    b = np.cross(a, d)
    blob(m, np.array(c) - d * r * .35, r * .95, tex, nu=6, nv=3)
    tube(m, curl(np.array(c) + d * r * .45, r * .80, 1.1, 40, (a * spin, b), 8, r * .12), np.linspace(w * r * .52, w * r * .30, 8), tex, 4)


def komainu(a):
    """狛犬。a=真なら口を開けた阿形、偽なら角のある吽形。北向き、顔は参道の内側へ少し傾く"""
    m = mesh(P + 'koma', s=P + 'koma', d=P + 'hori', t=A + 'mikage', o=A + 'mikage_koke')
    obox(m, (8, .8, 8.2), (12.4, 1.6, 14.6), 'o', taper=.96)
    y = 1.5
    for s in (-1, 1):
        blob(m, (8 + s * 3.3, y + 3.2, 11.0), (2.3, 3.4, 3.4), 's', nu=9, nv=6)                                # 腿
        blob(m, (8 + s * 3.9, y + .8, 7.6), (1.35, 1.0, 2.2), 's', nu=8, nv=4)                                 # 後ろの足先
        tube(m, [(8 + s * 2.3, y + 7.2, 6.4), (8 + s * 2.5, y + 4.0, 5.2), (8 + s * 2.4, y + .9, 4.7)], [1.75, 1.35, 1.2], 's', 8)
        blob(m, (8 + s * 2.4, y + .75, 3.9), (1.5, 1.0, 1.9), 's', nu=8, nv=4)                                 # 前の足先
        for j in (-1, 0, 1):
            obox(m, (8 + s * 2.4 + j * .8, y + .45, 2.15), (.5, .7, .5), 's')
        swirl(m, (8 + s * 4.9, y + 4.4, 11.4), (s, .1, 0), 1.7, 's', s)
        swirl(m, (8 + s * 3.5, y + 6.0, 5.6), (s, .2, -.6), 1.0, 's', s)
    blob(m, (8, y + 3.9, 11.4), (3.3, 3.8, 3.2), 's')
    blob(m, (8, y + 6.4, 8.8), (3.4, 5.0, 3.5), 's', rot(x=-28), nu=11, nv=7)
    blob(m, (8, y + 7.2, 6.2), (3.0, 3.4, 2.5), 's')
    H = Mesh({})                                                                                              # 頭。(0,0,0)=首の付け根の上
    blob(H, (0, .4, .3), (3.3, 3.1, 3.2), 's', nu=11, nv=7)
    blob(H, (0, -.7, -2.7), (2.35, 1.35, 1.7), 's', nu=9, nv=5)
    obox(H, (0, .35, -4.3), (1.7, 1.0, .9), 's', taper=.8)                                                     # 鼻
    for s in (-1, 1):
        obox(H, (s * .45, .10, -4.75), (.45, .4, .2), 'd')
        blob(H, (s * 1.45, 1.62, -2.55), (1.45, .72, 1.0), 's', rot(z=s * 24), nu=7, nv=4)                      # 眉
        blob(H, (s * 1.35, .85, -2.75), (.72, .62, .5), 't', nu=7, nv=4)                                       # 目
        obox(H, (s * 1.22, .74, -3.20), (.36, .38, .2), 'd')
        obox(H, (s * 3.0, 2.0, .2), (.9, 2.2, 1.9), 's', rot(z=s * 34, x=10), taper=.5)                        # 耳
        blob(H, (s * 1.35, -.9, -3.3), (1.05, .85, .9), 's', nu=7, nv=4)                                       # 上唇
        for q, (cx, cy, cz, r) in enumerate(((3.1, -.6, -.4, 1.05), (3.2, .6, 1.4, 1.05), (3.0, -2.2, .2, 1.1), (2.8, -1.0, 2.2, 1.1), (1.7, 2.7, 1.6, 1.0), (2.2, .9, 3.0, 1.0), (1.9, -3.1, -1.0, .95), (2.3, -2.9, 1.7, 1.0))):
            swirl(H, (s * cx, cy, cz), (s * cx, cy * .8, cz * .9), r, 's', s)
    for q, (cy, cz) in enumerate(((3.1, .6), (2.6, 2.4), (.6, 3.5), (-1.6, 3.4))):
        swirl(H, (0, cy, cz), (0, cy, cz), 1.0, 's')
    if a:
        obox(H, (0, -2.0, -2.5), (3.1, 1.5, 1.6), 'd')                                                         # 口の中
        blob(H, (0, -2.95, -2.5), (1.9, .8, 1.5), 's', rot(x=16), nu=9, nv=4)
        for s in (-1, 1):
            obox(H, (s * 1.35, -1.65, -3.45), (.5, .9, .5), 't', taper=.4, tdir=-1)
            obox(H, (s * 1.0, -2.35, -3.6), (.4, .7, .4), 't', taper=.4)
        obox(H, (0, -2.45, -3.0), (1.3, .35, 1.6), 's', rot(x=14))
    else:
        blob(H, (0, -1.9, -2.5), (1.9, .85, 1.5), 's', nu=9, nv=4)
        obox(H, (0, -1.5, -3.3), (2.7, .22, 1.2), 'd')
        for s in (-1, 1):
            obox(H, (s * 1.2, -1.55, -3.9), (.42, .8, .4), 't', taper=.4)
        lathe(H, [(.05, 5.3), (.6, 4.2), (.8, 3.0)], 's', 7, (0, 0))
    m.add(place(H, rot(y=16 if a else -16, x=-3), (8, y + 11.4, 5.9)))
    for i, (dx, h, r, tw) in enumerate(((0, 9.6, 1.5, .3), (-1.6, 7.0, 1.2, -1.0), (1.6, 7.0, 1.2, 1.0))):     # 炎のように立つ尾
        q = np.linspace(0, 1, 7)
        pts = [(8 + dx * (.4 + 1.1 * t) + tw * np.sin(t * 4) * .5, y + 3.2 + h * t, 14.0 + .9 * np.sin(t * 3.2)) for t in q]
        tube(m, pts, [r * (.75 + .9 * np.sin(np.pi * min(1, t * 1.05)) * .6) * (1 - t ** 5) + .05 for t in q], 's', 7)
    swirl(m, (6.3, y + 5.0, 14.7), (-.3, 0, 1), 1.2, 's', -1)
    swirl(m, (9.7, y + 5.0, 14.7), (.3, 0, 1), 1.2, 's', 1)
    return m


def kitsune(key):
    """稲荷の狐の像。key=真なら鍵を、偽なら宝珠をくわえる。赤い前掛け"""
    m = mesh(P + 'shiroishi', 'g', s=P + 'shiroishi', d=P + 'hori', c=P + 'maekake', a=P + 'shu', t=A + 'mikage')
    obox(m, (8, .7, 8.2), (10.6, 1.4, 13.6), 't', taper=.96)
    y = 1.3
    for s in (-1, 1):
        blob(m, (8 + s * 2.3, y + 2.6, 10.8), (1.8, 2.9, 3.0), 's', nu=9, nv=6)
        blob(m, (8 + s * 2.7, y + .6, 7.6), (.95, .75, 2.1), 's', nu=7, nv=4)
        tube(m, [(8 + s * 1.5, y + 7.6, 6.4), (8 + s * 1.45, y + 4.0, 4.9), (8 + s * 1.4, y + .8, 4.3)], [1.35, .92, .78], 's', 8)
        blob(m, (8 + s * 1.4, y + .55, 3.6), (.95, .65, 1.3), 's', nu=7, nv=4)
    tube(m, [(8, y + 2.2, 11.8), (8, y + 4.6, 10.4), (8, y + 7.2, 8.0), (8, y + 9.6, 6.4), (8, y + 11.6, 6.0)], [2.5, 2.9, 2.5, 1.8, 1.45], 's', 10)
    blob(m, (8, y + 7.2, 6.2), (2.1, 2.9, 1.7), 's')
    H = Mesh({})
    blob(H, (0, .2, .2), (2.15, 1.9, 2.2), 's', nu=10, nv=6)
    tube(H, [(0, .1, -.8), (0, -.25, -2.6), (0, -.55, -4.2), (0, -.6, -4.75)], [1.55, 1.05, .66, .30], 's', 8, squash=.85)
    obox(H, (0, -.25, -4.7), (.6, .5, .4), 'd')
    for s in (-1, 1):
        obox(H, (s * 1.05, .62, -1.72), (1.05, .30, .4), 'd', rot(z=s * 20, y=-s * 32))                          # 切れ長の目
        obox(H, (s * 1.12, .98, -1.62), (1.25, .22, .4), 'a', rot(z=s * 24, y=-s * 32))                         # 朱の目尻
        obox(H, (s * .62, -1.0, -3.2), (.18, .16, 2.4), 'd', rot(y=-s * 14))
        R = rot(z=-s * 14, x=6)
        b = np.array([s * 1.25, 1.35, .5])
        e = [R @ np.array(q) + b for q in ((-.95, 0, .35), (.95, 0, .35), (0, 0, -.8), (s * .15, 3.6, .1))]        # 耳
        for tri, tx in (((0, 3, 1), 's'), ((1, 3, 2), 's'), ((2, 3, 0), 's')):
            for g in (1, -1):
                q = [e[i] for i in tri][::g]
                planar(H, [q[0], q[1], q[2], q[0]], tx)
        f = [R @ np.array(q) + b for q in ((-.55, .35, -.38), (.55, .35, -.38), (s * .12, 2.8, -.14))]
        planar(H, [f[2], f[0], f[1], f[2]], 'a')
        planar(H, [f[2], f[1], f[0], f[2]], 'a')
    if key:                                                                                                 # 蔵の鍵
        tube(H, [(-2.6, -1.15, -3.6), (2.0, -1.15, -3.6)], .26, 'g', 5)
        for dx in (1.5, 2.1):
            obox(H, (dx, -1.75, -3.6), (.32, 1.2, .4), 'g')
        tube(H, [(-3.1 + .62 * np.cos(q), -1.15 + .62 * np.sin(q), -3.6) for q in np.linspace(0, TAU, 9)], .2, 'g', 4, False)
    else:
        lathe(H, [(.03, .55), (.35, .1), (.95, -.7), (1.05, -1.3), (.7, -1.95), (.02, -2.2)], 'g', 10, (0, -4.0))
    m.add(place(H, rot(y=14 if key else -14, x=-4), (8, y + 12.6, 5.6)))
    q = np.linspace(0, 1, 11)                                                                              # 高く立つ尾
    pts = [(8 + .8 * np.sin(t * 5), y + 1.8 + 13.4 * t, 13.4 + 1.5 * np.sin(t * 3.4) - 1.6 * t * t) for t in q]
    tube(m, pts, [.8 + 1.65 * np.sin(np.pi * t ** .72) if t < 1 else .05 for t in q], 's', 9)
    # 前掛け: 首から胸へ
    n = 7
    row = lambda r, h, dz, w: [(8 + r * np.sin(a), h + abs(np.sin(a)) * .5, 6.2 - r * np.cos(a) * 1.0 + dz) for a in np.linspace(w, -w, n)]
    Gd = [row(1.95, y + 10.6, 0, 1.7), row(2.5, y + 8.8, -.1, 1.45), row(2.75, y + 6.6, .1, 1.25), row(2.75, y + 5.0, .45, 1.1)]
    sheet(m, Gd, 'c', (0, 0, 16, 16))
    tube(m, [(8 + 1.9 * np.sin(a), y + 10.7 + .3 * np.cos(a), 6.3 - 1.9 * np.cos(a)) for a in np.linspace(0, TAU, 13)], .36, 'a', 5, False)
    for s in (-1, 1):
        blob(m, (8 + s * .8, y + 10.8, 8.4), (.85, .55, .4), 'a', rot(z=s * 25), nu=6, nv=4)
    return m


# ---- 鳴り物 ----------------------------------------------------------------------
def drum(r0, r1, L, skin, n=16, rows=1):
    """胴を y 軸に置いた太鼓（あとで寝かせる）。r0=面 r1=胴の一番太い所"""
    m = Mesh({'q': P + skin, 'e': P + 'keyaki', 'k': P + 'kuro', 'g': A + 'kin', 'w': P + 'shide'})
    H = L / 2
    pr = [(r0 + (r1 - r0) * (1 - (y / H) ** 2) ** .8, y) for y in np.linspace(H, -H, 9)]
    cir = 16 * max(1, round(r1 * TAU / 16))
    lathe(m, [(r, y, 8 - y) for r, y in pr], 'e', n, (0, 0), u=(0, cir), sharp=60)
    for s in (1, -1):
        y = s * H
        a, b = (y + .02, y - .9) if s > 0 else (y + .9, y - .02)
        lathe(m, [(r0 + .22, a, 1), (r0 + .38, b, 2)] if s > 0 else [(r0 + .38, a, 1), (r0 + .22, b, 2)], 'w', n, (0, 0), tone=.86)
        for i in range(n):
            p = [np.array([-np.sin(q), 0, -np.cos(q)]) * (r0 + .22) for q in (TAU * i / n, TAU * (i + 1) / n)]
            o = np.array([0, y + s * .02, 0])
            Q = [o, o + p[0], o + p[1], o] if s > 0 else [o, o + p[1], o + p[0], o]
            quad(m, Q, [(8 + s * q[0] / (r0 + .22) * 7.9, 8 + q[2] / (r0 + .22) * 7.9) for q in Q], 'q')
        for j in range(rows):                                                      # 鋲
            c = n * 2 if r0 > 7 else n + 4
            for i in range(c):
                q = TAU * (i + j * .5) / c
                rr = r0 + .34 + (r1 - r0) * .13 * (j + 1)
                obox(m, (rr * np.sin(q), y - s * (1.25 + j * 1.1), rr * np.cos(q)), (.55, .55, .36), 'k', rot(y=np.degrees(q)), tone=1.5)
    return m


def taiko():
    m = mesh(P + 'keyaki', 'u', 'g', 'n', w=G + 'kogecha', v=P + 'shu')
    m.add(place(drum(5.2, 6.3, 9.6, 'kawa'), rot(x=90 - 14), (8, 9.0, 8)))
    for s in (-1, 1):                                                               # 朱の台: 左右の枠と支え
        for z, t in ((4.2, 12), (11.8, -12)):
            obox(m, (8 + s * 5.6, 3.6, z), (1.2, 7.4, 1.4), 'v', rot(x=t))
        obox(m, (8 + s * 5.6, .7, 8), (1.6, 1.4, 13.4), 'v')
        obox(m, (8 + s * 5.6, .7, 1.5), (1.75, 1.55, .8), 'g')
        obox(m, (8 + s * 5.6, .7, 14.5), (1.75, 1.55, .8), 'g')
        obox(m, (8 + s * 5.6, 5.4, 8), (1.0, 1.1, 8.4), 'v')
        tube(m, [(8 + s * 6.1, 9.0 + .95 * np.sin(q), 8 + .95 * np.cos(q)) for q in np.linspace(0, TAU, 9)], .24, 'g', 4, False)
    for z in (3.4, 12.6):
        obox(m, (8, 2.0, z), (11.0, 1.2, 1.2), 'v')
    for s, z in ((1, 0), (-1, 0)):                                                  # ばち二本、台の前の桟に
        obox(m, (8 + s * 1.6, 2.95, 3.3), (6.6, .75, .75), 'w', rot(y=s * 9))
    return m


def oodaiko():
    m = mesh(P + 'keyaki', 'u', 'g', 'n', w=G + 'kogecha', v=P + 'shu', k=P + 'kuro')
    m.add(place(drum(9.4, 11.6, 17, 'kawa_tomoe', 24, 2), rot(x=90), (8, 20.2, 8)))
    for s in (-1, 1):
        for z in (3.2, 12.8):
            obox(m, (8 + s * 8.6, 7.6, z), (2.0, 15.2, 2.0), 'v', rot(z=s * 6))
            obox(m, (8 + s * 9.4, .8, z), (2.8, 1.6, 2.8), 'k')
            obox(m, (8 + s * 9.35, 2.4, z), (2.5, 1.2, 2.5), 'g')
        obox(m, (8 + s * 8.2, 12.4, 8), (1.8, 2.4, 13.6), 'v')
        obox(m, (8 + s * 6.6, 11.4, 8), (4.6, 2.2, 10.2), 'k', rot(z=-s * 36))      # 胴を受ける枕
        obox(m, (8 + s * 8.9, 5.0, 8), (1.4, 1.8, 11), 'v')
        for z in (4.2, 11.8):
            tube(m, [(8 + s * 11.8, 20.2 + 1.5 * np.sin(q), z + 1.5 * np.cos(q)) for q in np.linspace(0, TAU, 11)], .34, 'g', 4, False)
            obox(m, (8 + s * 11.3, 21.6, z), (1.0, 1.0, 1.0), 'g')
    for z in (2.6, 13.4):
        obox(m, (8, 4.8, z), (17.4, 2.0, 1.5), 'v')
        obox(m, (8, 11.2, z), (14.6, 1.8, 1.3), 'v')
        for x in (3.2, 8, 12.8):
            obox(m, (x, 7.9, z), (1.0, 5.0, 1.0), 'v')
    return m


def bonshou_body():
    """梵鐘。丈2ブロックの上端から吊る。撞座の蓮、乳、竜頭"""
    m = mesh(P + 'bonshou', b=P + 'dou', q=P + 'bonshou', d=P + 'hori')
    n = 18
    pr = [(6.2, 25.6, .3), (6.9, 23.4, 2.0), (7.25, 19.0, 5.6), (7.45, 13.0, 10.4), (7.9, 7.0, 14.2), (8.5, 4.6, 15.8)]
    lathe(m, pr, 'q', n)
    lathe(m, [(.8, 28.0), (3.4, 27.4), (5.4, 26.6), (6.2, 25.6)], 'b', n)
    lathe(m, [(8.5, 4.6), (8.75, 3.6), (8.5, 2.9)], 'b', n)
    lathe(m, [(7.4, 2.9), (7.2, 5.4), (6.6, 14), (5.6, 24), (.1, 26)], 'd', n)              # 内側
    for i in range(n):
        a, b = (np.array([-np.sin(q), 0, -np.cos(q)]) for q in (TAU * i / n, TAU * (i + 1) / n))
        o = np.array([8, 2.9, 8])
        planar(m, [o + b * 8.5, o + a * 8.5, o + a * 7.4, o + b * 7.4][::-1], 'b', tone=.8)
    for y, r in ((23.6, 6.95), (13.2, 7.55), (7.3, 7.95)):                                    # 帯の盛り上がり
        lathe(m, [(r, y + .55), (r + .28, y + .35), (r + .28, y - .35), (r, y - .55)], 'b', n)
    for k in range(4):
        q0 = TAU * k / 4
        for i in range(-1, 2):
            for j in range(3):
                a = q0 + TAU / 8 + i * .24
                y = 21.9 - j * 2.15
                r = 7.05 + (21.9 - y) * .035
                obox(m, (8 + r * np.sin(a), y, 8 + r * np.cos(a)), (.8, .8, .9), 'b', rot(y=np.degrees(a)), taper=1.)
    for s in (-1, 1):
        blob(m, (8, 9.6, 8 + s * 7.55), (1.7, 1.7, .55), 'b', nu=10, nv=4)
        tube(m, [(8 + s * .4, 27.4, 8), (8 + s * 2.0, 28.6, 8), (8 + s * 1.9, 30.2, 8), (8, 30.9, 8)], [.95, .85, .75, .7], 'b', 6)    # 竜頭
        blob(m, (8 + s * 2.4, 28.2, 8), (1.1, .9, .8), 'b', nu=7, nv=4)
    return m


def bonshou_hook():
    m = mesh(TX['t'], 't')
    tube(m, [(8 + .0, 30.4 + .9 * np.sin(q), 8 + 1.1 * np.cos(q)) for q in np.linspace(0, TAU, 11)], .42, 't', 5, False)
    obox(m, (8, 31.6, 8), (3.4, .8, 3.4), 't')
    return m


def hanshou_body():
    m = mesh(P + 'hanshou', b=P + 'dou', q=P + 'hanshou', d=P + 'hori')
    n = 14
    lathe(m, [(3.1, 13.0, .3), (3.55, 11.6, 2.4), (3.8, 7.6, 8), (4.2, 4.0, 13.6), (4.6, 2.6, 15.8)], 'q', n)
    lathe(m, [(.6, 14.2), (1.9, 13.9), (3.1, 13.0)], 'b', n)
    lathe(m, [(4.6, 2.6), (4.75, 2.0), (4.6, 1.6)], 'b', n)
    lathe(m, [(3.9, 1.6), (3.6, 5), (3.0, 11.6), (.1, 13)], 'd', n)
    for i in range(n):
        a, b = (np.array([-np.sin(q), 0, -np.cos(q)]) for q in (TAU * i / n, TAU * (i + 1) / n))
        o = np.array([8, 1.6, 8])
        planar(m, [o + b * 4.6, o + a * 4.6, o + a * 3.9, o + b * 3.9][::-1], 'b', tone=.8)
    tube(m, [(8 + 1.0 * np.cos(q), 14.0 + 1.1 * np.sin(q), 8) for q in np.linspace(0, np.pi, 7)], .4, 'b', 5, False)
    return m


def hanshou_hook():
    m = mesh(TX['t'], 't', 'w', 'n')
    tube(m, [(8, 15.0 + .7 * np.sin(q), 8 + .8 * np.cos(q)) for q in np.linspace(0, TAU, 9)], .26, 't', 4, False)
    obox(m, (8, 15.7, 8), (2.2, .6, 2.2), 't')
    return m


def suzuo_body():
    """鈴緒: 真鍮の大鈴と、紅白の太い綱"""
    m = mesh(A + 'kin', 'g', 'n', 't', c=P + 'kouhaku', d=P + 'hori', r=P + 'fusa')
    blob(m, (8, 26.4, 8), (3.9, 3.7, 3.9), 'g', nu=14, nv=9)
    lathe(m, [(3.95, 26.9), (4.2, 26.6), (4.2, 26.1), (3.95, 25.8)], 'g', 14)
    obox(m, (8, 23.9, 8), (7.0, .8, 1.0), 'd')                                                # 鈴の口
    tube(m, [(8 + 1.0 * np.cos(q), 30.3 + 1.0 * np.sin(q), 8) for q in np.linspace(0, TAU, 9)], .32, 'g', 5, False)
    ys = np.linspace(23.2, 5.4, 19)
    for a in (0, np.pi):
        tube(m, [(8 + .62 * np.cos(y * .9 + a), y, 8 + .62 * np.sin(y * .9 + a)) for y in ys], .92, 'c', 7, vs=1.1)
    lathe(m, [(1.75, 6.6), (2.0, 5.9), (1.75, 5.2)], 'g', 10)
    lathe(m, [(1.5, 5.4, 0), (1.9, 3.6, 2), (2.5, .8, 5)], 'r', 10)
    disc(m, 2.5, .8, 'r', 10, up=False, tone=.7)
    return m


def suzuo_hook():
    m = mesh(TX['w'], 'w', 't')
    obox(m, (8, 31.5, 8), (3.0, 1.0, 3.0), 't')
    return m


# ---- 登録 ------------------------------------------------------------------------
def put(o, m, name):
    o.put(_path(P + name), m.json(), True)
    return P + name


def tall_block(o, id, m, height, moss=None):
    """丈のある物: 部品ごとのモデル → facing×part の状態"""
    st = {}
    for i, q in enumerate(tall(m, height)):
        n = put(o, q, f'{id}/{i}')
        for f, y in TURN.items():
            st[f'facing={f},part={i}'] = v(n, y)
    for i in range(height, 3):
        st[f'part={i}'] = v(P + id + '/0')
    o.variants(id, st)


def torii(o):
    wood = dict(tool='axe', sound='wood', hardness=1.8, map='red', open=True, fire=[5, 5], fuel=300)
    for s, z in SIZE.items():
        pre = 'torii_' + ('' if s == 'chu' else s + '_')
        r = z['r']
        ja, en = z['ja'], z['en']
        # 柱
        id = pre + 'hashira'
        o.block(id, f'{ja}の柱', f'{en} Pillar', 'torii_post', beam=pre + 'nuki', boxes=[[8 - r, 0, 8 - r, 8 + r, 16, 8 + r]], use='縦に積む。一番下に根巻と台石が付き、貫が隣に来ると貫いて楔と木鼻が出る', mates=pre + 'nuki ' + pre + 'kasagi',
                states='base north south west east（置けば自動） waterlogged', btags=['ninkai:torii'], itags=['ninkai:torii'], **wood)
        a, b = put(o, t_post(z, False), f'{s}/post'), put(o, t_post(z, True), f'{s}/base')
        arm, nose = put(o, t_arm(z, False), f'{s}/arm'), put(o, t_arm(z, True), f'{s}/nose')
        mp = [{'when': {'base': 'false'}, 'apply': v(a)}, {'when': {'base': 'true'}, 'apply': v(b)}]
        opp = dict(east='west', west='east', north='south', south='north')
        for d, y in dict(east=0, south=90, west=180, north=270).items():
            mp += [{'when': {d: 'true'}, 'apply': v(arm, y)}, {'when': {d: 'false', opp[d]: 'true'}, 'apply': v(nose, y)}]
        o.state(id, {'multipart': mp})
        item(o, id, b, show(.95 if s != 'dai' else .8))
        # 貫
        h, d = z['nuki']
        id = pre + 'nuki'
        o.block(id, f'{ja}の貫', f'{en} Tie Beam', 'span', body=id, boxes=[[0, 8 - h / 2, 8 - d / 2, 16, 8 + h / 2, 8 + d / 2]], use='柱と柱の間に渡す', mates=pre + 'hashira', states='facing left right post waterlogged', itags=['ninkai:torii'], **wood)
        n = put(o, t_nuki(z, 0, 16), f'{s}/nuki')
        o.variants(id, {f'facing={f}': v(n, y) for f, y in TURN.items()})
        item(o, id, n, show(1.1))
        # 笠木
        (h1, d1), (h2, d2) = z['shima'], z['kasa']
        id = pre + 'kasagi'
        o.block(id, f'{ja}の笠木', f'{en} Crown Beam', 'span', body=id, boxes=[[0, 0, max(0, 8 - d2 / 2), 16, min(16, h1 + h2 + 1), min(16, 8 + d2 / 2)]], use='柱の上に渡す。両端の二つが反り上がる。柱から1つ外まで伸ばすと美しい', mates=pre + 'hashira',
                states='facing left right(端までの距離 0..2) post(下が柱) waterlogged', itags=['ninkai:torii'], **wood)
        dw = put(o, t_daiwa(z), f'{s}/daiwa')
        mp = [{'when': {'post': 'true'}, 'apply': v(dw)}]
        for l in range(3):
            for q in range(3):
                n = put(o, t_kasagi(z, l, q), f'{s}/kasagi_{l}{q}')
                mp += [{'when': {'facing': f, 'left': str(l), 'right': str(q)}, 'apply': v(n, y)} for f, y in TURN.items()]
        o.state(id, {'multipart': mp})
        item(o, id, P + f'{s}/kasagi_00', show(.85, .5) if s != 'dai' else show(.62, -4))
        L = 'hashira_shu'
        if s == 'ko':
            o.shapeless(pre + 'hashira', 3, ['torii_hashira'])
            o.shapeless(pre + 'nuki', 3, ['torii_nuki'])
            o.shapeless(pre + 'kasagi', 3, ['torii_kasagi'])
        elif s == 'chu':
            o.shaped(pre + 'hashira', 3, ['L', 'L', 'L'], L=L)
            o.shaped(pre + 'nuki', 4, ['LL'], L=L)
            o.shaped(pre + 'kasagi', 3, ['KKK', 'LLL'], K='minecraft:black_dye', L=L)
        else:
            o.shaped(pre + 'hashira', 1, ['TT', 'TT'], T='torii_hashira')
            o.shaped(pre + 'nuki', 1, ['TT', 'TT'], T='torii_nuki')
            o.shaped(pre + 'kasagi', 1, ['TT', 'TT'], T='torii_kasagi')
        if s != 'ko':
            id = pre + 'gaku'
            k = r / 4.5
            o.block(id, f'{ja}の額', f'{en} Name Plaque', 'facing', boxes=[[8 - 5.5 * min(k, 1.45), 1, 8 - 3 * k, 8 + 5.5 * min(k, 1.45), 15.5, 8 + 3 * k]], use='中央の貫と笠木の間に立てる額束。文字は「結」', mates=pre + 'nuki ' + pre + 'kasagi', states='facing waterlogged', itags=['ninkai:torii'], **wood)
            n = put(o, t_gaku(z), f'{s}/gaku')
            o.variants(id, {f'facing={f}': v(n, y) for f, y in TURN.items()})
            item(o, id, n, show(.95))
            o.shaped(id, 1, ['GLG', 'IPI', 'GLG'], G='minecraft:gold_nugget', L='torii_nuki', I='minecraft:black_dye', P='#minecraft:planks')


def build(o):
    textures()
    t = Tex(32, 32, 'enshu', seed=420, tone=.52, wrap=False, steps=14)                         # 狐の前掛け
    cloth(t, 3, .10)
    e = np.minimum(np.minimum(t.X, 31 - t.X), 31 - t.Y)
    t.fill('kinari', (e >= 2) & (e < 3.2), .62)
    m = np.zeros((32, 32), bool)
    stamp(m, shirushi('shippou', 11), 16, 17)
    t.fill('kin', m, .62)
    t.keep[:] = True
    t.save(P + 'maekake')
    t = Tex(32, 32, 'enshu', seed=421, tone=.50, steps=14)                                      # 房
    t.tone += t.noise(1.5, 20, 1) * .16
    t.fill('kinari', np.mod(t.X, 8) < 3)
    t.save(P + 'fusa')
    t = Tex(64, 64, 'kogecha', seed=422, tone=.40, wrap=False, steps=14)                          # 賽銭箱の札
    t.tone += t.noise(26, 5, 1) * .08
    e = np.minimum(np.minimum(t.X, 63 - t.X), np.minimum(t.Y, 63 - t.Y))
    t.fill('kin', e < 4, .54)
    t.edges(e < 4, .14, -.18)
    m = np.zeros((64, 64), bool)
    stamp(m, moji('賽', 27), 46, 32)
    stamp(m, moji('銭', 27), 18, 32)
    t.drop(m, 1, -.12)
    t.fill('kin', m, .64)
    t.keep[:] = True
    t.save(P + 'saisen')

    torii(o)
    for id, big, ja, en, use, bx in (('shimenawa', False, '注連縄', 'Shimenawa Rope', '鳥居・神木・岩・社の軒に。横へつなぐと中ほどがたるむ', [[0, 4, 6.4, 16, 15, 9.6]]), ('shimenawa_dai', True, '大注連縄', 'Great Shimenawa', '拝殿の正面・大鳥居。藁の房が下がる', [[0, 2, 4, 16, 15, 12]])):
        o.block(id, ja, en, 'span', tool=None, sound='straw', hardness=.4, map='yellow', open=True, no_collision=True, string=True, fire=[30, 60], fuel=100, boxes=bx, use=use, states='facing left right(端までの距離 0..2) waterlogged', mates='torii_*')
        q = {}
        for l in range(3):
            for r in range(3):
                n = put(o, shimenawa(l, r, big), f'{id}/{l}{r}')
                for f, y in TURN.items():
                    q[f'facing={f},left={l},right={r}'] = v(n, y)
        o.variants(id, q)
        item(o, id, P + f'{id}/00', show(.72 if big else .95, .5, 0))
    o.shaped('shimenawa', 3, ['WWW', 'P P'], W='minecraft:wheat', P='minecraft:paper')
    o.shaped('shimenawa_dai', 1, ['RRR', 'HPH'], R='shimenawa', H='minecraft:wheat', P='minecraft:paper')

    wood = dict(tool='axe', sound='wood', hardness=1.4, map='wood', open=True, fire=[5, 20], fuel=200)
    o.block('emakake', '絵馬掛け', 'Ema Rack', 'span', boxes=[[0, 0, 5, 16, 24, 11]], use='願いを書いた絵馬を掛ける。横へつながる。丈は1.6ブロックなので上のマスは空ける', states='facing left right waterlogged', **wood)
    q = {}
    for l in (0, 1):
        for r in (0, 1):
            ns = [put(o, emakake(l, r, i), f'emakake/{l}{r}_{i}') for i in range(3)]
            for f, y in TURN.items():
                for a in ((0,) if not l else (1, 2)):
                    for b in ((0,) if not r else (1, 2)):
                        q[f'facing={f},left={a},right={b}'] = [v(n, y) for n in ns]
    o.variants('emakake', q)
    item(o, 'emakake', P + 'emakake/00_0', show(.66, -4.5, 20))
    o.shaped('emakake', 2, ['SSS', 'PPP', 'S S'], S='#minecraft:wooden_slabs', P='#minecraft:wooden_pressure_plates')
    o.block('saisenbako', '賽銭箱', 'Offering Box', 'offering', boxes=[[0, 0, 1.5, 16, 12, 14.5]], use='銭や金の粒を手に触ると投げ入れ、しばらく幸運。横へつながる', states='facing left right waterlogged', **{**wood, 'hardness': 2})
    q = {}
    for l in (0, 1):
        for r in (0, 1):
            n = put(o, saisen(l, r), f'saisenbako/{l}{r}')
            for f, y in TURN.items():
                for a in ((0,) if not l else (1, 2)):
                    for b in ((0,) if not r else (1, 2)):
                        q[f'facing={f},left={a},right={b}'] = v(n, y)
    o.variants('saisenbako', q)
    item(o, 'saisenbako', P + 'saisenbako/00', show(.95, 1.5, 25))
    o.shaped('saisenbako', 1, ['SSS', 'P P', 'GPG'], S='minecraft:stick', P='#minecraft:planks', G='minecraft:gold_nugget')
    o.tag('item', 'ninkai:saisen', 'ninkai:mon', 'minecraft:gold_nugget', 'minecraft:iron_nugget', 'minecraft:emerald')
    o.say('tag.item.ninkai.saisen', '賽銭になる物', 'Offerings')
    o.say('tag.item.ninkai.torii', '鳥居の部材', 'Torii Parts')
    o.say('message.ninkai.saisenbako', '願いが届いた気がする。しばらく運が向く。', 'Your wish feels heard. Luck is with you for a while.')

    stone = dict(tool='pickaxe', sound='stone', hardness=1.8, map='stone', open=True)
    for id, ja, en, fn, use, bx, d in (
            ('daiza', '石の台座', 'Statue Pedestal', daiza, '狛犬や狐を載せる。前後に「奉納」', [[.4, 0, .4, 15.6, 16, 15.6]], (.9, 0)),
            ('komainu_a', '狛犬（阿形）', 'Guardian Lion-Dog (Open Mouth)', lambda: komainu(True), '社の右手（向かって右）。口を開ける', [[2, 0, 1, 14, 9, 15.5], [3.5, 9, 1.5, 12.5, 16, 10]], (.92, -1)),
            ('komainu_un', '狛犬（吽形）', 'Guardian Lion-Dog (Closed Mouth)', lambda: komainu(False), '社の左手（向かって左）。口を閉じ、角がある', [[2, 0, 1, 14, 9, 15.5], [3.5, 9, 1.5, 12.5, 16, 10]], (.92, -1)),
            ('kitsune_zou_kagi', '狐の像（鍵）', 'Fox Statue (Key)', lambda: kitsune(True), '稲荷の社。向かって右に', [[3, 0, 1.5, 13, 9, 15], [4.5, 9, 1, 11.5, 16, 9]], (.92, -1)),
            ('kitsune_zou_tama', '狐の像（宝珠）', 'Fox Statue (Jewel)', lambda: kitsune(False), '稲荷の社。向かって左に', [[3, 0, 1.5, 13, 9, 15], [4.5, 9, 1, 11.5, 16, 9]], (.92, -1))):
        o.block(id, ja, en, 'facing', boxes=bx, use=use, states='facing waterlogged', mates='daiza', **stone)
        n = put(o, fn(), id)
        o.variants(id, {f'facing={f}': v(n, y) for f, y in TURN.items()})
        item(o, id, n, show(*d, 30))
        if id != 'daiza':
            o.cut(id, 1, 'minecraft:stone' if 'koma' in id else 'minecraft:diorite')
    o.shaped('daiza', 2, ['SSS', ' S ', 'SSS'], S='minecraft:stone')

    drums = dict(tool='axe', sound='wood', hardness=1.4, open=True, map='brown', fire=[5, 20])
    bells = dict(tool='pickaxe', sound='metal', hardness=2.5, open=True, map='teal', hang=True)
    o.block('taiko', '太鼓', 'Taiko Drum', 'strike', strike='block.taiko', rim='block.taiko_rim', reach=2, vary=.04, boxes=[[1.5, 0, 1.2, 14.5, 15.2, 14.8]], use='触る・殴る・手裏剣を当てる・レッドストーンで鳴る。横は縁の音', states='facing part powered waterlogged', **drums)
    tall_block(o, 'taiko', taiko(), 1)
    put(o, taiko(), 'taiko/item')
    item(o, 'taiko', P + 'taiko/item', show(.95, 0, 25))
    o.block('oodaiko', '大太鼓', 'Great Taiko', 'strike', strike='block.oodaiko', rim='block.taiko_rim', reach=4, vary=.03, height=2, boxes=[[0, 0, 1.5, 16, 16, 14.5]], boxes_1=[[0, 0, 0, 16, 15.6, 16]], use='道場・大門の楼・祭りの櫓。丈2、左右へ少しはみ出す',
            states='facing part powered waterlogged', **{**drums, 'hardness': 2})
    tall_block(o, 'oodaiko', oodaiko(), 2)
    put(o, oodaiko(), 'oodaiko/item')
    item(o, 'oodaiko', P + 'oodaiko/item', show(.52, -8, 25))
    for id, ja, en, body, hook, h, snd, reach, use, bx, d, kind in (
            ('bonshou', '梵鐘', 'Temple Bell', bonshou_body, bonshou_hook, 2, 'block.bonshou', 9, '寺の鐘楼。144ブロック先まで響く。丈2、上から吊る', dict(boxes=[[0, 3, 0, 16, 16, 16]], boxes_1=[[1, 0, 1, 15, 10, 15], [6, 10, 6, 10, 16, 10]]), (.6, -8), 'bell'),
            ('hanshou', '半鐘', 'Fire Bell', hanshou_body, hanshou_hook, 1, 'block.hanshou', 5, '火の見櫓・門。急を告げる鐘', dict(boxes=[[3.4, 1.6, 3.4, 12.6, 16, 12.6]]), (1.2, 0), 'bell'),
            ('suzuo', '鈴緒', 'Shrine Bell Rope', suzuo_body, suzuo_hook, 2, 'block.suzuo', 1.5, '拝殿の正面、賽銭箱の上。綱を引いて鳴らす。丈2、上から吊る', dict(boxes=[[5.5, 0, 5.5, 10.5, 16, 10.5]], boxes_1=[[4, 6, 4, 12, 16, 12], [6, 0, 6, 10, 6, 10]]), (.62, -8), 'rope')):
        if kind == 'rope':
            o.block(id, ja, en, 'strike', strike=snd, reach=reach, vary=.04, height=h, moving=kind, no_collision=True, use=use, states='facing part powered waterlogged', **bx, **{**bells, 'hardness': 1, 'map': 'red'})
        else:
            o.block(id, ja, en, 'strike', strike=snd, reach=reach, vary=.015, height=h, moving=kind, use=use, states='facing part powered waterlogged', **bx, **bells)
        tall_block(o, id, hook(), h)
        put(o, body(), f'{id}/body')
        it = body()
        k = hook()
        it.textures.update(k.textures)
        it.q += k.q
        it.textures['particle'] = body().textures['particle']
        put(o, it, f'{id}/item')
        item(o, id, f'{P}{id}/item', show(*d, 25))
    o.shaped('taiko', 1, ['LPL', 'PCP', 'SPS'], L='minecraft:leather', P='#minecraft:planks', C='minecraft:string', S='minecraft:stick')
    o.shaped('oodaiko', 1, ['LTL', 'TRT', 'HHH'], L='minecraft:leather', T='taiko', R='minecraft:red_dye', H='#minecraft:logs')
    o.shaped('bonshou', 1, [' I ', 'CCC', 'CCC'], I='minecraft:iron_ingot', C='minecraft:copper_block')
    o.shaped('hanshou', 1, [' I ', 'CCC', 'C C'], I='minecraft:iron_ingot', C='minecraft:copper_ingot')
    o.shaped('suzuo', 1, ['GGG', ' R ', ' W '], G='minecraft:gold_ingot', R='minecraft:lead', W='minecraft:red_wool')
