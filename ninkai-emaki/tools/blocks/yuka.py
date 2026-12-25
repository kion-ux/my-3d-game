"""床と地面。畳・板間・石畳・敷石・玉砂利・飛び石・土の道・白砂（砂紋）。"""
import numpy as np

from art.gen import Y, v
from art.mat import *  # noqa: F403
from art.model import Mesh, _path
from art.tex import Tex

P = 'ninkai:block/yuka/'


# ---- 絵 ------------------------------------------------------------------------------
def tatami_tex(part, i, turn=False, heri=True, ramp='igusa'):
    """上=facing の向き。左右に縁(へり)、畳の端に藁床の継ぎ目。turn=横向きに敷いた畳（い草の照りが変わる）"""
    t = Tex(32, 32, ramp, seed=81, var=i, tone=.53 if turn else .60, steps=16)
    tatami(t, 2)
    if heri:
        e = (t.X < 3) | (t.X > 28)
        t.fill('kon', e, .40)
        t.tone[e] += np.where((t.X + t.Y) % 2 == 0, .03, -.03)[e]
        k = e & (np.mod(t.Y, 8) == 3) & ((t.X == 1) | (t.X == 30)) | e & (np.mod(t.Y, 8) == 7) & ((t.X == 0) | (t.X == 31) | (t.X == 2) | (t.X == 29))
        t.fill('kin', k, .50)
        for x, a in ((3, -.16), (28, -.12)):
            t.tone[(t.X == x)] += a
    ends = {'single': (0, 31), 'head': (0,), 'foot': (31,)}[part]
    for y in ends:
        t.tone[t.Y == y] -= .20
        t.tone[t.Y == (1 if y == 0 else 30)] += .05
    if not heri:
        for x in (0, 31):
            t.tone[t.X == x] -= .20
    t.keep[:] = True
    return t


def tatami_side():
    """藁床の横顔: 表の い草、締めた藁、麻糸"""
    t = Tex(32, 32, 'k_wara', seed=82, tone=.42, steps=12)
    t.tone += t.noise(9, 1.6, 1) * .12
    t.fill('igusa', t.Y < 3, .55)
    t.tone[t.Y == 3] -= .22
    for y in (10, 17, 24):
        t.tone[t.Y == y] -= .16
    t.fill('kinari', (np.mod(t.X, 8) == 4) & np.isin(t.Y, (9, 10, 11, 16, 17, 18, 23, 24, 25)), .5)
    t.keep[:] = True
    return t


def itanoma_tex(i):
    """広間の床。幅広の板が続き、磨かれて明るい帯が走る"""
    t = Tex(32, 32, 'nure', seed=83, var=i, tone=.50, steps=14)
    boards(t, 2, 1.0, .07, 0, .28, .10, .05, .12, False)
    t.tone += np.clip(t.noise(24, 5, 9), 0, 1) * .07
    return t


FLAG = [('ishi_nezu', .34), ('mikage', .36), ('ishi_cha', .16)]


def ishidatami_tex(i, koke=0.):
    """石畳: 大小の平石を合わせる。踏まれて角が丸く、面は平ら"""
    t = Tex(32, 32, 'ishi_ao', seed=84, var=i, tone=.56, steps=14)
    p = np.array([(4, 5), (17, 3.5), (28.5, 7), (10, 15), (23, 16.5), (2.5, 21), (14.5, 26), (27.5, 27)])
    if i:
        q = np.random.default_rng(840 + i)
        p = np.array([(a + (q.uniform(-2.2, 2.2) if 8 < a < 24 and 8 < b < 24 else 0), b + (q.uniform(-1.6, 1.6) if 8 < a < 24 and 8 < b < 24 else 0)) for a, b in p])
    n, e = stones(t, p, 1.2, 1.0, warp=.9, gap=.62, bevel=1.3, tones=.075, hues=FLAG, dome=.012, facet=.02, mink=3.2, border=8, chips=1, gap_tone=.10)
    t.fill('tsuchimichi', e < .62, .16)
    if koke:
        moss(t, koke, where=np.where(e < 1.4, .55, -.15))
    return t


def shikiishi_tex(i):
    """敷石: 参道の長い切石。鑿の跡を残した御影"""
    t = Tex(32, 32, 'mikage', seed=85, var=i, tone=.52, steps=14)
    x, y, r = t.X + .5, np.mod(t.Y + .5, 16), t.Y // 16
    bx = np.mod(x + 16 * r, 32)
    ex, ey = np.minimum(bx, 32 - bx), np.minimum(y, 16 - y)
    q = 1.9
    e = np.where((ex < q) & (ey < q), q - np.hypot(q - ex, q - ey), np.minimum(ex, ey))      # 角の丸い長石
    t.tone += np.where(r == 0, .035, -.03) + t.noise(9, 7, 21) * .02
    if i in (1, 3):                                                                         # 1枚まるごと入る段だけ、石質を変える
        t.fill('ishi_nezu' if i == 1 else 'ishi_cha', r == 0, .54)
    for _ in range(16):
        a, b = t.inner(2)
        w = .75 + t.rng.uniform(-.2, .2)
        s = (t.seg(a, b, a + np.cos(w) * 2.2, b + np.sin(w) * 2.2) < .5) & (e > 2)
        t.tone[s] += .045
        t.tone[t.shift(s, 1, 0) & ~s & (e > 2)] -= .045
    lit = (y < 2) | (bx < 2)
    t.tone += np.where((e >= .8) & (e < 2), np.where(lit, .09, -.09), 0)
    t.tone[e < .8] = .16 + t.noise(5, 5, 9)[e < .8] * .04
    t.keep |= e < 2
    return t


def jari_tex(i):
    """玉砂利: 川で丸くなった石。青鼠に白と茶が混じる"""
    t = Tex(32, 32, 'ishi_ao', seed=86, var=i, tone=.52, steps=14)
    pts = spread_points(t, 40, 5, 14)
    stones(t, pts, 1.15, .9, warp=.3, gap=.42, bevel=1.7, tones=.10, hues=[('ishi_nezu', .34), ('mikage', .26), ('ishi_cha', .16)], dome=.12, facet=0, gap_tone=.14, border=5, chips=0, mink=2.2)
    return t


def michi_tex(i):
    """踏み固めた道。淡い起伏と半分埋まった小石だけの、静かな面"""
    t = Tex(32, 32, 'tsuchimichi', seed=87, var=i, tone=.54, steps=17)
    n = t.noise(18, 14, 1) + t.noise(8, 6, 2) * .4
    t.tone += n * .035
    t.relief(np.round(n * 1.6) / 1.6, .022)
    for _ in range(3):
        x, y = t.inner(5)
        L, a = t.rng.uniform(4, 9), t.rng.uniform(-.4, .4)
        s = t.seg(x, y, x + np.cos(a) * L, y + np.sin(a) * L) < .55
        t.tone[s] -= .035
        t.tone[t.shift(s, 0, 1) & ~s] += .03
    for _ in range(int(t.rng.integers(1, 5))):
        x, y = t.inner(5)
        r = t.rng.uniform(.8, 1.7)
        p = t.disc(x, y, r * 1.25, r)
        t.tone[t.shift(p, 0, 1) & ~p] -= .10
        t.fill('ishi_cha', p, .56)
        t.tone[p & ~t.shift(p, 1, 1)] += .10
        t.keep |= p
    return t


def michi_side():
    t = Tex(32, 32, 'tsuchimichi', seed=88, tone=.40, steps=14)
    earth(t, .06, 0, 1)
    for _ in range(7):
        x, y = t.inner(4)
        p = t.disc(x, y, t.rng.uniform(1.2, 2.4), t.rng.uniform(.9, 1.7))
        t.fill('ishi_cha', p, .48)
        t.tone[p & ~t.shift(p, 1, 1)] += .14
        t.tone[t.shift(p, 0, 1) & ~p] -= .12
    top = 2 + 2 + np.round(t.noise(7, 32, 3) * 1.4)
    t.tone[t.Y < top] += .13
    t.tone[abs(t.Y - top) < .5] -= .05
    return t


def suna(i, kind=None, face='north'):
    """白砂。kind=suji 縦横の筋 / magari 角を中心に曲がる筋 / wa 中心を囲む輪。筋の間隔は 4px で全部つながる"""
    t = Tex(32, 32, 'shirakawa', seed=89, var=i, tone=.60, steps=18)
    t.tone += t.noise(16, 14, 1) * .02
    g = np.random.default_rng(890 + i).random((32, 32))
    t.tone += np.where(g < .10, -.055, np.where(g > .93, .04, 0))
    if not kind:
        return t
    x, y = t.X + .5, t.Y + .5
    if kind == 'suji':
        r, nx, ny, on = (y, 0, 1, x > 0) if face == 'x' else (x, 1, 0, x > 0)
    elif kind == 'magari':
        cx, cy = {'north': (0, 0), 'east': (32, 0), 'south': (32, 32), 'west': (0, 32)}[face]
        r = np.hypot(x - cx, y - cy)
        nx, ny, on = (x - cx) / r, (y - cy) / r, r < 32
    else:
        r = np.maximum(np.hypot(x - 16, y - 16), .1)
        nx, ny, on = (x - 16) / r, (y - 16) / r, r < 15.9
    ph = r / 4 * 2 * np.pi
    slope = np.sin(ph) * (nx * .55 + ny * 1.0)                      # 山の左上が明るく、右下が影
    t.tone += np.where(on, slope * .15 - (np.cos(ph) > .55) * .10 + (np.cos(ph) < -.7) * .035, 0)
    return t


def tobi_tex():
    t = Tex(32, 32, 'mikage', seed=90, tone=.55, steps=14)
    n = t.noise(12, 11, 1) + t.noise(6, 5, 2) * .5
    t.tone += n * .05
    t.relief(np.round(n * 2) / 2, .05)
    for _ in range(2):
        walk(t, *t.inner(8), n=8, v=-.10)
    moss(t, .16)
    return t


def tobi(seed):
    """飛び石: 上が平らで角の落ちた自然石"""
    r = np.random.default_rng(seed)
    n = 11
    a = np.sort((np.arange(n) + r.uniform(-.28, .28, n)) / n * 2 * np.pi)
    R = 6.2 + np.array([r.uniform(-.7, .7) for _ in a]) + .7 * np.cos(a * 2 + r.uniform(0, 6))
    m = Mesh({'t': P + 'tobiishi', 'particle': P + 'tobiishi'})
    ring = lambda k, y: [(8 + np.cos(q) * R[i] * k, y, 8 + np.sin(q) * R[i] * k) for i, q in enumerate(a)]
    lo, hi, top = ring(1.0, 0), ring(1.0, 1.3), ring(.88, 2.2)
    for i in range(n):
        j = (i + 1) % n
        N = [np.array([np.cos(a[k]), 0, np.sin(a[k])]) for k in (i, j)]
        w = np.hypot(lo[i][0] - lo[j][0], lo[i][2] - lo[j][2])
        u0 = i * 1.3 % 11
        q = [(*hi[j], u0, 8), (*lo[j], u0, 9.4), (*lo[i], u0 + w, 9.4), (*hi[i], u0 + w, 8)]
        m.quad(q, 't', normals=[N[1], N[1], N[0], N[0]])
        U = [(p[0], p[1], p[2], p[0], p[2]) for p in (top[j], hi[j], hi[i], top[i])]
        s = [k * .7 + np.array([0, .75, 0]) for k in N]
        m.quad(U, 't', normals=[s[1], s[1], s[0], s[0]])
    m.quad([(p[0], p[1], p[2], p[0], p[2]) for p in top][::-1], 't')
    return m


# ---- 登録 ------------------------------------------------------------------------------
def build(o):
    def save(n, f, k=3):
        r = []
        for i in range(k):
            f(i).save(f'{P}{n}_{i}')
            r.append(f'{P}{n}_{i}')
        return r

    def cubes(id, texs, side=None, bottom=None):
        return [o.model(f'{P}{id}_{i}', 'minecraft:block/cube_bottom_top', {'top': t, 'side': side or t, 'bottom': bottom or side or t}) for i, t in enumerate(texs)]
    # 畳
    tatami_side().save(P + 'tatami_side')
    straw = dict(tool='hoe', sound='straw', hardness=.8, map='grass', fire=[30, 40], fuel=150)
    for id, ja, en, h, use in (('tatami', '畳', 'Tatami Mat', True, '2枚続けて置くと1畳になり、縁(へり)がつながる。しゃがんで置くと半畳'), ('tatami_ryukyu', '琉球畳', 'Borderless Tatami', False, '縁のない半畳。向きを交互にして市松に敷く')):
        o.block(id, ja, en, 'tatami' if h else 'facing', use=use, mates='itanoma engawa_ita', states=('facing part(single=半畳 head=facing の側 foot=手前) waterlogged' if h else 'facing(畳の目の向き) waterlogged'), **straw)
        q = {}
        for part in (('single', 'head', 'foot') if h else ('single',)):
            for f in Y:
                turn = f in ('east', 'west')
                ms = []
                for i in range(2):
                    n = f'{id}_{part}{"_yoko" if turn else ""}_{i}'
                    if n not in o.done:
                        o.done.add(n)
                        tatami_tex(part, i, turn, h).save(P + n)
                        cubes(n, [P + n], P + 'tatami_side')
                    ms.append(v(f'{P}{n}_0', Y[f]))
                q[f'facing={f}' + (f',part={part}' if h else '')] = ms
        o.variants(id, q)
        o.item(id, f'{P}{id}_single_0_0')
    o.shaped('tatami', 4, ['DDD', 'WWW', 'WWW'], D='minecraft:blue_dye', W='minecraft:wheat')
    o.shaped('tatami_ryukyu', 4, ['WWW', 'WWW'], W='minecraft:wheat')
    # 板間
    wood = dict(tool='axe', sound='wood', hardness=1.8, map='brown', fire=[5, 20], fuel=300)
    a = save('itanoma', itanoma_tex)
    b = save('itanoma_yoko', lambda i: transpose(itanoma_tex(i)))
    o.block('itanoma', '板間', 'Polished Floorboards', 'axis', use='道場・屋敷・城の床。磨かれた幅広の板', mates='engawa_ita tatami', states='axis(x z 板の走る向き)', tags=['minecraft:planks'], **wood)
    q = {}
    for ax, tx in (('x', a), ('z', b)):
        for i in range(3):
            m = o.model(f'{P}itanoma_{ax}_{i}', 'minecraft:block/cube_bottom_top', {'top': tx[i], 'side': a[i], 'bottom': tx[i]})
            q.setdefault(f'axis={ax}', []).append(v(m))
    o.variants('itanoma', q)
    o.item('itanoma', P + 'itanoma_z_0')
    o.shaped('itanoma', 8, ['PPP', 'PHP', 'PPP'], P='#minecraft:planks', H='minecraft:honeycomb')
    o.shaped('itanoma', 4, ['PP', 'PP'], P='engawa_ita', name='itanoma_engawa')
    o.block('itanoma_stairs', '板間の階段', 'Polished Floorboard Stairs', 'stairs', use='上がり框・段', mates='itanoma', states='バニラと同じ', tags=['minecraft:wooden_stairs'], **wood)
    o.stairs('itanoma_stairs', a[0])
    o.cut('itanoma_stairs', 1, 'itanoma')
    # 石の床
    st = dict(sound='stone', hardness=1.6, resistance=6, needs_tool=True, map='stone')
    for id, ja, en, f, use, mates in (('ishidatami', '石畳', 'Flagstone Paving', ishidatami_tex, '里の大通り・坂道・中庭', 'ishidatami_koke tamajari'),
                                      ('ishidatami_koke', '苔むした石畳', 'Mossy Flagstone Paving', lambda i: ishidatami_tex(i, .30), '山の社・水辺・古い里', 'ishidatami'),
                                      ('shikiishi', '敷石', 'Dressed Stone Paving', shikiishi_tex, '参道・城・橋詰めの、切石の道', 'ishidatami ishigaki_kirikomi')):
        t = save(id, f, 4)
        o.block(id, ja, en, 'cube', use=use, mates=mates, states='—', **st)
        m = o.cube(id, t)
        for sfx, kind, j, e in (('_stairs', 'stairs', 'の石段', ' Stairs'), ('_slab', 'slab', 'の半ブロック', ' Slab')):
            o.block(id + sfx, ja + j, en + e, kind, use='坂の石段' if kind == 'stairs' else '縁石・浅い段', mates=id, states='バニラと同じ', tags=['minecraft:' + ('stairs' if kind == 'stairs' else 'slabs')], **st)
            o.cut(id + sfx, 2 if kind == 'slab' else 1, id)
        o.stairs(id + '_stairs', t[0])
        o.slab(id + '_slab', t[0], m[0])
    o.shaped('ishidatami', 8, ['CSC', 'SCS', 'CSC'], C='#minecraft:stone_crafting_materials', S='minecraft:stone')
    o.shapeless('ishidatami_koke', 1, ['ishidatami', 'minecraft:vine'], name='ishidatami_koke_vine')
    o.shapeless('ishidatami_koke', 1, ['ishidatami', 'minecraft:moss_block'], name='ishidatami_koke_moss')
    o.shaped('shikiishi', 4, ['SS', 'SS'], S='minecraft:polished_andesite')
    o.cut('shikiishi', 1, 'minecraft:andesite')
    o.cut('shikiishi', 1, 'minecraft:stone', name='shikiishi_from_stone')
    # 玉砂利・砂
    gr = dict(tool='shovel', sound='gravel', hardness=.6)
    o.block('tamajari', '玉砂利', 'River Pebbles', 'cube', map='gray', use='屋敷の庭・参道の脇・枯山水の縁', mates='tobiishi ishidatami shirasuna', states='—', **gr)
    o.cube('tamajari', save('tamajari', jari_tex, 4))
    o.shaped('tamajari', 4, ['GC', 'CG'], G='minecraft:gravel', C='minecraft:clay_ball')
    # 飛び石
    tobi_tex().save(P + 'tobiishi')
    q = []
    for i, s in enumerate((3, 8, 14)):
        o.put(_path(f'{P}tobiishi_{i}'), tobi(s).json(), True)
        q += [v(f'{P}tobiishi_{i}', y) for y in (0, 90, 180, 270)]
    o.block('tobiishi', '飛び石', 'Stepping Stone', 'shaped', open=True, floor=True, boxes=[[2, 0, 2, 14, 2.2, 14]], use='庭・水辺に点々と置く。地面の上に載せる', mates='tamajari shirasuna', states='waterlogged', **{**st, 'hardness': 1.0, 'needs_tool': False})
    o.variants('tobiishi', {'': q})
    o.item('tobiishi', P + 'tobiishi_0', {'gui': {'rotation': [40, 225, 0], 'translation': [0, 3.4, 0], 'scale': [.82, .82, .82]}})
    o.cut('tobiishi', 4, 'minecraft:stone')
    o.shaped('tobiishi', 6, ['SSS'], S='#minecraft:stone_crafting_materials')
    # 土の道
    michi_side().save(P + 'michi_side')
    o.block('michi_tsuchi', '土の道', 'Packed Earth Road', 'shaped', open=True, boxes=[[0, 0, 0, 16, 15, 16]], map='dirt', use='里の通り・街道・畑の間。草も木も生えない。少し低い', mates='ishidatami tamajari', states='waterlogged', **{**gr, 'sound': 'mud'})
    ms = []
    for i, t in enumerate(save('michi', michi_tex, 4)):
        n = f'{P}michi_tsuchi_{i}'
        if not i:
            o.put(_path(n), {'parent': 'minecraft:block/block', 'textures': {'top': t, 'side': P + 'michi_side', 'particle': P + 'michi_side'}, 'elements': [{'from': [0, 0, 0], 'to': [16, 15, 16], 'faces': {
                'up': {'texture': '#top', 'uv': [0, 0, 16, 16]}, 'down': {'texture': '#side', 'cullface': 'down'}, **{f: {'texture': '#side', 'uv': [0, 1, 16, 16], 'cullface': f} for f in Y}}}]}, True)
        else:
            o.model(n, P + 'michi_tsuchi_0', {'top': t})
        ms.append(v(n))
    o.variants('michi_tsuchi', {'': ms})
    o.item('michi_tsuchi', P + 'michi_tsuchi_0')
    o.shaped('michi_tsuchi', 6, ['DDD', 'GDG'], D='minecraft:dirt', G='minecraft:gravel')
    # 白砂
    sd = dict(tool='shovel', sound='sand', hardness=.5, map='quartz')
    sm = 'shirasuna_suji shirasuna_magari shirasuna_wa tamajari'
    o.block('shirasuna', '白砂', 'White Garden Sand', 'cube', use='枯山水・屋敷の庭', mates=sm, states='—', **sd)
    s = save('shirasuna', suna, 3)
    o.cube('shirasuna', s)
    o.shaped('shirasuna', 8, ['SSS', 'SDS', 'SSS'], S='#minecraft:sand', D='minecraft:white_dye')
    o.block('shirasuna_suji', '白砂の砂紋（筋）', 'Raked White Sand', 'axis', use='まっすぐな砂紋。続けると筋がつながる', mates=sm, states='axis(x z 筋の走る向き)', **sd)
    q = {}
    for ax in 'xz':
        for i in range(3):
            n = f'{P}shirasuna_suji_{ax}_{i}'
            suna(i, 'suji', ax).save(n)
            q.setdefault('axis=' + ax, []).append(v(cubes(f'suji_{ax}_{i}', [n], s[0])[0]))
    o.variants('shirasuna_suji', q)
    o.item('shirasuna_suji', P + 'suji_x_0_0')
    o.block('shirasuna_magari', '白砂の砂紋（曲がり）', 'Curved Raked Sand', 'corner', use='四隅の1つを中心に曲がる砂紋。4枚で輪、筋どうしの角にも', mates=sm, states='facing(中心の角: north=北西 east=北東 south=南東 west=南西) waterlogged', **sd)
    q = {}
    for f in Y:
        n = f'{P}shirasuna_magari_{f}'
        suna(0, 'magari', f).save(n)
        q['facing=' + f] = v(cubes(f'magari_{f}', [n], s[0])[0])
    o.variants('shirasuna_magari', q)
    o.item('shirasuna_magari', P + 'magari_south_0')
    o.block('shirasuna_wa', '白砂の砂紋（輪）', 'Ringed Raked Sand', 'cube', use='石や木を囲む輪。上に石を置く', mates=sm, states='—', **sd)
    o.cube('shirasuna_wa', [suna(0, 'wa').save(P + 'shirasuna_wa') and P + 'shirasuna_wa'], None)
    for id in ('shirasuna_suji', 'shirasuna_magari', 'shirasuna_wa'):
        o.cut(id, 1, 'shirasuna')
        o.shapeless('shirasuna', 1, [id], name='shirasuna_from_' + id[10:])

