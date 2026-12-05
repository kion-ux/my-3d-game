const H = require('./lib/harness.cjs');
H.run('actors-rubble', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(30);
    const r = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE; g.player.invulnerable = true;
      const base = g.player.position.clone();
      const at = (dx, dz) => { const p = new T.Vector3(base.x + dx, 0, base.z + dz); p.y = g.terrain.heightAt(p.x, p.z); return p; };
      const a = g.actors.spawn('golem', at(0, -6), { instant: true }); G.step(3);
      g.worldFX.damage(a, 999, 'blast', g.player, a.center, null); G.step(60, 1 / 36);
      const b = g.actors.spawn('golem', at(0, -10), { instant: true, yaw: Math.PI });
      const log = []; g.events.on('damage', (e) => { if (e.target === b) log.push([e.type, +e.amount.toFixed(1), e.source ? e.source.kind || 'src' : null]); });
      G.step(200, 1 / 36);
      return { hp: b.hp, max: b.maxHp, d: b.position.distanceTo(g.player.position), log: log.slice(0, 12), n: log.length };
    });
    console.log(JSON.stringify(r));
  } finally { await t.close(); }
});
