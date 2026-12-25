"""ブロック状態。`S("spruce_stairs", facing="east")` や `S("spruce_stairs[facing=east]")` で作る。同じ状態は同じ実体になる。"""

_pool = {}
CORNER = ("_kado", "_magari", "_sumi_kado")     # 隅が主役のブロック(kind=corner)。鏡に映すと隣の隅へ移る

DIRS = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
HORIZ = ("north", "east", "south", "west")          # 時計回り(上から見て)
CW = {"north": "east", "east": "south", "south": "west", "west": "north"}
CCW = {b: a for a, b in CW.items()}
OPP = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}


def cw(d, n=1):
    """方角を上から見て時計回りに n×90度 回す"""
    return d if d not in HORIZ else HORIZ[(HORIZ.index(d) + n) % 4]


class State:
    __slots__ = ("name", "props", "key", "uid")

    def __init__(self, name, props, key):
        self.name, self.props, self.key, self.uid = name, dict(props), key, len(_pool)

    def __repr__(self):
        return self.key

    def __getitem__(self, k):
        return self.props.get(k)

    def with_(self, **kw):
        p = dict(self.props)
        for k, v in kw.items():
            p[k] = _v(v)
        return _make(self.name, p)

    @property
    def id(self):
        """名前空間を除いた短い名前"""
        return self.name.split(":", 1)[1]

    def rotate(self, n):
        """上から見て時計回りに n×90度"""
        n %= 4
        if n == 0 or not self.props:
            return self
        p, q = self.props, {}
        for k, v in p.items():
            if k in HORIZ:
                q[cw(k, n)] = v
            elif k in ("facing", "horizontal_facing", "pair"):
                q[k] = cw(v, n)
            elif k in ("axis", "horizontal_axis") and n % 2:
                q[k] = {"x": "z", "z": "x", "y": "y"}[v]
            elif k == "rotation":
                q[k] = str((int(v) + 4 * n) % 16)
            elif k == "shape" and "_" in v and v.split("_")[0] in ("north", "south", "ascending", "east", "west"):
                q[k] = _rail(v, n)
            elif k == "orientation":
                a, b = v.split("_")
                q[k] = cw(a, n) + "_" + cw(b, n)
            else:
                q[k] = v
        return _make(self.name, q)

    def mirror_x(self):
        """x を反転する(東西の入れ替え)。階段の角や扉の蝶番も左右を入れ替える"""
        if not self.props:
            return self
        sw = {"east": "west", "west": "east"}
        q = {}
        for k, v in self.props.items():
            if k in sw:
                q[sw[k]] = v
            elif k == "facing" and self.name.endswith(CORNER):
                q[k] = {"north": "east", "east": "north", "south": "west", "west": "south"}[v]
            elif k in ("facing", "pair"):
                q[k] = sw.get(v, v)
            elif k == "u" and "mon_ishi" in self.name:      # 紋の敷石: 並びは映すが、紋は裏返さない
                q[k] = str(6 - int(v))
            elif k == "rotation":
                q[k] = str((16 - int(v)) % 16)
            elif k in ("shape", "hinge", "part", "side") and ("left" in v or "right" in v) and not (k == "part"):
                q[k] = v.replace("left", "#").replace("right", "left").replace("#", "right")
            elif k == "type" and v in ("left", "right"):
                q[k] = "right" if v == "left" else "left"
            elif k == "shape" and ("east" in v or "west" in v):
                q[k] = v.replace("east", "#").replace("west", "east").replace("#", "west")
            else:
                q[k] = v
        return _make(self.name, q)


def _rail(v, n):
    if v.startswith("ascending"):
        return "ascending_" + cw(v.split("_")[1], n)
    a = {cw(x, n) for x in v.split("_")}
    for c in ("north_south", "east_west", "south_east", "south_west", "north_west", "north_east"):
        if set(c.split("_")) == a:
            return c
    return v


def _v(v):
    return ("true" if v else "false") if isinstance(v, bool) else str(v)


def _make(name, props):
    key = name if not props else name + "[" + ",".join(f"{k}={props[k]}" for k in sorted(props)) + "]"
    s = _pool.get(key)
    if s is None:
        s = _pool[key] = State(name, props, key)
    return s


_alias = {}


def alias(table):
    """実在しないブロック名の置き換え表(建材の納品前に仮のブロックで組むため)。{"ninkai:a": "minecraft:b[...]"}"""
    _alias.update(table)


def S(spec, **kw):
    if isinstance(spec, State):
        return spec.with_(**kw) if kw else spec
    name, props = spec, {}
    if "[" in spec:
        name, rest = spec[:-1].split("[", 1)
        for kv in rest.split(","):
            if kv:
                k, v = kv.split("=")
                props[k.strip()] = v.strip()
    if ":" not in name:
        name = "minecraft:" + name
    if name in _alias:
        base = S(_alias[name])
        props = {**base.props, **props}
        name = base.name
    for k, v in kw.items():
        props[k] = _v(v)
    return _make(name, props)


AIR = S("air")
