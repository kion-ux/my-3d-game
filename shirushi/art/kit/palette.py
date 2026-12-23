"""色見本。暗→明の段。影は青緑〜紫へ、光は黄へ、必ず色相をずらしてある。"""
import numpy as np
from .color import rgb, ramp as _ramp


class Ramp:
    """暗→明の色の段。"""

    def __init__(self, *hexes):
        self.c = np.array([rgb(h) if isinstance(h, str) else h for h in hexes], float)

    @staticmethod
    def of(base, n=7, **kw):
        """一色から段を作る（間に合わせ用。主役の素材は手で色を選ぶ）。"""
        return Ramp(*_ramp(base, n, **kw))

    def mix(self, other, t):
        """別の段へ寄せる。"""
        x = np.linspace(0, 1, len(self.c))
        o = np.stack([np.interp(x, np.linspace(0, 1, len(other.c)), other.c[:, k]) for k in range(3)], -1)
        return Ramp(*(self.c * (1 - t) + o * t))


# ---- 布・紙・墨 ----
INDIGO = Ramp('#0D1322', '#152036', '#1F2F4C', '#2D4367', '#416088', '#6086AA', '#8FB2C8')       # 藍布
TEAL = Ramp('#0A1B21', '#112E36', '#173E42', '#205457', '#2F6E6C', '#4B8F88', '#7FB8AC')         # 深緑青
VERMILION = Ramp('#360D16', '#58161A', '#80241E', '#A63A24', '#CB4E30', '#E27A50', '#F4B088')    # 朱
MADDER = Ramp('#230B18', '#3D121F', '#5C1D28', '#7D2D34', '#A04645', '#C26E62', '#DFA28F')       # 茜
CREAM = Ramp('#5F5350', '#857465', '#A9967D', '#C9B798', '#E3D5B6', '#F2E9D2', '#FDF9EC')        # 生成りの布
PAPER = Ramp('#6B5850', '#917B69', '#B49E83', '#D2BF9F', '#E8D9BA', '#F4EBD5', '#FEFAEE')        # 和紙
INK = Ramp('#06080D', '#0D1118', '#161C24', '#222B33', '#334047', '#4D5C60', '#74827F')          # 墨・黒布
CHARCOAL = Ramp('#141217', '#201D22', '#2F2B30', '#423D40', '#5A5453', '#7B736D', '#A29A8E')     # 炭色の布
MOSSCLOTH = Ramp('#161D16', '#232F20', '#34442B', '#4A5D38', '#667A4A', '#8B9C64', '#B5C08A')    # 苔色の布
# ---- 藁・木・縄・革 ----
STRAW = Ramp('#38271D', '#574027', '#7B5E35', '#A17F48', '#C4A462', '#DEC788', '#F3E6B9')
OLDSTRAW = Ramp('#2C231E', '#473A2C', '#66553C', '#857250', '#A5936B', '#C4B48B', '#E0D5B2')     # 古い藁・竹笠
BAMBOO = Ramp('#2B2A17', '#474423', '#6B6530', '#928A44', '#B7AE62', '#D5CE8A', '#EEEABB')
SPRUCE = Ramp('#1C1314', '#30201B', '#493225', '#654731', '#826042', '#A17E59', '#C3A37B')       # トウヒ
HINOKI = Ramp('#4A3026', '#6E4B35', '#946D49', '#B8905F', '#D4B17D', '#E8CFA1', '#F7E9C8')       # 檜
DARKWOOD = Ramp('#120D10', '#1F1617', '#30221F', '#443128', '#5C4535', '#786048', '#9A8465')
ROPE = Ramp('#3C2C22', '#5B4632', '#7F6646', '#A3895F', '#C3AB7E', '#DDCAA1', '#F3E8C9')         # 麻縄
LEATHER = Ramp('#1E1213', '#351F1A', '#513023', '#70462F', '#91623F', '#B38559', '#D4B083')
# ---- 金属・石・陶 ----
STEEL = Ramp('#10141D', '#1F2732', '#34404D', '#526170', '#7C8D98', '#B3C1C4', '#F0F6F1')        # 鋼
IRON = Ramp('#121318', '#1F2127', '#30343B', '#474D54', '#646B70', '#8A908F', '#B8BAB3')         # 黒鉄
COPPER = Ramp('#321619', '#542823', '#7E402D', '#A9623E', '#CB8A58', '#E8B984', '#FCE6C0')       # 銅
PATINA = Ramp('#0F2A2D', '#1C4644', '#2D665F', '#48897B', '#70AD98', '#A2CDB6', '#D5EBD8')       # 緑青
BRASS = Ramp('#33200F', '#573A17', '#825C22', '#AE8433', '#D4AE52', '#EFD486', '#FDF3C6')        # 真鍮
GOLD = Ramp('#472411', '#784619', '#AC7324', '#DA9F39', '#F5CA64', '#FDE79F', '#FFFAE0')         # 金継ぎ
PORCELAIN = Ramp('#56606E', '#808994', '#AAB0B4', '#CFCFCA', '#E9E5DA', '#F8F4E9', '#FFFFFB')    # 白陶
STONE = Ramp('#1D2126', '#2F353A', '#454C4F', '#5F6766', '#7E8580', '#A1A69D', '#C6C9BD')
MOSS = Ramp('#0F1B14', '#1B2D1C', '#2B4425', '#40602F', '#5F7F3E', '#869F55', '#B4C07C')
CLAY = Ramp('#2D1915', '#4C2C22', '#704433', '#976148', '#B98463', '#D6AB87', '#EDD2B2')
LACQUER = Ramp('#100A0D', '#1C1013', '#2D181A', '#451F1F', '#6A2A25', '#A04B3A', '#E9B08F')      # 漆
# ---- 肌・髪・毛皮 ----
SKIN_FAIR = Ramp('#6A3B3A', '#93574D', '#BD7F69', '#DDA585', '#F0C4A2', '#FADCBF', '#FFF0DB')
SKIN_TAN = Ramp('#4B2729', '#713F36', '#9A5F49', '#BF8362', '#D9A580', '#ECC5A0', '#FAE2C4')
SKIN_DARK = Ramp('#241316', '#3D2221', '#5A352D', '#7A4C3C', '#996650', '#B98869', '#D8AE8B')
HAIR_BLACK = Ramp('#07080E', '#0F1119', '#191C27', '#272C39', '#3B4250', '#59626D', '#87908F')
HAIR_BROWN = Ramp('#160D0F', '#271717', '#3C2520', '#55382B', '#73503A', '#967153', '#BD9A75')
HAIR_ASH = Ramp('#2B2C35', '#444650', '#61646C', '#82858A', '#A3A5A5', '#C5C4BD', '#E6E3D7')
FOX = Ramp('#4A1D16', '#752F1B', '#A54A21', '#CF6F2E', '#E89A4A', '#F6C27A', '#FDE4B4')          # 狐の背
FURCREAM = Ramp('#73605A', '#998476', '#BCA891', '#DAC9AE', '#EFE3C9', '#FAF3E0', '#FFFEF5')     # 腹・口元
WEASEL = Ramp('#2E1814', '#4D2A1C', '#714226', '#965F35', '#B9824C', '#D6A86F', '#EFD29F')
# ---- 光る物 ----
AMBER = Ramp('#7A2E12', '#B3521B', '#E07F2B', '#F7AE4A', '#FFD27A', '#FFE9B0', '#FFF9E2')        # 行灯
SEALTEAL = Ramp('#0C3D46', '#12606A', '#1D8A8E', '#3FB4AE', '#7ED8CB', '#BDF1E3', '#EFFFFA')     # 印の光
