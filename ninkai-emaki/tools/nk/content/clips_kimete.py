"""決め手の二人組（kimete.py）を、ふつうのクリップと同じ手順で書き出す。立つ場所の道筋も一緒に書く。"""
from .kimete import PAIRS, okiagari
from .kiri import KIRI


def clips():
    out = {}
    for f in PAIRS.values():
        p = f()
        p.save()
        for c in (p.a, p.v):
            if c is not None:
                out[c.path.split('/')[-1]] = c
    for f in KIRI.values():
        p = f()
        for c in (p.a, p.v):
            if c.path != 'player/':
                out[c.path.split('/')[-1]] = c
    for c in okiagari():
        out[c.path.split('/')[-1]] = c
    return out
