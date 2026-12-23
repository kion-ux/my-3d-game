#!/usr/bin/env python3
"""手のモデルをオフラインで描く（ゲームを起動せずに印や形を確かめるための簡易レンダラ）。

  python3 preview.py model  out.png              手そのものを回して見る
  python3 preview.py signs  out.png [印…]        印を一人称＋正面＋左右から
  python3 preview.py shapes out.png [形…]        指の形
"""
import json
import sys
from pathlib import Path
import numpy as np
from numba import njit
from PIL import Image, ImageDraw
import handrig as R

RES = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/ninkai'
SKIN_TINT = np.array([214, 160, 124]) / 255 / .92
SLEEVE_TINT = np.array([44, 52, 84]) / 255


@njit(fastmath=True)
def raster(X, Y, Z, UV, C, tex, img, dep, ss):
    H, W = dep.shape
    th, tw = tex.shape[0], tex.shape[1]
    for t in range(X.shape[0]):
        x0, x1, x2 = X[t]; y0, y1, y2 = Y[t]
        z0, z1, z2 = Z[t]
        if z0 <= .3 or z1 <= .3 or z2 <= .3:
            continue
        area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if area >= 0:          # 画面は y 下向きなので、反時計回りの面は負
            continue
        ax, bx = max(0, int(min(x0, x1, x2))), min(W - 1, int(max(x0, x1, x2)) + 1)
        ay, by = max(0, int(min(y0, y1, y2))), min(H - 1, int(max(y0, y1, y2)) + 1)
        for y in range(ay, by + 1):
            for x in range(ax, bx + 1):
                px, py = x + .5, y + .5
                w0 = ((x1 - px) * (y2 - py) - (x2 - px) * (y1 - py)) / area
                w1 = ((x2 - px) * (y0 - py) - (x0 - px) * (y2 - py)) / area
                w2 = 1 - w0 - w1
                if w0 < 0 or w1 < 0 or w2 < 0:
                    continue
                iz = w0 / z0 + w1 / z1 + w2 / z2
                if iz <= dep[y, x]:
                    continue
                k0, k1, k2 = w0 / z0 / iz, w1 / z1 / iz, w2 / z2 / iz
                u = k0 * UV[t, 0, 0] + k1 * UV[t, 1, 0] + k2 * UV[t, 2, 0]
                v = k0 * UV[t, 0, 1] + k1 * UV[t, 1, 1] + k2 * UV[t, 2, 1]
                tx, ty = min(tw - 1, max(0, int(u * tw))), min(th - 1, max(0, int(v * th)))
                if tex[ty, tx, 3] < .1:
                    continue
                dep[y, x] = iz
                for c in range(3):
                    img[y, x, c] = tex[ty, tx, c] * (k0 * C[t, 0, c] + k1 * C[t, 1, c] + k2 * C[t, 2, c])


class Model:
    def __init__(self, name):
        o = json.loads((RES / f'nk_models/player/{name}.json').read_text())
        v = np.array(o['verts'], float).reshape(-1, 11)
        self.bones, self.scale = o['bones'], o['scale']
        self.b = v[:, 0].astype(int); self.p = v[:, 1:4]; self.uv = v[:, 4:6]; self.n = v[:, 6:9]; self.ao = v[:, 9]; self.mat = v[:, 10].astype(int)
        q = np.array(o['quads']).reshape(-1, 4)
        self.tri = np.concatenate([q[:, [0, 1, 2]], q[:, [0, 2, 3]]])
        self.tex = np.asarray(Image.open(RES / o['texture']).convert('RGBA'), float) / 255

    def pose(self, M, shape, elbow=None, left=False):
        """M: 手首の行列(4x4)。elbow: 肘の位置（世界）。戻り値 (頂点, 法線)"""
        pal = R.palette(shape)
        S = np.diag([-1., 1, 1, 1]) if left else np.eye(4)
        hand = M @ S
        if elbow is None:
            arm = hand
        else:
            arm = arm_matrix(M, elbow, left) @ S
        mats = []
        for b in self.bones:
            if b == 'arm':
                m = arm
            elif b.startswith('wrist@'):
                m = blend(arm, hand, float(b[6:]))
            else:
                m = hand @ pal[b]
            mats.append(m)
        mats = np.array(mats)[self.b]
        P = np.einsum('nij,nj->ni', mats[:, :3, :3], self.p) + mats[:, :3, 3]
        N = np.einsum('nij,nj->ni', mats[:, :3, :3], self.n)
        tri = self.tri[:, ::-1] if left else self.tri
        return P, N, tri


def qslerp(a, b, t):
    from scipy.spatial.transform import Rotation as Ro, Slerp
    return Slerp([0, 1], Ro.from_matrix([a, b]))(t).as_matrix()


def blend(arm, hand, t):
    m = np.eye(4)
    s = np.sign(np.linalg.det(arm[:3, :3]))
    F = np.diag([s, 1, 1])
    m[:3, :3] = qslerp(arm[:3, :3] @ F, hand[:3, :3] @ F, t) @ F
    m[:3, 3] = hand[:3, 3]
    return m


def arm_matrix(M, elbow, left):
    """肘の位置から前腕の向きを決め、捻りは手首に合わせる（鏡像は後で掛ける）"""
    w = M[:3, 3]
    y = elbow - w; y = y / np.linalg.norm(y)
    # 手の Y 軸を y へ最短回転させたものが前腕の姿勢
    hy = M[:3, 1]
    v, c = np.cross(hy, y), np.dot(hy, y)
    K = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    Rm = np.eye(3) + K + K @ K / max(1 + c, .05)
    m = np.eye(4); m[:3, :3] = Rm @ M[:3, :3]; m[:3, 3] = w
    return m


L0 = np.array([.2, 1, -.7]); L0 /= np.linalg.norm(L0)
L1 = np.array([-.2, 1, .7]); L1 /= np.linalg.norm(L1)


def render(parts, view, W=360, H=360, fov=70, bg=(116, 132, 150), ss=2, light=1.0):
    """parts: [(Model, P, N, tri)]。view: 4x4（世界→視点。視点は -Z を見る）"""
    w, h = W * ss, H * ss
    img = np.ones((h, w, 3)) * np.array(bg) / 255
    dep = np.zeros((h, w))
    f = h / 2 / np.tan(np.radians(fov / 2))
    for mdl, P, N, tri in parts:
        V = P @ view[:3, :3].T + view[:3, 3]
        z = np.maximum(-V[:, 2], 1e-3)
        x = w / 2 + V[:, 0] / z * f; y = h / 2 - V[:, 1] / z * f
        z = -V[:, 2]
        nn = N / np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-6)
        lt = np.minimum(1, (np.maximum(0, nn @ L0) + np.maximum(0, nn @ L1)) * .6 + .4)
        col = np.ones((len(P), 3))
        col[mdl.mat == 0] = SKIN_TINT; col[mdl.mat == 4] = SKIN_TINT * .55 + .45 * np.array([1, .87, .82]); col[mdl.mat == 3] = SLEEVE_TINT * 1.5
        ao = mdl.ao[:, None]
        col = col * (lt * light)[:, None] * (ao ** np.array([.8, 1.0, .95]))
        raster(x[tri], y[tri], z[tri], mdl.uv[tri], np.minimum(col, 1.3)[tri], mdl.tex, img, dep, ss)
    img = np.clip(img, 0, 1).reshape(H, ss, W, ss, 3).mean((1, 3))
    return Image.fromarray((img * 255).astype(np.uint8))


def look(eye, target, up=(0, 1, 0)):
    eye, target = np.asarray(eye, float), np.asarray(target, float)
    z = eye - target; z /= np.linalg.norm(z)
    x = np.cross(up, z); x /= np.linalg.norm(x)
    y = np.cross(z, x)
    m = np.eye(4); m[0, :3], m[1, :3], m[2, :3] = x, y, z
    m[:3, 3] = -m[:3, :3] @ eye
    return m


def sheet(ims, cols, labels=None):
    W, H = ims[0].size
    rows = (len(ims) + cols - 1) // cols
    s = Image.new('RGB', (W * cols, H * rows), (20, 20, 20))
    d = ImageDraw.Draw(s)
    for i, im in enumerate(ims):
        s.paste(im, (i % cols * W, i // cols * H))
        if labels:
            d.text((i % cols * W + 5, i // cols * H + 4), labels[i], fill=(255, 235, 90))
    return s


FP_ANCHOR = np.array([0, -3.6, -9.])


def fp_elbow(w, M, side):
    """一人称の肘。手首の自然な向き(+Y)と、画面下の肘の定位置の間をとる"""
    rest = np.array([side * 6.4, -11.5, -1.0])
    d = rest - w; d /= np.linalg.norm(d)
    h = M[:3, 1]
    y = d + h * .35
    y /= np.linalg.norm(y)
    return w + y * 9


def sign_parts(mdl, sign, shapes, origin, scale=1.0, fp=True):
    out = []
    for s, side in (('r', 1), ('l', -1)):
        h = sign[s]
        M = R.mat(R.euler(h['rot']), origin + np.array(h['pos']) * scale)
        el = fp_elbow(M[:3, 3], M, side) if fp else M[:3, 3] + np.array([side * 3.5, -5, 8.]) * .6
        P, N, tri = mdl.pose(M, shapes[h['hand']], el, s == 'l')
        out.append((mdl, P, N, tri))
    return out


def main():
    cmd, out = sys.argv[1], sys.argv[2]
    names = sys.argv[3:]
    shapes = json.loads((RES / 'nk_anims/hands.json').read_text()) if (RES / 'nk_anims/hands.json').exists() else {}
    fp = Model('hand_fp')
    if cmd == 'model':
        shp = {f: [6, 8, 5, 0] for f in R.FINGERS}
        shp['thumb'] = [8, 14, 0, 12]
        ims = []
        for yaw in (90, 45, 0, -90, 180, 135):       # 90=甲側
            a = np.radians(yaw)
            eye = np.array([np.sin(a) * 14, 4, -np.cos(a) * 14])
            P, N, tri = fp.pose(np.eye(4), shp)
            ims.append(render([(fp, P, N, tri)], look(eye, (0, 1.2, 0)), 480, 640, 50))
        sheet(ims, 3).save(out)
    elif cmd == 'shapes':
        ims, lab = [], []
        for n in names or shapes:
            for yaw in (90, 0, -90):
                a = np.radians(yaw)
                P, N, tri = fp.pose(np.eye(4), shapes[n])
                ims.append(render([(fp, P, N, tri)], look((np.sin(a) * 9, 0, -np.cos(a) * 9), (0, -1.6, 0)), 200, 240, 45)); lab.append(n)
        sheet(ims, 9, lab).save(out)
    elif cmd == 'fp':
        signs = json.loads((RES / 'nk_anims/signs.json').read_text())
        ns = names or list(signs)
        ims = [render(sign_parts(fp, signs[n], shapes, FP_ANCHOR), np.eye(4), 800, 520).crop((100, 170, 700, 520)) for n in ns]
        sheet(ims, 3, ns).save(out)
    elif cmd == 'signs':
        signs = json.loads((RES / 'nk_anims/signs.json').read_text())
        ims, lab = [], []
        c = FP_ANCHOR
        for n in names or signs:
            parts = sign_parts(fp, signs[n], shapes, c)
            ims.append(render(parts, np.eye(4), 480, 400)); lab.append(n + ' FP')
            for nm, e in (('front', (0, 1, -11)), ('left', (-10, 1, -4)), ('top', (3, 9, 3))):
                ims.append(render(parts, look(c + np.array(e), c), 300, 400, 50)); lab.append(n + ' ' + nm)
        W = [480, 300, 300, 300]
        rows = len(ims) // 4
        two = len(names or signs) > 3
        S = Image.new('RGB', (1380 * (2 if two else 1), 400 * ((rows + 1) // 2 if two else rows)))
        d = ImageDraw.Draw(S)
        for i, im in enumerate(ims):
            r, k = divmod(i, 4)
            x = sum(W[:k]) + (1380 * (r % 2) if two else 0); y = 400 * (r // 2 if two else r)
            S.paste(im, (x, y)); d.text((x + 5, y + 4), lab[i], fill=(255, 235, 90))
        S.save(out)


if __name__ == '__main__':
    main()
