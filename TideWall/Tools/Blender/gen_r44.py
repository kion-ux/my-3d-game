"""R44 ANCHOR (R44 アンカー) .44 マグナム 6 連発ダブルアクション・リボルバー

  python gen_r44.py                全出力を作り直す
  python gen_r44.py --preview      低解像度の確認だけ(書き出しなし)
  python gen_r44.py --only ammo    r44 / ammo のどちらかだけ

形状はすべてセンチメートルで組み、最後に 0.01 倍してメートルにする。
武器原点 O = 中指が巻くグリップ中心。+X 銃口 / +Y 左 / +Z 上。
"""
import argparse
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bpy  # noqa: E402
import bmesh  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

from twlib import *  # noqa: E402,F401,F403
from twlib import geo, mats  # noqa: E402

CM = 0.01
TAU = math.tau

# ================================================================ 形状の補助


def rrect(hu, hv, r, n=5):
    """角丸長方形の点列 (反時計回り)。n = 1 隅あたりの分割"""
    r = min(r, hu - 1e-4, hv - 1e-4)
    out = []
    for cu, cv, a0 in ((hu - r, hv - r, 0), (r - hu, hv - r, 90), (r - hu, r - hv, 180), (hu - r, r - hv, 270)):
        for k in range(n + 1):
            a = math.radians(a0 + 90 * k / n)
            out.append((cu + r * math.cos(a), cv + r * math.sin(a)))
    return out


def loft(rings, name="loft", mat=None, caps=(True, True)):
    """同じ点数の輪を順に張ってソリッドにする"""
    bm = bmesh.new()
    rv = [[bm.verts.new(p) for p in r] for r in rings]
    n = len(rv[0])
    for a, b in zip(rv[:-1], rv[1:]):
        for i in range(n):
            j = (i + 1) % n
            bm.faces.new((a[i], a[j], b[j], b[i]))
    if caps[0]:
        bm.faces.new(rv[0])
    if caps[1]:
        bm.faces.new(rv[-1])
    return from_bmesh(name, bm, mat)


def spline(pts, n=6, closed=False):
    """制御点を通る滑らかな曲線 (向心 Catmull-Rom)。1 区間 n 分割"""
    P = [Vector(p) for p in pts]
    m = len(P)
    out = []
    for i in range(m if closed else m - 1):
        p1, p2 = P[i], P[(i + 1) % m]
        p0 = P[i - 1] if (i > 0 or closed) else p1 * 2 - p2
        p3 = P[(i + 2) % m] if (i + 2 < m or closed) else p2 * 2 - p1
        t0 = 0.0
        t1 = t0 + max((p1 - p0).length, 1e-9) ** 0.5
        t2 = t1 + max((p2 - p1).length, 1e-9) ** 0.5
        t3 = t2 + max((p3 - p2).length, 1e-9) ** 0.5
        for k in range(n):
            t = t1 + (t2 - t1) * k / n
            a1 = p0 * ((t1 - t) / (t1 - t0)) + p1 * ((t - t0) / (t1 - t0))
            a2 = p1 * ((t2 - t) / (t2 - t1)) + p2 * ((t - t1) / (t2 - t1))
            a3 = p2 * ((t3 - t) / (t3 - t2)) + p3 * ((t - t2) / (t3 - t2))
            b1 = a1 * ((t2 - t) / (t2 - t0)) + a2 * ((t - t0) / (t2 - t0))
            b2 = a2 * ((t3 - t) / (t3 - t1)) + a3 * ((t - t1) / (t3 - t1))
            out.append(b1 * ((t2 - t) / (t2 - t1)) + b2 * ((t - t1) / (t2 - t1)))
    if not closed:
        out.append(P[-1])
    return out


def lerp_table(x, table):
    """[(x, 値)] の線形補間 (smoothstep なし)"""
    if x <= table[0][0]:
        return table[0][1]
    for (x0, y0), (x1, y1) in zip(table[:-1], table[1:]):
        if x <= x1:
            return y0 + (y1 - y0) * (x - x0) / (x1 - x0)
    return table[-1][1]


def bool_(target, cutters, op="DIFFERENCE", solver="MANIFOLD", eps=2e-5):
    """材質を引き継ぐブーリアン。切り口は刃側の材質になる (cm 単位で使う)"""
    cutters = [c for c in (cutters if isinstance(cutters, (list, tuple)) else [cutters]) if c is not None]
    for c in cutters:
        m = target.modifiers.new("b", "BOOLEAN")
        m.operation, m.solver, m.object, m.material_mode = op, solver, c, "TRANSFER"
    apply_all(target)
    for c in cutters:
        me = c.data
        bpy.data.objects.remove(c)
        if me.users == 0:
            bpy.data.meshes.remove(me)
    clean(target, eps)
    if target.data.has_custom_normals:
        select_only([target])
        bpy.ops.mesh.customdata_custom_splitnormals_clear()
    return target


def bevel_sel(ob, width, seg=2, pred=None, angle=25.0, profile=0.5):
    """条件 pred(x, y, z) を満たす稜線だけを面取りする"""
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    lim = math.radians(angle)
    es = []
    for e in bm.edges:
        if e.is_manifold and e.calc_face_angle(0.0) > lim:
            c = (e.verts[0].co + e.verts[1].co) / 2
            if pred is None or pred(c.x, c.y, c.z):
                es.append(e)
    bmesh.ops.bevel(bm, geom=es, offset=width, offset_type="OFFSET", segments=seg, profile=profile, affect="EDGES",
                    clamp_overlap=True, loop_slide=True, miter_outer="ARC", miter_inner="SHARP")
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-5)
    bmesh.ops.dissolve_degenerate(bm, edges=bm.edges, dist=1e-5)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(ob.data)
    bm.free()
    ob.data.update()
    return ob


def trim(ob, axis, value, keep_less=True, mat=None):
    """平面で切り落とす"""
    s = 60.0
    c = [0.0, 0.0, 0.0]
    c[axis] = value + (s / 2 if keep_less else -s / 2)
    return bool_(ob, box((s, s, s), c, mat=mat))


def to_m(ob, name=None, angle=35.0):
    """cm → m にして法線を整える"""
    ob.data.transform(Matrix.Scale(CM, 4))
    clean(ob, 2e-7)
    if name:
        ob.name = ob.data.name = name
    return smooth(ob, angle)


def inset(pts, d):
    """輪郭を内側へ d だけ寄せる (角は留め継ぎ)。d は数値か点ごとの配列"""
    P = [Vector((p[0], p[1])) for p in pts]
    n = len(P)
    area = sum(P[i].x * P[(i + 1) % n].y - P[(i + 1) % n].x * P[i].y for i in range(n))
    sg = 1.0 if area > 0 else -1.0
    out = []
    for i in range(n):
        a, b = (P[i] - P[i - 1]), (P[(i + 1) % n] - P[i])
        a, b = (a.normalized() if a.length > 1e-9 else b.normalized()), (b.normalized() if b.length > 1e-9 else a.normalized())
        na, nb = Vector((-a.y, a.x)) * sg, Vector((-b.y, b.x)) * sg
        m = na + nb
        m = m / max(m.dot(m) / 2, 0.35)
        di = d[i] if isinstance(d, (list, tuple)) else d
        out.append((P[i].x + m.x * di, P[i].y + m.y * di))
    return out


def pillow(outline, hw, r, seg=2, name="pillow", mat=None, y0=0.0, r2=None):
    """側面輪郭 (x, z) を厚み 2*hw で押し出し、外周を半径 r で丸めた板。r は点ごとでもよい。r2 は -Y 側の半径"""
    n = len(outline)
    ra = list(r) if isinstance(r, (list, tuple)) else [r] * n
    rb = ra if r2 is None else (list(r2) if isinstance(r2, (list, tuple)) else [r2] * n)
    rings = []
    for sg, rr in ((-1, rb), (1, ra)):
        lv = []
        for k in range(seg + 1):
            a = math.pi / 2 * (1 - k / seg)
            o = inset(outline, [q * (1 - math.cos(a)) for q in rr])
            lv.append([(o[i][0], y0 + sg * (hw - rr[i] * (1 - math.sin(a))), o[i][1]) for i in range(n)])
        rings += lv if sg < 0 else lv[::-1]
    ob = loft(rings, name, mat)
    return clean(ob, 2e-5)


def drill(p, r, axis="Y", length=8.0, seg=20, mat=None):
    return cyl(r, length, p, axis, seg, "drill", mat)


def yz_prism(outline, x0, x1, name="yz", mat=None):
    """(y, z) 輪郭を x0..x1 に押し出す"""
    return plate(outline, x1 - x0, (x0 + x1) / 2, name=name, mat=mat, plane="YZ")


# ================================================================ 材質の補助
class K:
    """G に足す小道具。座標はすべてオブジェクト座標 (メートル)"""

    def __init__(self, g):
        self.g = g
        tc = g.node("ShaderNodeTexCoord")
        self.p = tc.outputs["Object"]
        sp = g.node("ShaderNodeSeparateXYZ")
        g.put(sp.inputs[0], self.p)
        self.x, self.y, self.z = sp.outputs[0], sp.outputs[1], sp.outputs[2]
        ge = g.node("ShaderNodeNewGeometry")
        sn = g.node("ShaderNodeSeparateXYZ")
        g.put(sn.inputs[0], ge.outputs["Normal"])
        self.nx, self.ny, self.nz = sn.outputs[0], sn.outputs[1], sn.outputs[2]

    def vec(self, a, b, c=0.0):
        n = self.g.node("ShaderNodeCombineXYZ")
        for i, v in enumerate((a, b, c)):
            self.g.put(n.inputs[i], v)
        return n.outputs[0]

    def dot(self, axis, origin=(0, 0, 0)):
        """軸への射影 (原点差し引き済み)"""
        a = Vector(axis)
        n = self.g.node("ShaderNodeVectorMath", operation="DOT_PRODUCT")
        self.g.put(n.inputs[0], self.p)
        self.g.put(n.inputs[1], tuple(a))
        return self.g.sub(n.outputs["Value"], a.dot(Vector(origin)))

    def hyp(self, a, b):
        return self.g.math("SQRT", self.g.add(self.g.mul(a, a), self.g.mul(b, b)))

    def abs(self, a):
        return self.g.math("ABSOLUTE", a)

    def band(self, v, lo, hi, soft):
        """lo..hi で 1、外側 soft で 0"""
        g = self.g
        return g.mul(g.ramp(v, lo - soft, lo), g.ramp(v, hi, hi + soft, 1.0, 0.0))

    def tri(self, v, period):
        """三角波 0..1 (山が 1)"""
        g = self.g
        f = g.math("FRACT", g.math("DIVIDE", v, period))
        return g.sub(1.0, g.mul(self.abs(g.sub(f, 0.5)), 2.0))

    def screen(self, *ms):
        g = self.g
        r = g.inv(ms[0])
        for m in ms[1:]:
            r = g.mul(r, g.inv(m))
        return g.inv(r)


def stamp_img(name, w, h, draw, ss=2):
    """白=1 のマスク画像を描く。draw(ImageDraw, 倍率) は w x h の座標で描く"""
    from PIL import Image, ImageDraw
    im = Image.new("L", (w * ss, h * ss), 0)
    draw(ImageDraw.Draw(im), ss)
    im = im.resize((w, h), Image.LANCZOS)
    p = PREVIEW / "stamps" / f"{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(p)
    return p


def draw_mark(d, cx, cy, r, w, fill=255):
    """ハウスマーク: 角形の水門枠の下に三段の波。r = 半分の大きさ (px)"""
    q = 0.62 * r
    top, bot = cy - 0.98 * r, cy + 0.10 * r
    d.rectangle([cx - q, top, cx - q + w, bot], fill=fill)                    # 門柱
    d.rectangle([cx + q - w, top, cx + q, bot], fill=fill)
    d.rectangle([cx - q - w * 0.55, top, cx + q + w * 0.55, top + w], fill=fill)   # 笠木
    d.rectangle([cx - w * 0.38, top, cx + w * 0.38, cy - 0.30 * r], fill=fill)     # 巻上げ棒
    d.rectangle([cx - q + w * 1.6, cy - 0.40 * r, cx + q - w * 1.6, cy - 0.40 * r + w * 1.5], fill=fill)   # 扉体
    for i in range(3):
        y0 = cy + (0.34 + i * 0.29) * r
        pts = [(cx - r * 0.98 + 1.96 * r * k / 60, y0 + 0.085 * r * math.sin(TAU * 2.0 * k / 60)) for k in range(61)]
        d.line(pts, fill=fill, width=max(1, int(w * 0.82)), joint="curve")
        for e in (pts[0], pts[-1]):
            d.ellipse([e[0] - w * 0.4, e[1] - w * 0.4, e[0] + w * 0.4, e[1] + w * 0.4], fill=fill)


def mark_img(name="mark", px=512):
    return stamp_img(name, px, px, lambda d, k: draw_mark(d, px * k / 2, px * k * 0.5, px * k * 0.44, px * k * 0.075))


# ================================================================ R44 主要寸法 (cm)
BORE_Z, CYL_Z, R_CH, CYL_R = 9.12, 7.74, 1.38, 2.15      # 銃身軸 / シリンダー軸 / 薬室円 / シリンダー半径
X_BREECH, X_CYL0, X_CYL1 = 4.25, 4.42, 8.74              # 閉鎖面 / シリンダー後端・前端
X_FC, X_WIN1, X_FRONT, X_MUZ = 8.76, 9.20, 10.65, 23.76  # 銃身後端 / 窓の前壁 / フレーム前面 / 銃口 (銃身長 15.0)
FW = 0.82                                                # フレーム半幅
Z_TOP = 10.65                                            # 上桟の上面
Z_SIGHT = 11.45                                          # 照準線
CRANE_P = (0.25, 5.06)                                   # クレーン回転軸 (y, z)
HAM_P = (1.85, 5.95)                                     # 撃鉄軸 (x, z)
TRG_P = (4.75, 5.08)                                     # 引き金軸 (x, z)
AX_U, AX_S = Vector((0.951, 0, -0.309)), Vector((0.309, 0, 0.951))   # グリップ断面の前方向 / グリップ軸(上向き)


def gp(u, s, y=0.0):
    """グリップ座標 (前後 u, 軸方向 s, 左右 y) → 武器座標"""
    p = AX_U * u + AX_S * s
    return Vector((p.x, y, p.z))


def back_u(s):
    """背面線の u。標準 -2.5 からの差は手の当たる範囲で 1 mm 以内、踵だけ張り出す"""
    return -2.5 - lerp_table(s, [(-6.9, 0.62), (-6.2, 0.30), (-5.3, 0.08), (-4.2, 0.0), (0, 0.03), (2.2, 0.0), (3.2, -0.06)])


def ngeo(name, col, rough=0.45, metal=0.0):
    return flat_mat("PV_" + name, col, rough, metal)


# ================================================================ フレームと銃身
def _xz(pts, n):
    return [(p.x, p.z) for p in spline(pts, n)]


def frame_blank(mat):
    """外周を丸めた鍛造素材。クレーンもここから切り出すので合わせ目の外形が揃う"""
    rear = _xz([gp(back_u(1.6), 1.6), gp(back_u(2.8), 2.8), (-1.27, 0, 4.22), (-1.40, 0, 4.90), (-1.78, 0, 5.42)], 3)
    hump = _xz([(-1.90, 0, 5.74), (-1.62, 0, 6.10), (-0.75, 0, 6.50), (0.50, 0, 7.00), (1.50, 0, 7.66),
                (2.08, 0, 8.50), (2.30, 0, 9.35), (2.42, 0, 10.05)], 3)
    lower = rounded([(12.0, 5.95), (10.65, 5.95), (10.36, 5.12), (9.72, 4.62), (8.9, 4.36), (8.3, 4.62), (4.30, 4.62),
                     (3.92, 3.7), (3.62, 2.75), (3.05, 2.05), (1.9, 1.35), (-1.0, 1.6)],
                    [0, 0, 0.5, 0.6, 0.4, 0.4, 0.5, 0.8, 0.6, 0.3, 0, 0], 3)
    out = [(2.42, Z_TOP), (12.0, Z_TOP)] + lower + rear + hump
    rr = [0.0 if (z < 4.7 and 3.2 < x < 8.6) or (z < 2.2 and x > -0.5) else (0.16 if z > 10.6 else 0.21) for x, z in out]
    rr = [lerp_table(z, [(1.8, 0.52), (3.6, 0.21)]) if x < -1.0 and z < 3.6 else r for (x, z), r in zip(out, rr)]   # 木部の下へ潜る
    return pillow(out, FW, rr, 2, "frame", mat)


def crane_outline(c=0.0):
    """クレーン腕の断面 (y, z)。c は逃げ"""
    py, pz = CRANE_P
    r = 0.57 + c
    pts = [(py + r * math.cos(a), pz + r * math.sin(a)) for a in np.linspace(math.pi, TAU, 13)[:-1]]
    pts += [(FW + 0.3, pz)]                                                 # 左は側面まで貫通
    R = 1.02 - c                                                            # 上端は銃身の座に沿う
    top = [(y, BORE_Z - math.sqrt(R * R - y * y)) for y in np.linspace(0.86, -0.10, 9)]
    pts += [(FW + 0.3, top[0][1])] + top
    rb = 0.53 + c                                                           # 主軸のボス
    pts += [(rb * math.cos(a), CYL_Z + rb * math.sin(a)) for a in np.linspace(math.radians(140), math.radians(238), 7)]
    pts += [(-0.20 - c, 6.7), (-0.20 - c, 5.9)]
    return pts


def barrel_profile(tube_r=0.92, lug_w=0.66, lug_z=6.85, s=0.0):
    """銃身断面 (y, z)。s は端部の面取り量"""
    rt, rw = 0.42 - s, 0.29 - s
    zt = Z_TOP - s
    R = tube_r - s
    lw, lz = lug_w - s, lug_z + s
    half = [(rt - 0.06, zt), (rt, zt - 0.06), (rt, 10.40), (rt - 0.03, 10.37), (rw, 10.36)]
    a0 = math.asin(rw / R)
    a1 = math.pi - math.asin(lw / R)
    half += [(R * math.sin(a), BORE_Z + R * math.cos(a)) for a in np.linspace(a0, a1, 14)]
    r = 0.36
    half += [(lw, 8.2), (lw, 7.6)] + [(lw - r + r * math.cos(a), lz + r - r * math.sin(a)) for a in np.linspace(0, math.pi / 2, 5)]
    return half + [(-y, z) for y, z in reversed(half)]


def build_barrel(st, dark):
    """放熱リブ・全長アンダーラグ・舳先形の先端"""
    rings = []
    for x, s in ((X_FRONT - 0.12, 0.05), (X_FRONT + 0.004, 0.05), (X_FRONT + 0.05, 0.0), (X_MUZ - 0.45, 0.0)):
        rings.append([(x, y, z) for y, z in barrel_profile(s=s)])
    b = loft(rings, "barrel", st)
    # ラグとリブの先端を後退させ、銃口は丸棒だけを突き出す。ラグ先端は平面視 V 字の舳先
    cu = plate([(23.2, 8.75), (22.95, 8.05), (22.25, 7.2), (21.55, 6.72), (21.55, 6.4), (25, 6.4), (25, 8.75)], 3.0, mat=st)
    xb = 22.05
    bow = plate([(xb, 0.70), (xb + 0.55, 0.50), (xb + 1.15, 0.09), (xb + 1.15, -0.09), (xb + 0.55, -0.50), (xb, -0.70), (xb, -1.6),
                 (25.2, -1.6), (25.2, 1.6), (xb, 1.6)], 2.35, 7.55, mat=st, plane="XY")
    rib = plate([(23.05, 11.0), (23.35, 10.0), (25, 10.0), (25, 11.0)], 3.0, mat=st)
    bool_(cu, [bow, rib], "UNION")
    bool_(cu, cyl(0.921, 6.0, (X_MUZ - 1.0, 0, BORE_Z), segments=64))
    v = []                                                                  # 斜め放熱口 3 つ
    for i in range(3):
        x0 = 11.95 + i * 3.05
        h0, h1 = 10.03, 10.365
        v.append(plate(rounded([(x0, h0), (x0 + 2.35, h0), (x0 + 2.35 + 0.34, h1), (x0 + 0.34, h1)], [0.10, 0.12, 0.10, 0.12], 3),
                       3.0, mat=dark))
    # エジェクターロッドの収まる溝 (左へ開く)
    ch = lathe([(X_FRONT - 0.5, 0.0), (X_FRONT - 0.5, 0.40), (14.05, 0.40), (14.3, 0.27), (14.42, 0.0)], 20, "X", (0, 0, CYL_Z), mat=dark)
    op = plate(rounded([(X_FRONT - 0.5, CYL_Z - 0.40), (14.35, CYL_Z - 0.40), (14.35, CYL_Z + 0.40), (X_FRONT - 0.5, CYL_Z + 0.40)],
                       [0, 0.33, 0.33, 0], 4), 1.0, 0.5, mat=dark)
    bool_(ch, op, "UNION")
    pan = []                                                                # 刻印を入れる浅い彫り込み
    for sg, xa in ((1, 15.05), (-1, 11.75)):
        ol = rounded([(xa, 7.20), (21.35, 7.20), (21.0, 8.06), (xa, 8.06)], [0.30, 0.16, 0.16, 0.30], 3)
        lv = [[(q[0], sg * y, q[1]) for q in inset(ol, d)] for y, d in ((0.612, 0.055), (0.70, -0.033))]
        pan.append(loft(lv, "panel", st))
    bool_(b, [cu, ch] + v + pan)
    nose = lathe([(22.7, 0), (22.7, 0.80), (23.24, 0.80), (23.24, 0.925), (23.28, 0.945), (X_MUZ - 0.08, 0.945), (X_MUZ, 0.865), (X_MUZ, 0)], 48, "X", (0, 0, BORE_Z), mat=st)
    return bool_(b, nose, "UNION")


def bore_cutter(x0, x1, mat, lands=6, turns=0.32):
    """ライフリング付きの銃腔。山と谷を捻りながら押し出す。奥は粗く、覗ける両端だけ細かい"""
    L = x1 - x0
    xs = [-0.3, 0.0, 0.55, 1.3, 2.3, 3.6, 5.2, 6.9, 8.6, 10.1, 11.4, 12.5, 13.4, 14.1, 14.65, L + 0.3]
    rings = []
    for x in xs:
        ring = []
        tw = TAU * turns * x / L
        cone = max(0.0, 1 - max(x, 0) / 0.55) * 0.095                        # フォーシングコーン
        for k in range(lands):
            for da, r in ((0.03, 0.543), (0.23, 0.543), (0.43, 0.543), (0.50, 0.566), (0.73, 0.566), (0.96, 0.566)):
                a = TAU * (k + da) / lands + tw
                q = max(r, 0.566) + cone if cone > 0 else r
                ring.append((x0 + x, q * math.sin(a), BORE_Z + q * math.cos(a)))
        rings.append(ring)
    return loft(rings, "bore", mat)


def crown_cutter(mat):
    """銃口: 皿面取り + 一段落とした保護面"""
    x = X_MUZ
    return lathe([(x - 0.17, 0), (x - 0.17, 0.50), (x - 0.045, 0.655), (x - 0.045, 0.735), (x + 0.02, 0.80), (x + 0.4, 0.80), (x + 0.4, 0)], 48, "X", (0, 0, BORE_Z), mat=mat)


def screw(r, h, p, side, st, slot=0.06, ang=30.0, dome=0.02, seg=20):
    """側面のマイナスねじ。side=+1 左 / -1 右"""
    s = lathe([(-0.12, 0), (-0.12, r), (h - 0.03, r), (h, r - 0.03), (h + dome * 0.6, r * 0.6), (h + dome, 0)], seg, "Y" if side > 0 else "-Y",
              (0, 0, 0), "screw", st)
    c = box((2 * r + 0.2, 0.12, slot), (0, side * (h + dome - 0.055 + 0.06), 0), mat=st)
    move(c, rot=(0, ang, 0))
    bool_(s, c)
    return move(s, p)


_ARCH = np.polyfit([-2.6, -2.0, -1.2, -0.3, 0.6, 1.4, 2.0, 2.6], [3.35, 3.90, 4.27, 4.38, 4.22, 3.80, 3.32, 2.72], 4)


def _arch(u):
    """木製グリップ上端の弧 s(u)"""
    return float(np.polyval(_ARCH, max(-2.6, min(2.6, u))))


def wood_section(s):
    """標準断面 5.0 x 3.0 (R1.2) に、わずかな掌のふくらみと踵の張り出しを足した断面"""
    hv = 1.5 + lerp_table(s, [(-6.9, 0.12), (-6.0, 0.06), (-4.6, 0.0), (-1.5, 0.05), (0.8, 0.05), (2.6, 0.0), (4.5, 0.0)])
    uf = 2.5 + lerp_table(s, [(-6.9, 0.16), (-6.2, 0.06), (-5.2, 0.0), (0, 0.0), (3, 0.0)])
    ub = back_u(s) + 0.03
    r, n, m = 1.2, 5, 5
    out = []

    def arc(cu, cv, a0):
        return [(cu + r * math.cos(math.radians(a0 + 90 * k / n)), cv + r * math.sin(math.radians(a0 + 90 * k / n))) for k in range(n + 1)]

    out += arc(uf - r, hv - r, 0)
    out += [(uf - r + (ub + r - uf + r) * k / m, hv) for k in range(1, m)]
    out += arc(ub + r, hv - r, 90)
    out += arc(ub + r, r - hv, 180)
    out += [(ub + r + (uf - r - ub - r) * k / m, -hv) for k in range(1, m)]
    out += arc(uf - r, r - hv, 270)
    return out


S_BUTT = -6.80


def build_wood(mat):
    """左右一体に見せる胡桃材グリップ。上端は弧に沿って丸くフレームへ落とす"""
    taus = [0.0, 0.10, 0.21, 0.33, 0.45, 0.57, 0.68, 0.78, 0.86, 0.905, 0.935, 0.960, 0.980, 1.0]
    rings = []
    for d, ins in ((0.0, 0.34), (0.06, 0.16), (0.18, 0.04)):                 # 底の丸み
        sec = wood_section(S_BUTT + d)
        o = inset(sec, ins)
        rings.append([gp(u, S_BUTT + d, v) for u, v in o])
    s0 = S_BUTT + 0.38
    base = wood_section(s0)
    for t in taus:
        ring = []
        for i in range(len(base)):
            s = s0 + (_arch(base[i][0]) - s0) * t
            u, v = wood_section(s)[i]
            s = s0 + (_arch(u) - s0) * t
            d = (1 - t) * (_arch(u) - s0)
            k = min(d / 0.62, 1.0)
            f = math.sqrt(max(0.0, 1 - (1 - k) ** 2))
            core = 0.74
            if abs(v) > core:
                v = math.copysign(core + (abs(v) - core) * f, v)
            u -= max(0.0, u - 1.6) * 0.45 * (1 - f)
            u += max(0.0, -u - 1.8) * 0.5 * (1 - f)
            ring.append(gp(u, s, v))
        rings.append(ring)
    return loft(rings, "wood", mat)


def build_frame(M):
    st, dark, wood, brass, blk = M["steel"], M["dark"], M["wood"], M["brass"], M["black"]
    fr = frame_blank(st)
    stock = dup(fr, "crane_stock")
    # 反動受け: 右は滑らかな膨らみ、左はラッチの載る平面を残す
    shield = lathe([(X_BREECH + 0.2, 0), (X_BREECH + 0.2, 2.05), (3.84, 2.08), (3.62, 2.055), (3.38, 1.98), (3.14, 1.84),
                    (2.90, 1.63), (2.68, 1.36), (2.52, 1.08), (2.44, 0.78), (2.44, 0.0)], 56, "X", (0, 0, CYL_Z), "shield", st)
    flat = pillow(rounded([(3.42, 5.0), (3.42, 10.6), (0.8, 10.6), (0.8, 5.0)], 0.02, 1), 1.0, 0.0, 1, "flat", st, y0=FW + 0.0 + 1.0)
    bool_(shield, flat)
    seat = cyl(0.965, 2.7, (X_FRONT - 0.85, 0, BORE_Z), segments=48, mat=st, name="seat")
    path = [(p.x, p.z) for p in spline([(9.20, 0, 4.90), (8.86, 0, 4.05), (8.62, 0, 3.15), (8.05, 0, 2.42), (7.05, 0, 2.02),
                                        (5.8, 0, 1.92), (4.75, 0, 1.95), (3.90, 0, 2.05), (3.05, 0, 2.20)], 3)]
    n = len(path)
    rings = []
    for i, (x, z) in enumerate(path):
        a, b = path[max(i - 1, 0)], path[min(i + 1, n - 1)]
        t = Vector((b[0] - a[0], b[1] - a[1])).normalized()
        k = i / (n - 1)
        th = lerp_table(k, [(0, 0.32), (0.12, 0.26), (0.3, 0.205), (0.75, 0.205), (0.9, 0.23), (1, 0.27)])
        w = lerp_table(k, [(0, 0.72), (0.15, 0.62), (0.4, 0.56), (0.75, 0.58), (1, 0.72)])
        rings.append([(x - t.y * q[1], q[0], z + t.x * q[1]) for q in rrect(w, th, th * 0.8, 3)])
    guard = loft(rings, "guard", st)
    # 背面金具 (木部の間に見える鋼の帯)
    ss = list(np.linspace(3.4, S_BUTT + 0.30, 13))
    rings = []
    for i, s in enumerate(ss):
        ub = back_u(s)
        w = lerp_table(s, [(1.0, 0.66), (3.4, 0.80)])
        rings.append([gp(ub + 0.34 - q[1], s, q[0]) for q in rrect(w, 0.34, lerp_table(s, [(1.0, 0.12), (3.4, 0.2)]), 2)])
    rings.append([gp(back_u(S_BUTT) + 0.34 - q[1] * 0.9 + 0.10, S_BUTT + 0.06 + q[1] * 0.35, q[0] * 0.98) for q in rrect(0.66, 0.34, 0.12, 2)])
    strap = loft(rings, "strap", st)
    bool_(fr, [shield, seat, guard, strap], "UNION")

    # --- 切削
    win = plate(rounded([(X_BREECH, 5.53), (X_WIN1, 5.53), (X_WIN1, 9.98), (X_BREECH, 9.98)], [0.10, 0.28, 0.28, 0.10], 4), 6.0, mat=st)
    bool_(fr, win)
    trim(fr, 0, X_FRONT, True, st)
    op = Matrix.Rotation(math.radians(82), 3, Vector((-1, 0, 0))) @ Vector((0, -CRANE_P[0], CYL_Z - CRANE_P[1]))   # 開いたシリンダーの逃げ
    bool_(fr, cyl(CYL_R + 0.03, X_CYL1 - X_CYL0 + 0.16, ((X_CYL0 + X_CYL1) / 2, CRANE_P[0] + op.y, CRANE_P[1] + op.z), segments=72, mat=st))
    bool_(fr, yz_prism(crane_outline(0.012), 8.785, 11.0, "crane_cut", dark))
    hs = plate([(2.66, 10.07), (2.66, 4.95), (0.6, 4.95), (-0.30, 6.1), (-0.42, 6.6), (-0.6, 8.0), (-0.6, 10.07)], 0.84, mat=dark)
    ts = plate(rounded([(4.18, 4.2), (5.85, 4.2), (5.85, 5.36), (4.18, 5.36)], [0, 0, 0.1, 0.1], 2), 0.80, mat=dark)
    rec = cyl(0.66, 0.2, (X_BREECH + 0.04, 0, CYL_Z), segments=28, mat=st)              # ラチェットの逃げ
    pinh = cyl(0.17, 1.0, (X_BREECH - 0.2, 0, CYL_Z), segments=14, mat=dark)
    hand = box((0.8, 0.22, 0.78), (X_BREECH - 0.2, -0.45, 7.86), mat=dark)
    fp = cyl(0.115, 0.5, (X_BREECH, 0, BORE_Z), segments=14, mat=dark)
    rod = cyl(0.335, 1.2, (X_FRONT - 0.4, 0, CYL_Z), segments=24, mat=dark)
    bool_(fr, [hs, ts])
    bool_(fr, [rec])
    bool_(fr, [pinh, hand, fp, rod])

    # --- 銃身・木部・照準・小物
    bar = build_barrel(st, dark)
    shank = lathe([(X_WIN1 - 0.6 + 0.16, 0), (X_FC, 0.70), (X_FC + 0.03, 0.73), (X_WIN1 + 0.4, 0.73), (X_WIN1 + 0.4, 0)], 36, "X", (0, 0, BORE_Z), mat=st)
    bool_(fr, [bar, shank], "UNION")
    bool_(fr, crown_cutter(st))
    bool_(fr, bore_cutter(X_FC, X_MUZ, M["bore"]))
    bool_(fr, build_wood(wood), "UNION")
    stop = pillow(rounded([(5.10, 5.3), (5.60, 5.3), (5.60, 5.68), (5.10, 5.68)], [0, 0, 0.05, 0.05], 2), 0.125, 0.02, 1, "stop", st, y0=0.336)
    bool_(fr, [stop, build_lanyard(st)] + build_sights(M) + build_small(M), "UNION")
    return fr, stock


# ================================================================ 照準・ねじ・小物
def build_sights(M):
    """(フレームへ合体する部品のリスト) 前照星・赤い差し込み・調整式照門"""
    st, blk, red = M["steel"], M["black"], M["red"]
    out = []
    z0 = Z_TOP - 0.06
    # 照星: 台座 + 傾斜ブレード。後面の斜面に赤い樹脂を蟻溝で差す
    base = plate(rounded([(20.75, z0), (23.02, z0), (22.94, Z_TOP + 0.15), (21.05, Z_TOP + 0.15)], [0, 0, 0.05, 0.12], 2), 0.68, mat=blk)
    ramp = [(20.98, Z_TOP + 0.08), (22.46, Z_SIGHT), (22.72, Z_SIGHT), (22.96, Z_TOP + 0.08)]
    blade = pillow(rounded(ramp, [0.02, 0.05, 0.10, 0.05], 2), 0.16, 0.02, 1, mat=blk)
    a, b = Vector((ramp[0][0], ramp[0][1])), Vector((ramp[1][0], ramp[1][1]))
    d = (b - a).normalized()
    nrm = Vector((-d.y, d.x))
    p0, p1 = a + (b - a) * 0.42, a + (b - a) * 0.955
    slot = [p0 + nrm * 0.10, p0 - nrm * 0.02 + d * 0.0, p0 - nrm * 0.17 - d * 0.05, p1 - nrm * 0.17 + d * 0.04, p1 - nrm * 0.02, p1 + nrm * 0.10]
    bool_(blade, plate([tuple(q) for q in slot], 1.0, mat=blk))
    ins = [p0 + nrm * 0.006 + d * 0.004, p0 - nrm * 0.17 - d * 0.045, p1 - nrm * 0.17 + d * 0.035, p1 + nrm * 0.006 - d * 0.004]
    insert = pillow([tuple(q) for q in ins], 0.158, 0.012, 1, "insert", red)
    pins = [cyl(0.055, 0.70, (x, 0, Z_TOP + 0.085), "Y", 10, mat=st) for x in (21.35, 22.62)]
    bool_(base, [blade] + pins, "UNION")
    out += [base, insert]
    # 照門: 上桟に沈めた台座、上下調整ねじ、左右調整ねじ、白縁の U 溝
    lf = pillow(rounded([(2.36, z0), (5.55, z0), (5.55, Z_TOP + 0.05), (5.25, Z_TOP + 0.13), (3.2, Z_TOP + 0.17), (2.36, Z_TOP + 0.17)],
                        [0, 0, 0.03, 0.05, 0.05, 0.03], 1), 0.46, 0.03, 1, "leaf", blk)
    bl = plate(rounded([(-0.82, Z_TOP + 0.02), (0.82, Z_TOP + 0.02), (0.82, Z_SIGHT - 0.12), (0.70, Z_SIGHT), (0.165, Z_SIGHT),
                        (0.165, Z_SIGHT - 0.27), (-0.165, Z_SIGHT - 0.27), (-0.165, Z_SIGHT), (-0.70, Z_SIGHT), (-0.82, Z_SIGHT - 0.12)],
                       [0.05, 0.05, 0.05, 0.05, 0.012, 0.03, 0.03, 0.012, 0.05, 0.05], 2), 0.30, 2.47, name="blade", mat=blk, plane="YZ")
    rampcut = plate([(2.50, Z_SIGHT + 0.1), (2.50, Z_SIGHT + 0.0), (2.70, Z_TOP + 0.32), (3.0, Z_TOP + 0.32), (3.0, Z_SIGHT + 0.1)], 3.0, mat=blk)
    bool_(bl, rampcut)
    block = pillow(rounded([(2.45, Z_TOP + 0.05), (3.08, Z_TOP + 0.05), (3.08, Z_TOP + 0.30), (2.98, Z_TOP + 0.38), (2.45, Z_TOP + 0.38)],
                           [0, 0, 0.04, 0.04, 0], 1), 0.60, 0.03, 1, "block", blk)
    ew = lathe([(-0.2, 0), (-0.2, 0.25), (0.19, 0.25), (0.23, 0.21), (0.23, 0)], 22, "Z", (3.95, 0, Z_TOP), mat=st)
    bool_(ew, box((0.6, 0.06, 0.2), (3.95, 0, Z_TOP + 0.26), mat=st))
    fs = lathe([(-0.2, 0), (-0.2, 0.15), (0.11, 0.15), (0.14, 0.12), (0.14, 0)], 14, "Z", (5.0, 0, Z_TOP), mat=st)
    c = box((0.4, 0.045, 0.2), (0, 0, 0), mat=st)
    move(c, (5.0, 0, Z_TOP + 0.18), (0, 0, 35))
    bool_(fs, c)
    ww = lathe([(-0.3, 0), (-0.3, 0.115), (0.04, 0.115), (0.06, 0.09), (0.06, 0)], 14, "-Y", (2.78, -0.60, Z_TOP + 0.20), mat=st)
    bool_(ww, box((0.3, 0.1, 0.04), (2.78, -0.69, Z_TOP + 0.20), mat=st))
    bool_(lf, [bl, block], "UNION")
    bool_(lf, [ew, fs, ww], "UNION")
    out.append(lf)
    return out


def build_small(M):
    """側板ねじ、軸ピン、クレーン止めねじ、グリップのメダルとねじ、吊り環"""
    st, brass, scr = M["steel"], M["brass"], M["screw"]
    y = FW
    out = [screw(0.23, 0.035, (3.15, -y, 5.05), -1, scr, ang=22), screw(0.20, 0.035, (0.35, -y, 5.55), -1, scr, ang=-38),
           screw(0.20, 0.035, (8.15, -y, 5.07), -1, scr, ang=64)]
    for sg in (1, -1):                                                       # 撃鉄軸・引き金軸・シアー軸
        for x, z, r in ((HAM_P[0], HAM_P[1], 0.17), (TRG_P[0], TRG_P[1], 0.13), (3.05, 6.15, 0.10)):
            if sg < 0 and r == 0.10:
                continue
            out.append(lathe([(-0.12, 0), (-0.12, r), (0.012, r), (0.030, r - 0.025), (0.036, 0)], 16, "Y" if sg > 0 else "-Y", (x, sg * y, z), mat=st))
    # メダル
    for sg in (1, -1):
        p = gp(-0.25, 2.62, sg * 1.50)
        out.append(lathe([(-0.12, 0), (-0.12, 0.64), (0.030, 0.64), (0.045, 0.62), (0.045, 0.555), (0.028, 0.54), (0.036, 0.3), (0.040, 0)],
                         32, "Y" if sg > 0 else "-Y", p, mat=brass))
    # グリップねじ (左: 頭 / 右: 受け)
    p = gp(-0.1, -3.55, 1.50)
    out.append(lathe([(-0.12, 0), (-0.12, 0.33), (0.022, 0.33), (0.036, 0.31), (0.036, 0.245), (-0.01, 0.235), (-0.01, 0)], 24, "Y", p, mat=brass))
    out.append(screw(0.215, 0.018, (p.x, 1.50, p.z), 1, scr, ang=-15, seg=18))
    p = gp(-0.1, -3.55, -1.50)
    out.append(lathe([(-0.12, 0), (-0.12, 0.33), (0.022, 0.33), (0.036, 0.31), (0.036, 0.14), (-0.02, 0.13), (-0.02, 0)], 24, "-Y", p, mat=brass))
    return out


def build_lanyard(st):
    """索具用の吊り環 (踵の下)"""
    p = gp(back_u(S_BUTT) + 1.15, S_BUTT)
    stud = lathe([(-0.25, 0), (-0.25, 0.17), (0.02, 0.17), (0.05, 0.24), (0.13, 0.24), (0.16, 0.20), (0.34, 0.20), (0.40, 0.14), (0.40, 0)], 18,
                 tuple(-AX_S), p, mat=st)
    q = p - AX_S * 0.27
    pts = [(0.42 * math.cos(a) * 1.0, -0.34 - 0.42 * math.sin(a)) for a in np.linspace(0, math.pi, 9)]
    path = [(-0.30, 0.0), (-0.42, -0.06)] + [(-c, d) for c, d in pts] + [(0.42, -0.06), (0.30, 0.0)]
    ring = sweep([q + Vector((0, a, 0)) + AX_S * b for a, b in path], circle(0.075, 8), "ring", st)
    return bool_(stud, ring, "UNION")


# ================================================================ 可動部
def build_crane(stock, M):
    st, dark = M["steel"], M["dark"]
    cr = bool_(stock, yz_prism(crane_outline(0.0), 8.80, 10.63, "web", st), "INTERSECT")
    boss = lathe([(8.76, 0), (8.76, 0.46), (8.78, 0.48), (9.2, 0.48), (9.2, 0)], 28, "X", (0, 0, CYL_Z), mat=st)
    bool_(cr, boss, "UNION")
    bool_(cr, lathe([(8.0, 0), (8.0, 0.29), (10.02, 0.29), (10.08, 0.345), (11.2, 0.345), (11.2, 0)], 20, "X", (0, 0, CYL_Z), mat=dark))
    return cr


def chamber_pos(k):
    """k 番目の薬室 (0 = 銃身の後ろ)。発射ごとに k が 1 進む向き"""
    a = -TAU * k / 6
    return R_CH * math.sin(a), R_CH * math.cos(a)


def build_cylinder(M):
    """軸を X 軸に置いて組み、最後に CYL_Z へ上げる"""
    st, bore, dark = M["steel_turned"], M["bore"], M["dark"]
    x0, x1, R = X_CYL0, X_CYL1, CYL_R
    c = lathe([(x0, 0), (x0, R - 0.05), (x0 + 0.05, R), (x1 - 0.14, R), (x1 - 0.05, R - 0.05), (x1, R - 0.15), (x1, 0.64), (x1 + 0.045, 0.62),
               (x1 + 0.045, 0)], 60, "X", (0, 0, 0), "cylinder", st)
    cut_ = []
    for k in range(6):
        a = TAU * (k + 0.5) / 6                                              # 溝 (薬室の間)
        ax = (0, 2.42 * math.sin(a), 2.42 * math.cos(a))
        rf = 0.68
        prof = [(6.10, 0)] + [(6.10 + 0.85 * (1 - math.cos(t)), rf * math.sin(t)) for t in np.linspace(0.42, math.pi / 2, 6)] + [(9.6, rf), (9.6, 0)]
        cut_.append(lathe(prof, 24, "X", ax, mat=M["flute"]))
        an = math.radians(171) + TAU * k / 6                                 # 停止溝 (薬室の真上を避けて 9 度ずらす)
        w = [(-0.17, R - 0.19), (0.17, R - 0.19)] + [(t, math.sqrt(R * R - t * t) - 0.105 * (0.86 - t) / 0.69) for t in (0.17, 0.42, 0.66, 0.88)] + [(0.88, R + 0.4), (-0.17, R + 0.4)]
        n = yz_prism(w, 5.05, 5.64, mat=st)
        # (接線 t, 半径 r) → φ が増える向きが +t
        for v in n.data.vertices:
            t, r = v.co.y, v.co.z
            v.co.y, v.co.z = r * math.sin(an) + t * math.cos(an), r * math.cos(an) - t * math.sin(an)
        clean(n, 1e-6)
        cut_.append(n)
    bool_(c, cut_)
    bool_(c, lathe([(x0 - 0.3, 0), (x0 - 0.3, 1.47), (x0 + 0.26, 1.47), (x0 + 0.26, 0.34), (x0 + 1.6, 0.34), (x0 + 1.6, 0)], 48, "X", mat=st))
    ch = []
    for k in range(6):
        y, z = chamber_pos(k)
        ch.append(lathe([(x0 - 0.3, 0), (x0 - 0.3, 0.625), (x0 - 0.001, 0.625), (x0 + 0.04, 0.588), (x0 + 3.30, 0.586), (x0 + 3.36, 0.551),
                         (x1 - 0.02, 0.551), (x1 + 0.01, 0.575), (x1 + 0.3, 0.575), (x1 + 0.3, 0)], 24, "X", (0, y, z), mat=bore))
    bool_(c, ch)
    return move(c, (0, 0, CYL_Z))


def build_ejector(M):
    """星形エキストラクター + ラチェット + 棒"""
    st = M["steel_turned"]
    x0 = X_CYL0
    star = lathe([(x0 + 0.004, 0), (x0 + 0.004, 1.43), (x0 + 0.03, 1.455), (x0 + 0.245, 1.455), (x0 + 0.245, 0)], 48, "X", mat=st)
    bool_(star, [cyl(0.603, 2, (x0, *chamber_pos(k)), segments=24, mat=st) for k in range(6)])
    teeth = []
    for k in range(6):
        a = TAU * k / 6
        teeth += [(0.60, a), (0.60, a + 0.40), (0.47, a + 0.62), (0.45, a + 0.92)]
    rat = yz_prism([(r * math.sin(a), r * math.cos(a)) for r, a in teeth], x0 - 0.135, x0 + 0.1, "ratchet", st)
    bool_(star, rat, "UNION")
    bool_(star, lathe([(x0 - 0.4, 0), (x0 - 0.4, 0.30), (x0 - 0.06, 0.27), (x0 + 0.05, 0.20), (x0 + 0.05, 0)], 20, "X", mat=st))
    pin = lathe([(4.12, 0), (4.13, 0.10), (4.17, 0.13), (x0 + 0.2, 0.13), (x0 + 0.2, 0)], 14, "X", mat=st)
    rod = lathe([(x0 + 0.1, 0), (x0 + 0.1, 0.25), (12.55, 0.25), (12.62, 0.21), (12.74, 0.21), (12.80, 0.30), (13.88, 0.30), (13.95, 0.24), (13.95, 0.12),
                 (13.90, 0.10), (13.90, 0)], 20, "X", mat=M["knurl"])
    bool_(star, [pin, rod], "UNION")
    return move(star, (0, 0, CYL_Z))


def build_hammer(M):
    st = M["case"]
    ol = rounded([(2.62, 8.30), (2.62, 9.74), (1.95, 9.76), (1.30, 9.56), (0.86, 9.30), (0.98, 8.55), (1.16, 7.7), (1.12, 7.0), (0.98, 6.2), (1.15, 5.35),
                  (1.95, 5.08), (2.55, 5.45), (2.60, 6.3), (2.42, 7.1), (2.44, 7.9)], [0.12, 0.10, 0.3, 0.3, 0.12, 0.5, 0.5, 0.4, 0.5, 0.4, 0.4, 0.4, 0.4, 0.5, 0.3], 2)
    body = pillow(ol, 0.355, 0.05, 1, "hammer", st)
    # 指掛け: 首は細く、先へ向かって広がり、先端は平面視で丸く、下へ巻く
    path = spline([(1.70, 0, 9.42), (1.15, 0, 9.36), (0.60, 0, 9.38), (0.10, 0, 9.42), (-0.36, 0, 9.36), (-0.74, 0, 9.12), (-0.98, 0, 8.76)], 3)
    rings = []
    m = len(path)
    for i, p in enumerate(path):
        a, b = path[max(i - 1, 0)], path[min(i + 1, m - 1)]
        t = (b - a).normalized()
        u = Vector((t.z, 0, -t.x))                                           # 上面方向
        if u.z < 0:
            u = -u
        k = i / (m - 1)
        w = lerp_table(k, [(0, 0.33), (0.16, 0.34), (0.33, 0.40), (0.5, 0.53), (0.66, 0.62), (0.8, 0.63), (0.9, 0.56), (0.96, 0.44), (1, 0.26)])
        h = lerp_table(k, [(0, 0.27), (0.16, 0.27), (0.33, 0.22), (0.5, 0.17), (0.66, 0.145), (0.9, 0.12), (1, 0.07)])
        dish = 0.05 * lerp_table(k, [(0.25, 0), (0.5, 1), (0.85, 1), (1, 0)])
        rings.append([p + Vector((0, q[0], 0)) + u * (q[1] - (dish * (1 - (q[0] / w) ** 2) if q[1] > 0 else 0)) for q in rrect(w, h, min(h * 0.7, 0.09), 2)])
    spur = loft(rings, "spur", st)
    bool_(body, spur, "UNION")
    return body


def build_trigger(M):
    st = M["case"]
    path = spline([(4.98, 0, 5.22), (5.12, 0, 4.62), (5.22, 0, 4.10), (5.28, 0, 3.60), (5.40, 0, 3.12), (5.60, 0, 2.76), (5.80, 0, 2.52)], 2)
    m = len(path)
    rings = []
    for i, p in enumerate(path):
        a, b = path[max(i - 1, 0)], path[min(i + 1, m - 1)]
        t = (b - a).normalized()
        f = Vector((-t.z, 0, t.x))                                           # 前方向
        k = i / (m - 1)
        w = lerp_table(k, [(0, 0.33), (0.3, 0.36), (0.5, 0.41), (0.75, 0.42), (0.92, 0.38), (1, 0.30)])
        h = lerp_table(k, [(0, 0.42), (0.3, 0.38), (0.5, 0.32), (0.75, 0.25), (0.92, 0.16), (1, 0.09)])
        ring = []
        for q in rrect(w, h, min(h * 0.75, 0.16), 3):
            crown = 0.05 * (1 - (q[0] / w) ** 2) if q[1] > 0 else 0.0
            ring.append(p + Vector((0, q[0] * (1.0 if q[1] > -h * 0.2 else 0.86), 0)) + f * (q[1] + crown))
        rings.append(ring)
    return loft(rings, "trigger", st)


def build_latch(M):
    """左側面のシリンダーラッチ。親指で前へ 3 mm 押す。後端は指掛けの溝、前へ薄くなる"""
    st = M["steel"]
    ol = rounded([(1.12, 7.18), (2.20, 7.10), (3.00, 7.36), (3.00, 7.78), (2.20, 8.06), (1.12, 7.98), (0.98, 7.58)], [0.16, 0.5, 0.18, 0.18, 0.5, 0.16, 0.5], 2)
    b = pillow(ol, 0.29, 0.07, 2, "latch", st, y0=FW + 0.27, r2=0.0)
    slope = plate(rounded([(1.62, 2.0), (1.62, FW + 0.58), (1.95, FW + 0.36), (2.5, FW + 0.27), (3.3, FW + 0.20), (3.3, 2.0)], [0, 0, 0.5, 0.5, 0, 0], 3), 4.0, 7.6, mat=st, plane="XY")
    bool_(b, slope)
    g = [box((0.05, 0.2, 1.4), (1.09 + i * 0.115, FW + 0.60, 7.6), mat=M["dark"]) for i in range(5)]
    bool_(b, g)
    bool_(b, screw(0.15, 0.02, (2.52, FW + 0.24, 7.58), 1, M["screw"], slot=0.05, ang=40, seg=16), "UNION")
    return b


# ================================================================ 弾薬とスピードローダー
def build_round(M, fired=False):
    """原点 = 薬莢底面の中心、+X が弾頭側。発射済みは雷管に打痕、口元は開き、内側が見える"""
    br, pr, ja, le = M["brass_case"], M["primer"], M["jacket"], M["lead"]
    head = [(0.018, 0.262), (0.0, 0.284), (0.0, 0.628), (0.02, 0.6525), (0.125, 0.6525), (0.148, 0.632), (0.168, 0.556), (0.212, 0.556), (0.27, 0.58)]
    if fired:
        prof = [(0.052, 0), (0.044, 0.055), (0.006, 0.125), (0.004, 0.235)] + head + [(3.05, 0.581), (3.268, 0.583), (3.27, 0.572), (3.262, 0.548), (0.62, 0.535),
                                                                                    (0.44, 0.46), (0.42, 0.12), (0.42, 0)]
    else:
        prof = [(0.006, 0), (0.004, 0.235)] + head + [(3.14, 0.578), (3.262, 0.553), (3.264, 0.545), (3.50, 0.545), (3.68, 0.520), (3.86, 0.460), (4.01, 0.372),
                                                      (4.09, 0.300), (4.09, 0)]
    ob = lathe(prof, 22, "X", (0, 0, 0), "round", br)
    me = ob.data
    for m in (pr, ja, le):
        me.materials.append(m)
    for p in me.polygons:
        c = p.center
        r = math.hypot(c.y, c.z)
        if c.x < 0.06 and r < 0.27:
            p.material_index = 1
        elif not fired and c.x > 3.262:
            p.material_index = 3 if c.x > 3.86 else 2
    return ob


def build_loader(M):
    """六発同時装填のローダー。原点 = 薬莢底面の平面と軸の交点、+X が挿入方向"""
    pol, alu, br, st = M["polymer"], M["knob"], M["brass"], M["steel"]
    b = lathe([(-0.88, 0), (-0.88, 1.72), (-0.76, 1.98), (-0.62, 2.06), (0.06, 2.06), (0.12, 2.00), (0.12, 0)], 60, "X", mat=pol)
    c = []
    for k in range(6):
        y, z = chamber_pos(k)
        c.append(lathe([(-0.003, 0), (-0.003, 0.668), (0.09, 0.668), (0.16, 0.74), (0.4, 0.74), (0.4, 0)], 22, "X", (0, y, z), mat=pol))
        c.append(cyl(0.30, 1.6, (-0.75, y, z), segments=16, mat=pol, chamfer=0))
        a = TAU * (k + 0.5) / 6
        c.append(cyl(0.62, 3.0, (-0.4, 2.42 * math.sin(a), 2.42 * math.cos(a)), segments=22, mat=pol))
    bool_(b, c)
    bool_(b, lathe([(-0.30, 0), (-0.30, 0.70), (0.05, 0.70), (0.3, 0.78), (0.3, 0)], 32, "X", mat=pol))
    lock = yz_prism([((0.60 if i % 2 else 0.44) * math.sin(TAU * i / 12), (0.60 if i % 2 else 0.44) * math.cos(TAU * i / 12)) for i in range(12)], -0.40, -0.22, "lock", br)
    bool_(b, [lock, screw_x(0.17, (-0.22, 0, 0), st)], "UNION")
    kn = lathe([(-0.75, 0), (-0.75, 0.62), (-1.10, 0.62), (-1.10, 0.90), (-1.17, 0.98), (-1.98, 0.98), (-2.08, 0.90), (-2.12, 0.74), (-2.08, 0.70), (-2.08, 0)], 48, "X", mat=alu)
    cap = lathe([(-1.9, 0), (-1.9, 0.655), (-2.10, 0.655), (-2.125, 0.63), (-2.14, 0)], 32, "X", mat=M["cap"])
    return bool_(b, [kn, cap], "UNION")


def screw_x(r, p, st):
    s = lathe([(-0.12, 0), (-0.12, r), (0.03, r), (0.05, r - 0.02), (0.055, 0)], 16, "X", mat=st)
    bool_(s, box((0.06, 0.05, 1.0), (0.06, 0, 0), mat=st))
    return move(s, p)


# ================================================================ 姿勢 (確認用・干渉検査用)
def rot_about(p, axis, deg):
    p = Vector(p)
    return Matrix.Translation(p) @ Matrix.Rotation(math.radians(deg), 4, Vector(axis)) @ Matrix.Translation(-p)


def pose(parts, crane=0.0, spin=0.0, eject=0.0, hammer=0.0, trigger=0.0, latch=0.0):
    """武器座標で組んだ部品を動かす。角度は度、並進は cm"""
    mc = rot_about((0, CRANE_P[0] * CM, CRANE_P[1] * CM), (-1, 0, 0), crane)
    ms = mc @ rot_about((0, 0, CYL_Z * CM), (-1, 0, 0), spin)
    me = ms @ Matrix.Translation(Vector((-eject * CM, 0, 0)))
    mm = {"Frame": Matrix.Identity(4), "Crane": mc, "Cylinder": ms, "Ejector": me,
          "Hammer": rot_about((HAM_P[0] * CM, 0, HAM_P[1] * CM), (0, -1, 0), hammer),
          "Trigger": rot_about((TRG_P[0] * CM, 0, TRG_P[1] * CM), (0, 1, 0), trigger),
          "Latch": Matrix.Translation(Vector((latch * CM, 0, 0)))}
    for k, o in parts.items():
        if k in mm:
            o.matrix_world = mm[k]
    bpy.context.view_layer.update()
    return mm


# ================================================================ 材質 (ベイク元)
STEEL = (0.585, 0.570, 0.548)
HX = 1e-5                                                                    # バンプ高さの単位 = 10 µm


def _mul(c, f):
    return tuple(v * f for v in c)


def steel_finish(g, k, lines, rough=0.30, line_h=0.30, tone=1.0, mark=None, mark_h=9.0, soot=None, extra_h=None, wear=0.40, wear_r=0.0005,
                 scr=1.0, grime=1.0, edge_r=0.00035, polish=None):
    """サテン仕上げステンレス: 研磨目 / 擦り傷 / 稜線の艶 / 隅の汚れ / 指紋 / 刻印 / 煤"""
    low, mid = g.noise(g.pos(26), 1.0, 4), g.noise(g.pos(170), 1.0, 6, 0.6)
    smear = g.ramp(g.noise(g.pos((75, 75, 48), (3, 1, 7)), 1.0, 8, 0.62, 1.2), 0.50, 0.72)
    s1 = g.scratches(52, (1, 0.06, 0), 0.03, 1.0)
    s2 = g.scratches(64, (0.05, 0, 1), 0.025, 5.0)
    s = g.mul(g.max(s1, g.mul(s2, 0.8)), scr)
    w = g.wear(wear_r, wear)
    gr = g.mul(g.mul(g.ramp(g.ao(0.0035, 2), 0.42, 0.88, 1.0, 0.0), g.ramp(mid, 0.25, 0.6, 0.55, 1.0)), grime)
    c = g.mix(_mul(STEEL, 0.93 * tone), _mul(STEEL, 1.05 * tone), g.add(g.mul(low, 0.6), g.mul(lines, 0.4)))
    c = g.mix(c, (0.665, 0.655, 0.635), g.max(g.mul(w, 0.85), g.mul(s, 0.30)))
    r = g.add(rough, g.add(g.mul(g.sub(lines, 0.5), 0.15), g.mul(g.sub(mid, 0.5), 0.12)))
    r = g.add(r, g.mul(smear, 0.085))
    if polish is not None:
        r = g.lerp(r, 0.17, polish)
    r = g.lerp(r, 0.20, g.mul(w, 0.75))
    m = g.sub(1.0, g.mul(gr, 0.35))
    c = g.mix(c, (0.115, 0.092, 0.070), g.mul(gr, 0.62))
    r = g.lerp(r, 0.66, g.mul(gr, 0.7))
    h = g.sub(g.mul(lines, line_h), g.mul(s, 0.75))
    if extra_h is not None:
        h = g.add(h, extra_h)
    if soot is not None:
        c = g.mix(c, (0.040, 0.036, 0.033), g.mul(soot, 0.86))
        r = g.lerp(r, 0.74, g.mul(soot, 0.8))
        m = g.mul(m, g.sub(1.0, g.mul(soot, 0.55)))
    if mark is not None:
        c = g.mix(c, (0.060, 0.052, 0.045), g.mul(mark, 0.80))
        r = g.lerp(r, 0.62, mark)
        h = g.sub(h, g.mul(mark, mark_h))
    return dict(base=c, rough=g.math("MAXIMUM", r, 0.12), metal=m, normal=g.bump(h, HX, 1.0, g.round_edges(edge_r)))


def cm3(x, y, z):
    return (x * CM, y * CM, z * CM)


def frame_marks():
    """フレームに入れる刻印の一覧: (画像, 中心, 右方向, 上方向, 大きさ, 面の向き)"""
    out = []
    X, L, Z = (1, 0, 0), (-1, 0, 0), (0, 0, 1)
    img, asp = text_image("r44_model", "R44  ANCHOR", 300, FONT_COND, pad=0.06)
    out.append((img, cm3(17.28, 0.61, 7.63), L, Z, (0.43 * asp * CM, 0.43 * CM), (0, 1, 0)))
    img, asp = text_image("r44_cal", [(".44 MAGNUM", 1.0), ("6 SHOT  D/A", 0.72)], 200, FONT_COND, pad=0.06, gap=0.28)
    out.append((img, cm3(20.10, 0.61, 7.63), L, Z, (0.44 * asp * CM, 0.44 * CM), (0, 1, 0)))
    img, asp = text_image("r44_maker", "HOHENWEHR  ARSENAL", 300, FONT_SERIF, pad=0.06)
    out.append((img, cm3(17.15, -0.61, 7.63), X, Z, (0.46 * asp * CM, 0.46 * CM), (0, -1, 0)))
    out.append((mark_img("r44_mark", 512), cm3(12.45, -0.61, 7.63), X, Z, (0.66 * CM, 0.66 * CM), (0, -1, 0)))
    img, asp = text_image("r44_serial", "No. HW44-00317", 220, FONT_MONO, pad=0.06)
    out.append((img, cm3(6.45, -FW, 5.07), X, Z, (0.27 * asp * CM, 0.27 * CM), (0, -1, 0)))
    out.append((mark_img("r44_mark", 512), cm3(1.80, -FW, 5.05), X, Z, (0.84 * CM, 0.84 * CM), (0, -1, 0)))
    img, asp = text_image("r44_proof", "HW 317", 200, FONT_MONO, pad=0.06)
    out.append((img, cm3(9.75, FW, 6.55), L, Z, (0.20 * asp * CM, 0.20 * CM), (0, 1, 0)))
    return out


def seam_image():
    """右側板の合わせ目 (細線)。x -1.8..4.2 / z 3.6..8.0 cm"""
    pp = 260
    x0, x1, z0, z1 = -1.8, 4.2, 3.6, 8.0
    pts = spline([(-0.55, 0, 3.7), (-1.02, 0, 4.75), (-0.98, 0, 5.62), (-0.30, 0, 6.20), (0.75, 0, 6.62), (1.75, 0, 6.72), (2.55, 0, 6.10), (3.15, 0, 5.62),
                  (3.78, 0, 5.22), (3.92, 0, 4.60), (3.62, 0, 3.7)], 10)

    def draw(d, k):
        d.line([((p.x - x0) * pp * k, (z1 - p.z) * pp * k) for p in pts], fill=255, width=int(0.018 * pp * k), joint="curve")
    im = stamp_img("r44_seam", int((x1 - x0) * pp), int((z1 - z0) * pp), draw)
    return im, cm3((x0 + x1) / 2, -FW, (z0 + z1) / 2), ((x1 - x0) * CM, (z1 - z0) * CM)


def mat_steel(g):
    k = K(g)
    lines = g.noise(g.pos((130, 5200, 5200)), 1.0, 3, 0.6)
    mark = None
    for im, o, u, v, sz, n in frame_marks():
        t = g.stamp(im, o, u, v, sz, n)
        mark = t if mark is None else g.max(mark, t)
    im, o, sz = seam_image()
    seam = g.stamp(im, o, (1, 0, 0), (0, 0, 1), sz, (0, -1, 0))
    rb = k.hyp(k.y, g.sub(k.z, BORE_Z * CM))
    rc = k.hyp(k.y, g.sub(k.z, CYL_Z * CM))
    n1 = g.noise(g.pos(420), 1.0, 6, 0.7)
    face = k.band(k.x, 0.0420, 0.0427, 0.0002)                               # 閉鎖面: 撃針座の輪と擦れ跡
    ring = g.mul(k.band(rb, 0.00292, 0.00312, 0.00005), face)
    rub = g.mul(g.mul(k.band(rc, 0.0118, 0.0162, 0.0012), face), g.ramp(n1, 0.3, 0.6, 0.35, 1.0))
    # 煤: シリンダーとの隙間、銃口
    gap = g.mul(k.band(k.x, 0.0868, 0.0922, 0.0035), g.ramp(k.z, 0.0835, 0.0905))
    mz = g.mul(g.ramp(k.x, 0.2358, 0.2372), g.ramp(rb, 0.0098, 0.0056))
    blast = g.mul(k.band(rb, 0.0, 0.0050, 0.0035), face)
    soot = g.mul(g.max(g.max(gap, mz), g.mul(blast, 0.5)), g.ramp(n1, 0.28, 0.72, 0.35, 1.0))
    # 上桟とリブの反射止め条
    top = g.mul(g.mul(g.ramp(k.nz, 0.85, 0.95), g.ramp(k.z, 0.1060, 0.1064)), g.mul(k.band(k.x, 0.0580, 0.2065, 0.0003), g.ramp(k.abs(k.y), 0.0033, 0.0035, 1.0, 0.0)))
    ser = g.mul(g.mul(g.ramp(k.tri(k.y, 0.00092), 0.15, 0.75), top), 11.0)
    m2 = g.max(mark, g.max(g.mul(seam, 0.85), g.mul(ring, 0.8)))
    return steel_finish(g, k, lines, 0.285, mark=m2, soot=soot, extra_h=ser, polish=g.mul(rub, 0.8))


def mat_dark(g):
    """切削のままの内側: 工具目と油汚れ"""
    k = K(g)
    lines = g.noise(g.pos((2600, 2600, 260)), 1.0, 2, 0.5)
    d = steel_finish(g, k, lines, 0.44, 0.55, tone=0.70, grime=1.2, wear=0.36)
    return d


def cyl_axis(g, k):
    """シリンダー軸まわりの半径と、最寄り薬室中心までの距離"""
    y, z = k.y, g.sub(k.z, CYL_Z * CM)
    r = k.hyp(y, z)
    a = g.math("DIVIDE", g.math("ARCTAN2", y, z), TAU / 6)
    f = g.mul(g.sub(g.math("FRACT", g.add(a, 0.5)), 0.5), TAU / 6)
    R = R_CH * CM
    d = g.math("SQRT", g.max(g.sub(g.add(g.mul(r, r), R * R), g.mul(g.mul(r, 2 * R), g.math("COSINE", f))), 0.0))
    return r, d


def mat_turned(g):
    """旋盤仕上げ: 円周方向の目。前面は薬室ごとの煤の輪"""
    k = K(g)
    r, d = cyl_axis(g, k)
    side = g.ramp(k.abs(k.nx), 0.5, 0.8)
    l1 = g.noise(g.pos((5200, 110, 110)), 1.0, 3, 0.6)
    l2 = g.noise(k.vec(g.mul(r, 5200), g.mul(k.x, 90), 0.0), 1.0, 3, 0.6)
    lines = g.lerp(l1, l2, side)
    n1 = g.noise(g.pos(520), 1.0, 6, 0.7)
    front = g.mul(g.ramp(k.x, (X_CYL1 - 0.02) * CM, (X_CYL1 - 0.004) * CM), side)
    halo = g.mul(g.ramp(d, 0.0054, 0.0082, 1.0, 0.0), front)
    fnt2 = g.mul(g.ramp(k.x, 0.0835, 0.0874), 0.35)
    soot = g.mul(g.max(halo, fnt2), g.ramp(n1, 0.25, 0.70, 0.35, 1.0))
    # 停止爪が擦った細い環
    track = g.mul(g.mul(k.band(k.x, 0.0515, 0.0554, 0.0002), g.ramp(r, 0.0211, 0.0214)), g.ramp(g.noise(g.pos((900, 60, 60)), 1.0, 4), 0.42, 0.62))
    return steel_finish(g, k, lines, 0.255, 0.26, soot=soot, polish=g.mul(track, 0.75), scr=0.7)


def mat_flute(g):
    k = K(g)
    return steel_finish(g, k, g.noise(g.pos(5200), 1.0, 2, 0.5), 0.40, 0.42, tone=0.92, scr=0.4)


def mat_bore(g):
    k = K(g)
    rb = k.hyp(k.y, g.sub(k.z, BORE_Z * CM))
    n = g.noise(g.pos((180, 2400, 2400)), 1.0, 4, 0.65)
    n1 = g.noise(g.pos(480), 1.0, 5, 0.7)
    cop = g.mul(g.ramp(n, 0.55, 0.75), 0.35)                                 # 銅の擦り付き
    c = g.mix(g.mix((0.26, 0.255, 0.25), (0.40, 0.39, 0.375), n), (0.36, 0.22, 0.14), cop)
    f = g.ramp(n1, 0.42, 0.72)
    c = g.mix(c, (0.055, 0.050, 0.046), g.mul(f, 0.55))
    return dict(base=c, rough=g.lerp(g.lerp(0.20, 0.36, n), 0.62, g.mul(f, 0.7)), metal=g.sub(1.0, g.mul(f, 0.4)),
                normal=g.bump(g.add(g.mul(n, 0.7), g.mul(rb, 0.0)), HX, 1.0, g.round_edges(0.00022)))


def mat_knurl(g):
    """エジェクターロッド: 頭部は綾目ローレット"""
    k = K(g)
    y, z = k.y, g.sub(k.z, CYL_Z * CM)
    a = g.mul(g.math("ARCTAN2", y, z), 0.0030)
    m = k.band(k.x, 0.1286, 0.1382, 0.0002)
    m = g.mul(m, g.ramp(k.abs(k.nx), 0.3, 0.5, 1.0, 0.0))
    p = TAU * 0.0030 / 20
    h = g.min(k.tri(g.add(a, k.x), p), k.tri(g.sub(a, k.x), p))
    lines = g.noise(g.pos((5200, 160, 160)), 1.0, 3, 0.6)
    d = steel_finish(g, k, lines, 0.27, 0.3, extra_h=g.mul(g.mul(g.ramp(h, 0.05, 0.75), m), 14.0), mark=g.mul(g.mul(g.ramp(h, 0.0, 0.35, 1.0, 0.0), m), 0.55), mark_h=0.0)
    return d


def mat_case(g):
    """色ケースハードン: 青灰・藁色・茶の雲状むら。撃鉄の指掛けは切り目、引き金は縦溝"""
    k = K(g)
    v = g.pos((150, 190, 150))
    a, b = g.noise(v, 1.0, 5, 0.6, 1.6), g.noise(g.pos(230, (5, 2, 9)), 1.0, 4, 0.6, 2.0)
    c = g.mix((0.215, 0.235, 0.285), (0.47, 0.445, 0.41), g.ramp(a, 0.38, 0.62))
    c = g.mix(c, (0.40, 0.285, 0.165), g.mul(g.ramp(b, 0.52, 0.66), 0.8))
    c = g.mix(c, (0.17, 0.115, 0.115), g.mul(g.ramp(b, 0.66, 0.78), 0.7))
    # 指掛けの切り目
    p = 0.00105
    q1, q2 = g.add(g.mul(k.x, 0.80), g.mul(k.y, 0.60)), g.sub(g.mul(k.x, 0.80), g.mul(k.y, 0.60))
    ck = g.min(k.tri(q1, p), k.tri(q2, p))
    onspur = g.mul(g.ramp(k.nz, 0.05, 0.25), g.mul(k.band(k.x, -0.0089, 0.0028, 0.0003), g.ramp(k.abs(k.y), 0.0050, 0.0053, 1.0, 0.0)))
    onspur = g.mul(onspur, g.ramp(k.z, 0.0855, 0.0865))
    tr = g.mul(g.mul(g.ramp(k.nx, 0.25, 0.45), k.band(k.z, 0.0268, 0.0450, 0.0006)), g.ramp(k.abs(k.y), 0.0031, 0.0034, 1.0, 0.0))
    tr = g.mul(tr, g.ramp(k.x, 0.045, 0.047))
    gv = k.tri(k.y, 0.00118)
    deep = g.max(g.mul(g.ramp(ck, 0.0, 0.45, 1.0, 0.0), onspur), g.mul(g.ramp(gv, 0.05, 0.45, 1.0, 0.0), tr))
    hh = g.add(g.mul(g.mul(g.ramp(ck, 0.0, 0.85, smooth=False), onspur), 20.0), g.mul(g.mul(g.ramp(gv, 0.1, 0.6), tr), 13.0))
    lines = g.noise(g.pos((4200, 4200, 200)), 1.0, 3, 0.6)
    w = g.max(g.wear(0.0005, 0.46), g.mul(g.mul(g.ramp(ck, 0.72, 0.95), onspur), 0.75))
    gr = g.mul(g.ramp(g.ao(0.003, 2), 0.45, 0.88, 1.0, 0.0), 0.8)
    mid = g.noise(g.pos(260), 1.0, 5, 0.6)
    c = g.mix(g.mix(c, (0.60, 0.585, 0.56), g.mul(w, 0.8)), (0.045, 0.038, 0.032), g.max(g.mul(gr, 0.6), g.mul(deep, 0.75)))
    r = g.lerp(g.lerp(g.lerp(0.22, 0.38, mid), 0.19, w), 0.6, g.max(gr, deep))
    s = g.scratches(70, (0.1, 0, 1), 0.03, 2.0)
    return dict(base=c, rough=r, metal=g.sub(1.0, g.mul(g.max(gr, deep), 0.35)),
                normal=g.bump(g.sub(g.add(hh, g.mul(lines, 0.22)), g.mul(s, 0.6)), HX, 1.0, g.round_edges(0.0004)))


def mat_black(g):
    """照準器の黒染め。照門は横条と白縁"""
    k = K(g)
    n = g.noise(g.pos(240), 1.0, 6, 0.6)
    f = g.noise(g.pos(3800), 1.0, 2, 0.5)
    w = g.wear(0.00035, 0.44)
    pp = 700

    def outline(d, q):
        c, t = 0.30 * pp * q, 0.085 * pp * q                                 # 白縁: 切り欠きの 3 辺
        hw, dp, top = 0.165 * pp * q, 0.27 * pp * q, 0.10 * pp * q
        d.rectangle([c - hw - t, top, c - hw, top + dp + t], fill=255)
        d.rectangle([c + hw, top, c + hw + t, top + dp + t], fill=255)
        d.rectangle([c - hw - t, top + dp, c + hw + t, top + dp + t], fill=255)
    im = stamp_img("r44_white", int(0.60 * pp), int(0.52 * pp), outline)
    wo = g.stamp(im, cm3(2.32, 0, Z_SIGHT + 0.10 - 0.26), (0, -1, 0), (0, 0, 1), (0.60 * CM, 0.52 * CM), (-1, 0, 0))
    wo = g.mul(wo, g.ramp(k.x, 0.0236, 0.0238, 1.0, 0.0))
    wo = g.mul(wo, g.ramp(g.noise(g.pos(900), 1.0, 5, 0.7), 0.30, 0.36))
    # 反射止めの横条: 照門後面・照星斜面
    face = g.mul(g.ramp(k.nx, -0.35, -0.55), g.inv(g.ramp(wo, 0.0, 0.2)))
    ser = g.mul(g.ramp(k.tri(k.z, 0.0006), 0.2, 0.7), g.mul(face, g.ramp(k.z, 0.1085, 0.1090)))
    img, asp = text_image("r44_up", "UP", 200, FONT_COND, pad=0.06)
    up = g.stamp(img, cm3(4.52, 0.27, Z_TOP + 0.16), (0, -1, 0), (1, 0, 0), (0.17 * asp * CM, 0.17 * CM), (0, 0, 1))
    c = g.mix((0.040, 0.041, 0.044), (0.066, 0.067, 0.071), n)
    c = g.mix(c, (0.46, 0.45, 0.43), w)
    c = g.mix(c, (0.80, 0.79, 0.74), g.max(wo, g.mul(up, 0.85)))
    r = g.lerp(g.lerp(g.lerp(0.40, 0.56, n), 0.24, w), 0.48, g.max(wo, up))
    h = g.add(g.add(g.mul(f, 0.35), g.mul(ser, 6.0)), g.mul(wo, 1.5))
    return dict(base=c, rough=r, metal=g.sub(1.0, g.max(wo, g.mul(up, 0.85))), normal=g.bump(h, HX, 1.0, g.round_edges(0.0003)))


def mat_red(g):
    n = g.noise(g.pos(500), 1.0, 5)
    return dict(base=g.mix((0.62, 0.018, 0.010), (0.50, 0.010, 0.008), n), rough=g.lerp(0.24, 0.40, n), metal=0.0, normal=g.round_edges(0.0003))


def mat_screw(g):
    """火色の付いた青染めねじ。溝の縁だけ地金が出る"""
    n = g.noise(g.pos(420), 1.0, 5)
    f = g.noise(g.pos(5000), 1.0, 2)
    w = g.wear(0.00035, 0.52, 420)
    gr = g.ramp(g.ao(0.0012, 2), 0.35, 0.8, 1.0, 0.0)
    c = g.mix(g.mix((0.050, 0.058, 0.090), (0.085, 0.078, 0.085), n), (0.55, 0.54, 0.52), w)
    return dict(base=g.mix(c, (0.03, 0.025, 0.02), g.mul(gr, 0.7)), rough=g.lerp(g.lerp(0.24, 0.36, n), 0.6, gr), metal=g.sub(1.0, g.mul(gr, 0.4)),
                normal=g.bump(g.mul(f, 0.25), HX, 1.0, g.round_edges(0.00025)))


def mat_cap(g):
    """ローダーつまみの天面: 打刻は同じ、置き場所だけ違う"""
    return mat_brass(g, True)


def mat_brass(g, cap=False):
    """真鍮: 打刻したハウスマーク、凹みに古色"""
    k = K(g)
    img = mark_img("r44_medal", 512)
    c0 = gp(-0.25, 2.62)
    mk = None
    for sg in (1, -1):
        t = g.stamp(img, cm3(c0.x, sg * 1.5, c0.z), tuple(-AX_U if sg > 0 else AX_U), tuple(AX_S), (0.94 * CM, 0.94 * CM), (0, sg, 0))
        mk = t if mk is None else g.max(mk, t)
    rr = k.hyp(k.dot(AX_U, c0 * CM), k.dot(AX_S, c0 * CM))
    if cap:
        mk = g.stamp(img, cm3(-2.14, 0, 0), (0, -1, 0), (0, 0, 1), (0.96 * CM, 0.96 * CM), (-1, 0, 0))
        rr = k.hyp(k.y, k.z)
    field = g.mul(g.ramp(rr, 0.00535, 0.0055, 1.0, 0.0), g.inv(mk))
    n, f = g.noise(g.pos(190), 1.0, 6, 0.6), g.noise(g.pos(4200), 1.0, 2)
    gr = g.ramp(g.ao(0.0016, 2), 0.40, 0.88, 1.0, 0.0)
    w = g.wear(0.0004, 0.50)
    pat = g.max(g.mul(field, g.ramp(n, 0.2, 0.75, 0.95, 0.55)), gr)
    c = g.mix((0.72, 0.51, 0.235), (0.79, 0.59, 0.30), n)
    c = g.mix(c, (0.115, 0.070, 0.030), g.mul(pat, 0.80))
    c = g.mix(c, (0.84, 0.66, 0.38), g.mul(w, 0.8))
    return dict(base=c, rough=g.lerp(g.lerp(0.22, 0.34, n), 0.58, pat), metal=g.sub(1.0, g.mul(pat, 0.30)),
                normal=g.bump(g.add(g.mul(mk, 9.0), g.mul(f, g.lerp(0.25, 1.1, field))), HX, 1.0, g.round_edges(0.0003)))


def checker_panel():
    """切り目の範囲と縁取り。グリップ座標 u -2.1..2.1 / s -6.4..2.2 cm。(範囲, 縁)"""
    pp = 230
    u0, u1, s0, s1 = -2.1, 2.1, -6.4, 2.2
    ol = spline([(-1.62, 0, -5.55), (-1.70, 0, -3.6), (-1.62, 0, -1.4), (-1.52, 0, 0.35), (-1.02, 0, 1.12), (-0.25, 0, 1.55), (0.55, 0, 1.18), (1.32, 0, 0.55),
                 (1.55, 0, -0.6), (1.62, 0, -2.6), (1.58, 0, -4.6), (1.40, 0, -5.70), (0.45, 0, -5.42), (-0.10, 0, -5.80), (-0.70, 0, -5.42)], 8, True)
    dia = [(-0.1 + 1.05 * a, -3.55 + 1.05 * b * 1.25) for a, b in ((0, 1), (1, 0), (0, -1), (-1, 0))]

    def T(p, k):
        return ((p[0] - u0) * pp * k, (s1 - p[1]) * pp * k)

    def area(d, k):
        d.polygon([T((p.x, p.z), k) for p in ol], fill=255)
        d.polygon([T(p, k) for p in dia], fill=0)

    def border(d, k):
        a = [T((p.x, p.z), k) for p in ol]
        b = [T(p, k) for p in dia]
        w = int(0.055 * pp * k)
        d.line(a + a[:2], fill=255, width=w, joint="curve")
        d.line(b + b[:2], fill=255, width=w, joint="curve")
    W, H = int((u1 - u0) * pp), int((s1 - s0) * pp)
    sz = ((u1 - u0) * CM, (s1 - s0) * CM)
    c = gp((u0 + u1) / 2, (s0 + s1) / 2)
    return stamp_img("r44_chk", W, H, area), stamp_img("r44_chkb", W, H, border), c, sz


def mat_wood(g):
    """縮み杢の入った濃い胡桃。油拭き仕上げ、側面に 1.2 mm の切り目"""
    k = K(g)
    u, s, y = k.dot(AX_U), k.dot(AX_S), k.y
    warp = g.sub(g.noise(k.vec(g.mul(u, 30), g.mul(y, 30), g.mul(s, 9)), 1.0, 3, 0.5), 0.5)
    c0 = g.add(g.add(y, g.mul(u, 0.42)), g.mul(warp, 0.030))                 # 年輪方向の座標
    c0 = g.add(c0, g.mul(g.sub(g.noise(k.vec(g.mul(u, 110), g.mul(y, 110), g.mul(s, 26)), 1.0, 4), 0.5), 0.0035))
    ringn = g.noise(k.vec(g.mul(c0, 620), g.mul(s, 5), 0.0), 1.0, 4, 0.6)
    streak = g.ramp(g.noise(k.vec(g.mul(c0, 230), g.mul(s, 7), 4.0), 1.0, 4, 0.55), 0.52, 0.70)
    fib = g.noise(k.vec(g.mul(u, 3000), g.mul(y, 3000), g.mul(s, 95)), 1.0, 3, 0.6)
    curl = g.noise(k.vec(g.mul(u, 55), g.mul(y, 55), g.mul(g.add(s, g.mul(warp, 0.012)), 270)), 1.0, 3, 0.55, 0.6)
    curl = g.mul(g.sub(g.ramp(curl, 0.30, 0.70), 0.5), g.ramp(g.noise(k.vec(g.mul(u, 24), g.mul(y, 24), g.mul(s, 18)), 1.0, 2), 0.35, 0.65, 0.35, 1.0))
    pore = g.ramp(g.noise(k.vec(g.mul(u, 4200), g.mul(y, 4200), g.mul(s, 230)), 1.0, 2, 0.5), 0.63, 0.72)
    t = g.add(g.add(g.mul(ringn, 0.72), g.mul(curl, 0.34)), g.mul(g.sub(fib, 0.5), 0.22))
    c = g.mix((0.050, 0.020, 0.0085), (0.225, 0.112, 0.047), g.ramp(t, 0.16, 0.74))
    c = g.mix(c, (0.026, 0.0115, 0.0060), g.mul(streak, 0.72))
    c = g.mix(c, (0.022, 0.010, 0.0055), g.mul(pore, 0.55))
    # 切り目
    area, border, pc, sz = checker_panel()
    A = B = None
    for sg in (1, -1):
        a = g.stamp(area, cm3(pc.x, sg * 1.5, pc.z), tuple(AX_U), tuple(AX_S), sz, (0, sg, 0))
        b = g.stamp(border, cm3(pc.x, sg * 1.5, pc.z), tuple(AX_U), tuple(AX_S), sz, (0, sg, 0))
        A, B = (a, b) if A is None else (g.max(A, a), g.max(B, b))
    p = 0.00122
    d1, d2 = g.add(g.mul(s, 0.515), g.mul(u, 0.857)), g.sub(g.mul(s, 0.515), g.mul(u, 0.857))
    ck = g.min(k.tri(d1, p), k.tri(d2, p))
    A = g.mul(A, g.inv(B))
    deep = g.mul(g.ramp(ck, 0.0, 0.55, 1.0, 0.0), A)
    tip = g.mul(g.ramp(ck, 0.70, 0.95), A)
    use = g.ramp(g.noise(g.pos(60), 1.0, 5, 0.6), 0.40, 0.68)                # 手擦れ
    w = g.wear(0.0009, 0.36, 160)
    gr = g.ramp(g.ao(0.004, 2), 0.40, 0.85, 1.0, 0.0)
    line = g.mul(g.ramp(k.abs(y), 0.00007, 0.00016, 1.0, 0.0), g.ramp(u, 0.004, 0.006))   # 左右の合わせ目
    ws = g.ramp(s, 0.010, 0.034, 0.0066, 0.0080, smooth=False)
    gapl = g.mul(g.ramp(k.abs(g.sub(k.abs(y), ws)), 0.00012, 0.00034, 1.0, 0.0), g.ramp(u, -0.021, -0.019, 1.0, 0.0))
    c = g.mix(c, (0.30, 0.165, 0.080), g.mul(g.max(w, g.mul(tip, g.mul(use, 0.6))), 0.40))
    dk = g.max(g.max(g.mul(gr, 0.75), g.mul(B, 0.8)), g.max(g.mul(deep, 0.78), g.max(line, gapl)))
    c = g.mix(c, (0.012, 0.0065, 0.004), dk)
    r = g.add(g.lerp(0.33, 0.45, fib), g.mul(g.sub(0.5, curl), 0.05))
    r = g.lerp(r, 0.27, g.mul(use, 0.55))
    r = g.lerp(r, 0.60, g.max(g.max(g.mul(A, 0.55), dk), g.mul(pore, 0.5)))
    h = g.sub(g.add(g.mul(fib, 0.45), g.mul(g.mul(g.ramp(ck, 0.0, 0.92, smooth=False), A), 27.0)), g.mul(pore, 1.8))
    h = g.sub(h, g.add(g.mul(B, 16.0), g.mul(g.max(line, gapl), 14.0)))
    h = g.add(h, g.mul(g.mul(g.sub(1.0, A), g.inv(B)), 24.0))                 # 切り目は周囲より低い
    return dict(base=c, rough=r, metal=0.0, normal=g.bump(h, HX, 1.0, g.round_edges(0.0007)))


def mat_brass_case(g):
    k = K(g)
    r = k.hyp(k.y, k.z)
    n, n2 = g.noise(g.pos(180), 1.0, 6, 0.6), g.noise(g.pos((150, 4200, 4200)), 1.0, 3, 0.6)
    lines = g.noise(g.pos((3600, 240, 240)), 1.0, 3, 0.6)
    s = g.scratches(120, (1, 0.05, 0), 0.03, 4.0)
    inside = g.mul(g.ramp(k.dot((1, 0, 0)), 0.0030, 0.0045), g.ramp(r, 0.00555, 0.0057, 1.0, 0.0))      # 発射済みの内側の煤
    burn = g.mul(g.ramp(k.x, 0.026, 0.0325), 0.22)
    can = g.mul(k.band(k.x, 0.02235, 0.02375, 0.00008), g.ramp(r, 0.0056, 0.0057))
    a = g.mul(g.math("ARCTAN2", k.y, k.z), 0.0058)
    kn = g.mul(g.ramp(k.tri(a, TAU * 0.0058 / 44), 0.15, 0.7), can)
    img = headstamp_img()
    hs = g.mul(g.stamp(img, (0, 0, 0), (0, -1, 0), (0, 0, 1), (1.305 * CM, 1.305 * CM), (-1, 0, 0)), g.ramp(k.x, 0.0010, 0.0014, 1.0, 0.0))
    gr = g.ramp(g.ao(0.0012, 2), 0.40, 0.85, 1.0, 0.0)
    w = g.wear(0.0004, 0.42, 300)
    c = g.mix((0.70, 0.485, 0.215), (0.80, 0.595, 0.305), g.add(g.mul(n, 0.7), g.mul(lines, 0.3)))
    c = g.mix(c, (0.45, 0.27, 0.12), g.mul(burn, g.ramp(n, 0.3, 0.7)))
    c = g.mix(c, (0.86, 0.68, 0.40), g.mul(g.max(w, g.mul(s, 0.5)), 0.6))
    c = g.mix(c, (0.09, 0.055, 0.028), g.max(g.mul(hs, 0.80), g.mul(gr, 0.65)))
    c = g.mix(c, (0.030, 0.026, 0.024), g.mul(inside, 0.88))
    ro = g.add(g.lerp(0.20, 0.33, n), g.mul(g.sub(lines, 0.5), 0.08))
    ro = g.lerp(g.lerp(ro, 0.55, g.max(hs, gr)), 0.78, g.mul(inside, 0.8))
    h = g.sub(g.add(g.mul(lines, 0.22), g.mul(kn, 5.0)), g.add(g.mul(s, 0.6), g.add(g.mul(hs, 11.0), g.mul(can, 5.0))))
    return dict(base=c, rough=ro, metal=g.sub(1.0, g.mul(g.max(inside, g.mul(gr, 0.4)), 0.6)), normal=g.bump(h, HX, 1.0, g.round_edges(0.00022)))


def headstamp_img(px=900):
    """薬莢底の打刻: HOHENWEHR / 44 MAG と三つの波"""
    from PIL import Image, ImageDraw, ImageFont

    def draw(d, k):
        S = px * k
        im = d._image
        f = ImageFont.truetype(FONT_COND, int(S * 0.115))

        def arc(txt, r, a0, step, flip=False):
            for i, ch in enumerate(txt):
                a = a0 + step * (i - (len(txt) - 1) / 2)
                t = Image.new("L", (int(S * 0.2),) * 2, 0)
                ImageDraw.Draw(t).text((S * 0.1, S * 0.1), ch, fill=255, font=f, anchor="mm")
                t = t.rotate(-math.degrees(a) if not flip else -math.degrees(a) + 180, Image.BICUBIC)
                c = (int(S / 2 + r * S * math.sin(a) - S * 0.1), int(S / 2 - r * S * math.cos(a) - S * 0.1))
                im.paste(255, c, t)
        arc("HOHENWEHR", 0.362, 0.0, 0.235)
        arc("44 MAG", 0.362, math.pi, -0.235, True)
        for sg in (1, -1):
            for j in range(3):
                y0 = S * (0.47 + j * 0.030)
                x0 = S / 2 + sg * S * 0.362
                d.line([(x0 + S * (t / 20 - 0.5) * 0.085, y0 + S * 0.007 * math.sin(TAU * 1.5 * t / 20)) for t in range(21)], fill=255, width=int(S * 0.011))
    return stamp_img("r44_head", px, px, draw)


def mat_primer(g):
    n, f = g.noise(g.pos(500), 1.0, 5), g.noise(g.pos(5200), 1.0, 2)
    gr = g.ramp(g.ao(0.0008, 2), 0.35, 0.8, 1.0, 0.0)
    return dict(base=g.mix(g.mix((0.60, 0.575, 0.54), (0.68, 0.65, 0.61), n), (0.09, 0.075, 0.06), g.mul(gr, 0.7)), rough=g.lerp(g.lerp(0.20, 0.34, n), 0.6, gr),
                metal=1.0, normal=g.bump(g.mul(f, 0.35), HX, 1.0, g.round_edges(0.0002)))


def mat_jacket(g):
    n, l = g.noise(g.pos(230), 1.0, 6, 0.6), g.noise(g.pos((3800, 260, 260)), 1.0, 3)
    s = g.scratches(150, (1, 0.05, 0), 0.03, 8.0)
    c = g.mix((0.70, 0.37, 0.235), (0.82, 0.48, 0.34), n)
    return dict(base=g.mix(c, (0.88, 0.60, 0.46), g.mul(s, 0.5)), rough=g.add(g.lerp(0.20, 0.34, n), g.mul(g.sub(l, 0.5), 0.08)), metal=1.0,
                normal=g.bump(g.sub(g.mul(l, 0.25), g.mul(s, 0.6)), HX, 1.0, g.round_edges(0.00025)))


def mat_lead(g):
    n, f = g.noise(g.pos(420), 1.0, 6, 0.65), g.noise(g.pos(2600), 1.0, 3)
    return dict(base=g.mix((0.20, 0.20, 0.21), (0.36, 0.355, 0.35), n), rough=g.lerp(0.42, 0.62, n), metal=0.85,
                normal=g.bump(g.add(g.mul(f, 0.9), g.mul(n, 1.6)), HX, 1.0, g.round_edges(0.0004)))


def mat_polymer(g):
    """ローダー本体: ガラス繊維入り樹脂の梨地"""
    n, f = g.noise(g.pos(120), 1.0, 6, 0.6), g.noise(g.pos(2300), 1.0, 4, 0.6)
    w = g.wear(0.0006, 0.42)
    gr = g.ramp(g.ao(0.003, 2), 0.4, 0.85, 1.0, 0.0)
    s = g.scratches(60, (0.05, 1, 0), 0.03, 3.0)
    c = g.mix(g.mix((0.020, 0.021, 0.022), (0.032, 0.033, 0.034), n), (0.085, 0.084, 0.082), g.max(g.mul(w, 0.7), g.mul(s, 0.4)))
    return dict(base=g.mix(c, (0.045, 0.038, 0.030), g.mul(gr, 0.35)), rough=g.lerp(g.lerp(0.46, 0.60, n), 0.36, w), metal=0.0,
                normal=g.bump(g.sub(g.mul(f, 2.6), g.mul(s, 1.2)), HX, 1.0, g.round_edges(0.0005)))


def mat_knob(g):
    """青緑のアルマイト。側面は綾目ローレット、山は擦れて地金"""
    k = K(g)
    a = g.mul(g.math("ARCTAN2", k.y, k.z), 0.0098)
    m = g.mul(k.band(k.x, -0.0194, -0.0121, 0.0002), g.ramp(k.abs(k.nx), 0.3, 0.5, 1.0, 0.0))
    p = TAU * 0.0098 / 52
    h = g.min(k.tri(g.add(a, k.x), p), k.tri(g.sub(a, k.x), p))
    n = g.noise(g.pos(150), 1.0, 6, 0.6)
    lines = g.noise(g.pos((3000, 200, 200)), 1.0, 3)
    use = g.ramp(g.noise(g.pos(90, (2, 5, 1)), 1.0, 5), 0.42, 0.66)
    tip = g.mul(g.mul(g.ramp(h, 0.72, 0.96), m), g.lerp(0.35, 1.0, use))
    deep = g.mul(g.ramp(h, 0.0, 0.40, 1.0, 0.0), m)
    w = g.max(g.wear(0.0005, 0.50), tip)
    gr = g.ramp(g.ao(0.003, 2), 0.4, 0.85, 1.0, 0.0)
    c = g.mix(g.mix((0.030, 0.155, 0.165), (0.048, 0.215, 0.225), n), (0.60, 0.61, 0.60), g.mul(w, 0.85))
    dk = g.max(g.mul(gr, 0.6), g.mul(deep, 0.72))
    return dict(base=g.mix(c, (0.012, 0.030, 0.032), dk), rough=g.lerp(g.lerp(g.lerp(0.28, 0.40, n), 0.24, w), 0.55, dk), metal=g.sub(1.0, g.mul(dk, 0.35)),
                normal=g.bump(g.add(g.mul(g.mul(g.ramp(h, 0.0, 0.85, smooth=False), m), 22.0), g.mul(lines, 0.35)), HX, 1.0, g.round_edges(0.0004)))


def materials():
    P = proc_mat
    return dict(steel=P("R44_Steel", mat_steel), dark=P("R44_Dark", mat_dark), steel_turned=P("R44_Turned", mat_turned), flute=P("R44_Flute", mat_flute),
                bore=P("R44_Bore", mat_bore), knurl=P("R44_Knurl", mat_knurl), case=P("R44_Case", mat_case), black=P("R44_Black", mat_black), red=P("R44_Red", mat_red),
                screw=P("R44_Screw", mat_screw), cap=P("R44_Cap", mat_cap), brass=P("R44_Brass", mat_brass), wood=P("R44_Wood", mat_wood), polymer=P("R44_Polymer", mat_polymer),
                knob=P("R44_Knob", mat_knob))


def ammo_materials():
    P = proc_mat
    return dict(brass_case=P("A44_Brass", mat_brass_case), primer=P("A44_Primer", mat_primer), jacket=P("A44_Jacket", mat_jacket), lead=P("A44_Lead", mat_lead))


# ================================================================ 共通の仕上げ (gen_blades.py からも使う)
def triangulate(ob):
    """ベイクと UE の接線が一致するよう、法線を保ったまま先に三角形化する"""
    m = ob.modifiers.new("t", "TRIANGULATE")
    m.min_vertices = 4
    if hasattr(m, "keep_custom_normals"):
        m.keep_custom_normals = True
    return apply_all(ob)


def jpegs(name):
    """中間 PNG を JPEG q95 4:4:4 へ変換して消す"""
    from PIL import Image
    for tag in ("BC", "N", "ORM"):
        p = TEX / f"T_{name}_{tag}.png"
        if p.exists():
            Image.open(p).convert("RGB").save(p.with_suffix(".jpg"), quality=95, subsampling=0)
            p.unlink()


def finish_set(objs, name, slot, size, samples, preview=False, reuse=False, weights=None, margin=0.0022, ao=0.02, avg=True):
    """UV → 三角形化 → 部品を離して焼く → 焼いた材質へ差し替え。
    可動部どうしの影を焼き込まないよう、ベイク中だけ離して置く (手続き材質はオブジェクト座標なので影響しない)"""
    # smart_project は材質の画像の縦横比で UV を歪めることがあるので、展開の間だけ無地の材質にする
    keep = [list(o.data.materials) for o in objs]
    for o in objs:
        for i in range(len(o.data.materials)):
            o.data.materials[i] = flat_mat("TW_UV_DUMMY", (0.5, 0.5, 0.5))
    uv_atlas(objs, margin=margin, weights=weights)
    if not avg or texel_density(objs, 1024) < 15:
        # 面積ゼロの細片があると average_islands_scale が発散する。投影のままの実寸比で詰め直す
        select_only(objs)
        bpy.ops.object.mode_set(mode="EDIT")
        bpy.ops.mesh.select_all(action="SELECT")
        bpy.ops.uv.smart_project(angle_limit=math.radians(66), island_margin=margin, area_weight=0.0, correct_aspect=True, scale_to_bounds=False)
        bpy.ops.uv.select_all(action="SELECT")
        bpy.ops.uv.pack_islands(rotate=True, margin=margin, shape_method="CONCAVE")
        bpy.ops.object.mode_set(mode="OBJECT")
    for o, ms in zip(objs, keep):
        for i, m in enumerate(ms):
            o.data.materials[i] = m
    for o in objs:
        triangulate(o)
    sz = 1024 if preview else size
    print(f"[{name}] tris", {o.name: tris(o) for o in objs}, "px/cm", round(texel_density(objs, sz), 1), flush=True)
    tag = name + "_pv" if preview else name
    if not reuse:
        for i, o in enumerate(objs):
            o.location = (0, 0, 2.0 * i)
        bpy.context.view_layer.update()
        bake_atlas(objs, tag, sz, 3 if preview else samples, ao_dist=ao)
        for o in objs:
            o.location = (0, 0, 0)
        bpy.context.view_layer.update()
        if not preview:
            jpegs(name)
    use_baked(objs, tag, slot)
    if preview:                                                              # 確認用テクスチャは残さない
        for im in bpy.data.images:
            if tag in im.name and im.filepath:
                im.pack()
        for t in ("BC", "N", "ORM"):
            (TEX / f"T_{tag}_{t}.png").unlink(missing_ok=True)


def ue(p):
    """cm (Blender 軸) → UE cm"""
    return [round(p[0], 3) + 0.0, round(-p[1], 3) + 0.0, round(p[2], 3) + 0.0]


def ue_axis(a):
    """同じ物理回転になる UE 回転軸"""
    return [round(-a[0], 5) + 0.0, round(a[1], 5) + 0.0, round(-a[2], 5) + 0.0]


def part(name, mesh, parent, pivot, parent_pivot, motion=None):
    """JSON の部品 1 件。motion = (種類, Blender 軸, 最大)"""
    at = Vector(pivot) - Vector(parent_pivot)
    m = None
    if motion:
        ax = ue(motion[1]) if motion[0] == "translate" else ue_axis(motion[1])
        m = {"type": motion[0], "axis": ax, "min": 0, "max": motion[2]}
    return {"name": name, "mesh": mesh, "parent": parent, "attach": ue(at), "motion": m}


def oct_hull(name, r, x0, x1, axis="X"):
    """八角柱の衝突形状 (cm)"""
    pts = []
    for x in (x0, x1):
        for k in range(8):
            a = TAU * (k + 0.5) / 8
            q = (r * math.sin(a) * CM, r * math.cos(a) * CM)
            pts.append((x * CM, *q) if axis == "X" else (q[0], q[1], x * CM))
    return ucx_hull(name, pts)


def load_mesh(name, slot_tex, slot):
    """書き出した FBX を読み戻し、焼いた材質を付けて返す (原点 = ピボット)"""
    from twlib.paths import MESH
    before = set(bpy.data.objects)
    bpy.ops.import_scene.fbx(filepath=str(MESH / f"{name}.fbx"))
    ob = None
    for o in [o for o in bpy.data.objects if o not in before]:
        if o.type == "MESH" and not o.name.startswith("UCX_"):
            bpy.context.view_layer.update()
            o.data.transform(o.matrix_world)
            o.parent = None
            o.matrix_world = Matrix.Identity(4)
            ob = o
        else:
            bpy.data.objects.remove(o)
    ob.name = "chk_" + name
    ob.data.materials.clear()
    for m in [m for m in bpy.data.materials if m.name.startswith(slot) and "tw_baked" not in m]:   # FBX が連れてきた空の同名材質を捨てる
        bpy.data.materials.remove(m)
    use_baked([ob], slot_tex, slot)["tw_baked"] = 1
    return ob


def assemble(wid, tex, slot, state, extra=()):
    """JSON と FBX だけから組み立てる。state = {部品名: 操作量}。姿勢の証明に使う。
    extra = [(メッシュ, アトラス, スロット, 親部品 | None, UE 位置)]"""
    import json
    from twlib.paths import DATA
    J = json.loads((DATA / "weapons" / f"{wid}.json").read_text(encoding="utf-8"))
    F = Matrix.Diagonal((1, -1, 1, 1))                                       # UE ⇔ Blender
    W, objs = {}, []

    def loc(p):
        return Matrix.Translation(Vector(p) * CM)
    for p in J["parts"]:
        m = loc(p["attach"])
        q = state.get(p["name"], 0.0)
        mo = p["motion"]
        if mo and q:
            q = min(q, mo["max"]) if q > 0 else q
            if mo["type"] == "translate":
                m = m @ loc(Vector(mo["axis"]) * q)
            else:                                                            # FQuat(axis, +angle): 成分の式は右手系と同じ
                m = m @ Matrix.Rotation(math.radians(q), 4, Vector(mo["axis"]))
        W[p["name"]] = (W[p["parent"]] if p["parent"] else Matrix.Identity(4)) @ m
        o = load_mesh(p["mesh"], tex, slot)
        o.matrix_world = F @ W[p["name"]] @ F
        objs.append(o)
    for mesh, tx, sl, par, at in extra:
        o = load_mesh(mesh, tx, sl)
        o.matrix_world = F @ (W[par] if par else Matrix.Identity(4)) @ loc(at) @ F
        objs.append(o)
    bpy.context.view_layer.update()
    return J, objs, W


# ================================================================ R44 の書き出し
X_HEAD = X_CYL0 - 0.148                                                      # 装填時の薬莢底面 (リム厚ぶん後ろ)
PIV = {"Frame": (0, 0, 0), "Crane": (9.70, *CRANE_P), "Cylinder": (X_CYL0, 0, CYL_Z), "Ejector": (X_CYL0, 0, CYL_Z),
       "Hammer": (HAM_P[0], 0, HAM_P[1]), "Trigger": (TRG_P[0], 0, TRG_P[1]), "Latch": (2.0, FW, 7.58)}
MOVE = {"Crane": ("Frame", ("rotate", (-1, 0, 0), 82)), "Cylinder": ("Crane", ("rotate", (-1, 0, 0), 60)),
        "Ejector": ("Cylinder", ("translate", (-1, 0, 0), 2.6)), "Hammer": ("Frame", ("rotate", (0, -1, 0), 42)),
        "Trigger": ("Frame", ("rotate", (0, 1, 0), 22)), "Latch": ("Frame", ("translate", (1, 0, 0), 0.3))}


def build_parts(M):
    fr, stock = build_frame(M)
    parts = dict(Frame=fr, Crane=build_crane(stock, M), Cylinder=build_cylinder(M), Ejector=build_ejector(M), Hammer=build_hammer(M),
                 Trigger=build_trigger(M), Latch=build_latch(M))
    for k, o in parts.items():
        to_m(o, "SM_R44_" + k)
    return parts


def r44_json():
    parts = [part("Frame", "SM_R44_Frame", None, (0, 0, 0), (0, 0, 0))]
    for k, (par, mo) in MOVE.items():
        parts.append(part(k, "SM_R44_" + k, par, PIV[k], PIV[par], mo))
    ch = [(X_HEAD - PIV["Cylinder"][0], *chamber_pos(k)) for k in range(6)]
    # クレーンを開いたときのシリンダー後端中心 (装填位置)
    op = rot_about((0, *CRANE_P), (-1, 0, 0), 82) @ Vector((X_HEAD, 0, CYL_Z))
    pts = {"muzzle": ue((X_MUZ, 0, BORE_Z)), "eject": ue(op), "eject_dir": [-1, 0, 0], "sight_rear": ue((2.32, 0, Z_SIGHT)),
           "sight_front": ue((22.46, 0, Z_SIGHT)), "support": ue((1.6, 1.0, -1.6)), "rack": ue((-0.45, 0, 9.40)), "magwell": ue(op), "magwell_dir": [1, 0, 0],
           "chamber": ue((X_HEAD, *(0, BORE_Z))), "chambers": [ue(c) for c in ch], "chamber_dir": [1, 0, 0], "chambers_space": "Cylinder",
           "trigger": ue((5.6, 0, 3.6)), "web": ue((-2.6, 0, 4.2)), "latch_thumb": ue((1.4, FW + 0.6, 7.58)), "ejector_tip": ue((13.95 - X_CYL0, 0, 0)),
           "lanyard": ue(gp(back_u(S_BUTT) + 1.15, S_BUTT - 0.9))}
    loader = {"mesh": "SM_R44_Loader", "capacity": 6, "seat": ue((X_HEAD - PIV["Cylinder"][0], 0, 0)), "seat_space": "Cylinder",
              "rounds": [ue((0, *chamber_pos(k))) for k in range(6)], "round_mesh": "SM_Round_44", "case_mesh": "SM_Case_44", "knob": ue((-1.58, 0, 0)), "insert_dir": [1, 0, 0]}
    write_json("weapons/R44.json", {"id": "R44", "display_ja": "R44 アンカー", "action": "revolver", "caliber": ".44 MAGNUM", "parts": parts, "points": pts, "mag": loader,
                                    "sequence": {"note": "chambers[k] is behind the barrel after k shots; reload: Latch 0.3 -> Crane 82 -> Ejector 2.6 -> loader at mag.seat -> Crane 0",
                                                 "deg_per_shot": 60, "single_action_hammer": 42}})


def frame_ucx():
    c = [ucx_box("a", (0.150, 0.019, 0.039), (0.163, 0, 0.0875)), ucx_box("b", (0.128, 0.0185, 0.056), (0.0425, 0, 0.0785)),
         ucx_box("d", (0.055, 0.012, 0.028), (0.063, 0, 0.0335))]
    q = [gp(u, s, v) * CM for u in (-2.6, 2.4) for s in (S_BUTT, 4.2) for v in (-1.45, 1.45)]
    return c + [ucx_hull("e", q)]


def gen_r44(a):
    M = materials()
    parts = build_parts(M)
    objs = list(parts.values())
    for o in objs:
        print(o.name, "nonmanifold/degenerate", check_solid(o), "tris", tris(o))
    finish_set(objs, "R44", "MI_R44", a.size or 4096, 8, a.preview, a.reuse)
    if a.preview:
        c = lambda x, y, z: cm3(x, y, z)
        r = studio(objs, "r44pv", ("hero", "side"), (960, 600), 16, close={"grip": (c(-0.4, 0, -0.5), (-.25, -1, .12), .55), "rear": (c(3, 0, 8), (-.35, -1, .35), .42)})
        contact(r, "r44pv_sheet.png")
        return
    for k, o in parts.items():
        set_pivot(o, cm3(*PIV[k]))
        o.location = (0, 0, 0)
        i = export_fbx(o, collisions=frame_ucx() if k == "Frame" else ())
        print("export", i["name"], i["tris"], i["size_cm"])
    r44_json()


def gen_ammo(a):
    M = materials()
    M.update(ammo_materials())
    objs = [to_m(build_round(M), "SM_Round_44", 30), to_m(build_round(M, True), "SM_Case_44", 30), to_m(build_loader(M), "SM_R44_Loader", 30)]
    for o in objs:
        print(o.name, "nonmanifold/degenerate", check_solid(o), "tris", tris(o))
    finish_set(objs, "Ammo44", "MI_Ammo44", a.size or 2048, 10, a.preview, a.reuse, weights={"SM_Round_44": 1.25, "SM_Case_44": 1.25}, ao=0.008)
    if a.preview:
        for i, o in enumerate(objs):
            o.location = (0, 0.03 * i, 0)
        bpy.context.view_layer.update()
        contact(studio(objs, "am44pv", ("hero", (-1, -0.5, 0.5)), (960, 600), 16), "am44pv_sheet.png")
        return
    col = [[oct_hull("r", 0.64, 0, 4.09)], [oct_hull("c", 0.64, 0, 3.27)], [oct_hull("l", 2.0, -2.14, 0.12)]]
    for o, c in zip(objs, col):
        i = export_fbx(o, collisions=c)
        print("export", i["name"], i["tris"], i["size_cm"])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--only", default="")
    ap.add_argument("--size", type=int, default=0)
    ap.add_argument("--reuse", action="store_true", help="既存テクスチャを使い、メッシュと JSON だけ書き直す")
    a = ap.parse_args()
    for nm, f in (("r44", gen_r44), ("ammo", gen_ammo)):
        if not a.only or nm in a.only.lower().split(","):
            reset(1)
            mats._CH.clear()
            f(a)


if __name__ == "__main__":
    main()
