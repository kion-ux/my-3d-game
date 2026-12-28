"""灯り。提灯（六色・里の紋・大中小）、行灯、露地行灯、釣灯籠、燭台、手燭、篝火、辻行灯、石灯籠三種。

灯の入った紙は「中の炎に照らされた色」を絵に描き、glow で夜も沈まないようにする。炎と紙は数コマの絵で静かに揺れる。
"""
import functools
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from art.form import *  # noqa: F403
from art.gen import Y as TURN
from art.gen import v
from art.mat import *  # noqa: F403
from art.model import _path
from art.pack import ROOT
from art.tex import Tex, film, save, smooth
from art.wagara import wagara
from blocks.kabe import zai

P = 'ninkai:block/akari/'
FUDE = os.path.join(ROOT, 'src/main/resources/assets/ninkai/font/fude.ttf')
BR = (1., .93, 1.02, .90, .98, .95)                    # 灯の揺れ（明るさ）
IRO = {  # 色: (名, 英名, 紙の階調, 灯の色 暗→芯, 染料, 地図, 柄)
    'aka': ('赤', 'Red', 'enshu', (0x7E1512, 0xC93A20, 0xF07A38, 0xFFC878), 'red', 'red', '祭'),
    'shiro': ('白', 'White', 'kami', (0xB87440, 0xE8AE68, 0xFAD79A, 0xFFF2CE), 'white', 'snow', '灯'),
    'ki': ('黄', 'Yellow', 'kuchiba', (0x94480F, 0xD8851F, 0xF7B741, 0xFFE59A), 'yellow', 'yellow', '福'),
    'ao': ('青', 'Blue', 'kon', (0x101A40, 0x224588, 0x4A7DB4, 0xB4CCC4), 'blue', 'blue', '湯'),
    'midori': ('緑', 'Green', 'matsuba', (0x12301F, 0x2F6B34, 0x72A040, 0xDCD87C), 'green', 'green', '茶'),
    'murasaki': ('紫', 'Purple', 'murasaki', (0x2C1240, 0x6A3080, 0xAC5E98, 0xF0BCA6), 'purple', 'purple', '宿'),
}
SATO = {  # 里: (名, 英名, 紙, 紋の色, 帯の色, 帯の柄)
    'homura': ('焔ノ里', 'Homura', 'aka', 'k_sumi', 'k_sumi', 'uroko'), 'hayate': ('颯ノ里', 'Hayate', 'shiro', 'matsuba', 'matsuba', 'seigaiha'),
    'ikazuchi': ('霆ノ里', 'Ikazuchi', 'shiro', 'kon', 'kon', 'uroko'), 'iwao': ('巌ノ里', 'Iwao', 'ki', 'kogecha', 'kogecha', 'kikkou'), 'mio': ('澪ノ里', 'Mio', 'ao', 'shikkui', 'shikkui', 'seigaiha'),
    'kokujou': ('黒縄衆', 'Black Rope', 'shiro', 'enshu', 'k_sumi', 'uroko'),                    # 敵の陣。紋は里章でなく縄の輪
}
KARA = (0x241C16, 0x5E4A30, 0xA88C56)                 # 唐金(からかね)の地
KO, CHU, DAI = 'ko', '', 'dai'
ROWS = {KO: 20, CHU: 45, DAI: 48}                     # 胴に使う絵の行数
FORM = {  # 大きさ: (絵の幅, 絵の高さ, 胴の高さpx, 胴の最大半径, 口の半径, ひごの間隔)
    KO: (64, 32, 5.0, 2.5, 1.35, 4), CHU: (128, 48, 10.2, 4.7, 2.9, 5), DAI: (192, 48, 11.0, 7.3, 4.6, 5),
}


# ---- 絵 --------------------------------------------------------------------------
def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255]) / 255


def glow_ramp(cols, g):
    """0..1 → 灯の色。段を付けて画素絵らしく"""
    c, g = np.stack([rgb(h) for h in cols]), np.clip(g, 0, 1) * (len(cols) - 1)
    i = np.clip(np.floor(g).astype(int), 0, len(cols) - 2)
    f = (g - i)[..., None]
    f = f * f * (3 - 2 * f)
    return c[i] * (1 - f) + c[i + 1] * f


@functools.lru_cache(None)
def crest_mask(name, n):
    """里の紋(tools/ui/icons.py と同じ線)を n×n の白黒に"""
    import sys
    sys.path.insert(0, os.path.join(ROOT, 'tools/ui'))
    import icons
    a = np.asarray(icons.crest(name), float)
    a = a if a.ndim == 2 else a[..., -1]
    im = Image.fromarray((a / max(a.max(), 1e-6) * 255).astype(np.uint8)).resize((n, n), Image.LANCZOS)
    return np.asarray(im) > 112


@functools.lru_cache(None)
def moji(ch, n):
    """筆文字 1 字を n×n の白黒に"""
    im = Image.new('L', (n * 8, n * 8))
    ImageDraw.Draw(im).text((n * 4, n * 4), ch, font=ImageFont.truetype(FUDE, int(n * 7.6)), fill=255, anchor='mm')
    return np.asarray(im.resize((n, n), Image.BOX), float) / 255 > .40


def stamp(m, k, cx, cy):
    """白黒 k を画布 m の (cx,cy) 中心に置く。左右はつながる"""
    h, w = m.shape
    n = k.shape[0]
    for y in range(n):
        for x in range(n):
            yy = int(cy - n / 2 + y)
            if k[y, x] and 0 <= yy < h:
                m[yy, int(cx - n / 2 + x) % w] = True
    return m


@functools.lru_cache(None)
def shirushi(name, n):
    """提灯に染める単純な印（自作の幾何）。tomoe 三つの勾玉 / janome 蛇の目 / uroko 三つ鱗 / nami 波 / sasa 笹 / shippou 七宝"""
    S = 6
    y, x = (np.mgrid[0:n * S, 0:n * S] + .5) / (n * S) * 2 - 1
    d, m = np.hypot(x, y), np.zeros((n * S, n * S), bool)
    for k in range(3):
        a = TAU * k / 3 + .4
        c, s_ = np.cos(a), np.sin(a)
        u, w = x * c + y * s_, -x * s_ + y * c
        if name == 'tomoe':
            m |= np.hypot(u - .36, w) < .34
            th = np.mod(np.arctan2(w, u), TAU)
            m |= (abs(d - .62) < .27 * (1 - th / 2.7)) & (th < 2.7)
        elif name == 'uroko':
            cx, cy = ((0, -.34), (-.46, .44), (.46, .44))[k]
            q = (y - cy) + .38
            m |= (q > 0) & (q < .74) & (abs(x - cx) < q * .60)
        elif name == 'sasa':
            a = (k - 1) * .62
            u, w = x * np.cos(a) + (y - .75) * np.sin(a), -x * np.sin(a) + (y - .75) * np.cos(a)
            t_ = np.clip(-w / 1.6, 0, 1)
            m |= (w < 0) & (w > -1.6) & (abs(u) < .30 * np.sin(np.pi * t_ ** .75) + .02) & ~((abs(u) < .035) & (t_ > .1) & (t_ < .8))
    if name == 'janome':
        m = (d < .95) & (d > .66) | (d < .36)
    elif name == 'shippou':
        c = [np.hypot(x - i, y - j) < .98 for i, j in ((.68, .68), (-.68, .68), (.68, -.68), (-.68, -.68))]
        m = (d < .97) & ~((sum(q.astype(int) for q in c) >= 2)) & (d < .80) | (d < .97) & (d > .84)
    elif name == 'nami':
        for i, (cx, cy) in enumerate(((-.62, .30), (.62, .30), (0, .72), (0, -.12))):
            q = np.hypot(x - cx, y - cy)
            m = np.where((q < .60) & (y < cy), (q > .45) | (q < .28), m)
    return m.reshape(n, S, n, S).mean((1, 3)) > .5


SHIRUSHI = {'aka': 'tomoe', 'shiro': 'janome', 'ki': 'uroko', 'ao': 'nami', 'midori': 'sasa', 'murasaki': 'shippou'}
INK = {  # 灯の入った時の墨と染めの色（暗→明）
    'k_sumi': (0x120808, 0x2A1210, 0x4A2216, 0x6E3420), 'kogecha': (0x1A0C08, 0x3A1C12, 0x5E3018, 0x864A22), 'kon': (0x10142A, 0x1E2A4E, 0x36486E, 0x5A6A80),
    'matsuba': (0x0E1E18, 0x22463A, 0x446A50, 0x7A8E62), 'shikkui': (0xB49C78, 0xEAD8AC, 0xFFF0CC, 0xFFFBEA), 'kinari': (0xB49C78, 0xEAD8AC, 0xFFF0CC, 0xFFFBEA),
    'enshu': (0x4A0C0A, 0x8E1C14, 0xB82E1C, 0xD84A28),
}


def chou_tex(size, iro, sato=None, lit=False, f=0):
    """提灯の胴。横いっぱいで一周、中央が正面。上下に帯、正面と背に紋・印・筆文字"""
    W, H, hp, R, r0, rib = FORM[size]
    n = ROWS[size]
    t = Tex(W, H, IRO[iro][2], seed=300 + W, tone=.60, wrap=True, steps=14)
    ink = np.zeros((H, W), bool)
    y = t.Y
    b = {KO: 3, CHU: 5, DAI: 6}[size]
    pale = iro in ('ao', 'murasaki', 'midori')
    inkr = bandr = 'kinari' if pale else 'k_sumi'
    motif = None
    if sato:
        inkr, bandr, motif = SATO[sato][3:]
        if sato == 'kokujou':
            from blocks.jin import nawa_no_wa
            k = nawa_no_wa({CHU: 25, DAI: 32}[size])
        else:
            k = crest_mask(sato, {CHU: 25, DAI: 32}[size])
    elif size == DAI:
        k = moji(IRO[iro][6], 32)
    else:
        k = shirushi(SHIRUSHI[iro], {CHU: 23, KO: 9}[size]) if size == CHU else None
    if k is not None:
        for cx in (W / 2, 0):
            stamp(ink, k, cx, n / 2)
        if size == DAI and not sato:
            for cx in (W / 4, W * 3 / 4):
                stamp(ink, shirushi(SHIRUSHI[iro], 17), cx, n / 2)
    band = (y < b) | ((y >= n - b) & (y < n))
    line = (y == b + 1) | (y == n - b - 2)
    if motif:                                                        # 帯に和柄を抜く
        q = wagara(motif, 32, 32, cell=16 if motif != 'uroko' else 8, line=1.) >= .5
        q = np.tile(q, (H // 32 + 1, W // 32 + 1))[:H, :W]
        e = {CHU: 6, DAI: 7}[size]
        band = (y < e) | ((y >= n - e) & (y < n))
        line = (y == e + 1) | (y == n - e - 2)
        band &= ~(np.roll(q, 1, 0) & (y > 0) & (y != n - 1) & (y != e - 1) & (y != n - e))
    if size == KO:
        line[:] = False
        band = (y < b) | (y >= n - b) & (y < n)
    v_ = (y + .5) / n
    rb = np.mod(y - 2, rib)
    if lit:                                                          # 中の灯: 少し下寄りに集まり、口へ向かって暗くなる
        a = (.0, .5, -.35, .3, -.2, .1)[f]
        g = 1.02 - 1.55 * abs(v_ - .56 - a * .02) ** 1.5
        g = g * BR[f] + t.noise(22, 18, 3) * .035
        g += np.where(rb < 1, -.15, np.where(rb < 2, -.04, np.where(rb < 3, .04, 0)))
        c = glow_ramp(IRO[iro][3], np.round(g * 20) / 20)
        c2 = glow_ramp(INK[inkr], g)
        c3 = glow_ramp(INK[bandr], g * .92)
        c[ink | line] = c2[ink | line]
        c[band] = c3[band]
        t.raw[:], t.rawm[:] = c, True
    else:
        t.tone += t.noise(28, 18, 1) * .05 - .16 * abs(v_ - .45) ** 1.4
        t.tone += np.where(rb < 1, -.14, np.where(rb < 2, -.04, np.where(rb < 3, .05, 0)))
        keep = t.tone.copy()
        for r, m in ((inkr, ink | line), (bandr, band)):
            t.fill(r, m)
            t.tone[m] = (keep[m] - .6) * .8 + (.26 if r == 'k_sumi' else .5)
    t.keep[:] = True
    return t


def chou_save(name, *a):
    chou_tex(*a).save(P + name)
    film([chou_tex(*a, lit=True, f=f) for f in range(6)], P + name + '_lit', 4 + len(name) % 3, False)


def honoo(w, h, frames, seed, big=False):
    """炎。芯は白に近い黄、外へ橙→赤。舌が上へちぎれて流れる"""
    r = np.random.default_rng(seed)
    out = []
    SS = 4
    Y, X = (np.mgrid[0:32 * SS, 0:32 * SS] + .5) / SS
    tongues = [(0, w, h, 0)] if not big else [(0, w * .62, h, 0), (-w * .26, w * .40, h * .66, 2.1), (w * .27, w * .42, h * .74, 4.0), (-w * .1, w * .3, h * .9, 1.2)]
    ph = r.uniform(0, 6.28, 8)
    for f in range(frames):
        q = TAU * f / frames
        d = np.zeros_like(X)
        for cx, ww, hh, o in tongues:
            hh = hh * (1 + (.10 if big else .06) * np.sin(q + o + ph[0]) + .05 * np.sin(2 * q + o * 2 + ph[1]))
            k = np.clip((32 - Y) / hh, 0, 1.2)                                    # 0=根元 1=先
            sway = (np.sin(q + o + k * 3.4 + ph[2]) * .9 + np.sin(2 * q + k * 6 + o + ph[3]) * .5) * k ** 1.4 * ww * (.20 if big else .10)
            wd = ww / 2 * np.clip(np.sin(np.pi * np.clip(k, 0, 1) ** .62) ** .8 * (1 - k * .25) + (.35 if big else .22) * (1 - k) ** 3, 0, 2)
            e = 1 - abs(X - 16 - cx - sway) / np.maximum(wd, 1e-3)
            e = np.where((k < 1.0) & (wd > .15), e, -1)
            e = np.minimum(e, 1) * (1.12 - k * .62)
            d = np.maximum(d, e)
        if big:                                                                    # ちぎれた火の舌
            for j in range(3):
                z = np.mod(f / frames + j / 3, 1)
                x0, y0, s = 16 + np.sin(ph[4 + j] + z * 5) * w * .26, 32 - h * (.62 + .44 * z), 2.1 * (1 - z)
                d = np.maximum(d, (1 - np.hypot((X - x0) / 1., (Y - y0) / 1.7) / max(s, .01)) * .6)
        d = d.reshape(32, SS, 32, SS).mean((1, 3))
        c, a = np.zeros((32, 32, 3)), d > .10
        for lo, col in ((.10, 0xB8300F), (.20, 0xE65A1A), (.34, 0xF98E2C), (.50, 0xFFC04E), (.68, 0xFFE490), (.84, 0xFFF8DC)):
            c[d > lo] = rgb(col)
        out.append(Image.fromarray((np.dstack([c, a]) * 255).astype(np.uint8)))
    return out


def ishi(name, moss_):
    """御影石。粒はむらのある斑として置き、雨だれと欠け。苔は上と北側に多い"""
    t = Tex(32, 32, 'mikage', seed=320, tone=.50, steps=14)
    n = t.noise(12, 10, 1)
    t.tone += n * .05 + t.noise(5, 4, 2) * .05
    g = t.noise(2.6, 2.2, 5)
    t.tone += np.where(g > .72, .09, np.where(g < -.74, -.11, 0))
    for _ in range(4):
        x, y = t.inner(5)
        walk(t, x, y, 5, -.13, None, .9, .08)
    t.tone -= np.clip(t.noise(5, 26, 8), 0, 1) * .07
    if moss_:
        q = t.noise(10, 9, 60) * .55 + t.noise(5, 4, 61) * .40 + t.noise(2.4, 2.2, 62) * .32
        for lo, tone in ((.18, .20), (.26, .34), (.44, .48), (.66, .62)):
            m = q > lo
            t.fill('koke2', m, tone)
        t.tone[q > .18] += (t.noise(3, 3, 63) * .10)[q > .18]
    t.save(P + name)


def lacquer():
    t = Tex(32, 32, 'k_sumi', seed=330, tone=.30, steps=14)
    t.tone += np.where(np.mod(t.Y, 8) == 1, .22, 0) + np.where(np.mod(t.Y, 8) == 2, .08, 0) + t.noise(30, 9, 1) * .05
    t.save(P + 'urushi')
    t = Tex(32, 32, 'kin', seed=331, tone=.55, steps=14)
    metal(t, 3, .15)
    t.save(P + 'kin')
    t = Tex(32, 32, 'kurogane', seed=332, tone=.46, steps=14)
    t.tone += t.noise(6, 5, 1) * .10 + t.noise(14, 14, 2) * .05            # 鍛えた鉄の槌目
    t.relief(np.round(t.noise(5, 5, 3) * 2) / 2, .07)
    m = t.noise(5, 4, 6) * .7 + t.noise(2.5, 2.5, 7) * .4 > .62
    t.fill((0x2A1612, 0x5A3424, 0x8A5A3C), m, .42)
    t.save(P + 'tetsu')
    t = Tex(32, 32, KARA, seed=333, tone=.42, steps=14)                    # 青銅: 緑青が溜まる
    t.tone += t.noise(12, 12, 1) * .07
    m = t.noise(8, 9, 4) * .7 + t.noise(3.4, 3, 5) * .55 > .16
    t.fill('k_rokushou', m)
    t.tone[m] = .46 + (t.noise(6, 6, 7) * .12)[m]
    t.edges(m, .05, -.07)
    t.save(P + 'seidou')
    t = Tex(32, 32, 'kinari', seed=334, tone=.62, steps=14)
    t.tone += .16 - t.Y / 32 * .20 + t.noise(6, 14, 1) * .05
    t.save(P + 'rou')
    t = Tex(32, 32, 'kuchiba', seed=335, tone=.44, steps=12)
    rope(t, 0, 32, 4, .15)
    t.tone += np.where(np.mod(t.Y, 4) < 1, -.08, 0)
    t.save(P + 'himo')
    for i in range(6):
        t = Tex(32, 32, 'yakisugi', seed=336, tone=.34, steps=14)           # 熾火: 割れ目が赤く息をする
        q = t.noise(8, 7, 1, 2)
        t.tone += q * .16
        e = np.abs(t.noise(9, 8, 4, 2))
        c = glow_ramp((0x3A0E08, 0xA82A10, 0xF2701E, 0xFFD070), np.clip(1.15 - e * 5.2, 0, 1) * BR[i])
        m = e < .17
        t.raw[m], t.rawm[m] = c[m], True
        t.keep[:] = True
        if i == 0:
            fr = []
        fr.append(t)
    film(fr, P + 'okibi', 6, False)


def andon_tex(lit=False, f=0):
    """64x64。左=すすきに月 右=笹。1px=4画素。高さは 40 画素ぶんを使う"""
    t = Tex(64, 64, 'kami', seed=340, tone=.60, wrap=False, steps=18)
    paper(t, .03, 30)
    ink = np.zeros((64, 64))
    r = np.random.default_rng(4)
    moon = np.hypot(t.X + .5 - 21, t.Y + .5 - 11) < 5.2
    for i in range(9):                                                       # すすき
        x0, x1, y1 = 4 + i * 2.7 + r.uniform(-1, 1), 3 + i * 3.1 + r.uniform(-4, 6), r.uniform(13, 27)
        for s in np.linspace(0, 1, 40):
            x, y = x0 + (x1 - x0) * s ** 1.8, 41 - (41 - y1) * s
            if x < 31:
                m = np.hypot(t.X + .5 - x, t.Y + .5 - y) < (.62 if s < .72 else 1.05 - abs(s - .86) * 3)
                ink[m] = np.maximum(ink[m], .55 if i % 2 else .85)
    for i, (x0, lean) in enumerate(((40, 5), (50, -4), (57, 3))):            # 笹
        for s in np.linspace(0, 1, 44):
            x, y = x0 + lean * s ** 1.5, 41 - 39 * s
            ink[(np.hypot(t.X + .5 - x, t.Y + .5 - y) < .75) & (t.X > 32)] = .7
            if int(s * 44) % 8 == 4:
                for g in (-1, 1):
                    a = .5 + r.uniform(-.2, .5)
                    q = t.seg(x, y, x + g * 6.5 * np.cos(a), y + 6.5 * np.sin(a))
                    along = np.hypot(t.X + .5 - x, t.Y + .5 - y) / 6.5
                    ink[(q < 1.25 * np.sin(np.clip(along, .05, 1) * 3.0)) & (t.X > 32)] = .5 + .35 * (i % 2)
    if lit:
        x = np.where(t.X >= 32, t.X - 32, t.X)
        g = 1.05 - .80 * np.hypot((x - 15.5) / 22, (t.Y - 24) / 26) ** 1.25
        g = np.round((g * BR[f] + t.noise(12, 12, 3) * .03) * 18) / 18
        c = glow_ramp((0xA85A28, 0xE6A054, 0xFBD592, 0xFFF3CF), g)
        c[moon] = c[moon] * .4 + rgb(0xFFFBE8) * .6
        c = c * (1 - ink[..., None] * .80) + rgb(0x2A1410) * ink[..., None] * .80
        t.raw[:], t.rawm[:] = c, True
    else:
        t.fill('kin', moon, .62)
        base = t.tone.copy()
        for lo in (.4, .6, .8):
            m = ink > lo
            t.fill('sumi', m, .60 - lo * .5)
    t.keep[:] = True
    return t


def hi_panel(lit=False, f=0, ch=None):
    """石灯籠・釣灯籠・辻行灯の内側の紙。32x32、中央が明るい"""
    n = 48 if ch else 32
    t = Tex(n, n, 'kami', seed=345, tone=.50, wrap=False, steps=16)
    paper(t, .03, 6)
    k = np.zeros((n, n), bool)
    if ch:
        stamp(k, moji(ch, 29), 24, 24)
    if lit:
        q = 32 / n
        g = 1.04 - .98 * np.hypot((t.X * q - 15.5) / 19, (t.Y * q - 18) / 20) ** 1.15
        c = glow_ramp((0x8A3A14, 0xD97C2C, 0xF7BB62, 0xFFEBB4), np.round((g * BR[f] + t.noise(8, 8, 2) * .03) * 16) / 16)
        c[k] = c[k] * .22 + rgb(0x200C08) * .78
        t.raw[:], t.rawm[:] = c, True
    else:
        t.fill('sumi', k, .24)
    t.keep[:] = True
    return t


def sukashi():
    """釣灯籠の透かし彫り 32x32。中央に雲、上下に連子。穴は抜き"""
    t = Tex(32, 32, KARA, seed=346, tone=.46, wrap=False, steps=14)
    t.tone += t.noise(10, 10, 1) * .06
    m = t.noise(7, 8, 4) * .7 + t.noise(3, 3, 5) * .5 > .1
    t.fill('k_rokushou', m)
    t.tone[m] = .48 + (t.noise(6, 6, 7) * .1)[m]
    x, y = t.X - 15.5, t.Y - 15.5
    hole = np.zeros_like(t.keep)
    hole |= (abs(y + 9.5) < 1.6) & (np.mod(t.X, 3) >= 1) & (abs(x) < 9)
    hole |= (abs(y - 9.5) < 1.6) & (np.mod(t.X, 3) >= 1) & (abs(x) < 9)
    cloud = np.zeros_like(hole)
    for cx, cy, r in ((-4.5, 1.5, 3.6), (0, -1.5, 4.4), (4.8, 1.2, 3.4)):
        cloud |= np.hypot(x - cx, y - cy) < r
    cloud &= y < 4.2
    curl_ = np.zeros_like(hole)
    for cx, cy, r in ((-4.5, 1.5, 1.9), (0, -1.0, 2.3), (4.8, 1.2, 1.7)):
        d = np.hypot(x - cx, y - cy)
        curl_ |= (abs(d - r) < .6) & ~((x - cx > 0) & (y - cy > 0))
    hole |= cloud & ~curl_
    t.a = np.where(hole, 0., 1.)
    t.edges(~hole, .10, -.10)
    t.keep[:] = True
    return t


# ---- 部品 ------------------------------------------------------------------------
TX = {'u': P + 'urushi', 'g': P + 'kin', 't': P + 'tetsu', 'b': P + 'seidou', 'h': P + 'himo', 'r': P + 'rou', 'f': P + 'honoo', 'w': P + 'ki', 'o': P + 'koguchi'}


def mesh(particle, **tx):
    return Mesh({**tx, 'particle': particle}, render='cutout')


def T(*k):
    return {a: TX[a] for a in k}


def glow(lit, n=15):
    return dict(glow=n) if lit else {}


def candle(m, c, r, h, lit, flame=5.5):
    """和蝋燭: 上が太い。芯と炎"""
    x, y, z = c
    lathe(m, [(0.01, y + h, 4), (r * 1.15, y + h, 5), (r * 1.2, y + h - .4, 6), (r * .82, y, 14)], 'r', 8, (x, z), sharp=40, **({'glow': 7} if lit else {}))
    obox(m, (x, y + h + .2, z), (.24, .5, .24), 't')
    if lit:
        cross(m, (x, y + h + .3, z), flame, flame, 'f', planes=2)
    return m


# ---- 提灯 ------------------------------------------------------------------------
def chou_prof(size, y1):
    W, H, hp, R, r0, rib = FORM[size]
    n = {KO: 7, CHU: 9, DAI: 9}[size]
    tex_h = ROWS[size] / H * 16
    out = []
    for i in range(n + 1):
        q = i / n
        a = abs(2 * q - 1)
        r = r0 + (R - r0) * (1 - a ** (2.6 if size == CHU else 2.2)) ** (.62 if size == CHU else .55)
        out.append((r, y1 - hp * q, tex_h * q))
    return out


SEG = {KO: 10, CHU: 14, DAI: 18}
TOP = {KO: 11.6, CHU: 12.6, DAI: 13.0}                  # 胴の上端の高さ


def chou_body(size, lit, spots=((8, 8),)):
    m = mesh(P + 'chouchin_aka', k=P + 'chouchin_aka', **T('u', 'g', 'h'))
    W, H, hp, R, r0, rib = FORM[size]
    y1 = TOP[size]
    for c in spots:
        lathe(m, chou_prof(size, y1), 'k', SEG[size], c, **glow(lit))
        q = {KO: .45, CHU: 1.0, DAI: 1.3}[size]
        rr = r0 + {KO: .15, CHU: .3, DAI: .5}[size]
        n = SEG[size]
        for y, up in ((y1 - .25, 1), (y1 - hp + .25, -1)):          # 口輪: 黒漆、胴の側に金の筋
            a, b = (y + q, y) if up > 0 else (y, y - q)
            lathe(m, [(rr, a, 1), (rr, b, 1 + q)], 'u', n, c, u=(0, 8))
            disc(m, rr, a, 'u', n, c, True) if up > 0 else disc(m, rr, b, 'u', n, c, False, tone=.7)
            if size != KO:
                z0, z1 = (b, b - .35) if up > 0 else (a + .35, a)
                lathe(m, [(rr + .12, z0, 2), (rr + .12, z1, 2.6)], 'g', n, c, u=(0, 8))
                disc(m, rr + .12, z1 if up > 0 else z0, 'g', n, c, up < 0, tone=.8)
        yb = y1 - hp - q
        if size == KO:
            obox(m, (c[0], yb - .5, c[1]), (.4, 1.3, .4), 'h')
        else:                                                          # 房
            s = 1 if size == CHU else 1.35
            obox(m, (c[0], yb - .15 * s, c[1]), (.8 * s, .7 * s, .8 * s), 'g')
            obox(m, (c[0], yb - 1.0 * s, c[1]), (1.0 * s, 1.5 * s, 1.0 * s), 'h', taper=.6)
    return m


def chou_mount(size, face):
    """支え。ceiling=紐 wall=壁からの腕木 floor=台"""
    m = mesh(P + 'urushi', **T('u', 'g', 'h', 'w', 't', 'o'))
    y = TOP[size] + {KO: .2, CHU: .75, DAI: 1.05}[size]
    r = FORM[size][4]
    if size == KO:                                                     # 横へ渡る綱に二つずつ
        sag = lambda x: 14.6 - .9 * (1 - ((x - 8) / 8) ** 2) * 1.0
        if face == 'ceiling':
            tube(m, [(x, sag(x), 8) for x in np.linspace(0, 16, 9)], .34, 'h', 5, False)
            for x in (4, 12):
                tube(m, [(x, sag(x) + .2, 8), (x, y - .1, 8)], .22, 'h', 4, False)
        elif face == 'wall':
            obox(m, (8, 14.2, 14.6), (14.6, 1.3, 1.3), 'w')
            for x in (4, 12):
                obox(m, (x, 14.2, 12.6), (.9, .9, 4.6), 'w')
                obox(m, (x, 14.3, 11.0), (1.2, 1.2, .5), 'g')
                tube(m, [(x, 14.0, 11.2), (x, y - .1, 11.2)], .22, 'h', 4, False)
        else:
            for x in (4, 12):
                tube(m, [(x, 14, 8), (x, y - .1, 8)], .22, 'h', 4, False)
            obox(m, (8, 14.4, 8), (15.0, 1.0, 1.0), 'w')
            for x in (.9, 15.1):
                obox(m, (x, 14.4, 8), (.5, 1.3, 1.3), 'g')
            obox(m, (8, 7.4, 8), (1.2, 13.2, 1.2), 'w')
            obox(m, (8, .5, 8), (1.6, 1.0, 9), 'w', taper=.96)
            obox(m, (8, .5, 8), (9, 1.0, 1.6), 'w', taper=.96)
            obox(m, (8, 1.5, 8), (2.2, 1.0, 2.2), 'u', taper=.8)
        return m
    pts = [(8 + (r - .5) * np.cos(a), y - .1 + 1.55 * np.sin(a), 8) for a in np.linspace(0, np.pi, 9)]      # 釣り手
    tube(m, pts, .22 if size == CHU else .3, 't', 4, False)
    if face == 'ceiling':
        tube(m, [(8, 16, 8), (8, y + 1.3, 8)], .3, 'h', 5, False)
        obox(m, (8, 15.8, 8), (2.2, .5, 2.2), 't')
    elif face == 'wall':                                               # 黒鉄の腕。先が渦を巻く
        obox(m, (8, 11.5, 15.6), (2.6, 8.4, .8), 't')
        for yy in (8.4, 14.6):
            obox(m, (8, yy, 15.0), (.9, .9, .6), 'g')
        arm = [(8, 13.6, 15.4), (8, 14.8, 13.2), (8, 15.55, 10.6), (8, 15.6, 8.2)]
        arm += curl((8, 14.75, 6.9), .85, .9, 90, ((0, 0, -1), (0, 1, 0)), 8, .3)
        tube(m, arm, [.5] * 4 + list(np.linspace(.42, .24, 8)), 't', 5)
        br = [(8, 9.4, 15.4), (8, 11.4, 14.2), (8, 13.4, 13.4), (8, 14.8, 12.6)]
        if size == CHU:
            tube(m, br, .32, 't', 5, False)
        obox(m, (8, 15.1, 8), (.5, .9, .5), 't')
    else:                                                              # 黒塗りの台。後ろの柱から腕が出る
        k = 1. if size == CHU else 1.25
        obox(m, (8, .45, 8.6), (8.6 * k, .9, 9.0), 'u', taper=.94)
        obox(m, (8, 1.1, 8.6), (6.6 * k, .5, 7.0), 'g', taper=.92)
        z = 14.2 if size == CHU else 15.3
        if size == DAI:
            for x in (3.4, 12.6):
                obox(m, (x, 8, z), (1.1, 15, 1.1), 'u')
                obox(m, (x, .45, z - 3.4), (1.7, .9, 9), 'u')
            obox(m, (8, 15.3, z), (11.4, 1.1, 1.2), 'u')
            obox(m, (8, 15.3, 11.6), (1.0, 1.0, 8.6), 'u')
        else:
            obox(m, (8, 8.2, z), (1.2, 14.6, 1.2), 'u')
            obox(m, (8, 1.6, z), (2.2, 1.0, 2.0), 'g')
            obox(m, (8, 15.3, 10.9), (1.0, 1.0, 8.0), 'u')
            obox(m, (8, 13.4, 12.8), (.8, 4.4, .8), 'u', rot(x=45))
        obox(m, (8, 15.3, 7.0), (1.3, 1.3, .6), 'g')
    return m


# ---- 行灯ほか --------------------------------------------------------------------
def andon(lit):
    """角行灯: 黒漆の枠に紙。下に引き出し、上に手。中で火皿が燃える"""
    k = P + 'andon' + ('_lit' if lit else '')
    m = mesh(P + 'urushi', k=k, **T('u', 'g', 'r', 'f', 't'))
    A, y0, y1 = 3.9, 4.6, 13.4
    slab(m, 5.0, 5.0, .7, 1.6, 'u', 4)
    for x in (3.6, 12.4):
        for z in (3.6, 12.4):
            obox(m, (x, .5, z), (1.5, 1.0, 1.5), 'u')
    slab(m, 4.2, 4.2, 1.6, 4.2, 'u', 4, bottom=False)
    obox(m, (8, 2.9, 3.75), (6.4, 1.7, .3), 'u', skip=('south',))                 # 引き出しと金の摘み
    obox(m, (8, 2.9, 3.5), (.9, .6, .5), 'g')
    slab(m, 4.6, 4.6, 4.2, 4.7, 'u', 4)
    pr = [(A, y1, 0), (A, y0, 9.4)]
    for q in range(4):                                                            # 紙。面ごとに絵が替わる
        o, f, s = np.array([8, 0, 8]), None, None
        prism(m, pr, 'k', 4, faces=[q], uc=3.9 if q % 2 == 0 else 11.9, **glow(lit))
        prism(m, [(A - .15, y0, 9.4), (A - .15, y1, 0)], 'k', 4, faces=[q], uc=3.9 if q % 2 == 0 else 11.9, tone=.9, **glow(lit, 14))
    for x in (3.9, 12.1):
        for z in (3.9, 12.1):
            obox(m, (x, 9.4, z), (1.0, 10.0, 1.0), 'u')
            obox(m, (x, 14.65, z), (1.2, .5, 1.2), 'g', taper=.6)
    for q in range(4):
        R = rot(y=90 * q)
        d = lambda x, y, z: R @ np.array([x, 0, z]) + [8, y, 8]
        obox(m, d(0, 13.6, -4.1), (7.4, .9, .9), 'u', R)
        obox(m, d(0, 10.9, -4.1), (7.4, .35, .4), 'u', R)                          # 細い組子
        obox(m, d(2.0, 9.0, -4.1), (.35, 8.6, .4), 'u', R)
    obox(m, (8, 14.2, 8), (9.0, .5, .8), 'u')                                      # 上の桟と手
    pts = [(8 + 3.7 * np.cos(a), 14.0 + 2.6 * np.sin(a) ** .8, 8) for a in np.linspace(0, np.pi, 9)]
    tube(m, pts, .32, 't', 5, False)
    slab(m, 1.5, 1.9, 8.0, 8.7, 't', 8)
    if lit:
        cross(m, (8, 8.6, 8), 5.2, 5.2, 'f', planes=2)
    return m


def andon_maru(lit):
    """丸行灯: 半分ずつ重なる円筒の枠。前の窓を回して明るさを変える"""
    m = mesh(P + 'urushi', k=P + 'marukami' + ('_lit' if lit else ''), **T('u', 'g', 'w', 'f', 't'))
    n = 16
    for a in np.arange(3) * TAU / 3 + .5:
        obox(m, (8 + 4.2 * np.sin(a), .6, 8 + 4.2 * np.cos(a)), (1.4, 1.2, 1.4), 'w', rot(y=np.degrees(a)))
    lathe(m, [(5.0, 2.1, 1), (5.4, 1.9, 1.3), (5.4, 1.2, 2)], 'w', n)
    disc(m, 5.0, 2.1, 'w', n)
    disc(m, 5.4, 1.2, 'w', n, up=False, tone=.7)
    lathe(m, [(4.6, 14.6, 0), (4.6, 2.6, 12)], 'k', n, **glow(lit))
    lathe(m, [(4.45, 2.6, 12), (4.45, 14.6, 0)], 'k', n, **glow(lit, 14))
    for r, y, h in ((4.95, 14.4, 1.2), (4.95, 2.1, 1.1)):
        lathe(m, [(r, y + h, 1), (r, y, 2)], 'w', n)
        lathe(m, [(r - .6, y, 2), (r - .6, y + h, 1)], 'w', n, tone=.75)
        for up, yy in ((True, y + h), (False, y)):
            for i in range(n):
                a, b = (np.array([-np.sin(q), 0, -np.cos(q)]) for q in (TAU * (i / n - .5), TAU * ((i + 1) / n - .5)))
                o = np.array([8, yy, 8])
                Q = [o + a * (r - .6), o + a * r, o + b * r, o + b * (r - .6)]
                planar(m, Q if up else Q[::-1], 'w')
    for i in range(8):                                                              # 縦の桟
        a = TAU * (i + .5) / 8
        obox(m, (8 + 4.8 * np.sin(a), 8.6, 8 + 4.8 * np.cos(a)), (.5, 11.8, .4), 'w', rot(y=np.degrees(a)))
    lathe(m, [(4.85, 8.9, 1), (4.85, 8.4, 1.5)], 'w', n)
    pts = [(8 + 4.6 * np.cos(a), 15.0 + 2.4 * np.sin(a) ** .8, 8) for a in np.linspace(0, np.pi, 9)]
    tube(m, pts, .3, 't', 5, False)
    slab(m, 1.5, 1.9, 7.6, 8.3, 't', 8)
    if lit:
        cross(m, (8, 8.2, 8), 5.2, 5.2, 'f', planes=2)
    return m


def roji(lit):
    """露地行灯: 板屋根の小さな木の灯り。茶庭の足元に置く"""
    m = mesh(P + 'furuki', k=P + 'hi' + ('_lit' if lit else ''), w=P + 'furuki', o=P + 'furuki_y', **T('t', 'g'))
    for x in (4.2, 11.8):
        for z in (4.2, 11.8):
            obox(m, (x, 5.6, z), (1.2, 11.2, 1.2), 'w')
    slab(m, 4.6, 4.6, 1.6, 2.6, 'o', 4)
    prism(m, [(3.5, 10.6, 1), (3.5, 2.6, 15)], 'k', 4, us=2.1, **glow(lit))
    for q in range(4):
        R = rot(y=90 * q)
        d = lambda x, y, z: R @ np.array([x, 0, z]) + [8, y, 8]
        obox(m, d(0, 10.7, -3.8), (6.4, 1.2, 1.0), 'o', R)
        obox(m, d(0, 6.8, -3.75), (6.4, .5, .5), 'o', R)
        for x in (-1.2, 1.2):
            obox(m, d(x, 6.6, -3.7), (.45, 7.6, .4), 'w', R)
    for s in (-1, 1):                                                               # 板葺きの切妻。二枚重ね
        R = rot(z=-s * 27)
        for i, (d, h) in enumerate(((2.0, 13.35), (4.9, 11.75))):
            obox(m, (8 + s * d, h, 8), (4.5, .7, 13.2 - i * .3), 'o', R)
    for z in (3.2, 12.8):                                                            # 妻の三角
        for s in (-1, 1):
            P_ = [(8, 13.7, z), (8 - s * 4.6, 11.3, z), (8, 11.3, z), (8, 13.7, z)]
            for g in (1, -1):
                planar(m, P_[::g], 'o')
    obox(m, (8, 14.55, 8), (1.5, 1.1, 14.0), 'o')
    for z in (3, 8, 13):
        obox(m, (8, 14.6, z), (2.0, 1.4, .7), 'h' if False else 't')
    return m


def tsuri(lit):
    """釣灯籠: 青銅の六角。反りのある笠に蕨手、透かし彫りの火袋"""
    m = mesh(P + 'seidou', k=P + 'hi' + ('_lit' if lit else ''), s=P + 'sukashi', **T('b', 'g', 't'))
    kasa(m, [(.9, 12.4), (2.4, 11.6), (4.2, 10.4), (6.0, 9.7)], 'b', 6, lift=1.0, thick=.6)
    for i in range(6):                                                                # 蕨手
        a = TAU * (i + .5) / 6
        d = np.array([np.sin(a), 0, np.cos(a)])
        p = np.array([8, 10.4, 8]) + d * 6.6
        tube(m, [p - d * .8 - [0, .3, 0]] + curl(p + d * .3 + [0, .75, 0], .8, .85, -90, (d, (0, 1, 0)), 7, .3), np.linspace(.42, .24, 8), 'b', 4)
        q = np.array([8, 5.9, 8]) + d * 4.35
        obox(m, q, (.8, 6.4, .8), 'b', rot(y=np.degrees(a)))
        obox(m, np.array([8, 1.2, 8]) + d * 4.3, (1.1, 1.6, 1.1), 'b', rot(y=np.degrees(a)), taper=1.35)
    lathe(m, [(.35, 14.2), (.9, 13.6), (.9, 13.1), (.5, 12.8), (1.2, 12.3)], 'b', 8)
    tube(m, [(8 + .95 * np.cos(a), 14.9 + .95 * np.sin(a), 8) for a in np.linspace(0, TAU, 11)], .24, 'b', 4, False)
    slab(m, 3.6, 4.6, 1.6, 2.4, 'b', 6)
    slab(m, 4.6, 4.6, 2.4, 3.0, 'b', 6, bottom=False)
    slab(m, 4.3, 4.3, 8.9, 9.6, 'b', 6)
    prism(m, [(3.75, 9.0, 2.5), (3.75, 2.9, 13.5)], 's', 6)
    prism(m, [(3.35, 9.0, 1), (3.35, 2.9, 15)], 'k', 6, us=3.6, **glow(lit))
    return m


def tsuri_mount(face):
    m = mesh(P + 'seidou', **T('b', 't', 'g'))
    if face == 'ceiling':
        obox(m, (8, 15.8, 8), (1.8, .4, 1.8), 'b')
        obox(m, (8, 15.5, 8), (.5, .7, .5), 't')
    elif face == 'wall':
        obox(m, (8, 13.0, 15.6), (2.4, 5.4, .8), 't')
        arm = [(8, 12, 15.4), (8, 14.4, 13.6), (8, 15.7, 10.8), (8, 15.85, 8.2)] + curl((8, 15.1, 6.9), .8, .9, 90, ((0, 0, -1), (0, 1, 0)), 8, .3)
        tube(m, arm, [.5] * 4 + list(np.linspace(.42, .24, 8)), 't', 5)
    return m


def shokudai(lit):
    """燭台: 鍛鉄の一本足。皿の上に和蝋燭"""
    m = mesh(P + 'tetsu', **T('t', 'r', 'f', 'g'))
    lathe(m, [(.7, 1.9), (2.0, 1.4), (3.6, 1.0), (3.9, .6), (3.9, 0)], 't', 14)
    disc(m, 3.9, 0, 't', 14, up=False)
    lathe(m, [(.45, 8.6), (.45, 6.4), (.95, 6.0), (.95, 5.6), (.45, 5.2), (.6, 1.7)], 't', 8, sharp=30)
    lathe(m, [(2.7, 9.6), (2.5, 9.0), (.6, 8.5)], 't', 14)
    lathe(m, [(.6, 8.9), (2.4, 9.3), (2.7, 9.6)][::-1], 't', 14, smooth=True) if False else None
    lathe(m, [(.01, 9.05), (2.3, 9.15), (2.7, 9.6)][::1], 't', 14, tone=.9) if False else None
    disc(m, 2.55, 9.35, 't', 14, tone=.8)
    candle(m, (8, 9.3, 8), .95, 3.3, lit, 5.6)
    return m


def teshoku(lit):
    """手燭: 柄の付いた低い燭台。台や棚に置く"""
    m = mesh(P + 'tetsu', **T('t', 'r', 'f', 'g'))
    lathe(m, [(3.2, 1.3), (3.0, .5), (2.4, .0)], 't', 14)
    disc(m, 3.05, 1.0, 't', 14, tone=.8)
    tube(m, [(8, 1.0, 10.8), (8, 1.9, 12.4), (8, 1.8, 14.4), (8, 1.2, 15.4)], [.5, .5, .6, .3], 't', 5)
    candle(m, (8, 1.0, 8), .85, 2.8, lit, 5)
    return m


def kagaribi(lit):
    """篝火: 三本の脚を縛った上に鉄の籠。薪が燃える。丈2ブロック"""
    m = mesh(P + 'tetsu', e=P + 'okibi', c=P + 'takigi', k=P + 'kagari', o=P + 'takigi_kuchi', **T('t', 'h', 'w'))
    for i in range(3):
        a = TAU * i / 3 + .3
        d = np.array([np.sin(a), 0, np.cos(a)])
        tube(m, [np.array([8, 0, 8]) + d * 6.4, np.array([8, 14.6, 8]) - d * .2, np.array([8, 19.4, 8]) - d * 3.0], [.62, .58, .5], 't', 6)
    lathe(m, [(1.35, 15.2, 2), (1.5, 14.6, 3), (1.35, 13.9, 4)], 'h', 8)
    C, y0, y1 = (8, 8), 17.0, 24.4
    rad = lambda y: 3.2 + (y - y0) / (y1 - y0) * 2.6
    for y in (17.4, 20.8, 24.2):
        r = rad(y)
        tube(m, [(8 + r * np.cos(a), y, 8 + r * np.sin(a)) for a in np.linspace(0, TAU, 13)], .40, 't', 4, False)
    for i in range(10):
        a = TAU * i / 10
        d = np.array([np.sin(a), 0, np.cos(a)])
        o = np.array([8, 0, 8])
        tube(m, [o + d * 1.6 + [0, 16.4, 0], o + d * rad(17.4) + [0, 17.4, 0], o + d * rad(24.2) + [0, 24.4, 0], o + d * (rad(24.2) + .5) + [0, 25.3, 0]], [.32, .32, .3, .16], 't', 4)
    slab(m, 1.8, 2.8, 16.3, 17.2, 't', 8)
    lathe(m, [(.01, 20.9, 0), (4.0, 20.3, 8), (3.4, 18.0, 12)], 'e' if lit else 'c', 10, u=(0, 16), **glow(lit, 13))
    for i, (yaw, y, tilt, L) in enumerate(((20, 21.2, 14, 10.5), (95, 22.2, -12, 10), (150, 23.0, 18, 9.5), (60, 23.8, -20, 8.6))):
        R = rot(y=yaw) @ rot(z=tilt)
        obox(m, (8, y, 8), (L, 1.7, 1.7), {'west': 'o', 'east': 'o', 'all': 'c'}, R, off=(0, i * 3), **({'glow': 5} if lit else {}))
    if lit:
        cross(m, (8, 19.6, 8), 14, 17, 'k', planes=3, turn=15)
    return m


def takibi(lit):
    """焚き火: 石を丸く並べ、灰の上に割り木を立て掛けて組む。芯が熾き、炎が上がる"""
    m = mesh(P + 'takigi', e=P + 'okibi', o=P + 'takigi_kuchi', c=P + 'takigi', k=P + 'kagari', s=P + 'mikage', K=P + 'mikage_koke')
    r = np.random.default_rng(41)
    for i in range(11):                                                            # かまどの石
        a = TAU * i / 11 + r.uniform(-.06, .06)
        q, h = 6.25 + r.uniform(-.25, .25), r.uniform(1.5, 2.5)
        blob(m, (8 + q * np.sin(a), h * .45, 8 + q * np.cos(a)), (1.75 + r.uniform(-.2, .25), h, 1.45 + r.uniform(-.2, .2)), 's' if i % 4 else 'K', rot(y=np.degrees(a)), nu=8, nv=5)
    disc(m, 5.6, .35, 's', 12, tone=.42)                                           # 灰
    lathe(m, [(.01, 1.9, 0), (2.6, 1.5, 6), (4.2, .4, 12)], 'e' if lit else 'c', 11, u=(0, 16), **glow(lit, 13))
    for i in range(3):                                                             # 寝かせた太い薪
        R = rot(y=25 + 60 * i) @ rot(z=(6, -5, 4)[i])
        obox(m, (8, 1.7 + i * .85, 8), (11.4, 1.8, 1.8), {'west': 'o', 'east': 'o', 'all': 'c'}, R, off=(0, i * 4), **({'glow': 4} if lit else {}))
    for i in range(7):                                                             # 立て掛けた割り木
        a = TAU * i / 7 + .3
        d = np.array([np.sin(a), 0, np.cos(a)])
        L = r.uniform(9.2, 11.0)
        tube(m, [np.array([8, .4, 8]) + d * 4.7, np.array([8, .4, 8]) + d * 2.2 + [0, L * .55, 0], np.array([8, .4, 8]) - d * .5 + [0, L, 0]], [.95, .85, .62], 'c', 5, **({'glow': 5} if lit else {}))
    if lit:
        cross(m, (8, 1.0, 8), 13, 16.5, 'k', planes=3, turn=15)
    return m


def irori(lit):
    """囲炉裏: 床に落とし込む炉。黒ずんだ炉縁、灰にならした筋、五徳、熾きた炭と低い炎。上の面は床と揃う"""
    m = mesh(P + 'ki', y=P + 'ki_y', s=P + 'hai', S=P + 'mikage', t=P + 'tetsu', e=P + 'okibi', c=P + 'takigi', o=P + 'takigi_kuchi', k=P + 'kagari', **T('w'))
    obox(m, (8, 6.6, 8), (16, 13.2, 16), 'S', skip=('up',))
    for z, d in ((1.1, 1), (14.9, -1)):                                            # 炉縁
        obox(m, (8, 14.6, z), (16, 2.9, 2.2), {'west': 'y', 'east': 'y', 'all': 'w'})
        obox(m, (z, 14.6, 8), (2.2, 2.9, 11.6), 'w', skip=('north', 'south'), off=(3, 5))
    A_, B_, Y1, Y0 = 2.2, 13.8, 13.15, 9.9                                          # 内側の壁
    for a, b in (((A_, A_), (B_, A_)), ((B_, A_), (B_, B_)), ((B_, B_), (A_, B_)), ((A_, B_), (A_, A_))):
        quad(m, [(a[0], Y1, a[1]), (a[0], Y0, a[1]), (b[0], Y0, b[1]), (b[0], Y1, b[1])], [(2, 0), (2, 3), (14, 3), (14, 0)], 'S')
    G = 6                                                                           # 灰。真ん中が低く、縁へ寄せてある
    h = lambda x, z: 11.0 + .9 * min(1, np.hypot(x - 8, z - 8) / 6) ** 2 + .12 * np.sin(x * 2.1) * np.cos(z * 1.3)
    g = np.linspace(2.0, 14.0, G + 1)
    for i in range(G):
        for j in range(G):
            q = [(g[i], g[j]), (g[i], g[j + 1]), (g[i + 1], g[j + 1]), (g[i + 1], g[j])]
            quad(m, [(x, h(x, z), z) for x, z in q], [(x, z) for x, z in q], 's', dir='up')
    lathe(m, [(.01, 12.7, 0), (1.8, 12.3, 4), (3.1, 11.0, 9)], 'e' if lit else 'c', 9, u=(0, 16), **glow(lit, 14))
    r = np.random.default_rng(17)
    for i in range(6):                                                              # 炭と細い薪
        a = TAU * i / 6 + .2
        R = rot(y=np.degrees(a) + r.uniform(-14, 14)) @ rot(x=r.uniform(10, 22))
        obox(m, (8 + 2.5 * np.sin(a), 12.35, 8 + 2.5 * np.cos(a)), (1.1, 1.1, 3.8), {'north': 'o', 'south': 'o', 'all': 'c'}, R, off=(i, i * 2), **({'glow': 6} if lit else {}))
    tube(m, [(8 + 3.5 * np.cos(a), 14.4, 8 + 3.5 * np.sin(a)) for a in np.linspace(0, TAU, 13)], .36, 't', 4, False)
    for i in range(3):                                                              # 五徳
        a = TAU * i / 3 + .5
        d = np.array([np.sin(a), 0, np.cos(a)])
        tube(m, [np.array([8, 10.8, 8]) + d * 3.8, np.array([8, 14.4, 8]) + d * 3.5, np.array([8, 14.9, 8]) + d * 2.3], [.36, .34, .26], 't', 4)
    tube(m, [(12.6, 11.4, 12.4), (12.2, 17.6, 12.9)], [.18, .16], 't', 4)           # 火箸
    tube(m, [(11.9, 11.4, 12.7), (11.7, 17.6, 13.0)], [.18, .16], 't', 4)
    if lit:
        cross(m, (8, 11.6, 8), 7.5, 8.5, 'k', planes=3, turn=20)
    return m


def jizai(kama):
    """自在鉤: 煤けた竹筒に鉤棒を通し、横木の魚で高さを決める。kama=鉄瓶を掛けた下の段"""
    m = mesh(P + 'susudake', b=P + 'susudake', n='ninkai:block/yashiro/nawa', t=P + 'tetsu', **T('w', 'g'))
    if not kama:
        tube(m, [(8, 0, 8), (8, 16, 8)], 1.25, 'b', 10)
        for y in (2.2, 13.6):
            tube(m, [(8 + 1.35 * np.cos(a), y, 8 + 1.35 * np.sin(a)) for a in np.linspace(0, TAU, 9)], .34, 'n', 4, False)
        return m
    tube(m, [(8, 13.2, 8), (8, 16, 8)], 1.25, 'b', 10)
    tube(m, [(8, 13.4, 8), (8, 8.9, 8), (8.0, 8.2, 8.0), (8.7, 7.7, 8), (9.3, 8.3, 8)], [.42, .42, .42, .4, .24], 't', 6)
    B = lambda x, y, z: (8 + x, 12.4 + y, 8 + z)                                    # 横木の魚
    pr = [(-5.0, .35), (-3.6, 1.1), (-1.4, 1.5), (1.2, 1.35), (3.2, .7), (4.2, .45)]
    for i in range(len(pr) - 1):
        (xa, ra), (xb, rb) = pr[i], pr[i + 1]
        for s_ in (-1, 1):
            q = [B(xa, 0, s_ * ra * .55), B(xa, -ra, 0), B(xb, -rb, 0), B(xb, 0, s_ * rb * .55)]
            w = [B(xa, ra, 0), B(xa, 0, s_ * ra * .55), B(xb, 0, s_ * rb * .55), B(xb, rb, 0)]
            for f in (q, w):
                f = f if s_ > 0 else f[::-1]
                quad(m, f, [(p_[0], p_[1] - 8) for p_ in f], 'w')
    for s_ in (-1, 1):                                                              # 尾びれ
        f = [B(4.0, 0, 0), B(6.4, 1.9 * s_, 0), B(5.6, 0, 0), B(4.0, 0, 0)]
        quad(m, f, [(p_[0], p_[1] - 8) for p_ in f], 'w'); quad(m, f[::-1], [(p_[0], p_[1] - 8) for p_ in f[::-1]], 'w')
    tube(m, [(8, 15.0, 8), B(-3.2, 1.0, 0)], .22, 'n', 4)
    # 鉄瓶
    lathe(m, [(.01, 5.55, 0), (.55, 5.5, .5), (.6, 5.0, 1), (1.9, 4.75, 2)], 't', 14, u=(0, 16))
    lathe(m, [(1.9, 4.75, 0), (2.4, 4.55, 1), (4.0, 3.5, 3), (4.5, 1.8, 6), (4.2, .2, 9), (3.0, -1.0, 11), (.01, -1.2, 13)], 't', 16, u=(0, 32))
    tube(m, [(11.6, 1.8, 8), (13.0, 2.9, 8), (13.6, 4.2, 8)], [.95, .7, .5], 't', 7)
    tube(m, [(8 + 3.6 * np.cos(a), 3.6 + 4.5 * np.sin(a), 8) for a in np.linspace(0, np.pi, 10)], .34, 't', 5, False)
    return m


def tsuji(lit):
    """辻行灯: 石の沓に立つ角柱、檜皮の屋根、四方に筆の「灯」。丈3ブロック"""
    m = mesh(P + 'ki', k=P + 'tsuji' + ('_lit' if lit else ''), s=P + 'mikage', y=P + 'ki_y', a=P + 'hiwada', p=P + 'hiwada_kuchi', **T('w', 'u', 'g', 't'))
    slab(m, 4.6, 4.2, 0, 1.6, 's', 4)
    slab(m, 3.4, 2.7, 1.6, 3.2, 's', 4, bottom=False)
    for i in range(2):
        obox(m, (8, 3 + 6.6 + i * 13.0, 8), (3.4, 13.2, 3.4), {'side': 'w', 'all': 'y'}, off=(i * 4, 0), skip=('up', 'down'))
    for y in (3.7, 26.2):
        obox(m, (8, y, 8), (3.9, 1.2, 3.9), 't')
    for q in range(4):                                                             # 腕木と持ち送り
        R = rot(y=90 * q)
        d = lambda x, y, z: R @ np.array([x, 0, z]) + [8, y, 8]
        obox(m, d(0, 28.2, -3.0), (1.4, 1.4, 5.0), {'north': 'y', 'all': 'w'}, R)
        obox(m, d(0, 26.4, -2.9), (1.0, 4.4, 1.0), 'w', R @ rot(x=-42))
    slab(m, 4.7, 4.9, 28.8, 30.0, 'u', 4)
    pr = [(4.55, 39.6, .3), (3.85, 30, 15.7)]
    prism(m, pr, 'k', 4, us=1.66, **glow(lit))
    for q in range(4):
        R = rot(y=90 * q)
        d = lambda x, y, z: R @ np.array([x, 0, z]) + [8, y, 8]
        for s in (-1, 1):
            tube(m, [d(s * 3.95, 30, -3.95), d(s * 4.65, 39.7, -4.65)], .62, 'u', 4, False) if s > 0 else None
        obox(m, d(0, 30.5, -4.0), (7.8, 1.0, .9), 'u', R)
        obox(m, d(0, 39.4, -4.65), (9.2, 1.0, .9), 'u', R)
        obox(m, d(0, 37.0, -4.42), (8.4, .35, .35), 'u', R)
        obox(m, d(0, 33.0, -4.12), (7.6, .35, .35), 'u', R)
    slab(m, 5.2, 5.2, 39.8, 40.5, 'y', 4)
    kasa(m, [(.8, 46.2), (2.6, 44.2), (5.0, 42.3), (7.7, 41.2)], 'a', 4, lift=1.2, thick=1.3, edge='p', under='y')
    obox(m, (8, 46.4, 8), (2.4, 1.2, 2.4), 'u')
    lathe(m, [(.05, 49.0), (.9, 47.9), (1.1, 47.4), (.6, 47.0)], 'g', 8)
    return m


# ---- 石灯籠 ----------------------------------------------------------------------
def houju(m, y, k=1., tex='s', n=10):
    """請花と宝珠"""
    lathe(m, [(1.9 * k, y + 1.7 * k), (2.0 * k, y + 1.3 * k), (1.2 * k, y + .2 * k), (1.35 * k, y)], tex, n)
    lathe(m, [(.02, y + 5.4 * k), (.55 * k, y + 4.6 * k), (1.65 * k, y + 3.4 * k), (1.85 * k, y + 2.6 * k), (1.2 * k, y + 1.6 * k)], tex, n)


def warabi(m, n, a, y, r, tex='s', w=.62):
    """笠の角に巻き上がる蕨手"""
    for i in range(n):
        t = TAU * (i + .5) / n
        d = np.array([-np.sin(t), 0, -np.cos(t)])
        p = np.array([8, y, 8]) + d * a
        tube(m, [p - d * r * 2.4 - [0, r * .15, 0], p - d * r * .9 - [0, 0, 0]] + curl(p + [0, r, 0], r, .95, -80, (d, (0, 1, 0)), 8, r * .3), np.linspace(w, w * .6, 10), tex, 5)


def kasuga(lit):
    """春日灯籠: 丈2ブロック。蓮弁の台、節のある竿、六角の火袋、蕨手の笠、宝珠"""
    m = mesh(P + 'mikage', s=P + 'mikage', k=P + 'hi' + ('_lit' if lit else ''))
    slab(m, 7.2, 6.9, 0, 1.7, 's', 6)
    lathe(m, [(2.9, 4.2), (4.0, 3.9), (5.7, 2.6), (6.0, 1.7)], 's', 12)
    lathe(m, [(3.0, 13.4), (3.0, 12.6), (2.45, 12.5), (2.45, 9.0), (3.0, 8.9), (3.15, 8.4), (3.0, 7.9), (2.45, 7.8), (2.55, 4.7), (3.1, 4.6), (3.1, 4.0)], 's', 12, sharp=30)
    lathe(m, [(5.5, 16.0), (5.3, 15.2), (3.4, 13.7), (2.9, 13.2)], 's', 12)
    slab(m, 5.3, 5.6, 15.4, 17.0, 's', 6)
    slab(m, 4.6, 4.4, 17.0, 17.7, 's', 6, bottom=False)
    window(m, 6, 4.0, 17.7, 23.8, 2.9, 18.8, 22.6, .8, 's', faces=(0, 3))
    window(m, 6, 4.0, 17.7, 23.8, 1.5, 19.6, 22.0, .8, 's', faces=(1, 2, 4, 5))
    prism(m, [(3.25, 23.0, 1), (3.25, 18.4, 15)], 'k', 6, us=3.6, **glow(lit))
    slab(m, 4.4, 4.9, 23.4, 24.2, 's', 6)
    kasa(m, [(1.2, 28.4), (2.4, 27.1), (4.4, 25.7), (7.0, 24.9)], 's', 6, lift=1.1, thick=1.25)
    warabi(m, 6, 7.9, 26.0, .95)
    houju(m, 28.1, .85)
    return m


def yukimi(lit):
    """雪見灯籠: 広い笠と四つの猫足。水辺に置く"""
    m = mesh(P + 'mikage', s=P + 'mikage', k=P + 'hi' + ('_lit' if lit else ''))
    for i in range(4):
        t = TAU * (i + .5) / 4
        d = np.array([-np.sin(t), 0, -np.cos(t)])
        o = np.array([8, 0, 8])
        tube(m, [o + d * 6.3 + [0, 0, 0], o + d * 6.7 + [0, 1.4, 0], o + d * 6.0 + [0, 3.4, 0], o + d * 4.2 + [0, 5.0, 0], o + d * 2.6 + [0, 5.4, 0]], [1.15, .95, 1.0, 1.25, 1.2], 's', 6)
    slab(m, 4.0, 5.0, 4.6, 5.4, 's', 6)
    slab(m, 5.0, 5.0, 5.4, 6.4, 's', 6, bottom=False)
    window(m, 6, 3.8, 6.4, 10.6, 2.7, 7.2, 9.8, .7, 's')
    prism(m, [(3.15, 10.0, 1), (3.15, 7.0, 15)], 'k', 6, us=3.8, **glow(lit))
    kasa(m, [(1.0, 13.6), (3.0, 12.9), (5.6, 11.7), (8.0, 10.6)], 's', 6, lift=.35, thick=1.0, fall=3)
    lathe(m, [(1.9, 14.0), (1.9, 13.5), (1.2, 13.1)], 's', 10)
    lathe(m, [(.02, 16.4), (.5, 15.8), (1.35, 15.0), (1.4, 14.4), (.9, 13.8)], 's', 10)
    return m


def oki(lit):
    """置灯籠: 自然石の上の低い角灯籠。露地や飛び石の脇に"""
    m = mesh(P + 'mikage', s=P + 'mikage', k=P + 'hi' + ('_lit' if lit else ''))
    r = np.random.default_rng(6)
    k = r.uniform(.88, 1.1, 10)
    ring = lambda q, y: [(8 + 5.6 * q * k[i] * -np.sin(TAU * i / 10), y + (k[i] - 1) * 2, 8 + 5.2 * q * k[(i + 3) % 10] * -np.cos(TAU * i / 10)) for i in range(10)]
    loft(m, [ring(.80, 2.2), ring(1.0, 1.4), ring(1.05, 0)], 's', close=(True, False))
    slab(m, 3.9, 3.7, 1.8, 3.4, 's', 4, bottom=False)
    window(m, 4, 3.2, 3.4, 8.2, 3.4, 4.3, 7.3, .8, 's')
    prism(m, [(2.45, 7.6, 1), (2.45, 4.0, 15)], 'k', 4, us=3.1, **glow(lit))
    kasa(m, [(1.1, 11.4), (2.4, 10.7), (4.2, 9.4), (5.7, 8.5)], 's', 4, lift=.7, thick=1.1)
    lathe(m, [(1.5, 11.9), (1.5, 11.4), (1.0, 11.0)], 's', 8)
    lathe(m, [(.02, 14.2), (.45, 13.6), (1.25, 12.9), (1.3, 12.3), (.8, 11.7)], 's', 8)
    return m


# ---- 登録 ------------------------------------------------------------------------
GUI = dict(gui=([28, 45, 0], [0, 0, 0], .72), fixed=([0, 180, 0], [0, 0, 0], .7), ground=([0, 0, 0], [0, 2, 0], .32), head=([0, 180, 0], [0, 8, 0], .8),
           third=([75, 45, 0], [0, 2.5, 0], .36), first=([0, 45, 0], [0, 1, 0], .42))


def show(scale=1., dy=0., yaw=45):
    """アイテム枠での見せ方。scale=高い形を縮める dy=上下の寄せ(px、拡大前)"""
    k = lambda n: [round(GUI[n][2] * scale, 3)] * 3
    t = lambda n: [GUI[n][1][0], round(GUI[n][1][1] + dy * GUI[n][2] * scale, 2), 0]
    return {'gui': {'rotation': [28, yaw + 180, 0], 'translation': t('gui'), 'scale': k('gui')}, 'fixed': {'rotation': [0, 180, 0], 'translation': t('fixed'), 'scale': k('fixed')},
            'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': k('ground')}, 'head': {'rotation': [0, 180, 0], 'translation': [0, 8, 0], 'scale': k('head')},
            'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': k('third')},
            'firstperson_righthand': {'rotation': [0, 225, 0], 'translation': [0, 1 + dy * .3 * scale, 0], 'scale': k('first')}}


def item(o, *a):
    """立体の物のアイテム。枠の中で暗くならないよう、正面からの光で描く"""
    o.item(*a, gui_light='front')


B = lambda x: str(x).lower()


def lamp(o, id, ja, en, make, use, light, flames, height=1, boxes=(), mount=None, disp=(1., 0.), stones=False, smoke=False, yaw=30, **kw):
    """灯りを1つ登録。make(lit)→Mesh。height=丈(ブロック)。flames=[[x,y,z],…] 炎の粒が立つ所(px)"""
    kind = 'tall_lamp' if height > 1 else 'hang_lamp' if mount else 'lamp'
    spec = dict(open=True, light={'level': light, 'when': {'lit': 'true'}}, boxes=boxes, flames=flames, **kw)
    if height > 1:
        spec['height'] = height
    if smoke:
        spec['smoke'] = True
    o.block(id, ja, en, kind, use=use, states='facing lit waterlogged' + (' part(0が下)' if height > 1 else ' face(ceiling wall floor)' if mount else ''), itags=['ninkai:akari'], **spec)
    names = {}
    for lit in (False, True):
        m = make(lit)
        for i, q in enumerate(tall(m, height)):
            n = f'{P}{id}/{"lit" if lit else "off"}' + (f'_{i}' if height > 1 else '')
            o.put(_path(n), q.json(), True)
            names[lit, i] = [n]
            if stones:
                names[lit, i].append(o.model(n + '_koke', n, {'s': P + 'mikage_koke', 'particle': P + 'mikage_koke'}))
    full = make(True)
    if mount:
        full.add(mount('ceiling'))
        full.textures = {**mount('ceiling').textures, **full.textures}
    full.save(f'{P}{id}/item')
    o.files.append(os.path.relpath(_path(f'{P}{id}/item'), ROOT))
    item(o, id, f'{P}{id}/item', show(*disp, yaw))
    if mount:
        return names
    st = {}
    for f, y in TURN.items():
        for lit in (False, True):
            for i in range(height):
                k = f'facing={f},lit={B(lit)}' + (f',part={i}' if height > 1 else '')
                st[k] = [v(n, y, weight=w) for n, w in zip(names[lit, i], (2, 1))]
    if height > 1:
        for i in range(height, 3):
            st[f'part={i}'] = v(names[False, 0][0])
    o.variants(id, st)
    return names


def chouchin(o):
    names = {}
    base = dict(tool='axe', sound='paper', hardness=.4, open=True, fire=[30, 60], fuel=100)
    for size in (KO, CHU, DAI):
        pre = 'chouchin_' + (size + '_' if size else '')
        spots = ((4, 8), (12, 8)) if size == KO else ((8, 8),)
        for l in (False, True):
            chou_body(size, l, spots).save(f'{P}chouchin/{size or "chu"}' + ('_lit' if l else ''))
        for f in ('ceiling', 'wall', 'floor'):
            chou_mount(size, f).save(f'{P}chouchin/{size or "chu"}_{f}')
        if size == KO:                                                     # 壁の列は腕の先(z=11.2)へ寄せる
            for l in (False, True):
                chou_body(size, l, ((4, 11.2), (12, 11.2))).save(f'{P}chouchin/ko_wall_body' + ('_lit' if l else ''))
        full = chou_body(size, True, spots)
        c = chou_mount(size, 'ceiling')
        full.textures = {**c.textures, **full.textures}
        full.q += c.q
        full.save(f'{P}chouchin/{size or "chu"}_item')
        o.files += [os.path.relpath(_path(f'{P}chouchin/{n}'), ROOT) for n in
                    [f'{size or "chu"}{e}' for e in ('', '_lit', '_ceiling', '_wall', '_floor', '_item')] + (['ko_wall_body', 'ko_wall_body_lit'] if size == KO else [])]
        jn, en_ = {KO: ('小提灯', 'Small {} Paper Lanterns'), CHU: ('提灯', '{} Paper Lantern'), DAI: ('丸提灯', 'Round {} Paper Lantern')}[size]
        light = {KO: 11, CHU: 14, DAI: 15}[size]
        kinds = [(i, None) for i in IRO] + ([(SATO[s][2], s) for s in SATO] if size != KO else [])
        for iro, sato in kinds:
            id = pre + (sato or iro)
            chou_save(id, size, iro, sato)
            ja = f'{jn}（{SATO[sato][0] if sato else IRO[iro][0]}）'
            en = en_.format(SATO[sato][1] if sato else IRO[iro][1])
            r = {KO: 3, CHU: 5, DAI: 7.6}[size]
            y0 = {KO: 5.5, CHU: 1, DAI: 1}[size]
            bx = [[0 if size == KO else 8 - r, y0, 8 - r, 16 if size == KO else 8 + r, 16, 8 + r]]
            bw = [[0, y0, 8, 16, 16, 16]] if size == KO else bx + [[6, 6, 13, 10, 16, 16]]
            bf = [[0, 0, 3.5, 16, 15, 12.5]] if size == KO else [[8 - max(r, 4.5), 0, 8 - r, 8 + max(r, 4.5), 16, 16]]
            o.block(id, ja, en, 'hang_lamp', use={KO: '綱に二つずつ並ぶ。横へつなげて通りの上へ渡す', CHU: '軒先・店先', DAI: '門・祭り・大広間'}[size], states='face(ceiling wall floor) facing(紋の向き) lit waterlogged',
                    itags=['ninkai:akari', 'ninkai:chouchin' + ('_' + size if size else '')], map=IRO[iro][5], light={'level': light, 'when': {'lit': 'true'}}, boxes=bx, boxes_wall=bw, boxes_floor=bf,
                    **({'string': True} if size == KO else {}), **base)
            tx = lambda l: {'k': P + id + ('_lit' if l else ''), 'particle': P + id}
            s = size or 'chu'
            body = {l: o.model(f'{P}{id}' + ('_lit' if l else ''), f'{P}chouchin/{s}' + ('_lit' if l else ''), tx(l)) for l in (False, True)}
            wall = body if size != KO else {l: o.model(f'{P}{id}_wall' + ('_lit' if l else ''), f'{P}chouchin/ko_wall_body' + ('_lit' if l else ''), tx(l)) for l in (False, True)}
            mp = []
            for f, y in TURN.items():
                for l in (False, True):
                    if size == KO:
                        mp.append({'when': {'facing': f, 'lit': B(l), 'face': 'ceiling|floor'}, 'apply': v(body[l], y)})
                        mp.append({'when': {'facing': f, 'lit': B(l), 'face': 'wall'}, 'apply': v(wall[l], y)})
                    else:
                        mp.append({'when': {'facing': f, 'lit': B(l)}, 'apply': v(body[l], y)})
                for a in ('ceiling', 'wall', 'floor'):
                    mp.append({'when': {'facing': f, 'face': a}, 'apply': v(f'{P}chouchin/{s}_{a}', y)})
            o.state(id, {'multipart': mp})
            it = o.model(f'{P}{id}_item', f'{P}chouchin/{s}_item', tx(True))
            item(o, id, it, show({KO: 1.15, CHU: 1.2, DAI: 1.0}[size], {KO: -3, CHU: -.6, DAI: 0}[size], 25))
            tag = '#ninkai:chouchin' + ('_' + size if size else '')
            if sato:
                o.shapeless(id, 1, [tag, {'homura': 'minecraft:blaze_powder', 'hayate': 'minecraft:feather', 'ikazuchi': 'minecraft:copper_ingot', 'iwao': 'minecraft:brick', 'mio': 'minecraft:prismarine_shard', 'kokujou': 'minecraft:ink_sac'}[sato]], name=id)
            else:
                o.shapeless(id, 1, [tag, f'minecraft:{IRO[iro][4]}_dye'], name=id + '_dye')
        w = pre + 'shiro'
        o.shaped(w, 4, {KO: ['SSS', 'PTP'], CHU: [' S ', 'PTP', 'PBP'], DAI: ['PSP', 'PTP', 'PBP']}[size], S='minecraft:string', P='minecraft:paper', T='minecraft:torch', **({} if size == KO else {'B': 'minecraft:bamboo'}))
        if size != CHU:                                                    # 中 ↔ 大小の作り替え
            pass


def build(o):
    lacquer()
    film(honoo(13, 24, 8, 1), P + 'honoo', 3, False)
    film(honoo(27, 30, 8, 2, True), P + 'kagari', 2, False)
    ishi('mikage', False)
    ishi('mikage_koke', True)
    for ramp, n in (('kogecha', 'ki'), ('furuki', 'furuki')):
        zai(ramp, .5, amp=.085, vertical=True, seed=351).save(P + n)
        zai(ramp, .5, amp=.085, seed=352).save(P + n + '_y')
    t = Tex(32, 32, 'mikage', seed=360, tone=.66, steps=14)                          # 灰。火箸でならした筋
    t.tone += .07 * np.sin((t.Y + 1.6 * np.sin(t.X * .39)) * TAU / 4) + t.noise(5, 5, 1) * .07
    t.save(P + 'hai')
    t = Tex(32, 32, (0x2A1408, 0x6E3E1C, 0xA86E38), seed=361, tone=.50, steps=14)    # 煤竹
    t.tone += t.noise(2, 26, 1) * .12 + t.noise(10, 10, 2) * .08 - np.where(np.mod(t.Y, 16) == 3, .24, 0) + np.where(np.mod(t.Y, 16) == 4, .14, 0)
    t.save(P + 'susudake')
    t = zai('kogecha', .46, amp=.12, seed=353)
    t.save(P + 'takigi')
    t = Tex(32, 32, 'sugi', seed=354, tone=.55, wrap=False, steps=12)
    endgrain(t, 11, 11, 21, 21, 2.4)
    t.save(P + 'takigi_kuchi')
    t = Tex(32, 32, 'sugi', seed=355, tone=.55, wrap=False, steps=12)
    endgrain(t, 5, 5, 27, 27, 3)
    t.save(P + 'koguchi')
    t = Tex(32, 32, 'susutake', seed=356, tone=.44, steps=14)                  # 檜皮: 薄い皮の段
    for i in range(8):
        y0 = i * 4
        m = t.rect(0, y0, 32, y0 + 4)
        t.tone[m] += (t.noise(3, 14, 20 + i) * .10)[m] + np.random.default_rng(i).uniform(-.03, .03)
        t.tone[t.rect(0, y0 + 3, 32, y0 + 4)] -= .20
        t.tone[t.rect(0, y0, 32, y0 + 1)] += .08
    t.save(P + 'hiwada')
    t = Tex(32, 32, 'susutake', seed=357, tone=.36, steps=14)
    t.tone += np.where(np.mod(t.Y, 2) == 0, .12, -.06) + t.noise(6, 3, 1) * .08
    t.save(P + 'hiwada_kuchi')
    for n, fn in (('andon', andon_tex), ('hi', hi_panel), ('tsuji', lambda lit=False, f=0: hi_panel(lit, f, '灯'))):
        fn().save(P + n)
        film([fn(True, f) for f in range(6)], P + n + '_lit', 5, False)
    t = Tex(32, 32, 'kami', seed=341, tone=.60, wrap=True, steps=16)
    paper(t, .03, 9)
    t.save(P + 'marukami')
    fr = []
    for f in range(6):
        t = Tex(32, 32, 'kami', seed=341, tone=.60, wrap=True, steps=16)
        g = 1.04 - .75 * (abs(t.Y - 12) / 15) ** 1.4
        t.raw[:] = glow_ramp((0xA85A28, 0xE6A054, 0xFBD592, 0xFFF3CF), np.round((g * BR[f] + t.noise(10, 10, 3) * .05) * 18) / 18)
        t.rawm[:] = True
        t.keep[:] = True
        fr.append(t)
    film(fr, P + 'marukami_lit', 5, False)
    sukashi().save(P + 'sukashi')

    chouchin(o)
    wood = dict(tool='axe', sound='wood', hardness=.8, map='wood', fire=[5, 20], fuel=200)
    iron = dict(tool='pickaxe', sound='metal', hardness=1.5, map='gray')
    stone = dict(tool='pickaxe', sound='stone', hardness=1.8, map='stone')
    lamp(o, 'andon', '行灯', 'Andon Lamp', andon, '座敷の床に置く。すすきと笹の絵', 14, [], boxes=[[3, 0, 3, 13, 15, 13]], disp=(1.02, -.2), **wood)
    lamp(o, 'andon_maru', '丸行灯', 'Round Andon Lamp', andon_maru, '寝間・茶室', 13, [], boxes=[[3, 0, 3, 13, 15.6, 13]], disp=(1.0, -.2), **wood)
    lamp(o, 'roji_andon', '露地行灯', 'Garden Path Lamp', roji, '庭・茶室の足元。板屋根つき', 13, [], boxes=[[3, 0, 2, 13, 15, 14]], disp=(1.0, .4), **wood)
    lamp(o, 'shokudai', '燭台', 'Iron Candle Stand', shokudai, '広間・寺・舞台の両脇', 12, [[8, 14.6, 8]], boxes=[[4, 0, 4, 12, 13, 12]], disp=(1.05, .2), **iron)
    lamp(o, 'teshoku', '手燭', 'Hand Candlestick', teshoku, '文机・棚の上', 10, [[8, 6, 8]], boxes=[[4.5, 0, 4.5, 11.5, 5, 15]], disp=(1.5, 4.5), **iron)
    lamp(o, 'kagaribi', '篝火', 'Kagaribi Brazier', kagaribi, '門前・砦・水辺。丈2。触れると熱い', 15, [[8, 28, 8]], height=2, boxes=[[3, 0, 3, 13, 16, 13]], boxes_1=[[2, 0, 2, 14, 9, 14]], disp=(.56, -8), smoke=True, hot=True, **iron)
    lamp(o, 'takibi', '焚き火', 'Campfire Ring', takibi, '広場・野営・砦の庭。上に乗ると熱い', 15, [[8, 13, 8]], boxes=[[1, 0, 1, 15, 7, 15]], disp=(.85, -1), smoke=True, hot=True, tool='axe', sound='wood', hardness=1.2, map='podzol')
    lamp(o, 'irori', '囲炉裏', 'Sunken Hearth', irori, '床を1つ切って落とし込む。上の面が床と揃う。真上に自在鉤を', 13, [[8, 15, 8]], boxes=[[0, 0, 0, 16, 11, 16], [0, 11, 0, 16, 16, 2.2], [0, 11, 13.8, 16, 16, 16], [0, 11, 2.2, 2.2, 16, 13.8], [13.8, 11, 2.2, 16, 16, 13.8]], disp=(.80, 0), hot=True, **{**wood, 'hardness': 1.6, 'fire': None})
    for id, ja, en, kama, use in (('jizaikagi', '自在鉤の竹', 'Hearth Hook Pole', False, '囲炉裏の真上。梁から下へつなげる'), ('tetsubin', '自在鉤と鉄瓶', 'Hearth Hook and Kettle', True, '自在鉤の竹のいちばん下に掛ける。湯の沸いた鉄瓶')):
        o.block(id, ja, en, 'facing', use=use, states='facing waterlogged', boxes=[[6.5, 0, 6.5, 9.5, 16, 9.5]] if not kama else [[3.5, 0, 3.5, 12.5, 14, 12.5]], open=True, no_collision=not kama, **{**(iron if kama else wood)})
        o.put(_path(P + id), jizai(kama).json(), True)
        o.variants(id, {f'facing={f}': v(P + id, y) for f, y in TURN.items()})
        item(o, id, P + id, show(1.0, 0, 30))
    lamp(o, 'tsuji_andon', '辻行灯', 'Street Lamp', tsuji, '通りの角・橋のたもと。丈3', 15, [], height=3, boxes=[[4, 0, 4, 12, 3, 12], [6.3, 3, 6.3, 9.7, 16, 9.7]], boxes_1=[[6.3, 0, 6.3, 9.7, 13, 9.7], [3, 13, 3, 13, 16, 13]],
         boxes_2=[[3, 0, 3, 13, 9, 13], [0, 9, 0, 16, 13, 16]], disp=(.36, -17), **{**wood, 'hardness': 1.6})
    n = lamp(o, 'tsuridourou', '釣灯籠', 'Hanging Bronze Lantern', tsuri, '社の軒・回廊。壁にも床にも付く', 14, [], mount=tsuri_mount, boxes=[[2.5, .4, 2.5, 13.5, 16, 13.5]], boxes_wall=[[2.5, .4, 2.5, 13.5, 16, 13.5], [6, 10, 13, 10, 16, 16]], disp=(1.05, 0), **{**iron, 'map': 'teal'})
    mp = []
    for a in ('ceiling', 'wall'):
        o.put(_path(f'{P}tsuridourou/{a}'), tsuri_mount(a).json(), True)
    for f, y in TURN.items():
        mp += [{'when': {'facing': f, 'lit': B(l)}, 'apply': v(n[l, 0][0], y)} for l in (False, True)] + [{'when': {'facing': f, 'face': a}, 'apply': v(f'{P}tsuridourou/{a}', y)} for a in ('ceiling', 'wall')]
    o.state('tsuridourou', {'multipart': mp})
    for id, ja, en, fn, use, h, bx, d in (
            ('kasuga_dourou', '春日灯籠', 'Kasuga Stone Lantern', kasuga, '参道の両脇。丈2', 2, dict(boxes=[[1, 0, 1, 15, 4, 15], [5, 4, 5, 11, 14, 11], [2.5, 14, 2.5, 13.5, 16, 13.5]], boxes_1=[[3.5, 0, 3.5, 12.5, 8, 12.5], [0, 8, 0, 16, 13, 16], [6, 13, 6, 10, 16, 10]]), (.55, -8.2)),
            ('yukimi_dourou', '雪見灯籠', 'Snow-Viewing Lantern', yukimi, '池のほとり', 1, dict(boxes=[[2, 0, 2, 14, 10, 14], [0, 10, 0, 16, 14, 16]]), (.98, -.2)),
            ('oki_dourou', '置灯籠', 'Garden Stone Lantern', oki, '飛び石の脇・坪庭', 1, dict(boxes=[[2.4, 0, 2.8, 13.6, 2, 13.2], [4.5, 2, 4.5, 11.5, 8, 11.5], [2.3, 8, 2.3, 13.7, 14, 13.7]]), (1.1, .8))):
        lamp(o, id, ja, en, fn, use, 13, [], height=h, disp=d, stones=True, btags=['ninkai:ishidourou'], **bx, **stone)
    W, S, PA, TO, I = '#minecraft:planks', 'minecraft:stick', 'minecraft:paper', 'minecraft:torch', 'minecraft:iron_nugget'
    o.shaped('andon', 2, ['SSS', 'PTP', 'SWS'], S=S, P=PA, T=TO, W=W)
    o.shapeless('andon_maru', 1, ['andon'])
    o.shapeless('andon', 1, ['andon_maru'], name='andon_kara_maru')
    o.shaped('roji_andon', 2, ['WWW', 'PTP', 'S S'], S=S, P=PA, T=TO, W=W)
    o.shaped('shokudai', 1, ['C', 'I', 'I'], C='#minecraft:candles', I=I)
    o.shaped('teshoku', 1, ['C ', 'II'], C='#minecraft:candles', I=I)
    o.shaped('irori', 1, ['WCW', 'BBB'], W='#minecraft:planks', C='minecraft:campfire', B='minecraft:brick')
    o.shaped('jizaikagi', 2, ['B', 'S', 'B'], B='minecraft:bamboo', S='minecraft:string')
    o.shaped('tetsubin', 1, [' S ', 'IBI', 'III'], S='minecraft:string', B='minecraft:bamboo', I=I)
    o.shaped('takibi', 1, [' S ', 'LCL', 'III'], C='minecraft:campfire', I='minecraft:cobblestone', S=S, L='#minecraft:logs')
    o.shaped('kagaribi', 1, ['ICI', 'III', 'S S'], C='minecraft:campfire', I=I, S=S)
    o.shaped('tsuji_andon', 1, ['A', 'L', 'K'], A='andon', L='#minecraft:logs', K='minecraft:stone')
    o.shaped('tsuridourou', 2, [' C ', 'CTC', ' C '], C='minecraft:copper_ingot', T=TO)
    st = 'minecraft:stone'
    o.shaped('kasuga_dourou', 1, ['SSS', 'STS', ' S '], S=st, T=TO)
    o.shaped('yukimi_dourou', 1, ['SSS', 'STS', 'S S'], S=st, T=TO)
    o.shaped('oki_dourou', 1, ['SSS', 'STS'], S=st, T=TO)
    for i in ('kasuga_dourou', 'yukimi_dourou', 'oki_dourou'):
        o.cut(i, 1, 'ninkai:mikage' if False else 'minecraft:stone') if False else None
    o.say('tag.item.ninkai.akari', '灯り', 'Japanese Lamps')
    for s, ja, en in (('', '提灯', 'Paper Lanterns'), ('_ko', '小提灯', 'Small Paper Lanterns'), ('_dai', '丸提灯', 'Round Paper Lanterns')):
        o.say('tag.item.ninkai.chouchin' + s, ja, en)
