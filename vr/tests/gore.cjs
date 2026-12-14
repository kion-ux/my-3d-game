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
