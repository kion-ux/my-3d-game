#!/usr/bin/env python3
"""配布前のデータ点検（1秒ほど。ゲームは起動しない）。問題があれば終了コード1。

  python3 tools/dev/check_assets.py

登録された全アイテム・全ブロック・全実体について、モデル・画像・日英の名前・落とし物表・採掘の道具・レシピ・
レシピ本への登録・戦利品の参照先をたどる。名前の食い違い（術・音・FX）は lint.py が見る。
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES, JAVA, LANG = ROOT / 'src/main/resources', ROOT / 'src/main/java', ROOT / 'src/main/lang'
A, D = RES / 'assets/ninkai', RES / 'data/ninkai'
bad = []


def say(kind, text):
    bad.append(f'{kind}: {text}')


def load(p):
    try:
        return json.loads(p.read_text('utf8'))
    except (ValueError, OSError) as e:
        say('読めない', f'{p.relative_to(ROOT)} {e}')
        return {}


def nk(ref):
    """ninkai: の参照なら道、よその物なら None"""
    ns, _, path = ref.rpartition(':')
    return path if ns == 'ninkai' else None


# ------------------------------------------------------------ 登録の一覧
src = '\n'.join(re.sub(r'/\*.*?\*/|//[^\n"]*$', '', p.read_text('utf8'), flags=re.S | re.M) for p in JAVA.rglob('*.java'))
blocks = {}
for f in load(RES / 'ninkai_blocks/index.json').get('files', []):
    blocks |= load(RES / f'ninkai_blocks/{f}.json').get('blocks', {})
no_item = set(re.findall(r'BLOCKS\.registerBlock\(\s*"(\w+)"', src)) | set(re.findall(r'BLOCKS\.register\(\s*"(\w+)"', src))
items = set(re.findall(r'(?:ITEMS\.register(?:Item|SimpleItem|SimpleBlockItem)?|\b(?:tool|scroll|weapon|armor|wear|food|egg|cloak))\(\s*"(\w+)"', src)) | set(blocks)

# ------------------------------------------------------------ 言葉
lang = {}
for lo in ('ja_jp', 'en_us'):
    lang[lo] = {}
    for p in sorted((LANG / lo).glob('*.json')):
        for k, v in load(p).items():
            if k in lang[lo]:
                say('言語', f'{lo} {k} が二重（{p.name}）')
            if lo == 'ja_jp' and not str(v).strip():
                say('言語', f'{lo} {k} が空')
            lang[lo][k] = v
for k in sorted(set(lang['ja_jp']) ^ set(lang['en_us'])):
    say('言語', f'{k} が片方にしか無い')
for k, v in lang['en_us'].items():
    if re.search(r'[぀-ヿ一-鿿]', str(v)) and re.sub(r'%\d*\$?s', '', str(v)) == re.sub(r'%\d*\$?s', '', str(lang['ja_jp'].get(k))) and len(str(v)) > 2:
        say('言語', f'英語が日本語のまま: {k} = {v}')


def named(kind, i):
    for lo in lang:
        if f'{kind}.ninkai.{i}' not in lang[lo]:
            say('名前', f'{kind}.ninkai.{i} が {lo} に無い')


# ------------------------------------------------------------ モデルと画像
seen = {}


def model(ref, where):
    path = nk(ref)
    if path is None or path in seen:
        return
    f = A / f'models/{path}.json'
    seen[path] = 1
    if not f.is_file():
        return say('モデル', f'{path} が無い（{where}）')
    m = load(f)
    if 'parent' in m:
        model(m['parent'], path)
    for o in m.get('overrides', []):
        model(o['model'], path)
    for t in m.get('textures', {}).values():
        t = t if isinstance(t, str) else t.get('sprite', '')
        q = nk(t)
        if q and not (A / f'textures/{q}.png').is_file():
            say('画像', f'{q}.png が無い（{path}）')
    for sub in m.get('children', {}).values():
        if 'parent' in sub:
            model(sub['parent'], path)


for i in sorted(items):
    if i in blocks or i in no_item:
        named('block', i)
    else:
        named('item', i)
    model(f'ninkai:item/{i}', f'アイテム {i}')
for b in sorted(set(blocks) | no_item):
    f = A / f'blockstates/{b}.json'
    if not f.is_file():
        say('モデル', f'blockstates/{b}.json が無い')
        continue
    for ref in re.findall(r'"model"\s*:\s*"([^"]+)"', f.read_text('utf8')):
        model(ref, f'ブロック {b}')
    if b in blocks and not (D / f'loot_table/blocks/{b}.json').is_file():
        say('落とし物', f'loot_table/blocks/{b}.json が無い')
for f in (A / 'textures').rglob('*.png'):
    if f.stat().st_size < 60:
        say('画像', f'{f.relative_to(A)} が壊れている')

# ------------------------------------------------------------ レシピ・戦利品・タグ
recipes = {p.relative_to(D / 'recipe').with_suffix('').as_posix(): load(p) for p in (D / 'recipe').rglob('*.json')}
unlocked = set()
for p in (D / 'advancement').rglob('*.json'):
    for r in load(p).get('rewards', {}).get('recipes', []):
        unlocked.add(nk(r))
        if nk(r) not in recipes:
            say('レシピ', f'{p.name} が無いレシピ {r} を解放する')
for r in sorted(set(recipes) - unlocked):
    say('レシピ', f'{r} がレシピ本に載らない')
tables = {p.relative_to(D / 'loot_table').with_suffix('').as_posix() for p in (D / 'loot_table').rglob('*.json')}
mods = {p.stem for p in (D / 'loot_modifiers').glob('*.json')}
listed = {nk(e) for e in load(RES / 'data/neoforge/loot_modifiers/global_loot_modifiers.json').get('entries', [])}
for m in sorted(mods ^ listed):
    say('戦利品', f'loot_modifiers/{m} が一覧と食い違う')


def walk(v, where):
    """ninkai:… を指す材料・結果・札をたどる"""
    if isinstance(v, dict):
        for k, x in v.items():
            if isinstance(x, str) and x.startswith('ninkai:'):
                n = x[7:]
                if k in ('item', 'id', 'name') and n not in items or k == 'table' and n not in tables:
                    say('参照', f'{where} の {k} = {x} が無い')
                if k == 'tag' and not any((RES / f'data/ninkai/tags/{t}/{n}.json').is_file() for t in ('item', 'block')):
                    say('参照', f'{where} の札 {x} が無い')
            else:
                walk(x, where)
    elif isinstance(v, list):
        for x in v:
            walk(x, where)


for r, v in recipes.items():
    walk(v, f'recipe/{r}')
for d in ('loot_table', 'loot_modifiers'):
    for p in (D / d).rglob('*.json'):
        walk(load(p), p.relative_to(D).as_posix())
for p in (RES / 'data').glob('*/tags/*/**/*.json'):
    kind = p.relative_to(RES / 'data').parts[2]
    known = {'item': items, 'block': set(blocks) | no_item}.get(kind)
    for v in load(p).get('values', []):
        v = v if isinstance(v, str) else v['id'] if v.get('required', True) else ''
        if known is not None and nk(v.lstrip('#')) and not v.startswith('#') and nk(v) not in known:
            say('札', f'{p.relative_to(RES)} の {v} が無い')

print('\n'.join(bad))
print(f'[check] 問題 {len(bad)}件。アイテム {len(items)}、ブロック {len(blocks) + len(no_item)}、レシピ {len(recipes)}、言葉 {len(lang["ja_jp"])}')
sys.exit(1 if bad else 0)
