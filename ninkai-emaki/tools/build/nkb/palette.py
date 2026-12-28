"""配役表。設計図は「柱」「腰板」のような役の名でだけ材料を呼ぶ。配役を替えれば、同じ設計図が別の里の家になる。

    P = pal("homura")                         # 里ごとの基本
    P = pal("homura", wall="tsuchi", roof="yane_kogecha", noren="kaki", seed=3)   # 差し替え
    P["beam"], P.s("post", axis="y")          # 材料を引く

家具・灯り・植木は FURN にまとめてある。**自作の家具ブロックが入ったら FURN の1行を書き換えるだけで、全部の建物に入る。**
"""
from .state import S

WALLS = {     # 真壁(枠つき) / 塗り壁 / 色
    "shiro": dict(wall="ninkai:shinkabe", wall_v="ninkai:shinkabe_hashira", wall_h="ninkai:shinkabe_nuki", plain="ninkai:shikkui"),
    "tsuchi": dict(wall="ninkai:shinkabe_tsuchi", wall_v="ninkai:shinkabe_tsuchi_hashira", wall_h="ninkai:shinkabe_tsuchi_nuki", plain="ninkai:shikkui_tsuchi"),
    "ainezu": dict(wall="ninkai:shinkabe_ainezu", wall_v="ninkai:shinkabe_ainezu_hashira", wall_h="ninkai:shinkabe_ainezu_nuki", plain="ninkai:shikkui_ainezu"),
    "ara": dict(wall="ninkai:shinkabe_arakabe", wall_v="ninkai:shinkabe_arakabe_hashira", wall_h="ninkai:shinkabe_arakabe_nuki", plain="ninkai:tsuchikabe"),
}
STONES = {    # 石: 積み方
    "nozura": "ninkai:ishigaki", "uchikomi": "ninkai:ishigaki_uchikomi", "kirikomi": "ninkai:ishigaki_kirikomi",
}
WOODS = {     # 造作の木(半ブロック・階段・跳ね戸・柵・板のそろうバニラの木)
    "kuro": "dark_oak", "cha": "spruce", "aka": "mangrove", "shiraki": "stripped",
}

BASE = dict(
    post="ninkai:hashira", pillar="ninkai:futobashira", beam="ninkai:hashira", trim="dark_oak",
    board="ninkai:koshiita", siding="ninkai:shitamiita", char="ninkai:yakisugi", namako="ninkai:namako_kabe",
    shouji="ninkai:shouji", koushido="ninkai:koushido", amado="ninkai:amado", fusuma="ninkai:fusuma_kumo", fusuma2="ninkai:fusuma_matsu",
    koushi="ninkai:koushi_mado", renji="ninkai:renji_mado", mushiko="ninkai:mushiko_mado", misu="ninkai:misu", noren="ninkai:noren_ai",
    rail="ninkai:rankan", tatami="ninkai:tatami", itanoma="ninkai:itanoma", engawa="ninkai:engawa_ita", doma="packed_mud",
    ceiling="spruce_planks", furniture="spruce", cloth=("blue", "light_blue", "white"), accent="red",
    paving="ninkai:ishidatami", path="ninkai:michi_tsuchi",
    roof="yane_sumi",
)

SATO = {      # 里の装い
    "homura": dict(walls="shiro", stone="uchikomi", roof="yane_sumi", noren="ninkai:noren_shu", cloth=("red", "brown", "white"), accent="red"),
    "hayate": dict(walls="tsuchi", stone="nozura", roof="yane_wara", noren="ninkai:noren_kaki", cloth=("cyan", "white", "brown"), accent="cyan",
                   post="ninkai:hashira", trim="acacia"),
    "ikazuchi": dict(walls="ainezu", stone="kirikomi", roof="yane_aomidori", noren="ninkai:noren_murasaki", cloth=("purple", "light_gray", "blue"), accent="purple"),
    "iwao": dict(walls="ara", stone="nozura", roof="yane_kogecha", noren="ninkai:noren_matsu", cloth=("brown", "yellow", "green"), accent="brown"),
    "mio": dict(walls="shiro", stone="kirikomi", roof="yane_rokushou", noren="ninkai:noren_ai", cloth=("blue", "light_blue", "white"), accent="blue"),
    "nouson": dict(walls="ara", stone="nozura", roof="yane_wara", noren="ninkai:noren_muji", cloth=("brown", "white", "green"), accent="brown"),
}

# 家具・灯り・植木。値は状態、または下から積む一覧。自作の家具が入ったらここを差し替える
FURN = {
    "chouchin": "ninkai:chouchin_{mon}[face=ceiling,lit=true]",     # 軒から吊る提灯(里の紋入り。農村は白)
    "tsuri": "ninkai:chouchin_shiro[face=ceiling,lit=true]",        # 部屋の灯り
    "andon": "ninkai:andon[lit=true]", "roji": "ninkai:roji_andon[lit=true]",
    "tourou": ["ninkai:kasuga_dourou[part=0,lit=true]", "ninkai:kasuga_dourou[part=1,lit=true]"], "kagaribi": ["ninkai:kagaribi[part=0,lit=true]", "ninkai:kagaribi[part=1,lit=true]"],   # 石灯籠・篝火
    "rousoku": "ninkai:teshoku[lit=true]", "shokudai": "ninkai:shokudai[lit=true]",
    "zabuton": "{accent}_carpet", "futon": "white_wool", "futon_kake": "{accent}_carpet",
    "zen": "dark_oak_slab[type=bottom]",            # 低い膳・卓
    "irori": "ninkai:irori[lit=true]", "jizai": "ninkai:jizaikagi", "tetsubin": "ninkai:tetsubin",
    "kama": "smoker[lit=true]", "kama_dai": "mud_bricks", "mizugame": "ninkai:mizugame",
    "oke": "ninkai:oke", "hako": "barrel[facing=up]", "tawara": "ninkai:komedawara[axis=x]", "tana": "bookshelf",
    "tansu": "barrel", "hondana": "chiseled_bookshelf[slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=true,slot_2_occupied=false]",
    "hata": "loom", "sagyoudai": "crafting_table", "toishi": "grindstone[face=floor]", "kanadoko": "anvil",
    "ikebana": "potted_lily_of_the_valley", "bonsai": "potted_cherry_sapling", "take_hachi": "potted_bamboo", "tsubo": "flower_pot",
    "shiba": "azalea_leaves[persistent=true]", "ume": "flowering_azalea_leaves[persistent=true]",
}


class Pal(dict):
    def s(self, role, **kw):
        """役→状態。kw は状態の性質"""
        return S(self[role], **kw)

    def stair(self, wood=None, **kw):
        return S(f"{wood or self['trim']}_stairs", **kw)

    def slab(self, type="bottom", wood=None):
        return S(f"{wood or self['trim']}_slab", type=type)

    def plank(self, wood=None):
        return S(f"{wood or self['trim']}_planks")

    def trap(self, facing, half="bottom", open=False, wood=None):
        return S(f"{wood or self['trim']}_trapdoor", facing=facing, half=half, open=open, powered="false")

    def fence(self, wood=None):
        return S(f"{wood or self['trim']}_fence")

    def furn(self, name):
        """家具。状態の一覧(下から上)"""
        v = FURN[name]
        v = v if isinstance(v, list) else [v]
        f = dict(cloth0=self["cloth"][0], cloth1=self["cloth"][1], accent=self["accent"], mon="shiro" if self["sato"] == "nouson" else self["sato"])
        return [S(t.format(**f)) for t in v]


def pal(sato="homura", walls=None, stone=None, noren=None, **over):
    """里の名と差し替え → 配役表"""
    d = dict(BASE)
    v = dict(SATO[sato])
    if walls:
        v["walls"] = walls
    if stone:
        v["stone"] = stone
    if noren:
        v["noren"] = noren if ":" in noren else "ninkai:noren_" + noren
    d.update(WALLS[v.pop("walls")])
    st = STONES[v.pop("stone")]
    d.update(stone=st, stone_stairs=st + "_stairs", stone_slab=st + "_slab", stone_wall=st + "_wall", batter=st + "_koubai")
    d.update(v)
    d.update(over)
    p = Pal(d)
    p["sato"] = sato
    return p
