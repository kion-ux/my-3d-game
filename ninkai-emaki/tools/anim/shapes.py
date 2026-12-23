#!/usr/bin/env python3
"""指の形(hands.json)と十三の印(signs.json)。印はすべて自作で、影絵の動物を手がかりにしている。

印は「指の向き f」と「掌の向き p」で書き、オイラー角へ変換して書き出す。座標は印アンカー
（両手の合わさる点が原点。+X=本人の右、+Y=上、-Z=前）。
"""
import json
import sys
from pathlib import Path
import numpy as np
import handrig as R
from settle import settle

OUT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/ninkai/nk_anims'


def H(thumb, index, middle, ring, pinky):
    return dict(zip(R.FINGERS, (list(map(float, v)) for v in (thumb, index, middle, ring, pinky))))


SHAPES = {
    'open': H([14, 6, 0, 8], [3, 4, 3, 4], [0, 4, 3, 0], [3, 5, 3, -4], [6, 6, 4, -9]),
    'relaxed': H([12, 18, 0, 22], [16, 22, 12, 3], [22, 26, 14, 0], [28, 28, 15, -2], [32, 30, 16, -6]),
    'fist': H([58, 52, 8, 62], [84, 98, 62, 0], [87, 100, 64, 0], [88, 100, 64, 0], [88, 98, 62, 0]),
    'point': H([58, 50, 8, 60], [4, 4, 2, 0], [86, 100, 64, 0], [88, 100, 64, 0], [88, 98, 62, 0]),
    'two': H([66, 46, 4, 58], [2, 3, 2, -1], [2, 3, 2, 2], [86, 100, 62, 0], [87, 98, 60, 0]),
    'claw': H([8, 42, 10, 38], [2, 52, 40, 10], [2, 54, 42, 2], [4, 54, 42, -7], [6, 50, 38, -16]),
    'chop': H([38, 14, 4, 16], [2, 3, 2, -1], [0, 3, 2, 0], [2, 3, 2, 1], [5, 4, 3, 2]),
    'grip_rod': H([46, 46, 8, 66], [62, 78, 40, 0], [66, 80, 42, 0], [70, 82, 42, 0], [74, 80, 42, 0]),
    'grip_scroll': H([24, 34, 6, 62], [40, 54, 32, 2], [42, 56, 34, 0], [45, 56, 34, -2], [48, 54, 34, -4]),
    'pinch': H([30, 30, 6, 56], [46, 44, 20, 2], [52, 50, 26, 0], [40, 40, 22, -3], [30, 34, 20, -8]),
    'cup': H([16, 22, 4, 34], [22, 24, 14, 3], [24, 26, 14, 0], [26, 26, 15, -3], [28, 26, 16, -8]),
    'spread': H([-14, 0, 0, 6], [0, 2, 2, 14], [-3, 2, 2, 3], [0, 2, 2, -9], [3, 3, 3, -22]),
}

SIGNS = {}


def rot(f, p, left):
    """指の向き f と掌の向き p（直交化する）→ オイラー角"""
    f = np.array(f, float); f /= np.linalg.norm(f)
    p = np.array(p, float); p -= f * np.dot(p, f); p /= np.linalg.norm(p)
    x = p if left else -p
    y = -f
    return R.to_euler(np.column_stack([x, y, np.cross(x, y)]))


def hand(f, p, at, on=None, shape=None, left=False):
    """at: 手のどこか(on=局所座標。既定は手首)を置く点。戻り値は手首の位置"""
    r = rot(f, p, left)
    pos = np.array(at, float)
    if on is not None:
        o = np.array(on, float)
        if left:
            o = o * [-1, 1, 1]
        pos = pos - R.euler(r) @ o
    return {'pos': [round(float(v), 3) for v in pos], 'rot': [round(float(v), 2) for v in r]}


def sign(name, r, l, rs, ls=None, contacts=()):
    """r/l = hand() の引数辞書（l=None なら左右対称）。最後に当たりを整える"""
    sym = l is None
    a, b = hand(**r), hand(**(mirror(r) if sym else l), left=True)
    a, b, sa, sb = settle(a, b, rs, ls or rs, contacts, sym)
    SHAPES[f'sign_{name}_r'], SHAPES[f'sign_{name}_l'] = sa, sb
    a['hand'], b['hand'] = f'sign_{name}_r', f'sign_{name}_l'
    SIGNS[name] = {'r': a, 'l': b}


def mirror(d):
    m = lambda v: [-v[0], v[1], v[2]]
    return {**d, 'f': m(d['f']), 'p': m(d['p']), 'at': m(d['at'])}


# 合: 合掌。指をぴたりと揃える
flat = H([32, 6, 0, -8], [9, 1, 0, -1], [10, 1, 0, 0], [10, 1, 0, 1], [11, 1, 0, 3])
g = dict(f=(0, 1, -.12), p=(-1, 0, 0), at=(.02, -.1, 0), on=(-.50, -1.6, 0))
sign('gassho', g, None, flat, contacts=[('index2', 'index2'), ('middle2', 'middle2'), ('ring2', 'ring2'), ('pinky2', 'pinky2'), ('palm_middle', 'palm_middle'), ('thumb2', 'thumb2')])

# 子: 指先を重ねた三角の鼻先。人差し指を高く折って丸い耳にする
ne = H([44, 30, 0, 34], [-6, 104, 52, 8], [44, 16, 8, 0], [44, 18, 8, 0], [42, 20, 10, 2])
g = dict(f=(.10, .90, -.42), p=(-1, -.05, .12), at=(1.75, -1.9, .5))
sign('ne', g, None, ne, contacts=[('middle2', 'middle2'), ('ring2', 'ring2'), ('pinky2', 'pinky2'), ('thumb2', 'thumb2')])

# 丑: 掌をこちらへ向けた拳を並べ、外側の人差し指を角に、親指は横に渡して鼻輪
ushi = H([66, 40, 4, 60], [4, 24, 22, 14], [84, 96, 60, 0], [86, 96, 60, 0], [87, 94, 58, 0])
g = dict(f=(.12, 1, -.12), p=(-.10, .05, 1), at=(1.36, -1.8, 0))
sign('ushi', g, None, ushi, contacts=[('palm_pinky', 'palm_pinky'), ('pinky0', 'pinky0')])

# 寅: 右手と左手の爪を噛み合わせる
tora = H([-2, 34, 4, 26], [32, 78, 44, 7], [34, 80, 44, 2], [36, 80, 44, -2], [36, 76, 42, -7])
r = dict(f=(-1, .16, -.05), p=(0, -.30, 1), at=(3.0, -.75, -.80))
l = dict(f=(1, .10, -.05), p=(0, .30, -1), at=(-3.0, -.45, .80))
sign('tora', r, l, tora, contacts=[('index2', 'index1'), ('middle2', 'middle1'), ('ring2', 'ring1')])

# 卯: 揃えた二本の指が長い耳。右の耳だけ先が折れる
u_l = H([58, 44, 4, 62], [1, 3, 2, -1], [1, 3, 2, 2], [86, 98, 60, 0], [87, 96, 58, 0])
u_r = H([58, 44, 4, 62], [2, 66, 20, -1], [2, 64, 20, 2], [86, 98, 60, 0], [87, 96, 58, 0])
r = dict(f=(.20, 1, -.10), p=(-.12, .08, -1), at=(1.12, -2.1, 0))
sign('u', r, mirror(r), u_r, u_l, contacts=[('palm_index', 'palm_index'), ('index0', 'index0'), ('thumb1', 'thumb1')])

# 辰: 手首を合わせて大きく開いた顎。指先は牙
tatsu = H([-4, 30, 0, 38], [-4, 44, 42, 8], [-6, 46, 44, 2], [-4, 46, 44, -5], [0, 44, 42, -13])
r = dict(f=(.12, .98, -.22), p=(-1, .15, .05), at=(1.05, -1.75, 0))
l = dict(f=(-.96, .30, -.22), p=(.35, .95, .05), at=(-.35, -2.15, 0))
sign('tatsu', r, l, tatsu, contacts=[('thumb0', 'thumb0'), ('palm_middle', 'palm_middle')])

# 巳: 左手に巻かれた手首から立ち上がる鎌首
mi_r = H([22, 24, 0, 58], [66, 10, 6, -1], [66, 10, 6, 0], [66, 10, 6, 1], [66, 12, 8, 2])
mi_l = H([30, 40, 4, 62], [52, 66, 36, 2], [54, 68, 36, 0], [56, 68, 36, -1], [58, 66, 36, -3])
r = dict(f=(-.04, 1, -.06), p=(-1, -.04, .30), at=(.85, -1.1, -.1))
l = dict(f=(.78, .22, -.58), p=(.60, -.05, .80), at=(-1.55, -1.75, .85))
sign('mi', r, l, mi_r, mi_l, contacts=[('palm_middle', 'palm_middle')])

# 午: 指を交互に重ねたたてがみ
uma = H([46, 10, 0, 6], [4, 6, 4, 9], [2, 6, 4, 3], [4, 6, 4, -4], [7, 8, 5, -11])
r = dict(f=(-.66, .74, -.10), p=(0, -.12, -1), at=(1.95, -2.0, .42))
l = dict(f=(.66, .74, -.10), p=(0, -.12, -1), at=(-1.95, -2.0, -.42))
sign('uma', r, l, uma, contacts=[('palm_index', 'palm_index')])

# 未: 親指と人差し指の輪を左右に並べた巻き角
hitsuji = H([14, 40, 6, 48], [40, 66, 42, 12], [82, 96, 60, 0], [84, 98, 60, 0], [86, 96, 58, 0])
g = dict(f=(.10, .96, -.26), p=(-1, .08, .16), at=(1.95, -1.8, .3))
sign('hitsuji', g, None, hitsuji, contacts=[('middle1', 'middle1'), ('ring1', 'ring1'), ('thumb2', '=index2')])

# 申: 右の拳を左の掌が包む
saru_l = H([20, 24, 0, 40], [36, 44, 24, 2], [38, 46, 24, 0], [40, 46, 24, -1], [42, 44, 24, -3])
r = dict(f=(-1, .05, -.20), p=(0, -.60, .80), at=(2.15, -.6, .1))
l = dict(f=(.44, .88, -.18), p=(.88, -.44, .05), at=(-2.05, -1.9, .1))
sign('saru', r, l, SHAPES['fist'], saru_l, contacts=[('middle0', 'palm_middle'), ('ring0', 'palm_ring')])

# 酉: 手首を交差し、掌を翼のように広げる。鉤にした親指が頭
tori = H([4, 40, 6, 34], [6, 8, 6, 12], [4, 8, 6, 3], [6, 10, 7, -7], [10, 12, 8, -18])
r = dict(f=(-.78, .62, -.10), p=(.08, .1, 1), at=(-.15, -1.5, -.46))
l = dict(f=(.78, .62, -.10), p=(-.08, .1, 1), at=(.15, -1.5, .46))
sign('tori', r, l, tori, contacts=[('palm_middle', 'palm_middle')])

# 戌: 影絵の犬。掌を合わせて斜め前へ、親指が耳、小指が下顎
inu = H([-26, -4, 0, 0], [9, 6, 3, -2], [10, 6, 3, 0], [10, 8, 4, 1], [34, 20, 8, -16])
f = np.array((-.62, .42, -.66))
side = np.cross(f, (0, 1, 0)); side /= np.linalg.norm(side)
r = dict(f=f, p=-side, at=(.1, -.1, 0), on=(-.50, -1.7, 0))
l = dict(f=f, p=side, at=(.1, -.1, 0), on=(-.50, -1.7, 0))
sign('inu', r, l, inu, contacts=[('index2', 'index2'), ('middle2', 'middle2'), ('ring2', 'ring2'), ('palm_middle', 'palm_middle')])

# 亥: 拳の節を突き合わせ、立てた親指が牙
i_ = H([-20, -8, -4, 8], [82, 96, 60, 0], [84, 98, 62, 0], [85, 98, 62, 0], [86, 96, 60, 0])
g = dict(f=(-1, .02, -.14), p=(0, -.45, .9), at=(2.95, -.7, 0))
sign('i', g, None, i_, contacts=[('index0', 'index0'), ('middle0', 'middle0'), ('ring0', 'ring0')])


def dist_segments(p1, q1, p2, q2):
    """線分どうしの最短距離"""
    d1, d2, r = q1 - p1, q2 - p2, p1 - p2
    a, e, f = d1 @ d1, d2 @ d2, d2 @ r
    c, b = d1 @ r, d1 @ d2
    den = a * e - b * b
    s = np.clip((b * f - c * e) / den, 0, 1) if den > 1e-9 else 0.
    t = (b * s + f) / e
    if t < 0: t, s = 0., np.clip(-c / a, 0, 1)
    elif t > 1: t, s = 1., np.clip((b - c) / a, 0, 1)
    return np.linalg.norm(p1 + d1 * s - p2 - d2 * t)


def world_caps(sign, side, shapes=None):
    h = sign[side]
    S = np.diag([-1., 1, 1]) if side == 'l' else np.eye(3)
    M = R.euler(h['rot']) @ S
    return [(n, M @ a + h['pos'], M @ b + h['pos'], r) for n, a, b, r in R.capsules((shapes or SHAPES)[h['hand']])]


def report(names):
    """めり込みと接触を数字で確かめる"""
    for n in names:
        s = SIGNS[n]
        A, B = world_caps(s, 'r'), world_caps(s, 'l')
        bad, near = [], 9
        for a in A:
            for b in B:
                d = dist_segments(a[1], a[2], b[1], b[2]) - a[3] - b[3]
                near = min(near, d)
                if d < -.10:
                    bad.append((round(d, 2), a[0], b[0]))
        bad.sort()
        print(f'{n:8s} 最短 {near:+.2f}  めり込み {len(bad)}: {bad[:5]}')


def write():
    OUT.mkdir(parents=True, exist_ok=True)
    num = lambda v: int(v) if float(v).is_integer() else round(float(v), 2)
    hs = ',\n'.join(f'"{k}":{{' + ','.join(f'"{f}":{json.dumps([num(x) for x in v[f]], separators=(",", ":"))}' for f in R.FINGERS) + '}' for k, v in SHAPES.items())
    (OUT / 'hands.json').write_text('{\n' + hs + '\n}\n')
    sg = ',\n'.join(f'"{k}":{json.dumps(v, separators=(",", ":"))}' for k, v in SIGNS.items())
    (OUT / 'signs.json').write_text('{\n' + sg + '\n}\n')


if __name__ == '__main__':
    write()
    report(sys.argv[1:] or SIGNS)
