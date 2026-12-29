"""化身の面のアイテム: 持ち物の絵の台帳・作り方・作り方の解禁。python3 tools/nk/content/keshin_items.py

面は「妖の証」に、その系統の素材を合わせて彫る。W=木地 S=塗り G=飾り K=紐
"""
import json
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../../..'))
RES = os.path.join(ROOT, 'src/main/resources')
KINDS = {
    'hiougi': (['BAB', 'SWS', 'GKG'], dict(B='minecraft:blaze_powder', S='ninkai:shuniku', G='minecraft:gold_ingot')),
    'mio': (['BAB', 'SWS', 'GKG'], dict(B='minecraft:prismarine_crystals', S='ninkai:washi', G='minecraft:nautilus_shell')),
    'chihaya': (['BAB', 'SWS', 'GKG'], dict(B='minecraft:feather', S='minecraft:bone_meal', G='minecraft:bell')),
    'toonari': (['BAB', 'SWS', 'GKG'], dict(B='minecraft:amethyst_shard', S='ninkai:sumi', G='minecraft:copper_ingot')),
    'iwato': (['BAB', 'SWS', 'GKG'], dict(B='minecraft:moss_block', S='minecraft:stone', G='minecraft:deepslate')),
}
# 作れない面。名無しの忍から受け取る
MORAU = ('hokushin',)


def write(path, data):
    path = os.path.join(RES, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
        f.write('\n')


def main():
    for k, (rows, key) in KINDS.items():
        if not os.path.exists(f'{RES}/assets/ninkai/textures/item/keshin/omote_{k}.png'):
            continue
        n = 'omote_' + k
        write(f'assets/ninkai/models/item/{n}.json', {'parent': 'item/generated', 'textures': {'layer0': f'ninkai:item/keshin/{n}'}})
        key = dict(key, A='ninkai:youkai_no_akashi', K='ninkai:kinuito', W='#minecraft:logs')
        write(f'data/ninkai/recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': rows, 'key': {c: {'tag': v[1:]} if v[0] == '#' else {'item': v} for c, v in sorted(key.items())}, 'result': {'id': 'ninkai:' + n, 'count': 1}})
        write(f'data/ninkai/advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {
            'has': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'ninkai:youkai_no_akashi'}]}}, 'made': {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipe': 'ninkai:' + n}}},
            'requirements': [['has', 'made']], 'rewards': {'recipes': ['ninkai:' + n]}})
        print(n)
    for k in MORAU:
        write(f'assets/ninkai/models/item/omote_{k}.json', {'parent': 'item/generated', 'textures': {'layer0': f'ninkai:item/keshin/omote_{k}'}})


if __name__ == '__main__':
    main()
