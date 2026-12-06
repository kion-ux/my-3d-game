// Smoke test: game boots, runs frames without errors, player stands on terrain, renders.
const H = require('./lib/harness.cjs');
H.run('smoke', async () => {
  const t = await H.start({ query: 'test' });
  try {
    await t.step(120);
    const s = await t.state();
    console.log(JSON.stringify(s));
    const errs = await t.errors();
    if (errs.length) console.log('errors:', errs);
    H.assert(errs.length === 0, 'no runtime errors');
    H.assert(s.player.alive, 'player alive');
    H.assert(s.player.grounded, 'player grounded');
    H.assert(s.draw.calls > 0, 'something rendered');
    await t.shot('smoke');
    // terrain raised 3 m under the player in one step: the player is lifted back on top, not dropped to killY
    const lift = await t.eval(() => {
      const g = window.__magia, p = g.player, ter = g.terrain;
      ter.raise(p.position.x, p.position.z, 4, 3);
      ter.update?.();
      window.__game.step(30);
      return { alive: p.alive, y: p.position.y, h: ter.heightAt(p.position.x, p.position.z), deaths: p.deaths ?? 0 };
    });
    console.log('terrain lift', JSON.stringify(lift));
    H.assert(lift.alive && lift.y > lift.h - 0.3, 'player recovers onto terrain raised above the capsule');
    // reportError dedupe: a repeating error is stored once
    const dedupe = await t.eval(() => {
      const g = window.__magia, n0 = g.errors.length;
      for (let i = 0; i < 50; i++) g.reportError('smoke.dedupe', new Error('repeat'));
      const n = g.errors.length - n0;
      g.errors.length = n0;
      return n;
    });
    H.assert(dedupe === 1, `repeated errors are deduplicated (${dedupe})`);
  } finally { await t.close(); }
});
