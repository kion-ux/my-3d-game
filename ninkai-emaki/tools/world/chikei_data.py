#!/usr/bin/env python3
"""忍びの国のデータ（密度関数・noise_settings・world_preset）を書き出す。形は Java 側(world/chikei)が決め、ここは組み立てだけ。
   python3 tools/world/chikei_data.py"""
import json, os

ROOT = os.path.join(os.path.dirname(__file__), '../../src/main/resources/data')
NOISES = {'shift': 'minecraft:offset', 'continentalness': 'minecraft:continentalness', 'erosion': 'minecraft:erosion', 'ridge': 'minecraft:ridge'}


def write(path, data):
    p = os.path.join(ROOT, path + '.json')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        f.write(json.dumps(data, ensure_ascii=False, indent=1) + '\n')


def op(t, a, b): return {'type': 'minecraft:' + t, 'argument1': a, 'argument2': b}
def one(t, a): return {'type': 'minecraft:' + t, 'argument': a}
def add(a, b): return op('add', a, b)
def mul(a, b): return op('mul', a, b)
def noise(n, xz=1.0, y=1.0): return {'type': 'minecraft:noise', 'noise': 'minecraft:' + n, 'xz_scale': xz, 'y_scale': y}
def clamp(a, lo, hi): return {'type': 'minecraft:clamp', 'input': a, 'min': lo, 'max': hi}
def grad(y0, y1, v0, v1): return {'type': 'minecraft:y_clamped_gradient', 'from_y': y0, 'to_y': y1, 'from_value': v0, 'to_value': v1}
def choice(x, lo, hi, a, b): return {'type': 'minecraft:range_choice', 'input': x, 'min_inclusive': lo, 'max_exclusive': hi, 'when_in_range': a, 'when_out_of_range': b}
def part(name): return {'type': 'ninkai:chikei', 'part': name, **NOISES}
def our(name): return 'ninkai:chikei/' + name
def cave(name): return 'minecraft:overworld/caves/' + name
def climate(n): return {'type': 'minecraft:shifted_noise', 'noise': 'minecraft:' + n, 'shift_x': 'minecraft:shift_x', 'shift_y': 0.0, 'shift_z': 'minecraft:shift_z', 'xz_scale': 0.25, 'y_scale': 0.0}


def slide(x):
    """世界の天井と底で、岩を閉じる"""
    return add(0.1171875, mul(grad(-64, -40, 0.0, 1.0), add(-0.1171875, add(-0.078125, mul(grad(240, 256, 1.0, 0.0), add(0.078125, x))))))


def in_veins(x): return one('interpolated', choice('minecraft:y', -60.0, 51.0, x, 0.0))


for n in ('rock', 'depth', 'factor', 'rough', 'continents', 'erosion', 'ridges'):
    write('ninkai/worldgen/density_function/chikei/' + n, part(n))

body = our('body')
write('ninkai/worldgen/density_function/chikei/body', one('cache_once', add(
    mul(4.0, one('quarter_negative', mul(our('rock'), our('factor')))), mul(our('rough'), 'minecraft:overworld/base_3d_noise'))))

cheese = add(clamp(add(0.27, noise('cave_cheese', 1.0, 2 / 3)), -1.0, 1.0), clamp(add(1.5, mul(-0.64, body)), 0.0, 0.5))
deep = op('max',
          op('min', op('min', add(mul(4.0, one('square', noise('cave_layer', 1.0, 8.0))), cheese), cave('entrances')),
             add(cave('spaghetti_2d'), cave('spaghetti_roughness_function'))),
          choice(cave('pillars'), -1000000.0, 0.03, -1000000.0, cave('pillars')))
rock = choice(body, -1000000.0, 1.5625, op('min', body, mul(5.0, cave('entrances'))), deep)
under = op('min', one('squeeze', mul(0.64, one('interpolated', one('blend_density', slide(rock))))), cave('noodle'))

write('ninkai/worldgen/noise_settings/shinobi_no_kuni', {
    'sea_level': 63, 'disable_mob_generation': False, 'aquifers_enabled': True, 'ore_veins_enabled': True, 'legacy_random_source': False,
    'default_block': {'Name': 'minecraft:stone'}, 'default_fluid': {'Name': 'minecraft:water', 'Properties': {'level': '0'}},
    'noise': {'min_y': -64, 'height': 384, 'size_horizontal': 1, 'size_vertical': 2},
    'noise_router': {
        'barrier': noise('aquifer_barrier', 1.0, 0.5), 'fluid_level_floodedness': noise('aquifer_fluid_level_floodedness', 1.0, 0.67),
        'fluid_level_spread': noise('aquifer_fluid_level_spread', 1.0, 5 / 7), 'lava': noise('aquifer_lava'),
        'temperature': op('min', climate('temperature'), part('cool')), 'vegetation': op('min', add(climate('vegetation'), part('moist')), part('damp')),
        'continents': our('continents'), 'erosion': our('erosion'), 'depth': our('depth'), 'ridges': our('ridges'),
        'initial_density_without_jaggedness': slide(clamp(part('skin'), -64.0, 64.0)),
        'final_density': {'type': 'ninkai:sculpt', 'input': under, 'land': {k: v for k, v in part('rock').items() if k != 'type'}},
        'vein_toggle': in_veins(noise('ore_veininess', 1.5, 1.5)),
        'vein_ridged': add(-0.08, op('max', one('abs', in_veins(noise('ore_vein_a', 4.0, 4.0))), one('abs', in_veins(noise('ore_vein_b', 4.0, 4.0))))),
        'vein_gap': noise('ore_gap')},
    'spawn_target': [{'continentalness': [-0.11, 1.0], 'depth': 0.0, 'erosion': [-1.0, 1.0], 'humidity': [-1.0, 1.0], 'offset': 0.0, 'temperature': [-1.0, 1.0], 'weirdness': w}
                     for w in ([-1.0, -0.16], [0.16, 1.0])],
    'surface_rule': {'type': 'ninkai:shinobi'}})


def dim(t, source, settings): return {'type': t, 'generator': {'type': 'minecraft:noise', 'settings': settings, 'biome_source': source}}


write('ninkai/worldgen/world_preset/shinobi_no_kuni', {'dimensions': {
    'minecraft:overworld': dim('minecraft:overworld', {'type': 'minecraft:multi_noise', 'preset': 'minecraft:overworld'}, 'ninkai:shinobi_no_kuni'),
    'minecraft:the_nether': dim('minecraft:the_nether', {'type': 'minecraft:multi_noise', 'preset': 'minecraft:nether'}, 'minecraft:nether'),
    'minecraft:the_end': dim('minecraft:the_end', {'type': 'minecraft:the_end'}, 'minecraft:end')}})
write('minecraft/tags/worldgen/world_preset/normal', {'values': ['ninkai:shinobi_no_kuni']})

# ふつうの世界で、一本杉と立岩を置いてよい所
write('ninkai/tags/worldgen/biome/landmarks', {'values': ['#minecraft:is_taiga', '#minecraft:is_hill', 'minecraft:meadow', 'minecraft:grove', 'minecraft:cherry_grove']})

# 飾り: 忍びの国の印が無い世界では、一本杉と立岩だけ（設定で切れる）
write('ninkai/worldgen/configured_feature/kazari', {'type': 'ninkai:kazari', 'config': {}})
write('ninkai/worldgen/placed_feature/kazari', {'feature': 'ninkai:kazari', 'placement': []})
write('ninkai/neoforge/biome_modifier/kazari', {'type': 'neoforge:add_features', 'biomes': '#minecraft:is_overworld', 'features': 'ninkai:kazari', 'step': 'vegetal_decoration'})
