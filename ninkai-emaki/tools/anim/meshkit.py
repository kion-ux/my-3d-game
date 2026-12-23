"""手のメッシュを組むための小道具（ロフト・箱・UVアトラス・AO）。"""
import numpy as np


class Atlas:
    """棚詰めのテクスチャアトラス。描画は後でまとめて行う"""

    def __init__(self, size):
        self.size = size
        self.img = np.zeros((size, size, 4), np.float32)
        self.x = self.y = 1
        self.row = 0

    def rect(self, w, h):
        w, h = int(np.ceil(w)), int(np.ceil(h))
        if self.x + w + 2 > self.size:
            self.x, self.y, self.row = 1, self.y + self.row + 2, 0
        if self.y + h + 1 > self.size:
            raise RuntimeError(f'アトラスが足りない y={self.y} h={h}')
        r = (self.x, self.y, w, h)
        self.x += w + 2
        self.row = max(self.row, h)
        return r

    def paint(self, r, rgb):
        """rgb: (h,w,3) 0..1。縁を1画素ぶん外へ伸ばしてにじみを防ぐ"""
        x, y, w, h = r
        p = np.pad(rgb, ((1, 1), (1, 1), (0, 0)), mode='edge')
        self.img[y - 1:y + h + 1, x - 1:x + w + 1, :3] = p
        self.img[y - 1:y + h + 1, x - 1:x + w + 1, 3] = 1


class Mesh:
    """頂点は「骨の局所座標」で持つ。bone は handrig.palette の名前"""

    def __init__(self):
        self.pos, self.uv, self.nrm, self.bone, self.quads, self.mat, self.smooth = [], [], [], [], [], [], []

    def vert(self, p, uv, bone, n=None):
        self.pos.append(np.asarray(p, float)); self.uv.append(uv); self.bone.append(bone); self.nrm.append(n)
        return len(self.pos) - 1

    def quad(self, a, b, c, d, mat):
        self.quads.append((a, b, c, d)); self.mat.append(mat)

    def loft(self, rings, rect, mat, flip=False, cap_end=False, cap_start=False):
        """rings: [(点列(N+1,3) 局所座標, 骨名, v割合)]。u は周方向 0..1"""
        x, y, w, h = rect
        ids = []
        for pts, bone, v in rings:
            n = len(pts) - 1
            ids.append([self.vert(pts[k], (x + w * k / n, y + h * v), bone) for k in range(n + 1)])
        for i in range(len(ids) - 1):
            for k in range(len(ids[i]) - 1):
                q = (ids[i][k], ids[i][k + 1], ids[i + 1][k + 1], ids[i + 1][k])
                self.quad(*(q[::-1] if flip else q), mat)
        for on, row, rev in ((cap_end, ids[-1], False), (cap_start, ids[0], True)):
            if not on:
                continue
            n = len(row) - 1
            for k in range(0, n // 2):
                a, b, c, d = row[k], row[k + 1], row[n - 1 - k], row[n - k]
                q = (a, b, c, d)
                self.quad(*(q if rev == flip else q[::-1]), mat)
        return ids

    def poly(self, pts, uvs, bone, mat):
        """平らな四角形（独立した頂点=角ばった陰影）"""
        ids = [self.vert(p, uv, bone, 'flat') for p, uv in zip(pts, uvs)]
        self.quad(*ids, mat)

    def box(self, c, ax, ay, az, bone, rect, mat, faces='xXyYzZ', bevel=0.0):
        """中心 c、半分の大きさベクトル ax/ay/az。上面(+ax)に rect 全体、側面はその縁を引き延ばす"""
        c, ax, ay, az = (np.asarray(v, float) for v in (c, ax, ay, az))
        x, y, w, h = rect
        rh = np.dot(np.cross(ax, ay), az) > 0
        P = lambda i, j, k: c + ax * i + ay * j + az * k
        # +x 面: 絵の上=+y, 左=-z（右手の甲を外から見た時に親指側が左）
        def put(pts, uvs):
            if not rh:
                pts, uvs = pts[::-1], uvs[::-1]
            self.poly(pts, uvs, bone, mat)
        b = 1 - bevel
        T = [(x, y), (x + w, y), (x + w, y + h), (x, y + h)]
        if 'X' in faces:
            put([P(1, -b, -b), P(1, b, -b), P(1, b, b), P(1, -b, b)], [T[3], T[0], T[1], T[2]])
        if 'x' in faces:
            put([P(-1, -1, 1), P(-1, 1, 1), P(-1, 1, -1), P(-1, -1, -1)], [T[2], T[1], T[0], T[3]])
        e = 1.0
        lo = -1
        if 'Y' in faces:
            put([P(1, b, b), P(1, b, -b), P(lo, 1, -1), P(lo, 1, 1)], [(x + w, y + e), (x, y + e), (x, y), (x + w, y)])
        if 'y' in faces:
            put([P(1, -b, -b), P(1, -b, b), P(lo, -1, 1), P(lo, -1, -1)], [(x, y + h - e), (x + w, y + h - e), (x + w, y + h), (x, y + h)])
        if 'Z' in faces:
            put([P(1, -b, b), P(1, b, b), P(lo, 1, 1), P(lo, -1, 1)], [(x + w - e, y + h), (x + w - e, y), (x + w, y), (x + w, y + h)])
        if 'z' in faces:
            put([P(1, b, -b), P(1, -b, -b), P(lo, -1, -1), P(lo, 1, -1)], [(x + e, y), (x + e, y + h), (x, y + h), (x, y)])

    def finish(self, rest):
        """rest: 骨名→行列（静止姿勢）。法線を計算して骨の局所座標へ戻す"""
        P = np.array([(rest[b] @ [*p, 1])[:3] for p, b in zip(self.pos, self.bone)])
        Q = np.array(self.quads)
        N = np.zeros_like(P)
        n1 = np.cross(P[Q[:, 1]] - P[Q[:, 0]], P[Q[:, 2]] - P[Q[:, 0]])
        n2 = np.cross(P[Q[:, 2]] - P[Q[:, 0]], P[Q[:, 3]] - P[Q[:, 0]])
        fn = n1 + n2
        for k in range(4):
            np.add.at(N, Q[:, k], fn)
        # UVの継ぎ目で割れないよう、同じ位置の頂点（平面指定以外）は法線を共有する
        key = {}
        smooth = [i for i, n in enumerate(self.nrm) if n is None]
        for i in smooth:
            key.setdefault(tuple(np.round(P[i], 4)), []).append(i)
        for ids in key.values():
            if len(ids) > 1:
                N[ids] = N[ids].sum(0)
        ln = np.linalg.norm(N, axis=1, keepdims=True)
        N = N / np.where(ln < 1e-9, 1, ln)
        self.rest_pos, self.rest_nrm = P, N
        self.nrm = np.array([rest[b][:3, :3].T @ n for n, b in zip(N, self.bone)])
        self.pos = np.array(self.pos)
        self.uv = np.array(self.uv, float)
        return self


def turn(p):
    """親指用: 甲側(+X)を親指の爪側(-Z)へ回す"""
    p = np.asarray(p, float)
    return np.stack([p[..., 2], p[..., 1], -p[..., 0]], -1)


def oval(c, hx, hz, n=2.2, sides=10, ax=None, az=None, ph=None):
    """掌側(-X)から始まり +Z 側→甲側(+X)→ -Z 側と回る超楕円の輪。最後の点は最初と同じ"""
    ax = np.array([1., 0, 0]) if ax is None else np.asarray(ax, float)
    az = np.array([0, 0, 1.]) if az is None else np.asarray(az, float)
    out = []
    for k in range(sides + 1):
        t = 2 * np.pi * (k % sides) / sides
        co, si = np.cos(t), np.sin(t)
        x = np.sign(co) * abs(co) ** (2 / n); z = np.sign(si) * abs(si) ** (2 / n)
        if abs(co) < 1e-9: x = 0
        if abs(si) < 1e-9: z = 0
        hx_ = hx if np.isscalar(hx) else (hx[0] if x > 0 else hx[1])   # (掌側, 甲側)
        out.append(np.asarray(c, float) - ax * x * hx_ + az * z * hz)
    return np.array(out)
