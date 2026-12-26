"""K1 RIGGER (固定刃) + 鞘 / K2 GAFF (鉤爪) / G3 SURGE (圧力手榴弾)

  python gen_blades.py               全出力を作り直す
  python gen_blades.py --preview     低解像度の確認だけ(書き出しなし)
  python gen_blades.py --only k1     k1 / k2 / g3 のどれかだけ
  python gen_blades.py --reuse       既存テクスチャのままメッシュと JSON だけ

直立座標 (x = 刃/指の側, y = 左, z = 親指側へ伸びる握り軸) を cm で組み、ベイク後に握り軸の 18 度へ傾ける。
原点 O = 中指が巻く位置。
"""
import argparse
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402
from mathutils.kdtree import KDTree  # noqa: E402

from twlib import *  # noqa: E402,F401,F403
from twlib import mats  # noqa: E402
from gen_r44 import (AX_S, AX_U, CM, HX, K, TAU, bool_, cm3, draw_mark, finish_set, gp, lerp_table, loft, mark_img, oct_hull, part, pillow,  # noqa: E402
                     rrect, screw, spline, stamp_img, to_m, ue)

LEAN = Matrix(((AX_U.x, 0, AX_S.x, 0), (0, 1, 0, 0), (AX_U.z, 0, AX_S.z, 0), (0, 0, 0, 1)))   # 直立座標 → 武器座標


# ================================================================ 刃
def blade_loft(st, M, z_flat):
    """断面の列から刃を張る。st の各行:
    (峰(x,z), 刃先(x,z), 厚み, 峰厚, 樋の深さ, 樋の半幅, 樋の中心(峰からの割合), 研ぎ進み 0..1)
    返り値 (物体, くっきり残す稜線の点列)"""
    rings, nst = [], len(st)
    for S, E_, t, ts, fd, fw, fc, gr in st:
        S, E_ = Vector((S[0], 0, S[1])), Vector((E_[0], 0, E_[1]))
        L = max((E_ - S).length, 1e-3)
        h, hs, c = t / 2, ts / 2, min(0.035, ts * 0.3, L * 0.05)
        sw = c / L + (0.30 - c / L) * min(1.0, max(0.0, (t - ts) / max(t * 0.8, 1e-6)))
        g0 = 0.47
        w = min(fw / L, (g0 - 0.05) / 2)
        sw = min(sw, fc - w - 0.012) if fd > 1e-4 else min(sw, 0.31)
        eb = 1 - min(0.105 / L, 0.3)
        a = [(0.0, hs - c), (min(c / L, sw * 0.5), hs), (sw, h)]
        if fd > 1e-4:
            a += [(fc + w * q, h - fd * (1 - q * q)) for q in (-1, -0.55, 0, 0.55, 1)]
        else:                                                                # 樋なし: 面を等分するだけ
            a += [(sw + (g0 - sw) * q / 6, h) for q in range(1, 6)]
        a += [(g0, h), (eb, h + (min(0.034, h * 0.5) - h) * gr), (1.0, (h - c) + (0.0018 - (h - c)) * gr)]
        d = E_ - S
        rings.append([S + d * f + Vector((0, y, 0)) for f, y in a] + [S + d * f + Vector((0, -y, 0)) for f, y in reversed(a)])
    ob = loft(rings, "blade", M["flat"])
    me = ob.data
    n = len(rings[0])
    idx, uniq = {"flat": 0}, [M["flat"]]
    for k in ("fuller", "bevel", "edge"):                                    # 同じ材質を二重に積まない (ブーリアンで番号がずれる)
        if M[k] not in uniq:
            uniq.append(M[k])
            me.materials.append(M[k])
        idx[k] = uniq.index(M[k])
    spans = ["flat"] * 3 + ["fuller"] * 4 + ["flat", "bevel", "edge"]
    spans = spans + ["edge"] + spans[::-1] + ["flat"]
    fi = 0
    for j in range(nst - 1):
        for i in range(n):
            s = spans[i]
            if s == "fuller" and st[j][4] + st[j + 1][4] < 1e-4:
                s = "flat"
            if s in ("edge", "bevel") and st[j][7] + st[j + 1][7] < 1.2:
                s = "flat" if st[j + 1][7] < 0.05 else ("bevel" if s == "bevel" else "flat")
            me.polygons[fi].material_index = idx[s]
            fi += 1
    lines = []
    for i in (2, 3, 7, 8, 9):
        for m in (i, n - 1 - i):
            lines.append([r[m].copy() for r in rings])
    return ob, lines


def crisp(ob, lines, angle=35.0):
    """浅い角度の研ぎ線も硬い稜線として残し、面積加重法線をかけ直す (m 単位の物体へ)"""
    smooth(ob, angle, weighted=False)
    me = ob.data
    kd = KDTree(sum(len(q) for q in lines))
    tag, c = [], 0
    for li, ln in enumerate(lines):
        for si, p in enumerate(ln):
            kd.insert(p * CM, c)
            tag.append((li, si))
            c += 1
    kd.balance()
    near = [[tag[i] for _, i, d in kd.find_range(v.co, 2e-5)] for v in me.vertices]
    at = me.attributes.get("sharp_edge") or me.attributes.new("sharp_edge", "BOOLEAN", "EDGE")
    for e in me.edges:
        a, b = near[e.vertices[0]], near[e.vertices[1]]
        if any(p[0] == q[0] and abs(p[1] - q[1]) == 1 for p in a for q in b):
            at.data[e.index].value = True
    m = ob.modifiers.new("wn", "WEIGHTED_NORMAL")
    m.keep_sharp, m.weight = True, 50
    return apply_all(ob)


def scale_loft(bt, ft, zs, y0, y1, r, sg, mat, end=(0.0, 0.0), n=4):
    """握りの片側の板。z ごとの断面 (内側は平ら、外側の二角だけ丸い) を積む。end = 下端・上端の落とし半径"""
    rings = []
    for z in zs:
        xb, xf, e = lerp_table(z, bt), lerp_table(z, ft), 1.0
        for d, q in ((z - zs[0], end[0]), (zs[-1] - z, end[1])):
            if q > 0 and d < q:
                e = min(e, 0.16 + 0.84 * math.sqrt(max(0.0, 1 - (1 - d / q) ** 2)))
        h = (y1 - y0) * e
        q = min(r, h * 0.98)
        a = [(xb, y0)] + [(xb + r * (1 - math.cos(t)), y0 + h - q + q * math.sin(t)) for t in np.linspace(0, math.pi / 2, n + 1)]
        a += [(xf - r * (1 - math.cos(t)), y0 + h - q + q * math.sin(t)) for t in np.linspace(math.pi / 2, 0, n + 1)] + [(xf, y0)]
        rings.append([Vector((x, sg * y, z)) for x, y in a])
    return clean(loft(rings, "scale", mat), 2e-4)


def z_table(pts, n=3):
    """(x, z) の制御点 → 滑らかな [(z, x)] 表"""
    t = [(p.z, p.x) for p in spline([(x, 0, z) for x, z in pts], n)]
    return sorted(t)


def lean(ob):
    ob.data.transform(LEAN)
    ob.data.update()
    return ob


# ================================================================ 材質の素
def hair(g, k, th, seed, thr=0.64, fine=2600, long=45, w=0.03):
    """任意方向の細い擦り傷 (xz 平面内の角度 th 度)"""
    c, s = math.cos(math.radians(th)), math.sin(math.radians(th))
    a = g.add(g.mul(k.x, c), g.mul(k.z, s))
    b = g.sub(g.mul(k.z, c), g.mul(k.x, s))
    n = g.noise(k.vec(g.add(g.mul(a, long), seed), g.mul(b, fine), g.add(g.mul(k.y, fine * 0.3), seed * 3)), 1.0, 2, 0.6)
    return g.ramp(n, thr, thr + w)


def steel_like(g, k, lo, hi, r0, r1, lines, line_h, marks=None, scr=(), wear=0.42, wear_col=(0.64, 0.63, 0.61), dent=0.0, grime=0.9, wr=0.0005, scr_c=0.30, mark_col=(0.05, 0.045, 0.04)):
    n = g.noise(g.pos(150), 1.0, 6, 0.6)
    n2 = g.noise(g.pos(38), 1.0, 4)
    c = g.mix(lo, hi, g.add(g.mul(n, 0.55), g.mul(lines, 0.45)))
    r = g.add(g.lerp(r0, r1, n), g.mul(g.sub(lines, 0.5), 0.10))
    h = g.mul(lines, line_h)
    for s, dep in scr:
        c = g.mix(c, wear_col, g.mul(s, scr_c))
        r = g.lerp(r, 0.24, g.mul(s, 0.45))
        h = g.sub(h, g.mul(s, dep))
    if dent:
        v = g.ramp(g.voronoi(g.pos(620), 1.0), 0.05, 0.42)
        h = g.add(h, g.mul(v, dent))
        r = g.add(r, g.mul(g.sub(1.0, v), 0.10))
    smear = g.ramp(g.noise(g.pos(85, (3, 1, 7)), 1.0, 7, 0.62, 1.2), 0.52, 0.74)
    r = g.add(r, g.mul(smear, 0.06))
    w = g.wear(wr, wear)
    c = g.mix(c, wear_col, g.mul(w, 0.8))
    r = g.lerp(r, 0.22, g.mul(w, 0.7))
    gr = g.mul(g.mul(g.ramp(g.ao(0.0025, 2), 0.42, 0.88, 1.0, 0.0), g.lerp(0.5, 1.0, n2)), grime)
    c = g.mix(c, (0.075, 0.055, 0.040), g.mul(gr, 0.65))
    r = g.lerp(r, 0.66, g.mul(gr, 0.7))
    m = g.sub(1.0, g.mul(gr, 0.4))
    if marks is not None:
        c = g.mix(c, mark_col, g.mul(marks, 0.85))
        r = g.lerp(r, 0.60, marks)
        h = g.sub(h, g.mul(marks, 7.0))
    return dict(base=c, rough=g.math("MAXIMUM", r, 0.14), metal=m, normal=g.bump(h, HX, 1.0, g.round_edges(0.0003)))


def stamps(g, items):
    """[(画像, (x,y,z)cm, 右, 上, (幅,高)cm, 面)] をまとめて 1 枚のマスクにする"""
    out = None
    for im, o, u, v, sz, n in items:
        t = g.stamp(im, cm3(*o), u, v, (sz[0] * CM, sz[1] * CM), n)
        out = t if out is None else g.max(out, t)
    return out


def side_text(img_asp, x, y, z, h, along_z=True):
    """刃の両面 / 片面に置く文字。along_z: 文字列が握り軸方向に流れる。左面(+y)は切先側へ、右面も切先側へ読む"""
    im, asp = img_asp
    s = 1 if y > 0 else -1
    if along_z:                                                              # 右方向 = +z
        return (im, (x, y, z), (0, 0, 1), (s, 0, 0), (h * asp, h), (0, s, 0))
    return (im, (x, y, z), (-s, 0, 0), (0, 0, 1), (h * asp, h), (0, s, 0))


# ================================================================ K1 RIGGER
K1_TIP = (0.55, 20.30)
K1_SPINE = [(4.0, -1.55), (13.6, -1.50), (14.9, -1.15), (16.4, -0.70), (18.0, -0.21), (19.4, 0.25), (20.3, 0.55)]
K1_EDGE = [(4.0, 1.34), (5.60, 1.34), (6.1, 1.60), (9.0, 1.60), (12.0, 1.66), (14.4, 1.70), (15.6, 1.68), (16.6, 1.59), (17.5, 1.44), (18.4, 1.20), (19.2, 0.96), (19.8, 0.755), (20.3, 0.55)]
K1_PLUNGE = (6.05, 6.95)


def k1_blade(M):
    zs = [4.0, 5.55, 5.80, 6.05, 6.18, 6.34, 6.52, 6.72, 6.95, 7.3, 8.6, 10.2, 11.6, 12.2, 12.6, 12.9, 13.2, 13.55, 13.75, 14.05, 14.5, 15.0, 15.6, 16.2, 16.8, 17.4, 18.0, 18.6, 19.1, 19.55, 19.9, 20.14, 20.28]
    st = []
    for z in zs:
        t = lerp_table(z, [(4, 0.46), (13.6, 0.41), (17, 0.33), (19.4, 0.17), (20.3, 0.03)])
        ts = min(t, lerp_table(z, [(13.55, 0.41), (14.5, 0.13), (20.3, 0.02)])) if z > 13.55 else t
        k = lerp_table(z, [(6.18, 0), (6.34, 0.45), (6.52, 0.8), (6.95, 1), (12.2, 1), (12.6, 0.8), (12.9, 0.45), (13.2, 0)])
        g = lerp_table(z, [(6.05, 0), (6.18, 0.10), (6.34, 0.36), (6.52, 0.66), (6.72, 0.90), (6.95, 1)])
        xs, xe = lerp_table(z, K1_SPINE), lerp_table(z, K1_EDGE)
        st.append(((xs, z), (xe, z), t, ts, 0.10 * k, 0.09 + 0.20 * k, (-0.72 - xs) / max(xe - xs, 0.4) if z < 14 else 0.33, g))
    b, lines = blade_loft(st, M, 6)
    c = [cyl(0.27, 2, (1.62, 0, 5.72), "Y", 18, mat=M["fuller"])]                                              # 刃元の逃げ
    # 峰の切り欠き: 索やシャックルのピンを掛ける
    c.append(plate(rounded([(-2.2, 8.05), (-1.18, 8.30), (-1.18, 8.86), (-2.2, 9.15)], [0, 0.24, 0.24, 0], 4), 2, mat=M["fuller"]))
    c += [cyl(0.055, 2, (-1.575, 0, 4.72 + 0.21 * i), "Y", 8, mat=M["flat"]) for i in range(7)]                 # 親指の滑り止め
    bool_(b, c)
    return b, lines


K1_F = [(1.42, 3.72), (1.36, 2.9), (1.52, 1.3), (1.48, -0.8), (1.56, -3.0), (1.44, -5.1), (1.58, -6.5), (1.62, -6.95)]
K1_B = [(-1.40, 3.72), (-1.36, 2.7), (-1.50, 0.6), (-1.55, -2.2), (-1.44, -5.0), (-1.56, -6.5), (-1.60, -6.95)]


def k1_outline(d=0.0):
    f, b = K1_F, K1_B
    F = [(p.x - d, p.z) for p in spline([(x, 0, z) for x, z in f], 2)]
    B = [(p.x + d, p.z) for p in spline([(x, 0, z) for x, z in b], 2)]
    return B + F[::-1]


K1_RIV = ((0.0, 2.15), (0.0, -1.45), (0.0, -5.05))


def twist_cord(path, r, turns, mat, n=5, rs=0.62):
    """2 本撚りの細索"""
    P = [Vector(p) for p in path]
    m = len(P)
    out = []
    for s in (0, 1):
        q = []
        for i, p in enumerate(P):
            t = (P[min(i + 1, m - 1)] - P[max(i - 1, 0)]).normalized()
            a = t.cross(Vector((1, 0, 0)))
            a = a.normalized() if a.length > 1e-4 else Vector((0, 1, 0))
            b = t.cross(a)
            w = TAU * turns * i / (m - 1) + math.pi * s
            q.append(p + (a * math.cos(w) + b * math.sin(w)) * r * 0.5)
        out.append(sweep(q, circle(r * rs, n), "cord", mat))
    return out


def build_k1(M):
    b, lines = k1_blade(M)
    ol = k1_outline()
    tang = pillow(ol, 0.225, 0.03, 1, "tang", M["flat"])
    scales = []
    for sg in (1, -1):
        s = scale_loft(z_table(K1_B), z_table(K1_F), list(np.linspace(-6.95, 3.72, 14)), 0.2245, 1.10, 0.74, sg, M["micarta"], n=5)
        scales.append(s)
    pom = pillow(rounded([(-1.60, -6.93), (1.62, -6.93), (1.60, -7.45), (1.02, -8.20), (-1.00, -8.20), (-1.58, -7.50)], [0.03, 0.03, 0.3, 0.18, 0.18, 0.3], 2), 0.80, 0.13, 2, "pommel", M["guard"])
    bool_(pom, lathe([(-1.0, 0), (-1.0, 0.42), (-0.78, 0.42), (-0.66, 0.30), (0.66, 0.30), (0.78, 0.42), (1.0, 0.42), (1.0, 0)], 20, "Y", (0, 0, -7.55), mat=M["fuller"]))
    gd = pillow(rounded([(-1.95, 3.70), (0, 3.66), (1.85, 3.70), (2.42, 3.92), (2.66, 4.40), (2.46, 4.52), (1.95, 4.24), (0, 4.24), (-1.95, 4.24), (-2.12, 3.97)],
                        [0.10, 0, 0.5, 0.35, 0.07, 0.07, 0.4, 0, 0.12, 0.12], 2), 0.86, 0.17, 2, "guard", M["guard"])
    body = tang
    bool_(body, [scales[0]], "UNION")
    bool_(body, [scales[1]], "UNION")
    bool_(body, [pom, gd], "UNION")
    bool_(body, b, "UNION")
    bool_(body, [cyl(0.205, 4, (x, 0, z), "Y", 14, mat=M["guard"]) for x, z in K1_RIV])
    for x, z in K1_RIV:                                                      # 中空リベットのかしめ縁
        for sg in (1, -1):
            r = lathe([(1.00, 0.212), (1.125, 0.212), (1.155, 0.27), (1.115, 0.37), (1.00, 0.37)], 14, "Y" if sg > 0 else "-Y", (x, 0, z), mat=M["guard"], closed=True)
            bool_(body, r, "UNION")
    # 索: 柄頭の穴を通して 8 の字に括り、端を焼き留め
    p = spline([(0.0, -0.10, -9.05), (0.02, -0.72, -8.75), (0.0, -1.02, -8.1), (0, -0.62, -7.60), (0, 0, -7.56), (0, 0.62, -7.60), (0.0, 1.02, -8.1), (-0.02, 0.72, -8.75), (0, 0.10, -9.05)], 3)
    cord = twist_cord(p, 0.19, 5.5, M["cord"])
    knot = lathe([(-9.62, 0), (-9.60, 0.20), (-9.50, 0.31), (-9.36, 0.30), (-9.28, 0.345), (-9.14, 0.33), (-9.06, 0.365), (-8.94, 0.34), (-8.84, 0.24), (-8.82, 0)], 12, "Z", mat=M["whip"])
    tails = [sweep([(sx * 0.10, sy * 0.10, -9.5), (sx * 0.20, sy * 0.16, -9.95), (sx * 0.24, sy * 0.36, -10.35)], circle(0.135, 5), "tail", M["cord"]) for sx, sy in ((1, 1), (-1, -1))]
    ob = join([body] + cord + [knot] + tails, "SM_K1")
    to_m(ob, "SM_K1")
    return crisp(ob, lines)


def k1_sheath(M):
    """革の鞘。口金と鐺は真鍮、裏に吊り革。ナイフと同じ座標 = 納めた状態で原点一致"""
    le, br = M["leather"], M["brass"]
    F = [(2.10, 4.62), (2.12, 7.0), (2.14, 11.0), (2.20, 14.4), (2.02, 16.9), (1.56, 18.8), (0.98, 20.3), (0.52, 21.0)]
    B = [(-1.98, 4.62), (-1.98, 9.0), (-1.95, 13.3), (-1.62, 14.9), (-1.06, 17.0), (-0.52, 18.9), (-0.10, 20.4), (0.10, 21.0)]
    fs = [(p.x, p.z) for p in spline([(x, 0, z) for x, z in F], 2)]
    bs = [(p.x, p.z) for p in spline([(x, 0, z) for x, z in B], 2)]
    n = len(fs)
    rings = []
    for i in range(n):                                                       # 膨らんだ断面: 刃の側に縫い代
        (xf, zf), (xb, zb) = fs[i], bs[i]
        w = xf - xb
        h = lerp_table(zf, [(4.6, 0.50), (13, 0.46), (18, 0.36), (21.0, 0.24)])
        a = [(0.0, 0.10), (0.015, h * 0.55), (0.06, h * 0.88), (0.16, h), (0.45, h), (0.70, h * 0.86), (0.79, h * 0.60), (0.85, 0.27), (0.985, 0.255), (1.0, 0.20)]
        d = Vector((xf - xb, 0, zf - zb))
        o = Vector((xb, 0, zb))
        rings.append([o + d * f + Vector((0, y, 0)) for f, y in a] + [o + d * f + Vector((0, -y, 0)) for f, y in reversed(a)])
    b = loft(rings, "sheath", le)
    cav = loft([[(x * k, y * k, z) for x, y in ((-1.66, -0.25), (0.2, -0.28), (1.74, -0.075), (1.74, 0.075), (0.2, 0.28), (-1.66, 0.25))] for z, k in ((3.0, 1.0), (12.6, 1.0), (13.2, 0.9))],
               "cav", M["inside"])
    bool_(b, cav)
    # 口金: 帯 + 玉縁
    mth = []
    for z, e in ((4.52, 0.02), (4.60, 0.075), (4.74, 0.075), (4.82, 0.045), (5.62, 0.045), (5.68, 0.075), (5.80, 0.075), (5.88, 0.0)):
        mth.append([(0.06 + q[0], q[1], z) for q in rrect(2.06 + e, 0.51 + e, 0.30, 3)])
    lk = loft(mth, "locket", br)
    bool_(lk, plate([(-1.72, 3.0), (1.72, 3.0), (1.72, 7.0), (-1.72, 7.0)], 0.60, mat=M["inside"]))
    chape = []
    for z in (18.55, 18.62, 18.76, 18.84, 20.2, 21.0, 21.25, 21.38):
        xf = lerp_table(z, [(18.5, 1.68), (20.2, 1.04), (21.0, 0.56), (21.38, 0.44)])
        xb = lerp_table(z, [(18.5, -0.66), (20.2, -0.18), (21.0, 0.08), (21.38, 0.22)])
        e = 0.085 if z in (18.62, 18.76) else 0.04
        h = lerp_table(z, [(18.5, 0.36), (20.2, 0.30), (21.25, 0.20), (21.38, 0.09)])
        chape.append([((xf + xb) / 2 + q[0], q[1], z) for q in rrect((xf - xb) / 2 + e, h + e, 0.16, 3)])
    ch = loft(chape, "chape", br)
    bool_(b, [lk, ch], "UNION")
    # 吊り革 (−Y 側): 折り返した輪を二本の鋲で留める
    path = [(0, -0.50, 9.7), (0, -0.62, 8.8), (0, -0.98, 7.9), (0, -1.16, 6.6), (0, -1.18, 4.6), (0, -1.10, 3.0), (0, -0.88, 2.35), (0, -0.70, 2.7), (0, -0.70, 4.4), (0, -0.70, 6.3), (0, -0.60, 8.0), (0, -0.52, 9.2)]
    path = [(0, -0.60, 10.2), (0, -0.62, 9.2), (0, -0.92, 8.3), (0, -1.18, 7.2), (0, -1.24, 5.4), (0, -1.24, 3.6), (0, -1.08, 2.75), (0, -0.82, 2.75), (0, -0.70, 3.6), (0, -0.66, 5.4), (0, -0.66, 6.6)]
    loop = sweep([Vector(p) for p in spline(path, 3)], [(b_, a_) for a_, b_ in rrect(1.15, 0.13, 0.08, 1)], "loop", le, up=(1, 0, 0))
    rv = []
    for x in (-0.62, 0.62):
        rv.append(lathe([(0.55, 0), (0.55, 0.30), (0.80, 0.30), (0.86, 0.24), (0.90, 0.12), (0.91, 0)], 14, "-Y", (x, 0, 9.62), mat=br))
    for z in (7.2, 12.6, 17.2):                                              # 縫い代の鋲 (両面)
        x = lerp_table(z, [(4.6, 2.10), (14.4, 2.20), (16.9, 2.02), (18.8, 1.56)]) - 0.30
        for a in ("Y", "-Y"):
            rv.append(lathe([(0.10, 0), (0.10, 0.17), (0.285, 0.17), (0.315, 0.14), (0.33, 0.07), (0.335, 0)], 12, a, (x, 0, z), mat=br))
    ob = join([b, loop] + rv, "SM_K1_Sheath")
    return to_m(ob, "SM_K1_Sheath", 40)


# ---------------------------------------------------------------- K1 材質
def lines_x(g, k, f=4200, long=70):
    """刃と直角 (x 方向) に流れる研削目"""
    return g.noise(k.vec(g.mul(k.x, long), g.mul(k.y, long), g.mul(k.z, f)), 1.0, 3, 0.6)


def k1_marks(g):
    t1 = text_image("k1_name", "K1  RIGGER", 280, mats.FONT_COND, pad=0.06)
    t2 = text_image("k1_maker", "HOHENWEHR  ARSENAL", 280, mats.FONT_SERIF, pad=0.06)
    t3 = text_image("k1_no", "No. HK1-0862", 200, mats.FONT_MONO, pad=0.06)
    mk = (mark_img("k1_mark", 512), 1.0)
    return stamps(g, [side_text(mk, -0.10, 0.23, 4.92, 1.05, False), side_text(mk, -0.10, -0.23, 4.92, 1.05, False),
                      side_text(t1, 0.42, 0.19, 9.1, 0.40), side_text(t2, 0.42, -0.19, 9.9, 0.36), side_text(t3, 0.93, -0.12, 9.55, 0.20)])


def m_stonewash(g):
    """石洗い: 研削目の名残 + あらゆる向きの短い擦れ + 細かな打痕"""
    k = K(g)
    sc = [(hair(g, k, a, i * 2.3, 0.62, 2300, 120), 0.45) for i, a in enumerate((18, 73, 128, 160))]
    return steel_like(g, k, (0.33, 0.325, 0.318), (0.53, 0.52, 0.505), 0.27, 0.42, lines_x(g, k), 0.55, k1_marks(g), sc, 0.42, dent=0.30, scr_c=0.22)


def m_k1_fuller(g):
    k = K(g)
    return steel_like(g, k, (0.23, 0.225, 0.22), (0.36, 0.352, 0.345), 0.44, 0.56, g.noise(g.pos((160, 160, 2600)), 1.0, 3), 0.4, None, [(hair(g, k, 88, 4.0, 0.63, 2300, 60), 0.6)], 0.35, dent=1.6)


def m_edge(g):
    """仕上げ研ぎの刃先: 明るい地金、刃に直角の細かい目"""
    k = K(g)
    n = g.noise(g.pos(300), 1.0, 5)
    l = lines_x(g, k, 7000, 90)
    nick = g.ramp(g.noise(g.pos(520, (4, 0, 2)), 1.0, 3), 0.70, 0.76)
    return dict(base=g.mix(g.mix((0.62, 0.61, 0.59), (0.74, 0.73, 0.71), l), (0.40, 0.39, 0.38), g.mul(nick, 0.5)), rough=g.add(g.lerp(0.17, 0.27, n), g.mul(l, 0.06)), metal=1.0,
                normal=g.bump(g.sub(g.mul(l, 0.45), g.mul(nick, 2.5)), HX, 1.0))


def m_micarta(g):
    """帆布積層板: 曲面に等高線として出る布の層。油と手擦れ"""
    k = K(g)
    ay = k.abs(k.y)
    wv = g.mul(g.sub(g.noise(g.pos((260, 260, 260)), 1.0, 3), 0.5), 0.00016)
    lay = k.tri(g.add(ay, wv), 0.00064)
    p = 0.00088                                                              # 平織りの目
    a, b = g.math("SINE", g.mul(k.x, TAU / p)), g.math("SINE", g.mul(k.z, TAU / p))
    weave = g.add(g.mul(g.mul(a, b), 0.5), 0.5)
    n, f = g.noise(g.pos(120), 1.0, 6, 0.6), g.noise(g.pos((1700, 1700, 1700)), 1.0, 3)
    t = g.add(g.add(g.mul(g.ramp(lay, 0.12, 0.88), 0.55), g.mul(weave, 0.18)), g.mul(g.sub(n, 0.35), 0.35))
    c = g.mix((0.072, 0.020, 0.013), (0.250, 0.088, 0.052), t)
    c = g.mix(c, (0.30, 0.17, 0.11), g.mul(g.ramp(f, 0.60, 0.74), 0.35))     # 切断された布の繊維
    w = g.wear(0.0010, 0.36, 150)
    gr = g.ramp(g.ao(0.0035, 2), 0.42, 0.88, 1.0, 0.0)
    use = g.ramp(g.noise(g.pos(55), 1.0, 5), 0.42, 0.68)
    s = hair(g, k, 80, 2.0, 0.66, 1500, 40)
    c = g.mix(c, (0.33, 0.15, 0.095), g.mul(g.max(w, g.mul(s, 0.5)), 0.45))
    c = g.mix(c, (0.020, 0.010, 0.007), g.mul(gr, 0.75))
    r = g.lerp(g.lerp(g.lerp(0.50, 0.62, f), 0.40, g.mul(use, 0.7)), 0.70, gr)
    h = g.sub(g.add(g.mul(weave, 2.6), g.add(g.mul(lay, 1.2), g.mul(f, 1.4))), g.mul(s, 2.0))
    return dict(base=c, rough=r, metal=0.0, normal=g.bump(h, HX, 1.0, g.round_edges(0.0006)))


def m_brass(marks=None):
    def f(g):
        k = K(g)
        n, fi = g.noise(g.pos(170), 1.0, 6, 0.6), g.noise(g.pos((500, 4200, 500)), 1.0, 3)
        gr = g.ramp(g.ao(0.0022, 2), 0.40, 0.90, 1.0, 0.0)
        w = g.wear(0.0005, 0.48)
        sc = g.max(hair(g, k, 25, 3.0, 0.64, 1900, 60), hair(g, k, 110, 6.0, 0.65, 1900, 60))
        pat = g.max(gr, g.ramp(n, 0.50, 0.80, 0.0, 0.55))
        c = g.mix((0.66, 0.455, 0.20), (0.78, 0.57, 0.28), fi)
        c = g.mix(c, (0.16, 0.095, 0.040), g.mul(pat, 0.72))
        c = g.mix(c, (0.84, 0.66, 0.38), g.mul(g.max(w, g.mul(sc, 0.35)), 0.75))
        h = g.sub(g.mul(fi, 0.4), g.mul(sc, 0.8))
        r = g.lerp(g.lerp(0.25, 0.38, n), 0.56, pat)
        m = marks(g) if marks else None
        if m is not None:
            c = g.mix(c, (0.07, 0.042, 0.020), g.mul(m, 0.85))
            h = g.sub(h, g.mul(m, 8.0))
            r = g.lerp(r, 0.6, m)
        return dict(base=c, rough=r, metal=g.sub(1.0, g.mul(pat, 0.3)), normal=g.bump(h, HX, 1.0, g.round_edges(0.0005)))
    return f


def m_cord(col0, col1, fr=2600):
    def f(g):
        n, fi = g.noise(g.pos(240), 1.0, 5), g.noise(g.pos((fr, fr, fr * 0.35)), 1.0, 3)
        gr = g.ramp(g.ao(0.002, 2), 0.35, 0.90, 1.0, 0.0)
        c = g.mix(g.mix(col0, col1, g.add(g.mul(n, 0.5), g.mul(fi, 0.5))), (0.012, 0.009, 0.006), g.mul(gr, 0.8))
        return dict(base=c, rough=g.lerp(0.74, 0.88, fi), metal=0.0, normal=g.bump(g.mul(fi, 7.0), HX, 1.0))
    return f


def stitch_img():
    """鞘の縫い目: 白 = 糸。x -0.8..2.6 / z 5.6..19 cm"""
    pp = 70
    x0, x1, z0, z1 = -0.8, 2.6, 5.6, 19.0
    pts = spline([(1.74, 0, 6.1), (1.76, 0, 8.0), (1.78, 0, 11.0), (1.82, 0, 14.2), (1.66, 0, 16.6), (1.30, 0, 18.2)], 60)
    seg, acc = [], 0.0
    for a, b in zip(pts[:-1], pts[1:]):
        seg.append((acc, a, b))
        acc += (b - a).length

    def at(q):
        for s, a, b in seg:
            if s + (b - a).length >= q:
                return a.lerp(b, (q - s) / max((b - a).length, 1e-9))
        return pts[-1]

    def draw(d, k):
        q = 0.0
        while q < acc - 0.3:
            a, b = at(q), at(q + 0.27)
            d.line([((p.x - x0) * pp * k, (z1 - p.z) * pp * k) for p in (a, b)], fill=255, width=int(0.085 * pp * k))
            q += 0.38

    def groove(d, k):
        d.line([((p.x - x0) * pp * k, (z1 - p.z) * pp * k) for p in pts], fill=255, width=int(0.17 * pp * k), joint="curve")
    W, H = int((x1 - x0) * pp), int((z1 - z0) * pp)
    return stamp_img("k1_stitch", W, H, draw, 4), stamp_img("k1_groove", W, H, groove, 4), ((x0 + x1) / 2, (z0 + z1) / 2), (x1 - x0, z1 - z0)


def m_leather(g):
    k = K(g)
    n = g.noise(g.pos(60), 1.0, 6, 0.62, 0.6)
    v = g.voronoi(g.pos(1150), 1.0, "DISTANCE_TO_EDGE")
    grain = g.ramp(v, 0.0, 0.22)
    v2 = g.noise(g.pos(520), 1.0, 5, 0.65)
    im, gv, ce, sz = stitch_img()
    it = lambda q: stamps(g, [(q, (ce[0], sg * 0.27, ce[1]), (1, 0, 0), (0, 0, 1), sz, (0, sg, 0)) for sg in (1, -1)])
    th, gro = it(im), it(gv)
    wide = g.ramp(k.abs(k.y), 0.0036, 0.0040, 1.0, 0.0)                      # 縫い代の面だけ
    th, gro = g.mul(th, wide), g.mul(gro, wide)
    mk = stamps(g, [(mark_img("k1_emb", 512), (0.0, 0.47, 9.2), (-1, 0, 0), (0, 0, 1), (1.7, 1.7), (0, 1, 0)),
                    (text_image("k1_shtext", [("RIGGER", 1.0), ("HOHENWEHR ARSENAL", 0.42)], 220, mats.FONT_SERIF, pad=0.05)[0], (0.0, 0.47, 7.35), (-1, 0, 0), (0, 0, 1), (2.5, 0.80), (0, 1, 0))])
    w = g.wear(0.0011, 0.40, 170)
    gr = g.ramp(g.ao(0.005, 2), 0.40, 0.88, 1.0, 0.0)
    s = g.max(hair(g, k, 82, 1.0, 0.66, 900, 30), hair(g, k, 35, 5.0, 0.68, 900, 40))
    c = g.mix((0.040, 0.019, 0.010), (0.112, 0.055, 0.027), g.add(g.mul(n, 0.8), g.mul(grain, 0.2)))
    c = g.mix(c, (0.215, 0.118, 0.064), g.mul(g.max(w, g.mul(s, 0.6)), 0.55))
    c = g.mix(c, (0.016, 0.009, 0.006), g.max(g.mul(gr, 0.75), g.max(g.mul(gro, 0.6), g.mul(mk, 0.65))))
    c = g.mix(c, (0.40, 0.315, 0.195), g.mul(th, 0.95))
    r = g.lerp(g.lerp(0.44, 0.62, v2), 0.36, g.mul(w, 0.6))
    r = g.lerp(r, 0.78, g.max(th, g.mul(gr, 0.6)))
    h = g.sub(g.add(g.mul(grain, 5.0), g.add(g.mul(v2, 6.0), g.mul(th, 34.0))), g.add(g.mul(gro, 26.0), g.add(g.mul(mk, 34.0), g.mul(s, 4.0))))
    return dict(base=c, rough=r, metal=0.0, normal=g.bump(h, HX, 1.0, g.round_edges(0.0008)))


def m_inside(g):
    n = g.noise(g.pos(400), 1.0, 5)
    return dict(base=g.mix((0.016, 0.010, 0.007), (0.040, 0.026, 0.017), n), rough=0.85, metal=0.0, normal=g.bump(g.mul(n, 8.0), HX, 1.0))


def k1_mats():
    P = proc_mat
    ed = P("K1_Edge", m_edge)
    return dict(flat=P("K1_Flat", m_stonewash), bevel=None, fuller=P("K1_Fuller", m_k1_fuller), edge=ed, micarta=P("K1_Micarta", m_micarta),
                guard=P("K1_Guard", m_brass()), cord=P("K1_Cord", m_cord((0.030, 0.022, 0.014), (0.105, 0.075, 0.045))),
                whip=P("K1_Whip", m_cord((0.045, 0.012, 0.009), (0.17, 0.045, 0.028))), leather=P("K1_Leather", m_leather), brass=P("K1_Brass", m_brass()), inside=P("K1_Inside", m_inside))


# ================================================================ K2 GAFF
K2_S = [(-1.45, 3.2), (-1.50, 4.4), (-1.52, 5.6), (-1.32, 7.0), (-0.82, 8.4), (0.02, 9.65), (1.12, 10.55), (2.30, 10.98), (3.28, 11.03), (4.12, 10.62)]
K2_E = [(1.45, 3.2), (1.42, 4.2), (1.22, 5.0), (1.03, 6.0), (1.06, 7.15), (1.42, 8.25), (2.05, 9.15), (2.82, 9.85), (3.52, 10.32), (4.14, 10.60)]
K2_RING = (0.12, -6.27, 1.68, 1.14)


def k2_blade(M):
    n = 4
    S = [(p.x, p.z) for p in spline([(x, 0, z) for x, z in K2_S], n)]
    E_ = [(p.x, p.z) for p in spline([(x, 0, z) for x, z in K2_E], n)]
    m = len(S) - 1
    st = []
    for i, (a, b) in enumerate(zip(S, E_)):
        q = i / n
        t = lerp_table(q, [(0, 0.44), (4, 0.40), (6.5, 0.30), (8, 0.17), (9, 0.03)])
        ts = min(t, lerp_table(q, [(4.0, 0.40), (5.0, 0.14), (9, 0.02)]))
        g = lerp_table(q, [(1.25, 0), (1.5, 0.35), (1.75, 0.75), (2.0, 1)])
        st.append((a, b, t, ts, 0.0, 0.2, 0.36, g))
    b, lines = blade_loft(st, M, 4)
    c = [lathe([(-1, 0), (-1, r + 0.2), (-0.21, r + 0.03), (-0.17, r), (0.17, r), (0.21, r + 0.03), (1, r + 0.2), (1, 0)], 18, "Y", (x, 0, z), mat=M["flat"]) for x, z, r in ((-0.78, 5.35, 0.27), (-0.70, 6.35, 0.21), (-0.44, 7.22, 0.155))]
    c += [cyl(0.055, 2, (-1.535 + 0.0 * i, 0, 4.10 + 0.21 * i), "Y", 8, mat=M["flat"]) for i in range(7)]
    bool_(b, c)
    return b, [lines[i] for i in (0, 1, 6, 7, 8, 9)]


def k2_outline(d=0.0):
    f = [(1.45, 3.62), (1.98, 3.60), (2.02, 3.34), (1.58, 2.86), (1.38, 2.0), (1.52, 0.4), (1.42, -1.5), (1.50, -3.2), (1.28, -4.5), (0.95, -5.1)]
    b = [(-1.46, 3.62), (-1.38, 2.2), (-1.50, 0.2), (-1.50, -2.0), (-1.36, -3.6), (-1.12, -4.8), (-0.85, -5.2)]
    F = [(p.x, p.z) for p in spline([(x, 0, z) for x, z in f], 2)]
    B = [(p.x, p.z) for p in spline([(x, 0, z) for x, z in b], 2)]
    return B + F[::-1]


K2_SF = [(1.38, 2.95), (1.30, 1.9), (1.42, 0.4), (1.33, -1.5), (1.40, -3.1), (1.16, -4.1), (0.86, -4.58)]
K2_SB = [(-1.34, 2.95), (-1.30, 2.0), (-1.41, 0.2), (-1.41, -2.0), (-1.26, -3.5), (-0.98, -4.3), (-0.80, -4.58)]


def build_k2(M):
    b, lines = k2_blade(M)
    body = pillow(k2_outline(), 0.215, 0.035, 1, "tang", M["flat"])
    cx, cz, ro, ri = K2_RING
    ring = lathe([(-0.31, ri + 0.13), (-0.31, ro - 0.12), (-0.22, ro - 0.03), (0.0, ro), (0.22, ro - 0.03), (0.31, ro - 0.12), (0.31, ri + 0.13), (0.20, ri + 0.03), (0, ri), (-0.20, ri + 0.03)],
                 40, "Y", (cx, 0, cz), mat=M["flat"], closed=True)
    hole = cyl(ri + 0.06, 2, (cx, 0, cz), "Y", 40, mat=M["flat"])
    bool_(body, hole)
    bool_(body, ring, "UNION")
    bool_(body, b, "UNION")
    for sg in (1, -1):
        zs = [-4.58, -4.53, -4.42, -4.2, -3.85, -3.4, -2.7, -1.9, -1.0, 0.0, 0.9, 1.7, 2.25, 2.55, 2.75, 2.88, 2.95]
        s = scale_loft(z_table(K2_SB), z_table(K2_SF), zs, 0.2145, 1.09, 0.66, sg, M["g10"], (0.72, 0.62), 5)
        bool_(body, s, "UNION")
    sc = []
    cuts = []
    for sg in (1, -1):
        for x, z in ((-0.02, 2.05), (0.0, -3.35)):
            cuts.append(cyl(0.34, 0.5, (x, sg * (1.09 + 0.19), z), "Y", 22, mat=M["g10"]))
            sc.append(screw(0.30, 0.0, (x, sg * 1.03, z), sg, M["screw"], slot=0.07, ang=27 if z > 0 else -41, dome=0.015, seg=18))
    bool_(body, cuts)
    # 刃と掌を繋ぐ斜めの溝 (滑り止め)
    g = []
    for sg in (1, -1):
        for i in range(5):
            z = 0.95 - i * 0.62
            c = cyl(0.10, 1.75, (0, 0, 0), "X", 8, mat=M["g10"])
            move(c, rot=(0, -24, 0))
            g.append(move(c, (0.0, sg * 1.125, z)))
    bool_(body, g)
    bool_(body, sc, "UNION")
    to_m(body, "SM_K2")
    return crisp(body, lines)


def m_dlc(marks=None, lo=(0.046, 0.047, 0.051), hi=(0.078, 0.079, 0.084), ro=(0.40, 0.54), wr=0.0005, am=0.46):
    def f(g):
        k = K(g)
        sc = [(hair(g, k, a, 1.7 + i * 2.1, 0.70, 2900, 190), 0.6) for i, a in enumerate((12, 64, 118))]
        return steel_like(g, k, lo, hi, ro[0], ro[1], g.noise(g.pos(3400), 1.0, 2), 0.45, marks(g) if marks else None, sc, am, (0.50, 0.49, 0.47), dent=0.8, wr=wr, scr_c=0.13, mark_col=(0.44, 0.43, 0.41))
    return f


def k2_marks(g):
    t1 = text_image("k2_name", "K2  GAFF", 280, mats.FONT_COND, pad=0.06)
    t2 = text_image("k2_maker", ["HOHENWEHR", "ARSENAL"], 280, mats.FONT_SERIF, pad=0.06, gap=0.32)
    mk = (mark_img("k2_mark", 512), 1.0)
    t3 = text_image("k2_no", "No. HK2-0417", 200, mats.FONT_MONO, pad=0.06)
    # 平らな根元は x -1.35..1.28, z 3.65..4.50 だけ。そこからはみ出すと刃の斜面で文字が欠ける
    return stamps(g, [side_text(t1, -0.03, 0.21, 4.24, 1.55 / t1[1], False), side_text(t3, -0.03, 0.21, 3.86, 1.45 / t3[1], False),
                      side_text(mk, -0.96, -0.21, 4.06, 0.66, False), side_text(t2, 0.33, -0.21, 4.07, 1.45 / t2[1], False)])


def m_k2_edge(g):
    k = K(g)
    n = g.noise(g.pos(300), 1.0, 5)
    a = g.math("ARCTAN2", g.sub(k.z, 0.070), g.sub(k.x, 0.042))
    l = g.noise(k.vec(g.mul(a, 240), 0.0, 0.0), 1.0, 3, 0.6)
    return dict(base=g.mix((0.62, 0.61, 0.59), (0.76, 0.75, 0.73), l), rough=g.add(g.lerp(0.16, 0.25, n), g.mul(l, 0.07)), metal=1.0, normal=g.bump(g.mul(l, 0.5), HX, 1.0))


def m_g10(g):
    """黒 G10 + 青緑の中間層。面には斜めのヤスリ目、縁に積層の等高線"""
    k = K(g)
    ay = k.abs(k.y)
    teal = g.max(k.band(ay, 0.0020, 0.0033, 0.00006), k.band(ay, 0.0071, 0.0077, 0.00006))
    lay = k.tri(ay, 0.00036)
    n, f = g.noise(g.pos(130), 1.0, 6, 0.6), g.noise(g.pos(2400), 1.0, 3)
    fl = g.ramp(k.abs(k.ny), 0.86, 0.95)
    p = 0.00078
    a, b = k.tri(g.add(g.mul(k.x, 0.707), g.mul(k.z, 0.707)), p), k.tri(g.sub(g.mul(k.x, 0.707), g.mul(k.z, 0.707)), p)
    pk = g.mul(g.mul(g.ramp(a, 0.1, 0.8), g.ramp(b, 0.1, 0.8)), fl)
    w = g.wear(0.0008, 0.40, 170)
    gr = g.ramp(g.ao(0.003, 2), 0.42, 0.88, 1.0, 0.0)
    c = g.mix(g.mix((0.018, 0.019, 0.020), (0.034, 0.035, 0.036), g.add(g.mul(lay, 0.5), g.mul(n, 0.5))), g.mix((0.018, 0.095, 0.100), (0.030, 0.150, 0.155), f), teal)
    c = g.mix(c, (0.115, 0.115, 0.110), g.mul(g.max(w, g.mul(g.ramp(pk, 0.75, 1.0), 0.35)), 0.55))
    c = g.mix(c, (0.055, 0.045, 0.035), g.mul(g.mul(gr, n), 0.6))
    return dict(base=c, rough=g.lerp(g.lerp(0.48, 0.62, f), 0.70, g.mul(gr, 0.7)), metal=0.0,
                normal=g.bump(g.add(g.mul(pk, 13.0), g.add(g.mul(f, 1.6), g.mul(g.mul(lay, g.inv(fl)), 1.2))), HX, 1.0, g.round_edges(0.0006)))


def k2_mats():
    P = proc_mat
    fl = P("K2_Flat", m_dlc(k2_marks))
    return dict(flat=fl, bevel=P("K2_Bevel", m_dlc(None, (0.040, 0.041, 0.045), (0.066, 0.067, 0.072), (0.34, 0.46))), fuller=fl, edge=P("K2_Edge", m_k2_edge), g10=P("K2_G10", m_g10),
                screw=P("K2_Screw", m_dlc(None, (0.33, 0.32, 0.31), (0.46, 0.45, 0.44), (0.30, 0.42))))


# ================================================================ G3 SURGE
G3_R = 2.50
G3_HINGE = (0.98, 5.22)                                                      # 安全レバーの掛け金 (x, z)
G3_PIN_Z = 4.42


def build_g3(M):
    ca, zn = M["cast"], M["zinc"]
    R = G3_R
    prof = [(-4.10, 0), (-4.10, 1.52), (-4.02, 1.62), (-3.86, 1.66), (-3.72, 1.98), (-3.50, 2.22), (-3.10, 2.38), (-2.52, R - 0.04), (-2.44, R - 0.22), (-2.28, R - 0.22), (-2.20, R - 0.02), (-1.30, R), (-1.20, R - 0.02),
            (-1.14, R - 0.12), (0.98, R - 0.12), (1.04, R - 0.02), (1.14, R - 0.02), (1.44, 2.40), (1.52, 2.17), (1.66, 2.10), (1.76, 2.24), (2.10, 1.96), (2.36, 1.62), (2.44, 1.36), (2.62, 1.30), (2.62, 0)]
    b = lathe(prof, 40, "Z", mat=ca)
    cu = []
    for i in range(10):                                                      # 縦溝 (帯の面は残す)
        a = TAU * (i + 0.5) / 10
        for z0, z1 in ((-3.62, -1.30), (1.10, 2.16)):
            c = pillow(rounded([(1.9, z0), (3.2, z0), (3.2, z1), (1.9, z1)], [0.0, 0, 0, 0.0], 2), 0.115, 0.0, 1, "gv", ca)
            for v in c.data.vertices:                                        # 溝底は胴の丸みに沿わせる
                x, y, z = v.co
                if x < 2.5:
                    r = lerp_table(z, [(-3.72, 1.98), (-3.50, 2.22), (-3.10, 2.38), (-2.5, 2.46), (1.14, 2.48), (1.44, 2.40), (1.76, 2.24), (2.10, 1.96), (2.36, 1.62)])
                    x = r - 0.17
                v.co = (x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a), z)
            clean(c, 1e-5)
            cu.append(c)
    bool_(b, cu)
    bool_(b, lathe([(-4.3, 0), (-4.3, 1.12), (-3.98, 1.05), (-3.98, 0)], 30, "Z", mat=ca))
    plug = lathe([(-4.06, 0), (-4.06, 0.56), (-4.00, 0.62), (-3.9, 0.62), (-3.9, 0)], 6, "Z", mat=zn)
    # 信管: 六角の座 + 旋盤胴 + 二枚の耳
    hexa = lathe([(2.50, 0), (2.50, 1.40), (2.58, 1.50), (3.00, 1.50), (3.08, 1.40), (3.08, 0)], 6, "Z", mat=zn)
    head = lathe([(2.9, 0), (2.9, 1.10), (3.18, 1.10), (3.22, 1.00), (3.34, 1.00), (3.38, 1.12), (3.98, 1.12), (4.04, 1.06), (4.04, 0.92), (4.86, 0.92), (4.96, 0.82), (4.96, 0)], 24, "Z", mat=zn)
    ears = [pillow(rounded([(-0.72, 3.6), (0.50, 3.6), (0.50, 4.86), (0.30, 5.06), (-0.52, 5.06), (-0.72, 4.86)], [0, 0, 0.12, 0.12, 0.12, 0.12], 2), 0.13, 0.03, 1, "ear", zn, y0=sg * 0.90) for sg in (1, -1)]
    lug = [pillow(rounded([(0.55, 4.3), (1.16, 4.3), (1.20, 5.22), (0.98, 5.44), (0.76, 5.22)], [0, 0.1, 0.16, 0.16, 0.10], 3), 0.40, 0.04, 1, "lug", zn),
           cyl(0.115, 1.30, (G3_HINGE[0], 0, G3_HINGE[1]), "Y", 14, mat=zn, chamfer=0.03)]
    bool_(b, [plug, hexa], "UNION")
    bool_(b, head, "UNION")
    bool_(b, ears + [lug[0]], "UNION")
    bool_(b, lug[1], "UNION")
    bool_(b, [cyl(0.135, 3, (-0.12, 0, G3_PIN_Z), "Y", 12, mat=zn)])
    valve = lathe([(0.85, 0), (0.85, 0.27), (1.24, 0.27), (1.30, 0.22), (1.30, 0.12), (1.22, 0.10), (1.22, 0)], 12, tuple(Vector((0.45, -0.90, 0)).normalized()), (0, 0, 3.68), mat=M["brass"])
    bool_(b, valve, "UNION")
    body = to_m(b, "SM_G3_Body", 38)

    # レバー: 掛け金に鉤で掛かり、頭を越えて後ろ (掌側) へ下りる板ばね鋼
    p = [(1.21, 4.98), (1.25, 5.24), (1.10, 5.43), (0.86, 5.47), (0.30, 5.40), (-0.42, 5.36), (-1.02, 5.24), (-1.52, 4.86), (-1.86, 4.20), (-2.12, 3.20), (-2.46, 2.20), (-2.74, 1.10), (-2.80, -0.40), (-2.74, -1.70), (-2.88, -2.10), (-3.02, -2.32)]
    raw = [Vector(q) for q in spline([(x, 0, z) for x, z in p], 4)]
    path = [raw[0]]                                                          # 曲がりに応じて間引く
    for i in range(1, len(raw) - 1):
        t0, t1 = (raw[i] - path[-1]), (raw[i + 1] - raw[i])
        if t0.angle(t1) > math.radians(9) or t0.length > 0.95:
            path.append(raw[i])
    path.append(raw[-1])
    n = len(path)
    rings = []
    for i, q in enumerate(path):
        t = (path[min(i + 1, n - 1)] - path[max(i - 1, 0)]).normalized()
        u = Vector((t.z, 0, -t.x))
        k = i / (n - 1)
        w = lerp_table(k, [(0, 0.44), (0.18, 0.50), (0.27, 0.70), (0.42, 0.70), (0.55, 0.58), (0.9, 0.56), (0.97, 0.50), (1, 0.34)])
        ri = 0.075 * lerp_table(k, [(0.42, 0), (0.52, 1), (0.88, 1), (0.95, 0)])                               # 中央の打ち出しリブ
        ring = []
        for a, h in ((-w, -0.05), (-w * 0.4, -0.05), (-w * 0.22, -0.05 + ri), (w * 0.22, -0.05 + ri), (w * 0.4, -0.05), (w, -0.05), (w, 0.05), (w * 0.4, 0.05), (w * 0.22, 0.05 + ri), (-w * 0.22, 0.05 + ri), (-w * 0.4, 0.05), (-w, 0.05)):
            ring.append(q + Vector((0, a, 0)) + u * -h)
        rings.append(ring)
    lv = loft(rings, "lever", M["lever"])
    ck = [pillow(rounded([(-0.62, 5.42), (0.36, 5.44), (0.30, 4.20), (0.12, 4.08), (-0.36, 4.08), (-0.54, 4.22)], [0.04, 0.04, 0.12, 0.10, 0.10, 0.12], 2), 0.045, 0.015, 1, "cheek", M["lever"], y0=sg * 0.655) for sg in (1, -1)]
    bool_(lv, ck, "UNION")
    bool_(lv, [cyl(0.135, 3, (-0.12, 0, G3_PIN_Z), "Y", 12, mat=M["lever"])])
    lever = to_m(lv, "SM_G3_Lever", 38)

    # 割りピン + 引き環。環は胴の肩へ寝かせて置く
    st = M["pin"]
    pin = [cyl(0.095, 2.42, (-0.12, 0.02, G3_PIN_Z), "Y", 10, mat=st, chamfer=0.02)]
    pin += [sweep([(-0.12, -1.16, G3_PIN_Z + s * 0.03), (-0.12 + s * 0.05, -1.32, G3_PIN_Z + s * 0.10), (-0.12 + s * 0.09, -1.46, G3_PIN_Z + s * 0.26)], circle(0.055, 6), "leg", st) for s in (1, -1)]
    ec = (-0.12, 1.42, G3_PIN_Z)
    er = 0.21
    pin.append(sweep([(ec[0], ec[1] - er * math.cos(a), ec[2] + er * math.sin(a)) for a in np.linspace(0, TAU, 15)[:-1]], circle(0.075, 6), "eye", st, up=(1, 0, 0), closed=True))
    R2, wr = 1.32, 0.085
    tilt = math.radians(27)
    top = Vector((ec[0], ec[1], ec[2] - er + 0.075 + wr + 0.01))
    dn = Vector((0, math.sin(tilt), -math.cos(tilt)))
    cc = top + dn * R2
    pin.append(sweep([cc + Vector((1, 0, 0)) * R2 * math.sin(a) - dn * R2 * math.cos(a) for a in np.linspace(0, TAU, 29)[:-1]], circle(wr, 6), "ring", st, closed=True))
    pn = to_m(join(pin, "SM_G3_Pin"), "SM_G3_Pin", 50)
    return dict(Body=body, Lever=lever, Pin=pn)


def cyl_stamp(g, k, img, th, zc, w, h, R=2.38):
    """円筒面に巻く印刷。th = 文字中心の方位 (度, +x から +y へ)"""
    c, s = math.cos(math.radians(th)), math.sin(math.radians(th))
    a = g.math("ARCTAN2", g.sub(g.mul(k.y, c), g.mul(k.x, s)), g.add(g.mul(k.x, c), g.mul(k.y, s)))
    v = k.vec(g.add(g.math("DIVIDE", g.mul(a, R * CM), w * CM), 0.5), g.add(g.math("DIVIDE", g.sub(k.z, zc * CM), h * CM), 0.5))
    t = g.node("ShaderNodeTexImage", image=mats._img(img, False), extension="CLIP", interpolation="Cubic")
    g.put(t.inputs[0], v)
    return t.outputs[0]


def stencil(name, lines, px=240):
    """型紙文字: 縦の繋ぎを入れて抜き文字らしくする"""
    def br(d, w, h):
        for x in range(int(px * 0.42), w, int(px * 0.83)):
            d.rectangle([x, 0, x + int(px * 0.045), h], fill=0)
    return text_image(name, lines, px, mats.FONT_COND, pad=0.08, gap=0.30, draw=br)


def m_cast(g):
    """鋳鉄に青緑のエナメル。山の角は下塗りの赤と地金まで剥げる"""
    k = K(g)
    rr = k.hyp(k.x, k.y)
    n, f, big = g.noise(g.pos(150), 1.0, 6, 0.6), g.noise(g.pos(1500), 1.0, 4, 0.6), g.noise(g.pos(45), 1.0, 5)
    paint = g.mix((0.018, 0.098, 0.104), (0.032, 0.150, 0.155), g.add(g.mul(n, 0.5), g.mul(big, 0.5)))
    och = g.mul(k.band(k.z, -0.0106, 0.0002, 0.00005), g.ramp(rr, 0.0229, 0.0232))
    och2 = g.mul(k.band(k.z, 0.0076, 0.0090, 0.00004), g.ramp(rr, 0.0229, 0.0232))
    ob = g.max(och, och2)
    c = g.mix(paint, g.mix((0.46, 0.235, 0.038), (0.60, 0.335, 0.060), n), ob)
    i1, a1 = stencil("g3_name", "G3 SURGE", 260)
    i2, a2 = text_image("g3_info", [("PRESSURE  4.0 s", 1.0), ("HOHENWEHR ARSENAL", 0.80)], 200, mats.FONT_COND, pad=0.08, gap=0.35)
    i3, a3 = text_image("g3_lot", "LOT 27-114  HW", 200, mats.FONT_MONO, pad=0.08)
    dark = light = None
    for th in (90, -90):
        t = cyl_stamp(g, k, i1, th, -0.52, 0.72 * a1, 0.72)
        dark = t if dark is None else g.max(dark, t)
        t = cyl_stamp(g, k, i2, th, 0.38, 0.50 * a2, 0.50)
        light = t if light is None else g.max(light, t)
    m0 = mark_img("g3_mark", 512)
    dark = g.max(dark, cyl_stamp(g, k, m0, 0, -0.52, 0.86, 0.86))
    light = g.max(light, cyl_stamp(g, k, i3, 0, 0.38, 0.24 * a3, 0.24))
    face = g.ramp(rr, 0.0229, 0.0232)
    sp = g.ramp(g.noise(g.pos(700), 1.0, 5, 0.7), 0.30, 0.38)                # 印刷のかすれ
    dark, light = g.mul(g.mul(dark, face), sp), g.mul(g.mul(light, face), sp)
    c = g.mix(g.mix(c, (0.022, 0.022, 0.022), dark), (0.62, 0.59, 0.50), light)
    # 底: 浮き出し銘
    w1 = g.wear(0.0010, 0.52, 190)
    w2 = g.wear(0.0008, 0.40, 190)
    ch = g.ramp(g.noise(g.pos(330, (7, 2, 5)), 1.0, 6, 0.68), 0.700, 0.715)
    prim, bare = g.max(w1, ch), g.max(w2, g.mul(ch, g.ramp(f, 0.55, 0.60)))
    c = g.mix(c, (0.20, 0.052, 0.030), g.mul(prim, 0.9))
    c = g.mix(c, g.mix((0.30, 0.29, 0.28), (0.42, 0.41, 0.40), f), bare)
    gr = g.mul(g.ramp(g.ao(0.004, 2), 0.42, 0.90, 1.0, 0.0), g.lerp(0.55, 1.0, big))
    dust = g.mul(g.ramp(k.nz, 0.35, 0.9), g.ramp(n, 0.42, 0.72, 0.0, 0.22))
    c = g.mix(g.mix(c, (0.030, 0.022, 0.015), g.mul(gr, 0.70)), (0.22, 0.19, 0.15), dust)
    r = g.lerp(g.lerp(g.lerp(0.36, 0.50, n), 0.62, prim), 0.40, bare)
    r = g.lerp(g.lerp(r, 0.55, g.max(dark, light)), 0.76, g.max(g.mul(gr, 0.75), dust))
    m = g.mul(bare, g.sub(1.0, g.mul(gr, 0.5)))
    h = g.sub(g.add(g.mul(f, 5.5), g.mul(n, 9.0)), g.add(g.mul(prim, 5.0), g.mul(bare, 3.0)))
    h = g.add(h, g.add(g.mul(g.max(dark, light), 1.6), g.mul(ob, 2.0)))
    return dict(base=c, rough=r, metal=m, normal=g.bump(h, HX, 1.0, g.round_edges(0.0008)))


def m_zinc(g):
    """亜鉛めっき鋼の信管: 旋盤目、頭頂に型番"""
    k = K(g)
    rr = k.hyp(k.x, k.y)
    l = g.lerp(g.noise(g.pos((140, 140, 4200)), 1.0, 3), g.noise(k.vec(g.mul(rr, 4200), 0, 0), 1.0, 3), g.ramp(k.abs(k.nz), 0.5, 0.8))
    i, a = text_image("g3_fz", "FZ-3  4.0 s", 200, mats.FONT_COND, pad=0.06)
    t = g.mul(g.max(cyl_stamp(g, k, i, 55, 3.68, 0.26 * a, 0.26, 1.12), cyl_stamp(g, k, i, -135, 3.68, 0.26 * a, 0.26, 1.12)), k.band(rr, 0.0105, 0.0116, 0.0002))
    return steel_like(g, k, (0.35, 0.350, 0.345), (0.47, 0.468, 0.455), 0.38, 0.52, l, 0.6, t, [(hair(g, k, 40, 2.0, 0.65, 1700, 60), 0.8)], 0.46, (0.60, 0.59, 0.57), dent=1.0)


def m_lever(g):
    """燐酸皮膜のばね鋼。背に警告の刷り文字"""
    k = K(g)
    i, a = text_image("g3_lev", "HOLD LEVER  -  PULL PIN", 200, mats.FONT_COND, pad=0.06)
    t = g.stamp(i, cm3(-2.6, 0, 1.6), (0, 0, 1), (0, 1, 0), (3.6 * CM, 3.6 / a * CM), None)
    t = g.mul(t, g.ramp(k.nx, -0.45, -0.7))
    d = m_dlc(None, (0.090, 0.092, 0.090), (0.130, 0.132, 0.128), (0.52, 0.66), 0.0005, 0.30)(g)
    d["base"] = g.mix(d["base"], (0.52, 0.28, 0.05), g.mul(t, 0.9))
    d["metal"] = g.mul(d["metal"], g.sub(1.0, g.mul(t, 0.9)))
    return d


def g3_mats():
    P = proc_mat
    return dict(cast=P("G3_Cast", m_cast), zinc=P("G3_Zinc", m_zinc), lever=P("G3_Lever", m_lever), brass=P("G3_Brass", m_brass()),
                pin=P("G3_Pin", m_dlc(None, (0.46, 0.45, 0.44), (0.60, 0.59, 0.575), (0.26, 0.38))))


# ================================================================ 出力
def report(objs):
    for o in objs:
        print(o.name, "nonmanifold/degenerate", check_solid(o), "tris", tris(o), flush=True)


def ux(x, z, y=0.0):
    """直立座標 cm → UE cm"""
    return ue(gp(x, z, y))


def blade_json(wid, ja, mesh, tip, edge, bdir, extra_parts=(), **more):
    e = Vector((edge[len(edge) // 2 + 1][0] - edge[len(edge) // 2 - 1][0], 0, edge[len(edge) // 2 + 1][1] - edge[len(edge) // 2 - 1][1])).normalized()
    ed = Vector((e.z, 0, -e.x))
    d = {"id": wid, "display_ja": ja, "action": "blade", "caliber": None, "parts": [part("Body", mesh, None, (0, 0, 0), (0, 0, 0))],
         "points": {"tip": ux(*tip), "edge": [ux(x, z) for x, z in edge], "blade_dir": [round(v, 4) for v in ux(*bdir)], "edge_dir": [round(v, 4) for v in ux(ed.x, ed.z)], "support": ux(0, -3.0),
                    "grip_axis": [round(v, 4) for v in ux(0, 1)]}, "mag": None}
    d["points"].update(more.pop("points", {}))
    d.update(more)
    write_json(f"weapons/{wid}.json", d)


def pv(objs, name, close):
    r = studio(objs, name, ("hero", "side"), (960, 600), 16, close=close)
    contact(r, name + "_sheet.png")


def boxes(name, items):
    """[(x0,x1,半幅y,z0,z1)] 直立 cm の箱を傾けた凸包"""
    return [ucx_hull(name, [gp(x, z, y) * CM for x in (a, b) for y in (-h, h) for z in (c, d)], i) for i, (a, b, h, c, d) in enumerate(items)]


def gen_k1(a):
    M = k1_mats()
    M["bevel"] = M["flat"]
    objs = [build_k1(M), k1_sheath(M)]
    report(objs)
    finish_set(objs, "K1", "MI_K1", a.size or 2048, 10, a.preview, a.reuse, weights={"SM_K1_Sheath": 0.62}, margin=0.003, ao=0.012)
    if a.preview:
        objs[1].location = (0.075, 0, 0)
        bpy.context.view_layer.update()
        return pv(objs, "k1pv", {"rear": (cm3(3, 0, 6), (0.35, 1, 0.25), 1.0), "grip": (cm3(0, 0, 1.5), (-0.5, -1, 0.35), 0.5)})
    for o in objs:
        lean(o)
    col = [boxes("k", [(-1.5, 1.55, 1.05, -8.2, 4.4), (-1.5, 1.65, 0.22, 4.4, 20.0)]), boxes("s", [(-1.95, 2.15, 0.55, 4.6, 18.0), (-0.6, 1.6, 0.4, 18.0, 21.3)])]
    for o, c in zip(objs, col):
        i = export_fbx(o, collisions=c)
        print("export", i["name"], i["tris"], i["size_cm"])
    edge = [(lerp_table(z, K1_EDGE), z) for z in (6.1, 8, 10, 12, 14.4, 15.6, 16.6, 17.5, 18.4, 19.2, 19.8, 20.3)]
    blade_json("K1", "K1 リガー", "SM_K1", K1_TIP, edge, (0, 1), points={"lanyard": ux(0, -7.55), "spine_notch": ux(-1.4, 8.6)},
               sheath={"mesh": "SM_K1_Sheath", "attach": [0, 0, 0], "note": "sheath origin == knife origin when seated", "draw_dir": [round(v, 4) for v in ux(0, -1)], "draw_length": 16.5,
                       "belt": ux(0, 5.0, -0.95)})


def gen_k2(a):
    M = k2_mats()
    objs = [build_k2(M)]
    report(objs)
    finish_set(objs, "K2", "MI_K2", a.size or 2048, 10, a.preview, a.reuse, margin=0.003, ao=0.012)
    if a.preview:
        return pv(objs, "k2pv", {"rear": (cm3(0.8, 0, 2), (0.35, 1, 0.25), 1.0), "cl": (cm3(0.5, 0, 5.5), (-0.35, -1, 0.3), 0.55)})
    lean(objs[0])
    i = export_fbx(objs[0], collisions=boxes("k", [(-1.5, 1.6, 1.05, -7.9, 3.6), (-1.5, 1.4, 0.2, 3.6, 8.6), (-0.8, 4.0, 0.15, 8.6, 11.0)]))
    print("export", i["name"], i["tris"], i["size_cm"])
    edge = [(p.x, p.z) for p in spline([(x, 0, z) for x, z in K2_E[2:]], 2)]
    blade_json("K2", "K2 ギャフ", "SM_K2", (4.13, 10.61), edge, (0, 1), points={"ring": ux(K2_RING[0], K2_RING[1]), "tip_dir": [round(v, 4) for v in ux(0.94, -0.34)]})


def gen_g3(a):
    M = g3_mats()
    P = build_g3(M)
    objs = list(P.values())
    report(objs)
    finish_set(objs, "G3", "MI_G3", a.size or 2048, 10, a.preview, a.reuse, margin=0.003, ao=0.010, avg=False)
    if a.preview:
        return pv(objs, "g3pv", {"rear": (cm3(0, 0, 0.8), (-0.8, 1, 0.45), 1.0), "head": (cm3(0, 0, 4.0), (0.7, 1, 0.5), 0.5)})
    piv = {"Body": (0, 0, 0), "Lever": (G3_HINGE[0], 0, G3_HINGE[1]), "Pin": (-0.12, 0, G3_PIN_Z)}
    mo = {"Body": None, "Lever": ("rotate", (0, 1, 0), 95), "Pin": ("translate", (0, 1, 0), 2.6)}
    parts = []
    for k, o in P.items():
        lean(o)
        p = gp(piv[k][0], piv[k][2])
        set_pivot(o, p * CM)
        o.location = (0, 0, 0)
        col = ()
        if k == "Body":
            c = [oct_hull("g", 2.45, -4.1, 2.5, "Z"), oct_hull("h", 1.3, 2.5, 5.3, "Z")]
            col = [lean(x) for x in c]
        elif k == "Lever":
            col = [ucx_hull("l", [(gp(x, z, y) - p) * CM for x, z in ((1.2, 5.45), (1.2, 5.0), (-1.4, 5.2), (-1.4, 4.7)) for y in (-0.6, 0.6)], 0),
                   ucx_hull("l", [(gp(x, z, y) - p) * CM for x, z in ((-1.4, 5.2), (-1.9, 3.6), (-2.9, 1.0), (-2.7, 1.0), (-3.0, -2.3), (-2.7, -2.3)) for y in (-0.6, 0.6)], 1)]
        i = export_fbx(o, collisions=col)
        print("export", i["name"], i["tris"], i["size_cm"])
        parts.append(part(k, "SM_G3_" + k, None if k == "Body" else "Body", p, (0, 0, 0), mo[k]))
    write_json("weapons/G3.json", {"id": "G3", "display_ja": "G3 サージ", "action": "grenade", "caliber": None, "parts": parts,
                                   "points": {"center": [0, 0, 0], "up": [round(v, 4) for v in ux(0, 1)], "pin_ring": ux(-0.12, 3.05, 2.0), "pin_dir": [0, -1, 0], "vent": ux(0, 5.0), "support": ux(0, 0), "radius": G3_R},
                                   "mag": None, "fuse": {"delay_s": 4.0, "lever_detach_deg": 95, "lever_detach_dir": [round(v, 4) for v in ux(0.5, 0.866)], "pin_free_at": 2.6}})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--only", default="")
    ap.add_argument("--size", type=int, default=0)
    ap.add_argument("--reuse", action="store_true", help="既存テクスチャを使い、メッシュと JSON だけ書き直す")
    a = ap.parse_args()
    for nm, f in (("k1", gen_k1), ("k2", gen_k2), ("g3", gen_g3)):
        if not a.only or a.only.lower() == nm:
            reset(1)
            mats._CH.clear()
            f(a)


if __name__ == "__main__":
    main()
