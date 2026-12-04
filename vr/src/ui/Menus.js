// Menu screens as declarative specs. Each builder returns a plain object consumed by Panel (VR canvas)
// and FlatUI (DOM). Callbacks mutate game state and then the UI rebuilds the spec (ui.refresh()), so a
// screen redraws only when its content actually changed. `st` is the per-screen state kept on the stack.
import { S, KINDS, CONTROLS_VR, CONTROLS_PC, SPAWN_ENEMIES, SPAWN_STRUCTURES, SKY_MOODS, CODE_CHARS, MODE_NAMES, RARITY } from './strings.js';
import { QUALITY_LABELS, WORLD } from '../core/config.js';

const CARDS_COLS = 4, CARDS_ROWS = 3, PER_PAGE = CARDS_COLS * CARDS_ROWS;
const MODE_GLYPHS = { sandbox: ['砕', '#ff8a3d'], pve: ['守', '#8fe3ff'], duel: ['決', '#ff5a6a'], online: ['繋', '#c9b8ff'] };

export const SCREENS = {
  // ------------------------------------------------------------------ main menu
  main(ui) {
    const g = ui.game;
    const mode = (id) => ({
      type: 'button', id, label: S[id], sub: S[`${id}Sub`], glyph: MODE_GLYPHS[id][0], glyphColor: MODE_GLYPHS[id][1], style: 'primary', h: 100,
      action: () => (id === 'online' ? ui.open('lobby') : ui.startMode(id)),
    });
    return {
      id: 'main', width: 1024, hero: true, title: S.gameTitle, subtitle: S.gameSubtitle, tagline: S.tagline,
      items: [
        mode('sandbox'), mode('pve'), mode('duel'), mode('online'),
        { type: 'gap', h: 2 },
        { type: 'row', items: [
          { type: 'button', id: 'arsenal', label: S.arsenal, size: 30, action: () => ui.open('arsenal', { hand: 'right' }) },
          { type: 'button', id: 'settings', label: S.settings, size: 30, action: () => ui.open('settings') },
          { type: 'button', id: 'howto', label: S.howto, size: 30, action: () => ui.open('howto') },
        ] },
        { type: 'label', text: `v${g.version || ''}  ・  ${g.rig.isXR ? 'メニューを指してトリガーで決定' : 'クリックで決定'}`, size: 22, align: 'center', color: 'rgba(244,236,220,0.45)' },
      ],
    };
  },

  // ------------------------------------------------------------------ settings
  settings(ui) {
    const g = ui.game, s = g.settings;
    const set = (k, v) => { s[k] = v; g.saveSettings?.(); };
    const qualityOpts = Object.keys(QUALITY_LABELS).map((k) => ({ label: QUALITY_LABELS[k], value: k }));
    const pending = (s.quality || 'auto') !== 'auto' ? s.quality !== g.qualityName : false;
    return {
      id: 'settings', width: 1024, title: S.settings,
      items: [
        { type: 'segment', label: S.turn, value: s.turnMode, options: [{ label: S.turnSnap, value: 'snap' }, { label: S.turnSmooth, value: 'smooth' }], onChange: (v) => set('turnMode', v) },
        { type: 'segment', label: S.snapAngle, value: s.snapDeg, options: [15, 30, 45].map((d) => ({ label: `${d}°`, value: d })), onChange: (v) => set('snapDeg', v) },
        { type: 'toggle', label: S.vignette, value: !!s.vignette, onChange: (v) => set('vignette', v) },
        { type: 'segment', label: S.dominant, value: s.dominant, options: [{ label: S.right, value: 'right' }, { label: S.left, value: 'left' }], onChange: (v) => set('dominant', v) },
        { type: 'slider', label: S.volume, value: s.volume ?? 0.8, onChange: (v) => { set('volume', Math.round(v * 100) / 100); g.audio?.setMasterVolume?.(s.volume); } },
        { type: 'segment', label: S.quality, value: s.quality || 'auto', options: qualityOpts, onChange: (v) => set('quality', v) },
        { type: 'label', box: true, size: 25, color: pending ? '#ffd27a' : undefined,
          text: `${S.qualityNow}: ${QUALITY_LABELS[g.qualityName] || g.qualityName}（${g.qualityName}）  ・  ${S.qualityNote}` },
        { type: 'button', id: 'reload', label: S.reloadNow, style: pending ? 'accent' : 'normal', action: () => ui.reload() },
      ],
      footer: [{ type: 'button', id: 'back', label: S.back, action: () => ui.back() }],
    };
  },

  // ------------------------------------------------------------------ how to play
  howto(ui, st) {
    st.tab = st.tab || (ui.game.rig.isXR ? 'vr' : 'pc');
    const items = [{ type: 'tabs', value: st.tab, options: [{ label: S.tabVR, value: 'vr' }, { label: S.tabPC, value: 'pc' }, { label: S.tabSpells, value: 'spells' }], onChange: (v) => { st.tab = v; } }];
    if (st.tab === 'vr') items.push({ type: 'table', rows: CONTROLS_VR, split: 0.42 });
    else if (st.tab === 'pc') items.push({ type: 'table', rows: CONTROLS_PC, split: 0.42 });
    else {
      items.push({ type: 'spells', list: ui.registry.coreSpells(8) });
      items.push({ type: 'button', id: 'arsenal', label: `全 ${ui.registry.size} 種を「${S.arsenal}」で見る`, style: 'primary', action: () => ui.open('arsenal', { hand: 'right' }) });
    }
    return { id: 'howto', width: 1024, title: S.howto, items, footer: [{ type: 'button', id: 'back', label: S.back, action: () => ui.back() }] };
  },

  // ------------------------------------------------------------------ pause
  pause(ui) {
    const id = ui.game.modes?.current?.id;
    const items = [
      { type: 'button', id: 'resume', label: S.resume, style: 'accent', size: 36, action: () => ui.hideMenu() },
      { type: 'button', id: 'arsenal', label: S.arsenal, glyph: '書', glyphColor: '#f2c46d', align: 'left', action: () => ui.open('arsenal', { hand: 'right' }) },
    ];
    if (id === 'sandbox') items.push({ type: 'button', id: 'sandboxTools', label: S.sandboxTools, glyph: '創', glyphColor: '#9ad07a', action: () => ui.open('sandbox') });
    items.push({ type: 'row', items: [
      { type: 'button', id: 'settings', label: S.settings, action: () => ui.open('settings') },
      { type: 'button', id: 'howto', label: S.howto, action: () => ui.open('howto') },
    ] });
    items.push({ type: 'button', id: 'toTitle', label: S.toTitle, style: 'danger', action: () => ui.startMode('title') });
    return { id: 'pause', width: 860, title: S.pause, subtitle: MODE_NAMES[id] || '', items };
  },

  // ------------------------------------------------------------------ online lobby
  lobby(ui, st) {
    const g = ui.game, net = g.net && !g.net.__null ? g.net : null;
    const state = net?.state || 'offline';
    const code = ui.roomCode();
    st.phase = st.phase || 'menu';
    if (state === 'hosting' || (state === 'connected' && net?.isHost)) st.phase = 'host';
    const items = [{ type: 'label', box: true, size: 26, align: 'center', color: state === 'connected' ? '#7fd38a' : state === 'offline' ? undefined : '#ffd27a',
      text: `${S.state}: ${S.netStates[state] || state}${ui.netText ? `  ・  ${ui.netText}` : ''}` }];
    if (st.phase === 'menu') {
      items.push({ type: 'button', id: 'host', label: S.createRoom, sub: '6文字のコードを友達に伝えます', glyph: '創', glyphColor: '#ffb35a', style: 'primary', h: 100, disabled: !net, action: () => ui.hostRoom(st) });
      items.push({ type: 'button', id: 'join', label: S.joinRoom, sub: 'コードを入力して参加します', glyph: '入', glyphColor: '#8fe3ff', style: 'primary', h: 100, disabled: !net, action: () => { st.phase = 'join'; st.code = ''; } });
      if (!net) items.push({ type: 'label', text: 'ネットワーク機能を準備中です。', size: 24, align: 'center' });
    } else if (st.phase === 'host') {
      items.push({ type: 'code', text: code || '······', placeholder: !code, caption: S.roomCode });
      items.push({ type: 'label', text: S.players, size: 24, bold: true, color: '#f2c46d' });
      items.push({ type: 'players', list: ui.lobbyPlayers() });
      items.push({ type: 'button', id: 'start', label: S.start, style: 'accent', size: 36, action: () => ui.startMode('online') });
    } else if (st.phase === 'join') {
      const c = st.code || '';
      if (state === 'connected' && !net?.isHost) {
        items.push({ type: 'code', text: c || code || '', caption: S.roomCode });
        items.push({ type: 'players', list: ui.lobbyPlayers() });
        items.push({ type: 'label', text: S.waitingHost, size: 26, align: 'center', color: '#ffd27a' });
      } else {
        items.push({ type: 'code', text: (c + '______').slice(0, 6), placeholder: !c, caption: S.enterCode });
        items.push({ type: 'keypad', chars: CODE_CHARS, value: c, canSubmit: c.length === 6 && !!net,
          onKey: (ch) => { if ((st.code || '').length < 6) st.code = (st.code || '') + ch; },
          onBack: () => { st.code = (st.code || '').slice(0, -1); },
          onClear: () => { st.code = ''; },
          onInput: (v) => { st.code = sanitizeCode(v); },
          onSubmit: () => ui.joinRoom(st.code) });
      }
    }
    const footer = [{ type: 'button', id: 'back', label: S.back, action: () => { if (st.phase !== 'menu' && state === 'offline') st.phase = 'menu'; else ui.back(); } }];
    if (state !== 'offline') footer.push({ type: 'button', id: 'leave', label: S.leave, style: 'danger', action: () => { net?.leave?.(); st.phase = 'menu'; } });
    return { id: 'lobby', width: 1024, title: S.lobby, items, footer, poll: true };
  },

  // ------------------------------------------------------------------ sandbox tools
  sandbox(ui, st) {
    const g = ui.game, p = g.player;
    st.tab = st.tab || 'enemy';
    const items = [{ type: 'tabs', value: st.tab, options: [{ label: S.tabSpawnEnemy, value: 'enemy' }, { label: S.tabSpawnBuild, value: 'build' }, { label: S.tabWorld, value: 'world' }], onChange: (v) => { st.tab = v; } }];
    if (st.tab === 'enemy' || st.tab === 'build') {
      const list = st.tab === 'enemy' ? SPAWN_ENEMIES : SPAWN_STRUCTURES;
      items.push({ type: 'grid', cols: 3, cellH: 92, items: list.map((e) => ({
        type: 'button', id: `spawn:${e.id}`, label: e.label, glyph: e.glyph, glyphColor: st.tab === 'enemy' ? '#ff8a6a' : '#d0a060', size: 32,
        action: () => ui.spawn(st.tab === 'enemy' ? 'actor' : 'structure', e.id),
      })) });
      items.push({ type: 'label', text: S.spawnHint, size: 23, align: 'center' });
    } else {
      const grav = g.physics?.world ? Math.round((g.physics.world.gravity.y / WORLD.gravity) * 10) / 10 : 1;
      items.push({ type: 'row', items: [
        { type: 'toggle', label: S.infiniteMana, value: !!p.infiniteMana, onChange: (v) => { p.infiniteMana = v; } },
        { type: 'toggle', label: S.invulnerable, value: !!p.invulnerable, onChange: (v) => { p.invulnerable = v; } },
      ] });
      items.push({ type: 'segment', label: S.gravity, value: grav, options: [1, 0.4, 0].map((v) => ({ label: `${v}`, value: v })), onChange: (v) => { g.physics?.setGravityScale?.(v); } });
      items.push({ type: 'segment', label: S.timeScale, value: g.time.scale, options: [1, 0.5, 0.2].map((v) => ({ label: `×${v}`, value: v })), onChange: (v) => { g.time.scale = v; } });
      items.push({ type: 'toggle', label: S.fireSpread, value: g.fire?.enabled !== false, onChange: (v) => { if (g.fire && !g.fire.__null) g.fire.enabled = v; } });
      items.push({ type: 'segment', label: S.sky, value: g.sky?.mood || 'day', options: SKY_MOODS.map((m) => ({ label: m.label, value: m.id, size: 24 })), onChange: (v) => { g.sky?.setMood?.(v, 2.5); if (g.sky && !g.sky.__null && !g.sky.setMood) g.sky.mood = v; }, h: 72 });
      items.push({ type: 'button', id: 'resetWorld', label: S.resetWorld, style: 'danger', action: () => { g.worldgen?.reset?.(); ui.toast('世界を元に戻しました', 2); } });
    }
    return { id: 'sandbox', width: 1024, title: S.sandboxTools, items,
      footer: [
        { type: 'button', id: 'arsenal', label: S.arsenal, action: () => ui.open('arsenal', { hand: 'right' }) },
        { type: 'button', id: 'back', label: ui.stack.length > 1 ? S.back : S.close, action: () => ui.back() },
      ] };
  },

  // ------------------------------------------------------------------ result
  result(ui, st) {
    const btns = (st.buttons && st.buttons.length ? st.buttons : [
      { label: S.retry, action: 'retry' }, { label: S.toTitle, action: 'title' },
    ]).map((b, i) => ({ type: 'button', id: `result:${i}`, label: b.label, style: i === 0 ? 'accent' : 'normal', action: () => ui.resultAction(b.action) }));
    return {
      id: 'result', width: 900, title: st.title || '結果', subtitle: st.subtitle || '',
      items: [
        ...(st.lines || []).map((ln) => ({ type: 'label', text: String(ln), size: 30, align: 'center', color: '#f4ecdc' })),
        { type: 'gap', h: 6 },
        btns.length > 2 ? { type: 'grid', cols: 2, items: btns } : { type: 'row', items: btns },
      ],
    };
  },

  // ------------------------------------------------------------------ arsenal browser 「魔導書・武具庫」
  arsenal(ui, st) {
    const reg = ui.registry;
    const kinds = reg.kinds();
    if (!st.kind || !kinds.some((k) => k.id === st.kind)) st.kind = kinds[0]?.id || 'spell';
    st.hand = st.hand || 'right';
    st.favHand = st.favHand || st.hand;
    st.page = st.page || 0;
    const cats = reg.categoriesOf(st.kind);
    if (st.cat && !cats.includes(st.cat)) st.cat = null;
    const list = reg.filtered(st.kind, st.cat || null);
    const pages = Math.max(1, Math.ceil(list.length / PER_PAGE));
    if (st.page >= pages) st.page = pages - 1;
    if (st.sel === undefined) st.sel = reg.equippedId(st.hand) || list[0]?.id || null;
    const sel = reg.get(st.sel);
    const eqL = reg.equippedId('left'), eqR = reg.equippedId('right');
    const favL = reg.favorites('left'), favR = reg.favorites('right');
    const favSet = st.favHand === 'left' ? favL : favR;
    // only the current page is materialised (lazy)
    const cards = [];
    for (let i = st.page * PER_PAGE; i < Math.min(list.length, (st.page + 1) * PER_PAGE); i++) {
      const d = list[i];
      cards.push({ id: d.id, glyph: d.glyph, color: d.color, name: d.name, rarity: d.rarity || 1, cost: d.cost, ult: !!d.ult,
        selected: d.id === st.sel, equippedL: d.id === eqL, equippedR: d.id === eqR, fav: favL.includes(d.id) || favR.includes(d.id) });
    }
    const total = reg.size;
    const tags = sel ? `${reg.kindLabel(sel.kind || 'spell')} ・ ${reg.categoryLabel(sel.category)}${sel.twoHanded ? ' ・ 両手' : ''}` : '';
    const favHandLabel = st.favHand === 'left' ? S.leftHand : S.rightHand;
    return {
      id: 'arsenal', width: 1440, title: S.arsenalTitle, badge: `${S.count} ${total} / ${Math.max(150, total)}`,
      badgeLeft: reg.isFallback ? '基本魔法のみ' : '',
      items: [
        { type: 'tabs', value: st.kind, options: KINDS.map((k) => ({ label: `${k.label}  ${reg.kindCount(k.id)}`, value: k.id })),
          onChange: (v) => { st.kind = v; st.cat = null; st.page = 0; } },
        { type: 'chips', value: st.cat || '*', options: [{ label: S.all, value: '*' }, ...cats.map((c) => ({ label: reg.categoryLabel(c), value: c }))],
          onChange: (v) => { st.cat = v === '*' ? null : v; st.page = 0; } },
        { type: 'split', ratio: 0.6, gap: 30,
          left: [
            { type: 'cards', cols: CARDS_COLS, rows: CARDS_ROWS, cards, empty: S.noEntries, onPick: (id) => { st.sel = id; } },
            { type: 'pager', page: st.page, pages, onPrev: () => { st.page = Math.max(0, st.page - 1); }, onNext: () => { st.page = Math.min(pages - 1, st.page + 1); } },
          ],
          right: [
            { type: 'detail', def: sel, tags, empty: S.selectCard, h: 300 },
            { type: 'row', items: [
              { type: 'button', id: 'equipR', label: S.equipRight, style: 'accent', size: 28, disabled: !sel, action: () => ui.equipFromArsenal('right', st.sel) },
              { type: 'button', id: 'equipL', label: S.equipLeft, style: 'accent', size: 28, disabled: !sel, action: () => ui.equipFromArsenal('left', st.sel) },
            ] },
            { type: 'slots', label: `${S.favSlots}（${favHandLabel}）— 枠を選んで登録`, highlight: sel ? favSet.indexOf(sel.id) : -1,
              slots: favSet.map((id) => { const d = reg.get(id); return d ? { glyph: d.glyph, color: d.color, name: d.name } : null; }),
              onPick: (i) => { if (sel) { reg.setFavorite(st.favHand, i, sel.id); ui.toast(`${favHandLabel}の枠${i + 1}に「${sel.name}」`, 1.6); } } },
            { type: 'row', items: [
              { type: 'segment', value: st.favHand, options: [{ label: S.rightHand, value: 'right' }, { label: S.leftHand, value: 'left' }], onChange: (v) => { st.favHand = v; } },
              { type: 'button', id: 'fav', label: S.addFavorite, size: 27, disabled: !sel, action: () => {
                const slot = reg.addFavorite(st.favHand, sel.id);
                ui.toast(slot < 0 ? S.alreadyFav : `${S.favAdded}（${favHandLabel} 枠${slot + 1}）`, 1.6);
              } },
            ] },
          ] },
      ],
      footer: [{ type: 'button', id: 'back', label: ui.stack.length > 1 ? S.back : S.close, action: () => ui.back() }],
    };
  },
};

export function sanitizeCode(v) {
  let out = '';
  for (const ch of String(v || '').toUpperCase()) if (CODE_CHARS.includes(ch) && out.length < 6) out += ch;
  return out;
}

export { RARITY, PER_PAGE };
