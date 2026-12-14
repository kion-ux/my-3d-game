// SpellCaster: per-hand equipment state machine driven ONLY by the HandLike interface
// (pos, quat, aimPos, aimDir, vel, speed, buttons.trigger/grip {pressed, active, fresh, up}, haptic(),
// optional pastPosition()). The local player, AI rivals and anything else with "hands" use the same
// class; AI owners can drive a VirtualHand (below). All mana / ult / cooldown / fizzle handling is
// generic: equipment defs only implement behaviour hooks (see the API header in Spells.js).
import * as THREE from 'three';
import { Button } from '../core/Rig.js';
import * as kit from './kit.js';

const SIDES = ['right', 'left'];
const OTHER = { right: 'left', left: 'right' };
const _v = new THREE.Vector3();
const _v2 = new THREE.Vector3();

// ------------------------------------------------------------------------------------ VirtualHand
/**
 * HandLike for AI / scripted casters. Drive it with setPose(pos, aimDir) and press(name, down) every
 * frame, then call update(dt) (computes vel/speed and keeps a short pose history for swing gestures).
 */
export class VirtualHand {
  constructor(side = 'right') {
    this.side = side;
    this.connected = true;
    this.pos = new THREE.Vector3();
    this.quat = new THREE.Quaternion();
    this.aimPos = new THREE.Vector3();
    this.aimDir = new THREE.Vector3(0, 0, -1);
    this.aimQuat = new THREE.Quaternion();
    this.vel = new THREE.Vector3();
    this.speed = 0;
    this.buttons = { trigger: new Button(), grip: new Button(), primary: new Button(), secondary: new Button() };
    this._want = { trigger: false, grip: false, primary: false, secondary: false };
    this._prev = new THREE.Vector3();
    this._hasPrev = false;
    this._hist = new Float32Array(16 * 4);
    this._head = 0; this._count = 0; this._time = 0;
  }
  /** Place the hand: world position + aim direction (unit). Orientation follows the aim. */
  setPose(pos, aimDir) {
    this.pos.copy(pos); this.aimPos.copy(pos); this.aimDir.copy(aimDir).normalize();
    _v.copy(this.pos).add(this.aimDir);
    _m.lookAt(this.pos, _v, _up);
    this.quat.setFromRotationMatrix(_m); this.aimQuat.copy(this.quat);
    return this;
  }
  /** Request a button state; applied at the next update(dt). */
  press(name, down = true) { if (name in this._want) this._want[name] = !!down; return this; }
  update(dt) {
    this._time += dt;
    for (const k in this._want) this.buttons[k].set(this._want[k], this._want[k] ? 1 : 0, dt);
    if (this._hasPrev && dt > 0) {
      _v.copy(this.pos).sub(this._prev).divideScalar(dt);
      if (_v.lengthSq() > 1600) _v.setLength(40);
      this.vel.lerp(_v, 1 - Math.exp(-dt * 30));
    }
    this.speed = this.vel.length();
    this._prev.copy(this.pos); this._hasPrev = true;
    const h = this._hist, i = this._head * 4;
    h[i] = this.pos.x; h[i + 1] = this.pos.y; h[i + 2] = this.pos.z; h[i + 3] = this._time;
    this._head = (this._head + 1) % 16; if (this._count < 16) this._count++;
  }
  pastPosition(secondsAgo, out) {
    const h = this._hist;
    let best = -1;
    for (let k = 1; k <= this._count; k++) {
      const idx = ((this._head - k) % 16 + 16) % 16;
      best = idx;
      if (this._time - h[idx * 4 + 3] >= secondsAgo) break;
    }
    if (best < 0) return out.copy(this.pos);
    return out.set(h[best * 4], h[best * 4 + 1], h[best * 4 + 2]);
  }
  resetHistory() { this._count = 0; this._hasPrev = false; this.vel.set(0, 0, 0); this.speed = 0; }
  haptic() {}
}
const _m = new THREE.Matrix4();
const _up = new THREE.Vector3(0, 1, 0);

// ------------------------------------------------------------------------------------ HandCtx
/** Per-hand context handed to every behaviour hook (persistent object; `state` is reset on equip). */
export class HandCtx {
  constructor(caster, side) {
    this.game = caster.game;
    this.spells = caster.spells;
    this.caster = caster;
    this.owner = caster.owner;
    this.side = side;                 // 'right' | 'left' | 'both' (fusion)
    this.hand = null;                 // HandLike (this frame)
    this.otherHand = null;
    this.def = null;
    this.state = {};                  // per-hand scratch, reset on equip (hooks own it; `charge` 0..1 is shown by HandView/UI)
    this.active = false;              // a trigger cycle is in progress (press .. release)
    this.t = 0;                       // seconds since press
    this.pending = 0;                 // fusion wait window (local caster)
    this.inFusion = false;
    this.cancelled = false;           // release() called because of a cancel (do not cast)
    this.starved = false;             // channel ran out of mana
    this.committed = false;
    this.authority = true;            // damage authority (false only for network replays)
    this.local = false;               // the local player's caster
    this.inExecute = false;           // inside def.execute (kit calls do not auto-broadcast)
    this.pressAt = -99; this.castAt = -99; this.fizzleAt = -99; this.fizzleReason = '';
    this.payload = { spellId: '', side, origin: new THREE.Vector3(), dir: new THREE.Vector3(0, 0, -1), power: 1, extra: null, owner: null, caster: null, remote: false };
  }
  get kit() { return kit; }
  /** Spend the def's cost (or `cost`), consume ult for ult defs, start the cooldown (def.cooldown, or `cooldown` s when
   *  given). false = cannot afford. */
  commit(cost, cooldown) { return this.caster._commit(this, cost, cooldown); }
  /** Spend mana without starting a cooldown (channels). false = not enough. */
  drain(amount) { return this.caster._spend(amount); }
  /** Failed cast feedback (haptic + sound + dim crystal) and end the trigger cycle. */
  fizzle(reason = 'mana') { this.caster._fizzle(this, reason); }
  /** End the trigger cycle now (no further hold/release calls until the next press). */
  finish() { this.active = false; }
  /** Execute the def (def.execute) with a payload, emit 'spell:cast' and broadcast to the network. */
  cast(origin, dir, power = 1, extra = null) { return this.caster._cast(this, origin, dir, power, extra); }
  haptic(intensity, ms) { if (this.hand && this.hand.haptic) this.hand.haptic(intensity, ms); }
  sound(name, pos, opts) { return this.game.audio?.play?.(name, pos || (this.hand ? this.hand.pos : null), opts); }
  /** Hand position pushed `forward` metres along the aim (spawn point for projectiles). */
  origin(out, forward = 0.12) { return kit.originOf(this, out, forward); }
  /** Aim direction with gentle aim assist (cone `assistDeg`) toward hostile combatants. */
  aim(out, assistDeg = 6, range = 60) { return kit.aimDir(this, out, assistDeg, range); }
}

// ------------------------------------------------------------------------------------ SpellCaster
export class SpellCaster {
  /**
   * @param spells  the Spells system
   * @param owner   Combatant (spendMana?, mana?, ult?, addUlt?, team, alive)
   * @param provider { hands: { left: HandLike, right: HandLike } }
   */
  constructor(spells, owner, provider, opts = {}) {
    this.spells = spells;
    this.game = spells.game;
    this.owner = owner;
    this.provider = provider;
    this.isLocal = !!opts.local;
    this.enabled = true;
    this.fusionEnabled = !!opts.fusion;
    this.loadout = { left: null, right: null };
    this.cooldowns = { left: 0, right: 0 };         // seconds remaining, per hand
    this.cooldownMax = { left: 1, right: 1 };
    this._cdEnd = new Map();                        // def id -> {end, max} of entries swapped out mid-cooldown
    this.ctx = { left: new HandCtx(this, 'left'), right: new HandCtx(this, 'right') };
    this.ctx.left.local = this.ctx.right.local = this.isLocal;
    this.fusionCtx = new HandCtx(this, 'both');
    this.fusionCtx.local = this.isLocal;
    this.fusion = null;                             // { def, t, cost } while armed
    this.lastCast = null;                           // last payload (debug/tests)
    this.cooldownRate = 1;                          // cooldowns tick x this (spell time helpers: timefx.setCooldownRate)
  }

  get hands() { return this.provider.hands; }

  /** Equip any registered id on a hand. Returns false for unknown ids. */
  setSpell(side, id) {
    const def = this.spells.defs.get(id);
    if (!def || (side !== 'left' && side !== 'right')) return false;
    const ctx = this.ctx[side];
    if (ctx.def === def) return true;
    if (ctx.active) this._cancel(ctx);
    if (ctx.def && ctx.def.unequip) this._call(ctx.def.unequip, ctx);
    // cooldowns belong to the entry: remember the old one's remaining time, restore the new one's
    const now = this.game.time.now;
    if (ctx.def && this.cooldowns[side] > 0) this._cdEnd.set(ctx.def.id, { end: now + this.cooldowns[side], max: this.cooldownMax[side] });
    const cd = this._cdEnd.get(id);
    this.cooldowns[side] = cd ? Math.max(0, cd.end - now) : 0;
    this.cooldownMax[side] = cd ? cd.max : 1;
    ctx.def = def; ctx.state = {}; ctx.pending = 0; ctx.inFusion = false;
    this.loadout[side] = id;
    // a two-handed item takes over the other hand's trigger: end that hand's cycle (ward, charge loop) now
    if (def.twoHanded) { const o = this.ctx[OTHER[side]]; if (o.active) this._cancel(o); o.pending = 0; }
    ctx.hand = this.provider.hands[side] || null; ctx.otherHand = this.provider.hands[OTHER[side]] || null;
    if (def.equip) this._call(def.equip, ctx);
    if (ctx.hand && ctx.hand.haptic) ctx.hand.haptic(0.2, 25);
    this.game.events.emit('spell:equip', { caster: this, owner: this.owner, side, spellId: id });
    if (this.isLocal) this.spells._onLocalEquip(side, id);
    return true;
  }

  /** UI helper: what a hand shows. */
  info(side) {
    const c = this.ctx[side];
    return { def: c.def, active: c.active, charge: c.state.charge || 0, cooldown: this.cooldowns[side], cooldownMax: this.cooldownMax[side], affordable: this.canAfford(c.def) };
  }
  cooldownFrac(side) { const m = this.cooldownMax[side] || 1; return Math.min(1, this.cooldowns[side] / m); }
  canAfford(def) {
    if (!def) return false;
    const o = this.owner;
    if (def.ult && (o.ult ?? 1) < 1 - 1e-6) return false;
    const c = def.costMode === 'channel' ? (def.cost || 0) * 0.25 : (def.cost || 0);
    return c <= 0 || o.infiniteMana || o.mana === undefined || o.mana >= c;
  }

  update(dt) {
    const g = this.game, hands = this.provider.hands;
    const blocked = !this.enabled || !this.owner.alive || (this.isLocal && !!g.ui?.isMenuOpen?.())
      || this.owner.timeScale === 0 || this.owner.status?.stasis > 0 || this.owner.status?.daze > 0;   // spell statuses (status.js)
    // input pre-pass (def.input): runs for BOTH hands before fusion detection and the trigger loop, so an entry can
    // claim (consume) a button of either hand this frame (e.g. rift: the other mouse button releases traced strokes)
    if (!blocked) {
      for (let s = 0; s < 2; s++) {
        const side = SIDES[s], c = this.ctx[side], h = hands[side];
        if (!c.def || !c.def.input || !h || h.connected === false || this.owner.handDisabled?.[side] > 0) continue;
        c.hand = h; c.otherHand = hands[OTHER[side]] || null;
        this._call(c.def.input, c, dt);
      }
    }
    if (!blocked && !this.fusion) this._detectFusion(hands);
    for (let s = 0; s < 2; s++) {
      const side = SIDES[s], ctx = this.ctx[side];
      const hand = hands[side];
      ctx.hand = hand || null; ctx.otherHand = hands[OTHER[side]] || null;
      if (this.cooldowns[side] > 0) this.cooldowns[side] = Math.max(0, this.cooldowns[side] - dt * this.cooldownRate);
      if (!hand || hand.connected === false || blocked || this.owner.handDisabled?.[side] > 0) {   // handDisabled: severed arm
        if (ctx.active) this._cancel(ctx);
        ctx.pending = 0;
        continue;
      }
      const def = ctx.def;
      if (!def) continue;
      if (def.update) this._call(def.update, ctx, dt);
      // a two-handed item on the other hand owns this hand's trigger
      const otherDef = this.ctx[OTHER[side]].def;
      if (otherDef && otherDef.twoHanded && !def.twoHanded) { if (ctx.active) this._cancel(ctx); ctx.pending = 0; continue; }
      const trig = hand.buttons && hand.buttons.trigger;
      if (!trig) continue;
      if (ctx.inFusion) { if (!trig.pressed) ctx.inFusion = false; continue; }
      if (ctx.pending > 0) {
        ctx.pending -= dt;
        if (ctx.pending <= 0) {
          ctx.pending = 0;
          this._press(ctx);
          if (ctx.active && !trig.active) this._release(ctx);
        }
        continue;
      }
      if (!ctx.active) {
        if (trig.fresh) {
          const other = this.ctx[OTHER[side]];
          // XR: with the hands together, wait a moment for the other trigger (fusion gesture)
          if (g.rig?.isXR && this._fusionPair(ctx, other)) {
            if (other.pending > 0) this._armFusion();
            else if (this._handsTogether()) ctx.pending = 0.18;
            else this._press(ctx);
          } else this._press(ctx);
        }
      } else if (trig.active) {
        ctx.t += dt;
        if (def.costMode === 'channel' && def.cost > 0 && !this._spend(def.cost * dt)) {
          ctx.starved = true; this._release(ctx); continue;
        }
        if (def.hold) this._call(def.hold, ctx, dt);
      } else {
        this._release(ctx);
      }
    }
    // an armed fusion dies with a menu / death / a severed arm (it must not cast from a blocked hand)
    if (this.fusion && (blocked || this.owner.handDisabled?.left > 0 || this.owner.handDisabled?.right > 0)) {
      this._fizzle(this.ctx.right, 'fusion'); this.fusion = null;
    }
    if (this.fusion) this._updateFusion(dt);
  }

  // ------------------------------------------------------------------ cycle
  _press(ctx) {
    const def = ctx.def, g = this.game, o = this.owner;
    if (!def) return;
    if (g.telekinesis?.isHolding?.(ctx.hand)) return;          // trigger throws the held object instead
    if (this.cooldowns[ctx.side] > 0) { this._fizzle(ctx, 'cooldown'); return; }
    // an armed ult (its meter was spent at cast and its follow-up press is free, e.g. white_zero_hour's snap) skips the
    // ult and cost checks for that press
    const armed = !!def.ult && !!def.ultArmed?.(ctx);
    if (def.ult && (o.ult ?? 1) < 1 - 1e-6 && !armed) { this._fizzle(ctx, 'ult'); return; }
    const mode = def.costMode || 'press';
    if (mode === 'press' && !armed) {
      if (!this._commit(ctx)) { this._fizzle(ctx, 'mana'); return; }
    } else if (!armed && !this.canAfford(def)) { this._fizzle(ctx, 'mana'); return; }
    ctx.active = true; ctx.t = 0; ctx.cancelled = false; ctx.starved = false; ctx.committed = mode === 'press';
    ctx.pressAt = g.time.now;
    if (ctx.hand && ctx.hand.haptic) ctx.hand.haptic(0.22, 16);
    if (def.press) this._call(def.press, ctx);
  }

  _release(ctx) {
    if (!ctx.active) return;
    ctx.active = false;
    const def = ctx.def;
    if (def && def.release) this._call(def.release, ctx);
    if (def && def.costMode === 'channel' && !ctx.cancelled) { this.cooldowns[ctx.side] = def.cooldown ?? 0.2; this.cooldownMax[ctx.side] = this.cooldowns[ctx.side] || 1; }
  }

  _cancel(ctx) {
    if (!ctx.active) return;
    ctx.active = false; ctx.cancelled = true;
    const def = ctx.def;
    if (def && def.cancel) this._call(def.cancel, ctx);
    else if (def && def.release) this._call(def.release, ctx);
  }

  /** Cancel every active hand (e.g. on death / mode change). */
  cancelAll() { for (const s of SIDES) this._cancel(this.ctx[s]); this.fusion = null; }

  _commit(ctx, cost, cooldown) {
    const def = ctx.def, o = this.owner;
    if (!def) return false;
    if (def.ult) {
      if ((o.ult ?? 1) < 1 - 1e-6) return false;
      if (typeof o.addUlt === 'function') o.addUlt(-1); else if (o.ult !== undefined) o.ult = 0;
    }
    const c = cost ?? def.cost ?? 0;
    if (c > 0 && !this._spend(c)) return false;
    const side = ctx.side === 'both' ? null : ctx.side;
    const cd = Number.isFinite(cooldown) ? cooldown : def.cooldown ?? 0.2;
    if (side) { this.cooldowns[side] = cd; this.cooldownMax[side] = cd || 1; }
    else { this.cooldowns.left = this.cooldowns.right = cd; this.cooldownMax.left = this.cooldownMax.right = cd || 1; }
    ctx.committed = true;
    return true;
  }

  _spend(amount) {
    const o = this.owner;
    if (amount <= 0) return true;
    return typeof o.spendMana === 'function' ? !!o.spendMana(amount) : true;
  }

  _fizzle(ctx, reason) {
    const g = this.game;
    ctx.fizzleAt = g.time.now; ctx.fizzleReason = reason;
    ctx.active = false;
    if (ctx.hand && ctx.hand.haptic) { ctx.hand.haptic(0.35, 25); }
    if (this.isLocal) g.audio?.play?.('fizzle', ctx.hand ? ctx.hand.pos : null, { volume: 0.5 });
    g.events.emit('spell:fizzle', { caster: this, owner: this.owner, side: ctx.side, spellId: ctx.def?.id, reason });
  }

  _cast(ctx, origin, dir, power, extra) {
    const g = this.game, def = ctx.def;
    const pl = ctx.payload;
    pl.spellId = def.id; pl.side = ctx.side; pl.origin.copy(origin); pl.dir.copy(dir);
    if (pl.dir.lengthSq() < 1e-8) pl.dir.set(0, 0, -1); else pl.dir.normalize();
    pl.power = power; pl.extra = extra; pl.owner = this.owner; pl.caster = this; pl.remote = false;
    ctx.castAt = g.time.now;
    this.lastCast = pl;
    if (def.execute) {
      ctx.inExecute = true;
      try { def.execute(ctx, pl); } catch (e) { g.reportError(`spell ${def.id}.execute`, e); }
      ctx.inExecute = false;
    }
    g.events.emit('spell:cast', pl);
    if (this.isLocal) { try { g.net?.broadcastCast?.(pl); } catch (e) { g.reportError('net.broadcastCast', e); } }
    return pl;
  }

  _call(fn, ctx, dt) {
    try { fn.call(ctx.def, ctx, dt); } catch (e) { this.game.reportError(`spell ${ctx.def?.id} hook`, e); }
  }

  // ------------------------------------------------------------------ fusion (local caster)
  _fusionPair(a, b) {
    return this.fusionEnabled && a.def && b.def && a.def.kind === 'spell' && b.def.kind === 'spell' && !b.active && !b.inFusion;
  }
  /**
   * Fusion start without input delay: both triggers pressed on the same frame (hands together in XR), or
   * (flat) the second trigger pressed within 0.25 s while the first hand has not cast yet (it is cancelled).
   */
  _detectFusion(hands) {
    if (!this.fusionEnabled) return;
    const R = this.ctx.right, L = this.ctx.left;
    if (!R.def || !L.def || R.def.kind !== 'spell' || L.def.kind !== 'spell' || R.inFusion || L.inFusion) return;
    const tr = hands.right?.buttons?.trigger, tl = hands.left?.buttons?.trigger;
    if (!tr || !tl || !this._handsTogether()) return;
    // fusions respect both hands' cooldowns (an active hand's cooldown, if any, was started by its own press)
    if ((!R.active && this.cooldowns.right > 0) || (!L.active && this.cooldowns.left > 0)) return;
    const g = this.game, now = g.time.now;
    if (tr.fresh && tl.fresh) {
      if (R.active) this._cancel(R);
      if (L.active) this._cancel(L);
      this._armFusion(true);
      return;
    }
    if (g.rig?.isXR) return;
    const late = (first, fresh) => fresh && first.active && now - first.pressAt < 0.25 && first.castAt < first.pressAt;
    if (late(L, tr.fresh) || late(R, tl.fresh)) {
      if (R.active) this._cancel(R);
      if (L.active) this._cancel(L);
      this._armFusion(true);
    }
  }
  _handsTogether() {
    const g = this.game, h = this.provider.hands;
    if (!g.rig?.isXR) return true;                       // flat: chord (both buttons within the window)
    return h.left && h.right && h.left.pos.distanceTo(h.right.pos) < 0.3;
  }
  /** cdChecked: the caller already checked the cooldowns (before cancelling hands that just committed). */
  _armFusion(cdChecked = false) {
    const R = this.ctx.right, L = this.ctx.left;
    R.pending = L.pending = 0;
    const fdef = this.spells.findFusion(R.def.id, L.def.id);
    if (!fdef) { this._press(R); this._press(L); return; }
    if (!cdChecked && (this.cooldowns.right > 0 || this.cooldowns.left > 0)) {
      // swallow both triggers so they do not fall through to single casts
      this._fizzle(R, 'cooldown'); this._fizzle(L, 'cooldown'); R.inFusion = L.inFusion = true; return;
    }
    const cost = typeof fdef.costFor === 'function' ? fdef.costFor(R.def, L.def) : (fdef.cost || 0);
    const o = this.owner;
    const can = cost <= 0 || o.infiniteMana || o.mana === undefined || o.mana >= cost;
    if (fdef.available && fdef.available(R.def, L.def) === false) { this._press(R); this._press(L); return; }   // not fusable: cast both normally
    R.inFusion = L.inFusion = true;
    if (!can) { this._fizzle(R, 'mana'); this._fizzle(L, 'mana'); R.inFusion = L.inFusion = true; return; }
    this.fusion = { def: fdef, t: 0, cost, right: R.def, left: L.def };
    const hr = this.provider.hands.right, hl = this.provider.hands.left;
    hr?.haptic?.(0.5, 40); hl?.haptic?.(0.5, 40);
    this.game.audio?.play?.('fusion_charge', hr ? hr.pos : null, { volume: 0.7 });
  }
  _updateFusion(dt) {
    const f = this.fusion, g = this.game, h = this.provider.hands;
    const R = h.right, L = h.left;
    if (!R || !L) { this.fusion = null; return; }
    f.t += dt;
    const both = R.buttons.trigger.active && L.buttons.trigger.active;
    // visual: a growing orb between the hands with a crackling bridge
    this.spells.drawFusionCharge?.(R, L, f);
    let cast = false, cancel = false;
    if (g.rig?.isXR) {
      if (R.pos.distanceTo(L.pos) > 0.5 && f.t > 0.08) cast = true;
      else if (!both) cancel = true;
    } else if (!both) cast = true;
    if (cancel) { this._fizzle(this.ctx.right, 'fusion'); this.fusion = null; return; }
    if (!cast) return;
    const fc = this.fusionCtx;
    fc.def = f.def; fc.hand = R; fc.otherHand = L; fc.state = fc.state || {};
    this.fusion = null;
    if (!this._commit(fc, f.cost)) { this._fizzle(this.ctx.right, 'mana'); return; }
    const origin = _v.addVectors(R.pos, L.pos).multiplyScalar(0.5);
    const dir = _v2.addVectors(R.aimDir, L.aimDir);
    if (dir.lengthSq() < 1e-4) dir.copy(R.aimDir);
    dir.normalize();
    kit.assistDir(g, this.owner, origin, dir, 6, 60, dir);
    R.haptic?.(0.9, 90); L.haptic?.(0.9, 90);
    const extra = { right: f.right.id, left: f.left.id };
    if (f.def.prepare) { try { f.def.prepare(fc, extra); } catch (e) { g.reportError(`fusion ${f.def.id}.prepare`, e); } }
    this._cast(fc, origin, dir, 1, extra);
  }
}
