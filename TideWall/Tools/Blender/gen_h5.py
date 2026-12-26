"""H5 HUMMINGBIRD (H5 ハミングバード) — 4.7 mm 無薬莢の片手用スマート機関拳銃・40 発の長い弾倉・実包

  python gen_h5.py                 全工程 (形状 → UV → ベイク → FBX / JSON → 検品シート)
  python gen_h5.py --draft [名前]  焼かずに手続き材質のまま撮る (形の確認用)
  python gen_h5.py --preview       低解像度で一巡。書き出しなし
  python gen_h5.py --only NAME     body / mag だけ焼く
  python gen_h5.py --no-bake       焼いてあるテクスチャを使い、書き出しとシートだけやり直す
  python gen_h5.py --sheets [ABC]  書き出した FBX を読み直し、検品シートだけ撮る

形状は cm・武器座標 (原点 O = 中指が巻く握把中心 / +X 銃口 / +Z 上 / +Y 左) で組み、UV の前に m へ縮める。
握把・弾倉口・引き金・弾倉止めの位置は P9 と同じ。切り口は姉妹機 L8 と同じ角度 (LEAN) で前へ倒す。
意匠の約束: 嘴のように細る前部、喉元に吊った捕捉器、機関部をまたぐチタンの門形照準台。橙は捕捉器の線だけ。
"""
import argparse
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: E402,F401,F403
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402
import gen_p9 as P9  # noqa: E402  姉妹機の道具
import gen_c57 as C  # noqa: E402
import gen_l8 as L8  # noqa: E402
from gen_c57 import (J, add, axis_pt, band, bx, circle, common, curve, GA, loft, log, mx, outward, oval_ring, place, pocket,  # noqa: E402
                     prism, put, rect, rings_prism, screw, sm, sub, thru, xyz, GATE)
from gen_l8 import LEAN, T, coat, hexes, on_plane, para, slab  # noqa: E402

pi, sin, cos, rad = math.pi, math.sin, math.cos, math.radians
KX, MAG_DX, gx = P9.KX, P9.MAG_DX, P9.gx

# ================================================================ 基準寸法 (cm)
BZ = 6.9                                # 銃身軸の高さ
XMZ = 22.4                              # 銃口 (全長 29 cm)
TRAVEL, LOCK = 3.2, 3.0                 # 上部覆いの行程と止め位置
ZC = 7.3                                # 切り口の基準高さ
XR, XF = -5.55, 12.70                   # 後端・前の継ぎ目 (ZC での x)
TRIG, MAGREL = P9.TRIG, P9.MAGREL
XH = 4.35                               # 薬室後端
SELX, SELZ, SELT = 4.75, 5.50, 1.2      # 切替つまみの安全位置と行程
LC = Vector((3.0, 0, 10.50))            # 照準窓の中心
LTILT = 7.0
TEAL = L8.TEAL
cut_x = lambda x, z: x + LEAN * (z - ZC)


def mirror(h):
    """右半分の点列 (上から下) を閉じた左右対称の輪郭にする"""
    return [(-y, z) for y, z in h] + h[::-1]


# ================================================================ 下部: 樋・首・用心金
def shoulder(s):
    """樋の肩の斜面 (状態灯の線が入る)"""
    return on_plane((3.18, s * 1.695, 6.325), (1, 0, 0), (0, s * 0.29, -0.35), (0, s * 0.35, 0.29))


def tail(s):
    """樋の後ろの小口 (尾灯)"""
    return on_plane((cut_x(XR, 5.70), s * 1.672, 5.70), (0, -1, 0), (LEAN, 0, 1), (-1, 0, LEAN))


def frame():
    o = [(-1.28, 4.62), (1.28, 4.62), (1.84, 5.22), (1.84, 6.15), (1.55, 6.50), (1.50, 6.50), (1.50, 5.24), (-1.50, 5.24), (-1.50, 6.50), (-1.55, 6.50), (-1.84, 6.15), (-1.84, 5.22)]
    b = prism(rounded(o, [.08, .08, .12, .08, 0, 0, .06, .06, 0, 0, .08, .12], 2), -8, 14, "YZ")
    side = [(cut_x(XR, 6.7), 6.7), (cut_x(XR, 5.0), 5.0), (-5.7, 4.58), (cut_x(XF, 4.58), 4.58), (cut_x(XF, 6.7), 6.7)]
    common(b, prism(rounded(side, [0, .1, .3, 0, 0], 2), -3, 3, "XZ"))
    neck = rounded([(-5.3, 4.95), (-3.8, 4.33), (-1.5, 4.25), (0.4, 4.12), (1.3, 3.28), (3.9, 3.15), (4.38, 3.5), (4.45, 4.30), (10.1, 4.30), (10.5, 4.95)], [0, .5, .4, .4, .3, .2, .1, .15, .1, 0], 2)
    add(b, prism(neck, -1.36, 1.36, "XZ", c=0.07))
    boss = rounded([(2.6, 3.5), (2.75, 2.05), (4.5, 1.86), (4.78, 2.12), (4.42, 3.05), (4.36, 3.5)], [0, .2, .15, .15, .2, 0], 2)
    add(b, prism(boss, -1.26, 1.26, "XZ", c=0.14, seg=2))
    g = prism(rounded([(2.7, 3.2), (3.0, 1.98), (4.3, 1.62), (5.4, 1.50), (8.25, 1.50), (8.80, 1.72), (9.98, 4.45), (9.98, 4.8), (4.0, 4.8)], [0, .2, .6, .6, .4, .25, 0, 0, 0], 3), -0.64, 0.64, "XZ", c=0.11, seg=2)
    sub(g, thru(rounded([(4.36, 4.5), (8.62, 4.5), (7.72, 2.02), (4.86, 2.02), (4.40, 3.10)], [0, 0, .4, .5, .8], 3), -0.64, 0.64, "XZ", 0.09))
    add(b, g)
    sub(b, loft([P9.mag_slice(z, 0.06, seg=3) for z in (0.4, 5.6)], "well"))
    sub(b, bx(4.70, 6.10, -0.42, 0.42, 3.9, 5.5))
    # 状態灯の溝・切替の溝・前の銘板
    sub(b, *[pocket(rect(0, 0, 17.45, 0.22, 0.10, 2), -0.10, 0, shoulder(s), 0.02) for s in (1, -1)])
    sub(b, *[pocket(rect(0, 0, 0.19, 0.76, 0.08, 2), -0.10, 0, tail(s), 0.02) for s in (1, -1)])
    sub(b, *[pocket(rect(SELX + SELT / 2, SELZ, 2.42, 0.34, 0.16, 3), s * 1.62, s * 1.84, "XZ", 0.03) for s in (1, -1)])
    sub(b, *[pocket(para(7.75, 11.2, 5.36, 6.02, 0.12, 2), s * 1.80, s * 1.84, "XZ", 0.02) for s in (1, -1)])
    x, z = MAGREL
    sub(b, prism(rounded([(x + (p - x) * 1.06, z + (q - z) * 1.06) for p, q in RELO], 0.12, 2), -2, 2, "XZ"))
    return b


RELO = [(MAGREL[0] - 0.50, MAGREL[1] - 0.33), (MAGREL[0] + 0.28, MAGREL[1] - 0.33), (MAGREL[0] + 0.52, MAGREL[1] + 0.33), (MAGREL[0] - 0.24, MAGREL[1] + 0.33)]


def hslice(z, hl, hw, r, dx=0.0, seg=5):
    """銃把の底と同じ傾きの水平断面 (24 点)"""
    c = gx(z, dx)
    return [(x, y, z + P9.butt_z(x) - P9.butt_z(c)) for x, y in rounded([(c - hl, -hw), (c + hl, -hw), (c + hl, hw), (c - hl, hw)], r, seg)]


def grip():
    """弾倉の通る筒。内壁 → 底 → 外壁を 1 周する輪で張り、滑り止めの座標を面へ持たせる"""
    inn = lambda z, g: P9.mag_slice(z, g, seg=5)
    R = [inn(4.6, 0.06), inn(-5.05, 0.06), hslice(-5.05, 2.55, 1.42, 1.1), hslice(-4.92, 2.63, 1.50, 1.2), hslice(-4.2, 2.63, 1.50, 1.2)]
    first = 3
    R += [oval_ring(axis_pt(t, 2.5), axis_pt(t, -2.5), 1.5, 1.2) for t in (-2.6, -0.8, 1.0, 2.1)]
    R += [oval_ring(F, B, hw, r) for F, B, hw, r in (((3.42, 2.75), (-1.72, 3.05), 1.41, 1.12), ((3.60, 3.45), (-2.02, 3.62), 1.31, 1.0), ((3.80, 4.15), (-2.62, 4.17), 1.27, 0.9), ((4.0, 4.72), (-3.30, 4.80), 1.24, 0.85))]
    ob = loft(R, "grip", closed=True)
    n = len(R[0])
    P = [[Vector(p) for p in r] for r in R]
    U = []
    for r in P:
        s, q = 0.0, [0.0]
        for i in range(n):
            s += (r[(i + 1) % n] - r[i]).length
            q.append(s)
        U.append([v * 14.4 / s for v in q])                                     # 1 周がちょうど模様の倍数になる
    me = ob.data
    at = me.attributes.new("pu", "FLOAT_VECTOR", "CORNER")
    for p in me.polygons:
        ix = [me.loops[i].vertex_index for i in p.loop_indices]
        wrap = max(i % n for i in ix) - min(i % n for i in ix) > n / 2
        out = all(i // n >= first for i in ix)
        for li, vi in zip(p.loop_indices, ix):
            r, k = vi // n, vi % n
            at.data[li].vector = (U[r][n if wrap and k == 0 else k] * 0.01, P[r][k].dot(GA) * 0.01, 1.0 if out else 0.0)
    return ob


def collar():
    """弾倉口の裾。じょうごで弾倉を受ける"""
    inn = lambda z, g: [(x, y, z + P9.butt_z(x) - P9.butt_z(gx(z))) for x, y, _ in P9.mag_slice(z, g, seg=5)]
    R = [inn(-4.7, 0.05), inn(-5.05, 0.05), inn(-5.46, 0.27), hslice(-5.46, 2.60, 1.50, 1.05), hslice(-5.38, 2.70, 1.60, 1.12), hslice(-4.95, 2.70, 1.60, 1.12), hslice(-4.86, 2.62, 1.51, 1.05)]
    return loft(R, "collar", closed=True)


# ================================================================ 上部覆い (Slide)
SH = [(0.92, 8.75), (1.46, 7.95), (1.46, 5.62), (1.36, 5.48)]


def shroud():
    b = slab(rounded(mirror(SH), [.08, .12, .05, .05, .05, .05, .12, .08], 2), XR, LEAN, XF, LEAN, 0.07, ZC)
    common(b, prism([(-9, 5), (16, 5), (16, 8.08), (3.7, 8.78), (-9, 8.78)], -3, 3, "XZ"))
    sub(b, prism([(-1.24, 4.9), (1.24, 4.9), (1.24, 7.6), (0.8, 8.0), (-0.8, 8.0), (-1.24, 7.6)], -4.95, 14.5, "YZ"))
    # 指の掛かる深い刻み・前上の放熱口・点検口
    sub(b, *[pocket(para(-4.85 + i * 0.68, -4.53 + i * 0.68, 6.66, 7.80, 0.10, 2), s * 1.31, s * 1.46, "XZ", 0.05) for s in (1, -1) for i in range(6)])
    sub(b, pocket(rect(-2.65, 0, 3.5, 0.74, 0.2, 3), 8.67, 8.75, "XY", 0.04))
    sub(b, *[prism(rounded([(x, -0.62), (x + 0.5, -0.50), (x + 0.5, 0.50), (x, 0.62)], 0.14, 2), 7.7, 9, "XY") for x in (8.3, 9.5, 10.7)])
    sub(b, prism(rounded([(3.75, 6.78), (6.92, 6.78), (7.98, 9.3), (4.81, 9.3)], [.16, .16, 0, 0], 3), -0.42, -2, "XZ"))
    sub(b, pocket(para(5.35, 11.75, 6.76, 7.74, 0.16, 2), 1.425, 1.46, "XZ", 0.02))
    sub(b, pocket(para(8.15, 11.75, 6.76, 7.74, 0.16, 2), -1.425, -1.46, "XZ", 0.02))
    return b


def rear_plate():
    f = on_plane((cut_x(XR, 7.15), 0, 7.15), (0, -1, 0), (LEAN, 0, 1), (-1, 0, LEAN))
    o = rounded([(-1.16, -1.05), (1.16, -1.05), (1.16, 0.70), (0.74, 1.24), (-0.74, 1.24), (-1.16, 0.70)], 0.12, 2)
    p = rings_prism(o, [(-0.05, 0), (0.07, 0), (0.11, -0.04)], f, "rplate")
    sub(p, pocket(rect(0, 0.05, 0.62, 1.25, 0.16, 2), 0.05, 0.11, f, 0.02))
    ax = tuple(Vector((-1, 0, LEAN)).normalized())
    k = [screw(f(s * 0.78, -0.62, 0.10), ax, 0.20, 0.03, 0.11, 0.09, True, seg=10) for s in (1, -1)]
    k.append(place(lathe([(-0.1, 0), (-0.1, 0.15), (0.05, 0.15), (0.08, 0.12), (0.08, 0)], 12, "Z"), f(0, 0.30, 0.05), ax))
    return p, k


def bolt():
    b = prism(rounded([(-0.66, 5.98), (0.66, 5.98), (0.66, 7.45), (0.3, 7.8), (-0.3, 7.8), (-0.66, 7.45)], 0.06, 1), -1.2, XH - 0.03, "YZ", c=0.05)
    sub(b, *[bx(0.2 + i * 0.5, 0.45 + i * 0.5, -1, -0.56, 6.6, 7.2) for i in range(3)])
    return b


# ================================================================ 銃身まわり
def hood():
    """点検口をふさぐ薬室。後ろに弾の入る穴"""
    h = [(0.70, 7.93), (1.16, 7.50), (1.16, 6.15), (1.0, 6.0)]
    b = prism(rounded(mirror(h), 0.04, 1), XH, 8.0, "YZ", c=0.05)
    sub(b, prism(rect(0, BZ, 0.90, 0.86, 0.14, 2), XH - 0.5, 7.4, "YZ"))
    return b


def barrel():
    return lathe([(7.9, 0), (7.9, 0.86), (9.1, 0.86), (9.25, 0.62), (12.4, 0.62), (12.4, 0.80), (12.95, 0.80), (13.0, 0.62), (20.2, 0.52), (20.6, 0.52), (20.6, 0)], 22, "X", (0, 0, BZ))


BK0 = [(1.20, 8.24), (1.46, 7.92), (1.46, 6.52), (1.84, 6.13), (1.84, 5.24), (1.28, 4.64)]
BK1 = [(0.46, 8.02), (0.88, 7.56), (0.88, 6.74), (1.00, 6.58), (1.00, 6.24), (0.62, 5.86)]
XB0, XB1 = XF + 0.07, 20.25


def beak():
    """前へ細る銃身覆い。後ろの断面は本体と同じで、線がそのまま銃口へ集まる"""
    def ring(t, i):
        h = [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t) for a, b in zip(BK0, BK1)]
        o = rounded(mirror(h), [.05, .05, .05, .07, .07, .05] + [.05, .07, .07, .05, .05, .05], 1)
        return C.offs(C.ccw(o), i) if i else C.ccw(o)
    R = [[(cut_x(x, z), y, z) for y, z in ring(t, i)] for x, t, i in ((XB0, 0, -.06), (XB0 + .06, 0, 0), (XB1 - .05, 1, 0), (XB1, 1, -.05))]
    b = loft(R, "beak")
    # 空洞と L8 と同じ傾いた窓 (前ほど短い)。閉じた空洞だけを先に抜くと内壁が裏返るので、窓とつないでから抜く
    c = lathe([(14.0, 0), (14.0, 1.12), (19.7, 0.66), (19.7, 0)], 20, "X", (0, 0, BZ + 0.1))
    add(c, *[prism(para(13.95 + i * 1.12, 14.55 + i * 1.12, 6.74 + i * 0.03, 7.74 - i * 0.05, 0.15, 2), s * 0.5, s * 2, "XZ") for s in (1, -1) for i in range(5)])
    sub(b, c)
    return b


def tip():
    """チタンの制退器。上顎が長い嘴の先"""
    e = lambda z: cut_x(XB1 + 0.07, z)
    o = [(e(8.10), 8.10), (21.9, 7.82), (22.62, 7.40), (22.10, 6.16), (21.55, 5.92), (e(5.78), 5.78)]
    b = prism(rounded(o, [.10, .20, .10, .10, .15, .10], 2), -1.10, 1.10, "XZ", c=0.14)
    common(b, prism([(19, -1.10), (20.7, -1.08), (22.9, -0.56), (22.9, 0.56), (20.7, 1.08), (19, 1.10)], 5, 9, "XY"))
    sub(b, lathe([(20.0, 0), (20.0, 0.30), (20.9, 0.30), (20.9, 0.46), (21.85, 0.46), (21.85, 0.30), (22.05, 0.30), (22.9, 0.62), (22.9, 0)], 18, "X", (0, 0, BZ)))
    sub(b, *[prism(para(20.92 + i * 0.50, 21.16 + i * 0.50, 6.42, 7.36, 0.11, 2), s * 0.3, s * 2, "XZ") for s in (1, -1) for i in range(2)])
    return b


# ================================================================ 喉元の捕捉器
def eye():
    return on_plane((15.93, 0, 3.98), (0, 1, 0), (0.5, 0, 1), (1, 0, -0.5))


def seeker():
    o = [(9.50, 2.62), (9.80, 2.16), (14.60, 2.52), (15.28, 2.68), (16.58, 5.28), (16.58, 5.7), (14.55, 5.7), (13.75, 3.92), (11.62, 3.74), (12.18, 5.0), (12.18, 5.2), (10.60, 5.2)]
    b = prism(rounded(o, [.12, .25, .4, .2, 0, 0, 0, .35, .35, 0, 0, 0], 3), -1.30, 1.30, "XZ", c=0.16)
    common(b, prism([(9, -1.36), (12.9, -1.36), (16.8, -1.08), (16.8, 1.08), (12.9, 1.36), (9, 1.36)], 1, 6, "XY"))
    sub(b, pocket(rounded([(-0.90, -0.72), (0.90, -0.72), (0.90, 0.62), (0.62, 0.86), (-0.62, 0.86), (-0.90, 0.62)], 0.16, 2), -0.24, 0, eye(), 0.04))
    sub(b, *[pocket(para(10.25 + i * 0.50, 10.50 + i * 0.50, 2.66, 3.40, 0.10, 2), s * 1.06, s * 1.30, "XZ", 0.04) for s in (1, -1) for i in range(3)])
    return b


def optics():
    f, n = eye(), tuple(Vector((1, 0, -0.5)).normalized())
    ring = lambda u, v, r: place(lathe([(-0.30, r * 0.78), (-0.30, r), (-0.06, r), (-0.03, r * 0.94), (-0.03, r * 0.80), (-0.12, r * 0.78)], 20 if r > .4 else 14, "Z", closed=True), f(u, v, 0), n)
    glass = lambda u, v, r: place(lathe([(-0.28, r * 0.80), (-0.15, r * 0.80), (-0.10, r * 0.55), (-0.075, r * 0.25), (-0.07, 0)], 18 if r > .3 else 12, "Z"), f(u, v, 0), n)
    return [ring(-0.24, 0.08, 0.58), ring(0.58, 0.36, 0.26)], [glass(-0.24, 0.08, 0.58), glass(0.58, 0.36, 0.26)]


def cables():
    """橙の信号線。捕捉器の根元から前の柱へ"""
    out, ends = [], []
    for s in (1, -1):
        p = curve([(11.7, 4.46), (12.1, 4.46), (12.75, 4.18), (13.6, 4.38), (14.3, 4.62)], 0.5, 3)
        out.append(outward(sweep([(x, s * 0.42, z) for x, z in p], circle(0.18, 8), "sig")))
        ends += [cyl(0.26, 0.42, (12.05, s * 0.42, 4.46), "X", 10, chamfer=0.04), cyl(0.26, 0.40, (14.02, s * 0.42, 4.53), "X", 10, chamfer=0.04)]
    return out, ends


# ================================================================ 可動部
def trigger():
    f = curve([(5.78, 4.95), (5.66, 4.30), (5.60, 3.75), (5.60, 3.25), (5.80, 2.50)], [0, .3, .4, .4, 0], 3)
    b = [(5.44, 2.44), (5.16, 3.10), (5.08, 3.85), (4.80, 4.30), (4.78, 4.95)]
    t = prism(f + rounded(b, [.10, .3, .3, .2, 0], 2), -0.36, 0.36, "XZ", c=0.09, seg=2)
    return sub(t, thru(para(5.24, 5.42, 3.10, 4.0, 0.08, 1, -0.05), -0.36, 0.36, "XZ", 0.03))


def slide_stop():
    out = []
    for s in (1, -1):
        o = rounded([(5.36, 4.53), (5.22, 4.74), (4.9, 4.72), (3.2, 4.56), (1.78, 4.56), (1.62, 4.36), (1.74, 4.24), (3.1, 4.24), (3.4, 4.38), (4.85, 4.38), (5.18, 4.32)], [.1, .1, .2, .2, .08, .08, .08, .1, .2, .2, .1], 2)
        l = prism(o, s * 1.375, s * 1.50, "XZ", ca=0, cb=0.03)
        q = prism(rounded([(1.68, 4.26), (3.05, 4.26), (3.22, 4.54), (1.80, 4.54)], .05, 2), s * 1.45, s * 1.64, "XZ", ca=0, cb=0.05)
        sub(q, *[prism([(1.98 + i * .21, 4.1), (2.07 + i * .21, 4.1), (2.19 + i * .21, 4.7), (2.10 + i * .21, 4.7)], s * 1.58, s * 1.8, "XZ") for i in range(5)])
        out += [add(l, q), C.dome((TRIG[0], s * 1.50, TRIG[1]), (0, s, 0), 0.17, 0.04, seg=10)]
    out.append(cyl(0.12, 2.8, (TRIG[0], 0, TRIG[1]), "Y", 8))
    return out


def mag_release():
    k = lambda s: [(MAGREL[0] + (p - MAGREL[0]) * s, MAGREL[1] + (q - MAGREL[1]) * s) for p, q in RELO]
    b = loft([[(x, y, z) for x, z in C.ccw(rounded(k(s), 0.12, 2))] for y, s in ((-1.27, 0.94), (-1.24, 0.98), (1.38, 0.98), (1.44, 0.90))], "mrel")
    sub(b, *[prism([(MAGREL[0] - 0.40 + i * .19, 2.2), (MAGREL[0] - 0.32 + i * .19, 2.2), (MAGREL[0] - 0.10 + i * .19, 3.0), (MAGREL[0] - 0.18 + i * .19, 3.0)], 1.38, 1.6, "XZ") for i in range(4)])
    return b


def selector():
    out = []
    for s in (1, -1):
        k = prism(rect(SELX, SELZ, 0.92, 0.27, 0.12, 2), s * 1.64, s * 1.86, "XZ", ca=0, cb=0.02)
        n = prism(para(SELX - 0.32, SELX + 0.32, SELZ - 0.125, SELZ + 0.125, 0.05, 1), s * 1.80, s * 2.03, "XZ", ca=0, cb=0.06)
        sub(n, *[prism([(SELX - 0.19 + i * .15, 5.2), (SELX - 0.13 + i * .15, 5.2), (SELX - 0.13 + i * .15, 5.8), (SELX - 0.19 + i * .15, 5.8)], s * 1.975, s * 2.2, "XZ") for i in range(3)])
        out.append(add(k, n))
    return out


# ================================================================ 門形の台と照準環
LHW, LHH = 1.40, 1.10
WIN = [(-0.92, -LHH), (0.92, -LHH), (LHW, -0.58), (LHW, 0.58), (0.90, LHH), (-0.90, LHH), (-LHW, 0.58), (-LHW, -0.58)]
WINR = [.12] * 8


def sight():
    out = []
    a = slab(rounded([(-2.07, 5.56), (2.07, 5.56), (2.07, 7.86), (1.20, 9.22), (-1.20, 9.22), (-2.07, 7.86)], [.05, .05, .15, .15, .15, .15], 2), 0.20, LEAN, 3.40, LEAN, 0.08, 7.5)
    sub(a, prism([(-1.85, 5), (1.85, 5), (1.85, 6.16), (1.57, 6.50), (1.57, 8.02), (1.0, 8.86), (-1.0, 8.86), (-1.57, 8.02), (-1.57, 6.50), (-1.85, 6.16)], -3, 7, "YZ"))
    sub(a, thru(para(0.92, 2.46, 6.72, 7.80, 0.18, 3), -2.07, 2.07, "XZ", 0.07))
    out.append((a, "ti"))
    f = prism(rounded([(-1.16, 9.06), (1.16, 9.06), (1.70, 9.72), (1.70, 11.26), (1.10, 11.90), (-1.10, 11.90), (-1.70, 11.26), (-1.70, 9.72)], 0.12, 2), 0.5, 6.5, "YZ")
    k = lambda x, z: x + LEAN * 0.8 * (z - LC.z)
    sd = [(1.45, 8.9), (5.20, 8.9), (5.05, 9.42), (k(3.98, 10.35), 10.35), (k(3.62, 12), 12.0), (k(2.42, 12), 12.0), (k(2.28, 10.35), 10.35), (1.60, 9.42)]
    common(f, prism(rounded(sd, [0, 0, .12, .5, 0, 0, .5, .12], 3), -3, 3, "XZ", c=0.0))
    sub(f, thru(rounded([(y, z + LC.z) for y, z in WIN], WINR, 2), 0.0, 7.0, "YZ", 0.0, 0.0))
    sub(f, *[pocket(para(2.66, 3.26, 10.02, 11.14, 0.12, 2, LEAN * 0.8), s * 1.645, s * 1.70, "XZ", 0.02) for s in (1, -1)])
    out.append((f, "cer"))
    p = prism(rounded([(0.98, 9.12), (2.05, 9.12), (2.05, 9.30), (1.60, 9.50), (1.08, 9.50)], .05, 2), -0.62, 0.62, "XZ", c=0.06)        # 投光部
    out.append((p, "poly"))
    out.append((place(lathe([(0, 0), (0, 0.20), (0.06, 0.20), (0.09, 0.16), (0.09, 0)], 12, "Z"), (2.98, 1.645, 10.58), "Y"), "rubber"))
    out.append((place(lathe([(0, 0), (0, 0.20), (0.06, 0.20), (0.09, 0.16), (0.09, 0)], 12, "Z"), (2.98, -1.645, 10.58), "-Y"), "steel"))
    for s in (1, -1):
        for x in (0.05, 1.92):
            out.append((screw((x, s * 2.07, 5.87), (0, s, 0), 0.20, 0.05, 0.11, 0.09, True, seg=10), "steel"))
    return out


def lens():
    o = rounded(WIN, WINR, 2)
    sag = lambda y, z: -(y * y + z * z) / 26.0
    ks = (0.5, 1.0)
    fr = [[(0.08 + sag(y * k, z * k), y * k, z * k) for y, z in o] for k in ks[::-1]]
    bk = [[(-0.08 + sag(y * k, z * k), y * k, z * k) for y, z in o] for k in ks]
    ob = loft(bk + fr, "lens")
    ob.data.transform(Matrix.Translation(LC) @ Matrix.Rotation(rad(-LTILT), 4, "Y"))
    return ob


# ================================================================ 発光部 (MI_Arc_Glow)
def glow():
    out = []
    for s in (1, -1):
        out.append(rings_prism(rect(0, 0, 17.25, 0.105, 0.05, 1), [(-0.09, 0), (-0.035, 0), (-0.02, -0.02)], shoulder(s), "line"))
        out.append(rings_prism(rect(0, 0, 0.09, 0.66, 0.04, 1), [(-0.09, 0), (-0.035, 0), (-0.02, -0.02)], tail(s), "tail"))
    out.append(rings_prism(rect(0.58, -0.34, 0.42, 0.075, 0.03, 1), [(-0.23, 0), (-0.17, 0)], eye(), "slit"))
    return out


# ================================================================ 登録
def build_body():
    P = lambda ob, m, w=1.0, a=40, part="Frame": put(part, ob, m, w, a)
    P(frame(), "fr")
    P(grip(), "poly_grip")
    P(collar(), "gun")
    P(hood(), "chrome")
    P(barrel(), "steel_in")
    for s in (1, -1):
        P(cyl(0.15, 5.4, (10.5, s * 0.74, 6.05), "X", 8), "steel_in")
    P(beak(), "cer")
    P(tip(), "ti_hot")
    P(seeker(), "cer")
    r, gl = optics()
    for o in r:
        P(o, "steel")
    for o in gl:
        P(o, "optic", 1.0, 60)
    cb, en = cables()
    for o in cb:
        P(o, "orange", 1.0, 60)
    for o in en:
        P(o, "steel")
    S = lambda p, ax, r=0.20, seg=10: P(screw(p, ax, r, 0.05, r * 0.55, 0.09, True, seg=seg), "steel")
    for s in (1, -1):
        S((-4.55, s * 1.84, 5.68), (0, s, 0))
        S((7.15, s * 1.84, 5.68), (0, s, 0))
        S((9.05, s * 1.36, 4.62), (0, s, 0), 0.17)
        S((-2.9, s * 1.36, 4.60), (0, s, 0), 0.17)
        S((14.75, s * 1.215, 3.05), (0, s, 0), 0.17)
        S((11.25, s * 1.30, 4.25), (0, s, 0), 0.17)
        S((20.32, s * 1.10, 6.30), (0, s, 0), 0.15, 8)
    SL = lambda ob, m, a=40: P(ob, m, 1.0, a, "Slide")
    SL(shroud(), "cer")
    p, k = rear_plate()
    SL(p, "gun")
    for o in k:
        SL(o, "steel")
    SL(bolt(), "chrome")
    P(trigger(), "ti", part="Trigger")
    for o in slide_stop():
        P(o, "gun", part="SlideStop")
    P(mag_release(), "gun", part="MagRelease")
    for o in selector():
        P(o, "ti", part="Selector")
    for o, m in sight():
        P(o, m, part="Sight")
    P(lens(), "glass", a=60, part="Lens")
    for o in glow():
        P(o, "glow", part="Glow")


# ================================================================ 弾倉と実包
R_L, PITCH, RZ0, RY = 3.05, 0.80, 5.14, 0.42       # 実包の全長・段の間隔・一番上の高さ・左右の列
MAG_O = P9.MAG_O
MZT, MZB = 5.72, -11.95
SZ = -8.35                              # 残量計の中心の高さ
SLX, SLHL = 0.20, 2.18                  # 外筒の前寄せ量と半長


def slots():
    return [(gx(RZ0 - PITCH * (i // 2), MAG_DX), RY if i % 2 == 0 else -RY, RZ0 - PITCH * (i // 2)) for i in range(40)]


def mag_inner():
    """透ける胴。側面の中身は材質が描く"""
    s = lambda z, y, g=0.0: P9.mag_slice(z, g, y, seg=2)
    b = loft([s(-11.4, 1.03), s(5.30, 1.03), s(5.62, 0.90), s(MZT, 0.80)], "inner")
    c = loft([[(x, y, z) for x, y, _ in P9.mag_slice(z, -0.09, 1.03, seg=2)] for z in (3.85, 5.42)], "cav")
    sub(b, add(c, prism(rounded([(-1.6, -0.62), (4.8, -0.62), (4.8, 0.62), (-1.6, 0.62)], 0, 1), 5.2, 6.2, "XY")))
    sub(b, prism(rounded([(2.75, 6.3), (3.0, 5.55), (3.5, 5.0), (4.9, 4.86), (4.9, 6.3)], [0, .3, .3, 0, 0], 3), -2, 2, "XZ"))
    sub(b, bx(gx(2.62, MAG_DX) + 1.55, 4.8, 0.10, 0.62, 2.40, 2.84))
    return b


def gauge_plane():
    return on_plane((gx(SZ, SLX) - SLHL, 0, SZ), (0, -1, 0), (KX, 0, 1), (-1, 0, KX))


def sleeve():
    """銃把の下へ伸びる外筒。両側の窓から実包が見える"""
    h = lambda z, hl, hw, r: [(x, y, zz) for x, y, zz in hslice(z, hl, hw, r, SLX, 3)]
    b = loft([h(-5.56, SLHL - .07, 1.29, .62), h(-5.64, SLHL, 1.36, .68), h(-11.10, SLHL, 1.36, .68), h(-11.18, SLHL - .07, 1.29, .62)], "sleeve")
    w = rounded([axis_pt(t, f + 0.30) for t, f in ((-10.35, -1.32), (-10.35, 1.32), (-6.35, 1.32), (-6.35, -1.32))], 0.30, 3)
    sub(b, *[pocket(w, s * 1.0, s * 1.36, "XZ", 0.07) for s in (1, -1)])
    sub(b, pocket(rect(0, 0, 0.44, 4.36, 0.16, 2), -0.12, 0, gauge_plane(), 0.03))
    f = on_plane((gx(SZ, SLX) + SLHL, 0, SZ), (0, 1, 0), (KX, 0, 1), (1, 0, -KX))
    sub(b, *[pocket(rect(0, -1.5 + i * 0.6, 1.25, 0.26, 0.12, 2), -0.09, 0, f, 0.04) for i in range(6)])
    return b


def mag_base():
    h = lambda z, hl, hw, r: hslice(z, hl, hw, r, SLX, 3)
    b = loft([h(-11.10, SLHL + .06, 1.40, .70), h(-11.26, SLHL + .22, 1.54, .80), h(-11.74, SLHL + .22, 1.54, .80), h(MZB, SLHL + .06, 1.40, .70)], "mbase")
    z = P9.butt_z(gx(MZB, SLX)) - P9.butt_z(gx(MZB)) + MZB
    return b, screw((gx(MZB, SLX), 0, z), (0, 0, -1), 0.24, 0.03, 0.13, 0.12, True, seg=10)


def follower():
    return prism(rounded([(-0.80, 0), (0.80, 0), (0.66, 0.24), (-0.66, 0.24)], .05, 1), 0.55, 3.35, "YZ"), 3.95


def gauge():
    out, f = [], gauge_plane()
    for k in range(5):
        out.append(rings_prism(rect(0, -1.68 + 0.84 * k, 0.22, 0.75, 0.06, 1), [(-0.11, 0), (-0.05, 0), (-0.035, -0.02)], f, "seg"))
    return out


def cartridge():
    """無薬莢弾: 固めた発射薬の角柱に弾頭が埋まる。底に点火薬"""
    b = prism(rounded([(-0.40, -0.38), (0.40, -0.38), (0.40, 0.38), (-0.40, 0.38)], 0.13, 2), -R_L / 2, 0.95, "YZ", c=0.05)
    sub(b, cyl(0.21, 0.2, (-R_L / 2, 0, 0), "X", 14))
    ig = lathe([(-R_L / 2 + 0.12, 0), (-R_L / 2 + 0.03, 0.10), (-R_L / 2 + 0.03, 0.17), (-R_L / 2 + 0.12, 0.205)], 14, "X")
    sub(b, lathe([(0.80, 0), (0.80, 0.285), (1.1, 0.33), (1.1, 0)], 14, "X"))
    n = lathe([(0.78, 0), (0.78, 0.235), (1.02, 0.235), (1.22, 0.205), (1.38, 0.145), (1.49, 0.07), (R_L / 2, 0)], 14, "X")
    return [(b, "prop"), (ig, "igniter"), (n, "bullet")]


# ================================================================ 材質 (ベイク元)
M = {}
LEFT, RIGHT, NL, NR = C.LEFT, C.RIGHT, C.NL, C.NR
SERIAL = "HW 050447"
ETCH, WHITE = L8.ETCH, L8.WHITE


def glassy(name):
    """捕捉器の対物レンズ。暗い硝子に被膜の色と奥の絞り羽根"""
    def build(g):
        X, Y, Z = xyz(g)
        d = g.voronoi(g.pos(900), 1.0)
        lw = g.node("ShaderNodeLayerWeight").outputs[1]
        base = g.mix((0.006, 0.009, 0.014), (0.020, 0.060, 0.085), g.ramp(g.noise(g.pos(130), 1.0, 2.0), 0.3, 0.7))
        base = g.mix(base, (0.055, 0.020, 0.075), g.mul(g.ramp(Z, 3.9, 4.5), 0.6))
        dust = g.mul(g.ramp(d, 0.10, 0.02), 0.10)
        return dict(base=g.mix(base, (0.2, 0.2, 0.18), dust), rough=g.add(0.06, g.mul(g.ramp(g.noise(g.pos(300), 1.0, 5.0), 0.5, 0.8), 0.10)), metal=0.0, normal=None if lw is None else None)
    return proc_mat("h5_" + name, build)


def clear(name, full):
    """燻し色の透明樹脂の胴。側面には中の実包 (空なら送り板とばね) を描く。実包は板のすぐ裏なので視差は要らない"""
    def build(g):
        X, Y, Z = xyz(g)
        n1, n2 = g.noise(g.pos(60, (2, 0, 0)), 1.0, 4.0), g.noise(g.pos(2400), 1.0, 2.0)
        ax = g.sub(g.sub(X, g.mul(Z, KX)), MAG_DX)
        ay = g.math("ABSOLUTE", Y)
        win = g.mul(g.mul(band(g, ax, -1.50, 1.55, 0.03), band(g, Z, -11.0, 4.45, 0.03)), g.ramp(ay, 0.84, 0.90))
        t = g.add(g.math("DIVIDE", g.sub(RZ0, Z), PITCH), 0.5)
        row = g.math("FLOOR", t)
        w = g.math("ABSOLUTE", g.mul(g.sub(g.sub(t, row), 0.5), PITCH))
        xr = g.sub(g.sub(X, g.mul(g.sub(RZ0, g.mul(row, PITCH)), KX)), MAG_DX)
        inrow = band(g, t, 0.0, 20.0, 0.01)
        col = (0.007, 0.008, 0.009)
        # 圧縮されたばね: 斜めの線
        zig = g.math("ABSOLUTE", g.sub(g.math("FLOORED_MODULO", g.add(g.math("DIVIDE", Z, 0.62 if not full else 0.24), g.mul(ax, 0.10)), 1.0), 0.5))
        spr = g.mul(g.ramp(zig, 0.13, 0.05), band(g, ax, -1.25, 1.25, 0.05))
        spr_c = g.mix((0.05, 0.05, 0.052), (0.30, 0.30, 0.30), g.ramp(zig, 0.08, 0.0))
        if full:
            r1 = g.node("ShaderNodeTexWhiteNoise", noise_dimensions="1D")
            g.put(r1.inputs["W"], row)
            sh = g.ramp(g.math("SQRT", g.max(g.sub(1.0, g.pow(g.math("DIVIDE", w, 0.42), 2.0)), 0.0)), 0.25, 1.0, 0.10, 1.0, False)
            prop = g.mix((0.135, 0.128, 0.098), (0.185, 0.172, 0.128), g.add(g.mul(r1.outputs[0], 0.6), g.mul(n1, 0.4)))
            prop = g.mix(prop, (0.03, 0.33, 0.31), g.mul(band(g, xr, 0.46, 0.64, 0.01), 0.9))
            col = g.mix(col, spr_c, g.mul(spr, g.ramp(t, 20.6, 20.7)))
            col = g.mix(col, (0.30, 0.31, 0.32), g.mul(band(g, t, 20.02, 20.5, 0.02), 0.6))
            body = g.mul(g.mul(band(g, xr, -R_L / 2, 0.95, 0.015), g.ramp(w, 0.385, 0.365)), inrow)
            col = g.mix(col, g.mix((0, 0, 0), prop, sh), body)
            q = g.math("DIVIDE", g.max(g.sub(xr, 0.95), 0.0), 0.575)
            hh = g.mul(0.235, g.math("SQRT", g.max(g.sub(1.0, g.mul(q, q)), 0.0)))
            nose = g.mul(g.mul(g.ramp(g.sub(hh, w), 0.0, 0.02), g.ramp(xr, 0.95, 0.96)), inrow)
            col = g.mix(col, g.mix((0.05, 0.02, 0.01), (0.60, 0.27, 0.12), g.ramp(g.math("DIVIDE", w, 0.235), 1.0, 0.1)), nose)
        else:
            col = g.mix(col, spr_c, g.mul(spr, g.ramp(Z, 3.65, 3.6)))
            col = g.mix(col, (0.20, 0.205, 0.21), g.mul(band(g, Z, 3.68, 4.10, 0.02), band(g, ax, -1.4, 1.4, 0.03)))
        # 燻し樹脂: 暗く落として、うっすら曇らせる
        col = g.mix((0, 0, 0), col, 0.80)
        col = g.mix(col, (0.040, 0.044, 0.046), 0.12)
        poly = g.mix((0.018, 0.019, 0.0205), (0.027, 0.028, 0.031), n1)
        s = g.max(g.scratches(110, (0.3, 0, 1), 0.02, 4.0), g.mul(g.scratches(130, (1, 0, 0), 0.02, 9.0), 0.6))
        base = g.mix(poly, col, win)
        base = g.mix(base, (0.10, 0.10, 0.10), g.mul(s, 0.16))
        ms = []
        for sg, d, n in ((1, LEFT, NL), (-1, RIGHT, NR)):
            for k, zz in ((10, RZ0 - 4.5 * PITCH), (20, RZ0 - 9.5 * PITCH), (30, RZ0 - 14.95 * PITCH), (40, -9.93)):
                ms.append(T(g, f"h5_n{k}", str(k), (gx(zz, MAG_DX) - 1.16, sg * 1.03, zz), d, 0.36, n))
        mk = mx(g, ms)
        base = g.mix(base, (0.62, 0.62, 0.60), g.mul(mk, 0.9))
        ro = g.lerp(g.add(0.46, g.mul(g.sub(n2, 0.5), 0.12)), g.add(0.14, g.mul(n1, 0.08)), win)
        ro = g.lerp(ro, 0.42, g.max(g.mul(s, 0.5), mk))
        h = g.sub(g.mul(g.mul(n2, 0.35), g.inv(win)), g.mul(s, 0.25))
        return dict(base=base, rough=ro, metal=0.0, normal=g.bump(h, 0.00005, 0.8, g.round_edges(0.0004)))
    return proc_mat("h5_" + name, build)


def materials():
    ic = C.fire_icons()
    vi = L8.volt_icon()

    def cer_marks(g):
        ms = [T(g, "h5_big", "H5", (10.95, 1.425, 7.25), LEFT, 0.86, NL),
              T(g, "h5_nm", [("HUMMINGBIRD", 1.0), ("4.7x25 CL   SMART", 0.62)], (7.95, 1.425, 7.24), LEFT, 0.58, NL, gap=0.45),
              GATE(g, (11.05, -1.425, 7.25), RIGHT, 0.78, NR), T(g, "h5_mk", [("HOHENWEHR", 1.0), ("ARSENAL", 1.0)], (9.55, -1.425, 7.25), RIGHT, 0.56, NR, gap=0.5),
              T(g, "h5_sk", [("SEEKER S5", 1.0), ("5\u00b0 / 45 m", 0.72)], (13.05, 1.30, 3.08), LEFT, 0.50, NL, gap=0.4), T(g, "h5_sk2", [("SEEKER S5", 1.0), ("5\u00b0 / 45 m", 0.72)], (13.05, -1.30, 3.08), RIGHT, 0.50, NR, gap=0.4),
              GATE(g, (-1.65, 0, 8.67), ((0, -1, 0), (1, 0, 0)), 0.52, (0, 0, 1)), T(g, "h5_tp", "HOHENWEHR", (-3.1, 0, 8.67), ((1, 0, 0), (0, 1, 0)), 0.30, (0, 0, 1))]
        return [(mx(g, ms), ETCH, 1.2)]
    def top(g):
        """手とホルスターで擦れる所: 上面・銃口寄り・喉元の底"""
        X, Y, Z = xyz(g)
        return g.max(g.mul(g.ramp(Z, 8.35, 8.72), 0.8), g.max(g.mul(g.ramp(X, 17.0, 20.2), 0.55), g.mul(g.ramp(Z, 2.95, 2.40), 0.7)))
    CER = ((0.0175, 0.0188, 0.0210), (0.0245, 0.0262, 0.0290))
    M["cer"] = coat("h5_cer", CER, marks=cer_marks, wear=0.385, seed=31.0, rub=top)

    def fr_marks(g):
        ms = [T(g, "h5_cal", "CAL. 4.7x25 CASELESS", (9.45, 1.80, 5.69), LEFT, 0.225, NL), T(g, "h5_ser", SERIAL, (9.55, -1.80, 5.69), RIGHT, 0.33, NR),
              T(g, "h5_city", "HW ARSENAL", (-2.6, 1.84, 5.68), LEFT, 0.24, NL), T(g, "h5_city2", "H5-A", (-2.7, -1.84, 5.68), RIGHT, 0.30, NR)]
        for d, n, s in ((LEFT, NL, 1), (RIGHT, NR, -1)):
            for i, k in enumerate(("safe", "semi", "auto")):
                ms.append(g.stamp(ic[k], ((SELX + SELT / 2 * i) * 0.01, s * 0.0184, 0.0591), d[0], d[1], (0.0026, 0.0026), n))
        return [(mx(g, ms), (0.50, 0.495, 0.48), 1.2)]
    M["fr"] = coat("h5_fr", ((0.038, 0.040, 0.0435), (0.049, 0.051, 0.0555)), (0.50, 0.58), wear=0.40, scr=0.15, seed=33.0, marks=fr_marks, rub=lambda g: g.mul(g.ramp(xyz(g)[2], 2.3, 1.55), 0.7))
    GN = ((0.105, 0.106, 0.110), (0.125, 0.126, 0.130))
    M["gun"] = C.metal("h5_gun", GN, (0.40, 0.48), wear=0.38, scr=0.2, seed=35.0, lines=0.05)
    TI = ((0.200, 0.194, 0.185), (0.250, 0.242, 0.229))
    M["ti"] = C.metal("h5_ti", TI, (0.34, 0.44), bare=(0.50, 0.485, 0.46), wear=0.36, scr=0.16, seed=37.0, lines=0.10, dirt=0.45)

    def heat(g):
        X = g.add(xyz(g)[0], g.mul(g.sub(g.noise(g.pos(160), 1.0, 4.0), 0.5), 0.9))
        n = g.noise(g.pos(140), 1.0, 5.0)
        b = g.ramp(X, 20.7, 23.2, 0.0, 1.0, False)
        base = g.mix(TI[0], TI[1], n)
        base = g.mix(base, (0.270, 0.195, 0.110), g.ramp(b, 0.25, 0.45))
        base = g.mix(base, (0.170, 0.110, 0.130), g.ramp(b, 0.48, 0.66))
        base = g.mix(base, (0.095, 0.120, 0.170), g.ramp(b, 0.66, 0.90))
        s = g.scratches(110, (1, 0, 0), 0.03, 3.0)
        e = g.max(g.wear(0.0004, 0.36, 320), g.mul(s, 0.3))
        base = g.mix(base, (0.50, 0.485, 0.46), e)
        cav = g.inv(g.ramp(g.ao(0.0018, 3), 0.25, 0.85))
        k = g.mul(cav, g.ramp(g.noise(g.pos(300, (2, 1, 0)), 1.0, 5.0), 0.15, 0.55, 0.5, 1.0))
        base = g.mix(base, (0.026, 0.024, 0.023), g.mul(k, 0.85))
        ro = g.lerp(g.lerp(0.30, 0.42, n), 0.66, k)
        h = g.sub(g.mul(g.noise(g.pos((4200, 60, 60)), 1.0, 2.0), 0.08), g.mul(s, 0.4))
        return dict(base=base, rough=ro, metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0005)))
    M["ti_hot"] = proc_mat("h5_ti_hot", heat)
    M["steel"] = C.metal("h5_steel", ((0.105, 0.106, 0.108), (0.142, 0.142, 0.142)), (0.42, 0.54), bare=(0.48, 0.47, 0.45), wear=0.40, grain=0.2, seed=39.0)
    M["steel_in"] = C.metal("h5_in", ((0.26, 0.255, 0.245), (0.35, 0.34, 0.325)), (0.30, 0.42), bare=(0.55, 0.54, 0.52), seed=41.0, dirt=0.8, lines=0.12, soot=lambda g: g.mul(g.ramp(xyz(g)[0], 13.0, 20.0), 0.5))
    M["chrome"] = C.metal("h5_chrome", ((0.175, 0.176, 0.178), (0.225, 0.225, 0.226)), (0.30, 0.40), bare=(0.60, 0.60, 0.59), scr=0.45, seed=43.0, dirt=0.75, lines=0.14,
                          marks=lambda g: [(T(g, "h5_hd", "4.7 CL", (6.0, -1.16, 7.22), RIGHT, 0.30, NR), (0.55, 0.55, 0.54), 1.2)])

    def grip_hex(g):
        at = g.node("ShaderNodeAttribute", attribute_name="pu")
        s = g.node("ShaderNodeSeparateXYZ")
        g.put(s.inputs[0], at.outputs["Vector"])
        u, v = g.mul(s.outputs[0], 100.0), g.mul(s.outputs[1], 100.0)
        return hexes(g, u, v, 0.30), g.mul(g.mul(band(g, v, -4.55, 2.35, 0.12), g.ramp(s.outputs[2], 0.9, 1.0)), 1.0), 6.0
    PC = ((0.0205, 0.0215, 0.0230), (0.0300, 0.0310, 0.0335))
    M["poly_grip"] = C.poly("h5_grip", PC, relief=grip_hex, seed=11.0)
    M["poly"] = C.poly("h5_poly", seed=12.0)
    M["rubber"] = C.poly("h5_rubber", ((0.014, 0.014, 0.014), (0.021, 0.021, 0.021)), (0.72, 0.84), soft=True, seed=13.0)
    M["orange"] = C.poly("h5_orange", ((0.60, 0.120, 0.012), (0.72, 0.165, 0.020)), (0.44, 0.56), seed=14.0)
    M["optic"] = glassy("optic")
    M["glass"] = flat_mat("MI_ReflexGlass", (0.55, 0.75, 0.80), 0.04, 0.0, alpha=0.16)
    M["glow"] = flat_mat("MI_Arc_Glow", TEAL, 0.4, 0.0, emit=2.4)
    # --- 弾倉と実包
    ax = lambda t, f=0.30: axis_pt(t, f)

    def slv_marks(g):
        ms = []
        for s, d, n in ((1, LEFT, NL), (-1, RIGHT, NR)):
            ms.append(T(g, "h5_cap", "H5  40 x 4.7 CL", (ax(-11.02)[0], s * 1.36, ax(-11.02)[1] + 0.12), d, 0.27, n))
        return [(mx(g, ms), ETCH, 0.8)]
    M["sleeve"] = coat("h5_sleeve", CER, marks=slv_marks, seed=45.0, wear=0.36)
    M["mbase"] = C.poly("h5_mbase", ((0.016, 0.0165, 0.017), (0.024, 0.0245, 0.026)), (0.62, 0.74), soft=True, seed=15.0)
    M["clear_f"], M["clear_e"] = clear("clear_f", True), clear("clear_e", False)

    def prop(g):
        X, Y, Z = xyz(g)
        n, v = g.noise(g.pos(200), 1.0, 5.0), g.voronoi(g.pos(1500), 1.0)
        base = g.mix((0.150, 0.142, 0.108), (0.205, 0.190, 0.142), g.add(g.mul(n, 0.6), g.mul(v, 0.4)))
        tb = g.mul(band(g, X, 0.46, 0.64, 0.01), 0.92)
        base = g.mix(base, (0.03, 0.36, 0.335), tb)
        mk = mx(g, [T(g, "h5_rd", "4.7x25 HW", (-0.55, 0.40, 0), LEFT, 0.30, NL), T(g, "h5_rd", "4.7x25 HW", (-0.55, -0.40, 0), RIGHT, 0.30, NR)])
        base = g.mix(base, (0.035, 0.034, 0.030), g.mul(mk, 0.85))
        cav = g.inv(g.ramp(g.ao(0.001, 3), 0.3, 0.9))
        base = g.mix(base, (0.03, 0.028, 0.022), g.mul(cav, 0.6))
        return dict(base=base, rough=g.lerp(g.lerp(0.42, 0.56, n), 0.36, tb), metal=0.0, normal=g.bump(g.mul(v, 0.5), 0.00005, 0.8, g.round_edges(0.0002)))
    M["prop"] = proc_mat("h5_prop", prop)
    M["igniter"] = C.poly("h5_ign", ((0.10, 0.030, 0.018), (0.14, 0.042, 0.024)), (0.55, 0.68), seed=16.0)
    M["bullet"] = C.metal("h5_bullet", ((0.60, 0.29, 0.145), (0.70, 0.36, 0.19)), (0.24, 0.34), bare=(0.85, 0.52, 0.35), wear=0.30, seed=47.0, lines=0.1)
    return M


# ================================================================ 部品表・可動・JSON
PARTS = {
    "Frame": (None, (0, 0, 0), None, None, 0, {}),
    "Slide": (None, (0, 0, BZ), "translate", (-1, 0, 0), TRAVEL, {"lock": LOCK}),
    "Trigger": (None, (TRIG[0], 0, TRIG[1]), "rotate", (0, 1, 0), 14.0, {"break_at": 0.72}),
    "SlideStop": (None, (TRIG[0], 0, TRIG[1]), "rotate", (0, 1, 0), 4.5, {}),
    "MagRelease": (None, (MAGREL[0], 0, MAGREL[1]), "translate", (0, -1, 0), 0.15, {}),
    "Selector": (None, (SELX, 0, SELZ), "translate", (1, 0, 0), SELT, {"stops": {"safe": 0, "semi": SELT / 2, "auto": SELT}}),
    "Sight": (None, (1.8, 0, 7.5), None, None, 0, {}),
    "Lens": ("Sight", tuple(LC), None, None, 0, {}),
    "Glow": (None, (0, 0, 0), None, None, 0, {}),
}
MAGSET = ("Mag", "MagEmpty")
MESH_NAME = {"Round": "SM_Round_47"}


def origin(k):
    return PARTS[k][1] if k in PARTS else MAG_O if k in MAGSET else (0, 0, 0)


def weapon_json():
    cm, ax, dr = P9.cm, P9.ue_axis, P9.ue_dir
    parts = []
    for k, (par, o, kind, a, m, ex) in PARTS.items():
        base = PARTS[par][1] if par else (0, 0, 0)
        parts.append({"name": k, "mesh": f"SM_H5_{k}", "parent": par, "attach": cm(o, base),
                      "motion": {"type": kind, "axis": ax(kind, a), "min": 0, "max": m, **ex} if kind else None})
    return {
        "id": "H5", "display_ja": "H5 ハミングバード", "display_en": "H5 HUMMINGBIRD", "action": "striker", "caliber": "4.7x25 caseless", "parts": parts,
        "points": {
            "muzzle": cm((XMZ, 0, BZ)), "muzzle_dir": [1.0, 0.0, 0.0], "eject": cm((5.8, -1.3, 7.45)), "eject_dir": dr((-0.18, -0.80, 0.57)),
            "sight_rear": cm((0.0, 0, LC.z)), "sight_front": cm((20.0, 0, LC.z)), "reflex_center": cm(LC), "reflex_normal": [-1.0, 0.0, 0.0],
            "reflex_half_size": [LHW, LHH, 0.0], "support": cm((3.4, 0, -0.4)), "rack": cm((-3.3, 0, 7.45)),
            "magwell": cm((gx(-5.4, MAG_DX), 0, -5.4)), "magwell_dir": dr((P9.LEAN[0], 0, P9.LEAN[2])), "chamber": cm((XH + R_L / 2, 0, BZ)),
            "trigger": cm((5.6, 0, 3.6)), "grip": [0.0, 0.0, 0.0], "seeker": cm((15.93, 0, 3.98)), "seeker_dir": [1.0, 0.0, 0.0]},
        "mag": {"mesh": "SM_H5_Mag", "mesh_empty": "SM_H5_MagEmpty", "capacity": 40, "seat": cm(MAG_O), "rounds": [cm(p, MAG_O) for p in slots()], "round_mesh": "SM_Round_47",
                "top": cm((gx(5.6, MAG_DX), 0, 5.6), MAG_O), "bottom": cm((gx(MZB, SLX), 0, MZB), MAG_O), "travel_in": 11.5,
                "gauge": {"slot": "MI_Arc_Glow", "uv": "UV0.x = 0 (下) → 1 (上)。残弾 n なら UV0.x < n/40 を光らせる"}},
        "round": {"mesh": "SM_Round_47"},
        "glow": {"mesh": "SM_H5_Glow", "slot": "MI_Arc_Glow", "color": list(TEAL), "uv": "UV0.x = 後端 0 → 銃口 1"},
        "materials": {"MI_H5": "T_H5", "MI_H5Mag": "T_H5Mag", "MI_Arc_Glow": "発光 (M_Arc: Intensity, Fill)", "MI_ReflexGlass": "半透明。照準像は reflex_center を通り銃身と平行に見える"},
    }


def hulls(k):
    o = origin(k)
    g = lambda ps: [tuple((a - b) * 0.01 for a, b in zip(p, o)) for p in ps]
    b = lambda x0, x1, y, z0, z1: [(x, s * y, z) for x in (x0, x1) for s in (1, -1) for z in (z0, z1)]
    if k == "Frame":
        L = [b(-6.4, 12.7, 1.8, 4.7, 8.6), b(12.7, 22.5, 1.1, 5.3, 8.0), b(9.6, 16.3, 1.28, 2.2, 5.0), b(3.0, 9.4, 0.64, 1.5, 4.6), b(0.6, 4.4, 1.7, 8.6, 11.9),
             [(gx(z, e), s * 1.45, z) for z in (-5.4, 4.6) for e in (-2.6, 2.6) for s in (1, -1)]]
        return [ucx_hull("a", g(p), i) for i, p in enumerate(L)]
    if k in MAGSET:
        return [ucx_hull("a", g([(gx(z, MAG_DX) + e, s * 1.03, z) for z in (-5.5, MZT) for e in (-1.8, 1.8) for s in (1, -1)]), 0),
                ucx_hull("b", g([(gx(z, SLX) + e, s * 1.45, z) for z in (MZB, -5.6) for e in (-2.3, 2.3) for s in (1, -1)]), 1)]
    if k == "Round":
        return [ucx_hull("a", g(b(-R_L / 2, 1.2, 0.40, -0.38, 0.38)))]
    return []


# ================================================================ 組み立て
CFG = {"body": ("H5", "MI_H5", 4096), "mag": ("H5Mag", "MI_H5Mag", 2048)}


def tidy(k, ps, cull=True):
    """割り直し → 見えない面の間引き → 法線 → 材質"""
    obs = [o for o, _ in ps]
    for o in obs:
        if check_solid(o)[1]:
            clean(o, 1e-4)
        q = C.safe_tri(o)
        if q:
            log(f"  {k}/{o.name}: 割り直した面 {q}")
    n = C.cull(obs) if cull else 0
    for o, mk in ps:
        sm(o, 60 if k == "Lens" else 40)
        assign(o, M[mk])
    return obs, n


def close_up(k, ps):
    obs, n = tidy(k, [(o, m) for o, m, _ in ps], k not in ("Lens", "Glow"))
    ob = C.finish(J(obs, k), k)
    log(f"{k}: 見えない面 -{n}  → {tris(ob)} tris")
    return ob


def build_all():
    C.PIECES.clear()
    build_body()
    log("組んだ三角形", {k: sum(tris(o) for o, _, _ in ps) for k, ps in C.PIECES.items()})
    for k, ps in C.PIECES.items():
        big = sorted(((tris(o), check_solid(o)[0], m, o.name) for o, m, _ in ps), reverse=True)[:6]
        log("  ", k, big)
    body, extra = [], {}
    for part, ps in C.PIECES.items():
        ob = close_up(part, ps)
        if part == "Lens":
            L8.lay_uv(ob, lambda c: (0.5 - c.y / (2 * LHW), 0.5 + (c.z - LC.z) / (2 * LHH)))
            extra[part] = ob
        elif part == "Glow":
            L8.lay_uv(ob, lambda c: (min(1, max(0, (c.x + 6.5) / (XMZ + 6.5))), 0.5 + 0.1 * (c.z - BZ)))
            extra[part] = ob
        else:
            body.append(ob)
    b, s = mag_base()
    fl, fz = follower()
    fl.data.transform(Matrix.Translation((0, 0, fz - 0.12)))
    inn = mag_inner()
    log("弾倉の胴", tris(inn), check_solid(inn))
    ps = [(inn, "clear_e"), (sleeve(), "sleeve"), (b, "mbase"), (s, "steel"), (fl, "poly")]
    obs, n = tidy("Mag", ps)
    full = assign(dup(inn, "InnerF"), M["clear_f"])
    mag = [C.finish(J(obs[1:]), "Shell"), C.finish(inn, "InnerE"), C.finish(full, "InnerF")]
    gs = [assign(sm(o, 40), M["glow"]) for o in gauge()]
    ga = C.finish(J(gs), "Gauge")
    L8.lay_uv(ga, lambda c: (min(1, max(0, ((c.z - SZ) * math.sqrt(1 + KX * KX) + 2.06) / 4.12)), 0.5 + 0.25 * c.y))
    extra["Gauge"] = ga
    ammo = [C.finish(J([sm(assign(o, M[m]), 38) for o, m in cartridge()]), "Round", flat=False)]
    sets = {"body": body, "mag": mag + ammo}
    log("三角形", {k: sum(tris(o) for o in v) for k, v in sets.items()}, "弾倉", tris(mag[0]) + tris(mag[1]) + tris(ga),
        {o.name: (tris(o), check_solid(o)) for v in list(sets.values()) + [list(extra.values())] for o in v})
    return sets, extra


def export_all(sets, extra):
    E = {o.name: o for v in sets.values() for o in v}
    sh, ie, ff = E.pop("Shell"), E.pop("InnerE"), E.pop("InnerF")
    E["Mag"] = J([dup(sh, "m1"), ff, extra.pop("Gauge")], "Mag")
    E["MagEmpty"] = J([sh, ie], "MagEmpty")
    E.update(extra)
    for k, o in E.items():
        o.name = k
        set_pivot(o, [c * 0.01 for c in origin(k)])
    return E


def write_fbx(E):
    for k, o in E.items():
        n, col = MESH_NAME.get(k, f"SM_H5_{k}"), hulls(k)
        for a in [a for a in o.data.attributes if a.name == "pu"]:
            o.data.attributes.remove(a)
        i = export_fbx(o, n, collisions=col)
        for c in col:
            bpy.data.objects.remove(c)
        chk = [r for r in reimport_check(n) if not r["name"].startswith("UCX")][0]
        log(f"{n:20s} tris {i['tris']:5d} size {i['size_cm']} reimport {[round(v * 100, 2) for v in chk['size_m']]} uv {chk['uv']} slots {chk['slots']} col {i['collisions']}")


# ================================================================ 検品シート: 書き出した FBX を読み直して JSON どおりに組む
def load_fbx():
    reset(8)
    mats = {"MI_H5": tex_mat("MI_H5", "H5", vcol=False), "MI_H5Mag": tex_mat("MI_H5Mag", "H5Mag", vcol=False), "MI_ReflexGlass": flat_mat("MI_ReflexGlass", (0.55, 0.75, 0.80), 0.04, 0.0, alpha=0.16),
            "MI_Arc_Glow": flat_mat("MI_Arc_Glow", TEAL, 0.4, 0.0, emit=2.4)}
    B = {}
    for k in list(PARTS) + ["Mag", "MagEmpty", "Round"]:
        old = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=str(MESH / (MESH_NAME.get(k, f"SM_H5_{k}") + ".fbx")))
        for o in [o for o in bpy.data.objects if o not in old]:
            if o.name.startswith("UCX"):
                bpy.data.objects.remove(o)
                continue
            o.data.transform(o.matrix_world)
            for i, m in enumerate(o.data.materials):
                o.data.materials[i] = mats[m.name.split(".")[0]]
            B[k] = o.data
            bpy.data.objects.remove(o)
    return B


def assemble(B, pose=None, rounds=40, mag=True, chamber=False, hide=()):
    D = json.loads((DATA / "weapons" / "H5.json").read_text(encoding="utf-8"))
    pose = pose or {}
    bl = lambda p: Vector((p[0], -p[1], p[2])) * 0.01
    W, out = {}, []

    def show(k, m):
        o = bpy.data.objects.new("view_" + k, B[k])
        link(o).matrix_world = m
        out.append(o)
    for p in D["parts"]:
        m, mo = Matrix.Translation(bl(p["attach"])), p["motion"]
        if mo and p["name"] in pose:
            v, a = pose[p["name"]] * mo["max"], mo["axis"]
            m = Matrix.Translation(bl(a) * v) @ m if mo["type"] == "translate" else m @ Matrix.Rotation(rad(v), 4, Vector((-a[0], a[1], -a[2])))
        W[p["name"]] = m = (W[p["parent"]] if p["parent"] else Matrix.Identity(4)) @ m
        if p["name"] not in hide:
            show(p["name"], m)
    g = D["mag"]
    if mag:
        d = Matrix.Translation(-bl(D["points"]["magwell_dir"]) * pose.get("MagOut", 0.0)) @ Matrix.Translation(bl(g["seat"]))
        show("Mag" if rounds else "MagEmpty", d)
        for r in g["rounds"][:min(rounds, 2)]:
            show("Round", d @ Matrix.Translation(bl(r)))
    if chamber:
        show("Round", Matrix.Translation(bl(D["points"]["chamber"])))
    bpy.context.view_layer.update()
    return out


def hands(names, sup=None):
    """手の見本。SM_Hand は武器の原点で握る姿勢"""
    out = []
    for n in names:
        old = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=str(MESH / f"{n}.fbx"))
        for o in [o for o in bpy.data.objects if o not in old]:
            if o.name.startswith("UCX"):
                bpy.data.objects.remove(o)
                continue
            o.name = "view_hand"
            for i in range(len(o.data.materials)):
                o.data.materials[i] = tex_mat("MI_Hand", "Hand", vcol=False)
            out.append(o)
    bpy.context.view_layer.update()
    return out


MID = (8.0, 0, 1.0)
HERO = ((8.6, 0, 1.6), (0.62, -1, 0.30), 35)


def sheets(which="ABC", samples=26):
    B, out = load_fbx(), []
    if "A" in which:
        g = assemble(B)
        J0 = {"hero": HERO, "hero2": ((6.6, 0, 0.0), (-0.70, 1, 0.40), 40), "side": (MID, (0, -1, 0.04), 36), "side2": (MID, (0, 1, 0.04), 36)}
        r = C.shots(g, "A", J0, (800, 640), samples, exposure=0.5)
        out.append(contact(r, "sheet_A_overall.png", 2, 1600))
        C.clear_views()
    if "B" in which:
        g = assemble(B)
        J1 = {"recR": ((5.0, -1.5, 6.6), (0.35, -1, 0.30), 14), "recL": ((5.2, 1.5, 6.4), (0.10, 1, 0.28), 15), "fpv": ((6, 0, 7.2), (-1, 0.24, 0.50), 17), "muz": ((16.6, 0, 5.9), (0.95, -1, 0.10), 15)}
        r = C.shots(g, "B", J1, (800, 540), samples, exposure=0.5)
        C.clear_views()
        g = assemble(B, {"Slide": 1, "Trigger": 1, "SlideStop": 1, "MagRelease": 1, "Selector": 1, "MagOut": 5.5}, 40, True, True)
        r += C.shots(g, "B2", {"open": ((4.0, -1, 3.0), (0.45, -1, 0.42), 29)}, (800, 540), samples, exposure=0.5)
        C.clear_views()
        g = L8.loose(B, [("Mag", (0, 0, 0), (0, 0, 0)), ("MagEmpty", (6.4, 5.0, -0.6), (0, 0, -30)), ("Round", (-3.6, -3.6, -9.6), (0, 0, 40)), ("Round", (4.4, -4.6, -9.6), (0, 0, 150))]
                     + [("Round", tuple(a - b for a, b in zip(p, MAG_O)), (0, 0, 0)) for p in slots()[:2]])
        r += C.shots(g, "B3", {"mag": ((0.4, 0, -3.4), (-0.75, -1, 0.30), 34)}, (800, 540), samples, exposure=0.5)
        out.append(contact(r, "sheet_B_close.png", 2, 1600))
        C.clear_views()
    if "C" in which:                                                            # 可動と手の検査用
        g = assemble(B, {"Slide": 1, "Trigger": 1, "SlideStop": 1, "MagRelease": 1, "Selector": 1}, 0)
        r = C.shots(g, "C", {"backL": ((3, 1, 5.5), (-0.15, 1, 0.35), 21), "backT": ((3, 0, 8), (-0.7, -0.55, 0.75), 20)}, (700, 470), 14, exposure=0.5)
        C.clear_views()
        g = assemble(B) + hands(["SM_Hand_R_Grip_T1"])
        r += C.shots(g, "C", {"hand": ((5, 0, 2), (-0.5, 1, 0.35), 36), "handR": ((6, 0, 2), (0.45, -1, 0.15), 36), "eye": ((3, 0, 10.6), (-1, 0, 0.0), 9), "under": ((8, 0, 2), (0.5, -1, -0.7), 30)}, (700, 470), 14, exposure=0.5)
        out.append(contact(r, "sheet_C_poses.png", 2, 1400))
        C.clear_views()
    return out


def draft(name, sets, extra, only=None):
    """焼く前の見え。手続き材質のまま"""
    sh, ie, ff, rd = sets["mag"]
    objs = sets["body"] + [sh, ff] + list(extra.values())
    V = {"side": (MID, (0, -1, 0.04), 37), "side2": (MID, (0, 1, 0.04), 37), "hero": HERO, "hero2": ((7.6, 0, 1.4), (-0.70, 1, 0.40), 35), "fpv": ((6, 0, 7.2), (-1, 0.24, 0.50), 17), "recL": ((5.2, 1.5, 6.2), (0.10, 1, 0.22), 16),
         "recR": ((5.2, -1.5, 6.2), (0.3, -1, 0.3), 16), "muz": ((15.6, 0, 5.4), (0.95, -1, 0.05), 16)}
    if only:
        V = {k: v for k, v in V.items() if k in only}
    r = C.shots(objs, "d", V, (700, 470), 10, exposure=0.5)
    rd.matrix_world = Matrix.Translation(Vector((-1.5, -4, -9)) * 0.01) @ Matrix.Rotation(rad(35), 4, "Z")
    bpy.context.view_layer.update()
    if not only or "mag" in only:
        r += C.shots([sh, ff, extra["Gauge"], rd], "d", {"mag": ((0, 0, -3.0), (-0.75, -1, 0.35), 24)}, (700, 470), 10, exposure=0.5)
    return contact(r, f"draft_{name}.png", 2, 1400)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--draft", nargs="?", const="a")
    ap.add_argument("--views", nargs="*")
    ap.add_argument("--only", choices=list(CFG))
    ap.add_argument("--no-bake", action="store_true")
    ap.add_argument("--no-shots", action="store_true")
    ap.add_argument("--no-export", action="store_true")
    ap.add_argument("--sheets", nargs="?", const="ABC")
    ap.add_argument("--samples", type=int, default=7)
    a = ap.parse_args()
    if a.sheets:
        for p in sheets(a.sheets):
            log(str(p))
        return
    reset(8)
    materials()
    sets, extra = build_all()
    if a.draft:
        log(str(draft(a.draft, sets, extra, a.views)))
        return
    out = TEX
    if a.preview:
        import twlib.mats as tm
        out = tm.TEX = PREVIEW / "tex"
        out.mkdir(parents=True, exist_ok=True)
    still = P9.seen_fraction(sets["body"] + [sets["mag"][0]])
    alone = {o.name: P9.seen_fraction([o])[o.name] for v in sets.values() for o in v}
    for k, objs in sets.items():
        tex, slot, size = CFG[k]
        size = size // 4 if a.preview else size
        seen = {o.name: np.maximum(still[o.name], alone[o.name] * {"Slide": 0.5}.get(o.name, 0.7)) for o in objs} if k == "body" else {o.name: alone[o.name] * {"InnerE": 0.5}.get(o.name, 1) for o in objs}
        C.unwrap(objs, seen, {"Sight": 0.6, "Round": 1.0})
        log(f"{tex}: {texel_density(objs, size):.1f} px/cm (平均)")
        if not a.no_bake and a.only in (None, k):
            C.bake_set(objs, tex, size, 3 if a.preview else a.samples, out)
            log(f"{tex}: ベイク完了 {size}")
        if find_tex(f"T_{tex}_BC") or a.preview:
            P9.dress(objs, tex, slot)
        else:
            for o in objs:
                assign(o, flat_mat(slot, (0.1, 0.1, 0.11), 0.5, 1.0))
    E = export_all(sets, extra)
    if not a.preview and not a.no_export:
        write_json("weapons/H5.json", weapon_json())
        write_fbx(E)
        log("FBX / JSON")
        if not a.no_shots:
            for p in sheets():
                log(str(p))


if __name__ == "__main__":
    main()
