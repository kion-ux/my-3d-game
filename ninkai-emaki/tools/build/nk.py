#!/usr/bin/env python3
"""設計図の道具。

    tools/build/nk.py list                       設計図の一覧
    tools/build/nk.py lint   homura/*            点検
    tools/build/nk.py sheet  homura/chaya -o DIR 一覧絵(正面・角・背面・階ごとの切断・夜・室内)
    tools/build/nk.py export homura/*            .nbt と建物情報を書き出す(点検で問題があると止まる。--force で通す)
"""
import argparse
import fnmatch
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nkb import catalog  # noqa: E402

a = argparse.ArgumentParser()
a.add_argument("cmd", choices=["list", "lint", "sheet", "export"])
a.add_argument("names", nargs="*", default=["*"])
a.add_argument("-o", default=".")
a.add_argument("--force", action="store_true")
a.add_argument("--size", default="1100x760")
a.add_argument("--only", help="一覧のうち描く絵(題の一部。コンマ区切り)")
a.add_argument("--cols", type=int, default=2)
a = a.parse_args()
al = catalog.load()
names = [n for n in al if any(fnmatch.fnmatch(n, p) for p in (a.names or ["*"]))]
if not names:
    sys.exit("設計図が無い: " + " ".join(a.names))
rc = 0
for n in names:
    if a.cmd == "list":
        print(n)
        continue
    from nkb import export, lint, sheet
    c = al[n]().finalize()
    if a.cmd == "sheet":
        os.makedirs(a.o, exist_ok=True)
        print(sheet.contact(c, os.path.join(a.o, n.replace("/", "_") + ".png"), a.cols, size=tuple(map(int, a.size.split("x"))), only=a.only.split(",") if a.only else None))
        continue
    r = lint.report(n, c)
    rc |= bool(r)
    if a.cmd == "export":
        if r and not a.force and not n.startswith("dev/"):
            print("   書き出さない(問題を直すか --force)")
            continue
        print("   ", *export.save(n, c))
sys.exit(rc)
