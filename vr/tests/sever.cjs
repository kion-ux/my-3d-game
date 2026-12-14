// Dismemberment browser test (src/sever): stand-in humanoid cut in the world -> flesh pieces fall and rest,
// re-cut 5x, small fragments dissolve, live cap, clear() restores physics body counts, the three settings modes,
// a living target loses a limb; chunk mobs lose limbs (golem arm, knight shield arm, both legs -> death).
// Screenshots: tests/shots/sever-*.png (look at them).
// Run: timeout 600 nice -n 10 node tests/sever.cjs
const H = require('./lib/harness.cjs');

H.run('sever', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  const shot = async (name) => {
    try { await t.page.screenshot({ path: require('path').join(H.SHOTS, `${name}.png`), timeout: 90000 }); } catch (e) { console.log(`WARN screenshot ${name}: ${e.message.split('\n')[0]}`); }
  };
  try {
    await t.eval(() => { for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none'; });
    await t.step(20);
    const ok = await t.eval(() => { const S = window.__game.game.sever; return !!(S && S.createStandin && S.flesh); });
    if (!ok) { console.log('SKIP: sever system not available'); return; }

    // ------------------------------------------------------------ setup: clear the area in front of the camera
    const setup = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.actors?.clear?.();
      g.sky?.setMood?.('day', 0);
      const cam = new T.Vector3(), dir = new T.Vector3();
      g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir);
      dir.y = 0; dir.normalize();
      const p = cam.clone().addScaledVector(dir, 2.6);
      p.y = g.terrain.heightAt(p.x, p.z);
      // remove world pieces near the test spot so nothing obstructs the view
      const rm = [];
      g.pieces?.forEachInSphere?.(p, 5, (pc) => rm.push(pc));
      for (const pc of rm) g.pieces.remove(pc);
      window.__sv = { p, dir, yaw: Math.atan2(-dir.x, -dir.z) };
      return { p: p.toArray().map((v) => +v.toFixed(2)), removed: rm.length };
    });
    console.log('setup', JSON.stringify(setup));
    await t.step(5);
    const base = await t.eval(() => window.__game.game.physics.stats());

    // ------------------------------------------------------------ 1. lethal cut of a stand-in (full mode)
    const cut1 = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, S = g.sever, sv = window.__sv;
      g.settings.dismember = 'full';
      const a = S.createStandin(sv.p, sv.yaw);
      a.pose(0.7, 1);
      sv.a = a;
      const n = new T.Vector3(0.35, 1, 0.2).normalize();
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(n, sv.p.clone().add(new T.Vector3(0, 1.0, 0)));
      const t0 = performance.now();
      const pieces = S.cutAvatar(a, plane, { vel: new T.Vector3(0, 0, 0) });
      const ms = performance.now() - t0;
      const baked = a.bake();
      return { pieces: pieces.length, ms: +ms.toFixed(2), sliceMs: +S.lastMs.toFixed(2), tris: baked.indices.length / 3, hidden: !a.root.visible };
    });
    console.log('cut1', JSON.stringify(cut1));
    H.assert(cut1.pieces >= 2, 'waist cut gives >= 2 pieces');
    H.assert(cut1.hidden, 'avatar hidden after cutAvatar');
    await t.step(3);
    await shot('sever-1-cut');
    await t.step(240);
    const rest1 = await t.eval(() => {
      const g = window.__game.game, F = g.sever.flesh;
      let minAbove = Infinity, maxSpeed = 0, maxDist = 0;
      const info = F.list.map((p) => [p.volume.toFixed(4), p.position.y.toFixed(2), g.terrain.heightAt(p.position.x, p.position.z).toFixed(2), p.position.distanceTo(window.__sv.p).toFixed(2)].join('/'));
      for (const p of F.list) {
        const h = g.terrain.heightAt(p.position.x, p.position.z);
        minAbove = Math.min(minAbove, p.position.y - h);
        const v = p.body.linvel(); maxSpeed = Math.max(maxSpeed, Math.hypot(v.x, v.y, v.z));
        maxDist = Math.max(maxDist, p.position.distanceTo(window.__sv.p));
      }
      return { info, n: F.list.length, minAbove: +minAbove.toFixed(3), maxSpeed: +maxSpeed.toFixed(3), maxDist: +maxDist.toFixed(2) };
    });
    console.log('rest1', JSON.stringify(rest1));
    H.assert(rest1.minAbove > -0.05, 'no piece below the ground (tunnelling)');
    H.assert(rest1.maxSpeed < 0.5, 'pieces come to rest');
    H.assert(rest1.maxDist < 4, 'no explosion (pieces stay near)');
    await shot('sever-2-rest');

    // ------------------------------------------------------------ 2. re-cut 5x through the pile
    const recut = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, S = g.sever, F = S.flesh;
      const counts = [F.liveCount()], ms = [];
      const c = new T.Vector3();
      for (let k = 0; k < 5; k++) {
        c.set(0, 0, 0); for (const p of F.list) c.add(p.position); c.multiplyScalar(1 / Math.max(1, F.list.length));
        const n = new T.Vector3(Math.sin(k * 2.1), 0.3 * Math.cos(k), Math.cos(k * 2.1)).normalize();
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(n, c);
        const t0 = performance.now();
        const cut = S.cutAt(plane, c, 2.0, {});
        ms.push(+(performance.now() - t0).toFixed(2));
        G.step(30);
        counts.push(F.liveCount());
      }
      return { counts, ms, dissolved: F.dissolved };
    });
    console.log('recut', JSON.stringify(recut));
    H.assert(recut.counts[recut.counts.length - 1] > recut.counts[0], 're-cuts grow the piece count');
    await t.step(60);
    await shot('sever-3-recut');

    // ------------------------------------------------------------ 3. cap: many cuts never exceed ~28 live pieces
    const cap = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, S = g.sever, sv = window.__sv;
      let maxLive = 0;
      for (let i = 0; i < 4; i++) {
        const a = S.createStandin(sv.p.clone().add(new T.Vector3(i - 1.5, 0, -1)), sv.yaw);
        for (const y of [0.5, 1.0, 1.4]) {
          const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.2 * i, 1, 0.1).normalize(), sv.p.clone().setY(sv.p.y + y));
          if (a.root.visible) S.cutAvatar(a, plane, {}); else S.cutAt(plane, sv.p.clone().setY(sv.p.y + y), 4, {});
          maxLive = Math.max(maxLive, S.flesh.liveCount());
          G.step(4);
        }
        a.dispose();
      }
      const st = S.stats();
      g.renderer.info.autoReset = true;
      return { maxLive, st, capMax: S.flesh.maxLive };
    });
    console.log('cap', JSON.stringify(cap));
    // the cap follows the gore level (goreCaps fleshMax: 28 at magic, 40 at standard, gore G4)
    H.assert(cap.maxLive <= cap.capMax && cap.capMax <= 64, `live pieces capped at ${cap.capMax} (${cap.maxLive})`);
    await t.step(40);
    // draw calls / physics with a full set of pieces
    const perf = await t.eval(() => {
      const G = window.__game, g = G.game, S = g.sever;
      g.render(); const callsWith = g.renderer.info.render.calls;
      S.flesh.root.visible = false; g.render(); const callsWithout = g.renderer.info.render.calls; S.flesh.root.visible = true;
      // wake everything and time the physics step
      for (const p of S.flesh.list) p.body?.wakeUp();
      let stepMs = 0; for (let i = 0; i < 20; i++) { G.step(1); stepMs += g.physics.lastStepMs; }
      return { live: S.flesh.liveCount(), fleshDrawCalls: callsWith - callsWithout, statsDC: S.stats().drawCalls, physStepMs: +(stepMs / 20).toFixed(3), tris: S.stats().tris };
    });
    console.log('perf', JSON.stringify(perf));
    await shot('sever-4-many');

    // ------------------------------------------------------------ 3b. empty material batches stop drawing
    const empties = await t.eval(() => {
      const F = window.__game.game.sever.flesh;
      for (const p of F.list.slice()) F.remove(p, false);
      let visibleEmpty = 0, n = 0;
      for (const b of F.batches.values()) { n++; if (b.count === 0 && b.bm.visible) visibleEmpty++; }
      return { n, visibleEmpty, capVisible: F.capBatch.bm.visible, pieces: F.list.length, counts: [...F.batches.values()].map((b) => b.count + ':' + b.bm.visible), errors: window.__game.game.errors.slice(0, 5) };
    });
    console.log('empties', JSON.stringify(empties));
    H.assert(empties.pieces === 0 && empties.visibleEmpty === 0, 'emptied flesh batches are hidden');
    H.assert(empties.capVisible, 'cap batch (seed) stays visible');

    // ------------------------------------------------------------ 4. clear() returns physics bodies to baseline
    const cleared = await t.eval(() => { const g = window.__game.game; g.sever.clear(); window.__game.step(2); return { st: g.physics.stats(), sv: g.sever.stats() }; });
    console.log('clear', JSON.stringify(cleared), 'base', JSON.stringify(base));
    H.assert(cleared.sv.total === 0, 'no flesh pieces after clear');
    H.assert(cleared.st.bodies <= base.bodies, `bodies back to baseline (${cleared.st.bodies} vs ${base.bodies})`);

    // ------------------------------------------------------------ 5. magic + off modes
    const modes = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, S = g.sever, sv = window.__sv;
      g.settings.dismember = 'magic';
      const a = S.createStandin(sv.p, sv.yaw);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(1, 0.6, 0.3).normalize(), sv.p.clone().setY(sv.p.y + 1.2));
      const pm = S.cutAvatar(a, plane, {});
      const glow = pm.length ? pm[0].glow : -1;
      G.step(30);
      g.settings.dismember = 'off';
      const b = S.createStandin(sv.p.clone().add(new T.Vector3(1.2, 0, 0)), sv.yaw);
      const po = S.cutAvatar(b, plane, {});
      const vis = b.root.visible; b.dispose();
      g.settings.dismember = 'full';
      return { magic: pm.length, glow, off: po.length, offStillVisible: vis };
    });
    console.log('modes', JSON.stringify(modes));
    H.assert(modes.magic >= 2 && modes.glow > 0.5, 'magic mode cuts with glowing caps');
    H.assert(modes.off === 0 && modes.offStillVisible, "'off' spawns nothing");
    await shot('sever-5-magic');
    await t.step(100);
    await shot('sever-6-magic-cooled');
    await t.eval(() => window.__game.game.sever.clear());

    // ------------------------------------------------------------ 6. living humanoid loses a limb (handleCut policy)
    const limb = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, S = g.sever, sv = window.__sv;
      const a = S.createStandin(sv.p, sv.yaw);
      const fake = { alive: true, velocity: new T.Vector3() };
      const b = a.partBounds('forearmL', {});
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.1, 1, 0.05).normalize(), b.center);
      const limbEvents = [];
      const off = g.events.on('actor:limb', (e) => limbEvents.push(e && e.actor === fake ? e.limb + ':' + e.kind : 'other'));
      const r = S.handleCut(fake, a, plane, null, { center: b.center.clone(), radius: 0.3 });
      if (typeof off === 'function') off(); else g.events.off?.('actor:limb');
      // a torso crossing on a living target is NOT severed
      const pb = a.partBounds('neck', {});
      const r2 = S.handleCut(fake, a, new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0), pb.center), null, { center: pb.center.clone(), radius: 0.06 });
      window.__sv.limbAvatar = a;
      return { r, r2, severed: [...a.severed], pieces: S.flesh.liveCount(), visible: a.root.visible, limbEvents };
    });
    console.log('limb', JSON.stringify(limb));
    H.assert(limb.r === 'limb' && limb.severed.includes('forearmL') && limb.severed.includes('handL'), 'forearm severed');
    H.assert(limb.r2 === null, 'torso not severed on a living target');
    H.assert(limb.limbEvents.length === 1 && limb.limbEvents[0] === 'forearmL:arm', `one actor:limb event per severed limb (${limb.limbEvents})`);
    H.assert(limb.pieces >= 1 && limb.visible, 'limb piece spawned, avatar still visible');
    await t.step(4);
    await shot('sever-7-limb');
    await t.step(120);
    await t.eval(() => { window.__sv.limbAvatar.dispose(); window.__game.game.sever.clear(); });

    // ------------------------------------------------------------ 7. synthetic 30k-tri timing in the browser
    const timing = await t.eval(async () => {
      const G = window.__game, T = G.THREE;
      const { sliceMesh } = await import('/src/sever/slice.js');
      const geo = new T.SphereGeometry(0.5, 124, 122);
      const m = { positions: geo.attributes.position.array, normals: geo.attributes.normal.array, uvs: geo.attributes.uv.array, indices: new Uint32Array(geo.index.array) };
      sliceMesh(m, { nx: 0, ny: 1, nz: 0, d: 0 });
      const ts = []; for (let i = 0; i < 7; i++) ts.push(sliceMesh(m, { nx: Math.sin(i), ny: 1, nz: Math.cos(i), d: 0.01 * i }).ms);
      ts.sort((a, b) => a - b);
      return { tris: m.indices.length / 3, median: +ts[3].toFixed(2) };
    });
    console.log('timing30k', JSON.stringify(timing));

    // ------------------------------------------------------------ 8. chunk mobs lose limbs (Part B)
    const mobs = await t.eval(() => {
      const _lp = new window.__game.THREE.Vector3();
      const G = window.__game, g = G.game, T = G.THREE, sv = window.__sv;
      if (!g.actors?.spawn) return { skip: true };
      const out = {};
      const cutLimb = (a, limb) => {
        if (!limb || !a.limbPoint) return 'nolimb';
        const p = a.limbPoint(limb, new T.Vector3());
        if (!p) return 'nopoint';
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.2, 1, 0.1).normalize(), p);
        a.onCut(plane, g.player, { center: p.clone(), radius: 0.2 });
        return 'ok';
      };
      // golem loses an arm and keeps fighting
      const go = g.actors.spawn('golem', sv.p.clone().add(new T.Vector3(0, 0, -2)), { instant: true, team: 'enemy' });
      G.step(10);
      out.golemLimbs = go.limbs ? go.limbs().map((l) => l.name + ':' + l.kind).join(',') : '';
      out.golemCut = go.lostLimbAt ? cutLimb(go, go.lostLimbAt('arm')) : 'no-api';
      G.step(120);
      out.golem = { alive: go.alive, lost: [...(go.lost || [])] };
      // knight loses the shield arm
      const kn = g.actors.spawn('knight', sv.p.clone().add(new T.Vector3(2, 0, -2)), { instant: true, team: 'enemy' });
      G.step(10);
      out.knightCut = kn.lostLimbAt ? cutLimb(kn, kn.lostLimbAt('shield')) : 'no-api';
      G.step(120);
      out.knight = { alive: kn.alive, lost: [...(kn.lost || [])], shieldGone: !kn.shield || !kn.shield.alive };
      // both legs -> dies
      const br = g.actors.spawn('brute', sv.p.clone().add(new T.Vector3(-2, 0, -2)), { instant: true, team: 'enemy' });
      G.step(10);
      if (br.lostLimbAt) { cutLimb(br, br.lostLimbAt('legL')); G.step(5); if (br.alive) cutLimb(br, br.lostLimbAt('legR')); }
      G.step(60);
      out.brute = { alive: br.alive, lost: [...(br.lost || [])] };
      return out;
    });
    console.log('mobs', JSON.stringify(mobs));
    if (!mobs.skip) {
      H.assert(mobs.golem.alive && mobs.golem.lost.some((l) => /^arm/.test(l)), 'golem loses an arm and lives');
      // an arm cut takes that arm only (regression: a joint-sphere test used to drop the legs too and kill the mob)
      H.assert(mobs.golem.lost.length === 1 && !mobs.golem.lost.some((l) => /^leg/.test(l)), `golem arm cut keeps both legs (${mobs.golem.lost})`);
      H.assert(mobs.knight.alive && mobs.knight.lost.length >= 1 && mobs.knight.shieldGone, 'knight loses its shield arm (shield dropped)');
      H.assert(!mobs.knight.lost.some((l) => /^leg/.test(l)), `knight shield-arm cut keeps both legs (${mobs.knight.lost})`);
      H.assert(!mobs.brute.alive, 'both legs lost -> dies');
    }
    await shot('sever-8-mobs');

    const errs = await t.errors();
    if (errs.length) console.log('errors', JSON.stringify(errs).slice(0, 2000));
    H.assert(errs.length === 0, 'no game errors');
  } finally { await t.close(); }
});
