// Gore system shell: game.gore (docs/CONTRACTS.md "Gore"). Design: gore levels, budgets, and the single surface that
// weapons, spells, the sandbox and mods call for blood, wounds, strikes and cut reports.
//
// This file is the SHELL. The features live in modules that register themselves here, so their packages never have
// to rewrite this file:
//   gore.register('blood', mod)      src/gore/blood.js      bleedAt, bleedFrom, stopBleed, splat, pool, bloodNear, consume
//   gore.register('wounds', mod)     src/gore/wounds.js     wound, smear, bloodyWeapon
//   gore.register('strike', mod)     src/gore/Gore strike   strike(target, opts, out)
//   gore.register('creatures', mod)  src/gore/creatures.js  bodyOf, registerBodyClass, hitFx
//   gore.register('report', mod)     src/gore/report.js     cut report / 'gore:cut'
// Every module method is optional. Lifecycle methods Gore calls on every registered module (in registration order):
//   init(gore)                  once, at register time (or at Gore.init if registered before)
//   update(dt)                  every simulated frame (after sever.update)
//   clear(what)                 'all' | 'blood' | 'pieces' | 'wounds' | 'corpses'
//   setLevel(level, prev)       after the level changed (caps / cfg already updated)
//   stats(out)                  add counters to the stats object (blood, emitters, decals, pools, corpses, wounds, ...)
// With no module registered each public method is a cheap no-op that returns the documented empty value.
//
// The level is cosmetic and local (never sent): gameplay of cuts (hand disabled, limb loss, death) is level-independent.
import { GORE, GORE_LEVELS, goreCaps, goreLevel, legacyDismember, dismemberToGore, normLevel } from './levels.js';
import { Blood } from './blood.js';
import { Wounds } from './wounds.js';
import { Strike } from './strike.js';
import { Creatures } from './creatures.js';
import { Report } from './report.js';
import { FleshKit } from './fleshkit.js';

export { GORE, GORE_LEVELS, goreCaps, goreLevel, legacyDismember };

/** Tunables later packages read (strike thresholds etc. are added by their packages). */
export const TUNE = {
  strike: {
    cutSpeed: 2.4,      // m/s blade speed needed to cut (VR)
    edgeMin: 0.55,      // edge alignment 1 - |flat . dir|
    practice: { cutSpeed: 2.4, edgeMin: 0.55 },
  },
};

const EMPTY_STRIKE = () => ({ cut: false, lethal: false, parts: [], wound: 0, point: null });

export class Gore {
  constructor(game, opts = {}) {
    this.game = game;
    this.tune = TUNE;
    this.modules = {};             // name -> module
    this._mods = [];               // registration order
    this._inited = false;
    this._lv = 'standard';
    this.cfg = GORE.standard;
    this.caps = {};
    this._sg = undefined; this._sd = undefined;   // last seen settings.gore / settings.dismember
    this._strikeOut = EMPTY_STRIKE();
    this._stats = { level: 'standard', blood: 0, emitters: 0, decals: 0, pools: 0, flesh: 0, small: 0, corpses: 0, wounds: 0, cutMs: 0, lastCut: null };
    this._sync(true);
    // the feature modules of the gore packages (stubs until their packages fill them in); opts.modules === false: none
    if (opts.modules !== false) {
      this.register('blood', new Blood(game, this));
      this.register('wounds', new Wounds(game, this));
      this.register('strike', new Strike(game, this));
      this.register('creatures', new Creatures(game, this));
      this.register('report', new Report(game, this));
      this.register('fleshkit', new FleshKit(game, this));          // G9: bone cores + viscera of 'flesh' chunk creatures
    }
  }

  init() {
    this._inited = true;
    const ev = this.game.events;
    ev?.on?.('perf:guard', () => this._recaps());
    ev?.on?.('mode:start', () => this.clear('all'));
    ev?.on?.('world:reset', () => this.clear('all'));
    for (const m of this._mods) this._initMod(m);
  }

  // ================================================================== level
  /** 'off' | 'magic' | 'standard' | 'max'. Follows settings: a direct (legacy) write of settings.dismember is honoured. */
  get level() {
    const s = this.game.settings;
    if (s && (s.gore !== this._sg || s.dismember !== this._sd)) this._sync(false);
    return this._lv;
  }

  /** Reconcile settings.gore and the legacy mirror settings.dismember (whichever changed wins). */
  _sync(first) {
    const s = this.game.settings;
    if (!s) return;
    let lv;
    const goreChanged = s.gore !== this._sg, disChanged = s.dismember !== this._sd;
    if (first) lv = goreLevel(s);
    else if (disChanged && !goreChanged) {
      // legacy writer (old code / tests): keep 'max' while the mirror still says 'full'
      lv = dismemberToGore(s.dismember);
      if (lv === 'standard' && this._lv === 'max') lv = 'max';
    } else lv = normLevel(s.gore);
    s.gore = lv;
    s.dismember = legacyDismember(lv);
    this._sg = s.gore; this._sd = s.dismember;
    const prev = this._lv;
    this._lv = lv;
    this.cfg = GORE[lv];
    this._recaps();
    if (!first && prev !== lv) this._levelChanged(prev);
  }

  _recaps() {
    const g = this.game;
    goreCaps(this._lv, g.qualityName, g.perfGuard?.level | 0, this.caps);
  }

  /** Player choice (settings UI, sandbox): applies at once, persists, clears blood when lowering (+ pieces at off). */
  setLevel(level) {
    const lv = normLevel(level), g = this.game, s = g.settings;
    const prev = this.level;
    if (s) { s.gore = lv; s.dismember = legacyDismember(lv); this._sg = s.gore; this._sd = s.dismember; }
    if (lv === prev) return lv;
    this._lv = lv; this.cfg = GORE[lv];
    this._recaps();
    const rank = GORE_LEVELS.indexOf(lv), prank = GORE_LEVELS.indexOf(prev);
    if (rank < prank) this.clear(lv === 'off' ? 'all' : 'blood');
    try { g.saveSettings?.(); } catch (e) { /* ignore */ }
    this._levelChanged(prev);
    return lv;
  }

  _levelChanged(prev) {
    for (const m of this._mods) if (typeof m.setLevel === 'function') this._call(m, 'setLevel', this._lv, prev);
    this.game.events?.emit?.('gore:level', { level: this._lv, prev });
  }

  // ================================================================== modules
  /** Plug a feature module in (see the header). Re-registering a name replaces the previous module. */
  register(name, mod) {
    if (!name || !mod) return null;
    const old = this.modules[name];
    if (old) this._mods.splice(this._mods.indexOf(old), 1);
    this.modules[name] = mod;
    this._mods.push(mod);
    if (this._inited) this._initMod(mod);
    return mod;
  }

  _initMod(m) { if (typeof m.init === 'function') this._call(m, 'init', this); }

  _call(m, method, a, b, c, d) {
    try { return m[method](a, b, c, d); } catch (e) { this.game.reportError?.(`gore.${method}`, e); return undefined; }
  }

  _fn(name, method) {
    const m = this.modules[name];
    return m && typeof m[method] === 'function' ? m : null;
  }

  // ================================================================== strikes (G6)
  /**
   * A weapon / blade reached a body. opts (section 2.7 of the design): { kind 'slash'|'stab'|'blunt', a, b, pa, pb,
   * dir, speed, axis, flat, sharp, damage, owner, authority, model }. Returns a REUSED object
   * { cut, lethal, parts, wound, point } (read it synchronously).
   */
  strike(target, opts) {
    const o = this._strikeOut;
    o.cut = false; o.lethal = false; o.parts.length = 0; o.wound = 0; o.point = null;
    const m = this._fn('strike', 'strike');
    if (m && target) { try { m.strike(target, opts || {}, o); } catch (e) { this.game.reportError?.('gore.strike', e); } }
    return o;
  }

  /**
   * Contact point of a blade segment a..b (world) on target, written to out (the touched part's surface on a human
   * avatar, else the aim point). Call before damaging the target: that hit's 'damage' event then adds no automatic
   * wound (gore.strike places the exact one). Returns the part index or -1.
   */
  contact(target, a, b, out) {
    const m = this._fn('strike', 'contact');
    if (m && target) { try { return m.contact(target, a, b, out); } catch (e) { this.game.reportError?.('gore.contact', e); } }
    if (target) { if (target.getAimPoint) target.getAimPoint(out); else out.copy(target.center || target.position); }
    return -1;
  }

  /** Hit feedback at the real contact point; picks blood / ichor / chips / motes by body class and level. */
  hitFx(target, point, dir, k = 1) {
    const m = this._fn('creatures', 'hitFx');
    if (m) { try { if (m.hitFx(target, point, dir, k) !== false) return; } catch (e) { this.game.reportError?.('gore.hitFx', e); } }
    if (point) this.game.particles?.burst?.('bloodless', point, 0.7 * k, dir);
  }

  // ================================================================== blood (G5)
  bleedAt(point, dir, amount = 1, kind = 'red') {
    if (!this.cfg.blood) return;
    const m = this._fn('blood', 'bleedAt'); if (m) this._call(m, 'bleedAt', point, dir, amount, kind);
  }
  /** Attached emitter (stump, wound, piece cap). Returns a handle or -1. */
  bleedFrom(host, localPoint, localDir, opts) {
    if (!this.cfg.blood) return -1;
    const m = this._fn('blood', 'bleedFrom');
    if (!m) return -1;
    try { const h = m.bleedFrom(host, localPoint, localDir, opts); return h ?? -1; } catch (e) { this.game.reportError?.('gore.bleedFrom', e); return -1; }
  }
  stopBleed(handle) { const m = this._fn('blood', 'stopBleed'); if (m && handle >= 0) this._call(m, 'stopBleed', handle); }
  splat(point, normal, radius, kind = 'red', opts) {
    if (!this.cfg.blood) return;
    const m = this._fn('blood', 'splat');
    if (m) { try { m.splat(point, normal, radius, kind, opts); } catch (e) { this.game.reportError?.('gore.splat', e); } }
  }
  pool(point, volume, kind = 'red') {
    const m = this._fn('blood', 'pool'); if (m) this._call(m, 'pool', point, volume, kind);   // virtual at off / magic (2.16)
  }
  /** Litres of spilled blood within radius (works at every level: pools are simulated even when not drawn). */
  bloodNear(point, radius) { const m = this._fn('blood', 'bloodNear'); return m ? (this._call(m, 'bloodNear', point, radius) || 0) : 0; }
  /** Removes up to maxLitres of spilled blood within radius; returns the litres removed. */
  consume(point, radius, maxLitres) {
    const m = this._fn('blood', 'consume');
    if (!m) return 0;
    try { return m.consume(point, radius, maxLitres) || 0; } catch (e) { this.game.reportError?.('gore.consume', e); return 0; }
  }

  // ================================================================== wounds (G6)
  /** 'slash' | 'stab' | 'burn' | 'bruise' on a living body. Returns true when a wound was placed. */
  wound(target, kind, worldPoint, worldDir, size = 1) {
    if (!this.cfg.wound) return false;
    const m = this._fn('wounds', 'wound');
    if (!m) return false;
    try { return !!m.wound(target, kind, worldPoint, worldDir, size); } catch (e) { this.game.reportError?.('gore.wound', e); return false; }
  }
  smear(target, part, amount) {
    if (!this.cfg.wound) return;
    const m = this._fn('wounds', 'smear'); if (m) this._call(m, 'smear', target, part, amount);
  }
  bloodyWeapon(model, amount) {
    if (!this.cfg.blood) return;
    const m = this._fn('wounds', 'bloodyWeapon'); if (m) this._call(m, 'bloodyWeapon', model, amount);
  }

  // ================================================================== creatures (G8)
  /** Body class row of an actor ({ bleed, hit, cut, wounds }). Default before G8: avatars are human, the rest stone. */
  bodyOf(actor) {
    const m = this._fn('creatures', 'bodyOf');
    if (m) { try { const r = m.bodyOf(actor); if (r) return r; } catch (e) { this.game.reportError?.('gore.bodyOf', e); } }
    return actor && actor.avatar ? DEFAULT_BODY.human : DEFAULT_BODY.stone;
  }
  registerBodyClass(typeId, cls) {
    const m = this._fn('creatures', 'registerBodyClass');
    if (m) return this._call(m, 'registerBodyClass', typeId, cls);
    return undefined;
  }

  // ================================================================== housekeeping
  /** 'all' | 'blood' | 'pieces' | 'wounds' | 'corpses'. 'all' / 'pieces' also remove flesh pieces (sever.clear). */
  clear(what = 'all') {
    for (const m of this._mods) if (typeof m.clear === 'function') this._call(m, 'clear', what);
    if (what === 'all' || what === 'pieces') { const sv = this.game.sever; if (sv && !sv.__null) { try { sv.clear?.(); } catch (e) { this.game.reportError?.('gore.clear', e); } } }
  }

  /** Reused stats object. */
  stats() {
    const o = this._stats;
    o.level = this.level;
    o.blood = 0; o.emitters = 0; o.decals = 0; o.pools = 0; o.corpses = 0; o.wounds = 0; o.small = 0;
    const sv = this.game.sever;
    if (sv && !sv.__null && sv.flesh) { o.flesh = sv.flesh.list?.length | 0; o.cutMs = sv.lastMs || 0; } else { o.flesh = 0; }
    for (const m of this._mods) if (typeof m.stats === 'function') this._call(m, 'stats', o);
    return o;
  }

  update(dt) {
    const s = this.game.settings;
    if (s && (s.gore !== this._sg || s.dismember !== this._sd)) this._sync(false);
    const mods = this._mods;
    for (let i = 0; i < mods.length; i++) { const m = mods[i]; if (typeof m.update === 'function') this._call(m, 'update', dt); }
  }
}

/** Fallback body classes until src/gore/creatures.js registers (same rows as its BODY table). */
export const DEFAULT_BODY = Object.freeze({
  human: Object.freeze({ bleed: 'red', hit: 'bloodBurst', cut: 'anatomy', wounds: true }),
  stone: Object.freeze({ bleed: null, hit: 'stoneChips', cut: 'chunk', wounds: false }),
});
