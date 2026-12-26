"""太陽方向の深度図 (遠景の影用)。

  python bake_sun.py             T_SunDepth.png と sun_shadow.json を作って数値検証
  python bake_sun.py --check     作り直さず、Cycles の影と見比べる図も作る

右手系の Blender で撮り、軸だけ UE へ直す (y 反転)。内積で引くので左右の向きは画像と一致する。
"""
import argparse
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bpy
import numpy as np
from mathutils import Matrix, Vector

import gen_city as gc
from twlib import *

N = 4096
RECEIVE = (-124.0, 146.0, -124.0, 144.0, -7.5, 101.0)       # 影を受ける範囲 (m)
STATIC_PARTS = ("SM_Crane_Base", "SM_Sluice_Frame", "SM_Bell_Frame", "SM_Wheel_Frame", "SM_Lift_Mast_5m", "SM_Lift_Head", "SM_Gate_Frame")


def axes():
    d = Vector(json.loads((DATA / "sun.json").read_text())["dir_to_sun_blender"]).normalized()
    right = Vector((0, 0, 1)).cross(d).normalized()
    up = d.cross(right).normalized()
    return right, up, -d


def frame():
    r, u, a = axes()
    x0, x1, y0, y1, z0, z1 = RECEIVE
    c = Vector(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2))
    pts = [Vector((x, y, z)) - c for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)]
    ext = lambda v: (min(p.dot(v) for p in pts), max(p.dot(v) for p in pts))
    (r0, r1), (u0, u1), (a0, a1) = ext(r), ext(u), ext(a)
    c = c + r * ((r0 + r1) / 2) + u * ((u0 + u1) / 2)
    return r, u, a, c, ((r1 - r0) / 2 + .5, (u1 - u0) / 2 + .5), (a0 - 60.0, a1 + 1.0)


def build():
    """影を落とす物だけのシーン。葉は透過が要るので専用材質, ほかは無地"""
    c, S, q = gc.level()
    gd = json.loads((DATA / "kit" / "gen_city.json").read_text(encoding="utf-8"))
    bpy.ops.wm.open_mainfile(filepath=str(gc.CACHE / "lib.blend"))
    plain, leaf = bpy.data.materials.new("plain"), bpy.data.materials.new("leaf")
    for n in gd:
        if n == "SM_Water_Sea":
            continue
        before = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=str(MESH / "Env" / f"{n}.fbx"))
        for o in [o for o in bpy.data.objects if o not in before]:
            if o.name.startswith("UCX"):
                bpy.data.objects.remove(o)
            else:
                o.data.transform(o.matrix_world.copy())
                o.matrix_world = Matrix.Translation(Vector(gd[n]["origin"]))
    for me in bpy.data.meshes:
        for i, m in enumerate(me.materials):
            me.materials[i] = leaf if m and m.name.startswith("MI_Ivy") else plain
    k = 0
    for i in c.items + [d for d in c.dyn if d.mesh in STATIC_PARTS]:
        if i.tag in ("water", "fall", "ground"):
            continue
        o = bpy.data.objects.new(i.mesh, bpy.data.meshes[i.mesh])
        o.matrix_world = Matrix(i.mat().tolist())
        bpy.context.scene.collection.objects.link(o)
        k += 1
    print("objects", k, flush=True)


def mode(kind):
    """無地と葉の材質を, 欲しい量をそのまま光らせるものへ差し替える"""
    for name in ("plain", "leaf"):
        m = bpy.data.materials[name]
        m.use_nodes = True
        t = m.node_tree
        t.nodes.clear()
        out = t.nodes.new("ShaderNodeOutputMaterial")
        if kind == "dif":
            sh = t.nodes.new("ShaderNodeBsdfDiffuse")
            sh.inputs[0].default_value = (.8, .8, .8, 1)
        else:
            sh = t.nodes.new("ShaderNodeEmission")
            src = t.nodes.new("ShaderNodeCameraData").outputs["View Z Depth"] if kind == "z" else t.nodes.new("ShaderNodeNewGeometry").outputs["Position" if kind == "pos" else "Normal"]
            t.links.new(src, sh.inputs[0])
        if name == "leaf":
            im = t.nodes.new("ShaderNodeTexImage")
            im.image = bpy.data.images.load(str(TEX / "T_Ivy_BC.png"), check_existing=True)
            cut, tr, mx = t.nodes.new("ShaderNodeMath"), t.nodes.new("ShaderNodeBsdfTransparent"), t.nodes.new("ShaderNodeMixShader")
            cut.operation = "GREATER_THAN"
            cut.inputs[1].default_value = .5
            t.links.new(im.outputs[1], cut.inputs[0])
            t.links.new(cut.outputs[0], mx.inputs[0])
            t.links.new(tr.outputs[0], mx.inputs[1])
            t.links.new(sh.outputs[0], mx.inputs[2])
            sh = mx
        t.links.new(sh.outputs[0], out.inputs[0])


def exr(path, kind, res, samples=1):
    """kind の値を 32 bit で撮り (h,w,4) で返す。上の行が先"""
    mode(kind)
    s = bpy.context.scene
    s.render.engine = "CYCLES"
    s.cycles.device = "CPU"
    s.cycles.samples = samples
    s.cycles.use_denoising = False
    s.cycles.use_adaptive_sampling = False
    s.cycles.max_bounces = 0
    s.cycles.transparent_max_bounces = 24
    s.cycles.sample_clamp_direct = 0
    s.cycles.pixel_filter_type = "BOX"
    s.cycles.filter_width = .01
    s.render.film_transparent = True
    s.render.threads_mode = "FIXED"
    s.render.threads = THREADS
    s.render.resolution_x, s.render.resolution_y = res
    s.render.resolution_percentage = 100
    im = s.render.image_settings
    im.file_format = "OPEN_EXR"
    im.color_mode = "RGBA"
    im.color_depth = "32"
    im.exr_codec = "ZIP"
    s.render.filepath = str(path)
    with heavy("sun"):
        bpy.ops.render.render(write_still=True)
    i = bpy.data.images.load(str(path))
    i.colorspace_settings.name = "Non-Color"
    a = np.empty(res[0] * res[1] * 4, np.float32)
    i.pixels.foreach_get(a)
    bpy.data.images.remove(i)
    Path(path).unlink()
    return a.reshape(res[1], res[0], 4)[::-1]


def bake():
    r, u, a, c, half, (d0, d1) = frame()
    cam = bpy.data.objects.new("SunCam", bpy.data.cameras.new("SunCam"))
    bpy.context.scene.collection.objects.link(cam)
    ca = cam.data
    ca.type = "ORTHO"
    ca.sensor_fit = "HORIZONTAL"
    ca.ortho_scale = 2 * half[0]
    ca.clip_start, ca.clip_end = .01, (d1 - d0) + 700
    s = bpy.context.scene
    # 画素を横長にして 4096x4096 に収める
    s.render.pixel_aspect_x, s.render.pixel_aspect_y = 1.0, 1.0
    ratio = half[0] / half[1]
    if ratio >= 1:
        s.render.pixel_aspect_x = ratio
    back = 600.0
    M = Matrix((( *r, 0), (*u, 0), (*(-a), 0), (0, 0, 0, 1))).transposed()
    M.translation = c + a * (d0 - back)
    cam.matrix_world = M
    s.camera = cam
    t = time.time()
    e = exr(PREVIEW / "sun_depth.exr", "z", (N, N))
    s.render.pixel_aspect_x = 1.0
    z = np.where(e[..., 3] > .5, e[..., 0], 1e9).astype(np.float64)
    print("depth render", round(time.time() - t), "s", z.min(), np.median(z), flush=True)
    miss = z > 1e8
    dep = z - back + d0                                     # origin からの深さ (m)
    near = (dep < d0) & ~miss
    print("casters clipped to the near plane:", int(near.sum()), " miss:", round(float(miss.mean()), 4))
    q = np.clip((dep - d0) / (d1 - d0), 0, 1)
    v = np.round(q * 65535).astype(np.uint32)
    v[miss] = 65535
    out = np.zeros((N, N, 4), np.uint8)
    out[..., 0], out[..., 1], out[..., 2], out[..., 3] = v >> 8, v & 255, np.where(miss, 255, 0), 255
    from PIL import Image
    Image.fromarray(out, "RGBA").save(TEX / "T_SunDepth.png", compress_level=6)
    f = lambda w: [round(w.x, 8), round(-w.y, 8), round(w.z, 8)]
    j = {"right": f(r), "up": f(u), "axis": f(a), "origin": [round(x, 3) for x in (c.x * 100, -c.y * 100, c.z * 100)], "half": [round(half[0] * 100, 3), round(half[1] * 100, 3)], "pixels": [N, N],
         "depth_min": round(d0 * 100, 3), "depth_max": round(d1 * 100, 3), "normal_bias": 12.0, "depth_bias": 10.0}
    write_json("sun_shadow.json", j)
    print(json.dumps(j))


class Map:
    """書き出したファイルだけを読んで引く。エンジンの材質と同じ式"""

    def __init__(self):
        from PIL import Image
        Image.MAX_IMAGE_PIXELS = None
        self.j = j = json.loads((DATA / "sun_shadow.json").read_text())
        p = np.asarray(Image.open(TEX / "T_SunDepth.png")).astype(np.float64)
        self.d = (p[..., 0] * 256 + p[..., 1]) / 65535 * (j["depth_max"] - j["depth_min"]) + j["depth_min"]
        self.d[p[..., 2] > 128] = 1e9
        self.v = [np.array(j[k]) for k in ("right", "up", "axis", "origin")]

    def uvd(self, P):
        r, u, a, o = self.v
        q = P - o
        h = self.j["half"]
        return (q @ r) / (2 * h[0]) + .5, -(q @ u) / (2 * h[1]) + .5, q @ a

    def lit(self, P, nor):
        """1=日向。2x2 の比較を面積で混ぜる"""
        s = self.j
        u, v, d = self.uvd(P + nor * s["normal_bias"])
        w, h = s["pixels"]
        x, y = u * w - .5, v * h - .5
        i, k = np.floor(x).astype(int), np.floor(y).astype(int)
        f, g = x - i, y - k
        t = 0
        for a, b, m in ((0, 0, (1 - f) * (1 - g)), (1, 0, f * (1 - g)), (0, 1, (1 - f) * g), (1, 1, f * g)):
            t = t + m * (d - s["depth_bias"] <= self.d[np.clip(k + b, 0, h - 1), np.clip(i + a, 0, w - 1)])
        return np.where((u > 0) & (u < 1) & (v > 0) & (v < 1), t, 1.0)


def verify_points():
    """既知の点を射影し、光線で求めた真の深さと地図の値を比べる"""
    m = Map()
    dg = bpy.context.evaluated_depsgraph_get()
    r, u, a, c, half, dr = frame()
    rng = np.random.default_rng(4)
    err, n, off = [], 0, 0
    for _ in range(4000):
        x, y = rng.uniform(-half[0] * .97, half[0] * .97), rng.uniform(-half[1] * .97, half[1] * .97)
        o = c + r * x + u * y + a * (dr[0] - 500)
        h = bpy.context.scene.ray_cast(dg, o, a, distance=2000)
        if not h[0]:
            continue
        if "Ivy" in h[4].name or "Tree" in h[4].name or "Bush" in h[4].name:
            continue
        if not all(RECEIVE[2 * k] < h[1][k] < RECEIVE[2 * k + 1] for k in range(3)):
            continue                                      # 影を受けない遠景は深さの範囲外でよい
        P = np.array([h[1].x * 100, -h[1].y * 100, h[1].z * 100])
        U, V, D = m.uvd(P)
        w = m.j["pixels"][0]
        i, k = int(U * w), int(V * w)
        nb = m.d[max(0, k - 1):k + 2, max(0, i - 1):i + 2]
        e = np.abs(nb - D).min()
        n += 1
        err.append(e)
        off += e > 12
    e = np.array(err)
    print(f"known points: {n}, |depth error| median {np.median(e):.2f} cm, 95% {np.percentile(e, 95):.2f} cm, >12 cm: {off}", flush=True)


def compare(views=("street", "back2", "market")):
    from PIL import Image
    m = Map()
    s = bpy.context.scene
    d = -axes()[2]
    li = bpy.data.lights.new("S", "SUN")
    li.energy, li.angle = 3, 0
    lo = bpy.data.objects.new("S", li)
    lo.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
    s.collection.objects.link(lo)
    w = bpy.data.worlds.new("black")
    w.use_nodes = True
    w.node_tree.nodes["Background"].inputs[1].default_value = 0
    s.world = w
    V = {"street": ((26.5, 4.6, 8.0), (75, 7.2, 3), 22), "back2": ((138, 4, 47), (20, 10, 2), 24), "market": ((-32, 16, 22), (10, 18, 0), 24)}
    rows = []
    for n in views:
        a, b, lens = V[n]
        camera(a, b, lens, clip=(.05, 3000))
        P, Nn, dif = (exr(PREVIEW / f"cmp_{n}_{k}.exr", k, (960, 540))[..., :3].astype(np.float64) for k in ("pos", "nor", "dif"))
        dif = dif[..., 0]
        hit = np.abs(Nn).sum(-1) > .1
        Pu = np.stack([P[..., 0] * 100, -P[..., 1] * 100, P[..., 2] * 100], -1)
        Nu = np.stack([Nn[..., 0], -Nn[..., 1], Nn[..., 2]], -1)
        cosn = Nn @ np.array(d)
        inb = hit & (P[..., 0] > -120) & (P[..., 0] < 146) & (np.abs(P[..., 1]) < 122)
        lit = m.lit(Pu, Nu) * (cosn > 0)
        true = dif > 1e-4
        use = inb & (cosn > .12)
        agree = ((lit > .5) == true)[use].mean()
        print(f"compare {n}: {use.sum()} px facing the sun, agreement {agree * 100:.2f} %, map says lit/cycles dark {((lit > .5) & ~true)[use].mean() * 100:.2f} %, map dark/cycles lit {((lit <= .5) & true)[use].mean() * 100:.2f} %", flush=True)
        sh = np.clip(cosn, 0, 1)
        A, B = (.12 + .88 * true * sh) * hit, (.12 + .88 * lit * sh) * hit
        D = np.where(use & ((lit > .5) != true), 1.0, 0)
        im = np.concatenate([np.dstack([A] * 3), np.dstack([B] * 3), np.dstack([np.maximum(D, A * .4), A * .4, A * .4])], 1)
        rows.append((np.clip(im, 0, 1) ** .45 * 255).astype(np.uint8))
    im = Image.fromarray(np.concatenate(rows, 0))
    im.resize((1500, round(im.height * 1500 / im.width)), Image.LANCZOS).save(PREVIEW / "sun_compare.png")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    a = ap.parse_args()
    build()
    if not a.check:
        bake()
    verify_points()
    compare()


if __name__ == "__main__":
    main()
