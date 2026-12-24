"""色。人型や忍具と同じ階調（tools/nk/paint.py の Ramp と PALETTE）に、建材の色を足したもの。

    ramp('kogecha')(tone)   tone 0..1 → RGB。0.2=影 0.5=基調 0.8=明。影は青紫、明は黄へ転ぶ
"""
from nk.paint import PALETTE, Ramp, oklab, rgb, shades, unoklab  # noqa: F401
from nk.paint import ramp as _ramp

BUILD = {  # 名: (影, 基調, 明)
    # 木
    'kogecha': (0x1E1312, 0x3E2A22, 0x6B4D3A), 'sugi': (0x4B2F20, 0x8C6240, 0xC79C68), 'hinoki': (0x6E4A30, 0xB98A58, 0xE6C48C),
    'furuki': (0x3A332F, 0x6E635A, 0xA39686), 'itakabe': (0x2C1E1A, 0x5A4030, 0x8D6A4C), 'yakisugi': (0x0E0D13, 0x221F26, 0x4C4850),
    'nure': (0x2A1B18, 0x5B3A28, 0x94683F), 'shunuri': (0x5E1518, 0xB0332A, 0xE0684C),
    # 壁
    'shikkui': (0xAFA5A4, 0xEBE4D3, 0xFFFAEA), 'tsuchi_iro': (0x8E6C4E, 0xC9A67A, 0xE8D0A2), 'ainezu': (0x4A5A70, 0x7F92A3, 0xB4C2C4),
    'arakabe': (0x5E4430, 0x9A7450, 0xC8A377), 'hiboshi': (0x86604A, 0xBF9370, 0xE4C8A0),
    # 石
    'ishi_ao': (0x343844, 0x6A7078, 0xA6AAA4), 'ishi_cha': (0x443A38, 0x7C7068, 0xB4A892), 'ishi_nezu': (0x3E3E48, 0x77777A, 0xB6B2A6),
    'mikage': (0x5A5A64, 0x97959A, 0xCFCABE), 'tsuchimichi': (0x5A4230, 0x91714F, 0xBC9C70), 'shirakawa': (0xA8A49E, 0xDAD5C8, 0xF6F2E4),
    # 瓦
    'k_sumi': (0x14151D, 0x333743, 0x6E7680), 'k_shu': (0x4E1418, 0xA2382A, 0xDC7A50), 'k_aomidori': (0x0E3038, 0x1F6462, 0x5CA892),
    'k_kogecha': (0x24161A, 0x553A30, 0x93705A), 'k_rokushou': (0x2A5450, 0x5E9C86, 0xA2CDAA), 'k_wara': (0x4E3A28, 0x977648, 0xCDB078),
    # 草・紙・布
    'igusa': (0x6E7440, 0xA9AC68, 0xD4D094), 'igusa_furu': (0x7E6E40, 0xB9A468, 0xDDCB92), 'kami': (0xBDB09A, 0xEEE6D2, 0xFDF8EA),
    'takekawa': (0x6A5A2E, 0xB29A54, 0xE0CC88), 'aodake': (0x31502C, 0x5F8A46, 0x9CBE6C), 'susutake': (0x3A2618, 0x70502E, 0xA88350),
    'kon': (0x10152C, 0x1F2D55, 0x48618F), 'matsuba': (0x1C3428, 0x34584A, 0x6A8F72), 'kinari': (0xA8987A, 0xE0D3B4, 0xF7EFD8),
    'murasaki': (0x2A1C3A, 0x54386A, 0x8D6FA0), 'kuchiba': (0x6E3E18, 0xB87430, 0xE2AC60), 'enshu': (0x5E1518, 0xA82E28, 0xDC6A50),
    'dou': (0x5A2C1C, 0xA4603C, 0xDE9E68), 'kurogane': (0x17181E, 0x35373F, 0x6C7078), 'koke2': (0x2A3A20, 0x55703A, 0x8FA858),
}
PALETTE.update(BUILD)


def ramp(c, steps=9):
    """色名 / 0xRRGGBB / (影,基調,明) → 階調。steps は段数"""
    if isinstance(c, Ramp):
        return c
    r = _ramp(c)
    return r if r.steps == steps else _resample(c, steps)


_cache = {}


def _resample(c, steps):
    if (c, steps) not in _cache:
        t = PALETTE[c] if isinstance(c, str) and c in PALETTE else c if isinstance(c, tuple) else shades(c)
        _cache[c, steps] = Ramp(*t, steps=steps)
    return _cache[c, steps]
