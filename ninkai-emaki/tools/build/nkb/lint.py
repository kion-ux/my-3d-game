"""設計図の点検。浮いたブロック・支えの無い物・塞がれた戸・入れない部屋・床の抜け・暗い部屋・屋根の角・人の足元。"""
import re

from collections import deque

import numpy as np

from .rooms import is_door, passable
from .state import AIR, DIRS, HORIZ, OPP, S

LEDGE = ("carpet", "candle", "pressure_plate", "sapling", "flower_pot", "torch")
THIN = ("light", "structure_void")


def _top(s):
    """上に立てる高さ(段の中で 0..1)。None=立てない(通り抜ける)"""
    if s is None or s is AIR or passable(s) and not s.id.endswith("_carpet"):
        return None
    n = s.id
    if n.endswith("_carpet"):
        return .06
    if n.endswith("slab") or n == "engawa_ita":
        return .5 if s["type"] == "bottom" else 1
    if n.endswith("trapdoor"):
        return None if s["open"] == "true" else .19 if s["half"] == "bottom" else 1
    if n.startswith("potted") or n == "flower_pot":
        return .4
    if n.endswith("stairs") or n.startswith("yane") and n.count("_") > 1:
        return .5 if s["half"] != "top" else 1
    if n.endswith(("fence", "_wall")) or n in ("rankan", "kouran"):
        return 1.5
    if n in ("campfire",):
        return .44
    return 1

LADDER = ("ladder", "nawabashigo")
HANG = re.compile("chouchin_|oochouchin|tsuridourou")                    # 吊る灯り
STAND = ("andon", "andon_maru", "roji_andon", "shokudai", "teshoku", "kasuga_dourou", "yukimi_dourou", "oki_dourou", "kagaribi", "tsuji_andon")


def light(c):
    """(空の光, 灯りの光, 原点)"""
    from art import scene
    from .preview import blocks
    b = blocks(c)
    pk = scene.pack()
    keys = {}
    P = np.array(list(b), int)
    ids = np.array([keys.setdefault(t, len(keys)) for t in b.values()])
    tb = scene.Table(pk, [pk.state(t) for t in keys])
    org = P.min(0) - 2
    G = np.full(tuple(P.max(0) - org + 3), -1, np.int32)
    G[tuple((P - org).T)] = ids
    L = scene._light(G, tb.op, tb.emit, tb.occ, 15)
    return L[0], L[1], org


def walk(c, ground=-1):
    """外の地面から歩いて(1段の段差・半段・戸・梯子)行ける足元の集まり"""
    x0, _, z0, x1, y1, z1 = c.bounds()
    x0, z0, x1, z1 = x0 - 2, z0 - 2, x1 + 2, z1 + 2

    def at(x, y, z):
        s = c.get(x, y, z)
        return s if s is not None else (S("stone") if y <= ground else None)

    def stand(x, y, z):
        """マス (x,y,z) に足を置けるなら足の高さ、駄目なら None"""
        s, d = at(x, y, z), at(x, y - 1, z)
        if s is not None and s.id in LADDER:
            return y
        a = _top(s)
        if a is not None and a < 1:
            h = y + a
        elif a is None:
            b = _top(d)
            if b is None or b > 1 or b < 1:
                return None
            h = y
        else:
            return None
        for k in ((1,) if h == y else (1, 2) if h - y > .2 else (1,)):
            u = at(x, y + k, z)
            if not passable(u) and _top(u) is not None and not (k == 2 and h - y <= .2) and not (u.id.endswith("trapdoor") and u["half"] == "top" and u["open"] == "false" and h == y):
                return None
            if k == 1 and u is not None and (u.id == "lantern" or HANG.match(u.id)):
                return None
        return h
    seen = {}
    st = deque()
    for x in (x0, x1):
        for z in range(z0, z1 + 1):
            st.append((x, ground + 1, z))
    for q in list(st):
        seen[q] = q[1]
    while st:
        x, y, z = st.popleft()
        h = seen[x, y, z]
        for d in HORIZ:
            a, b = x + DIRS[d][0], z + DIRS[d][2]
            if not (x0 <= a <= x1 and z0 <= b <= z1):
                continue
            for yy in (y + 1, y, y - 1, y - 2, y - 3):
                if (a, yy, b) in seen:
                    continue
                k = stand(a, yy, b)
                if k is not None and k - h <= 1.13 and (yy >= y or all(passable(at(a, t, b)) for t in range(yy + 1, y + 2))):
                    seen[a, yy, b] = k
                    st.append((a, yy, b))
        s = at(x, y, z)
        if s is not None and s.id in LADDER:
            for yy in (y + 1, y - 1):
                q = at(x, yy, z)
                if (x, yy, z) not in seen and (q is not None and q.id in LADDER or stand(x, yy, z) is not None or yy > y and passable(q)):
                    seen[x, yy, z] = yy
                    st.append((x, yy, z))
    return seen


def check(c, ground=-1, dark=5, full=True):
    """見つけた問題を [(種類, 座標, 説明)] で返す"""
    out = []
    say = lambda k, p, t="": out.append((k, p, t))
    b = {p: s for p, s in c.b.items() if s is not AIR and s.id not in THIN}

    # 浮き: 斜め(辺で接する)までつながりを認め、地面から届かない塊を挙げる
    nb = [(i, j, k) for i in (-1, 0, 1) for j in (-1, 0, 1) for k in (-1, 0, 1) if 0 < abs(i) + abs(j) + abs(k) < 3]
    seen = {p for p in b if p[1] <= ground or p[1] == ground + 1 and (p[0], ground, p[2]) not in c.b}
    st = list(seen)
    while st:
        x, y, z = st.pop()
        for i, j, k in nb:
            q = (x + i, y + j, z + k)
            if q in b and q not in seen:
                seen.add(q)
                st.append(q)
    for p in sorted(set(b) - seen)[:12]:
        say("浮き", p, b[p].id)

    for (x, y, z), s in b.items():
        n = s.id
        dn, up = c.get(x, y - 1, z), c.get(x, y + 1, z)
        if n.endswith(LEDGE) and not n.endswith("wall_torch") and (_top(dn) or 0) < 1 and not (dn is None and y - 1 <= ground):
            if not (n.endswith("carpet") and dn is not None and dn is not AIR):
                say("支え", (x, y, z), f"{n} の下が {dn}")
        if n in ("lantern", "soul_lantern") or HANG.match(n) or n in STAND:
            if s["hanging"] == "true" or HANG.match(n) and s["face"] in (None, "ceiling"):
                if up is None or up is AIR or passable(up) or up.id.endswith("slab") and up["type"] == "top" or up.id.endswith("trapdoor") and up["half"] != "bottom" and up["open"] != "true":
                    say("支え", (x, y, z), f"吊り灯りの上が {up}")
            elif s["face"] != "wall" and s["part"] in (None, "0") and (_top(dn) or 0) < 1 and not (dn is None and y - 1 <= ground):
                say("支え", (x, y, z), f"置き灯りの下が {dn}")
        if n.startswith("hoshi_") and (up is None or up is AIR or passable(up)):
            say("支え", (x, y, z), f"干し物の上が {up}")
        if n.startswith("noren"):
            f = s["facing"]
            bk = c.get(x - DIRS[f][0], y, z - DIRS[f][2])
            if (up is None or up is AIR) and (bk is None or bk is AIR):
                say("支え", (x, y, z), "暖簾を掛ける所が無い")
        if is_door(s):
            o = c.get(x, y + (1 if s["half"] == "lower" else -1), z)
            if o is None or o.name != s.name or o["half"] == s["half"]:
                say("戸", (x, y, z), "上下がそろっていない")
            elif s["half"] == "lower":
                if (_top(dn) or 0) < 1 and not (dn is None and y - 1 <= ground):
                    say("戸", (x, y, z), f"下が {dn}")
                f = s["facing"]
                for d in (f, OPP[f]):
                    a = [c.get(x + DIRS[d][0], y + k, z + DIRS[d][2]) for k in (0, 1)]
                    if not c.meta.get("deco_doors") and not all(passable(t) or (_top(t) or 0) <= .5 and k == 0 or t.id in ("rankan", "kouran") for k, t in enumerate(a)):
                        say("戸", (x, y, z), f"{d} 側が塞がっている ({a[0]}/{a[1]})")

    # 屋根の角: 書いた角と、隣から決まる角の食い違い
    from art import scene
    from blocks import kinds
    raw = {p: s.key for p, s in b.items()}
    pk = scene.pack()
    st2 = {p: pk.state(t) for p, t in raw.items() if "facing=" in t and "half=" in t and ("stairs" in t or "yane" in t or "koubai" in t)}
    kind = lambda s: s.info.kind if s.info else "stairs"
    at = lambda p, d: st2.get((p[0] + DIRS[d][0], p[1] + DIRS[d][1], p[2] + DIRS[d][2]))
    bad = 0
    for p, s in st2.items():
        w = kinds._stair(p, s, st2, at, kind)
        if s.props.get("shape", w) != w and s.props["shape"] != "straight" and "yane" in s.id:      # 入母屋の裾の継ぎ目は真っすぐが正しい
            bad += 1
            if bad <= 4:
                say("屋根角", p, f"{s.id} {s.props['facing']} {s.props['shape']} ⇔ {w}")
    if bad > 4:
        say("屋根角", None, f"ほか {bad - 4}")
    if not full:
        return out

    # 歩ける所と部屋
    ok = walk(c, ground)
    c.meta["_walk"] = ok
    inside = {}
    x0, _, z0, x1, y1, z1 = c.bounds()
    lit = light(c)
    L = lambda p, i: int(lit[i][tuple(np.subtract(p, lit[2]))])
    roofed = lambda x, y, z: any(c.solid(x, k, z) for k in range(y + 2, y1 + 1))
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(ground + 1, y1 + 1):
                s, d = c.get(x, y, z), c.get(x, y - 1, z)
                if passable(s) and passable(c.get(x, y + 1, z)) and (_top(d) or 0) == 1 and roofed(x, y, z) and L((x, y, z), 0) < 13 and (c.get(x, y, z) is not None):
                    inside[x, y, z] = L((x, y, z), 1)
    group = set(inside)
    while group:
        p = group.pop()
        g, st = [p], [p]
        while st:
            x, y, z = st.pop()
            for d in HORIZ:
                q = (x + DIRS[d][0], y, z + DIRS[d][2])
                if q in group and not is_door(c.get(*q)):
                    group.discard(q)
                    g.append(q)
                    st.append(q)
        if len(g) < 3:
            continue
        m = sorted(g)[len(g) // 2]
        reach = [q for q in g if q in ok]
        if not reach and not any(a[0] <= m[0] <= a[3] and a[1] <= m[1] <= a[4] and a[2] <= m[2] <= a[5] for a in c.meta.get("sealed", [])):
            say("入れない", m, f"{len(g)}マスの部屋へ歩いて行けない")
        dk = [q for q in g if inside[q] + 0 < dark and L(q, 0) < 9]
        if len(dk) > max(2, len(g) * .12):
            say("暗い", sorted(dk)[len(dk) // 2], f"{len(g)}マス中 {len(dk)}マスが明るさ{dark}未満")
        z0_ = [q for q in g if inside[q] == 0 and L(q, 0) == 0]
        if z0_:
            say("湧き", z0_[0], f"明るさ0が {len(z0_)}マス")
    for k, p, d in c.marks:
        if k == "npc":
            if p not in ok:
                say("人", p, f"{d.get('role')} の足元へ歩いて行けない / 立てない")
            if c.solid(*p) and not c.get(*p).id.endswith("carpet"):
                say("人", p, f"目印の場所に {c.get(*p)}")
    return out


def heights():
    """丈のある建材の段数 {名: 段}"""
    import glob
    import json
    import os
    d = os.path.join(os.path.dirname(__file__), "../../../src/main/resources/ninkai_blocks/*.json")
    return {k: v.get("height", 2) for f in glob.glob(d) for k, v in json.load(open(f, encoding="utf-8")).get("blocks", {}).items() if v["kind"] in ("tall", "tall_lamp", "strike")}


def tall(c):
    """段の抜けた灯籠・辻行灯(上の段が無いと灯らない)"""
    h, out = heights(), []
    for (x, y, z), s in c.b.items():
        if s.id in h and s["part"] is not None:
            k = int(s["part"])
            for j in (k - 1, k + 1):
                o = c.get(x, y + j - k, z)
                if 0 <= j < h[s.id] and not (o and o.id == s.id and o["part"] == str(j)):
                    out.append(("丈", (x, y, z), f"{s.id} の {j} 段目が無い"))
    return out


def report(name, c, **kw):
    r = check(c, **kw) + tall(c)
    n = len(c.b)
    print(f"[{name}] {n}マス 問題{len(r)}")
    for k, p, t in r[:40]:
        print("   ", k, p, t)
    return r
