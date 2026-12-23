"""見本モデル用の小さな道具。箱と板を積み、面ごとに絵を描いて1枚の画像に詰め、FORMATS.md §4 の JSON を書く。
（本番のモデルは tools/nk/ の骨格ツールで作る。ここはエンジンの動作確認のための最小限）"""
import json, math, os
import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../..'))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/ninkai')
D = 2  # 1px あたりのテクセル数


def hexs(*cs):
    return [((c >> 16) & 255, (c >> 8) & 255, c & 255) for c in cs]


def rng(seed):
    return np.random.default_rng(abs(hash(seed)) % (2 ** 32) if not isinstance(seed, int) else seed)


def smooth_noise(w, h, sx, sy, r):
    """粗い格子を滑らかに引き伸ばした雑音 0..1"""
    gw, gh = max(2, int(math.ceil(w / sx)) + 1), max(2, int(math.ceil(h / sy)) + 1)
    g = r.random((gh, gw))
    x, y = np.arange(w) / sx, np.arange(h) / sy
    xi, yi = np.minimum(x.astype(int), gw - 2), np.minimum(y.astype(int), gh - 2)
    fx, fy = np.clip(x - xi, 0, 1), np.clip(y - yi, 0, 1)
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = g[yi][:, xi] * (1 - fx) + g[yi][:, xi + 1] * fx
    b = g[yi + 1][:, xi] * (1 - fx) + g[yi + 1][:, xi + 1] * fx
    return a * (1 - fy)[:, None] + b * fy[:, None]


FACE_LIGHT = {'u': 0.80, 'n': 0.72, 's': 0.66, 'e': 0.68, 'w': 0.72, 'd': 0.40}


def ramp_image(v, ramp, alpha=255):
    idx = np.clip((v * len(ramp)).astype(int), 0, len(ramp) - 1)
    out = np.zeros(v.shape + (4,), np.uint8)
    out[..., :3] = np.array(ramp, np.uint8)[idx]
    out[..., 3] = alpha
    return out


def edges(v, light=0.12, dark=0.16):
    """上と左に明線、下と右に接触影"""
    h, w = v.shape
    if h > 2:
        v[0] += light
        v[-1] -= dark
    if w > 3:
        v[:, 0] += light * 0.5
        v[:, -1] -= dark * 0.6
    return v


class Mat:
    """面を塗る関数 (面名, 幅, 高さ, 乱数, 大きさpx) → RGBA"""

    def __init__(self, fn, tint=None, translucent=False):
        self.fn, self.tint, self.translucent = fn, tint, translucent


def fur(ramp, tip=None, tip_from=1.1, stroke=5, belly=None, gradient=0.22):
    """毛並み。下へ流れる毛束を面として重ねる。tip は面の下側から混ざる別の色階調"""
    def paint(face, w, h, r, size):
        v = np.full((h, w), FACE_LIGHT[face])
        v += (0.5 - np.linspace(0, 1, h))[:, None] * gradient if face not in 'ud' else 0
        clump = np.zeros((h, w))
        n = max(2, w * h // 14)
        for _ in range(n):  # 1房 = 斜めに流れる細い三日月
            x, y, l, s = r.integers(0, w), r.integers(-2, h), r.integers(3, stroke + 2), r.choice([-1, 0, 0, 1])
            lift = r.uniform(-0.10, 0.12)
            for k in range(l):
                px = x + (s if k > l // 2 else 0)
                if 0 <= px < w and 0 <= y + k < h:
                    clump[y + k, px] = lift * (1 - k / l * 0.4)
                    if px + 1 < w and k < l - 1:
                        clump[y + k, px + 1] = lift * 0.5
        v = v + clump * 0.8
        img = ramp_image(v, ramp)
        if tip is not None and face not in 'ud':
            other = ramp_image(v + 0.05, tip)
            cut = h * tip_from + smooth_noise(w, 1, 3, 1, r)[0] * 3 - 1.5
            m = np.arange(h)[:, None] >= cut[None, :]
            img[m] = other[m]
        if belly is not None and face == 'd':
            img = ramp_image(v + 0.35, belly)
        return img
    return Mat(paint)


def cloth(ramp, fold=4.0, tint=None, band=None):
    def paint(face, w, h, r, size):
        v = np.full((h, w), FACE_LIGHT[face])
        folds = smooth_noise(w, h, fold * 0.7, fold * 6, r)
        v += (folds - 0.5) * 0.34 - (np.linspace(-.08, .14, h)[:, None] if face not in 'ud' else 0)
        weave = ((np.arange(w)[None, :] + np.arange(h)[:, None]) % 4 == 0) * 0.035
        v = edges(v + weave, 0.10, 0.16)
        img = ramp_image(v, ramp)
        if band is not None and h > 6 and face in 'nsew':
            img[h - 3:h - 1] = ramp_image(v[h - 3:h - 1], band)
        return img
    return Mat(paint, tint)


def metal(ramp, streak=0.35):
    def paint(face, w, h, r, size):
        x = np.linspace(0, 1, w)[None, :] + np.linspace(0, 0.6, h)[:, None]
        v = FACE_LIGHT[face] * 0.75 + 0.1 + np.maximum(0, np.cos((x - 0.42) * 7.0)) ** 5 * streak
        v = v + (smooth_noise(w, h, 5, 1.2, r) - 0.5) * 0.10
        return ramp_image(edges(np.broadcast_to(v, (h, w)).copy(), 0.22, 0.22), ramp)
    return Mat(paint)


def wood(ramp):
    def paint(face, w, h, r, size):
        along = h >= w
        a, b = (w, h) if along else (h, w)
        g = smooth_noise(a, b, 1.6, 9, r)
        v = FACE_LIGHT[face] + (g - 0.5) * 0.36
        return ramp_image(edges(v if along else v.T, 0.12, 0.18), ramp)
    return Mat(paint)


def flat(ramp, noise=0.08):
    def paint(face, w, h, r, size):
        v = FACE_LIGHT[face] + (smooth_noise(w, h, 3, 3, r) - 0.5) * noise
        return ramp_image(edges(v, 0.12, 0.16), ramp)
    return Mat(paint)


def custom(base, decorate, tint=None, translucent=False):
    """base で塗ってから decorate(face, img) で描き足す"""
    def paint(face, w, h, r, size):
        img = base.fn(face, w, h, r, size)
        got = decorate(face, img)
        return img if got is None else got
    return Mat(paint, tint or base.tint, translucent)


# 基本の階調（影は青紫、明部は黄へ寄せる）
SUMI = hexs(0x111018, 0x1A1922, 0x24232D, 0x32313C, 0x46434F, 0x5E5A66)
WASHI = hexs(0x8F7F72, 0xB4A287, 0xD0BF9E, 0xE6D9BB, 0xF3EAD2, 0xFDF8E8)
SHU = hexs(0x551420, 0x7A1E1C, 0x9E2A22, 0xC23A2C, 0xDB5A3E, 0xEE8A62)
KIN = hexs(0x4E351F, 0x7A5522, 0xA27632, 0xC79A45, 0xE2BD63, 0xF7E5A2)
AI = hexs(0x10162F, 0x172148, 0x1F2F5C, 0x2B4274, 0x44619A, 0x6E8CC0)
TETSU = hexs(0x1E2130, 0x2F3442, 0x474D5B, 0x656D7A, 0x8D96A2, 0xC4CCD2)
KI = hexs(0x2A1920, 0x412A1E, 0x5F3E28, 0x7E5636, 0xA0744A, 0xC49A68)
KAWA = hexs(0x2C1A1E, 0x452A1C, 0x643F25, 0x855832, 0xA97747, 0xC99C68)
HOTAI = hexs(0x6E6868, 0x958B7A, 0xB7AC94, 0xD2C8AF, 0xE6DEC9, 0xF6F1E2)
KITSUNE = hexs(0x5A2420, 0x8A3A20, 0xB65324, 0xD9742E, 0xEE9A48, 0xFBC67E)
SHIRO = hexs(0x7C7484, 0xA8A0A4, 0xCFC6BE, 0xE9E1D3, 0xF8F2E6, 0xFFFDF6)


class Model:
    def __init__(self, path, size=128, glow=False, **extra):
        self.path, self.size, self.extra = path, size, extra
        self.bones, self.order, self.islands = {}, [], []
        self.locators, self.colliders = {}, []
        self.want_glow = glow

    def bone(self, name, parent, pivot, rot=None, dyn=None):
        b = {'name': name}
        if parent:
            b['parent'] = parent
        b['pivot'] = list(pivot)
        if rot:
            b['rot'] = list(rot)
        b['cubes'], b['mesh'] = [], []
        if dyn:
            b['dyn'] = dyn
        self.bones[name] = b
        self.order.append(name)
        return name

    def cube(self, bone, frm, to, mat, faces='nsewud', rot=None, pivot=None, inflate=0, glow=None, faces_mat=None, density=D):
        """faces_mat: {'n': Mat} で面ごとに塗りを変える。glow: {'n': fn(img)->RGBA} 発光の絵"""
        c = {'from': [round(v, 4) for v in frm], 'to': [round(v, 4) for v in to]}
        if inflate:
            c['inflate'] = inflate
        if rot:
            c['rot'], c['pivot'] = list(rot), list(pivot or [(a + b) / 2 for a, b in zip(frm, to)])
        if mat.tint:
            c['tint'] = mat.tint
        if mat.translucent:
            c['translucent'] = True
        c['uv'] = {}
        dx, dy, dz = (to[i] - frm[i] for i in range(3))
        dims = {'n': (dx, dy), 's': (dx, dy), 'e': (dz, dy), 'w': (dz, dy), 'u': (dx, dz), 'd': (dx, dz)}
        n = len(self.islands)
        for f in faces:
            w, h = (max(1, round(v * density)) for v in dims[f])
            m = (faces_mat or {}).get(f, mat)
            img = m.fn(f, w, h, rng(n * 7919 + ord(f)), dims[f])
            g = glow[f](img) if glow and f in glow else None
            self.islands.append((c['uv'], f, img, g, None))
        self.bones[bone]['cubes'].append(c)
        return c

    def mesh(self, bone, verts, quads, img, two_sided=True, smooth=False, tint=None, glow=None, translucent=False):
        """quads: [(i0,i1,i2,i3, [(u,v)×4 を 0..1 で])]。img を全体に貼る"""
        m = {'v': [[round(c, 4) for c in v] for v in verts], 'f': [], 'smooth': smooth, 'two_sided': two_sided}
        if tint:
            m['tint'] = tint
        if translucent:
            m['translucent'] = True
        self.islands.append((m, quads, img, glow(img) if glow else None, 'mesh'))
        self.bones[bone]['mesh'].append(m)

    def save(self):
        atlas = np.zeros((self.size, self.size, 4), np.uint8)
        glow = np.zeros_like(atlas)
        x = y = shelf = 0
        order = sorted(range(len(self.islands)), key=lambda i: -self.islands[i][2].shape[0])
        for i in order:
            island = self.islands[i]
            img, g = island[2], island[3]
            h, w = img.shape[:2]
            if x + w > self.size:
                x, y, shelf = 0, y + shelf + 1, 0
            if y + h > self.size:
                raise SystemExit(f'{self.path}: {self.size}px の画像に入りきらない')
            atlas[y:y + h, x:x + w] = img
            if g is not None:
                glow[y:y + h, x:x + w] = g
            if island[4] == 'mesh':
                m, quads = island[0], island[1]
                for q in quads:
                    m['f'].append(list(q[:4]) + [round(c, 3) for u, v in q[4] for c in (x + u * w, y + v * h)])
            else:
                island[0][island[1]] = [x, y, x + w, y + h]
            x += w + 1
            shelf = max(shelf, h)
        name = self.path
        tex = f'{ASSETS}/textures/nk/{name}.png'
        os.makedirs(os.path.dirname(tex), exist_ok=True)
        Image.fromarray(atlas).save(tex)
        out = dict(self.extra)
        if self.want_glow:
            Image.fromarray(glow).save(tex.replace('.png', '_glow.png'))
            out['glow'] = f'textures/nk/{name}_glow.png'
        out['size'] = [self.size, self.size]
        out['bones'] = []
        for n in self.order:
            b = dict(self.bones[n])
            for k in ('cubes', 'mesh'):
                if not b[k]:
                    del b[k]
            out['bones'].append(b)
        if self.locators:
            out['locators'] = self.locators
        if self.colliders:
            out['colliders'] = self.colliders
        write(f'{ASSETS}/nk_models/{name}.json', out)
        cubes = sum(len(b['cubes']) for b in self.bones.values())
        print(f'{name}: 骨{len(self.order)} 箱{cubes} 画像使用 {y + shelf}/{self.size}')


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, separators=(',', ':'))


def clip(path, length, bones, loop='once', mask='full', fade=(2, 4), events=None, **extra):
    d = {'length': length, 'loop': loop, 'mask': mask, 'fade': list(fade), 'bones': bones}
    if events:
        d['events'] = events
    d.update(extra)
    write(f'{ASSETS}/nk_anims/{path}.json', d)


def wave(length, amp, phase=0.0, base=(0, 0, 0), n=8, harmonic=None):
    """1周期の滑らかなループのキー列。amp は (x,y,z) の振幅、phase は 0..1"""
    keys = []
    for i in range(n + 1):
        a = 2 * math.pi * (i / n + phase)
        v = [base[k] + amp[k] * math.sin(a) + (harmonic[k] * math.sin(2 * a) if harmonic else 0) for k in range(3)]
        keys.append([round(length * i / n, 3)] + [round(c, 3) for c in v] + ['smooth'])
    return keys
