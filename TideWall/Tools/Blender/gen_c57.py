"""C57 BREAKER (C57 ブレイカー) — 5.56x45 mm ガス圧作動カービン・30連弾倉・実包

  python gen_c57.py                全工程 (形状 → UV → ベイク → FBX / JSON → 検品シート)
  python gen_c57.py --preview      低解像度で一巡。書き出しなし
  python gen_c57.py --only NAME    body / mag / ammo、または SM_ 名を含む組だけ処理する
  python gen_c57.py --clay         材質なしの形状確認だけ

形状は cm・武器座標 (原点 O = 中指が巻く握把中心 / +X 銃口 / +Z 上 / +Y 左) で組み、UV の前に m へ縮める。
可動部は 1 部品 1 オブジェクト。静止位置で組んでから set_pivot で軸へ原点を移す。
"""
import argparse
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
        c = rings_prism(disc(0, 0, 0.53, 16), [(2.12, 0), (2.47, 0), (2.47, -0.09), (2.0, -0.09)], f, "qd")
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
            cs.append(rings_prism(wave_slot(2.0, 0.62, 0.13, 6, 3), [(-0.75, 0), (-0.06, 0), (0.12, 0.18)], fm, "v"))
    sub(f, *cs)
    sub(f, thru(rounded([(-24.0, 3.4), (-23.35, 3.4), (-23.35, 6.4), (-24.0, 6.4)], 0.3, 3), -0.95, 0.95, "XZ", 0.08))
    return f


def stock_hw():
    lev = prism(rounded([(-13.0, 6.62), (-13.55, 5.62), (-17.0, 5.35), (-17.35, 5.75), (-16.4, 6.15), (-14.4, 6.75)], 0.18, 3), -0.62, 0.62, "XZ", c=0.08)
    pin = cyl(0.17, 2.02, (-14.0, 0, 6.55), "Y", 12, chamfer=0.03)
    q = []
    for s in (1, -1):
        c = rings_prism(disc(-24.0, 8.4, 0.52, 16), [(0.7, 0), (0.98, 0), (0.98, -0.09), (0.5, -0.09)], lambda u, v, d, s=s: (u, s * d, v), "qd")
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
    p = curve([(1.30, 6.62), (1.50, 7.1), (1.74, 7.55), (1.93, 7.95), (1.93, 8.5)], 0.3, 2)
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
    for s, L in ((1, 2.15), (-1, 1.55)):
        o = [(-0.86, -0.13), (-0.62, -0.42), (0.0, -0.50), (0.45, -0.40), (L - 0.12, -0.26), (L, -0.12), (L, 0.16), (L - 0.12, 0.28), (0.45, 0.40), (0.0, 0.50),
             (-0.62, 0.42), (-0.86, 0.13)]
        o = rounded([(SEL[0] + a, SEL[2] + b) for a, b in o], 0.1, 2)
        l = prism(o, s * 1.25, s * 1.55, "XZ", ca=0, cb=0.06)
        sub(l, *[prism([(SEL[0] + L - 0.98 + i * 0.2, SEL[2] - 0.6), (SEL[0] + L - 0.90 + i * 0.2, SEL[2] - 0.6), (SEL[0] + L - 0.90 + i * 0.2, SEL[2] + 0.6),
                         (SEL[0] + L - 0.98 + i * 0.2, SEL[2] + 0.6)], s * 1.50, s * 1.7, "XZ") for i in range(4)])
        out.append(l)
        out.append(dome((SEL[0], s * 1.55, SEL[2]), (0, s, 0), 0.24, 0.05, seg=12, dish=0.05))
    out.append(cyl(0.40, 2.6, SEL, "Y", 16))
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
    sub(b, prism(rounded([(6.15, zt - 0.62), (8.4, zt - 0.40), (8.9, zt + 0.12), (8.9, zt + 0.4), (6.15, zt + 0.4)], 0.05, 1), -0.95, 0.95, "XZ"))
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


CLAY = {"al_up": ((0.10, 0.105, 0.115), 0.42, 1), "al_low": ((0.085, 0.088, 0.095), 0.45, 1), "al_hg": ((0.10, 0.104, 0.11), 0.42, 1),
        "al_tube": ((0.09, 0.09, 0.10), 0.4, 1), "al_ch": ((0.07, 0.07, 0.075), 0.4, 1), "al_sight": ((0.05, 0.05, 0.055), 0.5, 1),
        "nitride": ((0.055, 0.055, 0.06), 0.4, 1), "steel": ((0.11, 0.11, 0.115), 0.5, 1), "steel_in": ((0.3, 0.3, 0.3), 0.4, 1),
        "steel_bolt": ((0.45, 0.45, 0.44), 0.3, 1), "steel_dc": ((0.10, 0.10, 0.105), 0.5, 1), "steel_tr": ((0.5, 0.5, 0.5), 0.3, 1),
        "stainless": ((0.58, 0.57, 0.55), 0.35, 1), "chrome": ((0.55, 0.55, 0.54), 0.28, 1), "poly": ((0.025, 0.025, 0.026), 0.55, 0),
        "poly_grip": ((0.028, 0.028, 0.03), 0.55, 0), "poly_fg": ((0.028, 0.028, 0.03), 0.55, 0), "poly_stock": ((0.028, 0.028, 0.03), 0.55, 0),
        "rubber": ((0.016, 0.016, 0.016), 0.8, 0), "cord": ((0.30, 0.05, 0.03), 0.9, 0), "led": ((0.6, 0.05, 0.03), 0.3, 0), "glass": ((0.2, 0.3, 0.35), 0.05, 1)}


def clay():
    for part, ps in PIECES.items():
        for ob, mk, _ in ps:
            c, r, m = CLAY.get(mk, ((0.5, 0.1, 0.5), 0.5, 0))
            assign(ob, flat_mat("clay_" + mk, c, r, m))


def to_m(obs):
    for o in obs:
        move(o, scale=(0.01, 0.01, 0.01))
    bpy.context.view_layer.update()


def report():
    tot = 0
    for part, ps in PIECES.items():
        n = sum(tris(o) for o, _, _ in ps)
        tot += n
        log(f"{part:16s} {n:6d} tris")
        for ob, mk, _ in ps:
            nm, dg = check_solid(ob)
            if tris(ob) > 500 or nm or dg:
                log(f"      {ob.name:16s} {mk:10s} {tris(ob):6d}  nm {nm} dg {dg}")
    log("total", tot)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--only", default="")
    ap.add_argument("--clay", action="store_true")
    A = ap.parse_args()
    reset(57)
    build_body()
    report()
    clay()
    obs = [o for ps in PIECES.values() for o, _, _ in ps]
    to_m(obs)
    r = studio(obs, "clay", ("side", "hero"), res=(1400, 560), samples=16, lens=85)
    contact(r, "clay_sheet.png", cols=1, width=1400)
    log("done")
