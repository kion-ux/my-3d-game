#!/usr/bin/env python3
"""ゲームを起動せずに、名前の食い違いと約束やぶりを探す（数秒）。

  python3 tools/dev/lint.py                 全部
  python3 tools/dev/lint.py katon suiton    その語を含む指摘だけ
  python3 tools/dev/lint.py --todo          まだ無い術の一覧も出す

調べること: 術の登録と tools/data/jutsu_master.json の一致 / 音・FX・動き・モデル・画像・言語キーが実在するか /
ブロック・アイテムの状態→モデル→画像のつながり / 日英の言語ファイルのそろい / 共通コードからのクライアント参照 / Hit・Terrain を通さない処理。
"""
import json
import re
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'src/main/java/dev/kiso/ninkai'
RES = ROOT / 'src/main/resources'
A = RES / 'assets/ninkai'
MC = ROOT / 'build/dev/mc_assets.txt'
out = defaultdict(list)


def say(kind, where, text):
    out[kind].append(f'{where}: {text}')


def load(p):
    try:
        return json.loads(p.read_text('utf8'))
    except ValueError as e:
        say('壊れたJSON', p.relative_to(ROOT), e)
        return {}


def rel(p):
    return p.relative_to(JAVA).as_posix()


SRC = {p: p.read_text('utf8') for p in sorted(JAVA.rglob('*.java'))}
CODE = {p: re.sub(r'/\*.*?\*/|//[^\n"]*$', lambda m: '\n' * m[0].count('\n'), t, flags=re.S | re.M) for p, t in SRC.items()}


def line(p, pos):
    return f'{rel(p)}:{CODE[p].count(chr(10), 0, pos) + 1}'


# ------------------------------------------------------------ 術の登録
master = {j['id']: j for j in load(ROOT / 'tools/data/jutsu_master.json')}
clazz = {}   # クラス名 → 術ID
regs = {}
for p, t in CODE.items():
    if p.parent.name != 'pack':
        continue
    m = re.search(r'School S = School\.(\w+)', t)
    if not m:
        continue
    school = m[1].lower()
    for r in re.finditer(r'register\(S, "(\w+)",\s*\(\) -> new (\w+)\((.*?)\)\);', t, re.S):
        jid = f'{school}/{r[1]}'
        clazz[r[2]] = jid
        regs[jid] = (line(p, r.start()), r[3])


def num(body, name):
    m = re.search(rf'\.{name}\(([^)]*)\)', body)
    return None if not m else [float(re.sub(r'[Ff]$', '', x.strip())) if re.match(r'^[\d.]+[Ff]?$', x.strip()) else x.strip().strip('"') for x in m[1].split(',') if x.strip()]


for jid, (where, body) in regs.items():
    j = master.get(jid)
    if not j and jid.startswith('hiden/'):      # 秘伝は150術の外
        continue
    if not j:
        say('術の設定', where, f'{jid} は一覧(jutsu_master.json)に無い')
        continue
    head = re.search(r'props\(S, JutsuRank\.(\w)((?:, \w+)*)\)', body)
    if not head:
        continue
    signs = [s.strip() for s in head[2].split(',') if s.strip()]
    want = {'等級': (head[1], j['rank']), '印': (signs, j['signs']), 'チャクラ': (num(body, 'chakra'), [float(j['chakra'])]),
            'CT': (num(body, 'cooldown'), [float(j['cooldown'])]), '構え': (num(body, 'pose'), [j['pose']])}
    if j.get('ai') and any(j['ai']):
        want['AIの間合い'] = (num(body, 'ai'), [float(x) for x in j['ai']])
    kind = next((k for k in ('charge', 'channel', 'toggle', 'mode') if f'.{k}(' in body), 'instant').upper()
    want['方式'] = (kind, j['type'])
    if kind in ('TOGGLE', 'MODE') and j.get('upkeep') is not None:
        want['維持'] = (num(body, kind.lower()), [float(j['upkeep'])])
    for k, (have, need) in want.items():
        if have != need:
            say('術の設定', where, f'{jid} の{k}が {have}。一覧は {need}')

# ------------------------------------------------------------ 音
sounds = {}
for p in sorted((ROOT / 'src/main/sounds').glob('*.json')):
    for k, v in load(p).items():
        sounds[k] = v
        for s in v.get('sounds', []):
            n = s if isinstance(s, str) else s['name']
            if n.startswith('ninkai:') and not (A / 'sounds' / (n[7:] + '.ogg')).exists():
                say('音', p.name, f'{k} の音声ファイル {n} が無い')
space = {k.split('.')[0] for k in sounds} | {j['school'] for j in master.values()}
used = set()
for p, t in CODE.items():
    for m in re.finditer(r'"([a-z]+(?:\.[a-z0-9_]+)+)"', t):
        s = m[1]
        if s.startswith('item.ninkai.'):  # 訳文の鍵（item.ninkai.*）は音の名前ではない
            continue
        if s.split('.')[0] in space:
            used.add(s)
            if s not in sounds and not any(k.startswith(s) for k in sounds if s.endswith('.')):
                say('音', line(p, m.start()), f'音 {s} は無い')

# ------------------------------------------------------------ 動き
clips = {p.relative_to(A / 'nk_anims').with_suffix('').as_posix(): p for p in (A / 'nk_anims').rglob('*.json')}
fxids = set()
for p, t in CODE.items():
    if rel(p).startswith('client'):
        fxids |= set(re.findall(r'(?:register|registerEntity|bind|add)\("([a-z0-9_/]+)"', t))
for name, p in clips.items():
    for m in re.finditer(r'"(sound|fx):([a-z0-9_./]+)', p.read_text('utf8')):
        if m[1] == 'sound' and m[2] not in sounds:
            say('音', f'nk_anims/{name}', f'音 {m[2]} は無い')
        if m[1] == 'fx' and m[2] not in fxids:
            say('FX', f'nk_anims/{name}', f'FX {m[2]} は登録されていない')
for jid in regs:
    j = master.get(jid)
    if j and j.get('pose'):
        for n in [j['pose']] + ([j['pose'] + '_hold'] if j['type'] in ('CHARGE', 'CHANNEL') else []):
            if 'player/' + n not in clips:
                say('動き', jid, f'構え {n} がまだ無い')
for p, t in CODE.items():
    for m in re.finditer(r'\.anim\("([a-z0-9_/]+)"', t):
        if 'player/' + m[1] not in clips and m[1] not in clips:
            say('動き', line(p, m.start()), f'動き {m[1]} は無い')

# ------------------------------------------------------------ 術のFX
for p, t in CODE.items():
    jid = clazz.get(p.stem)
    if not jid:
        continue
    for m in re.finditer(r'\bctx\.fx(?:On)?\((?:[a-z]\w*, )?"([a-z0-9_/]+)"', t):
        i = m[1] if '/' in m[1] else f'{jid}/{m[1]}'
        if i not in fxids:
            say('FX', line(p, m.start()), f'FX {i} は登録されていない')
for p, t in CODE.items():
    if rel(p).startswith('client'):
        continue
    for m in re.finditer(r'\.make\(\w+, "([a-z0-9_/]+)"', t):
        if m[1] not in fxids:
            say('FX', line(p, m.start()), f'実体の見た目 {m[1]} は登録されていない')

# ------------------------------------------------------------ 画像とモデル
models = {p.relative_to(A / 'nk_models').with_suffix('').as_posix() for p in (A / 'nk_models').rglob('*.json')}
for p, t in CODE.items():
    for m in re.finditer(r'(?:new FxModel|NkItemRenderer\.register)\((?:[\w.]+, )?"([a-z0-9_/]+)"', t):
        if not m[1].endswith('/') and m[1] not in models:
            say('モデル', line(p, m.start()), f'nk_models/{m[1]}.json が無い')


def tex(name):
    return not name.startswith('ninkai:') or (A / 'textures' / (name[7:] + '.png')).exists()


seen = set()


def model(where, name):
    if not name.startswith('ninkai:') or name in seen:
        return
    seen.add(name)
    f = A / 'models' / (name[7:] + '.json')
    if not f.exists():
        say('モデル', where, f'{name} が無い')
        return
    d = load(f)
    for k, v in (d.get('textures') or {}).items():
        v = v if isinstance(v, str) else v.get('sprite', '')
        if not v.startswith('#') and not tex(v):
            say('画像', name, f'{k} = {v} が無い')
    if d.get('parent'):
        model(name, d['parent'])
    for o in d.get('overrides', []):
        model(name, o['model'])
    for e in d.get('elements', []):
        if any(not -16 <= v <= 32 for v in e['from'] + e['to']):
            say('モデル', name, f"箱が -16〜32 の外 {e['from']} {e['to']}（ゲームが読み込めない）")
            break


def variants(v):
    for x in v if isinstance(v, list) else [v]:
        if 'model' in x:
            yield x['model']


for p in sorted((A / 'blockstates').glob('*.json')):
    d = load(p)
    for v in list(d.get('variants', {}).values()) + [x['apply'] for x in d.get('multipart', [])]:
        for n in variants(v):
            model(f'blockstates/{p.stem}', n)
for p in sorted((A / 'models/item').rglob('*.json')):
    model('models/item', 'ninkai:item/' + p.relative_to(A / 'models/item').with_suffix('').as_posix())

# ------------------------------------------------------------ 言葉
lang = {}
for lo in ('ja_jp', 'en_us'):
    lang[lo] = {}
    for p in sorted((ROOT / 'src/main/lang' / lo).glob('*.json')):
        for k, v in load(p).items():
            if k in lang[lo]:
                say('言語', f'{lo}/{p.name}', f'{k} が二重')
            lang[lo][k] = v
ja, en = lang['ja_jp'], lang['en_us']


def slots(s):
    s = s.replace('%%', '')
    return max([int(x) for x in re.findall(r'%(\d)\$', s)] + [len(re.findall(r'%[sd]', s))])


# まだ登録していない術の言葉は、下書きとして片方だけでもよい
draft = tuple(f'jutsu.ninkai.{i.replace("/", ".")}.' for i in master if i not in regs)
for k in sorted(ja.keys() ^ en.keys()):
    if (k + '.').startswith(draft) or k.endswith('.yomi') and k in ja:
        continue
    say('言語', k, '英語が無い' if k in ja else '日本語が無い')
for k in ja.keys() & en.keys():
    if slots(ja[k]) != slots(en[k]):
        say('言語', k, f'差し込みの数が日英で違う: {ja[k]} / {en[k]}')
for k, v in sounds.items():
    if v.get('subtitle') and v['subtitle'].startswith('subtitles.ninkai') and v['subtitle'] not in ja:
        say('言語', k, f'字幕 {v["subtitle"]} が無い')
for p, t in CODE.items():
    for m in re.finditer(r'(?:translatable|new FollowUp|\bfollow)\(\s*"([a-z0-9_.]*ninkai[a-z0-9_.]*)"\s*[,)]', t):
        if m[1] not in ja and not m[1].endswith('.'):
            say('言語', line(p, m.start()), f'{m[1]} が言語ファイルに無い')

# ------------------------------------------------------------ タグ
# 無いブロックやアイテムが一つでも混じると、ゲームはそのタグを丸ごと捨てる（minecraft:mineable/pickaxe なら世界中の石が掘れなくなる）
for p in sorted((RES / 'data').rglob('tags/**/*.json')):
    q = p.relative_to(RES / 'data').parts
    reg = q[2]
    if reg not in ('block', 'item'):
        continue
    for v in load(p).get('values', []):
        i, need = (v, True) if isinstance(v, str) else (v['id'], v.get('required', True))
        if not need:
            continue
        if i.startswith('ninkai:') and f'block.ninkai.{i[7:]}' not in ja and (reg == 'block' or f'item.ninkai.{i[7:]}' not in ja):
            say('タグ', '/'.join(q), f'{i} が無い（タグが丸ごと読み込まれない）')
        if i.startswith('#ninkai:') and not (RES / f'data/ninkai/tags/{reg}/{i[8:]}.json').exists():
            say('タグ', '/'.join(q), f'{i} が無い（タグが丸ごと読み込まれない）')

# ------------------------------------------------------------ 約束
for p, t in CODE.items():
    r = rel(p)
    if r.startswith(('client', 'mixin')):
        continue
    for m in re.finditer(r'^import (net\.minecraft\.client|dev\.kiso\.ninkai\.client|com\.mojang\.blaze3d)[\w.]*', t, re.M):
        say('サーバー安全', line(p, m.start()), f'共通コードが {m[0][7:]} を参照')
    if r.startswith('jutsu/pack'):
        for m in re.finditer(r'\.(hurt|setBlock|setBlockAndUpdate|destroyBlock|explode)\(', t):
            say('約束', line(p, m.start()), f'{m[1]}() を直接呼んでいる（Hit / Terrain を通す）')
        if r.startswith('jutsu/pack/') and p.parent.name != 'pack' and not re.search(r'class \w+ extends (?:\w*Mob|Entity|LivingEntity)\b', t):
            depth = 0
            for i, l in enumerate(t.split('\n')):
                if depth == 1 and re.match(r'\s+(?:private |protected |public )?(?!.*\b(?:static|abstract|record|enum|class|interface)\b)[\w<>\[\], .]+ \w+(?: = .*)?;$', l) and 'return' not in l:
                    say('約束', f'{r}:{i + 1}', f'術は全員で1個。詠唱ごとの状態は ctx.data へ: {l.strip()}')
                depth += l.count('{') - l.count('}')

# ------------------------------------------------------------ 止め忘れ
# 「離すまで続く」動き(loop: hold / loop)を NkAnim.play や ctx.anim で流したら、どこかで NkAnim.stop しないと、体が固まったまま戻らない
held = {}
for p in (A / 'nk_anims/player').rglob('*.json'):
    m = re.search(r'"loop"\s*:\s*"(hold|loop)"', p.read_text(encoding='utf-8')[:400])
    if m:
        held[p.relative_to(A / 'nk_anims/player').with_suffix('').as_posix()] = m[1]
PLAY = re.compile(r'(?:NkAnim\.play|\.anim)\([^;\n]*')
for k in sorted(held):
    q = re.compile(r'"(?:player/)?' + re.escape(k) + '"')
    plays, others = [], 0
    for p, t in CODE.items():
        for i, l in enumerate(t.split('\n')):
            if not q.search(l):
                continue
            if any(q.search(c[0]) for c in PLAY.finditer(l)):
                plays.append(f'{rel(p)}:{i + 1}')
            elif 'NkAnim.stop' in l or 'NkAnim.stop' in t:
                others += 1
    if plays and not others:
        say('止め忘れ', plays[0], f'{k} は離すまで続く動き。終わりで NkAnim.stop する（または一度きりの動きにする）')

args = [a for a in sys.argv[1:] if not a.startswith('-')]
n = 0
for kind, items in out.items():
    items = [i for i in dict.fromkeys(items) if not args or any(a in i for a in args)]
    if items:
        n += len(items)
        print(f'■ {kind} {len(items)}件')
        for i in items[:60]:
            print('  ' + i)
        if len(items) > 60:
            print(f'  … ほか {len(items) - 60}件')
todo = [i for i in master if i not in regs]
print(f'[lint] 指摘 {n}件。術 {len(regs)}/{len(master)}、音 {len(sounds)}、動き {len(clips)}、FX {len(fxids)}、モデル {len(models)}')
if '--todo' in sys.argv:
    by = defaultdict(list)
    for i in todo:
        by[i.split('/')[0]].append(i.split('/')[1])
    for s, v in by.items():
        print(f'  まだ無い {s}: {" ".join(v)}')
sys.exit(1 if n else 0)
