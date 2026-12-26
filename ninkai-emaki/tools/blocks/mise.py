"""店の造作。商いごとの印を染め抜いた暖簾、袖看板、品の並ぶ棚（巻物・得物・道具・薬・荒物）。"""
import numpy as np
from PIL import Image, ImageDraw, ImageFont

from art.gen import Y, v
from art.mat import *  # noqa: F403
from art.model import Boxes, Mesh, _path
from art.tex import Tex
from blocks.kumiki import FONT, T, kanban, kanban_tex
from nk.content.mise_mon import mon

P = 'ninkai:block/mise/'
K = 'ninkai:block/kumiki/'
# 商い: (名, 英名, 布の色, 染め足しの材, 地図の色)。色は mise.Trade と同じ
NOREN = {
    'makimono': ('巻物屋', 'Scroll Shop', 0x5B3A6E, 'ninkai:washi', 'purple'), 'buki': ('武器屋', 'Weapon Shop', 0x8A2E22, 'minecraft:iron_ingot', 'red'),
    'dougu': ('道具屋', 'Tool Shop', 0x2F4A6E, 'minecraft:tripwire_hook', 'blue'), 'yorozu': ('よろず屋', 'General Store', 0x9A6A2A, 'minecraft:barrel', 'orange'),
    'kusuri': ('薬屋', 'Apothecary', 0x4F7048, 'minecraft:glass_bottle', 'green'), 'chaya': ('茶屋', 'Tea House', 0xA85A2C, 'minecraft:wheat', 'orange'),
    'gofuku': ('装束屋', 'Clothier', 0xB23A52, 'minecraft:string', 'pink'), 'gyoushou': ('行商', 'Peddler', 0x5C6A62, 'minecraft:leather', 'gray'),
}
KANBAN = {'makimono': ('巻物屋の看板', "Scroll Seller's Sign", '巻物', 'kogecha', 'kin', 'ninkai:washi'), 'buki': ('武器屋の看板', "Armourer's Sign", '武具', 'yakisugi', 'shikkui', 'minecraft:iron_sword'),
          'dougu': ('道具屋の看板', "Tool Seller's Sign", '道具', 'hinoki', 'k_sumi', 'minecraft:tripwire_hook'), 'dango': ('団子屋の看板', "Dango Stand Sign", '団子', 'sugi', 'k_sumi', 'minecraft:wheat')}


def rgb(c):
    return np.array([c >> 16, c >> 8 & 255, c & 255], float)


def noren_tex(n, color):
    """64x64。上 48px が布（中央で割れる）、下 16px は竿と乳。UV は暖簾の共通モデルと同じ"""
    t = Tex(64, 64, 'susutake', seed=880, tone=.5, wrap=False, steps=14)
    c = t.Y < 48
    f = 1 + ((t.X + t.Y) % 2) * .035 + ((t.X // 2) % 2) * .03 + t.noise(9, 50, 2) * .05
    f *= np.where(t.Y < 4, .82, 1) * np.where((abs(t.X - 31.5) < 1.6) | (t.X < 2) | (t.X > 61), .80, 1)
    g = np.zeros((64, 64))
    g[4:40, 14:50] = mon(n, 36)
    band = (t.Y == 42) | (t.Y == 43) | (t.Y == 45)
    im = rgb(color)[None, None] * f[..., None]
    k = np.maximum(g, band * .9)[..., None]
    im = im * (1 - k) + np.array([236, 226, 202]) * f[..., None] * k
    t.raw[c], t.rawm[c] = im[c].clip(0, 255) / 255, True
    p = ~c
    t.tone[p] = (.70 - (t.Y - 48) * .03)[p]
    t.tone[p & (t.X % 26 == 12)] -= .2
    t.keep[:] = True
    return t


def koguchi_tex():
    """64x64 を 4x4 に割った、巻物の小口。表具の色の輪、巻いた紙、軸先"""
    t = Tex(64, 64, 'kinari', seed=881, tone=.62, wrap=False, steps=14)
    cs = (0x6E2A2E, 0x2E4A34, 0x2B3A5E, 0x5B3A6E, 0x7A5220, 0x8E3A26, 0x3E5A5E, 0x4A3A2A)
    for i in range(16):
        cx, cy = (i % 4) * 16 + 8, (i // 4) * 16 + 8
        c = t.rect(cx - 8, cy - 8, cx + 8, cy + 8)
        x, y = t.X + .5 - cx, t.Y + .5 - cy
        d, a = np.hypot(x, y), np.arctan2(y, x)
        t.fill('kogecha', c, .10)
        m = c & (d < 7.8)
        t.fill('kinari', m, .66)
        t.tone[m] += ((np.mod(d - a / 6.283 * 2.4, 2.4) < .9) * -.24 - (x + y) * .012)[m]
        e = m & (d > 6.2)
        k = 1 - (x + y)[e] * .025
        t.raw[e], t.rawm[e] = (rgb(cs[(i * 5) % 8])[None] * k[:, None]).clip(0, 255) / 255, True
        t.fill('kin' if i % 3 == 0 else 'kogecha', c & (d < 2.5), .60)
        t.tone[c & (d < 2.5) & (x + y < -1)] += .16
    t.keep[:] = True
    return t


def side_tex():
    """64x64 を 4x4 に割った表具の裂。横から見える胴"""
    t = Tex(64, 64, 'kinari', seed=882, tone=.5, wrap=False, steps=14)
    cs = (0x6E2A2E, 0x2E4A34, 0x2B3A5E, 0x5B3A6E, 0x7A5220, 0x8E3A26, 0x3E5A5E, 0x4A3A2A)
    for i in range(16):
        c = t.rect(i % 4 * 16, i // 4 * 16, i % 4 * 16 + 16, i // 4 * 16 + 16)
        x, y = t.X % 16, t.Y % 16
        k = 1 + .12 * np.sin((y + .5) / 16 * np.pi) + ((x + y) % 4 == 0) * .10 + ((x - y) % 4 == 0) * .10
        im = rgb(cs[(i * 5) % 8])[None, None] * k[..., None]
        ob = (x > 6) & (x < 9)
        im[ob] = np.array([226, 208, 168]) * k[ob][:, None]
        t.raw[c], t.rawm[c] = im[c].clip(0, 255) / 255, True
    t.keep[:] = True
    return t


def cell(i):
    return [(i % 4) * 4, (i // 4) * 4, (i % 4) * 4 + 4, (i // 4) * 4 + 4]


def frame(tex, shelves, deep=4.0):
    b = Boxes({'w': T + 'kogecha', 'y': T + 'kogecha_y', 'particle': T + 'kogecha', **tex})
    b.box((0, 0, deep), (1, 16, 16), 'w', cull=True)
    b.box((15, 0, deep), (16, 16, 16), 'w', cull=True)
    b.box((1, 0, 15), (15, 16, 16), 'w', only=('north', 'south'), cull=True)
    for y in shelves:
        b.box((1, y, deep - .6), (15, y + 1, 15), 'y', cull=True)
    return b


def makimono_dana(n):
    """巻物棚: 上三段は小口を見せて俵に積み、下は横に寝かせた大巻"""
    b = frame({'t': P + 'koguchi', 's': P + 'makiura'}, (0, 5, 10, 15))
    r = np.random.default_rng(n + 3)
    for row in (1, 2):
        y0, x = 1 + row * 5, 1.2
        for layer, m in enumerate((5, 4)):
            w = 2.55
            for k in range(m):
                if layer == 1 and r.random() < .28:
                    continue
                i, z = int(r.integers(16)), 4.5 + r.uniform(-.5, 1.4)
                xx = 1.55 + (k + .5 * layer) * w + r.uniform(-.05, .05)
                yy = y0 + layer * 1.95
                b.box((xx, yy, z), (xx + 2.2, yy + 1.98, 14.4), {'north': 't', 'all': 's', 'side': 's'}, uv={'north': cell(i), **{f: cell(i) for f in ('up', 'east', 'west', 'down')}}, skip=('south',))
                b.box((xx + .75, yy + .65, z - .5), (xx + 1.45, yy + 1.3, z), 'y', skip=('south',))
    for k in range(2):                                                # 下段: 横たわる大巻
        i = int(r.integers(16))
        z = 5 + k * 4.6
        b.box((2.4, 1, z), (13.6, 4.4 - k * .2, z + 3.8), {'all': 's', 'side': 's', 'east': 't', 'west': 't'}, uv={f: cell(i) for f in ('north', 'south', 'up', 'down', 'east', 'west')})
        for x in (1.5, 13.6):
            b.box((x, 2, z + 1.2), (x + .9, 3.4, z + 2.6), 'y')
    return b


def atlas_tex():
    """64x64 を 4x4 に割った、棚の小物の肌。0刃 1鍔金 2朱糸 3藍糸 4縄 5竹籠 6陶(飴) 7陶(白) 8引出し 9引出し(札) 10薬袋 11黒漆 12布(茜) 13布(萌黄) 14炭 15木口"""
    t = Tex(64, 64, 'kogecha', seed=885, tone=.5, wrap=False, steps=14)
    R = [('kurogane', .66), ('kin', .6), ('enshu', .5), ('kon', .55), ('kuchiba', .58), ('takekawa', .55), ('kuchiba', .34), ('shikkui', .62), ('kogecha', .56), ('kogecha', .56), ('kinari', .66), ('k_sumi', .28), ('enshu', .62), ('matsuba', .6), ('k_sumi', .18), ('sugi', .6)]
    for i, (r, k) in enumerate(R):
        c = t.rect(i % 4 * 16, i // 4 * 16, i % 4 * 16 + 16, i // 4 * 16 + 16)
        x, y = t.X % 16, t.Y % 16
        t.fill(r, c, k)
        t.tone[c] += (t.noise(5, 5, 20 + i) * .05)[c]
        if i == 0:
            t.tone[c & (y > 9 + np.sin(x * .8))] += .20
            t.tone[c & (y < 3)] -= .16
        if i in (2, 3):
            t.fill('kinari', c & (abs((x % 5) - 2 - abs(y % 6 - 3) * .7) < .8), .62)
        if i == 4:
            t.tone[c & ((x + y) % 5 < 2)] -= .18
        if i == 5:
            t.tone[c & (((x // 2).astype(int) + (y // 2).astype(int)) % 2 == 0)] -= .15
            t.tone[c & (y < 2)] += .12
        if i in (6, 7):
            t.tone[c] += (.10 - y * .014)[c]
            t.fill('kogecha' if i == 7 else 'k_sumi', c & (y < 4 + 2 * np.sin(x * .7 + i)), .30)
        if i in (8, 9):
            e = np.minimum(np.minimum(x, 15 - x), np.minimum(y, 15 - y))
            t.tone[c & (e < 1)] -= .28
            t.tone[c & (e >= 1) & (e < 2)] += .10
            if i == 9:
                t.fill('kinari', c & (x > 3) & (x < 12) & (y > 2) & (y < 9), .68)
                t.fill('k_sumi', c & (x > 5) & (x < 10) & (y > 3) & (y < 8) & ((x + y) % 3 < 1.5), .22)
            t.fill('kin', c & (abs(x - 7.5) < 1.6) & (abs(y - (11.5 if i == 9 else 8)) < 1.1), .66)
        if i == 10:
            t.fill('enshu', c & (abs(x - 7.5) < 2.2) & (abs(y - 6) < 2.2), .55)
            t.fill('k_sumi', c & (abs(x - 7.5) < 1) & (y > 9) & (y < 15) & (y % 2 < 1), .24)
            t.tone[c & (y < 2)] -= .2
        if i in (12, 13):
            t.fill('kinari', c & ((x % 8 - 4) ** 2 + (y % 8 - 4) ** 2 < 3.2), .64)
        if i == 15:
            d = np.hypot(x - 7.5, y - 7.5)
            t.tone[c & (np.mod(d, 2.6) < 1)] -= .14
    t.keep[:] = True
    return t


def piece(b, a, c, i, only=None, skip=()):
    """小物の箱。どの面も肌 i を、面の大きさなりに切り取って貼る"""
    u, v_ = (i % 4) * 4, (i // 4) * 4
    d = [min(4, abs(c[k] - a[k]) * .5 + .6) for k in range(3)]
    uv = {f: [u, v_, u + d[0], v_ + d[1]] for f in ('north', 'south')} | {f: [u, v_, u + d[2], v_ + d[1]] for f in ('east', 'west')} | {f: [u, v_, u + d[0], v_ + d[2]] for f in ('up', 'down')}
    b.box(a, c, 't', uv=uv, only=only, skip=skip)


def whole(b, a, c, i):
    """正面に肌 i をまるごと"""
    u, v_ = (i % 4) * 4, (i // 4) * 4
    b.box(a, c, {'north': 't', 'all': 'w', 'side': 'w'}, uv={'north': [u, v_, u + 4, v_ + 4]}, skip=('south',))


def buki_dana(n):
    """刀架: 三段の腕木に、横たえた得物。下は砥石と槌"""
    b = frame({'t': P + 'komono'}, (0, 15))
    r = np.random.default_rng(n + 11)
    for x in (3, 12):
        b.box((x, 1, 13), (x + 1.2, 15, 15), 'w')
    for row, y in enumerate((4.2, 8.0, 11.8)):
        for x in (3, 12):
            b.box((x, y - .9, 5.2), (x + 1.2, y, 13), 'y')
            b.box((x, y, 5.2), (x + 1.2, y + 1.1, 6.0), 'y')
        k = (row + n) % 3
        z, ito = 6.4 + row * .4, 2 + (row + n) % 2
        if k == 2:                                                    # 鞘に納めた一振り
            piece(b, (1.4, y, z), (10.6, y + 1.5, z + 1.1), 11)
            piece(b, (8.2, y - .1, z - .1), (8.9, y + 1.6, z + 1.2), 1)
        else:
            piece(b, (1.2, y, z + .2), (10.6, y + 1.5, z + .8), 0)
        piece(b, (10.6, y - .7, z - .4), (11.2, y + 2.2, z + 1.4), 1)
        piece(b, (11.2, y + .1, z), (15.0, y + 1.4, z + 1.1), ito)
    piece(b, (2, 1, 5), (7.2, 2.3, 8.2), 14)
    piece(b, (9.2, 1, 5.4), (12.8, 2.8, 7.6), 0); piece(b, (10.6, 1.4, 7.6), (11.4, 2.2, 13), 15)
    return b


def dougu_dana(n):
    """小引出しの箪笥。上の段に束ねた縄と竹筒"""
    b = frame({'t': P + 'komono'}, (0, 10.2, 15))
    r = np.random.default_rng(n + 21)
    for j in range(3):
        for i in range(4):
            x, y = 1.1 + i * 3.47, 1.05 + j * 3.05
            o = 1.5 if (i + j * 3 + n * 5) % 7 == 0 else 0
            whole(b, (x, y, 4.0 - o), (x + 3.38, y + 2.95, 14.6), 9 if (i + j + n) % 3 == 0 else 8)
    z = 5
    for k in range(3):                                                # 縄の束(四角い輪を重ねて丸みを出す)
        x = 1.6 + k * 1.1
        piece(b, (1.6, 11.2 + k * .95, z), (6.4, 12.1 + k * .95, z + 6 - k * .6), 4)
    for k in range(4):
        h = 2.6 + r.uniform(0, 1.0)
        piece(b, (7.6 + k * 1.85, 11.2, 5.0 + (k % 2) * 1.6), (9.2 + k * 1.85, 11.2 + h, 6.6 + (k % 2) * 1.6), (5, 11, 2, 11)[(k + n) % 4])
        piece(b, (7.9 + k * 1.85, 11.2 + h, 5.3 + (k % 2) * 1.6), (8.9 + k * 1.85, 11.6 + h, 6.3 + (k % 2) * 1.6), 1)
    return b


def yorozu_dana(n):
    """荒物の棚: 籠・壺・巻いた布・徳利"""
    b = frame({'t': P + 'komono'}, (0, 5, 10, 15))
    r = np.random.default_rng(n + 31)
    for row in range(3):
        y, x = 1 + row * 5, 1.4
        while x < 12:
            k = int(r.integers(5))
            w = (4.2, 3.2, 3.6, 2.2, 4.4)[k]
            if x + w > 14.8:
                break
            z = 4.6 + r.uniform(0, 1.2)
            if k == 0:                                                # 籠
                piece(b, (x, y, z), (x + w, y + 2.4, z + 4.4), 5)
                piece(b, (x + .5, y + 2.4, z + .5), (x + w - .5, y + 3.2, z + 3.8), (12, 13, 15)[int(r.integers(3))])
            elif k == 1:                                              # 壺
                i = 6 + int(r.integers(2))
                piece(b, (x, y + .4, z), (x + w, y + 2.8, z + w), i); piece(b, (x + .5, y, z + .5), (x + w - .5, y + 3.4, z + w - .5), i); piece(b, (x + .9, y + 3.4, z + .9), (x + w - .9, y + 3.8, z + w - .9), 14)
            elif k == 2:                                              # 布の巻き
                for q in range(2):
                    piece(b, (x, y + q * 1.6, z), (x + w, y + 1.5 + q * 1.6, z + 4), 12 + int(r.integers(2)))
            elif k == 3:                                              # 徳利
                piece(b, (x, y, z), (x + w, y + 2.3, z + w), 7); piece(b, (x + .6, y + 2.3, z + .6), (x + w - .6, y + 3.7, z + w - .6), 7)
            else:                                                     # 笊を立て掛けて
                piece(b, (x, y, z + 2.4), (x + w, y + 3.6, z + 3.0), 5); piece(b, (x + 1.2, y, z), (x + w - 1.2, y + 1.5, z + 1.8), 6)
            x += w + r.uniform(.2, .6)
    return b


def kusuri_dana(n):
    """百味箪笥: 札を貼った引出しがびっしり。上に薬袋と薬壺"""
    b = frame({'t': P + 'komono'}, (0, 11.6, 15))
    for j in range(4):
        for i in range(5):
            x, y = 1.1 + i * 2.78, 1.05 + j * 2.62
            o = 1.4 if (i * 2 + j * 3 + n * 4) % 11 == 0 else 0
            whole(b, (x, y, 4.0 - o), (x + 2.7, y + 2.54, 14.6), 9)
    for k in range(3):
        whole(b, (1.5 + k * 2.2, 12.6, 5.2 + k % 2), (3.5 + k * 2.2, 14.9, 6.4 + k % 2), 10)
    for k in range(2):
        x = 8.6 + k * 3.1
        piece(b, (x, 12.6, 5), (x + 2.6, 14.4, 7.6), 7 - (k + n) % 2); piece(b, (x + .5, 14.4, 5.5), (x + 2.1, 14.9, 7.1), 12)
    return b


# ---------------------------------------------------------------- 大看板。1マスに置き、左右へ1マスずつ張り出す。正面=北

def fude(text, w, h, size, step=1.0):
    """横書きの筆字(右から左)を w×h の 0..1 で"""
    im = Image.new('L', (w * 4, h * 4))
    dr, f, n = ImageDraw.Draw(im), ImageFont.truetype(FONT, int(size * 4)), len(text)
    for i, ch in enumerate(text):
        dr.text((w * 2 + ((n - 1) / 2 - i) * size * 4 * step, h * 2), ch, font=f, fill=255, anchor='mm')
    return np.asarray(im.resize((w, h), Image.BOX), float) / 255


def tube(m, axis, a, b, r0, r1, tex, uv, c=(8, 8, 8), segs=12, ry=1.0, phase=0.0, inside=False):
    """円筒・円錐。軸 axis に沿って a→b、半径 r0→r1。uv=(u0,v0,u1,v1): u=軸の向き、v=周り"""
    i = 'xyz'.index(axis)
    j, k = [(1, 2), (0, 2), (0, 1)][i]
    def pt(q, r, t):
        p = [0, 0, 0]
        p[i], p[j], p[k] = q, c[j] + r * np.cos(t) * (ry if j == 1 else 1), c[k] + r * np.sin(t) * (ry if k == 1 else 1)
        return p
    sl = (r0 - r1) / max(.01, abs(b - a))
    for n in range(segs):
        t0, t1 = (np.pi * 2 * (n + d) / segs + phase for d in (0, 1))
        v0, v1 = (uv[1] + (uv[3] - uv[1]) * (n + d) / segs for d in (0, 1))
        q = [(*pt(a, r0, t0), uv[0], v0), (*pt(a, r0, t1), uv[0], v1), (*pt(b, r1, t1), uv[2], v1), (*pt(b, r1, t0), uv[2], v0)]
        N = []
        for t in (t0, t1, t1, t0):
            e = [0, 0, 0]
            e[i], e[j], e[k] = sl * np.sign(b - a), np.cos(t), np.sin(t)
            N.append(np.array(e) * (-1 if inside else 1))
        g = np.array([p_[:3] for p_ in q])
        if np.dot(np.cross(g[1] - g[0], g[2] - g[0]), N[0]) < 0:
            q, N = q[::-1], N[::-1]
        m.quad(q, tex, normals=N, dir='up' if np.cos(t0) > .3 and j == 1 else 'north', ao=False)


def disc(m, axis, at, r, tex, uv, out, c=(8, 8, 8), segs=12, ry=1.0, phase=0.0):
    i = 'xyz'.index(axis)
    j, k = [(1, 2), (0, 2), (0, 1)][i]
    cu, cv, ru, rv = (uv[0] + uv[2]) / 2, (uv[1] + uv[3]) / 2, (uv[2] - uv[0]) / 2, (uv[3] - uv[1]) / 2
    def pt(t, s=1):
        p = [0, 0, 0]
        p[i], p[j], p[k] = at, c[j] + s * r * np.cos(t) * (ry if j == 1 else 1), c[k] + s * r * np.sin(t) * (ry if k == 1 else 1)
        return (*p, cu + s * ru * np.sin(t), cv - s * rv * np.cos(t))
    nr = [0, 0, 0]
    nr[i] = out
    for n in range(0, segs, 2):
        t = [np.pi * 2 * (n + d) / segs + phase for d in (0, 1, 2)]
        q = [pt(0, 0), pt(t[0]), pt(t[1]), pt(t[2])]
        g = np.array([p_[:3] for p_ in q])
        if np.dot(np.cross(g[1] - g[0], g[2] - g[0]), nr) < 0:
            q = q[::-1]
        m.quad(q, tex, normals=[nr] * 4, dir=('west' if out < 0 else 'east') if axis == 'x' else ('north' if out < 0 else 'south') if axis == 'z' else ('down' if out < 0 else 'up'), ao=False)


def canvas(base='kinari', tone=.6, seed=900):
    return Tex(128, 128, base, seed=seed, tone=tone, wrap=False, steps=14)


def washi(t, m, seed=1):
    t.fill('kinari', m, .70)
    t.tone[m] += (t.noise(22, 9, seed) * .04 + t.noise(3, 3, seed + 1) * .02)[m]


def oo_makimono():
    """大巻物。表具の裂を巻いた太い胴と金の軸先、垂れた本紙に『千技一巻』"""
    t = canvas(seed=901)
    kami = t.Y < 84
    washi(t, kami)
    e = np.minimum(t.X, 127 - t.X)
    t.raw[kami & (e < 7)], t.rawm[kami & (e < 7)] = (rgb(0x5B3A6E)[None] * (1 + ((t.X + t.Y) % 4 == 0)[kami & (e < 7)] * .16)[:, None]) / 255, True
    t.fill('kin', kami & (e >= 7) & (e < 8.5), .6)
    g = np.zeros((128, 128))
    g[8:84] = fude('千技一巻', 128, 76, 27, 1.02)
    k = g > .42
    t.fill('k_sumi', k, .20)
    t.tone[k] += (t.noise(9, 14, 7) * .10)[k]
    s = np.zeros((128, 128), bool)
    s[60:74, 14:28] = True
    t.fill('enshu', s, .56)
    q = mon('makimono', 11) > .5
    t.fill('kinari', np.pad(q, ((61, 128 - 72), (15, 128 - 26))), .7)
    ura = (t.Y >= 84) & (t.Y < 112)                                    # 胴の裂
    x, y = t.X % 14 - 6.5, (t.Y - 84) % 14 - 6.5
    f = 1 + .05 * t.noise(8, 8, 4)[...] + (abs(np.hypot(x, y) - 5.5) < .8) * .30 + (np.hypot(x, y) < 1.8) * .22
    t.raw[ura], t.rawm[ura] = (rgb(0x5B3A6E)[None] * f[ura][:, None]).clip(0, 255) / 255, True
    ob = ura & (abs(t.X - 63.5) < 9)
    t.fill('kin', ob, .52)
    t.tone[ob & ((t.X + t.Y) % 6 < 2)] += .14
    h = t.Y >= 112                                                    # 0..15 小口 / 16..31 金 / 32.. 黒塗
    x, y = t.X + .5 - 8, t.Y + .5 - 120
    d, a = np.hypot(x, y), np.arctan2(y, x)
    c = h & (t.X < 16)
    washi(t, c, 5)
    t.tone[c & (np.mod(d - a / 6.283 * 2, 2) < .8)] -= .24
    t.fill('kin', h & (t.X >= 16) & (t.X < 48), .60)
    t.tone[h & (t.X >= 16) & (t.X < 48)] += (t.noise(5, 3, 8) * .10)[h & (t.X >= 16) & (t.X < 48)]
    t.fill('kogecha', h & (t.X >= 48), .4)
    t.keep[:] = True
    t.save(P + 'oo_makimono')
    m = Mesh({'t': P + 'oo_makimono', 'particle': T + 'kogecha'})
    c, R = (8, 10, 8), 5.6
    tube(m, 'x', -9, 25, R, R, 't', (0, 10.5, 16, 14), c)
    for a, o in ((-9, -1), (25, 1)):
        disc(m, 'x', a, R, 't', (0, 14, 2, 16), o, c)
        tube(m, 'x', a, a + o * 2.6, 1.9, 1.9, 't', (6, 14, 8, 16), c, 8)
        tube(m, 'x', a + o * 2.6, a + o * 4.2, 2.9, 2.9, 't', (2, 14, 4, 16), c, 8)
        disc(m, 'x', a + o * 4.2, 2.9, 't', (4, 14, 6, 16), o, c, 8)
        disc(m, 'x', a + o * 2.6, 2.9, 't', (4, 14, 6, 16), -o, c, 8)
    z = 8 - R - .15
    prof = [(10, z), (3, z - .2), (-5, z + .5), (-12.5, z + .2)]
    for (y0, z0), (y1, z1), v0, v1 in zip(prof[:-1], prof[1:], (0, 3.3, 7.0), (3.3, 7.0, 10.5)):
        q = [(23, y0, z0, 0, v0), (23, y1, z1, 0, v1), (-7, y1, z1, 16, v1), (-7, y0, z0, 16, v0)]
        m.quad(q, 't', dir='north', ao=False)
        m.quad([(a, b, e + .12, u, w) for a, b, e, u, w in q[::-1]], 't', dir='south', ao=False)
    tube(m, 'x', -8.5, 24.5, .9, .9, 't', (6, 14, 16, 16), (8, -12.6, z + .2), 6)
    for x in (-3, 19):                                                # 吊る金具と綱
        m.box((x - .6, 15, 7.4), (x + .6, 16, 8.6), 't', uv={f: (6, 14, 7, 15) for f in ('north', 'south', 'east', 'west', 'up', 'down')})
    return m


def nuki(m, rgb_, a, x0, y1, px, z0, z1, tex, su=0, sv=0):
    """絵を板から切り抜いた看板。a=形(H,W の真偽)、左上(外から見て)が x0,y1、1画素 px。絵は 128 の画布の (su,sv) に置いてある。北を向く"""
    H, W = a.shape
    k = 16 / 128
    X = lambda i: x0 - i * px
    Yy = lambda j: y1 - j * px
    def run(line):                                                    # 続いた画素を1枚に
        out, st = [], None
        for i, v_ in enumerate([*line, False]):
            if v_ and st is None:
                st = i
            elif not v_ and st is not None:
                out.append((st, i))
                st = None
        return out
    m.quad([(X(0), Yy(0), z0, su * k, sv * k), (X(0), Yy(H), z0, su * k, (sv + H) * k), (X(W), Yy(H), z0, (su + W) * k, (sv + H) * k), (X(W), Yy(0), z0, (su + W) * k, sv * k)], tex, dir='north', ao=False)
    m.quad([(X(W), Yy(0), z1, (su + W) * k, sv * k), (X(W), Yy(H), z1, (su + W) * k, (sv + H) * k), (X(0), Yy(H), z1, su * k, (sv + H) * k), (X(0), Yy(0), z1, su * k, sv * k)], tex, dir='south', ao=False)
    for j in range(H):
        up, dn = a[j] & ~(a[j - 1] if j else np.zeros(W, bool)), a[j] & ~(a[j + 1] if j < H - 1 else np.zeros(W, bool))
        for s_, e in run(up):
            m.quad([(X(e), Yy(j), z0, (su + e) * k, (sv + j) * k), (X(e), Yy(j), z1, (su + e) * k, (sv + j + 1) * k), (X(s_), Yy(j), z1, (su + s_) * k, (sv + j + 1) * k), (X(s_), Yy(j), z0, (su + s_) * k, (sv + j) * k)][::-1], tex, normals=[(0, 1, 0)] * 4, dir='up', ao=False)
        for s_, e in run(dn):
            m.quad([(X(e), Yy(j + 1), z1, (su + e) * k, (sv + j) * k), (X(e), Yy(j + 1), z0, (su + e) * k, (sv + j + 1) * k), (X(s_), Yy(j + 1), z0, (su + s_) * k, (sv + j + 1) * k), (X(s_), Yy(j + 1), z1, (su + s_) * k, (sv + j) * k)][::-1], tex, normals=[(0, -1, 0)] * 4, dir='down', ao=False)
    for i in range(W):
        lf, rt = a[:, i] & ~(a[:, i - 1] if i else np.zeros(H, bool)), a[:, i] & ~(a[:, i + 1] if i < W - 1 else np.zeros(H, bool))
        for s_, e in run(lf):
            m.quad([(X(i), Yy(s_), z1, (su + i) * k, (sv + s_) * k), (X(i), Yy(e), z1, (su + i) * k, (sv + e) * k), (X(i), Yy(e), z0, (su + i + 1) * k, (sv + e) * k), (X(i), Yy(s_), z0, (su + i + 1) * k, (sv + s_) * k)], tex, normals=[(1, 0, 0)] * 4, dir='east', ao=False)
        for s_, e in run(rt):
            m.quad([(X(i + 1), Yy(s_), z0, (su + i) * k, (sv + s_) * k), (X(i + 1), Yy(e), z0, (su + i) * k, (sv + e) * k), (X(i + 1), Yy(e), z1, (su + i + 1) * k, (sv + e) * k), (X(i + 1), Yy(s_), z1, (su + i + 1) * k, (sv + s_) * k)], tex, normals=[(-1, 0, 0)] * 4, dir='west', ao=False)


def ground(id, seed):
    """下の帯(y>=112)に 金 0..31 / 黒塗り 32..63 / 縄 64..95 / 朱 96..127 を置いた画布"""
    t = canvas('kogecha', .4, seed)
    h = t.Y >= 112
    for i, (r, k) in enumerate((('kin', .60), ('k_sumi', .30), ('kuchiba', .58), ('enshu', .52))):
        q = h & (t.X >= i * 32) & (t.X < i * 32 + 32)
        t.fill(r, q, k)
        t.tone[q] += (t.noise(5, 3, 8 + i) * .08)[q]
        if r == 'kuchiba':
            t.tone[q & ((t.X + t.Y) % 4 < 2)] -= .16
    t.keep[:] = True
    return t, Mesh({'t': P + 'oo_' + id, 'particle': T + 'kogecha'})


KIN, KURO, NAWA, SHU = (0, 14, 4, 16), (4, 14, 8, 16), (8, 14, 12, 16), (12, 14, 16, 16)


def cut(t, a, shade):
    """形の外を透かし、縁に陰を付ける"""
    H, W = a.shape
    f = np.zeros((128, 128), bool)
    f[:H, :W] = a
    t.a[(t.Y < H) & (t.X < W) & ~f] = 0
    return f


def tsuri(m, xs, y0, y1, z, uv=NAWA):
    for x in xs:
        tube(m, 'y', y0, y1, .45, .45, 't', uv, (x, 0, z), 5)


def grow(m, k, o):
    """できた形を o を中心に k 倍"""
    o = np.array(o, float)
    return m._map(lambda p: o + (p - o) * k, lambda n: n, False, {})


def oo_buki():
    """大太刀の看板。反りのある刃に刃文、金の鍔、朱の柄糸。黒い腕木に縄で吊る"""
    t, m = ground('buki', 902)
    W, H = 92, 30
    x, y = np.meshgrid(np.arange(W) + .5, np.arange(H) + .5)
    c = 14 + ((x - 46) / 46) ** 2 * 5.5 - 1.5                          # 反り(中が低い)
    d = y - c
    ha = (x > 2) & (x < 64) & (d > -4.2) & (d < 4.2) & (d > -4.2 + np.maximum(0, 12 - x) * .62)
    tsuba = (abs(x - 66) < 2) & (abs(d) < 8.5)
    habaki = (x >= 61) & (x < 65) & (abs(d) < 4.4)
    tsuka = (x >= 67) & (x < 90) & (abs(d) < 3.4)
    kashira = (x >= 87) & (x < 91) & (abs(d) < 4.2)
    a = ha | tsuba | habaki | tsuka | kashira
    f = cut(t, a, 0)
    g = lambda q: np.pad(q, ((0, 128 - H), (0, 128 - W)))
    dd, xx = np.pad(d, ((0, 128 - H), (0, 128 - W))), t.X
    t.fill('kurogane', g(ha), .60)
    t.tone[g(ha & (d < -1.4))] = .42
    wave = 1.0 + .9 * np.sin(xx * .55) + .5 * np.sin(xx * 1.21)
    hm = g(ha) & (dd > wave)
    t.fill('ainezu', hm, .60)
    t.tone[g(ha) & (abs(dd - wave) < .7)] = .86
    t.fill('kin', g(tsuba | habaki | kashira), .62)
    t.tone[g(tsuba) & (np.mod(t.Y, 5) < 1)] -= .2
    t.fill('enshu', g(tsuka), .50)
    hi = g(tsuka) & (abs((xx % 6) - 3 - abs(dd) * .8) < .9)
    t.fill('kinari', hi, .66)
    t.edges(g(a), .10, -.18)
    t.save(P + 'oo_buki')
    nuki(m, None, a, 31.2, 15.4, .505, 6.6, 9.0, 't')
    tsuri(m, (-7, 18), 4, 16, 6.2)
    for q in (-7, 18):
        tube(m, 'x', q - .8, q + .8, 2.9, 2.9, 't', NAWA, (8, 7.6 if q < 0 else 7.0, 7.8), 8)
    m.box((-14, 14.4, 6.8), (30, 16, 8.4), 't', uv={k: KURO for k in ('north', 'south', 'up', 'down', 'east', 'west')})
    return grow(m, 1.72, (8, 3, 8))


def oo_dougu():
    """鉤縄の看板。輪に束ねた太縄と、三つ爪の鉤"""
    t, m = ground('dougu', 903)
    t.save(P + 'oo_dougu')
    n = 20
    for ring_, (R, zz) in enumerate(((8.6, 7.0), (8.0, 9.2), (9.2, 8.1))):          # 束ねた縄
        for i in range(n):
            a0, a1 = np.pi * 2 * i / n, np.pi * 2 * (i + 1) / n
            for s_ in range(6):
                b0, b1 = np.pi * 2 * s_ / 6, np.pi * 2 * (s_ + 1) / 6
                pt = lambda a_, b_: (13 + (R + 1.5 * np.cos(b_)) * np.cos(a_), 4.5 + (R + 1.5 * np.cos(b_)) * np.sin(a_), zz + 1.5 * np.sin(b_))
                q = [(*pt(a0, b0), 8, 14), (*pt(a0, b1), 8, 15), (*pt(a1, b1), 10, 15), (*pt(a1, b0), 10, 14)]
                N = [(np.cos(b_) * np.cos(a_), np.cos(b_) * np.sin(a_), np.sin(b_)) for a_, b_ in ((a0, b0), (a0, b1), (a1, b1), (a1, b0))]
                g = np.array([k[:3] for k in q])
                if np.dot(np.cross(g[1] - g[0], g[2] - g[0]), N[0]) < 0:
                    q, N = q[::-1], N[::-1]
                m.quad(q, 't', normals=N, dir='north' if N[0][2] < 0 else 'south', ao=False)
    m.box((11, 11.4, 5.0), (15, 14.8, 11.0), 't', uv={k: SHU for k in ('north', 'south', 'up', 'down', 'east', 'west')})
    # 鉤: 軸と三つ爪(左へ)
    tube(m, 'x', 6, -8, 1.3, 1.1, 't', KURO, (8, 7.5, 8), 8)
    tube(m, 'x', 7.2, 5.6, 2.2, 2.2, 't', KIN, (8, 7.5, 8), 8)
    disc(m, 'x', 7.2, 2.2, 't', KIN, 1, (8, 7.5, 8), 8)
    for t_ in (np.pi / 2, np.pi * 7 / 6, np.pi * 11 / 6):
        path = [(-8, 0), (-12, 2.2), (-13.2, 5.0), (-11, 7.4), (-7.4, 8.2)]
        for (xa, ra), (xb, rb), wa, wb in zip(path[:-1], path[1:], (1.2, 1.1, .95, .7), (1.1, .95, .7, .12)):
            for s_ in range(4):
                b0, b1 = np.pi / 2 * s_ + .78, np.pi / 2 * (s_ + 1) + .78
                def pt(x_, r_, w_, b_):
                    return (x_, 7.5 + (r_ + w_ * np.cos(b_)) * np.sin(t_) + w_ * np.sin(b_) * np.cos(t_), 8 + (r_ + w_ * np.cos(b_)) * np.cos(t_) - w_ * np.sin(b_) * np.sin(t_))
                q = [(*pt(xa, ra, wa, b0), 4, 14), (*pt(xa, ra, wa, b1), 4, 15), (*pt(xb, rb, wb, b1), 6, 15), (*pt(xb, rb, wb, b0), 6, 14)]
                mid = np.mean([k[:3] for k in q], 0)
                ax_ = np.array([(xa + xb) / 2, 7.5 + (ra + rb) / 2 * np.sin(t_), 8 + (ra + rb) / 2 * np.cos(t_)])
                g = np.array([k[:3] for k in q])
                nn = np.cross(g[1] - g[0], g[2] - g[0])
                m.quad(q[::-1] if np.dot(nn, mid - ax_) < 0 else q, 't', dir='north' if (mid - ax_)[2] < 0 else 'south', ao=False)
    tsuri(m, (-4, 13), 8, 16, 8)
    m.box((-14, 14.6, 7.2), (30, 16, 8.8), 't', uv={k: KURO for k in ('north', 'south', 'up', 'down', 'east', 'west')})
    return m


def oo_yorozu():
    """福瓢の看板。人の背ほどある瓢箪に『万』の一字、朱の房紐"""
    t, m = ground('yorozu', 904)
    b = t.Y < 112
    t.fill('kuchiba', b, .60)
    t.tone[b] += (t.noise(14, 40, 3) * .05 + t.noise(4, 9, 4) * .03)[b]
    g = np.zeros((128, 128))
    im = Image.new('L', (256, 256))
    ImageDraw.Draw(im).text((128, 128), '万', font=ImageFont.truetype(FONT, 190), fill=255, anchor='mm')
    g[52:100, 40:88] = np.asarray(im.resize((48, 48), Image.BOX), float) / 255
    c = b & (np.hypot(t.X - 63.5, (t.Y - 75.5) * 1.06) < 27)
    t.fill('enshu', c, .55)
    t.tone[c] += (t.noise(9, 9, 6) * .05)[c]
    t.fill('kinari', g > .42, .74)
    t.save(P + 'oo_yorozu')
    prof = [(-10, .2), (-9.6, 4.5), (-7, 8.0), (-2.5, 9.6), (2, 8.6), (5, 6.0), (6.6, 4.3), (8.4, 4.6), (11, 5.7), (13.4, 4.9), (15.4, 2.6), (16.6, 1.5), (18.4, 1.2)]
    H = lambda y: (18.4 - y) / 28.4 * 14
    for (y0, r0), (y1, r1) in zip(prof[:-1], prof[1:]):
        for n in range(14):
            t0, t1 = np.pi * 2 * n / 14, np.pi * 2 * (n + 1) / 14
            # 字が北(正面)へ来るように周りへ一巻き
            u = lambda a_: 16 * (a_ / (np.pi * 2))
            pt = lambda y, r, a_: (8 + r * np.sin(a_), y, 8 + r * np.cos(a_), u(a_), H(y))
            q = [pt(y1, r1, t0), pt(y0, r0, t0), pt(y0, r0, t1), pt(y1, r1, t1)]
            k = (r0 - r1) / (y1 - y0)
            m.quad(q, 't', normals=[(np.sin(a_), k, np.cos(a_)) for a_ in (t0, t0, t1, t1)], dir='north' if np.cos((t0 + t1) / 2) < 0 else 'south', ao=False)
    tube(m, 'y', 5.6, 7.6, 5.4, 5.4, 't', SHU, (8, 0, 8), 14)
    disc(m, 'y', 7.6, 5.4, 't', SHU, 1, (8, 0, 8), 14)
    disc(m, 'y', 5.6, 5.4, 't', SHU, -1, (8, 0, 8), 14)
    tube(m, 'y', 18.2, 20.4, 1.7, 1.5, 't', KURO, (8, 0, 8), 8)
    disc(m, 'y', 20.4, 1.5, 't', KURO, 1, (8, 0, 8), 8)
    for sx in (-1, 1):                                                # 房
        tube(m, 'y', -3, 6, .5, .4, 't', SHU, (8 + sx * 3.2 * 2.6, 0, 3.4), 5)
        tube(m, 'y', -8, -3, 1.7, .8, 't', SHU, (8 + sx * 3.2 * 2.6, 0, 3.4), 7)
        tube(m, 'x', 8 + sx * 2, 8 + sx * 8.6, .5, .5, 't', SHU, (0, 6.3, 3.3), 5)
    m.box((-14, 15.4, 7.2), (30, 17, 8.8), 't', uv={k: KURO for k in ('north', 'south', 'up', 'down', 'east', 'west')})
    return m


def oo_kusuri():
    """薬研の看板。石の舟と、両手で押す大きな輪"""
    t, m = ground('kusuri', 905)
    b = t.Y < 112
    t.fill('ishi' if False else 'ainezu', b, .55)
    t.tone[b] += (t.noise(9, 9, 3) * .07 + t.noise(3, 3, 4) * .04)[b]
    x, y = t.X - 31.5, t.Y - 31.5
    r = np.hypot(x, y)
    c = (t.X < 64) & (t.Y < 64)
    t.fill('kurogane', c, .55)
    t.tone[c & (r > 27)] = .74
    t.tone[c & (abs(r - 22) < 1)] = .34
    k = np.zeros((128, 128))
    k[12:52, 12:52] = mon('kusuri', 40)
    t.fill('kin', c & (k > .5), .66)
    t.save(P + 'oo_kusuri')
    c0 = (8, 9.5, 8)
    tube(m, 'z', 6.6, 9.4, 8.2, 8.2, 't', KURO, c0, 18)
    disc(m, 'z', 6.6, 8.2, 't', (0, 0, 8, 8), -1, c0, 18)
    disc(m, 'z', 9.4, 8.2, 't', (0, 0, 8, 8), 1, c0, 18)
    tube(m, 'z', 0, 16, 1.2, 1.2, 't', (4, 14, 8, 16), c0, 8)
    for a_, o in ((0, -1), (16, 1)):
        tube(m, 'z', a_, a_ - o * 3.4, 1.9, 1.9, 't', SHU, c0, 8)
        disc(m, 'z', a_, 1.9, 't', SHU, o, c0, 8)
    st = [0, 8, 16, 14]
    n = 12                                                            # 舟: 弓なりの底
    for i in range(n):
        x0, x1 = -13 + 42 * i / n, -13 + 42 * (i + 1) / n
        f = lambda q: 1.5 + ((q - 8) / 21) ** 2 * 8.5
        g = lambda q: -6.5 + ((q - 8) / 21) ** 2 * 10
        for s_, z in ((-1, 3.0), (1, 13.0)):
            q = [(x1, f(x1), z, 16 * (i + 1) / n, 8), (x1, g(x1), z - s_ * 1.8, 16 * (i + 1) / n, 12), (x0, g(x0), z - s_ * 1.8, 16 * i / n, 12), (x0, f(x0), z, 16 * i / n, 8)]
            m.quad(q if s_ < 0 else q[::-1], 't', dir='north' if s_ < 0 else 'south', ao=False)
        m.quad([(x0, f(x0), 3, 0, 8), (x0, f(x0) - 1, 5, 0, 9), (x1, f(x1) - 1, 5, 2, 9), (x1, f(x1), 3, 2, 8)], 't', normals=[(0, 1, 0)] * 4, dir='up', ao=False)
        m.quad([(x0, f(x0) - 1, 11, 0, 8), (x0, f(x0), 13, 0, 9), (x1, f(x1), 13, 2, 9), (x1, f(x1) - 1, 11, 2, 8)], 't', normals=[(0, 1, 0)] * 4, dir='up', ao=False)
        m.quad([(x0, f(x0) - 1, 5, 0, 10), (x0, f(x0) - 4, 8, 0, 11), (x1, f(x1) - 4, 8, 2, 11), (x1, f(x1) - 1, 5, 2, 10)], 't', dir='up', ao=False)
        m.quad([(x0, f(x0) - 4, 8, 0, 10), (x0, f(x0) - 1, 11, 0, 11), (x1, f(x1) - 1, 11, 2, 11), (x1, f(x1) - 4, 8, 2, 10)], 't', dir='up', ao=False)
        m.quad([(x0, g(x0), 11.2, 0, 10), (x0, g(x0), 4.8, 0, 11), (x1, g(x1), 4.8, 2, 11), (x1, g(x1), 11.2, 2, 10)], 't', dir='down', ao=False)
    return m


def oo_chaya():
    """三色団子の看板。桃・白・草の三玉を竹串に刺し、焼き目を付ける"""
    t, m = ground('chaya', 906)
    for i, (r, k) in enumerate((('enshu', .80), ('shikkui', .72), ('matsuba', .66))):
        c = (t.Y >= i * 36) & (t.Y < i * 36 + 36)
        t.fill(r, c, k)
        if i == 0:
            t.raw[c], t.rawm[c] = rgb(0xEE9FAE)[None] / 255 * (1 + t.noise(9, 9, 3) * .05)[c][:, None], True
        if i == 2:
            t.raw[c], t.rawm[c] = rgb(0x9DB45A)[None] / 255 * (1 + t.noise(5, 5, 3) * .10)[c][:, None], True
        t.tone[c] += (t.noise(9, 9, 5 + i) * .03)[c]
        y = c & (abs(t.X - 64 - t.noise(20, 20, 9) * 6) < 9) & (abs(t.Y - i * 36 - 18) < 13)
        t.fill('kuchiba', y, .46)
        t.tone[y] += (t.noise(5, 5, 11) * .12)[y]
    t.save(P + 'oo_chaya')
    for i, cx in enumerate((-4.5, 7, 18.5)):
        R, n = 6.3, 7
        for j in range(n):
            f0, f1 = np.pi * j / n, np.pi * (j + 1) / n
            xs = [cx - R * np.cos(f) * .96 for f in (f0, f1)]
            rs = [max(.02, R * np.sin(f)) for f in (f0, f1)]
            for s_ in range(14):
                a0, a1 = np.pi * 2 * s_ / 14, np.pi * 2 * (s_ + 1) / 14
                pt = lambda x_, r_, a_, f: (x_, 7 + r_ * np.cos(a_), 8 - r_ * np.sin(a_), 16 * (a_ / (2 * np.pi)) if False else (4 + 8 * f / np.pi), (i * 36 + 36 * (.5 + .5 * np.cos(a_))) / 8)
                q = [pt(xs[0], rs[0], a0, f0), pt(xs[0], rs[0], a1, f0), pt(xs[1], rs[1], a1, f1), pt(xs[1], rs[1], a0, f1)]
                N = [(-np.cos(f), np.sin(f) * np.cos(a_), -np.sin(f) * np.sin(a_)) for a_, f in ((a0, f0), (a1, f0), (a1, f1), (a0, f1))]
                g = np.array([k[:3] for k in q])
                nn = np.cross(g[1] - g[0], g[2] - g[0]) + np.cross(g[2] - g[0], g[3] - g[0])
                if np.dot(nn, N[0]) + np.dot(nn, N[2]) < 0:
                    q, N = q[::-1], N[::-1]
                m.quad(q, 't', normals=N, dir='north' if N[1][2] < 0 else 'south', ao=False)
    tube(m, 'x', -15, 31, .9, .9, 't', NAWA, (8, 7, 8), 6)
    tsuri(m, (-10.5, 26.5), 7.4, 16, 8, SHU)
    m.box((-14, 14.6, 7.2), (30, 16, 8.8), 't', uv={k: KURO for k in ('north', 'south', 'up', 'down', 'east', 'west')})
    return m


def oo_gofuku():
    """衣の看板。衣桁に広げた大袖に、流水と菊"""
    t, m = ground('gofuku', 907)
    W, H = 88, 58
    x, y = np.meshgrid(np.arange(W) + .5, np.arange(H) + .5)
    u = abs(x - 44)
    mi = (u < 17 + y * .06) & (y > 3)
    sode = (u >= 15) & (u < 42) & (y > 4) & (y < 30)
    a = (mi | sode) & ~((u < 4 - y * .28) & (y < 12))
    cut(t, a, 0)
    g = lambda q: np.pad(q, ((0, 128 - H), (0, 128 - W)))
    A = g(a)
    f = 1 + t.noise(30, 14, 2) * .05 + ((t.X + t.Y) % 2) * .03 - g(abs(u - 17) < 1.0) * .22 - g(abs(u) < .8) * .15
    im = rgb(0xB23A52)[None, None] / 255 * f[..., None]
    X, Y_ = t.X, t.Y
    for k in range(-3, 14):                                           # 流水
        w = abs((Y_ - 6 - k * 5) - 2.2 * np.sin(X * .19 + k * 1.1)) < .55
        w &= (Y_ > 26 + 6 * np.sin(X * .08)) & (np.sin(X * .11 + k * 2) > -.35)
        im[w] = rgb(0xF0DCC0) / 255
    for cx, cy, R in ((16, 16, 6), (70, 21, 6.6), (34, 40, 7.4), (56, 52, 6), (58, 14, 4)):      # 菊
        d, an = np.hypot(X - cx, Y_ - cy), np.arctan2(Y_ - cy, X - cx)
        p_ = (d < R * (.82 + .18 * abs(np.cos(an * 6)))) & (d > R * .28)
        im[p_] = (rgb(0xF6E7C8) / 255 * (1 - .16 * (abs(np.cos(an * 6)) < .35)[p_][:, None]))
        im[d <= R * .28] = rgb(0xD9A03A) / 255
    ob = g((u < 18) & (y > 25) & (y < 33))
    im[ob] = rgb(0x2B3558) / 255 * f[ob][:, None]
    eri = g((abs(u - 4.6 + y * .28) < 1.7) & (y < 18))
    im[eri] = rgb(0xF2EAD8) / 255
    t.raw[A], t.rawm[A] = im[A].clip(0, 1), True
    t.save(P + 'oo_gofuku')
    nuki(m, None, a, 30, 15.6, .5, 7.0, 9.0, 't')
    tube(m, 'x', -15, 31, .8, .8, 't', KURO, (8, 13, 8), 6)
    for a_ in (-15, 31):
        tube(m, 'x', a_, a_ + (1.4 if a_ > 0 else -1.0), 1.3, 1.3, 't', KIN, (8, 13, 8), 6)
    return m


OO = {'makimono': ('巻物屋の大看板', 'Great Sign of the Scroll Shop', oo_makimono), 'buki': ('武器屋の大看板', 'Great Sign of the Weapon Shop', oo_buki), 'dougu': ('道具屋の大看板', 'Great Sign of the Tool Shop', oo_dougu),
      'yorozu': ('よろず屋の大看板', 'Great Sign of the General Store', oo_yorozu), 'kusuri': ('薬屋の大看板', 'Great Sign of the Apothecary', oo_kusuri), 'chaya': ('団子屋の大看板', 'Great Sign of the Dango Shop', oo_chaya),
      'gofuku': ('装束屋の大看板', 'Great Sign of the Clothier', oo_gofuku)}


def build(o):
    from blocks.tategu import P as TP
    cl = dict(tool=None, sound='cloth', hardness=.3, open=True, no_collision=True, fire=[30, 60], fuel=100)
    for n, (ja, en, c, mat, mp) in NOREN.items():
        id = 'noren_' + n
        noren_tex(n, c).save(P + id)
        o.block(id, f'暖簾（{ja}）', f'Noren ({en})', 'noren', map=mp, use=f'{ja}の入口に掛ける。商いの印を染め抜いた布', mates='koushido kanban_*', states='facing waterlogged', boxes=[[0, 3, 7, 16, 15.5, 9]], itags=['ninkai:noren'], **cl)
        o.model(P + id, TP + 'noren', {'t': P + id, 'particle': P + id})
        o.variants(id, {f'facing={f}': v(P + id, y + 180) for f, y in Y.items()})
        o.item(id, P + id, {'gui': {'rotation': [0, 0, 0], 'translation': [0, -1, 0], 'scale': [.95, .95, .95]}})
        o.shapeless(id, 1, ['ninkai:noren_muji', mat])
    for id, (ja, en, tx, w, k, mat) in KANBAN.items():
        t = f'{P}kanban_{id}'
        kanban_tex(tx, w, k).save(t)
        o.block('kanban_' + id, ja, en, 'facing', tool='axe', sound='wood', hardness=1, map='wood', open=True, no_collision=True, boxes=[[6.5, 0, 0, 9.5, 15, 16]], use='壁から突き出す看板。両面に字', states='facing(突き出す向き) waterlogged')
        b = kanban(id)
        b.textures['t'] = t
        o.put(_path(t), b.json(), True)
        o.variants('kanban_' + id, {f'facing={f}': v(t, y) for f, y in Y.items()})
        o.item('kanban_' + id, t, {'gui': {'rotation': [0, 90, 0], 'translation': [0, 2.5, 0], 'scale': [.5, .5, .5]}, 'fixed': {'rotation': [0, 90, 0], 'translation': [0, 2, 0], 'scale': [.5, .5, .5]},
                                   'ground': {'translation': [0, 3, 0], 'scale': [.25, .25, .25]}})
        o.shaped('kanban_' + id, 1, ['SSS', 'NMN', 'PPP'], S='minecraft:stick', N='minecraft:iron_nugget', M=mat, P='#minecraft:planks')
    for id, (ja, en, fn) in OO.items():
        n = 'oo_kanban_' + id
        o.block(n, ja, en, 'facing', tool='axe', sound='wood', hardness=1.5, map='wood', open=True, no_collision=True, boxes=[[0, 2, 2, 16, 16, 14]], use='軒の上に掲げる大看板。左右へ1マスずつ張り出す', mates='noren_' + id, states='facing(正面) waterlogged')
        o.put(_path(P + n), fn().json(), True)
        o.variants(n, {f'facing={f}': v(P + n, y) for f, y in Y.items()})
        o.item(n, P + n, {'gui': {'rotation': [15, 200, 0], 'translation': [0, 0, 0], 'scale': [.32, .32, .32]}, 'fixed': {'scale': [.33, .33, .33]}, 'ground': {'translation': [0, 3, 0], 'scale': [.2, .2, .2]},
                              'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2, 0], 'scale': [.2, .2, .2]}, 'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [.2, .2, .2]}})
        o.shaped(n, 1, ['CPC', 'PKP', 'CPC'], C='minecraft:chain', P='#minecraft:planks', K='noren_' + id)
    koguchi_tex().save(P + 'koguchi')
    side_tex().save(P + 'makiura')
    atlas_tex().save(P + 'komono')
    for id, ja, en, fn, mat, use in TANA:
        o.block(id, ja, en, 'facing', tool='axe', sound='wood', hardness=1.5, map='brown', open=True, boxes=[[0, 0, 3.4, 16, 16, 16]], fire=[20, 30], fuel=300, use=use, mates='kanban_' + id.split('_')[0], states='facing waterlogged（絵は場所で変わる）')
        for i in range(3):
            o.put(_path(f'{P}{id}_{i}'), fn(i).json(), True)
        o.variants(id, {f'facing={f}': [v(f'{P}{id}_{i}', y) for i in range(3)] for f, y in Y.items()})
        o.item(id, f'{P}{id}_0')
        o.shaped(id, 2, ['PPP', 'WWW', 'PPP'], P='#minecraft:planks', W=mat)


TANA = [('makimono_dana', '巻物棚', 'Shelf of Scrolls', makimono_dana, 'ninkai:washi', '巻物屋の壁いっぱいに並べる。書庫にも'),
        ('buki_dana', '刀架の棚', 'Weapon Rack', buki_dana, 'minecraft:iron_ingot', '武器屋・道場の壁に並べる'),
        ('dougu_dana', '小引出し箪笥', 'Chest of Small Drawers', dougu_dana, 'minecraft:chest', '道具屋の壁に並べる'),
        ('yorozu_dana', '荒物の棚', 'Shelf of Household Goods', yorozu_dana, 'minecraft:flower_pot', 'よろず屋・台所の壁に並べる'),
        ('kusuri_dana', '百味箪笥', 'Apothecary Cabinet', kusuri_dana, 'minecraft:glass_bottle', '薬屋の壁に並べる')]

