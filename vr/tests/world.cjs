// World visuals + fire browser test: sky moods screenshots from several viewpoints, grass fire
// spreading near the player (rose then fell, scorch up, grass down, never across water), water
// freezing (ice pieces when Pieces is implemented), grass push, draw calls + frame time.
// Run: timeout 600 nice -n 10 node tests/world.cjs   (QUICK=1 for fewer screenshots)
const H = require('./lib/harness.cjs');
const QUICK = !!process.env.QUICK;
const MOODS = process.env.SKIP_MOODS ? [] : QUICK ? ['dusk', 'night'] : ['dusk', 'day', 'storm', 'ember', 'crimson', 'night'];

H.run('world', async () => {
  const t = await H.start({ query: `test${process.env.QUALITY ? '&quality=' + process.env.QUALITY : ''}` });
  try {
    await t.eval(() => { for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none'; });
    await t.step(10);
    const info = await t.eval(() => {
      const g = window.__game.game;
      return { tier: g.qualityName, grass: g.grass.stats, sky: !!g.sky.dome, water: !!g.water.mesh, fire: !!g.fire.flames, errors: g.errors.slice() };
    });
    console.log('systems', JSON.stringify(info));
    H.assert(info.sky && info.water && info.fire, 'world systems initialised');
    H.assert(info.grass.instances > 1000, 'grass placed');
    H.assert(info.errors.length === 0, `no errors: ${info.errors.join(' | ')}`);

    // ------------------------------------------------------------ viewpoints x moods
    // [name, x, z, yaw, pitch]
    const views = QUICK ? [['meadow', 0, 10, 0.5, -0.12]] : [['meadow', 0, 10, 0.5, -0.12], ['river', 20.5, 1, -1.35, -0.42], ['sun', -6, 20, 0.62, 0.05]];
    for (const mood of MOODS) {
      await t.eval((m) => window.__game.game.sky.setMood(m, 0), mood);
      for (const [name, x, z, yaw, pitch] of views) {
        await t.eval(([x, z, yaw, pitch]) => { const G = window.__game; G.teleport(x, 0, z, 0); G.look(yaw, pitch); }, [x, z, yaw, pitch]);
        await t.step(4);
        await t.shot(`world-${mood}-${name}`);
      }
    }
    await t.eval(() => window.__game.game.sky.setMood('dusk', 0));

    // ------------------------------------------------------------ fire near the player
    const setup = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, t = g.terrain;
      // lush grass cell away from water, nearest to (-18, 14)
      let best = null, bd = Infinity;
      for (let i = 0; i < t.grass.length; i++) {
        if (t.grass[i] < 0.6) continue;
        const p = t.posOf(i, new T.Vector3());
        if (Math.abs(p.x) > 50 || Math.abs(p.z) > 50) continue;
        let wet = false;
        t.forEachInRadius(p.x, p.z, 6, (j) => { if (t.h[j] < t.waterLevel + 0.1) wet = true; });
        if (wet) continue;
        // keep clear of flammable structures (a burning house / bush re-ignites the grass: 'rose then fell' measures grass only)
        if ((g.worldgen?.instances || []).some((s) => Math.hypot(s.x - p.x, s.z - p.z) < 10)) continue;
        const d = Math.hypot(p.x + 18, p.z - 14);
        if (d < bd) { bd = d; best = p; }
      }
      G.teleport(best.x, 0, best.z + 7, 0); G.look(0, -0.22);
      const i0 = t.indexAt(best.x, best.z);
      return { pos: [best.x, best.y, best.z], i0, grass0: t.grass[i0], scorch0: t.scorch[i0] };
    });
    console.log('fire at', setup.pos.map((v) => v.toFixed(1)).join(','));
    await t.eval((p) => { const g = window.__game.game; g.fire.ignite(new window.__game.THREE.Vector3(p[0], p[1], p[2]), 2, 1, null); }, setup.pos);
    const series = [];
    let shotTaken = false;
    for (let k = 0; k < 20; k++) {                       // 20 x 12 frames x 1/24 s = 10 s
      await t.step(12, 1 / 24);
      const s = await t.eval(() => { const f = window.__game.game.fire; return { b: f.burningCount, a: f.activeCount, fl: f.stats.flames }; });
      series.push(s.b);
      if (!shotTaken && k >= 4) { await t.shot('world-fire'); shotTaken = true; }
      if (k === 6) await t.shot('world-fire-late');
    }
    const peak = Math.max(...series);
    console.log('burningCount series', series.join(' '));
    const after = await t.eval((i0) => { const t = window.__game.game.terrain; return { grass: t.grass[i0], scorch: t.scorch[i0] }; }, setup.i0);
    console.log(`grass ${setup.grass0.toFixed(2)} -> ${after.grass.toFixed(2)}, scorch ${setup.scorch0.toFixed(2)} -> ${after.scorch.toFixed(2)}`);
    H.assert(peak > 20, `fire spread (peak ${peak})`);
    H.assert(series[series.length - 1] < peak * 0.6, 'fire rose then fell');
    H.assert(after.scorch > setup.scorch0 + 0.4, 'scorch increased');
    H.assert(after.grass < setup.grass0 * 0.3, 'grass decreased where it burned');
    await t.shot('world-fire-after');

    // fire never crosses water: ignite on the west bank of a water body with wind blowing east
    const river = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, t = g.terrain, N = t.N;
      g.worldFX.wind.set(3, 0, 0);
      for (let iz = 20; iz < N - 20; iz += 3) {
        for (let ix = 10; ix < N - 30; ix++) {
          const i = iz * N + ix;
          if (t.grass[i] > 0.5 && t.h[i + 1] < t.waterLevel - 0.2) continue;
          // grass cell whose east side reaches water within 8 cells
          if (t.grass[i] < 0.5) continue;
          let wx = -1;
          for (let k = 1; k < 9; k++) if (t.h[i + k] < t.waterLevel - 0.1) { wx = ix + k; break; }
          if (wx < 0) continue;
          let ex = -1;
          for (let k = wx; k < Math.min(N, wx + 20); k++) if (t.h[iz * N + k] > t.waterLevel + 0.2 && t.grass[iz * N + k] > 0.3) { ex = k; break; }
          if (ex < 0) continue;
          const pos = t.posOf(i, new T.Vector3());
          g.fire.ignite(pos, 2.5, 1, null);
          return { iz, ix, wx, ex, x: pos.x, z: pos.z };
        }
      }
      return null;
    });
    if (river) {
      await t.step(10 * 24, 1 / 24);
      const crossed = await t.eval((r) => {
        const t = window.__game.game.terrain, N = t.N;
        let burntEast = 0, burntWest = 0;
        for (let iz = Math.max(0, r.iz - 12); iz < Math.min(N, r.iz + 12); iz++) for (let ix = 0; ix < N; ix++) {
          const i = iz * N + ix;
          if (t.scorch[i] < 0.3) continue;
          if (ix >= r.ex) burntEast++; else if (ix < r.wx) burntWest++;
        }
        window.__game.game.worldFX.wind.set(1.2, 0, 0.4);
        return { burntEast, burntWest };
      }, river);
      console.log('river test', JSON.stringify(river), JSON.stringify(crossed));
      H.assert(crossed.burntWest > 5 && crossed.burntEast === 0, 'fire does not cross water');
    } else console.log('SKIP river crossing test (no suitable bank found)');

    // ------------------------------------------------------------ water freeze / melt
    const fz = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, t = g.terrain;
      let p = null, bd = Infinity;
      for (let i = 0; i < t.h.length; i++) if (t.h[i] < t.waterLevel - 0.6) { const q = t.posOf(i, new T.Vector3()); const d = Math.hypot(q.x - 20, q.z - 4); if (d < bd) { bd = d; p = q; } }
      if (!p) return null;
      const n = g.water.freeze(p, 4, g.player);
      const frozen = g.water.frozen.reduce((a, b) => a + b, 0);
      const piecesReal = !!g.pieces && !g.pieces.__null && g.pieces.stats?.().total > 0;
      const tiles = g.water.tiles.size;
      // camera on dry land ~9 m away, looking at the ice
      let cam = null;
      for (let a = 0; a < 16 && !cam; a++) {
        const cx = p.x + Math.cos(a / 16 * 6.283) * 9, cz = p.z + Math.sin(a / 16 * 6.283) * 9;
        if (t.inside(cx, cz) && !t.isWater(cx, cz) && t.heightAt(cx, cz) < 3) cam = [cx, cz];
      }
      if (cam) {
        G.teleport(cam[0], 0, cam[1], 0);
        const dx = p.x - cam[0], dz = p.z - cam[1];
        const eye = t.heightAt(cam[0], cam[1]) + 1.6;
        G.look(Math.atan2(-dx, -dz), -Math.atan2(eye - t.waterLevel, Math.hypot(dx, dz)));
      }
      return { pos: [p.x, p.z], n, frozen, tiles, piecesReal };
    });
    if (fz) {
      await t.step(3);
      await t.shot('world-ice');
      console.log('freeze', JSON.stringify(fz));
      H.assert(fz.n > 5 && fz.frozen === fz.n, 'freeze marks water cells');
      if (fz.piecesReal) H.assert(fz.tiles > 0, 'ice pieces spawned');
      else console.log('SKIP ice pieces check (pieces system is a stub)');
      const melted = await t.eval((p) => { const g = window.__game.game; g.water.melt(new window.__game.THREE.Vector3(p[0], 0, p[1]), 4); return g.water.frozen.reduce((a, b) => a + b, 0); }, fz.pos);
      H.assert(melted === 0, 'melt clears the ice');
    } else console.log('SKIP freeze test (no water)');

    // ------------------------------------------------------------ review fixes: ice integrity, dirty rects, clamps, fire owners
    const rv = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, t = g.terrain, W = g.water, out = {};
      // (a) no frost without a tile: with spawnBox failing, freeze marks nothing
      let wp = null;
      for (let i = 0; i < t.h.length && !wp; i++) if (t.h[i] < t.waterLevel - 0.6) wp = t.posOf(i, new T.Vector3());
      if (wp && g.pieces && !g.pieces.__null) {
        const orig = g.pieces.spawnBox; g.pieces.spawnBox = () => null;
        try { out.noTileFrozen = W.freeze(wp, 2); out.noTileFlag = W.isFrozen(wp.x, wp.z); } finally { g.pieces.spawnBox = orig; }
        // (b) ground raised under ice: the tile is dropped too (no orphan static piece)
        const n = W.freeze(wp, 1.5); const tiles0 = W.tiles.size;
        t.raise(wp.x, wp.z, 3, 6); t.update(); W._tileCheckT = 0; W.update(0.6);
        out.raise = { n, tiles0, tiles1: W.tiles.size, frozen: W.frozen.reduce((a, b) => a + b, 0) };
        t.raise(wp.x, wp.z, 3, -6); t.update(); W.clear();
      }
      // (c) two far edits in one frame refresh two small rects, not the whole map
      const calls = [];
      const spy = (x0, z0, x1, z1) => calls.push((x1 - x0 + 1) * (z1 - z0 + 1));
      t.update(); t.listeners.push(spy);
      t.paint(-50, -50, 1, 'scorch', 0.01); t.paint(50, 50, 1, 'scorch', 0.01); t.update();
      t.listeners.splice(t.listeners.indexOf(spy), 1);
      out.rects = calls;
      // (d) trench / raise clamp
      const i0 = t.indexAt(-40, 30), h0 = t.h[i0];
      for (let k = 0; k < 40; k++) t.trench(-42, 30, -38, 30, 1, 2.5);
      out.trenchMin = t.h[i0];
      for (let k = 0; k < 60; k++) t.raise(-40, 30, 3, 3);
      out.raiseMax = t.h[i0];
      t.h[i0] = h0; t.restore(); t.update();
      // (e) fire.clear drops owner references
      const fake = {}; g.fire.ignite(new T.Vector3(-18, t.heightAt(-18, 12), 12), 1, 1, fake);
      g.fire.clear(); out.owners = g.fire.owners.length;
      return out;
    });
    console.log('review fixes', JSON.stringify(rv));
    if (rv.noTileFrozen !== undefined) {
      H.assert(rv.noTileFrozen === 0 && !rv.noTileFlag, 'no frozen water without an ice tile');
      H.assert(rv.raise.tiles0 > 0 && rv.raise.tiles1 === 0 && rv.raise.frozen === 0, 'raised ground drops the ice tiles too');
    } else console.log('SKIP ice integrity checks (pieces system is a stub)');
    H.assert(rv.rects.length === 2 && Math.max(...rv.rects) < 200, `far edits refresh separate small rects (${rv.rects.join(',')})`);
    H.assert(rv.trenchMin >= -35.01, `trench clamped above killY (${rv.trenchMin.toFixed(1)})`);
    H.assert(rv.raiseMax <= 45.01, `raise clamped below the bounds walls (${rv.raiseMax.toFixed(1)})`);
    H.assert(rv.owners === 1, 'fire.clear drops owner references');

    // ------------------------------------------------------------ grass push
    const push = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      const t = g.terrain;
      let best = null, bd = Infinity;
      for (let i = 0; i < t.grass.length; i++) {
        if (t.grass[i] < 0.6 || t.scorch[i] > 0) continue;
        const p = t.posOf(i, new T.Vector3()), d = Math.hypot(p.x + 30, p.z + 25);
        if (d < bd) { bd = d; best = p; }
      }
      G.teleport(best.x, 0, best.z + 6, 0); G.look(0, -0.35);
      g.grass.push(best, 7, 1);
      return g.grass.pushes.some((p) => Math.abs(p.w - g.time.now) < 1e-6 && p.z === 7);
    });
    H.assert(push, 'grass push registered');
    await t.step(9);
    await t.shot('world-push');
    // grass cut: a horizontal slash 12 cm above the ground shortens the blades it crosses
    const cut = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, t = g.terrain;
      const p = g.player.position.clone(); p.z -= 3; p.y = t.heightAt(p.x, p.z);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0), new T.Vector3(p.x, p.y + 0.12, p.z));
      const n = g.grass.cut(plane, p, 2);
      return { n, minCut: Math.min(...g.grass.mCut) };
    });
    console.log('grass cut', JSON.stringify(cut));
    H.assert(cut.n > 10 && cut.minCut < 0.6, 'grass cut shortens blades');

    // ------------------------------------------------------------ perf: draw calls / frame time with grass + fire
    await t.eval(() => { const G = window.__game, g = G.game; G.teleport(-18, 0, 22, 0); G.look(0, -0.15); g.fire.ignite(new G.THREE.Vector3(-18, g.terrain.heightAt(-18, 12), 12), 4, 1, null); });
    await t.step(48, 1 / 24);
    const perf = await t.eval(() => {
      const G = window.__game, g = G.game, r = g.renderer;
      const mine = ['sky-dome', 'sky-mountains', 'water', 'grass-near', 'grass-far', 'grass-flowers', 'fire-flames'].map((n) => g.scene.getObjectByName(n)).filter(Boolean);
      const t0 = performance.now(); for (let k = 0; k < 10; k++) g.frame(1 / 72); const ms = (performance.now() - t0) / 10;
      const all = { calls: r.info.render.calls, tris: r.info.render.triangles };
      mine.forEach((m) => { m.visible = false; }); g.render();
      const without = { calls: r.info.render.calls, tris: r.info.render.triangles };
      mine.forEach((m) => { m.visible = true; }); g.render();
      // CPU cost of the world systems alone
      const t1 = performance.now();
      for (let k = 0; k < 50; k++) { g.fire.update(1 / 72); g.grass.update(1 / 72); g.water.update(1 / 72); g.sky.update(1 / 72); }
      const sysMs = (performance.now() - t1) / 50;
      return { all, without, mineCalls: all.calls - without.calls, mineTris: all.tris - without.tris, frameMs: ms, sysMs, grass: g.grass.stats, fire: { burning: g.fire.burningCount, flames: g.fire.stats.flames }, tier: g.qualityName };
    });
    console.log('PERF', JSON.stringify(perf));
    // CPU cost of terrain+fire+grass+water+sky per frame while a large (meteor-size) fire burns
    const big = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, t = g.terrain;
      let best = null, bd = Infinity;
      for (let i = 0; i < t.grass.length; i++) { if (t.grass[i] < 0.6 || t.scorch[i] > 0) continue; const q = t.posOf(i, new T.Vector3()); const d = Math.hypot(q.x - 5, q.z + 30); if (d < bd) { bd = d; best = q; } }
      g.fire.ignite(best, 8, 1, null);
      let acc = 0, maxMs = 0, peak = 0, flames = 0;
      for (let k = 0; k < 96; k++) {
        const t0 = performance.now();
        t.update(); g.fire.update(1 / 24); g.grass.update(1 / 24); g.water.update(1 / 24); g.sky.update(1 / 24);
        const ms = performance.now() - t0; acc += ms; maxMs = Math.max(maxMs, ms);
        peak = Math.max(peak, g.fire.burningCount); flames = Math.max(flames, g.fire.stats.flames);
      }
      return { avgMs: acc / 96, maxMs, peakBurning: peak, maxFlames: flames };
    });
    console.log('BIG FIRE CPU', JSON.stringify(big));
    H.assert(perf.mineCalls <= 10, `world systems draw calls <= 10 (${perf.mineCalls})`);
    await t.shot('world-perf');
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
  } finally { await t.close(); }
});
