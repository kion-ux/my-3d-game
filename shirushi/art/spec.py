"""企画書（docs/企画書/全文.md）の台帳を読む唯一の入口。ゲーム用データもここから書き出す。"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TEXT = (ROOT / 'docs/企画書/全文.md').read_text(encoding='utf-8')
HEAD = {
    'J': ['id', 'name', 'school', 'rank', 'use', 'seals', 'cost', 'cooldown', 'source', 'effect', 'counter', 'look', 'summon'],
    'E': ['id', 'name', 'kind', 'place', 'behavior', 'interact', 'look'],
    'W': ['id', 'name', 'kind', 'unlock', 'use', 'weak', 'look'],
    'L': ['id', 'name', 'terrain', 'build', 'trial', 'reward'],
}
SCHOOL = {'火': 'fire', '水': 'water', '風': 'wind', '土': 'earth', '雷': 'thunder', '幻惑': 'illusion',
          '隠密・体術': 'stealth', '医療・感知': 'medic', '封印・禁術': 'seal', '召喚': 'summon'}
RANK = {'入門': 'nyumon', '初伝': 'shoden', '中伝': 'chuden', '秘伝': 'hiden', '奥義': 'ougi'}
SEAL = {'滴': 'shizuku', '環': 'wa', '灯': 'tomoshi', '牙': 'kiba', '羽': 'hane', '巌': 'iwao'}


def table(kind):
    out = []
    for line in TEXT.split('\n'):
        if re.match(rf'^{kind}\d{{2,3}}\|', line):
            c = [x.strip() for x in line.split('|')]
            assert len(c) == len(HEAD[kind]), line
            out.append(dict(zip(HEAD[kind], c)))
    return out


J, E, W, L = (table(k) for k in 'JEWL')
assert [len(x) for x in (J, E, W, L)] == [150, 150, 30, 36]


def export():
    """ゲームが読む術の台帳。数値と印順は企画書のまま。"""
    data = ROOT / 'mod/src/main/resources/data/shirushi/shirushi'
    data.mkdir(parents=True, exist_ok=True)
    rows = [{'id': j['id'], 'name': j['name'], 'school': SCHOOL[j['school']], 'rank': RANK[j['rank']], 'use': j['use'],
             'seals': [SEAL[s] for s in j['seals'].split('・')], 'cost': int(j['cost']), 'cooldown': int(j['cooldown']),
             'summon': None if j['summon'] == '―' else j['summon'], 'source': j['source'], 'effect': j['effect'], 'counter': j['counter']} for j in J]
    seqs = {tuple(r['seals']) for r in rows}
    assert len(seqs) == 150, '印順が重複しています'
    (data / 'jutsu.json').write_text(json.dumps(rows, ensure_ascii=False, indent=1), encoding='utf-8')
    print('jutsu.json', len(rows))


if __name__ == '__main__':
    export()
