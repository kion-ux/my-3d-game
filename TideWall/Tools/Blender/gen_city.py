"""ホーエンヴェーア市街の配置と地面。

  python gen_city.py                 全出力 (SM_Ground_* / layout.json / kit/gen_city.json)
  python gen_city.py --layout        地面の FBX を作り直さず layout.json だけ
  python gen_city.py --shots a,b     プレビュー (gen_city.SHOTS)。--quick で低品質

座標は Blender のメートル (+X=大堰, +Y=左, +Z=上)。書き出すときだけ UE の cm へ直す。
"""
import argparse
import json
import math
import os
import pickle
import random
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bpy
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree

from twlib import *

CACHE = Path(os.environ.get("TW_CACHE", str(ROOT / "Saved" / "LayoutCache")))
R = random.Random(7)
TILE = 40.0
BOX = (-120.0, 141.0, -120.0, 140.0)

# ---------------------------------------------------------------- 部品の形
#        幅(Y) 奥行(X) 軒高
HOUSE = {"A": (7.0, 10.0, 8.8), "B": (8.5, 11.0, 8.8), "C": (6.0, 9.0, 6.0), "D": (9.5, 9.0, 8.8), "E": (11.0, 12.0, 11.6), "F": (6.5, 12.0, 11.6),
         "G": (10.0, 10.0, 8.8), "H": (12.0, 9.0, 8.8), "I": (8.0, 8.0, 6.0), "J": (7.5, 10.0, 8.8), "K": (9.0, 11.0, 8.8), "L": (14.0, 10.0, 8.8),
         "M": (8.0, 14.0, 9.0), "N": (10.0, 16.0, 7.0), "WA": (14.0, 20.0, 10.0), "WB": (18.0, 14.0, 8.0)}
MESHOF = {k: f"SM_House_{k}" for k in HOUSE} | {"WA": "SM_Warehouse_A", "WB": "SM_Warehouse_B"}
SKIP = ("SM_Hand_", "SM_P9", "SM_R44", "SM_C57", "SM_S12", "SM_LG2", "SM_Sentinel", "SM_Crawler", "SM_Drone", "SM_Boss", "SM_Lock", "SM_G3", "SM_K1",
        "SM_K2", "SM_Case", "SM_Round", "SM_Rig", "SM_Hook", "SM_Ground", "SM_Fx", "SM_Orb", "SM_Shade", "SM_Sky", "SM_Water_")


HOOKFIX = Path(__file__).with_name("gen_city_hooks.json")        # 吸着点の直し (Tools/Tests/level/tune_hooks.py が実際の移動コードで決める)


GRAV = 10.8                                                      # FTWMover::Gravity


def kit_geo():
    """部品 FBX の形状をまとめて読む。FBX が新しければ作り直す(取り込みは遅いため)"""
    files = [f for f in sorted(MESH.rglob("SM_*.fbx")) if not f.stem.startswith(SKIP)]
    pk, lib = CACHE / "geo.pkl", CACHE / "lib.blend"
    if pk.exists() and lib.exists() and pk.stat().st_mtime > max(f.stat().st_mtime for f in files):
        g = pickle.loads(pk.read_bytes())
        if set(g) == {f.stem for f in files}:
            return g
    CACHE.mkdir(parents=True, exist_ok=True)
    reset(0)
    geo, keep = {}, []
    for f in files:
        before = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=str(f))
        new = [o for o in bpy.data.objects if o not in before]
        ucx = []
        for o in new:
            me, m = o.data, np.array(o.matrix_world)
            co = np.empty(len(me.vertices) * 3)
            me.vertices.foreach_get("co", co)
            co = co.reshape(-1, 3) @ m[:3, :3].T + m[:3, 3]
            me.calc_loop_triangles()
            tr = np.empty(len(me.loop_triangles) * 3, int)
            me.loop_triangles.foreach_get("vertices", tr)
            if o.name.startswith("UCX"):
                ucx.append((co.astype("f4"), tr.reshape(-1, 3).astype("i4")))
            else:
                mi = np.empty(len(me.loop_triangles), int)
                me.loop_triangles.foreach_get("material_index", mi)
                geo[f.stem] = {"v": co.astype("f4"), "t": tr.reshape(-1, 3).astype("i4"), "m": mi.astype("i2"),
                               "slots": [s.name.split(".")[0] if s else "" for s in me.materials]}
                me.transform(o.matrix_world)
                vis = me
        geo[f.stem]["ucx"] = ucx
        vis.name, vis.use_fake_user = f.stem, True
        keep.append(vis)
        for o in new:
            bpy.data.objects.remove(o)
    for me in keep:
        for i, m in enumerate(me.materials):
            b = m.name.split(".")[0] if m else ""
            if m and b != m.name:
                if b in bpy.data.materials:
                    me.materials[i] = bpy.data.materials[b]
                else:
                    m.name = b
    pk.write_bytes(pickle.dumps(geo))
    bpy.ops.wm.save_as_mainfile(filepath=str(lib), compress=False)
    return geo


def kit_data():
    k = {}
    for f in sorted((DATA / "kit").glob("*.json")):
        if f.stem not in ("gen_city", "gen_enemies"):
            k.update(json.loads(f.read_text(encoding="utf-8")))
    return k


def rot2(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s], [s, c]])


class Inst:
    """置いた部品 1 個。yaw は度, 上から見て反時計回り"""
    __slots__ = ("mesh", "x", "y", "z", "yaw", "s", "pitch", "roll", "tag", "body", "low")

    def __init__(self, mesh, x, y, z=0.0, yaw=0.0, s=1.0, tag="", pitch=0.0, roll=0.0):
        self.mesh, self.x, self.y, self.z, self.yaw, self.tag = mesh, x, y, z, yaw, tag
        self.s = (s, s, s) if isinstance(s, (int, float)) else tuple(s)
        self.pitch, self.roll, self.body, self.low = pitch, roll, None, None

    def mat(self):
        m = np.eye(4)
        r = np.array(Matrix.Rotation(math.radians(self.yaw), 3, "Z") @ Matrix.Rotation(math.radians(-self.pitch), 3, "Y")
                     @ Matrix.Rotation(math.radians(self.roll), 3, "X"))
        m[:3, :3] = r * np.array(self.s)
        m[:3, 3] = self.x, self.y, self.z
        return m

    def pt(self, ue):
        """kit JSON の点 (UE cm, 部品空間) → 世界 (m)"""
        p = self.mat() @ np.array([ue[0] / 100, -ue[1] / 100, ue[2] / 100, 1.0])
        return p[:3]

    def row(self):
        r = [round(self.x * 100, 1), round(-self.y * 100, 1), round(self.z * 100, 1), round(-self.yaw, 2)]
        s = [round(v, 4) for v in self.s]
        if self.pitch or self.roll:
            # UE の FRotator: Pitch は前上がりが正, Roll は右下がりが正
            return r + s + [round(self.pitch, 2), round(self.roll, 2)]
        if s[0] == s[1] == s[2]:
            return r if s[0] == 1 else r + [s[0]]
        return r + s


def ue(p):
    return [round(float(p[0]) * 100, 1), round(float(-p[1]) * 100, 1), round(float(p[2]) * 100, 1)]


def obb(cx, cy, yaw, rect):
    """rect=(x0,x1,y0,y1) 部品空間 → 世界の四隅"""
    x0, x1, y0, y1 = rect
    return np.array([(x0, y0), (x1, y0), (x1, y1), (x0, y1)]) @ rot2(math.radians(yaw)).T + (cx, cy)


def overlap(a, b):
    """凸四角形同士の食い込み量 (m)。離れていれば 0 以下"""
    best = 1e9
    for q in (a, b):
        for i in range(len(q)):
            e = q[(i + 1) % len(q)] - q[i]
            n = np.array([e[1], -e[0]]) / (np.hypot(*e) + 1e-9)
            pa, pb = a @ n, b @ n
            best = min(best, min(pa.max(), pb.max()) - max(pa.min(), pb.min()))
            if best <= 0:
                return best
    return best


# ---------------------------------------------------------------- 街
class City:
    def __init__(self, geo, kit):
        self.geo, self.kit = geo, kit
        self.items, self.rows, self.gim, self.log = [], [], [], []
        self.bld, self.lm = [], {}
        self.dyn = []                    # 仕掛けが自分で組み立てる部品(検査とプレビュー用)

    def add(self, mesh, x, y, z=0.0, yaw=0.0, s=1.0, tag="", **k):
        if mesh not in self.geo:
            self.log.append(f"missing mesh {mesh}")
            return None
        i = Inst(mesh, x, y, z, yaw, s, tag, **k)
        self.items.append(i)
        return i

    def body(self, mesh, eave=8.0):
        v = self.geo[mesh]["v"]
        w = v[(v[:, 2] > 0.3) & (v[:, 2] < min(eave - 1.2, 7.5))]
        return w[:, 0].min(), w[:, 0].max(), w[:, 1].min(), w[:, 1].max()

    def building(self, i, eave):
        i.body = obb(i.x, i.y, i.yaw, self.body(i.mesh, eave))
        self.bld.append(i)
        return i

    def landmark(self, key, mesh, x, y, z=0.0, yaw=0.0, eave=9.0):
        i = self.building(self.add(mesh, x, y, z, yaw, tag="landmark"), eave)
        self.lm[key] = i
        return i

    # ------------------------------ 家並み
    def row(self, name, p0, p1, z=0.0, deck="ABCDEFGHIJKL", pin=(), maxd=12.5, alleys=0, rear=0.45, set_=(0.0, 0.35), pave=1.35, tries=260, fixed=None):
        """p0→p1 に向かって右手側が道路。家の正面(または裏)を道路線に揃えて詰める。
        pin=((種類, 線上の位置 m),...) は経路に必要な家"""
        p0, p1 = np.array(p0, float), np.array(p1, float)
        length = float(np.hypot(*(p1 - p0)))
        t = (p1 - p0) / length
        n = np.array([t[1], -t[0]])
        face = math.degrees(math.atan2(n[1], n[0]))
        names = [d for d in deck if HOUSE[d][1] <= maxd]
        BY = {d: self.body(MESHOF[d], HOUSE[d][2])[2:] for d in HOUSE}
        WD = {d: float(v[1] - v[0]) for d, v in BY.items()}
        same = [(i.tag[1], i.tag[2], i.x, i.y) for i in self.bld if i.tag and i.tag[0] == "house"]
        best = None
        for k in range(tries if not fixed else 60):
            rr = random.Random(sum(ord(c) * 31 ** j for j, c in enumerate(name)) % 99991 * 1009 + k)
            todo = sorted(pin, key=lambda q: q[1])
            seq, used = [], 0.0
            pend = list(todo)
            src = list(fixed) if fixed else None
            while True:
                if src is not None:
                    if not src:
                        break
                    h = src.pop(0)
                elif pend and used + 3.0 > pend[0][1] - WD[pend[0][0]] / 2:
                    h = pend.pop(0)[0]
                else:
                    room = (pend[0][1] - WD[pend[0][0]] / 2 if pend else length) - used
                    c = [d for d in names if WD[d] + 0.25 <= room + (0.8 if pend else 0) and (not seq or seq[-1][0] != d)]
                    if not c:
                        if pend:
                            h = pend.pop(0)[0]
                        else:
                            break
                    else:
                        h = rr.choice(c)
                if used + WD[h] > length + 0.3:
                    break
                seq.append([h, rr.random() < rear and h not in "HLKM" or (h == "K" and rr.random() < .5)])
                used += WD[h] + 0.4
            if not seq:
                continue
            left = length - sum(WD[h] for h, _ in seq)
            gaps = [rr.uniform(0.24, 0.6) for _ in seq[1:]]
            left -= sum(gaps)
            na = 0
            while left > 2.7 and na < len(gaps) and na < max(alleys, 1):
                j = rr.randrange(len(gaps))
                if gaps[j] < 1:
                    gaps[j] = min(rr.uniform(2.7, 3.4), left)
                    left -= gaps[j]
                    na += 1
            cost = max(left, 0) * 0.8 + (5 if left < -0.3 else 0) + abs(na - alleys) * 3
            # 位置を決めて、同じ家が近くにないか見る
            at, s, out = [], max(left, 0) * rr.random() * 0.6, []
            for j, (h, back) in enumerate(seq):
                w, d, e = WD[h], *HOUSE[h][1:]
                c = p0 + t * (s - BY[h][0] if not back else s + BY[h][1])
                sb = rr.uniform(*set_) + (rr.uniform(0.3, 0.8) if rr.random() < 0.18 and gaps else 0)
                c = c - n * (d / 2 + sb)
                yaw = face + (180 if back else 0) + rr.uniform(-1.0, 1.0)
                out.append((h, back, c, yaw, rr.uniform(0.955, 1.055)))
                for a, b, x, y in same + at:
                    q = math.hypot(x - c[0], y - c[1])
                    if a == h:
                        cost += max(0, 42 - q) / 42 * (9 if b == back else 2.2) + (4 if q < 16 else 0)
                at.append((h, back, c[0], c[1]))
                s += w + (gaps[j] if j < len(gaps) else 0)
            for h, q in pin:
                m = [abs((o[2] - p0) @ t - q) for o in out if o[0] == h]
                cost += (min(m) if m else 30) * 1.0
            if best is None or cost < best[0]:
                best = (cost, out)
        if best is None:
            self.log.append(f"row {name}: nothing fits")
            return []
        res = []
        for h, back, c, yaw, sz in best[1]:
            i = self.add(MESHOF[h], c[0], c[1], z, yaw, (1, 1, sz) if h not in ("M", "K") else 1.0, tag=("house", h, back, name))
            res.append(self.building(i, HOUSE[h][2]))
        if pave:
            self.rows.append((p0, p1, n, z, pave))
        return res


def build_city(c):
    """地区ごとに家を並べる。数字は MAP.md A 節の高さと道に合わせてある"""
    # --- 名所
    c.landmark("guild", "SM_GuildHall", -45, 20)
    c.landmark("market", "SM_MarketHall", 0.5, 14.6, 0, 1.2)
    c.landmark("clock", "SM_ClockTower", 25.5, 38)
    c.landmark("cathedral", "SM_Cathedral", 0, 120.5, 20)
    c.landmark("towerA", "SM_ControlTower", -40, -71, 0, 0)
    c.landmark("gate", "SM_GateHouse", -68.5, 4.6, 0, 0)
    ALLH = "ABCDEFGHIJKL"
    # --- 本岸 (z=0)。p0→p1 の右手が道路
    c.row("W1a", (-19.6, 9.0), (-19.6, 16.0), fixed="C", tries=1)
    c.row("W1b", (-19.6, 23.4), (-19.6, 31.2), fixed="A", tries=1)
    c.row("Q2", (-14.5, -12.4), (12.2, -12.2), deck=ALLH, maxd=11, rear=.3)
    c.row("Q1", (-73, -12.8), (-43.5, -13.2), deck=ALLH, maxd=10.2)          # 間の空き地は工房からの索道が抜ける
    c.row("Q1b", (-34.6, -13.2), (-26, -13.4), deck="ABDJ", maxd=11)
    c.row("S", (-14, 31.3), (17.6, 31.0), deck=ALLH, maxd=11, pin=(("H", 16),), rear=0)
    c.row("E1", (20.3, 29.5), (20.6, 9.2), deck=ALLH, maxd=11, rear=.2)
    c.row("Q3", (20.5, -8.2), (61.5, -7.9), deck=ALLH + "M", maxd=14.5, pin=(("M", 33),), rear=.3)
    c.row("N1", (33.5, 9.2), (62, 9.6), deck=ALLH, maxd=12, pin=(("K", 14),))
    c.row("N2", (62, 38.6), (33.8, 38.2), deck=ALLH, maxd=11)
    c.row("Q4", (68, -12.4), (87.5, -12.2), fixed="NI", tries=60)
    c.row("N3", (68, 9.6), (88, 9.3), deck=ALLH, maxd=12)
    c.row("N4", (88, 38.4), (68, 38.7), deck=ALLH, maxd=11)
    c.row("N5", (102.6, 39.5), (102.2, 9.5), deck=ALLH + "M", maxd=14.5, pin=(("M", 14),))
    c.row("Q5", (102.5, -12.3), (121.5, -12.4), deck=ALLH, maxd=11)
    c.row("G1", (-62.4, 12.8), (-62.0, 44.4), deck=ALLH, maxd=12.5)
    c.row("G2", (-80.0, 11.0), (-80.2, 44.0), deck=ALLH, maxd=12.5)
    c.row("Q0", (-105, -13.0), (-82.5, -12.8), deck=ALLH, maxd=12, rear=.2, pave=1.2)
    # --- 西岸 (z=0)
    c.row("WW", (-64.5, -47.4), (-104, -47.6), fixed=["WB", "WA"], tries=60)
    c.row("WY", (-25.6, -47.2), (-61.6, -47.4), deck=ALLH + "M", maxd=14.5, pin=(("M", 6),), alleys=1, rear=.5)
    c.row("YW", (-60.5, -87.5), (-60.8, -62.5), deck=ALLH, maxd=12)
    c.row("YS", (-22.6, -88.4), (-60.0, -88.0), deck=ALLH, maxd=12, alleys=1)
    c.row("WE", (20.5, -47.6), (-14.0, -47.4), fixed=["WB", "WA"], tries=60)
    c.row("BS", (61.8, -53.0), (20.8, -53.2), deck=ALLH, maxd=12, pin=(("L", 21),), rear=.15)
    c.row("BE", (88, -47.6), (67.8, -47.4), deck=ALLH, maxd=9.5)
    c.row("BX", (121.5, -47.6), (102.4, -47.4), deck=ALLH, maxd=12)
    c.row("R2", (61, -74.6), (-15.0, -74.2), deck=ALLH, maxd=12.5, alleys=1)
    c.row("R3", (88, -74.4), (67.4, -74.7), deck=ALLH, maxd=12.5)
    c.row("R4", (121.5, -74.4), (102.5, -74.6), deck=ALLH, maxd=12.5)
    c.row("BR", (68, -68.0), (88, -67.8), deck=ALLH, maxd=8.7, rear=.7)
    # --- 段丘
    c.row("T1a", (-72, 52.6), (-17, 51.8), 6, deck=ALLH, maxd=10.5, alleys=1)
    c.row("T1b", (-13, 52.0), (57.5, 52.3), 6, deck=ALLH.replace("C", "").replace("K", ""), maxd=14.5, pin=(("M", 41),), alleys=1)
    c.row("T1c", (66, 52.0), (88, 52.4), 6, deck=ALLH, maxd=10.5)
    c.row("T1d", (102, 52.0), (122, 52.2), 6, deck=ALLH, maxd=12)
    c.row("T1e", (-72.5, 65.1), (-47.8, 65.2), 6, fixed="CDI", tries=60, pave=0, set_=(0, .08))
    c.row("T1f", (.5, 65.0), (23, 65.1), 6, fixed="ICC", tries=60, pave=0, set_=(0, .08))
    c.row("T2a", (-66, 82.4), (-10, 81.8), 12, deck=ALLH, maxd=12, alleys=1)
    c.row("T2b", (-4, 81.8), (56, 82.2), 12, deck=ALLH, maxd=12, pin=(("K", 30),), alleys=1)
    c.row("T2c", (64, 82.0), (88, 82.4), 12, deck=ALLH, maxd=12)
    c.row("T2d", (102, 82.0), (122, 82.3), 12, deck=ALLH, maxd=12)
    c.row("T3w", (-66, 113.2), (-33, 113.0), 20, deck=ALLH, maxd=12)
    c.row("T3e", (56, 116.0), (88, 116.2), 20, deck=ALLH, maxd=12)
    # --- 大堰。区画の中心を 10 m ずらして運河の正面に水門を置く
    ORDER = {-130: "", -110: "_B", -90: "G", -70: "", -50: "_B", -30: "G", -10: "_B", 10: "", 30: "G", 50: "_B", 70: "", 90: "_B", 110: "", 130: "_B"}
    for y, k in ORDER.items():
        c.add("SM_Weir_Gate" if k == "G" else "SM_Weir_Seg" + k, 140, y, tag="weir")
        c.add("SM_Weir_Crown", 140, y, 92, tag="weir")
        if k == "G" or y in (-130, 110):
            c.add("SM_Weir_Winch", 140, y, 92, tag="weir")
    # 遠い環: 100 m の弦をつないで一周させる
    m = 31

    def chain(d):
        x, y, a, out = 140.0, 140.0, math.pi / 2 + d / 2, []
        for _ in range(m):
            out.append((x + 50 * math.cos(a), y + 50 * math.sin(a), a))
            x, y, a = x + 100 * math.cos(a), y + 100 * math.sin(a), a + d
        return out, y
    lo, hi = math.radians(4.5), math.radians(6.5)
    for _ in range(50):
        mid = (lo + hi) / 2
        lo, hi = (mid, hi) if chain(mid)[1] > 0 else (lo, mid)
    for x, y, a in chain(lo)[0]:
        for s in (1, -1):
            c.add("SM_Weir_Far", x, s * y, 0, s * math.degrees(a - math.pi / 2), tag="far")
    # --- 水道橋と橋
    for k in range(22):
        c.add("SM_Aqueduct_Bay", 95, -105 + 10 * k + 0.0, tag="aqueduct")
    c.add("SM_Aqueduct_End", 95, 115, tag="aqueduct")
    c.add("SM_Aqueduct_End", 95, -115, 0, 180, tag="aqueduct")
    c.add("SM_Bridge_Stone", -20, -30, tag="bridge")
    c.add("SM_Bridge_Foot", 63.6, -30, tag="bridge")
    # --- 外周の家列 (遠景用, 40 m)
    far = []
    for x in (-103, -60.5, -18, 24.5, 67, 109.5):
        far.append((x, -112 + R.uniform(-1.5, 1.5), 0, 90))
        far.append((x + R.uniform(-1, 1), 152 + R.uniform(-2, 2), 20, -90))
    for y in (-84, -43, -2, 38.8):
        far.append((-114 - (3 if y == -42 else 0), y, 0, 0))
    far += [(-98, 66, 6, 90), (-97, 92, 12, 90), (-99, 119, 20, 90), (-46, 137.4, 20, -90), (104, 124, 20, 180)]
    rf = random.Random(5)
    for k in range(190):
        a = rf.uniform(0.18, 2 * math.pi - 0.18)
        r = 160 + 330 * rf.random() ** 1.25
        x, y = -25 + r * math.cos(a), r * 1.05 * math.sin(a)
        if x > 95 or (-150 < x < 150 and abs(y) < 172) or math.hypot(x + 900, y) > 985:
            continue
        if any(math.hypot(x - q[0], y - q[1]) < 27 for q in far):
            continue
        far.append((x, y, far_z(x, y), rf.choice((0, 90, 180, 270)) + rf.uniform(-14, 14)))
    for k, (x, y, z, yaw) in enumerate(far):
        i = c.add("SM_FarHouse_" + "ABCD"[(k * 7 + k // 4) % 4], x, y, z, yaw + (180 if k % 3 == 1 else 0), (1, 1, rf.uniform(.92, 1.12)), tag="farhouse")
        if k < 21:
            i.body = obb(i.x, i.y, i.yaw, (-6.2, 6.2, -20, 20))
            c.bld.append(i)


def far_z(x, y):
    """遊べる箱の外の地面の高さ。北は丘, 南と西はなだらかに下る"""
    n = max(0.0, min(1.0, (y - 40) / 105))
    d = max(0.0, math.hypot(max(abs(x) - 130, 0), max(abs(y) - 140, 0)))
    return 20 * n * max(0.0, 1 - d / 420) - 1.2 * (1 - math.exp(-d / 90))


# ---------------------------------------------------------------- 仕掛け・道具
def gimmicks(c):
    G = c.gim

    def g(cls, name, x, y, z, yaw=0.0, **p):
        G.append({"class": cls, "name": name, "at": ue((x, y, z)) + [round(-yaw, 2)], "props": p, "_p": (x, y, z, yaw)})

    def d(mesh, x, y, z, yaw=0.0):
        if mesh in c.geo:
            c.dyn.append(Inst(mesh, x, y, z, yaw, tag="gimmick"))
    guild, clock, tA, cath = (c.lm[k] for k in ("guild", "clock", "towerA", "cathedral"))
    # 昇降機: 大堰と北の段丘
    g("Lift", "LiftWeir", 135.05, -10, 0, 180, stops=[0, 2200, 4500], speed=520, wait=2.5)
    d("SM_Lift_Car", 135.05, -10, .34, 180)
    for k in range(10):
        d("SM_Lift_Mast_5m", 135.05, -10, 5 * k, 180)
    d("SM_Lift_Head", 135.05, -10, 50, 180)
    for z in (9.5, 17.0, 31.0, 40.0):
        c.add("SM_Lift_Tie", 135.05, -10, z, 180, (1.42, 1, 1), tag="lift")
    g("Lift", "LiftTerrace", 72, 103.1, 12, 90, stops=[0, 800], speed=300, wait=2.5)
    d("SM_Lift_Car", 72, 103.1, 12.34, 90)
    for k in range(3):
        d("SM_Lift_Mast_5m", 72, 103.1, 12 + 5 * k, 90)
    # 索道: 高い側から。端点は支柱の上の索 (床 + 2.82)
    H = 2.82

    def zipl(name, a, b, za=H, zb=H):
        g("Zipline", name, *a, 0, points=[ue((a[0], a[1], a[2] + za)), ue((b[0], b[1], b[2] + zb))])
    c.zipl = zipl
    # 水車・水門・起重機
    g("Wheel", "WheelMill", 74, -23.95, .55, 0, degrees_per_second=9)
    d("SM_Wheel_Frame", 74, -23.95, .55)
    d("SM_Wheel_Rim", 74, -23.95, .55)
    for k, y in enumerate((-90, -30, 30)):
        g("Gate", f"Gate{(1, 0, 2)[k]}", 141.9, y, 24, 180, great=True, open_height=1400, start_open=0.35)
        d("SM_Gate_Leaf", 141.9, y, 24, 180)
        d("SM_Gate_Frame", 141.9, y, 24, 180)
    for k, y in enumerate((-33.25, -26.75)):
        g("Gate", f"Sluice{k}", -78, y, -7, 180, great=False, open_height=300, start_open=0.4)
        d("SM_Sluice_Frame", -78, y, -7, 180)
        d("SM_Sluice_Leaf", -78, y, -6.2, 180)
    g("Crane", "CraneQuay", 15.6, -17.9, 0, -62, swing_degrees=70, period=16)
    g("Crane", "CraneStore", 98.5, -44.0, 0, 128, swing_degrees=60, period=19)
    for x, y, a in ((15.6, -17.9, -62), (98.5, -44.0, 128)):
        d("SM_Crane_Base", x, y, 0, a)
        d("SM_Crane_Jib", x, y, 6, a)
        d("SM_Crane_Treadwheel", x, y, 2.42, a)
    # 制御盤 (前面 +X に立つ)
    p = tA.pt((160, 0, 1600))
    g("Console", "ConsoleA", *p, tA.yaw, stage=0)
    q = clock.pt((-150, 0, 4400))                 # 東の開口は索道が使うので, 西寄りから大堰を見渡して操作する
    g("Console", "ConsoleB", *q, clock.yaw + 180, stage=1)
    g("Console", "ConsoleC", 140.35, 10, 45, 180, stage=2)
    s, sy = guild.pt((40, -340, 1400)), guild.yaw + 221
    g("Console", "ConsoleHub", *s, sy, stage=3)
    c.cons = [p, q, np.array((140.35, 10, 45.0)), s]
    for x, y, z, a in ((*p, tA.yaw), (*q, clock.yaw + 180), (140.35, 10, 45, 180), (*s, sy)):
        d("SM_Console", x, y, z, a)
    # 蒸気口: 屋根や水道橋へ打ち上げる
    for name, x, y, z, to, over in (("VentMarket", -15.8, 1.6, 0, (-10.0, -2.4, 15.0), 2.5), ("VentYard", -49.5, -77.5, 0, (-35.8, -75.2, 16.0), 4), ("VentClock", 17.6, 41.4, 0, (30.4, 53.7, 15.0), 2.5),
                                    ("VentWehr", 131.5, 3.0, 0, (138.6, 5.6, 22.0), 2.5), ("VentAqueduct", 100.4, -4.0, 0, (96.4, -4.5, 30.0), 2.5), ("VentBasinN", 18.2, -11.0, 0, (32.3, -7.4, 14.1), 4),
                                    ("VentBasinS", 63.6, -49.6, 0, (58.2, -62.4, 13.5), 2.5), ("VentTerrace", -14.6, 48.4, 6, (-7.6, 61.5, 21.2), 4), ("VentWorks", 64.7, 24.5, 0, (73.7, 10.3, 19.4), 2.5)):
        vz = math.sqrt(2 * GRAV * (to[2] + over - z))                    # 行き先より over m 高く上がってから降りる
        t = vz / GRAV + math.sqrt(2 * over / GRAV)
        g("Vent", name, x, y, z, 0, launch_velocity=[round((to[0] - x) / t * 100), -round((to[1] - y) / t * 100), round(vz * 100)])
        c.gim[-1]["_to"] = to
        d("SM_Vent_Base", x, y, z)
    # 圧力タンク
    for x, y, z, a in ((-47.5, -63.0, 0, 20), (-29.5, -67.0, 0, 80), (-35.2, -80.5, 0, 10), (-55.0, -80.0, 0, 95), (29.0, -51.2, 0, 8), (52.5, -10.4, 0, 90), (38.5, -49.5, 0, 170),
                       (130.0, 12.2, 0, 60), (128.4, -13.0, 0, 15), (71.5, 25.8, 0, 75), (20.8, 45.9 + 1.2, 6, 0), (31.0, 104.0 - 1.0, 12, 90), (45.0, 112.0, 20, 40)):
        g("Tank", f"Tank{len(G):02d}", x, y, z, a)
        d("SM_Tank", x, y, z, a)
    # 警鐘
    for n, x, y, z, a in (("BellQuay", -10.2, -17.8, 0, 15), ("BellTerrace", 60.2, 46.8, 6, 0), ("BellWehr", 126.6, 9.0, 0, 90), ("BellYard", -23.0, -83.5, 0, 40)):
        g("Bell", n, x, y, z, a)
        d("SM_Bell_Frame", x, y, z, a)
        d("SM_Bell", x, y, z + 2.05, a)
    # 工房の的と弾薬箱
    for k, t in enumerate(((560, 560), (560, 690), (150, 720))):
        x, y, z = guild.pt((*t, 1400))
        g("Target", f"Target{k}", x, y, z, 180, travel=[0, 120, 0] if k == 0 else [0, 0, 0], period=5, swing=False)
        d("SM_Target_Stand", x, y, z, 180)
        d("SM_Target_Plate", x, y, z + .3, 180)
    x, y, z = guild.pt((-150, 730, 1400))
    g("Target", "TargetSwing", x, y, z, 215, travel=[0, 0, 0], period=4, swing=True)
    d("SM_Target_Gallows", x, y, z, 215)
    d("SM_Target_Swing", x, y, z + 2.02, 215)
    gx = guild.pt((140, -700, 1400))
    for n, x, y, z, a in (("AmmoHub", *gx, 90), ("AmmoA1", *tA.pt((-250, -250, 1600)), 45), ("AmmoA2", -33.8, -61.8, 0, 100), ("AmmoB1", *clock.pt((-230, 210, 4400)), 0),
                          ("AmmoB2", 14.6, 29.3, 0, -90), ("AmmoC1", 139.2, 2.6, 45, 180), ("AmmoC2", 139.2, 17.6, 22, 180), ("AmmoC3", 127.2, -4.8, 0, 160),
                          ("AmmoBoss1", 20.9, -13.0, 0, -80), ("AmmoBoss2", 57.0, -47.6, 0, 95), ("AmmoBoss3", 46.0, -9.6, 0, -90), ("AmmoBoss4", 23.0, -51.3, 0, 90)):
        g("AmmoCrate", n, x, y, z, a)
        d("SM_AmmoCrate", x, y, z, a)


# ---------------------------------------------------------------- 地面
CANAL = (-104.0, 122.0, -39.0, -21.0)
BASIN = (20.0, 60.0, -45.0, -15.0)
PITS = [(124.5, 141.0, 18.0, 42.0), (124.5, 141.0, -102.0, -78.0), (124.0, 141.0, -42.0, -18.0)]        # 大水門の減勢池
ABUT = (-81.0, -75.0)                    # 小水門の取付
WPIT = (66.5, 81.5)                      # 水車の落とし込み
LEVELS = [(-120.0, 45.0, 0.0), (45.0, 75.0, 6.0), (75.0, 105.0, 12.0), (105.0, 140.0, 20.0)]
# 段丘の階段: 登り口 x, 向き, 壁の y, 下, 上, 幅
STAIRS = [(-31.0, 1, 45, 0, 6, 3.0), (51.8, 1, 45, 0, 6, 2.8), (-15.0, 1, 75, 6, 12, 3.0), (59.5, -1, 75, 6, 12, 3.0), (-46.0, 1, 75, 6, 12, 2.8),
          (13.0, 1, 105, 12, 20, 3.4), (-44.0, 1, 105, 12, 20, 3.0)]
# 岸壁の階段 (下の荷揚げ場へ): 上端 x, 向き(降りる方向), 北岸か
QSTAIRS = [(-58.0, 1, True), (-4.0, -1, True), (104.0, 1, True), (-47.0, -1, False), (4.5, 1, False), (82.0, -1, False), (-98.0, 1, False)]
WALLS = [  # 庭の塀 (x0,y0,x1,y1,z,高さ)
    (-60.5, 1.9, -43.2, 1.8, 0, 2.0), (-40.6, 1.8, -26.2, 2.0, 0, 1.9), (34.0, 24.6, 46.8, 24.3, 0, 1.9), (50.0, 24.3, 61.8, 24.5, 0, 2.1), (68.2, 20.6, 68.2, 26.4, 0, 1.9),
    (103.0, -1.8, 121.0, -1.6, 0, 2.0), (-14.0, -86.8, 17.0, -87.2, 0, 2.1), (24.0, -87.4, 60.5, -87.0, 0, 2.0), (-20.0, 65.9, -17.2, 73.2, 6, 1.8), (43.2, 66.0, 43.4, 74.6, 6, 1.8),
    (-60.0, 94.6, -36.0, 94.8, 12, 1.8), (-28.0, 94.9, -8.0, 94.6, 12, 1.9), (40.0, 95.0, 66.0, 95.2, 12, 1.8), (56.0, 112.0, 56.2, 105.9, 20, 1.5)]


def stair_run(z0, z1):
    n = math.ceil((z1 - z0) / 0.172)
    return n, n * 0.292


def level_at(x, y):
    for a, b, z in LEVELS:
        if y < b:
            return z
    return 20.0


_LAT = np.random.default_rng(11).random((256, 256))


def vnoise(x, y, s=1.0, k=0):
    """値ノイズ 0..1"""
    x, y = np.asarray(x, float) * s + 17.3 * k, np.asarray(y, float) * s - 9.1 * k
    i, j = np.floor(x).astype(int), np.floor(y).astype(int)
    f, g = x - i, y - j
    f, g = f * f * (3 - 2 * f), g * g * (3 - 2 * g)
    a = lambda p, q: _LAT[(i + p) & 255, (j + q) & 255]
    return (a(0, 0) * (1 - f) + a(1, 0) * f) * (1 - g) + (a(0, 1) * (1 - f) + a(1, 1) * f) * g


def fbm(x, y, s=1.0, k=0):
    return .55 * vnoise(x, y, s, k) + .3 * vnoise(x, y, s * 2.1, k + 3) + .15 * vnoise(x, y, s * 4.3, k + 7)


SIZE = {"Cobble": 2.0, "Flagstone": 3.0, "StoneRubble": 2.5, "StoneAshlar": 4.0, "StoneTrim": 2.0, "GravelWet": 2.0, "MossGround": 2.0, "IronForged": 1.0, "TimberOak": 2.0, "Water": 4.0}


class MB:
    """面を溜めて、最後に 40 m 区画へ分ける"""

    def __init__(self):
        self.p, self.c, self.f, self.uv, self.m, self.sm, self.n = [], [], [], [], [], [], 0
        self.mats = []

    def add(self, mat, p, f, uv, col, smooth=False):
        if mat not in self.mats:
            self.mats.append(mat)
        p, f = np.asarray(p, float), np.asarray(f, int)
        self.p.append(p)
        self.c.append(np.broadcast_to(np.asarray(col, float), (len(p), 4)))
        self.f.append(f + self.n)
        self.uv.append(np.asarray(uv, float))
        self.m.append(np.full(len(f), self.mats.index(mat)))
        self.sm.append(np.full(len(f), smooth))
        self.n += len(p)

    def grid(self, mat, P, UV, col, keep=None, flip=False, smooth=True):
        """P: (a,b,3)"""
        a, b = P.shape[:2]
        i = np.arange(a * b).reshape(a, b)
        q = np.stack([i[:-1, :-1], i[1:, :-1], i[1:, 1:], i[:-1, 1:]], -1).reshape(-1, 4)
        if keep is not None:
            q = q[keep.reshape(-1)]
        if flip:
            q = q[:, ::-1]
        if not len(q):
            return
        u, inv = np.unique(q, return_inverse=True)
        self.add(mat, P.reshape(-1, 3)[u], inv.reshape(-1, 4), UV.reshape(-1, 2)[q], np.asarray(col).reshape(-1, 4)[u] if np.ndim(col) > 1 else col, smooth)

    def block(self, c, size, yaw=0.0, mat="StoneTrim", ch=0.02, col=None, bottom=False, tilt=(0, 0), grain=0):
        """面取り付きの石や材木。c=中心"""
        hx, hy, hz = (s / 2 for s in size)
        ch = min(ch, hx * .6, hy * .6, hz * .6)
        L = [(-hx, -hy, -hz), (hx, -hy, -hz), (hx, hy, -hz), (-hx, hy, -hz), (-hx, -hy, hz - ch), (hx, -hy, hz - ch), (hx, hy, hz - ch), (-hx, hy, hz - ch),
             (-hx + ch, -hy + ch, hz), (hx - ch, -hy + ch, hz), (hx - ch, hy - ch, hz), (-hx + ch, hy - ch, hz)]
        F = [(0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7), (4, 5, 9, 8), (5, 6, 10, 9), (6, 7, 11, 10), (7, 4, 8, 11), (8, 9, 10, 11)]
        if bottom:
            F.append((3, 2, 1, 0))
        L = np.array(L)
        k = SIZE.get(mat.split("_")[0], 2.0)
        o = np.array([R.random(), R.random()]) * 5
        uv = []
        for q in F:
            a = L[list(q)]
            n = np.abs(np.cross(a[1] - a[0], a[2] - a[0]))
            w = int(np.argmax(n))
            uv.append((a[:, [(1, 2), (0, 2), (0, 1)][w]] if not grain or w != 0 else a[:, [1, 2]]) / k + o)
        r = np.array(Matrix.Rotation(math.radians(yaw), 3, "Z") @ Matrix.Rotation(tilt[0], 3, "X") @ Matrix.Rotation(tilt[1], 3, "Y"))
        p = L @ r.T + np.array(c)
        # 面ごとに頂点を分けて角を立てる
        idx = np.array(F).reshape(-1)
        t = R.uniform(.62, 1.0)
        if col is None:
            g = .12 + .25 * vnoise(c[0], c[1], .3, 2)
            col = (1, g, .15 + .5 * max(0, vnoise(c[0], c[1], .16, 5) - .45), t)
        self.add(mat, p[idx], np.arange(len(idx)).reshape(-1, 4), np.array(uv), (*col[:3], t))

    def wall(self, a, b, z0, z1, mat, off=0.0, seed=0, water=None, amp=.025, du=1.5, dv=1.1, base_z=None):
        """a→b の右手側を向く石垣。わずかに波打たせる"""
        a, b = np.array(a, float), np.array(b, float)
        L = float(np.hypot(*(b - a)))
        if L < .05 or z1 - z0 < .02:
            return
        t = (b - a) / L
        n = np.array([t[1], -t[0]])
        nu, nv = max(1, round(L / du)), max(1, round((z1 - z0) / dv))
        s, z = np.meshgrid(np.linspace(0, L, nu + 1), np.linspace(z0, z1, nv + 1), indexing="ij")
        w = a[None, None] + t * s[..., None]
        k = (vnoise(s + a[0] * 1.3 + a[1], z, .45, seed) - .5) * 2 * amp
        k[0] = k[-1] = 0
        k[:, -1] = 0
        P = np.dstack([w[..., 0] + n[0] * (k + off), w[..., 1] + n[1] * (k + off), z])
        size = SIZE[mat]
        h = z - (base_z if base_z is not None else z0)
        N = fbm(w[..., 0] + w[..., 1], z, .22, seed)
        G = np.clip(.12 + .5 * np.exp(-h / .9) + .45 * (N - .45), 0, 1)
        B = np.clip(.62 * np.exp(-h / 1.4) * (.4 + N) + .55 * np.clip(N - .5, 0, 1), 0, 1)
        if water is not None:
            B = np.clip(np.maximum(B, 1.05 * np.exp(-np.maximum(z - water - .25, 0) / .8) * (.55 + .6 * N)), 0, 1)
            G = np.clip(G + .5 * np.exp(-np.abs(z - water - .2) / .35), 0, 1)
        C = np.dstack([np.ones_like(z), G, B, .75 + .25 * vnoise(w[..., 0] * .3, w[..., 1] * .3 + z * .1, 1, seed + 1)])
        UV = np.dstack([(s + a[0] * .77 + a[1] * .31) / size, z / size])
        self.grid(mat, P, UV, C, smooth=True)

    def coping(self, a, b, z, w=.5, h=.2, out=.06, mat="StoneTrim", lo=.9, hi=1.7, centre=False):
        """壁の天端に並ぶ笠石。a→b の右手側へ out だけ出す"""
        a, b = np.array(a, float), np.array(b, float)
        L = float(np.hypot(*(b - a)))
        t = (b - a) / max(L, 1e-6)
        n = np.array([t[1], -t[0]])
        yaw = math.degrees(math.atan2(t[1], t[0]))
        s = 0.0
        while s < L - .05:
            l = min(R.uniform(lo, hi), L - s)
            if L - s - l < .35:
                l = L - s
            c = a + t * (s + l / 2) + n * ((0 if centre else out - w / 2) + R.uniform(-.012, .012))
            self.block((c[0], c[1], z - h / 2 + R.uniform(-.004, .014)), (l - .012, w, h), yaw + R.uniform(-.35, .35), mat, .022, tilt=(R.uniform(-.01, .01), 0))
            s += l


def rects(x0, x1, y0, y1, holes):
    """矩形から穴を引いて、重ならない矩形へ分ける"""
    ys = sorted({y0, y1, *(v for h in holes for v in h[2:4] if y0 < v < y1)})
    out = []
    for a, b in zip(ys, ys[1:]):
        m = (a + b) / 2
        x = x0
        for h in sorted([h for h in holes if h[2] < m < h[3] and h[1] > x0 and h[0] < x1]):
            if h[0] > x:
                out.append((x, h[0], a, b))
            x = max(x, h[1])
        if x < x1:
            out.append((x, x1, a, b))
    return out


def ground(c, visual=True):
    """返り値 (MB, 当たり [(種類, 8 頂点など)])。当たりは凸の点群で持つ"""
    m, S = MB(), []

    def solid(x0, x1, y0, y1, z0, z1):
        S.append(np.array([(x, y, z) for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)], float))
    X0, X1, Y0, Y1 = BOX
    holes = [CANAL, BASIN, *PITS]
    # ---- 当たり
    for r in rects(X0, X1, Y0, 45, holes):
        solid(*r, -8, 0)
    solid(X0, X1, 45, 75, -1, 6)
    solid(X0, X1, 75, 105, 5, 12)
    solid(X0, X1, 105, Y1, 11, 20)
    solid(CANAL[0], CANAL[1], -45, -15, -8.5, -7)
    for p in PITS:
        solid(*p, -8, -2.6)
    solid(ABUT[0], ABUT[1], -39, -36.35, -8, 0)
    solid(ABUT[0], ABUT[1], -23.65, -21, -8, 0)
    LQN = [(-104, ABUT[0]), (ABUT[1], 20), (60, WPIT[0]), (WPIT[1], 122)]
    LQS = [(-104, ABUT[0]), (ABUT[1], 20), (60, 122)]
    for a, b in LQN:
        solid(a, b, -23.5, -21, -8, -3.5)
    for a, b in LQS:
        solid(a, b, -39, -36.5, -8, -3.5)
    solid(20, 60, -16.6, -15, -8, -3.5)
    solid(20, 60, -45, -43.4, -8, -3.5)
    solid(122, 124, -39, -21, -8, -.12)                      # 減勢池の堰
    for y0, y1 in ((-39, -34.6), (-25.4, -21)):
        solid(122, 124, y0, y1, -8, .95)
    for y0, y1 in ((-41.4, -38.3), (-31.7, -28.3), (-21.7, -18.6)):
        solid(92.7, 97.3, y0, y1, -8, -.85)                  # 水道橋の脚の土台
    if visual:
        ground_faces(c, m, holes, LQN, LQS)
    # ---- 階段
    for x, dx, yw, z0, z1, w in STAIRS:
        n, run = stair_run(z0, z1)
        x1 = x + dx * run
        q = []
        for y in (yw - w, yw):
            q += [(x - dx * .3, y, z0 - .4), (x, y, z0 + .02), (x1, y, z1), (x1, y, z0 - .4)]
        S.append(np.array(q))
        solid(min(x1, x1 + dx * 3.2), max(x1, x1 + dx * 3.2), yw - w, yw + .05, z0 - .5, z1)
        ox = x1 + dx * 3.2
        solid(min(ox, ox + dx * .4), max(ox, ox + dx * .4), yw - w, yw, z0 - .5, z1 + .95)
        solid(min(x1, ox), max(x1, ox), yw - w - .35, yw - w, z0 - .5, z1 + .95)
        # 外側の袖壁 (手すり代わり)
        S.append(np.array([(xx, y, z) for y in (yw - w - .35, yw - w) for xx, z in ((x + dx * .2, z0 - .5), (x + dx * .2, z0 + .75), (x1, z1 + .95), (x1, z0 - .5))]))
        if visual:
            stair_faces(m, x, dx, yw - w, yw, z0, z1, n, run)
    for x, dx, north in QSTAIRS:
        n, run = stair_run(-3.5, 0)
        y0, y1 = (-22.35, -21) if north else (-39, -37.65)
        S.append(np.array([(xx, y, z) for y in (y0, y1) for xx, z in ((x, 0), (x, -3.9), (x + dx * run, -3.5), (x + dx * (run + .2), -3.9))]))
        if visual:
            stair_faces(m, x + dx * run, -dx, y0, y1, -3.5, 0, n, run, sleeve=False)
    # ---- 胸壁 (階段の上がり口は空ける)
    for yw, z in ((45, 6), (75, 12), (105, 20)):
        gaps = [(min(a, b) - .05, max(a, b) + .05) for x, dx, w_, z0, z1, w in STAIRS if w_ == yw for a, b in [(x + dx * stair_run(z0, z1)[1], x + dx * (stair_run(z0, z1)[1] + 3.2))]]
        gaps += [(92.9, 97.1)]
        gaps += {45: [(-6.0, -3.4), (30.0, 33.5), (108.0, 111.0)], 75: [(26.0, 29.0), (-84.0, -80.0)], 105: [(69.9, 74.1), (-10.0, -7.0)]}[yw]
        x = X0
        for a, b in sorted(gaps) + [(X1, X1)]:
            if a > x + .3:
                solid(x, a, yw + .02, yw + .42, z - .2, z + .92)
                if visual:
                    m.wall((x, yw + .02), (a, yw + .02), z, z + .8, "StoneRubble", seed=3, base_z=z - 3)
                    m.wall((a, yw + .42), (x, yw + .42), z, z + .8, "StoneRubble", seed=4)
                    m.wall((x, yw + .42), (x, yw + .02), z, z + .8, "StoneRubble", seed=4, amp=0)
                    m.wall((a, yw + .02), (a, yw + .42), z, z + .8, "StoneRubble", seed=4, amp=0)
                    m.coping((x, yw + .22), (a, yw + .22), z + .94, .52, .16, centre=True)
            x = b
    # ---- 減勢池の縁
    for x0, x1, y0, y1 in PITS:
        for a, b, u, v in ((x0 - .6, x0, y0 - .6, y1 + .6), (x0, 139.0, y0 - .6, y0), (x0, 139.0, y1, y1 + .6)):
            if (x0, y0) == (124.0, -42.0) and b == x0:
                for uu, vv in ((y0 - .6, -39), (-21, y1 + .6)):
                    solid(a, b, uu, vv, -1, .95)
                    if visual:
                        rim(m, a, b, uu, vv)
                continue
            solid(a, b, u, v, -1, .95)
            if visual:
                rim(m, a, b, u, v)
    # ---- 庭の塀
    for x0, y0, x1, y1, z, h in WALLS:
        p, q = np.array((x0, y0)), np.array((x1, y1))
        t = (q - p) / np.hypot(*(q - p))
        nn = np.array([t[1], -t[0]]) * .17
        S.append(np.array([(*e, zz) for e in (p + nn, q + nn, q - nn, p - nn) for zz in (z - .3, z + h)]))
        if visual:
            for a, b in ((p + nn, q + nn), (q - nn, p - nn), (p - nn, p + nn), (q + nn, q - nn)):
                m.wall(a, b, z, z + h - .1, "StoneRubble", seed=int(x0) % 13, amp=.012 if np.hypot(*(b - a)) > 1 else 0)
            m.coping(p, q, z + h, .46, .13, centre=True, lo=.6, hi=1.1)
    # ---- 歩道
    for k, (p, q, n, z, w) in enumerate(c.rows):
        h = .09 + (k % 4) * .012
        a, b, d = p - n * .8, q - n * .8, n * (w + .8)
        S.append(np.array([(*e, zz) for e in (a, b, b + d, a + d) for zz in (z - .2, z + h)]))
        if visual:
            pavement(c, m, p, q, n, z, w, h)
    return m, S


def rim(m, a, b, u, v):
    for p, q in (((a, u), (b, u)), ((b, u), (b, v)), ((b, v), (a, v)), ((a, v), (a, u))):
        m.wall(p, q, -.02 if True else 0, .8, "StoneAshlar", seed=5, amp=.01, water=-.1)
    if b - a > v - u:
        m.coping((a, (u + v) / 2), (b, (u + v) / 2), .96, .72, .18, centre=True)
    else:
        m.coping(((a + b) / 2, u), ((a + b) / 2, v), .96, .72, .18, centre=True)


def stair_faces(m, x, dx, y0, y1, z0, z1, n, run, sleeve=True):
    """x から dx 方向へ登る。段石は 1 段ずつわずかに狂わせる"""
    rise, going = (z1 - z0) / n, run / n
    for i in range(n):
        z = z0 + rise * (i + 1)
        cx = x + dx * (going * (i + .5) + .02)
        m.block((cx, (y0 + y1) / 2, z - rise / 2 - .01 + R.uniform(-.004, .003)), (going + .05, y1 - y0, rise + .02), R.uniform(-.25, .25), "StoneTrim", .018,
                col=(1, .3 + .25 * R.random(), .22 + .3 * R.random(), 1))
        if not sleeve:
            for y, s in ((y0, 1), (y1, -1)):
                p = ((cx - going / 2, y), (cx + going / 2, y)) if s > 0 else ((cx + going / 2, y), (cx - going / 2, y))
                m.wall(*p, z0, z - rise, "StoneRubble", seed=2, amp=0, du=9, dv=9)
    if not sleeve:
        xe = x + dx * run
        m.wall(*(((xe, y0), (xe, y1)) if dx > 0 else ((xe, y1), (xe, y0))), z0, z1, "StoneRubble", seed=2, amp=0)
        return
    # 袖壁と踊り場
    ya, yb, x1 = y0 - .35, y0, x + dx * run
    xs = np.linspace(x + dx * .2, x1, 9)
    zt = np.interp(np.abs(xs - x), [0, run], [z0 + .72, z1 + .82])
    for y, s in ((ya, 1), (yb, -1)):
        P = np.stack([np.stack([xs, np.full(9, y), np.full(9, z0 - .02)], -1), np.stack([xs, np.full(9, y), (z0 + zt) / 2], -1), np.stack([xs, np.full(9, y), zt], -1)], 1)
        C = np.dstack([np.ones((9, 3)), np.tile([.6, .3, .15], (9, 1)), np.tile([.6, .25, .1], (9, 1)), np.ones((9, 3)) * .9])
        m.grid("StoneRubble", P, np.dstack([P[..., 0] / 2.5, P[..., 2] / 2.5]), C, flip=(s > 0) != (dx > 0))
    p = ((x + dx * .2, ya), (x + dx * .2, yb)) if dx < 0 else ((x + dx * .2, yb), (x + dx * .2, ya))
    m.wall(*p, z0, zt[0], "StoneRubble", seed=2, amp=0)
    k = 7
    a = math.atan2(z1 + .82 - z0 - .72, run)
    for i in range(k):
        f = (i + .5) / k
        m.block((x + dx * (.2 + (run - .2) * f), y0 - .175, z0 + .72 + (z1 - z0 + .1) * (.2 / run + (1 - .2 / run) * f) + .05), ((run - .2) / k / math.cos(a) + .01, .46, .13), 0, "StoneTrim", .02, tilt=(0, -dx * a))
    xo = x1 + dx * 3.2
    lo, hi = min(x1, xo), max(x1, xo)
    m.wall((lo, ya), (hi + (.4 if dx > 0 else 0), ya), z0, z1 + .8, "StoneRubble", seed=6)
    m.wall((hi, yb), (lo, yb), z1, z1 + .8, "StoneRubble", seed=6)
    e = xo + dx * .4
    if dx > 0:
        m.wall((e, ya), (e, y1), z0, z1 + .8, "StoneRubble", seed=6)
        m.wall((xo, y1), (xo, yb), z1, z1 + .8, "StoneRubble", seed=6, amp=0)
    else:
        m.wall((e, y1), (e, ya), z0, z1 + .8, "StoneRubble", seed=6)
        m.wall((xo, yb), (xo, y1), z1, z1 + .8, "StoneRubble", seed=6, amp=0)
        m.wall((e, ya), (lo, ya), z0, z1 + .8, "StoneRubble", seed=6)
    m.coping((lo, y0 - .175), (hi, y0 - .175), z1 + .95, .48, .16, centre=True)
    m.coping((xo + dx * .2, ya), (xo + dx * .2, y1), z1 + .95, .5, .16, centre=True)
    g = np.linspace(lo, hi, 4), np.linspace(y0, y1 + .05, 4)
    XX, YY = np.meshgrid(*g, indexing="ij")
    m.grid("Flagstone", np.dstack([XX, YY, np.full_like(XX, z1 - .014)]), np.dstack([XX / 3, YY / 3]), (1, .3, .2, .9))


def pavement(c, m, p, q, n, z, w, h):
    """家並みの前の敷石と縁石・側溝"""
    L = float(np.hypot(*(q - p)))
    t = (q - p) / L
    k = max(2, round(L / 1.1))
    s, d = np.meshgrid(np.linspace(0, L, k + 1), np.array([-.8, 0, .55, w - .26]), indexing="ij")
    P = p[None, None] + t * s[..., None] + n * d[..., None]
    zz = z + h + (vnoise(P[..., 0], P[..., 1], .7, 3) - .5) * .016
    g = np.clip(.5 * np.exp(-np.maximum(d, 0) / .3) + .5 * (fbm(P[..., 0], P[..., 1], .5, 1) - .35), 0, 1)
    b = np.clip(.55 * np.exp(-np.maximum(d, 0) / .2) * fbm(P[..., 0], P[..., 1], .3, 4) * 1.6 + .5 * np.clip(fbm(P[..., 0], P[..., 1], .18, 8) - .52, 0, 1), 0, 1)
    m.grid("Flagstone", np.dstack([P, zz]), np.dstack([s, d + 3.3 * (abs(p[0]) % 1)]) / 3.0, np.dstack([np.ones_like(g), g, b, .8 + .2 * vnoise(s, d, .4, 6)]))
    m.coping(p + n * (w - .13), q + n * (w - .13), z + h + .012, .27, .3, centre=True, lo=.7, hi=1.25)
    for e, f in ((p, 1), (q, -1)):                              # 端の小口
        a, b_ = e - n * .8, e + n * w
        m.wall(*((b_, a) if f > 0 else (a, b_)), z - .1, z + h, "StoneTrim", amp=0, du=9)
    # 側溝: 浅い皿形の石列。水気と苔が溜まる
    s, d = np.meshgrid(np.linspace(0, L, k + 1), np.array([0.0, .1, .22, .34, .44]), indexing="ij")
    P = p[None, None] + t * s[..., None] + n * (w + d)[..., None]
    dz = np.array([.012, -.012, -.02, -.012, .014])[None] + z + .022
    wet = np.clip(.45 + .5 * (fbm(s + p[0], d + p[1], .15, 9)), 0, 1)
    m.grid("StoneTrim", np.dstack([P, np.broadcast_to(dz, s.shape)]), np.dstack([s, d]) / 2.0, np.dstack([np.full_like(s, .85), np.full_like(s, .55), wet, np.full_like(s, .7)]))


PAINT = [  # 後の指定が勝つ (x0,x1,y0,y1,材質)
    (-120, 141, -120, -89, "MossGround"), (-120, -93.5, 10, 45, "MossGround"), (-105, -93, -11, -10, "Cobble"), (-18.5, 19, 0, 30, "Flagstone"), (-60, -25, -87, -58.6, "GravelWet"),
    (-46.5, -33.5, -77.5, -64.5, "Flagstone"), (121.8, 141, -120, 45, "Flagstone"), (-104, 122, -21, -18.8, "Flagstone"), (-104, 122, -41.2, -39, "Flagstone"), (18, 62, -15, -12.6, "Flagstone"),
    (18, 62, -47.4, -45, "Flagstone"), (33.6, 62, 21.5, 27.4, "GravelWet"), (68, 88, 21.2, 27.4, "GravelWet"), (-93, -80.2, 11, 45, "GravelWet"), (-60, -26, -2.4, 1.8, "MossGround"),
    (-75, -62.3, 12, 45, "GravelWet"), (-29.8, -19.8, 9, 31.5, "GravelWet"), (102, 122, -2.0, 1.0, "GravelWet"), (102, 122, 1, 9, "Cobble"),
    (-120, -73, 45, 75, "MossGround"), (-72, 141, 63, 75, "GravelWet"), (24, 60, 66, 75, "MossGround"), (-72, -46, 64, 75, "MossGround"), (98, 141, 62, 75, "MossGround"),
    (-120, 141, 94.4, 105, "MossGround"), (-120, -67, 75, 95, "MossGround"), (-6, 40, 93.5, 105, "GravelWet"), (64, 84, 94, 105, "GravelWet"),
    (-120, 141, 105, 140, "MossGround"), (-31, 55, 105.4, 140, "Flagstone"), (55, 90, 105.4, 115, "Cobble"), (-66, -31, 105.4, 113, "Cobble"), (98, 141, 105, 140, "GravelWet"),
    (-104, 122, -57, -47.6, "Cobble")]


def ground_faces(c, m, holes, LQN, LQS):
    X0, X1, Y0, Y1 = BOX

    def lines(a, b, cuts, step=1.3):
        k = sorted({a, b, *(v for v in cuts if a < v < b)})
        out = [a]
        for u, v in zip(k, k[1:]):
            n = max(1, round((v - u) / step))
            out += list(u + (v - u) * (np.arange(n) + 1) / n)
        return np.array(out)
    xc = [v for h in holes for v in h[:2]] + [v for p in PAINT for v in p[:2]] + [X0 + TILE * k for k in range(8)]
    yc = [v for h in holes for v in h[2:4]] + [v for p in PAINT for v in p[2:4]] + [Y0 + TILE * k for k in range(8)]
    for y0, y1, z in LEVELS:
        gx, gy = lines(X0, X1, xc), lines(y0, y1, yc)
        XX, YY = np.meshgrid(gx, gy, indexing="ij")
        cx, cy = (gx[1:] + gx[:-1]) / 2, (gy[1:] + gy[:-1]) / 2
        CX, CY = np.meshgrid(cx, cy, indexing="ij")
        mat = np.full(CX.shape, 0)
        names = ["Cobble", "Flagstone", "GravelWet", "MossGround"]
        for a, b, u, v, n in PAINT:
            mat[(CX > a) & (CX < b) & (CY > u) & (CY < v)] = names.index(n)
        ok = np.ones(CX.shape, bool)
        for h in holes:
            ok &= ~((CX > h[0]) & (CX < h[1]) & (CY > h[2]) & (CY < h[3]))
        # 家の真下は描かない
        for i in c.bld:
            if abs(i.z - z) > .5 or i.mesh in ("SM_MarketHall", "SM_House_H", "SM_Warehouse_B", "SM_GateHouse"):
                continue
            ctr = i.body.mean(0)
            q = ctr + (i.body - ctr) * .90
            inside = np.ones(XX.shape, bool)
            for k in range(4):
                e = q[(k + 1) % 4] - q[k]
                inside &= (e[0] * (YY - q[k][1]) - e[1] * (XX - q[k][0])) > 0
            ok &= ~(inside[1:, 1:] & inside[:-1, 1:] & inside[1:, :-1] & inside[:-1, :-1])
        n1, n2 = fbm(XX, YY, .12, 1), fbm(XX, YY, .55, 2)
        rag = np.where(np.isin(np.round(XX, 3), np.round(xc + [X0, X1], 3)) | np.isin(np.round(YY, 3), np.round(yc + [y0, y1], 3)), 0, 1)
        Z = z + rag * ((n1 - .5) * .05 + (n2 - .5) * .025) - .004
        low = np.clip((.47 - n1) * 5, 0, 1)                          # 低い所に水が溜まる
        G = np.clip(.15 + .7 * (n2 - .4), 0, 1)
        B = np.clip(low * 1.1 + .5 * np.clip(n2 - .55, 0, 1), 0, 1)
        A = .78 + .22 * vnoise(XX, YY, .21, 9)
        near = np.exp(-np.maximum(0, np.maximum(-39 - YY, YY + 21)) / 2.2) if z == 0 else 0
        spray = np.clip(1.25 - (X1 - 2 - XX) / 20, 0, 1) * (.4 + n2)
        B = np.clip(B + near * .35 * n2 + (spray if z == 0 else spray * .5), 0, 1)
        for k, nm in enumerate(names):
            C = np.dstack([np.ones_like(G), G, B * (1 if k != 3 else .4) + (.35 if k == 3 else 0), A])
            m.grid(nm, np.dstack([XX, YY, Z]), np.dstack([XX, YY]) / SIZE[nm], C, keep=ok & (mat == k))
        # 広場の縁取り
    for a, b in (((-18.5, 0), (19, 0)), ((-18.5, 30), (-18.5, 0)), ((19, 0), (19, 30)), ((-60, -58.6), (-25, -58.6)), ((-25, -58.6), (-25, -87)), ((-31, 105.5), (-31, 140)), ((55, 140), (55, 105.5))):
        m.coping(a, b, level_at(0, a[1] + .1) + .018, .3, .1, centre=True, lo=.5, hi=1.0)
    # ---- 石垣: 段丘
    m.wall((X0, 45), (X1, 45), 0, 6, "StoneRubble", seed=1)
    m.wall((X0, 75), (X1, 75), 6, 12, "StoneRubble", seed=2)
    m.wall((X0, 105), (X1, 105), 12, 20, "StoneAshlar", seed=3)
    # ---- 運河
    def lowq(a, b, north):
        s = 1 if north else -1
        y, ye = (-21, -23.5) if north else (-39, -36.5)
        rng = lambda p, q: (p, q) if north else (q, p)
        p, q = rng((a, y), (b, y))
        m.wall(p, q, -3.5, -.02, "StoneRubble", seed=7, water=-5, base_z=-3.5)
        p, q = rng((a, ye), (b, ye))
        m.wall(p, q, -7, -3.52, "StoneAshlar", seed=8, water=-5)
        xs = np.linspace(a, b, max(2, round((b - a) / 1.4)) + 1)
        XX, D = np.meshgrid(xs, [0, .7, 1.4, 2.1], indexing="ij")
        YY = y - s * D
        n = fbm(XX, YY, .35, 3)
        C = np.dstack([np.ones_like(n), np.clip(.25 + .5 * n * np.exp(-D / .5), 0, 1), np.clip(.35 + .6 * n, 0, 1), .8 + .2 * vnoise(XX, YY, .3, 4)])
        m.grid("Flagstone", np.dstack([XX, YY, -3.5 + (n - .5) * .03]), np.dstack([XX, YY]) / 3, C, flip=north)
        p, q = rng((a, ye), (b, ye))
        m.coping(p, q, -3.48, .5, .24)
    for a, b in LQN:
        lowq(a, b, True)
    for a, b in LQS:
        lowq(a, b, False)
    W = lambda a, b, z0=-7, z1=-.02, mt="StoneAshlar", **k: m.wall(a, b, z0, z1, mt, water=-5, seed=9, **k)
    W((WPIT[0], -21), (WPIT[1], -21))
    for a, b in ((-104, ABUT[0]), (ABUT[1], 20), (60, 122)):
        m.coping((a, -21), (b, -21), .012, .55, .22)
        m.coping((b, -39), (a, -39), .012, .55, .22)
    # 荷揚げ場の小口と小水門の取付
    for x, f in ((ABUT[0], -1), (ABUT[1], 1), (WPIT[0], 1), (WPIT[1], -1), (20, 1), (60, -1)):
        for y0, y1, z1 in ((-23.5, -21, -3.5), (-39, -36.5, -3.5)):
            if x in ABUT:
                y0, y1, z1 = (y0 - .15, y1, 0) if y0 > -30 else (y0, y1 + .15, 0)
            elif x in WPIT and y0 < -30:
                continue
            W(*(((x, y0), (x, y1)) if f > 0 else ((x, y1), (x, y0))), z1=z1 - .01, amp=0)
    for y, yb, north in ((-23.65, -21, True), (-36.35, -39, False)):
        W(*(((ABUT[0], y), (ABUT[1], y)) if north else ((ABUT[1], y), (ABUT[0], y))))
        XX, YY = np.meshgrid(np.linspace(*ABUT, 6), np.linspace(min(y, yb), max(y, yb), 4), indexing="ij")
        m.grid("Flagstone", np.dstack([XX, YY, np.full_like(XX, -.004)]), np.dstack([XX, YY]) / 3, (1, .3, .4, .9))
    # 閘船溜まり (ボス戦の池)
    W((20, -15), (60, -15), -3.5, mt="StoneRubble")
    W((60, -45), (20, -45), -3.5, mt="StoneRubble")
    for x, f in ((20, 1), (60, -1)):
        for y0, y1 in ((-21, -15), (-45, -39)):
            W(*(((x, y0), (x, y1)) if f > 0 else ((x, y1), (x, y0))))
            m.coping(*(((x, y0), (x, y1)) if f > 0 else ((x, y1), (x, y0))), .012, .55, .22)
    for y, ye, f in ((-15, -16.6, True), (-45, -43.4, False)):
        o = lambda p, q: (p, q) if f else (q, p)
        W(*o((20, ye), (60, ye)), z1=-3.52)
        m.coping(*o((20, ye), (60, ye)), -3.48, .5, .24)
        m.coping(*o((20, y), (60, y)), .012, .55, .22)
        XX, YY = np.meshgrid(np.linspace(20, 60, 30), np.linspace(min(y, ye), max(y, ye), 3), indexing="ij")
        n = fbm(XX, YY, .35, 3)
        m.grid("Flagstone", np.dstack([XX, YY, -3.5 + (n - .5) * .02]), np.dstack([XX, YY]) / 3, np.dstack([np.ones_like(n), .3 + .3 * n, .5 + .5 * n, np.full_like(n, .85)]))
    # 川底と両端
    XX, YY = np.meshgrid(np.linspace(-104, 122, 60), np.linspace(-45, -15, 10), indexing="ij")
    m.grid("GravelWet", np.dstack([XX, YY, np.full_like(XX, -7.0)]), np.dstack([XX, YY]) / 2, (.6, .7, 1, .8))
    W((-104, -39), (-104, -21))
    m.coping((-104, -39), (-104, -21), .012, .6, .25)
    for y in (-34, -26):                                              # 暗渠の口
        m.block((-103.9, y, -4.2), (.12, 4.4, 3.4), 0, "StoneTrim", .03)
        m.block((-103.82, y, -4.6), (.06, 3.4, 3.4), 0, "IronForged", .005, col=(.12, .9, .6, 1))
    m.wall((122, -21), (122, -39), -7, -.13, "StoneAshlar", seed=9, water=-1.2)
    for y0, y1 in ((-39, -34.6), (-25.4, -21)):
        for p, q in (((122, y1), (122, y0)), ((124, y0), (124, y1)), ((122, y0), (124, y0)), ((124, y1), (122, y1))):
            m.wall(p, q, -.2, .8, "StoneAshlar", seed=5, amp=.01, water=-.1)
        m.coping((123, y0), (123, y1), .96, 2.1, .18, centre=True)
    XX, YY = np.meshgrid(np.linspace(121.95, 124, 3), np.linspace(-34.6, -25.4, 8), indexing="ij")
    m.grid("StoneAshlar", np.dstack([XX, YY, np.full_like(XX, -.13)]), np.dstack([XX, YY]) / 4, (1, .6, 1, .8))
    for x0, x1, y0, y1 in PITS:
        XX, YY = np.meshgrid(np.linspace(x0, x1, 8), np.linspace(y0, y1, 10), indexing="ij")
        m.grid("GravelWet", np.dstack([XX, YY, np.full_like(XX, -2.6)]), np.dstack([XX, YY]) / 2, (.6, .7, 1, .8))
        for p, q in (((x0, y1), (x1, y1)), ((x1, y0), (x0, y0)), ((x0, y0), (x0, y1))):
            m.wall(p, q, -2.6, 0, "StoneAshlar", seed=5, water=-.1)
    # 水道橋の脚の土台 (水切り付き)
    for y0, y1 in ((-41.4, -38.3), (-31.7, -28.3), (-21.7, -18.6)):
        nose = 1.5 if y1 - y0 > 3.2 else 0
        ring = [(92.7, y0), (97.3, y0)] + ([(97.3 + nose, (y0 + y1) / 2)] if nose else []) + [(97.3, y1), (92.7, y1)] + ([(92.7 - nose, (y0 + y1) / 2)] if nose else [])
        for a, b in zip(ring, ring[1:] + ring[:1]):
            m.wall(a, b, -7, -.95, "StoneAshlar", seed=10, water=-5)
        k = len(ring)
        P = np.array([(*r, -.88) for r in ring] + [(95, (y0 + y1) / 2, -.84)])
        F = [(i, (i + 1) % k, k, k) for i in range(k)]
        m.add("StoneTrim", P, F, P[np.array(F)][:, :, :2] / 2, (1, .5, .8, .9))


def build_ground(c, tree):
    """区画ごとの FBX (UCX 付き) を書き出す"""
    m, S = ground(c)
    p, col, f = np.concatenate(m.p), np.concatenate(m.c).copy(), np.concatenate(m.f)
    uv, mi, sm = np.concatenate(m.uv), np.concatenate(m.m), np.concatenate(m.sm)
    # 法線と AO: 建物込みの当たりへ光線を飛ばす
    fn = np.cross(p[f[:, 2]] - p[f[:, 0]], p[f[:, 3]] - p[f[:, 1]])
    vn = np.zeros_like(p)
    for k in range(4):
        np.add.at(vn, f[:, k], fn)
    vn /= np.linalg.norm(vn, axis=1, keepdims=True) + 1e-12
    dirs = np.random.default_rng(3).normal(size=(18, 3))
    dirs /= np.linalg.norm(dirs, axis=1, keepdims=True)
    ao = np.ones(len(p))
    D = 5.0
    for i in range(len(p)):
        n = vn[i]
        o = Vector(p[i] + n * .06)
        s = 0.0
        for d in dirs:
            v = d + n * 1.02
            h = tree.ray_cast(o, Vector(v / math.sqrt(v @ v)), D)
            if h[0] is not None:
                s += (1 - h[3] / D) ** .7
        ao[i] = max(.18, 1 - 1.05 * s / len(dirs))
    col[:, 0] *= ao
    cen = p[f].mean(1)
    ix = np.clip(((cen[:, 0] - BOX[0]) // TILE).astype(int), 0, 6)
    iy = np.clip(((cen[:, 1] - BOX[2]) // TILE).astype(int), 0, 6)
    out, slotn = {}, m.mats
    old = {f_.stem for f_ in MESH.rglob("SM_Ground_*.fbx")}
    for tx in range(7):
        for ty in range(7):
            sel = np.nonzero((ix == tx) & (iy == ty))[0]
            if not len(sel):
                continue
            name = f"SM_Ground_{tx}{ty}"
            o = np.array([BOX[0] + (tx + .5) * TILE, BOX[2] + (ty + .5) * TILE, 0.0])
            u, inv = np.unique(f[sel], return_inverse=True)
            inv = inv.reshape(-1, 4)
            me = bpy.data.meshes.new(name)
            faces = [tuple(dict.fromkeys(q)) for q in inv.tolist()]
            me.from_pydata((p[u] - o).tolist(), [], faces)
            used = sorted(set(mi[sel]))
            for k in used:
                me.materials.append(pv_mat("MI_" + slotn[k]))
            me.polygons.foreach_set("material_index", np.array([used.index(k) for k in mi[sel]]))
            me.polygons.foreach_set("use_smooth", sm[sel])
            lay = me.uv_layers.new(name="UVMap")
            luv = np.concatenate([uv[s][:len(q)] for s, q in zip(sel, faces)])
            lay.uv.foreach_set("vector", luv.ravel())
            ca = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
            ca.data.foreach_set("color", np.clip(col[u], 0, 1).ravel())
            me.validate()
            ob = link(bpy.data.objects.new(name, me))
            # 当たり: 直方体は区画で切り、斜めの物は中心の区画へ
            ux = []
            x0, x1, y0, y1 = BOX[0] + tx * TILE, BOX[0] + (tx + 1) * TILE, BOX[2] + ty * TILE, BOX[2] + (ty + 1) * TILE
            for h in S:
                lo, hi = h.min(0), h.max(0)
                if len(h) == 8 and len(np.unique(h[:, 0])) == 2 and len(np.unique(h[:, 1])) == 2 and len(np.unique(h[:, 2])) == 2:
                    a, b = max(lo[0], x0), min(hi[0], x1)
                    e, g = max(lo[1], y0), min(hi[1], y1)
                    if b - a > .02 and g - e > .02:
                        ux.append(ucx_box(name, (b - a, g - e, hi[2] - lo[2]), ((a + b) / 2 - o[0], (e + g) / 2 - o[1], (lo[2] + hi[2]) / 2), idx=len(ux)))
                else:
                    ce = h.mean(0)
                    if x0 <= ce[0] < x1 and y0 <= ce[1] < y1:
                        ux.append(ucx_hull(name, h - o, len(ux)))
            info = export_fbx(ob, name, ux, sub="Env")
            out[name] = {"wall": "Stone", "floor": "Stone", "flags": [], "hooks": [], "perch": [], "tris": info["tris"], "size": info["size_cm"], "ucx": len(ux), "origin": o.tolist()}
            for q in ux:
                bpy.data.objects.remove(q)
            bpy.data.objects.remove(ob)
            old.discard(name)
    FARH[:] = [i for i in c.items if i.tag == "farhouse"]
    out.update(build_far())
    for n in old - set(out):
        print("古い区画が残っている:", n)
    return out


FARH = []


def build_far():
    """箱の外の地面と、大堰の外の海"""
    def lines(a, b, box):
        k = [a]
        while k[-1] < b - 1:
            v = k[-1]
            d = max(0, box[0] - v, v - box[1])
            k.append(min(b, v + max(10, min(90, .1 * d + 11))))
        for e in box:
            i = int(np.argmin(np.abs(np.array(k) - e)))
            k[i] = e
        return np.array(k)
    out = {}
    X, Y = lines(-1960, 142, BOX[:2]), lines(-1050, 1050, BOX[2:])
    from scipy.interpolate import RegularGridInterpolator
    from scipy.spatial import Voronoi, cKDTree
    XX, YY = np.meshgrid(X, Y, indexing="ij")
    Z = np.array([[far_z(x, y) for y in Y] for x in X])
    step = np.array([[level_at(0, min(y, 139)) for y in Y] for x in X])
    f = np.clip((-120 - XX) / 45, 0, 1) if True else 0
    f = np.where((YY < -120) | (YY > 140), 1, f)
    Z = step * (1 - f) + Z * f - .06
    Z += (fbm(XX, YY, .013, 5) - .5) * np.clip(np.hypot(np.maximum(np.abs(XX) - 130, 0), np.maximum(np.abs(YY) - 140, 0)) / 200, 0, 1) * 7
    cx, cy = (XX[1:, 1:] + XX[:-1, :-1]) / 2, (YY[1:, 1:] + YY[:-1, :-1]) / 2
    keep = ~((cx > BOX[0]) & (cx < BOX[1]) & (cy > BOX[2]) & (cy < BOX[3])) & (np.hypot(cx + 900, cy) < 1085) & ((np.abs(cy) > 140) | (cx < 140))
    m = MB()
    n = fbm(XX, YY, .03, 2)
    # 畑の区画。土・草・刈り跡を色で分け、境に生け垣と木立を置く (遠景専用の粗い形)
    rf = random.Random(77)
    seed = np.array([(rf.uniform(-760, 150), rf.uniform(-560, 560)) for _ in range(150)])
    seed = seed[~((np.abs(seed[:, 1]) < 105) & (seed[:, 0] > -95))]
    kind = np.array([rf.choice(((.95, .05, .8), (.15, 1.0, .82), (.45, .35, 1), (.1, .7, 1), (.7, .15, 1))) for _ in seed])
    k = cKDTree(seed).query(np.dstack([XX, YY]).reshape(-1, 2))[1].reshape(XX.shape)
    fade = np.clip((np.hypot(XX + 20, YY) - 150) / 60, 0, 1)
    m.grid("MossGround", np.dstack([XX, YY, Z]), np.dstack([XX, YY]) / 2, np.dstack([1 - (1 - kind[k, 2]) * fade, np.clip(.2 + n * .6, 0, 1) * (1 - fade) + kind[k, 0] * (.7 + .3 * n) * fade, (.3 + .4 * n) * (1 - fade) + kind[k, 1] * fade, .7 + .3 * n]), keep=keep)
    zi = RegularGridInterpolator((X, Y), Z)
    zf = lambda p: zi(p)[0]
    hs = np.array([(i.x, i.y) for i in FARH]) if FARH else np.zeros((1, 2)) + 1e6
    okp = lambda p, r=17: not (BOX[0] - 8 < p[0] < BOX[1] + 30 and BOX[2] - 8 < p[1] < BOX[3] + 25) and p[0] < 122 and math.hypot(p[0] + 900, p[1]) < 1000 and np.hypot(*(hs - p).T).min() > r
    vo = Voronoi(seed)
    for a, b in vo.ridge_vertices:
        if a < 0 or b < 0:
            continue
        A, B = vo.vertices[a], vo.vertices[b]
        l = np.hypot(*(B - A))
        if l < 14 or l > 260 or max(np.hypot(*(A + (60, 0))), np.hypot(*(B + (60, 0)))) > 720:
            continue
        k = max(2, int(l / 24) + 1)
        T = [A + (B - A) * (.02 + .96 * j / k) for j in range(k + 1)]
        nn = np.array([-(B - A)[1], (B - A)[0]]) / l
        for u, v in zip(T[:-1], T[1:]):
            if rf.random() < .14 or not okp(u) or not okp(v) or not okp((u + v) / 2):
                continue
            w, h = rf.uniform(1.0, 1.9), rf.uniform(1.5, 2.7)
            pr = np.array([[(*(e_ + nn * o), float(zf(e_)) + z) for o, z in ((-w, -.3), (-w * .7, h), (w * .7, h * .93), (w, -.3))] for e_ in (u, v)])
            m.grid("MossGround", pr, np.dstack([pr[..., 0] + pr[..., 2], pr[..., 1] + pr[..., 2]]) / 2, np.array([[(.3, .2, 1, 1), (.62, .1, 1, 1), (.62, .1, 1, 1), (.3, .2, 1, 1)]] * 2), flip=True)
            if rf.random() < .5:
                c_ = u + (v - u) * rf.random()
                for _ in range(rf.choice((1, 1, 2))):
                    r, h = rf.uniform(2.2, 4.2), rf.uniform(5, 10)
                    o = np.array((*c_, float(zf(c_))))
                    an = np.linspace(0, 2 * math.pi, 7) + rf.random()
                    pr = np.array([[o + (math.cos(t) * r * f, math.sin(t) * r * f, h * z) for t in an] for f, z in ((.45, .1), (1.0, .42), (.72, .82), (.0, 1.0))])
                    m.grid("MossGround", pr, np.dstack([pr[..., 0] + pr[..., 2], pr[..., 1] + pr[..., 2]]) / 2, np.array([[(.25 + .16 * j, .15, 1, 1)] * 7 for j in range(4)]))
                    c_ = c_ + (rf.uniform(-6, 6), rf.uniform(-6, 6))
    a = np.linspace(-math.pi, math.pi, 121)
    rr = np.array([1041, 1120, 1400, 2200, 4200.0])
    A, Q = np.meshgrid(a, rr, indexing="ij")
    P = np.dstack([-900 + Q * np.cos(A), Q * np.sin(A), np.full_like(A, 86.0)])
    w = MB()
    w.grid("Water", P, P[..., :2] / 4, (1, 0, 0, 1), flip=True)
    for name, b, kind in (("SM_Ground_Far", m, "Stone"), ("SM_Water_Sea", w, "Water")):
        me = bpy.data.meshes.new(name)
        q = np.concatenate(b.f)
        me.from_pydata(np.concatenate(b.p).tolist(), [], q.tolist())
        me.materials.append(pv_mat("MI_" + b.mats[0]))
        me.uv_layers.new(name="UVMap").uv.foreach_set("vector", np.concatenate(b.uv).ravel())
        me.color_attributes.new("Col", "BYTE_COLOR", "POINT").data.foreach_set("color", np.concatenate(b.c).ravel())
        me.polygons.foreach_set("use_smooth", np.ones(len(q), bool))
        if me.polygons[0].normal.z < 0:
            me.flip_normals()
        ob = link(bpy.data.objects.new(name, me))
        i = export_fbx(ob, name, (), sub="Env")
        out[name] = {"wall": kind if kind != "Water" else "Metal", "floor": kind if kind != "Water" else "Metal", "flags": ["NoHook", "NoWallRun"], "hooks": [], "perch": [], "tris": i["tris"],
                     "size": i["size_cm"], "collision": False, "origin": [0, 0, 0]}
        bpy.data.objects.remove(ob)
    return out


FALLC = {"IronForged": (.06, .06, .065), "Water": (.02, .05, .045)}


def pv_mat(slot):
    """プレビュー材質: エンジンの M_Surface と同じく G=汚れ, B=苔・濡れ を足す"""
    m = bpy.data.materials.get(slot)
    if m and m.get("tw"):
        return m
    if m:
        m.name = slot + "_src"
    s = slot[3:]
    t = s.split("_")[0]
    tints = json.loads((DATA / "tints.json").read_text(encoding="utf-8"))
    special = {"GlassLit": ((1.0, .52, .18), .4, 2.5), "Lantern": ((1.0, .60, .25), .4, 9.0), "GlassWindow": ((.02, .025, .03), .12, 0), "Water": ((.018, .04, .036), .06, 0),
               "WaterFall": ((.55, .62, .62), .35, 0), "Lamp": ((1, .3, .1), .4, 3.0)}
    if t == "Ivy" and find_tex("T_Ivy_BC"):
        m = tex_mat(slot, "Ivy", (1, 1, 1), alpha=True)
    elif t in special:
        q = special[t]
        m = flat_mat(slot, q[0], q[1], emit=q[2])
    elif find_tex(f"T_{s}_BC") or find_tex(f"T_{t}_BC"):
        tx = s if find_tex(f"T_{s}_BC") else t
        m = tex_mat(slot, tx, tints.get(slot, (1, 1, 1)))
        nt = m.node_tree
        p = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
        from twlib import mats as _m
        g = _m.G.__new__(_m.G)
        g.mat, g.t = m, nt
        a = g.node("ShaderNodeVertexColor", layer_name="Col")
        sp = g.node("ShaderNodeSeparateColor")
        g.put(sp.inputs[0], a.outputs[0])
        src = p.inputs["Base Color"].links[0].from_socket if p.inputs["Base Color"].links else tints.get(slot, (1, 1, 1))
        lum = g.node("ShaderNodeRGBToBW")
        g.put(lum.inputs[0], src)
        ck = g.mix(src, g.mix((0, 0, 0, 1), (1, 1, 1, 1), g.add(.52, g.mul(a.outputs[1], .56))), 1.0, "MULTIPLY")
        ck = g.mix(ck, g.mix(ck, (.34, .30, .25, 1), 1.0, "MULTIPLY"), g.math("MULTIPLY", sp.outputs[1], .85, clamp=True))
        wet = t in ("Cobble", "Flagstone", "GravelWet")
        bb = g.ramp(g.sub(sp.outputs[2], g.mul(lum.outputs[0], .45)), .06, .62)
        ck = g.mix(ck, g.mix(ck, (.42, .42, .40, 1), 1.0, "MULTIPLY") if wet else g.mix((.034, .052, .016, 1), ck, .30), g.mul(bb, .85))
        g.put(p.inputs["Base Color"], ck)
        if p.inputs["Roughness"].links:
            g.put(p.inputs["Roughness"], g.lerp(p.inputs["Roughness"].links[0].from_socket, .08 if wet else .34, g.mul(bb, .8 if wet else .55)))
    else:
        m = flat_mat(slot, FALLC.get(t, (.4, .4, .4)), .6)
    m["tw"] = 1
    return m


# ---------------------------------------------------------------- 当たりの木
def world_ucx(geo, items):
    vs, ts, n = [], [], 0
    for i in items:
        if i.mesh not in geo:                    # 自分で作る地面は S 側で足す
            continue
        M = i.mat()
        for v, t in geo[i.mesh]["ucx"]:
            vs.append(v @ M[:3, :3].T + M[:3, 3])
            ts.append(t + n)
            n += len(v)
    return vs, ts, n


def hull_tris(h):
    from scipy.spatial import ConvexHull
    q = ConvexHull(h)
    t = q.simplices.copy()
    c = h.mean(0)
    for k, s in enumerate(t):
        nn = np.cross(h[s[1]] - h[s[0]], h[s[2]] - h[s[0]])
        if nn @ (h[s[0]] - c) < 0:
            t[k] = s[::-1]
    return t


def make_tree(c, S, items=None):
    vs, ts, n = world_ucx(c.geo, items if items is not None else [i for i in c.items + c.dyn if i.tag not in ("far",)])
    for h in S:
        vs.append(h)
        ts.append(hull_tris(h) + n)
        n += len(h)
    return BVHTree.FromPolygons(np.concatenate(vs).tolist(), np.concatenate(ts).tolist())


class Query:
    def __init__(self, tree):
        self.t = tree

    def floor(self, x, y, z, down=6.0):
        h = self.t.ray_cast(Vector((x, y, z)), Vector((0, 0, -1)), down)
        return None if h[0] is None or h[1].z < .3 else h[0].z

    def clear(self, a, b, pad=0.0):
        a, b = Vector(a), Vector(b)
        d = b - a
        L = d.length
        if L < 1e-3:
            return True
        return self.t.ray_cast(a, d / L, L - pad)[0] is None

    def fat(self, x, y, f, r=.6):
        """床 f の上に、敵 (太さ 60 cm, 高さ 2.5 m, 段差 45 cm まで跨ぐ) の体が収まるか"""
        return all(self.t.find_nearest(Vector((x, y, f + .47 + r + k)), r)[0] is None for k in (0, .43, .86))

    def hall(self, x, y):
        """建物の壁の内側 (中は空洞で、閉じている)"""
        return any(abs(b.x - x) < 32 and abs(b.y - y) < 32 and b.mesh != "SM_GateHouse" and overlap(obb(x, y, 0, (-.1, .1, -.1, .1)), b.body) > 0 for b in self.bld)

    def inside(self, p):
        """閉じた当たりの中か。どの向きでも裏面に当たる"""
        k = 0
        for d in ((1, 0, .02), (-.3, .9, .1), (.1, -.2, 1)):
            h = self.t.ray_cast(Vector(p), Vector(d).normalized(), 60)
            if h[0] is not None and h[1].dot(Vector(d)) > 0:
                k += 1
        return k >= 2


# ---------------------------------------------------------------- 小物
class Props:
    def __init__(self, c, S):
        self.c, self.q = c, Query(make_tree(c, S))
        self.box, self.drop, self.bv = [], {}, {}
        for i in c.dyn:
            self.box.append(self.rect(i))
        b = {m: (g["v"].min(0), g["v"].max(0)) for m, g in c.geo.items()}
        self.b = b

    def rect(self, i, grow=0.0):
        v = self.c.geo[i.mesh]["v"]
        lo, hi = v.min(0) * i.s, v.max(0) * i.s
        return obb(i.x, i.y, i.yaw, (lo[0] - grow, hi[0] + grow, lo[1] - grow, hi[1] + grow)), i.z + lo[2], i.z + hi[2]

    def put(self, mesh, x, y, yaw=0.0, z=None, s=1.0, tag="prop", snap=True, loose=0.04, wall=False, force=False, **k):
        g = self.c.geo.get(mesh)
        if g is None:
            self.drop[mesh + "?"] = self.drop.get(mesh + "?", 0) + 1
            return None
        if snap:
            zz = level_at(x, y) if z is None else z
            f = self.q.floor(x, y, zz + 1.6, 3.4)
            if f is None:
                self.drop[mesh] = self.drop.get(mesh, 0) + 1
                return None
            z = f
        i = Inst(mesh, x, y, z, yaw, s, tag, **k)
        r = self.rect(i)
        if not force:
            bad = any(z < b.z + 9 and overlap(r[0], b.body) > .03 for b in self.c.bld if abs(b.x - x) < 32 and abs(b.y - y) < 32) if z < level_at(x, y) + 2.5 and not wall else False
            bad = bad or any(overlap(r[0], o[0]) > loose and min(r[2], o[2]) - max(r[1], o[1]) > .05 for o in self.box if abs(o[0][0][0] - x) < 9 and abs(o[0][0][1] - y) < 9)
            if bad:
                self.drop[mesh] = self.drop.get(mesh, 0) + 1
                return None
        self.box.append(r)
        self.c.items.append(i)
        return i

    def grp(self, ox, oy, yaw, rows, z=None, jit=5):
        r = rot2(math.radians(yaw))
        for q in rows:
            d = r @ np.array(q[1:3], float)
            self.put(q[0], ox + d[0], oy + d[1], yaw + (q[3] if len(q) > 3 else 0) + R.uniform(-jit, jit), z)

    def vis(self, b):
        if b.mesh not in self.bv:
            g = self.c.geo[b.mesh]
            self.bv[b.mesh] = BVHTree.FromPolygons(g["v"].tolist(), g["t"].tolist())
        return self.bv[b.mesh]

    def on_wall(self, mesh, b, side, u, z, w=.4, h=.4, s=1.0, tol=.07, tag="wall", probe=True):
        """建物 b の壁面へ。side: F/B/L/R (部品空間)。平らな所だけに付ける"""
        d = {"F": (1, 0), "B": (-1, 0), "L": (0, 1), "R": (0, -1)}[side]
        t = (-d[1], d[0])
        T = self.vis(b)
        o0 = np.array([d[0] * 12 + t[0] * u, d[1] * 12 + t[1] * u, z / b.s[2]])
        dep = []
        for du, dz in ((0, 0), (w / 2, 0), (-w / 2, 0), (0, h / 2), (0, -h / 2)) if probe else ((0, 0),):
            k = T.ray_cast(Vector((o0[0] + t[0] * du, o0[1] + t[1] * du, o0[2] + dz)), Vector((-d[0], -d[1], 0)), 11)
            if k[0] is None or k[1].dot(Vector((*d, 0))) < .85:
                return None
            dep.append(k[3])
        if max(dep) - min(dep) > tol:
            return None
        n = min(dep)
        p = b.mat() @ np.array([o0[0] - d[0] * n, o0[1] - d[1] * n, o0[2], 1])
        yaw = b.yaw + math.degrees(math.atan2(d[1], d[0]))
        f = rot2(math.radians(yaw)) @ np.array([1, 0])
        g = self.c.geo[mesh]["v"][:, 0].max()                     # 道の向こうの壁に刺さらないか
        a = (p[0] + f[0] * .25, p[1] + f[1] * .25, p[2])
        if not self.q.clear(a, (p[0] + f[0] * (g + .5), p[1] + f[1] * (g + .5), p[2])):
            return None
        return self.put(mesh, p[0], p[1], yaw, p[2], s, tag, snap=False, wall=True)

    def tries(self, mesh, b, sides, us, zs, n=10, **k):
        for _ in range(n):
            r = self.on_wall(mesh, b, R.choice(sides), R.uniform(*us), R.uniform(*zs), **k)
            if r:
                return r
        return None

    def ladder(self, x, y, z0, z1, yaw, top=0.0):
        """壁から離れる向き yaw。z0→z1 をはしごでつなぐ"""
        n = max(1, math.ceil((z1 - z0) / 3.0 - .08))
        s = (z1 - z0) / (3.0 * n)
        for k in range(n):
            self.put("SM_Ladder_3m", x, y, yaw, z0 + 3.0 * s * k, (1, 1, s), "ladder", snap=False, wall=True, loose=.5)

    def span(self, mesh, x, y, z, yaw, lo, hi, base):
        """向かい合う壁の間に渡す。yaw は部品の Y 軸の向き"""
        d = rot2(math.radians(yaw)) @ np.array([0, 1])
        a = self.q.t.ray_cast(Vector((x, y, z)), Vector((d[0], d[1], 0)), 20)
        b = self.q.t.ray_cast(Vector((x, y, z)), Vector((-d[0], -d[1], 0)), 20)
        if a[0] is None or b[0] is None or not lo < a[3] + b[3] < hi:
            return None
        m = (a[0] + b[0]) / 2
        return self.put(mesh, m.x, m.y, yaw, z, (1, (a[3] + b[3]) / base, 1), "span", snap=False, wall=True)


def props(c, S):
    q = Props(c, S)
    put, grp = q.put, q.grp
    guild = c.lm["guild"]
    # ---- 工房の屋上
    for px, a in ((-3.0, -90), (.4, -90)):
        x, y, z = guild.pt((px * 100, -745, 1400))
        put("SM_ArmouryRack", x, y, a, z, tag="armoury")
    x, y, z = guild.pt((-420, -430, 1400))
    put("SM_ArmouryTable", x, y, -35, z)
    for ux, uy, m, a in ((-520, 300, "SM_CrateStack", 0), (-540, 470, "SM_Barrel", 0), (-470, 480, "SM_Barrel", 0), (250, -745, "SM_Bench", -90), (-540, 620, "SM_Crate_A", 90)):
        x, y, z = guild.pt((ux, uy, 1400))
        put(m, x, y, a, z)
    # 索道の台。胸壁を越える高さから出る
    r = rot2(math.radians(-75.5))
    for u in (-1.12, .15):
        for v in (-.33, .56):
            x, y, z = guild.pt((330, 640, 1400))
            x, y = np.array((x, y)) + r @ np.array((u, v))
            put("SM_Crate_B", x, y, -75.5, z, (1, 1, .78), tag="armoury", snap=False, wall=True)
    # 修理の足場: 発進台から軒、足場、地面へと 4 m ずつ降りられる
    c.decks, c.ladders = [], []
    for x, y, z, a, deck in ((-45.0, 32.5, 0, 90, 0), (-45.0, 32.5, 4, 90, 1), (-41.7, 32.5, 0, 90, 1), (-34.5, 16.0, 0, 0, 0), (-34.5, 16.0, 4, 0, 1), (-34.5, 12.65, 0, 0, 1)):
        i = put("SM_Scaffold", x, y, a, z, tag="wall", snap=False, wall=True)
        if deck:
            c.decks.append((x, y, z + 4.0, i))
    # 東の足場は、はしご 3 本で通りから発進台まで登り返せる
    for x, y, z0, z1, a, own in ((-33.37, 12.4, 0, 4.0, 0, c.decks[3][3]), (-34.0, 14.33, 4, 8.0, -90, c.decks[2][3]), (-34.83, 16.0, 8, 14.0, 0, guild)):
        q.ladder(x, y, z0, z1, a)
        c.ladders.append((x + math.cos(math.radians(a)), y + math.sin(math.radians(a)), z0, z1, a, own))
    # 屋根の道: 東の台から向かいの家の棟へ跳び、長い渡り板で市場の屋根へ
    top = lambda x, y: np.array((x, y, q.q.floor(x, y, 12.5, 5)))
    e0, e1 = top(-20.8, 12.3), top(-11.85, 13.2)
    l = math.hypot(*(e1 - e0)[:2])
    m = (e0 + e1) / 2
    put("SM_Plank_7m", m[0], m[1], math.degrees(math.atan2(e1[1] - e0[1], e1[0] - e0[0])), m[2] + .05, ((l + .7) / 7.0, 1, 1), "plank", snap=False, wall=True, pitch=math.degrees(math.atan2(e1[2] - e0[2], l)))
    c.paths = [[top(-27.8, 12.3), top(-21.6, 12.3), e0, e1, top(-10.6, 14.2)]]
    # 大堰のはしご: 壁の傾きに沿わせ、上の回廊の抜け穴の奥の辺を通す
    c.rungs = []
    for i in [i for i in c.items if i.mesh in ("SM_Weir_Seg", "SM_Weir_Seg_B") and abs(i.y) < 100]:
        for lo_, hi_ in c.kit[i.mesh].get("climb", []):
            (x0, y0, z0), (x1, y1, z1) = i.pt(lo_), i.pt(hi_)
            m, y, zs = min(x0, x1), (y0 + y1) / 2, np.arange(z0 + .6, z1 - .8, .5)
            hit = [q.q.t.ray_cast(Vector((m - .6, y, z)), Vector((1, 0, 0)), 4) for z in zs]
            pts = [(z, h[0].x) for z, h in zip(zs, hit) if h[0] is not None]
            k = np.polyfit(*np.array([p for p in pts if p[1] < m + .9]).T, 1)      # 窪みを除いた壁の傾き
            n = round((z1 - z0) / 3.0)
            for j in range(n):
                z = z0 + (z1 - z0) * j / n
                put("SM_Ladder_3m", min(np.polyval(k, z), np.polyval(k, z + 3)) - .02, y, 180, z, (1, 1, (z1 - z0) / (3.0 * n)), "ladder", snap=False, wall=True, loose=.5)
            c.rungs.append((z0, z1 - 1, np.polyval(k, z0) - .2, y))
    # ---- 市場: 店は広場の縁に沿って列を作り、荷はその裏に溜まる
    for k, (x, y, a, m) in enumerate(((-9.5, 3.8, 88, "SM_Stall_A"), (-4.6, 3.4, 92, "SM_Stall_B"), (.6, 3.9, 86, "SM_Stall_A"), (5.6, 3.5, 95, "SM_Stall_B"), (10.8, 4.0, 90, "SM_Stall_A"),
                                      (-10.2, 26.3, -88, "SM_Stall_B"), (-4.8, 26.8, -93, "SM_Stall_A"), (1.4, 26.4, -90, "SM_Stall_A"), (7.6, 26.6, -85, "SM_Stall_B"),
                                      (-16.0, 9.0, 0, "SM_Stall_A"), (-15.8, 25.6, 4, "SM_Stall_B"))):
        if put(m, x + R.uniform(-.3, .3), y + R.uniform(-.3, .3), a + R.uniform(-4, 4)):
            back = 1 if a > 0 else -1
            r = math.radians(a)
            bx, by = x - math.cos(r) * 2.1, y - math.sin(r) * 2.1
            for m2, dx in R.sample([("SM_Crate_A", -1.2), ("SM_Sack", 0), ("SM_Barrel", 1.1), ("SM_Crate_B", .3), ("SM_Sack", -.6), ("SM_Barrel", -1.7), ("SM_CrateStack", 1.0)], 3):
                put(m2, bx + dx * math.sin(r), by - dx * math.cos(r), R.uniform(0, 360))
    for x, y, a in ((-8, 12, 20), (3.5, 17.6, 175), (9.5, 11.5, 80)):
        grp(x, y, a, [("SM_Crate_B", 0, 0), ("SM_Sack", 1.0, .3, 40), ("SM_Sack", .9, -.7, 110), ("SM_Barrel", -1.1, .3)])
    put("SM_Cart", -2.5, 8.6, 8)
    put("SM_Cart", 14.8, 20.5, 100)
    put("SM_Statue", -24.6, 19.8, 180, tag="hero")
    for x, y, a in ((-24.6, 23.0, -90), (-27.8, 19.8, 180), (15.9, 7.0, 180), (15.6, 26.5, 200), (22.3, 32.3, -90), (28.6, 32.2, -90)):
        put("SM_Bench", x, y, a)
    # ---- 樹
    for x, y in ((-32.2, 35.8), (-52.5, 37.5), (-38.0, 37.8), (46.5, 23.0), (56.0, 26.2), (36.5, 26.0), (-50.5, -.6), (-36, -.3), (-70.8, 45 - 6), (112.0, -.6), (27.5, 71.0), (33.5, 72.0), (52.5, 70.2), (-60.0, 70.5),
                 (-50.5, 69.0), (107, 70), (116, 67.5), (-55, 100), (-46, 98.5), (-22.0, 99.5), (-12, 98), (46, 99.0), (57, 100.5), (107, 97), (117, 100), (36.5, 128.5), (45.0, 122.0), (48.0, 133.5), (-35.5, 122), (-50, 128),
                 (-58, 122), (70, 131), (84, 129), (-15, -93.5), (4, -95), (24, -93), (43, -95), (59, -92), (80, -95), (112, -92), (-34, -99), (-55, -98), (-87, 21), (-87.5, 37), (-88, -30 - 32), (-96, 55), (-81, 68),
                 (-100, 88), (-78, 98), (-32, 71), (45.5, 109.5), (31, 109.6), (-68, -66), (-75, -80), (132, 55), (128, 66), (130, 88), (126, 97), (120, 118), (131, 128)):
        put("SM_Tree_A", x + R.uniform(-.6, .6), y + R.uniform(-.6, .6), R.uniform(0, 360), s=R.uniform(.78, 1.18), tag="tree")
    for i in [i for i in c.items if i.tag == "tree"]:
        for _ in range(R.choice((0, 1, 2, 2))):
            put("SM_Bush", i.x + R.uniform(-2.6, 2.6), i.y + R.uniform(-2.6, 2.6), R.uniform(0, 360), s=R.uniform(.7, 1.2))
    # ---- 岸壁: 係留柱・綱・輪・はしご・舟
    x = -100.0
    while x < 121:
        for y, a in ((-21.75, -90), (-38.25, 90)):
            if not (19 < x < 61.5) and abs(x + 20) > 6 and abs(x + 78) > 4 and abs(x - 63.6) > 2.6 and abs(x - 95) > 3.5:
                if R.random() < .85 and put("SM_Bollard", x + R.uniform(-1, 1), y, a) and R.random() < .4:
                    put("SM_RopeCoil", x + R.uniform(1.0, 1.6), y + (.7 if a < 0 else -.7), R.uniform(0, 360))
        x += R.uniform(7, 10)
    for x in (24, 33, 42, 51, 57):
        put("SM_Bollard", x, -14.3, -90)
        put("SM_Bollard", x + 1.5, -45.7, 90)
    for x, y, a, z in ((-90, -21, -90, -1), (-66, -21, -90, -1.1), (-40, -21, -90, -1), (-28, -39, 90, -1), (2.5, -21, -90, -1), (13, -39, 90, -1.1), (-9, -39, 90, -1), (28, -15, -90, -1), (44, -15, -90, -1),
                       (52, -45, 90, -1), (30, -45, 90, -1), (72, -21, -90, -1), (84, -39, 90, -1), (88, -21, -90, -1), (110, -21, -90, -1), (116, -39, 90, -1), (-60, -39, 90, -1), (122, -36.8, 180, -1.5), (122, -23, 180, -1.5)):
        put("SM_Ring_Wall", x, y, a, z, tag="ring", snap=False, wall=True)
    for x, y, a in ((-70, -21, -90), (-32, -21, -90), (10, -21, -90), (65.2 + 1, -21, -90), (90.5, -21, -90), (116.5, -21, -90), (-66, -39, 90), (-14.0, -39, 90), (13.5, -39, 90), (66.5, -39, 90), (92, -39, 90), (113, -39, 90),
                    (22.5, -15, -90), (40, -15, -90), (58, -15, -90), (22.2, -45, 90), (40.5, -45, 90), (57.8, -45, 90)):
        q.ladder(x, y, -3.5, .05, a)
    for x, y, a in ((20.0, -18, 0), (60, -18, 180), (20, -42, 0), (60, -42, 180), (83, -23.5, -90), (-24, -36.5, 90), (100, -36.5, 90), (-55, -23.5, -90), (5, -23.5, -90)):
        q.ladder(x, y, -6.9, -3.42 if y in (-23.5, -36.5) else .05, a)
    for x, y, a in ((-93, -25.0, 4), (-60.5, -35.2, 176), (-45.0, -24.9, 3), (-33, -35.0, 8), (-6.5, -35.1, 183), (7.0, -25.0, -5), (87.5, -35.0, 2), (105, -25.1, 176), (112.5, -34.8, 12), (24, -40, 78), (56.5, -21, 100)):
        put("SM_Boat", x, y, a, -5.24, tag="boat", snap=False, wall=True)
    for x, z0, a, n in ((-86, -3.5, 0, 2), (-35, -3.5, 90, 3), (12.5, -3.5, 0, 3), (70 + 14, -3.5, 0, 2), (108, -3.5, 90, 3)):
        for k in range(n):
            put(R.choice(("SM_Crate_A", "SM_Crate_B", "SM_Barrel", "SM_Sack")), x + k * 1.35, -21.8, a + R.uniform(-8, 8), z0)
            put(R.choice(("SM_Crate_A", "SM_Barrel", "SM_RopeCoil")), x + k * 1.3 + 3, -38.2, a + R.uniform(-8, 8), z0)
    # 荷揚げ場: 起重機のまわりに山積み
    grp(9.6, -17.6, 5, [("SM_CrateStack", 0, 0), ("SM_Crate_B", 1.9, .5), ("SM_Crate_A", 1.7, -1.0, 90), ("SM_Barrel", -1.5, -.9), ("SM_Barrel", -1.6, .1), ("SM_Sack", -1.4, 1.1), ("SM_RopeCoil", .4, 1.9)])
    grp(4.0, -15.6, -8, [("SM_Cart", 0, 0), ("SM_Crate_B", -2.9, .3), ("SM_Sack", -2.9, -1.0)])
    grp(-48, -17.0, 4, [("SM_CrateStack", 0, 0), ("SM_CrateStack", 2.0, .2, 180), ("SM_Barrel", 3.6, -.4), ("SM_Barrel", 3.8, .5), ("SM_Crate_A", -1.8, 0, 90)])
    grp(-66, -17.2, 0, [("SM_Boat", 0, 0), ("SM_Barrel", 0, 1.9), ("SM_RopeCoil", 1.6, 1.9), ("SM_Crate_A", -1.9, 2.0)])
    grp(78, -16.6, 0, [("SM_Cart", 0, 0, 180), ("SM_Sack", 2.4, .4), ("SM_Sack", 2.6, -.5, 70), ("SM_Sack", 3.4, 0, 20), ("SM_Barrel", -2.4, .8)])
    grp(108, -16.8, 0, [("SM_CrateStack", 0, 0), ("SM_Crate_B", 2, 0), ("SM_Barrel", -1.7, .2), ("SM_Barrel", -1.7, -.8)])
    for x, y, a in ((-84, -43.6, 90), (-70, -43.2, 88), (-8, -43.4, 90), (10.5, -43.4, 92), (76, -43.6, 85), (109, -43.2, 90)):
        grp(x, y, a, [("SM_CrateStack", 0, 0), ("SM_Crate_A", .2, 1.9, 90), ("SM_Barrel", -.8, -1.6), ("SM_Barrel", .3, -1.7), ("SM_Sack", 1.6, -.6)][:R.randint(3, 5)])
    # ---- 塔 A の構内: 遮蔽物を交互に置き、どの向きからも寄れるようにする
    for x, y, a in ((-52.5, -67.5, 0), (-33.0, -76.2, 90), (-46.0, -60.8, 95), (-27.5, -74.5, 0), (-50.0, -84.0, 90), (-37.0, -84.6, 80), (-20.5, -70.0, 5), (-20.0, -56.5, 90)):
        grp(x, y, a, [("SM_Sandbags", 0, 0), ("SM_Sandbags", .25, 2.1, 14)] if R.random() < .6 else [("SM_Sandbags", 0, 0)])
    grp(-55.5, -72.5, 90, [("SM_CrateStack", 0, 0), ("SM_CrateStack", 1.9, .1, 180), ("SM_Crate_B", 3.4, 0), ("SM_Crate_A", 0, 1.6)])
    grp(-31.5, -63.0, 10, [("SM_Cart", 0, 0), ("SM_Barrel", 2.7, .3), ("SM_Barrel", 2.6, -.6)])
    grp(-28.0, -81.5, -10, [("SM_CrateStack", 0, 0), ("SM_Barrel", 1.6, .2), ("SM_Crate_A", -1.7, .1)])
    grp(-42.5, -80.0, 0, [("SM_Crate_B", 0, 0), ("SM_Crate_A", 0, 1.1, 90), ("SM_Valve", 9, 9)][:2])
    put("SM_Well", -21.0, -63.2, 30)
    # ---- 大堰前の広場
    for x, y, a in ((126.6, -8.2, 80), (129.0, 7.0, 95), (126.0, 14.2, 100), (131.5, -14.6, 85), (118.6, 3.0, 5), (119.6, 16.0, 0)):
        grp(x, y, a, [("SM_Sandbags", 0, 0), ("SM_Sandbags", -.2, 2.15, -10)])
    grp(128.2, 1.2, 25, [("SM_CrateStack", 0, 0), ("SM_Crate_B", 1.9, .3), ("SM_Barrel", -1.6, .4)])
    grp(120.0, -7.0, 90, [("SM_Cart", 0, 0), ("SM_Crate_A", 2.6, .4), ("SM_Sack", 2.5, -.7)])
    grp(134.0, 12.6 + 2.2, 0, [("SM_Barrel", 0, 0), ("SM_Barrel", .9, .2), ("SM_Crate_A", 0, 1.1)])
    for y0, y1 in ((-42, -18), (18, 42), (-102, -78)):
        for y in np.arange(y0 + 2, y1, 4.4):
            if y0 == -42 and (y < -39 or -36 < y < -24):
                continue
            put("SM_Railing_2m", 124.2 if y0 != -42 else 123.1, y, 0, .95, snap=False, wall=True)
    # ---- 工作場 (N3/N4 の裏庭)
    grp(74.5, 23.9, 3, [("SM_Scaffold", 0, 0, 90), ("SM_Plank_4m", -4.4, -.8, 2), ("SM_Plank_4m", -4.3, 0, -3), ("SM_Barrel", 2.8, 1.0), ("SM_Crate_B", 3.0, -.6)])
    grp(83.0, 24.5, 176, [("SM_Boat", 0, 0), ("SM_Barrel", -3.6, .6), ("SM_Crate_A", 3.7, -.6), ("SM_RopeCoil", 3.6, .8)])
    grp(40.5, 22.8, 0, [("SM_Bench", 0, 0, 90), ("SM_Barrel", 2.0, -.6), ("SM_Crate_A", 3.2, -.5)])
    grp(-9.5, 78.0, 0, [("SM_Cart", 0, 0, 12), ("SM_Sack", 2.6, .4), ("SM_Barrel", -2.2, .5)])
    grp(38.5, 78.4, 0, [("SM_CrateStack", 0, 0), ("SM_Barrel", 1.7, .4), ("SM_Sandbags", -2.8, -.2)])
    grp(-52, 78.4, 0, [("SM_Bench", 0, 1.6, 90), ("SM_Barrel", 2.0, 1.5)])
    grp(4, 48.4, 0, [("SM_Cart", 0, 0, 185), ("SM_Barrel", 2.8, .6), ("SM_Crate_B", -2.6, .4)])
    grp(-40, 48.2, 0, [("SM_CrateStack", 0, 0), ("SM_Sack", 1.8, 0), ("SM_Crate_A", -1.8, .2)])
    grp(76, 48.2, 0, [("SM_Sandbags", 0, 0, 90), ("SM_Barrel", 2.2, .3), ("SM_Crate_A", -2.0, 0)])
    grp(20, 92.8 + 5, 20, [("SM_Cart", 0, 0), ("SM_CrateStack", 4, 1), ("SM_Barrel", -3, 0), ("SM_Barrel", -3.1, 1)])
    # 聖堂前
    put("SM_Well", 41.0, 116.5, 15)
    for x, y, a in ((33.5, 107.2, 90), (43.5, 107.0, 90), (30.5, 131.5, 0), (52.0, 121.5, 180), (36.5, 124.6, -90)):
        put("SM_Bench", x, y, a)
    grp(-33.5, 116.5, 0, [("SM_Crate_A", 0, 0), ("SM_Barrel", 0, 1.2)])
    # ---- 街灯
    for x, y, a in ((-14.3, 1.0, 0), (-3, .6, 90), (8.5, .7, 90), (17.6, 2.4, 180), (-17.2, 14.6, 0), (17.7, 14.0, 180), (-13.5, 29.4, -90), (3.6, 29.6, -90), (17.4, 29.2, 200), (-31.8, 13.0, 0), (-32, 28.6, 0), (-57.0, 5.4, 0),
                    (-40, 6.9, -90), (28, 3.0, 90), (44.5, 3.2, 90), (57.5, 3.0, 90), (66.6, 7.4, 180), (89.5, 4.4, 0), (100.6, 7.6, 180), (112.0, 2.6, 90), (122.4, -8.0, 0), (122.6, 9.4, 0), (133.4, 16.2, 180), (-15.0, -14.6, -90),
                    (-26.0, -15.2, -90), (3.4, -19.4, -90), (30, -13.6, -90), (48.5, -13.4, -90), (66.8, -13.8, 0), (90, -19.6, -90), (118.0, -19.4, -90), (-60.6, -19.6, -90), (-79.0, -14.8, 0), (-26.2, -43.6, 90), (-12.6, -43.8, 90),
                    (18.6, -46.2, 90), (30.5, -46.8, 90), (50.2, -46.6, 90), (68.2, -44.4, 180), (90.2, -40.6, 90), (112, -40.4, 90), (-25.4, -70.4, 180), (-47.8, -59.5, -90), (-58.0, -84.6, 0), (-13.8, -71.0, 0), (12.5, -71.6, 90),
                    (40.0, -71.4, 90), (64.8, -70.0, 180), (90.4, -71.0, 180), (-14.8, 47.6, 0), (25.0, 48.0, 90), (47.8, 47.2, 90), (68.5, 47.0, 90), (92.6, 49.6, 0), (-60, 48.0, 90), (-34, 47.4, 90), (0.4, 77.6, 90), (24.5, 77.4, 90),
                    (57.8, 78.2, 0), (-30, 77.6, 90), (30.6, 113.0, 0), (30.6, 128.2, 0), (50.4, 110.5, 180), (-34.0, 107.8, 0), (62, 108.2, 90)):
        put("SM_LampPost", x, y, a, tag="lamp", loose=.0)
    # ---- 家ごとの付属物
    ring_n = 0
    for b in [b for b in c.bld if b.tag and b.tag[0] == "house"]:
        h, back = b.tag[1], b.tag[2]
        w, d, e = HOUSE[h]
        F, B = ("B", "F") if back else ("F", "B")
        if R.random() < .5:
            q.tries("SM_LampWall", b, F, (-w / 2 + .5, w / 2 - .5), (2.9, 3.05), 14, w=.3, h=.5)
        if R.random() < .2 and h not in "HL":
            q.tries(R.choice(("SM_SignBracket", "SM_SignBracket_B", "SM_SignBracket_C", "SM_SignBracket_D")), b, F, (-w / 2 + .8, w / 2 - .8), (3.6, 4.6), 12, w=.2, h=.3)
        if R.random() < .10 and h not in "HLWMN":
            q.tries("SM_Awning", b, F, (-w / 2 + 1.7, w / 2 - 1.7), (2.75, 3.0), 10, w=2.6, h=.1, tol=.14)
        if R.random() < .22:
            q.tries("SM_Ivy_" + R.choice("AB"), b, B + "LR", (-3.2, 3.2), (.05, .06), 8, w=2.2, h=.02, tol=.12)
        if R.random() < .16:
            r = q.tries("SM_PipeRun_4m", b, B + "LR", (-3.4, 3.4), (.2, .21), 8, w=.5, h=.05, tol=.1)
            if r:
                q.put("SM_PipeRun_4m", r.x, r.y, r.yaw, r.z + 4, 1.0, "wall", snap=False, wall=True, loose=1)
        if R.random() < .06 and h in "ABDEFGJ":
            q.tries("SM_Banner", b, F, (-w / 2 + 1, w / 2 - 1), (7.0, 8.0), 8, w=.6, h=.3)
        if R.random() < .34 and e > 7:
            r = q.tries("SM_Ring_Wall", b, F + F + "LR", (-w / 2 + .5, w / 2 - .5), (5.9, 7.9), 14, w=.4, h=.4)
            ring_n += r is not None
        # 店先の荷
        if R.random() < .62:
            f = b.pt((0, 0, 0))[:2]
            a = math.radians(b.yaw + (180 if back else 0))
            u = R.uniform(-w / 2 + .8, w / 2 - .8)
            o = f + rot2(a) @ np.array([d / 2 + .75, u])
            for k in range(R.randint(1, 3)):
                m = R.choice(("SM_Barrel", "SM_Barrel", "SM_Crate_A", "SM_Sack", "SM_Crate_B", "SM_Bench", "SM_Bush"))
                v = o + rot2(a) @ np.array([R.uniform(-.1, .25), k * 1.05])
                put(m, v[0], v[1], math.degrees(a) + (0 if m == "SM_Bench" else R.uniform(-20, 20) + R.choice((0, 90))), b.z)
        if R.random() < .16 and not back and h in "ABJF":
            p = b.pt((420, 0, c.kit[b.mesh]["perch"][-1][2] if c.kit[b.mesh]["perch"] else 1300))
    # 屋根へ上がるはしご。軒が低く、足元が開けた壁だけ
    hs = [b for b in c.bld if b.tag and b.tag[0] == "house" and core(b.x, b.y)]
    R.shuffle(hs)
    hs.sort(key=lambda b: b.tag[1] != "M")
    for b in hs:
        h = b.tag[1]
        w, d, e = HOUSE[h]
        if len(c.ladders) >= 18 or any(math.hypot(b.x - l[0], b.y - l[1]) < 21 for l in c.ladders) or e > 9.5 or h in "GKN" or h[0] == "W":
            continue
        top = 9.6 if h == "M" else e - .25
        sides = "BLRF" if h == "M" else "BF" if h in "DHL" else "LR"
        for _ in range(26):
            r = q.on_wall("SM_Ladder_3m", b, R.choice(sides), R.uniform(-w / 2 + .6, w / 2 - .6) if sides[0] == "B" else R.uniform(-d / 2 + 1, d / 2 - 1), .1, w=.6, h=.1, tol=.04, tag="ladder")
            if not r:
                continue
            f = rot2(math.radians(r.yaw)) @ np.array([1, 0])
            g = lambda k, z: (r.x + f[0] * k, r.y + f[1] * k, b.z + z)
            c.items.remove(r)
            q.box.pop()
            if q.q.clear(g(.3, 1), g(.3, top)) and q.q.clear(g(.3, 1), g(2, 1)) and all(q.q.t.find_nearest(Vector(g(.55, z)), .27)[0] is None for z in np.arange(1, top + .5, .4)):
                q.ladder(r.x, r.y, b.z, b.z + top, r.yaw)
                c.ladders.append((r.x + f[0], r.y + f[1], b.z, b.z + top, r.yaw, b))
                break
    c.log.append(f"ladders {[(round(l[0]), round(l[1]), l[3]) for l in c.ladders]}")
    # 吊り輪
    for x, y, z, down in ((95, -45, 21.3, 1), (95, -15, 21.3, 1), (95, 5, 21.3, 1), (95, 15, 21.3, 1), (95, 35, 21.3, 1), (95, -65, 21.3, 1), (95, 55, 21.3, 1)):
        put("SM_Ring_Hang", x, y - .0 + 5 - 5, 0, z, tag="ring", snap=False, wall=True)
    # 洗濯物: 路地の幅いっぱいに渡す
    n = 0
    for _ in range(900):
        if n > 26:
            break
        x, y = R.uniform(-90, 120), R.uniform(-90, 104)
        z = level_at(x, y) + R.uniform(5.2, 7.4)
        if y < -39 and y > -47 or -39 < y < -12.6 or -19 < x < 19 and -1 < y < 31:
            continue
        r = q.span("SM_Laundry", x, y, z, R.choice((0, 90)), 3.6, 7.6, 6.05)
        n += r is not None
    # 屋根の渡り板: 棟の端どうしの距離が板に合う所だけ
    pr = [(b, b.pt(p)) for b in c.bld if b.tag and b.tag[0] == "house" for p in c.kit[b.mesh]["perch"]]
    pairs = []
    for i, (b, p) in enumerate(pr):
        for b2, p2 in pr[i + 1:]:
            if b is b2:
                continue
            l = math.hypot(*(p2 - p)[:2])
            if 4.9 < l < 6.75 and abs(p2[2] - p[2]) < 1.5:
                cross = b.tag[3] != b2.tag[3]
                pairs.append((0 if cross else 1, R.random(), p, p2, l))
    used = []
    for cross, _, p, p2, l in sorted(pairs, key=lambda t: t[:2]):
        m = (p + p2) / 2
        if len(used) > 17 or any(np.hypot(*(m - u)[:2]) < 16 for u in used):
            continue
        a = math.degrees(math.atan2(p2[1] - p[1], p2[0] - p[0]))
        if not q.q.clear(p + (0, 0, .9), p2 + (0, 0, .9)):
            continue
        if put("SM_Plank_7m", m[0], m[1], a, m[2] + .03, 1.0, "plank", snap=False, wall=True, pitch=math.degrees(math.atan2(p2[2] - p[2], l))):
            used.append(m)
    c.planks = len(used)
    # 平屋根(着地場所)の遮蔽物
    for b in c.bld:
        if b.mesh == "SM_House_M":
            for m, ux, uy in (("SM_Crate_B", 100, -250), ("SM_CrateStack", 180, 240), ("SM_Sandbags", 480, 0))[:R.randint(2, 3)]:
                x, y, z = b.pt((ux, uy, 905))
                put(m, x, y, b.yaw + R.uniform(-6, 6), z)
    # 水面と静かな滝
    for k in range(12):
        c.add("SM_WaterStrip_18x20", -94 + 20 * k, -30, -5, 0, (1, 1, 1) if k < 11 else (.3, 1, 1), tag="water")
    c.items[-1].x = 119 + 0.0
    for x in (30, 50):
        for y in (-18, -42):
            c.add("SM_WaterPlane_20m", x, y, -5.0, 0, (1, .3, 1), tag="water")
    for x0, x1, y0, y1 in PITS:
        c.add("SM_WaterPlane_20m", (x0 + 140.4) / 2, (y0 + y1) / 2, -.1, 0, ((140.4 - x0) / 20, (y1 - y0) / 20, 1), tag="water")
    c.add("SM_WaterPlane_20m", 123, -30, -.1, 0, (.1, .92, 1), tag="water")
    for y in (-33.3, -31.1, -28.9, -26.7):
        c.add("SM_Fall_B", 122.1, y, -.05, 180, (.6, 1.06, .5), tag="fall")
    c.items.append(Inst("SM_Ground_Far", 0, 0, 0, 0, 1.0, "ground"))
    c.items.append(Inst("SM_Water_Sea", 0, 0, 0, 0, 1.0, "ground"))
    return q


# ---------------------------------------------------------------- 索道
def ziplines(c, q):
    """端点を部品の座標から決め、索の下を人が通れるか確かめる"""
    flat = {b.tag[3]: b for b in c.bld if b.mesh == "SM_House_M"}
    guild, clock, cath, tA = (c.lm[k] for k in ("guild", "clock", "cathedral", "towerA"))

    def top(b, x, y):
        return b.pt((x, y, 902))
    J = [("ZipYard", guild.pt((330, 640, 1445)), top(flat["WY"], 60, 150)), ("ZipGreat", clock.pt((372, 0, 4400)), (138.45, 14.2, 22.0)), ("ZipHome", cath.pt((2160, 1000, 3640)), guild.pt((420, -560, 1400))),
         ("ZipPump", tA.pt((-60, -335, 1600)), (-14.0, -14.6, 0)), ("ZipBasin", (138.45, -14.4, 22.0), (58.8, -12.8, 0))]
    J.append(("ZipCrown", (140.4, 52, 93.06), (64.6, 77.5, 12)))
    for n, a, b in J:
        a, b = np.array(a, float), np.array(b, float)
        d = b - a
        L = np.linalg.norm(d)
        u = d / L
        bad = []
        for dz in (-.05, -1.2, -2.3):
            p0, p1 = a + (0, 0, 2.82 + dz), b + (0, 0, 2.82 + dz)
            h = q.t.ray_cast(Vector(p0 + u * 2.2), Vector(u), L - 4.6)
            if h[0] is not None:
                bad.append([round(v, 1) for v in h[0]])
        for e, w in ((a, "a"), (b, "b")):
            f = q.floor(e[0], e[1], e[2] + 1.0, 3)
            if f is None or abs(f - e[2]) > .3:
                bad.append(f"{w} floor {f}")
        c.log.append(f"zip {n}: {L:.0f} m, {math.degrees(math.asin(-u[2])):.1f} deg, {bad or 'clear'}")
        c.zipl(n, a, b)
        c.gim[-1]["_ab"] = (a, b)


# ---------------------------------------------------------------- 敵の道と検査
class Nav:
    def __init__(self, c, q):
        self.c, self.q, self.n, self.k, self.src, self.L, self.rungs, self.foot = c, q, [], [], [], {}, {}, []

    def node(self, p, kind, dmin=0.0, src=None):
        p = np.array(p, float)
        if dmin and self.n:
            a = np.array(self.n)
            if (np.linalg.norm(a - p, axis=1) < dmin).any():
                return None
        self.n.append(p)
        self.k.append(kind)
        self.src.append(src)
        return len(self.n) - 1

    def link(self, a, b, via, two=True):
        a, b = int(a), int(b)
        self.L.setdefault((a, b), via)
        if two:
            self.L.setdefault((b, a), {"Climb": "Drop", "Drop": "Climb"}.get(via, via))

    def room(self, x, y, z):
        """敵が立てる最寄りの所 (1.6 m 以内)。無ければ None"""
        for r in (0, .3, .6, .9, 1.2, 1.6):
            for a in np.arange(0, 6.28, .524 if r else 7):
                u, v = x + r * math.cos(a), y + r * math.sin(a)
                f = self.q.floor(u, v, z + 1.1, 2.0)
                if f is not None and abs(f - z) < .3 and self.q.fat(u, v, f, .66) and not self.q.inside((u, v, f + .9)):
                    return u, v, f
        return None

    def walk(self, a, b, step=.47):
        """足元を辿って段差なしで行けるか。敵の太さが通れることも見る"""
        d = b - a
        L = np.hypot(*d[:2])
        n = max(2, math.ceil(L / .3))
        t = np.array([-d[1], d[0]]) / max(L, 1e-6)
        z, prev = a[2], None
        for i in range(n + 1):
            x, y = a[:2] + d[:2] * i / n
            f = [e for e in (self.q.floor(x + u, y + v, z + step, .8 + step) for u, v in ((0, 0), (.2, 0), (-.2, 0), (0, .2), (0, -.2))) if e is not None]
            if not f:
                return False
            z = max(f)
            if not self.q.fat(x, y, z, .63):
                return False
            pts = [np.array([x + t[0] * o, y + t[1] * o, z + .95]) for o in (-.4, 0, .4)]
            if prev is not None and not all(self.q.clear(u, v) for u, v in zip(prev, pts)):
                return False
            prev = pts
        return abs(z - b[2]) < .7

    def hop(self, a, b):
        """放物線の代わりに山形の折れ線で確かめる"""
        m = (a + b) / 2
        m[2] = max(a[2], b[2]) + 1.3
        return self.q.clear(a + (0, 0, 1.0), m + (0, 0, .9)) and self.q.clear(m + (0, 0, .9), b + (0, 0, 1.0))

    def climb(self, a, b):
        """a の近くの壁を登って b の上に出る"""
        d = b - a
        L = np.hypot(*d[:2])
        u = d[:2] / max(L, 1e-6)
        h = self.q.t.ray_cast(Vector(a + (0, 0, 1.0)), Vector((*u, 0)), L + .5)
        if h[0] is None:
            return False
        for off in (.8, 1.3):
            w = a[:2] + u * max(0, h[3] - off)
            top = np.array([*w, b[2] + .9])
            if self.q.clear((*w, a[2] + 1.0), top) and self.q.clear(top, b + (0, 0, .9)):
                return True
        return False


def build_nav(c, q):
    N = Nav(c, q)
    q.bld = c.bld
    fl = lambda x, y, z: q.floor(x, y, z + 1.5, 3.5)
    must = []
    for x, dx, yw, z0, z1, w in STAIRS:
        n, run = stair_run(z0, z1)
        must += [(x - dx * 1.4, yw - w / 2, z0), (x + dx * (run + 1.6), yw - w / 2, z1), (x + dx * (run + 1.6), yw + 2.6, z1)]
    for x, dx, no in QSTAIRS:
        n, run = stair_run(-3.5, 0)
        y = -21.7 if no else -38.3
        must += [(x - dx * .5, y + (2.0 if no else -2.0), 0), (x + dx * (run + 1.2), y, -3.5)]
    must += [(-20, -14.5, 0), (-20, -30, 1.2), (-20, -46, 0), (63.6, -15.0, 0), (63.6, -30, 3.0), (63.6, -45.2, 0), (-78, -30, 0), (-78, -18.5, 0), (-78, -42, 0), (-15.8, 15, 0), (16, 15, 0), (0, 5.2, 0), (0, 25, 0),
             (24, 6, 0), (45, 6, 0), (64.5, 6, 0), (78, 6.5, 0), (95, 6, 0), (112, 6, 0), (124, 6, 0), (133, -2, 0), (130, -15, 0), (-31.5, 5, 0), (-62, 5, 0), (-78, 5, 0), (-40, -60, 0), (-53, -70, 0), (-27, -70, 0),
             (-40, -83, 0), (22, 31.6, 0), (32, 36, 0), (40.5, -12, 0), (40, -49.5, 0), (26, -12, 0), (56, -12, 0), (26, -49.5, 0), (56, -49.5, 0)]
    for p in must:
        z = fl(*p)
        if z is not None and abs(z - p[2]) < .6 and core(p[0], p[1]):
            w = N.room(p[0], p[1], z)
            if w:
                N.node(w, "Street", 3.0)
    rr = random.Random(3)
    cand = [(x + rr.uniform(-2, 2), y + rr.uniform(-2, 2)) for x in np.arange(-100, 136, 5.0) for y in np.arange(-90, 134, 5.0)]
    rr.shuffle(cand)
    for x, y in cand:
        if len(N.n) > 128:
            break
        z0 = level_at(x, y)
        if not core(x, y):
            continue
        z = fl(x, y, z0)
        if z is None or abs(z - z0) > .3 or q.inside((x, y, z + .9)) or not q.fat(x, y, z, .7) or q.hall(x, y):
            continue
        if all(q.clear((x, y, z + .9), (x + math.cos(a) * 1.0, y + math.sin(a) * 1.0, z + .9)) for a in np.arange(0, 6.28, .785)) and q.clear((x, y, z + .5), (x, y, z + 3)):
            N.node((x, y, z), "Street", 14.0)
    fill_streets(N, q)
    ns = len(N.n)
    # 屋根: 家ごとに棟の両端寄りを 1〜2 点
    for b in c.bld:
        if b.tag == "farhouse" or not core(b.x, b.y) and b.tag != "landmark" or b.mesh == "SM_GateHouse":
            continue
        ps = [b.pt(p) for p in c.kit[b.mesh]["perch"]]
        key = b.mesh in ("SM_GuildHall", "SM_ControlTower", "SM_ClockTower", "SM_Cathedral", "SM_House_M")
        ps = [p for p in ps if p[2] > b.z + 3.0]
        rr.shuffle(ps)
        ps.sort(key=lambda p: -p[2] if not key else 0)
        for p in ps[:12 if b.mesh in ("SM_GuildHall", "SM_Cathedral") else 6]:
            z = q.floor(p[0], p[1], p[2] + .8, 1.6)
            if z is None or b.mesh.startswith("SM_House") and not q.clear((p[0], p[1], z + .4), (p[0], p[1], z + 4)):
                continue                                         # 屋上の小屋の中には置かない
            same = [i for i, s in enumerate(N.src) if s is b]
            if len(same) >= (6 if b.mesh in ("SM_GuildHall", "SM_Cathedral") else 4 if key or b.tag == "landmark" else 1 + (HOUSE[b.tag[1]][1] >= 11 or b.tag[1] in "LH")):
                break
            N.node((p[0], p[1], z), "Perch" if key and b.mesh != "SM_House_M" else "Roof", 4.2 if key else 6.2, b)
    for x, y, z, i in c.decks:                                   # 足場の上と索道の両端
        N.node((x, y, z), "Perch", 0, i)
    for z_ in [z_ for z_ in c.gim if z_["class"] == "Zipline"]:
        for p in z_["_ab"]:
            f = q.floor(p[0], p[1], p[2] + .8, 1.6)
            if f is not None and p[2] > 3 and q.clear((p[0], p[1], f + .3), (p[0], p[1], f + 2.2)):
                N.node((p[0], p[1], f), "Perch" if p[2] < 40 else "Gallery", 2.5)
    for w in c.paths:                                            # 人だけの細い道
        k = [N.node((p[0], p[1], q.floor(p[0], p[1], p[2] + .8, 1.8)), "Perch", 0, "path") for p in w]
        N.foot += [ab for u, v in zip(k, k[1:]) for ab in ((u, v), (v, u))]
    # 棟から棟へ 6 m を超える所は谷に中継点
    roofs = [i for i in range(ns, len(N.n))]
    mids = 0
    for i in roofs:
        for j in roofs:
            if j <= i or N.src[i] is N.src[j] or mids > 22:
                continue
            a, b = N.n[i], N.n[j]
            l = np.hypot(*(b - a)[:2])
            if 6 < l < 11 and abs(a[2] - b[2]) < 4.2:
                m = (a + b) / 2
                z = q.floor(m[0], m[1], max(a[2], b[2]) + 1, 11)
                if z is not None and z > min(a[2], b[2]) - 6.5 and z > level_at(m[0], m[1]) + 4:
                    mids += N.node((m[0], m[1], z), "Roof", 4.0, "valley") is not None
    # 大堰の回廊と水道橋
    for i in [i for i in c.items if i.tag == "weir" and "Crown" not in i.mesh and "Winch" not in i.mesh and abs(i.y) < 100]:
        for z in (22, 45) + ((70,) if i.y in (-10, 10, 50) else ()):
            for yo in ((-3.4,) if "Gate" not in i.mesh else (7.0,)):
                f = fl(138.6, i.y + yo, z)
                if f is not None and abs(f - z) < .5:
                    if not q.inside(np.array((138.6, i.y + yo, f + 1.0))):
                        N.node((138.6, i.y + yo, f), "Gallery", 3, i)
    for y in (-75, -50, -20, -5, 10, 30, 55, 85):
        f = q.floor(96.4, y, 32, 4)
        if f is not None:
            N.node((96.4, y, f), "Roof", 3, "aqueduct")
    for x, y, z in ((-40, -58, 26), (-55, -74, 24), (-26, -80, 22), (-22, -58, 20), (-40, -88, 25), (-45, -40, 18), (-10, -30, 16), (25, 22, 24), (12, 40, 30), (38, 40, 34), (25, 55, 46), (36, 26, 50), (12, 30, 52), (0, 12, 22), (-20, 30, 24),
                    (60, 25, 22), (62, 0, 24), (80, -10, 26), (110, 20, 40), (112, -8, 34), (124, 12, 52), (126, 30, 58), (124, -14, 48), (120, 44, 36), (108, 40, 54), (40, -30, 22), (22, -36, 26), (58, -24, 26), (60, 60, 26), (0, 75, 34), (-40, 50, 24)):
        if not q.inside((x, y, z)):
            N.node((x, y, z), "Air", 0, "air")
    g_ = c.lm["guild"]
    gp = [N.node(g_.pt(p), "Perch", 0, g_) for p in ((-350, 0, 1400), (150, 150, 1400), (420, -540, 1400), (420, 560, 1400), (1000, 400, 1402), (0, -1000, 1402))]
    for a, b in ((0, 1), (1, 2), (1, 3), (0, 2), (0, 3), (3, 4), (2, 5)):
        N.link(gp[a], gp[b], "Walk")
    # 塔 A の外階段と時計塔のはしご
    tA, ck = c.lm["towerA"], c.lm["clock"]
    chain = [N.node(tA.pt(p), "Perch", 0, "stairA") for p in ((560, -430, 0), (-420, -420, 538), (-420, 420, 1072), (420, 420, 1600))]
    lad0 = N.node(ck.pt((-560, 170, 0)), "Street", 0, "ladder")
    # ---- 辺
    P = np.array(N.n)
    for i, p in enumerate(N.n):
        f = q.floor(p[0], p[1], p[2] + 1.0, 2.2)
        if f is not None and N.k[i] != "Air":
            P[i][2] = f
    N.n = list(P)
    for a, b in zip(chain, chain[1:]):                          # 天井の低い段は人だけが通れる
        if N.walk(P[a], P[b]):
            N.link(a, b, "Walk")
        else:
            N.foot += [(a, b), (b, a)]
    top = min((i for i, s_ in enumerate(N.src) if s_ is ck), key=lambda i: abs(P[i][2] - 44) + np.hypot(*(P[i] - P[lad0])[:2]) * .1)
    N.link(lad0, top, "Climb")
    N.rungs[(lad0, top)] = (*ck.pt((-436, 170, 0))[:2], ck.yaw + 180)
    K = N.k
    air = [i for i, k in enumerate(K) if k == "Air"]
    gnd = [i for i, k in enumerate(K) if k != "Air"]
    for x, a in enumerate(air):
        ds = sorted((np.linalg.norm(P[a] - P[b]), b) for b in air if b != a)
        for d, b in ds[:5]:
            if d < 48 and q.clear(P[a], P[b]) and q.clear(P[a] - (0, 0, 1), P[b] - (0, 0, 1)):
                N.link(a, b, "Walk")
    lad = {}
    for a in gnd:
        d = P[gnd] - P[a]
        hz = np.hypot(d[:, 0], d[:, 1])
        near = sorted((hz[j], b) for j, b in enumerate(gnd) if b != a and hz[j] < (22 if K[a] == K[b] == 'Gallery' else 19) and abs(d[j, 2]) < 17)
        nw = 0
        for l, b in near:
            dz = P[b][2] - P[a][2]
            if (a, b) in N.L:
                continue
            flat = abs(dz) < max(.7, l * .85)
            if flat and nw < 6 and (l < 18.5 or K[a] == K[b] == 'Gallery'):
                # 途中の点を経由して行けるなら省く
                if any((a, m) in N.L and (m, b) in N.L and N.L[(a, m)] == N.L[(m, b)] == "Walk" and np.hypot(*(P[m] - P[a])[:2]) + np.hypot(*(P[m] - P[b])[:2]) < 1.12 * l for _, m in near[:14]):
                    continue
                steep = abs(dz) > .75 * l
                if N.walk(P[a], P[b], .8 if steep else .47):
                    N.link(a, b, ("Climb" if dz > 0 else "Drop") if steep else "Walk")
                    nw += 1
                    continue
            if l <= 6.0 and -2.4 <= dz <= 3.0 and N.hop(P[a], P[b]):
                N.link(a, b, "Jump", two=False)
            elif l <= 6.0 and -14 < dz < -2.4 and N.hop(P[a], P[b]):
                N.link(a, b, "Drop", two=False)
            elif l <= 9 and 3.0 < dz < 17 and lad.get(b, 0) < 2 and N.climb(P[a], P[b]):
                N.link(a, b, "Climb", two=False)
                lad[b] = lad.get(b, 0) + 1
                if l > 6:
                    N.link(b, a, "Drop", two=False)
    for (a, b), v in list(N.L.items()):                         # 決め打ちの道も含め、敵の体が通れない道は人だけのものにする
        if v == "Walk" and K[a] != "Air" and not (N.walk(P[a], P[b]) and N.walk(P[b], P[a])):
            N.foot.append((a, b))
            del N.L[(a, b)]
    # 大堰のはしご
    for z0, z1, x, y in c.rungs:
        pick = lambda z: min((np.linalg.norm(P[j] - (138, y, z)), j) for j in gnd if abs(P[j][2] - z) < 1.6)
        (d0, j0), (d1, j1) = pick(round(z0)), pick(z1)
        if d0 < 16 and d1 < 14:
            N.link(j0, j1, "Climb")
            N.rungs[(j0, j1)] = (x, y, 180)
    return N


def core(x, y):
    """敵を歩かせる範囲。端の庭や家並みの裏までは要らない"""
    if x < -72 or x > 137 or y < -88 or y > 134 or (x > 101 and y < -62):
        return False
    if y > 105:
        return -34 < x < 56
    if y > 75:
        return -34 < x < 64
    if y > 45:
        return -50 < x < 92
    return not (x < -58 and not -20 < y < 45 and y > -56)


def fill_streets(N, q, cap=218):
    from collections import deque
    X, Y = np.arange(-84, 137.5, 1.0), np.arange(-92, 134, 1.0)
    F = np.full((len(X), len(Y)), np.nan)
    for i, x in enumerate(X):
        for j, y in enumerate(Y):
            z0 = level_at(x, y)
            f = q.floor(x, y, z0 + 1.6, 2.2) if core(x, y) else None
            if f is not None and abs(f - z0) < .35 and not q.inside((x, y, f + .9)) and q.fat(x, y, f, .62) and not q.hall(x, y):
                F[i, j] = f
    for it in range(5):
        own, par, dq = np.full(F.shape, -1), {}, deque()
        for k, p in enumerate(N.n):
            i, j = round(p[0] - X[0]), round(p[1] - Y[0])
            if 0 <= i < len(X) and 0 <= j < len(Y) and abs(level_at(p[0], p[1]) - p[2]) < .5 and own[i, j] < 0:
                own[i, j] = k
                dq.append((i, j))
        while dq:
            i, j = dq.popleft()
            for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                u, v = i + a, j + b
                if 0 <= u < len(X) and 0 <= v < len(Y) and own[u, v] < 0 and not math.isnan(F[u, v]) and (math.isnan(F[i, j]) or abs(F[u, v] - F[i, j]) < .4):
                    own[u, v], par[(u, v)] = own[i, j], (i, j)
                    dq.append((u, v))

        def back(q_):
            out = [q_]
            while q_ in par:
                q_ = par[q_]
                out.append(q_)
            return out
        edge = {}
        for i in range(len(X) - 1):
            for j in range(len(Y) - 1):
                if math.isnan(F[i, j]):
                    continue
                for u, v in ((i + 1, j), (i, j + 1)):
                    a, b = own[i, j], own[u, v]
                    if a >= 0 and b >= 0 and a != b and not math.isnan(F[u, v]) and abs(F[i, j] - F[u, v]) < .4:
                        edge.setdefault((min(a, b), max(a, b)), []).append(((i, j), (u, v)) if a < b else ((u, v), (i, j)))
        comp = list(range(len(N.n)))

        def find(a):
            while comp[a] != a:
                a = comp[a]
            return a

        def tie(a, b, path, depth):
            """a と b を道筋 path に沿って結ぶ。まっすぐ歩けなければ一番膨らんだ所で折る"""
            if N.walk(np.array(N.n[a], float), np.array(N.n[b], float)):
                N.link(a, b, "Walk")
                if find(a) != find(b):
                    comp[find(a)] = find(b)
                return
            if depth <= 0 or len(path) < 4 or len(N.n) >= cap:
                return
            A, B = np.array(N.n[a][:2]), np.array(N.n[b][:2])
            d = (B - A) / (np.hypot(*(B - A)) + 1e-6)
            P = np.array([(X[i], Y[j]) for i, j in path])
            dev = np.abs((P - A) @ np.array([-d[1], d[0]]))
            k = int(np.argmax(dev[1:-1])) + 1 if dev.max() > 1.2 else len(path) // 2
            i, j = path[k]
            near = [m for m in range(len(N.n)) if m not in (a, b) and np.linalg.norm(np.array(N.n[m]) - (X[i], Y[j], F[i, j])) < 1.4]
            m = near[0] if near else N.node((X[i], Y[j], F[i, j]), "Street")
            if m == len(comp):
                comp.append(m)
            tie(a, m, path[:k + 1], depth - 1)
            tie(m, b, path[k:], depth - 1)
        n0 = len(N.n)
        todo = sorted(edge.items(), key=lambda t: np.linalg.norm(np.array(N.n[t[0][0]]) - N.n[t[0][1]]))
        for deep in (0, 5):                            # まず無理なく歩ける組だけ。残りを折れ点でつなぐ
            for (a, b), cells in todo:
                if deep and find(a) == find(b):
                    continue
                u, v = cells[len(cells) // 2]
                tie(a, b, back(u)[::-1] + back(v), deep)
        if len(N.n) == n0:
            break
    N.grid = (X, Y, F)


def components(n, L, vias):
    p = list(range(n))

    def f(a):
        while p[a] != a:
            p[a] = p[p[a]]
            a = p[a]
        return a
    for (a, b), v in L.items():
        if v in vias:
            p[f(a)] = f(b)
    out = {}
    for i in range(n):
        out.setdefault(f(i), []).append(i)
    return sorted(out.values(), key=len, reverse=True)


def hook_key(p):
    return "%.1f,%.1f,%.1f" % tuple(np.round(np.array(p, float), 1) + 0.0)


def hooks(c, q, raw=False):
    """フックの吸着点。壁の中や地面すれすれのものは捨てる"""
    out = []
    fix = json.loads(HOOKFIX.read_text(encoding="utf-8")) if HOOKFIX.exists() and not raw else {"move": {}, "add": []}
    for i in c.items + c.dyn:
        if i.tag in ("far", "farhouse", "water", "fall", "ground") or i.mesh.startswith("SM_Crane_Jib"):
            continue
        for h in c.kit.get(i.mesh, {}).get("hooks", []):
            p = i.pt(h)
            m = fix["move"].get(hook_key(p), p)                     # [] = 使わない
            if len(m) < 3:
                continue
            p = np.array(m, float)
            if p[2] < level_at(p[0], p[1]) + 2.4 and not (p[1] > -46 and p[1] < -14 and p[2] > -2):
                continue
            if i.mesh.startswith("SM_Stall") or i.mesh in ("SM_Bollard", "SM_Boat", "SM_Bench"):
                continue
            # 8 方向のどれかへ 3 m 開けていれば撃ち込める
            free = sum(q.clear(p + np.array(d) * .45, p + np.array(d) * 3.4) for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (.7, 0, -.7), (-.7, 0, -.7), (0, .7, -.7), (0, -.7, -.7)))
            if free >= 1:
                out.append(p)
    out = [np.array(p, float) for p in fix["add"]] + out
    keep = []
    cell = {}
    for p in out:
        k = tuple(np.floor(p / 1.5).astype(int))
        if any(np.linalg.norm(p - o) < 1.0 for dx in (-1, 0, 1) for dy in (-1, 0, 1) for dz in (-1, 0, 1) for o in cell.get((k[0] + dx, k[1] + dy, k[2] + dz), ())):
            continue
        cell.setdefault(k, []).append(p)
        keep.append(p)
    return keep


def seen_hooks(q, N, H, reach=50.0):
    """どの移動点からも見えない吸着点は捨てる"""
    P = np.array([p for p, k in zip(N.n, N.k) if k != "Air"]) + (0, 0, 1.45)
    out = []
    for h in H:
        d = np.linalg.norm(P - h, axis=1)
        if any(4 < d[i] < reach and q.clear(P[i], h, .6) for i in np.argsort(d)[:60]):
            out.append(h)
    return out


def moves(c, q, N, H):
    """プレイヤーに提示している移動をすべて挙げる {始点: [(終点, 秒, 技)]}。c.cand = 縄の候補, c.how = 技ごとの詳細 (ボット用)"""
    P = np.array(N.n)
    G = [i for i, k in enumerate(N.k) if k != "Air"]
    H = np.array(H)
    E = {}

    c.cand, c.how = {}, {}

    def e(a, b, t, how, k=None):
        E.setdefault(a, []).append((b, t, how))
        if how == "hook":
            c.cand.setdefault((a, b), []).append((t, int(k)))
        elif k is not None:
            c.how[(how, a, b)] = k
    for (a, b), v in N.L.items():
        if a in G and b in G:
            l = np.linalg.norm(P[a] - P[b])
            how = {"Walk": "run", "Jump": "jump", "Drop": "jump", "Climb": "scale"}[v]
            if v == "Climb" and P[b][2] - P[a][2] > 4.0:
                continue                                         # 高い壁は素手では登れない。はしごは下で足す
            e(a, b, l / 7.0 + (P[b][2] - P[a][2]) / 2.5 * (how == "scale"), how)
    for a, b in N.foot:
        e(a, b, np.linalg.norm(P[a] - P[b]) / 7.0, "run")
    for (a, b), (x, y, yaw) in N.rungs.items():                     # 時計塔と大堰の作り付けのはしご
        e(a, b, abs(P[b][2] - P[a][2]) / 2.4 + 2, "climb", (x, y, yaw))
    for a in G:
        for b in G:
            l = np.hypot(*(P[a] - P[b])[:2])
            dz = P[b][2] - P[a][2]
            if a != b and l < 7.9 + max(0, -dz) * .35 and l < 11 and -14.6 < dz < 3.4 and (dz < 1.3 or l < 5.5) and (a, b) not in N.L and N.hop(P[a], P[b]):
                e(a, b, l / 7 + .3 + max(0, -dz - 6.5) * 1.5, "jump")     # 高い飛び降りは、段々に降りる道があればそちらを勧める
    for a in G:                                                     # 壁走り。脇に続いた壁があるかはボットが見る
        for b in G:
            l, dz = np.hypot(*(P[a] - P[b])[:2]), P[b][2] - P[a][2]
            if 7.5 < l < 22 and -9 < dz < 2.2 and P[a][2] < 60:
                e(a, b, l / 8 + .4, "wall", 0)
    for x, y, z0, z1, yaw, own in c.ladders:                             # 壁のはしご
        a = min((i for i in G if abs(P[i][2] - z0) < 1.5), key=lambda i: np.hypot(P[i][0] - x, P[i][1] - y) + 30 * (not q.clear(P[i] + (0, 0, .9), (x, y, z0 + .9), .3)))
        for b in G:
            if N.src[b] is own and z1 - 1 < P[b][2] < z1 + 7 and np.hypot(P[b][0] - x, P[b][1] - y) < 16:
                e(a, b, np.hypot(P[a][0] - x, P[a][1] - y) / 6 + (z1 - z0) / 2.4 + 2, "climb", (x - .83 * math.cos(math.radians(yaw)), y - .83 * math.sin(math.radians(yaw)), yaw))
                e(b, a, np.hypot(P[a][0] - x, P[a][1] - y) / 6 + (z1 - z0) / 3.5 + 2, "down")
    land = {}
    for k, h in enumerate(H):
        def over(b):
            for ox, oy in ((0, 0), (-1, 0), (1, 0), (0, 1), (0, -1)):
                o = h + np.array((ox, oy, 0)) * .75
                w = np.array((o[0], o[1], P[b][2] + 1.5))
                if (not ox and not oy or q.clear(h + (o - h) * .4, o)) and q.clear(o, w) and q.clear(w, P[b] + (0, 0, 1.2), .3):
                    return True
            return False
        land[k] = [b for b in G if np.hypot(*(P[b] - h)[:2]) < 5.6 and -6 < P[b][2] - h[2] < 2.7 and over(b)] + \
                  [b for b in G if np.hypot(*(P[b] - h)[:2]) < 7 and P[b][2] - h[2] <= -6 and P[b][2] - h[2] > -16 and N.k[b] in ("Roof", "Perch") and q.clear(h - (0, 0, .6), P[b] + (0, 0, 1.2), .3)]
    for a in G:
        o = P[a] + (0, 0, 1.45)
        d = np.linalg.norm(H - o, axis=1)
        for k in np.nonzero((d < 50) & (d > 6) & (H[:, 2] > o[2] - 5))[0]:
            m = (o + H[k]) / 2 - (0, 0, 1.2 + d[k] * .03)                 # 引かれる間に少し沈む
            if land[k] and q.clear(o, H[k], .55) and q.clear(o, m) and q.clear(m, H[k], 1.2):
                for b in land[k]:
                    if b != a:
                        e(a, b, d[k] / 18 + .8, "hook", k)
    near = lambda p: min(G, key=lambda i: np.linalg.norm(P[i] - p) + 6 * abs(P[i][2] - p[2]))
    for g in c.gim:
        if g["class"] == "Zipline":
            a, b = g["_ab"]
            e(near(a), near(b), np.linalg.norm(b - a) / 15, "zip", g["props"]["points"])
        elif g["class"] == "Lift":
            x, y, z, _ = g["_p"]
            st = [near(np.array((x + (2.6 if s and x > 100 else 0), y + (3.4 if s and x < 100 else -3.0 if x < 100 else 0), z + s / 100))) for s in g["props"]["stops"]]
            for i in range(len(st)):
                for j in range(len(st)):
                    if i != j:
                        e(st[i], st[j], 14, "lift")
        elif g["class"] == "Vent":
            x, y, z, _ = g["_p"]
            v = np.array(g["props"]["launch_velocity"]) * (1, -1, 1) / 100
            for b in G:
                dz = P[b][2] - z
                disc = v[2] ** 2 - 2 * GRAV * dz
                if dz > 3 and disc > 0:
                    t = (v[2] + math.sqrt(disc)) / GRAV
                    if np.hypot(*(np.array((x, y)) + v[:2] * t - P[b][:2])) < 5.5:
                        e(near(np.array((x, y, z))), b, t, "vent", (x, y, z, *g["props"]["launch_velocity"]))
    for v in c.cand.values():
        v.sort()
    c.edges = E
    return E


def routes(c, q, N, H, proven=None):
    """工房から各塔へ行けるか。技を絞って別々の道を数える。
    proven = 実際の移動コードで成功した (技, 始点, 終点)。渡すと、それ以外は使わない (昇降機とはしご下りだけは試していない)"""
    import heapq
    P = np.array(N.n)
    G = [i for i, k in enumerate(N.k) if k != "Air"]
    E = moves(c, q, N, H)
    near = lambda p: min(G, key=lambda i: np.linalg.norm(P[i] - p) + 6 * abs(P[i][2] - p[2]))
    if proven is not None:
        E = {a: [e_ for e_ in v if e_[2] in ("lift", "down") or (e_[2], a, e_[0]) in proven] for a, v in E.items()}
    goals = {"A": c.cons[0], "B": c.cons[1], "C": c.cons[2]}
    st = near(c.lm["guild"].pt((-350, 0, 1400)))
    rep = []
    base = ("run", "jump", "scale", "climb", "down")
    #        使う技, 通りを避ける重み, 必ず 1 回は使う技, 使った場合の割引
    modes = {"通り": (base + ("lift",), 0, None), "屋根": (base + ("zip", "vent", "hook"), 25, None), "縄": (base + ("hook",), 6, "hook"), "壁走り": (base + ("lift", "wall", "zip"), 0, "wall"), "索道": (base + ("zip", "hook"), 0, "zip"), "蒸気口": (base + ("vent", "hook"), 0, "vent")}

    def search(E, s0, ok, cost, must=None):
        """(点, 必須の技を使ったか) を状態にした最短路。D と、来た道 prev を返す"""
        D, prev, pq = {(s0, must is None): 0}, {}, [(0, (s0, must is None))]
        while pq:
            d, sa = heapq.heappop(pq)
            if d > D[sa]:
                continue
            for b, w, how in E.get(sa[0], ()):
                if how in ok:
                    sb, w = (b, sa[1] or how == must), cost(sa[0], b, w, how)
                    if d + w < D.get(sb, 1e9):
                        D[sb], prev[sb] = d + w, (sa, how)
                        heapq.heappush(pq, (d + w, sb))
        return D, prev

    def trace(prev, at):
        out = []
        while at in prev:
            pa, how = prev[at]
            out.append((how, at[0], pa[0]))
            at = pa
        return out[::-1]
    back = {}
    for a, v in E.items():
        for b, w, how in v:
            back.setdefault(b, []).append((a, w, how))
    for g, p in goals.items():
        t = near(np.array(p))
        used = {}
        for mn, (ok, shy, must) in modes.items():
            def cost(a, b, w, how):
                if mn == "通り" and N.k[a] == "Roof" and N.k[b] == "Roof":
                    return 1e9
                if mn == "屋根":                                 # 通りに降りず、縄にもできるだけ頼らない
                    return w + shy * (N.k[b] == "Street") + 40 * (how == "hook") + 12 * (how == "climb")
                return w + shy * (N.k[b] == "Street") + 6 * (how == "hook" and must != "hook") + (3 * (b in used.get("通り", ())) if must == "wall" else 0)
            path = None
            if must == "wall":                                   # 目当ての塔へ近づく壁走りを選び、前後の道が重ならないものを採る
                D0, p0 = search(E, st, ok, cost)
                D1, p1 = search(back, t, ok, lambda a, b, w, how: cost(b, a, w, how))
                tries = sorted((D0[(a, True)] + w + D1[(b, True)] - .3 * np.linalg.norm(P[a] - P[b]), a, b) for a in E for b, w, how in E[a]
                               if how == "wall" and (a, True) in D0 and (b, True) in D1 and np.linalg.norm(P[b] - P[t]) < np.linalg.norm(P[a] - P[t]) - 4)
                for d, a, b in tries:
                    one, two = trace(p0, (a, True)), [(how, y, x) for how, x, y in trace(p1, (b, True))[::-1]]
                    if not ({st, a} | {n for _, n, _ in one}) & ({b} | {n for _, n, _ in two}):
                        path, D = one + [("wall", b, a)] + two, d
                        break
            else:
                D, prev = search(E, st, ok, cost, must)
                if D.get((t, True), 1e9) < 1e8:
                    path, D = trace(prev, (t, True)), D[(t, True)]
            if path is None:
                rep.append((g, mn, None))
                continue
            used[mn] = {n for _, n, _ in path}
            cnt = {}
            for h, _, _ in path:
                cnt[h] = cnt.get(h, 0) + 1
            rep.append((g, mn, round(float(sum(min(w for y, w, h in E[a] if y == b and h == how) for how, b, a in path)), 1), cnt, [(h, n) for h, n, _ in path]))
        # 道どうしがどれだけ同じ所を通るか (両端 8 m は除く)
        way = {r[1]: {n for _, n in r[4] if min(np.linalg.norm(P[n] - P[st]), np.linalg.norm(P[n] - P[t])) > 8} for r in rep if r[0] == g and r[2]}
        main_ = [m for m in ("通り", "屋根", "縄", "壁走り") if m in way]
        c.log.append(f"route overlap {g}: " + ", ".join(f"{u}/{v} {len(way[u] & way[v]) / max(1, min(len(way[u]), len(way[v]))):.2f}" for i, u in enumerate(main_) for v in main_[i + 1:]))
    return rep


# ---------------------------------------------------------------- 検査
def check(c, q, N, H, S):
    out = []
    n = 0
    for i, a in enumerate(c.bld):
        for b in c.bld[i + 1:]:
            if abs(a.x - b.x) + abs(a.y - b.y) < 70 and abs(a.z - b.z) < 12:
                v = overlap(a.body, b.body)
                if v > .16:
                    n += 1
                    out.append(f"建物の重なり {v:.2f} m: {a.tag} / {b.tag} @ {a.x:.0f},{a.y:.0f}")
    out.append(f"building overlaps >0.16 m: {n} (of {len(c.bld)})")
    # 家と大堰・水路・段丘・水道橋
    n = 0
    for b in c.bld:
        if b.tag == "farhouse":
            continue
        z = [level_at(*p) for p in b.body]
        if max(z) != min(z) or abs(z[0] - b.z) > .01:
            m = max(overlap(b.body, obb(0, y, 0, (-130, 145, -.0, 30))) for y in [yy for yy, _, _ in LEVELS[1:]] or [0]) if False else 0
            ov = [round(float(p[1]), 2) for p in b.body]
            out.append(f"段丘にかかる {b.tag} y={ov}")
            n += 1
        for h in (CANAL, BASIN, *PITS):
            r = np.array([(h[0], h[2]), (h[1], h[2]), (h[1], h[3]), (h[0], h[3])], float)
            if overlap(b.body, r) > .05:
                out.append(f"水の上 {b.tag} {b.x:.0f},{b.y:.0f}")
                n += 1
        for y in range(-110, 111, 10):
            if overlap(b.body, obb(95, y, 0, (-2, 2, -1.5, 1.5))) > 0:
                out.append(f"水道橋の脚 {b.tag}")
                n += 1
    out.append(f"buildings on wrong ground: {n}")
    fl = 0
    base = Query(make_tree(c, S, [i for i in c.items if i.tag not in ("prop", "tree", "lamp", "far")]))
    solidq = {}
    for i in c.items:
        if i.tag in ("prop", "tree", "lamp"):
            f = base.floor(i.x, i.y, i.z + .3, 1.0)
            if f is None or abs(f - i.z) > .13:
                fl += 1
                solidq[i.mesh] = (round(i.x), round(i.y), round(i.z, 2), f)
    out.append(f"floating/sunk props: {fl} {solidq}")
    bad = [(a, b, v) for (a, b), v in N.L.items() if v == "Jump" and (np.hypot(*(N.n[a] - N.n[b])[:2]) > 6.01 or N.n[b][2] - N.n[a][2] > 3.01)]
    out.append(f"jump links out of range: {len(bad)}")
    ins = [k for k, p in enumerate(N.n) if q.inside(p + np.array((0, 0, 1.0)))]
    out.append(f"nav nodes inside solids: {len(ins)} {[(N.k[k], *np.round(N.n[k]).astype(int).tolist(), getattr(N.src[k], "mesh", N.src[k])) for k in ins[:14]]}")
    hd = np.array(H)
    P = np.array([p for p, k in zip(N.n, N.k) if k != "Air"])
    un = 0
    for h in hd:
        d = np.linalg.norm(P + (0, 0, 1.45) - h, axis=1)
        o = np.argsort(d)[:60]
        if not any(4 < d[j] < 52 and q.clear(P[j] + (0, 0, 1.45), h, .6) for j in o):
            un += 1
    out.append(f"hook points: {len(H)}, not visible from any node: {un}")
    cnt = {}
    for i in c.items:
        t = i.tag[0] if isinstance(i.tag, tuple) else i.tag
        cnt[t] = cnt.get(t, 0) + 1
    out.append("instances: " + ", ".join(f"{k}={v}" for k, v in sorted(cnt.items(), key=lambda t: -t[1])))
    rep = {}
    hs = [b for b in c.bld if b.tag and b.tag[0] == "house"]
    for i, a in enumerate(hs):
        for b in hs[i + 1:]:
            if a.tag[1:3] == b.tag[1:3]:
                d = math.hypot(a.x - b.x, a.y - b.y)
                if d < 40:
                    rep[(a.tag[1], a.tag[3], b.tag[3])] = round(d)
    out.append(f"same facade within 40 m: {len(rep)} {rep}")
    return out


# ---------------------------------------------------------------- 書き出し
def write_layout(c, q, N, H, gd):
    cons = c.cons
    P = N.n
    near = {}
    spawns, table = [], []

    def spawn(stage, kind, p):
        k = tuple(np.round(p, 2))
        if k not in near:
            near[k] = len(spawns)
            spawns.append(ue(p))
        table.append([stage, kind, near[k]])
    rs = random.Random(21)
    sp = []
    # 小さく孤立した屋根の点は敵の役に立たない。書き出しからも出現点からも外す
    cp = components(len(N.n), N.L, ("Walk", "Jump", "Climb", "Drop"))
    size = {i: len(x) for x in cp for i in x}
    order = sorted((i for i, k in enumerate(N.k) if k == "Roof" and size[i] < 8), key=lambda i: size[i])
    tied = {i for ab in N.L for i in ab}
    gone = {i for i in range(len(N.n)) if i not in tied}
    gone |= set([i for i in order if i not in gone][:max(0, len(N.n) - len(gone) - 396)])
    out_ = {}
    for (a, b), v in N.L.items():
        if a not in gone and b not in gone:
            out_.setdefault(a, []).append((b, v))

    def reach(i, vias):
        seen, todo = {i}, [i]
        while todo:
            for b, v in out_.get(todo.pop(), ()):
                if v in vias and b not in seen:
                    seen.add(b)
                    todo.append(b)
        return seen
    new = {i: j for j, i in enumerate(i for i in range(len(N.n)) if i not in gone)}
    for stage, ctr in enumerate([*cons[:3], (40, -30, 0)]):
        ctr = np.array(ctr, float)
        for kind, kinds, lo, hi, num, zr in (("Drone", ("Air",), 8, 62, 7, 60), ("Sentinel", ("Street", "Roof", "Perch", "Gallery"), 11, 42, 9, 60), ("Crawler", ("Street", "Roof", "Gallery"), 9, 40, 9, 60)):
            cand = [i for i, k in enumerate(N.k) if k in kinds and lo < np.hypot(*(P[i] - ctr)[:2]) < hi and i not in gone and (kind == "Drone" or size[i] >= 8 or N.k[i] == "Perch") and N.src[i] != "valley" and not q.inside(P[i] + (0, 0, 1.2))]
            if kind == "Sentinel":                                # 背が 2.6 m あるので頭上も見る
                cand = [i for i in cand if q.clear(P[i] + (0, 0, .4), P[i] + (0, 0, 3.0)) and all(q.clear(P[i] + (0, 0, 1.4), P[i] + (math.cos(a) * .9, math.sin(a) * .9, 1.4)) for a in (0, 1.57, 3.14, 4.71))]
            if kind != "Drone":
                near_ = {i for i, k in enumerate(N.k) if i not in gone and k in ("Street", "Gallery") and abs(P[i][2]) < 1 and np.hypot(*(P[i] - ctr)[:2]) < 34}
                hop = ("Walk", "Jump", "Drop") + (("Climb",) if kind == "Crawler" else ())
                cover = {i: len(near_ & reach(i, hop)) / max(1, len(near_)) for i in cand}
                cand = [i for i in cand if cover[i] > .8]
                c.log.append(f"spawn cand {stage} {kind}: {len(cand)} of {len(cover)} reach >80% of {len(near_)} street nodes")
            if stage == 2 and kind != "Drone":
                g = [i for i in cand if N.k[i] == "Gallery" and abs(P[i][2] - ctr[2]) < 26]
                cand = g + [i for i in cand if N.k[i] == "Street" and P[i][0] > 100][:6]
            rs.shuffle(cand)
            pick = []
            for i in cand:
                if len(pick) < num and all(np.linalg.norm(P[i] - P[j]) > 7 for j in pick):
                    pick.append(i)
            for i in pick:
                spawn(stage, kind, P[i] + (0, 0, .05 if kind != "Drone" else 0))
            sp.append((stage, kind, len(pick)))
    spawn(3, "Lockmaster", np.array((44.0, -30.0, -7.0)))
    c.log.append(f"spawns {sp}")
    guild, tA, clock = c.lm["guild"], c.lm["towerA"], c.lm["clock"]
    ps = guild.pt((-350, 0, 1400))
    resp = [ue(ps) + [0.0], ue((-47.0, -57.6, 0)) + [round(-math.degrees(math.atan2(-71 + 57.6, -40 + 47)), 1)], ue((16.6, 33.6 - 5, 0)) + [round(-math.degrees(math.atan2(38 - 28.6, 25.5 - 16.6)), 1)],
            ue((124.4, 4.4, 0)) + [0.0], ue((28.6, -11.0, 0)) + [round(-math.degrees(math.atan2(-30 + 11, 44 - 28.6)), 1)]]
    zones = [("Hub", ps[0] + 3.0, 20, 17.5, (12, 13, 5)), ("Tower0", -40, -70, 14, (30, 26, 20)), ("Tower1", 20, 34, 30, (42, 36, 34)), ("Tower2", 122, 8, 40, (24, 52, 48)), ("BossArena", 40, -30, 14, (42, 34, 26)),
             ("Water", 9, -30, -6.6, (113, 9, 1.5)), ("Water", 40, -30, -6.6, (20, 15, 1.5))] + [("Water", (a + b) / 2, (u + v) / 2, -1.5, ((b - a) / 2, (v - u) / 2, 1.2)) for a, b, u, v in PITS]
    zones += [("OutOfWorld", 10, 10, -30, (400, 400, 18)), ("OutOfWorld", -170, 10, 60, (34, 260, 110)), ("OutOfWorld", 10, -168, 60, (230, 34, 110)), ("OutOfWorld", 10, 200, 60, (230, 34, 110)), ("OutOfWorld", 190, 10, 30, (42, 260, 52))]
    lamps = []
    for i in c.items:
        l = c.kit.get(i.mesh, {}).get("light")
        if l and i.mesh in ("SM_LampPost", "SM_LampWall", "SM_Statue"):
            lamps.append(i.pt(l))
    keep = [np.array(guild.pt((0, 0, 1660)))]
    key = [np.array(p) for p in ((-24.6, 19.8, 3), (0, 1, 3), (17, 29, 3), (-40, -60, 3), (-25, -70, 3), (122, 9, 3), (30, -14, 3), (30, -47, 3), (112, 3, 3), (44, 3, 3), (30, 113, 23), (0, 78, 15), (25, 48, 9), (-20, -15, 3))]
    for k in key:
        b = min(lamps, key=lambda p: np.linalg.norm(p - k))
        if all(np.linalg.norm(b - o) > 9 for o in keep):
            keep.append(b)
    cen = np.array((30, 0, 0))
    while len(keep) < 24:
        b = max((p for p in lamps if np.linalg.norm(p - cen) < 105), key=lambda p: min(np.linalg.norm(p - o) for o in keep) - .12 * np.linalg.norm(p - cen))
        keep.append(b)
    lights = [{"at": ue(p), "radius": 650 if k else 520, "intensity": 6 if k else 4, "color": [1, .70, .40]} for k, p in enumerate(keep)]
    inst = {}
    small = {"SM_Sack": 6500, "SM_RopeCoil": 5000, "SM_Crate_A": 8000, "SM_Crate_B": 8000, "SM_Barrel": 8000, "SM_Bench": 8000, "SM_Bollard": 9000, "SM_LampWall": 9000, "SM_Bush": 7000, "SM_Ring_Wall": 7000, "SM_Railing_2m": 9000,
             "SM_Sandbags": 9000, "SM_Ladder_3m": 9000, "SM_Laundry": 10000, "SM_Awning": 10000, "SM_SignBracket": 8000, "SM_SignBracket_B": 8000, "SM_SignBracket_C": 8000, "SM_SignBracket_D": 8000, "SM_CrateStack": 11000,
             "SM_Stall_A": 14000, "SM_Stall_B": 14000, "SM_Cart": 10000, "SM_LampPost": 14000, "SM_PipeRun_4m": 11000, "SM_Banner": 11000, "SM_Boat": 14000, "SM_ArmouryRack": 6000, "SM_ArmouryTable": 6000, "SM_Statue": 16000,
             "SM_Well": 13000, "SM_Scaffold": 14000, "SM_Plank_7m": 13000, "SM_Plank_4m": 9000, "SM_Ring_Hang": 9000}
    for i in c.items:
        inst.setdefault(i.mesh, []).append(i.row())
    for n, g in gd.items():
        if n.startswith("SM_Ground_") and n != "SM_Ground_Far":
            inst[n] = [ue(g["origin"]) + [0.0]]
    out = {n: ({"at": r, "cull": small[n]} if n in small else r) for n, r in sorted(inst.items())}
    d = {"instances": out, "gimmicks": [{k: v for k, v in g.items() if k[0] != "_"} for g in c.gim],
         "zones": [{"kind": k, "at": ue((x, y, z)) + [0.0], "half": [round(h * 100, 1) for h in half]} for k, x, y, z, half in zones],
         "nav": {"nodes": [ue(N.n[i]) + [N.k[i]] for i in new], "links": [[new[a], new[b], v] for (a, b), v in sorted(N.L.items()) if a in new and b in new], "hooks": [ue(p) for p in H], "spawns": spawns, "spawn_table": table, "respawns": resp,
                 "objectives": [ue(p) for p in (*cons[:3], (40, -30, 2))]},
         "player_start": ue(ps) + [0.0], "lights": lights}
    (DATA / "layout.json").write_text(json.dumps(d, ensure_ascii=False, separators=(",", ":")).replace('],"SM_', '],\n"SM_').replace('},"SM_', '},\n"SM_').replace(',"gimmicks"', ',\n"gimmicks"').replace(',"nav"', ',\n"nav"'), encoding="utf-8")
    return d


# ---------------------------------------------------------------- 図
def draw_map(c, N, S, path, rep=None, sc=5.0):
    from PIL import Image, ImageDraw
    W, Ht = int((BOX[1] - BOX[0] + 50) * sc), int((BOX[3] - BOX[2] + 50) * sc)
    im = Image.new("RGB", (W, Ht), (150, 146, 136))
    d = ImageDraw.Draw(im)
    T = lambda p: ((p[0] - BOX[0] + 25) * sc, (BOX[3] + 25 - p[1]) * sc)
    for a, b, z in LEVELS:
        d.rectangle([*T((BOX[0], b)), *T((BOX[1], a))], fill={0: (176, 170, 158), 6: (190, 184, 168), 12: (204, 198, 180), 20: (216, 210, 194)}[z])
    for h in (CANAL, BASIN, *PITS):
        d.rectangle([*T((h[0], h[3])), *T((h[1], h[2]))], fill=(70, 110, 120))
    for x, dx, yw, z0, z1, w in STAIRS:
        r = stair_run(z0, z1)[1]
        a, b = sorted((x, x + dx * r))
        d.rectangle([*T((a, yw)), *T((b, yw - w))], fill=(120, 90, 60))
    for i in c.items + c.dyn:
        if i.tag in ("far", "ground", "water") or i.body is not None:
            continue
        g = c.geo[i.mesh]["v"]
        q = obb(i.x, i.y, i.yaw, (g[:, 0].min() * i.s[0], g[:, 0].max() * i.s[0], g[:, 1].min() * i.s[1], g[:, 1].max() * i.s[1]))
        col = {"tree": (70, 110, 50), "weir": (110, 110, 118), "aqueduct": (140, 128, 118), "gimmick": (190, 40, 40), "bridge": (130, 120, 110), "plank": (90, 50, 20), "wall": (230, 180, 60), "lamp": (240, 200, 60)}.get(i.tag, (110, 80, 50))
        d.polygon([T(p) for p in q], fill=col)
    for b in c.bld:
        col = (150, 140, 135) if b.tag == "farhouse" else (130, 60, 45) if b.tag == "landmark" else (176, 92, 66)
        d.polygon([T(p) for p in b.body], fill=col, outline=(60, 30, 25))
        if b.tag[0] == "house":
            e = rot2(math.radians(b.yaw)) @ np.array([3.5, 0])
            d.line([T((b.x, b.y)), T((b.x + e[0], b.y + e[1]))], fill=(255, 230, 190), width=2)
            d.text(T((b.x - 1.5, b.y + 1)), b.tag[1], fill=(255, 255, 255))
    if N:
        for (a, b), v in N.L.items():
            d.line([T(N.n[a]), T(N.n[b])], fill={"Walk": (40, 70, 160), "Jump": (30, 150, 60), "Drop": (120, 60, 160), "Climb": (200, 60, 160)}[v], width=1)
        for p, k in zip(N.n, N.k):
            x, y = T(p)
            r = 3
            d.ellipse([x - r, y - r, x + r, y + r], fill={"Street": (20, 40, 120), "Roof": (250, 240, 60), "Gallery": (255, 140, 0), "Perch": (255, 60, 60), "Air": (120, 220, 255)}[k])
    for g in c.gim:
        if g["class"] == "Zipline":
            d.line([T(g["_ab"][0]), T(g["_ab"][1])], fill=(0, 0, 0), width=3)
    im.save(path)


# ---------------------------------------------------------------- 撮影
SHOTS = {
    "start": ("eye", (-48.5, 20.0, 14), (138, 4, 40), 24), "lane": ("abs", (26.5, 4.6, 1.65), (75, 7.2, 5.5), 26), "street": ("abs", (-24, 47.4, 7.65), (30, 50.5, 9), 24), "roof": ("abs", (-29.1, 27.3, 16.3), (100, 12, 15), 24), "roofway": ("abs", (-35.4, 15.6, 15.7), (0, 11.5, 11), 24), "roofk": ("abs", (-24.0, 30.0, 18.5), (-7.5, 36.5, 12), 30), "canal": ("abs", (-3, -24.0, -3.5 + 1.65), (74, -24, 3), 24),
    "weir": ("abs", (137.75, 6.9, 46.8), (8, 12, 4), 22), "top": ("top", None, None, 0), "market": ("abs", (-16.8, 1.8, 1.65), (22, 34, 13), 21), "towerA": ("abs", (-23.5, -57.0, 1.65), (-43, -72, 7), 22),
    "quay": ("abs", (-34, -17.5, 1.65), (20, -24, 1.5), 24), "terrace": ("abs", (-14, 47.6, 7.65), (138, 20, 24), 24), "wehr": ("abs", (103, 5.5, 1.65), (140, 14, 22), 20), "cathedral": ("abs", (52, 109.5, 21.65), (18, 122, 34), 20),
    "foot": ("abs", (42, -47.2, 1.65), (76, -20, 2.2), 24), "back": ("abs", (64.6, 20, 1.65), (64, 50, 7), 22)}


def scene(c, gd):
    """lib.blend から全体を組む"""
    bpy.ops.wm.open_mainfile(filepath=str(CACHE / "lib.blend"))
    for n in gd:
        before = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=str(MESH / "Env" / f"{n}.fbx"))
        for o in [o for o in bpy.data.objects if o not in before]:
            if o.name.startswith("UCX"):
                bpy.data.objects.remove(o)
            else:
                M = o.matrix_world.copy()
                o.data.transform(M)
                o.matrix_world = Matrix.Translation(Vector(gd[n]["origin"]))
    for me in bpy.data.meshes:
        for i, m in enumerate(me.materials):
            if m:
                me.materials[i] = pv_mat(m.name.split(".")[0].replace("_src", ""))
    for i in c.items + c.dyn:
        if i.mesh in ("SM_Ground_Far", "SM_Water_Sea"):
            continue
        o = bpy.data.objects.new(i.mesh, bpy.data.meshes[i.mesh])
        o.matrix_world = Matrix(i.mat().tolist())
        bpy.context.scene.collection.objects.link(o)
    for g in c.gim:
        if g["class"] == "Zipline":
            a, b = (np.array([p[0], -p[1], p[2]]) / 100 for p in g["props"]["points"])
            cyl(.012, float(np.linalg.norm(b - a)), axis=tuple(b - a), center=tuple((a + b) / 2), segments=6, name="cable", mat=pv_mat("MI_IronForged"))
        if g["class"] == "Gate" and g["props"]["great"] and "SM_Fall_A" in bpy.data.meshes:
            o = bpy.data.objects.new("fall", bpy.data.meshes["SM_Fall_A"])
            o.matrix_world = Matrix.Translation((136.1, g["_p"][1], 23.55)) @ Matrix.Rotation(math.pi, 4, "Z")
            bpy.context.scene.collection.objects.link(o)
    world_sky(18, 0, .34, 1.15)
    d = Vector(json.loads((DATA / "sun.json").read_text())["dir_to_sun_blender"])
    sun = bpy.data.objects["TW_Sun"]
    sun.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
    for n in bpy.context.scene.world.node_tree.nodes:
        if n.type == "TEX_SKY":
            n.sun_rotation = math.atan2(d.x, d.y)
            n.sun_elevation = math.asin(d.z)


def shots(c, gd, names, res, samples, q=None, prefix="s_"):
    scene(c, gd)
    s = bpy.context.scene
    s.render.use_simplify = True
    for a in ("texture_limit_render", "texture_limit"):
        try:
            setattr(s.cycles, a, "1024")
        except (AttributeError, TypeError):
            pass
    out = []
    s.view_settings.exposure = .35
    for n in names:
        kind, a, b, lens = SHOTS[n]
        if kind == "eye":
            a = (a[0], a[1], a[2] + 1.65)
        ca = camera(a or (10, 10, 400), b or (10, 10, 0), lens or 35, clip=(.05, 4000))
        if kind == "top":
            ca.data.type, ca.data.ortho_scale = "ORTHO", 485
            ca.rotation_euler = (0, 0, 0)
        else:
            ca.data.type = "PERSP"
        s.view_settings.exposure = {"lane": 1.1, "towerA": .7, "quay": .6, "back": .9, "top": 1.0, "street": .5}.get(n, .35)
        t = time.time()
        out.append(render(PREVIEW / f"{prefix}{n}.png", samples, res))
        print("shot", n, round(time.time() - t), "s", flush=True)
    return out


def level(geo=None):
    """配置一式を計算して返す (bake_sun.py からも使う)"""
    geo, kit = geo or kit_geo(), kit_data()
    c = City(geo, kit)
    build_city(c)
    gimmicks(c)
    _, S = ground(c, visual=False)
    R.seed(77)
    q0 = props(c, S)
    q = Query(make_tree(c, S))
    ziplines(c, q)
    c.drop = q0.drop
    return c, S, q


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--layout", action="store_true")
    ap.add_argument("--shots")
    ap.add_argument("--quick", action="store_true")
    ap.add_argument("--final", action="store_true")
    ap.add_argument("--dry", action="store_true")
    ap.add_argument("--proven", help="移動コードで試した結果 (OK 技 始点 終点 の行)")
    a = ap.parse_args()
    t = time.time()
    tick = lambda s: print(f"[{time.time() - t:6.1f}] {s}", flush=True)
    c, S, q = level()
    tick(f"level: {len(c.items)} items, {len(c.bld)} buildings, planks {c.planks}, dropped {c.drop}")
    kj = DATA / "kit" / "gen_city.json"
    if a.shots:
        shots(c, json.loads(kj.read_text(encoding="utf-8")), a.shots.split(","), (1600, 900) if a.final else (960, 540), 72 if a.final else 10 if a.quick else 24, prefix="final_" if a.final else "s_")
        return
    if a.layout or a.dry:
        gd = json.loads(kj.read_text(encoding="utf-8")) if kj.exists() else {}
    else:
        R.seed(99)
        gd = build_ground(c, q.t)
        write_json("kit/gen_city.json", gd)
        tick(f"ground: {len(gd)} meshes, {sum(g['tris'] for g in gd.values())} tris, max {max(g['tris'] for g in gd.values())}, ucx max {max(g.get('ucx', 0) for g in gd.values())}")
    N = build_nav(c, q)
    kinds = {k: N.k.count(k) for k in set(N.k)}
    via = {}
    for v in N.L.values():
        via[v] = via.get(v, 0) + 1
    tick(f"nav: {len(N.n)} nodes {kinds}, {len(N.L)} links {via}")
    gn = [i for i, k in enumerate(N.k) if k != "Air"]
    for nm, vv in (("crawler", ("Walk", "Jump", "Climb", "Drop")), ("sentinel", ("Walk", "Jump", "Drop"))):
        cp = [x for x in components(len(N.n), N.L, vv) if x[0] in set(gn)]
        tick(f"  components {nm}: {[len(x) for x in cp][:12]}")
    H = seen_hooks(q, N, hooks(c, q))
    proven = None
    if a.proven:
        proven = {(w[1], int(w[2]), int(w[3])) for w in (l.split() for l in open(a.proven)) if len(w) > 3 and w[0] == "OK"}
    for r in routes(c, q, N, H, proven):
        print("  route", r)
    if not a.dry:
        write_layout(c, q, N, H, gd)
    for l in c.log + check(c, q, N, H, S):
        print("  ", l)
    draw_map(c, N, S, PREVIEW / "map.png")
    tick("done")


if __name__ == "__main__":
    main()
