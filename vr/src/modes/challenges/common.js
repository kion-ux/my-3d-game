// Shared pieces of the 試練 (challenge) modes: catalogue, medals, records, result panel, loadout save/restore and a
// small timed-challenge base class. Pure data at the top (CHALLENGES, MEDALS, medalFor) is DOM-free.
//
// Records (modes.setRecord → game.progress.setRecord when real):
//   `challenge:<key>:score` (score challenges, higher is better) or `challenge:<key>:time` (time challenges, lower)
//   `challenge:<key>:medal` 0..4 (0 none, 1 銅, 2 銀, 3 金, 4 極)
// progress.note('challenge', { id, medal: 'bronze'|'silver'|'gold'|'platinum'|null, score? }) on every finished run
// (score only for cleared score challenges; progress grants the XP).
import { Mode } from '../Mode.js';
import { formatNum, formatTime } from '../waves.js';

export const MEDALS = [
  { id: 'bronze', label: '銅', color: '#d08a50' },
  { id: 'silver', label: '銀', color: '#d8dde6' },
  { id: 'gold', label: '金', color: '#f2c46d' },
  { id: 'platinum', label: '極', color: '#c9b8ff' },
];

/**
 * Medal index (0..3) or -1. thresholds = [銅, 銀, 金, 極]; higher = true when a bigger value is better
 * (score), false for times (the value must be <= the threshold).
 */
export function medalFor(value, thresholds, higher = true) {
  let m = -1;
  for (let i = 0; i < thresholds.length; i++) if (higher ? value >= thresholds[i] : value <= thresholds[i]) m = i;
  return m;
}

/** Hub catalogue. requires = actor type that must be registered (boss challenges are hidden without it). */
export const CHALLENGES = [
  { id: 'wrecker', mode: 'ch_wrecker', name: '壊し屋', glyph: '壊', desc: '90秒で村をどれだけ壊せるか。連続破壊で倍率アップ' },
  { id: 'targets', mode: 'ch_targets', name: '的当て', glyph: '的', desc: '60秒間、現れる的と飛ぶ的を撃ち抜け。命中率と速さで加点' },
  { id: 'endless', mode: 'ch_endless', name: '無限迎撃', glyph: '無', desc: '果てしなく続く波を迎え撃て。到達した波が記録になる' },
  { id: 'colossus', mode: 'ch_boss', opts: { boss: 'colossus' }, requires: 'colossus', name: '巨像討伐', glyph: '巨', desc: '巨像ガルムを最速で討て（タイムアタック）' },
  { id: 'serpent', mode: 'ch_boss', opts: { boss: 'serpent' }, requires: 'serpent', name: '天蛇討伐', glyph: '蛇', desc: '天蛇ヴァルナを最速で討て（タイムアタック）' },
  { id: 'forbidden', mode: 'ch_forbidden', name: '禁術縛り', glyph: '縛', desc: '決められた魔法だけで解く6つの物理パズル' },
  { id: 'tameshigiri', mode: 'ch_tameshigiri', name: '試し斬り', glyph: '斬', desc: '指示どおりの太刀筋で巻藁と青竹を斬れ。刃筋・速さ・正確さで採点' },
];

/** Is a challenge playable in this build? (boss types are registered by another subsystem) */
export function challengeAvailable(game, c) {
  if (!c.requires) return true;
  const types = game.actors?.types;
  return !!(types && typeof types.has === 'function' && types.has(c.requires));
}

export const medalLabel = (i) => (i >= 0 && MEDALS[i] ? MEDALS[i].label : '—');
/** Best medal stored for a challenge key (−1 = none). */
export function bestMedal(modes, key) { const v = modes.record(`challenge:${key}:medal`); return typeof v === 'number' ? v - 1 : -1; }

/**
 * Store records + notify progress for a finished run. Returns { medal, newRecord, best }.
 * value: score (higher) or seconds (higher=false). cleared=false: a failed run (records nothing but the note).
 */
export function reportChallenge(mode, { key, value, thresholds, higher = true, cleared = true }) {
  const m = mode.modes;
  const medal = cleared ? medalFor(value, thresholds, higher) : -1;
  const v = Math.round(value * 100) / 100;
  let newRecord = false;
  if (cleared) newRecord = m.setRecord(`challenge:${key}:${higher ? 'score' : 'time'}`, v, higher);
  // Progress stores the medal (detecting a NEW medal for the full medal XP) and grants the XP itself.
  // It writes `:score` as higher-is-better 最高点, so the value is sent only for cleared score challenges
  // (time challenges keep their own `:time` record; failed runs record nothing).
  const payload = { id: key, medal: medal >= 0 ? MEDALS[medal].id : null };
  if (cleared && higher) payload.score = v;
  mode.note('challenge', payload);
  // after the note: keeps the in-memory fallback in sync when progress is missing (a no-op when progress stored it)
  if (medal >= 0) m.setRecord(`challenge:${key}:medal`, medal + 1, true);
  if (medal >= 2) mode.note('challengeGold', { id: key });
  return { medal, newRecord, best: m.record(`challenge:${key}:${higher ? 'score' : 'time'}`) };
}

/** "銅 3,000 ・ 銀 8,000 ・ …" */
export function thresholdLine(thresholds, higher = true) {
  return MEDALS.map((md, i) => `${md.label} ${higher ? formatNum(thresholds[i]) : formatTime(thresholds[i])}`).join('  ・  ');
}

/** Standard result buttons of a challenge. */
export function challengeButtons(mode, retryOpts = null) {
  const m = mode.modes;
  return [
    { label: 'もう一度', action: () => m.restart(retryOpts) },
    { label: '試練一覧', action: () => m.start('challenge') },
    { label: 'モード選択に戻る', action: () => m.start('title') },
  ];
}

// ------------------------------------------------------------------------------------------ loadout helpers
/** Remember the local caster's loadout (restored by restoreLoadout on exit). */
export function saveLoadout(game) {
  const c = game.spells?.localCaster;
  return c && c.loadout ? { left: c.loadout.left, right: c.loadout.right } : null;
}
export function restoreLoadout(game, saved) {
  const c = game.spells?.localCaster;
  if (!c || !saved || typeof c.setSpell !== 'function') return;
  for (const side of ['left', 'right']) if (saved[side] && c.loadout?.[side] !== saved[side]) { try { c.setSpell(side, saved[side]); } catch (e) { /* ignore */ } }
}
/** First id of the list that is registered (arsenal entries with core fallbacks). */
export function pickSpell(game, ...ids) {
  const defs = game.spells?.defs;
  for (const id of ids) if (id && defs && typeof defs.has === 'function' && defs.has(id)) return id;
  return ids[ids.length - 1] || null;
}
export function spellName(game, id) { return game.spells?.defs?.get?.(id)?.name || id || '—'; }

// ------------------------------------------------------------------------------------------ timed base
/**
 * Base of the timed single-player challenges (壊し屋, 的当て, 禁術縛り):
 * intro banner → 3-2-1 countdown (casting blocked) → play for `limit` seconds → end(cleared) → result panel.
 * Subclasses implement setup() (spawns), onPlay(dt), resultInfo() → { key, value, thresholds, higher, cleared, lines }.
 */
export class TimedChallenge extends Mode {
  constructor(game, modes) {
    super(game, modes);
    this.skyMood = 'day'; this.musicScene = 'combat';
    this.limit = 60; this.score = 0; this.left = 0; this.casts = 0;
    this._hudT = 0; this._saved = null;
  }

  enter(opts) {
    const g = this.game;
    this._saved = saveLoadout(g);
    this.left = this.limit;
    this.setState('intro');
    try { this.setup(opts); } catch (e) { g.reportError(`challenge.setup ${this.id}`, e); }
    this.modes.worldDirty = true;
    this.banner(this.label, this.introText || '', 2.6);
    this.objective(this.introText || '');
    this.modes.hud.set({ title: this.label, sub: this.introText || '', lives: null, score: null, timer: this.limit });
    this.listen('spell:cast', (e) => { if (e && e.caster === g.spells?.localCaster && this.state === 'play') this.casts++; });
    this.intensity(0.2);
    this.countdown(g.testMode ? 0.2 : 3, { go: 'はじめ！', onDone: () => { this.setState('play'); this.onStart?.(); } });
  }

  exit() { restoreLoadout(this.game, this._saved); }

  update(dt) {
    if (this.ended || this.state !== 'play') return;
    this.left = Math.max(0, this.limit - this.stateTime);
    try { this.onPlay(dt); } catch (e) { this.game.reportError(`challenge.play ${this.id}`, e); }
    if (this.ended) return;
    this._hudT -= dt;
    if (this._hudT <= 0) { this._hudT = 0.2; this.modes.hud.set({ timer: this.left, sub: this.hudText() }); }
    if (this.left <= 0) this.end(this.timeoutClears !== false);
  }

  hudText() { return `スコア ${formatNum(this.score)}`; }
  setup() {}
  onPlay() {}

  /** Finish the run (cleared: the goal was met / the timer ran out on a score challenge). */
  end(cleared = true) {
    if (this.ended) return;
    const info = this.resultInfo(cleared);
    const rep = reportChallenge(this, info);
    this.finish({ outcome: cleared ? 'victory' : 'defeat', mode: this.id, score: info.value, medal: rep.medal, cleared, newRecord: rep.newRecord });
    this.blockCasting(true);
    this.dismissEnemies();                    // casting is blocked now: remaining enemies must not attack behind the panel
    this.slowMo(0.8, 0.3);
    this.stinger(cleared ? 'victory' : 'defeat');
    this.sfx(cleared ? 'victory' : 'defeat', null, { volume: 0.8 });
    this.banner(cleared ? (rep.medal >= 0 ? `${medalLabel(rep.medal)}メダル` : '終了') : '失敗', info.bannerSub || '', 3);
    this.objective('');
    this.modes.hud.set({ timer: null });
    const lines = (info.lines || []).slice();
    lines.push(rep.medal >= 0 ? `獲得メダル  ${medalLabel(rep.medal)}${rep.newRecord ? '  ★新記録' : ''}` : 'メダルなし');
    lines.push(thresholdLine(info.thresholds, info.higher !== false));
    this.after(this.game.testMode ? 0.1 : 2.2, () => this.showPanel({ title: this.label, subtitle: cleared ? '試練完了' : '試練失敗', lines, buttons: this.resultButtons?.(cleared) || challengeButtons(this) }));
  }
}
