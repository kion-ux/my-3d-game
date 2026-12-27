#!/usr/bin/env python3
"""配る jar を軽くする。見た目と音はそのまま。

    python3 tools/release/shrink.py 元.jar 先.jar

png: 可逆のまま詰め直す。60KB より大きい絵は、その前に色を 6bit（差は最大 3/255、目では分からない）へ丸める。透明度には触らない。
json: 空白を抜く。ほか: いちばん強い圧縮で入れ直す。中身の数と名前が同じことを確かめてから書く。
"""
import hashlib
import io
import json
import os
import sys
import zipfile
from multiprocessing import Pool

import numpy as np
import oxipng
from PIL import Image

BIG = 60_000
CACHE = os.environ.get('NK_SHRINK_CACHE', os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../build/shrink'))


def png(name, b):
    best = oxipng.optimize_from_memory(b, level=2)
    if len(best) > BIG:
        im = Image.open(io.BytesIO(b))
        if im.mode in ('RGB', 'RGBA'):
            a = np.asarray(im).copy()
            c = a[..., :3] & 0xFC
            a[..., :3] = c | (c >> 6)
            o = io.BytesIO()
            Image.fromarray(a, im.mode).save(o, 'PNG')
            r = oxipng.optimize_from_memory(o.getvalue(), level=2)
            best = min(best, r, key=len)
    return best if len(best) < len(b) else b


def one(t):
    name, b = t
    if name.endswith('.png'):
        c = os.path.join(CACHE, hashlib.sha256(b).hexdigest())  # 同じ絵は次から詰め直さない
        if os.path.exists(c):
            return name, open(c, 'rb').read()
        r = png(name, b)
        with open(c + f'.{os.getpid()}', 'wb') as o:
            o.write(r)
        os.replace(c + f'.{os.getpid()}', c)
        return name, r
    if name.endswith('.json'):
        try:
            return name, json.dumps(json.loads(b), ensure_ascii=False, separators=(',', ':')).encode()
        except ValueError:
            return name, b
    return name, b


def main(src, dst):
    os.makedirs(CACHE, exist_ok=True)
    z = zipfile.ZipFile(src)
    names = [i for i in z.infolist() if not i.is_dir()]
    with Pool(max(1, (os.cpu_count() or 2) - 1)) as p:
        done = p.map(one, [(i.filename, z.read(i)) for i in names], chunksize=8)
    with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as o:
        for i, (n, b) in zip(names, done):
            k = zipfile.ZipInfo(n, date_time=(2020, 1, 1, 0, 0, 0))
            k.external_attr = 0o644 << 16
            k.compress_type = zipfile.ZIP_STORED if n.endswith('.jar') else zipfile.ZIP_DEFLATED
            o.writestr(k, b)
    y = zipfile.ZipFile(dst)
    assert y.testzip() is None and [i.filename for i in names] == y.namelist()
    # 絵の大きさと透明度が変わっていないか
    for i in names:
        if i.filename.endswith('.png'):
            a, b = Image.open(io.BytesIO(z.read(i))).convert('RGBA'), Image.open(io.BytesIO(y.read(i.filename))).convert('RGBA')
            p, q = np.asarray(a).astype(int), np.asarray(b).astype(int)
            assert p.shape == q.shape and (p[..., 3] == q[..., 3]).all() and abs(p - q).max() <= 3, i.filename
    print(f'{os.path.getsize(src) / 2**20:.1f} MiB → {os.path.getsize(dst) / 2**20:.1f} MiB（{len(names)} 個）')


if __name__ == '__main__':
    main(*sys.argv[1:3])
