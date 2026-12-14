// Gore levels end to end (src/gore, design gore.md G1): game.gore exists, settings.gore persists and migrates from the
// legacy settings.dismember, the settings row cycles the 4 levels (最大 asks first), the one-time notice, and what each
// level does to a cut: limb loss is GAMEPLAY at every level (hand disabled, rival limb lost), only the presentation
// changes ('off': no flesh piece; 'magic': glowing caps; 'standard' / 'max': flesh). Later gore packages extend this
// suite (blood, wounds, strikes, corpses). Screenshots: $SHOTS_DIR/gore-*.png (look at them).
// Run: timeout 900 nice -n 10 node tests/gore.cjs
const H = require('./lib/harness.cjs');

H.run('gore', async () => {
  // GORE_ONLY=blood runs only the blood part (G5 / G8) below
  const ONLY = process.env.GORE_ONLY || '';
  // GORE_ONLY=anat runs only the anatomy cross-section part (G4) below
  if (!ONLY || ONLY === 'anat') await anatPart();
  if (ONLY === 'anat') return;
  if (!ONLY || ONLY === 'blood') await bloodPart();
  if (ONLY === 'blood') return;
  let t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(10);
    // ------------------------------------------------------------ 1. system, defaults, caps
    const sys = await t.eval(() => {
      const g = window.__game.game, gr = g.gore;
      if (!gr || gr.__null) return { missing: true };
      return { level: gr.level, cut: gr.cfg.cut, blood: gr.cfg.blood, caps: { ...gr.caps }, tier: g.qualityName, dis: g.settings.dismember,
        modules: Object.keys(gr.modules), stats: { ...gr.stats(), lastCut: null } };
    });
    console.log('system', JSON.stringify(sys));
    H.assert(!sys.missing, 'game.gore is loaded');
    H.assert(sys.level === 'standard' && sys.dis === 'full' && sys.cut === 1 && sys.blood === 1, 'default level standard (legacy mirror full)');
    H.assert(['blood', 'wounds', 'strike', 'creatures', 'report'].every((m) => sys.modules.includes(m)), 'feature modules registered');
    H.assert(sys.caps.fleshMax > 0 && sys.caps.bloodParticles > 0, 'caps for the tier');

    // idle cost of gore.update (no blood yet): <= 0.01 ms
    const idle = await t.eval(() => {
      const gr = window.__game.game.gore;
      for (let i = 0; i < 2000; i++) gr.update(1 / 72);
      const t0 = performance.now();
      for (let i = 0; i < 20000; i++) gr.update(1 / 72);
      return (performance.now() - t0) / 20000;
    });
    console.log('idle update ms', idle);
    H.assert(idle <= 0.01, `gore.update idle ${idle.toFixed(5)} ms <= 0.01`);

    // ------------------------------------------------------------ 2. settings row (flat menu): 4 values, 最大 asks first
    await t.eval(() => { const ui = window.__game.game.ui; ui.open('settings', { modal: true }); });
    await t.step(2); await t.page.waitForTimeout(300);
    const rowShown = await t.eval(() => !!document.querySelector('.mf-panel [data-id="流血・切断表現:標準"]'));
    H.assert(rowShown, 'settings shows the 流血・切断表現 row');
    await t.shot('gore-settings-flat');
    const seen = [];
    for (const [label, want] of [['なし', 'off'], ['魔法（光）', 'magic'], ['標準', 'standard']]) {
      await t.page.click(`.mf-panel [data-id="流血・切断表現:${label}"]`);
      await t.step(1); await t.page.waitForTimeout(80);
      const r = await t.eval(() => { const g = window.__game.game; return { level: g.gore.level, dis: g.settings.dismember, saved: JSON.parse(localStorage.getItem('magia-settings') || '{}').gore,
        note: [...document.querySelectorAll('.mf-panel *')].map((e) => e.childElementCount ? '' : e.textContent).filter((x) => /表示|光になって|断面/.test(x)).join('|') }; });
      seen.push([want, r]);
      H.assert(r.level === want && r.saved === want, `row value ${label} -> level ${want} (persisted)`);
    }
    console.log('row', JSON.stringify(seen));
    H.assert(seen[0][1].dis === 'off' && seen[1][1].dis === 'magic' && seen[2][1].dis === 'full', 'legacy mirror follows');
    // 最大: confirm first; やめる keeps the level, はい applies it
    await t.page.click('.mf-panel [data-id="流血・切断表現:最大"]');
    await t.step(1); await t.page.waitForTimeout(150);
    const ask = await t.eval(() => ({ level: window.__game.game.gore.level, yes: !!document.querySelector('.mf-panel [data-id="goreMaxYes"]') }));
    H.assert(ask.level === 'standard' && ask.yes, '最大 opens the confirm step without changing the level');
    await t.shot('gore-settings-confirm-flat');
    await t.page.click('.mf-panel [data-id="goreMaxNo"]');
    await t.step(1); await t.page.waitForTimeout(80);
    H.assert(await t.eval(() => window.__game.game.gore.level) === 'standard', 'やめる keeps 標準');
    await t.page.click('.mf-panel [data-id="流血・切断表現:最大"]');
    await t.step(1); await t.page.waitForTimeout(80);
    await t.page.click('.mf-panel [data-id="goreMaxYes"]');
    await t.step(1); await t.page.waitForTimeout(80);
    const mx = await t.eval(() => ({ level: window.__game.game.gore.level, saved: JSON.parse(localStorage.getItem('magia-settings') || '{}').gore }));
    H.assert(mx.level === 'max' && mx.saved === 'max', 'はい applies 最大 and persists');
    await t.shot('gore-settings-max-flat');
    await t.eval(() => window.__game.game.ui.hideMenu());

    // ------------------------------------------------------------ 3. what each level does to cuts (gameplay identical)
    const ready = await t.eval(async () => {
      const g = window.__game.game;
      if (!g.sever || g.sever.__null || !g.avatars || g.avatars.__null) return { skip: true };
      try { await Promise.race([g.avatars.armsReady, new Promise((r) => setTimeout(() => r(false), 60000))]); } catch (e) { /* below */ }
      try { await g.avatars.preload(); } catch (e) { /* below */ }
      g.actors?.clear?.();
      g.player.invulnerable = false;
      if (!g.actors.types?.has?.('rival')) { try { const mm = await import('/src/actors/registerBosses.js'); mm.default(g.actors); } catch (e) { /* below */ } }
      return { rival: !!g.actors.types?.has?.('rival') };
    });
    if (ready.skip) throw new Error('sever / avatars not available');
    const perLevel = {};
    for (const lv of ['off', 'magic', 'standard', 'max']) {
      const r = await t.eval(async (lv) => {
        const G = window.__game, g = G.game, T = G.THREE, p = g.player;
        g.gore.setLevel(lv);
        g.sever.clear(); G.step(2);
        // the local player's forearm
        const hand = g.rig.hands.right;
        const n = p.center.clone().sub(hand.pos).normalize();
        const pt = hand.pos.clone().addScaledVector(n, 0.12);
        const res = p.onCut(new T.Plane().setFromNormalAndCoplanarPoint(n, pt), null, { center: pt, radius: 0.3 });
        const out = { res, disabled: +p.handDisabled.right.toFixed(2), severed: !!g.arms.severed.right, pieces: g.sever.stats().pieces };
        p.respawn(); G.step(4); g.sever.clear(); G.step(2);
        // a rival: forearm off while alive, then a lethal body cut
        const cam = new T.Vector3(), dir = new T.Vector3();
        g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
        const pos = cam.clone().addScaledVector(dir, 3.2); pos.y = g.terrain.heightAt(pos.x, pos.z);
        const rm = []; g.pieces?.forEachInSphere?.(pos, 4, (pc) => rm.push(pc)); for (const pc of rm) g.pieces.remove(pc);
        const rv = g.actors.spawn('rival', pos, { team: 'rival', rivalId: 'r3', difficulty: 0.5 });
        rv.setPassive?.(true); rv.passive = true;
        for (let i = 0; i < 200 && !(rv.avatar && rv.avatar.loaded); i++) { G.step(2); await new Promise((res) => setTimeout(res, 50)); }
        G.step(20);
        const av = rv.avatar, s = new T.Sphere(), s2 = new T.Sphere();
        av.partBounds('upperArmL', s); av.partBounds('forearmL', s2);
        const nn = s2.center.clone().sub(s.center).normalize();
        let limbs = 0; const onLimb = (e) => { if (e.actor === rv) limbs++; }; g.events.on('actor:limb', onLimb);
        const rres = rv.onCut(new T.Plane().setFromNormalAndCoplanarPoint(nn, s.center), g.player, { center: s.center.clone(), radius: 0.15 });
        g.events.off?.('actor:limb', onLimb);
        G.step(4);
        out.rival = { res: rres, alive: rv.alive, severed: [...(av.severed || [])], lost: rv.lost ? rv.lost.size ?? Object.keys(rv.lost).length : -1, limbs, pieces: g.sever.stats().pieces };
        window.__goreShotPos = pos;
        // lethal: kill, then cut the body horizontally at the chest
        const before = g.sever.stats().pieces;
        rv.damage(999999, 'cut', g.player, rv.center.clone());
        const kres = rv.alive ? 'alive' : rv.onCut(new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.3, 1, 0).normalize(), rv.center.clone()), g.player, { center: rv.center.clone(), radius: 1.2 });
        G.step(4);
        const st = g.sever.stats();
        out.lethal = { res: kres ?? null, pieces: st.pieces - before, mode: st.mode, glow: g.sever.flesh.list.map((q) => q.capMode)[0] || null };
        return out;
      }, lv);
      perLevel[lv] = r;
      console.log(lv, JSON.stringify(r));
      await t.step(30);
      // look from the side at what is left
      await t.shot(`gore-level-${lv}`);
      await t.eval(() => { const g = window.__game.game; g.actors.clear?.(); g.sever.clear(); window.__game.step(6); });
    }
    for (const lv of ['off', 'magic', 'standard', 'max']) {
      const r = perLevel[lv];
      H.assert(r.res === 'limb' && r.severed && r.disabled > 3.9 && r.disabled <= 4.01, `${lv}: player arm lost, hand disabled 4 s (${r.disabled})`);
      if (ready.rival) {
        H.assert(r.rival.res === 'limb' && r.rival.alive && r.rival.severed.length >= 1 && r.rival.lost >= 1 && r.rival.limbs >= 1, `${lv}: rival loses the arm (gameplay)`);
      }
    }
    H.assert(perLevel.off.pieces === 0 && perLevel.off.rival.pieces === 0, "off: no flesh piece for a lost limb");
    H.assert(perLevel.off.lethal.pieces === 0 && perLevel.off.lethal.res == null, 'off: a lethal cut spawns nothing (the body dissolves)');
    for (const lv of ['magic', 'standard', 'max']) {
      H.assert(perLevel[lv].pieces >= 1, `${lv}: the severed forearm is a piece`);
      H.assert(perLevel[lv].lethal.res === 'body' && perLevel[lv].lethal.pieces >= 2, `${lv}: a lethal cut slices the body`);
    }
    H.assert(perLevel.magic.lethal.mode === 'magic' && perLevel.magic.lethal.glow === 'magic', 'magic: glowing caps');
    H.assert(perLevel.standard.lethal.mode === 'full' && perLevel.max.lethal.mode === 'full', 'standard / max: flesh caps');

    // lowering the level clears; 'off' removes flesh pieces too
    const low = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.gore.setLevel('standard');
      const a = g.sever.createStandin(g.player.position.clone().add(new T.Vector3(0, 0, -2)), 0);
      const pl = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0), a.root.position.clone().setY(a.root.position.y + 1.1));
      const n = g.sever.cutAvatar(a, pl, {}).length;
      g.gore.setLevel('off');
      const left = g.sever.stats().pieces;
      a.dispose?.();
      g.gore.setLevel('standard');
      return { n, left };
    });
    console.log('lowering', JSON.stringify(low));
    H.assert(low.n >= 2 && low.left === 0, "switching to 'off' clears flesh pieces");

    const errs = await t.errors();
    if (errs.length) console.log('errors', JSON.stringify(errs).slice(0, 2000));
    H.assert(errs.length === 0, 'no game errors');
  } finally { await t.close(); }

  // ------------------------------------------------------------ 4. migration of an old save + one-time notice (title)
  t = await H.start({ query: 'test' });
  try {
    await t.eval(() => { localStorage.setItem('magia-settings', JSON.stringify({ dismember: 'magic', volume: 0.5 })); });
    await t.page.reload();
    await t.page.waitForFunction(() => window.__game || window.__bootError, null, { timeout: 90000 });
    await t.step(10);
    const mig = await t.eval(() => { const g = window.__game.game; return { level: g.gore.level, gore: g.settings.gore, dis: g.settings.dismember, seen: g.settings.goreSeen }; });
    console.log('migration', JSON.stringify(mig));
    H.assert(mig.level === 'magic' && mig.gore === 'magic' && mig.dis === 'magic', "old save dismember 'magic' -> gore 'magic'");
    // the notice is skipped in test mode; show it as a player would see it on the first launch
    const first = await t.eval(() => {
      const g = window.__game.game, ui = g.ui;
      g.testMode = false; g.settings.goreSeen = false;
      ui.refresh(true);
      return { id: ui.spec?.id, open: ui.isMenuOpen() };
    });
    await t.step(2); await t.page.waitForTimeout(300);
    H.assert(first.id === 'goreFirst', 'first launch shows the gore notice before the main menu');
    await t.shot('gore-first-run-flat');
    await t.page.click('.mf-panel [data-id="流血・切断表現:標準"]');
    await t.step(1); await t.page.waitForTimeout(80);
    await t.page.click('.mf-panel [data-id="goreDecide"]');
    await t.step(1); await t.page.waitForTimeout(200);
    const after = await t.eval(() => { const g = window.__game.game, ui = g.ui; const r = { id: ui.spec?.id, level: g.gore.level, seen: g.settings.goreSeen, saved: JSON.parse(localStorage.getItem('magia-settings') || '{}') }; g.testMode = true; return r; });
    console.log('first run', JSON.stringify({ ...after, saved: { gore: after.saved.gore, goreSeen: after.saved.goreSeen } }));
    H.assert(after.id === 'main' && after.level === 'standard' && after.seen && after.saved.goreSeen === true && after.saved.gore === 'standard', '決定 applies the choice, saves goreSeen and opens the main menu');
    await t.shot('gore-first-run-after-flat');
    const errs = await t.errors();
    H.assert(errs.length === 0, 'no game errors (title)');
  } finally { await t.close(); }

  // ------------------------------------------------------------ 5. VR: the settings row on the world-space panel
  t = await H.start({ query: 'test&emu=mono' });
  try {
    await t.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
    await t.step(40); await t.page.waitForTimeout(200); await t.step(10);
    const vr = await t.eval(() => {
      const ui = window.__magia.ui;
      ui.open('settings', { modal: true });
      const seg = ui.spec.items.find((it) => it.type === 'segment' && it.label === '流血・切断表現');
      return { xr: window.__magia.rig.isXR, seg: !!seg, opts: seg ? seg.options.map((o) => o.label) : [] };
    });
    await t.step(36); await t.page.waitForTimeout(150);
    console.log('vr', JSON.stringify(vr));
    H.assert(vr.xr && vr.seg && vr.opts.join() === 'なし,魔法（光）,標準,最大', 'VR settings panel has the 4-way gore row');
    await t.shot('gore-settings-xr');
    // choose 最大 through the panel's own callbacks (as a VR pointer click does) -> confirm row on the panel
    const conf = await t.eval(() => {
      const ui = window.__magia.ui;
      ui.spec.items.find((it) => it.type === 'segment' && it.label === '流血・切断表現').onChange('max');
      ui.refresh();
      const row = ui.spec.items.find((it) => it.type === 'row' && it.items.some((b) => b.id === 'goreMaxYes'));
      return { confirm: !!row, level: window.__magia.gore.level };
    });
    await t.step(36); await t.page.waitForTimeout(150);
    await t.shot('gore-settings-confirm-xr');
    H.assert(conf.confirm && conf.level === 'standard', 'VR: 最大 shows the confirm row first');
    const errs = await t.errors();
    H.assert(errs.length === 0, 'no game errors (VR)');
  } finally { await t.close(); }
});

// ================================================================== blood (G5) and body classes (G8)
// A lethal neck cut at standard / max: arterial pulses from the body-side cap for >= 2 s, ground splats near the body,
// a pool >= 0.3 m under the resting body within 10 s; a wall gets splats + drips; a 20 s stress loop at max never goes
// over the caps; mode restart / world reset / clear remove everything; no blood at magic / off; no draw call left when
// nothing is visible; stone / spirit / wood bodies never bleed. Screenshots gore-blood-*.png (spray, pool, wall).
async function bloodPart() {
  const t = await H.start({ query: 'test&mode=sandbox', width: 960, height: 600 });
  try {
    await t.step(10);
    await t.eval(() => window.__game.step(72 * 6, 1 / 72, false));     // let the mode banner fade (screenshots)
    const ready = await t.eval(async () => {
      const g = window.__game.game;
      try { await Promise.race([g.avatars.armsReady, new Promise((r) => setTimeout(() => r(false), 60000))]); } catch (e) { /* below */ }
      try { await g.avatars.preload(); } catch (e) { /* below */ }
      g.actors?.clear?.();
      g.player.invulnerable = true;
      if (!g.actors.types?.has?.('rival')) { try { const mm = await import('/src/actors/registerBosses.js'); mm.default(g.actors); } catch (e) { /* below */ } }
      // helpers kept on window for the later evals
      window.__gb = {
        caps() { const c = g.gore.caps; return { blood: c.bloodParticles, emitters: c.emitters, decals: c.decals, pools: c.pools }; },
        stats() { const s = g.gore.stats(); return { blood: s.blood, emitters: s.emitters, decals: s.decals, pools: s.pools, litres: s.poolLitres || 0 }; },
        pulses: 0,
        clearArea(pos) { const rm = []; g.pieces?.forEachInSphere?.(pos, 5, (pc) => rm.push(pc)); for (const pc of rm) g.pieces.remove(pc); },
      };
      const bl = g.gore.modules.blood, orig = bl._emitSlot.bind(bl);
      bl._emitSlot = (sl, mode, n, amp) => { if (mode === 0) window.__gb.pulses++; return orig(sl, mode, n, amp); };
      return { rival: !!g.actors.types?.has?.('rival'), sever: !!(g.sever && !g.sever.__null) };
    });
    if (!ready.rival || !ready.sever) throw new Error('rival / sever not available');

    // ---- 0 draws while nothing is visible
    const base = await t.eval(() => { const G = window.__game, g = G.game; g.gore.setLevel('standard'); g.gore.clear('all'); G.step(3); return { calls: g.renderer.info.render.calls, decalVisible: !!(g.decals && g.decals.mesh && g.decals.mesh.visible) }; });
    H.assert(!base.decalVisible, 'no decal draw before any blood');

    const perLevel = {};
    for (const lv of ['standard', 'max', 'magic', 'off']) {
      const r = await t.eval(async (lv) => {
        const G = window.__game, g = G.game, T = G.THREE, gb = window.__gb;
        g.gore.setLevel(lv); g.gore.clear('all'); g.actors.clear?.(); G.step(2);
        const bc = g.gore.modules.blood.counters; for (const k of Object.keys(bc)) bc[k] = 0;
        const secs = lv === 'standard' || lv === 'max' ? 10 : 3;
        const cam = new T.Vector3(), dir = new T.Vector3();
        g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
        const side = new T.Vector3(-dir.z, 0, dir.x);
        const pos = cam.clone().addScaledVector(dir, 2.0).addScaledVector(side, 0.6); pos.y = g.terrain.heightAt(pos.x, pos.z);
        gb.clearArea(pos);
        const rv = g.actors.spawn('rival', pos, { team: 'rival', rivalId: 'r3', difficulty: 0.5 });
        rv.setPassive?.(true); rv.passive = true;
        for (let i = 0; i < 200 && !(rv.avatar && rv.avatar.loaded); i++) { G.step(2); await new Promise((res) => setTimeout(res, 50)); }
        G.step(20);
        // a hit first (hit feedback through the body class)
        const hitBefore = g.gore.modules.blood.counters.emitted;
        rv.damage(5, 'cut', g.player, rv.center.clone(), new T.Vector3(1, 0, 0));
        const hitDrops = g.gore.modules.blood.counters.emitted - hitBefore;
        // lethal neck cut
        const s = new T.Sphere(); rv.avatar.partBounds('head', s);
        const neck = s.center.clone(); neck.y -= s.radius * 0.95;
        rv.damage(999999, 'cut', g.player, neck.clone());
        const res = rv.onCut(new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.15, 1, 0.1).normalize(), neck), g.player, { center: neck.clone(), radius: 0.4 });
        const samples = [];
        gb.pulses = 0;
        let maxBlood = 0, shotAt = null;
        for (let f = 0; f < 72 * secs; f++) {
          G.step(1, 1 / 72, f === 96);
          const st = gb.stats();
          maxBlood = Math.max(maxBlood, st.blood);
          if (f % 36 === 0) samples.push([+(f / 72).toFixed(2), st.blood, st.emitters, st.decals, st.pools, +st.litres.toFixed(2)]);
          if (f === 96 && lv === 'standard') { shotAt = f; break; }
        }
        window.__gbState = { pos, lv, samples, maxBlood, res, hitDrops, f0: shotAt };
        return { lv, res, hitDrops, samples, maxBlood, shot: shotAt !== null };
      }, lv);
      if (r.shot) {
        await t.shot('gore-blood-spray');
        // continue the 10 s
        const r2 = await t.eval(() => {
          const G = window.__game, g = G.game, gb = window.__gb, S = window.__gbState;
          for (let f = 97; f < 72 * 10; f++) {
            G.step(1, 1 / 72, f === 72 * 10 - 1);
            const st = gb.stats();
            S.maxBlood = Math.max(S.maxBlood, st.blood);
            if (f % 36 === 0) S.samples.push([+(f / 72).toFixed(2), st.blood, st.emitters, st.decals, st.pools, +st.litres.toFixed(2)]);
          }
          return S;
        });
        Object.assign(r, { samples: r2.samples, maxBlood: r2.maxBlood });
      }
      // results after 10 s
      const fin = await t.eval(() => {
        const G = window.__game, g = G.game, S = window.__gbState, bl = g.gore.modules.blood, D = g.decals, P = bl.pools;
        let near = 0, maxR = 0;
        if (D) for (let i = 0; i < D.n; i++) { const rr = D.rr[i]; const dx = D.px[rr] - S.pos.x, dz = D.pz[rr] - S.pos.z; if (dx * dx + dz * dz < 4 && D.grp[rr] === 0) near++; }
        for (let i = 0; i < P.n; i++) if (P.used[i] && P.vis[i]) maxR = Math.max(maxR, P.r[i]);
        return { pulses: window.__gb.pulses, near, maxR: +maxR.toFixed(3), counters: { ...bl.counters }, decalsVisible: !!(D && D.mesh && D.mesh.visible) };
      });
      Object.assign(r, fin);
      perLevel[lv] = r;
      console.log('blood', lv, JSON.stringify(r));
      if (lv === 'standard') {
        // look down at the pool under the body
        await t.eval(() => { const g = window.__game.game; g.rig.flat.pitch = -0.55; window.__game.step(2); });
        await t.shot('gore-blood-pool');
        await t.eval(() => { const g = window.__game.game; g.rig.flat.pitch = 0; window.__game.step(1); });
      }
    }
    // ---- a living rival loses the forearm: arterial spray from the stump (screenshot gore-blood-stump)
    const stump = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, gb = window.__gb;
      g.gore.setLevel('standard'); g.gore.clear('all'); g.actors.clear?.(); G.step(2);
      const cam = new T.Vector3(), dir = new T.Vector3();
      g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
      const pos = cam.clone().addScaledVector(dir, 1.9); pos.y = g.terrain.heightAt(pos.x, pos.z);
      gb.clearArea(pos);
      const side = new T.Vector3(-dir.z, 0, dir.x);
      const rv = g.actors.spawn('rival', pos, { team: 'rival', rivalId: 'r3', difficulty: 0.5, yaw: Math.atan2(-side.x, -side.z) });
      rv.setPassive?.(true); rv.passive = true;
      for (let i = 0; i < 200 && !(rv.avatar && rv.avatar.loaded); i++) { G.step(2); await new Promise((res) => setTimeout(res, 50)); }
      G.step(20);
      const av = rv.avatar, s = new T.Sphere(), s2 = new T.Sphere();
      av.partBounds('upperArmR', s); av.partBounds('forearmR', s2);
      const nn = s2.center.clone().sub(s.center).normalize();
      gb.pulses = 0;
      const res = rv.onCut(new T.Plane().setFromNormalAndCoplanarPoint(nn, s.center), g.player, { center: s.center.clone(), radius: 0.15 });
      G.step(53, 1 / 72, false); G.step(1);
      return { res, alive: rv.alive, emitters: gb.stats().emitters, pulses: gb.pulses, blood: gb.stats().blood };
    });
    console.log('stump', JSON.stringify(stump));
    await t.shot('gore-blood-stump');
    H.assert(stump.res === 'limb' && stump.alive && stump.emitters >= 1 && stump.pulses >= 1, 'living stump: arterial emitter');

    const sd = perLevel.standard, mx = perLevel.max;
    H.assert(sd.res === 'body', 'standard: lethal neck cut slices the body');
    H.assert(sd.hitDrops > 0, `standard: a hit on a human bleeds (${sd.hitDrops} drops)`);
    H.assert(sd.pulses >= 3, `standard: arterial pulses from the body side (${sd.pulses})`);
    H.assert(sd.samples.some((x) => x[0] >= 2 && x[2] >= 1), 'standard: an emitter still runs at >= 2 s');
    H.assert(sd.near >= 3, `standard: >= 3 blood marks within 2 m of the body (${sd.near})`);
    H.assert(sd.maxR >= 0.3, `standard: a pool reaches r >= 0.3 m within 10 s (${sd.maxR})`);
    H.assert(mx.res === 'body' && mx.maxBlood > 0 && mx.pulses >= 3, 'max: blood on a cut');
    for (const lv of ['magic', 'off']) {
      const r = perLevel[lv];
      H.assert(r.maxBlood === 0 && r.hitDrops === 0 && r.counters.emitted === 0 && r.counters.splats === 0 && !r.decalsVisible, `${lv}: 0 blood particles, 0 blood decals`);
    }

    // ---- wall splats + drips (a static stone wall 1.2 m in front of a bleeding point)
    const wall = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, gb = window.__gb;
      g.gore.setLevel('standard'); g.gore.clear('all'); g.actors.clear?.(); G.step(2);
      const cam = new T.Vector3(), dir = new T.Vector3();
      g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
      const wp = cam.clone().addScaledVector(dir, 3.0); wp.y = g.terrain.heightAt(wp.x, wp.z) + 1.1;
      gb.clearArea(wp);
      const q = new T.Quaternion().setFromUnitVectors(new T.Vector3(0, 0, 1), dir.clone().negate());
      const wallPiece = g.pieces.spawnBox({ pos: wp, quat: q, size: new T.Vector3(2.4, 2.2, 0.3), material: 'stone', static: true });
      G.step(2);
      const src = cam.clone().addScaledVector(dir, 1.7); src.y = wp.y + 0.2;
      for (let i = 0; i < 10; i++) { g.gore.bleedAt(src, dir, 1.2); G.step(3, 1 / 72, false); }
      G.step(30, 1 / 72, false);
      const D = g.decals; let onWall = 0, drips = 0;
      for (let i = 0; i < D.n; i++) { const r = D.rr[i]; if (D.host[r] === wallPiece) { onWall++; if (D._a.C[r * 4] === 5) drips++; } }
      G.step(72 * 3, 1 / 72, false); G.step(1);
      return { wall: !!wallPiece, onWall, drips };
    });
    console.log('wall', JSON.stringify(wall));
    await t.shot('gore-blood-wall');
    H.assert(wall.wall && wall.onWall >= 2 && wall.drips >= 1, `wall: splats (${wall.onWall}) and drips (${wall.drips})`);

    // ---- stress at max: 20 s, bursts every 3rd frame, emitters, splats -> never over the caps
    const stress = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, gb = window.__gb;
      g.gore.setLevel('max');
      const caps = gb.caps(); const worst = { blood: 0, emitters: 0, decals: 0, pools: 0 };
      const p = g.player.position.clone().add(new T.Vector3(0, 1.2, -2));
      let drawMax = 0;
      for (let f = 0; f < 72 * 20; f++) {
        const a = f * 0.37;
        const q = new T.Vector3(p.x + Math.cos(a) * 3, p.y, p.z + Math.sin(a) * 3);
        if (f % 3 === 0) g.gore.bleedAt(q, new T.Vector3(Math.cos(a), 0.3, Math.sin(a)), 1.5);
        if (f % 20 === 0) g.gore.bleedFrom(null, q, new T.Vector3(0, 1, 0), { flow: 0.9 });
        if (f % 30 === 0) g.gore.pool(new T.Vector3(q.x, g.terrain.heightAt(q.x, q.z), q.z), 0.4);
        G.step(1, 1 / 72, f % 120 === 0);
        if (f % 120 === 0) drawMax = Math.max(drawMax, g.renderer.info.render.calls);
        const s = gb.stats();
        for (const k of Object.keys(worst)) worst[k] = Math.max(worst[k], s[k]);
      }
      return { caps, worst, drawMax };
    });
    console.log('stress', JSON.stringify(stress));
    for (const k of ['blood', 'emitters', 'decals', 'pools']) H.assert(stress.worst[k] <= stress.caps[k] && stress.worst[k] > 0, `stress: ${k} ${stress.worst[k]} <= cap ${stress.caps[k]}`);

    // ---- cleanup: mode restart, world reset, explicit clear; then no decal draw
    const clean = await t.eval(() => {
      const G = window.__game, g = G.game, gb = window.__gb;
      const out = {};
      const a = gb.stats(); out.before = a;
      g.modes.restart(); G.step(3);
      out.afterMode = gb.stats();
      g.gore.bleedAt(g.player.position.clone().setY(g.player.position.y + 1.2), null, 2); G.step(40, 1 / 72, false);
      out.refill = gb.stats();
      g.events.emit('world:reset', {}); G.step(2);
      out.afterReset = gb.stats();
      out.decalVisible = !!(g.decals && g.decals.mesh && g.decals.mesh.visible);
      out.bloodParticles = g.particles.bloodCount;
      return out;
    });
    console.log('clean', JSON.stringify(clean));
    const zero = (s) => s.blood === 0 && s.emitters === 0 && s.decals === 0 && s.pools === 0 && s.litres === 0;
    H.assert(clean.before.decals > 0 && zero(clean.afterMode), 'mode restart removes all blood');
    H.assert(clean.refill.decals + clean.refill.blood > 0 && zero(clean.afterReset) && !clean.decalVisible && clean.bloodParticles === 0, 'world reset removes all blood, decal batch hidden (0 draws)');

    // ---- G8: stone / spirit / wood bodies never bleed (hits + kills), the bomber bursts into ichor
    const dry = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, bl = g.gore.modules.blood;
      g.gore.setLevel('standard'); g.gore.clear('all'); G.step(2);
      const out = {};
      const cam = new T.Vector3(), dir = new T.Vector3(); g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
      for (const type of ['golem', 'guardian', 'wisp', 'wolf', 'dummy', 'knight']) {
        if (!g.actors.types.has(type)) continue;
        const pos = cam.clone().addScaledVector(dir, 4); pos.y = g.terrain.heightAt(pos.x, pos.z);
        const a = g.actors.spawn(type, pos, { team: 'enemy' }); if (!a) continue;
        a.setPassive?.(true); G.step(3, 1 / 72, false);
        const e0 = bl.counters.emitted;
        for (let i = 0; i < 6; i++) { a.damage(8, 'cut', g.player, a.center.clone(), dir); G.step(2, 1 / 72, false); }
        a.damage(99999, 'impact', g.player, a.center.clone(), dir); G.step(40, 1 / 72, false);
        out[type] = bl.counters.emitted - e0;
        g.actors.clear?.(); G.step(2, 1 / 72, false);
      }
      // bomber
      if (g.actors.types.has('bomber')) {
        const pos = cam.clone().addScaledVector(dir, 4); pos.y = g.terrain.heightAt(pos.x, pos.z);
        const b = g.actors.spawn('bomber', pos, { team: 'enemy' });
        b.setPassive?.(true); G.step(3, 1 / 72, false);
        const e0 = bl.counters.emitted, i0 = g.particles.alpha.type ? 0 : 0;
        b.damage(99999, 'cut', g.player, b.center.clone(), dir); G.step(20, 1 / 72, false);
        out.bomber = bl.counters.emitted - e0;
        g.actors.clear?.(); G.step(2, 1 / 72, false);
      }
      return out;
    });
    console.log('dry bodies', JSON.stringify(dry));

    // ---- G8: a 'flesh' piece cut by the convex slicer shows the MEAT cut face; an 'organ' piece next to it
    const meat = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.gore.clear('all'); g.actors.clear?.();
      G.step(72 * 4, 1 / 72, false);                       // let the bomber blast / smoke die out before the shot
      const cam = new T.Vector3(), dir = new T.Vector3(); g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
      const side = new T.Vector3(-dir.z, 0, dir.x);
      const p = cam.clone().addScaledVector(dir, 1.15); p.y = g.terrain.heightAt(p.x, p.z) + 0.35;
      window.__gb.clearArea(p);
      const q = new T.Quaternion().setFromUnitVectors(new T.Vector3(0, 0, 1), dir.clone().negate());
      const fl = g.pieces.spawnBox({ pos: p.clone().addScaledVector(side, -0.25), quat: q, size: new T.Vector3(0.36, 0.5, 0.36), material: 'flesh', static: true });
      const og = g.pieces.spawnBox({ pos: p.clone().addScaledVector(side, 0.35), quat: q, size: new T.Vector3(0.24, 0.24, 0.24), material: 'organ', static: true });
      // cut the flesh block with a plane facing the camera, push the front half away
      const n = dir.clone().negate();
      const cut = g.pieces.slicePiece(fl, new T.Plane().setFromNormalAndCoplanarPoint(n, fl.position.clone()), { separation: 0 });
      g.rig.flat.pitch = -0.5;
      G.step(2);
      let front = null; g.pieces.forEachInSphere(fl.position, 0.6, (pc) => { if (pc.material?.name === 'flesh' || pc.material?.pattern === 28) { if (!front || pc.position.dot(n) > front.position.dot(n)) front = pc; } });
      if (front) g.pieces.remove(front);
      G.step(2);
      return { flesh: !!fl, organ: !!og, cut: !!cut, mat: fl?.material?.pattern, removed: !!front };
    });
    console.log('meat', JSON.stringify(meat));
    await t.shot('gore-meat-cut');
    await t.eval(() => { window.__game.game.rig.flat.pitch = 0; });
    H.assert(meat.flesh && meat.organ && meat.cut && meat.mat === 28, "'flesh' piece material (PATTERN.MEAT) can be spawned and cut");
    for (const k of Object.keys(dry)) if (k !== 'bomber') H.assert(dry[k] === 0, `${k}: no blood`);
    if ('bomber' in dry) H.assert(dry.bomber > 0, `bomber: ichor (${dry.bomber} drops)`);

    const errs = await t.errors();
    if (errs.length) console.log('errors', JSON.stringify(errs).slice(0, 2000));
    H.assert(errs.length === 0, 'no game errors (blood)');
  } finally { await t.close(); }
}

// ================================================================================================ gore G4: anatomy
// True cross-sections on a real avatar (rival): arm / leg (living: stump + severed limb), neck, head, torso horizontal
// and diagonal (lethal): inner caps per tissue, pieces keep their bones, organ spill (<= 2 standard / <= 6 max, <= 2
// spawned per frame), draw calls (+1 while organs lie around), cut time vs the same cut without anatomy, recut,
// levels magic / off unchanged. Close-up screenshots of each cut face: gore-anat-<cut>-<level>.png (look at them).
async function anatPart() {
  const fs = require('fs'), path = require('path');
  const t = await H.start({ query: 'test&mode=sandbox', width: 640, height: 480 });
  const save = (name, dataUrl) => { if (!dataUrl) return; fs.mkdirSync(H.SHOTS, { recursive: true }); fs.writeFileSync(path.join(H.SHOTS, `${name}.png`), Buffer.from(dataUrl.split(',')[1], 'base64')); };
  try {
    await t.step(10);
    await t.eval(() => window.__game.step(72 * 6, 1 / 72, false));
    const ready = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      try { await Promise.race([g.avatars.armsReady, new Promise((r) => setTimeout(() => r(false), 60000))]); } catch (e) { /* below */ }
      try { await g.avatars.preload(); } catch (e) { /* below */ }
      g.actors?.clear?.();
      g.player.invulnerable = true;
      g.sky?.setMood?.('day', 0);
      for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none';
      if (!g.actors.types?.has?.('rival')) { try { const mm = await import('/src/actors/registerBosses.js'); mm.default(g.actors); } catch (e) { /* below */ } }
      const cam = new T.Vector3(), dir = new T.Vector3();
      g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
      const pos = cam.clone().addScaledVector(dir, 2.4); pos.y = g.terrain.heightAt(pos.x, pos.z);
      const rm = []; g.pieces?.forEachInSphere?.(pos, 6, (pc) => rm.push(pc)); for (const pc of rm) g.pieces.remove(pc);
      const cam2 = new T.PerspectiveCamera(40, g.renderer.domElement.width / g.renderer.domElement.height, 0.02, 50);
      window.__ga = {
        pos, cam2,
        async rival() {
          g.gore.clear('all'); g.actors.clear?.(); g.sever.clear(); G.step(2);
          const rv = g.actors.spawn('rival', pos, { team: 'rival', rivalId: 'r3', difficulty: 0.5 });
          rv.setPassive?.(true); rv.passive = true;
          for (let i = 0; i < 200 && !(rv.avatar && rv.avatar.loaded && rv.avatar.lod === 0); i++) { G.step(2); await new Promise((res) => setTimeout(res, 50)); }
          G.step(30);
          return rv;
        },
        // render the scene from a free camera and return the canvas as PNG (same task: the drawing buffer is valid)
        snap(from, at) {
          cam2.position.copy(from); cam2.lookAt(at); cam2.updateMatrixWorld();
          // floating texts / speech sprites / additive slash trails off for the close-up
          const hid = [];
          g.scene.traverse((o) => { if ((o.isSprite || o.isPoints || (o.material && o.material.blending === T.AdditiveBlending)) && o.visible) { o.visible = false; hid.push(o); } });
          g.renderer.render(g.scene, cam2);
          for (const o of hid) o.visible = true;
          const url = g.renderer.domElement.toDataURL('image/png');
          return url;
        },
        // count ivory (bone) and marrow / organ red pixels in the last snap (browser canvas readback)
        async palette(url) {
          const img = new Image(); img.src = url; await img.decode();
          const c = document.createElement('canvas'); c.width = img.width; c.height = img.height;
          const x = c.getContext('2d'); x.drawImage(img, 0, 0);
          const d = x.getImageData(0, 0, c.width, c.height).data;
          let ivory = 0, red = 0, dark = 0;
          for (let i = 0; i < d.length; i += 4) {
            const r = d[i], gg = d[i + 1], b = d[i + 2];
            if (r > 150 && gg > 125 && b > 80 && r - b < 95 && r >= gg && gg >= b) ivory++;
            else if (r > 70 && gg < r * 0.45 && b < r * 0.5) red++;
            else if (r < 40 && gg < 20 && b < 20) dark++;
          }
          return { ivory, red, dark };
        },
        // visual centre of a piece (its centroid can be off for open meshes): mean of sampled mesh vertices, world
        centre(p) {
          const P = p.mesh.positions, v = new T.Vector3(), out = new T.Vector3(); let n = 0;
          for (let i = 0; i < P.length; i += 30) { out.x += P[i]; out.y += P[i + 1]; out.z += P[i + 2]; n++; }
          return v.copy(out.multiplyScalar(1 / Math.max(1, n))).applyQuaternion(p.quaternion).add(p.position);
        },
        hide(fn) { for (const p of g.sever.flesh.list) for (const s of p.slots) s.batch.bm.setVisibleAt(s.inst, !fn(p)); },
        fleshInfo() {
          const F = g.sever.flesh;
          return { pieces: F.list.length, organs: F.organCount(), anatVerts: F.anatVerts, withAnat: F.list.filter((p) => p.anat && !p.organ).length };
        },
      };
      return { rival: !!g.actors.types?.has?.('rival'), sever: !!(g.sever && !g.sever.__null), gore: !!(g.gore && !g.gore.__null) };
    });
    H.assert(ready.rival && ready.sever && ready.gore, 'rival / sever / gore available');

    // ---------------------------------------------------------------- the anatomy is prebuilt after load
    const pre = await t.eval(async () => {
      const G = window.__game, g = G.game;
      g.gore.setLevel('standard');
      const rv = await window.__ga.rival();
      for (let i = 0; i < 40 && !(rv.avatar.asset._anat && rv.avatar.asset._anat.A); i++) G.step(20);
      const A = rv.avatar.asset._anat && rv.avatar.asset._anat.A;
      return { built: !!A, elements: A ? A.elements.length : 0, tris: A ? A.index.length / 3 : 0, lod: rv.avatar.lod };
    });
    console.log('anat prebuilt', JSON.stringify(pre));
    H.assert(pre.built && pre.elements > 80, 'anatomy A built for the loaded preset before the first cut');

    // ---------------------------------------------------------------- lethal cuts (body) and limb cuts (living)
    const CUTS = [
      { name: 'neck', lethal: true, part: 'neck', n: [0.12, 1, 0.08], f: 0 },
      { name: 'head', lethal: true, part: 'head', n: [0, 1, 0.1], f: 0.03 },
      { name: 'chest', lethal: true, part: 'chest', n: [0, 1, 0], f: 0.03 },
      { name: 'diagonal', lethal: true, part: 'chest', n: [0.6, 1, 0.15], f: -0.02 },
      { name: 'arm', lethal: false, part: 'forearmR', n: [0, 1, 0], f: 0 },
      { name: 'leg', lethal: false, part: 'shinL', n: [0, 1, 0], f: 0.02 },
    ];
    const res = {};
    for (const lv of ['standard', 'max']) for (const C of CUTS) {
      const r = await t.eval(async ([C, lv]) => {
        const G = window.__game, g = G.game, T = G.THREE, S = g.sever, ga = window.__ga;
        g.gore.setLevel(lv);
        const rv = await ga.rival();
        const sph = new T.Sphere(), c = new T.Vector3(), plane = new T.Plane();
        const n = new T.Vector3(...C.n).normalize();
        // the plane through the part of THIS rival (rivals settle after the spawn: always measured on the target)
        const planeFor = (r) => { r.avatar.partBounds(C.part, sph); c.copy(sph.center); c.y += C.f; plane.setFromNormalAndCoplanarPoint(n, c); return plane; };
        planeFor(rv);
        // cut time: bake + slice + spawn with the anatomy vs the same cut without it (today's path), same pose,
        // interleaved, median of 5 (the software rasteriser machine is noisy)
        let msBase = null, msAnat = null;
        if (C.lethal) {
          const tb = [], ta = [], det = g.gore.caps.anatLod0;
          // two untimed warm-up cuts first (JIT / first-use shader + buffer growth land on the first cut of a run)
          for (let k = -2; k < 14; k++) {
            const withA = k & 1;
            const t0 = performance.now();
            S.cutBaked(rv.avatar.bake(withA ? { anatomy: det } : null), plane, { fx: false });
            if (k >= 0) (withA ? ta : tb).push(+(performance.now() - t0).toFixed(1));
            S.clear();
          }
          window.__gaT = [tb.slice(), ta.slice()];
          tb.sort((a, b) => a - b); ta.sort((a, b) => a - b);
          // median of 7 each (single samples swing 2-4x with GC / other suites on this machine; a lucky
          // best-of base sample alone made the ratio flaky)
          msBase = tb[3]; msAnat = ta[3];
        }
        const tgt = C.lethal ? await ga.rival() : rv;
        planeFor(tgt);
        G.step(1);
        const calls0 = g.renderer.info.render.calls;
        let ms;
        const t0 = performance.now();
        if (C.lethal) S.cutAvatar(tgt.avatar, plane, {});
        else tgt.onCut(plane, g.player, { center: sph.center.clone(), radius: 0.14 });
        ms = performance.now() - t0;
        const lc = S.lastCut ? { ...S.lastCut, tissues: S.lastCut.tissues.slice(0, 11) } : null;
        const after = ga.fleshInfo();
        const q0 = S._spillQ.length;
        // close-up of the cut face before anything moves: hide the far side, look along the plane normal
        let shot = null, pal = null;
        if (C.lethal) {
          ga.hide((p) => plane.distanceToPoint(ga.centre(p)) > 0 && !p.organ);
          // the lower piece (-n side) faces +n (up, sunlit): the camera sits above it, slightly off-axis
          const side = new T.Vector3(0, 0, 1).cross(n).normalize();
          const from = c.clone().addScaledVector(n, 0.5).addScaledVector(side, 0.12);
          shot = ga.snap(from, c);
        } else {
          // stump on the living body: hide the severed limb, look from the removed side at the stump
          ga.hide(() => true);
          const up = new T.Sphere(); tgt.avatar.partBounds(C.part === 'forearmR' ? 'upperArmR' : 'thighL', up);
          const d = sph.center.clone().sub(up.center).normalize();
          const from = sph.center.clone().addScaledVector(d, 0.42).add(new T.Vector3(0.06, 0, 0.06));
          shot = ga.snap(from, sph.center);
        }
        pal = await ga.palette(shot);
        ga.hide(() => false);
        // organ spawns are spread over frames: <= 2 per frame
        let maxPerFrame = 0, prev = ga.fleshInfo().organs;
        for (let f = 0; f < 6; f++) { G.step(1); const o = ga.fleshInfo().organs; maxPerFrame = Math.max(maxPerFrame, o - prev); prev = o; }
        G.step(3);
        const calls1 = g.renderer.info.render.calls;
        const fin = ga.fleshInfo();
        // the severed limb piece (living cut) carries its bones
        const limbBones = C.lethal ? null : S.flesh.list.filter((p) => p.anat && !p.organ).length;
        // stump: real bone sections in the stump mesh (vertex count > painted-only stump)
        const st = tgt.avatar._stumps?.find?.((m) => m);
        return { times: C.lethal ? window.__gaT : null, ms: +ms.toFixed(2), msBase: msBase === null ? null : +msBase.toFixed(2), msAnat: msAnat === null ? null : +msAnat.toFixed(2), lastCut: lc, after, q0, maxPerFrame, fin, calls0, calls1, pal, shot, limbBones,
          stump: st ? { verts: st.geometry.attributes.position.count, bones: st.userData.bones || 0 } : null, spillMax: g.gore.caps.spillMax };
      }, [C, lv]);
      save(`gore-anat-${C.name}-${lv}`, r.shot); delete r.shot;
      res[`${C.name}-${lv}`] = r;
      console.log('anat', C.name, lv, JSON.stringify(r));
      const T = r.lastCut ? r.lastCut.tissues : [];
      if (C.lethal) {
        H.assert(r.lastCut && r.lastCut.inner > 0, `${C.name}/${lv}: the body was cut with its anatomy`);
        H.assert(T[0] >= 1, `${C.name}/${lv}: bone sections (${T[0]})`);
        if (C.name === 'head') H.assert(T[2] >= 1, `head/${lv}: brain section (${T[2]})`);
        if (C.name === 'chest') H.assert(T[0] >= 3 && T[4] >= 1, `chest/${lv}: spine + ribs (${T[0]}) and lung (${T[4]}) sections`);
        if (C.name === 'diagonal') H.assert(T[0] >= 3 && T.slice(2, 9).reduce((a, b) => a + b, 0) >= 2, `diagonal/${lv}: bones + organs`);
        H.assert(r.after.withAnat >= 2, `${C.name}/${lv}: >= 2 pieces keep their anatomy (${r.after.withAnat})`);
        H.assert(r.lastCut.spilled <= r.spillMax, `${C.name}/${lv}: spill ${r.lastCut.spilled} <= ${r.spillMax}`);
        H.assert(r.pal.ivory >= 40, `${C.name}/${lv}: bone-coloured pixels on the cut face (${r.pal.ivory})`);
        // D18 (<= 1.25 x) is checked on the pure slice + assemble in tests/unit/sever-assemble.test.mjs; here (software
        // GL, a second suite on the machine) single cut frames swing 2-4x, so only a gross regression fails
        if (r.msBase) H.assert(r.msAnat <= r.msBase * 1.6 + 3, `${C.name}/${lv}: cut frame median ${r.msAnat} ms vs ${r.msBase} ms without anatomy (<= 1.6 x + 3 ms here)`);
      } else {
        H.assert(r.lastCut && r.lastCut.bones >= 1, `${C.name}/${lv}: severed limb sliced with its bones (${r.lastCut && r.lastCut.bones})`);
        H.assert(r.limbBones >= 1, `${C.name}/${lv}: the limb piece carries anatomy`);
        H.assert(r.stump && r.stump.bones >= 2, `${C.name}/${lv}: stump shows ${r.stump && r.stump.bones} real bone sections (2 expected)`);
        H.assert(r.pal.ivory >= 15, `${C.name}/${lv}: bone-coloured pixels on the stump (${r.pal.ivory})`);
      }
      H.assert(r.maxPerFrame <= 2, `${C.name}/${lv}: <= 2 organs spawned per frame (${r.maxPerFrame})`);
      H.assert(r.fin.organs <= r.spillMax + 0, `${C.name}/${lv}: organ pieces ${r.fin.organs} <= spill cap`);
      H.assert(r.calls1 - r.calls0 <= 8, `${C.name}/${lv}: draw calls ${r.calls0} -> ${r.calls1}`);
    }
    H.assert(Object.keys(res).some((k) => res[k].lastCut && res[k].lastCut.spilled > 0), 'some cut spilled an organ');

    // ---------------------------------------------------------------- recut of a piece with anatomy (cutAt = trace path)
    const recut = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, S = g.sever, ga = window.__ga;
      g.gore.setLevel('standard');
      const rv = await ga.rival();
      const sph = new T.Sphere(); rv.avatar.partBounds('chest', sph);
      rv.damage(999999, 'cut', g.player, sph.center.clone());
      S.cutAvatar(rv.avatar, new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0), sph.center), {});
      G.step(2);
      let big = null; for (const p of S.flesh.list) if (p.anat && !p.organ && (!big || p.volume > big.volume)) big = p;
      const c = ga.centre(big).clone().add(new T.Vector3(0.03, 0, 0));
      const n = S.cutAt(new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(1, 0, 0.1).normalize(), c), c, big.radius * 1.05, {});
      return { n, lastCut: S.lastCut ? { ...S.lastCut, tissues: S.lastCut.tissues.slice(0, 11) } : null, info: ga.fleshInfo() };
    });
    console.log('anat recut', JSON.stringify(recut));
    H.assert(recut.n >= 1 && recut.lastCut && recut.lastCut.tissues[0] >= 1, 'recut of a body piece shows bone sections again');

    // ---------------------------------------------------------------- levels magic / off: no anatomy at all
    const lvl = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, S = g.sever, ga = window.__ga;
      const out = {};
      for (const lv of ['magic', 'off']) {
        g.gore.setLevel(lv);
        const rv = await ga.rival();
        const sph = new T.Sphere(); rv.avatar.partBounds('chest', sph);
        rv.damage(999999, 'cut', g.player, sph.center.clone());
        S.lastCut = null;
        const pieces = S.cutAvatar(rv.avatar, new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0), sph.center), {});
        G.step(4);
        out[lv] = { pieces: pieces.length, lastCut: S.lastCut, anat: S.flesh.list.filter((p) => p.anat).length, organs: S.flesh.organCount() };
      }
      g.gore.setLevel('standard');
      return out;
    });
    console.log('anat levels', JSON.stringify(lvl));
    H.assert(lvl.magic.pieces >= 2 && lvl.magic.anat === 0 && (!lvl.magic.lastCut || lvl.magic.lastCut.inner === 0), "level 'magic': pieces as today, no anatomy");
    H.assert(lvl.off.pieces === 0 && lvl.off.anat === 0, "level 'off': no pieces, no anatomy");
    const errs = await t.errors();
    H.assert(!errs.length, `no game errors (${errs.slice(0, 3).join(' | ')})`);
  } finally { await t.close(); }
}
