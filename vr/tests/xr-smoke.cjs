// XR smoke test via IWER Quest 3 emulation: session starts, controllers connect, stick moves the player.
const H = require('./lib/harness.cjs');
H.run('xr-smoke', async () => {
  const t = await H.start({ query: 'test&emu=1' });
  try {
    await t.eval(async () => {
      const { enterVR } = await import('/src/main.js');
      await enterVR(window.__magia);
    });
    await t.step(30);
    const before = await t.state();
    H.assert(before.xr, 'presenting');
    const conn = await t.eval(() => ({ l: window.__magia.rig.hands.left.connected, r: window.__magia.rig.hands.right.connected }));
    H.assert(conn.l && conn.r, 'both controllers connected');
    await t.eval(() => window.__xrDevice.controllers.left.updateAxes('thumbstick', 0, -1));
    await t.step(72);
    await t.eval(() => window.__xrDevice.controllers.left.updateAxes('thumbstick', 0, 0));
    const after = await t.state();
    const moved = Math.hypot(after.player.pos[0] - before.player.pos[0], after.player.pos[2] - before.player.pos[2]);
    console.log('moved', moved.toFixed(2), 'm');
    H.assert(moved > 1.5, 'left stick moves the player');
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    await t.shot('xr-smoke');
  } finally { await t.close(); }
});
