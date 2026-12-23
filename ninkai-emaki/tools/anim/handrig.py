"""手の骨組み（寸法・関節・行列パレット）。Java の HandRig と同じ計算をする。片方を直したら必ず両方直す。

右手の局所座標: 原点=手首 / -Y=指先 / -Z=親指側 / -X=掌の向き（+X=手の甲）。左手は X を反転した鏡像。
単位は px。手の全長（手首→中指の先）はおよそ 5px。
"""
import numpy as np

FINGERS = ['thumb', 'index', 'middle', 'ring', 'pinky']

# 付け根の位置 (x=甲側, y, z) と 3つの節の長さ、太さ(付け根→先)
MCP = {
    'index': (0.05, -2.40, -0.93), 'middle': (0.10, -2.52, -0.30),
    'ring': (0.07, -2.40, 0.32), 'pinky': (0.00, -2.14, 0.90),
}
LEN = {
    'thumb': (1.18, 0.98, 0.74),
    'index': (1.05, 0.68, 0.54), 'middle': (1.16, 0.76, 0.57),
    'ring': (1.07, 0.70, 0.54), 'pinky': (0.84, 0.52, 0.48),
}
RAD = {
    'thumb': (0.46, 0.36, 0.33, 0.29),
    'index': (0.345, 0.325, 0.29, 0.255), 'middle': (0.355, 0.335, 0.30, 0.26),
    'ring': (0.34, 0.32, 0.285, 0.25), 'pinky': (0.30, 0.275, 0.25, 0.215),
}
THUMB_CMC = (-0.22, -0.55, -0.62)
THUMB_SPLAY = 42.0   # 曲げ0のとき掌の面内で外へ開く角度
THUMB_ROLL = -38.0   # 爪を甲側へ向ける捻り
LEVELS = (0.0, 0.25, 0.5, 0.75, 1.0)


def rx(d):
    a = np.radians(d); c, s = np.cos(a), np.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(d):
    a = np.radians(d); c, s = np.cos(a), np.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rz(d):
    a = np.radians(d); c, s = np.cos(a), np.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def euler(rot):
    """FORMATS の R = Rz·Ry·Rx"""
    return rz(rot[2]) @ ry(rot[1]) @ rx(rot[0])


def to_euler(m):
    y = np.arcsin(np.clip(-m[2, 0], -1, 1))
    if abs(m[2, 0]) < 0.99999:
        x, z = np.arctan2(m[2, 1], m[2, 2]), np.arctan2(m[1, 0], m[0, 0])
    else:
        x, z = np.arctan2(-m[1, 2], m[1, 1]), 0.0
    return np.degrees([x, y, z])


def mat(r, t=(0, 0, 0)):
    m = np.eye(4); m[:3, :3] = r; m[:3, 3] = t
    return m


def finger_joint(name, j, a, t):
    """関節 j(0..2) を割合 t だけ曲げた局所行列（親=前の節）。a=[付け根,第2,第3,開き]"""
    if name == 'thumb':
        if j == 0:
            # 付け根: 掌の面内の曲げ → 掌の前への回り込み → 初期の開き → 捻り。t は掌とのなじみ
            full = rx(-a[0]) @ ry(a[3]) @ rx(THUMB_SPLAY) @ ry(THUMB_ROLL)
            return mat(full, THUMB_CMC)
        return mat(rx(-a[j] * t), (0, -LEN['thumb'][j - 1], 0))
    if j == 0:
        return mat(rx(a[3]) @ rz(-a[0] * t), MCP[name])
    return mat(rz(-a[j] * t), (0, -LEN[name][j - 1], 0))


def palette(shape):
    """{'hand':4x4, 'index0@0.5':…} 右手の局所座標での行列。shape は {指名:[4値]}"""
    out = {'hand': np.eye(4)}
    for f in FINGERS:
        a = shape[f]
        if f == 'thumb':  # 親指の[1]は先の曲げ。付け根の関節(MCP)は先の半分＋[2]
            a = [a[0], a[1] * 0.45 + a[2], a[1], a[3]]
        parent = np.eye(4)
        for j in range(3):
            for t in LEVELS:
                out[f'{f}{j}@{t:g}'] = parent @ finger_joint(f, j, a, t)
            parent = out[f'{f}{j}@1']
    return out


def capsules(shape):
    """当たり判定用のカプセル [(名前, 点A, 点B, 半径)]"""
    p = palette(shape)
    out = []
    for f in FINGERS:
        for j in range(3):
            m = p[f'{f}{j}@1']
            L = LEN[f][j]
            r0, r1 = RAD[f][j], RAD[f][j + 1]
            end = L - (RAD[f][3] * 0.9 if j == 2 else 0)
            out.append((f'{f}{j}', m[:3, 3], (m @ [0, -end, 0, 1])[:3], (r0 + r1) / 2 * 0.95))
    # 掌は4本の中手骨で近似
    for f, w in (('index', 0.45), ('middle', 0.47), ('ring', 0.46), ('pinky', 0.40)):
        x, y, z = MCP[f]
        out.append((f'palm_{f}', np.array([-0.02, -0.35, z * 0.62]), np.array([x - 0.05, y + 0.15, z]), w))
    return out
