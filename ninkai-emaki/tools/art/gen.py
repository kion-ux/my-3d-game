"""ブロック一式の書き出し。絵とモデルを作った後の「残り全部」をまとめて受け持つ。

    o = Out()
    o.group('kabe', '壁')
    o.block('shikkui', '漆喰', 'White Plaster', 'cube', tool='pickaxe', sound='plaster', hardness=1.2, map='snow', use='白壁', states='—')
    o.cube('shikkui', ['ninkai:block/kabe/shikkui_0', …])      # blockstate とアイテムのモデル
    o.shaped('shikkui', 8, ['SSS', 'SDS', 'SSS'], S='ninkai:tsuchikabe', D='minecraft:white_dye')
    o.cut('shikkui_slab', 2, 'ninkai:shikkui')                  # 石切台
    o.write()

block() の余りの引数はそのまま ninkai_blocks/<group>.json に入り、Java の BlockSpec が読む:
    sound(wood bamboo stone tile plaster mud brick gravel sand cloth straw copper paper masonry) map(地図の色) hardness resistance needs_tool
    open(光を通す・視界を塞がない) no_collision fragile(ピストンで壊れる) fire=[燃え付き,燃え広がり] light=n か {level,when} boxes=[[x0..z1]…] body slide floor
ここで使う引数: tool(axe pickaxe shovel hoe) tags(ブロックとアイテム両方) btags itags drop(self slab door none) use(docs の用途) mates(合う相手) states(docs の状態)
前回書いて今回書かなかったファイルは消す（tools/blocks/manifest.txt）。タグは他の担当の項目を残して足す。
"""
import json
import os

from .model import ASSETS, _path, write_json
from .pack import ROOT

DATA = os.path.join(ROOT, 'src/main/resources/data')
LANG = os.path.join(ROOT, 'src/main/lang')
Y = dict(north=0, east=90, south=180, west=270)
MANIFEST = os.path.join(ROOT, 'tools/blocks/manifest.txt')
SHAPES = ('straight', 'inner_left', 'inner_right', 'outer_left', 'outer_right')


def nk(i):
    return i if ':' in i or i.startswith('#') else 'ninkai:' + i


def ing(i):
    if isinstance(i, (list, tuple)):
        return [ing(j) for j in i]
    return {'tag': i[1:]} if i.startswith('#') else {'item': nk(i)}


def v(model, y=0, x=0, uvlock=False, weight=None):
    """blockstate の1項目"""
    o = {'model': model}
    if x:
        o['x'] = x
    if y % 360:
        o['y'] = y % 360
    if uvlock and (x or y % 360):
        o['uvlock'] = True
    if weight:
        o['weight'] = weight
    return o


def one(vs):
    return vs[0] if len(vs) == 1 else vs


def unlock(name, o):
    """材料のどれか一つを手にすればレシピ本に載る、という進捗"""
    found = []
    def walk(v):
        if isinstance(v, dict):
            if isinstance(v.get('item'), str): found.append(v['item'])
            elif isinstance(v.get('tag'), str): found.append('#' + v['tag'])
            else: [walk(x) for x in v.values()]
        elif isinstance(v, list): [walk(x) for x in v]
    walk({k: o[k] for k in ('key', 'ingredients', 'ingredient') if k in o})
    crit = {f'has_{i}': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': n}]}} for i, n in enumerate(dict.fromkeys(found))}
    crit['made'] = {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipe': f'ninkai:kenzai/{name}'}}
    return {'parent': 'minecraft:recipes/root', 'criteria': crit, 'requirements': [list(crit)], 'rewards': {'recipes': [f'ninkai:kenzai/{name}']}}


class Out:
    def __init__(self):
        self.groups, self.cur, self.names = {}, None, {}
        self.info, self.lang, self.tags, self.files = {}, {'ja_jp': {}, 'en_us': {}}, {}, []
        self.fuel, self.done = {}, set()

    # ---- 登録
    def group(self, name, ja):
        self.cur = name
        self.names[name] = ja
        self.groups[name] = {}

    def block(self, id, ja, en, kind, tool='pickaxe', tags=(), btags=(), itags=(), drop=None, use='', mates='', states='', fuel=0, **spec):
        self.groups[self.cur][id] = {'kind': kind, **spec}
        self.lang['ja_jp']['block.ninkai.' + id], self.lang['en_us']['block.ninkai.' + id] = ja, en
        self.info[id] = dict(ja=ja, kind=kind, use=use, mates=mates, states=states, group=self.cur)
        if tool:
            self.tag('block', f'minecraft:mineable/{tool}', id)
        for t in (*tags, *btags):
            self.tag('block', t, id)
        for t in (*tags, *itags):
            self.tag('item', t, id)
        if fuel:
            self.fuel[id] = fuel
        self.loot(id, drop or {'slab': 'slab', 'axis_slab': 'slab', 'slide': 'door', 'slide_lit': 'door', 'tall': 'tall', 'tall_lamp': 'tall', 'strike': 'tall', 'emakake': 'tall'}.get(kind, 'self'))
        return id

    def tag(self, reg, name, *ids):
        self.tags.setdefault((reg, name), []).extend(nk(i) for i in ids)

    def say(self, key, ja, en):
        self.lang['ja_jp'][key], self.lang['en_us'][key] = ja, en

    # ---- ファイル
    def put(self, path, o, compact=False):
        for e in o.get('elements', ()):                                  # この範囲を出ると、実機はモデルごと読まない
            if min(e['from'] + e['to']) < -16 or max(e['from'] + e['to']) > 32:
                raise ValueError(f'{path}: 箱が -16..32 を出ている {e["from"]} {e["to"]}')
        write_json(path, o, compact)
        self.files.append(os.path.relpath(path, ROOT))

    def state(self, id, o):
        self.put(_path(nk(id), 'blockstates'), o, True)

    def variants(self, id, d):
        self.state(id, {'variants': {k: one(a) if isinstance(a, list) else a for k, a in d.items()}})

    def item(self, id, parent, display=None, textures=None, **kw):
        o = {'parent': parent, **kw}
        if textures:
            o['textures'] = textures
        if display:
            o['display'] = display
        self.put(_path(nk(id).replace(':', ':item/')), o, True)

    def model(self, rid, parent, textures, **kw):
        self.put(_path(rid), {'parent': parent, **kw, 'textures': textures}, True)
        return rid

    # ---- 形の決まった仲間
    def cube(self, id, texs, faces=None, turn=()):
        """立方体。texs=絵の変化。faces=面ごとの絵 {'end':…,'side':…}（cube_bottom_top 用に top/bottom/side）。turn=回してよい角度"""
        ms = []
        for i, t in enumerate(texs):
            r = f'ninkai:block/{self.cur}/{id}' + (f'_{i}' if i else '')
            tx = {'all': t} if not faces else {'side': t, **faces}
            ms.append(self.model(r, 'minecraft:block/cube_all' if not faces else 'minecraft:block/cube_bottom_top', tx))
        self.variants(id, {'': [v(m, a) for m in ms for a in (0, *turn)]})
        self.item(id, ms[0])
        return ms

    def stairs(self, id, tex, top=None, bottom=None):
        tx = {'side': tex, 'top': top or tex, 'bottom': bottom or tex}
        b = f'ninkai:block/{self.cur}/{id}'
        ms = {k: self.model(b + s, 'minecraft:block/' + p, tx) for k, s, p in (('straight', '', 'stairs'), ('inner', '_inner', 'inner_stairs'), ('outer', '_outer', 'outer_stairs'))}
        self.variants(id, stair_states(ms))
        self.item(id, b)

    def slab(self, id, tex, full, top=None, bottom=None):
        tx = {'side': tex, 'top': top or tex, 'bottom': bottom or tex}
        b = f'ninkai:block/{self.cur}/{id}'
        lo, hi = self.model(b, 'minecraft:block/slab', tx), self.model(b + '_top', 'minecraft:block/slab_top', tx)
        self.variants(id, {'type=bottom': v(lo), 'type=top': v(hi), 'type=double': v(full)})
        self.item(id, b)

    def wall(self, id, tex):
        b = f'ninkai:block/{self.cur}/{id}'
        post, side, tall = (self.model(b + s, 'minecraft:block/template_wall_' + p, {'wall': tex}) for s, p in (('_post', 'post'), ('_side', 'side'), ('_side_tall', 'side_tall')))
        mp = [{'when': {'up': 'true'}, 'apply': v(post)}]
        for d, y in Y.items():
            mp += [{'when': {d: 'low'}, 'apply': v(side, y, uvlock=True)}, {'when': {d: 'tall'}, 'apply': v(tall, y, uvlock=True)}]
        self.state(id, {'multipart': mp})
        self.item(id, self.model(b + '_inventory', 'minecraft:block/wall_inventory', {'wall': tex}))

    # ---- 遊びのデータ
    def loot(self, id, how):
        e = {'type': 'minecraft:item', 'name': nk(id)}
        cond = [{'condition': 'minecraft:survives_explosion'}]
        if how == 'slab':
            e['functions'] = [{'function': 'minecraft:set_count', 'count': 2, 'add': False, 'conditions': [
                {'condition': 'minecraft:block_state_property', 'block': nk(id), 'properties': {'type': 'double'}}]}, {'function': 'minecraft:explosion_decay'}]
            cond = []
        if how == 'door':
            e['conditions'] = [{'condition': 'minecraft:block_state_property', 'block': nk(id), 'properties': {'half': 'lower'}}]
        if how == 'tall':                                   # 丈2〜3の物は一番下だけが落とす
            e['conditions'] = [{'condition': 'minecraft:block_state_property', 'block': nk(id), 'properties': {'part': '0'}}]
        p = {'rolls': 1, 'bonus_rolls': 0, 'entries': [e]}
        if cond:
            p['conditions'] = cond
        self.put(f'{DATA}/ninkai/loot_table/blocks/{id}.json', {'type': 'minecraft:block', 'pools': [p] if how != 'none' else [], 'random_sequence': f'ninkai:blocks/{id}'})

    def _recipe(self, name, o):
        self.put(f'{DATA}/ninkai/recipe/kenzai/{name}.json', o)
        self.put(f'{DATA}/ninkai/advancement/recipes/kenzai/{name}.json', unlock(name, o))

    def shaped(self, id, n, rows, name=None, **key):
        self._recipe(name or id, {'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': list(rows), 'key': {k: ing(i) for k, i in key.items()}, 'result': {'id': nk(id), 'count': n}})

    def shapeless(self, id, n, items, name=None):
        self._recipe(name or id, {'type': 'minecraft:crafting_shapeless', 'category': 'building', 'ingredients': [ing(i) for i in items], 'result': {'id': nk(id), 'count': n}})

    def cut(self, id, n, src, name=None):
        self._recipe((name or id) + '_cut', {'type': 'minecraft:stonecutting', 'ingredient': ing(src), 'result': {'id': nk(id), 'count': n}})

    def smelt(self, id, src, xp=.1):
        self._recipe(id + '_smelt', {'type': 'minecraft:smelting', 'category': 'blocks', 'ingredient': ing(src), 'result': {'id': nk(id)}, 'experience': xp, 'cookingtime': 200})

    # ---- まとめ
    def write(self):
        for g, b in self.groups.items():
            self.put(f'{ROOT}/src/main/resources/ninkai_blocks/{g}.json', {'blocks': b})
        self.put(f'{ROOT}/src/main/resources/ninkai_blocks/index.json', {'files': list(self.groups)})
        for l, d in self.lang.items():
            self.put(f'{LANG}/{l}/blocks.json', d)
        mine = {nk(i) for b in self.groups.values() for i in b}
        # やめたブロックの名がタグに残ると、ゲームはそのタグを丸ごと捨てる。言語ファイルに名の無い物は落とす
        named = {k.split('.')[2] for n in os.listdir(f'{LANG}/ja_jp') for k in json.load(open(f'{LANG}/ja_jp/{n}', encoding='utf-8')) if k.startswith(('block.ninkai.', 'item.ninkai.'))}
        gone = lambda i: i.startswith('ninkai:') and i[7:] not in named
        for (reg, name), ids in sorted(self.tags.items()):
            ns, p = name.split(':')
            f = f'{DATA}/{ns}/tags/{reg}/{p}.json'
            old = json.load(open(f, encoding='utf-8'))['values'] if os.path.exists(f) else []
            keep = [i for i in old if (i if isinstance(i, str) else i['id']) not in mine and not gone(i if isinstance(i, str) else i['id'])]
            both = keep + list(ids)
            write_json(f, {'values': [i for n, i in enumerate(both) if i not in both[:n]]})
        self.put(f'{DATA}/neoforge/data_maps/item/furnace_fuels.json', {'values': {nk(i): {'burn_time': t} for i, t in self.fuel.items()}})
        old = open(MANIFEST, encoding='utf-8').read().split() if os.path.exists(MANIFEST) else []
        now = set(self.files)
        for f in old:
            if f not in now and os.path.exists(os.path.join(ROOT, f)):
                os.remove(os.path.join(ROOT, f))
        with open(MANIFEST, 'w', encoding='utf-8') as h:
            h.write('\n'.join(sorted(now)) + '\n')


def stair_states(ms, half=None):
    """バニラの階段と同じ割り当て（基準モデルは東向き）。ms={'straight','inner','outer'}"""
    out = {}
    for f, y0 in dict(east=0, south=90, west=180, north=270).items():
        for h in ('bottom', 'top'):
            for s in SHAPES:
                k = s.split('_')[0]
                y = y0
                if k != 'straight':
                    left = s.endswith('left')
                    y += (-90 if left else 0) if h == 'bottom' else (0 if left else 90)
                out[f'facing={f},half={h},shape={s}'] = v(ms[k], y, 180 if h == 'top' else 0, True)
    return out


__all__ = ['Out', 'v', 'one', 'nk', 'Y', 'SHAPES', 'ASSETS', 'stair_states']
