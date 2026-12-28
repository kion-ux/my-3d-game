"""色の段(ランプ)。どれも暗→明で、影は青紫へ、明部は黄や白へ色相をずらしてある。"""
import numpy as np
from .core import ramp, hexrgb

# --- 力(光るもの)。最後の1〜2段が白熱した芯
FIRE = ramp('#4a0c18 #8c1420 #c92a1c #f0531a #ff8520 #ffb836 #ffe272 #fffbe2')
EMBER = ramp('#3a0a14 #7a1418 #b8301a #ee6a20 #ffb548')
BLUEFIRE = ramp('#12205c #1f4aa8 #2f86e0 #62c4ff #b4ecff #ffffff')
BOLT = ramp('#2a1f86 #4b46d2 #6f7cff #9db8ff #d2e6ff #ffffff')
VIOLET = ramp('#1e1450 #3a2a94 #6448d8 #9a7cff #cdbcff #ffffff')
WATER = ramp('#0b1f4e #123a7c #1a5cb0 #2a86d8 #4cb0f0 #8ad8fa #d2f6ff #ffffff')
DEEP = ramp('#071434 #0c2656 #123c7c #1c589e #2f7cc0 #5aa6da')
FOAM = ramp('#3f7ec0 #7cbbe6 #b9e4f6 #e6f8ff #ffffff')
WIND = ramp('#0f4a48 #1a766c #34a892 #6ad8ba #b0f4dc #f4fffa')
ICE = ramp('#17386e #2a62a0 #4a96cc #7cc8ea #b2e8f8 #e2faff #ffffff')
LAVA = ramp('#4a0a0a #96180c #d83c0c #ff7412 #ffb02c #ffe676 #fffde0')
SHADOW = ramp('#0a0714 #160f2a #281a48 #40296e #6340a0 #9068cc #c8a4f4')
SPIRIT = ramp('#4a1040 #8a1f68 #c83c90 #ee70b8 #ffaeda #ffe8f6')
HEAL = ramp('#0f4a38 #1e8258 #44b878 #8ae49c #ccfac4 #ffffff')
SEAL = ramp('#4a0a14 #8a1620 #c62a2c #ea5a44 #ff9a70 #ffe0b8')
GOLDEN = ramp('#6a3410 #a8621a #dc9428 #f8c44c #ffe890 #fffbe0')

# --- 素材
SKIN = ramp('#4c2230 #7e3e3a #b06a50 #d8966c #f0bc8c #fcdcb0')
SKINPALE = ramp('#503048 #84586a #b88a8c #dcb4a4 #f2d6c0 #fff0dc')
NAVY = ramp('#0e1022 #181d3a #242d56 #344274 #4c6098 #7690c0')
CLOTH = ramp('#121118 #1e1d2a #2d2c3e #413f56 #5e5a74 #8a84a0')
RED = ramp('#35091c #6a1322 #9e2226 #cc3e2e #e86c48 #f8a478')
BANDAGE = ramp('#544a52 #857868 #b0a286 #d6cba8 #efe7cc #fffaea')
IRON = ramp('#1a1c2a #30354a #4e566c #788496 #a8b4c0 #dce6ea #ffffff')
GOLD = ramp('#3e2014 #704018 #a66c22 #d29e3c #f0cc68 #fff2b0')
WOOD = ramp('#24121a #44241e #6c4028 #946038 #ba8850 #dcb47c')
WASHI = ramp('#6a5650 #9c8468 #c8b08a #e6d6b0 #f6ecd0 #fffaee')
LEATHER = ramp('#241218 #44241c #6c4024 #985f34 #c08a50')
STONE = ramp('#1e1a26 #37313c #564c50 #7a6c66 #a29280 #cabca0')
EARTH = ramp('#2a1518 #4e2a1e #7c4826 #aa6c34 #d49a50 #f2ca82')
SAND = ramp('#3e2a24 #6e4e34 #a07c4a #cca866 #e8cc8c #fbeabc')
SMOKE = ramp('#1c161c #332a30 #51464a #746868 #9c9088 #c8beb0')
MIST = ramp('#24344c #3e5470 #627c98 #8ea6ba #bccfda #e8f2f4')
SNOW = ramp('#3a5684 #6488b4 #94b8d8 #c4def0 #e8f6fc #ffffff')
LEAF = ramp('#0f2a1c #1c4a20 #347228 #5c9e30 #92c844 #d0ec7c')
SAKURA = ramp('#6a2048 #a83c6c #dc6c94 #f49cb4 #fcccd8 #fff2f4')
BONE = ramp('#40303a #6e5a54 #a08c78 #ccbca0 #ece2c8 #fffbec')
FURW = ramp('#3c3c58 #64688a #969cb6 #c4cad8 #e8ecf0 #ffffff')
INK = ramp('#07060c #100e18 #1c1a28 #2c2a3c #444058')
ROOF = ramp('#0e1424 #1a2438 #2a384e #405468 #66808e')
BLACK = '#0c0812'

# --- 系統の3色 (School.java と同じ値)
SCHOOL = {
    'katon': (0x7A1408, 0xFF5A1E, 0xFFD36B), 'futon': (0x14584F, 0x5FE0C0, 0xE6FFF5),
    'raiton': (0x2A2378, 0x7C8CFF, 0xEAF2FF), 'doton': (0x54331A, 0xC98A3C, 0xF6D79A),
    'suiton': (0x0E3A78, 0x3AA0F0, 0xC9F4FF), 'kuchiyose': (0x6B3A12, 0xE8B04A, 0xFFF0C4),
    'mokuton': (0x2C4A17, 0x7BC043, 0xE2F7A6), 'taijutsu': (0x6E2A1E, 0xF08A5D, 0xFFE9D2),
    'eiton': (0x1B1030, 0x8A5CC8, 0xD9B8FF), 'hyoton': (0x245A86, 0x7FD8F5, 0xF2FDFF),
    'saton': (0x5C4A2C, 0xDDB765, 0xFFEFC2), 'fuuin': (0x5E1016, 0xD8433B, 0xFFE3B8),
    'yoton': (0x3A0C06, 0xFF7A1A, 0xFFF08A), 'ninpo': (0x2B2A33, 0xE9E2D0, 0xFFFFFF),
    'doujutsu': (0x4A0F3E, 0xD04A9A, 0xFFC4E6),
    'kenjutsu': (0x1A2638, 0xA9BCD0, 0xF4FAFF),
    'hiden': (0x16121A, 0xB3263A, 0xF6E6C4),
}

# 背景の墨。系統の暗色を青紫へ寄せた 6 段
BG = {
    'katon': ramp('#12070f #210a14 #360d18 #52121a #74201c #9a3420'),
    'futon': ramp('#060f16 #0a1c22 #0e2d32 #144444 #1e6058 #328074'),
    'raiton': ramp('#080716 #0f0d28 #191640 #26215e #383282 #524ea6'),
    'doton': ramp('#100a0e #1e1214 #321e1a #4c2f20 #6c462a #8e6238'),
    'suiton': ramp('#050a1a #08142e #0c2248 #113568 #1a4e8a #2c6eaa'),
    'kuchiyose': ramp('#120a0e #22120f #3a2012 #573318 #7a4c20 #9e6a2e'),
    'mokuton': ramp('#080e10 #0e1a14 #172c18 #24431c #366024 #528034'),
    'taijutsu': ramp('#140910 #251018 #3e1a1e #5c2a26 #803f30 #a65a40'),
    'eiton': ramp('#07050e #0f0a1c #1a122e #2a1d48 #3e2c66 #584288'),
    'hyoton': ramp('#060c1c #0b1932 #122c4e #1c456e #2c648e #4688ae'),
    'saton': ramp('#100c12 #1e1718 #342820 #4e3e2a #6e5a38 #92784a'),
    'fuuin': ramp('#110610 #200a16 #360e1a #52131e #722024 #96362e'),
    'yoton': ramp('#0e0508 #1c080a #300c0c #4a130e #6a2010 #903614'),
    'ninpo': ramp('#0a0a10 #14141c #22212c #353340 #4c4a58 #6a6674'),
    'doujutsu': ramp('#0e0614 #1c0a22 #301034 #4a184a #6a2662 #8e3c7e'),
    'kenjutsu': ramp('#080a12 #0f1420 #1a2333 #28364c #3c4f6a #5c7390'),
    'hiden': ramp('#0b080e #17121a #2a1c26 #47222c #6c2a30 #94423a'),
}
# 縁取りの色(背景より暗い同系色)
EDGE = {k: v[0] * .75 for k, v in BG.items()}


def school(name):
    d, m, b = SCHOOL[name]
    return hexrgb(d), hexrgb(m), hexrgb(b)
