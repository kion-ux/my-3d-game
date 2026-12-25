"""出力先・乱数・重い処理の同時実行制限"""
import contextlib
import fcntl
import os
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]           # TideWall/
SRC = ROOT / "SourceAssets"
TEX = SRC / "Textures"
MESH = SRC / "Meshes"
DATA = SRC / "Data"
PREVIEW = Path(os.environ.get("TW_PREVIEW", str(ROOT / "Saved" / "Previews")))
THREADS = int(os.environ.get("TW_THREADS", "2"))
_SLOTS = int(os.environ.get("TW_HEAVY_SLOTS", "2"))
_LOCKDIR = Path(os.environ.get("TW_LOCKDIR", "/tmp/tw_locks"))

for _p in (TEX, MESH, DATA, PREVIEW):
    _p.mkdir(parents=True, exist_ok=True)


@contextlib.contextmanager
def heavy(label=""):
    """レンダリングやベイクなど CPU を使い切る処理の同時実行数を絞る"""
    _LOCKDIR.mkdir(parents=True, exist_ok=True)
    files = [open(_LOCKDIR / f"heavy{i}.lock", "w") for i in range(_SLOTS)]
    got = None
    try:
        while got is None:
            for f in files:
                try:
                    fcntl.flock(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    got = f
                    break
                except BlockingIOError:
                    pass
            else:
                time.sleep(0.4)
        yield
    finally:
        if got is not None:
            fcntl.flock(got, fcntl.LOCK_UN)
        for f in files:
            f.close()
