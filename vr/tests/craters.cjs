// Terrain destruction upgrade browser test (sandbox SB9, sandbox.md 2.7):
//   - arena floor (sand, y 6): worldFX.explode meteor (R 8, crater 2.2) at power 1 and 2 -> crater depth and half-depth
//     radius within 5 % of craterDims; ejecta <= 10 per blast, awake debris <= cap
//   - ten meteors at one spot stop at exactly 5.00 m below the original surface; strata (ROCK bottom, SUBSOIL ring)
//   - ejecta: never more than 40 alive, none left (bodies included) after their lifetime
//   - pieces resting 8-12 m from a crater: re-slept after the collider rebuild, no jitter, none fall through
//   - 12 blasts in one frame: <= 6 edits applied that frame, the rest on the next frames; frame / op timings
//   - village plaza: blasts never create water cells (isWater count unchanged)
//   - screenshots: deep crater side view with strata (SHOTS_DIR or tests/shots: craters-*.jpg)
// Run: timeout 900 nice -n 10 node tests/craters.cjs
const H = require('./lib/harness.cjs');
const path = require('path');
const fs = require('fs');

H.run('craters', async () => {
  const SHOTS = process.env.SHOTS_DIR || H.SHOTS;
  fs.mkdirSync(SHOTS, { recursive: true });
  let t = await H.start({ query: 'test&mode=sandbox&map=arena', width: 960, height: 600 });
  let seen = 0;
  const errs = async (stage) => { const e = await t.errors(); if (e.length > seen) console.log(`ERRORS during ${stage}:`, e.slice(seen, seen + 3)); const n = e.length - seen; seen = e.length; return n; };
  const helpers = () => t.eval(() => {
    const G = window.__game, g = G.game;
    for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none';
    window.__cr = {
      dug(x, z) { const T = g.terrain, i = T.indexAt(x, z); return T.base[i] - T.h[i]; },
      blast(x, z, opts) { const T = g.terrain; const p = new G.THREE.Vector3(x, T.heightAt(x, z) + 0.3, z); g.worldFX.explode(p, Object.assign({ damage: 0, sound: false }, opts)); },
      ejAlive() { return g.worldFX.ejecta.length; },
      ejPieces(all) { let n = 0; for (const p of g.pieces.dyn) if (p.alive && p.ejecta && (all || !p.fading)) n++; return n; },
      awake() { let n = 0; for (const p of g.pieces.dyn) if (p.alive && !p.fading && !p.body.isSleeping()) n++; return n; },
      waterCells() { const T = g.terrain; let n = 0; for (let i = 0; i < T.h.length; i++) if (T.h[i] < T.waterLevel - 0.05) n++; return n; },
      shot(cam) {
        const T = G.THREE, c = g.camera.clone();
        c.position.set(...cam.pos); c.lookAt(new T.Vector3(...cam.look)); c.updateMatrixWorld(true);
        g.renderer.render(g.scene, c);
        return g.renderer.domElement.toDataURL('image/jpeg', 0.88);
      },
    };
  });
  const saveShot = async (name, cam) => {
    const data = await t.eval((cam) => { try { return window.__cr.shot(cam); } catch (e) { return null; } }, cam);
    if (data) fs.writeFileSync(path.join(SHOTS, `craters-${name}.jpg`), Buffer.from(data.split(',')[1], 'base64'));
    else console.log(`WARN shot ${name} failed`);
  };
  try {
    await t.step(5);
    await helpers();
    // ------------------------------------------------------------------ 1. dims on the arena floor
    const dims = await t.eval(async () => {
      const G = window.__game, g = G.game, T = g.terrain, C = window.__cr;
      const { craterDims, soilFactor } = await import('/src/magic/craterDims.js');
      g.player.teleport(new G.THREE.Vector3(0, 6.1, -20), 0);
      G.step(3);
      const out = { layout: g.worldgen.builtLayout, floor: T.heightAt(-10, 6), soil: T.soil[T.indexAt(-10, 6)], fx: g.settings.terrainFx, res: [] };
      for (const [x, z, power] of [[-10, 6, 1], [10, 6, 2]]) {
        const k = soilFactor(T.soil[T.indexAt(x, z)]);
        const d = craterDims(8, 2.2, power, k, {});
        const dyn0 = g.pieces.dyn.length;
        C.blast(x, z, { radius: 8, crater: 2.2, power, force: 2, vfx: 'earth' });
        // profile check at the vertex nearest to half the radius (exact distance of that vertex)
        const hx = T.xOf(Math.round(T.ix(x + d.r * 0.5))), tt = (hx - x) / d.r;
        const ss = Math.min(1, Math.max(0, (tt - 0.55) / 0.45)), sm = ss * ss * (3 - 2 * ss);
        const halfWant = d.depth * (0.5 + 0.5 * Math.cos(Math.PI * tt)) - d.depth * d.rim * sm;
        const r = { want: d, depth: C.dug(x, z), half: C.dug(hx, z), halfWant, ej: g.worldFX.craterStats.lastEjecta, vol: g.worldFX.craterStats.lastVolume };
        G.step(2);
        r.awake = C.awake(); r.cap = g.pieces.maxDynamic; r.dyn = g.pieces.dyn.length - dyn0;
        out.res.push(r);
      }
      return out;
    });
    console.log('dims', JSON.stringify({ layout: dims.layout, floor: dims.floor, soil: dims.soil, fx: dims.fx, res: dims.res.map((r) => [+r.want.r.toFixed(2), +r.want.depth.toFixed(3), +r.depth.toFixed(3), +r.half.toFixed(3), r.ej, +r.vol.toFixed(1), r.awake, r.cap]) }));
    H.assert(dims.layout === 'arena' && Math.abs(dims.floor - 6) < 0.1 && dims.soil === 3, 'arena floor: sand at y 6');
    for (const r of dims.res) {
      H.assert(Math.abs(r.depth - r.want.depth) <= 0.05 * r.want.depth, `crater depth ${r.depth.toFixed(3)} within 5 % of ${r.want.depth.toFixed(3)}`);
      H.assert(Math.abs(r.half - r.halfWant) <= 0.05 * r.want.depth, `bowl depth near r / 2: ${r.half.toFixed(3)} vs ${r.halfWant.toFixed(3)} (radius ${r.want.r.toFixed(2)} within 5 %)`);
      H.assert(r.ej > 0 && r.ej <= 10, `ejecta per blast 1..10 (${r.ej})`);
      H.assert(r.awake <= r.cap, `awake debris ${r.awake} <= cap ${r.cap}`);
    }
    H.assert(Math.abs(dims.res[0].want.depth - 2.75) < 0.01 && Math.abs(dims.res[0].want.r - 6) < 0.01, 'meteor power 1 on sand = 2.75 m x 6 m');
    H.assert(await errs('dims') === 0, 'no errors (dims)');

    // ------------------------------------------------------------------ 2. ten meteors on one spot -> 5.00 m, strata, ejecta caps
    const deep = await t.eval(() => {
      const G = window.__game, g = G.game, T = g.terrain, C = window.__cr;
      let maxAlive = 0, maxPieces = 0;
      for (let k = 0; k < 10; k++) {
        C.blast(0, 10, { radius: 8, crater: 2.2, force: 2, vfx: 'earth' });
        for (let s = 0; s < 18; s++) { G.step(1); maxAlive = Math.max(maxAlive, C.ejAlive()); maxPieces = Math.max(maxPieces, C.ejPieces()); }
      }
      const i = T.indexAt(0, 10);
      let sub = 0, rock = 0, minD = 0;
      for (let k = 0; k < T.h.length; k++) { if (T.soil[k] === 6) sub++; if (T.soil[k] === 2 && T.editDepth[k] > 20) rock++; minD = Math.max(minD, T.base[k] - T.h[k]); }
      return { depth: T.base[i] - T.h[i], ed: T.editDepth[i], soil: T.soil[i], sub, rock, minD, maxAlive, maxPieces, total: g.worldFX.craterStats.ejecta, step: T.maxStep(T.ix(-12) | 0, T.iz(-2) | 0, T.ix(12) | 0, T.iz(22) | 0) };
    });
    console.log('deep', JSON.stringify(deep));
    H.assert(Math.abs(deep.depth - 5) < 1e-3 && deep.minD <= 5 + 1e-3, `ten meteors stop at 5.00 m (${deep.depth.toFixed(4)}, deepest cell ${deep.minD.toFixed(4)})`);
    H.assert(deep.ed === 50 && deep.soil === 2 && deep.sub > 10 && deep.rock > 5, `strata: bedrock bottom, SUBSOIL ring (${deep.sub}), rock cells ${deep.rock}`);
    H.assert(deep.step <= 2.4 + 1e-3, `slope <= 2.4 m per cell (${deep.step.toFixed(3)})`);
    H.assert(deep.maxAlive <= 40 && deep.maxPieces <= 40, `ejecta alive <= 40 (${deep.maxAlive} / pieces ${deep.maxPieces})`);
    // screenshots of the deep crater (side view with strata, and from above)
    await t.eval(() => { const g = window.__game.game; g.player.teleport(new window.__game.THREE.Vector3(0, 6.1, -20), 0); });
    await t.step(30);
    await saveShot('deep-side', { pos: [9.5, 7.6, 10.5], look: [-1.5, 2.2, 10] });
    await saveShot('deep-above', { pos: [0, 19, 1], look: [0, 3, 10] });
    // ejecta lifetime: after 18 s + fade nothing is left
    const life = await t.eval(() => {
      const G = window.__game, g = G.game, C = window.__cr;
      const before = C.ejAlive();
      for (let s = 0; s < 72 * 20; s += 36) G.step(36, 1 / 72, false);
      G.step(2);
      return { before, alive: C.ejAlive(), pieces: C.ejPieces(true) };
    });
    console.log('life', JSON.stringify(life));
    H.assert(life.before > 0 && life.alive === 0 && life.pieces === 0, `ejecta gone after their lifetime (${life.before} -> ${life.alive}, pieces ${life.pieces})`);
    H.assert(await errs('deep') === 0, 'no errors (deep)');

    // ------------------------------------------------------------------ 3. resting pieces near a crater: re-sleep, no jitter / fall-through
    const rest = await t.eval(() => {
      const G = window.__game, g = G.game, T = g.terrain, P = g.pieces, C = window.__cr, V = G.THREE.Vector3;
      const boxes = [];
      for (let k = 0; k < 24; k++) {
        const a = (k / 24) * Math.PI * 2, rr = k % 2 ? 8 : 12, x = -8 + Math.cos(a) * rr, z = -6 + Math.sin(a) * rr;
        const p = P.spawnBox({ pos: new V(x, T.heightAt(x, z) + 0.22, z), size: new V(0.4, 0.4, 0.4), material: 'wood', static: false });
        if (p) boxes.push(p);
      }
      for (let s = 0; s < 6; s++) G.step(60, 1 / 72, false);
      const asleep0 = boxes.filter((p) => p.alive && p.body.isSleeping()).length;
      const y0 = boxes.map((p) => p.position.y);
      C.blast(-8, -6, { radius: 4, crater: 1, force: 0.5, vfx: 'earth' });
      G.step(1); G.step(1);
      const resleep = g.terrain.stats.resleep;
      const asleep1 = boxes.filter((p) => p.alive && p.body.isSleeping()).length;
      G.step(144, 1 / 72, false);
      let jitter = 0, below = 0;
      boxes.forEach((p, k) => {
        if (!p.alive) return;
        jitter = Math.max(jitter, Math.abs(p.position.y - y0[k]));
        if (p.position.y < T.heightAt(p.position.x, p.position.z) - 0.05) below++;
      });
      const alive = boxes.filter((p) => p.alive).length;
      boxes.forEach((p) => P.remove(p));
      return { n: boxes.length, alive, asleep0, asleep1, resleep, jitter, below };
    });
    console.log('rest', JSON.stringify(rest));
    H.assert(rest.n === 24 && rest.asleep0 >= 22, `boxes at rest before the blast (${rest.asleep0}/${rest.n})`);
    H.assert(rest.asleep1 >= rest.asleep0 - 2 && rest.resleep >= 20, `re-slept after the collider rebuild (${rest.asleep1} asleep, resleep ${rest.resleep})`);
    H.assert(rest.jitter < 0.03 && rest.below === 0, `no jitter (${rest.jitter.toFixed(4)} m) and none below the ground (${rest.below})`);

    // ------------------------------------------------------------------ 4. 12 blasts in one frame
    const burst = await t.eval(() => {
      const G = window.__game, g = G.game, C = window.__cr, W = g.worldFX, st = W.craterStats;
      G.step(30, 1 / 72, false);
      const a0 = st.applied, q0 = st.queued;
      const t0 = performance.now();
      for (let k = 0; k < 12; k++) C.blast(-14 + (k % 4) * 5, -14 + Math.floor(k / 4) * 5, { radius: 3, crater: 0.6, force: 3, vfx: 'earth' });
      const callMs = performance.now() - t0;
      const first = st.applied - a0, queued = st.queued - q0;
      const frames = [];
      for (let s = 0; s < 4; s++) { const s0 = performance.now(); G.step(1); frames.push({ ms: +(performance.now() - s0).toFixed(1), applied: st.applied - a0, q: W._cqN, ex: +G.stepExcess().toFixed(2) }); }
      for (let s = 0; s < 10; s++) G.step(1);
      const ex = []; for (let s = 0; s < 6; s++) { G.step(1); ex.push(+G.stepExcess().toFixed(2)); }
      return { first, queued, callMs: +callMs.toFixed(1), frames, ex, total: st.applied - a0, msPerOp: +(callMs / Math.max(1, first)).toFixed(2) };
    });
    console.log('burst', JSON.stringify(burst));
    H.assert(burst.first === 6 && burst.queued === 6, `12 blasts in one frame: 6 applied, 6 queued (${burst.first} / ${burst.queued})`);
    H.assert(burst.frames[0].applied === 12 && burst.frames[0].q === 0, 'the rest is applied on the next frame');
    H.assert(burst.msPerOp < 8, `crater op cost ${burst.msPerOp} ms (SwiftShader desktop)`);
    H.assert(burst.ex.every((v) => v < 4), `physics step back to normal after the burst (stepExcess ${burst.ex.join(', ')})`);
    H.assert(await errs('burst') === 0, 'no errors (burst)');
    await t.close();

    // ------------------------------------------------------------------ 5. village plaza: no ponds
    t = await H.start({ query: 'test&mode=sandbox&map=village', width: 640, height: 400 });
    seen = 0;
    await t.step(5);
    await helpers();
    const vil = await t.eval(() => {
      const G = window.__game, g = G.game, T = g.terrain, C = window.__cr, c = g.worldgen.arenaCenter;
      const w0 = C.waterCells();
      for (let k = 0; k < 6; k++) { C.blast(c.x + (k % 3) * 3, c.z + (k > 2 ? 3 : 0), { radius: 8, crater: 2.2, power: 2, force: 2, vfx: 'earth' }); G.step(3); }
      const w1 = C.waterCells();
      let minY = Infinity;
      T.forEachInRadius(c.x, c.z, 14, (i) => { if (T.base[i] > T.waterLevel + 0.2) minY = Math.min(minY, T.h[i]); });   // dry cells only
      return { layout: g.worldgen.builtLayout, w0, w1, minY, wl: T.waterLevel, plaza: c.y };
    });
    console.log('village', JSON.stringify(vil));
    H.assert(vil.layout === 'village' && vil.w1 === vil.w0, `village blasts create no water cells (${vil.w0} -> ${vil.w1})`);
    H.assert(vil.minY >= vil.wl + 0.2 - 1e-3, `plaza craters stop 0.2 m above the water table (min ${vil.minY.toFixed(3)})`);
    H.assert(await errs('village') === 0, 'no errors (village)');
  } finally {
    await t.close();
  }
});
