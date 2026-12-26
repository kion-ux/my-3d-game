"""L8 THUNDERHEAD (L8 サンダーヘッド) — 12 mm 七段コイルライフル・6 発の蓄電弾倉・弾体・使用済み弾筒

  python gen_l8.py                 全工程 (形状 → UV → ベイク → FBX / JSON → 検品シート)
  python gen_l8.py --draft [名前]  焼かずに手続き材質のまま撮る (形の確認用)
  python gen_l8.py --preview       低解像度で一巡。書き出しなし
  python gen_l8.py --only NAME     body / mag だけ焼く
  python gen_l8.py --no-bake       焼いてあるテクスチャを使い、書き出しとシートだけやり直す
  python gen_l8.py --sheets        書き出した FBX を読み直し、検品シートだけ撮る

形状は cm・武器座標 (原点 O = 中指が巻く握把中心 / +X 銃口 / +Z 上 / +Y 左) で組み、UV の前に m へ縮める。
意匠の約束: 上下 2 本の梁が 7 個のコイルを挟む。切り口はすべて同じ角度 (LEAN) で前へ倒す。橙は高圧線だけ。
"""
import argparse
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: E402,F401,F403
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402
import gen_p9 as P9  # noqa: E402  姉妹機の道具
import gen_c57 as C  # noqa: E402
from gen_c57 import (J, add, axis_pt, bx, circle, common, curve, disc, dome, loft, loft_uvp, log, offs, outward, oval_ring, place, pocket,  # noqa: E402
                     prism, put, rect, rings_prism, screw, sm, strip, sub, thru, xyz, mx, band, GATE, GF)

pi, sin, cos, rad = math.pi, math.sin, math.cos, math.radians

# ================================================================ 基準寸法 (cm)
BZ = 9.8                                # 砲身軸の高さ
XMZ, XBT = 61.0, -27.0                  # 銃口・床尾 (全長 88 cm)
LEAN = 0.42                             # 切り口の倒れ (前へ dx/dz)
STZ, STT = 13.5, 8.0                    # 外殻の上面・下面
XJ = 8.9                                # 前後の外殻の継ぎ目 (BZ での x)
XBF, TRAVEL = 15.0, 7.0                 # 閉鎖時のシャトル前面と行程
CX = [24.0 + 4.7 * i for i in range(7)]         # コイル中心
YX = [21.65 + 4.7 * i for i in range(8)]        # 継鉄 (コイルの間の板)
BT, BB = 13.4, 11.55                    # 上の梁の上下面
LT_, LB = 8.05, 6.05                    # 下の梁の上下面
CZ = 8.7                                # 蓄電筒の軸の高さ
TEAL = (0.10, 0.85, 0.80)


def para(x0, x1, z0, z1, r=0.0, seg=3, lean=LEAN):
    """前へ倒れた平行四辺形。x は中央の高さでの値"""
    zm = (z0 + z1) / 2
    f = lambda x, z: (x + lean * (z - zm), z)
    p = [f(x0, z0), f(x1, z0), f(x1, z1), f(x0, z1)]
    return rounded(p, r, seg) if r else p


def slab(sec, xa, la, xb, lb, c=0.07, zc=BZ, name="slab"):
    """断面 (y, z) を x に通し、両端を la / lb だけ倒して縁を落とす"""
    R = []
    for x, l, i in ((xa, la, -c), (xa + c, la, 0), (xb - c, lb, 0), (xb, lb, -c)):
        R.append([(x + l * (z - zc), y, z) for y, z in (offs(C.ccw(sec), i) if i else C.ccw(sec))])
    return loft(R, name)


def on_plane(p, u, v, n):
    """平面上の (u, v, 高さ d) → 座標"""
    p, u, v, n = Vector(p), Vector(u).normalized(), Vector(v).normalized(), Vector(n).normalized()
    return lambda a, b, d: tuple(p + u * a + v * b + n * d)


# 外殻の断面と、肩の斜面 (状態灯の線が入る)
SH = [(1.30, STZ), (2.25, 12.3), (2.25, 8.9), (1.95, STT)]
SHR = [0.08, 0.15, 0.15, 0.05]


def sec_shell():
    return rounded([(-y, z) for y, z in SH] + SH[::-1], SHR + SHR[::-1], 2)


def shoulder(s):
    t = Vector((0, s * 0.95, -1.2)).normalized()
    n = Vector((0, s * 1.2, 0.95)).normalized()
    return on_plane((2.3, s * 1.775, 12.9), (1, 0, 0), t, n)


# ================================================================ 受け側 (前後 2 枚の外殻)
def shells():
    r = slab(sec_shell(), -5.2, 0, XJ - 0.045, LEAN)
    f = slab(sec_shell(), XJ + 0.045, LEAN, 19.3, LEAN)
    cav = lambda a, b: cyl(1.30, b - a, ((a + b) / 2, 0, BZ), "X", 28)
    # 後ろ: 機関筒・取っ手の溝・放熱口・状態灯の溝
    sub(r, cav(-2.4, 12))
    sub(r, bx(2.7, 14, -0.57, 0.57, 12.85, 14))
    cs = [pocket(para(0.1 + i * 1.5, 0.95 + i * 1.5, 9.0, 11.5, 0.16, 2), s * 1.12, s * 2.25, "XZ", 0.07) for s in (1, -1) for i in range(4)]
    sub(r, *cs)
    sub(r, *[pocket(rect(0, 0, 11.6, 0.30, 0.14, 2), -0.14, 0, shoulder(s), 0.03) for s in (1, -1)])
    sub(r, *[pocket(rect(-3.2, 10.6, 2.0, 1.9, 0.2, 2), s * 2.19, s * 2.25, "XZ", 0.02) for s in (1, -1)])
    # 前: 機関筒・給弾口・取っ手の溝・排莢口・左の刻印面
    sub(f, cav(5, 18.0))
    sub(f, bx(9.6, 15.7, -0.80, 0.80, 7.5, BZ))
    sub(f, prism(rounded([(4, -0.57), (18.75, -0.57), (18.75, 0.57), (4, 0.57)], [0, .3, .3, 0], 3), BZ + 0.7, 14, "XY"))
    sub(f, pocket(para(9.55, 15.55, 8.65, 11.15, 0.22, 2), -2.13, -2.25, "XZ", 0.03))
    sub(f, pocket(para(9.85, 15.15, 8.95, 10.85, 0.18, 3), -0.7, -2.13, "XZ", 0.08))
    sub(f, pocket(para(10.2, 16.9, 9.25, 11.35, 0.16, 2), 2.19, 2.25, "XZ", 0.02))
    return r, f


def breech():
    """薬室にあたる受け口。前後動するシャトルの行き止まり"""
    b = lathe([(15.15, 0.70), (15.15, 1.10), (15.30, 1.28), (18.1, 1.28), (18.1, 0.62), (15.6, 0.62)], 28, "X", (0, 0, BZ), closed=True)
    sub(b, *[place(bx(-0.09, 0.09, 0.78, 1.5, -0.35, 0.35), (15.2, 0, BZ), "X") for _ in range(1)])
    return b


# ================================================================ 下部機関部
MRX = (7.45, 5.72)          # 弾倉止め (x, z)
TPIN = (5.15, 6.15)
CATCH = (7.35, 1.52, 7.55)  # 遊底止めの軸
WX, WHX, WHY = 12.74, 3.18, 1.50


def ring_rc(xr, xf, hw, z, c=0.45, k=0.0):
    p = [(xr, -hw), (xf - c, -hw), (xf, -hw + c), (xf, hw - c), (xf - c, hw), (xr, hw)]
    return [(x, y, z + k * (x - xr)) for x, y in p]


def lower():
    o = [(-1.32, 4.95), (1.32, 4.95), (1.32, 7.25), (1.86, 7.62), (1.86, 7.94), (-1.86, 7.94), (-1.86, 7.62), (-1.32, 7.25)]
    b = prism(rounded(o, [.18, .18, .08, .05, .03, .03, .05, .08], 2), -5.15, 9.6, "YZ", c=0.05)
    side = rounded([(10.5, 8.6), (10.5, 4.0), (9.2, 4.95), (-2.0, 4.95), (-2.75, 5.25), (-4.2, 6.1), (-5.3, 6.2), (-5.3, 8.6)], [0, 0, 0, .6, .5, .5, 0, 0], 3)
    common(b, prism(side, -3, 3, "XZ"))
    # 弾倉口: 前面は梁と同じ角度で倒れ、裾が開く
    fx = lambda z: 18.55 + LEAN * (z - 7.94)
    P = [(7.94, 0, 1.95), (3.25, 0, 1.95), (2.75, 0.12, 2.08), (2.28, 0.12, 2.08), (2.16, 0.02, 1.97)]
    add(b, loft([ring_rc(8.75 - g, fx(z) + g, hw, z) for z, g, hw in P], "mw"))
    W = [(8.6, 0, 0), (3.3, 0, 0), (2.7, .05, .05), (1.9, .34, .32)]
    sub(b, loft([[(x, y, z) for x, y in rounded([(WX - WHX - gx, -WHY - gy), (WX + WHX + gx, -WHY - gy), (WX + WHX + gx, WHY + gy), (WX - WHX - gx, WHY + gy)], 0.2, 2)]
                 for z, gx, gy in W], "well"))
    # 弾倉口の側面: 傾いた大きな窪み (銘板)
    sub(b, *[pocket(para(10.3, 16.0, 3.9, 6.9, 0.25, 2), s * 1.88, s * 1.95, "XZ", 0.02) for s in (1, -1)])
    sub(b, pocket(rect(5.35, 0, 2.9, 0.92, 0.2, 3), 6.6, 4.95, "XY", 0.05))
    # 用心金: 直線で折った帯
    path = curve([(9.2, 3.2), (8.45, 2.5), (7.75, 1.80), (4.2, 1.72), (3.1, 2.35), (2.75, 3.1)], [0, .3, .5, .6, .4, 0], 3)
    ww = [0.70 - 0.36 * min(1, i / 4) for i in range(len(path))]
    add(b, prism(strip(path, ww), -0.66, 0.66, "XZ", c=0.09))
    # 弾倉止めの囲い (右) と左の棒の座
    arc = [(MRX[0] + 0.78 * cos(rad(a)), MRX[1] + 0.78 * sin(rad(a))) for a in range(-190, 11, 25)]
    add(b, prism(strip(arc, 0.20), -1.25, -1.72, "XZ", cb=0.06, ca=0))
    sub(b, pocket(disc(*MRX, 0.58, 18), -1.0, -1.32, "XZ", 0.04))
    # 遊底止めの座
    sub(b, pocket(rect(7.35, 7.0, 2.6, 1.5, 0.2, 2), 1.12, 1.32, "XZ", 0.03, 0.8))
    return b


# ================================================================ 梁・コイル・継鉄
def upper_beam():
    s = rounded([(-1.28, BB), (1.28, BB), (1.28, 12.95), (0.86, BT), (-0.86, BT), (-1.28, 12.95)], [.05, .05, .06, .06, .06, .06], 1)
    b = prism(s, 18.95, 55.52, "YZ", c=0.05)
    sub(b, *[thru(rect(x, 0, 2.7, 0.66, 0.32, 3), 11.0, BT, "XY", 0.08) for x in CX])
    sub(b, *[pocket(para(22.6, 53.7, 11.95, 12.72, 0.1, 1), s * 1.17, s * 1.28, "XZ", 0.03) for s in (1, -1)])
    return b


def lower_beam():
    s = rounded([(-1.28, LT_), (1.28, LT_), (1.28, 6.5), (0.86, LB), (-0.86, LB), (-1.28, 6.5)], .05, 1)
    b = prism(s, 19.6, 55.52, "YZ", c=0.05)
    sub(b, *[thru(para(41.4 + i * 4.7, 44.6 + i * 4.7, 6.55, 7.35, 0.2, 2), -1.28, 1.28, "XZ", 0.07) for i in range(3)])
    return b


def rr(hy, hz, r, seg=4):
    """コイルの角丸断面 (y, z)"""
    return rounded([(-hy, BZ - hz), (hy, BZ - hz), (hy, BZ + hz), (-hy, BZ + hz)], r, seg)


def coil(x):
    at = lambda dx, hy, hz, r: [(x + dx, y, z) for y, z in rr(hy, hz, r)]
    w = loft([at(-1.2, 2.10, 1.86, 1.28), at(-1.1, 2.24, 2.0, 1.42), at(1.1, 2.24, 2.0, 1.42), at(1.2, 2.10, 1.86, 1.28)], "wind")
    fl = []
    for s in (-1, 1):
        a = [s * 1.17, s * 1.17, s * 1.36, s * 1.42]
        fl.append(loft([at(a[0], 1.2, 1.0, 0.6), at(a[1], 2.33, 2.09, 1.5), at(a[2], 2.33, 2.09, 1.5), at(a[3], 2.26, 2.02, 1.43)][::1], "flange"))
    return w, fl


YO = [(1.10, 11.80), (2.02, 10.92), (2.02, 8.68), (1.10, 7.80)]


def yoke(x):
    o = C.ccw([(-y, z) for y, z in YO] + YO[::-1])
    r = lambda dx, i: [(x + dx, y, z) for y, z in (offs(o, i) if i else o)]
    return loft([r(-.62, -.06), r(-.56, 0), r(-.15, 0), r(-.15, -.17), r(.15, -.17), r(.15, 0), r(.56, 0), r(.62, -.06)], "yoke")


def barrel():
    b = lathe([(18.0, 0.62), (18.0, 1.05), (54.9, 1.05), (54.9, 1.32), (55.35, 1.32), (55.45, 1.22), (55.45, 0.72), (55.2, 0.62)], 24, "X", (0, 0, BZ), closed=True)
    return b


SHOE_U = [(55.6, BT), (58.5, BT), (61.0, 12.2), (61.0, 11.5), (60.25, 10.95), (57.0, 10.95), (55.6, 11.55)]
SHOE_L = [(55.6, LB), (56.9, LB), (59.2, 7.4), (59.2, 8.1), (58.6, 8.65), (56.9, 8.65), (55.6, 8.05)]


def shoes():
    """音叉のように開いた銃口の爪"""
    out = []
    for o, up in ((SHOE_U, 1), (SHOE_L, 0)):
        s = prism(rounded(o, [.05, .3, .12, .12, .2, .2, .1], 2), -1.30, 1.30, "XZ", c=0.16)
        x1 = 61.2 if up else 59.4
        t = [(55, 1.4), (57.3 if up else 56.6, 1.4), (x1, 0.62)]                                  # 上から見て先細り
        common(s, prism([(x, -y) for x, y in t] + t[::-1], 5, 14, "XY"))
        z0, z1 = (11.62, 12.78) if up else (6.75, 7.9)
        sub(s, *[thru(para(57.3 + i * 0.72, 57.62 + i * 0.72, z0, z1, 0.14, 2), -1.3, 1.3, "XZ", 0.05) for i in range(3 if up else 1)])
        z = 10.95 if up else 8.65                                               # 爪の内側の導電路
        sub(s, pocket(rect(58.7 if up else 57.75, 0, 2.7 if up else 1.4, 0.32, 0.12, 1), z + (0.1 if up else -0.1), z, "XY", 0.02))
        out.append(s)
    return out


def fore_shell():
    """下の梁を包む前床。左右の立ち上がりがコイルの裾を抱く"""
    o = [(-2.16, 8.42), (-2.42, 8.42), (-2.42, 6.4), (-1.55, 4.3), (1.55, 4.3), (2.42, 6.4), (2.42, 8.42), (2.16, 8.42), (2.16, 7.72), (-2.16, 7.72)]
    b = prism(rounded(o, [.04, .1, .25, .3, .3, .25, .1, .04, 0, 0], 2), 19.4, 41, "YZ")
    side = rounded([(20.75, 9.0), (20.05, 7.2), (20.05, 5.4), (21.2, 4.32), (33.0, 4.32), (34.4, 3.55), (36.3, 3.55), (37.5, 4.35), (39.55, 9.0)], [0, .1, .4, .4, .8, .5, .4, .3, 0], 3)
    up = prism(rounded([(-1.6, 3.2), (1.6, 3.2), (1.6, 5), (-1.6, 5)], [.7, .7, 0, 0], 3), 32.0, 38, "YZ")
    add(b, up)
    common(b, prism(side, -3, 3, "XZ"))
    # 側面の抜き (梁と冷却が見える)
    sub(b, *[pocket(para(22.4 + i * 1.35, 22.95 + i * 1.35, 6.85, 8.0, 0.12, 2, LEAN), s * 1.9, s * 2.42, "XZ", 0.05) for s in (1, -1) for i in range(3)])
    return b


def lug(x):
    """コイルの端子。右側の裾に並ぶ"""
    return prism(rounded([(x - 0.42, 7.72), (x + 0.42, 7.72), (x + 0.42, 8.40), (x + 0.2, 8.62), (x - 0.2, 8.62), (x - 0.42, 8.40)], 0.05, 1), -1.72, -2.02, "XZ", ca=0, cb=0.05)


# ================================================================ 握把と床尾
def grip():
    R = []
    for t, k in ((-7.30, 0.80), (-7.18, 0.94), (-7.0, 1.0), (-4.0, 1.0), (-1.0, 1.0), (2.2, 1.0)):
        R.append(oval_ring(axis_pt(t, 2.5 * k), axis_pt(t, -2.5 * k), 1.5 - 1.1 * (1 - k), 1.2 * (0.6 + 0.4 * k)))
    for F, B, hw, r in (((3.42, 2.75), (-1.72, 3.05), 1.47, 1.15), ((3.60, 3.45), (-2.02, 3.62), 1.42, 1.05), ((3.70, 4.15), (-2.62, 4.18), 1.38, 0.95),
                        ((3.74, 4.72), (-3.30, 4.90), 1.36, 0.85), ((3.74, 5.02), (-3.95, 5.62), 1.33, 0.8), ((3.70, 5.08), (-4.05, 5.85), 1.28, 0.75)):
        R.append(oval_ring(F, B, hw, r))
    return loft_uvp(R, "grip")


def grip_cap():
    R = [oval_ring(axis_pt(t, f), axis_pt(t, -f + 0.1), hw, 1.0, 4) for t, f, hw in ((-7.22, 2.0, 1.10), (-7.42, 2.0, 1.10), (-7.48, 1.9, 1.0))]
    return loft(R, "gcap")


def cheek():
    def sec(hw, zt, zb):
        p = [(hw * 0.58, zt), (hw, zt - 1.15 * hw / 2.25), (hw, zb + 0.35), (hw - 0.4, zb)]
        return rounded([(-y, z) for y, z in p] + p[::-1], [.08, .15, .12, .05, .05, .12, .15, .08], 2)
    R = []
    for x, hw, zt, zb, i in ((-5.29, 2.25, 13.5, 10.05, -.07), (-5.36, 2.25, 13.5, 10.05, 0), (-12.0, 1.92, 13.25, 10.35, 0), (-24.03, 1.55, 12.75, 10.35, 0), (-24.1, 1.55, 12.75, 10.35, -.07)):
        s = C.ccw(sec(hw, zt, zb))
        R.append([(x, y, z) for y, z in (offs(s, i) if i else s)])
    b = loft(R, "cheek")
    sub(b, *[pocket(para(-22.3, -13.4, 11.0, 11.65, 0.25, 2), s * 1.42, s * 1.95, "XZ", 0.05, 0.5) for s in (1, -1)])
    return b


def strut():
    q = lambda x, z0, z1, h, i=0.0: [(x, y, z) for y, z in rounded([(-h + i, z0 + i), (h - i, z0 + i), (h - i, z1 - i), (-h + i, z1 - i)], 0.22, 2)]
    s = loft([q(-5.1, 6.25, 7.9, 1.25), q(-7.6, 5.75, 7.15, 0.98), q(-22.2, 3.7, 5.2, 0.90), q(-24.6, 3.3, 5.6, 0.95)], "strut")
    zc = lambda x, d: (x + d * LEAN, 4.45 + (x + 22.2) * 0.137 + d)                 # 肉抜きは腕の傾きに沿わせる
    sub(s, *[thru(rounded([zc(x, -.36), zc(x + 3.0, -.36), zc(x + 3.0, .36), zc(x, .36)], 0.15, 2), -1.0, 1.0, "XZ", 0.05, 0.2) for x in (-20.9, -16.9, -12.9)])
    return s


def butt():
    b = prism(rounded([(-25.9, 13.1), (-24.05, 12.95), (-24.05, 9.9), (-24.5, 9.2), (-24.5, 6.3), (-24.05, 5.6), (-24.05, 3.2), (-24.9, 2.2), (-25.9, 2.2)], [.1, .3, .1, .3, .3, .1, .3, .3, .1], 2), -1.5, 1.5, "XZ", c=0.14)
    p = rounded([(-1.38, 2.35), (1.38, 2.35), (1.38, 12.95), (-1.38, 12.95)], 0.7, 3)
    xs = lambda z: -26.62 - 0.38 * (1 - ((z - 7.6) / 5.4) ** 2)
    R = [[(-25.92, y, z) for y, z in p], [(xs(z) + 0.25, y, z) for y, z in p], [(xs(z) + 0.07, y, z) for y, z in offs(C.ccw(p), -.10)], [(xs(z), y, z) for y, z in offs(C.ccw(p), -.3)]]
    R[0], R[1] = [(-25.92, y, z) for y, z in C.ccw(p)], [(xs(z) + 0.25, y, z) for y, z in C.ccw(p)]
    return b, loft(R, "pad")


def capacitor():
    """床尾に積んだ主蓄電筒。胴と両端の絶縁座"""
    c = lathe([(-22.2, 0), (-22.2, 1.30), (-22.05, 1.42), (-21.55, 1.42), (-21.5, 1.35), (-21.35, 1.35), (-21.3, 1.42), (-10.0, 1.42), (-9.95, 1.35), (-9.8, 1.35), (-9.75, 1.42),
               (-9.25, 1.42), (-9.1, 1.30), (-9.1, 0)], 26, "X", (0, 0, CZ))
    e = [lathe([(-23.2, 0), (-23.2, 0.72), (-22.25, 0.9), (-22.25, 0)], 16, "X", (0, 0, CZ)),
         lathe([(-9.05, 0), (-9.05, 0.95), (-8.55, 0.95), (-8.4, 0.8), (-8.4, 0)], 18, "X", (0, 0, CZ))]
    st = []
    for x in (-19.4, -11.7):                                                    # 抱き金具
        st.append(lathe([(x - .45, 1.42), (x - .45, 1.55), (x + .45, 1.55), (x + .45, 1.42)], 26, "X", (0, 0, CZ), closed=True))
        zs = 5.55 - (x + 22.2) * -0.1336 - 0.4
        st.append(prism(rounded([(-0.5, zs), (0.5, zs), (0.72, 7.5), (-0.72, 7.5)], 0.04, 1), x - 0.4, x + 0.4, "YZ", c=0.04))
        st.append(bx(x - 0.4, x + 0.4, -0.8, 0.8, 9.95, 10.5, 0.05))
    return c, e, st


def cables():
    """橙の高圧線。蓄電筒 → 機関部、機関部 → 下の梁"""
    out, ends = [], []
    pr = circle(0.27, 8)
    for s in (1, -1):
        p = curve([(-8.6, CZ + 0.05), (-7.4, CZ + 0.05), (-6.6, 8.35), (-4.9, 8.35)], 0.7, 4)
        out.append(outward(sweep([(x, s * 0.45, z) for x, z in p], pr, "hv")))
        ends.append(cyl(0.40, 0.7, (-5.25, s * 0.45, 8.35), "X", 10, chamfer=0.06))
    p = curve([(17.2, 5.35), (18.5, 5.35), (19.0, 4.9), (21.6, 4.9)], [0, .45, .45, 0], 4)
    for s in (1, -1):
        q = [(x, s * 1.05, z) for x, z in p]
        out.append(outward(sweep(q, pr, "hv")))
        ends.append(cyl(0.42, 1.0, (17.55, s * 1.05, 5.35), "X", 10, chamfer=0.06))
        ends.append(cyl(0.42, 0.7, (20.0, s * 1.05, 4.9), "X", 10, chamfer=0.06))
    return out, ends


# ================================================================ 可動部
def shuttle():
    """コイルシャトル: 前の遮断塊・銅の一次巻線・後ろの錘"""
    f = lathe([(12.75, 0), (12.75, 1.10), (12.85, 1.20), (14.55, 1.20), (14.7, 1.05), (15.0, 1.05), (15.0, 0.70), (14.8, 0.62), (14.8, 0)], 24, "X", (0, 0, BZ))
    sub(f, *[place(bx(-0.10, 0.10, 0.92, 1.4, -0.8, 0.8), (14.9, 0, BZ), "X")])
    w = lathe([(9.5, 0), (9.5, 1.02), (9.55, 1.06), (12.62, 1.06), (12.67, 1.02), (12.67, 0)], 24, "X", (0, 0, BZ))
    r = lathe([(5.9, 0), (5.9, 1.08), (6.02, 1.20), (9.3, 1.20), (9.42, 1.10), (9.42, 0)], 24, "X", (0, 0, BZ))
    add(r, bx(6.6, 9.0, -0.42, 0.42, BZ + 0.9, 12.8, 0.05))                     # 取っ手の溝へ上がる鍵
    sub(r, *[bx(6.9 + i * 0.55, 7.15 + i * 0.55, -1.5, -1.05, 8, 12) for i in range(3)])
    return f, w, r


def handle():
    """溝を塞ぐ帯板と、両手で引ける翼"""
    s = prism([(9.75, -0.50), (18.4, -0.50), (18.4, 0.50), (9.75, 0.50)], 12.95, 13.43, "XY", c=0.04)
    o = [(16.75, 0.70), (15.85, 2.35), (15.75, 3.05), (16.35, 3.25), (17.55, 3.05), (18.35, 1.75), (18.55, 0.70)]
    o = rounded([(x, -y) for x, y in o] + o[::-1], [.2, .3, .3, .3, .5, .3, .1] + [.1, .3, .5, .3, .3, .3, .2], 2)
    w = prism(o, 13.56, 14.28, "XY", c=0.12)
    sub(w, prism(rounded([(17.0, -0.45), (18.1, -0.45), (18.1, 0.45), (17.0, 0.45)], 0.1, 2), 13.95, 14.6, "XY", c=0.05))
    cs = []                                                                     # 指の掛かる後縁の刻み
    for sg in (1, -1):
        for i in range(4):
            t = 0.2 + i * 0.2
            cs.append(cyl(0.085, 1.2, (16.69 - 0.90 * t, sg * (0.80 + 1.60 * t), 13.9), "Z", 6))
    sub(w, *cs)
    add(w, bx(16.9, 18.3, -0.46, 0.46, 13.2, 13.8))
    return s, w


def trigger():
    f = curve([(5.95, 5.6), (5.72, 4.75), (5.60, 3.95), (5.60, 3.30), (5.78, 2.55)], [0, .3, .4, .4, 0], 3)
    b = [(5.40, 2.50), (5.10, 3.3), (5.05, 4.2), (4.60, 5.1), (4.55, 6.5), (5.75, 6.5)]
    t = prism(f + rounded(b, [.10, .3, .4, .2, 0, 0], 2), -0.40, 0.40, "XZ", c=0.10, seg=2)
    sub(t, *[thru(para(5.22, 5.42, 3.2, 4.4, 0.08, 1, -0.05), -0.4, 0.4, "XZ", 0.03)])
    return t


def bolt_catch():
    x, y, z = CATCH
    b = prism(rounded([(6.25, 6.15), (8.2, 6.15), (8.45, 6.5), (8.45, 7.7), (6.45, 7.7), (6.15, 7.3)], [.2, .15, .1, .1, .1, .15], 2), 1.38, 1.66, "XZ", c=0.06)
    sub(b, *[prism([(6.0, 6.42 + i * .2), (8.6, 6.42 + i * .2), (8.6, 6.50 + i * .2), (6.0, 6.50 + i * .2)], 1.60, 1.8, "XZ") for i in range(4)])
    add(b, cyl(0.20, 1.5, (x, y, z), "X", 8, chamfer=0.03))
    return b


def mag_release():
    b = place(lathe([(-0.9, 0), (-0.9, 0.48), (0.26, 0.48), (0.32, 0.42), (0.32, 0.34), (0.27, 0.30), (0.27, 0)], 18, "Z"), (MRX[0], -1.32, MRX[1]), "-Y")
    p = prism(rounded([(6.7, 5.35), (8.3, 5.35), (8.45, 5.7), (8.3, 6.0), (6.7, 6.0)], .1, 2), 1.18, 1.58, "XZ", ca=0, cb=0.06)
    sub(p, *[prism([(6.95 + i * .25, 5.2), (7.04 + i * .25, 5.2), (7.04 + i * .25, 6.1), (6.95 + i * .25, 6.1)], 1.52, 1.7, "XZ") for i in range(4)])
    return b, p


# ================================================================ 光像式照準器
LC = Vector((6.3, 0, 17.35))
LTILT, LHW, LHH = 8.0, 1.66, 1.24


def sight():
    out = []
    # 脚: 溝をまたぐ橋。側面を大きく抜く
    h = [(1.34, STZ - 0.02), (1.34, 14.0), (1.02, 14.35), (1.02, 14.75), (1.45, 15.1)]
    b = slab(rounded(h + [(-y, z) for y, z in h[::-1]], 0.05, 1), 1.55, 0.3, 8.65, LEAN, 0.07, 14.3)
    sub(b, thru(para(3.1, 7.2, 13.72, 14.72, 0.2, 2), -1.5, 1.5, "XZ", 0.06))
    out.append((b, "ti"))
    # 本体と、前へ倒れた枠
    bo = rounded([(1.95, 14.98), (8.75, 14.98), (9.15, 15.95), (2.7, 15.95), (2.1, 15.6)], [.1, .1, .1, .15, .1], 2)
    q = prism(bo, -1.62, 1.62, "XZ", c=0.10)
    fo = rounded([(-2.02, 15.3), (2.02, 15.3), (2.02, 18.05), (1.35, 18.95), (-1.35, 18.95), (-2.02, 18.05)], [.3, .3, .2, .2, .2, .2], 2)
    f = slab(fo, 5.15, LEAN * 0.8, 7.75, LEAN * 0.8, 0.09, LC.z)
    add(q, f)
    w = [(-LHW, LC.z - LHH), (LHW, LC.z - LHH), (LHW, LC.z + 0.62), (1.10, LC.z + LHH), (-1.10, LC.z + LHH), (-LHW, LC.z + 0.62)]
    sub(q, thru(rounded(w, [.25, .25, .15, .15, .15, .15], 2), 3.0, 10.0, "YZ", 0.02, 0.0))
    # 投光部の溝 (射手側)
    sub(q, prism(rounded([(3.35, 15.45), (4.1, 15.45), (5.4, 15.99), (5.4, 16.6), (3.35, 16.6)], 0.04, 1), -0.95, 0.95, "XZ"))
    out.append((q, "cer"))
    out.append((prism(rounded([(3.2, 15.35), (3.75, 15.35), (3.75, 15.62), (3.55, 15.84), (3.2, 15.84)], .04, 1), -0.45, 0.45, "XZ", c=0.03), "poly"))
    # 釦 (左)・電池蓋 (右)・締めねじ
    out.append((prism(rect(4.2, 15.45, 2.0, 0.60, 0.28, 3), 1.60, 1.70, "XZ", ca=0, cb=0.03), "rubber"))
    cap = lathe([(0, 0), (0, 0.44), (0.17, 0.44), (0.22, 0.38), (0.22, 0)], 18, "Z")
    sub(cap, bx(-0.32, 0.32, -0.05, 0.05, 0.12, 0.4))
    out.append((place(cap, (3.7, -1.62, 15.46), "-Y"), "ti"))
    for x in (2.6, 7.75):
        for s in (1, -1):
            out.append((screw((x, s * 1.34, 13.80), (0, s, 0), 0.24, 0.07, 0.13, 0.11, True, seg=10), "steel"))
    return out


def lens():
    o = rounded([(-LHW, -LHH), (LHW, -LHH), (LHW, 0.62), (1.10, LHH), (-1.10, LHH), (-LHW, 0.62)], [.25, .25, .15, .15, .15, .15], 2)
    sag = lambda y, z: -(y * y + z * z) / 28.0
    ks = (0.45, 0.78, 1.0)
    fr = [[(0.09 + sag(y * k, z * k), y * k, z * k) for y, z in o] for k in ks[::-1]]
    bk = [[(-0.09 + sag(y * k, z * k), y * k, z * k) for y, z in o] for k in ks]
    ob = loft(bk + fr, "lens")
    ob.data.transform(Matrix.Translation(LC) @ Matrix.Rotation(rad(-LTILT), 4, "Y"))
    return ob


# ================================================================ 発光部 (MI_Arc_Glow)
def glow():
    out = []
    for x in YX:
        for s in (1, -1):
            o = [(y - (0.085 if 0 < i < 3 else 0.06), z) for i, (y, z) in enumerate([(1.16, 11.68), (2.02, 10.87), (2.02, 8.73), (1.16, 7.92)])]
            out.append(prism([(s * y, z) for y, z in strip(o, 0.07)], x - 0.07, x + 0.07, "YZ"))
    for s in (1, -1):
        out.append(rings_prism(rect(0, 0, 11.3, 0.13, 0.06, 1), [(-0.13, 0), (-0.05, 0), (-0.03, -0.02)], shoulder(s), "line"))
    out.append(bx(57.45, 59.95, -0.09, 0.09, 10.965, 11.04))
    out.append(bx(57.15, 58.35, -0.09, 0.09, 8.56, 8.635))
    return out


# ================================================================ 登録
def build_body():
    P = lambda ob, m, w=1.0, a=40, part="Receiver": put(part, ob, m, w, a)
    r, f = shells()
    P(r, "cer")
    P(f, "cer")
    P(breech(), "steel_in", 0.8)
    P(lower(), "gun")
    P(upper_beam(), "beam")
    P(lower_beam(), "beam")
    for x in CX:
        w, fl = coil(x)
        P(w, "copper")
        for o in fl:
            P(o, "bobbin")
        P(lug(x), "lug")
        P(screw((x, -2.02, 8.2), (0, -1, 0), 0.20, 0.05, 0.11, 0.08, base=0.05, seg=8), "steel")
    for x in YX:
        P(yoke(x), "yoke", 1.0, 25)
    P(barrel(), "steel_in", 0.8)
    for o in shoes():
        P(o, "ti_hot")
    P(fore_shell(), "poly_fg")
    P(grip(), "poly_grip")
    P(grip_cap(), "gun")
    P(cheek(), "cer")
    P(strut(), "gun")
    b, p = butt()
    P(b, "gun")
    P(p, "rubber")
    c, e, st = capacitor()
    P(c, "can", 1.0, 30)
    for o in e:
        P(o, "poly")
    for o in st:
        P(o, "steel")
    cb, en = cables()
    for o in cb:
        P(o, "orange", 1.0, 60)
    for o in en:
        P(o, "steel")
    # 締結: 外殻・下部・梁・爪
    S = lambda p, ax, r=0.27, seg=10, **k: P(screw(p, ax, r, 0.08, r * 0.55, 0.12, True, seg=seg, **k), "steel")
    for s in (1, -1):
        S((-4.3, s * 2.25, 9.0), (0, s, 0))
        S((-4.3, s * 2.25, 12.0), (0, s, 0))
        S((17.55, s * 2.25, 11.7), (0, s, 0))
        S((16.35, s * 2.25, 9.15), (0, s, 0))
        S((TPIN[0], s * 1.32, TPIN[1]), (0, s, 0), 0.25)
        S((1.6, s * 1.32, 6.35), (0, s, 0), 0.25)
        S((56.35, s * 1.30, 12.45), (0, s, 0), 0.26)
        S((56.3, s * 1.30, 7.1), (0, s, 0), 0.26)
        S((-25.1, s * 1.5, 11.6), (0, s, 0), 0.26)
        S((-25.1, s * 1.5, 4.2), (0, s, 0), 0.26)
        for x in (YX[1], YX[4], YX[7] - 0.9):
            S((x, s * 1.17, 12.34), (0, s, 0), 0.23, 8)
        S((36.4, s * 2.28, 6.95), (0, s, 0), 0.24, base=0.3)
        S((21.35, s * 2.40, 6.2), (0, s, 0), 0.24, base=0.3)
    a, w, r = shuttle()
    P(a, "chrome", 1.0, 40, "BoltCarrier")
    P(w, "copper_s", 1.0, 40, "BoltCarrier")
    P(r, "chrome", 1.0, 40, "BoltCarrier")
    s, w = handle()
    P(s, "gun", 1.0, 40, "ChargingHandle")
    P(w, "ti", 1.0, 40, "ChargingHandle")
    P(trigger(), "steel_tr", 1.0, 40, "Trigger")
    P(bolt_catch(), "ti", 1.0, 40, "BoltCatch")
    for o in mag_release():
        P(o, "ti", 1.0, 40, "MagRelease")
    for o, m in sight():
        P(o, m, 1.1, 40, "Sight")
    P(lens(), "glass", 1.0, 60, "Lens")
    for o in glow():
        P(o, "glow", 1.0, 40, "Glow")


# ================================================================ 蓄電弾倉
R_L, R_R = 4.4, 0.575                   # 弾体の長さと半径
PITCH = 1.26
RZ0 = 7.62                              # 一番上の弾体の軸
MAG_O = (WX, 0.0, -2.6)
MZT, MZB = 8.02, -7.6
STEP0, STEPP = -5.35, 1.02              # 残量計の一番下の段と間隔 (武器座標 z)


def slots():
    return [(WX - 0.35, 0.0, RZ0 - PITCH * i) for i in range(6)]


def msec(z, hl, hw, c=0.55, r=0.55):
    """後ろの角を大きく落とした断面。残量計は後面と斜面を回り込む"""
    p = [(-hl, -hw + r), (-hl + r, -hw), (hl - c, -hw), (hl, -hw + c), (hl, hw - c), (hl - c, hw), (-hl + r, hw), (-hl, hw - r)]
    return [(WX + x, y, z) for x, y in p]


def cell():
    zc = 1.7                                                                    # ここから下が太い蓄電部
    b = loft([msec(z, a, h, k, k) for z, a, h, k in
              ((MZT - 0.02, 3.04, 1.34, .3), (MZT - 0.1, 3.10, 1.40, .32), (zc + 0.12, 3.10, 1.40, .32), (zc - 0.22, 3.28, 1.66, .55), (-6.55, 3.28, 1.66, .55), (-6.62, 3.22, 1.60, .52))], "cell")
    # 上面の弾室 (見える 2 発分) と口
    sub(b, prism(rounded([(WX - 2.72, -0.62), (WX + 2.05, -0.62), (WX + 2.05, 0.62), (WX - 2.72, 0.62)], 0.12, 2), RZ0 - PITCH * 2 + 0.55, 9, "XY"))
    sub(b, bx(WX + 1.0, WX + 4, -2, 2, 7.35, 9))                                 # 前は低い (送り込み)
    # 側面: 蓄電部の大きな傾いた窪みと放熱溝、後ろ寄りの挿入溝
    cs = []
    for s in (1, -1):
        cs.append(pocket(para(WX - 1.35, WX + 2.55, -5.6, 0.75, 0.25, 2, 0.16), s * 1.58, s * 1.66, "XZ", 0.03))
    sub(b, *cs)
    sub(b, *[pocket(para(WX - 0.65 + i * 0.75, WX - 0.33 + i * 0.75, -5.0, -1.9, 0.12, 1, 0.16), s * 1.42, s * 1.58, "XZ", 0.04, 0.05) for s in (1, -1) for i in range(4)])
    sub(b, *[pocket(rect(WX - 2.35, 5.72, 0.9, 0.62, 0.08, 1), s * 1.2, s * 1.40, "XZ", 0.03) for s in (1, -1)])   # 弾倉止めの欠き
    # 残量計の座
    for k in range(6):
        z = STEP0 + STEPP * k
        o = [(-3.28, -1.0), (-2.86, -1.42), (-2.42, -1.80), (-3.8, -1.8), (-3.8, 1.8), (-2.42, 1.80), (-2.86, 1.42), (-3.28, 1.0)]
        g = loft([[(WX + x, y, zz) for x, y in ((-3.28 + .10, -1.13), (-2.75, -1.56), (-3.9, -1.9), (-3.9, 1.9), (-2.75, 1.56), (-3.28 + .10, 1.13))] for zz in (z - 0.27, z + 0.27)], "seat")
        sub(b, g)
    return b


def gauge():
    """六段の残量計。後面から左右の斜面へ回り込む光の帯"""
    out = []
    for k in range(6):
        z = STEP0 + STEPP * k
        a = [(-2.80, 1.545), (-3.215, 1.13), (-3.215, -1.13), (-2.80, -1.545)]
        b = [(x + 0.10, y * 0.93) for x, y in a]
        out.append(prism([(WX + x, y) for x, y in a + b[::-1]], z - 0.15, z + 0.15, "XY", c=0.03))
    return out


def cell_base():
    b = loft([msec(z, a, h, k, k) for z, a, h, k in ((-6.55, 3.14, 1.52, .5), (-6.70, 3.36, 1.74, .58), (-7.42, 3.36, 1.74, .58), (MZB, 3.22, 1.60, .5))], "base")
    sub(b, *[pocket(rect(WX, -7.05, 3.6, 0.42, 0.18, 2), s * 1.62, s * 1.74, "XZ", 0.03) for s in (1, -1)])
    k = [screw((WX + x, 0, MZB), (0, 0, -1), 0.30, 0.05, 0.17, 0.12, True, seg=10) for x in (-2.35, 2.35)]
    c = [bx(WX - 3.17, WX - 3.02, y - 0.28, y + 0.28, 4.2, 7.3, 0.04) for y in (-0.62, 0.62)]          # 背面の銅接点
    fl = prism(rounded([(-0.55, 0), (0.55, 0), (0.42, 0.22), (-0.42, 0.22)], .05, 1), WX - 2.6, WX + 1.95, "YZ")
    fl.data.transform(Matrix.Translation((0, 0, RZ0 - PITCH * 2 + 0.52)))
    return b, k, c, fl


def slug(spent=False):
    """弾体: 前半は鋼の芯、後半は弾筒 (導電環つき)。使用済みは芯が抜けて花弁の開いた弾筒"""
    if not spent:
        s = lathe([(-2.2, 0), (-2.2, 0.44), (-2.1, 0.545), (-1.62, 0.575), (-1.62, 0.52), (-1.42, 0.52), (-1.42, 0.575), (-0.2, 0.575), (-0.2, 0.52), (0.0, 0.52), (0.0, 0.575), (0.62, 0.575), (0.72, 0.50), (0.72, 0)], 20, "X")
        c = lathe([(0.6, 0), (0.6, 0.40), (1.25, 0.40), (1.75, 0.30), (2.08, 0.15), (2.2, 0.0)], 16, "X")
        return [(s, "sabot"), (c, "core")]
    s = lathe([(-2.2, 0), (-2.2, 0.44), (-2.1, 0.545), (-1.62, 0.575), (-1.62, 0.52), (-1.42, 0.52), (-1.42, 0.575), (-0.55, 0.575), (-0.55, 0.42), (-1.3, 0.38), (-1.3, 0)], 20, "X")
    out = [(s, "sabot_hot")]
    for k in range(4):                                                          # 開いた花弁
        a0, a1 = k * pi / 2 + 0.10, (k + 1) * pi / 2 - 0.10
        R = []
        for x, r, t in ((-0.62, 0.50, 0.075), (-0.1, 0.56, 0.07), (0.5, 0.74, 0.055), (0.95, 1.0, 0.04)):
            w = (a1 - a0) * (1 - 0.10 * (x + 0.6))
            am = (a0 + a1) / 2
            A = [am - w / 2 + w * i / 4 for i in range(5)]
            R.append([(x + 0.03, (r + t) * cos(a), (r + t) * sin(a)) for a in A] + [(x, (r - t) * cos(a), (r - t) * sin(a)) for a in A[::-1]])
        out.append((loft(R, "petal"), "sabot_hot"))
    return out


# ================================================================ 材質 (ベイク元)
M = {}
LEFT, RIGHT, NL, NR = C.LEFT, C.RIGHT, C.NL, C.NR
SERIAL = "HW 080112"
ETCH, WHITE, SAFE = (0.44, 0.435, 0.42), (0.60, 0.60, 0.58), (0.72, 0.20, 0.03)


def T(g, name, lines, c, dirs, h, n, **kw):
    img, asp = text_image("l8_" + name, lines, **{"pad": 0.1, **kw})
    return g.stamp(img, [v * 0.01 for v in c], dirs[0], dirs[1], (h * asp * 0.01, h * 0.01), n)


def volt_icon():
    """高電圧の三角"""
    def d(im, px):
        p = lambda *q: [(x * px, y * px) for x, y in q]
        im.polygon(p((.5, .04), (.97, .90), (.03, .90)), fill=255)
        im.polygon(p((.5, .17), (.86, .835), (.14, .835)), fill=0)
        im.polygon(p((.56, .30), (.37, .60), (.49, .60), (.42, .80), (.64, .51), (.51, .51)), fill=255)
    return C.icon("l8_volt", d)


def coat(name, col=((0.0245, 0.0262, 0.0288), (0.0335, 0.0355, 0.0385)), rough=(0.50, 0.60), wear=0.34, scr=0.16, seed=0.0, marks=None, rub=None):
    """焼き付けた陶質の皮膜。角だけ地金のチタンが出る。金属度は地金の所だけ 1"""
    def build(g):
        n1 = g.noise(g.pos(48, (seed, 0, 0)), 1.0, 4.0, 0.55)
        n2 = g.noise(g.pos(2400, (0, seed, 0)), 1.0, 2.0, 0.55)
        big = g.noise(g.pos(20, (seed, 3, 1)), 1.0, 3.0, 0.6)
        e = g.wear(0.00045, wear, 320)
        sheen = g.ramp(g.edge(0.0014, 4.0, 2), 0.05, 0.8)
        s = g.scratches(80, (1, 0, 0.25), 0.02, seed)
        s = g.max(s, g.mul(g.scratches(120, (0.2, 0, 1), 0.02, seed + 5), 0.4))
        cav = g.inv(g.ramp(g.ao(0.0018, 3), 0.28, 0.85))
        base = g.mix(col[0], col[1], g.ramp(n1, 0.3, 0.7))
        ro = g.add(g.lerp(rough[0], rough[1], g.ramp(n1, 0.3, 0.7)), g.mul(g.sub(n2, 0.5), 0.10))
        hand = g.ramp(big, 0.44, 0.70)
        ro = g.sub(ro, g.mul(hand, 0.045))
        base = g.mix(base, tuple(c * 1.9 for c in col[1]), g.mul(sheen, 0.55))
        ro = g.sub(ro, g.mul(sheen, 0.07))
        if rub is not None:
            rb = g.mul(rub(g), g.ramp(g.noise(g.pos((160, 500, 500), (seed, 2, 0)), 1.0, 5.0, 0.7), 0.42, 0.68))
            base = g.mix(base, tuple(c * 2.4 for c in col[1]), g.mul(rb, 0.6))
            ro = g.sub(ro, g.mul(rb, 0.10))
        base = g.mix(base, tuple(c * 2.6 for c in col[1]), g.mul(s, scr * 1.6))
        grime = g.mul(cav, g.ramp(g.noise(g.pos(380), 1.0, 4.0), 0.25, 0.65))
        base = g.mix(base, (0.050, 0.044, 0.036), g.mul(grime, 0.45))
        ro = g.lerp(ro, 0.76, g.mul(grime, 0.55))
        h = g.sub(g.mul(n2, 0.16), g.mul(s, 0.30))
        for st, c, deep in (marks(g) if marks else ()):
            base = g.mix(base, c, g.mul(st, 0.86))
            ro = g.lerp(ro, 0.52, st)
            h = g.sub(h, g.mul(st, deep))
        base = g.mix(base, (0.50, 0.485, 0.46), e)
        ro = g.lerp(ro, 0.33, e)
        return dict(base=base, rough=g.math("MULTIPLY", ro, 1.0, clamp=True), metal=e, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0006)))
    return proc_mat("l8_" + name, build)


def winding(name, pitch=0.20, x0=0.0, seed=0.0):
    """エナメル線の巻線。x に沿って一巻きごとの丸みと色むら、溝の陰"""
    def build(g):
        X, Y, Z = xyz(g)
        t = g.math("DIVIDE", g.sub(X, x0), pitch)
        w = g.math("ABSOLUTE", g.math("SINE", g.mul(t, pi)))                     # 0 = 線の間, 1 = 線の頂
        turn = g.node("ShaderNodeTexWhiteNoise", noise_dimensions="1D")
        g.put(turn.inputs["W"], g.math("FLOOR", t))
        n1 = g.noise(g.pos(120, (seed, 0, 0)), 1.0, 4.0)
        n2 = g.noise(g.pos((3000, 500, 500)), 1.0, 2.0)
        col = g.mix((0.66, 0.255, 0.095), (0.80, 0.36, 0.155), g.add(g.mul(turn.outputs[0], 0.6), g.mul(n1, 0.4)))
        cav = g.inv(g.ramp(w, 0.10, 0.62))
        base = g.mix(col, (0.09, 0.028, 0.012), g.mul(cav, 0.86))
        heat = g.ramp(g.noise(g.pos(60, (seed + 4, 1, 0)), 1.0, 3.0), 0.55, 0.78)
        base = g.mix(base, (0.36, 0.115, 0.075), g.mul(heat, 0.45))             # 熱でくすんだ所
        dust = g.mul(g.inv(g.ramp(g.ao(0.003, 3), 0.35, 0.9)), 0.5)
        base = g.mix(base, (0.05, 0.038, 0.030), dust)
        ro = g.add(g.lerp(0.24, 0.36, n1), g.mul(cav, 0.35))
        h = g.add(g.mul(g.math("SQRT", w), 9.0), g.mul(n2, 0.25))
        return dict(base=base, rough=ro, metal=1.0, normal=g.bump(h, 0.00005, 1.0))
    return proc_mat("l8_" + name, build)


def hexes(g, a, b, p=0.34):
    """六角の粒。a, b は面内の座標 (cm)。返り値 0..1 (1 = 粒の頂)"""
    v = g.node("ShaderNodeCombineXYZ")
    g.put(v.inputs[0], g.math("DIVIDE", a, p))
    g.put(v.inputs[1], g.math("DIVIDE", b, p))

    def tri(k):
        u = g.add(g.mul(a, cos(k) / p), g.mul(b, sin(k) / p))
        return g.math("ABSOLUTE", g.sub(g.math("FLOORED_MODULO", u, 1.0), 0.5))
    m = g.min(g.min(tri(0), tri(pi / 3)), tri(2 * pi / 3))
    return g.ramp(m, 0.02, 0.17)


def materials():
    vi = volt_icon()
    nsh = (0, 1.2, 0.95)

    def cer_marks(g):
        ms = [T(g, "big", "L8", (15.45, 2.19, BZ + 0.50), LEFT, 1.35, NL),
              T(g, "stage", [("THUNDERHEAD", 1.0), ("7-STAGE COIL   12 mm", 0.62)], (12.45, 2.19, BZ + 0.47), LEFT, 0.78, NL, gap=0.45),
              T(g, "mk", [("HOHENWEHR", 1.0), ("ARSENAL", 1.0)], (-3.2, 2.19, 10.6), LEFT, 0.50, NL, gap=0.6), GATE(g, (-3.2, -2.19, 10.6), RIGHT, 1.35, NR),
              T(g, "st", "L8  THUNDERHEAD", (-9.6, -2.05, 11.35), RIGHT, 0.42, (0, -1, 0)), T(g, "st2", "L8  THUNDERHEAD", (-9.6, 2.05, 11.35), LEFT, 0.42, (0, 1, 0)),
              T(g, "opt", "R3", (7.0, 1.62, 15.46), LEFT, 0.40, NL), T(g, "bat", "CR2032", (5.6, -1.62, 15.46), RIGHT, 0.24, NR),
              T(g, "brr", "SLUG 12x44", (12.55, -2.25, 11.55), RIGHT, 0.26, NR)]
        return [(mx(g, ms), ETCH, 1.2)]
    M["cer"] = coat("cer", marks=cer_marks, seed=1.0, rub=lambda g: g.mul(g.ramp(xyz(g)[2], 13.1, 13.45), 0.8))
    GN = ((0.122, 0.123, 0.126), (0.140, 0.141, 0.144))

    def gun_marks(g):
        ms = [T(g, "mdl", [("L8 THUNDERHEAD", 1.0), ("CAL. 12 mm SABOT", 0.62)], (13.35, 1.88, 5.75), LEFT, 0.82, NL, gap=0.32), GATE(g, (12.7, 1.88, 4.60), LEFT, 0.80, NL),
              T(g, "ser", SERIAL, (13.6, -1.88, 5.75), RIGHT, 0.50, NR), T(g, "city", "HOHENWEHR ARSENAL", (13.0, -1.88, 4.75), RIGHT, 0.27, NR)]
        return [(mx(g, ms), (0.50, 0.495, 0.48), 2.0)]
    M["gun"] = C.metal("l8_gun", GN, (0.41, 0.46), wear=0.37, scr=0.2, seed=3.0, marks=gun_marks, lines=0.05, rub=lambda g: g.mul(g.ramp(xyz(g)[2], 3.4, 2.3), 0.7))
    BM = ((0.050, 0.052, 0.056), (0.068, 0.070, 0.075))

    def beam_marks(g):
        ms = []
        for i, x in enumerate(CX):
            ms.append(T(g, f"n{i}", str(i + 1), (x + 0.75, 1.17, 12.34), LEFT, 0.36, NL))
            ms.append(T(g, f"m{i}", str(i + 1), (x - 0.75, -1.17, 12.34), RIGHT, 0.36, NR))
        return [(mx(g, ms), ETCH, 0.8)]
    M["beam"] = C.metal("l8_beam", BM, (0.38, 0.47), wear=0.37, seed=5.0, lines=0.08, marks=beam_marks,
                        rub=lambda g: g.mul(g.ramp(xyz(g)[2], BT - 0.12, BT - 0.02), 0.8), soot=lambda g: g.mul(g.ramp(xyz(g)[0], 51.0, 55.5), 0.35))
    M["yoke"] = C.metal("l8_yoke", ((0.040, 0.041, 0.044), (0.056, 0.057, 0.060)), (0.46, 0.56), wear=0.37, seed=7.0, lines=0.55)
    TI = ((0.200, 0.194, 0.185), (0.250, 0.242, 0.229))
    M["ti"] = C.metal("l8_ti", TI, (0.35, 0.45), bare=(0.50, 0.485, 0.46), wear=0.36, scr=0.3, seed=9.0, lines=0.07, dirt=0.7)

    def burn(g):
        """放電で焼けた銃口: 藁色 → 紫 → 青"""
        return g.ramp(g.add(xyz(g)[0], g.mul(g.sub(g.noise(g.pos(90), 1.0, 4.0), 0.5), 1.8)), 56.4, 62.4, 0.0, 1.0, False)

    def hot(g):
        r = {}
        X, Y, Z = xyz(g)
        inn = g.ramp(g.math("ABSOLUTE", g.sub(Z, BZ)), 3.4, 1.1)                # 内側ほど強く焼ける
        b = g.mul(burn(g), g.lerp(0.55, 1.0, inn))
        n = g.noise(g.pos(140), 1.0, 5.0)
        base = g.mix(TI[0], TI[1], n)
        base = g.mix(base, (0.285, 0.200, 0.105), g.ramp(b, 0.22, 0.42))
        base = g.mix(base, (0.165, 0.098, 0.125), g.ramp(b, 0.42, 0.60))
        base = g.mix(base, (0.085, 0.115, 0.180), g.ramp(b, 0.60, 0.84))
        s = g.scratches(95, (1, 0, 0), 0.03, 3.0)
        e = g.max(g.wear(0.00045, 0.36, 300), g.mul(s, 0.3))
        base = g.mix(base, (0.50, 0.485, 0.46), e)
        k = g.mul(g.mul(g.ramp(inn, 0.72, 1.0), g.ramp(X, 56.0, 58.5)), g.ramp(g.noise(g.pos(260, (2, 1, 0)), 1.0, 5.0), 0.28, 0.62))
        cav = g.inv(g.ramp(g.ao(0.0016, 3), 0.25, 0.85))
        k = g.max(g.mul(k, 0.8), g.mul(cav, 0.6))
        base = g.mix(base, (0.028, 0.026, 0.025), k)
        ro = g.lerp(g.lerp(0.30, 0.42, n), 0.66, k)
        h = g.sub(g.mul(g.noise(g.pos((4200, 60, 60)), 1.0, 2.0), 0.08), g.mul(s, 0.4))
        r.update(base=base, rough=ro, metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0005)))
        return r
    M["ti_hot"] = proc_mat("l8_ti_hot", hot)
    M["steel"] = C.metal("l8_steel", ((0.105, 0.106, 0.108), (0.142, 0.142, 0.142)), (0.42, 0.54), bare=(0.48, 0.47, 0.45), wear=0.40, grain=0.2, seed=15.0)
    M["steel_in"] = C.metal("l8_in", ((0.30, 0.295, 0.285), (0.40, 0.39, 0.375)), (0.30, 0.42), bare=(0.55, 0.54, 0.52), seed=19.0, dirt=0.8, soot=lambda g: 0.4)
    M["steel_tr"] = C.metal("l8_tr", ((0.34, 0.33, 0.315), (0.42, 0.41, 0.39)), (0.28, 0.38), bare=(0.60, 0.59, 0.57), direction=(0, 0, 1), seed=21.0)
    M["chrome"] = C.metal("l8_chrome", ((0.46, 0.46, 0.455), (0.55, 0.55, 0.54)), (0.24, 0.34), bare=(0.66, 0.66, 0.65), scr=0.5, seed=25.0, dirt=0.75, lines=0.12,
                          soot=lambda g: g.mul(g.ramp(xyz(g)[0], 14.0, 15.0), 0.5))
    M["copper"] = winding("copper", 0.22, CX[0] - 1.1)
    M["copper_s"] = winding("copper_s", 0.16, 9.55, 3.0)
    M["lug"] = C.metal("l8_lug", ((0.62, 0.30, 0.15), (0.74, 0.38, 0.20)), (0.28, 0.40), bare=(0.85, 0.50, 0.32), seed=27.0, dirt=0.8)
    M["can"] = C.metal("l8_can", ((0.44, 0.445, 0.45), (0.52, 0.525, 0.53)), (0.30, 0.40), bare=(0.66, 0.66, 0.66), wear=0.30, scr=0.35, seed=29.0, lines=0.25, marks=lambda g: [
        (g.mul(band(g, xyz(g)[0], -18.6, -12.5, 0.03), 0.96), (0.030, 0.032, 0.035), 0.15),
        (mx(g, [T(g, "cp1", [("MAIN CAPACITOR  C1", 1.0), ("2.4 kJ   450 V   L8-C1", 0.66)], (-15.0, 1.42, CZ + 0.05), LEFT, 0.72, NL, gap=0.5),
                T(g, "cp2", [("MAIN CAPACITOR  C1", 1.0), ("2.4 kJ   450 V   L8-C1", 0.66)], (-16.1, -1.42, CZ + 0.05), RIGHT, 0.72, NR, gap=0.5)]), WHITE, 0.0),
        (mx(g, [g.stamp(vi, (-0.1795, 0.0142, CZ * 0.01), LEFT[0], LEFT[1], (0.0092, 0.0092), NL), g.stamp(vi, (-0.1315, -0.0142, CZ * 0.01), RIGHT[0], RIGHT[1], (0.0092, 0.0092), NR)]), SAFE, 0.0)])

    def grip_hex(g):
        at = g.node("ShaderNodeAttribute", attribute_name="pu")
        s = g.node("ShaderNodeSeparateXYZ")
        g.put(s.inputs[0], at.outputs["Vector"])
        u, v = g.mul(s.outputs[0], 100.0), g.mul(s.outputs[1], 100.0)
        return hexes(g, u, v, 0.30), band(g, v, 0.65, 8.9), 6.0

    def fg_hex(g):
        X, Y, Z = xyz(g)
        side = g.mul(band(g, X, 24.6, 33.4, 0.1), band(g, Z, 4.45, 8.1))
        ln = g.add(X, g.mul(Z, -LEAN))
        side = g.mul(side, g.max(g.ramp(ln, 24.35, 24.4), 0.0))
        return hexes(g, X, g.add(Z, g.mul(g.math("ABSOLUTE", Y), 0.6)), 0.30), side, 6.0
    PC = ((0.0205, 0.0215, 0.0230), (0.0300, 0.0310, 0.0335))
    M["poly_grip"] = C.poly("l8_grip", PC, relief=grip_hex, seed=1.0)
    M["poly_fg"] = C.poly("l8_fg", PC, relief=fg_hex, seed=2.0, marks=lambda g: [(mx(g, [g.stamp(vi, (0.3785, 0.0242, 0.0775), LEFT[0], LEFT[1], (0.0080, 0.0080), NL),
                          g.stamp(vi, (0.3785, -0.0242, 0.0775), RIGHT[0], RIGHT[1], (0.0080, 0.0080), NR)]), SAFE, 0.0)])
    M["poly"] = C.poly("l8_poly", seed=3.0)
    M["bobbin"] = C.poly("l8_bobbin", ((0.015, 0.0155, 0.0165), (0.022, 0.0225, 0.024)), (0.42, 0.54), seed=4.0)
    M["rubber"] = C.poly("l8_rubber", ((0.014, 0.014, 0.014), (0.021, 0.021, 0.021)), (0.74, 0.86), soft=True, seed=5.0,
                         relief=lambda g: (g.ramp(g.math("ABSOLUTE", g.sub(g.math("FLOORED_MODULO", g.math("DIVIDE", g.add(xyz(g)[2], g.mul(g.math("ABSOLUTE", xyz(g)[1]), -0.5)), 0.55), 1.0), 0.5)), 0.30, 0.18),
                                           g.mul(g.ramp(xyz(g)[0], -26.35, -26.5), band(g, xyz(g)[2], 3.2, 12.2)), 12.0))
    M["orange"] = C.poly("l8_orange", ((0.60, 0.120, 0.012), (0.72, 0.165, 0.020)), (0.44, 0.56), seed=8.0)
    M["glass"] = flat_mat("MI_ReflexGlass", (0.55, 0.75, 0.80), 0.04, 0.0, alpha=0.16)
    M["glow"] = flat_mat("MI_Arc_Glow", TEAL, 0.4, 0.0, emit=2.4)

    # --- 弾倉と弾体
    def cell_marks(g):
        ms = []
        for s, d, n in ((1, LEFT, NL), (-1, RIGHT, NR)):
            ms += [T(g, "cell", [("L8 CELL", 1.0), ("6 x 12 mm", 0.62)], (WX + 0.75, s * 1.58, -0.55), d, 0.92, n, gap=0.35)]
            ms += [T(g, "up", "HW-C6", (WX + 0.4, s * 1.40, 3.0), d, 0.36, n)]
        ms += [T(g, f"g{k}", str(k + 1), (WX - 3.28, -0.0, STEP0 + STEPP * k - 0.5), ((0, -1, 0), (0, 0, 1)), 0.20, (-1, 0, 0)) for k in range(6)]
        return [(mx(g, ms), ETCH, 0.8)]
    M["cell"] = coat("cell", marks=cell_marks, seed=11.0, rub=lambda g: g.mul(g.ramp(xyz(g)[2], 1.9, 3.0), 0.7))
    M["cell_base"] = C.metal("l8_cbase", GN, (0.38, 0.48), wear=0.39, seed=13.0)
    M["contact"] = C.metal("l8_contact", ((0.66, 0.34, 0.18), (0.78, 0.42, 0.23)), (0.24, 0.34), bare=(0.86, 0.52, 0.34), scr=0.6, direction=(0, 0, 1), seed=14.0)
    M["core"] = C.metal("l8_core", ((0.23, 0.232, 0.24), (0.30, 0.302, 0.31)), (0.22, 0.32), bare=(0.55, 0.55, 0.56), wear=0.30, seed=16.0, lines=0.1)
    M["sabot"] = C.metal("l8_sabot", ((0.60, 0.31, 0.165), (0.70, 0.385, 0.215)), (0.24, 0.34), bare=(0.85, 0.52, 0.35), wear=0.30, seed=17.0, lines=0.1,
                         marks=lambda g: [(T(g, "sl", "12 HW", (-0.8, -0.575, 0), RIGHT, 0.30, NR), (0.10, 0.045, 0.025), 1.4)])

    def sab_hot(g):
        X, Y, Z = xyz(g)
        n = g.noise(g.pos(300), 1.0, 5.0)
        t = g.add(X, g.mul(g.sub(n, 0.5), 0.6))
        base = g.mix((0.56, 0.29, 0.155), (0.66, 0.36, 0.20), n)
        base = g.mix(base, (0.40, 0.125, 0.135), g.ramp(t, -1.6, -0.7))
        base = g.mix(base, (0.115, 0.095, 0.16), g.ramp(t, -0.6, 0.1))
        base = g.mix(base, (0.045, 0.040, 0.040), g.ramp(t, 0.1, 0.7))
        base = g.mix(base, (0.95, 0.27, 0.035), g.mul(g.ramp(t, 0.62, 0.95), 0.9))   # まだ赤熱している縁
        cav = g.inv(g.ramp(g.ao(0.001, 3), 0.3, 0.9))
        base = g.mix(base, (0.03, 0.025, 0.022), g.mul(cav, 0.6))
        return dict(base=base, rough=g.lerp(0.34, 0.60, g.ramp(t, -0.8, 0.5)), metal=1.0, normal=g.bump(g.mul(n, 0.6), 0.00005, 0.9, g.round_edges(0.00015)))
    M["sabot_hot"] = proc_mat("l8_sabot_hot", sab_hot)
    return M


# ================================================================ 部品表・可動・JSON
PARTS = {
    "Receiver": (None, (0, 0, 0), None, None, 0, {}),
    "BoltCarrier": (None, (XBF, 0, BZ), "translate", (-1, 0, 0), TRAVEL, {"lock": 6.6}),
    "ChargingHandle": (None, (17.6, 0, 13.9), "translate", (-1, 0, 0), TRAVEL, {}),
    "Trigger": (None, (TPIN[0], 0, TPIN[1]), "rotate", (0, 1, 0), 11.0, {"break_at": 0.72}),
    "BoltCatch": (None, CATCH, "rotate", (1, 0, 0), 9.0, {}),
    "MagRelease": (None, (MRX[0], 0, MRX[1]), "translate", (0, 1, 0), 0.22, {}),
    "Sight": (None, (5.1, 0, STZ), None, None, 0, {}),
    "Lens": ("Sight", tuple(LC), None, None, 0, {}),
    "Glow": (None, (0, 0, 0), None, None, 0, {}),
}
MAGSET = ("Mag", "MagEmpty")


def origin(k):
    return PARTS[k][1] if k in PARTS else MAG_O if k in MAGSET else (0, 0, 0)


def weapon_json():
    cm, ax, dr = P9.cm, P9.ue_axis, P9.ue_dir
    parts = []
    for k, (par, o, kind, a, m, ex) in PARTS.items():
        base = PARTS[par][1] if par else (0, 0, 0)
        parts.append({"name": k, "mesh": f"SM_L8_{k}", "parent": par, "attach": cm(o, base),
                      "motion": {"type": kind, "axis": ax(kind, a), "min": 0, "max": m, **ex} if kind else None})
    return {
        "id": "L8", "display_ja": "L8 サンダーヘッド", "display_en": "L8 THUNDERHEAD", "action": "gas", "caliber": "12 mm sabot", "parts": parts,
        "points": {
            "muzzle": cm((XMZ, 0, BZ)), "muzzle_dir": [1.0, 0.0, 0.0], "eject": cm((12.3, -2.2, BZ + 0.1)), "eject_dir": dr((-0.20, -0.88, 0.43)),
            "sight_rear": cm((2.0, 0, LC.z)), "sight_front": cm((54.0, 0, LC.z)), "reflex_center": cm(LC), "reflex_normal": [-1.0, 0.0, 0.0],
            "reflex_half_size": [round(LHW, 3), round(LHH, 3), 0.0], "support": cm((29.0, 0, 6.35)), "foregrip": cm((35.3, 0, 5.0)), "rack": cm((17.0, 0, 13.9)),
            "magwell": cm((WX, 0, 2.2)), "magwell_dir": [0.0, 0.0, 1.0], "chamber": cm((XBF + R_L / 2, 0, BZ)), "trigger": cm((5.6, 0, 3.6)), "grip": [0.0, 0.0, 0.0],
            "stock": cm((XBT, 0, 7.6)), "sling": cm((-4.3, 2.35, 9.0)), "coil_first": cm((CX[0], 0, BZ)), "coil_last": cm((CX[-1], 0, BZ))},
        "mag": {"mesh": "SM_L8_Mag", "mesh_empty": "SM_L8_MagEmpty", "capacity": 6, "seat": cm(MAG_O), "rounds": [cm(p, MAG_O) for p in slots()], "round_mesh": "SM_L8_Slug",
                "case_mesh": "SM_L8_SlugSpent", "top": cm((WX, 0, MZT), MAG_O), "bottom": cm((WX, 0, MZB), MAG_O), "travel_in": 8.0,
                "gauge": {"slot": "MI_Arc_Glow", "steps": 6, "uv": "UV0.x: 段 i (0 = 一番下) は i/6 から (i+1)/6。残弾 n なら UV0.x < n/6 を光らせる",
                          "centers": [cm((WX - 3.2, 0, STEP0 + STEPP * k), MAG_O) for k in range(6)]}},
        "round": {"mesh": "SM_L8_Slug", "case_mesh": "SM_L8_SlugSpent"},
        "glow": {"mesh": "SM_L8_Glow", "slot": "MI_Arc_Glow", "color": list(TEAL), "uv": "UV0.x = 薬室 0 → 銃口 1。充電量 c なら UV0.x < c を強く光らせると段が順に灯る"},
        "materials": {"MI_L8": "T_L8", "MI_L8Mag": "T_L8Mag", "MI_Arc_Glow": "発光 (M_Emissive, Intensity)", "MI_ReflexGlass": "半透明。照準像は reflex_center を通り銃身と平行に見える"},
    }


def hulls(k):
    o = origin(k)
    g = lambda ps: [tuple((a - b) * 0.01 for a, b in zip(p, o)) for p in ps]
    b = lambda x0, x1, y, z0, z1: [(x, s * y, z) for x in (x0, x1) for s in (1, -1) for z in (z0, z1)]
    if k == "Receiver":
        L = [b(-5.2, 19.5, 2.2, 7.9, 13.5), b(19.5, 56.0, 2.2, 6.0, 13.4), b(56.0, XMZ, 1.3, 6.4, 13.2), b(20.2, 38.0, 2.3, 4.0, 6.0), b(XBT, -5.2, 1.6, 7.2, 13.0), b(XBT, -22.0, 1.4, 2.2, 7.2),
             [(*axis_pt(t, f)[:1], s * 1.4, axis_pt(t, f)[1]) for t in (-7.2, 4.6) for f in (-2.4, 2.4) for s in (1, -1)], b(8.8, 17.0, 1.95, 2.2, 7.9)]
        return [ucx_hull("a", g(p), i) for i, p in enumerate(L)]
    if k in MAGSET:
        return [ucx_hull("a", g(b(WX - 3.3, WX + 3.3, 1.7, MZB, 1.7)), 0), ucx_hull("a", g(b(WX - 3.1, WX + 3.1, 1.4, 1.7, MZT)), 1)]
    if k in ("Slug", "SlugSpent"):
        return [ucx_hull("a", g([(x, *p) for x, r in ((-R_L / 2, 0.56), (0.9, 0.56 if k == "Slug" else 0.98)) + (((2.1, 0.2),) if k == "Slug" else ()) for p in circle(r, 8)]))]
    return []


# ================================================================ 組み立て
CFG = {"body": ("L8", "MI_L8", 4096), "mag": ("L8Mag", "MI_L8Mag", 2048)}


def close_up(k, ps):
    obs = [o for o, _, _ in ps]
    for o in obs:
        if check_solid(o)[1]:
            clean(o, 1e-4)
        q = C.safe_tri(o)
        if q:
            log(f"  {k}/{o.name}: 割り直した面 {q}")
    n = C.cull(obs) if k not in ("Lens", "Glow") else 0
    for o, mk, _ in ps:
        a = {"yoke": 25, "winding": 40}.get(mk, 40)
        sm(o, 60 if k == "Lens" else a)
        assign(o, M[mk])
    ob = C.finish(J(obs, k), k)
    log(f"{k}: 見えない面 -{n}  → {tris(ob)} tris")
    return ob


def lay_uv(ob, f):
    lay = ob.data.uv_layers.new(name="UVMap")
    for lp in ob.data.loops:
        lay.data[lp.index].uv = f(ob.data.vertices[lp.vertex_index].co * 100)


def build_all():
    C.PIECES.clear()
    build_body()
    log("組んだ三角形", {k: sum(tris(o) for o, _, _ in ps) for k, ps in C.PIECES.items()})
    body, extra = [], {}
    for part, ps in C.PIECES.items():
        ob = close_up(part, ps)
        if part == "Lens":
            lay_uv(ob, lambda c: (0.5 - c.y / (2 * LHW), 0.5 + (c.z - LC.z) / (2 * LHH)))
            extra[part] = ob
        elif part == "Glow":
            lay_uv(ob, lambda c: (min(1, max(0, (c.x - 15.0) / (XMZ - 15.0))) if c.x > 15 else 0.02 + 0.0001 * c.x, 0.5 + 0.1 * (c.z - BZ)))
            extra[part] = ob
        else:
            body.append(ob)
    b, k, c, fl = cell_base()
    q = [(cell(), "cell"), (b, "cell_base"), (fl, "poly")] + [(o, "steel") for o in k] + [(o, "contact") for o in c]
    mag = [close_up("MagEmpty", [(o, m, 1) for o, m in q])]
    gs = []
    for i, o in enumerate(gauge()):
        sm(o, 40)
        assign(o, M["glow"])
        gs.append(C.finish(o, f"g{i}"))
        lay_uv(gs[-1], lambda c, i=i: ((i + 0.1 + 0.8 * min(1, max(0, (c.z - (STEP0 + STEPP * i) + 0.15) / 0.3))) / 6, 0.5 + 0.25 * c.y))
    extra["Gauge"] = J(gs, "Gauge")
    ammo = [C.finish(J([sm(assign(o, M[m]), 38) for o, m in slug(sp)]), n, flat=False) for n, sp in (("Slug", False), ("SlugSpent", True))]
    sets = {"body": body, "mag": mag + ammo}
    log("三角形", {k: sum(tris(o) for o in v) for k, v in sets.items()}, {o.name: (tris(o), check_solid(o)) for v in list(sets.values()) + [list(extra.values())] for o in v})
    return sets, extra


def export_all(sets, extra):
    E = {o.name: o for v in sets.values() for o in v}
    E["Mag"] = J([dup(E["MagEmpty"], "Mag"), extra.pop("Gauge")], "Mag")
    E.update(extra)
    for k, o in E.items():
        o.name = k
        set_pivot(o, [c * 0.01 for c in origin(k)])
    return E


def write_fbx(E):
    for k, o in E.items():
        n, col = f"SM_L8_{k}", hulls(k)
        i = export_fbx(o, n, collisions=col)
        for c in col:
            bpy.data.objects.remove(c)
        chk = [r for r in reimport_check(n) if not r["name"].startswith("UCX")][0]
        log(f"{n:22s} tris {i['tris']:5d} size {i['size_cm']} reimport {[round(v * 100, 2) for v in chk['size_m']]} uv {chk['uv']} slots {chk['slots']} col {i['collisions']}")


# ================================================================ 検品シート: 書き出した FBX を読み直して JSON どおりに組む
def load_fbx():
    """空の場面へ FBX を読み、焼いたテクスチャの材質を着せる"""
    reset(8)
    mats = {"MI_L8": tex_mat("MI_L8", "L8", vcol=False), "MI_L8Mag": tex_mat("MI_L8Mag", "L8Mag", vcol=False), "MI_ReflexGlass": flat_mat("MI_ReflexGlass", (0.55, 0.75, 0.80), 0.04, 0.0, alpha=0.16),
            "MI_Arc_Glow": flat_mat("MI_Arc_Glow", TEAL, 0.4, 0.0, emit=2.4)}
    B = {}
    for k in list(PARTS) + ["Mag", "MagEmpty", "Slug", "SlugSpent"]:
        old = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=str(MESH / f"SM_L8_{k}.fbx"))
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


def assemble(B, pose=None, rounds=6, mag=True, chamber=False, hide=(), spent=None):
    D = json.loads((DATA / "weapons" / "L8.json").read_text(encoding="utf-8"))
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
            show("Slug", d @ Matrix.Translation(bl(r)))
    if chamber:
        show("Slug", Matrix.Translation(bl(D["points"]["chamber"])))
    if spent:
        show("SlugSpent", Matrix.Translation(Vector(spent) * 0.01) @ Matrix.Rotation(0.5, 4, "Y") @ Matrix.Rotation(-0.7, 4, "Z"))
    bpy.context.view_layer.update()
    return out


def loose(B, items):
    out = []
    for k, p, r in items:
        o = bpy.data.objects.new("view_" + k, B[k])
        link(o).matrix_world = Matrix.Translation(Vector(p) * 0.01) @ Matrix.Rotation(rad(r[2]), 4, "Z") @ Matrix.Rotation(rad(r[1]), 4, "Y") @ Matrix.Rotation(rad(r[0]), 4, "X")
        out.append(o)
    bpy.context.view_layer.update()
    return out


HERO = ((18.5, 0, 7.0), (0.62, -1, 0.32), 86)


def sheets(which="ABC", samples=24):
    B, out = load_fbx(), []
    c = (17.0, 0, 6.6)
    if "A" in which:
        g = assemble(B)
        r = C.shots(g, "A", {"side": (c, (0, -1, 0.05), 94), "side2": (c, (0, 1, 0.05), 94), "hero": HERO, "hero2": ((15, 0, 7), (-0.75, 1, 0.42), 76)}, (1600, 680), samples)
        out.append(contact(r, "sheet_A_overall.png", 1, 1600))
        C.clear_views()
    if "B" in which:
        g = assemble(B)
        J1 = {"recR": ((9.5, -1.5, 8), (0.25, -1, 0.22), 25), "recL": ((10, 1.5, 8.5), (0.05, 1, 0.25), 25), "fpv": ((13, 0, 12), (-1, 0.26, 0.52), 27), "muz": ((53, 0, 9.6), (0.75, -1, 0.32), 21),
              "coil": ((30, 0, 9), (0.2, -1, 0.4), 23), "stock": ((-15, 0, 8.2), (-0.55, 1, 0.3), 27)}
        r = C.shots(g, "B", J1, (800, 540), samples)
        C.clear_views()
        g = assemble(B, {"BoltCarrier": 1, "ChargingHandle": 1, "Trigger": 1, "BoltCatch": 1, "MagRelease": 1, "MagOut": 7.0}, 6, True, True, spent=(12.6, -5.4, 12.2))
        r += C.shots(g, "B2", {"open": ((11, -1, 7.8), (0.3, -1, 0.42), 27)}, (800, 540), samples)
        C.clear_views()
        g = loose(B, [("Mag", (0, 0, 0), (0, 0, 0)), ("MagEmpty", (9.5, 7, 0), (0, 0, -60)), ("Slug", (-6.2, -6.2, -4.2), (0, 0, 35)), ("SlugSpent", (-9.5, -2, -4.2), (0, 0, 130))])
        g += loose(B, [("Slug", (-0.35, 0, 10.22), (0, 0, 0)), ("Slug", (-0.35, 0, 8.96), (0, 0, 0))])
        r += C.shots(g, "B3", {"mag": ((-0.5, 0, 1.6), (-1, -0.62, 0.42), 27)}, (800, 540), samples)
        out.append(contact(r, "sheet_B_close.png", 2, 1600))
        C.clear_views()
    if "C" in which:                                                            # 可動の検査用 (小さめ)
        g = assemble(B, {"BoltCarrier": 1, "ChargingHandle": 1, "Trigger": 1, "BoltCatch": 1, "MagRelease": 1}, 0, True, False)
        r = C.shots(g, "C", {"backL": ((9, 1, 9), (0.05, 1, 0.45), 26), "backT": ((9, 0, 12), (-0.8, 0.5, 0.8), 24), "eye": ((6.3, 0, 17.2), (-1, 0, 0.0), 10), "under": ((12, 0, 5), (-0.5, -1, -0.6), 26)}, (700, 470), 14)
        out.append(contact(r, "sheet_C_poses.png", 2, 1400))
        C.clear_views()
    return out


def draft(name, sets, extra):
    """焼く前の見え。手続き材質のまま"""
    mag, slugs = sets["mag"][0], sets["mag"][1:]
    objs = sets["body"] + [mag] + list(extra.values())
    c = (17.0, 0, 6.6)
    V = {"side": (c, (0, -1, 0.05), 94), "hero": HERO, "hero2": ((15, 0, 7), (-0.75, 1, 0.42), 84), "under": ((12, 0, 5), (-0.5, -1, -0.6), 30), "recL": ((10, 1.5, 8.5), (0.05, 1, 0.25), 25),
         "muz": ((52, 0, 9.6), (0.75, -1, 0.32), 24), "stock": ((-15, 0, 8.2), (-0.55, 1, 0.3), 27)}
    r = C.shots(objs, "d", V, (700, 330), 10)
    for o, p, a in zip(slugs, ((9, -6, 5), (16.5, -5.5, -5)), (20, -150)):
        o.matrix_world = Matrix.Translation(Vector(p) * 0.01) @ Matrix.Rotation(rad(a), 4, "Z")
    bpy.context.view_layer.update()
    r += C.shots([mag, extra["Gauge"]] + slugs, "d", {"mag": ((WX, -2, 0.4), (-1, -0.75, 0.42), 30)}, (700, 330), 10)
    return contact(r, f"draft_{name}.png", 2, 1400)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--draft", nargs="?", const="a")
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
        log(str(draft(a.draft, sets, extra)))
        return
    out = TEX
    if a.preview:
        import twlib.mats as tm
        out = tm.TEX = PREVIEW / "tex"
        out.mkdir(parents=True, exist_ok=True)
    still = P9.seen_fraction(sets["body"] + sets["mag"][:1])
    alone = {o.name: P9.seen_fraction([o])[o.name] for v in sets.values() for o in v}
    for k, objs in sets.items():
        tex, slot, size = CFG[k]
        size = size // 4 if a.preview else size
        seen = {n: np.maximum(still[n], alone[n] * {"BoltCarrier": 0.25, "ChargingHandle": 0.6}.get(n, 0.75)) for n in (o.name for o in objs)} if k == "body" else {o.name: alone[o.name] for o in objs}
        C.unwrap(objs, seen, {"Sight": 0.6, "Slug": 1.0, "SlugSpent": 1.0})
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
        write_json("weapons/L8.json", weapon_json())
        write_fbx(E)
        log("FBX / JSON")
        if not a.no_shots:
            for p in sheets():
                log(str(p))


if __name__ == "__main__":
    main()
