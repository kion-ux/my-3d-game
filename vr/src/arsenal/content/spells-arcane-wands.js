// Arcane spells + elemental wands (arsenal content; see docs/ARSENAL-IMPL.md):
//   star_chasers        追  paint up to 6 marks with the aim ray, release a homing volley
//   transmute_touch     変  turn wall blocks into straw (thatch) or iron
//   revel_of_rubble     宴  conducted debris: loose pieces hover and stone the hostile you point at
//   echo_ring           分  floating gate that splits projectiles passing through it
//   sprouting_wand      草  paint grass, flick up to make it stab as blades
//   heat_haze_wand      日  bank sunlight motes, fire darts or one lance
//   sky_brush_wand      筆  draw a stroke in the air; it becomes the bullet pattern
//   thunder_caller_rod  招  lay strike markers, whip down to call the bolts
//   reverse_sky_wand    導  brand a hostile; your shots and throws curve toward it
import * as THREE from 'three';
import {
  makeModel, kit, desktop, tracked, ticks, resetTicks, ready, lock, locked, now, rollOf, heldPose, gripPoint,
  forEachCombatant, hurt, shove, burst, glow, line, hapticPulse, aimSurface, pieceAlive, headOf, kick, clamp,
} from '../lib/index.js';

const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _p = new THREE.Vector3(), _v = new THREE.Vector3();
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _t = new THREE.Vector3(), _h = new THREE.Vector3();
const _lv = new THREE.Vector3(), _imp = new THREE.Vector3(), _n = new THREE.Vector3(), _u = new THREE.Vector3();
const _q = new THREE.Quaternion();
const UP = new THREE.Vector3(0, 1, 0);
const col = (c) => new THREE.Color(c);

// ------------------------------------------------------------------------------------------ shared helpers
/** Aim ray: desktop = camera + crosshair, VR / AI = hand aim. */
function aimRay(ctx, o, d) {
  const g = ctx.game;
  if (desktop(ctx) && g.rig) { o.copy(g.rig.head); d.copy(g.rig.headForward); }
  else { o.copy(ctx.hand.aimPos); d.copy(ctx.hand.aimDir); }
  return o;
}
/** Living combatant hostile to owner nearest to [x,y,z] (within maxD) — resolves payload targets on every peer. */
const _cl = [];
function targetNear(g, owner, arr, maxD = 2.5) {
  _t.set(arr[0], arr[1], arr[2]);
  const list = kit.combatantsCopy(g, _cl);
  let best = null, bd = maxD;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (!c.alive || c === owner || (owner && !g.isHostile(owner, c))) continue;
    kit.aimPointOf(c, _h);
    const d = _h.distanceTo(_t);
    if (d < bd) { bd = d; best = c; }
  }
  return best;
}
const r3 = (v) => Math.round(v * 1000) / 1000;
/** Ribbon circle (per-frame, no allocation). */
function ringLine(ctx, c, n, r, color, width = 0.02, alpha = 0.8, phase = 0, segs = 20) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib) return;
  _u.copy(Math.abs(n.y) > 0.9 ? _lv.set(1, 0, 0) : UP).cross(n).normalize();   // tangent a
  _imp.crossVectors(n, _u).normalize();                                          // tangent b
  rib.start();
  for (let i = 0; i <= segs; i++) {
    const a = phase + (i / segs) * Math.PI * 2;
    const x = c.x + (_u.x * Math.cos(a) + _imp.x * Math.sin(a)) * r;
    const y = c.y + (_u.y * Math.cos(a) + _imp.y * Math.sin(a)) * r;
    const z = c.z + (_u.z * Math.cos(a) + _imp.z * Math.sin(a)) * r;
    rib.point(x, y, z, width, color.r, color.g, color.b, alpha, 0.6);
  }
  rib.end();
}
function emit(g, type, pos, n, opts) { g.particles?.emit?.(type, pos, n, opts); }
function setLinvel(pc, v) { try { pc.body.setLinvel(v, true); return true; } catch (e) { return false; } }
function getLinvel(pc, out) { try { const r = pc.body.linvel(out); if (r && r !== out) out.set(r.x, r.y, r.z); return out; } catch (e) { return null; } }

// ==================================================================================================== star_chasers
// Deviations: lock sound = 'ui_click' rising in pitch (lock_tick n/a), launch = 'whoosh' (missile_swarm n/a);
// reticles are per-frame glow diamonds over the target (a runeCircle per mark per frame would churn the pool);
// explode force 1.5 m/s (spec 150 ÷ 100) with 0 splash damage (the 13 dmg is the direct hit).
// Mana: 6 per mark is drained while painting; release without marks fires one unguided 13 dmg bolt (free).
const SC = { tick: 0.12, cone: 4, range: 40, perMark: 6, maxMarks: 6, perTarget: 3, speed: 18, homing: 0.6, dmg: 13, gap: 0.06 };
const SC_COL = col('#f58ae0'), SC_WHITE = col('#ffe6fa');
const SC_TRAIL = { color: '#f58ae0', width: 0.045, core: 0.7 };
const SC_EXPL = { radius: 1.4, damage: 0, force: 1.5, vfx: 'magic' };
const SC_PART = { type: 'magic', rate: 30, size: [0.03, 0.06], color: '#ffb0f0' };
function scOrb(g, ctx, pos, vel, target) {
  const p = g.projectiles?.spawn?.('custom', pos, vel, ctx.owner, {
    style: 'orb', radius: 0.09, size: 0.08, color: '#ffc8f4', haloColor: '#f58ae0', emissive: 1, gravity: target ? 0 : 0.05,
    homing: target ? SC.homing : 0, life: 3, damage: SC.dmg, dmgType: 'magic', trail: SC_TRAIL, explode: SC_EXPL,
    particles: SC_PART, authority: ctx.authority !== false,
  });
  if (!p) return null;
  p.authority = ctx.authority !== false;
  if (target) { p.homingTarget = target; p.homingT = 3; }
  return p;
}
function scMarksOn(st, c) { let n = 0; for (let i = 0; i < st.marks.length; i++) if (st.marks[i] === c) n++; return n; }
const starChasers = {
  id: 'star_chasers',
  costMode: 'cast',
  equip(ctx) { ctx.state.marks = []; },
  unequip(ctx) { if (ctx.state.marks) ctx.state.marks.length = 0; },
  cancel(ctx) { if (ctx.state.marks) ctx.state.marks.length = 0; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.marks = st.marks || []; st.marks.length = 0; st.charge = 0.1;
    resetTicks(ctx, 'sc');
  },
  hold(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    let n = ticks(ctx, 'sc', SC.tick, dt);
    while (n-- > 0 && st.marks.length < SC.maxMarks) {
      aimRay(ctx, _o, _d);
      const c = kit.assistDir(g, ctx.owner, _o, _d, SC.cone, SC.range, _v) ? kit.lastAssistTarget() : null;
      if (!c || scMarksOn(st, c) >= SC.perTarget) break;
      if (!ctx.drain(SC.perMark)) { if (ready(ctx, 'scMana', 1)) ctx.sound('fizzle', null, { volume: 0.4 }); break; }
      st.marks.push(c);
      ctx.sound('ui_click', null, { volume: 0.6, pitch: 1 + st.marks.length * 0.15 });
      ctx.haptic(0.25 + st.marks.length * 0.05, 18);
      kit.aimPointOf(c, _p); burst(g, 'magicSparkle', _p, 0.35, null, '#f58ae0');
    }
    st.charge = 0.1 + 0.9 * st.marks.length / SC.maxMarks;
    // reticles: rose diamonds stacked over each marked target
    for (let i = 0; i < st.marks.length; i++) {
      const c = st.marks[i]; if (!c.alive) continue;
      kit.aimPointOf(c, _p);
      let idx = 0; for (let m = 0; m < i; m++) if (st.marks[m] === c) idx++;
      _p.y += 0.55 + idx * 0.16;
      glow(ctx, _p, 0.07, SC_COL, 0.95, 0.7);
      glow(ctx, _p, 0.03, SC_WHITE, 1, 1);
    }
    hapticPulse(ctx, 'sc', 0.3, 0.05, 8);
  },
  release(ctx) {
    const st = ctx.state;
    st.charge = 0;
    if (ctx.cancelled) { st.marks.length = 0; return; }
    ctx.commit(0);                                  // cooldown only (mana was paid per mark)
    ctx.origin(_o, 0.12);
    // launch direction: the fling (hand velocity) or an upward arc along the aim
    if (tracked(ctx) && ctx.hand.speed > 1.5) { _d.copy(ctx.hand.vel).normalize(); _d.y += 0.3; _d.normalize(); }
    else { ctx.aim(_d, 4); if (st.marks.length) { _d.y += 0.55; _d.normalize(); } }
    const t = [];
    for (let i = 0; i < st.marks.length; i++) { kit.aimPointOf(st.marks[i], _p); t.push(r3(_p.x), r3(_p.y), r3(_p.z)); }
    st.marks.length = 0;
    if (!t.length) ctx.aim(_d, 6);
    ctx.cast(_o, _d, 1, { t });
    ctx.haptic(0.6, 50);
  },
  execute(ctx, pl) {
    const g = ctx.game, t = pl.extra?.t || [];
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.7, pitch: 1.3 });
    if (!t.length) {
      _v.copy(pl.dir).multiplyScalar(SC.speed * 1.6);
      scOrb(g, ctx, pl.origin, _v, null);
      g.audio?.play?.('magic_generic', pl.origin, { volume: 0.5, pitch: 1.6 });
      return;
    }
    const targets = [];
    for (let i = 0; i < t.length; i += 3) targets.push(targetNear(g, ctx.owner, [t[i], t[i + 1], t[i + 2]]));
    arsenalOptional(g)?.entities?.spawn(ctx, {
      key: 'star_chasers', cap: 4, life: targets.length * SC.gap + 0.4, pos: pl.origin,
      data: { targets, dir: pl.dir.clone(), i: 0, t: 0 },
      update(e, dt) {
        const d = e.data; d.t += dt;
        while (d.i < d.targets.length && d.t >= d.i * SC.gap) {
          const k = d.i - (d.targets.length - 1) / 2;
          _q.setFromAxisAngle(UP, k * 0.14);
          _v.copy(d.dir).applyQuaternion(_q).multiplyScalar(SC.speed);
          _v.y += (d.i % 2) * 1.5;
          const tg = d.targets[d.i];
          scOrb(e.ctx.game, e.ctx, e.pos, _v, tg && tg.alive ? tg : null);
          e.ctx.game.audio?.play?.('magic_generic', e.pos, { volume: 0.35, pitch: 1.8 + d.i * 0.08 });
          d.i++;
        }
        return d.i < d.targets.length;
      },
    });
  },
};
function arsenalOptional(g) { const a = g.arsenal; return a && !a.__null ? a : null; }

// ==================================================================================================== transmute_touch
// Deviations: VR iron = wrist rolled palm-up (|roll| > 110°); desktop tap = straw, hold ≥ 0.4 s = iron (then one
// block per 0.2 s). Sounds: magic_generic glissando + wood_hit (straw) / hammer_hit (iron). The beam is straight
// (vfx.beam non-jagged), the alchemy spiral is a sparkle burst. At most 40 converted blocks alive (fizzle 'full').
const TT = { tick: 0.2, range: 30, cost: 5, max: 40, deskIron: 0.4 };
const TT_COL = 0xe86fd0;
const _converted = [];
const _pendingStructs = new Set();
function ttAlive() {
  let n = 0;
  for (let i = _converted.length - 1; i >= 0; i--) { if (pieceAlive(_converted[i])) n++; else _converted.splice(i, 1); }
  return n;
}
function ttMode(ctx) {
  if (desktop(ctx)) return ctx.t >= TT.deskIron ? 'iron' : 'thatch';
  if (!ctx.local) return 'thatch';
  return Math.abs(rollOf(ctx.hand.quat)) > 1.9 ? 'iron' : 'thatch';
}
function ttTry(ctx, mode, quiet) {
  const g = ctx.game, P = g.pieces; if (!P?.pick) return false;
  aimRay(ctx, _o, _d);
  const pc = P.pick(_o, _d, TT.range);
  if (!pc || !pc.size || !pieceAlive(pc) || pc.combatant || pc.heldBy) { if (!quiet) ctx.fizzle('target'); return false; }
  if (pc.material?.name === mode) return false;
  if (ttAlive() >= TT.max) { if (!quiet) ctx.fizzle('full'); else if (ready(ctx, 'ttFull', 1.5)) ctx.game.ui?.toast?.('変成できる数の上限です', 1.2); return false; }
  if (!ctx.drain(TT.cost)) { ctx.fizzle('mana'); return false; }
  ctx.cast(_o, _d, 1, mode === 'iron' ? TT_IRON : TT_STRAW);
  return true;
}
const TT_IRON = { m: 1 }, TT_STRAW = { m: 0 }, TT_FIN = { fin: 1 };
const transmuteTouch = {
  id: 'transmute_touch',
  costMode: 'cast',
  press(ctx) { ctx.state.n = 0; resetTicks(ctx, 'tt'); ctx.state.charge = 0.2; },
  hold(ctx, dt) {
    const st = ctx.state;
    if (desktop(ctx) && ctx.t < TT.deskIron) { st.charge = 0.2 + 0.8 * ctx.t / TT.deskIron; return; }
    st.charge = 1;
    const n = ticks(ctx, 'tt', TT.tick, dt);
    if (n > 0 && ctx.active) { if (ttTry(ctx, ttMode(ctx), true)) st.n++; }
    // fingertip spiral hint while held
    if (ctx.spells?.fx) {
      ctx.origin(_p, 0.1);
      const a = ctx.t * 14;
      _p.x += Math.cos(a) * 0.025; _p.y += Math.sin(a) * 0.025;
      glow(ctx, _p, 0.03, ttMode(ctx) === 'iron' ? TT_IRONC : TT_ROSE, 0.9, 0.6);
    }
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (ctx.cancelled) { if (st.n) ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, TT_FIN); return; }
    if (desktop(ctx) && ctx.t < TT.deskIron) { if (ttTry(ctx, 'thatch', false)) st.n++; }
    if (st.n) ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, TT_FIN);
  },
  execute(ctx, pl) {
    const g = ctx.game, P = g.pieces, ex = pl.extra || {};
    if (ex.fin) { for (const s of _pendingStructs) { try { P?.finalizeStructure?.(s); } catch (e) { /* removed */ } } _pendingStructs.clear(); return; }
    const pc = P?.pick?.(pl.origin, pl.dir, TT.range);
    if (!pc || !pc.size || !pieceAlive(pc) || pc.combatant) return;
    const mode = ex.m ? 'iron' : 'thatch';
    if (pc.material?.name === mode) return;
    _p.copy(pc.position); const quat = _q.copy(pc.quaternion), size = _a.copy(pc.size);
    const isStatic = !!pc.static, structure = pc.structure || null;
    P.remove(pc);
    const np = P.spawnBox({ pos: _p, quat, size, material: mode, static: isStatic, structure });
    if (np) { _converted.push(np); if (structure) _pendingStructs.add(structure); }
    // feedback
    ctx.origin ? ctx.origin(_o, 0.1) : _o.copy(pl.origin);
    g.vfx?.beam?.(_o, _p, { color: TT_COL, width: 0.04, life: 0.18, jagged: false });
    g.vfx?.flash?.(_p, 0xffffff, 0.5 + size.length() * 0.2, 0.12);
    burst(g, 'magicSparkle', _p, 0.6 + size.length() * 0.2, null, mode === 'iron' ? '#c8d0dc' : '#e8c870');
    g.audio?.play?.('magic_generic', _p, { volume: 0.5, pitch: mode === 'iron' ? 0.9 : 1.7 });
    g.audio?.play?.(mode === 'iron' ? 'hammer_hit' : 'wood_hit', _p, { volume: 0.7, pitch: mode === 'iron' ? 0.8 : 1.4 });
    if (ctx.local) ctx.haptic(mode === 'iron' ? 0.6 : 0.3, 30);
  },
};
const TT_ROSE = col('#e86fd0'), TT_IRONC = col('#c8d0dc');

// ==================================================================================================== revel_of_rubble
// Deviations: the conductor's upbeat is not required (press places the zone where you point; VR and desktop
// alike), launch speed 24 m/s with a gravity lead (spec 28) so impact damage stays mostly under the 45 cap;
// sounds earth_rumble (start), stone_hit knocks, whoosh per shot (rubble_rattle n/a). Pieces held by
// telekinesis are left alone. Clods: 4 earth convex pieces (~85 kg) and a 0.3 m crater when < 3 pieces.
const RR = { range: 30, radius: 7, life: 7, max: 10, minMass: 20, maxMass: 500, every: 0.45, speed: 24 };
const RR_COL = col('#d98cff'), RR_HEX = 0xd98cff;
const RR_MOTE = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.3, 0.9], size: [0.04, 0.08], life: [0.4, 0.8], color: 0xe9a8ff };
const CLOD = new Float32Array([
  -0.2, -0.17, -0.19, 0.21, -0.18, -0.16, 0.18, -0.16, 0.2, -0.19, -0.19, 0.18,
  -0.17, 0.18, -0.2, 0.2, 0.16, -0.18, 0.17, 0.2, 0.19, -0.2, 0.17, 0.16, 0, 0.26, 0, 0, -0.25, 0.02,
]);
function rrTag(g, center, list) {
  const P = g.pieces; if (!P?.forEachInSphere) return;
  P.forEachInSphere(center, RR.radius, (pc) => {
    if (list.length >= RR.max || !pieceAlive(pc) || pc.heldBy || pc.combatant) return;
    if (pc.mass < RR.minMass || pc.mass > RR.maxMass) return;
    if (pc.static && !(pc.rubble && !pc.structure)) return;
    list.push(pc);
  });
}
const revelOfRubble = {
  id: 'revel_of_rubble',
  costMode: 'cast',
  press(ctx) {
    const s = aimSurface(ctx, RR.range);
    if (!s) { ctx.fizzle('target'); return; }
    _p.copy(s.point);
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.haptic(0.6, 60);
    ctx.cast(_p, UP, 1, null);
  },
  execute(ctx, pl) {
    const g = ctx.game, P = g.pieces;
    const list = [];
    rrTag(g, pl.origin, list);
    if (list.length < 3 && P?.spawnConvex) {
      const t = g.terrain;
      if (t && t.inside?.(pl.origin.x, pl.origin.z)) t.crater?.(pl.origin.x, pl.origin.z, 1.6, 0.3, { scorch: 0 });
      for (let i = 0; i < 4; i++) {
        const a = i * Math.PI / 2 + 0.4;
        _p.set(pl.origin.x + Math.cos(a) * 1.1, pl.origin.y + 0.5, pl.origin.z + Math.sin(a) * 1.1);
        if (t) _p.y = Math.max(_p.y, t.heightAt(_p.x, _p.z) + 0.45);
        _v.set(Math.cos(a) * 1.5, 5, Math.sin(a) * 1.5);
        const pc = P.spawnConvex({ points: CLOD, pos: _p, material: 'earth', static: false, linvel: _v });
        if (pc) list.push(pc);
      }
      burst(g, 'dirtSpray', pl.origin, 1.2);
    }
    for (const pc of list) { if (pc.static) P?.makeDynamic?.(pc, null, null, { immediate: true }); pc.thrower = ctx.owner; }
    const rune = g.vfx?.runeCircle?.(_p.copy(pl.origin).addScaledVector(UP, 0.05), UP, 3.5, RR.life, RR_HEX);
    g.audio?.play?.('earth_rumble', pl.origin, { volume: 0.8, pitch: 1.2 });
    g.audio?.play?.('summon', pl.origin, { volume: 0.5, pitch: 1.3 });
    burst(g, 'magicSparkle', pl.origin, 1.2, null, '#d98cff');
    arsenalOptional(g)?.entities?.spawn(ctx, {
      key: 'revel_of_rubble', cap: 2, life: RR.life, pos: pl.origin,
      data: { list, fireT: 0.6, rune, base: pl.origin.y },
      update: rrUpdate,
      end(e) { e.data.rune?.kill?.(); e.data.list.length = 0; },
    });
  },
};
function rrUpdate(e, dt) {
  const d = e.data, g = e.ctx.game, list = d.list;
  for (let i = list.length - 1; i >= 0; i--) {
    const pc = list[i];
    if (!pieceAlive(pc) || pc.heldBy || pc.static) { list.splice(i, 1); continue; }
    // hover target: around the zone at 1.5..3 m, gentle bob
    const a = i * 2.39996 + e.age * 0.6, rr = 1.2 + (i % 3) * 0.9;
    _t.set(e.pos.x + Math.cos(a) * rr, d.base + 1.5 + (i % 4) * 0.5 + Math.sin(e.age * 2 + i) * 0.15, e.pos.z + Math.sin(a) * rr);
    _v.subVectors(_t, pc.position).multiplyScalar(3);
    if (_v.lengthSq() > 64) _v.setLength(8);
    setLinvel(pc, _v);
    if (Math.random() < dt * 3) emit(g, 'magic', pc.position, 1, RR_MOTE);
  }
  d.fireT -= dt;
  if (d.fireT <= 0 && list.length) {
    d.fireT = RR.every;
    const h = e.ctx.hand; if (!h) return true;
    const c = kit.assistDir(g, e.owner, h.aimPos, h.aimDir, 25, 60, _d) ? kit.lastAssistTarget() : null;
    if (!c) { d.fireT = 0.2; return true; }
    // piece nearest the aim ray
    let best = -1, bd = 1e9;
    for (let i = 0; i < list.length; i++) {
      _a.subVectors(list[i].position, h.aimPos);
      const along = Math.max(0, _a.dot(h.aimDir));
      const dist = _a.addScaledVector(h.aimDir, -along).length();
      if (dist < bd) { bd = dist; best = i; }
    }
    const pc = list[best];
    kit.aimPointOf(c, _t);
    _v.subVectors(_t, pc.position);
    const dist = _v.length(), tt = dist / RR.speed;
    _v.normalize().multiplyScalar(RR.speed); _v.y += 0.5 * 9.81 * tt;
    pc.thrower = e.owner;
    setLinvel(pc, _v);
    g.vfx?.beam?.(pc.position, _p.copy(pc.position).addScaledVector(_v, 0.08), { color: RR_HEX, width: 0.05, life: 0.25, jagged: false });
    g.audio?.play?.('whoosh', pc.position, { volume: 0.7, pitch: 0.9 });
    g.audio?.play?.('stone_hit', pc.position, { volume: 0.4, pitch: 1.4 });
    if (e.ctx.local) e.ctx.hand?.haptic?.(0.3, 25);
    list.splice(best, 1);
  }
  glow(e.ctx, _p.copy(e.pos).addScaledVector(UP, 0.3), 0.4, RR_COL, 0.15, 0.1);
  return true;
}

// ==================================================================================================== echo_ring
// Deviations: sound 'magic_generic' high chord (glass chord n/a); clones copy the projectile's options with
// power × 0.6 (scales direct and explosion damage alike), looping flight sounds are not copied. Gate front = the
// caster's side (projectiles crossing along the gate normal are split). Pieces > 8 m/s through the gate: × 1.4 speed.
const ER = { dist: 2, radius: 1.1, life: 12, max: 2, copies: 12, angle: 9 * Math.PI / 180, mul: 0.6, pieceMin: 8, pieceGain: 1.4 };
const ER_COL = col('#ff8fe6'), ER_GOLD = col('#ffd2a0'), ER_HEX = 0xff8fe6;
const _clones = new Map();               // projectile -> seed (pooled objects: seed proves identity)
const ER_KEYS = ['style', 'radius', 'size', 'emissive', 'gravity', 'drag', 'homing', 'bounce', 'pierce', 'life', 'maxDist',
  'trail', 'damage', 'dmgType', 'explode', 'onHit', 'hitSound', 'particles', 'stick', 'spin', 'status', 'mode', 'heat', 'debris', 'well', 'glow'];
function isClone(p) { const s = _clones.get(p); return s !== undefined && s === p.seed; }
/** Per-clone copy of a projectile's data (counters such as bounces / pierces must not be shared with the
 *  original). Shallow, prototype-preserving (fxCtx and class instances keep their methods); arrays / primitives as-is. */
function erData(d) {
  if (!d || typeof d !== 'object' || Array.isArray(d) || d.isObject3D) return d;
  return Object.assign(Object.create(Object.getPrototypeOf(d)), d);
}
function erClone(g, p, vel) {
  const o = { sound: null, light: false, data: erData(p.data), color: p.color, haloColor: p.color2, authority: p.authority };
  for (let i = 0; i < ER_KEYS.length; i++) { const v = p[ER_KEYS[i]]; if (v !== undefined) o[ER_KEYS[i]] = v; }
  o.power = (p.power ?? 1) * ER.mul;
  o.life = Math.max(0.5, (p.life ?? 4) - (p.age ?? 0));
  const c = g.projectiles.spawn(p.type || 'custom', p.pos, vel, p.owner, o);
  if (c) { c.authority = p.authority; _clones.set(c, c.seed); if (_clones.size > 200) { for (const k of _clones.keys()) { _clones.delete(k); if (_clones.size < 150) break; } } }
  return c;
}
function erPlace(ctx, c, n) {
  aimRay(ctx, _o, n);
  if (desktop(ctx)) c.copy(_o).addScaledVector(n, ER.dist + 0.3);
  else c.copy(ctx.hand.pos).addScaledVector(n, ER.dist);
}
const echoRing = {
  id: 'echo_ring',
  costMode: 'cast',
  press(ctx) { ctx.state.charge = 0.3; },
  hold(ctx) {
    erPlace(ctx, _p, _n);
    ringLine(ctx, _p, _n, ER.radius, ER_COL, 0.025, 0.55, ctx.t * 2, 24);
    glow(ctx, _p, 0.25, ER_GOLD, 0.12, 0.1);
    ctx.state.charge = Math.min(1, 0.3 + ctx.t);
  },
  release(ctx) {
    ctx.state.charge = 0;
    if (ctx.cancelled) return;
    erPlace(ctx, _p, _n);
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.haptic(0.5, 40);
    ctx.cast(_p, _n, 1, null);
  },
  execute(ctx, pl) {
    const g = ctx.game;
    const n = pl.dir.clone().normalize();
    const up = new THREE.Vector3(0, 1, 0).addScaledVector(n, -n.y);
    if (up.lengthSq() < 1e-4) up.set(0, 0, 1); up.normalize();
    const rune = g.vfx?.runeCircle?.(pl.origin, n, ER.radius, ER.life, ER_HEX);
    g.audio?.play?.('magic_generic', pl.origin, { volume: 0.6, pitch: 1.4 });
    burst(g, 'magicSparkle', pl.origin, 0.8, null, '#ff8fe6');
    const data = {
      c: pl.origin.clone(), n, up, copies: 0, rune,
      lastS: new Float32Array(256), lastSeed: new Float64Array(256), pcs: new Map(), frame: 0, pieceCb: null,
    };
    const e = arsenalOptional(g)?.entities?.spawn(ctx, {
      key: 'echo_ring', cap: ER.max, life: ER.life, pos: pl.origin, data, update: erUpdate,
      end(en) { en.data.rune?.kill?.(); en.data.pcs.clear(); },
    });
    if (e) data.pieceCb = (pc) => erPiece(e, pc);
  },
};
function erPass(e, point) {
  const g = e.ctx.game;
  burst(g, 'magicSparkle', point, 0.5, null, '#ffd2a0');
  g.vfx?.flash?.(point, ER_HEX, 0.4, 0.1);
  g.audio?.play?.('magic_generic', point, { volume: 0.45, pitch: 2.0 });
}
function erUpdate(e, dt) {
  const d = e.data, g = e.ctx.game, list = g.projectiles?.list;
  d.frame++;
  ringLine(e.ctx, d.c, d.n, ER.radius * 1.03, ER_GOLD, 0.018, 0.5, e.age * 1.5, 20);
  if (list && d.copies < ER.copies) {
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!p.alive || p.parked || isClone(p)) continue;
      const idx = (p.index ?? i) & 255;
      _a.subVectors(p.pos, d.c);
      const s = _a.dot(d.n);
      if (d.lastSeed[idx] !== p.seed) { d.lastSeed[idx] = p.seed; d.lastS[idx] = s; continue; }
      const s0 = d.lastS[idx]; d.lastS[idx] = s;
      if (!(s0 < 0 && s >= 0)) continue;
      // radial distance of the crossing point
      const radial = _a.addScaledVector(d.n, -s).length();
      if (radial > ER.radius) continue;
      for (let k = -1; k <= 1; k += 2) {
        if (d.copies >= ER.copies) break;
        _q.setFromAxisAngle(d.up, k * ER.angle);
        _v.copy(p.vel).applyQuaternion(_q);
        if (erClone(g, p, _v)) d.copies++;
      }
      erPass(e, p.pos);
    }
  }
  // thrown debris through the gate gains speed
  if (d.pieceCb && g.pieces?.forEachInSphere) {
    g.pieces.forEachInSphere(d.c, ER.radius + 1.5, d.pieceCb);
    if ((d.frame & 31) === 0) for (const [k, v] of d.pcs) if (d.frame - v.f > 30) d.pcs.delete(k);
  }
  return true;
}
function erPiece(e, pc) {
  if (pc.static || !pieceAlive(pc)) return;
  const d = e.data;
  _b.subVectors(pc.position, d.c);
  const s = _b.dot(d.n);
  let rec = d.pcs.get(pc);
  if (!rec) { if (d.pcs.size > 64) return; d.pcs.set(pc, { s, f: d.frame, done: false }); return; }
  const s0 = rec.s; rec.s = s; rec.f = d.frame;
  if (rec.done || !(s0 < 0 && s >= 0) || _b.addScaledVector(d.n, -s).length() > ER.radius) return;
  const v = getLinvel(pc, _lv);
  if (!v || v.length() < ER.pieceMin) return;
  rec.done = true;
  v.multiplyScalar(ER.pieceGain);
  setLinvel(pc, v);
  erPass(e, pc.position);
}

// ==================================================================================================== sprouting_wand
// Deviations: painting runs at 4 Hz (terrain edit cap) with 0.2 grass per tick (spec 0.08 per 0.1 s); flick =
// hand rising > 2.2 m/s (VR) within 0.6 s of aiming at ground; desktop double-tap LMB; AI press = burst.
// Burst lift 2 + 4g m/s (velocity change), pieces 4g m/s. Sounds: gust (rustle), slash (shing).
const SW = { range: 25, r: 2.5, burstR: 3.5, paint: 0.2, tick: 0.25, cd: 1.5, flick: 2.2 };
const SW_GREEN = col('#7ed17a'), SW_BUD = col('#c8ff9a');
const SW_MOTE = { dir: new THREE.Vector3(0, 1, 0), spread: 0.8, speed: [0.3, 1.2], size: [0.04, 0.08], life: [0.5, 0.9], color: 0x8ef08a };
const SW_CHIP = { dir: new THREE.Vector3(0, 1, 0), spread: 0.25, speed: [4, 8], size: [0.03, 0.07], life: [0.35, 0.6], color: 0x5fcf4f, gravity: 1 };
const SW_PAINT = { g: 1 }, SW_BURST = { b: 1 };
let _swSum = 0, _swN = 0, _swGrass = null;
const swAcc = (i) => { _swSum += _swGrass[i]; _swN++; };
function swBurst(ctx, at) {
  if (locked(ctx, 'swb')) return false;
  lock(ctx, 'swb', SW.cd);
  ctx.cast(at, UP, 1, SW_BURST);
  kick(ctx, 0.02, -0.4, 0.7, 60);
  return true;
}
const sproutingWand = {
  id: 'sprouting_wand',
  costMode: 'cast',
  equip(ctx) { ctx.state.lg = new THREE.Vector3(); ctx.state.lgT = -9; ctx.state.lastPress = -9; },
  unequip(ctx) { heldPose(ctx, 0); },
  press(ctx) {
    const st = ctx.state, t = now(ctx);
    resetTicks(ctx, 'sw');
    if (!ctx.local) { const p = kit.aimGround(ctx, SW.range); if (p) swBurst(ctx, p); return; }
    if (desktop(ctx) && t - st.lastPress < 0.3) {
      const p = kit.aimGround(ctx, SW.range);
      if (p) swBurst(ctx, p);
      st.lastPress = -9; return;
    }
    st.lastPress = t;
  },
  hold(ctx, dt) {
    const st = ctx.state;
    st.charge = 0.5 + 0.5 * Math.sin(ctx.t * 6) * 0.5;
    const p = kit.aimGround(ctx, SW.range);
    if (!p) return;
    st.lg.copy(p); st.lgT = now(ctx);
    if (ticks(ctx, 'sw', SW.tick, dt) > 0) ctx.cast(p, UP, 1, SW_PAINT);
    if (Math.random() < dt * 25) emit(ctx.game, 'magic', p, 1, SW_MOTE);
    hapticPulse(ctx, 'sw', 0.25, 0.08, 10);
  },
  release(ctx) { ctx.state.charge = 0; },
  update(ctx, dt) {
    const st = ctx.state;
    if (tracked(ctx) && ctx.local && ctx.hand.vel.y > SW.flick && now(ctx) - st.lgT < 0.6) { if (swBurst(ctx, st.lg)) st.lgT = -9; }
    if (ctx.spells?.fx && ctx.local) { gripPoint(ctx, 0, 0.016, -0.335, _p); glow(ctx, _p, 0.03, SW_BUD, 0.8, 0.6); }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, T = g.terrain, p = pl.origin;
    if (pl.extra?.g) {
      if (!T) return;
      T.paint(p.x, p.z, SW.r, 'grass', SW.paint, 'add');
      T.paint(p.x, p.z, SW.r, 'scorch', -0.6, 'add');
      g.fire?.extinguish?.(p, 1.2);
      g.grass?.refresh?.(p, SW.r);
      return;
    }
    // burst
    let gm = 0;
    if (T?.forEachInRadius && T.grass) { _swSum = 0; _swN = 0; _swGrass = T.grass; T.forEachInRadius(p.x, p.z, SW.burstR, swAcc); gm = _swN ? _swSum / _swN : 0; _swGrass = null; }
    if (gm < 0.1) {
      burst(g, 'dustPuff', p, 0.8);
      g.audio?.play?.('land', p, { volume: 0.5, pitch: 1.4 });
      return;
    }
    const gy = T ? T.heightAt(p.x, p.z) : p.y;
    forEachCombatant(ctx, p, SW.burstR, (c, ap) => {
      const feet = c.position ? c.position.y : ap.y - 1;
      if (feet - gy > 1) return;
      hurt(ctx, c, 6 + 20 * gm, 'cut', ap, UP);
      shove(ctx, c, UP, 2 + 4 * gm, 1);
      burst(g, 'leafBurst', ap, 0.6);
    });
    g.pieces?.applyImpulseSphere?.(p, SW.burstR, 4 * gm, { up: 1, breakStatic: false, owner: ctx.owner });
    if (T) { T.paint(p.x, p.z, SW.burstR, 'grass', 0.3, 'min'); g.grass?.refresh?.(p, SW.burstR); }
    const n = Math.round(30 + 60 * gm);
    for (let i = 0; i < 6; i++) {
      const a = i * 1.047;
      _p.set(p.x + Math.cos(a) * 1.6, gy + 0.05, p.z + Math.sin(a) * 1.6);
      emit(g, 'chip', _p, n / 6 | 0, SW_CHIP);
    }
    emit(g, 'chip', _p.set(p.x, gy + 0.05, p.z), n / 3 | 0, SW_CHIP);
    burst(g, 'leafBurst', _p, 1 + gm);
    g.vfx?.ring?.(_p, UP, { color: 0x7ed17a, radius: SW.burstR, life: 0.45, width: 0.3 });
    g.audio?.play?.('slash', p, { volume: 0.8, pitch: 1.3 });
    g.audio?.play?.('gust', p, { volume: 0.45, pitch: 1.6 });
  },
  model: makeModel((b) => {
    b.paint('#6b4a2e', 0, 0.12).path([[0, 0, 0.09], [0.004, 0.003, -0.04], [-0.006, 0.009, -0.14], [0.007, 0.006, -0.24], [0, 0.014, -0.32]], 0.013, 0.006, 7);
    b.path([[-0.005, 0.008, -0.13], [-0.025, 0.03, -0.17], [-0.03, 0.045, -0.2]], 0.005, 0.0025, 5);   // side twig
    b.paint('#5a3c24', 0, 0.1).cyl(0.016, 0.016, 0.012, [0, 0, 0.05], [Math.PI / 2, 0, 0], 8);        // knot
    b.paint('#7ed17a', 0.45, 0.4).oct(0.022, [-0.03, 0.05, -0.215], [0.4, 0.3, 0], [0.55, 0.15, 1.3]); // glowing leaf
    b.paint('#a8f08a', 0.95, 0.5).sphere(0.018, [0, 0.016, -0.335]);                                     // bud
  }),
};

// ==================================================================================================== heat_haze_wand
// Deviations: motes charge from a ray toward the sun every 0.1 s (desktop: from the camera); the darts and the
// lance go through ctx.cast so their world effects replicate; lance cooldown 2.5 s via commit. Sounds: ui_hover
// chime per mote, fireball_cast sizzle, lightning crack for the lance.
const HH = { tick: 0.1, ray: 60, base: 0.9, high: 0.6, dim: 0.4, max: 5, dart: 80, dartDmg: 12, gap: 0.18, holdT: 0.5, lance: 45 };
const HH_GOLD = col('#ffd24a'), HH_PALE = col('#fff2b0'), HH_HEX = 0xffd24a;
const _sun = new THREE.Vector3();
const HH_DART = { d: 1 }, HH_LANCE = { l: 1 };
const HH_TRAIL = { color: '#ffd24a', width: 0.03, core: 0.9 };
function hhSun(g, out) {
  const s = g.sky?.sun;
  if (s && s.position) out.copy(s.position); else out.set(0.4, 0.8, 0.3);
  if (out.lengthSq() < 1e-6) out.set(0.4, 0.8, 0.3);
  return out.normalize();
}
function hhDartHit(p, hit) {
  const g = p.data?.game; if (!g || !hit) return;
  g.worldFX?.heat?.(hit.point, 0.8, 0.5, p.owner);
  if (hit.piece) g.pieces?.damagePiece?.(hit.piece, 8, 'fire', hit.point);
  burst(g, 'fireHit', hit.point, 0.4);
}
const heatHazeWand = {
  id: 'heat_haze_wand',
  costMode: 'cast',
  equip(ctx) { ctx.state.motes = 0; ctx.state.lit = false; },
  unequip(ctx) { ctx.state.motes = 0; heldPose(ctx, 0); },
  press(ctx) { ctx.state.charge = 0.1; },
  hold(ctx) {
    const st = ctx.state;
    st.charge = Math.min(1, ctx.t / HH.holdT) * Math.min(1, st.motes / 2);
    if (ctx.t > HH.holdT && st.motes >= 2) hapticPulse(ctx, 'hh', 0.2, 0.12, 12);
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (ctx.cancelled) return;
    ctx.origin(_o, 0.25);
    if (ctx.t >= HH.holdT && st.motes >= 2) {
      const n = Math.floor(st.motes); st.motes -= n;
      ctx.aim(_d, 3, HH.lance);
      ctx.commit(0);
      kick(ctx, 0.05, 0.5, 0.9, 90);
      ctx.cast(_o, _d, n, HH_LANCE);
      return;
    }
    if (st.motes < 1) { ctx.fizzle('empty'); return; }
    if (!ready(ctx, 'dart', HH.gap)) return;
    st.motes -= 1;
    ctx.aim(_d, 5, 80);
    kick(ctx, 0.02, 0.2, 0.35, 30);
    ctx.cast(_o, _d, 1, HH_DART);
  },
  update(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    gripPoint(ctx, 0, 0, -0.29, _p);
    if (ticks(ctx, 'hhsun', HH.tick, dt) > 0 && st.motes < HH.max) {
      hhSun(g, _sun);
      const o = desktop(ctx) && g.rig ? _o.copy(g.rig.head) : _o.copy(_p);
      st.lit = _sun.y > 0.05 && !kit.raycast(g, o, _sun, HH.ray, kit.Q.world, ctx.owner);
      if (st.lit) {
        headOf(ctx, _h);
        let rate = ctx.hand.pos.y > _h.y && tracked(ctx) ? HH.high : HH.base;
        const mood = g.sky?.mood;
        const mul = mood === 'storm' || mood === 'night' ? HH.dim : 1;
        const before = Math.floor(st.motes);
        st.motes = Math.min(HH.max, st.motes + HH.tick / rate * mul);
        if (Math.floor(st.motes) > before) {
          ctx.sound('ui_hover', _p, { volume: 0.5, pitch: 1.4 + Math.floor(st.motes) * 0.15 });
          if (ctx.local) ctx.haptic(0.15, 12);
        }
      }
    } else if (st.motes >= HH.max) st.lit = false;
    if (ctx.spells?.fx) {
      const m = Math.floor(st.motes);
      for (let i = 0; i < m; i++) {
        const a = now(ctx) * 3 + i * (Math.PI * 2 / HH.max);
        gripPoint(ctx, Math.cos(a) * 0.05, Math.sin(a) * 0.05, -0.29, _a);
        glow(ctx, _a, 0.018, HH_GOLD, 0.95, 0.8);
      }
      if (st.lit && ctx.local) { hhSun(g, _sun); _b.copy(_p).addScaledVector(_sun, 0.5 + 0.2 * Math.random()); line(ctx, _p, _b, HH_PALE, 0.006, 0.3); }
      glow(ctx, _p, 0.035, HH_GOLD, 0.3 + 0.12 * st.motes, 0.5);
    }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game;
    if (pl.extra?.l) {
      const n = pl.power;
      const res = kit.beam(ctx, {
        origin: pl.origin, dir: pl.dir, range: HH.lance, assist: 0, damage: 10 * n, dmgType: 'fire', color: '#ffe27a',
        width: 0.12, life: 0.3, branches: 0, worldShock: false,
      });
      if (res) {
        _p.copy(res.point);
        g.vfx?.beam?.(pl.origin, _p, { color: 0xfff2b0, width: 0.12, life: 0.25, jagged: false });
        g.worldFX?.heat?.(_p, 1.5, 1, ctx.owner);
        g.fire?.ignite?.(_p, 1.2, 0.8, ctx.owner);
        g.water?.melt?.(_p, 2);
        g.vfx?.flash?.(_p, HH_HEX, 0.9, 0.15);
        burst(g, 'fireHit', _p, 0.8 + 0.1 * n);
        g.audio?.play?.('lightning', _p, { volume: 0.6, pitch: 1.7 });
      }
      g.audio?.play?.('fireball_cast', pl.origin, { volume: 0.7, pitch: 1.5 });
      return;
    }
    _v.copy(pl.dir).multiplyScalar(HH.dart);
    const p = g.projectiles?.spawn?.('custom', pl.origin, _v, ctx.owner, {
      style: 'bolt', radius: 0.04, size: 0.05, color: '#fff0a0', haloColor: '#ffc83a', emissive: 1, gravity: 0, life: 1.2,
      damage: HH.dartDmg, dmgType: 'fire', trail: HH_TRAIL, onHit: hhDartHit, data: { game: g }, authority: ctx.authority !== false,
    });
    if (p) p.authority = ctx.authority !== false;
    g.audio?.play?.('fireball_cast', pl.origin, { volume: 0.35, pitch: 2.2 });
  },
  model: makeModel((b) => {
    b.paint('#8a6a32', 0, 0.85).rod([0, 0, 0.08], [0, 0, -0.24], 0.011, 0.007, 10);                 // brass shaft
    b.paint('#5a3a20', 0, 0.15).cyl(0.014, 0.014, 0.09, [0, 0, 0.03], [Math.PI / 2, 0, 0], 10);     // leather grip
    b.paint('#c8a060', 0.05, 1).torus(0.042, 0.005, [0, 0, -0.29], null, Math.PI * 2, 24, 6);         // lens ring
    b.rod([0, 0, -0.24], [0, 0.035, -0.28], 0.004, 0.004, 6); b.rod([0, 0, -0.24], [0, -0.035, -0.28], 0.004, 0.004, 6);
    b.paint('#ffb43a', 0.7, 0.9).cyl(0.038, 0.038, 0.008, [0, 0, -0.29], [Math.PI / 2, 0, 0], 8);      // faceted amber lens
    b.paint('#fff0b0', 1, 0.6).sphere(0.01, [0, 0, -0.29]);
  }),
};

// ==================================================================================================== sky_brush_wand
// Deviations: 5 dmg per mote (spec 7; a short stroke stacks all 14 on one target), impulse 1.5 m/s shove on hit;
// desktop stroke is drawn 1 m out along the crosshair (mouse drag); chimes = ui_hover rising. Loop: ≥ 6 points,
// ends within 0.15 m (desktop 0.2 m), converges on the aim point ≤ 20 m and explodes {r 2.5, 22 dmg}.
const SB = { step: 0.07, max: 14, speed: 34, dmg: 5, gap: 0.03, loopD: 0.15, to: 20, boomR: 2.5, boomD: 22 };
const SB_PINK = col('#ffb0e0'), SB_GOLD = col('#ffe0a0');
const SB_TRAIL_A = { color: '#ffc0ea', width: 0.04, core: 0.8 }, SB_TRAIL_B = { color: '#ffe6b0', width: 0.04, core: 0.8 };
function sbPoint(ctx, out) {
  if (desktop(ctx) && ctx.game.rig) return out.copy(ctx.game.rig.head).addScaledVector(ctx.hand.aimDir, 1.0);
  return gripPoint(ctx, 0, 0, -0.34, out);
}
function sbHit(p, hit) {
  if (hit?.kind === 'combatant' && hit.target && p.data) { _v.copy(p.vel).normalize(); shove(p.data, hit.target, _v, 1.5, 0.2); }
}
const skyBrushWand = {
  id: 'sky_brush_wand',
  costMode: 'cast',
  equip(ctx) { ctx.state.pts = new Float32Array(SB.max * 3); ctx.state.n = 0; },
  unequip(ctx) { ctx.state.n = 0; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.n = 0; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.n = 0; st.len = 0;
    sbPoint(ctx, _p); st.pts[0] = _p.x; st.pts[1] = _p.y; st.pts[2] = _p.z; st.n = 1;
    ctx.sound('ui_hover', _p, { volume: 0.4, pitch: 1.2 });
  },
  hold(ctx) {
    const st = ctx.state, P = st.pts;
    sbPoint(ctx, _p);
    const k = (st.n - 1) * 3;
    _a.set(P[k], P[k + 1], P[k + 2]);
    const dd = _p.distanceTo(_a);
    if (dd >= SB.step && st.n < SB.max) {
      st.len += dd;
      P[st.n * 3] = _p.x; P[st.n * 3 + 1] = _p.y; P[st.n * 3 + 2] = _p.z; st.n++;
      ctx.sound('ui_hover', _p, { volume: 0.35, pitch: 1.2 + st.n * 0.09 });
      ctx.haptic(0.12, 10);
    }
    st.charge = st.n / SB.max;
    for (let i = 0; i < st.n; i++) {
      _a.set(P[i * 3], P[i * 3 + 1], P[i * 3 + 2]);
      glow(ctx, _a, 0.045, i & 1 ? SB_GOLD : SB_PINK, 0.95, 0.7);
      if (i > 0) { _b.set(P[i * 3 - 3], P[i * 3 - 2], P[i * 3 - 1]); line(ctx, _b, _a, SB_PINK, 0.01, 0.5); }
    }
  },
  release(ctx) {
    const st = ctx.state, P = st.pts; st.charge = 0;
    if (ctx.cancelled || !st.n) { st.n = 0; return; }
    const n = st.n; st.n = 0;
    _a.set(P[0], P[1], P[2]); _b.set(P[n * 3 - 3], P[n * 3 - 2], P[n * 3 - 1]);
    const loop = n >= 6 && st.len > 0.5 && _a.distanceTo(_b) < (desktop(ctx) ? 0.2 : SB.loopD);
    ctx.aim(_d, 3, 60);
    const s = aimSurface(ctx, SB.to);
    if (s) _t.copy(s.point); else { aimRay(ctx, _o, _v); _t.copy(_o).addScaledVector(_v, SB.to); }
    const pts = new Array(n * 3);
    for (let i = 0; i < n * 3; i++) pts[i] = r3(P[i]);
    ctx.commit(0);
    kick(ctx, 0.02, 0.3, 0.5, 40);
    ctx.cast(_a, _d, 1, { p: pts, l: loop ? 1 : 0, to: [r3(_t.x), r3(_t.y), r3(_t.z)] });
  },
  execute(ctx, pl) {
    const g = ctx.game, ex = pl.extra; if (!ex?.p?.length) return;
    const n = ex.p.length / 3;
    const to = new THREE.Vector3(ex.to[0], ex.to[1], ex.to[2]);
    let maxT = 0;
    if (ex.l) for (let i = 0; i < n; i++) { _a.set(ex.p[i * 3], ex.p[i * 3 + 1], ex.p[i * 3 + 2]); maxT = Math.max(maxT, i * SB.gap + _a.distanceTo(to) / SB.speed); }
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.6, pitch: 1.5 });
    if (ex.l) g.audio?.play?.('fusion_charge', to, { volume: 0.4, pitch: 1.8 });
    arsenalOptional(g)?.entities?.spawn(ctx, {
      key: 'sky_brush_wand', cap: 3, life: n * SB.gap + (ex.l ? maxT + 0.3 : 0.3), pos: pl.origin,
      data: { p: ex.p, n, i: 0, t: 0, loop: !!ex.l, to, dir: pl.dir.clone(), boomAt: maxT, boom: false },
      update: sbUpdate,
    });
  },
  update(ctx, dt) {
    if (ctx.spells?.fx && ctx.local) { gripPoint(ctx, 0, 0, -0.335, _p); glow(ctx, _p, 0.03, SB_PINK, 0.8, 0.6); }
    heldPose(ctx, dt);
  },
  model: makeModel((b) => {
    b.paint('#f4f0f4', 0, 0.6).rod([0, 0, 0.09], [0, 0, -0.27], 0.01, 0.006, 10);                    // slender white shaft
    b.paint('#e8d8e4', 0, 0.4).cyl(0.012, 0.012, 0.1, [0, 0, 0.04], [Math.PI / 2, 0, 0], 10);        // grip
    b.paint('#e0b870', 0.1, 1).torus(0.0075, 0.0025, [0, 0, -0.27], null, Math.PI * 2, 14, 5);         // ferrule ring
    b.paint('#f4e8e0', 0.1, 0.2).cone(0.009, 0.05, [0, 0, -0.295], [-Math.PI / 2, 0, 0], 10);          // brush body
    b.paint('#ffb0e0', 0.9, 0.4).cone(0.0065, 0.03, [0, 0, -0.325], [-Math.PI / 2, 0, 0], 10);         // glowing tip
  }),
};
function sbUpdate(e, dt) {
  const d = e.data, g = e.ctx.game; d.t += dt;
  while (d.i < d.n && d.t >= d.i * SB.gap) {
    const i = d.i;
    _a.set(d.p[i * 3], d.p[i * 3 + 1], d.p[i * 3 + 2]);
    if (d.loop) _v.subVectors(d.to, _a).normalize().multiplyScalar(SB.speed);
    else _v.copy(d.dir).multiplyScalar(SB.speed);
    const dist = d.loop ? _a.distanceTo(d.to) : 0;
    const p = g.projectiles?.spawn?.('custom', _a, _v, e.owner, {
      style: 'orb', radius: 0.12, size: 0.1, color: i & 1 ? '#ffe6b0' : '#ffc0ea', haloColor: '#ff9ad8', emissive: 1,
      life: d.loop ? Math.max(0.05, dist / SB.speed) : 1.6, maxDist: d.loop ? dist : 60, damage: d.loop ? 0 : SB.dmg, dmgType: 'magic',
      trail: i & 1 ? SB_TRAIL_B : SB_TRAIL_A, onHit: d.loop ? null : sbHit, data: e.ctx, authority: e.ctx.authority,
    });
    if (p) p.authority = e.ctx.authority;
    g.particles?.flash?.(_a, 0xffd0f0, 0.15, 0.08);
    d.i++;
  }
  if (d.loop && !d.boom && d.t >= d.boomAt) {
    d.boom = true;
    kit.explode(e.ctx, d.to, { radius: SB.boomR, damage: SB.boomD, force: 6, vfx: 'magic', breakStatic: false });
    burst(g, 'magicSparkle', d.to, 1.5, null, '#ffb0e0');
    g.vfx?.ring?.(d.to, UP, { color: 0xffb0e0, radius: SB.boomR, life: 0.4 });
  }
  return d.i < d.n || (d.loop && !d.boom);
}

// ==================================================================================================== thunder_caller_rod
// Deviations: strikes land 0.25 s apart (4 Hz terrain-edit cap; spec 0.15 s); markers ≥ 2.5 m apart; damage
// 14 'shock' per strike, at most 2 strikes per target per call (marching rows overlap); water / wet ground within
// 6 m re-centres the strike with radius 6. Storm mood is ref-counted and restored after the last strike + 4 s.
const TC = { every: 0.35, max: 5, range: 35, spacing: 2.5, gap: 0.25, r: 3.5, wetR: 6, dmg: 14, perTarget: 2, whip: 3.5 };
const TC_HEX = 0xb89cff, TC_COL = col('#e6dcff');
let _storm = 0, _savedMood = null;
function stormBegin(g) { if (!g.sky?.setMood) return; if (_storm++ === 0) { _savedMood = g.sky.mood || 'day'; g.sky.setMood('storm', 3); } }
function stormEnd(g) { if (!g.sky?.setMood || _storm <= 0) return; if (--_storm === 0 && _savedMood) { g.sky.setMood(_savedMood, 3); _savedMood = null; } }
function tcWet(g, x, z) {
  const T = g.terrain; if (!T) return false;
  if (g.water?.isWater?.(x, z) || T.isWater?.(x, z)) return true;
  const i = T.indexAt?.(x, z);
  return i >= 0 && T.wet && T.wet[i] > 0.45;
}
function tcClear(ctx) {
  const st = ctx.state;
  if (st.tels) for (const h of st.tels) h?.kill?.();
  if (st.tels) st.tels.length = 0;
  st.n = 0;
}
function tcFire(ctx) {
  const st = ctx.state;
  if (!st.n) { tcClear(ctx); ctx.fizzle('target'); return; }
  const pts = Array.from(st.pts.subarray(0, st.n * 3), r3);
  tcClear(ctx);
  ctx.commit(0);
  kick(ctx, 0.03, -0.5, 0.8, 80);
  ctx.cast(ctx.hand.pos, UP, 1, { p: pts });
  ctx.finish();
}
const thunderCallerRod = {
  id: 'thunder_caller_rod',
  costMode: 'cast',
  equip(ctx) { ctx.state.pts = new Float32Array(TC.max * 3); ctx.state.tels = []; ctx.state.n = 0; },
  unequip(ctx) { tcClear(ctx); heldPose(ctx, 0); },
  cancel(ctx) { tcClear(ctx); ctx.state.charge = 0; },
  press(ctx) { tcClear(ctx); resetTicks(ctx, 'tc'); ctx.state.charge = 0; },
  hold(ctx, dt) {
    const st = ctx.state;
    if (ticks(ctx, 'tc', TC.every, dt) > 0 && st.n < TC.max) {
      const p = kit.aimGround(ctx, TC.range, true);
      if (p) {
        let ok = true;
        for (let i = 0; i < st.n; i++) { _a.set(st.pts[i * 3], st.pts[i * 3 + 1], st.pts[i * 3 + 2]); if (_a.distanceTo(p) < TC.spacing) { ok = false; break; } }
        if (ok) {
          st.pts[st.n * 3] = p.x; st.pts[st.n * 3 + 1] = p.y; st.pts[st.n * 3 + 2] = p.z; st.n++;
          st.tels.push(ctx.game.vfx?.telegraph?.(p, 2, 6, 0x9a7bff) || null);
          ctx.sound('ui_click', p, { volume: 0.5, pitch: 0.8 + st.n * 0.12 });
          ctx.haptic(0.25, 20);
        }
      }
    }
    st.charge = st.n / TC.max;
    if (tracked(ctx) && ctx.t > 0.25 && st.n > 0 && ctx.hand.vel.y < -TC.whip) tcFire(ctx);
  },
  release(ctx) {
    ctx.state.charge = 0;
    if (ctx.cancelled) { tcClear(ctx); return; }
    tcFire(ctx);
  },
  update(ctx, dt) {
    if (ctx.spells?.fx && ctx.local) {
      gripPoint(ctx, 0, 0, -0.47, _p);
      glow(ctx, _p, 0.035 + 0.01 * Math.sin(now(ctx) * 20), TC_COL, 0.95, 0.9);
      if (Math.random() < dt * 4) emit(ctx.game, 'spark', _p, 1, TC_SPARK);
    }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, p = pl.extra?.p; if (!p?.length) return;
    const n = p.length / 3;
    stormBegin(g);
    g.audio?.play?.('charge_loop', pl.origin, { volume: 0.3, pitch: 1.6 });
    const e = arsenalOptional(g)?.entities?.spawn(ctx, {
      key: 'thunder_caller_rod', cap: 2, life: n * TC.gap + 4.2, pos: pl.origin,
      data: { p, n, i: 0, t: 0, hits: new Map() },
      update: tcUpdate,
      end() { stormEnd(g); },
    });
    if (!e) stormEnd(g);
  },
  model: makeModel((b) => {
    b.paint('#2e2a36', 0, 0.7).rod([0, 0, 0.1], [0, 0, -0.4], 0.012, 0.01, 10);                     // dark metal rod
    b.paint('#4a4458', 0, 0.3).cyl(0.015, 0.015, 0.11, [0, 0, 0.04], [Math.PI / 2, 0, 0], 10);       // grip
    b.paint('#8a80a0', 0, 0.9).cyl(0.016, 0.012, 0.02, [0, 0, -0.4], [Math.PI / 2, 0, 0], 10);        // collar
    b.paint('#5a5470', 0.05, 0.9);
    for (let i = 0; i < 3; i++) {
      const a = i * Math.PI * 2 / 3;
      const x = Math.cos(a), y = Math.sin(a);
      b.path([[x * 0.01, y * 0.01, -0.405], [x * 0.032, y * 0.032, -0.45], [x * 0.02, y * 0.02, -0.5]], 0.005, 0.002, 5);
    }
    b.paint('#e6dcff', 1, 0.6).sphere(0.019, [0, 0, -0.465]);                                          // spark sphere
  }),
};
const TC_SHOCK = { pieces: false, ignite: false }, TC_IMP = { up: 0.7, breakStatic: false };
const TC_SPARK = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.3, 1.2], size: [0.015, 0.03], life: [0.08, 0.2], color: 0xe6dcff };
function tcUpdate(e, dt) {
  const d = e.data, g = e.ctx.game; d.t += dt;
  while (d.i < d.n && d.t >= d.i * TC.gap) { tcStrike(e, d.i); d.i++; }
  return true;   // lives on until the storm mood is due to clear (life)
}
function tcStrike(e, i) {
  const d = e.data, g = e.ctx.game, ctx = e.ctx, T = g.terrain;
  _p.set(d.p[i * 3], d.p[i * 3 + 1], d.p[i * 3 + 2]);
  let r = TC.r;
  // greedy: water / wet ground within 6 m pulls the bolt
  if (tcWet(g, _p.x, _p.z)) r = TC.wetR;
  else {
    outer: for (const rad of [3, 6]) for (let k = 0; k < 8; k++) {
      const a = k * Math.PI / 4;
      const x = _p.x + Math.cos(a) * rad, z = _p.z + Math.sin(a) * rad;
      if (tcWet(g, x, z)) { _p.x = x; _p.z = z; if (T) _p.y = Math.max(T.heightAt(x, z), g.water?.levelAt?.(x, z) ?? -1e9); r = TC.wetR; break outer; }
    }
  }
  _a.copy(_p).addScaledVector(UP, 40);
  g.vfx?.beam?.(_a, _p, { color: TC_HEX, width: 0.3, life: 0.3, jagged: true });
  g.vfx?.flash?.(_p, 0xe6dcff, 1.6, 0.18);
  g.vfx?.light?.(_b.copy(_p).addScaledVector(UP, 1.5), 0xc8b8ff, 30, 0.25);
  g.vfx?.ring?.(_b.copy(_p).addScaledVector(UP, 0.08), UP, { color: TC_HEX, radius: r, life: 0.4 });
  g.audio?.play?.('lightning', _p, { volume: 1, pitch: 0.9 + (i % 3) * 0.08 });
  g.worldFX?.shock?.(_p, r, 0, e.owner, TC_SHOCK);
  g.pieces?.applyImpulseSphere?.(_p, 1.6, 5, TC_IMP);
  forEachCombatant(ctx, _p, r, (c, ap) => {
    const k = d.hits.get(c) || 0; if (k >= TC.perTarget) return;
    d.hits.set(c, k + 1);
    hurt(ctx, c, TC.dmg, 'shock', ap, UP);
    kit.stun(ctx, c, 0.5);
    burst(g, 'shockHit', ap, 0.6);
  }, { self: false });
  g.worldFX?.heat?.(_p, 1.5, 0.6, e.owner);
  if (T && T.inside?.(_p.x, _p.z)) T.crater?.(_p.x, _p.z, 0.8, 0.2, { scorch: 1 });
  burst(g, 'shockHit', _p, 1);
}

// ==================================================================================================== reverse_sky_wand
// Deviations: piece steering reads the body velocity (linvel into a scratch vector) instead of position deltas;
// threads are thin ribbons (≤ 4 per frame across all brands). Sounds: tk_grab lock chime, wisp_hum whirr.
const RS = { assist: 6, range: 45, life: 9, max: 2, projR: 30, projCos: 0.5, pieceR: 25, pieceMin: 6, pieces: 12, steer: 2.5, maxA: 30 };
const RS_COL = col('#b79cff'), RS_STAR = col('#efe6ff');
let _rsFrame = -1, _rsThreads = 0;
const reverseSkyWand = {
  id: 'reverse_sky_wand',
  costMode: 'cast',
  unequip(ctx) { heldPose(ctx, 0); },
  press(ctx) {
    const g = ctx.game;
    aimRay(ctx, _o, _d);
    const c = kit.assistDir(g, ctx.owner, _o, _d, RS.assist, RS.range, _v) ? kit.lastAssistTarget() : null;
    if (!c) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    kit.aimPointOf(c, _p);
    kick(ctx, 0.02, 0.3, 0.5, 40);
    ctx.cast(ctx.hand.pos, _d, 1, { at: [r3(_p.x), r3(_p.y), r3(_p.z)] });
  },
  update(ctx, dt) {
    if (ctx.spells?.fx && ctx.local) { gripPoint(ctx, 0, 0, -0.3, _p); glow(ctx, _p, 0.025, RS_STAR, 0.9, 0.8); }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, at = pl.extra?.at; if (!at) return;
    const tgt = targetNear(g, ctx.owner, at, 3);
    if (!tgt) return;
    kit.aimPointOf(tgt, _p);
    g.vfx?.beam?.(pl.origin, _p, { color: 0xb79cff, width: 0.03, life: 0.25, jagged: false });
    g.audio?.play?.('tk_grab', _p, { volume: 0.6, pitch: 1.5 });
    burst(g, 'magicSparkle', _p, 0.6, null, '#b79cff');
    arsenalOptional(g)?.entities?.spawn(ctx, {
      key: 'reverse_sky_wand', cap: RS.max, life: RS.life, pos: _p,
      data: { tgt, sndT: 0 },
      update: rsUpdate,
    });
  },
  model: makeModel((b) => {
    b.paint('#c8ccd8', 0, 0.95).rod([0, 0, 0.09], [0, 0, -0.26], 0.009, 0.006, 10);                  // slim silver shaft
    b.paint('#3a3450', 0, 0.3).cyl(0.012, 0.012, 0.1, [0, 0, 0.04], [Math.PI / 2, 0, 0], 10);        // grip
    b.paint('#d8dce8', 0.1, 1).torus(0.03, 0.0025, [0, 0, -0.3], [0, Math.PI / 2, 0], Math.PI * 2, 20, 5);   // armillary
    b.torus(0.03, 0.0025, [0, 0, -0.3], [Math.PI / 2, 0, 0], Math.PI * 2, 20, 5);
    b.rod([0, 0, -0.26], [0, 0, -0.27], 0.004, 0.004, 6);
    b.paint('#b79cff', 1, 0.6).oct(0.016, [0, 0, -0.3]);                                               // violet star
  }),
};
function rsUpdate(e, dt) {
  const d = e.data, g = e.ctx.game, tgt = d.tgt, owner = e.owner;
  if (!tgt || !tgt.alive || !owner || owner.alive === false) return false;
  if (g.time.frame !== _rsFrame) { _rsFrame = g.time.frame; _rsThreads = 0; }
  kit.aimPointOf(tgt, _t);
  e.pos.copy(_t);
  // brand: rotating diamond over the head + a slow ring at the feet
  _p.copy(_t); _p.y += 0.6;
  glow(e.ctx, _p, 0.08, RS_COL, 0.9, 0.7);
  const a = e.age * 2;
  for (let k = 0; k < 4; k++) {
    const b = a + k * Math.PI / 2;
    _a.set(_p.x + Math.cos(b) * 0.1, _p.y + (k & 1 ? 0.1 : -0.1) * 0.6, _p.z + Math.sin(b) * 0.1);
    glow(e.ctx, _a, 0.025, RS_STAR, 0.9, 0.8);
  }
  if (tgt.position) { _a.copy(tgt.position); _a.y += 0.05; ringLine(e.ctx, _a, UP, 0.7, RS_COL, 0.02, 0.6, e.age * 0.8, 16); }
  let bent = false;
  // (a) projectiles
  const list = g.projectiles?.list;
  if (list) for (let i = 0; i < list.length; i++) {
    const p = list[i];
    if (!p.alive || p.owner !== owner || p.parked) continue;
    _v.subVectors(_t, p.pos);
    const dist = _v.length(); if (dist > RS.projR || dist < 0.3) continue;
    const sp = p.vel.length(); if (sp < 1) continue;
    if (_v.dot(p.vel) / (dist * sp) < RS.projCos) continue;
    if (p.homingTarget !== tgt) bent = true;
    p.homingTarget = tgt; p.homing = Math.max(p.homing || 0, 0.35); p.homingT = 1;
    if (_rsThreads < 4) { _rsThreads++; line(e.ctx, p.pos, _t, RS_COL, 0.006, 0.35); }
  }
  // (b) thrown pieces
  const P = g.pieces?.list;
  if (P) {
    let n = 0;
    for (let i = 0; i < P.length && n < RS.pieces; i++) {
      const pc = P[i];
      if (pc.static || pc.thrower !== owner || !pc.body || pc.heldBy || pc.alive === false) continue;
      const dist = _a.subVectors(_t, pc.position).length();
      if (dist > RS.pieceR || dist < 0.5) continue;
      const v = getLinvel(pc, _lv); if (!v) continue;
      const sp = v.length(); if (sp < RS.pieceMin) continue;
      n++;
      _imp.copy(_a).multiplyScalar(sp / dist).sub(v).multiplyScalar(RS.steer);
      if (_imp.length() > RS.maxA) _imp.setLength(RS.maxA);
      _imp.multiplyScalar(pc.mass * dt);
      try { pc.body.applyImpulse(_imp, true); } catch (err) { continue; }
      bent = true;
      if (_rsThreads < 4) { _rsThreads++; line(e.ctx, pc.position, _t, RS_COL, 0.006, 0.35); }
    }
  }
  d.sndT -= dt;
  if (bent && d.sndT <= 0) { d.sndT = 0.6; g.audio?.play?.('wisp_hum', _t, { volume: 0.3, pitch: 1.6 }); }
  return true;
}

export default [starChasers, transmuteTouch, revelOfRubble, echoRing, sproutingWand, heatHazeWand, skyBrushWand, thunderCallerRod, reverseSkyWand];
