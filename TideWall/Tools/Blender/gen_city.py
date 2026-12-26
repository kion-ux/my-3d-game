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
        same = [(i.tag[1], i.tag[2], i.x, i.y) for i in self.bld if i.tag and i.tag[0] == "house"]
        best = None
        for k in range(tries if not fixed else 60):
            rr = random.Random(hash((name, k)) & 0xFFFFFFF if False else sum(ord(c) * 31 ** j for j, c in enumerate(name)) % 99991 * 1009 + k)
            todo = sorted(pin, key=lambda q: q[1])
            seq, used = [], 0.0
            pend = list(todo)
            src = list(fixed) if fixed else None
            while True:
                if src is not None:
                    if not src:
                        break
                    h = src.pop(0)
                elif pend and used + 3.0 > pend[0][1] - HOUSE[pend[0][0]][0] / 2:
                    h = pend.pop(0)[0]
                else:
                    room = (pend[0][1] - HOUSE[pend[0][0]][0] / 2 if pend else length) - used
                    c = [d for d in names if HOUSE[d][0] + 0.25 <= room + (0.8 if pend else 0) and (not seq or seq[-1][0] != d)]
                    if not c:
                        if pend:
                            h = pend.pop(0)[0]
                        else:
                            break
                    else:
                        h = rr.choice(c)
                if used + HOUSE[h][0] > length + 0.3:
                    break
                seq.append([h, rr.random() < rear and h not in "HLKM" or (h == "K" and rr.random() < .5)])
                used += HOUSE[h][0] + 0.3
            if not seq:
                continue
            left = length - sum(HOUSE[h][0] for h, _ in seq)
            gaps = [rr.uniform(0.16, 0.5) for _ in seq[1:]]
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
                w, d, e = HOUSE[h]
                c = p0 + t * (s + w / 2)
                sb = rr.uniform(*set_) + (rr.uniform(0.3, 0.8) if rr.random() < 0.18 and gaps else 0)
                c = c - n * (d / 2 + sb)
                yaw = face + (180 if back else 0) + rr.uniform(-1.1, 1.1)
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
    c.row("W1a", (-19.6, 15.8), (-19.6, 9.2), fixed="C", tries=1)
    c.row("W1b", (-19.6, 31.2), (-19.6, 23.8), fixed="A", tries=1)
    c.row("Q2", (-14.5, -12.4), (12.2, -12.2), deck=ALLH, maxd=11, rear=.3)
    c.row("Q1", (-73, -12.8), (-26, -13.4), deck=ALLH, maxd=11, alleys=1)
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
    c.row("G2", (-80.2, 44.0), (-80.0, 10.4), deck=ALLH, maxd=12.5)
    c.row("G3", (-73.5, -0.6), (-104, -0.4), deck=ALLH, maxd=11, rear=.6)
    c.row("Q0", (-105, -13.0), (-82.5, -12.8), deck=ALLH, maxd=12, rear=.2, pave=1.2)
    # --- 西岸 (z=0)
    c.row("WW", (-64.5, -47.4), (-104, -47.6), fixed=["WB", "WA"], tries=60)
    c.row("WY", (-25.6, -47.2), (-61.6, -47.4), deck=ALLH + "M", maxd=14.5, pin=(("M", 6),), alleys=1, rear=.5)
    c.row("YW", (-60.5, -87.5), (-60.8, -62.5), deck=ALLH, maxd=12)
    c.row("YS", (-22.6, -88.4), (-60.0, -88.0), deck=ALLH, maxd=12, alleys=1)
    c.row("WE", (20.5, -47.6), (-14.0, -47.4), fixed=["WB", "WA"], tries=60)
    c.row("BS", (61.8, -53.0), (20.8, -53.2), deck=ALLH, maxd=12, pin=(("L", 21),), rear=.15)
    c.row("BE", (88, -47.6), (67.8, -47.4), deck=ALLH, maxd=12)
    c.row("BX", (121.5, -47.6), (102.4, -47.4), deck=ALLH, maxd=12)
    c.row("R2", (61, -74.6), (-15.0, -74.2), deck=ALLH, maxd=12.5, alleys=1)
    c.row("R3", (121.5, -74.4), (68, -74.7), deck=ALLH, maxd=12.5, alleys=1)
    c.row("BR", (68, -67.2), (88, -67.0), deck=ALLH, maxd=8.7, rear=.7)
    # --- 段丘
    c.row("T1a", (-72, 52.6), (-17, 51.8), 6, deck=ALLH, maxd=10.5, alleys=1)
    c.row("T1b", (-13, 52.0), (57.5, 52.3), 6, deck=ALLH + "M", maxd=14.5, pin=(("M", 41),), alleys=1)
    c.row("T1c", (66, 52.0), (88, 52.4), 6, deck=ALLH, maxd=10.5)
    c.row("T1d", (102, 52.0), (122, 52.2), 6, deck=ALLH, maxd=12)
    c.row("T1e", (-44, 65.7), (-21, 65.8), 6, fixed="CDI", tries=60, pave=0)
    c.row("T1f", (16, 65.7), (42, 65.8), 6, fixed="ICC", tries=60, pave=0, set_=(0, .15))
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
    c.add("SM_Aqueduct_End", 95, -115.0 - .7, 0, 180, tag="aqueduct")
    c.add("SM_Bridge_Stone", -20, -30, tag="bridge")
    c.add("SM_Bridge_Foot", 63.6, -30, tag="bridge")
    # --- 外周の家列 (遠景用, 40 m)
    far = []
    for x in (-101, -60, -19.5, 21, 61.5, 102):
        far.append((x, -112 + R.uniform(-1.5, 1.5), 0, 90))
        far.append((x + R.uniform(-1, 1), 152 + R.uniform(-2, 2), 20, -90))
    for y in (-92, -51, -8, 33):
        far.append((-114 - (3 if y == -51 else 0), y, 0, 0))
    far += [(-88, 64, 6, 0), (-86, 100, 12, 0), (-92, 122, 20, 0), (-104, 72, 6, 0), (-46, 139, 20, -90), (104, 126, 20, 180)]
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
        if k < 22:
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
    q = clock.pt((190, 0, 4400))
    g("Console", "ConsoleB", *q, clock.yaw, stage=1)
    g("Console", "ConsoleC", 140.35, 10, 45, 180, stage=2)
    s = guild.pt((430, 200, 1400))
    g("Console", "ConsoleHub", *s, 180, stage=3)
    c.cons = [p, q, np.array((140.35, 10, 45.0)), s]
    for x, y, z, a in ((*p, tA.yaw), (*q, clock.yaw), (140.35, 10, 45, 180), (*s, 180)):
        d("SM_Console", x, y, z, a)
    # 蒸気口: 屋根や水道橋へ打ち上げる
    for name, x, y, z, v in (("VentMarket", -15.8, 1.6, 0, (-140, -260, 1900)), ("VentYard", -49.5, -76.0, 0, (330, 170, 1980)), ("VentClock", 17.6, 38.4, 0, (0, 0, 2050)),
                             ("VentWehr", 131.5, 3.0, 0, (230, 0, 2420)), ("VentAqueduct", 100.4, -4.0, 0, (-185, 0, 2720)), ("VentBasinN", 18.2, -11.0, 0, (330, 150, 1850)),
                             ("VentBasinS", 63.6, -49.6, 0, (-260, 120, 1850)), ("VentTerrace", -14.6, 48.4, 6, (170, 330, 1900)), ("VentWorks", 64.7, 24.5, 0, (330, 0, 1850))):
        g("Vent", name, x, y, z, 0, launch_velocity=[v[0], -v[1], v[2]])
        d("SM_Vent_Base", x, y, z)
    # 圧力タンク
    for x, y, z, a in ((-47.5, -63.0, 0, 20), (-29.5, -67.0, 0, 80), (-35.2, -80.5, 0, 10), (-55.0, -80.0, 0, 95), (22.0, -48.6, 0, 8), (58.5, -12.0, 0, 90), (38.5, -49.5, 0, 170),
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
                          ("AmmoBoss1", 20.9, -13.0, 0, -80), ("AmmoBoss2", 57.0, -47.6, 0, 95), ("AmmoBoss3", 60.9, -13.8, 0, -100), ("AmmoBoss4", 23.0, -51.3, 0, 90)):
        g("AmmoCrate", n, x, y, z, a)
        d("SM_AmmoCrate", x, y, z, a)
