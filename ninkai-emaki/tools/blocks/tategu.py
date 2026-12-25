"""建具。引き戸（障子・襖・格子戸・雨戸）、窓、暖簾、御簾、欄干、柱、縁側板。"""
import numpy as np

from art.gen import Y, v
from art.mat import *  # noqa: F403
from art.model import Boxes, Mesh, _path
from art.tex import Tex, smooth
from art.wagara import dye, wagara
from blocks.kabe import zai

P = 'ninkai:block/tategu/'
NS = ('north', 'south')


# ---- 絵 --------------------------------------------------------------------------
def shouji_tex(wash='kami', wood='sugi'):
    """64x64。左=昼の紙と腰板 右=灯りの入った紙（暖かい光が中ほどに集まる）"""
    t = Tex(64, 64, wash, seed=71, tone=.60, wrap=False, steps=20)
    paper(t, .02, 26)
    lit = t.X >= 32
    x = np.where(lit, t.X - 32, t.X)
    for n in (9.4, 16, 22.6):                                     # 組子の影
        t.tone[abs(x + .5 - n) < 2.2] -= .035
    for n in np.arange(4, 50, 8):
        t.tone[abs(t.Y + .5 - n - 1.4) < 1.3] -= .04
    d = np.hypot((x - 16) / 17, (t.Y - 30) / 32)
    glow = np.clip(1.02 - d * .55, 0, 1)
    glow = np.round((glow + t.noise(9, 9, 3) * .03) * 14) / 14
    lo, md, hi = (np.array(c) / 255 for c in ((226, 132, 58), (252, 196, 112), (255, 240, 196)))
    c = np.where(glow[..., None] < .62, lo + (md - lo) * np.clip(glow[..., None] / .62, 0, 1) ** 1.6, md + (hi - md) * np.clip((glow[..., None] - .62) / .38, 0, 1))
    t.raw[lit], t.rawm[lit] = c[lit], True
    b = (t.Y >= 52)                                               # 腰板
    t.fill(wood, b, .50)
    t.rawm[b] = False
    grain(t, b, 52, 64, 1.7, .08, (), 5)
    t.tone[b & (t.Y == 52)] += .12
    t.tone[b & (t.Y == 63)] -= .2
    t.keep[:] = True
    return t


def ink_ridge(t, base, amp, seed, tone, ramp, fade=14):
    r = np.random.default_rng(seed)
    x = np.arange(64)
    y = base - amp * (np.sin(x / 64 * 6.28 * 1.1 + r.uniform(0, 6)) * .5 + np.sin(x / 64 * 6.28 * 2.3 + r.uniform(0, 6)) * .28 + np.sin(x / 64 * 6.28 * 5 + r.uniform(0, 6)) * .12 + np.sin(x * 1.9) * .05)
    d = t.Y - y[None]
    m = (d >= 0) & (d < fade)
    k = 1 - d / fade
    dith = ((t.X + t.Y) % 2) * .12
    on = m & (k + dith > .28)
    t.fill(ramp, on)
    t.tone[on] = np.clip(tone + (1 - k[on]) * .34, 0, .92)



def gold_band(t, y, h, x0, x1, tone=.60):
    """すやり霞: 端の丸い金の帯"""
    d = t.seg(x0 + h / 2, y, x1 - h / 2, y)
    m = d < h / 2
    t.fill('kin', m, tone)
    t.tone[m & (t.Y + .5 < y - h * .18)] += .07
    t.tone[m & (d > h / 2 - 1)] -= .10
    t.tone += np.where(m, t.noise(7, 7, 21) * .05, 0)
    seam = m & ((t.X.astype(int) % 11 == 3) | (t.Y.astype(int) % 11 == 6))
    t.tone[seam] -= .035
    return m


def fusuma_kumo():
    t = Tex(64, 64, 'kinari', seed=72, tone=.60, wrap=False, steps=18)
    paper(t, .012, 8)
    m = t.disc(43, 17, 7)
    t.fill('kin', m, .74)
    t.tone[m & ~t.shift(m, 1, 1)] += .1
    ink_ridge(t, 30, 9, 4, .56, 'sumi', 16)
    ink_ridge(t, 38, 8, 9, .42, 'sumi', 16)
    ink_ridge(t, 47, 5, 13, .30, 'sumi', 40)
    for a in ((6, 5, -8, 30), (10.5, 5, 10, 44), (24, 5, 40, 74), (29, 4, 26, 58), (40, 5, -6, 22), (45, 5, 4, 38), (53, 7, 20, 74), (60, 8, -8, 50)):
        gold_band(t, *a)
    for x, y in ((14, 18), (19, 15.6), (24, 17)):                      # 雁
        for s in (-1, 1):
            t.fill('sumi', t.seg(x, y, x + s * 2.6, y - 1.6) < .5, .30)
    t.keep[:] = True
    return t


def clump(t, cx, cy, rx, ry):
    """松葉の塊: 上が明るい緑青、下が濃い緑。縁に針"""
    dx, dy = t.X + .5 - cx, t.Y + .5 - cy
    a = np.arctan2(dy / ry, dx / rx)
    d = np.hypot(dx / rx, dy / ry)
    edge = 1 + .10 * np.sign(np.sin(a * (rx + ry) * 1.3)) * (dy < ry * .3)
    m = (d < edge) & (dy < ry * .62)
    t.fill('matsuba', m)
    t.tone[m] = np.clip(.62 - (dy[m] / ry + 1) * .22 - dx[m] / rx * .05, .1, .9)
    q = m & (np.mod(a * (rx + ry) * .9 + d * 1.2, 2) < .62) & (d > .3)
    t.tone[q] += .13
    t.tone[m & (dy > ry * .42)] -= .10


def fusuma_matsu():
    t = Tex(64, 64, 'kin', seed=73, tone=.60, wrap=False, steps=16)
    t.tone += t.noise(18, 14, 1) * .035
    r = np.random.default_rng(7)
    q = r.uniform(-.028, .028, (8, 8))
    t.tone += q[(t.Y // 11).astype(int), (t.X // 11).astype(int)]
    t.tone[(t.X.astype(int) % 11 == 10) | (t.Y.astype(int) % 11 == 10)] -= .05
    pts = [(9, 66, 5.4), (13, 56, 4.8), (22, 49, 4.2), (27, 41, 3.8), (24, 33, 3.4), (29, 25, 3.0), (39, 21, 2.4), (49, 19, 1.8)]
    br = [[(24, 46, 2.6), (35, 43, 2.0), (45, 44, 1.4), (54, 41, 1.0)], [(24, 34, 2.2), (14, 28, 1.7), (7, 27, 1.1)], [(30, 25, 2.0), (27, 16, 1.5), (30, 9, 1.0)]]
    tr = np.zeros_like(t.keep)
    for ln in [pts] + br:
        for (x0, y0, w0), (x1, y1, w1) in zip(ln[:-1], ln[1:]):
            for k in np.linspace(0, 1, 14):
                tr |= np.hypot(t.X + .5 - x0 - (x1 - x0) * k, t.Y + .5 - y0 - (y1 - y0) * k) < w0 + (w1 - w0) * k
    t.fill('kogecha', tr, .52)
    t.tone[tr & ~t.shift(tr, 1, 1)] += .16
    t.tone[tr & ~t.shift(tr, -2, -1)] -= .2
    bark = tr & (np.mod(t.X * .7 + t.Y * 1.1 + t.noise(5, 5, 4) * 3, 5) < 1.1)
    t.tone[bark] -= .17
    for c in ((50, 15, 12, 7), (41, 10, 9, 6), (30, 7, 9, 6), (9, 23, 10, 6), (55, 37, 10, 6), (44, 40, 8, 5), (17, 28, 6, 4)):
        clump(t, *c)
    m = (t.Y > 59 - 4 * np.exp(-((t.X - 50) / 9) ** 2) - 2 * np.exp(-((t.X - 34) / 6) ** 2)) & (t.X > 26)        # 岩と苔
    t.fill('ainezu', m, .40)
    t.tone[m & ~t.shift(m, 0, 1)] += .22
    t.tone[m & (np.mod(t.X + t.Y * .6, 9) < 1.2)] -= .15
    t.keep[:] = True
    return t


def fusuma_nami():
    t = Tex(64, 64, 'kinari', seed=74, tone=.58, wrap=False, steps=18)
    paper(t, .012, 6)
    for a in ((5, 6, 22, 74), (10, 4, 40, 74), (17, 4, -8, 14)):
        gold_band(t, *a)
    ink = wagara('seigaiha', 64, 64)

    def wave(cx, cy, R, base, tone, seed):
        """巻き上がる大波。中心の周りに弧を描き、先が爪のように砕ける"""
        dx, dy = t.X + .5 - cx, t.Y + .5 - cy
        d, a = np.hypot(dx, dy), np.arctan2(-dy, dx)
        body = (t.Y > base - 3 * np.sin(t.X / 9 + seed)) | ((dx < 0) & (dy > -R) & (d > R * .62) & (d < R * 1.6 + dy * .5) & (dy < R * 1.6)) | ((d < R) & (d > R * .55) & (a > -.2))
        t.fill('kon', body, tone)
        streak = body & (np.mod(d * .9 + seed, 4) < 1.1)
        t.fill('ainezu', streak, .60)
        t.fill('ainezu', body & (t.Y > base + 3) & (ink > .5), .50)
        rim = (d < R + 1.4) & (d > R - 1.2) & (a > -.35)
        t.fill('shikkui', rim, .66)
        r = np.random.default_rng(seed)
        for an in np.linspace(-.35, 1.9, 9):                          # 砕ける爪と飛沫
            x, y = cx + np.cos(an) * R, cy - np.sin(an) * R
            t.fill('shikkui', np.hypot(t.X + .5 - x, t.Y + .5 - y) < r.uniform(1.4, 2.3), .70)
            for _ in range(2):
                q, w = an + r.uniform(-.2, .2), R + r.uniform(2.5, 6)
                t.fill('shikkui', np.hypot(t.X + .5 - cx - np.cos(q) * w, t.Y + .5 - cy + np.sin(q) * w) < r.uniform(.4, .95), .74)
        f = t.shift(rim, 0, 1) & ~rim & body
        t.tone[f] -= .12
    wave(47, 36, 11, 50, .50, 3)
    wave(19, 42, 14, 54, .40, 8)
    t.keep[:] = True
    return t


def noren_tex(ramp, hem, crest, stripe=None):
    """32x32。上 24px が布（中央で割れる）、下 8px は竿と乳"""
    t = Tex(32, 32, ramp, seed=75, tone=.50, wrap=False, steps=14)
    t.tone += np.where((t.X + t.Y) % 2 == 0, .012, -.012) + t.noise(10, 26, 2) * .04
    c = t.Y < 24
    if stripe:
        dye(t, 'shima', stripe, c, .5)
    if hem:
        dye(t, hem, 'kinari', c & (t.Y >= 18) & (t.Y < 23), .56)
        t.fill('kinari', c & (t.Y == 17), .54)
    x, y = t.X + .5 - 16, t.Y + .5 - 9
    d, a = np.hypot(x, y), np.arctan2(y, x)
    m = {None: d < 0, 'uzu': (d < 6.6) & ((d > 5.4) | (np.mod(a * 3 / 6.283 + d * .16, 1) < .5) & (d < 4.6)), 'kiri': (d < 6.4) & (abs(np.mod(a * 5 / 6.283 + .25, 1) - .5) * d < 1.6) & (d > 1.4) | (d < 1),
         'yama': ((abs(x) < (y + 6.5) * .62) & (y > -6.5) & (y < 5)) & ~((abs(x) < (2.2 - (y - 1)) * .8) & (y > -1) & (y < 2.6)), 'hoshi': (abs(np.hypot(x, y) - 5.4) < 1.5) & (abs(np.mod(a * 8 / 6.2832, 1) - .5) < .32) | (d < 2.1)}[crest]
    t.fill('kinari', m & c, .58)
    t.tone[c & ((t.X < 1) | (t.X > 30) | (t.X == 15) | (t.X == 16))] -= .10
    t.tone[c & (t.Y < 2)] -= .12
    t.tone[c & (t.Y == 23)] -= .12
    p = ~c
    t.fill('susutake', p, .5)
    t.tone[p] = (.70 - (t.Y - 24) * .06)[p]
    t.tone[p & (t.X % 13 == 6)] -= .2
    t.keep[:] = True
    return t


def misu_tex():
    """御簾: 細い竹ひごを糸で編む。縁は萌黄の布、下に重りの竹"""
    t = Tex(32, 32, 'takekawa', seed=76, tone=.52, wrap=True, steps=14)
    r = np.random.default_rng(3).uniform(-.07, .07, 32)
    t.tone += r[t.Y.astype(int)] + np.where(t.Y % 2 == 0, .07, -.10) + t.noise(16, 3, 2) * .04
    for x in (8, 16, 23):
        m = abs(t.X - x) < .5
        t.fill('enshu', m & (t.Y % 4 < 3), .46)
    e = (t.X < 3) | (t.X > 28)
    t.fill('matsuba', e, .50)
    t.tone[e & (t.X == 2)] += .12
    t.tone[e & (t.X == 29)] -= .12
    t.fill('kin', e & (t.Y % 8 == 4) & ((t.X == 1) | (t.X == 30)), .6)
    t.keep[:] = True
    return t


# ---- 引き戸 --------------------------------------------------------------------------
OUT = 13.2


def door(style, half, hinge, open_, lit=False):
    """facing=north。hinge=left は西へ滑る。敷居と鴨居は動かない"""
    left, up = hinge == 'left', half == 'upper'
    dx = (-OUT if left else OUT) if open_ else 0
    z = 8 + (-.8 if left else .8)
    tx = {'w': P + style['wood'], 'y': P + style['wood'] + '_y', 'f': P + style['face'], 's': 'ninkai:block/kabe/nuki', 'particle': P + style['wood'] + '_y'}
    if style.get('metal'):
        tx['m'] = P + 'kanagu'
    b = Boxes(tx)
    B = lambda x0, y0, z0, x1, y1, z1, t, **k: b.box((x0 + dx, y0, z + z0), (x1 + dx, y1, z + z1), t, **k)
    if up:
        b.box((0, 15.2, 5.9), (16, 16.01, 10.1), 's', skip=('up',))
    else:
        b.box((0, -.01, 5.9), (16, .3, 10.1), 's', skip=('down',))
    w, th = style.get('stile', 1.3), .7
    for x in (0, 16 - w):
        B(x, 0, -th, x + w, 16, th, 'w', skip=('up', 'down'))
    r = style.get('rail', 1.5)
    if up:
        B(w, 15.2 - r, -th, 16 - w, 15.2, th, 'y', skip=('up', 'east', 'west'))
    else:
        B(w, .3, -th, 16 - w, .3 + r, th, 'y', skip=('down', 'east', 'west'))
    y0, y1 = (0, 15.2 - r) if up else (.3 + r, 16)
    if style['kind'] != 'open':
        u0 = 0
        if style['kind'] == 'pair':                                # 左右の戸で1枚の絵
            u0 = 0 if left else 8
        elif lit:
            u0 = 8
        va, vb = (8 - y1 / 2, 8 - y0 / 2) if up else (16 - y1 / 2, 16 - y0 / 2)
        uv = {'north': [u0 + 8 - w / 2, va, u0 + w / 2, vb] if style['kind'] == 'pair' else [u0 + w / 2, va, u0 + 8 - w / 2, vb], 'south': [u0 + w / 2, va, u0 + 8 - w / 2, vb]}
        if style['kind'] == 'pair':                                # 北から見ると左の戸は右手に来る
            o = 8 - u0
            uv['north'] = [o + w / 2, va, o + 8 - w / 2, vb]
        B(w, y0, -.25, 16 - w, y1, .25, 'f', only=NS, uv=uv, shade=not lit, glow=13 if lit else 0)
    k = .55
    if style['name'] == 'shouji':
        ya = 0 if up else 6.2
        for x in (4.7, 8, 11.3):
            B(x - .28, ya, -k, x + .28, y1, k, 'w', only=('north', 'south', 'east', 'west'))
        for y in np.arange(2, 16, 4):
            if ya + .5 < y < y1:
                B(w, y - .28, -k + .06, 16 - w, y + .28, k - .06, 'y', only=('north', 'south', 'up', 'down'))
        if not up:
            B(w, 5.6, -th, 16 - w, 6.5, th, 'y', only=('north', 'south', 'up'))
    if style['name'] == 'koushido':
        n = 7
        for i in range(n):
            x = w + (16 - 2 * w) * (i + .5) / n
            B(x - .42, 0 if up else 4.6, -.45, x + .42, y1, .45, 'w', only=('north', 'south', 'east', 'west'))
        for y in ((7.5,) if up else (10.5,)):
            B(w, y - .5, -.6, 16 - w, y + .5, .6, 'y', only=('north', 'south', 'up', 'down'))
        if not up:
            B(w, 1.8, -.35, 16 - w, 4.6, .35, 'y', only=('north', 'south', 'up'))
    if style['name'] == 'amado':
        for y in ((5, 12) if up else (4, 11)):
            B(w, y - .8, -1.0, 16 - w, y + .8, 1.0, 'y', only=('north', 'south', 'up', 'down'))
    if style.get('metal') and not up:                                # 引手
        x = 13.2 if left else 2.8
        B(x - .8, 12.2, -.34, x + .8, 14.4, .34, 'm', only=NS, uv=[0, 0, 5, 7])
    return b


STYLES = dict(
    shouji=dict(name='shouji', kind='paper', wood='sugi', face='shouji'),
    fusuma_kumo=dict(name='fusuma', kind='pair', wood='kuronuri', face='fusuma_kumo', stile=.8, rail=.8, metal=True),
    fusuma_matsu=dict(name='fusuma', kind='pair', wood='kuronuri', face='fusuma_matsu', stile=.8, rail=.8, metal=True),
    fusuma_nami=dict(name='fusuma', kind='pair', wood='kuronuri', face='fusuma_nami', stile=.8, rail=.8, metal=True),
    koushido=dict(name='koushido', kind='open', wood='kogecha', face='shouji'),
    amado=dict(name='amado', kind='board', wood='kogecha', face='amado', stile=1.0, rail=1.2))


# ---- 窓 -----------------------------------------------------------------------------
def window(kind, lit):
    b = Boxes({'w': P + 'kogecha', 'y': P + 'kogecha_y', 'f': P + 'mado', 'g': P + 'renji', 'particle': P + 'kogecha'})
    b.box((0, 14.2, -.75), (16, 16, 3.4), 'y')
    b.box((0, 0, -1.2), (16, 1.6, 3.4), 'y')
    b.box((0, 1.6, -.6), (1.3, 14.2, 3.4), 'w', skip=('up', 'down'))
    b.box((14.7, 1.6, -.6), (16, 14.2, 3.4), 'w', skip=('up', 'down'))
    u = [8, 0, 16, 8] if lit else [0, 0, 8, 8]
    k = dict(shade=not lit, glow=13 if lit else 0)
    if kind == 'koushi':
        for i in range(6):
            x = 1.3 + 13.4 * (i + .5) / 6
            b.box((x - .55, 1.6, -.1), (x + .55, 14.2, 1.1), 'w', skip=('up', 'down'))
        b.box((1.3, 7.3, .5), (14.7, 8.3, 1.4), 'y', skip=('east', 'west'))
        b.box((1.3, 1.6, 2.6), (14.7, 14.2, 2.9), 'f', only=NS, uv=u, **k)
    else:
        for i in range(6):                                           # 菱に立てた連子
            x = 1.3 + 13.4 * (i + .5) / 6
            b.box((x - .62, 1.6, .2), (x + .62, 14.2, 1.44), 'g', skip=('up', 'down'), rot=('y', 45, (x, 8, .82)))
        if lit:
            b.box((1.3, 1.6, 2.6), (14.7, 14.2, 2.9), 'f', only=NS, uv=u, **k)
        else:
            b.box((1.3, 1.6, 2.6), (14.7, 14.2, 2.9), 'w', only=NS)
    for x in (5.6, 10.4):                                             # 室内側の組子
        b.box((x - .3, 1.6, 2.9), (x + .3, 14.2, 3.3), 'w', only=('south', 'east', 'west'))
    for y in (5.8, 10):
        b.box((1.3, y - .3, 2.9), (14.7, y + .3, 3.25), 'y', only=('south', 'up', 'down'))
    return b


# ---- 布 -----------------------------------------------------------------------------
def noren(tex):
    m = Mesh({'t': tex, 'particle': tex})
    m.box((0, 14.2, 7.5), (16, 15.2, 8.5), 't', faces=('north', 'south'), uv={f: (0, 12.3, 16, 15.5) for f in NS}, ao=False)
    m.box((0, 14.2, 7.5), (16, 15.2, 8.5), 't', faces=('up', 'down', 'east', 'west'), uv={f: (0, 13, 16, 14) for f in ('up', 'down', 'east', 'west')}, ao=False)
    top, bot, n = 14.6, 3.2, 5
    wave = lambda x, t: 8 + (.75 * np.sin(x * .92 + .6) + .28 * np.sin(x * 2.1)) * (.25 + t) + t * t * .35
    for s0, s1 in ((.25, 7.85), (8.15, 15.75)):
        xs = np.linspace(s0, s1, n + 1)
        for j, (ta, tb) in enumerate(((0, .45), (.45, 1))):
            for x0, x1 in zip(xs[:-1], xs[1:]):
                def pt(x, q):
                    return (x, top + (bot - top) * q, wave(x, q), x, q * 12)
                def nr(x, q):
                    h = .05
                    dx = np.array([2 * h, 0, wave(x + h, q) - wave(x - h, q)])
                    dy = np.array([0, (bot - top) * .02, wave(x, q + .01) - wave(x, q - .01)])
                    a = np.cross(dy, dx)
                    return a / np.linalg.norm(a) * [1.9, .6, 1]             # 折りの陰を少し強める
                q = [pt(x0, ta), pt(x0, tb), pt(x1, tb), pt(x1, ta)]
                N = [nr(x0, ta), nr(x0, tb), nr(x1, tb), nr(x1, ta)]
                m.quad(q, 't', normals=N, dir='south', ao=False)
                bk = [(a[0], a[1], a[2] - .06, 16 - a[3], a[4]) for a in q[::-1]]
                m.quad(bk, 't', normals=[-a for a in N[::-1]], dir='north', ao=False)
    return m


def misu(open_, up, down):
    b = Boxes({'t': P + 'misu', 'c': P + 'misu_cloth', 'w': P + 'kogecha_y', 'particle': P + 'misu'})
    if open_:
        if not up:
            b.box((.3, 10.6, 6.2), (15.7, 14.6, 9.8), {'side': 't', 'up': 't', 'down': 't'})
            b.box((.2, 11, 6.6), (15.8, 14.2, 9.4), 't', only=('up', 'down'))
            for x in (3.4, 12):
                b.box((x, 9.8, 5.9), (x + .8, 15, 10.1), 'c')
                b.box((x + .1, 5.6, 6.6), (x + .7, 9.8, 7.2), 'c')
    else:
        b.box((0, 0 if down else 1.2, 7.8), (16, 16, 8.2), 't', skip=('up', 'east', 'west') + (('down',) if down else ()))
        if not down:
            b.box((0, .4, 7.4), (16, 1.6, 8.6), 'w')
    if not up:
        b.box((0, 14.4, 7.2), (16, 16, 8.8), 'w')
        if not open_:
            b.box((0, 11.8, 7.55), (16, 14.4, 8.45), 'c', skip=('up',))
    return b


# ---- 欄干・柱 -------------------------------------------------------------------------
def rail_parts(o, id, red):
    tx = {'w': P + ('shunuri' if red else 'sugi'), 'y': P + ('shunuri_y' if red else 'sugi_y'), 'k': P + 'kanagu', 'particle': P + ('shunuri' if red else 'sugi')}
    post, side, mid = Boxes(tx), Boxes(tx), Boxes(tx)
    if red:                                                       # 高欄: 擬宝珠つきの親柱と、丸い架木
        post.box((6.1, 0, 6.1), (9.9, 15.2, 9.9), 'w', skip=('down',))
        post.box((5.7, 13.0, 5.7), (10.3, 14.2, 10.3), 'k')
        for a, y0, y1 in ((1.7, 15.2, 16), (1.2, 16, 16.8), (2.1, 16.8, 18.4), (1.7, 18.4, 19.5), (1.0, 19.5, 20.4), (.4, 20.4, 21.2)):
            post.box((8 - a, y0, 8 - a), (8 + a, y1, 8 + a), 'k')
        bars = ((11.4, 13.4, 1.05), (6.6, 7.8, .8), (.9, 2.6, 1.0))
        mid.box((7.3, 2.6, 7.4), (8.7, 11.4, 8.6), 'w', skip=('up', 'down'))
        mid.box((6.7, 10.2, 7.1), (9.3, 11.4, 8.9), 'w', skip=('up',))
    else:
        post.box((6.6, 0, 6.6), (9.4, 14.6, 9.4), 'w', skip=('down',))
        post.box((6.2, 14.6, 6.2), (9.8, 15.4, 9.8), 'y')
        bars = ((12.0, 13.6, .95), (7.6, 8.6, .55), (1.4, 2.6, .7))
        mid.box((7.4, 2.6, 7.5), (8.6, 12, 8.5), 'w', skip=('up', 'down'))
    for y0, y1, h in bars:
        side.box((8 - h, y0, 0), (8 + h, y1, 8), 'y', skip=('south',) + (('north',)), uv=None, rotuv={'up': 90, 'down': 90})
        side.box((8 - h, y0, 0), (8 + h, y1, 8), 'w', only=('north',), cull=True)
    if not red:                                                  # 組子の縦桟
        for zz in (2.2, 5):
            side.box((7.6, 2.6, zz - .35), (8.4, 7.6, zz + .35), 'w', skip=('up', 'down'))
    r = {}
    for n, b in (('post', post), ('side', side), ('mid', mid)):
        r[n] = f'{P}{id}_{n}'
        o.put(_path(r[n]), b.json(), True)
    inv = Boxes(tx)
    for x in (2, 14):
        for e in post.elements:
            q = {**e, 'from': [e['from'][0] + x - 8, *e['from'][1:]], 'to': [e['to'][0] + x - 8, *e['to'][1:]]}
            inv.elements.append(q)
    for y0, y1, h in bars:
        inv.box((-2, y0, 8 - h), (18, y1, 8 + h), 'y')
    for e in mid.elements:
        inv.elements.append(e)
    r['inv'] = f'{P}{id}_inventory'
    o.put(_path(r['inv']), inv.json(), True)
    return r


def pillar(red):
    """柱。角柱(8px)と、朱塗りの丸柱(10px・八角)"""
    if not red:
        b = Boxes({'w': P + 'kogecha', 'e': P + 'koguchi', 'particle': P + 'kogecha'})
        b.box((4, 0, 4), (12, 16, 12), {'side': 'w', 'up': 'e', 'down': 'e'}, cull=True)
        return b
    m = Mesh({'w': P + 'shunuri', 'e': P + 'koguchi', 'particle': P + 'shunuri'})
    n, r = 10, 5.2
    an = [2 * np.pi * (i + .5) / n for i in range(n + 1)]
    for a, b in zip(an[:-1], an[1:]):
        p = [(8 + r * np.cos(c), 8 + r * np.sin(c)) for c in (a, b)]
        u0, u1 = [np.mod(c / (2 * np.pi), 1) * 32 % 16 for c in (a, b)]
        u1 = u0 + 3.2 if u1 < u0 else u1
        if u1 > 16:
            u0, u1 = u0 - 3.2, u1 - 3.2
        N = [(np.cos(c), 0, np.sin(c)) for c in (a, b)]
        m.quad([(p[1][0], 16, p[1][1], u0, 0), (p[1][0], 0, p[1][1], u0, 16), (p[0][0], 0, p[0][1], u1, 16), (p[0][0], 16, p[0][1], u1, 0)], 'w', normals=[N[1], N[1], N[0], N[0]], ao=False)
    ring = [(8 + r * np.cos(c), 8 + r * np.sin(c)) for c in an[:-1]]
    m.quad([(x, 16, z, x, z) for x, z in ring][::-1], 'e', cull='up', dir='up')
    m.quad([(x, 0, z, x, z) for x, z in ring], 'e', cull='down', dir='down')
    return m


# ---- 登録 ----------------------------------------------------------------------------
def build(o):
    for ramp, tone, n in (('sugi', .50, 'sugi'), ('kogecha', .50, 'kogecha'), ('shunuri', .50, 'shunuri')):
        zai(ramp, tone, amp=.085 if n != 'shunuri' else .035, vertical=True, seed=44).save(P + n)
        zai(ramp, tone, amp=.085 if n != 'shunuri' else .035, seed=45).save(P + n + '_y')
    for s, ver in (('', True), ('_y', False)):                         # 黒漆: 細い艶
        t = Tex(32, 32, 'k_sumi', seed=46, tone=.26, steps=14)
        t.tone += np.where(np.mod(t.Y, 16) == 2, .30, 0) + t.noise(32, 8, 1) * .04
        (transpose(t) if ver else t).save(P + 'kuronuri' + s)
    t = Tex(32, 32, 'kin', seed=47, tone=.50, steps=14)
    metal(t, 2, .16)
    t.edges(t.rect(0, 0, 10, 14), .15, -.2)
    m = t.rect(3, 4, 7, 10) & (np.hypot((t.X - 4.5) / 2, (t.Y - 6.5) / 3) < 1)
    t.fill('kurogane', m, .3)
    t.save(P + 'kanagu')
    t = Tex(32, 32, 'sugi', seed=48, tone=.55, wrap=False, steps=12)
    endgrain(t, 5, 5, 27, 27, 3.2)
    t.save(P + 'koguchi')
    t = zai('matsuba', .55, vertical=True, seed=49, amp=.05)
    t.save(P + 'renji')
    shouji_tex().save(P + 'shouji')
    s = shouji_tex()
    s.Y0 = 0
    s.save(P + 'mado')
    for f in (fusuma_kumo, fusuma_matsu, fusuma_nami):
        f().save(P + f.__name__)
    t = Tex(64, 64, 'itakabe', seed=50, tone=.48, wrap=False, steps=12)
    t = transpose(boards(t, 14, .8, .07, 0, .26, .09, .05, .1, False))
    t.save(P + 'amado')

    wood = dict(tool='axe', hardness=1.2, map='wood', open=True, fire=[5, 20], fuel=200)
    for id, ja, en, use, rec in (('shouji', '障子', 'Shoji Screen', '紙の引き戸。松明を使うと灯りが入る', dict(rows=['SPS', 'SPS', 'SPS'], P='minecraft:paper', S='minecraft:stick')),
                                 ('fusuma_kumo', '襖（金雲に月）', 'Fusuma (Moon and Golden Clouds)', '奥座敷の引き戸。左右2枚で1枚の絵', dict(rows=['GPG', 'SPS', 'SPS'], P='minecraft:paper', S='minecraft:stick', G='minecraft:gold_nugget')),
                                 ('fusuma_matsu', '襖（金地老松）', 'Fusuma (Pine on Gold)', '城の広間・道場の上座', dict(rows=['SPS', 'GPG', 'SPS'], P='minecraft:paper', S='minecraft:stick', G='minecraft:gold_nugget')),
                                 ('fusuma_nami', '襖（荒波）', 'Fusuma (Raging Waves)', '港の屋敷・水の里', dict(rows=['SPS', 'SPS', 'GPG'], P='minecraft:paper', S='minecraft:stick', G='minecraft:lapis_lazuli')),
                                 ('koushido', '格子戸', 'Lattice Door', '町家の表の戸。向こうが透ける', dict(rows=['SSS', 'SSS', 'PPP'], P='#minecraft:planks', S='minecraft:stick')),
                                 ('amado', '雨戸', 'Storm Shutter', '夜と雨の日に閉てる板戸', dict(rows=['PP', 'SS', 'PP'], P='#minecraft:planks', S='minecraft:stick'))):
        st = STYLES[id]
        lit = id == 'shouji'
        o.block(id, ja, en, 'slide_lit' if lit else 'slide', slide=st['name'], sound='paper', use=use, mates='shinkabe_*（戸袋になる壁）', btags=['minecraft:wooden_doors'],
                states='facing half hinge(滑る側) open powered' + (' lit' if lit else ''), **wood, **({'light': {'level': 11, 'when': {'lit': 'true'}}} if lit else {}))
        q = {}
        for h in ('upper', 'lower'):
            for g in ('left', 'right'):
                for op in (False, True):
                    for l in ((False, True) if lit else (False,)):
                        n = f'{P}{id}/{h}_{g}' + ('_open' if op else '') + ('_lit' if l else '')
                        o.put(_path(n), door(st, h, g, op, l).json(), True)
                        for f, y in Y.items():
                            q[f'facing={f},half={h},hinge={g},open={str(op).lower()}' + (f',lit={str(l).lower()}' if lit else '')] = v(n, y)
        o.variants(id, q)
        low, hi = door(st, 'lower', 'left', False), door(st, 'upper', 'left', False)
        for e in hi.elements:
            for k in ('from', 'to'):
                e[k][1] = min(32, e[k][1] + 16)                            # 32 を超えるとモデルが読めない
        low.elements += hi.elements
        low.display = {'gui': {'rotation': [30, 45, 0], 'translation': [0, -3.6, 0], 'scale': [.47, .47, .47]}, 'fixed': {'rotation': [0, 180, 0], 'translation': [0, -4, 0], 'scale': [.5, .5, .5]},
                       'ground': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [.25, .25, .25]}}
        o.put(_path(f'{P}{id}/item'), low.json(), True)
        o.item(id, f'{P}{id}/item')
        rows = rec.pop('rows')
        o.shaped(id, 3 if id != 'amado' else 2, rows, **rec)
    # 窓
    for id, k, ja, en, use in (('koushi_mado', 'koushi', '格子窓', 'Lattice Window', '町家の表の窓。松明を使うと紙の向こうに灯りが入る'), ('renji_mado', 'renji', '連子窓', 'Barred Temple Window', '寺・門・城の窓。緑青の菱連子')):
        o.block(id, ja, en, 'window', sound='wood', use=use, mates='shinkabe_* koshiita', states='facing(表) lit waterlogged', boxes=[[0, 0, 0, 16, 16, 4]], light={'level': 11, 'when': {'lit': 'true'}}, **wood)
        for l in (False, True):
            o.put(_path(f'{P}{id}' + ('_lit' if l else '')), window(k, l).json(), True)
        o.variants(id, {f'facing={f},lit={str(l).lower()}': v(f'{P}{id}' + ('_lit' if l else ''), y) for f, y in Y.items() for l in (False, True)})
        o.item(id, P + id)
    o.shaped('koushi_mado', 4, ['LSL', 'SPS', 'LSL'], L='#minecraft:planks', S='minecraft:stick', P='minecraft:paper')
    o.shaped('renji_mado', 4, ['LSL', 'SGS', 'LSL'], L='#minecraft:planks', S='minecraft:stick', G='minecraft:green_dye')
    # 暖簾
    cl = dict(tool=None, sound='cloth', hardness=.3, open=True, no_collision=True, fire=[30, 60], fuel=100)
    for id, ja, en, a, mp, dyec in (('noren_ai', '暖簾（藍）', 'Indigo Noren', ('kon', 'seigaiha', 'uzu'), 'blue', 'blue'), ('noren_shu', '暖簾（朱）', 'Vermilion Noren', ('enshu', 'shippou', 'hoshi'), 'red', 'red'),
                                    ('noren_matsu', '暖簾（松葉）', 'Pine-Green Noren', ('matsuba', 'uroko', 'yama'), 'green', 'green'), ('noren_kaki', '暖簾（柿渋）', 'Persimmon Noren', ('kuchiba', 'shima', 'kiri'), 'orange', 'orange'),
                                    ('noren_murasaki', '暖簾（紫）', 'Purple Noren', ('murasaki', 'shippou', 'hoshi'), 'purple', 'purple'), ('noren_muji', '暖簾（無地）', 'Plain Noren', ('kinari', None, None), 'sand', None)):
        noren_tex(*a).save(P + id)
        o.block(id, ja, en, 'noren', map=mp, use='店の入口に掛ける。くぐれる' if dyec else '生成りの無地。屋号を入れる下地', mates='koushido', states='facing waterlogged', boxes=[[0, 3, 7, 16, 15.5, 9]], itags=['ninkai:noren'], **cl)
        n = P + id
        if 'noren' not in o.done:
            o.put(_path(P + 'noren'), noren(P + 'noren_ai').json(), True)
            o.done.add('noren')
        o.model(n, P + 'noren', {'t': n, 'particle': n})
        o.variants(id, {f'facing={f}': v(n, y + 180) for f, y in Y.items()})
        o.item(id, n, {'gui': {'rotation': [0, 0, 0], 'translation': [0, -1, 0], 'scale': [.95, .95, .95]}})
        if dyec:
            o.shapeless(id, 1, ['#ninkai:noren', f'minecraft:{dyec}_dye'])
    o.shaped('noren_muji', 4, ['SSS', 'WWW', 'W W'], S='minecraft:stick', W='#minecraft:wool')
    # 御簾
    misu_tex().save(P + 'misu')
    t = dye(Tex(32, 32, 'matsuba', seed=51, tone=.48, steps=12), 'kikkou', 'kin', tone=.6)
    t.save(P + 'misu_cloth')
    o.block('misu', '御簾', 'Bamboo Blind', 'blind', tool='axe', sound='bamboo', hardness=.4, map='yellow', open=True, fire=[30, 60], fuel=100, use='縦に継げるすだれ。触ると巻き上がる', mates='engawa_ita hashira',
            states='facing open up down waterlogged', boxes=[[0, 0, 7.5, 16, 16, 8.5]])
    q = {}
    for op in (False, True):
        for u in (False, True):
            for d in (False, True):
                n = f'{P}misu/{"open" if op else "shut"}{"_u" if u else ""}{"_d" if d else ""}'
                o.put(_path(n), misu(op, u, d).json(), True)
                for f, y in Y.items():
                    q[f'facing={f},open={str(op).lower()},up={str(u).lower()},down={str(d).lower()}'] = v(n, y)
    o.variants('misu', q)
    o.item('misu', P + 'misu/shut')
    o.shaped('misu', 4, ['BBB', 'TTT', 'BBB'], B='minecraft:bamboo', T='minecraft:string')
    # 欄干
    for id, red, ja, en, use in (('rankan', False, '欄干', 'Wooden Railing', '二階の縁・橋の手すり'), ('kouran', True, '高欄', 'Vermilion Railing', '擬宝珠の付いた朱塗りの手すり。橋・社・楼')):
        o.block(id, ja, en, 'fence', tool='axe', sound='wood', hardness=1.6, map='red' if red else 'wood', open=True, fire=[5, 20], fuel=300, tags=['minecraft:wooden_fences'], use=use, mates='engawa_ita hashira', states='柵と同じ（柱は端と角だけに立つ）')
        r = rail_parts(o, id, red)
        T, F = 'true', 'false'
        ends = [{'north': T, 'east': T}, {'north': T, 'west': T}, {'south': T, 'east': T}, {'south': T, 'west': T}, {'north': T, 'south': F}, {'south': T, 'north': F}, {'east': T, 'west': F}, {'west': T, 'east': F},
                {'north': F, 'south': F, 'east': F, 'west': F}]
        o.state(id, {'multipart': [{'when': {'OR': ends}, 'apply': v(r['post'])}, {'when': {'OR': [{'north': T, 'south': T, 'east': F, 'west': F}]}, 'apply': v(r['mid'], 90)}, {'when': {'OR': [{'north': F, 'south': F, 'east': T, 'west': T}]}, 'apply': v(r['mid'])}]
                     + [{'when': {f: T}, 'apply': v(r['side'], y)} for f, y in Y.items()]})
        o.item(id, r['inv'], {'gui': {'rotation': [30, 135, 0], 'translation': [0, -1, 0], 'scale': [.56, .56, .56]}, 'fixed': {'rotation': [0, 90, 0], 'translation': [0, 0, 0], 'scale': [.5, .5, .5]}})
    o.shaped('rankan', 6, ['PPP', 'SPS'], P='#minecraft:planks', S='minecraft:stick')
    o.shaped('kouran', 6, ['GDG', 'RRR'], R='rankan', D='minecraft:red_dye', G='minecraft:gold_nugget')
    # 柱
    for id, red, ja, en, use, bx in (('hashira', False, '柱', 'Timber Post', '軒・縁側・門の柱。横に使えば梁', [[4, 0, 4, 12, 16, 12]]), ('hashira_shu', True, '朱塗りの丸柱', 'Vermilion Column', '社・楼門・回廊', [[2.8, 0, 2.8, 13.2, 16, 13.2]])):
        o.block(id, ja, en, 'post', tool='axe', sound='wood', hardness=2, map='red' if red else 'brown', open=True, fire=[5, 5], fuel=300, boxes=bx, use=use, mates='rankan kouran engawa_ita', states='axis(x y z) waterlogged')
        o.put(_path(P + id), pillar(red).json(), True)
        o.variants(id, {'axis=y': v(P + id), 'axis=z': v(P + id, 0, 90), 'axis=x': v(P + id, 90, 90)})
        o.item(id, P + id)
    o.shaped('hashira', 4, ['L', 'L', 'L'], L='#minecraft:logs')
    o.shaped('hashira_shu', 4, [' L ', 'LDL', ' L '], L='hashira', D='minecraft:red_dye')
    # 縁側板
    engawa = [engawa_tex(i) for i in range(3)]
    for i, t in enumerate(engawa):
        t.save(f'{P}engawa_{i}')
        transpose(engawa_tex(i)).save(f'{P}engawa_x_{i}')
    zai('sugi', .5, seed=52).save(P + 'engawa_side')
    o.block('engawa_ita', '縁側板', 'Veranda Boards', 'axis_slab', tool='axe', sound='wood', hardness=1.6, map='wood', fire=[5, 20], fuel=150, tags=['minecraft:wooden_slabs'], use='縁側・渡り廊下・桟橋。磨かれた細長い板', mates='hashira rankan itanoma', states='type axis(板の走る向き) waterlogged')
    q = {}
    for a, s in (('z', 'x_'), ('x', '')):
        for i in range(3):
            tx = {'top': f'{P}engawa_{s}{i}', 'bottom': f'{P}engawa_{s}{i}', 'side': P + 'engawa_side'}
            for typ, par in (('bottom', 'slab'), ('top', 'slab_top'), ('double', 'cube_bottom_top')):
                q.setdefault(f'type={typ},axis={a}', []).append(v(o.model(f'{P}engawa/{typ}_{a}_{i}', 'minecraft:block/' + par, tx)))
    o.variants('engawa_ita', q)
    o.item('engawa_ita', P + 'engawa/bottom_z_0')
    o.shaped('engawa_ita', 8, ['PPP', 'S S', 'PPP'], P='#minecraft:wooden_slabs', S='minecraft:stick')


def engawa_tex(i):
    """長い板が何ブロックも続く。板は4枚、継ぎ目の線は細く、足で磨かれた艶"""
    t = Tex(32, 32, 'sugi', seed=53, var=i, tone=.52, steps=12)
    boards(t, 4, .8, .06, 0, .30, .10, .04, .06, False)
    t.tone += np.clip(t.noise(20, 5, 9), 0, 1) * .05
    return t
