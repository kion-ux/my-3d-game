// End-to-end dismemberment test with the REAL characters (src/char avatars + first-person arms, src/sever,
// Player.onCut, Rival): the local player's arm is cut off and conjured back, a lethal cut slices the local body,
// a rival mage loses an arm while alive and is cut apart when killed, pieces can be cut again, clear() restores
// physics. Screenshots: tests/shots/dismember-*.png (look at them).
// Run: timeout 900 nice -n 10 node tests/dismember.cjs
const H = require('./lib/harness.cjs');

H.run('dismember', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  const shot = async (name) => {
    try { await t.page.screenshot({ path: require('path').join(H.SHOTS, `${name}.png`), timeout: 90000 }); } catch (e) { console.log(`WARN screenshot ${name}: ${e.message.split('\n')[0]}`); }
  };
  try {
    await t.eval(() => { for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none'; });
    await t.step(20);
    const ready = await t.eval(async () => {
      const g = window.__game.game;
      if (!g.sever || g.sever.__null || !g.avatars || g.avatars.__null) return { skip: true };
      let arms = false;
      try { arms = !!(await Promise.race([g.avatars.armsReady, new Promise((r) => setTimeout(() => r(false), 60000))])); } catch (e) { arms = false; }
      try { await g.avatars.preload(); } catch (e) { /* reported below */ }
      g.settings.dismember = 'full';
      g.actors?.clear?.();
      g.player.invulnerable = false;
      // the hidden body for lethal cuts is built ahead of time by Player.update; wait for it to load
      for (let i = 0; i < 200 && !(g.player._corpse && g.player._corpse.loaded); i++) { window.__game.step(2); await new Promise((r) => setTimeout(r, 50)); }
      return { arms, provider: g.arms.providerId || null, presets: g.avatars.presets.length, corpse: !!g.player._corpse?.loaded };
    });
    console.log('ready', JSON.stringify(ready));
    if (ready.skip) { console.log('SKIP: sever or avatars not available'); return; }
    await t.step(10);
    const base = await t.eval(() => window.__game.game.physics.stats());

    // ------------------------------------------------------------ 1. the local player's arm is cut off
    const arm = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, p = g.player;
      const hand = g.rig.hands.right;
      const before = g.sever.stats();
      // a plane across the forearm: normal along the arm (hand -> chest), through a point 12 cm up-arm of the grip
      const n = p.center.clone().sub(hand.pos).normalize();
      const pt = hand.pos.clone().addScaledVector(n, 0.12);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(n, pt);
      const far = p.onCut(plane, null, { center: hand.pos.clone().add(new T.Vector3(40, 0, 0)), radius: 0.3 });   // blade region far away
      const res = p.onCut(plane, null, { center: pt, radius: 0.3 });
      const after = g.sever.stats();
      return { far, res, severed: !!g.arms.severed.right, left: !!g.arms.severed.left, disabled: p.handDisabled.right, piecesBefore: before.pieces ?? before.live ?? 0, piecesAfter: after.pieces ?? after.live ?? 0, stats: after };
    });
    console.log('player arm', JSON.stringify(arm));
    H.assert(arm.far === null, 'a blade region far from the arm does not cut it');
    H.assert(arm.res === 'limb' && arm.severed && !arm.left && arm.disabled > 3, 'the right arm is severed and its hand disabled');
    if (ready.arms) H.assert(arm.piecesAfter > arm.piecesBefore, 'the severed forearm became a flesh piece');
    await t.step(4);
    await shot('dismember-player-arm-0');      // the cut-off hand is a flesh piece that starts falling where the hand was
    await t.step(60);
    await shot('dismember-player-arm');
    const cast = await t.eval(() => {
      const G = window.__game, g = G.game;
      let casts = 0; const on = (e) => { if (!e.remote) casts++; };
      g.events.on('spell:cast', on);
      g.player.infiniteMana = true;
      g.spells.localCaster?.setSpell?.('right', 'lightning'); g.spells.localCaster?.setSpell?.('left', 'lightning');
      G.mouse(0, true); G.step(3); G.mouse(0, false); G.step(3);      // left click = right hand (severed)
      const rightCasts = casts;
      G.mouse(2, true); G.step(3); G.mouse(2, false); G.step(3);      // right click = left hand (intact)
      g.events.off('spell:cast', on);
      return { rightCasts, leftCasts: casts - rightCasts };
    });
    console.log('cast with a severed hand', JSON.stringify(cast));
    H.assert(cast.rightCasts === 0, 'the severed hand cannot cast');
    H.assert(cast.leftCasts >= 1, 'the other hand still casts');
    const regrow = await t.eval(() => { const G = window.__game, g = G.game; G.step(280); return { severed: !!g.arms.severed.right, disabled: g.player.handDisabled.right }; });
    console.log('regrow', JSON.stringify(regrow));
    H.assert(!regrow.severed && regrow.disabled === 0, 'the arm is conjured back after a few seconds');

    // ------------------------------------------------------------ 2. a lethal cut slices the local body
    const body = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, p = g.player;
      const before = g.sever.stats();
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.25, 1, 0.1).normalize(), p.center.clone());
      p.damage(99999, 'cut', null);
      const alive = p.alive;
      const res = p.onCut(plane, null, { center: p.center.clone(), radius: 1.2 });
      const after = g.sever.stats();
      return { alive, res, before: before.pieces ?? before.live ?? 0, after: after.pieces ?? after.live ?? 0, corpseLoaded: !!p._corpse?.loaded, corpseVisible: !!p._corpse?.visible };
    });
    console.log('player body', JSON.stringify(body));
    H.assert(body.alive === false, 'the player died');
    H.assert(body.res === 'body' && body.after >= body.before + 2, 'the local body was sliced into pieces');
    H.assert(!body.corpseVisible, 'the hidden body avatar stays hidden');
    await t.step(30);
    await shot('dismember-player-body');
    const respawn = await t.eval(() => {
      const G = window.__game, g = G.game, p = g.player;
      p.respawn(p.spawnPoint, p.spawnYaw); G.step(5);
      return { alive: p.alive, l: !!g.arms.severed.left, r: !!g.arms.severed.right };
    });
    H.assert(respawn.alive && !respawn.l && !respawn.r, 'respawn restores the player and both arms');

    // ------------------------------------------------------------ 3. a rival mage: arm off while alive, cut apart when killed
    const rivalReady = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.sever.clear?.();
      if (!g.actors.types?.has?.('rival')) return { skip: true };
      const cam = new T.Vector3(), dir = new T.Vector3();
      g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
      const pos = cam.clone().addScaledVector(dir, 3.2); pos.y = g.terrain.heightAt(pos.x, pos.z);
      const rm = []; g.pieces?.forEachInSphere?.(pos, 4, (pc) => rm.push(pc)); for (const pc of rm) g.pieces.remove(pc);
      const r = g.actors.spawn('rival', pos, { team: 'rival', rivalId: 'r3', difficulty: 0.5 });
      r.setPassive?.(true); r.passive = true;
      window.__rv = r;
      for (let i = 0; i < 200 && !(r.avatar && r.avatar.loaded); i++) { G.step(2); await new Promise((res) => setTimeout(res, 50)); }
      G.step(30);
      return { avatar: !!r.avatar, loaded: !!r.avatar?.loaded, parts: r.avatar?.PARTS?.length || 0, hp: r.hp };
    });
    console.log('rival', JSON.stringify(rivalReady));
    if (!rivalReady.skip) {
      H.assert(rivalReady.loaded, 'the rival has a loaded realistic avatar');
      await shot('dismember-rival-before');
      const limb = await t.eval(() => {
        const G = window.__game, g = G.game, T = G.THREE, r = window.__rv, av = r.avatar;
        const names = av.PARTS;
        const part = names.find((n) => /forearm|lower.?arm|arm/i.test(n) && /(^|[^a-z])(l|left)|_l$|L$/i.test(n)) || names.find((n) => /arm/i.test(n));
        const s = new T.Sphere();
        if (!av.partBounds(part, s)) return { part, bounds: false };
        // a blade across the limb: plane normal along the bone (this part -> its child), through the part's middle
        const child = names.find((n) => /forearm/i.test(n) && n.slice(-1) === part.slice(-1)) || names.find((n) => /forearm/i.test(n));
        const s2 = new T.Sphere();
        const n = (child && av.partBounds(child, s2) ? s2.center.clone().sub(s.center) : new T.Vector3(0, -1, 0)).normalize();
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(n, s.center);
        const before = g.sever.stats();
        const res = r.onCut(plane, g.player, { center: s.center.clone(), radius: 0.15 });
        G.step(4);
        const after = g.sever.stats();
        return { part, res, alive: r.alive, lost: r.lost ? [...(r.lost.keys ? r.lost.keys() : Object.keys(r.lost))] : null, severed: av.severed ? [...av.severed] : null,
          before: before.pieces ?? before.live ?? 0, after: after.pieces ?? after.live ?? 0 };
      });
      console.log('rival limb', JSON.stringify(limb));
      H.assert(limb.res === 'limb' && limb.alive && limb.severed && limb.severed.length >= 1, 'a living rival loses the limb the blade crossed');
      H.assert(!limb.severed.some((p) => /thigh|shin|foot|head/i.test(p)), 'a cut across the arm takes only that arm');
      H.assert(limb.after > limb.before, 'the severed limb became a flesh piece');
      await t.step(40);
      await shot('dismember-rival-limb');
      const kill = await t.eval(() => {
        const G = window.__game, g = G.game, T = G.THREE, r = window.__rv;
        const before = g.sever.stats();
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.3, 1, 0).normalize(), r.center.clone());
        r.damage(999999, 'cut', g.player, r.center.clone());
        const alive = r.alive;
        const res = r.onCut(plane, g.player, { center: r.center.clone(), radius: 1.2 });
        G.step(3);
        const mid = g.sever.stats();
        // cut the pieces again (vertical plane), like cutting rubble
        const n2 = g.sever.cutAt(new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(1, 0, 0), r.center.clone()), r.center.clone(), 1.5, { owner: g.player });
        G.step(3);
        const after = g.sever.stats();
        return { alive, res, before: before.pieces ?? before.live ?? 0, mid: mid.pieces ?? mid.live ?? 0, recut: n2, after: after.pieces ?? after.live ?? 0 };
      });
      console.log('rival kill', JSON.stringify(kill));
      H.assert(kill.alive === false && kill.res === 'body' && kill.mid >= kill.before + 2, 'a lethal cut slices the rival into pieces');
      H.assert(kill.recut >= 1 && kill.after > kill.mid, 'body pieces can be cut again');
      await t.step(45);
      await shot('dismember-rival-pieces');
    }

    // ------------------------------------------------------------ 4. settings 'off' and cleanup
    const off = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, p = g.player;
      g.sever.clear?.(); G.step(2);
      g.settings.dismember = 'off';      // legacy writer: game.gore follows (level 'off')
      const level = g.gore?.level;
      const hand = g.rig.hands.left;
      const n = p.center.clone().sub(hand.pos).normalize();
      const res = p.onCut(new T.Plane().setFromNormalAndCoplanarPoint(n, hand.pos.clone().addScaledVector(n, 0.12)), null, { center: hand.pos.clone(), radius: 0.3 });
      const pieces = g.sever.stats().pieces, disabled = p.handDisabled.left, severed = !!g.arms.severed.left;
      g.settings.dismember = 'full';
      p.respawn?.();
      g.actors.clear?.(); g.sever.clear?.(); G.step(20);
      return { level, res, severed, disabled, pieces, physics: g.physics.stats() };
    });
    console.log('off + cleanup', JSON.stringify(off));
    // gore level 'off' is presentation only (D10): the hand is still lost, but no flesh piece is spawned
    H.assert(off.res === 'limb' && off.severed && off.disabled > 3 && off.pieces === 0, "level 'off': the arm is lost (hand disabled) without a flesh piece");
    H.assert(off.physics.bodies <= base.bodies + 2, `physics bodies return to the baseline (${base.bodies} -> ${off.physics.bodies})`);
    const errs = await t.errors();
    if (errs.length) console.log('errors', JSON.stringify(errs).slice(0, 2000));
    H.assert(errs.length === 0, 'no game errors');
  } finally { await t.close(); }
});
