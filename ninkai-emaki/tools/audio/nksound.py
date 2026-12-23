"""効果音の登録と書き出し。
  @sound('katon.breath', ja='炎を吐く', en='Flames roar', var=2)
  def _(k): return 1次元配列   # k は変化の番号 0..var-1
書き出し: python3 tools/audio/build.py [IDの一部…]  →  sounds/<分類>/<名前>_<番号>.ogg ＋ src/main/sounds/<分野>.json ＋ 字幕の言語断片
"""
import json
import os
import subprocess

import numpy as np

from dsp import SR, carry, fade, norm

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
OGG = os.path.join(ROOT, 'src/main/resources/assets/ninkai/sounds')
ALL = {}


def sound(id, ja, en, var=1, vol=1.0, db=-1.5, field=None, stream=False, dist=None, q=4, loop=False, low=.55, dens=1.8):
    def deco(fn):
        import inspect
        f = field or os.path.basename(inspect.getfile(fn)).removesuffix('.py')
        assert id not in ALL, f'音のIDが重複: {id}'
        ALL[id] = dict(id=id, fn=fn, ja=ja, en=en, var=var, vol=vol, db=db, field=f, stream=stream, dist=dist, q=q, loop=loop, low=low, dens=dens)
        return fn
    return deco


def files(s):
    base = s['id'].replace('.', '/')
    return [base if s['var'] == 1 else f'{base}_{k + 1}' for k in range(s['var'])]


def encode(x, path, q=4):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    ch = 1 if x.ndim == 1 else 2
    p = subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'f32le', '-ar', str(SR), '-ac', str(ch), '-i', '-', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', '-c:a', 'libvorbis', '-q:a', str(q), path],
                       input=np.asarray(x, np.float32).tobytes(), capture_output=True)
    if p.returncode:
        raise RuntimeError(p.stderr.decode())


def render(id):
    s = ALL[id]
    out = []
    for k, f in enumerate(files(s)):
        x = np.asarray(s['fn'](k), float)
        x = carry(x, s['low']) if x.ndim == 1 else x
        if not s['loop'] and s['dens'] > 1:
            x = np.tanh(x / (np.abs(x).max() + 1e-9) * s['dens'])
        x = norm(x if s['loop'] else fade(x, .0008, .02), s['db'])
        encode(x, os.path.join(OGG, f + '.ogg'), s['q'])
        out.append((f, x))
    return out


def write_json():
    by = {}
    for s in ALL.values():
        e = []
        for f in files(s):
            o = {'name': 'ninkai:' + f}
            if s['vol'] != 1:
                o['volume'] = s['vol']
            if s['stream']:
                o['stream'] = True
            if s['dist']:
                o['attenuation_distance'] = s['dist']
            e.append(o)
        by.setdefault(s['field'], {})[s['id']] = {'subtitle': 'subtitles.ninkai.' + s['id'], 'sounds': e}
    for f, d in by.items():
        with open(os.path.join(ROOT, 'src/main/sounds', f + '.json'), 'w') as fp:
            json.dump(d, fp, ensure_ascii=False, indent=2)
            fp.write('\n')
        for lang in ('ja', 'en'):
            p = os.path.join(ROOT, 'src/main/lang', {'ja': 'ja_jp', 'en': 'en_us'}[lang], f'sounds_{f}.json')
            with open(p, 'w') as fp:
                json.dump({'subtitles.ninkai.' + k: ALL[k][lang] for k in d}, fp, ensure_ascii=False, indent=2)
                fp.write('\n')
