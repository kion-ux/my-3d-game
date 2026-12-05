// Pure game-flow data and maths for the modes (no three.js / DOM imports: unit-testable in Node).
//  - PvE difficulty table, wave plans (waves 1–5 + boss, and a budget-based endless generator)
//  - PvE score / par / rank
//  - fallback duel ladder (used only while src/actors/rivals.js is not available)

export const clamp01 = (v) => (v < 0 ? 0 : v > 1 ? 1 : v);

/** PvE difficulties. count = enemy count scale, level = hp/damage scale passed to actors.spawn, ai = 0..1 AI skill. */
export const DIFFICULTIES = {
  easy: { id: 'easy', label: '易', name: 'やさしい', count: 0.75, level: 0.8, ai: 0.25, eliteBonus: -1, scoreMult: 0.8, lives: 3 },
  normal: { id: 'normal', label: '普', name: 'ふつう', count: 1, level: 1, ai: 0.5, eliteBonus: 0, scoreMult: 1, lives: 3 },
  hard: { id: 'hard', label: '難', name: 'むずかしい', count: 1.3, level: 1.25, ai: 0.75, eliteBonus: 1, scoreMult: 1.4, lives: 3 },
  extreme: { id: 'extreme', label: '極', name: 'きわみ', count: 1.6, level: 1.6, ai: 1, eliteBonus: 2, scoreMult: 2, lives: 3 },
};
export const DIFFICULTY_ORDER = ['easy', 'normal', 'hard', 'extreme'];
/** Accepts ids, Japanese labels and 0..3 indices. */
export function difficultyOf(v) {
  if (v === undefined || v === null || v === '') return null;
  if (DIFFICULTIES[v]) return DIFFICULTIES[v];
  for (const id of DIFFICULTY_ORDER) if (DIFFICULTIES[id].label === v) return DIFFICULTIES[id];
  const n = Number(v);
  if (Number.isInteger(n) && DIFFICULTY_ORDER[n]) return DIFFICULTIES[DIFFICULTY_ORDER[n]];
  return null;
}

/** Enemy facts used for banners, par scores and type fallbacks (when a type is not registered yet). */
export const ENEMY_INFO = {
  golem: { name: '石兵', hp: 60, cost: 1, fallback: null },
  wisp: { name: '火霊', hp: 30, cost: 1, fallback: 'golem' },
  bomber: { name: '爆ぜ蟲', hp: 25, cost: 1, fallback: 'golem' },
  archer: { name: '石弓兵', hp: 45, cost: 1.5, fallback: 'wisp' },
  shaman: { name: '祈祷師', hp: 40, cost: 2, fallback: 'wisp' },
  knight: { name: '盾騎士', hp: 110, cost: 2.5, fallback: 'golem' },
  brute: { name: '岩投げ', hp: 160, cost: 3.5, fallback: 'golem' },
  colossus: { name: '巨像ガルム', hp: 1200, cost: 30, fallback: 'brute', boss: true },
  serpent: { name: '天蛇ヴァルナ', hp: 1200, cost: 30, fallback: 'colossus', boss: true },
};
export const ELITES = ['burning', 'freezing', 'shocking', 'armored', 'splitting'];
export const ELITE_INFO = {
  burning: { name: '炎纏い', color: 0xff7a2a },
  freezing: { name: '氷纏い', color: 0x8fe3ff },
  shocking: { name: '雷纏い', color: 0xc9b8ff },
  armored: { name: '鋼体', color: 0xd8d8e8 },
  splitting: { name: '分裂', color: 0x9ad07a },
};

/** Base (普) composition. Waves 1–5 escalate, wave 6 is the boss. elites = elite count at 普 (from wave 3). */
export const BASE_WAVES = [
  { groups: [['golem', 4]], elites: 0, sky: 'day' },
  { groups: [['golem', 4], ['wisp', 3]], elites: 0, sky: 'day' },
  { groups: [['golem', 4], ['archer', 2], ['bomber', 3]], elites: 1, sky: 'dusk' },
  { groups: [['brute', 1], ['knight', 2], ['golem', 3], ['wisp', 3], ['shaman', 1]], elites: 1, sky: 'dusk' },
  { groups: [['brute', 2], ['knight', 2], ['archer', 3], ['bomber', 4], ['wisp', 2], ['shaman', 1]], elites: 2, sky: 'ember' },
  { boss: 'colossus', groups: [], elites: 0, sky: 'storm' },
];
export const PVE_WAVES = BASE_WAVES.length;

function addElites(entries, n, rand) {
  const pool = entries.filter((e) => !e.boss);
  for (let k = 0; k < n && pool.length; k++) {
    const e = pool.splice(Math.floor(rand() * pool.length) % pool.length, 1)[0];
    e.elite = ELITES[Math.floor(rand() * ELITES.length) % ELITES.length];
  }
}

/**
 * Plan wave n (1-based) of the standard 6-wave battle.
 * @returns {{ index, boss: string|null, sky, entries: {type, elite, level, boss?}[] }}
 */
export function planWave(n, difficulty = 'normal', rand = Math.random) {
  const d = difficultyOf(difficulty) || DIFFICULTIES.normal;
  const base = BASE_WAVES[Math.max(1, Math.min(BASE_WAVES.length, n)) - 1];
  const entries = [];
  if (base.boss) entries.push({ type: base.boss, elite: null, level: d.level, boss: true });
  for (const [type, count] of base.groups) {
    const c = Math.max(1, Math.round(count * d.count));
    for (let i = 0; i < c; i++) entries.push({ type, elite: null, level: d.level });
  }
  if (!base.boss && n >= 3) addElites(entries, Math.max(0, base.elites + d.eliteBonus), rand);
  return { index: n, boss: base.boss || null, sky: base.sky, entries };
}

/** Endless generator (challenge modes): a point budget that grows with n, new types unlock over time. */
export function planEndlessWave(n, difficulty = 'normal', rand = Math.random) {
  const d = difficultyOf(difficulty) || DIFFICULTIES.normal;
  const unlock = [['golem', 1], ['wisp', 2], ['bomber', 3], ['archer', 3], ['knight', 4], ['shaman', 5], ['brute', 5]];
  const pool = unlock.filter(([, w]) => n >= w).map(([t]) => t);
  let budget = (5 + 2.2 * n) * d.count;
  const entries = [];
  const level = d.level * (1 + Math.max(0, n - 6) * 0.06);
  let guard = 0;
  while (budget > 0.5 && entries.length < 26 && guard++ < 200) {
    const type = pool[Math.floor(rand() * pool.length) % pool.length];
    const cost = ENEMY_INFO[type].cost;
    if (cost > budget + 0.5 && entries.length) { if (budget < 1) break; continue; }
    budget -= cost;
    entries.push({ type, elite: null, level });
  }
  if (n >= 3) addElites(entries, Math.max(0, Math.floor(n / 3) + d.eliteBonus), rand);
  const sky = ['day', 'dusk', 'ember', 'night', 'storm'][Math.min(4, Math.floor((n - 1) / 3))];
  return { index: n, boss: null, sky, entries };
}

/** "石兵 ×4 ・ 火霊 ×3" */
export function describeWave(plan) {
  const counts = new Map();
  for (const e of plan.entries) counts.set(e.type, (counts.get(e.type) || 0) + 1);
  const parts = [];
  for (const [type, c] of counts) parts.push(`${ENEMY_INFO[type]?.name || type} ×${c}`);
  const elites = plan.entries.filter((e) => e.elite).length;
  if (elites) parts.push(`精鋭 ×${elites}`);
  return parts.join(' ・ ');
}

// ------------------------------------------------------------------------------------------ score / rank
export const PAR_TIME = 900;          // seconds: the time bonus reaches 0 here
export const TIME_BONUS_MAX = 3000;

/** Score = damage dealt + kills×100 + remaining lives×500 + time bonus (victory only), × difficulty multiplier. */
export function pveScore({ damage = 0, kills = 0, lives = 0, time = 0, victory = false, difficulty = 'normal' } = {}) {
  const d = difficultyOf(difficulty) || DIFFICULTIES.normal;
  const damagePts = Math.max(0, Math.round(damage));
  const killPts = Math.max(0, kills) * 100;
  const lifePts = Math.max(0, lives) * 500;
  const timePts = victory ? Math.round(clamp01((PAR_TIME - time) / PAR_TIME) * TIME_BONUS_MAX) : 0;
  const base = damagePts + killPts + lifePts + timePts;
  return { damagePts, killPts, lifePts, timePts, base, mult: d.scoreMult, total: Math.round(base * d.scoreMult) };
}

/** Best possible base score for the standard battle on a difficulty (flawless and instant). */
export function pvePar(difficulty = 'normal') {
  const d = difficultyOf(difficulty) || DIFFICULTIES.normal;
  let hp = 0, kills = 0;
  for (let n = 1; n <= BASE_WAVES.length; n++) {
    for (const e of planWave(n, d.id, () => 0).entries) { hp += (ENEMY_INFO[e.type]?.hp || 60) * e.level; kills++; }
  }
  return Math.round(hp + kills * 100 + d.lives * 500 + TIME_BONUS_MAX);
}

/** Rank from the score ratio (base score / par). S and A need a victory; any victory is at least B. */
export function rankFor(ratio, victory) {
  if (victory && ratio >= 0.88) return 'S';
  if (victory && ratio >= 0.76) return 'A';
  if (victory || ratio >= 0.5) return 'B';
  return 'C';
}
export const RANK_VALUE = { C: 1, B: 2, A: 3, S: 4 };

export function formatTime(sec) {
  const s = Math.max(0, Math.floor(sec));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}
export const formatNum = (n) => Math.round(n).toLocaleString('en-US');

// ------------------------------------------------------------------------------------------ duel ladder
/** Fallback ladder (original names). The real one comes from src/actors/rivals.js when it exists. */
export const FALLBACK_RIVALS = [
  { id: 'r1', name: 'ルカ', title: '灯火の見習い', color: '#ffb35a', difficulty: 0.1 },
  { id: 'r2', name: 'セツ', title: '霜織り', color: '#8fe3ff', difficulty: 0.22 },
  { id: 'r3', name: 'ハヤテ', title: '風渡り', color: '#d8f5e6', difficulty: 0.35 },
  { id: 'r4', name: 'ゴウ', title: '岩守', color: '#d0a060', difficulty: 0.48 },
  { id: 'r5', name: 'シデン', title: '雷走り', color: '#c9b8ff', difficulty: 0.6 },
  { id: 'r6', name: 'ヨミ', title: '虚ろ目', color: '#8a6bff', difficulty: 0.72 },
  { id: 'r7', name: 'アカネ', title: '断弧の剣士', color: '#ff3b4e', difficulty: 0.86 },
  { id: 'r8', name: 'オルド', title: '大魔導', color: '#ffe9a8', difficulty: 1 },
];

/** Find a ladder (array of {id, name, ...}) among the exports of a rivals data module. */
export function ladderFromModule(mod) {
  if (!mod) return null;
  const cands = [mod.RIVALS, mod.rivals, mod.LADDER, mod.ladder, mod.default, ...Object.values(mod)];
  for (const c of cands) {
    if (Array.isArray(c) && c.length && c.every((r) => r && typeof r === 'object' && r.id !== undefined && r.name)) return c;
  }
  return null;
}
