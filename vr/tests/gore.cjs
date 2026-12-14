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
  // GORE_ONLY=strike runs only the strikes / wounds part (G6) below
  if (!ONLY || ONLY === 'strike') await strikePart();
  if (ONLY === 'strike') return;
  if (!ONLY || ONLY === 'blood') await bloodPart();
  if (ONLY === 'blood') return;
  // GORE_ONLY=corpse runs only the corpses / practice body / cut report / limb-loss part (G7) below
  if (!ONLY || ONLY === 'corpse') await corpsePart();
  if (ONLY === 'corpse') return;
  // GORE_ONLY=flesh runs only the flesh creature kit part (G9) below
  if (!ONLY || ONLY === 'flesh') await fleshPart();
  if (ONLY === 'flesh') return;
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

// ================================================================================================================
// G6 strikes and wounds (GORE_ONLY=strike): arsenal weapons reach bodies through gore.strike. A VR sword swing
// (probe katana built with the real melee() archetype, edge leading) through a rival's arm severs it on the blade
// plane; the same swing with the flat leading only bruises; a thrust leaves a stab wound at the contact point; a
// hammer a bruise; fire damage a burn; wounds stay fixed to the bones through animation; 6-slot recycling; levels
// off / magic (no wounds, gameplay cut unchanged); every melee 'cut' weapon of the catalogue dismembers (desktop
// swings); blood on the blade and the 血振り flick. Screenshots: $SHOTS_DIR/gore-wound-*.png (look at them).
async function strikePart() {
  const t = await H.start({ query: 'test&mode=sandbox', width: 800, height: 560 });
  const DT = 1 / 60;
  try {
    await t.step(10);
    await t.eval(() => window.__game.step(72 * 6, 1 / 72, false));
    const ok0 = await t.eval(async ([DT]) => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig;
      try { await Promise.race([g.avatars.armsReady, new Promise((r) => setTimeout(() => r(false), 60000))]); } catch (e) { /* below */ }
      try { await g.avatars.preload(); } catch (e) { /* below */ }
      if (!g.actors.types?.has?.('rival')) { try { const mm = await import('/src/actors/registerBosses.js'); mm.default(g.actors); } catch (e) { /* below */ } }
      const L = await import('/src/arsenal/lib/index.js');
      g.actors.clear?.();
      g.player.invulnerable = true;
      const W = window.__gs = { G, g, T, L, fakeXR: false, inRig: false, script: null, st: 0, limbs: [], dt: DT };
      Object.defineProperty(rig, 'isXR', { configurable: true, get() { return W.fakeXR && !W.inRig; } });
      const ru = rig.update.bind(rig);
      rig.update = (dt, f) => { W.inRig = true; try { ru(dt, f); } finally { W.inRig = false; } };
      const uf = rig._updateFlat.bind(rig);
      const _o = new T.Vector3(), _d = new T.Vector3(), _m = new T.Matrix4(), _q = new T.Quaternion(), _up = new T.Vector3(0, 1, 0), _r = new T.Quaternion(), _z = new T.Vector3(0, 0, 1);
      rig._updateFlat = (dt) => {
        W.st += dt;
        const s = W.script;
        const k = s ? s(W.st) : null;
        if (k) rig.flat.mouse[0] = !!k.trig;
        uf(dt);
        if (!k) return;
        _q.setFromAxisAngle(_up, rig.flat.yaw);
        const h = rig.hands.right;
        _o.fromArray(k.p).applyQuaternion(_q).add(rig.head);
        h.pos.copy(_o); h.aimPos.copy(_o);
        _d.fromArray(k.d).applyQuaternion(_q).normalize();
        h.aimDir.copy(_d);
        _m.lookAt(_o, _d.clone().add(_o), _up);
        h.quat.setFromRotationMatrix(_m);
        if (k.roll) h.quat.multiply(_r.setFromAxisAngle(_z, k.roll));
        h.aimQuat.copy(h.quat);
      };
      // at the moment a limb comes off: offset (m) and angle (deg) between the stump plane (bind space, fixed to the bone)
      // and the strike's blade plane, both evaluated in the same pose
      W.planeErr = [];
      g.events.on('actor:limb', (e) => {
        W.limbs.push(e.limb);
        const av = e.actor?.avatar, L = g.gore.modules.strike.last;
        if (!av || !L) return;
        const PARTS = av.PARTS, chains = [[5, 6, 7], [8, 9, 10], [11, 12, 13], [14, 15, 16]];
        const ci = chains.findIndex((c) => c.includes(PARTS.indexOf(e.limb)));
        if (ci < 0) return;
        const u = av._cutPlanes[ci], cross = PARTS.indexOf(e.limb);
        const n = L.normal.clone(), t1 = new T.Vector3(1, 0, 0); if (Math.abs(n.x) > 0.8) t1.set(0, 0, 1);
        t1.addScaledVector(n, -t1.dot(n)).normalize(); const t2 = new T.Vector3().crossVectors(n, t1);
        const sph = new T.Sphere(); av.partBounds(e.limb, sph);
        const c0 = sph.center.clone(); c0.addScaledVector(n, -n.dot(c0.clone().sub(L.point)));
        const b = new T.Vector3(), b2 = new T.Vector3();
        av.worldToBind(cross, c0, b);
        const off = Math.abs(u.x * b.x + u.y * b.y + u.z * b.z + u.w);
        av.dirToBind(cross, n, b2);
        const ang = Math.acos(Math.min(1, Math.abs(u.x * b2.x + u.y * b2.y + u.z * b2.z) / Math.hypot(u.x, u.y, u.z))) * 180 / Math.PI;
        W.planeErr.push({ limb: e.limb, off: +off.toFixed(5), ang: +ang.toFixed(3) });
      });
      W.step = (n) => G.step(Math.max(1, n), DT, false);
      W.secs = (s) => W.step(Math.round(s / DT));
      W.home = g.player.position.clone();
      W.reset = () => {
        const p = g.player;
        if (!p.alive) p.respawn?.();
        G.teleport(W.home.x, g.terrain.heightAt(W.home.x, W.home.z) + 0.1, W.home.z, 0);
        G.look(0, -0.1);
        p.hp = p.maxHp; p.mana = p.maxMana = Math.max(p.maxMana, 999);
        for (const s of ['left', 'right']) g.spells.localCaster.cooldowns[s] = 0;
        W.script = null; W.fakeXR = false; W.limbs.length = 0;
        W.step(2);
      };
      W.at = (x, y, z) => new T.Vector3(x, y, z).applyAxisAngle(_up, rig.flat.yaw).add(rig.head);
      W.equip = (id) => { g.spells.localCaster.setSpell('right', id); W.step(3); };
      W.kill = (a) => { if (!a) return; const i = g.actors.list.indexOf(a); if (i >= 0) { try { a.dispose(); } catch (e) { /* */ } g.actors.list.splice(i, 1); } };
      W.clearActors = () => { for (const a of g.actors.list.slice()) W.kill(a); };
      // a passive rival standing `dist` m ahead, facing the player, hp at `hpFrac` of a large pool (no accidental kill)
      W.rival = async (dist = 1.3, hpFrac = 0.45, xoff = 0, rivalId = 'r3') => {
        W.clearActors();
        const c = W.at(xoff, 0, -dist); c.y = g.terrain.heightAt(c.x, c.z);
        const del = []; g.pieces.forEachInSphere(c, 2.5, (pc) => del.push(pc)); for (const pc of del) g.pieces.remove(pc);
        const face = Math.atan2(g.player.position.x - c.x, g.player.position.z - c.z) + Math.PI;    // actor yaw 0 faces -Z
        const rv = g.actors.spawn('rival', c, { team: 'rival', rivalId, difficulty: 0.5, yaw: face });
        rv.setPassive?.(true); rv.passive = true; rv.aiPaused = true;
        for (let i = 0; i < 200 && !(rv.avatar && rv.avatar.loaded); i++) { W.step(2); await new Promise((res) => setTimeout(res, 50)); }
        rv.maxHp = 2000; rv.hp = 2000 * hpFrac;
        rv.yaw = face;
        if (rv.avatar) rv.avatar.lodForced = 0;
        W.step(20);
        return rv;
      };
      W.wounds = (rv) => { const av = rv.avatar, n = av.uniforms.uWoundN.value; const out = []; for (let i = 0; i < n; i++) { const A = av.uniforms.uWoundA.value[i], B = av.uniforms.uWoundB.value[i]; out.push({ kind: Math.round(B.w % 8), part: av._wounds.part[i], A: [A.x, A.y, A.z, A.w] }); } return out; };
      // probe katana: the real melee() archetype, blade = hand -Z (exact blade geometry for the plane check)
      const blade = (len, w, grip = 0.2) => L.makeModel((b) => { b.color('#3a3038').grip({ length: grip }); b.color('#d8e0ea').shine(0.9).blade({ length: len, width: w, edge: '#ffffff', edgeGlow: 0.4 }); });
      const base = { kind: 'weapon', category: 'blade', cost: 0, cooldown: 0, rarity: 1, description: '', color: '#c8d8ff', glyph: '試' };
      g.spells.register({ ...base, id: 'gs_probe_katana', name: '試験刀', ...L.melee({ base: 0.1, reach: 0.9, damage: 30, edge: true }), model: blade(0.9, 0.035) });
      g.spells.register({ ...base, id: 'gs_probe_spear', name: '試験槍', ...L.melee({ base: 0.1, reach: 0.9, damage: 30, thrust: { speed: 2, damageMul: 1 }, wound: 'stab' }), model: blade(0.9, 0.03) });
      // horizontal arc right -> left around the head at height dy (head frame), blade radial; roll pi/2 = edge leads
      W.arc = (dy, roll, dur = 0.2) => (tt) => {
        const k = Math.min(1, Math.max(0, (tt - 0.35) / dur)), a = 1.1 - 2.2 * k;
        return { p: [Math.sin(a) * 0.4, dy, -Math.cos(a) * 0.4], d: [Math.sin(a), 0, -Math.cos(a)], roll };
      };
      W.sv = () => g.gore.modules.strike;
      // after every strike: distance from the contact point to the newest wound (same pose, before any shove)
      W.strikes = [];
      const sm = g.gore.modules.strike, so = sm.strike.bind(sm);
      sm.strike = (target, o, out) => {
        so(target, o, out);
        const av = target.avatar, W2 = av?._wounds;
        let d = -1, kind = -1;
        if (W2 && W2.n && out.wound) {
          let s2 = 0; for (let i = 1; i < W2.n; i++) if (W2.born[i] >= W2.born[s2]) s2 = i;
          const A = av.uniforms.uWoundA.value[s2];
          d = av.bindToWorld(W2.part[s2], new T.Vector3(A.x, A.y, A.z), new T.Vector3()).distanceTo(sm.last.point);
          kind = W2.kind[s2];
        }
        W.strikes.push({ outcome: sm.last.outcome, d, kind, n: sm.last.normal.toArray(), model: !!o.model });
      };
      return { rival: !!g.actors.types?.has?.('rival'), sever: !!(g.sever && !g.sever.__null), caps: g.gore.caps.wounds, tier: g.qualityName };
    }, [DT]);
    console.log('strike setup', JSON.stringify(ok0));
    if (!ok0.rival || !ok0.sever) throw new Error('rival / sever not available');

    // ------------------------------------------------------------ 1. VR edge-on swing through the forearm: limb off on the blade plane
    const sev = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      W.reset(); g.gore.setLevel('standard'); g.gore.clear('all');
      const rv = await W.rival(1.3, 0.45);
      const sph = new T.Sphere(); rv.avatar.partBounds('forearmL', sph);
      const dy = sph.center.y - g.rig.head.y;
      W.equip('gs_probe_katana');
      const before = rv.avatar.severed.size;
      W.planeErr.length = 0;
      W.fakeXR = true; W.st = 0; W.script = W.arc(dy, Math.PI / 2);
      const S = W.sv(); S.last.outcome = null;
      W.secs(0.8);
      W.script = null; W.fakeXR = false;
      const L = S.last, av = rv.avatar;
      // plane check: points on the swing plane around the contact evaluate to ~0 in the stump's bind-space plane
      let planeErr = -1, chainPart = null;
      const sv = [...av.severed];
      if (sv.length) {
        const PARTS = av.PARTS, chains = [[5, 6, 7], [8, 9, 10]];
        for (let c = 0; c < 2; c++) {
          const u = av._cutPlanes[c]; if (!u.x && !u.y && !u.z) continue;
          const cross = chains[c].find((p) => av.severed.has(PARTS[p]));
          chainPart = PARTS[cross];
          const n = L.normal.clone(), t1 = new T.Vector3(1, 0, 0); if (Math.abs(n.x) > 0.8) t1.set(0, 0, 1);
          t1.addScaledVector(n, -t1.dot(n)).normalize(); const t2 = new T.Vector3().crossVectors(n, t1);
          // the plane through the strike point: sample 4 points 4 cm around the bone axis crossing
          const b = new T.Vector3();
          let err = 0;
          for (const [s1, s2] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
            const p = sph.center.clone(); p.addScaledVector(n, -n.dot(p.clone().sub(L.point)));      // project onto the plane
            p.addScaledVector(t1, 0.04 * s1).addScaledVector(t2, 0.04 * s2);
            av.worldToBind(cross, p, b);
            err = Math.max(err, Math.abs(u.x * b.x + u.y * b.y + u.z * b.z + u.w));
          }
          planeErr = err; break;
        }
      }
      W.step(10);
      return { before, after: av.severed.size, severed: sv, limbs: W.limbs.slice(), outcome: L.outcome, edge: L.edge, speed: L.speed, normal: L.normal.toArray(), planeErr, chainPart, alive: rv.alive,
        flesh: g.sever.flesh.list.length, pe: W.planeErr.slice() };
    });
    console.log('vr swing', JSON.stringify(sev));
    H.assert(sev.outcome === 'limb' && sev.after > sev.before, `edge-on swing severs a limb (${sev.outcome}, ${sev.severed})`);
    H.assert(sev.limbs.length >= 1, 'actor:limb emitted');
    H.assert(Math.abs(sev.normal[1]) >= Math.cos(5 * Math.PI / 180), `horizontal swing -> horizontal cut plane (n ${sev.normal.map((v) => v.toFixed(3))})`);
    H.assert(sev.pe.length >= 1 && sev.pe.every((e) => e.off <= 0.003 && e.ang <= 5), `the stump lies on the blade plane (${JSON.stringify(sev.pe)})`);
    H.assert(sev.flesh >= 1, 'the severed limb is a flesh piece');
    await t.eval(() => window.__gs.G.step(1, 1 / 60, true));
    await t.shot('gore-strike-limb');

    // ------------------------------------------------------------ 2. same swing, flat leading: bruise, no cut
    const flat = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      W.reset(); g.gore.clear('all');
      const rv = await W.rival(1.3, 0.45);
      const sph = new T.Sphere(); rv.avatar.partBounds('forearmL', sph);
      W.equip('gs_probe_katana');
      W.fakeXR = true; W.st = 0; W.script = W.arc(sph.center.y - g.rig.head.y, 0);
      const S = W.sv(); S.last.outcome = null;
      W.secs(0.8);
      W.script = null; W.fakeXR = false;
      return { severed: rv.avatar.severed.size, outcome: S.last.outcome, edge: S.last.edge, wounds: W.wounds(rv) };
    });
    console.log('flat swing', JSON.stringify(flat));
    H.assert(flat.outcome === 'bruise' && flat.severed === 0, `flat-leading swing: bruise, no cut (${flat.outcome}, edge ${flat.edge})`);
    H.assert(flat.wounds.some((w) => w.kind === 3), 'a bruise wound is placed');

    // ------------------------------------------------------------ 3. thrust: stab wound within 3 cm of the contact, never severs
    const stab = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      W.reset(); g.gore.clear('all');
      const rv = await W.rival(1.25, 0.1);
      const sph = new T.Sphere(); rv.avatar.partBounds('chest', sph);
      const dy = sph.center.y - g.rig.head.y + 0.02;
      W.equip('gs_probe_spear');
      W.strikes.length = 0;
      W.fakeXR = true; W.st = 0;
      W.script = (tt) => { const k = Math.min(1, Math.max(0, (tt - 0.35) / 0.14)); return { p: [0.05, dy, -0.05 - 0.5 * k], d: [0, 0, -1], roll: 0 }; };
      const S = W.sv(); S.last.outcome = null;
      W.secs(0.7);
      W.script = null; W.fakeXR = false;
      const ws = W.wounds(rv), sk = W.strikes.find((x) => x.kind === 1);
      const dist = sk ? sk.d : -1;
      return { outcome: S.last.outcome, severed: rv.avatar.severed.size, wounds: ws, dist, alive: rv.alive, emitters: g.gore.stats().emitters };
    });
    console.log('thrust', JSON.stringify(stab));
    H.assert(stab.outcome === 'stab' && stab.severed === 0, `thrust: stab, nothing severed (${stab.outcome})`);
    H.assert(stab.dist >= 0 && stab.dist <= 0.03, `stab wound within 3 cm of the contact point (${stab.dist.toFixed(4)} m)`);
    H.assert(stab.emitters >= 1, 'the stab bleeds');

    // ------------------------------------------------------------ 4. hammer: bruise; 5. fire: burn; blades get bloody
    const blunt = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      const defs = [...g.spells.defs.values()];
      const hammer = defs.find((d) => d && d.kind === 'weapon' && d.meleeGore && d.meleeGore.wound === 'blunt' && d.arch === 'melee');
      if (!hammer) return { none: true, n: defs.length };
      W.reset(); g.gore.clear('all');
      const rv = await W.rival(1.2, 0.45);
      W.equip(hammer.id);
      const S = W.sv(); S.last.outcome = null;
      let tries = 0;
      for (; tries < 4 && !W.wounds(rv).some((w) => w.kind === 3); tries++) {
        g.rig.flat.mouse[0] = true; W.step(1); g.rig.flat.mouse[0] = false; W.secs(0.7);
        if (!rv.alive) break;
      }
      const fireBefore = W.wounds(rv).length;
      const sph = new T.Sphere(); rv.avatar.partBounds('upperArmR', sph);
      g.worldFX.damage(rv, 12, 'fire', g.player, sph.center.clone(), new T.Vector3(0, 0, 1));
      W.step(2);
      return { id: hammer.id, outcome: S.last.outcome, tries, wounds: W.wounds(rv), fireBefore };
    });
    console.log('hammer + fire', JSON.stringify(blunt));
    H.assert(!blunt.none, `a blunt melee weapon exists (${blunt.n})`);
    H.assert(blunt.wounds.some((w) => w.kind === 3), `hammer (${blunt.id}) leaves a bruise (${blunt.outcome})`);
    H.assert(blunt.wounds.some((w) => w.kind === 2), 'fire damage leaves a burn');

    // ------------------------------------------------------------ 6. wounds follow the animation (bind space: drift 0)
    const follow = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      W.reset(); g.gore.clear('all');
      const rv = await W.rival(1.4, 0.9);
      const av = rv.avatar, gore = g.gore, r = { part: -1, point: new T.Vector3(), normal: new T.Vector3(), dist: 0 };
      const sph = new T.Sphere();
      const placed = [];
      for (const [part, kind] of [['forearmR', 'slash'], ['thighL', 'bruise'], ['upperArmL', 'stab']]) {
        av.partBounds(part, sph);
        placed.push(gore.wound(rv, kind, sph.center.clone().add(new T.Vector3(0, 0, 0.3)), new T.Vector3(0, 1, 0), 1));
      }
      const w0 = W.wounds(rv);
      // world position of each wound now, then animate (walk + gesture) for 2 s
      const world = (w) => av.bindToWorld(w.part, new T.Vector3(w.A[0], w.A[1], w.A[2]), new T.Vector3());
      const p0 = w0.map(world);
      rv.passive = false; rv.setPassive?.(false); rv.aiPaused = false;
      av.gesture?.('cast', { side: 'right' });
      for (let i = 0; i < 120; i++) { rv.position.x += 0.01; W.step(1); }
      const w1 = W.wounds(rv);
      const p1 = w1.map(world);
      // the wound stays on its part's surface in the new pose
      const onSurf = w1.map((w, i) => { av.closestPart(p1[i], p1[i], r); return +Math.abs(r.dist).toFixed(4); });
      const moved = p0.map((p, i) => +p.distanceTo(p1[i]).toFixed(3));
      const drift = w0.map((w, i) => Math.max(...w.A.map((v, j) => Math.abs(v - w1[i].A[j]))));
      rv.setPassive?.(true); rv.passive = true;
      return { placed, n0: w0.length, drift, moved, onSurf };
    });
    console.log('follow', JSON.stringify(follow));
    H.assert(follow.placed.every(Boolean) && follow.n0 === 3, 'three wounds placed');
    H.assert(follow.drift.every((d) => d === 0), 'bind-space wound data unchanged through the animation (drift 0)');
    H.assert(follow.moved.some((m) => m > 0.05), `the body moved (${follow.moved})`);
    H.assert(follow.onSurf.every((d) => d <= 0.04), `wounds stay on their part's surface (${follow.onSurf})`);

    // ------------------------------------------------------------ 7. 6-slot recycling
    const slots = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      g.gore.clear('all');
      const rv = await W.rival(1.4, 0.9);
      const av = rv.avatar, sph = new T.Sphere();
      const parts = ['chest', 'abdomen', 'forearmL', 'forearmR', 'thighL', 'thighR', 'upperArmL', 'upperArmR', 'shinL', 'shinR'];
      const kinds = ['stab', 'bruise', 'slash', 'burn', 'smear', 'slash', 'stab', 'bruise', 'slash', 'stab'];
      const res = [];
      for (let i = 0; i < parts.length; i++) { av.partBounds(parts[i], sph); res.push(g.gore.wound(rv, kinds[i], sph.center.clone().add(new T.Vector3(0, 0, 0.3)), new T.Vector3(1, 0, 0), 1)); }
      const ws = W.wounds(rv);
      return { cap: g.gore.caps.wounds, n: av.uniforms.uWoundN.value, kinds: ws.map((w) => w.kind), res, stats: g.gore.stats().wounds, counters: { ...g.gore.modules.wounds.counters } };
    });
    console.log('slots', JSON.stringify(slots));
    H.assert(slots.n === slots.cap && slots.cap <= 6, `slots capped at ${slots.cap} (${slots.n})`);
    H.assert(slots.kinds.filter((k) => k === 1).length === 3, 'all 3 stabs survive recycling');
    H.assert(!slots.kinds.includes(3), 'bruises are recycled first');
    H.assert(slots.stats === slots.n, 'gore.stats().wounds counts the slots');

    // ------------------------------------------------------------ cost: no new draw calls; fragment cost with 6 wounds at 1.5 m
    const cost = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      W.reset(); g.gore.clear('all'); W.equip('fireball');
      const rv = await W.rival(1.5, 0.9);
      for (let i = 0; i < 60 && rv.avatar.lod !== 0; i++) { W.step(3); await new Promise((res) => setTimeout(res, 50)); }
      const av = rv.avatar, sph = new T.Sphere();
      for (const [k, pt] of [['slash', 'chest'], ['stab', 'abdomen'], ['burn', 'upperArmR'], ['bruise', 'forearmL'], ['smear', 'handR'], ['slash', 'thighL']]) {
        av.partBounds(pt, sph); const toCam = g.rig.head.clone().sub(sph.center).setY(0).normalize();
        g.gore.wound(rv, k, sph.center.clone().addScaledVector(toCam, 0.05), new T.Vector3(0, 1, 0), 1.2);
      }
      av.partBounds('chest', sph); const d = sph.center.clone().sub(g.rig.head);
      W.G.look(Math.atan2(-d.x, -d.z), Math.atan2(d.y, Math.hypot(d.x, d.z)));
      const gl = g.renderer.getContext(), U = av.uniforms.uWoundN, n6 = U.value;
      const frame = () => { const t0 = performance.now(); W.G.step(1, 1 / 60, true); gl.readPixels(0, 0, 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(4)); return performance.now() - t0; };
      for (let i = 0; i < 6; i++) frame();
      const a = [], b = [];
      let calls6 = 0, calls0 = 0;
      for (let r = 0; r < 12; r++) {
        U.value = n6; b.push(frame()); calls6 = g.renderer.info.render.calls;
        U.value = 0; a.push(frame()); calls0 = g.renderer.info.render.calls;
      }
      U.value = n6;
      const med = (x) => x.slice().sort((p, q) => p - q)[x.length >> 1];
      return { n6, lod: av.lod, calls0, calls6, ms0: +med(a).toFixed(2), ms6: +med(b).toFixed(2), ratio: +(med(b) / med(a)).toFixed(3) };
    });
    console.log('cost', JSON.stringify(cost));
    H.assert(cost.calls6 === cost.calls0, `wounds add no draw calls (${cost.calls0} -> ${cost.calls6})`);
    H.assert(cost.ratio <= 1.1, `frame time with 6 wounds at 1.5 m (software rasteriser): x${cost.ratio} (target <= 1.04, asserted <= 1.10 for timer noise)`);

    // ------------------------------------------------------------ remote replay: third peers see blood at the contact point
    const rep = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      const kit = await import('/src/magic/kit.js');
      g.gore.clear('all');
      const rv = await W.rival(2.0, 0.9);
      const sph = new T.Sphere(); rv.avatar.partBounds('upperArmL', sph);
      const bc = g.gore.modules.blood.counters, e0 = bc.emitted || 0;
      const fakeOwner = { position: new T.Vector3(), alive: true };
      kit.meleeReplay({ game: g, owner: fakeOwner, authority: false }, sph.center.clone(), new T.Vector3(1, 0, 0), { damage: 10, dmgType: 'cut' });
      return { drops: (bc.emitted || 0) - e0 };
    });
    console.log('replay', JSON.stringify(rep));
    H.assert(rep.drops > 0, 'a replayed remote melee hit bleeds at the contact point');

    // ------------------------------------------------------------ screenshots: each wound kind on a living body
    // (rival r1: bare forearms and hands; r3: a coat -> cloth stains)
    const shots = [['slash', 'forearmR', 'r1'], ['stab', 'forearmL', 'r1'], ['burn', 'forearmR', 'r1'], ['bruise', 'forearmL', 'r1'], ['smear', 'handR', 'r1'], ['slash', 'chest', 'r3'], ['all', 'chest', 'r1']];
    for (const [kind, part, rid] of shots) {
      const info = await t.eval(async ([kind, part, rid]) => {
        const W = window.__gs, g = W.g, T = W.T;
        W.reset(); g.gore.clear('all');
        W.equip('fireball');                                   // no held model in the view
        const rv = await W.rival(0.85, 0.9, 0, rid);
        for (let i = 0; i < 60 && rv.avatar.lod !== 0; i++) { W.step(3); await new Promise((res) => setTimeout(res, 50)); }
        const av = rv.avatar, sph = new T.Sphere();
        const put = (k, pt, dir, size = 1.3) => {
          av.partBounds(pt, sph);
          const toCam = g.rig.head.clone().sub(sph.center).setY(0).normalize();
          return g.gore.wound(rv, k, sph.center.clone().addScaledVector(toCam, 0.05), dir, size);
        };
        let placed;
        if (kind === 'all') placed = [put('slash', 'forearmR', new T.Vector3(0.3, 1, 0)), put('stab', 'forearmL', null), put('bruise', 'handL', null), put('burn', 'upperArmR', null), put('smear', 'handR', null), put('stab', 'abdomen', null)].every(Boolean);
        else placed = put(kind, part, new T.Vector3(0.25, 1, 0).normalize());
        W.secs(kind === 'bruise' ? 2 : 5);                   // bruise fades in, trickles grow
        av.partBounds(kind === 'all' ? 'abdomen' : part, sph);
        const d = sph.center.clone().sub(g.rig.head);
        W.G.look(Math.atan2(-d.x, -d.z), Math.atan2(d.y, Math.hypot(d.x, d.z)));
        W.G.step(2, 1 / 60, true);
        return { placed, lod: av.lod, n: av.uniforms.uWoundN.value, yaw: rv.yaw };
      }, [kind, part, rid]);
      console.log('shot', kind, part, rid, JSON.stringify(info));
      H.assert(info.placed && info.n >= 1, `${kind} placed on ${part}`);
      await t.shot(`gore-wound-${kind}-${part}-${rid}`);
    }

    // ------------------------------------------------------------ 8. levels: off / magic -> no wounds, no blood; gameplay cut unchanged
    const lv = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T, out = {};
      for (const level of ['magic', 'off']) {
        W.reset(); g.gore.setLevel(level); g.gore.clear('all');
        const rv = await W.rival(1.3, 0.45);
        const sph = new T.Sphere(); rv.avatar.partBounds('forearmL', sph);
        const wq = g.gore.wound(rv, 'slash', sph.center.clone().add(new T.Vector3(0, 0, 0.3)), null, 1);
        W.equip('gs_probe_katana');
        const em0 = g.gore.modules.blood.counters?.emitted || 0;
        W.fakeXR = true; W.st = 0; W.script = W.arc(sph.center.y - g.rig.head.y, Math.PI / 2);
        W.secs(0.8); W.script = null; W.fakeXR = false;
        out[level] = { manual: wq, n: rv.avatar.uniforms.uWoundN.value, severed: rv.avatar.severed.size, outcome: W.sv().last.outcome, blood: (g.gore.modules.blood.counters?.emitted || 0) - em0, stats: g.gore.stats().wounds };
      }
      g.gore.setLevel('standard');
      return out;
    });
    console.log('levels', JSON.stringify(lv));
    for (const level of ['magic', 'off']) {
      const r = lv[level];
      H.assert(!r.manual && r.n === 0 && r.stats === 0, `level ${level}: no wounds`);
      H.assert(r.blood === 0, `level ${level}: no blood`);
      H.assert(r.severed >= 1, `level ${level}: the limb still comes off (gameplay, D10)`);
    }

    // ------------------------------------------------------------ 9. every melee cutting weapon of the catalogue dismembers (desktop swings)
    // (GS_QUICK=1 skips this long part while iterating)
    const all = process.env.GS_QUICK ? null : await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      const defs = [...g.spells.defs.values()];
      const cut = defs.filter((d) => d && d.meleeGore && d.meleeGore.dmgType === 'cut' && d.meleeGore.sharp >= 0.5 && !String(d.id).startsWith('gs_probe') && !String(d.id).startsWith('wa_probe'));
      const res = [];
      for (const d of cut) {
        W.reset(); g.gore.clear('all');
        const reach = (d.meleeGore.base || 0.1) + (d.meleeGore.reach || 0.9);
        const rv = await W.rival(Math.max(0.75, Math.min(1.6, 0.3 + reach * 0.75)), 0.45);
        W.equip(d.id);
        let n = 0, how = null;
        for (const pitch of [-0.1, -0.3, 0.05, -0.45, 0.15, -0.2]) {
          for (let s = 0; s < 2 && !rv.avatar.severed.size && rv.alive; s++) {
            W.G.look(0, pitch); W.step(2);
            g.rig.flat.mouse[0] = true; W.step(1); g.rig.flat.mouse[0] = false; W.secs(0.75); n++;
          }
          if (rv.avatar.severed.size || !rv.alive) { how = pitch; break; }
        }
        let vr = null;
        if (!rv.avatar.severed.size && rv.alive) {
          // desktop presses of thrust weapons (rapier, spears) always thrust and a thrust never severs: swing it in VR
          for (const roll of [Math.PI / 2, -Math.PI / 2, 0, Math.PI]) {
            W.reset(); g.gore.clear('all');
            const r2 = await W.rival(Math.max(0.75, Math.min(1.6, 0.3 + reach * 0.75)), 0.45);
            const sph = new T.Sphere(); r2.avatar.partBounds('forearmL', sph);
            W.equip(d.id);
            W.fakeXR = true; W.st = 0; W.script = W.arc(sph.center.y - g.rig.head.y, roll);
            W.secs(0.8); W.script = null; W.fakeXR = false;
            if (r2.avatar.severed.size) { vr = { roll: +roll.toFixed(2), severed: [...r2.avatar.severed] }; break; }
          }
        }
        res.push({ id: d.id, arch: d.arch, severed: vr ? vr.severed : [...rv.avatar.severed], alive: rv.alive, swings: n, pitch: how, vr, outcome: W.sv().last.outcome });
      }
      return res;
    });
    if (all) {
      for (const r of all) console.log('weapon', JSON.stringify(r));
      console.log(`cutting melee weapons: ${all.length}`);
      H.assert(all.length >= 10, `the catalogue has >= 10 melee cutting weapons (${all.length})`);
      const failed = all.filter((r) => !r.severed.length);
      H.assert(!failed.length, `every melee cutting weapon dismembers (failed: ${failed.map((r) => r.id).join(', ')})`);
    }

    // ------------------------------------------------------------ 10. blood on the blade and the 血振り flick (VR)
    const flick = await t.eval(async () => {
      const W = window.__gs, g = W.g, T = W.T;
      W.reset(); g.gore.clear('all');
      const rv = await W.rival(1.3, 0.9);
      const sph = new T.Sphere(); rv.avatar.partBounds('chest', sph);
      W.equip('gs_probe_katana');
      W.strikes.length = 0;
      W.fakeXR = true; W.st = 0; W.script = W.arc(sph.center.y - g.rig.head.y, Math.PI / 2);
      W.secs(0.7);
      const m = W.L.heldModel ? W.L.heldModel(g.spells.localCaster.ctx.right) : null;
      const wm = g.gore.modules.wounds;
      const b0 = wm.blades.length ? wm.blades[0].userData.blood : 0;
      const mat = wm.blades.length ? wm.blades[0].material.name : null;
      // hold still, then a sharp wrist turn (roll 100 deg in 4 frames) that stops
      W.script = (tt) => ({ p: [0.25, -0.4, -0.35], d: [0, 0.2, -1], roll: Math.PI / 2 }); W.st = 0; W.secs(0.4);
      W.script = (tt) => { const k = Math.min(1, tt / 0.07); return { p: [0.25, -0.4, -0.35], d: [Math.sin(k * 1.7), 0.2, -Math.cos(k * 1.7)], roll: Math.PI / 2 }; }; W.st = 0; W.secs(0.5);
      const b1 = wm.blades.length ? wm.blades[0].userData.blood : 0;
      W.script = null; W.fakeXR = false;
      const hv = g.spells.handView?.hands?.right;
      return { b0, b1, mat, flicks: wm.counters.flicks, model: !!m, strikes: W.strikes.slice(-3), hv: hv ? { shown: hv.shownId, model: !!hv.model, type: hv.model?.type, mat: hv.model?.material?.name } : null };
    });
    console.log('blade blood', JSON.stringify(flick));
    H.assert(flick.b0 > 0.1 && flick.mat === 'arsenal-model-bloody', `blood on the blade after a bleeding hit (${flick.b0})`);
    H.assert(flick.flicks >= 1 && flick.b1 <= flick.b0 * 0.3, `the flick removes >= 70 % (${flick.b0} -> ${flick.b1})`);

    const errs = await t.errors();
    H.assert(!errs.length, `no game errors (${errs.slice(0, 3).join(' | ')})`);
  } finally { await t.close(); }
}

// G7 corpses, practice body, cut report, limb-loss behaviour (GORE_ONLY=corpse). A rival killed WITHOUT a cut lies as
// ONE flesh piece with anatomy after its fall and is then cut by the world cut path (rift / blades via kit.cutWorld ->
// worldFX.cut -> sever.cutAt) with true cross-sections; a cut during the fall slices it at once; corpse cap, life and
// cleanup; the practice body (actor.practice) is cut through and its standing remainder is pinned for 3 cuts; the
// 'gore:cut' report names bones / organs; both arms lost -> it bleeds out within 17 s; both legs lost -> it falls.
async function corpsePart() {
  const fs = require('fs'), path = require('path');
  const t = await H.start({ query: 'test&mode=sandbox', width: 640, height: 480 });
  const save = (name, dataUrl) => { if (!dataUrl) return; fs.mkdirSync(H.SHOTS, { recursive: true }); fs.writeFileSync(path.join(H.SHOTS, `${name}.png`), Buffer.from(dataUrl.split(',')[1], 'base64')); };
  try {
    await t.step(10);
    await t.eval(() => window.__game.step(72 * 4, 1 / 72, false));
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
      const pos = cam.clone().addScaledVector(dir, 2.6); pos.y = g.terrain.heightAt(pos.x, pos.z);
      const rm = []; g.pieces?.forEachInSphere?.(pos, 7, (pc) => rm.push(pc)); for (const pc of rm) g.pieces.remove(pc);
      const cam2 = new T.PerspectiveCamera(45, g.renderer.domElement.width / g.renderer.domElement.height, 0.02, 50);
      const events = [];
      g.events.on('gore:cut', (e) => events.push({ kind: e.kind, label: e.label, nBones: e.nBones, nOrgans: e.nOrgans, pieces: e.pieces, tilt: e.tilt,
        line: g.gore.modules.report.line(e), target: e.target ? e.target.id ?? 1 : 0 }));
      window.__gc = {
        pos, cam2, events, dir,
        async rival(at, opts = {}) {
          const rv = g.actors.spawn('rival', at || pos, { team: 'rival', rivalId: 'r3', difficulty: 0.5, ...opts });
          rv.setPassive?.(true); rv.passive = true;
          for (let i = 0; i < 200 && !(rv.avatar && rv.avatar.loaded && rv.avatar.lod === 0); i++) { G.step(2); await new Promise((res) => setTimeout(res, 50)); }
          G.step(30, 1 / 72, false);
          return rv;
        },
        reset() { g.gore.clear('all'); g.actors.clear?.(); g.sever.clear(); G.step(2); events.length = 0; },
        snap(from, at) {
          cam2.position.copy(from); cam2.lookAt(at); cam2.updateMatrixWorld();
          const hid = [];
          g.scene.traverse((o) => { if ((o.isSprite || o.isPoints || (o.material && o.material.blending === T.AdditiveBlending)) && o.visible) { o.visible = false; hid.push(o); } });
          g.renderer.render(g.scene, cam2);
          for (const o of hid) o.visible = true;
          return g.renderer.domElement.toDataURL('image/png');
        },
        async palette(url) {
          const img = new Image(); img.src = url; await img.decode();
          const c = document.createElement('canvas'); c.width = img.width; c.height = img.height;
          const x = c.getContext('2d'); x.drawImage(img, 0, 0);
          const d = x.getImageData(0, 0, c.width, c.height).data;
          let ivory = 0, red = 0;
          for (let i = 0; i < d.length; i += 4) {
            const r = d[i], gg = d[i + 1], b = d[i + 2];
            if (r > 150 && gg > 125 && b > 80 && r - b < 95 && r >= gg && gg >= b) ivory++;
            else if (r > 70 && gg < r * 0.45 && b < r * 0.5) red++;
          }
          return { ivory, red };
        },
        centre(p) {
          const P = p.mesh.positions, out = new T.Vector3(); let n = 0;
          for (let i = 0; i < P.length; i += 30) { out.x += P[i]; out.y += P[i + 1]; out.z += P[i + 2]; n++; }
          return out.multiplyScalar(1 / Math.max(1, n)).applyQuaternion(p.quaternion).add(p.position);
        },
        async paletteNew(url, bgUrl) {
          const read = async (u) => { const img = new Image(); img.src = u; await img.decode(); const c = document.createElement('canvas'); c.width = img.width; c.height = img.height; const x = c.getContext('2d'); x.drawImage(img, 0, 0); return x.getImageData(0, 0, c.width, c.height).data; };
          const d = await read(url), b = await read(bgUrl);
          let bone = 0, red = 0;
          for (let i = 0; i < d.length; i += 4) {
            if (Math.abs(d[i] - b[i]) + Math.abs(d[i + 1] - b[i + 1]) + Math.abs(d[i + 2] - b[i + 2]) < 24) continue;
            const r = d[i], gg = d[i + 1], bb = d[i + 2];
            if (r > 120 && gg > 110 && bb > 90 && r - bb < 70) bone++;
            else if (r > 70 && gg < r * 0.45 && bb < r * 0.5) red++;
          }
          return { bone, red };
        },
        corpses() { return g.sever.flesh.list.filter((p) => p.corpse && !p.fading); },
        kill(rv, type) { const c = rv.center ? rv.center.clone() : rv.position.clone(); g.worldFX.damage(rv, 99999, type, g.player, c, new T.Vector3(0, 0, -1)); },
      };
      return { rival: !!g.actors.types?.has?.('rival'), sever: !!(g.sever && !g.sever.__null && g.sever.makeCorpse), gore: !!(g.gore && !g.gore.__null), caps: { ...g.gore.caps } };
    });
    console.log('corpse ready', JSON.stringify(ready));
    H.assert(ready.rival && ready.sever && ready.gore, 'rival / sever.makeCorpse / gore available');

    // ---------------------------------------------------------------- 1. fire death -> 1 corpse piece after the fall
    const c1 = await t.eval(async () => {
      const G = window.__game, g = G.game, gc = window.__gc;
      g.gore.setLevel('standard'); gc.reset();
      const rv = await gc.rival();
      gc.kill(rv, 'fire');
      const dead = !rv.alive, dying = g.sever.dying.length;
      G.step(Math.round(72 * 0.6), 1 / 72, false);
      const mid = { corpses: gc.corpses().length, visible: rv.avatar?.visible };
      G.step(Math.round(72 * 0.75), 1 / 72, false);
      const cs = gc.corpses();
      const p = cs[0];
      const r = { dead, dying, mid, corpses: cs.length, pieces: g.sever.flesh.list.length, anat: !!(p && p.anat), seared: p ? p.seared : -1, life: p ? p.life : 0,
        avatarVisible: rv.avatar ? rv.avatar.visible : null, source: p ? p.source === rv : false, dyingAfter: g.sever.dying.length, tris: p ? p.tris : 0 };
      // let it settle, then look at it
      G.step(72 * 2, 1 / 72, false);
      if (p) {
        const c = gc.centre(p);
        r.y = +(c.y - g.terrain.heightAt(c.x, c.z)).toFixed(2);
        const from = c.clone().add(new G.THREE.Vector3(1.3, 1.1, 1.3));
        r.shot = gc.snap(from, c);
      }
      return r;
    });
    save('gore-corpse-fire', c1.shot); delete c1.shot;
    console.log('fire corpse', JSON.stringify(c1));
    H.assert(c1.dead && c1.dying === 1, 'fire death: the falling body is registered as dying');
    H.assert(c1.mid.corpses === 0, 'no corpse during the fall (0.6 s)');
    H.assert(c1.corpses === 1 && c1.pieces === 1, `one corpse piece after the fall (${c1.corpses} / ${c1.pieces})`);
    H.assert(c1.anat, 'the corpse carries the anatomy');
    H.assert(c1.seared === 1, 'fire death: charred (seared) caps');
    H.assert(c1.avatarVisible === false && c1.source && c1.dyingAfter === 0, 'avatar hidden, piece owned by the actor');
    H.assert(Math.abs(c1.life - 25) < 0.01, `corpse life 25 s at standard (${c1.life})`);
    H.assert(c1.y !== undefined && c1.y < 0.6, `corpse lies on the ground (centre ${c1.y} m above it)`);

    // ---------------------------------------------------------------- 2. a later world cut (rift / blade path) slices it with anatomy
    const c2 = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, gc = window.__gc;
      // an impact death this time (uncharred caps), settled
      gc.reset();
      const rv = await gc.rival(); gc.kill(rv, 'impact'); G.step(Math.round(72 * 1.4), 1 / 72, false); G.step(72 * 2, 1 / 72, false);
      const p = gc.corpses()[0];
      if (!p) return { none: true };
      const c = gc.centre(p);
      // vertical plane across the body's long axis (the body lies along its largest extent)
      const P = p.mesh.positions; let mn = new T.Vector3(1e9, 1e9, 1e9), mx = new T.Vector3(-1e9, -1e9, -1e9);
      for (let i = 0; i < P.length; i += 9) { const v = new T.Vector3(P[i], P[i + 1], P[i + 2]).applyQuaternion(p.quaternion); mn.min(v); mx.max(v); }
      const ext = mx.clone().sub(mn); const ax = ext.x > ext.z ? new T.Vector3(1, 0, 0) : new T.Vector3(0, 0, 1);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(ax, c.clone().addScaledVector(ax, 0.12));
      gc.events.length = 0;
      const before = g.sever.flesh.list.length;
      g.worldFX.cut(plane, c, 1.4, { owner: g.player, trenchDepth: 0 });
      const lc = g.sever.lastCut;
      const ev = gc.events.slice();
      const after = g.sever.flesh.list.filter((q) => !q.fading).length;
      G.step(60, 1 / 72, false);
      // look at the cut face of the piece(s) on the negative side: hide the positive side, camera on the plane normal
      let shot = null, pal = null;
      const negs = g.sever.flesh.list.filter((q) => !q.fading && plane.distanceToPoint(gc.centre(q)) < 0);
      const show = (fn) => { for (const q of g.sever.flesh.list) for (const sl of q.slots) sl.batch.bm.setVisibleAt(sl.inst, fn(q)); };
      if (negs.length) {
        const cc = gc.centre(negs.sort((a, b) => b.volume - a.volume)[0]);
        const from = cc.clone().addScaledVector(ax, 0.8); from.y += 0.35;
        show((q) => negs.includes(q));
        shot = gc.snap(from, cc);
        show(() => false);
        pal = await gc.paletteNew(shot, gc.snap(from, cc));    // bone / flesh pixels that the piece adds to the view
        show(() => true);
      }
      return { before, after, inner: lc ? lc.inner : 0, bones: lc ? lc.bones : 0, organs: lc ? lc.organs : 0, ev, shot, pal, stats: { ...g.gore.stats(), lastCut: null } };
    });
    save('gore-corpse-cut', c2.shot); delete c2.shot;
    console.log('corpse cut', JSON.stringify(c2));
    H.assert(!c2.none && c2.before === 1 && c2.after >= 2, `the corpse is cut into pieces (${c2.before} -> ${c2.after})`);
    H.assert(c2.bones > 0 && c2.inner > 0, `true cross-sections: inner caps with bone (${c2.bones} bones, ${c2.organs} organs)`);
    H.assert(c2.ev.length >= 1 && c2.ev[0].kind === 'corpse' && c2.ev[0].nBones > 0, `gore:cut 'corpse' report with bones (${JSON.stringify(c2.ev[0])})`);
    H.assert(c2.pal && c2.pal.bone > 40 && c2.pal.red > 3000, `bone and flesh visible on the cut face (${JSON.stringify(c2.pal)})`);

    // ---------------------------------------------------------------- 2b. the blade path: a melee ray finds the corpse, kit.cutWorld cuts it
    const c2b = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, gc = window.__gc;
      const kit = await import('/src/magic/kit.js');
      gc.reset();
      const rv = await gc.rival(); gc.kill(rv, 'impact'); G.step(Math.round(72 * 1.4), 1 / 72, false); G.step(72, 1 / 72, false);
      const p = gc.corpses()[0];
      if (!p) return { none: true };
      const c = gc.centre(p);
      const hit = kit.raycast(g, c.clone().add(new T.Vector3(0, 1.2, 0)), new T.Vector3(0, -1, 0), 2, kit.Q.pieces, g.player);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(1, 0, 1).normalize(), c);
      const before = g.sever.flesh.list.filter((q) => !q.fading).length;
      kit.cutWorld(g, plane, hit ? hit.point : c, 1.2, { owner: g.player, trenchDepth: 0 });
      const st = g.gore.stats();
      return { kind: hit && hit.owner ? hit.owner.kind : null, corpseHit: !!(hit && hit.owner && hit.owner.corpse), before, after: g.sever.flesh.list.filter((q) => !q.fading).length, corpses: st.corpses };
    });
    console.log('blade path', JSON.stringify(c2b));
    H.assert(c2b.kind === 'flesh' && c2b.corpseHit, 'a melee ray (Q.pieces) hits the corpse');
    H.assert(c2b.before === 1 && c2b.after >= 2 && c2b.corpses === 0, `kit.cutWorld (blade cut) slices the corpse (${c2b.before} -> ${c2b.after})`);

    // ---------------------------------------------------------------- 3. a cut during the fall slices the body at once
    const c3 = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, gc = window.__gc;
      gc.reset();
      const rv = await gc.rival();
      gc.kill(rv, 'impact');
      G.step(Math.round(72 * 0.35), 1 / 72, false);
      const sph = new T.Sphere(); rv.avatar.partBounds('chest', sph);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.3, 1, 0.1).normalize(), sph.center);
      gc.events.length = 0;
      g.worldFX.cut(plane, sph.center, 1.2, { owner: g.player, trenchDepth: 0 });
      const now = { pieces: g.sever.flesh.list.length, visible: rv.avatar.visible, ev: gc.events.slice() };
      G.step(Math.round(72 * 1.2), 1 / 72, false);
      return { ...now, corpses: gc.corpses().length, made: g.sever.stats().corpsesMade };
    });
    console.log('mid-fall cut', JSON.stringify(c3));
    H.assert(c3.pieces >= 2 && c3.visible === false, `a cut during the fall slices the body (${c3.pieces} pieces)`);
    H.assert(c3.ev.length === 1 && c3.ev[0].kind === 'body', `one body report (${c3.ev.map((e) => e.kind)})`);
    H.assert(c3.corpses === 0, 'a cut body does not also become a corpse');

    // ---------------------------------------------------------------- 4. caps, cleanup by source, life, other levels
    const c4 = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, gc = window.__gc;
      gc.reset();
      const cap = g.gore.caps.corpses;
      const rivals = [];
      const side = new T.Vector3(-gc.dir.z, 0, gc.dir.x);
      for (let i = 0; i < cap + 2; i++) {
        const at = gc.pos.clone().addScaledVector(side, (i - (cap + 1) / 2) * 1.3).addScaledVector(gc.dir, 1 + (i % 2) * 1.2);
        at.y = g.terrain.heightAt(at.x, at.z);
        const rv = await gc.rival(at);
        rivals.push(rv);
        gc.kill(rv, 'impact');
        G.step(Math.round(72 * 1.4), 1 / 72, false);
      }
      const live = gc.corpses().length, made = g.sever.stats().corpsesMade;
      const maxPieces = g.sever.flesh.list.filter((p) => !p.fading).length;
      // the newest corpses remain; clearing one source removes only that one
      const last = rivals[rivals.length - 1], prev = rivals[rivals.length - 2];
      const hasLast = gc.corpses().some((p) => p.source === last), hasPrev = gc.corpses().some((p) => p.source === prev);
      g.sever.clear({ source: last });
      const afterSrc = { total: gc.corpses().length, last: gc.corpses().some((p) => p.source === last), prev: gc.corpses().some((p) => p.source === prev) };
      // life: 25 s at standard
      G.step(72 * 26, 1 / 72, false);
      const afterLife = gc.corpses().length;
      // gore.clear('all') empties everything
      const rv2 = await gc.rival(); gc.kill(rv2, 'impact'); G.step(Math.round(72 * 1.4), 1 / 72, false);
      const beforeClear = gc.corpses().length;
      g.gore.clear('all');
      const afterClear = g.sever.flesh.list.length;
      // magic and off: no corpse (dissolves as before)
      const lv = {};
      for (const L of ['magic', 'off']) {
        g.gore.setLevel(L); gc.reset();
        const rv = await gc.rival(); gc.kill(rv, 'impact'); G.step(Math.round(72 * 1.5), 1 / 72, false);
        lv[L] = g.sever.flesh.list.length;
      }
      g.gore.setLevel('standard');
      return { cap, live, made, maxPieces, hasLast, hasPrev, afterSrc, afterLife, beforeClear, afterClear, lv };
    });
    console.log('corpse caps', JSON.stringify(c4));
    H.assert(c4.made >= c4.cap + 1 && c4.live <= c4.cap, `corpse cap holds (${c4.live} live <= ${c4.cap}, ${c4.made} made)`);
    H.assert(c4.hasLast && c4.hasPrev, 'the newest corpses are kept');
    H.assert(!c4.afterSrc.last && c4.afterSrc.prev && c4.afterSrc.total === c4.live - 1, `sever.clear({source}) removes only that actor's remains (${JSON.stringify(c4.afterSrc)})`);
    H.assert(c4.afterLife === 0, 'corpses dissolve after their life (25 s)');
    H.assert(c4.beforeClear === 1 && c4.afterClear === 0, "gore.clear('all') removes the corpse");
    H.assert(c4.lv.magic === 0 && c4.lv.off === 0, 'magic / off: no corpse');

    // ---------------------------------------------------------------- 5. practice body: cut through, pinned remainder, 3 cuts
    const c5 = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, gc = window.__gc;
      gc.reset();
      const rv = await gc.rival();
      rv.practice = true;
      const sph = new T.Sphere(); rv.avatar.partBounds('chest', sph);
      // a level desktop sword pass through the chest: blade axis across the body, swing horizontal
      const yaw = rv.avatar.yaw || 0;
      const right = new T.Vector3(Math.cos(yaw), 0, -Math.sin(yaw));
      const fwd = new T.Vector3(-right.z, 0, right.x);
      const a = sph.center.clone().addScaledVector(right, -0.6), b = sph.center.clone().addScaledVector(right, 0.6);
      const axis = right.clone(), dir = fwd.clone().negate();
      const o = g.gore.strike(rv, { kind: 'slash', a, b, dir, speed: 6, axis, edge: 1, sharp: 1, damage: 5, owner: g.player, authority: true, assist: true, length: 1.2 });
      const r = { cut: o.cut, alive: rv.alive, ev: gc.events.slice() };
      const pinned = () => g.sever.flesh.list.filter((p) => p.pinned && !p.fading);
      r.pins = [pinned().length];
      r.pieces = [g.sever.flesh.list.filter((p) => !p.fading).length];
      G.step(72, 1 / 72, false);
      let pin = pinned()[0];
      // the feet of the standing remainder (lowest vertex, world): pinned pieces never move
      const minY = (p) => { const P = p.mesh.positions, v = new T.Vector3(); let m = 1e9; for (let i = 0; i < P.length; i += 3) { v.set(P[i], P[i + 1], P[i + 2]).applyQuaternion(p.quaternion).add(p.position); if (v.y < m) m = v.y; } return m; };
      const lowest = () => Math.min(...pinned().map(minY));
      if (pin) { const pc = gc.centre(pin); pc.y += 0.25; const from = pc.clone().addScaledVector(fwd, 1.0).add(new T.Vector3(0, 0.9, 0)).addScaledVector(right, 0.4); r.shot1 = gc.snap(from, pc); }
      const y0 = pin ? lowest() : null;
      // two more level cuts lower down on the standing remainder (world cut path, as a blade on a flesh piece)
      for (const h of [0.75, 0.35]) {
        pin = pinned()[0];
        if (!pin) break;
        const base = rv.position.clone(); base.y = g.terrain.heightAt(base.x, base.z) + h;
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.05, 1, 0).normalize(), base);
        g.worldFX.cut(plane, base, 0.9, { owner: g.player, trenchDepth: 0 });
        G.step(72, 1 / 72, false);
        r.pins.push(pinned().length);
        r.pieces.push(g.sever.flesh.list.filter((p) => !p.fading).length);
      }
      pin = pinned()[0];
      r.yDrift = pin && y0 !== null ? +Math.abs(lowest() - y0).toFixed(3) : null;
      r.fixed = pin ? pin.body.isFixed() : false;
      r.ev = gc.events.slice();
      const c = pin ? gc.centre(pin) : sph.center.clone();
      r.shot = gc.snap(c.clone().addScaledVector(fwd, 1.6).addScaledVector(right, 0.7).add(new T.Vector3(0, 0.6, 0)), c);
      return r;
    });
    save('gore-practice-pinned', c5.shot); delete c5.shot;
    save('gore-practice-cut1', c5.shot1); delete c5.shot1;
    console.log('practice', JSON.stringify(c5));
    H.assert(c5.cut && !c5.alive, 'a level blade pass cuts the practice body through (it dies by the cut)');
    H.assert(c5.ev[0] && c5.ev[0].kind === 'body' && c5.ev[0].label === 'yoko', `report: body / yoko (${JSON.stringify(c5.ev[0])})`);
    H.assert(c5.ev[0].nBones >= 2 && /両断/.test(c5.ev[0].line), `readout names the bones (${c5.ev[0].line})`);
    H.assert(c5.pins.length === 3 && c5.pins.every((n) => n >= 1 && n <= 2), `the standing remainder stays pinned through 3 cuts (${c5.pins})`);
    H.assert(c5.pieces[2] > c5.pieces[1] && c5.pieces[1] > c5.pieces[0], `each cut adds pieces (${c5.pieces})`);
    H.assert(c5.ev.filter((e) => e.kind === 'recut').length >= 2, 'recut reports for the later cuts');
    H.assert(c5.fixed && c5.yDrift !== null && c5.yDrift < 0.01, `pinned piece is a fixed body and does not move (${c5.yDrift})`);

    // ---------------------------------------------------------------- 6. limb-loss behaviour
    const c6 = await t.eval(async () => {
      const G = window.__game, g = G.game, gc = window.__gc;
      gc.reset();
      const rv = await gc.rival();
      rv.onLimbLost('upperArmL'); rv.onLimbLost('upperArmR');
      let tDead = -1;
      for (let i = 0; i < 18 * 4 && rv.alive; i++) { G.step(18, 1 / 72, false); if (!rv.alive) tDead = (i + 1) * 0.25; }
      const rv2 = await gc.rival();
      rv2.onLimbLost('thighL');
      const oneLeg = rv2.alive;
      rv2.onLimbLost('shinR');
      return { tDead, alive: rv.alive, oneLeg, twoLegs: rv2.alive };
    });
    console.log('limb loss', JSON.stringify(c6));
    H.assert(!c6.alive && c6.tDead > 0 && c6.tDead <= 17.25, `both arms lost: bleeds out within 17 s (${c6.tDead} s)`);
    H.assert(c6.oneLeg && !c6.twoLegs, 'one leg lost: alive; both legs lost: it falls');
  } finally { await t.close(); }
}

// G9 flesh creature kit (GORE_ONLY=flesh): a chunk-rig creature registered as body class 'flesh' gets hidden bone
// cores; a limb cut off it leaves a visible bone stub (>= 4 cm past the stump joint); a lethal cut spills 2-4 organs +
// 2 rib bones as ordinary pieces (no new draw call), live viscera capped by gore.caps.organMax; stone bodies get nothing.
async function fleshPart() {
  const fs = require('fs'), path = require('path');
  const t = await H.start({ query: 'test&mode=sandbox', width: 640, height: 480 });
  const save = (name, dataUrl) => { if (!dataUrl) return; fs.mkdirSync(H.SHOTS, { recursive: true }); fs.writeFileSync(path.join(H.SHOTS, `${name}.png`), Buffer.from(dataUrl.split(',')[1], 'base64')); };
  try {
    await t.step(10);
    const r = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.actors?.clear?.();
      g.player.invulnerable = true;
      g.sky?.setMood?.('day', 0);
      for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none';
      g.gore.setLevel('standard');
      const cam = new T.Vector3(), dir = new T.Vector3();
      g.camera.getWorldPosition(cam); g.camera.getWorldDirection(dir); dir.y = 0; dir.normalize();
      const pos = cam.clone().addScaledVector(dir, 4.5); pos.y = g.terrain.heightAt(pos.x, pos.z);
      const rm = []; g.pieces?.forEachInSphere?.(pos, 8, (pc) => rm.push(pc)); for (const pc of rm) g.pieces.remove(pc);
      const cam2 = new T.PerspectiveCamera(45, g.renderer.domElement.width / g.renderer.domElement.height, 0.02, 60);
      const snap = (from, at) => {
        cam2.position.copy(from); cam2.lookAt(at); cam2.updateMatrixWorld();
        const hid = [];
        g.scene.traverse((o) => { if ((o.isSprite || o.isPoints || (o.material && o.material.blending === T.AdditiveBlending)) && o.visible) { o.visible = false; hid.push(o); } });
        g.renderer.render(g.scene, cam2);
        const calls = g.renderer.info.render.calls;
        for (const o of hid) o.visible = true;
        return { url: g.renderer.domElement.toDataURL('image/png'), calls };
      };
      const out = {};
      // a stone golem first (unchanged: no cores)
      const stone = g.actors.spawn('golem', pos, { team: 'enemy' });
      G.step(30, 1 / 72, false);
      out.stoneCores = stone.rig.chunks.filter((c) => c.core).length;
      out.stoneKey = g.gore.bodyOf(stone).bleed;
      g.actors.clear?.(); G.step(2);
      // the same type registered as an organic beast
      g.gore.registerBodyClass('golem', 'flesh');
      const a = g.actors.spawn('golem', pos, { team: 'enemy' });
      a.aiPaused = true; a.setPassive?.(true);
      G.step(40, 1 / 72, false);
      const cores = a.rig.chunks.filter((c) => c.core);
      out.cores = cores.length; out.coresHidden = cores.every((c) => c.visible === false);
      out.pieceMats = [...new Set(a.rig.chunks.filter((c) => c.layer === 0 && !c.core).map((c) => c.piece))];
      out.limbs = a.limbs().map((l) => `${l.name}:${l.kind}:${l.chain.length}`);
      // cut an arm through the middle of its second chain bone (forearm)
      const arm = a.limbs().find((l) => l.kind === 'arm');
      a.hp = a.maxHp;
      const b1 = arm.chain[1], b2 = arm.chain[2] || null;
      const p1 = b1.wp.clone(), p2 = b2 ? b2.wp.clone() : p1.clone().add(new T.Vector3(0, -0.4, 0));
      const mid = p1.clone().lerp(p2, 0.5), n = p2.clone().sub(p1).normalize();
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(n, mid);
      a.onCut(plane, g.player, { center: mid, radius: 0.6 });
      G.step(20, 1 / 72, false);
      out.lost = [...(a.lost || [])];
      out.coreState = a.rig.chunks.filter((c) => c.core).map((c) => `${c.coreLimb}:${c.coreDepth}:${c.alive ? 1 : 0}${c.visible ? 'v' : 'h'}`);
      out.fkStumps = g.gore.modules.fleshkit.counters.stumps; out.anat = g.gore.cfg.anat;
      out.errors = g.errors.slice(-5);
      const shown = a.rig.chunks.filter((c) => c.core && c.alive && c.visible);
      out.stubs = shown.length;
      if (shown.length) {
        const c = shown.find((x) => x.coreLimb === arm.name) || shown[0];
        // core tip (world): origin + (-Y of the chunk) * length * rig scale
        const L = c.s * a.rig.scale;
        const tip = new T.Vector3(0, -1, 0).applyQuaternion(c.wq).multiplyScalar(L).add(c.wp);
        const limb = a.limbs().find((l) => l.name === c.coreLimb);
        const joint = limb.chain[c.coreDepth + 1].wp;
        out.stubPast = +tip.distanceTo(joint).toFixed(3);
        const at = joint.clone();
        const away = at.clone().sub(a.center); away.y = 0; away.normalize();
        const from = at.clone().addScaledVector(away, 1.6).add(new T.Vector3(0, 0.5, 0)).addScaledVector(dir, -0.8);
        const sh = snap(from, at); out.shot1 = sh.url;
      }
      // lethal cut through the torso
      g.worldFX.damage(a, 99999, 'cut', g.player, a.center.clone(), new T.Vector3(1, 0, 0));
      const pl2 = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.2, 1, 0.1).normalize(), a.center.clone());
      a.onCut(pl2, g.player, { center: a.center.clone(), radius: 1.5 });
      G.step(3, 1 / 72, false);
      const fk = g.gore.modules.fleshkit;
      const vis = fk.viscera.filter((p) => p.alive);
      out.viscera = vis.length; out.organs = vis.filter((p) => p.material?.name === 'organ' || p.material === g.pieces.materials.organ).length;
      out.bones = vis.filter((p) => p.material === g.pieces.materials.bone).length;
      G.step(72 * 2, 1 / 72, false);
      const c0 = pos.clone(); c0.y += 0.3;
      const from = c0.clone().addScaledVector(dir, -2.4).add(new T.Vector3(0, 1.6, 0));
      const withV = snap(from, c0); out.shot2 = withV.url; out.callsWith = withV.calls;
      // the same view without the viscera pieces: equal draw calls (the viscera share the piece batches)
      for (const p of fk.viscera) if (p.alive) p.mesh ? (p.mesh.visible = false) : null;
      fk.clear('pieces');
      out.callsWithout = snap(from, c0).calls;
      // cap: many deaths in a row
      for (let i = 0; i < 6; i++) {
        const at = pos.clone().add(new T.Vector3((i - 3) * 1.6, 0, 2)); at.y = g.terrain.heightAt(at.x, at.z);
        const b = g.actors.spawn('golem', at, { team: 'enemy' });
        G.step(5, 1 / 72, false);
        g.worldFX.damage(b, 99999, 'blast', g.player, b.center.clone(), new T.Vector3(0, 1, 0));
        G.step(3, 1 / 72, false);
      }
      out.capLive = fk.viscera.filter((p) => p.alive).length; out.cap = g.gore.caps.organMax;
      // magic level: no stub / viscera
      g.gore.setLevel('magic');
      const m = g.actors.spawn('golem', pos.clone().add(new T.Vector3(0, 0, -2)), { team: 'enemy' });
      G.step(5, 1 / 72, false);
      const before = fk.counters.viscera;
      g.worldFX.damage(m, 99999, 'blast', g.player, m.center.clone(), new T.Vector3(0, 1, 0));
      G.step(3, 1 / 72, false);
      out.magicViscera = fk.counters.viscera - before;
      g.gore.setLevel('standard');
      return out;
    });
    save('gore-flesh-stub', r.shot1); delete r.shot1;
    save('gore-flesh-viscera', r.shot2); delete r.shot2;
    console.log('flesh kit', JSON.stringify(r));
    H.assert(r.stoneCores === 0 && r.stoneKey === null, 'stone golem: no cores, no blood');
    H.assert(r.cores >= 4 && r.coresHidden, `flesh body: hidden bone cores (${r.cores})`);
    H.assert(r.pieceMats.length === 1 && r.pieceMats[0] === 'flesh', `flesh body chunks fall as flesh (${r.pieceMats})`);
    H.assert(r.lost.length >= 1 && r.stubs >= 1 && r.fkStumps >= 1, `limb cut: a bone stub shown (${r.lost} / ${r.stubs})`);
    H.assert(r.stubPast >= 0.04, `bone stub sticks out >= 4 cm past the stump joint (${r.stubPast} m)`);
    H.assert(r.organs >= 2 && r.organs <= 4 && r.bones === 2, `lethal cut: 2-4 organs + 2 rib bones (${r.organs} + ${r.bones})`);
    H.assert(r.callsWith === r.callsWithout, `viscera add no draw call (${r.callsWith} vs ${r.callsWithout})`);
    H.assert(r.capLive <= r.cap, `live viscera capped (${r.capLive} <= ${r.cap})`);
    H.assert(r.magicViscera === 0, 'magic level: no viscera');
  } finally { await t.close(); }
}
