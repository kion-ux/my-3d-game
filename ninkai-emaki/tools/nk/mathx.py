"""回転・骨行列・雑音などの下回り。回転の約束は FORMATS §1（R = Rz·Ry·Rx、度）。"""
import math

import numpy as np

HUMANOID = [  # 名前, 親, 支点
    ('root', None, (0, 0, 0)), ('hips', 'root', (0, 12, 0)), ('torso', 'hips', (0, 12, 0)), ('chest', 'torso', (0, 18, 0)),
    ('head', 'chest', (0, 24, 0)),
    ('arm_r', 'chest', (5, 22, 0)), ('forearm_r', 'arm_r', (6, 18, 0)), ('hand_r', 'forearm_r', (6, 15, 0)), ('item_r', 'hand_r', (6, 13.2, 0)),
    ('arm_l', 'chest', (-5, 22, 0)), ('forearm_l', 'arm_l', (-6, 18, 0)), ('hand_l', 'forearm_l', (-6, 15, 0)), ('item_l', 'hand_l', (-6, 13.2, 0)),
    ('leg_r', 'hips', (1.9, 12, 0)), ('shin_r', 'leg_r', (1.9, 6, 0)),
    ('leg_l', 'hips', (-1.9, 12, 0)), ('shin_l', 'leg_l', (-1.9, 6, 0)),
]


def rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]], float)


def ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], float)


def rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], float)


def euler(deg):
    """(x,y,z) 度 → 3x3。X→Y→Z の順に掛かる。"""
    x, y, z = (math.radians(float(v)) for v in deg)
    return rz(z) @ ry(y) @ rx(x)


def to_euler(m, near=None):
    """3x3 → (x,y,z) 度。near を渡すと、それに一番近い表し方を選ぶ（角度の跳びを防ぐ）。"""
    sy = -float(np.clip(m[2, 0], -1, 1))
    y = math.asin(sy)
    if abs(sy) < 0.99999:
        x = math.atan2(m[2, 1], m[2, 2])
        z = math.atan2(m[1, 0], m[0, 0])
    else:  # ジンバル: x と z の片方を決め打ちする
        z = math.radians(near[2]) if near is not None else 0.0
        if sy > 0:
            x = math.atan2(m[0, 1], m[0, 2]) + z
        else:
            x = math.atan2(-m[0, 1], -m[0, 2]) - z
    e = np.degrees([x, y, z])
    if near is None:
        return e
    alt = np.array([e[0] + 180, 180 - e[1], e[2] + 180])
    best = None
    for c in (e, alt):
        c = np.array([v + 360 * round((n - v) / 360) for v, n in zip(c, near)])
        d = np.abs(c - near).sum()
        if best is None or d < best[0] - 1e-6:
            best = (d, c)
    return best[1]


def mat4(r=None, t=(0, 0, 0)):
    m = np.eye(4)
    if r is not None:
        m[:3, :3] = r
    m[:3, 3] = t
    return m


def norm(v):
    v = np.asarray(v, float)
    n = np.linalg.norm(v, axis=-1, keepdims=True)
    return v / np.where(n < 1e-9, 1, n)


def look_frame(down, right_hint):
    """-Y を down に向け、X をできるだけ right_hint に合わせた回転。手足の向き決めに使う。"""
    y = -norm(down)
    x = np.asarray(right_hint, float)
    x = norm(x - y * np.dot(x, y))
    return np.stack([x, y, np.cross(x, y)], axis=1)


def skeleton(bones, pose=None):
    """bones=[(名,親,支点,束縛角)], pose={名:{'rot','pos','scl'}} → {名: 4x4}。頂点(束縛姿勢のモデル座標)に直接掛けられる行列。"""
    pose = pose or {}
    world, piv, out = {}, {}, {}
    for name, parent, pivot, rot in bones:
        p = pose.get(name) or {}
        a = np.asarray(rot, float) + np.asarray(p.get('rot', (0, 0, 0)), float)
        pv = np.asarray(pivot, float)
        off = pv - (piv[parent] if parent else 0) + np.asarray(p.get('pos', (0, 0, 0)), float)
        m = mat4(euler(a), off)
        s = p.get('scl')
        if s is not None:
            m[:3, :3] = m[:3, :3] * np.asarray(s, float)
        world[name] = (world[parent] @ m) if parent else m
        piv[name] = pv
        b = world[name].copy()
        b[:3, 3] = b[:3, 3] - b[:3, :3] @ pv
        out[name] = b
    return out


def _hash(ix, iy, iz, seed):
    h = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 1440662683 + int(seed) * 974711) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 16)) * 2246822519) & 0xFFFFFFFF
    return (h ^ (h >> 15)) / 4294967295.0


def noise(p, freq=1.0, seed=0):
    """3次元の値ノイズ 0..1。p=(...,3)。freq は数値か軸ごとの3つ組。"""
    p = np.asarray(p, float) * np.asarray(freq, float)
    i = np.floor(p).astype(np.int64)
    f = p - i
    f = f * f * (3 - 2 * f)
    r = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (f[..., 0] if dx else 1 - f[..., 0]) * (f[..., 1] if dy else 1 - f[..., 1]) * (f[..., 2] if dz else 1 - f[..., 2])
                r = r + w * _hash(i[..., 0] + dx, i[..., 1] + dy, i[..., 2] + dz, seed)
    return r


def fbm(p, freq=1.0, seed=0, oct=3):
    p, a, s, t = np.asarray(p, float), 1.0, 0.0, 0.0
    fr = np.asarray(freq, float)
    for k in range(oct):
        s = s + a * noise(p, fr, seed + k * 17)
        t += a
        a *= 0.5
        fr = fr * 2.03
    return s / t


def smoothstep(a, b, x):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def bezier(pts, n):
    """制御点列（何点でも）を通る滑らかな曲線（Catmull-Rom）を n+1 点で返す。"""
    p = np.asarray(pts, float)
    if len(p) == 2:
        return p[0] + (p[1] - p[0]) * np.linspace(0, 1, n + 1)[:, None]
    q = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
    out = []
    for t in np.linspace(0, len(p) - 1, n + 1):
        i = min(int(t), len(p) - 2)
        a = t - i
        p0, p1, p2, p3 = q[i], q[i + 1], q[i + 2], q[i + 3]
        out.append(0.5 * (2 * p1 + (p2 - p0) * a + (2 * p0 - 5 * p1 + 4 * p2 - p3) * a * a + (3 * p1 - p0 - 3 * p2 + p3) * a ** 3))
    return np.array(out)
