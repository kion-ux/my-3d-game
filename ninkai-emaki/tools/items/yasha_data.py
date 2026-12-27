"""七忍夜叉の品のデータ（data.py から呼ばれる）: 果たし状の七つの姿・作り方・手に入る所、二度目からの褒美"""
from data import ASSETS, C, DATA, inject, it, pool, scroll, shaped, write
from yasha_art import HOSHI

DEEP = ('stronghold_corridor', 'stronghold_library', 'ancient_city', 'bastion_treasure', 'end_city_treasure', 'woodland_mansion', 'trial_chambers/reward_ominous_rare')


def models():
    # 値は client/yasha/YashaClient の述語（星の番号+1）/10
    write(f'{ASSETS}/models/item/hatashijou.json', {'parent': 'item/generated', 'textures': {'layer0': 'ninkai:item/hatashijou'},
                                                    'overrides': [{'predicate': {'ninkai:hoshi': (i + 1) / 10}, 'model': f'ninkai:item/hatashijou_{h}'} for i, h in enumerate(HOSHI)]})


def recipes():
    # 和紙に朱墨で名を書き、妖の証を二つ包む。どの星へ届くかは、手にした者で決まる
    shaped('hatashijou', 1, ['AWA', 'WSW', ' W '], 'youkai_no_akashi', A='youkai_no_akashi', W='washi', S='shuniku')


def loot():
    inject('hatashijou_deep', [C + t for t in DEEP], [pool(.10, it('hatashijou'))])
    # 二度目からの勝ち。人ごとに引く
    for y, schools in (('shinotsuki', 'suiton'), ('daishoubou', 'doton')):
        write(f'{DATA}/ninkai/loot_table/entities/yasha_{y}.json', {'type': 'minecraft:entity', 'pools': [
            pool(1, it('youkai_no_akashi', 2, 4)), pool(1, scroll(schools, 'b', 's', 3), scroll('', 'a', 's', 1)), pool(1, it('zenisashi', 1, 2)), pool(.35, it('kikou', 1, 2))]})
