"""Cycles ベイク: 固有アトラスの BaseColor / Normal(DirectX) / ORM と、頂点カラー AO"""
import bpy
import numpy as np
from mathutils import Vector
from mathutils.bvhtree import BVHTree

from .geo import select_only
from .mats import channels, tex_mat
from .paths import TEX, THREADS, heavy


def cycles(samples=16, threads=None):
    s = bpy.context.scene
    s.render.engine = "CYCLES"
    s.cycles.device = "CPU"
    s.cycles.samples = samples
    s.cycles.use_adaptive_sampling = False
    s.cycles.use_denoising = False
    s.render.threads_mode = "FIXED"
    s.render.threads = threads or THREADS
    return s


def _mats(objs):
    return list({m.name: m for o in objs for m in o.data.materials if m}.values())


def _rewire(mats, pick):
    """各材質の出力を Emission(pick(channel)) に付け替える"""
    for m in mats:
        g, ch, p, out = channels(m)
        e = g.t.nodes.get("TW_EMIT") or g.node("ShaderNodeEmission", name="TW_EMIT")
        for l in list(e.inputs[0].links):
            g.t.links.remove(l)
        g.put(e.inputs[0], pick(g, ch))
        g.t.links.new(e.outputs[0], out.inputs[0])


def _restore(mats):
    for m in mats:
        g, ch, p, out = channels(m)
        g.t.links.new(p.outputs[0], out.inputs[0])


def bake_atlas(objs, name, size=2048, samples=12, ao_dist=0.02, margin=None, out_dir=None, passes=("BC", "ORM", "N")):
    """objs (uv_atlas 済み・proc_mat 使用) を T_<name>_BC/_ORM/_N.png へ焼く"""
    objs = objs if isinstance(objs, (list, tuple)) else [objs]
    out_dir = out_dir or TEX
    s = cycles(samples)
    mats = _mats(objs)
    margin = margin if margin is not None else max(4, size // 256)
    files = {}
    # 他のオブジェクトの遮蔽を拾わないよう、対象以外はレンダーから外す
    hidden = [o for o in s.objects if o.type == "MESH" and o not in objs and not o.hide_render]
    for o in hidden:
        o.hide_render = True
    s.render.bake.use_selected_to_active = False
    s.render.bake.margin = margin
    s.render.bake.margin_type = "ADJACENT_FACES"
    for tag in passes:
        img = bpy.data.images.new(f"T_{name}_{tag}", size, size, alpha=False, float_buffer=False)
        img.colorspace_settings.name = "sRGB" if tag == "BC" else "Non-Color"
        img.generated_color = {"BC": (0.2, 0.2, 0.2, 1), "ORM": (1, 0.6, 0, 1), "N": (0.5, 0.5, 1, 1)}[tag]
        for m in mats:
            g = channels(m)[0]
            n = g.t.nodes.get("TW_BAKE") or g.node("ShaderNodeTexImage", name="TW_BAKE")
            n.image = img
            g.t.nodes.active = n
        if tag == "BC":
            _rewire(mats, lambda g, ch: ch.get("base", (0.5, 0.5, 0.5)))
        elif tag == "ORM":
            def orm(g, ch):
                c = g.t.nodes.get("TW_ORM") or g.node("ShaderNodeCombineColor", name="TW_ORM")
                if not c.inputs[0].links:
                    g.put(c.inputs[0], ch["ao"] if ch.get("ao") is not None else g.ao(ao_dist, 3))
                    g.put(c.inputs[1], ch.get("rough", 0.5))
                    g.put(c.inputs[2], ch.get("metal", 0.0))
                return c.outputs[0]
            _rewire(mats, orm)
        else:
            _restore(mats)
        with heavy(f"bake {name} {tag}"):
            for o in objs:
                select_only([o])
                if tag == "N":
                    bpy.ops.object.bake(type="NORMAL", normal_space="TANGENT", normal_r="POS_X", normal_g="NEG_Y",
                                        normal_b="POS_Z", use_clear=False, margin=margin)
                else:
                    bpy.ops.object.bake(type="EMIT", use_clear=False, margin=margin)
        f = out_dir / f"T_{name}_{tag}.png"
        img.filepath_raw = str(f)
        img.file_format = "PNG"
        img.save()
        files[tag] = f
    _restore(mats)
    for o in hidden:
        o.hide_render = False
    return files


def use_baked(objs, name, mat_name, **kw):
    """ベイク後の見え(= UE での見え)へ材質を差し替える"""
    m = tex_mat(mat_name, name, vcol=False, **kw)
    for o in (objs if isinstance(objs, (list, tuple)) else [objs]):
        o.data.materials.clear()
        o.data.materials.append(m)
        o.data.polygons.foreach_set("material_index", [0] * len(o.data.polygons))
        o.data.update()
    return m


def vertex_ao(ob, dist=1.5, rays=48, ground=True, extra=None, floor=0.15, seed=1, tint=None):
    """頂点カラー Col.R へ AO を焼く。G/B は既存値を保ち、A に個体差を入れる"""
    me = ob.data
    n = len(me.vertices)
    co = np.empty(n * 3)
    no = np.empty(n * 3)
    me.vertices.foreach_get("co", co)
    me.vertices.foreach_get("normal", no)
    co, no = co.reshape(-1, 3), no.reshape(-1, 3)
    dg = bpy.context.evaluated_depsgraph_get()
    trees = [BVHTree.FromObject(ob, dg)]
    for e in (extra or []):
        trees.append(BVHTree.FromPolygons([e.matrix_world @ v.co for v in e.data.vertices],
                                          [tuple(p.vertices) for p in e.data.polygons]))
    rng = np.random.default_rng(seed)
    d = rng.normal(size=(rays, 3))
    d /= np.linalg.norm(d, axis=1, keepdims=True)
    zmin = co[:, 2].min()
    ao = np.empty(n)
    for i in range(n):
        nv = no[i]
        o = Vector(co[i] + nv * 0.004)
        hit = tot = 0.0
        for r in d:
            c = float(r @ nv)
            if c < 0:
                r, c = -r, -c
            tot += c
            if ground and r[2] < -0.05 and (o.z - zmin) / -r[2] < dist:
                hit += c * 0.7
                continue
            for t in trees:
                h = t.ray_cast(o, Vector(r), dist)
                if h[0] is not None:
                    hit += c * (1.0 - 0.6 * h[3] / dist)
                    break
        ao[i] = max(floor, 1.0 - hit / max(tot, 1e-6))
    lay = me.color_attributes.get("Col") or me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
    if lay.domain != "POINT":
        raise ValueError("Col は POINT ドメインで作ること")
    cur = np.zeros(n * 4)
    lay.data.foreach_get("color", cur)
    cur = cur.reshape(-1, 4)
    cur[:, 0] = ao
    cur[:, 3] = 1.0 if tint is None else tint
    lay.data.foreach_set("color", cur.ravel())
    me.color_attributes.active_color = lay
    me.update()
    return ao
