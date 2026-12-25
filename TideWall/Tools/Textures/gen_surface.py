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


def moss(T, S, w, count, rmin, rmax, seed, tall=0.55, power=1.6, dry=0.3, shoot=2.6, clusters=0, reach=45.0):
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
    top += (fine - 0.25) * shoot * 0.62 + n1 * 0.5
    cov = sstep(-0.35, 0.5, top - S.h)
    # 株のまわりに溜まる土
    S.put(np.clip(T.blur(cov, 6) * 1.3, 0, 0.7), H("2a2418"), 0.95)
    t = np.clip(0.06 + 0.60 * fine + 0.35 * (tone - 0.5) + 0.05 * n1 + 0.18 * sstep(0, 9, top - S.h), 0, 1)
    col = lut(t, MOSS)
    d = sstep(1.0 - dry, 1.25 - dry, tone + 0.18 * n1 + 0.25 * (fine - 0.4))[..., None]
    col = col * (1 - d) + d * (H("75603a") * (0.40 + 0.9 * fine[..., None]))
    S.put(cov, col, 0.95, 0.0)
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


def _ground(cam, dry=True):
    def fn(tw, n, size):
        m = tw.tex_mat("MI_" + n, n, vcol=False)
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


SCENES = {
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
