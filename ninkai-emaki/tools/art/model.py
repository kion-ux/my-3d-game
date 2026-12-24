"""ブロックモデルの組み立て。

箱で足りる物は Boxes（バニラの elements 形式）:
    m = Boxes(textures={'w': 'ninkai:block/ki/kogecha', 'particle': '#w'})
    m.box((0, 0, 7), (16, 16, 9), 'w')                       # px 単位。6面とも貼る
    m.box((0, 0, 0), (16, 2, 16), {'up': 'w', 'side': 'x'}, cull=True)   # 面ごと。cull=True: ブロックの縁に接する面だけ間引き対象にする
    m.save('ninkai:block/tategu/foo')

丸み・斜面・菱形は Mesh（独自形式 ninkai:mesh。client/block/MeshModel.java と art/pack.py が読む）:
    s = Mesh(textures=…)
    s.quad([(x,y,z,u,v)]*4, 't', cull='north', normals=[…], when='down', skin=True)
      点の順は 外から見て反時計回り（左上→左下→右下→右上）。u,v は 0..16
      normals  頂点ごとの法線。丸く見せる
      ao=False 隅の影をやめる（連続した斜面に縞が出ない）
      tone     明るさの倍率
      glow     0..15 発光
      dir      光を拾う向き。省略で法線に一番近い向き
      lit      その方向の隣の光で照らす。立方体のブロックから少し浮いた斜めの面(板・目地)は、これが無いと実機で真っ黒になる
      when     その方向の隣が「詰まったブロック」の時だけ描く
      skin     when の隣のブロックの絵を貼る（屋根の下の三角の隙間を、下の壁と同じ絵で塞ぐ）
    s.clip((a, b, c, d))      a*x+b*y+c*z >= d の側だけ残す
    s.swap_xz() / s.mirror_x() / s.turn(90)     写し
"""
import json
import math
import os

import numpy as np

from .pack import ROOT

ASSETS = os.path.join(ROOT, 'src/main/resources/assets')
SIDES = ('north', 'south', 'west', 'east')
ALL = SIDES + ('up', 'down')


def _path(rid, kind='models'):
    ns, p = rid.split(':')
    return os.path.join(ASSETS, ns, kind, p + '.json')


def write_json(path, o, compact=False):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        f.write(json.dumps(o, ensure_ascii=False, separators=(',', ':')) if compact else json.dumps(o, ensure_ascii=False, indent=1))
        f.write('\n')


def num(v):
    v = round(float(v), 3)
    return int(v) if v == int(v) else v


def child(rid, parent, textures, **extra):
    """絵だけ差し替えた子モデル"""
    write_json(_path(rid), {'parent': parent, **extra, 'textures': textures}, True)
    return rid


class Boxes:
    def __init__(self, textures=None, parent='minecraft:block/block', render=None, ao=True, display=None):
        self.textures, self.parent, self.render, self.ao, self.display, self.elements = dict(textures or {}), parent, render, ao, display, []

    def box(self, a, b, tex, uv=None, cull=False, rot=None, only=None, skip=(), rotuv=None, shade=True, glow=0):
        """tex: 名前 か {面: 名前}（'side'=横4面 'all'=残り全部）。uv: {面: [u0,v0,u1,v1]}（省略で位置どおり）。
        rot=(軸, 角度, 原点)  角度は ±22.5 か ±45"""
        # ゲームが読める範囲は -16〜32。重ね合わせの僅かなはみ出しで読み込みに失敗しないよう収める
        e = {'from': [num(min(32, max(-16, v))) for v in a], 'to': [num(min(32, max(-16, v))) for v in b], 'faces': {}}
        if rot:
            e['rotation'] = {'origin': [num(v) for v in rot[2]], 'axis': rot[0], 'angle': rot[1]}
        if not shade:
            e['shade'] = False
        if glow:
            e['neoforge_data'] = {'block_light': glow, 'sky_light': glow}
        edge = {'down': a[1] <= 0, 'up': b[1] >= 16, 'north': a[2] <= 0, 'south': b[2] >= 16, 'west': a[0] <= 0, 'east': b[0] >= 16}
        inside = {'down': a[1] >= 0, 'up': b[1] <= 16, 'north': a[2] >= 0, 'south': b[2] <= 16, 'west': a[0] >= 0, 'east': b[0] <= 16}
        for f in only or ALL:
            if f in skip:
                continue
            t = tex if isinstance(tex, str) else tex.get(f, tex.get('side') if f in SIDES and 'side' in tex else tex.get('all'))
            if t is None:
                continue
            q = {'texture': '#' + t}
            if uv is not None and (isinstance(uv, list) or f in uv or 'side' in uv and f in SIDES):
                q['uv'] = [num(v) for v in (uv if isinstance(uv, list) else uv.get(f, uv.get('side')))]
            else:                          # はみ出す箱は UV を 0..16 に畳む
                (x0, y0, z0), (x1, y1, z1) = a, b
                d = {'down': [x0, 16 - z1, x1, 16 - z0], 'up': [x0, z0, x1, z1], 'north': [16 - x1, 16 - y1, 16 - x0, 16 - y0],
                     'south': [x0, 16 - y1, x1, 16 - y0], 'west': [z0, 16 - y1, z1, 16 - y0], 'east': [16 - z1, 16 - y1, 16 - z0, 16 - y0]}[f]
                for i in (0, 1):
                    lo, hi = d[i], d[i + 2]
                    s = -math.floor(lo / 16) * 16 if lo < 0 else (math.floor(-(hi - 16) / 16) * 16 if hi > 16 else 0)
                    lo, hi = lo + s, hi + s
                    d[i], d[i + 2] = max(0, min(16, lo)), max(0, min(16, hi))
                q['uv'] = [num(v) for v in d]
            if rotuv and f in rotuv:
                q['rotation'] = rotuv[f]
            c = cull if isinstance(cull, bool) else f in cull
            if c and edge[f] and (inside[f] or not isinstance(cull, bool)):
                q['cullface'] = f
            e['faces'][f] = q
        self.elements.append(e)
        return self

    def json(self):
        o = {'parent': self.parent, 'textures': self.textures}
        if self.render:
            o['render_type'] = 'minecraft:' + self.render
        if not self.ao:
            o['ambientocclusion'] = False
        if self.display:
            o['display'] = self.display
        o['elements'] = self.elements
        return o

    def save(self, rid):
        write_json(_path(rid), self.json(), True)
        return rid


class Mesh:
    def __init__(self, textures=None, parent='minecraft:block/block', render=None, display=None):
        self.textures, self.parent, self.render, self.display = dict(textures or {}), parent, render, display
        self.q = []            # (点 (n,5), 法線 (n,3) か None, 性質 dict)

    def quad(self, pts, tex, normals=None, **kw):
        self.q.append((np.array(pts, float), None if normals is None else np.array(normals, float).reshape(-1, 3), dict(tex=tex, **kw)))
        return self

    def rect(self, p, eu, ev, tex, uv, **kw):
        """左上の点 p と、右向き eu・下向き ev の辺で四角を貼る。uv=(u0,v0,u1,v1)"""
        p, eu, ev = (np.array(a, float) for a in (p, eu, ev))
        u0, v0, u1, v1 = uv
        return self.quad([(*p, u0, v0), (*(p + ev), u0, v1), (*(p + eu + ev), u1, v1), (*(p + eu), u1, v0)], tex, **kw)

    def box(self, a, b, tex, faces=ALL, uv=None, cull=False, **kw):
        """軸に沿った箱。UV は位置どおり（uv={面:(u0,v0,u1,v1)} で上書き）"""
        from .pack import DI, FACE_VERTS, default_uv
        a, b = np.array(a, float), np.array(b, float)
        for f in faces:
            v = np.array([[(a, b)[k][i] for i, k in enumerate(q)] for q in FACE_VERTS[DI[f]]])
            t = tex if isinstance(tex, str) else tex.get(f, tex.get('side') if f in SIDES else None) or tex.get('all')
            if uv and f in uv:
                u = uv[f]
                w = np.array([[u[0], u[1]], [u[0], u[3]], [u[2], u[3]], [u[2], u[1]]], float)
            else:
                w = default_uv(DI[f], v / 16) * 16
                w -= np.floor((w.min(0) + 1e-6) / 16) * 16
            ax, side = {'d': (1, 0), 'u': (1, 16), 'n': (2, 0), 's': (2, 16), 'w': (0, 0), 'e': (0, 16)}[f[0]]
            k = dict(kw)
            if cull and abs((b if side else a)[ax] - side) < 1e-6:
                k['cull'] = f
            self.quad(np.c_[v, w], t, **k)
        return self

    # ---- 変形
    def _map(self, fp, fn, flip, names):
        o = Mesh(self.textures, self.parent, self.render, self.display)
        for p, n, k in self.q:
            p = np.c_[fp(p[:, :3]), p[:, 3:]]
            n = None if n is None else fn(n)
            if flip:
                p = p[::-1]
                n = None if n is None else n[::-1]
            k = {a: (names.get(b, b) if a in ('cull', 'when', 'dir', 'lit') else b) for a, b in k.items()}
            o.q.append((p, n, k))
        return o

    def swap_xz(self):
        f = lambda p: p[:, [2, 1, 0]]
        return self._map(f, f, True, dict(north='west', west='north', south='east', east='south'))

    def mirror_x(self):
        return self._map(lambda p: np.c_[16 - p[:, 0], p[:, 1:]], lambda n: n * [-1, 1, 1], True, dict(west='east', east='west'))

    def mirror_z(self):
        return self._map(lambda p: np.c_[p[:, :2], 16 - p[:, 2]], lambda n: n * [1, 1, -1], True, dict(north='south', south='north'))

    def turn(self, deg):
        """上から見て時計回り（blockstate の y と同じ）"""
        o = self
        for _ in range(deg // 90 % 4):
            o = o._map(lambda p: np.c_[16 - p[:, 2], p[:, 1], p[:, 0]], lambda n: np.c_[-n[:, 2], n[:, 1], n[:, 0]], False,
                       dict(north='east', east='south', south='west', west='north'))
        return o

    def move(self, dx=0, dy=0, dz=0):
        return self._map(lambda p: p + [dx, dy, dz], lambda n: n, False, {})

    def clip(self, *planes):
        o = Mesh(self.textures, self.parent, self.render, self.display)
        for p, n, k in self.q:
            a = p if n is None else np.c_[p, n]
            for pl in planes:
                d = a[:, :3] @ np.array(pl[:3], float) - pl[3]
                out = []
                for i in range(len(a)):
                    j = (i + 1) % len(a)
                    if d[i] >= -1e-6:
                        out.append(a[i])
                    if (d[i] > 1e-6 and d[j] < -1e-6) or (d[i] < -1e-6 and d[j] > 1e-6):
                        out.append(a[i] + (a[j] - a[i]) * d[i] / (d[i] - d[j]))
                a = np.array(out).reshape(-1, a.shape[1])
                if len(a) < 3:
                    break
            if len(a) >= 3 and _area(a[:, :3]) > 1e-3:
                o.q.append((a[:, :5], None if n is None else a[:, 5:], k))
        return o

    def add(self, *ms):
        for m in ms:
            self.q += m.q
            self.textures = {**m.textures, **self.textures}
        return self

    def drop(self, **kw):
        """性質が一致する面を除く"""
        o = Mesh(self.textures, self.parent, self.render, self.display)
        o.q = [r for r in self.q if not all(r[2].get(a) == b for a, b in kw.items())]
        return o

    # ---- 書き出し
    def json(self):
        groups = {}
        for p, n, k in self.q:
            key = json.dumps({**k, 'n': n is not None}, sort_keys=True)
            g = groups.setdefault(key, (k, [], []))
            idx = [[0, 1, 2, 3]] if len(p) == 4 else [[0, 1, 2, 2]] if len(p) == 3 else \
                [[0, i, i + 1, i + 2] if i + 2 < len(p) else [0, i, i + 1, i + 1] for i in range(1, len(p) - 1, 2)]
            for ix in idx:
                g[1].append([num(v) for v in p[ix].reshape(-1)])
                if n is not None:
                    m = n[ix] / np.maximum(np.linalg.norm(n[ix], axis=1, keepdims=True), 1e-9)
                    g[2].append([num(v) for v in m.reshape(-1)])
        o = {'parent': self.parent, 'loader': 'ninkai:mesh', 'textures': self.textures}
        if self.render:
            o['render_type'] = 'minecraft:' + self.render
        if self.display:
            o['display'] = self.display
        o['groups'] = []
        for k, qs, ns in groups.values():
            g = {'texture': '#' + k['tex'], **{a: b for a, b in k.items() if a != 'tex' and b is not None}, 'quads': qs}
            if ns:
                g['normals'] = ns
            o['groups'].append(g)
        return o

    def save(self, rid):
        write_json(_path(rid), self.json(), True)
        return rid

    def __len__(self):
        return len(self.q)


def _area(p):
    c = np.zeros(3)
    for i in range(1, len(p) - 1):
        c += np.cross(p[i] - p[0], p[i + 1] - p[0])
    return np.linalg.norm(c) / 2
