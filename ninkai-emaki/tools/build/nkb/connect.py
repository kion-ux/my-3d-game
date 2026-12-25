"""隣で決まる形(階段・屋根の角、柵・欄干・塀・板ガラス、真壁の柱、畳の縁…)を、実機と同じ規則で確定させる。"""
from .state import AIR, S

SKIP = ("structure_block", "light", "structure_void", "barrier")


def resolve(c):
    from art import scene
    raw = {p: s.key for p, s in c.b.items() if s is not AIR and s.id not in SKIP}
    for p, t in scene.settle(raw).items():
        if t != raw[p]:
            c.b[p] = S(t)
    # 扉の上下・左右の蝶番は書いた通りに残る。向かい合う2枚が同じ蝶番なら直す
    return c
