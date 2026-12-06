// World generator browser test: deterministic village (same seed -> same pieces, other seed -> other world),
// static piece counts per quality tier, spawn points, screenshots (tests/shots/worldgen-*.png: look at them),
// cut a house + blow up the tower -> reset() restores everything without leaking bodies, spawnBlueprint for
// every sandbox name, rebuildNear, frame ms + draw calls with the full village.
// Run: timeout 600 nice -n 10 node tests/worldgen.cjs        (QUALITY=low|quest|high picks the renderer tier)
const H = require('./lib/harness.cjs');
const path = require('path');

// low: +~60 pieces since the collidable scatter (trees, pines, boulders, bushes) is identical on every tier (online cover)
const BUDGET = { low: 1300, quest: 2200, high: 3500 };

H.run('worldgen', async () => {
  const t = await H.start({ query: `test${process.env.QUALITY ? '&quality=' + process.env.QUALITY : ''}` });
  // screenshots are diagnostics: long timeout (software GL), never fail the test on a timeout
  const shot = async (name) => {
    try { await t.page.screenshot({ path: path.join(H.SHOTS, `worldgen-${name}.png`), timeout: 90000 }); } catch (e) { console.log(`WARN screenshot ${name}: ${e.message.split('\n')[0]}`); }
  };
  let seen = 0;
  const errs = async (stage) => { const e = await t.errors(); if (e.length > seen) console.log(`ERRORS during ${stage}:`, e.slice(seen, seen + 3)); seen = e.length; };
  try {
    require('fs').mkdirSync(H.SHOTS, { recursive: true });
    await t.eval(() => { for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none'; });
    await t.step(5);
    const have = await t.eval(() => {
      const g = window.__game.game, W = g.worldgen, P = g.pieces;
      return { wg: !!(W && !W.__null && W.build), pieces: !!(P && !P.__null && P.spawnBox), fx: !!(g.worldFX && !g.worldFX.__null && g.worldFX.cut && g.worldFX.explode), tier: g.qualityName, seed: g.seed };
    });
    console.log('systems', JSON.stringify(have));
    if (!have.wg) { console.log('SKIP: worldgen not available'); return; }

    // page helpers
    await t.eval(() => {
      const G = window.__game, g = G.game;
      window.__wg = {
        /** FNV hash of every static piece position (mm) + count. */
        hash() {
          let h = 2166136261 >>> 0, n = 0;
          for (const p of g.pieces.list) {
            if (!p.alive || !p.static) continue;
            n++;
            for (const v of [p.position.x, p.position.y, p.position.z]) { h ^= Math.round(v * 1000) & 0xffff; h = Math.imul(h, 16777619) >>> 0; }
          }
          return { h, n };
        },
        info() {
          const W = g.worldgen, s = W.stats;
          const by = Object.entries(s.byName).map(([k, v]) => `${k}:${v.n}/${v.pieces}`).join(' ');
          return { tier: g.qualityName, pieces: s.pieces, hulls: s.hulls, loose: s.loose, buildMs: Math.round(s.buildMs), by, stat: g.pieces.stats?.(), bodies: g.physics.stats().bodies, ...this.hash() };
        },
      };
    });

    // ---------------------------------------------------------------- first build (done by Game.init)
    const first = await t.eval(() => window.__wg.info());
    console.log('built', JSON.stringify(first));
    if (!have.pieces) console.log('SKIP piece checks: pieces system not available');
    else {
      H.assert(first.pieces > 500, 'village spawned');
      H.assert(first.loose === 0, `no unsupported pieces (${first.loose})`);
      H.assert(first.n === first.pieces, 'every blueprint piece is a live static piece');
      H.assert(first.pieces <= BUDGET[first.tier] * 1.02, `piece budget ${first.tier}: ${first.pieces}`);
    }

    // ---------------------------------------------------------------- screenshots + frame cost (full village)
    const views = await t.eval(() => {
      const W = window.__game.game.worldgen, f = (n) => W.instances.find((i) => i.name === n);
      const at = (i) => (i ? [i.x, i.z] : [0, 0]);
      const sp = W.spawnPoints;
      const from = (c, dx, dz) => ({ x: c[0] + dx, z: c[1] + dz, tx: c[0], tz: c[1] });
      return {
        title: { x: sp.title.x, z: sp.title.z, yaw: sp.title.yaw, pitch: 0.02 },
        plaza: { x: sp.player.x, z: sp.player.z, yaw: sp.player.yaw, pitch: 0.06 },
        bridge: { ...from(at(f('bridge')), -9, 10), pitch: -0.08 },
        ridge: { x: -13, z: 9, tx: -60, tz: -34, pitch: 0.12 },
        ruins: { ...from(at(f('ruins')), -12, 9), pitch: 0.05 },
        mill: { ...from(at(f('windmill')), -3, 16), pitch: 0.2 },
        coast: { x: 20, z: 40, tx: 40, tz: 70, pitch: -0.05 },
      };
    });
    const perf = {};
    for (const [name, v] of Object.entries(views)) {
      perf[name] = await t.eval((v) => {
        const G = window.__game, g = G.game;
        const yaw = v.yaw ?? Math.atan2(v.x - v.tx, v.z - v.tz);
        g.rig.dolly.rotation.y = 0;                          // flat camera: the yaw lives in rig.flat only
        G.teleport(v.x, g.terrain.heightAt(v.x, v.z), v.z);
        G.look(yaw, v.pitch || 0);
        g.renderer.info.autoReset = true;
        G.step(4);
        let fm = 0, pm = 0, n = 0;
        for (let i = 0; i < 20; i++) { G.step(1); fm += g.frameMs; pm += g.physics.lastStepMs || 0; n++; }
        const r = g.renderer.info.render;
        return { frameMs: +(fm / n).toFixed(2), physicsMs: +(pm / n).toFixed(2), calls: r.calls, tris: r.triangles };
      }, v);
      await shot(name);
    }
    console.log('views', JSON.stringify(perf));
    await errs('views');
    // bird's-eye overview with a free camera (not the player rig), read back from the canvas
    const over = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      G.teleport(0, g.terrain.heightAt(0, 4), 4); G.step(2);
      const cam = g.camera.clone();
      cam.position.set(70, 62, 88); cam.lookAt(new T.Vector3(0, 0, -6)); cam.updateMatrixWorld(true);
      try { g.renderer.render(g.scene, cam); return g.renderer.domElement.toDataURL('image/jpeg', 0.88); } catch (e) { return null; }
    });
    if (over) require('fs').writeFileSync(path.join(H.SHOTS, 'worldgen-overview.jpg'), Buffer.from(over.split(',')[1], 'base64'));

    // ---------------------------------------------------------------- spawn points
    const sp = await t.eval(() => {
      const g = window.__game.game, W = g.worldgen, t = g.terrain, s = W.spawnPoints;
      const ok = (p) => p && Number.isFinite(p.yaw) && Math.abs(p.y - t.heightAt(p.x, p.z)) < 0.05 && p.y > t.waterLevel + 0.3;
      const all = [s.player, ...s.duel, ...s.pveEnemy, ...s.online, s.title];
      return {
        duelDist: s.duel[0].distanceTo(s.duel[1]), pve: s.pveEnemy.length, online: s.online.length, bad: all.filter((p) => !ok(p)).length,
        arena: W.arenaCenter.toArray().map((v) => +v.toFixed(2)), title: [W.titleView.pos.x, W.titleView.pos.y, W.titleView.pos.z, W.titleView.yaw].map((v) => +v.toFixed(2)),
        names: W.blueprintNames,
      };
    });
    console.log('spawn points', JSON.stringify(sp));
    H.assert(Math.abs(sp.duelDist - 20) < 3, 'duel points ~20 m apart');
    H.assert(sp.pve >= 6 && sp.pve <= 8, '6-8 PvE enemy points');
    H.assert(sp.online === 8, '8 online points');
    H.assert(sp.bad === 0, 'every spawn point is on dry ground');

    if (have.pieces) {
      // -------------------------------------------------------------- destruction, then reset
      if (!have.fx) console.log('SKIP cut / explode: worldFX not available');
      else {
        const hit = await t.eval(() => {
          const G = window.__game, g = G.game, T = G.THREE, W = g.worldgen, P = g.pieces;
          const house = W.instances.find((i) => i.name === 'house'), tower = W.instances.find((i) => i.name === 'tower');
          const c = new T.Vector3(house.x, house.y + 1.7, house.z);
          const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.28, 1, 0.12).normalize(), c);
          const cut = g.worldFX.cut(plane, c, 8, { trenchDepth: 0, pushApart: 2 });
          g.worldFX.explode(new T.Vector3(tower.x + 2.4, tower.y + 1.6, tower.z + 1), { radius: 5, force: 14, damage: 80, crater: 1, fire: 0, vfx: 'fire' });
          // view: between the two
          const ex = tower.x + 9, ez = tower.z + 13, yaw = Math.atan2(ex - tower.x, ez - tower.z);
          g.rig.dolly.rotation.y = 0; G.teleport(ex, g.terrain.heightAt(ex, ez), ez); G.look(yaw, 0.25);
          let peak = 0;
          for (let i = 0; i < 100; i++) { G.step(1); peak = Math.max(peak, P.stats().dynamic); }
          return { cut: Array.isArray(cut) ? cut.length : cut, peakDynamic: peak, stats: P.stats(), bodies: g.physics.stats().bodies };
        });
        console.log('destroyed', JSON.stringify(hit));
        await shot('destroyed');
        await errs('cut + explode');
        H.assert(hit.peakDynamic > 10, 'cut + explosion released pieces');
      }
      const back = await t.eval(() => { const ms = window.__game.game.worldgen.reset(); window.__game.step(3); return { ms: Math.round(ms), ...window.__wg.info() }; });
      console.log('reset', JSON.stringify({ ms: back.ms, pieces: back.pieces, n: back.n, h: back.h, bodies: back.bodies, stat: back.stat }));
      await t.step(30); await errs('reset');
      H.assert(back.n === first.n && back.h === first.h, 'reset restores every static piece at the same place');
      H.assert(back.stat.dynamic === 0, 'no debris after reset');
      H.assert(back.bodies === first.bodies, `no leaked bodies (${first.bodies} -> ${back.bodies})`);

      // -------------------------------------------------------------- sandbox blueprints + local rebuild
      const sb = await t.eval(() => {
        const G = window.__game, g = G.game, T = G.THREE, W = g.worldgen, P = g.pieces;
        const names = ['house', 'tower', 'wall', 'ruins', 'windmill', 'tree', 'pine', 'crates', 'boulder', 'bridge', 'well', 'stall'];
        const out = {};
        names.forEach((n, i) => {
          const a = (i / names.length) * Math.PI * 2, R = n === 'ruins' || n === 'house' || n === 'windmill' || n === 'tower' ? 9 : 5;
          const s = W.spawnBlueprint(n, new T.Vector3(Math.sin(a) * R, 0, 1 + Math.cos(a) * R), a, { seed: 77 + i });
          out[n] = s ? `${s.count}${s.loose ? '!' + s.loose : ''}` : null;
        });
        G.step(30);
        const mid = { stat: P.stats(), extras: W.extras.length };
        // local repair around the plaza removes the sandbox spawns and rebuilds the well
        const redone = W.rebuildNear(new T.Vector3(0, 0, 1), 16);
        G.step(3);
        return { out, mid, redone, after: window.__wg.info() };
      });
      console.log('sandbox', JSON.stringify(sb.out), 'extras', sb.mid.extras, 'static', sb.mid.stat.static, 'dynamic', sb.mid.stat.dynamic, '| rebuildNear', sb.redone, '->', sb.after.n, 'static, bodies', sb.after.bodies);
      await t.step(30); await errs('sandbox + rebuildNear');
      for (const n in sb.out) H.assert(sb.out[n] && parseInt(sb.out[n], 10) > 0, `spawnBlueprint ${n}`);
      H.assert(sb.redone >= 1, 'rebuildNear rebuilt the plaza structures');
      H.assert(sb.after.n === first.n, `rebuildNear leaves the stored village intact (${sb.after.n} vs ${first.n})`);

      // -------------------------------------------------------------- per-tier counts + determinism (rebuilds in place)
      const tiers = await t.eval(async () => {
        const g = window.__game.game, W = g.worldgen, real = g.qualityName, seed = W.seed, out = { tiers: {} };
        for (const q of ['low', 'quest', 'high']) {
          g.qualityName = q;                                  // only the generator's detail level reads this here
          await W.build(seed);
          const i = window.__wg.info();
          out.tiers[q] = { pieces: i.pieces, hulls: i.hulls, loose: i.loose, live: i.n, buildMs: i.buildMs, bodies: i.bodies };
          // collidable scatter (PvP cover) + terrain must not depend on the tier (online peers share only the seed)
          const SC = new Set(['tree', 'pine', 'boulder', 'bush']);
          out.tiers[q].scatter = W.instances.filter((s) => SC.has(s.name) && s.seed !== undefined)
            .map((s) => `${s.name}@${s.x.toFixed(3)},${s.z.toFixed(3)},${s.yaw.toFixed(3)}#${s.seed}`).sort().join('|');
          let th = 0; const hh = g.terrain.h; for (let k = 0; k < hh.length; k++) th = (th * 31 + Math.round(hh[k] * 1000)) | 0;
          out.tiers[q].terrain = th;
        }
        g.qualityName = real;
        await W.build(seed + 1); out.other = window.__wg.hash();
        await W.build(seed); out.same = window.__wg.hash();
        window.__game.step(3);
        out.bodies = g.physics.stats().bodies;
        return out;
      });
      const sc = {}; for (const q in tiers.tiers) { sc[q] = [tiers.tiers[q].scatter, tiers.tiers[q].terrain]; delete tiers.tiers[q].scatter; }
      console.log('tiers', JSON.stringify(tiers.tiers));
      H.assert(sc.low[0] === sc.quest[0] && sc.quest[0] === sc.high[0], 'trees / pines / boulders / bushes identical on every tier');
      H.assert(sc.low[1] === sc.quest[1] && sc.quest[1] === sc.high[1], 'terrain heights identical on every tier');
      console.log('determinism', JSON.stringify({ first: [first.h, first.n], same: tiers.same, other: tiers.other, bodies: tiers.bodies }));
      for (const q in tiers.tiers) {
        const x = tiers.tiers[q];
        H.assert(x.pieces <= BUDGET[q] * 1.02, `piece budget ${q}: ${x.pieces} <= ${BUDGET[q]}`);
        H.assert(x.loose === 0, `no unsupported pieces on ${q}`);
        if (x.live !== x.pieces) console.log(`NOTE ${q}: ${x.pieces - x.live} pieces did not fit this page's renderer tier (${first.tier})`);
      }
      H.assert(tiers.same.h === first.h && tiers.same.n === first.n, 'same seed -> identical world');
      H.assert(tiers.other.h !== first.h, 'different seed -> different world');
      H.assert(tiers.bodies === first.bodies, `rebuilds leak no bodies (${first.bodies} -> ${tiers.bodies})`);
    }

    await t.step(20); await errs('rebuilds');
    H.assert(seen === 0, 'no runtime errors');
  } finally { await t.close(); }
});
