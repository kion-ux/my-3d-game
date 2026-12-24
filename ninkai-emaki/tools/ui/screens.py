#!/usr/bin/env python3
"""画面(GUI)専用の大きな絵を描く。出力は textures/gui/screen/*.png。

usage: screens.py [名前の一部 …] [--sheet 確認用.png]
  小さな部品（墨・印章・札・棒）は共通の build_gui.py にある。ここは画面全体に敷く物だけ。
"""
import argparse, os, sys
import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import screens_scenes as sc
import screens_art as art
import screens_guide as gd
import screens_paper as sp

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../..'))
A = os.path.join(ROOT, 'src/main/resources/assets/ninkai')
OUT = os.path.join(A, 'textures/gui/screen')
sc.FUDE = art.FUDE = os.path.join(A, 'font/fude.ttf')


def save(name, a, colors=256):
    """色を絞って軽くする。透明な所にも近い色を残し、縮小した時の縁の濁りを防ぐ"""
    a = (np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)
    im = Image.fromarray(a, 'RGBA' if a.shape[2] == 4 else 'RGB')
    if colors:
        im = im.quantize(colors, method=Image.FASTOCTREE if a.shape[2] == 4 else Image.MEDIANCUT, dither=Image.FLOYDSTEINBERG)
    p = os.path.join(OUT, name + '.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p, optimize=True)
    print(f'{name}: {a.shape[1]}x{a.shape[0]} {os.path.getsize(p) // 1024}KB', flush=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('names', nargs='*')
    args = ap.parse_args()
    jobs = {'scene/' + k: (lambda k=k: sc.paint(k)) for k in sc.SCENES} | art.JOBS | {"guide/" + k: (lambda k=k: gd.paint(k)) for k in gd.GUIDE} | {"paper/" + k: (lambda k=k: sp.paint(k)) for k in sp.PAPER}
    for k, fn in jobs.items():
        if args.names and not any(n in k for n in args.names):
            continue
        r = fn()
        save(k, *(r if isinstance(r, tuple) else (r,)))


if __name__ == '__main__':
    main()
