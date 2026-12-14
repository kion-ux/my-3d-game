// Sandbox system suite (design sandbox.md SB2 / SB3; later packages extend this file):
//   registry mirrors every actor type / blueprint / arsenal def / rival; placeAt + removeBatch of every entry
//   returns actor / piece / chunk counts to baseline; caps (quest tier) refuse with the toast; undo; remove pointed;
//   clear; aiPaused actors stand still but take damage; placer by simulated pointing (desktop mouse + emulated XR
//   controller): ghost valid / invalid (water, slope, player overlap, budget), press-drag-release facing,
//   formations (12 units in <= 3 frames), trigger consumption, draw calls, idle cost; no console errors.
// Spawn book (SB4) + reset screen (SB8 UI): bookDesktop / bookXR at the end.
// Options: SBX_ONLY=desktop|xr|book|book-desktop|book-xr|things|things-xr|fighters (run one part), SHOTS_DIR (default: tests/shots).
const path = require('node:path');
const H = require('./lib/harness.cjs');

const ONLY = process.env.SBX_ONLY || '';

/** Page helpers (installed once per page). */
function installHelpers(t) {
  return t.eval(() => {
    const G = window.__game, g = G.game, T = G.THREE;
    window.__sbt = {
      /** A flat, dry spot with no pieces within r (searched on a grid around the player). */
      findFlat(r = 7, avoid = null) {
        // the terrain has fine relief: accept a little more unevenness when no perfectly flat spot exists
        for (const tol of [0.35, 0.6, 0.9]) { const s = this._flat(r, avoid, tol); if (s) return s; }
        // the classic map is dense (village, trees, props): take the flattest dry spot and clear the structures on it
        for (const tol of [0.35, 0.6, 0.9]) { const s = this._flat(r, avoid, tol, true); if (s) return s; }
        return null;
      },
      _flat(r, avoid, tol, clearIt = false) {
        // every 4 m grid point of the map, nearest to the player first
        const t = g.terrain, P = g.pieces, p0 = g.player.position, half = t.half || 64, cand = [];
        for (let x = -half; x <= half; x += 4) for (let z = -half; z <= half; z += 4) cand.push([x, z, Math.hypot(x - p0.x, z - p0.z)]);
        cand.sort((a, b) => a[2] - b[2]);
        for (const [x, z] of cand) {
            if (!t.inside(x - r - 6, z - r - 6) || !t.inside(x + r + 6, z + r + 6)) continue;
            if (avoid && Math.hypot(x - avoid.x, z - avoid.z) < 2 * r) continue;
            let lo = Infinity, hi = -Infinity, wet = false;
            for (let dx = -r; dx <= r; dx += 1) for (let dz = -r; dz <= r; dz += 1) {
              const h = t.heightAt(x + dx, z + dz); lo = Math.min(lo, h); hi = Math.max(hi, h); if (t.isWater(x + dx, z + dz)) wet = true;
            }
            if (wet || hi - lo > tol) continue;
            let blocked = false;
            const c = new T.Vector3(x, t.heightAt(x, z) + 1, z);
            P.forEachInSphere(c, r + 1, () => { blocked = true; });
            if (blocked && clearIt) {
              const ss = new Set(), loose = [];
              P.forEachInSphere(c, r + 1, (pc) => { if (pc.structure) ss.add(pc.structure); else loose.push(pc); });
              for (const st of ss) P.removeStructure(st);
              for (const pc of loose) P.remove(pc);
              G.step(2, 1 / 72, false);
              blocked = false;
              P.forEachInSphere(c, r + 1, () => { blocked = true; });
            }
            if (!blocked) return { x, y: t.heightAt(x, z), z };
        }
        return null;
      },
      /** Flat camera: look at a world point. */
      aimAt(x, y, z) {
        const rig = g.rig, h = rig.head;
        const dx = x - h.x, dy = y - h.y, dz = z - h.z;
        rig.flat.yaw = Math.atan2(-dx, -dz) - rig.dolly.rotation.y;
        rig.flat.pitch = Math.atan2(dy, Math.hypot(dx, dz));
      },
      counts() {
        const P = g.pieces, rs = P.renderer.stats();
        return { actors: g.actors.list.length, chunks: g.actors.renderer.nFree[0], glow: g.actors.renderer.nFree[1], statics: P.list.length - P.dyn.length, dyn: P.dyn.length, staticFree: rs.staticFree, slotsFree: rs.staticSlotsFree, structures: P.structures.size, things: g.sandbox.things.length };
      },
      toast() { return document.querySelector('.mf-toast')?.textContent || ''; },
    };
    return true;
  });
}

async function desktop() {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(10);
    await installHelpers(t);
    // ------------------------------------------------------------------ registry mirrors
    const reg = await t.eval(() => {
      const g = window.__game.game, sb = g.sandbox, R = sb.registry;
      const missing = [];
      for (const [type, C] of g.actors.types) if (!C.def?.isProp && !R.get(`core:actor.${type}`)) missing.push(`actor ${type}`);
      for (const id of g.worldgen.blueprintNames) if (!R.get(`core:bp.${id}`)) missing.push(`bp ${id}`);
      let arms = 0;
      for (const [id, d] of g.spells.defs) {
        if (d.hidden || !['weapon', 'item', 'tool', 'spell'].includes(d.kind)) continue;
        arms++;
        if (!R.get(`core:arm.${id}`)) missing.push(`arm ${id}`);
      }
      const weapons = R.list('weapon').filter((e) => !e.id.startsWith('core:rack.')).length;   // racks (SB5) are extra weapon-tab entries
      return { missing, n: R.entries.size, cats: R.categories().map((c) => `${c.id}:${R.list(c.id).length}`), arms, weapons, enabled: sb.enabled };
    });
    console.log('registry', JSON.stringify(reg));
    H.assert(reg.enabled, 'sandbox tools enabled in sandbox mode');
    H.assert(reg.missing.length === 0, `registry mirrors everything (missing: ${reg.missing.join(', ')})`);
    H.assert(reg.weapons === reg.arms && reg.arms > 50, 'every arsenal def is a weapon-book entry');

    // ------------------------------------------------------------------ spawn + remove every entry: no leaks
    const spot = await t.eval(() => { const s = window.__sbt.findFlat(8); if (s) window.__game.teleport(s.x + 10, s.y + 0.1, s.z); return s; });
    H.assert(spot, 'found a flat open spot');
    await t.step(3);
    const leak = await t.eval((spot) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE, S = window.__sbt;
      sb.tier = 'desktop';
      G.step(2, 1 / 72, false);
      const base = S.counts(), bad = [], slow = [];
      const pos = new T.Vector3(spot.x, spot.y, spot.z);
      let n = 0, maxMs = 0;
      for (const e of sb.registry.entries.values()) {
        if (e.cat === 'preset' || e.id === 'core:kit.unsupported') continue;   // preset cards and the AI未対応 list place nothing by design
        const t0 = performance.now();
        const id = sb.placeAt(e.id, pos, 0.3, { quiet: true, now: true, count: 1, ai: false });
        const ms = performance.now() - t0;
        if (ms > maxMs) maxMs = ms;
        if (ms > 60) slow.push(`${e.id} ${ms.toFixed(0)}ms`);
        if (!id) { bad.push(`${e.id}: placeAt refused`); continue; }
        const live = sb.batches.get(id)?.things.length || 0;
        if (!live) bad.push(`${e.id}: nothing spawned`);
        G.step(2, 1 / 72, false);
        sb.removeBatch(id);
        G.step(2, 1 / 72, false);
        const c = S.counts();
        for (const k of ['actors', 'chunks', 'glow', 'statics', 'staticFree', 'slotsFree', 'structures', 'things']) {
          if (c[k] !== base[k]) { bad.push(`${e.id}: ${k} ${base[k]} -> ${c[k]}`); break; }
        }
        // debris that fell off (dyn) is allowed to remain only when it is not the entry's own (removeStructure took those)
        if (c.dyn > base.dyn) { g.pieces.clearDebris(); }
        n++;
      }
      return { n, bad: bad.slice(0, 12), nbad: bad.length, maxMs: +maxMs.toFixed(1), slow, errors: g.errors.slice(0, 5) };
    }, spot);
    console.log('spawn/remove leak loop', JSON.stringify(leak));
    H.assert(leak.n > 150, `placed and removed every entry (${leak.n})`);
    H.assert(leak.nbad === 0, `counts back to baseline after every entry: ${leak.bad.join(' | ')}`);

    // ------------------------------------------------------------------ caps (quest tier), undo, clear
    const caps = await t.eval((spot) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE, S = window.__sbt;
      sb.tier = 'quest';
      const base = S.counts();
      const pos = new T.Vector3(spot.x, spot.y, spot.z);
      let placed = 0, batches = 0;
      for (let i = 0; i < 3; i++) { const id = sb.placeAt('core:actor.golem', pos, 0, { count: 12, formation: 'cluster', ai: false, quiet: true }); if (id) batches++; G.step(4, 1 / 72, false); }
      placed = sb.budget().actors;
      const refusal = sb.placeAt('core:actor.golem', pos, 0, { count: 1, ai: false });
      const toast = S.toast();
      const can = sb.canPlace(sb.registry.get('core:actor.golem'), 1);
      // undo everything
      let undos = 0;
      while (sb.undo(true) && undos < 100) { undos++; G.step(1, 1 / 72, false); }
      G.step(2, 1 / 72, false);
      const after = S.counts();
      sb.tier = 'desktop';
      return { placed, batches, refusal, toast, can: { n: can.n, reason: can.reason }, undos, base, after };
    }, spot);
    console.log('caps', JSON.stringify(caps));
    H.assert(caps.placed === 24, `quest tier: 24 sandbox actors at most (got ${caps.placed})`);
    H.assert(caps.refusal === 0 && caps.can.n === 0 && caps.toast.includes('24体まで'), `25th actor refused with the toast (${caps.toast})`);
    H.assert(caps.undos === caps.batches && caps.after.actors === caps.base.actors && caps.after.things === 0, 'undo x N restores the empty state');

    // ------------------------------------------------------------------ aiPaused: no movement, still takes damage
    const freeze = await t.eval((spot) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      const p = g.player.position;
      const pos = new T.Vector3(p.x + 5, 0, p.z); pos.y = g.terrain.heightAt(pos.x, pos.z);
      const idF = sb.placeAt('core:actor.golem', pos, 0, { ai: false, quiet: true, now: true });
      const pos2 = new T.Vector3(p.x - 5, 0, p.z); pos2.y = g.terrain.heightAt(pos2.x, pos2.z);
      const idA = sb.placeAt('core:actor.golem', pos2, 0, { ai: true, quiet: true, now: true });
      const fa = sb.batches.get(idF).things[0].ref, aa = sb.batches.get(idA).things[0].ref;
      g.player.invulnerable = true;
      G.step(80, 1 / 72, false);                 // rise
      const s0 = fa.position.clone();
      const a0 = aa.position.clone();
      G.step(720, 1 / 72, false);               // 10 s
      const moved = fa.position.distanceTo(s0), movedActive = aa.position.distanceTo(a0);
      const hp0 = fa.hp;
      fa.damage(10, 'magic', g.player);
      const hp1 = fa.hp;
      // rival: aiPaused maps to passive
      const idR = sb.placeAt('core:rival.r1', pos2, 0, { ai: false, quiet: true, now: true });
      const rv = sb.batches.get(idR).things[0].ref;
      const passive = rv.passive;
      rv.aiPaused = false;
      const passive2 = rv.passive;
      g.player.invulnerable = false;
      sb.clear('all', true);
      return { moved, movedActive, hp0, hp1, passive, passive2, paused: fa.aiPaused };
    }, spot);
    console.log('aiPaused', JSON.stringify(freeze));
    H.assert(freeze.moved < 0.05, `frozen actor stands still over 10 s (${freeze.moved.toFixed(3)} m)`);
    H.assert(freeze.movedActive > 0.5, 'an unfrozen golem walks (control)');
    H.assert(freeze.hp1 < freeze.hp0, 'frozen actor still takes damage');
    H.assert(freeze.passive === true && freeze.passive2 === false, 'Rival maps aiPaused to setPassive');

    // ------------------------------------------------------------------ placer (desktop): ghost, place, drag facing
    const spot2 = await t.eval(() => { const s = window.__sbt.findFlat(8); return s; });
    await t.eval((s) => { window.__game.teleport(s.x, s.y + 0.1, s.z); }, spot2);
    await t.step(4);
    const target = { x: spot2.x, z: spot2.z - 7 };
    await t.eval((tg) => { const g = window.__game.game; window.__sbt.aimAt(tg.x, g.terrain.heightAt(tg.x, tg.z), tg.z); }, target);
    await t.step(2);
    const drawIdle = (await t.state()).draw.calls;
    const armed = await t.eval(() => {
      const g = window.__game.game, sb = g.sandbox;
      const ok = sb.arm('core:actor.knight', { count: 3, formation: 'line', team: 'red', ai: false });
      return { ok, state: sb.placer.state };
    });
    await t.step(3);
    const ghost = await t.eval(() => {
      const g = window.__game.game, pl = g.sandbox.placer;
      return { state: pl.state, valid: pl.valid, reason: pl.reason, units: pl.units, mask: pl.mask, pos: pl.pos.toArray(), heading: pl.heading, count: pl.ghost.count, vis: pl.ghost.visible, strip: pl._strip?.textContent || '' };
    });
    const drawArmed = (await t.state()).draw.calls;
    console.log('ghost', JSON.stringify(ghost), 'draws idle/armed', drawIdle, drawArmed);
    H.assert(armed.ok && ghost.state === 'armed' && ghost.valid && ghost.units === 3 && ghost.mask === 7, 'armed: valid 3-unit ghost');
    H.assert(Math.hypot(ghost.pos[0] - target.x, ghost.pos[2] - target.z) < 0.6, 'ghost sits where the crosshair points');
    H.assert(ghost.vis && ghost.count >= 10, 'ghost boxes drawn');
    H.assert(ghost.strip.includes('盾騎士') && ghost.strip.includes('紅組'), `desktop strip shows the label (${ghost.strip})`);
    H.assert(drawArmed - drawIdle <= 2, `armed adds <= 2 draw calls (${drawIdle} -> ${drawArmed})`);
    await t.shot('sandbox-ghost');
    // press (lock), drag to the right (sets facing), release (place)
    const units = await t.eval(() => {
      const g = window.__game.game, pl = g.sandbox.placer;
      window.__game.mouse(0, true);
      window.__game.step(1);
      const lockPos = pl.pos.clone();
      const trig = g.rig.hands.right.buttons.trigger;
      const consumed = { pressed: trig.pressed, consumed: trig.consumed, active: trig.active };
      // point 3 m to the right of the locked point
      window.__sbt.aimAt(lockPos.x + 3, lockPos.y, lockPos.z);
      window.__game.step(2);
      const heading = pl.heading;
      return { state: pl.state, lock: lockPos.toArray(), heading, yaw: pl.yaw, consumed };
    });
    const before = await t.eval(() => window.__game.game.sandbox.things.length);
    // ghost unit positions right before release (module arrays are private: recompute via the same function)
    await t.eval(() => window.__game.mouse(0, false));
    await t.step(2);
    const placed = await t.eval((u) => {
      const g = window.__game.game, sb = g.sandbox, pl = sb.placer;
      const b = sb.batches.get(pl.lastBatch);
      const th = b ? b.things.map((x) => ({ p: x.ref.position.toArray(), yaw: x.ref.yaw, team: x.ref.team, paused: x.ref.aiPaused })) : [];
      return { state: pl.state, n: th.length, th, lastBatch: pl.lastBatch };
    }, units);
    console.log('drag', JSON.stringify(units), 'placed', JSON.stringify(placed));
    H.assert(units.consumed.pressed && units.consumed.consumed && !units.consumed.active, 'placing trigger consumed (no cast)');
    H.assert(units.state === 'locked', 'press locks the position');
    H.assert(Math.abs(units.heading - Math.PI / 2) < 1e-6, `drag to +X faces +X (heading ${units.heading.toFixed(3)})`);
    H.assert(placed.state === 'armed' && placed.n === 3, 'release placed 3 knights and stays armed');
    {
      // expected unit centres: line perpendicular to heading +X -> along Z through the locked point
      const L = units.lock, ex = placed.th.map((x) => x.p).sort((a, b) => a[2] - b[2]);
      const spacing = 2 * 0.45 + 0.6;
      for (let i = 0; i < 3; i++) {
        const want = [L[0], L[2] + (i - 1) * spacing];
        const d = Math.hypot(ex[i][0] - want[0], ex[i][2] - want[1]);
        H.assert(d < 0.3, `unit ${i} within 0.3 m of the ghost (${d.toFixed(3)})`);
      }
      for (const x of placed.th) {
        const want = units.yaw;
        const err = Math.abs(Math.atan2(Math.sin(x.yaw - want), Math.cos(x.yaw - want)));
        H.assert(err < 8 * Math.PI / 180, `unit facing within 8 deg of the ghost (${(err * 180 / Math.PI).toFixed(1)})`);
        H.assert(x.team === 'red' && x.paused === true, 'team and AI option applied');
      }
    }
    await t.step(70);
    await t.eval((L) => { const g = window.__game.game; g.sandbox.placer.disarm(true); window.__sbt.aimAt(L[0], L[1] + 0.6, L[2]); }, units.lock);
    await t.step(2);
    await t.shot('sandbox-placed-group');
    // 12-unit formation in <= 3 frames
    const twelve = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, pl = sb.placer;
      sb.arm('core:actor.golem', { count: 12, formation: 'cluster', ai: false });
      const tg = window.__sbt.findFlat(9, g.player.position) || { x: g.player.position.x, z: g.player.position.z - 12 };
      window.__sbt.aimAt(tg.x, g.terrain.heightAt(tg.x, tg.z), tg.z);
      G.step(2);
      const valid = pl.valid, ok = pl.unitsOk, reason = pl.reason;
      G.mouse(0, true); G.step(1); G.mouse(0, false); G.step(1);
      const b = sb.batches.get(pl.lastBatch);
      const n1 = b ? b.things.length : 0;
      G.step(2);
      const n3 = b ? b.things.length : 0;
      return { valid, ok, reason, n1, n3 };
    });
    console.log('twelve', JSON.stringify(twelve));
    H.assert(twelve.n3 === twelve.ok && twelve.ok >= 10, `12-unit formation placed within 3 frames (${twelve.n3}/${twelve.ok})`);
    // shortcuts: Z = undo, C = cancel
    const keys = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox;
      const n0 = sb.things.length;
      G.press('KeyZ', true); G.step(1); G.press('KeyZ', false); G.step(1);
      const n1 = sb.things.length;
      G.press('KeyC', true); G.step(1); G.press('KeyC', false); G.step(1);
      return { n0, n1, state: sb.placer.state };
    });
    console.log('keys', JSON.stringify(keys));
    H.assert(keys.n1 < keys.n0 && keys.state === 'idle', 'Z undoes the last batch, C cancels placing');

    // ------------------------------------------------------------------ invalid: water, slope, player overlap, budget
    const invalid = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, pl = sb.placer, t = g.terrain, out = {};
      const p = g.player.position;
      // player overlap: a big footprint right at the feet
      sb.arm('core:actor.brute', { count: 1 });
      window.__sbt.aimAt(p.x, t.heightAt(p.x, p.z - 1.2), p.z - 1.2);
      G.step(2);
      out.player = { valid: pl.valid, reason: pl.reason };
      // water: find a water point and stand near it
      let w = null;
      for (let x = -60; x <= 60 && !w; x += 2) for (let z = -60; z <= 60 && !w; z += 2) if (t.isWater(x, z) && t.isWater(x + 2, z) && t.isWater(x - 2, z) && t.isWater(x, z + 2) && t.isWater(x, z - 2)) w = { x, z };
      if (w) {
        G.teleport(w.x + 6, 0, w.z); G.step(2);
        window.__sbt.aimAt(w.x, g.terrain.waterLevel, w.z); G.step(2);
        out.water = { valid: pl.valid, reason: pl.reason, pt: pl.pos.toArray() };
      }
      // slope: steepest cell over 1 m
      let best = null, bs = 0;
      for (let x = -56; x <= 56; x += 1) for (let z = -56; z <= 56; z += 1) {
        if (t.isWater(x, z)) continue;
        const s = Math.abs(t.heightAt(x + 0.5, z) - t.heightAt(x - 0.5, z)) + Math.abs(t.heightAt(x, z + 0.5) - t.heightAt(x, z - 0.5));
        if (s > bs) { bs = s; best = { x, z }; }
      }
      if (best && bs > 0.8) {
        sb.arm('core:actor.golem', { count: 1 });
        pl.state = 'armed';
        pl.pos.set(best.x, t.heightAt(best.x, best.z), best.z);
        pl.heading = 0;
        pl._evaluate();
        out.slope = { valid: pl.valid, reason: pl.reason, s: bs };
      }
      // budget: fill to the quest cap, then the ghost turns invalid
      sb.tier = 'quest';
      const fq = window.__sbt.findFlat(8);
      G.teleport(fq.x + 10, fq.y + 0.1, fq.z); G.step(2);
      const q = new G.THREE.Vector3(fq.x, fq.y, fq.z);
      for (let i = 0; i < 2; i++) sb.placeAt('core:actor.golem', q, 0, { count: 12, quiet: true, now: true, ai: false });
      pl.state = 'armed'; pl.pos.copy(q); pl.pos.x += 8; pl.pos.y = t.heightAt(pl.pos.x, pl.pos.z); pl._evaluate();
      out.budget = { valid: pl.valid, reason: pl.reason, actors: sb.budget().actors };
      sb.clear('all', true);
      sb.tier = 'desktop';
      sb.disarm();
      return out;
    });
    console.log('invalid', JSON.stringify(invalid));
    H.assert(!invalid.player.valid && invalid.player.reason.includes('重なって'), 'invalid when overlapping the player');
    H.assert(invalid.water && !invalid.water.valid && invalid.water.reason.includes('水'), 'invalid on water');
    H.assert(invalid.slope && !invalid.slope.valid && invalid.slope.reason.includes('傾'), `invalid on a steep slope (${JSON.stringify(invalid.slope)})`);
    H.assert(!invalid.budget.valid && invalid.budget.reason.includes('24体'), 'invalid over the budget');

    // ------------------------------------------------------------------ remove pointed (sandbox actor, sandbox structure, world structure)
    const rem = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE, out = {};
      const s = window.__sbt.findFlat(6);
      G.teleport(s.x, s.y + 0.1, s.z); G.step(3);
      const ap = new T.Vector3(s.x, s.y, s.z - 6);
      sb.placeAt('core:actor.golem', ap, 0, { ai: false, quiet: true, now: true });
      G.step(80, 1 / 72, false);
      window.__sbt.aimAt(ap.x, ap.y + 1, ap.z); G.step(1);
      out.actor = sb.removePointed(g.rig.head, g.rig.headForward, true);
      const bp = new T.Vector3(s.x + 0.5, s.y, s.z - 6);
      sb.placeAt('core:bp.crates', bp, 0, { quiet: true, now: true });
      G.step(2, 1 / 72, false);
      const st0 = g.pieces.structures.size;
      const sth = sb.things.find((x) => x.kind === 'structure');
      out.owns = sth ? sb.ownsStructure(sth.ref.id) : null;
      const sid = sth ? sth.ref.id : -1;
      window.__sbt.aimAt(bp.x, bp.y + 0.4, bp.z); G.step(1);
      out.batch = sb.removePointed(g.rig.head, g.rig.headForward, true);
      out.ownsAfter = sb.ownsStructure(sid);
      out.structDrop = st0 - g.pieces.structures.size;
      // a village structure: nearest stored instance with pieces
      const inst = g.worldgen.instances.find((i) => i.structure && i.structure.pieces.size > 20 && ['house', 'tower', 'stall'].includes(i.name));
      if (inst) {
        const c = [...inst.structure.pieces][0].position;
        G.teleport(c.x + 9, 0, c.z); G.step(3);
        window.__sbt.aimAt(c.x, c.y, c.z); G.step(1);
        const n0 = inst.structure.pieces.size;
        out.world = sb.removePointed(g.rig.head, g.rig.headForward);
        out.toast = window.__sbt.toast();
        out.worldPieces = [n0, inst.structure.pieces.size];
      }
      // X key = remove pointed (nothing there now -> null, no error)
      G.press('KeyX', true); G.step(1); G.press('KeyX', false); G.step(1);
      return out;
    });
    console.log('remove pointed', JSON.stringify(rem));
    H.assert(rem.actor === 'actor', 'remove pointed: sandbox actor');
    H.assert(rem.batch === 'batch' && rem.structDrop === 1, 'remove pointed: sandbox structure batch');
    H.assert(rem.owns === true && rem.ownsAfter === false, 'ownsStructure(id): true for a placed structure, false once removed');
    H.assert(rem.world === 'structure' && rem.toast.includes('リセット'), 'remove pointed: village structure with the reset toast');

    // ------------------------------------------------------------------ clear + idle cost
    const clr = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      const s = window.__sbt.findFlat(8);
      const p = new T.Vector3(s.x, s.y, s.z);
      sb.placeAt('core:actor.golem', p, 0, { count: 4, ai: false, quiet: true, now: true });
      sb.placeAt('core:actor.wolf', p.clone().setX(p.x + 4), 0, { count: 2, team: 'player', ai: false, quiet: true, now: true });
      sb.placeAt('core:bp.barrel', p.clone().setX(p.x - 4), 0, { count: 3, quiet: true, now: true });
      const before = sb.things.length;
      const allies = sb.clear('allies', true);
      const enemies = sb.clear('enemies', true);
      const objects = sb.clear('objects', true);
      sb.clear('all', true);
      G.step(2, 1 / 72, false);
      // idle cost of Sandbox.update (nothing armed, nothing placed)
      const N = 1000, t0 = performance.now();
      for (let i = 0; i < N; i++) sb.update(1 / 72);
      const idleMs = (performance.now() - t0) / N;
      return { before, allies, enemies, objects, after: sb.things.length, idleMs };
    });
    console.log('clear', JSON.stringify(clr));
    H.assert(clr.allies === 2 && clr.enemies >= 4 && clr.objects >= 3 && clr.after === 0, 'clear by group');
    H.assert(clr.idleMs < 0.02, `Sandbox.update idle < 0.02 ms (${clr.idleMs.toFixed(4)})`);

    // ------------------------------------------------------------------ armed allocation check (placer.update alone)
    const heap = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, pl = sb.placer;
      if (!performance.memory) return null;
      sb.arm('core:actor.golem', { count: 12, formation: 'ring' });
      G.step(2);
      for (let i = 0; i < 200; i++) pl.update(1 / 72);      // warm
      const m0 = performance.memory.usedJSHeapSize;
      for (let i = 0; i < 600; i++) pl.update(1 / 72);
      const m1 = performance.memory.usedJSHeapSize;
      sb.disarm();
      return { delta: m1 - m0 };
    });
    console.log('heap (600 armed placer updates)', JSON.stringify(heap));
    if (heap) H.assert(heap.delta < 64 * 1024, `placer.update allocates nothing measurable (${heap.delta} B)`);

    // ------------------------------------------------------------------ legacy ui.spawn still works (forwards to placeAt)
    const legacy = await t.eval(() => {
      const g = window.__game.game, sb = g.sandbox, n0 = sb.things.length, a0 = g.actors.list.length;
      g.ui.spawn('actor', 'golem');
      g.ui.spawn('structure', 'crates');
      return { things: sb.things.length - n0, actors: g.actors.list.length - a0 };
    });
    console.log('legacy ui.spawn', JSON.stringify(legacy));
    H.assert(legacy.things === 2 && legacy.actors >= 1, 'ui.spawn forwards to the sandbox');

    const errs = await t.errors();
    const consoleErr = t.logs.filter((l) => l.startsWith('[error]') || l.startsWith('[pageerror]'));
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    H.assert(consoleErr.length === 0, `no console errors: ${consoleErr.slice(0, 5).join(' | ')}`);
  } finally { await t.close(); }
}

async function xr() {
  const t = await H.start({ query: 'test&emu=1&mode=sandbox' });
  try {
    await t.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
    await t.step(20);
    await installHelpers(t);
    const st = await t.state();
    H.assert(st.xr, 'XR presenting');
    const spot = await t.eval(() => { const s = window.__sbt.findFlat(8); window.__game.teleport(s.x, s.y + 0.1, s.z); return s; });
    await t.step(4);
    // aim the right controller at a ground point 6 m ahead of the head (controller pose is dolly-local)
    const aim = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig;
      const f = rig.headForward.clone(); f.y = 0; f.normalize();
      const tg = rig.head.clone().addScaledVector(f, 6); tg.y = g.terrain.heightAt(tg.x, tg.z);
      window.__aimXR = (side, wt) => {
        const local = rig.dolly.worldToLocal(wt.clone());
        const headLocal = rig.dolly.worldToLocal(rig.head.clone());
        const pos = headLocal.clone().add(new T.Vector3(side === 'right' ? 0.18 : -0.18, -0.32, -0.25));
        const m = new T.Matrix4().lookAt(pos, local, new T.Vector3(0, 1, 0));
        const q = new T.Quaternion().setFromRotationMatrix(m);
        const c = window.__xrDevice.controllers[side];
        c.position.set(pos.x, pos.y, pos.z); c.quaternion.set(q.x, q.y, q.z, q.w);
      };
      window.__aimXR('right', tg);
      window.__aimXR('left', tg.clone().add(new T.Vector3(-3, 1.5, 0)));
      window.__xrTarget = tg;
      return tg.toArray();
    });
    await t.page.waitForTimeout(150);
    await t.step(3);
    await t.eval(() => { window.__game.game.ui.toastHud.plane.group.visible = false; });
    await t.step(1);
    const drawIdle = (await t.state()).draw.calls;
    await t.eval(() => window.__game.game.sandbox.arm('core:actor.golem', { count: 2, formation: 'line', team: 'blue', ai: false, side: 'right' }));
    await t.step(3);
    const ghost = await t.eval(() => {
      const pl = window.__game.game.sandbox.placer, tg = window.__xrTarget;
      return { state: pl.state, valid: pl.valid, reason: pl.reason, d: Math.hypot(pl.pos.x - tg.x, pl.pos.z - tg.z), laser: pl.laser.visible, ghost: pl.ghost.visible, side: pl.side };
    });
    await t.shot('sandbox-xr-ghost');
    // toasts (the 3.5 s arming label, the mode's timed hints) are transient: measure the steady cost without them
    await t.eval(() => { window.__game.game.ui.toastHud.plane.group.visible = false; });
    await t.step(1);
    const drawArmed = (await t.state()).draw.calls;
    console.log('xr ghost', JSON.stringify(ghost), 'draws', drawIdle, drawArmed);
    H.assert(ghost.state === 'armed' && ghost.valid && ghost.d < 0.5, `XR: ghost follows the controller ray (${ghost.d.toFixed(2)} m)`);
    H.assert(ghost.laser && ghost.ghost, 'XR: laser + ghost visible');
    H.assert(drawArmed - drawIdle <= 2 * 2, `XR: armed adds <= 2 draw calls per eye (${drawIdle} -> ${drawArmed})`);
    // right trigger: consumed (no cast); left trigger: still active (casts)
    await t.eval(() => { window.__xrDevice.controllers.right.updateButtonValue('trigger', 1); window.__xrDevice.controllers.left.updateButtonValue('trigger', 1); });
    await t.page.waitForTimeout(100);
    await t.step(2);
    const trig = await t.eval(() => {
      const r = window.__game.game.rig.hands.right.buttons.trigger, l = window.__game.game.rig.hands.left.buttons.trigger;
      return { r: { pressed: r.pressed, active: r.active }, l: { pressed: l.pressed, active: l.active }, state: window.__game.game.sandbox.placer.state };
    });
    await t.eval(() => { window.__xrDevice.controllers.right.updateButtonValue('trigger', 0); window.__xrDevice.controllers.left.updateButtonValue('trigger', 0); });
    await t.page.waitForTimeout(100);
    await t.step(3);
    const placed = await t.eval(() => {
      const sb = window.__game.game.sandbox, b = sb.batches.get(sb.placer.lastBatch), tg = window.__xrTarget;
      return { n: b ? b.things.length : 0, team: b?.things[0]?.ref.team, d: b ? Math.min(...b.things.map((x) => Math.hypot(x.ref.position.x - tg.x, x.ref.position.z - tg.z))) : 99, state: sb.placer.state };
    });
    console.log('xr trigger', JSON.stringify(trig), 'placed', JSON.stringify(placed));
    H.assert(trig.r.pressed && !trig.r.active && trig.state === 'locked', 'XR: placing trigger consumed and locks');
    H.assert(trig.l.pressed && trig.l.active, 'XR: the other hand still casts');
    H.assert(placed.n === 2 && placed.team === 'blue' && placed.d < 1.5 && placed.state === 'armed', 'XR: release placed the pair at the pointed spot, still armed');
    await t.step(80);
    await t.shot('sandbox-xr-placed');
    // grip cancels
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('squeeze', 1));
    await t.page.waitForTimeout(100);
    await t.step(2);
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('squeeze', 0));
    await t.page.waitForTimeout(100);
    await t.step(2);
    const cancel = await t.eval(() => ({ state: window.__game.game.sandbox.placer.state, laser: window.__game.game.sandbox.placer.laser.visible }));
    H.assert(cancel.state === 'idle' && !cancel.laser, 'XR: grip cancels placing');
    // remove mode: point at the placed golem, trigger removes it
    const rm = await t.eval(async () => {
      const G = window.__game, g = G.game, sb = g.sandbox;
      const a = sb.things.find((x) => x.kind === 'actor')?.ref;
      if (!a) return { skip: true };
      sb.armRemove('right');
      window.__aimXR('right', a.center.clone());
      return { n0: sb.things.length };
    });
    await t.page.waitForTimeout(150);
    await t.step(2);
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 1));
    await t.page.waitForTimeout(100);
    await t.step(2);
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 0));
    await t.page.waitForTimeout(100);
    await t.step(2);
    const rm2 = await t.eval(() => ({ n1: window.__game.game.sandbox.things.length, state: window.__game.game.sandbox.placer.mode }));
    console.log('xr remove', JSON.stringify(rm), JSON.stringify(rm2));
    H.assert(!rm.skip && rm2.n1 === rm.n0 - 1, 'XR: 「指して消す」 removes the pointed actor');
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    const consoleErr = t.logs.filter((l) => l.startsWith('[error]') || l.startsWith('[pageerror]'));
    H.assert(consoleErr.length === 0, `no console errors: ${consoleErr.slice(0, 5).join(' | ')}`);
  } finally { await t.close(); }
}

// ====================================================================================================== spawn book (SB4)
// The book, clear, world and reset screens driven through the REAL UI: DOM clicks on desktop, the laser pointer of the
// emulated XR controller on the VR panel. Options: SBX_ONLY=book (both halves) | book-desktop | book-xr.
const bookShot = (t, name) => t.shot(`book-${name}`);

async function bookDesktop() {
  const t = await H.start({ query: 'test&mode=sandbox', width: 1280, height: 800 });
  const click = async (id, n = 2) => { await t.page.click(`.mf-panel [data-id="${id}"]`); await t.step(n); };
  const has = (id) => t.eval((id) => !!document.querySelector(`.mf-panel [data-id="${id}"]`), id);
  const top = () => t.eval(() => { const s = window.__game.game.ui.stack; return s.length ? s[s.length - 1].id : null; });
  try {
    await t.step(10);
    await installHelpers(t);
    await t.eval(() => { const s = window.__sbt.findFlat(8); window.__game.teleport(s.x, s.y + 0.1, s.z); window.__spot = s; });
    await t.step(4);
    // ---------------------------------------------------------------- pause rows
    await t.eval(() => window.__game.game.ui.showPause());
    await t.step(2);
    H.assert(await has('sbxBook') && await has('sbxReset'), 'pause menu: 召喚書 and リセット rows (sandbox)');
    await bookShot(t, 'pause-flat');
    await click('sbxBook');
    H.assert(await top() === 'sbx_book', 'pause -> 召喚書 opens sbx_book');
    const redraw = await t.eval(() => { const ui = window.__game.game.ui; const t0 = performance.now(); ui.refresh(true); return performance.now() - t0; });
    console.log('book redraw ms', redraw.toFixed(1));
    H.assert(redraw < 50, `book redraw < 50 ms (${redraw.toFixed(1)} ms)`);
    // ---------------------------------------------------------------- every category / sub lists its entries (12 per page)
    const cats = await t.eval(() => { const g = window.__game.game, R = g.sandbox.registry; return R.categories().map((c) => ({ id: c.id, name: c.name, subs: c.subs.map((s) => ({ id: s.id, name: s.name, n: R.visible(c.id, s.id, g).length })), n: R.visible(c.id, null, g).length })); });
    let listed = 0, bad = [];
    for (const c of cats) {
      await click(`tabs:${c.name}`);
      const n0 = await t.eval(() => document.querySelectorAll('.mf-panel .mf-card').length);
      if (n0 !== Math.min(12, c.n)) bad.push(`${c.id}: ${n0} cards for ${c.n}`);
      await bookShot(t, `cat-${c.id}-flat`);
      const subs = c.subs.filter((s) => s.n > 0);
      if (subs.length > 1) for (const s of subs) {
        await click(`chip:${s.name} ${s.n}`);
        let seen = await t.eval(() => [...document.querySelectorAll('.mf-panel .mf-card')].map((e) => e.dataset.id));
        const pages = Math.ceil(s.n / 12);
        for (let p = 1; p < pages; p++) {
          await click('next');
          seen = seen.concat(await t.eval(() => [...document.querySelectorAll('.mf-panel .mf-card')].map((e) => e.dataset.id)));
        }
        const uniq = new Set(seen).size;
        if (uniq !== s.n) bad.push(`${c.id}/${s.id}: ${uniq} of ${s.n}`);
        listed += uniq;
      } else listed += c.n;
    }
    console.log('book categories', cats.map((c) => `${c.id}:${c.n}`).join(' '), 'listed', listed, bad.join(' | '));
    H.assert(!bad.length && listed > 200, `every category / sub lists all its entries through the pager (${listed})`);
    // ---------------------------------------------------------------- choose -> options -> 指して置く -> place
    await click(`tabs:${cats.find((c) => c.id === 'enemy').name}`);
    await t.eval(() => { const ui = window.__game.game.ui; window.__game.game.sandbox.ui.sub.enemy = null; window.__game.game.sandbox.ui.page['enemy|'] = 0; ui.refresh(); });
    await t.step(2);
    await click('card:core:actor.golem');
    await bookShot(t, 'golem-flat');
    await click('sbxCount+'); await click('sbxCount+');
    await click('陣営:紅組'); await click('AI:止める'); await click('体力:×2'); await click('隊形:横一列');
    await click('sbxLevel+');
    const o = await t.eval(() => { const sb = window.__game.game.sandbox; return sb.registry.cleanOpts(sb.registry.get('core:actor.golem'), sb.ui.opts.enemy); });
    console.log('book opts', JSON.stringify(o));
    H.assert(o.count === 3 && o.team === 'red' && o.ai === false && o.hp === 2 && o.formation === 'line' && o.level === 2, 'options map 1:1 to SpawnOpts');
    await bookShot(t, 'golem-opts-flat');
    await click('sbxArm');
    const armed = await t.eval(() => { const g = window.__game.game, pl = g.sandbox.placer; return { open: g.ui.isMenuOpen(), state: pl.state, id: pl.entry?.id, count: pl.opts?.count, team: pl.opts?.team }; });
    H.assert(!armed.open && armed.state === 'armed' && armed.id === 'core:actor.golem' && armed.count === 3 && armed.team === 'red', `指して置く arms the placer and closes the book (${JSON.stringify(armed)})`);
    await t.eval(() => { const s = window.__spot, g = window.__game.game, f = g.rig.headForward.clone(); f.y = 0; f.normalize(); const p = g.rig.head.clone().addScaledVector(f, 6); window.__sbt.aimAt(p.x, g.terrain.heightAt(p.x, p.z), p.z); void s; });
    await t.step(3);
    const placed = await t.eval(() => { const G = window.__game, g = G.game, sb = g.sandbox; const n0 = sb.things.length; G.mouse(0, true); G.step(1); G.mouse(0, false); G.step(3);
      const b = sb.batches.get(sb.placer.lastBatch); return { n: sb.things.length - n0, team: b?.things[0]?.ref.team, frozen: b ? b.things.every((x) => x.ref.aiPaused) : false, hp: b?.things[0]?.ref.hpScale ?? null }; });
    console.log('placed', JSON.stringify(placed));
    H.assert(placed.n === 3 && placed.team === 'red' && placed.frozen, 'placed 3 red golems with AI stopped');
    await t.eval(() => window.__game.game.sandbox.disarm());
    // ---------------------------------------------------------------- 目の前に置く, ひとつ戻す, もう一度
    await t.eval(() => window.__game.game.sandbox.openBook());
    await t.step(2);
    H.assert(await top() === 'sbx_book', 'K / openBook opens the book directly');
    await click('card:core:actor.wisp');
    const n1 = await t.eval(() => window.__game.game.sandbox.things.length);
    await click('sbxFront', 4);
    const n2 = await t.eval(() => window.__game.game.sandbox.things.length);
    H.assert(n2 > n1 && await top() === 'sbx_book', `目の前に置く places at once and keeps the book open (${n1} -> ${n2})`);
    await click('sbxUndo', 3);
    const n3 = await t.eval(() => window.__game.game.sandbox.things.length);
    H.assert(n3 === n1, `ひとつ戻す removes the last batch (${n2} -> ${n3})`);
    await click('sbxAgain');
    const again = await t.eval(() => { const pl = window.__game.game.sandbox.placer; return { state: pl.state, id: pl.entry?.id, open: window.__game.game.ui.isMenuOpen() }; });
    H.assert(again.state === 'armed' && !again.open, `もう一度 re-arms the last entry (${again.id})`);
    await t.eval(() => window.__game.game.sandbox.disarm());
    // ---------------------------------------------------------------- weapons: direct equip
    await t.eval(() => window.__game.game.sandbox.openBook());
    await t.step(2);
    await click(`tabs:${cats.find((c) => c.id === 'weapon').name}`);
    const wid = await t.eval(() => document.querySelector('.mf-panel .mf-card')?.dataset.id?.slice(5));
    await click(`card:${wid}`);
    await bookShot(t, 'weapon-flat');
    await click('sbxEquipR');
    const eq = await t.eval((wid) => { const g = window.__game.game, e = g.sandbox.registry.get(wid); return { want: e.arsenalId, got: g.ui.registry?.equippedId?.('right') }; }, wid);
    H.assert(eq.got === eq.want, `武器: 右手に装備 equips ${eq.want} (${eq.got})`);
    // ---------------------------------------------------------------- 消去… screen
    await click('sbxClear');
    H.assert(await top() === 'sbx_clear', '消去… opens sbx_clear');
    await bookShot(t, 'clear-flat');
    await click('sbxClear:enemies', 3);
    const en = await t.eval(() => window.__game.game.sandbox.budget().actors);
    H.assert(en === 0, `敵を消す clears sandbox enemies (${en})`);
    await t.eval(() => { const G = window.__game, g = G.game, s = window.__spot; g.sandbox.placeAt('core:bp.crates', new G.THREE.Vector3(s.x + 3, s.y, s.z + 3), 0, { quiet: true, now: true }); });
    await click('sbxClear:all');
    await bookShot(t, 'clear-ask-flat');
    await click('sbxClearYes', 3);
    const left = await t.eval(() => window.__game.game.sandbox.things.length);
    H.assert(left === 0, `すべて消す (after はい) clears everything (${left})`);
    // ---------------------------------------------------------------- legacy 'sandbox' id forwards
    const legacy = await t.eval(() => { const ui = window.__game.game.ui; ui.hideMenu(); ui.open('sandbox', { tab: 'world', modal: true }); const a = ui.spec?.id; ui.hideMenu(); ui.open('sandbox', { tab: 'build', modal: true }); const b = ui.spec?.id, c = window.__game.game.sandbox.ui.cat; ui.hideMenu(); return { a, b, c }; });
    H.assert(legacy.a === 'sbx_world' && legacy.b === 'sbx_book' && legacy.c === 'object', `legacy 'sandbox' screen forwards (${JSON.stringify(legacy)})`);
    // ---------------------------------------------------------------- reset screen: terrain / buildings / near / everything (village)
    const prep = await t.eval(() => {
      const G = window.__game, g = G.game, t = g.terrain, W = g.worldgen, P = g.pieces, s = window.__spot;
      // a crater at the player, another far away, one village structure knocked down
      t.crater(s.x, s.z, 3, 1.0, {}); t.crater(s.x + 30, s.z, 3, 1.0, {});
      const inst = [...P.structures.keys()][0];
      const nStruct = P.structures.size; P.removeStructure(inst);
      window.__rs = { nStruct, far: [s.x + 30, s.z] };
      const i = t.indexAt(s.x, s.z);
      return { d0: i >= 0 ? t.h[i] - t.base[i] : null, nStruct, after: P.structures.size };
    });
    console.log('reset prep', JSON.stringify(prep));
    const dev = () => t.eval(() => { const t = window.__game.game.terrain, s = window.__spot, f = window.__rs.far;
      const at = (x, z) => { const i = t.indexAt(x, z); return i >= 0 ? Math.abs(t.h[i] - t.base[i]) : -1; };
      return { here: at(s.x, s.z), far: at(f[0], f[1]), structs: window.__game.game.pieces.structures.size }; });
    const openReset = async () => { await t.eval(() => window.__game.game.ui.showPause()); await t.step(2); await click('sbxReset'); };
    await openReset();
    H.assert(await top() === 'sbx_reset', 'pause -> リセット opens sbx_reset');
    await bookShot(t, 'reset-flat');
    await click('sbxReset:structures');
    await bookShot(t, 'reset-ask-flat');
    await click('sbxResetYes', 4);
    const r1 = await dev();
    console.log('after buildings-only', JSON.stringify(r1));
    H.assert(r1.structs >= prep.nStruct, `建物だけ: the knocked-down structure stands again (${prep.after} -> ${r1.structs})`);
    H.assert(r1.far > 0.3, `建物だけ: a crater far from buildings stays (${r1.far.toFixed(2)} m)`);
    await openReset();
    await click('segment:8 m'); await click('sbxReset:near'); await click('sbxResetYes', 4);
    const r2 = await dev();
    console.log('after near 8 m', JSON.stringify(r2));
    H.assert(r2.here === 0 && r2.far > 0.3, `自分のまわり 8 m restores here, keeps the far crater (${r2.here}, ${r2.far.toFixed(2)})`);
    await openReset();
    await click('sbxReset:terrain'); await click('sbxResetYes', 4);
    const r3 = await dev();
    H.assert(r3.far === 0 && r3.structs === r1.structs, `地形だけ restores the far crater, structures untouched (${r3.far}, ${r3.structs})`);
    await t.eval(() => { const G = window.__game, g = G.game, s = window.__spot; g.sandbox.placeAt('core:actor.golem', new G.THREE.Vector3(s.x + 4, s.y, s.z + 4), 0, { quiet: true, now: true }); });
    await openReset();
    await click('toggle:置いたものも消す'); await click('toggle:敵・味方も消す');
    await click('sbxReset:all'); await click('sbxResetYes', 6);
    const r4 = await t.eval(() => ({ things: window.__game.game.sandbox.things.length, toast: window.__sbt.toast() }));
    console.log('after all', JSON.stringify(r4));
    H.assert(r4.things === 0 && /元に戻しました/.test(r4.toast), `すべて + 置いたものも消す: sandbox things gone, toast (${r4.toast})`);
    // ---------------------------------------------------------------- world screen: switch map (village -> arena)
    await t.eval(() => window.__game.game.sandbox.openBook()); await t.step(2);
    await click('sbxWorld');
    await bookShot(t, 'world-flat');
    await click('場所:闘技場', 10);
    const map = await t.eval(() => ({ layout: window.__game.game.worldgen.layout, mode: window.__game.game.modes.current?.id, set: window.__game.game.settings.sandboxMap }));
    H.assert(map.layout === 'arena' && map.mode === 'sandbox' && map.set === 'arena', `場所 restarts the sandbox in the arena (${JSON.stringify(map)})`);
    await t.eval(() => window.__game.game.sandbox.openBook()); await t.step(2);
    const hold = await t.eval(() => window.__game.game.sandbox.holdUntilStart);
    H.assert(hold === true, '開戦まで待機 defaults to ON in the arena (sbxHold auto)');
    await bookShot(t, 'arena-book-flat');
    await t.eval(() => window.__game.game.ui.hideMenu());
    // ---------------------------------------------------------------- scored mode: reset allowed, run marked 記録なし
    await t.eval(() => { window.__game.game.modes.start('pve', { map: 'village' }); }); await t.step(20);
    await openReset();
    const warn = await t.eval(() => document.querySelector('.mf-panel')?.textContent.includes('この挑戦は記録に残らなくなります'));
    await bookShot(t, 'reset-scored-flat');
    await click('sbxReset:terrain'); await click('sbxResetYes', 4);
    const asst = await t.eval(() => ({ scored: window.__game.game.modes.current?.scored, assisted: window.__game.game.modes.current?.assisted, book: !!document.querySelector('.mf-panel [data-id="sbxBook"]') }));
    H.assert(warn && asst.scored && asst.assisted, `迎撃: reset shows the warning and marks the run 記録なし (${JSON.stringify(asst)})`);
    // ---------------------------------------------------------------- main menu 「場所」 row + settings tab
    await t.eval(() => { window.__game.game.modes.start('title'); }); await t.step(10);
    await t.eval(() => window.__game.game.ui.showMainMenu()); await t.step(2);
    H.assert(await has('サンドボックスの場所:村'), 'main menu: 場所 row under サンドボックス');
    await bookShot(t, 'main-flat');
    await click('サンドボックスの場所:村');
    const sm = await t.eval(() => window.__game.game.settings.sandboxMap);
    H.assert(sm === 'village', `main menu 場所 sets settings.sandboxMap (${sm})`);
    await t.eval(() => { const ui = window.__game.game.ui; ui.open('settings'); }); await t.step(2);
    await click('tabs:サンドボックス');
    await bookShot(t, 'settings-flat');
    await click('開戦まで待機:切');
    H.assert(await t.eval(() => window.__game.game.settings.sbxHold) === 'off', 'settings: 開戦まで待機 stored in settings.sbxHold');
    await t.eval(() => { const s = window.__game.game.settings; s.sbxHold = 'auto'; s.sandboxMap = 'village'; window.__game.game.saveSettings?.(); });
    const errs = await t.errors();
    const consoleErr = t.logs.filter((l) => l.startsWith('[error]') || l.startsWith('[pageerror]'));
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    H.assert(consoleErr.length === 0, `no console errors: ${consoleErr.slice(0, 5).join(' | ')}`);
  } finally { await t.close(); }
}

async function bookXR() {
  const t = await H.start({ query: 'test&emu=mono&mode=sandbox' });
  try {
    await t.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
    await t.step(30);
    await installHelpers(t);
    await t.eval(() => { const s = window.__sbt.findFlat(8); window.__game.teleport(s.x, s.y + 0.1, s.z); });
    await t.step(4);
    /** Aim the right controller at a panel region (by key) and pull the trigger. */
    const xrClick = async (key) => {
      const ok = await t.eval((key) => {
        const g = window.__game.game, T = window.__game.THREE, pl = g.ui.menuPanel, rig = g.rig;
        const r = pl.regions.find((x) => x.key === key);
        if (!r) return false;
        const pt = new T.Vector3(pl.localX(r.x + r.w / 2), pl.localY(r.y + r.h / 2), 0).applyMatrix4(pl.group.matrixWorld);
        const local = rig.dolly.worldToLocal(pt.clone()), headLocal = rig.dolly.worldToLocal(rig.head.clone());
        const pos = headLocal.clone().add(new T.Vector3(0.18, -0.32, -0.25));
        const q = new T.Quaternion().setFromRotationMatrix(new T.Matrix4().lookAt(pos, local, new T.Vector3(0, 1, 0)));
        const c = window.__xrDevice.controllers.right;
        c.position.set(pos.x, pos.y, pos.z); c.quaternion.set(q.x, q.y, q.z, q.w);
        return true;
      }, key);
      if (!ok) return false;
      await t.page.waitForTimeout(120); await t.step(3);
      const hover = await t.eval(() => window.__game.game.ui.pointers[1]?.hoverKey);
      await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 1));
      await t.page.waitForTimeout(100); await t.step(2);
      await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 0));
      await t.page.waitForTimeout(100); await t.step(3);
      return hover === key;
    };
    const top = () => t.eval(() => { const s = window.__game.game.ui.stack; return s.length ? s[s.length - 1].id : null; });
    const panelH = () => t.eval(() => { const p = window.__game.game.ui.menuPanel; return { usedH: p.usedH, H: p.H, w: p.usedW }; });
    await t.eval(() => window.__game.game.ui.showPause()); await t.step(4);
    await bookShot(t, 'pause-xr');
    H.assert(await xrClick('sbxBook') && await top() === 'sbx_book', 'XR: laser click 召喚書 opens the book');
    const cats = await t.eval(() => window.__game.game.sandbox.registry.categories().map((c) => ({ id: c.id, name: c.name })));
    const sizes = [];
    for (const c of cats) {
      await t.eval((id) => { window.__game.game.sandbox.ui.cat = id; window.__game.game.ui.refresh(); }, c.id);
      await t.step(2);
      // select the first card so the option pane is at its tallest
      const first = await t.eval(() => window.__game.game.ui.menuPanel.regions.find((r) => r.key.startsWith('card:'))?.key || null);
      if (first) await xrClick(first);
      const ph = await panelH();
      sizes.push(`${c.id}:${ph.usedH}`);
      H.assert(ph.usedH < ph.H, `XR: book panel for ${c.id} fits (${ph.usedH} < ${ph.H} px)`);
      await bookShot(t, `cat-${c.id}-xr`);
    }
    console.log('xr book heights', sizes.join(' '));
    await t.eval(() => { window.__game.game.sandbox.ui.cat = 'enemy'; window.__game.game.sandbox.ui.sub.enemy = null; window.__game.game.ui.refresh(); });
    await t.step(2);
    H.assert(await xrClick('card:core:actor.golem'), 'XR: card click');
    H.assert(await xrClick('陣営:蒼組'), 'XR: team segment click');
    await bookShot(t, 'golem-xr');
    H.assert(await xrClick('sbxArm'), 'XR: 指して置く click');
    const armed = await t.eval(() => { const g = window.__game.game, pl = g.sandbox.placer; return { open: g.ui.isMenuOpen(), state: pl.state, team: pl.opts?.team }; });
    H.assert(!armed.open && armed.state === 'armed' && armed.team === 'blue', `XR: armed from the panel (${JSON.stringify(armed)})`);
    await t.eval(() => window.__game.game.sandbox.disarm());
    await t.eval(() => window.__game.game.sandbox.openBook()); await t.step(3);
    H.assert(await xrClick('sbxClear') && await top() === 'sbx_clear', 'XR: 消去… opens the clear screen');
    await bookShot(t, 'clear-xr');
    H.assert(await xrClick('sbxResetLink') && await top() === 'sbx_reset', 'XR: リセット… link opens the reset screen');
    await bookShot(t, 'reset-xr');
    H.assert(await xrClick('sbxReset:terrain'), 'XR: 地形だけ click');
    await bookShot(t, 'reset-ask-xr');
    H.assert(await xrClick('sbxResetYes') && !(await t.eval(() => window.__game.game.ui.isMenuOpen())), 'XR: はい resets and closes the menu');
    await t.eval(() => { window.__game.game.ui.showPause(); window.__game.game.ui.open('sbx_world'); }); await t.step(3);
    await bookShot(t, 'world-xr');
    await t.eval(() => { const ui = window.__game.game.ui; ui.hideMenu(); ui.open('settings', { modal: true }); ui.stack[ui.stack.length - 1].st.tab = 'sbx'; ui.refresh(true); }); await t.step(3);
    await bookShot(t, 'settings-xr');
    await t.eval(() => window.__game.game.ui.hideMenu());
    const errs = await t.errors();
    const consoleErr = t.logs.filter((l) => l.startsWith('[error]') || l.startsWith('[pageerror]'));
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    H.assert(consoleErr.length === 0, `no console errors: ${consoleErr.slice(0, 5).join(' | ')}`);
  } finally { await t.close(); }
}

// ====================================================================================== SB5: things (toys, explosives,
// pick-ups). SBX_ONLY=things | things-xr
async function things() {
  const t = await H.start({ query: 'test&mode=sandbox', width: 960, height: 540 });
  try {
    await t.step(10);
    await installHelpers(t);
    // ------------------------------------------------------------------ registry
    const reg = await t.eval(() => {
      const sb = window.__game.game.sandbox, R = sb.registry;
      return { toys: R.list('object', 'toy').map((e) => e.id), exps: R.list('object', 'explosive').map((e) => e.id), racks: R.list('weapon').filter((e) => e.rack).map((e) => e.id) };
    });
    console.log('toys', reg.toys.length, 'explosives', reg.exps.length, 'racks', reg.racks.length);
    H.assert(reg.toys.length === 12, `12 toys registered (${reg.toys.length})`);
    H.assert(reg.exps.length === 3, `3 explosives registered (${reg.exps.length})`);
    H.assert(reg.racks.length >= 8 && reg.racks.includes('core:rack.blade'), `racks for the weapon subs (${reg.racks.join(',')})`);
    // ------------------------------------------------------------------ every toy / explosive: spawns, rests, can be destroyed
    const spot = await t.eval(() => window.__sbt.findFlat(12));
    H.assert(spot, 'flat spot');
    await t.eval((s) => { window.__game.teleport(s.x, s.y + 0.1, s.z + 14); window.__sbt.aimAt(s.x, s.y + 1, s.z); }, spot);
    await t.step(5);
    const ids = reg.toys.concat(['core:exp.keg', 'core:exp.stone', 'core:exp.row']);
    for (let k = 0; k < ids.length; k++) {
      const id = ids[k];
      const r = await t.eval(([id, s, k]) => {
        const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
        const exp = id.startsWith('core:exp');
        const pos = new T.Vector3(s.x + (exp ? (k % 3) * 4 - 4 : 0), 0, s.z + (exp ? -4 : 0));
        pos.y = g.terrain.heightAt(pos.x, pos.z);
        const b = sb.placeAt(id, pos, 0, { quiet: true, now: true });
        if (!b) return { id, err: 'placeAt refused' };
        const refs = sb.batches.get(b).things.map((x) => x.ref);
        const pieces = () => {
          const out = [];
          for (const r of refs) {
            if (r.pieces instanceof Set) for (const p of r.pieces) out.push(p);
            if (r.kind === 'sbxGroup') { if (r.st) for (const p of r.st.pieces) out.push(p); for (const p of r.dyn) out.push(p); }
          }
          return out;
        };
        const p0 = pieces(), n0 = p0.length;
        const start = p0.map((p) => p.position.clone());
        G.step(180, 1 / 72, false);         // 2.5 s to settle
        const p1 = pieces();
        let moving = 0, alive = 0, fell = 0;
        for (let i = 0; i < p1.length; i++) {
          const p = p1[i];
          if (!p.alive) continue;
          alive++;
          if (!p.static && p.body) { const v = p.body.linvel(); if (Math.hypot(v.x, v.y, v.z) > 0.25) moving++; }
          const j = p0.indexOf(p);
          if (j >= 0 && p.position.distanceTo(start[j]) > 0.35) fell++;
        }
        const rest = { n0, alive, moving, fell, things: sb.batches.get(b).things.length };
        // destroy
        const det0 = sb.explosives.detonated;
        if (exp) { for (const p of p1) sb.explosives.ignite(p); }
        else g.worldFX.explode(pos.clone().add(new T.Vector3(0, 0.8, 0)), { radius: 3.5, damage: 400, force: 16, pieces: true });
        G.step(90, 1 / 72, false);
        let changed = 0;
        for (let i = 0; i < p1.length; i++) {
          const p = p1[i], j = p0.indexOf(p);
          if (!p.alive || !p.static || (j >= 0 && p.position.distanceTo(start[j]) > 0.3) || p.hp < p.maxHp) changed++;
        }
        const det = sb.explosives.detonated - det0;
        sb.removeBatch(b); g.pieces.clearDebris(); G.step(2, 1 / 72, false);
        return { id, rest, changed, det, total: p1.length };
      }, [id, spot, k]);
      console.log('thing', JSON.stringify(r));
      H.assert(!r.err, `${id}: ${r.err}`);
      H.assert(r.rest.n0 > 0 && r.rest.alive >= Math.ceil(r.rest.n0 * 0.9), `${id}: spawns and stays (${JSON.stringify(r.rest)})`);
      const ball = id === 'core:toy.ball' || id === 'core:toy.bigball';     // balls keep rolling on uneven ground (by design)
      if (!ball) H.assert(r.rest.moving === 0, `${id}: comes to rest (${r.rest.moving} still moving)`);
      const loose = ball || id === 'core:toy.seesaw';
      if (!loose) H.assert(r.rest.fell <= Math.max(1, r.rest.n0 * 0.1), `${id}: does not collapse by itself (${r.rest.fell} moved)`);
      if (id.startsWith('core:exp')) H.assert(r.det === r.total, `${id}: every charge exploded (${r.det}/${r.total})`);
      else H.assert(r.changed >= 1, `${id}: a blast destroys / moves it (${r.changed}/${r.total})`);
    }
    // ------------------------------------------------------------------ the object set (screenshot)
    const spot2 = await t.eval(() => window.__sbt.findFlat(12));
    await t.eval((s) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      const put = (id, dx, dz, yaw = 0) => { const p = new T.Vector3(s.x + dx, 0, s.z + dz); p.y = g.terrain.heightAt(p.x, p.z); return sb.placeAt(id, p, yaw, { quiet: true, now: true }); };
      put('core:toy.wall_brick', -5, -7); put('core:toy.domino', 4.5, -7, Math.PI / 2);
      put('core:toy.blocks', -7.5, -2); put('core:toy.crates', -3, -2); put('core:toy.barrels', 1.5, -2); put('core:toy.ramp', 6.5, -2.5);
      put('core:toy.seesaw', -7, 3, Math.PI / 2); put('core:toy.pillar_ice', -3.5, 3); put('core:toy.pillar_crystal', -1, 3);
      put('core:toy.plate', 2, 3); put('core:toy.ball', 4.5, 3); put('core:toy.bigball', 7, 3);
      put('core:exp.keg', -1.5, 6.5); put('core:exp.stone', 0.5, 6.5); put('core:exp.keg', 2.5, 6.5);
      G.teleport(s.x, g.terrain.heightAt(s.x, s.z + 12.5) + 0.1, s.z + 12.5);
      G.step(150, 1 / 72, false);
      window.__sbt.aimAt(s.x, s.y - 0.4, s.z - 1);
    }, spot2);
    await t.step(3);
    await t.shot('sbx-objects');
    const placedOk = await t.eval(() => window.__game.game.sandbox.things.length);
    H.assert(placedOk >= 15, `object set placed (${placedOk} things)`);
    await t.eval(() => { const g = window.__game.game; g.sandbox.clear('all', true); g.pieces.clearDebris(); window.__game.step(3, 1 / 72, false); });
    // ------------------------------------------------------------------ keg chain of 24
    const chain = await t.eval((s) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE, ex = sb.explosives;
      G.teleport(s.x, g.terrain.heightAt(s.x, s.z + 18) + 0.1, s.z + 18);
      const pieces = [];
      for (let r = 0; r < 2; r++) for (let i = 0; i < 12; i++) {
        const p = new T.Vector3(s.x - 8.8 + i * 1.6, 0, s.z - 2 + r * 1.6); p.y = g.terrain.heightAt(p.x, p.z);
        const b = sb.placeAt('core:exp.keg', p, 0, { quiet: true, now: true });
        const st = b && sb.batches.get(b).things[0]?.ref;
        if (st) for (const pc of st.pieces) pieces.push(pc);
      }
      const n = ex.count, det0 = ex.detonated;
      G.step(20, 1 / 72, false);
      ex.maxPerFrame = 0;
      ex.ignite(pieces[0]);
      let maxEx = 0, frames = 0, maxStep = 0;
      for (let f = 0; f < 600 && ex.detonated - det0 < n; f++) { G.step(1, 1 / 72, false); frames++; maxEx = Math.max(maxEx, G.stepExcess()); maxStep = Math.max(maxStep, ex.maxPerFrame); }
      return { n, det: ex.detonated - det0, frames, maxPerFrame: ex.maxPerFrame, maxStepExcess: +maxEx.toFixed(2), left: ex.count };
    }, spot2);
    console.log('keg chain', JSON.stringify(chain));
    H.assert(chain.n === 24, `24 kegs placed (${chain.n})`);
    H.assert(chain.det === 24 && chain.left === 0, `keg chain detonates completely (${chain.det}/24)`);
    H.assert(chain.maxPerFrame <= 4, `<= 4 explosions per frame (${chain.maxPerFrame})`);
    await t.eval(() => { const g = window.__game.game; g.sandbox.clear('all', true); g.pieces.clearDebris(); window.__game.step(3, 1 / 72, false); });
    // ------------------------------------------------------------------ sandbox structures do not flatten the terrain
    const flat = await t.eval((s) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE, t = g.terrain;
      const c = new T.Vector3(s.x + 3, 0, s.z + 3);
      g.worldFX.crater(c, 2.5, 0.8, {});
      G.step(30, 1 / 72, false);
      const hash = () => { let h = 0; for (let x = -8; x <= 8; x++) for (let z = -8; z <= 8; z++) h = (h * 31 + Math.round(t.heightAt(c.x + x, c.z + z) * 1000)) | 0; return h; };
      const h0 = hash();
      const p = c.clone().add(new T.Vector3(2.2, 0, 0)); p.y = t.heightAt(p.x, p.z);
      const b = sb.placeAt('core:bp.house', p, 0, { quiet: true, now: true });
      G.step(2, 1 / 72, false);
      const h1 = hash();
      sb.removeBatch(b);
      return { h0, h1, b };
    }, spot2);
    H.assert(flat.b && flat.h0 === flat.h1, `a house placed on a crater rim leaves the heights unchanged (${JSON.stringify(flat)})`);
    // ------------------------------------------------------------------ pick-ups: rack, plate draw calls, desktop grab
    const spot3 = await t.eval((a) => window.__sbt.findFlat(6, a), spot2);
    const rack = await t.eval((s) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      G.teleport(s.x, g.terrain.heightAt(s.x, s.z + 6) + 0.1, s.z + 6);
      G.step(3, 1 / 72, false);
      window.__sbt.aimAt(s.x, s.y + 1.5, s.z - 30);     // look away: no model, no prompt
      G.step(2, 1 / 72, false);
      const d0 = g.renderer.info.render.calls;
      const p = new T.Vector3(s.x, 0, s.z); p.y = g.terrain.heightAt(p.x, p.z);
      const b = sb.placeAt('core:rack.blade', p, 0, { quiet: true, now: true });
      const pks = sb.pickups.list.slice();
      G.step(2, 1 / 72, false);
      const d1 = g.renderer.info.render.calls;
      sb.pickups.mesh.visible = false; G.step(1, 1 / 72, false);
      const dHidden = g.renderer.info.render.calls;
      sb.pickups.mesh.visible = true; G.step(1, 1 / 72, false);
      return { b, n: pks.length, ids: pks.map((x) => x.arsenalId), d0, d1, dHidden, things: sb.batches.get(b)?.things.length };
    }, spot3);
    console.log('rack', JSON.stringify(rack));
    H.assert(rack.n === 5 && rack.things === 5, `rack = 5 pedestals in one batch (${rack.n})`);
    H.assert(rack.d1 - rack.dHidden === 1, `all pick-up plates = 1 draw call (+${rack.d1 - rack.dHidden}; pedestals in the piece batches: +${rack.dHidden - rack.d0})`);
    await t.eval((s) => { const g = window.__game.game; window.__game.teleport(s.x + 0.4, g.terrain.heightAt(s.x, s.z + 2.6) + 0.1, s.z + 2.6); window.__sbt.aimAt(s.x, s.y + 1.1, s.z); }, spot3);
    await t.step(3);
    await t.shot('sbx-rack');
    await t.eval(() => { const pk = window.__game.game.sandbox.pickups.list[2]; window.__sbt.aimAt(pk.pos.x, pk.pos.y, pk.pos.z); });
    await t.step(3);
    const near = await t.eval(() => {
      const g = window.__game.game, P = g.sandbox.pickups, pk = P.list[2];
      return { near: P.near === pk, id: pk.arsenalId, prompt: document.querySelector('.mf-sbx-pickup')?.textContent || '', model: P.holder.visible, draws: g.renderer.info.render.calls };
    });
    console.log('pickup near', JSON.stringify(near));
    H.assert(near.near && near.prompt.includes('V：右手に持つ'), `desktop prompt on the pointed pick-up (${near.prompt})`);
    H.assert(near.model, 'nearest pick-up shows its held model');
    const grab = await t.eval((id) => {
      const G = window.__game, g = G.game, reg = g.ui.registry;
      G.press('KeyV', true); G.step(1, 1 / 72, false); G.press('KeyV', false); G.step(2, 1 / 72, false);
      const right = reg.equippedId('right');
      G.step(80, 1 / 72, false);       // cool-down
      G.press('ShiftLeft', true); G.press('KeyV', true); G.step(1, 1 / 72, false); G.press('KeyV', false); G.press('ShiftLeft', false); G.step(2, 1 / 72, false);
      return { right, left: reg.equippedId('left'), id };
    }, near.id);
    console.log('desktop grab', JSON.stringify(grab));
    H.assert(grab.right === near.id, `V equips the right hand (${grab.right})`);
    H.assert(grab.left === near.id, `Shift+V equips the left hand (${grab.left})`);
    // a smashed pedestal takes its pick-up with it
    const smash = await t.eval(() => {
      const G = window.__game, g = G.game, P = g.sandbox.pickups, pk = P.list[0], n0 = P.list.length;
      g.pieces.makeDynamic(pk.piece, new G.THREE.Vector3(0, 400, 0), null, { immediate: true });
      G.step(3, 1 / 72, false);
      return { n0, n1: P.list.length, removed: pk.removed };
    });
    H.assert(smash.removed && smash.n1 === smash.n0 - 1, `knocked-over pedestal removes its pick-up (${JSON.stringify(smash)})`);
    await t.eval(() => { window.__game.game.sandbox.clear('all', true); window.__game.step(3, 1 / 72, false); });
    const left = await t.eval(() => ({ pk: window.__game.game.sandbox.pickups.list.length, vis: window.__game.game.sandbox.pickups.mesh.visible }));
    H.assert(left.pk === 0 && !left.vis, `clear removes every pick-up and hides the plates (${JSON.stringify(left)})`);
    const errs = await t.errors();
    const consoleErr = t.logs.filter((l) => l.startsWith('[error]') || l.startsWith('[pageerror]'));
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    H.assert(consoleErr.length === 0, `no console errors: ${consoleErr.slice(0, 5).join(' | ')}`);
  } finally { await t.close(); }
}

async function thingsXR() {
  const t = await H.start({ query: 'test&emu=1&mode=sandbox', width: 960, height: 540 });
  try {
    await t.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
    await t.step(20);
    await installHelpers(t);
    const pk = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig, sb = g.sandbox;
      const s = window.__sbt.findFlat(6);
      G.teleport(s.x, s.y + 0.1, s.z);
      G.step(4, 1 / 72, false);
      const f = rig.headForward.clone(); f.y = 0; f.normalize();
      const p = rig.head.clone().addScaledVector(f, 0.75); p.y = g.terrain.heightAt(p.x, p.z);
      const id = sb.registry.list('weapon', 'blade').find((e) => e.arsenalId)?.arsenalId;
      sb.placeAt(`core:arm.${id}`, p, 0, { quiet: true, now: true });
      const P = sb.pickups.list[0];
      return { id, pos: P ? P.pos.toArray() : null, before: g.ui.registry.equippedId('right') };
    });
    H.assert(pk.pos, 'XR: pedestal placed');
    // right controller (grip) to the grab point, squeeze
    await t.eval((pos) => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig;
      const local = rig.dolly.worldToLocal(new T.Vector3().fromArray(pos));
      const c = window.__xrDevice.controllers.right;
      c.position.set(local.x, local.y, local.z);
    }, pk.pos);
    await t.page.waitForTimeout(150);
    await t.step(3);
    const d = await t.eval(() => { const g = window.__game.game, P = g.sandbox.pickups.list[0]; return P ? g.rig.hands.right.pos.distanceTo(P.pos) : -1; });
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('squeeze', 1));
    await t.page.waitForTimeout(60);
    await t.step(3);
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('squeeze', 0));
    await t.page.waitForTimeout(60);
    await t.step(3);
    const after = await t.eval(() => { const g = window.__game.game; return { right: g.ui.registry.equippedId('right'), grabs: g.sandbox.pickups.grabs, tk: !!g.telekinesis?.isHolding?.(g.rig.hands.right) }; });
    console.log('xr grab', d.toFixed(3), JSON.stringify(after));
    H.assert(after.right === pk.id && after.grabs === 1, `XR: grip near the plate equips the right hand (${JSON.stringify(after)} want ${pk.id}, hand ${d.toFixed(2)} m)`);
    H.assert(!after.tk, 'XR: the grip was consumed (no telekinesis grab)');
    await t.shot('sbx-xr-pickup');
    const errs = await t.errors();
    H.assert(errs.length === 0, `XR things: no runtime errors: ${errs.join(' | ')}`);
  } finally { await t.close(); }
}

// ------------------------------------------------------------------------------------------------ fighters
// Each fighter kit spawns, moves, hits a frozen target with its weapon and can be cut; 自由編成 builds kits from
// every AI-supported weapon; two teams fight while the player spectates. SBX_ONLY=fighters
async function fighters() {
  const t = await H.start({ query: 'test&mode=sandbox', width: 800, height: 450 });
  try {
    await t.step(10);
    await installHelpers(t);
    await t.eval(() => window.__game.step(400, 1 / 72, false));      // the mode title fades out
    const reg = await t.eval(() => {
      const sb = window.__game.game.sandbox, R = sb.registry, F = sb.fighters;
      return { kits: R.list('fighter', 'kit').map((e) => e.id), custom: R.list('fighter', 'custom').map((e) => e.id), un: F.unsupported().length,
        resolved: F.kits().map((k) => `${k.id}:${k.right}/${k.left}/${k.spells.join('+')}`) };
    });
    console.log('kits', reg.kits.join(','), '| custom', reg.custom.join(','), '| AI未対応', reg.un);
    console.log(reg.resolved.join('\n'));
    const KITS = ['swordsman', 'shieldbearer', 'lancer', 'gunner', 'thrower', 'wandmage', 'mage', 'berserker'];
    for (const k of KITS) H.assert(reg.kits.includes(`core:kit.${k}`), `kit ${k} registered`);
    H.assert(reg.custom.includes('core:kit.custom') && reg.custom.includes('core:kit.unsupported') && reg.un > 0, '自由編成 + AI未対応 entries');
    // ------------------------------------------------------------------ each kit vs a frozen golem
    const only = process.env.SBX_KITS ? process.env.SBX_KITS.split(',') : KITS;     // SBX_KITS=a,b (or 'none')
    for (const kit of KITS.filter((k) => only.includes(k))) {
      const r = await t.eval(async (kit) => {
        const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
        const s = window.__sbt.findFlat(8);
        const p = new T.Vector3(s.x, s.y, s.z);
        const fb = sb.placeAt(`core:kit.${kit}`, p.clone().add(new T.Vector3(0, 0, 3)), Math.PI, { quiet: true, now: true, team: 'red', ai: false });
        const f = sb.batches.get(fb)?.things[0]?.ref;
        if (!f) return { kit, err: 'no fighter' };
        // portrait: camera 3.4 m in front of the fighter (it faces +z towards the camera)
        sb.spectate(true);                                   // the fighters leave the player alone in this part
        G.teleport(s.x + 0.5, s.y + 0.1, s.z + 5.7); G.step(2, 1 / 72, false);
        for (let i = 0; i < 100 && !(f.avatar && f.avatar.loaded); i++) { G.step(2, 1 / 72, false); await new Promise((res) => setTimeout(res, 40)); }
        G.step(30, 1 / 72, false);
        window.__sbt.aimAt(f.position.x, f.position.y + 1.0, f.position.z); G.step(2, 1 / 72, false);
        return { kit, avatar: !!f.avatar?.loaded, models: f._kitModels?.length ?? 0, right: f.kit?.right, left: f.kit?.left, arch: f.kitArch };
      }, kit);
      console.log('kit', JSON.stringify(r));
      H.assert(!r.err && r.avatar, `${kit}: spawns with an avatar (${JSON.stringify(r)})`);
      if (r.right || r.left) H.assert(r.models >= 1, `${kit}: the weapon model is in its hand`);
      await t.shot(`sbx-kit-${kit}`);
      const f = await t.eval((kit) => {
        const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
        const fb = [...sb.batches.keys()].pop(), f = sb.batches.get(fb).things[0].ref;
        const p = f.position.clone();
        const gb = sb.placeAt('core:actor.golem', p.clone().add(new T.Vector3(0, 0, -8)), 0, { quiet: true, now: true, team: 'enemy', ai: false });
        const golem = sb.batches.get(gb).things[0].ref;
        f.aiPaused = false;                                 // the golem stays frozen
        const hp0 = golem.hp, p0 = f.position.clone();
        let hits = 0, moved = 0; const kinds = {};
        const un = g.events.on('damage', (e) => { if (e.source === f && e.target === golem) hits++; });
        for (let i = 0; i < 72 * 14 && golem.alive; i++) {
          G.step(1, 1 / 72, false);
          moved = Math.max(moved, f.position.distanceTo(p0));
          for (const sd of ['right', 'left']) { const a = f.action[sd]; if (a) kinds[a.kind] = 1; }
        }
        un?.();
        const out = { kit, hits, hp0, hp: Math.round(golem.hp), moved: +moved.toFixed(2), kinds: Object.keys(kinds).join(','), errs: g.errors.slice(-3) };
        // cut: a blade across the weapon arm (avatar part bounds), then a lethal cut through the body
        const av = f.avatar, side = f.kit.right ? 'right' : 'left';
        const names = av?.PARTS || [];
        const L = side === 'left';
        const part = names.find((n) => /forearm/i.test(n) && (L ? /(^|[^a-z])(l|left)|_l$|L$/i : /(^|[^a-z])(r|right)|_r$|R$/i).test(n));
        const sph = new T.Sphere();
        if (part && av.partBounds(part, sph)) {
          const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0), sph.center);
          out.limb = f.onCut(plane, g.player, { center: sph.center.clone(), radius: 0.15 });
          G.step(20, 1 / 72, false);
          out.armLost = f.armLost(side); out.aliveAfterLimb = f.alive;
        } else out.limb = `no part (${part})`;
        f.damage(999999, 'cut', g.player, f.center.clone());
        out.body = f.onCut(new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.3, 1, 0).normalize(), f.center.clone()), g.player, { center: f.center.clone(), radius: 1.2 });
        G.step(10, 1 / 72, false);
        out.dead = !f.alive;
        out.errs2 = g.errors.slice(-3);
        sb.clear('all', true); G.step(3, 1 / 72, false);
        return out;
      }, kit);
      console.log('fight', JSON.stringify(f));
      H.assert(f.moved > 0.5, `${kit}: moves (${f.moved} m)`);
      H.assert(f.hits >= 1 && f.hp < f.hp0, `${kit}: attacks the target with its weapon (${f.hits} hits, ${f.kinds})`);
      H.assert(f.limb === 'limb' && f.armLost && f.aliveAfterLimb, `${kit}: the weapon arm can be cut off (${f.limb}, lost ${f.armLost})`);
      H.assert(f.dead && f.body === 'body', `${kit}: a lethal cut cuts the fighter apart`);
      H.assert(!f.errs.length && !f.errs2.length, `${kit}: no errors ${f.errs.concat(f.errs2).join(' | ')}`);
    }
    // ------------------------------------------------------------------ 自由編成: every supported weapon kind / number spawns and acts
    const cust = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, F = sb.fighters, T = G.THREE;
      const s = window.__sbt.findFlat(8), p = new T.Vector3(s.x, s.y, s.z);
      const cats = ['blade', 'blunt', 'polearm', 'wand', 'throwing', 'gun', 'shield'];
      let spawned = 0, tried = 0; const ids = new Set(), bad = [];
      for (const c of cats) {
        const list = F.weapons(c);
        for (let n = 1; n <= list.length; n++) {
          tried++;
          const b = sb.placeAt('core:kit.custom', p.clone().add(new T.Vector3((n % 4) * 2 - 3, 0, 0)), 0, { quiet: true, now: true, team: 'red', ai: true, par: { rc: c, rn: n, lc: 'none', ln: 1, sp: 'none', st: 'rush' } });
          const f = b && sb.batches.get(b).things[0]?.ref;
          if (f && f.alive) { spawned++; ids.add(f.kit?.right); } else bad.push(`${c}#${n}`);
          G.step(30, 1 / 72, false);
          sb.clear('all', true); G.step(2, 1 / 72, false);
        }
      }
      return { tried, spawned, distinct: ids.size, bad, errs: g.errors.slice(-3) };
    });
    console.log('custom', JSON.stringify(cust));
    H.assert(cust.tried >= 15 && cust.spawned === cust.tried && cust.distinct >= cust.tried - 1, `自由編成: every supported weapon spawns (${JSON.stringify(cust)})`);
    H.assert(!cust.errs.length, `自由編成: no errors ${cust.errs.join(' | ')}`);
    // ------------------------------------------------------------------ two teams while the player spectates
    const war = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      const s = window.__sbt.findFlat(12), p = new T.Vector3(s.x, s.y, s.z);
      G.teleport(s.x + 14, s.y + 0.1, s.z); window.__sbt.aimAt(s.x, s.y + 1, s.z);
      sb.spectate(true);
      const php0 = g.player.hp;
      let phpMin = php0;
      const red = sb.placeAt('core:kit.swordsman', p.clone().add(new T.Vector3(-1, 0, -6)), 0, { quiet: true, now: true, team: 'red', ai: true, count: 3 });
      const blue = sb.placeAt('core:kit.gunner', p.clone().add(new T.Vector3(1, 0, 6)), Math.PI, { quiet: true, now: true, team: 'blue', ai: true, count: 3 });
      const R = sb.batches.get(red).things.map((x) => x.ref), B = sb.batches.get(blue).things.map((x) => x.ref);
      let rb = 0, br = 0, atPlayer = 0;
      const un = g.events.on('damage', (e) => {
        if (R.includes(e.source) && B.includes(e.target)) rb++;
        if (B.includes(e.source) && R.includes(e.target)) br++;
        if (e.target === g.player && (R.includes(e.source) || B.includes(e.source))) atPlayer++;
      });
      let targetedPlayer = 0;
      for (let i = 0; i < 72 * 20; i++) {
        G.step(1, 1 / 72, false);
        for (const a of R.concat(B)) if (a.alive && a.target === g.player) targetedPlayer++;
        phpMin = Math.min(phpMin, g.player.hp);
        if (!R.some((a) => a.alive) || !B.some((a) => a.alive)) break;
      }
      un?.();
      return { rb, br, atPlayer, targetedPlayer, red: R.filter((a) => a.alive).length, blue: B.filter((a) => a.alive).length, n: R.length + B.length,
        playerHp: phpMin >= php0, alive: sb.fighters.alive, errs: g.errors.slice(-3) };
    });
    console.log('teams', JSON.stringify(war));
    await t.page.waitForTimeout(400);
    await t.step(3);
    await t.shot('sbx-fighters-teams');
    H.assert(war.n === 6, 'two teams of 3 fighters');
    H.assert(war.rb + war.br >= 3 && war.rb > 0 && war.br > 0, `the teams fight each other (red->blue ${war.rb}, blue->red ${war.br})`);
    H.assert(war.targetedPlayer === 0 && war.atPlayer === 0 && war.playerHp, 'the spectating player is left alone');
    H.assert(!war.errs.length, `teams: no errors ${war.errs.join(' | ')}`);
    await t.eval(() => { const sb = window.__game.game.sandbox; sb.clear('all', true); sb.spectate(false); });
    const errs = await t.errors();
    H.assert(errs.length === 0, `fighters: no runtime errors: ${errs.join(' | ')}`);
  } finally { await t.close(); }
}

// ====================================================================================================== SB7 battle + presets
// 7 built-in presets load with no refused unit (desktop tier; Quest tier scales 紅蒼戦 down and says so); hold until
// 開戦; 3-2-1 countdown then every AI active; red / blue winner banner; 観戦 auto ON and OFF on mode end; save ->
// reload page -> load reproduces positions within 0.05 m; the 編成 tab of the book loads a preset. SBX_ONLY=battle
async function battle() {
  const q = 'test&mode=sandbox&map=arena';
  let t = await H.start({ query: q, width: 1024, height: 640 });
  const click = async (id, n = 2) => { await t.page.click(`.mf-panel [data-id="${id}"]`); await t.step(n); };
  const settle = () => t.eval(() => { const G = window.__game, sb = G.game.sandbox; for (let i = 0; i < 40 && sb._queue.length; i++) G.step(1, 1 / 72, false); G.step(4, 1 / 72, false); return sb.things.length; });
  try {
    await t.step(10);
    await installHelpers(t);
    await t.eval(() => window.__game.step(300, 1 / 72, false));
    const info = await t.eval(() => { const g = window.__game.game; return { layout: g.worldgen.layout, tier: g.sandbox.tier, n: g.sandbox.presets.builtins().length, cards: g.sandbox.registry.list('preset').map((e) => e.id) }; });
    console.log('presets', JSON.stringify(info));
    H.assert(info.layout === 'arena' && info.n === 7 && info.cards.length === 7, 'arena + 7 built-in preset cards');
    // ---------------------------------------------------------------- every built-in on the desktop tier
    const ids = info.cards;
    for (const id of ids) {
      const r = await t.eval((id) => { const sb = window.__game.game.sandbox; sb.tier = 'desktop'; return sb.loadPreset(id, { quiet: true }); }, id);
      const n = await settle();
      const st = await t.eval(() => { const sb = window.__game.game.sandbox; let frozen = 0, actors = 0; for (const th of sb.things) if (th.kind === 'actor') { actors++; if (th.ref.aiPaused) frozen++; } return { frozen, actors, spect: sb.spectating, hold: sb.holdUntilStart, errs: window.__game.game.errors.slice(-2) }; });
      console.log('preset', id, JSON.stringify(r), 'things', n, JSON.stringify(st));
      H.assert(r && r.refused === 0 && r.skipped === 0 && r.scaled === 0 && r.placed > 0, `${id}: loads with no refused unit (${JSON.stringify(r)})`);
      H.assert(n >= r.placed, `${id}: every queued unit appeared (${n} / ${r.placed})`);
      H.assert(st.frozen === st.actors, `${id}: actors wait for 開戦 (${st.frozen}/${st.actors})`);
      H.assert(!st.errs.length, `${id}: no errors ${st.errs.join(' | ')}`);
      if (id.endsWith('knights_golems') || id.endsWith('redblue')) H.assert(st.spect, `${id}: 観戦 auto ON`);
      if (id.endsWith('redblue') || id.endsWith('cutting') || id.endsWith('demolition') || id.endsWith('giant')) {
        await t.eval(() => { const G = window.__game, g = G.game; G.teleport(0, g.terrain.heightAt(0, 10) + 0.1, 10); window.__sbt.aimAt(0, g.terrain.heightAt(0, -8) + 1, -8); G.step(30, 1 / 72, false); });
        await t.page.waitForTimeout(300); await t.step(2);
        await t.shot(`sbx-preset-${id.split('.').pop()}`);
      }
    }
    const quest = await t.eval(() => { const sb = window.__game.game.sandbox; sb.tier = 'quest'; const r = sb.loadPreset('core:preset.redblue', { quiet: true }); sb.tier = 'desktop'; return r; });
    await settle();
    console.log('quest redblue', JSON.stringify(quest));
    H.assert(quest.refused === 0 && quest.scaled === 4 && quest.placed === 4, 'Quest tier: 紅蒼戦 scaled to 2 v 2, nothing refused');
    // ---------------------------------------------------------------- 開戦 countdown, AI active, winner banner
    await t.eval(() => { const sb = window.__game.game.sandbox; sb.loadPreset('core:preset.knights_golems', { quiet: true }); });
    await settle();
    const bt = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, banners = [];
      const orig = g.ui.banner.bind(g.ui);
      g.ui.banner = (a, b, c) => { banners.push(a); return orig(a, b, c); };
      const acts = () => sb.things.filter((x) => x.kind === 'actor').map((x) => x.ref);
      const pre = acts().every((a) => a.aiPaused);
      sb.startBattle(3);
      let tLive = -1, f = 0;
      for (; f < 72 * 4 && tLive < 0; f++) { G.step(1, 1 / 72, false); if (sb.battle === 'live') tLive = f / 72; }
      const awake = acts().every((a) => !a.aiPaused);
      // AI really runs: within one think interval somebody has a target or moved
      const p0 = acts().map((a) => a.position.clone());
      G.step(72, 1 / 72, false);
      const moved = acts().filter((a, i) => a.position.distanceTo(p0[i]) > 0.2).length;
      // wipe out the blue side (golems) -> 紅組の勝ち
      for (const a of acts()) if (a.team === 'blue') g.actors.remove(a);
      G.step(40, 1 / 72, false);
      g.ui.banner = orig;
      return { pre, tLive, awake, moved, banners, winner: sb.lastWinner, battle: sb.battle, spect: sb.spectating, noT: g.player.noTarget };
    });
    console.log('battle', JSON.stringify(bt));
    H.assert(bt.pre, 'hold: frozen before 開戦');
    H.assert(bt.tLive >= 2.95 && bt.tLive <= 3.05, `countdown 3 s (${bt.tLive})`);
    H.assert(bt.banners.slice(0, 4).join(',') === '3,2,1,はじめ！', `3-2-1 banners (${bt.banners.join(',')})`);
    H.assert(bt.awake && bt.moved > 0, `all AI active after the countdown (moved ${bt.moved})`);
    H.assert(bt.winner === 'red' && bt.banners.includes('紅組の勝ち') && bt.battle === 'setup', 'red / blue winner banner');
    H.assert(bt.spect && bt.noT, '観戦 ON while watching');
    await t.page.waitForTimeout(200); await t.step(2);
    await t.shot('sbx-battle-winner');
    // ---------------------------------------------------------------- spectate restored on mode end
    const sp = await t.eval(() => { const G = window.__game, g = G.game; g.modes.start('sandbox', { map: 'arena' }); G.step(200, 1 / 72, false); return { spect: g.sandbox.spectating, noT: !!g.player.noTarget }; });
    H.assert(!sp.spect && !sp.noT, `mode end restores noTarget = false (${JSON.stringify(sp)})`);
    // ---------------------------------------------------------------- save -> reload page -> load: positions within 0.05 m
    const saved = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      sb.clear('all', true);
      sb.placeAt('core:actor.golem', new T.Vector3(-6.3, g.terrain.heightAt(-6.3, -4.1), -4.1), 0.7, { quiet: true, now: true, team: 'red', hp: 2 });
      sb.placeAt('core:actor.knight', new T.Vector3(5.2, g.terrain.heightAt(5.2, -9.7), -9.7), -1.1, { quiet: true, now: true, team: 'blue', count: 3, formation: 'line' });
      sb.placeAt('core:toy.blocks', new T.Vector3(1.5, g.terrain.heightAt(1.5, 7), 7), 0.3, { quiet: true, now: true });
      G.step(2, 1 / 72, false);
      const v = sb.savePreset('テスト編成', true);
      const pos = sb.things.filter((x) => x.kind === 'actor' || x.kind === 'structure').map((x) => ({ e: x.entry.id, x: x.pos.x, z: x.pos.z, yaw: x.yaw, team: x.ref.team ?? null }));
      return { id: v && v.id, n: v && v.items.length, pos };
    });
    console.log('saved', saved.id, saved.n);
    H.assert(saved.id === 'u1' && saved.n === 5, `saved 5 items (${saved.n})`);
    await t.page.reload();
    await t.page.waitForFunction(() => window.__game && window.__game.game && window.__game.game.sandbox, null, { timeout: 90000 });
    await t.step(10);
    await t.eval(() => window.__game.step(200, 1 / 72, false));
    const back = await t.eval((id) => {
      const G = window.__game, g = G.game, sb = g.sandbox;
      const has = !!sb.presets.get(id), card = !!sb.registry.get(`user:preset.${id}`);
      const r = sb.loadPreset(id, { quiet: true });
      for (let i = 0; i < 20 && sb._queue.length; i++) G.step(1, 1 / 72, false);
      const pos = sb.things.filter((x) => x.kind === 'actor' || x.kind === 'structure').map((x) => ({ e: x.entry.id, x: x.pos.x, z: x.pos.z, yaw: x.yaw, team: x.ref.team ?? null }));
      return { has, card, r, pos };
    }, saved.id);
    let worst = 0, worstYaw = 0;
    for (const a of saved.pos) {
      const m = back.pos.filter((b) => b.e === a.e).map((b) => ({ d: Math.hypot(b.x - a.x, b.z - a.z), b })).sort((u, v) => u.d - v.d)[0];
      worst = Math.max(worst, m ? m.d : 99);
      if (m) worstYaw = Math.max(worstYaw, Math.abs(Math.sin(m.b.yaw - a.yaw)));
    }
    console.log('reload', JSON.stringify(back.r), 'worst', worst.toFixed(4), 'yaw', worstYaw.toFixed(4));
    H.assert(back.has && back.card && back.pos.length === saved.pos.length, 'after reload the user preset and its card exist and load every unit');
    H.assert(worst < 0.05 && worstYaw < 0.01, `positions reproduced within 0.05 m (${worst.toFixed(4)})`);
    // ---------------------------------------------------------------- the 編成 tab of the book
    await t.eval(() => { const g = window.__game.game; g.sandbox.clear('all', true); g.sandbox.openBook(); });
    await t.step(2);
    await click('tabs:編成');
    await click('card:core:preset.wolfpack');
    await t.shot('book-preset-flat');
    await click('sbxPresetLoad');
    const ask = await t.eval(() => !!document.querySelector('.mf-panel [data-id="sbxPresetYes"]'));
    H.assert(ask, '読み込む asks first');
    await click('sbxPresetYes', 4);
    const ui = await t.eval(() => { const g = window.__game.game, sb = g.sandbox; window.__game.step(10, 1 / 72, false); return { open: g.ui.isMenuOpen(), wolves: sb.things.filter((x) => x.entry.id === 'core:actor.wolf').length }; });
    H.assert(!ui.open && ui.wolves === 6, `book loads 狼の群れ (${JSON.stringify(ui)})`);
    await t.eval(() => window.__game.game.sandbox.openBook()); await t.step(2);
    await click('tabs:編成');
    await click('sbxPresetSave', 3);
    const us = await t.eval(() => window.__game.game.sandbox.presets.user().map((p) => p.name));
    H.assert(us.length === 2 && us[1] === '編成1', `いまの配置を保存 adds 編成1 (${us.join(',')})`);
    const errs = await t.errors();
    H.assert(errs.length === 0, `battle: no runtime errors: ${errs.join(' | ')}`);
  } finally { await t.close(); }
}

// ====================================================================================================== SB15 mod surface
// A sample mod registers 1 actor (mirrored under 敵), 1 toy, 1 target, 1 kit, 1 preset, 1 layout (+ a category / sub);
// all six show in the book; disabling removes all six and their live things; invalid definitions are rejected with
// a console error naming the field and never throw. SBX_ONLY=mods
async function mods() {
  const t = await H.start({ query: 'test&mode=sandbox&map=arena', width: 1024, height: 640 });
  const click = async (id, n = 2) => { await t.page.click(`.mf-panel [data-id="${id}"]`); await t.step(n); };
  try {
    await t.step(10);
    await t.eval(() => window.__game.step(200, 1 / 72, false));
    const reg = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      const api = sb.modApi('demo');
      const Golem = g.actors.types.get('golem');
      class Moss extends Golem { static def = { ...Golem.def, name: '苔むした番兵', glow: 0x6aff8a }; }
      const out = {};
      out.actor = api.registerActor('moss', Moss, { sandbox: { sub: 'grunt', glyph: '苔' } });
      out.cat = api.registerCategory({ id: 'gadget', name: '仕掛け', glyph: '仕' });
      out.sub = api.registerSub('gadget', { id: 'box', name: '箱' });
      out.toy = api.registerEntry({ id: 'crate', name: '大きな木箱', glyph: '箱', cat: 'gadget', sub: 'box', desc: 'MODの見本の木箱',
        footprint: { shape: 'box', sx: 1.2, sz: 1.2, h: 1.2 }, cost: { pieces: 1 }, place: { front: '+z' },
        spawn: (ctx, pos) => ctx.game.pieces.spawnBox({ pos: new T.Vector3(pos.x, pos.y + 0.6, pos.z), size: new T.Vector3(1.2, 1.2, 1.2), material: 'wood', static: false }) });
      out.target = api.registerTarget({ id: 'pole', name: '細竹', glyph: '細', desc: 'MODの見本の的', footprint: { shape: 'disc', r: 0.2, h: 1.6 },
        build(B, Tc) { B.tag('stand'); B.box(0, 0.1, 0, 0.3, 0.2, 0.3, 'wood'); B.tag('mat'); Tc.cut(B.box(0, 0.9, 0, 0.06, 1.4, 0.06, 'reed', B.col(0x6f9a4a))); } });
      out.kit = api.registerKit({ id: 'ronin', name: '浪人', glyph: '浪', desc: 'MODの見本の兵種', right: { cat: 'blade' }, left: null, spells: [], style: 'rush' });
      out.preset = api.registerPreset({ id: 'trial', name: '番兵の試し', items: [{ e: 'core:actor.demo_moss', x: 0, z: -10, n: 2, f: 'line' }, { e: 'demo:crate', x: 4, z: -6 }] });
      // layout: the arena layout's own functions under a new id (mods ship their own genMap / populate / points)
      const A = g.worldgen.layoutDef && g.worldgen.layoutDef.id === 'arena' ? g.worldgen.layoutDef : null;
      out.layoutSrc = !!A;
      out.layout = A ? api.registerLayout({ ...A, id: 'pit', name: '試しの穴', glyph: '穴' }) : null;
      // invalid definitions: console error naming the field, null, no throw
      const errs0 = api.errors.length;
      const bad = [
        api.registerEntry({ id: 'nospawn', name: '壊れ' }),
        api.registerEntry({ id: 'other:x', name: 'x', spawn: () => null }),
        api.registerEntry({ id: 'BAD ID', name: 'x', spawn: () => null }),
        api.registerEntry({ id: 'nocat', name: 'x', cat: 'nope', spawn: () => null }),
        api.registerKit({ id: 'k2', name: 'k', style: 'dance' }),
        api.registerTarget({ id: 't2', name: 't', footprint: { h: 1 } }),
        api.registerPreset({ id: 'p2', name: 'p', items: [] }),
        api.registerLayout({ id: 'l2', name: 'l' }),
        api.registerActor('Bad Name', class {}),
      ];
      out.bad = bad.every((x) => x === null);
      out.errors = api.errors.slice(errs0);
      out.badSpawn = api.registerEntry({ id: 'boom', name: '暴発', cat: 'object', sub: 'toy', spawn: () => { throw new Error('mod bug'); } });
      sb.sync();
      const R = sb.registry;
      out.inBook = {
        actor: R.list('enemy').some((e) => e.id === 'core:actor.demo_moss'), toy: R.list('demo:gadget', 'demo.box').some((e) => e.id === 'demo:crate'),
        target: R.list('target').some((e) => e.id === 'demo:tame.pole'), kit: R.list('fighter').some((e) => e.id === 'demo:kit.ronin'),
        preset: R.list('preset').some((e) => e.id === 'demo:preset.trial'), cat: R.categories().some((c) => c.id === 'demo:gadget'),
      };
      return out;
    });
    console.log('mod register', JSON.stringify({ ...reg, errors: reg.errors.length }));
    for (const e of reg.errors) console.log('  mod error:', e);
    H.assert(reg.actor === 'demo_moss' && reg.toy === 'demo:crate' && reg.target === 'demo:tame.pole' && reg.kit === 'demo:kit.ronin' && reg.preset === 'demo:preset.trial', 'six registrations accepted with namespaced ids');
    H.assert(reg.layoutSrc && reg.layout === 'demo:pit', `layout registered (${reg.layout})`);
    H.assert(Object.values(reg.inBook).every(Boolean), `all six in the book registry (${JSON.stringify(reg.inBook)})`);
    H.assert(reg.bad && reg.errors.length === 9, `9 invalid definitions rejected (${reg.errors.length})`);
    for (const [i, f] of [[0, 'spawn'], [1, "namespace 'demo:'"], [2, 'id'], [3, 'cat'], [4, 'style'], [5, 'build'], [6, 'items'], [7, 'genMap'], [8, 'name']]) H.assert(reg.errors[i].includes(f), `error ${i} names '${f}': ${reg.errors[i]}`);
    const logs = t.logs.filter((l) => l.startsWith('[error]') && l.includes('[mod demo]')).length;
    H.assert(logs >= 9, `console.error for each rejection (${logs})`);
    // ---------------------------------------------------------------- the book shows them (desktop panel)
    await t.eval(() => { const sb = window.__game.game.sandbox; sb.openBook(); sb.ui.cat = 'demo:gadget'; window.__game.game.ui.refresh(); });
    await t.step(2);
    const cards = await t.eval(() => [...document.querySelectorAll('.mf-panel .mf-card')].map((e) => e.dataset.id));
    H.assert(cards.includes('card:demo:crate'), `mod category tab lists its toy (${cards.join(',')})`);
    await t.shot('book-mod-category');
    await click('sbxWorld');
    const mapText = await t.eval(() => document.querySelector('.mf-panel')?.textContent || '');
    H.assert(mapText.includes('試しの穴'), '場所 row lists the mod layout');
    await t.eval(() => window.__game.game.ui.closeAll?.() || window.__game.game.ui.hideMenu());
    await t.step(2);
    // ---------------------------------------------------------------- place one of each, a throwing spawn, the preset
    const placed = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      const at = (x, z) => new T.Vector3(x, g.terrain.heightAt(x, z), z);
      const b = {};
      for (const [id, x] of [['core:actor.demo_moss', -6], ['demo:crate', -3], ['demo:tame.pole', 0], ['demo:kit.ronin', 3]]) b[id] = sb.placeAt(id, at(x, -8), 0, { quiet: true, now: true, ai: false });
      const err0 = g.errors.length;
      b.boom = sb.placeAt('demo:boom', at(6, -8), 0, { quiet: true, now: true });
      G.step(10, 1 / 72, false);
      const r = sb.loadPreset('demo:preset.trial', { quiet: true });
      for (let i = 0; i < 20 && sb._queue.length; i++) G.step(1, 1 / 72, false);
      // place the four again after the preset cleared them
      for (const [id, x] of [['core:actor.demo_moss', -6], ['demo:crate', -3], ['demo:tame.pole', 0], ['demo:kit.ronin', 3]]) sb.placeAt(id, at(x, -12), 0, { quiet: true, now: true, ai: false });
      G.step(5, 1 / 72, false);
      const mine = sb.things.filter((t) => t.entry.ns === 'demo' || t.entry.id === 'core:actor.demo_moss').length;
      return { b, preset: r, mine, things: sb.things.length, moss: g.actors.list.filter((a) => a.type === 'demo_moss' && a.alive).length, boomErr: g.errors.length - err0 };
    });
    console.log('mod placed', JSON.stringify(placed));
    H.assert(Object.entries(placed.b).filter(([k]) => k !== 'boom').every(([, v]) => v > 0), 'each mod entry places');
    H.assert(placed.preset && placed.preset.placed === 3 && placed.preset.refused === 0, 'mod preset loads (2 番兵 + 木箱)');
    H.assert(placed.mine >= 6 && placed.moss >= 3, `live things of the mod (${placed.mine}, moss ${placed.moss})`);
    await t.eval(() => { const G = window.__game, g = G.game; G.teleport(0, g.terrain.heightAt(0, 0) + 0.1, 0); window.__sbt?.aimAt?.(0, 7, -10); G.step(30, 1 / 72, false); });
    await t.page.waitForTimeout(200); await t.step(2);
    await t.shot('sbx-mod-things');
    // ---------------------------------------------------------------- disable -> everything gone
    const off = await t.eval(() => {
      const G = window.__game, g = G.game, sb = g.sandbox;
      const r = sb.disableMod('demo');
      G.step(10, 1 / 72, false);
      sb.sync();
      const R = sb.registry;
      const left = [...R.entries.keys()].filter((id) => id.startsWith('demo:') || id.includes('demo_'));
      return { r, left, things: sb.things.filter((t) => t.entry.ns === 'demo' || t.entry.id === 'core:actor.demo_moss').length,
        moss: g.actors.list.filter((a) => a.type === 'demo_moss').length, type: g.actors.types.has('demo_moss'), cat: R.categories().some((c) => c.id === 'demo:gadget'),
        preset: !!sb.presets.get('demo:preset.trial'), layout: g.worldgen.hasLayout ? g.worldgen.hasLayout('demo:pit') : null, kit: sb.fighters._kits.has('demo:kit.ronin'),
        tame: sb.tame.targets.filter((x) => x.def.mod === 'demo').length };
    });
    console.log('mod disabled', JSON.stringify(off));
    H.assert(!off.left.length && off.things === 0 && off.moss === 0 && !off.type && !off.cat && !off.preset && !off.kit && off.tame === 0 && off.layout !== true,
      `disable removes the six registrations and their live things (${JSON.stringify(off)})`);
    const errs = (await t.errors()).filter((e) => !e.includes('mod bug'));
    H.assert(errs.length === 0, `mods: no runtime errors besides the mod's own: ${errs.join(' | ')}`);
  } finally { await t.close(); }
}

// ====================================================================================================== end-to-end loop
// The whole sandbox as a player, in ONE session (desktop: DOM clicks + keys; XR: laser clicks on the VR panel):
// title -> 場所 闘技場 -> サンドボックス -> book -> enemies of each kind (兵 / 霊獣 / ボス) -> fighters in 紅組 and 蒼組
// -> objects (toy + powder keg) -> weapon rack (pointed) -> cutting targets -> 開戦 -> blast craters -> リセット 地形だけ
// -> 建物だけ -> すべて -> 場所 村 -> 闘技場 again (and place something there). SBX_ONLY=loop | loop-desktop | loop-xr
async function loopRun(xr) {
  const tag = xr ? 'xr' : 'desktop';
  const t = await H.start({ query: xr ? 'test&emu=mono' : 'test', width: 1024, height: 640 });
  const G = (fn, arg) => t.eval(fn, arg);
  const top = () => G(() => { const s = window.__game.game.ui.stack; return s.length ? s[s.length - 1].id : null; });
  const frames = (n) => G((n) => window.__game.step(n, 1 / 72, false), n);
  let click;
  if (!xr) {
    click = async (id, n = 2) => {
      const ok = await G((id) => !!document.querySelector(`.mf-panel [data-id="${CSS.escape(id)}"]`), id);
      if (!ok) return false;
      await t.page.click(`.mf-panel [data-id="${id.replace(/"/g, '\\"')}"]`); await t.step(n); return true;
    };
  } else {
    click = async (key, n = 3) => {
      const ok = await G((key) => {
        const g = window.__game.game, T = window.__game.THREE, pl = g.ui.menuPanel, rig = g.rig;
        const r = pl && pl.regions.find((x) => x.key === key);
        if (!r) return false;
        const pt = new T.Vector3(pl.localX(r.x + r.w / 2), pl.localY(r.y + r.h / 2), 0).applyMatrix4(pl.group.matrixWorld);
        const local = rig.dolly.worldToLocal(pt.clone()), headLocal = rig.dolly.worldToLocal(rig.head.clone());
        const pos = headLocal.clone().add(new T.Vector3(0.18, -0.32, -0.25));
        const q = new T.Quaternion().setFromRotationMatrix(new T.Matrix4().lookAt(pos, local, new T.Vector3(0, 1, 0)));
        const c = window.__xrDevice.controllers.right;
        c.position.set(pos.x, pos.y, pos.z); c.quaternion.set(q.x, q.y, q.z, q.w);
        return true;
      }, key);
      if (!ok) return false;
      await t.page.waitForTimeout(100); await t.step(3);
      const hover = await G(() => window.__game.game.ui.pointers[1]?.hoverKey);
      await G(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 1));
      await t.page.waitForTimeout(80); await t.step(2);
      await G(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 0));
      await t.page.waitForTimeout(80); await t.step(n);
      return hover === key;
    };
  }
  const must = async (id, what, n) => H.assert(await click(id, n), `${tag}: click ${what || id}`);
  const shot = async (name) => { await t.page.waitForTimeout(150); await t.step(2); await t.shot(`loop-${tag}-${name}`); };
  try {
    if (xr) { await G(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); }); }
    await t.step(20);
    await installHelpers(t);
    // ---------------------------------------------------------------- title -> 場所 闘技場 -> サンドボックス
    await G(() => { const g = window.__game.game; if (g.modes.current?.id !== 'title') g.modes.start('title'); }); await t.step(10);
    await G(() => window.__game.game.ui.showMainMenu()); await t.step(3);
    await must('サンドボックスの場所:闘技場', '場所 闘技場 on the title menu');
    await must('sandbox', 'サンドボックス', 6);
    await frames(240);
    const st0 = await G(() => { const g = window.__game.game; return { mode: g.modes.current?.id, layout: g.worldgen.layout, on: g.sandbox.enabled, hold: g.sandbox.holdUntilStart, open: g.ui.isMenuOpen() }; });
    console.log(tag, 'start', JSON.stringify(st0));
    H.assert(st0.mode === 'sandbox' && st0.layout === 'arena' && st0.on && !st0.open, `${tag}: title -> sandbox in the arena (${JSON.stringify(st0)})`);
    // stand on the floor south of the centre, looking north
    await G(() => { const G = window.__game, g = G.game; G.teleport(0, g.terrain.heightAt(0, 14) + 0.1, 14); window.__sbt.aimAt(0, g.terrain.heightAt(0, 0) + 1, 0); G.step(4, 1 / 72, false); });
    // ---------------------------------------------------------------- open the book (K on desktop, pause -> 召喚書 in VR)
    if (xr) { await G(() => window.__game.game.ui.showPause()); await t.step(3); await must('sbxBook', '召喚書 in the pause menu'); }
    else { await t.page.keyboard.down('KeyK'); await t.step(3); await t.page.keyboard.up('KeyK'); await t.step(2); }
    H.assert(await top() === 'sbx_book', `${tag}: the spawn book opens`);
    /** Select a card of a category (+ sub) and press 目の前に置く with options. */
    const yawAt = (deg) => G((deg) => { const g = window.__game.game, r = g.rig; if (r.isXR) r.dolly.rotation.y = deg * Math.PI / 180; else r.flat.yaw = deg * Math.PI / 180 - r.dolly.rotation.y; window.__game.step(1, 1 / 72, false); }, deg);
    const pick = async (cat, sub, id) => {
      await G(([cat, sub]) => { const sb = window.__game.game.sandbox; sb.ui.cat = cat; sb.ui.sub[cat] = sub; sb.ui.page[`${cat}|${sub || ''}`] = 0; window.__game.game.ui.refresh(); }, [cat, sub]);
      await t.step(2);
      let ok = await click(`card:${id}`);
      for (let p = 0; !ok && p < 12; p++) { if (!(await click('next'))) break; ok = await click(`card:${id}`); }
      H.assert(ok, `${tag}: card ${id}`);
    };
    const front = async (what, deg) => {
      // the book stays open; the legacy point is 8 m ahead of the head: turn the body first (time is paused by the menu)
      await yawAt(deg);
      const n0 = await G(() => window.__game.game.sandbox.things.length);
      await must('sbxFront', `目の前に置く ${what}`, 3);
      const n1 = await G(() => window.__game.game.sandbox.things.length);
      H.assert(n1 > n0, `${tag}: ${what} placed (${n0} -> ${n1})`);
    };
    await pick('enemy', 'grunt', 'core:actor.golem');
    await click('sbxCount+'); await click('sbxCount+');
    await front('石兵 x3', 0);
    await pick('enemy', 'spirit', 'core:actor.wolf');
    await front('霊狼', 25);
    await pick('enemy', 'boss', 'core:actor.colossus');
    await front('巨像', -30);
    await pick('fighter', 'kit', 'core:kit.swordsman');
    await click('陣営:紅組');
    await front('剣士 紅組', 50);
    await pick('fighter', 'kit', 'core:kit.lancer');
    await click('陣営:蒼組');
    await front('槍兵 蒼組', 60);
    await pick('object', 'toy', 'core:toy.blocks');
    await front('積み木の塔', -60);
    await pick('object', 'explosive', 'core:exp.keg');
    await front('火薬樽', -75);
    await pick('target', 'tame', 'core:tame.mat');
    await front('巻藁', 90);
    // weapon rack: 武器 / 刀剣 -> 武器棚を置く arms the placer, the menu closes, point + click places it
    await G(() => { const sb = window.__game.game.sandbox; sb.ui.cat = 'weapon'; sb.ui.sub.weapon = 'blade'; window.__game.game.ui.refresh(); }); await t.step(2);
    await yawAt(-100);
    await must('sbxRack', '武器棚を置く');
    const armed = await G(() => ({ state: window.__game.game.sandbox.placer.state, open: window.__game.game.ui.isMenuOpen() }));
    H.assert(armed.state === 'armed' && !armed.open, `${tag}: rack armed, book closed (${JSON.stringify(armed)})`);
    const rack = await G(async (xr) => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE, rig = g.rig;
      const n0 = sb.things.length;
      const tgt = new T.Vector3(-7, 0, 12); tgt.y = g.terrain.heightAt(tgt.x, tgt.z);
      if (!xr) { window.__sbt.aimAt(tgt.x, tgt.y, tgt.z); G.step(3); G.mouse(0, true); G.step(1); G.mouse(0, false); G.step(3); }
      else {
        const c = window.__xrDevice.controllers.right, head = rig.dolly.worldToLocal(rig.head.clone()), loc = rig.dolly.worldToLocal(tgt.clone());
        const pos = head.clone().add(new T.Vector3(0.2, -0.35, -0.2));
        const q = new T.Quaternion().setFromRotationMatrix(new T.Matrix4().lookAt(pos, loc, new T.Vector3(0, 1, 0)));
        c.position.set(pos.x, pos.y, pos.z); c.quaternion.set(q.x, q.y, q.z, q.w);
        for (let i = 0; i < 4; i++) { await new Promise((r) => setTimeout(r, 60)); G.step(1); }
        c.updateButtonValue('trigger', 1); for (let i = 0; i < 3; i++) { await new Promise((r) => setTimeout(r, 60)); G.step(1); }
        c.updateButtonValue('trigger', 0); for (let i = 0; i < 4; i++) { await new Promise((r) => setTimeout(r, 60)); G.step(1); }
      }
      const n1 = sb.things.length;
      sb.disarm();
      return { n: n1 - n0, pickups: sb.things.filter((x) => x.kind === 'pickup').length };
    }, xr);
    console.log(tag, 'rack', JSON.stringify(rack));
    H.assert(rack.pickups >= 5, `${tag}: the weapon rack (5 pedestals) placed by pointing (${JSON.stringify(rack)})`);
    const placed = await G(() => {
      const g = window.__game.game, sb = g.sandbox, by = {};
      for (const th of sb.things) by[th.entry.id] = (by[th.entry.id] || 0) + 1;
      const acts = sb.things.filter((x) => x.kind === 'actor').map((x) => x.ref);
      return { by, actors: acts.length, frozen: acts.filter((a) => a.aiPaused).length, red: acts.filter((a) => a.team === 'red').length, blue: acts.filter((a) => a.team === 'blue').length, errs: g.errors.slice() };
    });
    console.log(tag, 'placed', JSON.stringify(placed));
    H.assert(placed.actors >= 7 && placed.frozen === placed.actors, `${tag}: every placed actor waits for 開戦 in the arena (${placed.frozen}/${placed.actors})`);
    H.assert(placed.red === 1 && placed.blue === 1, `${tag}: fighters in two teams`);
    H.assert(!placed.errs.length, `${tag}: no errors while placing: ${placed.errs.join(' | ')}`);
    await G(() => { const g = window.__game.game; window.__sbt.aimAt(0, g.terrain.heightAt(0, 4) + 1.5, 4); }); await frames(20);
    await shot('placed');
    // ---------------------------------------------------------------- 開戦 from the book
    if (xr) { await G(() => window.__game.game.ui.showPause()); await t.step(3); await must('sbxBook'); }
    else await G(() => window.__game.game.sandbox.openBook());
    await t.step(2);
    await G(() => { const g = window.__game.game; window.__dmg = []; g.events.on('damage', (e) => { if (e.target?.kind === 'actor' && window.__dmg.length < 12) window.__dmg.push(`${e.target.type}<-${e.source?.type || e.source?.kind || '?'}:${Math.round(e.amount || 0)}:${g.sandbox.battle}`); }); });
    await must('sbxBattle', '開戦');
    const bt = await G(() => {
      const G = window.__game, g = G.game, sb = g.sandbox;
      const open = g.ui.isMenuOpen(), s0 = sb.battle;
      const all0 = sb.things.filter((x) => x.kind === 'actor').map((x) => ({ id: x.entry.id, a: x.ref }));
      const before = all0.filter((x) => x.a.alive).map((x) => x.id);
      for (let i = 0; i < 72 * 3 + 4 && sb.battle !== 'live'; i++) G.step(1, 1 / 72, false);
      const acts = sb.things.filter((x) => x.kind === 'actor').map((x) => x.ref);
      const lost = all0.filter((x) => !x.a.alive).map((x) => `${x.id}:hp${Math.round(x.a.hp)}:rm${x.a.removed ? 1 : 0}:life${x.a.life}`);
      G.step(72 * 3, 1 / 72, false);
      return { open, s0, s1: sb.battle, awake: acts.filter((a) => !a.aiPaused).length, n: acts.length, before: before.length, lost, dmg: window.__dmg, errs: g.errors.slice() };
    });
    console.log(tag, 'battle', JSON.stringify(bt));
    H.assert(!bt.open && bt.s0 === 'countdown' && bt.awake === bt.n, `${tag}: 開戦 closes the book, counts down and wakes every AI (${JSON.stringify(bt)})`);
    H.assert(bt.before >= 7 && !bt.lost.length, `${tag}: nobody died while frozen / during the countdown (${bt.lost.join(' ')})`);
    await shot('battle');
    // ---------------------------------------------------------------- blast craters (an explosion on the floor, one at the wall)
    const cr = await G(() => {
      const G = window.__game, g = G.game, t = g.terrain, T = G.THREE;
      const dip = (x, z) => { const i = t.indexAt(x, z); return t.base[i] - t.h[i]; };
      const P = g.pieces, s0 = P.structures.size, n0 = P.list.length;
      g.worldFX.explode(new T.Vector3(10, t.heightAt(10, -2), -2), { radius: 6, force: 14, damage: 0, crater: 3, power: 2 });
      g.worldFX.explode(new T.Vector3(-12, t.heightAt(-12, -6), -6), { radius: 5, force: 12, damage: 0, crater: 2.5, power: 2 });
      // the ring wall: blow a hole at its south-east side
      let wall = null;
      for (const p of P.list) if (p.structure && !p.dynamic && Math.hypot(p.position?.x ?? p.pos?.x ?? 0, p.position?.z ?? p.pos?.z ?? 0) > 22) { wall = p; break; }
      const wp = wall ? (wall.position || wall.pos) : new T.Vector3(17, 7, 17);
      g.worldFX.explode(new T.Vector3(wp.x, wp.y, wp.z), { radius: 4, force: 30, damage: 200, crater: 1.5, power: 2 });
      for (let i = 0; i < 72 * 2; i++) G.step(1, 1 / 72, false);
      return { a: dip(10, -2), b: dip(-12, -6), loose: P.dyn.length, wall: !!wall, errs: g.errors.slice() };
    });
    console.log(tag, 'craters', JSON.stringify(cr));
    H.assert(cr.a > 0.8 && cr.b > 0.5, `${tag}: blasts dig craters (${cr.a.toFixed(2)} / ${cr.b.toFixed(2)} m)`);
    H.assert(!cr.errs.length, `${tag}: no errors in the battle / blasts: ${cr.errs.join(' | ')}`);
    await G(() => { const g = window.__game.game; window.__sbt.aimAt(0, g.terrain.heightAt(0, -4), -4); }); await frames(8);
    await shot('craters');
    // ---------------------------------------------------------------- リセット: 地形だけ -> 建物だけ -> すべて
    const resetVia = async (what, toggles = []) => {
      await G(() => window.__game.game.ui.showPause()); await t.step(3);
      await must('sbxReset', 'リセット in the pause menu');
      H.assert(await top() === 'sbx_reset', `${tag}: リセット screen`);
      for (const tg of toggles) await must(tg);
      await must(`sbxReset:${what}`, `reset ${what}`);
      await must('sbxResetYes', 'はい', 6);
      await frames(10);
    };
    const probe = () => G(() => {
      const g = window.__game.game, t = g.terrain, sb = g.sandbox;
      const dip = (x, z) => { const i = t.indexAt(x, z); return t.base[i] - t.h[i]; };
      sb._prune(true); const by = {}; for (const th of sb.things) by[th.entry.id.split(/[:.]/).pop()] = (by[th.entry.id.split(/[:.]/).pop()] || 0) + 1;
      return { by, a: dip(10, -2), b: dip(-12, -6), structs: g.pieces.structures.size, things: sb.things.length, actors: sb.things.filter((x) => x.kind === 'actor').length, wg: g.worldgen.instances?.length ?? null };
    });
    const p0 = await probe();
    await resetVia('terrain');
    const p1 = await probe();
    console.log(tag, 'reset terrain', JSON.stringify(p0), '->', JSON.stringify(p1));
    H.assert(Math.abs(p1.a) < 0.01 && Math.abs(p1.b) < 0.01, `${tag}: 地形だけ fills the craters`);
    H.assert(p1.things >= p0.things - 2, `${tag}: 地形だけ keeps the placed things (${p0.things} -> ${p1.things})`);
    // a new crater, then 建物だけ: the wall stands again, the crater stays
    const p1b = await G(() => { const G = window.__game, g = G.game, t = g.terrain; g.worldFX.explode(new G.THREE.Vector3(10, t.heightAt(10, -2), -2), { radius: 6, damage: 0, crater: 3, power: 2 }); G.step(30, 1 / 72, false); const i = t.indexAt(10, -2); return t.base[i] - t.h[i]; });
    await resetVia('structures');
    const p2 = await probe();
    console.log(tag, 'reset structures', JSON.stringify(p2));
    H.assert(p2.a > 0.5 && p1b > 0.5, `${tag}: 建物だけ keeps the crater (${p2.a.toFixed(2)})`);
    H.assert((p2.by.blade || 0) === (p1.by.blade || 0) && (p2.by.blocks || 0) === (p1.by.blocks || 0), `${tag}: 建物だけ keeps the placed rack and toys (${JSON.stringify(p1.by)} -> ${JSON.stringify(p2.by)})`);
    H.assert(p2.structs >= p0.structs - 12, `${tag}: 建物だけ rebuilds the arena structures (${p0.structs} -> ${p2.structs})`);
    await resetVia('all', xr ? ['置いたものも消す', '敵・味方も消す'] : ['toggle:置いたものも消す', 'toggle:敵・味方も消す']);
    const p3 = await probe();
    console.log(tag, 'reset all', JSON.stringify(p3));
    H.assert(Math.abs(p3.a) < 0.01 && p3.things === 0, `${tag}: すべて + 置いたもの: flat floor, nothing placed left (${JSON.stringify(p3)})`);
    await shot('reset-all');
    // ---------------------------------------------------------------- 場所: 村, then back to 闘技場
    const toMap = async (label, id) => {
      if (xr) { await G(() => window.__game.game.ui.showPause()); await t.step(3); await must('sbxBook'); }
      else await G(() => window.__game.game.sandbox.openBook());
      await t.step(2);
      await must('sbxWorld', '世界');
      await must(`場所:${label}`, `場所 ${label}`, 10);
      await frames(200);
      const m = await G(() => { const g = window.__game.game; return { layout: g.worldgen.layout, mode: g.modes.current?.id, on: g.sandbox.enabled, things: g.sandbox.things.length, open: g.ui.isMenuOpen(), y: g.player.position.y, errs: g.errors.slice() }; });
      console.log(tag, 'map', label, JSON.stringify(m));
      H.assert(m.layout === id && m.mode === 'sandbox' && m.on && !m.errs.length, `${tag}: 場所 ${label} restarts the sandbox there (${JSON.stringify(m)})`);
      return m;
    };
    await toMap('村', 'village');
    await G(() => { const g = window.__game.game; g.sandbox.placeAt('core:actor.golem', g.player.position.clone().add(new window.__game.THREE.Vector3(0, 0, -6)), 0, { quiet: true, now: true }); window.__game.step(20, 1 / 72, false); });
    await shot('village');
    await toMap('闘技場', 'arena');
    const fin = await G(() => {
      const G = window.__game, g = G.game, sb = g.sandbox, T = G.THREE;
      const b = sb.placeAt('core:actor.knight', new T.Vector3(0, g.terrain.heightAt(0, -6), -6), 0, { quiet: true, now: true, team: 'blue' });
      const r = sb.loadPreset('core:preset.knights_golems', { quiet: true });
      for (let i = 0; i < 20 && sb._queue.length; i++) G.step(1, 1 / 72, false);
      return { b, r, hold: sb.holdUntilStart, errs: g.errors.slice() };
    });
    H.assert(fin.b > 0 && fin.r && fin.r.refused === 0 && fin.hold, `${tag}: after the round trip placing and presets still work (${JSON.stringify(fin)})`);
    const errs = await t.errors();
    const consoleErr = t.logs.filter((l) => (l.startsWith('[error]') || l.startsWith('[pageerror]')) && !/Failed to load resource/.test(l));
    H.assert(errs.length === 0, `${tag}: no runtime errors: ${errs.join(' | ')}`);
    H.assert(consoleErr.length === 0, `${tag}: no console errors: ${consoleErr.slice(0, 5).join(' | ')}`);
  } finally { await t.close(); }
}

if (require.main === module) H.run('sandbox', async () => {
  const book = ONLY.startsWith('book') || ONLY.startsWith('things') || ONLY.startsWith('fighters') || ONLY === 'battle' || ONLY === 'mods' || ONLY.startsWith('loop');
  if (!book && ONLY !== 'xr') await desktop();
  if (!book && ONLY !== 'desktop') await xr();
  if (ONLY === '' || ONLY === 'book' || ONLY === 'book-desktop') await bookDesktop();
  if (ONLY === '' || ONLY === 'book' || ONLY === 'book-xr') await bookXR();
  if (ONLY === '' || ONLY === 'things') await things();
  if (ONLY === '' || ONLY === 'things' || ONLY === 'things-xr') await thingsXR();
  if (ONLY === '' || ONLY === 'fighters') await fighters();
  if (ONLY === '' || ONLY === 'battle') await battle();
  if (ONLY === '' || ONLY === 'mods') await mods();
  if (ONLY === '' || ONLY === 'loop' || ONLY === 'loop-desktop') await loopRun(false);
  if (ONLY === '' || ONLY === 'loop' || ONLY === 'loop-xr') await loopRun(true);
});

module.exports = { installHelpers };
void path;
