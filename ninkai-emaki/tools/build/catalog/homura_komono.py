"""焔ノ里の道端の小物と広場の井戸。集落の scatter に混ぜて使う。どれも向きと数を変えてあり、並んでも同じに見えない。"""
from nkb import Canvas, S, gable, pal, yard
from nkb.catalog import blueprint

P = pal("homura")


def small(name, *cells, **meta):
    """小物1つ: (x, y, z, 状態) の並び"""
    def f():
        c = Canvas()
        for x, y, z, s in cells:
            c.set(x, y, z, s)
        return c
    return blueprint("homura/" + name, foundation="none", **meta)(f)


def furn(name, x=0, y=0, z=0):
    return [(x, y + i, z, s) for i, s in enumerate(P.furn(name))]


@blueprint("homura/ido", foundation="none")
def ido():
    """広場の井戸: 石の井桁、瓦の小屋根、滑車と釣瓶、洗い桶"""
    c = Canvas()
    c.fill(-1, -1, -1, 3, -1, 3, "ninkai:shikiishi")
    yard.ido(c, 0, 0, 0, P)
    c.set(3, 0, 2, P.furn("oke")[0]); c.set(-1, 0, 2, "barrel[facing=up]"); c.set(-1, 0, 0, P.furn("roji")[0])
    c.mark("mizu", 1, 0, 3, face="north")
    return c


@blueprint("homura/michi_akari", foundation="none")
def michi_akari():
    """辻行灯"""
    c = Canvas()
    for i in (0, 1, 2):
        c.set(0, i, 0, f"ninkai:tsuji_andon[facing=south,part={i},lit=true]")
    return c


small("michi_tourou", *furn("tourou"))
small("michi_okidourou", (0, 0, 0, "ninkai:oki_dourou[lit=true]"), (1, 0, 0, "fern"))
# 置き方は種類・向き・高さをすべて変える。角材の山・樽の列のような「同じ物の並び」を作らない
small("michi_taru", (0, 0, 0, "barrel[facing=up]"), (1, 0, 0, "barrel[facing=south]"), (0, 1, 0, P.furn("tsubo")[0]), (0, 0, 1, P.furn("oke")[0]))
small("michi_sakadaru", (0, 0, 0, "barrel[facing=up]"), (1, 0, 0, "barrel[facing=up]"), (0, 1, 0, "barrel[facing=up]"), (2, 0, 0, "potted_fern"))
small("michi_hachi", (0, 0, 0, "potted_cherry_sapling"), (1, 0, 0, P.furn("take_hachi")[0]), (2, 0, 0, "potted_lily_of_the_valley"), (1, 0, 1, "potted_red_tulip"))
small("michi_hachi2", (0, 0, 0, "composter[level=8]"), (0, 1, 0, "pink_petals[flower_amount=4]"), (1, 0, 0, "potted_oak_sapling"), (1, 0, 1, "potted_oxeye_daisy"))
small("michi_tawara", (0, 0, 0, "ninkai:warataba[axis=x]"), (1, 0, 0, "barrel[facing=south]"))
small("michi_maki", (0, 0, 0, "oak_log[axis=z]"), (1, 0, 0, "spruce_log[axis=z]"), (2, 0, 0, "oak_log[axis=z]"), (1, 1, 0, "stripped_oak_log[axis=z]"))
small("michi_mizu", (0, 0, 0, P.furn("mizugame")[0]), (1, 0, 0, P.furn("oke")[0]), (2, 0, 0, "potted_fern"))
small("michi_dai", (0, 0, 0, "spruce_trapdoor[facing=south,half=top,open=false]"), (1, 0, 0, "spruce_trapdoor[facing=south,half=top,open=false]"), (0, 1, 0, "red_carpet"), (1, 1, 0, "red_carpet"), (2, 0, 0, P.furn("take_hachi")[0]))
