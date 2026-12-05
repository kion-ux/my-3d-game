// 魔導位階 — rank curve (1..50), original Japanese rank titles and rank-gated cosmetics. Pure data + pure functions
// (no game / DOM access) so tests/unit/progress.test.mjs can verify it in Node.
//
//   MAX_LEVEL                         50
//   stepXp(level) -> XP needed to go from `level` to `level + 1` (0 at MAX_LEVEL)
//   totalXpFor(level) -> cumulative XP at which `level` is reached (totalXpFor(1) = 0)
//   levelForXp(xp) -> level 1..50
//   rankInfo(xp, out?) -> { level, xp, base, next, into, need, frac, title, max }   (fills `out` when given)
//   titleFor(level) -> Japanese title
//   COSMETICS [{ id, kind:'crystal'|'trail'|'frame', name, level, color }]   unlocked when rank >= level
//
// Pacing target: rank 2 within the first minutes, rank 10 after ~2-3 h, rank 30 after ~20 h, rank 50 is a long-haul
// goal (~170k XP). Typical XP: kill 10-40, wave clear 60+, duel win 150+, achievements 50-600.

export const MAX_LEVEL = 50;

/** XP to advance from `level` to `level + 1`. Smooth power curve, rounded to tens. */
export function stepXp(level) {
  if (level >= MAX_LEVEL) return 0;
  const k = Math.max(0, level - 1);
  return Math.round((80 + 26 * Math.pow(k, 1.5)) / 10) * 10;
}

const TOTALS = new Float64Array(MAX_LEVEL + 2);
for (let L = 2; L <= MAX_LEVEL + 1; L++) TOTALS[L] = TOTALS[L - 1] + stepXp(L - 1);

/** Cumulative XP at which `level` is reached. */
export function totalXpFor(level) {
  if (level <= 1) return 0;
  return TOTALS[Math.min(MAX_LEVEL, level)];
}

/** Level (1..50) for a cumulative XP total. */
export function levelForXp(xp) {
  if (!(xp > 0)) return 1;
  let L = 1;
  while (L < MAX_LEVEL && xp >= TOTALS[L + 1]) L++;
  return L;
}

// ------------------------------------------------------------------------------------------------- titles
// Levels 1-30: one title each. 31-48: one title per two levels. 49, 50: unique capstones. (41 titles)
const TITLES_1_30 = [
  '見習い', '灯火の徒', '火口番', '小石使い', '風読み', '霜の手', '術徒', '若き詠唱者', '符刻み', '初段魔導士',
  '焔の門下', '氷結の門下', '雷鳴の門下', '疾風の門下', '地脈の門下', '二段魔導士', '断ち手', '砕き手', '塔崩し', '三段魔導士',
  '魔弾の射手', '結界師', '嵐呼び', '石守の主', '四段魔導士', '戦場の詠い手', '焦土の旅人', '星読み', '鉄の詠唱者', '五段魔導士',
];
const TITLES_31_48 = ['宮廷魔導士', '天穿ち', '虚の探求者', '巨像殺し', '大魔導', '雷帝', '白銀の賢者', '星砕き', '天地の主'];
const TITLE_49 = '終焉の詠い手';
const TITLE_50 = '界砕き';

export function titleFor(level) {
  const L = Math.max(1, Math.min(MAX_LEVEL, level | 0));
  if (L <= 30) return TITLES_1_30[L - 1];
  if (L <= 48) return TITLES_31_48[(L - 31) >> 1];
  return L === 49 ? TITLE_49 : TITLE_50;
}
/** All distinct titles in order with the level they start at. */
export function titleList() {
  const out = [];
  let prev = '';
  for (let L = 1; L <= MAX_LEVEL; L++) { const t = titleFor(L); if (t !== prev) { out.push({ level: L, title: t }); prev = t; } }
  return out;
}

/** Fill / return the rank snapshot for a cumulative XP total. */
export function rankInfo(xp, out = {}) {
  const level = levelForXp(xp);
  const base = totalXpFor(level);
  const max = level >= MAX_LEVEL;
  const need = max ? 0 : stepXp(level);
  out.level = level;
  out.xp = Math.floor(xp);
  out.base = base;
  out.next = max ? base : base + need;          // cumulative XP of the next rank
  out.into = Math.floor(xp - base);             // XP gained inside this rank
  out.need = need;                              // XP width of this rank
  out.frac = max ? 1 : Math.max(0, Math.min(1, (xp - base) / need));
  out.title = titleFor(level);
  out.max = max;
  return out;
}

// ------------------------------------------------------------------------------------------------- cosmetics
// Consumed by other systems (HandView crystal tint, cast trail style, name plate frame). Just data here.
export const COSMETICS = [
  // focus crystal colours
  { id: 'crystal.ember', kind: 'crystal', name: '熾火の結晶', level: 1, color: '#ff8a3d' },
  { id: 'crystal.frost', kind: 'crystal', name: '霜青の結晶', level: 3, color: '#8fe3ff' },
  { id: 'crystal.moss', kind: 'crystal', name: '苔翠の結晶', level: 6, color: '#7fd38a' },
  { id: 'crystal.violet', kind: 'crystal', name: '菫雷の結晶', level: 9, color: '#b99cff' },
  { id: 'crystal.rose', kind: 'crystal', name: '薔薇紅の結晶', level: 13, color: '#ff6f91' },
  { id: 'crystal.gold', kind: 'crystal', name: '黄金の結晶', level: 18, color: '#ffd27a' },
  { id: 'crystal.abyss', kind: 'crystal', name: '深淵の結晶', level: 26, color: '#5b4bd6' },
  { id: 'crystal.pearl', kind: 'crystal', name: '真珠の結晶', level: 34, color: '#f4ecdc' },
  { id: 'crystal.prism', kind: 'crystal', name: '虹彩の結晶', level: 45, color: '#9ff0ff' },
  // cast trail styles
  { id: 'trail.plain', kind: 'trail', name: '素の軌跡', level: 1, color: '#ffffff' },
  { id: 'trail.sparks', kind: 'trail', name: '火花の軌跡', level: 5, color: '#ffb347' },
  { id: 'trail.petals', kind: 'trail', name: '花弁の軌跡', level: 11, color: '#ff9ec4' },
  { id: 'trail.runes', kind: 'trail', name: '刻印の軌跡', level: 17, color: '#ffe9a8' },
  { id: 'trail.stars', kind: 'trail', name: '星屑の軌跡', level: 24, color: '#d6c8ff' },
  { id: 'trail.ink', kind: 'trail', name: '墨流しの軌跡', level: 32, color: '#2a2630' },
  { id: 'trail.aurora', kind: 'trail', name: '極光の軌跡', level: 40, color: '#7fffd0' },
  { id: 'trail.fracture', kind: 'trail', name: '界裂の軌跡', level: 50, color: '#ff3b4e' },
  // name-plate frames
  { id: 'frame.wood', kind: 'frame', name: '樫の額', level: 1, color: '#a07850' },
  { id: 'frame.bronze', kind: 'frame', name: '青銅の額', level: 8, color: '#c98a4a' },
  { id: 'frame.silver', kind: 'frame', name: '白銀の額', level: 15, color: '#d8dde6' },
  { id: 'frame.gold', kind: 'frame', name: '黄金の額', level: 22, color: '#ffc95a' },
  { id: 'frame.crystal', kind: 'frame', name: '水晶の額', level: 30, color: '#bff4ff' },
  { id: 'frame.storm', kind: 'frame', name: '雷雲の額', level: 38, color: '#9f96d8' },
  { id: 'frame.void', kind: 'frame', name: '虚空の額', level: 44, color: '#7a5cff' },
  { id: 'frame.world', kind: 'frame', name: '界砕きの額', level: 50, color: '#ff7a2a' },
];
export const COSMETIC_KINDS = ['crystal', 'trail', 'frame'];
export const DEFAULT_COSMETICS = { crystal: 'crystal.ember', trail: 'trail.plain', frame: 'frame.wood' };
export const COSMETIC_BY_ID = new Map(COSMETICS.map((c) => [c.id, c]));

/** Cosmetics newly unlocked when going from level `from` (exclusive) to `to` (inclusive). */
export function cosmeticsBetween(from, to) {
  return COSMETICS.filter((c) => c.level > from && c.level <= to);
}
