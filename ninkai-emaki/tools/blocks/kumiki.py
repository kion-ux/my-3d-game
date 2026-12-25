"""組物と看板。太柱(黒・朱の円柱・根巻き)、斗栱と出桁、虫籠窓、門扉、里の紋の額、袖看板。"""
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from art.gen import Y, v
from art.mat import *  # noqa: F403
from art.model import Boxes, Mesh, _path
from art.pack import ROOT
from art.tex import Tex
from blocks.kabe import zai

P = 'ninkai:block/kumiki/'
T = 'ninkai:block/tategu/'
FONT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/font/fude.ttf')
MON = {  # 里: (名, 英名, 地, 縁, 紋の色)
    'homura': ('焔ノ里', 'Homura', 'enshu', 'kin', 'kin'), 'hayate': ('颯ノ里', 'Hayate', 'matsuba', 'kin', 'kinari'), 'ikazuchi': ('霆ノ里', 'Ikazuchi', 'kon', 'kurogane', 'shikkui'),
    'iwao': ('巌ノ里', 'Iwao', 'kogecha', 'dou', 'kuchiba'), 'mio': ('澪ノ里', 'Mio', 'kon', 'kin', 'shikkui'),
}
KANBAN = {  # 商売: (名, 英名, 文字, 板の色, 字の色)
    'cha': ('茶屋の看板', 'Tea House Sign', '御茶', 'hinoki', 'k_sumi'), 'gofuku': ('呉服屋の看板', "Draper's Sign", '呉服', 'kogecha', 'kin'), 'kusuri': ('薬屋の看板', "Apothecary's Sign", '薬', 'sugi', 'k_sumi'),
    'kaji': ('鍛冶屋の看板', "Smith's Sign", '鍛冶', 'yakisugi', 'shikkui'), 'yado': ('宿の看板', 'Inn Sign', '御宿', 'kogecha', 'shikkui'), 'yu': ('湯屋の看板', 'Bathhouse Sign', 'ゆ', 'kon', 'shikkui'),
    'yorozu': ('万屋の看板', 'General Store Sign', '万屋', 'hinoki', 'enshu'), 'meshi': ('飯屋の看板', 'Eatery Sign', '飯', 'enshu', 'shikkui'),
}


# ---- 絵 --------------------------------------------------------------------------
def crest_mask(name, n, m):
    """里の紋(tools/ui/icons.py と同じ線)を n×n の白黒に。m=余白"""
    import sys
    sys.path.insert(0, os.path.join(ROOT, 'tools/ui'))
    import icons
    a = np.asarray(icons.crest(name), float)
    a = a if a.ndim == 2 else a[..., -1]
    a = a / max(a.max(), 1e-6)
    im = Image.fromarray((a * 255).astype(np.uint8)).resize((n - 2 * m,) * 2, Image.LANCZOS)
    o = np.zeros((n, n), bool)
    o[m:n - m, m:n - m] = np.asarray(im) > 118
    return o


def mon_tex(name, ground, rim, ink):
    """96x96。漆の丸板に紋。3枚重ねて浮き彫りに見せるので、紋だけの絵も作る"""
    g = Tex(96, 96, ground, seed=140, tone=.46, wrap=False, steps=14)
    g.tone += g.noise(40, 12, 1) * .05 + g.noise(9, 9, 2) * .02
    d = np.hypot(g.X + .5 - 48, g.Y + .5 - 48)
    g.tone += np.clip((48 - g.Y) / 96, -1, 1) * .10 - np.clip(d - 34, 0, 8) * .012
    m = crest_mask(name, 96, 17)
    g.drop(m, 2, -.16)
    ring = (d > 39.5) & (d < 42)
    g.fill(rim, ring, .5)
    g.tone[ring] += ((48 - g.Y) / 96 * .4)[ring]
    g.tone[(d >= 42) & (d < 43)] -= .2
    g.keep[:] = True
    c = Tex(96, 96, ink, seed=141, tone=.60, wrap=False, steps=14)
    c.tone += (48 - c.Y) / 96 * .22 + c.noise(24, 5, 1) * .05
    c.edges(m, .18, -.22)
    c.a = m.astype(float)
    c.keep[:] = True
    s = Tex(96, 96, ink, seed=142, tone=.24, wrap=False, steps=14)      # 浮き彫りの横腹
    s.a = m.astype(float)
    return g, c, s


ISHI = {  # 里: (紋の石, 縁の石) 広場に敷く紋。石らしく沈んだ色で、里の色を敷き分ける
    'homura': ('enshu', 'k_sumi'), 'hayate': ('matsuba', 'k_sumi'), 'ikazuchi': ('murasaki', 'k_sumi'), 'iwao': ('kuchiba', 'k_sumi'), 'mio': ('kon', 'ishi_ao'),
}


def mon_ishi_tex(name):
    """224x224 = 7x7 枚で1つの紋。御影の切石を弧に敷き、紋と輪を色石で象嵌する。踏まれて角が丸く、目地に苔"""
    ink, rim = ISHI[name]
    n = 224
    t = Tex(n, n, 'mikage', seed=147, tone=.52, wrap=False, steps=14)
    x, y = t.X + .5 - n / 2, t.Y + .5 - n / 2
    d, a = np.hypot(x, y), np.arctan2(y, x)
    rng = np.random.default_rng(148)
    # 敷石: 中は切石の布積み、輪の外は弧に沿う扇石。e=目地からの距離、k=石の番号
    e, k = np.full((n, n), 9.), np.zeros((n, n), int)
    row = np.floor((y + 112) / 18.6667).astype(int)
    bx = np.mod(x + 112 + (row % 2) * 18.6667, 37.3333)
    inn = d < 84
    e[inn] = np.minimum(np.minimum(np.mod(y + 112, 18.6667), 18.6667 - np.mod(y + 112, 18.6667)), np.minimum(bx, 37.3333 - bx))[inn]
    k[inn] = (row * 9 + np.floor((x + 112 + (row % 2) * 18.6667) / 37.3333).astype(int))[inn]
    for i, (r0, r1, m) in enumerate(((84, 93, 36), (93, 106, 28), (106, 200, 24))):
        q = (d >= r0) & (d < r1)
        w = 2 * np.pi / m
        f = np.mod(a + i * .11, w)
        e[q] = np.minimum(np.minimum(d - r0, r1 - d), np.minimum(f, w - f) * d)[q]
        k[q] = (100 + i * 40 + np.floor(np.mod(a + i * .11, 2 * np.pi) / w).astype(int))[q]
    tn = rng.uniform(-.075, .075, 400)
    m = crest_mask(name, n, 40)
    ring = (d >= 84) & (d < 93)
    out = d >= 106
    t.fill(ink, m, .50)
    t.fill(rim, ring, .52)
    for c, h in ((np.mod(k, 5) == 2) & ~m & ~ring, 'ishi_nezu'), ((np.mod(k, 7) == 4) & ~m & ~ring, 'ishi_cha'), (out & (np.mod(k, 3) == 0), 'ishi_cha'):
        t.fill(h, c, .54)
    t.tone += tn[k] + t.noise(30, 30, 3) * .035 + t.noise(5, 5, 4) * .035
    g = rng.random((n, n))
    t.tone += np.where(g < .07, -.05, np.where(g > .95, .05, 0))
    # 象嵌の縁: 紋の左上に影、右下に光
    b = m & ~(t.shift(m, 1, 0) & t.shift(m, 0, 1) & t.shift(m, -1, 0) & t.shift(m, 0, -1))
    t.tone[b] -= .17
    t.tone[t.shift(m, 1, 1) & ~m] += .07
    # 目地と角の丸み
    t.tone += np.where(e < 2.2, -.035, 0) + np.where((e >= 1) & (e < 2) & (np.mod(x + y, 9) < 5), .03, 0)
    j = e < .8
    t.tone[j] -= np.where(m, .16, .24)[j]
    for _ in range(26):
        r, w = rng.uniform(5, 104), rng.uniform(0, 6.28)
        walk(t, 112 + np.cos(w) * r, 112 + np.sin(w) * r, n=int(rng.integers(5, 14)), v=-.09)
    q = t.tone.copy()
    moss(t, .06, 'koke2', where=np.where(m, -.8, np.where(e < 1.3, np.clip((d - 60) / 110, 0, .5) + .14, -.4)))
    t.tone = np.minimum(t.tone, q - .04)
    t.keep[:] = True
    return t


def rim_tex(r):
    t = Tex(32, 32, r, seed=143, tone=.5, steps=14)
    metal(t, 2, .14)
    return t


def kanban_tex(text, wood, ink):
    """64x128 の板の片面。上に2/3 を使って縦書き"""
    t = Tex(64, 128, wood, seed=150, tone=.52, wrap=False, steps=14)
    grain(t, np.ones((128, 64), bool), 0, 128, 2.2, .07, (), 3, 60)
    t.tone += t.noise(30, 60, 5) * .05
    e = np.minimum(np.minimum(t.X, 63 - t.X), np.minimum(t.Y, 127 - t.Y))
    fr = e < 4
    t.fill('kogecha' if wood not in ('kogecha', 'yakisugi') else 'kin', fr, .46)
    t.edges(fr, .12, -.16)
    t.tone[(e >= 4) & (e < 6)] -= .12
    im = Image.new('L', (64 * 4, 128 * 4))
    dr = ImageDraw.Draw(im)
    n = len(text)
    size = 212 if n == 1 else 196
    f = ImageFont.truetype(FONT, size)
    for i, ch in enumerate(text):
        dr.text((128, 256 + (i - (n - 1) / 2) * 212), ch, font=f, fill=255, anchor='mm')
    k = np.asarray(im.resize((64, 128), Image.BOX), float) / 255 > .42
    t.drop(k, 1, -.12)
    t.fill(ink, k, .62 if ink != 'k_sumi' else .22)
    t.tone[k] += (t.noise(7, 11, 7) * .07)[k]
    t.keep[:] = True
    return t


def monpi_tex():
    """64x64 (2倍)。厚い縦板に鉄の帯と乳金物"""
    t = Tex(64, 64, 'itakabe', seed=145, tone=.42, steps=14)
    q = Tex(64, 64, 'itakabe', seed=145, tone=.42, steps=14)
    boards(q, 4, 1.4, .09, 0, .32, .12, .05, .2, False)
    q = transpose(q)
    t.tone = q.tone
    for y in (6, 38):
        m = t.rect(0, y, 64, y + 14)
        t.fill('kurogane', m, .46)
        t.tone[m] += (t.noise(20, 4, 3) * .06)[m]
        t.tone[t.rect(0, y, 64, y + 1)] += .16
        t.tone[t.rect(0, y + 13, 64, y + 14)] -= .2
        t.tone[t.rect(0, y + 14, 64, y + 16)] -= .16
    return t


def nemaki_tex():
    """朱の円柱の根元に巻く銅板。唐草の代わりに雲形の切り込み"""
    t = Tex(32, 32, 'dou', seed=146, tone=.52, steps=14)
    metal(t, 2, .10)
    k = 8 + 3 * np.abs(np.sin(t.X / 32 * np.pi * 4))
    m = t.Y < k
    zz = zai('shunuri', .5, amp=.035, vertical=True, seed=44)
    t.fill('shunuri', m)
    t.tone[m] = zz.tone[m]
    e = ~m & t.shift(m, 0, 1)
    t.tone[e] += .22
    for y in (13, 27):
        r = (t.Y == y)
        t.tone[r] += .18
        t.tone[t.Y == y + 1] -= .2
    s = (np.mod(t.X, 8) - 3.5) ** 2 + (t.Y - 20) ** 2 < 4.2
    t.fill('kin', s, .62)
    t.drop(s, 1, -.2)
    return t


# ---- 形 --------------------------------------------------------------------------
def marubashira(tex, r=7.6, n=16):
    m = Mesh({'w': tex, 'e': T + 'koguchi', 'particle': tex})
    an = [2 * np.pi * (i + .5) / n for i in range(n + 1)]
    for i, (a, b) in enumerate(zip(an[:-1], an[1:])):
        p = [(8 + r * np.cos(c), 8 + r * np.sin(c)) for c in (a, b)]
        u0, u1 = (i % 8) * 2, (i % 8) * 2 + 2
        N = [(np.cos(c), 0, np.sin(c)) for c in (a, b)]
        m.quad([(p[1][0], 16, p[1][1], u0, 0), (p[1][0], 0, p[1][1], u0, 16), (p[0][0], 0, p[0][1], u1, 16), (p[0][0], 16, p[0][1], u1, 0)], 'w', normals=[N[1], N[1], N[0], N[0]], ao=False)
    ring = [(8 + r * np.cos(c), 8 + r * np.sin(c)) for c in an[:-1]]
    for i in range(1, n - 1, 1):
        a, b, c = ring[0], ring[i], ring[i + 1]
        m.quad([(q[0], 16, q[1], q[0], q[1]) for q in (a, c, b)], 'e', cull='up', dir='up')
        m.quad([(q[0], 0, q[1], q[0], q[1]) for q in (a, b, c)], 'e', cull='down', dir='down')
    return m


def tokyou(wood, full):
    """正面=北(-z)。壁は南側(z=16)。full=斗と肘木つき、False=出桁だけ"""
    b = Boxes({'w': wood, 'y': wood + '_y', 'n': 'ninkai:block/kabe/shikkui_0', 'particle': wood})
    al = {'side': 'y', 'all': 'y'}
    b.box((0, 12.6, 1.5), (16, 16, 6), al, cull=True)                      # 丸桁
    b.box((0, 11.4, 12.4), (16, 16, 16), al, cull=True)                    # 壁付きの桁
    if not full:
        b.box((7, 13, 6), (9, 15.4, 12.4), 'w', skip=('north', 'south'))
        return b
    f = {'north': 'n', 'side': 'y', 'all': 'y'}
    b.box((5, 0, 10.6), (11, 3, 16), 'w', cull=True)                       # 大斗
    b.box((5.7, 3, 11.2), (10.3, 4, 16), 'w', skip=('south',))
    b.box((6.6, 4, 5.2), (9.4, 7, 16), f, skip=('south',))                 # 出る肘木
    b.box((1.4, 4, 11.6), (14.6, 7, 14.6), {'east': 'n', 'west': 'n', 'side': 'y', 'all': 'y'})
    for x, z in ((.4, 11.1), (11.6, 11.1), (6, 11.1), (6, 3.6)):           # 小斗
        b.box((x, 7, z), (x + 4, 9.4, z + 4), 'w')
        b.box((x + .6, 6.3, z + .6), (x + 3.4, 7, z + 3.4), 'w', skip=('up',))
    b.box((6.6, 9.4, -.6), (9.4, 12.6, 16), f, skip=('south',))            # 二手目
    b.box((1.4, 9.4, 4.1), (14.6, 12.6, 7), {'east': 'n', 'west': 'n', 'side': 'y', 'all': 'y'}, skip=('up',))
    return b


def mushiko(lit):
    """虫籠窓: 漆喰で塗り込めた太い格子"""
    k = 'ninkai:block/kabe/shikkui_0'
    b = Boxes({'k': k, 'f': T + 'mado', 'w': T + 'kogecha', 'particle': k})
    b.box((0, 14, 0), (16, 16, 6), 'k', cull=True)
    b.box((0, 0, 0), (16, 2, 6), 'k', cull=True)
    for i in range(4):
        x = 4 * i + 2
        b.box((x - .75, 2, .8), (x + .75, 14, 3.6), 'k', skip=('up', 'down'))
    u = [8, 0, 16, 8] if lit else [0, 0, 8, 8]
    b.box((0, 2, 4.8), (16, 14, 5.2), {'north': 'f' if lit else 'w', 'south': 'f'}, uv={'north': u if lit else [0, 0, 16, 12], 'south': u}, only=('north', 'south'), shade=not lit, glow=13 if lit else 0)
    for x in (4, 12):
        b.box((x - .5, 2, 5.2), (x + .5, 14, 5.9), 'w', skip=('up', 'down', 'north'))
    return b


def monpi():
    b = Mesh({'w': P + 'monpi', 'i': P + 'tetsu', 's': T + 'kogecha', 'particle': P + 'monpi'})
    b.box((0, 0, 9), (16, 16, 13), {'north': 'w', 'south': 'w', 'all': 's', 'side': 's'}, cull=True)
    for y in (12.8, 4.8):                                                   # 乳金物: 八角の鋲
        for x in (4, 12):
            for r, z0, z1 in ((2.0, 8.2, 9), (1.3, 7.2, 8.2)):
                an = [np.pi / 4 * (i + .5) for i in range(9)]
                q = [(x + r * np.cos(a), y + r * np.sin(a)) for a in an]
                for f in ((3, 2, 1, 0), (4, 3, 0, 7), (7, 6, 5, 4)):
                    b.quad([(*q[k], z0, 8 + q[k][0] - x, 8 + q[k][1] - y) for k in f], 'i', dir='north', ao=False)
                for a, c in zip(q[:-1], q[1:]):
                    b.quad([(*c, z0, 0, 0), (*c, z1, 0, 2), (*a, z1, 2, 2), (*a, z0, 2, 0)], 'i', ao=False, lit='north')
    return b


def disc_quads(m, tex, r, z, n=24, **kw):
    """北を向く円盤(中心 8,8)。UV は -16..32 → 0..16"""
    an = [2 * np.pi * (i + .5) / n for i in range(n)]
    p = [(8 + r * np.cos(a), 8 + r * np.sin(a)) for a in an]
    uv = lambda q: ((32 - q[0]) / 3, (32 - q[1]) / 3)
    c = (8, 8)
    for i in range(0, n, 2):
        a, b, d = p[i], p[(i + 1) % n], p[(i + 2) % n]
        m.quad([(*q, z, *uv(q)) for q in (c, d, b, a)], tex, dir='north', ao=False, **kw)
    return p


def mon(name):
    """里の紋: 直径 2.75 ブロックの丸額。壁の前の1マスに置き、まわり 3x3 に張り出す。正面=北"""
    m = Mesh({'g': f'{P}mon_{name}', 'c': f'{P}mon_{name}_c', 's': f'{P}mon_{name}_s', 'r': f'{P}fuchi_{MON[name][3]}', 'particle': f'{P}mon_{name}'}, render='cutout')
    p = disc_quads(m, 'g', 21.4, 13)
    q = [(8 + 23 * np.cos(2 * np.pi * (i + .5) / 24), 8 + 23 * np.sin(2 * np.pi * (i + .5) / 24)) for i in range(24)]
    for i in range(24):                                                     # 盛り上がった縁
        j = (i + 1) % 24
        k = 2 * np.pi * (i + 1) / 24
        w = (i % 4) * 4
        m.quad([(*p[j], 13, w, 0), (*p[i], 13, w + 4, 0), (*p[i], 11.4, w + 4, 2), (*p[j], 11.4, w, 2)], 'r', normals=[(-np.cos(k), -np.sin(k), 0)] * 4, dir='north', ao=False)
        m.quad([(*p[i], 11.4, w, 4), (*p[j], 11.4, w + 4, 4), (*q[j], 11.4, w + 4, 2), (*q[i], 11.4, w, 2)], 'r', normals=[(0, 0, -1)] * 4, dir='north', ao=False)
        m.quad([(*q[i], 11.4, w, 4), (*q[i], 16, w, 9), (*q[j], 16, w + 4, 9), (*q[j], 11.4, w + 4, 4)], 'r', normals=[(np.cos(k), np.sin(k), 0)] * 4, lit='north', ao=False)
    for z, t in ((12.7, 's'), (12.4, 's'), (12.1, 's'), (11.8, 'c')):
        m.rect((32, 32, z), (-48, 0, 0), (0, -48, 0), t, (0, 0, 16, 16), dir='north', ao=False)
    return m


def kanban(id):
    """袖看板: 壁(南)から北へ突き出す腕木に、縦長の板を吊る。両面に字"""
    t = f'{P}kanban_{id}'
    b = Boxes({'t': t, 'w': T + 'kogecha', 'y': T + 'kogecha_y', 'i': P + 'tetsu', 'particle': T + 'kogecha'})
    b.box((7, 12.4, 0), (9, 14.4, 16), 'w', cull=True)                      # 腕木
    b.box((7.2, 7, 14.2), (8.8, 12.4, 15.8), 'w')
    b.box((4.6, 10.6, .4), (11.4, 11.4, 14), 'w')                           # 小屋根
    b.box((5.6, 11.4, .1), (10.4, 12.2, 14.2), 'y')
    for z in (3, 11):
        b.box((7.6, 9.6, z), (8.4, 10.6, z + .8), 'i')
    b.box((6.9, -15.4, .8), (9.1, 9.6, 13.4), {'west': 't', 'east': 't', 'all': 'w', 'side': 'w'}, uv={'west': [0, 0, 16, 16], 'east': [0, 0, 16, 16], 'up': [0, 0, 2, 12], 'down': [0, 0, 2, 12], 'north': [0, 0, 2, 16], 'south': [0, 0, 2, 16]})
    return b


def tanmono_tex():
    """64x64 を 4x4 に割った、巻いた反物の小口。色は無地と縞と和柄の落ち着いた取り合わせ"""
    t = Tex(64, 64, 'kinari', seed=160, tone=.5, wrap=False, steps=14)
    rs = ['enshu', 'kinari', 'kon', 'kuchiba', 'matsuba', 'enshu', 'murasaki', 'kinari', 'kon', 'kogecha', 'enshu', 'ainezu', 'kuchiba', 'kon', 'kinari', 'matsuba']
    for i, r in enumerate(rs):
        cx, cy = (i % 4) * 16 + 8, (i // 4) * 16 + 8
        c = t.rect(cx - 8, cy - 8, cx + 8, cy + 8)
        x, y = t.X + .5 - cx, t.Y + .5 - cy
        d, a = np.hypot(x, y), np.arctan2(y, x)
        t.fill('kogecha', c, .16)
        m = c & (d < 7.7)
        t.fill(r, m, .56)
        t.tone[m] += ((np.mod(d - a / 6.283 * 2.6, 2.6) < 1.1) * -.17 + (-x - y) * .012)[m]     # 巻き目
        t.tone[m & (d > 6.7)] += .10
        t.fill('sugi', c & (d < 1.7), .62)
    t.keep[:] = True
    return t


def tanmono_side():
    """反物の胴(手前に少し出る所)"""
    t = Tex(32, 32, 'kinari', seed=161, tone=.5, steps=12)
    t.tone += t.noise(6, 32, 1) * .06
    return t


def tanmono(v):
    """反物棚: 4段の棚に巻いた反物を積む。正面=北。v=色の並び"""
    b = Boxes({'w': T + 'kogecha', 'y': T + 'kogecha_y', 't': P + 'tanmono', 's': P + 'tanmono_s', 'particle': T + 'kogecha'})
    b.box((0, 0, 4), (1, 16, 16), 'w', cull=True)
    b.box((15, 0, 4), (16, 16, 16), 'w', cull=True)
    b.box((1, 1, 15), (15, 15, 16), 'w', only=('north', 'south'), cull=True)
    for y in (0, 5, 10, 15):
        b.box((1, y, 3.4), (15, y + 1, 15), 'y', cull=True)
    r = np.random.default_rng(v + 5)
    for row in range(3):
        y = 1 + row * 5
        n = 4 if r.random() < .8 else 3
        for k in range(n):
            i = int(r.integers(16))
            x = 1.15 + k * 3.45
            z = 4.3 + r.uniform(-.5, .8)
            u = [(i % 4) * 4, (i // 4) * 4, (i % 4) * 4 + 4, (i // 4) * 4 + 4]
            b.box((x, y, z), (x + 3.3, y + 3.3, 14), {'north': 't', 'all': 's', 'side': 's'}, uv={'north': u}, skip=('south', 'down'))
    return b


def nodate():
    """野点傘: 直径 2.8 ブロックの緋色の和傘。1マスに置き、柄は下の竹へつながる"""
    m = Mesh({'k': P + 'kasa', 'w': T + 'kogecha', 'particle': P + 'kasa'})
    n, R = 20, 22.5
    top, edge, drop = 13.5, 4.5, 1.6
    pt = lambda i, r, y: (8 + r * np.cos(2 * np.pi * i / n), y, 8 + r * np.sin(2 * np.pi * i / n))
    prof = [(1.2, top), (9, 11.2), (17, 7.6), (R, edge)]
    for i in range(n):
        for (r0, y0), (r1, y1) in zip(prof[:-1], prof[1:]):
            u0, u1 = (i % 4) * 4, (i % 4) * 4 + 4
            v0, v1 = r0 / R * 14, r1 / R * 14
            q = [(*pt(i + 1, r0, y0), u1, v0), (*pt(i + 1, r1, y1), u1, v1), (*pt(i, r1, y1), u0, v1), (*pt(i, r0, y0), u0, v0)]
            k = (r1 - r0) / (y0 - y1)
            nr = [(np.cos(2 * np.pi * j / n), k, np.sin(2 * np.pi * j / n)) for j in (i + 1, i + 1, i, i)]
            m.quad(q, 'k', normals=nr, dir='up', ao=False)
            m.quad([(x, y - .25, z, u, w) for x, y, z, u, w in q[::-1]], 'k', dir='down', ao=False, tone=.8)
        q = [(*pt(i + 1, R, edge), 0, 14), (*pt(i + 1, R, edge - drop), 0, 16), (*pt(i, R, edge - drop), 4, 16), (*pt(i, R, edge), 4, 14)]
        m.quad(q, 'k', dir='up', ao=False)
        m.quad(q[::-1], 'k', dir='down', ao=False)
        a, c = pt(i, 2, top - 1.4), pt(i, R - .6, edge - .5)                          # 骨
        d = (.22 * -np.sin(2 * np.pi * i / n), 0, .22 * np.cos(2 * np.pi * i / n))
        m.quad([(a[0] - d[0], a[1], a[2] - d[2], 0, 0), (a[0] + d[0], a[1], a[2] + d[2], 1, 0), (c[0] + d[0], c[1], c[2] + d[2], 1, 16), (c[0] - d[0], c[1], c[2] - d[2], 0, 16)], 'w', dir='down', ao=False)
    m.box((7.2, 0, 7.2), (8.8, 15.4, 8.8), 'w')
    m.box((6.8, 14.4, 6.8), (9.2, 15.2, 9.2), 'w')
    return m


def kasa_tex():
    """32x32: 縦=頂から軒へ。緋の紙に白い蛇の目、骨の折り目、軒の縁取り"""
    t = Tex(32, 32, 'enshu', seed=162, tone=.56, wrap=True, steps=14)
    t.tone += t.noise(5, 20, 1) * .05
    t.tone[np.mod(t.X, 8) < 1] -= .14
    t.tone[np.mod(t.X, 8) == 1] += .08
    m = (t.Y >= 15) & (t.Y < 19)
    t.fill('kami', m, .55)
    t.tone[m & (np.mod(t.X, 8) < 1)] -= .12
    t.fill('kogecha', t.Y < 3, .4)
    t.tone[t.Y == 28] -= .16
    t.fill('kami', t.Y >= 29, .5)
    t.tone[(t.Y >= 29) & (np.mod(t.X, 2) == 0)] -= .12
    t.keep[:] = True
    return t


def chouchin_tex(ground, ink):
    """64x64。横=ぐるり一周(紋が2つ)、縦=上から下。灯りの入った和紙、竹ひごの筋"""
    t = Tex(64, 64, ground, seed=170, tone=.6, wrap=True, steps=20)
    x, y = (t.X + .5) / 64, (t.Y + .5) / 64
    g = np.clip(1.05 - np.hypot((np.mod(x * 2, 1) - .5) * .9, (y - .55) * 1.5) ** 1.5 * 1.5, 0, 1)
    g = np.clip(g + t.noise(16, 16, 2) * .03, 0, 1)
    g -= (np.mod(t.Y, 4) < 1) * .16 - (np.mod(t.Y, 4) == 1) * .05      # 竹ひご
    lo, md, hi = (np.array(c) / 255 for c in ((150, 22, 14), (224, 52, 24), (255, 146, 62)))
    c = np.where(g[..., None] < .6, lo + (md - lo) * np.clip(g[..., None] / .6, 0, 1), md + (hi - md) * np.clip((g[..., None] - .6) / .4, 0, 1))
    m = np.zeros((64, 64), bool)
    k = crest_mask('homura', 32, 2)
    m[17:49, :32], m[17:49, 32:] = k, k
    c = np.where(m[..., None], np.array((64, 12, 10)) / 255 * (.8 + .5 * g[..., None]), c)
    for a, b in ((0, 7), (58, 64)):                                    # 上下の黒い帯
        z = (t.Y >= a) & (t.Y < b)
        c[z] = np.array((58, 26, 18)) / 255 * (.75 + .35 * g[z][:, None])
    t.raw[:], t.rawm[:] = np.clip(c, 0, 1), True
    t.keep[:] = True
    return t


def oochouchin():
    """大提灯: 太さ1.6・丈2.3ブロック。吊った1マスから下の1マス半へ膨らむ。梁の下に置く"""
    m = Mesh({'k': P + 'oochouchin', 'w': T + 'kogecha', 'r': P + 'fuchi_kin', 'particle': P + 'oochouchin'})
    n, y0, y1 = 16, -20.5, 11.5
    prof = [(7.2, 0), (10.8, .12), (12.8, .32), (13.2, .5), (12.8, .68), (10.8, .88), (7.2, 1)]
    for i in range(n):
        a = [2 * np.pi * (j + .5) / n for j in (i, i + 1)]
        u = [16 - (j + 0.0) / n * 16 for j in (i, i + 1)]
        for (r0, v0), (r1, v1) in zip(prof[:-1], prof[1:]):
            h0, h1 = y1 + (y0 - y1) * v0, y1 + (y0 - y1) * v1
            sl = (r0 - r1) / (h0 - h1)
            q = [(8 + r * np.cos(b), h, 8 + r * np.sin(b), w, vv * 16) for b, w, r, h, vv in ((a[1], u[1], r0, h0, v0), (a[1], u[1], r1, h1, v1), (a[0], u[0], r1, h1, v1), (a[0], u[0], r0, h0, v0))]
            m.quad(q, 'k', normals=[(np.cos(b), -sl, np.sin(b)) for b in (a[1], a[1], a[0], a[0])], ao=False, shade=False, glow=13)
        for r, h, up in ((8, y1, 1), (8, y0, -1)):                         # 口輪: 黒漆に金の筋
            p = lambda j, rr, hh: (8 + rr * np.cos(a[j]), hh, 8 + rr * np.sin(a[j]))
            lo, hi = (h - .8, h + 2.4) if up > 0 else (h - 2.4, h + .8)
            nr = [(np.cos(a[j]), 0, np.sin(a[j])) for j in (1, 1, 0, 0)]
            for b0, b1, tx in ((lo, lo + .9, 'r'), (lo + .9, hi - .9, 'w'), (hi - .9, hi, 'r')):
                m.quad([(*p(1, r, b1), 0, 0), (*p(1, r, b0), 0, 2), (*p(0, r, b0), 4, 2), (*p(0, r, b1), 4, 0)], tx, normals=nr, ao=False)
            c = (8, hi if up > 0 else lo, 8)
            t = [(*c, 8, 8), (*p(1, r, c[1]), 12, 4), (*p(0, r, c[1]), 12, 8), (*c, 8, 8)]
            m.quad(t if up > 0 else t[::-1], 'w', dir='up' if up > 0 else 'down', ao=False)
    m.box((7.1, 13.4, 7.1), (8.9, 16, 8.9), 'r')
    m.box((7.4, -27, 7.4), (8.6, -22, 8.6), 'k')
    return m


# ---- 登録 ------------------------------------------------------------------------
def build(o):
    wood = dict(tool='axe', sound='wood', hardness=2, fire=[5, 5], fuel=300)
    zai('kurogane', .5, amp=.03, seed=147).save(P + 'tetsu')
    # 太柱
    o.block('futobashira', '太柱', 'Great Timber Pillar', 'pillar', map='brown', use='通し柱・大黒柱・門の柱。隙間なく積める', mates='shinkabe_* hashira', states='axis', **wood)
    m = o.model(P + 'futobashira', 'minecraft:block/cube_column', {'side': T + 'kogecha', 'end': T + 'koguchi'})
    o.variants('futobashira', {'axis=y': v(m), 'axis=z': v(m, 0, 90), 'axis=x': v(m, 90, 90)})
    o.item('futobashira', m)
    o.shaped('futobashira', 4, ['LL', 'LL'], L='hashira')
    nemaki_tex().save(P + 'nemaki')
    for id, ja, en, tx, use in (('futobashira_shu', '朱塗りの太柱', 'Great Vermilion Pillar', T + 'shunuri', '大門・社殿・大鳥居の円柱'), ('futobashira_nemaki', '朱の太柱（銅巻き）', 'Copper-Shod Vermilion Pillar', P + 'nemaki', '朱の太柱の一番下に')):
        o.block(id, ja, en, 'post', map='red', open=True, boxes=[[.4, 0, .4, 15.6, 16, 15.6]], use=use, mates='tokyou_shu kouran', states='axis waterlogged', **wood)
        o.put(_path(P + id), marubashira(tx).json(), True)
        o.variants(id, {'axis=y': v(P + id), 'axis=z': v(P + id, 0, 90), 'axis=x': v(P + id, 90, 90)})
        o.item(id, P + id)
    o.shaped('futobashira_shu', 4, ['LL', 'LL'], L='hashira_shu')
    o.shapeless('futobashira_nemaki', 1, ['futobashira_shu', 'minecraft:copper_ingot'])
    # 斗栱
    for s, ja, en, w, mp in (('', '', '', T + 'kogecha', 'brown'), ('_shu', '朱の', 'Vermilion ', T + 'shunuri', 'red')):
        for id, j, e, full, use in (('tokyou', '斗栱', 'Bracket Set', True, '軒と壁の間に並べる組物。柱の上に'), ('dashigeta', '出桁', 'Eave Purlin', False, '斗栱と斗栱の間をつなぐ桁')):
            o.block(id + s, ja + j, en + e, 'facing', map=mp, open=True, boxes=[[0, 11, 1, 16, 16, 16], [4, 0, 4, 12, 11, 16]] if full else [[0, 11, 1, 16, 16, 16]], use=use, mates='futobashira yane_*_noki',
                    states='facing(軒の出る向き) waterlogged', **wood)
            o.put(_path(P + id + s), tokyou(w, full).json(), True)
            o.variants(id + s, {f'facing={f}': v(P + id + s, y) for f, y in Y.items()})
            o.item(id + s, P + id + s)
    o.shaped('tokyou', 4, ['PPP', ' H ', ' P '], P='#minecraft:planks', H='hashira')
    o.shaped('dashigeta', 6, ['HHH', 'S S'], H='hashira', S='minecraft:stick')
    o.shapeless('tokyou_shu', 1, ['tokyou', 'minecraft:red_dye'])
    o.shapeless('dashigeta_shu', 1, ['dashigeta', 'minecraft:red_dye'])
    # 虫籠窓
    o.block('mushiko_mado', '虫籠窓', 'Plastered Lattice Window', 'window', sound='plaster', hardness=1.2, map='snow', open=True, use='町家の二階。漆喰で塗り込めた太い格子', mates='shikkui shinkabe', states='facing(表) lit waterlogged',
            boxes=[[0, 0, 0, 16, 16, 6]], light={'level': 11, 'when': {'lit': 'true'}})
    for l in (False, True):
        o.put(_path(P + 'mushiko_mado' + ('_lit' if l else '')), mushiko(l).json(), True)
    o.variants('mushiko_mado', {f'facing={f},lit={str(l).lower()}': v(P + 'mushiko_mado' + ('_lit' if l else ''), y) for f, y in Y.items() for l in (False, True)})
    o.item('mushiko_mado', P + 'mushiko_mado')
    o.shaped('mushiko_mado', 4, ['KSK', 'KPK', 'KSK'], K='shikkui', S='minecraft:stick', P='minecraft:paper')
    # 門扉
    monpi_tex().save(P + 'monpi')
    o.block('monpi', '鋲打ちの門扉', 'Studded Gate Panel', 'facing', map='brown', sound='wood', tool='axe', hardness=3, resistance=8, open=True, boxes=[[0, 0, 8, 16, 16, 13]], use='大門の扉。並べて大きな扉にする', mates='futobashira',
            states='facing(鋲のある面) waterlogged')
    o.put(_path(P + 'monpi'), monpi().json(), True)
    o.variants('monpi', {f'facing={f}': v(P + 'monpi', y) for f, y in Y.items()})
    o.item('monpi', P + 'monpi')
    o.shaped('monpi', 4, ['NPN', 'PPP', 'NPN'], N='minecraft:iron_nugget', P='#minecraft:planks')
    # 紋の額
    for r in dict.fromkeys(m[3] for m in MON.values()):
        rim_tex(r).save(f'{P}fuchi_{r}')
    dye = dict(homura='red', hayate='green', ikazuchi='purple', iwao='brown', mio='blue')
    for id, (ja, en, g, r, k) in MON.items():
        for t, s in zip(mon_tex(id, g, r, k), ('', '_c', '_s')):
            t.save(f'{P}mon_{id}{s}')
        o.block('mon_' + id, f'紋の額（{ja}）', f'Village Crest ({en})', 'facing', tool='axe', sound='wood', hardness=1.2, map='gold', open=True, no_collision=True, boxes=[[0, 0, 11, 16, 16, 16]], use='門や館の正面に掛ける。3×3 の大きさ',
                states='facing waterlogged')
        o.put(_path(f'{P}mon_{id}'), mon(id).json(), True)
        o.variants('mon_' + id, {f'facing={f}': v(f'{P}mon_{id}', y) for f, y in Y.items()})
        o.item('mon_' + id, f'{P}mon_{id}', {'gui': {'rotation': [0, 180, 0], 'scale': [.33, .33, .33]}, 'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, -3], 'scale': [.33, .33, .33]},
                                             'ground': {'translation': [0, 2, 0], 'scale': [.15, .15, .15]}, 'thirdperson_righthand': {'rotation': [0, 180, 0], 'scale': [.2, .2, .2]}, 'firstperson_righthand': {'rotation': [0, 160, 0], 'scale': [.2, .2, .2]}})
        # 紋の敷石 7x7
        mi = 'mon_ishi_' + id
        mon_ishi_tex(id).save(P + mi)
        o.block(mi, f'紋の敷石（{ja}）', f'Crest Paving ({en})', 'crest', sound='stone', hardness=1.6, resistance=6, needs_tool=True, map='stone', use='広場の真ん中に敷く。続けて置くと7×7枚で1つの紋になる。しゃがんで置くと新しい紋の真ん中', mates='ishidatami shikiishi',
                states='facing(読む人の立つ側) u(左から 0..6) v(上から 0..6)')
        if id == 'homura':
            for u in range(7):
                for w in range(7):
                    k = 16 / 7
                    o.put(_path(f'{P}mon_ishi/{u}_{w}'), {'parent': 'minecraft:block/block', 'textures': {'particle': '#side'}, 'elements': [{'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': {
                        'up': {'texture': '#top', 'uv': [round((u + 1) * k, 4), round((w + 1) * k, 4), round(u * k, 4), round(w * k, 4)], 'cullface': 'up'}, **{f: {'texture': '#side', 'uv': [0, 0, 16, 16], 'cullface': f} for f in ('down', *Y)}}}]}, True)
        for u in range(7):
            for w in range(7):
                o.model(f'{P}{mi}/{u}_{w}', f'{P}mon_ishi/{u}_{w}', {'top': P + mi, 'side': 'ninkai:block/yuka/shikiishi_0'})
        o.variants(mi, {f'facing={f},u={u},v={w}': v(f'{P}{mi}/{u}_{w}', y) for f, y in Y.items() for u in range(7) for w in range(7)})
        o.put(_path(f'{P}{mi}/item'), {'parent': 'minecraft:block/block', 'textures': {'top': P + mi, 'side': 'ninkai:block/yuka/shikiishi_0', 'particle': '#side'}, 'elements': [{'from': [0, 6, 0], 'to': [16, 10, 16], 'faces': {
            'up': {'texture': '#top', 'uv': [16, 16, 0, 0]}, **{f: {'texture': '#side', 'uv': [0, 0, 16, 4] if f != 'down' else [0, 0, 16, 16]} for f in ('down', *Y)}}}]}, True)
        o.item(mi, f'{P}{mi}/item', {'gui': {'rotation': [55, 180, 0], 'translation': [0, 0, 0], 'scale': [.9, .9, .9]}})
        o.shaped(mi, 7, ['SSS', 'SDS', 'SSS'], S='shikiishi', D=f'minecraft:{dye[id]}_dye')
        o.shaped('mon_' + id, 1, ['GPG', 'PDP', 'GPG'], G='minecraft:gold_nugget', P='#minecraft:planks', D=f'minecraft:{dye[id]}_dye')
    # 袖看板
    mat = dict(cha='minecraft:green_dye', gofuku='#minecraft:wool', kusuri='minecraft:glass_bottle', kaji='minecraft:iron_ingot', yado='minecraft:lantern', yu='minecraft:water_bucket', yorozu='minecraft:chest', meshi='minecraft:bowl')
    for id, (ja, en, tx, w, k) in KANBAN.items():
        kanban_tex(tx, w, k).save(f'{P}kanban_{id}')
        o.block('kanban_' + id, ja, en, 'facing', tool='axe', sound='wood', hardness=1, map='wood', open=True, no_collision=True, boxes=[[6.5, 0, 0, 9.5, 15, 16]], use='壁から突き出す看板。両面に字', states='facing(突き出す向き) waterlogged')
        o.put(_path(f'{P}kanban_{id}'), kanban(id).json(), True)
        o.variants('kanban_' + id, {f'facing={f}': v(f'{P}kanban_{id}', y) for f, y in Y.items()})
        o.item('kanban_' + id, f'{P}kanban_{id}', {'gui': {'rotation': [0, 90, 0], 'translation': [0, 2.5, 0], 'scale': [.5, .5, .5]}, 'fixed': {'rotation': [0, 90, 0], 'translation': [0, 2, 0], 'scale': [.5, .5, .5]},
                                                    'ground': {'translation': [0, 3, 0], 'scale': [.25, .25, .25]}})
        o.shaped('kanban_' + id, 1, ['SSS', 'NMN', 'PPP'], S='minecraft:stick', N='minecraft:iron_nugget', M=mat[id], P='#minecraft:planks')
    # 店の造作
    tanmono_tex().save(P + 'tanmono')
    tanmono_side().save(P + 'tanmono_s')
    o.block('tanmono_dana', '反物棚', 'Shelf of Cloth Bolts', 'facing', tool='axe', sound='wood', hardness=1.5, map='brown', open=True, boxes=[[0, 0, 3.4, 16, 16, 16]], fire=[20, 30], fuel=300, use='呉服屋の壁いっぱいに並べる', mates='kanban_gofuku',
            states='facing waterlogged（絵は場所で変わる）')
    for i in range(4):
        o.put(_path(f'{P}tanmono_dana_{i}'), tanmono(i).json(), True)
    o.variants('tanmono_dana', {f'facing={f}': [v(f'{P}tanmono_dana_{i}', y) for i in range(4)] for f, y in Y.items()})
    o.item('tanmono_dana', P + 'tanmono_dana_0')
    o.shaped('tanmono_dana', 2, ['PPP', 'WWW', 'PPP'], P='#minecraft:planks', W='#minecraft:wool')
    kasa_tex().save(P + 'kasa')
    o.block('nodate_gasa', '野点傘', 'Tea Parasol', 'shaped', tool='axe', sound='cloth', hardness=.6, map='red', open=True, boxes=[[1, 8, 1, 15, 14, 15], [7, 0, 7, 9, 8, 9]], fire=[30, 40], fuel=200, use='竹の柵の上に立てる大きな和傘。直径およそ3マス', mates='縁台（minecraft:bamboo_fence の上）',
            states='waterlogged')
    o.put(_path(P + 'nodate_gasa'), nodate().json(), True)
    o.variants('nodate_gasa', {'': v(P + 'nodate_gasa')})
    o.item('nodate_gasa', P + 'nodate_gasa', {'gui': {'rotation': [30, 45, 0], 'translation': [0, -1, 0], 'scale': [.33, .33, .33]}, 'ground': {'translation': [0, 2, 0], 'scale': [.15, .15, .15]}, 'fixed': {'scale': [.33, .33, .33]},
                                               'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2, 0], 'scale': [.25, .25, .25]}, 'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [.2, .2, .2]}})
    o.shaped('nodate_gasa', 1, ['WRW', 'SBS', ' B '], W='minecraft:paper', R='minecraft:red_dye', S='minecraft:stick', B='minecraft:bamboo')
    # 大きな灯り
    chouchin_tex('enshu', 'k_sumi').save(P + 'oochouchin')
    G = {'gui': {'rotation': [20, 30, 0], 'translation': [0, 5, 0], 'scale': [.40, .40, .40]}, 'ground': {'translation': [0, 5, 0], 'scale': [.2, .2, .2]}, 'fixed': {'translation': [0, 5, 0], 'scale': [.4, .4, .4]},
         'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 4, 0], 'scale': [.25, .25, .25]}, 'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 4, 0], 'scale': [.25, .25, .25]}}
    o.block('oochouchin', '大提灯', 'Great Paper Lantern', 'shaped', tool='axe', sound='cloth', hardness=.6, map='red', open=True, boxes=[[0, 0, 0, 16, 16, 16]], light=15, fire=[30, 40], use='門・社・大通りの梁に吊る。下へ1マス半ふくらむ', mates='chouchin_dai_homura',
            states='waterlogged')
    o.put(_path(P + 'oochouchin_m'), oochouchin().json(), True)
    o.variants('oochouchin', {'': v(P + 'oochouchin_m')})
    o.item('oochouchin', P + 'oochouchin_m', G)
    o.shaped('oochouchin', 1, ['PBP', 'PTP', 'PBP'], P='ninkai:washi', B='minecraft:bamboo', T='minecraft:lantern')
