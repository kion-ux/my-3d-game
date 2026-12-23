"""人体の骨格の寸法。engine の HumanRig.java と同じ数値（tools/check が突き合わせる）。右手側が −X、正面が +Z。"""
from collections import OrderedDict

import numpy as np

from .model import euler

WRIST_Y, ELBOW_Y, KNEE_Y, SPINE_Y = 14.7, 18.0, 6.0, 17.5
FINGERS = ('index', 'middle', 'ring', 'pinky')
FINGER_LEN = ((1.30, 0.92, 0.74), (1.42, 1.00, 0.78), (1.32, 0.96, 0.74), (1.02, 0.74, 0.66))
KNUCKLE_Y = (12.28, 12.16, 12.30, 12.55)
FINGER_Z = (1.29, 0.43, -0.43, -1.29)
FINGER_O = (-0.02, 0.05, 0.02, -0.08)      # 甲側(+)へのずれ
THUMB_LEN = (1.40, 1.02, 0.86)
THUMB_BASE = (-0.30, 14.15, 1.00)          # 甲側, 高さ, 前
THUMB_REST = (-42.0, 24.0, 15.0)           # X:指先の開き Y:軸まわりの捻り Z:掌側への傾き（右手の符号）


def bones(fingers=True):
    """名前 → (親, 置き場所, 静止の傾き[度])"""
    b = OrderedDict()
    b['root'] = (None, (0, 0, 0), (0, 0, 0))
    b['hips'] = ('root', (0, 12, 0), (0, 0, 0))
    b['chest'] = ('hips', (0, SPINE_Y, 0), (0, 0, 0))
    b['head'] = ('chest', (0, 24, 0), (0, 0, 0))
    for s, k in (('r', -1), ('l', 1)):
        b[f'leg_{s}'] = ('hips', (1.9 * k, 12, 0), (0, 0, 0))
        b[f'shin_{s}'] = (f'leg_{s}', (1.9 * k, KNEE_Y, 0), (0, 0, 0))
        b[f'arm_{s}'] = ('chest', (5 * k, 22, 0), (0, 0, 0))
        b[f'forearm_{s}'] = (f'arm_{s}', (6 * k, ELBOW_Y, 0), (0, 0, 0))
        b[f'hand_{s}'] = (f'forearm_{s}', (6 * k, WRIST_Y, 0), (0, 0, 0))
        b[f'item_{s}'] = (f'hand_{s}', (6 * k, 11.9, 0.4), (0, 0, 0))
        if not fingers:
            continue
        o, y, z = THUMB_BASE
        x = (6 + o) * k
        r = (THUMB_REST[0], THUMB_REST[1] * -k, THUMB_REST[2] * -k)
        b[f'thumb1_{s}'] = (f'hand_{s}', (x, y, z), r)
        b[f'thumb2_{s}'] = (f'thumb1_{s}', (x, y - THUMB_LEN[0], z), (0, 0, 0))
        b[f'thumb3_{s}'] = (f'thumb2_{s}', (x, y - THUMB_LEN[0] - THUMB_LEN[1], z), (0, 0, 0))
        for f, n in enumerate(FINGERS):
            x, y, z = (6 + FINGER_O[f]) * k, KNUCKLE_Y[f], FINGER_Z[f]
            b[f'{n}1_{s}'] = (f'hand_{s}', (x, y, z), (0, 0, 0))
            b[f'{n}2_{s}'] = (f'{n}1_{s}', (x, y - FINGER_LEN[f][0], z), (0, 0, 0))
            b[f'{n}3_{s}'] = (f'{n}2_{s}', (x, y - FINGER_LEN[f][0] - FINGER_LEN[f][1], z), (0, 0, 0))
    return b


def rig(fingers=False):
    from .anim import Rig
    return Rig(OrderedDict((n, (p, v, euler(r))) for n, (p, v, r) in bones(fingers).items()))
