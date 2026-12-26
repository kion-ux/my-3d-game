"""gen_city.py の配置を、ボット (bot.cpp) が読む形で書き出す。  python export_bot.py 出力.txt [技,技...]"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "Blender"))
import math

import numpy as np

import gen_city as g

FLAG = {"NoHook": 1, "NoWallRun": 2, "Climb": 4}
HOUSE = ("SM_House", "SM_Warehouse", "SM_Cathedral", "SM_GuildHall", "SM_MarketHall", "SM_GateHouse", "SM_FarHouse")        # tw_level.look_of と同じ


def u(p):
    return "%.1f %.1f %.1f" % (p[0] * 100, -p[1] * 100, p[2] * 100)


def main(path, only):
    c, S, q = g.level()
    N = g.build_nav(c, q)
    H = g.seen_hooks(q, N, g.hooks(c, q))
    E, P = g.moves(c, q, N, H), np.array(N.n)
    f = open(path, "w")
    n = 0
    for i in c.items + c.dyn:
        # 敵や遠景, 当たりの無い物は除く。急な面が屋根材かどうかと、壁走り・フック禁止の印は実際の取り込みと同じ決め方
        k = c.kit.get(i.mesh, {})
        if i.tag in ("far", "water", "fall", "farhouse") or i.mesh not in c.geo:
            continue
        floor = k.get("floor", "Stone")
        roof = k.get("slope", "Roof" if i.mesh.startswith(HOUSE) else floor) == "Roof"
        flags = sum(FLAG.get(x, 0) for x in k.get("flags", []))
        M = i.mat()
        for v, t in c.geo[i.mesh]["ucx"]:
            w = v @ M[:3, :3].T + M[:3, 3]
            print("C", flags, int(roof), len(w), *(u(p) for p in w), file=f)
            n += 1
    for h in S:
        print("C 0 0", len(h), *(u(p) for p in h), file=f)
        n += 1
    cnt, seen = {}, set()
    for a in E:
        for b, t, how in E[a]:
            if (a, b, how) in seen or how in ("lift", "down") or only and how not in only:
                continue
            seen.add((a, b, how))
            pts, d = [], c.how.get((how, a, b))
            if how == "hook":
                pts = [(k, H[k]) for t, k in c.cand[(a, b)][:3]]
            elif how == "zip":
                pts = [(0, (x / 100, -y / 100, z / 100)) for x, y, z in d]
            elif how == "vent":
                pts = [(0, (d[3] / 100, -d[4] / 100, d[5] / 100))]
            elif how == "climb":
                r = math.radians(d[2])
                pts = [(0, (d[0], d[1], P[a][2])), (0, (math.cos(r) / 100, math.sin(r) / 100, 0))]
            p0 = np.array(d[:3]) if how == "vent" else P[a]
            print("L", a, b, how, N.k[a] + "-" + N.k[b], u(p0), u(P[b]), len(pts), *(f"{k} {u(p)}" for k, p in pts), file=f)
            cnt[how] = cnt.get(how, 0) + 1
    if not only:
        for (a, b), v in N.L.items():
            if v == "Walk" and N.k[a] != "Air" and N.k[b] != "Air" and (a < b or (b, a) not in N.L):
                print("G", a, b, v, u(P[a]), u(P[b]), file=f)
                cnt["lane"] = cnt.get("lane", 0) + 1
    print("hulls", n, "legs", cnt, "hook points", len(H))


if __name__ == "__main__":
    main(sys.argv[1], set(sys.argv[2].split(",")) if len(sys.argv) > 2 else None)
