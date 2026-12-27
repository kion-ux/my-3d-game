"""忍者物の定番の型20術の画像。使い方: python3 tools/fx/teiban.py [名前…]

tsudzuri … 起爆札・千枚綴りの札。四枚で一組、右端は裏（64×128 が横に5つ）。爆の朱墨に、綴じ穴・赤い綴じ紐・通し番号
"""
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai')
TEX = os.path.join(ASSETS, 'textures/jutsu/teiban')
sys.path.insert(0, os.path.join(os.path.dirname(HERE), 'fxart'))


def tsudzuri():
    from sprites.seal import talisman
    out = np.zeros((128, 320, 4), np.float32)
    for i, ban in enumerate(((0,), (-4, 4), (-5, 0, 5), 'x')):
        a = talisman((('爆', -.06, .33),), '火', 71 + i * 7)[:, 32:96].copy()
        a[11:28, 23:41] = np.where(a[11:28, 23:41, 3:] > 0, (.66, .13, .11, 1), 0)   # 朱の判に、白抜きの番号（一 二 三 十）
        for y in ((0,) if ban == 'x' else ban):
            w = 6 if y != -4 and y != 0 or ban == (0,) or ban == 'x' else 4
            a[19 + y:21 + y, 32 - w:32 + w] = (.97, .92, .82, 1)
        if ban == 'x':
            a[13:27, 31:33] = (.97, .92, .82, 1)
        for x in (-1, 1):                       # 綴じ穴と、そこを通る赤い紐（上下の札へつながる）
            for y0, y1 in ((6, 15), (113, 122)):
                cx = 32 + x * 17
                a[y0:y1, cx - 1:cx + 1] = (.70, .12, .10, 1)
                a[y0:y1, cx + 1] = (.36, .05, .06, 1)
            for y in (14, 113):
                cx = 32 + x * 17
                a[y - 1:y + 2, cx - 2:cx + 3] = (.16, .10, .09, 1)
                a[y, cx - 1:cx + 1] = (.80, .20, .15, 1)
        out[:, i * 64:(i + 1) * 64] = a
    # 裏: 墨と朱がうっすら透けるだけの紙。綴じ紐はこちらにも出る
    a = out[:, :64][:, ::-1].copy()
    sumi = (a[..., 3] > 0) & ((a[..., :3].max(-1) < .55) | (a[..., 0] - a[..., 1] > .28))
    sumi[:18, :] &= (np.abs(np.arange(64) - 31.5) < 12)[None]
    sumi[110:, :] &= False
    sumi[10:29, 22:42] = True
    kami = a[30:44, 6:58, :3].reshape(-1, 3)
    iro = kami[np.random.default_rng(5).integers(0, len(kami), a.shape[:2])]
    iro = (iro + np.roll(iro, 1, 0) + np.roll(iro, 1, 1) + np.roll(iro, -1, 0)) / 4
    k = np.where(sumi, .13, 0)[..., None]
    a[..., :3] = np.where(sumi[..., None], iro * (1 - k) + np.minimum(a[..., :3], .5) * k, a[..., :3]) * .95
    out[:, 256:] = a
    save('tsudzuri', out)


def save(name, a):
    os.makedirs(TEX, exist_ok=True)
    p = os.path.join(TEX, name + '.png')
    Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA').save(p, optimize=True)
    print(p)


ALL = dict(tsudzuri=tsudzuri)

if __name__ == '__main__':
    for n in sys.argv[1:] or ALL:
        ALL[n]()
