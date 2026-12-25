"""建築ツール nkb: ボクセルの設計図を Python で書き、.nbt と建物情報に書き出す。使い方は docs/api/build.md。"""
import os
import sys

sys.path.insert(0, os.path.abspath(os.environ.get("NK_ART") or os.path.join(os.path.dirname(__file__), "../..")))   # art.scene / blocks.kinds
from .state import AIR, CCW, CW, DIRS, HORIZ, OPP, S, State, cw  # noqa: E402
from .canvas import Canvas, hash01, vnoise  # noqa: E402
from .roof import Prof, Roof, gable, hip, irimoya, merge, skirt  # noqa: E402
from .face import Face  # noqa: E402
from .palette import FURN, Pal, pal  # noqa: E402
from .rooms import Room  # noqa: E402
from . import yard  # noqa: E402
