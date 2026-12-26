"""テクスチャの取り込みと設定 (SourceAssets/Textures -> /Game/TideWall/Textures)"""
import contextlib
import hashlib
import os
import re
import struct
import zlib

import unreal

import tw_common as tw
import tw_merge

RULES = 3                      # 設定を変えたら上げる。全テクスチャを取り込み直す
TC, TG, MIP = unreal.TextureCompressionSettings, unreal.TextureGroup, unreal.TextureMipGenSettings

# 実寸で繰り返す環境用の組。ここに無い組は 1 点物 (武器・手) とみなす
TILING = {
    "StoneAshlar", "StoneRubble", "StoneTrim", "Cobble", "Flagstone", "PlasterLime", "PlasterWorn", "BrickOld", "TimberOak",
    "WoodPlank", "WoodPaint", "RoofClay", "RoofSlate", "CopperPatina", "IronForged", "IronRust", "SteelPaint", "BrassAged",
    "MossGround", "GravelWet", "CanvasCloth", "RopeHemp", "LeatherWorn", "WaterFlow", "GlassOld", "GlassWindow", "GlassLit", "City",
    *tw_merge.LAYERS,
}


def image_info(path):
    """(幅, 高さ, アルファの有無)。読めない形式は None"""
    with open(path, "rb") as f:
        head = f.read(32)
        if head[:8] == b"\x89PNG\r\n\x1a\n":
            w, h, _, kind = struct.unpack(">IIBB", head[16:26])
            return w, h, kind in (4, 6)
        if head[:2] == b"\xff\xd8":
            f.seek(2)
            while True:
                mark = f.read(4)
                if len(mark) < 4 or mark[0] != 0xFF:
                    return None
                size = struct.unpack(">H", mark[2:])[0]
                if 0xC0 <= mark[1] <= 0xCF and mark[1] not in (0xC4, 0xC8, 0xCC):
                    h, w = struct.unpack(">HH", f.read(5)[1:])
                    return w, h, False
                f.seek(size - 2, 1)
        if head[:2] == b"#?":
            f.seek(0)
            found = re.search(rb"-Y (\d+) \+X (\d+)\n", f.read(4096))
            return (int(found[2]), int(found[1]), False) if found else None
    return None


def kind_of(name):
    if name.startswith("T_SunDepth"):
        return "DEPTH"
    if name == "T_Sky_IBL":
        return "CUBE"
    if name.startswith("T_Sky"):
        return "SKY"
    if name == "T_FX_Noise":
        return "NOISE"
    if name.startswith("T_FX_"):
        return "FX"
    if name.startswith("T_UI_"):
        return "UI"
    for tail, kind in (("_N", "N"), ("_ORM", "ORM"), ("_BC", "BC"), ("_E", "BC")):
        if name.endswith(tail):
            return kind
    return "BC"


def settings(name, kind):
    """種別ごとの設定。NOISE と DEPTH は数値なので sRGB を切る"""
    hero = re.sub(r"_(BC|N|ORM|E)$", "", name[2:]) not in TILING and not name.startswith(("T_Decal", "T_Sign", "T_Ivy"))
    common = {"virtual_texture_streaming": False}
    if kind == "BC":
        return {**common, "compression_settings": TC.TC_DEFAULT, "srgb": True, "max_texture_size": 4096 if hero else 2048,
                "lod_group": TG.TEXTUREGROUP_WEAPON if hero else TG.TEXTUREGROUP_WORLD}
    if kind == "N":
        # 元データは DirectX 式 (緑が下)。Interchange が反転を入れても必ず戻す
        return {**common, "compression_settings": TC.TC_NORMALMAP, "srgb": False, "flip_green_channel": False,
                "max_texture_size": 4096 if hero else 2048,
                "lod_group": TG.TEXTUREGROUP_WEAPON_NORMAL_MAP if hero else TG.TEXTUREGROUP_WORLD_NORMAL_MAP}
    if kind == "ORM":
        return {**common, "compression_settings": TC.TC_MASKS, "srgb": False, "max_texture_size": 4096 if hero else 2048,
                "lod_group": TG.TEXTUREGROUP_WEAPON_SPECULAR if hero else TG.TEXTUREGROUP_WORLD_SPECULAR}
    if kind == "NOISE":
        return {**common, "compression_settings": TC.TC_DEFAULT, "srgb": False, "max_texture_size": 2048,
                "lod_group": TG.TEXTUREGROUP_WORLD}
    if kind == "FX":
        return {**common, "compression_settings": TC.TC_DEFAULT, "srgb": True, "max_texture_size": 2048,
                "lod_group": TG.TEXTUREGROUP_EFFECTS}
    if kind == "UI":
        return {**common, "compression_settings": TC.TC_DEFAULT, "srgb": True, "max_texture_size": 1024,
                "lod_group": TG.TEXTUREGROUP_EFFECTS}
    if kind == "SKY":
        return {**common, "compression_settings": TC.TC_DEFAULT, "srgb": True, "max_texture_size": 8192,
                "lod_group": TG.TEXTUREGROUP_SKYBOX, "address_y": unreal.TextureAddress.TA_CLAMP}
    if kind == "DEPTH":
        # 圧縮も補間もせず、影の深さを 16 bit のまま読む
        return {**common, "compression_settings": TC.TC_VECTOR_DISPLACEMENTMAP, "srgb": False, "never_stream": True,
                "mip_gen_settings": MIP.TMGS_NO_MIPMAPS, "filter": unreal.TextureFilter.TF_NEAREST, "max_texture_size": 8192,
                "address_x": unreal.TextureAddress.TA_CLAMP, "address_y": unreal.TextureAddress.TA_CLAMP,
                "lod_group": TG.TEXTUREGROUP_EFFECTS_NOT_FILTERED}
    return dict(common)


def _png(path, rgb):
    """8x8 の無地画像を書く (外部ライブラリなし)"""
    def chunk(tag, body):
        return struct.pack(">I", len(body)) + tag + body + struct.pack(">I", zlib.crc32(tag + body))
    raw = b"".join(b"\0" + bytes(rgb) * 8 for _ in range(8))
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 8, 8, 8, 2, 0, 0, 0))
    with open(path, "wb") as f:
        f.write(data + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))


def flat_files():
    """欠けた組を埋める無地の BC / N / ORM。エンジンの内容物に頼らない"""
    folder = os.path.join(tw.SAVED, "Generated")
    os.makedirs(folder, exist_ok=True)
    made = []
    for name, rgb in (("T_Flat_BC", (150, 150, 150)), ("T_Flat_N", (128, 128, 255)), ("T_Flat_ORM", (255, 190, 0))):
        path = os.path.join(folder, name + ".png")
        if not os.path.isfile(path):
            _png(path, rgb)
        made.append(path)
    return made


def sources():
    """{アセット名: ファイル}。同名の JPEG と PNG は、仕上げ版の JPEG を採る"""
    table = {}
    for path in flat_files() + tw.files("Textures", ".jpg", ".jpeg", ".png", ".hdr"):
        name = tw.stem(path)
        if name in table:
            keep = min((table[name], path), key=lambda p: p.lower().endswith(".png"))
            tw.report().warn(f"{name} exists twice, using {os.path.basename(keep)}")
            table[name] = keep
        else:
            table[name] = path
    return table


def _import_cube(path):
    """HDR は経度緯度のキューブマップになる。ならなかったときは従来の取り込み器で入れ直す"""
    name = tw.stem(path)
    asset = tw.import_files([(path, tw.TEXTURES, name)]).get(name)
    if asset is not None and not isinstance(asset, unreal.TextureCube):
        tw.EAL.delete_asset(f"{tw.TEXTURES}/{name}")
        tw.cvar("Interchange.FeatureFlags.Import.HDR 0")
        asset = tw.import_files([(path, tw.TEXTURES, name)]).get(name)
        tw.cvar("Interchange.FeatureFlags.Import.HDR 1")
    if asset is not None and not isinstance(asset, unreal.TextureCube):
        tw.report().error(f"{name} is a {type(asset).__name__}, not a cube map: the sky light will be flat")
    return asset


def build(state, force=False):
    r = tw.report()
    todo = []
    for name, path in sources().items():
        info = image_info(path)
        if info is None:
            r.error(f"{os.path.basename(path)} cannot be read")
            continue
        if any(side & (side - 1) for side in info[:2]):
            r.warn(f"{name} is {info[0]}x{info[1]}, not a power of two: no mip maps")
        mark = tw.signature(path, RULES)
        if force or not state.fresh(f"{tw.TEXTURES}/{name}", mark):
            todo.append((name, path, mark))
        else:
            r.count("textures kept")
    with tw.progress(len(todo), "テクスチャ") as step:
        for first in range(0, len(todo), 10):
            part = todo[first:first + 10]
            step(f"{first + len(part)}/{len(todo)}", len(part))
            with r.guard("textures " + part[0][0]):
                plain = [(p, tw.TEXTURES, n) for n, p, _ in part if kind_of(n) != "CUBE"]
                got = tw.import_files(plain) if plain else {}
                for name, path, mark in part:
                    kind = kind_of(name)
                    asset = _import_cube(path) if kind == "CUBE" else got.get(name)
                    if asset is None:
                        continue
                    values = settings(name, kind)
                    tw.props(asset, **values)
                    if kind != "CUBE" and asset.get_editor_property("srgb") != values["srgb"]:
                        tw.sp(asset, values["srgb"], "srgb")    # 圧縮の種類を変えると sRGB が動くことがある
                    tw.save(asset)
                    state.done(f"{tw.TEXTURES}/{name}", mark)
                    r.count("textures imported")
            state.save()
    city(state, force)
    unreal.SystemLibrary.collect_garbage()


@contextlib.contextmanager
def _dropped_on_error(path):
    try:
        yield
    except Exception:
        if tw.EAL.does_asset_exist(path):
            tw.EAL.delete_asset(path)
        raise


def city(state, force=False):
    """街を 1 つのマテリアルで描くための配列 T_City_BC / N / ORM。段の順番は tw_merge.LAYERS。

    作れなかった配列は消す。古い並びや空の配列が残ると、M_City が違う絵を読んでしまう (消えていれば元のスロットのまま描く)。
    """
    r = tw.report()
    files = sources()
    for kind in ("BC", "N", "ORM"):
        name = "T_City_" + kind
        with r.guard(name), _dropped_on_error(f"{tw.TEXTURES}/{name}"):
            parts = [f"T_{layer}_{kind}" for layer in tw_merge.LAYERS]
            gone = [p for p in parts if p not in files]
            if gone:
                raise RuntimeError("missing " + ", ".join(gone))
            mark = "|".join([str(RULES), *(tw.signature(files[p], p) for p in parts)])
            mark = hashlib.sha1(mark.encode()).hexdigest()
            if not force and state.fresh(f"{tw.TEXTURES}/{name}", mark) and city_ready():
                r.count("texture arrays kept")
                continue
            layers = [get(p) for p in parts]
            if not all(isinstance(t, unreal.Texture2D) for t in layers):
                raise RuntimeError("some layers were not imported")
            array = tw.make(name, tw.TEXTURES, unreal.Texture2DArray, unreal.Texture2DArrayFactory())
            tw.sp(array, layers[:1], "source_textures")          # 1 段目で大きさと形式が決まり、残りはそれに合わせて足される
            tw.sp(array, layers, "source_textures")
            values = {k: v for k, v in settings(name, kind).items() if k != "flip_green_channel"}
            tw.props(array, **values)
            if array.get_editor_property("srgb") != values["srgb"]:
                tw.sp(array, values["srgb"], "srgb")
            tw.save(array)
            if len(array.get_editor_property("source_textures")) != len(layers):
                raise RuntimeError("the array did not take all layers")
            _, size = array.blueprint_get_texture_source_disk_and_memory_size()
            if size <= 0:
                raise RuntimeError("the array has no pixels")
            r.info(f"{name}: {len(layers)} layers, {size / 1048576:.0f} MB of source pixels")
            state.done(f"{tw.TEXTURES}/{name}", mark)
            r.count("texture arrays built")
    state.save()


def city_ready():
    return all(isinstance(get("T_City_" + kind), unreal.Texture2DArray) for kind in ("BC", "N", "ORM"))


def get(name):
    return tw.load(f"{tw.TEXTURES}/{name}")
