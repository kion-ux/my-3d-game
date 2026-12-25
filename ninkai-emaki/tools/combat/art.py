#!/usr/bin/env python3
"""戦闘まわりの絵を描く: 状態異常アイコン(18x18)、霜、氷、画面の縁。

    tools/dev/heavy.sh python3 tools/combat/art.py [出力先 assets/ninkai/textures]

アイコンは 16 倍の下絵に平塗りの図形を重ね、1マスごとに最も広い色を採る。
ぼかしが入らないので、小さくてもドット絵の締まりが出る。
"""
import math, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw

OUT = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).resolve().parents[2] / "src/main/resources/assets/ninkai/textures")
S, N = 16, 18


def rgb(h):
    return (h >> 16 & 255, h >> 8 & 255, h & 255, 255)


class Icon:
    def __init__(self, outline):
        self.im = Image.new("RGBA", (N * S, N * S), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)
        self.outline = rgb(outline)

    def poly(self, pts, c):
        self.d.polygon([(x * S, y * S) for x, y in pts], fill=rgb(c))

    def line(self, pts, w, c):
        p = [(x * S, y * S) for x, y in pts]
        self.d.line(p, fill=rgb(c), width=int(w * S), joint="curve")
        r = w * S / 2
        for x, y in (p[0], p[-1]):
            self.d.ellipse((x - r, y - r, x + r, y + r), fill=rgb(c))

    def disc(self, x, y, r, c, ry=None):
        ry = ry or r
        self.d.ellipse(((x - r) * S, (y - ry) * S, (x + r) * S, (y + ry) * S), fill=rgb(c) if c is not None else (0, 0, 0, 0))

    def save(self, name):
        a = np.asarray(self.im).reshape(N, S, N, S, 4).transpose(0, 2, 1, 3, 4).reshape(N, N, S * S, 4)
        out = np.zeros((N, N, 4), np.uint8)
        for y in range(N):
            for x in range(N):
                c, n = np.unique(a[y, x], axis=0, return_counts=True)
                solid = c[:, 3] > 0
                if n[solid].sum() < S * S * 0.46:
                    continue
                c, n = c[solid], n[solid]
                out[y, x] = c[n.argmax()]
        # 外周に暗い同系色の縁。真っ黒にはしない
        solid = out[..., 3] > 0
        ring = np.zeros_like(solid)
        for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
            ring |= np.roll(np.roll(np.pad(solid, 1), dy, 0), dx, 1)[1:-1, 1:-1]
        out[ring & ~solid] = self.outline
        p = OUT / "mob_effect" / f"{name}.png"
        p.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(out).save(p)


def drop(i, x, y, r, tones):
    """しずく: 上が尖り、左上に光"""
    dark, mid, lit, white = tones
    def shape(cx, cy, r, c):
        i.poly([(cx, cy - r * 2.15), (cx + r * 0.92, cy - r * 0.35), (cx - r * 0.92, cy - r * 0.35)], c)
        i.disc(cx, cy, r, c)
    shape(x, y, r, dark)
    shape(x - r * 0.12, y - r * 0.10, r * 0.82, mid)
    i.disc(x - r * 0.3, y - r * 0.02, r * 0.48, lit)
    i.disc(x - r * 0.38, y - r * 0.22, r * 0.26, white)


def wet():
    i = Icon(0x0C2A5C)
    drop(i, 7.4, 10.4, 4.3, (0x1D5FB4, 0x2F8BE0, 0x7CC8FA, 0xE8FAFF))
    drop(i, 14.0, 7.6, 1.9, (0x1D5FB4, 0x2F8BE0, 0x7CC8FA, 0xE8FAFF))
    i.line([(3.2, 16.4), (13.6, 16.4)], 0.9, 0x5DB2F2)
    i.save("wet")


def paralysis():
    i = Icon(0x231C6B)
    i.poly([(10.8, 0.8), (3.4, 9.6), (8.2, 9.6), (5.4, 17.2), (14.8, 7.0), (9.8, 7.0), (13.6, 0.8)], 0x6F6CF5)
    i.poly([(10.9, 1.4), (4.9, 8.8), (9.4, 8.8), (7.6, 13.2), (12.6, 7.7), (8.6, 7.7), (12.2, 1.4)], 0xC9D2FF)
    i.poly([(10.9, 1.9), (6.4, 7.7), (8.6, 7.7), (11.6, 1.9)], 0xFFFFFF)
    for x, y, dx, dy in ((2.2, 4.0, 1.6, 1.2), (15.0, 12.4, 1.4, 1.6), (2.6, 13.6, 1.4, -1.0)):
        i.line([(x, y), (x + dx, y + dy)], 0.95, 0x9AA4FF)
    i.save("paralysis")


def chill():
    i = Icon(0x1E4F7A)
    c = 9.0
    for k in range(6):
        a = math.radians(k * 60 + 90)
        ux, uy = math.cos(a), math.sin(a)
        i.line([(c, c), (c + ux * 7.2, c + uy * 7.2)], 1.15, 0x8FE0FA if k % 3 else 0xD8F8FF)
        for s in (-1, 1):
            b = a + s * math.radians(52)
            bx, by = c + ux * 4.4, c + uy * 4.4
            i.line([(bx, by), (bx + math.cos(b) * 2.3, by + math.sin(b) * 2.3)], 0.95, 0x63C2EC)
    i.disc(c, c, 1.5, 0xFFFFFF)
    i.save("chill")


def frozen():
    i = Icon(0x1B4A80)
    def gem(x, top, bottom, w, lean):
        m = top + (bottom - top) * 0.28
        l, r = x - w, x + w
        i.poly([(x + lean, top), (r + lean * .6, m), (r, bottom), (l, bottom), (l + lean * .6, m)], 0x4FA9E6)
        i.poly([(x + lean, top), (x + lean * .6, m + 1), (x, bottom), (l, bottom), (l + lean * .6, m)], 0xA9E8FF)
        i.poly([(x + lean, top), (l + lean * .6, m), (l + lean * .5 + w * .62, m + 1.2)], 0xFFFFFF)
    gem(4.6, 6.4, 16.4, 2.2, -1.6)
    gem(13.6, 7.6, 16.4, 2.1, 1.6)
    gem(9.0, 1.2, 16.6, 3.0, 0.0)
    i.save("frozen")


def bound():
    i = Icon(0x23380F)
    # 絡み合う二筋の蔓と葉
    def vine(ph, c0, c1):
        p = [(9 + math.sin(t * 0.62 + ph) * 4.6, 1.2 + t) for t in np.linspace(0, 15.6, 40)]
        i.line(p, 2.3, c0)
        i.line([(x - 0.45, y - 0.3) for x, y in p], 0.95, c1)
    vine(math.pi, 0x4A7A1E, 0x7BB23A)
    vine(0, 0x5F9A2A, 0xA9DB5C)
    for x, y, s in ((3.4, 6.6, -1), (14.8, 6.2, 1), (14.6, 13.4, 1)):
        i.poly([(x, y), (x + s * 2.6, y - 2.4), (x + s * 2.8, y + 0.6)], 0x8CCB47)
    i.save("bound")


def bleed():
    i = Icon(0x3A0612)
    for k, (x, l) in enumerate(((3.6, 11.5), (8.4, 14.5), (13.2, 11.0))):
        top = 1.6 + k * 0.4
        i.poly([(x + 3.0, top), (x + 1.4, top + l * 0.55), (x - 1.6, top + l), (x - 0.4, top + l * 0.45)], 0xB3131F)
        i.poly([(x + 2.7, top + 0.8), (x + 0.9, top + l * 0.5), (x - 0.9, top + l * 0.8), (x + 0.2, top + l * 0.42)], 0xF0454A)
    drop(i, 13.2, 14.8, 1.8, (0x8E0D1A, 0xC81C28, 0xF0555A, 0xFFC4BE))
    i.save("bleed")


def flame_shape(i, s, c, dy=0.0):
    pts = [(9.4, 0.8), (13.0, 5.6), (13.6, 8.0), (15.0, 6.6), (15.6, 11.2), (13.6, 15.4), (9.2, 17.0), (4.8, 15.6), (2.6, 11.6), (3.4, 7.6), (5.2, 9.0), (5.8, 5.0)]
    i.poly([(9.1 + (x - 9.1) * s, 17.0 + (y - 17.0) * s + dy) for x, y in pts], c)


def scorch():
    i = Icon(0x4E1008)
    flame_shape(i, 1.0, 0xD8361A)
    flame_shape(i, 0.78, 0xFF7A1F, -0.4)
    flame_shape(i, 0.53, 0xFFC23C, -0.8)
    flame_shape(i, 0.28, 0xFFF6C8, -1.2)
    i.save("scorch")


def sealed():
    i = Icon(0x3B2A1C)
    i.poly([(4.2, 1.2), (13.8, 1.2), (13.8, 16.8), (4.2, 16.8)], 0xF1E3C0)
    i.poly([(12.6, 1.2), (13.8, 1.2), (13.8, 16.8), (4.2, 16.8), (4.2, 15.8), (12.6, 15.8)], 0xCFB98C)
    red = 0xC8281E
    i.line([(6.0, 3.6), (11.8, 3.6)], 1.0, red)
    i.disc(8.9, 8.6, 3.1, red)
    i.disc(8.9, 8.6, 1.9, 0xF1E3C0)
    i.disc(8.9, 8.6, 0.9, red)
    i.line([(8.9, 4.4), (8.9, 5.8)], 1.0, red)
    i.line([(8.9, 11.4), (8.9, 14.4)], 1.0, red)
    i.line([(6.4, 13.4), (11.4, 13.4)], 0.95, red)
    i.save("sealed")


def confusion():
    i = Icon(0x3E0A34)
    def spiral(ph, c, w):
        i.line([(9 + math.cos(t * 0.62 + ph) * (0.5 + t * 0.62), 9 + math.sin(t * 0.62 + ph) * (0.5 + t * 0.62)) for t in np.linspace(0, 12.2, 90)], w, c)
    spiral(0, 0xC23A8E, 1.9)
    spiral(math.pi, 0x7A1F6E, 1.9)
    spiral(-0.1, 0xFF9AD0, 0.8)
    i.disc(9, 9, 1.4, 0xFFE3F3)
    i.save("confusion")


def terror():
    i = Icon(0x1A0716)
    eye = lambda k, c: i.poly([(9 - 8 * k, 9.4), (5.4, 9.4 - 5.4 * k), (9.4, 9.4 - 6.4 * k), (13.4, 9.4 - 4.8 * k), (9 + 8 * k, 9.4), (12.8, 9.4 + 4.6 * k), (8.8, 9.4 + 5.4 * k), (5, 9.4 + 4.2 * k)], c)
    eye(1.0, 0x5A1450)
    eye(0.8, 0xE9D9E2)
    i.disc(9.1, 9.3, 3.7, 0xA3142C)
    i.disc(9.1, 9.3, 2.8, 0xE8303A)
    i.poly([(9.1, 5.4), (10.3, 9.3), (9.1, 13.2), (7.9, 9.3)], 0x12030A)
    i.disc(7.6, 7.6, 0.75, 0xFFFFFF)
    for x, dy in ((4.4, 0), (9.0, -0.8), (13.4, 0.2)):
        i.line([(x, 2.8 + dy), (x + (x - 9) * 0.12, 1.4 + dy)], 0.95, 0x8A2A78)
    i.save("terror")


def slumber():
    i = Icon(0x1B1F52)
    i.disc(8.6, 9.6, 7.0, 0xE9C95E)
    i.disc(8.1, 9.2, 6.2, 0xFFEFA6)
    # 欠けた部分をくり抜く
    i.disc(11.6, 7.6, 5.9, None)
    def star(x, y, r, c):
        i.poly([(x, y - r), (x + r * .32, y - r * .32), (x + r, y), (x + r * .32, y + r * .32), (x, y + r), (x - r * .32, y + r * .32), (x - r, y), (x - r * .32, y - r * .32)], c)
    star(12.4, 5.2, 2.9, 0xC9D4FF)
    star(14.6, 11.4, 1.9, 0x98A6F0)
    i.save("slumber")


def stagger():
    i = Icon(0x5A2A08)
    def burst(r0, r1, c, ph=0.0):
        i.poly([(9 + math.cos(a) * (r0 if k % 2 == 0 else r1), 9 + math.sin(a) * (r0 if k % 2 == 0 else r1)) for k in range(16) for a in [k * math.pi / 8 + ph]], c)
    burst(8.4, 3.9, 0xE8761E)
    burst(6.8, 3.2, 0xFFC53A)
    burst(4.4, 2.2, 0xFFFBE0)
    i.line([(9.6, 5.4), (8.2, 8.0), (10.2, 9.4), (8.6, 12.4)], 0.95, 0x7A3208)
    i.save("stagger")


def exhaust():
    i = Icon(0x2B211B)
    # 燃え尽きた蝋燭
    i.poly([(5.6, 9.4), (12.4, 9.4), (12.4, 16.6), (5.6, 16.6)], 0xC9B79A)
    i.poly([(5.6, 9.4), (8.6, 9.4), (8.6, 16.6), (5.6, 16.6)], 0xEFE2C6)
    i.poly([(5.6, 9.4), (12.4, 9.4), (12.4, 11.2), (11.2, 12.8), (10.2, 11.2), (8.2, 11.2), (7.2, 13.6), (5.6, 11.4)], 0xFFF6E0)
    i.line([(9, 9.2), (9, 7.6)], 1.0, 0x4A3528)
    i.disc(9, 7.4, 0.75, 0xE8622A)
    i.line([(9.2, 6.2), (10.8, 4.8), (8.2, 3.2), (9.8, 1.4)], 1.0, 0x9A948E)
    i.poly([(3.2, 15.4), (14.8, 15.4), (13.4, 17.2), (4.6, 17.2)], 0x8A6A3C)
    i.poly([(3.2, 15.4), (14.8, 15.4), (14.3, 16.1), (3.7, 16.1)], 0xC39A58)
    i.save("exhaust")


# ---------------------------------------------------------------- 霜と氷

def sumizomi():
    """墨染み: 垂れる墨の染みと、紙の白の照り"""
    i = Icon(0xC9BCA2)
    for x, y, r in ((9, 6.4, 4.6), (4.6, 7.4, 2.8), (13.6, 7.2, 3.0)):
        i.disc(x, y, r, 0x17151D)
    for x, l, r in ((4.4, 12.2, 1.2), (8.0, 15.6, 1.5), (11.2, 11.6, 1.0), (14.0, 13.6, 1.2)):
        i.poly([(x - r, 6.5), (x + r, 6.5), (x + r * .7, l), (x - r * .7, l)], 0x17151D)
        i.disc(x, l, r, 0x17151D)
    i.disc(8.6, 6.0, 2.6, 0x37333E)
    i.line([(6.0, 4.2), (8.4, 3.2)], 1.0, 0xEDE5D6)
    i.save("sumizomi")


def fbm(n, seed, base=4, octaves=4):
    """継ぎ目の無い雲模様 0..1"""
    r = np.random.default_rng(seed)
    out, amp, total = np.zeros((n, n)), 1.0, 0.0
    for o in range(octaves):
        f = base * 2 ** o
        if f > n:
            break
        g = r.random((f, f))
        t = np.arange(n) * f / n
        i0 = t.astype(int)
        k = t - i0
        k = k * k * (3 - 2 * k)
        i1 = (i0 + 1) % f
        a = g[i0][:, i0] * (1 - k) + g[i0][:, i1] * k
        b = g[i1][:, i0] * (1 - k) + g[i1][:, i1] * k
        out += (a * (1 - k[:, None]) + b * k[:, None]) * amp
        total += amp
        amp *= 0.5
    return out / total


def ferns(n, seed, count, size):
    """窓霜のような羽状の結晶。0..1 の濃さ、上下左右でつながる"""
    r = np.random.default_rng(seed)
    a = np.zeros((n, n))
    def dot(x, y, v):
        xi, yi = int(round(x)) % n, int(round(y)) % n
        a[yi, xi] = max(a[yi, xi], v)
    for _ in range(count):
        x, y, ang = r.random() * n, r.random() * n, r.random() * 6.28
        l = size * (0.6 + r.random() * 0.8)
        bend = (r.random() - 0.5) * 0.05
        for s in range(int(l)):
            k = s / l
            ang += bend
            x += math.cos(ang)
            y += math.sin(ang)
            dot(x, y, 1.0 - k * 0.35)
            if s % 3 == 1:
                for side in (-1, 1):
                    b = ang + side * 1.05
                    for j in range(1, int((1 - k) * l * 0.42) + 1):
                        dot(x + math.cos(b) * j, y + math.sin(b) * j, 0.85 - j / l * 1.2)
    return a


def sumi():
    """墨染みの体に重ねる、伝い落ちる墨。人の形の展開図に合わせ、面の上の縁から筋が垂れる。5段で足もとまで届く"""
    n = 64
    r = np.random.default_rng(41)
    koi, teri, usu = (np.array(rgb(c), np.uint8)[:3] for c in (0x0F0E14, 0x4C4856, 0x3A3743))
    # (上の面の始まり, 側面の始まり, 側面の終わり)
    bands = ((0, 8, 16), (16, 20, 32), (32, 36, 48), (48, 52, 64))
    reach = np.zeros((4, n))
    for b in range(4):
        x = 0
        while x < n:
            w = int(r.integers(1, 4))
            reach[b, x:x + w] = r.choice((.25, .5, .8, 1.25), p=(.24, .26, .28, .22)) * r.uniform(.8, 1.15)
            x += w
            if r.random() < .45:
                reach[b, x:x + 1] = r.uniform(.05, .2)
                x += 1
    speck, pool = r.random((n, n)), fbm(n, 12, 10, 3)
    pool = np.argsort(np.argsort(pool, None)).reshape(n, n) / n / n   # 頭と肩の上の溜まり
    for stage in range(5):
        k = (.22, .45, .68, .88, 1.05)[stage]
        im = np.zeros((n, n, 4), np.uint8)
        for b, (t, y0, y1) in enumerate(bands):
            for y in range(t, y0):
                on = pool[y] < .35 + .6 * k
                im[y, on] = [*koi, 236]
            for x in range(n):
                end = y0 + reach[b, x] * k * (y1 - y0)
                for y in range(y0, y1):
                    if y + .5 < end:
                        # 筋の左の縁だけ濡れて光る
                        lit = x > 0 and reach[b, x - 1] * k * (y1 - y0) + y0 < y and speck[y, x] < .55
                        im[y, x] = [*(teri if lit else koi), 240]
                    elif y - .5 < end:
                        im[y, x] = [*usu, 150]
                    elif speck[y, x] < .035 * (1 + stage):
                        im[y, x] = [*koi, 225]
        save(im, f"combat/sumi_{stage}.png")


def frost():
    """体に重ねる霜。3段階で覆う面積が広がる。色は青→白の4段"""
    n = 64
    tones = np.array([rgb(0x6FB6E6), rgb(0xA3DCF7), rgb(0xD2F2FF), rgb(0xFFFFFF)], np.uint8)
    base, fern = fbm(n, 5, 8, 3), ferns(n, 9, 26, 13)
    for level, (cover, ferny) in enumerate(((0.36, 0.55), (0.62, 0.8), (1.2, 1.0))):
        v = np.clip((cover - base) * 3.2, 0, 1)
        v = np.maximum(v * 0.72, fern * ferny * (base < cover + 0.18))
        edge = np.clip(v + (fbm(n, 21, 16, 2) - 0.5) * 0.25, 0, 1)
        idx = np.clip((edge * 4).astype(int), 0, 3)
        im = tones[idx].copy()
        alpha = np.select([edge > 0.62, edge > 0.36, edge > 0.16], [235, 190, 110], 0)
        if level == 2:
            alpha = np.maximum(alpha, 150)
        im[..., 3] = alpha
        save(im, f"combat/frost_{level}.png")


def ice():
    """氷塊の面。大きな帯状の映り込みと、数本の割れ目"""
    n = 32
    y, x = np.mgrid[0:n, 0:n]
    band = (np.sin((x + y * 0.5) * 2 * math.pi / 16) + np.sin((x * 2 + y) * 2 * math.pi / 32 + 1)) * 0.25 + 0.5
    v = np.clip(band * 0.6 + fbm(n, 3, 4, 3) * 0.5, 0, 1)
    tones = np.array([rgb(0x7FC4F0), rgb(0xA9DEFA), rgb(0xCFF0FF), rgb(0xF2FCFF)], np.uint8)
    im = tones[np.clip((v * 4).astype(int), 0, 3)].copy()
    im[..., 3] = np.array([150, 170, 205, 240])[np.clip((v * 4).astype(int), 0, 3)]
    crack = ferns(n, 14, 4, 13) > 0.8
    im[crack] = (255, 255, 255, 250)
    save(im, "combat/ice.png")


def screen():
    """画面の縁。霜は外から内へ羽状に伸び、もう1枚は無地のなだらかな縁（色はコードで掛ける）"""
    w, h = 256, 144
    y, x = np.mgrid[0:h, 0:w]
    dx, dy = np.abs(x - (w - 1) / 2) / (w / 2), np.abs(y - (h - 1) / 2) / (h / 2)
    edge = np.power(np.power(dx, 3.2) + np.power(dy, 3.2), 1 / 3.2)
    a = np.clip((edge - 0.55) / 0.5, 0, 1) ** 1.6
    im = np.zeros((h, w, 4), np.uint8)
    im[..., :3] = 255
    im[..., 3] = (a * 235).astype(np.uint8)
    save(im, "combat/screen_edge.png")

    r = np.random.default_rng(4)
    grow = np.zeros((h, w))
    def dot(px, py, v):
        xi, yi = int(round(px)), int(round(py))
        if 0 <= xi < w and 0 <= yi < h:
            grow[yi, xi] = max(grow[yi, xi], v)
    for _ in range(120):
        t = r.random() * 2 * (w + h)
        if t < w: px, py = t, 0
        elif t < w + h: px, py = w, t - w
        elif t < 2 * w + h: px, py = t - w - h, h
        else: px, py = 0, t - 2 * w - h
        ang = math.atan2(h / 2 - py, w / 2 - px) + (r.random() - 0.5) * 1.3
        l, bend = 14 + r.random() * 30, (r.random() - 0.5) * 0.04
        for s in range(int(l)):
            k = s / l
            ang += bend
            px += math.cos(ang)
            py += math.sin(ang)
            dot(px, py, 1 - k * 0.7)
            if s % 3 == 1:
                for side in (-1, 1):
                    b = ang + side * 1.05
                    for j in range(1, int((1 - k) * l * 0.4) + 1):
                        dot(px + math.cos(b) * j, py + math.sin(b) * j, (0.8 - k * 0.5) * (1 - j / l))
    noise = fbm(256, 8, 8, 4)[:h]
    haze = np.clip((edge - 0.62 + (noise - 0.5) * 0.35) / 0.42, 0, 1)
    v = np.clip(haze * 0.85 + grow * np.clip((edge - 0.35) * 2.2, 0, 1) * 0.65, 0, 1)
    lo, hi = np.array([150, 205, 238]), np.array([250, 254, 255])
    im = np.zeros((h, w, 4), np.uint8)
    k = np.clip(v * 1.15, 0, 1)[..., None]
    im[..., :3] = (lo * (1 - k) + hi * k).astype(np.uint8)
    im[..., 3] = (np.round(v * 10) / 10 * 240).astype(np.uint8)
    save(im, "combat/screen_frost.png")


def save(a, name):
    p = OUT / name
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(a.astype(np.uint8)).save(p)


if __name__ == "__main__":
    for f in (wet, paralysis, chill, frozen, bound, bleed, scorch, sealed, confusion, terror, slumber, stagger, exhaust, sumizomi, sumi, frost, ice, screen):
        f()
