"""TIDEWALL: LG-2 LINE GAUNTLET (索発射籠手) + 鉤 + 装備帯
  SM_LG2_{Base,Drum,Needle,TubeSlide,Lamp}_{R,L} / SM_Hook_{Closed,Open} / T_LG2 / Data/LG2.json
  SM_Rig_Belt / T_Rig / Data/RIG.json

形状は cm で組み, 最後に 0.01 倍してメートルにする。座標は手 (gen_hands) と同じ:
原点 O=握り規格の中心, +X=指す方向, +Z=親指側, 右手の甲は -Y。前腕の断面角 a は 0=親指側, 90=手の甲側。
左手用は Y 反転で作り, 銘板と計器盤だけ UV を裏返して文字を正しく読めるようにする。

  python gen_gauntlet.py [--preview] [--only lg2|rig] [--no-bake] [--no-shots] [--size 4096]
"""
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

import gen_hands as GH  # noqa: E402
from twlib import *  # noqa: E402,F403
from twlib.mats import FONT_COND, FONT_SERIF  # noqa: E402
from twlib.paths import PREVIEW, TEX  # noqa: E402

CY, CZ = 0.4, 0.8                                             # 前腕の軸
T_BR, T_CH = .30, .16                                         # 革の厚み, 鋼板の厚み


# ================================================================ 補助
def axes(x):
    by, bz = GH.sleeve_axes(x)
    return float(by), float(bz)


def surf(x, a, off=0.0):
    """袖の表面から off だけ外の点"""
    by, bz = axes(x)
    r = math.radians(a)
    return Vector((x, CY - (by + off) * math.sin(r), CZ + (bz + off) * math.cos(r)))


def frame(x, a, off=0.0):
    """表面に立つ局所枠 (X=腕の向き, Y=角度の減る向き, Z=外向き)"""
    by, bz = axes(x)
    r = math.radians(a)
    n = Vector((0, -math.sin(r) / by, math.cos(r) / bz)).normalized()
    m = Matrix.Identity(4)
    for i, v in enumerate((Vector((1, 0, 0)), n.cross(Vector((1, 0, 0))), n, surf(x, a, off))):
        for k in range(3):
            m[k][i] = v[k]
    return m


def put(ob, m):
    ob.data.transform(m)
    ob.data.update()
    return ob


def par(ob, fn):
    """縫い目や撚りに使う媒介変数 (cm) を頂点属性に持たせる"""
    me = ob.data
    at = me.attributes.get("par") or me.attributes.new("par", "FLOAT_VECTOR", "POINT")
    at.data.foreach_set("vector", np.array([fn(v.co) for v in me.vertices], np.float32).ravel())
    return ob


def loft(rings, name, mat, caps=(True, True), closed=False):
    n = len(rings[0])
    v = [tuple(p) for r in rings for p in r]
    f = []
    R = len(rings)
    for i in range(R if closed else R - 1):
        a, b = i * n, ((i + 1) % R) * n
        f += [(a + k, a + (k + 1) % n, b + (k + 1) % n, b + k) for k in range(n)]
    if not closed:
        if caps[0]:
            f.append(tuple(range(n))[::-1])
        if caps[1]:
            f.append(tuple((R - 1) * n + k for k in range(n)))
    ob = mesh_obj(name, v, f, mat)
    clean(ob, 1e-6)
    return smooth(ob, 38)


def rrect(w, h, r, seg=3, cx=0.0, cy=0.0):
    return [(x + cx, y + cy) for x, y in rounded([(-w / 2, -h / 2), (w / 2, -h / 2), (w / 2, h / 2), (-w / 2, h / 2)], r, seg)]


def arcslot(r0, r1, mid, half, n=5, r=.12):
    A = np.radians(np.linspace(mid - half, mid + half, n))
    p = [(r1 * math.cos(t), r1 * math.sin(t)) for t in A] + [(r0 * math.cos(t), r0 * math.sin(t)) for t in A[::-1]]
    k = [0] * len(p)
    for i in (0, n - 1, n, 2 * n - 1):
        k[i] = r
    return rounded(p, k, 1)


def shell(name, A, X, off, inner, mat, band=None, band_mat=None, flat=False):
    """腕に巻く板。A=角度の列, X(a)=各行の x, off(i, j)=外面の高さ, inner=縁を折り込む深さ。
    裏は見えないので開いたまま"""
    na, nx = len(A), len(X(A[0]))
    V, P = [], []
    arc = np.concatenate([[0], np.cumsum([(surf(-17, A[k + 1]) - surf(-17, A[k])).length for k in range(na - 1)])])
    for i, a in enumerate(A):
        xs = X(a)
        for j, x in enumerate(xs):
            V.append(surf(x, a, off(i, j)))
            dx, da = min(x - xs[0], xs[-1] - x), min(arc[i], arc[-1] - arc[i])
            P.append((arc[i] if dx < da else x, min(dx, da), 1.0))
    F, idx = [], lambda i, j: i * nx + j
    fm = []
    for i in range(na - 1):
        for j in range(nx - 1):
            F.append((idx(i, j), idx(i + 1, j), idx(i + 1, j + 1), idx(i, j + 1)))
            fm.append(bool(band and (i < band or j < band or i >= na - 1 - band or j >= nx - 1 - band)))
    loop = [idx(i, 0) for i in range(na)] + [idx(na - 1, j) for j in range(1, nx)] + [idx(i, nx - 1) for i in range(na - 2, -1, -1)] + [idx(0, j) for j in range(nx - 2, 0, -1)]
    b0 = len(V)
    for v in loop:
        i, j = divmod(v, nx)
        V.append(surf(X(A[i])[j], A[i], inner))
        P.append((P[v][0], -.05, 1.0))
    n = len(loop)
    for k in range(n):
        F.append((loop[(k + 1) % n], loop[k], b0 + k, b0 + (k + 1) % n))
        fm.append(bool(band))
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(v) for v in V], [], F)
    ob = link(bpy.data.objects.new(name, me))
    c = sum((p.normal.dot(p.center - Vector((p.center.x, CY, CZ))) for p in me.polygons[:20]), 0.0)
    if c < 0:
        me.flip_normals()
    me.materials.append(mat)
    if band_mat:
        me.materials.append(band_mat)
        me.polygons.foreach_set("material_index", [int(b) for b in fm])
    at = me.attributes.new("par", "FLOAT_VECTOR", "POINT")
    at.data.foreach_set("vector", np.array(P, np.float32).ravel())
    return smooth(ob, 40)


def rivet(m, r=.17, h=.085, mat=None, seg=8):
    return put(open_bottom(lathe([(0, r), (h * .55, r * .86), (h * 1.05, 0)], seg, "Z", name="rv", mat=mat)), m)


def open_bottom(ob):
    """見えない底の円板を抜く"""
    import bmesh
    b = bmesh.new()
    b.from_mesh(ob.data)
    bmesh.ops.delete(b, geom=[f for f in b.faces if f.normal.z < -.9], context="FACES_ONLY")
    b.to_mesh(ob.data)
    b.free()
    return smooth(ob, 60)


def screw(m, r=.17, mat=None):
    return put(open_bottom(lathe([(0, r), (.06, r), (.085, 0)], 8, "Z", name="sc", mat=mat)), m)


def curve(pts, n=5):
    P = [Vector(p) for p in pts]
    o = []
    for i in range(len(P) - 1):
        a, b, c, d = P[max(i - 1, 0)], P[i], P[i + 1], P[min(i + 2, len(P) - 1)]
        for t in np.arange(n) / n:
            o.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return o + [P[-1]]


def wire(pts, r, mat, seg=8, name="wire", closed=False):
    ob = sweep(pts, circle(r, seg), name, mat, up=(0.123, .3, .9), closed=closed)
    ob.data.shade_smooth()
    return smooth(ob, 50)


def hexnut(m, r, h, mat, hole=0):
    return put(cyl(r, h, axis="Z", segments=6, name="hex", mat=mat, chamfer=min(r, h) * .14), m)


def fuse(P, name):
    """丸い部品をなめらかな法線にそろえてから結合する (旋盤形状は平面陰影のまま出てくる)"""
    ang = dict(coil=80, buckle=70, pipe=65, pipe2=70, cage=80, eye=70, jhook=60, stud=60, rv=75, sc=60, bracer=40, bracer_in=60, claw=32, hex=40, prong=50)
    for o in P:
        smooth(o, ang.get(o.name.split(".")[0], 50))
    return join(P, name)


def cm(ob):
    ob.data.transform(Matrix.Scale(.01, 4))
    ob.data.update()
    return ob


T = Matrix.Translation
PASSES = tuple(sys.argv[sys.argv.index("--passes") + 1].split(",")) if "--passes" in sys.argv else ("BC", "ORM", "N")


# ================================================================ 刻印
def house_mark(d, x, y, s, fill=255, w=None):
    """水門の枠の下に三本の波"""
    w = w or max(2, int(s * .055))
    d.rectangle([x + .12 * s, y, x + .88 * s, y + .50 * s], outline=fill, width=w)
    d.line([x + .5 * s, y, x + .5 * s, y + .32 * s], fill=fill, width=w)
    d.rectangle([x + .27 * s, y + .30 * s, x + .73 * s, y + .37 * s], fill=fill)
    for k in range(3):
        yy = y + (.66 + .15 * k) * s
        d.line([(x + s * t, yy + s * .035 * math.sin(t * math.tau * 3)) for t in np.linspace(0, 1, 60)], fill=fill, width=w, joint="curve")


def stamps():
    from PIL import Image, ImageDraw, ImageFont
    D = PREVIEW / "stamps"
    D.mkdir(parents=True, exist_ok=True)

    def save(im, n):
        Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(D / f"{n}.png")
        return D / f"{n}.png"
    f = lambda p, s: ImageFont.truetype(p, s)
    im = Image.new("L", (1560, 760), 0)                       # 銘板 3.9 x 1.9 cm
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([36, 36, 1523, 723], 60, outline=255, width=10)
    house_mark(d, 120, 120, 250)
    def fit(y, t, z, w, x=440):                               # 幅 w に収まる大きさで書く
        while f(FONT_COND, z).getlength(t) > w:
            z -= 1
        d.text((x, y), t, font=f(FONT_COND, z), fill=255)
    fit(100, "HOHENWEHR ARSENAL", 100, 980)
    fit(210, "LG-2 LINE GAUNTLET", 100, 980)
    d.line([440, 338, 1440, 338], fill=255, width=6)
    fit(366, "LINE 4.0 mm  60 m  320 kg", 76, 980)
    d.line([110, 480, 1450, 480], fill=255, width=6)
    d.text((118, 520), "SERIAL", font=f(FONT_COND, 62), fill=255)
    d.text((380, 500), "HW-L 00217", font=f(FONT_SERIF, 118), fill=255)
    d.text((1130, 520), "INSP. IV", font=f(FONT_COND, 62), fill=255)
    out = {"plate": save(im, "lg2_plate")}
    N = 1200                                                  # 計器盤: 0 が左下 (-135 度), 時計回り 270 度
    im, red = Image.new("L", (N, N), 0), Image.new("L", (N, N), 0)
    d, dr = ImageDraw.Draw(im), ImageDraw.Draw(red)
    c = N / 2
    P = lambda t, r: (c + r * math.sin(math.radians(t)), c - r * math.cos(math.radians(t)))
    for k in range(61):
        t = -135 + 270 * k / 60
        L = 92 if k % 10 == 0 else 62 if k % 5 == 0 else 38
        d.line([P(t, 540), P(t, 540 - L)], fill=255, width=13 if k % 10 == 0 else 7)
    d.arc([c - 548, c - 548, c + 548, c + 548], 135, 405, fill=255, width=9)
    for k in range(7):
        t = -135 + 45 * k
        s = str(k * 10)
        ft = f(FONT_COND, 112)
        b = ft.getbbox(s)
        x, y = P(t, 370)
        d.text((x - (b[0] + b[2]) / 2, y - (b[1] + b[3]) / 2), s, font=ft, fill=255)
    for s, y, z in (("BAR", 742, 84), ("LINE GAS", 846, 46), ("HOHENWEHR", 1010, 40)):
        ft = f(FONT_COND, z)
        b = ft.getbbox(s)
        d.text((c - (b[0] + b[2]) / 2, y), s, font=ft, fill=255)
    dr.arc([c - 500, c - 500, c + 500, c + 500], -90 + 90, -90 + 135, fill=255, width=46)
    out["dial"], out["red"] = save(im, "lg2_dial"), save(red, "lg2_red")
    im = Image.new("L", (600, 600), 0)
    house_mark(ImageDraw.Draw(im), 60, 50, 480, w=30)
    out["mark"] = save(im, "lg2_mark")
    return out


# ================================================================ 手続き型の材質 (ベイク元)
def fbm(g, f, d=5, s=0.0, r=.6):
    return g.noise(g.pos(f, (s, s * .7, s * 1.3)), 1.0, d, r)


def grime(g, dist=.004, lo=.30, hi=.88):
    return g.mul(g.inv(g.ramp(g.ao(dist, 3), lo, hi)), g.ramp(fbm(g, 160, 4, 9), .25, .65, .55, 1.0))


def metal(g, base, bright, r0, r1, dark=(.030, .026, .020), wear=.45, wr=.0005, scr=70.0, dirX=(1, 0, 0), grain=.10, rust=0.0, h=None):
    n = fbm(g, 90, 6)
    n2 = fbm(g, 24, 4, 3)
    w = g.wear(wr, wear)
    s = g.scratches(scr, dirX)
    gr = grime(g)
    c = g.mix(g.mix(base, [min(1, x * 1.45) for x in base], n), bright, g.max(w, g.mul(s, .40)))
    r = g.lerp(g.lerp(r0, r1, g.ramp(g.add(g.mul(n, .5), g.mul(n2, .5)), .3, .7)), max(.2, r0 - .14), w)
    m = 1.0
    if rust:
        rs = g.mul(g.ramp(g.add(n2, g.mul(gr, .35)), .66 - rust * .2, .80), g.inv(w))
        c = g.mix(c, g.mix((.085, .030, .012), (.21, .080, .026), n), rs)
        r, m = g.lerp(r, .82, rs), g.inv(g.mul(rs, .9))
    c = g.mix(c, dark, g.mul(gr, .80))
    r = g.lerp(r, .78, g.mul(gr, .7))
    ht = g.sub(g.mul(n, grain), g.mul(s, .35))
    if h is not None:
        ht = g.add(ht, h)
    return dict(base=c, rough=r, metal=m, normal=g.bump(ht, .00006, .8, g.round_edges(.00035)))


def leather(g, base, worn, d0=.30, stitch=True, pitch=.34, thread=(.27, .175, .085), extra=None, f=900.0, rubk=.42):
    """革: しぼ・しわ・こすれ・縁の捻引き・糸目 (媒介変数 par = 縁に沿う長さ, 縁までの距離)"""
    at = g.node("ShaderNodeAttribute", attribute_name="par")
    sp = g.node("ShaderNodeSeparateXYZ")
    g.put(sp.inputs[0], at.outputs["Vector"])
    t, d, fl = sp.outputs
    n, n2 = fbm(g, 55, 5), fbm(g, 260, 4, 5)
    peb = g.ramp(g.voronoi(g.pos(f), 1.0, "DISTANCE_TO_EDGE"), .0, .16)
    wob = g.node("ShaderNodeVectorMath", operation="ADD")
    g.put(wob.inputs[0], g.pos(150))
    nn = g.node("ShaderNodeTexNoise")
    g.put(nn.inputs["Vector"], g.pos(300))
    g.put(wob.inputs[1], nn.outputs["Color"])
    crk = g.mul(g.inv(g.ramp(g.voronoi(wob.outputs[0], 1.0, "DISTANCE_TO_EDGE"), .0, .05)), g.ramp(n, .45, .65))
    w = g.wear(.0011, .52, 160)
    rub = g.mul(g.ramp(g.add(n, g.mul(g.sub(n2, .5), .5)), .52, .74), rubk)
    gr = grime(g, .006, .25, .85)
    c = g.mix(base, [x * 1.7 for x in base], g.ramp(n, .3, .75))
    c = g.mix(c, worn, g.max(g.mul(w, .8), rub))
    c = g.mix(c, [x * .35 for x in base], g.add(g.mul(crk, .45), g.mul(g.inv(peb), .25)))
    r = g.add(g.lerp(.44, .64, n), g.mul(g.sub(n2, .5), .16))
    h = g.sub(g.sub(g.mul(peb, .10), g.mul(crk, .16)), g.mul(g.sub(n2, .5), .10))
    line = lambda c0, a, b: g.mul(g.ramp(g.math("ABSOLUTE", g.sub(d, c0)), a, b, 1.0, 0.0), fl)
    crease = line(.13, .015, .05)
    h = g.sub(h, g.mul(crease, .45))
    c = g.mix(c, [x * .3 for x in base], g.mul(crease, .6))
    if stitch:
        ph = g.math("FRACT", g.math("DIVIDE", t, pitch))
        dash = g.ramp(g.math("ABSOLUTE", g.sub(ph, .42)), .30, .37, 1.0, 0.0)
        st = g.mul(line(d0, .024, .040), dash)
        gv = line(d0, .03, .12)
        hole = g.mul(line(d0, .025, .045), g.inv(g.ramp(g.math("ABSOLUTE", g.sub(ph, .92)), .04, .10)))
        c = g.mix(c, [x * .25 for x in base], g.max(g.mul(gv, .45), hole))
        c = g.mix(c, g.mix(thread, [x * .55 for x in thread], n2), st)
        r = g.lerp(r, .8, st)
        h = g.add(g.sub(h, g.add(g.mul(gv, .55), g.mul(hole, .5))), g.mul(st, 1.0))
    if extra is not None:
        h = g.sub(h, g.mul(extra(g), .8))
        c = g.mix(c, [x * .3 for x in base], g.mul(extra(g), .55))
    c = g.mix(c, (.016, .012, .009), g.mul(gr, .75))
    dust = g.mul(g.ramp(fbm(g, 38, 5, 17), .54, .74), .22)
    c = g.mix(c, (.13, .105, .075), dust)
    return dict(base=c, rough=r, metal=0.0, normal=g.bump(h, .00035, .9, g.round_edges(.0009)))


def paint(g, col, primer=(.20, .060, .035), r0=.36, r1=.52, chips=.5):
    n, n2 = fbm(g, 60, 6), fbm(g, 420, 5, 4)
    w = g.wear(.0007, .50)
    spots = g.ramp(g.add(g.mul(fbm(g, 130, 5, 8), .75), g.mul(n2, .25)), .70 - chips * .08, .72 - chips * .08)
    ch = g.max(w, spots)
    ring = g.sub(g.ramp(g.add(w, g.mul(spots, .8)), .04, .30), g.mul(ch, .7))
    s = g.scratches(65, (1, 0, 0), seed=4)
    gr = grime(g)
    c = g.mix(g.mix(col, [min(1, x * 1.35 + .008) for x in col], n), primer, g.max(ring, g.mul(s, .25)))
    c = g.mix(c, g.mix((.30, .29, .27), (.11, .085, .065), n2), ch)
    c = g.mix(c, (.022, .019, .014), g.mul(gr, .75))
    r = g.lerp(g.lerp(r0, r1, n), .40, ch)
    r = g.lerp(r, .8, g.mul(gr, .7))
    h = g.sub(g.sub(g.mul(n2, .12), g.mul(ch, .7)), g.mul(s, .25))
    return dict(base=c, rough=r, metal=g.mul(ch, .95), normal=g.bump(h, .00006, .8, g.round_edges(.0005)))


def twist(g):
    """ワイヤロープの撚り (par = 長さ, 断面の角度 0..1)"""
    at = g.node("ShaderNodeAttribute", attribute_name="par")
    sp = g.node("ShaderNodeSeparateXYZ")
    g.put(sp.inputs[0], at.outputs["Vector"])
    t, a, _ = sp.outputs
    q = g.math("FRACT", g.add(g.math("DIVIDE", t, .22), g.mul(a, 6.0)))
    st = g.math("SINE", g.mul(q, math.pi))
    q2 = g.math("FRACT", g.add(g.math("DIVIDE", t, .055), g.mul(a, 18.0)))
    return st, g.math("SINE", g.mul(q2, math.pi))


BRASS, BRASS_D = (.47, .315, .135), (.070, .048, .022)


def materials(st, F, keys=None):
    """F: 銘板・計器盤・刻印の置き場所 (m) の辞書。keys を渡すとその材質だけ作る"""
    M = {}

    def add(k, fn):
        if keys is None or k in keys:
            M[k] = proc_mat("L_" + k, fn)
    add("bracer", lambda g: leather(g, (.050, .0215, .0100), (.17, .082, .040), extra=lambda g: g.stamp(st["mark"], *F["mark"])))
    add("strap", lambda g: leather(g, (.030, .018, .011), (.13, .075, .042), d0=.17, pitch=.30))
    add("belt", lambda g: leather(g, (.052, .024, .0115), (.145, .078, .042), d0=.32, rubk=.26))
    add("holster", lambda g: leather(g, (.040, .0205, .011), (.130, .072, .040), rubk=.26, d0=.34, extra=(lambda g: g.stamp(st["mark"], *F["hmark"])) if "hmark" in F else None))
    add("pouch", lambda g: leather(g, (.030, .0175, .0105), (.115, .066, .038), d0=.26, rubk=.26))
    add("inside", lambda g: dict(base=g.mix((.020, .013, .009), (.05, .033, .02), fbm(g, 90, 5)), rough=.85, metal=0.0, normal=g.bump(fbm(g, 500, 4), .0002, .6)))
    add("steel", lambda g: metal(g, (.058, .060, .064), (.46, .45, .43), .38, .54, rust=.35, wear=.42))
    add("satin", lambda g: metal(g, (.50, .49, .47), (.62, .61, .59), .26, .42, wear=.35, scr=110, dirX=(0, 1, 0)))
    add("dark", lambda g: metal(g, (.036, .037, .040), (.40, .39, .37), .42, .58, wear=.36))
    add("brass", lambda g: metal(g, BRASS, (.80, .60, .31), .26, .46, dark=BRASS_D, wear=.42))
    add("copper", lambda g: metal(g, (.55, .235, .12), (.80, .42, .26), .28, .48, dark=(.055, .032, .020), wear=.35))
    add("teal", lambda g: paint(g, (.026, .078, .080), chips=.62))
    add("oxide", lambda g: paint(g, (.150, .028, .018), primer=(.30, .27, .22), chips=.35))

    def cable(g):
        s, s2 = twist(g)
        n = fbm(g, 200, 4)
        c = g.mix((.040, .036, .031), g.mix((.30, .29, .275), (.43, .42, .40), n), g.ramp(s, .25, .8))
        return dict(base=c, rough=g.lerp(.60, .34, s), metal=g.ramp(s, .1, .45, .5, 1.0), normal=g.bump(g.add(s, g.mul(s2, .22)), .00045, 1.0))
    add("cable", cable)

    def screen(g):
        n = fbm(g, 45, 5)
        s = g.scratches(40, (1, 0, 0), seed=2)
        return dict(base=g.mix((.0045, .0055, .0060), (.012, .013, .013), g.max(g.ramp(n, .5, .8), s)), rough=g.add(.10, g.mul(g.ramp(n, .4, .8), .16)), metal=0.0,
                    normal=g.round_edges(.0003))
    add("screen", screen)

    def plate(g):
        m = g.stamp(st["plate"], *F["plate"])
        b = metal(g, BRASS, (.82, .63, .33), .24, .44, dark=BRASS_D, wear=.3)
        ge = g.node("ShaderNodeNewGeometry")
        nz = g.node("ShaderNodeVectorMath", operation="DOT_PRODUCT")
        g.put(nz.inputs[0], ge.outputs["True Normal"])
        g.put(nz.inputs[1], tuple(F["plate"][4]))
        top = g.ramp(nz.outputs["Value"], .85, .95)
        bk = g.mul(top, g.inv(m))
        n = fbm(g, 300, 5)
        b["base"] = g.mix(b["base"], g.mix((.012, .011, .010), (.035, .030, .024), n), g.mul(bk, .93))
        b["rough"] = g.lerp(b["rough"], .62, bk)
        b["metal"] = g.sub(1.0, g.mul(bk, .85))
        b["normal"] = g.bump(g.add(g.mul(m, 1.0), g.mul(n, .10)), .00018, .8, g.round_edges(.0004))
        return b
    add("plate", plate)

    def dial(g):
        k, r = g.stamp(st["dial"], *F["dial"]), g.stamp(st["red"], *F["dial"])
        n = fbm(g, 260, 5)
        c = g.mix((.58, .53, .41), (.46, .39, .26), g.ramp(n, .35, .75))
        c = g.mix(c, (.42, .035, .018), r)
        c = g.mix(c, (.014, .013, .012), k)
        return dict(base=c, rough=g.lerp(.34, .5, n), metal=0.0, normal=g.bump(g.mul(k, .4), .00004, .6))
    add("dial", dial)
    add("needle", lambda g: dict(base=(.018, .016, .015), rough=.38, metal=.2))
    return M


def lamp_mat():
    m = bpy.data.materials.get("MI_Lamp")
    if m:
        return m
    m = proc_mat("MI_Lamp", lambda g: dict(base=(.85, .42, .10), rough=.18, metal=0.0, emit=(1.0, .46, .10), emit_strength=2.2))
    return m


# ================================================================ LG-2 (右手, cm)
DX, DA = -19.4, 97.0                                          # 胴 (ドラム) の中心
SX, SA = -16.6, 20.0                                          # 表示器
GX, GA_ = -11.05, 20.0                                        # 計器
PX, PA = -22.45, 13.0                                         # 銘板
LX, LA = -22.45, 50.0                                         # 灯
BA = 158.0                                                    # 圧力瓶の角度
ZC, LC = .92, 2.35                                            # 索の高さと横ずれ
CH = T_BR + T_CH
F_DR = frame(DX, DA, CH)
TUBE = F_DR @ T((0, LC, ZC))                                  # 発射筒の軸 (x は DX からの差)
F_TB = T((-DX, 0, 0)) @ TUBE                                  # x を絶対値で書ける枠
F_SC = frame(SX, SA, CH) @ T((0, 0, 1.02))                    # 表示器の縁の上面
F_GA = frame(GX, GA_, CH)
F_PL = frame(PX, PA, CH) @ T((0, 0, .16))
F_LA = frame(LX, LA, CH)
STROKE = 2.2
DIAL_Z, NEED_Z = .43, .50
HOOK_X = -15.0


def build_base(M):
    P = []
    A_ = lambda o: P.append(o) or o
    # --- 革の腕当て
    A = np.unique(np.r_[np.linspace(-62, 232, 29), [-54, 224]])
    XS = [-25.0, -24.4, -22, -19.5, -17, -14.5, -12, -9.6, -9.0]

    def bx(a):
        t = GH.ss(np.array(min(a + 62, 232 - a)), 0, 16)      # 開きの角を丸める
        return [-25.0 + (1 - t) * .9] + [x + (1 - t) * (.6 if x < -22 else -.6 if x > -12 else 0) for x in XS[1:-1]] + [-9.0 - (1 - t) * .9]
    A_(shell("bracer", A, bx, lambda i, j: T_BR, -.08, M["bracer"]))
    Ai = np.linspace(-61.9, 231.9, 16)                        # 肘側の口から見える裏面 (内向き)
    v = [surf(bx(a)[0] + dx, a, o) for dx, o in ((.01, -.06), (1.6, -.10)) for a in Ai]
    A_(mesh_obj("bracer_in", v, [(k, k + 1, k + 17, k + 16) for k in range(15)], M["inside"], True))
    # --- 鋼の台座と真鍮の縁
    A2 = np.r_[-14, -7.5, -7.2, np.linspace(4, 114, 12), 119.2, 119.5, 126]

    def cx(a):
        t = 1 - GH.ss(np.array(min(a + 14, 126 - a)), 0, 9)
        x0, x1 = -24.0 + t * .9, -9.75 - t * .9
        return [x0, x0 + .55, x0 + .58, *np.linspace(x0 + 2.2, x1 - 2.2, 5), x1 - .58, x1 - .55, x1]
    n2 = len(A2)
    A_(shell("chassis", A2, cx, lambda i, j: T_BR + (.21 if (i < 2 or j < 2 or i >= n2 - 2 or j >= 9) else T_CH), .1, M["steel"], 1, M["brass"]))
    for k in range(7):                                        # 縁の鋲
        x = -22.6 + k * 1.92
        for a in (-10.8, 122.8):
            A_(rivet(frame(x, a, T_BR + .20), mat=M["steel"]))
    for a in (4, 30, 62, 80, 100, 114):
        A_(rivet(frame(-23.72, a, T_BR + .20), mat=M["steel"]))
    for a in (-2, 40, 56, 92, 108):
        A_(rivet(frame(-10.03, a, T_BR + .20), mat=M["steel"]))
    # --- 革帯 3 本と尾錠 (掌側)
    for x in (-11.4, -16.9, -22.4):
        sp = lambda w, L: (lambda a: [x - w, x - w + .16, x, x + w - .16, x + w])
        A_(shell("strap", np.linspace(208, 326, 11), sp(.80, 0), lambda i, j: T_BR + .17, .02 + T_BR - .06, M["strap"]))
        A_(shell("tail", np.linspace(207, 246, 6), lambda a: [x - .72 * (1 - .9 * max(0, (212 - a) / 5)), x + .72 * (1 - .9 * max(0, (212 - a) / 5))], lambda i, j: T_BR + .36, T_BR + .12, M["strap"]))
        A_(shell("keeper", [218, 221, 226, 229], lambda a: [x - 1.0, x + 1.0], lambda i, j: T_BR + (.50 if 0 < i < 3 else .44), .2, M["strap"]))
        m = frame(x, 246, T_BR + .40)
        A_(put(wire([(p[0], p[1], 0) for p in rrect(2.3, 1.75, .35, 1)], .135, M["brass"], 6, "buckle", True), m))
        A_(put(box((.20, 1.75, .13), (0, .05, .13), "prong", M["brass"], .04, 1), m))
        A_(put(cyl(.17, 2.0, (0, -.86, .02), "X", 8, "roller", M["steel"]), m))
        for dx in (-.42, .42):
            A_(rivet(frame(x + dx, 318, T_BR + .16), .15, .07, M["brass"]))
    # --- 表示器の枠 7.0 x 4.2
    R = lambda w, h, r, z: [Vector((x, y, z)) for x, y in rrect(w, h, r, 3)]
    b = A_(put(loft([R(8.3, 5.4, .75, -1.75), R(8.3, 5.4, .75, -.95), R(8.05, 5.15, .7, -.80), R(8.05, 5.15, .7, -.12), R(7.85, 4.95, .62, 0), R(7.30, 4.50, .36, 0), R(7.0, 4.2, .22, -.14), R(7.0, 4.2, .22, -.26)],
                    "bezel", M["teal"], (True, False)), F_SC))
    A_(put(mesh_obj("scr", R(7.0, 4.2, .22, -.26), [tuple(range(16))], M["screen"]), F_SC))
    for sx in (-1, 1):
        for sy in (-1, 1):
            A_(screw(F_SC @ T((sx * 3.72, sy * 2.28, 0)), .13, M["brass"]))
            A_(rivet(F_SC @ T((sx * 3.55, sy * 2.62, -.95)) @ Matrix.Rotation(0, 4, "X"), .16, .10, M["steel"]))
        for k in range(3):                                    # 放熱の羽根
            A_(put(box((.10, 3.0, .38), (sx * (4.10 + .0), 0, -.52 + (k - 1) * .0), "fin", M["teal"]) if k == 0 else box((.09, .5, .10), (sx * 4.06, (k - 1.5) * 3.6, -.45), "lug", M["brass"], .02, 1), F_SC))
    # --- 計器
    A_(put(lathe([(-1.0, 1.30), (.30, 1.30), (.36, 1.38), (.60, 1.38), (.70, 1.28), (.70, 1.12), (.40, 1.06), (.40, 0)], 24, "Z", name="gcase", mat=M["brass"]), F_GA))
    A_(put(mesh_obj("dial", [(1.07 * math.cos(t), 1.07 * math.sin(t), DIAL_Z) for t in np.arange(24) * math.tau / 24], [tuple(range(24))], M["dial"]), F_GA))
    A_(put(cyl(.32, .5, (1.45, 0, -.25), "X", 6, "gfit", M["steel"], .03), F_GA @ Matrix.Rotation(math.radians(-62), 4, "Z")))
    # --- 銘板
    A_(put(plate(rrect(1.9, 3.9, .22, 3), .64, -.30, "nplate", M["plate"], plane="XY", bevel=.03, seg=1), F_PL))
    for sx in (-1, 1):
        for sy in (-1, 1):
            A_(rivet(F_PL @ T((sx * .74, sy * 1.74, .02)), .095, .055, M["steel"], 6))
    # --- 灯の台とかご
    A_(put(lathe([(-.45, .74), (.10, .74), (.16, .68), (.16, .60), (.34, .58), (.40, .53), (.40, .44), (.10, .42), (.10, 0)], 18, "Z", name="lbase", mat=M["brass"]), F_LA))
    for r in (0, 90):
        c = [(math.cos(t) * .56, 0, .30 + math.sin(t) * .62) for t in np.linspace(0, math.pi, 7)]
        A_(put(wire(c, .045, M["steel"], 5, "cage"), F_LA @ Matrix.Rotation(math.radians(r + 45), 4, "Z")))
    # --- 胴の容器と透かし蓋
    cup = lathe([(-1.35, 3.2), (1.42, 3.2), (1.60, 3.06), (1.60, 2.90), (.12, 2.90), (.12, 0)], 32, "Z", name="cup", mat=M["teal"])
    cut(cup, box((3.0, .62, .62), (2.9, LC, ZC), "notch", M["teal"]))
    A_(put(cup, F_DR))
    cov = plate(rounded([(3.2 * math.cos(t), 3.2 * math.sin(t)) for t in np.arange(32) * math.tau / 32], 0), .20, 1.70, "cover", M["steel"],
                holes=[arcslot(1.05, 2.62, 30 + 60 * k, 21, 4, .22) for k in range(6)] + [[(.66 * math.cos(t), .66 * math.sin(t)) for t in np.arange(16) * math.tau / 16]], plane="XY")
    A_(put(smooth(cov, 35), F_DR))
    A_(put(lathe([(1.55, 3.27), (1.90, 3.27), (1.94, 3.20), (1.94, 2.96), (1.78, 2.90)], 32, "Z", name="ring", mat=M["brass"], closed=True), F_DR))
    for k in range(6):
        t = math.radians(60 * k)
        A_(screw(F_DR @ T((2.86 * math.cos(t), 2.86 * math.sin(t), 1.80)), .15, M["brass"]))
    A_(put(tube(.80, .64, .16, (0, 0, 1.86), "Z", 16, "bush", M["brass"]), F_DR))
    # --- 導索: 双滑車と索
    pl = box((1.9, 2.5, .13), (-16.0, 0, -.42), "pbr", M["steel"], .03, 1)
    A_(put(pl, F_TB))
    A_(put(box((.55, 2.4, .10), (-16.05, 0, .42), "pbr2", M["steel"], .03, 1), F_TB))
    for s in (-1, 1):
        A_(put(lathe([(-.26, .22), (-.26, .48), (0, .37), (.26, .49), (.26, .22)], 16, "Z", (-16.05, s * .54, 0), "pulley", M["brass"], closed=False), F_TB))
        A_(put(hexnut(T((-16.05, s * .54, .52)), .20, .14, M["satin"]), F_TB))
    c = cyl(.16, 4.9, (-16.95, 0, 0), "X", 8, "line", M["cable"])
    par(c, lambda v: (v.x, math.atan2(v.z, v.y) / math.tau % 1, 1))
    A_(put(c, F_TB))
    # --- 発射筒の受け
    A_(put(lathe([(-15.35, .30), (-15.35, .98), (-15.22, 1.12), (-14.80, 1.12), (-14.72, 1.02), (-12.35, 1.02), (-12.28, 1.16), (-11.70, 1.16), (-11.60, 1.06), (-11.60, .95), (-12.6, .95)],
                 24, "X", name="recv", mat=M["dark"]), F_TB))
    A_(put(lathe([(-13.68, 1.0), (-13.66, 1.10), (-13.44, 1.10), (-13.42, 1.0)], 24, "X", name="rband", mat=M["brass"]), F_TB))
    for x in (-14.75, -12.0):
        A_(put(box((.62, 1.5, 1.35), (x, 0, -1.25), "saddle", M["steel"], .06, 1), F_TB))
    A_(put(box((.44, 3.36, .56), (-12.0, 0, .22), "guide", M["dark"], .10, 1), F_TB))
    A_(put(box((.40, .95, .52), (-14.75, 1.30, .22), "guide2", M["dark"], .08, 1), F_TB))
    # --- 棹の先の曲柄 (胴の歯止め)
    lev = plate(rounded([(-.30, -.55), (.32, -.60), (.42, .62), (0, .95), (-.42, .62)], .22, 2), .14, .0, "crank", M["brass"], plane="XY", bevel=.025, seg=1)
    A_(put(lev, F_TB @ T((-16.75, 1.42, .47))))
    A_(put(cyl(.17, .75, (-16.75, 1.02, .24), "Z", 8, "cpin", M["steel"], .03), F_TB))
    A_(put(cyl(.13, .34, (-16.75, 1.95, .42), "Z", 8, "cpin2", M["satin"], .03), F_TB))
    # --- 圧力瓶
    FB = T((17, 0, 0)) @ frame(-17, BA, T_BR + 1.22)
    A_(put(lathe([(-22.7, 0), (-22.62, .52), (-22.35, .88), (-21.9, 1.08), (-21.4, 1.15), (-14.3, 1.15), (-13.8, 1.10), (-13.3, .90), (-13.0, .60), (-12.85, .46), (-12.6, .46)], 20, "X", name="bottle", mat=M["oxide"]), FB))
    A_(put(lathe([(-12.75, .58), (-12.70, .62), (-12.35, .62), (-12.30, .44), (-11.35, .44), (-11.28, .36), (-11.0, .36)], 14, "X", name="valve", mat=M["brass"]), FB))
    A_(put(cyl(.24, .62, (-11.8, 0, .62), "Z", 8, "vstem", M["brass"], .03), FB))
    A_(put(lathe([(.86, .1), (.86, .62), (.92, .70), (1.06, .70), (1.12, .60), (1.12, 0)], 12, "Z", (-11.8, 0, 0), "vwheel", M["satin"]), FB))
    for x in (-20.4, -14.9):
        A_(put(lathe([(x - .375, 1.14), (x - .375, 1.25), (x + .375, 1.25), (x + .375, 1.14)], 20, "X", name="clamp", mat=M["steel"]), FB))
        A_(put(box((.75, 1.9, .95), (x, 0, -1.05), "cfoot", M["steel"], .06, 1), FB))
        A_(put(box((.62, .42, .52), (x, 1.40, .10), "cear", M["steel"], .05, 1), FB))
        A_(put(hexnut(T((x, 1.40, .42)), .19, .16, M["satin"]), FB))
    # --- 配管: 瓶 → 受け (銅), 受け → 計器 (真鍮)
    p0, p4 = FB @ Vector((-11.05, 0, 0)), F_TB @ Vector((-12.95, -.95, -.25))
    A_(wire(curve([p0, FB @ Vector((-10.55, .25, .05)), surf(-10.75, 142, 1.05), surf(-11.0, 126, .95), surf(-11.9, 110, 1.05), F_TB @ Vector((-12.75, -1.75, -.45)), p4], 4), .17, M["copper"], 7, "pipe"))
    A_(put(cyl(.27, .34, (0, 0, 0), "Y", 6, "pnut", M["brass"], .03), F_TB @ T((-12.95, -1.12, -.28))))
    g1 = F_GA @ Matrix.Rotation(math.radians(-62), 4, "Z") @ Vector((1.72, 0, -.25))
    A_(wire(curve([F_TB @ Vector((-12.0, 1.62, .1)), F_TB @ Vector((-11.75, 1.95, .1)), surf(-11.1, 52, 1.0), g1], 4), .105, M["copper"], 6, "pipe2"))
    if "--tris" in sys.argv:
        from collections import Counter
        c = Counter()
        for o in P:
            c[o.name.split(".")[0]] += tris(o)
        print(c.most_common())
    return fuse(P, "SM_LG2_Base_R")


def build_drum(M):
    P = [lathe([(.18, 0), (.18, 2.74), (.30, 2.78), (.34, 2.72), (.34, 1.12), (1.22, 1.12), (1.22, .50)], 24, "Z", name="spool", mat=M["dark"]),
         lathe([(1.20, .52), (1.98, .52), (2.06, .44), (2.06, .20), (1.96, .16), (1.96, 0)], 16, "Z", name="hub", mat=M["brass"])]
    pr = [(.34, 1.18), (.34, 2.46), (.62, 2.56), (.90, 2.46), (1.10, 2.52)]
    for k in range(4):
        r = 2.36 - k * .32
        pr += [(1.24, r), (1.14, r - .16)]
    c = lathe(pr + [(1.0, 1.08)], 26, "Z", name="coil", mat=M["cable"])
    par(c, lambda v: (math.atan2(v.y, v.x) * 1.8, (math.hypot(v.x, v.y) - 1.08) / .32 * .5 + v.z * .4, 1))
    P.append(smooth(c, 80))
    sp = plate([(2.74 * math.cos(t), 2.74 * math.sin(t)) for t in np.arange(24) * math.tau / 24], .11, 1.34, "spokes", M["steel"],
               holes=[arcslot(.92, 2.40, 72 * k, 28.5, 4, .15) for k in range(5)], plane="XY")
    P.append(smooth(sp, 35))
    return put(fuse(P, "SM_LG2_Drum_R"), F_DR)


def build_slide(M):
    P = [lathe([(-13.15, .76), (-13.15, .87), (-13.08, .91), (-9.1, .91), (-9.1, .76)], 24, "X", name="barrel", mat=M["satin"], closed=True),
         lathe([(-9.35, .80), (-9.35, 1.0), (-9.28, 1.06), (-8.92, 1.06), (-8.85, .98), (-8.55, .97), (-8.2, 1.08), (-7.85, 1.33), (-7.70, 1.40), (-7.58, 1.38), (-7.58, 1.27), (-7.9, 1.05), (-8.3, .84), (-8.6, .77)], 24, "X",
               name="bell", mat=M["brass"], closed=True),
         box((.36, 3.2, .50), (-9.1, 0, .22), "yoke", M["steel"], .08, 1)]
    cut(P[2], cyl(.95, 2, (-9.1, 0, 0), "X", 24, "bore", M["steel"]))
    for s, xe in ((1, -16.9), (-1, -13.4)):
        P.append(cyl(.14, -8.6 - xe, ((xe - 8.6) / 2, s * 1.32, .22), "X", 8, "rod", M["satin"], .03))
        P.append(hexnut(T((-8.78, s * 1.32, .22)) @ Matrix.Rotation(math.pi / 2, 4, "Y"), .25, .20, M["brass"]))
        P.append(hexnut(T((xe + .3, s * 1.32, .22)) @ Matrix.Rotation(math.pi / 2, 4, "Y"), .23, .30, M["brass"]))
    return put(fuse(P, "SM_LG2_TubeSlide_R"), F_TB)


def build_needle(M):
    """0 の目盛り (上から見て左下 -135 度) を指した姿勢で返す。枠は (右, 上, 外)"""
    n = plate([(-.055, -.26), (.055, -.26), (.045, 0), (.012, .86), (-.012, .86), (-.045, 0)], .035, 0, "needle", M["needle"], plane="XY")
    c = lathe([(-.02, .13), (.06, .13), (.09, .09), (.09, 0)], 12, "Z", name="ncap", mat=M["brass"])
    return put(fuse([n, c], "SM_LG2_Needle_R"), Matrix.Rotation(math.radians(135), 4, "Z"))


def build_lamp():
    return put(lathe([(.08, .43), (.36, .43), (.62, .36), (.78, .20), (.83, 0)], 16, "Z", name="SM_LG2_Lamp_R", mat=lamp_mat()), F_LA)


def reading(side_frame, sgn=1):
    """表示の読み方向: 腕を胸の前に横たえて見る。上=手の甲側, 右=腕の後ろ (右腕) / 前 (左腕)"""
    X, L, N = (Vector([side_frame[k][i] for k in range(3)]) for i in range(3))
    return -X, -L, N


def build_hook(M, opened):
    """鉤 13 cm。原点=索の環, +X=飛ぶ向き。爪 4 本は x=11.0 の軸で開く"""
    P = [wire([(math.cos(t) * .40, 0, math.sin(t) * .40) for t in np.arange(12) * math.tau / 12], .125, M["satin"], 7, "eye", True),
         lathe([(.30, .16), (.34, .30), (.62, .36), (.95, .36), (1.0, .26), (1.35, .26), (1.42, .34), (1.9, .34), (1.97, .27), (6.2, .27), (6.28, .36), (6.9, .36), (6.98, .29), (9.6, .29), (9.75, .50), (10.1, .56),
                (11.35, .56), (11.55, .50), (11.75, .42), (12.55, .19), (13.0, 0)], 16, "X", name="shaft", mat=M["dark"]),
         tube(.52, .28, .62, (5.6, 0, 0), "X", 16, "collar", M["brass"], .06)]
    ang = 64.0 if opened else 0.0
    for k in range(4):
        roll = Matrix.Rotation(math.radians(45 + 90 * k), 4, "X")
        ear = box((1.0, .44, .55), (10.95, 0, .60), "ear", M["dark"], .07, 1)
        P.append(put(ear, roll))
        path = [(0, 0, 0), (-.9, 0, .07), (-1.9, 0, .10), (-2.8, 0, .04), (-3.45, 0, -.12), (-3.95, 0, -.42)]
        sc = [1.0, 1.0, .92, .74, .46, .08]
        cl = sweep(path, [(-.13, -.17), (.13, -.17), (.17, 0), (.08, .19), (-.08, .19), (-.17, 0)], "claw", M["satin"], scales=sc)
        smooth(cl, 32)
        h = T((11.0, 0, .84))
        P.append(put(cl, roll @ h @ Matrix.Rotation(math.radians(ang), 4, "Y")))
        P.append(put(cyl(.13, .62, (11.0, 0, .84), "Y", 8, "hpin", M["brass"], .02), roll))
    return fuse(P, "SM_Hook_" + ("Open" if opened else "Closed"))


# ================================================================ UV / ベイク
def atlas(objs, scale=None, margin=.0025):
    """twlib.uv_atlas に材質ごとの倍率を足したもの (銘板などを大きく取る)"""
    for o in objs:
        me = o.data
        if not me.uv_layers:
            me.uv_layers.new(name="UVMap")
    select_only(objs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(60), island_margin=0, area_weight=0.0, correct_aspect=True, scale_to_bounds=False)
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.average_islands_scale()
    bpy.ops.object.mode_set(mode="OBJECT")
    for o in objs:
        me = o.data
        lay = me.uv_layers.active
        a = np.empty(len(me.loops) * 2)
        lay.uv.foreach_get("vector", a)
        a = a.reshape(-1, 2)
        for p in me.polygons:
            k = (scale or {}).get(me.materials[p.material_index].name, 1.0)
            if k != 1.0:
                a[list(p.loop_indices)] *= k
        lay.uv.foreach_set("vector", a.ravel())
    select_only(objs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.pack_islands(rotate=True, margin=margin, shape_method="CONCAVE")
    bpy.ops.object.mode_set(mode="OBJECT")


def to_jpg(name, down=None):
    from PIL import Image
    r = []
    for k in ("BC", "N", "ORM"):
        p = TEX / f"T_{name}_{k}.png"
        if not p.exists():
            continue
        im = Image.open(p).convert("RGB")
        if down and im.width > down:
            im = im.resize((down, down), Image.LANCZOS)
        im.save(TEX / f"T_{name}_{k}.jpg", quality=95, subsampling=0)
        p.unlink()
        r.append((k, im.width, (TEX / f"T_{name}_{k}.jpg").stat().st_size // 1024))
    for im in list(bpy.data.images):
        if im.name.startswith(f"T_{name}_"):
            bpy.data.images.remove(im)
    print("tex", name, r, flush=True)


def crisp_dial(ob, st, fr):
    """計器盤だけは印刷物なので, ベイク後に画像から直接描き直す (文字の縁がノイズで崩れない)"""
    from PIL import Image
    me = ob.data
    i = me.materials.find("L_dial")
    L = [l for p in me.polygons if p.material_index == i for l in p.loop_indices]
    o, u, v, sz, _ = fr
    X = np.array([me.vertices[me.loops[l].vertex_index].co for l in L]) - np.array(o)
    C = np.c_[X @ np.array(u) / sz[0] + .5, X @ np.array(v) / sz[1] + .5, np.ones(len(L))]
    U = np.array([me.uv_layers.active.uv[l].vector for l in L])
    A = np.linalg.lstsq(C, U, rcond=None)[0]                  # 盤面 (0..1) → UV
    bc = Image.open(TEX / "T_LG2_BC.jpg")
    n = bc.width
    lo, hi = np.floor(U.min(0) * n - 4).astype(int), np.ceil(U.max(0) * n + 4).astype(int)
    gx, gy = np.meshgrid(np.arange(lo[0], hi[0]) + .5, np.arange(lo[1], hi[1]) + .5)
    q = (np.stack([gx, gy], -1) / n - A[2]) @ np.linalg.inv(A[:2])
    k = int(np.linalg.norm(A[0]) * n)                         # 盤 1 枚分の画素数に縮めてから読む
    im = [np.asarray(Image.open(st[z]).convert("L").resize((k, k), Image.LANCZOS), float) / 255 for z in ("dial", "red")]
    ix = np.clip((q[..., 0] * k).astype(int), 0, k - 1)
    iy = np.clip(((1 - q[..., 1]) * k).astype(int), 0, k - 1)
    rng = np.random.default_rng(3)
    no = np.zeros((k, k))
    for c, w in ((5, .45), (13, .3), (60, .15), (k, .10)):
        no += w * np.asarray(Image.fromarray(rng.random((c, c)).astype(np.float32)).resize((k, k), Image.BICUBIC))
    rad = np.hypot(q[..., 0] - .5, q[..., 1] - .5) * 2
    t = np.clip((no[iy, ix] - .40) / .28, 0, 1) * .6 + .45 * np.clip((rad - .72) / .3, 0, 1)
    t = np.clip(t, 0, 1)[..., None]
    col = np.array([.56, .51, .39]) * (1 - t) + np.array([.40, .32, .20]) * t
    m = im[1][iy, ix][..., None] * .92
    col = col * (1 - m) + np.array([.36, .030, .016]) * m
    m = im[0][iy, ix][..., None] * .96
    col = col * (1 - m) + np.array([.013, .012, .011]) * m
    ins = rad < 1.02
    sl = (slice(n - hi[1], n - lo[1]), slice(lo[0], hi[0]))
    B = np.array(bc)
    B[sl][::-1][ins] = (GH.srgb(col) * 255 + .5).astype(np.uint8)[ins]
    Image.fromarray(B).save(TEX / "T_LG2_BC.jpg", quality=95, subsampling=0)
    N = np.array(Image.open(TEX / "T_LG2_N.jpg"))
    N[sl][::-1][ins] = (128, 128, 255)
    Image.fromarray(N).save(TEX / "T_LG2_N.jpg", quality=95, subsampling=0)
    print("dial", k, "px", flush=True)


def turn_inside(ob):
    """腕当ての裏面を内向きにする (UV を変えないよう展開とベイクの後で行う)"""
    import bmesh
    i = ob.data.materials.find("L_inside")
    b = bmesh.new()
    b.from_mesh(ob.data)
    bmesh.ops.reverse_faces(b, faces=[f for f in b.faces if f.material_index == i])
    b.to_mesh(ob.data)
    b.free()
    ob.data.update()


def flip_reading(ob, mat, right, normal):
    """左手用: 材質 mat の面の UV を, 銘板の右方向について裏返す (UV は面内で線形なので最小二乗で解く)"""
    me = ob.data
    i = me.materials.find(mat)
    lay = me.uv_layers.active.uv
    fs = [p for p in me.polygons if p.material_index == i]
    big = max(fs, key=lambda p: p.area * (p.normal.dot(normal) > .95))
    fs = [p for p in fs if p.normal.dot(big.normal) > .99 and abs((p.center - big.center).dot(big.normal)) < 2e-4]
    loops = [l for p in fs for l in p.loop_indices]
    X = np.array([me.vertices[me.loops[l].vertex_index].co for l in loops])
    U = np.array([lay[l].vector for l in loops])
    r = np.array(right)
    s = X @ r
    c = (s.max() + s.min()) / 2
    A = np.c_[X - X.mean(0), np.ones(len(X))]
    sol = np.linalg.lstsq(A, U, rcond=None)[0]
    X2 = X - 2 * (s - c)[:, None] * r
    U2 = np.c_[X2 - X.mean(0), np.ones(len(X))] @ sol
    for l, u in zip(loops, U2):
        lay[l].vector = u
    return float(np.abs(A @ sol - U).max())


def one_slot(ob, name):
    """ベイク後はアトラスの 1 材質にまとめる (灯は別スロット)"""
    m = tex_mat("MI_" + name, name, vcol=False)
    me = ob.data
    lam = me.materials.find("MI_Lamp")
    if lam >= 0:
        return
    me.materials.clear()
    me.materials.append(m)
    me.polygons.foreach_set("material_index", [0] * len(me.polygons))
    for a in [a.name for a in me.attributes if a.name == "par"]:
        me.attributes.remove(me.attributes[a])


def mir(v):
    return Vector((v[0], -v[1], v[2]))


def rot_axis_ue(n):
    """Blender の回転軸 → UE の軸 (正の角度が同じ物理回転になる)"""
    return [round(-n[0], 5), round(n[1], 5), round(-n[2], 5)]


def dir_ue(n):
    return [round(n[0], 5), round(-n[1], 5), round(n[2], 5)]


def m3(f):
    return Matrix([list(r[:3]) for r in f][:3])


def stamp_frame(f, w, h, z=0.0, up=None):
    """枠 f の面に置く刻印の (原点, 右, 上, (幅, 高さ), 法線)。up=None なら表示器と同じ読み方向"""
    r, u, n = reading(f)
    if up == "X":
        u, r = Vector((1, 0, 0)), -Vector([f[k][1] for k in range(3)])
    o = f @ Vector((0, 0, z))
    return tuple(o * .01), tuple(r), tuple(u), (w * .01, h * .01), tuple(n)


def lg2_parts(M):
    base, drum, slide, lamp = build_base(M), build_drum(M), build_slide(M), build_lamp()
    r, u, n = reading(F_GA)
    nf = Matrix.Identity(4)
    for i, v in enumerate((r, u, n, F_GA @ Vector((0, 0, NEED_Z)))):
        for k in range(3):
            nf[k][i] = v[k]
    nd0 = build_needle(M)
    needle = put(nd0, nf)
    hc = build_hook(M, False)
    for o in (base, drum, needle, slide, lamp, hc):
        cm(o)
    return dict(Base=base, Drum=drum, Needle=needle, TubeSlide=slide, Lamp=lamp), hc, nf


def make_lg2(size, samples, bake, export, preview):
    t0 = time.time()
    st = stamps()
    F = {"plate": stamp_frame(F_PL, 3.9, 1.9, .02, "X"), "dial": stamp_frame(F_GA, 2.14, 2.14, DIAL_Z), "mark": stamp_frame(frame(-17.0, -40, T_BR), 3.0, 3.0)}
    M = materials(st, F)
    PR, hc, nf = lg2_parts(M)
    for k, o in {**PR, "Hook": hc}.items():
        print(k, tris(o), check_solid(o), flush=True)
    print("base total", sum(tris(o) for o in PR.values()), round(time.time() - t0, 1), flush=True)
    todo = [PR["Base"], PR["Drum"], PR["Needle"], PR["TubeSlide"], hc]
    sc = {"L_plate": 1.9, "L_dial": 1.8, "L_screen": .55, "L_inside": .25, "L_needle": 1.3, "L_bracer": .85}
    if preview == "geo":
        return PR, hc, None
    atlas(todo, sc)
    print("texel", round(texel_density(todo, size), 1), "px/cm", flush=True)
    if bake:
        bake_atlas(todo, "LG2", size, samples, .012, passes=PASSES)
        to_jpg("LG2")
        print("baked", round(time.time() - t0, 1), flush=True)
    if (TEX / "T_LG2_BC.jpg").exists():
        crisp_dial(PR["Base"], st, F["dial"])
    turn_inside(PR["Base"])
    # 開いた鉤は閉じた鉤と同じ頂点の並びなので UV を写す
    ho = cm(build_hook(M, True))
    a = np.empty(len(hc.data.loops) * 2)
    hc.data.uv_layers.active.uv.foreach_get("vector", a)
    assert len(ho.data.loops) == len(hc.data.loops)
    lay = ho.data.uv_layers.new(name="UVMap") if not ho.data.uv_layers else ho.data.uv_layers.active
    lay.uv.foreach_set("vector", a)
    # 左手用
    PL = {k: mirror_y(o, o.name[:-1] + "L") for k, o in PR.items() if k != "Needle"}
    rp = mir(-Vector([F_PL[k][1] for k in range(3)]))         # 右手の「右」を写した向き (符号は対称なので問わない)
    rd = mir(reading(F_GA)[0])
    print("flip err", flip_reading(PL["Base"], "L_plate", rp, mir(m3(F_PL).col[2])), flip_reading(PL["Base"], "L_dial", rd, mir(m3(F_GA).col[2])))
    ln = Matrix.Identity(4)
    r, u, n = (mir(v) for v in reading(F_GA))
    for i, v in enumerate((-r, u, n, mir(F_GA @ Vector((0, 0, NEED_Z))) * .01)):
        for k in range(3):
            ln[k][i] = v[k]
    nfm = nf.copy()
    nfm.translation = nf.translation * .01
    PL["Needle"] = put(dup(PR["Needle"], "SM_LG2_Needle_L"), ln @ nfm.inverted())
    LM = lamp_mat()
    for o in [*PR.values(), *PL.values(), hc, ho]:
        if o.data.materials.find("MI_Lamp") >= 0 and not o.data.uv_layers:
            o.data.uv_layers.new(name="UVMap")
            uv_box(o, .01)
        one_slot(o, "LG2")
    # ピボットと JSON
    sides = {}
    for S, PP in (("R", PR), ("L", PL)):
        q = (lambda v: Vector(v)) if S == "R" else mir
        piv = {"Base": Vector((0, 0, 0)), "Drum": q(F_DR.translation), "Needle": q(F_GA @ Vector((0, 0, NEED_Z))), "TubeSlide": q(F_TB @ Vector((-7.58, 0, 0))), "Lamp": q(F_LA.translation)}
        nd, ng = q(m3(F_DR).col[2]), q(m3(F_GA).col[2])
        # 繰り出し: 索は胴の +L 側から +X へ出る → 右は外向き法線まわりに負, 左は正
        pay = -nd if S == "R" else nd
        mot = {"Base": None, "Drum": {"type": "rotate", "axis": rot_axis_ue(pay), "min": 0, "max": None, "note": "positive = line paying out", "deg_per_cm": round(360 / (math.tau * 2.4), 2)},
               "Needle": {"type": "rotate", "axis": rot_axis_ue(-ng), "min": 0, "max": 270, "note": "0 = 0 bar, 270 = 60 bar"},
               "TubeSlide": {"type": "translate", "axis": [-1.0, 0.0, 0.0], "min": 0, "max": STROKE}, "Lamp": None}
        parts = []
        for k, o in PP.items():
            set_pivot(o, piv[k] * .01)
            parts.append({"name": k, "mesh": f"SM_LG2_{k}_{S}", "parent": None, "attach": ue_loc(piv[k] * .01), "motion": mot[k], "slots": [m.name for m in o.data.materials]})
        r, u, n = reading(F_SC)
        r, u, n = (r, u, n) if S == "R" else (-mir(r), mir(u), mir(n))
        L_ = lambda v: ue_loc(q(v) * .01)
        sides[S] = {"parts": parts, "points": {
            "muzzle": L_(F_TB @ Vector((-7.58, 0, 0))), "muzzle_dir": [1.0, 0.0, 0.0], "cable_out": L_(F_TB @ Vector((-14.5, 0, 0))), "hook_rest": L_(F_TB @ Vector((HOOK_X, 0, 0))),
            "display": {"center": L_(F_SC @ Vector((0, 0, -.24))), "normal": dir_ue(n), "up": dir_ue(u), "right": dir_ue(r), "size": [7.0, 4.2]},
            "gauge": {"center": L_(F_GA @ Vector((0, 0, DIAL_Z))), "normal": dir_ue(ng)}, "lamp": L_(F_LA @ Vector((0, 0, .45))), "drum": L_(F_DR @ Vector((0, 0, ZC)))}}
    js = {"id": "LG2", "display_ja": "索発射籠手 LG-2", "space": "same origin as SM_Hand_* (palm centre O); apply HANDS.json forearm_loc/quat for poses other than the standard forearm",
          "tex": "T_LG2", "sides": sides, "hook": {"closed": "SM_Hook_Closed", "open": "SM_Hook_Open", "length": 13.0, "eye": [0, 0, 0], "flight": [1, 0, 0], "claw_reach_open": 4.6}}
    if export:
        for o in [*PR.values(), *PL.values()]:
            i = export_fbx(o)
            print(i["name"], i["tris"], i["size_cm"], i["slots"])
        for o, k in ((hc, "SM_Hook_Closed"), (ho, "SM_Hook_Open")):
            i = export_fbx(o, k)
            print(i["name"], i["tris"], i["size_cm"], i["slots"])
        write_json("LG2.json", js)
        print(reimport_check("SM_LG2_Base_R"), reimport_check("SM_LG2_Base_L"))
    return (PR, PL), (hc, ho), js


# ================================================================ 確認用の撮影
def shots_lg2(PP, hooks, js, samples=24, res=(700, 460), hand=True):
    PR, PL = PP
    hc, ho = hooks
    H = {}
    if hand:
        H0, _, out, hj = GH.make_all(1024, ("Curl0", "Grip_T0"), texture=False)
        H = out
    x0 = [o for o in bpy.data.objects if o.type == "MESH"]
    for o in x0:
        o.hide_render = True
    pics = []

    def shot(objs, tag, views, close=None, res=res, fill=1.05):
        for o in objs:
            o.hide_render = False
        bpy.context.view_layer.update()
        r = studio(objs, "lg2_" + tag, views, res, samples, close=close, fill=fill)
        for o in objs:
            o.hide_render = True
        pics.extend(r)

    R = list(PR.values())
    hr = dup(hc, "pv_hook")
    hr.location = Vector(js["sides"]["R"]["points"]["hook_rest"]) * .01
    hr.location.y *= -1
    g = [H["Curl0"]] if H else []
    shot(R + [hr] + g, "R", [(.15, -1, .30), (-.8, -.7, .75)])
    c = lambda f: tuple((f.translation * .01))
    shot(R + [hr] + g, "cl", (), close={"disp": (c(F_SC), (-.25, -.35, 1), .44), "drum": (c(F_DR), (.35, -1, .25), .40), "gauge": (c(F_GA), (-.05, -.45, 1), .26), "bell": (tuple((F_TB @ Vector((-10, 0, 0))) * .01), (.8, -1, .4), .32)})
    # 動く部品を最大まで動かす
    ps = {}
    for k, o in PR.items():
        d = dup(o, "mv_" + k)
        mo = next(p for p in js["sides"]["R"]["parts"] if p["name"] == k)["motion"]
        if mo:
            ax = Vector(mo["axis"])
            if mo["type"] == "translate":
                d.location = o.location + Vector((ax.x, -ax.y, ax.z)) * mo["max"] * .01
            else:
                d.rotation_mode = "QUATERNION"
                from mathutils import Quaternion
                d.rotation_quaternion = Quaternion(Vector((-ax.x, ax.y, -ax.z)), math.radians(mo["max"] or 36))
        ps[k] = d
    shot(list(ps.values()), "mv", (), close={"slide": (tuple((F_TB @ Vector((-12, 0, 0))) * .01), (.2, -1, .55), .55), })
    L = list(PL.values()) + ([mirror_y(H["Curl0"], "pv_handL")] if H else [])
    shot(L, "L", [(-.45, .8, .9)], close={"plateL": (tuple(mir(F_PL.translation) * .01), (-.2, .15, 1), .30)})
    ho.location = (.0, .09, 0)
    shot([hc, ho], "hook", [(1, -.5, .3)])
    return contact(pics, "lg2_sheet.png", cols=3, width=1400)


def qv_geo(objs, name, dirs=((0.15, -1, .3), (.05, .2, 1), (-.8, -.6, .6), (.1, 1, -.3))):
    """ロック待ちなしの形状確認 (数値ラスタライザ)"""
    import qv                                                 # 開発用の簡易ビューア (PYTHONPATH に置く)
    C = {"bracer": (.25, .12, .06), "strap": (.12, .07, .04), "steel": (.22, .23, .25), "satin": (.6, .6, .6), "dark": (.13, .13, .14), "brass": (.7, .5, .2), "copper": (.7, .33, .18), "teal": (.08, .28, .3),
         "oxide": (.45, .1, .06), "cable": (.4, .4, .38), "screen": (.02, .02, .03), "plate": (.8, .65, .3), "dial": (.85, .8, .65), "MI_Lamp": (1, .5, .1), "belt": (.25, .13, .07), "holster": (.2, .11, .06), "pouch": (.16, .1, .06)}
    ms = []
    for o in objs:
        me = o.data
        me.calc_loop_triangles()
        V = np.array([o.matrix_world @ v.co for v in me.vertices])
        for i, m in enumerate(me.materials):
            t = np.array([x.vertices for x in me.loop_triangles if x.material_index == i])
            if len(t):
                u, inv = np.unique(t, return_inverse=True)
                n = np.repeat(np.array([x.normal for x in me.loop_triangles if x.material_index == i]), 3, 0)
                ms.append((V[t.ravel()], np.arange(len(t) * 3).reshape(-1, 3), C.get(m.name.replace("L_", ""), (.3, .3, .3)), n))
    return qv.sheet([qv.view(ms, d, res=(700, 480)) for d in dirs], 2, str(PREVIEW / name))


# ================================================================ 装備帯 (cm, 原点=帯の中心, +X=体の前, +Y=体の左)
RX, RY, RN = 13.0, 18.0, 2.35
_th = np.radians(np.linspace(-180, 180, 1441))
_se = lambda c, a: a * np.sign(c) * np.abs(c) ** (2 / RN)
_bp = np.stack([_se(np.cos(_th), RX), _se(np.sin(_th), RY)], 1)
_bs = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(_bp, axis=0), axis=1))])
_bs = _bs - np.interp(0, _th, _bs)                            # 弧長 0 = 正面, 正 = 体の左回り
BELT_L = float(_bs[-1] - _bs[0])


def belt_s(deg):
    return float(np.interp(math.radians(deg), _th, _bs))


def belt_pt(s, off=0.0, z=0.0):
    s = (s - _bs[0]) % BELT_L + _bs[0]
    p = Vector((np.interp(s, _bs, _bp[:, 0]), np.interp(s, _bs, _bp[:, 1]), z))
    e = .4
    q = [Vector((np.interp(((s + d) - _bs[0]) % BELT_L + _bs[0], _bs, _bp[:, 0]), np.interp(((s + d) - _bs[0]) % BELT_L + _bs[0], _bs, _bp[:, 1]), 0)) for d in (-e, e)]
    t = (q[1] - q[0]).normalized()
    n = Vector((t.y, -t.x, 0))
    return p + n * off, t, n


def belt_frame(s, off=0.0, z=0.0):
    """局所 X=左回りの接線, Y=上, Z=外向き"""
    p, t, n = belt_pt(s, off, z)
    m = Matrix.Identity(4)
    for i, v in enumerate((t, Vector((0, 0, 1)), n, p)):
        for k in range(3):
            m[k][i] = v[k]
    return m


def leaf(outline, th, m, mat, inset=.62, name="leaf"):
    """縁取り縫いのできる革板。outline は反時計回り (局所 XY), 表は +Z"""
    O = np.array(outline, float)
    n = len(O)
    e = np.roll(O, -1, 0) - O
    e /= np.linalg.norm(e, axis=1, keepdims=True)
    nn = np.stack([-e[:, 1], e[:, 0]], 1)
    b = nn + np.roll(nn, 1, 0)
    b /= np.maximum((b * nn).sum(1, keepdims=True), .35)
    I = O + b * inset
    V = [(*p, -th) for p in O] + [(*p, 0) for p in O] + [(*p, 0) for p in I]
    F = [tuple(range(n))[::-1]] + [(k, (k + 1) % n, n + (k + 1) % n, n + k) for k in range(n)] + [(n + k, n + (k + 1) % n, 2 * n + (k + 1) % n, 2 * n + k) for k in range(n)] + [tuple(2 * n + k for k in range(n))]
    L = np.concatenate([[0], np.cumsum(np.linalg.norm(np.roll(O, -1, 0) - O, axis=1))[:-1]])
    ob = mesh_obj(name, V, F, mat)
    at = ob.data.attributes.new("par", "FLOAT_VECTOR", "POINT")
    P = [(L[k], -.05, 1) for k in range(n)] + [(L[k], 0, 1) for k in range(n)] + [(L[k], inset, 1) for k in range(n)]
    at.data.foreach_set("vector", np.array(P, np.float32).ravel())
    return put(smooth(ob, 40), m)


def wleaf(outline, th, s, off, mat, inset=.62, name="leaf"):
    """帯の曲がりに沿わせた革板"""
    ob = leaf(outline, th, Matrix.Identity(4), mat, inset, name)
    for v in ob.data.vertices:
        p, _, n = belt_pt(s + v.co.x, off, v.co.y)
        v.co = p + n * v.co.z
    ob.data.update()
    return smooth(ob, 40)


def pocket(sec, wall, mats, lip_d=True, name="pocket"):
    """口の開いた革の箱。sec=[(中心, 右, 上, 幅, 高さ, 丸み)] を口から底へ。外殻と内張りをつないだ閉じた立体"""
    def ring(c, u, v, w, h, r):
        return [c + u * x + v * y for x, y in rrect(w, h, r, 2)]
    out = [ring(*q) for q in sec]
    inn = [ring(c, u, v, w - 2 * wall, h - 2 * wall, max(.15, r - wall)) for c, u, v, w, h, r in sec[:4]]
    R = inn[::-1] + out
    n, k0 = len(R[0]), len(inn) - 1
    V = [p for q in R for p in q]
    F = [tuple(range(n))]
    mi = [1]
    for i in range(len(R) - 1):
        for k in range(n):
            F.append((i * n + k, i * n + (k + 1) % n, (i + 1) * n + (k + 1) % n, (i + 1) * n + k))
            mi.append(1 if i < k0 else 0)
    F.append(tuple((len(R) - 1) * n + k for k in range(n))[::-1])
    mi.append(0)
    ob = mesh_obj(name, V, F, mats[0])
    ob.data.materials.append(mats[1])
    ob.data.polygons.foreach_set("material_index", mi)
    import bmesh
    b = bmesh.new()
    b.from_mesh(ob.data)
    bmesh.ops.recalc_face_normals(b, faces=b.faces)
    b.to_mesh(ob.data)
    b.free()
    top = sec[0][0]
    ax = (sec[1][0] - sec[0][0]).normalized()
    cen = [s[0] for s in sec]
    at = ob.data.attributes.new("par", "FLOAT_VECTOR", "POINT")
    P = []
    for i, q in enumerate(R):
        per = 0.0
        for k, p in enumerate(q):
            per += (p - q[k - 1]).length if k else 0
            j = i - len(inn)
            dd = sum((cen[m + 1] - cen[m]).length for m in range(max(j, 0))) if j >= 0 else -.1
            P.append((per, dd, 1))
    at.data.foreach_set("vector", np.array(P, np.float32).ravel())
    return smooth(ob, 45)


def ue_pose(m):
    return {"loc": ue_loc(m.translation * .01), "quat": ue_quat(m.to_quaternion())}


def basis(x, y, z, o):
    m = Matrix.Identity(4)
    for i, v in enumerate((x, y, z, o)):
        for k in range(3):
            m[k][i] = v[k]
    return m


HOL_C = math.radians(6)                                       # 拳銃嚢の傾き (銃口をわずかに後ろへ)
HOL_X = Vector((-math.sin(HOL_C), 0, -math.cos(HOL_C)))       # 銃の +X (銃口) の向き
HOL_Z = Vector((math.cos(HOL_C), 0, -math.sin(HOL_C)))        # 銃の +Z (照準側) の向き
HOL_O = Vector((-5.2, -20.9, 6.0))                            # 銃の原点
F_HOL = basis(HOL_X, HOL_Z.cross(HOL_X), HOL_Z, HOL_O)


def build_rig(M):
    P, J = [], {}
    A_ = lambda o: P.append(o) or o
    B0 = .21                                                  # 帯の半分の厚み
    # --- 帯
    sec = [(-B0, -2.25), (B0 - .05, -2.27), (B0, -2.18), (B0, -1.55), (B0, 1.55), (B0, 2.18), (B0 - .05, 2.27), (-B0, 2.25)]
    N = 60
    rings = [[belt_pt(k * BELT_L / N, o, z)[0] for o, z in sec] for k in range(N)]
    b = A_(loft(rings, "belt", M["belt"], closed=True))
    at = b.data.attributes.new("par", "FLOAT_VECTOR", "POINT")
    at.data.foreach_set("vector", np.array([(k * BELT_L / N, 2.27 - abs(z), 1) for k in range(N) for o, z in sec], np.float32).ravel())
    # 剣先と真鍮の尾錠
    ts = [1.2, 0, -1.5, -3, -4.5, -6, -7.5, -8.8, -9.7, -10.3, -10.55]
    hh = [2.05, 2.05, 2.05, 2.05, 2.05, 2.05, 2.05, 1.85, 1.30, .60, .12]
    tr, tp = [], []
    for x, h in zip(ts, hh):
        o = B0 + .40 + .10 * math.exp(-((x - .5) / 1.5) ** 2)
        i_ = min(.5, h * .6)
        tr.append([belt_pt(x, o + dz, y)[0] for dz, y in ((-.36, -h), (0, -h), (0, -h + i_), (0, h - i_), (0, h), (-.36, h))])
        tp += [(x, d, 1) for d in (-.05, 0, i_, i_, 0, -.05)]
    lf = loft(tr, "tip", M["belt"])
    lf.data.attributes.new("par", "FLOAT_VECTOR", "POINT").data.foreach_set("vector", np.array(tp, np.float32).ravel())
    A_(lf)
    FBU = belt_frame(1.0, B0 + .52)
    A_(put(loft([[Vector((x, y, z)) for x, y in rrect(w, h, r, 2)] for w, h, r, z in ((4.0, 6.0, .9, -.18), (4.3, 6.3, 1.0, 0), (4.0, 6.0, .9, .20), (2.9, 4.9, .5, .20), (2.7, 4.7, .45, 0), (2.9, 4.9, .5, -.18))], "bk", M["brass"], closed=True), FBU))
    A_(put(box((3.6, .42, .30), (-.10, 0, .26), "prong", M["brass"], .09, 1), FBU))
    A_(put(cyl(.24, 4.9, (1.55, 0, .02), "Y", 10, "bar", M["steel"]), FBU))
    for k in range(5):
        fr = belt_frame(-3.0 - k * 1.35, B0 + .40)
        A_(put(lathe([(-.1, .30), (.06, .27), (.06, .17), (.0, .15), (.0, 0)], 10, "Z", name="eye", mat=M["brass"]), fr))
    for s0 in (-5.4, 4.6):
        A_(wleaf([(-.75, -2.65), (.75, -2.65), (.75, 0), (.75, 2.65), (-.75, 2.65), (-.75, 0)], .28, s0, B0 + (.74 if s0 < 0 else .30), M["pouch"], .4, "keep"))
    # --- 拳銃嚢 (右腰)
    C = lambda x, z: F_HOL @ Vector((x, 0, z))
    y_, z_ = F_HOL.to_3x3().col[1], F_HOL.to_3x3().col[2]
    sec = []
    zu = 8.62
    for x, zl, w, r, sl in ((1.7, 1.75, 4.00, .95, 1.6), (2.6, 1.72, 3.95, .95, 1.45), (4.6, 1.70, 3.95, .95, .9), (7.0, 1.80, 3.90, .95, .35), (9.2, 2.35, 3.85, .95, .0), (10.6, 3.45, 3.75, .95, 0), (13.6, 3.75, 3.65, .95, 0), (16.2, 3.95, 3.55, .95, 0), (16.7, 4.25, 3.0, .8, 0)):
        c = C(x + sl * .5, (zl + zu) / 2)
        up = (z_ * (zu - zl) - F_HOL.to_3x3().col[0] * sl) / (zu - zl)
        sec.append((c, y_, up, w, zu - zl, r))
    A_(pocket(sec, .30, (M["holster"], M["inside"]), name="holster"))
    wl = []                                                   # 引き金側の合わせ (二枚重ねの縫い代)
    for x, zl in ((3.35, 1.75), (5.2, 1.70), (7.2, 1.80), (9.2, 2.35), (10.6, 3.45), (13.6, 3.75), (15.8, 3.95)):
        wl.append([F_HOL @ Vector((x + (.25 if dz > 0 else 0), y, zl + dz)) for y, dz in ((-.30, .5), (-.30, -.30), (-.27, -.85), (.27, -.85), (.30, -.30), (.30, .5))])
    w = A_(loft(wl, "welt", M["holster"]))
    par(w, lambda v: ((F_HOL.inverted() @ v).x, 0, 1))
    at = w.data.attributes["par"]
    D = [.55, .55, 0, 0, .55, .55]
    if len(w.data.vertices) == len(wl) * 6:
        for i in range(len(wl)):
            for k in range(6):
                q = at.data[i * 6 + k].vector
                at.data[i * 6 + k].vector = (q[0], D[k] if k in (1, 4) else (D[k] + .8 if k in (0, 5) else 0), 1)
    toe = [[c + u * x + v * y for x, y in rrect(w_ + .14, h + .14, r, 2)] for c, u, v, w_, h, r in (sec[-2], sec[-1])]
    t0 = [p - HOL_X * .9 for p in toe[0]]
    A_(loft([t0, toe[0], [p + HOL_X * .08 for p in toe[1]]], "toe", M["brass"], (False, True)))
    bk = basis(Vector((1, 0, 0)), Vector((0, 0, 1)), Vector((0, -1, 0)), Vector((.6, -18.86, 0)))
    bl = A_(leaf(rounded([(-4.4, -8.6), (3.6, -9.4), (4.6, -4.0), (4.6, 3.4), (2.2, 4.4), (-1.6, 4.4), (-4.9, 2.9), (-5.0, -3.0)], [.9, .9, 1.2, 1.2, 1.2, 1.2, 1.2, 1.2], 3), .42, bk, M["holster"], .7, "back"))
    for v in bl.data.vertices:                                # 帯のある高さでは腰の丸みに沿わせる
        v.co.y += (18.0 - 18.0 * max(0, 1 - abs(v.co.x / RX) ** RN) ** (1 / RN)) * .95
    bl.data.update()
    smooth(bl, 40)
    for x, z in ((-3.9, 1.6), (4.0, 2.2), (-3.9, -1.9), (4.0, -1.9)):
        A_(put(rivet(Matrix.Identity(4), .30, .13, M["brass"]), bk @ T((x, z, -.95 * (18.0 - 18.0 * (1 - abs((x + .6) / RX) ** RN) ** (1 / RN))))))
    J["holster"] = {**ue_pose(F_HOL), "weapon": "P9", "draw_dir": [round(v, 4) for v in dir_ue(-HOL_X)], "note": "weapon root transform; muzzle down"}
    # --- 弾倉嚢 2 つ (左前)
    ga, gf = Vector((.309, 0, .951)).normalized(), Vector((.951, 0, -.309)).normalized()
    for i, s in enumerate((belt_s(33), belt_s(33) + 5.9)):
        f = belt_frame(s, B0 + .38 + 1.75)
        t, u, n = (f.to_3x3().col[k] for k in range(3))
        sec = [(f @ Vector((0, y, 0)), t, n, w, h, r) for y, w, h, r in ((1.4, 4.95, 3.45, .75), (.7, 4.92, 3.42, .75), (-3.0, 4.85, 3.35, .75), (-6.4, 4.75, 3.25, .75), (-8.1, 4.70, 3.20, .75), (-8.6, 4.2, 2.7, .6))]
        A_(pocket(sec, .28, (M["pouch"], M["inside"]), name="mpouch"))
        A_(wleaf(rrect(5.0, 9.6, .7, 2, 0, -2.2), .36, s, B0 + .38, M["pouch"], .6, "mback"))
        A_(leaf(rrect(1.7, 7.6, .35, 2, 0, -3.6), .22, belt_frame(s, B0 + .38 + 1.75 + 1.75 + .14), M["belt"], .35, "mstrap"))
        A_(put(lathe([(0, .52), (.10, .50), (.20, .36), (.24, .14), (.24, 0)], 14, "Z", name="stud", mat=M["brass"]), belt_frame(s, B0 + .38 + 3.64, -.7)))
        A_(put(rivet(Matrix.Identity(4), .22, .10, M["brass"]), belt_frame(s, B0 + .38 + 3.60, -6.7)))
        # 弾倉: 口金を下, 底板を上, 弾頭を体の前へ
        R = Matrix((-t, (-u).cross(-t), -u)).transposed() @ Matrix((gf, ga.cross(gf), ga))
        bot = Vector((-1.96, 0, -5.2))
        o = f @ Vector((0, 4.6, 0)) - R @ bot
        J[f"mag_{i + 1}"] = {**ue_pose(Matrix.Translation(o) @ R.to_4x4()), "note": "transform of SM_P9_Mag (weapon-space mesh), floor plate up"}
    # --- 散弾の革輪 6 本 (左腰)
    s0, pitch, r0 = belt_s(80), 2.62, 1.08
    path = []
    for k in range(6):
        c = s0 + pitch * k
        path += [(c - 1.24, .02)] + [(c - math.cos(a) * (r0 + .20), .20 + .92 + math.sin(a) * (r0 + .06)) for a in np.linspace(-.35, math.pi + .35, 8)] + [(c + 1.24, .02)]
    Q = np.array(path)
    e = np.gradient(Q, axis=0)
    nn = np.stack([e[:, 1], -e[:, 0]], 1) / np.linalg.norm(e, axis=1, keepdims=True)
    In = Q + nn * .20
    arc = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(Q, axis=0), axis=1))])
    V, F, PP = [], [], []
    zz = [-1.35, -.85, .95, 1.45]
    m = len(Q)
    for z in zz:
        for (x, y), a in zip(Q, arc):
            V.append(belt_pt(x, B0 + max(y, .02), z)[0])
            PP.append((a, min(z - zz[0], zz[-1] - z), 1))
    for z in (zz[0], zz[-1]):
        for (x, y), a in zip(In, arc):
            V.append(belt_pt(x, B0 + max(y, .01), z)[0])
            PP.append((a, -.1, 1))
    for i in range(3):
        F += [(i * m + k, i * m + k + 1, (i + 1) * m + k + 1, (i + 1) * m + k) for k in range(m - 1)]
    F += [(4 * m + k, 4 * m + k + 1, k + 1, k) for k in range(m - 1)] + [(3 * m + k, 3 * m + k + 1, 5 * m + k + 1, 5 * m + k) for k in range(m - 1)]
    F += [(5 * m + k, 5 * m + k + 1, 4 * m + k + 1, 4 * m + k) for k in range(m - 1)]
    me = bpy.data.meshes.new("loops")
    me.from_pydata([tuple(v) for v in V], [], F)
    lo = link(bpy.data.objects.new("loops", me))
    me.materials.append(M["pouch"])
    me.attributes.new("par", "FLOAT_VECTOR", "POINT").data.foreach_set("vector", np.array(PP, np.float32).ravel())
    c0 = belt_pt(s0, 0)[2]
    if me.polygons[m + 5].normal.dot(c0) < 0:
        me.flip_normals()
    A_(smooth(lo, 45))
    J["shells"] = []
    for k in range(7):
        if k < 6:
            f = belt_frame(s0 + pitch * k, B0 + .20 + .92, .3)
            J["shells"].append({"loc": ue_loc(f.translation * .01), "axis": [0, 0, 1]})
        fr = belt_frame(s0 + pitch * (k - .5), B0 + .03, .05)
        for z in (-.9, 1.0):
            A_(put(rivet(Matrix.Identity(4), .17, .09, M["brass"], 6), fr @ T((0, z, 0))))
    # --- 手榴弾の革輪 (右前)
    s = belt_s(-36)
    f = belt_frame(s, B0 + .38 + 2.95)
    cup = lathe([(-5.7, 0), (-5.7, 1.3), (-5.35, 2.35), (-4.6, 2.88), (-3.6, 2.96), (-2.0, 2.96), (-1.5, 2.96), (-1.5, 2.66), (-2.4, 2.64), (-4.4, 2.60), (-5.1, 2.1), (-5.35, 0)], 24, "Z", name="gcup", mat=M["pouch"])
    par(cup, lambda v: (math.atan2(v.y, v.x) * 2.9, (-1.5 - v.z) if math.hypot(v.x, v.y) > 2.7 or v.z < -4.9 else -.1, 1))
    A_(put(cup, f @ Matrix.Rotation(math.radians(-90), 4, "X")))
    A_(wleaf(rrect(5.4, 9.0, .8, 2, 0, -1.6), .36, s, B0 + .38, M["pouch"], .6, "gback"))
    for x in (-1.9, 1.9):
        A_(put(rivet(Matrix.Identity(4), .22, .10, M["brass"]), belt_frame(s, B0 + .38, 1.9) @ T((x, 0, 0))))
    J["grenade"] = {"loc": ue_loc((f @ Vector((0, -2.72, 0))) * .01), "quat": ue_quat(basis(-f.to_3x3().col[0], -f.to_3x3().col[2], Vector((0, 0, 1)), Vector()).to_quaternion()) , "weapon": "G3", "note": "body centre, lever up"}
    # --- 長物の鉤 (右後ろ)
    s = belt_s(-146)
    f = belt_frame(s, B0 + .40)
    A_(wleaf(rrect(5.0, 7.4, .9, 2), .38, s, B0 + .40, M["holster"], .65, "lback"))
    A_(put(plate(rounded([(-1.5, -2.7), (1.5, -2.7), (1.5, 1.8), (.7, 2.7), (-.7, 2.7), (-1.5, 1.8)], .4, 2), .24, .12, "lplate", M["steel"], plane="XY", bevel=.06, seg=1), f))
    A_(put(wire(curve([(0, 1.2, .1), (0, 1.0, 1.0), (0, -.6, 1.7), (0, -1.7, 2.5), (0, -1.7, 3.7), (0, -.6, 4.4), (0, .7, 4.6)], 3), .36, M["dark"], 8, "jhook"), f))
    A_(put(cyl(.42, .7, (0, .9, 4.62), "Y", 10, "jtip", M["brass"], .16), f))
    for x, y in ((-1.0, -2.1), (1.0, -2.1), (0, 2.05)):
        A_(put(rivet(Matrix.Identity(4), .28, .13, M["brass"]), f @ T((x, y, .24))))
    t, u, n = (f.to_3x3().col[k] for k in range(3))
    J["longgun"] = {**ue_pose(basis(-u, (n.cross(-u)), n, f @ Vector((0, -1.3, 3.1)))), "note": "sling point in the hook; +X = muzzle down, +Z = outwards. Put the weapon support/sling point here"}
    if "--tris" in sys.argv:
        from collections import Counter
        c = Counter()
        for o in P:
            c[o.name.split(".")[0]] += tris(o)
        print(c.most_common())
    return fuse(P, "SM_Rig_Belt"), J


def make_rig(a, size, bake, pv):
    t0 = time.time()
    st = stamps()
    hy = -20.9 - 2.0
    F = {"hmark": ((-5.2 * .01 + .055, hy * .01, -.015), (1, 0, 0), (0, 0, 1), (.030, .030), (0, -1, 0))}
    M = materials(st, F, ("belt", "holster", "pouch", "inside", "brass", "steel", "dark"))
    ob, J = build_rig(M)
    cm(ob)
    print("rig", tris(ob), check_solid(ob), [round(v * 100, 1) for v in ob.dimensions], flush=True)
    if "--geo" in a:
        print(qv_geo([ob], "rig_geo.png", ((-.1, -1, .35), (.9, .75, .55), (.9, -.8, .6), (-.8, -.5, .9))))
        return
    atlas([ob], {"L_inside": .3, "L_brass": 1.1})
    print("texel", round(texel_density([ob], size), 1), flush=True)
    if bake:
        bake_atlas([ob], "Rig", size, 4 if pv else 8, .02, passes=PASSES)
        to_jpg("Rig")
        print("baked", round(time.time() - t0, 1), flush=True)
    one_slot(ob, "Rig")
    if not pv:
        i = export_fbx(ob)
        print(i["name"], i["tris"], i["size_cm"], i["slots"], reimport_check("SM_Rig_Belt"))
        write_json("RIG.json", {"id": "RIG", "display_ja": "装備帯", "mesh": "SM_Rig_Belt", "tex": "T_Rig", "slot": "MI_Rig", "pivot": "belt centre, +X = front of the body", "belt": [RY * 2, RX * 2, 4.5], "slots": J})
    if "--no-shots" in a:
        return
    p9 = []
    for o in GH.load_p9() or []:
        o.data.transform(cm_free(F_HOL))
        p9.append(o)
    bpy.context.view_layer.update()
    pics = studio([ob] + p9, "rig", [(.75, -1, .62), (.8, 1, .6), (-1, -.55, .7)], (700, 460), 24, fill=1.0, close={"hol": ((0, -.21, -.02), (.25, -1, .3), .42), "mag": ((.11, .10, -.03), (1, .75, .35), .38), "loop": ((-.03, .18, 0), (-.25, 1, .45), .40)})
    print(contact(pics, "rig_sheet.png", cols=3, width=1400))


def cm_free(m):
    """cm の枠をメートルの物体へ掛ける行列"""
    m = m.copy()
    m.translation = m.translation * .01
    return m


# ================================================================ main
def main():
    a = sys.argv[1:]
    only = a[a.index("--only") + 1] if "--only" in a else None
    size = int(a[a.index("--size") + 1]) if "--size" in a else (1024 if "--preview" in a else 4096)
    pv = "--preview" in a
    bake = "--no-bake" not in a
    if only in (None, "lg2"):
        reset(1)
        if "--geo" in a:
            PR, hc, _ = make_lg2(size, 4, False, False, "geo")
            hc.location = Vector((F_TB @ Vector((HOOK_X, 0, 0))) * .01)
            H = GH.Hand(GH.bulge)
            V2, Q2, T2, _ = GH.build_sleeve()
            P, _, _ = GH.posed(H, "Grip_T0", V2)
            n = len(H.V)
            hd = mesh_obj("hand", P / 100, [tuple(f) for f in H.Q] + [tuple(f + n) for f in Q2], flat_mat("L_belt", (.2, .1, .05)))
            bpy.context.view_layer.update()
            print(qv_geo([*PR.values(), hc, hd], "lg2_geo.png"))
        else:
            r = make_lg2(size, 4 if pv else 8, bake, not pv, pv)
            if "--no-shots" not in a:
                print(shots_lg2(*r))
    if only in (None, "rig") and "make_rig" in globals():
        reset(1)
        make_rig(a, size if "--size" in a or pv else 2048, bake, pv)


if __name__ == "__main__":
    main()
