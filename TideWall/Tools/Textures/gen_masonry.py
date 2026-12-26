"""石積み・石畳・漆喰・煉瓦のタイリング PBR を高さ場から生成する

使い方: python gen_masonry.py [--only StoneAshlar,Cobble] [--preview] [--shots] [--out DIR]
  既定       2048px で T_<Set>_BC / _N / _ORM.jpg を SourceAssets/Textures へ書き出す
  --preview  1024px で計算し、確認画像だけを TW_PREVIEW へ出す (書き出しなし)
  --shots    書き出し済みテクスチャを Blender で撮影する (壁/地面 4x3m と 40cm の寄り)
"""
import argparse
import os
import sys
import time
from pathlib import Path

import numpy as np
from scipy import ndimage as ndi

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twtex import (F, REF, Rubble, Stones, Tile, chips, clamp_albedo, even_cols, even_out, fillet, lerp, lit, lum, mix, pack,  # noqa: E402
                   quad, save_jpg, seam_ratio, smax, smin, srgb, ss, wander)

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "SourceAssets" / "Textures"
PREV = Path(os.environ.get("TW_PREVIEW", str(ROOT / "Saved" / "Previews")))


# ================================================================ 共通部品
def courses(rng, S, rows, wmin, wmax, k, gap):
    """各段の縦目地位置。上下の段と gap mm 以上ずらす(破れ目地)。端の段どうしも周期で確かめる"""
    out = []
    for r in range(rows):
        best = None
        for _ in range(1500):
            w = rng.uniform(wmin, wmax, k)
            w *= S / w.sum()
            if w.min() < wmin * 0.98 or w.max() > wmax * 1.02:
                continue
            x = np.sort((rng.uniform(0, S) + np.concatenate([[0], np.cumsum(w)[:-1]])) % S)
            sc = 1e9
            for q in ([out[-1]] if out else []) + ([out[0]] if r == rows - 1 and out else []):
                d = np.abs(x[:, None] - q[None, :])
                sc = min(sc, np.minimum(d, S - d).min())
            if best is None or min(sc, gap) > best[0]:
                best = (min(sc, gap), x)
            if sc >= gap:
                break
        out.append(best[1])
    return out


def minerals(T, seed, pitch, table, key=None, uv=None):
    """結晶粒ごとに鉱物色を引く。table = [(割合, リニア色), ...]"""
    a, b = T.cells(pitch, seed, 1.0, key=key, uv=uv, want=("id", "id2"))
    p = np.cumsum([t[0] for t in table])
    pal = np.array([t[1] for t in table], F)
    idx = np.minimum(np.searchsorted(p / p[-1], a), len(table) - 1)
    return pal[idx] * (0.84 + 0.32 * b)[..., None]


def springs(T, key, spots, drip=16.0, thick=9.0):
    """染み出し口。spots = [(x, y, 半幅 mm, 強さ), ...]。水滴の筋ごとに強弱を付けた供給量を返す"""
    out = np.zeros((T.n, T.n), F)
    d = T.u(T.band(key, drip, 0.7)) ** 3 * 3.2
    for x, y, w, s in spots:
        ix, X, Y = T.window(x, y, w * 2.2, thick * 2.2)
        out[ix] += np.exp(-(X / w) ** 2 - (Y / thick) ** 2) * s * (0.25 + d[ix])
    return out


def finish(T, d):
    """高さ場から法線と遮蔽を作り、書き出し用の 3 枚にまとめる"""
    h = d["h"]
    n = T.normal(h, d.get("slope", 3.0))
    # 細かい隙間・石の丸み・目地全体の 3 段階の遮蔽を掛け合わせる
    ao = np.ones_like(h)
    for r, w in d.get("ao_r", ((6, 0.5), (24, 0.8), (90, 0.7))):
        ao *= lerp(1.0, T.hbao(h, r), w)
    ao = np.clip(ao / np.percentile(ao, 92), 0.08, 1.0)
    bc = clamp_albedo(d["bc"])
    rough = np.clip(d["rough"], 0.06, 1.0)
    orm = np.stack([ao, rough, np.zeros_like(ao)], -1).astype(F)
    return bc, n.astype(F), orm


# ================================================================ StoneAshlar
def stone_ashlar(T):
    """堤体の大型切石 (段高 500mm, 長さ 1.0-1.6m, 破れ目地)。
    縁取りノミの帯 + 中央はノミ突き/割り肌。目地から黒筋・石灰・鎹の錆が垂れる"""
    S, rng = T.S, T.rng("layout")
    rows, H = 8, 500.0
    js = courses(rng, S, rows, 1000, 1600, 3, 330)
    polys, half = [], []
    for r, xs in enumerate(js):
        for k in range(len(xs)):
            x0 = xs[k]
            x1 = xs[(k + 1) % len(xs)] + (S if k == len(xs) - 1 else 0)
            g = rng.uniform(4.5, 8.0, 4)
            polys.append(quad(x0 + g[0], r * H + g[1], x1 - g[2], (r + 1) * H - g[3], rng, 2.5))
            half.append(((x1 - x0) / 2, H / 2))
    n = len(polys)
    half = np.array(half)
    wx = T.fbm("wx", 260, 1.0, 14) * 1.6 + T.band("wx2", 34) * 0.5
    wy = T.fbm("wy", 260, 1.0, 14) * 1.6 + T.band("wy2", 34) * 0.5
    st = Stones(T, polys, rng.uniform(6, 16, n), wx, wy, reach=34)
    sd, sid = st.sd, st.id

    # ---- 石の面
    coarse = rng.permutation(np.arange(n) % 2 == 0)            # 半数は割り肌、残りはノミ突き
    margin = st.per(np.where(coarse, rng.uniform(20, 32, n), rng.uniform(30, 40, n)))
    boss = st.per(np.where(coarse, rng.uniform(3.0, 7.0, n), rng.uniform(3.0, 5.5, n)))
    rock = st.per(np.where(coarse, rng.uniform(0.72, 1.0, n), rng.uniform(0.04, 0.26, n)))
    wear = T.u(T.fbm("wear", 620, 0.7))                        # 1 = 風化して丸い
    ang = np.where(rng.random(n) < 0.5, 1, -1) * np.deg2rad(rng.uniform(34, 62, n))
    U, V = st.local(ang)
    w1, w2 = T.fbm("sw1", 180, 0.9, 10) * 7, T.fbm("sw2", 180, 0.9, 10) * 5
    U, V = U + w1, V + w2
    dl = st.per(half[:, 0]) - np.abs(st.lx)
    dt = st.per(half[:, 1]) - np.abs(st.ly)
    hor = dt < dl
    along = np.where(hor, st.lx, st.ly)
    across = np.where(hor, st.ly, st.lx)
    e = sd + T.band("me", 70) * 1.0 + T.band("me2", 19) * 0.6
    inn = np.maximum(e - margin, 0)
    # ノミ突き: 斜めに並ぶ細長い欠き取り
    pt = T.scars((66, 21), 3, 0.9, st.id, (U, V), curv=1.0, tilt=0.25, amp=0.55) * 6.4
    pt += T.scars((25, 11), 4, 1.0, st.id, (U + 13, V + 7), curv=1.0, tilt=0.35, amp=0.6) * 1.5
    pt += T.fbm("ptu", 170, 0.8, 30) * 1.5 - 3.2
    # 割り肌: 大中小の平らな断口。縁ぎわは辺から内へ向かう貝殻状の欠き取り
    rk = T.scars((270, 175), 5, 0.95, st.id, (st.lx + w1 * 2.4, st.ly + w2 * 2.4), curv=0.75, tilt=0.6, amp=0.5, ring=2) * 40
    q0 = T.scars((88, 130), 10, 0.85, st.id, (along + w1 * 1.4, inn + w2 * 1.4), curv=1.0, tilt=0.35, amp=0.6) * 19
    we = np.exp(-inn / 55.0)
    rk = lerp(rk, q0, we) - 7.0
    rk += T.scars((86, 60), 6, 1.0, st.id, (st.lx - w2 * 1.8, st.ly + w1 * 1.8), curv=0.8, tilt=0.6, amp=0.6, ring=2) * 12 - 4
    rk += T.scars((29, 22), 7, 1.0, st.id, (U, V), curv=0.9, tilt=0.5, amp=0.7) * 3.2 - 1.2
    rk += 9.0 * (1 - np.exp(-inn / 70.0))
    field = boss + lerp(pt * lerp(1.0, 0.55, wear), rk * lerp(1.0, 0.8, wear), rock)
    # 縁取り: 辺に直角の細いノミ目。割り肌の深い痕は帯まで食い込む
    mg = T.scars((10.5, 46), 8, 0.55, st.id, (along + w1 * 0.35, across + w2 * 0.3), curv=1.0, tilt=0.15, amp=0.5) * 2.2 - 0.8
    mg *= lerp(1.0, 0.5, wear)
    top = lerp(np.minimum(mg, field + 0.5), field, ss(margin - 1.5, margin + 3.5, e))
    # 面の傾き・うねり・据付け段差
    tx, ty = rng.normal(0, 0.0022, n), rng.normal(0, 0.005, n)
    top += st.per(tx) * st.lx + st.per(ty) * st.ly + st.per(rng.uniform(-2.2, 2.2, n))
    top += T.fbm("und", 420, 1.0, 40) * 1.4

    # ---- 欠け (稜と隅) と面の剥がれ
    spots = []
    for i, P in enumerate(polys):
        c = P.mean(0)
        for _ in range(rng.integers(5, 10)):
            k = rng.integers(0, 4)
            t = rng.choice([rng.uniform(0, 1), rng.beta(0.5, 0.5)])
            q = lerp(P[k], P[(k + 1) % 4], t)
            r = float(np.clip(rng.lognormal(2.75, 0.5), 8, 58))
            q = q + (q - c) / np.linalg.norm(q - c) * r * rng.uniform(0.1, 0.5)
            spots.append((q[0], q[1], r, r * rng.uniform(0.16, 0.30)))
        for _ in range(rng.integers(0, 3)):
            q = c + (P[0] - c) * rng.uniform(-0.85, 0.85, 2)
            r = float(np.clip(rng.lognormal(3.0, 0.45), 12, 55))
            spots.append((q[0], q[1], r, r * rng.uniform(0.07, 0.13)))
    fine = T.scars(21, 9, 1.0, curv=0.8, tilt=0.6, amp=0.6, ring=2) * 1.6 - 0.6
    ch = chips(T, top, spots, rng, fine)

    # ---- 粒・孔・割れ
    gid = T.cells(5.4, 11, 1.0, want=("id",))
    grit = T.band("grit", 8.0, 0.8)
    top += (gid - 0.5) * 0.42 + grit * 0.20
    clus = T.u(T.fbm("pit", 260, 0.5) + 0.5 * T.band("pit2", 60))
    pits = np.zeros_like(top)
    for pitch, seed, dens in ((31, 12, 0.30), (14, 13, 0.36)):
        pf, pid = T.cells(pitch, seed, 1.0, want=("f1", "id"))
        pr = np.maximum(pid - lerp(1.0, 1.0 - dens, ss(0.55, 0.95, clus)), 0) / dens * pitch * 0.42
        q = ss(1.0, 0.35, (pf + grit * 0.9) / np.maximum(pr, 0.5)) * (pr > 0.8)
        top -= q * np.minimum(pr * 0.5, 3.4)
        pits = np.maximum(pits, q * ss(0.8, 3.0, pr))
    crack = np.zeros_like(top)
    for i in rng.choice(n, 4, replace=False):
        P, c = polys[i], st.center[i]
        s = P[rng.integers(0, 4)] * 0.72 + c * 0.28 + rng.uniform(-60, 60, 2)
        pts = wander(rng, s[0], s[1], np.arctan2(c[1] - s[1], c[0] - s[0]) + rng.normal(0, 0.5), rng.uniform(260, 620))
        d, w = T.polyline(pts, 8.0, np.linspace(rng.uniform(2.4, 3.6), 1.2, len(pts)))
        crack = np.maximum(crack, ss(w, 0, d + grit * 0.4) * (sid == i) * (w > 0))
    top -= crack * 3.6
    # 吊り上げ用の鋏穴
    tong = np.zeros_like(top)
    for i in np.flatnonzero(rng.random(n) < 0.55):
        c = st.center[i] + rng.uniform([-60, -45], [60, 25])
        ix, X, Y = T.window(c[0], c[1], 46)
        tong[ix] = np.maximum(tong[ix], ss(24, 10, np.hypot(X * rng.uniform(0.85, 1.1), Y) + grit[ix] * 1.6))
    top -= tong * 15

    # ---- 縁の丸みと目地
    arr = np.maximum(3.0 + 3.2 * wear + 1.2 * T.band("arr", 120), 1.6)
    hs = top - fillet(sd, arr) - np.maximum(-sd, 0) * 2.6
    lost = T.u(T.fbm("lost", 520, 0.7, 30))
    m_lost = ss(0.78, 0.86, lost)
    m_new = ss(0.18, 0.12, lost)
    sand = T.band("sand", 5.5, 0.9) * 0.55 + T.band("sand2", 15, 0.6) * 0.9
    hm = -5.0 + T.fbm("mj", 160, 0.8, 12) * 2.0 + sand - 17 * m_lost + 4.5 * m_new
    hm = hm + 0.25 * np.minimum(sd, 0) - 0.55 * np.maximum(sd - 1.0, 0)      # 縁へ薄くかぶさって消える
    mortar = ss(-0.8, 0.8, hm - hs)
    h = np.maximum(hs, hm)

    # ---- 水の通り道: 目地を水源に、面の凹凸を避けて下る
    hb = T.blur(h, 5)
    gy = T.grad(T.blur(h, 4))[1]
    upface = ss(0.02, 0.42, gy)                                # 上を向いた面 = 雨と埃を受ける
    joint = ss(3.0, -1.0, sd)
    bed = joint * ss(14, 2, np.abs((T.Y + H / 2) % H - H / 2))
    sink = 1 - 0.5 * joint                                     # 目地は水を吸う
    brk = np.clip(0.72 + 0.30 * T.fbm("brk", 40, 0.2), 0.1, 1.4)

    def along_beds(cnt, w0, w1, s0, s1, dy=4.0):
        """段ごとに cnt 個ずつ、横位置を層化して染み出し口を置く(偏りによる繰り返し模様を防ぐ)"""
        q = []
        k = max(1, int(round(cnt * rows)))
        slot = rng.permutation(k)
        for i in range(k):
            q.append(((slot[i] + rng.uniform(0.1, 0.9)) * S / k, (i % rows) * H + dy, rng.uniform(w0, w1), rng.uniform(s0, s1)))
        return q

    wash = T.flow(bed * np.exp(1.5 * T.fbm("seep", 300, 0.1, 40)) * 0.0068, 640.0 * sink, hb, 0.25, 0.9)
    soot = T.flow(springs(T, "d1", along_beds(5.0, 8, 75, 0.03, 0.16)), 620.0 * sink, hb, 1.1, 0.04)
    thin = T.flow(bed * np.exp(1.9 * T.band("thin", 26, 0.9)) * 0.0034, 330.0 * sink, hb, 1.1, 0.015)
    lime = T.flow(springs(T, "d2", along_beds(2.3, 14, 85, 0.03, 0.17), 13), 250.0 * sink, hb, 0.9, 0.05)
    damp = T.flow(springs(T, "d3", along_beds(1.4, 60, 200, 0.03, 0.075), 60), 480.0, hb, 0.5, 0.5)
    # 鎹 (かすがい) は段の天端で縦目地をまたぐ。錆水は目地の上端と両爪から垂れる
    spots = []
    for r, xs in enumerate(js):
        for x in xs:
            if rng.random() < 0.5:
                s = rng.uniform(0.08, 0.30)
                spots.append((x, r * H + 14, 8, s))
                for sg in (-1, 1):
                    if rng.random() < 0.6:
                        spots.append((x + sg * rng.uniform(60, 130), r * H + 5, rng.uniform(9, 30), s * rng.uniform(0.3, 0.9)))
    rust = T.flow(springs(T, "d4", spots, 9, 12), 270.0 * (1 - 0.3 * joint), hb, 0.8, 0.16)

    # ================ 色
    cav = np.clip((T.blur(h, 5) - h) / 2.6, -1, 1)
    cav2 = np.clip((T.blur(h, 26) - h) / 9.0, -1, 1)
    gran = minerals(T, 21, 5.4, [(0.40, (0.335, 0.312, 0.275)), (0.35, (0.225, 0.217, 0.203)), (0.13, (0.085, 0.084, 0.083)),
                                 (0.12, (0.305, 0.245, 0.190))])
    gran = lerp(gran, minerals(T, 22, 13.0, [(0.5, (0.290, 0.272, 0.240)), (0.5, (0.215, 0.205, 0.190))]), 0.45)
    tone = rng.uniform(0.84, 1.14, n)
    warm = np.clip(rng.normal(0, 0.7, n), -1.2, 1.2)
    tint = np.stack([tone * (1 + 0.045 * warm), tone * (1 + 0.004 * warm), tone * (1 - 0.055 * warm)], -1)
    c = gran * tint[sid].astype(F)
    c *= (1 + 0.10 * T.fbm("vein", 380, 0.6, ax=3.5, ang=rng.uniform(-14, 14)))[..., None]
    c *= (1 + 0.11 * T.fbm("mott", 90, 0.5))[..., None]
    # 風化皮膜: 鉄分の褐色と灰色の膜。新しい欠けには乗らない
    film = T.u(T.fbm("film", 300, 0.4)) * (1 - 0.85 * ch)
    c = mix(c, (0.175, 0.142, 0.102), 0.42 * ss(0.45, 0.95, film))
    c = mix(c, (0.150, 0.150, 0.140), 0.35 * ss(0.55, 0.1, film))
    c *= (1 - 0.16 * ss(0.0, 0.7, cav2) + 0.16 * ss(0.0, 0.8, -cav2))[..., None]
    c = mix(c, c * 1.18 + 0.012, 0.7 * ch)
    # 上を向いた面の黒ずみとくぼみの汚れ
    c = mix(c, (0.066, 0.064, 0.050), 0.52 * upface * brk * (1 - 0.6 * ch))
    c = mix(c, (0.066, 0.061, 0.050), 0.60 * ss(0.08, 0.95, cav))
    c = mix(c, (0.046, 0.042, 0.035), np.clip(0.75 * np.maximum(pits * 0.8, tong * 0.9) + 0.7 * crack, 0, 1))
    # 目地モルタル
    mc = np.array((0.300, 0.276, 0.232), F) * (0.80 + 0.40 * T.cells(4.2, 31, 1.0, want=("id",))[..., None])
    mc = mix(mc, (0.40, 0.38, 0.335), 0.5 * m_new)
    mdirt = T.u(T.fbm("mdirt", 200, 0.5))
    mc = mix(mc, (0.060, 0.055, 0.045), 0.85 * m_lost + 0.45 * (1 - m_lost) * mdirt * (1 - m_new))
    c = lerp(c, mc, mortar[..., None])

    # ---- 垂れの着色
    s0 = ss(0.05, 0.95, 1 - np.exp(-wash * 1.0))
    s1 = 1 - np.exp(-soot * 1.0 * brk)
    s2 = 1 - np.exp(-thin * 1.0 * brk)
    c = mix(c, (0.058, 0.054, 0.043), 0.72 * s0 * np.clip(brk, 0, 1))
    c = mix(c, (0.045, 0.043, 0.036), np.clip(0.74 * s1 + 0.36 * s2, 0, 0.80))
    li = 1 - np.exp(-lime * 1.3 * brk)
    c = mix(c, (0.46, 0.445, 0.395), 0.70 * li)
    ru = 1 - np.exp(-rust * 1.5 * brk)
    c = mix(c, (0.182, 0.100, 0.052), 0.74 * ru)
    c = mix(c, (0.105, 0.042, 0.020), 0.6 * ss(0.65, 0.98, ru))
    da = 1 - np.exp(-damp * 1.1)
    # 藻: 湿った筋・上向き面・くぼみに薄い緑の膜
    al = T.u(T.fbm("alg", 420, 0.3))
    near = np.exp(-np.maximum(sd, 0) / 40.0)
    alg = np.clip(ss(0.45, 0.95, al) * brk * (0.18 + 0.45 * near + 0.60 * upface + 0.35 * ss(0, 0.8, cav) + 0.4 * s0) + 0.60 * da * ss(0.2, 0.7, al), 0, 1)
    c = mix(c, (0.072, 0.092, 0.036), 0.76 * alg)
    # 苔: 目地の棚
    mo = T.u(T.fbm("moss", 170, 0.3))
    fuzz = T.band("fuzz", 8.0, 0.8)
    moss = ss(0.10, 0.55, ss(0.62, 0.84, mo) * ss(10, -3, sd + fuzz * 1.8 + T.band("me3", 30) * 4.0))
    h = h + moss * (4.0 + 1.3 * fuzz + 1.4 * T.band("fuzz2", 20))
    mossc = np.array((0.066, 0.086, 0.024), F) * np.clip(1 + 0.34 * fuzz + 0.25 * T.band("mc", 40), 0.4, 2)[..., None]
    c = lerp(c, mossc, moss[..., None])
    # 地衣: 上向き・凸の所に集まる灰白と黄土の薄い殻
    lm = T.u(T.fbm("lic", 330, 0.4))
    lsh = T.fbm("lsh", 46, 0.35, 5)
    lic = ss(1.02, 1.20, 0.42 * lsh + 1.35 * ss(0.62, 1.0, lm) - 0.25 * ss(0, 0.6, cav)) * (1 - mortar) * (1 - moss)
    lkind = ss(0.80, 0.86, T.u(T.fbm("lk", 330, 0.4)))
    lcol = lerp(np.array((0.330, 0.340, 0.275), F), np.array((0.270, 0.205, 0.090), F), lkind[..., None])
    c = mix(c, lcol * (0.82 + 0.36 * gid)[..., None], 0.60 * lic)
    h = h + lic * 0.6

    c = even_cols(T, even_out(T, c, 420, 0.5), 60, 0.7)
    # ================ 粗さ
    ro = 0.86 + 0.06 * (gid - 0.5) + 0.04 * T.fbm("ro", 200, 0.4) - 0.05 * ss(0, 1, -cav)
    wet = np.clip(1.0 * da * brk + 0.45 * s1, 0, 1)
    c = c * (1 - 0.40 * wet)[..., None]
    ro = lerp(ro, 0.30 + 0.12 * T.u(T.band("rw", 30)), wet)
    ro = lerp(ro, 0.95, np.maximum(moss, mortar * 0.6 * (1 - wet)))
    ro = lerp(ro, 0.80, 0.5 * li)
    return dict(bc=c, h=h, rough=ro, dbg=dict(wash=s0, soot=s1, thin=s2, lime=li, rust=ru, damp=da, wet=wet, alg=alg, moss=moss, lic=lic,
                                              upface=upface, pits=np.maximum(pits, crack)))


# ================================================================ StoneRubble
def stone_rubble(T):
    """乱積みの野面石 (幅 60-450mm)。石灰岩・砂岩・硬砂岩・赤砂岩・花崗岩が混ざり、石灰モルタルが縁へかぶる"""
    S, rng = T.S, T.rng("layout")
    sizes = ([(rng.uniform(140, 205), rng.uniform(80, 122)) for _ in range(20)]
             + [(rng.uniform(80, 145), rng.uniform(48, 88)) for _ in range(85)]
             + [(rng.uniform(34, 75), rng.uniform(24, 44)) for _ in range(105)])
    lay = pack(T, sizes, rng)
    wx = T.fbm("wx", 170, 1.0, 12) * 5.0 + T.band("w2", 34) * 1.1
    wy = T.fbm("wy", 170, 1.0, 12) * 5.0 + T.band("w3", 34) * 1.1
    n = len(lay["c"])
    st = Rubble(T, lay, rng.uniform(10, 24, n), rng.uniform(10, 26, n), wx, wy)
    sd, sid = st.sd, st.id
    area = lay["r"][:, 0] * lay["r"][:, 1] * 4
    big = area > 42000
    # 石種: 大石は中庸な色だけにして、並べたときに目立つ石を作らない
    kind = np.where(big, rng.choice(5, n, p=[0.42, 0.33, 0.05, 0.04, 0.16]), rng.choice(5, n, p=[0.33, 0.27, 0.20, 0.09, 0.11]))
    K = [st.per(kind == k) for k in range(5)]
    offx, offy = st.per(rng.uniform(0, S, n)), st.per(rng.uniform(0, S, n))
    own = lambda a: T.warp(a, offx, offy)                      # 石ごとに別の場所のノイズを使う

    # ---- 石の面
    ang = rng.uniform(-0.4, 0.4, n) + (rng.random(n) < 0.3) * np.pi / 2
    U, V = st.local(ang)
    w1, w2 = T.fbm("sw1", 120, 0.9, 8) * 6, T.fbm("sw2", 120, 0.9, 8) * 6
    U, V = U + w1, V + w2
    big_f = T.scars((165, 115), 3, 0.95, sid, (U, V), curv=0.8, tilt=0.6, amp=0.5, ring=2) * 22 - 8
    mid_f = T.scars((62, 46), 4, 1.0, sid, (U + 21, V - 9), curv=0.85, tilt=0.55, amp=0.6, ring=2) * 8.5 - 3
    sml_f = T.scars((23, 18), 5, 1.0, sid, (U - 8, V + 5), curv=0.9, tilt=0.5, amp=0.7) * 2.8 - 1.1
    lam = own(T.fbm("lam", 26, 0.5, 4, ax=9.0, ang=0)) * 0.75   # 層理
    gid = T.cells(3.6, 11, 1.0, want=("id",))
    grit = T.band("grit", 5.0, 0.8)
    rough_k = 0.55 * K[0] + 0.70 * K[1] + 1.15 * K[2] + 0.7 * K[3] + 0.85 * K[4]
    top = (big_f + mid_f) * rough_k + sml_f * (0.45 * K[0] + 0.6 * K[1] + 1.0 * K[2] + 0.6 * K[3] + 0.9 * K[4])
    top += lam * (K[1] + K[3] + 0.25 * K[0]) + (gid - 0.5) * (0.25 * K[0] + 0.5 * (K[1] + K[3]) + 0.2 * K[2] + 0.7 * K[4]) + grit * 0.13
    top += st.per(rng.normal(0, 0.028, n)) * st.lx + st.per(rng.normal(0, 0.045, n)) * st.ly + st.per(rng.uniform(-4, 6, n))
    dome = st.per(rng.uniform(4, 11, n))
    top -= dome * np.exp(-np.maximum(sd, 0) / 22.0)
    spots = []
    for i in range(n):
        for _ in range(rng.integers(1, 5)):
            t = rng.uniform(0, 2 * np.pi)
            a, b = lay["r"][i]
            q = lay["c"][i] + np.array([a * np.cos(t), b * np.sin(t)]) * 1.05
            r = float(np.clip(rng.lognormal(2.7, 0.45), 7, 0.5 * min(a, b)))
            spots.append((q[0], q[1], r, r * rng.uniform(0.16, 0.32)))
    ch = chips(T, top, spots, rng, sml_f * 0.5)
    # 溶食孔 (石灰岩) と気孔
    pf, pid = T.cells(15, 13, 1.0, want=("f1", "id"))
    clus = T.u(T.fbm("pit", 180, 0.5))
    pr = np.maximum(pid - lerp(1.0, 0.55, ss(0.4, 0.95, clus)), 0) * 17 * (0.35 + 0.65 * K[0])
    pits = ss(1.0, 0.3, (pf + grit * 0.8) / np.maximum(pr, 0.4)) * (pr > 0.9)
    top -= pits * np.minimum(pr * 0.55, 3.0)
    # 割れ
    crack = np.zeros_like(top)
    for i in rng.choice(np.flatnonzero(area > 16000), 9, replace=False):
        a, b = lay["r"][i]
        t = rng.uniform(0, 2 * np.pi)
        x, y = lay["c"][i] + np.array([a * np.cos(t), b * np.sin(t)])
        pts = wander(rng, x, y, t + np.pi + rng.normal(0, 0.4), rng.uniform(1.0, 2.0) * b, 7, 0.3)
        d, w = T.polyline(pts, 6.0, np.linspace(rng.uniform(1.6, 2.6), 0.8, len(pts)))
        crack = np.maximum(crack, ss(w, 0, d + grit * 0.35) * (sid == i) * (w > 0))
    top -= crack * 3.0

    # ---- 目地: 粗い骨材入りの石灰モルタル。石の縁へ薄くかぶさる
    hs = top - fillet(sd, 7.0 + 2.0 * T.band("arr", 90)) - np.maximum(-sd, 0) * 2.4
    af, aid, aid2 = T.cells(7.5, 31, 1.0, want=("f1", "id", "id2"))
    peb = ss(1.0, 0.45, af / np.maximum(1.5 + 3.4 * aid2, 0.5)) * (aid > 0.55)
    sand = T.band("sand", 3.4, 0.8) * 0.45 + T.band("sand2", 10, 0.7) * 0.7
    lost = T.u(T.fbm("lost", 360, 0.6, 24))
    m_lost = ss(0.80, 0.88, lost)
    hm = -3.5 + T.fbm("mj", 190, 0.7, 10) * 3.4 + sand + peb * 1.5 - 14 * m_lost
    hm = hm + 0.16 * np.minimum(sd, 0) - 0.42 * np.maximum(sd - 0.5, 0)
    mortar = ss(-0.7, 0.7, hm - hs)
    h = np.maximum(hs, hm)

    hb = T.blur(h, 5)
    gy = T.grad(T.blur(h, 4))[1]
    upface = ss(0.05, 0.55, gy)
    brk = np.clip(0.72 + 0.30 * T.fbm("brk", 34, 0.2), 0.1, 1.4)
    joint = ss(2.0, -1.0, sd)
    wash = T.flow(ss(0.3, 0.9, upface) * np.exp(1.3 * T.fbm("seep", 230, 0.1, 40)) * 0.00045, 520.0, hb, 0.35, 0.5)
    slots = rng.permutation(16)
    drip = [((slots[i] + rng.uniform(0.1, 0.9)) * S / 16, rng.uniform(0, S), rng.uniform(8, 60), rng.uniform(0.03, 0.12)) for i in range(16)]
    soot = T.flow(springs(T, "d1", drip), 420.0, hb, 1.1, 0.04)

    # ================ 色
    cav = np.clip((T.blur(h, 4) - h) / 2.2, -1, 1)
    cav2 = np.clip((T.blur(h, 22) - h) / 8.0, -1, 1)
    sp = T.cells(3.4, 23, 1.0, want=("id",))[..., None]
    mott, cloud = own(T.fbm("mott", 60, 0.5)), own(T.fbm("cloud", 190, 0.6))
    lime_c = np.array((0.325, 0.305, 0.262), F) * (0.90 + 0.20 * sp)
    vein = ss(0.10, 0.02, np.abs(own(T.fbm("qv", 150, 0.9, 6))))          # 方解石の細い脈
    lime_c = mix(lime_c, (0.42, 0.40, 0.36), 0.45 * vein * ss(0.6, 0.8, T.u(cloud)))
    sst = np.array((0.285, 0.224, 0.152), F) * (0.80 + 0.40 * sp) * (1 + 0.16 * lam / 0.75)[..., None]
    sst = mix(sst, (0.235, 0.130, 0.062), 0.40 * ss(0.62, 0.95, T.u(own(T.fbm("fe", 110, 0.5, ax=3.0)))))
    grw = np.array((0.128, 0.128, 0.122), F) * (0.86 + 0.28 * sp)
    red = np.array((0.182, 0.114, 0.085), F) * (0.80 + 0.40 * sp) * (1 + 0.18 * lam / 0.75)[..., None]
    gra = minerals(T, 21, 4.2, [(0.42, (0.330, 0.308, 0.275)), (0.33, (0.222, 0.215, 0.205)), (0.14, (0.070, 0.069, 0.068)), (0.11, (0.300, 0.225, 0.175))])
    c = lime_c * K[0][..., None] + sst * K[1][..., None] + grw * K[2][..., None] + red * K[3][..., None] + gra * K[4][..., None]
    tone = np.where(big, rng.uniform(0.88, 1.10, n), rng.uniform(0.74, 1.20, n))
    warm = np.clip(rng.normal(0, 0.8, n), -1.4, 1.4)
    tint = np.stack([tone * (1 + 0.05 * warm), tone * (1 + 0.004 * warm), tone * (1 - 0.06 * warm)], -1)
    c = c * tint[sid].astype(F) * (1 + 0.10 * mott + 0.08 * cloud)[..., None]
    # 風化皮膜・面の明暗・欠けの新しい地肌
    film = T.u(own(T.fbm("film", 160, 0.4))) * (1 - 0.8 * ch)
    c = mix(c, (0.150, 0.142, 0.120), 0.42 * ss(0.4, 0.95, film))
    c *= (1 - 0.18 * ss(0.0, 0.7, cav2) + 0.14 * ss(0.0, 0.8, -cav2))[..., None]
    c = mix(c, c * 1.18 + 0.012, 0.7 * ch)
    c = mix(c, (0.066, 0.064, 0.050), 0.45 * upface * brk * (1 - 0.6 * ch))
    c = mix(c, (0.062, 0.057, 0.046), 0.58 * ss(0.08, 0.95, cav))
    c = mix(c, (0.045, 0.041, 0.034), np.clip(0.65 * pits + 0.7 * crack, 0, 1))
    mc = np.array((0.330, 0.300, 0.240), F) * (0.80 + 0.40 * T.cells(3.0, 32, 1.0, want=("id",))[..., None])
    pc = np.array([(0.30, 0.28, 0.25), (0.17, 0.165, 0.155), (0.26, 0.175, 0.105), (0.40, 0.385, 0.35)], F)[np.minimum((aid2 * 4).astype(int), 3)]
    mc = lerp(mc, pc, (0.75 * peb)[..., None])
    mc = mix(mc, (0.085, 0.078, 0.062), 0.80 * m_lost + 0.45 * (1 - m_lost) * T.u(T.fbm("mdirt", 170, 0.5)))
    mc = mix(mc, (0.07, 0.065, 0.052), 0.55 * ss(0.05, 0.9, cav))
    c = lerp(c, mc, mortar[..., None])

    # ---- 垂れ・藻・苔・地衣
    s0 = ss(0.05, 0.95, 1 - np.exp(-wash))
    s1 = 1 - np.exp(-soot * brk)
    c = mix(c, (0.058, 0.054, 0.043), 0.60 * s0 * np.clip(brk, 0, 1))
    c = mix(c, (0.045, 0.043, 0.036), 0.62 * s1)
    al = T.u(T.fbm("alg", 330, 0.3))
    near = np.exp(-np.abs(sd) / 14.0)
    alg = np.clip(ss(0.45, 0.95, al) * brk * (0.14 + 0.40 * near + 0.55 * upface + 0.35 * ss(0, 0.8, cav) + 0.35 * s0), 0, 1)
    c = mix(c, (0.076, 0.092, 0.038), 0.62 * alg)
    fuzz = T.band("fuzz", 6.0, 0.8)
    mo = T.u(T.fbm("moss", 210, 0.35))
    moss = ss(0.10, 0.55, ss(0.66, 0.86, mo) * ss(12, -2, sd + fuzz * 1.8 + T.band("me3", 26) * 4.0) * ss(-0.35, 0.10, gy))
    h = h + moss * (4.5 + 1.3 * fuzz + 1.5 * T.band("fuzz2", 17))
    mossc = np.array((0.066, 0.086, 0.024), F) * np.clip(1 + 0.34 * fuzz + 0.25 * T.band("mc", 34), 0.4, 2)[..., None]
    c = lerp(c, mossc, moss[..., None])
    lm = T.u(T.fbm("lic", 260, 0.4))
    lic = ss(1.02, 1.20, 0.42 * T.fbm("lsh", 34, 0.35, 4) + 1.35 * ss(0.62, 1.0, lm) - 0.25 * ss(0, 0.6, cav)) * (1 - mortar) * (1 - moss)
    lkind = ss(0.80, 0.86, T.u(T.fbm("lk", 260, 0.4)))
    lcol = lerp(np.array((0.330, 0.340, 0.275), F), np.array((0.270, 0.205, 0.090), F), lkind[..., None])
    c = mix(c, lcol * (0.82 + 0.36 * gid)[..., None], 0.60 * lic)
    h = h + lic * 0.5
    c = even_cols(T, even_out(T, c, 260, 0.45), 50, 0.5)

    # ================ 粗さ
    ro = 0.84 + 0.05 * (gid - 0.5) - 0.12 * K[2] - 0.05 * K[0] + 0.05 * T.fbm("ro", 150, 0.4)
    ro = lerp(ro, 0.93, mortar * 0.8)
    wet = np.clip(0.55 * s1 + 0.35 * m_lost * joint, 0, 1)
    c = c * (1 - 0.30 * wet)[..., None]
    ro = lerp(ro, 0.42, wet)
    ro = lerp(ro, 0.95, np.maximum(moss, 0.6 * lic))
    return dict(bc=c, h=h, rough=ro, dbg=dict(wash=s0, soot=s1, alg=alg, moss=moss, lic=lic, upface=upface, pits=np.maximum(pits, crack), mortar=mortar))


# ================================================================ 共通: 苔・石ごとの色むら
def put_moss(T, h, c, m, thick=4.0, fz=6.0, col=(0.060, 0.076, 0.026)):
    """苔を房状の高さと色で乗せる。m = 被覆 0..1"""
    fuzz = T.band("fuzz", fz, 0.8)
    h = h + m * thick * (1.0 + 0.30 * fuzz + 0.35 * T.band("fuzz2", fz * 2.7))
    mc = np.array(col, F) * np.clip(1 + 0.34 * fuzz + 0.25 * T.band("mc", fz * 6), 0.4, 2)[..., None]
    return h, lerp(c, mc, m[..., None])


def tints(rng, n, lo, hi, warm=0.05):
    """石ごとの明るさと色味の倍率 (n,3)"""
    t = rng.uniform(lo, hi, n)
    w = np.clip(rng.normal(0, 0.8, n), -1.4, 1.4)
    return np.stack([t * (1 + warm * w), t * (1 + 0.1 * warm * w), t * (1 - 1.15 * warm * w)], -1)


def pebbles(T, pitch, seed, dens=0.45):
    """目地や下地に混じる小砂利。返り値 = 丸い高さ 0..1, 乱数"""
    f, a, b = T.cells(pitch, seed, 1.0, want=("f1", "id", "id2"))
    q = np.clip(1.0 - (f / (pitch * (0.20 + 0.34 * b))) ** 2, 0, 1)
    return np.sqrt(q) * (a > 1 - dens), b


# ================================================================ StoneTrim
def stone_trim(T):
    """隅石・窓枠・笠石に使う細目仕上げの砂岩。高さ 85-170mm の帯ごとに平タガネの縦溝を通す(シャリーレン仕上げ)。
    部材側が目地を持つので、この面には目地を入れない"""
    S, rng = T.S, T.rng("layout")
    rows = 16
    H = S / rows
    wob = T.fbm("wob", 420, 1.0, 40) * 1.6 + T.band("wob2", 24, 0.7) * 0.7
    yb = np.concatenate([[0], np.cumsum(rng.uniform(0.70, 1.35, rows))])
    y = (T.Y + wob).astype(np.float64)
    q = np.interp(y % S, yb / yb[-1] * S, np.arange(rows + 1.0)) + np.floor(y / S) * rows     # 帯の高さは 85-170mm で不揃い
    r = np.floor(q).astype(int) % rows
    yc = ((q - np.floor(q) - 0.5) * H).astype(F)
    off, sh = rng.uniform(0, S, rows), np.tan(rng.normal(0.02, 0.022, rows))
    wx = (off[r] + sh[r] * yc).astype(F) + T.fbm("tw", 260, 1.2, 30) * 1.3
    wear = T.u(T.fbm("wear", 380, 0.6))
    gr = T.scars((12.2, H), 3, 0.32, wx=wx, wy=(q * H - T.Y).astype(F), curv=1.0, tilt=0.12, amp=0.15)
    gid = T.cells(2.6, 11, 1.0, want=("id",))
    grit = T.band("grit", 3.4, 0.8)
    top = T.blur(gr, 0.9) * 2.5 * lerp(1.0, 0.10, ss(0.18, 0.72, wear)) * st_band(rng, r, rows, 0.55, 1.15)     # 深いと遠目に木目に見える
    top += st_band(rng, r, rows, -0.35, 0.35) + T.fbm("und", 340, 1.0, 30) * 1.3 + (gid - 0.5) * 0.22 + grit * 0.10
    # 風化で砂粒が抜けた凹み・打ち傷
    clus = T.u(T.fbm("pit", 210, 0.5) + 0.5 * T.band("pit2", 50))
    alv = ss(0.86, 1.0, clus) * ss(0.45, 0.95, T.u(T.band("alv", 26, 0.6)))
    top -= alv * 2.0
    pf, pid = T.cells(17, 13, 1.0, want=("f1", "id"))
    pr = np.maximum(pid - 0.84, 0) / 0.16 * 4.4
    pits = ss(1.0, 0.3, (pf + grit * 0.6) / np.maximum(pr, 0.4)) * (pr > 0.8)
    top -= pits * np.minimum(pr * 0.5, 2.0)
    fine = T.scars(15, 9, 1.0, curv=0.8, tilt=0.6, amp=0.6, ring=2) * 1.0 - 0.4
    spots = []
    for _ in range(46):
        rad = float(np.clip(rng.lognormal(2.2, 0.5), 5, 26))
        spots.append((rng.uniform(0, S), rng.uniform(0, S), rad, rad * rng.uniform(0.08, 0.17)))
    ch = chips(T, top, spots, rng, fine)
    crack = np.zeros_like(top)
    for _ in range(3):
        pts = wander(rng, rng.uniform(0, S), rng.uniform(0, S), rng.uniform(0, 2 * np.pi), rng.uniform(180, 420), 7)
        d, w = T.polyline(pts, 5.0, np.linspace(1.7, 0.7, len(pts)))
        crack = np.maximum(crack, ss(w, 0, d + grit * 0.25) * (w > 0))
    top -= crack * 1.8
    h = top

    hb = T.blur(h, 5)
    brk = np.clip(0.72 + 0.30 * T.fbm("brk", 32, 0.2), 0.1, 1.4)
    slots = rng.permutation(26)
    sp = [((slots[i] + rng.uniform(0.1, 0.9)) * S / 26, rng.uniform(0, S), rng.uniform(10, 80), rng.uniform(0.02, 0.09)) for i in range(26)]
    soot = 1 - np.exp(-T.flow(springs(T, "d1", sp, 12, 20), 420.0, hb, 0.9, 0.06) * brk)
    wash = 1 - np.exp(-T.flow(np.exp(1.3 * T.fbm("seep", 210, 0.1, 30)) * 0.0011, 420.0, hb, 0.5, 0.4))
    cav = np.clip((T.blur(h, 3.5) - h) / 0.9, -1, 1)
    cav2 = np.clip((T.blur(h, 20) - h) / 3.0, -1, 1)
    # 色: 黄灰の砂岩。水平に近い層理の縞と鉄分の滲み
    c = minerals(T, 21, 2.6, [(0.5, (0.378, 0.342, 0.276)), (0.33, (0.310, 0.280, 0.226)), (0.10, (0.180, 0.162, 0.134)), (0.07, (0.43, 0.40, 0.34))])
    lay = T.fbm("lay", 150, 0.6, 4, ax=5.0, ang=2.0)
    c = c * (1 + 0.075 * lay + 0.045 * T.fbm("mott", 120, 0.5))[..., None]
    c = mix(c, (0.285, 0.185, 0.095), 0.30 * ss(0.70, 0.98, T.u(T.fbm("fe", 260, 0.5, 6, ax=4.0, ang=4.0))))
    film = T.u(T.fbm("film", 260, 0.45)) * (1 - 0.85 * ch)
    c = mix(c, (0.195, 0.182, 0.152), 0.30 * ss(0.45, 1.0, film))
    c = mix(c, c * 1.16 + 0.012, 0.8 * np.maximum(ch, 0.5 * alv))
    c = mix(c, (0.075, 0.069, 0.054), 0.42 * ss(0.05, 0.95, cav) * (0.45 + 0.55 * film))
    c *= (1 - 0.12 * ss(0, 0.8, cav2) + 0.10 * ss(0, 0.8, -cav2))[..., None]
    c = mix(c, (0.045, 0.041, 0.034), np.clip(0.55 * pits + 0.75 * crack, 0, 1))
    c = mix(c, (0.060, 0.056, 0.045), 0.30 * ss(0.15, 0.9, wash) * np.clip(brk, 0, 1))
    c = mix(c, (0.046, 0.044, 0.037), 0.55 * soot)
    al = T.u(T.fbm("alg", 320, 0.35))
    alg = np.clip(ss(0.55, 0.98, al) * brk * (0.35 + 0.5 * ss(0, 0.8, cav) + 0.4 * wash), 0, 1)
    c = mix(c, (0.082, 0.096, 0.044), 0.50 * alg)
    lic = ss(1.02, 1.22, 0.42 * T.fbm("lsh", 30, 0.35, 4) + 1.35 * ss(0.66, 1.0, T.u(T.fbm("lic", 240, 0.4))))
    lk = ss(0.80, 0.86, T.u(T.fbm("lk", 240, 0.4)))
    c = mix(c, lerp(np.array((0.335, 0.340, 0.285), F), np.array((0.270, 0.205, 0.090), F), lk[..., None]) * (0.82 + 0.36 * gid)[..., None], 0.55 * lic)
    h = h + lic * 0.35
    c = even_cols(T, even_out(T, c, 240, 0.5), 50, 0.6)
    ro = 0.83 + 0.05 * (gid - 0.5) + 0.05 * T.fbm("ro", 150, 0.4) - 0.09 * wear * ss(0.1, 0.8, -cav) + 0.05 * lic
    ro = lerp(ro, 0.52, 0.6 * soot)
    return dict(bc=c, h=h, rough=ro, ao_r=((5, 0.6), (18, 0.6), (60, 0.4)), dbg=dict(soot=soot, wash=wash, alg=alg, lic=lic, film=film, alv=alv, chips=ch, crack=crack))


def st_band(rng, r, rows, a, b):
    return rng.uniform(a, b, rows)[r].astype(F)


# ================================================================ Cobble
def cobble(T):
    """花崗岩の小舗石 (90-140mm)。幅 1m の弓形敷き。頂は踏まれて丸く光り、目地は砂と苔"""
    S, rng = T.S, T.rng("layout")
    rows, k, W, f = 18, 17, S / 2, 150.0
    m = 4000
    xs = np.arange(m) * S / m
    R = ((W / 2) ** 2 + f * f) / (2 * f)
    a = ndi.gaussian_filter1d(np.sqrt(R * R - ((xs % W) - W / 2) ** 2) - (R - f), 42 * m / S, mode="wrap")
    ga = (np.roll(a, -1) - np.roll(a, 1)) * m / (2 * S)
    arc = lambda x: (np.interp(x % S, xs, a, period=S), np.interp(x % S, xs, ga, period=S))

    def corner(x, yc, t):
        y, g = arc(x)
        L = 1 + g * g                                            # 段は弧の法線方向に積む。裾では石が小さくなる
        return np.array([x + g * t / L, yc - y + t / L])

    yb = (np.arange(rows) + rng.uniform(-0.05, 0.05, rows)) * S / rows
    polys, half, ang = [], [], []
    for r in range(rows):
        y0, y1 = yb[r], yb[(r + 1) % rows] + (S if r == rows - 1 else 0)
        x = (np.arange(k) + 0.5 * (r % 2) + rng.uniform(-0.10, 0.10) + rng.uniform(-0.14, 0.14, k)) * S / k
        for j in range(k):
            x0, x1 = x[j], x[j + 1] if j < k - 1 else x[0] + S
            g = rng.uniform(4.0, 7.5, 4)
            yc, t0, t1 = (y0 + y1) / 2, -(y1 - y0) / 2 + g[0], (y1 - y0) / 2 - g[1]
            P = np.array([corner(x0 + g[2], yc, t0), corner(x1 - g[3], yc, t0), corner(x1 - g[3], yc, t1), corner(x0 + g[2], yc, t1)])
            polys.append(P + rng.uniform(-4.5, 4.5, (4, 2)))
            half.append(((x1 - x0) / 2, (y1 - y0) / 2))
            ang.append(np.arctan(-arc((x0 + x1) / 2)[1]))
    n = len(polys)
    half, ang = np.array(half), np.array(ang)
    wx = T.fbm("wx", 90, 1.0, 8) * 2.4 + T.band("wx2", 22) * 0.7
    wy = T.fbm("wy", 90, 1.0, 8) * 2.4 + T.band("wy2", 22) * 0.7
    st = Stones(T, polys, rng.uniform(13, 30, n), wx, wy, reach=26)
    sd, sid = st.sd, st.id
    U, V = st.local(ang)
    u, v = U / st.per(half[:, 0]), V / st.per(half[:, 1])
    kind = rng.choice(5, n, p=[0.36, 0.29, 0.16, 0.13, 0.06])     # 淡灰, 中灰, 青灰, 桃褐, 玄武岩
    basalt = st.per(kind == 4)

    # ---- 石の頭
    gid = T.cells(3.2, 11, 1.0, want=("id",))
    grit = T.band("grit", 4.2, 0.8)
    rough_s = st.per(rng.uniform(0.45, 1.25, n))
    top = st.per(rng.uniform(4.5, 9.5, n)) * (1 - 0.62 * (np.abs(u) ** 2.3 + np.abs(v) ** 2.3))
    fac = T.scars((52, 44), 3, 1.0, sid, (U, V), curv=0.7, tilt=0.6, amp=0.5, ring=2) * 7.0 - 2.2
    fac += T.scars((18, 15), 4, 1.0, sid, (U + 5, V - 3), curv=0.9, tilt=0.5, amp=0.7) * 2.0 - 0.8
    crown = ss(1.05, 0.25, np.sqrt(u * u + v * v))               # 踏まれて磨かれる所
    top += fac * rough_s * lerp(1.0, 0.45, crown)
    top += (gid - 0.5) * 0.34 * lerp(1.0, 0.6, crown) + grit * 0.12
    top += st.per(rng.normal(0, 0.030, n)) * U + st.per(rng.normal(0, 0.035, n)) * V + st.per(rng.uniform(-3.0, 3.0, n))
    top += T.fbm("und", 420, 1.0, 120) * 2.0
    spots = []
    for i, P in enumerate(polys):
        for _ in range(rng.integers(0, 4)):
            e = rng.integers(0, 4)
            q = lerp(P[e], P[(e + 1) % 4], rng.beta(0.6, 0.6))
            rad = float(np.clip(rng.lognormal(2.35, 0.4), 6, 24))
            spots.append((q[0], q[1], rad, rad * rng.uniform(0.15, 0.30)))
    ch = chips(T, top, spots, rng, fac * 0.15)
    pf, pid = T.cells(11, 13, 1.0, want=("f1", "id"))
    pr = np.maximum(pid - 0.70, 0) / 0.30 * 3.4
    pits = ss(1.0, 0.3, (pf + grit * 0.5) / np.maximum(pr, 0.4)) * (pr > 0.8)
    top -= pits * np.minimum(pr * 0.45, 1.4)
    hs = top - fillet(sd, 12.0 + 2.5 * T.band("arr", 60)) - np.maximum(-sd, 0) * 1.8

    # ---- 目地の砂と小砂利
    pb, pbid = pebbles(T, 6.5, 31, 0.40)
    sand = T.band("sand", 3.2, 0.8) * 0.32 + T.band("sand2", 11, 0.7) * 0.6
    low = T.fbm("fill", 300, 0.7, 12)
    hm = -9.5 + low * 2.6 + sand + pb * 1.8 + 0.20 * np.minimum(sd, 0) - 0.5 * np.maximum(sd - 1.0, 0)
    joint = ss(-0.6, 0.6, hm - hs)
    h = np.maximum(hs, hm)

    # ================ 色
    pal = np.array([(0.300, 0.288, 0.265), (0.210, 0.205, 0.194), (0.158, 0.168, 0.176), (0.265, 0.205, 0.160), (0.104, 0.105, 0.108)], F)
    gran = minerals(T, 21, 3.6, [(0.45, (1.18, 1.16, 1.12)), (0.33, (0.86, 0.87, 0.88)), (0.14, (0.36, 0.36, 0.37)), (0.08, (1.45, 1.40, 1.32))])
    gran = lerp(gran, np.ones_like(gran), (0.30 + 0.45 * basalt)[..., None])
    c = pal[kind][sid] * gran * tints(rng, n, 0.80, 1.18, 0.05)[sid].astype(F)
    c *= (1 + 0.09 * T.fbm("mott", 60, 0.5))[..., None]
    cav = np.clip((T.blur(h, 4) - h) / 1.6, -1, 1)
    film = T.u(T.fbm("film", 170, 0.45))
    c = mix(c, (0.150, 0.135, 0.108), 0.38 * ss(0.35, 0.95, film) * lerp(1.0, 0.5, crown))
    c = mix(c, c * 1.15 + 0.01, 0.7 * ch)
    c = mix(c, (0.072, 0.065, 0.050), 0.62 * ss(14, 1.0, sd) * (0.6 + 0.4 * film))    # 縁に溜まる泥
    c = mix(c, (0.068, 0.062, 0.050), 0.50 * ss(0.08, 0.95, cav))
    c = mix(c, (0.045, 0.042, 0.036), 0.5 * pits)
    mc = np.array((0.200, 0.168, 0.118), F) * (0.72 + 0.56 * T.cells(2.4, 32, 1.0, want=("id",))[..., None])
    pc = np.array([(0.26, 0.25, 0.23), (0.15, 0.148, 0.14), (0.24, 0.17, 0.11), (0.33, 0.315, 0.285)], F)[np.minimum((pbid * 4).astype(int), 3)]
    mc = lerp(mc, pc, (0.8 * ss(0.1, 0.5, pb))[..., None])
    mc = mix(mc, (0.070, 0.060, 0.043), 0.30 + 0.45 * T.u(T.fbm("mdirt", 130, 0.5)))
    c = lerp(c, mc, joint[..., None])
    # 苔は目地に沿って生え、石の肩へ薄く這い上がる
    mo = T.u(T.fbm("moss", 230, 0.45))
    lim = lerp(-9.0, 7.0, ss(0.40, 0.92, mo)) + T.band("me3", 24) * 2.2 + T.band("me4", 7, 0.8) * 1.3
    moss = ss(1.5, -1.5, sd - lim) * ss(0.36, 0.52, mo)
    h, c = put_moss(T, h, c, moss, 3.6, 5.0)
    alg = np.clip(ss(0.40, 0.95, mo) * ss(20, 0, sd) * 0.8, 0, 1) * (1 - moss)
    c = mix(c, (0.080, 0.092, 0.040), 0.55 * alg)
    c = even_out(T, c, 220, 0.45)
    # ================ 粗さ: 頂は磨かれて鈍く光り、目地はざらつく
    pol = crown * st.per(rng.uniform(0.35, 1.0, n)) * (1 - joint)
    ro = 0.80 + 0.06 * (gid - 0.5) + 0.05 * T.fbm("ro", 110, 0.4) - 0.30 * pol + 0.05 * ss(0, 1, cav) - 0.06 * basalt
    ro = lerp(ro, 0.93, joint)
    wet = ss(0.70, 0.95, T.u(T.fbm("wet", 260, 0.5))) * ss(12, -2, sd) * (1 - moss)
    c = c * (1 - 0.35 * wet)[..., None]
    ro = lerp(ro, 0.40, 0.8 * wet)
    ro = lerp(ro, 0.95, moss)
    return dict(bc=c, h=h, rough=ro, ao_r=((6, 0.5), (22, 0.8), (60, 0.6)),
                dbg=dict(joint=joint, moss=moss, alg=alg, wet=wet, crown=crown, chips=ch, pits=pits, film=film))


# ================================================================ Flagstone
def slabs(rng, g, table, tries=500):
    """g×g の輪状格子を長方形で埋める。四つ辻と長い通し目地と小片が少ない割付けを選ぶ"""
    best = None
    sz = [t[0] for t in table]
    pr = np.array([t[1] for t in table], float)
    pr /= pr.sum()
    for _ in range(tries):
        occ = -np.ones((g, g), int)
        R, bad = [], 0.0
        while (occ < 0).any():
            fr = np.argwhere(occ < 0)
            y, x = fr[0] if len(R) else rng.integers(0, g, 2)
            for t in rng.choice(len(sz), 14, p=pr):
                w, h = sz[t]
                ix = np.ix_((y + np.arange(h)) % g, (x + np.arange(w)) % g)
                if (occ[ix] < 0).all():
                    break
            else:
                w = 1
                while w < 4 and occ[y, (x + w) % g] < 0:
                    w += 1
                h = 1
                while h < 4 and (occ[(y + h) % g, (x + np.arange(w)) % g] < 0).all():
                    h += 1
                ix = np.ix_((y + np.arange(h)) % g, (x + np.arange(w)) % g)
                bad += 6.0 * (w * h == 1) + 3.0 * (min(w, h) == 1) + 2.0 * (max(w, h) / min(w, h) > 2.4)
            occ[ix] = len(R)
            R.append((x, y, w, h))
        vj, hj = occ != np.roll(occ, 1, 1), occ != np.roll(occ, 1, 0)
        bad += 5.0 * (vj & np.roll(vj, 1, 0) & hj & np.roll(hj, 1, 1)).sum()
        for a in (vj, hj.T):
            for col in a.T:
                if col.all():
                    bad += 25
                    continue
                q = np.flatnonzero(~np.concatenate([col, col]))
                bad += 1.2 * max(np.diff(q).max() - 1 - 8, 0)
        if best is None or bad < best[0]:
            best = (bad, R)
        if bad == 0:
            break
    return best[1]


def flagstone(T):
    """割り肌の砂岩板石 (0.3-0.9m) の乱尺敷き。踏まれて中央がすり減り、目地は砂と苔、数枚は割れている"""
    S, rng = T.S, T.rng("layout")
    g = 20
    u0 = S / g
    lay = slabs(rng, g, [((3, 3), 2), ((4, 3), 5), ((3, 4), 4), ((4, 4), 4), ((5, 3), 4), ((5, 4), 5), ((4, 5), 3), ((6, 4), 2), ((3, 2), 2), ((2, 3), 2)])
    polys, half = [], []
    for x, y, w, h in lay:
        gg = rng.uniform(3.5, 8.0, 4)
        polys.append(quad(x * u0 + gg[0], y * u0 + gg[1], (x + w) * u0 - gg[2], (y + h) * u0 - gg[3], rng, 5.0))
        half.append((w * u0 / 2, h * u0 / 2))
    n = len(polys)
    half = np.array(half)
    wx = T.fbm("wx", 200, 1.0, 10) * 3.6 + T.band("wx2", 30) * 1.1
    wy = T.fbm("wy", 200, 1.0, 10) * 3.6 + T.band("wy2", 30) * 1.1
    st = Stones(T, polys, rng.uniform(8, 26, n), wx, wy, reach=26)
    sd, sid = st.sd, st.id
    offx, offy = st.per(rng.uniform(0, S, n)), st.per(rng.uniform(0, S, n))
    own = lambda q: T.warp(q, offx, offy)
    ox, oy = np.abs(st.lx) / st.per(half[:, 0]), np.abs(st.ly) / st.per(half[:, 1])
    walk = ss(1.0, 0.25, np.maximum(ox, oy)) * st.per(rng.uniform(0.45, 1.0, n))      # 踏まれる中央

    # ---- 割り肌: 層が剥がれた段 (等高線状の薄い崖) を重ねる
    def steps(key, wl, lv, crisp):
        f = own(T.fbm(key, wl, 0.75, 6)) * lv
        k = np.floor(f)
        t = f - k
        gm = np.maximum(np.hypot(*T.grad(f)) * T.px, 1e-5)
        return k + ss(0.5 - crisp * gm, 0.5 + crisp * gm, t)      # 崖の幅を画素数で決め、解像度に依らず鋭く
    riv = st.per(rng.uniform(0.35, 0.90, n))
    top = steps("cl1", 460, 1.5, 1.6) * 3.6 * riv + steps("cl2", 190, 1.3, 1.6) * 1.4 * riv
    top = lerp(top, T.blur(top, 9), 0.45 * walk)
    gid = T.cells(3.4, 11, 1.0, want=("id",))
    grit = T.band("grit", 5.0, 0.8)
    rip = own(T.fbm("rip", 60, 0.7, 6, ax=2.4, ang=18))
    top += rip * 0.38 * riv + T.fbm("bump", 38, 0.6, 6) * 0.26 * lerp(1.0, 0.4, walk) + (gid - 0.5) * 0.26 + grit * 0.12
    top -= walk * 2.6
    top += st.per(rng.normal(0, 0.006, n)) * st.lx + st.per(rng.normal(0, 0.006, n)) * st.ly + st.per(rng.uniform(-2.4, 2.4, n))
    spots = []
    for i, P in enumerate(polys):
        c = P.mean(0)
        for _ in range(rng.integers(3, 8)):
            e = rng.integers(0, 4)
            q = lerp(P[e], P[(e + 1) % 4], rng.choice([rng.uniform(0, 1), rng.beta(0.4, 0.4)]))
            rad = float(np.clip(rng.lognormal(2.8, 0.5), 8, 60))
            q = q + (q - c) / np.linalg.norm(q - c) * rad * rng.uniform(0.0, 0.4)
            spots.append((q[0], q[1], rad, rad * rng.uniform(0.12, 0.24)))
    fine = T.scars(24, 9, 1.0, curv=0.8, tilt=0.6, amp=0.6, ring=2) * 1.8 - 0.7
    ch = chips(T, top, spots, rng, fine)
    pf, pid = T.cells(16, 13, 1.0, want=("f1", "id"))
    pr = np.maximum(pid - 0.86, 0) / 0.14 * 5.0
    pits = ss(1.0, 0.3, (pf + grit * 0.8) / np.maximum(pr, 0.4)) * (pr > 0.9)
    top -= pits * np.minimum(pr * 0.4, 1.8)
    # 割れた板: 端から端まで通る割れ目と、両側の食い違い
    crack = np.zeros_like(top)
    area = half[:, 0] * half[:, 1]
    for i in rng.choice(np.flatnonzero(area > np.median(area)), 6, replace=False):
        t = rng.uniform(0, 2 * np.pi)
        d0 = half[i].max() * 1.45
        c = polys[i].mean(0) + rng.uniform(-0.25, 0.25, 2) * half[i]
        pts = wander(rng, c[0] - d0 * np.cos(t), c[1] - d0 * np.sin(t), t, 2.1 * d0, 13, 0.24, 0.25)
        d, w = T.polyline(pts, 9.0, rng.uniform(2.4, 5.4, len(pts)))
        ix, X, Y = T.window(*st.center[i], half[i][0] + 25, half[i][1] + 25)
        lab, q = ndi.label((sid[ix] == i) & (d[ix] > 1.6 * T.px))
        for j in range(1, q + 1):                                 # 割れた片ごとに沈みと傾きを変える
            if (lab == j).sum() * T.px ** 2 > 4000:
                top[ix] += (lab == j) * (rng.normal(0, 1.4) + rng.normal(0, 0.007) * X + rng.normal(0, 0.007) * Y).astype(F)
        crack = np.maximum(crack, ss(w * 1.3, 0, d + grit * 0.5) * (sid == i) * (w > 0))
    top -= crack * 5.0
    hs = top - fillet(sd, 6.5 + 2.0 * T.band("arr", 100)) - np.maximum(-sd, 0) * 2.2

    pb, pbid = pebbles(T, 8.0, 31, 0.40)
    sand = T.band("sand", 4.4, 0.8) * 0.35 + T.band("sand2", 14, 0.7) * 0.7
    low = T.fbm("fill", 420, 0.7, 16)
    hm = -7.5 + low * 2.4 + sand + pb * 2.0 + 0.15 * np.minimum(sd, 0) - 0.5 * np.maximum(sd - 1.0, 0)
    joint = ss(-0.6, 0.6, hm - hs)
    h = np.maximum(hs, hm)

    # ================ 色
    # 灰黄, 灰褐, 青灰, 赤褐。大きな板は中庸な色だけにして繰り返しを目立たせない
    kind = np.where(area > 0.080e6, rng.choice(4, n, p=[0.62, 0.38, 0, 0]), rng.choice(4, n, p=[0.34, 0.26, 0.25, 0.15]))
    pal = np.array([(0.270, 0.243, 0.190), (0.215, 0.185, 0.143), (0.186, 0.188, 0.180), (0.222, 0.160, 0.118)], F)
    sp = T.cells(3.0, 23, 1.0, want=("id",))[..., None]
    c = pal[kind][sid] * (0.82 + 0.36 * sp) * tints(rng, n, 0.84, 1.14, 0.045)[sid].astype(F)
    c *= (1 + 0.09 * own(T.fbm("cloud", 260, 0.6)) + 0.08 * T.fbm("mott", 80, 0.5) + 0.05 * rip)[..., None]
    c = mix(c, (0.250, 0.150, 0.072), 0.34 * ss(0.70, 0.97, T.u(own(T.fbm("fe", 210, 0.55, 5, ax=1.8, ang=25)))))
    cav = np.clip((T.blur(h, 5) - h) / 1.7, -1, 1)
    film = T.u(T.fbm("film", 260, 0.45))
    c = mix(c, (0.125, 0.116, 0.094), 0.46 * ss(0.35, 0.95, film) * lerp(1.0, 0.45, walk))
    c = mix(c, c * 1.14 + 0.012, 0.35 * walk)
    c = mix(c, c * 1.18 + 0.012, 0.7 * ch)
    c = mix(c, (0.074, 0.067, 0.052), 0.58 * ss(26, 2.0, sd) * (0.45 + 0.55 * film))
    c = mix(c, (0.066, 0.060, 0.048), 0.58 * ss(0.06, 0.9, cav))
    c = mix(c, (0.045, 0.041, 0.034), np.clip(0.55 * pits + 0.8 * crack, 0, 1))
    mc = np.array((0.190, 0.160, 0.115), F) * (0.74 + 0.52 * T.cells(3.0, 32, 1.0, want=("id",))[..., None])
    pc = np.array([(0.26, 0.25, 0.23), (0.15, 0.148, 0.14), (0.24, 0.17, 0.11), (0.33, 0.315, 0.285)], F)[np.minimum((pbid * 4).astype(int), 3)]
    mc = lerp(mc, pc, (0.8 * ss(0.1, 0.5, pb))[..., None])
    mc = mix(mc, (0.068, 0.058, 0.042), 0.30 + 0.45 * T.u(T.fbm("mdirt", 160, 0.5)))
    c = lerp(c, mc, joint[..., None])
    mo = T.u(T.fbm("moss", 340, 0.45))
    near = np.minimum(sd, 22 * (1 - crack) + 2)
    lim = lerp(-9.0, 10.0, ss(0.42, 0.95, mo)) + T.band("me3", 30) * 3.0 + T.band("me4", 9, 0.8) * 1.6
    moss = ss(2.0, -2.0, near - lim) * ss(0.38, 0.54, mo)
    h, c = put_moss(T, h, c, moss, 4.0, 6.0)
    alg = np.clip(ss(0.45, 0.98, mo) * (0.25 + 0.75 * ss(60, 0, sd)) * np.clip(0.7 + 0.3 * T.fbm("brk", 40, 0.2), 0, 1.3), 0, 1) * (1 - moss)
    c = mix(c, (0.080, 0.094, 0.042), 0.50 * alg)
    lic = ss(1.02, 1.20, 0.42 * T.fbm("lsh", 34, 0.35, 5) + 1.35 * ss(0.70, 1.0, T.u(T.fbm("lic", 300, 0.4)))) * (1 - joint) * (1 - moss) * (1 - 0.7 * walk)
    c = mix(c, np.array((0.330, 0.335, 0.275), F) * (0.82 + 0.36 * gid)[..., None], 0.55 * lic)
    # 低い所に残る湿り
    lowz = np.clip((T.blur(h, 90) - T.blur(h, 4)) / 3.0, -1, 1)
    wet = ss(0.72, 1.0, 0.70 * T.u(T.fbm("wet", 380, 0.5)) + 0.42 * lowz + 0.25 * ss(8, -2, sd)) * (1 - moss)
    c = even_out(T, c, 320, 0.45) * (1 - 0.42 * wet)[..., None]
    ro = 0.80 + 0.06 * (gid - 0.5) + 0.05 * T.fbm("ro", 150, 0.4) - 0.20 * walk * ss(0.3, -0.5, cav) + 0.06 * lic
    ro = lerp(ro, 0.93, joint)
    ro = lerp(ro, 0.26 + 0.10 * T.u(T.band("rw", 30)), 0.9 * wet)
    ro = lerp(ro, 0.95, moss)
    return dict(bc=c, h=h, rough=ro, ao_r=((6, 0.5), (24, 0.8), (70, 0.5)),
                dbg=dict(joint=joint, moss=moss, alg=alg, wet=wet, walk=walk, crack=crack, chips=ch, lic=lic))


# ================================================================ BrickOld
def brick_layer(T, rows, units, soot=1.0):
    """手抜き成形の古煉瓦をフランドル積みで並べる (小口が長手の中央に乗る)。h=0 が煉瓦の面"""
    S, rng = T.S, T.rng("bricks")
    p, unit = S / rows, S / units
    hd = unit * 0.325
    polys, half, header = [], [], []
    for r in range(rows):
        x0 = (r % 2) * unit / 2 + rng.uniform(-6, 6)
        xs = np.concatenate([[x0 + j * unit, x0 + j * unit + unit - hd] for j in range(units)]) + rng.uniform(-4.0, 4.0, 2 * units)
        for j in range(2 * units):
            a, b = xs[j], xs[j + 1] if j < 2 * units - 1 else xs[0] + S
            g = rng.uniform(3.8, 6.8, 4)
            polys.append(quad(a + g[0], r * p + g[1], b - g[2], (r + 1) * p - g[3], rng, 2.2))
            half.append(((b - a) / 2, p / 2))
            header.append(j % 2)
    n = len(polys)
    header, half = np.array(header), np.array(half)
    wx = T.fbm("bwx", 90, 1.0, 6) * 1.5 + T.band("bwx2", 18) * 0.55
    wy = T.fbm("bwy", 190, 1.0, 6) * 2.0 + T.band("bwy2", 18) * 0.55
    st = Stones(T, polys, rng.uniform(4, 12, n), wx, wy, reach=18)
    sd, sid = st.sd, st.id
    offx, offy = st.per(rng.uniform(0, S, n)), st.per(rng.uniform(0, S, n))
    own = lambda q: T.warp(q, offx, offy)
    gid = T.cells(2.4, 11, 1.0, want=("id",))
    grit = T.band("bgrit", 3.2, 0.8)
    # ---- 面: 粘土の皺・砂目・歪み
    cr = own(T.fbm("crease", 34, 0.55, 2.5, ax=3.2, ang=6))
    top = -np.maximum(np.abs(cr) - 0.9, 0) * 0.9 + own(T.fbm("lump", 70, 0.8, 5)) * 0.85
    top += (gid - 0.5) * 0.36 + grit * 0.14
    top += st.per(rng.normal(0, 0.012, n)) * st.lx + st.per(rng.normal(0, 0.030, n)) * st.ly + st.per(rng.uniform(-2.2, 2.0, n))
    # 凍害で表面が剥がれた煉瓦
    spall = st.per(rng.random(n) < 0.085)
    edge = T.band("sp", 40, 0.8) * 3.0 + T.band("sp2", 11, 0.8) * 1.6
    m_sp = spall * ss(1.0, 6.0, sd + edge - 5.0)
    cob = T.scars((26, 20), 5, 1.0, sid, (st.lx, st.ly), curv=0.8, tilt=0.6, amp=0.7, ring=2) * 4.5
    top = lerp(top, top - 6.5 + cob, m_sp)
    spots = []
    for i, P in enumerate(polys):
        for _ in range(rng.poisson(0.9)):
            e = rng.integers(0, 4)
            q = lerp(P[e], P[(e + 1) % 4], rng.beta(0.5, 0.5))
            rad = float(np.clip(rng.lognormal(2.1, 0.45), 4, 24))
            spots.append((q[0], q[1], rad, rad * rng.uniform(0.18, 0.36)))
    ch = chips(T, top, spots, rng, T.scars(12, 9, 1.0, curv=0.8, tilt=0.6, amp=0.6, ring=2) * 1.0 - 0.4)
    pf, pid = T.cells(12, 13, 1.0, want=("f1", "id"))
    pr = np.maximum(pid - 0.66, 0) / 0.34 * 3.6
    pits = ss(1.0, 0.3, (pf + grit * 0.6) / np.maximum(pr, 0.4)) * (pr > 0.8)
    top -= pits * np.minimum(pr * 0.5, 1.8)
    hs = top - fillet(sd, 3.4 + 1.2 * T.band("arr", 60)) - np.maximum(-sd, 0) * 2.4
    # ---- 石灰目地: 痩せた所と、はみ出して面へ被った所
    pb, pbid = pebbles(T, 4.6, 31, 0.30)
    lost = T.u(T.fbm("blost", 260, 0.6, 14))
    m_lost, m_fat = ss(0.72, 0.84, lost), ss(0.22, 0.08, lost)
    hm = -4.0 + T.fbm("mj", 110, 0.7, 8) * 1.3 + T.band("sand", 2.8, 0.8) * 0.25 + T.band("sand2", 9, 0.7) * 0.45 + pb * 0.8
    hm = hm - 8.5 * m_lost + 3.6 * m_fat + 0.2 * np.minimum(sd, 0) - 0.55 * np.maximum(sd - 0.5, 0)
    mortar = ss(-0.6, 0.6, hm - hs)
    h = np.maximum(hs, hm)
    # ================ 色: 窯の中の置き場所で焼き色が変わる
    pal = np.array([(0.232, 0.114, 0.071), (0.196, 0.089, 0.057), (0.262, 0.155, 0.101), (0.148, 0.074, 0.054), (0.086, 0.062, 0.055)], F)
    kind = np.where(header == 1, rng.choice(5, n, p=[0.24, 0.26, 0.12, 0.20, 0.18]), rng.choice(5, n, p=[0.32, 0.29, 0.18, 0.17, 0.04]))
    c = pal[kind][sid] * tints(rng, n, 0.80, 1.18, 0.04)[sid].astype(F)
    c *= (0.84 + 0.32 * gid)[..., None] * (1 + 0.13 * own(T.fbm("bm", 60, 0.5)) + 0.06 * cr)[..., None]
    kiss = own(T.u(T.fbm("kiss", 130, 0.6, 5, ax=0.55)))            # 重ね焼きの跡: 暗い帯
    c = mix(c, (0.118, 0.062, 0.048), 0.55 * ss(0.62, 0.90, kiss))
    c = mix(c, (0.37, 0.20, 0.115), 0.30 * ss(0.30, 0.05, kiss))
    fl, flid = T.cells(9, 17, 1.0, want=("f1", "id"))
    c = mix(c, (0.36, 0.27, 0.19), 0.6 * ss(1.0, 0.5, fl / (0.6 + 1.6 * flid)) * (flid > 0.75))     # 混じった石灰粒
    c = mix(c, c * 1.22 + (0.03, 0.012, 0.005), 0.8 * np.maximum(ch, m_sp))
    mc = np.array((0.345, 0.312, 0.250), F) * (0.78 + 0.44 * T.cells(2.4, 32, 1.0, want=("id",))[..., None])
    mc = lerp(mc, np.array([(0.28, 0.26, 0.23), (0.16, 0.155, 0.145), (0.25, 0.17, 0.10), (0.38, 0.365, 0.33)], F)[np.minimum((pbid * 4).astype(int), 3)], (0.6 * pb)[..., None])
    mc = mix(mc, (0.090, 0.080, 0.062), 0.80 * m_lost + 0.40 * soot * T.u(T.fbm("mdirt", 120, 0.5)))
    c = lerp(c, mc, mortar[..., None])
    vit = st.per(kind == 4) * (1 - mortar) * (1 - m_sp)
    ro = 0.84 + 0.06 * (gid - 0.5) + 0.05 * T.fbm("ro", 120, 0.4) - 0.26 * vit * T.u(T.band("vit", 25))
    ro = lerp(ro, 0.92, mortar)
    return dict(h=h, c=c.astype(F), ro=ro, sd=sd, sid=sid, mortar=mortar, lost=m_lost, pits=pits, chips=ch, spall=m_sp, gid=gid)


def brick_old(T):
    """古い煉瓦壁 (フランドル積み, 段高 77mm)。煤・白華・漆喰の残り・苔"""
    S, rng = T.S, T.rng("layout")
    b = brick_layer(T, 26, 5)
    h, c, ro, sd, mortar, gid = b["h"], b["c"], b["ro"], b["sd"], b["mortar"], b["gid"]
    hb = T.blur(h, 4)
    gy = T.grad(T.blur(h, 2.5))[1]
    upface = ss(0.06, 0.55, gy)
    brk = np.clip(0.72 + 0.30 * T.fbm("brk", 28, 0.2), 0.1, 1.4)
    cav = np.clip((T.blur(h, 3.5) - h) / 1.4, -1, 1)
    film = T.u(T.fbm("film", 260, 0.45))
    c = mix(c, (0.105, 0.080, 0.062), 0.42 * ss(0.40, 0.95, film) * (1 - 0.7 * b["chips"]))
    c = mix(c, (0.060, 0.050, 0.040), 0.42 * upface * brk)
    c = mix(c, (0.058, 0.047, 0.038), 0.50 * ss(0.08, 0.95, cav))
    c = mix(c, (0.045, 0.038, 0.032), 0.5 * b["pits"])
    slots = rng.permutation(18)
    sp = [((slots[i] + rng.uniform(0.1, 0.9)) * S / 18, rng.uniform(0, S), rng.uniform(10, 70), rng.uniform(0.02, 0.08)) for i in range(18)]
    soot = 1 - np.exp(-T.flow(springs(T, "d1", sp), 380.0, hb, 0.9, 0.06) * brk)
    c = mix(c, (0.046, 0.042, 0.036), 0.62 * soot)
    # 白華: 目地の際から滲む塩。漆喰の薄い残りは凸部に残る
    ef = ss(0.72, 1.0, T.u(T.fbm("eff", 230, 0.45))) * np.clip(0.55 + 0.45 * T.fbm("eff2", 20, 0.3), 0, 1.3) * (0.35 + 0.65 * np.exp(-np.maximum(sd, 0) / 14.0))
    c = mix(c, (0.44, 0.415, 0.37), 0.50 * np.clip(ef, 0, 1))
    rem = ss(0.84, 0.93, T.u(T.fbm("rem", 210, 0.35, 5))) * ss(0.35, -0.25, cav + 0.25 * T.band("rem2", 9))
    c = mix(c, np.array((0.44, 0.41, 0.35), F), 0.66 * rem)
    h = h + rem * 0.5
    al = T.u(T.fbm("alg", 260, 0.35))
    alg = np.clip(ss(0.52, 0.98, al) * brk * (0.20 + 0.45 * upface + 0.4 * ss(0, 0.8, cav)), 0, 1)
    c = mix(c, (0.078, 0.092, 0.040), 0.52 * alg)
    mo = T.u(T.fbm("moss", 190, 0.4))
    moss = ss(0.12, 0.55, ss(0.72, 0.90, mo) * ss(6, -2, sd + T.band("me3", 20) * 2.4 + T.band("me4", 6) * 1.2))
    h, c = put_moss(T, h, c, moss, 3.0, 5.0)
    c = even_cols(T, even_out(T, c, 220, 0.4), 50, 0.5)
    ro = lerp(ro, 0.93, np.maximum(0.8 * np.clip(ef, 0, 1), rem))
    ro = lerp(ro, 0.50, 0.6 * soot)
    ro = lerp(ro, 0.95, moss)
    return dict(bc=c, h=h, rough=ro, ao_r=((5, 0.5), (18, 0.8), (50, 0.5)),
                dbg=dict(soot=soot, eff=np.clip(ef, 0, 1), rem=rem, alg=alg, moss=moss, spall=b["spall"], lost=b["lost"], film=film))


# ================================================================ PlasterLime / PlasterWorn
def plaster_coat(T, base, relief=1.0, cracks=6, foot=(420, 0.24, 170)):
    """石灰漆喰の面: 鏝の当たり・引き跡・石灰ペンキの刷毛目・毛割れ・足元の湿り。
    画像の下端 = 地面 (V=0)。foot = (湿りの高さ mm, 強さ, 下端で消える長さ mm)"""
    S, rng = T.S, T.rng("plaster")
    wx, wy = T.fbm("pwx", 520, 1.0, 60) * 62, T.fbm("pwy", 520, 1.0, 60) * 40
    sid = T.cells((330, 125), 3, 0.95, wx=wx, wy=wy, want=("id",))
    tr = T.scars((330, 125), 3, 0.95, wx=wx, wy=wy, curv=0.55, tilt=0.45, amp=0.45, ring=2)
    tr2 = T.scars((150, 62), 4, 1.0, wx=wx * 0.8, wy=wy * 0.8, curv=0.6, tilt=0.5, amp=0.5, ring=2)
    g1, g2, g3 = (T.fbm(f"drag{i}", 26, 0.35, 3, ax=16.0, ang=a) for i, a in enumerate((-16, 9, 34)))
    drag = np.where(sid < 0.36, g1, np.where(sid < 0.74, g2, g3))
    drag = T.blur(drag, 1.0)
    rub = T.u(T.fbm("rub", 300, 0.5))                              # 1 = 鏝で押さえて滑らか
    grit = T.band("grit", 4.4, 0.8)
    gid = T.cells(4.0, 11, 1.0, want=("id",))
    h = T.fbm("und", 520, 1.0, 90) * 2.6 + T.blur(tr, 1.6) * 6.6 + T.blur(tr2, 1.2) * 2.3
    h += drag * 0.26 * lerp(1.2, 0.6, rub) + grit * 0.13 * lerp(1.3, 0.5, rub) + (gid - 0.5) * 0.16
    # 刷毛目: 縦横に塗り重ねた石灰ペンキ
    bv, bh = T.fbm("bv", 13, 0.3, 2.5, ax=14.0, ang=88), T.fbm("bh", 13, 0.3, 2.5, ax=14.0, ang=4)
    bm = ss(-0.5, 0.5, T.fbm("bmix", 240, 0.6))
    brush = lerp(bv, bh, bm)
    h = h + brush * 0.085
    h *= relief
    # 砂粒の引っ掛かり傷と小穴
    pf, pid = T.cells(19, 13, 1.0, want=("f1", "id"))
    pr = np.maximum(pid - 0.80, 0) / 0.20 * 3.6
    pits = ss(1.0, 0.3, (pf + grit * 0.4) / np.maximum(pr, 0.4)) * (pr > 0.9)
    h -= pits * 1.1
    # 剥がれかけの石灰層: 薄い段
    fk = T.u(T.fbm("flake", 170, 0.35, 5) + 0.6 * T.band("fl2", 420, 0.5))
    flake = ss(0.900, 0.912, fk)
    h -= flake * 0.45
    # 毛割れ: 網目の一部だけを見せる + 長く走る割れ
    cx, cy = T.fbm("cwx", 150, 0.8, 5) * 26, T.fbm("cwy", 150, 0.8, 5) * 26
    f1, f2 = T.cells((330, 290), 7, 1.0, wx=cx, wy=cy, want=("f1", "f2"))
    e = np.maximum(f2 - f1, 0) * 0.5
    show = ss(0.60, 0.80, T.u(T.fbm("cshow", 430, 0.6)))
    craze = ss(1.5, 0.1, e) * show * np.clip(0.6 + 0.4 * T.band("cb", 60), 0, 1)
    crack = np.zeros_like(h)
    for i in range(cracks):
        x, y = (i + rng.uniform(0.15, 0.85)) * S / cracks, rng.uniform(0, S)
        pts = wander(rng, x, y, np.pi / 2 + rng.normal(0, 0.6), rng.uniform(350, 1150), 11, 0.26, 0.12)
        L = len(pts)
        w = np.interp(np.arange(L), [0, L * 0.35, L], [0.6, rng.uniform(1.6, 2.6), 0.5]) * rng.uniform(0.75, 1.25, L)
        d, w = T.polyline(pts, 6.0, w)
        crack = np.maximum(crack, ss(w, 0.0, d + grit * 0.2) * (w > 0))
    h -= np.maximum(craze * 0.7, crack * 1.7)

    # ================ 色
    c = np.broadcast_to(np.array(base, F), h.shape + (3,)) * (1 + 0.030 * brush + 0.045 * T.fbm("cl", 340, 0.5) + 0.05 * (gid - 0.5))[..., None]
    thin = T.u(T.fbm("thin", 260, 0.45))
    c = mix(c, c * np.array((0.86, 0.81, 0.71), F), 0.60 * ss(0.45, 0.98, thin))       # 塗りの薄い所は下地が透ける
    c = mix(c, c * np.array((0.80, 0.74, 0.62), F), 0.85 * flake)
    cav = np.clip((T.blur(h, 4) - h) / 0.9, -1, 1)
    c *= (1 - 0.13 * ss(0.05, 0.9, cav) + 0.05 * ss(0.1, 0.9, -cav))[..., None]
    c = mix(c, c * 0.42, 0.55 * pits)
    c = mix(c, np.array(base, F) * (0.22, 0.20, 0.17), np.clip(0.62 * craze + 0.80 * crack, 0, 1))
    # 雨だれ: 広い筋を淡く
    brk = np.clip(0.72 + 0.30 * T.fbm("brk", 45, 0.2), 0.1, 1.4)
    slots = rng.permutation(30)
    sp = [((slots[i] + rng.uniform(0.1, 0.9)) * S / 30, rng.uniform(0, S), rng.uniform(15, 110), rng.uniform(0.015, 0.05)) for i in range(30)]
    run = 1 - np.exp(-T.flow(springs(T, "d1", sp, 22, 40), 620.0, T.blur(h, 8), 0.8, 0.12) * brk)
    c = mix(c, c * np.array((0.45, 0.43, 0.38), F), 0.62 * run)
    dirt = T.u(T.fbm("dirt", 300, 0.5))
    c = mix(c, c * np.array((0.72, 0.69, 0.62), F), 0.50 * ss(0.55, 1.0, dirt))
    # 足元の湿り: 下端から吸い上げた波打つ帯。上端に塩の縁取り。下のタイルへは短く消える
    up = S - T.Y                                                    # 地面からの高さ mm
    hgt = foot[0] * (1 + 0.34 * T.fbm("foot", 520, 0.7, 20)[-1:, :] + 0.10 * T.fbm("foot2", 120, 0.8)) + T.band("foot3", 34) * 7
    m = ss(1.0, 0.35, up / np.maximum(hgt, 40)) * ss(0, foot[2], up)
    line = np.exp(-((up - hgt * 0.98) / (13 + 5 * grit)) ** 2) * np.clip(0.6 + 0.5 * T.band("salt", 26), 0, 1.4)
    dampf = np.clip(m * foot[1], 0, 1)
    c = mix(c, c * np.array((0.52, 0.49, 0.42), F), dampf)
    c = mix(c, np.array(base, F) * 1.05, 0.40 * foot[1] * np.clip(line, 0, 1))
    alg = ss(0.40, 0.95, T.u(T.fbm("alg", 260, 0.4))) * ss(0.75, 0.10, up / np.maximum(hgt, 40)) * ss(0, foot[2], up)
    c = mix(c, c * np.array((0.50, 0.58, 0.32), F), np.clip(0.75 * foot[1] * alg, 0, 1))
    blis = ss(0.60, 0.80, T.u(T.band("blis", 32, 0.6))) * dampf        # 塩で浮いた膜
    h = h + blis * 0.8
    ro = 0.87 + 0.035 * T.fbm("ro", 170, 0.4) + 0.025 * brush - 0.10 * ss(0.5, 1.0, rub) - 0.22 * dampf - 0.07 * run + 0.03 * cav
    return dict(h=h.astype(F), c=c.astype(F), ro=ro, craze=craze, crack=crack, run=run, damp=dampf, flake=flake, alg=alg, up=up, cav=cav, grit=grit)


PLASTER_AO = ((6, 0.45), (30, 0.5), (110, 0.4))


def plaster_lime(T):
    """石灰ペンキ塗りの漆喰。色は engine 側で乗算するので無彩に近い白"""
    p = plaster_coat(T, (0.545, 0.535, 0.505))
    c = even_cols(T, even_out(T, p["c"], 420, 0.35), 90, 0.6)
    return dict(bc=c, h=p["h"], rough=p["ro"], ao_r=PLASTER_AO,
                dbg=dict(craze=p["craze"], crack=p["crack"], run=p["run"], damp=p["damp"], flake=p["flake"], alg=p["alg"]))


def plaster_worn(T):
    """傷んだ漆喰。剥落部は 上塗り → 粗い下塗り → 煉瓦 の三層が見える"""
    S, rng = T.S, T.rng("layout")
    p = plaster_coat(T, (0.470, 0.420, 0.325), 1.15, 8, (470, 0.55, 240))
    b = brick_layer(T, 38, 8, 0.6)
    # ---- 剥落の形: 層化して散らした楕円の和を崩す
    s1 = np.full((T.n, T.n), -400.0, F)
    slots = [(i, j) for j in range(3) for i in range(3)]
    order = [0, 4, 8, 5, 6, 1, 7, 2, 3]                           # 大きい穴どうしを隣り合わせない
    size = [360, 290, 240, 205, 170, 140, 110, 90, 75]
    for r0, o in zip(size, order):
        i, j = slots[o]
        cx, cy = (i + 0.5 * (j % 2) + rng.uniform(0.2, 0.8)) * S / 3, (j + rng.uniform(0.15, 0.85)) * S / 3
        for q in range(3):
            rx, ry = r0 * rng.uniform(0.55, 1.15), r0 * rng.uniform(0.45, 0.85)
            ex, ey = cx + rng.normal(0, 0.55) * r0, cy + rng.normal(0, 0.35) * r0
            ix, X, Y = T.window(ex, ey, rx + 420)
            d = (1 - np.sqrt((X / rx) ** 2 + (Y / ry) ** 2)) * min(rx, ry)
            s1[ix] = np.maximum(s1[ix], d)
    s1 = s1 + T.fbm("e1", 300, 1.15, 14) * 40 + T.band("e2", 60, 0.6) * 5
    hole = s1 > 0
    s1 = np.where(hole, T.edt(hole), -T.edt(~hole)).astype(F) + T.band("e3", 13, 0.8) * 1.3
    ring = np.maximum(16 + 95 * ss(-0.5, 1.6, T.fbm("ring", 330, 0.9, 14)) + T.band("ring2", 55, 0.7) * 6 + T.band("ring3", 14, 0.8) * 1.6, 5)
    s2 = s1 - ring
    near = np.exp(-np.maximum(-s1, 0) / 45.0) * (s1 < 0)
    loose = near * ss(-0.2, 1.0, T.fbm("loose", 260, 0.6))          # 縁が浮いて手前へ反る
    pb, pbid = pebbles(T, 7.0, 41, 0.45)
    scr = T.band("scr", 26, 0.5, ax=6.0, ang=-38)                   # 下塗りの食い付き用の引っ掻き
    under = -6.5 + T.fbm("ut", 90, 0.7, 6) * 1.1 + T.band("us", 4.4, 0.8) * 0.45 + pb * 1.3 - np.maximum(scr - 0.6, 0) * 1.5
    h = p["h"] + loose * 3.2
    m1, m2 = ss(-1.5, 2.8, s1), ss(-1.5, 4.0, s2)
    h = lerp(h, under, m1)
    # 煉瓦に残った漆喰のかけら
    rem = ss(0.70, 0.80, T.u(T.fbm("rem", 130, 0.4, 6))) * m2
    h = lerp(h, b["h"] - 17.0 + rem * 2.5, m2)
    # 縁に平行な割れと、隅から伸びる割れ
    par = ss(1.6, 0.2, np.abs(-s1 - 26 - 10 * T.fbm("par", 160, 0.7, 6))) * ss(0.55, 0.75, T.u(T.fbm("pars", 210, 0.5))) * (s1 < 0)
    h -= par * 1.4
    # ================ 色
    c = p["c"]
    c = mix(c, c * np.array((0.62, 0.58, 0.50), F), 0.55 * near * T.u(T.fbm("nd", 140, 0.5)))
    c = mix(c, (0.085, 0.074, 0.058), 0.75 * par)
    uc = np.array((0.262, 0.222, 0.168), F) * (0.80 + 0.40 * T.cells(3.2, 42, 1.0, want=("id",))[..., None])
    uc = lerp(uc, np.array([(0.30, 0.28, 0.25), (0.17, 0.165, 0.155), (0.26, 0.175, 0.105), (0.40, 0.385, 0.35)], F)[np.minimum((pbid * 4).astype(int), 3)], (0.6 * pb)[..., None])
    uc = mix(uc, (0.120, 0.103, 0.080), 0.55 * T.u(T.fbm("ud", 150, 0.5)))
    fresh = ss(-1.0, 1.5, s1) * ss(7.0, 2.0, s1)                    # 割れ口の白い断面
    uc = mix(uc, (0.47, 0.44, 0.375), 0.75 * fresh)
    bcav = np.clip((T.blur(b["h"], 3.5) - b["h"]) / 1.4, -1, 1)
    bk = mix(b["c"], (0.40, 0.365, 0.30), 0.16 + 0.20 * T.u(T.fbm("dust", 120, 0.5)) + 0.55 * rem)
    bk = mix(bk, (0.075, 0.062, 0.050), 0.40 * ss(0.05, 0.95, bcav))
    bk = mix(bk, uc * 0.8, 0.8 * ss(9.0, 1.0, s2))
    c = lerp(lerp(c, uc, m1[..., None]), bk, m2[..., None])
    # 剥落部の下縁から垂れる煉瓦の粉と水
    low = (np.roll(m1, -int(round(9 / T.px)), 0) < 0.5) & (m1 > 0.5)
    run = 1 - np.exp(-T.flow(low * (0.25 + T.u(T.band("rd", 26, 0.9)) ** 3 * 3) * 0.030, 300.0, T.blur(p["h"], 6), 0.8, 0.10))
    run = run * (1 - m1) * np.clip(0.7 + 0.3 * T.fbm("brk2", 40, 0.2), 0, 1.3)
    c = mix(c, (0.150, 0.098, 0.066), 0.55 * run)
    d2 = ss(0.0, 0.8, p["damp"]) * m1
    c = c * (1 - 0.38 * d2)[..., None]
    mo = ss(0.55, 0.85, T.u(T.fbm("moss", 170, 0.4))) * ss(480, 120, p["up"]) * ss(0, 20, p["up"]) * np.maximum(m2 * b["mortar"], 0.8 * fresh)
    h, c = put_moss(T, h, c, ss(0.2, 0.7, mo), 2.6, 5.0)
    c = even_cols(T, even_out(T, c, 420, 0.30), 90, 0.4)
    ro = lerp(lerp(p["ro"], 0.93, m1), b["ro"], m2) - 0.15 * d2 - 0.06 * run
    return dict(bc=c, h=h, rough=ro, slope=2.6, ao_r=((6, 0.55), (28, 0.8), (90, 0.5)),
                dbg=dict(hole=m1, brick=m2, loose=loose, run=run, damp=p["damp"], par=par, crack=p["crack"], rem=rem))


# ================================================================ 目録
SETS = {
    "StoneAshlar": (4.0, stone_ashlar, "wall"),
    "StoneRubble": (2.5, stone_rubble, "wall"),
    "StoneTrim": (2.0, stone_trim, "wall"),
    "Cobble": (2.0, cobble, "ground"),
    "Flagstone": (3.0, flagstone, "ground"),
    "PlasterLime": (3.0, plaster_lime, "wall"),
    "PlasterWorn": (3.0, plaster_worn, "wall"),
    "BrickOld": (2.0, brick_old, "wall"),
}


def generate(name, n):
    t0 = time.time()
    size, fn, _ = SETS[name]
    T = Tile(size, n, seed=sum(map(ord, name)))
    d = fn(T)
    bc, nm, orm = finish(T, d)
    L = lum(bc)
    print(f"{name}: {time.time() - t0:.1f}s  {T.px:.2f}mm/px  albedo p1/50/99 {np.percentile(L, 1):.3f}/{np.median(L):.3f}/"
          f"{np.percentile(L, 99):.3f}  h {np.percentile(d['h'], .5):.1f}..{np.percentile(d['h'], 99.5):.1f}mm  rough "
          f"{np.percentile(orm[..., 1], 5):.2f}..{np.percentile(orm[..., 1], 95):.2f}  ao p5 {np.percentile(orm[..., 0], 5):.2f}  "
          f"seam bc {np.round(seam_ratio(bc), 2)} n {np.round(seam_ratio(nm), 2)} orm {np.round(seam_ratio(orm), 2)}", flush=True)
    return T, d, bc, nm, orm


def quicklook(T, name, d, bc, nm, orm):
    """Blender を使わない確認画像: 全体 / 4x4 敷き / 等倍の切り抜き / 途中のマスク"""
    from PIL import Image, ImageDraw
    PREV.mkdir(parents=True, exist_ok=True)
    dbg = d.get("dbg")
    if dbg:
        k = max(1, T.n // 340)
        w = T.n // k
        cols = 4
        sh = Image.new("L", (cols * w, -(-len(dbg) // cols) * w))
        for i, (key, a) in enumerate(dbg.items()):
            b = Image.fromarray((np.clip(a[::k, ::k], 0, 1) * 255).astype(np.uint8)[:w, :w])
            ImageDraw.Draw(b).text((4, 4), f"{key} {float(a.mean()):.3f}", fill=255)
            sh.paste(b, (i % cols * w, i // cols * w))
        sh.save(PREV / f"q_{name}_masks.png")
    im = (lit(bc, nm, orm) * 255 + 0.5).astype(np.uint8)
    full = Image.fromarray(im)
    full.resize((1100, 1100), Image.LANCZOS).save(PREV / f"q_{name}_full.png")
    s = full.resize((300, 300), Image.LANCZOS)
    t = Image.new("RGB", (1200, 1200))
    for i in range(4):
        for j in range(4):
            t.paste(s, (i * 300, j * 300))
    t.save(PREV / f"q_{name}_4x4.png")
    n = T.n
    k = min(700, n // 2)
    a = np.concatenate([im[n // 9:n // 9 + k, n // 9:n // 9 + k], im[n // 2:n // 2 + k, n // 2:n // 2 + k]], 1)
    Image.fromarray(a).save(PREV / f"q_{name}_crop.png")
    b = (srgb(bc) * 255 + 0.5).astype(np.uint8)
    Image.fromarray(b).resize((700, 700), Image.LANCZOS).save(PREV / f"q_{name}_bc.png")


def shoot(names, texdir, res=(960, 720), samples=24, views=("wide", "close", "far")):
    """タイリング材質を実寸の壁 / 地面へ貼り、低い斜光で撮る。法線マップのみ (変位なし) = エンジンでの見え"""
    sys.path.insert(0, str(ROOT / "Tools" / "Blender"))
    import twlib as tw
    import twlib.mats as twm
    twm.TEX = Path(texdir)
    out = {}
    for name in names:
        size, _, kind = SETS[name]
        tw.reset(1)
        m = tw.tex_mat("MI_" + name, name, vcol=False)
        wall = kind == "wall"
        L = 40.0
        if wall:
            v = [(-L / 2, 0, 0), (L / 2, 0, 0), (L / 2, 0, L * 0.75), (-L / 2, 0, L * 0.75)]
            tw.world_sky(27, 112, 0.075, 1.9)
            cams = {"wide": ((0, -4.6, 1.5), (0.0, 0, 1.5), 40), "close": ((0.30, -0.40, 1.42), (0.18, 0, 1.45), 30),
                    "far": ((3, -34, 6), (0, 0, 10), 38)}
        else:
            v = [(-L / 2, -L / 2, 0), (L / 2, -L / 2, 0), (L / 2, L / 2, 0), (-L / 2, L / 2, 0)]
            tw.world_sky(17, 62, 0.075, 1.9)
            cams = {"wide": ((0, -2.7, 1.7), (0, 0.15, 0), 32), "close": ((0.1, -0.34, 0.30), (0.1, 0.02, 0), 30),
                    "far": ((0, -13, 6.0), (0, -1.5, 0), 38)}
        ob = tw.mesh_obj("panel", v, [(0, 1, 2, 3)], m)
        tw.uv_box(ob, size)
        if wall:
            g = tw.mesh_obj("floor", [(-L, -L * 2, 0), (L, -L * 2, 0), (L, 0, 0), (-L, 0, 0)], [(0, 1, 2, 3)],
                            tw.flat_mat("MI_F", (0.12, 0.11, 0.10), 0.9))
            g.data.update()
        for k in views:
            loc, tg, lens = cams[k]
            tw.camera(loc, tg, lens)
            out[name, k] = tw.render(PREV / f"s_{name}_{k}.png", samples, res)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--shots", action="store_true")
    ap.add_argument("--size", type=int, default=0)
    ap.add_argument("--texdir", default="")
    ap.add_argument("--views", default="wide,close,far")
    a = ap.parse_args()
    names = [s for s in a.only.split(",") if s] or list(SETS)
    if a.shots:
        shoot(names, a.texdir or OUT, views=a.views.split(","))
        return
    n = a.size or (1024 if a.preview else REF)
    for nm_ in names:
        T, d, bc, nm, orm = generate(nm_, n)
        quicklook(T, nm_, d, bc, nm, orm)
        dst = Path(a.texdir) if a.texdir else (PREV / "tex" if a.preview else OUT)
        dst.mkdir(parents=True, exist_ok=True)
        save_jpg(srgb(bc), dst / f"T_{nm_}_BC.jpg")
        save_jpg(nm, dst / f"T_{nm_}_N.jpg")
        save_jpg(orm, dst / f"T_{nm_}_ORM.jpg")


if __name__ == "__main__":
    main()
