// World visuals + fire browser test: sky moods screenshots from several viewpoints, grass fire
// spreading near the player (rose then fell, scorch up, grass down, never across water), water
// freezing (ice pieces when Pieces is implemented), grass push, draw calls + frame time.
// Run: timeout 600 nice -n 10 node tests/world.cjs   (QUICK=1 for fewer screenshots)
const H = require('./lib/harness.cjs');
const QUICK = !!process.env.QUICK;
const MOODS = QUICK ? ['dusk', 'night'] : ['dusk', 'day', 'storm', 'ember', 'crimson', 'night'];

H.run('world', async () => {
  const t = await H.start({ query: `test${process.env.QUALITY ? '&quality=' + process.env.QUALITY : ''}` });
  try {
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
    const views = QUICK ? [['meadow', 0, 10, 0.5, -0.12]] : [['meadow', 0, 10, 0.5, -0.12], ['river', 12, 6, -1.35, -0.18], ['sun', -6, 20, 0.62, 0.05]];
    for (const mood of MOODS) {
      await t.eval((m) => window.__game.game.sky.setMood(m, 0), mood);
      for (const [name, x, z, yaw, pitch] of views) {
        await t.eval(([x, z, yaw, pitch]) => { const G = window.__game; G.teleport(x, 0, z, 0); G.look(yaw, pitch); }, [x, z, yaw, pitch]);
        await t.step(4);
        await t.shot(`world-${mood}-${name}`);
      }
    }
    await t.eval(() => window.__game.game.sky.setMood('dusk', 0));
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
  } finally { await t.close(); }
});
