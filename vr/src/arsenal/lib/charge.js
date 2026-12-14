// H6 — two-hand charge gestures (kiln_heart, pressure_bubble, tectonic_lift, sound_wall, thunder_roar).
//
// PURE state machine (unit tested): chargeState() -> st, chargeStep(st, o, inp, dt, ev) -> ev
//   inp: { held (trigger(s) held), released (trigger let go this frame), gap (hand separation m, or null on desktop),
//          closing (m/s, + = hands approaching), push (m/s: the slower hand's speed along the aim), vy (m/s: the lower of
//          the two hands' vertical speeds), rise (m: mean hand height above the press height), t (game time) }
//   ev (reset by chargeStep): { stage (new stage index or -1), release, overheat, cancel, clap, slam, burst }
//   modes (o.mode):
//     'stages' charge time runs while held with the gap inside [gapMin, gapMax] (no gap = always); every
//              o.stages[i] crossed -> ev.stage = i + 1; t >= o.overheat -> ev.overheat (done); push >= o.pushSpeed
//              (2 m/s) or released with stage >= 1 -> ev.release; released at stage 0 -> ev.cancel
//     'gap'    st.gap follows the hands (desktop: o.gapStart -> o.gapMin over o.squeezeTime); hands pulled apart faster
//              than o.burstSpeed (1.5 m/s) after 0.2 s, released, or o.maxTime (6 s) -> ev.release (ev.burst = true for
//              the pull-apart)
//     'lift'   st.lift = clamp(rise, 0, o.maxLift); vy < -o.slamSpeed (2.5) -> ev.slam; released -> ev.release
//     'clap'   closing > o.clapSpeed (1.5) with gap < o.clapGap (0.16) -> ev.clap (re-arms once the gap > 0.3 m)
//   st: { phase 'idle'|'charging'|'done', t (charge time), age, stage, gap, gapPrev, lift, closing, clapArmed }
//
// GAME factory: twoHandCharge(o) -> hooks { press, hold, release, cancel } (spread into the def)
//   o: { mode, stages [s...], overheat (s), gapMin, gapMax, pushSpeed, burstSpeed, gapStart, squeezeTime, maxTime,
//        maxLift, slamSpeed, clapSpeed, clapGap, bothTriggers (VR: the other hand's trigger must be held too, default
//        true for 'stages' / 'gap' / 'lift'),
//        onStart(ctx, st), onStage(ctx, i, st), onFrame(ctx, st, dt), onRelease(ctx, st, ev), onOverheat(ctx, st),
//        onCancel(ctx, st), onClap(ctx, point, speed, st), onSlam(ctx, st) }
//   Desktop and AI casters: hold time drives 'stages'; 'gap' squeezes on a timer; 'lift' follows the head pitch
//   (looking up 0.5 rad = 1 m) and the other mouse button (other hand's trigger) slams; 'clap' claps at press.
//   ctx.state.charge (0..1) is kept for the HUD crystal. Hands: ctx.hand / ctx.otherHand (pos, vel, aimDir).
import * as THREE from 'three';
import { desktop } from './core.js';

export const CHARGE_DEFAULTS = {
  mode: 'stages', stages: [0.8, 1.8, 3.0], overheat: Infinity, gapMin: 0.06, gapMax: 0.3, pushSpeed: 2,
  burstSpeed: 1.5, gapStart: 0.6, squeezeTime: 1.5, maxTime: 6, maxLift: 1, slamSpeed: 2.5, clapSpeed: 1.5, clapGap: 0.16,
};

export function chargeState() {
  return { phase: 'idle', t: 0, age: 0, stage: 0, gap: 0, gapPrev: -1, lift: 0, closing: 0, clapArmed: true, lastClap: -9 };
}
function resetEv(ev) { ev.stage = -1; ev.release = false; ev.overheat = false; ev.cancel = false; ev.clap = false; ev.slam = false; ev.burst = false; return ev; }
export function chargeEvents() { return resetEv({}); }

/** Start a charge cycle (press). */
export function chargeStart(st, gap = null) {
  st.phase = 'charging'; st.t = 0; st.age = 0; st.stage = 0; st.lift = 0; st.closing = 0;
  st.gap = gap ?? 0; st.gapPrev = gap ?? -1; st.clapArmed = true;
  return st;
}

/** Advance one frame. o: merged options (CHARGE_DEFAULTS + def options). */
export function chargeStep(st, o, inp, dt, ev) {
  resetEv(ev);
  if (st.phase !== 'charging') return ev;
  st.age += dt;
  const mode = o.mode;
  if (inp.gap !== null && inp.gap !== undefined) st.gap = inp.gap;
  st.closing = inp.closing || 0;
  if (mode === 'stages') {
    const gapOk = inp.gap === null || inp.gap === undefined || (inp.gap >= o.gapMin && inp.gap <= o.gapMax);
    if (inp.held && gapOk) st.t += dt;
    const S = o.stages;
    let s = 0; while (s < S.length && st.t >= S[s]) s++;
    if (s > st.stage) { st.stage = s; ev.stage = s; }
    if (st.t >= o.overheat) { ev.overheat = true; st.phase = 'done'; return ev; }
    if (st.stage >= 1 && (inp.push || 0) >= o.pushSpeed) { ev.release = true; st.phase = 'done'; return ev; }
    if (inp.released || !inp.held) {
      if (st.stage >= 1) ev.release = true; else ev.cancel = true;
      st.phase = 'done';
    }
    return ev;
  }
  if (mode === 'gap') {
    st.t += dt;
    if (inp.gap === null || inp.gap === undefined) {             // desktop / AI: squeeze on a timer
      const k = Math.min(1, st.t / o.squeezeTime);
      st.gap = o.gapStart + (o.gapMin - o.gapStart) * k;
    }
    const apart = -(inp.closing || 0);
    if (st.age > 0.2 && apart >= o.burstSpeed) { ev.release = true; ev.burst = true; st.phase = 'done'; return ev; }
    if (inp.released || !inp.held || st.t >= o.maxTime) { ev.release = true; st.phase = 'done'; }
    return ev;
  }
  if (mode === 'lift') {
    st.t += dt;
    const r = inp.rise || 0;
    st.lift = r < 0 ? 0 : r > o.maxLift ? o.maxLift : r;
    if ((inp.vy ?? 0) < -o.slamSpeed && st.age > 0.15) { ev.slam = true; st.phase = 'done'; return ev; }
    if (inp.released || !inp.held) { ev.release = true; st.phase = 'done'; }
    return ev;
  }
  if (mode === 'clap') {
    st.t += dt;
    const gap = inp.gap;
    if (gap !== null && gap !== undefined) {
      if (gap > 0.3) st.clapArmed = true;
      if (st.clapArmed && gap < o.clapGap && (inp.closing || 0) > o.clapSpeed) { ev.clap = true; st.clapArmed = false; st.lastClap = st.t; }
    }
    if (inp.released || !inp.held) { ev.release = true; st.phase = 'done'; }
    return ev;
  }
  return ev;
}

// ------------------------------------------------------------------------------------------------- game factory
const _m = new THREE.Vector3(), _p = new THREE.Vector3();

class ChargeHand {
  constructor() { this.st = chargeState(); this.ev = chargeEvents(); this.inp = { held: false, released: false, gap: null, closing: 0, push: 0, vy: 0, rise: 0, t: 0 }; this.y0 = 0; this.pitch0 = 0; }
}

function headPitch(ctx) { const f = ctx.game.rig?.headForward; return f ? Math.asin(Math.max(-1, Math.min(1, f.y))) : 0; }

export function twoHandCharge(opts = {}) {
  const o = { ...CHARGE_DEFAULTS, ...opts };
  if (o.bothTriggers === undefined) o.bothTriggers = o.mode !== 'clap';
  const H = (ctx) => ctx.state._chg || (ctx.state._chg = new ChargeHand());
  const timeMode = (ctx) => desktop(ctx) || !ctx.local || !ctx.otherHand;
  function read(ctx, c, dt, released) {
    const inp = c.inp, h = ctx.hand, oh = ctx.otherHand;
    const trig = h?.buttons?.trigger;
    inp.released = released; inp.t = ctx.game.time.now;
    if (timeMode(ctx)) {
      inp.held = !released && (trig ? trig.pressed !== false : true);
      inp.gap = null; inp.closing = 0; inp.push = 0; inp.vy = 0;
      if (o.mode === 'lift') {
        inp.rise = ctx.local ? (headPitch(ctx) - c.pitch0) * 2 : c.st.t * 0.5;
        const ot = oh?.buttons?.trigger;
        if (ot && ot.fresh && desktop(ctx)) inp.vy = -99;          // other mouse button = slam
      } else inp.rise = 0;
      return inp;
    }
    const ot = oh.buttons?.trigger;
    inp.held = !released && (!o.bothTriggers || !ot || ot.pressed !== false);
    const gap = h.pos.distanceTo(oh.pos);
    inp.closing = c.st.gapPrev >= 0 && dt > 0 ? (c.st.gapPrev - gap) / dt : 0;
    c.st.gapPrev = gap;
    inp.gap = gap;
    const ad = h.aimDir;
    inp.push = Math.min(h.vel.dot(ad), oh.vel.dot(ad));
    inp.vy = Math.min(h.vel.y, oh.vel.y);
    inp.rise = (h.pos.y + oh.pos.y) * 0.5 - c.y0;
    return inp;
  }
  function fire(ctx, c) {
    const ev = c.ev, st = c.st;
    if (ev.stage > 0) o.onStage?.(ctx, ev.stage, st);
    if (ev.clap) {
      const h = ctx.hand, oh = ctx.otherHand;
      if (oh && !timeMode(ctx)) _p.addVectors(h.pos, oh.pos).multiplyScalar(0.5); else _p.copy(h.pos);
      o.onClap?.(ctx, _p, st.closing, st);
    }
    if (ev.overheat) o.onOverheat?.(ctx, st);
    if (ev.slam) o.onSlam?.(ctx, st);
    if (ev.release) o.onRelease?.(ctx, st, ev);
    if (ev.cancel) o.onCancel?.(ctx, st);
    const S = o.stages;
    ctx.state.charge = o.mode === 'stages' ? Math.min(1, st.t / (S[S.length - 1] || 1)) : o.mode === 'lift' ? st.lift / (o.maxLift || 1) : Math.min(1, st.t / (o.maxTime || 6));
  }
  return {
    press(ctx) {
      const c = H(ctx);
      const tm = timeMode(ctx);
      chargeStart(c.st, tm ? null : ctx.hand.pos.distanceTo(ctx.otherHand.pos));
      c.y0 = tm ? 0 : (ctx.hand.pos.y + ctx.otherHand.pos.y) * 0.5;
      c.pitch0 = ctx.local ? headPitch(ctx) : 0;
      o.onStart?.(ctx, c.st);
      if (o.mode === 'clap' && tm) { c.ev.clap = true; _p.copy(ctx.hand.pos); o.onClap?.(ctx, _p, 0, c.st); }
    },
    hold(ctx, dt) {
      const c = ctx.state._chg;
      if (!c || c.st.phase !== 'charging') return;
      chargeStep(c.st, o, read(ctx, c, dt, false), dt, c.ev);
      if (c.st.phase === 'charging') o.onFrame?.(ctx, c.st, dt);
      fire(ctx, c);
      if (c.st.phase === 'done') ctx.finish?.();
    },
    release(ctx) {
      const c = ctx.state._chg;
      if (!c || c.st.phase !== 'charging') { ctx.state.charge = 0; return; }
      chargeStep(c.st, o, read(ctx, c, 0, true), 0, c.ev);
      fire(ctx, c);
      ctx.state.charge = 0;
    },
    cancel(ctx) {
      const c = ctx.state._chg;
      if (c && c.st.phase === 'charging') { c.st.phase = 'done'; o.onCancel?.(ctx, c.st); }
      ctx.state.charge = 0;
    },
  };
}
