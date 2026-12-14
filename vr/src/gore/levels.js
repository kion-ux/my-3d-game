// Gore levels (pure data, no three.js; Node-testable). docs/CONTRACTS.md "Gore".
//
// settings.gore: 'off' | 'magic' | 'standard' (default) | 'max'. Every gore feature reads its switch from the GORE row
// of the current level (never from the level name), and its numeric budget from goreCaps(level, tier, perfLv).
// The level is purely cosmetic and local: limb-loss GAMEPLAY (hand disabled, speed loss, death) is the same at every
// level. settings.dismember ('full' | 'magic' | 'off') is kept as a derived legacy mirror (legacyDismember).

export const GORE_LEVELS = Object.freeze(['off', 'magic', 'standard', 'max']);

const row = (o) => Object.freeze(o);
/** One frozen row per level. cut: bodies are cut into pieces; anat: bone / organ sections; blood: particles, splats,
 *  emitters; wound: wounds on living bodies; spill: organs may fall out; corpse: uncut dead bodies stay as cuttable
 *  pieces; pool: ground pools; spillMax: organs per cut; fleshMul: flesh piece life / cap factor; bloodMul: blood
 *  amount factor; decals: blood decal quota (before tier scaling, see goreCaps). */
export const GORE = Object.freeze({
  off: row({ cut: 0, anat: 0, blood: 0, wound: 0, spill: 0, corpse: 0, pool: 0, spillMax: 0, fleshMul: 0, bloodMul: 0, decals: 0 }),
  magic: row({ cut: 1, anat: 0, blood: 0, wound: 0, spill: 0, corpse: 0, pool: 0, spillMax: 0, fleshMul: 1, bloodMul: 0, decals: 0 }),
  standard: row({ cut: 1, anat: 1, blood: 1, wound: 1, spill: 1, corpse: 1, pool: 1, spillMax: 2, fleshMul: 1, bloodMul: 1, decals: 48 }),
  max: row({ cut: 1, anat: 1, blood: 1, wound: 1, spill: 1, corpse: 1, pool: 1, spillMax: 6, fleshMul: 1.3, bloodMul: 1.6, decals: 64 }),
});

/** Legacy settings.dismember value -> gore level ('full' and anything unknown -> 'standard'). */
export function dismemberToGore(v) { return v === 'off' || v === 'magic' ? v : 'standard'; }

/** Gore level -> legacy settings.dismember mirror. */
export function legacyDismember(level) { return level === 'off' || level === 'magic' ? level : 'full'; }

/** Normalise any value to a gore level (unknown -> 'standard'). */
export function normLevel(v) { return GORE[v] ? v : 'standard'; }

/** The level of a settings object: settings.gore, else migrated from the legacy settings.dismember. */
export function goreLevel(settings) {
  const s = settings || {};
  if (s.gore !== undefined && s.gore !== null) return normLevel(s.gore);
  if (s.dismember !== undefined && s.dismember !== null) return dismemberToGore(s.dismember);
  return 'standard';
}

// Section 3.3 table: [standard, max] per tier. low / quest / high.
const T = {
  //            fleshMax   organMax  corpses  spillMax  bloodParticles emitters  decals     pools     wounds   rays  detail0 detail1
  low: { fleshMax: [20, 24], organMax: [4, 8], corpses: [2, 2], spillMax: [2, 4], bloodParticles: [90, 120], emitters: [6, 8], decals: [24, 32], pools: [3, 5], wounds: [4, 4], rays: [3, 3], d0: ['B', 'B'], d1: ['B', 'B'] },
  quest: { fleshMax: [28, 36], organMax: [8, 12], corpses: [3, 3], spillMax: [2, 6], bloodParticles: [160, 220], emitters: [10, 12], decals: [48, 64], pools: [6, 10], wounds: [6, 6], rays: [6, 6], d0: ['A', 'A'], d1: ['B', 'B'] },
  high: { fleshMax: [40, 52], organMax: [12, 20], corpses: [5, 6], spillMax: [2, 6], bloodParticles: [260, 360], emitters: [12, 12], decals: [96, 128], pools: [10, 14], wounds: [6, 6], rays: [8, 8], d0: ['A', 'A'], d1: ['A', 'A'] },
};
/** Flesh piece cap at level 'magic' (no gore extras, today's value everywhere). */
const MAGIC_FLESH = 28;
const NUM_KEYS = ['fleshMax', 'organMax', 'corpses', 'spillMax', 'bloodParticles', 'emitters', 'decals', 'pools', 'wounds', 'rays'];

/**
 * Numeric gore budgets. level: gore level; tier: 'low' | 'quest' | 'high' (game.qualityName; unknown -> 'quest');
 * perfLv: game.perfGuard.level (>= 2: every cap x0.6 rounded down min 1, organ spill 0, no new pools, corpses dissolve,
 * anatomy detail B). out: optional object to fill (no allocation). Returns
 * { fleshMax, organMax, corpses, spillMax, bloodParticles, emitters, decals, pools, wounds, rays,
 *   anatLod0, anatLod1 ('A' | 'B' | null), newPools, corpseDissolve }.
 * 'off': everything 0 (no pieces at all). 'magic': fleshMax = 28, everything else 0.
 */
export function goreCaps(level, tier, perfLv = 0, out = {}) {
  const lv = normLevel(level), t = T[tier] || T.quest, g = GORE[lv];
  const k = lv === 'max' ? 1 : 0;
  const slow = (perfLv | 0) >= 2;
  for (const key of NUM_KEYS) {
    let v = g.blood ? t[key][k] : 0;
    if (key === 'fleshMax') v = lv === 'off' ? 0 : lv === 'magic' ? MAGIC_FLESH : t.fleshMax[k];
    if (key === 'corpses' && !g.corpse) v = 0;
    if (key === 'spillMax' && !g.spill) v = 0;
    if (key === 'organMax' && !g.spill) v = 0;
    if (key === 'pools' && !g.pool) v = 0;
    if (key === 'wounds' && !g.wound) v = 0;
    if (slow && v > 0) v = key === 'spillMax' ? 0 : Math.max(1, Math.floor(v * 0.6));
    out[key] = v;
  }
  out.anatLod0 = g.anat ? (slow ? 'B' : t.d0[k]) : null;
  out.anatLod1 = g.anat ? (slow ? 'B' : t.d1[k]) : null;
  out.newPools = !!g.pool && !slow;
  out.corpseDissolve = !g.corpse || slow;
  return out;
}

/** The current level of a game: game.gore.level when the gore system is loaded, else from game.settings. */
export function levelOf(game) {
  const gr = game && game.gore;
  if (gr && !gr.__null && typeof gr.level === 'string') return gr.level;
  return goreLevel(game && game.settings);
}
