"""二人ひと組の動き（決め手など）を、実機なしで一覧や動画にする。

    python3 tools/nk/pair.py out.png nuki                 # 一覧（既定 2.5tick おき・横から）
    python3 tools/nk/pair.py out.png nuki --yaws 90,30 --every 2 --from 5 --to 25
    python3 tools/nk/pair.py out.mp4 nuki --slow 2

中身は tools/nk/content/kimete.py の PAIRS（書き出す前の今の中身を使う）。攻め手は赤い襟巻き、受け手は兵。"""
import argparse
import multiprocessing as mp
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

import numpy as np

from nk.anim import pose_at
from nk.film import dummy
from nk.mathx import euler, to_euler

BLOCK = 16 / .9375      # 1ブロックが模型の何pxか
_J = {}


def placed(pose, x, y, z, yaw):
    """二人の座標（右, 上, 前。ブロック）へ置いた姿勢"""
    p = {k: dict(v) for k, v in pose.items()}
    r = p.get('root', {})
    R = euler((0, yaw, 0))
    p['root'] = {**r, 'rot': to_euler(R @ euler(r.get('rot', (0, 0, 0)))), 'pos': R @ np.asarray(r.get('pos', (0, 0, 0)), float) + np.array([x, y, -z]) * BLOCK}
    return p


def foe_mesh():
    from nk.kit import Kit
    from nk.render import Mesh
    k = Kit('t/foe', seed=5)
    k.body('male', 'hada').hair('spiky', 'sumi').head('yuu', eye='kohaku').garb('nezu', trim='sumi').pants('sumi').leggings('nezu').tabi('sumi').arm_guards()
    m = k.finish(verbose=False)
    return Mesh(m)


def _shot(i):
    from PIL import Image
    from nk.render import Cam, label, render
    a, t, w, h = _J['a'], _J['ts'][i], *_J['a'].size
    pr = _J['pair']
    A, V = pr.at(t)
    im = Image.new('RGB', (w * len(a.yaws), h))
    items = [(_J['me'], placed(pose_at(_J['ja'], t), *A))]
    if _J['jv']:
        items.append((_J['foe'], placed(pose_at(_J['jv'], t), *V)))
    for j, y in enumerate(a.yaws):
        im.paste(render(items, Cam(y, a.pitch, a.dist, (0, a.height, a.look * BLOCK), 34), a.size, a.ss), (j * w, 0))
    tag = 'KAGE' if pr.kage <= t < pr.kage + 3 else 'HIT' if abs(t - pr.hit) < .01 else ''
    label(im, f'{pr.id} {t:g} {tag}')
    return im.tobytes(), im.size


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('out')
    ap.add_argument('pairs', nargs='+')
    ap.add_argument('--yaws', default='90')
    ap.add_argument('--pitch', type=float, default=8)
    ap.add_argument('--dist', type=float, default=150)
    ap.add_argument('--height', type=float, default=14)
    ap.add_argument('--look', type=float, default=.3, help='見る点（攻め手の側が+、ブロック）')
    ap.add_argument('--every', type=float, default=2)
    ap.add_argument('--from', dest='a', type=float, default=0)
    ap.add_argument('--to', dest='b', type=float, default=99)
    ap.add_argument('--size', default='')
    ap.add_argument('--cols', type=int, default=0)
    ap.add_argument('--slow', type=float, default=1)
    ap.add_argument('--jobs', type=int, default=3)
    a = ap.parse_args()
    a.yaws = [float(v) for v in a.yaws.split(',')]
    sheet = a.out.endswith('.png')
    a.size = tuple(int(v) for v in (a.size or ('330x210' if sheet else '640x480')).split('x'))
    a.ss = 2
    from PIL import Image

    from nk.content.kimete import PAIRS
    from nk.content.kiri import KIRI
    PAIRS = {**PAIRS, **KIRI}
    rows = []
    _J.update(me=dummy(True), foe=foe_mesh(), a=a)
    bare = dummy(False)
    armed = _J['me']
    vid = None
    for n in a.pairs:
        pr = PAIRS[n]()
        _J.update(pair=pr, ja=pr.a.to_json(), jv=pr.v.to_json() if pr.v else None, me=armed if pr.armed else bare)
        step = a.every if sheet else 1 / 3 / a.slow
        _J['ts'] = [round(t, 3) for t in np.arange(a.a, min(a.b, pr.length) + 1e-6, step)]
        with mp.get_context('fork').Pool(a.jobs) as pool:
            it = pool.imap(_shot, range(len(_J['ts'])), 2)
            if sheet:
                rows.append([Image.frombytes('RGB', s, b) for b, s in it])
            else:
                w, h = a.size[0] * len(a.yaws), a.size[1]
                if vid is None:
                    vid = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{w}x{h}', '-r', '60', '-i', '-', '-pix_fmt', 'yuv420p', '-crf', '18', '-movflags', '+faststart', a.out], stdin=subprocess.PIPE)
                for b, _ in it:
                    vid.stdin.write(b)
    if vid:
        vid.stdin.close()
        vid.wait()
        return
    W, H = rows[0][0].size
    n = a.cols or max(1, 2000 // W)
    out = []
    for r in rows:
        out += [r[i:i + n] for i in range(0, len(r), n)]
    im = Image.new('RGB', (n * W, len(out) * H), (30, 28, 30))
    for y, r in enumerate(out):
        for x, q in enumerate(r):
            im.paste(q, (x * W, y * H))
    im.save(a.out)


if __name__ == '__main__':
    main()
