// Colosseum map (闘技場) + world reset API browser test (sandbox SB1 / SB8):
//   - boots the sandbox on the arena (?map=arena): no buildings, piece / hull budget, nothing loose, the player stands
//     on the sand floor (y 6), empty-arena draw calls
//   - screenshots from the floor, from a gate and from above (SHOTS_DIR or tests/shots: arena-*.png; look at them)
//   - a crater + a broken wall arc, then each reset kind: resetTerrain (ground exact, wall stays broken),
//     resetStructures (wall rebuilt at the same place, crater kept), regional resetWorld r 16 (< 8 ms, inside exact,
//     outside untouched), reset() (everything); placed things survive unless spawned; player never inside a piece
//   - a reset with user: true during a scored mode marks the run assisted and records nothing
//   - village -> arena -> village through modes.start(id, { map }): the same village (hash + count), no leaked bodies,
//     layout switch <= 1.5 x the village build time; the debug entry __game.worldgen.setLayout
// Run: timeout 900 nice -n 10 node tests/arena.cjs
const H = require('./lib/harness.cjs');
const path = require('path');
const fs = require('fs');

H.run('arena', async () => {
  const t = await H.start({ query: 'test&mode=sandbox&map=arena' });
  const SHOTS = H.SHOTS;
  fs.mkdirSync(SHOTS, { recursive: true });
  let seen = 0;
  const errs = async (stage) => { const e = await t.errors(); if (e.length > seen) { console.log(`ERRORS during ${stage}:`, e.slice(seen, seen + 3)); } const n = e.length - seen; seen = e.length; return n; };
  try {
    await t.eval(() => { for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none'; });
    await t.step(5);
    // page helpers
    await t.eval(() => {
      const G = window.__game, g = G.game;
      window.__ar = {
        hash() {
          // order-independent (a regional rebuild appends its pieces at the end of the list): sum of per-piece hashes
          let h = 0, n = 0;
          for (const p of g.pieces.list) {
            if (!p.alive || !p.static) continue;
            n++;
            let k = 2166136261 >>> 0;
            for (const v of [p.position.x, p.position.y, p.position.z]) { k ^= Math.round(v * 1000) & 0xffff; k = Math.imul(k, 16777619) >>> 0; }
            h = (h + k) >>> 0;
          }
          return { h, n };
        },
        info() {
          const W = g.worldgen, s = W.stats;
          return { layout: W.builtLayout, pieces: s.pieces, hulls: s.hulls, loose: s.loose, buildMs: Math.round(s.buildMs), stat: g.pieces.stats(), bodies: g.physics.stats().bodies, ...this.hash() };
        },
        /** max |h - base| over the cells inside (or outside) the disc (cx, cz, r); r = 0: all cells. */
        hdiff(cx = 0, cz = 0, r = 0, outside = false) {
          const T = g.terrain; let m = 0;
          for (let i = 0; i < T.h.length; i++) {
            if (r > 0) { const p = T.posOf(i, new G.THREE.Vector3()); const d = Math.hypot(p.x - cx, p.z - cz); if (outside ? d <= r : d > r) continue; }
            m = Math.max(m, Math.abs(T.h[i] - T.base[i]));
          }
          return m;
        },
        /** player capsule inside a static piece AABB? */
        playerInside() {
          const p = g.player.position, rad = 0.28; let hit = 0;
          for (const q of g.pieces.list) {
            if (!q.alive || !q.static) continue;
            const a = q.aabb;
            if (a[0] < p.x + rad && a[3] > p.x - rad && a[2] < p.z + rad && a[5] > p.z - rad && a[1] < p.y + 1.7 && a[4] > p.y + 0.15) hit++;
          }
          return hit;
        },
        shot(cam) {
          const T = G.THREE, c = g.camera.clone();
          c.position.set(...cam.pos); c.lookAt(new T.Vector3(...cam.look)); c.updateMatrixWorld(true);
          g.renderer.render(g.scene, c);
          return g.renderer.domElement.toDataURL('image/jpeg', 0.9);
        },
      };
    });
    const saveShot = async (name, cam) => {
      const data = await t.eval((cam) => { try { return window.__ar.shot(cam); } catch (e) { return null; } }, cam);
      if (data) fs.writeFileSync(path.join(SHOTS, `arena-${name}.jpg`), Buffer.from(data.split(',')[1], 'base64'));
      else console.log(`WARN shot ${name} failed`);
    };

    // ------------------------------------------------------------------ boot on the arena
    const boot = await t.eval(() => {
      const G = window.__game, g = G.game, W = g.worldgen;
      const names = [...new Set(W.instances.map((i) => i.name))];
      const p = g.player.position, T = g.terrain;
      return { ...window.__ar.info(), names, info: W.layoutInfo, mode: g.modes.current.id, player: p.toArray().map((v) => +v.toFixed(2)), soil: T.soil[T.indexAt(p.x, p.z)], floor: T.heightAt(0, 0), lp: { floorR: W.layoutPoints.floorR, gates: W.layoutPoints.gates.length, dojo: !!W.layoutPoints.dojo } };
    });
    console.log('boot', JSON.stringify(boot));
    H.assert(boot.layout === 'arena' && boot.mode === 'sandbox', 'booted the sandbox on the arena');
    H.assert(boot.info && boot.info.buildings === false, 'arena layout has no buildings');
    const BUILDINGS = ['house', 'tower', 'windmill', 'well', 'stall', 'ruins', 'bridge'];
    H.assert(!boot.names.some((n) => BUILDINGS.includes(n)), `no building blueprints (${boot.names.join(', ')})`);
    H.assert(Math.abs(boot.pieces - 554) <= 30, `554 +- 30 static pieces (${boot.pieces})`);
    H.assert(boot.hulls <= 60, `<= 60 hull slots (${boot.hulls})`);
    H.assert(boot.loose === 0, 'nothing unsupported');
    H.assert(boot.n === boot.pieces, `every arena piece is a live static piece (${boot.n})`);
    H.assert(boot.floor === 6, 'floor height 6.00');
    await t.step(40);
    const stand = await t.eval(() => { const g = window.__game.game, p = g.player.position, T = g.terrain; return { pos: p.toArray(), grounded: g.player.grounded, soil: T.soil[T.indexAt(p.x, p.z)], r: Math.hypot(p.x, p.z) }; });
    console.log('player', JSON.stringify(stand));
    H.assert(Math.abs(stand.pos[1] - 6) < 0.15 && stand.r < 24 && stand.soil === 3, 'the player stands on the sand floor');

    // draw calls of the empty arena (flat view = one eye)
    const perf = await t.eval(() => {
      const G = window.__game, g = G.game;
      G.look(0, 0.05); g.renderer.info.autoReset = true; G.step(4);
      let fm = 0; for (let i = 0; i < 10; i++) { G.step(1); fm += g.frameMs; }
      const r = g.renderer.info.render;
      return { calls: r.calls, tris: r.triangles, frameMs: +(fm / 10).toFixed(2) };
    });
    console.log('empty arena', JSON.stringify(perf));
    H.assert(perf.calls <= 60, `empty arena <= 60 draw calls (${perf.calls})`);
    await t.shot('arena-floor-player');

    // ------------------------------------------------------------------ screenshots
    await t.eval(() => window.__game.freezeTime(30));
    await saveShot('floor', { pos: [3, 7.7, 16], look: [-6, 8.2, -24] });
    await saveShot('gate', { pos: [0, 7.6, -33], look: [0, 6.8, 0] });
    await saveShot('above', { pos: [34, 46, 52], look: [0, 4, 0] });
    await saveShot('bank', { pos: [-21, 9.4, 21], look: [10, 6.5, -6] });
    await saveShot('dojo', { pos: [-9, 7.7, 5], look: [-19, 6.3, -1] });
    await t.eval(() => window.__game.freezeTime(null));
    await errs('boot + shots');

    // ------------------------------------------------------------------ destroy: crater + a broken wall arc
    const first = await t.eval(() => window.__ar.info());
    const destroy = () => t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = g.worldgen;
      const wall = W.instances.find((i) => i.name === 'arena_wall' && i.x > 5 && i.z > 5);
      g.worldFX.crater(new T.Vector3(-6, 6, -6), 3, 2.5, {});
      g.worldFX.explode(new T.Vector3(wall.x * 0.94, 7, wall.z * 0.94), { radius: 4, force: 24, damage: 200, crater: 0.8, fire: 0, vfx: 'fire' });
      for (let i = 0; i < 90; i++) G.step(1);
      return { wall: [wall.x, wall.z], crater: g.terrain.heightAt(-6, -6), dyn: g.pieces.stats().dynamic, stat: g.pieces.stats().static, hd: window.__ar.hdiff() };
    });
    const d1 = await destroy();
    console.log('destroyed', JSON.stringify(d1));
    H.assert(d1.crater < 4.2, `crater dug into the floor (${d1.crater.toFixed(2)})`);
    H.assert(d1.stat < first.n && d1.dyn > 5, 'the wall arc broke into debris');

    // terrain only
    const rt = await t.eval(() => { const g = window.__game.game, r = g.worldgen.resetTerrain(); window.__game.step(20); return { r, hd: window.__ar.hdiff(), stat: g.pieces.stats().static, dyn: g.pieces.stats().dynamic, inside: window.__ar.playerInside() }; });
    console.log('resetTerrain', JSON.stringify(rt));
    H.assert(rt.hd === 0, 'terrain reset: every height equals the base');
    H.assert(rt.r.structures === 0, 'terrain reset rebuilt no structure');
    H.assert(rt.stat <= d1.stat && rt.stat >= d1.stat - 10, `terrain reset leaves the broken wall broken (${d1.stat} -> ${rt.stat})`);

    // structures only (the crater stays)
    await destroy();
    const rs = await t.eval(() => { const g = window.__game.game, r = g.worldgen.resetStructures(); window.__game.step(5); return { r, crater: g.terrain.heightAt(-6, -6), ...window.__ar.info(), inside: window.__ar.playerInside() }; });
    console.log('resetStructures', JSON.stringify({ r: rs.r, crater: rs.crater, n: rs.n, h: rs.h, stat: rs.stat }));
    H.assert(rs.n === first.n && rs.h === first.h, 'structures reset: every arena piece back at the same place');
    H.assert(rs.stat.dynamic === 0, 'structures reset: no debris');
    H.assert(rs.crater < 4.2, 'structures reset keeps the crater');
    H.assert(rs.inside === 0, 'player not inside a piece');
    await t.eval(() => window.__game.game.worldgen.resetTerrain());

    // regional around the broken wall: inside exact, outside untouched, fast
    const reg = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = g.worldgen;
      const wall = W.instances.find((i) => i.name === 'arena_wall' && i.x > 5 && i.z > 5);
      g.worldFX.crater(new T.Vector3(-6, 6, -6), 3, 2.5, {});
      g.worldFX.explode(new T.Vector3(wall.x * 0.94, 7, wall.z * 0.94), { radius: 4, force: 24, damage: 200, crater: 0.8, fire: 0, vfx: 'fire' });
      g.worldFX.crater(new T.Vector3(wall.x * 0.7, 6, wall.z * 0.7), 2, 1.5, {});
      for (let i = 0; i < 90; i++) G.step(1);
      // player next to the wall: the rebuilt arc must not swallow it
      G.move(wall.x, null, wall.z);
      const outBefore = window.__ar.hdiff(wall.x, wall.z, 19.5, true);
      const c = new T.Vector3(wall.x * 0.85, 6, wall.z * 0.85);
      let best = 1e9, res = null;
      for (let k = 0; k < 3; k++) {           // best of 3 (shared machine); each run restores the same region again
        const r = W.resetWorld({ center: c, r: 16 });
        if (r.ms < best) { best = r.ms; res = r; }
      }
      G.step(5);
      return { res, best, inside: window.__ar.hdiff(c.x, c.z, 19), outside: window.__ar.hdiff(c.x, c.z, 19.5, true), outBefore, ...window.__ar.info(), playerIn: window.__ar.playerInside() };
    });
    console.log('regional', JSON.stringify({ res: reg.res, best: +reg.best.toFixed(2), inside: reg.inside, outside: reg.outside, outBefore: reg.outBefore, n: reg.n, playerIn: reg.playerIn }));
    H.assert(reg.inside === 0, 'regional reset: heights inside the region equal the base');
    H.assert(reg.outside === reg.outBefore && reg.outside > 1, 'regional reset: the crater outside the region is untouched');
    H.assert(reg.n === first.n && reg.h === first.h, 'regional reset: the wall arc is rebuilt');
    H.assert(reg.playerIn === 0, 'regional reset: player not inside a piece');
    H.assert(reg.best < 8, `regional reset r 16 < 8 ms (${reg.best.toFixed(2)})`);

    // placed things survive a structures reset unless spawned; reset() restores everything
    const sp = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, W = g.worldgen;
      const s = W.spawnBlueprint('crates', new T.Vector3(4, 0, -4), 0.3, { seed: 5 });
      G.step(10);
      W.resetStructures();
      const kept = s.pieces.size > 0 && [...s.pieces].every((p) => p.alive);
      const ms = W.reset();
      G.step(5);
      const gone = [...s.pieces].every((p) => !p.alive) || s.pieces.size === 0;
      return { kept, gone, ms, extras: W.extras.length, hd: window.__ar.hdiff(), ...window.__ar.info() };
    });
    console.log('spawned', JSON.stringify({ kept: sp.kept, gone: sp.gone, ms: Math.round(sp.ms), extras: sp.extras, n: sp.n, bodies: sp.bodies }));
    H.assert(sp.kept, 'a placed structure survives a structures reset');
    H.assert(sp.gone && sp.extras === 0, 'reset() removes placed structures');
    H.assert(sp.n === first.n && sp.h === first.h && sp.hd === 0 && sp.stat.dynamic === 0, 'reset() restores the whole arena');
    H.assert(await errs('resets') === 0, 'no errors during the resets');

    // ------------------------------------------------------------------ assisted runs record nothing
    const as = await t.eval(() => {
      const g = window.__game.game, m = g.modes;
      const cur = m.start('pve', { map: 'village' });   // ?map=arena (debug) would apply to pve too
      const a0 = { scored: cur.scored, assisted: cur.assisted, layout: g.worldgen.builtLayout };
      g.worldgen.resetWorld({ terrain: true, structures: false, debris: false, user: true });
      const wrote = m.setRecord('test:arena:assisted', 5);
      const rec = m.record('test:arena:assisted');
      return { ...a0, after: cur.assisted, wrote, rec };
    });
    console.log('assisted', JSON.stringify(as));
    H.assert(as.scored === true && as.assisted === false, 'pve is a scored mode');
    H.assert(as.layout === 'village', 'pve runs on the village');
    H.assert(as.after === true && as.wrote === false && as.rec === null, 'a user reset marks the run assisted and records nothing');

    // ------------------------------------------------------------------ village <-> arena switching (no leaks)
    const sw = await t.eval(() => {
      const G = window.__game, g = G.game, m = g.modes, W = g.worldgen;
      const out = {};
      m.start('sandbox', { map: 'village' }); G.step(3);
      out.v1 = { ...window.__ar.info(), ms: W.stats.buildMs };
      m.start('sandbox', { map: 'arena' }); G.step(3);
      out.a = { ...window.__ar.info(), ms: W.stats.buildMs, setting: g.settings.sandboxMap, y: g.player.position.y };
      m.start('sandbox', { map: 'village' }); G.step(3);
      out.v2 = { ...window.__ar.info(), ms: W.stats.buildMs };
      // debug entry
      out.dbg = G.worldgen.setLayout('arena'); G.step(3);
      out.dbgLayout = G.worldgen.layout; out.dbgY = g.player.position.y;
      out.dbgBack = G.worldgen.setLayout('village'); G.step(3);
      out.v3 = window.__ar.info();
      return out;
    });
    console.log('switch', JSON.stringify({ v1: [sw.v1.layout, sw.v1.n, sw.v1.h, sw.v1.bodies, Math.round(sw.v1.ms)], a: [sw.a.layout, sw.a.n, sw.a.bodies, Math.round(sw.a.ms), sw.a.setting, +sw.a.y.toFixed(2)], v2: [sw.v2.layout, sw.v2.n, sw.v2.h, sw.v2.bodies], dbg: [sw.dbg, sw.dbgLayout, +sw.dbgY.toFixed(2), sw.dbgBack], v3: [sw.v3.n, sw.v3.bodies] }));
    H.assert(sw.v1.layout === 'village' && sw.v2.layout === 'village', 'switched to the village');
    H.assert(sw.a.layout === 'arena' && sw.a.n === first.n && sw.a.setting === 'arena' && Math.abs(sw.a.y - 6) < 0.2, 'switched to the arena (player on the floor, setting stored)');
    H.assert(sw.v2.n === sw.v1.n && sw.v2.h === sw.v1.h, 'village -> arena -> village: the same village');
    H.assert(sw.v2.bodies === sw.v1.bodies && sw.v3.bodies === sw.v1.bodies, `no leaked bodies (${sw.v1.bodies} / ${sw.v2.bodies} / ${sw.v3.bodies})`);
    H.assert(sw.a.ms <= Math.max(1.5 * sw.v1.ms, 60), `arena build ${Math.round(sw.a.ms)} ms <= 1.5 x village ${Math.round(sw.v1.ms)} ms`);
    H.assert(sw.dbg === true && sw.dbgLayout === 'arena' && Math.abs(sw.dbgY - 6) < 0.2 && sw.dbgBack === true, '__game.worldgen.setLayout switches maps');
    await t.step(10);
    H.assert(await errs('switching') === 0, 'no errors while switching maps');
  } finally {
    await t.close();
  }
});
