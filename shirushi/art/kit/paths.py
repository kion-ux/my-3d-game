"""出力先。art/ 以下のスクリプトはすべてここを経由して書き出す。"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'mod/src/main/resources/assets/shirushi'
DATA = ROOT / 'mod/src/main/resources/data/shirushi'
FONTS = ROOT / 'art/fonts'


def out(rel):
    p = ASSETS / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    return p
