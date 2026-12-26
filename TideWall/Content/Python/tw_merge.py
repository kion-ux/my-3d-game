"""描画回数を減らす下ごしらえ: タイル状の材質のスロットを 1 つ (MI_City) にまとめた FBX を作る。

Quest 3 では 1 スロット = 1 描画。家 1 軒の石・漆喰・木・瓦・窓・灯りを、テクスチャ配列を使う 1 つのマテリアルで描く。
面ごとの元のスロットは UV1.x に番号で残し、M_City が番号から色・苔・汚れの表を引く (tw_materials.m_city)。
形・法線・UV0・頂点色・衝突形状には触らない。元の FBX はそのまま、結果は Saved/TideWall/Merged に置く。
"""
import array
import functools
import hashlib
import os
import struct
import zlib

import tw_common as tw

ENABLED = True         # 実機で街が灰色になる・起動直後に落ちるときは False にして「すべて作り直す」。見た目は同じで描画回数だけ約 4 倍に増える
SLOT = "MI_City"
RULES = 2              # 写しの作り方を変えたら上げる。まとめたメッシュを取り込み直す
# 配列の段の順番 = 番号。足すときは末尾へ (T_City_* も作り直される)。1024 の組は Textures/City に 2048 の写しがある
LAYERS = ("StoneAshlar", "StoneRubble", "StoneTrim", "Cobble", "Flagstone", "PlasterLime", "PlasterWorn", "BrickOld", "TimberOak", "WoodPlank",
          "WoodPaint", "RoofClay", "RoofSlate", "CopperPatina", "IronForged", "IronRust", "SteelPaint", "BrassAged", "MossGround", "GravelWet",
          "CanvasCloth", "RopeHemp2K", "LeatherWorn2K", "GlassWindow2K", "GlassLit2K")
PLAIN = {"MI_GlassWindow": ("GlassWindow2K", 1), "MI_GlassLit": ("GlassLit2K", 1), "MI_Lantern": ("GlassLit2K", 2)}   # 段, 種類 (1 窓, 2 灯り)
MAGIC = b"Kaydara FBX Binary  \x00\x1a\x00"
FOOT = (b"\xfa\xbc\xab\x09\xd0\xc8\xd4\x66\xb1\x76\xfb\x83\x1c\xf7\x26\x7e", b"\xf8\x5a\x8c\x6a\xde\xf5\xd9\x7e\xec\xe9\x0c\xe3\x75\x8f\x29\x0b")
FORMATS = {b"Y": 2, b"C": 1, b"I": 4, b"F": 4, b"D": 8, b"L": 8}


def layer_of(slot, tints):
    """スロット名 -> (段の番号, 種類)。まとめられないものは None (水・蔦・看板・光る部品・専用テクスチャ)"""
    if slot in PLAIN:
        name, kind = PLAIN[slot]
        return LAYERS.index(name), kind
    if not slot.startswith("MI_"):
        return None
    key = slot[3:]
    known = key.rsplit("_", 1)[0] if slot in tints else key
    for name in (known, known + "2K"):
        if name in LAYERS and not known.startswith("Glass"):
            return LAYERS.index(name), 0
    return None


@functools.lru_cache(None)
def table():
    """[(スロット名, 段, 種類)]。添え字が UV1.x の番号"""
    tints = {k: v for k, v in (tw.read_json("Data", "tints.json") or {}).items() if k.startswith("MI_")}
    names = set(tints) | set(PLAIN)
    for path in tw.files("Data/manifest", ".json"):
        names |= set(tw.read_json("Data", "manifest", os.path.basename(path))["slots"])
    rows = [(n, layer_of(n, tints)) for n in sorted(names)]
    return [(n, *found) for n, found in rows if found is not None]


def ids():
    return {row[0]: i for i, row in enumerate(table())}


def mark():
    """番号の割り当てが変わったら、メッシュも取り込み直す"""
    return hashlib.sha1(repr((RULES, ENABLED, LAYERS, table())).encode()).hexdigest()[:10]


def plan(info):
    """(新しいスロット名の並び, 元の番号 -> 新しい番号)。まとめる物が無ければ None"""
    known = ids()
    if not ENABLED or info.get("uv", 1) != 1 or not info.get("vcol") or not any(s in known for s in info["slots"]):
        return None
    fresh, where = [], []
    for slot in info["slots"]:
        name = SLOT if slot in known else slot
        if name not in fresh:
            fresh.append(name)
        where.append(fresh.index(name))
    return fresh, where


def slots_after(info):
    found = plan(info)
    return found[0] if found else info["slots"]


# ---------------------------------------------------------------- FBX バイナリ (7.4) の読み書き。値は触らない限り元のバイト列のまま
class Node:
    __slots__ = ("name", "values", "kids", "closed")

    def __init__(self, name, values=(), kids=(), closed=None):
        self.name, self.values, self.kids = name, list(values), list(kids)
        self.closed = bool(self.kids) if closed is None else closed      # 子の並びの終わりの印を持つか

    def kid(self, name):
        return next((k for k in self.kids if k.name == name), None)


def number(value):
    return b"I", struct.pack("<i", value)


def text(value):
    value = value if isinstance(value, bytes) else value.encode()
    return b"S", struct.pack("<I", len(value)) + value


def numbers(code, kind, values):
    raw = array.array(kind, values).tobytes()
    packed = zlib.compress(raw, 1)
    return code, struct.pack("<III", len(values), 1, len(packed)) + packed


def unpack(value):
    """配列の値を取り出す"""
    code, raw = value
    count, packed, length = struct.unpack_from("<III", raw)
    data = raw[12:12 + length]
    out = array.array({b"i": "i", b"d": "d", b"f": "f", b"l": "q", b"b": "b"}[code])
    out.frombytes(zlib.decompress(data) if packed else data)
    if len(out) != count:
        raise ValueError("broken array in the FBX")
    return out


def _read_node(raw, at):
    end, count, _, length = struct.unpack_from("<IIIB", raw, at)
    if end == 0:
        return None, at + 13
    at += 13
    node = Node(raw[at:at + length].decode())
    at += length
    for _ in range(count):
        code = raw[at:at + 1]
        at += 1
        if code in FORMATS:
            size = FORMATS[code]
        elif code in b"SR":
            size = 4 + struct.unpack_from("<I", raw, at)[0]
        else:
            size = 12 + struct.unpack_from("<I", raw, at + 8)[0]
        node.values.append((code, raw[at:at + size]))
        at += size
    while at < end:
        kid, at = _read_node(raw, at)
        if kid is None:
            node.closed = True
            break
        node.kids.append(kid)
    return node, end


def read(path):
    with open(path, "rb") as f:
        raw = f.read()
    version = struct.unpack_from("<I", raw, 23)[0]
    if raw[:23] != MAGIC or version >= 7500:
        raise ValueError(f"unexpected FBX version {version}")
    at, nodes = 27, []
    while True:
        node, at = _read_node(raw, at)
        if node is None:
            return version, nodes
        nodes.append(node)


def _write_node(out, node):
    start = len(out)
    out += b"\0" * 13
    name = node.name.encode()
    out += name
    body = len(out)
    for code, raw in node.values:
        out += code
        out += raw
    size = len(out) - body
    for kid in node.kids:
        _write_node(out, kid)
    if node.closed:
        out += b"\0" * 13
    struct.pack_into("<IIIB", out, start, len(out), len(node.values), size, len(name))


def write(path, version, nodes):
    out = bytearray(MAGIC + struct.pack("<I", version))
    for node in nodes:
        _write_node(out, node)
    out += b"\0" * 13 + FOOT[0] + b"\0" * 4
    out += b"\0" * (16 - len(out) % 16)
    out += struct.pack("<I", version) + b"\0" * 120 + FOOT[1]
    with open(path, "wb") as f:
        f.write(out)


# ---------------------------------------------------------------- まとめる
def ident(node):
    return struct.unpack("<q", node.values[0][1])[0]


def label(node):
    return node.values[1][1][4:].split(b"\0")[0].decode()


def merge(source, target, info):
    """source のスロットをまとめて target に書く。まとめる物が無ければ False"""
    found = plan(info)
    if found is None:
        return False
    fresh, where = found
    known = ids()
    codes = [float(known.get(s, 0)) for s in info["slots"]]
    version, nodes = read(source)
    objects = next(n for n in nodes if n.name == "Objects")
    links = next(n for n in nodes if n.name == "Connections")
    ends = [tuple(struct.unpack("<q", v[1])[0] for v in c.values[1:3]) for c in links.kids]
    materials = {ident(n): n for n in objects.kids if n.name == "Material"}
    bodies = [n for n in objects.kids if n.name == "Geometry" and not label(n).startswith("UCX_")]
    if len(bodies) != 1:
        raise ValueError(f"{len(bodies)} render meshes in {source}")
    body = bodies[0]
    model = next(parent for child, parent in ends if child == ident(body))

    # 材質: 物につながる順番 = 面の番号。まとめた先の 1 つだけ残す
    order = [child for child, parent in ends if parent == model and child in materials]
    if [label(materials[m]) for m in order] != info["slots"]:
        raise ValueError(f"the materials of {source} differ from the manifest")
    gone = set()
    for index, material in enumerate(order):
        if where[index] in where[:index]:
            gone.add(material)
        elif fresh[where[index]] == SLOT:
            node = materials[material]
            node.values[1] = text(SLOT.encode() + node.values[1][1][4 + len(info["slots"][index]):])
    users = {child for child, parent in ends if parent != model}
    before = len(objects.kids)
    objects.kids = [n for n in objects.kids if not (n.name == "Material" and ident(n) in gone - users)]
    # 目次の個数も実際の数に合わせる
    head = next(n for n in nodes if n.name == "Definitions")
    for entry in (head, *(k for k in head.kids if k.name == "ObjectType" and k.values[0][1][4:] == b"Material")):
        size = entry.kid("Count")
        size.values = [number(struct.unpack("<i", size.values[0][1])[0] - before + len(objects.kids))]
    links.kids = [c for c, (child, parent) in zip(links.kids, ends) if not (parent == model and child in gone)]

    # 面ごとの番号と、元のスロットを覚える UV1
    faces = unpack(body.kid("PolygonVertexIndex").values[0])
    layer = body.kid("LayerElementMaterial")
    held = unpack(layer.kid("Materials").values[0])
    if len(held) == 1 or layer.kid("MappingInformationType").values[0][1][4:] == b"AllSame":
        count = sum(1 for i in faces if i < 0)
        held = array.array("i", [held[0]]) * count
    layer.kid("MappingInformationType").values = [text("ByPolygon")]
    layer.kid("Materials").values = [numbers(b"i", "i", [where[m] for m in held])]
    corner, polygon = array.array("i", bytes(4 * len(faces))), 0
    for i, vertex in enumerate(faces):
        corner[i] = held[polygon]
        if vertex < 0:
            polygon += 1
    extra = Node("LayerElementUV", [number(1)], [
        Node("Version", [number(101)]), Node("Name", [text("SlotId")]), Node("MappingInformationType", [text("ByPolygonVertex")]),
        Node("ReferenceInformationType", [text("IndexToDirect")]),
        Node("UV", [numbers(b"d", "d", [v for code in codes for v in (code, 0.0)])]), Node("UVIndex", [numbers(b"i", "i", corner)])])
    first = next(i for i, k in enumerate(body.kids) if k.name == "Layer")
    body.kids.insert(first, extra)
    body.kids.append(Node("Layer", [number(1)], [Node("Version", [number(100)]), Node("LayerElement", [], [
        Node("Type", [text("LayerElementUV")]), Node("TypedIndex", [number(1)])])]))
    os.makedirs(os.path.dirname(target), exist_ok=True)
    write(target, version, nodes)
    return True


def merged(path, name, info):
    """取り込むファイル。まとめる物が無いメッシュは元のまま"""
    target = os.path.join(tw.SAVED, "Merged", name + ".fbx")
    return target if merge(path, target, info) else path


def slots_in(path):
    """FBX の中のスロット名 (確認用)"""
    _, nodes = read(path)
    links = next(n for n in nodes if n.name == "Connections")
    names = {ident(n): label(n) for n in next(n for n in nodes if n.name == "Objects").kids if n.name == "Material"}
    return [names[c] for c in (struct.unpack("<q", k.values[1][1])[0] for k in links.kids) if c in names]
