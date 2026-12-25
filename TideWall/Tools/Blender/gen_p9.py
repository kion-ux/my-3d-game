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


def path_re(ctrl, step=0.6, arc=22.5):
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
        L.append(loft(rings, "land", st))
    return join([tube_, *L], "Barrel")


def build_rod(M):
    """復座ばね組: 後ろの受け皿・案内棒・圧縮長のばね・前カラー。前端はスライドの穴から見える"""
    z = ROD_Z
    rod = lathe([(6.46, 0.0), (6.46, 0.40), (6.50, 0.44), (6.62, 0.44), (6.66, 0.40), (6.66, 0.235), (15.10, 0.235), (15.17, 0.20),
                 (15.17, 0.12), (15.06, 0.11), (15.06, 0.0)], 20, "X", (0, 0, z), "RecoilRod", M["black"])
    col = lathe([(10.42, 0.24), (10.42, 0.42), (10.60, 0.42), (10.64, 0.38), (10.64, 0.24)], 20, "X", (0, 0, z), "col", M["black"], closed=True)
    pts = []
    n, coils = 14, 11
    for i in range(coils * n + 1):
        t = i / (coils * n)
        a = math.tau * coils * t
        pts.append((6.70 + t * 3.68, 0.345 * math.cos(a), z + 0.345 * math.sin(a)))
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
    parts.append(XZ(rounded([(-0.9, 4.2), (0.22, 4.2), (0.22, 5.3), (0.28, 6.08), (0.05, 6.10), (-0.9, 5.0)], [0, 0, 0, 0.03, 0.05, 0.1], 2), 0.385, 0.515,
                    name="ejector", mat=M["steel"]))
    return join(parts, "Frame")


# ------------------------------------------------------------------ 弾倉
def round_slots(n=17):
    """千鳥に積んだ実包の中心 (武器座標)。0 が一番上"""
    out = [(ROUND_X, 0.0, ROUND_Z)]
    y, z = 0.40, ROUND_Z - 0.90
    for i in range(1, n):
        out.append((ROUND_X + KX * (z - ROUND_Z), y, z))
        y2 = -0.43 if y > 0 else 0.43
        z -= math.sqrt(max(0.04, 0.988 ** 2 - (y2 - y) ** 2))
        y = y2
    return out


def build_mag(M):
    """鋼板の 17 連弾倉。中空で、上端はリップ、側面に残弾確認孔、底に樹脂の底板"""
    st = M["magsteel"]
    lv = [(-4.98, 1.03, 1.814, 1.814), (3.30, 1.03, 1.814, 1.814), (4.35, 0.93, 1.80, 1.80), (5.10, 0.745, 1.78, 1.76), (5.50, 0.665, 1.76, 1.74),
          (5.70, 0.62, 1.75, 1.73), (5.80, 0.52, 1.74, 1.72)]
    t = 0.085
    rf = [0.72, 0.72, 0.66, 0.52, 0.46, 0.42, 0.34]
    out = loft([mag_slice(z, 0, y, f, r, q, min(0.34, y * 0.5)) for (z, y, f, r), q in zip(lv, rf)], "Mag", st)
    inn = [(-4.90, 1.03, 1.814, 1.814), *lv[1:-2], (5.62, 0.63, 1.75, 1.73), (5.715, 0.54, 1.74, 1.72)]
    inn = loft([mag_slice(z, -t, y, f, r, q, min(0.34, y * 0.5)) for (z, y, f, r), q in zip(inn, rf)], "inn")
    cut(out, inn)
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
    cut(out, *cuts)
    assign(out, st)
    # 底板: 銃把の底と面をそろえ、前だけ小指が掛かるよう張り出す
    def fp(z, g, lip):
        c = gx(z, 0.0)
        p = rounded([(c - 2.50 - g, -1.36 - g), (c + 2.42 + lip + g, -1.30 - g), (c + 2.42 + lip + g, 1.30 + g), (c - 2.50 - g, 1.36 + g)],
                    [0.95, 0.95, 0.95, 0.95], 4)
        return [(x, y, butt_z(x) + z + 4.8) for x, y in p]
    base = loft([fp(-4.83, 0.10, 0.02), fp(-4.90, 0.16, 0.05), fp(-5.05, 0.17, 0.20), fp(-5.24, 0.17, 0.24), fp(-5.35, 0.06, 0.14)], "base", M["polymer"])
    cut(base, lathe([(-6.0, 0.16), (-5.0, 0.16)], 16, "Z", (gx(-5.2, 0.55), 0, 0)),
        *[loft([[(gx(-5, -0.6) + a * 0.9, sg * 1.78 + c * 0.32, z) for a, c in circle(1.0, 14)] for z in (-6, -4.93)], "scal") for sg in (1, -1)])
    assign(base, M["polymer"])
    det = lathe([(-5.24, 0.0), (-5.24, 0.10), (-5.20, 0.145), (-5.0, 0.145), (-5.0, 0.0)], 14, "Z", (gx(-5.2, 0.55), 0, 0), "det", M["steel"])
    return join([out, base, det], "Mag")


def build_follower(M):
    """橙色の送り板と、圧縮したばねの上 3 巻き。原点位置は空のとき(最上段)の姿勢"""
    def ring(z, y, f, r, q):
        return mag_slice(z, -0.115, y, f, r, q, min(0.3, y * 0.5), seg=2)
    b = loft([ring(3.55, 1.03, 1.80, 1.80, 0.6), ring(4.30, 0.94, 1.80, 1.80, 0.6), ring(4.90, 0.80, 1.72, 1.76, 0.5), ring(5.14, 0.73, 1.60, 1.74, 0.45)], "Follower", M["orange"])
    # 上面: 片側だけ高い山(千鳥の一番下の弾を寄せる形)
    top = YZ(rounded([(-0.60, 4.8), (0.44, 4.8), (0.44, 5.42), (0.20, 5.60), (-0.10, 5.52), (-0.42, 5.10), (-0.60, 5.05)], [0, 0, 0.12, 0.12, 0.25, 0.15, 0.05], 2), 0.62, 3.05, name="ft")
    cut(top, XZ([(2.6, 6), (3.1, 5.0), (3.4, 5.0), (3.4, 6)], -2, 2))
    union(b, top)
    cut(b, bx(gx(4, MAG_DX) - 1.05, gx(4, MAG_DX) + 1.2, -0.62, 0.62, 3.2, 4.35))
    assign(b, M["orange"])
    pts = []
    sq = rounded([(-1.35, -0.72), (1.35, -0.72), (1.35, 0.72), (-1.35, 0.72)], 0.45, 1)
    n = len(sq)
    for i in range(n * 3 + 1):
        z = 4.20 - i / (n * 3) * 1.9
        x, y = sq[i % n]
        pts.append((gx(z, MAG_DX) + x, y, z))
    sp = sweep(pts, circle(0.055, 4), "mspring", M["spring"])
    return join([b, sp], "Follower")


# ------------------------------------------------------------------ 9mm 実包
def build_round(M, fired=False):
    """9x19mm: 原点は実包の中心、+X が弾頭側。fired=True は撃ち終えた空薬莢"""
    seg = 24
    L = 2.969
    c = [(0.012, 0.0), (0.012, 0.0)]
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
