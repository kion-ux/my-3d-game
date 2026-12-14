// 試練「試し斬り」 (mode 'ch_tameshigiri', design sandbox.md 2.8.5 / SB11): on the arena's dojo deck, 10 orders (お題),
// one practice target each, judged by the 試し斬り system (game.sandbox.tame, src/sandbox/tameshigiri.js).
// Score = sum of the order scores (0-100 each; the last order up to 200) x final streak multiplier (1 + 0.1 x streak,
// max 2.0): about 2,200 at most. Medals 銅 500 / 銀 900 / 金 1300 / 極 1650, record 'challenge:tameshigiri:score'.
// A blade is equipped at the start (the first arsenal blade with a cut config; the dojo rack next to the deck offers
// others). Spell cuts do not score here.
//   mode.order (0-based index) · mode.phase 'wait' | 'order' | 'gap' | 'done' · mode.target · mode.orderScores
import * as THREE from 'three';
import { TimedChallenge, pickSpell } from './common.js';
import { formatNum } from '../waves.js';
import { TAME_TEXT } from '../../ui/strings.js';
import { multiName } from '../../sandbox/judge.js';

const TT = TAME_TEXT.ch;
export const TAME_THRESHOLDS = [500, 900, 1300, 1650];
/** The 10 orders: target, wanted cut, time (s), special rule. */
export const TAME_ORDERS = [
  { target: 'tame.mat', wanted: { name: 'kesa', tilt: 45 }, time: 8 },
  { target: 'tame.mat', wanted: { name: 'gyaku_kesa', tilt: 45 }, time: 8 },
  { target: 'tame.mat', wanted: { name: 'yoko', tilt: 0 }, time: 8 },
  { target: 'tame.bamboo', wanted: { name: 'kesa', tilt: 30 }, time: 8 },
  { target: 'tame.matwide', wanted: null, time: 8, rule: 'two' },
  { target: 'tame.rope', wanted: null, time: 8, rule: 'rope' },
  { target: 'tame.mat3', wanted: null, time: 8, rule: 'multi', multi: 3 },
  { target: 'tame.bamboo5', wanted: { name: 'yoko', tilt: 0 }, time: 8, rule: 'multi', multi: 5 },
  { target: 'tame.mat', wanted: { name: 'kiriage' }, time: 8 },
  { target: 'tame.figure', wanted: null, time: 5, rule: 'free' },
].map((o, i) => ({ ...o, text: TT.orders[i] }));
const GAP = 1.5;
const BLADES = ['haze_ichimonji_katana', 'gale_sabre', 'prairie_fire_blade', 'twin_fang_daggers'];

/** Score of one order from its judged blade cuts (pure; unit-testable). */
export function orderScore(order, cuts) {
  const blade = cuts.filter((c) => !c.spell && !c.body);
  if (!blade.length) return 0;
  const first = blade[0];
  switch (order.rule) {
    case 'two': {
      // two cuts within 3 s, 3 pieces
      const second = blade.find((c, i) => i > 0 && c.t - first.t <= 3);
      if (!second) return Math.round(first.score * 0.5);
      return Math.round(((first.score + second.score) / 2) * (second.pieces >= 3 ? 1 : 0.6));
    }
    case 'rope': return first.rope && !first.disc ? first.score : 0;
    case 'multi': return Math.round(first.score * Math.min(1, (first.multi || 1) / order.multi));
    case 'free': { let s = 0; for (let i = 0; i < Math.min(4, blade.length); i++) s += blade[i].score * 0.5; return Math.round(s); }
    default: return first.score;
  }
}
/** Does an order end early (enough cuts)? */
const orderDone = (order, cuts) => {
  const n = cuts.filter((c) => !c.spell && !c.body).length;
  return order.rule === 'two' ? n >= 2 : order.rule === 'free' ? n >= 4 : n >= 1;
};

export class TameshigiriChallenge extends TimedChallenge {
  static id = 'ch_tameshigiri';
  static map = 'arena';
  constructor(game, modes) {
    super(game, modes);
    this.label = `試練「${TT.name}」`; this.limit = 150;
    this.introText = TT.desc;
    this.timeoutClears = true;
    this.order = -1; this.phase = 'wait'; this.target = null; this.orderScores = []; this.orderRanks = [];
    this._cuts = []; this._t = 0; this.best = null; this.mult = 1;
  }

  /** The player stands on the deck's arena edge facing the targets. */
  playerSpawn() {
    const d = this.game.worldgen?.layoutPoints?.dojo;
    return d ? { pos: new THREE.Vector3(d.x, d.y, d.z), yaw: d.yaw ?? Math.PI / 2 } : super.playerSpawn();
  }

  get tame() { return this.game.sandbox?.tame || null; }

  setup() {
    const g = this.game, tm = this.tame;
    if (!tm) return;
    tm.clear(); tm.autoDojo = false;
    tm.respawnDelay = 0;                        // the challenge places every target itself
    tm.streak.streak = 0; tm.streak.best = 0; tm.streak.total = 0; tm.streak.cuts = 0; tm.streak.lastT = -1e9;
    tm.log.length = 0;
    const L = tm.dojoLayout();
    this.front = L ? L.front.clone() : g.player.position.clone().add(new THREE.Vector3(0, 0, -1.3));
    this.frontYaw = Math.PI / 2;
    if (L) { tm._boardFixed = L.board; try { if (g.sandbox.registry.get('core:rack.blade')) g.sandbox.placeAt('core:rack.blade', L.rack, -Math.PI / 2, { quiet: true, now: true }); } catch (e) { g.reportError('tame.rack', e); } }
    const c = g.spells?.localCaster;
    const blade = pickSpell(g, ...BLADES);
    if (c && blade && g.spells.defs.has(blade)) { try { c.setSpell('right', blade); } catch (e) { /* keep */ } }
    this.listen('tame:judged', (e) => { if (e && e.target === this.target && this.phase === 'order') this._cuts.push(e.result); });
  }

  exit() {
    const tm = this.tame;
    if (tm) { tm.course = null; tm.respawnDelay = null; tm.autoDojo = true; tm.clear(); }
    super.exit();
  }

  onStart() { this._next(); }

  _next() {
    const tm = this.tame;
    if (this.target && tm) tm.remove(this.target);
    this.target = null;
    this.order++;
    if (this.order >= TAME_ORDERS.length) { this.phase = 'done'; this._finishRun(); return; }
    const o = TAME_ORDERS[this.order];
    this._cuts = [];
    this.phase = 'order'; this._t = o.time;
    if (tm) {
      tm.course = o.wanted ? { wanted: o.wanted } : null;
      this.target = tm.spawn(o.target, this.front, this.frontYaw, { respawn: false });
    }
    const line = TT.order(this.order + 1, TAME_ORDERS.length, o.text);
    this.objective(line);
    this.banner(o.text, `${this.order + 1} / ${TAME_ORDERS.length}`, 1.4);
    this.sfx('ui_click', null, { volume: 0.6 });
  }

  _closeOrder() {
    const o = TAME_ORDERS[this.order];
    const s = orderScore(o, this._cuts);
    this.orderScores.push(s);
    const best = this._cuts.reduce((b, c) => (!b || c.score > b.score ? c : b), null);
    this.orderRanks.push(this._cuts.length ? (best ? best.rank : '—') : '—');
    if (best && (!this.best || best.score > this.best.score)) this.best = { ...best, order: this.order };
    if (!this._cuts.length) this.banner(TT.timeUp, '', 1);
    this.phase = 'gap'; this._t = GAP;
  }

  onPlay(dt) {
    if (this.phase === 'order') {
      this._t -= dt;
      const o = TAME_ORDERS[this.order];
      if (orderDone(o, this._cuts)) {
        // wait for the free order's clock / let the last cut's readout show, then close
        if (o.rule !== 'free' || this._cuts.length >= 4) { this._closeOrder(); return; }
      }
      if (this._t <= 0) this._closeOrder();
    } else if (this.phase === 'gap') {
      this._t -= dt;
      if (this._t <= 0) this._next();
    }
    const tm = this.tame;
    this.score = this.orderScores.reduce((a, b) => a + b, 0);
    this.mult = 1 + 0.1 * Math.min(tm ? tm.streak.streak : 0, 10);
  }

  hudText() {
    const tm = this.tame, st = tm ? tm.streak.streak : 0;
    return `${TT.total} ${formatNum(this.score)}${st > 1 ? `  ・  ${TAME_TEXT.streak(st)}（×${this.mult.toFixed(1)}）` : ''}`;
  }

  _finishRun() { this.end(true); }

  resultInfo() {
    const tm = this.tame;
    const mult = 1 + 0.1 * Math.min(tm ? tm.streak.streak : 0, 10);
    const sum = this.orderScores.reduce((a, b) => a + b, 0);
    const value = Math.round(sum * mult);
    this.finalScore = value;
    const ranks = TAME_ORDERS.map((o, i) => `${i + 1}.${this.orderRanks[i] || '—'}`).join(' ');
    const b = this.best;
    const lines = [`${TT.total} ${formatNum(sum)} × ${mult.toFixed(1)} = ${formatNum(value)}`, ranks];
    if (b) lines.push(`${TT.best}：${TT.orders[b.order]} ${b.label || ''} ${Math.round(b.tilt)}° ${b.speed ? `${b.speed.toFixed(1)} m/s` : ''} ${b.multi > 1 ? multiName(b.multi) : ''} ${b.rank}`.replace(/\s+/g, ' ').trim());
    return { key: 'tameshigiri', value, thresholds: TAME_THRESHOLDS, higher: true, cleared: true, bannerSub: `${TT.total} ${formatNum(value)}`, lines };
  }
}
