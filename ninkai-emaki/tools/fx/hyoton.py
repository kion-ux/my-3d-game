"""氷遁の絵。R=熱 G=加算 B=侵食順 A=濃さ

    python3 tools/fx/hyoton.py [一覧.png] [名前 …]

霜の羽（shimo_*）と罅（hibi_*）は、B を「育つ順番」にしてある。erode を 1→0 に動かせば、根元から先へ伸びる。
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tiles as TL

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures')
OUT = os.path.join(RES, 'fx')
SHOW = {}


def smooth(t, a, b):
    t = np.clip((t - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def box(v, s):
    n, m = v.shape
    return v.reshape(n // s, s, m // s, s).mean((1, 3))


def save(name, heat, add, order, a, filt='nearest', tile=False):
    h = np.broadcast_to
    a = np.asarray(a, float)
    img = np.stack([h(np.asarray(x, float), a.shape) for x in (heat, add, order, a)], -1)
    img = Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA')
    SHOW[name] = img
    if tile:
        img.save(os.path.join(OUT, 'tile', name + '.png'), optimize=True)
        json.dump({'tile': True, 'mode': 'ramp', 'filter': 'linear'}, open(os.path.join(OUT, 'tile', name + '.json'), 'w'))
        return
    img.save(os.path.join(OUT, name + '.png'), optimize=True)
    json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': filt}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


# ---------------------------------------------------------------- 敷き詰める氷

def koori():
    """氷の厚み。深い青緑の底に、乳白の罅の幕・閉じ込められた泡の列・割れ面の段。B は割れた面ごとの順番なので、erode で欠片の形に欠ける"""
    r = np.random.default_rng(7)
    X, Y = TL.X, TL.Y
    f1, f2, ident, rx, ry = TL.worley(r, 5, .95)
    lv = r.random(200)[ident % 200]
    line = f2 - f1
    haze = TL.norm(TL.fbm(r, 2, 2, 4))
    # 面ごとの明暗と、罅から片側へにじむ白
    base = .20 + .16 * lv + .16 * haze
    veil = np.exp(-np.maximum(line, 0) / .16) * (.35 + .65 * (rx * .8 + ry * .6 > 0)) * (.25 + .75 * smooth(haze, .3, .8))
    g1, g2, *_ = TL.worley(np.random.default_rng(12), 9, .95, X + .02 * TL.fbm(np.random.default_rng(3), 4, 4, 3), Y)
    hair = np.clip(1 - (g2 - g1) / .045, 0, 1) * smooth(TL.norm(TL.fbm(np.random.default_rng(5), 3, 3, 3)), .52, .74)
    edge = np.clip(1 - line / .030, 0, 1)
    heat = base + .30 * veil + .55 * edge * (.4 + .6 * haze) + .34 * hair
    a = .40 + .10 * lv + .52 * veil + .6 * edge + .5 * hair
    # 泡: 縦に並んで昇りながら凍った粒
    for i in range(26):
        x0, y0, k = r.random(), r.random(), r.integers(3, 9)
        for j in range(k):
            x, y, q = x0 + .004 * math.sin(j * 1.7 + i), y0 + j * .021 * (1 + .4 * r.random()), .0032 + .0052 * r.random() * (1 - j / k)
            d = np.hypot((X - x + .5) % 1 - .5, ((Y - y + .5) % 1 - .5) * .62) / q
            ring = np.clip(1.25 - np.abs(d - .72) * 3, 0, 1) * (d < 1.3)
            heat, a = np.maximum(heat, .42 + .42 * ring * (d < 1.3) * np.clip(1.2 - (Y - y) / q * .3, .6, 1.3)) * (d < 1.3) + heat * (d >= 1.3), np.maximum(a, .8 * ring)
    order = np.clip(.10 + .74 * lv + .16 * TL.norm(TL.fbm(r, 6, 6, 3)), .02, 1)
    save('koori', heat, .5 * edge * haze + .25 * hair, order, np.clip(a, 0, 1), tile=True)


# ---------------------------------------------------------------- 霜の羽

class Fern:
    """羽の形に伸びる霜。通った時刻を控えて、育つ順番の絵にする"""

    def __init__(self, n, s, seed):
        self.n, self.s, self.N = n, s, n * s
        self.w = np.zeros((self.N, self.N))
        self.t = np.full((self.N, self.N), 9e9)
        self.r = np.random.default_rng(seed)
        self.y, self.x = np.mgrid[0:self.N, 0:self.N]

    def seg(self, p, q, wide, t0, t1, bright):
        s = self.s
        x0, x1 = int(min(p[0], q[0]) * s - wide * s - 2), int(max(p[0], q[0]) * s + wide * s + 3)
        y0, y1 = int(min(p[1], q[1]) * s - wide * s - 2), int(max(p[1], q[1]) * s + wide * s + 3)
        x0, y0, x1, y1 = max(0, x0), max(0, y0), min(self.N, x1), min(self.N, y1)
        if x0 >= x1 or y0 >= y1:
            return
        x, y = (self.x[y0:y1, x0:x1] + .5) / s, (self.y[y0:y1, x0:x1] + .5) / s
        dx, dy = q[0] - p[0], q[1] - p[1]
        k = np.clip(((x - p[0]) * dx + (y - p[1]) * dy) / (dx * dx + dy * dy + 1e-9), 0, 1)
        d = np.hypot(x - p[0] - k * dx, y - p[1] - k * dy)
        m = np.clip((wide - d) / (wide * .5) + .3, 0, 1) * (d < wide) * bright
        w, t = self.w[y0:y1, x0:x1], self.t[y0:y1, x0:x1]
        t[...] = np.where((m > 0) & (t0 + (t1 - t0) * k < t), t0 + (t1 - t0) * k, t)
        w[...] = np.maximum(w, m)

    def stem(self, p, a, L, wide, t, depth, curl, side0=0):
        """p から向き a へ。左右へ60度の枝を出しながら伸びる"""
        step, x, y, k, n = (5.6, 3.6, 2.4)[min(depth, 2)], p[0], p[1], 0, 0
        while k < L:
            f = k / L
            a += curl * step / L + self.r.normal(0, .03)
            q = (x + math.cos(a) * step, y + math.sin(a) * step)
            w = wide * (1 - .72 * f)
            self.seg((x, y), q, max(.62, w), t, t + step, 1 if depth == 0 else .84 if depth == 1 else .60)
            t += step
            if depth < 2 and f > .03:
                reach = (math.sin(math.pi * min(1, f * 1.12 + .10)) ** .7) * L * (.50 if depth == 0 else .30) * self.r.uniform(.72, 1.1)
                if reach > 3.0:
                    for sd in (1, -1):
                        if depth == 1 and self.r.random() < .18:
                            continue
                        self.stem(q, a + sd * self.r.uniform(.90, 1.10), reach, wide * (.56 if depth == 0 else .6), t, depth + 1, -sd * .28)
            x, y = q
            k += step
            n += 1

    def bake(self, name, T, gap=0.0, haze=.0):
        s = self.s
        w = box(self.w, s)
        t = np.where(self.t > 1e9, np.nan, self.t)
        t = np.nanmin(t.reshape(self.n, s, self.n, s).transpose(0, 2, 1, 3).reshape(self.n, self.n, -1), -1) if False else self._min()
        order = np.clip(1 - .94 * np.clip(t / T, 0, 1), .03, 1)
        a = np.clip(w * 1.35, 0, 1)
        save(name, .42 + .58 * w, .25 + .4 * w, order, np.where(a < .08, 0, a))

    def _min(self):
        s = self.s
        v = self.t.reshape(self.n, s, self.n, s).transpose(0, 2, 1, 3).reshape(self.n, self.n, -1).min(-1)
        for _ in range(3):  # 線の外へ時刻を少し広げておく（縁が欠けないよう）
            p = np.pad(v, 1, mode='edge')
            v = np.minimum(v, np.minimum(np.minimum(p[:-2, 1:-1], p[2:, 1:-1]), np.minimum(p[1:-1, :-2], p[1:-1, 2:])) + 1)
        return v


def shimo():
    """霜の羽: 真ん中から四方へ開く株が3つと、一方へ走る1本"""
    for i, (k, seed) in enumerate(((6, 21), (5, 22), (7, 23))):
        f = Fern(256, 3, seed)
        for j in range(k):
            a = j * 2 * math.pi / k + f.r.uniform(-.25, .25) + i
            f.stem((128, 128), a, f.r.uniform(92, 122), 2.4, 0, 0, f.r.uniform(-.7, .7))
        f.bake(f'shimo_{i + 1}', 126)
    f = Fern(256, 3, 31)
    for dx, L, c, a in ((0, 240, .10, -1.57), (-22, 168, -.45, -1.85), (24, 178, .5, -1.27), (-46, 96, -.6, -2.2), (48, 104, .6, -.95)):
        f.stem((128 + dx * .4, 252), a, L, 2.6, abs(dx) * .7, 0, c)
    f.bake('shimo_hashiri', 255)


# ---------------------------------------------------------------- 雪の結晶

def rikka():
    """六花。どれも違う育ち方の結晶（樹枝・羊歯・角板・星・扇）"""
    n, s = 112, 4
    N = n * s
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    r, a = np.hypot(x, y), np.arctan2(y, x)
    q = np.abs((a / (math.pi / 3)) % 1 - .5) * math.pi / 3  # 1/12 の扇に折る。q=0 が枝の軸
    u, v = r * np.cos(q), r * np.sin(q)
    c30 = math.cos(math.pi / 6)

    def line(u0, v0, ang, L, w):
        du, dv = math.cos(ang), math.sin(ang)
        k = np.clip((u - u0) * du + (v - v0) * dv, 0, L)
        return w * (1 - .45 * k / L) - np.hypot(u - u0 - k * du, v - v0 - k * dv)

    hexa = lambda R: R * c30 - np.maximum(r * np.cos(np.abs((a / (math.pi / 3) + .5) % 1 - .5) * math.pi / 3), 0)
    kinds = [
        # (幹の長さ, 太さ, 枝[(位置, 長さ)], 中の板, 先の板)
        (.96, .030, [(.26, .20), (.40, .34), (.54, .30), (.67, .22), (.79, .14)], .16, 0),
        (.94, .022, [(.14 + .075 * i, .10 + .22 * math.sin(math.pi * (i + 1) / 11)) for i in range(10)], .08, 0),
        (.80, .046, [(.52, .16)], .44, .20),
        (.97, .050, [(.34, .13), (.62, .26)], .24, .11),
        (.92, .034, [(.30, .12), (.46, .22), (.72, .24), (.83, .13)], .30, 0),
    ]
    for i, (L, w, br, plate, tip) in enumerate(kinds):
        d = line(0, 0, 0, L, w)
        for p, l in br:
            d = np.maximum(d, line(p, 0, math.pi / 3, l, w * .72))
            if l > .19:
                d = np.maximum(d, line(p + l * .5 * .5, l * .5 * .866, 0, l * .30, w * .5))
        inner = hexa(plate)
        d2 = np.maximum(d, inner)
        if tip:
            uu, vv = u - L + tip * .4, v
            d2 = np.maximum(d2, tip - np.maximum(np.abs(uu), np.abs(uu) * .5 + np.abs(vv) * c30))
        body = (d2 > 0).astype(float)
        rim = np.clip(1 - d2 / .020, 0, 1) * body
        groove = np.clip(1 - np.abs(d2 - .035) / .010, 0, 1) * (d < 0) * .6 + np.clip(1 - np.abs(inner - plate * .45) / .012, 0, 1) * (inner > 0) * .8
        heat = body * (.44 + .20 * (1 - r)) + .5 * rim + .3 * groove
        al = body * (.62 + .38 * np.maximum(rim, groove)) * np.where((d < 0) & (d2 > 0), .75, 1)
        save(f'rikka_{i + 1}', box(np.clip(heat, 0, 1), s), .35 * box(rim, s), np.clip(1 - box(r, s) * .9, .03, 1), box(al, s))


# ---------------------------------------------------------------- 罅

def hibi():
    """氷に走る罅。中心から折れながら枝分かれし、割れの片側が白くにじむ"""
    for i, seed in enumerate((3, 9)):
        f = Fern(192, 3, 50 + seed)
        r = f.r

        def run(p, a, left, w, t, d):
            while left > 0 and w > .28:
                L = r.uniform(16, 34) * (1 if d == 0 else .8)
                q = (p[0] + math.cos(a) * L, p[1] + math.sin(a) * L)
                f.seg(p, q, w, t, t + L, 1)
                f.seg((p[0] + 1.6, p[1] + 1.2), (q[0] + 1.6, q[1] + 1.2), w * 2.4, t, t + L, .34)
                if r.random() < .75 and d < 2:
                    run(q, a + r.choice((-1, 1)) * r.uniform(.6, 1.05), left * r.uniform(.3, .6), w * .55, t + L, d + 1)
                a += r.uniform(-.24, .24)
                p, t, left, w = q, t + L, left - L, w * .93
        n = 7 + i * 2
        for j in range(n):
            run((96, 96), j * 2 * math.pi / n + r.uniform(-.25, .25), r.uniform(60, 96), 1.7, 0, 0)
        # 割れの輪: 筋と筋のあいだを折れ線で渡す
        for ring in (26, 50, 78):
            a0 = r.uniform(0, 6)
            for j in range(n):
                if r.random() < .62:
                    a, b, k = a0 + j * 2 * math.pi / n, a0 + (j + .9) * 2 * math.pi / n, ring * r.uniform(.85, 1.15)
                    f.seg((96 + math.cos(a) * k, 96 + math.sin(a) * k), (96 + math.cos(b) * k * r.uniform(.9, 1.1), 96 + math.sin(b) * k * r.uniform(.9, 1.1)), .75, ring + 8, ring + 20, .8)
        f.bake(f'hibi_{i + 1}', 100)


# ---------------------------------------------------------------- 空

def gennichi():
    """幻日: 細かな氷の粒が空に作る暈。二重の輪・左右の幻の日・水平の環・日の柱"""
    n, s = 256, 2
    N = n * s
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    y = -y
    r, a = np.hypot(x, y), np.arctan2(y, x)
    R = .52
    d = (r - R) / .030
    ring = np.where(d < 0, np.exp(-(d * 2.2) ** 2), np.exp(-(d * .55) ** 2)) * (.55 + .45 * np.abs(np.sin(a)) ** 2)
    ring2 = np.exp(-((r - .90) / .030) ** 2) * (.25 + .4 * np.clip(np.sin(a), 0, 1) ** 2)
    dog = sum(np.exp(-(((x - sd * R) * sd * (3.0 if True else 1)) ** 2 / .010 * np.where((x - sd * R) * sd > 0, .25, 1) + (y / .055) ** 2)) for sd in (1, -1))
    belt = np.exp(-(y / .012) ** 2) * smooth(1 - np.abs(x), .0, .5) * (np.abs(x) > R * .9) * .5
    pillar = np.exp(-(x / (.018 + .02 * np.abs(y))) ** 2) * smooth(1 - np.abs(y), .05, .9) * .65
    arc = np.exp(-(((r * 0 + np.hypot(x, y - 1.13)) - .61) / .016) ** 2) * (np.abs(x) < .36) * smooth(.36 - np.abs(x), 0, .3) * .6
    v = np.clip(np.maximum.reduce([ring * .75, ring2 * .55, dog, belt, pillar, arc]), 0, 1)
    save('gennichi', box(.30 + .70 * v, s), 1, box(np.clip(v, .03, 1), s), box(v, s), filt='linear')


# ---------------------------------------------------------------- 椿

def tsubaki():
    """椿の花びらの面: 縁ほど明るい紅、根元は濃い。脈が縦に流れる"""
    n, s = 64, 4
    N = n * s
    v, u = (np.mgrid[0:N, 0:N] + .5) / N
    r = np.random.default_rng(4)
    x = u * 2 - 1
    vein = sum(np.exp(-((x - k * .16 * (.3 + v)) / .02) ** 2) for k in range(-5, 6))
    heat = .34 + .30 * (1 - v) + .20 * np.abs(x) ** 2 - .10 * vein * v + .06 * r.random((n, n)).repeat(s, 0).repeat(s, 1)
    save('tsubaki_ben', box(heat, s), 0, np.clip(.2 + .8 * (1 - box(np.hypot(x, v), s) * .7), .03, 1), 1.0 * np.ones((n, n)))


# ---------------------------------------------------------------- 五重塔の氷の面

def touba():
    """五重塔の肌（512x512、明るさだけ）。左上から: 屋根の瓦棒 / 軒裏の垂木 / 組物 / 扉 / 連子窓 / 柱 / 高欄 / 基壇 / 雪 / 縁"""
    S = 512
    L, A = np.full((S, S), .3), np.full((S, S), .7)
    rg = np.random.default_rng(11)
    ice = np.asarray(SHOW['koori'].resize((S, S), Image.LANCZOS), float) / 255 if 'koori' in SHOW else np.zeros((S, S, 4))

    def put(x, y, w, h, f):
        v, u = (np.mgrid[0:h, 0:w] + .5)
        l, a = f(u, v, u / w, v / h, w, h)
        L[y:y + h, x:x + w], A[y:y + h, x:x + w] = l, a

    def frame(u, v, w, h, k=2):
        return np.minimum(np.minimum(u, w - u), np.minimum(v, h - v)) < k

    def roof(u, v, p, q, w, h):  # q=0 が棟側、1 が軒先。瓦棒12本
        t = np.abs(p * 12 % 1 - .5) * 2
        rib = np.clip(1 - t / .46, 0, 1) ** .5
        row = (q * 14 + .15 * (t < .46)) % 1
        l = .22 + .46 * rib * (.75 + .25 * (p * 12 % 1 < .5)) + .16 * (row < .16) - .10 * (row > .84) + .14 * q
        a = .62 + .30 * rib + .2 * (row < .16)
        eave = q > .955
        dot = np.hypot(t / .46, (q - .975) / .022) < 1
        return np.where(eave, np.where(dot, .96, .5), l), np.where(eave, 1, a)

    def under(u, v, p, q, w, h):  # 垂木24本。軒先へ二軒（ふたのき）
        t = np.abs(p * 24 % 1 - .5) * 2
        k = (t < .44) & (q > .06)
        l = np.where(k, .46 + .16 * (t < .18) + .12 * (q > .55), .14 + .06 * q)
        l = np.where(np.abs(q - .55) < .022, .74, l)
        return l, np.where(k, .92, .72)

    def masu(u, v, p, q, w, h):  # 斗と肘木が三段。段ごとにせり出す
        l = np.full(u.shape, .15)
        for j in range(3):
            y0, y1 = j / 3, (j + 1) / 3
            c = (p * 6 + .0) % 1 - .5
            wide = .20 + .13 * (2 - j)
            m = (q >= y0) & (q < y1)
            block = m & (np.abs(c) < wide) & (q - y0 < .20)
            arm = m & (np.abs(c) < wide - .06) & (q - y0 >= .20)
            l = np.where(block, .60 - .06 * j + .22 * (q - y0 < .045), l)
            l = np.where(arm, .36, l)
        return l, np.where(l > .2, .95, .70)

    def door(u, v, p, q, w, h):  # 板唐戸: 二枚、桟と八双金具・鋲
        half = np.abs(p - .5) * 2
        l = np.full(u.shape, .33)
        l = np.where(half < .035, .10, l)
        for y in (.06, .34, .62, .94):
            l = np.where(np.abs(q - y) < .022, .66, l)
        for x in (.12, .52, .92):
            l = np.where(np.abs(half - x) < .035, .60, l)
        for y in (.06, .34, .62, .94):
            for x in (.12, .52, .92):
                l = np.where(np.hypot((half - x) * w * .5, (q - y) * h) < 2.6, .98, l)
        panel = (np.abs(half - .32) < .13) | (np.abs(half - .72) < .13)
        l = np.where(panel & (l < .4), .26 + .14 * (1 - q), l)
        return np.where(frame(u, v, w, h, 3), .80, l), np.full(u.shape, .92)

    def renji(u, v, p, q, w, h):  # 連子窓: 縦の桟、下は腰板
        t = np.abs(p * 9 % 1 - .5) * 2
        win = (q > .14) & (q < .62) & (np.abs(p - .5) < .43)
        l = np.where(win, np.where(t < .45, .62 + .14 * (t < .2), .08), .36 + .10 * (1 - q))
        l = np.where((np.abs(q - .13) < .024) | (np.abs(q - .635) < .024), .78, l)
        l = np.where((q > .67) & (np.abs(p * 3 % 1 - .5) > .47), .20, l)
        return l, np.where(win & (t >= .45), .60, .90)

    def post(u, v, p, q, w, h):  # 円柱: 縦に通る照りと貫の帯
        l = .30 + .52 * np.exp(-((p - .32) / .10) ** 2) + .16 * np.exp(-((p - .84) / .06) ** 2)
        return np.where((np.abs(q - .10) < .025) | (np.abs(q - .72) < .025), .85, l), np.full(u.shape, .95)

    def rail(u, v, p, q, w, h):  # 高欄: 三段の横木と束
        bar = (q < .16) | (np.abs(q - .50) < .07) | (q > .90)
        st = np.abs(p * 10 % 1 - .5) > .42
        return np.where(q < .16, .86, np.where(bar, .62, np.where(st, .56, 0))), np.where(bar | st, 1, 0)

    def stone(u, v, p, q, w, h):  # 基壇: 葛石・束石・羽目石
        l = .30 + .10 * (1 - q)
        l = np.where(q < .16, .74 - .2 * (q > .13), l)
        l = np.where(np.abs(p * 8 % 1 - .5) > .44, .56, l)
        return np.where(q > .88, .52, l), np.full(u.shape, .92)

    def plain(u, v, p, q, w, h):
        return .34 + .10 * (1 - q), np.full(u.shape, .72)

    def yuki(u, v, p, q, w, h):  # 積もった雪: 影は青い
        k = TL.norm(TL.fbm(np.random.default_rng(6), 4, 4, 4))[:h, :w]
        return .80 + .16 * k - .10 * (k < .22), np.ones(u.shape)

    def fuchi(u, v, p, q, w, h):
        return np.full(u.shape, .97), np.ones(u.shape)

    put(0, 0, 256, 192, roof)
    put(256, 0, 256, 128, under)
    put(256, 128, 256, 64, masu)
    put(0, 192, 96, 128, door)
    put(96, 192, 96, 128, renji)
    put(192, 192, 32, 128, post)
    put(224, 192, 160, 32, rail)
    put(224, 224, 160, 48, stone)
    put(224, 272, 160, 48, plain)
    put(384, 192, 128, 128, yuki)
    put(0, 320, 64, 64, fuchi)
    # 氷の罅と泡を、建具の絵の下に透かす（雪と縁は除く）
    keep = np.ones((S, S), bool)
    keep[192:320, 384:512] = keep[320:384, 0:64] = False
    m = keep & (L > 0)
    L = np.where(m, np.clip(L * (.72 + .62 * ice[..., 0]) + .20 * np.clip(ice[..., 0] - .5, 0, 1), .03, 1), L)
    A = np.where(m & (A > .05), np.clip(A * (.72 + .4 * ice[..., 3]), 0, 1), A)
    g = (np.clip(L, 0, 1) * 255).round().astype(np.uint8)
    img = Image.fromarray(np.stack([g, g, g, (np.clip(A, 0, 1) * 255).round().astype(np.uint8)], -1), 'RGBA')
    img.save(os.path.join(RES, 'nk/jutsu/koori_touba.png'), optimize=True)
    SHOW['touba'] = img


# ---------------------------------------------------------------- 雪月花

def setsu():
    """雪月花の絵の素。枝と花、薄の穂、三太刀の筆、氷の花びら。
    背景の二枚は、縁からの隔たりを濃淡で持つ（0.5 が縁）。大きく映しても縁が立つ"""
    from scipy.ndimage import distance_transform_edt as edt
    J = os.path.join(RES, 'jutsu/hyoton')

    def hedate(m, k):
        return np.clip(.5 + (edt(m) - edt(~m)) / k, 0, 1)

    # 枝: 右上から入って左へ垂れる一枝。R=枝 G=花びら B=咲く順 A=花の芯からの隔たり
    n, s = 256, 4
    N = n * s
    y, x = (np.mgrid[0:N, 0:N] + .5) / N
    eda = np.zeros((N, N), bool)
    r = np.random.default_rng(21)
    saki = []

    def seg(a, b, w0, w1):
        x0, x1 = sorted((a[0], b[0]))
        y0, y1 = sorted((a[1], b[1]))
        m = .03
        i0, i1, j0, j1 = (int(np.clip(v * N, 0, N)) for v in (y0 - m, y1 + m, x0 - m, x1 + m))
        X, Y = x[i0:i1, j0:j1], y[i0:i1, j0:j1]
        d = np.array(b) - a
        k = np.clip(((X - a[0]) * d[0] + (Y - a[1]) * d[1]) / max(d @ d, 1e-9), 0, 1)
        eda[i0:i1, j0:j1] |= np.hypot(X - a[0] - k * d[0], Y - a[1] - k * d[1]) < w0 + (w1 - w0) * k

    def grow(p, a, L, w, d):
        """梅の枝: 節ごとに、ごつごつと向きを変える"""
        p, m = np.array(p, float), max(2, int(L / .05))
        for i in range(m):
            q = p + np.array([math.cos(a), math.sin(a)]) * L / m
            w1 = max(.0034, w * (.92 if d == 0 else .86))
            seg(p, q, w, w1)
            if d < 2 and i > 0 and r.random() < (.80 if d == 0 else .55):
                side = 1 if (i + d) % 2 else -1
                grow(q, a + side * r.uniform(.55, 1.05), L * r.uniform(.30, .50), max(.0050, w1 * .60), d + 1)
            if d > 0 and r.random() < .62 or i == m - 1:
                t = r.uniform(0, 6.283)
                saki.append((q[0] + math.cos(t) * .008, q[1] + math.sin(t) * .008, r.uniform(.020, .034) if d < 3 else r.uniform(.012, .022)))
            a += r.uniform(-.34, .34) if d else (1 if i % 2 else -1) * r.uniform(.12, .42) - (a - math.pi + .16) * .5
            p, w = q, w1
    grow((1.02, .20), math.pi - .16, .84, .0170, 0)
    grow((1.02, .33), math.pi - .50, .36, .0100, 1)
    ben, jun, shin = np.zeros((N, N), bool), np.full((N, N), .5), np.ones((N, N))
    near = np.full((N, N), 9.)
    q = sorted(range(len(saki)), key=lambda i: -saki[i][0] + r.uniform(-.15, .15))
    for rank, i in enumerate(q):
        cx, cy, R = saki[i]
        t0, sq = r.uniform(0, 6.283), r.uniform(.72, 1)
        X, Y = x - cx, (y - cy) / sq
        d, a = np.hypot(X, Y) / R, np.arctan2(Y, X) + t0
        f = np.abs((a / (2 * math.pi / 5)) % 1 - .5) * 2           # 0=花びらの真ん中 1=境
        edge = (1 - .55 * f ** 3.2) * (1 - .13 * np.clip(1 - f / .22, 0, 1))
        m = d < edge
        slit = (f > .955) & (d > .30)
        o = near > d
        take = o & (d < 1.9)
        jun[take], shin[take] = rank / len(q), np.clip(d[take] / 1.6, 0, 1)
        near[take] = d[take]
        ben = np.where(d < 1.12, m & ~slit, ben)
    ch = [box(hedate(eda, 22), s), box(hedate(ben, 22), s), box(jun, s), box(shin, s)]
    img = Image.fromarray((np.stack(ch, -1) * 255).round().astype(np.uint8), 'RGBA')
    img.save(os.path.join(J, 'setsugetsuka_eda.png'), optimize=True)
    v = np.where(ch[1][..., None] > .5, np.array([1, .62, .72]) * (.6 + .4 * ch[2][..., None]), np.where(ch[0][..., None] > .5, .1, 1.)) * np.ones(3)
    SHOW['eda'] = Image.fromarray((v * 255).astype(np.uint8)).convert('RGBA')

    # 薄: 弓なりの茎と、片側へ垂れる穂。横に敷ける。R=手前 G=奥
    W, H, s = 256, 128, 4
    out = []
    for k, (cnt, seed) in enumerate(((11, 5), (19, 8))):
        r = np.random.default_rng(seed)
        y, x = (np.mgrid[0:H * s, 0:W * s] + .5) / (H * s)
        m = np.zeros(x.shape, bool)

        def sen(a, b, w0, w1):
            for off in (-2, 0, 2):
                ax, bx = a[0] + off, b[0] + off
                if max(ax, bx) < -.1 or min(ax, bx) > 2.1:
                    continue
                j0, j1 = (int(np.clip(v * H * s, 0, W * s)) for v in (min(ax, bx) - .03, max(ax, bx) + .03))
                i0, i1 = (int(np.clip(v * H * s, 0, H * s)) for v in (min(a[1], b[1]) - .03, max(a[1], b[1]) + .03))
                X, Y = x[i0:i1, j0:j1], y[i0:i1, j0:j1]
                d = np.array([bx - ax, b[1] - a[1]])
                q = np.clip(((X - ax) * d[0] + (Y - a[1]) * d[1]) / max(d @ d, 1e-9), 0, 1)
                m[i0:i1, j0:j1] |= np.hypot(X - ax - q * d[0], Y - a[1] - q * d[1]) < w0 + (w1 - w0) * q
        for i in range(cnt):
            x0, h, lean = (i + r.uniform(.1, .9)) * 2 / cnt, r.uniform(.44, .90) * (1 if k == 0 else .72), r.uniform(.10, .34)
            P = lambda t: (x0 + lean * t ** 2.2, 1.02 - h * t * (1 - .10 * t * t))
            for j in range(14):
                sen(P(j / 14), P((j + 1) / 14), .0052 * (1.2 - .7 * j / 14), .0052 * (1.2 - .7 * (j + 1) / 14))
            # 穂: 先の三割から、風下へ流れる毛の束
            for j in range(15):
                t = .66 + .34 * j / 14
                p = P(t)
                L = .15 * (1 - .45 * abs(j / 14 - .35)) * (1.2 - t * .4)
                g = -.25 + 1.05 * (1 - j / 14) + r.uniform(-.12, .12)
                c = (p[0] + L * .62 * math.cos(g), p[1] + L * .62 * math.sin(g) - .010)
                e = (p[0] + L * math.cos(g + .30), p[1] + L * math.sin(g + .30))
                sen(p, c, .0062, .0085)
                sen(c, e, .0085, .0015)
            # 葉: 根元から長く反る
            for j in range(3):
                g, L = r.uniform(-.9, .9), r.uniform(.22, .50)
                a = (x0 + r.uniform(-.02, .02), 1.02)
                for u in range(6):
                    b = (a[0] + math.sin(g + u * .16 * np.sign(g)) * L / 6, a[1] - math.cos(g + u * .22 * np.sign(g)) * L / 6)
                    sen(a, b, .0075 * (1 - u / 6) + .001, .0075 * (1 - (u + 1) / 6) + .0006)
                    a = b
        mm = np.concatenate([m, m, m], 1)
        out.append(box(hedate(mm, 20)[:, W * s:2 * W * s], s))
    img = Image.fromarray((np.stack([out[0], out[1], out[0] * 0, out[0] * 0 + 1], -1) * 255).round().astype(np.uint8), 'RGBA')
    img.save(os.path.join(J, 'setsugetsuka_susuki.png'), optimize=True)
    SHOW['susuki'] = Image.fromarray(((1 - np.stack([out[0] > .5, (out[1] > .5) * .5, out[0] * 0], -1).max(-1)) * 255).astype(np.uint8)).convert('RGBA')

    # 太刀筋: 濃い筆の入り、走るかすれ、払い。u=進み v=内から外。B=通った順
    W, H, s = 256, 64, 3
    y, x = (np.mgrid[0:H * s, 0:W * s] + .5) / np.array([H * s, W * s])[:, None, None]
    r = np.random.default_rng(31)
    ke = np.interp((y * 40) % 40, np.arange(41), np.append(r.random(40), 0))
    ke2 = np.interp((y * 90 + 3 * np.sin(x * 3)) % 90, np.arange(91), np.append(r.random(90), 0))
    ya = r.random(24)
    run = .55 + .45 * np.interp(x * 9 + 3 * ke, np.arange(24), ya)
    body = np.sin(np.pi * np.clip(x * .97 + .015, 0, 1)) ** .42
    up = (1 - y) / np.maximum(body, 1e-3)                            # 0=外の刃 1=内の終わり
    kasure = smooth(.30 + .95 * run * (.4 + .6 * ke) + .35 * (1 - x) - up * .95, -.05, .10)
    a = kasure * (up < 1.02) * smooth(body, .02, .16)
    a = np.maximum(a, (up < .17) * smooth(body, .02, .10))
    heat = np.clip(.80 * np.exp(-up / .10) + .16 + .34 * (1 - up) * (.5 + .8 * ke2), .02, 1)
    save('setsu_tachi', box(heat, s), box(np.clip(1.5 * np.exp(-up / .055), 0, 1), s), box(np.clip(.04 + .70 * x + .26 * np.clip(up, 0, 1) * (1 - .5 * ke), .03, 1), s), box(a, s), filt='linear')

    # 氷の花びら: 先に切れ込み、根元が濃く、脈が透ける
    n, s = 64, 6
    N = n * s
    y, x = (np.mgrid[0:N, 0:N] + .5) / N
    u, v = (x - .5) * 2, 1 - y                                       # v=0 根元 1=先
    w = .93 * np.clip(v / .72, 0, 1) ** .62 * np.sqrt(np.clip(1 - np.clip((v - .62) / .37, 0, 1) ** 2.4, 0, 1)) + .05
    m = (np.abs(u) < w) & (v < .985 - .13 * np.exp(-(u / .085) ** 2) - .03 * np.abs(u)) & (v > .015)
    edge = np.clip(edt(m) / N / .5, 0, 1)
    myaku = np.zeros_like(u)
    for k in range(-3, 4):
        c = k * .23 * v ** .8 * (1.12 - .2 * v)
        myaku = np.maximum(myaku, np.exp(-((u - c) / .020) ** 2) * smooth(v, .06, .3) * smooth(1 - v, .06 + .04 * abs(k), .34) * (1 - .12 * abs(k)))
    heat = .22 + .62 * v ** 1.15 + .10 * (1 - np.abs(u)) - .13 * myaku + .28 * np.exp(-edge / .035)
    save('setsu_ben', box(np.clip(heat, 0, 1) * m, s) / np.maximum(box(m.astype(float), s), 1e-3), .30 * box(np.exp(-edge / .03) * m, s), np.clip(box(.10 + .85 * np.clip(edge / .42, 0, 1), s), .03, 1), box(m * (.66 + .34 * np.clip(np.exp(-edge / .05) + .6 * myaku + .5 * (1 - v), 0, 1)), s), filt='linear')


def mode():
    """氷刃刀の三つの技のしるし（64px）"""
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'icons'))
    import nkicon as K
    import nkicon.more_1 as M
    dark, sc = '#061024', 'hyoton'

    def blade(l, a, b, w):
        """透きとおった刃。a=鍔元 b=切っ先"""
        a, b = np.array(a, float), np.array(b, float)
        d = b - a
        q = np.array([-d[1], d[0]]) * .06
        r = K.Ribbon([tuple(a), tuple(a + d * .5 + q), tuple(b)], lambda u: w if u < .8 else max(w * max(1 - (u - .8) / .2, 0) ** .8, .3), cap=False)
        l.fill(r.mask, M.FROST, np.clip(np.where(r.v < -.25, .42, np.where(r.v < .25, .24, np.where(r.v < .62, .76, .98))), .03, .99), line=1.1, ink=dark)

    def tsuki():
        ic = K.Icon(K.ink(sc, 181, (32, 32), 'slash', -45, power=1.1))
        l = K.Layer()
        M.windblade(l, (24, 40), -45, 27, M.FROST, seed=5, line=1.1, ink=dark)
        l.outline(dark, 1.2)
        ic.put(l, shadow=.3)
        f = K.Layer()
        for c, r, t in (((14, 16), 6.4, 8), ((50, 50), 5, 22), ((52, 13), 3.8, 0)):
            M.snowflake(f, c, r, t, 1.2, line=.8)
        ic.put(f)
        ic.sparks([(33, 9, 1), (56, 32, 2), (9, 33, 1), (40, 57, 1), (24, 26, 1)], '#ffffff', '#74bfe6')
        return ic

    def watari():
        ic = K.Icon(K.ink(sc, 182, (32, 36), 'slash', 0, power=1.1))
        for y, w, x in ((20, 4.4, 2), (30, 6.4, 0), (40, 4, 6)):
            K.swoosh(ic, [(50, y + 2), (28, y - 1), (x, y + 1)], [w, w * .8, .4], M.FROST, y, .62, .45)
        l = K.Layer()
        blade(l, (22, 38), (61, 21), 8)
        K.hilt(l, (22, 38), 157, 20, 5.6, wrap=K.P.NAVY, guard=K.P.IRON, line=.9)
        for x, h, t in ((12, 9, -3), (22, 7, -2), (33, 13, 2), (43, 9, 3), (53, 12, 5)):
            K.crystal(l, (x, 60), (x + t, 60 - h), 6, M.FROST, ink=dark, line=.9)
        l.outline(dark, 1.2)
        ic.put(l, shadow=.3)
        ic.sparks([(60, 19, 2), (44, 24, 1), (12, 13, 1), (52, 40, 1), (28, 48, 1)], '#ffffff', '#74bfe6')
        return ic

    def muhyou():
        ic = K.Icon(K.ink(sc, 183, (32, 40), 'burst', power=1.1))
        l = K.Layer()
        for x, h, t, w in ((13, 28, -6, 8), (51, 27, 6, 8), (21, 17, -4, 7), (43, 18, 4, 7), (5, 14, -3, 6), (59, 14, 3, 6)):
            K.crystal(l, (x, 61), (x + t, 61 - h), w, M.FROST, ink=dark, line=1)
        blade(l, (32, 20), (32, 60), 8.4)
        K.hilt(l, (32, 20), -90, 17, 6, wrap=K.P.NAVY, guard=K.P.IRON, line=.9)
        for x, h, t, w in ((26, 12, -4, 6), (38, 12, 4, 6)):
            K.crystal(l, (x, 62), (x + t, 62 - h), w, M.FROST, ink=dark, line=1)
        l.outline(dark, 1.2)
        ic.put(l, shadow=.3)
        ic.sparks([(32, 44, 1), (8, 34, 1), (56, 33, 1), (20, 32, 1), (46, 30, 1), (32, 30, 1)], '#ffffff', '#74bfe6')
        return ic

    d = os.path.join(RES, 'jutsu', 'mode')
    for i, f in enumerate((tsuki, watari, muhyou)):
        im = f().image()
        im.save(f'{d}/hyoujintou_{i + 1}.png')


ALL = dict(koori=koori, shimo=shimo, rikka=rikka, hibi=hibi, gennichi=gennichi, tsubaki=tsubaki, touba=touba, setsu=setsu, mode=mode)

if __name__ == '__main__':
    want = [a for a in sys.argv[1:] if not a.endswith('.png')] or list(ALL)
    if 'touba' in want and 'koori' not in want:
        want.insert(0, 'koori')
    for k in want:
        ALL[k]()
    for a in sys.argv[1:]:
        if a.endswith('.png'):
            W, x, y, hh = 1280, 0, 0, 0
            sheet = Image.new('RGB', (W, 1400), (38, 52, 74))
            for k, im in SHOW.items():
                if x + im.width > W:
                    x, y, hh = 0, y + hh + 4, 0
                q = np.asarray(im, float) / 255
                g = Image.fromarray((np.clip(q[..., :1], 0, 1) * 255).astype(np.uint8).repeat(3, -1), 'RGB')
                sheet.paste(g, (x, y), Image.fromarray((q[..., 3] * 255).astype(np.uint8)))
                x, hh = x + im.width + 4, max(hh, im.height)
            sheet.crop((0, 0, W, min(1400, y + hh))).save(a)
