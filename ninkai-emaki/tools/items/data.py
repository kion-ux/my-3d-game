"""アイテムのデータを書き出す: python3 tools/items/build.py data
2D の models/item、レシピ(+レシピ本の解放)、戦利品の追加、タグ。手で書くより間違えにくい物だけをここに置く。"""
import json
import os
import shutil

from crest import RANKS, SCHOOLS

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../..'))
ASSETS = f'{ROOT}/src/main/resources/assets/ninkai'
DATA = f'{ROOT}/src/main/resources/data'


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
        f.write('\n')


def rid(s):
    return s if ':' in s or s.startswith('#') else 'ninkai:' + s


# ------------------------------------------------------------ 2D のモデル
def models(names):
    for n in names:
        if n.startswith('makimono/') or n == 'jutsu_makimono':
            continue
        write(f'{ASSETS}/models/item/{n}.json', {'parent': 'item/generated', 'textures': {'layer0': f'ninkai:item/{n}'}})
    over = []
    for ri, r in enumerate(RANKS):
        for si, s in enumerate(SCHOOLS):
            k = f'{r}_{s}'
            write(f'{ASSETS}/models/item/makimono/{k}.json', {'parent': 'item/generated', 'textures': {'layer0': f'ninkai:item/makimono/{k}'}})
            # 番号 = 等級×系統の数+系統+1。client.item.MakimonoLook と揃える
            over.append({'predicate': {'ninkai:makimono': (ri * len(SCHOOLS) + si + 1) / 200}, 'model': f'ninkai:item/makimono/{k}'})
    write(f'{ASSETS}/models/item/jutsu_makimono.json', {'parent': 'item/generated', 'textures': {'layer0': 'ninkai:item/hakushi_makimono'}, 'overrides': over})


def gaitou_model():
    """外套は染めで絵が変わる。値は client/item/gaitou/GaitouClient の述語（番号/10）"""
    over = [{'predicate': {'ninkai:gaitou_color': (i + 1) / 10}, 'model': f'ninkai:item/yoiyami_no_gaitou_{c}'} for i, c in enumerate(GAITOU[1:])]
    write(f'{ASSETS}/models/item/yoiyami_no_gaitou.json', {'parent': 'item/generated', 'textures': {'layer0': 'ninkai:item/yoiyami_no_gaitou'}, 'overrides': over})


# item/gaitou/GaitouColor の並びと、染める時に使う染料
GAITOU = ('yoiyami', 'hi', 'tokiwa', 'karecha', 'shironeri')
GAITOU_DYE = ('black', 'red', 'green', 'brown', 'white')


# ------------------------------------------------------------ レシピ
MADE = []


def _ing(s):
    return {'tag': s[1:]} if s.startswith('#') else {'item': rid(s)}


def _save(name, r, unlock):
    write(f'{DATA}/ninkai/recipe/{name}.json', r)
    crit = {'type': 'has', 'items': unlock}
    write(f'{DATA}/ninkai/advancement/recipes/{name}.json', {
        'parent': 'minecraft:recipes/root',
        'criteria': {'has': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': rid(crit['items'])}]}},
                     'made': {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipe': f'ninkai:{name}'}}},
        'requirements': [['has', 'made']], 'rewards': {'recipes': [f'ninkai:{name}']}})
    MADE.append(name)


def shaped(out, n, rows, unlock, name=None, cat='misc', components=None, **key):
    _save(name or out, {'type': 'minecraft:crafting_shaped', 'category': cat, 'pattern': rows, 'key': {k: _ing(v) for k, v in key.items()},
                        'result': {'id': rid(out), 'count': n, **({'components': components} if components else {})}}, unlock)


def shapeless(out, n, items, unlock, name=None, cat='misc', components=None):
    _save(name or out, {'type': 'minecraft:crafting_shapeless', 'category': cat, 'ingredients': [_ing(i) for i in items],
                        'result': {'id': rid(out), 'count': n, **({'components': components} if components else {})}}, unlock)


def cook(kind, out, src, xp, time, name, unlock=None):
    _save(name, {'type': f'minecraft:{kind}', 'category': 'misc', 'ingredient': _ing(src), 'result': {'id': rid(out)}, 'experience': xp, 'cookingtime': time}, unlock or src)


IN, GN, ST, STR = 'minecraft:iron_nugget', 'minecraft:gold_nugget', 'minecraft:stick', 'minecraft:string'
LEA, PAP, BAM, CANE = 'minecraft:leather', 'minecraft:paper', 'minecraft:bamboo', 'minecraft:sugar_cane'


def recipes():
    # 素材
    shapeless('washi', 3, [BAM, BAM, BAM, CANE], BAM)
    shapeless('washi', 3, [CANE, CANE, CANE, BAM], CANE, 'washi_from_cane')
    shapeless('washi', 1, ['yabure_makimono'], 'yabure_makimono', 'washi_from_torn')
    cook('blasting', 'tamahagane', 'satetsu', .8, 300, 'tamahagane')
    cook('smelting', IN, 'satetsu', .1, 100, 'iron_nugget_from_satetsu')
    shapeless('kikou', 1, ['tamahagane', 'tamahagane', 'minecraft:amethyst_shard', 'minecraft:amethyst_shard', 'minecraft:lapis_lazuli', 'minecraft:lapis_lazuli'], 'tamahagane')
    shapeless('sumi', 2, ['minecraft:charcoal', 'minecraft:bone_meal', 'minecraft:bone_meal'], 'minecraft:charcoal')
    shapeless('shuniku', 1, ['minecraft:red_dye', 'minecraft:red_dye', 'minecraft:bone_meal', 'minecraft:clay_ball'], 'minecraft:red_dye')
    shapeless('kinzumi', 1, ['sumi'] + ['minecraft:gold_ingot'] + ['minecraft:glow_ink_sac'], 'sumi')
    shaped('fude', 1, ['  B', ' K ', 'W  '], 'kinuito', B=BAM, K='kinuito', W='#minecraft:wool')
    shaped('kinuito', 1, ['S', 'S', 'S'], STR, S=STR)
    # 秘伝の得物: 丈ほどの筆は、丸太の柄・朱の漆・束ねた羊毛
    shaped('oofude', 1, [' RL', 'KFR', 'WK '], 'fude', cat='equipment', L='#minecraft:logs', R='shuniku', K='kinuito', F='fude', W='minecraft:white_wool')
    # 緋龍槍: 丸太の柄に玉鋼の十文字、金の石突、朱に染めた絹の吹き流し
    shaped('hiryuusou', 1, ['RTT', 'KLT', 'GKR'], 'tamahagane', cat='equipment', T='tamahagane', L='#minecraft:logs', R='shuniku', G='minecraft:gold_ingot', K='kinuito')
    # 刀と武器。玉鋼だけで打てる七つと、気鋼を芯に入れる四つの大業物（刀・大太刀・薙刀・金砕棒）
    E = dict(cat='equipment', T='tamahagane')
    shaped('ninjatou', 1, ['  T', 'KT ', 'SK '], 'tamahagane', K='kinuito', S=ST, **E)
    shaped('kodachi', 1, [' T', 'KT', 'S '], 'tamahagane', K='kinuito', S=ST, **E)
    shaped('katana', 1, ['  Q', 'KT ', 'SG '], 'kikou', Q='kikou', K='kinuito', S=ST, G='minecraft:gold_ingot', **E)
    shaped('oodachi', 1, ['  Q', 'RQT', 'SK '], 'kikou', Q='kikou', R='shuniku', K='kinuito', S='#minecraft:logs', **E)
    shaped('naginata', 1, [' QT', ' RK', 'S  '], 'kikou', Q='kikou', R='shuniku', K='kinuito', S='#minecraft:logs', **E)
    shaped('rokushaku', 1, ['  T', ' L ', 'T  '], 'tamahagane', L='#minecraft:logs', **E)
    shaped('kusarigama', 1, ['TT ', ' SC', 'CCT'], 'tamahagane', S=ST, C='minecraft:chain', **E)
    shaped('tekkoukagi', 1, ['TNT', 'TNT', 'LKL'], 'tamahagane', N=IN, L=LEA, K='kinuito', **E)
    shaped('kanasaibou', 1, ['TQT', 'TBT', ' S '], 'kikou', Q='kikou', B='minecraft:iron_block', S='#minecraft:logs', **E)
    shaped('tessen', 1, ['TWT', 'TRT', ' G '], 'tamahagane', W='washi', R='shuniku', G=GN, **E)
    shaped('sumi_no_kubimaki', 1, ['WWW', 'SKR'], 'sumi', cat='equipment', W='#minecraft:wool', S='sumi', K='kinuito', R='minecraft:red_dye')
    # 宵闇の外套: 藍で染めた裂に、夜の皮膜を縫い合わせ、玉鋼の金具で留める。染め直しは染料ひとつ
    shaped('yoiyami_no_gaitou', 1, ['ATA', 'MKM', 'A A'], 'aizome', cat='equipment', A='aizome', T='tamahagane', M='minecraft:phantom_membrane', K='kinuito')
    for c, d in zip(GAITOU, GAITOU_DYE):
        shapeless('yoiyami_no_gaitou', 1, ['yoiyami_no_gaitou', f'minecraft:{d}_dye'], 'yoiyami_no_gaitou', f'yoiyami_no_gaitou_dye_{c}', 'equipment',
                  components=None if c == 'yoiyami' else {'ninkai:gaitou_color': c})
    shapeless('aizome', 2, ['#minecraft:wool', 'kinuito', 'minecraft:blue_dye'], 'kinuito')
    shaped('aranawa', 2, ['W ', ' W', 'W '], 'minecraft:wheat', W='minecraft:wheat')
    shaped('hakushi_makimono', 1, ['SRS', 'WWW'], 'washi', S=ST, W='washi', R='aranawa')
    # 忍具。鉄塊・革・糸だけで始められる
    shaped('kunai', 2, [' I', 'S '], 'minecraft:iron_ingot', cat='equipment', I='minecraft:iron_ingot', S=STR)
    shaped('kunai', 1, [' NN', ' NN', 'S  '], IN, 'kunai_from_nuggets', 'equipment', N=IN, S=STR)
    shaped('shuriken', 4, [' N ', 'N N', ' N '], IN, cat='equipment', N=IN)
    shaped('senbon', 6, ['  N', ' N ', 'S  '], IN, cat='equipment', N=IN, S=STR)
    shaped('oofuusha', 1, ['TLT', 'LIL', 'TLT'], 'tamahagane', cat='equipment', T='tamahagane', L=LEA, I='minecraft:iron_block')
    shapeless('bakufu', 2, ['washi', 'washi', 'minecraft:gunpowder', 'shuniku'], 'washi', cat='equipment')
    shapeless('bakufu', 1, ['washi', 'minecraft:gunpowder', 'sumi'], 'minecraft:gunpowder', 'bakufu_from_sumi', 'equipment')
    shapeless('bakufu_kunai', 1, ['kunai', 'bakufu'], 'bakufu', cat='equipment')
    shapeless('kemuridama', 2, ['minecraft:gunpowder', 'minecraft:charcoal', 'minecraft:clay_ball', STR], 'minecraft:gunpowder', cat='equipment')
    shapeless('hikaridama', 2, ['minecraft:gunpowder', 'minecraft:glowstone_dust', 'washi', STR], 'minecraft:glowstone_dust', cat='equipment')
    shaped('makibishi', 4, ['N N', ' N ', 'N N'], IN, cat='equipment', N=IN)
    shaped('kaginawa', 1, ['NNN', ' R ', 'R  '], 'aranawa', cat='equipment', N=IN, R='aranawa')
    shaped('kousen', 4, ['NSN', 'NTN', 'NSN'], IN, cat='equipment', N=IN, S=STR, T=ST)
    shapeless('migawari_fuda', 1, ['washi', 'washi', 'shuniku', 'kinuito', '#minecraft:logs'], 'washi', cat='equipment')
    # 食べ物
    shapeless('onigiri', 2, ['minecraft:wheat', 'minecraft:wheat', 'minecraft:dried_kelp'], 'minecraft:dried_kelp', cat='misc')
    shaped('dango', 2, ['P', 'W', 'G'], 'minecraft:wheat', P='minecraft:pink_petals', W='minecraft:wheat', G='#minecraft:leaves')
    shaped('dango', 1, ['  W', ' W ', 'S  '], 'minecraft:wheat', 'dango_simple', W='minecraft:wheat', S=ST)
    shapeless('soba', 1, ['minecraft:wheat', 'minecraft:wheat', 'minecraft:dried_kelp', 'minecraft:bowl'], 'minecraft:bowl')
    shapeless('manjuu', 2, ['minecraft:wheat', 'minecraft:beetroot', 'minecraft:sugar'], 'minecraft:beetroot')
    shapeless('senbei', 3, ['minecraft:bread', 'minecraft:dried_kelp'], 'minecraft:bread')
    shapeless('oden', 1, ['minecraft:egg', 'minecraft:cooked_cod', 'minecraft:potato', ST], 'minecraft:egg')
    shapeless('sakuramochi', 2, ['minecraft:wheat', 'minecraft:sugar', 'minecraft:cherry_leaves'], 'minecraft:cherry_leaves')
    shapeless('matcha', 1, ['minecraft:bowl', BAM, 'minecraft:azalea_leaves'], 'minecraft:azalea_leaves')
    shapeless('matcha', 1, ['minecraft:bowl', BAM, 'minecraft:fern', 'minecraft:fern'], 'minecraft:fern', 'matcha_from_fern')
    shapeless('amazake', 1, ['minecraft:honey_bottle', 'minecraft:wheat', 'minecraft:wheat'], 'minecraft:honey_bottle')
    # 薬
    shapeless('hyourougan', 3, ['minecraft:honey_bottle', 'minecraft:wheat_seeds', 'minecraft:wheat_seeds', 'minecraft:glow_berries', '#minecraft:small_flowers'], 'minecraft:glow_berries')
    shapeless('hyourougan', 1, ['minecraft:sugar', 'minecraft:wheat_seeds', 'minecraft:wheat_seeds', '#minecraft:small_flowers', 'minecraft:brown_mushroom'], 'minecraft:brown_mushroom', 'hyourougan_simple')
    shapeless('nurigusuri', 2, ['#minecraft:small_flowers', '#minecraft:small_flowers', 'minecraft:honeycomb', 'minecraft:clay_ball'], 'minecraft:honeycomb')
    shapeless('kitsukegusuri', 1, ['#minecraft:small_flowers', 'minecraft:fermented_spider_eye', 'minecraft:sugar', 'kinuito'], 'minecraft:fermented_spider_eye')
    shapeless('houtai', 4, ['#minecraft:wool', STR, STR], '#minecraft:wool')
    # 銭と書物
    shapeless('kannoushi', 1, ['washi', 'minecraft:amethyst_shard', 'sumi'], 'washi')
    shapeless('shinobi_no_sho', 1, ['washi', 'washi', 'washi', 'aizome', 'kinuito'], 'washi')


# ------------------------------------------------------------ 戦利品
def cond_table(*ids):
    t = [{'condition': 'neoforge:loot_table_id', 'loot_table_id': i} for i in ids]
    return t if len(t) == 1 else [{'condition': 'minecraft:any_of', 'terms': t}]


GLM = []


def inject(name, tables, pools, killed=False):
    """バニラの表に、自分の表を足す"""
    write(f'{DATA}/ninkai/loot_table/inject/{name}.json', {'type': 'minecraft:generic', 'pools': pools})
    write(f'{DATA}/ninkai/loot_modifiers/{name}.json', {'type': 'neoforge:add_table', 'conditions': cond_table(*tables) + ([{'condition': 'minecraft:killed_by_player'}] if killed else []),
                                                         'table': f'ninkai:inject/{name}'})
    GLM.append(f'ninkai:{name}')


def pool(chance, *entries, rolls=1):
    return {'rolls': rolls, 'entries': list(entries), 'conditions': [{'condition': 'minecraft:random_chance', 'chance': chance}] if chance < 1 else []}


def it(name, lo=1, hi=1, w=1, **fn):
    e = {'type': 'minecraft:item', 'name': rid(name), 'weight': w}
    if hi > 1:
        e['functions'] = [{'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': lo, 'max': hi}}]
    return e


def scroll(schools, lo='e', hi='c', w=1, torn=0.0):
    f = {'function': 'ninkai:random_jutsu', 'min': lo, 'max': hi}
    if schools:
        f['schools'] = schools.split()
    if torn:
        f['torn'] = torn
    return {'type': 'minecraft:item', 'name': 'ninkai:jutsu_makimono', 'weight': w, 'functions': [f]}


C = 'minecraft:chests/'


def loot():
    inject('satetsu', ['minecraft:blocks/sand', 'minecraft:blocks/red_sand'], [pool(.10, it('satetsu', 1, 2))])
    inject('satetsu_gravel', ['minecraft:blocks/gravel'], [pool(.16, it('satetsu', 1, 3))])
    inject('kohaku', ['minecraft:blocks/dark_oak_log', 'minecraft:blocks/jungle_log', 'minecraft:blocks/cherry_log'], [pool(.02, it('kohaku'))])
    inject('youkai', [f'minecraft:entities/{e}' for e in ('enderman', 'phantom', 'witch', 'vex', 'evoker')], [pool(.14, it('youkai_no_akashi'))])
    # 術の巻物(WORLD §6 の宝箱の割り当て)
    for name, tables, schools, lo, hi, ch in (
        ('chest_katon', ['ruined_portal'], 'katon', 'e', 'b', .35),
        ('chest_futon_saton', ['desert_pyramid'], 'futon saton', 'e', 'b', .7),
        ('chest_raiton', ['pillager_outpost'], 'raiton', 'e', 'b', .8),
        ('chest_doton', ['abandoned_mineshaft'], 'doton', 'e', 'b', .35),
        ('chest_suiton', ['shipwreck_treasure', 'shipwreck_supply', 'underwater_ruin_big', 'underwater_ruin_small', 'buried_treasure'], 'suiton', 'e', 'b', .45),
        ('chest_kuchiyose', ['woodland_mansion'], 'kuchiyose', 'c', 'a', .6),
        ('chest_mokuton', ['jungle_temple'], 'mokuton', 'e', 'b', .9),
        ('chest_taijutsu', ['trial_chambers/reward', 'village/village_weaponsmith'], 'taijutsu', 'e', 'b', .4),
        ('chest_kenjutsu', ['village/village_weaponsmith', 'village/village_armorer', 'pillager_outpost', 'woodland_mansion'], 'kenjutsu', 'e', 'a', .4),
        ('chest_eiton', ['ancient_city'], 'eiton doton', 'c', 's', .6),
        ('chest_hyoton', ['igloo_chest', 'ancient_city_ice_box'], 'hyoton', 'e', 'b', .9),
        ('chest_fuuin', ['stronghold_library', 'stronghold_corridor'], 'fuuin', 'd', 'a', .7),
        ('chest_yoton', ['nether_bridge', 'bastion_treasure', 'bastion_other'], 'yoton', 'd', 'a', .35),
        ('chest_ninpo', ['end_city_treasure'], 'ninpo doujutsu', 'c', 's', .5),
        ('chest_hiden', ['ancient_city', 'end_city_treasure', 'stronghold_library'], 'hiden', 'e', 's', .06),
        ('chest_village', [f'village/village_{v}' for v in ('plains_house', 'desert_house', 'savanna_house', 'snowy_house', 'taiga_house', 'temple', 'toolsmith')], '', 'e', 'd', .22),
        ('chest_common', ['simple_dungeon'], '', 'e', 'c', .5)):
        inject(name, [C + t for t in tables], [pool(ch, scroll(schools, lo, hi, 3, .45), it('yabure_makimono', w=1) | {'functions': [
            {'function': 'ninkai:random_jutsu', 'min': lo, 'max': hi, 'torn': 1.0}]}),
            pool(.35, it('kunai', 2, 6, 4), it('shuriken', 4, 12, 4), it('senbon', 4, 12, 2), it('bakufu', 1, 3, 2), it('kemuridama', 1, 3, 2), it('hikaridama', 1, 2), it('tamahagane', 1, 3, 2),
                 it('hyourougan', 1, 3, 2), it('nurigusuri', 1, 2, 2), it('mon', 8, 40, 5), it('zenisashi', w=1), it('kohaku'))])
    # 倒した敵が隠し持っていた巻物。宝箱が見つからなくても、戦っていれば必ず術が増える
    def torn(lo, hi, w):
        return it('yabure_makimono', w=w) | {'functions': [{'function': 'ninkai:random_jutsu', 'min': lo, 'max': hi, 'torn': 1.0}]}
    E = 'minecraft:entities/'
    inject('mob_common', [E + e for e in ('zombie', 'husk', 'drowned', 'zombie_villager', 'skeleton', 'stray', 'bogged', 'spider', 'cave_spider', 'creeper', 'zombified_piglin', 'piglin')],
           [pool(.06, torn('e', 'c', 3), scroll('', 'e', 'c', 2)), pool(.12, it('mon', 1, 6))], True)
    inject('mob_elite', [E + e for e in ('witch', 'enderman', 'pillager', 'vindicator', 'evoker', 'ravager', 'piglin_brute', 'wither_skeleton', 'blaze', 'breeze')],
           [pool(.12, torn('d', 'a', 2), scroll('', 'd', 'a', 2)), pool(.25, it('mon', 4, 20))], True)
    inject('mob_boss', [E + e for e in ('elder_guardian', 'warden', 'wither')], [pool(1, scroll('', 'a', 'a', 3), scroll('', 's', 's', 2)), pool(1, it('zenisashi', 1, 3))], True)
    import soubi_data
    soubi_data.loot()
    import yasha_data
    yasha_data.loot()
    write(f'{DATA}/neoforge/loot_modifiers/global_loot_modifiers.json', {'replace': False, 'entries': GLM})


# ------------------------------------------------------------ タグ
def tags():
    def tag(path, vals):
        write(f'{DATA}/{path}.json', {'values': [rid(v) for v in vals]})
    tag('ninkai/tags/item/throwables', ['kunai', 'shuriken', 'senbon', 'oofuusha', 'bakufu_kunai', 'kemuridama', 'hikaridama', 'makibishi', 'kaginawa'])
    tag('ninkai/tags/item/scrolls', ['jutsu_makimono', 'hakushi_makimono', 'yabure_makimono'])
    tag('ninkai/tags/item/inks', ['sumi', 'shuniku', 'kinzumi'])
    tag('ninkai/tags/item/medicine', ['hyourougan', 'nurigusuri', 'kitsukegusuri', 'houtai'])
    tag('ninkai/tags/item/sweets', ['dango', 'manjuu', 'senbei', 'sakuramochi'])
    tag('c/tags/item/foods', ['onigiri', 'dango', 'soba', 'manjuu', 'senbei', 'oden', 'sakuramochi', 'matcha', 'amazake', 'hyourougan'])
    # 刃物は剣として、打つ物と着ける物は、付与の種類ごとに
    blunt = ['kanasaibou', 'rokushaku', 'tekkoukagi', 'tessen', 'hyakuhachi']
    tag('minecraft/tags/item/swords', ['ninjatou', 'kodachi', 'katana', 'oodachi', 'naginata', 'kusarigama', 'okibi', 'wasurejio', 'nowaki', 'yukiokoshi', 'yamanemuri', 'amayami'])
    for t in ('weapon', 'sharp_weapon', 'fire_aspect', 'durability', 'vanishing'):
        tag(f'minecraft/tags/item/enchantable/{t}', blunt)
    tag('c/tags/item/ingots', ['tamahagane', 'kikou'])
    tag('minecraft/tags/item/bookshelf_books', ['shinobi_no_sho'])


def main(names):
    # hikizuna と kenzai/ の進捗は建築・建材の持ち物なので残す
    for d in ('ninkai/loot_table/inject', 'ninkai/loot_modifiers'):
        shutil.rmtree(f'{DATA}/{d}', ignore_errors=True)
    models(names)
    gaitou_model()
    recipes()
    loot()
    tags()
    import soubi_data
    soubi_data.models()
    soubi_data.recipes()
    import yasha_data
    yasha_data.models()
    yasha_data.recipes()
    soubi_data.tags()
    print(f'[items] レシピ {len(MADE)} 戦利品 {len(GLM)}')
