#!/usr/bin/env python3
"""術アイコンを描き出す。

  tools/icons/build.py                       全部描いて assets へ保存
  tools/icons/build.py katon raiton/seiden   系統・術を選ぶ
  オプション: --sheet out.png (確認シート) --hud out.png (HUDの並び) --cols 5 --zoom 5
             --out DIR (assets の代わりに保存) --dry (保存しない) --check (紛らわしい組と明暗の検査)
"""
import argparse
import importlib
import json
import sys
import time
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
ASSETS = HERE.parents[1] / 'src/main/resources/assets/ninkai/textures/jutsu'
MASTER = HERE.parents[0] / 'data/jutsu_master.json'

from nkicon import registry, sheet  # noqa: E402


def load():
    for f in sorted((HERE / 'schools').glob('*.py')):
        if not f.stem.startswith('_'):
            importlib.import_module('schools.' + f.stem)
    return registry.ICONS


def render(key):
    load()
    return registry.ICONS[key]().image()


def main():
    p = argparse.ArgumentParser()
    p.add_argument('what', nargs='*')
    p.add_argument('--sheet')
    p.add_argument('--hud')
    p.add_argument('--cols', type=int, default=5)
    p.add_argument('--zoom', type=int, default=5)
    p.add_argument('--out')
    p.add_argument('--dry', action='store_true')
    p.add_argument('--check', action='store_true')
    p.add_argument('-j', type=int, default=2)
    a = p.parse_args()
    icons = load()
    order = ['school/' + s for s in registry.SCHOOLS]
    ja = {}
    for j in json.loads(MASTER.read_text(encoding='utf-8')):
        order.append(j['id'])
        ja[j['id']] = j['ja']
    for k in icons:                             # 秘伝は150術の外。名は言語ファイルから
        if k.startswith('hiden/'):
            order.append(k)
            ja[k] = json.loads((HERE.parents[1] / 'src/main/lang/ja_jp/hiden.json').read_text(encoding='utf-8')).get('jutsu.ninkai.' + k.replace('/', '.'), k)
    bad = [k for k in icons if k not in order]
    if bad:
        sys.exit('マスター表に無い名前: ' + ', '.join(bad))
    keys = [k for k in order if k in icons and (not a.what or any(k == w or k.startswith(w + '/') for w in a.what))]
    if not keys:
        sys.exit('対象なし。使える名前: ' + ' '.join(icons))
    t = time.time()
    if len(keys) > 1 and a.j > 1:
        with ProcessPoolExecutor(a.j) as ex:
            ims = list(ex.map(render, keys))
    else:
        ims = [render(k) for k in keys]
    root = Path(a.out) if a.out else ASSETS
    if not a.dry:
        for k, im in zip(keys, ims):
            f = root / (k + '.png')
            f.parent.mkdir(parents=True, exist_ok=True)
            im.save(f, optimize=True)
    items = [(ja.get(k, k.split('/')[-1]), im) for k, im in zip(keys, ims)]
    if a.sheet:
        sheet.sheet(items, a.sheet, a.cols, a.zoom)
    if a.hud:
        sheet.hud_row(items, a.hud)
    if a.check:
        sheet.report(items)
    print(f'{len(keys)}枚 {time.time() - t:.1f}秒' + ('' if a.dry else f' -> {root}'))


if __name__ == '__main__':
    main()
