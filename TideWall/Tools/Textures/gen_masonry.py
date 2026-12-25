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
                s = rng.uniform(0.05, 0.22)
                spots.append((x, r * H + 14, 8, s))
                for sg in (-1, 1):
                    if rng.random() < 0.6:
                        spots.append((x + sg * rng.uniform(60, 130), r * H + 5, rng.uniform(7, 24), s * rng.uniform(0.3, 0.9)))
    rust = T.flow(springs(T, "d4", spots, 9, 12), 250.0 * (1 - 0.3 * joint), hb, 0.7, 0.05)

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
    c = mix(c, (0.225, 0.102, 0.040), 0.72 * ru)
    c = mix(c, (0.105, 0.042, 0.020), 0.6 * ss(0.65, 0.98, ru))
    da = 1 - np.exp(-damp * 1.1)
    # 藻: 湿った筋・上向き面・くぼみに薄い緑の膜
    al = T.u(T.fbm("alg", 420, 0.3))
    near = np.exp(-np.maximum(sd, 0) / 40.0)
    alg = np.clip(ss(0.45, 0.95, al) * brk * (0.18 + 0.45 * near + 0.60 * upface + 0.35 * ss(0, 0.8, cav) + 0.4 * s0) + 0.60 * da * ss(0.2, 0.7, al), 0, 1)
    c = mix(c, (0.074, 0.090, 0.036), 0.62 * alg)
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
    sst = np.array((0.300, 0.225, 0.142), F) * (0.80 + 0.40 * sp) * (1 + 0.16 * lam / 0.75)[..., None]
    sst = mix(sst, (0.235, 0.130, 0.062), 0.40 * ss(0.62, 0.95, T.u(own(T.fbm("fe", 110, 0.5, ax=3.0)))))
    grw = np.array((0.128, 0.128, 0.122), F) * (0.86 + 0.28 * sp)
    red = np.array((0.205, 0.116, 0.080), F) * (0.80 + 0.40 * sp) * (1 + 0.18 * lam / 0.75)[..., None]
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


# ================================================================ 目録
SETS = {
    "StoneAshlar": (4.0, stone_ashlar, "wall"),
    "StoneRubble": (2.5, stone_rubble, "wall"),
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
