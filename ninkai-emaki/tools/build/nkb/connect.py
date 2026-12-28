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


def ochitsuki(c, only="yane"):
    """屋根の角を、実機で隣から決まる形に合わせる。棟どうしを突き合わせた谷の端で使う(書いた角と食い違うと、更新で形が変わる)"""
    from art import scene
    from blocks import kinds

    from .state import DIRS, S
    pk = scene.pack()
    st = {p: pk.state(s.key) for p, s in c.b.items() if "facing=" in s.key and "half=" in s.key and ("stairs" in s.key or "yane" in s.key or "koubai" in s.key)}
    at = lambda p, d: st.get((p[0] + DIRS[d][0], p[1] + DIRS[d][1], p[2] + DIRS[d][2]))
    for p, s in st.items():
        w = kinds._stair(p, s, st, at, lambda q: q.info.kind if q.info else "stairs")
        if only in s.id and s.props.get("shape", w) not in (w, "straight"):
            c.b[p] = S(c.b[p], shape=w)
