"""刀と武器10種の絵。左下が柄、右上が切っ先。刃は峰の側が暗く、刃先が白い。"""
import numpy as np
from sprite import K, R, YY, Axis, Sprite, ball, cyl

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


def katana_like(s, base, blade, w, sori, tsuka, ito, tw=2.6, guard=5.4, tsuba=R.DARKSTEEL, ang=45, wave=.9, kissaki=3.2, hab=R.GOLD, square=False):
    """片刃の刀。blade=刃の長さ sori=反り(刃は右下へ張り出す側) tsuka=柄の長さ"""
    a = Axis(base, ang)
    n = 14
    us = np.linspace(tsuka, tsuka + blade, n)
    c = lambda u: sori * 4 * ((u - tsuka) / blade) * (1 - (u - tsuka) / blade) - sori * .4 * (u - tsuka) / blade
    top = [a.p(u, c(u) - w / 2) for u in us]
    end = tsuka + blade
    low = [a.p(u, c(u) + w / 2) for u in us[us < end - kissaki]]
    m = K.poly(top + [a.p(end + .5, c(end) - w / 2 + .2)] + low[::-1])
    v = (a.V - np.interp(a.U, us, [c(u) for u in us])) / (w / 2)      # -1=峰 1=刃
    ham = .18 + .22 * np.sin(a.U * wave) + .10 * np.sin(a.U * wave * 2.3 + 1)
    tone = np.where(v > ham, .93, np.where(v > ham - .42, .66, np.where(v < -.62, .84, .42)))
    s.fill(m, R.STEEL, tone, line=.5)
    s.fill(a.rib(tsuka - .2, tsuka + 1.5, w + .5).mask, hab, cyl(-a.V / (w * .7), .5), inside=False, line=.3)
    r = a.rib(.4, tsuka - 1.2, tw)
    s.fill(r.mask, R.WASHI, .55 - r.v * .3, line=.55)
    x = (a.U * .62 + np.abs(a.V) * .38) % 1.5
    s.fill(K.both(r.mask, x > .34), ito, cyl(-a.V / (tw * .6), .5) * .9 + .06, inside=True, thr=.42)
    s.fill(a.rib(-.5, 1.1, tw + .7).mask, tsuba, cyl(-a.V / tw, .5), line=.4)
    if square:
        g = a.poly((tsuka - 1.5, -guard / 2), (tsuka, -guard / 2), (tsuka, guard / 2), (tsuka - 1.5, guard / 2))
    else:
        g = a.blob((tsuka - 1.6, -guard / 2 + .8), (tsuka - .7, -guard / 2 - .2), (tsuka + .1, -guard / 2 + .8), (tsuka + .1, guard / 2 - .8), (tsuka - .7, guard / 2 + .2), (tsuka - 1.6, guard / 2 - .8))
    s.fill(g, tsuba, .72 - a.V / guard * .5, line=.6)
    return a


@item
def ninjatou():
    s = Sprite()
    a = katana_like(s, (3.0, 29.0), 26.0, 2.7, 0, 9.6, R.INK, guard=9.6, square=True, wave=.35, hab=R.COPPER)
    s.dots([tuple(int(q) for q in a.p(8.9, v)) for v in (-3, 3)], '#858f96')
    # 下げ緒の端
    s.fill(K.Ribbon([a.p(.2, .8), (6.6, 30.6), (10.0, 29.6), (12.6, 31.0)], [1.3, 1.3, 1.3, 1.0]).mask, R.SHU, .52, line=.4)
    return s.edge()


@item
def kodachi():
    s = Sprite()
    katana_like(s, (6.6, 25.4), 17.5, 3.5, .7, 8.2, R.SHU, tw=2.9, guard=6.0, tsuba=R.COPPER, wave=1.5)
    return s.edge()


@item
def katana():
    s = Sprite()
    a = katana_like(s, (2.6, 29.4), 27.0, 3.1, 1.5, 10.2, R.AI, tw=2.7, guard=6.8, wave=1.05, hab=R.GOLD)
    s.dots([tuple(int(q) for q in a.p(5.0, -.2)), tuple(int(q) for q in a.p(5.9, -.2))], '#e4be5c')
    s.dots([tuple(int(q) for q in a.p(8.9, v)) for v in (-2.2, 2.2)], '#c48f38')
    return s.edge()


@item
def oodachi():
    s = Sprite()
    a = katana_like(s, (1.8, 30.2), 26.6, 4.4, 2.0, 11.8, R.SHU, tw=3.0, guard=8.0, wave=.75, kissaki=4.2, hab=R.GOLD, tsuba=R.DARKSTEEL)
    s.fill(K.Ribbon([a.p(13.6, -1.3), a.p(17.4, -.7)], .8).mask, R.SHU, .3, inside=True)
    # 鍔元に巻いた紙垂の白
    s.fill(K.Ribbon([a.p(10.2, 1.8), (13.4, 25.0), (12.6, 28.0), (15.0, 30.4)], [1.4, 1.9, 1.8, 1.3]).mask, R.SILK, .72, line=.4)
    return s.edge()


@item
def naginata():
    s = Sprite()
    a = Axis((1.6, 30.4), 45)
    r = a.rib(0, 21.6, 2.3)
    s.fill(r.mask, R.LACQ, cyl(-r.v, .42) * .86 + .10, line=.5)
    for u, L in ((0, 2.4), (6.8, 1.2), (12.6, 1.2), (19.0, 3.2)):
        s.fill(a.rib(u, u + L, 3.2).mask, R.GOLD, cyl(-a.V / 1.8, .5), line=.4)
    m = a.blob((21.6, -1.2, 1), (27.0, -1.3), (32.0, -2.2), (39.4, -5.8, 1), (37.4, -.6), (33.0, 2.0), (27.4, 1.9), (21.6, 1.3, 1))
    s.fill(m, R.STEEL, np.where(a.V > .4 - (a.U - 25) * .22 + .4 * np.sin(a.U * 1.3), .94, np.where(a.V < -.9 - np.maximum(0, a.U - 29) * .28, .80, .46)), line=.5)
    s.fill(K.Ribbon([a.p(20.8, 1.2), (19.4, 19.6), (17.6, 23.8), (20.2, 27.6)], [1.6, 2.8, 3.2, 2.0]).mask, R.SHU, .60 + .2 * np.sin(YY * 1.4), line=.5)
    return s.edge()


@item
def rokushaku():
    s = Sprite()
    a = Axis((2.0, 30.0), 45)
    r = a.rib(0, 39.4, 3.1)
    s.fill(r.mask, R.WOOD, cyl(-r.v, .42) * .86 + .06 + .10 * (K.streak(45, 9, .8, 4) - .5), line=.55)
    for u, L in ((0, 3.6), (35.8, 3.6)):
        s.fill(a.rib(u, u + L, 3.9).mask, R.DARKSTEEL, cyl(-a.V / 2.2, .5), line=.5)
    w = a.rib(14.4, 25.0, 3.3)
    s.fill(w.mask, R.BROWN, cyl(-a.V / 1.9, .45) * .7 + .16 * (np.floor(a.U * .9 + a.V * .5) % 2), line=.4, inside=False)
    return s.edge()


@item
def kanasaibou():
    s = Sprite()
    a = Axis((2.4, 29.6), 45)
    o = a.p(.4)
    s.fill(K.cut(K.disc(o, 2.9), K.disc(o, 1.2)), R.DARKSTEEL, ball(o, 3.2, spec=.3), line=.5)
    r = a.rib(2.6, 13.4, 3.0)
    s.fill(r.mask, R.LEATHER, cyl(-r.v, .42) * .85 + .16 * (np.floor(a.U * .75 - a.V * .4) % 2), line=.5)
    m = a.poly((12.8, -2.0), (16.4, -2.6), (37.2, -4.4), (39.0, -3.2), (39.0, 3.2), (37.2, 4.4), (16.4, 2.6), (12.8, 2.0))
    half = np.interp(a.U, [13, 37], [2.2, 4.5])
    f = a.V / half
    s.fill(m, R.DARKSTEEL, np.where(f < -.38, .82, np.where(f < .34, .56, .26)), line=.6, grain=.05)
    for u in (17.4, 36.4):
        s.fill(K.both(m, np.abs(a.U - u) < .8), R.DARKSTEEL, .92 - f * .4, inside=True)
    for i, u in enumerate((20.6, 24.6, 28.6, 32.6)):          # 鋲
        for q in ((-1, 0, 1) if i % 2 else (-.55, .55)):
            c = a.p(u, q * (np.interp(u, [13, 37], [2.2, 4.5]) - .2))
            s.fill(K.disc(c, 1.35 + i * .06), R.STEEL, ball(c, 1.5, spec=.6), line=.45)
    return s.edge()


def chain(s, pts, w=1.9):
    """鎖: 輪を一つおきに向きを変えて並べる"""
    r = K.Ribbon(pts, w)
    n = r.u * r.L if hasattr(r, 'L') else r.u * 17
    s.fill(r.mask, R.STEEL, np.where(np.floor(n) % 2 < 1, .78, .34) - r.v * .16, line=.5)


@item
def kusarigama():
    s = Sprite()
    a = Axis((6.4, 23.6), 58)
    chain(s, [a.p(.4), (3.4, 27.4), (8.6, 30.0), (15.0, 27.4), (20.4, 29.4), (25.0, 26.4)])
    r = a.rib(-.4, 17.4, 2.9)
    s.fill(r.mask, R.WOOD, cyl(-r.v, .42) * .86 + .04, line=.55)
    for u in (0, 11.6):
        s.fill(a.rib(u, u + 1.5, 3.5).mask, R.DARKSTEEL, cyl(-a.V / 2, .5), line=.4)
    s.fill(a.rib(3.0, 9.6, 3.0).mask, R.AI, cyl(-a.V / 1.7, .45) + .15 * (np.floor(a.U * .9) % 2), inside=True)
    # 鎌の刃: 柄頭から右へ弧を描いて下りる
    m = K.blob([a.p(15.6, -1.6, 1), (15.8, 5.0), (21.6, 3.4), (27.0, 6.4), (30.0, 12.8), (30.2, 18.4, 1), (27.2, 13.4), (23.0, 9.8), (18.6, 9.4), a.p(14.6, 1.6, 1)])
    d = np.hypot(*(np.array(np.meshgrid(np.arange(m.shape[1]), np.arange(m.shape[0]))) * 32 / m.shape[0] - np.array([18.4, 18.0]).reshape(2, 1, 1)))
    s.fill(m, R.STEEL, np.where(d < 10.6, .94, np.where(d < 11.8, .62, .44)), line=.55)
    s.fill(a.rib(14.6, 18.2, 4.0).mask, R.DARKSTEEL, cyl(-a.V / 2.3, .5), line=.5)
    c = (27.2, 24.2)
    s.fill(K.poly([(24.6, 24.6), (27.2, 21.4), (30.2, 23.6), (30.0, 27.0), (27.0, 28.4), (24.8, 27.0)]), R.DARKSTEEL, ball(c, 4.2, spec=.5), line=.6)
    return s.edge()


@item
def tekkoukagi():
    s = Sprite()
    for dx, dy, k in ((8.6, -1.0, -.10), (0, 0, 0)):          # 奥と手前の一対
        P = lambda x, y, *f: (x + dx, y + dy, *f)
        for i in range(4):
            x = 4.6 + i * 3.9
            m = K.blob([P(x - 1.1, 17.0, 1), P(x - 1.0, 9.6), P(x + .6, 4.6 - (i in (1, 2)) * 1.2), P(x + 3.2, 1.4 - (i in (1, 2)) * 1.2, 1), P(x + 1.6, 6.6), P(x + 1.0, 11), P(x + 1.1, 17.0, 1)])
            s.fill(m, R.STEEL, .82 + k - .25 * ((np.arange(m.shape[1]) * 32 / m.shape[1])[None, :] - (x + dx) > .3), line=.55)
        b = K.blob([P(2.6, 16.4), P(16.6, 16.4), P(18.2, 18.2), P(17.2, 21.2), P(3.0, 21.2), P(1.8, 18.4)])
        s.fill(b, R.DARKSTEEL, .70 + k - (YY - 18 - dy) * .12, line=.6)
        g = K.poly([P(3.4, 21.0), P(16.6, 21.0), P(15.6, 30.6), P(4.6, 30.6)])
        s.fill(g, R.LEATHER, .58 + k - (YY - 25 - dy) * .02, line=.6)
        for y in (23.4, 27.4):
            s.fill(K.both(g, np.abs(YY - y - dy) < .8), R.INK, .62, inside=True)
    return s.edge()


@item
def tessen():
    s = Sprite()
    o = (8.0, 27.6)
    n, r0, r1 = 9, 8.6, 25.4
    A0, A1 = 4, 86
    pt = lambda deg, r: (o[0] + np.cos(np.radians(deg)) * r, o[1] - np.sin(np.radians(deg)) * r)
    for i in range(n):                                           # 紙でなく鉄の骨。扇面は金地に朱の日輪
        a0, a1 = A0 + (A1 - A0) * i / n, A0 + (A1 - A0) * (i + 1) / n
        m = K.poly([pt(a0, r0), pt(a0, r1), pt((a0 + a1) / 2, r1 + .4), pt(a1, r1), pt(a1, r0)])
        s.fill(m, R.GOLD, (.66 if i % 2 else .48) + .10 * (i / n))
    face = K.poly([pt(A0, r0), *[pt(q, r1) for q in np.linspace(A0, A1, 20)], pt(A1, r0)])
    s.fill(K.both(K.disc(pt(45, 18.2), 5.0), face), R.SHU, .56 + .12 * ((np.floor((np.arange(face.shape[1]) * 32 / face.shape[1])[None, :] / 3)) % 2), inside=True)
    y, x = np.mgrid[0:face.shape[0], 0:face.shape[1]] * 32 / face.shape[0]
    d = np.hypot(x - o[0], y - o[1])
    s.fill(K.both(face, d > r1 - 1.4), R.LACQ, .50, inside=True)
    for i in range(n + 1):
        q = A0 + (A1 - A0) * i / n
        edge = i in (0, n)
        s.fill(K.Ribbon([pt(q, -2.4), pt(q, r1 + (.8 if edge else -7))], 1.9 if edge else .9).mask, R.DARKSTEEL, .74 if edge else .60, line=.4 if edge else 0)
    s.fill(K.disc(o, 1.7), R.GOLD, ball(o, 1.8, spec=.6), line=.4)
    s.fill(K.Ribbon([pt(225, 2.6), (3.0, 28.0), (2.4, 31.0)], [1.4, 1.9, 1.2]).mask, R.SHU, .6, line=.4)
    return s.edge()
