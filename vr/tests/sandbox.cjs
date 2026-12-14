// Sandbox system suite (design sandbox.md SB2 / SB3; later packages extend this file):
//   registry mirrors every actor type / blueprint / arsenal def / rival; placeAt + removeBatch of every entry
//   returns actor / piece / chunk counts to baseline; caps (quest tier) refuse with the toast; undo; remove pointed;
//   clear; aiPaused actors stand still but take damage; placer by simulated pointing (desktop mouse + emulated XR
//   controller): ghost valid / invalid (water, slope, player overlap, budget), press-drag-release facing,
//   formations (12 units in <= 3 frames), trigger consumption, draw calls, idle cost; no console errors.
// Options: SBX_ONLY=desktop|xr (run one half), SHOTS_DIR (default: tests/shots).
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
      const weapons = R.list('weapon').length;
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
        if (e.cat === 'preset') continue;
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

H.run('sandbox', async () => {
  if (ONLY !== 'xr') await desktop();
  if (ONLY !== 'desktop') await xr();
});

module.exports = { installHelpers };
void path;
