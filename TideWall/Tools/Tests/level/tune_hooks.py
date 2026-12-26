"""届かないフックの点を、実際の移動コードで確かめながら縁の上へ移す。

  python tune_hooks.py 入力.txt 結果.txt ボット     → Tools/Blender/gen_city_hooks.json

続けて、フックで届くのに乗れない事の多い行き先には、まわりの縁に新しい点を足して試し、10 回中 7 回以上乗れた点だけを残す。

点が縁より 40 cm 以上低いと、根元まで巻いても腕が縁に届かず落ちる。近くの上向きの面の縁を候補にして、
その点を使う道をボットに走らせ、一番よく乗れた候補へ移す。どれでも乗れない点は消す (ぶら下がるための吊り輪は残す)。
"""
import json
import math
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "Blender"))
import gen_city as g
import numpy as np
from mathutils import Vector


def ue(p):
    return "%.1f %.1f %.1f" % (p[0] * 100, -p[1] * 100, p[2] * 100)


def tops(q, x, y, z0, z1):
    """柱 (x, y) にある上向きの面の高さ。上に 1.7 m の空きがあるものだけ"""
    out, z = [], z1
    for _ in range(8):
        h = q.t.ray_cast(Vector((x, y, z)), Vector((0, 0, -1)), z - z0)
        if h[0] is None:
            break
        if h[1].z > .7 and q.clear((x, y, h[0].z + .05), (x, y, h[0].z + 1.7)):
            out.append(h[0].z)
        z = h[0].z - .04
    return out


def fly(bot, cards, jobs):
    """jobs: [(札, ボットの行の残り)] を 2 つに分けて走らせ、札ごとに (2 つ以上の乗り方で成功, 成功の数, 本数) を返す"""
    with open("tune.txt", "w") as f:
        f.writelines(cards)
        for n, (k, row) in enumerate(jobs):
            print("L", n, 0, "hook", "tune", row, file=f)
    run = [subprocess.Popen([bot, "tune.txt", str(i), "2"], stdout=subprocess.PIPE, text=True) for i in range(2)]
    win = defaultdict(lambda: [0, 0, 0])
    for r in run:
        for l in r.communicate()[0].splitlines():
            w = l.split()
            t, v = win[jobs[int(w[2])][0]], int(w[5].split("/")[0])
            t[0] += v >= 2
            t[1] += v
            t[2] += 1
    print("trials", len(jobs))
    return win


def ring(q, p):
    """行き先 p のまわりで、床や胸壁が外へ切れる縁"""
    out = []
    for a in np.arange(0, 6.28, .393):
        d = np.array((math.cos(a), math.sin(a)))
        last = None
        for r in np.arange(.6, 6.2, .3):
            t = [z for z in tops(q, *(p[:2] + d * r), p[2] - .4, p[2] + 1.7)]
            if not t:
                break
            last = (r, max(t))
        if last is None or last[0] > 5.7:
            continue
        o = p[:2] + d * (last[0] + 1.2)
        h = q.t.ray_cast(Vector((*o, last[1] - .07)), Vector((*(-d), 0)), 2.0)
        if h[0] is not None and h[1].dot(Vector((*d, 0))) > .5:
            out.append((np.array(h[0]) + np.append(d, 0) * .01, d))
    return out


def grow(q, legs, use, res, fix, bot, cards):
    """乗れない事の多い行き先へ点を足す"""
    P, by = {}, defaultdict(lambda: [0, 0])
    for w in (l.split() for l in open(legs) if l[0] == "L"):
        for i, k in ((1, 5), (2, 8)):
            P[w[i]] = np.array((float(w[k]), -float(w[k + 1]), float(w[k + 2]))) / 100
    for r in (l.split() for l in open(res)):
        if r[1] == "hook":
            by[r[3]][0] += int(r[5].split("/")[0]) >= 2
            by[r[3]][1] += 1
    weak = [b for b, (ok, n) in by.items() if n >= 6 and ok < .6 * n]
    jobs, spot = [], {}
    for b in weak:
        for m, (e, d) in enumerate(ring(q, P[b])):
            src = [a for a, o in P.items() if 8 < np.linalg.norm(o - e) < 46 and e[2] > o[2] - 3 and (o - e)[:2] @ d > 0 and q.clear(o + (0, 0, 1.45), e + np.append(d, 0) * .1)]
            src.sort(key=lambda a: hash((a, b, m)) % 997)
            for a in src[:10]:
                jobs.append(((b, m), "%s %s 1 0 %s" % (ue(P[a]), ue(P[b]), ue(e))))
                spot[(b, m)] = e
    win = fly(bot, cards, jobs)
    for b in weak:
        got = []
        for v, k in sorted(((win[k][0] / win[k][2], k) for k in spot if k[0] == b and win[k][2] >= 4), reverse=True):
            if v >= .7 and all(np.linalg.norm(spot[k] - g_) > 2 for g_ in got) and len(got) < 3:
                got.append(spot[k])
        top_ = max((win[k][0] / win[k][2] for k in spot if k[0] == b and win[k][2] >= 4), default=-1)
        print("target", P[b].round(1), "%d/%d" % tuple(by[b]), "best %.2f" % top_, "new points", [x.round(2).tolist() for x in got])
        for x in got:
            if all(np.linalg.norm(x - k) > .5 for k in fix["add"]):
                fix["add"].append([round(float(v), 3) for v in x])


def main(legs, res, bot):
    c, S, q = g.level()
    fix = json.loads(g.HOOKFIX.read_text()) if g.HOOKFIX.exists() else {"move": {}, "add": []}
    raw = {g.hook_key(m if len(m) else k.split(",")): k for k, m in fix["move"].items()}      # 今の位置 → 元の鍵
    leg = {(w[1], w[2]): w for w in (l.split() for l in open(legs)) if w[0] == "L" and w[3] == "hook"}
    use, rate = defaultdict(list), defaultdict(lambda: [0, 0])
    for r in (l.split() for l in open(res)):
        if r[1] != "hook":
            continue
        w = leg[(r[2], r[3])]
        for i in range(int(w[11])):
            p = tuple(float(v) for v in w[13 + 4 * i:16 + 4 * i])
            use[p].append(w)
            if w[12 + 4 * i] == r[4]:
                won = int(r[5].split("/")[0]) >= 2
                rate[p][0] += won
                rate[p][1] += 1
    bad = [p for p, (ok, n) in rate.items() if ok < .75 * n]
    print("points used", len(use), "weak", len(bad))
    cards = [l for l in open(legs) if l[0] == "C"]
    jobs, meta = [], {}
    for p in bad:
        P = np.array((p[0], -p[1], p[2])) / 100
        cand = [P]
        mean = np.mean([(float(w[8]) / 100, -float(w[9]) / 100) for w in use[p]], 0) - P[:2]
        dirs = [-mean / (np.hypot(*mean) + 1e-6)] + [np.array(d) for d in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        for d in dirs[:1] if np.hypot(*mean) > 1.2 else dirs:
            for back in (0, -.35, -.7, -1.1, -1.6):
                x, y = P[:2] + d * back
                for z in tops(q, x, y, P[2] - .3, P[2] + 3.4):
                    # その面の外側の縁を、外から水平に探す
                    o = np.array((x, y)) + d * 2.4
                    h = q.t.ray_cast(Vector((*o, z - .07)), Vector((*(-d), 0)), 4.0)
                    if h[0] is not None and h[1].dot(Vector((*d, 0))) > .5:
                        e = np.array(h[0]) + np.append(d, 0) * .01
                        if all(np.linalg.norm(e - k) > .2 for k in cand):
                            cand.append(e)
        ws = sorted(use[p], key=lambda w: hash((w[1], w[2])) % 1000)[:14]
        for k, e in enumerate(cand[:9]):
            for w in ws:
                jobs.append(((p, k), " ".join((*w[5:11], "1 0", ue(e)))))
        meta[p] = cand
    win = fly(bot, cards, jobs)
    moved = dropped = 0
    for p in bad:
        P = np.array((p[0], -p[1], p[2])) / 100
        s = [(win[(p, k)][0] / max(1, win[(p, k)][2]), win[(p, k)][1], -k) for k in range(len(meta[p][:9])) if (p, k) in win]
        best = max(s)
        key = raw.get(g.hook_key(P), g.hook_key(P))
        k = -best[2]
        own = [a for a in fix["add"] if g.hook_key(a) == g.hook_key(P)]
        if own:                                                 # 前の回に足した点。だめなら外す
            if best[0] < .6:
                fix["add"].remove(own[0])
                dropped += 1
            continue
        if best[0] < .4:
            fix["move"][key] = []
            dropped += 1
        elif k:
            fix["move"][key] = [round(float(v), 3) for v in meta[p][k]]
            moved += 1
        print(key, "->", fix["move"].get(key, "keep"), "rate %.2f -> %.2f" % (s[0][0], best[0]))
    grow(q, legs, use, res, fix, bot, cards)
    fix["move"] = dict(sorted(fix["move"].items()))
    g.HOOKFIX.write_text(json.dumps(fix, separators=(",", ":")).replace('],"', '],\n"'))
    print("moved", moved, "dropped", dropped)


if __name__ == "__main__":
    main(*sys.argv[1:4])
