"""C57 BREAKER (C57 ブレイカー) — 5.56x45 mm ガス圧作動カービン・30連弾倉・実包

  python gen_c57.py                全工程 (形状 → UV → ベイク → FBX / JSON → 検品シート)
  python gen_c57.py --preview      低解像度で一巡。書き出しなし
  python gen_c57.py --only NAME    body / mag / ammo だけ焼く
  python gen_c57.py --no-bake      焼いてあるテクスチャを使い、書き出しとシートだけやり直す

形状は cm・武器座標 (原点 O = 中指が巻く握把中心 / +X 銃口 / +Z 上 / +Y 左) で組み、UV の前に m へ縮める。
可動部は 1 部品 1 オブジェクト。静止位置で組んでから set_pivot で軸へ原点を移す。
"""
import argparse
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: E402,F401,F403
import bmesh  # noqa: E402
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402
from twlib.geo import _axis_matrix  # noqa: E402
import gen_p9 as P9  # noqa: E402  姉妹機の道具 (社印・アトラス・ベイク) を共用する

T0 = time.time()
pi, sin, cos = math.pi, math.sin, math.cos


def log(*a):
    print(f"[{time.time() - T0:6.1f}s]", *a, flush=True)


# ================================================================ 基準寸法 (cm)
BZ = 9.7                    # 銃身軸の高さ
RT = BZ + 3.0               # レール上面
PART = BZ - 1.6             # 上下機関部の分割線
HZ = BZ - 0.25              # ハンドガード八角断面の中心
XU0, XU1 = -1.6, 17.4       # 上部機関部
XH0, XH1 = 17.5, 47.5       # ハンドガード 30 cm
XBF = 16.6                  # 閉鎖時の包底面
XBR = XBF + 37.0            # 銃身先端 (銃身長 37 cm)
XMZ = 57.4                  # 制退器先端 = 銃口
XBT = XMZ - 84.0            # 床尾 (全長 84 cm)
WX, WHX, WHY = 12.74, 3.16, 1.18        # 弾倉口の中心 X・半長・半幅
SLOT_P, SLOT_W, SLOT_D = 1.0, 0.523, 0.30
SLOT0, NSLOT = -0.55, 48                # レール溝の先頭 X と本数
GA = Vector((0.309, 0, 0.951)).normalized()     # 握把軸 (上向き)
GF = Vector((0.951, 0, -0.309)).normalized()    # 握把の前方向
CARRIER_TRAVEL, CH_TRAVEL = 9.2, 8.0


# ================================================================ 形状の補助
def ccw(p):
    a = sum(p[i - 1][0] * p[i][1] - p[i][0] * p[i - 1][1] for i in range(len(p)))
    return list(p) if a > 0 else list(reversed(p))


def offs(p, d):
    """閉じた輪郭 (反時計回り) を外側へ d 広げる。負で縮める"""
    n, out = len(p), []
    for i in range(n):
        a, b, c = Vector(p[i - 1][:2]), Vector(p[i][:2]), Vector(p[(i + 1) % n][:2])
        e, f = (b - a).normalized(), (c - b).normalized()
        n1, n2 = Vector((e.y, -e.x)), Vector((f.y, -f.x))
        m = (n1 + n2) / max(1 + n1.dot(n2), 0.35)
        out.append((b.x + m.x * d, b.y + m.y * d))
    return out


def vol(ob):
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    v = bm.calc_volume(signed=True)
    bm.free()
    return v


def outward(ob):
    """閉じた形の法線を外向きにそろえる (recalc_face_normals は凹形で裏返ることがある)"""
    if vol(ob) < 0:
        ob.data.flip_normals()
    return ob


def loft(rings, name="loft", caps=(True, True), closed=False):
    """同じ点数の断面列を張る"""
    bm = bmesh.new()
    R = [[bm.verts.new(p) for p in r] for r in rings]
    n = len(R[0])
    for a, b in zip(R, R[1:] + ([R[0]] if closed else [])):
        for i in range(n):
            j = (i + 1) % n
            bm.faces.new((a[i], a[j], b[j], b[i]))
    if not closed:
        if caps[0]:
            bm.faces.new(list(reversed(R[0])))
        if caps[1]:
            bm.faces.new(R[-1])
    ob = from_bmesh(name, bm)
    return outward(ob) if closed or all(caps) else ob


PUT = {"XZ": lambda u, v, d: (u, d, v), "XY": lambda u, v, d: (u, v, d), "YZ": lambda u, v, d: (d, u, v)}


def rings_prism(outline, levels, plane="XZ", name="prism"):
    """levels = [(奥行き, 輪郭の膨らみ), ...]。plane には写像関数も渡せる"""
    f = PUT[plane] if isinstance(plane, str) else plane
    base = ccw(outline)
    return loft([[f(u, v, d) for u, v in (offs(base, o) if o else base)] for d, o in levels], name)


def prism(outline, a, b, plane="XZ", c=0.0, ca=None, cb=None, seg=1, name="prism"):
    """a→b へ押し出し、両端の縁を半径 c で丸める (seg=1 は 45 度面取り)"""
    ca, cb = c if ca is None else ca, c if cb is None else cb
    s = 1 if b > a else -1
    lv = []
    for e, r, sg in ((a, ca, s), (b, cb, -s)):
        q = [(e, 0.0)] if r <= 0 else [(e + sg * r * (1 - cos(k / seg * pi / 2)), -r * (1 - sin(k / seg * pi / 2)))
                                       for k in range(seg + 1)]
        lv += q if e == a else q[::-1]
    return rings_prism(outline, lv, plane, name)


def pocket(outline, deep, surf, plane="XZ", c=0.04, over=0.1):
    """開口の縁に面取りがつく切削用の形。deep=底, surf=表面の位置"""
    s = 1 if surf > deep else -1
    return rings_prism(outline, [(deep, 0), (surf - s * c, 0), (surf + s * over, c + over)], plane, "cut")


def thru(outline, a, b, plane="XZ", c=0.04, over=0.1):
    """両面に面取りがつく貫通穴"""
    s = 1 if b > a else -1
    return rings_prism(outline, [(a - s * over, c + over), (a + s * c, 0), (b - s * c, 0), (b + s * over, c + over)],
                       plane, "cut")


def rect(cx, cy, w, h, r=0.0, seg=3):
    p = [(cx - w / 2, cy - h / 2), (cx + w / 2, cy - h / 2), (cx + w / 2, cy + h / 2), (cx - w / 2, cy + h / 2)]
    return rounded(p, r, seg) if r > 0 else p


def disc(cx, cy, r, seg=20, ph=0.0):
    return [(cx + r * cos(TAU * i / seg + ph), cy + r * sin(TAU * i / seg + ph)) for i in range(seg)]


def octo(h, cy=0.0, cz=0.0):
    t = h * math.tan(pi / 8)
    return [(cy + a, cz + b) for a, b in
            ((h, -t), (h, t), (t, h), (-t, h), (-h, t), (-h, -t), (-t, -h), (t, -h))]


def curve(pts, r, seg=4):
    """開いた折れ線の角を丸める"""
    rr = r if isinstance(r, (list, tuple)) else [0] + [r] * (len(pts) - 2) + [0]
    return rounded(pts, rr, seg)


def strip(pts, w):
    """折れ線に幅をつけた帯の輪郭。w は数値または点ごとの幅"""
    n = len(pts)
    ww = w if isinstance(w, (list, tuple)) else [w] * n
    a, b = [], []
    for i, p in enumerate(pts):
        q, s = Vector(pts[max(i - 1, 0)][:2]), Vector(pts[min(i + 1, n - 1)][:2])
        t = (s - q).normalized()
        m = Vector((-t.y, t.x)) * ww[i] / 2
        a.append((p[0] + m.x, p[1] + m.y))
        b.append((p[0] - m.x, p[1] - m.y))
    return a + b[::-1]


def wave_slot(L, w, A, n=8, ends=4):
    """中心線が正弦波 1 周期の長穴 (u=長手, v=横)。C57 の意匠の基本形"""
    hf = (L - w) / 2
    f = lambda x: A * sin(pi * x / hf)
    g = lambda x: A * pi / hf * cos(pi * x / hf)
    xs = [-hf + 2 * hf * i / n for i in range(n + 1)]
    nm = [Vector((-g(x), 1)).normalized() for x in xs]
    lo = [(x - m.x * w / 2, f(x) - m.y * w / 2) for x, m in zip(xs, nm)]
    hi = [(x + m.x * w / 2, f(x) + m.y * w / 2) for x, m in zip(xs, nm)]

    def capn(x, m, s):
        a0 = math.atan2(-m.y * s, -m.x * s)
        return [(x + w / 2 * cos(a0 + pi * k / ends), f(x) + w / 2 * sin(a0 + pi * k / ends)) for k in range(1, ends)]

    return lo + capn(xs[-1], nm[-1], 1) + hi[::-1] + capn(xs[0], nm[0], -1)


def J(objs, name=None):
    objs = [o for o in objs if o is not None]
    return join(objs, name)


def boolx(t, c, op):
    """体積で結果を検査するブーリアン。EXACT は黙って空を返すことがあるので MANIFOLD を主に使う"""
    v0, v1 = vol(t), vol(c)
    lo, hi = {"UNION": (max(v0, v1), v0 + v1), "DIFFERENCE": (v0 - v1, v0), "INTERSECT": (0, min(v0, v1))}[op]
    e = 1e-3 * max(abs(v0), abs(v1), 1e-6)
    tried = []
    for solver in ("MANIFOLD", "EXACT"):
        q = dup(t)
        boolean(q, c, op, solver, keep=True)
        v, nm = vol(q), check_solid(q)[0]
        good = tris(q) > 0 and lo - e <= v <= hi + e
        tried.append((not good, nm, q))
        if good and nm == 0:
            break
    bad, nm, q = min(tried, key=lambda r: r[:2])
    if bad:
        raise RuntimeError(f"boolean {op} failed: {t.name} / {c.name}  V {v0:.3f},{v1:.3f} -> {vol(q):.3f}")
    old, t.data = t.data, q.data
    for _, _, o in tried:
        bpy.data.objects.remove(o)
    bpy.data.objects.remove(c)
    bpy.data.meshes.remove(old)
    return t


def sub(target, *cutters):
    """互いに重ならない切削体をまとめて 1 回で引く"""
    return boolx(target, J(list(cutters)) if len(cutters) > 1 else cutters[0], "DIFFERENCE")


def add(target, *others):
    for o in others:
        boolx(target, o, "UNION")
    return target


def common(target, other):
    return boolx(target, other, "INTERSECT")


def sm(ob, angle=50):
    return smooth(ob, angle)


def bx(x0, x1, y0, y1, z0, z1, c=0.0, seg=1, name="bx"):
    """最小・最大で指定する箱"""
    return box((x1 - x0, y1 - y0, z1 - z0), ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), name, bevel=c, seg=seg)


def both(ob):
    """左右対称の複製を加えて返す"""
    return [ob, mirror_y(ob)]


# ================================================================ 部品登録
PIECES = {}     # 部品名 → [(オブジェクト, 材質キー, UV 倍率)]


def put(part, ob, mat, uvw=1.0, ang=None):
    if ang:
        sm(ob, ang)
    PIECES.setdefault(part, []).append((ob, mat, uvw))
    ob["mk"] = mat
    return ob


# ================================================================ 締結部品
def place(ob, p, axis):
    """ローカル +Z を axis へ向けて p に置く"""
    ob.data.transform(Matrix.Translation(Vector(p)) @ _axis_matrix(axis))
    ob.data.update()
    return ob


def screw(p, axis, r=0.28, h=0.10, sock=0.15, depth=0.13, torx=False, base=0.15, seg=12):
    """六角穴 / 星形穴つきのねじ頭。p は座面の位置"""
    k = 0.74 if torx else cos(pi / 6)
    circ = lambda q, z: [(q * cos(TAU * i / seg), q * sin(TAU * i / seg), z) for i in range(seg)]
    star = lambda q, z: [(q * (k if i % 2 else 1) * cos(TAU * i / seg), q * (k if i % 2 else 1) * sin(TAU * i / seg), z)
                         for i in range(seg)]
    ch = min(0.04, h * 0.6)
    return place(loft([circ(r, -base), circ(r, h - ch), circ(r - ch, h), star(sock, h), star(sock * 0.96, h - depth)], "screw"), p, axis)


def dome(p, axis, r, h, base=0.12, seg=14, dish=0.0):
    """丸頭のピン。dish>0 で中央をくぼませる"""
    pr = [(-base, r), (h * 0.35, r), (h, r * 0.8)] + ([(h, r * 0.45), (h - dish, r * 0.3)] if dish else []) + [(h - dish, 0)]
    return place(lathe([(-base, 0)] + pr, seg, "Z", name="pin"), p, axis)


# ================================================================ レール
RAILP = [(1.06, -0.30), (1.06, -0.50), (0.80, -0.76), (0.80, -0.95)]


def slot_x():
    return [SLOT0 + i * SLOT_P for i in range(NSLOT)]


def rail(x0, x1):
    """溝の底までを通しの台とし、面取りした山を 1 つずつ載せる"""
    o = [(y, RT + z) for y, z in RAILP]
    r = prism(o + [(-y, z) for y, z in o[::-1]], x0, x1, "YZ")
    e = [x0] + [v for x in slot_x() if x0 - 0.4 < x < x1 + 0.4 for v in (x - SLOT_W / 2, x + SLOT_W / 2)] + [x1]
    teeth = []
    for a, b in zip(e[::2], e[1::2]):
        a, b = max(a, x0), min(b, x1)
        if b - a < 0.1:
            continue
        q = lambda d, y, z: [(a + d, -y, z), (b - d, -y, z), (b - d, y, z), (a + d, y, z)]
        teeth.append(loft([q(0, 1.06, RT - 0.40), q(0, 1.06, RT - 0.28), q(0, 0.815, RT - 0.035), q(0.035, 0.76, RT)], "tooth"))
    return add(r, J(teeth))


def rail_cavity(x0, x1):
    """レールへ噛む照準器台の内側形状"""
    h = [(0.86, RT - 0.72), (1.09, RT - 0.49), (1.09, RT - 0.27), (0.81, RT + 0.01)]
    return prism(h + [(-y, z) for y, z in h[::-1]], x0, x1, "YZ")


# ================================================================ 上部機関部
PORT = (11.8, BZ - 0.12, 5.8, 1.66)         # 排莢口 (中心 x, z, 長さ, 高さ)
HINGE = (0, -1.87, BZ - 1.20)               # ダストカバーの蝶番


def upper():
    o = rounded([(-1.08, BZ + 2.23), (-1.74, BZ + 1.45), (-1.74, BZ - 1.12), (-1.60, PART), (1.60, PART), (1.74, BZ - 1.12),
                 (1.74, BZ + 1.45), (1.08, BZ + 2.23)], [0.1, 0.14, 0.14, 0.03, 0.03, 0.14, 0.14, 0.1], 2)
    u = prism(o, XU0, XU1 - 0.6, "YZ", c=0.06)
    # 前端: ハンドガードの八角断面へ広がる肩
    k = [(14.9, 1.62), (16.75, 2.5), (17.32, 2.5), (XU1, 2.42)]
    fl = loft([[(x, y, z) for y, z in rounded(octo(h, 0, HZ), 0.12, 2)] for x, h in k], "fl")
    sub(fl, bx(14, 18, -3, 3, HZ - 3, PART))
    add(u, fl)
    add(u, rail(XU0, XU1))
    # 薬莢よけの隆起
    z0 = BZ + 0.08
    df = loft([[(8.75, -1.6, z0 + 1.15), (8.75, -1.6, z0 - 0.98), (6.3, -1.6, z0 - 0.80), (6.3, -1.6, z0 + 0.95)],
               [(8.62, -2.16, z0 + 0.62), (8.62, -2.16, z0 - 0.62), (7.75, -2.10, z0 - 0.50), (7.75, -2.10, z0 + 0.50)],
               [(8.52, -2.24, z0 + 0.52), (8.52, -2.24, z0 - 0.52), (7.88, -2.18, z0 - 0.42), (7.88, -2.18, z0 + 0.42)]], "df")
    add(u, df)
    # 蝶番の耳
    for x in (8.22, 15.42):
        add(u, prism(rounded([(-1.6, HINGE[2] - 0.30), (-1.6, HINGE[2] + 0.42), (-1.94, HINGE[2] + 0.20), (-2.07, HINGE[2]),
                              (-1.94, HINGE[2] - 0.20)], 0.05, 1), x - 0.13, x + 0.13, "YZ", c=0.02))
    # 内部: 遊底筒・弾倉側の開口・装填桿の溝・ガス管の穴
    sub(u, cyl(1.30, 17.4, (6.5, 0, BZ), "X", 32))
    sub(u, cyl(1.275, 3.4, (16.5, 0, BZ), "X", 32))
    sub(u, bx(-1.0, 15.2, -1.12, 1.12, PART - 0.5, BZ - 0.4))
    sub(u, bx(-2.2, 14.2, -0.68, 0.68, BZ + 0.9, BZ + 2.30))
    sub(u, bx(15.1, 15.8, -0.95, 0.95, PART - 0.5, BZ - 0.95))                # 弾頭と送り板の先が通る給弾の逃げ
    sub(u, cyl(0.27, 3.0, (16.4, 0, BZ + 1.62), "X", 10))
    # 排莢口と、蓋が収まる浅い座
    sub(u, pocket(rect(11.85, BZ - 0.13, 6.75, 2.06, 0.14, 2), -1.65, -1.74, "XZ", 0.02))
    sub(u, pocket(rect(*PORT, 0.24, 3), -0.7, -1.65, "XZ", 0.06))
    # 左右の肩に意匠の三本波
    cs = []
    for sg in (1, -1):
        for i in range(3):
            w = [(x, z + BZ + 0.80 - i * 0.42) for x, z in wave_slot(2.3, 0.17, 0.11, 6, 3)]
            if sg > 0:
                cs.append(pocket([(x + 12.6, z) for x, z in w], 1.66, 1.74, "XZ", 0.02))
    sub(u, *cs)
    return u


# ================================================================ 下部機関部
MR = (8.05, 6.22)           # 弾倉止め釦 (x, z)
SEL = (1.75, 0, 6.35)       # 切替軸
TPIN, HPIN = (5.15, 6.15), (7.0, 6.95)
PIN_R, PIN_F = (-0.55, 7.0), (16.2, 7.3)


def ring_rect(xr, xf, hw, r, zr, zf, seg=3, prow=0.0):
    """水平断面。prow>0 で前縁を船首形 (V) にする"""
    p = [(xr, -hw), (xf - prow, -hw), (xf, -hw * 0.2), (xf, hw * 0.2), (xf - prow, hw), (xr, hw)] if prow else \
        [(xr, -hw), (xf, -hw), (xf, hw), (xr, hw)]
    return [(x, y, zr + (zf - zr) * (x - xr) / (xf - xr)) for x, y in rounded(p, r, seg)]


def lower():
    # 引金室: 断面を前後に通し、側面形で切り出す
    o = [(-1.22, 4.95), (1.22, 4.95), (1.22, 7.50), (1.60, 7.84), (1.60, PART), (-1.60, PART), (-1.60, 7.84), (-1.22, 7.50)]
    b = prism(rounded(o, [0.16, 0.16, 0.08, 0.08, 0.03, 0.03, 0.08, 0.08], 2), -3.55, 9.6, "YZ", c=0.05)
    side = rounded([(10.5, 8.6), (10.5, 4.0), (9.2, 4.95), (-2.0, 4.95), (-2.75, 5.25), (-3.62, 6.6), (-3.62, 8.6)],
                   [0, 0, 0, 0.6, 0.5, 0.4, 0], 4)
    common(b, prism(side, -3, 3, "XZ"))
    # 弾倉止め・遊底止めを受ける張り出し
    add(b, prism(rounded([(7.05, 5.6), (7.5, 5.2), (9.4, 5.2), (9.4, 7.42), (7.3, 7.42), (7.05, 7.1)], 0.2, 3), -1.42, 1.42, "XZ", c=0.08))
    # 弾倉口: 前縁は波を割る船首形
    P = [(8.10, 8.10, 17.2, 1.60), (7.0, 7.0, 17.2, 1.60), (5.5, 5.5, 16.95, 1.60), (4.1, 4.25, 16.95, 1.60),
         (3.0, 3.45, 17.25, 1.70), (2.35, 3.02, 17.5, 1.80), (2.10, 2.80, 17.5, 1.80), (2.02, 2.72, 17.42, 1.72)]
    add(b, loft([ring_rect(8.85, xf, hw, 0.30, zr, zf, 3, 0.72) for zr, zf, xf, hw in P], "mw"))
    # 後部の環 (緩衝筒の受け)
    tw = lathe([(-3.60, 1.88), (-3.53, 1.95), (-1.72, 1.95), (-1.65, 1.88)], 36, "X", (0, 0, BZ))
    sub(tw, bx(-4, -1, -2.5, 2.5, BZ + 1.62, BZ + 3))
    add(b, tw)
    sub(b, cyl(1.33, 3.2, (-2.6, 0, BZ), "X", 32))
    # 弾倉室と面取りされた口
    W = [(8.6, 0, 0), (3.4, 0, 0), (2.9, .06, .05), (1.9, .36, .32)]
    sub(b, loft([ring_rect(WX - WHX - gx, WX + WHX + gx, WHY + gy, 0.10, z, z + (0.7 if z < 3.5 else 0), 2) for z, gx, gy in W], "well"))
    # 引金の溝
    sub(b, pocket(rect(5.35, 0, 2.9, 0.92, 0.2, 3), 6.6, 4.95, "XY", 0.05))
    # 大型の用心金
    path = curve([(9.3, 3.35), (8.55, 2.55), (7.7, 1.86), (4.3, 1.78), (3.35, 2.12), (2.85, 2.9)], [0, .5, .8, .8, .5, 0], 4)
    ww = [0.62 - 0.32 * min(1, i / 5) for i in range(len(path))]
    add(b, prism(strip(path, ww), -0.64, 0.64, "XZ", c=0.08))
    # 弾倉止め釦の囲い (右) と、弾倉止め板の座 (左)
    arc = [(MR[0] + 0.80 * cos(math.radians(a)), MR[1] + 0.80 * sin(math.radians(a))) for a in range(-205, 11, 24)]
    add(b, prism(strip(arc, 0.22), -1.2, -1.70, "XZ", cb=0.06, ca=0))
    sub(b, pocket(disc(*MR, 0.60, 20), -1.0, -1.42, "XZ", 0.04))
    sub(b, pocket(rect(9.35, MR[1], 3.75, 1.16, 0.36, 3), 1.14, 1.42, "XZ", 0.05, 0.3))
    # 遊底止めの軸受
    for x in (7.42, 8.68):
        add(b, prism(rounded([(1.2, 6.92), (1.2, 7.52), (1.55, 7.52), (1.78, 7.32), (1.78, 7.1), (1.55, 6.92)], 0.1, 2), x - 0.14, x + 0.14, "YZ", c=0.03))
    # 刻印面: 弾倉口の側面を一段落とす
    pan = [rounded([(9.7, 3.75), (15.9, 4.25), (15.9, 5.35), (9.7, 5.35)], 0.22, 3)] * 2
    sub(b, pocket(pan[0], 1.55, 1.60, "XZ", 0.015), pocket(pan[1], -1.55, -1.60, "XZ", 0.015))
    return b


# ================================================================ ハンドガード
def facet(phi, xc, cz=HZ):
    """八角の面へ (長手 u, 横 v, 中心からの距離 d) を写す"""
    n, s = (cos(phi), sin(phi)), (-sin(phi), cos(phi))
    return lambda u, v, d: (xc + u, n[0] * d + s[0] * v, cz + n[1] * d + s[1] * v)


VENT0, VENTP = 24.0, 6.2


def handguard():
    t = prism(rounded(octo(2.5, 0, HZ), 0.12, 2), XH0, XH1, "YZ", c=0.09)
    sub(t, thru(octo(2.20, 0, HZ), XH0, XH1, "YZ", 0.06))
    r = rail(XH0, XH1)
    sub(r, bx(XH0 - 1, XH1 + 1, -2, 2, RT - 2, HZ + 2.38))
    add(t, r)
    cs = []
    for ang, x0, n, fine in ((0, VENT0, 4, 8), (180, VENT0, 4, 8), (45, VENT0, 4, 8), (135, VENT0, 4, 8), (-45, VENT0, 4, 6),
                             (-135, VENT0, 4, 6), (-90, 36.4, 2, 6)):
        for i in range(n):
            cs.append(rings_prism(wave_slot(5.2, 0.80, 0.27, fine, 4 if fine > 6 else 3), [(1.9, 0), (2.45, 0), (2.62, 0.17)],
                                  facet(math.radians(ang), x0 + i * VENTP), "v"))
    # 負い紐金具の座 (左右前方)
    for ang in (0, 180):
        cs.append(rings_prism(disc(0, 0, 0.52, 16), [(1.9, 0), (2.44, 0), (2.62, 0.18)], facet(math.radians(ang), 46.35), "v"))
    sub(t, *cs)
    return t


def handguard_hw():
    out = []
    for ang in (0, 180):
        f = facet(math.radians(ang), 46.35)
        c = rings_prism(disc(0, 0, 0.53, 16), [(1.92, 0), (2.47, 0), (2.47, -0.09), (2.02, -0.09)], f, "qd")
        out.append(c)
        for x in (18.45, 19.75):
            q = facet(math.radians(ang), x)
            out.append(screw(q(0, 0, 2.44), (0, cos(math.radians(ang)), 0), 0.33, 0.10, 0.17, 0.14, True))
    return out


# ================================================================ 銃身まわり
def barrel():
    return lathe([(17.6, 1.20), (21.0, 1.20), (21.6, 0.95), (38.6, 0.95), (39.0, 0.92), (46.0, 0.88), (46.5, 0.84), (51.5, 0.84),
                  (51.7, 0.80), (52.0, 0.64), (XBR - 0.12, 0.635), (XBR, 0.52), (XBR - 0.02, 0.30), (XBR - 2.6, 0.285),
                  (XBR - 2.6, 0)], 24, "X", (0, 0, BZ))


def barrel_ext():
    """銃身後端: 閉鎖溝・給弾斜面・薬室"""
    e = lathe([(15.2, 1.20), (15.26, 1.262), (17.55, 1.262), (17.6, 1.20)], 32, "X", (0, 0, BZ))
    st = []
    for i in range(8):
        a = TAU * i / 8 + pi / 8
        for da, r in ((-0.20, 0.72), (0.20, 0.72), (0.23, 1.0), (0.555, 1.0)):
            st.append((r * cos(a + da), BZ + r * sin(a + da)))
    sub(e, thru(st, 15.2, 16.4, "YZ", 0.03))
    sub(e, cyl(1.02, 0.95, (16.53, 0, BZ), "X", 24))
    sub(e, lathe([(16.8, 0.56), (17.05, 0.485), (18.0, 0.48)], 20, "X", (0, 0, BZ)))
    for s in (1, -1):
        d = Vector((2.3, -s * 0.24, 0.82)).normalized()
        sub(e, cyl(0.40, 3.2, Vector((15.75, s * 0.30, BZ - 0.92)), tuple(d), 14))
    return e


def chamber():
    """薬室の筒 (奥が見えるときだけ使う内面)"""
    return tube(0.60, 0.484, 3.6, (19.3, 0, BZ), "X", 20)


def gas():
    g = lathe([(39.5, 1.12), (39.58, 1.2), (42.22, 1.2), (42.3, 1.12)], 24, "X", (0, 0, BZ))
    add(g, prism(rounded([(-0.62, BZ + 0.7), (0.62, BZ + 0.7), (0.50, BZ + 1.86), (-0.50, BZ + 1.86)], 0.16, 2), 39.7, 42.1, "YZ", c=0.06))
    t = sweep([(41.8, 0, BZ + 1.40), (38.3, 0, BZ + 1.40), (37.6, 0, BZ + 1.46), (36.9, 0, BZ + 1.57), (36.2, 0, BZ + 1.62),
               (15.9, 0, BZ + 1.62)], circle(0.235, 10), "gt")
    sc = [screw((x, 0, BZ - 1.18), "-Z", 0.2, 0.03, 0.12, 0.1) for x in (40.2, 41.6)]
    pn = [cyl(0.09, 1.06, (41.2, 0, BZ + 1.40), "Y", 8)]
    return g, t, sc + pn


def brake():
    b = prism(rounded(octo(1.13, 0, BZ), 0.09, 2), 52.45, XMZ, "YZ", c=0.12)
    add(b, lathe([(51.98, 0.95), (52.05, 1.02), (52.6, 1.02)], 24, "X", (0, 0, BZ)))
    sub(b, bx(51.8, 52.40, 0.90, 1.4, BZ - 1.4, BZ + 1.4), bx(51.8, 52.40, -1.4, -0.90, BZ - 1.4, BZ + 1.4))
    sub(b, lathe([(XBR - 0.05, 0.36), (XMZ - 0.42, 0.36), (XMZ - 0.10, 0.62), (XMZ + 0.05, 0.74)], 20, "X", (0, 0, BZ)))
    P = []
    for i in range(3):
        x = 54.05 + i * 1.16
        o = rounded([(x - 0.33 + 0.16, BZ - 0.74), (x + 0.33 + 0.16, BZ - 0.74), (x + 0.33 - 0.16, BZ + 0.74), (x - 0.33 - 0.16, BZ + 0.74)], 0.13, 2)
        P.append(thru(o, -1.13, 1.13, "XZ", 0.05))
    sub(b, *P)
    T = []
    for i in range(3):
        T.append(rings_prism(rect(54.0 + i * 1.16, 0, 0.30, 0.86, 0.14, 2), [(BZ + 0.3, 0), (BZ + 1.10, 0), (BZ + 1.2, 0.08)], "XY", "c"))
    sub(b, *T)
    w = lathe([(51.72, 0.78), (51.76, 0.96), (51.90, 0.96), (51.96, 0.9), (51.96, 0.78)], 20, "X", (0, 0, BZ))
    return b, w


# ================================================================ 握把
def axis_pt(t, f=0.0):
    p = GA * t + GF * f
    return p.x, p.z


def oval_ring(F, B, hw, r, seg=5, y0=0.0):
    """前点 F・後点 B を結ぶ平面上の角丸長方形"""
    F, B = Vector((F[0], 0, F[1])), Vector((B[0], 0, B[1]))
    c, h = (F + B) / 2, (F - B).length / 2
    d = (F - B).normalized()
    return [c + d * a + Vector((0, b + y0, 0)) for a, b in rounded([(-h, -hw), (h, -hw), (h, hw), (-h, hw)], r, seg)]


def add_uvp(ob, rings_n, ring_len, lens):
    """面の隅へ (周長, 軸方向の長さ) を持たせる。溝や滑り止めの模様を曲面へ沿わせるため"""
    me = ob.data
    at = me.attributes.new("pu", "FLOAT_VECTOR", "CORNER")
    n = ring_len[0].__len__()
    for p in me.polygons:
        idx = [me.loops[i].vertex_index for i in p.loop_indices]
        ks = [i % n for i in idx]
        wrap = max(ks) - min(ks) > n / 2
        for li, vi, k in zip(p.loop_indices, idx, ks):
            r = min(vi // n, rings_n - 1)
            u = ring_len[r][k] + (ring_len[r][-1] + (ring_len[r][1]) if wrap and k < n / 2 else 0)
            at.data[li].vector = (u * 0.01, lens[r] * 0.01, 1.0)
    return ob


def loft_uvp(rings, name="loft", caps=(True, True)):
    ob = loft(rings, name, caps)
    P = [[Vector(p) for p in r] for r in rings]
    per = []
    for r in P:
        s, q = 0.0, []
        for i, p in enumerate(r):
            q.append(s)
            s += (r[(i + 1) % len(r)] - p).length
        per.append(q)
    ce = [sum(r, Vector()) / len(r) for r in P]
    ln = [0.0]
    for a, b in zip(ce[:-1], ce[1:]):
        ln.append(ln[-1] + (b - a).length)
    return add_uvp(ob, len(rings), per, ln)


def grip():
    R = []
    for t, k in ((-7.30, 0.80), (-7.18, 0.94), (-7.0, 1.0), (-4.0, 1.0), (-1.0, 1.0), (2.2, 1.0)):
        R.append(oval_ring(axis_pt(t, 2.5 * k), axis_pt(t, -2.5 * k), 1.5 - 1.1 * (1 - k), 1.2 * (0.6 + 0.4 * k)))
    # 上部: 親指股を受ける尾部へ抜ける
    for F, B, hw, r in (((3.42, 2.75), (-1.72, 3.05), 1.47, 1.15), ((3.60, 3.45), (-2.02, 3.62), 1.42, 1.05),
                        ((3.70, 4.15), (-2.62, 4.18), 1.36, 0.95), ((3.74, 4.72), (-3.30, 4.78), 1.31, 0.85),
                        ((3.74, 5.02), (-3.72, 5.42), 1.29, 0.8), ((3.70, 5.08), (-3.80, 5.62), 1.24, 0.75)):
        R.append(oval_ring(F, B, hw, r))
    return loft_uvp(R, "grip")


def grip_cap():
    """握把底の工具入れの蓋"""
    R = [oval_ring(axis_pt(t, f), axis_pt(t, -f + 0.1), hw, 1.0, 4) for t, f, hw in ((-7.22, 2.0, 1.10), (-7.42, 2.0, 1.10), (-7.48, 1.9, 1.0))]
    c = loft(R, "gcap")
    a = axis_pt(-7.44)
    return c, screw((a[0], 0, a[1]), tuple(-GA), 0.34, 0.06, 0.18, 0.16)


# ================================================================ 斜め前握り
def foregrip():
    zt = HZ - 2.5 + 0.06
    S = [(21.35, 4.55, 0.95), (21.5, 4.05, 1.18), (21.95, 3.72, 1.30), (22.8, 3.80, 1.36), (24.6, 4.42, 1.40), (27.4, 5.42, 1.40),
         (29.2, 6.02, 1.36), (29.75, 5.95, 1.32), (30.35, 6.02, 1.26), (30.6, 6.3, 1.12)]
    R = []
    for x, zb, hw in S:
        rb = min(0.85, (zt - zb) * 0.62)
        R.append([(x, y, z) for y, z in rounded([(-hw, zb), (hw, zb), (hw * 0.86, zt), (-hw * 0.86, zt)], [rb, rb, 0.05, 0.05], 4)])
    g = loft_uvp(R, "afg")
    return g


# ================================================================ 緩衝筒と床尾
def buffer_tube():
    t = lathe([(-19.85, 0.55), (-19.8, 1.20), (-19.55, 1.42), (-19.4, 1.46), (-3.7, 1.46)], 32, "X", (0, 0, BZ))
    k = prism([(-0.44, BZ - 1.2), (-0.44, BZ - 1.82), (0.44, BZ - 1.82), (0.44, BZ - 1.2)], -19.1, -5.45, "YZ", c=0.05)
    add(t, k)
    sub(t, *[pocket(rect(-7.6 - i * 1.66, 0, 0.62, 0.52, 0.2, 2), BZ - 1.55, BZ - 1.82, "XY", 0.03) for i in range(4)])
    return t


def castle():
    n = lathe([(-5.10, 1.5), (-5.10, 1.68), (-5.04, 1.74), (-3.94, 1.74), (-3.88, 1.68), (-3.88, 1.5)], 32, "X", (0, 0, BZ))
    cs = []
    for i in range(8):
        a = TAU * i / 8 + pi / 8
        for x0, x1 in (((-5.3, -4.72),) if i % 2 else ((-4.18, -3.7),)):
            c = bx(x0, x1, 1.60, 2.0, -0.24, 0.24)
            c.data.transform(Matrix.Translation((0, 0, BZ)) @ Matrix.Rotation(a, 4, "X"))
            cs.append(c)
    return sub(n, *cs)


def end_plate():
    o = rounded([(-1.30, BZ + 1.35), (-1.95, BZ + 0.3), (-1.95, BZ - 0.5), (-1.25, BZ - 2.35), (1.25, BZ - 2.35), (1.95, BZ - 0.5),
                 (1.95, BZ + 0.3), (1.30, BZ + 1.35)], 0.5, 4)
    e = prism(o, -3.88, -3.61, "YZ", c=0.05)
    sub(e, cyl(1.5, 1, (-3.75, 0, BZ), "X", 28))
    # 左側の負い紐環
    c = Vector((-3.75, 2.30, BZ - 1.30))
    p = [(c.x, c.y + y, c.z + z) for y, z in rounded([(-0.72, -0.62), (0.72, -0.62), (0.72, 0.62), (-0.72, 0.62)], 0.32, 3)]
    r = sweep(p, circle(0.15, 8), "loop", closed=True, up=(1, 0, 0))
    outward(r)
    return e, r


def cord():
    """環へ巻いた短い組紐。端は焼き止め"""
    c = Vector((-3.75, 2.30, BZ - 1.30 - 0.62))
    pts = []
    for i in range(33):
        a = TAU * i / 9.0
        pts.append((c.x + 0.33 * sin(a), c.y - 0.42 + 0.026 * i, c.z + 0.33 * cos(a)))
    L = Vector(pts[-1])
    pts += [tuple(L + Vector(v)) for v in ((0.10, 0.03, -0.35), (0.12, 0.05, -0.80), (0.04, 0.10, -1.30), (-0.06, 0.13, -1.75))]
    F = Vector(pts[0])
    pts = [tuple(F + Vector(v)) for v in ((-0.16, -0.10, -2.25), (-0.12, -0.08, -1.75), (-0.20, -0.05, -1.15), (-0.30, -0.02, -0.62))] + pts
    return outward(sweep(pts, circle(0.155, 6), "cord"))


def stock():
    fr = rounded([(-12.75, 9.0), (-12.75, 6.95), (-13.6, 6.05), (-16.4, 5.55), (-21.3, 1.35), (-22.7, -0.30), (-25.3, -0.30), (-25.3, 11.9),
                  (-20, 11.0)], [0.1, 0.5, 0.6, 1.0, 0.8, 0.5, 0.1, 0.1, 0.1], 4)
    f = prism(fr, -0.95, 0.95, "XZ", c=0.16, seg=2)
    ho = rounded([(-17.7, 7.45), (-22.7, 7.45), (-22.7, 2.35), (-22.2, 2.45), (-17.3, 6.75)], [0.35, 0.5, 0.35, 0.3, 0.35], 4)
    sub(f, thru(ho, -0.95, 0.95, "XZ", 0.12))
    # 緩衝筒を抱く筒と頬当て
    R = []
    for x, tp, k in ((-12.05, 1.72, 0.93), (-12.18, 1.82, 1.0), (-13.4, 1.95, 1.0), (-15.6, 2.45, 1.0), (-25.3, 2.50, 1.0)):
        h = [(0.95 * k, -2.05 * k), (1.80 * k, -1.35 * k), (2.02 * k, -0.35), (1.98 * k, 0.60), (1.05 * k, tp)]
        o = rounded([(y, BZ + z) for y, z in h] + [(-y, BZ + z) for y, z in h[::-1]], [0.35, 0.45, 0.4, 0.45, 0.35] + [0.35, 0.45, 0.4, 0.45, 0.35], 2)
        R.append([(x, y, z) for y, z in o])
    s = loft(R, "sleeve")
    add(f, s)
    # 床尾板
    B = []
    for x, hw, z0, z1 in ((-23.3, 0.90, -0.10, 11.9), (-24.2, 1.05, -0.28, 12.1), (-24.75, 1.60, -0.40, 12.22), (-25.0, 1.74, -0.42, 12.24), (-25.4, 1.74, -0.42, 12.24)):
        B.append([(x, y, z) for y, z in rounded([(-hw, z0), (hw, z0), (hw, z1), (-hw, z1)], min(0.8, hw * 0.8), 4)])
    add(f, loft(B, "butt"))
    sub(f, cyl(1.49, 8.9, (-16.2, 0, BZ), "X", 32))
    # 頬当ての肉抜き (波形) と負い紐の細長い穴
    cs = []
    for sg in (0, 1):
        a = math.atan2(2.45 - 0.60, 1.05 - 1.98)
        n = Vector((sin(a), -cos(a)))
        n = Vector((abs(n.x), abs(n.y)))
        t = Vector((-n.y, n.x))
        m = Vector((1.53, 1.55))
        for i in range(3):
            def fm(u, v, d, x=-17.4 - i * 2.35, sg=sg):
                q = m + n * d + t * v
                return (x + u, -q.x if sg else q.x, BZ + q.y)
            cs.append(rings_prism(wave_slot(2.0, 0.62, 0.13, 8, 4), [(-0.75, 0), (-0.06, 0), (0.12, 0.18)], fm, "v"))
    sub(f, *cs)
    sub(f, thru(rounded([(-24.0, 3.4), (-23.35, 3.4), (-23.35, 6.4), (-24.0, 6.4)], 0.3, 3), -0.95, 0.95, "XZ", 0.08))
    return f


def stock_hw():
    lev = prism(rounded([(-13.0, 6.62), (-13.55, 5.62), (-17.0, 5.35), (-17.35, 5.75), (-16.4, 6.15), (-14.4, 6.75)], 0.18, 3), -0.62, 0.62, "XZ", c=0.08)
    pin = cyl(0.17, 2.02, (-14.0, 0, 6.55), "Y", 12, chamfer=0.03)
    q = []
    for s in (1, -1):
        c = rings_prism(disc(-24.0, 8.4, 0.52, 16), [(0.42, 0), (0.98, 0), (0.98, -0.09), (0.52, -0.09)], lambda u, v, d, s=s: (u, s * d, v), "qd")
        q.append(c)
    return lev, pin, q


def pad():
    R = []
    for x, d in ((-25.4, 0.0), (-26.25, 0.02), (-26.48, 0.10), (XBT, 0.34)):
        R.append([(x, y, z) for y, z in rounded([(-1.76 + d, -0.44 + d), (1.76 - d, -0.44 + d), (1.76 - d, 12.26 - d), (-1.76 + d, 12.26 - d)], 0.85, 4)])
    return loft(R, "pad")


# ================================================================ 折りたたみ照門・照星 (倒した状態)
def irons(front):
    """蝶番 x=0、照準片は -X へ倒れる形で組み、置き場所へ移す"""
    out = []
    h = [(1.34, RT - 0.62), (1.34, RT + 0.06), (1.14, RT + 0.30)]
    b = prism(h + [(-y, z) for y, z in h[::-1]], -2.55, 0.62, "YZ", c=0.05)
    sub(b, rail_cavity(-4, 2))
    ear = rounded([(-0.75, RT + 0.2), (-0.42, RT + 0.80), (0.28, RT + 0.80), (0.60, RT + 0.45), (0.60, RT + 0.2)], 0.14, 3)
    for y0, y1 in ((0.80, 1.12), (-1.12, -0.80)):
        add(b, prism(ear, y0, y1, "XZ", c=0.03))
    out.append((b, "al_up"))
    z0, z1 = RT + 0.36, RT + 0.70
    if front:
        o = rounded([(0.30, -0.70), (0.30, 0.70), (-2.55, 0.70), (-2.80, 0.52), (-2.80, 0.30), (-1.30, 0.30), (-1.30, -0.30), (-2.80, -0.30),
                     (-2.80, -0.52), (-2.55, -0.70)], 0.1, 2)
        lf = prism(o, z0, z1, "XY", c=0.04)
        out += [(lf, "steel"), (cyl(0.10, 1.35, (-2.0, 0, (z0 + z1) / 2), "X", 8), "steel")]
    else:
        lf = prism(rounded([(0.30, -0.70), (0.30, 0.70), (-1.15, 0.62), (-1.55, 0.72), (-2.35, 0.72), (-2.75, 0.32), (-2.75, -0.32), (-2.35, -0.72),
                            (-1.55, -0.72), (-1.15, -0.62)], 0.16, 2), z0, z1, "XY", c=0.04)
        sub(lf, thru(disc(-2.0, 0, 0.26, 14), z0, z1, "XY", 0.08))
        out += [(lf, "steel"), (place(lathe([(0, 0), (0, 0.36), (0.05, 0.40), (0.30, 0.40), (0.35, 0.34), (0.35, 0)], 14, "Z"), (0.05, -1.12, RT + 0.48), "-Y"), "steel")]
    out.append((cyl(0.15, 2.36, (0.05, 0, RT + 0.52), "Y", 10, chamfer=0.03), "steel"))
    out.append((screw((-1.55, -1.34, RT - 0.22), "-Y", 0.27, 0.09, 0.14, 0.12), "steel"))
    for ob, _ in out:
        if front:
            move(ob, (46.35, 0, 0))
        else:
            move(ob, (1.75, 0, 0))
    return out


# ================================================================ 可動部
def bolt_carrier():
    c = lathe([(-1.30, 1.16), (-1.20, 1.262), (1.5, 1.262), (1.62, 1.20), (9.0, 1.20), (9.12, 1.262), (14.55, 1.262), (14.95, 1.12)],
              32, "X", (0, 0, BZ))
    sub(c, bx(0.6, 13.2, -0.62, 0.62, BZ - 2, BZ - 0.62))
    sub(c, cyl(0.70, 2.0, (14.6, 0, BZ), "X", 20))
    # 前進補助の刻みとガス抜き穴
    cs = [cyl(0.17, 1.0, (9.9 + i * 0.62, -1.4, BZ + 0.18), "Y", 10) for i in range(2)]
    for i in range(9):
        k = prism([(4.6 + i * 0.42, -1.42), (4.6 + i * 0.42 + 0.30, -1.42), (4.6 + i * 0.42 + 0.08, -1.06)], BZ - 0.45, BZ + 0.75, "XY")
        cs.append(k)
    sub(c, *cs)
    # ガス受けの鍵
    k = prism(rounded([(-0.42, BZ + 1.0), (0.42, BZ + 1.0), (0.42, BZ + 1.96), (0.30, BZ + 2.06), (-0.30, BZ + 2.06), (-0.42, BZ + 1.96)], 0.03, 1),
              5.4, 12.2, "YZ", c=0.05)
    add(c, k)
    sn = tube(0.36, 0.25, 3.0, (13.2, 0, BZ + 1.62), "X", 16, chamfer=0.03)
    ks = [screw((x, 0, BZ + 2.04), "Z", 0.23, 0.02, 0.14, 0.1) for x in (6.3, 8.0)]
    return c, sn, ks


def bolt_head():
    b = lathe([(13.8, 0.66), (15.75, 0.66), (15.9, 0.74), (16.12, 0.93), (16.18, 0.955), (16.84, 0.955), (16.9, 0.90), (16.9, 0.52), (XBF, 0.49),
               (XBF, 0)], 32, "X", (0, 0, BZ))
    cs = []
    for i in range(8):
        a = TAU * i / 8 + pi / 8 + pi / 8
        c = bx(16.0, 17.1, 0.73, 1.2, -0.17, 0.17)
        c.data.transform(Matrix.Translation((0, 0, BZ)) @ Matrix.Rotation(a, 4, "X"))
        cs.append(c)
    sub(b, *cs)
    sub(b, cyl(0.09, 0.4, (XBF, 0, BZ), "X", 8), cyl(0.17, 0.4, (XBF, 0.27, BZ + 0.12), "X", 10))
    # 抽筒子 (右)
    x = prism(rounded([(14.95, -0.62), (16.98, -0.62), (16.98, -0.46), (17.02, -0.50), (17.02, -0.90), (16.8, -0.97), (15.2, -0.80), (14.95, -0.72)], 0.03, 1),
              BZ - 0.27, BZ + 0.27, "XY", c=0.03)
    ej = cyl(0.14, 0.5, (XBF - 0.12, 0.27, BZ + 0.12), "X", 10)
    return b, x, ej


def charging_handle():
    b = prism([(-0.64, BZ + 1.74), (0.64, BZ + 1.74), (0.64, BZ + 2.26), (-0.64, BZ + 2.26)], -2.4, 13.0, "YZ", c=0.05)
    sub(b, bx(-1.0, 14, -0.46, 0.46, BZ + 1.5, BZ + 2.10))
    key = bx(-4.2, -0.9, -0.46, 0.46, BZ + 1.5, BZ + 2.10)                   # 後退した遊底の鍵が通る
    h = [(-1.68, 0.70), (-1.74, 1.30), (-2.02, 2.55), (-2.40, 2.98), (-3.05, 3.02), (-3.40, 2.70), (-3.62, 1.70), (-3.86, 0.80)]
    o = rounded([(x, -y) for x, y in h] + h[::-1], [.05, .4, .4, .3, .3, .4, .4, .3] + [.3, .4, .4, .3, .3, .4, .4, .05], 3)
    t = prism(o, BZ + 1.82, BZ + 2.64, "XY", c=0.10, seg=2)
    # 指掛けの刻み
    cs = []
    for s in (1, -1):
        for i in range(4):
            y = s * (1.55 + i * 0.32)
            cs.append(cyl(0.075, 1.2, (-1.80 - i * 0.085, y, BZ + 2.2), "Z", 6))
    sub(t, *cs)
    add(b, t)
    sub(b, key)
    out = []
    for s in (1, -1):
        o = rounded([(-2.62, 0.95), (-2.62, 2.35), (-2.95, 3.22), (-3.52, 3.10), (-3.62, 2.2), (-3.50, 0.95)], [.1, .5, .15, .2, .4, .1], 3)
        l = prism([(x, s * y) for x, y in o], BZ + 2.58, BZ + 2.74, "XY", c=0.04)
        out.append(l)
        out.append(dome((-3.02, s * 1.32, BZ + 2.74), "Z", 0.15, 0.03, seg=10))
    return b, out


def dust_cover():
    x, z = 11.85, BZ - 0.10
    c = prism(rect(x, z, 6.5, 1.80, 0.2, 3), -1.665, -1.775, "XZ", c=0.03)
    add(c, prism(rect(x, z + 0.06, 5.5, 1.10, 0.3, 3), -1.74, -1.835, "XZ", ca=0, cb=0.05))
    kn = []
    for a, b in ((8.75, 10.3), (13.35, 14.95)):
        k = cyl(0.205, b - a, ((a + b) / 2, HINGE[1], HINGE[2]), "X", 12)
        add(c, k)
        kn.append(bx(a - 0.1, b + 0.1, -2.5, -1.2, 0, 1))
    for k in kn:
        bpy.data.objects.remove(k)
    sub(c, cyl(0.118, 9, (x, HINGE[1], HINGE[2]), "X", 10))
    return c


def hinge_rod():
    r = cyl(0.11, 7.55, (11.82, HINGE[1], HINGE[2]), "X", 8, chamfer=0.02)
    s = spring(0.165, 0.032, 2.5, 7, (11.85, HINGE[1], HINGE[2]), "X", 8, 4)
    return r, s


def trigger():
    f = curve([(5.95, 5.6), (5.80, 4.75), (5.60, 3.95), (5.60, 3.45), (5.74, 2.95), (6.00, 2.50)], 0.5, 3)
    b = [(5.62, 2.42), (5.33, 2.9), (5.12, 3.6), (5.05, 4.3), (4.85, 5.0), (4.55, 5.6), (4.55, 6.5), (5.75, 6.5)]
    t = prism(f + rounded(b, [.12, .3, .4, .4, .2, 0, 0, 0], 2), -0.38, 0.38, "XZ", c=0.10, seg=2)
    return t


def bolt_catch():
    p = curve([(1.30, 6.70), (1.50, 7.1), (1.74, 7.55), (1.93, 7.95), (1.93, 8.5)], 0.3, 2)
    b = prism(strip(p, [0.24] * len(p)), 7.60, 8.50, "YZ", c=0.03)
    q = prism(rounded([(7.15, 7.78), (9.15, 7.78), (9.35, 8.15), (9.15, 8.78), (7.35, 8.78), (7.05, 8.4)], 0.22, 3), 1.82, 2.08, "XZ", c=0.05)
    add(b, q)
    sub(b, *[prism([(6.9, 8.02 + i * 0.17), (9.6, 8.02 + i * 0.17), (9.6, 8.09 + i * 0.17), (6.9, 8.09 + i * 0.17)], 2.03, 2.2, "XZ") for i in range(4)])
    return b


def mag_release():
    b = place(lathe([(-0.9, 0), (-0.9, 0.50), (0.24, 0.50), (0.30, 0.44), (0.30, 0.36), (0.27, 0.32), (0.27, 0)], 20, "Z"), (MR[0], -1.42, MR[1]), "-Y")
    p = prism(rect(9.35, MR[1], 3.45, 0.86, 0.30, 3), 1.17, 1.36, "XZ", ca=0, cb=0.05)
    sub(p, *[prism([(10.1 + i * 0.22, MR[1] - 0.6), (10.19 + i * 0.22, MR[1] - 0.6), (10.19 + i * 0.22, MR[1] + 0.6), (10.1 + i * 0.22, MR[1] + 0.6)],
                   1.31, 1.5, "XZ") for i in range(4)])
    pin = dome((MR[0], 1.36, MR[1]), "Y", 0.19, 0.03, seg=10)
    return b, p, pin


def selector():
    out = []
    for s, L in ((1, 2.0), (-1, 1.5)):
        o = [(-0.86, -0.13), (-0.62, -0.42), (0.0, -0.50), (0.45, -0.40), (L - 0.12, -0.26), (L, -0.12), (L, 0.16), (L - 0.12, 0.28), (0.45, 0.40), (0.0, 0.50),
             (-0.62, 0.42), (-0.86, 0.13)]
        o = rounded([(SEL[0] + a, SEL[2] + b) for a, b in o], 0.1, 2)
        l = prism(o, s * 1.33, s * 1.60, "XZ", ca=0, cb=0.06)
        sub(l, *[prism([(SEL[0] + L - 0.98 + i * 0.2, SEL[2] - 0.6), (SEL[0] + L - 0.90 + i * 0.2, SEL[2] - 0.6), (SEL[0] + L - 0.90 + i * 0.2, SEL[2] + 0.6),
                         (SEL[0] + L - 0.98 + i * 0.2, SEL[2] + 0.6)], s * 1.55, s * 1.75, "XZ") for i in range(4)])
        out.append(l)
        out.append(dome((SEL[0], s * 1.60, SEL[2]), (0, s, 0), 0.24, 0.05, seg=12, dish=0.05))
    out.append(cyl(0.40, 2.72, SEL, "Y", 16))
    return out


# ================================================================ 光像式照準器
LC = Vector((9.55, 0, 16.6))        # レンズ中心
LTILT = 8.0                         # 上端が射手側へ倒れる角度
LHW, LHH = 1.57, 1.20


def sight():
    out = []
    # 台: 骨組み状に抜いた持ち上げ台
    h = [(1.42, RT - 0.62), (1.42, RT + 0.20), (1.02, RT + 0.62), (1.02, RT + 1.12), (1.36, RT + 1.40), (1.36, RT + 1.52)]
    r = prism(rounded(h + [(-y, z) for y, z in h[::-1]], 0.06, 1), 4.75, 10.35, "YZ", c=0.07)
    sub(r, rail_cavity(4, 11))
    sub(r, thru(rounded([(6.0, RT + 0.30), (9.3, RT + 0.30), (8.6, RT + 1.14), (6.7, RT + 1.14)], 0.2, 3), -1.02, 1.02, "XZ", 0.06, 0.5))
    e = prism(rounded([(4.2, RT - 1), (4.2, RT + 1.6), (4.75, RT + 1.6), (5.15, RT + 0.62), (4.75, RT + 0.2)], 0.1, 2), -2, 2, "XZ")
    sub(r, e)
    out.append((r, "al_sight"))
    # 締め付け片と横ねじ (右)
    out.append((prism(rounded([(5.55, RT - 0.66), (9.55, RT - 0.66), (9.55, RT + 0.05), (9.25, RT + 0.16), (5.85, RT + 0.16), (5.55, RT + 0.05)], 0.1, 2),
                      -1.40, -1.72, "XZ", ca=0, cb=0.07), "al_sight"))
    kn = lathe([(0, 0), (0, 0.50), (0.06, 0.56), (0.42, 0.56), (0.50, 0.48), (0.50, 0)], 20, "Z")
    sub(kn, bx(-0.07, 0.07, -0.7, 0.7, 0.36, 0.7))
    out.append((place(kn, (7.55, -1.72, RT - 0.24), "-Y"), "steel"))
    out.append((dome((7.55, 1.42, RT - 0.24), "Y", 0.3, 0.07, seg=6), "steel"))
    # 本体
    zb, zt = RT + 1.50, RT + 2.60
    b = prism(rounded([(4.35, -1.38), (4.55, -1.52), (10.5, -1.52), (10.7, -1.3), (10.7, 1.3), (10.5, 1.52), (4.55, 1.52), (4.35, 1.38)], 0.12, 2),
              zb, zt, "XY", c=0.09, seg=2)
    zf0, zf1 = zt - 0.95, 18.2
    fo = rounded([(-1.94, zf0), (1.94, zf0), (1.94, zf1), (-1.94, zf1)], [0.3, 0.3, 0.72, 0.72], 5)
    f = prism(fo, 7.6, 11.0, "YZ")
    sd = rounded([(8.45, zf0 - 0.1), (10.72, zf0 - 0.1), (10.78, zt), (10.5, zf1 + 0.1), (7.95, zf1 + 0.1), (8.0, 17.55), (8.75, 16.4), (8.72, zt + 0.35)],
                 [0, 0, 0, 0, 0, .4, .9, .4], 5)
    common(f, prism(sd, -3, 3, "XZ"))
    add(b, f)
    wz = LC.z
    win = rounded([(-1.50, wz - 1.14), (1.50, wz - 1.14), (1.50, wz + 1.14), (-1.50, wz + 1.14)], 0.42, 5)
    sub(b, thru(win, 7.8, 10.62, "YZ", 0.06, 0.6))
    # 発光部の溝: レンズへ向けて前上がりに開く
    sub(b, prism(rounded([(6.15, zt - 0.62), (6.9, zt - 0.62), (8.55, zt + 0.02), (8.55, zt + 0.4), (6.15, zt + 0.4)], 0.04, 1), -0.95, 0.95, "XZ"))
    out.append((b, "al_sight"))
    em = prism(rounded([(5.95, zt - 0.7), (6.55, zt - 0.7), (6.55, zt - 0.34), (6.32, zt - 0.10), (5.95, zt - 0.10)], 0.04, 1), -0.42, 0.42, "XZ", c=0.03)
    out.append((em, "poly"))
    out.append((place(lathe([(0, 0), (0, 0.13), (0.03, 0.13), (0.03, 0.09), (0.0, 0.06), (0.0, 0)], 10, "Z"), (6.45, 0, zt - 0.21), (0.70, 0, 0.714)), "led"))
    # 輝度釦 (左)
    out.append((prism(rect(6.55, zb + 0.56, 2.5, 0.78, 0.36, 4), 1.48, 1.56, "XZ", ca=0, cb=0.03), "rubber"))
    for x in (5.95, 7.15):
        out.append((dome((x, 1.55, zb + 0.56), "Y", 0.29, 0.09, seg=14), "rubber"))
    # 電池蓋 (右) と左右調整ねじ
    cap = lathe([(0, 0), (0, 0.50), (0.17, 0.50), (0.23, 0.44), (0.23, 0)], 24, "Z")
    sub(cap, bx(-0.36, 0.36, -0.055, 0.055, 0.12, 0.4))
    out.append((place(cap, (6.05, -1.52, zb + 0.55), "-Y"), "al_sight"))
    for p, ax in (((7.95, -1.52, zb + 0.55), "-Y"), ((5.2, 0, zt), "Z")):
        q = lathe([(-0.1, 0), (-0.1, 0.25), (0.05, 0.25), (0.08, 0.22), (0.08, 0)], 14, "Z")
        sub(q, bx(-0.3, 0.3, -0.04, 0.04, 0.02, 0.4))
        out.append((place(q, p, ax), "steel"))
    return out


def lens():
    """光像レンズ。射手側が凹の薄い球面。UV は正面投影 (幅いっぱい = 1)"""
    o = rounded([(-LHW, -LHH), (LHW, -LHH), (LHW, LHH), (-LHW, LHH)], 0.44, 5)
    Rk = 14.0
    sag = lambda y, z: -(y * y + z * z) / (2 * Rk)
    ks = (0.0, 0.45, 0.78, 1.0)
    fr, bk = [], []
    for k in ks[:0:-1]:
        bk.append([(-0.09 + sag(y * k, z * k), y * k, z * k) for y, z in o])
        fr.append([(0.09 + sag(y * k, z * k), y * k, z * k) for y, z in o])
    ob = loft(bk[::-1] + fr, "lens")
    ob.data.transform(Matrix.Translation(LC) @ Matrix.Rotation(math.radians(-LTILT), 4, "Y"))
    return ob


# ================================================================ 登録
def build_body():
    P = lambda ob, m, w=1.0, a=50, part="Receiver": put(part, ob, m, w, a)
    P(upper(), "al_up")
    P(lower(), "al_low")
    P(handguard(), "al_hg")
    for o in handguard_hw():
        P(o, "steel")
    P(barrel(), "nitride", 0.8)
    P(barrel_ext(), "steel_in", 0.8)
    P(chamber(), "steel_in", 0.4)
    g, t, h = gas()
    P(g, "steel", 0.8)
    P(t, "stainless", 0.6)
    for o in h:
        P(o, "steel", 0.7)
    b, w = brake()
    P(b, "nitride", 1.1)
    P(w, "stainless", 0.8)
    P(grip(), "poly_grip")
    c, k = grip_cap()
    P(c, "poly")
    P(k, "steel")
    P(foregrip(), "poly_fg")
    P(buffer_tube(), "al_tube", 0.8)
    P(castle(), "steel")
    e, r = end_plate()
    P(e, "steel")
    P(r, "steel")
    P(cord(), "cord")
    P(stock(), "poly_stock")
    l, p, q = stock_hw()
    P(l, "poly")
    P(p, "steel")
    for o in q:
        P(o, "steel")
    P(pad(), "rubber")
    for fr in (0, 1):
        for o, m in irons(fr):
            P(o, m)
    a, b = hinge_rod()
    P(a, "steel")
    P(b, "stainless")
    # 機関部のピン類
    for x, z in (TPIN, HPIN):
        for s in (1, -1):
            P(screw((x, s * 1.22, z), (0, s, 0), 0.27, 0.07, 0.13, 0.12), "steel")
    for (x, z), y in ((PIN_R, 1.22), (PIN_F, 1.60)):
        P(dome((x, y, z), "Y", 0.33, 0.09, seg=16, dish=0.05), "steel")
        P(dome((x, -y, z), "-Y", 0.33, 0.06, seg=16), "steel")
    P(cyl(0.10, 1.62, (8.05, 1.55, 7.26), "X", 8, chamfer=0.02), "steel")

    c, sn, ks = bolt_carrier()
    P(c, "chrome", 1.0, 50, "BoltCarrier")
    P(sn, "chrome", 0.8, 50, "BoltCarrier")
    for o in ks:
        P(o, "steel", 0.8, 50, "BoltCarrier")
    b, x, ej = bolt_head()
    P(b, "steel_bolt", 1.2, 50, "BoltCarrier")
    P(x, "steel", 1.2, 50, "BoltCarrier")
    P(ej, "steel", 1.0, 50, "BoltCarrier")
    b, ls = charging_handle()
    P(b, "al_ch", 1.0, 50, "ChargingHandle")
    for o in ls:
        P(o, "steel", 1.0, 50, "ChargingHandle")
    P(dust_cover(), "steel_dc", 1.1, 50, "DustCover")
    P(trigger(), "steel_tr", 1.0, 50, "Trigger")
    P(bolt_catch(), "steel", 1.0, 50, "BoltCatch")
    b, p, q = mag_release()
    P(b, "al_ch", 1.0, 50, "MagRelease")
    P(p, "steel", 1.0, 50, "MagRelease")
    P(q, "steel", 1.0, 50, "MagRelease")
    for o in selector():
        P(o, "steel", 1.1, 50, "Selector")
    for o, m in sight():
        P(o, m, 1.1, 50, "Sight")
    P(lens(), "glass", 1.0, 60, "Lens")


# ================================================================ 弾倉 (30 発・前へ湾曲)
MXC, MZA, MRAD = WX, 1.6, 30.0          # 軸の X / 湾曲が始まる高さ / 湾曲の半径
R_L, R_R = 5.74, 0.4785                 # 実包の全長・薬莢の半径
RZ0, RPITCH = 8.24, 0.4785              # 一番上の実包の高さ・1 発ごとの下がり
MAG_BOT = 10.75                         # 軸に沿った弾倉底の位置


def mpos(s):
    """弾倉の軸。s = MZA から下向きの道のり。返り値 (x, z, 傾き)"""
    if s <= 0:
        return MXC, MZA - s, 0.0
    a = s / MRAD
    return MXC + MRAD * (1 - cos(a)), MZA - MRAD * sin(a), a


def mpt(s, u, y):
    """軸の道のり s・前後 u・左右 y → 武器座標"""
    x, z, a = mpos(s)
    return x + u * cos(a), y, z + u * sin(a)


def mag_x(z):
    return MXC if z >= MZA else MXC + MRAD - math.sqrt(MRAD ** 2 - (MZA - z) ** 2)


MAG_O = (mag_x(-3.0), 0.0, -3.0)
FOLLOW_O = (MXC, 0.0, 8.13)


def round_slots(n=30):
    """上から順の実包中心。左右交互、上から 1 発目だけ口金の内側へ寄る"""
    return [(mag_x(RZ0 - RPITCH * i), (0.42 if i == 0 else 0.47) * (1 if i % 2 == 0 else -1), RZ0 - RPITCH * i) for i in range(n)]


def mring(s, hl, hw, r=0.0, front=0.72, seg=2):
    o = [(-hl, -hw), (hl - 1.0, -hw), (hl, -hw * front), (hl, hw * front), (hl - 1.0, hw), (-hl, hw)]
    o = rounded(o, [r, 0.3, r, r, 0.3, r], seg) if r else o
    return [mpt(s, u, y) for u, y in o]


WINS = (1.6, 4.1, 6.6)                 # 残弾窓の中心 (軸に沿った位置)
WIN_U = -0.95


def mag_body():
    top = MZA - 8.62
    b = loft([mring(s, hl, hw, r) for s, hl, hw, r in
              [(top, 3.02, 1.06, 0.2), (top + 0.06, 3.06, 1.10, 0.22), (-0.34, 3.06, 1.10, 0.22), (-0.12, 3.17, 1.23, 0.26)] +
              [(0.9 + 1.25 * i, 3.17, 1.23, 0.26) for i in range(8)]], "mag")
    sub(b, loft([mring(s, 2.93, 0.95, 0) for s in [top - 0.5, 0] + [1.6 * i for i in range(1, 6)] + [9.2]], "in"))
    # 口金: 前半分は低く、後ろは遊底の通り道を開ける
    sub(b, bx(MXC + 0.55, MXC + 4, -2, 2, 7.75, 9.5), bx(MXC - 4, MXC - 2.2, -0.74, 0.74, 8.2, 9.5))
    L = [(1.10, 7.7), (1.10, 8.40), (0.98, 8.66), (0.80, 8.78), (0.66, 8.76), (0.68, 8.65), (0.80, 8.60), (0.93, 8.42), (0.945, 7.7)]
    for s in (1, -1):
        add(b, prism([(s * y, z) for y, z in L], MXC - 2.75, MXC + 0.50, "YZ", c=0.0))
    # 残弾窓 (三連の波) と止め板の切り欠き
    cs = []
    for s in (1, -1):
        for v0 in WINS:
            cs.append(outward(rings_prism(wave_slot(2.2, 0.66, 0.13, 8, 5), [(0.8, 0), (1.17, 0), (1.29, 0.12)], lambda u, v, d, v0=v0, s=s: mpt(v0 + u, WIN_U + v, s * d), "w")))
        cs.append(pocket(rect(10.62, MR[1], 0.86, 0.56, 0.08, 1), s * 0.98, s * 1.10, "XZ", 0.03))
    sub(b, *cs)
    return b


def mag_floor():
    f = loft([mring(s, hl, hw, r, 0.70) for s, hl, hw, r in
              ((9.62, 3.18, 1.24, 0.3), (9.68, 3.36, 1.40, 0.34), (10.30, 3.44, 1.42, 0.34), (MAG_BOT - 0.12, 3.40, 1.38, 0.34), (MAG_BOT, 3.26, 1.24, 0.3))], "floor")
    p = mpt(MAG_BOT - 0.02, -2.35, 0)
    return f, dome(p, (sin(0.355), 0, -cos(0.355)), 0.42, 0.05, seg=16, dish=0.04)


def mag_stack():
    """窓の奥に見える薬莢。見える外側の半分だけ作る"""
    bm = bmesh.new()
    for x, y, z in round_slots():
        if z > 1.3 or z < -6.6:
            continue
        s = 1 if y > 0 else -1
        pr = [(-2.87, 0.30), (-2.87, 0.455), (-2.75, 0.4785), (0.78, 0.452), (1.06, 0.33)]
        R = [[bm.verts.new((x + a, y + s * r * sin(pi * (k / 7 * 1.1 - 0.05)), z + r * 1.06 * cos(pi * (k / 7 * 1.1 - 0.05)))) for k in range(8)] for a, r in pr]
        for A, B in zip(R, R[1:]):
            for i in range(7):
                q = (A[i], B[i], B[i + 1], A[i + 1])
                bm.faces.new(q if s > 0 else q[::-1])
    me = bpy.data.meshes.new("stack")
    bm.to_mesh(me)
    bm.free()
    ob = link(bpy.data.objects.new("stack", me))
    n = sum((p.normal.y * (1 if p.center.y > 0 else -1)) * p.area for p in me.polygons)
    if n < 0:
        me.flip_normals()
    return ob


def follower():
    o = [(-0.88, -1.15), (0.88, -1.15), (0.88, -0.42), (0.76, -0.36), (0.12, -0.34), (-0.06, -0.16), (-0.16, 0.30), (-0.30, 0.42), (-0.60, 0.42), (-0.80, 0.28), (-0.88, 0.05)]
    x, _, z = FOLLOW_O
    f = prism([(y, z + h) for y, h in o], x - 2.80, x + 2.72, "YZ", c=0.06)
    sub(f, bx(x - 1.9, x + 1.7, -2, 2, z - 1.4, z - 0.62), bx(x - 3, x - 2.45, -0.3, 0.3, z - 0.2, z + 1))
    pts = []
    for i in range(27):
        a = TAU * i / 8
        k = max(abs(cos(a)), abs(sin(a)))
        pts.append((x - 0.1 + 2.2 * cos(a) / k, 0.62 * sin(a) / k, z - 0.66 - 0.115 * i))
    return f, outward(sweep(pts, circle(0.055, 5), "spring"))


# ================================================================ 5.56x45 実包・空薬莢 (原点 = 実包の中心、+X 弾頭)
def cartridge(fired=False):
    rim = [(0.0, 0.232), (0.0, 0.452), (0.022, 0.478), (0.105, 0.478), (0.130, 0.420), (0.215, 0.420), (0.305, R_R), (3.64, 0.4495), (3.95, 0.3225), (4.47, 0.3205)]
    if fired:
        pr = [(0.05, 0.0), (0.038, 0.045), (0.010, 0.085), (0.008, 0.198), (0.020, 0.222)] + rim + [(4.47, 0.292), (3.90, 0.290), (3.55, 0.41), (0.7, 0.42), (0.6, 0.0)]
    else:
        pr = [(0.012, 0.0), (0.008, 0.198), (0.020, 0.222)] + rim + [(4.455, 0.294), (4.48, 0.2845), (4.74, 0.2845), (5.00, 0.262), (5.24, 0.214), (5.45, 0.150),
                                                                     (5.62, 0.086), (5.715, 0.045), (R_L, 0.0)]
    ob = lathe([(x - R_L / 2, r) for x, r in pr], 18, "X", name="SM_Case_556" if fired else "SM_Round_556")
    me = ob.data
    assign(ob, M["brass_f" if fired else "brass"])
    assign(ob, M["primer"], [p.index for p in me.polygons if p.center.x < -R_L / 2 + 0.06 and math.hypot(p.center.y, p.center.z) < 0.215])
    if not fired:
        assign(ob, M["copper"], [p.index for p in me.polygons if p.center.x > 4.465 - R_L / 2 and math.hypot(p.center.y, p.center.z) < 0.30])
    return ob


# ================================================================ 刻印
LEFT, RIGHT = ((-1, 0, 0), (0, 0, 1)), ((1, 0, 0), (0, 0, 1))      # 左面 / 右面で読める (右, 上)
NL, NR = (0, 1, 0), (0, -1, 0)
SERIAL = "HW 057318"
ETCH = (0.42, 0.415, 0.40)


def T(g, name, lines, c, dirs, h, n, **kw):
    img, asp = text_image("c57_" + name, lines, **{"pad": 0.1, **kw})
    return g.stamp(img, [v * 0.01 for v in c], dirs[0], dirs[1], (h * asp * 0.01, h * 0.01), n)


def GATE(g, c, dirs, h, n):
    return g.stamp(P9.gate_mark("c57_gate"), [v * 0.01 for v in c], dirs[0], dirs[1], (h * 0.01, h * 0.01), n)


def icon(name, draw, px=192):
    from PIL import Image, ImageDraw
    im = Image.new("L", (px, px), 0)
    draw(ImageDraw.Draw(im), px)
    p = PREVIEW / "stamps" / f"c57_{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(p)
    return p


def fire_icons():
    """安全 = 斜線つきの実包、単発 = 実包 1、連発 = 実包 3"""
    def shell(d, px, cx, w=0.17, z0=0.10, z1=0.90, f=255):
        a, b, y0, y1 = (cx - w / 2) * px, (cx + w / 2) * px, z0 * px, z1 * px
        d.rectangle([a, y0 + (y1 - y0) * 0.36, b, y1], fill=f)
        d.polygon([(a, y0 + (y1 - y0) * 0.30), ((a + b) / 2, y0), (b, y0 + (y1 - y0) * 0.30)], fill=f)

    def safe(d, px):
        shell(d, px, 0.5, 0.24)
        d.line([(0.06 * px, 0.86 * px), (0.94 * px, 0.14 * px)], fill=0, width=round(px * 0.24))
        d.line([(0.06 * px, 0.86 * px), (0.94 * px, 0.14 * px)], fill=255, width=round(px * 0.11))
    return {"safe": icon("safe", safe), "semi": icon("semi", lambda d, px: shell(d, px, 0.5, 0.24)),
            "auto": icon("auto", lambda d, px: [shell(d, px, c, 0.21) for c in (0.18, 0.5, 0.82)])}


def rail_numbers():
    """レール溝の底に入る番号を 1 枚の細長い画像にまとめる。画像の上 = +X"""
    from PIL import Image, ImageDraw, ImageFont
    k, x0, x1, w = 64, -1.0, 47.0, 1.5
    im = Image.new("L", (round(w * k), round((x1 - x0) * k)), 0)
    d, f = ImageDraw.Draw(im), ImageFont.truetype(FONT_COND, 28)
    for i, x in enumerate(slot_x()):
        if i % 2:
            d.text((w * k / 2, (x1 - x) * k), f"{i + 1:02d}", fill=255, font=f, anchor="mm")
    p = PREVIEW / "stamps" / "c57_rail.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(p)
    return p, (x0 + x1) / 2, w, x1 - x0


# ================================================================ 材質 (ベイク元)
M = {}


def xyz(g):
    s = g.node("ShaderNodeSeparateXYZ")
    g.put(s.inputs[0], g.pos(100.0))
    return s.outputs


def mx(g, ms):
    m = ms[0]
    for q in ms[1:]:
        m = g.max(m, q)
    return m


def metal(name, col, rough, bare=(0.60, 0.60, 0.61), wear=0.36, scr=0.21, grain=0.12, direction=(1, 0, 0), dirt=0.55, rad=0.00042, seed=0.0, marks=None, rub=None,
          lines=0.0, soot=None, heat=None):
    """皮膜つき金属: 色むら → 稜線の手擦れ → 地金の露出と擦り傷 → 隅の汚れ → 煤 → 刻印。
    marks(g) = [(マスク, 色, 深さ), ...]"""
    def build(g):
        n1 = g.noise(g.pos(70, (seed, 0, 0)), 1.0, 5.0, 0.6)
        n2 = g.noise(g.pos(1700, (0, seed, 0)), 1.0, 2.0, 0.5)
        big = g.noise(g.pos(22, (seed, 3, 1)), 1.0, 4.0, 0.6)
        e = g.wear(rad, wear, 300)
        sheen = g.ramp(g.edge(rad * 3.5, 4.0, 2), 0.05, 0.8)
        s = g.scratches(95, direction, 0.03, seed)
        s = g.max(s, g.mul(g.scratches(140, tuple(1 if d == 0 else 0 for d in direction), 0.02, seed + 5), 0.3))
        cav = g.inv(g.ramp(g.ao(0.0016, 3), 0.25, 0.85))
        base = g.mix(col[0], col[1], g.ramp(n1, 0.3, 0.7))
        ro = g.add(g.lerp(rough[0], rough[1], g.ramp(n1, 0.3, 0.7)), g.mul(g.sub(n2, 0.5), 0.14))
        hand = g.ramp(big, 0.46, 0.66)                                         # 手脂で少し艶の出た所
        ro = g.sub(ro, g.mul(hand, 0.055))
        base = g.mix(base, tuple(c * 1.7 for c in col[1]), g.mul(sheen, 0.5))
        ro = g.sub(ro, g.mul(sheen, 0.09))
        if heat is not None:
            base = g.mix(base, (0.16, 0.115, 0.075), g.mul(heat(g), g.ramp(n1, 0.2, 0.8, 0.3, 1.0)))
        bare_f = g.max(e, g.mul(s, scr))
        if rub is not None:
            rb = g.mul(rub(g), g.ramp(g.noise(g.pos((130, 700, 700), (seed, 2, 0)), 1.0, 6.0, 0.70), 0.42, 0.66))
            base = g.mix(base, tuple(c * 2.2 for c in col[1]), g.mul(rb, 0.6))
            ro = g.sub(ro, g.mul(rb, 0.08))
        base = g.mix(base, bare, bare_f)
        ro = g.lerp(ro, 0.29, bare_f)
        grime = g.mul(cav, g.ramp(g.noise(g.pos(420), 1.0, 4.0), 0.25, 0.65))
        base = g.mix(base, (0.034, 0.030, 0.025), g.mul(grime, dirt))
        ro = g.lerp(ro, 0.72, g.mul(grime, dirt))
        h = g.sub(g.mul(n2, grain), g.mul(s, 0.45))
        if lines:
            ln = g.noise(g.pos((5200, 40, 40)), 1.0, 2.0, 0.5)
            h = g.add(h, g.mul(ln, lines))
            ro = g.add(ro, g.mul(g.sub(ln, 0.5), 0.14))
        if soot is not None:
            k = g.mul(soot(g), g.ramp(g.noise(g.pos(240, (2, seed, 0)), 1.0, 5.0), 0.22, 0.62))
            base = g.mix(base, (0.030, 0.027, 0.025), g.mul(k, 0.85))
            ro = g.lerp(ro, 0.70, g.mul(k, 0.85))
        for st, c, deep in (marks(g) if marks else ()):
            base = g.mix(base, c, g.mul(st, 0.88))
            ro = g.lerp(ro, 0.50, st)
            h = g.sub(h, g.mul(st, deep))
        return dict(base=base, rough=g.math("MULTIPLY", ro, 1.0, clamp=True), metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(rad * 0.8)))
    return proc_mat("c57_" + name, build)


def poly(name, col=((0.021, 0.022, 0.024), (0.031, 0.032, 0.035)), rough=(0.50, 0.62), relief=None, marks=None, soft=False, seed=0.0):
    """ガラス繊維入り樹脂。relief(g) = (高さ 0..1, 範囲 0..1, 段差の強さ)"""
    def build(g):
        n1 = g.noise(g.pos(55, (seed, 0, 0)), 1.0, 5.0, 0.6)
        n2 = g.noise(g.pos(2600), 1.0, 2.0, 0.6)
        v = g.ramp(g.voronoi(g.pos(1600), 1.0), 0.15, 0.75)
        cav = g.inv(g.ramp(g.ao(0.002, 3), 0.30, 0.85))
        edge = g.ramp(g.edge(0.0009, 5.0, 3), 0.08, 0.8)
        base = g.mix(col[0], col[1], n1)
        ro = g.add(g.lerp(rough[0], rough[1], n1), g.mul(g.sub(n2, 0.5), 0.12))
        h = g.mul(v, 0.55)
        if relief is not None:
            hx, zone, k = relief(g)
            h = g.add(g.mul(h, g.lerp(1.0, 0.6, zone)), g.mul(g.mul(hx, zone), k))
            palm = g.ramp(g.noise(g.pos(38, (4, 1, 2)), 1.0, 3.0), 0.40, 0.62)
            top = g.mul(g.ramp(hx, 0.6, 0.95), zone)
            base = g.mix(base, tuple(c * 1.6 for c in col[1]), g.mul(top, g.lerp(0.25, 0.8, palm)))
            ro = g.sub(ro, g.mul(g.mul(top, palm), 0.10))
            gr = g.mul(g.inv(g.ramp(hx, 0.05, 0.45)), zone)
            base = g.mix(base, tuple(c * 0.55 for c in col[0]), g.mul(gr, 0.6))
            base = g.mix(base, (0.080, 0.071, 0.058), g.mul(g.mul(gr, g.ramp(g.noise(g.pos(150, (1, 7, 3)), 1.0, 5.0), 0.42, 0.72)), 0.35))
            ro = g.lerp(ro, 0.76, g.mul(gr, 0.6))
        base = g.mix(base, tuple(c * 2.0 for c in col[1]), g.mul(edge, 0.5))
        ro = g.sub(ro, g.mul(edge, 0.10))
        grime = g.mul(cav, g.ramp(g.noise(g.pos(300), 1.0, 5.0), 0.35, 0.70))
        base = g.mix(base, (0.066, 0.058, 0.047), g.mul(grime, 0.38))
        ro = g.lerp(ro, 0.80, g.mul(grime, 0.7))
        s = g.scratches(110, (1, 0, 0), 0.02, 2.0 + seed)
        s = g.max(s, g.mul(g.scratches(120, (0, 0, 1), 0.02, 6.0 + seed), 0.6))
        base = g.mix(base, tuple(c * 2.4 for c in col[1]), g.mul(s, 0.15 if soft else 0.32))
        h = g.sub(h, g.mul(s, 0.2 if soft else 0.5))
        for st, c, deep in (marks(g) if marks else ()):
            base = g.mix(base, c, g.mul(st, 0.75))
            h = g.sub(h, g.mul(st, deep))
        return dict(base=base, rough=g.math("MULTIPLY", ro, 1.0, clamp=True), metal=0.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0004)))
    return proc_mat("c57_" + name, build)


def shell(name, col, lo, hi, tarn, marks=None, soot=None, anneal=False, seed=0.0):
    """薬莢・弾頭。くすみ、口元の焼きなまし色、煤、底の刻印"""
    def build(g):
        X, Y, Z = xyz(g)
        n1 = g.noise(g.pos(260, (seed, 0, 0)), 1.0, 5.0)
        n2 = g.noise(g.pos((3600, 200, 200)), 1.0, 2.0)
        s = g.scratches(260, (1, 0, 0), 0.03, seed)
        cav = g.inv(g.ramp(g.ao(0.0008, 3), 0.3, 0.9))
        base = g.mix(tuple(c * 0.90 for c in col), tuple(min(1, c * 1.05) for c in col), n1)
        base = g.mix(base, tarn, g.mul(g.ramp(g.noise(g.pos(420, (seed + 2, 5, 0)), 1.0, 6.0, 0.65), 0.52, 0.74), 0.35))
        ro = g.add(g.lerp(lo, hi, n1), g.mul(g.sub(n2, 0.5), 0.10))
        if anneal:                                                             # 肩から口までの焼き色: 藁色 → 褐色 → 青灰
            t = g.add(X, g.mul(g.sub(n1, 0.5), 0.5))
            base = g.mix(base, (0.62, 0.36, 0.14), g.mul(g.ramp(t, 0.05, 0.75), 0.55))
            base = g.mix(base, (0.36, 0.28, 0.25), g.mul(g.ramp(t, 0.75, 1.35), 0.55))
        base = g.mix(base, tuple(c * 0.22 for c in tarn), g.mul(cav, 0.75))
        ro = g.lerp(ro, 0.60, g.mul(cav, 0.6))
        h = g.sub(g.mul(n2, 0.06), g.mul(s, 0.35))
        if soot is not None:
            k = g.mul(soot(g, X, Y, Z), g.ramp(g.noise(g.pos((160, 420, 420)), 1.0, 5.0), 0.25, 0.7))
            base = g.mix(base, (0.045, 0.036, 0.028), g.mul(k, 0.85))
            ro = g.lerp(ro, 0.68, k)
        if marks is not None:
            st = marks(g)
            h = g.sub(h, g.mul(st, 2.6))
            base = g.mix(base, tuple(c * 0.35 for c in tarn), g.mul(st, 0.75))
        return dict(base=base, rough=ro, metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.00012)))
    return proc_mat("c57_" + name, build)


def wave_ribs(g, u, v, pitch, period, amp, duty=0.30):
    """波打つ横うね。u=周方向 v=軸方向 (cm)。返り値 0..1"""
    t = g.math("DIVIDE", g.add(v, g.mul(g.math("SINE", g.mul(u, TAU / period)), amp)), pitch)
    d = g.math("ABSOLUTE", g.sub(g.math("FLOORED_MODULO", t, 1.0), 0.5))
    return g.ramp(d, duty + 0.14, duty - 0.10)


def band(g, x, a, b, soft=0.06):
    return g.mul(g.ramp(x, a, a + soft), g.inv(g.ramp(x, b - soft, b)))


def materials():
    ic = fire_icons()
    WHITE, ORANGE = (0.70, 0.69, 0.66), (0.72, 0.12, 0.02)

    def up_marks(g):
        img, xm, w, L = rail_numbers()
        rn = g.stamp(img, (xm * 0.01, 0, RT * 0.01), (0, -1, 0), (1, 0, 0), (w * 0.01, L * 0.01), (0, 0, 1))
        txt = mx(g, [T(g, "name", "C57 BREAKER", (2.35, -1.74, BZ + 0.42), RIGHT, 0.64, NR), T(g, "cal", "CAL. 5.56x45", (2.35, -1.74, BZ - 0.28), RIGHT, 0.34, NR),
                     T(g, "maker", "HOHENWEHR ARSENAL", (6.7, 1.74, BZ + 0.38), LEFT, 0.46, NL), GATE(g, (2.0, 1.74, BZ + 0.38), LEFT, 0.95, NL)])
        return [(rn, ETCH, 0.8), (txt, ETCH, 2.4)]

    def low_marks(g):
        txt = mx(g, [T(g, "mdl", [("C57 BREAKER", 1.0), ("CAL. 5.56x45   MULTI", 0.62)], (13.3, 1.55, 4.86), LEFT, 0.78, NL, gap=0.3), GATE(g, (10.55, 1.55, 4.80), LEFT, 0.80, NL),
                     T(g, "ser", SERIAL, (12.0, -1.55, 4.86), RIGHT, 0.50, NR), T(g, "city", "HOHENWEHR", (15.05, -1.55, 4.92), RIGHT, 0.24, NR)])
        w, o = [], []
        for s, d, n in ((1, LEFT, NL), (-1, RIGHT, NR)):
            for k, a, tgt in (("safe", 180, w), ("semi", 135, w), ("auto", 90, o)):
                c = (SEL[0] + 1.22 * cos(math.radians(a)), s * 1.22, SEL[2] + 1.22 * sin(math.radians(a)))
                tgt.append(g.stamp(ic[k], [v * 0.01 for v in c], d[0], d[1], (0.0058, 0.0058), (0, s, -0.4)))
        return [(txt, ETCH, 2.4), (mx(g, w), WHITE, 1.6), (mx(g, o), ORANGE, 1.6)]

    def hg_marks(g):
        img, xm, w, L = rail_numbers()
        rn = g.stamp(img, (xm * 0.01, 0, RT * 0.01), (0, -1, 0), (1, 0, 0), (w * 0.01, L * 0.01), (0, 0, 1))
        ms, q = [], math.sqrt(0.5)
        for s, r in ((1, (-1, 0, 0)), (-1, (1, 0, 0))):
            f = facet(math.radians(45 if s > 0 else 135), 0.0)
            n, d = (0, s * q, q), (r, (0, -s * q, q))
            ms += [GATE(g, f(18.55 if s < 0 else 20.55, 0, 2.5), d, 0.85, n), T(g, "c57", "C57", f(20.2 if s < 0 else 18.9, 0, 2.5), d, 0.74, n)]
        return [(rn, ETCH, 0.8), (mx(g, ms), ETCH, 2.4)]

    top_rub = lambda g: g.ramp(xyz(g)[2], RT - 0.10, RT - 0.02, 0.0, 0.9)
    GR = ((0.074, 0.0765, 0.0815), (0.100, 0.103, 0.109))
    M["al_up"] = metal("al_up", GR, (0.42, 0.51), wear=0.37, seed=1.0, marks=up_marks, rub=top_rub)
    M["al_low"] = metal("al_low", ((0.068, 0.070, 0.0745), (0.091, 0.094, 0.0995)), (0.43, 0.52), wear=0.385, seed=3.0, marks=low_marks,
                        rub=lambda g: g.mul(g.ramp(xyz(g)[2], 3.4, 2.3), 0.8))
    M["al_hg"] = metal("al_hg", GR, (0.42, 0.51), wear=0.38, scr=0.24, seed=5.0, marks=hg_marks,
                       rub=lambda g: g.max(top_rub(g), g.ramp(xyz(g)[0], 44.5, 47.4, 0.0, 0.7)))
    M["al_tube"] = metal("al_tube", ((0.060, 0.061, 0.065), (0.080, 0.082, 0.087)), (0.34, 0.44), wear=0.36, scr=0.4, seed=7.0, lines=0.18,
                         rub=lambda g: g.mul(g.ramp(xyz(g)[0], -5.6, -8.0), 0.55),
                         marks=lambda g: [(mx(g, [T(g, f"p{i}", str(i + 1), (-7.6 - i * 1.66 + 0.75, 0.44, BZ - 1.52), LEFT, 0.24, NL) for i in range(4)]), ETCH, 0.8)])
    M["al_ch"] = metal("al_ch", ((0.055, 0.056, 0.060), (0.074, 0.076, 0.081)), (0.38, 0.48), wear=0.40, seed=9.0, direction=(0, 1, 0))
    zs = RT + 2.05

    def sight_marks(g):
        a = mx(g, [T(g, "opt", "R2", (9.35, 1.52, zs + 0.17), LEFT, 0.46, NL), T(g, "moa", "2 MOA", (9.35, 1.52, zs - 0.27), LEFT, 0.22, NL), GATE(g, (4.98, 1.52, zs), LEFT, 0.55, NL),
                   T(g, "bat", "CR2032", (9.45, -1.52, zs + 0.10), RIGHT, 0.26, NR), T(g, "smk", "HOHENWEHR", (9.45, -1.52, zs - 0.24), RIGHT, 0.20, NR),
                   T(g, "lr", "L < > R", (7.95, -1.52, zs + 0.36), RIGHT, 0.17, NR)])
        return [(a, ETCH, 1.4)]
    M["al_sight"] = metal("al_sight", ((0.040, 0.041, 0.043), (0.055, 0.056, 0.059)), (0.52, 0.62), wear=0.355, scr=0.22, seed=11.0, grain=0.2, marks=sight_marks)

    def soot_mz(g):
        X, Y, Z = xyz(g)
        r = g.math("SQRT", g.add(g.pow(Y, 2.0), g.pow(g.sub(Z, BZ), 2.0)))
        return g.max(g.mul(g.ramp(X, 56.6, 57.45), 0.75), g.mul(g.ramp(X, 52.5, 53.3), g.ramp(r, 1.10, 0.86)))
    M["nitride"] = metal("nitride", ((0.050, 0.051, 0.055), (0.066, 0.067, 0.072)), (0.36, 0.45), bare=(0.46, 0.45, 0.43), wear=0.36, seed=13.0, lines=0.14, soot=soot_mz,
                         heat=lambda g: g.mul(g.max(band(g, xyz(g)[0], 42.3, 45.6, 2.2), g.mul(g.ramp(xyz(g)[0], 55.5, 57.4), 0.45)), 0.40),
                         marks=lambda g: [(T(g, "brl", "5.56x45  1:178", (49.6, -0.84, BZ + 0.02), RIGHT, 0.32, NR), ETCH, 1.6)])
    PK = ((0.090, 0.091, 0.092), (0.128, 0.128, 0.127))
    M["steel"] = metal("steel", PK, (0.50, 0.62), bare=(0.46, 0.45, 0.43), wear=0.40, grain=0.28, seed=15.0)
    M["steel_dc"] = metal("steel_dc", PK, (0.52, 0.64), bare=(0.46, 0.45, 0.43), wear=0.40, grain=0.28, scr=0.4, seed=17.0,
                          marks=lambda g: [(GATE(g, (11.85, -1.835, BZ - 0.04), RIGHT, 0.86, NR), (0.20, 0.20, 0.195), 2.6)])
    M["steel_in"] = metal("steel_in", ((0.30, 0.295, 0.285), (0.40, 0.39, 0.375)), (0.30, 0.42), bare=(0.55, 0.54, 0.52), seed=19.0, dirt=0.8, soot=lambda g: 0.45)
    M["steel_tr"] = metal("steel_tr", ((0.44, 0.435, 0.42), (0.53, 0.52, 0.50)), (0.26, 0.36), bare=(0.60, 0.59, 0.57), direction=(0, 0, 1), seed=21.0)
    M["stainless"] = metal("stainless", ((0.52, 0.51, 0.49), (0.60, 0.59, 0.57)), (0.28, 0.38), bare=(0.64, 0.63, 0.61), seed=23.0, heat=lambda g: g.mul(g.ramp(xyz(g)[0], 34.0, 40.0), 0.8))
    CR = ((0.52, 0.52, 0.515), (0.60, 0.60, 0.59))
    M["chrome"] = metal("chrome", CR, (0.24, 0.34), bare=(0.66, 0.66, 0.65), scr=0.6, seed=25.0, dirt=0.75, lines=0.10,
                        soot=lambda g: g.mul(g.ramp(xyz(g)[0], 9.0, 15.0), 0.45), marks=lambda g: [(mx(g, [
                            GATE(g, (12.55, -1.13, BZ + 0.42), RIGHT, 0.5, (0, -1, 0.35)), T(g, "car", "C57 HW", (3.0, -1.18, BZ + 0.3), RIGHT, 0.34, (0, -1, 0.3))]), (0.16, 0.15, 0.14), 1.8)])
    M["steel_bolt"] = metal("steel_bolt", ((0.40, 0.395, 0.385), (0.50, 0.49, 0.475)), (0.26, 0.38), bare=(0.60, 0.59, 0.57), seed=27.0, dirt=0.8, soot=lambda g: g.mul(g.ramp(xyz(g)[0], 16.0, 16.6), 0.6))

    def pu(g):
        at = g.node("ShaderNodeAttribute", attribute_name="pu")
        s = g.node("ShaderNodeSeparateXYZ")
        g.put(s.inputs[0], at.outputs["Vector"])
        return g.mul(s.outputs[0], 100.0), g.mul(s.outputs[1], 100.0)

    def grip_ribs(g):
        u, v = pu(g)
        return wave_ribs(g, u, v, 0.46, 2.32, 0.10), band(g, v, 0.62, 8.95), 11.0

    def fg_ribs(g):
        X, Y, Z = xyz(g)
        return wave_ribs(g, Y, X, 0.52, 1.6, 0.09), g.mul(band(g, X, 22.6, 29.4), g.ramp(Z, HZ - 2.72, HZ - 2.80)), 11.0
    M["poly_grip"] = poly("grip", relief=grip_ribs, seed=1.0)
    M["poly_fg"] = poly("fg", relief=fg_ribs, seed=2.0)
    LT = (0.062, 0.063, 0.067)
    M["poly"] = poly("poly", seed=3.0, marks=lambda g: [(GATE(g, (0, 0, 0), LEFT, 0.01, NL), LT, 0.0)])
    M["poly_stock"] = poly("stock", seed=4.0, marks=lambda g: [(mx(g, [
        T(g, "st1", "HOHENWEHR ARSENAL", (-20.9, 2.0, BZ + 0.12), LEFT, 0.46, NL), T(g, "st2", "C57-S   >PA6-GF30<", (-20.9, -2.0, BZ + 0.12), RIGHT, 0.40, NR),
        GATE(g, (-14.3, 2.0, BZ + 0.12), LEFT, 0.72, NL), GATE(g, (-14.3, -2.0, BZ + 0.12), RIGHT, 0.72, NR)]), LT, -3.0)])

    def pad_ribs(g):
        X, Y, Z = xyz(g)
        return wave_ribs(g, Y, Z, 0.62, 1.7, 0.12), g.mul(g.ramp(X, -26.44, -26.50), band(g, Z, 0.25, 11.6)), 13.0
    M["rubber"] = poly("rubber", ((0.014, 0.014, 0.014), (0.021, 0.021, 0.021)), (0.74, 0.86), relief=pad_ribs, soft=True, seed=5.0,
                       marks=lambda g: [(mx(g, [T(g, "pl", "+", (5.95, 1.62, zs - 0.0), LEFT, 0.30, NL), T(g, "mi", "-", (7.15, 1.62, zs - 0.0), LEFT, 0.10, NL)]), (0.55, 0.54, 0.52), 0.0)])

    def braid(g):
        X, Y, Z = xyz(g)
        w = g.mul(g.math("SINE", g.mul(g.add(g.add(X, Y), Z), 52.0)), g.math("SINE", g.mul(g.sub(g.sub(X, Y), Z), 52.0)))
        n = g.noise(g.pos(900), 1.0, 4.0)
        base = g.mix((0.13, 0.016, 0.010), (0.34, 0.050, 0.028), g.ramp(g.add(w, g.sub(n, 0.5)), -0.6, 0.7))
        return dict(base=base, rough=0.88, metal=0.0, normal=g.bump(g.add(g.mul(w, 3.0), n), 0.00005, 0.9))
    M["cord"] = proc_mat("c57_cord", braid)
    M["led"] = proc_mat("c57_led", lambda g: dict(base=(0.55, 0.035, 0.02), rough=0.22, metal=0.0))
    M["glass"] = flat_mat("MI_ReflexGlass", (0.55, 0.75, 0.80), 0.04, 0.0, alpha=0.16)

    # --- 弾倉
    cx, cz = MXC + MRAD, MZA
    # 裾へ向けて波のうねを入れる。軸に沿った長さは湾曲の中心から見た角度で測る
    def mag_ribs(g):
        X, Y, Z = xyz(g)
        dx, dz = g.sub(cx, X), g.sub(cz, Z)
        s = g.mul(g.math("ARCTAN2", dz, dx), MRAD)
        u = g.sub(MRAD, g.math("SQRT", g.add(g.pow(dx, 2.0), g.pow(dz, 2.0))))
        side = g.max(band(g, u, 0.10, 2.05, 0.05), g.ramp(u, 2.72, 2.90))
        return wave_ribs(g, u, s, 0.55, 2.0, 0.10), g.max(g.mul(side, band(g, s, 0.75, 9.15)), g.mul(g.ramp(u, -3.05, -3.12), band(g, s, 0.75, 9.15))), 9.0

    def mag_marks(g):
        ms = []
        for s, d, n in ((1, LEFT, NL), (-1, RIGHT, NR)):
            for v0 in WINS:                                                    # その窓に薬莢が見えるなら少なくとも何発か
                x, _, z = mpt(v0, -2.1, 0)
                t = str(int((RZ0 - mpos(v0)[1]) / RPITCH) + 1)
                ms.append(T(g, "m" + t, t, (x, s * 1.23, z), d, 0.36, n))
            x, _, z = mpt(0.40, 1.15, 0)
            ms.append(T(g, "mcal", "5.56x45", (x, s * 1.23, z), d, 0.30, n))
        return [(mx(g, ms), (0.40, 0.395, 0.38), 0.8)]
    M["mag"] = poly("mag", relief=mag_ribs, marks=mag_marks, rough=(0.46, 0.58), seed=6.0)
    a = MAG_BOT / MRAD
    dn, fw = (sin(a), 0, -cos(a)), (cos(a), 0, sin(a))
    M["floor"] = poly("floor", seed=7.0, marks=lambda g: [(mx(g, [GATE(g, mpt(MAG_BOT, 1.35, 0), ((0, 1, 0), fw), 1.15, dn), T(g, "mb", "C57-30", mpt(MAG_BOT, -0.55, 0), ((0, 1, 0), fw), 0.46, dn)]),
                                                          LT, -3.0)])
    M["orange"] = poly("orange", ((0.62, 0.135, 0.015), (0.74, 0.180, 0.024)), (0.42, 0.54), seed=8.0)
    M["spring"] = metal("spring", ((0.34, 0.335, 0.32), (0.46, 0.45, 0.43)), (0.28, 0.40), bare=(0.6, 0.59, 0.56), seed=29.0)
    # --- 実包
    BR, TN = (0.78, 0.57, 0.28), (0.50, 0.31, 0.13)
    hs = lambda g: g.stamp(P9.head_stamp("c57_head", "H·A·W", "5.56", 512), (-R_L / 200, 0, 0), (0, -1, 0), (0, 0, 1), (0.0096, 0.0096), (-1, 0, 0))
    M["brass"] = shell("brass", BR, 0.20, 0.32, TN, hs, anneal=True)
    M["brass_w"] = shell("brass_w", BR, 0.24, 0.36, TN, seed=3.0)
    M["brass_f"] = shell("brass_f", BR, 0.24, 0.38, TN, hs, lambda g, X, Y, Z: g.max(
        g.ramp(X, 0.75, 1.55), g.mul(g.ramp(X, 1.50, 1.42), g.inv(g.ramp(g.math("SQRT", g.add(g.pow(Y, 2.0), g.pow(Z, 2.0))), 0.424, 0.436)))), True, 4.0)
    M["copper"] = shell("copper", (0.80, 0.46, 0.31), 0.20, 0.30, (0.45, 0.22, 0.13), seed=8.0)
    M["primer"] = shell("primer", (0.66, 0.63, 0.57), 0.22, 0.32, (0.42, 0.38, 0.30), seed=9.0)
    return M


# ================================================================ 多角形の三角形割り
def safe_tri(ob):
    """ブーリアン後の穴つき多角形は、普通の耳切りだと裏返った三角形が混ざることがある。
    裏返りの出た多角形だけ制約つき Delaunay で割り直す。返り値は直した面の数"""
    from mathutils.geometry import delaunay_2d_cdt
    me = ob.data
    me.calc_loop_triangles()
    flip = {}
    for t in me.loop_triangles:
        n = me.polygons[t.polygon_index].normal
        P = [me.vertices[i].co for i in t.vertices]
        flip[t.polygon_index] = flip.get(t.polygon_index, 0.0) + max(0.0, -(P[1] - P[0]).cross(P[2] - P[0]).dot(n) / 2)
    bad = [i for i, a in flip.items() if a > 1e-6]
    if not bad:
        return 0
    bm = bmesh.new()
    bm.from_mesh(me)
    bm.verts.ensure_lookup_table()
    bm.faces.ensure_lookup_table()
    done = 0
    for f in [bm.faces[i] for i in bad]:
        n, vs = f.normal.copy(), list(f.verts)
        ax = n.orthogonal().normalized()
        ay = n.cross(ax)
        p2 = [Vector((v.co.dot(ax), v.co.dot(ay))) for v in vs]
        m = len(vs)
        # 輪郭が角で小さく交差していると新しい点が増える。増えた点は一番近い元の点へ寄せる
        ov, _e, of, orig, _x, _y = delaunay_2d_cdt(p2, [(i, (i + 1) % m) for i in range(m)], [], 0, 1e-6)
        near = [o[0] if o else min(range(m), key=lambda i: (p2[i] - ov[k]).length) for k, o in enumerate(orig)]

        def wind(c):
            w = 0
            for i in range(m):
                a, b = p2[i], p2[(i + 1) % m]
                if (a.y > c.y) != (b.y > c.y) and c.x < (b.x - a.x) * (c.y - a.y) / (b.y - a.y) + a.x:
                    w += 1 if b.y > a.y else -1
            return w
        T = [q for q in of if wind(sum((ov[i] for i in q), Vector((0, 0))) / len(q)) > 0]
        T = [t for t in ([near[i] for i in q] for q in T) if len(set(t)) == 3]
        ar = sum(abs((p2[q[1]] - p2[q[0]]).cross(p2[q[2]] - p2[q[0]])) / 2 for q in T)
        if not T or abs(ar - f.calc_area()) > 0.04 * f.calc_area() + 3e-3:
            continue
        bm.faces.remove(f)
        for q in T:
            v = [vs[i] for i in q]
            if (v[1].co - v[0].co).cross(v[2].co - v[0].co).dot(n) < 0:
                v.reverse()
            try:
                bm.faces.new(v)
            except ValueError:
                pass
        done += 1
    bm.to_mesh(me)
    bm.free()
    me.update()
    return f"{done}/{len(bad)}"


# ================================================================ 見えない面の間引き
def cull(obs, rays=150):
    """obs だけを遮蔽物として、どの面サンプルからも外へ光線が抜けない面を消す。
    可動部は相手にせず同じ部品の中だけで判定するので、動かしても穴は見えない"""
    from mathutils.bvhtree import BVHTree
    vs, fs = [], []
    for o in obs:
        b = len(vs)
        vs += [v.co.copy() for v in o.data.vertices]
        o.data.calc_loop_triangles()
        fs += [[b + i for i in t.vertices] for t in o.data.loop_triangles]
    tree = BVHTree.FromPolygons(vs, fs)
    rng = np.random.default_rng(5)
    D = [Vector(v).normalized() for v in rng.normal(size=(rays, 3))]
    cut = 0
    for o in obs:
        me = o.data
        seen = np.zeros(len(me.polygons), bool)
        for t in me.loop_triangles:
            if seen[t.polygon_index]:
                continue
            P = [me.vertices[i].co for i in t.vertices]
            c, n = (P[0] + P[1] + P[2]) / 3, t.normal
            for q in [c] + [c.lerp(p, 0.8) for p in P] + [c.lerp((P[i - 1] + P[i]) / 2, 0.85) for i in range(3)]:
                q = q + n * 2e-3
                if any(tree.ray_cast(q, d if d.dot(n) > 0 else -d)[0] is None for d in D):
                    seen[t.polygon_index] = True
                    break
        if seen.all():
            continue
        cut += sum(len(p.vertices) - 2 for p in me.polygons if not seen[p.index])
        bm = bmesh.new()
        bm.from_mesh(me)
        bm.faces.ensure_lookup_table()
        bmesh.ops.delete(bm, geom=[bm.faces[i] for i in np.flatnonzero(~seen)], context="FACES")
        bm.to_mesh(me)
        bm.free()
    return cut


# ================================================================ 部品表・可動・JSON
#  名前: (親, 原点 cm, 種類, Blender 空間の軸, 最大, 補足)
PARTS = {
    "Receiver": (None, (0, 0, 0), None, None, 0, {}),
    "BoltCarrier": (None, (XBF, 0, BZ), "translate", (-1, 0, 0), CARRIER_TRAVEL, {"lock": 8.6}),
    "ChargingHandle": (None, (-2.9, 0, BZ + 2.23), "translate", (-1, 0, 0), CH_TRAVEL, {}),
    "DustCover": (None, (11.85, HINGE[1], HINGE[2]), "rotate", (1, 0, 0), 170.0, {}),
    "Trigger": (None, (TPIN[0], 0, TPIN[1]), "rotate", (0, 1, 0), 11.0, {"break_at": 0.72}),
    "BoltCatch": (None, (8.05, 1.55, 7.26), "rotate", (1, 0, 0), 5.0, {}),
    "MagRelease": (None, (MR[0], 0, MR[1]), "translate", (0, 1, 0), 0.25, {}),
    "Selector": (None, SEL, "rotate", (0, 1, 0), 90.0, {"stops": {"safe": 0, "semi": 45, "auto": 90}}),
    "Sight": (None, (7.55, 0, RT), None, None, 0, {}),
    "Lens": ("Sight", tuple(LC), None, None, 0, {}),
}
MESHES = {"Round": "SM_Round_556", "Case": "SM_Case_556"}


def origin(k):
    return PARTS[k][1] if k in PARTS else {"Mag": MAG_O, "MagEmpty": MAG_O, "Follower": FOLLOW_O}.get(k, (0, 0, 0))


def follower_offsets():
    """残弾数ごとの送り板の下がり量 (cm)"""
    return [0.0] + [round(0.35 + RPITCH * i, 3) for i in range(30)]


def weapon_json():
    cm, ax, dr = P9.cm, P9.ue_axis, P9.ue_dir
    parts = []
    for k, (par, o, kind, a, m, ex) in PARTS.items():
        base = PARTS[par][1] if par else (0, 0, 0)
        parts.append({"name": k, "mesh": f"SM_C57_{k}", "parent": par, "attach": cm(o, base),
                      "motion": {"type": kind, "axis": ax(kind, a), "min": 0, "max": m, **ex} if kind else None})
    off = follower_offsets()
    return {
        "id": "C57", "display_ja": "C57 ブレイカー", "display_en": "C57 BREAKER", "action": "gas", "caliber": "5.56x45", "parts": parts,
        "points": {
            "muzzle": cm((XMZ, 0, BZ)), "muzzle_dir": [1.0, 0.0, 0.0], "eject": cm((10.8, -1.75, BZ)), "eject_dir": dr((-0.22, -0.88, 0.42)),
            "sight_rear": cm((4.35, 0, LC.z)), "sight_front": cm((XH1, 0, LC.z)), "reflex_center": cm(LC), "reflex_normal": [-1.0, 0.0, 0.0],
            "reflex_half_size": [round(LHW, 3), round(LHH, 3), 0.0], "support": cm((37.5, 0, HZ)), "foregrip": cm((25.4, 0, 6.0)), "rack": cm((-2.9, 0, BZ + 2.23)),
            "magwell": cm((MXC, 0, 2.3)), "magwell_dir": [0.0, 0.0, 1.0], "chamber": cm((XBF + R_L / 2, 0, BZ)), "trigger": cm((5.6, 0, 3.6)), "grip": [0.0, 0.0, 0.0],
            "stock": cm((XBT, 0, 6.0)), "sling": cm((-3.75, 2.3, BZ - 1.3))},
        "mag": {"mesh": "SM_C57_Mag", "mesh_empty": "SM_C57_MagEmpty", "capacity": 30, "seat": cm(MAG_O), "rounds": [cm(p, MAG_O) for p in round_slots()], "round_mesh": "SM_Round_556",
                "follower": {"mesh": "SM_C57_Follower", "attach": cm(FOLLOW_O, MAG_O), "axis": [0.0, 0.0, -1.0], "min": 0, "max": off[-1], "offset_by_count": off},
                "top": cm((MXC, 0, 8.7), MAG_O), "bottom": cm(mpt(MAG_BOT, 0, 0), MAG_O), "travel_in": 8.0},
        "round": {"mesh": "SM_Round_556", "case_mesh": "SM_Case_556"},
        "materials": {"MI_C57": "T_C57", "MI_C57Mag": "T_C57Mag", "MI_Ammo556": "T_Ammo556", "MI_ReflexGlass": "半透明。照準像は reflex_center を通り銃身と平行に見える"},
    }


def hulls(k):
    """手に取る・床に落ちる物だけに簡単な衝突形状を付ける"""
    o = origin(k)
    g = lambda ps: [tuple((a - b) * 0.01 for a, b in zip(p, o)) for p in ps]
    bxp = lambda x0, x1, y, z0, z1: [(x, s * y, z) for x in (x0, x1) for s in (1, -1) for z in (z0, z1)]
    if k == "Receiver":
        L = [bxp(-3.6, 17.4, 1.7, 5.0, 12.9), bxp(17.4, 47.5, 2.5, 6.9, 12.9), bxp(47.5, XMZ, 1.1, 8.6, 10.8), bxp(XBT, -12.0, 1.9, 5.5, 12.2), bxp(XBT, -20.0, 1.4, -0.4, 5.5),
             [(*axis_pt(t, f)[:1], s * 1.4, axis_pt(t, f)[1]) for t in (-7.2, 4.6) for f in (-2.4, 2.4) for s in (1, -1)], bxp(8.9, 17.2, 1.6, 2.1, 5.2)]
        return [ucx_hull("a", g(p), i) for i, p in enumerate(L)]
    if k in ("Mag", "MagEmpty"):
        return [ucx_hull("a", g([mpt(s, u, y) for s in ss for u in (-3.2, 3.2) for y in (-1.2, 1.2)]), i) for i, ss in enumerate(((-7.0, 1.0), (1.0, 6.0), (6.0, MAG_BOT)))]
    if k in ("Round", "Case"):
        x1 = 2.3 if k == "Round" else 1.5
        return [ucx_hull("a", g([(x, *p) for x, r in ((-R_L / 2, 0.47), (0.8, 0.45), (x1, 0.25)) for p in circle(r, 8)]))]
    return []


# ================================================================ 組み立てと書き出し
SM_ANGLE = 50


def finish(ob, name, flat=True):
    """m へ縮め、三角形化して部品名を付ける。flat=False は回転体だけの物 (円錐の法線を戻すとギザギザになる)"""
    ob.name = ob.data.name = name
    P9.to_m(ob)
    P9.triangulate(ob)
    # 広い平面の三角形なのに隅の法線が大きく倒れている所 (細片の多い角で起きる) は面法線へ戻す
    me = ob.data
    N = np.empty(len(me.loops) * 3, np.float32)
    me.corner_normals.foreach_get("vector", N)
    N, fixed = N.reshape(-1, 3), 0
    for p in me.polygons if flat else ():
        P = [me.vertices[i].co for i in p.vertices]
        long = max((P[i] - P[i - 1]).length for i in range(3))
        if 2 * p.area / max(long, 1e-9) < 0.0013:                              # 面取りの帯は対象外
            continue
        for li in p.loop_indices:
            if Vector(N[li]).dot(p.normal) < 0.93:
                N[li] = p.normal
                fixed += 1
    me.normals_split_custom_set([tuple(n) for n in N])
    if fixed:
        log(f"  {name}: 法線を直した隅 {fixed}")
    return ob


def build_all():
    build_body()
    log("組んだ三角形", {k: sum(tris(o) for o, _, _ in ps) for k, ps in PIECES.items()})
    body, lens_ob = [], None
    for part, ps in PIECES.items():
        obs = [o for o, _, _ in ps]
        for o in obs:
            if check_solid(o)[1]:
                clean(o, 1e-4)
            k = safe_tri(o)
            if k:
                log(f"  {part}/{o.name}: 割り直した面 {k}")
        n = cull(obs) if part != "Lens" else 0
        for (o, mk, _) in ps:
            sm(o, SM_ANGLE if part != "Lens" else 60)
            assign(o, M[mk])
        ob = finish(J(obs, part), part)
        log(f"{part}: 見えない面 -{n}  → {tris(ob)} tris")
        if part == "Lens":
            lay = ob.data.uv_layers.new(name="UVMap")
            for lp in ob.data.loops:
                c = ob.data.vertices[lp.vertex_index].co * 100 - LC
                lay.data[lp.index].uv = (0.5 - c.y / (2 * LHW), 0.5 + c.z / (2 * LHH))
            lens_ob = ob
        else:
            body.append(ob)
    fl, bolt = mag_floor()
    fo, sp = follower()
    mb = mag_body()
    log("弾倉", {k: (tris(o), check_solid(o)) for k, o in (("body", mb), ("floor", fl), ("follower", fo), ("spring", sp))})
    for o, m, a in ((mb, "mag", 40), (fl, "floor", 40), (bolt, "steel", 40), (fo, "orange", 40), (sp, "spring", 60)):
        safe_tri(o)
        sm(o, a)
        assign(o, M[m])
    st = mag_stack()
    sm(st, 60)
    assign(st, M["brass_w"])
    lo = bx(mag_x(-6.7) - 2.65, mag_x(-6.7) + 2.55, -0.90, 0.90, -7.35, -6.12)                      # 満装填の一番下に見える送り板
    sm(lo, 40)
    assign(lo, M["orange"])
    st = J([st, lo], "stack")
    mag = [finish(J([mb, fl, bolt]), "MagEmpty"), finish(st, "Stack"), finish(J([fo, sp]), "Follower")]
    ammo = []
    for k, fired in (("Round", False), ("Case", True)):
        ammo.append(finish(sm(cartridge(fired), 38), k, flat=False))
    sets = {"body": body, "mag": mag, "ammo": ammo}
    log("三角形", {k: sum(tris(o) for o in v) for k, v in sets.items()}, {o.name: (tris(o), check_solid(o)) for v in sets.values() for o in v})
    return sets, lens_ob


CFG = {"body": ("C57", "MI_C57", 4096), "mag": ("C57Mag", "MI_C57Mag", 2048), "ammo": ("Ammo556", "MI_Ammo556", 1024)}


ANG, MARGIN = 66.0, 0.0008


def unwrap(objs, seen, floor):
    """smart_project は材質の画像の縦横比で歪むことがあるので、展開の間だけ無地の材質にする"""
    keep = [list(o.data.materials) for o in objs]
    for o in objs:
        for i in range(len(o.data.materials)):
            o.data.materials[i] = flat_mat("TW_UV_DUMMY", (0.5, 0.5, 0.5))
    P9.atlas(objs, seen, low=0.28, floor=floor, margin=0.0018, angle=ANG)
    # 余白を仕上がりの比率で決め直して詰める (既定の SCALED は細片が多いと余白だけで面を使い切る)
    select_only(objs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.pack_islands(rotate=True, margin_method="FRACTION", margin=MARGIN, shape_method="CONCAVE")
    bpy.ops.object.mode_set(mode="OBJECT")
    for o, ms in zip(objs, keep):
        for i, m in enumerate(ms):
            o.data.materials[i] = m


def uv_mask(objs, size):
    """UV が覆う画素 (画素の中心が三角形の内側)。上下は画像の並び (上が v=1)"""
    m = np.zeros((size, size), bool)
    for o in objs:
        me = o.data
        uv = np.empty(len(me.loops) * 2, np.float64)
        me.uv_layers.active.uv.foreach_get("vector", uv)
        me.calc_loop_triangles()
        tl = np.empty(len(me.loop_triangles) * 3, np.int32)
        me.loop_triangles.foreach_get("loops", tl)
        for q in uv.reshape(-1, 2)[tl].reshape(-1, 3, 2) * size - 0.5:
            x0, y0 = np.maximum(np.ceil(q.min(0)), 0).astype(int)
            x1, y1 = np.minimum(np.floor(q.max(0)), size - 1).astype(int)
            if x1 < x0 or y1 < y0:
                continue
            X, Y = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
            e = [(q[i][0] - q[i - 1][0]) * (Y - q[i - 1][1]) - (q[i][1] - q[i - 1][1]) * (X - q[i - 1][0]) for i in range(3)]
            k = np.minimum.reduce(e) >= 1e-3
            m[y0:y1 + 1, x0:x1 + 1] |= k | (np.maximum.reduce(e) <= -1e-3)
    return m[::-1]


def bake_set(objs, tex, size, samples, out_dir):
    """P9.bake_set と同じ並べ方で焼くが、余白は最後に自分で塗る。
    部品ごとの焼き込みに余白を任せると、後から焼いた部品の余白が先の部品の島へはみ出して色が付く"""
    from PIL import Image
    from scipy.ndimage import distance_transform_edt
    for i, o in enumerate(objs):
        o.location = (0, i * 1.0, 0)
    bpy.context.view_layer.update()
    fs = bake_atlas(objs, tex, size, samples, ao_dist=0.012, out_dir=out_dir, margin=0)
    for o in objs:
        o.location = (0, 0, 0)
    bpy.context.view_layer.update()
    ix = distance_transform_edt(~uv_mask(objs, size), return_distances=False, return_indices=True)
    for f in fs.values():
        a = np.asarray(Image.open(f).convert("RGB"))
        Image.fromarray(a[ix[0], ix[1]]).save(f.with_suffix(".jpg"), quality=95, subsampling=0)
        f.unlink()


def export_all(sets, lens_ob):
    E = {o.name: o for v in sets.values() for o in v}
    E["Mag"] = J([dup(E["MagEmpty"], "Mag"), dup(E["Stack"])], "Mag")
    E["Lens"] = lens_ob
    del E["Stack"]
    for k, o in E.items():
        o.name = k
        set_pivot(o, [c * 0.01 for c in origin(k)])
    return E


def write_fbx(E):
    for k, o in E.items():
        n = MESHES.get(k, f"SM_C57_{k}")
        col = hulls(k)
        i = export_fbx(o, n, collisions=col)
        for c in col:
            bpy.data.objects.remove(c)
        chk = [r for r in reimport_check(n) if not r["name"].startswith("UCX")][0]
        log(f"{n:22s} tris {i['tris']:5d} size {i['size_cm']} reimport {[round(v * 100, 2) for v in chk['size_m']]} uv {chk['uv']} slots {chk['slots']} col {i['collisions']}")


# ================================================================ 検品シート (焼いた材質 + JSON から組んだ姿勢)
def from_json(pose=None, rounds=30, chamber=True, mag=True, hide=()):
    D = json.loads((DATA / "weapons" / "C57.json").read_text(encoding="utf-8"))
    pose = pose or {}
    bl = lambda p: Vector((p[0], -p[1], p[2])) * 0.01
    W, out = {}, []

    def show(src, m):
        o = bpy.data.objects.new("view_" + src, bpy.data.objects[src].data)
        link(o).matrix_world = m
        out.append(o)
    for p in D["parts"]:
        m, mo = Matrix.Translation(bl(p["attach"])), p["motion"]
        if mo and p["name"] in pose:
            v, a = pose[p["name"]] * mo["max"], mo["axis"]
            m = Matrix.Translation(bl(a) * v) @ m if mo["type"] == "translate" else m @ Matrix.Rotation(math.radians(v), 4, Vector((-a[0], a[1], -a[2])))
        W[p["name"]] = m = (W[p["parent"]] if p["parent"] else Matrix.Identity(4)) @ m
        if p["name"] not in hide:
            show(p["name"], m)
    g = D["mag"]
    if mag:
        d = Matrix.Translation(-bl(D["points"]["magwell_dir"]) * pose.get("MagOut", 0.0)) @ Matrix.Translation(bl(g["seat"]))
        show("Mag" if rounds > 0 else "MagEmpty", d)
        for r in g["rounds"][:min(rounds, 3)]:
            show("Round", d @ Matrix.Translation(bl(r)))
        if rounds < 2:
            f = g["follower"]
            show("Follower", d @ Matrix.Translation(bl(f["attach"]) + bl(f["axis"]) * f["offset_by_count"][rounds]))
    if chamber:
        show("Round", Matrix.Translation(bl(D["points"]["chamber"])))
    bpy.context.view_layer.update()
    return out


def clear_views():
    for o in [o for o in bpy.data.objects if o.name.startswith("view_")]:
        bpy.data.objects.remove(o)


def shots(objs, tag, jobs, res=(900, 600), samples=20, lens=70, exposure=0.7):
    """jobs = {名前: (注視点 cm, 方向, 画面幅 cm)}"""
    for o in bpy.data.objects:
        if o.type == "MESH":
            o.hide_render = o not in objs
    studio(objs, "x", views=())
    bpy.context.scene.view_settings.exposure = exposure
    out = []
    for k, (tg, d, w) in jobs.items():
        d, tg = Vector(d).normalized(), Vector(tg) * 0.01
        dist = w * 0.01 * lens / 36.0
        camera(tg + d * dist, tg, lens, clip=(dist * 0.02, dist * 60))
        out.append(render(PREVIEW / f"{tag}_{k}.png", samples, res))
    return out


def sheets(which="ABCD", samples=20):
    out = []
    c = (15.4, 0, 7.5)
    if "A" in which:
        g = from_json()
        r = shots(g, "A", {"side": (c, (0, -1, 0.05), 90), "side2": (c, (0, 1, 0.05), 90), "hero": ((14, 0, 6), (0.75, -1, 0.35), 74), "hero2": ((12, 0, 6), (-0.8, 1, 0.45), 72)}, (1000, 460), samples)
        out.append(contact(r, "sheet_A_overall.png", 1, 1000))
        clear_views()
    if "B" in which:
        g = from_json()
        r = shots(g, "B", {"recR": ((8, -1.5, 8), (0.2, -1, 0.2), 23), "recL": ((9, 1.5, 7.5), (0.1, 1, 0.2), 23), "fpv": ((9, 0, 12), (-1, 0.30, 0.55), 26), "hg": ((27, 0, 9), (0.3, -1, 0.35), 26),
                           "muz": ((50, 0, 9.6), (0.6, -1, 0.35), 19), "sel": ((3.2, 1.2, 6.4), (0.05, 1, 0.1), 9)}, (900, 600), samples)
        out.append(contact(r, "sheet_B_close.png", 2, 1400))
        clear_views()
    if "C" in which:
        full = {k: 1.0 for k, v in PARTS.items() if v[2]}
        g = from_json({**full, "MagOut": 6.0}, 29, False)
        r = shots(g, "C", {"allR": ((7, 0, 6), (0.15, -1, 0.15), 40), "allL": ((7, 0, 6), (-0.15, 1, 0.25), 40), "port": ((12, -1.5, 9.4), (0.3, -1, 0.35), 12)}, (900, 600), samples)
        clear_views()
        g = from_json({"BoltCarrier": 8.6 / 9.2, "BoltCatch": 1.0, "DustCover": 1.0, "Selector": 0.5}, 0, False)
        r += shots(g, "C2", {"lock": ((12, -1.2, 9.2), (0.25, -1, 0.75), 11)}, (900, 600), samples)
        out.append(contact(r, "sheet_C_poses.png", 2, 1400))
        clear_views()
    if "D" in which:
        g = from_json()
        r = shots(g, "D", {"stock": ((-17, 0, 6), (-0.6, -1, 0.3), 27), "rear": ((-2, 0, 9), (-0.8, 0.8, 0.45), 16), "sight": ((7.5, 0, 15), (-0.75, 0.55, 0.35), 12), "eye": ((9.5, 0, 16.4), (-1, 0, 0.02), 9)}, (900, 600), samples)
        clear_views()
        g = [o for o in from_json(None, 30, False) if o.name.split(".")[0] in ("view_Mag", "view_Round")]
        r += shots(g, "D2", {"mag": ((13.6, 0, 0), (-0.55, -1, 0.35), 25)}, (900, 600), samples)
        clear_views()
        rd = [bpy.data.objects.new("view_" + k, bpy.data.objects[k].data) for k in ("Round", "Case")]
        for o, p, a in zip(rd, ((0.002, 0, 0), (-0.006, 0.018, 0)), (24, -146)):
            link(o).matrix_world = Matrix.Translation(p) @ Matrix.Rotation(math.radians(a), 4, "Z")
        bpy.context.view_layer.update()
        r += shots(rd, "D3", {"ammo": ((-0.2, 0.8, 0), (-0.5, -1, 0.6), 7.5)}, (900, 600), samples)
        out.append(contact(r, "sheet_D_details.png", 2, 1400))
        clear_views()
    return out


# ================================================================ 本体
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--only", choices=list(CFG))
    ap.add_argument("--no-bake", action="store_true")
    ap.add_argument("--no-shots", action="store_true")
    ap.add_argument("--no-export", action="store_true")
    ap.add_argument("--sheets", default="ABCD")
    ap.add_argument("--samples", type=int, default=8)
    a = ap.parse_args()
    reset(57)
    materials()
    sets, lens_ob = build_all()
    out = TEX
    if a.preview:
        import twlib.mats as tm
        out = tm.TEX = PREVIEW / "tex"
        out.mkdir(parents=True, exist_ok=True)
    still = P9.seen_fraction(sets["body"] + sets["mag"][:1])
    solo = P9.seen_fraction(sets["mag"])
    alone = {o.name: P9.seen_fraction([o])[o.name] for o in sets["body"]}
    for k, objs in sets.items():
        tex, slot, size = CFG[k]
        size = size // 2 if a.preview else size
        # 動く部品の外側は、動いた時に見えるので単独の見え方と平均する
        seen = {n: np.maximum(still[n], alone[n] * {"BoltCarrier": 0.22, "ChargingHandle": 0.45}.get(n, 0.7)) for n in alone} if k == "body" else solo if k == "mag" else {o.name: np.ones(len(o.data.polygons)) for o in objs}
        unwrap(objs, seen, {"Selector": 0.9, "Sight": 0.6, "Follower": 0.6})
        log(f"{tex}: {texel_density(objs, size):.1f} px/cm (平均)")
        if not a.no_bake and a.only in (None, k):
            bake_set(objs, tex, size, 3 if a.preview else a.samples, out)
            log(f"{tex}: ベイク完了 {size}")
        if find_tex(f"T_{tex}_BC") or a.preview:
            P9.dress(objs, tex, slot)
        else:                                                                  # まだ焼いていない組は灰色で通す
            for o in objs:
                assign(o, flat_mat(slot, (0.1, 0.1, 0.11), 0.5, 1.0))
    E = export_all(sets, lens_ob)
    if not a.preview or not (DATA / "weapons" / "C57.json").exists():
        write_json("weapons/C57.json", weapon_json())
    if not a.preview and not a.no_export:
        write_fbx(E)
        log("FBX / JSON")
    if not a.no_shots:
        for p in sheets(a.sheets, 14 if a.preview else 24):
            log(str(p))


if __name__ == "__main__":
    main()
