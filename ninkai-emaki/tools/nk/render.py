"""ゲーム内の見え方を再現する簡易描画（最近傍テクスチャ＋バニラのエンティティ陰影＋発光）。回転台・動きの連続写真・GIF/MP4 を作る。

    turntable(model, 'out.png')
    clip_sheet(model, clip, 'out.png', frames=10, yaws=(20, 90))
    clip_gif(model, clip, 'out.gif', yaw=60)
カメラの方位は撮影ハーネスと同じ: 0=正面 90=本人の右手側 180=背後。
"""
import math
import subprocess

import numpy as np
from numba import njit
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from .mathx import euler, norm, skeleton
from .paint import rgb

L0, L1 = norm(np.array([.2, 1, -.7])), norm(np.array([-.2, 1, .7]))


@njit(cache=True, fastmath=True)
def _raster(S, D, UV, SH, TINT, two, tex, tw, th, glow, col, zb, near):
    H, W = zb.shape
    for i in range(S.shape[0]):
        if D[i, 0] < near or D[i, 1] < near or D[i, 2] < near:
            continue
        x0, y0, x1, y1, x2, y2 = S[i, 0, 0], S[i, 0, 1], S[i, 1, 0], S[i, 1, 1], S[i, 2, 0], S[i, 2, 1]
        ar = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if abs(ar) < 1e-9:
            continue
        if ar > 0 and not two[i]:       # 画面は y 下向きなので反時計回りの表は負
            continue
        lx, hx = max(0, int(math.floor(min(x0, x1, x2)))), min(W - 1, int(math.ceil(max(x0, x1, x2))))
        ly, hy = max(0, int(math.floor(min(y0, y1, y2)))), min(H - 1, int(math.ceil(max(y0, y1, y2))))
        w0, w1, w2 = 1 / D[i, 0], 1 / D[i, 1], 1 / D[i, 2]
        for y in range(ly, hy + 1):
            for x in range(lx, hx + 1):
                px, py = x + .5, y + .5
                b1 = ((px - x0) * (y2 - y0) - (x2 - x0) * (py - y0)) / ar
                b2 = ((x1 - x0) * (py - y0) - (px - x0) * (y1 - y0)) / ar
                b0 = 1 - b1 - b2
                if b0 < 0 or b1 < 0 or b2 < 0:
                    continue
                iw = b0 * w0 + b1 * w1 + b2 * w2
                z = 1 / iw
                if z >= zb[y, x]:
                    continue
                u = (b0 * UV[i, 0, 0] * w0 + b1 * UV[i, 1, 0] * w1 + b2 * UV[i, 2, 0] * w2) * z
                v = (b0 * UV[i, 0, 1] * w0 + b1 * UV[i, 1, 1] * w1 + b2 * UV[i, 2, 1] * w2) * z
                iu, iv = min(max(int(u), 0), tw - 1), min(max(int(v), 0), th - 1)
                a = tex[iv, iu, 3]
                if a < .1:
                    continue
                s = (b0 * SH[i, 0] * w0 + b1 * SH[i, 1] * w1 + b2 * SH[i, 2] * w2) * z
                ga = glow[iv, iu, 3]
                for c in range(3):
                    q = tex[iv, iu, c] * TINT[i, c] * s
                    q = q * (1 - ga) + glow[iv, iu, c] * ga
                    col[y, x, c] = col[y, x, c] * (1 - a) + q * a
                zb[y, x] = z


class Mesh:
    """モデルを描画用に平たくした物。行列だけ差し替えて何度も描く。"""

    def __init__(self, model):
        t = model.triangles(pose={n: {'rot': -model.bones[n].rot} for n in model.order if model.bones[n].rot.any()})
        self.t, self.model = t, model
        self.tex, self.glow = model.image / 255.0, model.glow / 255.0
        self.names = list(model.order)
        idx = {n: i for i, n in enumerate(self.names)}
        self.bi = np.array([idx[b] for b in t['bone']])
        # 束縛角を外した頂点（skeleton() の行列は束縛角込みで掛かる）
        self.P, self.N = t['P'], t['N']
        self.bones = model.bone_list()
        self.rest = {}
        for n in self.names:
            m = self.bi == idx[n]
            pv = model.bones[n].pivot
            kids = [model.bones[o].pivot for o in self.names if model.bones[o].parent == n]
            c = np.mean(kids, 0) if kids else (self.P[m].reshape(-1, 3).mean(0) if m.any() else pv + [0, -1, 0])
            d = c - pv
            self.rest[n] = d if np.linalg.norm(d) > .05 else np.array([0, -1.0, 0])

    def tint(self, tints):
        d = {**self.model.tints, **(tints or {})}
        return np.array([rgb(d[t]) if t and t in d else (1, 1, 1) for t in self.t['tint']])

    def posed(self, pose):
        mats = skeleton(self.bones, pose)
        M = np.stack([mats[n] for n in self.names])[self.bi]
        P = np.einsum('nij,nkj->nki', M[:, :3, :3], self.P) + M[:, None, :3, 3]
        N = norm(np.einsum('nij,nkj->nki', M[:, :3, :3], self.N))
        return P, N, mats


class Cam:
    def __init__(self, yaw=30, pitch=10, dist=62, target=(0, 16, 0), fov=40, roll=0):
        self.yaw, self.pitch, self.dist, self.target, self.fov, self.roll = yaw, pitch, dist, np.array(target, float), fov, roll

    def basis(self):
        y, p = math.radians(self.yaw), math.radians(self.pitch)
        back = np.array([math.sin(y) * math.cos(p), math.sin(p), -math.cos(y) * math.cos(p)])
        eye = self.target + back * self.dist
        f = -back
        r = norm(np.cross(f, np.array([0, 1.0, 0])))
        return eye, r, np.cross(r, f), f


BG = (rgb(0xDDD6C6), rgb(0xA9A396))


def render(items, cam=None, size=(360, 460), ss=2, ground=True, bg=BG, tints=None, dark=1.0, world_light=True):
    """items: Mesh か (Mesh, pose) か (Mesh, pose, 4x4) の列。dark<1 で夜の見え方（発光だけ明るい）。"""
    cam = cam or Cam()
    W, H = size[0] * ss, size[1] * ss
    eye, r, u, f = cam.basis()
    k = H / 2 / math.tan(math.radians(cam.fov) / 2)
    col = np.zeros((H, W, 3))
    vy = np.linspace(0, 1, H)[:, None, None]
    col[:] = bg[0] * (1 - vy) + bg[1] * vy
    zb = np.full((H, W), 1e9)
    lst = []
    for it in (items if isinstance(items, list) else [items]):
        it = it if isinstance(it, tuple) else (it,)
        me = it[0]
        P, N, _ = me.posed(it[1] if len(it) > 1 else None)
        if len(it) > 2 and it[2] is not None:
            P = P @ it[2][:3, :3].T + it[2][:3, 3]
            N = N @ it[2][:3, :3].T
        lst.append((me, P, N))
    if ground is not False:
        gy = 0.0 if ground is True else ground
        xs, ys = np.meshgrid((np.arange(W) + .5 - W / 2) / k, (H / 2 - np.arange(H) - .5) / k)
        d = f + xs[..., None] * r + ys[..., None] * u
        with np.errstate(divide='ignore', invalid='ignore'):
            t = (gy - eye[1]) / d[..., 1]
        hit = (d[..., 1] < -1e-6) & (t > 0) & (t < 900)
        gx, gz = eye[0] + d[..., 0] * t, eye[2] + d[..., 2] * t
        # 影: 斜め上からの光で地面へ落とす
        sc, M = 3.0, 260
        im = Image.new('L', (M * 2, M * 2), 0)
        dr = ImageDraw.Draw(im)
        for _, P, _ in lst:
            q = P[..., [0, 2]] + (P[..., 1:2] - gy) * np.array([.18, .28])
            for a in (q * sc + M):
                dr.polygon([tuple(v) for v in a], fill=255)
        sh = np.asarray(im.filter(ImageFilter.GaussianBlur(3)), float) / 255
        ix, iz = np.clip(np.nan_to_num(gx * sc + M), 0, 2 * M - 1).astype(int), np.clip(np.nan_to_num(gz * sc + M), 0, 2 * M - 1).astype(int)
        base = np.where(((np.floor(np.nan_to_num(gx) / 16 + .5) + np.floor(np.nan_to_num(gz) / 16 + .5)) % 2 == 0)[..., None], rgb(0x9A9484), rgb(0x918B7B))
        line = (np.abs((np.nan_to_num(gx) / 16 + .5) % 1) < .012) | (np.abs((np.nan_to_num(gz) / 16 + .5) % 1) < .012)
        base = base * np.where(line, .9, 1)[..., None] * (1 - .45 * sh[iz, ix])[..., None]
        fade = np.clip((np.nan_to_num(np.hypot(gx, gz)) - 60) / 130, 0, 1)[..., None]
        g = base * (1 - fade) + col * fade
        col[hit] = g[hit]
        zb[hit] = (t * np.linalg.norm(f) * 1.0)[hit]
    col *= dark
    for me, P, N in lst:
        rel = P - eye
        D = rel @ f
        S = np.stack([W / 2 + k * (rel @ r) / np.maximum(D, 1e-6), H / 2 - k * (rel @ u) / np.maximum(D, 1e-6)], -1)
        two = me.t['two'].astype(bool)
        n = N.copy()
        fc = np.einsum('ij,ij->i', n[:, 0], rel[:, 0]) > 0
        n[two & fc] *= -1
        sh = np.minimum(1, (np.maximum(0, n @ L0) + np.maximum(0, n @ L1)) * .6 + .4) if world_light else np.ones(n.shape[:2])
        _raster(S, D, me.t['UV'].astype(float), sh * dark, me.tint(tints), two, me.tex, me.tex.shape[1], me.tex.shape[0], me.glow, col, zb, 1.0)
    im = Image.fromarray((np.clip(col, 0, 1) * 255).astype(np.uint8))
    return im.resize(size, Image.BOX) if ss > 1 else im


def label(im, text, pos=(6, 4), fill=(40, 34, 30)):
    ImageDraw.Draw(im).text(pos, text, fill=fill, font=ImageFont.load_default(13))
    return im


def grid(ims, cols, path=None):
    w, h = ims[0].size
    rows = (len(ims) + cols - 1) // cols
    out = Image.new('RGB', (w * cols, h * rows), (40, 38, 36))
    for i, im in enumerate(ims):
        out.paste(im, ((i % cols) * w, (i // cols) * h))
    if path:
        out.save(path)
    return out


def bounds(mesh, pose=None):
    P, _, _ = mesh.posed(pose)
    return P.reshape(-1, 3).min(0), P.reshape(-1, 3).max(0)


def turntable(model, path, n=8, pose=None, size=(340, 460), cols=4, pitch=8, tints=None, closeup=None, zoom=1.0, dark=1.0, yaws=None, target=None):
    """回転台。closeup=(目標, 距離) を渡すと寄りを2枚足す。"""
    me = model if isinstance(model, Mesh) else Mesh(model)
    lo, hi = bounds(me, pose)
    c = (lo + hi) / 2 if target is None else np.array(target, float)
    fov = 34
    r = max(hi[1] - lo[1], np.hypot(hi[0] - lo[0], hi[2] - lo[2]) * size[1] / size[0] * .92) / 2 * 1.08
    d = r / math.tan(math.radians(fov / 2)) / zoom
    ims = [render([(me, pose)], Cam(y, pitch, d, c, fov), size, tints=tints, dark=dark) for y in (yaws if yaws is not None else [20 + 360 * i / n for i in range(n)])]
    if closeup:
        for y in (25, -35, 90, 180)[:cols]:
            ims.append(render([(me, pose)], Cam(y, 5, closeup[1], closeup[0], fov), size, tints=tints, dark=dark))
    return grid(ims, cols, path)


def _qmul_align(a, b):
    """単位ベクトル a を b へ回す回転軸×角度(rad)"""
    c = np.cross(a, b)
    n = np.linalg.norm(c)
    return c / n * math.atan2(n, float(np.dot(a, b))) if n > 1e-9 else np.zeros(3)


def _rodrigues(v):
    t = np.linalg.norm(v)
    if t < 1e-9:
        return np.eye(3)
    k = v / t
    K = np.array([[0, -k[2], k[1]], [k[2], 0, -k[0]], [-k[1], k[0], 0]])
    return np.eye(3) + math.sin(t) * K + (1 - math.cos(t)) * K @ K


class Dyn:
    """揺れ骨。Java の NkSprings と同じ積分（先端の質点を 1/3 tick 刻みで解く）。step() を時刻順に呼ぶ。"""
    STEP, K = 1 / 3, .9

    def __init__(self, mesh, breeze=1.0):
        self.m, self.breeze = mesh, breeze
        mo = mesh.model
        dyn = {n for n in mesh.names if mo.bones[n].dyn}
        self.sim = []
        for n in mesh.names:           # 揺れ骨と、その下にぶら下がる骨
            if n in dyn or mo.bones[n].parent in self.sim:
                self.sim.append(n)
        self.tail_v, self.down = {}, {}
        rest = skeleton(mesh.bones)
        for n in self.sim:
            b = mo.bones[n]
            v = None
            for o in mesh.names:
                if mo.bones[o].parent == n and np.linalg.norm(mo.bones[o].pivot - b.pivot) > .05:
                    v = mo.bones[o].pivot - b.pivot
                    break
            if v is None:
                v = mesh.rest[n] * 2 if np.linalg.norm(mesh.rest[n] * 2) > .3 else np.array([0, -1.0, 0])
            self.tail_v[n] = v
            self.down[n] = rest[n][:3, :3].T @ np.array([0, -1.0, 0])
        self.tail, self.prev, self.piv, self.rest_q, self.spr, self.delta = {}, {}, {}, {}, {}, {}
        self.time = None

    def _wind(self, t):
        a = t * .004 + math.sin(t * .0017) * 1.3
        g = .10 + .07 * math.sin(t * .11) + .05 * math.sin(t * .29) + .2 * max(0, math.sin(t * .021)) ** 6
        s = g * self.breeze
        return np.array([math.cos(a) * s, math.sin(t * .17) * s * .15, math.sin(a) * s])

    def step(self, pose_fn, t, move=(0, 0, 0)):
        """時刻 t(tick) まで進め、揺れを足した姿勢を返す。pose_fn(t)→姿勢、move=体の進む速さ(px/tick, モデル座標。前進は -Z)"""
        move = np.asarray(move, float)
        if self.time is None:
            self._sub(pose_fn(t), move * t, t, True)
            self.time = t
        while self.time + self.STEP <= t + 1e-6:
            self.time += self.STEP
            self._sub(pose_fn(self.time), move * self.time, self.time, False)
        pose = {k: dict(v) for k, v in pose_fn(t).items()}
        from .mathx import to_euler
        for n in self.sim:
            if n in self.delta:
                bind = self.m.model.bones[n].rot
                cur = euler(bind + np.asarray(pose.get(n, {}).get('rot', (0, 0, 0)), float)) @ self.delta[n]
                pose.setdefault(n, {})['rot'] = to_euler(cur) - bind
        return pose

    def _sub(self, pose, origin, time, reset):
        mo = self.m.model
        mats = skeleton(self.m.bones, pose)
        wind = self._wind(time)
        cap = []
        for c in mo.colliders:
            M = mats[c['bone']]
            cap.append((c['bone'], M[:3, :3] @ c['a'] + M[:3, 3] + origin, M[:3, :3] @ c['b'] + M[:3, 3] + origin, c['r']))
        h2, S = self.STEP ** 2 * self.K, self.STEP
        for n in self.sim:
            b = mo.bones[n]
            par = b.parent
            if par in self.spr:
                P, Q = self.piv[par], self.spr[par]
            else:
                M = mats[par]
                P, Q = M[:3, :3] @ mo.bones[par].pivot + M[:3, 3] + origin, M[:3, :3]
            q0 = pose.get(n, {})
            p = P + Q @ (b.pivot - mo.bones[par].pivot + np.asarray(q0.get('pos', (0, 0, 0)), float))
            q = Q @ euler(b.rot + np.asarray(q0.get('rot', (0, 0, 0)), float))
            tv = self.tail_v[n]
            ln = np.linalg.norm(tv)
            tl = tv / ln
            tr = q @ tl
            d = b.dyn
            if not d:
                self.spr[n], self.piv[n] = q, p
                continue
            if reset or n not in self.tail:
                self.tail[n] = p + tr * ln
                self.prev[n] = self.tail[n].copy()
                self.spr[n], self.delta[n] = q, np.eye(3)
            else:
                rot = q @ self.rest_q[n].T
                f = 1 - d['drag']
                for a in (self.tail, self.prev):
                    a[n] = a[n] + (p + rot @ (a[n] - self.piv[n]) - a[n]) * f
                x = self.tail[n] - p
                u = (self.tail[n] - self.prev[n]) * d['damp'] ** S
                self.prev[n] = self.tail[n].copy()
                g = np.array([0, -1.0, 0]) - q @ self.down[n]
                x = x + u + (tr * ln - x) * max(d['stiff'], .01) * h2 + g * d['grav'] * h2 * ln + wind * h2 * ln * d.get('wind', 1)
                for (bn, A, B, r) in cap:
                    if bn == n:
                        continue
                    ab = B - A
                    l2 = ab @ ab
                    w = 0 if l2 < 1e-9 else np.clip((x + p - A) @ ab / l2, 0, 1)
                    c = x + p - A - ab * w
                    ds = np.linalg.norm(c)
                    if 1e-6 < ds < r:
                        x = x + c * ((r - ds) / ds)
                x = norm(x) if np.linalg.norm(x) > 1e-6 else tr
                v = _qmul_align(tl, q.T @ x)
                lim = np.radians(d['limit'])
                k = lim * .7
                a = np.abs(v)
                ov = np.maximum(0, (a - k) / np.maximum(lim - k, 1e-9))
                v = np.where(a <= k, v, np.sign(v) * (k + (lim - k) * ov / (1 + ov)))
                self.delta[n] = _rodrigues(v)
                self.spr[n] = q @ self.delta[n]
                self.tail[n] = p + self.spr[n] @ tl * ln
            self.rest_q[n], self.piv[n] = q, p


def _frames(model, clip, times, dyn=True, move=(0, 0, 0)):
    from . import anim
    me = model if isinstance(model, Mesh) else Mesh(model)
    js = clip if isinstance(clip, dict) else clip.to_json()
    L, loop = js['length'], js.get('loop') == 'loop'
    d = Dyn(me) if dyn and any(b.dyn for b in me.model.bones.values()) else None
    memo = {}

    def at(t):
        k = round(t % L if loop and L else max(0.0, min(t, L)), 4)
        if k not in memo:
            memo[k] = anim.pose_at(js, k)
        return memo[k]
    warm = math.ceil(24 / L) * L if loop and L else 12
    if d:
        for i in range(int(warm)):
            d.step(at, i - warm, move)
    return me, [d.step(at, t, move) if d else at(t) for t in times], js


def clip_sheet(model, clip, path, frames=10, yaws=(20, 90), size=(230, 300), dist=78, target=(0, 15, 0), times=None, move=(0, 0, 0), pitch=6, dyn=True, cols=None, fov=34):
    L = clip['length'] if isinstance(clip, dict) else clip.length
    loop = (clip if isinstance(clip, dict) else clip.to_json()).get('loop') == 'loop'
    times = times if times is not None else [L * i / (frames if loop else frames - 1) for i in range(frames)]
    me, ps, js = _frames(model, clip, times, dyn, move)
    ims = []
    for y in yaws:
        for t, p in zip(times, ps):
            ims.append(label(render([(me, p)], Cam(y, pitch, dist, target, fov), size), f't={t:.1f} y{y}'))
    return grid(ims, cols or len(times), path)


def clip_gif(model, clip, path, yaw=60, size=(360, 420), dist=78, target=(0, 15, 0), fps=20, speed=1.0, move=(0, 0, 0), pitch=6, loops=2, spin=0):
    """path が .mp4 なら ffmpeg で書く。"""
    L = clip['length'] if isinstance(clip, dict) else clip.length
    js = clip if isinstance(clip, dict) else clip.to_json()
    n = max(2, int(L / 20 / speed * fps))
    times = [L * i / n for i in range(n)]
    if js.get('loop') != 'loop':
        times += [L] * int(fps * .4)
    me, ps, _ = _frames(model, js, times, True, move)
    ims = [render([(me, p)], Cam(yaw + spin * i / len(ps), pitch, dist, target, 34), size) for i, p in enumerate(ps)]
    if path.endswith('.mp4'):
        p = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{size[0]}x{size[1]}', '-r', str(fps), '-i', '-',
                              '-pix_fmt', 'yuv420p', '-crf', '18', path], stdin=subprocess.PIPE)
        for _ in range(loops):
            for im in ims:
                p.stdin.write(im.tobytes())
        p.stdin.close()
        p.wait()
    else:
        ims[0].save(path, save_all=True, append_images=ims[1:], duration=int(1000 / fps), loop=0)
    return path


def fp_render(items, size=(480, 270), fov=70, cam_rot=(0, 0, 0), ss=2, bg=BG):
    """一人称の見え方。items は視点座標(px, 目=原点)で置いた (Mesh, pose, 4x4)。"""
    c = Cam(180, 0, 0, (0, 0, 0), fov)
    R = euler(cam_rot)
    eye, r, u, f = np.zeros(3), R @ [1, 0, 0], R @ [0, 1, 0], R @ [0, 0, -1]
    c.basis = lambda: (eye, r, u, f)
    return render(items, c, size, ss, ground=False, bg=bg)


def texture_view(model, path, k=3):
    im = Image.fromarray(model.image)
    bgc = Image.new('RGBA', im.size, (90, 120, 130, 255))
    bgc.alpha_composite(im)
    bgc.convert('RGB').resize((im.width * k, im.height * k), Image.NEAREST).save(path)
