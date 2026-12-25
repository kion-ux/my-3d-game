"""P9 KESTREL (ケストレル) 9x19 拳銃 / 弾倉 / 9mm 実包・空薬莢 の生成

  python gen_p9.py                全部作り直す (形状→アトラス→ベイク→FBX→JSON→確認シート)
  python gen_p9.py --only body    銃本体だけ   (mag / ammo も可)
  python gen_p9.py --preview      低解像度の確認だけ。書き出しなし
  python gen_p9.py --no-bake      既存テクスチャを使って FBX/JSON/シートだけ更新

形状はすべて cm・武器座標 (原点 O=中指が巻くグリップ中心, +X 銃口, +Z 上, +Y 左) で組み、最後にメートルへ直す。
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
import bmesh  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

# ------------------------------------------------------------------ 寸法 (cm)
LEAN = (0.309, 0.0, 0.951)          # グリップ軸 (上向き)
KX = LEAN[0] / LEAN[2]              # 高さ 1 あたりの前進量
BORE = 6.50                         # 銃身軸の高さ
SL_X0, SL_X1 = -3.20, 15.20         # スライド前後端
SL_Z0, SL_Z1 = 4.80, 7.70           # スライド下端 / 上面
SL_W = 1.30                         # スライド半幅
FR_TOP = 4.77                       # フレーム上端
BREECH = 4.00                       # 薬室後端 (銃身後端面)
BFACE = 3.85                        # 包底面 (薬莢の底が当たる面)
MUZZLE = 15.40
PORT_X1 = 6.88
ROD_Z = 5.34
TRAVEL, LOCK = 3.90, 3.60
SIGHT_Z = 8.12                      # 照準線の高さ
TRIG = (5.12, 4.53)                 # 引き金ピン
TDOWN = (8.72, 4.47)                # 分解レバー軸
MAGREL = (3.74, 2.62)
MAG_DX = 0.37                       # 弾倉軸の前寄せ量 (z=0 での x)
BUTT = ((1.32, -4.93), (-4.42, -4.66))   # 銃把底面の前端・後端
ROUND_Z = 5.46                      # 装填位置の一番上の実包の高さ
ROUND_X = 2.105
ROUND_L = 2.969                     # 実包の全長
BARREL_PIVOT = (11.3, 0.0, BORE)    # 銃身が傾く支点(後退しきったスライドの前壁)
MAG_O = (MAG_DX, 0.0, 0.0)          # 弾倉の原点(胴の中央)
SERIAL = "HW 004217"


def gx(z, off=0.0):
    """グリップ軸に平行な線の x 座標"""
    return KX * z + off


def grip_s(x, z):
    return LEAN[0] * x + LEAN[2] * z


def grip_a(x, z):
    return LEAN[2] * x - LEAN[0] * z


def sstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


# ------------------------------------------------------------------ 形状の補助
def XZ(o, y0, y1, holes=(), name="p", mat=None):
    return plate(o, y1 - y0, (y0 + y1) / 2, name, mat, holes, "XZ")


def YZ(o, x0, x1, holes=(), name="p", mat=None):
    return plate(o, x1 - x0, (x0 + x1) / 2, name, mat, holes, "YZ")


def XY(o, z0, z1, holes=(), name="p", mat=None):
    return plate(o, z1 - z0, (z0 + z1) / 2, name, mat, holes, "XY")


def bx(x0, x1, y0, y1, z0, z1, name="bx", mat=None):
    return box((x1 - x0, y1 - y0, z1 - z0), ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), name, mat)


def rrect(cx, cy, w, h, r, seg=4):
    x, y = w / 2, h / 2
    return rounded([(cx - x, cy - y), (cx + x, cy - y), (cx + x, cy + y), (cx - x, cy + y)], r, seg)


def rot2(pts, c, deg):
    a = math.radians(deg)
    return [(c[0] + (p[0] - c[0]) * math.cos(a) - (p[1] - c[1]) * math.sin(a),
             c[1] + (p[0] - c[0]) * math.sin(a) + (p[1] - c[1]) * math.cos(a)) for p in pts]


def loft(rings, name="loft", mat=None, cap=True):
    """同じ点数の輪をつないだソリッド"""
    bm = bmesh.new()
    R = [[bm.verts.new(p) for p in r] for r in rings]
    n = len(R[0])
    for a, b in zip(R[:-1], R[1:]):
        for i in range(n):
            j = (i + 1) % n
            bm.faces.new((a[i], a[j], b[j], b[i]))
    if cap:
        bm.faces.new(R[0])
        bm.faces.new(R[-1])
    return from_bmesh(name, bm, mat)


def to_m(ob):
    ob.data.transform(Matrix.Scale(0.01, 4))
    ob.data.update()
    bpy.context.view_layer.update()          # bound_box の古い値が残るのを防ぐ
    return ob


def path_re(ctrl, step=0.6, arc=15.0):
    """制御点 (x, z, 角R, 縁の丸みR [, 次の点までの分割幅]) を、縁R つきの細かい折れ線にする"""
    n = len(ctrl)
    P = [Vector(c[:2]) for c in ctrl]
    seg = []
    for i in range(n):
        p, a, b = P[i], P[i - 1], P[(i + 1) % n]
        u, v = a - p, b - p
        lu, lv = u.length, v.length
        u, v = u / lu, v / lv
        ang = math.acos(max(-1, min(1, u.dot(v))))
        r = ctrl[i][2]
        if r <= 0 or ang > math.pi - 0.02:
            seg.append([tuple(p)])
            continue
        d = min(r / math.tan(ang / 2), lu * 0.49, lv * 0.49)
        r = d * math.tan(ang / 2)
        c = p + (u + v).normalized() * (r / math.sin(ang / 2))
        s, e = p + u * d - c, p + v * d - c
        a0, a1 = math.atan2(s.y, s.x), math.atan2(e.y, e.x)
        da = (a1 - a0 + math.pi) % math.tau - math.pi
        k = max(2, round(abs(math.degrees(da)) / arc))
        seg.append([(c.x + r * math.cos(a0 + da * t / k), c.y + r * math.sin(a0 + da * t / k)) for t in range(k + 1)])
    out = []
    for i in range(n):
        re0, re1 = ctrl[i][3], ctrl[(i + 1) % n][3]
        out += [(q[0], q[1], re0) for q in seg[i]]
        a, b = Vector(seg[i][-1]), Vector(seg[(i + 1) % n][0])
        st = ctrl[i][4] if len(ctrl[i]) > 4 else step
        k = max(1, math.ceil((b - a).length / st))
        for t in range(1, k):
            f = t / k
            q = a.lerp(b, f)
            g = f * f * (3 - 2 * f)
            out.append((q.x, q.y, re0 + (re1 - re0) * g))
    return out


def inflate(outer, holes, W, name="skin", K=4, inner=(), mat=None):
    """側面輪郭を左右へふくらませた殻。輪郭点は (x, z, 縁の丸みR)、W(x,z) は半幅。
    縁に沿った輪の中に、輪郭ごとに違う丸み(グリップ 12mm、用心金 2mm など)を持たせられる"""
    from mathutils.geometry import delaunay_2d_cdt

    def orient(lp, ccw):
        a = sum(p[0] * q[1] - q[0] * p[1] for p, q in zip(lp, lp[1:] + lp[:1]))
        return list(lp) if (a > 0) == ccw else list(lp)[::-1]

    loops = [orient(outer, True)] + [orient(h, False) for h in holes]
    bm = bmesh.new()
    lasts = []
    for lp in loops:
        n = len(lp)
        nr = []
        for i in range(n):
            a, p, b = Vector(lp[i - 1][:2]), Vector(lp[i][:2]), Vector(lp[(i + 1) % n][:2])
            e1, e2 = (p - a).normalized(), (b - p).normalized()
            n1, n2 = Vector((-e1.y, e1.x)), Vector((-e2.y, e2.x))
            m = (n1 + n2).normalized()
            nr.append(m / max(0.3, m.dot(n1)))
        rings = []
        for k in range(K + 1):
            th = math.pi / 2 * k / K
            L, Rr = [], []
            for i in range(n):
                re = lp[i][2]
                q = Vector(lp[i][:2]) + nr[i] * (re * (1 - math.cos(th)))
                y = float(W(q.x, q.y)) - re * (1 - math.sin(th))
                L.append(bm.verts.new((q.x, y, q.y)))
                Rr.append(bm.verts.new((q.x, -y, q.y)))
            rings.append((L, Rr))
        for i in range(n):
            j = (i + 1) % n
            bm.faces.new((rings[0][0][i], rings[0][0][j], rings[0][1][j], rings[0][1][i]))
            for k in range(K):
                a, b = rings[k], rings[k + 1]
                bm.faces.new((a[0][i], b[0][i], b[0][j], a[0][j]))
                bm.faces.new((a[1][i], a[1][j], b[1][j], b[1][i]))
        lasts.append(rings[-1])
    vs, es, own = [], [], []
    for L, Rr in lasts:
        b = len(vs)
        n = len(L)
        vs += [Vector((v.co.x, v.co.z)) for v in L]
        own += list(zip(L, Rr))
        es += [(b + i, b + (i + 1) % n) for i in range(n)]
    polys = [[(v.co.x, v.co.z) for v in L] for L, _ in lasts]

    def inside(p, poly):
        c = False
        for i in range(len(poly)):
            (x1, y1), (x2, y2) = poly[i], poly[(i + 1) % len(poly)]
            if (y1 > p[1]) != (y2 > p[1]) and p[0] < (x2 - x1) * (p[1] - y1) / (y2 - y1) + x1:
                c = not c
        return c

    allp = np.array([q for pl in polys for q in pl])
    for p in inner:
        if inside(p, polys[0]) and not any(inside(p, h) for h in polys[1:]) and \
                np.min(np.hypot(allp[:, 0] - p[0], allp[:, 1] - p[1])) > 0.22:
            vs.append(Vector(p))
            y = float(W(*p))
            own.append((bm.verts.new((p[0], y, p[1])), bm.verts.new((p[0], -y, p[1]))))
    ov, _e, of, orig, _x, _y = delaunay_2d_cdt(vs, es, [], 0, 1e-7)
    mp = {i: o[0] for i, o in enumerate(orig) if o}
    for f in of:
        c = sum((ov[i] for i in f), Vector((0, 0))) / len(f)
        if inside(c, polys[0]) and not any(inside(c, h) for h in polys[1:]):
            bm.faces.new([own[mp[i]][0] for i in f])
            bm.faces.new([own[mp[i]][1] for i in reversed(f)])
    return from_bmesh(name, bm, mat)


# ------------------------------------------------------------------ フレーム
def frame_W(x, z):
    """フレームの半幅。グリップ 15mm / 上部 13mm / 用心金 6mm をなめらかにつなぐ"""
    s = grip_s(x, z)
    k = sstep(1.5, 3.5, z)
    w = 1.50 * (1 - k) + 1.30 * k
    w += 0.07 * (1 - sstep(-4.75, -4.1, s))                                  # 弾倉口の張り出し
    w -= 0.17 * np.exp(-((x - 4.0) / 1.25) ** 2 - ((z - 2.95) / 0.85) ** 2)  # 人差し指の逃げ
    w -= 0.05 * np.exp(-((x - 0.4) / 1.5) ** 2 - ((z - 3.55) / 0.55) ** 2)   # 親指の当たり
    g = sstep(3.75, 5.35, x) * (1 - sstep(2.75, 3.50, z))
    w = w * (1 - g) + 0.60 * g
    if x < -2.2:                                                              # 尾栓側へ丸くすぼめる
        t = min(1.0, (-2.2 - x) / 1.72)
        q = float(sstep(2.6, 3.7, z))
        w = w * (1 - q + q * (1 - 0.10 * t) * math.sqrt(max(0.0, 1 - (0.93 * t) ** 3.2)))
    return w


def frame_skin():
    top = 5.70
    outer = [
        (gx(top, 12.95), top, 0, 0.09, 9),
        (gx(3.50, 12.95), 3.50, 0.22, 0.09, 1.2),
        (9.33, 3.50, 0.42, 0.16, 0.45),
        (8.70, 1.50, 0.40, 0.20, 0.7),
        (5.55, 1.50, 1.6, 0.17, 0.45),
        (4.30, 1.792, 0, 0.18, 0.32),
        (3.28, 2.03, 0.55, 0.45, 0.32),
        (gx(0.55, 2.63), 0.55, 2.0, 1.20, 1.3),
        (gx(-5.6, 2.63), -5.6, 0, 1.20, 9),
        (gx(-8.0, 2.63), -8.0, 0, 0.10, 9),
        (gx(-8.0, -2.63), -8.0, 0, 0.10, 9),
        (gx(-5.6, -2.63), -5.6, 0, 1.20, 1.3),
        (gx(-1.5, -2.73), -1.5, 7.0, 1.20, 1.0),
        (gx(1.9, -2.63), 1.9, 6.0, 1.10, 0.6),
        (-1.265, 4.20, 0.97, 0.55, 0.35),
        (-3.80, 4.27, 0.30, 0.26, 0.4),
        (-3.80, top, 0, 0.26, 1.6),
    ]
    hole = [
        (4.36, 4.30, 0.35, 0.16, 0.8),
        (8.44, 4.30, 0.35, 0.16, 0.6),
        (7.82, 2.08, 0.45, 0.16, 0.7),
        (4.86, 2.08, 0.62, 0.17, 0.4),
        (4.40, 3.10, 1.2, 0.20, 0.4),
    ]
    pts = [(x, z) for x in np.arange(-1.6, 9.6, 0.48) for z in np.arange(0.6, 4.8, 0.44)]
    pts += [(gx(z, a), z) for z in (-4.8, -4.4, -3.9, -2.0, -0.5) for a in (-1.1, 0.0, 1.1)]
    pts += [(x, z) for x in (10.5, 12.0, 13.4) for z in (4.1,)]
    return inflate(path_re(outer), [path_re(hole)], frame_W, "Frame", 4, pts)


# ------------------------------------------------------------------ スライド
def slide_section(dy=0.0, top=0.0, bot=0.0, inset=0.0):
    """スライド外形の断面 (y, z)。dy=側面の絞り, top/bot=上下の絞り, inset=全周の面取り量"""
    i = inset
    h = [(1.22 - dy - i, SL_Z0 + bot + i), (1.30 - dy - i, 4.88 + bot + i), (1.30 - dy - i, 5.40),
         (1.245 - dy - i, 5.455), (1.245 - dy - i, 6.93 - top * 0.8 - i * 0.4), (0.64 - dy * 0.4 - i * 0.4, SL_Z1 - top - i)]
    return h + [(-y, z) for y, z in reversed(h)]


def slide_ring(x, **k):
    return [(x, y, z) for y, z in slide_section(**k)]


def build_slide(M):
    """スライド本体・照準器・抽筒子・カバープレート・後端プレート"""
    b = loft([slide_ring(SL_X0, inset=0.07), slide_ring(SL_X0 + 0.07), slide_ring(13.3), slide_ring(14.70, dy=0.10),
              slide_ring(15.08, dy=0.15, top=0.09), slide_ring(SL_X1, dy=0.15, top=0.09, inset=0.12)], "Slide", M["nitride"])
    cuts = []
    # 内部: 前側は銃身と復座ばねの部屋、後ろ側は弾倉の口と撃発機構が通る溝(中央に送弾リブを残す)
    cuts.append(YZ([(-0.97, 4.6), (0.97, 4.6), (0.97, 6.90), (0.66, 7.34), (-0.66, 7.34), (-0.97, 6.90)], BREECH - 0.02, 14.42))
    cuts.append(YZ([(-0.97, 4.6), (0.97, 4.6), (0.97, 5.86), (0.36, 5.86), (0.36, 5.65), (-0.36, 5.65), (-0.36, 5.86), (-0.97, 5.86)],
                   -2.70, BREECH + 0.1))
    for sg in (1, -1):
        cuts.append(bx(-4, 14.0, min(sg * 0.9, sg * 1.07), max(sg * 0.9, sg * 1.07), 5.04, 5.24))        # レール溝
    # 前壁: 銃身の穴とばね案内棒の穴 (口元は面取り)
    cuts.append(lathe([(14.2, 0.715), (15.13, 0.715), (15.30, 0.80)], 40, "X", (0, 0, BORE)))
    cuts.append(lathe([(14.2, 0.305), (15.15, 0.305), (15.30, 0.36)], 24, "X", (0, 0, ROD_Z)))
    cut(b, *cuts)
    cuts = []
    # 排莢口: 上面と右側面を開ける。角は R を付ける
    cuts.append(YZ([(-1.6, 5.98), (-0.5, 5.98), (-0.5, 6.6), (0.67, 6.6), (0.67, 8.2), (-1.6, 8.2)], BREECH - 0.02, PORT_X1))
    cuts.append(XZ(rounded([(BREECH - 0.05, 5.90), (PORT_X1 + 0.09, 5.90), (PORT_X1 + 0.09, 8.3), (BREECH - 0.05, 8.3)], [0, 0.17, 0, 0], 4),
                   -1.6, -1.17))                                                       # 口の外側の逃げ面
    # 包底面: 薬莢の底が入るくぼみ、撃針孔、蹴子溝
    cuts.append(YZ([(-1.3, 6.24), (-0.36, 6.24), (-0.36, 5.5), (0.36, 5.5), (0.505, 5.9), (0.505, 6.60), (0.36, 6.93), (0.10, 7.02), (-0.10, 7.02),
                    (-0.36, 6.93), (-0.47, 6.76), (-1.3, 6.76)], BFACE, BREECH + 0.2))
    cuts.append(cyl(0.085, 0.8, (BFACE - 0.1, 0, BORE), "X", 12))
    cuts.append(bx(-2.6, BREECH + 0.2, 0.37, 0.53, 5.5, 6.22))
    # 抽筒子の座 (右側面)
    cuts.append(XZ(rounded([(1.02, 6.27), (BREECH + 0.1, 6.27), (BREECH + 0.1, 6.73), (1.02, 6.73)], [0.2, 0, 0, 0.2], 5), -1.6, -0.93))
    # スライド止めの切り欠き (両側)
    for sg in (1, -1):
        cuts.append(XZ(rounded([(6.30, 4.5), (6.80, 4.5), (6.80, 5.12), (6.30, 5.12)], [0, 0, 0.08, 0.08], 3),
                       *sorted((sg * 0.9, sg * 1.5))))
    # 光学照準器用の切り欠き(カバープレートが入る)
    cuts.append(bx(-1.05, 3.33, -1.5, 1.5, 7.25, 8.2))
    # 照門・照星のあり溝
    cuts.append(XZ([(-2.42, 7.42), (-1.36, 7.42), (-1.50, 7.75), (-1.50, 8.2), (-2.28, 8.2), (-2.28, 7.75)], -1.6, 1.6))
    # 後端プレートの座
    cuts.append(YZ(rrect(0, 6.13, 1.66, 2.26, 0.22, 4), SL_X0 - 0.1, SL_X0 + 0.05))
    cut(b, *cuts)
    # すべり止め: グリップ軸と同じ 18 度に傾けた溝
    cuts = []
    n = [(-2.52 + 0.43 * i) for i in range(8)] + [(10.55 + 0.43 * i) for i in range(6)]
    for x in n:
        for sg in (1, -1):
            h = 0.085
            cuts.append(XZ([(x - h, 5.56), (x + h, 5.56), (x + h + KX * 2.0, 7.56), (x - h + KX * 2.0, 7.56)],
                           *sorted((sg * 1.170, sg * 1.6))))
    cut(b, *cuts)
    assign(b, M["nitride"])

    parts = [b]
    # カバープレート(スライド上面と同じ断面)とねじ 2 本
    sec = [(0.985, 7.26), (0.64, 7.70), (-0.64, 7.70), (-0.985, 7.26)]
    pl = YZ(sec, -1.025, 3.305, name="cover", mat=M["plate"])
    cut(pl, *[lathe([(7.52, 0.285), (7.80, 0.285)], 24, "Z", (x, 0, 0)) for x in (-0.42, 2.70)])
    assign(pl, M["plate"])
    parts.append(pl)
    for x in (-0.42, 2.70):
        sc = lathe([(7.50, 0.0), (7.50, 0.265), (7.655, 0.265), (7.685, 0.235), (7.685, 0.115), (7.56, 0.105), (7.56, 0.0)], 18, "Z", (x, 0, 0),
                   "scr", M["black"])
        parts.append(hexify(sc, (x, 0), 0.118))
    # 照門
    rs = XZ([(-2.40, 7.44), (-1.38, 7.44), (-1.50, 7.72), (-1.42, 7.76), (-1.42, 8.07), (-1.52, SIGHT_Z), (-2.44, SIGHT_Z), (-2.50, 8.06),
             (-2.46, 7.74), (-2.28, 7.72)], -1.0, 1.0, name="rsight", mat=M["sight"])
    side = [(0.95, 7.0), (0.95, 7.32), (0.80, 7.72), (0.78, 8.02), (0.68, 8.4)]
    keep = YZ([(1.02, 7.2), (1.02, 7.24), (0.80, 7.56), (0.80, 7.98), (0.62, 8.2)] + [(-y, z) for y, z in
              reversed([(1.02, 7.2), (1.02, 7.24), (0.80, 7.56), (0.80, 7.98), (0.62, 8.2)])], -3, 0)
    boolean(rs, keep, "INTERSECT")
    cut(rs, YZ([(-0.185, 7.80), (0.185, 7.80), (0.185, 8.3), (-0.185, 8.3)], -3, -1),
        *[cyl(0.105, 0.06, (-2.485, y, 7.955), "X", 16) for y in (0.46, -0.46)],
        lathe([(8.00, 0.09), (8.3, 0.09)], 6, "Z", (-1.86, -0.46, 0)))
    assign(rs, M["sight"])
    parts.append(rs)
    # 照星
    fs = XZ([(13.92, 7.60), (14.72, 7.60), (14.72, 7.72), (14.36, 8.02), (14.20, SIGHT_Z), (13.92, SIGHT_Z), (13.90, 8.09)], -0.165, 0.165,
            name="fsight", mat=M["sight"])
    cut(fs, cyl(0.105, 0.06, (13.915, 0, 7.955), "X", 16))
    assign(fs, M["sight"])
    base = XZ([(13.80, 7.62), (14.80, 7.62), (14.74, 7.735), (13.86, 7.735)], -0.36, 0.36, name="fbase", mat=M["sight"])
    parts += [fs, base]
    # 蓄光点: 照星は琥珀、照門は緑
    for (x, y), mt in (((13.921, 0), M["lume_a"]), ((-2.468, 0.46), M["lume_g"]), ((-2.468, -0.46), M["lume_g"])):
        d = lathe([(x + 0.03, 0.0), (x + 0.03, 0.092), (x + 0.006, 0.092), (x, 0.0)], 16, "X", (0, y, 7.955), "lume", mt)
        parts.append(d)
    # 抽筒子
    ex = XZ(rounded([(1.05, 6.30), (4.09, 6.30), (4.09, 6.70), (1.05, 6.70)], [0.18, 0.04, 0.04, 0.18], 4), -1.232, -0.98, name="ext", mat=M["steel"])
    cut(ex, bx(1.0, 1.9, -1.4, -1.19, 6.2, 6.8), bx(3.62, 3.99, -1.12, -0.9, 6.2, 6.8))
    claw = XY(rounded([(3.985, -1.20), (4.09, -1.20), (4.09, -0.52), (4.03, -0.44), (3.985, -0.44)], [0, 0, 0.03, 0.02, 0], 2), 6.31, 6.69, name="claw")
    union(ex, claw)
    assign(ex, M["steel"])
    parts.append(ex)
    # 後端プレートと撃針の状態表示
    rp = YZ(rrect(0, 6.13, 1.62, 2.22, 0.20, 4), SL_X0 + 0.012, SL_X0 + 0.12, name="rplate", mat=M["polymer"])
    cut(rp, cyl(0.12, 0.6, (SL_X0, 0, BORE), "X", 16), cyl(0.07, 0.6, (SL_X0, 0, 5.36), "X", 10))
    assign(rp, M["polymer"])
    parts.append(rp)
    parts.append(lathe([(SL_X0 + 0.11, 0.0), (SL_X0 + 0.11, 0.1), (SL_X0 + 0.06, 0.1), (SL_X0 + 0.035, 0.07), (SL_X0 + 0.035, 0.0)], 12, "X",
                       (0, 0, BORE), "cocked", M["red"]))
    return join(parts, "Slide")


def hexify(ob, c, r):
    """ねじ頭の丸穴を六角穴に整える(半径 r 未満の輪を 6 角形へ寄せる)"""
    for v in ob.data.vertices:
        d = Vector((v.co.x - c[0], v.co.y - c[1]))
        if 1e-4 < d.length < r:
            a = math.atan2(d.y, d.x)
            k = math.cos(math.pi / 6) / math.cos((a % (math.pi / 3)) - math.pi / 6)
            v.co.x, v.co.y = c[0] + d.x * k, c[1] + d.y * k
    ob.data.update()
    return ob


# ------------------------------------------------------------------ 銃身・復座ばね
def build_barrel(M):
    """銃身: 施条のある貫通した銃腔、薬室、送弾斜面、閉鎖ブロック(刻印面)、傾動ラグ"""
    st = M["stainless"]
    r = 0.68
    tube_ = lathe([(BREECH + 1.0, r), (13.9, r), (13.96, 0.690), (15.33, 0.690), (MUZZLE, 0.62)], 40, "X", (0, 0, BORE), "Barrel", st)
    # 閉鎖ブロック: スライドの排莢口にはまる角形。上面はスライドの面取りに合わせる
    top = 7.655
    h = [(0.66, 5.74), (0.925, 5.98), (0.925, 6.98), (0.585, top)]
    blk = YZ(h + [(-y, z) for y, z in reversed(h)], BREECH, PORT_X1 - 0.04, name="blk")
    cut(blk, XZ([(6.3, 5.6), (6.95, 5.6), (6.95, 6.2)], -2, 2))                        # 前下の斜面
    hood = YZ([(-0.33, 7.05), (0.33, 7.05), (0.33, top), (-0.33, top)], BFACE + 0.02, BREECH + 0.3, name="hood")
    lug = XZ([(4.72, 5.05), (5.05, 4.98), (6.15, 4.98), (6.38, 5.2), (6.38, 5.9), (4.72, 5.9)], -0.40, 0.40, name="lug")
    union(tube_, blk, hood, lug)
    cuts = [lathe([(BREECH - 0.5, 0.56), (BREECH, 0.555), (BREECH + 0.06, 0.4985), (5.88, 0.486), (5.92, 0.452), (6.10, 0.445), (15.0, 0.445), (15.02, 0.445)],
                  36, "X", (0, 0, BORE), "chamber")]
    # 送弾斜面: 薬室の下縁から斜めに掘った溝
    ramp = cyl(0.47, 3.2, (0, 0, 0), "X", 28, "ramp")
    move(ramp, (BREECH - 0.62, 0, BORE - 1.02), (0, -38, 0))
    cuts.append(ramp)
    cuts.append(bx(BREECH - 0.2, BREECH + 0.17, -1.5, -0.40, 6.20, 6.80))                  # 抽筒子の逃げ
    cuts.append(lathe([(15.0, 0.445), (15.24, 0.445), (15.25, 0.50), (15.30, 0.56), (15.6, 0.56)], 36, "X", (0, 0, BORE)))   # 銃口の皿
    cuts.append(XZ(rounded([(4.95, 5.10), (5.22, 5.10), (5.78, 5.42), (5.50, 5.42)], 0.09, 3), -1, 1))                       # 傾動カム溝
    cut(tube_, *cuts)
    assign(tube_, st)
    # 施条: 6 条右回り。溝の間の山を別の殻として入れる
    seg, L = 6, []
    xs = [6.02] + [6.6 + i * 1.08 for i in range(8)] + [15.225]
    for k in range(seg):
        rings = []
        for x in xs:
            t = math.tau * k / seg - (x - 6.0) / 25.0 * math.tau
            w = math.radians(17)
            rr = 0.452
            ri = 0.424 if 6.3 < x < 15.2 else 0.434
            pts = [(rr, t - w), (rr, t + w), (ri, t + w * 0.86), (ri, t), (ri, t - w * 0.86)]
            rings.append([(x, q * math.cos(a), BORE + q * math.sin(a)) for q, a in pts])
        L.append(loft(rings, "land", M["land"]))
    return join([tube_, *L], "Barrel")


def build_rod(M):
    """復座ばね組: 後ろの受け皿・案内棒・圧縮長のばね・前カラー。前端はスライドの穴から見える"""
    z = ROD_Z
    rod = lathe([(6.46, 0.0), (6.46, 0.40), (6.50, 0.44), (6.62, 0.44), (6.66, 0.40), (6.66, 0.235), (15.10, 0.235), (15.17, 0.20),
                 (15.17, 0.12), (15.06, 0.11), (15.06, 0.0)], 20, "X", (0, 0, z), "RecoilRod", M["black"])
    col = lathe([(10.26, 0.24), (10.26, 0.42), (10.44, 0.42), (10.48, 0.38), (10.48, 0.24)], 20, "X", (0, 0, z), "col", M["black"], closed=True)
    pts = []
    n, coils = 14, 11
    for i in range(coils * n + 1):
        t = i / (coils * n)
        a = math.tau * coils * t
        pts.append((6.70 + t * 3.52, 0.345 * math.cos(a), z + 0.345 * math.sin(a)))
    sp = sweep(pts, [(-0.075, -0.05), (0.075, -0.05), (0.075, 0.05), (-0.075, 0.05)], "spring", M["spring"], up=(1, 0, 0))
    return join([rod, col, sp], "RecoilRod")


# ------------------------------------------------------------------ 操作部品
def build_trigger(M):
    """平面引き金と中央の安全ブレード"""
    al = M["alloy"]
    face = [(5.50, 4.42), (5.60, 3.60), (5.745, 2.52), (5.80, 2.34), (5.72, 2.25), (5.52, 2.30), (5.36, 2.62), (5.20, 3.30), (4.93, 4.05), (4.86, 4.42)]
    t = XZ(rounded(face, [0.05, 0, 0.10, 0.05, 0.07, 0.10, 0.3, 0.5, 0.1, 0.05], 4), -0.36, 0.36, name="Trigger", mat=al)
    bevel_edges(t, 0.075, 2, 50)
    up = XZ(rounded([(4.88, 4.30), (5.50, 4.30), (5.44, 4.72), (4.90, 4.72)], 0.12, 3), -0.32, 0.32, name="tu")
    union(t, up)
    cut(t, bx(5.24, 6.2, -0.125, 0.125, 2.62, 4.6), cyl(0.135, 2, (TRIG[0], 0, TRIG[1]), "Y", 14))
    assign(t, al)
    b = XZ(rounded([(5.30, 4.36), (5.555, 4.36), (5.63, 4.02), (5.745, 3.72), (5.86, 2.86), (5.84, 2.70), (5.60, 2.70), (5.30, 3.60)],
                   [0.08, 0.08, 0.2, 0.25, 0.06, 0.05, 0.05, 0.2], 3), -0.105, 0.105, name="TriggerBlade", mat=M["blade"])
    bevel_edges(b, 0.022, 1, 50)
    assign(b, M["blade"])
    return t, b


def build_slidestop(M):
    """両側スライド止め: 引き金ピンを軸にした薄いレバー。親指の当たりだけ外へ張り出す"""
    st = M["phos"]
    o = [(5.36, 4.53), (5.28, 4.70), (5.10, 4.755), (3.05, 4.755), (1.72, 4.755), (1.60, 4.64), (1.68, 4.40), (2.95, 4.36), (3.35, 4.55), (4.75, 4.50), (4.95, 4.31),
         (5.20, 4.29)]
    lv = XZ(rounded(o, [0.12, 0.1, 0.12, 0, 0.09, 0.06, 0.10, 0.22, 0.25, 0.2, 0.12, 0.12], 3), 1.315, 1.445, name="ss", mat=st)
    pad = loft([[(x, y, z) for x, z in rounded([(1.64, a), (2.98, a), (2.98 - q, c), (1.64 + q * 0.4, c)], [0.05, 0.05, 0.05, 0.05], 2)]
                for y, a, c, q in ((1.40, 4.39, 4.735, 0.0), (1.52, 4.43, 4.735, 0.05), (1.60, 4.54, 4.715, 0.20))], "pad", st)
    union(lv, pad)
    cut(lv, *[bx(x - 0.035, x + 0.035, 1.47, 1.8, 4.3, 5) for x in (1.86, 2.02, 2.18, 2.34, 2.50, 2.66)], cyl(0.135, 1, (TRIG[0], 1.4, TRIG[1]), "Y", 16))
    assign(lv, st)
    pin = lathe([(-1.455, 0.0), (-1.455, 0.085), (-1.43, 0.115), (1.43, 0.115), (1.455, 0.085), (1.455, 0.0)], 16, "Y", (TRIG[0], 0, TRIG[1]), "pin", M["steel"])
    tab = bx(2.74, 3.04, 1.02, 1.33, 4.40, 4.755, "tab", st)
    r = mirror_y(lv, "ssr")
    tab2 = mirror_y(tab, "tab2")
    return join([lv, r, pin, tab, tab2], "SlideStop")


def build_magrel(M):
    """弾倉止め: 左に親指の当たる台形ボタン、右は面一の端面"""
    x, z = MAGREL
    o = [(x - 0.42, z - 0.30), (x + 0.30, z - 0.36), (x + 0.40, z + 0.28), (x - 0.24, z + 0.36)]
    a = rounded(o, 0.15, 4)
    k = lambda s: [(x + (p - x) * s, z + (q - z) * s) for p, q in a]
    b = loft([[(p, y, q) for p, q in k(s)] for y, s in ((-1.24, 0.97), (-1.21, 1.0), (1.41, 1.0), (1.46, 0.93), (1.475, 0.80))], "MagRelease", M["phos"])
    cut(b, *[move(bx(-1, 1, -0.028, 0.028, -0.024, 0.024), (x, 1.478, z + dz), (0, 18, 0)) for dz in (-0.24, -0.12, 0.0, 0.12, 0.24)])
    # 弾倉の切り欠きに掛かる爪 (銃把の内側に見える)
    c = bx(3.02, 3.40, -0.35, 0.55, z - 0.16, z + 0.16, "catch")
    union(b, c)
    return assign(b, M["phos"])


def build_takedown(M):
    """分解レバー: 右側は溝付きの軸端"""
    x, z = TDOWN
    st = M["phos"]
    o = [(x + 0.24, z - 0.16), (x + 0.24, z + 0.17), (x - 0.10, z + 0.215), (x - 1.24, z + 0.17), (x - 1.32, z - 0.02), (x - 1.18, z - 0.16), (x - 0.35, z - 0.12), (x - 0.12, z - 0.225)]
    lv = XZ(rounded(o, [0.16, 0.16, 0.2, 0.08, 0.09, 0.08, 0.2, 0.15], 4), 1.312, 1.47, name="Takedown", mat=st)
    pad = XZ(rounded([(x - 1.30, z - 0.13), (x - 0.72, z - 0.11), (x - 0.72, z + 0.17), (x - 1.24, z + 0.155)], [0.06, 0.03, 0.03, 0.06], 3), 1.44, 1.575, name="pad")
    union(lv, pad)
    cut(lv, *[bx(x - d - 0.03, x - d + 0.03, 1.52, 1.8, z - 0.3, z + 0.3) for d in (0.83, 0.95, 1.07, 1.19)])
    assign(lv, st)
    sh = lathe([(-1.345, 0.0), (-1.345, 0.19), (-1.315, 0.22), (1.36, 0.22), (1.36, 0.0)], 20, "Y", (x, 0, z), "shaft", M["steel"])
    cut(sh, bx(x - 0.3, x + 0.3, -1.5, -1.29, z - 0.032, z + 0.032))
    assign(sh, M["steel"])
    return join([lv, sh], "Takedown")


def mag_slice(z, grow=0.0, ymax=1.03, front=None, rear=None, r_f=0.72, r_r=0.34, seg=4):
    """弾倉(または挿入口)の水平断面。軸の傾きぶん前後にのびる。front/rear は軸からの前後端"""
    cx = gx(z, MAG_DX)
    f = 1.814 if front is None else front
    b = 1.814 if rear is None else rear
    p = rounded([(cx - b - grow, -ymax - grow), (cx + f + grow, -ymax - grow), (cx + f + grow, ymax + grow), (cx - b - grow, ymax + grow)],
                [r_r + grow * 0.5, r_f + grow * 0.5, r_f + grow * 0.5, r_r + grow * 0.5], seg)
    return [(x, y, z) for x, y in p]


def grip_half(x, z):
    """角丸断面を含めたグリップ表面の実際の半幅"""
    e = max(0.0, abs(grip_a(x, z)) - 1.3)
    return float(frame_W(x, z)) - 1.2 + math.sqrt(max(0.0, 1.44 - min(e, 1.2) ** 2))


def butt_z(x, off=0.0):
    (x0, z0), (x1, z1) = BUTT
    return z0 + (x - x0) * (z1 - z0) / (x1 - x0) + off


def build_frame(M):
    """樹脂フレーム。外皮(inflate)に、弾倉口・内部の溝・レール・ピン穴を掘り、鋼部品を別殻で入れる"""
    b = frame_skin()
    cuts = [bx(-9, 20, -5, 5, FR_TOP, 9),
            XZ([(-9, butt_z(-9)), (6, butt_z(6)), (6, -12), (-9, -12)], -5, 5)]
    # 弾倉口: 下端は 45 度前後のじょうごで受ける
    cuts.append(loft([mag_slice(z, 0.06) for z in (-6.0, 5.2)], "well"))
    cuts.append(loft([mag_slice(-5.35, 0.36), mag_slice(-4.25, 0.055)], "funnel"))
    cuts.append(bx(-1.30, 1.0, -0.95, 0.95, 2.95, 5))                                    # 撃発機構の部屋
    cuts.append(bx(3.30, 7.40, -0.95, 0.95, 4.55, 5))                                    # 閉鎖ブロックの部屋
    cuts.append(YZ(rounded([(-0.56, 4.12), (0.56, 4.12), (0.62, 5.0), (-0.62, 5.0)], [0.3, 0.3, 0, 0], 4), 7.55, 14.22))      # 復座ばねの溝
    cuts.append(bx(14.0, 15, -0.42, 0.42, 4.60, 5))
    cuts.append(bx(4.76, 6.02, -0.41, 0.41, 4.05, 4.9))                                  # 引き金の抜け穴
    cut(b, *cuts)
    # 前下のアクセサリーレール: 側面の溝 + 横溝 3 本
    cuts = []
    pr = [(0.78, 4.03), (0.78, 4.31), (1.7, 4.31), (1.7, 3.3), (0.86, 3.3), (0.86, 3.50), (1.06, 3.65), (1.06, 3.75)]
    for sg in (1, -1):
        cuts.append(YZ([(sg * y, z) for y, z in pr], 9.80, 15.2))
    for i in range(3):
        cuts.append(bx(10.35 + i, 10.35 + i + 0.525, -1.7, 1.7, 3.2, 3.80))
    x, z = MAGREL
    o = [(x - 0.42, z - 0.30), (x + 0.30, z - 0.36), (x + 0.40, z + 0.28), (x - 0.24, z + 0.36)]
    cuts.append(XZ(rounded([(x + (p - x) * 1.05, z + (q - z) * 1.05) for p, q in o], 0.16, 4), -2, 2))
    cuts.append(cyl(0.235, 4, (TDOWN[0], 0, TDOWN[1]), "Y", 20))
    pins = [(6.72, 4.53, 0.135), (-0.62, 3.62, 0.150), (TRIG[0], TRIG[1], 0.150)]
    for px, pz, r in pins:
        cuts.append(cyl(r + 0.012, 4, (px, 0, pz), "Y", 16))
    # 銃把後ろ下: つり紐を通す空洞と横棒
    cuts.append(loft([[(gx(zz, -2.13) + a * 0.21, b_ * 0.62, zz) for a, b_ in circle(1.0, 14)] for zz in (-5.6, -3.4)], "cord"))
    cuts.append(cyl(0.142, 4, (-3.80, 0, -4.12), "Y", 16))
    # 右側面の製造番号プレートの窓
    cuts.append(XZ(rounded([(0.42, 3.60), (2.62, 3.60), (2.74, 3.98), (0.54, 3.98)], 0.07, 3), -1.6, -1.165))
    cut(b, *cuts)
    assign(b, M["polymer"])
    parts = [b]
    for px, pz, r in pins[:2]:
        w = float(frame_W(px, pz)) - 0.02
        parts.append(lathe([(-w, 0.0), (-w, r * 0.62), (-w + 0.035, r), (w - 0.035, r), (w, r * 0.62), (w, 0.0)], 16, "Y", (px, 0, pz), "pin", M["steel"]))
    w = grip_half(-3.80, -4.12) - 0.05
    parts.append(lathe([(-w, 0.075), (-w, 0.115), (-w + 0.02, 0.135), (w - 0.02, 0.135), (w, 0.115), (w, 0.075)], 14, "Y", (-3.80, 0, -4.12), "roll", M["steel"], closed=True))
    parts.append(XZ(rounded([(0.44, 3.62), (2.605, 3.62), (2.72, 3.96), (0.555, 3.96)], 0.06, 3), -1.205, -1.10, name="serial", mat=M["plate"]))
    # 鋼のシャシー: レール、閉鎖ブロック、蹴子
    for sg in (1, -1):
        rl = [(0.80, 4.4), (0.935, 4.4), (0.935, 5.07), (1.045, 5.07), (1.045, 5.21), (0.80, 5.21)]
        for x0, x1 in ((-2.05, -0.75), (5.35, 6.95)):
            parts.append(YZ([(sg * y, zz) for y, zz in rl], x0, x1, name="rail", mat=M["steel"]))
    parts.append(XZ(rounded([(6.02, 4.45), (7.38, 4.45), (7.38, 4.86), (6.25, 4.86)], [0, 0, 0.08, 0.1], 3), -0.78, 0.78, name="lockblk", mat=M["steel"]))
    parts.append(XZ(rounded([(-0.9, 4.2), (-0.12, 4.2), (0.20, 5.2), (0.28, 6.08), (0.05, 6.10), (-0.9, 5.0)], [0, 0, 0, 0.03, 0.05, 0.1], 2), 0.385, 0.515,
                    name="ejector", mat=M["steel"]))
    return join(parts, "Frame")


# ------------------------------------------------------------------ 弾倉
def round_slots(n=17):
    """千鳥に積んだ実包の中心 (武器座標)。0 が一番上"""
    out = [(ROUND_X, 0.0, ROUND_Z)]
    ys = [0.0, 0.33, -0.42] + [0.43 if i % 2 else -0.43 for i in range(3, n)]     # 上ほど弾倉が狭いので左右の振れを抑える
    z = ROUND_Z
    for i in range(1, n):
        z -= math.sqrt(0.992 ** 2 - (ys[i] - ys[i - 1]) ** 2)                     # 隣の薬莢と触れ合う距離 (実包の径 0.991)
        out.append((ROUND_X + KX * (z - ROUND_Z), ys[i], z))
    return out


def build_mag(M):
    """鋼板の 17 連弾倉。中空で、上端はリップ、側面に残弾確認孔、底に樹脂の底板"""
    st = M["magsteel"]
    lv = [(-4.98, 1.03, 1.814, 1.814), (3.30, 1.03, 1.814, 1.814), (4.35, 0.99, 1.80, 1.80), (5.10, 0.775, 1.78, 1.76), (5.50, 0.665, 1.76, 1.74),
          (5.70, 0.62, 1.75, 1.73), (5.80, 0.52, 1.74, 1.72)]
    t = 0.085
    rf = [0.72, 0.72, 0.66, 0.52, 0.46, 0.42, 0.34]
    out = loft([mag_slice(z, 0, y, f, r, q, min(0.34, y * 0.5)) for (z, y, f, r), q in zip(lv, rf)], "Mag", st)
    inn = [(-4.96, 1.03, 1.814, 1.814), *lv[1:-2], (5.62, 0.63, 1.75, 1.73), (5.715, 0.54, 1.74, 1.72)]
    inn = loft([mag_slice(z, -t, y, f, r, q, min(0.34, y * 0.5)) for (z, y, f, r), q in zip(inn, rf)], "inn")
    cuts = [XY(rounded([(-1.0, -0.425), (4.6, -0.425), (4.6, 0.425), (-1.0, 0.425)], 0, 1), 5.62, 6.2),
            XZ(rounded([(2.55, 6.3), (2.85, 5.62), (3.50, 5.12), (4.5, 4.94), (4.5, 6.3)], [0, 0.35, 0.4, 0, 0], 4), -2, 2),        # 前上: 弾頭が抜ける切り下げ
            XZ(rounded([(-1.0, 5.36), (0.62, 5.36), (0.62, 6.4), (-1.0, 6.4)], [0, 0.1, 0, 0], 3), -0.40, 0.40),                   # 後ろ上: 送弾リブの逃げ
            bx(gx(2.62, MAG_DX) + 1.50, 4.6, 0.10, 0.62, 2.40, 2.84)]                                                          # 弾倉止めの掛かり穴
    slots = round_slots()
    for i in range(3, 17):
        if i % 4 in (0, 3):
            sg = 1 if i % 2 == 0 else -1
            x, _, z = slots[i]
            cuts.append(cyl(0.185, 0.8, (x - 0.55, sg * 1.1, z), "Y", 14))
    cut(out, inn, *cuts)          # 閉じた空洞だけを先に抜くと clean() が内壁を裏返すので、口や窓と同時に抜く
    assign(out, st)
    # 底板: 銃把の底と面をそろえ、前だけ小指が掛かるよう張り出す
    def fp(z, g, lip):
        c = gx(z, 0.0)
        p = rounded([(c - 2.50 - g, -1.36 - g), (c + 2.42 + lip + g, -1.30 - g), (c + 2.42 + lip + g, 1.30 + g), (c - 2.50 - g, 1.36 + g)],
                    [0.95, 0.95, 0.95, 0.95], 4)
        return [(x, y, butt_z(x) + z + 4.8) for x, y in p]
    base = loft([fp(-4.83, 0.10, 0.02), fp(-4.90, 0.16, 0.05), fp(-5.05, 0.17, 0.20), fp(-5.24, 0.17, 0.24), fp(-5.35, 0.06, 0.14)], "base", M["mbase"])
    cut(base, lathe([(-6.0, 0.16), (-5.0, 0.16)], 16, "Z", (gx(-5.2, 0.55), 0, 0)),
        *[loft([[(gx(-5, -0.6) + a * 0.9, sg * 1.78 + c * 0.32, z) for a, c in circle(1.0, 14)] for z in (-6, -4.93)], "scal") for sg in (1, -1)])
    assign(base, M["mbase"])
    det = lathe([(-5.24, 0.0), (-5.24, 0.10), (-5.20, 0.145), (-5.0, 0.145), (-5.0, 0.0)], 14, "Z", (gx(-5.2, 0.55), 0, 0), "det", M["steel"])
    return join([out, base, det], "Mag")


def build_follower(M):
    """橙色の送り板と、圧縮したばね(底まで縮んだ厚み)。原点位置は空のとき(最上段)の姿勢"""
    def ring(z, y, f, r, q):
        return mag_slice(z, -0.115, y, f, r, q, min(0.3, y * 0.5), seg=2)
    b = loft([ring(4.04, 0.975, 1.80, 1.80, 0.6), ring(4.30, 0.94, 1.80, 1.80, 0.6), ring(4.90, 0.80, 1.72, 1.76, 0.5), ring(5.14, 0.73, 1.60, 1.74, 0.45)], "Follower", M["orange"])
    # 上面: 片側だけ高い山(千鳥の一番下の弾を寄せる形)
    top = YZ(rounded([(-0.60, 4.8), (0.44, 4.8), (0.44, 5.34), (0.20, 5.52), (-0.10, 5.45), (-0.42, 5.08), (-0.60, 5.03)], [0, 0, 0.12, 0.12, 0.25, 0.15, 0.05], 2), 0.62, 3.05, name="ft")
    cut(top, XZ([(2.6, 6), (3.1, 5.0), (3.4, 5.0), (3.4, 6)], -2, 2))
    union(b, top)
    cut(b, bx(gx(4, MAG_DX) - 1.05, gx(4, MAG_DX) + 1.2, -0.62, 0.62, 3.2, 4.50))
    assign(b, M["orange"])
    pts = []
    sq = rounded([(-0.92, -0.50), (1.02, -0.50), (1.02, 0.50), (-0.92, 0.50)], 0.35, 1)
    n = len(sq)
    for i in range(n * 3 + 1):
        z = 4.42 - i / (n * 3) * 0.44
        x, y = sq[i % n]
        pts.append((gx(z, MAG_DX) + x, y, z))
    sp = sweep(pts, circle(0.055, 4), "mspring", M["spring"])
    return join([b, sp], "Follower")


# ------------------------------------------------------------------ 9mm 実包
def build_round(M, fired=False):
    """9x19mm: 原点は実包の中心、+X が弾頭側。fired=True は撃ち終えた空薬莢"""
    seg = 20
    L = ROUND_L
    rim = [(0.0, 0.232), (0.0, 0.455), (0.022, 0.498), (0.110, 0.498), (0.130, 0.470), (0.136, 0.436), (0.205, 0.436), (0.290, 0.4955), (1.895, 0.4835), (1.915, 0.479)]
    if fired:
        prim = [(0.045, 0.0), (0.035, 0.045), (0.010, 0.085), (0.008, 0.195), (0.020, 0.222)]
        prof = prim + rim + [(1.915, 0.455), (1.88, 0.4515), (0.62, 0.440), (0.44, 0.33), (0.40, 0.10), (0.36, 0.0)]
    else:
        prim = [(0.012, 0.0), (0.008, 0.195), (0.020, 0.222)]
        prof = prim + rim + [(1.900, 0.4535), (1.925, 0.4505), (2.02, 0.4505), (2.22, 0.432), (2.44, 0.378), (2.66, 0.290), (2.83, 0.190), (2.93, 0.095), (L, 0.0)]
    ob = lathe([(x - L / 2, r) for x, r in prof], seg, "X", (0, 0, 0), "Case" if fired else "Round", M["brass"])
    me = ob.data
    pi = [p.index for p in me.polygons if p.center.x < -L / 2 + 0.05 and math.hypot(p.center.y, p.center.z) < 0.21]
    assign(ob, M["primer"], pi)
    if not fired:
        assign(ob, M["copper"], [p.index for p in me.polygons if p.center.x > 1.905 - L / 2])
    return ob


# ------------------------------------------------------------------ 刻印の原画
def gate_mark(name, px=256):
    """社印: 角形の水門枠の下に三段の波。透明でない RGBA の白黒画像"""
    from PIL import Image, ImageDraw
    im = Image.new("L", (px, px), 0)
    d = ImageDraw.Draw(im)
    k = px / 100.0
    w = lambda v: max(1, round(v * k))
    d.rectangle([w(16), w(8), w(84), w(16)], fill=255)                     # 上の梁
    for x in (18, 72):
        d.rectangle([w(x), w(16), w(x + 10), w(54)], fill=255)             # 門柱
    d.rectangle([w(34), w(22), w(66), w(40)], fill=255)                    # 扉板
    d.rectangle([w(47), w(16), w(53), w(22)], fill=255)
    for i in range(3):
        y0 = 62 + i * 13
        pts = [(w(6 + t * 0.88), w(y0 + 3.2 * math.sin(t / 100 * math.tau * 2.5))) for t in range(101)]
        d.line(pts, fill=255, width=w(6), joint="curve")
    p = PREVIEW / "stamps" / f"{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(p)
    return p


def head_stamp(name, top="H·A·W", bottom="9x19", px=512):
    """薬莢の底の刻印(円周に沿った文字)。直径 9.96mm を画像いっぱいに割り当てる"""
    from PIL import Image, ImageChops, ImageDraw, ImageFont
    im = Image.new("L", (px, px), 0)
    f = ImageFont.truetype(FONT_COND, round(px * 0.135))
    rad = 0.345 / 0.996 * px
    for txt, base, flip in ((top, 90, False), (bottom, 270, True)):
        n = len(txt)
        for i, ch in enumerate(txt):
            off = (i - (n - 1) / 2) * 21.0
            a = base - off if not flip else base + off
            t = Image.new("L", (px, px), 0)
            ImageDraw.Draw(t).text((px / 2, px / 2), ch, fill=255, font=f, anchor="mm")
            t = t.rotate(a - 90 if not flip else a + 90, resample=Image.BICUBIC)
            im = ImageChops.lighter(im, ImageChops.offset(t, round(rad * math.cos(math.radians(a))), round(-rad * math.sin(math.radians(a)))))
    p = PREVIEW / "stamps" / f"{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(p)
    return p


def put_text(g, name, lines, c, right, up, height, normal, **kw):
    """文字画像を高さ height(cm) で武器座標 c(cm) へ置いたマスク"""
    img, asp = text_image("p9_" + name, lines, **kw)
    return g.stamp(img, [v * 0.01 for v in c], right, up, (height * asp * 0.01, height * 0.01), normal)


def put_mark(g, c, right, up, size, normal):
    return g.stamp(gate_mark("p9_gate"), [v * 0.01 for v in c], right, up, (size * 0.01, size * 0.01), normal)


# ------------------------------------------------------------------ 材質 (ベイク元)
def xyz_cm(g):
    s = g.node("ShaderNodeSeparateXYZ")
    g.put(s.inputs[0], g.pos(100.0))
    return s.outputs


def sum_max(g, ms):
    m = ms[0]
    for q in ms[1:]:
        m = g.max(m, q)
    return m


def metal(name, col, rough, bare=(0.46, 0.45, 0.43), wear=0.40, scr=0.35, grain=0.10, direction=(1, 0, 0), dirt=0.6, rad=0.00042, seed=0.0, marks=None,
          mark_col=(0.40, 0.39, 0.37), mark_deep=2.6, rub=None, lines=0.0):
    """皮膜つきの鋼。col=(暗, 明), rough=(艶, つや消し)。角の地金露出 → 手擦れの艶 → 擦り傷 → 隅の汚れ の順に重ねる"""
    def build(g):
        n1 = g.noise(g.pos(70, (seed, 0, 0)), 1.0, 5.0, 0.6)
        n2 = g.noise(g.pos(1500, (0, seed, 0)), 1.0, 2.0, 0.5)
        e = g.wear(rad, wear, 300)
        sheen = g.ramp(g.edge(rad * 3.5, 4.0, 2), 0.05, 0.8)
        s = g.scratches(95, direction, 0.03, seed)
        s2 = g.scratches(140, tuple(1 if d == 0 else 0 for d in direction), 0.02, seed + 5)
        s = g.max(s, g.mul(s2, 0.22))
        cav = g.inv(g.ramp(g.ao(0.0016, 3), 0.25, 0.85))
        base = g.mix(col[0], col[1], g.ramp(n1, 0.3, 0.7))
        ro = g.add(g.lerp(rough[0], rough[1], g.ramp(n1, 0.3, 0.7)), g.mul(g.sub(n2, 0.5), 0.16))
        base = g.mix(base, tuple(c * 1.7 for c in col[1]), g.mul(sheen, 0.55))
        ro = g.sub(ro, g.mul(sheen, 0.09))
        if rub is not None:
            rb = g.mul(rub(g), g.ramp(g.noise(g.pos((130, 900, 900), (seed, 2, 0)), 1.0, 6.0, 0.70), 0.46, 0.70))
            base = g.mix(base, tuple(c * 2.0 for c in col[1]), g.mul(rb, 0.55))
            ro = g.sub(ro, g.mul(rb, 0.06))
        bare_f = g.max(e, g.mul(s, scr))
        base = g.mix(base, bare, bare_f)
        ro = g.lerp(ro, 0.27, bare_f)
        grime = g.mul(cav, g.ramp(g.noise(g.pos(420), 1.0, 4.0), 0.25, 0.65))
        base = g.mix(base, (0.030, 0.026, 0.021), g.mul(grime, dirt))
        ro = g.lerp(ro, 0.72, g.mul(grime, dirt))
        h = g.sub(g.mul(n2, grain), g.mul(s, 0.45))
        if lines:                                                            # 旋盤目
            ln = g.noise(g.pos((5200, 40, 40)), 1.0, 2.0, 0.5)
            h = g.add(h, g.mul(ln, lines))
            ro = g.add(ro, g.mul(g.sub(ln, 0.5), 0.14))
        mt = 1.0
        if marks is not None:
            st = marks(g)
            base = g.mix(base, mark_col, g.mul(st, 0.85))
            ro = g.lerp(ro, 0.52, st)
            h = g.sub(h, g.mul(st, mark_deep))
        return dict(base=base, rough=g.math("MULTIPLY", ro, 1.0, clamp=True), metal=mt, normal=g.bump(h, 0.00005, 0.9, g.round_edges(rad * 0.8)))
    return proc_mat("p9_" + name, build)


def hex_scales(g, X, Y, Z):
    """グリップを一周する六角鱗。断面の周長を実寸で測るので、角でも模様がのびない。
    返り値 (高さ 0..1, 模様の範囲 0..1, 縁取り溝 0..1)"""
    a = g.sub(g.mul(X, LEAN[2]), g.mul(Z, LEAN[0]))
    s = g.add(g.mul(X, LEAN[0]), g.mul(Z, LEAN[2]))
    aa, ay = g.math("ABSOLUTE", a), g.math("ABSOLUTE", Y)
    phi = g.math("ARCTAN2", g.max(g.sub(aa, 1.3), 0.0), g.max(g.sub(ay, 0.3), 1e-5))
    u = g.add(g.add(g.min(aa, 1.3), g.mul(phi, 1.2)), g.sub(0.3, g.min(ay, 0.3)))
    half = 1.3 + 1.2 * math.pi / 2 + 0.3
    p = 2 * half / 17                                                         # 前後の中心線で左右対称に閉じる
    q = p * math.sqrt(3)

    def cell(o):
        x = g.sub(g.math("FLOORED_MODULO", g.add(u, o * p), p), p / 2)
        y = g.sub(g.math("FLOORED_MODULO", g.add(s, 40 * q + o * q), q), q / 2)
        return x, y, g.add(g.mul(x, x), g.mul(y, y))
    x0, y0, d0 = cell(0.0)
    x1, y1, d1 = cell(0.5)
    f = g.math("LESS_THAN", d1, d0)
    x, y = g.math("ABSOLUTE", g.lerp(x0, x1, f)), g.lerp(y0, y1, f)
    d = g.max(x, g.add(g.mul(x, 0.5), g.mul(g.math("ABSOLUTE", y), math.sqrt(3) / 2)))
    e = g.sub(p / 2, d)                                                       # 鱗の縁からの距離 (cm)
    h = g.mul(g.ramp(e, 0.012, 0.062), g.ramp(y, -p * 0.58, p * 0.58, 0.50, 1.0, False))
    (bx0, bz0), (bx1, bz1) = BUTT
    k = (bz1 - bz0) / (bx1 - bx0)
    butt = g.sub(Z, g.add(bz0 - bx0 * k, g.mul(X, k)))
    m = g.min(g.sub(1.62, s), g.sub(butt, 0.42))
    pin = g.math("SQRT", g.add(g.pow(g.add(X, 3.80), 2), g.pow(g.add(Z, 4.12), 2)))
    m = g.min(m, g.sub(pin, 0.30))
    m = g.min(m, g.sub(2.75, aa))
    return h, g.ramp(m, 0.11, 0.15), g.mul(g.ramp(m, 0.0, 0.03), g.inv(g.ramp(m, 0.08, 0.11)))


def polymer(name, frame=True, col=((0.019, 0.020, 0.022), (0.030, 0.031, 0.034)), rough=(0.50, 0.62), marks=None, tint=None, hand=None):
    """ガラス繊維入り樹脂。梨地 + (グリップの六角鱗) + 手擦れの艶 + 隅のほこり"""
    def build(g):
        X, Y, Z = xyz_cm(g)
        n1 = g.noise(g.pos(55), 1.0, 5.0, 0.6)
        n2 = g.noise(g.pos(2600), 1.0, 2.0, 0.6)
        v = g.ramp(g.voronoi(g.pos(1700), 1.0), 0.15, 0.75)
        cav = g.inv(g.ramp(g.ao(0.002, 3), 0.30, 0.85))
        edge = g.ramp(g.edge(0.0009, 5.0, 3), 0.08, 0.8)
        base = g.mix(col[0], col[1], n1)
        ro = g.add(g.lerp(rough[0], rough[1], n1), g.mul(g.sub(n2, 0.5), 0.12))
        h = g.mul(v, 0.55)
        if frame:
            hx, zone, rim = hex_scales(g, X, Y, Z)
            seam = g.mul(g.inv(g.ramp(g.math("ABSOLUTE", Y), 0.012, 0.024)), g.inv(zone))          # 金型の合わせ目
            h = g.add(g.mul(h, g.lerp(1.0, 0.45, zone)), g.add(g.mul(g.mul(hx, zone), 9.0), g.mul(seam, 0.9)))
            h = g.sub(h, g.mul(rim, 6.0))
            top = g.mul(g.ramp(hx, 0.62, 0.95), zone)
            palm = g.ramp(g.noise(g.pos(38, (4, 1, 2)), 1.0, 3.0), 0.40, 0.62)
            base = g.mix(base, (0.046, 0.047, 0.050), g.mul(top, g.lerp(0.35, 0.85, palm)))
            ro = g.sub(ro, g.mul(g.mul(top, palm), 0.10))
            groove = g.max(g.mul(g.inv(g.ramp(hx, 0.05, 0.45)), zone), rim)
            dust = g.mul(groove, g.ramp(g.noise(g.pos(150, (1, 7, 3)), 1.0, 5.0), 0.42, 0.72))
            base = g.mix(base, (0.012, 0.012, 0.013), g.mul(groove, 0.6))
            base = g.mix(base, (0.085, 0.076, 0.062), g.mul(dust, 0.40))
            ro = g.lerp(ro, 0.74, g.mul(groove, 0.6))
        base = g.mix(base, tuple(c * 2.1 for c in col[1]), g.mul(edge, 0.55))
        ro = g.sub(ro, g.mul(edge, 0.10))
        grime = g.mul(cav, g.ramp(g.noise(g.pos(300), 1.0, 5.0), 0.35, 0.70))
        base = g.mix(base, (0.070, 0.062, 0.050), g.mul(grime, 0.40))
        ro = g.lerp(ro, 0.78, g.mul(grime, 0.7))
        s = g.scratches(110, (1, 0, 0), 0.02, 2.0)
        base = g.mix(base, (0.075, 0.075, 0.078), g.mul(s, 0.30))
        h = g.sub(h, g.mul(s, 0.5))
        if marks is not None:
            st = marks(g)
            h = g.add(h, g.mul(st, 3.2))                                       # 型彫りの浮き文字
            base = g.mix(base, (0.050, 0.051, 0.054), g.mul(st, 0.7))
            ro = g.sub(ro, g.mul(st, 0.06))
        return dict(base=base, rough=ro, metal=0.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0004)))
    return proc_mat("p9_" + name, build)


LEFT, RIGHT = ((-1, 0, 0), (0, 0, 1)), ((1, 0, 0), (0, 0, 1))                  # 左面 / 右面に読める向き (右方向, 上方向)


def materials():
    """形状が使う材質の一覧。色は 1 か所にまとめる"""
    M = {}

    def slide_marks(g):
        L, R = (0, 1, 0), (0, -1, 0)
        return sum_max(g, [
            put_mark(g, (9.45, 1.245, 6.20), *LEFT, 1.02, L),
            put_text(g, "name", "P9 KESTREL", (6.35, 1.245, 6.42), *LEFT, 0.52, L, pad=0.1),
            put_text(g, "maker", "HOHENWEHR ARSENAL   CAL. 9x19", (6.35, 1.245, 5.86), *LEFT, 0.26, L, pad=0.1),
            put_text(g, "cal", "9x19", (8.62, -1.245, 6.42), *RIGHT, 0.46, R, pad=0.1),
            put_text(g, "ser", SERIAL, (8.62, -1.245, 5.92), *RIGHT, 0.27, R, pad=0.1)])

    def holster(g):                                                           # ホルスター擦れ: 銃口寄りの側面と上の稜線
        X, Y, Z = xyz_cm(g)
        return g.max(g.ramp(X, 10.5, 15.2, 0.0, 0.70), g.mul(g.ramp(Z, 7.1, 7.7), 0.30))

    M["nitride"] = metal("nitride", ((0.052, 0.053, 0.057), (0.066, 0.068, 0.073)), (0.38, 0.45), wear=0.345, scr=0.28, marks=slide_marks, rub=holster)
    M["plate"] = metal("plate", ((0.060, 0.061, 0.064), (0.085, 0.086, 0.090)), (0.44, 0.56), wear=0.34, scr=0.25, seed=3.0, marks=lambda g: put_text(
        g, "serial", SERIAL, (1.58, -1.205, 3.79), *RIGHT, 0.23, (0, -1, 0), pad=0.1))
    M["black"] = metal("black", ((0.045, 0.045, 0.046), (0.065, 0.065, 0.066)), (0.40, 0.52), wear=0.36, seed=5.0)
    M["sight"] = metal("sight", ((0.040, 0.040, 0.041), (0.055, 0.055, 0.056)), (0.55, 0.66), wear=0.33, scr=0.2, seed=7.0)
    M["steel"] = metal("steel", ((0.11, 0.11, 0.112), (0.17, 0.168, 0.165)), (0.30, 0.42), wear=0.42, seed=9.0)
    M["phos"] = metal("phos", ((0.092, 0.093, 0.095), (0.128, 0.128, 0.128)), (0.56, 0.68), wear=0.40, scr=0.25, grain=0.30, seed=11.0)
    M["alloy"] = metal("alloy", ((0.055, 0.056, 0.060), (0.078, 0.079, 0.084)), (0.42, 0.52), bare=(0.60, 0.60, 0.61), wear=0.36, scr=0.2, direction=(0, 0, 1), seed=13.0)
    M["blade"] = metal("blade", ((0.40, 0.395, 0.385), (0.50, 0.49, 0.475)), (0.26, 0.38), bare=(0.60, 0.59, 0.57), wear=0.35, direction=(0, 0, 1), seed=15.0)
    M["spring"] = metal("spring", ((0.34, 0.335, 0.32), (0.46, 0.45, 0.43)), (0.28, 0.40), bare=(0.6, 0.59, 0.56), seed=17.0)

    def barrel(g):
        X, Y, Z = xyz_cm(g)
        n1 = g.noise(g.pos(90), 1.0, 5.0)
        ln = g.noise(g.pos((4200, 60, 60)), 1.0, 2.0, 0.5)
        n2 = g.noise(g.pos(1300), 1.0, 2.0)
        r = g.math("SQRT", g.add(g.pow(Y, 2), g.pow(g.sub(Z, BORE), 2)))
        s = g.scratches(100, (1, 0, 0), 0.03, 21.0)
        base = g.mix((0.55, 0.54, 0.52), (0.62, 0.61, 0.59), n1)
        ro = g.add(g.lerp(0.26, 0.36, n1), g.mul(g.sub(ln, 0.5), 0.16))
        track = g.mul(g.ramp(Z, 6.95, 7.10), g.ramp(g.noise(g.pos((30, 700, 30)), 1.0, 3.0), 0.45, 0.62))   # スライド内面と擦れる筋
        base = g.mix(base, (0.44, 0.43, 0.41), g.mul(track, 0.5))
        ro = g.lerp(ro, 0.20, g.mul(track, 0.6))
        heat = g.mul(g.ramp(X, 10.0, 15.0), g.ramp(g.noise(g.pos(120, (3, 3, 0)), 1.0, 3.0), 0.3, 0.7))
        base = g.mix(base, (0.52, 0.45, 0.33), g.mul(heat, 0.28))
        soot = g.max(g.ramp(X, 15.24, 15.36), g.mul(g.ramp(X, 4.35, 3.95), 0.55))
        soot = g.max(g.mul(soot, g.ramp(n1, 0.2, 0.6)), g.inv(g.ramp(r, 0.45, 0.53)))
        cav = g.inv(g.ramp(g.ao(0.0015, 3), 0.3, 0.85))
        soot = g.max(soot, g.mul(cav, 0.55))
        base = g.mix(base, (0.075, 0.068, 0.060), g.mul(soot, 0.82))
        ro = g.lerp(ro, 0.55, g.mul(soot, 0.8))
        R = (0, -1, 0)
        st = sum_max(g, [put_text(g, "bcal", "9x19", (5.36, -0.925, 6.42), *RIGHT, 0.34, R, pad=0.1), put_mark(g, (6.35, -0.925, 6.42), *RIGHT, 0.40, R),
                         put_mark(g, (4.45, 0, 7.655), (0, -1, 0), (1, 0, 0), 0.42, (0, 0, 1)),
                         put_text(g, "btop", SERIAL, (5.75, 0, 7.655), (1, 0, 0), (0, 1, 0), 0.25, (0, 0, 1), pad=0.1)])
        base = g.mix(base, (0.16, 0.15, 0.14), g.mul(st, 0.8))
        h = g.sub(g.add(g.mul(ln, 0.22), g.mul(n2, 0.05)), g.add(g.mul(s, 0.4), g.mul(st, 2.6)))
        return dict(base=base, rough=ro, metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0003)))
    M["stainless"] = proc_mat("p9_stainless", barrel)

    M["land"] = proc_mat("p9_land", lambda g: dict(base=(0.13, 0.12, 0.11), rough=0.40, metal=1.0, ao=0.5))

    def frame_marks(g):
        return sum_max(g, [put_text(g, "fmaker", "HOHENWEHR ARSENAL", (11.75, 1.30, 4.545), *LEFT, 0.22, (0, 1, 0), pad=0.1),
                           put_text(g, "fmat", "P9-F  >PA6-GF30<", (11.75, -1.30, 4.545), *RIGHT, 0.21, (0, -1, 0), pad=0.1)])
    M["polymer"] = polymer("polymer", marks=frame_marks)

    def base_marks(g):
        dn = (-0.047, 0, -1)
        return sum_max(g, [put_mark(g, (-2.45, 0, -5.30), (0, 1, 0), (1, 0, 0), 0.95, dn),
                           put_text(g, "mbase", "P9-17", (0.80, 0, -5.40), (0, 1, 0), (1, 0, 0), 0.42, dn, pad=0.1)])
    M["mbase"] = polymer("mbase", False, marks=base_marks)
    M["orange"] = polymer("orange", False, col=((0.66, 0.150, 0.016), (0.78, 0.195, 0.026)), rough=(0.40, 0.52))

    def mag_marks(g):
        ms, sl = [], round_slots()
        for i in range(3, 17):
            if i % 4 in (0, 3):
                sg = 1 if i % 2 == 0 else -1
                x, _, z = sl[i]
                ms.append(put_text(g, f"n{i + 1}", str(i + 1), (x + 0.02, sg * 1.03, z), *(LEFT if sg > 0 else RIGHT), 0.30, (0, sg, 0), pad=0.1))
        z = 2.05
        ms.append(put_text(g, "mcal", "9x19", (gx(z, MAG_DX) + 0.75, 1.03, z - 0.75), *LEFT, 0.30, (0, 1, 0), pad=0.1))
        return sum_max(g, ms)
    M["magsteel"] = metal("magsteel", ((0.058, 0.059, 0.064), (0.074, 0.075, 0.080)), (0.30, 0.40), wear=0.40, scr=0.42, direction=(0, 0, 1), seed=23.0, marks=mag_marks,
                          mark_col=(0.62, 0.61, 0.57), mark_deep=0.3,
                          rub=lambda g: g.ramp(g.math("ABSOLUTE", xyz_cm(g)[1]), 0.90, 1.03, 0.0, 0.7))

    def shell(col, lo, hi, tarn, marks=None, soot=None, seed=0.0):
        def build(g):
            n1 = g.noise(g.pos(260, (seed, 0, 0)), 1.0, 5.0)
            n2 = g.noise(g.pos((3600, 200, 200)), 1.0, 2.0)
            s = g.scratches(260, (1, 0, 0), 0.03, seed)
            cav = g.inv(g.ramp(g.ao(0.0008, 3), 0.3, 0.9))
            base = g.mix(tuple(c * 0.90 for c in col), tuple(min(1, c * 1.05) for c in col), n1)
            base = g.mix(base, tarn, g.mul(g.ramp(g.noise(g.pos(420, (seed + 2, 5, 0)), 1.0, 6.0, 0.65), 0.52, 0.74), 0.35))
            base = g.mix(base, tuple(c * 0.22 for c in tarn), g.mul(cav, 0.75))
            ro = g.add(g.lerp(lo, hi, n1), g.mul(g.sub(n2, 0.5), 0.10))
            ro = g.lerp(ro, 0.60, g.mul(cav, 0.6))
            h = g.sub(g.mul(n2, 0.06), g.mul(s, 0.35))
            if soot is not None:
                X, Y, Z = xyz_cm(g)
                k = g.mul(soot(g, X, Y, Z), g.ramp(g.noise(g.pos((160, 420, 420)), 1.0, 5.0), 0.25, 0.7))
                base = g.mix(base, (0.045, 0.036, 0.028), g.mul(k, 0.85))
                ro = g.lerp(ro, 0.68, k)
            if marks is not None:
                st = marks(g)
                h = g.sub(h, g.mul(st, 2.6))
                base = g.mix(base, tuple(c * 0.35 for c in tarn), g.mul(st, 0.75))
            return dict(base=base, rough=ro, metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.00012)))
        return build
    hs = lambda g: g.stamp(head_stamp("p9_head"), (-ROUND_L / 200, 0, 0), (0, -1, 0), (0, 0, 1), (0.00996, 0.00996), (-1, 0, 0))
    BR, TN = (0.78, 0.57, 0.28), (0.50, 0.31, 0.13)
    M["brass"] = proc_mat("a9_brass", shell(BR, 0.20, 0.32, TN, hs))
    M["brass_f"] = proc_mat("a9_brass_f", shell(BR, 0.24, 0.38, TN, hs, lambda g, X, Y, Z: g.max(
        g.ramp(X, -0.05, 0.42), g.inv(g.ramp(g.math("SQRT", g.add(g.pow(Y, 2), g.pow(Z, 2))), 0.445, 0.462))), 4.0))
    M["copper"] = proc_mat("a9_copper", shell((0.80, 0.46, 0.31), 0.20, 0.30, (0.45, 0.22, 0.13), seed=8.0))
    M["primer"] = proc_mat("a9_primer", shell((0.66, 0.63, 0.57), 0.22, 0.32, (0.42, 0.38, 0.30), seed=9.0))
    for k, c in (("red", (0.52, 0.035, 0.015)), ("lume_a", (1.0, 0.40, 0.04)), ("lume_g", (0.12, 0.95, 0.24))):
        M[k] = proc_mat("p9_" + k, lambda g, c=c: dict(base=g.mix(c, tuple(v * 0.8 for v in c), g.noise(g.pos(900), 1.0, 3.0)), rough=0.38, metal=0.0))
    return M


# ------------------------------------------------------------------ アトラス
def triangulate(ob):
    """ベイクと FBX の三角形割りを一致させる(法線は保つ)"""
    m = ob.modifiers.new("tri", "TRIANGULATE")
    m.keep_custom_normals = True
    m.quad_method = "BEAUTY"
    return apply_all(ob)


def seen_fraction(objs, rays=20):
    """組み上げた状態で、各面の中心から外へ抜ける光線の割合。内側の面を見分ける"""
    from mathutils.bvhtree import BVHTree
    vs, fs = [], []
    for o in objs:
        b = len(vs)
        vs += [v.co.copy() for v in o.data.vertices]
        fs += [[b + i for i in p.vertices] for p in o.data.polygons]
    tree = BVHTree.FromPolygons(vs, fs)
    rng = np.random.default_rng(3)
    d = rng.normal(size=(rays, 3))
    d = [Vector(v).normalized() for v in d]
    out = {}
    for o in objs:
        r = np.zeros(len(o.data.polygons))
        for p in o.data.polygons:
            c = p.center + p.normal * 2e-5
            r[p.index] = sum(tree.ray_cast(c, v if v.dot(p.normal) > 0 else -v)[0] is None for v in d) / rays
        out[o.name] = r
    return out


def atlas(objs, seen, low=0.45, floor=None, margin=0.0022, angle=60.0):
    """見える面ほど広く取るアトラス。島ごとに面積加重の見え方で縮尺を決める"""
    for o in objs:
        me = o.data
        while me.uv_layers:                                                    # 部品を合わせた時の古い UV を残さない
            me.uv_layers.remove(me.uv_layers[0])
        lay = me.uv_layers.new(name="UVMap")
        me.uv_layers.active = lay
    select_only(objs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(angle), island_margin=0.0, area_weight=0.0, correct_aspect=True, scale_to_bounds=False)
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.average_islands_scale()
    bpy.ops.object.mode_set(mode="OBJECT")
    for o in objs:
        me = o.data
        lay = me.uv_layers.active
        uv = np.empty(len(me.loops) * 2)
        lay.uv.foreach_get("vector", uv)
        uv = uv.reshape(-1, 2)
        par = list(range(len(me.polygons)))

        def find(i):
            while par[i] != i:
                par[i] = par[par[i]]
                i = par[i]
            return i
        edge = {}
        for p in me.polygons:
            li = list(p.loop_indices)
            for a, b in zip(li, li[1:] + li[:1]):
                ka = (me.loops[a].vertex_index, *np.round(uv[a], 6))
                kb = (me.loops[b].vertex_index, *np.round(uv[b], 6))
                k = (ka, kb) if ka < kb else (kb, ka)
                if k in edge:
                    par[find(p.index)] = find(edge[k])
                else:
                    edge[k] = p.index
        w, a = {}, {}
        for p in me.polygons:
            i = find(p.index)
            w[i] = w.get(i, 0) + p.area * float(sstep(0.02, 0.22, seen[o.name][p.index]))
            a[i] = a.get(i, 0) + p.area
        lo = (floor or {}).get(o.name, low)
        for p in me.polygons:
            i = find(p.index)
            k = lo + (1 - lo) * w[i] / max(a[i], 1e-12)
            if o.name == "Barrel" and math.hypot(p.center.y, p.center.z - BORE * 0.01) < 0.0052 and p.center.x < 0.152:
                k = 0.30                                                       # 銃腔の中は暗いので小さくてよい
            uv[list(p.loop_indices)] *= k
        lay.uv.foreach_set("vector", uv.ravel())
    select_only(objs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.pack_islands(rotate=True, margin=margin, shape_method="CONCAVE")
    bpy.ops.object.mode_set(mode="OBJECT")
    return objs


def bake_set(objs, tex, size, samples, out_dir, jpg=True):
    """部品どうしの影が焼き付かないよう離して並べ、焼いてから JPEG 4:4:4 にする"""
    from PIL import Image
    for i, o in enumerate(objs):
        o.location = (0, i * 1.0, 0)
    bpy.context.view_layer.update()
    fs = bake_atlas(objs, tex, size, samples, ao_dist=0.012, out_dir=out_dir)
    for o in objs:
        o.location = (0, 0, 0)
    bpy.context.view_layer.update()
    if jpg:
        for f in fs.values():
            Image.open(f).convert("RGB").save(f.with_suffix(".jpg"), quality=95, subsampling=0)
            f.unlink()


def dress(objs, tex, slot):
    """焼いたテクスチャの材質へ差し替える。蓄光点だけは MI_Lume を残し、頂点カラーに発光色を持たせる"""
    lume = None
    for o in objs:
        me = o.data
        names = [m.name if m else "" for m in me.materials]
        glow = {p.index: names[p.material_index] for p in me.polygons if "lume" in names[p.material_index]}
        use_baked([o], tex, slot)
        if glow:
            if lume is None:
                lume = tex_mat("MI_Lume", tex, vcol=False, emit=2.5)
            assign(o, lume, list(glow))
            lay = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
            for d in lay.data:
                d.color = (1, 1, 1, 1)
            for f, nm in glow.items():
                c = (1.0, 0.40, 0.04, 1) if nm.endswith("_a") else (0.12, 0.95, 0.24, 1)
                for v in me.polygons[f].vertices:
                    lay.data[v].color = c
            me.color_attributes.active_color = lay


# ------------------------------------------------------------------ 部品表・可動・JSON
#  名前: (親, 原点 cm, 種類, Blender 空間の軸, 最大, 補足)
PARTS = {
    "Frame": (None, (0, 0, 0), None, None, 0, {}),
    "Slide": (None, (0, 0, BORE), "translate", (-1, 0, 0), TRAVEL, {"lock": LOCK}),
    "Barrel": (None, BARREL_PIVOT, "rotate", (0, -1, 0), 3.0, {"driver": "Slide", "driver_range": [0.3, 0.9], "recoil": 0.3}),
    "RecoilRod": (None, (6.46, 0, ROD_Z), None, None, 0, {}),
    "Trigger": (None, (TRIG[0], 0, TRIG[1]), "rotate", (0, 1, 0), 18.0, {"break_at": 0.72}),
    "TriggerBlade": ("Trigger", (5.42, 0, 4.24), "rotate", (0, 1, 0), 6.0, {"driver": "Trigger", "driver_range": [0.0, 0.25]}),
    "SlideStop": (None, (TRIG[0], 0, TRIG[1]), "rotate", (0, 1, 0), 8.5, {}),
    "MagRelease": (None, (MAGREL[0], 0, MAGREL[1]), "translate", (0, -1, 0), 0.15, {}),
    "Takedown": (None, (TDOWN[0], 0, TDOWN[1]), "rotate", (0, -1, 0), 88.0, {}),
}
FOLLOW_O = (gx(5.2, MAG_DX), 0.0, 5.2)


def follower_offsets():
    """残弾数ごとの送り板の下がり量 (cm, 弾倉の軸に沿う)。山と一番下の実包が触れる位置を解く"""
    top = [(-0.60, 5.03), (-0.42, 5.08), (-0.10, 5.45), (0.20, 5.52), (0.44, 5.34)]
    ys = np.linspace(-0.6, 0.44, 105)
    zs = np.interp(ys, [p[0] for p in top], [p[1] for p in top])
    out = [0.0]
    for _, y, z in round_slots():
        k = np.abs(ys - y) < 0.49
        lo = z - np.sqrt(0.49 ** 2 - (ys[k] - y) ** 2)
        out.append(round(max(out[-1], float(np.max(zs[k] - lo))) / LEAN[2], 3))
    return out


def ue_dir(v):
    v = Vector(v).normalized()
    return [round(v.x, 5) + 0.0, round(-v.y, 5) + 0.0, round(v.z, 5) + 0.0]


def ue_axis(kind, v):
    v = Vector(v).normalized()
    q = (v.x, -v.y, v.z) if kind == "translate" else (-v.x, v.y, -v.z)
    return [round(c, 5) + 0.0 for c in q]


def cm(p, base=(0, 0, 0)):
    return [c + 0.0 for c in ue_loc([(a - b) * 0.01 for a, b in zip(p, base)])]


def weapon_json():
    parts = []
    for k, (par, o, kind, ax, mx, ex) in PARTS.items():
        base = PARTS[par][1] if par else (0, 0, 0)
        mo = {"type": kind, "axis": ue_axis(kind, ax), "min": 0, "max": mx, **ex} if kind else None
        parts.append({"name": k, "mesh": f"SM_P9_{k}", "parent": par, "attach": cm(o, base), "motion": mo})
    lean = (LEAN[0], 0, LEAN[2])
    off = follower_offsets()
    down = tuple(-c for c in lean)
    return {
        "id": "P9", "display_ja": "P9 ケストレル", "display_en": "P9 KESTREL", "action": "striker", "caliber": "9x19", "parts": parts,
        "points": {
            "muzzle": cm((MUZZLE, 0, BORE)), "muzzle_dir": [1.0, 0.0, 0.0], "eject": cm((5.35, -1.15, 6.75)), "eject_dir": ue_dir((-0.18, -0.80, 0.57)),
            "sight_rear": cm((-2.44, 0, SIGHT_Z)), "sight_front": cm((13.92, 0, SIGHT_Z)), "support": cm((3.4, 0, -0.4)),
            "rack": cm((-1.0, 0, 6.4)), "magwell": cm((gx(-4.8, MAG_DX), 0, -4.8)), "magwell_dir": ue_dir(lean),
            "chamber": cm((BFACE + ROUND_L / 2, 0, BORE)), "trigger": cm((5.6, 0, 3.6)), "grip": [0.0, 0.0, 0.0], "rail": cm((11.6, 0, 3.7))},
        "mag": {"mesh": "SM_P9_Mag", "capacity": 17, "seat": cm(MAG_O), "rounds": [cm(p, MAG_O) for p in round_slots()], "round_mesh": "SM_Round_9mm",
                "follower": {"mesh": "SM_P9_Follower", "attach": cm(FOLLOW_O, MAG_O), "axis": ue_axis("translate", down), "min": 0, "max": off[-1], "offset_by_count": off},
                "top": cm((gx(5.5, MAG_DX), 0, 5.5), MAG_O), "bottom": cm((gx(-5.2, 0.1), 0, -5.2), MAG_O), "travel_in": 10.5},
        "round": {"mesh": "SM_Round_9mm", "case_mesh": "SM_Case_9mm"},
        "materials": {"MI_P9": "T_P9", "MI_P9Mag": "T_P9Mag", "MI_Ammo9": "T_Ammo9", "MI_Lume": "T_P9_BC の色 = 頂点カラー Col.rgb を発光色に使う"},
    }


def grid_pts(ps, base):
    return [tuple((a - b) * 0.01 for a, b in zip(p, base)) for p in ps]


def hulls(name):
    """手に取る・床に落ちる物だけに簡単な衝突形状を付ける"""
    o = PARTS[name][1] if name in PARTS else MAG_O if name == "Mag" else (0, 0, 0)
    pair = lambda x0, x1, y, z0, z1: [(x, s * y, z) for x in (x0, x1) for s in (1, -1) for z in (z0, z1)]
    if name == "Frame":
        g = [(gx(z, e), s * 1.4, z) for z in (-4.8, 3.6) for e in (-2.5, 2.5) for s in (1, -1)]
        return [ucx_hull("a", grid_pts(g, o)), ucx_hull("b", grid_pts(pair(3.0, 9.2, 0.7, 1.55, 4.7), o), 1), ucx_hull("c", grid_pts(pair(-3.7, 14.1, 1.25, 3.5, 4.7), o), 2)]
    if name == "Slide":
        return [ucx_hull("a", grid_pts(pair(SL_X0, SL_X1, 1.28, SL_Z0, SL_Z1), o))]
    if name == "Mag":
        return [ucx_hull("a", grid_pts([(gx(z, MAG_DX) + e, s * 1.03, z) for z in (-4.9, 5.6) for e in (-1.8, 1.8) for s in (1, -1)], o)),
                ucx_hull("b", grid_pts([(gx(z, 0) + e, s * 1.45, z) for z in (-5.4, -4.85) for e in (-2.6, 2.6) for s in (1, -1)], o), 1)]
    if name in ("Round", "Case"):
        x1 = 0.95 if name == "Round" else 0.43
        return [ucx_hull("a", grid_pts([(x, *p) for x in (-ROUND_L / 2, x1) for p in circle(0.49, 8)], o))]
    return []


def export_all(sets):
    """原点をピボットへ移し、FBX と JSON を書く"""
    rep = []
    for o in [q for s in sets.values() for q in s]:
        k = o.name
        p = PARTS[k][1] if k in PARTS else {"Mag": MAG_O, "Follower": FOLLOW_O}.get(k, (0, 0, 0))
        set_pivot(o, [c * 0.01 for c in p])
        n = {"Round": "SM_Round_9mm", "Case": "SM_Case_9mm"}.get(k, f"SM_P9_{k}")
        col = hulls(k)
        i = export_fbx(o, n, collisions=col)
        for c in col:
            bpy.data.objects.remove(c)
        chk = [r for r in reimport_check(n) if not r["name"].startswith("UCX")][0]
        rep.append(f"{n:20s} tris {i['tris']:5d} nonmanifold/degenerate {check_solid(o)} size {i['size_cm']} reimport {[round(v * 100, 2) for v in chk['size_m']]} slots {chk['slots']}")
    write_json("weapons/P9.json", weapon_json())
    print("\n".join(rep), flush=True)


def from_json(pose=None, rounds=17, chamber=True):
    """JSON だけを頼りに組み立てる(= エンジン側と同じ手順)。pose={部品名: 0..1}。返り値は表示物の一覧"""
    J = json.loads((DATA / "weapons" / "P9.json").read_text(encoding="utf-8"))
    pose = pose or {}
    bl = lambda p: Vector((p[0], -p[1], p[2])) * 0.01
    W, out = {}, []

    def show(src, m, nm):
        o = bpy.data.objects.new("view_" + nm, bpy.data.objects[src].data)
        link(o).matrix_world = m
        out.append(o)
    for p in J["parts"]:
        m = Matrix.Translation(bl(p["attach"]))
        mo = p["motion"]
        if mo and p["name"] in pose:
            v = pose[p["name"]] * mo["max"]
            a = mo["axis"]
            if mo["type"] == "translate":
                m = Matrix.Translation(bl(a) * v) @ m
            else:
                m = Matrix.Translation(Vector((-mo.get("recoil", 0) * 0.01 * pose[p["name"]], 0, 0))) @ m @ Matrix.Rotation(math.radians(v), 4, Vector((-a[0], a[1], -a[2])))
        W[p["name"]] = m = (W[p["parent"]] if p["parent"] else Matrix.Identity(4)) @ m
        show(p["name"], m, p["name"])
    g = J["mag"]
    if rounds is not None:
        d = Matrix.Translation(-bl(J["points"]["magwell_dir"]) * pose.get("MagOut", 0.0)) @ Matrix.Translation(bl(g["seat"]))
        show("Mag", d, "Mag")
        f = g["follower"]
        show("Follower", d @ Matrix.Translation(bl(f["attach"]) + bl(f["axis"]) * f["offset_by_count"][rounds]), "Follower")
        for i, r in enumerate(g["rounds"][:rounds]):
            show("Round", d @ Matrix.Translation(bl(r)), f"R{i}")
    if chamber:
        show("Round", Matrix.Translation(bl(J["points"]["chamber"])), "Rc")
    bpy.context.view_layer.update()
    return out


def shoot(objs, name, views=(), close=None, res=(900, 560), samples=24, only=None):
    for o in bpy.data.objects:
        if o.type == "MESH":
            o.hide_render = o not in objs
    r = studio(only or objs, name, views, res=res, samples=samples, close=close, lens=70)
    return r


def clear_views():
    for o in [o for o in bpy.data.objects if o.name.startswith("view_")]:
        bpy.data.objects.remove(o)


def sheets(which="ABCD", samples=24):
    """確認シート。すべて焼き上がりの材質 + JSON から組んだ姿勢で撮る"""
    c = lambda *p: tuple(v * 0.01 for v in p)
    out = []
    if "A" in which:
        g = from_json(rounds=17)
        r = shoot(g, "A", ("side", "side2", "hero", "hero2"), samples=samples)
        out.append(contact(r, "sheet_A_overall.png"))
        clear_views()
    if "B" in which:
        g = from_json(rounds=17)
        r = shoot(g, "B", (), {"grip": (c(-1.2, -1.2, -1.2), (-0.5, -1, 0.15), 0.42), "port": (c(5.4, -1.0, 6.3), (0.35, -1, 0.55), 0.34),
                               "marks": (c(6.2, 1.2, 5.9), (0.1, 1, 0.12), 0.52), "sights": (c(-1.6, 0, 7.4), (-1, -0.35, 0.40), 0.27),
                               "trig": (c(5.4, 0, 3.4), (0.55, 1, 0.12), 0.38), "muz": (c(14.2, 0, 5.8), (1, -0.55, 0.12), 0.30)}, samples=samples)
        out.append(contact(r, "sheet_B_close.png"))
        clear_views()
    if "C" in which:
        g = from_json({"Slide": 1.0, "Barrel": 1.0, "Trigger": 1.0, "TriggerBlade": 1.0, "MagRelease": 1.0, "Takedown": 1.0, "MagOut": 5.0}, rounds=16, chamber=False)
        r = shoot(g, "C1", ("side", "side2"), samples=samples)
        clear_views()
        g = from_json({"Slide": LOCK / TRAVEL, "Barrel": 1.0, "SlideStop": 1.0}, rounds=0, chamber=False)
        r += shoot(g, "C2", ("hero2",), {"open": (c(3.6, -0.6, 6.6), (0.10, -0.75, 1), 0.36)}, samples=samples)
        out.append(contact(r, "sheet_C_poses.png"))
        clear_views()
    if "D" in which:
        g = from_json(rounds=17, chamber=False)
        m = [o for o in g if any(o.name.startswith(f"view_{k}") for k in ("Mag.", "Follower", "R")) or o.name == "view_Mag"]
        m = [o for o in m if not o.name.startswith("view_Recoil") and not o.name.startswith("view_MagRel")]
        r = shoot(m, "D1", ("hero", "hero3"), {"lips": (c(1.9, 0, 5.2), (0.6, -0.8, 0.8), 0.40)}, samples=samples)
        clear_views()
        rd, cs = (bpy.data.objects.new("view_" + k, bpy.data.objects[k].data) for k in ("Round", "Case"))
        for o, p, a in ((rd, (0, 0, 0), 20), (cs, (-0.004, 0.016, 0), -150)):
            link(o).matrix_world = Matrix.Translation(p) @ Matrix.Rotation(math.radians(a), 4, "Z")
        bpy.context.view_layer.update()
        r += shoot([rd, cs], "D2", (), {"ammo": (c(-0.1, 0.7, 0), (-0.55, -1, 0.55), 0.92)}, samples=samples)
        out.append(contact(r, "sheet_D_mag_ammo.png"))
        clear_views()
    return out


# ------------------------------------------------------------------ 本体
def build_all():
    M = materials()
    t, b = build_trigger(M)
    body = [build_frame(M), build_slide(M), build_barrel(M), build_rod(M), t, b, build_slidestop(M), build_magrel(M), build_takedown(M)]
    mag = [build_mag(M), build_follower(M)]
    ammo = [build_round(M), build_round({**M, "brass": M["brass_f"]}, True)]
    sets = {"body": body, "mag": mag, "ammo": ammo}
    for o in body + mag + ammo:
        smooth(o, 33)
        triangulate(to_m(o))
    n = {k: sum(tris(o) for o in v) for k, v in sets.items()}
    print("三角形:", n, {o.name: tris(o) for v in sets.values() for o in v}, "非多様体/縮退:", {o.name: check_solid(o) for v in sets.values() for o in v}, flush=True)
    return sets


CFG = {"body": ("P9", "MI_P9", 4096), "mag": ("P9Mag", "MI_P9Mag", 2048), "ammo": ("Ammo9", "MI_Ammo9", 1024)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--only", choices=list(CFG))
    ap.add_argument("--no-bake", action="store_true")
    ap.add_argument("--no-shots", action="store_true")
    ap.add_argument("--sheets", default="ABCD")
    ap.add_argument("--samples", type=int, default=8)
    a = ap.parse_args()
    t0 = time.time()
    log = lambda s: print(f"[{time.time() - t0:6.1f}s] {s}", flush=True)
    reset(1)
    sets = build_all()
    log("形状")
    out = TEX
    if a.preview:
        import twlib.mats as tm
        out = tm.TEX = PREVIEW / "tex"
        out.mkdir(parents=True, exist_ok=True)
    whole = seen_fraction(sets["body"] + [sets["mag"][0]])
    solo = seen_fraction(sets["mag"])
    for k, objs in sets.items():
        tex, slot, size = CFG[k]
        size = size // 2 if a.preview else size
        seen = whole if k == "body" else solo if k == "mag" else {o.name: np.ones(len(o.data.polygons)) for o in objs}
        atlas(objs, seen, floor={"Barrel": 0.80, "RecoilRod": 0.55, "Follower": 0.55})
        log(f"{tex}: {texel_density(objs, size):.1f} px/cm (平均)")
        if not a.no_bake and a.only in (None, k):
            bake_set(objs, tex, size, 3 if a.preview else a.samples, out)
            log(f"{tex}: ベイク完了 {size}")
        dress(objs, tex, slot)
    if a.preview:
        for s in sets.values():
            for o in s:
                p = PARTS[o.name][1] if o.name in PARTS else {"Mag": MAG_O, "Follower": FOLLOW_O}.get(o.name, (0, 0, 0))
                set_pivot(o, [c * 0.01 for c in p])
        write_json("weapons/P9.json", weapon_json())
    else:
        export_all(sets)
        log("FBX / JSON")
    if not a.no_shots:
        for p in sheets(a.sheets, 14 if a.preview else 32):
            log(str(p))


if __name__ == "__main__":
    main()
