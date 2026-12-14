// Destructible material table. Colours are authored in sRGB hex (THREE.Color stores linear).
// strength = impulse (N·s) needed to knock a static piece loose in one hit (see Pieces.applyImpulseSphere);
// hp = damage budget before the piece breaks; flammable 0..1; brittle = shatters easily (x1.6 damage, ice/glass);
// sound family drives impact/break audio + particle presets. pattern = procedural surface detail id (shader).
import * as THREE from 'three';

/** Procedural surface pattern ids 0..31 (must match the switch in PieceRenderer's shader). */
export const PATTERN = {
  NONE: 0, STONE: 1, BRICK: 2, WOOD: 3, PLANK: 4, THATCH: 5, PLASTER: 6, SLATE: 7,
  ICE: 8, CRYSTAL: 9, LEAVES: 10, EARTH: 11, BONE: 12, IRON: 13,
  // roof coverings: courses along piece x, +z down the slope, +y = weather side (see buildings.js roofAndGables)
  TILE: 14, SHINGLE: 15, REED: 16,
  // per-piece overrides (spawn option `pattern`; a cut / shattered child inherits its parent's): the piece keeps its
  // material (physics, sound, fire), only the drawn surface changes
  BARK: 17,      // on wood: furrowed bark around the piece's pattern Y axis, growth rings on caps and cuts (trunks, logs)
  NEEDLES: 18,   // on leaves: conifer boughs fanning out from the pattern Y axis
  ROCK: 19,      // on stone: natural boulder (bedding seams, lichen, moss on top, damp foot)
  BOARDS: 20,    // on plank / wood boxes: separate boards across the width (seams, nail heads, a tone per board)
  CRATE: 21,     // on plank boxes: framed crate faces (edge boards, inner planks, diagonal brace, corner irons)
  MASONRY: 22,   // on stone: coursed rubble laid around the pattern Y axis (well shafts), mortar joints, capstones on top
  CLOTH: 23,     // on thatch: canvas (soft billows down pattern z, weave, weather stains)
  BARREL: 24,    // on wood hulls around the pattern Y axis: staves and iron hoops, boarded lid
  WHEEL: 25,     // on wood discs (axis = pattern Y through the hull centre, radius 0.43 m): felloe, spokes, hub, iron tyre
  ROPE: 26,      // on thatch: twisted strands along the long axis
  FLUTED: 27,    // on stone: fluted column drum around the pattern Y axis
  // gore G8 (design gore.md 2.12): organic chunk creatures (beasts). MEAT paints cut faces as muscle bundles with fat
  // marbling; ORGAN is smooth, dark and mottled
  MEAT: 28, ORGAN: 29,
};

const DEFS = {
  //          colour     cut colour  kg/m^3  N·s   hp   flam  fric  rest  brittle sound    pattern
  stone:   [0x958f84, 0xb7afa1, 2400, 900, 260, 0.0, 0.85, 0.05, false, 'stone', PATTERN.STONE],
  brick:   [0xa5583b, 0xe0a27f, 1900, 700, 200, 0.0, 0.85, 0.05, false, 'stone', PATTERN.BRICK],
  wood:    [0x76502f, 0xe2bf86, 600, 450, 150, 0.75, 0.7, 0.1, false, 'wood', PATTERN.WOOD],
  plank:   [0x9a6f45, 0xeccf98, 520, 250, 90, 0.9, 0.7, 0.1, false, 'wood', PATTERN.PLANK],
  thatch:  [0xc29b4f, 0xeed99a, 180, 120, 50, 1.0, 0.9, 0.0, false, 'leaf', PATTERN.THATCH],
  plaster: [0xe6d8bd, 0xfbf5e8, 1500, 300, 110, 0.0, 0.8, 0.05, false, 'stone', PATTERN.PLASTER],
  slate:   [0x4c5763, 0x96a3b0, 2700, 500, 120, 0.0, 0.7, 0.05, true, 'stone', PATTERN.SLATE],
  ice:     [0xa9dcf0, 0xf0fcff, 900, 200, 70, 0.0, 0.04, 0.05, true, 'glass', PATTERN.ICE],
  crystal: [0x8f6fd6, 0xeadcff, 2600, 350, 90, 0.0, 0.3, 0.1, true, 'glass', PATTERN.CRYSTAL],
  leaves:  [0x4a8a32, 0x9fd06a, 80, 60, 25, 1.0, 0.9, 0.0, false, 'leaf', PATTERN.LEAVES],
  earth:   [0x6e4b2e, 0x9a7350, 1600, 300, 80, 0.0, 0.95, 0.0, false, 'earth', PATTERN.EARTH],
  bone:    [0xe4d9bd, 0xfff7e2, 1900, 500, 120, 0.0, 0.6, 0.1, true, 'stone', PATTERN.BONE],
  iron:    [0x5a5f66, 0xc4c9d0, 7800, 2500, 600, 0.0, 0.5, 0.05, false, 'stone', PATTERN.IRON],
  // roof coverings (laid as slabs: x along the courses, +z down the slope)
  tile:    [0xb5573a, 0xc98a68, 1900, 500, 120, 0.0, 0.75, 0.05, true, 'stone', PATTERN.TILE],
  shingle: [0x4f5b69, 0x737a80, 2700, 500, 120, 0.0, 0.7, 0.05, true, 'stone', PATTERN.SHINGLE],
  reed:    [0xb7954a, 0xd9c07e, 180, 120, 50, 1.0, 0.9, 0.0, false, 'leaf', PATTERN.REED],
  // gore G8: flesh of organic creatures (hide outside, muscle on cuts) and viscera
  flesh:   [0x8a4a40, 0x7a1c1c, 1050, 300, 90, 0.0, 0.9, 0.02, false, 'earth', PATTERN.MEAT],
  organ:   [0x7a2a28, 0x5a1414, 1040, 150, 50, 0.0, 0.9, 0.02, false, 'earth', PATTERN.ORGAN],
};

/** Per sound family: impact / break audio names, particle presets, colour of chips. */
export const SOUND_FX = {
  stone: { hit: 'stone_hit', brk: 'stone_break', burst: 'stoneChips', hitVol: 1.0 },
  wood: { hit: 'wood_hit', brk: 'wood_break', burst: 'woodSplinters', hitVol: 1.0 },
  glass: { hit: 'stone_hit', brk: 'glass_break', burst: 'glassShards', hitVol: 0.7, pitch: 1.6 },
  earth: { hit: 'stone_hit', brk: 'stone_break', burst: 'dustPuff', hitVol: 0.6, pitch: 0.7 },
  leaf: { hit: null, brk: 'wood_hit', burst: 'leafBurst', hitVol: 0.3, pitch: 1.4 },
};

/** Build the material table (fresh THREE.Color objects; one table per Pieces system). */
export function makeMaterials() {
  const out = {};
  for (const [name, d] of Object.entries(DEFS)) {
    out[name] = {
      name,
      color: new THREE.Color(d[0]),
      cutColor: new THREE.Color(d[1]),
      density: d[2],
      strength: d[3],
      hp: d[4],
      flammable: d[5],
      friction: d[6],
      restitution: d[7],
      brittle: d[8],
      sound: d[9],
      pattern: d[10],
      fx: SOUND_FX[d[9]],
    };
  }
  return out;
}

export const MATERIAL_NAMES = Object.keys(DEFS);
