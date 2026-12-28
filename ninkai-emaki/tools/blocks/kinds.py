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

_ST = {'facing': 'north', 'half': 'bottom', 'shape': 'straight', **WET}
_DOOR = {'facing': 'north', 'half': 'lower', 'hinge': 'left', 'open': 'false', 'powered': 'false'}
KINDS = {  # 種類: 性質の既定値
    'cube': {}, 'pillar': {'axis': 'y'}, 'axis': {'axis': 'z'}, 'axis_slab': {'type': 'bottom', 'axis': 'z', **WET},
    'stairs': _ST, 'slab': {'type': 'bottom', **WET}, 'roof': _ST, 'roof_low': _ST, 'batter': _ST, 'maru': _ST,
    'wall': {'up': 'true', **{k: 'none' for k in NSWE}, **WET}, 'fence': {**LINK, **WET},
    'mune': {'axis': 'x', 'pair': 'none', **WET}, 'oni': {'facing': 'east', 'pair': 'none', **WET},
    'post': {'axis': 'y', **WET}, 'shaped': WET, 'facing': {'facing': 'north', **WET}, 'corner': {'facing': 'north', **WET}, 'noren': {'facing': 'north', **WET},
    'frame': {k: 'false' for k in D6}, 'cap': {'up': 'false'}, 'window': {'facing': 'north', 'lit': 'false', **WET},
    'slide': _DOOR, 'slide_lit': {**_DOOR, 'lit': 'false'}, 'tatami': {'facing': 'north', 'part': 'single', **WET},
    'lamp': {'facing': 'north', 'lit': 'true', **WET}, 'hang_lamp': {'face': 'ceiling', 'facing': 'north', 'lit': 'true', **WET},
    'tall_lamp': {'facing': 'north', 'lit': 'true', 'part': '0', **WET}, 'tall': {'facing': 'north', 'part': '0', **WET},
    'span': {'facing': 'north', 'left': '0', 'right': '0', 'post': 'false', **WET}, 'offering': {'facing': 'north', 'left': '0', 'right': '0', 'post': 'false', **WET},
    'torii_post': {'base': 'true', **LINK, **WET}, 'strike': {'facing': 'north', 'part': '0', 'powered': 'false', **WET},
    'wheel': {'facing': 'north', **WET},
    'crest': {'facing': 'north', 'u': '3', 'v': '3'},
    'blind': {'facing': 'north', 'open': 'false', 'up': 'false', 'down': 'false', **WET},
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
        self.slope = self.kind.startswith('roof') or self.kind in ('batter', 'maru')
        self.shade = self.slope or self.kind in ('mune', 'oni')

    def light(self, p):
        l = self.spec.get('light', 0)
        if isinstance(l, dict):
            return l['level'] if all(p.get(a) == b for a, b in l['when'].items()) else 0
        return l

    def occlude(self, p, d):
        """塞ぐ範囲 16x16。None=モデルの面から決める"""
        if (self.kind in ('cube', 'pillar', 'axis', 'frame', 'cap', 'tatami', 'crest') or self.kind in ('corner', 'facing') and 'boxes' not in self.spec) and not self.no_occlude:
            return np.ones((16, 16), bool)
        if self.kind == 'roof':
            k = slope_profile(p, D6[d])
            if k is None:
                return np.zeros((16, 16), bool)
            return np.ones((16, 16), bool) if k == 'full' else _half(D6[d], k)
        if self.kind == 'maru':
            m = np.ones((16, 16), bool)
            if d > 0 and slope_profile(p, D6[d]) != 'full':
                m[9 if d > 1 else 0:] = False
            return m
        if self.kind == 'batter':
            m, D = np.zeros((16, 16), bool), D6[d]
            a, inner = asc(p)
            if d == 0:
                m[:] = p['half'] == 'bottom'
            elif d > 1:
                m[:] = slope_profile(p, D) == 'full'
            return m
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
        if self.kind == 'window':
            return ('window', self.id, p['facing']) if d > 1 and (d > 3) != (p['facing'] in ('east', 'west')) or d < 2 else None
        if self.slope and d > 1:
            k = slope_profile(p, D6[d])
            return None if k in (None, 'full') else (self.kind, self.spec.get('body', 'kawara'), p['half'] if self.kind != 'roof' else '', k)
        return None


# ---- 隣とのつながり（実機で手で置いた時の規則）--------------------------------------------------
STAIRISH = ('stairs', 'roof', 'roof_low', 'batter', 'maru')
SEE = ('glass', 'leaves', 'fence', 'pane', 'lantern', 'torch', 'carpet', 'flower', 'grass', 'fern', 'slab', 'stairs', 'wall', 'door', 'chain', 'bars', 'button', 'sign', 'candle', 'path', 'pot')


def settle(blocks, pk):
    """書かれていない性質だけを、隣を見て埋める"""
    st = {p: pk.state(t) for p, t in blocks.items() if t and t not in ('air', 'minecraft:air')}
    given = lambda s, k: f'{k}=' in s
    kind = lambda s: s.info.kind if s.info else 'stairs' if s.id.endswith('_stairs') else 'wall' if s.id.endswith('_wall') else 'fence' if s.id.endswith('_fence') \
        else 'pane' if s.id.endswith(('_pane', 'iron_bars')) else 'gate' if s.id.endswith('_fence_gate') else 'other'
    at = lambda p, d: st.get((p[0] + STEP[d][0], p[1] + STEP[d][1], p[2] + STEP[d][2]))
    out = {}

    def full(o, d):
        """隣のブロックの、こちら側の面が詰まっているか"""
        if o is None:
            return False
        k = kind(o)
        if k in ('cube', 'pillar', 'axis', 'frame', 'cap', 'tatami', 'crest') or k in ('corner', 'facing') and 'boxes' not in o.info.spec:
            return True
        if k in STAIRISH:
            return o.props['facing'] == OPP[d] and o.props.get('shape', 'straight') != 'outer_left'
        return k == 'other' and not o.info and not any(w in o.id for w in SEE)
    for p, s in st.items():
        k, t, q = kind(s), blocks[p], dict(s.props)
        if k in STAIRISH and not given(t, 'shape'):
            q['shape'] = _stair(p, s, st, at, kind)
        elif k == 'frame':
            for d in D6:
                o = at(p, d)
                if not given(t, d):
                    q[d] = 'true' if o and (kind(o) == 'frame' or d == 'up' and kind(o) in ('roof', 'roof_low', 'mune', 'oni') or d in NSWE and kind(o) in ('roof', 'roof_low')) else 'false'
        elif k == 'cap' and not given(t, 'up'):
            o = at(p, 'up')
            q['up'] = 'true' if o and o.id == s.id else 'false'
        elif k == 'blind':
            for d in ('up', 'down'):
                o = at(p, d)
                q[d] = 'true' if o and o.id == s.id and o.props['facing'] == s.props['facing'] else 'false'
        elif k in ('fence', 'pane'):
            for d in NSWE:
                o = at(p, d)
                if not given(t, d):
                    q[d] = 'true' if o and (kind(o) in ('fence', 'gate', 'wall') + (('pane',) if k == 'pane' else ()) or full(o, d)) else 'false'
        elif k == 'wall':
            up = at(p, 'up')
            for d in NSWE:
                o = at(p, d)
                if not given(t, d):
                    on = o and (kind(o) in ('wall', 'pane', 'gate') or full(o, d))
                    q[d] = 'none' if not on else 'tall' if up and (full(up, 'up') or kind(up) == 'wall') else 'low'
            if not given(t, 'up'):
                c = [q[d] != 'none' for d in NSWE]
                line = c in ([True, True, False, False], [False, False, True, True])
                q['up'] = 'false' if line and not (up and kind(up) == 'wall') else 'true'
        elif k in ('span', 'offering'):
            body, f = s.info.spec.get('body', s.id), q['facing']

            def rank(d):
                n, c = 0, p
                while n < 2:
                    c = (c[0] + STEP[d][0], c[1], c[2] + STEP[d][2])
                    o = st.get(c)
                    if not (o and o.info and kind(o) in ('span', 'offering') and o.info.spec.get('body', o.id) == body and o.props['facing'] == f):
                        break
                    n += 1
                return str(n)
            q['left'], q['right'] = rank(CW[f]), rank(CCW[f])
            o = at(p, 'down')
            q['post'] = 'true' if o and kind(o) == 'torii_post' else 'false'
        elif k == 'torii_post':
            for d in NSWE:
                o = at(p, d)
                q[d] = 'true' if o and o.info and o.info.spec.get('body') == s.info.spec['beam'] and (o.props['facing'] in ('north', 'south')) == (d in ('west', 'east')) else 'false'
            o = at(p, 'down')
            q['base'] = 'false' if o and o.id == s.id else 'true'
        elif k in ('mune', 'oni') and not given(t, 'pair'):
            ax = q['axis'] if k == 'mune' else 'x' if q['facing'] in ('east', 'west') else 'z'
            for d in (('north', 'south') if ax == 'x' else ('west', 'east')):
                o = at(p, d)
                if o and o.id == s.id and all(o.props[a] == s.props[a] for a in ('axis', 'facing') if a in s.props):
                    q['pair'] = d
        else:
            out[p] = t
            continue
        out[p] = s.id + '[' + ','.join(f'{a}={b}' for a, b in q.items()) + ']'
    return out


def _stair(p, s, st, at, kind):
    f, h = s.props['facing'], s.props.get('half', 'bottom')
    stair = lambda o: o is not None and kind(o) in STAIRISH and o.props.get('half', 'bottom') == h
    ax = lambda d: d in ('north', 'south')

    def free(d):
        o = at(p, d)
        return not (stair(o) and o.props['facing'] == f)
    o = at(p, f)
    if stair(o) and ax(o.props['facing']) != ax(f) and free(OPP[o.props['facing']]):
        return 'outer_left' if o.props['facing'] == CCW[f] else 'outer_right'
    o = at(p, OPP[f])
    if stair(o) and ax(o.props['facing']) != ax(f) and free(o.props['facing']):
        return 'inner_left' if o.props['facing'] == CCW[f] else 'inner_right'
    return 'straight'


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
