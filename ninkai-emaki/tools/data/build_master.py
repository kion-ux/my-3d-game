#!/usr/bin/env python3
"""忍術マスターを検証し、印の列を割り当てて jutsu_master.json と docs/JUTSU.md を出力する。"""
import collections, hashlib, json, os, random, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, here)
import jutsu_dsl
import jutsu_master_1, jutsu_master_2  # noqa: F401  (ENTRIES を積む)
# 12/26 追加分: 属性ごとに 20 術。前の 150 術の印を変えないように、必ず後ろへ積む
import plus_katon, plus_futon, plus_raiton, plus_doton, plus_suiton  # noqa: F401
import plus_mokuton, plus_eiton, plus_hyoton, plus_saton, plus_yoton  # noqa: F401
import plus_teiban  # noqa: F401  (12/27 忍者物の定番の型。属性以外の5系統へ4術ずつ)
import plus_kenjutsu  # noqa: F401  (12/28 剣術16術。印は無い)

SIGNS = ['NE', 'USHI', 'TORA', 'U', 'TATSU', 'MI', 'UMA', 'HITSUJI', 'SARU', 'TORI', 'INU', 'I']
KANJI = dict(zip(SIGNS + ['GASSHO'], '子丑寅卯辰巳午未申酉戌亥合'))
# 系統ごとの「結び」の印。最後の印を見れば系統が分かる
FINAL = dict(katon='TORA', futon='TORI', raiton='USHI', doton='I', suiton='TATSU', kuchiyose='SARU', mokuton='MI',
             eiton='NE', hyoton='U', saton='HITSUJI', fuuin='INU', yoton='UMA', ninpo='GASSHO', doujutsu='HITSUJI')
LEN = dict(E=1, D=2, C=3, B=4, A=5, S=7)
LEN_EYE = dict(E=1, D=1, C=2, B=2, A=3, S=4)  # 瞳術は眼で放つので印が短い
SCHOOL_JA = dict(katon='火遁', futon='風遁', raiton='雷遁', doton='土遁', suiton='水遁', kuchiyose='口寄せ', mokuton='木遁', taijutsu='体術',
                 eiton='影遁', hyoton='氷遁', saton='砂遁', fuuin='封癒術', yoton='熔遁', ninpo='忍法', doujutsu='瞳術', kenjutsu='剣術')
E = jutsu_dsl.ENTRIES
errors = []
count = collections.Counter(e['school'] for e in E)
ELEMENTS = ('katon', 'futon', 'raiton', 'doton', 'suiton', 'mokuton', 'eiton', 'hyoton', 'saton', 'yoton')
if len(E) != 386: errors.append(f'総数 {len(E)} != 386')
for s, n in count.items():
    if n != (30 if s in ELEMENTS else 16 if s == 'kenjutsu' else 14): errors.append(f'{s}: {n} 術')
for key in ('id', 'ja', 'en'):
    for v, n in collections.Counter(e[key] for e in E).items():
        if n > 1: errors.append(f'{key} 重複: {v}')
used = set()
for e in E:
    s = e['school']
    if s in ('taijutsu', 'kenjutsu'):
        e['signs'] = []
        continue
    n = (LEN_EYE if s == 'doujutsu' else LEN)[e['rank']]
    rnd = random.Random(int(hashlib.sha256(e['id'].encode()).hexdigest(), 16))
    for _ in range(10000):
        seq = [FINAL[s]]
        while len(seq) < n:
            c = rnd.choice([x for x in SIGNS if x != seq[0] and x != FINAL[s]])
            seq.insert(0, c)
        if e['rank'] == 'S' and s not in ('ninpo', 'doujutsu'):
            seq[0] = 'GASSHO'  # 奥義は合掌から始まる
        if tuple(seq) not in used: break
    else:
        errors.append(f'印が割り当てられない {e["id"]}')
    used.add(tuple(seq))
    e['signs'] = seq
if errors:
    sys.exit('\n'.join(errors))
json.dump(E, open(os.path.join(here, 'jutsu_master.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
KIND = dict(INSTANT='即時', CHARGE='溜め', CHANNEL='持続', TOGGLE='切替', MODE='術装')
md = ['# 忍術一覧（属性10系統 × 30術 ＋ そのほか5系統 × 14術 ＋ 剣術16術 = 386種）', '', '印は「子丑寅卯辰巳午未申酉戌亥」と「合（合掌）」。最後の印は系統ごとに決まっています。', '']
for s in SCHOOL_JA:
    md += [f'## {SCHOOL_JA[s]}', '', '| 術 | 等級 | 方式 | 印 | チャクラ | CT(秒) | 効果 |', '|---|---|---|---|---|---|---|']
    for e in (x for x in E if x['school'] == s):
        signs = ''.join(KANJI[x] for x in e['signs']) or '—'
        cost = str(e['chakra']) + (f"＋{e['upkeep']}/秒" if e.get('upkeep') else '')
        md.append(f"| **{e['ja']}**（{e['yomi']}） | {e['rank']} | {KIND[e['type']]} | {signs} | {cost} | {e['cooldown'] / 20:g} | {e['desc']} |")
    md.append('')
open(os.path.join(here, '../../docs/JUTSU.md'), 'w', encoding='utf-8').write('\n'.join(md))
print('OK', len(E), 'jutsu;', 'ranks', dict(collections.Counter(e['rank'] for e in E)), 'types', dict(collections.Counter(e['type'] for e in E)))
print('poses', dict(collections.Counter(e['pose'] for e in E)))
