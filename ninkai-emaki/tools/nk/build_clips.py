"""人型の動きを書き出す: python3 tools/nk/build_clips.py [組の名前…]
組 = tools/nk/content/clips_<名前>.py（cast=術の構え move=移動 tai=体術、系統の名前=その系統だけの動き）。省略すると全部。
各ファイルは clips() で {名前: Clip} を返すこと。"""
import glob
import importlib
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))


def main(names):
    all_ = sorted(os.path.basename(p)[6:-3] for p in glob.glob(os.path.join(HERE, 'content/clips_*.py')))
    for n in names or all_:
        if n not in all_:
            raise SystemExit(f'{n} はない。使えるのは {" ".join(all_)}')
        for c in importlib.import_module(f'nk.content.clips_{n}').clips().values():
            c.save()


if __name__ == '__main__':
    main(sys.argv[1:])
