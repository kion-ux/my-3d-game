"""装備のデータ: models/item・レシピ・戦利品・タグ。data.py から呼ばれる（単独では動かさない）"""
import data as D
from data import IN, LEA, STR, inject, it, pool, shaped, write

IRON, CHAIN, GOLD, WOOL = 'minecraft:iron_ingot', 'minecraft:chain', 'minecraft:gold_ingot', '#minecraft:wool'
PARTS = ('head', 'chest', 'leg', 'foot')
SETS = {
    'shinobi': ('shinobi_hood', 'shinobi_top', 'shinobi_hakama', 'shinobi_tabi'),
    'kusari': ('kusari_hood', 'kusari_top', 'kusari_hakama', 'kusari_tabi'),
    'kurogane': ('kurogane_kabuto', 'kurogane_doumaru', 'kurogane_haidate', 'kurogane_suneate'),
    'jounin': ('jounin_hachigane', 'jounin_jinbaori', 'jounin_hakama', 'jounin_tabi'),
}
MEN = ('kitsune_men', 'oni_men', 'tengu_men', 'okina_men', 'hyottoko_men', 'karasu_men')
HAORI = ('haori_homura', 'haori_mio', 'haori_hayate', 'haori_ikazuchi', 'haori_iwao')
MEI = {'okibi': ('katana', 'minecraft:blaze_rod'), 'wasurejio': ('kodachi', 'minecraft:nautilus_shell'), 'nowaki': ('naginata', 'minecraft:breeze_rod'),
       'yukiokoshi': ('ninjatou', 'minecraft:lightning_rod'), 'yamanemuri': ('oodachi', 'minecraft:ancient_debris')}
KASA = ('amigasa', 'sandogasa', 'yamaoka_zukin', 'hachigane')
DYED = SETS['shinobi'] + SETS['kurogane']


def models():
    for n in sum(SETS.values(), ()):
        flat(n, n in DYED)
    for n in MEN + KASA:
        flat(n, head=False)
    for n in HAORI:
        flat(n)


def flat(n, dyed=False, head=True):
    layers = {'layer0': f'ninkai:item/{n}'}
    if dyed:
        layers['layer1'] = f'ninkai:item/{n}_ue'
    m = {'parent': 'item/generated', 'textures': layers}
    if not head:      # 頭の枠に入れると、バニラが品の絵を頭の上へ立てて描く。立体を着せているので消す
        m['display'] = {'head': {'scale': [0, 0, 0]}}
    write(f'{D.ASSETS}/models/item/{n}.json', m)


def smith(out, base, add, template, unlock):
    """鍛冶台: 元の品の付与と名を引き継いで打ち直す"""
    D._save(out, {'type': 'minecraft:smithing_transform', 'template': D._ing(template), 'base': D._ing(base), 'addition': D._ing(add), 'result': {'id': D.rid(out)}}, unlock)


def recipes():
    E = dict(cat='equipment')
    # 忍装束: 藍染めの布と羊毛。始めの一着
    shaped('shinobi_hood', 1, ['AAA', 'W W'], 'aizome', A='aizome', W=WOOL, **E)
    shaped('shinobi_top', 1, ['A A', 'WLW', 'AWA'], 'aizome', A='aizome', W=WOOL, L=LEA, **E)
    shaped('shinobi_hakama', 1, ['AWA', 'W W', 'A A'], 'aizome', A='aizome', W=WOOL, **E)
    shaped('shinobi_tabi', 1, ['A A', 'L L'], 'aizome', A='aizome', L=LEA, **E)
    # 鎖帷子装束: 鎖と革
    shaped('kusari_hood', 1, ['CIC', 'L L'], CHAIN, C=CHAIN, I=IRON, L=LEA, **E)
    shaped('kusari_top', 1, ['L L', 'CIC', 'CLC'], CHAIN, C=CHAIN, I=IRON, L=LEA, **E)
    shaped('kusari_hakama', 1, ['LCL', 'C C', 'L L'], CHAIN, C=CHAIN, L=LEA, **E)
    shaped('kusari_tabi', 1, ['C C', 'L L'], CHAIN, C=CHAIN, L=LEA, **E)
    # 黒鉄の胴丸: 玉鋼の札を絹の緒で威す
    shaped('kurogane_kabuto', 1, ['TGT', 'TKT'], 'tamahagane', T='tamahagane', G=GOLD, K='kinuito', **E)
    shaped('kurogane_doumaru', 1, ['T T', 'KTK', 'TTT'], 'tamahagane', T='tamahagane', K='kinuito', **E)
    shaped('kurogane_haidate', 1, ['TKT', 'T T', 'K K'], 'tamahagane', T='tamahagane', K='kinuito', **E)
    shaped('kurogane_suneate', 1, ['K K', 'T T'], 'tamahagane', T='tamahagane', K='kinuito', **E)
    # 上忍の陣羽織: 胴丸を気鋼で打ち直す。型の代わりに妖の証を置く
    for b, o in zip(SETS['kurogane'], SETS['jounin']):
        smith(o, b, 'kikou', 'youkai_no_akashi', 'kikou')
    # 面: 板を彫り、顔料を塗り、絹の紐を付ける。左右の材と真ん中の材で顔が決まる
    for n, side, mid, un in (('kitsune_men', 'minecraft:white_dye', 'shuniku', 'shuniku'), ('oni_men', 'shuniku', 'minecraft:bone', 'shuniku'), ('tengu_men', 'shuniku', 'minecraft:feather', 'shuniku'),
                             ('okina_men', 'minecraft:white_wool', 'minecraft:honeycomb', 'kinuito'), ('hyottoko_men', 'minecraft:pink_dye', 'aizome', 'aizome'), ('karasu_men', 'minecraft:feather', 'sumi', 'sumi')):
        shaped(n, 1, ['SMS', 'PPP', ' K '], un, S=side, M=mid, P='#minecraft:planks', K='kinuito', **E)
    # 属性の羽織: 絹と藍染めの布に、その系統の力を宿す物を織り込む
    for n, core in zip(HAORI, ('minecraft:blaze_powder', 'minecraft:prismarine_crystals', 'minecraft:phantom_membrane', 'minecraft:lightning_rod', 'minecraft:amethyst_shard')):
        shaped(n, 1, ['KCK', 'AYA', 'A A'], 'youkai_no_akashi', K='kinuito', C=core, A='aizome', Y='youkai_no_akashi', **E)
    # 銘のある得物: 気鋼の武器へ、その系統を宿す物を打ち込む
    for n, (b, core) in MEI.items():
        smith(n, b, core, 'youkai_no_akashi', 'youkai_no_akashi')
    W, B = 'minecraft:wheat', 'minecraft:bamboo'
    shaped('amigasa', 1, [' W ', 'WSW', 'W W'], W, W=W, S=STR, **E)
    shaped('sandogasa', 1, [' B ', 'WWW', 'ASA'], W, W=W, B=B, S=STR, A='aizome', **E)
    shaped('yamaoka_zukin', 1, ['WWW', 'WKW', ' W '], 'kinuito', W='minecraft:black_wool', K='kinuito', **E)
    shaped('hachigane', 1, ['III', 'WKW'], IRON, I=IRON, W=WOOL, K=STR, **E)


def worn(name, w=1, enchant=0.0):
    """使い古しの一着"""
    e = it(name, w=w)
    e['functions'] = [{'function': 'minecraft:set_damage', 'damage': {'type': 'minecraft:uniform', 'min': .35, 'max': .9}}]
    if enchant:
        e['functions'].append({'function': 'minecraft:enchant_randomly', 'options': '#minecraft:on_random_loot', 'conditions': [{'condition': 'minecraft:random_chance', 'chance': enchant}]})
    return e


def loot():
    S, K, G = SETS['shinobi'], SETS['kusari'], SETS['kurogane']
    inject('soubi_banya', ['ninkai:chests/banya'], [pool(.45, *[worn(n, 3) for n in S], *[worn(n, 4, .2) for n in K])])
    inject('soubi_mise', ['ninkai:chests/mise'], [pool(.30, *[worn(n, 3) for n in S])])
    inject('soubi_kura', ['ninkai:chests/kura'], [pool(.30, *[worn(n, 3, .35) for n in K], *[worn(n, 2, .5) for n in G])])
    C = 'minecraft:chests/'
    inject('soubi_vanilla', [C + n for n in ('village/village_armorer', 'pillager_outpost', 'simple_dungeon')], [pool(.25, *[worn(n, 3) for n in S], *[worn(n, 3, .3) for n in K])])
    inject('soubi_deep', [C + n for n in ('stronghold_corridor', 'ancient_city', 'woodland_mansion', 'bastion_treasure')], [pool(.30, *[worn(n, 3, .8) for n in G])])
    inject('soubi_men', ['ninkai:chests/mise', 'minecraft:chests/village/village_temple'], [pool(.30, *[it(n) for n in MEN])])
    inject('soubi_kasa', ['ninkai:chests/machiya', 'minecraft:chests/village/village_shepherd'], [pool(.16, *[it(n) for n in KASA])])

    inject('soubi_haori', ['ninkai:chests/kura'] + [C + n for n in ('ancient_city', 'end_city_treasure', 'bastion_treasure', 'stronghold_library')], [pool(.12, *[it(n) for n in HAORI])])
    inject('soubi_mei', [C + n for n in ('ancient_city', 'end_city_treasure', 'bastion_treasure')], [pool(.08, *[worn(n, 1, .8) for n in MEI])])


def tags():
    def tag(path, vals):
        write(f'{D.DATA}/{path}.json', {'values': [D.rid(v) for v in vals]})
    for i, p in enumerate(PARTS):
        tag(f'minecraft/tags/item/{p}_armor', [s[i] for s in SETS.values()])
    tag('minecraft/tags/item/dyeable', DYED)
    for n, s in SETS.items():
        tag(f'ninkai/tags/item/soubi/{n}', s)
    tag('ninkai/tags/item/men', MEN)
    tag('ninkai/tags/item/haori', HAORI)
    tag('ninkai/tags/item/meitou', MEI)
    write(f'{D.DATA}/ninkai/tags/item/kaburimono.json', {'values': ['#ninkai:men'] + [D.rid(v) for v in KASA]})
