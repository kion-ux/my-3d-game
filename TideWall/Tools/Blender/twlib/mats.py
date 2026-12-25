"""マテリアル: タイリング PBR のプレビューと、ベイク元になる手続き型マテリアル

マテリアル名はそのまま UE 側のスロット名 = マテリアルインスタンス名になる (MI_ で始める)。
頂点カラー "Col" の意味: R=AO  G=摩耗/汚れ  B=苔/湿り  A=個体差(色むら)
"""
import bpy
from mathutils import Vector

from .paths import PREVIEW, TEX

FONT_SANS = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FONT_COND = "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"
FONT_MONO = "/usr/share/fonts/truetype/jetbrains-mono/JetBrainsMono-Bold.ttf"
FONT_SERIF = "/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf"


def text_image(name, lines, px=256, font=FONT_COND, pad=0.12, gap=0.25, draw=None):
    """刻印用の白文字画像を作る。lines は文字列か [(文字列, 相対サイズ), ...]。
    返り値 (パス, 縦横比)。draw(ImageDraw, w, h) で記号や枠も描ける"""
    from PIL import Image, ImageDraw, ImageFont
    lines = [(lines, 1.0)] if isinstance(lines, str) else [(t, 1.0) if isinstance(t, str) else t for t in lines]
    fs = [ImageFont.truetype(font, max(8, int(px * k))) for _, k in lines]
    bb = [f.getbbox(t) for f, (t, _) in zip(fs, lines)]
    w = int(max(b[2] - b[0] for b in bb) + 2 * pad * px)
    h = int(sum(b[3] - b[1] for b in bb) + gap * px * (len(lines) - 1) + 2 * pad * px)
    im = Image.new("L", (w, h), 0)
    d = ImageDraw.Draw(im)
    y = pad * px
    for f, (t, _), b in zip(fs, lines, bb):
        d.text(((w - (b[2] - b[0])) / 2 - b[0], y - b[1]), t, fill=255, font=f)
        y += b[3] - b[1] + gap * px
    if draw:
        draw(d, w, h)
    p = PREVIEW / "stamps" / f"{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(p)
    return p, w / h


class G:
    """ノードグラフを式のように組む小さな補助。値は float / 色タプル / ソケット"""

    def __init__(self, mat):
        self.mat = mat
        self.t = mat.node_tree
        self.t.nodes.clear()

    def node(self, typ, **props):
        n = self.t.nodes.new(typ)
        for k, v in props.items():
            setattr(n, k, v)
        return n

    def put(self, sock, val):
        if val is None:
            return
        if isinstance(val, bpy.types.NodeSocket):
            self.t.links.new(val, sock)
        elif sock.type == "RGBA" and isinstance(val, (tuple, list)):
            sock.default_value = (*val[:3], val[3] if len(val) > 3 else 1.0)
        elif sock.type == "RGBA":
            sock.default_value = (val, val, val, 1.0)
        elif sock.type == "VECTOR" and not isinstance(val, (tuple, list)):
            sock.default_value = (val, val, val)
        else:
            sock.default_value = val

    # --- 演算
    def math(self, op, a, b=0.0, c=0.0, clamp=False):
        n = self.node("ShaderNodeMath", operation=op, use_clamp=clamp)
        for i, v in enumerate((a, b, c)):
            self.put(n.inputs[i], v)
        return n.outputs[0]

    def add(self, a, b): return self.math("ADD", a, b)
    def sub(self, a, b): return self.math("SUBTRACT", a, b)
    def mul(self, a, b): return self.math("MULTIPLY", a, b)
    def pow(self, a, b): return self.math("POWER", a, b)
    def max(self, a, b): return self.math("MAXIMUM", a, b)
    def min(self, a, b): return self.math("MINIMUM", a, b)
    def inv(self, a): return self.math("SUBTRACT", 1.0, a)

    def ramp(self, x, lo, hi, a=0.0, b=1.0, smooth=True):
        """x を [lo,hi] → [a,b] へ写像(クランプ)"""
        n = self.node("ShaderNodeMapRange", interpolation_type="SMOOTHSTEP" if smooth else "LINEAR", clamp=True)
        for i, v in enumerate((x, lo, hi, a, b)):
            self.put(n.inputs[i], v)
        return n.outputs[0]

    def mix(self, a, b, f, mode="MIX"):
        n = self.node("ShaderNodeMix", data_type="RGBA", blend_type=mode, clamp_factor=True)
        self.put(n.inputs[0], f)
        self.put(n.inputs[6], a)
        self.put(n.inputs[7], b)
        return n.outputs[2]

    def lerp(self, a, b, f):
        n = self.node("ShaderNodeMix", data_type="FLOAT", clamp_factor=True)
        self.put(n.inputs[0], f)
        self.put(n.inputs[2], a)
        self.put(n.inputs[3], b)
        return n.outputs[0]

    # --- 座標とパターン
    def pos(self, scale=(1, 1, 1), offset=(0, 0, 0), rot=(0, 0, 0)):
        """オブジェクト座標 (メートル) を拡縮した座標"""
        tc = self.node("ShaderNodeTexCoord")
        m = self.node("ShaderNodeMapping")
        self.put(m.inputs[0], tc.outputs["Object"])
        self.put(m.inputs["Location"], offset)
        self.put(m.inputs["Rotation"], rot)
        self.put(m.inputs["Scale"], scale if isinstance(scale, (tuple, list)) else (scale,) * 3)
        return m.outputs[0]

    def noise(self, vec, scale=5.0, detail=6.0, rough=0.55, distortion=0.0):
        n = self.node("ShaderNodeTexNoise")
        self.put(n.inputs["Vector"], vec)
        self.put(n.inputs["Scale"], scale)
        self.put(n.inputs["Detail"], detail)
        self.put(n.inputs["Roughness"], rough)
        self.put(n.inputs["Distortion"], distortion)
        return n.outputs[0]

    def voronoi(self, vec, scale=5.0, feature="F1", out="Distance", rand=1.0):
        n = self.node("ShaderNodeTexVoronoi", feature=feature)
        self.put(n.inputs["Vector"], vec)
        self.put(n.inputs["Scale"], scale)
        self.put(n.inputs["Randomness"], rand)
        return n.outputs[out]

    def scratches(self, density=60.0, direction=(1, 0, 0), width=0.035, seed=0.0):
        """方向性のある細い擦り傷 0..1"""
        s = [density if d == 0 else density * 0.025 for d in direction]
        v = self.pos(tuple(s), (seed, seed * 1.7, seed * 0.3), (0.05, 0.04, 0.03))
        a = self.noise(v, 6.0, 3.0, 0.7, 0.2)
        line = self.ramp(a, 0.62, 0.62 + width)
        gate = self.ramp(self.noise(self.pos(density * 0.25, (seed + 3, 0, 0)), 1.0, 3.0), 0.48, 0.62)
        return self.mul(line, gate)

    def stamp(self, image, origin, u, v, size, normal=None, gain=1.0):
        """画像(白=1)を平面投影した 0..1 マスク。刻印・印刷・デカールに使う。
        origin=中心(m), u/v=画像の右/上方向, size=(幅, 高さ)(m)。
        normal を渡すとその向きの面だけに乗る(裏面への写り込み防止)"""
        o, u, v = Vector(origin), Vector(u).normalized(), Vector(v).normalized()
        tc = self.node("ShaderNodeTexCoord").outputs["Object"]
        d = self.node("ShaderNodeVectorMath", operation="SUBTRACT")
        self.put(d.inputs[0], tc)
        self.put(d.inputs[1], tuple(o))

        def dot(a, b):
            n = self.node("ShaderNodeVectorMath", operation="DOT_PRODUCT")
            self.put(n.inputs[0], a)
            self.put(n.inputs[1], tuple(b))
            return n.outputs["Value"]

        c = self.node("ShaderNodeCombineXYZ")
        self.put(c.inputs[0], self.add(self.math("DIVIDE", dot(d.outputs[0], u), size[0]), 0.5))
        self.put(c.inputs[1], self.add(self.math("DIVIDE", dot(d.outputs[0], v), size[1]), 0.5))
        im = image if isinstance(image, bpy.types.Image) else _img(image, False)
        t = self.node("ShaderNodeTexImage", image=im, extension="CLIP", interpolation="Cubic")
        self.put(t.inputs[0], c.outputs[0])
        m = self.mul(t.outputs[0], t.outputs[1])
        if normal is not None:
            ge = self.node("ShaderNodeNewGeometry")
            m = self.mul(m, self.ramp(dot(ge.outputs["True Normal"], Vector(normal).normalized()), 0.6, 0.8))
        return self.math("MULTIPLY", m, gain, clamp=True)

    # --- 形状依存マスク (Cycles 専用。ベイク時に効く)
    def ao(self, dist=0.01, samples=2, inside=False):
        n = self.node("ShaderNodeAmbientOcclusion", samples=samples, inside=inside)
        self.put(n.inputs["Distance"], dist)
        return n.outputs["AO"]

    def edge(self, radius=0.0006, gain=6.0, samples=3):
        """凸凹エッジの強さ 0..1 (Bevel 法線と元法線の差)"""
        bv = self.node("ShaderNodeBevel", samples=samples)
        self.put(bv.inputs["Radius"], radius)
        ge = self.node("ShaderNodeNewGeometry")
        d = self.node("ShaderNodeVectorMath", operation="DOT_PRODUCT")
        self.put(d.inputs[0], bv.outputs[0])
        self.put(d.inputs[1], ge.outputs["Normal"])
        return self.math("MULTIPLY", self.sub(1.0, d.outputs["Value"]), gain, clamp=True)

    def wear(self, radius=0.0006, amount=0.55, breakup=220.0):
        """凸エッジだけに出る、むらのある塗装剥げ 0..1"""
        convex = self.ramp(self.ao(radius * 6), 0.80, 0.97)
        n = self.noise(self.pos(breakup), 1.0, 6.0, 0.65)
        e = self.mul(self.edge(radius), convex)
        return self.ramp(self.add(e, self.mul(self.sub(n, 0.5), 0.9)), 1.0 - amount, 1.12 - amount)

    def bump(self, height, dist=0.0002, strength=1.0, normal=None):
        n = self.node("ShaderNodeBump")
        self.put(n.inputs["Strength"], strength)
        self.put(n.inputs["Distance"], dist)
        self.put(n.inputs["Height"], height)
        if normal is not None:
            self.put(n.inputs["Normal"], normal)
        return n.outputs[0]

    def round_edges(self, radius=0.0004, samples=3):
        n = self.node("ShaderNodeBevel", samples=samples)
        self.put(n.inputs["Radius"], radius)
        return n.outputs[0]


def proc_mat(name, build):
    """build(g) は dict(base=, rough=, metal=, normal=, emit=) を返す。ベイクとプレビューの両方に使う"""
    m = bpy.data.materials.new(name)
    if hasattr(m, "use_nodes") and m.node_tree is None:
        m.use_nodes = True
    g = G(m)
    ch = build(g)
    out = g.node("ShaderNodeOutputMaterial", name="TW_OUT")
    p = g.node("ShaderNodeBsdfPrincipled", name="TW_BSDF")
    g.put(p.inputs["Base Color"], ch.get("base", (0.5, 0.5, 0.5)))
    g.put(p.inputs["Roughness"], ch.get("rough", 0.5))
    g.put(p.inputs["Metallic"], ch.get("metal", 0.0))
    g.put(p.inputs["Normal"], ch.get("normal"))
    if ch.get("emit") is not None:
        g.put(p.inputs["Emission Color"], ch["emit"])
        p.inputs["Emission Strength"].default_value = ch.get("emit_strength", 1.0)
    g.t.links.new(p.outputs[0], out.inputs[0])
    m["tw_proc"] = True
    _CH[name] = (g, ch, p, out)
    return m


_CH = {}


def channels(mat):
    return _CH[mat.name]


def _img(path, color=True):
    im = bpy.data.images.load(str(path), check_existing=True)
    im.colorspace_settings.name = "sRGB" if color else "Non-Color"
    return im


def find_tex(stem):
    for ext in (".png", ".jpg", ".tga"):
        p = TEX / f"{stem}{ext}"
        if p.exists():
            return p
    return None


def tex_mat(name, tex, tint=(1, 1, 1), uv_scale=1.0, rough_mul=1.0, vcol=True, normal_strength=1.0,
            alpha=False, emit=0.0, force_metal=None):
    """UE の M_Surface と同じ見えになるプレビュー材質。
    T_<tex>_BC / _N / _ORM を読む。法線は DirectX 規約 (G 反転) で保存されている前提"""
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    if m.node_tree is None:
        m.use_nodes = True
    g = G(m)
    uv = g.node("ShaderNodeUVMap")
    mp = g.node("ShaderNodeMapping")
    g.put(mp.inputs[0], uv.outputs[0])
    g.put(mp.inputs["Scale"], (uv_scale,) * 3)

    def tx(suffix, color):
        p = find_tex(f"T_{tex}_{suffix}")
        if p is None:
            return None
        n = g.node("ShaderNodeTexImage", image=_img(p, color))
        g.put(n.inputs[0], mp.outputs[0])
        return n

    out = g.node("ShaderNodeOutputMaterial")
    p = g.node("ShaderNodeBsdfPrincipled")
    bc, nm, orm = tx("BC", True), tx("N", False), tx("ORM", False)
    col = g.mix(bc.outputs[0], (*tint, 1), 1.0, "MULTIPLY") if bc else (*tint, 1)
    ao = None
    if orm:
        s = g.node("ShaderNodeSeparateColor")
        g.put(s.inputs[0], orm.outputs[0])
        g.put(p.inputs["Roughness"], g.math("MULTIPLY", s.outputs[1], rough_mul, clamp=True))
        g.put(p.inputs["Metallic"], s.outputs[2] if force_metal is None else force_metal)
        ao = s.outputs[0]
    if vcol:
        a = g.node("ShaderNodeVertexColor", layer_name="Col")
        s2 = g.node("ShaderNodeSeparateColor")
        g.put(s2.inputs[0], a.outputs[0])
        ao = g.mul(ao, s2.outputs[0]) if ao is not None else s2.outputs[0]
    if ao is not None:
        col = g.mix(col, g.mix((0, 0, 0, 1), (1, 1, 1, 1), g.lerp(0.35, 1.0, ao)), 1.0, "MULTIPLY")
    g.put(p.inputs["Base Color"], col)
    if nm:
        s = g.node("ShaderNodeSeparateColor")
        c = g.node("ShaderNodeCombineColor")
        g.put(s.inputs[0], nm.outputs[0])
        g.put(c.inputs[0], s.outputs[0])
        g.put(c.inputs[1], g.inv(s.outputs[1]))
        g.put(c.inputs[2], s.outputs[2])
        n = g.node("ShaderNodeNormalMap")
        g.put(n.inputs["Color"], c.outputs[0])
        g.put(n.inputs["Strength"], normal_strength)
        g.put(p.inputs["Normal"], n.outputs[0])
    if alpha and bc:
        g.put(p.inputs["Alpha"], bc.outputs[1])
    if emit > 0:
        g.put(p.inputs["Emission Color"], col)
        p.inputs["Emission Strength"].default_value = emit
    g.t.links.new(p.outputs[0], out.inputs[0])
    return m


def flat_mat(name, color, rough=0.5, metal=0.0, emit=0.0, alpha=1.0, transmission=0.0):
    """単色材質(ガラス・発光体・仮置き)"""
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    if m.node_tree is None:
        m.use_nodes = True
    g = G(m)
    out = g.node("ShaderNodeOutputMaterial")
    p = g.node("ShaderNodeBsdfPrincipled")
    g.put(p.inputs["Base Color"], (*color, 1))
    g.put(p.inputs["Roughness"], rough)
    g.put(p.inputs["Metallic"], metal)
    g.put(p.inputs["Alpha"], alpha)
    g.put(p.inputs["Transmission Weight"], transmission)
    if emit > 0:
        g.put(p.inputs["Emission Color"], (*color, 1))
        p.inputs["Emission Strength"].default_value = emit
    g.t.links.new(p.outputs[0], out.inputs[0])
    return m


def assign(ob, mat, faces=None):
    """面指定なしなら全面、指定ありならスロットを足して割り当てる"""
    me = ob.data
    if faces is None:
        me.materials.clear()
        me.materials.append(mat)
        me.polygons.foreach_set("material_index", [0] * len(me.polygons))
    else:
        idx = me.materials.find(mat.name)
        if idx < 0:
            me.materials.append(mat)
            idx = len(me.materials) - 1
        for f in faces:
            me.polygons[f].material_index = idx
    me.update()
    return ob
