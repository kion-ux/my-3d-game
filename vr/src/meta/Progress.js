// =====================================================================================================
// MAGIA FRACTA — long-term progression (game.progress). DESIGN "Long-term goals", CONTRACTS §12.1.
// =====================================================================================================
// Everything in the arsenal is usable from the start; progression only adds goals:
//   魔導位階 rank 1..50 (XP, titles, cosmetics) · 熟練度 mastery ★0..5 per arsenal entry · 実績 achievements · 記録 records.
//
// CONTRACT API
//   progress.addXp(n, reason)            progress.note(eventName, data)       progress.rank {level, xp, next, title, ...}
//   progress.mastery(id) -> {uses, kills, broken, stars}   (the live record or a frozen empty one: NO allocation)
//   progress.tried(id) -> bool           progress.achievements (getter: achievementList())
//   progress.records (plain object key -> number)    progress.setRecord(key, value, higherIsBetter=true) -> isNew
//   progress.reset()                     events 'progress:rankup' {level,title} 'progress:achievement' {id,name}
//                                        'progress:mastery' {id,stars}
// ADDITIONS
//   progress.record(key) -> number|null  progress.summary() progress.achievementList() progress.masteryList()
//   progress.triedCount(kind?, cat?) progress.catalogueCount(kind?, cat?) progress.triedRarity(r) progress.masteryCount(min)
//   progress.isNew(id) (= !tried)  progress.total (150)  progress.stats (totals)  progress.cosmetics {crystal, trail, frame}
//   progress.cosmetic(kind) -> def  progress.cosmeticList()  progress.equipCosmetic(id) -> bool
//   progress.flush() (write now)  progress.loadStatus ('fresh'|'ok'|'migrated'|'corrupt'|'newer'|'nostorage')
//   events 'progress:record' {key, value}  'progress:cosmetic' {id, name}  'progress:reset' {}
//
// NOTES accepted by note(name, data): waveClear {wave, difficulty, mode, boss}, duelWin / duelLoss {rival, index},
//   tutorialDone, challenge {id, medal, score}, sever {}, grassBurnt {cells}, and any custom fact name (fact
//   achievements with `on: name` react to them, e.g. 'towerCutInOne', 'iceBridgeCrossed', 'parry').
//
// SAVE  localStorage 'magia-save-v1' = { v, xp, mastery:{id:{uses,kills,broken}}, tried:[ids], achievements:{id:ts},
//   records:{key:number}, stats:{...totals}, cosmetics:{crystal,trail,frame}, tutorialDone, created, saved }.
//   Local only, nothing personal. Debounced writes (<= 1 per 3 s, + on visibilitychange/pagehide). A corrupt save is
//   copied to 'magia-save-v1.corrupt' and replaced by a fresh one; a save from a NEWER version is used read-only.
//
// CREDIT  A kill / damage counts for the local player when its source is the player, or something the player owns
//   (summon.summoner, thrown.thrower, projectile.owner). The arsenal entry credited for mastery kills / broken pieces is
//   the player's last cast within ATTR_WINDOW seconds, else the weapon equipped in a hand (melee).
import { CATALOGUE } from '../arsenal/catalogue.js';
import { rankInfo, MAX_LEVEL, COSMETICS, COSMETIC_BY_ID, COSMETIC_KINDS, DEFAULT_COSMETICS, cosmeticsBetween } from './ranks.js';
import { ACHIEVEMENTS, ACH_BY_ID } from './achievements.js';

export const SAVE_KEY = 'magia-save-v1';
export const SAVE_VERSION = 1;
const WRITE_INTERVAL = 3;            // s between writes at most
const ATTR_WINDOW = 4;               // s: kills / breaks after a cast are credited to that entry
const ACT_WINDOW = 6;                // s: piece breaks / explosions this soon after a player action count as the player's
const USE_GAP = 0.25;                // s: minimum gap between two counted uses of the same entry (channels)
const CHECK_INTERVAL = 0.25;         // s: threshold achievements are re-checked at most this often (when dirty)
const TOAST_GAP = 2.1;               // s between queued toasts

// ----------------------------------------------------------------------------------------- mastery thresholds
// A star is earned by uses OR kills OR pieces broken with the entry (whichever path is furthest).
export const STAR_USES = [5, 25, 80, 200, 500];
export const STAR_KILLS = [1, 10, 30, 80, 200];
export const STAR_BROKEN = [10, 60, 200, 600, 1500];
const starsOn = (v, t) => { let n = 0; while (n < 5 && v >= t[n]) n++; return n; };
export function starsFor(m) {
  if (!m) return 0;
  return Math.max(starsOn(m.uses || 0, STAR_USES), starsOn(m.kills || 0, STAR_KILLS), starsOn(m.broken || 0, STAR_BROKEN));
}

// ----------------------------------------------------------------------------------------- XP tables
const KILL_XP = { golem: 10, wisp: 10, brute: 25, archer: 15, bomber: 10, knight: 25, shaman: 30, rival: 120, colossus: 400, serpent: 400, dummy: 1 };
const MEDAL_XP = { bronze: 60, silver: 120, gold: 220, platinum: 400, 銅: 60, 銀: 120, 金: 220, 極: 400 };
const MEDAL_VALUE = { bronze: 1, silver: 2, gold: 3, platinum: 4, 銅: 1, 銀: 2, 金: 3, 極: 4 };
const DIFF_MULT = { easy: 0.8, normal: 1, hard: 1.4, extreme: 2 };

// ----------------------------------------------------------------------------------------- save helpers (pure)
const STAT_KEYS = ['playTime', 'distance', 'damage', 'kills', 'eliteKills', 'bossKills', 'pieces', 'explosions', 'casts',
  'grassBurnt', 'airJumps', 'parries', 'blocks', 'waveClears', 'duelWins', 'duelLosses', 'pveWins', 'onlineMatches',
  'onlineWins', 'onlineKills', 'severs', 'deaths', 'bossParts', 'resets', 'maxCombo', 'maxBurst', 'maxBurning', 'iceWalk',
  'maxHeight', 'summonKills', 'thrownKills', 'challenges'];
const STAT_MAPS = ['cats', 'kinds', 'killTypes', 'notes'];

const num = (v, d = 0) => (typeof v === 'number' && Number.isFinite(v) ? v : d);
const nonNeg = (v) => Math.max(0, num(v));
const isObj = (o) => !!o && typeof o === 'object' && !Array.isArray(o);
const okKey = (k) => typeof k === 'string' && k.length > 0 && k.length <= 64;

export function freshStats() {
  const s = {};
  for (const k of STAT_KEYS) s[k] = 0;
  for (const k of STAT_MAPS) s[k] = {};
  return s;
}
export function freshSave(now = Date.now()) {
  return { v: SAVE_VERSION, xp: 0, mastery: {}, tried: [], achievements: {}, records: {}, stats: freshStats(),
    cosmetics: { ...DEFAULT_COSMETICS }, tutorialDone: false, created: now, saved: 0 };
}

/** Migrations: MIGRATIONS[v] upgrades a save of version v to v + 1. v0 = the unversioned pre-release format. */
export const MIGRATIONS = {
  0: (s) => {
    // pre-release saves stored mastery as {u, k} and records under 'best'
    if (isObj(s.mastery)) for (const id in s.mastery) { const m = s.mastery[id]; if (isObj(m) && m.u !== undefined) s.mastery[id] = { uses: m.u, kills: m.k, broken: m.b }; }
    if (!s.records && isObj(s.best)) s.records = s.best;
    s.v = 1;
    return s;
  },
};

/** Validate / clamp every field (never trusts the stored data). Returns a complete save object. */
export function sanitizeSave(raw) {
  const out = freshSave(num(raw?.created, Date.now()));
  if (!isObj(raw)) return out;
  out.v = Math.max(SAVE_VERSION, Math.floor(num(raw.v, SAVE_VERSION)));
  out.xp = Math.min(1e9, nonNeg(raw.xp));
  out.saved = nonNeg(raw.saved);
  out.tutorialDone = !!raw.tutorialDone;
  if (isObj(raw.mastery)) {
    let n = 0;
    for (const id in raw.mastery) {
      const m = raw.mastery[id];
      if (!okKey(id) || !isObj(m) || ++n > 2000) continue;
      out.mastery[id] = { uses: Math.floor(nonNeg(m.uses)), kills: Math.floor(nonNeg(m.kills)), broken: Math.floor(nonNeg(m.broken)) };
    }
  }
  if (Array.isArray(raw.tried)) out.tried = [...new Set(raw.tried.filter(okKey))].slice(0, 2000);
  if (isObj(raw.achievements)) for (const id in raw.achievements) if (ACH_BY_ID.has(id)) out.achievements[id] = nonNeg(raw.achievements[id]) || 1;
  if (isObj(raw.records)) {
    let n = 0;
    for (const k in raw.records) { const v = raw.records[k]; if (okKey(k) && typeof v === 'number' && Number.isFinite(v) && ++n <= 500) out.records[k] = v; }
  }
  if (isObj(raw.stats)) {
    for (const k of STAT_KEYS) out.stats[k] = nonNeg(raw.stats[k]);
    for (const k of STAT_MAPS) {
      const src = raw.stats[k];
      if (!isObj(src)) continue;
      let n = 0;
      for (const kk in src) if (okKey(kk) && ++n <= 300) out.stats[k][kk] = nonNeg(src[kk]);
    }
  }
  if (isObj(raw.cosmetics)) for (const kind of COSMETIC_KINDS) { const id = raw.cosmetics[kind]; if (COSMETIC_BY_ID.get(id)?.kind === kind) out.cosmetics[kind] = id; }
  return out;
}

/** Parse stored text -> { save, status }. status: 'fresh' | 'ok' | 'migrated' | 'corrupt' | 'newer'. Never throws. */
export function parseSave(text) {
  if (text === null || text === undefined || text === '') return { save: freshSave(), status: 'fresh' };
  let raw;
  try { raw = JSON.parse(text); } catch (e) { return { save: freshSave(), status: 'corrupt' }; }
  if (!isObj(raw)) return { save: freshSave(), status: 'corrupt' };
  let v = Math.floor(num(raw.v, 0));
  if (v > SAVE_VERSION) return { save: sanitizeSave(raw), status: 'newer' };
  let migrated = false;
  try {
    while (v < SAVE_VERSION) {
      const fn = MIGRATIONS[v];
      if (!fn) return { save: freshSave(), status: 'corrupt' };
      raw = fn(raw) || raw; v++; migrated = true; raw.v = v;
    }
  } catch (e) { return { save: freshSave(), status: 'corrupt' }; }
  return { save: sanitizeSave(raw), status: migrated ? 'migrated' : 'ok' };
}

// ----------------------------------------------------------------------------------------- catalogue lookup
const CAT_BY_ID = new Map(CATALOGUE.map((e) => [e.id, e]));
const COUNT_CACHE = new Map();
function catalogueCountOf(kind, cat) {
  const key = `${kind || ''}|${cat || ''}`;
  let n = COUNT_CACHE.get(key);
  if (n === undefined) { n = CATALOGUE.filter((e) => (!kind || e.kind === kind) && (!cat || e.category === cat)).length; COUNT_CACHE.set(key, n); }
  return n;
}

const EMPTY_MASTERY = Object.freeze({ uses: 0, kills: 0, broken: 0, stars: 0 });
const RING = 64;

export class Progress {
  constructor(game, opts = {}) {
    this.game = game;
    this.total = CATALOGUE.length;
    this.rank = { level: 1, xp: 0, next: 0, title: '', base: 0, into: 0, need: 0, frac: 0, max: false };
    this.loadStatus = 'fresh';
    this.readOnly = false;
    this._storage = opts.storage !== undefined ? opts.storage : (() => { try { return globalThis.localStorage || null; } catch (e) { return null; } })();
    this._t = 0;                          // own clock (game seconds as passed to update)
    this._dirty = false; this._lastWrite = -99; this._checkDirty = true; this._checkT = 0;
    this._xpFrac = 0;
    this._toasts = []; this._toastT = 0;
    this._lastActT = -99;                 // last player action (cast / damage dealt)
    this._lastCastId = ''; this._lastCastT = -99; this._lastCastCat = '';
    this._castKills = 0;                  // kills credited to the current cast window
    this._cutBreaks = 0;                  // piece breaks inside a cutting cast window
    this._useT = new Map();               // id -> clock of the last counted use (USE_GAP)
    this._equipped = { left: '', right: '' };
    this._killRing = new Float64Array(RING).fill(-99); this._killI = 0;
    this._breakRing = new Float64Array(RING * 2).fill(-99); this._breakI = 0;
    this._hurtSinceWave = false;
    this._modeKinds = new Set();          // arsenal kinds used during the current mode (duel_tools)
    this._pollT = 0; this._iceT = 0; this._pendingLand = 0;
    this._lastPos = null;
    this._load();
  }

  // ======================================================================================= lifecycle
  init() {
    const ev = this.game?.events;
    if (ev) {
      ev.on('spell:cast', (e) => this._onCast(e));
      ev.on('spell:equip', (e) => { if (e && this._isMe(e.owner) && (e.side === 'left' || e.side === 'right')) this._equipped[e.side] = e.spellId || ''; });
      ev.on('damage', (e) => this._onDamage(e));
      ev.on('kill', (e) => this._onKill(e));
      ev.on('piece:break', () => this._onBreak());
      ev.on('explosion', () => { if (this._t - this._lastActT < ACT_WINDOW) this._stat('explosions', 1); });
      ev.on('mode:start', (e) => this._onModeStart(e?.mode));
      ev.on('mode:end', (e) => this._onModeEnd(e?.mode, e?.result));
      ev.on('boss:partDestroyed', () => { this._stat('bossParts', 1); this.addXp(30, 'bossPart'); });
      ev.on('boss:end', (e) => this._onBossEnd(e));
      ev.on('actor:limb', (e) => { if (e && this._credit(e.owner)) this._stat('severs', 1); });
      ev.on('ward:parry', (e) => { if (e && this._isMe(e.owner)) { this._stat('parries', 1); this.addXp(8, 'parry'); this._fact('parry', { projectileType: e.projectile?.type || '' }); } });
      ev.on('ward:block', (e) => { if (e && this._isMe(e.owner)) this._stat('blocks', 1); });
      ev.on('player:airjump', (e) => { if (!e?.player || this._isMe(e.player)) this._stat('airJumps', 1); });
      ev.on('player:land', (e) => { if (!e?.player || this._isMe(e.player)) this._pendingLand = num(e?.speed); });   // judged in update(): fall damage lands after this event
      ev.on('world:reset', () => this._stat('resets', 1));
    }
    // flush on tab hide / page unload (Quest browser suspends hidden pages)
    if (typeof document !== 'undefined' && document.addEventListener) {
      document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'hidden') this.flush(); });
    }
    if (typeof window !== 'undefined' && window.addEventListener) window.addEventListener('pagehide', () => this.flush());
    this._checkAll();
  }

  update(dt) {
    dt = num(dt);
    if (dt < 0) dt = 0;
    this._t += dt;
    const s = this.save.stats, g = this.game;
    if (this._pendingLand > 0) { const sp = this._pendingLand; this._pendingLand = 0; this._fact('land', { speed: sp, alive: g?.player?.alive !== false }); }
    s.playTime += dt;
    // distance walked (horizontal; teleports / respawns excluded)
    const pl = g?.player, p = pl?.position;
    if (p) {
      if (!this._lastPos) this._lastPos = { x: p.x, z: p.z };
      const dx = p.x - this._lastPos.x, dz = p.z - this._lastPos.z, d = Math.sqrt(dx * dx + dz * dz);
      if (d > 0 && d < 1.0) s.distance += d;
      this._lastPos.x = p.x; this._lastPos.z = p.z;
    }
    // slow polls: fire, height, ice
    this._pollT += dt;
    if (this._pollT >= 0.25) {
      const pdt = this._pollT; this._pollT = 0;
      const fire = g?.fire, burning = num(fire?.burningCount);
      if (burning > 0) {
        s.grassBurnt += burning * pdt / 3;              // a cell burns its fuel in ~3 s
        if (burning > s.maxBurning) s.maxBurning = burning;
        this._checkDirty = true;
      }
      const t = g?.terrain;
      if (p && t && pl.alive !== false) {
        const h = p.y - num(t.heightAt?.(p.x, p.z), p.y);
        if (h > s.maxHeight + 0.5 && h < 400) { s.maxHeight = h; this._checkDirty = true; }
        this._pollIce(pl, t);
      }
    }
    // threshold achievements
    this._checkT += dt;
    if (this._checkDirty && this._checkT >= CHECK_INTERVAL) { this._checkT = 0; this._checkAll(); }
    // toasts
    if (this._toasts.length) {
      this._toastT -= dt;
      if (this._toastT <= 0) { const m = this._toasts.shift(); this._toastT = TOAST_GAP; try { g?.ui?.toast?.(m, 2.4); } catch (e) { /* ui optional */ } }
    }
    // debounced write (play time alone marks the save dirty once in a while)
    if (s.playTime - (this._ptMark || 0) > 30) { this._ptMark = s.playTime; this._dirty = true; }
    if (this._dirty && this._t - this._lastWrite >= WRITE_INTERVAL) this.flush();
  }

  // ======================================================================================= contract API
  get records() { return this.save.records; }
  get stats() { return this.save.stats; }
  get cosmetics() { return this.save.cosmetics; }
  get achievements() { return this.achievementList(); }
  get tutorialDone() { return this.save.tutorialDone; }

  addXp(n, reason = '') {
    n = num(n);
    if (!(n > 0)) return 0;
    this._xpFrac += n;
    const whole = Math.floor(this._xpFrac);
    if (whole <= 0) return 0;
    this._xpFrac -= whole;
    const before = this.rank.level;
    this.save.xp += whole;
    rankInfo(this.save.xp, this.rank);
    this._dirty = true;
    if (this.rank.level > before) this._onRankUp(before, this.rank.level);
    return whole;
  }

  note(name, data) {
    if (!okKey(name)) return;
    const d = isObj(data) ? data : {};
    const s = this.save.stats;
    switch (name) {
      case 'waveClear': {
        this._stat('waveClears', 1);
        const wave = Math.max(1, Math.floor(num(d.wave, 1)));
        this.addXp((40 + 10 * wave) * (DIFF_MULT[d.difficulty] || 1), 'waveClear');
        this._fact('waveClear', { wave, difficulty: d.difficulty || '', boss: !!d.boss, untouched: !this._hurtSinceWave });
        this._hurtSinceWave = false;
        return;
      }
      case 'duelWin': {
        this._stat('duelWins', 1);
        const pl = this.game?.player;
        const hpFrac = pl && pl.maxHp > 0 ? num(pl.hp) / pl.maxHp : 1;
        const onlyTools = this._modeKinds.size > 0 && this._modeKinds.has('tool') && this._modeKinds.size === 1;
        this._fact('duelWin', { rival: d.rival, index: num(d.index), hpFrac, onlyTools });
        return;
      }
      case 'duelLoss': this._stat('duelLosses', 1); this._fact('duelLoss', d); return;
      case 'tutorialDone':
        if (!this.save.tutorialDone) { this.save.tutorialDone = true; this._dirty = true; }
        this._fact('tutorialDone', d);
        return;
      case 'challenge': {
        const id = okKey(d.id) ? d.id : 'challenge';
        this._stat('challenges', 1);
        const mv = MEDAL_VALUE[d.medal] || 0;
        const newMedal = mv > 0 && this.setRecord(`challenge:${id}:medal`, mv, true);
        // score record only for cleared/medalled, higher-is-better challenges (time attacks write their own
        // records through setRecord; a failed or slower time must never become a stored '最高点')
        if (typeof d.score === 'number' && !d.lowerIsBetter && (mv > 0 || d.cleared === true)) this.setRecord(`challenge:${id}:score`, d.score, true);
        this.addXp((MEDAL_XP[d.medal] || 30) * (newMedal ? 1 : 0.35), 'challenge');
        this._fact('challenge', { id, medal: d.medal, score: d.score });
        return;
      }
      case 'sever': this._stat('severs', 1); this._fact('sever', d); return;
      case 'grassBurnt': s.grassBurnt += nonNeg(d.cells); this._checkDirty = true; this._dirty = true; return;
      default: {
        const notes = s.notes;
        if (notes[name] !== undefined || Object.keys(notes).length < 64) { notes[name] = (notes[name] || 0) + 1; this._dirty = true; }
        this._fact(name, d);
      }
    }
  }

  /** Live mastery record of an arsenal entry (do not mutate). Unknown / unused ids share a frozen empty record. */
  mastery(id) { return this._mastery.get(id) || EMPTY_MASTERY; }
  tried(id) { return this._tried.has(id); }
  isNew(id) { return !this._tried.has(id); }

  record(key) { const v = this.save.records[key]; return typeof v === 'number' ? v : null; }
  recordValue(key) { return num(this.save.records[key]); }

  /** Store a record when it beats the stored one. @returns true when it is a new best. */
  setRecord(key, value, higherIsBetter = true) {
    if (!okKey(key) || typeof value !== 'number' || !Number.isFinite(value)) return false;
    const r = this.save.records, old = r[key];
    const better = typeof old !== 'number' || (higherIsBetter ? value > old : value < old);
    if (!better) return false;
    r[key] = value;
    this._dirty = true; this._checkDirty = true;
    this.game?.events?.emit?.('progress:record', { key, value });
    return true;
  }

  /** Wipe everything (settings 「データ消去」). Writes the fresh save at once. */
  reset() {
    this.save = freshSave();
    this.readOnly = false;
    this._index();
    this._xpFrac = 0; this._toasts.length = 0;
    this._dirty = true;
    this.flush();
    this.game?.events?.emit?.('progress:reset', {});
  }

  // ======================================================================================= panel / UI data
  triedCount(kind, cat) {
    if (!kind && !cat) return this._triedCat;
    let n = 0;
    for (const id of this._tried) { const e = CAT_BY_ID.get(id); if (e && (!kind || e.kind === kind) && (!cat || e.category === cat)) n++; }
    return n;
  }
  catalogueCount(kind, cat) { return catalogueCountOf(kind, cat); }
  triedRarity(r) { let n = 0; for (const id of this._tried) if (CAT_BY_ID.get(id)?.rarity === r) n++; return n; }
  masteryCount(minStars) { let n = 0; for (const m of this._mastery.values()) if (m.stars >= minStars) n++; return n; }

  goalOf(a) { return typeof a.goal === 'function' ? a.goal(this) : num(a.goal, 1); }

  /** [{ id, name, desc, cat, xp, hidden, done, at, value, goal }] in definition order (hidden ones masked until done). */
  achievementList() {
    const out = [];
    for (const a of ACHIEVEMENTS) {
      const at = this.save.achievements[a.id] || 0, done = at > 0, mask = a.hidden && !done;
      const goal = a.value ? this.goalOf(a) : 1;
      let value = done ? goal : 0;
      if (!done && a.value) { try { value = Math.min(goal, Math.floor(num(a.value(this)))); } catch (e) { value = 0; } }
      out.push({ id: a.id, name: mask ? '？？？' : a.name, desc: mask ? '隠された実績' : a.desc, cat: a.cat, xp: a.xp, hidden: !!a.hidden, done, at, value, goal });
    }
    return out;
  }

  /** Every catalogue entry with its mastery, in catalogue order. */
  masteryList() {
    return CATALOGUE.map((e) => { const m = this.mastery(e.id); return { id: e.id, name: e.name, kind: e.kind, category: e.category, uses: m.uses, kills: m.kills, broken: m.broken, stars: m.stars, tried: this._tried.has(e.id) }; });
  }

  summary() {
    const list = this.achievementList();
    let done = 0;
    for (const a of list) if (a.done) done++;
    const top = this.masteryList().filter((m) => m.uses + m.kills > 0).sort((a, b) => b.stars - a.stars || b.uses + b.kills * 5 - (a.uses + a.kills * 5)).slice(0, 12);
    return {
      rank: { ...this.rank }, xpBar: this.rank.frac,
      achievements: { done, total: list.length },
      tried: { count: this._triedCat, total: this.total },
      mastery: top, records: { ...this.save.records }, stats: this.save.stats,
      cosmetics: { ...this.save.cosmetics },
    };
  }

  cosmetic(kind) { return COSMETIC_BY_ID.get(this.save.cosmetics[kind]) || COSMETIC_BY_ID.get(DEFAULT_COSMETICS[kind]) || null; }
  cosmeticList() { return COSMETICS.map((c) => ({ ...c, unlocked: c.level <= this.rank.level, equipped: this.save.cosmetics[c.kind] === c.id })); }
  equipCosmetic(id) {
    const c = COSMETIC_BY_ID.get(id);
    if (!c || c.level > this.rank.level) return false;
    this.save.cosmetics[c.kind] = id; this._dirty = true;
    return true;
  }

  // ======================================================================================= persistence
  _load() {
    let text = null;
    if (!this._storage) { this.loadStatus = 'nostorage'; }
    else { try { text = this._storage.getItem(SAVE_KEY); } catch (e) { text = null; this.loadStatus = 'nostorage'; } }
    const { save, status } = parseSave(text);
    if (this.loadStatus !== 'nostorage') this.loadStatus = status;
    if (status === 'corrupt') { try { this._storage?.setItem?.(`${SAVE_KEY}.corrupt`, String(text).slice(0, 200000)); } catch (e) { /* full */ } }
    this.readOnly = status === 'newer';
    this.save = save;
    this._index();
    if (status === 'migrated' || status === 'corrupt') this._dirty = true;
  }

  /** Rebuild the in-memory indexes (mastery map with stars, tried set, rank) from this.save. */
  _index() {
    this._mastery = new Map();
    for (const id in this.save.mastery) { const m = this.save.mastery[id]; m.stars = starsFor(m); this._mastery.set(id, m); }
    this._tried = new Set(this.save.tried);
    this._triedCat = 0;
    for (const id of this._tried) if (CAT_BY_ID.has(id)) this._triedCat++;
    rankInfo(this.save.xp, this.rank);
    this._checkDirty = true;
  }

  /** Write the save now (no-op without storage or for a newer-version save). */
  flush() {
    this._lastWrite = this._t;
    if (!this._dirty) return false;
    this._dirty = false;
    if (!this._storage || this.readOnly) return false;
    const s = this.save;
    s.saved = Date.now();
    // mastery records carry a derived `stars` field in memory; store only the counters
    const mastery = {};
    for (const [id, m] of this._mastery) mastery[id] = { uses: m.uses, kills: m.kills, broken: m.broken };
    const out = { ...s, mastery, tried: [...this._tried] };
    try { this._storage.setItem(SAVE_KEY, JSON.stringify(out)); return true; } catch (e) { return false; }
  }

  // ======================================================================================= event handlers
  _isMe(c) { const pl = this.game?.player; return !!c && !!pl && c === pl; }
  /** 'direct' | 'summon' | 'thrown' | null — how a source is credited to the local player. */
  _credit(src) {
    const pl = this.game?.player;
    if (!src || !pl) return null;
    if (src === pl) return 'direct';
    if (src.summoner === pl) return 'summon';
    if (src.thrower === pl) return 'thrown';
    if (src.owner === pl) return 'direct';
    return null;
  }

  _entry(id) {
    const e = CAT_BY_ID.get(id);
    if (e) return e;
    const d = this.game?.spells?.defs?.get?.(id);
    return d ? { id, kind: d.kind, category: d.category, rarity: d.rarity } : null;
  }

  _masteryRec(id) {
    let m = this._mastery.get(id);
    if (!m) { m = { uses: 0, kills: 0, broken: 0, stars: 0 }; this._mastery.set(id, m); this.save.mastery[id] = m; }
    return m;
  }

  _bumpMastery(id, field, n = 1) {
    if (!okKey(id)) return;
    const m = this._masteryRec(id);
    m[field] += n;
    const st = starsFor(m);
    if (st > m.stars) {
      m.stars = st;
      this.addXp(15 * st, 'mastery');
      const name = CAT_BY_ID.get(id)?.name || this.game?.spells?.defs?.get?.(id)?.name || id;
      this.game?.events?.emit?.('progress:mastery', { id, stars: st });
      this._toast(`熟練度 ${'★'.repeat(st)}${'☆'.repeat(5 - st)}　${name}`);
      this._checkDirty = true;
    }
    this._dirty = true;
  }

  /** Count one use of an arsenal entry (also marks it tried). Rate-limited per entry for channelled defs. */
  _use(id) {
    if (!okKey(id)) return;
    const last = this._useT.get(id);
    if (last !== undefined && this._t - last < USE_GAP) return;
    this._useT.set(id, this._t);
    if (!this._tried.has(id)) {
      this._tried.add(id);
      if (CAT_BY_ID.has(id)) { this._triedCat++; this.addXp(10, 'discovery'); }
      this._checkDirty = true;
    }
    const e = this._entry(id), s = this.save.stats;
    s.casts++;
    if (e) {
      s.kinds[e.kind] = (s.kinds[e.kind] || 0) + 1;
      if (e.kind === 'spell' && e.category) s.cats[e.category] = (s.cats[e.category] || 0) + 1;
      this._modeKinds.add(e.kind);
    }
    this._bumpMastery(id, 'uses', 1);
    this._checkDirty = true;
  }

  _onCast(e) {
    if (!e || e.remote || !this._isMe(e.owner)) return;
    const id = e.spellId;
    if (!okKey(id)) return;
    // a new cast closes the previous cast window
    this._lastCastId = id; this._lastCastT = this._t; this._lastActT = this._t;
    this._castKills = 0; this._cutBreaks = 0;
    const ent = this._entry(id);
    this._lastCastCat = ent ? ent.category || '' : '';
    this._use(id);
  }

  /** Arsenal entry credited for a kill / break happening now ('' = none). */
  _attrId() {
    if (this._lastCastId && this._t - this._lastCastT <= ATTR_WINDOW) return this._lastCastId;
    const r = this._equipped.right, l = this._equipped.left;
    const rk = this._entry(r)?.kind, lk = this._entry(l)?.kind;
    if (rk === 'weapon') return r;
    if (lk === 'weapon') return l;
    return '';
  }

  _onDamage(e) {
    if (!e) return;
    const g = this.game, pl = g?.player;
    if (e.target && e.target === pl) { this._hurtSinceWave = true; return; }
    if (!this._credit(e.source)) return;
    const amount = nonNeg(e.amount);
    if (!(amount > 0)) return;
    this.save.stats.damage += amount;
    this._lastActT = this._t;
    if (!e.target?.isProp) this.addXp(Math.min(10, amount * 0.1), 'damage');
    // melee weapons that never emit 'spell:cast': a direct cut / impact hit counts as a use of the held weapon
    if ((e.type === 'cut' || e.type === 'impact') && e.source === pl && this._t - this._lastCastT > 0.6) {
      const id = this._attrId();
      if (id && this._entry(id)?.kind === 'weapon') this._use(id);
    }
    this._dirty = true;
  }

  _onKill(e) {
    if (!e) return;
    const g = this.game, pl = g?.player, target = e.target || e.victim;
    const src = e.source || e.killer;
    if (target && target === pl) {
      this._stat('deaths', 1);
      this._fact('death', { self: !!src && this._credit(src) !== null, type: e.type || '' });
      return;
    }
    // e.via = the thrown object that dealt the blow (telekinesis-thrown actor / piece): its thrower is the
    // damage source, so without via a thrown kill would read as 'direct'.
    const via = e.via || null;
    const how = via && pl && via.thrower === pl ? 'thrown' : this._credit(src);
    if (!how || !target) return;
    if (pl && typeof g.isHostile === 'function' && target.team !== undefined && !g.isHostile(pl, target)) return;   // allies
    const type = e.actorType || target.type || (target.isRemote ? 'player' : '');
    const s = this.save.stats;
    if (type === 'dummy') { this.addXp(1, 'kill'); return; }
    s.kills++;
    s.killTypes[type] = (s.killTypes[type] || 0) + 1;
    if (e.elite) s.eliteKills++;
    if (target.isRemote) s.onlineKills++;
    if (how === 'summon') s.summonKills++;
    if (how === 'thrown') s.thrownKills++;
    if (type === 'colossus' || type === 'serpent') s.bossKills++;
    const base = target.isRemote ? 40 : (KILL_XP[type] ?? 12);
    this.addXp(base * (e.elite ? 1.5 : 1), 'kill');
    // combo: kills within 2 s (sliding window)
    this._killRing[this._killI] = this._t; this._killI = (this._killI + 1) % RING;
    let n = 0; for (let i = 0; i < RING; i++) if (this._t - this._killRing[i] <= 2) n++;
    if (n > s.maxCombo) s.maxCombo = n;
    // mastery kill + per-cast kill burst
    const id = this._attrId();
    if (id) {
      this._bumpMastery(id, 'kills', 1);
      if (id === this._lastCastId && this._t - this._lastCastT <= ATTR_WINDOW) { this._castKills++; this._fact('spellBurst', { spellId: id, kills: this._castKills }); }
    }
    const st = target.status;
    this._fact('kill', {
      actorType: type, type: e.type || '', elite: e.elite || null, how, thrown: how === 'thrown',
      killerType: via ? via.type || '' : (src && src !== pl ? src.type || '' : ''), wet: !!(st && st.wet > 0), frozen: !!(st && st.frozen > 0),
    });
    this._checkDirty = true; this._dirty = true;
  }

  _onBreak() {
    const credited = this._t - this._lastActT < ACT_WINDOW || this.game?.modes?.current?.id === 'sandbox';
    if (!credited) return;
    const s = this.save.stats;
    s.pieces++;
    this.addXp(0.5, 'destruction');
    const id = this._attrId();
    if (id) this._bumpMastery(id, 'broken', 1);
    // destruction burst: breaks within 1 s (sliding window)
    const R = this._breakRing, L = R.length;
    R[this._breakI] = this._t; this._breakI = (this._breakI + 1) % L;
    let n = 0; for (let i = 0; i < L; i++) if (this._t - R[i] <= 1) n++;
    if (n > s.maxBurst) s.maxBurst = n;
    // one cutting stroke (rift spells, blades) bringing down many pieces
    if (this._t - this._lastCastT <= 0.8 && (this._lastCastCat === 'rift' || this._lastCastCat === 'blade')) {
      this._cutBreaks++;
      this._fact('cutBreak', null);
      if (this._cutBreaks >= 20) this._fact('cutBurst', { n: this._cutBreaks });
    }
    this._checkDirty = true; this._dirty = true;
  }

  _onModeStart(mode) {
    this._modeKinds.clear();
    this._hurtSinceWave = false;
    if (mode?.id === 'online') this._stat('onlineMatches', 1);
  }

  _onModeEnd(mode, result) {
    const r = isObj(result) ? result : {};
    const id = mode?.id || r.mode || '';
    const win = r.outcome === 'victory';
    if (id === 'pve') {
      if (win) this._stat('pveWins', 1);
      const waves = Math.max(0, Math.floor(num(r.wave)));
      this.addXp((win ? 150 : 20) + 15 * waves * (DIFF_MULT[r.difficulty] || 1), 'pve');
    } else if (id === 'duel') {
      if (win) this.addXp(150 + 30 * Math.max(0, num(r.rivalIndex)), 'duel');
      else if (r.outcome === 'defeat') this.addXp(30, 'duel');
    } else if (id === 'online') {
      if (win) this._stat('onlineWins', 1);
      if (r.outcome === 'victory' || r.outcome === 'defeat') this.addXp(win ? 200 : 60, 'online');
    }
    this._fact('modeEnd', { modeId: id, outcome: r.outcome || '', difficulty: r.difficulty || '' });
  }

  _onBossEnd(e) {
    const a = e?.actor;
    if (!a) return;
    const dead = a.alive === false || num(a.boss?.hp, 1) <= 0 || num(a.hp, 1) <= 0;
    if (!dead) return;
    this._fact('bossDown', { type: a.type || '' });
  }

  _pollIce(pl, t) {
    const w = this.game?.water, tiles = w?.tiles;
    const p = pl.position;
    if (!tiles || !tiles.size || !pl.grounded || typeof t.isWater !== 'function' || !t.isWater(p.x, p.z)) { this._icePos = null; return; }
    const i = typeof t.indexAt === 'function' ? t.indexAt(p.x, p.z) : -1;
    if (i < 0 || !tiles.has(i)) { this._icePos = null; return; }
    if (this._icePos) {
      const d = Math.hypot(p.x - this._icePos.x, p.z - this._icePos.z);
      if (d < 5) { this.save.stats.iceWalk += d; this._checkDirty = true; }
      this._icePos.x = p.x; this._icePos.z = p.z;
    } else this._icePos = { x: p.x, z: p.z };
  }

  // ======================================================================================= achievements
  _stat(key, n) { this.save.stats[key] = (this.save.stats[key] || 0) + n; this._checkDirty = true; this._dirty = true; }

  /** Re-check threshold achievements. */
  _checkAll() {
    this._checkDirty = false;
    const done = this.save.achievements;
    for (const a of ACHIEVEMENTS) {
      if (done[a.id] || !a.value) continue;
      let v = 0;
      try { v = num(a.value(this)); } catch (e) { continue; }
      if (v >= this.goalOf(a)) this._unlock(a);
    }
  }

  /** A fact arrived (game event or note): unlock matching fact achievements. */
  _fact(name, d) {
    const done = this.save.achievements;
    for (const a of ACHIEVEMENTS) {
      if (a.on !== name || done[a.id]) continue;
      let ok = true;
      if (a.test) { try { ok = !!a.test(d || {}, this); } catch (e) { ok = false; } }
      if (ok) this._unlock(a);
    }
  }

  _unlock(a) {
    if (this.save.achievements[a.id]) return false;
    this.save.achievements[a.id] = Date.now();
    this._dirty = true;
    this.game?.events?.emit?.('progress:achievement', { id: a.id, name: a.name });
    this._toast(`実績解除「${a.name}」 +${a.xp} XP`);
    this.addXp(a.xp, 'achievement');
    return true;
  }

  _onRankUp(from, to) {
    const ev = this.game?.events;
    ev?.emit?.('progress:rankup', { level: to, title: this.rank.title });
    this._toast(`魔導位階 ${to}「${this.rank.title}」に昇格`);
    for (const c of cosmeticsBetween(from, to)) {
      ev?.emit?.('progress:cosmetic', { id: c.id, name: c.name });
      // no toast yet: nothing in the game lists, equips or renders cosmetics (the event stays for future UI)
    }
    if (to >= MAX_LEVEL) this.rank.max = true;
  }

  _toast(text) {
    if (this._toasts.length > 8) this._toasts.shift();
    this._toasts.push(text);
  }
}
