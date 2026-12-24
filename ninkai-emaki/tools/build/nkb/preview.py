"""下見描画。実機と同じモデルで描く(tools/art/scene.py)。NK_ART=別worktreeのtools で、まだ取り込んでいない建材でも試せる"""
from art import scene
from art.scene import iso, persp, sheet  # noqa: F401

from .state import AIR


def blocks(c, ground=None, pad=6, y=-1):
    """設計図 → scene の辞書。ground を渡すと周りに地面を敷く"""
    o = {p: s.key for p, s in c.b.items() if s is not AIR and s.id not in ("structure_block", "light", "structure_void")}
    if ground:
        x0, _, z0, x1, _, z1 = c.bounds()
        for x in range(x0 - pad, x1 + pad + 1):
            for z in range(z0 - pad, z1 + pad + 1):
                if (x, y, z) not in c.b:
                    o[x, y, z] = ground
    return scene.settle(o)


def shot(c, cam, path=None, size=(1280, 720), time="day", ground="minecraft:grass_block", pad=6, **kw):
    b = c if isinstance(c, dict) else blocks(c, ground, pad)
    im = scene.render(b, cam, size=size, time=time, **kw)
    if path:
        im.save(path)
    return im
