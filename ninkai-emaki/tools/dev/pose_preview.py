#!/usr/bin/env python3
"""動きの下見。バニラの箱の体（肘・膝・腰は実機の PartBend と同じ曲がり方）で、クライアントを起動せずに三人称と一人称を並べて描く。

    python3 tools/dev/pose_preview.py 出力.png 名前[:t,t,…] [名前…] [--yaw 35] [--yaw2 125] [--slim] [--no-fp] [--w 260] [--item kanasaibou]
        1クリップ = 1段。段の中は 三人称(yaw) → 三人称(yaw2) → 一人称 の順に、時刻ごとに並ぶ
    python3 tools/dev/pose_preview.py --strip 出力.png 名前 [名前…] [--n 12]      等間隔の連続写真（1名前 = 三人称1段）
名前はクリップ名(cast_palm)。tools/nk/content の書きかけをそのまま読む（書き出し不要）。
一人称の薄い枠は画面の中央1/3。ここを3tickより長く腕でふさがないこと。最終確認は必ず実機で。
"""
import argparse
import importlib
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.join(ROOT, 'tools'))
from nk import render as R                                  # noqa: E402
from nk.anim import _track, pose_at, sample                  # noqa: E402
from nk.mathx import HUMANOID, euler, norm, skeleton         # noqa: E402

SKIN = os.path.join(ROOT, 'src/dev/resources/assets/minecraft/textures/entity/player/wide/zuri.png')
BONES = [(n, p, v, (0, 0, 0)) for n, p, v in HUMANOID]


def _bend(P, j, above, below, q):
    """PartBend#apply（+Y上）。j=関節 q=関節より先の回転3x3"""
    from nk.anim import slerp_m
    out = P.copy()
    d = j[1] - P[:, 1]
    lo = d >= below
    out[lo] = (P[lo] - j) @ q.T + j
    for i in np.where((d > -above) & ~lo)[0]:
        t = (d[i] + above) / (above + below)
        r = slerp_m(np.eye(3), q, t * t * (3 - 2 * t))
        out[i] = r @ [P[i, 0] - j[0], 0, P[i, 2] - j[2]] + j + [0, (1 - t) ** 2 * above, 0] + t * t * below * (q @ [0, -1.0, 0])
    return out


def _box(a, b, uv, grow=0.0, cuts=()):
    """バニラの箱。uv=(u,v) は左上、三角形の列 (P, UV) を返す。cuts=側面を切る高さ"""
    (x0, y0, z0), (x1, y1, z1) = a, b
    w, h, d = x1 - x0, y1 - y0, z1 - z0
    u, v = uv
    ys = sorted({y0, y1, *[c for c in cuts if y0 < c < y1]}, reverse=True)
    q = []
    for fx, fu, fw in ((lambda k: (x1, z1 + (z0 - z1) * k), u, d), (lambda k: (x1 + (x0 - x1) * k, z0), u + d, w), (lambda k: (x0, z0 + (z1 - z0) * k), u + d + w, d), (lambda k: (x0 + (x1 - x0) * k, z1), u + 2 * d + w, w)):
        for t, m in zip(ys, ys[1:]):
            c = [(k, y) for k, y in ((0, t), (0, m), (1, m), (1, t))]
            q.append(([(fx(k)[0], y, fx(k)[1]) for k, y in c], [(fu + fw * k, v + d + (y1 - y)) for k, y in c]))
    q.append(([(x1, y1, z1), (x1, y1, z0), (x0, y1, z0), (x0, y1, z1)], [(u + d, v), (u + d, v + d), (u + d + w, v + d), (u + d + w, v)]))
    q.append(([(x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (x0, y0, z0)], [(u + d + w, v + d), (u + d + w, v), (u + d + 2 * w, v), (u + d + 2 * w, v + d)]))
    P, U = [], []
    m = (np.array(a, float) + b) / 2
    s = (np.array([w, h, d]) + 2 * grow) / [w, h, d]
    for p, t in q:
        p = (np.array(p, float) - m) * s + m
        for i in ((0, 1, 2), (0, 2, 3)):
            P.append(p[list(i)])
            U.append(np.array(t, float)[list(i)])
    return np.array(P), np.array(U)


class Player:
    """render() に渡せる、バニラの体"""

    def __init__(self, skin=SKIN, slim=False):
        im = np.asarray(Image.open(skin).convert('RGBA'), float) / 255
        self.tex, self.glow = im, np.zeros_like(im)
        aw = 3 if slim else 4
        rng = lambda j: [j + k for k in (-2.4, -1.8, -1.2, -.6, 0, .6, 1.2, 1.8, 2.4)]
        self.parts, P, U = [], [], []
        for name, a, b, uv, ov, cuts in (
                ('head', (-4, 24, -4), (4, 32, 4), (0, 0), (32, 0), ()), ('chest', (-4, 12, -2), (4, 24, 2), (16, 16), (16, 32), rng(18)),
                ('arm_r', (4, 12, -2), (4 + aw, 24, 2), (40, 16), (40, 32), rng(18)), ('arm_l', (-4 - aw, 12, -2), (-4, 24, 2), (32, 48), (48, 48), rng(18)),
                ('leg_r', (-.1, 0, -2), (3.9, 12, 2), (0, 16), (0, 32), rng(6)), ('leg_l', (-3.9, 0, -2), (.1, 12, 2), (16, 48), (0, 48), rng(6))):
            for uvi, g in ((uv, 0), (ov, .5 if name == 'head' else .25)):
                p, u = _box(a, b, uvi, g, cuts)
                self.parts.append((name, sum(map(len, P)), len(p)))
                P.append(p)
                U.append(u)
        self.P = np.concatenate(P)
        self.t = {'UV': np.concatenate(U), 'two': np.zeros(len(self.P), np.int8)}

    def tint(self, _):
        return np.ones((len(self.P), 3))

    def posed(self, pose):
        M = skeleton(BONES, pose)
        out = self.P.copy()
        ch = {'chest': ('torso', (0, 18, 0), 2.2, 2.2), 'arm_r': ('forearm_r', (6, 18, 0), 1.6, 1.2), 'arm_l': ('forearm_l', (-6, 18, 0), 1.6, 1.2), 'leg_r': ('shin_r', (1.9, 6, 0), 1.7, 1.7), 'leg_l': ('shin_l', (-1.9, 6, 0), 1.7, 1.7)}
        for n, i, k in self.parts:
            p = self.P[i:i + k].reshape(-1, 3)
            if n in ch:
                c, j, a, b = ch[n]
                A, B = (norm(M[x][:3, :3].T).T for x in (n, c))
                p = _bend(p, np.array(j, float), a, b, A.T @ B)
            out[i:i + k] = (p @ M[n][:3, :3].T + M[n][:3, 3]).reshape(-1, 3, 3)
        N = norm(np.cross(out[:, 1] - out[:, 0], out[:, 2] - out[:, 0]))
        return out, np.repeat(N[:, None], 3, 1), M


class ViewArm:
    """一人称の腕。原点=手首 -Y=腕の先"""

    def __init__(self, side, skin=SKIN):
        im = np.asarray(Image.open(skin).convert('RGBA'), float) / 255
        self.tex, self.glow = im, np.zeros_like(im)
        P, U = [], []
        for uv, g in (((40, 16) if side == 'r' else (32, 48), 0), ((40, 32) if side == 'r' else (48, 48), .25)):
            p, u = _box((-2, -3, -2), (2, 9, 2), uv, g, range(-3, 9))
            k = p[..., 1] > 0
            p[..., 1] = np.where(k, p[..., 1] * 1.9, p[..., 1])
            P.append(p)
            U.append(u)
        self.P = np.concatenate(P)
        self.t = {'UV': np.concatenate(U), 'two': np.zeros(len(self.P), np.int8)}
        self.m = np.eye(4)

    def tint(self, _):
        return np.ones((len(self.P), 3))

    def posed(self, _):
        out = self.P @ self.m[:3, :3].T + self.m[:3, 3]
        N = norm(np.cross(out[:, 1] - out[:, 0], out[:, 2] - out[:, 0]))
        return out, np.repeat(N[:, None], 3, 1), {}


VIEW = {s: ViewArm(s) for s in 'rl'}


class Held:
    """手に持った品（nk.wield の得物）。tools/items/hiden_models の関数名で選ぶ"""

    def __init__(self, name='oofude', show='4'):
        self.name = name
        sys.path.insert(0, os.path.join(ROOT, 'tools/items'))
        import hiden_models
        import buki_models
        import models
        m = (getattr(hiden_models, name, None) or getattr(buki_models, name, None) or models.ITEMS[name])()
        m.finish(verbose=False)
        self.me, off = R.Mesh(m), set()
        for b in m.order:
            if (b[-3:-1] == '_s' and b[-1].isdigit() and b[-1] != show) or m.bones[b].parent in off:
                off.add(b)
        self.me.P[np.isin(np.array(self.me.names)[self.me.bi], list(off))] = 0
        self.tex, self.glow, self.t = self.me.tex, self.me.glow, self.me.t
        self.m = np.eye(4)
        self.base = self.me.posed(None)

    def tint(self, x):
        return self.me.tint(x)

    def posed(self, _):
        P, N = self.base[0], self.base[1]
        return P @ self.m[:3, :3].T + self.m[:3, 3], N @ self.m[:3, :3].T, {}


HELD = {}


def held(c, item=None):
    n = item or getattr(c, 'item', 'oofude') if getattr(c, 'wield', False) else None
    if n and n not in HELD:
        HELD[n] = Held(n)
    return HELD.get(n)


def first_person(js, t, size, guide=True, hold=None):
    fp = js.get('fp', {})
    items = []
    if hold and 'r' in fp:
        from nk.wield import eye_parts
        hold.m, L, _ = eye_parts(js, t, sample, _track, *([4.4] if hold.name in ('katana', 'ninjatou') else []))
        items.append(hold)
        if L is not None:
            a = ViewArm.__new__(ViewArm)
            a.__dict__.update(VIEW['l'].__dict__)
            a.m = L
            items.append(a)
    for s in 'rl':
        h = fp.get(s)
        if not h:
            continue
        p, r = sample(_track(h['pos']), t, js['loop'] == 'loop'), sample(_track(h['rot']), t, js['loop'] == 'loop')
        a = ViewArm.__new__(ViewArm)
        a.__dict__.update(VIEW[s].__dict__)
        a.m = np.eye(4)
        a.m[:3, :3], a.m[:3, 3] = euler(r), p
        items.append(a)
    cam = sample(_track(fp['cam']['rot']), t, js['loop'] == 'loop') if 'rot' in fp.get('cam', {}) else (0, 0, 0)
    im = R.fp_render(items, size, 70, (0, 0, 0), 2, (R.rgb(0xB9CCE8), R.rgb(0xB9CCE8))) if items else Image.new('RGB', size, (185, 204, 232))
    if not guide:
        return im
    d = ImageDraw.Draw(im)
    w, h = size
    y = h / 2 + np.tan(np.radians(cam[0])) * (h / 2 / np.tan(np.radians(35)))
    k = np.tan(np.radians(cam[2])) * w / 2
    d.line([(0, y - k), (w, y + k)], fill=(90, 130, 90))
    d.rectangle([w / 3, h / 3, w * 2 / 3, h * 2 / 3], outline=(150, 165, 200))
    d.line([(w / 2 - 4, h / 2), (w / 2 + 4, h / 2)], fill=(30, 30, 30))
    return im


def check(name, js):
    """腕が頭・胴に入る、一人称の中央1/3をふさぐ、のを探す"""
    L, msg, deep = js['length'], [], {}
    g = np.array([(x, y, z) for x in (-1.7, 0, 1.7) for y in (12.2, 13.5, 15, 16.5) for z in (-1.7, 0, 1.7)])
    run = worst = 0
    for t in np.arange(0, L + 1e-6, .5):
        M = skeleton(BONES, pose_at(js, t))
        for s, k in (('r', 6), ('l', -6)):
            P = (g + [k, 0, 0]) @ M['forearm_' + s][:3, :3].T + M['forearm_' + s][:3, 3]
            for b, lo, hi in (('head', (-4, 24, -4), (4, 32, 4)), ('chest', (-4, 18, -2), (4, 24, 2)), ('torso', (-4, 12, -2), (4, 18, 2))):
                q = (P - M[b][:3, 3]) @ np.linalg.inv(M[b][:3, :3]).T
                d = np.minimum(q - lo, np.array(hi) - q).min(1).max()
                if d > deep.get((s, b), (0,))[0]:
                    deep[s, b] = d, t
        if js.get('fp') and t == int(t):
            im = np.asarray(first_person(dict(js, fp={k: v for k, v in js['fp'].items() if k != 'cam'}), t, (96, 54), False)).astype(int)
            c = im[18:36, 32:64]
            f = (np.abs(c - [185, 204, 232]).sum(-1) > 24).mean()
            run = run + 1 if f > .10 else 0
            worst = max(worst, run)
            if f > deep.get('fp', (0,))[0]:
                deep['fp'] = f, t
    for k, (d, t) in deep.items():
        if k == 'fp':
            if worst > 3:
                msg.append(f'一人称の中央を {worst}tick ふさぐ 最大{d * 100:.0f}% (t={t:.0f})')
        elif d > .6:
            msg.append(f'腕{k[0]}が{k[1]}に {d:.1f}px 入る (t={t:.1f})')
    print(f'[check] {name}' + (''.join('\n  注意: ' + m for m in msg) or ' 良し'))


from nk.content.clips_cast import low_holds  # noqa: E402


def all_clips():
    out = {}
    for f in sorted(os.listdir(os.path.join(ROOT, 'tools/nk/content'))):
        if f.startswith('clips_'):
            m = importlib.import_module('nk.content.' + f[:-3])
            for fn in m.ALL if hasattr(m, 'ALL') else m.clips().values():
                out[(fn.__name__ if callable(fn) else fn.path.split('/')[-1])] = fn
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--strip', action='store_true')
    ap.add_argument('out')
    ap.add_argument('names', nargs='+')
    ap.add_argument('--yaw', type=float, default=35)
    ap.add_argument('--yaw2', type=float, default=None)
    ap.add_argument('--n', type=int, default=12)
    ap.add_argument('--w', type=int, default=250)
    ap.add_argument('--slim', action='store_true')
    ap.add_argument('--no-fp', action='store_true')
    ap.add_argument('--item', help='持たせる品（tools/items の模型の名前。kanasaibou など）')
    ap.add_argument('--dist', type=float, default=74)
    ap.add_argument('--up', type=float, default=15)
    a = ap.parse_args()
    clips, body, rows = all_clips(), Player(slim=a.slim), []
    S = (a.w, int(a.w * 1.05))
    for q in a.names:
        n, _, ts = q.partition(':')
        c = clips[n]
        if callable(c):
            c = low_holds({'player/' + n: c()})['player/' + n]
        js = c.to_json()
        check(n, js)
        hold = held(c, a.item)
        L = js['length']
        ts = [float(x) for x in ts.split(',')] if ts else [L * i / (a.n if js['loop'] == 'loop' else a.n - 1) for i in range(a.n)] if a.strip else [0, 1, 2, 3, L * .4, L * .75]
        row = []
        for y in [a.yaw] + ([a.yaw2] if a.yaw2 is not None else []):
            for t in ts:
                pose, parts = pose_at(js, t), []
                if hold:
                    from nk.wield import item_matrix, left_hand
                    hold.m = item_matrix(pose)
                    left_hand(pose)
                    parts = [(hold,)]
                row.append(R.label(R.render([(body, pose)] + parts, R.Cam(y, 6, a.dist, (0, a.up, 0), 34), S), f'{n} {t:.1f}'))
        if not a.strip and not a.no_fp:
            for t in ts:
                fp = first_person(js, t, (S[0], int(S[0] * 9 / 16)), True, hold)
                im = Image.new('RGB', S, (40, 40, 44))
                im.paste(fp, (0, (S[1] - fp.height) // 2))
                row.append(R.label(im, f'fp {t:.1f}', fill=(230, 230, 230)))
        rows.append(row)
    W = max(map(len, rows))
    sheet = Image.new('RGB', (W * (S[0] + 2), len(rows) * (S[1] + 2)), (20, 20, 22))
    for j, r in enumerate(rows):
        for i, im in enumerate(r):
            sheet.paste(im, (i * (S[0] + 2), j * (S[1] + 2)))
    sheet.save(a.out)
    print(a.out, sheet.size)


if __name__ == '__main__':
    main()
