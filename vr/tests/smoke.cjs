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
  } finally { await t.close(); }
});
