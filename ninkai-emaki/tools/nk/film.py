"""動きのつながりを、実機を使わずに 60 fps の動画と一覧にする。

    python3 tools/nk/film.py out.mp4 idle_ninja@20 combo_1@9 combo_2@10 combo_3@10 combo_4 idle_ninja@30
    python3 tools/nk/film.py out.png  … --yaws 30,100 --every 1.667      # 一覧（1/12 秒おき。手本の一覧と同じ間隔）

1つ分の書き方: 名前[@tick][*速さ][!]
  @tick  この時間だけ流して次へ移る（省略するとクリップの長さ。loop は1周）
  *速さ  再生の速さ
  !      左右反転
名前は player/ を省ける。`--live 組` を付けると、書き出した JSON ではなく tools/nk/content/clips_<組>.py の今の中身を使う（保存せずに試せる）。
次のクリップへは --fade tick（既定 3）で溶け合う。中立には戻さない。クリップ自身の fade より短くはならない書き方をしたい時は --fade own。
--sword 刀を持たせる / --fude 大筆を持たせる / --size 640x640 / --yaws 30,100（横に並べる）/ --pitch 8 / --slow 4（1/4 の速さ）/ --spin 度（1秒あたり回す）/ --track 0..1（体の移動を追う）
"""
import argparse
import importlib
import json
import math
import multiprocessing as mp
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

import numpy as np

from nk import ASSETS
from nk.anim import mirror_json, pose_at
from nk.mathx import euler, to_euler


# ---------------------------------------------------------------- つながり

def _quat(m):
    t = m[0, 0] + m[1, 1] + m[2, 2]
    if t > 0:
        s = math.sqrt(t + 1) * 2
        return np.array([(m[2, 1] - m[1, 2]) / s, (m[0, 2] - m[2, 0]) / s, (m[1, 0] - m[0, 1]) / s, s / 4])
    i = int(np.argmax([m[0, 0], m[1, 1], m[2, 2]]))
    j, k = (i + 1) % 3, (i + 2) % 3
    s = math.sqrt(max(1e-9, 1 + m[i, i] - m[j, j] - m[k, k])) * 2
    q = np.zeros(4)
    q[i], q[3], q[j], q[k] = s / 4, (m[k, j] - m[j, k]) / s, (m[j, i] + m[i, j]) / s, (m[k, i] + m[i, k]) / s
    return q


def _mat(q):
    x, y, z, w = q / np.linalg.norm(q)
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)], [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def blend(a, b, w):
    """姿勢 a から b へ w だけ寄せる（Java と同じく骨ごとの四元数で）"""
    out = {}
    for n in set(a) | set(b):
        pa, pb, o = a.get(n, {}), b.get(n, {}), {}
        ra, rb = pa.get('rot'), pb.get('rot')
        if ra is not None or rb is not None:
            qa, qb = (_quat(euler(r if r is not None else (0, 0, 0))[:3, :3]) for r in (ra, rb))
            d = float(qa @ qb)
            if d < 0:
                qb, d = -qb, -d
            if d > .9995:
                q = qa * (1 - w) + qb * w
            else:
                th = math.acos(min(1, d))
                q = (qa * math.sin((1 - w) * th) + qb * math.sin(w * th)) / math.sin(th)
            o['rot'] = np.array(to_euler(_mat(q)))
        for k, rest in (('pos', 0.0), ('scl', 1.0)):
            if k in pa or k in pb:
                o[k] = np.asarray(pa.get(k, np.full(3, rest))) * (1 - w) + np.asarray(pb.get(k, np.full(3, rest))) * w
        out[n] = o
    return out


class Chain:
    """クリップの並び。at(t) で溶け合わせた姿勢を返す"""

    def __init__(self, items, fade=3.0, live=()):
        pool = {}
        for g in live:
            pool.update(importlib.import_module(f'nk.content.clips_{g}').clips())
        self.parts, self.length, self.fade, self.hits, self.drag = [], 0.0, fade, [], False
        for it in items:
            flip = it.endswith('!')
            it = it.rstrip('!')
            it, _, sp = it.partition('*')
            name, _, dur = it.partition('@')
            path = name if '/' in name else 'player/' + name
            c = pool.get(path) or pool.get(name)
            self.speed, self.side = getattr(c, 'speed', 0), getattr(c, 'side', 0)
            self.hits += [self.length + h for h in getattr(c, 'hits', ())]
            js = c.to_json() if c else json.load(open(os.path.join(ASSETS, 'nk_anims', path + '.json'), encoding='utf-8'))
            js = mirror_json(js) if flip else js
            self.drag |= getattr(c, 'drag', False) or js.get('mask') == 'add'
            sp = float(sp or 1)
            d = float(dur) if dur else js['length'] / sp
            self.parts.append((name, js, self.length, d, sp))
            self.length += d
        self._memo = {}

    def at(self, t):
        t = round(max(0.0, min(t, self.length)), 4)
        if t in self._memo:
            return self._memo[t]
        p = None
        for i, (_, js, start, d, sp) in enumerate(self.parts):
            if t < start - 1e-6 and i:
                break
            f = 0 if i == 0 else js.get('fade', [2, 4])[0] if self.fade == 'own' else self.fade
            q = pose_at(js, (t - start) * sp)
            w = 1.0 if f <= 0 else min(1.0, (t - start) / f)
            w = w * w * (3 - 2 * w)
            p = q if p is None or w >= 1 else blend(p, q, w)
        self._memo[t] = p
        return p

    def name(self, t):
        return [p[0] for p in self.parts if t >= p[2] - 1e-6][-1]


# ---------------------------------------------------------------- 描く

def dummy(sword=False, fude=False):
    """試し撮り用の人（本編には出ない）"""
    from nk.kit import Kit, gold, rope, steel
    from nk.render import Mesh
    k = Kit('t/dummy', seed=3)
    k.body('male', 'hada').hair('spiky', 'kuri', bangs='side').head('yuu', eye='daidai').garb('sumi', trim='nezu').vest('enji', shoulders=False).pants('nezu').leggings('hotai').tabi('sumi').arm_guards()
    k.headband('sumi', 'homura', tail_len=8)
    if sword:
        b = k.m['item_r']
        b.blade((6, 13.2, -1.5), (6, 13.2, -15), 1.2, .35, steel(), edge=(0, -1, 0))
        b.box((5.5, 12.6, -1.6), (6.5, 13.8, 2.6), rope('enji'))
        b.box((5.0, 12.2, -1.8), (7, 14.2, -1.4), gold())
    if fude:                    # 大筆の代わり: 軸・首・穂
        b = k.m['item_r']
        b.box((5.4, 12.6, -22), (6.6, 13.8, 15), rope('sumi'))
        b.box((4.8, 12.0, -24), (7.2, 14.4, -21), rope('enji'))
        b.box((4.2, 11.4, -30), (7.8, 15.0, -24), rope('sumi'))
        b.box((5.2, 12.4, -35), (6.8, 14.0, -30), rope('sumi'))
    m = k.finish(verbose=False)
    m.bones['item_l'].elems = []
    return Mesh(m)


_J = {}


def _shot(i):  # 1こま
    from PIL import Image
    from nk.render import Cam, label, render
    a, t, p = _J['a'], _J['ts'][i], _J['ps'][i]
    w, h = a.size
    x, z = (np.asarray(p.get('hips', {}).get('pos', (0, 0, 0)))[[0, 2]] if a.track else (0, 0))
    im = Image.new('RGB', (w * len(a.yaws), h))
    for j, y in enumerate(a.yaws):
        cam = Cam(y + a.spin * t / 20, a.pitch, a.dist, (x * a.track, a.height, z * a.track), 34)
        im.paste(render([(_J['me'], p)], cam, a.size, a.ss), (j * w, 0))
    label(im, f'{_J["c"].name(t)}  {t / 20:.2f}s')
    return im.tobytes(), im.size


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out')
    ap.add_argument('clips', nargs='+')
    ap.add_argument('--fade', default='3')
    ap.add_argument('--live', default='')
    ap.add_argument('--sword', action='store_true')
    ap.add_argument('--fude', action='store_true')
    ap.add_argument('--size', default='')
    ap.add_argument('--yaws', default='30')
    ap.add_argument('--pitch', type=float, default=8)
    ap.add_argument('--dist', type=float, default=86)
    ap.add_argument('--height', type=float, default=15)
    ap.add_argument('--every', type=float, default=5 / 3, help='一覧のこまの間隔(tick)')
    ap.add_argument('--cols', type=int, default=0)
    ap.add_argument('--fps', type=int, default=60)
    ap.add_argument('--slow', type=float, default=1)
    ap.add_argument('--spin', type=float, default=0)
    ap.add_argument('--track', type=float, default=0)
    ap.add_argument('--jobs', type=int, default=2)
    a = ap.parse_args()
    sheet = a.out.endswith('.png')
    a.yaws = [float(y) for y in a.yaws.split(',')]
    a.size = tuple(int(v) for v in (a.size or ('220x260' if sheet else '640x640')).split('x'))
    a.ss = 2 if sheet else 1 if a.size[1] > 500 else 2
    c = Chain(a.clips, a.fade if a.fade == 'own' else float(a.fade), [g for g in a.live.split(',') if g])
    step = a.every if sheet else 20 / a.fps / a.slow
    ts = [i * step for i in range(int(c.length / step + 1e-6) + 1)]
    from nk.render import Dyn
    me = dummy(a.sword, a.fude)
    d = Dyn(me)
    for i in range(24):
        d.step(lambda t: c.at(0), i - 24)
    _J.update(a=a, c=c, me=me, ts=ts, ps=[d.step(c.at, t) for t in ts])
    from PIL import Image
    with mp.get_context('fork').Pool(a.jobs) as pool:
        it = pool.imap(_shot, range(len(ts)), 4)
        if sheet:
            ims = [Image.frombytes('RGB', s, b) for b, s in it]
            n = a.cols or min(len(ims), max(1, 1980 // ims[0].width))
            o = Image.new('RGB', (n * ims[0].width, -(-len(ims) // n) * ims[0].height))
            for i, im in enumerate(ims):
                o.paste(im, (i % n * im.width, i // n * im.height))
            o.save(a.out)
        else:
            w, h = a.size[0] * len(a.yaws), a.size[1]
            f = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{w}x{h}', '-r', str(a.fps), '-i', '-', '-pix_fmt', 'yuv420p', '-crf', '17', '-movflags', '+faststart',
                                  a.out], stdin=subprocess.PIPE)
            for b, _ in it:
                f.stdin.write(b)
            f.stdin.close()
            f.wait()
    print(f'{a.out}: {len(ts)}こま {c.length:.1f}t')


if __name__ == '__main__':
    main()
