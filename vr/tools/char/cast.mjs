// The cast of MAGIA FRACTA: 8 rival mages + 1 generic apprentice. ORIGINAL characters (names, looks and attire are
// made for this game; no likeness to real people or existing fictional characters).
// shape: see tools/char/shape.mjs (MakeHuman macro parameters + catalog slider ids).
// outfit: see tailorOutfit() in tools/char/garments.mjs. palette / motif / emblem: tools/char/texpaint.js.

const HAIR = { black: '#3a332f', darkBrown: '#5c4030', brown: '#7c5a3c', auburn: '#9a4f2c', red: '#a8442a', blond: '#d8b780', grey: '#a8a8a4', white: '#efede6', ink: '#262a3a' };

export const CAST = [
  {
    id: 'apprentice', name: '見習い魔導士', title: '学院の新入り', gender: 'male', age: 19, build: 'average',
    shape: { gender: 0.9, age: 0.47, muscle: 0.45, weight: 0.42, height: 0.53, proportions: 0.75, caucasian: 0.8, asian: 0.2,
      modifiers: { 'head/head-oval': 0.4, 'nose/nose-scale-horiz': -0.2, 'chin/chin-width': -0.2, 'cheek/cheek-volume': 0.15, 'eyes/eye-scale': 0.15 } },
    skin: 'young_caucasian_male2', eyes: 'brown', brows: 'eyebrow003', lashes: 'eyelashes01', hair: 'short02', hairTint: HAIR.brown, browTint: '#6a5038',
    outfit: { robe: { hem: 0.2, flare: 0.16, margin: 0.022, waist: 0.6, pleats: 0.018, pleatFreq: [6, 11] }, sleeves: { cuff: 0.045, upper: 0.03, drop: 0.012, length: 0.93 },
      collar: 'cowl', belt: 'leather', bootTop: 0.36 },
    palette: { robe: '#4a5a78', layer: '#39465e', cowl: '#39465e', trim: '#b9a36a', trim2: '#e9dcae', leather: '#5a3d28', metal: '#b89a50', accent: '#7fb0d8', trouser: '#3a3530', lining: '#2c3446' },
    motif: 'bar', emblem: 0,
  },
  {
    id: 'verna', name: '灰燼のヴェルナ', title: '灰と炎の導師', gender: 'female', age: 44, build: 'slim',
    shape: { gender: 0.04, age: 0.69, muscle: 0.42, weight: 0.38, height: 0.57, proportions: 0.8, caucasian: 1, breastSize: 0.45,
      modifiers: { 'head/head-diamond': 0.5, 'cheek/cheek-bones': 0.6, 'nose/nose-hump': 0.25, 'nose/nose-scale-horiz': -0.3, 'chin/chin-prominent': 0.3, 'mouth/mouth-scale-horiz': 0.2, 'eyebrows/eyebrows-angle': 0.4, 'eyes/eye-corner1': 0.3 } },
    skin: 'middleage_caucasian_female', eyes: 'green', brows: 'eyebrow007', lashes: 'eyelashes03', hair: 'bob02', hairTint: HAIR.auburn, browTint: '#6e3a22',
    outfit: { robe: { hem: 0.1, flare: 0.2, margin: 0.02, waist: 0.9, pleats: 0.026, pleatFreq: [7, 12] }, sleeves: { cuff: 0.07, upper: 0.028, drop: 0.02, length: 0.97 },
      collar: 'high', mantle: { zig: 4 }, belt: 'sash', bootTop: 0.3 },
    palette: { robe: '#6e1f22', layer: '#2a2224', cowl: '#2a2224', trim: '#c7933a', trim2: '#f0d68a', leather: '#2b2020', metal: '#c9a04a', accent: '#d9622a', trouser: '#2a2224', lining: '#3a1214' },
    motif: 'zig', emblem: 2,
  },
  {
    id: 'iska', name: '蒼氷のイスカ', title: '凍てつく湖の巫女', gender: 'female', age: 23, build: 'petite',
    shape: { gender: 0.02, age: 0.5, muscle: 0.4, weight: 0.36, height: 0.44, proportions: 0.85, asian: 1, breastSize: 0.4,
      modifiers: { 'head/head-oval': 0.5, 'head/head-round': 0.3, 'nose/nose-scale-horiz': -0.15, 'mouth/mouth-scale-horiz': -0.25, 'chin/chin-width': -0.35, 'eyes/eye-scale': 0.2, 'mouth/mouth-lowerlip-volume': 0.3 } },
    skin: 'young_asian_female', eyes: 'darkbrown', brows: 'eyebrow001', lashes: 'eyelashes04', hair: 'long01', hairTint: HAIR.ink, browTint: '#30303a',
    outfit: { robe: { hem: 0.12, flare: 0.2, margin: 0.018, waist: 0.85, pleats: 0.03, pleatFreq: [8, 13] }, sleeves: { cuff: 0.08, upper: 0.026, drop: 0.022, length: 0.97 },
      collar: 'band', tabard: { width: 0.62, yBottom: 0.5 }, belt: 'sash', bootTop: 0.3 },
    palette: { robe: '#dfe7ee', layer: '#3f6f9e', cowl: '#3f6f9e', trim: '#8fb8d8', trim2: '#f4fbff', leather: '#6f7884', metal: '#c8d2dc', accent: '#2f5f92', trouser: '#aab6c2', lining: '#9fb2c4' },
    motif: 'wave', emblem: 1,
  },
  {
    id: 'dorgan', name: '雷鳴のドルガン', title: '嵐を呼ぶ戦魔導士', gender: 'male', age: 41, build: 'muscular',
    shape: { gender: 1, age: 0.66, muscle: 0.86, weight: 0.66, height: 0.64, proportions: 0.7, african: 1,
      modifiers: { 'head/head-square': 0.5, 'chin/chin-width': 0.5, 'chin/chin-bones': 0.4, 'nose/nose-scale-horiz': 0.25, 'neck/neck-scale-horiz': 0.5, 'torso/torso-vshape': 0.5, 'eyebrows/eyebrows-trans:down|up': -0.4 } },
    skin: 'middleage_african_male', eyes: 'blackbrown', brows: 'eyebrow009', lashes: 'eyelashes01', hair: 'short04', hairTint: HAIR.black, browTint: '#2a2420',
    outfit: { robe: { hem: 0.3, flare: 0.14, margin: 0.024, waist: 0.4, pleats: 0.014, pleatFreq: [5, 9] }, sleeves: { cuff: 0.03, upper: 0.034, drop: 0.006, length: 0.9 },
      collar: 'band', coat: { gap: 0.42, yBottom: 0.42, extra: 0.016 }, belt: 'leather', bootTop: 0.42 },
    palette: { robe: '#3b2f55', layer: '#57407c', cowl: '#2c2340', trim: '#d0a640', trim2: '#fbe9a8', leather: '#3d2c22', metal: '#d4ad4e', accent: '#f0d060', trouser: '#2a2433', lining: '#241c36' },
    motif: 'diamond', emblem: 1,
  },
  {
    id: 'riefe', name: '翠嵐のリーフェ', title: '風読みの遊撃手', gender: 'female', age: 27, build: 'athletic',
    shape: { gender: 0.06, age: 0.52, muscle: 0.68, weight: 0.42, height: 0.51, proportions: 0.85, african: 0.85, caucasian: 0.15, breastSize: 0.4,
      modifiers: { 'head/head-oval': 0.3, 'cheek/cheek-bones': 0.4, 'mouth/mouth-lowerlip-volume': 0.3, 'mouth/mouth-upperlip-volume': 0.2, 'chin/chin-prominent': 0.15, 'eyes/eye-corner1': 0.2 } },
    skin: 'young_african_female', eyes: 'brownlight', brows: 'eyebrow005', lashes: 'eyelashes02', hair: 'afro01', hairTint: HAIR.black, browTint: '#2a2420',
    outfit: { robe: { hem: 0.52, flare: 0.12, margin: 0.018, waist: 0.9, pleats: 0.016, pleatFreq: [6, 10] }, sleeves: { cuff: 0.024, upper: 0.024, drop: 0.004, length: 0.62 },
      collar: 'cowl', belt: 'leather', bootTop: 0.44 },
    palette: { robe: '#3f6b4a', layer: '#2f4f3a', cowl: '#c9b58a', trim: '#c9b58a', trim2: '#f1e6c4', leather: '#6a4a2e', metal: '#a8905a', accent: '#8fd08a', trouser: '#4a3f33', lining: '#27402e' },
    motif: 'leaf', emblem: 0,
  },
  {
    id: 'bardo', name: '岩鎚のバルド', title: '大地を鍛える古老', gender: 'male', age: 68, build: 'stocky',
    shape: { gender: 1, age: 0.88, muscle: 0.62, weight: 0.82, height: 0.36, proportions: 0.6, caucasian: 1,
      modifiers: { 'head/head-round': 0.5, 'head/head-fat': 0.4, 'nose/nose-scale-horiz': 0.4, 'nose/nose-volume': 0.5, 'chin/chin-width': 0.4, 'cheek/cheek-volume': 0.4, 'stomach/stomach-tone': -0.5, 'neck/neck-scale-horiz': 0.4, 'eyebrows/eyebrows-trans:down|up': -0.3 } },
    skin: 'old_caucasian_male', eyes: 'grey', brows: 'eyebrow010', lashes: 'eyelashes01', hair: 'short04', hairTint: HAIR.grey, browTint: '#8a8a86',
    outfit: { robe: { hem: 0.26, flare: 0.14, margin: 0.024, waist: 0.3, pleats: 0.014, pleatFreq: [5, 8] }, sleeves: { cuff: 0.04, upper: 0.034, drop: 0.01, length: 0.88 },
      collar: 'band', mantle: { zig: 0, yBottom: null }, belt: 'leather', bootTop: 0.38 },
    palette: { robe: '#7a5a34', layer: '#4d3a26', cowl: '#4d3a26', trim: '#c58a3a', trim2: '#f0cf8a', leather: '#3f2c1c', metal: '#9a8a70', accent: '#e0a040', trouser: '#3a3026', lining: '#4a3520' },
    motif: 'bar', emblem: 1,
  },
  {
    id: 'shera', name: '月影のシェラ', title: '星を数える大賢女', gender: 'female', age: 71, build: 'thin',
    shape: { gender: 0.03, age: 0.9, muscle: 0.35, weight: 0.3, height: 0.44, proportions: 0.7, caucasian: 1, breastSize: 0.35,
      modifiers: { 'head/head-triangular': 0.4, 'cheek/cheek-bones': 0.5, 'nose/nose-hump': 0.4, 'nose/nose-point': 0.3, 'chin/chin-prominent': 0.35, 'mouth/mouth-scale-horiz': -0.2, 'eyes/eye-bag': 0.4 } },
    skin: 'old_caucasian_female', eyes: 'ice', brows: 'eyebrow006', lashes: 'eyelashes02', hair: 'short03', hairTint: HAIR.white, browTint: '#b9b9b4',
    outfit: { robe: { hem: 0.08, flare: 0.2, margin: 0.02, waist: 0.7, pleats: 0.03, pleatFreq: [8, 13] }, sleeves: { cuff: 0.085, upper: 0.028, drop: 0.024, length: 0.97 },
      collar: 'high', cape: { width: 1.25, yBottom: 0.32 }, belt: 'sash', bootTop: 0.3 },
    palette: { robe: '#1f2b52', layer: '#27336a', cowl: '#27336a', trim: '#b9c2d6', trim2: '#f2f6ff', leather: '#22263a', metal: '#cfd6e6', accent: '#8ea0d8', trouser: '#1c2238', lining: '#141a34' },
    motif: 'star', emblem: 2,
  },
  {
    id: 'kai', name: '黎明のカイ', title: '光を束ねる若き俊英', gender: 'male', age: 22, build: 'slim',
    shape: { gender: 0.95, age: 0.5, muscle: 0.5, weight: 0.36, height: 0.56, proportions: 0.85, asian: 1,
      modifiers: { 'head/head-invertedtriangular': 0.4, 'chin/chin-width': -0.3, 'nose/nose-scale-horiz': -0.15, 'cheek/cheek-bones': 0.3, 'eyebrows/eyebrows-angle': 0.3, 'mouth/mouth-scale-horiz': -0.1 } },
    skin: 'young_asian_male', eyes: 'darkbrown', brows: 'eyebrow002', lashes: 'eyelashes01', hair: 'short01', hairTint: HAIR.black, browTint: '#2a2420',
    outfit: { robe: { hem: 0.34, flare: 0.13, margin: 0.02, waist: 0.75, pleats: 0.014, pleatFreq: [6, 10] }, sleeves: { cuff: 0.05, upper: 0.028, drop: 0.014, length: 0.95 },
      collar: 'high', tabard: { width: 0.55, yBottom: 0.62 }, belt: 'leather', bootTop: 0.44 },
    palette: { robe: '#e9e2cf', layer: '#b23a2e', cowl: '#b23a2e', trim: '#d2a23c', trim2: '#fff0b8', leather: '#5a3a26', metal: '#dcb658', accent: '#f6d37a', trouser: '#3d3a40', lining: '#b9ad90' },
    motif: 'diamond', emblem: 0,
  },
  {
    id: 'orm', name: '虚空のオルム', title: '境界を覗く隠者', gender: 'male', age: 52, build: 'gaunt',
    shape: { gender: 1, age: 0.74, muscle: 0.36, weight: 0.2, height: 0.67, proportions: 0.6, caucasian: 0.7, asian: 0.3,
      modifiers: { 'head/head-rectangular': 0.5, 'cheek/cheek-bones': 0.6, 'cheek/cheek-volume': -0.6, 'nose/nose-hump': 0.5, 'nose/nose-scale-vert': 0.3, 'chin/chin-prominent': 0.3, 'chin/chin-height': 0.3, 'eyes/eye-bag': 0.3, 'eyebrows/eyebrows-trans:down|up': -0.5 } },
    skin: 'middleage_caucasian_male', eyes: 'lightblue', brows: 'eyebrow011', lashes: 'eyelashes01', hair: null, hairTint: HAIR.black, browTint: '#3a332f',
    outfit: { robe: { hem: 0.09, flare: 0.17, margin: 0.022, waist: 0.5, pleats: 0.024, pleatFreq: [7, 11] }, sleeves: { cuff: 0.075, upper: 0.03, drop: 0.02, length: 0.97 },
      collar: 'cowl', mantle: { zig: 0 }, belt: 'leather', bootTop: 0.3 },
    palette: { robe: '#1d1f24', layer: '#123c40', cowl: '#123c40', trim: '#2f8f8a', trim2: '#8fe6dc', leather: '#17191c', metal: '#6f8f8c', accent: '#35d0c0', trouser: '#17191c', lining: '#0c2a2c' },
    motif: 'wave', emblem: 2,
  },
];

/** Order of the presets in the manifest: the 8 duel rivals by ladder position (r1..r8), then the generic apprentice. */
export const ORDER = ['kai', 'iska', 'riefe', 'bardo', 'dorgan', 'orm', 'verna', 'shera', 'apprentice'];
