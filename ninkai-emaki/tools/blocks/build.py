#!/usr/bin/env python3
"""和の建材をすべて書き出す（絵・モデル・状態・レシピ・戦利品・タグ・言語・目録・docs の一覧）。

    python3 tools/blocks/build.py            全部（約30秒）
    python3 tools/blocks/build.py akari …    その一族だけ書き直す（試し描き用。レシピのタグ・言語・目録の後始末はしないので、仕上げに全部を回す）

新しい一族: tools/blocks/<名>.py に build(o) を書き、下の FAMILIES に足す。使える命令は tools/art/gen.py の冒頭。
"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
from art.gen import Out  # noqa: E402
from art.pack import ROOT  # noqa: E402
from blocks import akari, jin, kabe, kumiki, mise, mura, tategu, yane, yashiro, yuka  # noqa: E402

FAMILIES = [('kabe', '壁', kabe), ('yane', '屋根', yane), ('tategu', '建具', tategu), ('yuka', '床と地面', yuka), ('kumiki', '組物と看板', kumiki), ('akari', '灯り', akari), ('yashiro', '社と鳴り物', yashiro), ('mise', '店', mise), ('mura', '村の道具', mura), ('jin', '陣の道具', jin)]


def main():
    o = Out()
    o.say('itemGroup.ninkai.kenzai', '忍界絵巻・建材', 'Ninkai Emaki: Building')
    only = sys.argv[1:]
    for name, ja, mod in FAMILIES:
        if only and name not in only:
            continue
        o.group(name, ja)
        mod.build(o)
    if only:
        for g, b in o.groups.items():
            o.put(f'{ROOT}/src/main/resources/ninkai_blocks/{g}.json', {'blocks': b})
    else:
        o.write()
    print({g: len(b) for g, b in o.groups.items()}, 'files', len(o.files))


if __name__ == '__main__':
    main()
