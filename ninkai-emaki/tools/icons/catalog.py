#!/usr/bin/env python3
"""絵具箱の見本帳。 tools/icons/catalog.py out.png で全部品を1枚に描く(部品を直した時の確認にも使う)。"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from nkicon import *  # noqa: E402,F403
from nkicon import sheet  # noqa: E402

OUT = []


def t(name, f, school='ninpo', direct=False):
    ic = Icon(ink(school, 3))
    if direct:
        f(ic)
    else:
        l = Layer()
        f(l)
        l.rim('#ffffff', .45)
        l.outline(P.EDGE[school])
        ic.put(l)
    OUT.append((name, ic.image()))


for k, v in (('open', 'back'), ('open', 'palm'), ('spread', 'palm'), ('claw', 'back'), ('point', 'back'), ('seal', 'palm'), ('fist', 'back')):
    t(f'hand {k} {v}', lambda l: hand(l, k, (32, 50), 0, 1.05, view=v))
t('hand cup', lambda l: hand(l, 'cup', (14, 38), 0, 1.1, arm=None))
t('gassho', lambda l: gassho(l, (32, 52), 1.1))
for k in POSES:
    t(f'ninja {k}', lambda l: ninja(l, k, (32, 36), 1.3))
t('dragon_head', lambda l: dragon_head(l, (34, 34), 1.05, rmp=P.LEAF, horn=P.WOOD, mane=P.LEAF))
t('snake_head', lambda l: snake_head(l, (33, 30), 1.4, rmp=P.SNOW))
t('scaled_body', lambda l: scaled_body(l, [(4, 54), (24, 50), (22, 30), (42, 20), (58, 34)], [6, 12, 13, 12, 8], P.LEAF, belly=P.BONE, fin=P.GOLD))
t('wolf_head', lambda l: wolf_head(l, (33, 34), 1.2))
t('fox_head', lambda l: fox_head(l, at=(31, 36), scale=1.1))
t('hawk_head', lambda l: hawk_head(l, (32, 32), 1.3))
t('crow_head', lambda l: crow_head(l, at=(30, 32), scale=1.3, open_=.8))
t('toad_head', lambda l: toad_head(l, (32, 31), 1.15))
t('orca', lambda l: orca(l, (33, 32), 1.0, rot=-20), 'suiton')
t('wing', lambda l: (wing(l, (31, 40), -120, 32, P.FURW, flip=True), wing(l, (33, 40), -60, 32, P.FURW)))
t('blade+hilt', lambda l: (blade(l, (22, 44), (56, 8), 6), hilt(l, (22, 44), 133, 17)))
t('kunai', lambda l: kunai(l, (32, 32), -45, 1.7))
t('shuriken', lambda l: shuriken(l, (32, 32), 24, 20, 4))
t('shuriken n=6', lambda l: shuriken(l, (32, 32), 24, 0, 6, thin=.4))
t('chain', lambda l: chain(l, [(4, 50), (24, 44), (34, 24), (60, 12)], 6))
t('talisman', lambda l: talisman(l, (32, 32), 14, 22, 42, curl=.5), 'fuuin')
t('scroll', lambda l: scroll(l, (16, 44), (48, 20), 15), 'fuuin')
t('big_eye', lambda l: big_eye(l, (32, 32), 18, P.SPIRIT, -4), 'doujutsu')
t('torii', lambda l: torii(l, (32, 56), 44, 44), 'kuchiyose')
t('cloth_strip', lambda l: cloth_strip(l, [(4, 20), (22, 30), (40, 22), (62, 34)], [14, 16, 15, 8], P.RED))
t('rock', lambda l: rock(l, blob([(12, 40), (18, 18, 1), (34, 10), (50, 20, 1), (54, 42), (40, 54, 1), (20, 52)]), P.EARTH, 3), 'doton')
t('rock glow', lambda l: rock(l, blob([(12, 40), (18, 18, 1), (34, 10), (50, 20, 1), (54, 42), (40, 54, 1), (20, 52)]), P.STONE, 3, glow=P.LAVA), 'yoton')
t('ice', lambda l: ice(l, blob([(12, 40, 1), (18, 18, 1), (34, 10, 1), (50, 20, 1), (54, 42, 1), (40, 54, 1), (20, 52, 1)]), 3), 'hyoton')
t('crystal', lambda l: [crystal(l, b, e, w) for b, e, w in (((36, 58), (54, 20), 9), ((26, 58), (12, 22), 9), ((32, 60), (32, 6), 13))], 'hyoton')
t('leaf', lambda l: [leaf(l, c, a, L, L * .42) for c, a, L in (((22, 40), -40, 30), ((44, 30), 20, 26), ((30, 16), 160, 18))], 'mokuton')
t('petal', lambda l: [petal(l, (32 + math.cos(math.radians(a)) * 13, 32 + math.sin(math.radians(a)) * 13), a, 22, 17) for a in range(-90, 270, 72)], 'mokuton')
t('flame', lambda l: flame(l, [([(32, 58), (26, 40), (36, 24), (31, 5)], 24), ([(24, 58), (12, 44), (16, 28)], 13), ([(42, 58), (52, 44), (48, 26)], 13)]), 'katon')
t('smoke', lambda l: smoke(l, [(18, 40, 14), (44, 38, 14), (32, 24, 14)]), 'katon')
t('stream', lambda l: stream(l, [(2, 50), (22, 46), (36, 22), (62, 14)], [6, 14, 14, 6]), 'suiton')
t('crest', lambda l: crest(l, [(6, 46), (24, 26), (44, 22), (58, 36)], 13, 7, 3, lean=30), 'suiton')
t('gust', lambda l: [gust(l, arc((32, 34), r, a, a + 150), w) for r, a, w in ((24, 180, 8), (16, 20, 7), (9, 200, 5))], 'futon')
t('bolt+forks', lambda i: (lambda p: bolt(i, [(p, [5, 3])] + forks(p, 4, 15, 2)))(jag((12, 4), (50, 60), 7, 7, 4)), 'raiton', True)
t('flare', lambda i: flare(i, (32, 32), 26, n=12, seed=3), 'raiton', True)
t('brush/swoosh', lambda i: [swoosh(i, arc((32, 40), r, 190, 350), [r * .4, r * .5, r * .3], P.WASHI, r, .6) for r in (28, 14)], 'ninpo', True)
t('moon', lambda i: moon(i, (32, 32), 20, crescent=(8, -5)), 'eiton', True)

sheet.sheet(OUT, sys.argv[1] if len(sys.argv) > 1 else 'catalog.png', 8, 3)
