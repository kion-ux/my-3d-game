// Arsenal book 「魔導書・武具庫」 at ~300 entries: category chips (17 spell schools, 12 weapon kinds) with counts,
// paging with the range caption, per-kind badge, compact cards when the chips wrap, entries without a content def
// hidden from the book. Desktop (DOM) and VR (canvas panel) screenshots of the spells and weapons tabs.
// Part A uses the real registry (only implemented defs); part B previews the FULL catalogue by registering
// display-only stubs for the ids that have no content def yet (UI only: restored afterwards).
// Run: timeout 600 nice -n 10 node tests/arsenal-book.cjs        (shots: SHOTS_DIR or tests/shots/arsenal-book-*.png)
const fs = require('node:fs');
const path = require('node:path');
const H = require('./lib/harness.cjs');

/** In-page: add display-only stubs for every catalogue id that is not registered (returns the restore info). */
async function fullCatalogue() {
  const { CATALOGUE } = await import('/src/arsenal/catalogue.js');
  const g = window.__magia, sp = g.spells;
  const have = new Set(sp.list.map((d) => d.id));
  const order = new Map(CATALOGUE.map((c, i) => [c.id, i]));
  const stubs = CATALOGUE.filter((c) => !have.has(c.id)).map((c) => ({ ...c, __stub: true }));
  window.__bookRestore = { list: sp.list };
  const list = [...sp.list, ...stubs].sort((a, b) => (order.get(a.id) ?? 1e9) - (order.get(b.id) ?? 1e9));
  sp.list = list;
  return { stubs: stubs.length, total: list.length };
}

function restoreCatalogue() {
  const g = window.__magia;
  if (window.__bookRestore) { g.spells.list = window.__bookRestore.list; window.__bookRestore = null; }
  g.ui.registry._key = '';
}

/** In-page: open the arsenal on a kind and read the spec back. */
function openKind(kind) {
  const ui = window.__magia.ui;
  if (!ui.stack.length || ui.stack[ui.stack.length - 1].id !== 'arsenal') { ui.hideMenu?.(); ui.openArsenal('right'); }
  const top = ui.stack[ui.stack.length - 1], st = top.st || top.state || top;
  st.kind = kind; st.cat = null; st.page = 0; st.sel = undefined;
  ui.refresh?.(true);
  const spec = ui.spec;
  const chips = spec.items.find((it) => it.type === 'chips');
  const split = spec.items.find((it) => it.type === 'split');
  const cards = split.left.find((it) => it.type === 'cards'), pager = split.left.find((it) => it.type === 'pager');
  return { badge: spec.badge, chips: chips.options.map((o) => o.label), cards: cards.cards.map((c) => c.id), cardH: cards.cardH, pages: pager.pages, caption: pager.caption };
}

H.run('arsenal-book', async () => {
  const outDir = process.env.SHOTS_DIR || H.SHOTS;
  fs.mkdirSync(outDir, { recursive: true });
  // ================================================================ DESKTOP (DOM)
  let t = await H.start({ query: 'test' });
  try {
    await t.step(10);
    // ---- A: real registry: implemented defs only, no missing id in the book, nothing crashed at boot
    const a = await t.eval(() => {
      const g = window.__magia, reg = g.ui.registry, ars = g.arsenal;
      const listed = new Set(reg.list.map((d) => d.id));
      return { size: reg.size, impl: ars.implemented.length, missing: ars.missing.length, missingListed: ars.missing.filter((id) => listed.has(id)), problems: ars.problems.slice(), errors: g.errors.slice(), mode: g.modes.current?.id };
    });
    console.log('real registry', JSON.stringify({ ...a, problems: a.problems.length }));
    H.assert(a.errors.length === 0, `no errors at boot (${a.errors.slice(0, 3).join(' | ')})`);
    H.assert(a.problems.length === 0, `no arsenal problems (${a.problems.slice(0, 3).join(' | ')})`);
    H.assert(a.size === 10 + a.impl, `book lists core + implemented (${a.size} vs ${10 + a.impl})`);
    H.assert(a.missingListed.length === 0, `ids without a def are hidden (${a.missingListed.slice(0, 5)})`);
    const ra = await t.eval(openKind, 'spell');
    console.log('real spell tab', JSON.stringify(ra));
    H.assert(/魔法 \d+ \/ 150/.test(ra.badge) && /すべて \d+ \/ 301/.test(ra.badge), `badge per kind and catalogue total (${ra.badge})`);

    // ---- B: full catalogue preview (stubs for the ids whose batch has not landed)
    const fc = await t.eval(fullCatalogue);
    console.log('full catalogue', JSON.stringify(fc));
    const sp = await t.eval(openKind, 'spell');
    console.log('spells', JSON.stringify({ ...sp, cards: sp.cards.length }));
    H.assert(sp.chips.length === 18 && sp.chips[0] === 'すべて 150', `18 spell chips (すべて + 17 schools) (${sp.chips.join(',')})`);
    for (const want of ['刻 8', '響 8', '鋼 7', '影 7', '変 12', '召 10']) H.assert(sp.chips.includes(want), `chip ${want}`);
    H.assert(sp.pages === 13 && sp.caption === '150件中 1〜12' && sp.cards.length === 12, `13 pages of 12 (${sp.pages}, ${sp.caption})`);
    H.assert(sp.badge.startsWith('収録数 魔法 150 / 150'), `badge (${sp.badge})`);
    H.assert(sp.cardH === 176, 'compact cards when the chips wrap');
    const dom = await t.eval(() => {
      const chips = [...document.querySelectorAll('.mf-chips .mf-chip')];
      const rows = new Set(chips.map((c) => Math.round(c.getBoundingClientRect().top))).size;
      const panel = document.querySelector('.mf-panel').getBoundingClientRect();
      const over = chips.filter((c) => { const r = c.getBoundingClientRect(); return r.right > panel.right + 1 || r.left < panel.left - 1; }).length;
      return { chips: chips.length, rows, over, cards: document.querySelectorAll('.mf-card').length, page: document.querySelector('.mf-page')?.textContent, vh: innerHeight, bottom: Math.round(panel.bottom), scrollH: document.querySelector('.mf-panel').scrollHeight };
    });
    console.log('dom spells', JSON.stringify(dom));
    H.assert(dom.chips === 18 && dom.over === 0 && dom.rows <= 3, `DOM chips wrap inside the panel (${dom.rows} rows)`);
    H.assert(dom.cards === 12 && /1 \/ 13/.test(dom.page) && /150件中/.test(dom.page), `DOM cards + pager (${dom.page})`);
    await t.page.waitForTimeout(300);
    await t.page.screenshot({ path: path.join(outDir, 'arsenal-book-desktop-spells.png') });
    // a new school, then the last page of すべて
    await t.page.click('.mf-chips .mf-chip:nth-child(13)'); await t.step(1);
    const tsel = await t.eval(() => { const ui = window.__magia.ui; const st = ui.stack[ui.stack.length - 1].st; return { cat: st.cat, cards: document.querySelectorAll('.mf-card').length, page: document.querySelector('.mf-page')?.textContent }; });
    console.log('time chip', JSON.stringify(tsel));
    H.assert(tsel.cat === 'time' && tsel.cards === 8, `time school filter (${JSON.stringify(tsel)})`);
    await t.page.click('.mf-card:nth-child(2)'); await t.step(1);
    await t.page.waitForTimeout(250);
    await t.page.screenshot({ path: path.join(outDir, 'arsenal-book-desktop-time.png') });
    await t.page.click('.mf-chips .mf-chip:nth-child(1)'); await t.step(1);
    for (let i = 0; i < 12; i++) { await t.page.click('.mf-pager [data-id="next"]'); await t.step(1); }
    const lastPg = await t.eval(() => ({ page: document.querySelector('.mf-page')?.textContent, cards: document.querySelectorAll('.mf-card').length, nextDisabled: document.querySelector('.mf-pager [data-id="next"]').disabled }));
    console.log('last page', JSON.stringify(lastPg));
    H.assert(/13 \/ 13/.test(lastPg.page) && lastPg.cards === 6 && lastPg.nextDisabled, `last spell page has 6 cards (${JSON.stringify(lastPg)})`);
    const wp = await t.eval(openKind, 'weapon');
    console.log('weapons', JSON.stringify({ ...wp, cards: wp.cards.length }));
    H.assert(wp.chips.length === 13 && wp.chips[0] === 'すべて 100', `13 weapon chips (${wp.chips.join(',')})`);
    for (const want of ['斧 7', '短剣 6', '鎖鞭 7', '拳 5', '剣 18']) H.assert(wp.chips.includes(want), `chip ${want}`);
    H.assert(wp.pages === 9 && wp.badge.startsWith('収録数 武器 100 / 100'), `weapons 9 pages (${wp.pages}, ${wp.badge})`);
    await t.page.waitForTimeout(300);
    await t.page.screenshot({ path: path.join(outDir, 'arsenal-book-desktop-weapons.png') });
    // small window: the panel scrolls, chips still wrap inside it
    await t.page.setViewportSize({ width: 960, height: 600 }); await t.step(1); await t.page.waitForTimeout(300);
    const small = await t.eval(() => { const panel = document.querySelector('.mf-panel').getBoundingClientRect(); const chips = [...document.querySelectorAll('.mf-chips .mf-chip')]; return { over: chips.filter((c) => c.getBoundingClientRect().right > panel.right + 1).length, rows: new Set(chips.map((c) => Math.round(c.getBoundingClientRect().top))).size }; });
    console.log('small window', JSON.stringify(small));
    H.assert(small.over === 0, 'chips stay inside a 960 px window');
    await t.page.screenshot({ path: path.join(outDir, 'arsenal-book-desktop-small.png') });
    await t.eval(restoreCatalogue);
    const errs = await t.errors();
    H.assert(errs.length === 0, `desktop errors: ${errs.slice(0, 3).join(' | ')}`);
  } finally { await t.close(); }

  // ================================================================ VR (canvas panel)
  t = await H.start({ query: 'test&emu=1' });
  try {
    await t.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
    await t.step(30);
    const xr = (await t.state()).xr;
    H.assert(xr, 'XR session');
    await t.eval(fullCatalogue);
    const panelInfo = async (kind) => t.eval(async (kind) => {
      const g = window.__magia, ui = g.ui;
      if (!ui.stack.length || ui.stack[ui.stack.length - 1].id !== 'arsenal') { ui.hideMenu(); ui.openArsenal('right'); }
      const top = ui.stack[ui.stack.length - 1], st = top.st;
      st.kind = kind; st.cat = null; st.page = 0; st.sel = undefined; ui.refresh(true);
      window.__game.step(20);
      const pl = ui.menuPanel;
      const chipR = pl.regions.filter((r) => String(r.key || '').startsWith('chip:'));
      const rows = new Set(chipR.map((r) => Math.round(r.y))).size;
      const maxBottom = Math.max(...pl.regions.map((r) => r.y + r.h));
      const maxRight = Math.max(...chipR.map((r) => r.x + r.w));
      const c = document.createElement('canvas'); const k = pl.canvas.width / pl.W; c.width = Math.round(pl.usedW * k); c.height = Math.round(pl.usedH * k);
      const x = c.getContext('2d'); x.fillStyle = '#3a5a3a'; x.fillRect(0, 0, c.width, c.height); x.drawImage(pl.canvas, 0, 0);
      return { rows, chips: chipR.length, usedH: pl.usedH, H: pl.H, usedW: pl.usedW, maxBottom, maxRight, heightM: pl.heightM, url: c.toDataURL('image/png') };
    }, kind);
    for (const kind of ['spell', 'weapon']) {
      const p = await panelInfo(kind);
      fs.writeFileSync(path.join(outDir, `arsenal-book-vr-${kind}-tex.png`), Buffer.from(p.url.split(',')[1], 'base64'));
      delete p.url;
      console.log(`vr ${kind}`, JSON.stringify(p));
      H.assert(p.usedH < p.H && p.maxBottom <= p.usedH, `VR ${kind} panel content fits (${p.usedH} < ${p.H})`);
      H.assert(p.maxRight <= p.usedW && p.rows <= 2, `VR ${kind} chips: ${p.rows} rows inside the panel`);
      H.assert(p.heightM < 1.15, `VR ${kind} panel height ${p.heightM.toFixed(2)} m`);
      await t.page.waitForTimeout(150);
      await t.page.screenshot({ path: path.join(outDir, `arsenal-book-vr-${kind}.png`) });
    }
    // laser click on a chip of a new school (XR pointer path): select 影 via its region action
    const pick = await t.eval(() => {
      const ui = window.__magia.ui, pl = ui.menuPanel;
      const top = ui.stack[ui.stack.length - 1]; top.st.kind = 'spell'; top.st.cat = null; ui.refresh(true); window.__game.step(2);
      const r = pl.regions.find((x) => x.key === 'chip:影 7');
      if (!r) return { found: false };
      r.onClick?.(); ui.refresh(true); window.__game.step(2);
      return { found: true, cat: top.st.cat, cards: ui.spec.items.find((it) => it.type === 'split').left[0].cards.length };
    });
    console.log('vr chip', JSON.stringify(pick));
    H.assert(pick.found && pick.cat === 'shadow' && pick.cards === 7, `VR chip 影 filters the shadow school (${JSON.stringify(pick)})`);
    await t.page.waitForTimeout(150);
    await t.eval(() => { window.__game.step(10); });
    const tex = await t.eval(() => { const pl = window.__magia.ui.menuPanel; const c = document.createElement('canvas'); const k = pl.canvas.width / pl.W; c.width = Math.round(pl.usedW * k); c.height = Math.round(pl.usedH * k); const x = c.getContext('2d'); x.fillStyle = '#3a5a3a'; x.fillRect(0, 0, c.width, c.height); x.drawImage(pl.canvas, 0, 0); return c.toDataURL('image/png'); });
    fs.writeFileSync(path.join(outDir, 'arsenal-book-vr-shadow-tex.png'), Buffer.from(tex.split(',')[1], 'base64'));
    await t.eval(restoreCatalogue);
    const errs = await t.errors();
    H.assert(errs.length === 0, `VR errors: ${errs.slice(0, 3).join(' | ')}`);
  } finally { await t.close(); }
});
