#!/usr/bin/env python3
"""和の建材をすべて書き出す（絵・モデル・状態・レシピ・戦利品・タグ・言語・目録・docs の一覧）。

    python3 tools/blocks/build.py            全部（約30秒）
    python3 tools/blocks/build.py --sheet    書かずに絵の一覧だけ作る（出力先は次の引数）

新しい一族: tools/blocks/<名>.py に build(o) を書き、下の FAMILIES に足す。使える命令は tools/art/gen.py の冒頭。
"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
from art.gen import Out  # noqa: E402
from blocks import kabe, kumiki, tategu, yane, yuka  # noqa: E402

FAMILIES = [('kabe', '壁', kabe), ('yane', '屋根', yane), ('tategu', '建具', tategu), ('yuka', '床と地面', yuka), ('kumiki', '組物と看板', kumiki)]


def main():
    o = Out()
    o.say('itemGroup.ninkai.kenzai', '忍界絵巻・建材', 'Ninkai Emaki: Building')
    for name, ja, mod in FAMILIES:
        o.group(name, ja)
        mod.build(o)
    o.write()
    print({g: len(b) for g, b in o.groups.items()}, 'files', len(o.files))


if __name__ == '__main__':
    main()
