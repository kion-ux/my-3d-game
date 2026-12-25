"""プレビュー撮影 (Cycles CPU)"""
import math

import bpy
from mathutils import Vector

from .bake import cycles
from .geo import bounds, link
from .paths import PREVIEW, heavy

VIEWS = {
    "side": (0, -1, 0.06), "side2": (0, 1, 0.06), "front": (1, 0, 0.1), "back": (-1, 0, 0.12), "top": (0.001, 0, 1),
    "hero": (0.75, -1, 0.38), "hero2": (-0.75, -1, 0.42), "hero3": (0.8, 1, 0.35), "under": (0.4, -0.8, -0.5),
}


def _scene(samples, res):
    s = cycles(samples)
    s.cycles.use_adaptive_sampling = True
    s.cycles.adaptive_threshold = 0.03
    s.cycles.use_denoising = True
    s.cycles.denoiser = "OPENIMAGEDENOISE"
    s.cycles.max_bounces = 6
    s.cycles.diffuse_bounces = 3
    s.cycles.glossy_bounces = 4
    s.cycles.transmission_bounces = 4
    s.cycles.caustics_reflective = s.cycles.caustics_refractive = False
    s.render.resolution_x, s.render.resolution_y = res
    s.render.resolution_percentage = 100
    s.render.image_settings.file_format = "PNG"
    s.view_settings.view_transform = "AgX"
    try:
        s.view_settings.look = "AgX - Medium High Contrast"
    except TypeError:
        pass
    return s


def world_color(top=(0.62, 0.68, 0.78), bottom=(0.16, 0.15, 0.14), strength=0.6):
    """上下グラデーションの環境光"""
    w = bpy.data.worlds.get("TW_World") or bpy.data.worlds.new("TW_World")
    bpy.context.scene.world = w
    if w.node_tree is None:
        w.use_nodes = True
    t = w.node_tree
    t.nodes.clear()
    tc = t.nodes.new("ShaderNodeTexCoord")
    sp = t.nodes.new("ShaderNodeSeparateXYZ")
    mr = t.nodes.new("ShaderNodeMapRange")
    mx = t.nodes.new("ShaderNodeMix")
    mx.data_type = "RGBA"
    bg = t.nodes.new("ShaderNodeBackground")
    ou = t.nodes.new("ShaderNodeOutputWorld")
    t.links.new(tc.outputs["Generated"], sp.inputs[0])
    t.links.new(sp.outputs[2], mr.inputs[0])
    mr.inputs[1].default_value, mr.inputs[2].default_value = -0.25, 0.6
    t.links.new(mr.outputs[0], mx.inputs[0])
    mx.inputs[6].default_value, mx.inputs[7].default_value = (*bottom, 1), (*top, 1)
    t.links.new(mx.outputs[2], bg.inputs[0])
    bg.inputs[1].default_value = strength
    t.links.new(bg.outputs[0], ou.inputs[0])
    return w


def world_sky(sun_elev=22.0, sun_azim=40.0, strength=0.25, sun_strength=1.0):
    """物理空 + 太陽。屋外プレビュー用。角度は度"""
    w = bpy.data.worlds.get("TW_World") or bpy.data.worlds.new("TW_World")
    bpy.context.scene.world = w
    if w.node_tree is None:
        w.use_nodes = True
    t = w.node_tree
    t.nodes.clear()
    sky = t.nodes.new("ShaderNodeTexSky")
    for ty in ("MULTIPLE_SCATTERING", "SINGLE_SCATTERING", "NISHITA"):
        try:
            sky.sky_type = ty
            break
        except TypeError:
            continue
    sky.sun_elevation = math.radians(sun_elev)
    sky.sun_rotation = math.radians(sun_azim)
    sky.sun_disc = False
    bg = t.nodes.new("ShaderNodeBackground")
    ou = t.nodes.new("ShaderNodeOutputWorld")
    t.links.new(sky.outputs[0], bg.inputs[0])
    bg.inputs[1].default_value = strength
    t.links.new(bg.outputs[0], ou.inputs[0])
    li = bpy.data.lights.get("TW_Sun") or bpy.data.lights.new("TW_Sun", "SUN")
    li.energy = 4.5 * sun_strength
    li.angle = math.radians(0.53)
    li.color = (1.0, 0.86, 0.68)
    ob = bpy.data.objects.get("TW_Sun") or link(bpy.data.objects.new("TW_Sun", li))
    e, a = math.radians(sun_elev), math.radians(sun_azim)
    d = Vector((math.sin(a) * math.cos(e), math.cos(a) * math.cos(e), math.sin(e)))
    ob.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
    return ob


def softbox(name, loc, target, size, power, color=(1, 1, 1)):
    li = bpy.data.lights.get(name) or bpy.data.lights.new(name, "AREA")
    li.shape = "RECTANGLE"
    li.size, li.size_y = size
    li.energy = power
    li.color = color
    ob = bpy.data.objects.get(name) or link(bpy.data.objects.new(name, li))
    ob.location = loc
    ob.rotation_euler = (Vector(loc) - Vector(target)).to_track_quat("Z", "Y").to_euler()
    return ob


def camera(loc, target, lens=50.0, name="TW_Cam", clip=(0.001, 5000)):
    ca = bpy.data.cameras.get(name) or bpy.data.cameras.new(name)
    ca.lens = lens
    ca.clip_start, ca.clip_end = clip
    ob = bpy.data.objects.get(name) or link(bpy.data.objects.new(name, ca))
    ob.location = loc
    ob.rotation_euler = (Vector(loc) - Vector(target)).to_track_quat("Z", "Y").to_euler()
    bpy.context.scene.camera = ob
    return ob


def render(path, samples=48, res=(960, 540)):
    s = _scene(samples, res)
    s.render.filepath = str(path)
    with heavy("render"):
        bpy.ops.render.render(write_still=True)
    return path


def studio(objs, name, views=("hero", "side"), res=(960, 540), samples=48, lens=70.0, fill=1.12, dark=True, close=None):
    """製品撮影。被写体の大きさに照明を合わせる。返り値は PNG の一覧。
    close={"名前": (注視点(m), 方向, 距離倍率)} で寄りの構図を足せる"""
    objs = objs if isinstance(objs, (list, tuple)) else [objs]
    lo, hi = bounds(objs)
    c = (lo + hi) / 2
    r = max((hi - lo).length / 2, 1e-4)
    world_color((0.42, 0.45, 0.50) if dark else (0.8, 0.83, 0.88), (0.10, 0.10, 0.11) if dark else (0.45, 0.45, 0.45), 0.55)
    k = r * r
    # 金属は「何が映り込むか」で決まる。正面に淡い大型カード、上と奥に細長いストリップを置く
    softbox("K", c + Vector((1.8, -2.6, 2.6)) * r, c, (2.6 * r, 1.3 * r), 150 * k, (1.0, 0.95, 0.88))
    softbox("F", c + Vector((-3.0, -1.8, 0.8)) * r, c, (1.8 * r, 2.8 * r), 60 * k, (0.80, 0.89, 1.0))
    softbox("C", c + Vector((0.3, -6.0, 1.6)) * r, c, (7.0 * r, 4.5 * r), 150 * k, (0.95, 0.97, 1.0))
    softbox("C2", c + Vector((-0.3, 6.0, 1.6)) * r, c, (7.0 * r, 4.5 * r), 110 * k, (0.95, 0.97, 1.0))
    softbox("R", c + Vector((-0.6, 2.8, 1.8)) * r, c, (3.4 * r, 0.6 * r), 120 * k, (0.9, 0.95, 1.0))
    softbox("T", c + Vector((0.2, 0.1, 3.2)) * r, c, (3.0 * r, 0.6 * r), 80 * k)
    for nm in ("K", "F", "C", "C2", "R", "T"):
        bpy.data.objects[nm].visible_camera = False
    out = []
    asp = res[0] / res[1]
    fov = 2 * math.atan(36.0 / (2 * lens))
    jobs = [(v, c, Vector(VIEWS[v]) if isinstance(v, str) else Vector(v), fill) for v in views]
    for nm, (tg, d, f) in (close or {}).items():
        jobs.append((nm, Vector(tg), Vector(d), f))
    for v, tg, d, f in jobs:
        d.normalize()
        right = d.cross(Vector((0, 0, 1)))
        right = right.normalized() if right.length > 1e-3 else Vector((0, 1, 0))
        up = right.cross(d)
        pts = [Vector((x, y, z)) - c for x in (lo.x, hi.x) for y in (lo.y, hi.y) for z in (lo.z, hi.z)]
        half = max(max(abs(p.dot(right)) for p in pts), max(abs(p.dot(up)) for p in pts) * asp)
        dist = half * f / math.tan(fov / 2) + max(p.dot(d) for p in pts) * (1 if nm_is_view(v) else 0)
        camera(tg + d * dist, tg, lens, clip=(dist * 0.01, dist * 50))
        p = PREVIEW / f"{name}_{v if isinstance(v, str) else 'v%d' % len(out)}.png"
        out.append(render(p, samples, res))
    return out


def nm_is_view(v):
    return not isinstance(v, str) or v in VIEWS


def contact(paths, out, cols=2, width=1400):
    """画像を 1 枚にまとめる"""
    from PIL import Image
    ims = [Image.open(p).convert("RGB") for p in paths]
    w = width // cols
    ims = [i.resize((w, round(i.height * w / i.width)), Image.LANCZOS) for i in ims]
    rows = [ims[i:i + cols] for i in range(0, len(ims), cols)]
    h = sum(max(i.height for i in r) for r in rows)
    sheet = Image.new("RGB", (w * cols, h), (18, 18, 20))
    y = 0
    for r in rows:
        for x, i in enumerate(r):
            sheet.paste(i, (x * w, y))
        y += max(i.height for i in r)
    out = PREVIEW / out if not str(out).startswith("/") else out
    sheet.save(out)
    return out
