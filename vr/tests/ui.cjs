// UI test: flat DOM menus + HUD, XR laser pointer click (trigger consumed), spell wheel equip, arsenal browser
// (mock 150-entry registry when the real one is not ready), screenshots of every UI surface.
// Run: timeout 400 nice -n 10 node tests/ui.cjs
const fs = require('fs');
const path = require('path');
const H = require('./lib/harness.cjs');
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

/** In-page: install a mock 150-entry arsenal registry (if the real one is empty) and a spy caster. */
function installMocks() {
  const g = window.__magia, sp = g.spells;
  window.__uiCalls = { setSpell: [], start: [] };
  if (!Array.isArray(sp.list) || sp.list.length < 20) {
    const kinds = [['spell', 60, ['fire', 'frost', 'storm', 'wind', 'earth', 'void', 'light', 'rift', 'water', 'nature', 'arcane']],
      ['weapon', 40, ['blade', 'blunt', 'polearm', 'bow', 'wand', 'throwing', 'shield', 'gun']],
      ['item', 25, ['potion', 'bomb', 'scroll', 'rune', 'charm']], ['tool', 25, ['build', 'move', 'terrain', 'utility']]];
    const glyphs = '火炎焔雷氷霜風嵐岩地重虚光聖断裂水潮森樹秘術剣刀槌斧槍弓杖刃盾銃薬瓶爆巻符護築橋翔跳掘均便磁';
    const colors = ['#ff7a2a', '#8fe3ff', '#c9b8ff', '#d8f5e6', '#d0a060', '#8a6bff', '#fff2a8', '#ff3b4e', '#5aa8ff', '#9ad07a', '#e08aff'];
    const names = { spell: ['火球', '雷撃', '氷霜', '突風', '断弧', '隆起', '重力核', '結界', '隕星', '召喚：石守'] };
    const coreGlyphs = '火雷氷風断岩重盾星召', coreColors = ['#ff7a2a', '#fff2a8', '#8fe3ff', '#d8f5e6', '#ff3b4e', '#d0a060', '#8a6bff', '#7fd8ff', '#ffb347', '#c9b8ff'];
    const defs = []; let n = 0;
    for (const [kind, count, cats] of kinds) for (let i = 0; i < count; i++) {
      const cat = cats[i % cats.length];
      const id = kind === 'spell' && i < 10 ? ['fireball', 'lightning', 'frost', 'gust', 'rift', 'earth', 'gravity', 'ward', 'meteor', 'summon'][i] : `${kind}_${i}`;
      defs.push({ id, kind, category: cat, name: (names[kind] && names[kind][i]) || `${{ spell: '魔法', weapon: '武器', item: '道具品', tool: '工具' }[kind]}${i + 1}号`,
        glyph: kind === 'spell' && i < 10 ? coreGlyphs[i] : glyphs[n % glyphs.length], color: kind === 'spell' && i < 10 ? coreColors[i] : colors[n % colors.length], cost: (i * 7) % 40 + 5, cooldown: (i % 5) * 0.4 + 0.3,
        ult: kind === 'spell' && i === 8, rarity: (i % 5) + 1, description: `テスト用の${kind}。カテゴリ ${cat} の${i + 1}番目。振ると世界が壊れる、とても強力な効果を持つ。` });
      n++;
    }
    sp.list = defs; sp.defs = new Map(defs.map((d) => [d.id, d]));
    sp.byKind = (k) => defs.filter((d) => d.kind === k); sp.byCategory = (c) => defs.filter((d) => d.category === c);
    sp.favorites = null;
    window.__uiMockRegistry = true;
  }
  const real = sp.localCaster && !sp.localCaster.__null ? sp.localCaster : null;
  if (real && typeof real.setSpell === 'function') {
    const orig = real.setSpell.bind(real);
    real.setSpell = (side, id) => { window.__uiCalls.setSpell.push([side, id]); return orig(side, id); };
  } else {
    sp.localCaster = { loadout: { left: 'gust', right: 'fireball' }, setSpell(side, id) { this.loadout[side] = id; window.__uiCalls.setSpell.push([side, id]); } };
  }
  const m = g.modes, origStart = m.start.bind(m);
  m.start = (id, opts) => { window.__uiCalls.start.push(id); return origStart(id, opts); };
}

H.run('ui', async () => {
  // ================================================================ FLAT MODE
  let t = await H.start({ query: 'test' });
  try {
    await t.eval(installMocks);
    await t.step(10);
    const vis = await t.eval(() => {
      const layer = document.querySelector('.mf-menu-layer');
      const b = document.querySelector('.mf-panel [data-id="sandbox"]');
      return { open: layer?.classList.contains('open'), btn: !!b && b.getBoundingClientRect().width > 0, label: b?.textContent, menu: window.__magia.ui.isMenuOpen() };
    });
    console.log('flat main menu', JSON.stringify(vis));
    H.assert(vis.open && vis.btn && vis.menu, 'main menu DOM visible in flat title mode');
    await t.page.waitForTimeout(400);
    await t.shot('ui-main-flat');
    // first click on the canvas while the menu is open must not cast (trigger consumed)
    await t.eval(() => window.__game.mouse(0, true));
    await t.step(1);
    const tr = await t.eval(() => { const b = window.__magia.rig.hands.right.buttons.trigger; return { pressed: b.pressed, active: b.active }; });
    await t.eval(() => window.__game.mouse(0, false));
    await t.step(1);
    H.assert(tr.pressed && !tr.active, 'flat: canvas click while a menu is open is consumed');
    // settings screenshot
    await t.page.click('.mf-panel [data-id="settings"]');
    await t.step(2); await t.page.waitForTimeout(350);
    await t.shot('ui-settings-flat');
    await t.page.click('.mf-panel [data-id="back"]');
    await t.step(2);
    // click サンドボックス -> modes.start('sandbox')
    await t.page.click('.mf-panel [data-id="sandbox"]');
    await t.step(3);
    const after = await t.eval(() => ({ calls: window.__uiCalls.start.slice(), open: window.__magia.ui.isMenuOpen(), mode: window.__magia.modes.current?.id }));
    console.log('after click', JSON.stringify(after));
    H.assert(after.calls.includes('sandbox'), 'clicking サンドボックス calls modes.start("sandbox")');
    H.assert(!after.open, 'menu closed after starting a mode');
    // HUD values follow the player
    await t.eval(() => { const p = window.__magia.player; p.hp = 37; p.mana = 64; p.ult = 0.42; p.status.burn = 2; });
    await t.step(2);
    const hud = await t.eval(() => ({ hp: document.querySelector('.mf-hp .mf-val').textContent, mana: document.querySelector('.mf-mana .mf-val').textContent,
      ult: document.querySelector('.mf-ult .mf-val').textContent, fill: document.querySelector('.mf-hp .mf-fill').style.transform,
      right: document.querySelector('.mf-slot-right .mf-slot-name').textContent }));
    console.log('hud', JSON.stringify(hud));
    const fillV = +(/scaleX\(([\d.]+)\)/.exec(hud.fill) || [0, 0])[1];
    H.assert(hud.hp === '37' && fillV > 0.35 && fillV < 0.38, 'HUD HP updates (text + bar)');
    H.assert(hud.ult === '42%', 'HUD ult updates');
    // quick equip: digit 3 -> right favourite #3
    const fav3 = await t.eval(() => window.__magia.ui.registry.favorites('right')[2]);
    await t.eval(() => { window.__magia.rig.slotKey = 3; window.__magia.rig.slotShift = false; });
    await t.step(1);
    const eq = await t.eval(() => window.__uiCalls.setSpell.slice(-1)[0]);
    H.assert(eq && eq[0] === 'right' && eq[1] === fav3, `digit 3 equips right favourite #3 (${fav3})`);
    // toast + banner + objective
    await t.eval(() => { const ui = window.__magia.ui; ui.setObjective('村を守り抜け（残り 12 体）'); ui.toast('右手に「断弧」を装備'); ui.banner('第3波', '岩投げが現れた！', 3); });
    await t.step(30); await t.page.waitForTimeout(600);
    await t.shot('ui-hud-flat');
    // arsenal via B key
    await t.eval(() => window.__game.press('KeyB', true)); await t.step(1); await t.eval(() => window.__game.press('KeyB', false)); await t.step(1);
    const ars = await t.eval(() => ({ top: window.__magia.ui.stack.map((e) => e.id).join('>'), cards: document.querySelectorAll('.mf-card').length, badge: document.querySelector('.mf-badge')?.textContent }));
    console.log('arsenal', JSON.stringify(ars));
    H.assert(ars.top === 'arsenal' && ars.cards === 12, 'B opens the arsenal with a 12-card page');
    await t.page.click('.mf-tabs button:nth-child(2)'); await t.step(1);
    await t.page.click('.mf-card:nth-child(3)'); await t.step(1);
    await t.page.click('.mf-panel [data-id="equipL"]'); await t.step(1);
    const eqL = await t.eval(() => { const c = window.__uiCalls.setSpell.slice(-1)[0]; return c ? [c[0], c[1], window.__magia.ui.registry.get(c[1])?.kind] : null; });
    console.log('arsenal equip', JSON.stringify(eqL));
    H.assert(eqL && eqL[0] === 'left' && eqL[2] === 'weapon', 'arsenal equips the selected weapon on the left hand');
    await t.page.click('.mf-panel [data-id="slot:7"]'); await t.step(1);
    const favs = await t.eval(() => ({ fav: window.__magia.ui.registry.favorites('right')[7], saved: JSON.parse(localStorage.getItem('magia-settings') || '{}').favorites?.right?.[7] }));
    H.assert(favs.fav === eqL[1] && favs.saved === eqL[1], 'favourite slot assignment persists to settings');
    await t.page.waitForTimeout(350);
    await t.shot('ui-arsenal-flat');
    // pause menu via Tab
    await t.eval(() => window.__game.press('KeyB', true)); await t.step(1); await t.eval(() => window.__game.press('KeyB', false)); await t.step(1);
    await t.eval(() => window.__game.press('Tab', true)); await t.step(1); await t.eval(() => window.__game.press('Tab', false)); await t.step(1);
    const pause = await t.eval(() => ({ top: window.__magia.ui.stack.map((e) => e.id).join('>'), paused: window.__magia.time.paused, blocked: window.__magia.rig.inputBlocked }));
    console.log('pause', JSON.stringify(pause));
    H.assert(pause.top === 'pause' && pause.paused && pause.blocked, 'Tab opens the pause menu (time paused, input blocked)');
    await t.page.waitForTimeout(350);
    await t.shot('ui-pause-flat');
    await t.page.click('.mf-panel [data-id="resume"]'); await t.step(1);
    const res = await t.eval(() => ({ open: window.__magia.ui.isMenuOpen(), paused: window.__magia.time.paused }));
    H.assert(!res.open && !res.paused, 'resume closes the pause menu');
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors (flat): ${errs.join(' | ')}`);
  } finally { await t.close(); }

  // ================================================================ XR MODE (IWER)
  t = await H.start({ query: 'test&emu=mono' });
  try {
    await t.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
    await t.eval(installMocks);
    await t.step(40);
    await t.page.waitForTimeout(200);
    await t.step(10);
    const st = await t.eval(() => ({ xr: window.__magia.rig.isXR, open: window.__magia.ui.isMenuOpen(), vis: window.__magia.ui.menuPanel.group.visible }));
    console.log('xr state', JSON.stringify(st));
    H.assert(st.xr && st.open && st.vis, 'XR: main menu panel visible in title mode');
    // aim the right controller at サンドボックス
    const aim = await t.eval(() => {
      const g = window.__magia, THREE = window.__game.THREE, ui = g.ui, pl = ui.menuPanel, rig = g.rig;
      const r = pl.regions.find((x) => x.key === 'sandbox');
      const pt = new THREE.Vector3(pl.localX(r.x + r.w / 2), pl.localY(r.y + r.h / 2), 0).applyMatrix4(pl.group.matrixWorld);
      const local = rig.dolly.worldToLocal(pt.clone());
      const headLocal = rig.dolly.worldToLocal(rig.head.clone());
      const pos = headLocal.clone().add(new THREE.Vector3(0.18, -0.32, -0.25));
      const m = new THREE.Matrix4().lookAt(pos, local, new THREE.Vector3(0, 1, 0));
      const q = new THREE.Quaternion().setFromRotationMatrix(m);
      const c = window.__xrDevice.controllers.right;
      c.position.set(pos.x, pos.y, pos.z); c.quaternion.set(q.x, q.y, q.z, q.w);
      window.__aimTarget = pt;
      return { pt: pt.toArray().map((v) => +v.toFixed(3)) };
    });
    await t.page.waitForTimeout(200);
    await t.step(3);
    const hov = await t.eval(() => { const p = window.__magia.ui.pointers[1]; const h = window.__magia.rig.hands.right; return { hover: p.hoverKey, aim: h.aimPos.toArray().map((v) => +v.toFixed(3)), dir: h.aimDir.toArray().map((v) => +v.toFixed(3)) }; });
    console.log('aim', JSON.stringify(aim), 'hover', JSON.stringify(hov));
    H.assert(hov.hover === 'sandbox', 'right laser hovers the サンドボックス button');
    await t.shot('ui-main-xr');
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 1));
    await t.page.waitForTimeout(200);
    await t.step(2);
    const trig = await t.eval(() => { const b = window.__magia.rig.hands.right.buttons.trigger; return { pressed: b.pressed, consumed: b.consumed, active: b.active, casts: 0 }; });
    console.log('trigger', JSON.stringify(trig));
    H.assert(trig.pressed && trig.consumed && !trig.active, 'XR trigger on the panel is consumed (gameplay sees no cast)');
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('trigger', 0));
    await t.page.waitForTimeout(200);
    await t.step(3);
    const clicked = await t.eval(() => ({ calls: window.__uiCalls.start.slice(), open: window.__magia.ui.isMenuOpen() }));
    console.log('xr click', JSON.stringify(clicked));
    H.assert(clicked.calls.includes('sandbox') && !clicked.open, 'XR trigger click starts the sandbox');
    // ---------------------------------------------------------------- spell wheel
    await t.eval(() => {
      const g = window.__magia, THREE = window.__game.THREE, rig = g.rig;
      const headLocal = rig.dolly.worldToLocal(rig.head.clone());
      const pos = headLocal.clone().add(new THREE.Vector3(0.07, -0.15, -0.4));
      const c = window.__xrDevice.controllers.right;
      c.position.set(pos.x, pos.y, pos.z); c.quaternion.set(0, 0, 0, 1);
    });
    await t.page.waitForTimeout(150); await t.step(2);
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('a-button', 1));
    await t.page.waitForTimeout(200); await t.step(2);
    const wo = await t.eval(() => ({ open: window.__magia.ui.wheel.isOpen, side: window.__magia.ui.wheel.side }));
    H.assert(wo.open && wo.side === 'right', 'holding A opens the right-hand wheel');
    await t.eval(() => {
      const g = window.__magia, w = g.ui.wheel, rig = g.rig;
      const inv = rig.dolly.quaternion.clone().invert();
      const r = w.right.clone().applyQuaternion(inv);
      const c = window.__xrDevice.controllers.right;
      c.position.set(c.position.x + r.x * 0.11, c.position.y + r.y * 0.11, c.position.z + r.z * 0.11);
    });
    await t.page.waitForTimeout(200); await t.step(12);
    const sel = await t.eval(() => ({ sel: window.__magia.ui.wheel.sel, expect: window.__magia.ui.registry.favorites('right')[2] }));
    console.log('wheel sel', JSON.stringify(sel));
    H.assert(sel.sel === 2, 'moving the hand right selects sector 2');
    // the stick picks a sector too, and must not snap/smooth-turn the player away from the world-fixed wheel
    const yaw0 = await t.eval(() => window.__magia.rig.dolly.rotation.y);
    await t.eval(() => window.__xrDevice.controllers.right.updateAxes('thumbstick', 1, 0));
    await t.page.waitForTimeout(200); await t.step(10);
    const ws = await t.eval(() => ({ yaw: window.__magia.rig.dolly.rotation.y, sel: window.__magia.ui.wheel.sel }));
    await t.eval(() => window.__xrDevice.controllers.right.updateAxes('thumbstick', 0, 0));
    await t.page.waitForTimeout(100); await t.step(3);
    console.log('wheel stick', JSON.stringify({ yaw0, ...ws }));
    H.assert(Math.abs(ws.yaw - yaw0) < 1e-4 && ws.sel === 2, 'wheel stick selects without turning the player');
    await t.page.waitForTimeout(100);
    await t.shot('ui-wheel-xr');
    await t.eval(() => window.__xrDevice.controllers.right.updateButtonValue('a-button', 0));
    await t.page.waitForTimeout(200); await t.step(3);
    const wc = await t.eval(() => ({ last: window.__uiCalls.setSpell.slice(-1)[0], open: window.__magia.ui.wheel.isOpen }));
    console.log('wheel commit', JSON.stringify(wc));
    H.assert(!wc.open && wc.last && wc.last[0] === 'right' && wc.last[1] === sel.expect, 'releasing A equips the selected favourite');
    // ---------------------------------------------------------------- wrist HUD
    await t.eval(() => {
      const g = window.__magia, THREE = window.__game.THREE, rig = g.rig, hand = rig.hands.left;
      g.player.hp = 64; g.player.mana = 81; g.player.ult = 0.73; g.player.status.wet = 1;
      g.ui.setObjective('巨像の核を壊せ（残り 3）');
      const dq = rig.dolly.quaternion.clone(), dqi = dq.clone().invert();
      // grip offset relative to the ray pose (measured)
      const off = hand.aimQuat.clone().invert().multiply(hand.quat);
      const headLocal = rig.dolly.worldToLocal(rig.head.clone());
      const hq = dqi.clone().multiply(rig.headQuat);
      const toHead = new THREE.Vector3(0, 0, 1).applyQuaternion(rig.headQuat);         // world: from the hand back to the eyes
      const X = toHead.clone(), Y = new THREE.Vector3(0, 1, 0).applyQuaternion(rig.headQuat), Z = new THREE.Vector3().crossVectors(X, Y);
      const gripW = new THREE.Quaternion().setFromRotationMatrix(new THREE.Matrix4().makeBasis(X, Y, Z));
      const ctrlQ = dqi.clone().multiply(gripW).multiply(off.clone().invert());
      const p = headLocal.clone().add(new THREE.Vector3(0.075, -0.06, -0.3).applyQuaternion(hq));
      const c = window.__xrDevice.controllers.left;
      c.position.set(p.x, p.y, p.z); c.quaternion.set(ctrlQ.x, ctrlQ.y, ctrlQ.z, ctrlQ.w);
      const r = window.__xrDevice.controllers.right; const rp = headLocal.clone().add(new THREE.Vector3(0.3, -0.45, -0.2)); r.position.set(rp.x, rp.y, rp.z);
    });
    await t.page.waitForTimeout(200); await t.step(30);
    const wr = await t.eval(() => ({ vis: +window.__magia.ui.wrist.vis.toFixed(2), shown: window.__magia.ui.wrist.plane.group.visible }));
    console.log('wrist', JSON.stringify(wr));
    H.assert(wr.shown && wr.vis > 0.5, 'wrist HUD fades in when the inner wrist faces the eyes');
    await t.shot('ui-wrist-xr');
    // ---------------------------------------------------------------- banner, settings, arsenal panels
    await t.eval(() => { const c = window.__xrDevice.controllers.left; c.position.set(-0.3, 0.9, -0.1); c.quaternion.set(0, 0, 0, 1); });
    await t.eval(() => window.__magia.ui.banner('第3波', '岩投げが三体、村に迫る', 4));
    await t.page.waitForTimeout(100); await t.step(36);
    await t.shot('ui-banner-xr');
    await t.eval(() => window.__magia.ui.open('settings', { modal: true }));
    await t.page.waitForTimeout(100); await t.step(36);
    const blocked = await t.eval(() => window.__magia.rig.inputBlocked);
    H.assert(blocked, 'XR modal menu blocks locomotion');
    await t.shot('ui-settings-xr');
    // long VR toasts wrap to two lines instead of being cut off with '…'
    const toastLong = await t.eval(() => {
      const to = window.__magia.ui.toastHud;
      to.show('トリガーで魔法 ・ 握って溜めて、投げる／振る／押し出す ・ スティック押し込みで魔法の輪（長い案内文の確認）', 3);
      const long = to.lines.slice(), longH = to.plane.usedH;
      to.show('短い', 1);
      return { long, longH, short: to.lines.slice(), h: to.plane.usedH };
    });
    console.log('toast', JSON.stringify(toastLong));
    H.assert(toastLong.long.length === 2 && !toastLong.long.join('').includes('…') && toastLong.longH > 112, 'long XR toast wraps to two full lines');
    H.assert(toastLong.short.length === 1 && toastLong.h <= 112, 'short XR toast stays one compact line');
    // settings (play tab): body preset chips + online name entry that writes settings.playerName
    const who = await t.eval(() => {
      const g = window.__magia, ui = g.ui, presets = g.avatars?.presets || [];
      const prev = { avatar: g.settings.avatar, name: g.settings.playerName };
      ui.stack[ui.stack.length - 1].st.tab = 'play'; ui.refresh();
      const chips = ui.spec.items.find((it) => it.type === 'chips');
      let picked = null;
      if (chips && presets.length > 1) { chips.onChange(presets[1].id); picked = g.settings.avatar; }
      const nameBtn = ui.spec.items.find((it) => it.id === 'playerName');
      nameBtn.action(); ui.refresh();
      const top = ui.stack[ui.stack.length - 1].id;
      const pad = ui.spec.items.find((it) => it.type === 'keypad');
      pad.onClear(); pad.onKey('K'); pad.onKey('A'); pad.onKey('I'); ui.refresh();
      const shown = ui.spec.items[0].text;
      ui.spec.items.find((it) => it.type === 'keypad').onSubmit();
      const res = { presets: presets.length, chips: !!chips, picked, want: presets[1]?.id, top, shown, name: g.settings.playerName,
        back: ui.stack[ui.stack.length - 1]?.id, errors: g.errors.length };
      g.settings.avatar = prev.avatar; g.settings.playerName = prev.name; g.saveSettings?.();
      return res;
    });
    console.log('who', JSON.stringify(who));
    H.assert(who.top === 'name' && who.shown === 'KAI' && who.name === 'KAI' && who.back === 'settings' && who.errors === 0, 'online name entry sets settings.playerName');
    if (who.presets > 1) H.assert(who.chips && who.picked === who.want, 'body preset chips set settings.avatar');
    await t.eval(() => { window.__magia.ui.open('name'); });
    await t.page.waitForTimeout(100); await t.step(20);
    await t.shot('ui-name-xr');
    await t.eval(() => { window.__magia.ui.hideMenu(); window.__magia.ui.openArsenal('right'); });
    await t.page.waitForTimeout(100); await t.step(40);
    await t.shot('ui-arsenal-xr');
    // records / achievements panel (only when the progress system is loaded)
    const rec = await t.eval(() => {
      const g = window.__magia, ui = g.ui;
      if (!g.progress || g.progress.__null || typeof g.progress.summary !== 'function') return { skipped: true };
      ui.hideMenu(); ui.open('records', { modal: true });
      const tabs = [];
      for (const tab of ['ach', 'mastery', 'rec']) { const st = ui.stack[ui.stack.length - 1]; const state = st.st || st.state || st; state.tab = tab; ui.refresh?.(); tabs.push(tab); }
      const st = ui.stack[ui.stack.length - 1]; (st.st || st.state || st).tab = 'ach'; ui.refresh?.();
      return { tabs, errors: g.errors.length };
    });
    await t.page.waitForTimeout(100); await t.step(30);
    await t.shot('ui-records-xr');
    console.log('records', JSON.stringify(rec));
    await t.eval(() => { const ui = window.__magia.ui; ui.hideMenu(); ui.open('settings', { modal: true }); const st = ui.stack[ui.stack.length - 1]; (st.st || st.state || st).tab = 'data'; ui.refresh?.(); });
    await t.page.waitForTimeout(100); await t.step(20);
    await t.shot('ui-settings-data-xr');
    await t.eval(() => { window.__magia.ui.hideMenu(); window.__magia.ui.openArsenal('right'); });
    await t.page.waitForTimeout(100); await t.step(10);
    // full-resolution texture dumps of the canvas panels (to inspect typography at 1:1)
    const dumps = await t.eval(() => {
      const ui = window.__magia.ui, w = ui.wheel;
      w.side = 'right'; w._buildEntries(); w._drawRing();
      const crop = (pl) => { const c = document.createElement('canvas'); const k = pl.canvas.width / pl.W; c.width = Math.round(pl.usedW * k); c.height = Math.round(pl.usedH * k);
        const x = c.getContext('2d'); x.fillStyle = '#3a5a3a'; x.fillRect(0, 0, c.width, c.height); x.drawImage(pl.canvas, 0, 0); return c.toDataURL('image/png'); };
      return { arsenal: crop(ui.menuPanel), wheel: crop(w.ring), wrist: crop(ui.wrist.plane) };
    });
    for (const [k, url] of Object.entries(dumps)) fs.writeFileSync(path.join(H.SHOTS, `ui-tex-${k}.png`), Buffer.from(url.split(',')[1], 'base64'));
    const perf = await t.eval(() => { window.__game.step(1); const s = window.__game.state(); return { calls: s.draw.calls, renders: window.__magia.ui.stats.renders }; });
    console.log('draw calls with arsenal open (xr)', JSON.stringify(perf));
    await t.eval(() => window.__magia.ui.hideMenu());
    await t.step(30);
    const base = await t.eval(() => { window.__game.step(1); return window.__game.state().draw.calls; });
    console.log('draw calls, no UI visible (xr):', base);
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors (xr): ${errs.join(' | ')}`);
  } finally { await t.close(); }
});
