#!/usr/bin/env python3
"""配る jar を軽くする。リポジトリの中の音・絵・文字は元のまま残り、配る物だけが小さくなる。

    python3 tools/release/shrink.py 元.jar 先.jar        (pip install oxipng imagequant fonttools pillow numpy、ffmpeg)

png: 可逆のまま詰め直す。60KB より大きい絵は、その前に色を 6bit（差は最大 3/255）へ丸める。24KB より大きい絵は 256色も試し、差がごく小さく（REI の値まで）、
     透けた所に色を敷いていない物だけ使う（敷いた色が消えると、縁が黒ずむ）。
ogg: 曲は q=1、効果音は q=0 で詰め直す。くり返す音でなければ 32kHz にする。長さと大きさが元と同じことを一つずつ確かめ、小さくならない物は元のまま使う。
     どれも同じ「頭」（符号帳 3.6KB）を外し、oto/ に一つだけ置く。遊ぶ時に client/sound/OtoPack が継ぎ直す。
ttf: JIS第1水準と、このMODの中で使っている字だけにする。無い字は標準の文字で出る。
json: 空白を抜く。ほか: いちばん強い圧縮で入れ直す。中身の数と名前が同じことを確かめてから書く。
"""
import glob
import hashlib
import io
import json
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from multiprocessing import Pool

import imagequant
import numpy as np
import oxipng
from PIL import Image

BIG = 60_000
# 256色にしてよい差: 見える色のずれの平均、透明度のずれの平均、いちばんずれた 0.1% の点
REI = (3.0, 3.0, 16)
ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../..'))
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


def rgba(b):
    return np.asarray(Image.open(io.BytesIO(b)).convert('RGBA')).astype(int)


def heru(b):
    """256色にした絵。差が目につくなら None"""
    im = Image.open(io.BytesIO(b)).convert('RGBA')
    s = np.asarray(im).astype(int)
    hole = s[..., 3] == 0
    if hole.any() and s[..., :3][hole].max() > 8:
        return None
    o = io.BytesIO()
    imagequant.quantize_pil_image(im, dithering_level=0.9, max_colors=256).save(o, 'PNG')
    r = oxipng.optimize_from_memory(o.getvalue(), level=2)
    return r if nite(s, rgba(r)) else None


def nite(s, t):
    v = s[..., 3] > 0
    if s.shape != t.shape or not v.any():
        return False
    d = np.abs(s - t)[v]
    c, a = d[:, :3] * (s[..., 3:][v] / 255), d[:, 3]
    return (c ** 2).mean() ** .5 <= REI[0] and (a ** 2).mean() ** .5 <= REI[1] and max(np.percentile(c, 99.9), np.percentile(a, 99.9)) <= REI[2]


def kurikaesu():
    """くり返し鳴る音の名。継ぎ目が荒れないよう、周波数を変えない"""
    out = set()
    for f in glob.glob(os.path.join(ROOT, 'tools/audio/content/*.py')):
        for m in re.finditer(r"sound\(f?'([^']+)'[^\n]*loop=True", open(f, encoding='utf-8').read()):
            out.add(m[1].split('{')[0].replace('.', '/'))
    return tuple(out)


KURI = kurikaesu()


def nami(b):
    """ogg を波形に。(標本化周波数, 波形[長さ, 本数])"""
    ch, sr = b[39], int.from_bytes(b[40:44], 'little')
    r = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', '-', '-f', 'f32le', '-'], input=b, capture_output=True, check=True).stdout
    return sr, np.frombuffer(r, np.float32).reshape(-1, ch)


def tsumeru(name, b):
    """音を詰め直す。長さか大きさが変わってしまうか、小さくならなければ元のまま"""
    x = name[len(OTO):-4]
    kyoku = '/kyoku/' in x or x.startswith('music/')
    loop = kyoku or 'loop' in x or x.startswith(KURI)
    with tempfile.NamedTemporaryFile(suffix='.ogg') as t:
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', '-', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', *([] if loop else ['-ar', '32000']),
                        '-c:a', 'libvorbis', '-q:a', '1' if kyoku else '0', t.name], input=b, capture_output=True, check=True)
        r = open(t.name, 'rb').read()
    if len(r) > len(b) * 0.92:
        return b
    (sa, p), (sb, q) = nami(b), nami(r)
    long = abs(len(p) / sa - len(q) / sb) < (1.5 / sa if loop else 0.002)
    loud = abs(20 * np.log10(((p ** 2).mean() + 1e-12) / ((q ** 2).mean() + 1e-12)) / 2) < 1.0
    return r if p.shape[1] == q.shape[1] and long and loud else b


def moji(b):
    """使う字だけの文字"""
    from fontTools import subset
    from fontTools.ttLib import TTFont
    used = {bytes([h | 0x80, l | 0x80]).decode('euc_jp') for h in range(0x30, 0x50) for l in range(0x21, 0x7F) if h < 0x4F or l <= 0x53}
    for pat in ('src/main/java/**/*.java', 'src/main/lang/**/*.json', 'src/main/resources/data/**/*.json', 'src/main/resources/ninkai_blocks/*.json', 'src/main/resources/assets/**/lang/*.json'):
        for f in glob.glob(os.path.join(ROOT, pat), recursive=True):
            used |= set(open(f, encoding='utf-8').read())
    t = TTFont(io.BytesIO(b))
    o = subset.Options()
    o.layout_features, o.hinting, o.notdef_outline = [], False, True
    s = subset.Subsetter(o)
    s.populate(unicodes=[u for u in t.getBestCmap() if not 0x3400 <= u <= 0x9FFF or chr(u) in used])
    s.subset(t)
    r = io.BytesIO()
    t.save(r)
    return r.getvalue()


def tana(b, key, f):
    """作った物を棚に置く。同じ物は次から作り直さない"""
    c = os.path.join(CACHE, hashlib.sha256(b).hexdigest() + key)
    if os.path.exists(c):
        return open(c, 'rb').read()
    r = f()
    with open(c + f'.{os.getpid()}', 'wb') as o:
        o.write(r)
    os.replace(c + f'.{os.getpid()}', c)
    return r


def one(t):
    name, b = t
    if name.endswith('.png'):
        r = tana(b, '', lambda: png(name, b))
        if len(b) > 24_000:
            h = tana(b, f'-256-{REI[0]}-{REI[1]}-{REI[2]}', lambda: heru(b) or b'')
            r = h if h and len(h) < len(r) else r
        return name, r
    if name.startswith(OTO) and name.endswith('.ogg'):
        return name, tana(b, '-oto3' + hashlib.sha256(name.encode()).hexdigest()[:8], lambda: tsumeru(name, b))
    if name.endswith('.ttf'):
        return name, moji(b)
    if name.endswith('.json'):
        try:
            return name, json.dumps(json.loads(b), ensure_ascii=False, separators=(',', ':')).encode()
        except ValueError:
            return name, b
    return name, b


OTO = 'assets/ninkai/sounds/'


def head(b):
    """ogg の、最初の音より前の長さ"""
    pos = 0
    while True:
        n = b[pos + 26]
        if int.from_bytes(b[pos + 6:pos + 14], 'little', signed=True) > 0:
            return pos
        pos += 27 + n + sum(b[pos + 27:pos + 27 + n])


def oto(done):
    """ogg を頭と中身に分ける。返すのは jar に入れる物の並び"""
    heads, out, names = [], [], []
    for n, b in done:
        if not (n.startswith(OTO) and n.endswith('.ogg')):
            out.append((n, b))
            continue
        k = head(b)
        if b[:k] not in heads:
            heads.append(b[:k])
        x = n[len(OTO):-4]
        names.append(f'{heads.index(b[:k])} {x}')
        out.append((f'oto/{x}.oto', b[k:]))
    assert len(heads) <= 10, '頭の型が多すぎる（音の作り方がそろっていない）'
    return out + [(f'oto/atama{i}', h) for i, h in enumerate(heads)] + ([('oto/mokuroku.txt', '\n'.join(names).encode())] if names else [])


def main(src, dst):
    os.makedirs(CACHE, exist_ok=True)
    z = zipfile.ZipFile(src)
    names = [i for i in z.infolist() if not i.is_dir()]
    with Pool(max(1, (os.cpu_count() or 2) - 1)) as p:
        done = p.map(one, [(i.filename, z.read(i)) for i in names], chunksize=8)
    with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as o:
        for n, b in oto(done):
            k = zipfile.ZipInfo(n, date_time=(2020, 1, 1, 0, 0, 0))
            k.external_attr = 0o644 << 16
            k.compress_type = zipfile.ZIP_STORED if n.endswith('.jar') else zipfile.ZIP_DEFLATED
            o.writestr(k, b)
    y = zipfile.ZipFile(dst)
    assert y.testzip() is None
    # 音を継ぎ直すと、詰め直した音のまま（長さと大きさは tsumeru が元と比べてある）。ほかの物は名前も数も同じ
    heads, new = {}, dict(done)
    for line in y.read('oto/mokuroku.txt').decode().split('\n') if 'oto/mokuroku.txt' in y.namelist() else ():
        h = heads.setdefault(line[0], y.read('oto/atama' + line[0]))
        assert h + y.read(f'oto/{line[2:]}.oto') == new[f'{OTO}{line[2:]}.ogg'], line
    assert [i.filename for i in names if not i.filename.endswith('.ogg')] == [n for n in y.namelist() if not n.startswith('oto/')]
    # 絵の大きさが変わらず、色の差が小さいか
    for i in names:
        if i.filename.endswith('.png'):
            p, q = rgba(z.read(i)), rgba(y.read(i.filename))
            assert p.shape == q.shape and ((p[..., 3] == q[..., 3]).all() and abs(p - q).max() <= 3 or nite(p, q)), i.filename
    w = [0, 0, 0, 0]
    for i in names:
        if i.filename.endswith('.ogg'):
            k = new[i.filename] == z.read(i)
            w[k] += 1
            w[2 + k] += len(new[i.filename])
    print(f'音: 詰め直した {w[0]} 個 {w[2] / 2**20:.1f} MiB、元のまま {w[1]} 個 {w[3] / 2**20:.1f} MiB')
    print(f'{os.path.getsize(src) / 2**20:.1f} MiB → {os.path.getsize(dst) / 2**20:.1f} MiB（{len(names)} 個）')


if __name__ == '__main__':
    main(*sys.argv[1:3])
