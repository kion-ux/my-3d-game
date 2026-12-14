// Built-in sandbox presets 用意された編成 (design sandbox.md 2.4.4 table; package SB7). Positions are relative to the
// anchor (arena floor centre, else the player's feet looking toward -Z), so "ahead" is negative z. Actors face along
// -Z at yaw 0 (yaw PI faces the player / +Z); targets, toys and racks face +Z at yaw 0.
// Items marked tier 'desktop' are skipped on the Quest tier (its human-fighter cap is 4); the load toast says so.
const H = Math.PI / 2, PI = Math.PI;

export const BUILTIN_PRESETS = [
  {
    id: 'core:preset.knights_golems', glyph: '騎', name: '騎士三人 対 石兵三体', spectate: true, hold: true, map: null,
    desc: '盾騎士の紅組と石兵の蒼組が向かい合う。観戦して見届けよう',
    items: [
      { e: 'core:actor.knight', x: -8, z: -8, yaw: -H, n: 3, f: 'line', t: 'red' },
      { e: 'core:actor.golem', x: 8, z: -8, yaw: H, n: 3, f: 'line', t: 'blue' },
    ],
  },
  {
    id: 'core:preset.wolfpack', glyph: '狼', name: '狼の群れ', spectate: false, hold: true, map: null,
    desc: '霊狼六頭に囲まれる。背中を取られるな',
    items: [0, 1, 2, 3, 4, 5].map((i) => {
      const a = (i / 6) * 2 * PI;
      // ring of radius 12 around the anchor, every wolf looking at the centre
      return { e: 'core:actor.wolf', x: Math.round(Math.sin(a) * 12 * 100) / 100, z: Math.round(-Math.cos(a) * 12 * 100) / 100, yaw: Math.round((PI - a) * 1000) / 1000, n: 1, t: 'enemy' };
    }),
  },
  {
    id: 'core:preset.twin_mages', glyph: '魔', name: '魔導士ふたり', spectate: false, hold: true, map: null,
    desc: '名のある魔導士ふたりと同時に戦う',
    items: [
      { e: 'core:rival.r2', x: -4, z: -12, yaw: 0, n: 1, t: 'enemy' },
      { e: 'core:rival.r5', x: 4, z: -12, yaw: 0, n: 1, t: 'enemy' },
    ],
  },
  {
    id: 'core:preset.giant', glyph: '巨', name: '巨像と援軍', spectate: false, hold: true, map: null,
    desc: '巨像に挑む。盾兵四人が味方につく',
    items: [
      { e: 'core:actor.colossus', x: 0, z: -16, yaw: 0, n: 1, t: 'enemy' },
      { e: 'core:kit.shieldbearer', x: -3, z: -2, yaw: 0, n: 1, t: 'player' },
      { e: 'core:kit.shieldbearer', x: 3, z: -2, yaw: 0, n: 1, t: 'player' },
      { e: 'core:kit.shieldbearer', x: -5.5, z: -1, yaw: 0, n: 1, t: 'player' },
      { e: 'core:kit.shieldbearer', x: 5.5, z: -1, yaw: 0, n: 1, t: 'player' },
    ],
  },
  {
    id: 'core:preset.redblue', glyph: '紅', name: '紅蒼戦', spectate: true, hold: true, map: null,
    desc: '人間の戦士が紅組と蒼組に分かれて戦う（Questでは二人ずつ）',
    items: [
      { e: 'core:kit.swordsman', x: -8, z: -9, yaw: -H, t: 'red' },
      { e: 'core:kit.gunner', x: -10, z: -6, yaw: -H, t: 'red' },
      { e: 'core:kit.lancer', x: -8, z: -12, yaw: -H, t: 'red', tier: 'desktop' },
      { e: 'core:kit.mage', x: -11, z: -10, yaw: -H, t: 'red', tier: 'desktop' },
      { e: 'core:kit.shieldbearer', x: 8, z: -9, yaw: H, t: 'blue' },
      { e: 'core:kit.thrower', x: 10, z: -6, yaw: H, t: 'blue' },
      { e: 'core:kit.wandmage', x: 8, z: -12, yaw: H, t: 'blue', tier: 'desktop' },
      { e: 'core:kit.berserker', x: 11, z: -10, yaw: H, t: 'blue', tier: 'desktop' },
    ],
  },
  {
    id: 'core:preset.cutting', glyph: '斬', name: '試し斬り一式', spectate: false, hold: true, map: null,
    desc: '巻藁四本・青竹二本・吊り縄の的と刀剣の武器棚',
    items: [
      { e: 'core:tame.mat', x: -2.4, z: -3.5, yaw: 0 },
      { e: 'core:tame.mat', x: -0.8, z: -3.5, yaw: 0 },
      { e: 'core:tame.mat', x: 0.8, z: -3.5, yaw: 0 },
      { e: 'core:tame.mat', x: 2.4, z: -3.5, yaw: 0 },
      { e: 'core:tame.bamboo', x: -1.5, z: -5.5, yaw: 0 },
      { e: 'core:tame.bamboo', x: 1.5, z: -5.5, yaw: 0 },
      { e: 'core:tame.rope', x: 0, z: -7.5, yaw: 0 },
      { e: 'core:rack.blade', x: 3.6, z: -1.2, yaw: -H },
    ],
  },
  {
    id: 'core:preset.demolition', glyph: '爆', name: '積み木と火薬', spectate: false, hold: true, map: null,
    desc: '積み木の塔ふたつ・煉瓦の壁・火薬樽の列・爆ぜ石。派手に壊そう',
    items: [
      { e: 'core:toy.blocks', x: -4, z: -10, yaw: 0 },
      { e: 'core:toy.blocks', x: 4, z: -10, yaw: 0 },
      { e: 'core:toy.wall_brick', x: 0, z: -15, yaw: 0 },
      { e: 'core:exp.row', x: 0, z: -11.5, yaw: 0 },
      { e: 'core:exp.stone', x: 6.5, z: -6, yaw: 0 },
    ],
  },
];

/** Register the built-ins into a PresetStore (idempotent). */
export function registerBuiltinPresets(store) {
  let n = 0;
  for (const p of BUILTIN_PRESETS) if (!store.isBuiltin(p.id) && store.registerBuiltin(p)) n++;
  return n;
}
