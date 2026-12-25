#!/usr/bin/env python3
"""人型の敵の職能データ・落とし物・名前・卵の絵を書き出す。強さや術の組を変える時は、ここを直して流し直す。

    python3 tools/data/npc.py [卵の一覧.png]

職能(data/ninkai/ninkai/npc/<id>.json)の項目は entity/ShinobiProfile。攻めの型の名は entity/Patterns と combat/clash/Pattern。
数は [基準, 1レベルごとの伸び] か [下, 上]。まだ無いアイテムや術の名を書いておいてよい（ある物だけが使われる）。
"""
import json
import pathlib
import sys

import numpy as np
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / 'src/main/resources'
DATA = RES / 'data/ninkai'


def J(path, x):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(x, ensure_ascii=False, indent=1) + '\n')


def T(s, level=1, weight=2, *rng):
    d = {'id': 'ninkai:' + s, 'level': level, 'weight': weight}
    if rng:
        d['range'] = list(rng)
    return d


def tool(i, weight=2, fan=(1, 1), level=1):
    return {'id': 'ninkai:' + i, 'weight': weight, 'fan': list(fan), 'level': level}


def W(weight, *items):
    return {'items': [i if ':' in i else 'ninkai:' + i for i in items], 'weight': weight}


GOGYOU = [  # 術者が生まれ持つ系統の術。中距離で映える物を多めに
    T('katon/hibana', 1, 1, 0, 6), T('katon/hitsubame', 1, 4), T('katon/guren_ohdama', 14, 3), T('katon/kaijinbaku', 18, 2), T('katon/shakunetsu_ibuki', 20, 2, 3, 9),
    T('raiton/seiden', 1, 1, 0, 5), T('raiton/raishin', 1, 4), T('raiton/raiyari', 14, 3), T('raiton/rensarai', 20, 2),
    T('futon/kuudan', 1, 2, 3, 15), T('futon/kamaitachi', 1, 4), T('futon/senpuujin', 14, 3), T('futon/daitoppuu', 20, 2, 3, 12),
    T('doton/ishitsubute', 1, 4), T('doton/tsuchikabe', 5, 1, 6, 14), T('doton/iwayari', 14, 3), T('doton/doronuma', 20, 1),
    T('suiton/suidan', 1, 4), T('suiton/suijin', 5, 4), T('suiton/kirigakushi', 10, 1), T('suiton/suiroushu', 22, 1),
]
KAGE = [T('eiton/kagenui', 1, 2), T('eiton/kagebunshin', 15, 1), T('eiton/kage_shibari', 10, 2), T('eiton/yamihari', 1, 3)]

NPC = {
    'kokujou_shitappa': dict(
        faction='kokujou', role='grunt', build='nami',
        body=dict(level=[1, 18], health=[18, 1.5], damage=[2.82, 0.144], speed=0.300),
        arms=dict(rank='genin', pace=1.0, patterns=['ton_ton', 'ton_machi', 'hitotsuki'],
                  weapons=[W(3, 'kunai'), W(2, 'ninjatou', 'minecraft:iron_sword'), W(1, 'kodachi', 'kunai')],
                  tools=[tool('kunai', 3), tool('shuriken', 3), tool('shuriken', 2, (2, 3), 6)], throw_pause=[80, 170]),
        temper=dict(courage=0.45, guard=0.35, dodge=0.35, smoke=0.35, sight=22), signature='makibishi'),
    'kokujou_jutsushi': dict(
        faction='kokujou', role='caster', build='yase',
        body=dict(level=[4, 35], health=[16, 1.2], damage=[2.64, 0.135], speed=0.290),
        arms=dict(rank='genin', pace=1.1, patterns=['harai'], weapons=[W(1, 'minecraft:air')], tools=[tool('senbon', 2, (2, 3), 8), tool('kunai', 2)], throw_pause=[140, 240]),
        arts=dict(schools=['katon', 'raiton', 'futon', 'doton', 'suiton'], count=1, techniques=GOGYOU, sign=[5, 11], pause=[90, 150]),
        temper=dict(courage=0.4, guard=0.15, dodge=0.55, substitute=1, smoke=0.45, sight=26), signature='kasumi'),
    'kokujou_kage': dict(
        faction='kokujou', role='shadow', build='yase',
        body=dict(level=[8, 45], health=[17, 1.3], damage=[3.17, 0.162], speed=0.330),
        arms=dict(rank='chuunin', pace=0.9, patterns=['kasumi', 'kasumi_tsuki', 'samidare'],
                  weapons=[W(2, 'kodachi', 'kunai'), W(1, 'tekkoukagi', 'kunai')], tools=[tool('senbon', 3, (2, 4)), tool('kunai', 2, (1, 2)), tool('shuriken', 1, (3, 3), 15)], throw_pause=[70, 140]),
        arts=dict(schools=['eiton'], count=1, techniques=KAGE, sign=[4, 8], pause=[120, 220]),
        temper=dict(courage=0.6, guard=0.25, dodge=0.6, substitute=1, smoke=0.6, sight=28), signature='kagewatari'),
    'kokujou_gouriki': dict(
        faction='kokujou', role='brute', build='oo',
        body=dict(level=[8, 45], health=[30, 2.6], damage=[3.7, 0.18], armor=[4, 0.08], speed=0.275, scale=1.12, steady=0.6),
        arms=dict(rank='chuunin', pace=1.15, patterns=['iwa', 'iwa_gake', 'iwa_dume'], weapons=[W(1, 'minecraft:air')]),
        arts=dict(schools=['doton'], count=1, techniques=[T('doton/ganken', 1, 2, 2, 6), T('doton/ishitsubute', 1, 3, 5, 18), T('doton/iwayari', 16, 2), T('taijutsu/renga', 10, 2, 0, 4)],
                  sign=[7, 12], pause=[160, 260]),
        temper=dict(courage=0.85, guard=0.3, dodge=0.1, smoke=0.05, sight=22), signature='jiwari'),
    'kokujou_kumigashira': dict(
        faction='kokujou', role='captain', build='nami',
        body=dict(level=[12, 55], health=[56, 3.6], damage=[4.05, 0.18], armor=[6, 0.1], speed=0.315, scale=1.05, steady=0.4),
        arms=dict(rank='jounin', pace=0.95, patterns=['nawa_nai', 'nawa_tsuki', 'nawa_ashi', 'yuri'],
                  weapons=[W(2, 'katana', 'ninjatou', 'minecraft:iron_sword'), W(1, 'kusarigama', 'ninjatou', 'minecraft:iron_sword')],
                  tools=[tool('kunai', 2, (1, 3)), tool('shuriken', 2, (3, 5))], throw_pause=[90, 160]),
        arts=dict(schools=['katon', 'raiton', 'futon', 'doton', 'suiton'], count=2, techniques=GOGYOU, sign=[4, 8], pause=[110, 180]),
        temper=dict(courage=1, guard=0.5, dodge=0.45, substitute=2, smoke=0.3, sight=30), signature='kuronawa'),
    'kikoku_yatou': dict(
        faction='kikoku', role='grunt', build='nami',
        body=dict(level=[1, 25], health=[22, 1.8], damage=[3.17, 0.162], armor=[1, 0.05], speed=0.295),
        arms=dict(rank='genin', pace=1.05, patterns=['ara', 'ara_uchi', 'futatsu'], weapons=[W(3, 'katana', 'minecraft:iron_sword'), W(2, 'minecraft:iron_axe'), W(1, 'naginata', 'minecraft:iron_sword')],
                  tools=[tool('kunai', 1)], throw_pause=[180, 320]),
        temper=dict(courage=0.6, guard=0.25, dodge=0.15, smoke=0.0, sight=20), signature='sunakake'),
    'kikoku_kanabou': dict(
        faction='kikoku', role='brute', build='oo',
        body=dict(level=[8, 45], health=[38, 3.0], damage=[4.4, 0.216], armor=[6, 0.1], speed=0.262, scale=1.2, steady=0.8),
        arms=dict(rank='genin', pace=1.2, patterns=['fune', 'fune_oroshi'], weapons=[W(1, 'kanasaibou', 'minecraft:mace')]),
        temper=dict(courage=0.95, guard=0.15, dodge=0.0, smoke=0.0, sight=20), signature='oomawashi'),
    'kikoku_yumi': dict(
        faction='kikoku', role='archer', build='yase',
        body=dict(level=[3, 35], health=[16, 1.3], damage=[2.99, 0.144], speed=0.300),
        arms=dict(rank='genin', pace=1.1, patterns=['harai'], weapons=[W(1, 'minecraft:bow')], throw_pause=[50, 95]),
        temper=dict(courage=0.4, guard=0.05, dodge=0.5, smoke=0.0, sight=32), signature='kyokusha'),
    'kikoku_taishou': dict(
        faction='kikoku', role='captain', build='oo',
        body=dict(level=[15, 60], health=[78, 4.6], damage=[4.58, 0.216], armor=[10, 0.1], speed=0.290, scale=1.18, steady=0.9),
        arms=dict(rank='jounin', pace=1.08, patterns=['oodaiko', 'oodaiko_harai', 'oodaiko_tsukami'], weapons=[W(2, 'oodachi', 'katana', 'minecraft:iron_sword'), W(1, 'kanasaibou', 'minecraft:mace')]),
        temper=dict(courage=1, guard=0.35, dodge=0.05, smoke=0.0, sight=28), signature='toki'),
}

# ---------------------------------------------------------------- 名前
NAMES = {
    'kokujou_shitappa': ('黒縄の下っ端', 'Black Rope Footman'), 'kokujou_jutsushi': ('黒縄の術者', 'Black Rope Signweaver'), 'kokujou_kage': ('黒縄の影走り', 'Black Rope Shadowrunner'),
    'kokujou_gouriki': ('黒縄の剛力', 'Black Rope Strongarm'), 'kokujou_kumigashira': ('黒縄の組頭', 'Black Rope Bandleader'),
    'kikoku_yatou': ('鬼哭の野盗', 'Kikoku Marauder'), 'kikoku_kanabou': ('鬼哭の金棒', 'Kikoku Ironclub'), 'kikoku_yumi': ('鬼哭の弓手', 'Kikoku Bowman'), 'kikoku_taishou': ('鬼哭の大将', 'Kikoku Warlord'),
}
CHIEFS = {
    'kokujou_kumigashira': [('縄手の弥十', 'Yajuu of the Rope'), ('薄氷の銀次', 'Thin-Ice Ginji'), ('夜鳴きの佐門', 'Night-Crying Samon'), ('朽葉のお兼', 'Okane Deadleaf'),
                            ('煤払いの又七', 'Sootsweep Matashichi'), ('逆さ松の源蔵', 'Genzou Upturned Pine'), ('錆月のお峰', 'Omine Rustmoon'), ('一つ結びの辰', 'Tatsu One-Knot')],
    'kikoku_taishou': [('岩噛みの権藤', 'Gondou Rockbiter'), ('赤錆の玄蕃', 'Genba Red-Rust'), ('地鳴りの鉄山', 'Tetsuzan the Rumble'), ('四つ腕の熊井', 'Four-Arm Kumai'),
                       ('鐘割りの多聞', 'Tamon Bellbreaker'), ('枯れ谷の雷電', 'Raiden of Dry Valley'), ('百貫の仁王丸', 'Hundredweight Niomaru'), ('火の見の荒太', 'Arata Firewatch')],
}


# ---------------------------------------------------------------- 落とし物


def item(i, weight=1, n=None, *fn):
    e = {'type': 'minecraft:item', 'name': i if ':' in i else 'ninkai:' + i, 'weight': weight}
    f = list(fn)
    if n:
        f.insert(0, {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': n[0], 'max': n[1]}})
    if f:
        e['functions'] = f
    return e


def pool(entries, chance=None, player=True, rolls=1, luck=0.0):
    p = {'rolls': rolls, 'entries': entries, 'conditions': []}
    if player:
        p['conditions'].append({'condition': 'minecraft:killed_by_player'})
    if chance is not None and chance < 1:
        p['conditions'].append({'condition': 'minecraft:random_chance_with_enchanted_bonus', 'enchantment': 'minecraft:looting', 'unenchanted_chance': chance,
                                'enchanted_chance': {'type': 'minecraft:linear', 'base': min(1, chance * 1.25), 'per_level_above_first': round(chance * 0.25, 3)}})
    if not p['conditions']:
        del p['conditions']
    return p


def scroll(schools, lo, hi, chance, torn=2, whole=1):
    f = {'function': 'ninkai:random_jutsu', 'min': lo, 'max': hi}
    if schools:
        f['schools'] = schools
    return pool([item('yabure_makimono', torn, None, dict(f, torn=1.0)), item('jutsu_makimono', whole, None, f)], chance)


GO = ['katon', 'raiton', 'futon', 'doton', 'suiton']
LOOT = {
    'kokujou_shitappa': [pool([item('mon', 1, (3, 12))], 0.6), pool([item('kunai', 3, (1, 3)), item('shuriken', 3, (1, 4)), item('makibishi', 2, (1, 2)), item('kemuridama', 1)], 0.55), scroll(None, 'e', 'd', 0.05)],
    'kokujou_jutsushi': [pool([item('mon', 1, (6, 20))], 0.7), pool([item('washi', 3, (1, 3)), item('sumi', 2), item('hyourougan', 1), item('hakushi_makimono', 1)], 0.5), scroll(GO, 'e', 'b', 0.22)],
    'kokujou_kage': [pool([item('mon', 1, (8, 24))], 0.7), pool([item('senbon', 3, (2, 5)), item('kemuridama', 3, (1, 2)), item('kinuito', 1, (1, 2))], 0.6), scroll(['eiton'], 'e', 'b', 0.2)],
    'kokujou_gouriki': [pool([item('mon', 1, (8, 24))], 0.7), pool([item('aranawa', 3, (1, 2)), item('onigiri', 2, (1, 2)), item('nurigusuri', 1), item('minecraft:iron_ingot', 1)], 0.55), scroll(['taijutsu', 'doton'], 'e', 'b', 0.2)],
    'kokujou_kumigashira': [pool([item('mon', 1, (40, 110))]), pool([item('tamahagane', 2, (1, 2)), item('bakufu', 2, (1, 3)), item('hyourougan', 2, (1, 2)), item('kaginawa', 1)]), pool([item('migawari_fuda', 1)], 0.3),
                            scroll(['ninpo'] + GO, 'd', 'a', 0.6, 1, 2)],
    'kikoku_yatou': [pool([item('mon', 1, (4, 16))], 0.65), pool([item('minecraft:bread', 3, (1, 2)), item('minecraft:leather', 2, (1, 2)), item('minecraft:iron_nugget', 2, (2, 6)), item('amazake', 1)], 0.5), scroll(['saton', 'taijutsu'], 'e', 'd', 0.05)],
    'kikoku_kanabou': [pool([item('mon', 1, (10, 28))], 0.75), pool([item('minecraft:iron_ingot', 3, (1, 2)), item('satetsu', 2, (1, 3)), item('minecraft:cooked_beef', 2, (1, 2))], 0.6), scroll(['taijutsu', 'saton'], 'e', 'b', 0.14)],
    'kikoku_yumi': [pool([item('mon', 1, (5, 18))], 0.65), pool([item('minecraft:arrow', 1, (2, 7))], 0.8), scroll(['saton'], 'e', 'c', 0.09)],
    'kikoku_taishou': [pool([item('mon', 1, (50, 140))]), pool([item('tamahagane', 3, (1, 3)), item('minecraft:gold_ingot', 2, (1, 3)), item('kitsukegusuri', 1)]), scroll(['saton', 'taijutsu'], 'd', 'a', 0.6, 1, 2)],
}


def known(name):
    ns, i = name.split(':')
    return ns == 'minecraft' or (RES / f'assets/ninkai/models/item/{i}.json').exists()


def loot(pools):
    out = []
    for p in pools:
        p = dict(p, entries=[e for e in p['entries'] if known(e['name'])])
        if p['entries']:
            out.append(p)
    return {'type': 'minecraft:entity', 'pools': out}


# ---------------------------------------------------------------- 卵の絵: 頭巾をかぶった卵。隙間から目がのぞく
def egg(cloth, eye, deco, skin=(0xC9, 0x95, 0x6B), seed=0):
    rng = np.random.default_rng(seed)
    n = 32
    im = np.zeros((n, n, 4), np.uint8)
    c = np.array(cloth, float)
    tones = [np.clip(c * k + b, 0, 255) for k, b in ((0.42, 0), (0.68, 0), (1.0, 0), (1.25, 14), (1.45, 34))]

    def rad(y):  # 卵形の半幅
        u = (y - 4) / 25
        return 0 if u < 0 or u > 1 else 10.6 * np.sin(np.pi * u ** 0.78) ** 0.56

    def put(x, y, col):
        if 0 <= x < n and 0 <= y < n:
            im[y, x] = (*[int(v) for v in col], 255)
    for y in range(n):
        r = rad(y + .5)
        for x in range(n):
            d = abs(x + .5 - 16)
            if d > r:
                continue
            nx, ny = (x + .5 - 16) / 11, (y + .5 - 17) / 13
            l = 0.62 - 0.55 * nx - 0.6 * ny - 0.35 * (nx * nx + ny * ny)
            fold = 0.20 * np.sin((x * 0.9 + y * 1.5) * 0.62) * (y > 17) + 0.13 * np.sin((x - y) * 0.7) * (y < 11)
            k = int(np.clip((l + fold) * 4.2 + (((x + y) & 1) - .5) * .35, 0, 4))
            put(x, y, tones[k])
    # 目の隙間
    sk = np.array(skin, float)
    for y in range(12, 17):
        for x in range(n):
            if abs(x + .5 - 16) < rad(y + .5) - 2.2 - (y in (12, 16)) * 1.6:
                put(x, y, sk * (0.62 if y == 12 else 1.0 if x < 18 else 0.82))
    for x0 in (11, 18):
        for dx in range(3):
            put(x0 + dx, 13, (0x18, 0x12, 0x14))
        put(x0 + (1 if x0 < 16 else 0), 14, eye)
        put(x0 + (2 if x0 < 16 else 1), 14, (0x18, 0x12, 0x14))
        put(x0 + (0 if x0 < 16 else 2), 14, (0xEE, 0xE6, 0xD6))
    # 眉のしわ
    put(15, 13, sk * 0.6), put(16, 13, sk * 0.6)
    deco(put, tones, rad, rng)
    # 縁
    a = im[..., 3] > 0
    edge = a & ~(np.roll(a, 1, 0) & np.roll(a, -1, 0) & np.roll(a, 1, 1) & np.roll(a, -1, 1))
    im[edge, :3] = (im[edge, :3] * 0.42).astype(np.uint8)
    return Image.fromarray(im)


def rope(y, cols=((0x1A, 0x16, 0x18), (0x4C, 0x42, 0x44), (0x86, 0x78, 0x70))):
    def f(put, tones, rad, rng):
        for x in range(32):
            for j in range(3):
                if abs(x + .5 - 16) < rad(y + j + .5) + .4:
                    put(x, y + j, cols[[0, 2, 1, 1][(x + j) % 4]])
    return f


def both(*fs):
    def f(*a):
        for g in fs:
            g(*a)
    return f


def dots(cells, *cols):
    def f(put, tones, rad, rng):
        for x, y, i in cells:
            put(x, y, cols[i])
    return f


def grid(x0, y0, rows, **cols):
    cells = [(x0 + i, y0 + j, ch) for j, r in enumerate(rows) for i, ch in enumerate(r) if ch != '.']

    def f(put, tones, rad, rng):
        for x, y, ch in cells:
            put(x, y, cols[ch])
    return f


KIN, KIN2, KIN3 = (0xE8, 0xC0, 0x62), (0xB0, 0x82, 0x34), (0x6A, 0x48, 0x1C)
HONE, HONE2, HONE3 = (0xEE, 0xE2, 0xC4), (0xBC, 0xA8, 0x82), (0x74, 0x62, 0x48)
SHU, SHU2, SHU3 = (0xD8, 0x42, 0x2E), (0x9A, 0x26, 0x1C), (0x5A, 0x14, 0x12)
FE, FE2, FE3 = (0xB4, 0xBC, 0xC6), (0x76, 0x80, 0x8C), (0x3C, 0x44, 0x50)
horns = both(grid(7, 1, ['a....', 'ab...', 'abb..', '.abc.', '.bbcc', '..bcc'], a=HONE, b=HONE2, c=HONE3), grid(20, 1, ['....a', '...ab', '..abc', '.abc.', 'abbc.', 'abc..'], a=HONE, b=HONE2, c=HONE3))
hachigane = lambda put, tones, rad, rng: [put(x, y, (FE if (x < 15 and y < 9) else FE2) if (x + y) % 9 else FE3) for y in range(8, 12) for x in range(10, 22) if abs(x + .5 - 16) < rad(y + .5)]
seal = grid(13, 19, ['rrrrrr', 'rwrrwr', 'rrwwrr', 'rwrrwr', 'rrrrrr'], r=SHU, w=HONE)
smoke = lambda put, tones, rad, rng: [put(x, y, [(0x6A, 0x56, 0x92), (0x3E, 0x30, 0x5C), (0x22, 0x1A, 0x34)][int(rng.integers(3))]) for y in range(23, 30) for x in range(4, 28) if abs(x + .5 - 16) < rad(y + .5) and np.sin(x * .8) * 2.2 + 24.5 < y]
topknot = grid(13, 0, ['..bb..', '.bccb.', '.rrrr.', '.bccb.'], b=(0x1A, 0x16, 0x1A), c=(0x44, 0x3A, 0x3E), r=SHU)
tachi = grid(22, 14, ['....ab', '...ab.', '..ab..', '.ab...', 'cc....', 'dc....'], a=(0xF2, 0xF6, 0xFA), b=FE2, c=KIN, d=KIN3)
EGGS = {
    'kokujou_shitappa': egg((0x34, 0x31, 0x3C), (0xB8, 0x32, 0x28), rope(20), seed=1),
    'kokujou_jutsushi': egg((0x34, 0x31, 0x3C), (0xD8, 0x9A, 0x30), both(seal, rope(8)), seed=2),
    'kokujou_kage': egg((0x26, 0x23, 0x30), (0xA0, 0x7C, 0xE0), both(smoke, rope(18)), skin=(0x8E, 0x74, 0x68), seed=3),
    'kokujou_gouriki': egg((0x3C, 0x37, 0x42), (0xB8, 0x32, 0x28), both(hachigane, rope(19), rope(23)), skin=(0xA8, 0x74, 0x50), seed=4),
    'kokujou_kumigashira': egg((0x2C, 0x28, 0x32), (0xE0, 0x3A, 0x28), both(topknot, rope(20, ((0x5A, 0x14, 0x12), (0x9A, 0x26, 0x1C), (0xE0, 0x5A, 0x40))), grid(14, 8, ['.kk.', 'kKKk', '.kk.'], k=KIN2, K=KIN)), seed=5),
    'kikoku_yatou': egg((0x86, 0x58, 0x34), (0x4A, 0x32, 0x20), both(grid(8, 20, ['bbbbb', 'bcccb', 'bcbcb', 'bbbbb'], b=(0x5A, 0x3A, 0x22), c=(0xC2, 0x9A, 0x62)), grid(19, 11, ['r', 'r', 'r', 'r', 'r', 'r', 'r'], r=(0x9A, 0x50, 0x3C))), seed=6),
    'kikoku_kanabou': egg((0x8E, 0x34, 0x26), (0xE8, 0xB8, 0x30), both(horns, lambda put, tones, rad, rng: [put(x, y, FE if (x + y) % 2 else FE3) for y, x in ((20, 9), (20, 10), (20, 14), (20, 15), (20, 19), (20, 20), (24, 11), (24, 12), (24, 17), (24, 18), (21, 9), (21, 10), (21, 14), (21, 15), (21, 19), (21, 20), (25, 11), (25, 12), (25, 17), (25, 18))]), skin=(0xA8, 0x74, 0x50), seed=7),
    'kikoku_yumi': egg((0x72, 0x68, 0x3C), (0x5A, 0x7A, 0x3A), grid(20, 1, ['....ab', '...abb', '..abb.', '.abb..', '.cb...', 'c.....'], a=HONE, b=(0xB0, 0x44, 0x30), c=(0x6E, 0x50, 0x30)), seed=8),
    'kikoku_taishou': egg((0x9C, 0x2C, 0x20), (0xF0, 0xC0, 0x40), both(horns, grid(13, 5, ['..kk..', '.kKKk.', 'kKKKKk', '.kKKk.'], k=KIN2, K=KIN), lambda put, tones, rad, rng: [put(x, y, KIN if (y - 19) % 3 == 0 and x < 17 else KIN2 if (y - 19) % 3 == 0 else SHU2) for y in range(19, 27) for x in range(6, 26) if abs(x + .5 - 16) < rad(y + .5) and (y - 19) % 3 != 1]), skin=(0xA8, 0x74, 0x50), seed=9),
}


def main():
    for i, p in NPC.items():
        J(DATA / f'ninkai/npc/{i}.json', p)
        J(DATA / f'loot_table/entities/{i}.json', loot(LOOT[i]))
        tex = RES / f'assets/ninkai/textures/item/{i}_spawn_egg.png'
        EGGS[i].save(tex)
        J(RES / f'assets/ninkai/models/item/{i}_spawn_egg.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'ninkai:item/{i}_spawn_egg'}})
    for tag in ('hitogata', 'kimete_humanoid'):
        f = DATA / f'tags/entity_type/{tag}.json'
        d = json.loads(f.read_text())
        d['values'] = [v for v in d['values'] if v not in ['ninkai:' + i for i in NPC]] + ['ninkai:' + i for i in NPC]
        f.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n')
    for k, lang in enumerate(('ja_jp', 'en_us')):
        d = {'itemGroup.ninkai.ikimono': ('生き物', 'Ninkai: Creatures')[k]}
        for i, n in NAMES.items():
            d[f'entity.ninkai.{i}'] = n[k]
            d[f'item.ninkai.{i}_spawn_egg'] = (n[0] + 'のスポーンエッグ', n[1] + ' Spawn Egg')[k]
        for i, ns in CHIEFS.items():
            for j, n in enumerate(ns):
                d[f'people.ninkai.na.{i}.{j}'] = n[k]
        d.update({
            'people.ninkai.band.kokujou': ('黒縄衆・忍レベル %s', 'Black Rope Band - Shinobi Lv. %s')[k], 'people.ninkai.band.kikoku': ('鬼哭党・忍レベル %s', 'Kikoku Gang - Shinobi Lv. %s')[k],
            'people.ninkai.plate.kokujou': ('黒縄衆', 'Black Rope Band')[k], 'people.ninkai.plate.kikoku': ('鬼哭党', 'Kikoku Gang')[k],
        })
        f = ROOT / f'src/main/lang/{lang}/people.json'
        old = json.loads(f.read_text()) if f.exists() else {}
        J(f, {**{a: b for a, b in old.items() if a not in d}, **d})
    if len(sys.argv) > 1:
        sh = Image.new('RGBA', (9 * 136, 140), (0x8B, 0x8B, 0x8B, 255))
        for j, e in enumerate(EGGS.values()):
            b = e.resize((128, 128), 0)
            sh.paste(b, (j * 136 + 4, 6), b)
        sh.save(sys.argv[1])


if __name__ == '__main__':
    main()
