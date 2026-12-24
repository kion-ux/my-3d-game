"""設計図の台帳。catalog/ の各ファイルが @blueprint で関数を登録する。"""
import importlib
import os
import sys

ALL = {}


def blueprint(name, **meta):
    """@blueprint("homura/machiya_a", roles=["shop"], foundation="pad") def f() -> Canvas"""
    def deco(f):
        def make():
            c = f()
            c.meta = {**meta, **c.meta}
            return c
        ALL[name] = make
        return f
    return deco


def load(only=None):
    d = os.path.join(os.path.dirname(__file__), "..", "catalog")
    sys.path.insert(0, os.path.dirname(os.path.abspath(d)))
    for f in sorted(os.listdir(d)):
        if f.endswith(".py") and not f.startswith("_") and (only is None or f[:-3] in only):
            importlib.import_module("catalog." + f[:-3])
    return ALL
