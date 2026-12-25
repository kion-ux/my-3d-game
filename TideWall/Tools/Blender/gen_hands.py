"""TIDEWALL: プレイヤーの手 (革手袋 + 帆布の袖口)  SM_Hand_R_* / SM_Hand_L_* / T_Hand

作り方:
  1. 骨格の寸法から SDF (先細りカプセル + 肉の楕円体) を組む
  2. 関節にループを持つ四角形ケージを Catmull-Clark で 1 回割り、SDF の等値面へ吸着させる
  3. 姿勢は「線形ブレンド → 姿勢後の SDF へ再吸着(関節の体積を保つ) → 物・指どうしの接触で平らに潰す」
  4. テクスチャは UV の全画素で中立姿勢の 3D 位置を求め、縫い目・当て革・しぼを数式で描く (T_Hand 2048)
単位は cm。右手: +X=指す方向 / +Y=掌の向き / +Z=親指側。原点 O = 握り規格の中心。

  python gen_hands.py [--preview] [--only NAME] [--solve]
"""
import json
import math
import sys
import time
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))

D2R = math.pi / 180
FING = "imrl"                                  # 示指 中指 薬指 小指

# ================================================================ 寸法 (cm, 手袋の外寸)
WRIST = np.array([-8.4, 0.4, 0.8])             # 手首の関節中心。前腕は全姿勢で -X へ伸びる
MCP = dict(i=(8.90, -0.12, 2.32), m=(8.75, -0.32, 0.05), r=(8.25, -0.10, -2.02), l=(7.45, 0.32, -3.88))
CMC = dict(i=(1.6, -0.10, 1.25), m=(1.6, -0.28, 0.35), r=(1.6, -0.18, -0.65), l=(1.6, 0.05, -1.55))
PHA = dict(i=(4.60, 2.70, 2.15), m=(5.10, 3.25, 2.40), r=(4.75, 3.15, 2.30), l=(3.85, 2.25, 2.10))
#            MCP   基節  PIP   中節  DIP   指先
RAD = dict(i=(1.20, 1.02, 1.10, 0.95, 0.96, 0.84), m=(1.22, 1.04, 1.13, 0.97, 0.98, 0.86),
           r=(1.16, 0.98, 1.07, 0.92, 0.93, 0.82), l=(1.04, 0.87, 0.94, 0.81, 0.83, 0.74))
ROLL = dict(i=-6, m=0, r=6, l=13)              # 曲げると指先が集まる傾き
THUMB_CMC = (2.1, 0.75, 2.15)
THUMB_L = (4.7, 3.65, 3.05)
SWEB = dict(i=2.05, m=2.25, r=2.05, l=1.75)    # MCP から指の股まで
K_FP, K_WEB = 0.55, 0.22                       # 指と掌 / 指どうしの股のなめらかさ

BONES = ["fore", "hand", "rmc", "lmc", "tmc", "tpp", "tdp"] + [f + s for f in FING for s in ("pp", "mp", "dp")]
BI = {b: i for i, b in enumerate(BONES)}


# ================================================================ 行列と骨格
def Rx(a):
    c, s = math.cos(a * D2R), math.sin(a * D2R)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def Ry(a):
    c, s = math.cos(a * D2R), math.sin(a * D2R)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def Rz(a):
    c, s = math.cos(a * D2R), math.sin(a * D2R)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def unit(v):
    v = np.asarray(v, float)
    return v / np.linalg.norm(v, axis=-1, keepdims=True)


def thumb_dirs(th):
    """母指の中手骨: th=(掌側外転, 橈側外転, 軸ねじり) 度 → 向き, 腹の向き (手座標)"""
    a, b, c = np.array(th) * D2R
    d = np.array([math.cos(a) * math.cos(b), math.sin(a), math.cos(a) * math.sin(b)])
    p = np.array([0.10, 0.45, -0.89])
    p = unit(p - (p @ d) * d)
    return d, p * math.cos(c) + np.cross(d, p) * math.sin(c)


def bones(q):
    """姿勢 → 骨ごとの (R, t)。t は近位の関節。指の角度は (外転, MCP, PIP, DIP)"""
    W = np.asarray(q.get("W", WRIST), float)
    F = q.get("F")                                           # 前腕の向き (ヨー, ピッチ, ロール)。省略時は +X
    RF = np.eye(3) if F is None else Rz(F[0]) @ Ry(-F[1]) @ Rx(F[2])
    H = RF @ Rz(-q["ext"]) @ Ry(q["dev"]) @ Rx(q["pron"])
    B = {"fore": (RF, W), "hand": (H, W)}
    cup = dict(i=0, m=0, r=q["cup"][0], l=q["cup"][1])
    for f in FING:
        Rm = H @ Rz(cup[f])
        cm = np.array(CMC[f])
        o = W + H @ cm
        B[f + "mc"] = (Rm, o)
        j = o + Rm @ (np.array(MCP[f]) - cm)
        ab, a, b, c = q[f]
        R = Rm @ Ry(-ab) @ Rx(ROLL[f]) @ Rz(a)
        B[f + "pp"] = (R, j)
        j = j + R[:, 0] * PHA[f][0]
        R = R @ Rz(b)
        B[f + "mp"] = (R, j)
        j = j + R[:, 0] * PHA[f][1]
        R = R @ Rz(c)
        B[f + "dp"] = (R, j)
        B[f + "tip"] = (R, j + R[:, 0] * PHA[f][2])
    d, p = thumb_dirs(q["th"])
    R = H @ np.stack([d, p, np.cross(d, p)], 1)
    j = W + H @ np.array(THUMB_CMC)
    B["tmc"] = (R, j)
    j = j + R[:, 0] * THUMB_L[0]
    R = R @ Rz(q["t"][0])
    B["tpp"] = (R, j)
    j = j + R[:, 0] * THUMB_L[1]
    R = R @ Rz(q["t"][1])
    B["tdp"] = (R, j)
    B["ttip"] = (R, j + R[:, 0] * THUMB_L[2])
    return B


def neutral():
    """モデリングとテクスチャの基準姿勢"""
    return dict(W=np.zeros(3), ext=0.0, dev=0.0, pron=0.0, cup=(0, 0), i=(6, 10, 14, 9), m=(1, 12, 15, 9), r=(-4, 13, 16, 9),
                l=(-11, 14, 16, 9), th=(23.6, 36.1, 0.0), t=(10, 14))


# ================================================================ 距離関数
def smin(a, b, k):
    if k <= 0:
        return np.minimum(a, b)
    h = np.maximum(k - np.abs(a - b), 0.0) / k
    return np.minimum(a, b) - h * h * k * 0.25


def sd_rcone(p, a, b, r1, r2, sc=(1, 1, 1)):
    """先細りカプセル。sc は断面のつぶし (座標倍率)"""
    sc = np.asarray(sc, float)
    p = p * sc
    a, b = np.asarray(a, float) * sc, np.asarray(b, float) * sc
    ba = b - a
    l2 = ba @ ba
    rr = r1 - r2
    a2 = l2 - rr * rr
    il2 = 1.0 / l2
    pa = p - a
    y = pa @ ba
    z = y - l2
    x2 = ((pa * l2 - y[:, None] * ba) ** 2).sum(1)
    y2 = y * y * l2
    z2 = z * z * l2
    k = np.sign(rr) * rr * rr * x2
    out = (np.sqrt(np.maximum(x2 * a2 * il2, 0)) + y * rr) * il2 - r1
    out = np.where(np.sign(y) * a2 * y2 < k, np.sqrt(x2 + y2) * il2 - r1, out)
    return np.where(np.sign(z) * a2 * z2 > k, np.sqrt(x2 + z2) * il2 - r2, out)


def sd_ell(p, c, r):
    r = np.asarray(r, float)
    q = p - np.asarray(c, float)
    k0 = np.sqrt(((q / r) ** 2).sum(1))
    k1 = np.sqrt(((q / (r * r)) ** 2).sum(1)) + 1e-9
    return k0 * (k0 - 1.0) / k1


def sd_rbox(q, half, r):
    d = np.abs(q) - (np.asarray(half) - r)
    return np.linalg.norm(np.maximum(d, 0), axis=1) + np.minimum(d.max(1), 0) - r


def _prims():
    """(部位, 骨, 種類, 引数, 平滑幅)。部位 P=掌, i/m/r/l/t=指"""
    P = [("P", "fore", "rc", ((-4.5, 0, 0), (-0.2, 0, 0), 2.16, 2.06, (1, 1, 0.70)), 0.0),
         ("P", "hand", "rc", ((0, 0, 0), (1.8, 0, 0.05), 2.06, 2.05, (1, 1, 0.70)), 0.8)]
    for f, r in (("i", (1.38, 1.24)), ("m", (1.42, 1.26)), ("r", (1.36, 1.20)), ("l", (1.28, 1.10))):
        P.append(("P", f + "mc", "rc", (np.zeros(3), np.array(MCP[f]) - np.array(CMC[f]), r[0], r[1]), 0.9))
    P += [("P", "hand", "rc", ((8.3, 0.40, 2.0), (7.0, 0.66, -3.3), 0.88, 0.88), 1.0),     # 指の付け根の土手
          ("P", "hand", "el", ((3.5, 0.62, -2.75), (3.3, 1.38, 1.45)), 0.9),               # 小指球
          ("P", "hand", "el", ((5.7, -0.25, 2.9), (2.6, 0.95, 1.15)), 0.8),                # 第一背側骨間筋
          ("P", "tmc", "rc", ((0, 0, 0), (THUMB_L[0], 0, 0), 1.40, 1.16), 0.9),
          ("P", "tmc", "el", ((1.9, 0.45, -0.25), (2.9, 1.42, 1.55)), 0.8)]                # 母指球
    for f in FING:
        L, r = PHA[f], RAD[f]
        P += [(f, f + "pp", "rc", ((0, 0, 0), (L[0], 0, 0), r[0], r[1], (1, 1.05, 1)), 0.0),
              (f, f + "pp", "el", ((L[0] * 0.58, 0.18, 0), (1.35, r[1] * 0.93, r[1])), 0.3),
              (f, f + "mp", "el", ((0, -0.05, 0), (1.05, r[2] * 0.93, r[2] * 0.965)), 0.35),
              (f, f + "mp", "rc", ((0, 0, 0), (L[1], 0, 0), r[2] * 0.92, r[3], (1, 1.05, 1)), 0.25),
              (f, f + "dp", "el", ((0, -0.03, 0), (0.85, r[4] * 0.93, r[4] * 0.97)), 0.30),
              (f, f + "dp", "rc", ((0, 0, 0), (L[2] - r[5], 0, 0), r[4] * 0.93, r[5], (1, 1.08, 1)), 0.22),
              (f, f + "dp", "el", ((L[2] * 0.52, 0.14, 0), (1.0, r[5] * 0.92, r[5] * 1.03)), 0.25)]
    L = THUMB_L
    P += [("t", "tpp", "rc", ((0, 0, 0), (L[1], 0, 0), 1.20, 1.02, (1, 1.04, 1)), 0.0),
          ("t", "tpp", "el", ((0, -0.05, 0), (1.2, 1.17, 1.18)), 0.35),
          ("t", "tdp", "el", ((0, -0.03, 0), (1.0, 1.02, 1.09)), 0.35),
          ("t", "tdp", "rc", ((0, 0, 0), (L[2] - 0.86, 0, 0), 1.02, 0.88, (1, 1.10, 0.96)), 0.25),
          ("t", "tdp", "el", ((L[2] * 0.50, 0.17, 0), (1.25, 0.88, 1.02)), 0.25)]
    return P


PRIMS = _prims()


def prim_fields(p, B, use=None):
    """使う骨だけを平滑合成した部位ごとの距離"""
    out, cache = {}, {}
    for g, bone, kind, a, k in PRIMS:
        if use is not None and bone not in use:
            continue
        if bone not in cache:
            R, t = B[bone]
            cache[bone] = (p - t) @ R
        d = sd_rcone(cache[bone], *a) if kind == "rc" else sd_ell(cache[bone], *a)
        out[g] = d if g not in out else smin(out[g], d, k)
    return out


PALM_BONES = {"fore", "hand", "imc", "mmc", "rmc", "lmc", "tmc"}


def field(p, B):
    """手全体の距離 (中立姿勢・表示用)"""
    F = prim_fields(p, B)
    d = None
    for g in "imrlt":
        G = smin(F[g], F["P"], K_FP)
        d = G if d is None else smin(d, G, K_WEB)
    return d


def grad(fn, p, e=1e-3):
    g = np.zeros_like(p)
    for a in range(3):
        d = np.zeros(3)
        d[a] = e
        g[:, a] = (fn(p + d) - fn(p - d)) / (2 * e)
    return g


def newton(fn, p, it=6, clampd=0.6, w=None):
    """fn(p)=0 へ勾配に沿って寄せる"""
    p = p.copy()
    for _ in range(it):
        v, g = fn(p), grad(fn, p)
        s = -v[:, None] * g / np.maximum((g * g).sum(1), 0.05)[:, None]
        l = np.linalg.norm(s, axis=1)
        s *= np.minimum(1, clampd / np.maximum(l, 1e-9))[:, None]
        p += s if w is None else s * w[:, None]
    return p


# ================================================================ ケージ (関節ごとにループを持つ四角形メッシュ)
def march(fn, o, d, t1, n=60):
    """o + t d に沿って最初に内側へ入る点"""
    o, d = np.asarray(o, float), unit(d)
    ts = np.linspace(0, t1, n)
    v = fn(o + ts[:, None] * d)
    k = np.nonzero(v < 0)[0]
    if len(k) == 0:
        return o + d * ts[np.argmin(v)]
    if k[0] == 0:
        return o
    a, b = ts[k[0] - 1], ts[k[0]]
    for _ in range(12):
        m = (a + b) / 2
        if fn((o + m * d)[None])[0] < 0:
            b = m
        else:
            a = m
    return o + d * (a + b) / 2


def chain_point(B, f, s):
    """指 f の骨の折れ線上で MCP から s cm の点と局所枠"""
    L = PHA[f]
    k = 0 if s <= L[0] else 1 if s <= L[0] + L[1] else 2
    R, t = B[f + ("pp", "mp", "dp")[k]]
    return t + R[:, 0] * (s - sum(L[:k])), R


def chain_radius(f, s):
    L, r = PHA[f], RAD[f]
    return float(np.interp(s, [0, L[0] * .55, L[0], L[0] + L[1] * .5, L[0] + L[1], L[0] + L[1] + L[2] * .62], r))


def mixw(a, b, t):
    out = {k: v * (1 - t) for k, v in a.items()}
    for k, v in b.items():
        out[k] = out.get(k, 0) + v * t
    return out


def ss(x, a, b):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


class Cage:
    def __init__(self):
        self.v, self.w, self.f, self.seam, self.palm, self.in_palm = [], [], [], set(), [], True

    def add(self, p, w):
        self.v.append(np.asarray(p, float))
        self.palm.append(1.0 if self.in_palm else 0.0)
        a = np.zeros(len(BONES))
        for b, x in w.items():
            a[BI[b]] += x
        self.w.append(a / a.sum())
        return len(self.v) - 1

    def cut(self, a, b):
        """UV の縫い目にする辺"""
        self.seam.add((min(a, b), max(a, b)))


def build_cage(B, fn):
    C = Cage()
    F = C.f
    mcp = {f: B[f + "pp"][1] for f in FING}
    cen = {f: chain_point(B, f, SWEB[f]) for f in FING}
    pairs = ("im", "mr", "rl")
    webp = [(cen[a][0] + cen[b][0]) / 2 for a, b in pairs]

    def full(b):                                              # 指の境目 5 本 → 中間を足して 9 列
        o = []
        for i in range(4):
            o += [b[i], (b[i] + b[i + 1]) / 2]
        return np.array(o + [b[4]])

    z0 = full([2.55, 1.35, 0.05, -1.30, -2.45])
    zm = full([mcp["i"][2] + 0.95] + [(mcp[a][2] + mcp[b][2]) / 2 for a, b in pairs] + [mcp["l"][2] - 0.82])
    xm = full([mcp["i"][0] - .05] + [(mcp[a][0] + mcp[b][0]) / 2 for a, b in pairs] + [mcp["l"][0] - .1])
    zw = full([cen["i"][0][2] + 0.82] + [p[2] for p in webp] + [cen["l"][0][2] - 0.72])
    xw = full([cen["i"][0][0]] + [p[0] for p in webp] + [cen["l"][0][0]])
    for i, f in enumerate(FING):
        zm[2 * i + 1], xm[2 * i + 1] = mcp[f][2], mcp[f][0]
        zw[2 * i + 1], xw[2 * i + 1] = cen[f][0][2], cen[f][0][0]
    # 行: 手首からの距離 / MCP 線からの距離 / MCP 線→股の割合
    rows = [("x", -1.9), ("x", -0.1), ("x", 1.25), ("x", 2.45), ("x", 3.65), ("x", 4.85), ("x", 6.05), ("m", -1.25), ("m", 0.0), ("w", 0.5), ("w", 1.0)]
    K, TH, kw = len(rows), 2, len(rows) - 1                   # TH=母指の穴の開始行
    X, Z = np.zeros((K, 9)), np.zeros((K, 9))
    for k, (t, a) in enumerate(rows):
        if t == "x":
            X[k] = a + (xm - 8.6) * max(0, a / 8.6) ** 2 * 0.6
            Z[k] = z0 + (zm - z0) * np.clip(a / xm, 0, 1)
        elif t == "m":
            X[k] = xm + a
            Z[k] = z0 + (zm - z0) * np.clip(X[k] / xm, 0, 1)
        else:
            X[k], Z[k] = xm + (xw - xm) * a, zm + (zw - zm) * a
    fcol = ["i", "i", "im", "m", "mr", "r", "rl", "l", "l"]
    mcb = dict(i="hand", m="hand", r="rmc", l="lmc")

    def wt(k, c, palmar):
        t, a = rows[k]
        fs = fcol[c]
        w = {}
        for f in fs:
            w[mcb[f]] = w.get(mcb[f], 0) + 1 / len(fs)
        if t == "x":
            w = mixw({"hand": 1}, w, float(ss(a, 1.0, 5.0)))
            w = mixw({"fore": 1}, w, float(ss(a, -2.0, 1.2)))
        pp = {("m", -1.25): 0.03, ("m", 0.0): 0.48, ("w", 0.5): 0.90, ("w", 1.0): 1.0}.get((t, a), 0.0)
        if pp:
            w = mixw(w, {f + "pp": 1 / len(fs) for f in fs}, pp)
        th = {1: .05, 2: .30, 3: .8, 4: 1.0, 5: 1.0, 6: .85, 7: .35, 8: .05}.get(k, 0)
        tm = ([.55, .45, .27, .12, .03, 0, 0, 0, 0] if palmar else [.38, .12, .02, 0, 0, 0, 0, 0, 0])[c] * th
        return mixw(w, {"tmc": 1}, tm)

    D, P, S0, S8, WB = {}, {}, {}, {}, {}                     # 甲 / 掌 / 橈側の中央線 / 尺側の中央線 / 股
    for k in range(kw):
        for c in range(9):
            D[k, c] = C.add(march(fn, (X[k, c], -5.5, Z[k, c]), (0, 1, 0), 5.4), wt(k, c, False))
            P[k, c] = C.add(march(fn, (X[k, c], 6.0, Z[k, c]), (0, -1, 0), 5.9), wt(k, c, True))
        if not (TH < k < TH + 4):
            S0[k] = C.add(march(fn, (X[k, 0], -0.05, 7.0 if k < TH or k > TH + 4 else Z[k, 0] + 1.2), (0, 0, -1), 5.5), wt(k, 0, k > 4))
        S8[k] = C.add(march(fn, (X[k, 8], 0.25, -9.0), (0, 0, 1), 7.5), wt(k, 8, True))
    ANG = [unit(a) for a in [(-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1), (1, 0), (1, 1), (0, 1)]]     # (掌側, 橈側)
    for i, f in enumerate(FING):
        c0, R = cen[f]
        r = chain_radius(f, SWEB[f])
        D[kw, 2 * i + 1] = C.add(c0 - R[:, 1] * r, wt(kw, 2 * i + 1, False))
        P[kw, 2 * i + 1] = C.add(c0 + R[:, 1] * r, wt(kw, 2 * i + 1, True))
    for f, c, S, sg in (("i", 0, S0, 1), ("l", 8, S8, -1)):
        c0, R = cen[f]
        r = chain_radius(f, SWEB[f])
        D[kw, c] = C.add(c0 + R @ np.array([0, -.707, sg * .707]) * r, wt(kw, c, False))
        P[kw, c] = C.add(c0 + R @ np.array([0, .707, sg * .707]) * r, wt(kw, c, False))
        S[kw] = C.add(c0 + R @ np.array([0, 0, sg]) * r, wt(kw, c, False))
    for i, (a, b) in enumerate(pairs):
        c, n = 2 * i + 2, (cen[a][1] + cen[b][1]) / 2
        rr = (chain_radius(a, 2) + chain_radius(b, 2)) / 2
        D[kw, c] = C.add(webp[i] + n @ np.array([-0.35, -0.62 * rr, 0]), wt(kw, c, False))
        P[kw, c] = C.add(webp[i] + n @ np.array([0.10, 0.66 * rr, 0]), wt(kw, c, False))
        WB[c] = C.add(webp[i] + n @ np.array([0, 0.05, 0]), wt(kw, c, False))
    for k in range(kw):
        for c in range(8):
            F.append((D[k, c], D[k + 1, c], D[k + 1, c + 1], D[k, c + 1]))
            F.append((P[k, c + 1], P[k + 1, c + 1], P[k + 1, c], P[k, c]))
        if not (TH <= k < TH + 4):
            F.append((S0[k], S0[k + 1], D[k + 1, 0], D[k, 0]))
            F.append((P[k, 0], P[k + 1, 0], S0[k + 1], S0[k]))
            C.cut(S0[k], S0[k + 1])
        F.append((D[k, 8], D[k + 1, 8], S8[k + 1], S8[k]))
        F.append((S8[k], S8[k + 1], P[k + 1, 8], P[k, 8]))
        C.cut(S8[k], S8[k + 1])
    rim = [D[0, c] for c in range(9)] + [S8[0]] + [P[0, c] for c in range(8, -1, -1)] + [S0[0]]
    F.append(rim)
    for a, b in zip(rim, rim[1:] + rim[:1]):
        C.cut(a, b)
    tips = []
    C.in_palm = False
    for i, f in enumerate(FING):
        L, c = PHA[f], 2 * i
        a, b = L[0], L[0] + L[1]
        ring = [D[kw, c], D[kw, c + 1], D[kw, c + 2], S8[kw] if i == 3 else WB[c + 2], P[kw, c + 2], P[kw, c + 1], P[kw, c], S0[kw] if i == 0 else WB[c]]
        ST = [(SWEB[f] * .45 + (a - .7) * .55, dict(pp=1)), (a - .68, dict(pp=.93, mp=.07)), (a, dict(pp=.5, mp=.5)), (a + .66, dict(pp=.07, mp=.93)),
              ((a + b) / 2 + .05, dict(mp=1)), (b - .48, dict(mp=.88, dp=.12)), (b + .48, dict(mp=.12, dp=.88)), (b + L[2] * .58, dict(dp=1)),
              (b + L[2] * .93, dict(dp=1))]
        for s, w in ST:
            c0, R = chain_point(B, f, s)
            if s == a:
                R = B[f + "pp"][0] @ Rz(8)
            r = chain_radius(f, s) * (.98 if s < b + .6 else .97 if s < b + L[2] * .7 else .50)
            nr = [C.add(c0 + R @ np.array([0, *ANG[j]]) * r, {f + q: x for q, x in w.items()}) for j in range(8)]
            for j in range(8):
                F.append((ring[j], nr[j], nr[(j + 1) % 8], ring[(j + 1) % 8]))
            C.cut(ring[3], nr[3])
            C.cut(ring[7], nr[7])
            ring = nr
        F.append(list(ring))
        tips.append((ring[3], ring[7], len(F) - 1))
    # 母指: 穴の縁 12 点から 12 角の筒を伸ばす。0=示指側, 3=掌側, 6=手首側, 9=甲側
    ring = [S0[TH + 4]] + [P[TH + 4 - j, 0] for j in range(5)] + [S0[TH]] + [D[TH + j, 0] for j in range(5)]
    e = B["tmc"][0][:, 0]
    web = unit(np.array([1.0, 0, 0]) - e * e[0])
    pal = unit(np.cross(web, e))
    pal = pal if pal[1] > 0 else -pal
    ST = [("tmc", 2.55, 1.62, 1.55, dict(tmc=.82, hand=.18)), ("tmc", 3.55, 1.38, 1.40, dict(tmc=1)), ("tmc", 4.30, 1.24, 1.26, dict(tmc=.82, tpp=.18)),
          ("tpp", 0.55, 1.20, 1.20, dict(tmc=.2, tpp=.8)), ("tpp", 1.75, 1.10, 1.08, dict(tpp=1)), ("tpp", 3.05, 1.08, 1.03, dict(tpp=.92, tdp=.08)),
          ("tdp", 0.0, 1.10, 1.06, dict(tpp=.5, tdp=.5)), ("tdp", 0.60, 1.08, 1.03, dict(tpp=.07, tdp=.93)), ("tdp", 1.65, 1.0, .96, dict(tdp=1)),
          ("tdp", 2.80, .55, .50, dict(tdp=1))]
    for b, x, rw, rp, w in ST:
        R, t = B[b]
        o = t + R[:, 0] * x
        if b == "tdp" and x == 0:
            R = B["tpp"][0] @ Rz(7)
        e = R[:, 0]
        u = unit(web - e * (web @ e))
        v = unit(pal - e * (pal @ e) - u * (pal @ u))
        nr = [C.add(o + u * math.cos(j * D2R * 30) * rw + v * math.sin(j * D2R * 30) * rp, w) for j in range(12)]
        for j in range(12):
            F.append((ring[(j + 1) % 12], nr[(j + 1) % 12], nr[j], ring[j]))
        C.cut(ring[0], nr[0])
        C.cut(ring[6], nr[6])
        ring = nr
    F.append(list(reversed(ring)))
    tips.append((ring[0], ring[6], len(F) - 1))
    C.f = orient(C.v, F)
    C.tips = tips
    return C


def orient(V, F):
    """面の向きを隣どうしでそろえ、外向きにする"""
    F = [list(f) for f in F]
    em = {}
    for i, f in enumerate(F):
        for a, b in zip(f, f[1:] + f[:1]):
            em.setdefault((min(a, b), max(a, b)), []).append(i)
    seen, st = {0}, [0]
    while st:
        i = st.pop()
        f = F[i]
        for a, b in zip(f, f[1:] + f[:1]):
            for j in em[min(a, b), max(a, b)]:
                if j not in seen:
                    if (a, b) in zip(F[j], F[j][1:] + F[j][:1]):
                        F[j] = F[j][::-1]
                    seen.add(j)
                    st.append(j)
    assert len(seen) == len(F)
    V = np.asarray(V)
    vol = sum(V[f[0]] @ np.cross(V[f[k]], V[f[k + 1]]) for f in F for k in range(1, len(f) - 1))
    return F if vol > 0 else [f[::-1] for f in F]


def subdivide(C):
    """Catmull-Clark 1 回 (多角形可)。ウェイトも同じ重みで補間し、UV の縫い目を引き継ぐ"""
    V, W, F = np.array(C.v), np.hstack([np.array(C.w), np.array(C.palm)[:, None]]), C.f
    n = len(V)
    A = np.hstack([V, W])
    fp = np.stack([A[f].mean(0) for f in F])
    em = {}
    for i, f in enumerate(F):
        for a, b in zip(f, f[1:] + f[:1]):
            em.setdefault((min(a, b), max(a, b)), []).append(i)
    ek = list(em)
    assert all(len(em[e]) == 2 for e in ek)
    ei = {e: n + len(F) + k for k, e in enumerate(ek)}
    ep = np.stack([(A[a] + A[b] + fp[em[a, b]].sum(0)) / 4 for a, b in ek])
    vf, ve, cnt = np.zeros_like(A), np.zeros_like(A), np.zeros(n)
    for i, f in enumerate(F):
        for a in f:
            vf[a] += fp[i]
            cnt[a] += 1
    for a, b in ek:
        m = (A[a] + A[b]) / 2
        ve[a] += m
        ve[b] += m
    N = cnt[:, None]
    vp = (vf / N + 2 * ve / N + (N - 3) * A) / N
    Q = []
    for i, f in enumerate(F):
        m = len(f)
        for j in range(m):
            a, b, z = f[j], f[(j + 1) % m], f[j - 1]
            Q.append((a, ei[min(a, b), max(a, b)], n + i, ei[min(a, z), max(a, z)]))
    A2 = np.vstack([vp, fp, ep])
    seam = set()
    for e in C.seam:
        for a in e:
            seam.add((a, ei[e]))
    for a, b, i in C.tips:                                    # 指先の蓋は中心を通して甲と掌に分ける
        f = F[i]
        for v in (a, b):
            m = ei[min(v, f[(f.index(v) + 1) % len(f)]), max(v, f[(f.index(v) + 1) % len(f)])]
            seam |= {(v, m), (m, n + i)}
    return A2[:, :3], A2[:, 3:-1], A2[:, -1], np.array(Q), seam


def laplacian(Q, n):
    import scipy.sparse as sp
    i, j = Q.ravel(), np.roll(Q, -1, 1).ravel()
    A = sp.coo_matrix((np.ones(len(i)), (i, j)), (n, n)).tocsr()
    A = ((A + A.T) > 0).astype(float)
    return sp.diags(1 / np.asarray(A.sum(1)).ravel()) @ A


def vnormals(V, Q):
    N = np.zeros_like(V)
    fn = np.cross(V[Q[:, 2]] - V[Q[:, 0]], V[Q[:, 3]] - V[Q[:, 1]])
    for k in range(4):
        np.add.at(N, Q[:, k], fn)
    return N / np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-12)


# ================================================================ 袖 (帆布の上着)
SLEEVE = (-7.7, -24.0)                                       # O から見た袖口と袖の終わり
SN = 32


def sleeve_axes(x):
    """袖の外形 (奥行き y, 幅 z) の半径。籠手 (gen_gauntlet) の内側もこれに合わせる。x は O 基準"""
    x = np.asarray(x, float)
    return np.interp(x, [-24, -18, -12, -9.5, -7.7], [4.20, 3.90, 3.40, 3.12, 3.02]), np.interp(x, [-24, -18, -12, -9.5, -7.7], [4.70, 4.45, 4.02, 3.80, 3.72])


def _ridge(d, w):
    return np.exp(-(d / w) ** 2)


def sleeve_disp(x, a):
    """しわ (cm, 外向き正)。a=0 が親指側, 90 度が手の甲側。籠手の革が当たる範囲では内向きだけにする"""
    a = np.asarray(a, float)
    d = np.zeros(np.broadcast(x, a).shape)
    rng = np.random.default_rng(7)
    for i in range(15):                                       # 斜めに走る引きじわ
        a0, sl = rng.uniform(0, 360), rng.choice([-1, 1]) * rng.uniform(5, 15)
        x0, L, w, h = rng.uniform(-23, -10), rng.uniform(1.6, 4.2), rng.uniform(9, 17), rng.uniform(.07, .17)
        da = (a - a0 - sl * (x - x0) - 9 * np.sin(1.1 * (x - x0) + i) + 180) % 360 - 180
        g = _ridge(x - x0, L)
        d = d + h * g * (_ridge(da, w) - 0.75 * _ridge(da - w * 1.5, w * .8))
    for i in range(8):                                        # 手首と肘側に寄る横じわ
        a0, x0 = rng.uniform(0, 360), (-10.9 - i * .55 if i < 4 else -20.4 - (i - 4) * .8) + rng.uniform(-.2, .2)
        da = (a - a0 + 180) % 360 - 180
        d = d + .12 * _ridge(da, 62) * _ridge(x - x0 - .35 * np.sin(np.radians(a * 2 + 80 * i)), .30)
    hem = ss(x, -10.4, -9.7)                                  # 袖口の折り返しは平ら
    vol = ss(np.abs((a - 270 + 180) % 360 - 180), 40, 24)     # 掌側の開き: 革に押さえられず膨らむ
    d = d * (1 - .85 * hem) + vol * .16 * np.sin(np.clip((x + 24) / 15, 0, 1) * np.pi)
    return np.where(vol > .5, d, np.minimum(d, .02) - .03)


def sleeve_pos(x, a, inset=0.0, folds=1.0):
    by, bz = sleeve_axes(x)
    r = np.radians(a)
    o = sleeve_disp(x, a) * folds - inset
    return np.stack([np.broadcast_to(x, r.shape) + 0.0, -(by + o) * np.sin(r), (bz + o) * np.cos(r)], -1) + np.array([0, WRIST[1], WRIST[2]])


def build_sleeve():
    """閉じた筒。返り値 V (O 基準), Q, 三角形の蓋, UV 用の (列, 行)"""
    x0, x1 = SLEEVE
    R = [(x0 - 2.3, .36, 0), (x0 - .35, .24, 0), (x0, .13, .3), (x0 - .02, .02, .5), (x0 - .16, -.03, 1)]
    R += [(x, 0, 1) for x in (-8.75, -9.75, -10.6, -11.7, -13.2, -14.8, -16.6, -18.6, -20.4, -22.2)]
    R += [(x1 + .12, 0, 1), (x1, .10, 1), (x1 + .5, .30, .6), (x1 + 2.0, .40, .3)]
    a = np.arange(SN) * 360 / SN
    V = np.concatenate([sleeve_pos(np.full(SN, x), a, i, f) for x, i, f in R])
    m = len(R)
    Q = [(r * SN + j, (r + 1) * SN + j, (r + 1) * SN + (j + 1) % SN, r * SN + (j + 1) % SN) for r in range(m - 1) for j in range(SN)]
    V = np.vstack([V, V[:SN].mean(0), V[(m - 1) * SN:m * SN].mean(0)])
    T = [(j, (j + 1) % SN, m * SN) for j in range(SN)] + [((m - 1) * SN + (j + 1) % SN, (m - 1) * SN + j, m * SN + 1) for j in range(SN)]
    return V, np.array(Q), np.array(T), R


# ================================================================ 握る相手 (検証用ダミー)。負=内側
GA = unit([0.309, 0, 0.951])                                  # 握りの軸 (上向き)
GF = np.array([GA[2], 0, -GA[0]])                             # それに直交する前方
TRIG = np.array([5.6, 0, 3.6])


def ob_grip(p, trig=None, frame=True):
    """規格 5 章のグリップ + 上部の張り出し・枠・用心金・引き金 (trig=引いた量 cm)"""
    q = np.stack([p @ GF, p[:, 1], p @ GA], 1)
    d2 = np.abs(q[:, :2]) - (np.array([2.5, 1.5]) - 1.2)
    a = np.linalg.norm(np.maximum(d2, 0), axis=1) + np.minimum(d2.max(1), 0) - 1.2
    b = np.abs(q[:, 2] + 2.1) - 5.7                           # 軸方向 -7.8 .. +3.6
    c = np.stack([a, b], 1)
    d = np.minimum(c.max(1), 0) + np.linalg.norm(np.maximum(c, 0), axis=1)
    if frame:
        d = np.minimum(d, sd_rcone(p, (0.6, 0, 4.7), (-1.45, 0, 4.42), 1.35, 1.17))
        d = np.minimum(d, sd_rbox(p - np.array([5.0, 0, 6.0]), (7.0, 1.4, 1.25), 0.25))
        d = np.minimum(d, sd_rbox(p - np.array([6.2, 0, 2.30]), (2.2, 0.5, 0.17), 0.1))
        d = np.minimum(d, sd_rbox(p - np.array([8.3, 0, 3.6]), (0.18, 0.5, 1.4), 0.1))
    if trig is not None:
        d = np.minimum(d, sd_rbox(p - np.array([TRIG[0] - trig - 0.35, 0, 3.75]), (0.35, 0.42, 1.05), 0.3))
    return d


def ob_fore(p):
    """直径 5 cm の先台。軸 +X, 中心が O"""
    return np.maximum(np.hypot(p[:, 1], p[:, 2]) - 2.5, np.abs(p[:, 0]) - 9)


MAG_C = np.array([1.5, 4.1, 0.6])                             # 弾倉の底板中心 (右手の座標)。軸 +X, 前面 -Y


def ob_mag(p, c=None):
    q = p - (MAG_C if c is None else c) - np.array([6.0, 0, 0])
    return sd_rbox(q, (6.0, 3.0, 1.2), 0.35)


PINCH_C = np.array([5.2, 3.1, 1.6])                           # つまむ円柱 (直径 2 cm, 軸 +X) の中心


def ob_pinch(p, c=None):
    q = p - (PINCH_C if c is None else c)
    return np.maximum(np.hypot(q[:, 1], q[:, 2]) - 1.0, np.abs(q[:, 0]) - 2.6)


LEDGE = np.array([5.0, 1.6])                                  # 縁の角 (x=上面の高さ, y=壁の面)。角の丸み 0.5


def ob_ledge(p, c=None):
    c = LEDGE if c is None else c
    q = np.stack([c[0] - p[:, 0], p[:, 1] - c[1]], 1)  # 両方正なら内部
    a = 0.5 - q
    return np.linalg.norm(np.maximum(a, 0), axis=1) + np.minimum(a.max(1), 0) - 0.5


# ================================================================ 姿勢づけ
class Hand:
    """中立メッシュ + ウェイト。pose() が姿勢ごとの頂点 (O 基準, cm) を返す"""

    def __init__(self, bulge=None):
        self.B0 = bones(neutral())
        fn = lambda p: field(p, self.B0)
        C = build_cage(self.B0, fn)
        V, W, Z, Q, self.seam = subdivide(C)
        self.Q, self.W = Q, W / W.sum(1, keepdims=True)
        self.L = laplacian(Q, len(V))
        self.cap = V[:, 0] < -1.6                             # 袖の中に隠れる手首の蓋
        m = (~self.cap).astype(float)
        off = (lambda p: 0.0) if bulge is None else bulge
        for k in range(14):
            V = newton(lambda p: fn(p) - off(p), V, it=2, w=m)
            if k < 10:
                n = vnormals(V, Q)
                u = self.L @ V - V
                V += 0.35 * (u - n * (u * n).sum(1)[:, None]) * m[:, None]
        self.V = V
        self._zones(Z)

    def _zones(self, Z):
        W = self.W
        g = lambda *b: W[:, [BI[x] for x in b]].sum(1)
        zp = np.maximum(Z, g("fore", "hand", "rmc", "lmc", "tmc"))
        self.zone = {"P": zp}
        for f in FING:
            for s in ("pp", "mp", "dp"):
                self.zone[f + s] = g(f + s) * (1 - zp)
        self.zone["tpp"], self.zone["tdp"] = g("tpp") * (1 - zp), g("tdp") * (1 - zp)
        t = sum(self.zone.values())
        for k in self.zone:
            self.zone[k] = self.zone[k] / t
        # 指の股・中立姿勢での所属フィールドの値 (再吸着の目標)
        self.F0 = {k: self._zfield(k, self.V, self.B0) for k in self.zone}
        self.S0 = {k: self._solid(k, self.V, self.B0) for k in "imrltP"}

    @staticmethod
    def _zfield(k, p, B):
        """頂点の所属ごとの体積。隣の指や掌に触れても混ざらないよう、近い骨だけを使う"""
        if k == "P":
            F = prim_fields(p, B, PALM_BONES | {f + "pp" for f in FING} | {"tpp"})
            d = None
            for g in "imrlt":
                G = smin(F[g], F["P"], K_FP)
                d = G if d is None else smin(d, G, K_WEB)
            return d
        f, s = k[0], k[1:]
        if s == "pp":
            F = prim_fields(p, B, PALM_BONES | {f + "pp", f + ("dp" if f == "t" else "mp")})
            return smin(F[f], F["P"], K_FP)
        F = prim_fields(p, B, {f + "pp", f + "mp", f + "dp"})
        return F[f]

    @staticmethod
    def _solid(g, p, B):
        """接触判定に使う部位の体積"""
        if g == "P":
            return prim_fields(p, B, PALM_BONES)["P"]
        return prim_fields(p, B, {g + "pp", g + "mp", g + "dp"})[g]

    def pose(self, q, obj=None, conform=0.30, self_contact=True, extra=0):
        B, B0 = bones(q), self.B0
        n = len(self.V)
        p = np.zeros((n, 3))
        for b, i in BI.items():
            w = self.W[:, i]
            if w.max() <= 0:
                continue
            (R, t), (R0, t0) = B[b], B0[b]
            p += w[:, None] * ((self.V - t0) @ R0 @ R.T + t)
        m = (~self.cap).astype(float)
        idx = {k: np.nonzero(z > 1e-4)[0] for k, z in self.zone.items()}

        def fn(x):
            d = np.zeros(n)
            for k, ii in idx.items():
                d[ii] += self.zone[k][ii] * (self._zfield(k, x[ii], B) - self.F0[k][ii])
            return d
        for k in range(5):
            p = newton(fn, p, it=3, clampd=.35, w=m)
            if k < 3:
                nn = vnormals(p, self.Q)
                u = self.L @ p - p
                p += 0.22 * (u - nn * (u * nn).sum(1)[:, None]) * m[:, None]
        for _ in range(3 + extra):
            if self_contact:
                p = self._self_push(p, B)
            if obj is not None:
                p = self._object_push(p, obj, conform)
        return p, B

    def _self_push(self, p, B):
        """指どうし・指と掌がめり込んだ分を半分ずつ押し返す"""
        own = {g: (self.zone[g + "pp"] + self.zone.get(g + "mp", 0) + self.zone[g + "dp"]) for g in "imrlt"}
        own["P"] = self.zone["P"]
        far = {g: (self.zone.get(g + "mp", 0) + self.zone[g + "dp"]) for g in "imrlt"}
        u = np.zeros_like(p)
        for g in "imrltP":
            sel = np.zeros(len(p))
            for f in "imrlt":
                if f != g:
                    sel = np.maximum(sel, far[f] if g == "P" else own[f])
            if g != "P":                                      # 掌の頂点は、その指の先のほうとだけ当たる
                sel = np.maximum(sel, own["P"])
            ii = np.nonzero(sel > 0.02)[0]
            fn = lambda x: self._solid(g, x, B)
            d = fn(p[ii]) - np.minimum(self.S0[g][ii], 0)
            k = d < 0
            if not k.any():
                continue
            jj = ii[k]
            gr = unit(grad(fn, p[jj]))
            u[jj] += -0.5 * d[k][:, None] * gr * sel[jj][:, None]
        for _ in range(2):
            c = np.linalg.norm(u, axis=1) > 1e-6
            u = np.where(c[:, None], u, 0.4 * (self.L @ u))
        return p + u

    def _object_push(self, p, obj, conform):
        d = obj(p)
        g = grad(obj, p)
        g /= np.maximum(np.linalg.norm(g, axis=1, keepdims=True), 1e-6)
        n = vnormals(p, self.Q)
        u = -np.minimum(d - 0.005, 0)[:, None] * g            # 潰れて表面に沿う
        if conform > 0:                                       # 近い肉は寄り添う
            face = ss(-(n * g).sum(1), 0.35, 0.8)
            u -= (np.maximum(d - 0.01, 0) * (1 - ss(d, conform * .35, conform)) * face)[:, None] * g
        u *= (~self.cap).astype(float)[:, None]
        for _ in range(2):
            c = (np.linalg.norm(u, axis=1) > 1e-6) | (d < 0)
            u = np.where(c[:, None], u, 0.45 * (self.L @ u))
        return p + u


# ================================================================ 姿勢の求解 (--solve)。結果は POSES に定数として置く
KEYS = [("W", 3), ("F", 3), ("ext", 1), ("dev", 1), ("pron", 1), ("cup", 2), ("i", 4), ("m", 4), ("r", 4), ("l", 4), ("th", 3), ("t", 2), ("C", 3)]
_LIM = dict(W=(-30, 30), F=(-180, 180), ext=(-20, 60), dev=(-25, 32), pron=(-30, 30), cup=([0, 0], [12, 22]), i=([-12, -25, -2, -5], [18, 95, 110, 75]),
            m=([-10, -20, 0, 0], [10, 95, 110, 75]), r=([-12, -20, 0, 0], [8, 95, 110, 75]), l=([-22, -20, 0, 0], [6, 95, 110, 75]),
            th=([-10, 0, -60], [75, 75, 60]), t=([-15, -20], [60, 80]), C=(-30, 30))
_PSC = dict(W=.05, F=1, ext=.8, dev=.4, pron=.5, cup=[.4, .5], i=[.25, 1, 1, 1], m=[.25, 1, 1, 1], r=[.25, 1, 1, 1], l=[.25, 1, 1, 1], th=[1, 1, .8], t=[1, 1], C=.1)
_PALM = np.array([(8.2, 1.50, 1.9), (8.1, 1.45, 0.0), (7.7, 1.45, -1.8), (6.9, 1.6, -3.2), (6.2, 1.15, 0.6), (6.0, 1.15, -1.2), (4.5, 1.95, -2.9), (3.0, 1.95, -2.6)])
_SAMP = [(.25, 0), (.55, 0), (.85, 0), (.25, 1), (.6, 1), (.95, 1), (.35, 2), (.70, 2), (0.0, 0)]


def _flat(q):
    return np.concatenate([np.broadcast_to(np.asarray(q.get(k, 0), float), (n,)) for k, n in KEYS])


def _unflat(x, like):
    q, i = {}, 0
    for k, n in KEYS:
        if k in like:
            q[k] = float(x[i]) if n == 1 else np.array(x[i:i + n])
        i += n
    return q


def finger_pts(B, f):
    """指の骨の上の標本点と、そこでの掌側の厚み"""
    if f == "t":
        P, r = [], []
        for b, L, a in (("tmc", THUMB_L[0], (1.42, 1.2)), ("tpp", THUMB_L[1], (1.17, 1.05)), ("tdp", THUMB_L[2] - .4, (1.03, .86))):
            R, t = B[b]
            for u in ((.75, .95) if b == "tmc" else (.2, .5, .8)):
                P.append(t + R[:, 0] * L * u)
                r.append(a[0] + (a[1] - a[0]) * u)
        return np.array(P), np.array(r)
    r = RAD[f]
    pr = [(r[0], r[2] * .97), (r[2] * .95, r[4] * .97), (r[4] * .95, r[5] * .97)]
    P, o = [], []
    for u, k in _SAMP:
        R, t = B[f + ("pp", "mp", "dp")[k]]
        P.append(t + R[:, 0] * PHA[f][k] * u)
        o.append((pr[k][0] + (pr[k][1] - pr[k][0]) * u) * .95)
    return np.array(P), np.array(o)


def solve(q0, obj, want, free, prior=.03, pen=6.0, extra=None, tag=""):
    """want: [(指 or P, 標本番号, 目標すき間 cm, 重み)]。free に挙げた変数だけを動かす最小二乗"""
    from scipy.optimize import least_squares
    x0, like = _flat(q0), set(q0)
    b = lambda j: np.concatenate([np.broadcast_to(np.asarray(_LIM[k][j], float), (n,)) for k, n in KEYS])
    lo, hi, sc = b(0), b(1), np.concatenate([np.broadcast_to(np.asarray(_PSC[k], float), (n,)) for k, n in KEYS])
    mask = np.concatenate([np.full(n, k in free) for k, n in KEYS])

    def res(y, detail=False):
        x = x0.copy()
        x[mask] = y
        q = _unflat(x, like)
        B = bones(q)
        FP = {f: finger_pts(B, f) for f in "imrlt"}
        r, gaps = [], {}
        for f in "imrlt":
            g = obj(FP[f][0], q) - FP[f][1] if obj else np.full(len(FP[f][1]), 9.0)
            gaps[f] = g
            r.append(pen * np.minimum(g + .12, 0))
        R, t = B["hand"]
        gaps["P"] = obj(_PALM @ R.T + t, q) if obj else np.full(len(_PALM), 9.0)
        r.append(pen * np.minimum(gaps["P"] + .10, 0))
        for f, ii, tgt, w in want:
            r.append(w * (gaps[f][list(ii)] - tgt))
        # 自己干渉: 母指と他の指, 指先と掌
        tp, tr = FP["t"]
        sg = []
        for f in "imrl":
            p, rd = FP[f]
            d = np.linalg.norm(tp[2:, None] - p[None, 1:8], axis=2) - tr[2:, None] - rd[None, 1:8]
            r.append(3.0 * np.minimum(d.ravel() + .15, 0))
            sg.append(d.min())
            d = prim_fields(p[3:8], B, PALM_BONES)["P"] - rd[3:8]
            r.append(3.0 * np.minimum(d + .18, 0))
            sg.append(d.min())
        r.append(prior * ((x - x0) / sc)[mask])
        if extra:
            r.append(np.atleast_1d(extra(q, B)))
        return (q, B, gaps, sg) if detail else np.concatenate(r)

    s = least_squares(res, np.clip(x0[mask], lo[mask] + 1e-3, hi[mask] - 1e-3), bounds=(lo[mask], hi[mask]), diff_step=1e-4, max_nfev=120)
    q, B, gaps, sg = res(s.x, True)
    print(f"[{tag}] cost {s.cost:.3f} nfev {s.nfev} self {min(sg):.2f}")
    if obj:
        for k in gaps:
            print("   ", k, np.round(gaps[k], 2))
    return q


def _cp(q, **kw):
    q = {k: (np.array(v, float) if np.ndim(v) else float(v)) for k, v in q.items()}
    for k, v in kw.items():
        q[k] = np.array(v, float) if np.ndim(v) else float(v)
    return q


def _lerp(a, b, t):
    return {k: a[k] * (1 - t) + b[k] * t for k in a}


def solve_all():
    web = np.array([[-2.6, 0, 4.2]])
    base = _cp(dict(W=WRIST, ext=26, dev=-1.7, pron=-9.3, cup=[.5, 3], i=[16.5, 24.8, 44.6, 40], m=[-.4, 49.6, 81, 49.5], r=[-1.3, 48, 78.6, 52], l=[-2, 35, 67.7, 40.5],
                    th=[35, 46.5, -40], t=[34.8, 25]))
    out = {}

    def trig(d):
        def ex(q, B):
            R, t = B["idp"]
            c = t + R[:, 0] * PHA["i"][2] * .48
            n = R[:, 1]
            e = [4 * (c - np.array([TRIG[0] - d + RAD["i"][5] * .97 + .03, -.2, 3.5])), .6 * np.array([n[0] + 1, n[1], n[2]])]
            if d == 0:
                e += [4 * prim_fields(web, B, PALM_BONES)["P"], [.5 * (B["mmp"][1] @ GA - 1.0)], .4 * np.array([B["rmp"][1] @ GA + 1.2, B["lmp"][1] @ GA + 3.2])]
            return np.concatenate(e)
        return ex
    w = [("m", range(1, 8), -.05, 2.0), ("r", range(1, 8), -.05, 2.0), ("l", range(1, 8), -.05, 1.6), ("P", (1, 2, 4, 5, 6), 0, 1.5), ("t", (3, 4, 5, 6, 7), 0, .8)]
    g = {"ext", "dev", "pron", "cup", "i", "m", "r", "l", "th", "t"}
    T1 = solve(base, lambda p, q: ob_grip(p, 0.0), w, g, extra=trig(0), tag="Grip_T1")
    T2 = solve(_cp(T1), lambda p, q: ob_grip(p, 1.0), [], {"i"}, prior=.006, extra=trig(1.0), tag="Grip_T2")

    def ex0(q, B):
        d = unit(B["itip"][1] - B["imp"][1])
        return np.array([2 * (B["itip"][1][2] - 5.45), 5 * d[1], .5 * (q["i"][2] - 7) / 10, .5 * (q["i"][3] - 5) / 10])
    T0 = solve(_cp(T1, i=[16, 12, 8, 5]), lambda p, q: ob_grip(p, 0.0), [("i", (4, 5, 6, 7), 0, 2.0)], {"i"}, prior=.006, extra=ex0, tag="Grip_T0")
    out.update(Grip_T0=T0, Grip_T1=T1, Grip_T2=T2)
    # --- 開いた手 → 握り拳
    rest = dict(W=WRIST, ext=14, dev=2, pron=-6)
    C0 = _cp(dict(rest, cup=[0, 2], i=[7, 12, 17, 9], m=[1, 17, 22, 12], r=[-4, 21, 26, 13], l=[-10, 23, 26, 13], th=[24, 38, 0], t=[10, 14]))
    fist = _cp(dict(rest, ext=16, cup=[6, 12], i=[2, 70, 98, 52], m=[0, 78, 98, 56], r=[-1, 80, 98, 56], l=[-2, 80, 92, 52], th=[46, 20, -30], t=[30, 48]))

    def exf(q, B):
        F = prim_fields(np.concatenate([finger_pts(B, f)[0][5:8] for f in "imrl"]), B, PALM_BONES)["P"]
        rr = np.concatenate([finger_pts(B, f)[1][5:8] for f in "imrl"])
        tp, tr = finger_pts(B, "t")
        R, t = B["tdp"]
        # 母指の腹は示指と中指の中節の背に乗る
        tgt = (B["idp"][1] * .5 + B["imp"][1] * .5) * .45 + (B["mdp"][1] * .5 + B["mmp"][1] * .5) * .55
        c = t + R[:, 0] * 1.3
        bk = unit(-(B["imp"][0][:, 1] + B["mmp"][0][:, 1]))
        return np.concatenate([1.2 * (F - rr + .08), 1.0 * (c - (tgt + bk * 1.95)), 1.0 * (R[:, 1] + bk)])
    C4 = solve(fist, None, [], {"cup", "i", "m", "r", "l", "th", "t"}, prior=.02, extra=exf, tag="Curl4")
    out["Curl0"] = C0
    for k, t in ((1, .25), (2, .5), (3, .75)):
        q = _lerp(C0, C4, t)
        # 母指は指が閉じ終わるまで外で待つ
        th = {1: .10, 2: .28, 3: .62}[k]
        q["th"], q["t"] = C0["th"] * (1 - th) + C4["th"] * th, C0["t"] * (1 - th) + C4["t"] * th
        out[f"Curl{k}"] = solve(q, None, [], {"th", "t", "i", "m", "r", "l"}, prior=.05, tag=f"Curl{k}")
    out["Curl4"] = C4
    # --- 先台を掌に載せる (武器空間。O=先台断面の中心, +X=銃口)
    fo = _cp(dict(W=[-6.6, -5.2, -5.4], F=[26, 24, 90], ext=20, dev=20, pron=0, cup=[4, 8], i=[8, 30, 38, 24], m=[2, 34, 40, 26], r=[-4, 38, 42, 28], l=[-10, 40, 42, 28],
                  th=[22, 58, -10], t=[8, 16]))
    out["Fore"] = solve(fo, lambda p, q: ob_fore(p), [("P", (0, 1, 2), -.02, 2.5), ("i", range(1, 8), -.04, 1.6), ("m", range(1, 8), -.04, 1.6), ("r", range(1, 8), -.04, 1.4),
                                                     ("l", range(1, 8), -.04, 1.0), ("t", (3, 4, 5, 6, 7), -.02, 1.4)],
                        {"W", "F", "ext", "dev", "pron", "cup", "i", "m", "r", "l", "th", "t"}, prior=.02,
                        extra=lambda q, B: np.array([.6 * (B["mpp"][1][0] - .6), .5 * (B["mpp"][1][1] + .2)]), tag="Fore")
    # --- 弾倉を下から持つ (軸 +X, 前面 -Y)
    ma = _cp(dict(W=WRIST, ext=22, dev=2, pron=-4, cup=[2, 6], i=[6, 24, 4, 2], m=[0, 50, 48, 26], r=[-2, 58, 62, 34], l=[-6, 60, 62, 34], th=[34, 40, -20], t=[14, 14], C=[-3.0, 4.4, 2.2]))
    out["Mag"] = solve(ma, lambda p, q: ob_mag(p, q["C"]), [("i", range(1, 8), -.03, 2.0), ("m", (4, 5, 6, 7), 0, 1.2), ("r", (4, 5, 6, 7), 0, .8), ("t", (5, 6, 7), 0, 1.6), ("P", (0, 4), 0, 1.0)],
                       {"ext", "dev", "pron", "cup", "i", "m", "r", "l", "th", "t", "C"}, prior=.03,
                       extra=lambda q, B: np.array([.5 * (q["C"][0] + 3.0), .8 * (q["ext"] - 20) / 10]), tag="Mag")
    # --- 三指でつまむ (軸 +X, 直径 2 cm)
    pi = _cp(dict(W=WRIST, ext=16, dev=0, pron=-4, cup=[3, 8], i=[4, 46, 42, 14], m=[-2, 52, 44, 16], r=[-3, 56, 58, 30], l=[-6, 58, 60, 32], th=[48, 30, -34], t=[6, 18], C=[5.2, 4.6, 2.2]))

    def exp_(q, B):
        e = []
        ax = q["C"]
        for b, L in (("tdp", 1.35), ("idp", 1.1), ("mdp", 1.2)):
            R, t = B[b]
            c = t + R[:, 0] * L
            v = np.array([0, ax[1] - c[1], ax[2] - c[2]])
            e += [1.0 * (unit(v) - R[:, 1]), [.35 * (c[0] - ax[0] - {"tdp": 0, "idp": .3, "mdp": -.1}[b])]]
        return np.concatenate(e)
    out["Pinch"] = solve(pi, lambda p, q: ob_pinch(p, q["C"]), [("i", (6, 7), -.03, 2.5), ("m", (6, 7), -.03, 2.5), ("t", (6, 7), -.03, 2.5)],
                         {"ext", "dev", "pron", "cup", "i", "m", "r", "l", "th", "t", "C"}, prior=.02, extra=exp_, tag="Pinch")
    # --- 縁に指を掛ける (+X=上, 壁は +Y 側)
    cl = _cp(dict(W=WRIST, ext=8, dev=0, pron=0, cup=[0, 0], i=[4, 6, 80, 12], m=[0, 6, 84, 14], r=[-2, 6, 84, 14], l=[-6, 6, 78, 14], th=[12, 34, 10], t=[6, 10], C=[4.2, 1.9, 0]))
    out["Climb"] = solve(cl, lambda p, q: ob_ledge(p, q["C"]), [(f, (1, 2), -.02, 1.0) for f in "imrl"] + [(f, (4, 5, 6, 7), -.04, 1.8) for f in "imrl"] + [("t", (5, 6, 7), 0, .6)],
                         {"ext", "dev", "cup", "i", "m", "r", "l", "th", "t", "C"}, prior=.03, tag="Climb")
    return out


# ================================================================ 姿勢の定数 (--solve の結果)
POSES = {
    'Grip_T0': dict(W=[-8.4, 0.4, 0.8], ext=24.53, dev=-0.63, pron=-8.42, cup=[0.0, 1.8], i=[18.0, 29.94, -2.0, -5.0], m=[-0.6, 48.11, 81.79, 50.09], r=[-1.65, 47.54, 77.38, 54.36], l=[-2.47, 36.09, 65.24, 38.64], th=[37.74, 44.11, -47.43], t=[33.84, 26.34]),
    'Grip_T1': dict(W=[-8.4, 0.4, 0.8], ext=24.53, dev=-0.63, pron=-8.42, cup=[0.0, 1.8], i=[18.0, 23.82, 43.21, 40.14], m=[-0.6, 48.11, 81.79, 50.09], r=[-1.65, 47.54, 77.38, 54.36], l=[-2.47, 36.09, 65.24, 38.64], th=[37.74, 44.11, -47.43], t=[33.84, 26.34]),
    'Grip_T2': dict(W=[-8.4, 0.4, 0.8], ext=24.53, dev=-0.63, pron=-8.42, cup=[0.0, 1.8], i=[18.0, 16.36, 69.85, 32.91], m=[-0.6, 48.11, 81.79, 50.09], r=[-1.65, 47.54, 77.38, 54.36], l=[-2.47, 36.09, 65.24, 38.64], th=[37.74, 44.11, -47.43], t=[33.84, 26.34]),
    'Curl0': dict(W=[-8.4, 0.4, 0.8], ext=14.0, dev=2.0, pron=-6.0, cup=[0.0, 2.0], i=[7.0, 12.0, 17.0, 9.0], m=[1.0, 17.0, 22.0, 12.0], r=[-4.0, 21.0, 26.0, 13.0], l=[-10.0, 23.0, 26.0, 13.0], th=[24.0, 38.0, 0.0], t=[10.0, 14.0]),
    'Curl1': dict(W=[-8.4, 0.4, 0.8], ext=14.5, dev=2.0, pron=-6.0, cup=[0.93, 1.5], i=[5.78, 28.44, 39.23, 21.93], m=[0.69, 34.47, 37.87, 22.27], r=[-5.4, 39.5, 45.84, 22.17], l=[-7.62, 41.0, 45.59, 15.7], th=[26.67, 34.2, -3.69], t=[9.97, 19.13]),
    'Curl2': dict(W=[-8.4, 0.4, 0.8], ext=15.0, dev=2.0, pron=-6.0, cup=[1.85, 1.0], i=[4.56, 44.87, 61.46, 34.85], m=[0.37, 51.94, 53.74, 32.55], r=[-6.8, 58.0, 65.67, 31.34], l=[-5.25, 59.0, 65.18, 18.4], th=[31.47, 27.36, -10.34], t=[9.9, 28.35]),
    'Curl3': dict(W=[-8.4, 0.4, 0.8], ext=15.5, dev=2.0, pron=-6.0, cup=[2.78, 0.5], i=[3.37, 60.49, 83.57, 47.74], m=[0.06, 69.41, 69.6, 42.82], r=[-8.19, 76.5, 85.51, 40.51], l=[-2.87, 77.0, 84.76, 21.1], th=[41.43, 16.82, -22.8], t=[8.71, 45.64]),
    'Curl4': dict(W=[-8.4, 0.4, 0.8], ext=16.0, dev=2.0, pron=-6.0, cup=[3.71, 0.0], i=[2.11, 77.74, 105.92, 60.7], m=[-0.25, 86.88, 85.47, 53.1], r=[-9.59, 95.0, 105.35, 49.68], l=[-0.49, 95.0, 104.35, 23.8], th=[50.68, 0.0, -36.95], t=[9.66, 65.26]),
    'Fore': dict(W=[-5.81, -5.65, -4.77], F=[25.65, 25.44, 91.92], ext=19.03, dev=19.91, pron=0.39, cup=[0.0, 3.61], i=[8.74, 2.65, 38.36, 36.47], m=[2.33, 25.1, 73.46, 42.18], r=[-3.98, 44.47, 68.49, 38.93], l=[-9.67, 51.19, 52.71, 32.0], th=[30.6, 25.7, -9.92], t=[7.19, 14.65]),
    'Mag': dict(W=[-8.4, 0.4, 0.8], ext=13.36, dev=7.85, pron=-0.7, cup=[3.47, 6.0], i=[5.99, 22.11, -2.0, -3.71], m=[-2.46, 33.63, 49.05, 26.58], r=[-2.74, 74.22, 65.22, 34.4], l=[-6.0, 60.0, 62.0, 34.0], th=[46.31, 29.45, -18.86], t=[20.87, 12.81], C=[-2.96, 2.96, 0.9]),
    'Pinch': dict(W=[-8.4, 0.4, 0.8], ext=28.97, dev=3.52, pron=-5.94, cup=[3.0, 8.0], i=[2.49, 53.93, 11.91, -5.0], m=[-3.34, 49.27, 48.12, 15.93], r=[-3.0, 56.0, 58.0, 30.0], l=[-6.0, 58.0, 60.0, 32.0], th=[44.05, 16.9, -32.97], t=[7.32, 10.19], C=[5.0, 2.06, 0.97]),
    'Climb': dict(W=[-8.4, 0.4, 0.8], ext=-2.59, dev=-7.58, pron=0.0, cup=[1.62, 1.24], i=[4.01, 10.87, 76.22, 8.51], m=[0.0, 16.39, 78.9, 0.0], r=[-1.94, 7.31, 79.48, 6.26], l=[-5.99, -8.24, 65.88, 25.09], th=[-1.17, 34.3, 9.75], t=[1.49, 8.55], C=[3.69, 2.45, 0.0]),
}


def pose_q(name):
    return {k: (np.array(v, float) if isinstance(v, list) else float(v)) for k, v in POSES[name].items()}


OBJ = dict(Grip_T0=lambda q: lambda p: ob_grip(p, 0.0), Grip_T1=lambda q: lambda p: ob_grip(p, 0.0), Grip_T2=lambda q: lambda p: ob_grip(p, 1.0),
           Fore=lambda q: ob_fore, Mag=lambda q: lambda p: ob_mag(p, q["C"]), Pinch=lambda q: lambda p: ob_pinch(p, q["C"]), Climb=lambda q: lambda p: ob_ledge(p, q["C"]))


# ================================================================ 当て革のふくらみ (形状側)。座標は中立姿勢 = 手首原点
def pad_line(z):
    return np.interp(z, [-4.6, -3.88, -2.02, .05, 2.32, 3.2], [7.05, 7.45, 8.25, 8.75, 8.90, 8.75])


KN_Z = (-2.95, -1.0, 1.18)                                    # 拳当ての仕切り


def pad_sd(p):
    """拳の当て革の外形 (甲側, 負=内側)"""
    q = np.stack([p[:, 0] - pad_line(p[:, 2]) + .12, p[:, 2] + .70], 1)
    a = np.abs(q) - (np.array([1.42, 3.95]) - .7)
    return np.linalg.norm(np.maximum(a, 0), axis=1) + np.minimum(a.max(1), 0) - .7


def pad_bulge(p):
    d = pad_sd(p)
    q = ss(-d, .05, .55)
    for z in KN_Z:
        q = q * (1 - .85 * np.exp(-((p[:, 2] - z) / .16) ** 2))
    return q


def bulge(p):
    dors = ss(-p[:, 1], -.25, .35)
    b = .20 * pad_bulge(p) * dors
    return b + .07 * ss(.62 - np.abs(p[:, 0] - 1.35), 0, .25)  # 手首のベルト


# ================================================================ メッシュと UV
def topology(H):
    """手 + 袖の面。戻り値: 中立頂点, 面, 縫い目の辺, 蓋の面の開始番号"""
    V2, Q2, T2, R = build_sleeve()
    n, m = len(H.V), len(R)
    V = np.vstack([H.V + WRIST, V2])
    F = [tuple(int(i) for i in f) for f in H.Q] + [tuple(int(i) + n for i in f) for f in Q2] + [tuple(int(i) + n for i in f) for f in T2]
    seam = {(int(min(a, b)), int(max(a, b))) for a, b in H.seam}
    j0 = 21                                                   # 袖の縫い目 (尺側の下)
    for r in range(m - 1):
        seam.add((n + r * SN + j0, n + (r + 1) * SN + j0))
    for r in (0, m - 1):
        for j in range(SN):
            a, b = n + r * SN + j, n + r * SN + (j + 1) % SN
            seam.add((min(a, b), max(a, b)))
    return V, F, seam, len(H.Q), len(H.Q) + len(Q2)


def posed(H, name, V2):
    q = pose_q(name)
    P, B = H.pose(q, OBJ[name](q) if name in OBJ else None)
    RF, W = B["fore"]
    return np.vstack([P, (V2 - WRIST) @ RF.T + W]), q, (RF, W - RF @ WRIST)


def base_mesh(H):
    """UV つきの基準メッシュ (中立姿勢) を作る"""
    import bpy
    from twlib import geo
    V, F, seam, nh, ns = topology(H)
    ob = geo.mesh_obj("HandBase", V / 100, F, smooth=True)
    me = ob.data
    for e in me.edges:
        a, b = e.vertices
        e.use_seam = (min(a, b), max(a, b)) in seam
    me.uv_layers.new(name="UVMap")
    geo.select_only([ob])
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    try:
        bpy.ops.uv.unwrap(method="MINIMUM_STRETCH", margin=0.0)
    except TypeError:
        bpy.ops.uv.unwrap(method="ANGLE_BASED", margin=0.0)
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.average_islands_scale()
    bpy.ops.object.mode_set(mode="OBJECT")
    lay = me.uv_layers.active
    uv = np.empty(len(me.loops) * 2)
    lay.uv.foreach_get("vector", uv)
    uv = uv.reshape(-1, 2)
    for p in me.polygons:                                     # 隠れる蓋は小さく, 籠手の下の袖は控えめに
        li = list(p.loop_indices)
        if p.index >= ns or (p.index < nh and all(H.cap[v] for v in p.vertices)):
            uv[li] *= .12
        elif p.index >= nh:
            uv[li] *= .66
    lay.uv.foreach_set("vector", uv.ravel())
    geo.select_only([ob])
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.pack_islands(rotate=True, margin=0.005, shape_method="CONCAVE")
    bpy.ops.object.mode_set(mode="OBJECT")
    return ob, V, F, nh, ns


# ================================================================ テクスチャ (UV の画素 → 中立姿勢の 3D 座標 → 数式)
class Tex:
    """画素ごとの属性。idx = 有効画素の番号"""

    def __init__(self, ob, H, V, nh, ns, size):
        me = ob.data
        me.calc_loop_triangles()
        uv = np.empty(len(me.loops) * 2)
        me.uv_layers.active.uv.foreach_get("vector", uv)
        uv = uv.reshape(-1, 2) * size
        T = np.array([t.loops for t in me.loop_triangles])
        TV = np.array([t.vertices for t in me.loop_triangles])
        TP = np.array([t.polygon_index for t in me.loop_triangles])
        tid = np.full((size, size), -1, np.int32)
        bar = np.zeros((size, size, 3), np.float32)
        for k in range(len(T)):
            a, b, c = uv[T[k]]
            x0, y0 = np.floor(np.minimum(np.minimum(a, b), c) - 1).astype(int)
            x1, y1 = np.ceil(np.maximum(np.maximum(a, b), c) + 1).astype(int)
            x0, y0, x1, y1 = max(x0, 0), max(y0, 0), min(x1, size), min(y1, size)
            ar = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
            if abs(ar) < 1e-9 or x1 <= x0 or y1 <= y0:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5)
            w0 = ((b[0] - gx) * (c[1] - gy) - (b[1] - gy) * (c[0] - gx)) / ar
            w1 = ((c[0] - gx) * (a[1] - gy) - (c[1] - gy) * (a[0] - gx)) / ar
            w2 = 1 - w0 - w1
            m = np.minimum(np.minimum(w0, w1), w2)
            e = -.75 / max(1.0, math.sqrt(abs(ar)))            # 縁を 0.75 画素だけ広げる
            sub = tid[y0:y1, x0:x1]
            ok = (m >= -1e-6) | ((m > e) & (sub < 0))
            sub[ok] = k
            bar[y0:y1, x0:x1][ok] = np.stack([w0, w1, w2], -1)[ok]
        self.size = size
        self.mask = tid >= 0
        self.t = tid[self.mask]
        self.b = bar[self.mask]
        self.tv = TV
        self.poly = TP[self.t]
        self.hand, self.cap = self.poly < nh, self.poly >= ns
        self.P = self.at(V)
        N = np.zeros_like(V)
        fn = np.cross(V[TV[:, 1]] - V[TV[:, 0]], V[TV[:, 2]] - V[TV[:, 0]])
        for k in range(3):
            np.add.at(N, TV[:, k], fn)
        self.vn = unit(N + 1e-12)
        self.N = unit(self.at(self.vn))
        vol = np.random.default_rng(11).random((64, 64, 64)).astype(np.float32)
        self.vol = vol

    def at(self, A):
        A = np.asarray(A, np.float32)
        f = A[self.tv[self.t]]
        return (f * (self.b[..., None] if A.ndim > 1 else self.b)).sum(1)

    def noise(self, P, freq, octv=1, seed=0.0):
        from scipy.ndimage import map_coordinates
        o, amp, tot = 0, 1.0, 0
        for k in range(octv):
            c = P * (freq * 2 ** k) + np.array([17.3, 5.1, 9.7]) * (seed + k * 1.3 + 1)
            f = np.floor(c)
            r = c - f
            c = f + r * r * (3 - 2 * r)
            o = o + amp * map_coordinates(self.vol, c.T, order=1, mode="grid-wrap")
            tot += amp
            amp *= .5
        return o / tot

    def cells(self, spacing_px, seed, P=None):
        """表面に等間隔でまいた点のボロノイ。返り値 F1, F2, 点番号 (cm)"""
        from scipy.spatial import cKDTree
        rng = np.random.default_rng(seed)
        P = self.P if P is None else P
        num = np.full((self.size, self.size), -1, np.int64)
        num[self.mask] = np.arange(len(P))
        g = np.arange(0, self.size - spacing_px, spacing_px)
        yy, xx = np.meshgrid(g, g, indexing="ij")
        yy = (yy + rng.uniform(0, spacing_px, yy.shape)).astype(int).clip(0, self.size - 1)
        xx = (xx + rng.uniform(0, spacing_px, xx.shape)).astype(int).clip(0, self.size - 1)
        i = num[yy.ravel(), xx.ravel()]
        i = i[i >= 0]
        d, k = cKDTree(P[i]).query(P, k=2, workers=2)
        return d[:, 0], d[:, 1], k[:, 0]

    def img(self, a, fill=0.0):
        o = np.full((self.size, self.size) + a.shape[1:], fill, np.float32)
        o[self.mask] = a
        return o

    def dilate(self, im):
        from scipy.ndimage import distance_transform_edt
        if not hasattr(self, "near"):
            self.near = distance_transform_edt(~self.mask, return_distances=False, return_indices=True)
        return im[self.near[0], self.near[1]]


def spline(pts, n=10):
    """閉じた Catmull-Rom"""
    P = np.array(pts, float)
    o = []
    for i in range(len(P)):
        a, b, c, d = P[i - 1], P[i], P[(i + 1) % len(P)], P[(i + 2) % len(P)]
        for t in np.arange(n) / n:
            o.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return np.array(o)


def poly_sd(q, C, closed=True):
    """折れ線までの符号つき距離 (内側負) と弧長"""
    q = np.asarray(q, np.float32)
    A, B = C, np.roll(C, -1, 0)
    if not closed:
        A, B = A[:-1], B[:-1]
    L = np.linalg.norm(B - A, axis=1)
    s0 = np.concatenate([[0], np.cumsum(L)[:-1]])
    best, arc, ins = np.full(len(q), 1e9, np.float32), np.zeros(len(q), np.float32), np.zeros(len(q), bool)
    for a, b, l, s in zip(A, B, L, s0):
        d = (b - a) / max(l, 1e-9)
        r = q - a
        t = np.clip(r @ d, 0, l)
        e = np.hypot(r[:, 0] - t * d[0], r[:, 1] - t * d[1])
        k = e < best
        best[k], arc[k] = e[k], s + t[k]
        if closed:
            c = (a[1] > q[:, 1]) != (b[1] > q[:, 1])
            if c.any():
                ins[c] ^= q[c, 0] < (b[0] - a[0]) * (q[c, 1] - a[1]) / (b[1] - a[1]) + a[0]
    return (np.where(ins, -best, best) if closed else best), arc


class Paint:
    """色・粗さ・金属・高さ (cm) を層ごとに重ねる"""

    def __init__(self, n):
        self.c, self.r, self.m, self.h = np.zeros((n, 3), np.float32), np.full(n, .5, np.float32), np.zeros(n, np.float32), np.zeros(n, np.float32)
        self.cav = np.zeros(n, np.float32)

    def lay(self, w, color=None, rough=None, metal=None):
        w = np.clip(w, 0, 1).astype(np.float32)
        if color is not None:
            self.c += w[:, None] * (np.asarray(color, np.float32) - self.c)
        if rough is not None:
            self.r += w * (rough - self.r)
        if metal is not None:
            self.m += w * (metal - self.m)

    def stitch(self, d, t, w=None, pitch=.30, width=.052, color=(.30, .205, .105), depth=.012):
        """糸目: d=線からの距離, t=弧長。糸の両端は革に沈む"""
        f = (t / pitch) % 1.0
        on = ss(f, .06, .16) * (1 - ss(f, .70, .80))
        pr = np.clip(1 - (d / width) ** 2, 0, 1)
        g = np.ones_like(d) if w is None else w
        th = on * np.sqrt(pr) * g
        hole = np.exp(-((f - .90 + (f < .4)) / .10) ** 2) * np.exp(-(d / .05) ** 2) * g
        pull = np.exp(-(d / .11) ** 2) * g
        self.h += -.010 * pull + .022 * th * (1 + .25 * np.sin(t * 95 + d * 60)) - .02 * hole
        self.lay(ss(th, .15, .5), color, .72, 0)
        self.cav += .55 * hole + .18 * pull * (1 - ss(th, .1, .4))

    def seam(self, d, w=None, depth=.030, width=.035):
        g = np.ones_like(d) if w is None else w
        self.h += g * (-depth * np.exp(-(d / width) ** 2) + .010 * np.exp(-((np.abs(d) - .11) / .06) ** 2))
        self.cav += .75 * g * np.exp(-(d / (width * 1.1)) ** 2)


THREAD = (.27, .175, .085)


def paint(H, T):
    p = T.P - WRIST.astype(np.float32)                        # 中立姿勢の手座標
    n = len(p)
    S = Paint(n)
    hd = T.hand
    B0 = H.B0
    nv, nall = len(H.V), int(T.tv.max()) + 1
    pad = lambda a: np.concatenate([a, np.zeros((nall - nv,) + a.shape[1:])])
    zone = {k: T.at(pad(v)) for k, v in H.zone.items()}
    # --- 指ごとの座標: s=付け根からの長さ, fi=甲 0 度・橈側 +90・掌 180
    sf, fi, fw = np.zeros(n, np.float32), np.zeros(n, np.float32), np.zeros(n, np.float32)
    fid = np.full(n, -1)
    axd = []
    for j, f in enumerate("imrlt"):
        segs = ("pp", "dp") if f == "t" else ("pp", "mp", "dp")
        wz = sum(zone[f + s] for s in segs)
        R, t = B0[f + "pp"]
        q = (p - t) @ R
        axd.append(np.hypot(np.hypot(q[:, 1], q[:, 2]), np.minimum(q[:, 0] + 1.0, 0)))
        tot, S0, YY, ZZ, acc = 1e-9, 0, 0, 0, 0.0
        for s in segs:
            R, t = B0[f + s]
            q = (p - t) @ R
            ws = zone[f + s] + (1e-6 if s == "pp" else 0)
            S0, YY, ZZ, tot = S0 + ws * (q[:, 0] + acc), YY + ws * q[:, 1], ZZ + ws * q[:, 2], tot + ws
            acc += (THUMB_L[1] if f == "t" else PHA[f][("pp", "mp", "dp").index(s)])
        k = wz > np.maximum(fw, 1e-3)
        sf[k], fi[k], fid[k] = (S0 / tot)[k], np.degrees(np.arctan2(ZZ, -YY))[k], j
        fw = np.maximum(fw, wz)
    LT = {**{f: sum(PHA[f]) for f in FING}, "t": THUMB_L[1] + THUMB_L[2]}
    tot = np.array([LT[f] for f in "imrlt"])[np.maximum(fid, 0)]
    rad = np.array([1.0, 1.02, .97, .86, 1.05])[np.maximum(fid, 0)]
    af = np.abs(fi)
    ny = T.N[:, 1]
    dors = ss(-ny, -.15, .25)
    # --- 革のしぼとしわ
    ew = p.copy()
    ew += .10 * (np.stack([T.noise(p, 2.2, 2, s) for s in (3, 4, 5)], 1) - .5)
    f1, f2, ci = T.cells(5, 21)
    g1 = ss(f2 - f1, .0, .045)
    f1, f2, _ = T.cells(26, 22, ew)
    g2 = 1 - ss(f2 - f1, .0, .055)
    n1, n2, n3 = T.noise(p, .55, 4, 1), T.noise(p, 2.6, 4, 2), T.noise(p, 11., 3, 6)
    crk = np.random.default_rng(5).random(int(ci.max()) + 1).astype(np.float32)[ci]
    # --- 色の下地
    brown, four, black, suede, strap = (.074, .035, .0165), (.050, .024, .012), (.0225, .0165, .013), (.034, .024, .017), (.026, .0175, .012)
    S.lay(np.ones(n), brown, .50, 0)
    onf = hd & (fid >= 0) & (fw > .02)
    fq = ss(fw, .25, .8) * hd
    web = np.array([SWEB[f] for f in FING] + [.5])[np.maximum(fid, 0)]
    fs = fq * ss(sf, web * .55, web * .55 + .5)               # 指の側面の縫い目が始まる位置
    tipd = tot - 1.05 + .50 * (af / 62) ** 2                  # 指先の巻き込み
    A1, A2 = 60.0, 122.0
    dl1, dl2 = (af - A1) * D2R * rad, (af - A2) * D2R * rad
    dtip = sf - tipd
    palm_side = np.maximum(-ny * 0 + (ny > .12) * 1.0 * (1 - fq), 0)
    S.lay(fs * ss(dl1, -.01, .01), four, .56)
    S.lay(np.maximum(fs * ss(dl2, -.01, .01), palm_side * hd), black, .46)
    S.lay(fq * ss(dtip, -.01, .01), black, .44)
    # 甲の飾り縫い (3 本)
    for a, b in (("i", "m"), ("m", "r"), ("r", "l")):
        x0, z0 = np.array([3.1, 7.05]), np.array([.55 * (CMC[a][2] + CMC[b][2]) + .1, .5 * (MCP[a][2] + MCP[b][2])])
        zz = np.interp(p[:, 0], x0, z0)
        g = hd * dors * (1 - fq) * ss(p[:, 0], 3.0, 3.15) * (1 - ss(p[:, 0], 6.75, 6.9))
        d = p[:, 2] - zz
        S.h += .045 * g * np.exp(-(d / .10) ** 2)
        S.stitch(d - .17, p[:, 0], g, .22, .042, THREAD)
        S.cav += .35 * g * np.exp(-((d - .17) / .07) ** 2)
    # 指の側面: 2 本の縫い目
    g = fs * (1 - ss(dtip, -.12, 0))
    S.seam(dl1, g)
    S.stitch(dl1 + .13, sf, g, .23, .042, THREAD)
    S.seam(dl2, fs * (1 - ss(sf, tot - .6, tot - .3)))
    S.stitch(dl2 - .13, sf + .1, fs * (1 - ss(sf, tot - .7, tot - .4)), .23, .042, THREAD)
    g = fq * (af < A1 + 6)
    S.seam(dtip, g)
    S.stitch(dtip - .13, fi * D2R * rad, g, .23, .042, THREAD)
    # 第二関節: 蛇腹 + 爪側に小さなしわ
    j1 = np.array([PHA[f][0] for f in FING] + [THUMB_L[1]])[np.maximum(fid, 0)]
    j2 = np.array([PHA[f][0] + PHA[f][1] for f in FING] + [99])[np.maximum(fid, 0)]
    g = fq * (1 - ss(af, A1 - 13, A1 - 7))
    rb = ss(.78 - np.abs(sf - j1), 0, .10) * g
    S.lay(rb, (.021, .0155, .0125), .47)
    S.h += rb * (.050 * np.abs(np.cos((sf - j1) / .30 * np.pi)) ** .7 + .012)
    S.cav += .9 * rb * np.exp(-((((sf - j1) / .30 + .5) % 1 - 0) * ((((sf - j1) / .30 + .5) % 1) < .5) + (1 - ((sf - j1) / .30 + .5) % 1) * ((((sf - j1) / .30 + .5) % 1) >= .5)) ** 2 / .012)
    e = np.minimum(.78 - np.abs(sf - j1), (A1 - 10 - af) * D2R * rad)
    S.stitch(e + .085, np.where(.78 - np.abs(sf - j1) < (A1 - 10 - af) * D2R * rad, fi * D2R * rad, sf), g * (np.abs(e) < .3), .22, .040, THREAD)
    wob = .06 * (T.noise(p, 3.1, 2, 8) - .5)
    for c, amp in ((j2, 1.0), (j1, 1.0)):                     # 掌側の関節じわ / 甲側の爪関節じわ
        for o, a in ((-.13, .6), (.0, 1.0), (.16, .7)):
            d = sf - c - o - wob * 1.6 - .10 * np.cos(fi * D2R * 2)
            w = fq * np.exp(-(d / .038) ** 2) * a * amp * np.where(c == j1, ss(af, 95, 135), np.maximum(ss(af, 95, 135), .8 * (1 - ss(af, 25, 55))))
            S.h -= .026 * w
            S.cav += .5 * w
    # 母指の付け根をまわる縫い目
    Rm, tm = B0["tmc"]
    q = (p - tm) @ Rm
    wt = T.at(pad(H.W[:, BI["tmc"]] + H.W[:, BI["tpp"]] + H.W[:, BI["tdp"]]))
    tb = q[:, 0] - (2.95 + .55 * np.cos(np.arctan2(q[:, 1], -q[:, 2]) + .4))
    g = hd * ss(wt, .45, .6) * (np.hypot(q[:, 1], q[:, 2]) < 2.6)
    S.lay(g * ss(tb, -.01, .01) * (ny < .45) * (1 - fq), brown, .50)
    S.seam(tb, g)
    S.stitch(tb - .14, np.arctan2(q[:, 1], q[:, 2]) * 1.6, g, .25, .044, THREAD)
    # --- 掌の補強革 (スエード), 示指との股の三日月
    xz = p[:, [0, 2]]
    palm = hd * ss(ny, .02, .22) * (1 - fq)
    C1 = spline([(2.3, -3.1), (4.6, -4.05), (6.6, -4.1), (7.75, -2.9), (8.35, -1.0), (8.5, .8), (8.2, 2.35), (6.9, 2.15), (6.2, .75), (5.0, -.15), (3.3, -.55), (2.2, -1.5)])
    d, t = poly_sd(xz, C1)
    w = palm * ss(-d, -.008, .012)
    S.lay(w, suede, .74)
    S.h += .055 * palm * ss(-d, -.03, .03)
    S.cav += .8 * palm * np.exp(-((d - .03) / .035) ** 2)
    S.stitch(d + .14, t, palm, .27, .046, THREAD)
    S.stitch(d + .32, t + .13, palm, .27, .046, THREAD)
    C3 = np.array([4.6, .45, 3.65], np.float32)
    dr = np.linalg.norm((p - C3) * np.array([.86, 1, 1]), axis=1) - 1.95
    g = hd * (1 - ss(zone["tpp"] + zone["tdp"], .3, .5)) * (1 - ss(zone["ipp"], .4, .7)) * (p[:, 2] > 1.6)
    S.lay(g * ss(-dr, -.008, .012), suede, .72)
    S.h += .05 * g * ss(-dr, -.03, .03)
    S.cav += .7 * g * np.exp(-((dr - .03) / .035) ** 2)
    S.stitch(dr + .14, np.arctan2(p[:, 1] - C3[1], p[:, 0] - C3[0]) * 1.95, g, .27, .046, THREAD)
    # --- 拳の当て革
    d = pad_sd(p)
    g = hd * dors * (1 - ss(fq, .85, .98))
    S.lay(g * ss(-d, -.008, .012), (.0205, .0150, .0125), .43)
    S.h += .06 * g * ss(-d, -.03, .03)
    S.cav += .8 * g * np.exp(-((d - .03) / .04) ** 2)
    ang = np.where(np.abs(p[:, 2] + .7) > 3.2, p[:, 0], p[:, 2])
    S.stitch(d + .13, ang, g, .25, .046, THREAD)
    S.stitch(d + .30, ang + .12, g, .25, .046, THREAD)
    ins = ss(-d, .36, .42) * g
    for z in KN_Z:
        dz = p[:, 2] - z
        S.h += .07 * ins * (1 - np.exp(-(dz / .22) ** 2)) * (1 / 3)
        S.stitch(dz, p[:, 0], ins, .23, .040, THREAD)
        S.cav += .5 * ins * np.exp(-(dz / .08) ** 2)
    # --- 手首: 細かい寄せひだ, ベルト, 真鍮ボタン
    g = hd * (1 - fq) * ss(p[:, 0], 1.95, 2.1) * (1 - ss(p[:, 0], 2.5, 3.6))
    wv = np.sin(p[:, 2] * 12.5 + 3 * T.noise(p, .8, 2, 9) + p[:, 0] * .6)
    S.h += .030 * g * wv * dors
    S.cav += .28 * g * ss(-wv, .2, 1.) * dors
    d = np.abs(p[:, 0] - 1.35) - .56
    S.lay(hd * ss(-d, -.008, .012), strap, .44)
    S.h += .06 * hd * ss(-d, -.03, .03)
    S.cav += .8 * hd * np.exp(-((d - .035) / .045) ** 2)
    S.stitch(d + .11, np.arctan2(p[:, 1], p[:, 2]) * 2.7, hd * 1.0, .25, .044, THREAD)
    flap = p[:, 2] - (-1.35 + .5 * ((p[:, 0] - 1.35) / .56) ** 2)   # ベルトの先端
    g = hd * dors * (d < 0)
    S.h += .05 * g * ss(flap, -.02, .02)
    S.cav += .9 * g * np.exp(-((flap + .035) / .05) ** 2)
    S.stitch(flap - .13, p[:, 0], g, .22, .044, THREAD)
    r = np.hypot(p[:, 0] - 1.35, p[:, 2] + .55)
    g = hd * dors
    S.lay(g * ss(.42 - r, -.01, .01), (.52, .335, .135), .34, 1)
    S.h += g * ss(.42 - r, -.02, .02) * (.03 + .045 * np.sqrt(np.clip(1 - (r / .44) ** 2, 0, 1))) - .02 * g * np.exp(-((r - .27) / .035) ** 2) - .03 * g * np.exp(-((r - .46) / .05) ** 2)
    S.cav += .6 * g * np.exp(-((r - .47) / .05) ** 2) + .35 * g * np.exp(-((r - .27) / .04) ** 2)
    # --- 革のしぼ・使用感
    lea = hd * (1 - S.m)
    thr = ss(S.c[:, 0], .16, .22)
    lth = lea * (1 - thr)
    sue = lth * ss(S.r, .62, .72)
    S.h += lth * ((.0042 * g1 + .0045 * (crk - .5) * g1) * (1 - sue) - .0065 * g2 * (.2 + 1.3 * ss(n1, .38, .62)) + .030 * (n2 - .5) + .05 * (n1 - .5)) + sue * .010 * (n3 - .5)
    S.cav += lth * (.20 * (1 - g1) * (1 - .6 * sue) + .13 * g2 * (.2 + 1.3 * ss(n1, .38, .62)))
    cur = T.at(pad(np.einsum("ij,ij->i", H.V - H.L @ H.V, vnormals(H.V, H.Q))))
    wr = ss(cur, .035, .13) * .8 + ss(sf - tot, -1.1, -.2) * fq * .8 + .35 * (S.h - .03 > .02)
    wr = np.clip(wr * (.35 + 1.3 * ss(n2 + .25 * (n3 - .5), .42, .66)), 0, 1) * lth
    S.c *= (.72 + .62 * n1 + .22 * (n3 - .5))[:, None] ** lth[:, None]
    S.lay(wr * .55, np.minimum(S.c * 2.1 + np.array([.020, .012, .007]), .30), None)
    S.r += lth * (.14 * (n2 - .5) + .10 * (n3 - .5)) - .10 * wr * (1 - sue)
    dust = lth * ss(n1 + .5 * (n2 - .5), .52, .74) * .16
    S.lay(dust, (.115, .092, .066), .72)
    S.c[hd] *= (1 - .75 * np.clip(S.cav[hd], 0, 1))[:, None]
    S.r[hd] += .16 * np.clip(S.cav[hd], 0, 1)
    # --- 袖: 蝋引き帆布
    sl = (~hd) & (~T.cap)
    x = T.P[:, 0]
    by, bz = sleeve_axes(x)
    a = np.degrees(np.arctan2(-(T.P[:, 1] - WRIST[1]) / by, (T.P[:, 2] - WRIST[2]) / bz)) % 360
    U = a * D2R * 3.75
    inner = np.clip((x > -7.72) * 1.0, 0, 1) * 0
    pr = .088
    cu, cv = np.cos(np.pi * U / pr), np.cos(np.pi * x / pr)
    chk = (np.floor(U / pr + .5) + np.floor(x / pr + .5)) % 2
    weave = np.where(chk > .5, np.abs(cu) ** .6, np.abs(cv) ** .6) * (.55 + .45 * np.where(chk > .5, np.abs(cv), np.abs(cu)))
    slub = T.noise(np.stack([U * 9, x * .5, x * 0], 1), 1., 2, 3) * .5 + T.noise(np.stack([U * .5, x * 9, x * 0], 1), 1., 2, 4) * .5
    o1, o2 = T.noise(T.P, .35, 4, 12), T.noise(T.P, 1.7, 4, 13)
    oc = np.array([.098, .088, .050], np.float32) * (.66 + .75 * o1)[:, None] * (.80 + .4 * slub)[:, None] * (.70 + .30 * weave)[:, None]
    K = Paint(n)
    K.c, K.r = oc.astype(np.float32), (.80 - .10 * o2).astype(np.float32)
    K.h = (.0075 * weave + .010 * (slub - .5) + .02 * (o2 - .5)).astype(np.float32)
    TH2 = (.24, .19, .105)
    for xx in (-8.05, -8.32, -9.42, -9.66):
        K.stitch(x - xx, U, None, .26, .046, TH2)
    K.h += .03 * ss(x, -9.86, -9.80)
    K.cav += .7 * np.exp(-((x + 9.88) / .05) ** 2)
    j0 = 21 * 360 / SN
    da = (a - j0 - 9 + 180) % 360 - 180                       # 脇の折り伏せ縫い
    dc = da * D2R * 3.75
    K.h += .035 * ss(.36 - np.abs(dc), -.02, .02) * (x < -9.9)
    for o in (-.24, .24):
        K.stitch(dc - o, x, (x < -9.95) * 1.0, .26, .046, TH2)
    K.cav += .5 * np.exp(-((np.abs(dc) - .39) / .05) ** 2) * (x < -9.9)
    r = np.hypot(x + 8.87, (a - 148) * D2R * 3.75)            # 袖口のボタン (水牛角)
    hole = np.minimum.reduce([np.hypot(x + 8.87 - i, (a - 148) * D2R * 3.75 - j) for i in (-.11, .11) for j in (-.11, .11)])
    K.lay(ss(.52 - r, -.01, .01), np.stack([np.full(n, .035), np.full(n, .024), np.full(n, .016)], 1) * (.6 + 1.2 * o2)[:, None], .34)
    K.h += ss(.52 - r, -.02, .02) * (.10 + .03 * np.exp(-((r - .43) / .07) ** 2)) - .08 * ss(.055 - hole, -.01, .01)
    K.cav += .8 * np.exp(-((r - .57) / .06) ** 2) + ss(.055 - hole, -.01, .01)
    fold = T.at(np.concatenate([np.zeros(nv), sleeve_vert_disp()]))
    fray = ss(x, -7.98, -7.74) * (.4 + .9 * o2)
    vol = .16 * ss(np.abs((a - 270 + 180) % 360 - 180), 40, 24)
    ridge = ss(fold - vol, .04, .17) * (.25 + .9 * ss(o2 + .35 * (slub - .5), .30, .75))
    K.lay(np.clip(np.maximum(fray, .32 * ridge), 0, .8), (.205, .180, .118), .86)
    K.c *= (1 - .55 * ss(-fold, .02, .14))[:, None]
    K.lay(ss(o1 + .35 * (o2 - .5), .60, .78) * .35, (.045, .038, .026), .70)
    K.c *= (1 - .7 * np.clip(K.cav, 0, 1))[:, None]
    for A, Bk in ((S.c, K.c), (S.r, K.r), (S.m, K.m), (S.h, K.h), (S.cav, K.cav)):
        A[~hd] = Bk[~hd]
    S.c[T.cap], S.r[T.cap], S.h[T.cap] = (.01, .009, .008), .9, 0
    return S


def sleeve_vert_disp():
    x0, _ = SLEEVE
    V, _, _, R = build_sleeve()
    a = np.arange(SN) * 360 / SN
    return np.concatenate([sleeve_disp(np.full(SN, x), a) * f for x, i, f in R] + [np.zeros(2)])


def vertex_occ(ob, dist=.035, rays=64):
    from mathutils import Vector
    from mathutils.bvhtree import BVHTree
    me = ob.data
    t = BVHTree.FromPolygons([v.co for v in me.vertices], [tuple(p.vertices) for p in me.polygons])
    d = np.random.default_rng(3).normal(size=(rays, 3))
    d /= np.linalg.norm(d, axis=1, keepdims=True)
    o = np.ones(len(me.vertices))
    for v in me.vertices:
        nn = np.array(v.normal)
        s = tt = 0.0
        for r in d:
            c = float(r @ nn)
            r = r if c > 0 else -r
            c = abs(c)
            tt += c
            h = t.ray_cast(v.co + v.normal * 3e-4, Vector(r), dist)
            if h[0] is not None:
                s += c * (1 - h[3] / dist)
        o[v.index] = 1 - s / tt
    return o


def srgb(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= .0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - .055)


def write_tex(T, S, occ, name="Hand"):
    from PIL import Image
    from twlib.paths import TEX
    h = T.img(S.h)
    P = T.img(T.P)
    m = T.mask
    # 片側差分を有効画素どうしだけで取り, 画素の実寸 (cm) で割って傾きにする
    def slope(ax):
        f = lambda a, k: np.roll(a, k, ax)
        ok1, ok2 = m & f(m, -1), m & f(m, 1)
        d1, d2 = f(h, -1) - h, h - f(h, 1)
        l1, l2 = np.linalg.norm(f(P, -1) - P, axis=2), np.linalg.norm(P - f(P, 1), axis=2)
        ok1 &= l1 < .2
        ok2 &= l2 < .2
        return (d1 * ok1 + d2 * ok2) / np.maximum(l1 * ok1 + l2 * ok2, 1e-4)
    sx, sy = slope(1), slope(0)                               # 行は v の小さいほうから
    N = np.stack([-sx, -sy, np.ones_like(sx)], -1)
    N /= np.linalg.norm(N, axis=2, keepdims=True)
    N[..., 1] *= -1                                           # DirectX
    ao = T.img(np.clip(.25 + .75 * occ, 0, 1) * (1 - .55 * np.clip(S.cav, 0, 1)))
    out = dict(BC=srgb(T.img(S.c)), N=N * .5 + .5, ORM=np.stack([ao, T.img(np.clip(S.r, .22, .95)), T.img(S.m)], -1))
    for k, im in out.items():
        im = (np.clip(T.dilate(im), 0, 1) * 255 + .5).astype(np.uint8)[::-1]
        Image.fromarray(im).save(TEX / f"T_{name}_{k}.jpg", quality=95, subsampling=0)
    print("tex", name, T.size, flush=True)


# ================================================================ 書き出し
ORDER = ("Curl0", "Curl1", "Curl2", "Curl3", "Curl4", "Grip_T0", "Grip_T1", "Grip_T2", "Fore", "Mag", "Pinch", "Climb")


def make_all(size=2048, names=ORDER, texture=True):
    """全姿勢のオブジェクト {姿勢: 右手} と HANDS.json の中身を返す"""
    from mathutils import Matrix
    from twlib import geo, mats, ue_loc, ue_quat
    H = Hand(bulge)
    ob, V, F, nh, ns = base_mesh(H)
    if texture:
        t0 = time.time()
        T = Tex(ob, H, V, nh, ns, size)
        S = paint(H, T)
        write_tex(T, S, T.at(vertex_occ(ob)))
        print("texel %.1f px/cm  fill %.2f  %.0fs" % (math.sqrt(T.hand.sum() / _area(ob, 0, nh)), T.mask.mean(), time.time() - t0), flush=True)
    mat = mats.tex_mat("MI_Hand", "Hand", vcol=False)
    V2 = V[len(H.V):]
    out, js = {}, {}
    for k in names:
        P, q, (RF, tr) = posed(H, k, V2)
        o = geo.dup(ob, f"SM_Hand_R_{k}")
        o.data.vertices.foreach_set("co", (P / 100).ravel())
        o.data.update()
        o.data.shade_smooth()
        for e in o.data.edges:
            e.use_seam = False
        mats.assign(o, mat)
        out[k] = o
        qt = Matrix(RF.tolist()).to_quaternion()
        e = {"mesh_R": f"SM_Hand_R_{k}", "mesh_L": f"SM_Hand_L_{k}", "forearm_loc_R": ue_loc(tr / 100), "forearm_quat_R": ue_quat(qt),
             "forearm_loc_L": ue_loc(tr * np.array([1, -1, 1]) / 100)}
        qt2 = qt.copy()
        qt2.x, qt2.z = -qt.x, -qt.z
        e["forearm_quat_L"] = ue_quat(qt2)
        c = q.get("C")
        if k.startswith("Grip"):
            e["object"] = {"kind": "grip", "center_R": [0, 0, 0], "axis": [-.309, 0, -.951], "trigger_pull": {"Grip_T0": -1, "Grip_T1": 0, "Grip_T2": 1}[k]}
        elif k == "Fore":
            e["object"] = {"kind": "handguard", "center_R": [0, 0, 0], "axis": [1, 0, 0], "diameter": 5.0}
        elif k == "Mag":
            e["object"] = {"kind": "magazine", "center_R": ue_loc(c / 100), "axis": [1, 0, 0], "front": ue_loc((0, -.01, 0)), "size": [12, 6, 2.4], "note": "center=base plate, axis=towards feed lips, front=bullet side"}
        elif k == "Pinch":
            e["object"] = {"kind": "cylinder", "center_R": ue_loc(c / 100), "axis": [1, 0, 0], "diameter": 2.0}
        elif k == "Climb":
            e["object"] = {"kind": "ledge", "edge_R": ue_loc((c[0] / 100, c[1] / 100, 0)), "top_normal": [1, 0, 0], "wall_normal": ue_loc((0, -.01, 0))}
        js[k] = e
    geo.link(ob).hide_render = True
    return H, ob, out, {"id": "HANDS", "display_ja": "革手袋", "tex": "T_Hand", "slot": "MI_Hand", "sleeve_x": [-24.0, -7.7],
                        "gauntlet_note": "籠手 SM_LG2_*_{R,L} は手と同じ原点に置き, forearm_loc / forearm_quat を掛ける", "poses": js}


def _area(ob, a, b):
    return sum(p.area for p in ob.data.polygons if a <= p.index < b) * 1e4


def load_p9():
    """実物の P9 (あれば) を握り規格の位置に読み込む"""
    import bpy
    from twlib import geo, mats
    from twlib.paths import DATA, MESH
    f = DATA / "weapons" / "P9.json"
    if not f.exists():
        return None
    d = json.loads(f.read_text())
    at, res = {}, []
    for p in d["parts"]:
        fb = MESH / f"{p['mesh']}.fbx"
        if not fb.exists():
            continue
        a = np.array(p["attach"], float) + (at.get(p["parent"], 0) if p["parent"] else 0)
        at[p["name"]] = a
        old = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=str(fb))
        for o in [o for o in bpy.data.objects if o not in old]:
            if o.name.startswith("UCX"):
                bpy.data.objects.remove(o)
                continue
            geo.bake_transform(o)
            o.data.transform(__import__("mathutils").Matrix.Translation((a[0] / 100, -a[1] / 100, a[2] / 100)))
            mats.assign(o, mats.tex_mat("PV_P9", "P9", vcol=False) if mats.find_tex("T_P9_BC") else mats.flat_mat("PV_P9", (.05, .05, .055), .4, .6))
            o["part"] = p["name"]
            res.append(o)
    return res


def sheet(out, name="hands", samples=20):
    """姿勢の一覧。1 回の撮影に複数の手を並べて時間を節約する"""
    from mathutils import Matrix
    from twlib import dup, flat_mat, contact, studio, bake_transform, join
    p9 = load_p9()
    pics = []

    def grid(keys, rot, tag, res, extra=None, cols=3):
        import bpy
        objs = []
        for o in bpy.data.objects:
            if o.type == "MESH":
                o.hide_render = True
        for i, k in enumerate(keys):
            g = [out[k]] + ((extra or {}).get(k) or [])
            for o in g:
                c = dup(o, f"pv_{tag}_{i}")
                c.hide_render = False
                bake_transform(c)
                c.data.transform(Matrix.Translation(((i % cols) * .34, 0, -(i // cols) * .20)) @ Matrix(rot).to_4x4())
                objs.append(c)
        bpy.context.view_layer.update()                       # bound_box を新しい頂点に合わせる
        r = studio(objs, f"{name}_{tag}", ("side",), res=res, samples=samples, fill=1.02)
        for o in objs:
            bpy.data.objects.remove(o)
        return r
    I = ((1, 0, 0), (0, 1, 0), (0, 0, 1))
    F = ((-1, 0, 0), (0, -1, 0), (0, 0, 1))
    pics += grid(("Curl0", "Curl2", "Curl4", "Mag", "Pinch", "Climb"), I, "back", (1200, 480))
    pics += grid(("Curl0", "Curl2", "Curl4", "Mag", "Pinch", "Climb"), F, "palm", (1200, 480))
    if p9:
        ex = {k: p9 for k in ("Grip_T0", "Grip_T1", "Grip_T2")}
        pics += grid(("Grip_T0", "Grip_T1", "Grip_T2"), I, "gripR", (1200, 330), ex)
        pics += grid(("Grip_T0", "Grip_T1", "Grip_T2"), F, "gripL", (1200, 330), ex)
    return contact(pics, f"{name}_sheet.png", cols=1, width=1200)


def main():
    from twlib import check_solid, export_fbx, mirror_y, reimport_check, reset, tris, write_json
    a = sys.argv[1:]
    if "--solve" in a:
        for k, q in solve_all().items():
            print("    %r: dict(%s)," % (k, ", ".join("%s=%s" % (n, np.round(v, 2).tolist()) for n, v in q.items())))
        return
    pv = "--preview" in a
    only = a[a.index("--only") + 1].split(",") if "--only" in a else None
    reset(1)
    names = [k for k in ORDER if only is None or k in only]
    H, base, out, js = make_all(1024 if pv else 2048, names, texture="--no-tex" not in a)
    print("solid", check_solid(out[names[0]]), "tris", tris(out[names[0]]))
    if not pv:
        for k, o in out.items():
            i = export_fbx(o)
            l = mirror_y(o, f"SM_Hand_L_{k}")
            export_fbx(l)
            print(k, i["tris"], i["size_cm"], i["slots"])
        if only is None:
            write_json("HANDS.json", js)
        print(reimport_check(f"SM_Hand_R_{names[0]}"), reimport_check(f"SM_Hand_L_{names[0]}"))
    if "--no-shots" not in a:
        print(sheet(out))


if __name__ == "__main__":
    main()
