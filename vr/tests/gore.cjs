// Gore levels end to end (src/gore, design gore.md G1): game.gore exists, settings.gore persists and migrates from the
// legacy settings.dismember, the settings row cycles the 4 levels (最大 asks first), the one-time notice, and what each
// level does to a cut: limb loss is GAMEPLAY at every level (hand disabled, rival limb lost), only the presentation
// changes ('off': no flesh piece; 'magic': glowing caps; 'standard' / 'max': flesh). Later gore packages extend this
// suite (blood, wounds, strikes, corpses). Screenshots: $SHOTS_DIR/gore-*.png (look at them).
// Run: timeout 900 nice -n 10 node tests/gore.cjs
const H = require('./lib/harness.cjs');

H.run('gore', async () => {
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
