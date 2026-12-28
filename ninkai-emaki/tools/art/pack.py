"""リソースパックを読み、ブロックの状態を面(quad)の並びに焼く。実機の FaceBakery / WeightedBakedModel / MultiPart と同じ規則。

    pk = Pack()                                  # 本MODの assets + バニラの jar
    st = pk.state('ninkai:yane_sumi[facing=south]')   # 省略した性質は既定値で埋まる
    st.variants → [(重み, Quads)] の表（位置ごとの乱数で1つ選ぶ） … scene.py が使う

独自形式 "loader":"ninkai:mesh"（client/block/MeshModel.java）も読む。書式は tools/art/model.py。
"""
import functools
import io
import copy
import json
import math
import os
import re
import subprocess
import zipfile

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../..'))
DIRS = ['down', 'up', 'north', 'south', 'west', 'east']
DV = np.array([[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]])
DI = {d: i for i, d in enumerate(DIRS)}
SHADE = np.array([.5, 1, .8, .8, .6, .6])


def find_jar():
    """本体側の共有 moddev にあるバニラのリソース jar"""
    main = subprocess.run(['git', '-C', ROOT, 'worktree', 'list', '--porcelain'], capture_output=True, text=True).stdout.split('\n')[0][9:]
    for base in (os.environ.get('NK_MODDEV'), os.path.join(main, 'ninkai-emaki/build/moddev'), os.path.join(ROOT, 'build/moddev')):
        d = os.path.join(base or '', 'artifacts')
        if base and os.path.isdir(d):
            for f in os.listdir(d):
                if f.endswith('minecraft-resources.jar'):
                    return os.path.join(d, f)
    raise FileNotFoundError('minecraft-resources.jar')


# ---- 座標の道具 ---------------------------------------------------------------
def default_uv(d, p):
    """面 d 上の点 p(0..1) の既定 UV(0..1)。バニラの既定と同じ向き"""
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    return np.stack([[x, 1 - z], [x, z], [1 - x, 1 - y], [x, 1 - y], [z, 1 - y], [1 - z, 1 - y]][d], -1)


def rot_matrix(rx, ry):
    """blockstate の x, y 回転（度）"""
    a, b = math.radians(-rx), math.radians(-ry)
    X = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
    Y = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
    return np.round(Y @ X, 9)


def nearest_dir(n):
    return int(np.argmax(DV @ n + np.array([0, 1e-4, 0, 0, 0, 0])))


FACE_VERTS = [  # (x,y,z) の各成分が 0=from 1=to
    [(0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)], [(0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)],
    [(1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)], [(0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)],
    [(0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)], [(1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)]]


class Quads:
    """焼いた面の並び（配列の構造体）"""
    FIELDS = dict(P=((4, 3), float), UV=((4, 2), float), tex=((), int), d=((), int), cull=((), int), tone=((4,), float),
                  ao=((), bool), glow=((), int), tint=((), int), when=((), int), skin=((), bool), lit=((), int))

    def __init__(self, rows):
        for k, (sh, ty) in self.FIELDS.items():
            setattr(self, k, np.array([r.get(k, -1) for r in rows], ty).reshape((len(rows),) + sh))

    def __len__(self):
        return len(self.tex)

    @staticmethod
    def cat(qs):
        o = Quads([])
        for k in Quads.FIELDS:
            setattr(o, k, np.concatenate([getattr(q, k) for q in qs]) if qs else getattr(o, k))
        return o


class State:
    __slots__ = ('id', 'props', 'key', 'parts', 'info', 'idx')

    def __repr__(self):
        return self.key


class Pack:
    def __init__(self, roots=None, jar=None):
        self.roots = roots or [os.path.join(ROOT, 'src/main/resources')]
        self.zip = zipfile.ZipFile(jar or find_jar())
        self.names = set(self.zip.namelist())
        self.tex_ids, self.tex, self.anim = {}, [], []
        self.warn = set()
        self._spec = None

    # ---- 読み込み
    def read(self, path):
        for r in self.roots:
            f = os.path.join(r, path)
            if os.path.exists(f):
                with open(f, 'rb') as h:
                    return h.read()
        return self.zip.read(path) if path in self.names else None

    @functools.lru_cache(None)
    def js(self, path):
        b = self.read(path)
        return None if b is None else json.loads(b)

    @staticmethod
    def split(rid):
        return rid.split(':', 1) if ':' in rid else ('minecraft', rid)

    def texture(self, rid):
        """テクスチャ番号。動くものは先頭のコマ"""
        if rid in self.tex_ids:
            return self.tex_ids[rid]
        ns, p = self.split(rid)
        b = self.read(f'assets/{ns}/textures/{p}.png')
        if b is None:
            self.warn.add(f'画像なし {rid}')
            a = np.zeros((16, 16, 4), np.uint8)
            a[..., 3], a[:8, :8, 0], a[8:, 8:, 0], a[:8, :8, 2], a[8:, 8:, 2] = 255, 255, 255, 255, 255
        else:
            a = np.asarray(Image.open(io.BytesIO(b)).convert('RGBA'))
            meta = self.read(f'assets/{ns}/textures/{p}.png.mcmeta')
            if meta:
                an = json.loads(meta).get('animation', {})
                w = an.get('width', a.shape[1] if 'height' in an else min(a.shape[:2]))
                h = an.get('height', a.shape[0] if 'width' in an else min(a.shape[:2]))
                a = a[:h, :w]
        self.tex_ids[rid] = len(self.tex)
        self.tex.append(a)
        return self.tex_ids[rid]

    def opaque(self, i, uv=None):
        a = self.tex[i][..., 3]
        if uv is not None:
            h, w = a.shape
            u0, v0 = np.floor(uv.min(0) * [w, h] + .01).astype(int)
            u1, v1 = np.ceil(uv.max(0) * [w, h] - .01).astype(int)
            a = a[max(v0, 0):max(v1, v0 + 1), max(u0, 0):max(u1, u0 + 1)]
        return a.size > 0 and a.min() > 250

    @functools.lru_cache(None)
    def model(self, rid):
        """親をたどって合成したモデル: textures, elements | groups, ao, display"""
        ns, p = self.split(rid)
        if p.startswith('builtin/'):
            return dict(textures={}, ao=True, display={}, builtin=p)
        m = self.js(f'assets/{ns}/models/{p}.json')
        if m is None:
            self.warn.add(f'モデルなし {rid}')
            return dict(textures={}, elements=[], ao=True, display={})
        base = self.model(m['parent']) if 'parent' in m else dict(textures={}, ao=True, display={})
        o = dict(base)
        o['textures'] = {**base['textures'], **m.get('textures', {})}
        o['display'] = {**base['display'], **m.get('display', {})}
        o['ao'] = m.get('ambientocclusion', base['ao'])
        for k in ('elements', 'groups'):
            if k in m:
                o.pop('elements', None), o.pop('groups', None)
                o[k] = m[k]
        if 'loader' in m and m['loader'] != 'ninkai:mesh':
            self.warn.add(f'未対応の loader {m["loader"]} {rid}')
        return o

    def resolve(self, m, t):
        for _ in range(12):
            if not t.startswith('#'):
                return self.texture(t)
            t = m['textures'].get(t[1:], None)
            if t is None:
                break
            if isinstance(t, dict):
                t = t['sprite']
        return self.texture('missingno')

    # ---- 焼き込み
    @functools.lru_cache(None)
    def bake(self, rid, rx=0, ry=0, uvlock=False):
        m, rows = self.model(rid), []
        R = rot_matrix(rx, ry)
        rot = lambda p: (p - .5) @ R.T + .5
        rdir = [nearest_dir(R @ DV[i]) for i in range(6)]
        for e in m.get('elements', []):
            a, b = np.array(e['from'], float) / 16, np.array(e['to'], float) / 16
            er, shade, glow = e.get('rotation'), e.get('shade', True), e.get('neoforge_data', {}).get('block_light', 0)
            ao = e.get('neoforge_data', {}).get('ambient_occlusion', True)
            for fn, f in e.get('faces', {}).items():
                d = DI[fn]
                p = np.array([[(a, b)[k][i] for i, k in enumerate(v)] for v in FACE_VERTS[d]])
                if 'uv' in f:
                    u = np.array(f['uv'], float) / 16
                else:
                    c = default_uv(d, p)
                    u = np.array([c[0, 0], c[0, 1], c[2, 0], c[2, 1]])
                r = f.get('rotation', 0) // 90
                uv = np.array([[u[0] if (i + r) % 4 in (0, 1) else u[2], u[1] if (i + r) % 4 in (0, 3) else u[3]] for i in range(4)])
                if uvlock:                # 回しても絵が世界の向きに残るよう UV を写し直す
                    q = np.array([[(0., 1.)[k] for k in v] for v in FACE_VERTS[d]])
                    A = np.c_[default_uv(d, q), np.ones(4)]
                    uv = np.c_[uv, np.ones(4)] @ np.linalg.lstsq(A, default_uv(rdir[d], rot(q)), rcond=None)[0]
                if er:
                    o, ax, an = np.array(er['origin'], float) / 16, 'xyz'.index(er['axis']), math.radians(er['angle'])
                    c, s = math.cos(an), math.sin(an)
                    i, j = [(1, 2), (2, 0), (0, 1)][ax]
                    q = p - o
                    p2 = q.copy()
                    p2[:, i], p2[:, j] = q[:, i] * c - q[:, j] * s, q[:, i] * s + q[:, j] * c
                    if er.get('rescale'):
                        k = 1 / c
                        p2[:, i] *= k
                        p2[:, j] *= k
                    p = p2 + o
                p = rot(p)
                n = np.cross(p[1] - p[0], p[2] - p[0])
                dd = nearest_dir(n / (np.linalg.norm(n) + 1e-12))
                rows.append(dict(P=p, UV=uv, tex=self.resolve(m, f['texture']), d=dd, cull=rdir[DI[f['cullface']]] if 'cullface' in f else -1,
                                 tone=[SHADE[dd] if shade else 1] * 4, ao=m['ao'] and ao,
                                 glow=max(glow, f.get('neoforge_data', {}).get('block_light', 0)), tint=f.get('tintindex', -1), when=-1, skin=False))
        for g in m.get('groups', []):
            t = self.resolve(m, g.get('texture', '#particle'))
            nrm = g.get('normals')
            for qi, q in enumerate(g['quads']):
                q = np.array(q, float).reshape(4, 5)
                p = rot(q[:, :3] / 16)
                if nrm:
                    n = np.array(nrm[qi], float).reshape(4, 3) @ R.T
                else:
                    c = np.cross(p[2] - p[0], p[3] - p[1])
                    n = np.repeat((c / (np.linalg.norm(c) + 1e-12))[None], 4, 0)
                n2 = n ** 2 / (n ** 2).sum(1, keepdims=True)
                tone = n2[:, 0] * .6 + n2[:, 2] * .8 + n2[:, 1] * np.where(n[:, 1] > 0, 1, .5)
                dd = rdir[DI[g['dir']]] if 'dir' in g else nearest_dir(n.mean(0))
                skin = bool(g.get('skin'))
                rows.append(dict(P=p, UV=default_uv(dd, p) if skin else q[:, 3:] / 16, tex=t, d=dd, cull=rdir[DI[g['cull']]] if 'cull' in g else -1,
                                 tone=tone * g.get('tone', 1), ao=m['ao'] and g.get('ao', True), glow=g.get('glow', 0), tint=-1,
                                 when=rdir[DI[g['when']]] if 'when' in g else -1, skin=skin, lit=rdir[DI[g['lit']]] if 'lit' in g else -1))
        return Quads(rows)

    # ---- 状態
    @property
    def spec(self):
        """自MODのブロック定義（id → 性質の既定値・光・塞ぐ形）。tools/blocks/kinds.py が正本"""
        if self._spec is None:
            from blocks import kinds
            self._spec = kinds.load_specs(self.roots[0])
        return self._spec

    @functools.lru_cache(None)
    def state(self, text):
        m = re.fullmatch(r'\s*([\w:./-]+)\s*(?:\[(.*)\])?\s*', text)
        rid = m[1] if ':' in m[1] else 'minecraft:' + m[1]
        given = dict(kv.split('=') for kv in m[2].replace(' ', '').split(',') if kv) if m[2] else {}
        s = State()
        s.id, s.info = rid, self.spec.get(rid)
        ns, p = self.split(rid)
        bs = self.js(f'assets/{ns}/blockstates/{p}.json')
        if bs is None:
            if p not in ('air', 'cave_air', 'void_air', 'barrier', 'structure_void', 'light'):
                self.warn.add(f'blockstate なし {rid}')
            bs = {'variants': {'': []}}
        keys = {}
        if 'variants' in bs:
            for k in bs['variants']:
                for kv in filter(None, k.split(',')):
                    a, b = kv.split('=')
                    keys.setdefault(a, []).append(b)
        else:
            def walk(w):
                for a, b in w.items():
                    if a in ('OR', 'AND'):
                        for x in b:
                            walk(x)
                    else:
                        keys.setdefault(a, []).extend(b.split('|'))
            for part in bs['multipart']:
                walk(part.get('when', {}))
        props = dict(s.info.defaults) if s.info else {}
        for a, vals in keys.items():
            if a not in props:
                pref = [x for x in ('north', 'bottom', 'lower', 'straight', 'left', 'y', 'none', 'false', '0', 'floor') if x in vals]
                props[a] = 'true' if a in ('hanging',) and False else pref[0] if pref else vals[0] if 'variants' in bs else 'false'
        props.update(given)
        s.props = props
        s.key = rid + ('[' + ','.join(f'{a}={b}' for a, b in sorted(props.items())) + ']' if props else '')
        s.parts = []
        if 'variants' in bs:
            for k, v in bs['variants'].items():
                if all(props.get(a) == b for a, b in (kv.split('=') for kv in filter(None, k.split(',')))):
                    s.parts.append(self._entry(v))
                    break
            else:
                self.warn.add(f'該当する見た目なし {s.key}')
        else:
            def ok(w):
                if 'OR' in w:
                    return any(ok(x) for x in w['OR'])
                if 'AND' in w:
                    return all(ok(x) for x in w['AND'])
                return all((props.get(a, 'false') in b[1:].split('|')) ^ True if b.startswith('!') else props.get(a, 'false') in b.split('|') for a, b in w.items())
            for part in bs['multipart']:
                if ok(part.get('when', {})):
                    s.parts.append(self._entry(part['apply']))
        if s.info and s.info.spec.get('moving') and int(props.get('part', 0)) == s.info.spec.get('height', 1) - 1:
            r = rid.split(':')[-1]                     # 実機では SwingRenderer が描く揺れる部分を、止まった形で足す
            s.parts.append([(1, self.bake_low(f'ninkai:block/yashiro/{r}/body', s.info.spec.get('height', 1) - 1, dict(north=0, east=90, south=180, west=270)[props['facing']]))])
        if s.info and s.info.kind == 'wheel':           # 水車の輪（実機では WheelRenderer が回す）
            s.parts.append([(1, self.bake(f'ninkai:block/mura/{rid.split(":")[-1]}/body', 0, dict(north=0, east=90, south=180, west=270)[props['facing']]))])
        return s

    def bake_low(self, rid, dy, ry):
        """dy ブロック下へずらして焼く"""
        q = self.bake(rid, 0, ry)
        o = copy.copy(q)
        o.P = q.P - np.array([0., dy, 0.])
        return o

    def _entry(self, v):
        v = v if isinstance(v, list) else [v]
        return [(e.get('weight', 1), self.bake(e['model'], e.get('x', 0), e.get('y', 0), e.get('uvlock', False))) for e in v]
