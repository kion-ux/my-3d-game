"""影遁の追加の術の、専用の模型。

    tools/dev/heavy.sh python3 tools/nk/content/fx_eiton_plus.py [名前…] [--view 出力先 [--quick]]

shouji / shouji_waku   障子 1枚と、敷居・鴨居・柱の枠
kagekiri_hasami        黒い和鋏。二枚の刃は ha_r ha_l の骨で開く
yoru_kyojin   夜の巨人。輪郭だけの人（中身の夜空は client の YoruGl が描く）。首巻の尾が長くなびく。原点は足元の中央、正面 -Z、背丈 127px。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk import ASSETS
from nk import paint as P
from nk import render as R
from nk.content.fx_beasts import Moves
from nk.content.fx_ougi import rings
from nk.mathx import bezier, euler, norm, skeleton, to_euler
from nk.model import Model, V

YORU = (0x04050C, 0x10132A, 0x2C3564)


def ji(tone=.5):
    return P.flat(YORU, tone, edge=.2)


def wa(b, secs, mat, segs):
    """両端を閉じた、なめらかな塊"""
    y0, y1 = secs[0], secs[-1]
    e = lambda q: (q[0], .05, .05, .05, *q[4:])
    return rings(b, [e(y0), *secs, e(y1)], mat, segs, smooth=True, density=1)


def tama(b, c, rx, ry, rz, mat, segs=16, n=9, front=1.0, **k):
    """卵形の塊。front=前のふくらみ"""
    s = [(c[1] + ry * math.cos(a), rx * max(.05, math.sin(a)), rz * max(.05, math.sin(a)) * front, rz * max(.05, math.sin(a)), 0, c[2], c[0]) for a in (math.pi * i / n for i in range(n + 1))]
    return rings(b, s, mat, segs, smooth=True, **k)


# ================================================================ 夜の巨人
HIZA, KATA, HIJI, TEKU = (-8.0, 34, -.5), (-14.6, 102, 0), (-17.4, 77, .5), (-18.4, 52, 0)
MOMO, ASHI = (-7.4, 64, 0), (-8.2, 4.4, 1)


def kyojin():
    m = Model('jutsu/yoru_kyojin', density=1, seed=31, max_size=512)
    g, k = ji(), dict(density=1, smooth=True)
    body = m.bone('body', None, (0, 66, 0))
    hara = m.bone('hara', 'body', (0, 76, 0))
    mune = m.bone('chest', 'hara', (0, 89, 0))
    kubi = m.bone('neck', 'chest', (0, 106, .8))
    atama = m.bone('head', 'neck', (0, 112, 0))
    wa(body, [(77, 8.4, 5.2, 5.4, 0), (71, 9.4, 5.8, 6.6, 0), (65, 10.4, 6.0, 7.6, 0), (59, 9.4, 5.6, 6.8, 0), (54, 4.6, 3.4, 3.6, 0)], g, 18)
    wa(hara, [(93, 10.2, 6.2, 6.2, 0), (86, 8.6, 5.4, 5.6, 0), (79, 8.0, 5.0, 5.2, 0), (72, 8.8, 5.2, 5.6, 0)], g, 18)
    wa(mune, [(109, 3.4, 3.2, 3.6, 0), (106.5, 7.4, 4.0, 5.0, 0), (103.6, 12.4, 5.2, 6.2, 0), (99, 14.0, 6.6, 7.0, 0), (94, 13.0, 7.0, 6.8, 0), (88, 10.4, 6.2, 6.0, 0), (83, 8.6, 5.2, 5.4, 0)], g, 18)
    kubi.tube([(0, 104, .8), (0, 110, .6), (0, 115, 0)], [3.8, 3.1, 3.2], g, segs=12, n=4, **k)
    tama(atama, (0, 120, -.4), 5.7, 8.0, 6.7, g, 18, 10, density=1)
    tama(atama, (0, 116.2, -2.2), 4.1, 4.6, 4.4, g, 14, 7, density=1)
    m.locator('kao', 'head', (0, 119, -6))
    m.locator('mune', 'chest', (0, 96, -7))
    m.locator('ooi', 'chest', (0, 96, 0))
    # 首巻
    mune.torus((0, 107.4, .6), 4.9, 2.1, g, segs=18, ring=8, axis='y', squash=1.0, density=1)
    tama(mune, (2.6, 107.0, 5.4), 2.6, 2.8, 2.4, g, 10, 6, density=1)
    for s, (dx, ln) in enumerate(((-1.6, 9.6), (3.4, 8.2))):
        pts = [(dx + (2.6 if s else -2.6) * i * .55, 107 - 3.0 * i, 6.0 + ln * i * .72) for i in range(8)]
        bs = m.chain(f'o{s}', 'chest', pts, dyn=dict(stiff=.10, damp=.86, grav=.10, drag=.62, limit=[34, 30, 26]))
        for i, b in enumerate(bs):
            a, c = V(pts[i]), V(pts[i + 1])
            w0, w1 = (3.3 + .30 * i, 3.6 + .30 * i) if i < 6 else (5.0, 2.2)
            b.tube([a - (c - a) * .06, (a + c) / 2, c + (c - a) * .06], [w0, (w0 + w1) / 2, w1], g, segs=8, n=2, squash=.16, up=(0, 1, .2), **k)
    # 袴の股
    tama(m.bones['body'], (0, 56, 0), 9.6, 11.0, 8.0, g, 14, 8, density=1)
    # 破れた羽織の裾
    for i in range(8):
        a = math.radians(24 + 45 * i)
        o, t = V(math.sin(a), 0, -math.cos(a)), V(math.cos(a), 0, math.sin(a))
        top, mid, low = V(0, 73, 0) + o * V(8.8, 0, 6.4), V(0, 60, 0) + o * V(12.6, 0, 10.0), V(0, 43 - 5 * (i % 3), 0) + o * V(16.0, 0, 13.6)
        b0 = m.bone(f'suso{i}_1', 'body', top, dyn=dict(stiff=.22, damp=.82, grav=.16, drag=.5, limit=[38, 10, 18]))
        b1 = m.bone(f'suso{i}_2', f'suso{i}_1', mid, dyn=dict(stiff=.14, damp=.84, grav=.16, drag=.6, limit=[40, 14, 22]))
        b0.surface([[p - t * w, p + o * .8, p + t * w] for p, w in ((top, 4.4), ((top + mid) / 2, 5.2), (mid, 6.0))], g, two_sided=True, density=1)
        b1.surface([[mid - t * 6.0, mid + o * .8, mid + t * 6.0], [(mid + low) / 2 - t * 5.6, (mid + low) / 2 + o * .8 + V(0, -2, 0), (mid + low) / 2 + t * 4.4], [low - t * 3.0 + V(0, 5, 0), low, low + t * 1.4 + V(0, 3, 0)]], g, two_sided=True, density=1)
    # 腕
    arm, fore, hand = m.bone('arm_r', 'chest', KATA), m.bone('fore_r', 'arm_r', HIJI), m.bone('hand_r', 'fore_r', TEKU)
    tama(arm, (-14.4, 100.6, 0), 5.0, 6.0, 5.2, g, 14, 8, density=1)
    arm.tube([(-13.4, 102, 0), (-15.6, 92, 0), HIJI], [4.6, 4.5, 3.9, 3.0], g, segs=14, n=6, **k)
    fore.tube([HIJI, (-18.0, 68, .3), TEKU], [3.0, 3.7, 3.3, 2.5, 1.9], g, segs=14, n=7, **k)
    x0, y0, z0 = TEKU
    wa(hand, [(y0 + 1.6, 1.9, 1.7, 1.7, 0, z0, x0), (y0 - 1.6, 3.0, 1.7, 1.7, .1, z0, x0), (y0 - 6.0, 4.5, 1.6, 1.8, .2, z0, x0), (y0 - 10, 4.7, 1.5, 1.7, .2, z0, x0), (y0 - 12, 4.2, 1.2, 1.3, .2, z0, x0)], g, 16)
    for i, (dx, ln, sp) in enumerate(((-3.6, 9.6, -8), (-1.2, 11.4, -2.5), (1.3, 10.8, 3), (3.6, 8.4, 9))):
        a, d = V(x0 + dx, y0 - 11.0, z0), V(math.sin(math.radians(sp)), -1, 0)
        q, f = a + d * ln * .50, a + d * ln
        y = m.bone(f'yubi{i}_r', 'hand_r', a)
        z = m.bone(f'saki{i}_r', f'yubi{i}_r', q)
        y.tube([a - d * 1.2, q + d * .4], [1.34, 1.12], g, segs=8, n=2, **k)
        z.tube([q - d * .3, (q + f) / 2, f], [1.13, .95, .42], g, segs=8, n=4, **k)
    a, q, f = V(x0 + 3.6, y0 - 3.4, z0 - .6), V(x0 + 7.0, y0 - 8.0, z0 - 1.4), V(x0 + 8.6, y0 - 12.6, z0 - 1.8)
    y, z = m.bone('oya0_r', 'hand_r', a), m.bone('oya1_r', 'oya0_r', q)
    y.tube([a + V(-1.8, 1.2, .4), a, q], [1.7, 1.8, 1.3], g, segs=8, n=4, **k)
    z.tube([q, f], [1.32, .5], g, segs=8, n=3, **k)
    m.locator('tanagokoro_r', 'hand_r', (x0, y0 - 8, z0 + 2.4))
    # 脚。裁着袴: 腿から膝下までゆったりふくらみ、脛で締まる
    momo, sune, ashi = m.bone('leg_r', 'body', MOMO), m.bone('shin_r', 'leg_r', HIZA), m.bone('foot_r', 'shin_r', ASHI)
    momo.tube([(-6.4, 67, .4), (-8.4, 50, -.4), HIZA], [7.2, 9.0, 9.8, 9.0], g, segs=18, n=7, **k)
    tama(momo, HIZA, 9.0, 9.0, 9.2, g, 14, 8, density=1)
    tama(momo, (-6.0, 63, .8), 6.4, 7.0, 6.8, g, 14, 7, density=1)
    sune.tube([HIZA, (-8.4, 26, 1.0), (-8.4, 19.5, 1.4)], [8.9, 9.3, 8.0, 3.7], g, segs=16, n=6, **k)
    sune.tube([(-8.4, 21.5, 1.4), ASHI], [3.7, 3.2, 2.5], g, segs=14, n=4, **k)
    ashi.tube([(-8.2, 3.6, 5.0), (-8.2, 4.6, 1.0), (-8.6, 3.0, -5.0), (-9.0, 1.8, -11.6)], [2.0, 3.0, 2.9, 2.7, 1.4], g, segs=12, n=8, squash=.8, **k)
    m.mirror(only=[n for n in m.order if n.endswith('_r')])
    m.collider('leg_r', MOMO, HIZA, 6.0)
    m.collider('leg_l', (-MOMO[0], *MOMO[1:]), (-HIZA[0], *HIZA[1:]), 6.0)
    return m


KY = None


class Sugata:
    """巨人の姿を、置きたい所（手首・足首・膝の向き・掌の向き）から解く。角度は to_json に書くそのままの向き（+x=後ろへ反る）"""

    def __init__(self):
        global KY
        KY = KY or kyojin()
        self.bones = [(n, p, v, r) for n, p, v, r in KY.bone_list() if not n.startswith(('o0', 'o1', 'suso'))]
        self.piv = {n: V(v) for n, _, v, _ in self.bones}

    def toku(self, near=None, **q):
        """q: body_pos, body hara chest neck head（前へ倒すのが正の (前, 右ひねり, 右傾き)） te_r/te_l（手首の行き先）
        hiji_r（肘の張る向き） yubi_r（指先の向き） hira_r（掌の向き） ashi_r（足首） hiza_r（膝の向き） tsuma_r（つま先の向き (x,y,z)） nigiri_r（指の曲がり） oya_r"""
        ps = {n: {'rot': V(-q[n][0], q[n][1], q[n][2])} for n in ('body', 'hara', 'chest', 'neck', 'head') if n in q}
        ps.setdefault('body', {})['pos'] = V(q.get('body_pos', (0, 0, 0)))
        near = near or {}

        def world():
            return skeleton(self.bones, ps)

        def aim(parent, a_b, b_b, child_ref_b, dirw, refw, name):
            """束縛で a→b を向く骨を、世界の dirw へ。child_ref_b は束縛での横の基準、refw は世界での基準"""
            R0 = world()[parent][:3, :3]
            f0 = norm(b_b - a_b)
            s0 = norm(np.cross(f0, child_ref_b))
            B0 = np.stack([f0, s0, np.cross(f0, s0)], 1)
            f1 = norm(dirw)
            s1 = np.cross(f1, refw)
            s1 = norm(s1) if np.linalg.norm(s1) > 1e-3 else norm(np.cross(f1, V(.3, .2, 1)))
            B1 = np.stack([f1, s1, np.cross(f1, s1)], 1)
            ps[name] = {'rot': to_euler(R0.T @ (B1 @ B0.T), near=near.get(name, (0, 0, 0)))}

        def two(parent, n0, n1, n2, tgt, pole, fwd):
            a, b, c = self.piv[n0], self.piv[n1], self.piv[n2]
            W = world()[parent]
            A = (W @ np.r_[a, 1])[:3]
            l0, l1 = np.linalg.norm(b - a), np.linalg.norm(c - b)
            d = V(tgt) - A
            L = min(np.linalg.norm(d), (l0 + l1) * .997)
            u = norm(d)
            pl = V(pole) - u * (V(pole) @ u)
            pl = norm(pl)
            ca = np.clip((l0 * l0 + L * L - l1 * l1) / (2 * l0 * L), -1, 1)
            E = A + u * l0 * ca + pl * l0 * math.sqrt(1 - ca * ca)
            T = A + u * L
            hinge = np.cross(u, pl)
            hb = V(1, 0, 0) * fwd
            aim(parent, a, b, hb, E - A, hinge, n0)
            aim(n0, b, c, hb, T - E, hinge, n1)
            return T
        for s in 'rl':
            g = 1 if s == 'r' else -1
            if f'te_{s}' in q:
                two('chest', f'arm_{s}', f'fore_{s}', f'hand_{s}', q[f'te_{s}'], q.get(f'hiji_{s}', (-g * 1.0, -.3, .5)), -1)
                if f'yubi_{s}' in q:
                    h = self.piv[f'hand_{s}']
                    aim(f'fore_{s}', h, h + V(0, -10, 0), V(0, 0, 1), V(q[f'yubi_{s}']), V(q.get(f'hira_{s}', (0, -1, 0))), f'hand_{s}')
                else:
                    ps[f'hand_{s}'] = {'rot': V(0, 0, 0)}
            n = q.get(f'nigiri_{s}', .15)
            sp = q.get(f'hiraki_{s}', .3)
            for i, w in enumerate((-9, -3, 3, 9)):
                ps[f'yubi{i}_{s}'] = {'rot': V(-(6 + 52 * n) * (1 - .06 * abs(i - 1)), 0, g * w * sp)}
                ps[f'saki{i}_{s}'] = {'rot': V(-(4 + 62 * n), 0, 0)}
            o = q.get(f'oya_{s}', n)
            ps[f'oya0_{s}'] = {'rot': V(-14 * o, g * 30 * o, g * (16 * sp - 16 * o))}
            ps[f'oya1_{s}'] = {'rot': V(-30 * o, 0, g * -14 * o)}
            if f'ashi_{s}' in q:
                two('body', f'leg_{s}', f'shin_{s}', f'foot_{s}', q[f'ashi_{s}'], q.get(f'hiza_{s}', (-g * .15, 0, -1)), 1)
                f = self.piv[f'foot_{s}']
                aim(f'shin_{s}', f, f + V(0, 0, -10), V(0, 1, 0), V(q.get(f'tsuma_{s}', (-g * .12, 0, -1))), V(q.get(f'kou_{s}', (0, 1, 0))), f'foot_{s}')
        return ps


class Odori(Moves):
    """Sugata の姿を鍵にする"""

    def __init__(self, *a, **k):
        super().__init__(*a, **k)
        self.s, self.last, self.q = Sugata(), {}, {}

    def za(self, t, ease='smooth', **q):
        """前の姿から変える所だけを書く"""
        self.q = {**self.q, **q}
        ps = self.s.toku(self.last, **self.q)
        for n, p in ps.items():
            if 'rot' in p:
                self.last[n] = p['rot']
                self.k(t, ease, **{n: p['rot']})
            if 'pos' in p:
                self.k(t, ease, **{n + '_pos': p['pos']})
        return ps


# 夜の巨人の時刻表（術を放ってからの tick）。jutsu/pack/eiton/Hoshinomi と同じ数
OKIRU, TATSU, HIZA_T, UTSU, SUKUU, MUNE_T, IRERU, HANATSU, KAZASU, OWARI = 12, 40, 62, 84, 92, 112, 120, 150, 172, 212
TODOKU = 48                                  # 足元から、すくう所まで(px)


def kyojin_clips():
    c = Odori('yoru_kyojin/hoshinomi', OWARI, 'hold', (0, 0))
    F = dict(ashi_r=(-9.0, 4.4, 0), ashi_l=(9.0, 4.4, 2))
    T = TODOKU
    # 地に寝た影の姿 → 踵から剥がれ、腰が先に起き、胸と腕と頭は遅れて付いて来る
    c.za(0, body_pos=(0, 0, 0), body=(0, 0, 0), hara=(-2, 0, 0), chest=(-2, 0, 0), neck=(-4, 0, 0), head=(-4, 0, 0), te_r=(-27, 58, 6), te_l=(27, 58, 6), hiji_r=(-1, 0, .4), hiji_l=(1, 0, .4), nigiri_r=.1, nigiri_l=.1, **F)
    c.za(OKIRU, te_r=(-30, 60, 8), te_l=(30, 60, 8))
    c.za(24, 'inout_sine', body_pos=(0, -5, 5), body=(-6, 0, 0), hara=(-16, 0, 0), chest=(-20, 0, 0), neck=(-22, 0, 0), head=(-24, 0, 0), te_r=(-24, 58, 34), te_l=(24, 62, 36), hiji_r=(-1, 0, .6), hiji_l=(1, 0, .6))
    c.za(33, 'inout_sine', body_pos=(0, -9, 3), body=(14, 0, 0), hara=(16, 0, 0), chest=(20, 0, 0), neck=(10, 0, 0), head=(24, 0, 0), te_r=(-22, 40, -10), te_l=(22, 44, -8))
    c.za(TATSU, 'out_cubic', body_pos=(0, .6, 0), body=(-3, 0, 0), hara=(-4, 0, 0), chest=(-8, 0, 0), neck=(-4, 0, 0), head=(-8, 0, 0), te_r=(-27, 60, 6), te_l=(27, 58, 6), hiji_r=(-1, -.1, .5), hiji_l=(1, -.1, .5), nigiri_r=.18, nigiri_l=.18)
    # 星を吸う: 胸がひらき、両腕がゆっくり上がる。やがて顔が足もとの者へ向く
    c.za(HIZA_T - 8, 'inout_sine', body_pos=(0, 1.0, 1), hara=(-6, 0, 0), chest=(-14, 0, 0), neck=(-8, 0, 0), head=(-14, 0, 0), te_r=(-42, 84, -6), te_l=(42, 86, -6), hiji_r=(-.4, -1, .3), hiji_l=(.4, -1, .3), nigiri_r=.02, nigiri_l=.02, hiraki_r=1.0, hiraki_l=1.0)
    c.za(HIZA_T, 'inout_sine', body_pos=(0, -1, 0), hara=(4, 0, 0), chest=(8, 0, 0), neck=(18, 0, 0), head=(26, 0, 0), te_r=(-44, 92, -12), te_l=(44, 94, -12))
    # 膝をつき、両の手を左右から下ろす
    kne = dict(ashi_r=(-9.5, 6.5, 27), ashi_l=(10.5, 4.4, -9), hiza_r=(-.25, -.6, -1), hiza_l=(.35, .3, -1), tsuma_r=(-.05, -.8, -.7), kou_r=(0, .4, -1))
    c.za(75, 'inout_sine', body_pos=(0, -17, 0), body=(20, 0, 0), hara=(16, 0, 0), chest=(16, 0, 0), neck=(14, 0, 0), head=(20, 0, 0), te_r=(-46, 62, -34), te_l=(46, 64, -34), hiji_r=(-1, .3, .4), hiji_l=(1, .3, .4), yubi_r=(-.5, -.7, -.6), yubi_l=(.5, -.7, -.6), hira_r=(1, -.3, 0), hira_l=(-1, -.3, 0), **kne)
    low = dict(body_pos=(0, -28, -2), body=(40, 0, 0), hara=(20, 0, 0), chest=(16, 0, 0), neck=(4, 0, 0), head=(4, 0, 0))
    c.za(UTSU, 'inout_sine', te_r=(-25, 12.0, -T + 3), te_l=(25, 12.0, -T + 3), yubi_r=(-.10, -.75, -.55), yubi_l=(.10, -.75, -.55), hira_r=(1, -.10, 0), hira_l=(-1, -.10, 0), hiji_r=(-1, .5, .2), hiji_l=(1, .5, .2), nigiri_r=.12, nigiri_l=.12, hiraki_r=.9, hiraki_l=.9, **low)
    # 指で地を掻き寄せ、土ごとすくう
    c.za(SUKUU - 1, 'in_quad', te_r=(-13.5, 5.6, -T + 6), te_l=(13.5, 5.6, -T + 6), yubi_r=(.62, -.30, -.62), yubi_l=(-.62, -.30, -.62), hira_r=(.35, .9, 0), hira_l=(-.35, .9, 0), nigiri_r=.30, nigiri_l=.30, hiraki_r=.4, hiraki_l=.4)
    c.za(SUKUU + 3, 'out_cubic', te_r=(-11.5, 9.0, -T + 8), te_l=(11.5, 9.0, -T + 8), yubi_r=(.70, -.05, -.62), yubi_l=(-.70, -.05, -.62), hira_r=(.25, 1, .1), hira_l=(-.25, 1, .1), nigiri_r=.34, nigiri_l=.34)
    c.za(103, 'inout_sine', body_pos=(0, -29, 0), body=(20, 0, 0), hara=(12, 0, 0), chest=(8, 0, 0), neck=(16, 0, 0), head=(20, 0, 0), te_r=(-10.5, 44, -40), te_l=(10.5, 44, -40), hiji_r=(-1, -.5, .2), hiji_l=(1, -.5, .2))
    c.za(MUNE_T, 'inout_sine', body_pos=(0, -30, 1), body=(4, 0, 0), hara=(2, 0, 0), chest=(-2, 0, 0), neck=(20, 0, 0), head=(26, 0, 0), te_r=(-10.5, 63, -23), te_l=(10.5, 63, -23), yubi_r=(.80, .10, -.3), yubi_l=(-.80, .10, -.3))
    c.za(IRERU, 'inout_sine', chest=(-8, 0, 0), neck=(14, 0, 0), head=(16, 0, 0), te_r=(-10.0, 66, -11), te_l=(10.0, 66, -11), hira_r=(.2, .3, 1), hira_l=(-.2, .3, 1), nigiri_r=.1, nigiri_l=.1)
    # 胸の星の海。両腕をゆっくりひらき、天を仰ぐ
    c.za(132, 'inout_sine', body_pos=(0, -29, 1), body=(-4, 0, 0), hara=(-8, 0, 0), chest=(-14, 0, 0), neck=(-10, 0, 0), head=(-16, 0, 0), te_r=(-40, 58, -14), te_l=(40, 58, -14), hiji_r=(-.5, -.8, .5), hiji_l=(.5, -.8, .5), yubi_r=(-1, .1, -.3), yubi_l=(1, .1, -.3), hira_r=(0, 1, -.4), hira_l=(0, 1, -.4), nigiri_r=.05, nigiri_l=.05, hiraki_r=1, hiraki_l=1)
    c.za(HANATSU - 4, 'inout_sine', chest=(-18, 0, 0), neck=(-14, 0, 0), head=(-22, 0, 0), te_r=(-45, 74, -8), te_l=(45, 74, -8))
    c.za(HANATSU, 'in_cubic', body=(8, 0, 0), hara=(8, 0, 0), chest=(12, 0, 0), neck=(14, 0, 0), head=(18, 0, 0), te_r=(-44, 54, -34), te_l=(44, 54, -34), hiji_r=(-1, .4, .3), hiji_l=(1, .4, .3), yubi_r=(-.4, -.3, -1), yubi_l=(.4, -.3, -1), hira_r=(.2, -1, -.3), hira_l=(-.2, -1, -.3))
    c.za(HANATSU + 14, 'inout_sine', te_r=(-42, 50, -36), te_l=(42, 50, -36), chest=(14, 0, 0))
    # 術者の頭の上へ、そっと右の掌をかざす
    c.za(KAZASU + 4, 'inout_sine', body_pos=(0, -29, -2), body=(22, 0, 0), hara=(12, 0, 0), chest=(12, -8, 0), neck=(14, 4, 0), head=(18, 6, 4), te_r=(-6, 32, -34), hiji_r=(-1, .3, .2), yubi_r=(.25, -.12, -1), hira_r=(0, -1, 0), nigiri_r=.10, hiraki_r=.5, te_l=(20, 36, -14), hiji_l=(1, .1, .6), yubi_l=(-.3, -.5, -1), hira_l=(0, -1, .3), nigiri_l=.2, hiraki_l=.2)
    c.za(KAZASU + 18, 'inout_sine', te_r=(-6, 29, -34), head=(22, 6, 6))
    c.za(OWARI, 'inout_sine', te_r=(-6, 31, -33), head=(20, 4, 4))
    return [c]


def kage_e():
    """地に落ちた影の形。巨人の立ち姿の輪郭からの距離を、0.5=縁 として焼く（どれだけ伸ばしても縁が荒れない）"""
    from PIL import Image, ImageDraw
    from scipy.ndimage import distance_transform_edt as edt
    W, H, K = 320, 512, 4                                   # 横 ±40px、縦 0..128px
    m = kyojin()
    m.finish(verbose=False)
    me_ = R.Mesh(m)
    ps = Sugata().toku(None, body_pos=(0, 0, 0), chest=(0, 0, 0), te_r=(-29, 60, 0), te_l=(29, 60, 0), hiji_r=(-1, 0, 0), hiji_l=(1, 0, 0), ashi_r=(-10.0, 4.4, 0), ashi_l=(10.0, 4.4, 0), nigiri_r=.05, nigiri_l=.05, hiraki_r=1, hiraki_l=1)
    P3 = me_.posed(ps)[0]
    im = Image.new('L', (W * K, H * K), 0)
    d = ImageDraw.Draw(im)
    for tri in np.asarray(P3):
        d.polygon([((40 - x) / 80 * W * K, (1 - y / 128.6) * H * K) for x, y, _ in tri], fill=255)
    for pts in (((2, 107), (14, 115), (24, 112), (32, 118), (39, 113)), ((-2, 107), (-12, 112), (-20, 117), (-30, 113), (-38, 119))):   # 首巻の尾は左右へなびかせる
        q = bezier(np.array([(x, y, 0) for x, y in pts], float), 24)
        for i, (x, y, _) in enumerate(q):
            r = 2.0 + 1.6 * math.sin(math.pi * min(1, i / 24 * 1.05)) - (1.6 if i > 21 else 0)
            d.ellipse([(40 - x - r * .7) / 80 * W * K, (1 - (y + r) / 128.6) * H * K, (40 - x + r * .7) / 80 * W * K, (1 - (y - r) / 128.6) * H * K], fill=255)
    a = np.asarray(im.resize((W, H), Image.BOX), float) / 255 > .5
    s = edt(a) - edt(~a)
    out = np.clip(.5 + s / 40, 0, 1)
    path = os.path.join(ASSETS, 'textures/fx_mesh/eiton/kyojin_kage.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray((out * 255).astype(np.uint8), 'L').convert('RGB').save(path)


# ================================================================ 障子影
KUROKI = (0x1A0E0C, 0x3E241C, 0x8A5A3C)      # 煤けた建具の木
KANE = (0x2A1C0C, 0x7A5420, 0xE0B050)        # 引手の金具


def _ki(tone=.5, axis='y', seed=0):
    return P.wood(KUROKI, axis, tone, seed, .8)


def shouji():
    """障子 1枚。幅 43 高さ 50。紙は張らない（光る紙と影は client が描く）。組子は紙の両側へ少し出る"""
    m = Model('jutsu/shouji', density=2, seed=211, max_size=256)
    b = m.bone('root', None, (0, 0, 0))
    w, h = 21.5, 50
    for s in (1, -1):
        b.box((s * w, 0, -1.1), (s * (w - 2.3), h, 1.1), _ki(.46, 'y', s + 2))
    b.box((-w, h - 2.4, -1.0), (w, h, 1.0), _ki(.52, 'x', 3))
    b.box((-w, 0, -1.0), (w, 2.6, 1.0), _ki(.42, 'x', 4))
    b.box((-w + 2.2, 2.4, -.45), (w - 2.2, 7.8, .45), _ki(.34, 'x', 5))        # 腰板
    b.box((-w + 2.2, 7.6, -.9), (w - 2.2, 9.2, .9), _ki(.56, 'x', 6))
    for x in (-9.6, 0, 9.6):
        b.box((x - .45, 9.0, -.80), (x + .45, h - 2.2, .80), _ki(.40, 'y', 7))
    for i in range(5):
        y = 9.2 + (h - 11.6) * (i + 1) / 6
        b.box((-w + 2.2, y - .45, -.70), (w - 2.2, y + .45, .70), _ki(.44, 'x', 8 + i))
    # 引手: 合わせ目の側の縦框に、小さな楕円の金具
    b.box((w - 2.0, 21.5, -1.35), (w - .4, 26.5, 1.35), P.flat(KANE, .62, edge=.4))
    b.box((w - 1.6, 22.3, -1.45), (w - .8, 25.7, 1.45), P.flat(KANE, .16, edge=.2))
    return m


def shouji_waku():
    """障子を受ける枠 1辺ぶん。敷居・鴨居・右の柱。幅 88。床から建つ"""
    m = Model('jutsu/shouji_waku', density=2, seed=212, max_size=256)
    b = m.bone('root', None, (0, 0, 0))
    b.box((-45, 0, -2.4), (45, 1.2, 2.4), _ki(.40, 'x', 1))
    for z in (-1.3, 1.3):
        b.box((-44, 1.1, z - .35), (44, 1.35, z + .35), _ki(.12, 'x', 2))      # 溝
    b.box((-46, 50.2, -2.6), (46, 53.6, 2.6), _ki(.50, 'x', 3))
    b.box((-47.5, 53.4, -3.2), (47.5, 54.8, 3.2), _ki(.66, 'x', 4))
    b.box((42.4, 0, -2.6), (47.6, 53.4, 2.6), _ki(.46, 'y', 5))
    return m


# ================================================================ 影切り鋏
KUROGANE = (0x07070C, 0x1C1C28, 0x565A74)
HAGANE = (0x3A4058, 0xA8B4CC, 0xFFFFFF)
SHU = (0x4A0A10, 0xB0241E, 0xF26A48)


@P.layer
def hagane(c, inner):
    """黒い打ち肌に、刃先だけ研いだ鋼の帯と、波打つ刃文"""
    c.base(KUROGANE, .42)
    q = c.P
    c.tone += (c.n3((.45, .30, .45), 5) - .5) * .34
    d = q[..., 0] * inner
    y = q[..., 1]
    k = np.clip((y - 28) / 36, 0, 1)
    w = 1.9 - .9 * k + .35 * np.sin(y * .9) + .2 * np.sin(y * 2.3)
    c.fill(HAGANE, d < w, .56)
    c.fill(HAGANE, d < w * .42, .96)
    c.edge = 1.2


def hasami():
    """和鋏。一枚の鉄を曲げたばねと、向かい合う二枚の刃。原点はばねの底、刃先は +Y。長さ 66。左右の半分が別の骨"""
    m = Model('jutsu/kagekiri_hasami', density=2, seed=213, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    g = P.lacquer(KUROGANE, .46, 1)
    r.tube([(-7.4, 5.4, 0), (-5.4, 1.2, 0), (0, -.8, 0), (5.4, 1.2, 0), (7.4, 5.4, 0)], [1.5, 1.7, 1.8, 1.7, 1.5], g, segs=8, n=12, squash=1.7, up=(0, 0, 1))
    for s, nm in ((1, 'ha_r'), (-1, 'ha_l')):
        b = m.bone(nm, 'root', (s * 5.6, 2.4, 0))
        z = .85 * s
        b.tube([(s * 7.2, 4.6, 0), (s * 8.6, 11, 0), (s * 7.8, 19, z * .5), (s * 5.4, 26, z), (s * 5.0, 30, z)], [1.55, 1.7, 1.6, 1.6, 1.8], g, segs=8, n=12, squash=1.7, up=(0, 0, 1))
        # 朱の糸巻き
        for i in range(6):
            t = 9.5 + i * 1.75
            x = np.interp(t, (4.6, 11, 19, 26), (7.2, 8.6, 7.8, 5.4)) * s
            b.box((x - 2.05, t - .72, -3.15), (x + 2.05, t + .72, 3.15), P.rope(SHU, pitch=1.2, tone=.52, along='y', seed=i), rot=(0, 0, -s * np.interp(t, (9, 11, 20), (6, 0, -8))))
        # 刃: 背は外、刃は内。背から切っ先へ反って落ちる
        so, uchi = [], []
        for i in range(13):
            k = i / 12
            y = 27.5 + 38.5 * k
            so.append((s * (6.9 + 1.0 * math.sin(k * 2.2) - 6.9 * k ** 3.2), y))
            uchi.append((s * (.2 - .15 * k), y + 0))
        for side in (1, -1):
            gr = []
            for (xo, y), (xi, _) in zip(so, uchi):
                xm = xo * .52 + xi * .48
                gr.append([(xo, y, z + side * .55), (xm, y, z + side * .95), (xi, y, z + side * .10)])
            if side * s < 0:
                gr = [r_[::-1] for r_ in gr]
            b.surface(gr, hagane(s), two_sided=True, density=3)
        b.surface([[(xo, y, z - .55), (xo, y, z + .55)] for xo, y in so], P.flat(KUROGANE, .72, edge=.2), two_sided=True)
        m.locator('saki_' + nm[-1], nm, (0, 66, z))
    return m


E = {'kyojin_kage': kage_e}
MONO = {'yoru_kyojin': (kyojin, kyojin_clips), 'shouji': (shouji, None), 'shouji_waku': (shouji_waku, None), 'kagekiri_hasami': (hasami, None)}


def view(name, out, quick):
    os.makedirs(out, exist_ok=True)
    build, clips = MONO[name]
    m = build()
    m.finish(verbose=False)
    me_ = R.Mesh(m)
    lo, hi = R.bounds(me_)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .80
    R.grid([R.render([(me_,)], R.Cam(y, p, d, c, 34), (420, 560), bg=(150, 170, 200)) for y, p in ((28, 6), (92, 4), (200, 10))], 3, f'{out}/{name}.png')
    print(name, '面', m.count(), lo.round(1), hi.round(1))
    if quick or not clips:
        return
    for k in clips():
        js = k.clip()
        ts = VIEW_T.get(name) or [js.length * i / 15 for i in range(16)]
        me2, ps, _ = R._frames(me_, js, ts)
        cl = [R.label(R.render([(me2, p)], R.Cam(y, 8, d * 1.05, c - V(0, 8, 14), 34), (300, 300), bg=(150, 170, 200)), f'{t:.0f}') for y in (90, 20) for t, p in zip(ts, ps)]
        R.grid(cl, 8, f'{out}/{k.path.split("/")[-1]}.png')


VIEW_T = {'yoru_kyojin': [0, 20, 26, 33, 40, 54, 62, 75, 84, 91, 95, 103, 112, 120, 132, 146, 150, 164, 176, 190]}


def main(a):
    quick = '--quick' in a
    a = [x for x in a if x != '--quick']
    out = None
    if '--view' in a:
        i = a.index('--view')
        out = a[i + 1]
        a = a[:i] + a[i + 2:]
    for n in a or [*MONO, *E]:
        if n in E:
            if not out:
                E[n]()
            continue
        if out:
            view(n, out, quick)
            continue
        build, clips = MONO[n]
        build().save()
        for c in clips() if clips else ():
            c.clip().save()


if __name__ == '__main__':
    main(sys.argv[1:])
