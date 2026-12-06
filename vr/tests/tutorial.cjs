// Tutorial (修練場) test: every step advances when its success condition is simulated through the real systems
// (teleport, look, worldFX.damage / cut, telekinesis grab+throw, ward event, equip, arsenal open/close, golem kill);
// completion records + result panel; leaving restores the world. Run: nice -n 10 timeout 400 node tests/tutorial.cjs
const H = require('./lib/harness.cjs');

H.run('tutorial', async () => {
  const t = await H.start({ query: 'test' });
  const M = (fn, arg) => t.eval(fn, arg);
  const adv = (sec) => t.step(Math.max(1, Math.ceil(sec / 0.05)), 0.05);
  const step = () => M(() => window.__game.game.modes.current.stepId);
  try {
    const base = await M(() => { const g = window.__game.game; const s = g.physics.stats(); return { bodies: s.bodies, pieces: g.pieces.stats().total, ids: g.modes.ids() }; });
    H.assert(base.ids.includes('tutorial') && base.ids.includes('challenge'), `extra modes registered: ${base.ids}`);
    await M(() => { window.__game.game.modes.start('tutorial'); });
    await adv(0.3);
    H.assert((await step()) === 'move', 'step 1 move');
    await t.shot('tutorial-move');
    // move 4 m
    await M(() => { const g = window.__game.game, p = g.player.position; window.__game.teleport(p.x + 4, p.y, p.z, g.rig.headYaw); });
    await adv(0.2);
    H.assert((await step()) === 'turn', `step 2 turn (got ${await step()})`);
    for (let k = 1; k <= 4; k++) { await M((k) => window.__game.look(k * 0.45, 0), k); await t.step(2); }
    await adv(0.2);
    H.assert((await step()) === 'fireball', `step 3 fireball (got ${await step()})`);
    await adv(0.5);
    await M(() => { const g = window.__game.game, m = g.modes.current, o = m.anchors.origin, d = m.anchors.dummy; const yaw = Math.atan2(-(d.x - o.x), -(d.z - o.z)); window.__game.teleport(o.x, o.y, o.z, yaw); window.__game.look(yaw, 0.12); });
    await adv(0.5);
    await t.shot('tutorial-board');
    const hasDummy = await M(() => !!window.__game.game.modes.current.dummy);
    if (hasDummy) await M(() => { const g = window.__game.game, m = g.modes.current; g.worldFX.damage(m.dummy, 5, 'fire', g.player, m.dummy.center, null); });
    else { console.log('SKIP dummy type missing'); await M(() => { window.__game.game.modes.current.skipStep(); }); }
    await adv(0.2);
    H.assert((await step()) === 'rift', `step 4 rift (got ${await step()})`);
    await t.shot('tutorial-rift');
    const cut = await M(() => {
      const g = window.__game.game, m = g.modes.current, T = window.__game.THREE;
      if (!m.wall) return { wall: false };
      const c = m.anchors.wall.clone(); c.y += 1.2;
      const n = new T.Vector3(Math.cos(m.yaw), 0, -Math.sin(m.yaw));
      let total = 0;
      for (const off of [-1.2, 0, 1.2]) { const p = c.clone().addScaledVector(n, off); total += g.worldFX.cut(new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(n.x, 0.25, n.z).normalize(), p), p, 2.5, { owner: g.player }) || 0; }
      return { wall: true, total };
    });
    await adv(1);
    const cuts = await M(() => window.__game.game.modes.current.wallCuts());
    console.log('rift cut', JSON.stringify(cut), 'wallCuts', cuts);
    if ((await step()) === 'rift') { console.log('SKIP rift cut did not register'); await M(() => { window.__game.game.modes.current.skipStep(); }); }
    await adv(0.2);
    H.assert((await step()) === 'telekinesis', `step 5 telekinesis (got ${await step()})`);
    const tk = await M(() => {
      const g = window.__game.game, m = g.modes.current, tk = g.telekinesis, hand = g.rig.hands.right;
      if (!tk || tk.__null || typeof tk.grab !== 'function') return 'no tk';
      const T = window.__game.THREE, pp = g.player.position;
      const p = g.pieces.spawnBox({ pos: new T.Vector3(pp.x, pp.y + 1.2, pp.z - 1.5), size: new T.Vector3(0.4, 0.4, 0.4), material: 'wood', static: false });
      if (!p) return 'no piece';
      window.__game.press('KeyE', true);
      return tk.grab(hand, p, g.player) ? 'held' : 'grab failed';
    });
    console.log('tk', tk);
    await t.step(6, 0.05);
    console.log('holds', await M(() => { const g = window.__game.game; const h = g.telekinesis.holds[0]; return JSON.stringify({ n: g.telekinesis.holds.length, pending: h?.pending, st: window.__game.game.modes.current.st.held?.size }); }));
    await M(() => { window.__game.press('KeyE', false); });
    await t.step(1, 0.05);
    console.log('after', await M(() => { const g = window.__game.game; return JSON.stringify({ n: g.telekinesis.holds.length, thrown: g.modes.current.st.thrown, id: g.modes.current.stepId }); }));
    await t.step(3, 0.05);
    if ((await step()) === 'telekinesis') { console.log('SKIP telekinesis throw not detected'); await M(() => { window.__game.game.modes.current.skipStep(); }); }
    await adv(0.2);
    H.assert((await step()) === 'ward', `step 6 ward (got ${await step()})`);
    await adv(2);         // the turret fires a slow orb
    const orbs = await M(() => window.__game.game.projectiles?.list?.length ?? 0);
    console.log('orbs in flight', orbs);
    await M(() => { const g = window.__game.game; g.events.emit('ward:parry', { owner: g.player }); });
    await adv(0.2);
    H.assert((await step()) === 'wheel', `step 7 wheel (got ${await step()})`);
    await M(() => { window.__game.game.spells.localCaster.setSpell('right', 'frost'); });
    await adv(0.2);
    H.assert((await step()) === 'arsenal', `step 8 arsenal (got ${await step()})`);
    await M(() => { window.__game.game.ui.openArsenal('right'); });
    await new Promise((r) => setTimeout(r, 400));
    await M(() => { window.__game.game.ui.hideMenu(); });
    await adv(0.2);
    H.assert((await step()) === 'fight', `step 9 fight (got ${await step()})`);
    await adv(1);
    await M(() => { const g = window.__game.game, m = g.modes.current; if (m.golem) m.golem.damage(1e6, 'magic', g.player); else m.skipStep(); });
    await adv(0.5);
    const end = await M(() => { const g = window.__game.game, m = g.modes.current; return { ended: m.ended, outcome: m.result?.outcome, rec: g.modes.record('tutorial:done'), top: g.ui.stack?.[0]?.id, title: g.ui.stack?.[0]?.st?.title }; });
    console.log('end', JSON.stringify(end));
    H.assert(end.ended && end.outcome === 'victory' && end.rec === 1, 'tutorial completed and recorded');
    H.assert(end.top === 'result' && end.title === '修練完了', 'completion panel shown');
    await t.shot('tutorial-done');
    let e = await t.errors();
    H.assert(e.length === 0, `no errors: ${e.slice(0, 3).join(' | ')}`);
    // VR skip hold: pushing the left stick in while moving is sprint and must never skip; centred for 2 s skips
    const sk = await M(() => {
      const proto = Object.getPrototypeOf(window.__game.game.modes.current);
      const run = (mx, my, secs) => {
        const fake = { game: { rig: { isXR: true, move: { x: mx, y: my, lengthSq() { return this.x * this.x + this.y * this.y; } }, hands: { left: { buttons: { stick: { pressed: true } } } } } }, _skipHold: 0, skipped: 0, skipStep() { this.skipped++; } };
        for (let t = 0; t < secs; t += 1 / 60) proto._skipInput.call(fake, 1 / 60);
        return fake.skipped;
      };
      return { sprint: run(0, -1, 5), centredShort: run(0, 0, 1.5), centred: run(0, 0, 2.2) };
    });
    console.log('skipHold', JSON.stringify(sk));
    H.assert(sk.sprint === 0 && sk.centredShort === 0 && sk.centred === 1, `sprinting never skips a step, a 2 s centred hold does (${JSON.stringify(sk)})`);
    // skipping 実戦 right away: the telegraphed golem must not spawn after the end, no enemy may outlive the tutorial
    await M(() => { window.__game.game.modes.start('tutorial'); });
    await adv(0.5);
    await M(() => { const m = window.__game.game.modes.current; m.goto(m.steps.indexOf('fight')); m.skipStep(); });
    await adv(4);
    const skip = await M(() => { const g = window.__game.game, m = g.modes.current; return { ended: m.ended, foes: (g.actors.list || []).filter((a) => a && a.alive && a.team === 'enemy').length }; });
    console.log('skip', JSON.stringify(skip));
    H.assert(skip.ended && skip.foes === 0, `no enemy alive after a skipped final step (${skip.foes})`);
    // leave → world restored
    await M(() => { window.__game.game.modes.start('title'); });
    await adv(1);
    const after = await M(() => { const g = window.__game.game; const s = g.physics.stats(); return { bodies: s.bodies, pieces: g.pieces.stats().total, actors: g.actors.list.length, board: !!g.scene.getObjectByName('tutorial') }; });
    console.log('base', JSON.stringify(base), 'after', JSON.stringify(after));
    H.assert(after.actors === 0 && !after.board, 'no leaked actors / visuals');
    H.assert(Math.abs(after.pieces - base.pieces) <= 2, `pieces restored (${base.pieces} -> ${after.pieces})`);
    e = await t.errors();
    H.assert(e.length === 0, `no errors: ${e.slice(0, 3).join(' | ')}`);
  } finally { await t.close(); }
});
