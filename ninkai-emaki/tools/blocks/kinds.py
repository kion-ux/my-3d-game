"""ブロックの種類（性質の既定値・光・塞ぐ形・隣とのつながり）。Java の dev.kiso.ninkai.block と同じ規則を、下見描画のために写したもの。

正本は src/main/resources/ninkai_blocks/*.json（tools/blocks/build.py が書き、Java の BlockCatalog が読む）。
"""
import json
import os

import numpy as np

NSWE = ('north', 'south', 'west', 'east')
OPP = dict(north='south', south='north', west='east', east='west', up='down', down='up')
CW = dict(north='east', east='south', south='west', west='north')
CCW = {b: a for a, b in CW.items()}
STEP = dict(north=(0, 0, -1), south=(0, 0, 1), west=(-1, 0, 0), east=(1, 0, 0), up=(0, 1, 0), down=(0, -1, 0))
D6 = ('down', 'up', 'north', 'south', 'west', 'east')
LINK = {k: 'false' for k in NSWE}
WET = {'waterlogged': 'false'}

KINDS = {  # 種類: 性質の既定値
    'cube': {}, 'pillar': {'axis': 'y'}, 'axis': {'axis': 'z'},
    'stairs': {'facing': 'north', 'half': 'bottom', 'shape': 'straight', **WET},
    'slab': {'type': 'bottom', **WET},
    'wall': {'up': 'true', **{k: 'none' for k in NSWE}, **WET},
    'roof': {'facing': 'north', 'half': 'bottom', 'shape': 'straight', **WET},
    'roof_low': {'facing': 'north', 'half': 'bottom', 'shape': 'straight', **WET},
    'mune': {'axis': 'x', 'pair': 'none', **WET}, 'oni': {'facing': 'east', 'pair': 'none', **WET},
}


def asc(props):
    """斜面が上っていく向き（1〜2方向）と、谷(inner)かどうか"""
    f, s = props['facing'], props.get('shape', 'straight')
    if s == 'straight':
        return (f,), False
    return (f, CCW[f] if s.endswith('left') else CW[f]), s.startswith('inner')


def slope_profile(props, d):
    """面 d の断面。None=何もない 'full'=いっぱい 向き=その向きへ上る三角"""
    a, inner = asc(props)
    if d in ('up', 'down'):
        return None if d == 'up' else 'full'
    r = []
    for g in a:
        r.append('full' if d == g else None if d == OPP[g] else g)
    if len(r) == 1:
        return r[0]
    if inner:
        return 'full' if 'full' in r else next((x for x in r if x), None)
    return None if None in r else next((x for x in r if x != 'full'), 'full')


def _half(d, g):
    """面 d の 16x16 の範囲のうち、向き g の側の上半分 + 下半分（階段の横顔）"""
    m = np.zeros((16, 16), bool)
    m[8:, :] = True                     # 行は座標の小さい順。後で上下を直す
    m = m[::-1]
    q = np.zeros((16, 16), bool)
    lo = g in ('north', 'west')
    q[:, :8] = lo
    q[:, 8:] = not lo
    return m | q


class Info:
    def __init__(self, rid, spec):
        self.id, self.spec, self.kind = rid, spec, spec['kind']
        self.defaults = dict(KINDS[self.kind])
        self.defaults.update(spec.get('default', {}))
        self.no_occlude = bool(spec.get('open'))
        self.slope = self.kind.startswith('roof')
        self.shade = self.slope or self.kind in ('mune', 'oni')

    def light(self, p):
        l = self.spec.get('light', 0)
        if isinstance(l, dict):
            return l['level'] if all(p.get(a) == b for a, b in l['when'].items()) else 0
        return l

    def occlude(self, p, d):
        """塞ぐ範囲 16x16。None=モデルの面から決める"""
        if self.kind == 'roof':
            k = slope_profile(p, D6[d])
            if k is None:
                return np.zeros((16, 16), bool)
            return np.ones((16, 16), bool) if k == 'full' else _half(D6[d], k)
        if self.kind == 'roof_low':
            k = slope_profile(p, D6[d])
            m = np.zeros((16, 16), bool)
            if d == 0 or k == 'full' and p['half'] == 'top':
                m[:] = True
            elif k:
                m[:8] = p['half'] == 'top' or k == 'full'
            return m
        return None

    def skip(self, p, d):
        """同じ値の面どうしが向き合うと描かない"""
        if self.kind == 'mune':
            return ('mune', self.spec.get('body', 'kawara'), p['axis'], p['pair']) if d > 1 and (d > 3) == (p['axis'] == 'x') else None
        if self.kind == 'oni':
            return ('mune', self.spec.get('body', 'kawara'), 'x' if p['facing'] in ('east', 'west') else 'z', p['pair']) if D6[d] == OPP[p['facing']] else None
        if self.slope and d > 1:
            k = slope_profile(p, D6[d])
            return None if k in (None, 'full') else (self.kind, self.spec.get('body', 'kawara'), p['half'] if self.kind == 'roof_low' else '', k)
        return None


def load_specs(root):
    o = {}
    d = os.path.join(root, 'ninkai_blocks')
    if os.path.isdir(d):
        for f in sorted(os.listdir(d)):
            if f != 'index.json':
                with open(os.path.join(d, f), encoding='utf-8') as h:
                    for k, v in json.load(h)['blocks'].items():
                        o['ninkai:' + k] = Info('ninkai:' + k, v)
    return o
