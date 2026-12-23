#!/usr/bin/env python3
"""アイテムの絵・模型・レシピなどを書き出す。
    python3 tools/items/build.py art [名前…] [--sheet 出力.png]
"""
import importlib
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)


def art(names, out):
    import sprite
    ims = []
    for mod in ('tools_art', 'material_art', 'food_art', 'book_art'):
        if not os.path.exists(os.path.join(HERE, mod + '.py')):
            continue
        for n, fn in importlib.import_module(mod).ITEMS.items():
            if names and not any(n == k or k.endswith('/') and n.startswith(k) for k in names):
                continue
            s = fn()
            s.save(n)
            ims.append((n, s.image()))
    if out:
        sprite.sheet(ims, out, cols=8, k=5)
    print(f'[items] 絵 {len(ims)} 枚')


if __name__ == '__main__':
    a = sys.argv[1:]
    out = None
    if '--sheet' in a:
        i = a.index('--sheet')
        out = a[i + 1]
        del a[i:i + 2]
    if a and a[0] == 'art':
        art(a[1:], out)
