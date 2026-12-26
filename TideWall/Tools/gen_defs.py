#!/usr/bin/env python3
"""部品 JSON と調整値の表から Source/TideWall/Generated/TWDefs.cpp を書き出す

  python3 Tools/gen_defs.py            書き出して、見つかった物の一覧を表示する
  python3 Tools/gen_defs.py --check    書き出さずに一覧だけ。今の出力と違えば終了コード 1

読む場所: SourceAssets/Data/weapons, enemies, gimmicks, gear (と Data 直下の LG2*.json)
JSON がまだ無い物は警告を出して飛ばす。揃ってから何度でもやり直せる。標準ライブラリだけで動く。
手触りの数値 (威力・反動・敵の性格) は JSON ではなく、この下の表で直す。
"""
import argparse
import json
import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "SourceAssets" / "Data"
OUT = ROOT / "Source" / "TideWall" / "Generated" / "TWDefs.cpp"

# ================================================================ 銃の調整値 (FTWGunConfig のメンバー名のまま)
GUNS = {
    "P9": dict(Action="Striker", Capacity=17, Rpm=480, CycleTime=0.065, ActionTravel=3.9, LockPos=3.6,
               Damage=34, WeakMul=2.2, Pellets=1, Spread=0.15, FalloffStart=2500, FalloffEnd=7000, FalloffMin=0.45, Impulse=220,
               KickBack=1.6, KickPitch=5.5, KickYaw=1.2, KickRoll=1.0, TwoHandMul=0.42, Recover=16),
    "C57": dict(Action="Gas", Capacity=30, bHasAuto=True, Rpm=720, CycleTime=0.060, ActionTravel=9.2, LockPos=8.6,
                Damage=27, WeakMul=2.0, Pellets=1, Spread=0.22, FalloffStart=4000, FalloffEnd=12000, FalloffMin=0.55, Impulse=200,
                KickBack=1.1, KickPitch=1.9, KickYaw=0.7, KickRoll=0.6, TwoHandMul=0.38, Recover=20),
    "S12": dict(Action="Pump", Capacity=6, Rpm=240, ActionTravel=8.6, LockPos=8.6,
                Damage=14, WeakMul=1.5, Pellets=9, Spread=2.6, FalloffStart=900, FalloffEnd=3200, FalloffMin=0.2, Range=9000, Impulse=140,
                KickBack=3.4, KickPitch=9.5, KickYaw=1.8, KickRoll=1.6, TwoHandMul=0.5, Recover=11),
    "R44": dict(Action="Revolver", Capacity=6, Rpm=300,
                Damage=110, WeakMul=2.5, Pellets=1, Spread=0.1, FalloffStart=3500, FalloffEnd=9000, FalloffMin=0.55, Impulse=520,
                KickBack=2.4, KickPitch=11.0, KickYaw=1.8, KickRoll=1.8, TwoHandMul=0.5, Recover=11),
    # 近未来の 2 丁。H5 は曲がる弾 + 無薬莢、L8 は溜めて撃ち 4 体まで抜ける (距離で弱らない)
    "H5": dict(Action="Striker", Capacity=40, bHasAuto=True, Rpm=1080, CycleTime=0.044, ActionTravel=3.2, LockPos=3.0,
               Damage=13, WeakMul=1.8, Pellets=1, Spread=0.55, FalloffStart=3000, FalloffEnd=8000, FalloffMin=0.5, Impulse=90,
               SmartAngle=5.0, SmartRange=4500, bCaseless=True,
               KickBack=0.55, KickPitch=1.05, KickYaw=0.65, KickRoll=0.5, TwoHandMul=0.4, Recover=24),
    "L8": dict(Action="Gas", Capacity=6, Rpm=110, CycleTime=0.20, ActionTravel=7.0, LockPos=6.6,
               Damage=210, WeakMul=2.0, Pellets=1, Spread=0.02, FalloffStart=20000, FalloffEnd=20001, FalloffMin=1.0, Impulse=900,
               ChargeTime=0.38, Pierce=4, PierceMul=0.75,
               KickBack=5.2, KickPitch=12.5, KickYaw=1.4, KickRoll=2.2, TwoHandMul=0.62, Recover=8),
}
GUN_EXTRA = {
    "P9": dict(SpareRounds=119, FireSound="S_P9_Fire", BackSound="S_SlideBack", ForwardSound="S_SlideFwd", FireVolume=0.9, MuzzleScale=0.8),
    "C57": dict(SpareRounds=180, FireSound="S_C57_Fire", BackSound="S_BoltBack", ForwardSound="S_BoltFwd", FireVolume=0.95, MuzzleScale=1.0),
    "S12": dict(SpareRounds=36, FireSound="S_S12_Fire", BackSound="S_PumpBack", ForwardSound="S_PumpFwd", FireVolume=1.0, MuzzleScale=1.6),
    "R44": dict(SpareRounds=36, FireSound="S_R44_Fire", BackSound="", ForwardSound="", FireVolume=1.0, MuzzleScale=1.35),
    "H5": dict(SpareRounds=240, FireSound="S_H5_Fire", BackSound="S_SlideBack", ForwardSound="S_SlideFwd", FireVolume=0.75, MuzzleScale=0.55),
    "L8": dict(SpareRounds=36, FireSound="S_L8_Fire", BackSound="S_BoltBack", ForwardSound="S_BoltFwd", FireVolume=1.0, MuzzleScale=1.5),
}
# JSON に書かれていないときの弾・薬莢・弾倉 (MagMesh, RoundMesh, CaseMesh)
AMMO = {
    "P9": ("SM_P9_Mag", "SM_Round_9mm", "SM_Case_9mm"),
    "C57": ("SM_C57_Mag", "SM_Round_556", "SM_Case_556"),
    "S12": ("", "SM_Shell_12g", "SM_Shell_12g_Spent"),
    "R44": ("SM_R44_Loader", "SM_Round_44", "SM_Case_44"),
    "H5": ("SM_H5_Mag", "SM_Round_47", ""),                       # 薬莢は無い
    "L8": ("SM_L8_Mag", "SM_L8_Slug", "SM_L8_SlugSpent"),
}
BLADES = {"K1": dict(BladeDamage=95), "K2": dict(BladeDamage=70), "T1": dict(BladeDamage=120)}
# V4 は Fuse 秒で浮き、PullTime 秒のあいだ PullRadius 内を引き寄せてから潰れる
GRENADES = {"G3": dict(BlastDamage=180, BlastRadius=620, Fuse=2.6), "V4": dict(BlastDamage=85, BlastRadius=350, Fuse=1.1, PullRadius=700, PullTime=1.6)}

# C++ 側が名前で探す部品。作り手の付けた別名はここで寄せる
PART_ALIAS = {
    "P9": {"SlideStop": ("Slide_Stop", "SlideCatch"), "MagRelease": ("MagCatch", "Mag_Release")},
    "C57": {"BoltCarrier": ("Carrier", "Bolt_Carrier"), "Bolt": ("BoltHead", "Bolt_Head"), "ChargingHandle": ("Charging", "ChargeHandle", "Charging_Handle", "Handle"),
            "MagRelease": ("MagCatch", "Mag_Release", "MagButton"), "BoltCatch": ("BoltStop", "Bolt_Catch", "BoltRelease"),
            "DustCover": ("Dust_Cover", "EjectionCover", "Dust"), "Selector": ("SelectorLever", "FireSelector")},
    "LG2_R": {"Tube": ("TubeSlide",)},
    "LG2_L": {"Tube": ("TubeSlide",)},
    "S12": {"Pump": ("Forend", "ForeEnd", "Fore_End", "Slide"), "Bolt": ("BoltCarrier",), "Lifter": ("Carrier", "ShellLifter", "Elevator")},
}
POINT_ALIAS = {"magwell": ("load_port", "loading_port", "load", "gate", "loading_gate", "tube_mouth", "port"),
               "magwell_dir": ("load_dir", "loading_dir", "gate_dir", "port_dir"), "rack": ("charging_handle", "handle"), "support": ("pump", "forend")}
# 部品の可動範囲の上書き (回転弾倉は累積角で回す)
MOTION_OVERRIDE = {("R44", "Cylinder"): (0.0, 360.0)}
NEEDED_POINTS = {
    "Striker": ("muzzle", "eject", "eject_dir", "support", "rack", "magwell", "magwell_dir", "chamber", "mag_top", "mag_bottom"),
    "Gas": ("muzzle", "eject", "eject_dir", "support", "rack", "magwell", "magwell_dir", "chamber", "mag_top", "mag_bottom"),
    "Pump": ("muzzle", "eject", "eject_dir", "support", "magwell", "magwell_dir", "chamber"),
    "Revolver": ("muzzle", "support", "chamber0", "chamber5", "ejector_tip", "mag_knob"),
    "Blade": ("tip", "blade_dir", "edge_dir"),
    "Grenade": ("pin_ring", "pin_dir", "up", "vent"),
}
NEEDED_PARTS = {"P9": ("Slide", "Trigger", "SlideStop"), "C57": ("BoltCarrier", "ChargingHandle", "Trigger", "Selector", "BoltCatch"), "S12": ("Pump", "Trigger"),
                "R44": ("Crane", "Cylinder", "Ejector", "Hammer", "Trigger"), "G3": ("Pin", "Lever"), "V4": ("Pin", "Lever", "Glow"), "T1": ("Glow",),
                "H5": ("Slide", "Trigger", "SlideStop", "Glow"), "L8": ("BoltCarrier", "ChargingHandle", "Trigger", "BoltCatch", "Glow")}

# ================================================================ 敵の調整値 (FTWBrainConfig のメンバー名のまま)
ENEMIES = {
    "DRONE": dict(kind="Drone", ja="見張り番", Health=60, BoltDamage=8, brain=dict(
        Sight=7000, AlertTime=0.65, KeepNear=700, KeepFar=1900, AimTime=0.6, BurstCount=2, BurstGap=0.18, Cooldown=1.5, LungeRange=1100, LungeTime=0.8,
        BoltSpeed=3400, AimError=2.4, Speed=700, HoverHeight=420)),
    "SENTINEL": dict(kind="Sentinel", ja="歩哨番", Health=187, BoltDamage=10, brain=dict(
        Sight=7500, AlertTime=0.8, KeepNear=900, KeepFar=2600, AimTime=0.8, BurstCount=3, BurstGap=0.16, Cooldown=1.9,
        BoltSpeed=3400, AimError=1.9, Speed=330)),
    "CRAWLER": dict(kind="Crawler", ja="這い番", Health=90, BoltDamage=0, brain=dict(
        Sight=4800, AlertTime=0.5, KeepNear=0, KeepFar=500, AimTime=0.4, Cooldown=1.2, LungeRange=750, LungeTime=0.55, Speed=650)),
    "LOCKMASTER": dict(kind="Lockmaster", ja="水門番", Health=4800, BoltDamage=12, brain=dict(
        Sight=20000, AlertTime=1.6, KeepNear=1200, KeepFar=6000, AimTime=1.2, BurstCount=6, BurstGap=0.2, Cooldown=2.4,
        BoltSpeed=3000, AimError=2.0, Speed=260)),
}
MODELS = ("LG2_R", "LG2_L", "LIFT", "WHEEL", "GATE", "SLUICE", "VENT", "TANK", "CRANE", "CONSOLE", "BELL", "TARGET", "TARGET_SWING", "ZIP")

WARN = []


def warn(*a):
    WARN.append(" ".join(str(x) for x in a))


# ================================================================ C++ の書き方
def num(v):
    v = round(float(v), 5) + 0.0
    if not math.isfinite(v):
        raise ValueError("数値ではない値")
    s = f"{v:.5f}".rstrip("0")
    return "0.0" if s in ("-0.", "0.") else s + ("0" if s.endswith(".") else "")


def vec(p):
    return "FVector({}, {}, {})".format(*(num(x) for x in p))


def txt(s):
    return 'TEXT("{}")'.format(str(s or "").replace("\\", "\\\\").replace('"', '\\"'))


def ident(s):
    return re.sub(r"\W", "_", s)


def is_vec(v):
    return isinstance(v, (list, tuple)) and len(v) == 3 and all(isinstance(x, (int, float)) and not isinstance(x, bool) for x in v)


AXES = {"x": (1, 0, 0), "y": (0, 1, 0), "z": (0, 0, 1), "-x": (-1, 0, 0), "-y": (0, -1, 0), "-z": (0, 0, -1)}


# ================================================================ JSON → 模型
def read_motion(part, where):
    """{type, axis, min, max} と、敵の {axis, limits} の両方を受け付ける"""
    m = part.get("motion")
    axis = part.get("axis")
    limits = part.get("limits")
    if isinstance(m, dict):
        kind = "Rotate" if str(m.get("type", "")).lower().startswith("rot") else "Translate"
        axis, lo, hi = m.get("axis", (1, 0, 0)), m.get("min", 0) or 0, m.get("max", 0) or 0
        if kind == "Rotate" and "max" in m and m["max"] is None:    # 上限なし = 何周でも回る
            hi = 360
    elif axis is not None and limits is not None and not part.get("ik"):
        kind, lo, hi = "Rotate", limits[0], limits[1]
    else:
        return "None", (1, 0, 0), 0, 0
    if isinstance(axis, str):
        axis = AXES.get(axis.lower().replace("+", ""), (1, 0, 0))
    size = math.sqrt(sum(x * x for x in axis)) if is_vec(axis) else 0
    if size < 1e-6:
        warn(where, "軸が不正:", axis)
        return "None", (1, 0, 0), 0, 0
    return kind, tuple(x / size for x in axis), lo, hi


def read_model(js, mid, weapon=False):
    parts = []
    raw = [p for p in js.get("parts", []) if isinstance(p, dict) and p.get("name")]
    have = {p["name"] for p in raw}
    rename = {}
    for want, others in PART_ALIAS.get(mid, {}).items():
        for o in others:
            if want not in have and want not in rename.values() and o in have:
                rename[o] = want
                warn(mid, f"部品 {o} を {want} として扱う")
    # 親が必ず子より前に来る順に並べ替える
    todo, done, order = list(raw), set(), []
    while todo:
        ready = [p for p in todo if not p.get("parent") or p["parent"] in done or p["parent"] not in have]
        if not ready:
            warn(mid, "親子関係が輪になっている:", [p["name"] for p in todo])
            ready = todo
        for p in ready:
            if p.get("parent") and p["parent"] not in have:
                warn(mid, f"部品 {p['name']} の親 {p['parent']} が無い → 根に付ける")
            order.append(p)
            done.add(p["name"])
        todo = [p for p in todo if p["name"] not in done]
    index = {p["name"]: i for i, p in enumerate(order)}
    for p in order:
        name = rename.get(p["name"], p["name"])
        kind, axis, lo, hi = read_motion(p, f"{mid}.{name}")
        lo, hi = MOTION_OVERRIDE.get((mid, name), (lo, hi))
        attach = p.get("attach") if is_vec(p.get("attach")) else (0, 0, 0)
        parts.append(dict(name=name, mesh=p.get("mesh") or "", parent=index.get(p.get("parent"), -1), attach=attach, kind=kind, axis=axis, lo=lo, hi=hi,
                          lock=(p["motion"].get("lock") if isinstance(p.get("motion"), dict) else None)))
        if p.get("mesh"):
            MESHES.setdefault(p["mesh"], []).append(mid)

    points = {}
    for name, v in (js.get("points") or {}).items():
        if is_vec(v):
            points[name] = v
        elif isinstance(v, dict) and is_vec(v.get("center")):          # 表示板など: 中心・法線・上
            points[name] = v["center"]
            for key, tail in (("normal", "_dir"), ("up", "_up")):
                if is_vec(v.get(key)):
                    points[name + tail] = v[key]
        elif isinstance(v, (list, tuple)) and v and all(is_vec(x) for x in v):
            stem = name[:-1] if name.endswith("s") else name
            for i, x in enumerate(v):
                points[f"{stem}{i}"] = x
    for name, v in (js.get("points_local") or {}).items():
        if isinstance(v, dict) and is_vec(v.get("p")):
            points[name + "_local"] = v["p"]          # 部品 v["part"] の空間
            OWNERS.setdefault(mid, {})[name] = v.get("part")
    for i, leg in enumerate(js.get("legs") or []):
        points[f"leg_{i}_len"] = (leg.get("upper", 0), leg.get("lower", 0), leg.get("sole", 0))
        if is_vec(leg.get("pole")):
            points[f"leg_{i}_pole"] = leg["pole"]
    if weapon:
        for want, others in POINT_ALIAS.items():
            for o in others:
                if want not in points and o in points:
                    points[want] = points[o]
                    warn(mid, f"点 {o} を {want} として扱う")

    weak = []
    for w in js.get("weakpoints") or []:
        if w.get("part") not in index:
            warn(mid, "弱点の部品が無い:", w.get("part"))
            continue
        weak.append((index[w["part"]], w.get("center", (0, 0, 0)), w.get("radius", 5)))
    return dict(id=mid, ja=js.get("display_ja") or mid, parts=parts, points=points, weak=weak)


MESHES, OWNERS = {}, {}


def mirror(js):
    """右手用の定義から左手用を作る (y を反転)"""
    out = json.loads(json.dumps(js))

    def name(s):
        return re.sub(r"_R$", "_L", s) if isinstance(s, str) else s
    for p in out.get("parts", []):
        p["mesh"] = name(p.get("mesh"))
        if is_vec(p.get("attach")):
            p["attach"][1] *= -1
        m = p.get("motion")
        if isinstance(m, dict) and is_vec(m.get("axis")):
            x, y, z = m["axis"]
            m["axis"] = [-x, y, -z] if str(m.get("type", "")).lower().startswith("rot") else [x, -y, z]
    for v in (out.get("points") or {}).values():
        if is_vec(v):
            v[1] *= -1
    return out


# ================================================================ 書き出し
def emit_model(m, target):
    L = []
    L.append(f"\t\tFTWModelDef& M = {target};")
    L.append(f"\t\tM.Id = {txt(m['id'])};")
    L.append(f"\t\tM.DisplayJa = {txt(m['ja'])};")
    for p in m["parts"]:
        L.append("\t\tTWDefs_Part(M, {}, {}, {}, {}, ETWMotion::{}, {}, {}, {});".format(
            txt(p["name"]), txt(p["mesh"]), p["parent"] if p["parent"] >= 0 else "INDEX_NONE", vec(p["attach"]), p["kind"], vec(p["axis"]), num(p["lo"]), num(p["hi"])))
    for n, v in m["points"].items():
        L.append(f"\t\tTWDefs_Point(M, {txt(n)}, {vec(v)});")
    for part, c, r in m["weak"]:
        L.append(f"\t\tTWDefs_Weak(M, {part}, {vec(c)}, {num(r)});")
    return L


def member(target, name, value):
    if isinstance(value, bool):
        return f"\t\t{target}.{name} = {'true' if value else 'false'};"
    if name in ("Capacity", "Pellets", "Pierce", "BurstCount", "SpareRounds"):
        return f"\t\t{target}.{name} = {int(value)};"
    if name == "Action":
        return f"\t\t{target}.{name} = ETWAction::{value};"
    if name.endswith("Sound"):
        return f"\t\t{target}.{name} = {txt(value)};"
    if name in ("FireVolume", "MuzzleScale"):
        return f"\t\t{target}.{name} = {num(value)}f;"
    return f"\t\t{target}.{name} = {num(value)};"


def emit_weapon(wid, js):
    m = read_model(js, wid, True)
    pts = m["points"]
    head, tail = [], []
    if wid in GUNS:
        cfg = dict(GUNS[wid])
        kind = cfg["Action"]
        mag = js.get("mag") or {}
        rounds = [r for r in (mag.get("rounds") or []) if is_vec(r)]
        # 行程と止め位置は模型の寸法に従う
        driver = {"Striker": "Slide", "Gas": "BoltCarrier", "Pump": "Pump"}.get(kind)
        for p in m["parts"]:
            if p["name"] == driver and p["hi"] > 0.5:
                if abs(cfg["ActionTravel"] - p["hi"]) > 0.05:
                    warn(wid, f"行程を模型に合わせた {cfg['ActionTravel']} -> {p['hi']}")
                ratio = cfg["LockPos"] / cfg["ActionTravel"]
                cfg["ActionTravel"] = p["hi"]
                cfg["LockPos"] = min(p["hi"] * ratio, p["hi"])
        for p in m["parts"]:
            if p["name"] == driver and p["lock"]:
                cfg["LockPos"] = p["lock"]
        if mag.get("capacity") and mag["capacity"] != cfg["Capacity"]:
            warn(wid, f"装弾数が JSON ({mag['capacity']}) と調整表 ({cfg['Capacity']}) で違う。調整表を使う")
        dmesh = AMMO[wid]
        rnd = js.get("round") or {}
        mag_mesh = mag.get("mesh") or dmesh[0]
        round_mesh = mag.get("round_mesh") or rnd.get("mesh") or dmesh[1]
        case_mesh = mag.get("case_mesh") or rnd.get("case_mesh") or dmesh[2]
        for x in (mag_mesh, round_mesh, case_mesh):
            if x:
                MESHES.setdefault(x, []).append(wid)
        seat = mag.get("seat") if is_vec(mag.get("seat")) else (0, 0, 0)
        if kind in ("Striker", "Gas"):
            d = pts.get("magwell_dir", (0.309, 0, 0.951))
            top = mag.get("top") if is_vec(mag.get("top")) else (rounds[0] if rounds else tuple(x * 5.5 for x in d))
            bottom = mag.get("bottom") if is_vec(mag.get("bottom")) else tuple(t - x * 11.0 for t, x in zip(top, d))
            pts["mag_top"], pts["mag_bottom"] = top, bottom
            if "magwell" not in pts:
                pts["magwell"] = tuple(s + t - x * 10.0 for s, t, x in zip(seat, top, d))
                warn(wid, "magwell が無いので弾倉の寸法から決めた")
            f = mag.get("follower") or {}
            if is_vec(f.get("attach")) and is_vec(f.get("axis")):
                pts["follower"] = f["attach"]
                pts["follower_travel"] = tuple(x * float(f.get("max", 0)) for x in f["axis"])
                if f.get("mesh") and f["mesh"] != f"SM_{wid}_Follower":
                    warn(wid, f"フォロワーのメッシュ名は SM_{wid}_Follower を期待: {f['mesh']}")
        if is_vec(mag.get("knob")):
            pts["mag_knob"] = mag["knob"]
        for k, v in cfg.items():
            tail.append(member("D.Gun", k, v))
        for k, v in GUN_EXTRA[wid].items():
            tail.append(member("D", k, v))
        tail += [f"\t\tD.MagMesh = {txt(mag_mesh)};", f"\t\tD.RoundMesh = {txt(round_mesh)};", f"\t\tD.CaseMesh = {txt(case_mesh)};", f"\t\tD.MagSeat = {vec(seat)};"]
        tail += [f"\t\tD.MagRounds.Add({vec(r)});" for r in rounds]
        enum = "Gun"
    elif wid in BLADES:
        kind, enum = "Blade", "Knife"
        tail += [member("D", k, v) for k, v in BLADES[wid].items()]
        edge = (js.get("points") or {}).get("edge") or []
        for i in range(len(edge)):
            pts.pop(f"edge{i}", None)
        tail += [f"\t\tD.Edge.Add({vec(e)});" for e in edge if is_vec(e)]
        sheath = js.get("sheath") or {}
        for k, n in (("belt", "belt"), ("belt_dir", "belt_dir")):   # 鞘の金具と、背中に当たる向き
            if is_vec(sheath.get(k)):
                pts[n] = sheath[k]
        if sheath.get("mesh"):
            MESHES.setdefault(sheath["mesh"], []).append(wid)
        if len(edge) < 2:
            warn(wid, "刃の折れ線 points.edge が無い")
    else:
        kind, enum = "Grenade", "Grenade"
        tail += [member("D", k, v) for k, v in GRENADES[wid].items()]
    for n in NEEDED_POINTS[kind]:
        if n not in pts:
            warn(wid, f"点 {n} が無い (C++ の既定値で動く)")
    names = {p["name"] for p in m["parts"]}
    for n in NEEDED_PARTS.get(wid, ()):
        if n not in names:
            warn(wid, f"部品 {n} が無い (動きが見えない)")
    head.append(f"\tFTWWeaponDef TWDefs_Weapon_{ident(wid)}()\n\t{{\n\t\tFTWWeaponDef D;")
    head.append(f"\t\tD.Kind = ETWItemKind::{enum};")
    return "\n".join(head + emit_model(m, "D.Model") + tail + ["\t\treturn D;", "\t}"]), m


def emit_enemy(eid, js):
    t = ENEMIES[eid]
    m = read_model(js or {}, eid)
    if not js:
        m["ja"] = t["ja"]
    L = [f"\tFTWEnemyDef TWDefs_Enemy_{ident(eid)}()\n\t{{\n\t\tFTWEnemyDef D;"] + emit_model(m, "D.Model")
    L.append(f"\t\tD.Brain.Kind = ETWEnemy::{t['kind']};")
    L += [member("D.Brain", k, v) for k, v in t["brain"].items()]
    L += [f"\t\tD.Health = {num(t['Health'])};", f"\t\tD.BoltDamage = {num(t['BoltDamage'])};", "\t\treturn D;", "\t}"]
    return "\n".join(L), m


def emit_simple(mid, js):
    m = read_model(js, mid)
    return "\n".join([f"\tFTWModelDef TWDefs_Model_{ident(mid)}()\n\t{{\n\t\tFTWModelDef D;"] + emit_model(m, "D") + ["\t\treturn D;", "\t}"]), m


HEADER = '''// 自動生成: Tools/gen_defs.py が SourceAssets/Data の JSON と調整表から書き出す。手で直さず、スクリプトを直して作り直す
#include "Systems/TWModelDef.h"

namespace
{
	void TWDefs_Part(FTWModelDef& M, const TCHAR* Name, const TCHAR* Mesh, int32 Parent, const FVector& Attach, ETWMotion Motion, const FVector& Axis, double Min, double Max)
	{
		FTWPartDef P;
		P.Name = Name;
		P.Mesh = Mesh;
		P.Parent = Parent;
		P.Attach = Attach;
		P.Motion = Motion;
		P.Axis = Axis;
		P.Min = Min;
		P.Max = Max;
		M.Parts.Add(P);
	}

	void TWDefs_Point(FTWModelDef& M, const TCHAR* Name, const FVector& P)
	{
		FTWPointDef Point;
		Point.Name = Name;
		Point.P = P;
		M.Points.Add(Point);
	}
'''
WEAK = '''
	void TWDefs_Weak(FTWModelDef& M, int32 Part, const FVector& Center, double Radius)
	{
		FTWWeakDef W;
		W.Part = Part;
		W.Center = Center;
		W.Radius = Radius;
		M.Weak.Add(W);
	}
'''


def finder(ret, func, prefix, ids):
    L = [f"const {ret}* {func}(const FName& Id)", "{"]
    if not ids:
        L += ["\tstatic_cast<void>(Id);"]
    for i in ids:
        n = ident(i)
        L += [f"\tstatic const FName Name_{n}({txt(i)});", f"\tif (Id == Name_{n})", "\t{", f"\t\tstatic const {ret} Def_{n} = {prefix}{n}();", f"\t\treturn &Def_{n};", "\t}"]
    return "\n".join(L + ["\treturn nullptr;", "}"])


def load_all():
    found = {}
    files = []
    for d in ("weapons", "enemies", "gimmicks", "gear", "gauntlet", "player", "rig"):
        files += sorted((DATA / d).glob("*.json"))
    files += sorted(DATA.glob("LG2*.json"))
    for f in files:
        try:
            js = json.loads(f.read_text(encoding="utf-8"))
        except (OSError, ValueError) as e:                 # 書きかけのファイル
            warn(f.name, "が読めない:", e)
            continue
        if isinstance(js, dict) and isinstance(js.get("sides"), dict):  # 1 ファイルに左右の定義がある物 (LG2)
            for side, one in js["sides"].items():
                found[f"{js.get('id') or f.stem}_{side}".upper()] = (dict(one, display_ja=js.get("display_ja")), f)
        elif isinstance(js, dict) and js.get("parts"):
            found[str(js.get("id") or f.stem).upper()] = (js, f)
    if "LG2" in found:                                      # 1 つの定義から左右を作る
        js, f = found.pop("LG2")
        found.setdefault("LG2_R", (js, f))
    if "LG2_R" in found and "LG2_L" not in found:
        js, f = found["LG2_R"]
        found["LG2_L"] = (mirror(js), f)
        warn("LG2_L", "は右手用を鏡写しにした")
    return found


def main():
    ap = argparse.ArgumentParser(description="JSON から TWDefs.cpp を作る")
    ap.add_argument("--check", action="store_true", help="書き出さない")
    a = ap.parse_args()
    found = load_all()
    blocks, rows = [], []

    def row(kind, i, m, f):
        rows.append((kind, i, "OK" if m else "無し", len(m["parts"]) if m else 0, len(m["points"]) if m else 0, len(m["weak"]) if m else 0, f.relative_to(ROOT).as_posix() if f else "-"))

    weapons = []
    for w in list(GUNS) + list(BLADES) + list(GRENADES):
        js, f = found.pop(w, (None, None))
        m = None
        if js:
            code, m = emit_weapon(w, js)
            blocks.append(code)
            weapons.append(w)
        row("武器", w, m, f)
    for e in ENEMIES:
        js, f = found.pop(e, (None, None))
        code, m = emit_enemy(e, js)                         # 模型が無くても体力と性格は渡す
        blocks.append(code)
        row("敵", e, m if js else None, f)
    models = []
    for i in list(MODELS) + sorted(k for k in found if k not in MODELS):
        js, f = found.get(i, (None, None))
        m = None
        if js:
            code, m = emit_simple(i, js)
            blocks.append(code)
            models.append(i)
        row("模型", i, m, f)

    enemy = ["const FTWEnemyDef* TWFindEnemy(ETWEnemy Kind)", "{"]
    enemy += ["\tswitch (Kind)", "\t{"]
    for e, t in ENEMIES.items():
        enemy += [f"\tcase ETWEnemy::{t['kind']}:", "\t{", f"\t\tstatic const FTWEnemyDef Def_{e} = TWDefs_Enemy_{e}();", f"\t\treturn &Def_{e};", "\t}"]
    enemy += ["\t}", "\treturn nullptr;", "}"]
    body = "\n\n".join(blocks)
    text = HEADER + (WEAK if "TWDefs_Weak(" in body else "") + "\n" + body + "\n}\n\n" + finder("FTWWeaponDef", "TWFindWeapon", "TWDefs_Weapon_", weapons) \
        + "\n\n" + "\n".join(enemy) + "\n\n" + finder("FTWModelDef", "TWFindModel", "TWDefs_Model_", models) + "\n"

    print(f"{'種類':<4} {'ID':<13} {'状態':<4} 部品  点 弱点  ファイル")
    for r in rows:
        print(f"{r[0]:<4} {r[1]:<14} {r[2]:<4} {r[3]:>4} {r[4]:>3} {r[5]:>4}  {r[6]}")
    made = {p.stem for p in (ROOT / "SourceAssets" / "Meshes").rglob("*.fbx")}
    lost = sorted(m for m in MESHES if m not in made)
    if lost:
        print("まだ書き出されていないメッシュ:", ", ".join(f"{m} ({'/'.join(sorted(set(MESHES[m])))})" for m in lost))
    for w in WARN:
        print("警告:", w)

    same = OUT.exists() and OUT.read_text(encoding="utf-8-sig") == text
    if a.check:
        print("出力は最新です" if same else "出力が古い: python3 Tools/gen_defs.py を実行してください")
        return 0 if same else 1
    if same:
        print("変更なし:", OUT.relative_to(ROOT))
        return 0
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(text, encoding="utf-8-sig", newline="\n")
    print("書き出し:", OUT.relative_to(ROOT), f"{len(text.splitlines())} 行")
    return 0


if __name__ == "__main__":
    sys.exit(main())
