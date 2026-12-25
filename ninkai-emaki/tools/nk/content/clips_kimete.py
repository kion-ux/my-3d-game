"""決め手の二人組（kimete.py）を、ふつうのクリップと同じ手順で書き出す。立つ場所の道筋も一緒に書く。"""
from .kimete import PAIRS


def clips():
    out = {}
    for f in PAIRS.values():
        p = f()
        p.save()
        for c in (p.a, p.v):
            if c is not None:
                out[c.path.split('/')[-1]] = c
    return out
