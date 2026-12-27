"""化身の衣の絵。1体につき 1024x1024 の色の絵と、素材の絵（赤=金の照り 緑=中の力で光る 青=布の透け）を1枚ずつ書き出す。

    python3 tools/nk/content/keshin_nui.py [hiougi …] [--view 出力先]

割り付け（client/keshin/Nui.java の Kire と同じ。片方だけ変えないこと）:
  胴   x 0-1024   y 0-512     左端が前の合わせ、中央が背。上が襟、下が裾
  袖   x 0-512    y 512-896   左が肩、右が袖口。縦は 上の折り目 → 前 → 袖の底 → 後ろ → 上の折り目
  裳   x 512-1024 y 512-768   上が腰、下が引く裾
  裏   x 512-768  y 768-896   裏地（くり返し）
  帯   x 768-1024 y 768-832   帯    x 768-1024 y 832-864 襟    x 768-1024 y 864-896 紐
  垂れ x 0-256    y 896-1024  帯の垂れ（横が長さ）    x 256-512 y 896-1024 結び
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../../..'))
OUT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/textures/keshin')
SS = 3


def rgb(h):
    return np.array([(h >> 16 & 255), (h >> 8 & 255), (h & 255)], float) / 255


def smooth(a, b, x):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def vnoise(w, h, px, py, seed, wrap=False):
    """w×h の値ノイズ -1..1。wrap で横がつながる"""
    nx, ny = max(2, int(round(w / px))), int(h / py) + 4
    g = np.random.default_rng(seed).uniform(-1, 1, (ny, nx if wrap else nx + 4))
    y, x = np.mgrid[0:h, 0:w]
    x = (x + .5) / w * nx if wrap else (x + .5) / px + .37
    y = (y + .5) / py + .61
    i, j = x.astype(int), y.astype(int)
    u, v = x - i, y - j
    u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
    a, b = (i % g.shape[1], (i + 1) % g.shape[1]) if wrap else (i, i + 1)
    return (g[j, a] * (1 - u) + g[j, b] * u) * (1 - v) + (g[j + 1, a] * (1 - u) + g[j + 1, b] * u) * v


class Cloth:
    """絵の具を重ねる1枚。col=色 mat=素材（金・光・透け）"""

    def __init__(self, w, h, silk=.62, wrap=False):
        self.w, self.h, self.wrap = w, h, wrap
        self.col = np.zeros((h, w, 3))
        self.mat = np.zeros((h, w, 3))
        self.mat[..., 2] = silk
        self.Y, self.X = np.mgrid[0:h, 0:w] + .5

    def put(self, mask, color, gold=None, glow=None, silk=None):
        m = np.clip(mask, 0, 1)[..., None]
        c = color if isinstance(color, np.ndarray) and color.ndim == 3 else np.broadcast_to(np.asarray(color, float), self.col.shape)
        self.col = self.col * (1 - m) + c * m
        for k, v in enumerate((gold, glow, silk)):
            if v is not None:
                self.mat[..., k] = self.mat[..., k] * (1 - m[..., 0]) + v * m[..., 0]

    def shade(self, amount):
        self.col = np.clip(self.col * (1 + amount[..., None]), 0, 1)

    def ramp(self, t, stops):
        xs = [s[0] for s in stops]
        return np.stack([np.interp(t, xs, [rgb(s[1])[k] for s in stops]) for k in range(3)], -1)

    def poly(self, polys, lines=(), width=0.0):
        """多角形（とその輪郭線）の覆い。横がつながる布では、はみ出しを反対側へ回す"""
        im = Image.new('L', (self.w * SS, self.h * SS), 0)
        d = ImageDraw.Draw(im)
        for off in ((-self.w, 0, self.w) if self.wrap else (0,)):
            for p in polys:
                q = [((x + off) * SS, y * SS) for x, y in p]
                if max(x for x, _ in q) < 0 or min(x for x, _ in q) > self.w * SS:
                    continue
                d.polygon(q, fill=255)
            for p in lines:
                q = [((x + off) * SS, y * SS) for x, y in p]
                if max(x for x, _ in q) < 0 or min(x for x, _ in q) > self.w * SS:
                    continue
                d.line(q, fill=255, width=max(1, int(round(width * SS))), joint='curve')
        return np.asarray(im.resize((self.w, self.h), Image.BOX), float) / 255


# ---- 文様 --------------------------------------------------------------------
def bez(p, n=14):
    """制御点 4 つずつの曲線をつないだ折れ線"""
    out = []
    p = [np.asarray(q, float) for q in p]
    for i in range(0, len(p) - 1, 3):
        a, b, c, d = p[i:i + 4]
        for t in np.linspace(0, 1, n, endpoint=False):
            out.append(a * (1 - t) ** 3 + 3 * b * t * (1 - t) ** 2 + 3 * c * t * t * (1 - t) + d * t ** 3)
    out.append(p[-1])
    return out


def tongue(x, y, h, w, lean, curl):
    """炎の舌。(x,y)=根元の中央、h=高さ、w=幅の半分、lean=先の流れ、curl=先の巻き（左右の符号は lean と同じ）"""
    s = 1 if lean >= 0 else -1
    tip = (x + lean + s * curl * .55, y - h + curl * .30)
    left = bez([(x - w, y), (x - w * 1.15, y - h * .34), (x - w * .15 + lean * .10, y - h * .52), (x + lean * .55 - s * w * .20, y - h * .86),
                (x + lean * .75, y - h * 1.02), (x + lean + s * curl * .35, y - h * 1.02), tip])
    right = bez([tip, (x + lean + s * curl * .10, y - h + curl * .12), (x + lean * .90 + w * .10, y - h * .84), (x + lean * .62 + w * .42, y - h * .62),
                 (x + w * .55 + lean * .2, y - h * .40), (x + w * 1.25, y - h * .30), (x + w, y)])
    return left + right


def flames(c, y0, tall, wide, n, seed, lean=.55, jitter=.5):
    """裾から立つ炎の群れ。戻り値は多角形の並び"""
    r = np.random.default_rng(seed)
    out = []
    for i in range(n):
        x = (i + .5 + r.uniform(-.25, .25)) * c.w / n
        k = r.uniform(1 - jitter, 1 + jitter * .5)
        s = 1 if r.random() < .5 + .35 * math.sin(i * 1.7 + seed) else -1
        out.append(tongue(x, y0, tall * k, wide * r.uniform(.75, 1.2), s * wide * lean * r.uniform(.6, 1.5), wide * r.uniform(.35, .7)))
        if r.random() < .8:  # 脇に小さな舌
            out.append(tongue(x + s * wide * 1.0, y0, tall * k * .48, wide * .55, s * wide * .5, wide * .3))
    return out


def closed(polys):
    return [list(p) + [p[0]] for p in polys]


def fan_shape(cx, cy, r0, r1, rot, spread, n):
    """扇面の外形と骨の線"""
    a = np.radians(np.linspace(rot - spread / 2, rot + spread / 2, 40))
    outer = [(cx + math.sin(q) * r1, cy - math.cos(q) * r1) for q in a]
    inner = [(cx + math.sin(q) * r0, cy - math.cos(q) * r0) for q in a[::-1]]
    ribs = [[(cx, cy), (cx + math.sin(q) * r1, cy - math.cos(q) * r1)] for q in np.radians(np.linspace(rot - spread / 2, rot + spread / 2, n))]
    return outer + inner, ribs


def fan(c, cx, cy, r, rot, spread=130, n=11, paper=None, rib=0x1a0d10, gold=0xe2ad45, art=None):
    """開いた扇をひとつ置く"""
    r0 = r * .44
    sheet, ribs = fan_shape(cx, cy, r0, r, rot, spread, n)
    hold = [[(cx, cy)] + [(cx + math.sin(q) * r0 * 1.05, cy - math.cos(q) * r0 * 1.05) for q in np.radians(np.linspace(rot - spread / 2, rot + spread / 2, 20))]]
    c.put(c.poly(closed([sheet]) + hold) * 0 + ndimage.gaussian_filter(c.poly([sheet] + hold), r * .035) * .55, rgb(0x2a060a), silk=.15)  # 落ち影
    c.put(c.poly([], ribs, max(1.0, r * .030)), rgb(rib), gold=.15, silk=.1)
    X, Y = c.X - cx, c.Y - cy
    if c.wrap:
        X = (X + c.w / 2) % c.w - c.w / 2
    d, a = np.hypot(X, Y) / r, np.degrees(np.arctan2(X, -Y)) - rot
    m = c.poly([sheet])
    c.put(m, paper if paper is not None else c.ramp(d, [(.44, 0xb5852f), (.7, 0xe7b952), (1, 0xf7df9a)]), gold=.75, glow=0, silk=.1)
    if art:
        art(c, m, d, a, r)
    pleat = np.abs(((a / spread + .5) * (n - 1)) % 1 - .5)
    c.shade(m * (pleat - .25) * .34)
    c.put(m * smooth(.045, .0, np.abs(d - .965) - .010), rgb(rib), gold=.1)
    c.put(c.poly([], [sheet + [sheet[0]]], max(.8, r * .022)), rgb(gold), gold=1, silk=.1)
    c.put(np.clip(1.5 - np.hypot(X, Y) / (r * .045), 0, 1), rgb(0xf6d98a), gold=1)


def clouds(c, y, seed, n=5, color=0xd9a23c, thick=11, spread=26):
    """金の雲（丸い端の横長の帯を重ねる）"""
    r = np.random.default_rng(seed)
    m = np.zeros((c.h, c.w))
    for i in range(n):
        x, w, yy = r.uniform(0, c.w), r.uniform(60, 150), y + r.uniform(-spread, spread)
        for k in range(r.integers(2, 4)):
            ox, oy, ww, t = r.uniform(-40, 40), (k - 1) * thick * 1.25, w * r.uniform(.5, 1), thick * r.uniform(.75, 1.1)
            X = np.abs(((c.X - x - ox) + c.w / 2) % c.w - c.w / 2) if c.wrap else np.abs(c.X - x - ox)
            d = np.hypot(np.maximum(X - ww / 2, 0), c.Y - yy - oy) - t / 2
            m = np.maximum(m, np.clip(.8 - d, 0, 1))
    g = c.ramp(np.clip(.5 + .5 * vnoise(c.w, c.h, 26, 7, seed + 5, c.wrap) + (ndimage.gaussian_filter(m, 3) - .6) * .5, 0, 1), [(0, 0xa8701f), (.5, color), (1, 0xf5d683)])
    c.put(ndimage.gaussian_filter(m, 2.5) * .35, rgb(0x3a080c))
    c.put(m, g, gold=.9, glow=0, silk=.12)
    # 端から散る砂子
    near = ndimage.gaussian_filter(m, 14)
    dots = np.random.default_rng(seed + 9).random((c.h // 2 + 1, c.w // 2 + 1)).repeat(2, 0).repeat(2, 1)[:c.h, :c.w]
    c.put(((dots > .93 - near * .10) & (near > .06) & (m < .1)) * 1.0, rgb(0xe9bd5c), gold=1)


def scales(c, size, amount=.05):
    """地紋: 扇を鱗のように並べた織り"""
    s = size
    row = np.floor(c.Y / (s * .5))
    best = np.zeros((c.h, c.w))
    done = np.zeros((c.h, c.w), bool)
    for k in (0, -1):
        ry = (row + k + 1) * s * .5
        x = (c.X + ((row + k) % 2) * s * .5) % s - s / 2
        d = np.hypot(x, c.Y - ry - s * .5 * 0) / (s * .5)
        an = np.degrees(np.arctan2(x, ry - c.Y + 1e-6))
        inside = (d < 1.0) & ~done
        v = (np.abs(d - .92) < .06) * 1.0 + (np.abs(d - .62) < .04) * .7 + ((np.abs((an / 15) % 1 - .5) < .10) & (d < .92)) * .55
        best[inside] = v[inside]
        done |= inside
    c.shade(best * amount - amount * .4)


def weave(c, seed, amount=.035):
    """絹の織りの筋と、筆のむら"""
    n = vnoise(c.w, c.h, 2.2, 24, seed, c.wrap) * .5 + vnoise(c.w, c.h, 40, 34, seed + 1, c.wrap) * .8 + vnoise(c.w, c.h, 11, 60, seed + 2, c.wrap) * .5
    c.shade(n * amount)


def fire_layers(c, y0, tall, wide, seed, tones=((0x84121a, 0xc98a2e), (0xb3231b, 0xe7a93f), (0xe8561f, 0xffd071), (0xffb23c, 0xfff0b4)), counts=(9, 11, 13, 17)):
    """重ねた炎。奥から手前へ低く明るく。それぞれ金の細い線で縁を取り、中に一筋の照り"""
    for k, ((fill, line), n) in enumerate(zip(tones, counts)):
        t = tall * (1 - k * .21)
        p = flames(c, y0 + 4, t, wide * (1.15 - k * .14), n, seed + k * 13)
        m = c.poly(p)
        g = smooth(y0 - t * 1.1, y0, c.Y)
        body = rgb(fill) * (.80 + .35 * g)[..., None]
        c.put(ndimage.gaussian_filter(m, 3) * .4, rgb(0x2a0508))
        c.put(m, np.clip(body, 0, 1), gold=.0, glow=.10 + .22 * k, silk=.5)
        inner = [[(np.asarray(q) * .82 + np.asarray([sum(x for x, _ in s) / len(s), y0]) * .18) for q in s] for s in p]
        c.put(m * c.poly([], closed(inner), .9) * .55, rgb(line), gold=.3)
        c.put(c.poly([], closed(p), 1.5), rgb(line), gold=.95, silk=.1)


# ---- 緋扇 --------------------------------------------------------------------
def fan_fire(c, m, d, a, r):
    """扇面の絵: 金地に燃え立つ炎"""
    k = np.sin(np.radians(a * 7.5)) * .5 + np.sin(np.radians(a * 17 + 40)) * .28
    top = .70 + .11 * k + .05 * np.sin(np.radians(a * 40))
    c.put(m * smooth(.02, -.02, d - top - .05), rgb(0xd9481c), gold=.2, glow=.3)
    c.put(m * smooth(.02, -.02, d - top + .03), rgb(0x9c1417), gold=0, glow=.2)
    c.put(m * smooth(.014, .0, np.abs(d - top - .05)), rgb(0x3a080a))


def hiougi():
    # ---- 胴
    b = Cloth(1024, 512, .62, True)
    t = b.Y / b.h + .05 * vnoise(b.w, b.h, 90, 60, 3, True) + .03 * np.sin(b.X / b.w * math.tau * 3)
    b.put(np.ones((b.h, b.w)), b.ramp(t, [(0, 0x24060d), (.16, 0x430a15), (.38, 0x640e19), (.60, 0x7c121b), (.78, 0x92181b), (.92, 0xb52c1a), (1, 0xd8601f)]), glow=0)
    b.mat[..., 1] = .22 * smooth(.70, 1, t)
    b.mat[..., 2] *= .06 + .70 * smooth(.62, .98, t)
    scales(b, 32, .07)
    fire_layers(b, 498, 215, 36, 5, tones=((0x3f0a12, 0xa8762a), (0x5c0c15, 0xd99c3a), (0xd0401b, 0xffc45e), (0xffa632, 0xfff0b4)))
    clouds(b, 150, 8, 9, spread=40)
    clouds(b, 262, 21, 5, spread=20, thick=8)
    # 背の大きな扇と、散らした小さな扇
    fan(b, 512, 262, 150, 0, 150, 13, art=fan_fire)
    for x, y, r, q in ((172, 250, 58, -24), (852, 250, 58, 24), (300, 330, 40, 30), (724, 330, 40, -30), (60, 150, 40, 14), (964, 150, 40, -14)):
        fan(b, x, y, r, q, 124, 9, art=fan_fire)
    # 前の合わせ（左右の端）と裾の縁
    for x0 in (0, b.w):
        e = np.abs(b.X - x0)
        b.put(smooth(17, 15.5, e), rgb(0x1a0a0e), silk=.1)
        b.put(smooth(1.2, .2, np.abs(e - 13)), rgb(0xe2ad45), gold=1)
    b.put(smooth(494, 495.5, b.Y), rgb(0x160a10), glow=0, silk=.1)
    b.put(smooth(1.4, .3, np.abs(b.Y - 497)), rgb(0xf2c65e), gold=1)
    weave(b, 40)
    # ---- 袖（y=192 が袖の底）
    s = Cloth(512, 384, .62)
    low = 1 - np.abs(s.Y - 192) / 192                      # 0=上の折り目 1=底
    t = .55 * low + .45 * s.X / s.w + .06 * vnoise(s.w, s.h, 70, 60, 9)
    s.put(np.ones((s.h, s.w)), s.ramp(t, [(0, 0x33070f), (.3, 0x560c17), (.55, 0x7e131b), (.8, 0xa3211b), (1, 0xd25a1f)]))
    s.mat[..., 2] *= .06 + .60 * smooth(.55, .95, t)
    scales(s, 32, .07)
    half = Cloth(512, 192, .62)
    half.col, half.mat = s.col[:192].copy(), s.mat[:192].copy()
    fire_layers(half, 190, 118, 34, 31, counts=(5, 6, 7, 9))
    clouds(half, 52, 13, 4, spread=16)
    fan(half, 262, 112, 74, -8, 138, 11, art=fan_fire)
    fan(half, 420, 84, 42, 20, 124, 9, art=fan_fire)
    fan(half, 110, 92, 34, -26, 124, 9, art=fan_fire)
    s.col[:192], s.mat[:192] = half.col, half.mat
    s.col[192:], s.mat[192:] = half.col[::-1], half.mat[::-1]
    s.put(smooth(478, 480, s.X), rgb(0x1a0a0e), glow=0, silk=.1)
    s.put(smooth(1.6, .4, np.abs(s.X - 482)), rgb(0xf2c65e), gold=1)
    s.put(smooth(1.2, .3, np.abs(s.X - 500)), rgb(0xe2ad45), gold=1)
    s.put(((s.X > 484) & (s.X < 498) & (np.abs(((s.X - 491) / 7) + ((s.Y / 7) % 2 - 1) * np.sign(((s.Y / 14) % 2) - 1)) < .30)) * 1.0, rgb(0xb8862f), gold=.8)
    weave(s, 60)
    # ---- 裳: 扇のように畳まれた深い臙脂の布。折り目だけが金
    m = Cloth(512, 256, .75)
    t = m.Y / m.h
    m.put(np.ones((m.h, m.w)), m.ramp(t, [(0, 0x1a070d), (.35, 0x340a15), (.65, 0x5a0f1a), (.88, 0x8a171c), (1, 0xb52c1c)]))
    m.mat[..., 1] = .20 * smooth(.4, .9, t)
    fire_layers(m, 240, 120, 30, 77, tones=((0x8c161b, 0xd99c3a), (0xdc4c1c, 0xf3cf7a), (0xffac38, 0xfff0b4)), counts=(6, 8, 10))
    p = (m.X / 32) % 1
    m.shade((np.abs(p - .5) - .25) * .5)
    m.put(smooth(1.0, .2, np.abs(p - .5) * 32) * .8, rgb(0xc98f34), gold=.8)
    m.put(smooth(242, 243.5, m.Y), rgb(0x160a10), glow=0, silk=.1)
    m.put(smooth(1.4, .3, np.abs(m.Y - 245)), rgb(0xf2c65e), gold=1)
    weave(m, 80)
    # ---- 裏: 熾火の色に麻の葉
    u = Cloth(256, 128, .9, True)
    u.put(np.ones((128, 256)), u.ramp(.5 + .4 * vnoise(256, 128, 32, 32, 4, True), [(0, 0xd9551b), (.5, 0xf2842a), (1, 0xffb44a)]), glow=.55)
    asanoha(u, 32, rgb(0xffd98a), .45)
    # ---- 帯・襟・紐・垂れ・結び
    o = Cloth(256, 64, .1, True)
    o.put(np.ones((64, 256)), rgb(0x150d12))
    uroko(o, 21.33, rgb(0xd29a38), .95)
    o.put(((o.Y < 5) | (o.Y > 59)) * 1.0, rgb(0xc4231c), silk=.2)
    for y in (6, 58):
        o.put(smooth(1.3, .3, np.abs(o.Y - y)), rgb(0xf2c65e), gold=1)
    o.put(smooth(5.5, 4.5, np.abs(o.Y - 32)), rgb(0xb01a1c), gold=0)
    o.shade(smooth(5.5, 4.5, np.abs(o.Y - 32)) * (((o.X + o.Y * 1.6) % 9 < 3) * -.35))
    weave(o, 5)
    e = Cloth(256, 32, .3, True)
    e.put(np.ones((32, 256)), rgb(0xf6ecd8))
    e.put(((e.Y > 9) & (e.Y < 21)) * 1.0, rgb(0xd8a13c), gold=.9)
    e.put((e.Y >= 21) * 1.0, rgb(0x17090d))
    e.shade(((e.X * .7 + e.Y) % 8 < 1.5) * -.10)
    h = Cloth(256, 32, .3, True)
    h.put(np.ones((32, 256)), rgb(0xc4231c))
    h.shade((((h.X + h.Y * 1.3) % 12) / 12 - .4) * .8)
    h.put(((h.X + h.Y * 1.3) % 24 < 3) * 1.0, rgb(0xe7b552), gold=1)
    v = Cloth(256, 128, .35)
    v.put(np.ones((128, 256)), rgb(0x170c11))
    uroko(v, 32, rgb(0xd29a38), .95)
    v.put(((v.Y < 9) | (v.Y > 119)) * 1.0, rgb(0xc4231c), silk=.3)
    for y in (10, 118):
        v.put(smooth(1.5, .4, np.abs(v.Y - y)), rgb(0xf2c65e), gold=1)
    v.put(smooth(224, 226, v.X), rgb(0xf0a63a), glow=.4)
    v.put(((v.X > 228) & ((v.Y % 6) < 2.6)) * 1.0, rgb(0x8f1717))
    weave(v, 6)
    return b, s, m, u, o, e, h, v


def asanoha(c, size, color, amount):
    """麻の葉"""
    g = np.zeros((c.h, c.w))
    for a in (0, 60, 120):
        q = (c.X * math.cos(math.radians(a)) + c.Y * math.sin(math.radians(a))) / (size / 2)
        g = np.maximum(g, smooth(.10, .03, np.abs((q + .5) % 1 - .5)))
    for a in (30, 90, 150):
        q = (c.X * math.cos(math.radians(a)) + c.Y * math.sin(math.radians(a))) / (size * .866 / 1)
        g = np.maximum(g, smooth(.06, .02, np.abs((q + .5) % 1 - .5)) * .7)
    c.put(g * amount, color, glow=.8)


def uroko(c, size, color, amount):
    """三つ鱗の並び"""
    row = np.floor(c.Y / size)
    x = ((c.X + (row % 2) * size / 2) % size) / size - .5
    y = (c.Y % size) / size
    m = smooth(.0, .06, y * .5 - np.abs(x)) * (y < .97)
    c.put(m * amount, color, gold=.9)
    c.shade(m * (y - .5) * .3)


def ougi_paper(c, art):
    """扇面を開いた帯（横=開く角、縦=上が外の縁）に描き、縁と折り目を足す"""
    art(c)
    for y in (2.5, 253.5):
        c.put(smooth(3.4, 2.2, np.abs(c.Y - y)), rgb(0x150a0e), gold=.1, glow=0, silk=.1)
    c.put(smooth(1.6, .4, np.abs(c.Y - 8)), rgb(0xf6d98a), gold=1)
    c.put(smooth(1.6, .4, np.abs(c.Y - 248)), rgb(0xf6d98a), gold=1)


def hiougi_ougi():
    """表: 金地に、内から噴き上がる炎。裏: 漆の黒に、金だけで描いた炎と火の粉。下段: 骨の漆・要の金具・房"""
    a = Cloth(1024, 256, .35)

    def front(c):
        t = 1 - c.Y / 256
        c.put(np.ones((c.h, c.w)), c.ramp(t + .05 * vnoise(c.w, c.h, 60, 50, 2), [(0, 0xe9571d), (.35, 0xf1922f), (.62, 0xf3c456), (1, 0xffe9a6)]), gold=.45, glow=.10, silk=.45)
        r = np.random.default_rng(4)                       # 金箔の継ぎ目
        for i in range(0, 1024, 64):
            for j in range(0, 256, 64):
                k = r.uniform(-.07, .07)
                c.shade(((c.X >= i) & (c.X < i + 64) & (c.Y >= j) & (c.Y < j + 64)) * k)
        fire_layers(c, 252, 214, 46, 9, tones=((0xf09a2c, 0xfff0b4), (0xe4571c, 0xffd071), (0xb71f19, 0xf3c456), (0x6d0d16, 0xe7a93f)), counts=(8, 10, 12, 17))
        clouds(c, 46, 6, 6, spread=16, color=0xf3cf6a, thick=9)
    ougi_paper(a, front)
    b = Cloth(1024, 256, .12)

    def back(c):
        c.put(np.ones((c.h, c.w)), c.ramp(1 - c.Y / 256 + .06 * vnoise(c.w, c.h, 80, 40, 5), [(0, 0x5a0c14), (.4, 0x240a10), (1, 0x120a10)]), gold=.10, silk=.12)
        for k, (n, tall, w) in enumerate(((7, 206, 1.7), (11, 150, 1.4), (17, 92, 1.2))):
            p = flames(c, 256, tall, 40 - k * 7, n, 60 + k)
            c.put(c.poly(p), rgb((0x2b0a10, 0x6d0f17, 0xb5241a)[k]), gold=.1, glow=.1 * k)
            c.put(c.poly([], closed(p), w), rgb(0xe9b84c), gold=1, silk=.1)
        r = np.random.default_rng(8)
        dots = np.zeros((c.h, c.w))
        for _ in range(170):
            x, y, q = r.uniform(0, 1024), r.uniform(8, 200) ** 1.0, r.uniform(.8, 2.6)
            dots = np.maximum(dots, np.clip(q + .5 - np.hypot(c.X - x, c.Y - y), 0, 1))
        c.put(dots, rgb(0xffd57a), gold=1)
    ougi_paper(b, back)
    k = Cloth(1024, 128, .05)
    k.put(np.ones((128, 1024)), rgb(0x1a0b0f), gold=.35)
    k.put((k.Y < 64) * smooth(.30, .22, np.abs((k.Y / 64) - .5)) * (np.abs(((k.X / 64) % 1) - .5) < .09), rgb(0xe9b84c), gold=1)
    k.put((k.Y < 64) * (smooth(3, 1.5, k.Y) + smooth(61, 62.5, k.Y)), rgb(0xe9b84c), gold=1)
    k.put(((k.Y >= 64) & (k.X < 512)) * 1.0, rgb(0xd9a23c), gold=1)
    k.shade(((k.Y >= 64) & (k.X < 512)) * .25 * np.sin(k.X / 9))
    k.put(((k.Y >= 64) & (k.X >= 512)) * 1.0, rgb(0xc4231c), gold=0, silk=.4)
    k.shade(((k.Y >= 64) & (k.X >= 512)) * (((k.X % 7) < 2.4) * -.35))
    k.put(((k.Y >= 64) & (k.X >= 512) & (k.X < 540)) * 1.0, rgb(0xe9b84c), gold=1)
    return a, b, k


def hiougi_byoubu():
    """焔屏風: 六曲。金箔の地に、六枚を通して燃え上がる炎。上 512 段が表、次の 320 段が裏の唐紙、残りが漆の枠"""
    c = Cloth(1024, 512, .45)
    n = vnoise(1024, 512, 120, 90, 3) * .5 + vnoise(1024, 512, 30, 30, 4) * .3
    leaf = 42.67
    cell = (np.floor(c.X / leaf) * 7.3 + np.floor(c.Y / leaf) * 3.1) % 1.0
    t = np.clip(.55 + .16 * n + .16 * (cell - .5) - .25 * c.Y / 512, 0, 1)
    c.put(np.ones((512, 1024)), c.ramp(t, [(0, 0x7a4a12), (.35, 0xb8801f), (.6, 0xdcae3e), (.85, 0xf2d470), (1, 0xfdf0b0)]), gold=.75)
    seam = np.minimum(np.abs((c.X % leaf) - leaf / 2), np.abs((c.Y % leaf) - leaf / 2))
    c.shade((np.maximum(np.abs(c.X % leaf - leaf / 2), np.abs(c.Y % leaf - leaf / 2)) > leaf / 2 - 1.2) * -.12)
    # 朱の日輪を扇で隠すように。左右へ墨の雲
    d = np.hypot(c.X - 512, c.Y - 176)
    c.put(smooth(104, 102.5, d), rgb(0xb8161a), gold=.05, silk=.6)
    c.put(smooth(2.4, 1.0, np.abs(d - 108)), rgb(0x7a1015), gold=0)
    clouds(c, 92, 5, 7, color=0x4a0d18, thick=12, spread=40)
    clouds(c, 210, 12, 6, color=0x6e1220, thick=9, spread=30)
    fan(c, 512, 236, 118, 0, 148, 13, art=fan_fire)
    for x, y, r, q in ((150, 190, 58, -22), (874, 190, 58, 22), (316, 250, 44, 16), (708, 250, 44, -16)):
        fan(c, x, y, r, q, 126, 9, art=fan_fire)
    fire_layers(c, 512, 330, 58, 91, tones=((0x4c0a14, 0xb8802c), (0x8a121a, 0xd99c3a), (0xc92a1a, 0xf0c25a), (0xf0691f, 0xffdc88), (0xffb843, 0xfff4c4)), counts=(8, 10, 12, 14, 17))
    c.mat[..., 1] = np.maximum(c.mat[..., 1], .35 * smooth(300, 512, c.Y))
    for i in range(7):     # 一枚ごとの縁の錦
        e = np.abs(c.X - i * 1024 / 6)
        c.put(smooth(9, 8, e), rgb(0x2a0a14), gold=0, silk=.05)
        c.put(smooth(1.6, .5, np.abs(e - 9.5)), rgb(0xf2c65e), gold=1)
    for y0 in (0, 512):
        e = np.abs(c.Y - y0)
        c.put(smooth(11, 10, e), rgb(0x2a0a14), gold=0, silk=.05)
        c.put(smooth(1.6, .5, np.abs(e - 11.5)), rgb(0xf2c65e), gold=1)
    b = Cloth(1024, 320, .5)
    b.put(np.ones((320, 1024)), rgb(0x3a0a16))
    scales(b, 32, .12)
    uroko(b, 64, rgb(0x5a121d), .6)
    clouds(b, 70, 44, 8, thick=9, spread=30)
    clouds(b, 262, 51, 8, thick=9, spread=30)
    for x in (256, 768):   # 閉じた屏風の外を飾る、ひと翼に一本の大扇
        fan(b, x, 268, 190, 0, 150, 13, art=fan_fire)
    for i in range(7):
        b.put(smooth(1.6, .5, np.abs(np.abs(b.X - i * 1024 / 6) - 9.5)), rgb(0xf2c65e), gold=1)
    k = Cloth(1024, 192, .05)
    k.put(np.ones((192, 1024)), rgb(0x120a0e), gold=.10)
    k.put((k.Y > 128) * 1.0, k.ramp(np.clip(.5 + .3 * vnoise(1024, 192, 24, 12, 2), 0, 1), [(0, 0x7a4a12), (.5, 0xdcae3e), (1, 0xfdf0b0)]), gold=1)
    return c, b, k


KE = {'hiougi': hiougi}
BYOUBU = {'hiougi': hiougi_byoubu}
OUGI = {'hiougi': hiougi_ougi}


def write(name, parts):
    b, s, m, u, o, e, h, v = parts
    col, mat = np.zeros((1024, 1024, 3)), np.zeros((1024, 1024, 3))
    for c, x, y in ((b, 0, 0), (s, 0, 512), (m, 512, 512), (u, 512, 768), (o, 768, 768), (e, 768, 832), (h, 768, 864), (v, 0, 896), (v, 256, 896)):
        col[y:y + c.h, x:x + c.w], mat[y:y + c.h, x:x + c.w] = c.col, c.mat
    os.makedirs(OUT, exist_ok=True)
    # 段のある絵の具らしい濃淡に揃える（写真のような滑らかな移り変わりを避ける）
    lum = col @ np.array([.3, .59, .11])
    q = np.round(lum * 26) / 26
    col = np.clip(col * ((q + .04) / (lum + .04))[..., None], 0, 1)
    # 襟の合わせ目の内は布が無い。覗くと、誰もいない
    Y, X = np.mgrid[0:1024, 0:1024]
    eri = np.array([(.5, 0), (.42, .05), (.34, .35), (.26, .95), (.185, 1.75), (.125, 2.6), (.08, 3.5), (.04, 4.4), (0, 5.3)])
    row = np.clip(Y / 512 * 17, 0, 5.3)
    u = np.interp(row, eri[:, 1], eri[:, 0])
    f = X / 1024
    hole = (Y < 512) & (Y / 512 * 17 < 5.2) & (np.minimum(f, 1 - f) < u - .004)
    a = Image.fromarray(np.dstack([(col * 255 + .5).astype(np.uint8), np.where(hole, 0, 255).astype(np.uint8)]), 'RGBA')
    a.save(f'{OUT}/{name}_nui.png', optimize=True)
    Image.fromarray((np.round(mat * 15) / 15 * 255).astype(np.uint8)).save(f'{OUT}/{name}_nui_m.png', optimize=True)
    return a


if __name__ == '__main__':
    import keshin_nui_shiki as shiki
    shiki.K = sys.modules['__main__']
    KE.update(shiki.ROBES)
    OUGI.update(shiki.PROPS)
    args = sys.argv[1:]
    view = None
    if '--view' in args:
        i = args.index('--view')
        view = args[i + 1]
        del args[i:i + 2]
    for n in args or KE:
        im = write(n, KE[n]())
        if view:
            im.save(f'{view}/{n}_nui.png')
        if n in OUGI:
            q = OUGI[n]()
            for what, tail in ((0, ''), (1, '_m')):
                t = np.concatenate([(c.col, c.mat)[what] for c in q], 0)
                im = Image.fromarray((np.clip(t, 0, 1) * 255 + .5).astype(np.uint8))
                im.save(f'{OUT}/{n}_ougi{tail}.png', optimize=True)
                if view and not what:
                    im.save(f'{view}/{n}_ougi.png')
        if n in BYOUBU:
            q = BYOUBU[n]()
            for what, tail in ((0, ''), (1, '_m')):
                im = Image.fromarray((np.clip(np.concatenate([(c.col, c.mat)[what] for c in q], 0), 0, 1) * 255 + .5).astype(np.uint8))
                im.save(f'{OUT}/{n}_byoubu{tail}.png', optimize=True)
                if view and not what:
                    im.save(f'{view}/{n}_byoubu.png')
        print(n, os.path.getsize(f'{OUT}/{n}_nui.png') // 1024, 'KB +', os.path.getsize(f'{OUT}/{n}_nui_m.png') // 1024, 'KB')
