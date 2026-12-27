#!/usr/bin/env python3
"""アイテムの絵・模型・レシピなどを書き出す。
    python3 tools/items/build.py art [名前…] [--sheet 出力.png]   # 32x32 の絵
    python3 tools/items/build.py data                               # models/item・レシピ・戦利品・タグ
    python3 tools/items/build.py model [名前…] [--sheet 出力.png]   # 立体
    python3 tools/items/build.py cord                               # 縄と糸の絵
"""
import importlib
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
MODULES = ('tools_art', 'material_art', 'food_art', 'book_art', 'hiden_art', 'buki_art', 'gaitou_art', 'soubi_mei_art', 'yasha_art')


def art(names, out):
    import sprite
    ims = []
    for mod in MODULES:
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
    if a and a[0] == 'data':
        import data
        data.main([n for m in MODULES for n in importlib.import_module(m).ITEMS])
    if a and a[0] == 'cord':
        import cord
        cord.main()
    if a and a[0] == 'model':
        import models
        models.build(a[1:], out)
