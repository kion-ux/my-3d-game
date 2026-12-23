"""忍界絵巻の骨格・モデル・動きの制作ツール。

    import sys; sys.path.insert(0, 'tools')
    from nk import *

座標・書式の約束は docs/FORMATS.md、使い方は docs/api/rig.md。
"""
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/ninkai')
