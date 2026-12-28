"""七つ道具の持ち主七人の、月の影 nananin.png。python3 tools/yasha/tetsu_kage.py
1024x512。横に七人（128px ずつ。弥平・岩松・小夜・蓑助・お藤・源七・千代）、縦に 128px ずつ: 立ち姿（得物つき）・打つ姿・歩み一・歩み二。明るさは面の起伏、a は形。
立つ・打つ姿は、体の芯が横の 0.66 の所（歩みは真ん中）。128px = 54/16 ブロック、足元は下から 0.115
"""
import math
import multiprocessing as mp
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..'))
sys.path.insert(0, os.path.join(HERE, '../items'))
import numpy as np  # noqa: E402
from PIL import Image  # noqa: E402

OUT = os.path.join(HERE, '../../src/main/resources/assets/ninkai/textures/yasha/nananin.png')
# 名・体・丈・部品・道具・立つ・打つ・向き
HITO = [
    ('弥平', 'lean', 1.04, 'hair/ponytail outer/haori top/kosode bottom/hakama head/hachimaki', 'naginata', 'yari_kamae@0', 'yari_2@6', -38),
    ('岩松', 'stout', 1.10, 'hair/spiky outer/vest top/sleeveless bottom/momohiki beard/full', 'masakari', 'oomono_kamae@0', 'oomono_3@12', -30),
    ('小夜', 'slim', .92, 'hair/long outer/tasuki top/kosode bottom/hakama head/hachimaki', 'yari', 'yari_kamae@0', 'yari_1@6', -40),
    ('蓑助', 'normal', .98, 'outer/mino head/kasa top/noragi bottom/momohiki', 'kusari', 'kusari_kamae@0', 'kusari_1@5', -26),
    ('お藤', 'normal', .98, 'hair/shimada top/kimono outer/apron head/hokkamuri', 'sasumata', 'yari_kamae@0', 'yari_f1@6', -44),
    ('源七', 'stout', 1.16, 'hair/bob outer/happi top/hadanugi bottom/half head/nejiri', 'kanabou', 'oomono_kamae@0', 'oomono_2@9', -30),
    ('千代', 'slim', .94, 'hair/elder top/kimono outer/haori', 'yumi', 'nanatsu_tame_hold@0', 'nanatsu_tame@5', -58),
]


def _held(name, pose, M):
    import oi_models as O
    from nk.mathx import HUMANOID, skeleton
    from nk.render import Mesh
    m = O.dougu(name)
    m.finish(verbose=False)
    me = Mesh(m)
    bad = ('ore', 'hibi') + (('root_ya',) if name == 'yumi' else ())
    k = np.array([not str(b).startswith(bad) for b in me.t['bone']])
    n = len(k)
    me.t = {a: (np.asarray(v)[k] if hasattr(v, '__len__') and len(v) == n else v) for a, v in me.t.items()}
    me.bi, me.P, me.N = me.bi[k], me.t['P'], me.t['N']
    S = np.eye(4)
    S[:3, :4] = np.asarray(skeleton([(a, b, np.array(c, float), np.zeros(3)) for a, b, c in HUMANOID], pose)['item_r'])[:3, :4]
    T = np.eye(4)
    T[:3, 3] = (6, 13.2, 0)
    return me, None, M @ S @ T


def one(a):
    from nk.content import people as P
    from nk.render import Cam, render
    P.load_content()
    i, k = a
    n, build, h, parts, tool, tatsu, utsu, yaw = HITO[i]
    lk = P.compose('hyakushou', 3 + i, 'homura')
    lk.update(build=build if build in P.BUILDS else 'normal', parts=['under/cloth', 'feet/waraji' if 'feet/waraji' in P.PARTS else 'feet/zori'] + parts.split(), scale=h, stoop=6.0 if n == '千代' else 0)
    lk['parts'] = [q for q in lk['parts'] if q in P.PARTS]
    c, t = (tatsu, utsu, ARUKI + '@0', ARUKI + '@%g' % HAN)[k].split('@')
    pose = P.pose_of(c, float(t))
    M = np.diag([h, h, h, 1.])
    ms = [(m, pose, M) for m in P.look_meshes(lk)]
    if k < 2:
        ms.append(_held(tool, pose, M))
    bg = ((255, 0, 255), (255, 0, 255))
    im = render(ms, Cam(yaw if k < 2 else -90, 3, 83.1, (0, 21, 0), 36), (1024, 512), ground=False, bg=bg)
    p = np.asarray(im.convert('RGB')).astype(float)
    x0 = int(512 - 512 * (.66 if k < 2 else .5))
    p = p[:, x0:x0 + 512]
    al = (np.abs(p - (255, 0, 255)).sum(-1) > 60) * 255.
    g = p @ (.3, .59, .11)
    q = np.dstack([g * al / 255, al])
    q = q.reshape(128, 4, 128, 4, 2).mean((1, 3))
    a_ = np.where(q[..., 1] > 96, 255, 0)
    g = np.where(q[..., 1] > 0, q[..., 0] / np.maximum(q[..., 1] / 255, .01), 0)
    v = a_ > 0
    lo, hi = np.percentile(g[v], (4, 96))
    g = np.clip((g - lo) / (hi - lo), 0, 1) * 190 + 65
    ed = v & ~(np.roll(v, 1, 1) & np.roll(v, -1, 1) & np.roll(v, 1, 0) & np.roll(v, -1, 0))   # 縁は月の光
    g[ed] = 255
    return i, k, np.dstack([g, g, g, a_]).clip(0, 255).astype(np.uint8)


ARUKI, HAN = 'aruki', 10
if __name__ == '__main__':
    with mp.Pool(4) as p:
        R = p.map(one, [(i, k) for i in range(7) for k in range(4)], chunksize=1)
    o = np.zeros((512, 1024, 4), np.uint8)
    for i, k, im in R:
        o[128 * k:128 * k + 128, 128 * i:128 * i + 128] = im
    Image.fromarray(o, 'RGBA').save(OUT)
    print('nananin.png')
