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
    // smooth turn: a full right-stick push must not snap, and must not wipe the hand-velocity history
    const turn = await t.eval(async () => {
      const g = window.__magia, s = g.settings, prevMode = s.turnMode;
      s.turnMode = 'smooth';
      const y0 = g.rig.dolly.rotation.y;
      window.__xrDevice.controllers.right.updateAxes('thumbstick', 1, 0);
      window.__game.step(1);
      const first = Math.abs(g.rig.dolly.rotation.y - y0);
      window.__game.step(20);
      const total = Math.abs(g.rig.dolly.rotation.y - y0);
      const hist = g.rig.hands.right._hasPrev && g.rig.hands.right._histCount > 1;
      window.__xrDevice.controllers.right.updateAxes('thumbstick', 0, 0);
      window.__game.step(5);
      s.turnMode = prevMode;
      return { first, total, hist };
    });
    console.log('smooth turn', JSON.stringify(turn));
    H.assert(turn.first < 0.2, `smooth turn does not snap on a full push (first frame ${turn.first.toFixed(3)} rad)`);
    H.assert(turn.total > 0.2, 'smooth turn rotates the view');
    H.assert(turn.hist, 'smooth turn keeps the hand velocity history');
    // dominant hand 'left' swaps the stick roles; XR knockback is capped for comfort
    const dom = await t.eval(async () => {
      const g = window.__magia, s = g.settings, prev = s.dominant, rig = g.rig;
      s.dominant = 'left';
      window.__xrDevice.controllers.right.updateAxes('thumbstick', 0, -1);
      window.__game.step(2);
      const moveR = rig.move.y, side = rig.moveSide;
      window.__xrDevice.controllers.right.updateAxes('thumbstick', 0, 0);
      window.__xrDevice.controllers.left.updateAxes('thumbstick', 1, 0);
      window.__game.step(1);
      const turnL = rig.turnSmooth || rig.turnSnap, moveL = rig.move.x;
      window.__xrDevice.controllers.left.updateAxes('thumbstick', 0, 0);
      window.__game.step(2);
      s.dominant = prev;
      const p = g.player, ev = { x: p.extVel.x, y: p.extVel.y, z: p.extVel.z };
      p.extVel.set(0, 0, 0);
      p.applyImpulse({ x: 40 * p.mass, y: 30 * p.mass, z: 0 });
      const kb = { h: Math.hypot(p.extVel.x, p.extVel.z), up: p.extVel.y };
      p.extVel.set(ev.x, ev.y, ev.z);
      return { moveR, side, turnL, moveL, kb };
    });
    console.log('dominant', JSON.stringify(dom));
    H.assert(dom.moveR > 0.5 && dom.side === 'right', 'left-handed: right stick moves');
    H.assert(dom.turnL !== 0 && dom.moveL === 0, 'left-handed: left stick turns');
    H.assert(dom.kb.h <= 8.01 && dom.kb.up <= 6.01, `XR knockback capped (${dom.kb.h.toFixed(2)} / ${dom.kb.up.toFixed(2)})`);
    // frame-rate guard: both steps apply in a live session (foveation, terrain light tier compiles and renders)
    const pg = await t.eval(() => {
      const g = window.__magia, G = window.__game;
      const l1 = g.perfGuard.step(50), l2 = g.perfGuard.step(50);
      G.step(3);
      return { l1, l2, tier: g.terrain.material.defines.TERRAIN_TIER, key: g.terrain.material.customProgramCacheKey() };
    });
    console.log('perf guard', JSON.stringify(pg));
    H.assert(pg.l1 === 1 && pg.l2 === 2 && pg.tier === 0 && pg.key === 'terrain-look-v4-0', 'perf guard steps apply in XR');
    // the XR visibility freeze is a separate flag from the UI pause and is cleared when the session ends
    const vis = await t.eval(async () => {
      const g = window.__magia;
      g.xrHidden = true;
      const paused = g.time.paused;
      await g.renderer.xr.getSession().end();
      await new Promise((r) => setTimeout(r, 100));
      return { hidden: g.xrHidden, paused };
    });
    H.assert(!vis.paused, 'XR visibility does not write time.paused');
    H.assert(!vis.hidden, 'xrHidden is cleared when the session ends');
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    await t.shot('xr-smoke');
  } finally { await t.close(); }
});
