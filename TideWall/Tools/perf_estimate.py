"""描画負荷の見積もり (エンジン不要、numpy だけで動く)

  python Tools/perf_estimate.py                   代表 16 地点 x 6 方向の表
  python Tools/perf_estimate.py --view market     その地点の内訳 (メッシュ別)
  python Tools/perf_estimate.py --json out.json   数値を保存

置き方・区画・LOD・見える距離・影の有無は Content/Python (tw_level.plan, tw_meshes) をそのまま読むので、設定を変えて再実行すれば差が分かる。
数え方 (UE 5 のモバイル前方描画、マルチビューなので両目で 1 回):
  - 入れ物 (HISM) は、外接箱が衝突形状の深度より奥なら丸ごと消える (ハードウェア遮蔽クエリと同じ)
  - 残った入れ物の中は 1 体ずつ、視錐台・見える距離・LOD を判定する。同じ LOD はまとめて 1 描画 x マテリアル数
  - runs: GPU Scene を使わないモバイルでは、HISM の木の並びで途切れた所ごとに描画命令が分かれる (材質の切り替えは無いので軽い)。その総数
  - 影は 2 段の CSM。区画の太陽側にある影を落とす物を 1 段ごとに数える
"""
import argparse
import json
import math
import os
import re
import struct
import sys
import tempfile
import time
import types
import zlib

import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "SourceAssets", "Data")
FOV = 100.0                    # 度。両目を合わせた視錐台 (横・縦とも)
YAWS = 6
AZ, EL = 720, 300              # 遮蔽用の全方位の深度 (0.5 度刻み、上下 75 度まで)
EL_MAX = 75.0
BUDGET = (350, 900_000)        # 通常の上限 (描画回数, 三角形)
WORST = (450, 1_200_000)       # 最悪の地点の上限
RADIUS_THRESHOLD = 0.03        # AndroidDeviceProfiles.ini の r.Shadow.RadiusThreshold
CASCADES = (0.0, 900.0, 3500.0)          # cm。影の区切り (tw_level: 2 段、NEAR_SHADOW まで)

# (名前, x, y, 目の高さの下の床 z または None = 一番近い経路点, 経路点の種別)
VIEWS = (
    ("start", -4850, -2000, 1400, None), ("market", 900, -2700, 0, None), ("market_n", 300, -400, 0, None), ("quay", -600, 2200, 0, None),
    ("street_w", -3000, -4200, None, "Street"), ("street_mid", 5600, -2400, None, "Street"), ("west_bank", 1500, 5200, None, "Street"),
    ("terrace", 2500, -6200, None, "Street"), ("cathedral", 1500, -10800, None, "Street"), ("roof_mid", 1500, -900, None, "Roof"),
    ("roof_east", 6500, -3500, None, "Roof"), ("roof_west", -2000, 5500, None, "Roof"), ("clock", 2500, -3800, 4400, None),
    ("gallery45", 13820, -1000, 4500, None), ("crown", 13900, 2000, 9200, None), ("boss_quay", 4000, 1900, 0, None),
    ("boss_deck", 4000, 3000, 900, None), ("aqueduct", 9500, -200, 3000, None),
)


# ---------------------------------------------------------------- 取り込み側の設定を読む
class _Any(type(sys)):
    """import だけを通すための空の unreal"""

    def __getattr__(self, name):
        if name.startswith("__"):
            raise AttributeError(name)
        return _thing(name)


def _thing(name):
    class Thing(metaclass=_Meta):
        pass

    Thing.__name__ = name
    return Thing


class _Meta(type):
    def __getattr__(cls, name):
        if name.startswith("__"):
            raise AttributeError(name)
        return _thing(name)

    def __call__(cls, *args, **kwargs):
        if cls.__name__ == "project_dir":
            return ROOT + "/"
        if cls.__name__ == "convert_relative_path_to_full":
            return args[0]
        return type.__call__(cls)


def importer():
    if "unreal" not in sys.modules:
        sys.modules["unreal"] = _Any("unreal")
    sys.path.insert(0, os.path.join(ROOT, "Content", "Python"))
    sys.dont_write_bytecode = True
    import tw_level
    import tw_merge
    import tw_meshes
    return tw_level, tw_meshes, tw_merge


# ---------------------------------------------------------------- FBX (Blender の 7.4 バイナリ) から形を読む
def fbx_nodes(raw):
    """[(名前, 値, 子)]。配列は numpy で返す"""
    version = struct.unpack_from("<I", raw, 23)[0]
    wide = version >= 7500
    head, size = ("<QQQB", 25) if wide else ("<IIIB", 13)
    plain = {b"Y": "<h", b"C": "<B", b"I": "<i", b"F": "<f", b"D": "<d", b"L": "<q"}
    arrays = {b"f": "<f4", b"d": "<f8", b"l": "<i8", b"i": "<i4", b"b": "u1"}

    def node(at):
        end, count, _, length = struct.unpack_from(head, raw, at)
        if end == 0:
            return None, at + size
        at += size
        name = raw[at:at + length].decode()
        at += length
        values = []
        for _ in range(count):
            kind = raw[at:at + 1]
            at += 1
            if kind in plain:
                values.append(struct.unpack_from(plain[kind], raw, at)[0])
                at += struct.calcsize(plain[kind])
            elif kind in arrays:
                n, packed, length = struct.unpack_from("<III", raw, at)
                at += 12
                data = raw[at:at + length]
                values.append(np.frombuffer(zlib.decompress(data) if packed else data, arrays[kind], n))
                at += length
            else:
                length = struct.unpack_from("<I", raw, at)[0]
                values.append(raw[at + 4:at + 4 + length])
                at += 4 + length
        kids = []
        while at < end:
            kid, at = node(at)
            if kid is None:
                break
            kids.append(kid)
        return (name, values, kids), end

    at, out = 27, []
    while at < len(raw) - 200:
        one, at = node(at)
        if one is None:
            break
        out.append(one)
    return out


def _kid(node, name):
    return next((k for k in node[2] if k[0] == name), None)


def fbx_meshes(path):
    """{物の名前: (頂点 [cm, UE 軸], 多角形の番号, 多角形ごとのマテリアル番号)}"""
    with open(path, "rb") as f:
        tree = fbx_nodes(f.read())
    objects = next(n for n in tree if n[0] == "Objects")
    out = {}
    for node in objects[2]:
        if node[0] != "Geometry":
            continue
        name = node[1][1].split(b"\x00")[0].decode()
        points = _kid(node, "Vertices")[1][0].reshape(-1, 3)
        index = _kid(node, "PolygonVertexIndex")[1][0]
        layer = _kid(node, "LayerElementMaterial")
        slot = _kid(layer, "Materials")[1][0] if layer else np.zeros(1, "i4")
        out[name] = (points, index, slot)
    return out


def planes_of(points, index):
    """凸包の面 [n, d] (内側が n.p <= d)"""
    index = np.where(index < 0, ~index, index)
    tri = points[index[:len(index) // 3 * 3].reshape(-1, 3)]
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    size = np.linalg.norm(n, axis=1)
    keep = size > 1e-3
    n, tri = n[keep] / size[keep, None], tri[keep]
    d = np.einsum("ij,ij->i", n, tri[:, 0])
    flip = np.sign(np.einsum("ij,j->i", n, points.mean(0)) - d)
    n, d = -n * flip[:, None], -d * flip
    return np.unique(np.round(np.c_[n, d], 3), axis=0)


def shapes(names, table):
    """{メッシュ: {"hulls": [(面, 点)], "share": スロットごとの三角形の割合}}。読み込みは遅いので控えを取る"""
    store = os.path.join(tempfile.gettempdir(), "tw_perf_shapes.npy")
    try:
        cache = np.load(store, allow_pickle=True).item()
    except (OSError, ValueError):
        cache = {}
    fresh = False
    for name in names:
        path, info = table[name]
        mark = (os.path.getsize(path), int(os.path.getmtime(path)))
        if cache.get(name, {}).get("mark") == mark:
            continue
        fresh = True
        hulls, share, body = [], None, None
        for ob, (points, index, slot) in fbx_meshes(path).items():
            if ob.startswith("UCX_"):
                hulls.append((points, index))
            else:
                body = points
                count = np.bincount(slot, minlength=len(info["slots"])) if len(slot) > 1 else np.eye(len(info["slots"]))[0]
                share = count / max(count.sum(), 1)
        # Blender の書き出しは物の向きを保ったまま (m または cm)。目録の寸法に合わせて UE 軸の cm へ直す
        scale = max(info["size_cm"]) / max(np.ptp(body, axis=0).max(), 1e-6)
        scale = 100.0 if abs(scale - 100.0) < 5 else 1.0
        turn = np.array([scale, -scale, scale])
        error = np.abs((body * turn).min(0) - info["min_cm"]).max()
        if error > 2.0:
            print(f"warning: {name}: FBX axes do not match the manifest ({error:.1f} cm)")
        cache[name] = {"mark": mark, "share": share, "hulls": [(planes_of(p * turn, i), p * turn) for p, i in hulls]}
    if fresh:
        np.save(store, cache, allow_pickle=True)
    return cache


# ---------------------------------------------------------------- 場面
def tree_order(points):
    """HISM の木と同じ並び: 長い軸で半分に割っていく"""
    def split(index):
        if len(index) <= 1:
            return list(index)
        axis = int(np.argmax(np.ptp(points[index], axis=0)))
        index = index[np.argsort(points[index, axis], kind="stable")]
        half = len(index) // 2
        return split(index[:half]) + split(index[half:])
    return np.array(split(np.arange(len(points))), int)


def runs(s, chosen, lods):
    """選ばれた物が木の並びの中で何本の続きに分かれるか"""
    code = np.where(chosen, lods, -1)[s["order"]]
    return int(((code >= 0) & (code != np.r_[-1, code[:-1]])).sum())


def matrix(place):
    """tw_level.carry と同じ回転。列 = 拡大後の軸"""
    at, (roll, pitch, yaw), scale = place
    (sp, cp), (sy, cy), (sr, cr) = ((math.sin(math.radians(a)), math.cos(math.radians(a))) for a in (pitch, yaw, roll))
    axes = np.array(((cp * cy, cp * sy, sp), (sr * sp * cy - cr * sy, sr * sp * sy + cr * cy, -sr * cp),
                     (-(cr * sp * cy + sr * sy), cy * sr - cr * sp * sy, cr * cp)))
    return axes.T * np.array(scale), np.array(at, float)


class Scene:
    def __init__(self):
        self.level, self.meshes, self.merge = importer()
        with open(os.path.join(DATA, "layout.json"), encoding="utf-8") as f:
            self.layout = json.load(f)
        self.plan = self.level.plan(self.layout)
        self.table = self.meshes.sources()
        self.info = {n: i for n, (_, i) in self.table.items()}
        self.shape = shapes(sorted({c["mesh"] for c in self.plan["cells"]}), self.table)
        with open(os.path.join(DATA, "sun.json"), encoding="utf-8") as f:
            self.sun = np.array(json.load(f)["dir_to_sun_ue"])
        self.sets = [self.make_set(c["mesh"], c["places"], c["look"], str(c["cell"])) for c in self.plan["cells"]]
        for s in self.sets:
            s["shadow"] = False
        # 影は place_casters の入れ物 (メッシュごとに 1 つ、短い距離だけ) が落とす
        self.casters = [self.make_set(c["mesh"], c["places"], {"cull": c["look"]["caster"], "shadow": True}, "shadow") for c in self.plan["casters"]]
        for s in self.casters:                               # 影の写し SH_* は 1 段だけの粗い形
            share = self.meshes.SHADOW_SHARE.get(self.meshes.kind_of(s["mesh"]), 1.0) if s["tris"] > self.meshes.SHADOW_MIN else 1.0
            s["lods"] = [(s["tris"] * share, 1.0, 1, 1)]
        self.occluders()
        self.gimmicks()

    def lods(self, name):
        """[(三角形, 画面の大きさ, 描画数, 影の描画数)]"""
        info = self.info[name]
        draws = len(self.merge.slots_after(info))
        steps = self.meshes.lod_steps(name, info) or ((1.0, 1.0),)
        return [(info["tris"] * share, size, draws, draws) for share, size in steps]

    def make_set(self, name, places, look, cell):
        info = self.info[name]
        lo, hi = np.array(info["min_cm"]), np.array(info["max_cm"])
        corner = np.array([[(lo, hi)[i >> k & 1][k] for k in range(3)] for i in range(8)])
        turned = [matrix(p) for p in places]
        origin = np.array([at for _, at in turned])
        box = np.array([corner @ m.T + at for m, at in turned])                       # n x 8 x 3
        bounds = np.c_[box.min(1), box.max(1)]
        return {"mesh": name, "cell": cell, "order": tree_order(origin), "bounds": bounds, "all": np.r_[bounds[:, :3].min(0), bounds[:, 3:].max(0)], "turned": turned,
                "centre": (bounds[:, :3] + bounds[:, 3:]) / 2, "radius": np.linalg.norm(bounds[:, 3:] - bounds[:, :3], axis=1) / 2,
                "mesh_radius": float(np.linalg.norm(hi - lo) / 2), "lods": self.lods(name), "cull": look["cull"], "shadow": look["shadow"],
                "tris": info["tris"]}

    def occluders(self):
        """建物・堰・地面の衝突形状。小さい物は遮らないとみなす (実際より少し多めに見積もる)"""
        self.hulls = []
        for s in self.sets:
            if self.meshes.kind_of(s["mesh"]) not in ("building", "ground"):
                continue
            for planes, points in self.shape[s["mesh"]]["hulls"]:
                if np.sort(np.ptp(points, axis=0))[1] < 120.0:
                    continue
                for m, at in s["turned"]:
                    inverse = np.linalg.inv(m)
                    n = planes[:, :3] @ inverse
                    self.hulls.append((n, planes[:, 3] + n @ at, points @ m.T + at))

    def gimmicks(self):
        """仕掛け・敵・手元の道具。部品ごとに 1 描画 x マテリアル"""
        def parts(folder, one):
            path = os.path.join(DATA, folder, one + ".json")
            if not os.path.isfile(path):
                return []
            with open(path, encoding="utf-8") as f:
                return [p["mesh"] for p in json.load(f).get("parts", []) if p.get("mesh") in self.info]

        models = {"Lift": ["LIFT"], "Zipline": ["ZIP"], "Wheel": ["WHEEL"], "Vent": ["VENT"], "Tank": ["TANK"], "Crane": ["CRANE"],
                  "Console": ["CONSOLE"], "Bell": ["BELL"], "Target": ["TARGET"]}
        self.play = []
        for item in self.plan["gimmicks"]:
            kind, props = item["class"], item.get("props", {})
            names = ["GATE" if props.get("great") else "SLUICE"] if kind == "Gate" else models.get(kind, [])
            meshes = [m for one in names for m in parts("gimmicks", one)] or (["SM_AmmoCrate", "SM_AmmoCrate_Lid"] if kind == "AmmoCrate" else [])
            look = {"cull": 0.0, "shadow": True}
            for mesh in meshes:
                if mesh in self.info:
                    self.play.append(self.make_set(mesh, [self.level.expand(item["at"])], look, item.get("name", kind)))
        # 敵 6 体: 1 段階で同時に出る上限 (TWDirector)。近い 2 体は LOD0、残りは LOD1 とみなす
        self.fixed = {"enemies": [0, 0], "hands+guns": [0, 0]}
        for number, enemy in enumerate(("SENTINEL", "DRONE", "SENTINEL", "CRAWLER", "DRONE", "CRAWLER")):
            for mesh in parts("enemies", enemy):
                rows = self.lods(mesh)
                tris, _, draws, shadow = rows[min(number // 2, len(rows) - 1)]
                self.fixed["enemies"][0] += draws + (shadow if number < 2 else 0)
                self.fixed["enemies"][1] += tris * (2 if number < 2 else 1)
        hand = [n for n in self.info if re.fullmatch(r"SM_Hand_[LR](_\w*Grip_T0|_Open)?", n)][:2]
        near = hand + [m for m in self.info if m.startswith("SM_LG2_")] + parts("weapons", "P9") + parts("weapons", "C57")
        for mesh in near:
            tris, _, draws, _ = self.lods(mesh)[0]
            self.fixed["hands+guns"][0] += draws
            self.fixed["hands+guns"][1] += tris
        self.fixed["effects+panels"] = [10, 6000]


# ---------------------------------------------------------------- 見え方
def directions():
    az = np.radians((np.arange(AZ) + 0.5) * 360.0 / AZ - 180.0)
    el = np.radians((np.arange(EL) + 0.5) * 2 * EL_MAX / EL - EL_MAX)
    e, a = np.meshgrid(el, az, indexing="ij")
    return np.stack([np.cos(e) * np.cos(a), np.cos(e) * np.sin(a), np.sin(e)], -1)


RAYS = directions()


def window(points, eye):
    """点の集まりが占める角度の範囲 -> (el の範囲, az の番号)。真上・真下をまたぐときは全周"""
    v = points - eye
    flat = np.hypot(v[:, 0], v[:, 1])
    el = np.degrees(np.arctan2(v[:, 2], flat))
    az = np.degrees(np.arctan2(v[:, 1], v[:, 0]))
    mid = np.degrees(math.atan2(*(v.mean(0)[[1, 0]])))
    off = (az - mid + 180.0) % 360.0 - 180.0
    # 角の間の辺は角より上下にふくらむ。広い物ほど余裕を取る
    grow = 0.02 * np.ptp(off) + 0.5
    e0 = int(max(0, (el.min() - (el.min() > 0) * np.ptp(off) * 0.4 - grow + EL_MAX) * EL / (2 * EL_MAX)))
    e1 = int(min(EL, (el.max() + (el.max() > 0) * np.ptp(off) * 0.4 + grow + EL_MAX) * EL / (2 * EL_MAX) + 1))
    if np.ptp(off) > 175.0 or flat.min() < 1.0:
        return 0, EL, np.arange(AZ)
    a0 = math.floor((mid + off.min() + 180.0) * AZ / 360.0)
    a1 = math.ceil((mid + off.max() + 180.0) * AZ / 360.0)
    return e0, e1, np.arange(a0, a1 + 1) % AZ


def panorama(scene, eye):
    """全方位の深度。衝突形状へ光線を当てる"""
    depth = np.full((EL, AZ), np.inf, "f4")
    order = sorted(scene.hulls, key=lambda h: float(np.min(np.linalg.norm(h[2] - eye, axis=1))))
    for n, d, points in order:
        away = np.linalg.norm(points.mean(0) - eye)
        reach = np.linalg.norm(np.ptp(points, axis=0)) / 2
        if reach < 0.012 * (away - reach):                   # 1.4 度より小さい
            continue
        inside = d - n @ eye
        if inside.min() >= 0:                                # 目が形の中 (狭い足場など)。遮蔽に使わない
            continue
        e0, e1, col = window(points, eye)
        if e1 <= e0:
            continue
        ray = RAYS[e0:e1][:, col]
        slope = ray @ n.T
        with np.errstate(divide="ignore", invalid="ignore"):
            t = inside / slope
        enter = np.where(slope < -1e-9, t, -np.inf).max(-1)
        leave = np.where(slope > 1e-9, t, np.inf).min(-1)
        flat = (np.abs(slope) <= 1e-9) & (inside < 0)
        hit = (enter < leave) & (enter > 0) & ~flat.any(-1)
        part = depth[e0:e1][:, col]
        rows = np.arange(e0, e1)[:, None]
        depth[rows, col] = np.where(hit & (enter < part), enter, part)
    return depth


def box_entry(box, eye, ray):
    with np.errstate(divide="ignore", invalid="ignore"):
        a, b = (box[:3] - eye) / ray, (box[3:] - eye) / ray
    return np.nanmax(np.minimum(a, b), -1), np.nanmin(np.maximum(a, b), -1)


def corners(box):
    return np.array([[box[(0, 3)[i >> k & 1] + k] for k in range(3)] for i in range(8)])


def seen(box, eye, depth, mask):
    """外接箱が 1 か所でも深度より手前に見えるか。mask = 視錐台に入る光線"""
    if np.all(eye > box[:3] - 20.0) and np.all(eye < box[3:] + 20.0):
        return True
    e0, e1, col = window(corners(box), eye)
    if e1 <= e0:
        return False
    look = mask[e0:e1][:, col]
    if not look.any():
        return False
    near, far = box_entry(box, eye, RAYS[e0:e1][:, col])
    return bool(((near <= far) & (far > 0) & (near <= depth[e0:e1][:, col] * 1.002 + 5.0) & look).any())


def frustum(yaw, pitch=0.0):
    """内向きの面の法線 (目を通る 4 枚) と、中に入る光線"""
    half = math.radians(FOV / 2)
    c, s = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    cp, sp = math.cos(math.radians(pitch)), math.sin(math.radians(pitch))
    front, right, up = np.array([c * cp, s * cp, sp]), np.array([-s, c, 0.0]), np.array([-c * sp, -s * sp, cp])
    planes = np.array([front * math.sin(half) + side * math.cos(half) for side in (right, -right, up, -up)])
    return planes, (RAYS @ planes.T > 0).all(-1), (front, right, up)


def in_view(s, eye, planes):
    """1 体ずつの視錐台判定 (外接箱) と見える距離"""
    lo, hi = s["bounds"][:, :3] - eye, s["bounds"][:, 3:] - eye
    far = np.where(planes[:, None, :] > 0, hi[None], lo[None])
    ok = (np.einsum("pnk,pk->pn", far, planes) > 0).all(0)
    away = np.linalg.norm(s["centre"] - eye, axis=1)
    if s["cull"]:
        ok &= away - s["radius"] < s["cull"]
    return ok, away


def pick_lods(s, away):
    """HISM と同じ: 外接球の手前までの距離で LOD を選ぶ"""
    near = np.maximum(away - s["radius"], 1.0)
    size = s["mesh_radius"] / math.tan(math.radians(FOV / 2)) / near
    lod = np.zeros(len(away), int)
    for i, row in enumerate(s["lods"]):
        if i:
            lod[size < row[1]] = i
    return lod


def shadow_volumes(scene, eye, basis):
    """影の区切りごとに、太陽から見た 2 次元の外形 (円で近似) と奥行き"""
    front, right, up = basis
    out = []
    a = np.cross(scene.sun, [0, 0, 1.0])
    a /= np.linalg.norm(a)
    b = np.cross(a, scene.sun)
    t = math.tan(math.radians(FOV / 2))
    for near, far in zip(CASCADES, CASCADES[1:]):
        p = np.array([eye + d * (front + x * t * right + y * t * up) for d in (max(near, 10.0), far) for x in (-1, 1) for y in (-1, 1)])
        flat = np.c_[p @ a, p @ b]
        centre = (flat.min(0) + flat.max(0)) / 2
        out.append((a, b, flat, centre, (p @ scene.sun).min()))
    return out


def outside(points, flat):
    """2 次元の凸な外形 flat から円の中心までの距離 (外側のみ、分離軸で近似)"""
    best = np.full(len(points), -np.inf)
    for angle in np.radians(np.arange(0, 360, 15)):
        n = np.array([math.cos(angle), math.sin(angle)])
        best = np.maximum(best, points @ n - (flat @ n).max())
    return best


def measure(scene, eye, yaw, depth, detail=None):
    planes, mask, basis = frustum(yaw)
    draws = tris = shadow_draws = shadow_tris = parts = 0
    volumes = shadow_volumes(scene, eye, basis)
    for s in scene.sets + scene.play + scene.casters:
        ok, away = in_view(s, eye, planes)
        if s["cell"] == "shadow":
            ok &= False
        add = [0, 0.0, 0, 0.0]
        lods = pick_lods(s, away)
        if ok.any() and seen(s["all"], eye, depth, mask):
            parts += runs(s, ok, lods) * s["lods"][0][2]
            for i in np.unique(lods[ok]):
                row = s["lods"][i]
                add[0] += row[2]
                add[1] += row[0] * int((lods[ok] == i).sum())
        # r.Shadow.RadiusThreshold: 入れ物の外接球が小さく遠ければ影を描かない
        whole = np.linalg.norm(s["all"][3:] - s["all"][:3]) / 2
        if s["shadow"] and whole > RADIUS_THRESHOLD * np.linalg.norm((s["all"][3:] + s["all"][:3]) / 2 - eye):
            for a, b, flat, _, back in volumes:
                spot = np.c_[s["centre"] @ a, s["centre"] @ b]
                cast = (outside(spot, flat) < s["radius"]) & (s["centre"] @ scene.sun + s["radius"] > back)
                if s["cull"]:
                    cast &= away - s["radius"] < s["cull"]
                parts += runs(s, cast, lods) * s["lods"][0][3]
                for i in np.unique(lods[cast]):
                    row = s["lods"][i]
                    add[2] += row[3]
                    add[3] += row[0] * int((lods[cast] == i).sum()) * (1.0 if row[3] else 0.0)
        draws, tris, shadow_draws, shadow_tris = (x + y for x, y in zip((draws, tris, shadow_draws, shadow_tris), add))
        if detail is not None and any(add):
            row = detail.setdefault(s["mesh"], [0, 0, 0, 0])
            for k in range(4):
                row[k] += add[k]
    return draws, tris, shadow_draws, shadow_tris, parts


def eyes(scene):
    """見る位置。床の高さが分からない所は、いちばん近い経路点に立つ"""
    nodes = scene.plan["nav"]
    where, kinds = np.array(nodes["nodes"], float), np.array(nodes["kinds"])
    out = []
    for name, x, y, z, kind in VIEWS:
        spot = np.array([x, y, z if z is not None else 0.0], float)
        if kind is not None:
            pool = where[kinds == scene.level.NODES.index(kind)]
            spot = pool[np.argmin(np.hypot(pool[:, 0] - x, pool[:, 1] - y))]
        out.append((name, spot + [0, 0, 165.0]))
    return out


def main():
    ask = argparse.ArgumentParser()
    ask.add_argument("--view", default="")
    ask.add_argument("--yaw", type=float)
    ask.add_argument("--top", type=int, default=25)
    ask.add_argument("--json")
    ask.add_argument("--by", default="draws", choices=("draws", "tris"))
    args = ask.parse_args()
    clock = time.time()
    scene = Scene()
    fixed = [sum(v[k] for v in scene.fixed.values()) for k in (0, 1)]
    print(f"{len(scene.sets)} instance sets, {len(scene.casters)} shadow sets, {len(scene.play)} gimmick parts, {len(scene.hulls)} occluders, fixed cost {scene.fixed}")
    print(f"{'view':12s} {'yaw':>4s} | {'city':>5s} {'shadow':>6s} {'fixed':>5s} {'DRAWS':>6s} | {'city k':>7s} {'shadow k':>8s} {'fixed k':>7s} {'TRIS k':>7s}")
    rows, total = [], {}
    for name, eye in eyes(scene):
        if args.view and name not in args.view.split(","):
            continue
        depth = panorama(scene, eye)
        best = []
        for yaw in ([args.yaw] if args.yaw is not None else np.arange(YAWS) * 360.0 / YAWS):
            detail = {}
            d, t, sd, st, parts = measure(scene, eye, yaw, depth, detail)
            best.append((name, float(yaw), d, sd, d + sd + fixed[0], t, st, t + st + fixed[1], detail, parts + fixed[0]))
        rows += best
        top = max(best, key=lambda r: r[4])
        mean = np.mean([[r[4], r[7]] for r in best], axis=0)
        most = max(r[7] for r in best)
        print(f"{name:12s} {top[1]:4.0f} | {top[2]:5d} {top[3]:6d} {fixed[0]:5d} {top[4]:6d} | {top[5] / 1e3:7.0f} {top[6] / 1e3:8.0f} {fixed[1] / 1e3:7.0f} "
              f"{top[7] / 1e3:7.0f} | mean {mean[0]:4.0f} / {mean[1] / 1e3:5.0f}k  max tris {most / 1e3:5.0f}k  runs {np.mean([r[9] for r in best]):4.0f} / {max(r[9] for r in best)}", flush=True)
        for mesh, v in top[8].items():
            row = total.setdefault(mesh, [0, 0, 0, 0])
            for k in range(4):
                row[k] += v[k]
    count = len(rows)
    draws, tris = np.array([r[4] for r in rows]), np.array([r[7] for r in rows])
    fine = (draws <= BUDGET[0]) & (tris <= BUDGET[1])
    print(f"all {count} views: draws mean {draws.mean():.0f} p90 {np.percentile(draws, 90):.0f} max {draws.max()}  tris mean {tris.mean() / 1e3:.0f}k "
          f"p90 {np.percentile(tris, 90) / 1e3:.0f}k max {tris.max() / 1e3:.0f}k  within {BUDGET[0]}/{BUDGET[1] // 1000}k: {fine.mean() * 100:.0f} %  "
          f"worst within {WORST[0]}/{WORST[1] // 1000}k: {bool(draws.max() <= WORST[0] and tris.max() <= WORST[1])}")
    places = len({r[0] for r in rows})
    key = (lambda t: -(t[1][0] + t[1][2])) if args.by == "draws" else (lambda t: -(t[1][1] + t[1][3]))
    print(f"\ncost per mesh, mean of the worst direction of {places} views: draws, shadow draws, k tris, k shadow tris")
    for mesh, v in sorted(total.items(), key=key)[:args.top]:
        print(f"  {mesh:24s} {v[0] / places:6.1f} {v[2] / places:6.1f} {v[1] / places / 1e3:7.1f} {v[3] / places / 1e3:7.1f}")
    if args.json:
        with open(args.json, "w", encoding="utf-8") as f:
            json.dump([dict(zip(("view", "yaw", "city_draws", "shadow_draws", "draws", "city_tris", "shadow_tris", "tris"), r[:8])) for r in rows],
                      f, indent=1, default=float)
    print(f"{time.time() - clock:.0f} s")


if __name__ == "__main__":
    main()
