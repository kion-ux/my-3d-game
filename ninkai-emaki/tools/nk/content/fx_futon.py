"""風遁の生き物。

    tools/dev/heavy.sh python3 tools/nk/content/fx_futon.py [名前…] [--view 出力先]

kamaitachi  鎌鼬。前足が鎌の、胴の長い鼬。正面は -Z、原点は胴の芯。
ougi        大扇・三日月紋。原点は要、骨は +Y へ畳んだ形で置く。開き具合は OugiFan(Java) が骨の行列を直接与えて決める。
"""
import math
import os
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content.fx_beasts import Moves, both, view, BEASTS, add
from nk.fxkit import *
from nk import paint as P
from nk.mathx import fbm, smoothstep
from nk.model import Model, V
from nk.paint import L


def kamaitachi():
    """絵巻の妖。鼻づらは短く、耳は丸く、胴と尾は風のように長い。鎌は体と同じほど大きい。小さく速く飛ぶので輪郭を最優先にする。"""
    m = Model('jutsu/kamaitachi', density=3, seed=77, max_size=512)
    root = m.bone('body')
    chest = m.bone('chest', 'body', (0, .4, -3.0))
    head = m.bone('head', 'chest', (0, 1.6, -9.6))
    hip = m.bone('hip', 'body', (0, .2, 4.0))

    def fur(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .20 * smoothstep(.1, -1.7, y) + .06 * smoothstep(1.2, 2.6, y)
        q = (z * .55 + np.abs(x) * .5 + np.sin(c.s * 1.9) * .35) % 1
        c.tone += np.where(q < .20, -.12, np.where(q < .36, .06, 0))
    body = base(.54) + L(fur) + planes(.12)
    Form([(-7.6, .8, 1.9, 1.9, 2.0, .05), (-5.5, .5, 2.3, 2.3, 2.4, .05), (-2, .35, 2.55, 2.4, 2.4, .05), (2, .1, 2.45, 2.3, 2.3, .05), (6, .2, 2.4, 2.4, 2.3, .05), (8.4, .2, 1.9, 1.9, 1.9, .05)]).loft(root, body, segs=10, density=4, caps=(True, True))
    Form([(-12.0, 1.9, 1.7, 1.7, 1.7, .05), (-9.6, 1.4, 2.05, 1.95, 2.1, .05), (-6.0, .7, 2.6, 2.4, 2.7, .05), (-2.4, .4, 2.5, 2.35, 2.5, .05), (-.4, .4, 1.9, 1.8, 1.9, .05)]).loft(chest, body, segs=10, density=4, caps=(True, True))
    Form([(1.2, .2, 1.9, 1.8, 1.8, .05), (3.0, .1, 2.4, 2.3, 2.3, .05), (7.0, .1, 2.75, 2.65, 2.7, .05), (10.2, .3, 2.1, 2.1, 2.0, .05), (12.4, .6, 1.0, 1.1, 1.0, .05)]).loft(hip, body, segs=10, density=4, caps=(True, True))

    # 頭: 平たい額、短い鼻づら。目のまわりだけ黒い覆面
    hf = Form([(-18.6, 1.1, .5, .45, .4, .1), (-17.6, 1.2, 1.15, .85, .9, .1), (-15.6, 1.5, 1.6, 1.25, 1.2, .08), (-13.4, 1.9, 2.45, 1.95, 1.7, .05), (-11.0, 1.9, 2.4, 2.0, 1.9, .05), (-9.0, 1.6, 1.8, 1.7, 1.7, .05)])

    def face(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .22 * smoothstep(1.4, .4, y) + .08 * smoothstep(-15.5, -17.5, z)
        mask = (z > -16.4 + np.abs(x) * .15) & (z < -12.7) & (y > 1.35 - .12 * (z + 14)) & (np.abs(x) > .45)
        c.tone = np.where(mask, .16, c.tone)
        c.tone = np.where((np.abs(x) < .42) & (y > 1.5), .74, c.tone)       # 額の白い筋
    hf.loft(head, base(.56) + L(face) + planes(.10), segs=12, density=5, caps=(True, True))
    head.cbox((0, 1.35, -18.75), (.62, .5, .4), base(.10), density=3)
    S = m.bone('side_r', 'head', (0, 0, 0))
    e = hf.at(-14.6, 118, .06)
    dome(S, e, hf.n(-14.6, 118) + V(0, 0, -.35), .62, .40, core(.98), bulge=.35, roll=-26, seg=3, density=5)
    ear = m.bone('ear_r', 'head', (1.6, 3.2, -11.2), dyn='ear')
    dome(ear, (1.95, 3.9, -11.3), (.45, .30, -.85), 1.05, 1.15, base(.50) + shade_at((1.9, 3.8, -11.6), .75, -.36), bulge=.22, seg=4, density=4)
    for i, (y, l) in enumerate(((.95, 4.6), (.6, 4.0))):       # 風になびく髭
        S.tube([(1.1, y, -16.9), (2.7, y + .35 - i * .5, -15.9), (3.4, y + .5 - i * .8, -16.9 + l)], [.10, .08, .02], core(.9), segs=3, n=4, smooth=False, density=2, cap=False)

    # 鎌の前足: 腕は細く、鎌は大きく反る
    fur2 = base(.46) + strokes(3, .10, 1.1) + planes(.12)
    arm = m.bone('arm_r', 'chest', (2.0, -.3, -6.6))
    arm.tube([(1.8, .0, -6.0), (3.0, -1.5, -8.6), (3.5, -1.7, -11.6)], [1.25, .95, .62], fur2, segs=6, n=5, smooth=False, density=3)
    kama = m.bone('kama_r', 'arm_r', (3.5, -1.7, -11.4))
    out = [(3.0, -1.7, -10.2), (4.6, -1.6, -14.4), (4.2, -1.2, -19.4), (1.4, -.6, -23.6), (-2.6, .1, -25.6)]
    inn = [(3.7, -1.7, -10.6), (3.7, -1.6, -13.8), (2.7, -1.2, -17.6), (.5, -.6, -21.4), (-2.6, .1, -25.6)]
    n = 9
    P0, P1 = bez(out, n), bez(inn, n)
    edge = base(.70) + add(lambda c: .26 * smoothstep(.62, .92, c.U) - .20 * smoothstep(.30, .05, c.U)) + strokes(3, .05, .6)
    for sg in (1, -1):         # 峰に厚み、内側が刃
        kama.surface([[a + V(0, .38 * sg * (1 - i / n), 0), (a + b) / 2 + V(0, .22 * sg * (1 - i / n), 0), b] for i, (a, b) in enumerate(zip(P0, P1))], edge, two_sided=True, smooth=False, density=5, occlude=False)
    # 後足
    leg = m.bone('leg_r', 'hip', (2.0, -.4, 7.4))
    leg.tube([(1.9, .0, 7.0), (3.0, -1.6, 9.6), (2.9, -2.1, 13.0), (2.9, -2.0, 15.4)], [1.6, 1.05, .6, .42], fur2, segs=6, n=6, smooth=False, density=3)

    # 尾: 筆のような房。先ほど太ってから細り、墨を含んだように暗い
    dy = dict(stiff=.26, damp=.80, grav=.0, drag=.5, limit=[30, 30, 20])
    tone = base(.50) + strokes(5, .16, 1.0) + add(lambda c: -.34 * smoothstep(20, 26, c.P[..., 2]) + .10 * smoothstep(14, 20, c.P[..., 2])) + planes(.1)
    t1 = m.bone('tail_1', 'hip', (0, .7, 11.4), dyn=dy)
    t2 = m.bone('tail_2', 'tail_1', (0, 1.0, 17.6), dyn=dict(dy, stiff=.18))
    t1.tube([(0, .6, 11.0), (0, .9, 14.6), (0, 1.0, 18.4)], [.85, 1.25, 1.7], tone, segs=7, n=5, smooth=False, density=3)
    t2.tube([(0, 1.0, 17.4), (0, 1.1, 21.0), (0, 1.0, 25.0), (0, .7, 30.0)], [1.62, 1.95, 1.35, .04], tone, segs=7, n=8, smooth=False, density=3)
    both(m)
    m.locator('kama_r', 'kama_r', (-2.6, .1, -25.6))
    m.locator('kama_l', 'kama_l', (2.6, .1, -25.6))
    m.locator('tail', 'tail_2', (0, .7, 30.0))
    return m


def bez(pts, n):
    """通る点をなめらかに結ぶ n+1 点"""
    p = [V(q) for q in pts]
    out = []
    for i in range(n + 1):
        u = i / n * (len(p) - 1)
        j = min(int(u), len(p) - 2)
        t = u - j
        a, b, c, d = p[max(0, j - 1)], p[j], p[j + 1], p[min(len(p) - 1, j + 2)]
        out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return out


def kamaitachi_clips():
    # 跳ねて伸びる: 胴が弓なりに縮み、鎌を振り込みながら一直線に伸びる
    c = Moves('kamaitachi/kakeru', 8, 'loop', (1, 2))
    c.k(0, 'inout_sine', body=(6, 0, 0), chest=(-20, 0, 0), head=(12, 0, 0), hip=(26, 0, 0), body_pos=(0, 1.0, 0))
    c.k(4, 'inout_sine', body=(-3, 0, 0), chest=(7, 0, 0), head=(-6, 0, 0), hip=(-9, 0, 0), body_pos=(0, -.5, 0))
    c.k(8, 'inout_sine', body=(6, 0, 0), chest=(-20, 0, 0), head=(12, 0, 0), hip=(26, 0, 0), body_pos=(0, 1.0, 0))
    c.s(0, 'inout_sine', arm=(30, -24, 0), kama=(12, -10, 18), leg=(-52, 0, 0)).s(4, 'inout_sine', arm=(6, -8, 0), kama=(0, 4, 26), leg=(24, 0, 0)).s(8, 'inout_sine', arm=(30, -24, 0), kama=(12, -10, 18), leg=(-52, 0, 0))
    # 斬り抜け: 鎌を振り上げてから胸の前で交差させる
    k = Moves('kamaitachi/kiru', 10, 'once', (1, 2))
    k.s(0, arm=(10, -10, 0), kama=(0, 0, 26), leg=(10, 0, 0)).s(2, 'out_quad', arm=(34, -52, 0), kama=(20, -34, 40), leg=(-20, 0, 0)).s(4, 'out_expo', arm=(-14, 26, 0), kama=(-10, 30, 10), leg=(34, 0, 0)).s(10, 'inout_sine', arm=(4, 6, 0), kama=(0, 6, 22), leg=(16, 0, 0))
    k.k(0, chest=(0, 0, 0), hip=(0, 0, 0), head=(0, 0, 0)).k(2, 'out_quad', chest=(-16, 0, 0), hip=(20, 0, 0), head=(14, 0, 0)).k(4, 'out_expo', chest=(12, 0, 0), hip=(-10, 0, 0), head=(-10, 0, 0)).k(10, 'inout_sine', chest=(2, 0, 0), hip=(0, 0, 0), head=(0, 0, 0))
    return [c, k]


# ---- 大扇・三日月紋

OUGI_PANELS, OUGI_STEP, OUGI_FOLD = 12, 12.4, 7.4      # 折り目の数、全開での1折りの角度、紙1片の角度(半折り)
OUGI_R0, OUGI_R1 = 11.5, 31.0                          # 地紙の内と外(px)


def ougi_art(lit):
    """朱の地紙。上に金の源氏雲と切箔、裾に青海波、月の満ち欠け。lit=折りの片側の明暗"""
    def f(c, psi):
        r = np.hypot(c.P[..., 0], c.P[..., 1])
        a = np.radians(psi)
        x, y = r * np.sin(a), r * np.cos(a)
        c.base((0x5E1218, 0xB02E24, 0xE4603E), .50)
        c.tone += .07 * fbm(np.stack([x, y, 0 * x], -1), .5, 3, 3) + .03 * np.sin(r * 9) * .5 + .10 * smoothstep(13, 30, r) - .06
        # 流れる金の帯(源氏雲): 縁を二重の線でとる
        for y0, k, ph in ((25.5, .9, .3), (18.2, 1.0, 2.2)):
            e = r - y0 - 1.3 * np.sin(psi * .075 + ph) - .5 * np.sin(psi * .21 + ph * 2)
            cloud = (np.abs(e) < k * (1.1 + .5 * np.sin(psi * .13 + ph))) & (np.sin(psi * .055 + ph * 1.7) > -.35)
            c.fill('kin', cloud, .56 + .20 * np.sin(psi * .4 + r * 1.3) + .1 * e)
            c.fill((0x8A5A22, 0xD8AE58, 0xFFE9A6), cloud & (np.abs(e) > k * .80), .80)
        # 切箔
        g = np.floor(np.stack([psi * .62, r * 1.45], -1))
        h = np.abs(np.sin(g[..., 0] * 127.1 + g[..., 1] * 311.7) * 43758.5) % 1
        c.fill('kin', (h > .90) & (r > 14), .55 + .4 * h)
        # 裾と天の青海波
        for lo, hi, n in ((OUGI_R0 + .5, OUGI_R0 + 4.1, 2.6), (27.9, 30.2, 2.2)):
            q = (r - lo) / (hi - lo) * 2
            for row in (1, 0):
                u = psi / n / 1.6 + row * .5
                dx, dy = (u - np.floor(u) - .5) * 2, row + 1 - q
                rad = np.hypot(dx, dy * .95)
                ins = (rad < 1) & (r > lo) & (r < hi)
                c.fill((0x3A0C16, 0x7A1C22, 0xA8362C), ins, .5)
                c.fill('kin', ins & ((rad > .80) | (np.abs(rad - .48) < .11)), .66 + .16 * (q % 1))
            c.fill('kin', (np.abs(r - lo) < .16) | (np.abs(r - hi) < .16), .82)
        # 月: 三日月・半月・満月。暗い側も薄墨で残す
        for i, mid in enumerate((-49.6, 0, 49.6)):
            m = np.radians(mid)
            dx, dy = x - 21.6 * np.sin(m), y - 21.6 * np.cos(m)
            u, v = dx * np.cos(m) - dy * np.sin(m), dx * np.sin(m) + dy * np.cos(m)
            R0 = 4.7
            d = np.hypot(u, v)
            disc = d < R0
            if i == 0:
                bright = disc & (np.hypot(u + 2.5, v - 1.3) > R0 * .92)
            elif i == 1:
                bright = disc & (u * .94 + v * .34 < .35)
            else:
                bright = disc
            ring = (d < R0 + (.55 if i == 2 else .28)) & ~disc
            c.fill('kin', ring, .84)
            c.fill((0x4A1018, 0x86201F, 0xB03A2C), disc & ~bright, .5 + .15 * fbm(np.stack([x, y, 0 * x], -1), .9, 7, 2))
            sea = fbm(np.stack([u, v, 0 * u + i], -1), .42, 11, 3)
            c.fill((0xA9B4C2, 0xEFEDE2, 0xFFFFFA), bright, .74 - .30 * (sea > .16) + .12 * smoothstep(R0, 0, d))
        c.tone += lit
        c.tone -= .10 * smoothstep(.86, 1, np.abs(c.U * 2 - 1))
        c.fill('kin', r > OUGI_R1 - .42, .86)
    return f


def ougi_back(lit):
    """裏は藍の夜。銀の星屑と、裾の細い金線"""
    def f(c, psi):
        r = np.hypot(c.P[..., 0], c.P[..., 1])
        a = np.radians(psi)
        x, y = r * np.sin(a), r * np.cos(a)
        c.base((0x10162E, 0x22335E, 0x4668A4), .42)
        c.tone += .12 * fbm(np.stack([x, y, 0 * x], -1), .25, 5, 3) - .14 * smoothstep(14, 30, r)
        g = np.floor(np.stack([x * 1.6, y * 1.6], -1))
        h = np.abs(np.sin(g[..., 0] * 91.7 + g[..., 1] * 271.3) * 9631.7) % 1
        c.fill((0x7A8AA0, 0xC8D2DC, 0xFFFFFF), h > .955, .5 + .5 * ((h * 40) % 1))
        for y0 in (OUGI_R0 + .6, OUGI_R0 + 1.5, OUGI_R1 - 1.2):
            c.fill('kin', np.abs(r - y0) < .16, .75)
        c.tone += lit
        c.fill('kin', r > OUGI_R1 - .42, .82)
    return f


def ougi():
    m = Model('jutsu/ougi', density=4, seed=12, max_size=512)
    root = m.bone('ougi')
    N, A = OUGI_PANELS, OUGI_FOLD
    lac = P.lacquer('sumi', tone=.42)

    def rib_gold(c):
        y = c.P[..., 1]
        c.fill('kin', (np.abs(y - 10.6) < .35) | (np.abs(y - 1.6) < .25), .72)

    def guard(c):
        x, y = c.P[..., 0], c.P[..., 1]
        c.fill('kin', (y > 29.2) | (y < .6) | (np.abs(y - 28.4) < .25) | (np.abs(y - 11.2) < .25), .62 + .2 * np.sin(y * 3))
        # 蒔絵: 立ち上る風と小さな三日月
        w = np.abs(x - .52 * np.sin(y * .85)) < .15
        c.fill('kin', w & (y > 2) & (y < 27), .70)
        for y0 in (6, 15, 24):
            q = np.hypot(x, y - y0)
            c.fill((0xA9B4C2, 0xEFEDE2, 0xFFFFFA), (q < .72) & (np.hypot(x - .30, y - y0 - .16) > .56), .8)

    def grid(b0, b1, z):
        """b0→b1 の角度を列に、外→内を行に"""
        return [[V(r * math.sin(math.radians(b)), r * math.cos(math.radians(b)), z) for b in (b0, (b0 + b1) / 2, b1)] for r in np.linspace(OUGI_R1, OUGI_R0, 4)]

    for i in range(N + 1):
        b = m.bone(f'rib_{i:02d}', 'ougi')
        if i in (0, N):
            b.taper((-.95, -1.9, -.55), (.95, 32.0, .35), lac + L(guard), top=(1.12, 1), bottom=(.78, 1), occlude=False)
        else:
            b.taper((-.50, -1.7, -.12), (.50, 30.2, .22), lac + L(rib_gold), top=(.62, .8), bottom=(1.15, 1), occlude=False)
    for i in range(N):
        th = (i - N / 2) * OUGI_STEP
        for side, name, base0, sg in ((0, 'fa', th, 1), (1, 'fb', th + OUGI_STEP, -1)):
            b = m.bone(f'{name}_{i:02d}', f'rib_{i + side:02d}')
            k = OUGI_STEP / 2 / A

            def mk(fn, base0=base0, k=k):
                return L(lambda c: fn(c, base0 + np.degrees(np.arctan2(c.P[..., 0], c.P[..., 1])) * k))
            lo, hi = (0, A) if sg > 0 else (-A, 0)
            b.surface(grid(hi, lo, 0), mk(ougi_art(.05 if sg > 0 else -.06)), two_sided=False, smooth=False, density=4, occlude=False)
            b.surface(grid(lo, hi, .10), mk(ougi_back(-.04 if sg > 0 else .05)), two_sided=False, smooth=False, density=3, occlude=False)

    # 要と房
    kn = m.bone('kaname', 'ougi')
    gold = P.gold()
    kn.lathe([(.0, -1.55), (.9, -1.5), (1.25, -1.15), (.8, -.95), (.8, 1.0), (1.2, 1.2), (.8, 1.5), (0, 1.55)], gold, axis='z', segs=10, occlude=False)
    dy = dict(stiff=.06, damp=.90, grav=.85, drag=.55, limit=[85, 40, 85])
    t1 = m.bone('fusa_1', 'ougi', (0, -1.6, 0), dyn=dy)
    t2 = m.bone('fusa_2', 'fusa_1', (0, -6.2, 0), dyn=dy)
    t1.tube([(0, -1.4, 0), (0, -4, 0), (0, -6.4, 0)], [.28, .28], P.rope('shu', pitch=.8), segs=5, n=3, cap=False)
    t1.torus((0, -2.4, 0), .75, .28, P.rope('kin', pitch=.7), segs=8, ring=4, axis='z')
    t2.cbox((0, -6.9, 0), (1.3, 1.2, 1.3), gold)
    t2.taper((-.95, -13.6, -.95), (.95, -7.4, .95), P.hair('shu', tone=.5), top=(.62, .62), bottom=(1.25, 1.25))
    m.locator('kaname', 'ougi', (0, 0, 0))
    return m


def ougi_pose(open_, panels=OUGI_PANELS):
    """下見用。open_ 0..1 を、右の親骨から順に開く角度へ直す。Java の OugiFan と同じ式"""
    pose, th = {}, []
    a = 0.0
    for i in range(panels + 1):
        th.append(a)
        if i < panels:
            q = min(1, max(0, open_ * (panels + 1.5) - i) / 2.5)
            a += .5 + (OUGI_STEP - .5) * q
    mid = (th[0] + th[-1]) / 2
    for i, t in enumerate(th):
        pose[f'rib_{i:02d}'] = {'rot': (0, 0, -(t - mid)), 'pos': (0, 0, (i - panels / 2) * .05)}
    al = math.radians(OUGI_FOLD)
    for i in range(panels):
        phi = math.degrees(math.acos(min(1, math.tan(math.radians((th[i + 1] - th[i]) / 2)) / math.tan(al))))
        for n, sg in (('fa', 1), ('fb', -1)):
            pose[f'{n}_{i:02d}'] = {'rot': (0, sg * phi, 0)}
    return pose


ALL = {'kamaitachi': (kamaitachi, kamaitachi_clips, None, 'fire'), 'ougi': (ougi, lambda: [], None, 'fire')}


def main(a):
    out = None
    if '--view' in a:
        i = a.index('--view')
        out = a[i + 1]
        a = a[:i] + a[i + 2:]
    for n in a or list(ALL):
        if out:
            BEASTS.update(ALL)
            view(n, out)
            continue
        ALL[n][0]().save()
        for c in ALL[n][1]():
            c.clip().save()


if __name__ == '__main__':
    main(sys.argv[1:])
