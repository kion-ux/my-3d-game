"""人の部品の土台。体・髪・面・衣・防具を「重ねられる部品」として焼き、色は実行時に決める。

    python3 tools/nk/content/people.py                 # 全部を書き出す
    python3 tools/nk/content/people.py hair/ top/kosode  # 名前の頭で選んで書き出す
    python3 tools/nk/content/people.py --sheet out.png kokujou_shitappa 12   # 装いから無作為に 12人並べて見る

部品は @part('組/名前', covers=…) を付けた関数 f(k)。k は kit.Kit（標準の体格の寸法）で、右半身だけ置けば左へ写る。
絵は色ではなく「色の番号と明るさ」で書き出し（1枚の RGBA = 明るさ・番号・柄の座標・織り目）、
ゲーム側が人ごとの色で塗り上げる。色の名前は SLOTS（'c.cloth' のように書く）。詳しくは docs/api/people.md。
"""
import fnmatch
import importlib
import json
import math
import os
import random
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..')))
    from nk.content import people
    people.main(sys.argv[1:])
    raise SystemExit

import numpy as np
from PIL import Image

from .. import ASSETS, ROOT
from .. import paint as P
from ..kit import Kit
from ..kit.body import BUILDS
from ..mathx import skeleton
from ..model import Model, V
from ..paint import *

PART_DIR = 'npc_part'                # 乱数の種と名前のための置き場。書き出し先は PART_OUT
PART_OUT = os.path.join(ASSETS, 'nk_people/parts')      # nk_models とは別。ゲームでは人ごとに貼り合わせて使う
META = os.path.join(ASSETS, 'nk_people')
LOOKS = os.path.join(ROOT, 'src/main/resources/data/ninkai/ninkai/npc_look')

# ---- 色の番号 ---------------------------------------------------------------
# 1..31 = 人ごとに決まる枠（既定色つき）、32.. = 固定の色
SLOTS = {
    'skin': 0xEBB78F, 'hair': 0x2A2228, 'eye': 0x6B4A2C, 'cloth': 0x24386A, 'cloth2': 0x2C2B35, 'trim': 0xE4D8BE, 'obi': 0x74202A, 'inner': 0xEDE6D6,
    'cord': 0xC23A2C, 'accent': 0xC23A2C, 'metal': 0x5C636E, 'lacquer': 0x26242C, 'wrap': 0xD6CDB6, 'leather': 0x6E4527, 'fur': 0x6B5138, 'haori': 0x3A3A46,
    'straw': 0xB79C66, 'sole': 0x3A2C26, 'paint': 0xB02A22, 'fitting': 0xA67C36, 'blade': 0x8E98A6, 'wood': 0x7A5233, 'beard': 0x2A2228, 'plate': 0x5C636E,
}
SLOT_ID = {n: i + 1 for i, n in enumerate(SLOTS)}
PATTERNED = ('cloth', 'cloth2', 'obi', 'inner', 'accent', 'haori')
DELTA = 255                      # 顔の判子: 下の明るさに足し引きする印
RAMP_IDS = {}                    # id(Ramp) → 番号
RAMP_DEF = {}                    # 番号 → 定義（書き出し用）


def _register():
    for n, c in SLOTS.items():
        P.PALETTE['c.' + n] = P.shades(c)
        RAMP_IDS[id(P.ramp('c.' + n))] = SLOT_ID[n]
    names = [n for n in P.PALETTE if not n.startswith('c.')]
    for i, n in enumerate(names):
        RAMP_IDS[id(P.ramp(n))] = 32 + i
        RAMP_DEF[32 + i] = ['%06X' % v for v in P.PALETTE[n]]
    old = os.path.join(META, 'ramps.json')
    if os.path.exists(old):
        for k, v in json.load(open(old, encoding='utf-8'))['fixed'].items():
            RAMP_DEF.setdefault(int(k), v)


FLATS = {}


def flat_id(hexv):
    """陰影を受けない固有色（瞳の光・墨の線）の番号"""
    h = hexv.lstrip('#').upper()
    if h not in FLATS:
        for k, v in RAMP_DEF.items():
            if v == [h]:
                FLATS[h] = k
                break
        else:
            FLATS[h] = max(RAMP_DEF) + 1
            RAMP_DEF[FLATS[h]] = [h]
    return FLATS[h]


def ramp_id(r):
    i = RAMP_IDS.get(id(r))
    if i is None:
        tri = next((k for k, v in P._ramps.items() if v is r), None)
        t = list(tri) if isinstance(tri, tuple) else list(P.shades(tri))
        d = ['%06X' % v for v in t]
        for k, v in RAMP_DEF.items():
            if v == d:
                i = k
                break
        else:
            i = max(RAMP_DEF) + 1
            RAMP_DEF[i] = d
        RAMP_IDS[id(r)] = i
    if i >= DELTA:
        raise ValueError('固定色が多すぎる（254まで）')
    return i


_register()


def bake_index(model, patch, w, h, bone_m, occ, seed):
    """paint.bake と同じ手順で、色を付ける前の (明るさ, 色番号, 柄座標, 織り目) を返す。"""
    c = P.Ctx(patch, w, h, seed, bone_m)
    c.min_pitch = 3 / c.dens         # 縄目は3画素より細かくしない（市松に化けるため）
    patch.mat(c)
    T = c.tone.copy()
    ny = c.WN[..., 1]
    T += c.key * (np.where(ny > .5, .07, 0) + np.where(ny < -.5, -.15, 0) - .05 * c.V * (np.abs(ny) <= .5))
    if not c.surf and c.edge:
        k = c.edge
        if c.h >= 4 and c.face != 'd':
            T[0] += .10 * k
            T[-1] -= .07 * k
        if c.w >= 4 and c.face != 'd':
            T[1:, 0] += .05 * k
            T[1:, -1] -= .04 * k
    if occ is not None and len(occ['P']):
        tri = occ['P']
        W = c.W.reshape(-1, 3)
        lo, hi = W.min(0) - P.AO_DIST, W.max(0) + P.AO_DIST
        tmin, tmax = occ.setdefault('min', tri.min(1)), occ.setdefault('max', tri.max(1))
        near = ((tmax >= lo) & (tmin <= hi)).all(1)
        if near.any():
            t = tri[near]
            bones = [b for b, k in zip(occ['bone'], near) if k]
            me = patch.elem.bone
            kin = {me.name, me.parent} | {n for n in model.order if model.bones[n].parent == me.name}
            ww = np.array([1.0 if b in kin else .55 for b in bones])
            ao = P._occlude(W, c.WN.reshape(-1, 3), t[:, 0].copy(), t[:, 1] - t[:, 0], t[:, 2] - t[:, 0], ww, P._DIRS, P.AO_DIST).reshape(h, w)
            T -= (1 - ao) * .62 * c.ao
    out = np.zeros((h, w, 4), np.uint8)
    out[..., 0] = np.round(np.clip(T, 0, 1) * 255)
    ids = np.array([ramp_id(r) for r in c.ramps])
    out[..., 1] = ids[c.rid]
    pat = np.isin(out[..., 1], [SLOT_ID[n] for n in PATTERNED])
    out[..., 2] = np.where(pat, ((c.si & 15) << 4) | (c.ti & 15), 0)
    out[..., 3] = np.clip(np.round(128 + c.fine * 1000), 1, 255)
    if c.rawm.any():
        for col in np.unique(np.round(c.raw[c.rawm] * 255).astype(int), axis=0):
            m = c.rawm & (np.round(c.raw * 255).astype(int) == col).all(-1)
            out[m, 1] = flat_id('%02X%02X%02X' % tuple(col))
            out[m, 2] = 0
            out[m, 3] = 128
    out[c.a < .5] = 0
    return out


# ---- 部品 -------------------------------------------------------------------
# 標準の体格はバニラの箱とちょうど同じ寸法
BUILDS['npc'] = dict(cw=4.0, cd=2.0, ww=3.9, arm=4.0, leg=3.9)


class PartKit(Kit):
    """1つの部品を作る場。体は「影だけ落とす人形」として置いてあり、書き出されない。"""

    def __init__(self, path, seed=1):
        super().__init__(path, 2, seed, 512)
        self.build, self.d, self.skin_r, self.ax = 'npc', dict(BUILDS['npc']), 'c.skin', 6
        self.hair_r = 'c.hair'
        self.nomirror = False
        m, g, sk = self.m, 'ghost', P.flat('c.skin')
        m['chest'].box((-4, 18, -2), (4, 24, 2), sk, name=g)
        m['torso'].box((-3.9, 12, -2), (3.9, 18, 2), sk, name=g)
        m['head'].box((-4, 24, -4), (4, 32, 4), sk, name=g)
        m['arm_r'].box((4, 18, -2), (8, 24, 2), sk, name=g)
        m['forearm_r'].box((4, 12, -2), (8, 18, 2), sk, name=g)
        m['leg_r'].box((0, 6, -2), (3.9, 12, 2), sk, name=g)
        m['shin_r'].box((0, 0, -2), (3.9, 6, 2), sk, name=g)
        self.foot_bone()

    def finish(self, **k):
        m = self.m
        if not self._done:
            if not self.nomirror:
                m.mirror()
            for f in self.late:
                f()
            self._done = True
        drop = getattr(self, 'noghost', set())
        for n in list(m.order):
            if n in drop or n[:-2] + '_r' in drop:
                m[n].elems[:] = [e for e in m[n].elems if e.name != 'ghost']
        ghosts = [e for e in m.elems() if e.name == 'ghost']
        for e in ghosts:             # 部品の面が体に埋もれる所は消える。体そのものは遮蔽にだけ使う
            e.occlude = True
        m.cull()
        occ = m.triangles(hidden=True, occluders=True)
        todo = [p for e in m.elems() if e.name != 'ghost' for p in e.patches if p.src is None and
                (not p.hidden or any(q.src is p and not q.hidden for ee in m.elems() for q in ee.patches))]
        for e in ghosts:
            for p in e.patches:
                p.hidden = True
        if not todo:
            raise ValueError(m.path + ': 面がない')
        self._pack_small(todo)
        W, H = m.size
        m.image, m.glow = np.zeros((H, W, 4), np.uint8), np.zeros((H, W, 4), np.uint8)
        mats = skeleton(m.bone_list())
        for i, p in enumerate(todo):
            x, y, w, h = p.rect
            m.image[y:y + h, x:x + w] = bake_index(m, p, w, h, mats[p.elem.bone.name], occ, m.seed * 1000 + i)
        return m

    def _pack_small(self, patches):
        """なるべく小さい画像へ。ゲームでは人ごとに貼り合わせ直すので、2の累乗でなくてよい。"""
        m = self.m
        order = sorted(patches, key=lambda p: (-p.size[1], -p.size[0]))
        area = sum(p.size[0] * p.size[1] for p in patches)
        wide = max(p.size[0] for p in patches)
        best = None
        for W in (16, 24, 32, 48, 64, 96, 128):
            if W < wide or W * 256 < area:
                continue
            H = max(8, int(math.ceil(area / W / 4)) * 4)
            while not m._skyline(order, W, H):
                H += 4
                if H > 256:
                    break
            if H <= 256 and (best is None or W * H * (1 + .15 * abs(math.log2(W / H))) < best[0]):
                best = (W * H * (1 + .15 * abs(math.log2(W / H))), W, H)
        if best is None:
            raise ValueError(f'{m.path}: 部品の絵が大きすぎる（{area}画素）')
        m._skyline(order, *best[1:])
        m.size = best[1:]


PARTS = {}      # 名前 → (関数, 覆う体の部位, 札, 種)


def part(name, covers=(), seed=1, **info):
    def deco(f):
        PARTS[name] = dict(fn=f, covers=list(covers), seed=seed, **info)
        return f
    return deco


CONTENT = ('people_face', 'people_hair', 'people_top', 'people_armor', 'people_gear', 'people_mise', 'people_sato', 'people_yasha', 'people_yasha_ken', 'people_yasha_tama', 'people_yasha_tetsu', 'people_yasha_nana')


def load_content():
    if not PARTS:
        for n in CONTENT:
            if os.path.exists(os.path.join(os.path.dirname(__file__), n + '.py')):
                importlib.import_module('nk.content.' + n)
    return PARTS


def build_part(name):
    d = load_content()[name]
    k = PartKit(f'{PART_DIR}/{name}', d['seed'])
    d['fn'](k)
    m = k.finish()
    # 使っていない人型の骨は書かない（体の側にある）。面のある骨と、揺れ骨の鎖だけ残す
    js = m.to_json()
    keep = set()
    for b in js['bones']:
        if 'cubes' in b or 'mesh' in b:
            n = b['name']
            while n:
                keep.add(n)
                n = m.bones[n].parent
    keep |= {l['bone'] for l in m.locators.values()}
    js['bones'] = [b for b in js['bones'] if b['name'] in keep]
    js.pop('tints', None)
    jp, tp = (os.path.join(PART_OUT, name + x) for x in ('.json', '.png'))
    for p in (jp, tp):
        os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(jp, 'w', encoding='utf-8') as f:
        f.write(json.dumps(js, ensure_ascii=False, separators=(',', ':')).replace('{"name"', '\n{"name"'))
    Image.fromarray(m.image).save(tp, optimize=True)
    c = m.count()
    info = dict(covers=d['covers'], size=list(m.size), faces=c['faces'])
    if d.get('drop'):
        info['drop'] = d['drop']
    if getattr(k, 'face_rects', None):
        info['face'] = {n: list(p.rect[:2]) for n, p in k.face_rects.items()}
    print(f'[part] {name}: 部品{sum(1 for e in m.elems() if e.name != "ghost")} 面{c["faces"]} 絵{m.size[0]}x{m.size[1]}')
    return info


def write_meta(infos):
    os.makedirs(META, exist_ok=True)
    pj = os.path.join(META, 'parts.json')
    old = json.load(open(pj, encoding='utf-8')) if os.path.exists(pj) else {}
    old.update(infos)
    old = {k: old[k] for k in sorted(old) if k in PARTS}
    with open(pj, 'w', encoding='utf-8') as f:
        f.write('{\n' + ',\n'.join(f'{json.dumps(k)}:{json.dumps(v, separators=(",", ":"))}' for k, v in old.items()) + '\n}\n')
    r = dict(slots={n: '%06X' % c for n, c in SLOTS.items()}, patterned=list(PATTERNED), fixed={str(k): RAMP_DEF[k] for k in sorted(RAMP_DEF)})
    with open(os.path.join(META, 'ramps.json'), 'w', encoding='utf-8') as f:
        f.write(json.dumps(r, ensure_ascii=False, indent=0) + '\n')
    with open(os.path.join(META, 'patterns.json'), 'w', encoding='utf-8') as f:
        f.write('{\n' + ',\n'.join(f'{json.dumps(k)}:{json.dumps(v)}' for k, v in PATTERNS.items()) + '\n}\n')


def _rep(rows):
    """16x16 へ敷き詰める"""
    H, W = len(rows), len(rows[0])
    return [''.join(rows[y % H][x % W] for x in range(16)) for y in range(16)]


T = P.TILES
PATTERNS = {
    'shima': _rep(['#...']), 'futoshima': _rep(['##......']), 'yokoshima': _rep(['#.', '..', '..', '..']), 'koushi': _rep(['########'] + ['#.......'] * 7), 'komakoushi': _rep(['####', '#...', '#...', '#...']),
    'seigaiha': _rep(T['seigaiha']), 'uroko': _rep(T['uroko']), 'ichimatsu': _rep(T['ichimatsu']), 'shippo': _rep(T['shippo']), 'yagasuri': _rep(T['yagasuri']), 'hishi': _rep(T['hishi']),
    'kikko': _rep(T['kikko']), 'kasuri': _rep(T['kasuri']), 'mameshibori': _rep(['........', '..##....', '..##....', '........', '........', '......##', '......##', '........']),
    'sashiko': _rep(['#.#.', '....', '....', '....']), 'same': _rep(['#...', '....', '..#.', '....']),
    'asanoha': ['...#...#...#...#', '#...#..#..#...#.', '.##..#.#.#..##..', '...#..###..#....', '....#######.....', '...#..###..#....', '.##..#.#.#..##..', '#...#..#..#...#.',
                '...#...#...#...#', '..#...###...#..#', '.#..##.#.##..#.#', '#.##...#...##.##', '##.....#.....###', '#.##...#...##.##', '.#..##.#.##..#.#', '..#...###...#..#'],
    'inazuma': ['........########', '........#......#', '........#.####.#', '####....#.#..#.#', '...#....#.#.##.#', '...#....#.#....#', '...######.######', '................',
                '########........', '#......#........', '#.####.#........', '#.#..#.#....####', '#.##.#.#....#...', '#....#.#....#...', '######.######...', '................'],
    'kumo': ['................', '...####.........', '..#....#........', '.#..##..#.......', '.#.#..#.#.......', '.#..#.#.#.......', '..#...#..####...', '...###.......#..',
             '...........##.#.', '..........#..#.#', '..........#.#..#', '...........#..#.', '.............#..', '................', '................', '................'],
    'sakura': ['................', '...##.##........', '..#######.......', '..###.###....#..', '...##.##....###.', '.####.####.##.##', '.###...###..###.', '..#..#..#....#..',
               '....###.........', '...##.##....#...', '...#...#........', '..........##.##.', '..#......#######', '.........###.###', '..........##.##.', '...........#.#..'],
    'nawame': _rep(['##....##', '.##..##.', '..####..', '..####..', '.##..##.', '##....##', '#......#', '#......#']),
    'hibi': ['..#.......#.....', '..#......#......', '...#....#.......', '...##..#........', '.....##.........', '......#.....#...', '......#....#....', '.....#.#..#.....',
             '....#...##......', '###......#......', '.........#......', '..........#...##', '..........###.#.', '.............#..', '....#.......#...', '...#.......#....'],
}


# ---- 装いから人を組む（下見用。ゲーム側の NpcLooks と同じ決まり） ------------------------
WARPS = {
    # 骨: (中心x, 中心z, 倍率x, 倍率z, ずらしx, 倍率y の基準と倍率)
    'normal': {},
    'slim': dict(chest=(0, 0, .93, .92, 0), torso=(0, 0, .86, .90, 0), arm=(6, 0, .80, .90, -.55), leg=(1.95, 0, .95, .95, -.05)),
    'burly': dict(chest=(0, 0, 1.18, 1.25, 0), torso=(0, 0, 1.17, 1.27, 0), arm=(6, 0, 1.20, 1.22, 1.05), leg=(1.95, 0, 1.13, 1.14, .30)),
    # 大男は厚く、頭を小さめに。子どもは頭を大きく（背丈そのものは height で決める）
    'giant': dict(chest=(0, 0, 1.24, 1.32, 0), torso=(0, 0, 1.20, 1.32, 0), arm=(6, 0, 1.30, 1.30, 1.45), leg=(1.95, 0, 1.16, 1.18, .36), head=(0, 0, .90, .90, 0, 24, .90)),
    'child': dict(chest=(0, 0, .94, .94, 0), torso=(0, 0, .94, .96, 0), arm=(6, 0, .86, .92, -.45), leg=(1.95, 0, 1, 1, 0), head=(0, 0, 1.30, 1.30, 0, 24, 1.30)),
}
REGION = {'head': 'head', 'chest': 'chest', 'torso': 'torso', 'hips': 'torso', 'arm_r': 'arm', 'forearm_r': 'arm', 'hand_r': 'arm', 'item_r': 'item', 'leg_r': 'leg', 'shin_r': 'leg', 'foot_r': 'leg'}


def warp_fn(build, model):
    """骨名 → 束縛座標を写す関数。揺れ骨などは人型の祖先に従う。"""
    w = WARPS[build]

    def region(n):
        side = 1
        while n:
            q = n[:-2] + '_r' if n.endswith('_l') else n
            if q in REGION:
                return REGION[q], (-1 if n.endswith('_l') else side)
            n = model.bones[n].parent if n in model.bones else None
        return None, 1

    def get(n):
        g, s = region(n)
        if g == 'item' and 'arm' in w:       # 持ち物は太らせず、腕と一緒にずらすだけ
            dx = w['arm'][4]
            return lambda p: p + np.array([s * dx, 0, 0])
        if g not in w:
            return lambda p: p
        cx, cz, sx, sz, dx, y0, sy = (w[g] + (0, 1))[:7]
        return lambda p: np.stack([(p[..., 0] - s * cx) * sx + s * (cx + dx), (p[..., 1] - y0) * sy + y0, (p[..., 2] - cz) * sz + cz], -1)
    return get


class _Loaded:
    """書き出した部品を、下見の描画（render.Mesh）が読める形にした物"""

    def __init__(self, name, build, colors, patterns, face, drop=()):
        js = json.load(open(os.path.join(PART_OUT, name + '.json'), encoding='utf-8'))
        self.order, self.bones, self.tints = [], {}, {}
        HUM = {n: (n, p, v) for n, p, v in __import__('nk.mathx', fromlist=['HUMANOID']).HUMANOID}

        class B:
            pass
        import copy
        base = [dict(name=n, parent=p, pivot=list(v)) for n, p, v in HUM.values()]
        byname = {b['name']: b for b in base}
        for b in js['bones']:
            byname[b['name']] = b
        for n, b in byname.items():
            o = B()
            o.parent, o.pivot, o.rot, o.dyn = b.get('parent'), V(b.get('pivot', [0, 0, 0])), V(b.get('rot', [0, 0, 0])), b.get('dyn')
            self.bones[n] = o
        done = set()
        while len(done) < len(byname):
            for n in byname:
                if n not in done and (self.bones[n].parent is None or self.bones[n].parent in done):
                    self.order.append(n)
                    done.add(n)
        W, H = js['size']
        tri = dict(P=[], N=[], UV=[], two=[], tint=[], bone=[])
        get = warp_fn(build, self)
        from ..mathx import euler
        from ..model import BOX_FACES
        hide = face or {}
        gone = set()
        for n in self.order:
            if self.bones[n].parent in gone or any(fnmatch.fnmatch(n, d) for d in drop):
                gone.add(n)
        for n in self.order:
            if n in gone:
                continue
            b = byname[n]
            if n.startswith('face_') and n != 'face_' + hide.get('mood', 'normal'):
                continue
            f = get(n)
            quads = []
            for c in b.get('cubes', []):
                i = c.get('inflate', 0)
                a, e = V(c['from']) - i, V(c['to']) + i
                R = euler(c['rot']) if 'rot' in c else None
                for fn, uv in c['uv'].items():
                    tl, tr, bl, br = (V(q) for q in BOX_FACES[fn](a, e))
                    q = np.array([tl, bl, br, tr])
                    if R is not None:
                        q = (q - V(c['pivot'])) @ R.T + V(c['pivot'])
                    quads.append((q, [(uv[0], uv[1]), (uv[0], uv[3]), (uv[2], uv[3]), (uv[2], uv[1])], False))
            for me in b.get('mesh', []):
                v = np.array(me['v'])
                for q in me['f']:
                    quads.append((v[q[:4]], [tuple(q[4 + 2 * i:6 + 2 * i]) for i in range(4)], me['two_sided']))
            for q, uv, two in quads:
                q = f(q)
                nr = np.cross(q[1] - q[3], q[2] - q[0])
                L = np.linalg.norm(nr)
                if L < 1e-9:
                    continue
                for t in ((0, 1, 2), (0, 2, 3)):
                    if np.linalg.norm(np.cross(q[t[1]] - q[t[0]], q[t[2]] - q[t[0]])) < 1e-7:
                        continue
                    tri['P'].append(q[list(t)])
                    tri['N'].append([nr / L] * 3)
                    tri['UV'].append([uv[i] for i in t])
                    tri['two'].append(1 if two else 0)
                    tri['tint'].append(None)
                    tri['bone'].append(n)
        self._tri = {k: (np.array(v) if k not in ('tint', 'bone') else v) for k, v in tri.items()}
        for n in self.order:
            self.bones[n].pivot = get(n)(self.bones[n].pivot)
        idx = np.asarray(Image.open(os.path.join(PART_OUT, name + '.png')).convert('RGBA')).copy()
        if face and name.startswith('body/head'):
            from . import people_face
            people_face.stamp_all(idx, name, face)
        self.image = colorize(idx, colors, patterns)
        self.glow = np.zeros_like(self.image)

    def bone_list(self):
        return [(n, self.bones[n].parent, self.bones[n].pivot, self.bones[n].rot) for n in self.order]

    def triangles(self, pose=None, **k):
        return self._tri


def colorize(idx, colors, patterns):
    out = np.zeros(idx.shape, np.uint8)
    T0 = idx[..., 0] / 255.0
    for i in np.unique(idx[..., 1]):
        if i == 0:
            continue
        m = idx[..., 1] == i
        if i < 32:
            n = list(SLOTS)[i - 1]
            r = P.ramp(colors.get(n, SLOTS[n]))
        else:
            d = RAMP_DEF[int(i)]
            if len(d) == 1:
                out[m, :3] = np.round(P.rgb(d[0]) * 255)
                continue
            r = P.ramp(tuple(int(v, 16) for v in d))
            n = None
        t = T0[m]
        col = r(t)
        if n in patterns and patterns[n]:
            p = patterns[n]
            tile = np.array([[ch == '#' for ch in row] for row in PATTERNS[p['p']]])
            on = tile[idx[..., 2][m] & 15, idx[..., 2][m] >> 4]
            if p.get('c') is None:
                col = np.where(on[:, None], r(np.minimum(t + .15, 1)), col)
            else:
                col = np.where(on[:, None], P.ramp(p['c'])(t), col)
        col = np.clip(col * (1 + (idx[..., 3][m, None] - 128.0) / 1000 * 1.6), 0, 1)
        out[m, :3] = np.round(col * 255)
    out[idx[..., 1] > 0, 3] = 255
    return out


# ---- 装い（data/ninkai/ninkai/npc_look/*.json） ------------------------------------
def look_json(name):
    return json.load(open(os.path.join(LOOKS, name + '.json'), encoding='utf-8'))


def _sets():
    return look_json('_sets')


def _expand(opts, sets):
    out = []
    for o in opts:
        w = 1.0
        if isinstance(o, str):
            if '*' in o:
                o, k = o.rsplit('*', 1)
                w = float(k)
            if o.startswith('$'):
                sub = _expand(sets[o[1:]], sets)
                tot = sum(x[1] for x in sub)
                out += [(a, b / tot * w) for a, b in sub]
                continue
        out.append((o, w))
    return out


def _choose(rng, opts, sets):
    e = _expand(opts if isinstance(opts, list) else [opts], sets)
    r = rng.random() * sum(w for _, w in e)
    for o, w in e:
        r -= w
        if r < 0:
            return o
    return e[-1][0]


def _merge(a, b):
    out = dict(a)
    for k, v in b.items():
        if k in ('colors', 'patterns', 'face') and k in out:
            out[k] = {**out[k], **v}
        elif k == 'parts' and k in out and not b.get('replace'):
            out[k] = out[k] + v
        else:
            out[k] = v
    return out


def resolve(name, rng):
    j = look_json(name)
    base = {}
    for inc in j.get('include', []):
        base = _merge(base, resolve(inc, rng))
    j = _merge(base, {k: v for k, v in j.items() if k != 'include'})
    if 'variants' in j:
        vs = j.pop('variants')
        r = rng.random() * sum(v.get('w', 1) for v in vs)
        for v in vs:
            r -= v.get('w', 1)
            if r < 0:
                break
        inc = {}
        for i in v.get('include', []):
            inc = _merge(inc, resolve(i, rng))
        j = _merge(_merge(inc, j) if v.get('under') else _merge(j, inc), {k: x for k, x in v.items() if k not in ('w', 'include', 'under')})
    return j


def compose(name, seed, village=None):
    """役 name と種 seed から一人を決める。village の束（v_…）を差し替え、「役_里」の装いがあればそれを使う"""
    rng, sets = random.Random(f'{name}:{seed}'), dict(_sets())
    village = village or _choose(rng, ['$w_villages'], sets)
    sets.update(sets['villages'].get(village, {}))
    if os.path.exists(os.path.join(LOOKS, f'{name}_{village}.json')):
        name = f'{name}_{village}'
    j = resolve(name, rng)
    look = dict(build=_choose(rng, j.get('build', ['normal']), sets), colors={}, patterns={}, parts=[], face={}, scale=rng.uniform(*j.get('height', [1, 1])), stoop=rng.uniform(*j.get('stoop', [0, 0])), who=j.get('who', 'man'))
    for s, o in j.get('colors', {}).items():
        look['colors'][s] = _choose(rng, o, sets)
    for s, c in list(look['colors'].items()):
        hop = 0
        while isinstance(c, str) and c.startswith('@') and hop < 4:
            c = look['colors'].get(c[1:], '%06X' % SLOTS[c[1:]])
            hop += 1
        look['colors'][s] = c if isinstance(c, int) else int(c.lstrip('#'), 16)
    for s, o in j.get('patterns', {}).items():
        p = _choose(rng, o, sets)
        if p and p != 'none':
            n, _, c = p.partition(':')
            c = look['colors'].get(c[1:], SLOTS.get(c[1:])) if c.startswith('@') else int(c, 16) if c else None
            look['patterns'][s] = dict(p=n, c=c)
    for o in j.get('parts', []):
        c = _choose(rng, o, sets)
        if c and c != 'none':
            look['parts'] += c.split('+')
    for g, o in j.get('face', {}).items():
        if g == 'marks':
            look['face']['marks'] = [m for m in (_choose(rng, q, sets) for q in o) if m != 'none']
            look['face']['marks'] = [x for m in look['face']['marks'] for x in m.split('+')]
        elif g == 'place':
            look['face'][g] = tuple(int(q) for q in _choose(rng, o, sets).split(','))
        else:
            look['face'][g] = _choose(rng, o, sets)
    look['parts'] = _tidy(look['parts'])
    return look


def _tidy(parts):
    """被り物と面は後から選ばれた1つだけ。天蓋の下に面や襟巻は着けない（NpcLooks.tidy と同じ）"""
    for g in ('head/', 'mask/'):
        k = [p for p in parts if p.startswith(g)]
        parts = [p for p in parts if not p.startswith(g) or p == k[-1]]
    return [p for p in parts if not p.startswith(('mask/', 'neck/'))] if 'head/tengai' in parts else parts


BODY = {'body/head': None, 'body/torso': 'torso', 'body/arms': 'arms', 'body/hands': 'hands', 'body/legs': 'legs', 'body/feet': 'feet'}


def look_parts(look):
    meta = json.load(open(os.path.join(META, 'parts.json'), encoding='utf-8'))
    cov = set()
    for p in look['parts']:
        cov |= set(meta[p]['covers'])
    return [b for b, r in BODY.items() if r not in cov and b in meta] + look['parts']


def look_meshes(look, mood='normal'):
    from ..render import Mesh
    meta = json.load(open(os.path.join(META, 'parts.json'), encoding='utf-8'))
    drop = {d for p in look['parts'] for d in meta[p].get('drop', [])}
    ms = [Mesh(_Loaded(p, look['build'], look['colors'], look['patterns'], dict(look['face'], mood=mood), drop)) for p in look_parts(look)]
    return [m for m in ms if len(m.bi)]


def person(look, pose=None, cam=None, size=(300, 400), mood='normal', **k):
    from ..render import Cam, render
    s = look.get('scale', 1)
    M = np.diag([s, s, s, 1.0])
    return render([(m, pose, M) for m in look_meshes(look, mood)], cam or Cam(22, 7, 62, (0, 17.5, 0), 36), size, **k)


def pose_of(clip, t=0):
    """nk_anims/player のクリップから下見用の姿勢を取る"""
    from .. import anim
    return anim.pose_at(json.load(open(os.path.join(ASSETS, 'nk_anims/player', clip + '.json'), encoding='utf-8')), t)


def sheet(name, n, path, cols=6, yaw=22, close=False, village=None, pose=None, seed0=0, size=None, dark=1.0):
    from ..render import Cam, grid, label
    ims = []
    names = name.split(',')
    for i in range(n):
        name = names[i * len(names) // n]
        lk = compose(name, seed0 + i, village)
        s = lk['scale']
        cam = Cam(yaw, 3, 40, (0, 27 * s, 0), 30) if close else Cam(yaw, 7, 66 * max(1, s), (0, 18 * s, 0), 36)
        ims.append(label(person(lk, pose, cam, size or ((280, 280) if close else (260, 380)), dark=dark), f'{name}#{seed0 + i} {lk["build"]}'))
    return grid(ims, cols, path)


def main(args):
    load_content()
    if args[:1] in (['--sheet'], ['--close']):
        path, name, n = args[1], args[2], int(args[3]) if len(args) > 3 else 12
        sheet(name, n, path, close=args[0] == '--close', seed0=int(args[4]) if len(args) > 4 else 0)
        return
    names = [n for n in PARTS if not args or any(n.startswith(a) for a in args)]
    infos = {n: build_part(n) for n in names}
    write_meta(infos)
    if not args or any(a.startswith('face') or a.startswith('body') for a in args):
        from . import people_face
        people_face.export()
