#!/usr/bin/env python3
"""里の人の名前・台詞・卵の絵・札（タグ）を書き出す。

    python3 tools/data/sato.py [卵の一覧.png]

台詞と名前は sato_kotoba.py を直す。門番と里の忍の強さは data/ninkai/ninkai/npc/sato_*.json を直に直す。"""
import json
import pathlib
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import npc  # noqa: E402
import sato_kotoba as S  # noqa: E402
from npc import DATA, FE, FE2, FE3, HONE, HONE2, KIN, KIN2, KIN3, RES, ROOT, SHU, SHU2, J, both, grid  # noqa: E402

KI, KI2, KI3 = (0xB8, 0x8A, 0x52), (0x86, 0x5C, 0x32), (0x4E, 0x34, 0x1E)
KURO, KURO2, KURO3 = (0x5A, 0x50, 0x52), (0x2E, 0x28, 0x2C), (0x1A, 0x16, 0x1A)
KAMI, KAMI2 = (0xF4, 0xEC, 0xD6), (0xD0, 0xC2, 0x9E)


def hito(cloth, hair, deco, skin=(0xE2, 0xB0, 0x84), eri=HONE, seed=0, style='mage', grey=False):
    """頭巾をかぶらない人の卵: 髪・顔・衣の三段。敵の卵（頭巾と細い目）とひと目で違うように"""
    rng = np.random.default_rng(seed)
    n = 32
    im = np.zeros((n, n, 4), np.uint8)

    def ramp(c):
        c = np.array(c, float)
        return [np.clip(c * k + b, 0, 255) for k, b in ((0.42, 0), (0.68, 0), (1.0, 0), (1.22, 12), (1.42, 30))]
    tk, ts, th = ramp(cloth), ramp(skin), ramp(hair)

    def rad(y):
        u = (y - 4) / 25
        return 0 if u < 0 or u > 1 else 10.6 * np.sin(np.pi * u ** 0.78) ** 0.56

    def put(x, y, col):
        if 0 <= x < n and 0 <= y < n:
            im[y, x] = (*[min(255, int(v)) for v in col], 255)

    def hairline(x):  # 前髪の下の縁
        d = abs(x + .5 - 16)
        return {'mage': 9 + d * .55 + (d > 6.6) * 4, 'sage': 10 + (d * 1.7) % 3 + (d > 6.2) * 6, 'pattsun': 12 + (d > 6.0) * 7, 'hage': 6.5 + (d > 7.4) * 7}[style]
    for y in range(n):
        for x in range(n):
            if abs(x + .5 - 16) > rad(y + .5):
                continue
            nx, ny = (x + .5 - 16) / 11, (y + .5 - 17) / 13
            l = 0.62 - 0.55 * nx - 0.6 * ny - 0.35 * (nx * nx + ny * ny)
            d = (((x + y) & 1) - .5) * .35
            if y < hairline(x):
                f = 0.16 * np.sin(x * 1.5 + y * .35)
                put(x, y, th[int(np.clip((l + f) * 3.9 + d, 0, 4))])
            elif y < 19 + abs(x + .5 - 16) * .12:
                put(x, y, ts[int(np.clip((l + .12) * 4.0 + d, 1, 4))])
            else:
                f = 0.18 * np.sin((x * 0.9 + y * 1.5) * 0.62)
                put(x, y, tk[int(np.clip((l + f + .1) * 4.2 + d, 0, 4))])
    # 襟: 右前（向かって y の字）
    for i in range(9):
        for w, c in ((0, eri), (1, np.array(eri, float) * .74)):
            put(12 + i + w - (i > 6), 19 + i, c)
            if i < 5:
                put(20 - i - w, 19 + i, c)
    # 目と眉、頬
    for x0 in (11, 18):
        for dx in range(3):
            put(x0 + dx, 14, KURO3)
        put(x0 + (0 if x0 < 16 else 2), 15, (0xF6, 0xF0, 0xE4))
        put(x0 + 1, 15, KURO2), put(x0 + (2 if x0 < 16 else 0), 15, KURO3)
        for dx in range(3):
            put(x0 + dx, 12, np.array(hair, float) * (0.9 if grey else .8))
        put(x0 + 1, 17, np.array(skin, float) * (1.0, .82, .78))
    put(15, 18, np.array(skin, float) * .66), put(16, 18, np.array(skin, float) * .66)
    deco(put, tk, rad, rng)
    a = im[..., 3] > 0
    edge = a & ~(np.roll(a, 1, 0) & np.roll(a, -1, 0) & np.roll(a, 1, 1) & np.roll(a, -1, 1))
    im[edge, :3] = (im[edge, :3] * 0.42).astype(np.uint8)
    return Image.fromarray(im)


def obi(y, c, c2):
    def f(put, tones, rad, rng):
        for x in range(32):
            for j in range(3):
                if abs(x + .5 - 16) < rad(y + j + .5):
                    put(x, y + j, np.array(c if j < 2 else c2, float) * (1.12 if x < 14 else .8 if x > 21 else 1))
    return f


AKA, KURE, AI, WARA, CHA = (0xB4, 0x3C, 0x2C), (0x8E, 0x2C, 0x34), (0x3E, 0x56, 0x7C), (0xD4, 0xB0, 0x68), (0x7A, 0x5A, 0x40)
KAMIKURO = (0x36, 0x2C, 0x2E)
mage = grid(13, 1, ['.bccb.', 'bcccbb', '.rrrr.', '.bccb.', 'bbccbb'], b=KURO3, c=KURO, r=SHU)
kanzashi = grid(9, 2, ['.kk........', 'kKKk.......', '.kk..bbbb..', '...sbcccb..', '....bbbbb..'], k=SHU2, K=(0xF0, 0x7A, 0x60), b=KURO3, c=KURO, s=KIN)
houki = grid(25, 5, ['..a..', '..b..'] * 6 + ['..r..', '.wWw.', '.WwW.', 'wWwWw', 'WwWwW', 'wWwWw', 'W.w.W'], a=KI, b=KI2, r=SHU2, w=WARA, W=(0x9A, 0x78, 0x3C))
kasa = lambda put, tones, rad, rng: [put(x, y, np.array(WARA, float) * (1.1 - .035 * (x - 6) if (x * 2 + y) % 5 else .68)) for y in range(2, 11) for x in range(32) if abs(x + .5 - 16) < 1.5 + (y - 2) * 1.55]
ha = grid(4, 21, ['..gg..', '.gGGg.', 'gGgGg.', '.ggg..', '..s...'], g=(0x4E, 0x86, 0x3E), G=(0x8A, 0xBE, 0x5C), s=(0x3A, 0x5E, 0x2A))
choumen = grid(18, 20, ['kkkkkk', 'pppppk', 'pippik', 'pppppk', 'piippk', 'pppppk', 'kkkkkk'], k=(0x34, 0x4C, 0x70), p=KAMI, i=KURO2)
fude = grid(24, 8, ['a', 'a', 'b', 'a', 'a', 'r', 'k', 'k'], a=KI, b=KI2, r=SHU, k=KURO3)
haori = lambda put, tones, rad, rng: [put(x, y, KIN if (y == 21 + abs(x - 16) // 9 or (x + y) % 11 == 0 and y > 23) else np.array(SHU2, float) * (1.15 if x < 10 else .8)) for y in range(20, 30) for x in range(32) if 6.2 < abs(x + .5 - 16) < rad(y + .5)]
kan = grid(13, 0, ['..kk..', '.kKKk.', '.rKKr.', 'bbbbbb'], k=KIN2, K=KIN, r=SHU, b=KURO3)
hige = grid(11, 17, ['.wwwwwwww.', 'ww.wwww.ww', '..wWwwWw..', '..wwWwww..', '...wwWw...', '....ww....'], w=(0xE6, 0xE2, 0xDA), W=(0xB8, 0xB2, 0xAC))
hachimaki = lambda put, tones, rad, rng: [put(x, y, np.array(KAMI if y == 10 else KAMI2, float) * (1 if x < 20 else .84)) for y in (10, 11) for x in range(32) if abs(x + .5 - 16) < rad(y + .5)] + [put(x, y, KAMI2) for x, y in ((26, 11), (27, 12), (27, 13), (28, 14), (26, 13), (26, 14), (27, 15))]
jingasa = lambda put, tones, rad, rng: [put(x, y, (SHU2 if y == 9 else KIN if (x in (15, 16) and y in (5, 6, 7)) or (y == 6 and x in (14, 17)) else KURO if x + y < 17 else KURO2)) for y in range(3, 10) for x in range(32) if abs(x + .5 - 16) < 2.5 + (y - 3) * 1.75]
yari = grid(24, 3, ['..f.', '.fFe', '.fFe', '.fFe', '..Fe', '..r.', '.rrr'] + ['..a.', '..b.'] * 9, f=(0xF2, 0xF6, 0xFA), F=FE, e=FE3, r=SHU, a=KI, b=KI2)
shinobi_zu = both(npc.rope(20, (SHU2, SHU, (0xF0, 0x7A, 0x50))), grid(12, 6, ['fffffffF', 'fFkkkkfe', 'eFfkkfFe'], f=FE, F=FE2, e=FE3, k=SHU), grid(23, 20, ['r..', 'rr.', '.rr', '.rR', '..R', '..r'], r=SHU, R=SHU2))

EGGS = {
    'satobito': hito(AI, KAMIKURO, both(mage, obi(25, WARA, KI2)), seed=1),
    'souji': hito(CHA, KAMIKURO, both(mage, obi(25, AI, (0x28, 0x38, 0x56)), houki), seed=2, style='sage'),
    'hyakushou': hito((0x5C, 0x74, 0x4C), KAMIKURO, both(kasa, ha), skin=(0xC8, 0x92, 0x64), seed=3),
    'okami': hito(KURE, KAMIKURO, both(kanzashi, obi(23, KIN, KIN2)), skin=(0xEE, 0xC4, 0x9C), seed=4, style='pattsun'),
    'ninmu_uke': hito((0x46, 0x4A, 0x5E), KAMIKURO, both(mage, choumen, fude), seed=5, style='sage'),
    'satoosa': hito(AKA, (0xC4, 0xBC, 0xB8), both(kan, haori), seed=6, style='pattsun', grey=True),
    'shishou': hito((0xD8, 0xD0, 0xC0), (0xD2, 0xCC, 0xC4), both(hige, obi(26, KURO2, KURO3)), eri=KURO2, seed=7, style='hage', grey=True),
    'deshi': hito((0xE4, 0xDE, 0xCE), KAMIKURO, both(hachimaki, obi(25, AKA, SHU2)), eri=(0x9A, 0x34, 0x28), seed=8, style='sage'),
    'monban': hito((0x42, 0x3C, 0x46), KAMIKURO, both(jingasa, obi(25, SHU, SHU2), yari), seed=9),
    'shinobi': npc.egg((0x44, 0x34, 0x3C), (0xF0, 0x9A, 0x3A), shinobi_zu, skin=(0xDA, 0xA6, 0x78), seed=10),
}
FIGHTERS = ('sato_monban', 'sato_no_shinobi')


def main():
    for i, im in EGGS.items():
        n = f'sato_{i}_spawn_egg'
        im.save(RES / f'assets/ninkai/textures/item/{n}.png')
        J(RES / f'assets/ninkai/models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'ninkai:item/{n}'}})
    for tag, ids in (('hitogata', ('satobito', *FIGHTERS)), ('kimete_humanoid', FIGHTERS)):
        f = DATA / f'tags/entity_type/{tag}.json'
        d = json.loads(f.read_text())
        ids = ['ninkai:' + i for i in ids]
        d['values'] = [v for v in d['values'] if v not in ids] + ids
        f.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n')

    for who in (S.ANY, S.YAMAZATO):
        for p in ('', 'ko_'):
            assert len({len(who[p + k]) for k in ('hanasu', 'kaesu', 'matome')}) == 1, p
    assert all(len(set(a.split())) == len(b.split()) == 40 for a, b in S.NA.values())
    for k, lang in enumerate(('ja_jp', 'en_us')):
        d = {'entity.ninkai.satobito': S.YAKU['satobito'][k], 'entity.ninkai.sato_monban': S.YAKU['monban'][k], 'entity.ninkai.sato_no_shinobi': S.YAKU['sato_no_shinobi'][k]}
        for i, n in S.YAKU.items():
            d[f'sato.yaku.{i}'] = n[k]
            if i == 'shouya':
                continue
            d[f'item.ninkai.sato_{i.replace("sato_no_", "")}_spawn_egg'] = (n[0] + 'のスポーンエッグ', n[1] + ' Spawn Egg')[k]
        d |= {'sato.plate': '%s・%s' if k == 0 else '%2$s of %1$s', 'people.ninkai.plate.sato': ('里の守り', 'Village Watch')[k], 'people.ninkai.band.sato': ('里の守り・忍レベル %s', 'Village Watch - Shinobi Lv. %s')[k]}
        d |= {f'settlement.ninkai.{v}.sub': t[k] for v, t in S.SUB.items()} | {f'settlement.ninkai.{v}': t[k] for v, t in S.NAME.items()}
        d |= {f'settlement.kind.{v}': t[k] for v, t in S.KIND.items()}
        d |= {f'sato.osa.{v}': n[k] for v, n in S.OSA.items()}
        d |= {f'sato.na.{s}.{j}': n for s, ns in S.NA.items() for j, n in enumerate(ns[k].split())}
        d |= {f'sato.say.{who}.{key}.{j}': t[k] for who, w in S.SAY.items() for key, ts in w.items() for j, t in enumerate(ts)}
        J(ROOT / f'src/main/lang/{lang}/sato.json', d)
        print(lang, len(d))
    if len(sys.argv) > 1:
        sh = Image.new('RGBA', (5 * 136, 276), (0x8B, 0x8B, 0x8B, 255))
        for j, e in enumerate(EGGS.values()):
            b = e.resize((128, 128), 0)
            sh.paste(b, (j % 5 * 136 + 4, j // 5 * 136 + 6), b)
        sh.save(sys.argv[1])


if __name__ == '__main__':
    main()
