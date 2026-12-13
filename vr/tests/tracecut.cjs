// TRACE CUT (断弧: ゆびでなぞる切断) browser test, desktop input path:
//   1. three strokes drawn with a left drag over a sandbox house (they hover, nothing is cast), the right button releases
//      them as ONE cast (extra.tc 1, 3 strokes), cost / cooldown follow the drawn length, the left hand did not cast;
//      every piece the release made has a vertex on a drawn panel (cut faces lie exactly on the traced shape), every
//      stroke cut something, the house falls apart; per-frame budget (cuts / ms) and stills.
//   2. region: a short stroke over the left part of another house never cuts a piece lying clearly beyond its end ray.
//   3. creatures: a horizontal stroke across two dummies damages both once (42), two crossing strokes through one dummy
//      deal 42 + 18; a vertical stroke through a golem's arm takes that arm only.
//   4. rival mage (realistic avatar): a stroke through one forearm severs that arm and leaves the rival alive.
//   5. fallbacks: a quick click with nothing stacked fires the classic crescent; a click with strokes stacked undoes the
//      last one; idle strokes fade after TRACE.IDLE_TIMEOUT without cost; unequip clears them.
//   6. telekinesis: with strokes stacked the grip key releases them (no grab).
// The XR path (IWER: trigger strokes, grip release, two-finger pose) is in the second page at the end.
// Run: timeout 900 nice -n 10 node tests/tracecut.cjs        (stills: tests/shots/tracecut-*.png)
//      TC_ONLY=xr / TC_ONLY=desktop node tests/tracecut.cjs runs one page only.
// Pure waits (cooldowns, falling debris, actors rising / turning, the idle timeout) run WITHOUT rendering (W.wait =
// __game.step(n, dt, false): only the last frame of a batch is drawn): with other SwiftShader browsers on the machine a
// rendered frame costs up to a second and the suite would not fit its timeout. Drawing, releasing and the measured
// cut frames are rendered every frame as in the game.
const H = require('./lib/harness.cjs');
const path = require('node:path');
const fs = require('node:fs');

H.run('tracecut', async () => {
  if (process.env.TC_ONLY !== 'xr') await desktop();
  if (process.env.TC_ONLY !== 'desktop') await xrPage();
});

async function desktop() {
  const t = await H.start({ query: 'test&mode=sandbox&quality=high' });
  const still = async (name) => {
    const url = await t.eval(() => { const g = window.__game.game; g.render(); return g.renderer.domElement.toDataURL('image/png'); });
    fs.mkdirSync(H.SHOTS, { recursive: true });
    fs.writeFileSync(path.join(H.SHOTS, `tracecut-${name}.png`), Buffer.from(url.split(',')[1], 'base64'));
  };
  try {
    await t.step(10, 1 / 60);
    await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      const m = await import('/src/magic/trace.js');
      const W = window.__tc = { m, casts: [], fizzles: [], dmg: [] };
      g.events.on('spell:cast', (e) => W.casts.push({ s: e.spellId, tc: e.extra?.tc ?? 0, k: e.extra?.k?.length ?? 0, pw: e.power, side: e.side }));
      g.events.on('spell:fizzle', (e) => W.fizzles.push(e.reason));
      g.events.on('damage', (e) => W.dmg.push({ target: e.target, amount: e.amount, type: e.type }));
      W.caster = g.spells.localCaster;
      W.wait = (n, dt = 1 / 60) => G.step(n, dt, false);       // simulate n frames, draw only the last one
      W.tr = () => W.caster.ctx.right.state.tr;
      // 'cut' damage only (debris thrown by the cut may also hit a target: type 'impact', logged in W.other)
      W.taken = (c, from) => { let n = 0; for (let i = from; i < W.dmg.length; i++) if (W.dmg[i].target === c && W.dmg[i].type === 'cut') n += W.dmg[i].amount; return n; };
      W.other = (c, from) => W.dmg.slice(from).filter((d) => d.target === c && d.type !== 'cut').map((d) => `${d.type}:${+d.amount.toFixed(1)}`);
      W.lookDir = (d) => { const l = d.length(); G.look(Math.atan2(-d.x, -d.z), Math.asin(Math.max(-1, Math.min(1, d.y / l)))); };
      // drag the crosshair along world points (directions from the eye, interpolated) with the left button held
      W.draw = (pts, N = 30) => {
        const E = g.rig.head.clone(), d = new T.Vector3(), a = new T.Vector3(), b = new T.Vector3();
        W.lookDir(d.copy(pts[0]).sub(E)); G.step(2, 1 / 60);
        G.mouse(0, true); G.step(1, 1 / 60);
        const segs = pts.length - 1;
        for (let i = 1; i <= N; i++) {
          const f = (i / N) * segs, s = Math.min(segs - 1, Math.floor(f)), k = f - s;
          a.copy(pts[s]).sub(E).normalize(); b.copy(pts[s + 1]).sub(E).normalize();
          W.lookDir(d.copy(a).lerp(b, k)); G.step(1, 1 / 60);
        }
        G.mouse(0, false); G.step(2, 1 / 60);
      };
      // a made piece is "on the drawn shape" when >= 3 of its vertices lie in one panel's plane (the cut face) and the
      // face touches that panel's quad (a convex piece is cut right across, so a face may stick out past a quad edge).
      // Returns null when it is, else the closest miss.
      const vbuf = new Float64Array(128 * 3);
      W.onShape = (C, p) => {
        const nv = Math.min(128, g.pieces._worldPoints(p, vbuf));
        let best = null;
        for (let k = 0; k < C.np; k++) {
          let nOn = 0, fMax = -1e9;
          for (let i = 0; i < nv; i++) {
            const x = vbuf[i * 3], y = vbuf[i * 3 + 1], z = vbuf[i * 3 + 2];
            if (Math.abs(m.panelSD(C.P, k, x, y, z)) < 0.03) { nOn++; fMax = Math.max(fMax, m.panelF(C.P, k, x, y, z)); }
          }
          if (nOn < 3) continue;
          const fc = m.panelF(C.P, k, p.position.x, p.position.y, p.position.z);
          if (fMax > -0.08 || fc > -p.radius * 1.2) return null;
          if (!best || fMax > best.fMax) best = { k, nOn, fMax: +fMax.toFixed(2), fc: +fc.toFixed(2), r: +p.radius.toFixed(2) };
        }
        return best || { k: -1 };
      };
      // every half the trace cut makes is checked the moment it is made (before it moves)
      W.atCut = { n: 0, ok: 0, fails: [] };
      const slice0 = g.pieces.slicePiece;
      g.pieces.slicePiece = function (p, pl, o) {
        const r = slice0.call(this, p, pl, o);
        if (r && o && W.cut && o.out === W.cut.halves) {
          for (const h of o.out) { W.atCut.n++; const why = W.onShape(W.cut, h); if (!why) W.atCut.ok++; else if (W.atCut.fails.length < 5) W.atCut.fails.push([h.position.toArray().map((v) => +v.toFixed(2)), why]); }
        }
        return r;
      };
      W.release = () => { G.mouse(2, true); G.step(1, 1 / 60); G.mouse(2, false); G.step(1, 1 / 60); };
      // step until a target point stops moving (an actor still turning to its spawn yaw would leave the stroke)
      W.settle = (pointOf) => {
        const a = new T.Vector3(), b = new T.Vector3();
        pointOf(a);
        for (let i = 0; i < 40; i++) { W.wait(10); pointOf(b); if (b.distanceTo(a) < 0.01) return i; a.copy(b); }
        return -1;
      };
      W.houses = () => [...g.pieces.structures].filter((s) => s.name === 'house' && s.pieces.size > 60);
      W.boxOf = (st) => { const b = new T.Box3(); for (const q of st.pieces) if (q.alive) b.expandByPoint(q.position); return b; };
      // stand `dist` m from a structure where the sight line is clear; returns the view basis
      W.standAt = (st, dist) => {
        const c = W.boxOf(st).getCenter(new T.Vector3());
        let best = null;
        for (let a = 0; a < 24; a++) {
          const th = (a / 24) * Math.PI * 2, d = new T.Vector3(Math.sin(th), 0, Math.cos(th));
          const x = c.x + d.x * dist, z = c.z + d.z * dist;
          if (!g.terrain.inside(x, z) || g.terrain.isWater?.(x, z)) continue;
          const e = new T.Vector3(x, g.terrain.heightAt(x, z) + 1.6, z), p = new T.Vector3();
          let bad = 0;
          for (let k = 0; k <= 22; k++) { p.lerpVectors(e, c, (k / 22) * 0.75); g.pieces.forEachInSphere(p, 0.9, (q) => { if (q.structure !== st && q.alive) bad++; }); }
          g.pieces.forEachInSphere(new T.Vector3(x, e.y - 0.8, z), 1.0, (q) => { if (q.alive) bad += 5; });
          if (!best || bad < best.bad) best = { bad, x, z, d };
        }
        G.teleport(best.x, g.terrain.heightAt(best.x, best.z) + 0.1, best.z);
        W.wait(20);
        W.lookDir(c.clone().sub(g.rig.head)); G.step(5, 1 / 60);
        const fw = c.clone().sub(g.rig.head).setY(0).normalize(), right = new T.Vector3(-fw.z, 0, fw.x);
        return { c, fw, right, bad: best.bad };
      };
    });
    const errs0 = await t.errors();
    H.assert(errs0.length === 0, `boot errors: ${errs0.join(' | ')}`);

    // ------------------------------------------------------------------ 1. draw three strokes over a house, release
    const one = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = window.__tc, P = g.pieces, p = g.player;
      const hs = W.houses().sort((a, b) => W.boxOf(a).getCenter(new T.Vector3()).distanceTo(p.position) - W.boxOf(b).getCenter(new T.Vector3()).distanceTo(p.position));
      W.house = hs[0]; W.house2 = hs[1];
      const v = W.standAt(W.house, 14), sz = W.boxOf(W.house).getSize(new T.Vector3());
      p.infiniteMana = false; p.mana = p.maxMana ?? 100;
      W.caster.setSpell('right', 'rift'); W.caster.setSpell('left', 'fireball');
      G.step(5, 1 / 60);
      const at = (s, u) => v.c.clone().addScaledVector(v.right, s * sz.x * 0.5 + s * 1.5).add(new T.Vector3(0, u * sz.y * 0.5, 0));
      const n0 = W.casts.length, mana0 = p.mana;
      W.draw([at(-1.2, 0.85), at(1.2, -0.55)]);                        // diagonal
      W.draw([at(1.2, 0.8), at(-1.2, -0.6)]);                          // the other diagonal (crosses the first)
      W.draw([at(-1.3, 0.05), at(-0.4, 0.3), at(0.4, 0.3), at(1.3, 0.05)], 36);   // a bent line
      W.lookDir(v.c.clone().sub(g.rig.head)); G.step(3, 1 / 60);
      const tr = W.tr();
      return { bad: v.bad, count: tr ? tr.set.count : -1, pts: tr ? tr.set.strokes.slice(0, tr.set.count).map((s) => s.n) : null, castsBefore: W.casts.length - n0, mana0, manaNow: p.mana, pose: g.spells.localCaster.ctx.right.state.pose, n0 };
    });
    console.log('drawn', JSON.stringify(one));
    H.assert(one.count === 3, `three strokes hover (${one.count})`);
    H.assert(one.castsBefore === 0 && one.manaNow === one.mana0, 'drawing casts nothing and costs nothing');
    H.assert(one.pose === 'sword', 'the rift hand shows the two-finger sword sign');
    H.assert(one.pts[2] >= 3, `the bent stroke keeps its corners (${one.pts[2]} points)`);
    await still('armed');
    const rel = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__tc, P = g.pieces, p = g.player;
      W.stamp0 = P._cutStamp; W.dyn0 = P.stats().dynamic; W.t0 = g.time.now;
      const n0 = W.casts.length, mana0 = p.mana;
      W.release();
      W.cut = g.spells.effects.list.find((e) => e instanceof W.m.TraceCut) || null;
      const casts = W.casts.slice(n0);
      return { casts, spent: mana0 - p.mana, cd: W.caster.cooldowns.right, cdL: W.caster.cooldowns.left, set: W.tr().set.count, cut: !!W.cut, panels: W.cut ? W.cut.np : 0 };
    });
    console.log('release', JSON.stringify(rel));
    H.assert(rel.casts.length === 1 && rel.casts[0].s === 'rift' && rel.casts[0].tc === 1 && rel.casts[0].k === 3, 'the right button releases ONE traced cast with 3 strokes (the left hand does not cast)');
    H.assert(rel.spent >= 25 && rel.spent <= 95, `cost follows the drawn length (${rel.spent})`);
    H.assert(rel.cd >= 0.9 && rel.cd <= 1.6 && rel.cdL === 0, `cooldown ${rel.cd}`);
    H.assert(rel.set === 0 && rel.cut && rel.panels >= 3, 'the hovering strokes became a sweeping cut');
    await t.step(9, 1 / 60);
    await still('release');
    await t.step(51, 1 / 60);
    // the slices are time-sliced (release + flash + sweep + catch-up <= 1.42 s): let the work finish
    await t.eval(() => { const G = window.__game, W = window.__tc; for (let i = 0; i < 40 && W.cut && !W.cut.workDone; i++) G.step(1, 1 / 60); });
    const geo = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__tc, P = g.pieces, m = W.m, C = W.cut;
      const onShape = (p) => W.onShape(C, p);
      let made = 0, onPanel = 0, stat = 0, statOk = 0;
      const fails = [];
      for (const p of P.list) {
        if (!p.alive || !(p.madeStamp > W.stamp0)) continue;
        made++;
        const why = onShape(p);
        if (!why) onPanel++;
        // a dynamic half may already have moved (separation push, falling): only static ones are exact
        if (!p.static) continue;
        stat++;
        if (!why) statOk++; else if (fails.length < 5) fails.push([p.id, p.position.toArray().map((v) => +v.toFixed(2)), why]);
      }
      const s = m.traceStats;
      return { made, onPanel, stat, statOk, fails, atCut: W.atCut, cuts: s.cuts, strokeCuts: s.strokeCuts.slice(0, 3), frames: s.frames, avgMs: s.frames ? s.sumMs / s.frames : 0, maxMs: s.maxMs, maxCutsFrame: s.maxCutsFrame, dropped: s.dropped, trench: s.trench, seams: s.seams, seamsDropped: s.seamsDropped, loosened: s.loosened, errors: g.errors.slice(-3) };
    });
    console.log('geometry', JSON.stringify(geo));
    H.assert(geo.cuts >= 20, `the release cut the world (${geo.cuts} cuts)`);
    H.assert(geo.strokeCuts.every((n) => n > 0), `every stroke cut something (${geo.strokeCuts})`);
    // (how many halves are still static depends on how fast the house collapsed: the exact check is atCut below)
    H.assert(geo.stat < 5 || geo.statOk / geo.stat >= 0.95, `static halves lie on the drawn panels (${geo.statOk}/${geo.stat})`);
    H.assert(geo.atCut.n >= 20 && geo.atCut.ok / geo.atCut.n >= 0.95, `every half lies on a drawn panel when it is made (${geo.atCut.ok}/${geo.atCut.n})`);
    H.assert(geo.maxCutsFrame <= 12, `cuts per frame within budget (${geo.maxCutsFrame})`);
    H.assert(geo.errors.length === 0, `no errors: ${geo.errors.join(' | ')}`);
    // timing (SwiftShader + other browsers on this machine): the average stays near the 2.5 ms slice + one cut
    if (geo.avgMs > 6) console.log(`TIMING WARN: trace cut avg ${geo.avgMs.toFixed(2)} ms/frame (max ${geo.maxMs.toFixed(1)})`);
    H.assert(geo.avgMs <= 12, `TIMING: trace cut avg ${geo.avgMs.toFixed(2)} ms per frame`);
    await still('cutting');
    await t.eval(() => window.__tc.wait(120));
    const fall = await t.eval(() => { const g = window.__game.game, W = window.__tc; return { dyn0: W.dyn0, dyn: g.pieces.stats().dynamic }; });
    console.log('collapse', JSON.stringify(fall));
    H.assert(fall.dyn > fall.dyn0 + 10, 'the house falls apart along the strokes');
    await still('after');

    // ------------------------------------------------------------------ 2. region: a short stroke cuts only under it
    const reg = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = window.__tc, P = g.pieces, m = W.m;
      g.player.infiniteMana = true;
      W.wait(100);                                           // cooldown
      const st = W.house2, v = W.standAt(st, 12), b = W.boxOf(st), sz = b.getSize(new T.Vector3());
      const half = Math.max(sz.x, sz.z) * 0.5;
      const y = b.min.y + sz.y * 0.3;
      const a = v.c.clone().addScaledVector(v.right, -half - 2); a.y = y;
      const e = v.c.clone().addScaledVector(v.right, -half * 0.15); e.y = y;
      const before = new Map();
      for (const q of st.pieces) if (q.alive) before.set(q, q.cutStamp);
      W.stamp1 = P._cutStamp;
      W.draw([a, e], 24);
      W.release();
      const C = W.cut = g.spells.effects.list.find((x) => x instanceof m.TraceCut);
      W.wait(80);
      // pieces whose every vertex lies beyond the end ray (f2 < -0.15) must not have been cut
      const buf = new Float64Array(128 * 3), f = new Float64Array(4);
      let beyond = 0, cutBeyond = 0, cutAny = 0;
      for (const [q, cs] of before) {
        const wasCut = q.cutStamp !== cs;
        if (wasCut) cutAny++;
        const nv = Math.min(128, P._worldPoints(q, buf));
        let out = true;
        for (let i = 0; i < nv && out; i++) { m.panelF(C.P, 0, buf[i * 3], buf[i * 3 + 1], buf[i * 3 + 2], f); if (f[1] > -0.15) out = false; }
        if (!out) continue;
        beyond++;
        if (wasCut) cutBeyond++;
      }
      return { panels: C.np, beyond, cutBeyond, cutAny, bad: v.bad };
    });
    console.log('region', JSON.stringify(reg));
    H.assert(reg.cutAny > 0, 'the short stroke cut the house under it');
    H.assert(reg.beyond > 10 && reg.cutBeyond === 0, `nothing beyond the stroke end was cut (${reg.cutBeyond}/${reg.beyond})`);
    await still('region');

    // ------------------------------------------------------------------ 3. creatures
    const cr = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = window.__tc, p = g.player;
      W.wait(100);
      // open ground: move to the spawn plaza, clear pieces around the targets
      const fw = new T.Vector3(0, 0, -1);
      const base = p.position.clone();
      const put = (type, x, z, opts = {}) => {
        const pos = new T.Vector3(base.x + x, 0, base.z + z); pos.y = g.terrain.heightAt(pos.x, pos.z);
        const rm = []; g.pieces.forEachInSphere(pos, 3, (q) => rm.push(q)); for (const q of rm) g.pieces.remove(q);
        return g.actors.spawn(type, pos, opts);
      };
      W.look0 = () => { G.look(0, -0.02); G.step(2, 1 / 60); };
      W.look0();
      const d1 = put('dummy', -1.2, -12), d2 = put('dummy', 1.3, -12.5);
      G.step(10, 1 / 60);
      const E = g.rig.head;
      const i0 = W.dmg.length, c0 = W.casts.length;
      // horizontal stroke across both torsos
      const y = d1.position.y + 1.1;
      W.draw([new T.Vector3(base.x - 3.5, y, base.z - 12), new T.Vector3(base.x + 3.5, y, base.z - 12.5)], 24);
      W.release(); W.wait(40);
      const r1 = { d1: W.taken(d1, i0), d2: W.taken(d2, i0), other: W.other(d1, i0).concat(W.other(d2, i0)), casts: W.casts.slice(c0) };
      W.wait(110);
      // two crossing strokes through d1 only
      const i1 = W.dmg.length, c1 = d1.position.clone(); c1.y += 1.0;
      W.draw([c1.clone().add(new T.Vector3(-0.7, 0.7, 0)), c1.clone().add(new T.Vector3(0.7, -0.7, 0))], 20);
      W.draw([c1.clone().add(new T.Vector3(0.7, 0.7, 0)), c1.clone().add(new T.Vector3(-0.7, -0.7, 0))], 20);
      W.release(); W.wait(40);
      const r2 = { d1: W.taken(d1, i1), d2: W.taken(d2, i1), other: W.other(d1, i1).concat(W.other(d2, i1)) };
      for (const d of [d1, d2]) { d.alive = false; d.dispose?.(); const k = g.actors.list.indexOf(d); if (k >= 0) g.actors.list.splice(k, 1); }
      return { r1, r2 };
    });
    console.log('creatures', JSON.stringify(cr));
    H.assert(cr.r1.d1 === 42 && cr.r1.d2 === 42, `one stroke across two dummies hits both once (${cr.r1.d1}, ${cr.r1.d2})`);
    H.assert(cr.r2.d1 === 60 && cr.r2.d2 === 0, `two crossing strokes: 42 + 18 on the crossed dummy only (${cr.r2.d1}, ${cr.r2.d2})`);
    const gol = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = window.__tc, p = g.player;
      W.wait(110);
      const base = p.position.clone();
      const pos = new T.Vector3(base.x, 0, base.z - 11); pos.y = g.terrain.heightAt(pos.x, pos.z);
      const rm = []; g.pieces.forEachInSphere(pos, 4, (q) => rm.push(q)); for (const q of rm) g.pieces.remove(q);
      const a = g.actors.spawn('golem', pos, { team: 'enemy', yaw: 0 });
      if (!a) return { skip: true };
      a.passive = true; a.setPassive?.(true); a.hp = a.maxHp = 5000;
      G.step(5, 1 / 60);
      for (let i = 0; i < 80 && a.rising > 0; i++) W.wait(5);
      a.think = () => {}; a.act = () => { a.wishX = a.wishY = a.wishZ = 0; };      // stand still (no AI)   // golems rise out of the ground first
      G.step(20, 1 / 60);
      // the arm on the screen-right side; a short vertical stroke through its middle
      const arms = a.limbs().filter((l) => l.kind === 'arm');
      if (!arms.length) return { skip: true, limbs: a.limbs().map((l) => l.name) };
      // wait until the golem has finished turning (the arm must still be where the stroke is drawn on release)
      W.settle((v) => { let q = null; for (const l of arms) { const r = a.limbPoint(l.name, new T.Vector3()); if (r && (!q || r.x > q.x)) q = r; } return v.copy(q); });
      let target = null, pt = null;
      for (const l of arms) { const q = a.limbPoint(l.name, new T.Vector3()); if (q && (!pt || q.x > pt.x)) { pt = q; target = l.name; } }
      const others = a.limbs().length - 1;
      W.draw([pt.clone().add(new T.Vector3(0, 0.4, 0)), pt.clone().add(new T.Vector3(0, -0.4, 0))], 20);
      W.release(); W.wait(50);
      const lost = a.lost ? [...(a.lost.keys ? a.lost.keys() : Object.keys(a.lost))] : [];
      const r = { target, lost, alive: a.alive, others };
      a.alive = false; a.dispose?.(); const k = g.actors.list.indexOf(a); if (k >= 0) g.actors.list.splice(k, 1);
      return r;
    });
    console.log('golem', JSON.stringify(gol));
    if (!gol.skip) {
      H.assert(gol.alive, 'the golem survives losing an arm');
      H.assert(gol.lost.length === 1 && gol.lost[0] === gol.target, `a stroke through one arm takes that arm only (${gol.lost} / ${gol.target})`);
    } else console.log('SKIP golem arm case', JSON.stringify(gol));

    // ------------------------------------------------------------------ 4. rival: one forearm
    const rv = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, W = window.__tc, p = g.player;
      W.wait(110);
      if (!g.sever || g.sever.__null || !g.avatars || g.avatars.__null) return { skip: 'no sever' };
      if (!g.actors.types?.has?.('rival')) { try { const mm = await import('/src/actors/registerBosses.js'); mm.default(g.actors); } catch (e) { return { skip: 'no rival type' }; } }
      g.settings.dismember = 'full';
      const base = p.position.clone();
      const pos = new T.Vector3(base.x, 0, base.z - 8); pos.y = g.terrain.heightAt(pos.x, pos.z);
      const rm = []; g.pieces.forEachInSphere(pos, 4, (q) => rm.push(q)); for (const q of rm) g.pieces.remove(q);
      const r = g.actors.spawn('rival', pos, { team: 'rival', rivalId: 'r3', difficulty: 0.5, yaw: 0 });
      if (!r) return { skip: 'spawn' };
      r.setPassive?.(true); r.passive = true;
      for (let i = 0; i < 200 && !(r.avatar && r.avatar.loaded); i++) { G.step(2, 1 / 60); await new Promise((res) => setTimeout(res, 50)); }
      if (!r.avatar?.loaded) return { skip: 'avatar not loaded' };
      for (let i = 0; i < 80 && r.rising > 0; i++) W.wait(5);
      r.think = () => {}; r.act = () => { r.wishX = r.wishY = r.wishZ = 0; };      // stand still (no AI, no dodge steps)
      G.step(20, 1 / 60);
      const av = r.avatar, names = av.PARTS;
      const fa = names.filter((n) => /forearm/i.test(n));
      const s = new T.Sphere(), best = { x: -1e9, part: null, c: null };
      W.settle((v) => { let x = -1e9; for (const n of fa) if (av.partBounds(n, s) && s.center.x > x) { x = s.center.x; v.copy(s.center); } return v; });
      for (const n of fa) if (av.partBounds(n, s) && s.center.x > best.x) { best.x = s.center.x; best.part = n; best.c = s.center.clone(); }
      if (!best.part) return { skip: 'no forearm', names };
      const hp0 = r.hp;
      W.draw([best.c.clone().add(new T.Vector3(0, 0.3, 0)), best.c.clone().add(new T.Vector3(0, -0.3, 0))], 20);
      W.release(); G.step(40, 1 / 60);
      const res = { part: best.part, alive: r.alive, severed: av.severed ? [...av.severed] : [], hp: hp0 - r.hp };
      r.alive = false; r.dispose?.(); const k = g.actors.list.indexOf(r); if (k >= 0) g.actors.list.splice(k, 1);
      return res;
    });
    console.log('rival', JSON.stringify(rv));
    if (!rv.skip) {
      H.assert(rv.alive && rv.hp > 0, 'the rival is hurt and alive');
      H.assert(rv.severed.length >= 1 && rv.severed.every((n) => /arm|hand/i.test(n)), `a stroke through one forearm takes that arm only (${rv.severed})`);
    } else console.log('SKIP rival case', JSON.stringify(rv));

    // ------------------------------------------------------------------ 5. fallbacks
    const fb = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = window.__tc, p = g.player;
      W.wait(110);
      W.look0();
      // (a) quick click + small mouse swing, nothing stacked: the classic crescent
      const n0 = W.casts.length;
      G.mouse(0, true); G.step(8);
      for (let i = 0; i < 6; i++) { G.swing(-10, 4); G.step(1); }
      G.mouse(0, false); G.step(1);
      const blades = g.spells.effects.list.filter((e) => e.constructor.name === 'RiftBlade').length;
      const classic = W.casts.slice(n0);
      W.wait(110);
      // (b) two strokes, then a click: the last one is undone, nothing is cast
      const E = g.rig.head, f = g.rig.headForward.clone();
      const pt = (x, y) => E.clone().addScaledVector(f, 20).add(new T.Vector3(x, y, 0));
      W.draw([pt(-4, 2), pt(4, 2)], 20); W.draw([pt(-4, -1), pt(4, 0)], 20);
      const two = W.tr().set.count, n1 = W.casts.length;
      W.lookDir(f); G.step(1, 1 / 60);
      G.mouse(0, true); G.step(3, 1 / 60); G.mouse(0, false); G.step(2, 1 / 60);
      const afterUndo = W.tr().set.count, undoCasts = W.casts.length - n1;
      // (c) idle: the remaining stroke fades after the timeout without any cost
      p.infiniteMana = false; p.mana = 100;
      W.wait(Math.ceil((W.m.TRACE.IDLE_TIMEOUT + 1) * 20), 1 / 20);
      const idle = W.tr().set.count, mana = p.mana;
      p.infiniteMana = true;
      // (d) unequip clears the hovering strokes
      W.draw([pt(-4, 1), pt(4, 1)], 20);
      const tr = W.tr(), had = tr.set.count;
      W.caster.setSpell('right', 'fireball'); W.wait(40);
      const gone = tr.set.count;
      W.caster.setSpell('right', 'rift'); G.step(2, 1 / 60);
      return { classic, blades, two, afterUndo, undoCasts, idle, mana, had, gone };
    });
    console.log('fallbacks', JSON.stringify(fb));
    H.assert(fb.classic.length === 1 && fb.classic[0].tc === 0 && fb.blades === 1, 'a quick click fires the classic crescent');
    H.assert(fb.two === 2 && fb.afterUndo === 1 && fb.undoCasts === 0, 'a click with strokes stacked undoes the last one');
    H.assert(fb.idle === 0 && fb.mana >= 99, 'idle strokes fade without cost');
    H.assert(fb.had === 1 && fb.gone === 0, 'unequip clears the strokes');

    // ------------------------------------------------------------------ 6. telekinesis grip hand-over
    const tk = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = window.__tc;
      W.wait(110);
      W.look0();
      const E = g.rig.head, f = g.rig.headForward.clone();
      const pt = (x, y) => E.clone().addScaledVector(f, 20).add(new T.Vector3(x, y, 0));
      W.draw([pt(-4, 0.5), pt(4, 0.5)], 20);
      W.lookDir(f); G.step(1, 1 / 60);
      const n0 = W.casts.length, claims = g.spells.defs.get('rift').claimsGrip(W.caster.ctx.right);
      G.press('KeyE', true); G.step(2, 1 / 60); G.press('KeyE', false); G.step(2, 1 / 60);
      const casts = W.casts.slice(n0), held = !!g.telekinesis.holdOf?.(g.rig.hands.right);
      W.wait(80);
      return { claims, casts, held, claimsAfter: g.spells.defs.get('rift').claimsGrip(W.caster.ctx.right), errors: g.errors.slice(-3) };
    });
    console.log('telekinesis', JSON.stringify(tk));
    H.assert(tk.claims && tk.casts.length === 1 && tk.casts[0].tc === 1 && !tk.held, 'the grip key releases the strokes instead of grabbing');
    H.assert(!tk.claimsAfter, 'with nothing drawn the grip belongs to telekinesis again');
    const errs = await t.errors();
    H.assert(errs.length === 0, `no errors: ${errs.slice(-3).join(' | ')}`);
  } finally { await t.close(); }
}

// -------------------------------------------------------------------- 7. XR (IWER): trigger strokes + grip release
// Controller poses / buttons reach the game only through real XR animation frames (three's WebXRManager reads them
// there), so every manual step waits for one session frame first.
async function xrPage() {
  const x = await H.start({ query: 'test&mode=sandbox&emu=1' });
  try {
    await x.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
    await x.step(30);
    const xr = await x.eval(async () => {
      const G = window.__game, g = G.game, dev = window.__xrDevice, R = dev.controllers.right;
      const m = await import('/src/magic/trace.js');
      const casts = [];
      g.events.on('spell:cast', (e) => casts.push({ tc: e.extra?.tc ?? 0, k: e.extra?.k?.length ?? 0 }));
      const sess = g.renderer.xr.getSession();
      const xrf = () => new Promise((res) => sess.requestAnimationFrame(() => res()));
      const tick = async (n = 1) => { for (let i = 0; i < n; i++) { await xrf(); G.step(1); } };
      g.player.infiniteMana = true;
      g.spells.localCaster.setSpell('right', 'rift');
      await tick(5);
      const p0 = { x: R.position.x, y: R.position.y, z: R.position.z };
      const strokeAt = async (dy) => {
        R.position.set(p0.x - 0.18, p0.y + dy, p0.z - 0.1); await tick(4);
        R.updateButtonValue('trigger', 1); await tick(2);
        for (let i = 1; i <= 36; i++) { R.position.set(p0.x - 0.18 + (0.36 * i) / 36, p0.y + dy + 0.05 * Math.sin((i / 36) * Math.PI), p0.z - 0.1); await tick(1); }
        R.updateButtonValue('trigger', 0); await tick(3);
      };
      await strokeAt(0.08); await strokeAt(-0.06);
      const tr = g.spells.localCaster.ctx.right.state.tr;
      const count = tr ? tr.set.count : -1, pose = g.arms?._hints?.right?.name ?? g.spells.localCaster.ctx.right.state.pose;
      const before = casts.length;
      R.updateButtonValue('squeeze', 1); await tick(2); R.updateButtonValue('squeeze', 0); await tick(2);
      const rel = casts.slice(before);
      G.step(60);
      return { count, pose, rel, cuts: m.traceStats.cuts, held: !!g.telekinesis.holdOf?.(g.rig.hands.right), errors: g.errors.slice(-3) };
    });
    console.log('xr', JSON.stringify(xr));
    H.assert(xr.count === 2, `XR: two trigger strokes hover (${xr.count})`);
    H.assert(xr.pose === 'sword', `XR: the hand takes the two-finger pose (${xr.pose})`);
    H.assert(xr.rel.length === 1 && xr.rel[0].tc === 1 && xr.rel[0].k === 2 && !xr.held, 'XR: the grip releases both strokes (no grab)');
    H.assert(xr.errors.length === 0, `XR errors: ${xr.errors.join(' | ')}`);
  } finally { await x.close(); }
}
