"""決め手: 二人ひと組の止めの一撃（combat/clash/Kimete・client/combat/clash/KimeteClient）。

一組 = 攻め手のクリップ kime_<id>_a ＋ 受け手のクリップ kime_<id>_v ＋ 二人の立つ場所の道筋（nk_kimete/<id>.json）。
場所はブロック。原点=受け手の立っていた所、x=攻め手から見て右、y=上、z=攻め手から受け手への向き（攻め手は z が負の側から来る）。yaw=左回りが正、0=奥を向く、180=手前を向く。
時刻は tick。「間」は動きの中に焼き込んである: hit から slow の終わりまで、二人だけが 0.3 秒ゆっくりになる。
見る: python3 tools/nk/pair.py out.png nuki tsuki"""
import json
import os

import numpy as np

from .. import ASSETS
from ..anim import Clip, _r, sample
from ..mathx import euler
from .poses import FP_L, FP_OFF_L, FP_OFF_R, FP_R

FP_K = ((5.0, -5.2, -11.5), (9.6, -11.8, -4), 10)
BLOCK = 16 / .9375


def fpw(wrist, elbow, want):
    """一人称で、刃を want（視点座標）の向きへ最も近づけるひねりを求めて (手首, 肘, ひねり) を返す。
    刃は前腕と直角にしか向けられないので、前へ突く時は肘を手首の真下へ置く"""
    w, e = np.asarray(wrist, float), np.asarray(elbow, float)
    y = (e - w) / np.linalg.norm(e - w)
    z = np.array([0, -1., 0]) + y * y[1]
    z /= np.linalg.norm(z)
    R = np.stack([np.cross(y, z), y, z], 1)
    d = R.T @ np.asarray(want, float)
    return wrist, elbow, float(np.degrees(np.arctan2(-d[0], -d[2])))


AIRL = dict(footw_r=0, footw_l=0)

# ---------------------------------------------------------------- 土台の姿勢
# 腕は aim（肩から手首への向き）＋ forearm の曲げ、刃は blade の向きで書く。どちらもモデル座標（自分の正面が -Z、右が +X）
G = dict(root=(0, 0, 0), root_pos=(0, 0, 0), hips=(-5, -28, 0), hips_pos=(0, -2.7, .4), torso=(-7, -6, 0), chest=(-8, -8, 0), look=(-1, 2, 0),
         aim_r=(.3, -.05, -1), forearm_r=(92, 0, 0), blade_r=(.1, 1, .2), aim_l=(-.1, -.2, -1), forearm_l=(78, 0, 0), elbow_r=(0,), elbow_l=(0,),
         foot_r=(3.4, 0, 5.2, 0, 46), foot_l=(-2.4, 0, -4.8, 0, 6), knee_r=10, knee_l=6, footw_r=1, footw_l=1, leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0))
# 低く駆け込む（両足が浮く瞬間）。刃は後ろへ流す
RUN = dict(G, hips=(-20, -8, 0), hips_pos=(0, -3.6, -2.4), torso=(-14, -2, 0), chest=(-14, -2, 0), look=(2, 0, 0), aim_r=(.55, -.8, .7), forearm_r=(18, 0, 0), blade_r=(.3, -.2, 1), aim_l=(-.5, -.7, -.7), forearm_l=(64, 0, 0),
           foot_l=(-2.4, 2.2, -9, 14, 4), foot_r=(2.8, 3.2, 8, -48, 16))
# 受け手: 崩れて立っているだけの体
Y = dict(root=(0, 0, 0), root_pos=(0, 0, 0), hips=(4, 8, 0), hips_pos=(0, -1.8, 1.0), torso=(4, 2, 0), chest=(-8, 6, 3), look=(-10, -8, 5), aim_r=(.45, -1, -.15), forearm_r=(16, 0, 0), blade_r=(.4, -.5, -1), aim_l=(-.5, -1, -.1), forearm_l=(18, 0, 0), elbow_r=(0,), elbow_l=(0,),
         foot_r=(3.2, 0, 3.6, 0, 26), foot_l=(-3.0, 0, -2.6, 0, 10), knee_r=8, knee_l=8, footw_r=1, footw_l=1, leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0))
# 腕を跳ね上げられて胴が空く
AKI = dict(Y, hips=(12, -6, 0), hips_pos=(0, -1.0, 2.2), torso=(10, -4, 0), chest=(22, -10, -4), look=(24, 6, -4), aim_r=(.7, .9, .1), forearm_r=(26, 0, 0), blade_r=(.3, .6, 1), aim_l=(-.9, .5, -.1), forearm_l=(40, 0, 0), foot_r=(3.2, 0, 5.2, 0, 26), foot_l=(-3.0, 0, -2.6, 24, 10))
# 腹へ食らって二つに折れる
ORE = dict(Y, hips=(-26, 0, 0), hips_pos=(0, -1.4, 4.0), torso=(-20, 0, 0), chest=(-26, 4, 0), look=(-46, 0, 0), aim_r=(.35, -.5, -1), forearm_r=(20, 0, 0), blade_r=(.3, -1, -.4), aim_l=(-.35, -.5, -1), forearm_l=(24, 0, 0), foot_r=(3.2, 0, 3.4, -36, 20), foot_l=(-3.0, 0, -1.6, -28, 10))
# 膝立ち
HIZA = dict(Y, hips=(-4, 4, 0), hips_pos=(0, -6.6, 1.4), torso=(-4, 2, 0), chest=(-6, 4, 0), look=(-24, 0, 6), aim_r=(.35, -1, -.1), forearm_r=(8, 0, 0), aim_l=(-.35, -1, 0), forearm_l=(8, 0, 0), foot_r=(2.6, .6, 8.2, -86, 6), foot_l=(-2.6, .6, 8.2, -86, 6), knee_r=4, knee_l=4)
# うつ伏せ・あお向け
UTSU = dict(Y, root=(-90, 0, 0), root_pos=(0, 2.1, 9), hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(2, 0, 0), chest=(2, 6, 0), look=(-88, 58, 0), aim_r=(1, .05, -.7), forearm_r=(40, 0, 0), blade_r=(.6, 0, -1), aim_l=(-1, .05, .4), forearm_l=(20, 0, 0),
            footw_r=0, footw_l=0, leg_r=(-2, 0, 7), shin_r=(-6, 0, 0), leg_l=(4, 0, -5), shin_l=(-22, 0, 0))
AO = dict(Y, root=(90, 0, 0), root_pos=(0, 2.1, -4), hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(-2, 0, 0), chest=(-2, -5, 0), look=(84, 22, 0), aim_r=(1, -.05, .3), forearm_r=(26, 0, 0), blade_r=(1, 0, -.5), aim_l=(-1, -.05, -.2), forearm_l=(34, 0, 0),
          footw_r=0, footw_l=0, leg_r=(4, 0, 8), shin_r=(-10, 0, 0), leg_l=(26, 0, -4), shin_l=(-44, 0, 0))


class Pair:
    def __init__(self, id, length, hit, deal, armed=True, kage=None, slow=6, v=True, fade=(1.6, 5), names=None):
        """hit=決まる瞬間 deal=傷が通る tick（この後 20tick で倒れた相手は消える） kage=影絵の始まり slow=ゆっくりになる長さ"""
        self.id, self.length, self.hit, self.deal, self.armed, self.kage, self.slow = id, length, hit, deal, armed, hit if kage is None else kage, slow
        self.a = Clip(f'player/kime_{id}_a', length, mask='full', fade=fade)
        self.v = Clip(f'player/kime_{id}_v', length, mask='full', fade=(1.4, 7), air=True) if v else None
        if names:  # 決め手ではない二人組（斬り結びなど）。書き出す名前を決め、要らない側は None
            for c, n in ((self.a, names[0]), (self.v, names[1])):
                c.path = 'player/' + (n or '')
        self.pa, self.pv = [], [(0, (0, 0, 0, 180), 'linear')]
        self.cams, self.marks, self.spot = [], [], (0, 1.2, 0)
        self.low = False
        self.eyes, self.kagef = [], None
        if not names:
            self.a.ev([hit, 'hit'])

    def me(self, t, x, y, z, yaw=0, ease='inout_sine'):
        self.pa.append((t, (x, y, z, yaw), ease))
        return self

    def foe(self, t, x, y, z, yaw=180, ease='inout_sine'):
        if t == 0:
            self.pv = []
        self.pv.append((t, (x, y, z, yaw), ease))
        return self

    def A(self, t, base, ease='inout_sine', **k):
        self.a.key(t, base, ease=ease, **k)
        return self

    def V(self, t, base, ease='inout_sine', **k):
        self.v.key(t, base, ease=ease, **k)
        return self

    def at(self, t):
        return tuple(sample(self.pa, t)), tuple(sample(self.pv, t))

    def cam(self, ticks, frm, to, look, look2=None, fov=(0, 0), roll=(0, 0)):
        """三人称の構図。場所は二人の座標（右, 上, 前）"""
        self.cams.append(dict(ticks=ticks, frm=frm, to=to, look=look, look2=look2 or look, fov=fov, roll=roll))
        return self

    def eye(self, t, x, y, z, ease='inout_sine'):
        """一人称の視線の先。書かなければ受け手の胸を追う。背負う・反るなど、相手の体が目の前を塞ぐ所で書く"""
        self.eyes.append((t, (x, y, z), ease))
        return self

    def mark(self, t, kind, x, y, z, lean=0, power=.5):
        """絵と音の出る所。kind = ha 斬る / tsuki 突く / te 打つ / ji 地へ叩きつける / ashi 踏む・滑る。power 1 が決めの一撃（hit と同じ時に一つ）"""
        self.marks.append([t, kind, x, y, z, lean, power])
        return self

    def chest(self, t):
        """受け手の胸の場所（二人の座標）。一人称の視線が追う"""
        x, y, z, yaw = sample(self.pv, t)
        if self.v is None:
            return [x, 1.0, z]
        p = self.v.solve(t)
        r, h = p.get('root', {}), p.get('hips', {})
        R = euler((0, yaw, 0))
        up = np.asarray(h.get('pos', (0, 0, 0)), float) + [0, 12, 0] + euler(h.get('rot', (0, 0, 0))) @ np.array([0, 7., 0])
        v = R @ (np.asarray(r.get('pos', (0, 0, 0)), float) + euler(r.get('rot', (0, 0, 0))) @ up) / BLOCK
        return [x + v[0], y + v[1], z - v[2]]

    def look(self, t):
        k = self.eyes
        if not k or t < k[0][0] or t > k[-1][0]:
            return self.chest(t)
        return sample(k, t)

    def save(self):
        ts = np.arange(0, self.length + .01, 1)
        row = lambda p, t: [_r(q, 3) for q in sample(p, t)]
        o = dict(length=self.length, hit=self.hit, deal=self.deal, kage=self.kage, slow=self.slow, armed=self.armed, low=self.low, prone=self.id in ('nuki', 'futokoro', 'kage', 'kakato'), victim=self.v is not None, spot=list(self.spot),
                 a=[row(self.pa, t) for t in ts], v=[row(self.pv, t) for t in ts], cams=self.cams, marks=self.marks, kagef=self.kage if self.kagef is None else self.kagef, eyes=[[_r(q, 3) for q in self.look(t)] for t in ts], chest=[[_r(q, 3) for q in self.chest(t)] for t in ts])
        p = os.path.join(ASSETS, 'nk_kimete', self.id + '.json')
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'w', encoding='utf-8') as f:
            f.write('{\n' + ',\n'.join(f' {json.dumps(k)}: {json.dumps(v, separators=(",", ":"))}' for k, v in o.items()) + '\n}\n')


# ================================================================ 刀

def nuki():
    """抜き胴: 腕を跳ね上げ、沈み、胴を抜けて駆け抜ける。背を向けたまま刃を払うと、後ろで相手が崩れ落ちる"""
    p = Pair('nuki', 46, 13, 24)
    p.me(0, 0, 0, -3).me(5, 0, 0, -1.85, ease='out_quad').me(10, .1, 0, -1.75).me(13, .62, 0, -.75, ease='in_quad').me(19, .85, 0, .1, ease='out_sine').me(22.5, .8, 0, 2.3, ease='out_cubic').me(30, .75, 0, 2.7, ease='out_sine').me(46, .75, 0, 2.7)
    p.foe(5.5, 0, 0, 0).foe(8, 0, 0, .3, ease='out_quad').foe(13, 0, 0, .3).foe(19, 0, 0, .12).foe(46, 0, 0, .12)
    LOW = dict(G, hips=(-14, 44, 0), hips_pos=(0, -5.6, -.6), torso=(-12, 14, 0), chest=(-12, 24, 0), look=(4, -8, 0), aim_r=(-1, -.45, -.35), forearm_r=(58, 0, 0), blade_r=(-.5, -.15, 1), aim_l=(-.5, -.8, .1), forearm_l=(76, 0, 0), foot_l=(-2.8, 0, -6.5, 0, 10), foot_r=(3.2, 0, 6.2, -35, 30))
    KIRU = dict(G, hips=(-13, 4, 0), hips_pos=(0, -5.3, -3.6), torso=(-8, 0, 0), chest=(-8, 2, 0), look=(4, 24, 0), aim_r=(-.45, -.2, -1), forearm_r=(8, 0, 0), blade_r=(-1, 0, -.3), aim_l=(-.7, -.6, .4), forearm_l=(50, 0, 0), foot_r=(3.4, 0, -9.2, 0, 8), foot_l=(-2.8, 0, 4.6, -40, 14))
    NUKE = dict(KIRU, hips=(-9, -30, 0), hips_pos=(.2, -5.4, -2.6), torso=(-5, -14, 0), chest=(0, -30, -4), look=(0, 0, 0), aim_r=(1, .1, -.35), forearm_r=(3, 0, 0), blade_r=(1, .1, -.15), aim_l=(-.7, -.4, .8), forearm_l=(20, 0, 0), foot_r=(3.6, 0, -9.4, 0, 6), foot_l=(-3.2, 0, 8.4, -50, 18))
    p.A(0, G).A(2.6, RUN, 'out_quad').A(4.8, RUN, 'inout_sine', foot_l=(-2.6, 0, -8.4, 0, 6), foot_r=(3, 1.0, 5.5, -40, 20), hips_pos=(0, -5, -2))
    p.A(6.2, G, 'in_quad', hips=(-2, 14, 0), hips_pos=(0, -2.6, -2.6), torso=(-2, 6, 0), chest=(6, 14, 0), look=(2, 0, 0), aim_r=(-.15, .5, -1), forearm_r=(12, 0, 0), blade_r=(-.35, .85, -.6), aim_l=(-.6, -.9, .2), forearm_l=(40, 0, 0), foot_l=(-2.6, 0, -8.4, 0, 6), foot_r=(3, 0, 5, -28, 26))
    p.A(7.3, G, 'out_expo', hips=(2, 24, 0), hips_pos=(0, -2.2, -2.8), torso=(2, 10, 0), chest=(12, 22, 0), look=(4, 0, 0), aim_r=(-.55, .8, -.6), forearm_r=(20, 0, 0), blade_r=(-.75, .4, .5), aim_l=(-.6, -.9, .3), forearm_l=(40, 0, 0), foot_l=(-2.6, 0, -8.4, 0, 6), foot_r=(3, 0, 5, -28, 26))
    p.A(10.6, LOW, 'inout_sine').A(11.6, LOW, 'out_sine', hips_pos=(0, -6.0, -.4), chest=(-13, 27, 0))
    p.A(13, KIRU, 'in_quad').A(19, KIRU, 'linear', hips=(-12, 8, 0), chest=(-7, 12, 0), torso=(-7, 6, 0), look=(4, 6, 0), aim_r=(-.95, -.15, -.6), blade_r=(-1, .02, .12), hips_pos=(0, -5.5, -3.8))
    p.A(20.3, KIRU, 'in_quad', hips=(-12, -8, 0), chest=(-6, -4, 0), aim_r=(-.1, -.05, -1), blade_r=(-.55, .05, -.85), look=(2, 0, 0)).A(22, NUKE, 'out_expo')
    p.A(29, NUKE, 'inout_sine', hips_pos=(.2, -5.8, -2.4), chest=(1, -33, -4), look=(-6, 4, 0))
    p.A(31.5, NUKE, 'inout_sine', hips=(-7, -24, 0), hips_pos=(.2, -4.6, -2.0), chest=(-2, -22, -2), look=(-14, 4, 0), aim_r=(.8, .5, -.4), forearm_r=(40, 0, 0), blade_r=(.2, 1, -.2))
    p.A(33, NUKE, 'in_quad', hips=(-7, -22, 0), hips_pos=(.2, -4.4, -2.0), chest=(-6, -16, 0), look=(-16, 4, 0), aim_r=(.75, -.75, -.3), forearm_r=(4, 0, 0), blade_r=(.6, -.75, -.4))
    p.A(38, NUKE, 'out_sine', hips=(-6, -22, 0), hips_pos=(.1, -4.0, -1.6), chest=(-6, -14, 0), look=(-12, 4, 0), aim_r=(.72, -.8, -.25), forearm_r=(6, 0, 0), blade_r=(.6, -.7, -.45), foot_l=(-3.0, 0, 7.4, -40, 18), foot_r=(3.4, 0, -7.8, 0, 6))
    p.A(46, G, hips=(-5, 24, 0), foot_r=(3.0, 0, -5.4, 0, 6), foot_l=(-3, 0, 5.4, -10, 30))
    p.a.lag(forearm_r=.2, blade_r=.45, aim_l=.4, forearm_l=.7)
    p.V(0, Y).V(5.6, Y, chest=(-10, 6, 3)).V(7.2, AKI, 'out_expo').V(10, AKI, 'out_sine', chest=(16, -8, -4), hips_pos=(0, -2.0, 2.6), aim_r=(.9, .5, .1), aim_l=(-.9, .1, -.1), foot_l=(-3, 0, -1.8, 0, 10)).V(12.4, AKI, chest=(10, -6, -3), aim_r=(.9, .2, -.1), aim_l=(-.9, -.1, -.2), look=(4, 0, 0), foot_l=(-3, 0, -1.8, 0, 10))
    B = dict(ORE, hips=(-16, -14, 0), chest=(-20, -20, -8), torso=(-16, -8, -4), look=(-30, -10, 0), foot_l=(-3, 0, -1.8, -10, 10))
    p.V(14.2, B, 'out_cubic').V(19.4, B, 'linear', hips=(-18, -20, 0), chest=(-24, -26, -10), aim_r=(.5, -.4, -1), aim_l=(-.3, -.6, -.9), look=(-36, -18, 0))
    p.V(21.6, AKI, 'out_expo', hips=(8, 34, 0), chest=(16, 30, 6), torso=(6, 14, 0), look=(20, 30, 0), aim_r=(.9, -.2, -.5), aim_l=(-.9, -.3, .3), hips_pos=(0, -1.2, .8), foot_l=(-3, 0, -2.4, 0, 10), foot_r=(3.2, 0, 3.6, -10, 26))
    p.V(28, Y, 'inout_sine', hips=(4, 22, 0), chest=(8, 14, 4), look=(10, 10, 4), hips_pos=(0, -1.6, .8), aim_r=(.4, -1, .1), aim_l=(-.4, -1, .1))
    p.V(31, HIZA, 'in_quad', hips_pos=(0, -6.8, 0), foot_r=(2.6, .6, 6.6, -86, 6), foot_l=(-2.6, .6, 6.6, -86, 6), chest=(-14, 8, 4), look=(-40, 6, 4)).V(33.4, HIZA, 'out_sine', hips_pos=(0, -6.6, -.2), foot_r=(2.6, .6, 6.6, -86, 6), foot_l=(-2.6, .6, 6.6, -86, 6), chest=(-8, 8, 6), look=(-30, 6, 8))
    p.V(36.4, UTSU, 'in_cubic').V(37.6, UTSU, 'out_quad', root_pos=(0, 3.0, 9), chest=(8, 6, 0)).V(39, UTSU, 'in_quad').V(46, UTSU)
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.5, blade_r=.8)
    p.a.view('r', [(0, *FP_K), (3, (7.4, -7.4, -9), (12, -13, -3), -110, 'out_cubic'), (6.2, (2.4, -4.4, -13.4), (7.8, -11.4, -6), 20, 'in_quad'), (7.3, (.4, -3.0, -12.4), (6.8, -10, -6), 46, 'out_expo'), (10.6, (-5.6, -6.4, -10.4), (2.2, -11.4, -5), 128, 'inout_sine'), (13, (-1.0, -4.8, -14), (6.0, -10.4, -6), 96, 'in_quad'),
                     (19, (.6, -4.6, -13.8), (7, -10.4, -6), 92, 'linear'), (22, (9.8, -3.6, -9.8), (13.4, -9.4, -4), -86, 'out_expo'), (30, (9.8, -3.4, -9.6), (13.4, -9.2, -4), -88, 'out_sine'), (33, (8.4, -7.4, -9.8), (12.6, -13, -4), -40, 'in_quad'), (46, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [3, 1.5, 0, 0, 'out_sine'], [6.2, -1.6, .6, .8, 'in_quad'], [10.6, 1.6, -1.4, -2.2, 'inout_sine'], [13, .8, 1.2, 2.6, 'in_quad'], [19, .8, 1.6, 4, 'linear'], [22, 0, 0, -1.6, 'out_expo'], [30, 0, 0, 0, 'inout_sine'], [46, 0, 0, 0]])
    p.spot = (-.1, 1.05, .2)
    p.cam(12, (-2.6, 1.5, -2.6), (-2.9, 1.1, -1.9), (0, 1.1, -.5)).cam(8, (-1.9, .75, 1.6), (-2.1, .7, 1.75), (.2, 1.05, 0), fov=(-.12, -.18), roll=(4, 6)).cam(26, (-1.5, .8, 5.3), (-2.0, .9, 5.9), (.35, .95, 1.3), fov=(-.05, -.1))
    p.mark(7, 'ha', 0, 1.35, -.2, 60, .35).mark(13, 'ha', -.1, 1.02, .15, 3, 1).mark(21, 'ashi', .8, .05, 2.2, 0, .8).mark(36, 'ji', 0, .05, -.6, 0, .3)
    p.kagef = 11
    return p


def tsuki():
    """突き通し: 膝を蹴って前へ折らせ、胸を貫く。抜きざまに一回転して、横へ薙ぐ"""
    p = Pair('tsuki', 46, 12, 23)
    p.me(0, 0, 0, -3).me(4.6, 0, 0, -1.55, ease='out_quad').me(9, 0, 0, -1.95).me(12, 0, 0, -1.35, ease='in_cubic').me(18, 0, 0, -1.2, ease='linear').me(21, 0, 0, -1.75, ease='out_cubic').me(25, 0, 0, -1.6).me(33, 0, 0, -1.95).me(46, 0, 0, -1.95)
    p.foe(6, 0, 0, 0).foe(12, 0, 0, .08).foe(18, 0, 0, .28, ease='out_sine').foe(23, 0, 0, .4).foe(29, 0, 0, 1.0, ease='out_quad').foe(46, 0, 0, 1.0)
    HIKU = dict(G, hips=(-10, -52, 0), hips_pos=(0, -4.6, 1.6), torso=(-6, -14, 0), chest=(-6, -22, 0), look=(0, 2, 0), aim_r=(.6, .15, .5), forearm_r=(112, 0, 0), elbow_r=(60,), blade_r=(-.05, -.02, -1), aim_l=(-.1, .02, -1), forearm_l=(14, 0, 0), foot_l=(-2.6, 0, -6.4, 0, 6), foot_r=(3.6, 0, 6.6, -12, 56))
    TSUKU = dict(G, hips=(-14, 22, 0), hips_pos=(0, -4.6, -6.4), torso=(-8, 10, 0), chest=(-6, 26, 0), look=(4, -2, 0), aim_r=(-.12, .02, -1), forearm_r=(3, 0, 0), elbow_r=(0,), blade_r=(-.02, 0, -1), aim_l=(-.7, -.5, .7), forearm_l=(46, 0, 0), foot_l=(-2.8, 0, -12, 0, 4), foot_r=(3.2, 0, 4.2, -52, 24))
    p.A(0, G).A(2.6, RUN, 'out_quad')
    p.A(4.4, G, 'in_quad', hips=(8, 6, 0), hips_pos=(.6, -1.4, -.6), torso=(6, 4, 0), chest=(4, 6, 0), look=(-2, 0, 0), aim_r=(.7, -.1, .3), forearm_r=(70, 0, 0), blade_r=(.2, .5, -1), aim_l=(-.8, -.2, -.6), forearm_l=(60, 0, 0), foot_r=(2.2, 0, 1.2, 0, 20), footw_l=0, leg_l=(96, 0, -2), shin_l=(-84, 0, 0))
    p.A(5.8, G, 'out_expo', hips=(16, 8, 0), hips_pos=(.6, -1.2, -1.6), torso=(8, 4, 0), chest=(6, 6, 0), look=(-4, 0, 0), aim_r=(.8, .0, .4), forearm_r=(80, 0, 0), blade_r=(.1, .3, -1), aim_l=(-.9, -.2, -.3), forearm_l=(40, 0, 0), foot_r=(2.2, 0, 1.2, 0, 20), footw_l=0, leg_l=(62, 0, -2), shin_l=(-6, 0, 0))
    p.A(8.2, HIKU, 'inout_sine', footw_l=1).A(10.4, HIKU, 'out_sine', hips=(-11, -56, 0), hips_pos=(0, -5.2, 2.2), chest=(-6, -25, 0))
    p.A(12, TSUKU, 'in_cubic').A(18, TSUKU, 'linear', hips=(-15, 26, 0), chest=(-7, 30, 0), hips_pos=(0, -4.8, -7.2), look=(8, -2, 0))
    # 抜いて、左へ一回転
    p.A(19.8, TSUKU, 'in_quad', hips=(-2, -30, 0), hips_pos=(0, -3.6, -1.0), torso=(-2, -10, 0), chest=(0, -20, 0), look=(0, 8, 0), aim_r=(.6, -.1, -.2), forearm_r=(70, 0, 0), blade_r=(0, .02, -1), aim_l=(-.6, -.2, -.7), forearm_l=(50, 0, 0), foot_l=(-2.6, 0, -4, 0, 10), foot_r=(3.0, 0, 5.4, 0, 40))
    p.A(22.2, G, 'inout_sine', root=(0, 190, 0), hips=(-4, 30, 0), hips_pos=(0, -3.2, 0), chest=(-2, 20, 0), look=(0, 220, 0), aim_r=(.2, .1, 1), forearm_r=(30, 0, 0), blade_r=(-.6, .1, 1), aim_l=(.6, -.2, .8), forearm_l=(70, 0, 0), foot_r=(-2.0, .4, 2.0, -20, -150), foot_l=(2.2, 0, -1.0, 0, 170), footw_l=0, footw_r=0, leg_r=(-14, 0, 6), shin_r=(-30, 0, 0), leg_l=(20, 0, -4), shin_l=(-34, 0, 0), lookw=0, head=(0, 40, 0))
    p.A(24.2, G, 'in_quad', root=(0, 360, 0), hips=(-8, -6, 0), hips_pos=(0, -4.4, -3.0), torso=(-4, 0, 0), chest=(-4, 0, 0), aim_r=(.35, .12, -1), forearm_r=(4, 0, 0), blade_r=(.5, .02, -1), aim_l=(-.8, -.3, .5), forearm_l=(30, 0, 0), look=(2, 0, 0), foot_r=(3.4, 0, -8.6, 0, 10), foot_l=(-3.0, 0, 5.2, -36, 14), lookw=1, head=(0, 0, 0))
    p.A(25.6, G, 'out_expo', root=(0, 360, 0), hips=(-8, 30, 0), hips_pos=(0, -5.0, -3.4), torso=(-4, 14, 0), chest=(-2, 32, 5), look=(4, 0, 0), aim_r=(-1, .2, -.1), forearm_r=(6, 0, 0), blade_r=(-1, .15, .45), aim_l=(-.7, -.3, .8), forearm_l=(24, 0, 0), foot_r=(3.4, 0, -8.6, 0, 10), foot_l=(-3.0, 0, 5.8, -44, 14))
    p.A(32, G, 'out_sine', root=(0, 360, 0), hips=(-7, 32, 0), hips_pos=(0, -4.8, -3.0), torso=(-4, 15, 0), chest=(0, 36, 6), look=(2, 0, 0), aim_r=(-1, .28, .05), forearm_r=(8, 0, 0), blade_r=(-1, .2, .6), aim_l=(-.7, -.3, .8), forearm_l=(26, 0, 0), foot_r=(3.4, 0, -8.6, 0, 10), foot_l=(-3.0, 0, 5.8, -40, 14))
    p.A(46, G, root=(0, 360, 0), hips=(-5, 24, 0), foot_r=(3.0, 0, -5.4, 0, 6), foot_l=(-3, 0, 5.4, -10, 30))
    p.a.lag(blade_r=.3, aim_l=.4, forearm_l=.7)
    p.a.wrap('root', 34, (0, -360, 0))
    p.V(0, Y).V(4.8, Y)
    p.V(6.2, Y, 'out_expo', hips=(-22, 10, 0), hips_pos=(0, -4.6, 2.4), torso=(-14, 4, 0), chest=(-16, 8, 0), look=(-4, 0, 0), aim_r=(.8, -.5, -.6), aim_l=(-.8, -.3, -.6), foot_l=(-3, 0, 4.8, -40, 10), foot_r=(3.2, 0, 4.6, -10, 26))
    p.V(10.8, Y, 'inout_sine', hips=(-10, 6, 0), hips_pos=(0, -4.2, 1.6), torso=(-6, 2, 0), chest=(-4, 4, 0), look=(0, 0, 0), aim_r=(.7, -.8, -.4), aim_l=(-.6, -.8, -.5), foot_l=(-3, 0, 3.6, -20, 10), foot_r=(3.2, 0, 4.6, 0, 26))
    T = dict(ORE, hips=(-6, 0, 0), hips_pos=(0, -1.2, 3.6), torso=(-10, 0, 0), chest=(-16, -4, 0), look=(26, 0, 0), aim_r=(.6, -.1, -1), aim_l=(-.7, 0, -1), forearm_r=(30, 0, 0), forearm_l=(24, 0, 0), foot_l=(-3, 0, 2.8, -50, 10), foot_r=(3.2, 0, 5.2, -50, 20))
    p.V(13, T, 'out_expo').V(18.4, T, 'linear', hips_pos=(0, -.6, 4.2), chest=(-22, -4, 0), look=(12, 0, 0), aim_r=(.5, -.5, -1), aim_l=(-.6, -.4, -1))
    p.V(20.4, Y, 'out_cubic', hips=(-12, 0, 0), hips_pos=(0, -3.2, 1.0), chest=(-20, 4, 0), torso=(-10, 0, 0), look=(-26, 0, 0), aim_r=(.2, -.8, -.7), forearm_r=(70, 0, 0), aim_l=(-.2, -.8, -.7), forearm_l=(80, 0, 0))
    p.V(23.9, Y, hips=(-6, 0, 0), hips_pos=(0, -2.6, 1.0), chest=(-10, 4, 0), look=(-14, 0, 0), aim_r=(.2, -.8, -.7), forearm_r=(74, 0, 0), aim_l=(-.2, -.8, -.7), forearm_l=(84, 0, 0))
    p.V(25.4, AKI, 'out_expo', hips=(14, 40, 0), torso=(8, 18, 0), chest=(16, 30, 8), look=(18, 44, 10), aim_r=(.9, .3, -.7), aim_l=(-.9, .2, .5), hips_pos=(0, -1.4, 2), foot_l=(-3, 0, -2.6, 0, 10))
    p.V(28.2, AKI, 'in_quad', root=(38, 20, 0), root_pos=(0, .4, 0), hips=(10, 20, 0), torso=(6, 6, 0), chest=(12, 14, 4), look=(50, 20, 0), aim_r=(.9, .5, -.7), aim_l=(-.9, .5, -.5), hips_pos=(0, -2, 0), footw_l=.2, footw_r=.2, leg_r=(26, 0, 6), shin_r=(-40, 0, 0), leg_l=(40, 0, -4), shin_l=(-30, 0, 0))
    p.V(30.6, AO, 'in_quad', root=(90, 14, 0), root_pos=(0, 2.1, 0)).V(31.8, AO, 'out_quad', root=(90, 14, 0), root_pos=(0, 3.4, 0), leg_l=(40, 0, -4)).V(33.2, AO, 'in_quad', root=(90, 14, 0), root_pos=(0, 2.1, 0)).V(46, AO, root=(90, 14, 0), root_pos=(0, 2.1, 0))
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.5, blade_r=.8)
    p.a.view('r', [(0, *FP_K), (3, (7.4, -7.4, -9), (12, -13, -3), -60, 'out_cubic'), (5.8, (8.2, -4.0, -8.6), (12.6, -10, -2), 30, 'inout_sine'), (10.4, *fpw((6.2, -5.6, -7.6), (7.8, -12.8, -6.6), (-.12, .08, -1)), 'inout_sine'), (12, *fpw((1.8, -5.0, -14.2), (4.2, -12.4, -12.4), (-.06, .1, -1)), 'in_cubic'), (18, *fpw((1.6, -4.9, -14.8), (4.0, -12.3, -13), (-.05, .1, -1)), 'linear'),
                     (19.8, (6.2, -4.6, -9), (10.6, -10.6, -2), 80, 'in_quad'), (22.2, (9.6, -5.4, -8.6), (13.6, -11, -3), -70, 'inout_sine'), (24.2, (4.8, -3.6, -13), (10.4, -9, -6), -90, 'in_quad'), (25.6, (-6.4, -3.0, -11.2), (3.0, -8.4, -6), 92, 'out_expo'), (32, (-6.8, -2.8, -10.8), (2.6, -8.2, -6), 94, 'out_sine'), (46, *FP_K, 'inout_sine')])
    p.a.view('l', [(0, *FP_OFF_L), (5.8, *FP_OFF_L), (9, (-3.6, -4.6, -13.4), (-8.6, -11, -6), 70, 'inout_sine'), (10.6, (-3.4, -4.6, -13.6), (-8.4, -11, -6), 70), (12, *FP_OFF_L, 'in_quad'), (46, *FP_OFF_L)])
    p.a.cam(rot=[[0, 0, 0, 0], [5.8, -1.6, 0, 1.2, 'out_quad'], [10.4, .8, 1.6, 1.8, 'inout_sine'], [12, .4, -.8, -1.2, 'in_cubic'], [18, .6, -1, -1.6, 'linear'], [22.2, 0, 3, -4, 'inout_sine'], [25.6, 0, -2, 4, 'out_expo'], [32, 0, 0, 1, 'inout_sine'], [46, 0, 0, 0]])
    p.spot = (0, 1.25, .1)
    p.cam(11, (2.7, 1.3, -2.3), (2.9, 1.1, -1.9), (0, 1.1, -.6)).cam(8, (1.5, 1.0, 1.7), (1.6, .95, 1.95), (0, 1.25, -.35), fov=(-.14, -.2), roll=(-5, -7)).cam(27, (-2.6, .7, -1.9), (-3.0, .9, -2.5), (0, 1.0, -.2), fov=(0, -.04))
    p.mark(5.6, 'te', 0, .6, -.2, 0, .45).mark(12, 'tsuki', 0, 1.25, .1, 0, 1).mark(20, 'ashi', 0, .05, -1.7, 0, .4).mark(25, 'ha', 0, 1.2, .3, 6, .6).mark(31, 'ji', 0, .05, 1.6, 0, .4)
    return p


# ================================================================ 短い刃

def futokoro():
    """懐巡り: 腿を裂いて膝をつかせ、脇を回り込んで背後から断つ"""
    p = Pair('futokoro', 42, 15, 22)
    p.me(0, 0, 0, -3).me(4.4, .1, 0, -1.25, ease='out_quad').me(6.2, .75, 0, -.85, -10).me(9.5, 1.2, 0, .1, 80, ease='linear').me(12.6, .35, 0, 1.1, 172, ease='out_sine').me(15, .1, 0, 1.08, 180, ease='in_quad').me(21, .05, 0, 1.04, 180, ease='linear').me(24.5, 0, 0, 1.5, 180, ease='out_cubic').me(42, 0, 0, 1.6, 180)
    p.foe(5.6, 0, 0, 0).foe(21, 0, 0, 0).foe(26, 0, 0, -.25).foe(42, 0, 0, -.25)
    LO = dict(G, hips=(-20, 24, 0), hips_pos=(0, -6.2, -2), torso=(-14, 8, 0), chest=(-14, 14, 0), look=(4, -4, 0), aim_r=(-.9, -.5, -.5), forearm_r=(64, 0, 0), blade_r=(-.7, -.1, .8), aim_l=(-.6, -.5, -.6), forearm_l=(80, 0, 0), foot_l=(-2.6, 0, -8, 0, 6), foot_r=(3.2, 0, 5.6, -44, 24))
    p.A(0, G).A(2.4, RUN, 'out_quad').A(4.4, LO, 'inout_sine')
    p.A(5.6, LO, 'in_quad', hips=(-22, -10, 0), chest=(-16, -8, 0), aim_r=(-.2, -.85, -.8), forearm_r=(10, 0, 0), blade_r=(-.6, -.1, -.8), foot_r=(3.6, 0, -8.5, 0, 0), foot_l=(-2.8, 0, 3.6, -40, 12))
    p.A(6.8, LO, 'out_expo', hips=(-18, -34, 0), chest=(-10, -30, 0), aim_r=(.95, -.4, -.4), forearm_r=(8, 0, 0), blade_r=(.95, 0, -.2), look=(0, 14, 0), foot_r=(3.6, 0, -8.5, 0, 0), foot_l=(-2.8, 0, 3.6, -46, 12))
    p.A(9.8, G, 'inout_sine', hips=(-12, 10, 0), hips_pos=(0, -4.6, 0), torso=(-8, 6, 0), chest=(-6, 12, 0), look=(0, 24, 0), aim_r=(.8, -.1, -.3), forearm_r=(70, 0, 0), blade_r=(.2, .7, -.7), aim_l=(-.8, -.3, -.5), forearm_l=(60, 0, 0), foot_l=(-3.4, 1.2, -4, 0, 30), foot_r=(3.4, 0, 4, -30, 10))
    p.A(12.6, G, 'inout_sine', hips=(-2, -34, 0), hips_pos=(0, -2.6, .8), torso=(0, -12, 0), chest=(8, -24, -6), look=(-4, 0, 0), aim_r=(.9, .75, .5), forearm_r=(50, 0, 0), blade_r=(.5, .7, .5), aim_l=(-.05, .1, -1), forearm_l=(24, 0, 0), foot_l=(-2.6, 0, -4.6, 0, 6), foot_r=(3.4, 0, 5.2, -20, 40))
    KI = dict(G, hips=(-8, 14, 0), hips_pos=(0, -3.6, -1.6), torso=(-6, 8, 0), chest=(-10, 20, 4), look=(-8, 0, 0), aim_r=(-.1, .1, -1), forearm_r=(10, 0, 0), blade_r=(-.95, -.1, -.35), aim_l=(-.35, .15, -1), forearm_l=(30, 0, 0), foot_l=(-2.6, 0, -5.6, 0, 6), foot_r=(3.4, 0, 5.2, -40, 30))
    p.A(15, KI, 'in_quad').A(21, KI, 'linear', chest=(-12, 30, 5), aim_r=(-.55, -.05, -1), blade_r=(-1, -.15, .1))
    p.A(22.6, KI, 'out_expo', hips=(-10, 44, 0), chest=(-8, 40, 6), torso=(-6, 16, 0), hips_pos=(0, -4.6, -1), aim_r=(-1, -.5, .3), forearm_r=(8, 0, 0), blade_r=(-.7, -.35, .7), aim_l=(-.7, -.2, .6), forearm_l=(40, 0, 0))
    ZA = dict(G, hips=(-14, 40, 0), hips_pos=(0, -5.8, .4), torso=(-8, 14, 0), chest=(-10, 26, 0), look=(-2, 0, 0), aim_r=(-.9, -.35, -.5), forearm_r=(66, 0, 0), blade_r=(-.6, .3, .8), aim_l=(-.6, -.9, -.3), forearm_l=(30, 0, 0), foot_l=(-3.2, 0, -5.6, 0, 10), foot_r=(3.6, 0, 6.4, -30, 40))
    p.A(26, ZA, 'inout_sine').A(33, ZA, 'inout_sine', hips_pos=(0, -5.3, .3), chest=(-8, 22, 0)).A(42, G)
    p.a.lag(blade_r=.3, aim_l=.4, forearm_l=.7)
    K1 = dict(HIZA, hips=(-14, -10, 6), chest=(-18, -8, 6), look=(-30, -10, 10), aim_r=(.3, -1, -.4), aim_l=(-.4, -1, -.5), foot_l=(-3, 0, -3.6, 0, 8), hips_pos=(0, -6.2, 1.2))
    p.V(0, Y).V(5.2, Y).V(7.4, K1, 'out_cubic').V(12.6, K1, 'inout_sine', chest=(-10, 10, 4), look=(-14, 40, 4))
    B = dict(K1, hips=(8, 0, 0), chest=(18, -6, 0), torso=(8, 0, 0), look=(40, 0, 0), aim_r=(.8, -.5, .5), aim_l=(-.8, -.4, .5), forearm_r=(30, 0, 0), forearm_l=(36, 0, 0), hips_pos=(0, -5.8, .2))
    p.V(16, B, 'out_expo').V(21.2, B, 'linear', chest=(23, -8, 0), look=(46, 0, 0), aim_r=(.8, -.3, .6), aim_l=(-.8, -.2, .6))
    p.V(23.4, HIZA, 'out_cubic', hips=(4, -26, 0), chest=(6, -24, -6), look=(6, -30, -8), aim_r=(.7, -.7, -.2), aim_l=(-.7, -.7, .2)).V(26.4, HIZA, 'inout_sine', chest=(-2, -8, 0), look=(-10, -4, 0))
    p.V(29.6, UTSU, 'in_cubic').V(30.8, UTSU, 'out_quad', root_pos=(0, 3.0, 9)).V(32, UTSU, 'in_quad').V(42, UTSU)
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.5)
    p.a.view('r', [(0, *FP_K), (4.2, (-4.8, -7.6, -10.4), (3, -12.4, -5), 110, 'out_cubic'), (5.6, (2, -7.4, -14), (8, -12, -6), 60, 'in_quad'), (6.8, (9.4, -5.6, -10), (13.4, -10.6, -4), -70, 'out_expo'), (12.6, (8.4, 1.6, -9), (12.6, -4, -3), -40, 'inout_sine'), (15, (1.4, -2.2, -13.6), (8, -8, -6), 80, 'in_quad'), (21, (-1.2, -2.6, -13.2), (6.4, -8, -6), 96, 'linear'),
                     (22.6, (-7.4, -6.2, -10), (2, -10.6, -5), 116, 'out_expo'), (33, (-5.4, -7.0, -10.4), (3, -11.6, -5), 100, 'inout_sine'), (42, *FP_K, 'inout_sine')])
    p.a.view('l', [(0, *FP_OFF_L), (10, *FP_OFF_L), (13, (-3.6, -4.4, -13.6), (-8.8, -10.8, -6), 80, 'inout_sine'), (21, (-3.8, -4.2, -13.4), (-9, -10.8, -6), 80), (23, *FP_OFF_L, 'in_quad'), (42, *FP_OFF_L)])
    p.a.cam(rot=[[0, 0, 0, 0], [5.6, 2.4, -1, -2, 'inout_sine'], [6.8, 1, 1.4, 2.4, 'out_expo'], [10, 0, 0, 5, 'inout_sine'], [15, .6, 0, 0, 'inout_sine'], [21, .8, -.8, -1.4, 'linear'], [22.6, 0, 1.6, 2, 'out_expo'], [42, 0, 0, 0, 'inout_sine']])
    p.spot = (0, 1.05, .15)
    p.low = True
    p.cam(11, (2.8, 1.2, -1.9), (3.2, 1.0, -.6), (.2, .9, -.1)).cam(11, (1.7, .8, -1.9), (1.5, .75, -2.1), (.05, .95, .3), fov=(-.12, -.18), roll=(5, 7)).cam(20, (-2.5, .8, -2.1), (-2.9, .9, -2.5), (0, .8, .5))
    p.mark(6, 'ha', .15, .6, -.1, 12, .45).mark(9, 'ashi', 1.2, .05, .1, 0, .4).mark(15, 'ha', 0, 1.1, .2, 28, 1).mark(30, 'ji', 0, .05, -.9, 0, .35)
    return p


def kakeagari():
    """駆け上がり: 腿と胸を踏んで跳び、真上から刃を突き立て、そのまま相手ごと地へ倒す"""
    p = Pair('kakeagari', 48, 14, 21)
    p.me(0, 0, 0, -3).me(4, .1, 0, -1.25, ease='out_quad').me(6, .12, .35, -.95).me(8.5, 0, 1.05, -.85, ease='out_sine').me(11.5, 0, 1.75, -.72, ease='out_quad').me(14, 0, .92, -.22, ease='in_quad').me(20, 0, .62, .08, ease='linear').me(21.2, 0, .3, .62, ease='in_quad').me(33, 0, .3, .62).me(36.5, 0, .75, -.6, ease='out_sine').me(39, 0, 0, -1.5, ease='in_quad').me(48, 0, 0, -1.5)
    p.foe(6, 0, 0, 0).foe(14, 0, 0, .05).foe(21, 0, 0, .15).foe(48, 0, 0, .15)
    p.A(0, G).A(2.2, RUN, 'out_quad')
    p.A(4.2, G, 'inout_sine', hips=(-10, 10, 0), hips_pos=(0, -2.4, 0), look=(8, 0, 0), aim_r=(.6, -.7, .6), forearm_r=(50, 0, 0), blade_r=(.2, .4, 1), aim_l=(-.4, -.3, -1), forearm_l=(60, 0, 0), foot_r=(2.6, 6.6, -9.0, 10, 0), foot_l=(-2.4, 0, 5, -30, 6))
    p.A(6.4, G, 'out_sine', hips=(-16, 0, 0), hips_pos=(0, 0, 0), torso=(-8, 0, 0), chest=(-10, 0, 0), look=(4, 0, 0), aim_r=(.7, -.2, .5), forearm_r=(70, 0, 0), blade_r=(.2, .8, .5), aim_l=(-.4, .3, -1), forearm_l=(40, 0, 0), foot_r=(2.4, 1.0, -7.5, -8, 0), foot_l=(-2.4, 1, 6, -50, 6))
    AG = dict(G, hips=(-8, 0, 0), hips_pos=(0, 0, 0), torso=(4, 0, 0), chest=(10, 0, 0), look=(-24, 0, 0), aim_r=(.42, 1, -.1), forearm_r=(60, 0, 0), blade_r=(-.1, -.8, -.7), aim_l=(-.42, 1, -.1), forearm_l=(66, 0, 0), foot_r=(2.6, 2, 2, -50, 6), foot_l=(-2.4, 1, -7, -20, 6))
    p.A(8.7, AG, 'inout_sine', foot_l=(-2.0, .4, -7.6, 0, 0), foot_r=(2.6, 4, 4, -60, 6), hips_pos=(0, -2, 0), aim_r=(.6, .5, .1))
    p.A(11.6, AG, 'inout_sine', footw_r=0, footw_l=0, leg_r=(52, 0, 8), shin_r=(-96, 0, 0), leg_l=(34, 0, -8), shin_l=(-104, 0, 0), chest=(20, 0, 0), torso=(8, 0, 0), look=(-40, 0, 0))
    SA = dict(G, hips=(-30, 0, 0), hips_pos=(0, -1.6, 0), torso=(-14, 0, 0), chest=(-20, 0, 0), look=(-40, 0, 0), aim_r=(.02, -.62, -.85), forearm_r=(14, 0, 0), blade_r=(-.05, -1, -.32), aim_l=(.5, -.62, -.95), forearm_l=(18, 0, 0), footw_r=0, footw_l=0, leg_r=(74, 0, 16), shin_r=(-112, 0, 0), leg_l=(74, 0, -16), shin_l=(-112, 0, 0))
    p.A(14, SA, 'in_cubic').A(20, SA, 'linear', chest=(-24, 0, 0), hips=(-34, 0, 0), leg_r=(80, 0, 18), leg_l=(80, 0, -18))
    ST = dict(SA, hips=(-22, 0, 0), hips_pos=(0, -4.8, 0), torso=(-18, 0, 0), chest=(-26, 0, 0), look=(-46, 0, 0), leg_r=(88, 0, 24), shin_r=(-128, 0, 0), leg_l=(88, 0, -24), shin_l=(-128, 0, 0), aim_r=(-.1, -1, -.5), aim_l=(.5, -1, -.6), forearm_r=(6, 0, 0), forearm_l=(10, 0, 0), blade_r=(0, -1, -.2))
    p.A(21.6, ST, 'in_quad').A(23, ST, 'out_quad', chest=(-18, 0, 0), hips_pos=(0, -4.2, 0)).A(28, ST, 'inout_sine', chest=(-23, 0, 0))
    p.A(30.4, ST, 'inout_sine', chest=(-10, -12, 0), hips=(-14, 0, 0), look=(-30, 0, 0), aim_r=(.5, .2, -.6), forearm_r=(60, 0, 0), blade_r=(.2, -.9, -.5), aim_l=(-.6, -.7, -.6), forearm_l=(30, 0, 0))
    p.A(33, ST, 'inout_sine', hips=(-26, 0, 0), hips_pos=(0, -5.6, 0), chest=(-16, -8, 0), look=(-10, 0, 0), aim_r=(.8, -.1, .3), forearm_r=(50, 0, 0), blade_r=(.5, .1, 1), aim_l=(-.5, -.9, -.4))
    p.A(36.2, G, 'out_sine', hips=(4, -8, 0), hips_pos=(0, -.4, 0), torso=(0, 0, 0), chest=(4, -6, 0), look=(-14, 0, 0), aim_r=(.9, .3, .3), forearm_r=(40, 0, 0), blade_r=(.7, .5, .3), aim_l=(-.9, .3, -.2), forearm_l=(40, 0, 0), footw_r=0, footw_l=0, leg_r=(50, 0, 8), shin_r=(-70, 0, 0), leg_l=(76, 0, -8), shin_l=(-80, 0, 0))
    p.A(39.4, G, 'in_quad', hips=(-20, -24, 0), hips_pos=(0, -6.4, .6), chest=(-16, -10, 0), look=(6, 0, 0), aim_r=(.9, -.5, .3), forearm_r=(30, 0, 0), blade_r=(.7, -.1, .8), aim_l=(-.4, -.9, -.6), forearm_l=(20, 0, 0)).A(48, G)
    p.a.lag(blade_r=.2, aim_l=.3)
    p.V(0, Y).V(4.4, Y).V(6, Y, 'out_cubic', hips=(-16, 0, 0), hips_pos=(0, -4.4, 1.6), chest=(-12, 6, 0), look=(10, 0, 0), foot_r=(3.2, 0, 4.4, -10, 26), foot_l=(-3, 0, -3.4, 0, 6))
    p.V(8.6, Y, 'inout_sine', hips=(-4, 0, 0), hips_pos=(0, -4.8, 2.6), chest=(8, 2, 0), look=(26, 0, 0), aim_r=(.8, -.4, -.4), aim_l=(-.8, -.4, -.4), foot_r=(3.2, 0, 5.4, 0, 26), foot_l=(-3, 0, -3.0, 0, 6))
    p.V(13.2, Y, 'inout_sine', hips=(0, 0, 0), hips_pos=(0, -3.8, 2.4), chest=(10, 2, 0), look=(36, 0, 0), aim_r=(.8, .1, -.6), aim_l=(-.8, .1, -.6), foot_r=(3.2, 0, 5.4, 0, 26), foot_l=(-3, 0, -3.0, 0, 6))
    p.V(15.4, AKI, 'out_expo', root=(24, 0, 0), root_pos=(0, 0, 1), hips=(8, 0, 0), hips_pos=(0, -4.2, 0), chest=(4, 0, 0), look=(40, 0, 0), aim_r=(.8, .5, -.8), aim_l=(-.8, .5, -.8), foot_l=(-3, 0, -2.4, 14, 6), foot_r=(3.2, 0, 1.4, 14, 16))
    p.V(20, AKI, 'linear', root=(40, 0, 0), root_pos=(0, 0, 1), hips=(8, 0, 0), hips_pos=(0, -4.4, 0), chest=(2, 0, 0), look=(56, 0, 0), aim_r=(.9, .7, -.6), aim_l=(-.9, .7, -.6), foot_l=(-3, .6, -5, 34, 6), foot_r=(3.2, 0, 0, 24, 16))
    p.V(21.5, AO, 'in_quad', root_pos=(0, 2.1, -1), footw_l=0, footw_r=0).V(22.7, AO, 'out_quad', root_pos=(0, 3.2, -1), chest=(-16, 0, 0), leg_r=(30, 0, 8), leg_l=(52, 0, -4), look=(70, 0, 0)).V(24.6, AO, 'in_quad', root_pos=(0, 2.1, -1)).V(48, AO, root_pos=(0, 2.1, -1))
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.4)
    p.a.view('r', [(0, *FP_K), (4.2, (7.8, -6.6, -8.8), (12, -12.4, -3), -20, 'out_cubic'), (8.7, (7.2, 1.2, -9.4), (11.4, -4.6, -3), 0, 'inout_sine'), (11.6, (4.4, 10.5, -8), (10, 7, -2), 10, 'inout_sine'), (14, *fpw((1.6, -3.9, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6)), 'in_cubic'), (20, *fpw((1.6, -3.9, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6)), 'linear'), (21.6, *fpw((1.6, -5.0, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6)), 'in_quad'),
                     (28, *fpw((1.6, -5.0, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6))), (30.4, (6.4, -4.2, -9.4), (11.6, -9.6, -3), -30, 'inout_sine'), (39.4, (8.8, -7.2, -9), (13, -12, -3), -60, 'inout_sine'), (48, *FP_K, 'inout_sine')])
    p.a.view('l', [(0, *FP_OFF_L), (8.7, *FP_OFF_L), (11.6, (-4.4, 10.5, -8), (-10, 7, -2), 10, 'inout_sine'), (14, (-1.4, -3.6, -12.8), (-9.8, -8.8, -8), 60, 'in_cubic'), (20, (-1.4, -3.6, -12.8), (-9.8, -8.8, -8), 60, 'linear'), (21.6, (-1.4, -4.7, -12.4), (-9.8, -9.4, -8), 60, 'in_quad'), (28, (-1.4, -4.7, -12.4), (-9.8, -9.4, -8), 60), (31, *FP_OFF_L, 'inout_sine'), (48, *FP_OFF_L)])
    p.a.cam(rot=[[0, 0, 0, 0], [6, -2, 0, 1.5, 'inout_sine'], [11.6, 1.5, 0, 0, 'inout_sine'], [14, 2.6, 0, 0, 'in_cubic'], [20, 3, 0, -2, 'linear'], [21.6, 4.5, 0, 0, 'in_quad'], [24, 1, 0, 0, 'out_sine'], [48, 0, 0, 0, 'inout_sine']])
    p.spot = (0, 1.3, .05)
    p.cam(13, (2.9, .7, -1.7), (3.1, .8, -1.2), (0, 1.3, -.4), (0, 1.9, -.3)).cam(9, (-2.6, 1.0, 2.0), (-2.8, .9, 2.1), (0, 1.75, 0), (0, 1.3, .2), fov=(-.02, -.08), roll=(-6, -8)).cam(26, (2.7, .9, -1.4), (3.2, 1.1, -2.4), (0, .7, .4), (0, .8, -.3))
    p.mark(4.6, 'te', .1, .6, -.3, 0, .3).mark(8, 'te', 0, 1.25, -.25, 0, .4).mark(14, 'tsuki', 0, 1.3, .1, 80, 1).mark(21, 'ji', 0, .05, .9, 0, .9).mark(39, 'ashi', 0, .05, -1.5, 0, .5)
    return p


# ================================================================ 大物（両手で扱う長く重い物）

BOTH = dict(aim_l=(.45, -.2, -1), forearm_l=(40, 0, 0))


def nagitate():
    """薙ぎ伏せ: 足元を大きく薙いで宙へ浮かせ、一回転の勢いで頭上から地へ叩き割る"""
    p = Pair('nagitate', 50, 17, 24, slow=5)
    p.me(0, 0, 0, -3).me(5, 0, 0, -1.85, ease='out_quad').me(17, 0, 0, -1.6).me(50, 0, 0, -1.6)
    p.foe(50, 0, 0, .1)
    KA = dict(G, hips=(-6, -40, 0), hips_pos=(0, -4.6, .8), torso=(-6, -14, 0), chest=(-8, -26, 0), look=(0, 4, 0), aim_r=(1, -.3, .3), forearm_r=(24, 0, 0), blade_r=(.8, -.1, .8), aim_l=(.8, -.5, -.6), forearm_l=(20, 0, 0), foot_l=(-3.4, 0, -6, 0, 6), foot_r=(4.2, 0, 5.6, 0, 50))
    p.A(0, G).A(2.6, RUN, 'out_quad').A(5.4, KA, 'inout_sine')
    p.A(7.4, KA, 'in_quad', hips=(-20, 8, 0), hips_pos=(0, -6.2, -1), torso=(-14, 4, 0), chest=(-18, 10, 0), look=(4, 0, 0), aim_r=(.1, -.9, -.9), forearm_r=(4, 0, 0), blade_r=(.1, -.12, -1), aim_l=(.4, -.9, -.8), forearm_l=(14, 0, 0))
    p.A(8.8, KA, 'out_quad', hips=(-16, 46, 0), hips_pos=(0, -5.8, -.6), torso=(-10, 16, 0), chest=(-10, 34, 0), look=(4, 10, 0), aim_r=(-.9, -.6, -.4), forearm_r=(6, 0, 0), blade_r=(-1, .05, .1), aim_l=(-.6, -.6, .3), forearm_l=(40, 0, 0))
    p.A(11.6, G, 'inout_sine', root=(0, 200, 0), hips=(-4, 30, 0), hips_pos=(0, -3.0, 0), torso=(0, 10, 0), chest=(6, 20, 0), lookw=0, head=(0, 40, 0), aim_r=(-.6, .3, .9), forearm_r=(20, 0, 0), blade_r=(-.4, .5, 1), aim_l=(-.2, .4, 1), forearm_l=(40, 0, 0), footw_r=0, footw_l=0, leg_r=(20, 0, 6), shin_r=(-46, 0, 0), leg_l=(-10, 0, -6), shin_l=(-20, 0, 0))
    p.A(14.6, G, 'inout_sine', root=(0, 360, 0), hips=(4, -10, 0), hips_pos=(0, -1.4, .6), torso=(6, -4, 0), chest=(20, -8, 0), look=(4, 0, 0), aim_r=(.3, 1, .35), forearm_r=(50, 0, 0), blade_r=(.05, .1, 1), aim_l=(-.1, 1, .3), forearm_l=(56, 0, 0), foot_l=(-3.2, 0, -5.4, 0, 6), foot_r=(4, 0, 5.4, -36, 36))
    TA = dict(G, root=(0, 360, 0), hips=(-12, 0, 0), hips_pos=(0, -3.0, -2.4), torso=(-10, 0, 0), chest=(-12, 0, 0), look=(-2, 0, 0), aim_r=(.02, .32, -1), forearm_r=(6, 0, 0), blade_r=(0, .1, -1), aim_l=(.5, .25, -1), forearm_l=(16, 0, 0), foot_l=(-3.4, 0, -7, 0, 6), foot_r=(4.2, 0, 5.4, -40, 34))
    p.A(17, TA, 'in_cubic').A(22, TA, 'linear', hips_pos=(0, -3.6, -2.8), chest=(-14, 0, 0), aim_r=(.02, .16, -1), blade_r=(0, -.04, -1), aim_l=(.5, .1, -1))
    W = dict(TA, hips=(-30, 0, 0), hips_pos=(0, -7.4, -2.6), torso=(-20, 0, 0), chest=(-26, 0, 0), look=(-22, 0, 0), aim_r=(.0, -.95, -.9), forearm_r=(4, 0, 0), blade_r=(0, -.22, -1), aim_l=(.45, -.95, -.85), forearm_l=(12, 0, 0))
    p.A(23.4, W, 'in_quad').A(24.6, W, 'out_quad', hips_pos=(0, -6.6, -2.4), chest=(-22, 0, 0)).A(32, W, 'inout_sine', hips_pos=(0, -7.0, -2.4), chest=(-24, 0, 0))
    p.A(37, G, 'inout_sine', root=(0, 360, 0), hips=(-6, -30, 0), hips_pos=(0, -4, .6), chest=(-4, -14, 0), look=(-10, 2, 0), aim_r=(.7, .2, -.7), forearm_r=(80, 0, 0), blade_r=(.3, .5, 1), aim_l=(.2, -.1, -1), forearm_l=(60, 0, 0), foot_l=(-3.4, 0, -6, 0, 6), foot_r=(4.2, 0, 5.4, 0, 40)).A(50, G, root=(0, 360, 0))
    p.a.wrap('root', 40, (0, -360, 0))
    p.a.lag(blade_r=.35)
    p.V(0, Y).V(6.8, Y)
    AIRV = dict(AKI, footw_r=0, footw_l=0, hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(0, 0, 0))
    p.V(8.6, AIRV, 'out_cubic', root=(34, 14, -22), root_pos=(4, 6, -6), chest=(-14, 0, 0), look=(10, 0, 0), leg_r=(34, 0, 12), shin_r=(-20, 0, 0), leg_l=(50, 0, 0), shin_l=(-34, 0, 0), aim_r=(.9, .5, -.4), aim_l=(-.9, .4, -.4))
    p.V(12.4, AIRV, 'out_sine', root=(74, 40, -10), root_pos=(3, 21, -10), chest=(10, 0, 0), look=(100, 20, 0), leg_r=(10, 0, 10), shin_r=(-40, 0, 0), leg_l=(34, 0, -8), shin_l=(-26, 0, 0), aim_r=(.9, .8, .4), aim_l=(-.9, .7, .2))
    p.V(16.8, AIRV, 'in_sine', root=(88, 62, 0), root_pos=(-9, 17, -5), chest=(14, 0, 0), look=(110, 40, 0), leg_r=(-6, 0, 10), shin_r=(-30, 0, 0), leg_l=(24, 0, -8), shin_l=(-40, 0, 0), aim_r=(.5, 1, .6), aim_l=(-.5, 1, .4))
    p.V(18.2, AIRV, 'out_expo', root=(90, 64, 0), root_pos=(-9, 13.5, -5), torso=(-14, 0, 0), chest=(-24, 0, 0), look=(60, 40, 0), leg_r=(44, 0, 10), shin_r=(-16, 0, 0), leg_l=(56, 0, -8), shin_l=(-20, 0, 0), aim_r=(.5, 1, -.3), aim_l=(-.5, 1, -.3)).V(22, AIRV, 'linear', root=(90, 64, 0), root_pos=(-9, 11, -5), torso=(-16, 0, 0), chest=(-26, 0, 0), look=(56, 40, 0), leg_r=(50, 0, 10), shin_r=(-16, 0, 0), leg_l=(62, 0, -8), shin_l=(-20, 0, 0), aim_r=(.5, 1, -.3), aim_l=(-.5, 1, -.3))
    F = dict(AO, root=(90, 64, 0), root_pos=(-9, 2.1, -5), look=(84, 70, 0))
    p.V(23.4, F, 'in_quad').V(25.4, F, 'out_quad', root_pos=(-9, 6.0, -5), chest=(-14, 0, 0), leg_r=(34, 0, 8), leg_l=(46, 0, -4), aim_r=(.6, .8, .3), aim_l=(-.6, .8, .2)).V(28, F, 'in_quad').V(50, F)
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.4)
    p.a.view('r', [(0, *FP_K), (5.4, (9.2, -7.4, -8.6), (13, -12, -3), -70, 'inout_sine'), (7.4, (2.4, -7.6, -13), (8, -12.4, -6), -20, 'in_quad'), (8.8, (-6.6, -6.6, -10.6), (2, -11, -5), 104, 'out_quad'), (11.6, (-7, 0, -9), (0, -6, -3), 60, 'inout_sine'), (14.6, (4.8, 10.4, -8), (10, 7, -2), 10, 'inout_sine'), (17, (2.4, -3.8, -13.8), (7.8, -8.8, -6), 10, 'in_cubic'), (22, (2.4, -4.6, -13.6), (7.8, -9.6, -6), 10, 'linear'),
                     (23.4, (2.4, -8.2, -11.8), (7.8, -12.8, -5), 10, 'in_quad'), (32, (2.4, -7.8, -11.8), (7.8, -12.6, -5), 10), (50, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [5.4, .6, -1.5, -1, 'inout_sine'], [8.8, 1.5, 2.4, 4, 'inout_sine'], [14.6, -3, 0, -2, 'inout_sine'], [17, 1.4, 0, 0, 'in_cubic'], [22, 2, 0, 0, 'linear'], [23.4, 6, 0, 0, 'in_quad'], [26, .6, 0, 0, 'out_sine'], [50, 0, 0, 0, 'inout_sine']])
    p.spot = (0, .85, -.1)
    p.low = True
    p.cam(15, (3.3, .8, -1.3), (3.6, .75, -.9), (0, .9, -.6), (0, 1.3, -.6)).cam(10, (1.7, .55, 1.9), (1.8, .5, 2.0), (0, 1.1, -.4), (0, .8, -.4), fov=(-.08, -.14), roll=(5, 7)).cam(25, (-3.0, 1.0, -.6), (-3.6, 1.3, -1.2), (0, .8, -.5))
    p.mark(7, 'ha', 0, .3, -.1, 0, .5).mark(8, 'ashi', 0, .05, -1.4, 0, .5).mark(17, 'ha', 0, .95, 0, 88, 1).mark(23, 'ji', 0, .05, 0, 0, 1)
    return p


def oomawashi():
    """石突き返し: 柄の尻で腹を突き、体ごと一回転した大振りで、胴をまるごと吹き飛ばす"""
    p = Pair('oomawashi', 48, 15, 22)
    p.me(0, 0, 0, -3).me(5, 0, 0, -1.6, ease='out_quad').me(6.4, 0, 0, -1.4).me(12, .1, 0, -1.75).me(15, .05, 0, -1.5, ease='in_quad').me(48, 0, 0, -1.4)
    p.foe(6, 0, 0, 0).foe(15, 0, 0, .1).foe(21, -.15, 0, .2, 180, 'linear').foe(27, -2.2, 0, 3.2, 180, 'out_quad').foe(31, -2.7, 0, 3.9, 180, 'out_quad').foe(48, -2.7, 0, 3.9)
    p.A(0, G).A(2.6, RUN, 'out_quad')
    p.A(4.8, G, 'inout_sine', hips=(-8, 30, 0), hips_pos=(0, -4.2, -.4), torso=(-6, 10, 0), chest=(-6, 20, 0), look=(0, 0, 0), aim_r=(-.3, -.1, -.9), forearm_r=(100, 0, 0), blade_r=(.3, .3, 1), aim_l=(-.7, -.1, -.4), forearm_l=(80, 0, 0), foot_l=(-3, 0, -6, 0, 6), foot_r=(3.8, 0, 5.4, -30, 40))
    p.A(6.4, G, 'in_quad', hips=(-12, -16, 0), hips_pos=(0, -4.8, -3.6), torso=(-8, -8, 0), chest=(-8, -14, 0), look=(0, 0, 0), aim_r=(-.05, -.28, -1), forearm_r=(26, 0, 0), blade_r=(.12, .16, 1), aim_l=(-.1, -.3, -1), forearm_l=(8, 0, 0), foot_l=(-3, 0, -9, 0, 6), foot_r=(3.8, 0, 5.0, -44, 34))
    p.A(7.6, G, 'out_sine', hips=(-12, -18, 0), hips_pos=(0, -4.8, -3.8), torso=(-8, -8, 0), chest=(-8, -16, 0), look=(0, 0, 0), aim_r=(-.05, -.26, -1), forearm_r=(24, 0, 0), blade_r=(.12, .16, 1), aim_l=(-.1, -.28, -1), forearm_l=(8, 0, 0), foot_l=(-3, 0, -9, 0, 6), foot_r=(3.8, 0, 5.0, -44, 34))
    p.A(11.4, G, 'inout_sine', root=(0, 190, 0), hips=(-6, -10, 0), hips_pos=(0, -4.4, 0), torso=(-2, -8, 0), chest=(0, -20, 0), lookw=0, head=(0, 50, 0), aim_r=(-.9, -.1, .5), forearm_r=(14, 0, 0), blade_r=(-1, .1, .3), aim_l=(-.4, -.2, .9), forearm_l=(30, 0, 0), footw_r=0, footw_l=0, leg_r=(24, 0, 8), shin_r=(-50, 0, 0), leg_l=(6, 0, -8), shin_l=(-40, 0, 0))
    FU = dict(G, root=(0, 360, 0), hips=(-12, -6, 0), hips_pos=(0, -4.6, -2.4), torso=(-8, -2, 0), chest=(-8, -2, 0), look=(0, 0, 0), aim_r=(.4, -.12, -1), forearm_r=(6, 0, 0), blade_r=(.35, 0, -1), aim_l=(.7, -.2, -.9), forearm_l=(12, 0, 0), foot_l=(-3.6, 0, -6.4, 0, 6), foot_r=(4.6, 0, 5.8, -34, 40))
    p.A(15, FU, 'in_quad').A(21, FU, 'linear', hips=(-12, 6, 0), chest=(-8, 12, 0), aim_r=(.1, -.1, -1), blade_r=(-.02, .02, -1), aim_l=(.5, -.2, -1), look=(0, 2, 0))
    OE = dict(FU, hips=(-8, 46, 0), torso=(-4, 18, 0), chest=(4, 38, 6), hips_pos=(0, -4.4, -1.6), look=(4, 14, 0), aim_r=(-.9, .55, .2), forearm_r=(24, 0, 0), blade_r=(-.7, .5, .9), aim_l=(-.7, .3, .6), forearm_l=(60, 0, 0), foot_r=(4.2, 0, 3.4, -50, 20))
    p.A(22.6, OE, 'out_expo').A(30, OE, 'inout_sine', hips=(-7, 50, 0), chest=(6, 41, 6), hips_pos=(0, -4.8, -1.5))
    p.A(38, G, 'inout_sine', root=(0, 360, 0), hips=(-5, -24, 0), hips_pos=(0, -3.6, .6), look=(-2, 6, 0), aim_r=(.75, .1, -.6), forearm_r=(96, 0, 0), blade_r=(.4, .5, 1), aim_l=(.1, -.2, -1), forearm_l=(62, 0, 0), foot_l=(-3.2, 0, -5.4, 0, 6), foot_r=(4, 0, 5.4, 0, 40)).A(48, G, root=(0, 360, 0))
    p.a.wrap('root', 40, (0, -360, 0))
    p.a.lag(blade_r=.35)
    p.V(0, Y).V(5.6, Y).V(7.0, ORE, 'out_expo').V(14, ORE, 'inout_sine', hips=(-22, 0, 0), chest=(-20, 4, 0), hips_pos=(0, -2.6, 3.2), foot_r=(3.2, 0, 4.4, -20, 20), foot_l=(-3, 0, -1.6, -10, 10), aim_r=(-.1, -.8, -.8), aim_l=(.1, -.8, -.8), forearm_r=(70, 0, 0), forearm_l=(70, 0, 0))
    M = dict(Y, hips=(-6, 0, 0), hips_pos=(-1.6, -1.6, 2), torso=(-6, 0, 16), chest=(-6, 0, 30), look=(-6, 10, 30), aim_r=(-.7, -.1, -.9), aim_l=(.9, .4, -.5), forearm_r=(18, 0, 0), forearm_l=(24, 0, 0), foot_r=(3.2, 0, 2.4, -30, 16), foot_l=(-3, 1, 0, -40, 10))
    p.V(16.2, M, 'out_expo').V(21.2, M, 'linear', hips_pos=(2.4, .2, 2), root=(0, 0, 14), foot_r=(2.2, .6, 2.4, -50, 16), foot_l=(-3.4, 3, 0, -50, 10))
    FL = dict(M, footw_r=0, footw_l=0, hips_pos=(0, 0, 0))
    p.V(23.4, FL, 'out_quad', root=(20, 0, 80), root_pos=(-6, 16, 0), torso=(4, 0, 6), chest=(4, 0, 10), look=(20, 0, 60), leg_r=(30, 0, 10), shin_r=(-50, 0, 0), leg_l=(-6, 0, -16), shin_l=(-40, 0, 0), aim_r=(.5, -.9, -.6), aim_l=(.6, 1, -.3))
    p.V(26, FL, 'linear', root=(60, 0, 200), root_pos=(-10, 14, 6), torso=(-6, 0, 0), chest=(-8, 0, 0), lookw=0, head=(-10, 0, 0), leg_r=(40, 0, 10), shin_r=(-60, 0, 0), leg_l=(10, 0, -16), shin_l=(-40, 0, 0), aimw_r=0, aimw_l=0, arm_r=(60, 0, 50), arm_l=(40, 0, -60))
    E_ = dict(AO, root=(90, 0, 320), root_pos=(-4, 2.1, 4), lookw=0, head=(-6, 20, 0), aimw_r=0, aimw_l=0, arm_r=(-10, 0, 80), arm_l=(-10, 0, -100))
    p.V(28.4, E_, 'in_quad', root=(90, 0, 290)).V(30, E_, 'out_quad', root=(90, 0, 312), root_pos=(-4, 5, 4)).V(32, E_, 'in_quad').V(48, E_)
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.4)
    p.a.view('r', [(0, *FP_K), (4.8, (4.8, -5.2, -8.6), (10.4, -11, -2), 40, 'inout_sine'), (6.4, (3, -5.2, -13.4), (9, -10.6, -5), 40, 'in_quad'), (7.6, (3, -5.2, -13.2), (9, -10.6, -5), 40), (11.4, (10, -5.8, -9), (14, -11, -3), -80, 'inout_sine'), (15, (5.4, -4.4, -13), (10.6, -9.8, -6), -88, 'in_quad'), (21, (3.6, -4.2, -13.6), (9.4, -9.4, -6), -88, 'linear'), (22.6, (-8.8, -5.0, -11), (-.6, -11.4, -5.6), 80, 'out_expo'), (30, (-9.0, -5.4, -10.8), (-.8, -11.8, -5.6), 82, 'out_sine'), (48, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [6.4, 1.4, 0, 0, 'in_quad'], [11.4, 0, -3, -4, 'inout_sine'], [15, .6, 1, 2, 'in_quad'], [21, .8, 1.6, 3, 'linear'], [22.6, -1.4, 3, 5, 'out_expo'], [30, 0, 0, 1, 'inout_sine'], [48, 0, 0, 0]])
    p.spot = (.15, 1.1, .1)
    p.cam(13, (-2.9, 1.1, -2.6), (-3.2, 1.0, -2.0), (0, 1.05, -.7)).cam(9, (1.9, .7, 1.4), (2.1, .65, 1.6), (0, 1.1, -.3), fov=(-.1, -.16), roll=(-5, -8)).cam(26, (4.1, 1.2, -2.3), (4.7, 1.3, -1.9), (0, .95, .6), (0, .75, 1.5), fov=(0, .03))
    p.mark(6, 'te', 0, 1.0, -.2, 0, .5).mark(12, 'ashi', 0, .05, -1.7, 0, .4).mark(15, 'ha', .2, 1.1, .1, -4, 1).mark(28, 'ji', -2.3, .05, 3.4, 0, .6)
    return p


# ================================================================ 素手

def souda():
    """双打: 肘で折り、顎を跳ね上げ、沈んで溜めた両の掌で胸を打ち抜く"""
    p = Pair('souda', 46, 15, 22, armed=False)
    p.me(0, 0, 0, -3).me(4.6, .05, 0, -1.05, ease='out_quad').me(8.4, 0, 0, -.95).me(12.5, 0, 0, -1.5).me(15, 0, 0, -1.2, ease='in_quad').me(21, 0, 0, -1.12, ease='linear').me(24, 0, 0, -.9, ease='out_quad').me(46, 0, 0, -.9)
    p.foe(5.4, 0, 0, 0).foe(15, 0, 0, .05).foe(21, 0, 0, .25, ease='linear').foe(26.5, 0, 0, 3.4, ease='out_quad').foe(32, 0, 0, 4.4, ease='out_quad').foe(46, 0, 0, 4.4)
    p.A(0, G).A(2.4, RUN, 'out_quad')
    p.A(4.4, G, 'inout_sine', hips=(-12, -34, 0), hips_pos=(0, -4.6, -1), torso=(-8, -10, 0), chest=(-8, -20, 0), look=(4, 0, 0), aim_r=(.8, -.4, .4), forearm_r=(130, 0, 0), aim_l=(-.2, 0, -1), forearm_l=(40, 0, 0), foot_l=(-2.6, 0, -6.6, 0, 6), foot_r=(3.4, 0, 5, -30, 40))
    p.A(5.8, G, 'in_quad', hips=(-12, 30, 0), hips_pos=(0, -4.8, -3.4), torso=(-8, 12, 0), chest=(-8, 32, 0), look=(4, 0, 0), aim_r=(.25, -.1, -1), forearm_r=(140, 0, 0), elbow_r=(70,), aim_l=(-.7, -.5, .3), forearm_l=(90, 0, 0), foot_l=(-2.6, 0, -7.6, 0, 6), foot_r=(3.4, 0, 4, -46, 26))
    p.A(7.2, G, 'inout_sine', hips=(-14, 34, 0), hips_pos=(0, -5.6, -2.8), torso=(-10, 12, 0), chest=(-10, 26, 0), look=(10, 0, 0), aim_r=(.4, -.5, -.9), forearm_r=(110, 0, 0), elbow_r=(20,), aim_l=(-.6, -1, .2), forearm_l=(50, 0, 0), foot_l=(-2.6, 0, -7.6, 0, 6), foot_r=(3.4, 0, 4, -30, 26))
    p.A(8.6, G, 'in_quad', hips=(4, -10, 0), hips_pos=(0, -1.6, -3.4), torso=(4, -6, 0), chest=(8, -14, 0), look=(14, 0, 0), aim_r=(.7, -.7, .2), forearm_r=(80, 0, 0), aim_l=(.12, .85, -.9), forearm_l=(20, 0, 0), foot_l=(-2.6, 0, -7.6, 0, 6), foot_r=(3.4, 0, 3.4, -40, 20))
    TM = dict(G, hips=(-14, -46, 0), hips_pos=(0, -5.8, 1), torso=(-10, -16, 0), chest=(-10, -26, 0), look=(4, 0, 0), aim_r=(.7, -.7, .3), forearm_r=(96, 0, 0), aim_l=(.5, -.8, -.6), forearm_l=(70, 0, 0), foot_l=(-2.8, 0, -7, 0, 6), foot_r=(3.8, 0, 6, -10, 50))
    p.A(11.8, TM, 'inout_sine').A(13.3, TM, 'out_sine', hips_pos=(0, -6.3, 1.5), chest=(-11, -29, 0))
    DA = dict(G, hips=(-16, 0, 0), hips_pos=(0, -4.8, -3.8), torso=(-12, 0, 0), chest=(-10, 0, 0), look=(6, 0, 0), aim_r=(-.22, .02, -1), forearm_r=(4, 0, 0), aim_l=(.22, -.14, -1), forearm_l=(4, 0, 0), foot_l=(-2.8, 0, -9.4, 0, 6), foot_r=(3.4, 0, 4.6, -52, 30))
    p.A(15, DA, 'in_cubic').A(21, DA, 'linear', hips_pos=(0, -5.0, -4.4), chest=(-12, 0, 0), look=(8, 0, 0))
    p.A(22.4, DA, 'out_expo', hips=(-22, 0, 0), hips_pos=(0, -5.0, -6), torso=(-14, 0, 0), chest=(-12, 0, 0), aim_r=(-.12, .08, -1), aim_l=(.12, -.06, -1), forearm_r=(0, 0, 0), forearm_l=(0, 0, 0)).A(30, DA, 'out_sine', hips_pos=(0, -5.2, -4.8))
    p.A(36, G, 'inout_sine', hips=(-6, -20, 0), hips_pos=(0, -3.8, 0), aim_r=(.5, -.7, -.4), forearm_r=(96, 0, 0), aim_l=(-.05, -.1, -1), forearm_l=(24, 0, 0), look=(-2, 0, 0)).A(46, G)
    p.a.lag(forearm_r=.3, forearm_l=.3)
    p.V(0, Y).V(5.2, Y).V(6.4, ORE, 'out_expo').V(8, ORE, 'inout_sine', chest=(-22, 4, 0))
    p.V(9.4, AKI, 'out_expo', hips_pos=(0, .6, 2.0), chest=(26, 0, 0), look=(56, 0, 0), foot_r=(3.2, .6, 3.6, -44, 26), foot_l=(-3, .6, -1.6, -44, 10), aim_r=(.7, -.5, .2), aim_l=(-.7, -.5, .2)).V(14.2, AKI, 'inout_sine', hips_pos=(0, -1.4, 2.4), chest=(12, 0, 0), look=(26, 0, 0), aim_r=(.8, -.6, -.1), aim_l=(-.8, -.6, -.1), foot_l=(-3, 0, -1.6, 0, 10), foot_r=(3.2, 0, 4.6, 0, 26))
    U_ = dict(ORE, hips=(-14, 0, 0), hips_pos=(0, -1.0, 3.2), torso=(-12, 0, 0), chest=(-30, 0, 0), look=(-6, 0, 0), aim_r=(.5, .1, -1), aim_l=(-.5, .1, -1), forearm_r=(14, 0, 0), forearm_l=(16, 0, 0), foot_r=(3.2, 0, 1.6, -44, 16), foot_l=(-3, 0, -2.4, -44, 10))
    p.V(16.4, U_, 'out_expo').V(21, U_, 'linear', root_pos=(0, 1.6, 0), footw_l=.4, footw_r=.4, leg_r=(30, 0, 6), leg_l=(40, 0, -6), chest=(-36, 0, 0), look=(-14, 0, 0))
    TO = dict(U_, footw_r=0, footw_l=0, hips=(-20, 0, 0), hips_pos=(0, 0, 0), torso=(-16, 0, 0), chest=(-26, 0, 0))
    p.V(23, TO, 'out_quad', root=(26, 0, 0), root_pos=(0, 8, 0), look=(10, 0, 0), leg_r=(66, 0, 8), shin_r=(-12, 0, 0), leg_l=(74, 0, -8), shin_l=(-16, 0, 0), aim_r=(.4, .3, -1), aim_l=(-.4, .3, -1))
    p.V(26.4, AO, 'in_quad', root=(84, 0, 0), root_pos=(0, 2.4, 0), chest=(-10, 0, 0), leg_r=(40, 0, 8), leg_l=(56, 0, -4), aim_r=(.7, .6, -.7), aim_l=(-.7, .6, -.7))
    p.V(28.4, AO, 'out_quad', root=(100, 0, 6), root_pos=(0, 5, 0), leg_r=(54, 0, 8), leg_l=(66, 0, -4), aim_r=(.9, .4, -.5), aim_l=(-.9, .4, -.5)).V(31, AO, 'in_quad', root=(90, 0, 8), root_pos=(0, 2.1, 0)).V(34, AO, 'out_sine', root=(90, 0, 10), root_pos=(0, 2.1, 0)).V(46, AO, root=(90, 0, 10), root_pos=(0, 2.1, 0))
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.4)
    p.a.view('r', [(0, *FP_R), (4.4, (8.2, -5.6, -7.4), (12, -11, -1), 60, 'out_cubic'), (5.8, (1.6, -4.4, -12), (7.4, -6.4, -13), 90, 'in_quad'), (8.6, (8.4, -8, -7), (11.6, -14, -1), 40, 'inout_sine'), (13.3, (6.4, -7.4, -7), (10.4, -13, -.6), 40, 'inout_sine'), (15, (2.4, -2.8, -16.6), (6.8, -8.8, -8.8), 80, 'in_cubic'), (21, (2.3, -2.7, -16.9), (6.8, -8.8, -9), 80, 'linear'), (22.4, (2.0, -2.6, -18), (6.6, -8.8, -10), 80, 'out_expo'), (30, (2.4, -3, -16.6), (6.8, -9, -8.8), 80, 'inout_sine'), (46, *FP_R, 'inout_sine')])
    p.a.view('l', [(0, *FP_L), (5.8, (-7, -7.4, -9), (-11, -13, -3), 40), (7.2, (-4.4, -10, -10), (-8, -14, -4), 40, 'inout_sine'), (8.6, (-1.4, 1.6, -13.6), (-5.6, -5, -8), 20, 'in_quad'), (13.3, (-1.6, -7.8, -8.4), (-7, -13, -2), 60, 'inout_sine'), (15, (-2.4, -3.6, -16.8), (-6.8, -9.4, -9), 80, 'in_cubic'), (21, (-2.3, -3.5, -17.1), (-6.8, -9.4, -9.2), 80, 'linear'), (22.4, (-2.0, -3.4, -18.2), (-6.6, -9.4, -10), 80, 'out_expo'), (30, (-2.4, -3.8, -16.8), (-6.8, -9.6, -9), 80, 'inout_sine'), (46, *FP_L, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [5.8, 1.4, 1.4, 1, 'in_quad'], [8.6, -2.6, 0, -1, 'in_quad'], [13.3, 1.2, -1.4, -2, 'inout_sine'], [15, 1.6, 0, 0, 'in_cubic'], [21, 2, 0, 0, 'linear'], [22.4, -1.6, 0, 0, 'out_expo'], [30, 0, 0, 0, 'inout_sine'], [46, 0, 0, 0]])
    p.spot = (0, 1.2, 0)
    p.cam(13, (2.5, 1.2, -2.2), (2.7, 1.0, -1.8), (0, 1.1, -.5)).cam(9, (-1.5, .8, 1.6), (-1.6, .75, 1.75), (0, 1.15, -.3), fov=(-.12, -.18), roll=(5, 7)).cam(24, (-3.6, 1.1, -1.8), (-4.3, 1.2, -1.2), (0, 1.0, .5), (0, .75, 1.9), fov=(0, .03))
    p.mark(5.6, 'te', 0, 1.0, -.1, 0, .45).mark(8.4, 'te', 0, 1.55, 0, 0, .5).mark(13, 'ashi', 0, .05, -1.5, 0, .5).mark(15, 'te', 0, 1.2, 0, 0, 1).mark(26, 'ji', 0, .05, 3.6, 0, .6)
    return p


def seoi():
    """背負い落とし: 腕を取って懐へ入り、肩越しに大きく投げて地へ叩きつける"""
    p = Pair('seoi', 48, 19, 21, armed=False, kage=13, slow=5)
    p.me(0, 0, 0, -3).me(4.6, 0, 0, -1.15, ease='out_quad').me(6, 0, 0, -1.1, 10).me(9.4, .1, 0, -.72, 178, ease='inout_sine').me(48, 0, 0, -.85, 180)
    p.foe(6, 0, 0, 0).foe(9.4, 0, 0, -.05).foe(48, 0, 0, -.1)
    p.A(0, G).A(2.4, RUN, 'out_quad')
    p.A(5.2, G, 'inout_sine', hips=(-8, 6, 0), hips_pos=(0, -3.2, -1.8), chest=(-6, 4, 0), look=(4, 0, 0), aim_r=(-.35, .1, -1), forearm_r=(20, 0, 0), aim_l=(-.1, .0, -1), forearm_l=(26, 0, 0), foot_l=(-2.6, 0, -6, 0, 6), foot_r=(3.2, 0, 4, -20, 30))
    p.A(9.2, G, 'inout_sine', hips=(-14, 0, 0), hips_pos=(0, -5.4, 1.2), torso=(-8, 0, 0), chest=(-8, 6, 0), look=(2, -14, 0), aim_r=(.5, .9, -.2), forearm_r=(80, 0, 0), aim_l=(.3, .75, -.6), forearm_l=(50, 0, 0), foot_l=(-3.6, 0, -1.6, 0, 14), foot_r=(3.6, 0, -1.6, 0, 14))
    p.A(12.4, G, 'inout_sine', hips=(-34, 0, 0), hips_pos=(0, -2.6, 2.6), torso=(-18, 0, 0), chest=(-18, 8, 0), look=(-26, 0, 0), aim_r=(.25, .6, -1), forearm_r=(60, 0, 0), aim_l=(.25, .35, -1), forearm_l=(40, 0, 0), foot_l=(-3.6, 0, -1.6, 0, 14), foot_r=(3.6, 0, -1.6, 0, 14))
    p.A(17.4, G, 'linear', hips=(-42, 0, 0), hips_pos=(0, -2.4, 3.0), torso=(-20, 4, 0), chest=(-22, 14, 0), look=(-34, 6, 0), aim_r=(.12, .1, -1), forearm_r=(40, 0, 0), aim_l=(.25, -.1, -1), forearm_l=(30, 0, 0), foot_l=(-3.6, 0, -1.6, 0, 14), foot_r=(3.6, 0, -1.6, 0, 14))
    N = dict(G, hips=(-40, 12, 0), hips_pos=(0, -5.2, 2.2), torso=(-22, 6, 0), chest=(-26, 20, 0), look=(-44, 0, 0), aim_r=(-.2, -1, -.7), forearm_r=(10, 0, 0), aim_l=(-.1, -1, -.6), forearm_l=(16, 0, 0), foot_l=(-3.8, 0, -3.2, 0, 14), foot_r=(3.6, 0, 1.4, -30, 20))
    p.A(19, N, 'in_quad').A(20.4, N, 'out_quad', hips_pos=(0, -4.6, 2.2)).A(24, N, 'inout_sine', hips=(-30, 8, 0), hips_pos=(0, -4.8, 1.4), chest=(-18, 10, 0), look=(-36, 0, 0))
    p.A(30, G, 'inout_sine', hips=(-10, -10, 0), hips_pos=(0, -3.8, .8), chest=(-10, -8, 0), look=(-24, 0, 0), aim_r=(.6, -.8, -.2), forearm_r=(50, 0, 0), aim_l=(-.4, -.7, -.6), forearm_l=(40, 0, 0), foot_l=(-3.2, 0, -3.6, 0, 10), foot_r=(3.4, 0, 3.4, 0, 30)).A(48, G)
    p.a.lag(forearm_r=.3, forearm_l=.3)
    p.V(0, Y).V(4.8, Y).V(6.6, Y, 'out_cubic', hips=(-14, 0, 0), hips_pos=(0, -1.4, -1.4), chest=(-14, 0, 0), look=(0, 0, 0), aim_r=(.0, .1, -1), forearm_r=(6, 0, 0), aim_l=(-.6, -.6, -.6), forearm_l=(40, 0, 0), foot_r=(3.2, 0, 4.4, -46, 20), foot_l=(-3, 0, -2.4, 0, 10))
    p.V(9.4, Y, 'inout_sine', root_pos=(0, 1.5, -1), hips=(-24, 0, 0), hips_pos=(0, 0, 0), torso=(-14, 0, 0), chest=(-16, 0, 0), look=(-4, 0, 0), aim_r=(-.1, .2, -1), forearm_r=(2, 0, 0), aim_l=(-.8, -.2, -.7), forearm_l=(40, 0, 0), foot_r=(3.2, .5, 4.4, -60, 10), foot_l=(-3, .5, 3.0, -60, 10))
    TB = dict(Y, footw_r=0, footw_l=0, lookw=0, head=(-20, 0, 0), aimw_r=0, aimw_l=0, hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(-14, 0, 0), chest=(-16, 0, 0), arm_r=(150, 0, 10), forearm_r=(8, 0, 0), arm_l=(70, 0, -70), forearm_l=(40, 0, 0), leg_r=(-6, 0, 8), shin_r=(-24, 0, 0), leg_l=(18, 0, -10), shin_l=(-46, 0, 0))
    p.V(12.4, TB, 'inout_sine', root=(-92, 0, 0), root_pos=(0, 25, 4)).V(17.4, TB, 'linear', root=(-168, 0, -6), root_pos=(-1, 41, -24), torso=(-4, 0, 0), chest=(4, 0, 0), leg_r=(-22, 0, 14), shin_r=(-40, 0, 0), leg_l=(26, 0, -14), shin_l=(-20, 0, 0), arm_l=(120, 0, -60))
    p.V(19, TB, 'in_quad', root=(-268, 0, -8), root_pos=(0, 2.2, -45), torso=(4, 0, 0), chest=(4, 0, 0), head=(-16, 10, 0), leg_r=(6, 0, 12), shin_r=(-20, 0, 0), leg_l=(22, 0, -10), shin_l=(-30, 0, 0), arm_r=(150, 0, 20), arm_l=(60, 0, -90))
    p.V(20.4, TB, 'out_quad', root=(-270, 0, -8), root_pos=(0, 5.4, -45), torso=(-14, 0, 0), chest=(-18, 0, 0), leg_r=(44, 0, 12), shin_r=(-30, 0, 0), leg_l=(58, 0, -10), shin_l=(-40, 0, 0), arm_r=(140, 0, 20), arm_l=(90, 0, -90))
    p.V(22.6, TB, 'in_quad', root=(-270, 0, -8), root_pos=(0, 2.1, -45), torso=(-2, 0, 0), chest=(-2, 0, 0), head=(0, 30, 0), leg_r=(6, 0, 12), shin_r=(-14, 0, 0), leg_l=(30, 0, -10), shin_l=(-46, 0, 0), arm_r=(120, 0, 40), arm_l=(20, 0, -80)).V(48, TB, root=(-270, 0, -8), root_pos=(0, 2.1, -45), torso=(-2, 0, 0), chest=(-2, 0, 0), head=(0, 36, 0), leg_r=(6, 0, 12), shin_r=(-14, 0, 0), leg_l=(30, 0, -10), shin_l=(-46, 0, 0), arm_r=(110, 0, 50), arm_l=(10, 0, -80))
    p.a.view('r', [(0, *FP_R), (5.2, (2.4, -3.0, -15), (7.4, -9, -7), 60, 'in_quad'), (9.2, (4.4, 1.6, -11.4), (10, -5, -5), 60, 'inout_sine'), (12.4, (3.2, 4.4, -12), (9.6, -1.6, -5), 60, 'inout_sine'), (17.4, (2.4, 1.6, -14), (8.6, -4.8, -7), 60, 'linear'), (19, (2.0, -8.4, -12), (7.6, -13.4, -5), 60, 'in_quad'), (24, (2.2, -8.0, -12), (7.8, -13.2, -5), 60, 'inout_sine'), (48, *FP_R, 'inout_sine')])
    p.a.view('l', [(0, *FP_L), (5.2, (-1.6, -4.6, -14.6), (-7, -10, -7), 60, 'in_quad'), (9.2, (-.6, -1.4, -12), (-7, -7, -5), 60, 'inout_sine'), (12.4, (-1.0, 1.8, -12.6), (-7.6, -4, -5), 60, 'inout_sine'), (17.4, (-1.2, -.6, -14), (-7.6, -6.4, -7), 60, 'linear'), (19, (-2, -9, -12), (-7.6, -13.6, -5), 60, 'in_quad'), (24, (-2.2, -8.8, -12), (-7.8, -13.4, -5), 60, 'inout_sine'), (48, *FP_L, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [9.2, -1, 0, 3, 'inout_sine'], [12.4, 2, 0, 1, 'inout_sine'], [17.4, 3.4, 0, -2, 'linear'], [19, 6, 0, 0, 'in_quad'], [22, 1.6, 0, 0, 'out_sine'], [48, 0, 0, 0, 'inout_sine']])
    p.spot = (0, .3, -1.9)
    p.low = True
    p.cam(12, (3.0, 1.0, -.6), (3.3, .8, -.9), (0, 1.1, -.5), (0, 1.4, -.6)).cam(9, (2.9, .45, -2.1), (2.9, .4, -2.4), (0, 1.7, -1.0), (0, 1.0, -1.4), fov=(-.02, -.06), roll=(4, 7)).cam(27, (-2.4, .8, -3.0), (-2.8, 1.0, -3.4), (0, .7, -1.3))
    p.mark(5.4, 'ashi', 0, .05, -1.1, 0, .4).mark(19, 'ji', 0, .05, -2.1, 0, 1)
    p.kagef = 19
    p.eye(5.6, 0, 1.2, 0).eye(7.6, 1.8, 1.3, -.7, 'in_quad').eye(9.6, .4, 1.2, -2.4, 'out_quad').eye(13, 0, 1.0, -2.6).eye(16, 0, .9, -2.4).eye(19, 0, .35, -1.9)
    return p


# ================================================================ 背後から

def kage():
    """影貫き: 口元を引き寄せ、背から貫く。抜いて、蹴り倒す"""
    p = Pair('kage', 40, 10, 19)
    p.me(0, 0, 0, -3).me(4, 0, 0, -1.2, ease='out_quad').me(7.5, 0, 0, -1.25).me(10, 0, 0, -1.06, ease='in_quad').me(16, 0, 0, -1.0, ease='linear').me(19, 0, 0, -1.2).me(40, 0, 0, -1.3)
    p.foe(0, 0, 0, 0, 0).foe(10, 0, 0, 0, 0).foe(20, 0, 0, .05, 0).foe(26, 0, 0, 1.3, 0, 'out_quad').foe(40, 0, 0, 1.5, 0)
    p.A(0, G).A(2.2, dict(RUN, hips_pos=(0, -5.4, -2.4)), 'out_quad')
    p.A(4.6, G, 'inout_sine', hips=(-4, -40, 0), hips_pos=(0, -3.6, .4), torso=(-2, -12, 0), chest=(0, -20, 0), look=(4, 0, 0), aim_r=(.6, -.4, .8), forearm_r=(70, 0, 0), blade_r=(-.05, .05, -1), aim_l=(-.05, .45, -1), forearm_l=(10, 0, 0), foot_l=(-2.6, 0, -5.4, 0, 6), foot_r=(3.4, 0, 5.4, -20, 40))
    p.A(7.8, G, 'out_sine', hips=(-2, -48, 0), hips_pos=(0, -3.8, 1.2), torso=(0, -14, 0), chest=(2, -24, 0), look=(4, 0, 0), aim_r=(.6, -.45, .9), forearm_r=(80, 0, 0), blade_r=(-.05, .08, -1), aim_l=(.0, .4, -1), forearm_l=(40, 0, 0), foot_l=(-2.6, 0, -5.4, 0, 6), foot_r=(3.4, 0, 6, -10, 44))
    S_ = dict(G, hips=(-8, 10, 0), hips_pos=(0, -3.0, -3.0), torso=(-4, 6, 0), chest=(-4, 14, 0), look=(8, -6, 0), aim_r=(-.05, -.42, -1), forearm_r=(26, 0, 0), blade_r=(0, .08, -1), aim_l=(.25, .42, -1), forearm_l=(66, 0, 0), foot_l=(-2.6, 0, -7, 0, 6), foot_r=(3.2, 0, 4, -46, 24))
    p.A(10, S_, 'in_cubic').A(16, S_, 'linear', hips_pos=(0, -2.4, -3.4), chest=(-6, 18, 0), look=(10, -10, 0))
    p.A(18.2, G, 'inout_sine', hips=(4, -30, 0), hips_pos=(0, -2.0, .6), torso=(4, -10, 0), chest=(4, -16, 0), look=(0, 0, 0), aim_r=(.7, -.3, .5), forearm_r=(80, 0, 0), blade_r=(.05, .15, -1), aim_l=(-.4, .1, -1), forearm_l=(40, 0, 0), foot_l=(-2.4, 0, .6, 0, 16), footw_r=0, leg_r=(92, 0, 4), shin_r=(-96, 0, 0))
    p.A(19.8, G, 'out_expo', hips=(16, -20, 0), hips_pos=(0, -1.4, -1.0), torso=(8, -8, 0), chest=(4, -12, 0), look=(-2, 0, 0), aim_r=(.9, -.1, .3), forearm_r=(50, 0, 0), blade_r=(.7, .4, -.3), aim_l=(-.9, .1, -.3), forearm_l=(40, 0, 0), foot_l=(-2.4, 0, .6, 0, 20), footw_r=0, leg_r=(74, 0, 4), shin_r=(-4, 0, 0))
    p.A(24, G, 'inout_sine', hips=(-10, -34, 0), hips_pos=(0, -4.4, -.4), look=(-6, 0, 0), chest=(-10, -14, 0), aim_r=(.8, -.7, .1), forearm_r=(12, 0, 0), blade_r=(.6, -.6, -.4), aim_l=(-.3, -.4, -1), forearm_l=(50, 0, 0), foot_l=(-2.6, 0, -3.6, 0, 8), foot_r=(3.4, 0, 5.6, 0, 40)).A(31, G, 'inout_sine', hips=(-8, -34, 0), hips_pos=(0, -4.0, -.4), look=(-6, 0, 0), aim_r=(.8, -.75, .05), forearm_r=(12, 0, 0), blade_r=(.6, -.55, -.45), aim_l=(-.3, -.4, -1), forearm_l=(54, 0, 0), foot_l=(-2.6, 0, -3.6, 0, 8), foot_r=(3.4, 0, 5.6, 0, 40)).A(40, G)
    p.a.lag(blade_r=.2, aim_l=.3)
    p.V(0, Y).V(4.4, Y).V(6.2, AKI, 'out_cubic', hips=(6, 0, 0), chest=(14, 0, 0), look=(20, 0, 0), aim_r=(.2, .3, -.8), forearm_r=(100, 0, 0), aim_l=(-.2, .3, -.8), forearm_l=(100, 0, 0), foot_l=(-3, 0, -1.6, 0, 10)).V(9.4, AKI, 'inout_sine', hips=(6, 0, 0), chest=(17, 0, 0), look=(24, 0, 0), aim_r=(.25, .3, -.8), forearm_r=(96, 0, 0), aim_l=(-.25, .3, -.8), forearm_l=(96, 0, 0), foot_l=(-3, 0, -1.6, 0, 10))
    T = dict(AKI, hips=(16, 0, 0), hips_pos=(0, .2, -1.6), torso=(10, 0, 0), chest=(22, 0, 0), look=(40, 0, 0), aim_r=(.9, .0, .2), aim_l=(-.9, .0, .2), forearm_r=(24, 0, 0), forearm_l=(28, 0, 0), foot_r=(3.2, 0, 3.4, -46, 20), foot_l=(-3, 0, -.6, -44, 10))
    p.V(11.2, T, 'out_expo').V(16.4, T, 'linear', chest=(26, 0, 0), look=(46, 0, 0), aim_r=(.9, -.3, .3), aim_l=(-.9, -.3, .3))
    p.V(19, Y, 'inout_sine', hips=(-10, 0, 0), chest=(-10, 0, 0), look=(-20, 0, 0), hips_pos=(0, -2.4, 0), aim_r=(.3, -.8, -.6), aim_l=(-.3, -.8, -.6), forearm_r=(50, 0, 0), forearm_l=(50, 0, 0))
    p.V(20.8, Y, 'out_expo', hips=(4, 0, 0), chest=(20, 0, 0), torso=(10, 0, 0), look=(20, 0, 0), hips_pos=(0, -1.6, -2.4), aim_r=(.8, -.1, .5), aim_l=(-.8, -.1, .5), foot_r=(3.2, .5, 6, -56, 10), foot_l=(-3, .3, -5, 0, 8))
    p.V(23.4, HIZA, 'in_quad', hips=(-14, 0, 0), chest=(-10, 0, 0), look=(-20, 0, 0), aim_r=(.5, -.6, -.8), aim_l=(-.5, -.6, -.8)).V(26, UTSU, 'in_quad').V(27.2, UTSU, 'out_quad', root_pos=(0, 3.4, 9), chest=(10, 6, 0)).V(28.8, UTSU, 'in_quad').V(40, UTSU)
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.4)
    p.a.view('r', [(0, *FP_K), (4.6, *fpw((6.0, -6.4, -7.6), (7.8, -13.2, -6.6), (-.12, .1, -1)), 'inout_sine'), (7.8, *fpw((6.4, -6.6, -6.6), (8.2, -13.4, -5.6), (-.12, .1, -1)), 'out_sine'), (10, *fpw((2.0, -6.0, -13.6), (4.4, -13.2, -12), (-.04, .12, -1)), 'in_cubic'), (16, *fpw((1.8, -5.8, -14.2), (4.2, -13, -12.6), (-.04, .12, -1)), 'linear'), (18.2, (6.8, -6, -8), (11, -11.6, -1.6), 70, 'inout_sine'), (24, (8.8, -7.8, -9.4), (12.8, -13, -4), -30, 'inout_sine'), (40, *FP_K, 'inout_sine')])
    p.a.view('l', [(0, *FP_OFF_L), (2.4, *FP_OFF_L), (4.6, (-2.8, .4, -15), (-7.6, -6, -8), 80, 'out_quad'), (7.8, (-1.4, .2, -11.6), (-7.8, -5, -6), 90, 'inout_sine'), (16, (-1.2, .2, -11.4), (-7.8, -5, -6), 90, 'linear'), (18.2, (-4.4, -3, -13), (-9.4, -9.4, -6), 80, 'inout_sine'), (21, *FP_OFF_L, 'in_quad'), (40, *FP_OFF_L)])
    p.a.cam(rot=[[0, 0, 0, 0], [7.8, -.8, .8, 1, 'inout_sine'], [10, .8, -.6, -1.4, 'in_cubic'], [16, 1, -.8, -2.4, 'linear'], [19.8, -1.6, 0, 1.4, 'out_expo'], [26, 0, 0, 0, 'inout_sine'], [40, 0, 0, 0]])
    p.spot = (0, 1.15, .1)
    p.cam(9, (-2.4, 1.2, -1.9), (-2.6, 1.1, -1.4), (0, 1.15, -.4)).cam(8, (.9, 1.0, 2.2), (.8, .95, 2.4), (0, 1.25, -.1), fov=(-.12, -.18), roll=(-4, -6)).cam(23, (2.6, .8, -1.9), (3.0, .9, -2.3), (0, .95, .2))
    p.mark(10, 'tsuki', 0, 1.12, .1, 0, 1).mark(19.6, 'te', 0, 1.0, -.1, 0, .5).mark(26, 'ji', 0, .05, 2.0, 0, .35)
    return p


def uranage():
    """裏投げ: 背後から胴を抱え上げ、反り返って頭上越しに地へ落とす"""
    p = Pair('uranage', 50, 19, 21, armed=False, kage=13, slow=5)
    p.me(0, 0, 0, -3).me(5, 0, 0, -.62, ease='out_quad').me(26, 0, 0, -.62).me(33, 0, 0, -.35, 0).me(38, 0, 0, -.2, 170, 'inout_sine').me(50, 0, 0, -.2, 180)
    p.foe(0, 0, 0, 0, 0).foe(50, 0, 0, 0, 0)
    HG = dict(G, hips=(-10, 0, 0), hips_pos=(0, -5.0, -1.4), torso=(-6, 0, 0), chest=(-8, 0, 0), look=(-4, 34, 0), aim_r=(.12, -.55, -1), forearm_r=(26, 0, 0), aim_l=(-.12, -.6, -1), forearm_l=(26, 0, 0), foot_l=(-3.6, 0, -3.4, 0, 12), foot_r=(3.6, 0, 1.4, 0, 18))
    p.A(0, G).A(2.4, RUN, 'out_quad').A(5.2, HG, 'inout_sine').A(8, HG, 'out_sine', hips_pos=(0, -6.0, -1.0), hips=(-14, 0, 0))
    p.A(12.4, HG, 'inout_sine', hips=(26, 0, 0), hips_pos=(0, -1.2, -5.4), torso=(20, 0, 0), chest=(26, 0, 0), look=(60, 0, 0), aim_r=(.25, .5, -1), aim_l=(-.25, .45, -1), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0), foot_l=(-3.6, 0, -3.4, -10, 12), foot_r=(3.6, 0, -2.0, -10, 14))
    p.A(17.2, HG, 'linear', hips=(48, 0, 0), hips_pos=(0, -3.0, -7.0), torso=(32, 0, 0), chest=(34, 0, 0), look=(118, 0, 0), aim_r=(.25, 1, .1), aim_l=(-.25, 1, .1), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), foot_l=(-3.6, 0, -3.4, -24, 12), foot_r=(3.6, 0, -2.0, -24, 14))
    BR = dict(HG, hips=(66, 0, 0), hips_pos=(0, -4.0, -6.0), torso=(38, 0, 0), chest=(38, 0, 0), look=(150, 0, 0), aim_r=(.3, .25, 1), aim_l=(-.3, .25, 1), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0), foot_l=(-3.6, 0, -3.4, -34, 12), foot_r=(3.6, 0, -2.0, -34, 14))
    p.A(19, BR, 'in_quad').A(20.4, BR, 'out_quad', hips_pos=(0, -3.2, -6.0)).A(25, BR, 'inout_sine')
    p.A(30, G, 'inout_sine', hips=(10, 20, 0), hips_pos=(0, -8.2, -1), torso=(0, 10, 0), chest=(-14, 16, 0), look=(-10, 40, 0), aim_r=(.7, -.8, .4), forearm_r=(10, 0, 0), aim_l=(-.7, -.9, -.1), forearm_l=(20, 0, 0), foot_l=(-3.6, 0, -5.4, 0, 12), foot_r=(3.8, 0, -1.6, 0, 20))
    p.A(38, G, 'inout_sine', hips=(-12, -26, 0), hips_pos=(0, -5.2, .4), chest=(-10, -10, 0), look=(-14, 0, 0), aim_r=(.6, -.6, -.4), forearm_r=(70, 0, 0), aim_l=(-.4, -.5, -.8), forearm_l=(50, 0, 0)).A(50, G)
    p.V(0, Y).V(4.8, Y).V(6.4, Y, 'out_cubic', hips=(4, 0, 0), hips_pos=(0, -1.6, 0), chest=(-10, 0, 0), look=(-16, 0, 0), aim_r=(.6, -.6, -.6), forearm_r=(60, 0, 0), aim_l=(-.6, -.6, -.6), forearm_l=(60, 0, 0), foot_r=(3, 0, 1.4, 0, 20), foot_l=(-3, 0, -2.0, 0, 10)).V(8.2, Y, hips=(2, 0, 0), hips_pos=(0, -2.4, 0), chest=(-14, 0, 0), look=(-20, 0, 0), aim_r=(.5, -.8, -.5), forearm_r=(60, 0, 0), aim_l=(-.5, -.8, -.5), forearm_l=(60, 0, 0), foot_r=(3, 0, 1.4, 0, 20), foot_l=(-3, 0, -2.0, 0, 10))
    TB = dict(Y, footw_r=0, footw_l=0, lookw=0, head=(10, 0, 0), aimw_r=0, aimw_l=0, hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(6, 0, 0), chest=(8, 0, 0), arm_r=(90, 0, 60), forearm_r=(30, 0, 0), arm_l=(80, 0, -70), forearm_l=(40, 0, 0), leg_r=(40, 0, 10), shin_r=(-40, 0, 0), leg_l=(24, 0, -10), shin_l=(-60, 0, 0))
    p.V(12.4, TB, 'inout_sine', root=(72, 0, 0), root_pos=(0, 21, -3)).V(17.2, TB, 'linear', root=(146, 0, 0), root_pos=(0, 39, 12), leg_r=(20, 0, 14), shin_r=(-30, 0, 0), leg_l=(46, 0, -14), shin_l=(-20, 0, 0), arm_r=(130, 0, 70), arm_l=(120, 0, -76))
    p.V(19, TB, 'in_quad', root=(188, 0, 0), root_pos=(0, 26, 30), torso=(-8, 0, 0), chest=(-10, 0, 0), head=(-50, 0, 0), leg_r=(30, 0, 14), shin_r=(-24, 0, 0), leg_l=(48, 0, -14), shin_l=(-30, 0, 0), arm_r=(60, 0, 96), arm_l=(60, 0, -96))
    p.V(21.4, TB, 'out_quad', root=(196, 0, 0), root_pos=(0, 25, 32), torso=(-18, 0, 0), chest=(-20, 0, 0), head=(-60, 0, 0), leg_r=(70, 0, 14), shin_r=(-40, 0, 0), leg_l=(84, 0, -14), shin_l=(-50, 0, 0), arm_r=(20, 0, 96), arm_l=(20, 0, -96))
    p.V(26, TB, 'in_quad', root=(262, 0, 6), root_pos=(0, 2.4, 44), torso=(4, 0, 0), chest=(6, 0, 0), head=(-6, 50, 0), leg_r=(0, 0, 10), shin_r=(-8, 0, 0), leg_l=(8, 0, -8), shin_l=(-20, 0, 0), arm_r=(20, 0, 90), arm_l=(-10, 0, -90))
    p.V(28, TB, 'out_quad', root=(270, 0, 6), root_pos=(0, 2.1, 45), torso=(2, 0, 0), chest=(2, 0, 0), head=(0, 60, 0), leg_r=(-2, 0, 10), shin_r=(-6, 0, 0), leg_l=(4, 0, -8), shin_l=(-20, 0, 0), arm_r=(20, 0, 90), arm_l=(-10, 0, -90)).V(50, TB, root=(270, 0, 6), root_pos=(0, 2.1, 45), torso=(2, 0, 0), chest=(2, 0, 0), head=(0, 60, 0), leg_r=(-2, 0, 10), shin_r=(-6, 0, 0), leg_l=(4, 0, -8), shin_l=(-20, 0, 0), arm_r=(20, 0, 90), arm_l=(-10, 0, -90))
    p.a.view('r', [(0, *FP_R), (5.2, (3.0, -7, -13), (8.6, -11.6, -5), 60, 'inout_sine'), (8, (2.8, -7.8, -12.4), (8.4, -12.4, -4.6), 60), (12.4, (3.0, -1.6, -13), (8.8, -7.6, -5), 60, 'inout_sine'), (17.2, (3.4, 2.4, -12), (9.4, -4, -4), 60, 'linear'), (19, (3.6, -1, -12.6), (9.4, -7, -5), 60, 'in_quad'), (25, (3.6, -2, -12.6), (9.4, -8, -5), 60, 'inout_sine'), (30, *FP_OFF_R, 'inout_sine'), (50, *FP_R, 'inout_sine')])
    p.a.view('l', [(0, *FP_L), (5.2, (-3.0, -7.4, -13), (-8.6, -12, -5), 60, 'inout_sine'), (8, (-2.8, -8.2, -12.4), (-8.4, -12.8, -4.6), 60), (12.4, (-3.0, -2.0, -13), (-8.8, -8, -5), 60, 'inout_sine'), (17.2, (-3.4, 2.0, -12), (-9.4, -4.4, -4), 60, 'linear'), (19, (-3.6, -1.4, -12.6), (-9.4, -7.4, -5), 60, 'in_quad'), (25, (-3.6, -2.4, -12.6), (-9.4, -8.4, -5), 60, 'inout_sine'), (30, *FP_OFF_L, 'inout_sine'), (50, *FP_L, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [8, 2, 0, 0, 'inout_sine'], [12.4, -4, 0, 1, 'inout_sine'], [17.2, -9, 0, -2, 'linear'], [19, -4, 0, 0, 'in_quad'], [25, 0, 0, 0, 'inout_sine'], [50, 0, 0, 0]])
    p.spot = (0, .3, -1.9)
    p.low = True
    p.cam(12, (-3.0, .9, .2), (-3.2, .8, -.3), (0, 1.1, -.3), (0, 1.3, -.4)).cam(9, (-3.0, .5, -.9), (-3.1, .45, -1.2), (0, 1.5, -.7), (0, 1.1, -1.0), fov=(-.02, -.06), roll=(-4, -7)).cam(29, (2.7, .8, -2.7), (3.1, 1.0, -3.1), (0, .7, -1.1))
    p.mark(5.4, 'ashi', 0, .05, -.7, 0, .4).mark(19, 'ji', 0, .05, -1.9, 0, 1).mark(27, 'ji', 0, .05, -2.6, 0, .3)
    p.kagef = 19
    p.eye(3.6, 0, 1.2, 0).eye(6, .75, .9, .9).eye(8.4, .7, .8, .9).eye(12.4, .3, 3.0, .7).eye(17, .1, 4.2, -.45, 'linear').eye(19, 0, 1.0, -2.0, 'in_quad').eye(27, 0, .2, -2.2)
    return p


# ================================================================ 空から

def amaotoshi():
    """天落とし: 落ちてくる勢いのまま刃を突き立て、相手を踏み敷いて地へ沈める"""
    p = Pair('amaotoshi', 44, 9, 17, slow=5)
    p.me(0, 0, 2.6, -2).me(4, 0, 2.7, -1.1, ease='out_quad').me(9, 0, .92, -.24, ease='in_quad').me(14, 0, .66, .04, ease='linear').me(15.6, 0, .3, .55, ease='in_quad').me(27, 0, .3, .55).me(31, 0, .7, -.7, ease='out_sine').me(34, 0, 0, -1.5, ease='in_quad').me(44, 0, 0, -1.5)
    p.foe(44, 0, 0, .1)
    SA = dict(G, hips=(-30, 0, 0), hips_pos=(0, -1.6, 0), torso=(-14, 0, 0), chest=(-20, 0, 0), look=(-40, 0, 0), aim_r=(.02, -.62, -.85), forearm_r=(14, 0, 0), blade_r=(-.05, -1, -.32), aim_l=(.5, -.62, -.95), forearm_l=(18, 0, 0), footw_r=0, footw_l=0, leg_r=(74, 0, 16), shin_r=(-112, 0, 0), leg_l=(74, 0, -16), shin_l=(-112, 0, 0))
    UP = dict(SA, hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(8, 0, 0), chest=(22, 0, 0), look=(-46, 0, 0), aim_r=(.4, 1, .05), forearm_r=(64, 0, 0), blade_r=(-.1, -.8, -.7), aim_l=(-.4, 1, .05), forearm_l=(70, 0, 0), leg_r=(20, 0, 8), shin_r=(-90, 0, 0), leg_l=(-6, 0, -8), shin_l=(-70, 0, 0))
    p.A(0, UP, chest=(8, 0, 0), aim_r=(.6, .4, -.2), aim_l=(-.6, .4, -.2)).A(3.6, UP, 'out_quad').A(6.6, UP, 'inout_sine', chest=(26, 0, 0), leg_l=(-20, 0, -8), leg_r=(30, 0, 8))
    p.A(9, SA, 'in_cubic').A(14, SA, 'linear', chest=(-24, 0, 0), hips=(-34, 0, 0))
    ST = dict(SA, hips=(-22, 0, 0), hips_pos=(0, -4.8, 0), torso=(-18, 0, 0), chest=(-26, 0, 0), look=(-46, 0, 0), leg_r=(88, 0, 24), shin_r=(-128, 0, 0), leg_l=(88, 0, -24), shin_l=(-128, 0, 0), aim_r=(-.1, -1, -.5), aim_l=(.5, -1, -.6), forearm_r=(6, 0, 0), forearm_l=(10, 0, 0), blade_r=(0, -1, -.2))
    p.A(16, ST, 'in_quad').A(17.4, ST, 'out_quad', chest=(-18, 0, 0), hips_pos=(0, -4.2, 0)).A(23, ST, 'inout_sine', chest=(-23, 0, 0))
    p.A(27, ST, 'inout_sine', hips=(-26, 0, 0), hips_pos=(0, -5.6, 0), chest=(-16, -8, 0), look=(-10, 0, 0), aim_r=(.8, -.1, .3), forearm_r=(50, 0, 0), blade_r=(.5, .1, 1), aim_l=(-.5, -.9, -.4))
    p.A(30.8, G, 'out_sine', hips=(4, -8, 0), hips_pos=(0, -.4, 0), torso=(0, 0, 0), chest=(4, -6, 0), look=(-14, 0, 0), aim_r=(.9, .3, .3), forearm_r=(40, 0, 0), blade_r=(.7, .5, .3), aim_l=(-.9, .3, -.2), forearm_l=(40, 0, 0), footw_r=0, footw_l=0, leg_r=(50, 0, 8), shin_r=(-70, 0, 0), leg_l=(76, 0, -8), shin_l=(-80, 0, 0))
    p.A(34.4, G, 'in_quad', hips=(-20, -24, 0), hips_pos=(0, -6.4, .6), chest=(-16, -10, 0), look=(6, 0, 0), aim_r=(.9, -.5, .3), forearm_r=(30, 0, 0), blade_r=(.7, -.1, .8), aim_l=(-.4, -.9, -.6), forearm_l=(20, 0, 0)).A(44, G)
    p.V(0, Y).V(7.8, Y, 'inout_sine', look=(34, 0, 0), chest=(6, 0, 0), hips_pos=(0, -2.6, 2), aim_r=(.6, -.2, -.8), aim_l=(-.6, -.2, -.8), forearm_r=(50, 0, 0), forearm_l=(50, 0, 0))
    p.V(10.4, AKI, 'out_expo', root=(24, 0, 0), root_pos=(0, 0, 1), hips=(8, 0, 0), hips_pos=(0, -4.8, 0), chest=(4, 0, 0), look=(40, 0, 0), aim_r=(.8, .5, -.8), aim_l=(-.8, .5, -.8), foot_l=(-3, 0, -2.4, 14, 6), foot_r=(3.2, 0, 1.4, 14, 16))
    p.V(14.2, AKI, 'linear', root=(40, 0, 0), root_pos=(0, 0, 1), hips=(8, 0, 0), hips_pos=(0, -5.0, 0), chest=(2, 0, 0), look=(56, 0, 0), aim_r=(.9, .7, -.6), aim_l=(-.9, .7, -.6), foot_l=(-3, .6, -5, 34, 6), foot_r=(3.2, 0, 0, 24, 16))
    p.V(15.9, AO, 'in_quad', root_pos=(0, 2.1, -1)).V(17.2, AO, 'out_quad', root_pos=(0, 3.2, -1), chest=(-16, 0, 0), leg_r=(34, 0, 8), leg_l=(56, 0, -4), look=(70, 0, 0)).V(19.2, AO, 'in_quad', root_pos=(0, 2.1, -1)).V(44, AO, root_pos=(0, 2.1, -1))
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.4)
    p.a.view('r', [(0, *FP_K), (3.6, (4.4, 10.5, -8), (10, 7, -2), 10, 'inout_sine'), (6.6, (4.4, 10.5, -8), (10, 7, -2), 10), (9, *fpw((1.6, -3.9, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6)), 'in_cubic'), (14, *fpw((1.6, -3.9, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6)), 'linear'), (16, *fpw((1.6, -5.0, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6)), 'in_quad'), (23, *fpw((1.6, -5.0, -12.6), (9.8, -8.6, -8.0), (0, -.8, -.6))), (27, (6.4, -4.2, -9.4), (11.6, -9.6, -3), -30, 'inout_sine'), (34.4, (8.8, -7.2, -9), (13, -12, -3), -60, 'inout_sine'), (44, *FP_K, 'inout_sine')])
    p.a.view('l', [(0, *FP_OFF_L), (3.6, (-4.4, 10.5, -8), (-10, 7, -2), 10, 'inout_sine'), (6.6, (-4.4, 10.5, -8), (-10, 7, -2), 10), (9, (-1.4, -3.6, -12.8), (-9.8, -8.8, -8), 60, 'in_cubic'), (14, (-1.4, -3.6, -12.8), (-9.8, -8.8, -8), 60, 'linear'), (16, (-1.4, -4.7, -12.4), (-9.8, -9.4, -8), 60, 'in_quad'), (23, (-1.4, -4.7, -12.4), (-9.8, -9.4, -8), 60), (27, *FP_OFF_L, 'inout_sine'), (44, *FP_OFF_L)])
    p.a.cam(rot=[[0, 0, 0, 0], [6.6, -1.6, 0, 1, 'inout_sine'], [9, 2.6, 0, 0, 'in_cubic'], [14, 3, 0, -2, 'linear'], [16, 5, 0, 0, 'in_quad'], [19, 1, 0, 0, 'out_sine'], [44, 0, 0, 0, 'inout_sine']])
    p.spot = (0, 1.25, .1)
    p.cam(8, (2.6, .4, .9), (2.7, .35, .7), (0, 2.3, -.7), (0, 1.8, -.4)).cam(9, (-2.6, 1.0, 2.0), (-2.8, .9, 2.1), (0, 1.7, 0), (0, 1.2, .2), fov=(-.02, -.08), roll=(-6, -8)).cam(27, (2.7, .9, -1.4), (3.2, 1.1, -2.4), (0, .7, .4), (0, .8, -.3))
    p.mark(9, 'tsuki', 0, 1.3, .1, 80, 1).mark(16, 'ji', 0, .05, .7, 0, .9).mark(34, 'ashi', 0, .05, -1.5, 0, .5)
    return p


def kakato():
    """踵落とし: 宙で前へ一回転し、伸ばした踵を肩口へ落として地へ叩き伏せる"""
    p = Pair('kakato', 42, 9, 16, armed=False, slow=5)
    p.me(0, 0, 2.6, -2.2).me(4, 0, 2.9, -1.55, ease='out_quad').me(9, 0, .72, -.98, ease='in_quad').me(14, 0, .5, -.98, ease='linear').me(15.6, 0, 0, -1.5, ease='in_quad').me(42, 0, 0, -1.7)
    p.foe(14, 0, 0, .05).foe(16, 0, 0, .55, ease='in_quad').foe(42, 0, 0, .6)
    AR = dict(G, footw_r=0, footw_l=0, hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(-14, 0, 0), chest=(-20, 0, 0), lookw=0, head=(-10, 0, 0), aimw_r=0, aimw_l=0, arm_r=(40, 0, 20), forearm_r=(70, 0, 0), arm_l=(40, 0, -20), forearm_l=(70, 0, 0), leg_r=(80, 0, 4), shin_r=(-110, 0, 0), leg_l=(80, 0, -4), shin_l=(-110, 0, 0))
    p.A(0, AR, torso=(0, 0, 0), chest=(4, 0, 0), leg_r=(30, 0, 4), shin_r=(-60, 0, 0), leg_l=(10, 0, -4), arm_r=(120, 0, 20), arm_l=(120, 0, -20)).A(2.2, AR, 'inout_sine', root=(-70, 0, 0), root_pos=(0, 6, 4)).A(5.4, AR, 'linear', root=(-250, 0, 0), root_pos=(0, 20, 4))
    p.A(7.4, AR, 'linear', root=(-340, 0, 0), root_pos=(0, 6, 2), torso=(0, 0, 0), chest=(4, 0, 0), leg_r=(120, 0, 0), shin_r=(-14, 0, 0), leg_l=(10, 0, -6), shin_l=(-70, 0, 0), arm_r=(20, 0, 60), arm_l=(20, 0, -60), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0))
    KO = dict(AR, root=(-360, 0, 0), root_pos=(0, 0, 0), hips=(6, 0, 0), torso=(-10, 0, 0), chest=(-12, 0, 0), head=(-6, 0, 0), leg_r=(88, 0, 0), shin_r=(-2, 0, 0), leg_l=(-14, 0, -8), shin_l=(-76, 0, 0), arm_r=(-20, 0, 70), arm_l=(-10, 0, -76), forearm_r=(36, 0, 0), forearm_l=(40, 0, 0))
    p.A(9, KO, 'in_quad').A(14, KO, 'linear', leg_r=(80, 0, 0), torso=(-14, 0, 0))
    L_ = dict(G, root=(-360, 0, 0), hips=(-24, 10, 0), hips_pos=(0, -7.0, .4), torso=(-14, 4, 0), chest=(-14, 6, 0), look=(-10, 0, 0), aimw_r=1, aimw_l=1, aim_r=(.9, -.2, .5), forearm_r=(30, 0, 0), aim_l=(-.3, -1, -.7), forearm_l=(6, 0, 0), foot_r=(3.4, 0, -6, 0, 10), foot_l=(-3.0, 0, 5, -44, 20), arm_r=(0, 0, 60), arm_l=(40, 0, 0))
    p.A(15.8, L_, 'in_quad').A(17.4, L_, 'out_quad', hips_pos=(0, -6.4, .4)).A(26, L_, 'inout_sine', hips_pos=(0, -6.8, .4), chest=(-10, 6, 0))
    p.A(42, G, root=(-360, 0, 0), foot_r=(3.0, 0, -5, 0, 10), foot_l=(-3, 0, 5, -10, 30), hips=(-5, 20, 0), aimw_r=1, aimw_l=1)
    p.a.wrap('root', 30, (360, 0, 0))
    p.V(0, Y).V(7.8, Y, 'inout_sine', look=(40, 0, 0), chest=(6, 0, 0), aim_r=(.6, -.3, -.7), aim_l=(-.6, -.3, -.7), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0))
    D_ = dict(ORE, hips=(-20, 0, 0), hips_pos=(0, -5.4, 2.0), torso=(-18, 0, 0), chest=(-26, 10, 14), look=(-50, 20, 24), aim_r=(.7, -.5, .5), aim_l=(-.8, -.2, .4), forearm_r=(20, 0, 0), forearm_l=(30, 0, 0), foot_r=(3.2, 0, 3.6, 0, 20), foot_l=(-3.0, 0, -2.4, 0, 10))
    p.V(10.4, D_, 'out_expo').V(14.2, D_, 'linear', hips_pos=(0, -6.2, 1.6), chest=(-30, 10, 16), foot_r=(3.2, .3, 5, -50, 20))
    p.V(15.8, UTSU, 'in_quad', root=(-94, 0, 0), look=(-88, 20, 0)).V(18, UTSU, 'out_quad', root=(-84, 0, 0), root_pos=(0, 9.0, 8), chest=(24, 0, 0), torso=(12, 0, 0), look=(-60, 30, 0), leg_r=(-30, 0, 7), leg_l=(-20, 0, -5), aim_r=(.8, -.5, .5), aim_l=(-.8, -.5, .5)).V(21, UTSU, 'in_quad').V(42, UTSU)
    p.v.lag(aim_r=.5, aim_l=.6, forearm_r=.9, forearm_l=1.0, look=.4)
    p.a.view('r', [(0, *FP_R), (3, (4, -7, -11), (9, -13, -4), 40), (7.4, (9.6, -3.4, -8.4), (13, -10, -2), 40, 'inout_sine'), (14, (9.8, -3, -8.4), (13.2, -9.6, -2), 40), (15.8, (9.4, -5.4, -8.6), (13, -11.6, -2), 40), (42, *FP_R, 'inout_sine')])
    p.a.view('l', [(0, *FP_L), (3, (-4, -7, -11), (-9, -13, -4), 40), (7.4, (-9.6, -3.4, -8.4), (-13, -10, -2), 40, 'inout_sine'), (14, (-9.8, -3, -8.4), (-13.2, -9.6, -2), 40), (15.8, (-3.4, -8.6, -11), (-8.6, -13.6, -4), 80, 'in_quad'), (26, (-3.4, -8.4, -11), (-8.6, -13.4, -4), 80), (42, *FP_L, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [3, 7, 0, 0, 'inout_sine'], [6, -7, 0, 2, 'inout_sine'], [9, 3, 0, 0, 'in_quad'], [14, 3.4, 0, -2, 'linear'], [15.8, 6, 0, 0, 'in_quad'], [19, 1, 0, 0, 'out_sine'], [42, 0, 0, 0, 'inout_sine']])
    p.spot = (.1, 1.5, 0)
    p.cam(8, (2.8, .4, .5), (2.9, .4, .2), (0, 2.4, -1.0), (0, 1.9, -.7)).cam(8, (2.2, .6, -1.3), (2.3, .55, -1.2), (0, 1.5, -.4), (0, 1.0, -.4), fov=(-.06, -.12), roll=(5, 8)).cam(26, (-2.5, .7, -1.7), (-3.0, .9, -2.4), (0, .7, -.2))
    p.mark(9, 'te', .1, 1.4, 0, 90, 1).mark(16, 'ji', 0, .05, -.6, 0, .9)
    return p


# ================================================================ 人の形でない相手（受け手の動きは無い。間合いは相手の幅だけ離す）

def tobi():
    """跳び斬り: 低く駆け、宙で体を捻って一文字に振り下ろし、深く沈む"""
    p = Pair('tobi', 34, 12, 14, v=False)
    p.me(0, 0, 0, -3).me(3.6, 0, 0, -2.6, ease='out_quad').me(8, 0, 1.35, -1.7, ease='out_quad').me(12, 0, .5, -1.05, ease='in_quad').me(17, 0, .3, -1.05, ease='linear').me(18.4, 0, 0, -1.2, ease='in_quad').me(34, 0, 0, -1.6)
    p.A(0, G).A(3.2, RUN, 'out_quad', hips_pos=(0, -6, -1), foot_l=(-2.6, 0, -5, 0, 6), foot_r=(3, 0, 5, -40, 20))
    UP = dict(G, hips=(8, -34, 0), hips_pos=(0, 0, 0), torso=(8, -12, 0), chest=(20, -20, 0), look=(-14, 0, 0), aim_r=(.45, 1, .4), forearm_r=(50, 0, 0), blade_r=(.1, .2, 1), aim_l=(-.1, .9, -.3), forearm_l=(60, 0, 0), footw_r=0, footw_l=0, leg_r=(-10, 0, 8), shin_r=(-80, 0, 0), leg_l=(62, 0, -6), shin_l=(-90, 0, 0))
    p.A(7.6, UP, 'inout_sine').A(9.6, UP, 'out_sine', chest=(25, -24, 0))
    CU = dict(G, hips=(-22, 10, 0), hips_pos=(0, -1, 0), torso=(-14, 6, 0), chest=(-18, 12, 0), look=(-12, 0, 0), aim_r=(0, -.1, -1), forearm_r=(4, 0, 0), blade_r=(0, -.1, -1), aim_l=(.5, -.2, -1), forearm_l=(16, 0, 0), footw_r=0, footw_l=0, leg_r=(20, 0, 8), shin_r=(-60, 0, 0), leg_l=(70, 0, -6), shin_l=(-50, 0, 0))
    p.A(12, CU, 'in_cubic').A(17, CU, 'linear', aim_r=(-.1, -.4, -1), blade_r=(0, -.5, -1), aim_l=(.45, -.45, -1))
    E_ = dict(G, hips=(-24, 24, 0), hips_pos=(0, -7.0, -1.4), torso=(-14, 8, 0), chest=(-20, 20, 0), look=(4, 0, 0), aim_r=(-.6, -.9, -.4), forearm_r=(6, 0, 0), blade_r=(-.5, -.3, -.2), aim_l=(-.7, -.6, .4), forearm_l=(40, 0, 0), foot_l=(-3.2, 0, -7, 0, 8), foot_r=(3.6, 0, 5.4, -46, 30))
    p.A(18.6, E_, 'in_quad').A(20, E_, 'out_quad', hips_pos=(0, -6.4, -1.2)).A(26, E_, 'inout_sine', chest=(-16, 22, 0)).A(34, G)
    p.a.lag(blade_r=.3)
    p.a.view('r', [(0, *FP_K), (3.2, (7.4, -7.4, -9), (12, -13, -3), -60, 'out_cubic'), (7.6, (5.4, 9.8, -8), (10.6, 6, -2), 0, 'inout_sine'), (12, (2.4, -3.4, -14), (7.8, -8.6, -6), 6, 'in_cubic'), (17, (2, -5, -13.6), (7.6, -10, -6), 10, 'linear'), (18.6, (-4.6, -8.6, -11), (3.4, -12.6, -5), 60, 'in_quad'), (26, (-4.8, -8.4, -11), (3.2, -12.6, -5), 60), (34, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [7.6, -2.6, 0, -1.6, 'inout_sine'], [12, 2, 0, 0, 'in_cubic'], [17, 2.4, 0, 1.4, 'linear'], [18.6, 4.6, 0, 0, 'in_quad'], [22, 0, 0, 0, 'out_sine'], [34, 0, 0, 0]])
    p.spot = (0, 1.0, -.45)
    p.cam(11, (3.0, .6, -3.4), (3.2, .6, -2.8), (0, 1.3, -1.6), (0, 1.5, -1.3)).cam(23, (-2.8, .8, -3.0), (-3.4, 1.0, -3.6), (0, 1.0, -.9), fov=(-.05, .02), roll=(4, 0))
    p.mark(4, 'ashi', 0, .05, -2.6, 0, .5).mark(12, 'ha', 0, 1.1, -.35, 80, 1).mark(18, 'ashi', 0, .05, -1.2, 0, .7)
    return p


def tobigeri():
    """跳び掌: 宙から体ごと沈む掌を打ち込む（素手で、人の形でない相手へ）"""
    p = Pair('tobigeri', 34, 12, 14, armed=False, v=False)
    p.me(0, 0, 0, -3).me(3.6, 0, 0, -2.4, ease='out_quad').me(8, 0, 1.35, -1.5, ease='out_quad').me(12, 0, .45, -.8, ease='in_quad').me(17, 0, .3, -.8, ease='linear').me(18.4, 0, 0, -1.0, ease='in_quad').me(34, 0, 0, -1.5)
    p.A(0, G).A(3.2, RUN, 'out_quad', hips_pos=(0, -6, -1), foot_l=(-2.6, 0, -5, 0, 6), foot_r=(3, 0, 5, -40, 20))
    UP = dict(G, hips=(6, -44, 0), hips_pos=(0, 0, 0), torso=(6, -14, 0), chest=(14, -28, 0), look=(-14, 0, 0), aim_r=(.7, .6, .8), forearm_r=(80, 0, 0), aim_l=(-.05, .1, -1), forearm_l=(20, 0, 0), footw_r=0, footw_l=0, leg_r=(-14, 0, 8), shin_r=(-80, 0, 0), leg_l=(70, 0, -6), shin_l=(-96, 0, 0))
    p.A(7.6, UP, 'inout_sine').A(9.6, UP, 'out_sine', chest=(17, -33, 0))
    CU = dict(G, hips=(-22, 22, 0), hips_pos=(0, -1, 0), torso=(-14, 10, 0), chest=(-16, 28, 0), look=(-10, 0, 0), aim_r=(-.1, -.3, -1), forearm_r=(2, 0, 0), aim_l=(-.7, -.3, .7), forearm_l=(70, 0, 0), footw_r=0, footw_l=0, leg_r=(0, 0, 8), shin_r=(-40, 0, 0), leg_l=(70, 0, -6), shin_l=(-60, 0, 0))
    p.A(12, CU, 'in_cubic').A(17, CU, 'linear', chest=(-20, 32, 0))
    E_ = dict(G, hips=(-22, 26, 0), hips_pos=(0, -7.0, -1.4), torso=(-14, 8, 0), chest=(-16, 28, 0), look=(4, 0, 0), aim_r=(-.1, -.55, -1), forearm_r=(4, 0, 0), aim_l=(-.7, -.2, .7), forearm_l=(60, 0, 0), foot_l=(-3.2, 0, -7, 0, 8), foot_r=(3.6, 0, 5.4, -46, 30))
    p.A(18.6, E_, 'in_quad').A(20, E_, 'out_quad', hips_pos=(0, -6.4, -1.2)).A(26, E_, 'inout_sine', chest=(-12, 28, 0)).A(34, G)
    p.a.view('r', [(0, *FP_R), (3.2, (7, -8, -9), (11, -13, -3), 40, 'out_cubic'), (7.6, (8.4, 1.6, -6), (11.6, -4, 0), 60, 'inout_sine'), (12, (1.4, -3.4, -16), (6.4, -9, -8), 86, 'in_cubic'), (17, (1.4, -3.8, -16.4), (6.4, -9.4, -8.4), 86, 'linear'), (18.6, (1.8, -6, -14.6), (6.8, -11, -7), 80, 'in_quad'), (26, (1.8, -5.8, -14.6), (6.8, -11, -7), 80), (34, *FP_R, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [7.6, -2.6, 1.4, 1.6, 'inout_sine'], [12, 2, -.8, 0, 'in_cubic'], [17, 2.4, -1, 0, 'linear'], [18.6, 4, 0, 0, 'in_quad'], [22, 0, 0, 0, 'out_sine'], [34, 0, 0, 0]])
    p.spot = (0, .9, -.4)
    p.cam(11, (3.0, .6, -3.4), (3.2, .6, -2.8), (0, 1.3, -1.6), (0, 1.5, -1.3)).cam(23, (-2.8, .8, -3.0), (-3.4, 1.0, -3.6), (0, 1.0, -.9), fov=(-.05, .02), roll=(4, 0))
    p.mark(4, 'ashi', 0, .05, -2.4, 0, .5).mark(12, 'te', 0, 1.0, -.35, 0, 1).mark(18, 'ashi', 0, .05, -1.0, 0, .7)
    return p



def okiagari():
    """決め手に耐えた相手が起き上がる。うつ伏せは手を突いて、あお向けは体を丸めて反動で"""
    f = Clip('player/okiagari_fuse', 20, mask='full', fade=(1.2, 4), air=True)
    f.key(0, UTSU).key(3, UTSU, ease='out_sine', look=(-60, 20, 0), aim_r=(.7, -.2, -1), aim_l=(-.7, -.2, -1), forearm_r=(80, 0, 0), forearm_l=(80, 0, 0))
    f.key(7.5, HIZA, ease='inout_sine', hips=(-44, 0, 0), chest=(-24, 0, 0), torso=(-14, 0, 0), look=(-40, 0, 0), aim_r=(.4, -1, -.5), aim_l=(-.4, -1, -.5), root_pos=(0, 0, 0))
    f.key(12, HIZA, ease='inout_sine', hips=(-16, 0, 0), chest=(-20, 6, 0), look=(-8, 0, 0), aim_r=(.3, -1, -.3), aim_l=(-.4, -.8, -.6), foot_l=(-3, 0, -3.4, 0, 8), hips_pos=(0, -6.2, 0)).key(20, Y)
    a = Clip('player/okiagari_ao', 20, mask='full', fade=(1.2, 4), air=True)
    a.key(0, AO).key(3.5, AO, ease='inout_sine', torso=(-20, 0, 0), chest=(-26, 0, 0), look=(30, 0, 0), leg_r=(90, 0, 10), shin_r=(-90, 0, 0), leg_l=(100, 0, -8), shin_l=(-100, 0, 0))
    a.key(8, HIZA, ease='inout_sine', hips=(10, 10, 0), hips_pos=(0, -8.4, 2), torso=(-10, 0, 0), chest=(-22, 0, 0), look=(0, 0, 0), aim_r=(.8, -1, .7), aim_l=(-.6, -.6, -.6), foot_l=(-3, 0, -3.8, 0, 8), foot_r=(3.4, 0, -2.6, 0, 14))
    a.key(13, Y, ease='inout_sine', hips=(-16, 0, 0), hips_pos=(0, -5.4, 0), chest=(-22, 4, 0), look=(-10, 0, 0)).key(20, Y)
    return [f, a]


PAIRS = {f.__name__: f for f in (nuki, tsuki, futokoro, kakeagari, nagitate, oomawashi, souda, seoi, kage, uranage, amaotoshi, kakato, tobi, tobigeri)}
