"""術でできた生き物（FxModel / FxSerpent で炎・水・雷に染めて描く模型）のための道具。

- 絵は灰色だけで描く。明るさ 0.2=影 / 0.45=胴 / 0.65=照り / 0.9以上=芯（目・口の奥・背筋の線）。
  tone はふだんの塗り(paint.py)と同じ 0..1 の値で、GREY が上の明るさへ直す。芯だけは core() で塗る。
- loft() は断面を並べて頭や胴を彫り出す。groove() は面の上へ立体的な彫り線を入れる。
- fx_mesh() を render.py へ渡すと、炎・水・雷に染めた見え方を手元で確かめられる。
"""
import math
import os

import numpy as np
from PIL import Image

from . import ASSETS
from . import paint as P
from .mathx import bezier, euler, fbm, noise, norm, smoothstep
from .model import V
from .paint import L, layer
from .render import Mesh


class _Grey(P.Ramp):
    """tone → 灰色の明るさ。上限を 0.78 に抑え、芯(0.9以上)と混ざらないようにする"""
    KT, KV = (0, .2, .5, .8, 1.0), (.05, .17, .43, .66, .80)

    def __init__(self, steps=18, dark=0.0):
        self.steps = steps
        g = np.interp(np.linspace(0, 1, steps + 1), self.KT, self.KV) * (1 - dark)
        self.table = np.repeat(g[:, None], 3, 1)


GREY = _Grey()
DARK = _Grey(dark=.45)      # 水の鯱の黒い背など、一段沈めたい所


# ---- 塗り -------------------------------------------------------------------
def base(tone=.5, r=GREY):
    return P.flat(r, tone, edge=.9)


@layer
def core(c, v=.97, mask=None):
    """芯。目・口の奥・背筋の線だけに使う（光として足される）"""
    m = np.ones((c.h, c.w), bool) if mask is None else mask(c)
    g = int(v * 255)
    c.put(g << 16 | g << 8 | g, m)


@layer
def dark(c, v=.06, mask=None):
    m = np.ones((c.h, c.w), bool) if mask is None else mask(c)
    g = int(v * 255)
    c.put(g << 16 | g << 8 | g, m)


@layer
def ember_mouth(c, depth=(0, 1), lo=.62, hi=.98, axis=2, flip=False):
    """口の中。奥ほど白熱する。depth=axis の座標で 手前→奥"""
    t = np.clip((c.P[..., axis] - depth[0]) / (depth[1] - depth[0]), 0, 1)
    if flip:
        t = 1 - t
    n = fbm(c.P, .5, 3, 2)
    g = np.clip(lo + (hi - lo) * t + (n - .5) * .16, .3, .98)
    g = np.round(g * 14) / 14
    c.raw[:] = g[..., None]
    c.rawm[:] = True


def _seg_dist(p, pts):
    """点群 p から折れ線 pts までの距離と、線に沿った 0..1"""
    best, along = np.full(p.shape[:-1], 1e9), np.zeros(p.shape[:-1])
    seg = np.linalg.norm(np.diff(pts, axis=0), axis=1)
    cum = np.concatenate([[0], np.cumsum(seg)])
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        ab = b - a
        t = np.clip(((p - a) @ ab) / max(ab @ ab, 1e-9), 0, 1)
        d = np.linalg.norm(p - a - ab * t[..., None], axis=-1)
        m = d < best
        best[m] = d[m]
        along[m] = ((cum[i] + seg[i] * t) / cum[-1])[m]
    return best, along


@layer
def groove(c, pts, w=.35, d=.30, lip=.16, taper=True, both=True, smooth=8):
    """立体の折れ線に沿った彫り溝。溝の下側に明るい縁が付く。pts は模型の座標、both=左右両側に入れる"""
    q = bezier(np.asarray(pts, float), (len(pts) - 1) * smooth) if len(pts) > 2 else np.asarray(pts, float)
    for s in ((1, -1) if both else (1,)):
        dist, al = _seg_dist(c.P, q * V(s, 1, 1))
        ww = w * (1 - .75 * np.abs(al * 2 - 1) ** 2.2) if taper else w
        m = dist < ww
        c.tone[m] -= d
        lo, _ = _seg_dist(c.P + V(0, w * 1.7, 0), q * V(s, 1, 1))
        l = (lo < ww * .9) & ~m
        c.tone[l] += lip


@layer
def shade_at(c, center, r, d=-.3, both=True, sq=(1, 1, 1)):
    """点のまわりを暗く(明るく)ぼかす。眼窩・鼻の穴・こぶの照り"""
    for s in ((1, -1) if both else (1,)):
        k = np.linalg.norm((c.P - V(center) * V(s, 1, 1)) / V(sq), axis=-1) / r
        c.tone += d * (1 - smoothstep(.35, 1.0, k))


@layer
def by(c, fn):
    """fn(x, y, z) → tone への足し算。模型の座標で明暗を決める"""
    c.tone += fn(c.P[..., 0], c.P[..., 1], c.P[..., 2])


@layer
def planes(c, amount=.10):
    """面の向きの明暗（上=明 下=暗）。彫り物らしい面の切り替わりを強める"""
    c.tone += amount * c.WN[..., 1] - amount * .35 * np.abs(c.WN[..., 0])


@layer
def strokes(c, n=5, d=.13, freq=1.0, along='t', seed=0, wob=.4):
    """筆の筋。along の向きへ流れる濃淡"""
    a, b = (c.t, c.s) if along == 't' else (c.s, c.t)
    q = np.stack([b * freq + wob * np.sin(a * .35 + seed), a * .11, np.zeros_like(a) + seed], -1)
    f = fbm(q, 1.0, c.seed_mat + seed, 2)
    c.tone += (f - .5) * 2 * d
    k = (f * n) % 1
    c.tone[k < .10] -= d * .8


def scale_field(t, s, w, l, seed=0, d=.20, keel=.08, period=None):
    """鱗の並びの濃淡。t=先の向きの座標, s=横の座標。前の段の丸い先が次の段にかぶさる。返り値は tone への足し算"""
    row = np.floor(t / l)
    out, done = np.zeros(t.shape), np.zeros(t.shape, bool)
    shadow = np.zeros(t.shape)
    for dr in (1, 0):
        rr = row - dr
        col = np.floor(s / w + (rr % 2) * .5)
        fx = (s / w + (rr % 2) * .5 - col - .5) * 2
        fy = (t - rr * l) / l
        lim = 1.0 + .62 * np.sqrt(np.clip(1 - np.abs(fx) ** 2.3, 0, 1))
        ins = (fy < lim) & ~done
        e = lim - fy
        k = _hash1((rr % period if period else rr) * 7.0 + col, seed)
        q = .02 + (k - .5) * .12 + np.where(e < .24, d, 0) + np.where((e >= .24) & (e < .42), -d * .25, 0) - fx * .04
        q = np.where((np.abs(fx) < .16) & (e > .5), q + keel, q)
        out = np.where(ins, q, out)
        if dr:
            shadow = np.where(~ins, np.clip(1 - (fy - lim) / .34, 0, 1), 0)
        done |= ins
    return out - d * 1.35 * shadow


def _hash1(x, seed):
    return P._h1(np.asarray(x, float), seed)


@layer
def scale3(c, w=2.0, l=1.6, d=.17, seed=0, keel=.07, along=None, around=None):
    """鱗。前の段の丸い先が次の段にかぶさる。along/around は座標の式（省略で絵の向き）"""
    t = c.t if along is None else along(c)
    s = c.s if around is None else around(c)
    c.tone += scale_field(t, s, w, l, seed, d, keel)


def spots(pts, r, d=.18, both=True):
    return L(*[shade_at(p, r, d, both).fns[0] for p in pts])


# ---- 形 --------------------------------------------------------------------
def loft(b, secs, mat, segs=10, smooth=False, caps=(True, True), name='loft', arc=None, density=None, **k):
    """断面を前から後ろへ並べた塊。secs=[(z, 中心y, 半幅, 上の高さ, 下の深さ, 角張り[, 中心x])…]（z は前=負から後ろへ）。
    角張り 0=楕円 1=箱に近い。arc=(始,終)度で一部だけ張る（0=真下、180=真上、90=右）。"""
    a0, a1 = (0, 360) if arc is None else arc
    full = arc is None
    g = []
    for sc in secs:
        z, cy, hw, ht, hb, sq = sc[:6]
        cx = sc[6] if len(sc) > 6 else 0
        q = 2 + 7 * sq
        row = []
        for i in range(segs + 1):
            a = math.radians(a0 + (a1 - a0) * i / segs)
            x, y = math.sin(a), -math.cos(a)
            f = (abs(x) ** q + abs(y) ** q) ** (-1 / q)
            row.append((cx + x * f * hw, cy + y * f * (ht if y > 0 else hb), z))
        g.append(row)
    G = np.array(g, float)
    i, j = len(secs) // 2, segs // 3
    i = min(i, len(secs) - 2)
    nn = np.cross(G[i + 1, j] - G[i, j], G[i, j + 1] - G[i, j])
    out = G[i, j] - G[i].mean(0)
    if nn @ out < 0:
        G = G[:, ::-1]
    e = b.surface(G, mat, smooth=smooth, two_sided=not full, name=name, density=density, **k)
    if full:
        for r, cap in ((0, caps[0]), (-1, caps[1])):
            if cap:
                _cap(b, G[r], mat if cap is True else cap, r == 0, density, k)
    return e


def _cap(b, ring, mat, front, density, k):
    p = ring[:-1]
    n = len(p)
    h = n // 2
    a = [p[i] for i in range(h + 1)]
    c = [p[(n - i) % n] for i in range(h + 1)]
    g = np.array([a, c])
    nn = np.cross(g[1, h // 2] - g[0, h // 2], g[0, -1] - g[0, 0])
    if (nn[2] < 0) != front:
        g = g[::-1]
    b.surface(g, mat, smooth=False, two_sided=False, name='cap', density=density, **k)


def plate(b, top, th, mat, lift=0.0, sides=True, **k):
    """曲がった板。top=(行,列,3) の表の格子。厚み th の側面を付ける（鱗板・くちばし・羽の芯）"""
    G = np.asarray(top, float)
    n = norm(np.cross(G[-1, 0] - G[0, -1], G[-1, -1] - G[0, 0]))
    G = G + n * lift
    k.setdefault('smooth', False)
    es = [b.surface(G, mat, two_sided=False, **k)]
    if sides:
        D = G - n * th
        for e, f in ((G[0], D[0]), (D[-1], G[-1]), (D[:, 0], G[:, 0]), (G[:, -1], D[:, -1])):
            q = np.array([f, e])
            es.append(b.surface(q, mat, two_sided=True, occlude=False, **k))
    return es


def tuft(b, base, tip, width, mat, normal=(0, 0, -1), sway=0.0, curl=0.0, n=6, side=(1, 0, 0), forks=0, thick=0.0, **k):
    """炎・毛束の房。根元→先へS字にうねって尖る。sway=横のうねり, curl=先の反り(normal の向き)"""
    base, tip = V(base), V(tip)
    ax = tip - base
    nr = V(normal)
    nr = norm(nr - norm(ax) * (nr @ norm(ax)))
    sd = np.cross(norm(ax), nr)
    g = []
    for i in range(n + 1):
        t = i / n
        c = base + ax * t + sd * sway * math.sin(t * math.pi * 1.35) + nr * curl * t * t
        w = width / 2 * (np.interp(t, (0, .18, .42, .75, 1), (.55, 1.0, .92, .42, .02)))
        g.append([c - sd * w, c + nr * thick * (1 - t), c + sd * w] if thick else [c - sd * w, c + sd * w])
    G = np.array(g)
    if np.cross(G[1, 0] - G[0, 0], G[0, -1] - G[0, 0]) @ nr < 0:
        G = G[:, ::-1]
    k.setdefault('smooth', False)
    return b.surface(G, mat, **k)


@layer
def flame_lick(c, root=.30, mid=.52, tip=.66, line=.18):
    """房の塗り: 根元は暗く先ほど明るい。中央に筋、縁に明線"""
    t = c.V
    c.base(GREY, .5)
    c.tone[:] = np.interp(t, (0, .45, 1), (root, mid, tip))
    x = np.abs(c.U * 2 - 1)
    c.tone += np.where(x < .28, -line * (1 - t), 0) + np.where(x > .72, .10, 0)
    c.tone += (noise(np.stack([c.X * 1.3, c.Y * .3, c.X * 0], -1), 1, c.seed) - .5) * .14
    c.edge = 0
    c.ao = .5


# ---- 胴・ひれの絵 ------------------------------------------------------------
def _save_grey(name, g, a=None):
    p = os.path.join(ASSETS, 'textures/nk', name + '.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    v = (np.clip(g, 0, 1) * 255).round().astype(np.uint8)
    al = np.full(v.shape, 255, np.uint8) if a is None else (np.asarray(a) > .5).astype(np.uint8) * 255
    v = np.where(al > 0, v, 0).astype(np.uint8)
    Image.fromarray(np.dstack([v, v, v, al])).save(p, optimize=True)
    print(f'[skin] {name}: {v.shape[1]}x{v.shape[0]}')
    return p


def grey(tone):
    """tone → 明るさ（18段）"""
    t = np.round(np.clip(tone, 0, 1) * 18) / 18
    return np.interp(t, _Grey.KT, _Grey.KV)


def grid_uv(w, h):
    x, y = np.meshgrid(np.arange(w) + .5, np.arange(h) + .5)
    return x, y


def pnoise(x, y, w, fx, fy, seed=0):
    """x 方向に周期 w で繋がる雑音"""
    a = x / w * 2 * math.pi
    r = w / (2 * math.pi)
    return fbm(np.stack([np.cos(a) * r * fx, np.sin(a) * r * fx, y * fy], -1), 1.0, seed, 2)


def back_skin(name, w=128, h=128, pitch=16, width=17, spine=1.0, keel=.08, d=.22, flank=-.14, seed=1, dorsal=None, tone=.50):
    """背の皮。横=頭→尾（左右で繋がる）、縦=背をまたぐ向き（中央が背筋）。鱗の先は尾を向く。w/pitch は偶数にする"""
    x, y = grid_uv(w, h)
    s = np.abs(y - h / 2)
    v = s / (h / 2)
    g = np.full((h, w), tone) + scale_field(x, y - h / 2, width, pitch, seed, d, keel, w // pitch)
    g += flank * smoothstep(.45, 1.0, v) + .10 * (1 - smoothstep(0, .30, v)) * spine
    g += (pnoise(x, y, w, .05, .05, seed) - .5) * .20
    g = grey(g)
    if dorsal is not None:
        g = dorsal(x, y, g)
    return _save_grey(name, g)


def belly_skin(name, w=64, h=64, plates=4, seed=2, d=.24, lit=.56):
    """腹の皮。横に並ぶ大きな腹板。上下の端が脇"""
    x, y = grid_uv(w, h)
    p = w / plates
    c = (y / h - .5) * 2
    xx = x - 3.5 * c * c                       # 板は中央が尾の側へ膨らむ
    f = (xx % p) / p
    tone = lit + np.interp(f, (0, .10, .22, .70, .88, 1), (-d, -.08, .02, .06, .15, -.10))
    tone += -.20 * np.abs(c) ** 3 + (pnoise(x, y, w, .16, .04, seed) - .5) * .14
    g = grey(tone)
    m = np.abs(c) < .06
    return _save_grey(name, np.where(m, g * .86, g))


def fin_skin(name, w=96, h=48, fn=None, **k):
    """ひれ・棘・鬣の帯。fn(x 0..w, up 0..h(0=根元), w, h) → (tone, 形のマスク)"""
    x, y = grid_uv(w, h)
    t, a = fn(x, h - y, w, h)
    return _save_grey(name, grey(t) if t.max() <= 1.2 else t, a)


# ---- 術の色で見る -------------------------------------------------------------
RAMPS = {  # client/fx/FxRamp と同じ
    'fire': (0, 0x2A0604, .18, 0x7A1408, .42, 0xE0400F, .65, 0xFF8A24, .84, 0xFFD877, 1, 0xFFFFF0),
    'water': (0, 0x0B2F63, .35, 0x1F6FBE, .62, 0x5CBDEB, .85, 0xC9F4FF, 1, 0xFFFFFF),
    'raiton': (0, 0x1A1550, .25, 0x4038B0, .5, 0x7C8CFF, .78, 0xC8D8FF, 1, 0xFFFFFF),
}


def fx_mesh(model, ramp='fire', heat=1.0, tex=None):
    me = Mesh(model)
    st = RAMPS[ramp] if isinstance(ramp, str) else ramp
    ts, cs = np.array(st[::2], float), np.array([P.rgb(c) for c in st[1::2]])
    im = model.image / 255.0
    lum = im[..., :3] @ [.35, .5, .15]
    col = np.stack([np.interp(np.clip(lum * heat, 0, 1), ts, cs[:, i]) for i in range(3)], -1)
    me.tex = np.dstack([col, im[..., 3]])
    g = np.clip((lum - .72) / .23, 0, 1)
    me.glow = np.dstack([col, g * (im[..., 3] > 0)])
    return me


class Form:
    """loft の断面を覚えて、その表面の点を引く。鱗板・角・彫り線を面に沿わせて置くのに使う。
    at(z, 度, 浮かせ) … 0度=真下 90度=右(+X) 180度=真上"""

    def __init__(self, secs):
        self.s = np.array([list(q) + [0] * (7 - len(q)) for q in secs], float)

    def sec(self, z):
        s = self.s
        return [np.interp(z, s[:, 0], s[:, i]) for i in range(7)]

    def at(self, z, deg, lift=0.0):
        _, cy, hw, ht, hb, sq, cx = self.sec(z)
        q = 2 + 7 * sq
        a = math.radians(deg)
        x, y = math.sin(a), -math.cos(a)
        f = (abs(x) ** q + abs(y) ** q) ** (-1 / q)
        p = V(cx + x * f * hw, cy + y * f * (ht if y > 0 else hb), z)
        return p + self.n(z, deg) * lift if lift else p

    def n(self, z, deg):
        a, b = self.at(z, deg - 2), self.at(z, deg + 2)
        c, d = self.at(z - .15, deg), self.at(z + .15, deg)
        n = norm(np.cross(d - c, b - a))
        m = self.at(z, deg) - V(self.sec(z)[6], self.sec(z)[1], z)
        return n if n @ m >= 0 else -n

    def loft(self, b, mat, **k):
        return loft(b, [tuple(q) for q in self.s], mat, **k)

    def patch(self, z0, z1, a0, a1, lift=.15, nz=2, na=3, narrow=(1, 1)):
        """表面に沿った四角い格子（plate へ渡す）。narrow=前端と後端の幅の割合"""
        g = []
        mid = (a0 + a1) / 2
        for i in range(nz + 1):
            t = i / nz
            k = narrow[0] + (narrow[1] - narrow[0]) * t
            g.append([self.at(z0 + (z1 - z0) * t, mid + (a0 + (a1 - a0) * j / na - mid) * k, lift) for j in range(na + 1)])
        G = np.array(g)
        c = V(self.sec((z0 + z1) / 2)[6], self.sec((z0 + z1) / 2)[1], (z0 + z1) / 2)
        if np.cross(G[-1, 0] - G[0, 0], G[0, -1] - G[0, 0]) @ (G.reshape(-1, 3).mean(0) - c) < 0:
            G = G[:, ::-1]
        return G


# ---- 羽 -------------------------------------------------------------------
@layer
def vane(c, root=.42, tip=.62, edge=-.16, shaft=.20, barbs=.07, tipc=None, core_shaft=False):
    """羽1枚。縦=根元→先。羽軸・斜めの羽枝・縁の締まり。tipc=先の明るさ（濃淡の帯を付ける時）"""
    x, t = c.U * 2 - 1, c.V
    c.base(GREY, .5)
    c.tone[:] = root + (tip - root) * t
    c.tone += edge * smoothstep(.55, 1.0, np.abs(x)) + .05 * np.sign(x)
    k = ((c.Y * 1.3 - np.abs(x) * c.wpx * .9) % 1.7) / 1.7
    c.tone += np.where(k < .30, -barbs, barbs * .35)
    if tipc is not None:
        c.tone += (tipc - tip) * smoothstep(.70, .92, t + .10 * np.abs(x))
    w = max(1.1 / max(c.w, 1), .10)
    m = np.abs(c.U - .5) < w * (1.15 - .7 * t)
    c.tone[m] += shaft
    if core_shaft:
        c.put(0xF0F0F0, m & (t < .72))
    c.edge, c.ao = 0, .45


def feather(b, base, tip, width, mat, normal=(0, 1, 0), curl=0.0, bend=0.0, cup=.12, n=5, shape=None, round_=.5, **k):
    """風切羽・尾羽。bend=横（進行方向）への反り、curl=先の上への反り、cup=縁の垂れ、round_=先の丸さ 0..1"""
    base, tip = V(base), V(tip)
    ax = tip - base
    L_ = np.linalg.norm(ax)
    nr = V(normal)
    nr = norm(nr - norm(ax) * (nr @ norm(ax)))
    sd = np.cross(norm(ax), nr)
    shape = shape or [(0, .30), (.12, .62), (.45, 1.0), (.82, .86), (.95, .30 + .45 * round_), (1, .04 + .20 * round_)]
    ts, ws = zip(*shape)
    g = []
    for i in range(n + 1):
        t = (i / n) ** .92
        c = base + ax * t + nr * curl * t * t + sd * bend * math.sin(t * math.pi * .5) ** 2 * L_
        w = np.interp(t, ts, ws) * width / 2
        g.append([c - sd * w - nr * cup * w, c, c + sd * w - nr * cup * w])
    G = np.array(g)
    if np.cross(G[1, 0] - G[0, 0], G[0, -1] - G[0, 0]) @ nr < 0:
        G = G[:, ::-1]
    k.setdefault('smooth', False)
    k.setdefault('occlude', False)
    return b.surface(G, mat, **k)


def dome(b, center, n, rx, ry, mat, bulge=.5, up=(0, 1, 0), roll=0.0, seg=4, **k):
    """面に貼る丸い盛り上がり（目玉・宝珠・こぶ）。n=外向き。絵の上が up の側。両側で使う目は side_r に置いて mirror する"""
    c, n = V(center), norm(V(n))
    y = V(up) - n * (n @ V(up))
    y = norm(y)
    x = np.cross(y, n)
    a = math.radians(roll)
    x, y = x * math.cos(a) + y * math.sin(a), y * math.cos(a) - x * math.sin(a)
    g = []
    for i in range(seg + 1):
        row = []
        for j in range(seg + 1):
            u, v = j / seg * 2 - 1, i / seg * 2 - 1
            # 正方形の格子を円へ
            p, q = u * math.sqrt(1 - v * v / 2), v * math.sqrt(1 - u * u / 2)
            h = math.sqrt(max(0, 1 - (p * p + q * q) * .98))
            row.append(c + x * p * rx - y * q * ry + n * bulge * h)
        g.append(row)
    G = np.array(g)
    if np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0]) @ n < 0 and np.cross(G[-1, seg // 2] - G[0, seg // 2], G[seg // 2, -1] - G[seg // 2, 0]) @ n < 0:
        G = G[:, ::-1]
    k.setdefault('smooth', False)
    k.setdefault('occlude', False)
    return b.surface(G, mat, two_sided=False, **k)


def eye_mat(iris=.62, pupil=.20, slit=False, look=(0, 0), lid=.0, white=.98):
    """目の塗り。白く光る目玉に瞳。lid=上まぶたの影 0..1"""
    def f(c):
        x, y = c.U * 2 - 1, c.V * 2 - 1
        if np.linalg.norm(c.P[0, -1] - c.P[0, 0]) and c.P[0, -1, 2] > c.P[0, 0, 2]:
            x = -x       # 右から見て前(-Z)を常に x<0 …左右で瞳の向きを揃える
        r = np.hypot(x, y)
        core(white).fns[0](c)
        k = np.hypot(x - look[0], (y - look[1]) * (1 if not slit else .55))
        dark(.10, lambda c: r > .86).fns[0](c)
        core(iris, lambda c: (np.abs(k - pupil - .16) < .09) & (r < .8)).fns[0](c)
        if slit:
            dark(.04, lambda c: (np.abs(x - look[0]) < pupil * (1 - .7 * y * y)) & (r < .8)).fns[0](c)
        else:
            dark(.04, lambda c: k < pupil).fns[0](c)
        if lid:
            dark(.12, lambda c: y < -1 + 2 * lid * (.8 + .35 * x)).fns[0](c)
    return L(f)


def spiral(center, r, turns=1.4, n=14, flat='x', start=0.0, squash=1.0):
    """彫り物の渦の道（groove へ渡す点列）。flat=渦の面に直角な軸"""
    out = []
    for i in range(n + 1):
        t = i / n
        a, q = start + turns * 2 * math.pi * t, r * (1 - t) ** .8
        u, v = math.cos(a) * q, math.sin(a) * q * squash
        out.append(V(center) + {'x': V(0, v, u), 'y': V(u, 0, v), 'z': V(u, v, 0)}[flat])
    return out


def warp(m, f, inv):
    """できあがった形を丸ごと変形する（鼻面を詰める・頭を大きくする）。塗りは変形前の座標のまま効く。
    f / inv は (...,3) の点を受け取る式とその逆。左右対称に作り、finish() の前（mirror の後）に呼ぶ。rot 付きの部品には使わない"""
    def paint(mat):
        def g(c):
            keep = c.P
            c.P = inv(keep)
            mat(c)
            c.P = keep
        return g
    seen = {}
    for e in m.elems():
        for p in e.patches:
            p.grid = f(p.grid)
            if p.src is None:
                p.mat = seen.setdefault(id(p.mat), paint(p.mat))
    for b in m.bones.values():
        b.pivot = f(V(b.pivot))
    for l in m.locators.values():
        l['pos'] = [round(float(v), 3) for v in f(V(l['pos']))]
    return m


def snout(z0, k, y0=0.0, grow=1.0):
    """warp に渡す組。z0 より前を長さ k 倍に詰め、鼻先へ向けて縦を grow 倍にする"""
    def g(z):
        return 1 + (grow - 1) * np.clip((z0 - z) / 16, 0, 1)

    def f(p):
        q = np.array(p, float)
        s = g(q[..., 2])
        q[..., 1] = y0 + (q[..., 1] - y0) * s
        q[..., 2] = np.where(q[..., 2] < z0, z0 + (q[..., 2] - z0) * k, q[..., 2])
        return q

    def inv(p):
        q = np.array(p, float)
        q[..., 2] = np.where(q[..., 2] < z0, z0 + (q[..., 2] - z0) / k, q[..., 2])
        q[..., 1] = y0 + (q[..., 1] - y0) / g(q[..., 2])
        return q
    return f, inv


# ---- 水かきのひれ・水の塗り ------------------------------------------------------
@layer
def webfin_mat(c, rays=6, root=.40, tip=.70, web=-.10, line=.20, spots_=0):
    """水かきのひれの塗り。縦=付け根→縁。rays 本の筋は明るく、膜は薄暗く、縁に白波"""
    t = c.V
    c.base(GREY, .5)
    c.tone[:] = root + (tip - root) * t ** 1.2
    k = (c.U * (rays - 1))
    d = np.abs(k - np.round(k))
    c.tone += np.where(d < .16, line, np.where(d < .30, line * .1, web))
    c.tone += np.where((t * 6 + np.sin(c.U * 9 + c.seed) * .5) % 1 < .16, -.07, 0) * (d >= .16)
    c.tone[(t > .90)] += .16
    c.edge, c.ao = 0, .4


def webfin(b, roots, tips, mat, sag=.16, bow=(0, 0, 0), rows=5, **k):
    """筋の間に膜を張ったひれ。roots[i]→tips[i] が筋。sag=膜の縁の引っ込み、bow=中ほどのふくらみ（ひるがえり）"""
    roots, tips = np.array(roots, float), np.array(tips, float)
    n = len(roots)
    cols = []
    for i in range(n * 2 - 1):
        if i % 2 == 0:
            a, e, f = roots[i // 2], tips[i // 2], 0
        else:
            a, e, f = (roots[i // 2] + roots[i // 2 + 1]) / 2, (tips[i // 2] + tips[i // 2 + 1]) / 2, sag
        cols.append([a + (e - a) * (t * (1 - f)) + V(bow) * math.sin(t * math.pi * .8) * (1 if i % 2 == 0 else .55) for t in np.linspace(0, 1, rows)])
    g = np.array(cols).transpose(1, 0, 2)
    k.setdefault('smooth', False)
    k.setdefault('occlude', False)
    k.setdefault('two_sided', True)
    return b.surface(g, mat(n) if not hasattr(mat, 'fns') and callable(mat) else mat, **k)


@layer
def current(c, n=5, amp=.10, freq=.22, width=.22, axis=2):
    """体に沿って流れる水筋。明るい線と、その下の淡い影。滑らかな体の彫り"""
    z = c.P[..., axis]
    q = c.V if c.h > c.w else c.U
    s = np.arctan2(c.P[..., 0], c.P[..., 1]) * n / math.pi + np.sin(z * freq + c.seed) * .55 + np.sin(z * freq * 2.3 + 1) * .18
    f = s - np.floor(s)
    on = noise(np.stack([np.floor(s) * 3.1, z * .13, z * 0], -1), 1, c.seed) > .42
    c.tone += np.where((f < width) & on, amp * 1.5, 0) + np.where((f > 1 - width * 1.3) & on, -amp, 0)


# ---- 雷・毛 ----------------------------------------------------------------
def bolt(b, base, tip, width, mat, normal=(1, 0, 0), jag=.34, steps=3, thick=.35, **k):
    """稲妻の形の毛・棘。まっすぐ伸びては横へ折れ、段ごとに細くなって尖る。normal=面の向き"""
    base, tip = V(base), V(tip)
    ax = tip - base
    nr = V(normal)
    nr = norm(nr - norm(ax) * (nr @ norm(ax)))
    sd = np.cross(norm(ax), nr)
    rows = []
    for i in range(steps):
        t0, t1 = i / steps, (i + 1) / steps
        o = (-1) ** i * jag * width * .5
        w0, w1 = width / 2 * (1 - t0 * .78), width / 2 * (1 - t1 * .86)
        rows.append((t0 + (.055 if i else 0), o * (.1 if i == 0 else 1.15), w0 * (1.18 if i else 1)))
        rows.append((t1 if i < steps - 1 else 1.0, o * .5 if i < steps - 1 else o * .5, w1 * .92 if i < steps - 1 else .02))
    g = []
    for t, o, w in rows:
        c = base + ax * t + sd * o
        g.append([c - sd * w, c + nr * thick * width * (1 - t) * .5, c + sd * w])
    G = np.array(g)
    if np.cross(G[1, 0] - G[0, 0], G[0, -1] - G[0, 0]) @ nr < 0:
        G = G[:, ::-1]
    k.setdefault('smooth', False)
    return b.surface(G, mat, **k)


@layer
def bolt_mat(c, root=.44, tip=.86, spine=.24):
    """稲妻の毛の塗り: 根元は暗く、芯に明線、先は白む"""
    t = c.V
    c.base(GREY, .5)
    c.tone[:] = root + (tip - root) * t ** 1.3
    x = np.abs(c.U * 2 - 1)
    c.tone += np.where(x < .22, spine * (1 - .5 * t), 0) + np.where(x > .80, .10, -.02)
    c.edge, c.ao = 0, .4


@layer
def fur(c, flow=(0, -.2, 1), l=3.4, w=.8, amp=.13):
    """毛並み。flow=毛の流れる向き。細長い房を千鳥に重ねる"""
    f = norm(V(flow))
    t = c.P @ f
    q = np.cross(f, V(0, 1, 0) if abs(f[1]) < .8 else V(1, 0, 0))
    s = c.P @ norm(q) + (c.P @ np.cross(norm(q), f)) * .73
    col = np.floor(s / w)
    ph = _hash1(col, c.seed + 3)
    k = (t / l + ph) % 1
    x = np.abs(s / w - col - .5) * 2
    c.tone += amp * (1.1 * k - .55) + np.where(k > .82 - .25 * x, -amp * 1.5, 0) + (_hash1(col * 3 + np.floor(t / l + ph), c.seed) - .5) * amp * .9


@layer
def glowline(c, pts=(), w=.35, val=.95, halo=.10, both=True):
    """光る線（稲妻の筋・背の芯）。両側に淡い明るみ"""
    P_ = np.abs(c.P) * V(1, 0, 0) + c.P * V(0, 1, 1) if both else c.P
    d, _ = _seg_dist(P_, np.array(pts, float))
    c.tone += halo * np.clip(1 - (d - w) / (w * 3), 0, 1)
    g = int(np.clip(val, 0, 1) * 255)
    c.put((g << 16) | (g << 8) | g, d < w)


@layer
def tomoe(c, center=(0, 0, 0), r=2.4, val=.93, axes=(2, 1)):
    """三つ巴の紋（雷神の太鼓）。axes=(横, 縦) の座標軸に描く"""
    x, y = (c.P[..., axes[0]] - center[axes[0]]) / r, (c.P[..., axes[1]] - center[axes[1]]) / r
    d, a = np.hypot(x, y), np.arctan2(y, x)
    on = np.zeros(d.shape, bool)
    for i in range(3):
        b = i * 2 * math.pi / 3
        on |= np.hypot(x - .46 * math.cos(b), y - .46 * math.sin(b)) < .27
        q = (a - b) % (2 * math.pi)
        on |= (q < 1.9) & (np.abs(d - (.60 + .10 * q)) < .17 * (1 - q / 1.9))
    c.tone = np.where(d < 1.08, .24, c.tone)
    c.tone = np.where(np.abs(d - 1.02) < .09, .80, c.tone)
    g = int(val * 255)
    c.put((g << 16) | (g << 8) | g, on & (d < .95))


def leg_ik(hip, knee, ankle, target, bend=None):
    """二関節の脚を target(y,z) へ届かせる X 回転（度）。hip/knee/ankle は束縛位置の (y,z)。返り値 (上, 下) は束縛からの回転で、下は上に対する相対"""
    h, k, a, T = (np.array(v, float) for v in (hip, knee, ankle, target))
    u, l = k - h, a - k
    lu, ll = np.linalg.norm(u), np.linalg.norm(l)
    d = T - h
    D = np.clip(np.linalg.norm(d), abs(lu - ll) + .05, lu + ll - .05)
    base = math.atan2(d[1], d[0])
    c = math.acos(np.clip((lu * lu + D * D - ll * ll) / (2 * lu * D), -1, 1))
    side = np.sign(u[0] * l[1] - u[1] * l[0]) if bend is None else bend     # 膝の曲がる向きは束縛の姿勢から
    au = base - side * c
    kn = np.array([math.cos(au), math.sin(au)]) * lu
    an = d / max(np.linalg.norm(d), 1e-6) * D
    al = math.atan2(*(an - kn)[::-1])
    du, dl = au - math.atan2(u[1], u[0]), al - math.atan2(l[1], l[0])
    w = lambda x: (math.degrees(x) + 180) % 360 - 180
    return w(du), w(dl - du)


def foil(b, lead, trail, thick, mat, n=6, normal=(0, 1, 0), **k):
    """厚みのあるひれ・翼（魚・鯨・鮫）。lead / trail = 前縁・後縁の制御点（根元→先）。thick=根元の厚み"""
    A, B = np.array(bezier(lead, n)), np.array(bezier(trail, n))
    nr = norm(V(normal))
    k.setdefault('smooth', False)
    for s in (1, -1):
        g = []
        for i in range(n + 1):
            a, q = A[i], B[i]
            h = thick / 2 * (1 - (i / n) ** 1.6) + .02
            g.append([a, a + (q - a) * .28 + nr * s * h, a + (q - a) * .66 + nr * s * h * .62, q])
        G = np.array(g)
        if np.cross(G[1, 0] - G[0, 0], G[0, -1] - G[0, 0]) @ (nr * s) < 0:
            G = G[:, ::-1]
        b.surface(G, mat, two_sided=False, **k)
