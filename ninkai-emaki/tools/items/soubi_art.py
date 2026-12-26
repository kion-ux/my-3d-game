"""装備の 32×32 の絵。立体の模型(tools/nk/content/soubi*.py)を撮り、画素の絵に起こす。
python3 tools/items/soubi_art.py [名の頭…] [--sheet 出力.png]

染められる品は2枚に分ける: <名>.png=染める所(灰)、<名>_ue.png=その上に重なる染まらない所。"""
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(1, os.path.dirname(HERE))
import sprite  # noqa: E402
from nk.content import soubi_kit as kit  # noqa: E402
from nk.paint import flat  # noqa: E402
from nk.render import Cam, Mesh, render  # noqa: E402

kit.ICON = True
N = 30
DYED = {'shinobi': 'cloth', 'kurogane': 'ito'}
# 名の終わり: (向き, 見下ろし, 外す骨の頭, 寄せ)
VIEW = {'tengu_men': (42, 4), 'karasu_men': (38, 6), '_men': (24, 5), 'amigasa': (20, 4), 'sandogasa': (20, 6), 'zukin': (28, 8), 'hood': (32, 12), 'kabuto': (30, 8), 'jounin_hachigane': (28, 12), 'hachigane': (10, 5), 'top': (24, 8), 'doumaru': (26, 8), 'jinbaori': (24, 8), 'haori': (204, 8), 'hakama': (28, 8), 'haidate': (28, 8), 'tabi': (38, 18), 'suneate': (38, 16)}
DROP = {'jounin_hachigane': ('tail_',), 'shinobi_hood': ('tail_',), 'okina_men': ('hige',)}


def both(bone, rot, pos=(0, 0, 0)):
    """左右の骨を鏡写しに"""
    return {bone + '_r': dict(rot=rot, pos=pos), bone + '_l': dict(rot=(rot[0], -rot[1], -rot[2]), pos=(-pos[0], pos[1], pos[2]))}


ARMS, LEGS, FEET = both('arm', (0, 0, 13)), both('leg', (0, 0, 6), (.7, 0, 0)), both('leg', (0, -12, 0), (1.9, 0, 0))
POSE = {'jounin_hachigane': None, 'hachigane': {'hashi_a_1': dict(rot=(0, 0, 34)), 'hashi_b_1': dict(rot=(0, 0, -30))}, 'top': ARMS, 'doumaru': ARMS, 'jinbaori': ARMS, 'haori': ARMS, 'hakama': LEGS, 'haidate': LEGS, 'tabi': FEET, 'suneate': FEET}
# かぶり物の中は暗く落とす
FACE = ('shinobi_hood', 'kusari_hood', 'kurogane_kabuto', 'yamaoka_zukin')


def yami(k):
    k.m['head'].box((-3.9, 24.6, -3.8), (3.9, 31.5, 3.8), flat((0x050409, 0x0A0810, 0x15121C)), name='yami')


GAIN = {'karasu_men': 1.28, 'yamaoka_zukin': 1.4, 'kitsune_men': .94}


def shot(me, cam, tints, pose):
    out = []
    for v in (0.0, 1.0):
        b = np.full(3, v)
        out.append(np.asarray(render([(me, pose)], cam, (N * 8, N * 8), ss=1, ground=False, bg=(b, b), tints=tints), float) / 255)
    a = 1 - (out[1] - out[0]).mean(-1)
    return out[0], np.where(a > .5, 1.0, 0.0)


def box(x):
    return x.reshape(N, 8, N, 8, *x.shape[2:]).mean((1, 3))


def crisp(c, a, gain=1.0):
    """縮めて鈍った色を締め、色数を減らす"""
    m = a > .5
    if not m.any():
        return c
    c = np.clip(c * gain + (gain - 1) * .06, 0, 1)
    lum = c @ np.array([.3, .59, .11])
    mid = lum[m].mean()
    k = (mid + (lum - mid) * 1.30 + .03) / np.maximum(lum, .02)
    c = np.clip(c * k[..., None], 0, 1)
    g = c @ np.array([.3, .59, .11])
    c = np.clip(g[..., None] + (c - g[..., None]) * 1.18, 0, 1)
    px = Image.fromarray((c[m][None] * 255).astype(np.uint8)).quantize(18, Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).convert('RGB')
    c = c.copy()
    c[m] = np.asarray(px, float)[0] / 255
    return c


def icon(name, view=None, pose=None):
    m = kit.build(name, yami if name in FACE else None)
    drop = DROP.get(name)
    if drop:
        for n in m.order:
            if n.startswith(drop):
                for e in m.bones[n].elems:
                    for p in e.patches:
                        p.hidden = True
    if name.endswith('_men'):
        for e in m.elems():
            if e.name in ('himo', 'musubi', 'suzu') or e.name.startswith('fusa'):
                for q in e.patches:
                    q.hidden = True
    me = Mesh(m)
    pose = pose or next((v for k, v in POSE.items() if name.endswith(k) or name.startswith(k + '_')), None)
    yaw, pitch = view or next((v for k, v in VIEW.items() if name.endswith(k) or name.startswith(k + '_')), (28, 10))
    P = me.posed(pose)[0].reshape(-1, 3)
    cam = Cam(yaw, pitch, 400, (0, 0, 0), 8)
    eye, r, u, f = cam.basis()
    x, y = P @ r, P @ u
    cx, cy, half = (x.min() + x.max()) / 2, (y.min() + y.max()) / 2, max(x.max() - x.min(), y.max() - y.min()) / 2 * 1.01
    cam = Cam(yaw, pitch, half / np.tan(np.radians(4)), r * cx + u * cy, 8)
    slot = next((v for k, v in DYED.items() if name.startswith(k)), None)
    white, a = shot(me, cam, {slot: 0xFFFFFF} if slot else None, pose)
    al = box(a)
    solid = al > .46

    rgb = box(white) / np.maximum(al, .05)[..., None]
    if not slot:
        return [(name, compose(crisp(rgb, solid, GAIN.get(name, 1.0)), solid))]
    black, _ = shot(me, cam, {slot: 0x000000}, pose)
    dye = box((white - black).max(-1) > .02)
    is_dye = solid & (dye / np.maximum(al, .05) > .5)
    full = compose(crisp(rgb, solid, GAIN.get(name, 1.0)), solid)
    # 縁の暗い線は、内側が染まる所なら染まる側へ
    A = np.zeros((32, 32), bool)
    A[1:31, 1:31] = is_dye
    S = np.zeros((32, 32), bool)
    S[1:31, 1:31] = solid
    near = np.zeros((32, 32), int)
    for ax, d in ((0, 1), (0, -1), (1, 1), (1, -1)):
        near += np.where(np.roll(A, d, ax), 1, 0) - np.where(np.roll(S & ~A, d, ax), 1, 0)
    A |= ~S & (near > 0)
    im = np.asarray(full).copy()
    base, top = im.copy(), im.copy()
    g = im[..., :3].astype(float) @ np.array([.3, .59, .11])
    base[..., :3] = np.where(A[..., None], np.stack([g * .97, g * .98, g * 1.03], -1).clip(0, 255), 0).astype(np.uint8)
    base[~A] = 0
    top[A] = 0
    return [(name, Image.fromarray(base)), (name + '_ue', Image.fromarray(top))]


def compose(c, solid):
    s = sprite.Spr() if hasattr(sprite, 'Spr') else blank()
    s.rgb = np.zeros((32, 32, 3))
    s.a = np.zeros((32, 32))
    s.rgb[1:31, 1:31] = c * solid[..., None]
    s.a[1:31, 1:31] = solid
    # 左上の縁に光
    a = s.a > .5
    rim = a & ~(np.roll(a, 1, 0) & np.roll(a, 1, 1))
    s.rgb = np.where(rim[..., None], np.clip(s.rgb * 1.14 + .035, 0, 1), s.rgb)
    s.edge()
    return s.image()


def blank():
    for v in vars(sprite).values():
        if isinstance(v, type) and hasattr(v, 'edge'):
            o = v.__new__(v)
            return o


def colored(parts, tint):
    if len(parts) == 1:
        return parts[0][1]
    b = np.asarray(parts[0][1], float).copy()
    b[..., :3] *= np.array(tint) / 255
    b = Image.fromarray(b.clip(0, 255).astype(np.uint8))
    b.alpha_composite(parts[1][1])
    return b


# 面の枠の、空の時の影絵
WAKU = """
................
..#..........#..
..##........##..
..###.####.###..
..############..
...##########...
...##########...
...#..####..#...
...##..##..##...
...##########...
....########....
....###..###....
.....######.....
......####......
.......##.......
................"""


def waku():
    im = np.zeros((16, 16, 4), np.uint8)
    for y, r in enumerate(WAKU.strip('\n').split('\n')):
        for x, ch in enumerate(r):
            if ch == '#':
                im[y, x] = (62, 62, 62, 120)
    Image.fromarray(im).save(os.path.join(os.path.dirname(os.path.dirname(sprite.OUT)), 'textures/gui/slot_kaburi.png'))


if __name__ == '__main__':
    a = sys.argv[1:]
    waku()
    out = None
    if '--sheet' in a:
        i = a.index('--sheet')
        out = a[i + 1]
        del a[i:i + 2]
    kit.load()
    ims = []
    for n in kit.ITEMS:
        if a and not any(n.startswith(x) for x in a) or kit.ITEMS[n].get('icon') is False:
            continue
        parts = icon(n, kit.ITEMS[n].get('view'))
        for q, im in parts:
            im.save(os.path.join(sprite.OUT, q + '.png'), optimize=True)
        ims.append((n, colored(parts, (0x5A, 0x6E, 0x9E) if n.startswith('shinobi') else (0x3E, 0x84, 0x63))))
    if out:
        sprite.sheet(ims, out, cols=8, k=5)
    print(f'[soubi] 絵 {len(ims)} 枚')
