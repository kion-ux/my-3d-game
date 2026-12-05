// Actors subsystem test: spawn / AI / damage / shatter / cut for every creature type + perf + screenshots.
// Usage: node tests/actors.cjs [quick]   (quick = boot + golem checks only)
const H = require('./lib/harness.cjs');
const QUICK = process.argv.includes('quick');
const ONLY = (process.argv.find((a) => a.startsWith('only=')) || '').slice(5);

H.run('actors', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(30);
    const info = await t.eval(() => {
      const g = window.__game.game;
      return { stub: !g.actors || !!g.actors.__null || !g.actors.registerType, types: g.actors?.types ? [...g.actors.types.keys()] : [], pieces: !!g.pieces?.spawnConvex, proj: !!g.projectiles?.spawn && !g.projectiles.__null };
    });
    console.log('info', JSON.stringify(info));
    H.assert(!info.stub, 'actors system loaded');
    // flat open ground near the player; everything is spawned relative to it
    await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.player.invulnerable = true;
      window.A = {
        base: new T.Vector3(g.player.position.x, 0, g.player.position.z),
        at(dx, dz) { const p = new T.Vector3(this.base.x + dx, 0, this.base.z + dz); p.y = g.terrain.heightAt(p.x, p.z); return p; },
        spawn(type, dx, dz, o = {}) { return g.actors.spawn(type, this.at(dx, dz), { yaw: 0, instant: true, ...o }); },
        clear() { g.actors.clear(); g.pieces?.clearAll?.(); g.projectiles?.clear?.(); },
        look(dx, dy, dz, dist = 5, h = 1.4) {
          // place the player so that the camera looks at base+(dx,dy,dz) from `dist` metres (from +Z side)
          const p = this.at(dx, dz + dist); G.teleport(p.x, p.y, p.z, 0); G.look(0, Math.atan2(dy - h, dist) * 0.9);
        },
      };
    });
    const shot = async (name) => { await t.step(2); await t.shot(`actors-${name}`); };
    const errs = async (where) => { const e = await t.errors(); if (e.length) console.log('errors', where, e.slice(0, 5)); H.assert(e.length === 0, `no runtime errors (${where})`); };

    // ---------------------------------------------------------------- golem: walk + punch
    if (!ONLY || ONLY === 'golem') {
      await t.eval(() => { A.clear(); const g = window.__game.game; g.player.invulnerable = false; g.player.hp = 100; A.look(0, 1, -4, 4); window.G1 = A.spawn('golem', 0, -9, { yaw: Math.PI }); });
      const d0 = await t.eval(() => G1.position.distanceTo(window.__game.game.player.position));
      await t.step(72 * 5);
      const r = await t.eval(() => ({ d: G1.position.distanceTo(window.__game.game.player.position), hp: window.__game.game.player.hp, state: G1.state, alive: G1.alive }));
      console.log('golem walk', d0.toFixed(1), '->', r.d.toFixed(1), 'player hp', r.hp.toFixed(0));
      H.assert(r.d < d0 - 3, 'golem walked toward the player');
      await t.step(72 * 3);
      const hp = await t.eval(() => window.__game.game.player.hp);
      H.assert(hp < 100, 'golem punched the player');
      await shot('golem-attack');
      // portrait
      await t.eval(() => { A.clear(); const g = window.__game.game; g.player.invulnerable = true; g.player.hp = 100; A.look(0, 1.0, -3.2, 3.2); A.spawn('golem', -0.9, -3.2, { yaw: 0.5, team: 'dummy' }); A.spawn('guardian', 1.0, -3.4, { yaw: -0.4 }); });
      await t.step(40);
      await shot('golem');
      // kill -> dynamic pieces
      const k = await t.eval(() => {
        A.clear(); const g = window.__game.game; const a = A.spawn('golem', 0, -5); window.__game.step(5);
        const before = g.pieces.stats().dynamic; let kills = 0; g.events.on('kill', (e) => { if (e.target === a) kills++; });
        g.worldFX.damage(a, 999, 'blast', g.player, a.center, null); window.__game.step(3);
        return { alive: a.alive, dyn: g.pieces.stats().dynamic - before, kills, listed: g.actors.list.includes(a) };
      });
      console.log('golem kill', JSON.stringify(k));
      H.assert(!k.alive && k.kills === 1, 'golem died with one kill event');
      if (info.pieces) H.assert(k.dyn >= 10, 'golem chunks became dynamic pieces');
      await t.step(60);
      await shot('golem-rubble');
      H.assert(await t.eval(() => window.__game.game.actors.list.length === 0), 'dead golem removed from the list');
      // cut -> split along the plane
      const c = await t.eval(() => {
        A.clear(); const G = window.__game, g = G.game, T = G.THREE; const a = A.spawn('golem', 0, -5); G.step(5);
        const before = g.pieces.stats().total;
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.2, 1, 0).normalize(), a.center);
        g.worldFX.cut(plane, a.center, 3, { owner: g.player, damage: 45, trenchDepth: 0 }); G.step(3);
        return { alive: a.alive, pieces: g.pieces.stats().total - before };
      });
      console.log('golem cut', JSON.stringify(c));
      H.assert(!c.alive, 'cut killed the golem');
      if (info.pieces) H.assert(c.pieces >= 14, 'cut golem split into more pieces than chunks crossing');
      await t.step(50);
      await shot('golem-cut');
      await errs('golem');
    }
    if (QUICK) return;
    // EXTRA_TESTS
    await errs('end');
  } finally { await t.close(); }
});
