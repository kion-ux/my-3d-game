#!/usr/bin/env python3
"""エフェクト画像の生成。

  build.py [名前や接頭辞 …]      指定した絵だけ作る（省略=全部）
  --view 出力.png               作った絵の一覧を書き出す（--bg dark,light --zoom 3 --cols 8）
  --check                       既存の絵を点検だけする
  --catalog                     docs/api/fxart_list.md を作り直す
  --sheet 出力.png              全種の見本を1枚に
  --jobs 2                      並列数
"""
import argparse
import glob
import importlib
import os
import sys
import time
import traceback
from multiprocessing import get_context

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from nkfx import core  # noqa: E402


def load_all():
    for f in sorted(glob.glob(os.path.join(HERE, "sprites", "*.py"))):
        n = os.path.basename(f)[:-3]
        if n != "__init__":
            importlib.import_module("sprites." + n)


def make(name):
    t = time.time()
    s = core.REG[name]
    try:
        fr = core.write(s, s.fn())
        return name, core.check(s, fr), time.time() - t
    except Exception:
        return name, ["失敗\n" + traceback.format_exc()], time.time() - t


def main():
    p = argparse.ArgumentParser()
    p.add_argument("names", nargs="*")
    p.add_argument("--view")
    p.add_argument("--bg", default="dark")
    p.add_argument("--zoom", type=int, default=2)
    p.add_argument("--cols", type=int, default=8)
    p.add_argument("--every", type=int, default=1)
    p.add_argument("--pick", type=int, default=0, help="1種につき等間隔に選ぶコマ数")
    p.add_argument("--ramp")
    p.add_argument("--erode", type=float, default=0.0)
    p.add_argument("--nobuild", action="store_true")
    p.add_argument("--check", action="store_true")
    p.add_argument("--catalog", action="store_true")
    p.add_argument("--sheet")
    p.add_argument("--jobs", type=int, default=2)
    a = p.parse_args()
    load_all()
    names = [n for n in core.REG if not a.names or any(n == q or (q.endswith("*") and n.startswith(q[:-1]))
                                                       or core.REG[n].group == q for q in a.names)]
    if not names:
        sys.exit("該当なし")
    t0 = time.time()
    if a.check:
        for n in names:
            for m in core.check(core.REG[n], core.load(n)[0]):
                print("!", n, m)
        print(f"{len(names)}枚を点検")
    elif not a.nobuild and not a.catalog and not a.sheet:
        if a.jobs > 1 and len(names) > 3:
            with get_context("fork").Pool(a.jobs, maxtasksperchild=20) as pool:
                it = pool.imap_unordered(make, names)
                for n, msg, dt in it:
                    print(f"{dt:6.1f}s {n}" + "".join("\n   ! " + m for m in msg), flush=True)
        else:
            for n in names:
                n, msg, dt = make(n)
                print(f"{dt:6.1f}s {n}" + "".join("\n   ! " + m for m in msg), flush=True)
        print(f"合計 {time.time() - t0:.0f}秒 {len(names)}枚")
    from nkfx import preview
    if a.view:
        out = []
        for n in names:
            fr, _ = core.load(n)
            s = core.REG[n]
            for bg in a.bg.split(","):
                out.append(preview.label(preview.strip(fr[np.unique(np.linspace(0, len(fr) - 1, a.pick).astype(int))] if a.pick else fr[::a.every], s, bg, a.zoom, a.cols, erode=a.erode,
                                                       ramp=a.ramp), f"{n}  {s.size}px {s.frames}f {s.fps}fps {s.ramp}"))
        preview.save(preview.vstack(out), a.view)
    if a.catalog or a.sheet:
        from nkfx import catalog
        if a.catalog:
            catalog.write_list(core.REG)
        if a.sheet:
            catalog.sheet(core.REG, names, a.sheet)


if __name__ == "__main__":
    main()
