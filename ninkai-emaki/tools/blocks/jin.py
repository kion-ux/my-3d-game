"""陣の道具。黒縄衆の砦を組む物: 丸太の杭と縄、竹矢来、逆茂木、陣幕、幟と馬印、立て盾、槍掛け、黒い縄、檻、床几、具足櫃、絵図台、縄梯子。

黒縄衆の印は「縄の輪」。朱の縄を輪に結び、結び目の尾を二本垂らす。黒い布に朱、が敵の目印になる。
"""
import numpy as np

from art.form import *  # noqa: F403
from art.gen import Y as TURN
from art.gen import v
from art.mat import *  # noqa: F403
from art.model import _path
from art.tex import Tex
from blocks import yashiro
from blocks.akari import item, moji, show, stamp

P = 'ninkai:block/jin/'
A = 'ninkai:block/akari/'
S = 'ninkai:block/yashiro/'
M = 'ninkai:block/mura/'
TAU = 2 * np.pi
KURO = (0x0F0D14, 0x24212B, 0x4A4654)
SHU = (0x4E1216, 0xB23A2C, 0xE8785A)
TX = dict(k=P + 'kui', K=P + 'kui_kuchi', n=P + 'akanawa', N=P + 'kuronawa', c=P + 'nuno', b=M + 'take', w=A + 'ki', x=A + 'ki_y', t=M + 'tetsu', u=S + 'kuro', g=A + 'kin', s=A + 'mikage', i=P + 'ita', f=P + 'fusa', r=P + 'kurowara')


def mesh(particle, keys, **tx):
    return Mesh({**{k: TX[k] for k in keys}, **tx, 'particle': particle}, render='cutout')


def nawa_no_wa(n, S_=6):
    """印: 縄の輪。撚りの刻みの入った輪と、下の結び目から垂れる二本の尾"""
    y, x = (np.mgrid[0:n * S_, 0:n * S_] + .5) / (n * S_) * 2 - 1
    y = y + .16
    d, a = np.hypot(x, y), np.arctan2(y, x)
    ring = abs(d - .60) < .17
    cut = np.mod(a / TAU * 14 + (d - .60) * 2.1, 1) < .17                      # 撚りの切れ目
    m = ring & ~cut
    m |= (np.hypot(x / 1.25, y - .60) < .20)
    for s in (-1, 1):
        t = np.clip((y - .60) / .52, 0, 1)
        m |= (y > .58) & (y < 1.12) & (abs(x - s * (.10 + .30 * t ** 1.4)) < .085 + .05 * t)
    return m.reshape(n, S_, n, S_).mean((1, 3)) > .5


def mark(t, cx, cy, n, ramp=SHU, tone=.56):
    m = np.zeros((t.h, t.w), bool)
    stamp(m, nawa_no_wa(n), cx, cy)
    t.fill(ramp, m, tone)
    t.tone[m] += (t.noise(5, 5, 77) * .06)[m]


def textures():
    t = Tex(32, 32, 'kogecha', seed=950, tone=.50, steps=16)                        # 皮を剥いだ丸太。雨筋と割れ
    t.tone += t.noise(3, 26, 1) * .12 + t.noise(9, 14, 2) * .08 - np.where(t.noise(1.4, 22, 3) > .62, .22, 0)
    t.fill('furuki', t.noise(5, 18, 5) > .42, np.clip(t.tone - .06, 0, 1))
    t.save(P + 'kui')
    t = Tex(32, 32, 'sugi', seed=951, tone=.56, wrap=False, steps=14)
    endgrain(t, 0, 0, 32, 32, 2.4)
    t.save(P + 'kui_kuchi')
    yashiro_p, yashiro.P = yashiro.P, P                                              # 縄の絵は社の縄と同じ描き方
    yashiro.nawa_tex('akanawa', SHU)
    yashiro.nawa_tex('kuronawa', KURO)
    yashiro.P = yashiro_p
    t = Tex(32, 32, KURO, seed=952, tone=.48, steps=14)
    t.tone += t.noise(1.6, 20, 1) * .20
    t.save(P + 'kurowara')
    t = Tex(32, 32, SHU, seed=953, tone=.50, steps=14)
    t.tone += t.noise(1.5, 22, 1) * .20
    t.save(P + 'fusa')
    t = Tex(32, 32, KURO, seed=954, tone=.44, steps=14)                              # 黒い布
    cloth(t, 2, .12)
    t.tone += t.noise(12, 12, 4) * .05
    t.save(P + 'nuno')
    # 陣幕: 上の段(紋なし・紋あり)と下の段。朱の筋が二本、横に通る
    for n, kind in (('maku_ue', 0), ('maku_mon', 1), ('maku_shita', 2)):
        t = Tex(32, 32, KURO, seed=955, tone=.44, steps=16)
        t.tone += .07 * np.sin(TAU * t.X / 16) + t.noise(12, 20, 4) * .05 + ((t.X + t.Y) % 2) * .025
        if kind < 2:
            t.fill(SHU, (t.Y >= 3) & (t.Y < 6), .50 + .06 * np.sin(TAU * t.X / 16))
        else:
            t.fill('kinari', (t.Y >= 8) & (t.Y < 11), .50 + .06 * np.sin(TAU * t.X / 16))
            t.fill(SHU, (t.Y >= 13) & (t.Y < 20), .48 + .06 * np.sin(TAU * t.X / 16))
            t.tone -= np.where(t.Y > 26, .10, 0) * np.clip(t.noise(3, 3, 9) + .5, 0, 1)
            fray = 30 + np.random.default_rng(5).uniform(-2.4, 2, 32)
            t.a[t.Y > fray[None, :]] = 0
            t.fill('kogecha', (t.Y > 25) & (t.noise(4, 3, 12) > .35), .40)              # 裾の泥
        t.keep[:] = True
        t.save(P + n)
    t = Tex(64, 64, KURO, seed=956, tone=.44, wrap=False, steps=16)                    # 幕に縫い付けた大きな印
    t.a[:] = 0
    mark(t, 32, 33, 58)
    m = np.zeros((64, 64), bool)
    stamp(m, nawa_no_wa(58), 32, 33)
    t.a[m] = 1
    t.keep[:] = True
    t.save(P + 'mon')
    # 幟: 縦長の布に「黒縄衆」
    t = Tex(48, 192, KURO, seed=957, tone=.44, wrap=False, steps=16)
    t.tone += t.noise(18, 40, 4) * .06 + ((t.X + t.Y) % 2) * .02
    e = np.minimum(t.X, 47 - t.X)
    t.fill(SHU, (e >= 2) & (e < 5), .48)
    mark(t, 24, 28, 38)
    for i, c in enumerate('黒縄衆'):
        m = np.zeros((192, 48), bool)
        stamp(m, moji(c, 36), 24, 72 + i * 37)
        t.fill('kinari', m, .60)
    t.fill('kogecha', (t.Y > 172) & (t.noise(6, 5, 12) > .1), .42)
    fray = 188 + np.random.default_rng(6).uniform(-7, 4, 48)
    t.a[t.Y > fray[None, :]] = 0
    t.keep[:] = True
    t.save(P + 'nobori')
    # 立て盾の板と、檻の材
    t = Tex(32, 32, 'itakabe', seed=958, tone=.46, steps=16)
    k = np.mod(t.X, 10.67)
    t.tone += t.noise(2, 24, 1) * .10 + np.sin(np.floor(t.X / 10.67) * 7.1) * .05 - np.where(k < 1, .24, 0) + np.where((k >= 1) & (k < 2), .08, 0) - np.where(t.noise(1.6, 12, 6) > .66, .18, 0)
    t.save(P + 'ita')
    t = Tex(64, 64, 'itakabe', seed=959, tone=.46, wrap=False, steps=16)
    k = np.mod(t.X, 21.3)
    t.tone += t.noise(3, 40, 1) * .10 + np.sin(np.floor(t.X / 21.3) * 7.1) * .05 - np.where(k < 1, .24, 0) + np.where((k >= 1) & (k < 2), .08, 0)
    mark(t, 32, 30, 44, tone=.50)
    r = np.random.default_rng(12)
    for _ in range(5):                                                               # 刀傷
        walk(t, r.uniform(8, 56), r.uniform(8, 56), int(r.integers(5, 12)), -.24, r.uniform(.5, 1.1), .12, .10)
    t.keep[:] = True
    t.save(P + 'tate')
    # 具足櫃の正面
    t = Tex(64, 64, 'k_sumi', seed=960, tone=.26, wrap=False, steps=16)
    t.tone += t.noise(26, 8, 1) * .06 + np.where(t.Y < 3, .12, 0)
    e = np.minimum(np.minimum(t.X, 63 - t.X), np.minimum(t.Y, 63 - t.Y))
    t.fill('kin', e < 3, .46)
    t.edges(e < 3, .14, -.16)
    mark(t, 32, 33, 40)
    t.keep[:] = True
    t.save(P + 'hitsu')
    # 絵図: 山と川、砦の印、朱の矢印
    t = Tex(64, 64, 'kinari', seed=961, tone=.52, wrap=False, steps=16)
    paper(t, .03, 6)
    e = np.minimum(np.minimum(t.X, 63 - t.X), np.minimum(t.Y, 63 - t.Y))
    t.tone -= np.clip(3 - e, 0, 3) * .06 + np.clip(t.noise(14, 12, 3), 0, 1) * .10
    t.tone[(abs(t.X - 21) < .6) | (abs(t.X - 42) < .6)] -= .10
    t.fill('ainezu', abs(t.Y - (30 + 9 * np.sin(t.X / 9) + t.X * .18)) < 2.0, .52)
    for cx, cy, h in ((12, 14, 7), (19, 17, 5), (50, 12, 8), (43, 15, 5), (10, 52, 6), (55, 54, 6)):
        m = (abs(t.X - cx) < (t.Y - cy + h) * .75) & (t.Y > cy - h) & (t.Y < cy)
        t.fill('ishi_nezu', m & (abs(abs(t.X - cx) - (t.Y - cy + h) * .75) < 1.6), .30)
        t.fill('matsuba', m & (abs(abs(t.X - cx) - (t.Y - cy + h) * .75) >= 1.6), .62)
    for x0, y0, x1, y1 in ((14, 46, 30, 38), (30, 38, 38, 24), (50, 44, 40, 27)):
        s = t.seg(x0, y0, x1, y1)
        d = s[0] if isinstance(s, tuple) else s
        t.fill(SHU, d < 1.0, .52)
    for cx, cy in ((39, 22), (14, 46), (50, 44)):
        q = np.maximum(abs(t.X - cx), abs(t.Y - cy))
        t.fill('sumi', (q < 3.6) & (q > 2.0), .30)
        t.fill(SHU, q <= 2.0, .5)
    t.keep[:] = True
    t.save(P + 'ezu')


# ---- 杭と柵 ------------------------------------------------------------------------
def kui(kind, seed=0):
    """丸太を 2x2 に並べた杭の壁。kind: 0=胴 1=先を尖らせた頭 2=朱の縄で締めた所"""
    m = mesh(TX['k'], 'kKnN')
    r = np.random.default_rng(seed + 9)
    for i in range(4):
        x, z = 4 + i % 2 * 8, 4 + i // 2 * 8
        R = 4.02
        if kind == 1:
            h = 7.5 + r.uniform(-2.0, 2.4)
            a = r.uniform(-.9, .9), r.uniform(-.9, .9)
            lathe(m, [(R, h, 16 - h), (R, 0, 16)], 'k', 9, (x, z), u=(i * 5 % 16, i * 5 % 16 + 25))
            n = 9
            tip = np.array([x + a[0], h + 6.0 + r.uniform(-.6, 1.6), z + a[1]])
            for k in range(n):                                               # 斧で削いだ先。面ごとに平ら
                p, q = (np.array([x - np.sin(TAU * j / n) * R, h, z - np.cos(TAU * j / n) * R]) for j in (k, k + 1))
                quad(m, [tip, p, q, tip], [(8, 1), (5, 13), (11, 13), (8, 1)], 'K', tone=1. + .06 * (k % 3 - 1))
        else:
            lathe(m, [(R, 16, 0), (R, 0, 16)], 'k', 9, (x, z), u=(i * 5 % 16 + seed, i * 5 % 16 + seed + 25))
    if kind == 2:                                                              # 縄: 四方の外側を二巻き、交わりを✕に
        for y, o in ((9.4, .0), (7.4, .25)):
            for s in (-1, 1):
                for ax in (0, 1):
                    pts = []
                    for q in np.linspace(0, 16, 9):
                        k = 8 + s * (4 + 4.0 * np.sqrt(max(0, 1 - ((np.mod(q, 8) - 4) / 4) ** 2)) * .98 + .75)
                        pts.append((q, y, k) if ax == 0 else (k, y, q))
                    tube(m, pts, .95, 'n', 6, False)
        for s in (-1, 1):
            for ax in (0, 1):
                for e in (-1, 1):
                    a, b = np.array([8 - 1.7, 8.4 - e * 2.6, 8 + s * 6.3]), np.array([8 + 1.7, 8.4 + e * 2.6, 8 + s * 6.3])
                    if ax:
                        a, b = a[[2, 1, 0]], b[[2, 1, 0]]
                    c = (a + b) / 2 + (np.array([0, 0, s * 1.8]) if not ax else np.array([s * 1.8, 0, 0]))
                    tube(m, [a, c, b], .85, 'n', 5, False)
    return m


def mogari(top):
    """竹矢来: 斜めに組んだ青竹。縦横どちらへもつながる"""
    m = mesh(TX['b'], 'bN')
    for s, z in ((1, 7.2), (-1, 8.8)):
        for k in (-1, 0, 1):
            a = np.array([-8 + 16 * k + 8, 0, z]) if False else None
        up = 5.5 if top else 0
        for x0 in (0, ):
            p, q = (np.array([0. if s > 0 else 16., 0, z]), np.array([16. + up if s > 0 else 0. - up, 16 + up, z]))
            tube(m, [p, q], 1.05, 'b', 7, bool(top))
    if top:
        tube(m, [(0, 11.6, 9.9), (16, 11.6, 9.9)], .8, 'b', 6, False)
        tube(m, [(0, 11.6, 6.1), (16, 11.6, 6.1)], .8, 'b', 6, False)
    for x, y in ((8, 8),) + (((4.4, 11.6), (11.6, 11.6)) if top else ()):          # 結び目の黒縄
        for e in (-1, 1):
            tube(m, [(x - e * 1.5, y - 1.5, 6.2), (x, y, 5.7), (x + e * 1.5, y + 1.5, 6.2)], .42, 'N', 4, False)
            tube(m, [(x - e * 1.5, y - 1.5, 9.8), (x, y, 10.3), (x + e * 1.5, y + 1.5, 9.8)], .42, 'N', 4, False)
    return m


def sakamogi(seed):
    """逆茂木: 横木に、先を尖らせた丸太を斜めに組む"""
    m = mesh(TX['k'], 'kKn')
    tube(m, [(-.5, 7.2, 9.0), (16.5, 7.2, 9.0)], 1.7, 'k', 8)
    r = np.random.default_rng(seed + 40)
    for i in range(4):
        x = 2 + i * 4 + r.uniform(-.4, .4)
        s = 1 if i % 2 else -1
        a = np.array([x, .2, 9 + s * 7.0 * .9])
        L = r.uniform(.96, 1.1)
        b = np.array([x + r.uniform(-.8, .8), 14.4 * L, 9 - s * 8.6 * L])
        d = (b - a) / np.linalg.norm(b - a)
        tube(m, [a, b], [1.45, 1.35], 'k', 7)
        tube(m, [b, b + d * 4.6], [1.35, .04], 'K', 6, False)
        for e in (-1, 1):
            tube(m, [(x - 1.6, 7.0 + e * 1.6, 7.2), (x, 7.6, 6.9), (x + 1.6, 7.6 - e * 1.6, 7.2)], .45, 'n', 4, False)
    return m


# ---- 幕と旗 ------------------------------------------------------------------------
def wave(x, d):
    return 8 + d * (1.15 * np.sin(TAU * x / 16) + .5 * np.sin(TAU * x / 8 + 1.1))


def jinmaku(kind, lf, rt):
    """陣幕。kind: ue / mon / shita"""
    m = mesh(TX['c'], 'cnkKN', q=P + {'ue': 'maku_ue', 'mon': 'maku_ue', 'shita': 'maku_shita'}[kind], e=P + 'mon')
    for on, x in ((lf, 15.0), (rt, 1.0)):
        if not on:
            tube(m, [(x, 0, 8.6), (x, 16 if kind == 'shita' else 19.0, 8.6)], 1.15, 'k', 8)
            if kind != 'shita':
                tube(m, [(x, 19, 8.6), (x, 21.5, 8.6)], [1.15, .05], 'K', 6, False)
                for y in (13.2, 14.2):
                    tube(m, [(x + 1.5 * np.sin(a), y, 8.6 + 1.5 * np.cos(a)) for a in np.linspace(0, TAU, 9)], .5, 'n', 4, False)
    X = np.linspace(16, 0, 17)
    if kind == 'shita':
        rows = [[(x, 16, wave(x, 1.0)) for x in X], [(x, 9, wave(x, 1.25) - .3) for x in X], [(x, 1.2, wave(x + 1.4, 1.7) - .5) for x in X]]
    else:
        rows = [[(x, 13.4, wave(x, .35)) for x in X], [(x, 8, wave(x, .8)) for x in X], [(x, 0, wave(x, 1.0)) for x in X]]
        tube(m, [(x, 14.1 - .5 * np.sin(np.pi * x / 16), 8 + .0) for x in np.linspace(0, 16, 7)], .62, 'n', 6, False)
        for x in (2, 6, 10, 14):                                                # 乳
            y = 14.1 - .5 * np.sin(np.pi * x / 16)
            tube(m, [(x, 13.2, wave(x, .35)), (x, y, 7.0), (x, y + .95, 8), (x, y, 9.0), (x, 13.2, wave(x, .35) + .1)], .42, 'c', 4, False)
    sheet(m, rows, 'q', (0, 0, 16, 16))
    if kind == 'mon':                                                              # 印は布から少し浮かせて縫う。両面
        for s in (-1, 1):
            xs = np.linspace(15.4, .6, 9)
            g = [[(x, y, wave(x, .45 + .55 * (13.4 - y) / 13.4) + s * .22) for x in xs] for y in (12.4, 6, -2.6)]
            for i in range(2):
                for j in range(8):
                    q = [g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1]]
                    U = lambda a, b: (16 * b / 8, 16 * a / 2)
                    uv = [U(i, j), U(i + 1, j), U(i + 1, j + 1), U(i, j + 1)]
                    if s > 0:
                        q, uv = q[::-1], uv[::-1]
                    quad(m, q, uv, 'e')
    return m


def nobori():
    """幟: 丈3。黒地に朱の縄の輪と「黒縄衆」"""
    m = mesh(TX['b'], 'bnkf', q=P + 'nobori')
    tube(m, [(2.2, 0, 8), (2.2, 47.4, 8)], [.85, .6], 'b', 7)
    tube(m, [(1.2, 46.0, 8), (13.6, 46.0, 8)], .45, 'b', 5)
    tube(m, [(2.2, 47.4, 8), (2.2, 49.6, 8)], [.9, .05], 'f', 5, False)
    ys = np.linspace(45.2, 7.5, 10)
    rows = []
    for i, y in enumerate(ys):
        k = i / 9
        rows.append([(2.9 + 10.4 * j / 5, y, 8 + 1.5 * k * np.sin(j * .9 + i * .85)) for j in range(6)][::-1])
    sheet(m, rows, 'q', (0, 0, 16, 16))
    for y in np.linspace(44, 9, 8):                                               # 乳
        tube(m, [(3.0, y, 8), (1.2, y, 8.0)], .34, 'n', 4, False)
    return m


def umajirushi():
    """馬印: 朱の大縄を輪に結び、黒い房を垂らす。大将の居る所に立つ。丈3"""
    m = mesh(TX['u'], 'unNrfgk')
    tube(m, [(8, 0, 8), (8, 44, 8)], .95, 'u', 8)
    for y in (12, 24):
        lathe(m, [(1.25, y + 1, 0), (1.25, y - 1, 2)], 'g', 9)
        lathe(m, [(.9, y + 1), (1.25, y + 1)], 'g', 9)
    c = np.array([8, 36.6, 8.])
    R = 7.4
    for k in (0, np.pi):                                                         # 二本を撚り合わせた輪
        pts = []
        for a in np.linspace(0, TAU, 41):
            tw = a * 9 + k
            q = R + .85 * np.cos(tw)
            pts.append(c + [q * np.sin(a), q * np.cos(a), .85 * np.sin(tw)])
        tube(m, pts, 1.12, 'n', 6, False)
    blob(m, c - [0, R + .2, 0], (2.5, 1.8, 2.1), 'n', nu=9, nv=6)                    # 結び目
    for s in (-1, 1):
        tube(m, [c + [s * 1.2, -R - .4, 0], c + [s * 2.9, -R - 3.2, .3], c + [s * 3.4, -R - 7.4, .2]], [1.05, .95, .85], 'n', 6)
        lathe(m, [(.95, c[1] - R - 7.2, 0), (1.3, c[1] - R - 8.0, 1), (1.7, c[1] - R - 12.4, 7)], 'f', 8, (8 + s * 3.4, 8.2))
        disc(m, 1.7, c[1] - R - 12.4, 'f', 8, (8 + s * 3.4, 8.2), up=False, tone=.6)
    lathe(m, [(.1, 49.6, 0), (1.9, 48.2, 1.6), (2.8, 46.2, 4), (3.2, 43.6, 7)], 'r', 10)     # 天の黒毛
    disc(m, 3.2, 43.6, 'r', 10, up=False, tone=.6)
    blob(m, (8, 49.6, 8), (.8, 1.0, .8), 'g', nu=7, nv=5)
    for i in range(4):                                                            # 根元の楔
        obox(m, (8 + 2.0 * np.sin(i * TAU / 4), 1.3, 8 + 2.0 * np.cos(i * TAU / 4)), (1.6, 3.2, 1.6), 'k', rot(y=i * 90, x=8))
    return m


# ---- 陣の中の物 ----------------------------------------------------------------------
def tate():
    m = mesh(TX['i'], 'iwtnk', q=P + 'tate')
    R = rot(x=-9)
    c = np.array([8, 9.8, 6.6])
    obox(m, c, (14, 19.4, 1.4), {'north': 'q', 'all': 'i'}, R, uv={'north': (0, 0, 16, 16)})
    for y in (-6.4, 6.0):
        obox(m, R @ np.array([0, y, 1.1]) + c, (14.4, 1.7, 1.2), 'w', R)
    for x in (-6.2, 6.2):
        for y in (-6.4, 6.0):
            obox(m, R @ np.array([x, y, -.85]) + c, (.9, .9, .5), 't', R)
    tube(m, [(8, 13.6, 8.4), (8, .2, 14.6)], .75, 'k', 6)
    return m


def yarikake():
    """槍掛け: 丈2。素槍三本と薙刀、十文字槍"""
    m = mesh(TX['w'], 'wxtunkg')
    for x in (1.4, 14.6):
        obox(m, (x, 9.5, 10), (1.6, 19, 1.8), 'w')
        obox(m, (x, .8, 10), (2.2, 1.6, 8.4), 'w')
    for y in (4.6, 16.4):
        obox(m, (8, y, 10), (15.4, 1.5, 1.7), 'x')
    r = np.random.default_rng(3)
    for i in range(5):
        x = 2.9 + i * 2.55
        k = r.uniform(-.25, .25)
        h = (26.4, 24.6, 27.2, 25.2, 26.0)[i]
        a, b = np.array([x, .4, 7.7]), np.array([x + k, h, 8.7])
        d = (b - a) / np.linalg.norm(b - a)
        tube(m, [a, b], .55, 'uk'[i % 2], 6)
        lathe(m, [(.75, h, 0), (.75, h - 1.6, 1.6)], 'g' if i == 2 else 't', 6, (x + k, 8.65))
        if i == 1:                                                              # 薙刀
            pts = [(b + d * t + [s * .55 + .9 * (t / 6.4) ** 2, 0, 0]) for s in (-1, 1) for t in (0, 3.2, 6.0)]
            sheet(m, [[pts[2] + [.2, .6, 0], pts[5] + [-.4, 0, 0]], [pts[1], pts[4]], [pts[0], pts[3]]], 't', (4, 0, 7, 8))
        else:
            tip = b + d * (5.2 if i != 2 else 6.0)
            for q in range(4):
                e0, e1 = (np.array([np.cos(TAU * j / 4), 0, np.sin(TAU * j / 4)]) * np.array([.72, 0, .34]) for j in (q, q + 1))
                quad(m, [tip, b + e1 + d * 1.0, b + e0 + d * 1.0, tip], [(8, 0), (6, 8), (10, 8), (8, 0)], 't', tone=1.25 if q % 2 else 1.0)
            if i == 2:
                for s in (-1, 1):
                    g = b + d * 1.8
                    for z in (-.3, .3):
                        q = [g + [s * 2.9, .7, 0], g + [0, -.5, z], g + [0, .6, z], g + [s * 2.9, .7, 0]]
                        quad(m, q if s * z > 0 else q[::-1], [(0, 0), (4, 4), (4, 2), (0, 0)], 't')
        if i in (0, 3):                                                          # 穂の根の朱の房
            lathe(m, [(.8, h - 1.4, 0), (1.25, h - 4.2, 4)], 'n', 7, (x + k, 8.6))
    return m


def ori():
    """檻の格子: 太い角材"""
    m = mesh(TX['w'], 'wxtn')
    for i in range(4):
        x = 2 + i * 4
        obox(m, (x, 8, 8), (1.9, 16, 1.9), 'w', skip=('up', 'down'), off=(i * 4, 0))
    for y in (4, 12):
        obox(m, (8, y, 8), (16, 1.6, 2.5), 'x', skip=('east', 'west'))
        for i in range(4):
            obox(m, (2 + i * 4, y, 8), (.7, .7, 2.9), 't')
    return m


def shougi():
    """床几: 折りたたみの腰掛け"""
    m = mesh(TX['w'], 'wxnfcg')
    for x in (3.2, 12.8):
        for s in (-1, 1):
            obox(m, (x + s * .5, 4.0, 8), (1.0, 11.2, 1.2), 'w', rot(x=s * 52))
        obox(m, (x, 4.0, 8), (2.4, 1.0, 1.0), 'g')
    for s in (-1, 1):
        obox(m, (8, 7.4, 8 + s * 4.3), (12.6, 1.1, 1.1), 'x')
        obox(m, (8, .6, 8 + s * 4.3), (12.6, 1.1, 1.1), 'x')
    n = 7
    row = lambda x: [(x, 7.9 - 1.1 * np.sin(np.pi * j / n), 8 - 4.7 + 9.4 * j / n) for j in range(n + 1)]
    sheet(m, [row(13.6), row(8), row(2.4)], 'c')
    for s in (-1, 1):
        for x in (4, 8, 12):
            tube(m, [(x, 7.8, 8 + s * 4.7), (x, 6.4, 8 + s * 5.0)], [.5, .75], 'f', 5)
    return m


def hitsu():
    """具足櫃: 黒漆に朱の印、朱の紐"""
    m = mesh(TX['u'], 'ugnt', q=P + 'hitsu')
    obox(m, (8, 7.0, 8), (12.4, 11.4, 11.4), {'north': 'q', 'south': 'q', 'all': 'u'}, uv={'north': (0, 0, 16, 16), 'south': (0, 0, 16, 16)})
    obox(m, (8, 13.2, 8), (13.4, 2.2, 12.4), 'u', taper=.93)
    for x in (2.6, 13.4):
        for z in (3.2, 12.8):
            obox(m, (x, .8, z), (1.8, 1.7, 1.8), 'g')
            obox(m, (x - (.5 if x > 8 else -.5), 12.3, z), (1.2, 2.0, 1.2), 'g')
    for s in (-1, 1):
        x = 8 + s * 4.6
        tube(m, [(x, 1.4, 1.9), (x, 11.8, 1.9), (x, 14.6, 2.6), (x, 14.7, 13.4), (x, 11.8, 14.1), (x, 1.4, 14.1)], .5, 'n', 5, False)
    tube(m, [(8 - 2.4, 14.7, 4.0), (8, 15.7, 3.4), (8 + 2.4, 14.7, 4.0)], .55, 'n', 5)
    blob(m, (8, 15.0, 3.6), (1.2, .8, .9), 'n', nu=7, nv=4)
    tube(m, [(3.4, 14.6, 8), (12.6, 14.6, 8)], .5, 'n', 5, False)
    return m


def ezudai():
    """絵図台: 陣の軍議。絵図の上に駒と筆"""
    m = mesh(TX['x'], 'wxungsf', q=P + 'ezu')
    obox(m, (8, 6.8, 8), (16, 1.2, 14.4), 'x')
    for x in (1.6, 14.4):
        for z in (2.4, 13.6):
            obox(m, (x, 3.1, z), (1.7, 6.2, 1.7), 'w')
    obox(m, (8, 3.2, 2.4), (11, 1.1, 1.0), 'x'); obox(m, (8, 3.2, 13.6), (11, 1.1, 1.0), 'x')
    obox(m, (8, 7.48, 8), (13.8, .16, 12.0), {'up': 'q', 'all': 's'}, rot(y=5), uv={'up': (0, 0, 16, 16)})
    for x, z, c in ((4.8, 10.2, 'n'), (11.4, 9.6, 'n'), (9.4, 5.6, 'u'), (8.6, 4.5, 'u'), (10.6, 4.9, 'u')):
        lathe(m, [(.05, 9.3), (.42, 8.6), (.75, 7.5)], c, 7, (x, z))
    for x, z in ((2.2, 3.4), (13.8, 12.8)):
        blob(m, (x, 7.9, z), (1.1, .6, .9), 's', nu=7, nv=4)
    tube(m, [(11.8, 7.9, 2.6), (14.6, 8.1, 6.0)], .26, 'u', 5)
    return m


def nawabashigo():
    """縄梯子。壁に沿って垂れる"""
    m = mesh(TX['r'], 'Nwx')
    for x in (3.4, 12.6):
        tube(m, [(x, 0, 14.3), (x + .25, 5, 14.1), (x - .15, 11, 14.3), (x, 16, 14.3)], .75, 'N', 6, False)
    for y in (2.0, 7.3, 12.6):
        tube(m, [(2.2, y, 14.1), (13.8, y + .2, 14.1)], .82, 'x', 7)
        for x in (3.4, 12.6):
            tube(m, [(x + 1.0 * np.sin(a), y + .1 + .0 * a, 14.2 + 1.0 * np.cos(a)) for a in np.linspace(0, TAU, 8)], .42, 'N', 4, False)
    return m


# ---- 登録 --------------------------------------------------------------------------
def put(o, m, name):
    o.put(_path(P + name), m.json(), True)
    return P + name


def facing(o, id, ja, en, models, disp, **spec):
    o.block(id, ja, en, 'facing', states='facing waterlogged', **spec)
    ns = [put(o, m, id + (f'_{i}' if i else '')) for i, m in enumerate(models)]
    o.variants(id, {f'facing={f}': [v(n, y) for n in ns] for f, y in TURN.items()})
    item(o, id, ns[0], show(*disp))


def span(o, id, ja, en, make, disp, n=1, **spec):
    """端の有無だけで形の変わる、横へつながる物"""
    o.block(id, ja, en, 'span', states='facing left right waterlogged', **spec)
    q = {}
    for l in (0, 1):
        for r in (0, 1):
            ns = [put(o, make(l, r, i), f'{id}/{l}{r}' + (f'_{i}' if i else '')) for i in range(n)]
            for f, y in TURN.items():
                for a in ((0,) if not l else (1, 2)):
                    for b in ((0,) if not r else (1, 2)):
                        q[f'facing={f},left={a},right={b}'] = [v(k, y) for k in ns]
    o.variants(id, q)
    item(o, id, P + f'{id}/00', show(*disp))


def build(o):
    textures()
    wood = dict(tool='axe', sound='wood', hardness=2.0, map='podzol', open=True, fire=[5, 15])
    cloth_ = dict(tool=None, sound='cloth', hardness=.6, map='black', open=True, fire=[30, 60])
    for id, ja, en, k, use in (('kui', '丸太の杭', 'Palisade Logs', 0, '積んで砦の壁に。丸太が四本。横にも奥にもつながる'), ('kui_saki', '尖らせた杭', 'Sharpened Palisade', 1, '杭の壁の一番上'), ('kui_nawa', '縄で締めた杭', 'Roped Palisade', 2, '杭の壁の二段目や、門の脇。朱の縄が横へ続く')):
        o.block(id, ja, en, 'shaped', boxes=[[0, 0, 0, 16, 16 if k != 1 else 11, 16]], use=use, states='waterlogged', fuel=300, **wood)
        ns = [put(o, kui(k, s * 4), f'{id}/{s}') for s in range(2 if k != 1 else 3)]
        o.variants(id, {'': [v(n, y) for n in ns for y in ((0,) if k == 2 else (0, 90, 180, 270))]})
        item(o, id, ns[0], show(.92, 0, 25))
    for id, ja, en, top, use in (('mogari', '竹矢来', 'Bamboo Lattice', False, '縦にも横にもつながる斜めの竹垣'), ('mogari_saki', '竹矢来の頭', 'Bamboo Lattice Top', True, '竹矢来の一番上。横竹が通り、先が突き出る')):
        facing(o, id, ja, en, [mogari(top)], (.90, 0, 20), boxes=[[0, 0, 5.5, 16, 16, 10.5]], use=use, tool='axe', sound='bamboo', hardness=1.0, map='yellow', open=True, fire=[10, 30])
    span(o, 'sakamogi', '逆茂木', 'Abatis', lambda l, r, i: sakamogi(i), (.80, -1, 25), 2, boxes=[[0, 0, 2, 16, 13, 15]], use='砦の外に並べる。尖った丸太を斜めに組む', **wood)
    for id, ja, en, k, use in (('jinmaku', '陣幕（裾）', 'Camp Curtain (Hem)', 'shita', '陣幕の下の段。端に柱が立つ'), ('jinmaku_ue', '陣幕', 'Camp Curtain', 'ue', '陣幕の上の段。朱の縄で吊る'), ('jinmaku_mon', '陣幕（黒縄の印）', 'Camp Curtain (Black Rope Crest)', 'mon', '陣幕の上の段に、三つか四つおきに混ぜる')):
        span(o, id, ja, en, lambda l, r, i, k=k: jinmaku(k, l, r), (.92, 0, 20), body='jinmaku' if k == 'shita' else 'jinmaku_ue', boxes=[[0, 0, 6, 16, 16, 10]], no_collision=True, use=use, **cloth_)
    for id, ja, en, fn, d, use, bx in (('nobori_kokujou', '黒縄衆の幟', 'Black Rope War Banner', nobori, (.36, -15), '砦の門の脇・塀の内。丈3', [[1, 0, 6, 14, 16, 10]]), ('umajirushi', '縄輪の馬印', 'Roped Ring Standard', umajirushi, (.36, -15), '組頭の居る所に立てる。丈3', [[6, 0, 6, 10, 16, 10]])):
        o.block(id, ja, en, 'tall', height=3, boxes=bx, no_collision=True, use=use, states='facing part waterlogged', **cloth_)
        m = fn()
        yp, yashiro.P = yashiro.P, P
        yashiro.tall_block(o, id, m, 3)
        yashiro.P = yp
        put(o, m, id + '/item')
        item(o, id, P + id + '/item', show(*d, 20))
    facing(o, 'tate_ita', '立て盾', 'Standing Shield', [tate()], (.78, -2, 20), boxes=[[1, 0, 5, 15, 19, 14]], use='矢を防ぐ置き盾。黒縄の印と刀傷。丈は1.2ブロック', **wood)
    o.block('yari_kake', '槍掛け', 'Spear Rack', 'tall', height=2, boxes=[[0, 0, 5, 16, 16, 14]], boxes_1=[[1, 0, 7, 15, 10, 11]], use='詰所・稽古場。丈2', states='facing part waterlogged', **wood)
    m = yarikake()
    yp, yashiro.P = yashiro.P, P
    yashiro.tall_block(o, 'yari_kake', m, 2)
    yashiro.P = yp
    put(o, m, 'yari_kake/item')
    item(o, 'yari_kake', P + 'yari_kake/item', show(.54, -8, 20))
    # 黒い縄: 注連縄の形に、黒縄と朱の札
    o.block('kuronawa', '黒縄', 'Black Rope', 'span', tool=None, sound='straw', hardness=.4, map='black', open=True, no_collision=True, string=True, fire=[30, 60], boxes=[[0, 4, 6.4, 16, 15, 9.6]], use='門・大木・檻に張る。黒縄衆の縄張りの印', states='facing left right(端までの距離 0..2) waterlogged', mates='kui_nawa')
    q = {}
    for l in range(3):
        for r in range(3):
            m = yashiro.shimenawa(l, r, False)
            m.textures.update(n=P + 'kuronawa', p=P + 'fuda', r=P + 'kurowara', particle=P + 'kuronawa')
            n = put(o, m, f'kuronawa/{l}{r}')
            for f, y in TURN.items():
                q[f'facing={f},left={l},right={r}'] = v(n, y)
    o.variants('kuronawa', q)
    item(o, 'kuronawa', P + 'kuronawa/00', show(.95, .5, 0))
    t = Tex(32, 32, SHU, seed=962, tone=.52, steps=16)
    paper(t, .03, 5)
    t.save(P + 'fuda')
    facing(o, 'ori', '檻の格子', 'Cage Bars', [ori()], (.95, 0, 25), boxes=[[0, 0, 6, 16, 16, 10]], use='太い角材の格子。牢や獣の檻に', **{**wood, 'hardness': 3})
    facing(o, 'shougi', '床几', 'Camp Stool', [shougi()], (1.0, 2, 30), boxes=[[2, 0, 3, 14, 8, 13]], use='大将の腰掛け', **{**wood, 'hardness': .8})
    facing(o, 'gusoku_bitsu', '具足櫃', 'Armour Chest', [hitsu()], (.92, 0, 25), boxes=[[1.5, 0, 2, 14.5, 15, 14]], use='鎧をしまう漆の櫃。飾り', **{**wood, 'hardness': 1.5})
    facing(o, 'ezu_dai', '絵図台', 'War Map Table', [ezudai()], (.92, 1, 25), boxes=[[0, 0, .8, 16, 8, 15.2]], use='軍議の台。絵図と駒', **{**wood, 'hardness': 1.2})
    facing(o, 'nawabashigo', '縄梯子', 'Rope Ladder', [nawabashigo()], (1.0, 0, 0), boxes=[[2, 0, 13, 14, 16, 16]], no_collision=True, btags=['minecraft:climbable'], use='壁を背にして垂らす。登れる', tool='axe', sound='straw', hardness=.4, map='black', open=True, fire=[20, 40])

    L, R, B = '#minecraft:logs', 'minecraft:red_dye', 'minecraft:black_dye'
    o.shaped('kui', 8, ['LL', 'LL'], L=L)
    o.shaped('kui_saki', 4, ['F', 'K', 'K'], F='minecraft:flint', K='kui')
    o.shaped('kui_nawa', 4, ['KK', 'SR', 'KK'], K='kui', S='minecraft:string', R=R)
    o.shaped('mogari', 6, ['B B', ' S ', 'B B'], B='minecraft:bamboo', S='minecraft:string')
    o.shaped('mogari_saki', 3, ['BBB', 'MMM'], B='minecraft:bamboo', M='mogari')
    o.shaped('sakamogi', 2, ['S S', 'KKK', 'S S'], S='minecraft:stick', K='kui')
    o.shaped('jinmaku_ue', 4, ['SRS', 'WWW'], S='minecraft:string', R=R, W='minecraft:black_wool')
    o.shaped('jinmaku', 4, ['WWW', ' R '], R=R, W='minecraft:black_wool')
    o.shapeless('jinmaku_mon', 1, ['jinmaku_ue', R])
    o.shaped('nobori_kokujou', 1, ['BWW', 'BRW', 'BWW'], B='minecraft:bamboo', W='minecraft:black_wool', R=R)
    o.shaped('umajirushi', 1, ['GWG', 'RSR', ' L '], G='minecraft:gold_nugget', W='minecraft:black_wool', R=R, S='minecraft:lead', L=L)
    o.shaped('tate_ita', 1, ['PPP', 'PRP', 'S S'], P='#minecraft:planks', R=R, S='minecraft:stick')
    o.shaped('yari_kake', 1, ['III', 'SSS', 'PPP'], I='minecraft:iron_nugget', S='minecraft:stick', P='#minecraft:planks')
    o.shaped('kuronawa', 3, ['WBW', 'P P'], W='minecraft:wheat', B=B, P='minecraft:paper')
    o.shaped('ori', 4, ['LIL', 'LIL'], L=L, I='minecraft:iron_nugget')
    o.shaped('shougi', 1, ['WWW', 'S S', 'S S'], W='minecraft:black_wool', S='minecraft:stick')
    o.shaped('gusoku_bitsu', 1, ['PBP', 'P P', 'PRP'], P='#minecraft:planks', B=B, R=R)
    o.shaped('ezu_dai', 1, ['MD', 'PP', 'SS'], M='minecraft:paper', D=R, P='#minecraft:planks', S='minecraft:stick')
    o.shaped('nawabashigo', 3, ['SBS', 'SBS', 'SBS'], S='minecraft:string', B='minecraft:stick')
