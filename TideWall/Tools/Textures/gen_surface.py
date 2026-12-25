"""屋根・木・金属・布・地面のタイリング PBR セット (BC / N / ORM) を作る

  python gen_surface.py                     全セットを本番解像度で書き出す
  python gen_surface.py --only RoofClay     指定セットだけ (カンマ区切り可)
  python gen_surface.py --preview           低解像度の早見だけ (書き出しなし)
  python gen_surface.py --shots             書き出し済みセットを Blender で撮影する

どのセットも「実寸 (mm) の高さ場」を先に組み、法線・AO・粗さ・汚れをそこから導く。
塗装と帆布は無彩色で作り、色はエンジン側の乗算で付ける。
"""
import argparse
import math
import os
import sys
import time
from pathlib import Path

import numpy as np
import scipy.ndimage as ndi

sys.path.insert(0, str(Path(__file__).resolve().parent))
import twtex_b as tb  # noqa: E402
from twtex_b import F, H, Surf, Tile, finish, lerp, luma, lut, smax, smin, sstep  # noqa: E402

SETS = {}


def tileset(name, size, px=2048, ss=2, seed=1, only=("BC", "N", "ORM"), **meta):
    """生成関数の登録。size = 実寸 m"""
    def deco(fn):
        SETS[name] = dict(fn=fn, size=size, px=px, ss=ss, seed=seed, only=only, **meta)
        return fn
    return deco


# ================================================================ 共通の付着物
LICHEN = {  # 縁の色, 内側の色, 中心の抜け
    "white": (H("aeab97"), H("8d8a77"), 0.35),
    "sage": (H("999c7c"), H("787c5f"), 0.25),
    "gold": (H("b28138"), H("906329"), 0.6),
    "black": (H("38342a"), H("2b2923"), 0.0),
    "ash": (H("87857a"), H("69675d"), 0.45),
}


def lichens(T, S, w, count, rmin, rmax, seed, kinds=(("white", 5), ("ash", 4), ("sage", 3), ("gold", 1.2), ("black", 2)),
            ident=None, thick=0.45, power=1.5, alpha=0.9):
    """地衣類の斑。w = 生えやすさ。同じ種類が近くに固まり、部品の段差 (ident) は越えない"""
    px, py = T.pick(w, count, seed)
    r = T.rng(seed + 1)
    grain, edge = T.noise(1.2, 6, 0.4, seed=seed + 2), T.noise(3, 14, 0.8, seed=seed + 6)
    ar = T.cells(2.4, jit=0.95, seed=seed + 3, edge=True)["e"]
    crack = 1 - sstep(0.1, 0.55, ar)
    clump = T.noise(120, 700, 0.6, seed=seed + 4)
    names = [k for k, _ in kinds]
    cum = np.cumsum([v for _, v in kinds]) / sum(v for _, v in kinds)
    cover = T.zeros()
    for i in range(count):
        u = r.random()
        R = rmin * (1 - u * (1 - (rmin / rmax) ** power)) ** (-1 / power)
        idx, xl, yl, _ = T.win(px[i], py[i], R * 1.5)
        at = (int(py[i] / T.p) % T.n, int(px[i] / T.p) % T.n)
        q = float(tb.ndtr(clump[at] * 0.85 + r.normal() * 0.55))
        rim, core, hole = LICHEN[names[int(np.searchsorted(cum, min(q, 0.9999)))]]
        ph, st = r.random() * 3.14, 1 + 0.3 * r.random()
        xa, ya = (xl * math.cos(ph) + yl * math.sin(ph)) * st, yl * math.cos(ph) - xl * math.sin(ph)
        g = grain[idx]
        rr = np.hypot(xa, ya) / (R * T.blob(np.arctan2(ya, xa), r, 0.13, 7, 1.0)) + min(0.16, 0.9 / R) * edge[idx]
        m = 1 - sstep(0.84, 1.03, rr + 0.05 * g)
        if ident is not None:
            m = m * (ident[idx] == ident[at])
        old = r.random()                                  # 古い斑ほど薄く、中が抜ける
        m = m * alpha * (1 - 0.35 * old) * (1 - hole * (0.4 + old) * (1 - sstep(0.2, 0.75, rr + 0.12 * g)))
        m = m * (1 - 0.25 * sstep(0.2, 1.6, -g))
        tone = float(np.exp(r.normal() * 0.16))
        k = sstep(0.5, 0.95, rr + 0.05 * g)
        v = tone * (1 + 0.13 * g) * (1 - 0.4 * crack[idx])
        for ch in range(3):
            a = S.c[..., ch]
            a[idx] = a[idx] * (1 - m) + (core[ch] + (rim[ch] - core[ch]) * k) * v * m
        S.h[idx] = S.h[idx] + thick * m * (0.7 + 0.5 * k + 0.25 * g - 0.7 * crack[idx])
        S.r[idx] = S.r[idx] + (0.93 - S.r[idx]) * m
        cover[idx] = np.maximum(cover[idx], m)
    return cover


MOSS = [(0.0, H("14160b")), (0.35, H("2d3315")), (0.62, H("50582a")), (0.85, H("7b7e40")), (1.0, H("9c9658"))]


def moss(T, S, w, count, rmin, rmax, seed, tall=0.55, power=1.6, dry=0.3, shoot=2.6, clusters=0, reach=45.0,
         spike=0.62, bright=1.0):
    """苔のクッション。w に従って置き、下地より高い所だけ覆う。clusters 個の株元に寄せて帯状に育てる。返り値 = 被覆 0..1"""
    px, py = T.pick(w, count, seed)
    r = T.rng(seed + 1)
    size = np.ones(count)
    if clusters:                                           # 株元から離れるほど小さく疎らに
        sx, sy = T.pick(w, clusters, seed + 7)
        L = T.size
        dd = np.full(count, 1e9)
        rad = reach * np.exp(r.normal(0, 0.5, clusters))
        for a, b, q in zip(sx, sy, rad):
            ex, ey = np.abs(px - a), np.abs(py - b)
            dd = np.minimum(dd, np.hypot(np.minimum(ex, L - ex), np.minimum(ey, L - ey)) / q)
        size = np.clip(1.15 - 0.8 * dd, 0.3, 1.1)
        keep = r.random(count) < np.clip(1.5 - 1.3 * dd, 0.02, 1)
        px, py, size = px[keep], py[keep], size[keep]
    n1 = T.noise(3, 22, 0.8, seed=seed + 2)
    top = T.zeros(-1e9)
    tone = T.zeros(0.5)
    for i in range(len(px)):
        u = r.random()
        R = max(rmin * 0.7, size[i] * rmin * (1 - u * (1 - (rmin / rmax) ** power)) ** (-1 / power))
        idx, xl, yl, _ = T.win(px[i], py[i], R * 1.5)
        rr = np.hypot(xl, yl * r.uniform(0.85, 1.3)) / (R * T.blob(np.arctan2(yl, xl), r, 0.3, 7, 1.0))
        rr = rr * (1 + 0.10 * n1[idx])
        at = (int(py[i] / T.p) % T.n, int(px[i] / T.p) % T.n)
        z = S.h[at] - 0.8 + (R * tall * r.uniform(0.7, 1.15) + 1.0) * np.sqrt(np.maximum(1 - rr * rr, 0))
        z = np.where(rr < 1, z, -1e9)
        m = z > top[idx]
        top[idx] = np.where(m, z, top[idx])
        tone[idx] = np.where(m, F(r.normal(0.5, 0.2)), tone[idx])
    # 茎葉: 小さな星形の房を胞体で近似する
    wx, wy = T.noise(4, 16, 0.8, seed=seed + 3) * 0.7, T.noise(4, 16, 0.8, seed=seed + 4) * 0.7
    c = T.cells(shoot, jit=0.95, seed=seed + 5, x=T.x + wx, y=T.y + wy)
    ang = np.arctan2(c["dy"], c["dx"]) + T.rnd(c, 1) * 6.28
    star = 1 - np.clip(c["f1"] / (shoot * (0.62 + 0.16 * np.cos(ang * 5))), 0, 1)
    fine = star * (0.6 + 0.8 * T.rnd(c, 2))
    top += (fine - 0.25) * shoot * spike + n1 * 0.5
    cov = sstep(-0.35, 0.5, top - S.h)
    # 株のまわりに溜まる土
    S.put(np.clip(T.blur(cov, 6) * 1.3, 0, 0.7), H("2a2418"), 0.95)
    t = np.clip(0.06 + 0.60 * fine + 0.35 * (tone - 0.5) + 0.05 * n1 + 0.18 * sstep(0, 9, top - S.h), 0, 1)
    col = lut(t, MOSS)
    d = sstep(1.0 - dry, 1.25 - dry, tone + 0.18 * n1 + 0.25 * (fine - 0.4))[..., None]
    col = col * (1 - d) + d * (H("75603a") * (0.40 + 0.9 * fine[..., None]))
    S.put(cov, col * F(bright), 0.95, 0.0)
    S.h = np.where(top > S.h, top, S.h)
    return cov


# ================================================================ 屋根
@tileset("RoofClay", 2.0, seed=11, shot="roof")
def roof_clay(T):
    """手作りの平瓦 (尾の丸いビーバーテール形) の二重葺き。露出 14.3 cm、幅 16.7 cm"""
    rows, cols = 14, 12
    E, W = T.size / rows, T.size / cols
    r = T.rng(1)
    e1, e2 = T.noise(16, 80, 1.3, seed=2), T.noise(2.5, 14, 1.1, seed=3)
    und = T.noise(18, 120, 1.6, seed=4)
    wipe = T.noise(2.4, 26, 0.9, sy=11, seed=5) * sstep(-0.9, 1.0, T.noise(25, 140, 1, seed=9))
    grit = T.noise(0.9, 4.2, 0.35, seed=6)
    cloud = T.noise(12, 160, 1.3, seed=7)
    pc = T.cells(8, jit=0.95, seed=8)
    pit = (1 - sstep(0.35, 1.0, pc["f1"] / (0.6 + 2.2 * T.rnd(pc, 1) ** 3))) * (T.rnd(pc, 2) > 0.6)
    Z, ID = T.zeros(-1e9), np.zeros((T.n, T.n), np.int32)
    B, D, FL, CL, WP = T.zeros(), T.zeros(), T.zeros(), T.zeros(), T.zeros()
    N = rows * cols
    pal = [(H("9c6042"), .32), (H("a27050"), .08), (H("87503c"), .27), (H("704a3a"), .18), (H("62443e"), .09), (H("4b3b32"), .06)]
    pw = np.array([q for _, q in pal])
    kind = r.choice(len(pal), N, p=pw / pw.sum())
    base = np.array([pal[k][0] for k in kind]) * np.exp(r.normal(0, 0.11, (N, 1)) + r.normal(0, 0.035, (N, 3)))
    flash = np.array([pal[k][0] for k in r.choice([3, 4, 5, 1, 0], N, p=[.3, .22, .22, .1, .16])])
    flk = np.clip(r.beta(1.1, 2.2, N), 0, 0.8)
    for c in range(rows):
        for k in range(cols):
            i = c * cols + k
            cx = (k + 0.5 + 0.5 * (c % 2)) * W + r.normal(0, 1.5)
            cy = (c + 1) * E + r.normal(0, 2.0) + (r.uniform(5, 10) if r.random() < 0.05 else 0)
            hw, R, sk = W / 2 - r.uniform(0.2, 2.2), r.uniform(95, 110), r.normal(0, 4)
            th = math.radians(r.normal(0, 0.55))
            idx, xl, yl, w = T.win(cx, cy - 100, 92, 122)
            b0 = 100 - yl
            a, b = xl * math.cos(th) + b0 * math.sin(th), b0 * math.cos(th) - xl * math.sin(th)
            ox, oy = r.uniform(0, T.size, 2)
            n1, n2 = T.off(e1, w, ox, oy), T.off(e2, w, ox, oy)
            cl, un = T.off(cloud, w, ox, oy), T.off(und, w, oy, ox)
            d = smin(R - np.hypot(a - sk, b - R), hw - np.abs(a), 9.0)
            d = np.where(b < R, d, hw - np.abs(a)) + 0.8 * n1 + 0.16 * n2
            # 欠け: 縁を食う小さな欠けと、表面だけ剥がれた貝殻状の跡
            fl = np.zeros_like(d)
            dh = np.zeros_like(d)
            for _ in range(r.poisson(1.5)):
                t = r.normal(0, 0.55)
                ac, bc = sk + R * math.sin(t), R - R * math.cos(t)
                if abs(ac) > hw:
                    ac, bc = math.copysign(hw, ac), r.uniform(40, 130)
                rc = 1.5 + 9 * r.random() ** 3
                q = np.hypot(a - ac, (b - bc) * r.uniform(0.7, 1.3)) * (1 + 0.05 * n2 + 0.10 * n1)
                d = np.minimum(d, q - rc)
                rf = rc * r.uniform(1.4, 2.4) + 3
                m = 1 - sstep(rf - 1.2, rf, q)
                fl = np.maximum(fl, m)
                dh = np.maximum(dh, m * (0.8 + 3.0 * (1 - np.clip(q / rf, 0, 1))))
            if r.random() < 0.10:          # 霜で剥がれた面
                ac, bc, rf = r.uniform(-50, 50), r.uniform(20, 120), r.uniform(12, 30)
                q = np.hypot(a - ac, (b - bc) * 0.7) * (1 + 0.22 * n1 + 0.07 * n2)
                m = 1 - sstep(rf - 1.6, rf, q)
                fl, dh = np.maximum(fl, m * 0.8), np.maximum(dh, m * (0.9 + 0.12 * n2 + 0.25 * n1))
            if r.random() < 0.07:          # 焼き割れ
                q = np.abs(a - r.uniform(-45, 45) - 3.5 * n1 - 0.5 * n2 - (b - 60) * r.normal(0, 0.12))
                dh = dh + 1.5 * (1 - sstep(0.25, 0.9, q)) * sstep(0, 25, r.uniform(70, 160) - b)
            u, v = a / hw, b / E
            h = 13.0 * (1 - v) + r.normal(0, 0.9)
            h = h - u * u * r.normal(1.4, 1.4) + (v - 0.4) ** 2 * r.normal(0.5, 2.2) + u * (v - 0.3) * r.normal(0, 2.0)
            h = h + 0.45 * un + T.off(wipe, w, ox, oy) * r.uniform(0.03, 0.16) + T.off(grit, w, ox, oy) * r.uniform(0.08, 0.17)
            if r.random() < 0.5:           # 指でならした縦溝
                nf, sp = r.integers(3, 6), r.uniform(15, 22)
                q = (a - r.normal(0, 6) - 5 * r.normal() * np.sin(b / r.uniform(60, 110) + r.random() * 6)) / (sp * (1 - 0.12 * v)) + 0.05 * n1
                g = (0.5 + 0.5 * np.cos(6.2832 * q)) ** 1.6
                h = h - r.uniform(0.4, 0.95) * g * (1 - sstep(nf / 2 - 0.35, nf / 2 + 0.1, np.abs(q))) * sstep(8, 30, b)
            h = h - 0.9 * T.off(pit, w, ox, oy) * r.uniform(0.3, 1.0) - dh
            fw = r.uniform(2.6, 4.2)       # 厚み (小口) が見える幅
            h = h - 1.6 * (1 - np.clip((d - fw) / 4.5, 0, 1)) ** 2 - 8.0 * np.clip(1 - d / fw, 0, 1)
            ph = r.uniform(0, 6.28)
            kf = sstep(-0.5, 0.9, math.cos(ph) * u + math.sin(ph) * (v - 0.5) * 1.6 + 0.45 * cl + r.normal(0, 0.3)) * flk[i]
            m = (d > 0) & (h > Z[idx])
            for buf, val in ((Z, h), (ID, i), (B, b), (D, d - fw), (FL, fl), (CL, cl), (WP, kf)):
                buf[idx] = np.where(m, val, buf[idx])
    S = Surf(T, rough=0.86)
    S.h = Z
    # ---- 素地の色
    fine = T.noise(1.0, 7, 0.5, seed=20)
    S.c = base[ID].astype(F)
    S.put(WP, flash[ID].astype(F))
    S.gain(np.exp(0.11 * CL + 0.08 * fine + 0.06 * T.noise(5, 40, 1, seed=21)))
    spk = T.cells(4.2, jit=0.95, seed=22)
    sp = (1 - sstep(0.25, 0.85, spk["f1"] / (0.35 + 0.8 * T.rnd(spk, 1) ** 2))) * (T.rnd(spk, 2) > 0.55)
    S.put(sp * 0.55, np.where((T.rnd(spk, 3) > 0.35)[..., None], H("3a2a22"), H("cfa57f")))
    fresh = (base[ID] * 1.15 + H("a4573a") * 0.25).astype(F)
    S.put(FL * (0.55 + 0.2 * fine), fresh, 0.93)
    S.put((1 - sstep(0.0, 3.0, np.abs(D) + 0.9 * fine)) * sstep(-0.3, 1.4, CL) * 0.5, fresh)       # 擦れた稜
    S.mul(sstep(0.3, -2.2, D) * 0.45, 0.55)                                                       # 小口は汚れて暗い
    # ---- 重なりの影と、段の足もとに溜まる汚れ
    k = max(3, int(round(5.2 / T.p)) | 1)
    step = ndi.maximum_filter(Z, size=k, mode="wrap") - Z
    foot = sstep(3.5, 8.0, step) * (D > -0.5)
    wet = np.clip(T.blur(foot, 10) * 2.6, 0, 1)
    dirt = T.uni(8, 260, 1.0, seed=23)
    S.put(np.clip(wet * (0.35 + 0.9 * dirt), 0, 1) * 0.75, H("2f2820"), 0.9)
    # 黒ずみ: 藻の膜。粒の細かい斑が集まって面になる
    soot = T.uni(60, 900, 1.0, seed=24)
    sus = T.rng(26).random(N)[ID].astype(F)
    spot, spot2 = T.uni(1.6, 9, 0.3, seed=25), T.uni(9, 50, 0.8, seed=31)
    film = sstep(0.72, 1.12, 0.42 * soot + 0.34 * spot + 0.30 * spot2 + 0.24 * sus)
    S.put(film * 0.74, H("3a362f"), 0.9)
    S.put(sstep(0.75, 1.1, 0.5 * T.uni(50, 600, 0.9, seed=32) + 0.35 * spot2 + 0.35 * wet + 0.12 * spot) * 0.45, H("4b4c31"))
    run = T.uni(5, 40, 0.8, sy=9, seed=27)
    S.put(sstep(0.62, 0.95, run) * sstep(0, 0.6, 1 - B / E) * 0.28, H("4a3a2c"))
    # ---- 地衣と苔
    host = (T.rng(28).random(N) ** 1.4)[ID].astype(F)
    w = (0.04 + host) * (1 - np.clip(wet * 1.5, 0, 1)) * (0.12 + sstep(-0.4, 1.2, T.noise(100, 600, 1, seed=29))) * (D > 1)
    lichens(T, S, w, 2200, 1.6, 15, 30, ident=ID)
    damp = sstep(0.35, 0.95, T.uni(40, 700, 0.9, seed=40))
    wm = np.clip(T.blur(foot, 3.2) * 1.6 - 0.15, 0, 1) * (0.03 + damp) * (0.25 + (B > E * 0.55))
    moss(T, S, wm, 5200, 2.6, 15, 50, tall=0.5, clusters=150, reach=34)
    # ---- 尾の下の隙間 (AO と色の両方で締める)。浮き具合は場所で変わる
    k2 = max(3, int(round(3.4 / T.p)) | 1)
    lift = 0.35 + 0.65 * sstep(0.25, 0.75, T.uni(60, 260, 1, seed=41))
    gap = sstep(4.5, 9.0, ndi.maximum_filter(S.h, size=k2, mode="wrap") - S.h) * (D > -1.0) * lift
    S.mul(gap * 0.8, 0.25)
    S.h -= 2.0 * gap
    return finish(T, S, ao_radius=46, ao_gain=1.15, extra_ao=1 - 0.45 * gap)


# ================================================================ 木
def knots(T, items, sx=1.6, ellip=1.6):
    """節。items = [(x, y, 半径), ...] (mm)。木目が節をよけて流れる縦変位と、最寄りの節の (距離/半径, 番号, 局所x, 局所y)"""
    W, near = T.zeros(), T.zeros(99.0)
    ID, dx, dy = np.full((T.n, T.n), -1, np.int32), T.zeros(), T.zeros()
    for i, (x, y, a) in enumerate(items):
        idx, xl, yl, _ = T.win(x, y, min(a * 9 * sx, T.size * 0.49), min(a * 7, T.size * 0.49))
        q = (xl / sx) ** 2 + yl ** 2
        fall = np.exp(-q / (3.4 * a) ** 2)
        W[idx] = W[idx] - yl * a * a / np.maximum(q, a * a) * fall
        k = np.hypot(xl / ellip, yl) / a
        m = k < near[idx]
        for buf, v in ((near, k), (ID, i), (dx, xl), (dy, yl)):
            buf[idx] = np.where(m, v, buf[idx])
    return W, near, ID, dx, dy


def checks(T, specs, seed, xrange=None, jag=0.5):
    """繊維に沿う乾燥割れの深さ (mm) を、まっすぐな木目の座標で描く。
    specs = [(本数, 長さ範囲, 幅範囲, 深さ/幅, よじれ mm), ...]"""
    r = T.rng(seed)
    out = T.zeros()
    slow, quick = T.line(60, 700, 1.4, seed + 1), T.line(4, 40, 0.8, seed + 2)
    dens = T.uni(120, 900, 1.0, sx=2, seed=seed + 3)
    n, p = T.n, T.p
    for cnt, Ls, ws, dep, amp in specs:
        k = 0
        while k < cnt:
            x0, y0 = r.random(2) * T.size
            if r.random() > dens[int(y0 / p) % n, int(x0 / p) % n] ** 1.5 + 0.05:
                continue
            k += 1
            L = math.exp(r.uniform(math.log(Ls[0]), math.log(Ls[1])))
            wd = ws[0] + (ws[1] - ws[0]) * r.random() ** 1.6
            seg = 1 if L < 250 else r.integers(1, 4)       # 長い割れは少しずつ段違いに続く
            for j in range(seg):
                l2 = L / seg * r.uniform(0.9, 1.35)
                xa, ya = x0 + L / seg * j - l2 * 0.1, y0 + (r.normal(0, 3.5) if j else 0)
                c = np.arange(int(xa / p), int((xa + l2) / p) + 1)
                if len(c) < 4:
                    continue
                t = np.linspace(0, 1, len(c), dtype=F)
                o = r.integers(0, n)
                env = np.maximum(np.sin(math.pi * t), 0) ** 0.55 * (1 + 0.28 * quick[(c + o) % n]) * (0.75 + 0.35 * np.sin(6.28 * (t * r.uniform(0.6, 1.6) + r.random())))
                path = amp * slow[(c + o) % n] + jag * 0.35 * quick[(c * 2 + o) % n]
                path = path - path[0]
                half = np.maximum(wd / 2 * env, 0.02)
                rr = int((abs(path).max() + wd) / p) + 3
                rows = np.arange(int(ya / p) - rr, int(ya / p) + rr + 1)
                d = np.abs((rows[:, None] + 0.5) * p - ya - path[None, :])
                h2 = np.maximum(half, 0.75 * p)
                v = np.clip(1 - (d / h2) ** 1.5, 0, 1) * wd * dep * np.minimum(env, 1) * np.minimum(half / h2, 1)
                idx = np.ix_(rows % n, c % n)
                out[idx] = np.maximum(out[idx], v)
    return out


RING = [(0, -1.0), (0.05, -1.0), (0.16, -0.7), (0.34, 0.25), (0.6, 0.6), (0.88, 1.0), (0.96, 0.7), (1.0, -1.0)]


def ring_phase(T, tri, hb, depth, count, seed, wob=0.8):
    """年輪の位相。tri = 髄の線からの距離, hb = 帯の半幅, depth = 髄の深さ, count = 半幅あたりの年輪数。
    髄が浅い所では木目が山形 (板目) に、離れるほど細かい柾目になる。返り値 (0..1 の位相, 年輪番号)"""
    k = np.clip(tri / hb, 0, 4)
    q = np.sqrt(tri * tri + (depth * np.maximum(1 - k * k, 0)) ** 2) * (count / hb)
    r = T.rng(seed)
    g = ndi.gaussian_filter1d(r.standard_normal(4096), 9, mode="wrap")      # 年ごとの成長むら (1/8 年輪刻み)
    g = (g / g.std() * wob).astype(F)
    q = q + g[(q * 8).astype(np.int32) % 4096]
    i = np.floor(q)
    return q - i, i.astype(np.int32)


def scoops(T, cx, cy, Rx, Ry, seed, jit=0.8, z=0.5, skew=0.4, ang=12.0, var=0.35, wx=0.0, wy=0.0, top=False):
    """工具の当たり跡。1 打ごとに曲率・向き・深さの違う皿形を重ね、最も深い面を残す (top=True なら凸面の最も高い所)。
    返り値 = 高さ mm, 番号, 局所 x, 局所 y"""
    n, L = T.n, T.size
    nx, ny = max(3, round(L / cx)), max(3, round(L / cy))
    cw, ch = L / nx, L / ny
    r = T.rng(seed)
    N = nx * ny
    qx = (0.5 + jit * (r.random(N) - 0.5)).astype(F)
    qy = (0.5 + jit * (r.random(N) - 0.5)).astype(F)
    th = np.radians(r.normal(0, ang, N))
    ct, st = np.cos(th).astype(F), np.sin(th).astype(F)
    kx, ky = [(np.exp(r.normal(0, var, N)) / (2 * R)).astype(F) for R in (Rx, Ry)]
    sk = r.normal(0, skew, N).clip(-0.85, 0.85).astype(F)
    z0 = (z * r.normal(0, 1, N)).clip(-1.8 * z, 1.8 * z).astype(F)
    H0, ID, DX, DY = np.empty((n, n), F), np.empty((n, n), np.int32), np.empty((n, n), F), np.empty((n, n), F)
    X = np.broadcast_to(T.x + wx, (n, n))
    Y = np.broadcast_to(T.y + wy, (n, n))

    def run(b):
        gx, gy = X[b] / F(cw), Y[b] / F(ch)
        ix, iy = np.floor(gx).astype(np.int32), np.floor(gy).astype(np.int32)
        best = np.full(gx.shape, 1e9, F)
        bi, bx, by = np.zeros(gx.shape, np.int32), np.zeros(gx.shape, F), np.zeros(gx.shape, F)
        for di in (-1, 0, 1):
            row = (iy + di) % ny * nx
            for dj in (-1, 0, 1):
                q = row + (ix + dj) % nx
                ex = (gx - ix - dj - qx.take(q)) * F(cw)
                ey = (gy - iy - di - qy.take(q)) * F(ch)
                c, s_ = ct.take(q), st.take(q)
                u, v = ex * c + ey * s_, ey * c - ex * s_
                h = kx.take(q) * u * u * (1 + sk.take(q) * np.sign(u)) + ky.take(q) * v * v + z0.take(q)
                m = h < best
                best = np.where(m, h, best)
                bi, bx, by = np.where(m, q, bi), np.where(m, u, bx), np.where(m, v, by)
        H0[b], ID[b], DX[b], DY[b] = best, bi, bx, by

    tb.par(run, n, 128)
    return (-H0 if top else H0), ID, DX, DY


@tileset("TimberOak", 2.0, seed=21, shot="beam")
def timber_oak(T):
    """手斧で仕上げた古いオークの梁。木目は U 方向。梁の幅は任意なので、面の中に継ぎ目は作らない"""
    r = T.rng(1)
    items = [(r.uniform(0, 2000), (i + r.uniform(0.2, 0.8)) * 2000 / 7, r.uniform(9, 22)) for i in range(7)]
    kW, kn, kid, kdx, kdy = knots(T, items)
    W = 8.5 * T.noise(260, 900, 1.2, sx=3.0, seed=2) + 1.7 * T.noise(45, 220, 1.2, sx=5, seed=3) + kW
    P = (T.y + W) % T.size
    # ---- 年輪: 髄の位置が違う 7 本ぶんの帯をなめらかにつなぐ
    B = r.uniform(0.75, 1.3, 7)
    ed = np.concatenate([[0], np.cumsum(B / B.sum() * T.size)])
    band = np.minimum(np.searchsorted(ed, np.arange(2001) + 0.5, side="right") - 1, 6)[P.astype(np.int32)]
    hb = np.diff(ed) / 2
    dep = np.stack([np.clip(r.uniform(18, 48) + 15 * T.line(500, 2000, 1.0, 10 + i), 9, 80) for i in range(7)]).astype(F)
    D = dep[band, np.broadcast_to(np.arange(T.n), P.shape)]
    HB = hb.astype(F)[band]
    CN = np.round(hb / r.uniform(2.4, 3.6, 7)).astype(F)[band]
    tri = np.abs(P - ((ed[1:] + ed[:-1]) / 2).astype(F)[band])
    t, ri = ring_phase(T, tri + 0.8 * T.noise(8, 60, 1, sx=6, seed=4), HB, D, CN, 5)
    ring = lut(t, RING)
    early = sstep(0.3, -0.7, ring)
    rr = T.rng(6).random(512).astype(F)[(ri + band * 57) % 512]
    # ---- 繊維と導管
    fib = T.warp(T.noise(0.9, 6, 0.35, sx=42, seed=7), 0, W)
    fib2 = T.warp(T.noise(4, 40, 0.8, sx=26, seed=8), 0, W)
    pore = sstep(0.75, 1.7, T.warp(T.noise(0.9, 2.8, 0.1, sx=11, seed=9), 0, W)) * (0.15 + early)
    crack = T.warp(checks(T, [(20, (380, 1600), (1.8, 5.2), 2.0, 2.2), (110, (90, 420), (0.7, 2.0), 1.8, 1.2),
                              (1100, (18, 150), (0.25, 0.8), 1.4, 0.5)], 20), 0, W)
    # ---- 手斧の削り跡: 浅い皿形の連なり。所々に粗取りの斧目
    scoop, sid, _u, _v = scoops(T, 84, 122, 340, 900, 32, wx=6 * T.noise(60, 300, 1, seed=30), wy=8 * T.noise(60, 300, 1, seed=31))
    amp = 0.35 + 0.9 * T.uni(250, 1200, 1, seed=33)
    scoop = T.blur(scoop - scoop.mean(), 1.3) * amp
    axe = T.zeros()
    for _ in range(34):
        L, an = r.uniform(35, 105), math.radians(r.choice([-1, 1]) * r.uniform(58, 82))
        idx, xl, yl, _w = T.win(*(r.random(2) * 2000), 62)
        s, q = xl * math.cos(an) + yl * math.sin(an), -xl * math.sin(an) + yl * math.cos(an)
        cut = np.where(q < 0, np.clip(1 + q / 0.9, 0, 1), np.clip(1 - q / 6.5, 0, 1)) * np.clip(1 - (2 * np.abs(s) / L) ** 4, 0, 1)
        axe[idx] = np.maximum(axe[idx], cut * r.uniform(0.7, 1.7))
    # ---- 虫食い穴
    hole = T.zeros()
    for _ in range(6):
        hx, hy = r.random(2) * 2000
        for _k in range(r.integers(8, 22)):
            q = r.uniform(0.7, 1.15)
            idx, xl, yl, _w = T.win(hx + r.normal(0, 45), hy + r.normal(0, 16), 4)
            hole[idx] = np.maximum(hole[idx], 1 - sstep(q - 0.35, q + 0.25, np.hypot(xl, yl)))
    # ---- 節
    rad = np.array([q[2] for q in items], F)
    km = 1 - sstep(0.90, 1.04, kn + 0.03 * fib2)
    kr = np.where(kid >= 0, kn, 0)
    krt = (kr * rad[kid] / 2.3 + 0.35 * T.noise(6, 40, 1, seed=14)) % 1
    ka = np.arctan2(kdy, kdx)
    kc = np.abs(np.sin(ka * 1.5 + T.rng(13).random(16).astype(F)[kid] * 6 + 0.4 * T.noise(5, 30, 1, seed=15) * kr)) * np.maximum(kr, 0.02)
    kcr = km * (1 - sstep(0.02, 0.09, kc)) * sstep(1.0, 0.7, kr)                   # 放射状の割れ
    kedge = np.exp(-((kn - 1.0) / 0.09) ** 2) * (kn < 1.6)
    # ---- 高さ
    S = Surf(T, rough=0.8)
    wear = T.uni(120, 900, 1, sx=2, seed=35)
    rel = 0.32 * ring * (0.5 + 0.8 * wear) + 0.15 * fib + 0.22 * fib2
    knot_h = 0.8 * sstep(1, 0.5, kr) + 0.2 * np.cos(krt * 6.283) - 2.2 * kcr
    S.h = scoop - axe - 2.6 * hole - crack + rel * (1 - km) + knot_h * km - 0.5 * pore * (1 - km) - 0.7 * kedge
    # ---- 色
    S.c = lut(np.clip(0.5 + 0.16 * T.noise(90, 900, 1, sx=3, seed=40) + 0.14 * fib2 + 0.20 * (rr - 0.5), 0, 1),
              [(0, H("382a20")), (0.35, H("4b382a")), (0.65, H("5d4736")), (1, H("705843"))])
    S.put(early * 0.55, H("33251b"))
    S.gain(np.exp(0.08 * ring + 0.15 * fib))
    S.put(pore * 0.6, H("1f1610"))
    S.put(km * 0.9, lut(np.clip(kr + 0.10 * np.cos(krt * 6.283) + 0.05 * fib, 0, 1),
                        [(0, H("3f2a1d")), (0.5, H("352318")), (0.85, H("271a13")), (1, H("1a120d"))]))
    S.put(kedge * 0.6, H("1c1410"))
    hi = T.hump(scoop, 24, 1.1)
    lum = 0.13 * T.blur(hi, 9) + 0.22 * ring + 0.20 * fib + 0.18 * fib2
    grey = sstep(0.25, 1.05, 0.30 + lum + 0.75 * (T.uni(70, 900, 1.1, sx=3, seed=41) - 0.4))
    S.put(grey * 0.70 * (1 - 0.6 * km), lut(np.clip(0.5 + 0.2 * fib + 0.12 * ring, 0, 1), [(0, H("615a50")), (1, H("8f877b"))]), 0.88)
    S.put(np.clip(-hi, 0, 1) * 0.32 * T.uni(30, 300, 1, seed=42), H("261d16"))
    iron = sstep(0.80, 0.99, T.uni(14, 90, 0.9, sx=9, seed=43))                    # 鉄と渋が反応した黒い流れ
    S.put(iron * 0.5, H("231e1b"))
    dk = np.clip(crack / 1.1, 0, 1)
    S.put(sstep(0.0, 1.0, T.blur(dk, 2.2, 1.6)) * 0.35, H("2b2018"))
    S.put(np.maximum(dk, kcr) * 0.93, H("0f0b08"), 0.95)
    S.put(hole * 0.95, H("0c0907"), 0.95)
    S.put(np.clip(axe, 0, 1) * 0.35, H("2c2017"))
    S.r += 0.05 * fib - 0.10 * np.clip(hi, 0, 1) * (1 - grey) + 0.04 * early
    return finish(T, S, ao_radius=22, ao_gain=1.0, extra_ao=1 - 0.55 * np.maximum(dk, hole))


def grain_fields(T, crack_specs):
    """板ごとに場所をずらして使い回す木目の素材 (木目は U 方向)"""
    return dict(
        WN=T.noise(300, 900, 1.2, sx=2.5, seed=2), WM=T.noise(50, 200, 1.2, sx=5, seed=3),
        FIB=T.noise(0.9, 6, 0.35, sx=42, seed=7), FIB2=T.noise(4, 40, 0.8, sx=26, seed=8),
        PORE=T.noise(0.9, 2.8, 0.1, sx=11, seed=9), JIT=T.noise(8, 60, 1, sx=6, seed=4), CR=checks(T, crack_specs, 20),
        LINE=[T.line(500, 2000, 1.0, 40 + i) for i in range(6)])


def plank_grain(T, G, r, bi, win, xg, yl, w, kW, rw=(2.3, 4.6)):
    """1 枚の板の木目。髄の位置と深さを板ごとに変えて、板目・柾目が混ざるようにする"""
    ox, oy = r.uniform(0, T.size, 2)
    P = yl + 5 * T.off(G["WN"], win, ox, oy) + 1.4 * T.off(G["WM"], win, ox, oy) + kW
    pc, d0 = r.uniform(-0.95, 0.95) * w, r.uniform(12, 70)
    ln = np.roll(G["LINE"][bi % 6], r.integers(T.n))[np.arange(win[2], win[3]) % T.n]
    dep = np.clip(d0 + 16 * ln[None, :], 7, 120).astype(F)
    t, ri = ring_phase(T, np.abs(P - pc) + 0.6 * T.off(G["JIT"], win, ox, oy), 500.0, dep, round(500 / r.uniform(*rw)), 60 + bi)
    ring = lut(t, RING)
    g = dict(P=P, ring=ring, ox=ox, oy=oy, rr=T.rng(70 + bi).random(512).astype(F)[ri % 512])
    g["fib"], g["fib2"] = T.sample(G["FIB"], xg + ox, P + oy), T.sample(G["FIB2"], xg + ox, P + oy)
    g["pore"] = sstep(0.8, 1.7, T.sample(G["PORE"], xg + ox, P + oy)) * (0.15 + sstep(0.3, -0.7, ring))
    g["crack"] = T.sample(G["CR"], xg + ox, P + oy)
    return g


@tileset("WoodPlank", 2.0, seed=31, shot="ground")
def wood_plank(T):
    """床・足場・桟橋の板。板は U 方向、幅 15〜22 cm。継ぎ手は根太 (50 cm 間隔) の上で互い違い"""
    r = T.rng(1)
    nb = 11
    wd = r.uniform(0.82, 1.2, nb)
    ed = np.concatenate([[0], np.cumsum(wd / wd.sum() * T.size)])
    boards = []                                                    # (左端 x, 長さ, 中心 y, 幅)
    last = -1
    for j in range(nb):
        k = r.choice([q for q in range(4) if q != last])
        last = k
        cut = [250 + 500 * k] + ([250 + 500 * ((k + 2) % 4)] if r.random() < 0.35 else [])
        cut = sorted(cut)
        for i, x0 in enumerate(cut):
            L = (cut[(i + 1) % len(cut)] - x0) % T.size or T.size
            boards.append((x0, L, (ed[j] + ed[j + 1]) / 2, ed[j + 1] - ed[j]))
    items = []
    for x0, L, yc, w in boards:
        for _ in range(r.poisson(1.1 * L / 1000)):
            items.append(((x0 + r.uniform(80, L - 80)) % T.size, yc + r.uniform(-0.36, 0.36) * w, r.choice([r.uniform(4, 9), r.uniform(9, 19)])))
    kW, kn, kid, kdx, kdy = knots(T, items, sx=1.4, ellip=1.4)
    G = grain_fields(T, [(16, (200, 900), (0.9, 2.6), 2.0, 1.5), (120, (60, 320), (0.4, 1.3), 1.8, 1.0),
                         (900, (18, 110), (0.25, 0.7), 1.4, 0.4)])
    edge = T.noise(12, 200, 1.1, sx=3, seed=10)
    chip = T.noise(3, 16, 0.8, sx=2.5, seed=11)
    keys = ("h", "ring", "fib", "fib2", "pore", "crack", "de", "tone", "nail", "stain", "late", "rr", "wear", "endw")
    B = {k: T.zeros() for k in keys}
    B["h"][:] = -12
    BID = np.full((T.n, T.n), -1, np.int32)
    nails = []
    for bi, (x0, L, yc, w) in enumerate(boards):
        idx, xl, yl, win = T.win(x0 + L / 2, yc, L / 2 + 2, w / 2 + 3)
        xg, x = xl + F(x0 + L / 2), xl + F(L / 2)
        g = plank_grain(T, G, r, bi, win, xg, yl, w, kW[idx])
        P, ring, fib, fib2, cr, ox, oy = (g[k] for k in ("P", "ring", "fib", "fib2", "crack", "ox", "oy"))
        g1, g2 = r.uniform(1.0, 3.2), r.uniform(1.0, 2.4)
        hw, hl = w / 2 - g1, L / 2 - g2 / 2
        en, ch = T.off(edge, win, ox, oy), T.off(chip, win, ox, oy)
        dy_ = hw - np.abs(yl) + 0.55 * en + 0.25 * ch - 1.6 * sstep(1.0, 2.4, en)
        dx_ = hl - np.abs(xl + yl * r.normal(0, 0.006)) + 0.4 * ch
        for side in (0, 1):                                        # 木口から入る割れ
            for _ in range(r.integers(1, 4)):
                l2, y2, w2 = 30 + 230 * r.random() ** 2, r.uniform(-0.42, 0.42) * w, r.uniform(0.8, 2.6)
                q = (x if side == 0 else L - x) / l2
                yy = P - y2 + 1.1 * T.off(G["JIT"], win, oy, ox) + 0.5 * ch
                cr = np.maximum(cr, 2 * w2 * np.clip(1 - np.abs(yy) / (w2 / 2 * np.clip(1 - q, 0, 1) ** 0.7 + 1e-3), 0, 1) * (q < 1))
        u = yl / hw
        wear = np.clip(T.off(G["WN"], win, oy, ox) * 0.5 + 0.55, 0, 1) * (1 - u * u * 0.6)
        h = r.normal(0, 0.8) + u * r.normal(0, 0.7) + (u * u - 0.33) * r.normal(0.7, 0.7)
        h = h + 0.30 * ring * (1.15 - 0.6 * wear) + 0.13 * fib + 0.20 * fib2 - 0.45 * g["pore"] - cr
        if r.random() < 0.45:                                      # 丸鋸の挽き目
            lam, R = r.uniform(5, 9), r.uniform(250, 420)
            h = h + 0.10 * np.sin(6.283 * (x + np.sqrt(np.maximum(R * R - (yl + w) ** 2, 1.0))) / lam) * sstep(0.2, 0.9, T.off(G["JIT"], win, oy, ox))
        re = r.uniform(2.6, 5.0)
        q = np.clip(1 - np.minimum(dy_, dx_ * 1.7) / re, 0, 1)
        h = h - re * 0.9 * (1 - np.sqrt(np.maximum(1 - q * q, 0)))
        d = np.minimum(dy_, dx_)
        m = d > 0
        ew = np.exp(-np.minimum(x, L - x) / r.uniform(25, 60))
        for key, v in (("h", h), ("ring", ring), ("fib", fib), ("fib2", fib2), ("pore", g["pore"]), ("crack", cr), ("de", d), ("wear", wear),
                       ("rr", g["rr"]), ("endw", ew)):
            B[key][idx] = np.where(m, v, B[key][idx])
        BID[idx] = np.where(m, bi, BID[idx])
        xs = [20, L - 20] + [a for a in np.arange(500, L - 100, 500)]
        for a in xs:
            for sgn in (-1, 1):
                nails.append((x0 + a + r.normal(0, 4), yc + sgn * (w / 2 - r.uniform(24, 34)), bi))
    ok = BID >= 0
    S = Surf(T, rough=0.8)
    # ---- 節
    rad = np.array([q[2] for q in items], F)
    fib, fib2, ring = B["fib"], B["fib2"], B["ring"]
    km = (1 - sstep(0.90, 1.04, kn + 0.03 * fib2)) * ok
    kr = np.where(kid >= 0, kn, 0)
    krt = (kr * rad[kid] / 2.0 + 0.35 * T.noise(6, 40, 1, seed=14)) % 1
    kc = np.abs(np.sin(np.arctan2(kdy, kdx) * 1.5 + T.rng(13).random(64).astype(F)[kid] * 6 + 0.4 * T.noise(5, 30, 1, seed=15) * kr)) * np.maximum(kr, 0.02)
    kcr = km * (1 - sstep(0.02, 0.10, kc)) * sstep(1.0, 0.7, kr)
    kedge = np.exp(-((kn - 1.0) / 0.09) ** 2) * (kn < 1.6) * ok
    S.h = B["h"] * (1 - 0.3 * km) + km * (0.5 + 0.15 * np.cos(krt * 6.283)) - 2.0 * kcr - 0.7 * kedge
    S.h[~ok] = (-9 + 1.6 * T.noise(3, 40, 1, seed=16))[~ok]
    # ---- 色: 灰色に枯れた表面と、踏まれて出た木地
    nb2 = len(boards)
    tone = np.exp(T.rng(80).normal(0, 0.17, nb2)).astype(F)
    warm = np.clip(T.rng(81).beta(1.6, 2.6, nb2), 0, 0.9).astype(F)
    wood = lut(np.clip(0.5 + 0.16 * fib2 + 0.24 * (B["rr"] - 0.5) + 0.10 * T.noise(60, 700, 1, sx=2, seed=17), 0, 1),
               [(0, H("453223")), (0.4, H("5f4733")), (0.7, H("725843")), (1, H("866a50"))])
    ash = lut(np.clip(0.5 + 0.17 * fib2 + 0.16 * fib + 0.16 * ring, 0, 1), [(0, H("48423a")), (0.5, H("675f55")), (1, H("888074"))])
    S.c = wood
    S.put(sstep(0.3, -0.7, ring) * 0.45, H("45321f"))
    gm = np.clip(0.88 - warm[BID] * 0.9 - 0.45 * (B["wear"] - 0.5) + 0.12 * ring + 0.12 * T.noise(30, 300, 1, sx=3, seed=18), 0.05, 0.95)
    S.put(gm, ash, 0.86)
    S.gain(np.exp(0.13 * fib + 0.07 * ring) * tone[BID])
    S.r -= 0.14 * np.clip(B["wear"], 0, 1) * (1 - gm)
    S.put(B["pore"] * 0.55, H("2b2119"))
    S.put(km * 0.85, lut(np.clip(kr + 0.10 * np.cos(krt * 6.283) + 0.05 * fib, 0, 1),
                         [(0, H("553a27")), (0.6, H("452e20")), (0.88, H("33221a")), (1, H("221813"))]))
    S.put(kedge * 0.55, H("231a14"))
    blot = T.uni(40, 500, 0.9, sx=1.8, seed=19)
    S.put(sstep(0.70, 1.0, blot) * 0.38, H("3a3027"))
    S.put(B["endw"] * (0.35 + 0.3 * blot) * ok, H("352b22"))
    S.put(sstep(9, 0, B["de"]) * ok * 0.40 * (0.4 + 0.6 * T.uni(8, 60, 1, seed=21)), H("2f261e"))
    dk = np.clip(B["crack"] / 1.0, 0, 1) * ok
    S.put(np.maximum(dk, kcr) * 0.92, H("14100c"), 0.95)
    # ---- 釘: 沈んだ頭、錆、木目に沿って滲む黒い鉄染み
    fine = T.noise(1.2, 8, 0.6, seed=22)
    for x, y, bi in nails:
        idx, xl, yl, _w = T.win(x, y, 95, 16)
        k = r.uniform(0.35, 1.0)
        st = np.exp(-(np.abs(xl) / r.uniform(16, 42))) * np.exp(-(yl / r.uniform(3.5, 6.5)) ** 2) * k * (BID[idx] == bi)
        st = np.clip(st * (1 + 0.5 * fib2[idx] + 0.3 * fib[idx]), 0, 0.85)
        for c_, v in enumerate(H("211b18")):
            S.c[..., c_][idx] = S.c[..., c_][idx] * (1 - st) + v * st
        idx, xl, yl, _w = T.win(x, y, 9)
        R = r.uniform(4.0, 5.4)
        q = np.hypot(xl, yl) / T.blob(np.arctan2(yl, xl), r, 0.10, 6)
        m = 1 - sstep(R - 0.5, R + 0.3, q)
        sink = r.uniform(0.3, 1.5)
        S.h[idx] = S.h[idx] * (1 - m) + m * (-sink + 0.7 * (1 - (q / R) ** 2) + 0.22 * fine[idx] - 0.1) - (1 - m) * sink * 1.1 * np.exp(-np.maximum(q - R, 0) / 2.2)
        rust = np.clip(0.5 + 0.35 * fine[idx], 0, 1)
        for c_ in range(3):
            v = H("35261f")[c_] * (1 - rust) + H("6e3d22")[c_] * rust
            S.c[..., c_][idx] = S.c[..., c_][idx] * (1 - m) + v * m
        S.r[idx] = S.r[idx] * (1 - m) + 0.72 * m
        S.m[idx] = np.maximum(S.m[idx], m * 0.35)
    # ---- 隙間の土と苔
    soil = lut(T.uni(2, 30, 0.8, seed=23), [(0, H("120e0a")), (1, H("30271d"))])
    S.put(~ok, soil, 0.95, 0.0)
    S.h[~ok] = np.minimum(S.h[~ok], -5)
    wm = (~ok) * sstep(0.55, 0.95, T.uni(60, 700, 0.9, seed=24)) + 1e-5
    moss(T, S, wm, 900, 1.6, 6, 90, tall=0.9, clusters=60, reach=70)
    return finish(T, S, ao_radius=24, ao_gain=1.0, extra_ao=1 - 0.5 * dk)


PAINT = 0.60      # 塗装の基準反射率 (無彩色)。塗膜は必ず R=G=B、剥げた下地だけに彩度がある


@tileset("WoodPaint", 1.5, seed=41, shot="panel")
def wood_paint(T):
    """塗装した縦張りの羽目板 (扉・鎧戸・下見板)。板は V 方向、V 目地。塗膜は無彩色で、剥げから木地が出る"""
    r = T.rng(1)
    nb = 10
    wd = r.uniform(0.92, 1.08, nb)
    ed = np.concatenate([[0], np.cumsum(wd / wd.sum() * T.size)])
    # ---- 木地は U 方向で作って最後に転置する
    items = [(r.uniform(0, T.size), (ed[j] + ed[j + 1]) / 2 + r.uniform(-0.3, 0.3) * 150, r.uniform(6, 15)) for j in range(nb) for _ in range(r.poisson(0.9))]
    kW, kn, _k, _x, _y = knots(T, items, sx=1.4, ellip=1.4)
    G = grain_fields(T, [(10, (200, 800), (0.8, 2.2), 1.8, 1.5), (90, (60, 320), (0.4, 1.2), 1.6, 1.0), (500, (18, 110), (0.25, 0.6), 1.2, 0.4)])
    keys = ("ring", "fib", "fib2", "pore", "crack", "rr")
    B = {k: T.zeros() for k in keys}
    XL, HW = T.zeros(), T.zeros()
    for j in range(nb):
        yc, w = (ed[j] + ed[j + 1]) / 2, ed[j + 1] - ed[j]
        r0, r1 = int(round(ed[j] / T.p)), int(round(ed[j + 1] / T.p))
        win = (r0, r1, 0, T.n)
        yl = T.y[r0:r1] - F(yc)
        g = plank_grain(T, G, r, j, win, T.x, yl, w, kW[r0:r1])
        for k in keys:
            B[k][r0:r1] = g[k]
        XL[r0:r1], HW[r0:r1] = yl, w / 2
    B = {k: v.T.copy() for k, v in B.items()}
    XL, HW, kn = XL.T.copy(), HW.T.copy(), kn.T.copy()
    ring, fib, fib2 = B["ring"], B["fib"], B["fib2"]
    km = 1 - sstep(0.92, 1.05, kn)
    side = HW - np.abs(XL)                                          # 目地までの距離
    BID = np.clip(np.searchsorted(ed, T.x[0], side="right") - 1, 0, nb - 1)
    # ---- 目地と板の形
    prof = -3.6 * np.clip(1 - side / 3.4, 0, 1) - 3.0 * sstep(1.1, 0.35, side)
    bowl = (T.rng(3).normal(0, 0.6, nb)[BID] + T.rng(4).normal(0, 0.5, nb)[BID] * (XL / HW) + 0.7 * T.rng(5).normal(0.2, 0.6, nb)[BID] * (XL / HW) ** 2).astype(F)
    wood_h = 0.26 * ring + 0.12 * fib + 0.16 * fib2 - 0.35 * B["pore"] - B["crack"]
    # ---- 塗膜の傷み: 木目に沿った細長い鱗状に割れ、鱗単位で剥がれる
    wx, wy = 1.1 * T.noise(4, 30, 1, sy=2.5, seed=30), 5 * T.noise(8, 60, 1, sy=2.5, seed=31)
    age = 0.62 * T.uni(70, 700, 1.0, sy=1.8, seed=32) + 0.38 * T.uni(8, 70, 0.8, sy=2.5, seed=33)
    age += 0.20 * np.exp(-np.maximum(side - 3, 0) / 4.5) + 0.16 * km + 0.14 * np.clip(T.blur(B["crack"], 2.5, 5) * 2, 0, 1)
    age += 0.03 * ring
    c1 = T.cells(7.0, 30, 0.95, seed=34, x=T.x + wx, y=T.y + wy, edge=True)
    c2 = T.cells(2.6, 9, 0.95, seed=35, x=T.x + wx, y=T.y + wy)
    a1 = T.sample(age, T.x + c1["dx"], T.y + c1["dy"], 0) + 0.24 * (T.rnd(c1, 1) - 0.5)
    a2 = T.sample(age, T.x + c2["dx"], T.y + c2["dy"], 0) + 0.18 * (T.rnd(c2, 1) - 0.5)
    ag = np.maximum(a1, a2 - 0.03)
    bare = sstep(0.905, 0.915, ag)
    under = np.maximum(sstep(0.875, 0.885, ag), bare)
    for _ in range(260):                                            # ぶつけた小さな欠け
        x = r.choice(ed[:-1]) + r.choice([-1, 1]) * (3.5 + 3 * abs(r.normal())) if r.random() < 0.6 else r.random() * T.size
        R = 0.8 + 3.6 * r.random() ** 3
        idx, xl, yl, _w = T.win(x, r.random() * T.size, R * 2.4)
        q = np.hypot(xl, yl / r.uniform(1, 2.2)) / T.blob(np.arctan2(yl, xl), r, 0.3, 8, 0.9)
        under[idx] = np.maximum(under[idx], 1 - sstep(R * 1.25, R * 1.25 + 0.5, q))
        bare[idx] = np.maximum(bare[idx], 1 - sstep(R - 0.25, R + 0.25, q))
    film = 1 - bare
    near = np.clip(T.blur(bare, 2.0) * 2, 0, 1) * film
    old = sstep(0.74, 0.90, ag)
    split = (1 - sstep(0.12, 0.50, c1["e"])) * old + np.clip(B["crack"] * 0.7, 0, 1) * 0.9
    split = np.clip(split + sstep(1.0, 0.4, side) * 0.9, 0, 1) * film
    ghost = sstep(0.0, 0.16, T.uni(7, 60, 0.9, sy=1.7, seed=36) - 0.80)     # 前回の剥げを塗り重ねた跡
    brush = T.noise(0.8, 5, 0.5, sy=70, seed=37) * (0.5 + 0.8 * T.uni(20, 200, 1, sy=3, seed=38))
    coat = 0.42 - 0.12 * ghost + 0.030 * brush + 0.020 * T.noise(2, 14, 0.8, seed=39)
    S = Surf(T, rough=0.5)
    S.h = prof + bowl + wood_h * (0.22 + 0.78 * bare) + film * coat - 0.16 * (under - bare) - 0.45 * split
    S.h += 0.38 * near * sstep(0.3, 0.9, T.uni(6, 40, 0.8, seed=40)) * film                      # めくれた縁
    # ---- 色
    val = PAINT * np.exp(0.035 * T.noise(30, 500, 1, sy=2, seed=41) + 0.030 * brush + 0.03 * T.rng(6).normal(0, 1, nb).astype(F)[BID][None, :])
    S.c = np.repeat(val[..., None], 3, -1).astype(F)
    S.put(sstep(0.55, 0.95, T.uni(40, 500, 1, sy=2.5, seed=42)) * 0.22, (0.74,) * 3, 0.62)       # 白亜化
    S.put(ghost * 0.10, (0.45,) * 3)
    S.put((under - bare) * 0.9, (0.78,) * 3, 0.6)
    wood = lut(np.clip(0.5 + 0.18 * fib2 + 0.16 * fib + 0.14 * ring + 0.2 * (B["rr"] - 0.5), 0, 1),
               [(0, H("4a3626")), (0.45, H("745a42")), (0.75, H("8d735a")), (1, H("a08a72"))])
    S.put(bare, wood, 0.88)
    S.put(bare * sstep(0.2, -0.8, ring) * 0.4, H("3f2d1f"))
    S.put(bare * B["pore"] * 0.5, H("2a1f16"))
    S.put(bare * km * 0.7, H("3d291c"))
    S.put(bare * np.clip(T.blur(film, 1.2) * 1.3, 0, 1) * 0.55, H("2e231a"))                    # 膜の際に残る汚れ
    # ---- 汚れ
    S.put(split * 0.85, H("2b251e"), 0.85)
    S.put(sstep(7.0, 0.5, side) * (0.30 + 0.45 * T.uni(20, 260, 1, sy=3, seed=43)), H("453d32"), 0.75)
    rain = T.uni(3, 40, 0.8, sy=16, seed=44) * T.uni(80, 700, 1, sy=1.5, seed=45)
    S.put(sstep(0.35, 0.95, rain) * 0.34, H("6a6052"), 0.62)
    S.put(sstep(0.62, 1.0, T.uni(1.4, 9, 0.4, seed=46)) * T.uni(50, 400, 1, seed=47) * 0.16, H("574e42"))
    # ---- 塗りつぶされた釘と、そこから垂れる錆
    src = T.zeros()
    for j in range(nb):
        for yk in (T.size * 0.17, T.size * 0.5, T.size * 0.83):
            for sg in (-1, 1):
                x, y = (ed[j] + ed[j + 1]) / 2 + sg * (ed[j + 1] - ed[j]) * 0.30 + r.normal(0, 3), yk + r.normal(0, 7)
                idx, xl, yl, _w = T.win(x, y, 9)
                q = np.hypot(xl, yl) / T.blob(np.arctan2(yl, xl), r, 0.08, 6)
                k = r.random()
                S.h[idx] -= (0.35 + 0.5 * k) * (1 - sstep(3.4, 5.2, q)) - 0.12 * np.exp(-((q - 5.4) / 0.8) ** 2)
                if k > 0.45:
                    m = (1 - sstep(2.2 + 2 * k, 3.4 + 2 * k, q)) * (k - 0.3)
                    src[idx] = np.maximum(src[idx], m)
                    ex = 1 - sstep(1.2, 2.6, q * (1.4 - 0.5 * k))
                    for c_ in range(3):
                        S.c[..., c_][idx] = S.c[..., c_][idx] * (1 - ex) + H("5b341f")[c_] * ex
                    S.r[idx] = S.r[idx] * (1 - ex) + 0.85 * ex
    run = T.blur(T.streak(src, 55, 0.02, 50, 0.5), 0.9, 1.0)
    S.put(np.clip(run * 1.1, 0, 0.75), H("7a4a2a"), 0.65)
    S.r += 0.03 * T.noise(3, 40, 0.8, seed=48) * film
    return finish(T, S, ao_radius=18, ao_gain=1.0, extra_ao=1 - 0.35 * split)


def terrace(x, sharp=0.22):
    """劈開や剥離の段: 平らな棚と急な縁"""
    i = np.floor(x)
    return i + sstep(1 - sharp, 1.0, x - i)


def _joints(r, L, rows, nmin, nmax, wmin, wmax):
    """段ごとの幅割り。上下の段の目地ができるだけ離れる組み合わせを選ぶ"""
    out = []
    for c in range(rows):
        best = (-1, None)
        for _ in range(400):
            w = r.uniform(0.6, 1.4, r.integers(nmin, nmax + 1))
            w *= L / w.sum()
            if w.min() < wmin or w.max() > wmax:
                continue
            j = (r.uniform(0, L) + np.cumsum(w)) % L
            near = 1e9
            for o in ([out[-1]] if out else []) + ([out[0]] if c == rows - 1 else []):
                d = np.abs(j[:, None] - o[1][None, :])
                near = min(near, np.minimum(d, L - d).min())
            if near > best[0]:
                best = (near, (w, j))
        out.append(best[1])
    return out


@tileset("RoofSlate", 2.0, seed=12, shot="roof")
def roof_slate(T):
    """割り肌の天然スレート。露出 14.3 cm、幅はまちまち、縁は叩き落としで段々に欠けている"""
    rows, L = 14, T.size
    E = L / rows
    r = T.rng(1)
    e1, e2 = T.noise(9, 70, 1.1, seed=2), T.noise(1.8, 10, 0.8, seed=3)
    riv, rv2 = T.noise(16, 240, 1.4, sy=1.6, seed=4), T.noise(2.5, 26, 0.9, sy=2.2, seed=5)
    stri = T.noise(1.1, 7, 0.4, sy=16, seed=6)
    nib, cloud = T.uni(7, 40, 0.6, seed=7), T.noise(10, 160, 1.2, seed=8)
    Z, ID = T.zeros(-1e9), np.zeros((T.n, T.n), np.int32)
    B, D, TR, CL, BV = T.zeros(), T.zeros(), T.zeros(), T.zeros(), T.zeros()
    jn = _joints(r, L, rows, 9, 12, 118, 262)
    pal = [(H("565e66"), .30), (H("484f57"), .24), (H("626663"), .14), (H("55515a"), .09), (H("585e55"), .10), (H("3b4046"), .12), (H("67605a"), .03)]
    pw = np.array([q for _, q in pal])
    base = []
    i = 0
    for c in range(rows):
        for wd, j in zip(*jn[c]):
            base.append(pal[r.choice(len(pal), p=pw / pw.sum())][0] * np.exp(r.normal(0, 0.13) + r.normal(0, 0.02, 3)))
            cx, cy = j - wd / 2 + r.normal(0, 0.6), (c + 1) * E + r.normal(0, 1.8) + (r.uniform(5, 11) if r.random() < 0.05 else 0)
            hw, th = wd / 2 - r.uniform(0.2, 1.7), math.radians(r.normal(0, 0.45))
            idx, xl, yl, w = T.win(cx, cy - 150, hw + 6, 162)
            b0 = 150 - yl
            a, b = xl * math.cos(th) + b0 * math.sin(th), b0 * math.cos(th) - xl * math.sin(th)
            ox, oy = r.uniform(0, L, 2)
            n1, n2 = T.off(e1, w, ox, oy), T.off(e2, w, ox, oy)
            rv, r2, cl = T.off(riv, w, ox, oy), T.off(rv2, w, oy, ox), T.off(cloud, w, oy, ox)
            d = np.minimum(hw - np.abs(a) + 0.5 * n1, b + 1.2 * n1) + 0.35 * n2
            for sg in (-1, 1):                                    # 角の欠け
                if r.random() < 0.16:
                    k, q = r.uniform(4, 9) + (r.uniform(8, 26) if r.random() < 0.3 else 0), math.radians(r.uniform(28, 62))
                    d = np.minimum(d, (hw - sg * a) * math.cos(q) + b * math.sin(q) - k + 2.0 * n1 + 0.8 * n2)
            t0 = r.uniform(5.5, 9.5)
            # 縁: 貝殻状に薄くなる叩き落とし面
            bw = 1.6 + 7.5 * T.off(nib, w, ox, oy) ** 1.6
            bev = np.clip(1 - d / bw, 0, 1)
            drop = terrace(bev * (2.4 + 1.2 * r.random()) + 0.22 * n2 + 0.10 * r2, 0.45) * 1.25
            f = rv * r.uniform(0.5, 1.0) + 0.11 * r2 + (a * r.normal(0, 1) + b * r.normal(0, 1)) / 160
            lev = terrace(f * 1.5, 0.12)
            h = t0 * (1 - b / E) + a / hw * r.normal(0, 0.7) + r.normal(0, 0.6) + r.uniform(0.25, 0.75) * lev * 0.8
            h = h + 0.10 * f + T.off(stri, w, ox, oy) * r.uniform(0.008, 0.035) + 0.025 * r2 - np.maximum(drop, 0) * (bev > 0)
            m = (d > 0) & (h > Z[idx])
            for buf, val in ((Z, h), (ID, i), (B, b), (D, d), (TR, lev), (CL, cl), (BV, bev)):
                buf[idx] = np.where(m, val, buf[idx])
            i += 1
    N, base = i, np.array(base, F)
    S = Surf(T, rough=0.60)
    S.h = np.maximum(Z, -13)
    fine = T.noise(0.9, 6, 0.4, seed=20)
    S.c = base[ID]
    S.gain(np.exp(0.10 * CL + 0.04 * fine + 0.05 * stri + 0.12 * np.sin(TR * 2.4 + ID)))
    S.r += 0.05 * fine + 0.05 * CL
    S.put(np.clip(BV * 1.6, 0, 1) * 0.55, base[ID] * 1.45 + F(0.012), 0.74)                      # 欠けた縁は白っぽい
    S.put(sstep(1.4, 0.2, D) * 0.5, H("25282b"), 0.8)
    # 黄鉄鉱から出る錆色と、層の縁に入る鉄分
    host = T.rng(21).random(N).astype(F)
    iron = sstep(0.62, 0.95, T.uni(6, 160, 0.9, sy=2.2, seed=22)) * sstep(0.62, 0.95, host[ID])
    S.put(iron * 0.65, H("7a5a3a"), 0.72)
    px, py = T.pick(sstep(0.5, 0.9, host[ID]), 170, 23)
    src = T.zeros()
    for x, y in zip(px, py):
        q = r.uniform(0.8, 2.0)
        idx, xl, yl, _w = T.win(x, y, 4)
        m = 1 - sstep(q - 0.4, q + 0.4, np.hypot(xl, yl * 0.8))
        src[idx] = np.maximum(src[idx], m)
        S.h[idx] -= 0.7 * m
    S.put(np.clip(T.blur(T.streak(src, 26, 0.02, 24, 0.4), 1.0, 1.5) * 1.3, 0, 0.7), H("80532e"), 0.75)
    S.put(src * 0.8, H("3a2416"), 0.85)
    # 重なりの影と汚れ
    k = max(3, int(round(5.2 / T.p)) | 1)
    foot = sstep(2.4, 6.0, ndi.maximum_filter(S.h, size=k, mode="wrap") - S.h) * (D > 0.5)
    wet = np.clip(T.blur(foot, 9) * 2.4, 0, 1)
    S.put(np.clip(wet * (0.3 + 0.9 * T.uni(8, 260, 1, seed=25)), 0, 1) * 0.7, H("26241f"), 0.86)
    S.put(sstep(0.60, 0.95, T.uni(4, 34, 0.8, sy=10, seed=26)) * 0.22 * (0.4 + host[ID]), H("8b9089"), 0.72)     # 流れ染み
    algae = sstep(0.62, 1.05, 0.5 * T.uni(60, 800, 1, seed=27) + 0.35 * T.uni(1.6, 12, 0.4, seed=28) + 0.25 * wet + 0.12 * host[ID])
    S.put(algae * 0.5, H("454a35"), 0.85)
    w = (0.05 + host[ID] ** 1.5) * (1 - np.clip(wet * 1.5, 0, 1)) * (0.1 + sstep(-0.2, 1.3, T.noise(100, 600, 1, seed=29))) * (D > 2)
    lichens(T, S, w, 1700, 1.5, 17, 30, ident=ID, kinds=(("ash", 5), ("white", 5), ("sage", 2.5), ("gold", 1.6), ("black", 1)))
    damp = sstep(0.4, 0.95, T.uni(40, 700, 0.9, seed=40))
    wm = np.clip(T.blur(foot, 3.0) * 1.6 - 0.15, 0, 1) * (0.03 + damp) * (0.3 + (B > E * 0.55))
    moss(T, S, wm, 4200, 2.4, 13, 50, tall=0.5, clusters=120, reach=34)
    k2 = max(3, int(round(3.0 / T.p)) | 1)
    gap = sstep(3.0, 6.5, ndi.maximum_filter(S.h, size=k2, mode="wrap") - S.h) * (D > 0.6) * (0.4 + 0.6 * T.uni(60, 260, 1, seed=41))
    S.mul(gap * 0.8, 0.25)
    S.h -= 1.6 * gap
    return finish(T, S, ao_radius=40, ao_gain=1.2, extra_ao=1 - 0.45 * gap)


@tileset("CopperPatina", 2.0, seed=13, shot="roof")
def copper_patina(T):
    """緑青の銅板葺き。立ちはぜ 50 cm 間隔 (V 方向)、横は平はぜ。はぜの頭と縁だけ褐色の地金が出る"""
    P, L = 500.0, T.size
    r = T.rng(1)
    wob = 0.9 * T.line(60, 700, 1.2, 2)[:, None] + 0.25 * T.line(8, 60, 1, 3)[:, None]
    s = (T.x % P) - P / 2 + wob
    pan = np.broadcast_to(np.floor((T.x + P / 2) / P).astype(np.int32) % 4, (T.n, T.n))
    yb = np.broadcast_to(T.y, (T.n, T.n))
    # ---- 立ちはぜ: 芯 + 片側へ折り返した二重の折り目。掴み具の跡が並ぶ
    tl = 1 + 0.05 * T.line(20, 200, 1, 4)[:, None]
    lock = 11.0 + 1.0 * T.line(30, 300, 1, 5)[:, None]
    bite = 0.5 + 0.5 * np.cos(T.y * F(2 * math.pi / (L / 34)) + 1.3 * T.line(100, 900, 1, 6)[:, None])
    core = 20 * tl * sstep(5.6, 3.4, np.abs(s + 0.6))
    fold = (lock - 0.7 * bite ** 6) * sstep(8.6, 6.6, s) * (s > 0)
    ff = np.maximum(np.abs(s) - 7.5, 0)
    seam = np.maximum(core, fold) + 2.4 * np.exp(-ff / 5.5)
    # ---- 横の平はぜ (互い違い)
    hy = T.zeros()
    under, lap = T.zeros(), T.zeros()
    for k in range(4):
        for q in range(2):
            y0 = (q * 1000 + (k % 2) * 500 + 160 + r.normal(0, 25)) % L
            d = (yb - y0 + 1.0 * T.line(80, 700, 1, 20 + k)[None, :] + L / 2) % L - L / 2
            m = (pan == k)
            band = sstep(-13, -10.5, d) * sstep(1.0, -0.6, d)
            hy = np.where(m, hy + 2.6 * band + 1.0 * np.exp(-((d + 26) / 14) ** 2), hy)
            under = np.where(m, np.maximum(under, np.exp(-np.maximum(d, 0) / 9) * (d > 0)), under)
            lap = np.where(m, np.maximum(lap, sstep(-2.6, -0.3, d) * sstep(1.0, 0.0, d)), lap)
    body = np.clip(1 - (s / (P / 2)) ** 2, 0, 1)
    side = np.exp(-ff / 26)
    S = Surf(T, rough=0.72)
    oil = T.noise(90, 650, 1.7, sy=1.4, seed=7)
    S.h = seam + hy * sstep(5, 11, np.abs(s)) + 3.6 * oil * (0.25 + 0.75 * body) + 0.09 * T.noise(26, 110, 1.4, seed=8)
    for _ in range(46):                                            # 踏み跡と雹のへこみ
        R = 9 + 46 * r.random() ** 2.2
        idx, xl, yl, _w = T.win(*(r.random(2) * L), R * 1.6)
        q = np.hypot(xl, yl * r.uniform(0.7, 1.3)) / R
        S.h[idx] -= R * r.uniform(0.018, 0.045) * (np.exp(-(q * 1.5) ** 2) - 0.25 * np.exp(-((q - 1.1) / 0.25) ** 2)) * (np.abs(s[idx]) > 12 if s.shape == (T.n, T.n) else 1)
    # ---- 緑青の色: 細かな結晶の斑と、流れに沿う縦筋
    fine, mid = T.noise(1.0, 6, 0.3, seed=9), T.noise(5, 45, 0.9, seed=10)
    stv = T.noise(3, 60, 0.9, sy=16, seed=11)
    cl = T.noise(70, 800, 1.1, sy=1.8, seed=12)
    pt = T.rng(13).normal(0, 0.35, 4).astype(F)[pan]
    S.c = lut(np.clip(0.48 + 0.13 * cl + 0.05 * stv + 0.09 * mid + 0.05 * fine + 0.12 * pt, 0, 1),
              [(0, H("3f5c50")), (0.3, H("5b7f70")), (0.55, H("769a89")), (0.8, H("94b1a2")), (1, H("b3c8bb"))])
    S.r += 0.07 * fine + 0.05 * mid
    # 褐色の地: 緑青が薄い所・はぜの脇・横はぜの下から流れる筋
    drip = T.streak(under * sstep(0.35, 0.8, T.uni(5, 70, 0.8, sy=0.4, seed=14)), 190, 0.02, 15, 0.7)
    brown = 0.33 * T.uni(60, 700, 1, sy=2.4, seed=16) + 0.25 * T.uni(4, 50, 0.8, sy=12, seed=17) + 0.12 * T.uni(1.4, 9, 0.3, seed=18)
    brown = brown + 0.05 + 0.27 * side + 0.34 * T.blur(drip, 1.2, 2.5) - 0.22 * pt
    bm = sstep(0.58, 0.80, brown)
    ox = lut(np.clip(0.5 + 0.2 * mid + 0.12 * stv + 0.12 * fine, 0, 1), [(0, H("2b221c")), (0.5, H("46352a")), (1, H("6a4a35"))])
    S.put(bm * 0.88, ox, 0.50 + 0.05 * fine, 0.45)
    S.put(sstep(0.50, 0.62, brown) * (1 - bm) * 0.6, H("4c6453"), 0.66)
    # 白い流れ筋と雨だれの点
    pale = sstep(0.70, 0.95, T.uni(3, 40, 0.7, sy=18, seed=19)) * T.uni(60, 500, 1, sy=2, seed=24)
    S.put(pale * 0.32, H("b9cdc1"), 0.8)
    spc = T.cells(9, jit=0.95, seed=25)
    dot = (1 - sstep(0.5, 1.0, spc["f1"] / (0.7 + 2.0 * T.rnd(spc, 1) ** 2))) * (T.rnd(spc, 2) > 0.72)
    S.put(dot * 0.45, np.where((T.rnd(spc, 3) > 0.5)[..., None], H("35493f"), H("c2dccd")), 0.8)
    # はぜの頭・折り目の角は擦れて地金寄り、根もとは汚れる
    crown = sstep(16.5, 19.5, seam) * sstep(0.35, 0.75, T.uni(12, 220, 0.9, sy=2, seed=26))
    S.put(crown * 0.8, H("7d5238"), 0.38, 0.75)
    root = np.exp(-ff / 3.0) * (seam < 8)
    S.put(np.clip(root * 0.75 + lap * 0.5, 0, 1), H("232a25"), 0.88, 0.0)
    S.put(np.clip(under * 0.7, 0, 1) * (1 - lap), H("2a312b"), 0.85, 0.0)
    S.h -= 0.05 * bm - 0.05 * fine * (1 - bm)
    return finish(T, S, ao_radius=36, ao_gain=1.0)


# ================================================================ 金属
def scratches(T, specs, seed, fade=0.35):
    """ひっかき傷の束。specs = [(本数, 長さ範囲, 幅範囲, 平行な束の本数), ...]。返り値 0..1 (濃さ=深さ)"""
    r = T.rng(seed)
    out = T.zeros()
    for cnt, Ls, ws, grp in specs:
        for _ in range(cnt):
            x0, y0 = r.random(2) * T.size
            an = r.uniform(0, math.pi)
            for _g in range(r.integers(1, grp + 1)):
                L = math.exp(r.uniform(math.log(Ls[0]), math.log(Ls[1])))
                wd, a1, bend = r.uniform(*ws), an + r.normal(0, 0.05), r.normal(0, 0.06)
                m = max(4, int(L / (T.p * 0.6)))
                t = np.linspace(-0.5, 0.5, m)
                x = x0 + math.cos(a1) * L * t - math.sin(a1) * L * bend * (t * t * 4)
                y = y0 + math.sin(a1) * L * t + math.cos(a1) * L * bend * (t * t * 4)
                env = np.clip((0.5 - np.abs(t)) / fade, 0, 1) ** 0.6 * r.uniform(0.35, 1)
                k = int(math.ceil(wd / T.p)) + 1
                for o in range(-k, k + 1):
                    off = o * T.p * 0.7
                    v = env * max(0.0, 1 - (abs(off) / max(wd / 2, T.p * 0.8)) ** 2) * min(1, wd / T.p)
                    if v.max() <= 0:
                        continue
                    ix = ((x - math.sin(a1) * off) / T.p).astype(int) % T.n
                    iy = ((y + math.cos(a1) * off) / T.p).astype(int) % T.n
                    np.maximum.at(out, (iy, ix), v.astype(F))
                x0, y0 = x0 + r.normal(0, 5), y0 + r.normal(0, 5)
    return out


@tileset("IronForged", 1.0, seed=51, shot="metal")
def iron_forged(T):
    """鍛えた黒皮の鉄。金槌の平らな当たり面が重なり、黒皮が部分的に剥げ、窪みに錆が残る"""
    wx, wy = 2.5 * T.noise(20, 120, 1, seed=30), 2.5 * T.noise(20, 120, 1, seed=31)
    hm, hid, u, v = scoops(T, 25, 25, 120, 150, 2, ang=60, var=0.35, z=0.17, skew=0.35, wx=wx, wy=wy)
    hm2, _i, _u, _v = scoops(T, 11, 11, 60, 70, 3, ang=60, var=0.4, z=0.08, skew=0.4)
    amp = 0.40 + 0.60 * T.uni(90, 600, 1, seed=4)
    hm = T.blur(hm - hm.mean(), 1.5) * amp
    fine, mid = T.noise(0.7, 4, 0.3, seed=5), T.noise(4, 30, 0.9, seed=6)
    # 黒皮: 剥げた所は一段低く、縁が鋭い
    sk = 0.62 * T.uni(14, 150, 0.9, seed=7) + 0.38 * T.uni(1.6, 14, 0.5, seed=8)
    gone = sstep(0.60, 0.625, sk + 0.05 * np.clip(hm, -1, 1))
    pc = T.cells(5.5, jit=0.95, seed=9)
    pit = (1 - sstep(0.3, 1.0, pc["f1"] / (0.35 + 1.5 * T.rnd(pc, 1) ** 3))) * (T.rnd(pc, 2) > 0.55)
    line = scratches(T, [(60, (12, 90), (0.3, 0.8), 3), (240, (4, 22), (0.2, 0.5), 2)], 10)
    S = Surf(T, rough=0.52, metal=0.85)
    S.h = 1.0 * T.noise(60, 420, 1.6, seed=11) + hm + 0.25 * T.blur(hm2 - hm2.mean(), 0.9) + 0.035 * fine + 0.05 * mid
    S.h -= 0.13 * gone - 0.03 * T.noise(1.2, 6, 0.4, seed=12) * gone + 0.55 * pit + 0.10 * line
    S.c = lut(np.clip(0.5 + 0.15 * mid + 0.10 * fine + 0.12 * T.noise(50, 400, 1, seed=13), 0, 1),
              [(0, H("2b2c2e")), (0.5, H("444547")), (1, H("626366"))])
    S.r += 0.05 * mid + 0.04 * fine
    hi, lo = T.hump(hm, 7, 5.0), T.hump(hm, 9, 4.0)
    S.put(gone * 0.8, lut(np.clip(0.5 + 0.2 * fine + 0.15 * mid, 0, 1), [(0, H("3b3632")), (1, H("66605a"))]), 0.62, 0.8)
    hs = np.clip((T.blur(hm, 0.9) - T.blur(hm, 3.2)) * 9, 0, 1)
    S.put(hs * sstep(0.35, 0.85, 0.6 * T.uni(16, 160, 1, seed=14) + 0.4 * T.uni(1.5, 12, 0.5, seed=18)) * 0.50, H("757371"), 0.40, 1.0)
    S.r -= 0.05 * np.clip(hi, 0, 1)       # 槌目の稜は擦れて光る
    S.put(line * 0.55, H("8d8b88"), 0.40, 1.0)
    rust = sstep(0.60, 0.92, 0.48 * T.uni(20, 260, 1, seed=15) + 0.30 * T.uni(1.5, 12, 0.4, seed=16) + 0.10 * np.clip(-lo, 0, 1) + 0.12 * gone + 0.3 * pit)
    rc = lut(T.uni(1.2, 14, 0.6, seed=17), [(0, H("2c211c")), (0.6, H("473024")), (1, H("65452f"))])
    S.put(rust * 0.72, rc, 0.82, 0.15)
    S.put(pit * 0.7, H("1c1613"), 0.85, 0.1)
    return finish(T, S, ao_radius=14, ao_gain=1.6)


@tileset("IronRust", 1.0, seed=52, shot="metal")
def iron_rust(T):
    """長く濡れた鉄板。黒い酸化皮膜の残りが板状に浮き、その下は粒立った赤錆"""
    fine, grain = T.noise(0.7, 4, 0.3, seed=2), T.noise(1.5, 11, 0.6, seed=3)
    mid, big = T.noise(8, 70, 1.0, seed=4), T.noise(60, 500, 1.2, seed=5)
    nd = T.cells(4.6, jit=0.95, seed=6)
    knob = np.clip(1 - nd["f1"] / (1.1 + 2.0 * T.rnd(nd, 1)), 0, 1) ** 0.7 * T.rnd(nd, 2)
    pc = T.cells(9, jit=0.95, seed=7)
    pit = (1 - sstep(0.2, 1.0, pc["f1"] / (0.8 + 3.4 * T.rnd(pc, 1) ** 2.5))) * (T.rnd(pc, 2) > 0.45)
    S = Surf(T, rough=0.90)
    S.h = 0.9 * big + 0.30 * mid + 0.075 * grain + 0.02 * fine + 0.26 * knob * sstep(0.3, 0.8, T.uni(20, 160, 1, seed=23)) - 0.9 * pit
    # ---- 層状に剥がれる錆: 段ごとに少しずつ低い
    f = 1.0 * T.noise(22, 260, 1.1, seed=8) + 0.17 * T.noise(2, 18, 0.8, seed=9)
    lay = terrace(f * 1.25, 0.05)
    S.h += 0.62 * lay
    edge = np.clip((T.blur(S.h, 1.4) - S.h) * 2.2, -1, 1)
    # ---- 残った皮膜。縁がめくれ、割れが走る
    age = 0.66 * T.uni(24, 240, 1.0, seed=10) + 0.34 * T.uni(2, 20, 0.7, seed=11)
    ck = T.cells(30, jit=0.95, seed=12, x=T.x + 2.4 * T.noise(5, 40, 1, seed=13), y=T.y + 2.4 * T.noise(5, 40, 1, seed=14), edge=True)
    pa = age + 0.12 * (T.rnd(ck, 1) - 0.5)
    plate = sstep(0.530, 0.545, pa) * sstep(0.10, 0.45, ck["e"] * (0.4 + T.uni(20, 90, 1, seed=15)))
    rimp = np.clip(T.blur(1 - plate, 2.2) * 2, 0, 1) * plate
    S.h = S.h * (1 - 0.45 * plate) + plate * 0.95 + 0.55 * rimp * sstep(0.35, 0.9, T.uni(8, 60, 0.9, seed=16))
    # ---- 膨れと、破れた跡
    r = T.rng(17)
    for x, y in zip(*T.pick(0.15 + plate, 190, 18)):
        R = 2.6 + 11 * r.random() ** 2.4
        idx, xl, yl, _w = T.win(x, y, R * 1.7)
        q = np.hypot(xl, yl * r.uniform(0.8, 1.25)) / (R * T.blob(np.arctan2(yl, xl), r, 0.16, 6))
        dome = R * 0.13 * np.clip(1 - q * q, 0, 1) ** 0.8
        if r.random() < 0.4:
            c = 1 - sstep(0.52, 0.60, q + 0.06 * grain[idx])
            dome = dome * (1 - c) - 0.5 * c
            plate[idx] *= 1 - c
        S.h[idx] += dome
    # ---- 色
    t = np.clip(0.46 + 0.13 * mid + 0.10 * grain + 0.09 * fine + 0.10 * big - 0.05 * lay, 0, 1)
    S.c = lut(t, [(0, H("2c1c17")), (0.25, H("442a20")), (0.5, H("5f3a28")), (0.72, H("7a4c31")), (0.9, H("946240")), (1, H("a87b55"))])
    dust = sstep(0.35, 0.9, 0.5 * T.uni(16, 200, 1, seed=19) + 0.3 * np.clip(edge + 0.3, 0, 1) + 0.25 * T.uni(1.4, 9, 0.4, seed=20))
    S.put(dust * 0.42, H("935c36"), 0.95)
    S.put(sstep(0.62, 0.95, T.uni(30, 420, 1, seed=21)) * 0.45, H("3e2620"), 0.86)
    S.put(plate * 0.90, lut(np.clip(0.5 + 0.16 * mid + 0.12 * fine, 0, 1), [(0, H("2a2320")), (0.6, H("443631")), (1, H("60504a"))]), 0.68, 0.30)
    S.put(plate * sstep(0.55, 0.95, T.uni(2, 26, 0.7, seed=22)) * 0.6, H("6e4129"), 0.88, 0.05)
    S.put(rimp * 0.45, H("8a5230"), 0.9, 0.0)
    S.put(pit * 0.7, H("241612"), 0.95, 0.0)
    S.mul(np.clip(-edge, 0, 1) * 0.5, 1.35)
    S.r += 0.03 * fine
    return finish(T, S, ao_radius=12, ao_gain=1.5)


@tileset("SteelPaint", 1.5, seed=53, shot="panel")
def steel_paint(T):
    """機械塗装の鋼板。塗膜は無彩色。角ばった欠け、下塗り、鋼、錆の滲みと垂れ"""
    r = T.rng(1)
    fine, mid = T.noise(0.8, 5, 0.4, seed=2), T.noise(5, 40, 1, seed=3)
    age = 0.60 * T.uni(60, 600, 1.0, seed=4) + 0.40 * T.uni(6, 60, 0.8, seed=5)
    wx, wy = 0.8 * T.noise(3, 24, 1, seed=6), 0.8 * T.noise(3, 24, 1, seed=7)
    c1 = T.cells(9, jit=0.95, seed=8, x=T.x + wx, y=T.y + wy, edge=True)
    c2 = T.cells(3.2, jit=0.95, seed=9, x=T.x + wx, y=T.y + wy)
    a1 = T.sample(age, T.x + c1["dx"], T.y + c1["dy"], 0) + 0.26 * (T.rnd(c1, 1) - 0.5)
    a2 = T.sample(age, T.x + c2["dx"], T.y + c2["dy"], 0) + 0.20 * (T.rnd(c2, 1) - 0.5)
    ag = np.maximum(a1, a2 - 0.02)
    bare, under = sstep(0.925, 0.932, ag), sstep(0.895, 0.902, ag)
    # ---- ぶつけ傷: 近くに固まる
    cx, cy = r.random((2, 26)) * T.size
    for k in range(620):
        if r.random() < 0.62:
            j = r.integers(26)
            x, y = cx[j] + r.normal(0, 38), cy[j] + r.normal(0, 38)
        else:
            x, y = r.random(2) * T.size
        R = 0.5 + 5.5 * r.random() ** 4.5
        idx, xl, yl, _w = T.win(x, y, R * 2.6)
        an = r.random() * 3.14
        u, v = xl * math.cos(an) + yl * math.sin(an), yl * math.cos(an) - xl * math.sin(an)
        q = np.hypot(u, v * r.uniform(1, 2.0)) / T.blob(np.arctan2(v, u), r, 0.32, 9, 0.7)
        rim = R * r.uniform(1.12, 1.5) + 0.3
        under[idx] = np.maximum(under[idx], 1 - sstep(rim - 0.2, rim + 0.25, q))
        if R > 0.9 or r.random() < 0.5:
            bare[idx] = np.maximum(bare[idx], 1 - sstep(R - 0.2, R + 0.25, q))
    sc = scratches(T, [(34, (40, 260), (0.5, 1.3), 3), (110, (10, 70), (0.3, 0.8), 3), (500, (4, 30), (0.2, 0.45), 2)], 10)
    under = np.maximum(under, sstep(0.45, 0.62, sc))
    bare = np.maximum(bare, sstep(0.78, 0.9, sc))
    under = np.maximum(under, bare)
    film = 1 - bare
    # ---- 錆びた欠けと新しい欠け
    old = sstep(0.38, 0.60, 0.62 * T.uni(50, 420, 1, seed=11) + 0.38 * T.uni(3, 24, 0.7, seed=12) + 0.10 * np.clip(T.blur(bare, 3), 0, 1))
    rb = bare * old
    creep = np.clip(T.blur(rb, 2.6) * 2.2, 0, 1) * film                                          # 塗膜下に広がる錆で膨れる
    S = Surf(T, rough=0.42)
    peel = T.noise(1.6, 7, 0.4, seed=13)
    brush = T.noise(0.8, 6, 0.5, sy=60, seed=14) * (0.3 + 0.9 * T.uni(40, 300, 1, sy=2, seed=15))
    S.h = 1.1 * T.noise(150, 750, 1.8, seed=16) + 0.12 * T.noise(20, 120, 1.3, seed=17)
    for _ in range(26):                                                                          # 浅いへこみ
        R = 8 + 30 * r.random() ** 2
        idx, xl, yl, _w = T.win(*(r.random(2) * T.size), R * 2)
        S.h[idx] -= R * r.uniform(0.02, 0.05) * np.exp(-((np.hypot(xl, yl * r.uniform(0.7, 1.4)) / R) * 1.4) ** 2)
    coat = 0.42 + 0.020 * peel + 0.022 * brush
    S.h += film * coat - 0.15 * (under - bare) + creep * (0.30 + 0.14 * mid) + bare * (0.03 * fine + 0.16 * old * T.noise(1, 7, 0.5, seed=18)) - 0.06 * sstep(0.15, 0.6, sc)
    S.h -= 0.10 * (1 - sstep(0.08, 0.35, c1["e"])) * sstep(0.80, 0.90, ag) * film                 # 剥がれる前のひび
    # ---- 色 (塗膜は R=G=B)
    val = PAINT * np.exp(0.035 * T.noise(40, 600, 1, seed=19) + 0.018 * brush + 0.012 * peel)
    S.c = np.repeat(val[..., None], 3, -1).astype(F)
    S.r += 0.05 * T.noise(30, 400, 1, seed=20) + 0.02 * mid
    S.put(sstep(0.55, 0.95, T.uni(60, 600, 1, sy=1.6, seed=21)) * 0.25, (0.72,) * 3, 0.62)        # 日焼け
    S.put(sstep(0.10, 0.5, sc) * film * 0.35, (0.70,) * 3, 0.55)
    S.put((under - bare) * 0.92, (0.36,) * 3, 0.66)                                              # 下塗り
    S.put(bare * (1 - old), lut(np.clip(0.5 + 0.2 * fine, 0, 1), [(0, H("6a6b6d")), (1, H("9a9b9c"))]), 0.40, 0.95)
    S.put(rb, lut(np.clip(0.5 + 0.18 * fine + 0.16 * mid, 0, 1), [(0, H("35201a")), (0.5, H("643722")), (1, H("8f5630"))]), 0.88, 0.08)
    S.put(np.clip(creep * (0.55 + 0.25 * mid), 0, 1) * 0.65, H("8a6040"), 0.65)
    # ---- 垂れ錆・雨筋・油汚れ
    src = np.clip(T.blur(rb, 1.6) * 1.8, 0, 1) * sstep(0.45, 0.9, T.uni(20, 200, 1, seed=22))
    run = T.blur(T.streak(src, 85, 0.015, 23, 0.6), 0.9, 1.5) * (1 - bare)
    S.put(np.clip(run * (0.65 + 0.3 * T.uni(2, 14, 0.5, sy=8, seed=24)), 0, 0.72), H("7d4d2c"), 0.62)
    rain = T.uni(4, 46, 0.8, sy=18, seed=25) * T.uni(90, 700, 1, sy=1.4, seed=26)
    S.put(sstep(0.30, 0.90, rain) * film * 0.42, H("5d564b"), 0.60)
    S.put(sstep(0.62, 1.0, T.uni(1.4, 10, 0.4, seed=27)) * T.uni(50, 420, 1, seed=28) * film * 0.20, H("4a443b"), 0.6)
    oil = sstep(0.80, 0.97, T.uni(50, 420, 1.1, sy=1.8, seed=29) * 0.8 + 0.2 * T.uni(3, 30, 0.7, sy=5, seed=30))
    S.put(oil * film * 0.35, H("2e2a24"), 0.30)
    S.put(film * np.clip(T.blur(under, 0.9) * 1.2, 0, 1) * 0.35, H("4d463d"), 0.7)
    return finish(T, S, ao_radius=10, ao_gain=1.3)


@tileset("BrassAged", 1.0, seed=54, shot="metal")
def brass_aged(T):
    """使い込んだ真鍮。磨き傷、手擦れで光る所、褐色の曇り、水滴の輪、窪みの緑青"""
    r = T.rng(1)
    fine, mid = T.noise(0.7, 5, 0.4, seed=2), T.noise(5, 40, 0.9, seed=3)
    hair = np.zeros((T.n, T.n), F)
    for k, an in enumerate((8, 47, 101, 152)):                      # 磨いた向きの違う細い筋
        hair += T.noise(0.7, 4, 0.2, sx=34, ang=an, seed=4 + k) * sstep(0.35, 0.85, T.uni(60, 420, 1, seed=10 + k))
    sc = scratches(T, [(26, (30, 180), (0.3, 0.8), 3), (420, (5, 45), (0.2, 0.45), 3)], 15)
    pc = T.cells(8, jit=0.95, seed=16)
    pit = (1 - sstep(0.3, 1.0, pc["f1"] / (0.3 + 1.7 * T.rnd(pc, 1) ** 3.5))) * (T.rnd(pc, 2) > 0.5)
    S = Surf(T, rough=0.34, metal=1.0)
    S.h = 0.8 * T.noise(80, 450, 1.7, seed=17) + 0.10 * T.noise(14, 80, 1.3, seed=18) + 0.012 * hair + 0.012 * fine - 0.10 * sc - 0.5 * pit
    ding = T.zeros()
    for _ in range(90):                                             # 小さな打ち傷
        R = 1.2 + 7 * r.random() ** 2.5
        idx, xl, yl, _w = T.win(*(r.random(2) * T.size), R * 2)
        q = np.hypot(xl, yl * r.uniform(0.6, 1.6)) / R
        g = np.exp(-(q * 1.5) ** 2) - 0.22 * np.exp(-((q - 1.15) / 0.28) ** 2)
        S.h[idx] -= R * r.uniform(0.04, 0.09) * g
        ding[idx] = np.maximum(ding[idx], np.exp(-(q * 1.2) ** 2))
    # ---- 曇り: 大きなむら + 斑 + 指の跡のような擦れ
    tn = 0.44 * T.uni(70, 600, 1.0, seed=19) + 0.26 * T.uni(8, 70, 0.8, seed=20) + 0.14 * T.uni(1.6, 10, 0.4, seed=21) + 0.03 * hair + 0.12 * ding
    tn = np.clip(0.50 + (tn - 0.45) * 0.80, 0, 1)
    S.c = lut(tn, [(0.12, (0.69, 0.440, 0.165)), (0.32, (0.56, 0.335, 0.115)), (0.52, (0.38, 0.215, 0.075)), (0.72, (0.215, 0.118, 0.046)), (0.95, (0.092, 0.055, 0.028))])
    S.r = lut(tn, [(0.1, 0.24), (0.35, 0.33), (0.6, 0.46), (0.95, 0.64)]) + 0.015 * hair + 0.02 * fine
    S.gain(np.exp(0.05 * hair + 0.05 * mid + 0.04 * fine))
    S.put(sc * 0.6, (0.62, 0.42, 0.16), 0.30)
    # ---- 水滴の乾いた輪
    for x, y in zip(*T.pick(0.1 + T.uni(80, 500, 1, seed=22) ** 2, 150, 23)):
        R = 1.8 + 9 * r.random() ** 2
        idx, xl, yl, _w = T.win(x, y, R * 1.6)
        q = np.hypot(xl, yl) / (R * T.blob(np.arctan2(yl, xl), r, 0.10, 6))
        k = r.uniform(0.2, 0.75)
        m = k * (np.exp(-((q - 1) / 0.10) ** 2) + 0.35 * (q < 1) * q ** 3)
        for c_, v_ in enumerate((0.12, 0.085, 0.045)):
            S.c[..., c_][idx] += (v_ - S.c[..., c_][idx]) * m
        S.r[idx] += (0.62 - S.r[idx]) * m
    # ---- 緑青と黒い窪み
    vg = sstep(0.66, 0.93, 0.36 * T.uni(20, 260, 1, seed=24) + 0.34 * T.uni(1.2, 9, 0.3, seed=25) + 0.28 * tn + 0.45 * T.blur(pit, 0.8))
    S.put(np.clip(T.blur(vg, 1.2), 0, 1) * 0.7, (0.075, 0.05, 0.03), 0.65)
    S.put(vg * 0.85, lut(T.uni(0.9, 7, 0.4, seed=26), [(0, H("3f6b5c")), (0.6, H("6a9a86")), (1, H("9cc0ab"))]), 0.88, 0.0)
    S.h += 0.05 * vg * (1 + fine)
    S.put(pit * (1 - vg) * 0.8, (0.05, 0.035, 0.022), 0.7, 0.6)
    return finish(T, S, ao_radius=10, ao_gain=1.6)


# ================================================================ 地面
def leaves(T, S, count, seed, w=None, size=(16, 42), pal=("6b4526", "85602f", "4c3222", "8f7a3c", "5a2f1f")):
    """落ち葉。中肋と側脈を持つ反った葉を、下地の上に載せる"""
    r = T.rng(seed)
    n1 = T.noise(2, 14, 0.8, seed=seed + 1)
    base = T.blur(S.h, 9)
    for x, y in zip(*T.pick(w if w is not None else T.zeros(1), count, seed + 2)):
        L, asp, an = r.uniform(*size), r.uniform(0.42, 0.68), r.random() * 6.283
        idx, xl, yl, _w = T.win(x, y, L * 0.62)
        u, v = (xl * math.cos(an) + yl * math.sin(an)) / L + 0.5, (yl * math.cos(an) - xl * math.sin(an)) / L
        v = v - 0.10 * r.normal() * (u - 0.5) ** 2 * 4
        lobe = 1 + 0.09 * np.abs(np.sin(u * r.uniform(12, 20))) - 0.05
        hw = asp * 0.5 * np.sqrt(np.clip(4 * u * (1 - u), 0, 1)) * (1.15 - 0.5 * u) * lobe
        d = (hw - np.abs(v)) * L + 0.25 * n1[idx]
        m = sstep(-0.15, 0.35, d) * (u > 0) * (u < 1)
        stem = (np.abs(v) * L < 0.7) * (u > -0.12) * (u <= 0.02)
        t = np.abs(v) / np.maximum(hw, 1e-3)
        vein = np.exp(-(v * L / 0.45) ** 2) + 0.6 * np.exp(-(((u * 9 - np.abs(v) * 9 * 0.9) % 1 - 0.5) / 0.09) ** 2) * (t < 0.95)
        z = base[idx] + 1.2 + L * (r.uniform(0.02, 0.10) * t * t + 0.05 * r.normal() * (u - 0.5)) + 0.35 * vein + 0.25 * n1[idx]
        mm = np.maximum(m, stem)
        z = np.where(z > S.h[idx] - 1.5, np.maximum(z, S.h[idx] + 0.3), -1e9)
        mm = mm * (z > -1e8)
        c = H(pal[r.integers(len(pal))]) * math.exp(r.normal(0, 0.2))
        for k in range(3):
            q = S.c[..., k]
            q[idx] = q[idx] * (1 - mm) + c[k] * (1 + 0.45 * np.clip(vein, 0, 1) + 0.12 * n1[idx]) * mm
        S.r[idx] = S.r[idx] * (1 - mm) + 0.62 * mm
        S.h[idx] = np.where(mm > 0.5, z, S.h[idx])


def grass(T, S, count, seed, w=None, L=(25, 90), W=(0.5, 1.2), lift=9.0, pal=("4d5a22", "6d7a30", "8d8a48", "a08f58")):
    """草の葉。根元から弧を描いて倒れる細い帯"""
    r = T.rng(seed)
    x, y = T.pick(w if w is not None else T.zeros(1), count, seed + 1)
    K = 120
    t = np.linspace(0, 1, K, dtype=F)[None, :]
    ln, an, bd = [q[:, None].astype(F) for q in (np.exp(r.uniform(math.log(L[0]), math.log(L[1]), count)), r.random(count) * 6.283, r.normal(0, 0.9, count))]
    ph = an + bd * t
    X = x[:, None] + np.cumsum(np.cos(ph), 1) * ln / K
    Y = y[:, None] + np.cumsum(np.sin(ph), 1) * ln / K
    z0 = S.h[(y / T.p).astype(int) % T.n, (x / T.p).astype(int) % T.n][:, None]
    top = T.sample(T.blur(S.h, 6), X.astype(F), Y.astype(F))
    Z = np.maximum(z0 + lift * r.uniform(0.4, 1.2, (count, 1)) * np.sin(np.pi * np.minimum(t * 0.85 + 0.05, 1)), top + 0.6)
    wd = r.uniform(*W, (count, 1)) * np.clip(1.15 - t, 0, 1) ** 0.6
    z, ID, tt, s = T.strokes(X, Y, Z.astype(F), wd.astype(F), cross=9, crown=0.6)
    m = (ID >= 0) & (z > S.h)
    c = np.array([H(q) for q in pal])[r.choice(len(pal), count)] * np.exp(r.normal(0, 0.18, (count, 1)))
    col = c.astype(F)[np.maximum(ID, 0)] * ((0.55 + 0.6 * tt) * (1 - 0.25 * np.exp(-(s / 0.2) ** 2)))[..., None]
    sh = np.clip(T.blur(m.astype(F), 1.6) * 1.2, 0, 1) * (~m)
    S.mul(sh * 0.45, 0.35)
    S.put(m, col, 0.62)
    S.h = np.where(m, z, S.h)


@tileset("MossGround", 2.0, seed=61, shot="ground")
def moss_ground(T):
    """石畳の縁や堤に広がる苔の絨毯。株が寄り合い、隙間に黒土、落ち葉と細い草"""
    S = Surf(T, rough=0.95)
    n1, n2 = T.noise(2, 26, 0.9, seed=2), T.noise(60, 600, 1.4, seed=3)
    cr = T.cells(4.5, jit=0.95, seed=4)
    S.h = 6 * n2 + 0.9 * n1 + 0.9 * np.clip(1 - cr["f1"] / 3.0, 0, 1) * T.rnd(cr, 1)
    S.c = lut(np.clip(0.45 + 0.2 * n1 + 0.2 * (T.rnd(cr, 2) - 0.5), 0, 1), [(0, H("1a140e")), (0.5, H("33281c")), (1, H("564633"))])
    w = 0.16 + sstep(0.08, 0.45, T.uni(120, 900, 1, seed=5))
    a = moss(T, S, w, 1900, 18, 70, 20, tall=0.42, power=1.0, dry=0.24, shoot=4.4, spike=0.24, bright=1.75)
    b = moss(T, S, w * (0.3 + sstep(0.35, 0.8, T.uni(60, 400, 1, seed=6))), 2300, 7, 28, 40, tall=0.46, power=1.4, dry=0.34, shoot=3.2, spike=0.28, bright=1.75)
    cov = np.maximum(a, b)
    S.gain(np.exp(0.20 * T.noise(40, 420, 1, seed=7)))
    warm = sstep(0.5, 0.95, T.uni(70, 700, 1, seed=8)) * cov
    S.mul(warm * 0.8, (1.35, 1.12, 0.75))
    grass(T, S, 950, 60, w=0.05 + sstep(0.5, 0.95, T.uni(60, 500, 1, seed=9)))
    leaves(T, S, 60, 70, size=(18, 44))
    return finish(T, S, ao_radius=42, ao_gain=1.0, ao_pow=1.15)


@tileset("GravelWet", 2.0, seed=62, shot="ground")
def gravel_wet(T):
    """水際の砂利。角の取れた割石が z バッファで積み重なり、低い所に薄い水が溜まる"""
    r = T.rng(1)
    L = T.size
    n1, n2 = T.noise(1.6, 12, 0.8, seed=2), T.noise(0.8, 5, 0.4, seed=3)
    bed = 5.0 * T.noise(180, 900, 1.5, seed=4)
    gr = T.cells(3.4, jit=0.95, seed=5)
    sand = np.clip(1 - gr["f1"] / 2.2, 0, 1) ** 0.6 * (0.4 + T.rnd(gr, 1))
    S = Surf(T, rough=0.6)
    S.h = bed - 4.0 + 1.6 * sand + 0.35 * n1
    S.c = lut(np.clip(0.2 + 0.6 * T.rnd(gr, 2) + 0.10 * n2, 0, 1), [(0, H("2c261f")), (0.5, H("5a4f41")), (0.85, H("85796a")), (1, H("a09a8c"))])
    pal = [(H("74736d"), .27), (H("5b5d5d"), .23), (H("8c8271"), .16), (H("7a6550"), .10), (H("45494c"), .12), (H("a8a294"), .06), (H("6d4638"), .04), (H("5a5f52"), .02)]
    pw = np.array([q for _, q in pal])
    ID, EDG = np.full((T.n, T.n), -1, np.int32), T.zeros()
    # 小さい石から順に撒き、大きい石ほど上に頭を出す
    count = 27000
    R = 4.4 * (1 - r.random(count) * (1 - (4.4 / 25) ** 1.7)) ** (-1 / 1.7)
    R = np.sort(R)
    X, Y = r.random((2, count)) * L
    big = np.clip((T.noise(100, 700, 1, seed=6) * 0.5 + 0.5), 0.05, 1)
    col = np.array([pal[k][0] for k in r.choice(len(pal), count, p=pw / pw.sum())]) * np.exp(r.normal(0, 0.2, (count, 1)) + r.normal(0, 0.03, (count, 3)))
    for i in range(count):
        q0 = R[i]
        if q0 > 12 and r.random() > 0.45 + big[int(Y[i] / T.p) % T.n, int(X[i] / T.p) % T.n]:
            continue
        idx, xl, yl, w = T.win(X[i], Y[i], q0 * 1.35)
        an, asp = r.random() * 3.14, r.uniform(0.62, 1.0)
        u, v = (xl * math.cos(an) + yl * math.sin(an)) / q0, (yl * math.cos(an) - xl * math.sin(an)) / (q0 * asp)
        p = r.uniform(2.0, 3.2)
        rho = (np.abs(u) ** p + np.abs(v) ** p) ** F(1 / p) / T.blob(np.arctan2(v, u), r, 0.11, 7, 0.9)
        z = np.sqrt(np.clip(1 - rho * rho, 0, 1)) * r.uniform(0.75, 1.0)
        for _k in range(r.integers(1, 4)):                          # 割れ面 (角は水に洗われて丸い)
            b = r.random() * 6.283
            sl = r.uniform(0.15, 0.8)
            z = smin(z, F(r.uniform(0.60, 0.98)) - sl * (u * math.cos(b) + v * math.sin(b)), 0.24)
        ox, oy = r.uniform(0, L, 2)
        h = bed[int(Y[i] / T.p) % T.n, int(X[i] / T.p) % T.n] - 3.8 + r.uniform(0, 3.2) + q0 * 0.60 * z + u * q0 * r.normal(0, 0.09)
        h = h + 0.10 * T.off(n1, w, ox, oy) + 0.05 * T.off(n2, w, ox, oy)
        m = (rho < 1) & (z > 0) & (h > S.h[idx])
        S.h[idx] = np.where(m, h, S.h[idx])
        ID[idx] = np.where(m, i, ID[idx])
        EDG[idx] = np.where(m, z, EDG[idx])
    st = ID >= 0
    rn = T.rng(7).random((3, count)).astype(F)
    # ---- 石ごとの柄: 層理・斑・白い脈
    q = np.maximum(ID, 0)
    band = T.warp(T.noise(1.2, 14, 0.6, sx=5, seed=8), 3 * n1, 3 * n1)
    spk = T.cells(1.9, jit=0.95, seed=9)
    tone = 0.10 * n1 + 0.07 * n2 + 0.20 * band * (rn[0][q] > 0.6) + 0.35 * (T.rnd(spk, 1) - 0.5) * (rn[1][q] > 0.55)
    S.put(st, col[q].astype(F) * np.exp(tone)[..., None])
    vein = np.exp(-(np.abs(T.noise(12, 60, 1.2, seed=10)) / 0.05) ** 2) * (rn[2][q] > 0.80) * st
    S.put(vein * 0.7, H("b9b3a4"))
    # ---- 濡れ: 低い所と全体のむら。水面は平ら
    rel = S.h - bed
    damp = np.clip(0.72 + 0.32 * T.noise(80, 700, 1, seed=11) - 0.032 * np.maximum(rel - 3, 0) + 0.08 * n1, 0, 1)
    lvl = -3.2 + 4.2 * sstep(0.2, 1.7, T.noise(160, 900, 1.2, seed=12)) - 0.9 * bed / 5
    deep = lvl - rel
    pool = sstep(-0.05, 0.35, deep)
    wetm = np.clip(np.maximum(damp, sstep(-2.6, 0, deep)), 0, 1)
    dry = np.where(st, 0.80, 0.88) + 0.03 * n2
    S.r = lerp(dry, 0.24 + 0.05 * n1, wetm)
    lm = luma(S.c)[..., None]
    wetc = np.clip(lm + (S.c - lm) * 1.35, 0.002, 1) * 0.42
    S.c += (wetc - S.c) * wetm[..., None]
    S.put(sstep(0.55, 0.95, T.uni(3, 30, 0.8, seed=13)) * st * (1 - wetm) * 0.35, H("8f8674"), 0.9)      # 乾いた泥の膜
    S.put(pool * np.clip(0.25 + 0.14 * np.maximum(deep, 0), 0, 0.85), H("201d17"))
    ripple = 0.05 * T.noise(18, 90, 1.4, seed=14)
    film = bed + lvl + ripple
    S.h = np.where(pool > 0, lerp(S.h, np.maximum(film, S.h), pool), S.h)
    S.r += (0.05 - S.r) * pool
    grass(T, S, 60, 80, L=(14, 55), W=(0.4, 0.9), lift=5, pal=("8d7a4e", "6a5a38", "57602c"))
    leaves(T, S, 16, 90, size=(16, 34))
    return finish(T, S, ao_radius=26, ao_gain=1.0)


# ================================================================ 布・縄・革
@tileset("CanvasCloth", 1.0, seed=71, shot="panel")
def canvas_cloth(T):
    """平織りの帆布 (無彩色)。糸 2.08 mm、太い節糸、たたみ皺、雨染みの輪"""
    L, m = T.size, 480
    wx, wy = 0.8 * T.noise(30, 260, 1.2, seed=2), 0.8 * T.noise(30, 260, 1.2, seed=3)
    U, V = (T.x + wx) * F(m / L), (T.y + wy) * F(m / L)
    iu, iv = np.floor(U).astype(np.int32), np.floor(V).astype(np.int32)
    fu, fv = (U - iu - F(0.5)) * 2, (V - iv - F(0.5)) * 2
    iu, iv = iu % m, iv % m
    r = T.rng(1)
    # 糸の太さ: 1 本ごとの差と、流れに沿う節
    slub = [T.sample(T.noise(6, 90, 0.9, sy=5, seed=4), (iu + F(0.5)) * F(L / m), T.y), T.sample(T.noise(6, 90, 0.9, sx=5, seed=5), T.x, (iv + F(0.5)) * F(L / m))]
    thk = [np.exp(r.normal(0, 0.06, m)).astype(F) for _ in range(2)]
    for q in thk:
        q[r.integers(0, m, 14)] *= 1.18
    ww = np.clip(0.93 * thk[0][iu] * (1 + 0.07 * slub[0]), 0.72, 1.25)
    wf = np.clip(0.93 * thk[1][iv] * (1 + 0.07 * slub[1]), 0.72, 1.25)
    cu, cv = np.sqrt(np.clip(1 - (fu / ww) ** 2, 0, 1)), np.sqrt(np.clip(1 - (fv / wf) ** 2, 0, 1))
    A = F(0.24)
    zw = A * np.cos(math.pi * (V - F(0.5) + iu)) + F(0.42) * ww * cu - 0.9 * (cu <= 0)
    zf = -A * np.cos(math.pi * (U - F(0.5) + iv)) + F(0.42) * wf * cv - 0.9 * (cv <= 0)
    warp = zw > zf
    weave = np.maximum(np.maximum(zw, zf), F(-0.35))
    # ---- 皺: 柔らかなうねり + 鋭い折り筋
    big = T.noise(110, 700, 1.7, seed=6)
    crease, crease2 = T.zeros(), T.zeros()
    jag = T.noise(14, 120, 1.4, seed=8)
    for k in range(46):                                            # 折り癖: ほぼまっすぐで、両端へ消える稜と谷
        ln, an = math.exp(r.uniform(math.log(60), math.log(460))), math.radians(r.choice([12, -8, 78, 101, 40, -35]) + r.normal(0, 7))
        idx, xl, yl, _w = T.win(*(r.random(2) * L), ln * 0.56)
        a, b = xl * math.cos(an) + yl * math.sin(an), yl * math.cos(an) - xl * math.sin(an)
        b = b + r.normal(0, 0.06) * a * a / ln * 2 + 0.9 * jag[idx]
        t = np.exp(-np.abs(b) / r.uniform(3.0, 9.0)) * np.clip(1 - (2 * a / ln) ** 2, 0, 1) ** 1.3 * r.uniform(0.3, 1.0)
        q = crease if k % 2 else crease2
        q[idx] = np.maximum(q[idx], t)
    crease, crease2 = T.blur(crease, 0.7), T.blur(crease2, 0.7)
    S = Surf(T, rough=0.90)
    S.h = weave + 4.2 * big + 0.8 * T.noise(16, 90, 1.4, seed=13) + 2.3 * crease - 2.0 * crease2
    # ---- 色: 無彩色。糸ごとの濃淡と毛羽
    tw, tf = np.exp(r.normal(0, 0.055, m)).astype(F), np.exp(r.normal(0, 0.055, m)).astype(F)
    v = 0.64 * np.where(warp, tw[iu] * (1 + 0.05 * slub[0]), tf[iv] * 0.97 * (1 + 0.05 * slub[1]))
    v = v * (0.42 + 0.58 * sstep(-0.30, 0.42, weave)) * np.exp(0.05 * T.noise(0.7, 4, 0.3, seed=14) + 0.06 * T.noise(60, 700, 1, seed=15))
    S.c = np.repeat(v[..., None], 3, -1).astype(F)
    fade = np.clip(crease + 0.4 * sstep(0.5, 1.6, big), 0, 1)
    S.mul(fade * 0.5, 1.16)
    S.mul(crease2 * 0.6, 0.74)
    s1 = T.uni(120, 700, 1.3, seed=16) + 0.05 * T.noise(4, 60, 1, seed=17)                         # 水染み: 縁が濃い
    ring = np.exp(-(np.maximum(s1 - 0.74, 0) / 0.035)) * (s1 > 0.74) + 0.30 * (s1 > 0.74)
    s2 = T.uni(60, 380, 1.3, seed=18) + 0.05 * T.noise(4, 60, 1, seed=19)
    ring = np.maximum(ring, 0.8 * np.exp(-(np.maximum(s2 - 0.86, 0) / 0.025)) * (s2 > 0.86) + 0.2 * (s2 > 0.86))
    S.mul(np.clip(T.blur(ring, 0.7), 0, 1) * 0.42, (0.60, 0.57, 0.53))
    S.mul(sstep(0.50, 0.95, T.uni(8, 300, 1, seed=20)) * 0.30, (0.66, 0.63, 0.58))
    mc = T.cells(11, jit=0.95, seed=21)
    mil = (1 - sstep(0.5, 1.0, mc["f1"] / (0.5 + 1.6 * T.rnd(mc, 1) ** 2))) * (T.rnd(mc, 2) > 0.55) * sstep(0.7, 0.95, T.uni(80, 500, 1, seed=22))
    S.put(mil * 0.6, H("3b3a36"))
    # 毛羽とほつれ糸
    k = 700
    a0, ln = r.random(k)[:, None] * 6.283, r.uniform(3, 16, k)[:, None]
    t = np.linspace(0, 1, 40)[None, :]
    ph = a0 + r.normal(0, 1.6, k)[:, None] * t
    X, Y = r.random(k)[:, None] * L + np.cumsum(np.cos(ph), 1) * ln / 40, r.random(k)[:, None] * L + np.cumsum(np.sin(ph), 1) * ln / 40
    z, fid, _t, _s = T.strokes(X.astype(F), Y.astype(F), np.full(X.shape, 1.0, F), np.full(X.shape, 0.16, F), cross=3)
    S.put((fid >= 0) * 0.45, (0.70, 0.69, 0.67))
    S.h += (fid >= 0) * 0.14
    return finish(T, S, ao_radius=9, ao_gain=0.9)


@tileset("RopeHemp", 0.2, px=1024, seed=72, shot="rope")
def rope_hemp(T):
    """三つ撚りの麻縄。長さ方向 = U。V 1 タイルに撚り 12 本 = 縄 1 周は V 0.25 (3 本) ごとに継ぎ目なく閉じる"""
    L, kx, ky = T.size, 9, 12
    k = math.hypot(kx, ky)
    ca, sa, w = ky / k, kx / k, L / k                              # 撚りの向き 36.9 度、幅 13.3 mm
    wob = 0.16 * T.noise(12, 90, 1.2, seed=2)
    ph = (T.x * kx + T.y * ky) / F(L) + wob * F(0.10)
    si = np.floor(ph).astype(np.int32)
    s = (ph - si - F(0.5)) * 2
    al = T.x * ca - T.y * sa                                       # 撚りに沿う長さ
    R = w / 2 * 1.04
    q = np.clip(s / 1.04, -0.999, 0.999)
    arc, dome = np.arcsin(q) * F(R), np.sqrt(1 - q * q)
    # ---- 撚り糸: 縄の軸とほぼ平行に見える。1 本 2.4 mm、少しずつ太さが違う
    yw = 2.4
    yp = (arc * F(ca) - al * F(sa)) / F(yw) + 0.08 * T.noise(8, 60, 1, seed=3)
    yf = (yp - np.floor(yp) - F(0.5)) * 2
    yarn = np.sqrt(np.clip(1 - (yf * 0.97) ** 2, 0, 1))
    # 繊維は糸の中でさらに撚れている
    f1 = T.noise(0.30, 1.6, 0.3, sx=16, ang=9, seed=4)
    f2 = T.noise(0.5, 4, 0.5, sx=14, ang=-4, seed=5)
    fib = 0.6 * f1 + 0.5 * f2
    wear = T.uni(12, 120, 1, seed=6)
    S = Surf(T, rough=0.88)
    S.h = R * 0.92 * dome + 0.85 * yarn * (1 - 0.3 * wear) + 0.045 * fib + 0.35 * T.noise(10, 60, 1.2, seed=7)
    t = 0.50 + 0.09 * fib + 0.22 * (yarn - 0.6) + 0.07 * T.noise(4, 40, 1, sx=4, seed=8)
    S.c = lut(np.clip(t, 0, 1), [(0, H("54412a")), (0.35, H("86704b")), (0.6, H("a8916a")), (0.85, H("c4b08a")), (1, H("d8c8a6"))])
    gap = sstep(0.62, 0.15, dome)
    S.mul(gap * 0.85, (0.30, 0.26, 0.22))
    S.mul(sstep(0.55, 0.05, yarn) * 0.75, (0.50, 0.44, 0.36))
    S.put(sstep(0.62, 0.98, T.uni(10, 110, 1, seed=9)) * 0.50, H("4a3a28"), 0.8)                   # 手垢とタール
    S.put(sstep(0.6, 0.95, T.uni(1, 8, 0.5, seed=10)) * gap * 0.5, H("3c3a24"))
    # ---- はみ出した毛
    r = T.rng(11)
    m = 520
    ln = np.exp(r.uniform(math.log(2.5), math.log(16), m))[:, None]
    tt = np.linspace(0, 1, 60)[None, :]
    an = (r.normal(0.12, 0.30, m) + math.pi * (r.random(m) > 0.5))[:, None] + r.normal(0, 0.5, m)[:, None] * tt
    x0, y0 = T.pick(0.05 + dome ** 2, m, 12)
    X, Y = x0[:, None] + np.cumsum(np.cos(an), 1) * ln / 60, y0[:, None] + np.cumsum(np.sin(an), 1) * ln / 60
    Z = T.sample(T.blur(S.h, 0.6), X.astype(F), Y.astype(F)) + 0.10 + r.uniform(0.05, 0.7, (m, 1)) * np.sin(math.pi * np.clip(tt, 0, 1))
    wd = r.uniform(0.07, 0.13, (m, 1)) * np.clip(1.2 - tt, 0, 1)
    z, fid, _t, _s = T.strokes(X.astype(F), Y.astype(F), Z.astype(F), wd.astype(F), cross=3)
    on = (fid >= 0) & (z > S.h)
    sh = np.clip(T.blur(on.astype(F), 0.18), 0, 1) * (~on)
    S.mul(sh * 0.5, 0.55)
    S.put(on * 0.6, (H("bba77e")[None, :] * np.exp(r.normal(0, 0.2, (m, 1)))).astype(F)[np.maximum(fid, 0)])
    S.h = np.where(on, np.minimum(z, S.h + 0.16), S.h)
    return finish(T, S, ao_radius=6, ao_gain=0.9)


@tileset("LeatherWorn", 0.4, px=1024, ss=3, seed=73, shot="metal")
def leather_worn(T):
    """使い込んだ牛革。毛穴まわりの細胞状のシボ、曲げ皺、擦れて明るく滑らかになった所"""
    r = T.rng(1)
    wx, wy = 0.5 * T.noise(3, 24, 1, seed=2), 0.5 * T.noise(3, 24, 1, seed=3)
    st = 1 + 0.12 * T.noise(30, 160, 1.3, seed=4)
    c1 = T.cells(2.3, 1.9, 0.95, seed=5, x=T.x + wx * st, y=T.y + wy * st, edge=True)
    c2 = T.cells(1.05, jit=0.95, seed=6, x=T.x + wx, y=T.y + wy, edge=True)
    d1, d2 = [T.blur(q, 0.09) for q in (sstep(0.40, 0.0, c1["e"]), sstep(0.22, 0.0, c2["e"]))]
    peb = T.blur(np.sqrt(np.clip(c1["e"] / 0.75, 0, 1)), 0.10)
    # ---- 曲げ皺: 方向のそろった浅い溝
    f = T.noise(7, 60, 1.2, sx=3.2, ang=14, seed=7)
    zone = sstep(0.35, 0.85, T.uni(50, 260, 1, seed=8))
    fold = np.exp(-(np.abs(f) / 0.09) ** 1.2) * zone
    f = T.noise(16, 110, 1.4, sx=2.4, ang=-28, seed=9)
    deep = 0.7 * np.exp(-(np.abs(f) / 0.030) ** 1.1) * sstep(0.66, 0.98, T.uni(60, 260, 1, seed=10))
    wear = 0.62 * T.uni(40, 260, 1, seed=11) + 0.38 * T.uni(3, 30, 0.8, seed=12)
    wm = sstep(0.50, 0.92, wear)
    fine, mid = T.noise(0.25, 1.6, 0.3, seed=13), T.noise(2, 18, 0.9, seed=14)
    sc = scratches(T, [(26, (8, 70), (0.25, 0.7), 2), (260, (2, 16), (0.12, 0.35), 3)], 15)
    S = Surf(T, rough=0.60)
    S.h = 0.9 * T.noise(40, 220, 1.6, seed=16) + 0.10 * mid + (0.20 * peb - 0.10 * d1 - 0.045 * d2) * (1 - 0.72 * wm) + 0.008 * fine
    S.h -= 0.38 * fold + 0.75 * deep + 0.16 * sc
    t = 0.50 + 0.13 * mid + 0.05 * fine + 0.12 * T.noise(20, 200, 1, seed=17) + 0.08 * (T.rnd(c1, 1) - 0.5)
    S.c = lut(np.clip(t, 0, 1), [(0, H("35241a")), (0.4, H("4c3224")), (0.7, H("62432f")), (1, H("7b563c"))])
    S.put((d1 * 0.50 + d2 * 0.18) * (1 - 0.4 * wm), H("23150e"), 0.72)
    S.put(wm * 0.60, lut(np.clip(t + 0.05 * (peb - 0.5), 0, 1), [(0, H("5e4230")), (0.5, H("825f46")), (1, H("a27e60"))]), 0.40)
    S.put(wm * d1 * 0.45, H("452a1a"))
    hi = T.hump(S.h, 1.6, 6.0)
    S.put(np.clip(hi, 0, 1) * 0.22, H("94704f"), 0.42)
    S.put(np.clip(fold * 0.75 + deep, 0, 1) * 0.75, H("1c110b"), 0.80)
    rim = np.clip(T.blur(deep, 0.6) * 1.6 - deep * 1.4, 0, 1)
    S.put(rim * 0.45, H("a37149"), 0.5)
    S.put(sc * 0.75, H("b08a66"), 0.75)
    S.put(sstep(0.78, 0.97, T.uni(20, 150, 1, seed=18)) * 0.5, H("1f150f"), 0.46)                  # 油染み
    S.r += 0.04 * mid
    return finish(T, S, ao_radius=2.4, ao_gain=1.6)


# ================================================================ 硝子・水
@tileset("GlassOld", 1.0, px=1024, seed=81, shot="metal")
def glass_old(T):
    """手吹き円筒法の古い板硝子。ゆるい歪みと引き筋、気泡、雨だれと埃の膜。色は透過の着色として使う"""
    r = T.rng(1)
    S = Surf(T, rough=0.045)
    S.h = 1.6 * T.noise(110, 620, 1.8, sy=1.8, seed=2) + 0.42 * T.noise(45, 220, 1.6, sy=3.0, seed=3) + 0.035 * T.noise(12, 60, 1.4, sy=6, seed=4)
    S.c = lut(np.clip(0.5 + 0.18 * T.noise(200, 900, 1.2, seed=5), 0, 1), [(0, (0.46, 0.60, 0.53)), (1, (0.58, 0.70, 0.62))])
    for _ in range(95):                                            # 気泡: 引かれた向きに細長い
        a = 0.6 + 3.0 * r.random() ** 3
        b = a * r.uniform(1.2, 3.4)
        idx, xl, yl, _w = T.win(*(r.random(2) * T.size), a * 2.4, b * 2.4)
        q = np.hypot(xl / a, yl / b)
        S.h[idx] += 0.16 * a * np.sqrt(np.clip(1 - q * q, 0, 1)) - 0.05 * a * np.exp(-((q - 1.15) / 0.2) ** 2)
        m = np.exp(-((q - 0.95) / 0.16) ** 2) * 0.55
        for c_ in range(3):
            S.c[..., c_][idx] *= 1 - m
        S.r[idx] = np.maximum(S.r[idx], 0.16 * m)
    sc = scratches(T, [(30, (15, 160), (0.4, 0.9), 2), (120, (4, 40), (0.3, 0.6), 2)], 6)
    S.h -= 0.02 * sc
    dust = 0.45 * T.uni(60, 600, 1, sy=1.5, seed=7) + 0.30 * T.uni(3, 40, 0.8, sy=4, seed=8) + 0.25 * T.uni(1.5, 10, 0.3, seed=9)
    film = sstep(0.42, 0.88, dust)
    run = sstep(0.60, 0.95, T.uni(3, 34, 0.8, sy=20, seed=10)) * T.uni(80, 600, 1, sy=2, seed=11)
    S.put(film * 0.42, H("8d8676"), 0.34)
    S.put(run * 0.40, H("a39c8a"), 0.40)
    for x, y in zip(*T.pick(0.15 + film, 340, 12)):                # 乾いた水滴
        R = 1.0 + 4.5 * r.random() ** 2.2
        idx, xl, yl, _w = T.win(x, y, R * 1.7)
        q = np.hypot(xl, yl * r.uniform(0.8, 1.0)) / (R * T.blob(np.arctan2(yl, xl), r, 0.08, 6))
        m = r.uniform(0.25, 0.7) * (np.exp(-((q - 1) / 0.16) ** 2) + 0.15 * (q < 1))
        for c_, v_ in enumerate(H("b9b2a0")):
            S.c[..., c_][idx] += (v_ - S.c[..., c_][idx]) * m * 0.7
        S.r[idx] += (0.42 - S.r[idx]) * m
    S.put(sc * 0.4, (0.72, 0.76, 0.72), 0.3)
    return finish(T, S, ao_radius=5, ao_gain=0.5)


@tileset("WaterFlow", 4.0, px=1024, seed=82, only=("N",), shot="ground")
def water_flow(T):
    """流れる水面の法線 (流れ = V 方向)。向きのそろった波に、渦でよじれた細波を重ねる。2 枚を別速度で流して使う"""
    wx, wy = 32 * T.noise(500, 2400, 1.6, seed=2), 32 * T.noise(500, 2400, 1.6, seed=3)
    out = T.zeros()
    # 波長帯ごとに、峰が流れと交わる向きの波を 2 方向から重ねる (交差して菱形のさざ波になる)
    for lo, hi, amp, st, ang, sd in ((480, 1100, 15.0, 1.5, 6, 4), (230, 480, 6.2, 1.9, 24, 5), (230, 480, 5.6, 1.9, -29, 6),
                                     (105, 230, 2.3, 2.3, 38, 7), (105, 230, 2.2, 2.3, -33, 8), (95, 190, 1.5, 2.4, 3, 9),
                                     (48, 100, 0.62, 2.4, 20, 10), (48, 100, 0.58, 2.4, -46, 11)):
        n = T.warp(T.noise(lo, hi, 1.3, sx=st, ang=ang, seed=sd), wx, wy, 3)
        gust = np.exp(0.55 * T.noise(300, 1800, 1.2, sy=2.2, seed=sd + 20))                    # 流れに沿う帯で荒さが変わる
        out += amp * gust * (np.exp(0.62 * np.clip(n, -3, 2.6)) - F(1.212)) / 0.62                        # 山を尖らせ、谷を平たく
    S = Surf(T, rough=0.05)
    S.h = T.blur(out, 5)
    gx, gy = T.grad(S.h)
    S.h *= F(0.20) / np.sqrt((gx * gx + gy * gy).mean())           # 傾きの二乗平均 0.20
    n = S.T.normal(S.h, 1.0, 1.4)
    n = tb._down(n, T.ss)
    n /= np.sqrt((n * n).sum(-1, keepdims=True))
    o = np.ones_like(n)
    o[..., 1], o[..., 2] = 0.06, 0.0
    return {"bc": np.full_like(n, 1) * np.array([0.02, 0.05, 0.05], F), "n": n, "orm": o}


# ================================================================ Blender での撮影
def _shots(names, samples, res, views, src):
    """書き出し済みの JPG を UE と同じ材質 (tex_mat, 変位なし) で形状に貼って撮る"""
    sys.path.insert(0, str(tb.ROOT / "Tools" / "Blender"))
    import twlib as tw
    if src:
        import twlib.mats as mats
        mats.TEX = Path(src)
    out = []
    for n in names:
        sheet = []
        for tag, fn in SCENES[SETS[n]["shot"]].items():
            if views and tag not in views:
                continue
            tw.reset(1)
            fn(tw, n, SETS[n]["size"])
            f = tb.PREVIEW / f"shot_{n}_{tag}.png"
            tw.render(f, samples, res)
            sheet.append(f)
        out.append(tw.contact(sheet, f"sheet_{n}.png", cols=2 if len(sheet) > 1 else 1))
        print(n, out[-1], flush=True)
    return out


def _expo(tw, ev):
    import bpy
    bpy.context.scene.view_settings.exposure = ev


def _quad(tw, name, o, u, v, lu, lv, tile, mat, uv0=(0.0, 0.0), sag=None, seg=(1, 1)):
    """原点 o から u, v 方向へ lu x lv m の面。UV は実寸 / tile。sag(s, t) で面外へ変形"""
    u, v = np.array(u, float), np.array(v, float)
    u, v = u / np.linalg.norm(u), v / np.linalg.norm(v)
    nn = np.cross(u, v)
    a, b = seg
    vs, fs, uv = [], [], []
    for j in range(b + 1):
        for i in range(a + 1):
            s, t = i / a * lu, j / b * lv
            q = np.array(o, float) + u * s + v * t + (nn * sag(s, t) if sag else 0)
            vs.append(tuple(q))
            uv.append((s / tile + uv0[0], t / tile + uv0[1]))
    for j in range(b):
        for i in range(a):
            k = j * (a + 1) + i
            fs.append((k, k + 1, k + a + 2, k + a + 1))
    ob = tw.mesh_obj(name, vs, fs, mat, smooth=sag is not None)
    lay = ob.data.uv_layers.new(name="UVMap")
    for lp in ob.data.loops:
        lay.uv[lp.index].vector = uv[lp.vertex_index]
    return ob


def _roof(cam):
    def fn(tw, n, size):
        e = math.radians(52)
        up = np.array((-math.cos(e), 0, math.sin(e)))       # 流れ上向き
        nr = np.array((math.sin(e), 0, math.cos(e)))        # 屋根面の法線
        m = tw.tex_mat("MI_" + n, n, vcol=False)
        _quad(tw, "roof", up * -6 + np.array((0, -9, 0)), (0, 1, 0), up, 18, 14, size, m)
        _expo(tw, -0.5)
        tw.world_sky(sun_elev=20, sun_azim=cam.get("az", 28), strength=0.22, sun_strength=1.0)
        c = nr * cam["h"] + np.array((0, cam["y"], 0)) + up * cam["s"]
        t = np.array((0, cam["ty"], 0)) + up * cam["ts"]
        tw.camera(tuple(c), tuple(t), cam.get("lens", 28))
    return fn


def _wall(tw, w=7.0, h=5.0, x=0.0):
    m = tw.flat_mat("MI_PreviewWall", (0.34, 0.31, 0.26), 0.92)
    return _quad(tw, "wall", (x, -w / 2, -0.5), (0, 1, 0), (0, 0, 1), w, h, 1.0, m)


def _floor(tw, z=0.0, c=(0.10, 0.095, 0.085)):
    m = tw.flat_mat("MI_PreviewFloor", c, 0.9)
    return _quad(tw, "floor", (-6, -6, z), (1, 0, 0), (0, 1, 0), 16, 12, 1.0, m)


def _beam(cam):
    def fn(tw, n, size):
        """木骨の一部: 柱 2 本・梁 2 本・筋交い。20 cm 角、面取り 6 mm"""
        m = tw.tex_mat("MI_" + n, n, vcol=False)
        _wall(tw)
        _floor(tw, -0.5)
        obs = []
        for i, (c, L, ax, off) in enumerate((((0.02, 0, 0.10), 5.0, "Y", 0.0), ((0.02, 0, 2.2), 5.0, "Y", 0.53),
                                             ((0.0, -0.95, 1.15), 1.9, "Z", 0.21), ((0.0, 0.95, 1.15), 1.9, "Z", 0.77))):
            s = {"Y": (0.2, L, 0.2), "Z": (0.2, 0.2, L)}[ax]
            b = tw.box(s, (0, 0, 0), f"beam{i}", m, bevel=0.007)
            tw.uv_box(b, size, (0.13 * i, off), along=ax)
            tw.move(b, c)
            obs.append(b)
        b = tw.box((0.16, 0.18, 2.25), (0, 0, 0), "brace", m, bevel=0.007)
        tw.uv_box(b, size, (0.4, 0.37), along="Z")
        tw.move(b, (-0.01, 0.0, 1.15), (43, 0, 0))
        _expo(tw, -0.2)
        tw.world_sky(sun_elev=24, sun_azim=62, strength=0.2, sun_strength=1.0)
        tw.camera(cam["c"], cam["t"], cam.get("lens", 35))
    return fn


def _water(tw, n):
    """法線だけの水面"""
    m = tw.tex_mat("MI_" + n, n, vcol=False)
    for q in m.node_tree.nodes:
        if q.type == "BSDF_PRINCIPLED":
            for k, v in (("Base Color", (0.012, 0.045, 0.040, 1)), ("Roughness", 0.05), ("Metallic", 0.0)):
                for lk in list(q.inputs[k].links):
                    m.node_tree.links.remove(lk)
                q.inputs[k].default_value = v
    return m


def _ground(cam, dry=True):
    def fn(tw, n, size):
        m = tw.tex_mat("MI_" + n, n, vcol=False) if len(SETS[n]["only"]) > 1 else _water(tw, n)
        _quad(tw, "ground", (-4, -9, 0), (0, 1, 0), (-1, 0, 0), 18, 14, size, m)
        _quad(tw, "ground2", (10, -9, 0), (0, 1, 0), (-1, 0, 0), 18, 14, size, m)
        _expo(tw, -0.45)
        tw.world_sky(sun_elev=cam.get("el", 17), sun_azim=cam.get("az", -62), strength=0.22, sun_strength=1.0)
        tw.camera(cam["c"], cam["t"], cam.get("lens", 26))
    return fn


TINTS = {"WoodPaint": ("Oxide", "Teal", "Bottle", "Ivory"), "SteelPaint": ("Teal", "Oxide", "Ochre", "Graphite"), "CanvasCloth": ("Madder", "Indigo", "Raw")}


def _tint(n, c):
    import json
    return json.loads((tb.ROOT / "SourceAssets" / "Data" / "tints.json").read_text(encoding="utf-8"))[f"MI_{n}_{c}"]


def _panel(cam):
    def fn(tw, n, size):
        """塗り分けた板 4 枚 (実際の着色値を乗算) と、無着色の板"""
        _floor(tw, 0.0)
        cols = list(TINTS[n]) + [None]
        for i, c in enumerate(cols):
            k = {} if c is None else {"tint": _tint(n, c)}
            m = tw.tex_mat(f"MI_{n}_{c}", n, vcol=False, **k)
            y = (len(cols) / 2 - i) * 0.96
            b = tw.box((0.05, 0.92, 2.0), (0, 0, 0), f"p{i}", m, bevel=0.004)
            tw.uv_box(b, size, (0.21 * i, 0.13 * i))
            tw.move(b, (0, y - 0.48, 1.01))
        _expo(tw, -0.3)
        tw.world_sky(sun_elev=24, sun_azim=cam.get("az", 28), strength=0.22, sun_strength=1.0)
        tw.camera(cam["c"], cam["t"], cam.get("lens", 35))
    return fn


def _metal(cam):
    def fn(tw, n, size):
        """丸棒・角材・立て掛けた板。小物に貼ったときの見え"""
        _floor(tw, 0.0, (0.16, 0.15, 0.135))
        m = tw.tex_mat("MI_" + n, n, vcol=False)
        k = 0.5 if size < 0.6 else 1.0                      # 革は半分の大きさの小物で見る
        pl = tw.box((0.03 * k, 0.62 * k, 0.62 * k), (0, 0, 0), "plate", m, bevel=0.004 * k)
        tw.uv_box(pl, size, (0.1, 0.2))
        tw.move(pl, (-0.16 * k, 0.10 * k, 0.31 * k), (0, -14, 0))
        b = tw.box((0.10 * k, 0.10 * k, 0.55 * k), (0, 0, 0), "bar", m, bevel=0.006 * k)
        tw.uv_box(b, size, (0.4, 0.1), along="Z")
        tw.move(b, (0.06 * k, 0.30 * k, 0.05 * k), (90, 0, 12))
        seg, R, L = 64, 0.055 * k, 0.5 * k
        vs = [(R * math.cos(2 * math.pi * i / seg), R * math.sin(2 * math.pi * i / seg), z) for z in (0, L) for i in range(seg + 1)]
        c = tw.mesh_obj("rod", vs, [(i, i + 1, i + seg + 2, i + seg + 1) for i in range(seg)], m, smooth=True)
        lay = c.data.uv_layers.new(name="UVMap")
        for lp in c.data.loops:
            q = lp.vertex_index
            lay.uv[lp.index].vector = ((q % (seg + 1)) / seg * 2 * math.pi * R / size, (L if q > seg else 0) / size + 0.3)
        tw.move(c, (0.10 * k, -0.30 * k, 0))
        _expo(tw, -0.2)
        tw.world_sky(sun_elev=22, sun_azim=38, strength=0.25, sun_strength=1.0)
        tw.camera(tuple(v * k for v in cam["c"]), tuple(v * k for v in cam["t"]), cam.get("lens", 40))
    return fn


def _rope(cam):
    def fn(tw, n, size):
        """縄 3 本 (直径 30 / 20 / 12 mm)。1 周 = V 0.25、長さ方向も同じ比率で縮める"""
        _floor(tw, 0.0, (0.20, 0.17, 0.13))
        m = tw.tex_mat("MI_" + n, n, vcol=False)
        for j, d in enumerate((0.030, 0.020, 0.012)):
            seg, N, R = 24, 90, d / 2
            t = np.linspace(-0.5, 0.5, N)
            P = np.stack([0.03 * np.sin(t * 7 + j) - 0.055 * j + 0.05, t, np.full(N, R)], 1)
            vs, uv, fs = [], [], []
            for i in range(N):
                g = np.gradient(P, axis=0)[i]
                g = g / np.linalg.norm(g)
                sd = np.cross((0, 0, 1), g)
                for q in range(seg + 1):
                    a = 2 * math.pi * q / seg - math.pi / 2
                    vs.append(tuple(P[i] + R * (math.cos(a) * sd + math.sin(a) * np.array((0, 0, 1)))))
                    uv.append((t[i] / (math.pi * d) * 0.25, q / seg * 0.25))
            for i in range(N - 1):
                for q in range(seg):
                    k = i * (seg + 1) + q
                    fs.append((k, k + 1, k + seg + 2, k + seg + 1))
            o = tw.mesh_obj(f"rope{j}", vs, fs, m, smooth=True)
            lay = o.data.uv_layers.new(name="UVMap")
            for lp in o.data.loops:
                lay.uv[lp.index].vector = uv[lp.vertex_index]
        _expo(tw, -0.2)
        tw.world_sky(sun_elev=24, sun_azim=50, strength=0.25, sun_strength=1.0)
        tw.camera(cam["c"], cam["t"], cam.get("lens", 50))
    return fn


SCENES = {
    "metal": {"stand": _metal(dict(c=(1.05, -0.22, 0.52), t=(0, 0.0, 0.22)))},
    "rope": {"stand": _rope(dict(c=(0.26, -0.10, 0.17), t=(0.0, 0.0, 0.01)))},
    "panel": {
        "stand": _panel(dict(c=(3.6, -1.1, 1.5), t=(0, 0.0, 1.0), lens=30)),
        "close": _panel(dict(c=(0.40, 1.02, 1.22), t=(0.02, 1.18, 1.15), lens=32)),
    },
    "ground": {
        "stand": _ground(dict(c=(0, 0, 1.6), t=(-2.0, 0.35, 0))),
        "close": _ground(dict(c=(0, 0.2, 0.36), t=(-0.20, 0.27, 0), lens=32)),
        "rake": _ground(dict(c=(0, 0, 0.5), t=(-1.1, 0.5, 0), lens=30, az=-20, el=12)),
        "far": _ground(dict(c=(6, -1, 6.5), t=(-1.0, 1.0, 0), lens=30)),
    },
    "beam": {
        "stand": _beam(dict(c=(2.5, -0.75, 1.35), t=(0, -0.05, 1.15), lens=30)),
        "close": _beam(dict(c=(0.46, -0.62, 1.42), t=(0.1, -0.90, 1.30), lens=32)),
    },
    "roof": {
        "stand": _roof(dict(h=1.5, y=-0.9, s=0.1, ty=1.3, ts=0.55, lens=26)),
        "close": _roof(dict(h=0.36, y=-0.17, s=0.0, ty=0.0, ts=0.06, lens=32)),
        "far": _roof(dict(h=6.5, y=-5.5, s=-1.0, ty=0.6, ts=1.9, lens=30)),
        "rake": _roof(dict(h=0.55, y=-0.8, s=-0.35, ty=0.5, ts=0.35, lens=30, az=12)),
    },
}


# ================================================================ 実行
def build(name, px=None, ss=None):
    s = SETS[name]
    T = Tile(s["size"], px or s["px"], ss or s["ss"], s["seed"])
    return s["fn"](T)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--shots", action="store_true")
    ap.add_argument("--px", type=int, default=0)
    ap.add_argument("--ss", type=int, default=0)
    ap.add_argument("--crop", default="0.35,0.35")
    ap.add_argument("--views", default="")
    ap.add_argument("--samples", type=int, default=24)
    ap.add_argument("--res", default="800,600")
    ap.add_argument("--dir", default="", help="テクスチャの入出力先 (既定は SourceAssets/Textures)")
    a = ap.parse_args()
    names = [n for n in a.only.split(",") if n] or list(SETS)
    if a.shots:
        _shots(names, a.samples, tuple(int(v) for v in a.res.split(",")), [v for v in a.views.split(",") if v], a.dir)
        return
    for n in names:
        t = time.time()
        if a.preview:
            m = build(n, a.px or 1024, a.ss or 1)
            print(n, "preview", tb.look(n, m, tuple(float(v) for v in a.crop.split(","))), f"{time.time() - t:.1f}s", flush=True)
        else:
            m = build(n, a.px or None, a.ss or None)
            fs = tb.write(n, m, a.dir or None, only=SETS[n]["only"])
            print(n, [f"{f.name} {f.stat().st_size // 1024}KB" for f in fs], f"{time.time() - t:.1f}s", flush=True)


if __name__ == "__main__":
    main()
