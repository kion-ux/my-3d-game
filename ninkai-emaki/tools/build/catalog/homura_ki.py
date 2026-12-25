"""焔ノ里の木。桜3本・欅2本・松2本。集落の scatter(where=green)に混ぜる。葉は枝先ごとの小さな塊で、ふちが欠ける。"""
from nkb import Canvas, yard
from nkb.catalog import blueprint


def tree(name, f, r=1):
    def g():
        c = Canvas()
        f(c)
        c.meta.update(lot=(0, 0, r - 1, r - 1), door=0)
        return c
    return blueprint("homura/ki_" + name, foundation="none", soft=True, clear=False)(g)


tree("sakura1", lambda c: yard.ki(c, 0, 0, 0, "sakura", 4, 4, 3))
tree("sakura2", lambda c: yard.ki(c, 0, 0, 0, "sakura", 3, 3, 11))
tree("sakura3", lambda c: yard.ki(c, 0, 0, 0, "sakura", 5, 4.6, 22, big=True), 2)
tree("keyaki1", lambda c: yard.ki(c, 0, 0, 0, "keyaki", 6, 4, 5))
tree("keyaki2", lambda c: yard.ki(c, 0, 0, 0, "keyaki", 7, 4.6, 17, big=True), 2)
tree("matsu1", lambda c: yard.matsu(c, 0, 0, 0, 7, 1))
tree("matsu2", lambda c: yard.matsu(c, 0, 0, 0, 6, 2, lean=(0, 1)))
