"""七忍夜叉の得物の絵"""
from soubi_mei_art import ken
from sprite import R, Sprite, ramp

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


@item
def amayami():
    s = Sprite()
    a = ken(s, (1.6, 30.4), 30.0, 2.7, 1.3, 9.6, ramp('#0c1420 #25384a #5c8296 #bcdfea'), ramp('#16202e #42586c #8aa8b8 #d4eaf2'), ramp('#8cb4c4 #cfeaf4 #f2fcff #ffffff'), None, tw=2.3, guard=5.6, tsuba=R.DARKSTEEL, hab=R.STEEL, wave=.5, hi=.18)
    # 刃を伝う雨粒と、水浅葱の下げ緒
    s.dots([tuple(int(q) for q in a.p(u, .6)) for u in (17, 24.5, 32)], '#e8fbff')
    s.dots([tuple(int(q) for q in a.p(8.6, v)) for v in (-1.9, 1.9)], '#7fc4d8')
    return s.edge()
