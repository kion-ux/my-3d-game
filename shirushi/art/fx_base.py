"""エフェクト用のノイズと色階調を書き出す。"""
import json
import numpy as np
from PIL import Image
from kit import noise as N, color as C
from kit.paths import out


def noise_tex(size=256):
    x, y = N.grid(size, scale=1.0)
    cloud = N.norm(N.fbm(x * 4, y * 4, 0.3, 6, 11, 4))
    cell = N.norm(1 - np.minimum(1, N.worley(x * 7, y * 7, 5, 7)) * 0.75 - 0.25 * np.minimum(1, N.worley(x * 15, y * 15, 9, 15)))
    streak = N.norm(N.ridged(x * 5, y * 5, 0.7, 5, 23, 5))
    fine = np.random.default_rng(7).random((size, size))
    # 粒は隣と少しだけなじませて、縮小時の瞬きを抑える
    fine = N.norm(0.6 * fine + 0.4 * (np.roll(fine, 1, 0) + np.roll(fine, 1, 1)) / 2)
    a = np.stack([cloud, cell, streak, fine], -1)
    Image.fromarray((a * 255).round().astype(np.uint8), 'RGBA').save(out('textures/fx/noise.png'))


# 名前: 熱0(消え際) → 熱1(芯)
RAMPS = {
    'white':       C.gradient([(0, '#FFFFFF'), (1, '#FFFFFF')]),
    # 炎：煤→臙脂→朱→橙→黄→白
    'fire':        C.gradient([(0, '#1A0806'), (.14, '#4A0E0A'), (.32, '#B32412'), (.52, '#FF5A1F'), (.72, '#FFA233'), (.88, '#FFDD7A'), (1, '#FFF8E0')]),
    'fire_toon':   C.toon([(0, '#2A0A08'), (.16, '#8E1B10'), (.36, '#E63E17'), (.58, '#FF8A26'), (.78, '#FFD057'), (.92, '#FFF6D2')]),
    'ember':       C.gradient([(0, '#3A0D05'), (.4, '#E0421A'), (.75, '#FF9A3A'), (1, '#FFE9A8')]),
    'explosion':   C.toon([(0, '#1B1416'), (.2, '#3A2528'), (.38, '#7C2517'), (.54, '#E24A1B'), (.7, '#FF9B2E'), (.86, '#FFE07C'), (.95, '#FFFBEA')]),
    'smoke_dark':  C.gradient([(0, '#15110F'), (.35, '#2B2422'), (.7, '#574B45'), (1, '#8E8078')]),
    'smoke_light': C.gradient([(0, '#5B5F6B'), (.4, '#8F949E'), (.75, '#C9CCD0'), (1, '#F4F1EA')]),
    'smoke_toon':  C.toon([(0, '#5E6472'), (.3, '#8C93A1'), (.55, '#BCC2C9'), (.8, '#F0EEE8')]),
    'dust':        C.gradient([(0, '#4A3A28'), (.45, '#8C7250'), (.8, '#C4A778'), (1, '#E9D6AE')]),
    'ink':         C.gradient([(0, '#4B443F'), (.25, '#28221F'), (.6, '#15110F'), (1, '#0A0807')]),
    'ink_violet':  C.gradient([(0, '#6B4FA0'), (.3, '#3B2A63'), (.65, '#1A1230'), (1, '#0B0714')]),
    'shadow_glow': C.gradient([(0, '#1B1130'), (.4, '#4B3191'), (.75, '#9A74E8'), (1, '#E9DBFF')]),
    # 水：藍→群青→浅葱→白（浮世絵の藍）
    'water':       C.gradient([(0, '#0B1E3F'), (.3, '#12467F'), (.55, '#2583BE'), (.78, '#74C6E4'), (1, '#F2FBFF')]),
    'water_toon':  C.toon([(0, '#0F2A55'), (.28, '#1B5A97'), (.52, '#3D9BCB'), (.74, '#9AD7E8'), (.9, '#FBFEFA')]),
    'foam':        C.gradient([(0, '#7FB9D3'), (.5, '#D3EDF4'), (1, '#FFFFFF')]),
    'ice':         C.gradient([(0, '#1C3F73'), (.35, '#4F8FCB'), (.7, '#A9DDF5'), (1, '#FFFFFF')]),
    'wind':        C.gradient([(0, '#2C6B57'), (.4, '#62B493'), (.75, '#BDF0D6'), (1, '#FFFFFF')]),
    'leaf':        C.gradient([(0, '#23401F'), (.5, '#5E8F3A'), (1, '#CFE08A')]),
    'maple':       C.gradient([(0, '#5E1418'), (.45, '#C2371F'), (.8, '#F0862E'), (1, '#FFD27A')]),
    'bolt':        C.gradient([(0, '#2B1A66'), (.35, '#6A4FE0'), (.7, '#B9A4FF'), (1, '#FFFFFF')]),
    'bolt_gold':   C.gradient([(0, '#5C3A0A'), (.4, '#E0A028'), (.75, '#FFE27A'), (1, '#FFFFFF')]),
    'rock':        C.gradient([(0, '#2C241E'), (.35, '#5A4A3B'), (.7, '#8F7A60'), (1, '#C9B696')]),
    'gold':        C.gradient([(0, '#4A2A08'), (.4, '#B8791F'), (.75, '#F0C35A'), (1, '#FFF6D0')]),
    'vermilion':   C.gradient([(0, '#4A0B08'), (.4, '#B32A1A'), (.75, '#E8543A'), (1, '#FFD9C8')]),
    'blossom':     C.gradient([(0, '#B0567A'), (.5, '#F0A6BE'), (1, '#FFF2F5')]),
    'paper':       C.gradient([(0, '#8C7A58'), (.5, '#D9C79C'), (1, '#F6EEDB')]),
    'ki':          C.gradient([(0, '#123A5E'), (.4, '#2FA0C8'), (.75, '#A6F0F0'), (1, '#FFFFFF')]),
    'blood_moon':  C.gradient([(0, '#160406'), (.4, '#6A0E14'), (.75, '#D8412B'), (1, '#FFD0A8')]),
}


def ramps():
    h = 64
    img = np.zeros((h, 256, 3))
    idx = {}
    for i, (k, v) in enumerate(RAMPS.items()):
        img[i] = v
        idx[k] = i
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGB').convert('RGBA').save(out('textures/fx/ramps.png'))
    out('textures/fx/ramps.json').write_text(json.dumps({'height': h, 'ramps': idx}, indent=1))


if __name__ == '__main__':
    noise_tex()
    ramps()
    print('noise / ramps:', len(RAMPS))
