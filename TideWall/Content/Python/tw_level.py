"""レベル L_Hohenwehr の組み立て。SourceAssets/Data/layout.json の通りに置く。

layout.json (UE の cm・度。+X = 大堰、+Y = 右、+Z = 上。向きは真上から見て時計回り):
  instances   {"SM_X": [行, ...]} または {"SM_X": {"at": [行, ...], "collision", "shadow", "cull", "wall", "floor", "slope", "flags"}}
              行 = [x, y, z, yaw] / + [倍率] / + [sx, sy, sz] / + [sx, sy, sz, pitch, roll]
  gimmicks    [{"class": "Lift", "name": "LiftWeir", "at": [x, y, z, yaw], "props": {"stops": [..]}}]
  zones       [{"kind": "Hub", "at": [x, y, z, yaw], "half": [x, y, z]}]
  nav         {"nodes": [[x, y, z, 種別]], "links": [[a, b, 手段]], "hooks": [[x, y, z]] (省くと kit の金具を使う),
               "spawns": [[x, y, z]], "spawn_table": [[段階, 敵, 位置番号]], "respawns": [[x, y, z, yaw]] x5, "objectives": [[x, y, z]] x4}
  player_start [x, y, z, yaw]
  lights      [{"at": [x, y, z], "radius", "intensity", "color"}] (省くと街灯から選ぶ)
種別と手段は名前 ("Street") でも番号でもよい。
"""
import math

import unreal

import tw_common as tw
import tw_materials
import tw_meshes
import tw_textures

# 1 つの入れ物が受け持つ広さ (cm)。細かいほど遮蔽で消える入れ物が増え、粗いほど見えている入れ物 (= 描画回数) が減る。
# Tools/perf_estimate.py で比べると、260 m 四方のこの街では「メッシュごとに 1 つ」が最も軽い (最悪の地点で 460 -> 388 回)。
# HISM は中の 1 体ずつを視錐台・距離・LOD で選ぶので、まとめても画面の外の物は描かれない。FAR = 遊べる範囲の外の遠景
CELLS = {"building": 0.0, "prop": 0.0, "gimmick": 0.0, "ground": 0.0, "helper": 0.0}         # 0 = 分けない
FAR = ("SM_FarHouse", "SM_Weir_Far")
SHADOW_SETS = True             # 近くの影を、姿を描かない写しに落とさせる。実機で建物の影が出ないときは False (見える物が自分で落とす。描画は増える)
CASTERS = (4500.0, 3200.0)     # 近くの影 (CSM) を落とす静物の距離: 建物と背の高い物 / 低い小物。それより遠い影は T_SunDepth が受け持つ
TAG = "TWBuild"                # この印の付いたアクターだけを作り直す。手で足したものは残る
MAX_LIGHTS = 24
FLAGS = {"NoHook": 1, "NoWallRun": 2, "Climb": 4, "Enemy": 8, "Hurt": 16}          # ETWSurfaceFlags
SURFACES = ("Stone", "Plaster", "Wood", "Roof", "Metal", "Water", "Foliage")         # ETWSurface
NODES = ("Street", "Roof", "Gallery", "Perch", "Air")                                # ETWNavKind
LINKS = ("Walk", "Jump", "Climb", "Drop")                                            # ETWNavLink
ENEMIES = ("Drone", "Sentinel", "Crawler", "Lockmaster")                             # ETWEnemy
ZONES = {"Hub": "HUB", "Tower0": "TOWER0", "Tower1": "TOWER1", "Tower2": "TOWER2", "BossArena": "BOSS_ARENA", "Water": "WATER",
         "OutOfWorld": "OUT_OF_WORLD"}

_num, _whole, _flag = float, int, bool


def _points(rows):
    return [tw.vec(p) for p in rows]


# 仕掛けごとに書ける項目: {layout の名前: (値の直し方, UE の名前, C++ の名前)}
GIMMICKS = {
    "Lift": {"stops": (lambda v: [float(x) for x in v], "stops", "Stops"), "speed": (_num, "speed", "Speed"), "wait": (_num, "wait", "Wait")},
    "Zipline": {"points": (_points, "points", "Points")},
    "Wheel": {"degrees_per_second": (_num, "degrees_per_second", "DegreesPerSecond")},
    "Gate": {"great": (_flag, "great", "bGreat"), "open_height": (_num, "open_height", "OpenHeight"),
             "start_open": (_num, "start_open", "StartOpen")},
    "Vent": {"launch_velocity": (tw.vec, "launch_velocity", "LaunchVelocity")},
    "Tank": {},
    "Crane": {"swing_degrees": (_num, "swing_degrees", "SwingDegrees"), "period": (_num, "period", "Period")},
    "Console": {"stage": (_whole, "stage", "Stage")},
    "Bell": {},
    "Target": {"travel": (tw.vec, "travel", "Travel"), "period": (_num, "period", "Period"), "swing": (_flag, "swing", "bSwing")},
    "AmmoCrate": {},
}


# ---------------------------------------------------------------- 計算 (エンジンに触らない)
def expand(row):
    """layout の 1 行 -> (位置, (roll, pitch, yaw), 倍率)"""
    row = [float(v) for v in row]
    if len(row) not in (3, 4, 5, 7, 9):
        raise ValueError(f"bad placement {row}")
    yaw = row[3] if len(row) > 3 else 0.0
    scale = (row[4],) * 3 if len(row) == 5 else tuple(row[4:7]) if len(row) >= 7 else (1.0, 1.0, 1.0)
    pitch, roll = row[7:9] if len(row) == 9 else (0.0, 0.0)
    return row[:3], (roll, pitch, yaw), scale


def carry(placement, point):
    """メッシュ座標の点を世界座標へ。回転は FRotator と同じ向き"""
    at, (roll, pitch, yaw), scale = placement
    sp, cp = math.sin(math.radians(pitch)), math.cos(math.radians(pitch))
    sy, cy = math.sin(math.radians(yaw)), math.cos(math.radians(yaw))
    sr, cr = math.sin(math.radians(roll)), math.cos(math.radians(roll))
    axes = ((cp * cy, cp * sy, sp), (sr * sp * cy - cr * sy, sr * sp * sy + cr * cy, -sr * cp),
            (-(cr * sp * cy + sr * sy), cy * sr - cr * sp * sy, cr * cp))
    local = [p * s for p, s in zip(point, scale)]
    return [at[k] + sum(local[i] * axes[i][k] for i in range(3)) for k in range(3)]


def index_of(names, value, what):
    if isinstance(value, str):
        if value not in names:
            raise ValueError(f"unknown {what} {value!r}")
        return names.index(value)
    if not 0 <= int(value) < len(names):
        raise ValueError(f"{what} {value} is out of range")
    return int(value)


def look_of(name, extra):
    """材質・衝突・影・見える距離。layout の指定が kit より優先"""
    data = tw_meshes.kit().get(name, {})
    info = tw_meshes.manifest(name) or {"size_cm": [0, 0, 0], "collisions": 0, "tris": 0}
    kind, size = tw_meshes.kind_of(name), max(info["size_cm"])
    far = name.startswith(FAR)
    floor = extra.get("floor", data.get("floor", "Stone"))
    house = name.startswith(("SM_House", "SM_Warehouse", "SM_Cathedral", "SM_GuildHall", "SM_MarketHall", "SM_GateHouse", "SM_FarHouse"))
    cull = 0.0
    if kind == "prop":
        cull = 9000.0 if size < 150 else 16000.0 if size < 500 else 26000.0
    wet = name.startswith("SM_Water")
    return {
        "wall": extra.get("wall", data.get("wall", "Stone")), "floor": floor,
        "slope": extra.get("slope", data.get("slope", "Roof" if house else floor)),
        "flags": sum(FLAGS[f] for f in extra.get("flags", data.get("flags", []))),
        # 地面だけは UCX が無くても当たる (形そのものを使う)
        "collision": bool(extra.get("collision", (info["collisions"] > 0 or kind == "ground") and not wet)),
        # 巻いた縄・平らな地面・壁に張り付く蔦は近くの影を落とさない。地面は擁壁や岸壁のある区画だけが落とす
        "shadow": bool(extra.get("shadow", not (far or wet or kind == "helper" or size < 80 or (size < 300 and info["size_cm"][2] < 25)
                                                or (kind == "ground" and info["size_cm"][2] < 500) or name.startswith("SM_Ivy")))),
        "cull": float(extra.get("cull", cull)), "kind": kind, "tris": info["tris"],
        "cell": 0.0 if far else CELLS.get(kind, 12000.0), "caster": CASTERS[0 if info["size_cm"][2] > 200 else 1],
    }


def plan(layout):
    """置くものをすべて決める。ここまではエンジンに触らないので手元で検査できる"""
    r = tw.report()
    known = tw_meshes.sources()
    cells, casters, hooks, lamps, tris = [], [], [], [], 0
    reach = 0.0
    for name, entry in sorted(layout.get("instances", {}).items()):
        extra = entry if isinstance(entry, dict) else {}
        rows = entry["at"] if isinstance(entry, dict) else entry
        if name not in known:
            r.error(f"layout uses {name}, which has no FBX ({len(rows)} instances skipped)")
            continue
        try:
            look = look_of(name, extra)
            places = [expand(row) for row in rows]
        except (ValueError, KeyError) as e:
            r.error(f"{name}: {e}")
            continue
        for key in ("wall", "floor", "slope"):
            if look[key] not in SURFACES:
                r.error(f"{name}: unknown surface {look[key]}")
                look[key] = "Stone"
        groups = {}
        for place in places:
            wide = look["cell"]                              # 0 = 分けない
            groups.setdefault((math.floor(place[0][0] / wide), math.floor(place[0][1] / wide)) if wide else (0, 0), []).append(place)
            reach = max(reach, math.hypot(place[0][0], place[0][1]))
        cells += [{"mesh": name, "cell": c, "places": g, "look": look} for c, g in sorted(groups.items())]
        if look["shadow"]:
            # 「カメラからの距離」が支点までか形までかは公式の説明では決まらない。支点から最も遠い角の分を足せば、どちらでも近くの影は消えない
            info = known[name][1]
            arm = math.sqrt(sum(max(abs(a), abs(b)) ** 2 for a, b in zip(info["min_cm"], info["max_cm"])))
            arm *= max(abs(s) for place in places for s in place[2])
            casters.append({"mesh": name, "places": places, "look": {**look, "caster": look["caster"] + arm}})
        tris += look["tris"] * len(places)
        data = tw_meshes.kit().get(name, {})
        for place in places:
            hooks += [carry(place, h) for h in data.get("hooks", [])]
            if "light" in data:
                lamps.append(carry(place, data["light"]))
    r.count("instances", sum(len(c["places"]) for c in cells))
    r.count("instance triangles (LOD0)", tris)

    gimmicks = []
    for item in layout.get("gimmicks", []):
        table = GIMMICKS.get(item.get("class"))
        if table is None:
            r.error(f"unknown gimmick class {item.get('class')!r}")
            continue
        for key in item.get("props", {}):
            if key not in table:
                r.error(f"{item['class']} {item.get('name', '')}: unknown property {key!r}")
        gimmicks.append(item)
        r.count("gimmick " + item["class"])
    for zone in layout.get("zones", []):
        if zone.get("kind") not in ZONES:
            r.error(f"unknown zone kind {zone.get('kind')!r}")
        r.count("zones")
    for kind in ZONES:
        if not any(z.get("kind") == kind for z in layout.get("zones", [])):
            r.warn(f"no zone of kind {kind}")
    stages = sorted(int(g.get("props", {}).get("stage", 0)) for g in gimmicks if g["class"] == "Console")
    if not {0, 1, 2, 3} <= set(stages):
        r.error(f"the mission needs consoles for stage 0, 1, 2 and 3 (hub), found {stages}")
    names = {g.get("name") for g in gimmicks if g["class"] == "Gate"}
    for need in ("Gate0", "Gate1", "Gate2"):
        if need not in names:
            r.warn(f"no gate named {need}")

    lights = layout.get("lights")
    if lights is None:
        lights = [{"at": p} for p in spread(lamps, MAX_LIGHTS)]
    if len(lights) > MAX_LIGHTS:
        r.warn(f"{len(lights)} lights, only the first {MAX_LIGHTS} are used")
        lights = lights[:MAX_LIGHTS]
    return {"cells": cells, "casters": casters, "gimmicks": gimmicks, "zones": [z for z in layout.get("zones", []) if z.get("kind") in ZONES],
            "nav": plan_nav(layout.get("nav", {}), hooks), "lights": lights, "reach": reach, "start": layout.get("player_start")}


def spread(points, most):
    """互いに離れた点から順に選ぶ。1 か所に灯りが固まらない"""
    if len(points) <= most:
        return points
    chosen = [min(points, key=lambda p: math.hypot(p[0], p[1]))]
    gap = [math.dist(p, chosen[0]) for p in points]
    while len(chosen) < most:
        best = max(range(len(points)), key=gap.__getitem__)
        chosen.append(points[best])
        gap = [min(g, math.dist(p, points[best])) for g, p in zip(gap, points)]
    return chosen


def plan_nav(nav, hooks):
    r = tw.report()
    nodes = nav.get("nodes", [])
    kinds = [index_of(NODES, n[3], "node kind") for n in nodes]
    links = []
    for a, b, via in nav.get("links", []):
        if a == b or not (0 <= a < len(nodes) and 0 <= b < len(nodes)):
            r.error(f"nav link {a}->{b} points nowhere")
            continue
        links += [int(a), int(b), index_of(LINKS, via, "link kind")]
    spawns = nav.get("spawns", [])
    table = []
    for stage, enemy, where in nav.get("spawn_table", []):
        if not 0 <= stage <= 3 or not 0 <= where < len(spawns):
            r.error(f"spawn row [{stage}, {enemy}, {where}] is out of range")
            continue
        table += [int(stage), index_of(ENEMIES, enemy, "enemy"), int(where), 0]
    for stage in range(4):
        if stage not in table[0::4]:
            r.warn(f"no spawn position for stage {stage}")
    for key, need in (("respawns", 5), ("objectives", 4)):
        if len(nav.get(key, [])) != need:
            r.error(f"nav.{key} needs {need} entries, has {len(nav.get(key, []))}")
    # 行き止まりの節点は敵が動けなくなる
    joined = set(links[0::3]) | set(links[1::3])
    if len(joined) < len(nodes):
        r.warn(f"{len(nodes) - len(joined)} nav nodes have no link")
    points = nav.get("hooks")
    if points is None:
        points = hooks
    r.count("nav nodes", len(nodes))
    r.count("nav links", len(links) // 3)
    r.count("hook points", len(points))
    return {"nodes": [n[:3] for n in nodes], "kinds": kinds, "links": links, "hooks": points, "spawns": spawns, "table": table,
            "respawns": nav.get("respawns", []), "objectives": nav.get("objectives", [])}


# ---------------------------------------------------------------- 配置
class Stage:
    """開いているレベルへアクターを置く"""

    def __init__(self):
        self.actors = unreal.get_editor_subsystem(unreal.EditorActorSubsystem)

    def clear(self):
        old = [a for a in self.actors.get_all_level_actors() if TAG in [str(t) for t in a.get_editor_property("tags")]]
        if old:
            self.actors.destroy_actors(old)

    def spawn(self, cls, placement, label, folder):
        at, (roll, pitch, yaw), scale = placement
        actor = self.actors.spawn_actor_from_class(cls, tw.vec(at), unreal.Rotator(roll=roll, pitch=pitch, yaw=yaw))
        if actor is None:
            raise RuntimeError(f"could not spawn {label}")
        actor.set_actor_label(label)
        actor.set_folder_path(folder)
        tw.sp(actor, [TAG], "tags")
        if scale != (1.0, 1.0, 1.0):
            actor.set_actor_scale3d(tw.vec(scale))
        return actor


def own_class(name):
    """C++ のクラス。モジュールが組み上がっていなければここで分かる"""
    cls = unreal.load_class(None, "/Script/TideWall.TW" + name)
    if cls is None:
        raise RuntimeError(f"C++ class ATW{name} is not available, compile the project first")
    return cls


def transforms(places):
    return [unreal.Transform(location=tw.vec(at), rotation=unreal.Rotator(roll=t[0], pitch=t[1], yaw=t[2]), scale=tw.vec(size))
            for at, t, size in places]


def place_casters(stage, casters):
    """影だけを落とす入れ物。姿は描かず、目の近くの物だけが CSM に入る。

    見える入れ物に影も任せると、太陽側に 100 m 並ぶ小物まで毎フレーム影の深度に描かれ、描画回数の半分を占めてしまう。
    """
    cls = own_class("InstanceSet")
    for item in casters:
        name = item["mesh"]
        mesh = tw_meshes.shadow_twin(name)
        if mesh is None:
            continue
        with tw.report().guard("shadow of " + name):
            actor = stage.spawn(cls, expand((0.0, 0.0, 0.0)), "影_" + name[3:], "街/影")
            actor.set_instances(mesh, transforms(item["places"]), False, True, item["look"]["caster"])
            shape = actor.get_component_by_class(unreal.HierarchicalInstancedStaticMeshComponent)
            tw.props(shape, hidden_in_game=True, cast_hidden_shadow=True)
            tw.report().count("shadow sets")


def place_cells(stage, cells, step):
    cls = own_class("InstanceSet")
    folders = {"building": "街/建物", "prop": "街/小物", "ground": "街/地面", "gimmick": "街/据え付け", "helper": "街/水面"}
    surface = {s: getattr(unreal.TWSurface, s.upper()) for s in SURFACES}
    for cell in cells:
        name, look = cell["mesh"], cell["look"]
        step(name)
        mesh = tw_meshes.get(name)
        if mesh is None:
            tw.report().error(f"{name} is not imported, {len(cell['places'])} instances skipped")
            continue
        with tw.report().guard(f"{name} {cell['cell']}"):
            centre = [(c + 0.5) * look["cell"] for c in cell["cell"]] + [0.0]
            folder = "堰" if name.startswith("SM_Weir") else folders.get(look["kind"], "街/その他")
            actor = stage.spawn(cls, expand(centre), f"{name[3:]}_{cell['cell'][0]}_{cell['cell'][1]}", folder)
            tw.props(actor, wall_surface=surface[look["wall"]], floor_surface=surface[look["floor"]], slope_surface=surface[look["slope"]],
                     surface_flags=look["flags"])
            moves = transforms(cell["places"])
            actor.set_instances(mesh, moves, look["collision"], look["shadow"] and not SHADOW_SETS, look["cull"])      # 影はふつう place_casters の入れ物が落とす
            if actor.num_instances() != len(moves):
                tw.report().error(f"{name}: {actor.num_instances()} of {len(moves)} instances were placed")
            tw.report().count("instance sets")


def place_play(stage, scene):
    """仕掛け・区域・経路・開始位置"""
    r = tw.report()
    for number, item in enumerate(scene["gimmicks"]):
        label = item.get("name") or f"{item['class']}{number}"
        with r.guard(label):
            actor = stage.spawn(own_class(item["class"]), expand(item["at"]), label, "仕掛け")
            tw.sp(actor, label, "gimmick_name", "GimmickName")
            for key, value in item.get("props", {}).items():
                if key in GIMMICKS[item["class"]]:
                    turn, *names = GIMMICKS[item["class"]][key]
                    tw.sp(actor, turn(value), *names)
    for number, zone in enumerate(scene["zones"]):
        with r.guard(f"zone {number}"):
            actor = stage.spawn(own_class("Zone"), expand(zone["at"]), f"{zone['kind']}_{number}", "区域")
            tw.sp(actor, getattr(unreal.TWZoneKind, ZONES[zone["kind"]]), "zone_kind", "ZoneKind")
            tw.sp(actor, tw.vec(zone["half"]), "half_size", "HalfSize")
    with r.guard("nav data"):
        nav = scene["nav"]
        actor = stage.spawn(own_class("NavData"), expand((0, 0, 0)), "経路と出現", "進行")
        tw.props(actor, node_positions=_points(nav["nodes"]), node_kinds=nav["kinds"], link_triples=nav["links"], hook_points=_points(nav["hooks"]),
                 spawn_table=nav["table"], spawn_positions=_points(nav["spawns"]), respawn_positions=_points(p[:3] for p in nav["respawns"]),
                 respawn_yaws=[float(p[3]) if len(p) > 3 else 0.0 for p in nav["respawns"]], objectives=_points(nav["objectives"]))
    with r.guard("player start"):
        start = scene["start"] or (scene["nav"]["respawns"] or [None])[0]
        if start is None:
            raise RuntimeError("layout.json has neither player_start nor nav.respawns")
        at, turn, size = expand(start)
        # PlayerStart は胴の中心を指す。足元の値を持ち上げる
        stage.spawn(unreal.PlayerStart, ([at[0], at[1], at[2] + 92.0], turn, size), "開始位置", "進行")


def place_sky(stage, scene):
    r = tw.report()
    sky = tw.sun()
    movable = unreal.ComponentMobility.MOVABLE
    high = [0.0, 0.0, 12000.0]
    ones = (1.0, 1.0, 1.0)
    with r.guard("sun"):
        actor = stage.spawn(unreal.DirectionalLight, (high, tw_materials.sun_rotation(sky["to_sun"]), ones), "太陽", "光")
        light = actor.get_component_by_class(unreal.DirectionalLightComponent)
        light.set_mobility(movable)
        near = tw_materials.NEAR_SHADOW
        red, green, blue = tw_materials.SUN_COLOR
        tw.props(light, intensity=tw_materials.SUN_POWER, light_color=unreal.Color(r=red, g=green, b=blue, a=255), light_source_angle=0.6, cast_shadows=True,
                 cast_dynamic_shadows=True, dynamic_shadow_distance_movable_light=near, dynamic_shadow_distance_stationary_light=near,
                 dynamic_shadow_cascades=3, cascade_distribution_exponent=2.2, cascade_transition_fraction=0.1,
                 shadow_distance_fadeout_fraction=tw_materials.SHADOW_FADE, shadow_bias=0.5, shadow_slope_bias=0.5, enable_light_shaft_bloom=False,
                 enable_light_shaft_occlusion=False, atmosphere_sun_light=False)
    with r.guard("sky light"):
        actor = stage.spawn(unreal.SkyLight, (high, (0.0, 0.0, 0.0), ones), "天空光", "光")
        light = actor.get_component_by_class(unreal.SkyLightComponent)
        light.set_mobility(movable)
        cube = tw_textures.get("T_Sky_IBL")
        low = [tw_materials.GROUND_GLOW * c for c in sky["horizon"]]
        tw.props(light, intensity=tw_materials.SKY_POWER, cubemap_resolution=128, real_time_capture=False, lower_hemisphere_is_black=True,
                 lower_hemisphere_color=tw.color(low))
        if isinstance(cube, unreal.TextureCube):
            tw.props(light, source_type=unreal.SkyLightSourceType.SLS_SPECIFIED_CUBEMAP, cubemap=cube)
        else:
            r.warn("T_Sky_IBL is missing, the sky light captures the scene instead")
            tw.props(light, source_type=unreal.SkyLightSourceType.SLS_CAPTURED_SCENE)
    # 空の球は街と堰の外輪をすべて包む。霧はその手前で止め、空を塗りつぶさせない
    radius = max(90000.0, scene["reach"] * 1.25 + 20000.0)
    with r.guard("sky dome"):
        dome = tw_meshes.get("SM_SkyDome")
        if dome is None:
            raise RuntimeError("SM_SkyDome is missing")
        actor = stage.spawn(unreal.StaticMeshActor, ([0.0, 0.0, 0.0], (0.0, 0.0, 0.0), (radius / 100.0,) * 3), "空", "光")
        shell = actor.get_component_by_class(unreal.StaticMeshComponent)
        shell.set_mobility(movable)
        shell.set_static_mesh(dome)
        shell.set_collision_enabled(unreal.CollisionEnabled.NO_COLLISION)
        tw.props(shell, cast_shadow=False)
    with r.guard("fog"):
        actor = stage.spawn(unreal.ExponentialHeightFog, ([0.0, 0.0, -500.0], (0.0, 0.0, 0.0), ones), "霞", "光")
        fog = actor.get_component_by_class(unreal.ExponentialHeightFogComponent)
        tint = sky["horizon"]
        tw.props(fog, fog_density=0.012, fog_height_falloff=0.05, start_distance=4000.0, fog_max_opacity=0.85, fog_cutoff_distance=radius * 0.92,
                 fog_inscattering_luminance=tw.color([0.62 * c for c in tint]), directional_inscattering_exponent=6.0,
                 directional_inscattering_luminance=tw.color([0.45 * tint[0], 0.34 * tint[1], 0.22 * tint[2]]), enable_volumetric_fog=False)
    with r.guard("post process"):
        actor = stage.spawn(unreal.PostProcessVolume, ([0.0, 0.0, 0.0], (0.0, 0.0, 0.0), ones), "画作り (PC)", "光")
        look = actor.get_editor_property("settings")
        values = dict(auto_exposure_method=unreal.AutoExposureMethod.AEM_MANUAL, auto_exposure_bias=0.0,
                      auto_exposure_apply_physical_camera_exposure=False, bloom_intensity=0.3, vignette_intensity=0.0, motion_blur_amount=0.0,
                      lens_flare_intensity=0.0, ambient_occlusion_intensity=0.0)
        tw.props(look, **{f"override_{k}": True for k in values}, **values)
        tw.props(actor, settings=look, unbound=True)
    # NEAR_SHADOW より奥の日かげは色が 0 (tw_materials の LIT_TAIL) で灯りを受けない。描いても重いだけなので、そこまでで消す
    for number, item in enumerate(scene["lights"]):
        with r.guard(f"light {number}"):
            actor = stage.spawn(unreal.PointLight, expand(item["at"][:3]), f"灯り{number:02d}", "光/灯り")
            lamp = actor.get_component_by_class(unreal.PointLightComponent)
            lamp.set_mobility(movable)
            shade = [int(255 * min(1.0, max(0.0, c))) for c in item.get("color", (1.0, 0.72, 0.42))]
            tw.props(lamp, intensity_units=unreal.LightUnits.CANDELAS, intensity=1.5 * float(item.get("intensity", 6.0)),
                     light_color=unreal.Color(r=shade[0], g=shade[1], b=shade[2], a=255), attenuation_radius=min(600.0, float(item.get("radius", 550.0))),
                     cast_shadows=False, max_draw_distance=tw_materials.NEAR_SHADOW, max_distance_fade_range=0.35 * tw_materials.NEAR_SHADOW)
            r.count("lights")


def world_settings():
    world = unreal.get_editor_subsystem(unreal.UnrealEditorSubsystem).get_editor_world()
    settings = world.get_world_settings()
    tw.props(settings, default_game_mode=own_class("GameMode"), force_no_precomputed_lighting=True)
    tw.sp(settings, -3000.0, "kill_z")


def build():
    r = tw.report()
    layout = tw.read_json("Data", "layout.json")
    if layout is None:
        r.error("SourceAssets/Data/layout.json is missing: the level was not built")
        return
    scene = plan(layout)
    own_class("InstanceSet")                                   # 空のレベルを作る前に確かめる
    levels = unreal.get_editor_subsystem(unreal.LevelEditorSubsystem)
    if tw.EAL.does_asset_exist(tw.MAP):
        levels.save_all_dirty_levels()
        opened = levels.load_level(tw.MAP)
    else:
        opened = levels.new_level(tw.MAP, False)
    if not opened:
        raise RuntimeError(f"could not open {tw.MAP}")
    stage = Stage()
    stage.clear()
    with tw.progress(len(scene["cells"]) + 2, "レベル") as step:
        place_cells(stage, scene["cells"], step)
        if SHADOW_SETS:
            place_casters(stage, scene["casters"])
        step("仕掛け")
        place_play(stage, scene)
        step("光")
        place_sky(stage, scene)
    with r.guard("world settings"):
        world_settings()
    if not levels.save_current_level():
        r.error("the level could not be saved")
