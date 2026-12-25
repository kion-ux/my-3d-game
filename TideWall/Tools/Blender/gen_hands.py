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
