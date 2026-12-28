"""部屋を広さに合わせて設える。戸口の前と、戸口どうしを結ぶ通り道は必ず空ける。

    r = Room(c, 1, 1, 6, 7, y=1, h=3, pal=P)      # 部屋の内側の範囲。y=歩く高さ h=天井までの段数
    r.tatami(toko="west")                         # 床の間付きの座敷
    r.irori() / r.shop("gofuku", counter="south") / r.kitchen() / r.storage() / r.workshop("kaji") / r.bedroom() / r.dojo()
    r.npc("shopkeeper", "south")

自分で置く時は r.put(x, z, 状態か家具名, …) と r.along("north", [家具名, None, …])。通り道を塞ぐ置き方は断られて False が返る。
"""
from .canvas import hash01
from .state import AIR, CCW, CW, DIRS, HORIZ, OPP, S

SOFT = ("carpet", "tatami", "light")


def passable(s):
    """人が通れる状態か(戸は通れる扱い)"""
    if s is None or s is AIR:
        return True
    n = s.id
    return s.name.startswith("ninkai:") and n in ("shouji", "koushido", "amado", "fusuma_kumo", "fusuma_matsu", "fusuma_nami") or n.startswith(("noren", "hoshi_", "jinmaku", "nobori", "umajirushi")) or n in ("misu", "mino_kasa", "nougu", "kuronawa", "shimenawa") or \
        n.endswith(("_carpet", "_door")) or n in ("light", "structure_void", "ladder", "nawabashigo", "nae", "inaho", "tobiishi", "pink_petals", "short_grass", "fern", "snow") or n.endswith("torch")


def is_door(s):
    return s is not None and s.id in ("shouji", "koushido", "amado", "fusuma_kumo", "fusuma_matsu", "fusuma_nami")


class Room:
    def __init__(self, c, x0, z0, x1, z1, y, h, pal, seed=0):
        self.c, self.x0, self.z0, self.x1, self.z1, self.y, self.h, self.P = c, min(x0, x1), min(z0, z1), max(x0, x1), max(z0, z1), y, h, pal
        self.w, self.d = self.x1 - self.x0 + 1, self.z1 - self.z0 + 1
        self.seed = seed or self.x0 * 31 + self.z0 * 17 + y
        self.block = set()        # 家具で塞いだ床
        self.scan()

    # ---------------------------------------------- 床と空間
    def cells(self):
        return [(x, z) for x in range(self.x0, self.x1 + 1) for z in range(self.z0, self.z1 + 1)]

    def has(self, x, z):
        return self.x0 <= x <= self.x1 and self.z0 <= z <= self.z1

    def scan(self):
        """戸口を探し直す(戸を後から付けた時に呼ぶ)"""
        self.doors = set()
        for x, z in self.cells():
            for d in HORIZ:
                a, b = x + DIRS[d][0], z + DIRS[d][2]
                if self.has(a, b):
                    continue
                for dy in (0, -1, 1):
                    if passable(self.c.get(a, self.y + dy, b)) and passable(self.c.get(a, self.y + dy + 1, b)) and (is_door(self.c.get(a, self.y + dy, b)) or self.c.solid(a, self.y + dy - 1, b)):
                        self.doors.add((x, z))
                        break
        return self

    def clear(self):
        self.c.fill(self.x0, self.y, self.z0, self.x1, self.y + self.h - 1, self.z1, AIR)
        return self

    def floor(self, role="itanoma", axis=None):
        s = self.P[role] if role in self.P else role
        kw = {"axis": axis or ("x" if self.w >= self.d else "z")} if "itanoma" in s or "engawa" in s else {}
        self.c.fill(self.x0, self.y - 1, self.z0, self.x1, self.y - 1, self.z1, s, **kw)
        return self

    def ceiling(self, s=None):
        self.c.fill(self.x0, self.y + self.h, self.z0, self.x1, self.y + self.h, self.z1, s or self.P["ceiling"], only="empty")
        return self

    def mats(self, role="tatami"):
        """畳を敷く。四つ角が1点に集まらない敷き方(祝儀敷き)を探す"""
        W, D = self.w, self.d
        g, odd = {}, (W * D) % 2
        order = [(i, j) for j in range(D) for i in range(W)]
        n = [0]

        def cross(i, j):
            """(i,j) の左上の角に4枚が集まるか"""
            q = [(i - 1, j - 1), (i, j - 1), (i - 1, j), (i, j)]
            if not all(t in g for t in q):
                return False
            return len({g[t][0] for t in q}) == 4

        def go(k, half):
            n[0] += 1
            if n[0] > 60000:
                return False
            while k < len(order) and order[k] in g:
                k += 1
            if k == len(order):
                return True
            i, j = order[k]
            opt = [("east", (1, 0)), ("south", (0, 1))]
            if hash01(i, j, self.seed) < .5:
                opt.reverse()
            for f, (a, b) in opt:
                q = (i + a, j + b)
                if q[0] >= W or q[1] >= D or q in g:
                    continue
                g[i, j], g[q] = (k, f, "foot"), (k, f, "head")
                if not any(cross(*t) for t in ((i, j), (i + 1, j), (i, j + 1), q, (q[0] + 1, q[1]), (q[0], q[1] + 1))) and go(k + 1, half):
                    return True
                del g[i, j], g[q]
            if half:
                g[i, j] = (k, "north", "single")
                if not cross(i, j) and go(k + 1, half - 1):
                    return True
                del g[i, j]
            return False
        if not go(0, odd):
            g.clear()
            n[0] = -10 ** 9
            for i, j in order:
                if (i, j) in g:
                    continue
                f, q = ("east", (i + 1, j)) if i + 1 < W and (i + 1, j) not in g else ("south", (i, j + 1))
                g[i, j] = (0, f, "foot") if q[1] < D else (0, "north", "single")
                if q[1] < D:
                    g[q] = (0, f, "head")
        for (i, j), (_, f, part) in g.items():
            self.c.set(self.x0 + i, self.y - 1, self.z0 + j, self.P[role], facing=f, part=part)
        return self

    # ---------------------------------------------- 置く
    def _ok(self, extra):
        """extra を塞いでも、戸口どうしが歩いて行き来できるか"""
        bad = self.block | extra
        if self.doors & bad:
            return False
        free = [p for p in self.cells() if p not in bad]
        if not self.doors or not free:
            return bool(free)
        seen, st = set(), [next(iter(self.doors))]
        while st:
            p = st.pop()
            if p in seen or p in bad or not self.has(*p):
                continue
            seen.add(p)
            st += [(p[0] + 1, p[1]), (p[0] - 1, p[1]), (p[0], p[1] + 1), (p[0], p[1] - 1)]
        return self.doors <= seen

    def put(self, x, z, item, dy=0, facing=None, force=False, **kw):
        """床から dy 段上へ置く。item=FURN の名・状態・その一覧(下から積む)"""
        from .palette import FURN
        its = item if isinstance(item, (list, tuple)) else [item]
        st = []
        for i in its:
            st += self.P.furn(i) if isinstance(i, str) and i in FURN else [S(i) if i is not None else None]
        hard = any(s is not None and not s.id.endswith("carpet") for s in st) and dy < 2
        if hard and not force and ((x, z) in self.block and dy == 0 or not self._ok({(x, z)})):
            return False
        for k, s in enumerate(st):
            if s is None:
                continue
            if facing and "facing" not in s.props and (s.id in ("barrel", "smoker", "furnace", "loom", "chiseled_bookshelf", "grindstone", "anvil", "lectern", "campfire", "tanmono_dana") or s.id.endswith(("stairs", "trapdoor"))):
                s = s.with_(facing=facing)
            self.c.set(x, self.y + dy + k, z, s, **(kw if k == 0 else {}))
        if hard:
            self.block.add((x, z))
        return True

    def side(self, d):
        """壁 d に沿う床のマスを、壁に向かって左から右へ"""
        if d in ("north", "south"):
            l = [(x, self.z0 if d == "north" else self.z1) for x in range(self.x0, self.x1 + 1)]
            return l if d == "north" else l[::-1]
        l = [(self.x1 if d == "east" else self.x0, z) for z in range(self.z0, self.z1 + 1)]
        return l if d == "east" else l[::-1]

    def along(self, d, items, start=0, **kw):
        """壁 d に沿って左から並べる。None は空ける。塞げない所は飛ばす"""
        n = 0
        for p, it in zip(self.side(d)[start:], items):
            if it is not None:
                n += bool(self.put(*p, it, facing=OPP[d], **kw))
        return n

    def backed(self, x, z, d, y=None):
        """そのマスの d 側が、背の付けられる壁か"""
        a, b = x + DIRS[d][0], z + DIRS[d][2]
        y = self.y if y is None else y
        s = self.c.get(a, y, b)
        return s is not None and s is not AIR and not passable(s)

    def free_sides(self):
        """戸の少ない壁から順"""
        return sorted(HORIZ, key=lambda d: (sum(p in self.doors for p in self.side(d)), -len(self.side(d))))

    def lamp(self, x=None, z=None, hang="tsuri", drop=0):
        """天井から灯りを吊る(省略すると部屋の中央)。高い天井では鎖で下げる"""
        x = (self.x0 + self.x1) // 2 if x is None else x
        z = (self.z0 + self.z1) // 2 if z is None else z
        top = self.y + self.h - 1
        for k in range(drop):
            self.c.set(x, top - k, z, "chain[axis=y]")
        self.c.set(x, top - drop, z, self.P.furn(hang)[0])
        return self

    def andon(self, *corners):
        """隅へ行灯。corners 省略で空いている隅を1つ選ぶ"""
        cs = corners or [(self.x0, self.z0), (self.x1, self.z0), (self.x1, self.z1), (self.x0, self.z1)]
        for x, z in cs:
            if (x, z) not in self.block and self.put(x, z, "andon"):
                if not corners:
                    return self
        return self

    def npc(self, role, facing="south", x=None, z=None, **data):
        """人の目印。場所を省くと、部屋の中ほどの空いた床"""
        if x is None:
            cx, cz = (self.x0 + self.x1) / 2, (self.z0 + self.z1) / 2
            ok = [p for p in self.cells() if p not in self.block and self.c.get(p[0], self.y, p[1]) in (None, AIR) and self.c.get(p[0], self.y + 1, p[1]) in (None, AIR)]
            x, z = min(ok, key=lambda p: (abs(p[0] - cx) + abs(p[1] - cz), p))
        self.c.npc(x, self.y, z, role, facing, **data)
        return self

    # ---------------------------------------------- 設え
    def tatami(self, toko=None, cushions=True, table=True, lamp=True):
        """座敷。toko=床の間を作る壁の向き("auto" で選ぶ)。左に床の間、右に違い棚"""
        P, y = self.P, self.y
        self.mats()
        if toko == "auto":
            toko = self.free_sides()[0]
        if toko:
            cs = self.side(toko)
            q = [p for p in cs if p not in self.doors]
            if len(q) >= 3:
                k = max(2, len(q) * 3 // 5)
                f = OPP[toko]
                for i, (x, z) in enumerate(q):
                    if i < k:                                          # 床の間: 一段高い床板、奥の壁に絵、花
                        self.c.set(x, y, z, P.slab("bottom"))
                    elif i == k:                                       # 床柱と違い棚
                        self.c.set(x, y, z, S(P["tansu"] if "tansu" in P else "barrel", facing=f))
                        self.c.set(x, y + 1, z, P.trap(f, "top", False))
                    else:
                        self.c.set(x, y, z, S("chiseled_bookshelf", facing=f, slot_0_occupied=True, slot_1_occupied=True, slot_2_occupied=i % 2 == 0, slot_3_occupied=True, slot_4_occupied=i % 2, slot_5_occupied=True))
                        self.c.set(x, y + 1, z, P.furn("ikebana" if (i - k) % 2 else "tsubo")[0])
                    self.block.add((x, z))
                    if self.h >= 3:                                    # 落とし掛け(床の間の上の小壁)
                        self.c.set(x, y + 2, z, P.trap(f, "top", True) if i < k else P.slab("top"))
                self.toko = (toko, q[:k])
                b = q[k]
                self.c.set(b[0], y + 1, b[1], P.furn("bonsai")[0])
        cx, cz = (self.x0 + self.x1) // 2, (self.z0 + self.z1) // 2
        if table and self.w >= 3 and self.d >= 3:
            free = [p for p in self.cells() if p not in self.block and p not in self.doors]
            if free:
                cx, cz = min(free, key=lambda p: (abs(p[0] - (self.x0 + self.x1) / 2) + abs(p[1] - (self.z0 + self.z1) / 2), p))
            long = "x" if self.w > self.d else "z"
            cells = [(cx, cz), (cx + 1, cz) if long == "x" else (cx, cz + 1)]
            if self.w * self.d < 40:
                cells = cells[:1]
            for p in cells:
                if self.has(*p) and p not in self.block:
                    self.put(*p, "zen")
            if cushions:
                for i, p in enumerate(cells):
                    for d in (("north", "south") if long == "x" else ("west", "east")):
                        q = (p[0] + DIRS[d][0], p[1] + DIRS[d][2])
                        if self.has(*q) and q not in self.block:
                            self.c.put(q[0], y, q[1], P.furn("zabuton")[0])
        self.andon()
        if lamp and self.w * self.d >= 20:
            self.lamp(cx, cz)
        return self

    def irori(self, cx=None, cz=None, shelves=True):
        """囲炉裏の間。板敷きの床を切って火を落とし、自在鉤を吊る"""
        P, c, y = self.P, self.c, self.y
        cx = (self.x0 + self.x1) // 2 if cx is None else cx
        cz = (self.z0 + self.z1) // 2 if cz is None else cz
        c.set(cx, y - 1, cz, P.furn("irori")[0].with_(facing="north"))
        c.set(cx, y - 2, cz, "bricks")
        self.block.add((cx, cz))
        for d in HORIZ:                                         # 炉縁
            a, b = cx + DIRS[d][0], cz + DIRS[d][2]
            c.set(a, y - 1, b, P.plank())
            if self.has(a, b):
                c.set(a, y, b, P.furn("zabuton")[0]) if (a, b) not in self.doors else None
        for a, b in ((cx + 1, cz + 1), (cx - 1, cz - 1), (cx + 1, cz - 1), (cx - 1, cz + 1)):
            c.set(a, y - 1, b, P.plank())
        for k in range(self.h - 1):
            c.set(cx, y + 1 + k, cz, P.furn("jizai" if k else "tetsubin")[0].with_(facing="north" if (cx + cz) % 2 else "east"))
        if shelves:
            s = self.free_sides()
            self.along(s[0], [["tansu", "ikebana"], "hondana", None, ["tansu", "tsubo"], "tawara"])
            self.along(s[1], ["oke", None, ["hako", "rousoku"]])
        self.andon()
        return self

    def kitchen(self, wall=None):
        """台所: かまど2口・流し・水甕・薪・棚"""
        P, c, y = self.P, self.c, self.y
        wall = wall or self.free_sides()[0]
        cs = self.side(wall)
        seq = ["kama_dai", "kama", "kama", "kama_dai", "mizugame", "sagyoudai", "oke"]
        if len(cs) < 5:
            seq = ["kama", "mizugame", "sagyoudai", "oke"]
        n = 0
        for i, p in enumerate(cs):
            if n >= len(seq):
                break
            it = seq[n]
            if not self.backed(*p, wall):
                continue
            if self.put(*p, it, facing=OPP[wall]):
                n += 1
                if it == "kama":
                    c.set(p[0], y + 1, p[1], "cauldron" if n % 2 else P.furn("tsubo")[0])
                elif it == "kama_dai":
                    c.set(p[0], y + 1, p[1], P.furn("rousoku")[0] if n < 2 else P.furn("tsubo")[0])
                elif it == "sagyoudai":
                    c.set(p[0], y + 1, p[1], P.furn("ikebana")[0])
                if self.h >= 3 and it in ("sagyoudai", "mizugame", "oke"):
                    c.set(p[0], y + 2, p[1], P.trap(OPP[wall], "bottom", False, P["furniture"]))
        o = [d for d in self.free_sides() if d != wall]
        self.along(o[0], [["hako", "hako"], "tawara", None, "oke", ["tansu", "tsubo"]])
        self.along(o[1], [None, ["oak_log[axis=x]", "oak_log[axis=x]"], "tawara"])
        self.lamp()
        return self

    def storage(self, loot=None, fill=.75):
        """物置・蔵: 樽と俵と箱を壁際に積む。loot=戦利品表の名を渡すと1つだけ中身入りにする"""
        k, put = 0, False
        for d in self.free_sides():
            for i, (x, z) in enumerate(self.side(d)):
                if (x, z) in self.block or not self.backed(x, z, d):
                    continue
                r = hash01(x, z, self.seed)
                if r > fill:
                    continue
                f = OPP[d]
                tall = hash01(x, z, self.seed + 5)
                it = [["hako", "hako"], ["tawara", "tawara"], "tansu", ["tansu", "tansu"], "oke", ["tawara", "tawara", "tawara"], "hako"][int(r / fill * 6.99)]
                if isinstance(it, list) and self.h < len(it) + 1:
                    it = it[:-1]
                if self.put(x, z, it, facing=f):
                    k += 1
                    if loot and not put and k == 3:
                        for dy in range(3):
                            self.c.set(x, self.y + dy, z, AIR)
                        self.c.loot(x, self.y, z, loot, "barrel", f)
                        put = True
        self.lamp()
        return self

    def loot(self, table):
        """部屋にある樽か箱を1つ、中身入り(戦利品表)に替える。無ければ空いた壁際に置く"""
        for y in (self.y, self.y + 1):
            for x in range(self.x0, self.x1 + 1):
                for z in range(self.z0, self.z1 + 1):
                    s = self.c.get(x, y, z)
                    if s is not None and s.id in ("barrel", "chest") and (x, y, z) not in self.c.be:
                        self.c.loot(x, y, z, table, s.id, s.props.get("facing", "up"))
                        return self
        self.along(self.free_sides()[0], ["hako"])
        return self.loot(table)

    def bedroom(self, n=2):
        """寝間: 畳に布団を並べ、枕元に行灯、奥に箪笥"""
        P, y = self.P, self.y
        self.mats()
        head = self.free_sides()[0]
        d = DIRS[OPP[head]]
        k = 0
        for i, (x, z) in enumerate(self.side(head)):
            if k >= n:
                break
            a = (x + d[0], z + d[2])
            if i % 2 == 0 and self.has(*a) and self._ok({(x, z), a}) and self.put(x, z, "quartz_slab[type=bottom]"):
                self.c.set(a[0], y, a[1], P.furn("futon_kake")[0])
                k += 1
            elif i % 2 == 1:
                self.put(x, z, "andon" if i == 1 else ["tansu", "tsubo"], facing=OPP[head])
        o = [e for e in self.free_sides() if e != head]
        self.along(o[0], [["tansu", "ikebana"], "hondana"])
        return self

    GOODS = {      # 店の種類ごとの棚の中身(下段・上段)と台の上
        "gofuku": (["ninkai:tanmono_dana"], ["ninkai:tanmono_dana"], ["{0}_carpet", "{1}_carpet", "{2}_carpet"]),
        "yorozu": (["barrel[facing=up]", "hay_block", "composter", "barrel[facing=up]"], ["flower_pot", "potted_bamboo", "white_candle[candles=3]", "potted_fern"], ["white_candle[candles=2]", "flower_pot"]),
        "kusuri": (["barrel[facing=up]", "bookshelf", "barrel[facing=up]"], ["potted_fern", "potted_red_mushroom", "flower_pot", "potted_brown_mushroom", "brown_candle[candles=4]"], ["flower_pot", "potted_fern"]),
        "chaya": (["barrel[facing=up]", "smooth_quartz"], ["flower_pot", "white_candle[candles=4]", "potted_azalea_bush"], ["white_candle[candles=3]", "flower_pot"]),
        "buki": (["barrel[facing=up]", "iron_block", "smithing_table"], ["white_candle[candles=2]", "flower_pot"], ["flower_pot"]),
        "washi": (["bookshelf", "chiseled_bookshelf[slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]"], ["white_carpet", "flower_pot", "white_candle"], ["white_carpet"]),
    }

    def shelf(self, d, kind="yorozu", tiers=2, cells=None):
        """壁 d に商品棚。下の段は品物の塊、上の段は小物、一番上に棚板"""
        P, y = self.P, self.y
        lo, hi, _ = self.GOODS[kind]
        cl = P["cloth"]
        n = 0
        for i, (x, z) in enumerate(cells or self.side(d)):
            if not self.backed(x, z, d):
                continue
            a = S(lo[(i + self.seed) % len(lo)].format(*cl))
            b = S(hi[(i * 3 + self.seed) % len(hi)].format(*cl))
            a, b = (t.with_(facing=OPP[d]) if t.id in ("chiseled_bookshelf", "tanmono_dana") else t for t in (a, b))
            if self.put(x, z, [a, b]):
                n += 1
                if self.h >= 3 and tiers > 1:
                    self.c.set(x, y + 2, z, P.trap(OPP[d], "bottom", False, P["furniture"]))
        return n

    def counter(self, d, dist=1, kind="yorozu", gap=1):
        """壁 d から dist マス離して帳場の台を置く。gap=通り抜けの空き(右端)"""
        P, y = self.P, self.y
        dx, _, dz = DIRS[OPP[d]]
        cs = [(x + dx * dist, z + dz * dist) for x, z in self.side(d)]
        top = self.GOODS[kind][2]
        out = []
        for i, p in enumerate(cs[:len(cs) - gap] if gap else cs):
            s = S(f"{P['furniture']}_trapdoor", facing=OPP[d], half="top", open=False) if i % 3 == 1 else S("barrel", facing=OPP[d]) if i % 3 == 0 else P.plank(P["furniture"])
            if self.put(*p, s):
                out.append(p)
                if i % 2 == 0:
                    self.c.set(p[0], y + 1, p[1], S(top[i // 2 % len(top)].format(*P["cloth"])))
        return out

    def shop(self, kind="yorozu", back="north", role="shopkeeper", dist=2, floor="itanoma"):
        """店の間。奥 back に棚、その前に店主、帳場の台、手前が客。横の壁にも棚"""
        self.floor(floor)
        self.shelf(back, kind)
        cs = self.counter(back, dist, kind)
        for d in (CW[back], CCW[back]):
            l = self.side(d)
            near = [p for p in l if abs((p[0] - self.side(back)[0][0]) * DIRS[back][0] + (p[1] - self.side(back)[0][1]) * DIRS[back][2]) > dist + 1]
            self.shelf(d, kind, cells=near)
        dx, _, dz = DIRS[OPP[back]]
        row = [(x + dx, z + dz) for x, z in self.side(back)] if dist > 1 else self.side(back)
        row = [p for p in row if p not in self.block] or self.cells()
        self.npc(role, OPP[back], *row[len(row) // 2], shop=kind)
        self.lamp(*row[len(row) // 2]) if self.h >= 4 else None
        self.lamp()
        return self

    def workshop(self, kind="kaji"):
        """仕事場。kaji=鍛冶 hata=機織り momo=木地 e=絵師"""
        P = self.P
        s = self.free_sides()
        sets = {
            "kaji": ([["mud_bricks", "mud_brick_wall"], "blast_furnace[lit=true]", ["mud_bricks", "mud_brick_wall"], "mizugame"], ["toishi", None, ["hako", "rousoku"], "oke"], "kanadoko"),
            "hata": (["hata", None, "hata", ["tansu", "tsubo"]], [["ninkai:tanmono_dana", "ninkai:tanmono_dana"], ["ninkai:tanmono_dana", "ninkai:tanmono_dana"], None, "hako"], "zen"),
            "momo": (["sagyoudai", "oke", ["oak_log[axis=x]", "oak_log[axis=x]"]], ["toishi", ["hako", "tsubo"], "tana"], "stripped_oak_log[axis=x]"),
            "e": (["hondana", ["tansu", "ikebana"], "tana"], ["cartography_table", None, "hondana"], "zen"),
        }[kind]
        f = lambda v: [f(t) for t in v] if isinstance(v, list) else v.format(*P["cloth"]) if isinstance(v, str) and "{" in v else v
        self.along(s[0], [f(v) for v in sets[0]])
        self.along(s[1], [f(v) for v in sets[1]])
        self.put((self.x0 + self.x1) // 2, (self.z0 + self.z1) // 2, sets[2], facing="north")
        self.andon()
        self.lamp()
        return self
