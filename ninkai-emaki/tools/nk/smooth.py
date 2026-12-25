"""滑らかさの検査（docs/MOTION.md 2-2）。クリップ、または film.py と同じ書き方のつながりを 60 fps で読んで、引っかかる所を挙げる。

    python3 tools/nk/smooth.py combo_1 combo_2 'sword_*'                # 1本ずつ
    python3 tools/nk/smooth.py --chain combo_1@9 combo_2@10 combo_3     # つなげて
    python3 tools/nk/smooth.py --live tai combo_1                       # 書き出す前の clips_tai.py を見る

挙げる物
  速い   打ちの外で手先・足先が 1 こまに 1.6 px 以上動く。打ち = 山が 2.6 px 以上で 3.2 tick 以内の、ひと続きの速い区間（--hit 5,14 で当たりの時刻も書ける）
  急     速さが前のこまから急に変わる（打ちの前後 1 tick は除く。打ちの止まりは「決め」なので良い）
  滑る   床についた足が横へ動く（走りは --speed px/tick を渡す。--live なら clip の speed を使う）
  止まる 0.15 秒以上、体のどこもまったく動かない
クリップ側に書ける印: c.hits=(8.5,) 当たり・床や壁に打つ時刻、c.drag=True 足を引きずってよい（倒れる・宙・加算）、c.side 横歩きの速さ。
何も無ければ「よし」。終了コードは引っかかった本数。"""
import argparse
import glob
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

import numpy as np

from nk import ASSETS
from nk.anim import BONES
from nk.film import Chain
from nk.mathx import skeleton

TIPS = {'右手': ('forearm_r', (6, 12, 0)), '左手': ('forearm_l', (-6, 12, 0)), '右足': ('shin_r', (1.9, 0, 0)), '左足': ('shin_l', (-1.9, 0, 0)), '頭': ('head', (0, 28, 0)), '胸': ('chest', (0, 20, 0)), '腰': ('hips', (0, 12, 0))}
FAST, PEAK, LONG, JERK, SLIP, STILL = 1.6, 2.6, 3.2, 1.0, .16, .004


def _runs(mask):
    out, a = [], None
    for i, m in enumerate(list(mask) + [False]):
        if m and a is None:
            a = i
        elif not m and a is not None:
            out.append((a, i))
            a = None
    return out


def check(chain, speed=0.0, hits=(), loop=False, side=0.0, drag=False):
    """→ [(種類, 文)]"""
    n = max(2, int(chain.length * 3 + 1e-6))
    ts = np.arange(n + 1) / 3
    P = {k: [] for k in TIPS}
    for t in ts:
        M = skeleton(BONES, chain.at(t))
        for k, (b, p) in TIPS.items():
            P[k].append((M[b] @ np.array([*p, 1.0]))[:3])
    P = {k: np.array(v) for k, v in P.items()}
    V = {k: np.diff(v, axis=0) for k, v in P.items()}
    S = {k: np.linalg.norm(v, axis=1) for k, v in V.items()}
    w, limbs = [], ('右手', '左手', '右足', '左足')
    strike = np.zeros(n, bool)
    for h in hits:
        strike |= (ts[1:] > h - 2.6) & (ts[1:] < h + .7)
    fast = []
    quick = FAST + 1.25 * abs(speed) / 3  # 走りの手足は、体の進みの分だけ速くてよい
    jerk = JERK + .5 * abs(speed) / 3
    for k in limbs:
        for a, b in _runs(S[k] > quick):
            pk, ln = S[k][a:b].max(), (b - a) / 3
            if pk >= PEAK and ln <= LONG:
                strike[max(0, a - 3):b + 3] = True
            else:
                fast.append((k, a, b, pk, ln))
    for k, a, b, pk, ln in fast:
        if not strike[a:b].all():
            w.append(('速い', f'{k} {ts[a]:.1f}〜{ts[b]:.1f}t 最大{pk:.1f}px/こま' + (f'（{ln:.1f}t 続く。打ちなら {LONG}t 以内に）' if pk >= PEAK else '')))
    for k in limbs + ('頭',):
        j = np.linalg.norm(np.diff(V[k], axis=0), axis=1)
        bad = (j > jerk) & ~(strike[1:] | strike[:-1])
        for a, b in _runs(bad):
            i = a + int(j[a:b].argmax())
            w.append(('急', f'{k} {ts[i + 1]:.1f}t で速さが {j[i]:.1f}px/こま 変わる'))
    for k in () if drag else ('右足', '左足'):
        y = P[k][:, 1]
        on = (y[1:] < .35) & (y[:-1] < .35)
        d = np.hypot(V[k][:, 0] - side / 3, V[k][:, 2] - speed / 3)
        for a, b in _runs(on & (d > SLIP)):
            if d[a:b].sum() > .5:
                w.append(('滑る', f'{k} {ts[a]:.1f}〜{ts[b]:.1f}t 床の上を {d[a:b].sum():.1f}px'))
    still = np.max([S[k] for k in S], axis=0) < STILL
    for a, b in _runs(still):
        if b - a >= 9:
            w.append(('止まる', f'{ts[a]:.1f}〜{ts[b]:.1f}t まったく動かない'))
    if loop:
        gap = max(np.linalg.norm(P[k][0] - P[k][-1]) for k in P)
        if gap > .3:
            w.append(('急', f'輪の継ぎ目で {gap:.1f}px 跳ぶ'))
    return w


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('clips', nargs='+')
    ap.add_argument('--chain', action='store_true')
    ap.add_argument('--fade', type=float, default=3)
    ap.add_argument('--live', default='')
    ap.add_argument('--speed', type=float, default=0)
    ap.add_argument('--hit', default='')
    a = ap.parse_args()
    live, hits = [g for g in a.live.split(',') if g], [float(v) for v in a.hit.split(',') if v]
    if a.chain:
        jobs = [(' → '.join(a.clips), a.clips)]
    else:
        names = []
        for c in a.clips:
            path = c if '/' in c else 'player/' + c
            names += sorted(os.path.relpath(p, os.path.join(ASSETS, 'nk_anims'))[:-5] for p in glob.glob(os.path.join(ASSETS, 'nk_anims', path + '.json'))) if '*' in c else [path]
        jobs = [(n, [n]) for n in names]
    bad = 0
    for title, items in jobs:
        c = Chain(items, a.fade, live)
        w = check(c, a.speed or c.speed, hits or c.hits, len(items) == 1 and c.parts[0][1].get('loop') == 'loop', c.side, c.drag)
        bad += bool(w)
        print(f'{title}: ' + ('よし' if not w else '') + ''.join(f'\n  {k}: {s}' for k, s in w))
    sys.exit(min(bad, 100))


if __name__ == '__main__':
    main()
