// Menu screens as declarative specs. Each builder returns a plain object consumed by Panel (VR canvas)
// and FlatUI (DOM). Callbacks mutate game state and then the UI rebuilds the spec (ui.refresh()), so a
// screen redraws only when its content actually changed. `st` is the per-screen state kept on the stack.
import { S, KINDS, CONTROLS_VR, CONTROLS_PC, SPAWN_ENEMIES, SPAWN_STRUCTURES, SKY_MOODS, CODE_CHARS, MODE_NAMES, RARITY } from './strings.js';
import { QUALITY_LABELS, WORLD } from '../core/config.js';
import { GORE_LEVELS, levelOf, legacyDismember } from '../gore/levels.js';
import { GORE_LEVEL_KEYS } from './strings.js';
import { CHALLENGES, MEDALS as CH_MEDALS } from '../modes/challenges/common.js';
import { PUZZLES } from '../modes/challenges/Forbidden.js';
import { CATALOGUE } from '../arsenal/catalogue.js';

const CARDS_COLS = 4, CARDS_ROWS = 3, PER_PAGE = CARDS_COLS * CARDS_ROWS;
// arsenal book at ~300 entries: catalogue size per kind (badge 「魔法 70 / 150」; entries without a content def are
// not registered, so they never show as cards) and a compact card height once the category chips wrap to 2 rows
const CAT_KIND_TOTAL = CATALOGUE.reduce((m, e) => { m[e.kind] = (m[e.kind] || 0) + 1; return m; }, {});
const CHIPS_ONE_ROW = 11;   // chips (incl. すべて) that fit one row of the 1440 px VR panel with their counts
const MODE_GLYPHS = { sandbox: ['砕', '#ff8a3d'], pve: ['守', '#8fe3ff'], duel: ['決', '#ff5a6a'], online: ['繋', '#c9b8ff'] };
const EXTRA_MODES = [{ id: 'tutorial', glyph: '習', color: '#9ad07a' }, { id: 'challenge', glyph: '試', color: '#f2c46d' }];
const hasProgress = (g) => !!(g.progress && !g.progress.__null && typeof g.progress.summary === 'function');
const ACH_PER_PAGE = 9;
const NAME_MAX = 12;   // = NAME_MAX in src/net/protocol.js
const AVATAR_LABEL = '自分の姿（オンライン対戦・倒れたときの体）', NAME_LABEL = 'オンラインでの名前', NAME_DEFAULT = 'まほうつかい', NAME_CAPTION = '最大12文字（空欄なら既定の名前）';
// record keys → player-facing names (challenge ids and 禁術縛り puzzle ids come from their own tables)
const REC_NAMES = Object.assign({ wrecker: '壊し屋', targets: '的当て', endless: '無限迎撃', colossus: '巨像討伐', serpent: '天蛇討伐', forbidden: '禁術縛り' },
  Object.fromEntries(CHALLENGES.map((c) => [c.id, c.name])), Object.fromEntries(PUZZLES.map((pz) => [pz.id, `「${pz.name}」`])));
const DIFF_NAMES = { easy: 'やさしい', normal: 'ふつう', hard: 'むずかしい', extreme: 'きわみ' };
const MEDALS = ['—', ...CH_MEDALS.map((m) => m.label)];   // stored medal records are 1..4 (= 銅 銀 金 極)
const num = (v) => (typeof v === 'number' ? (Math.abs(v) >= 1000 ? Math.round(v).toLocaleString('ja-JP') : `${Math.round(v * 100) / 100}`) : String(v));
const clock = (v) => { const t = Math.max(0, +v || 0), m = Math.floor(t / 60), sec = t - m * 60; return `${m}:${sec < 10 ? '0' : ''}${sec.toFixed(1)}`; };
/** Player-facing row for a saved record key (null = not shown). */
function recordRow(key, v) {
  const p = String(key).split(':'), f = p[p.length - 1];
  if (key === 'duel:ladder') return ['決闘 ・ 倒した魔導士', `${num(v)} 人`];
  if (key === 'duel:streak') return ['決闘 ・ 最多連勝', num(v)];
  if (key === 'tutorial:done') return ['修練場', '修了'];
  if (p[0] === 'challenge') {
    const n = p.slice(1, -1).map((k) => REC_NAMES[k] || k).join(' ').replace(/ 「/g, '「');
    if (f === 'medal') return [`試練 ・ ${n} ・ 勲章`, MEDALS[v] || num(v)];
    if (f === 'time') return [`試練 ・ ${n} ・ 最速`, clock(v)];
    return [`試練 ・ ${n} ・ 最高点`, num(v)];
  }
  if (p.length === 3 && DIFF_NAMES[p[1]]) {
    if (f === 'rank') return null;
    const n = `${MODE_NAMES[p[0]] || p[0]}（${DIFF_NAMES[p[1]]}）`;
    return f === 'wave' ? [`${n} ・ 到達した波`, num(v)] : [`${n} ・ 最高点`, num(v)];
  }
  return [key, num(v)];
}

// ------------------------------------------------------------------ gore level (settings.gore, design gore.md 2.14)
/** Apply a gore level now (game.gore.setLevel persists it; fallback when the gore system failed to load). */
function applyGore(g, v) {
  const gr = g.gore && !g.gore.__null ? g.gore : null;
  if (gr && typeof gr.setLevel === 'function') { gr.setLevel(v); return; }
  g.settings.gore = v; g.settings.dismember = legacyDismember(v); g.saveSettings?.();
}
/** The 4-way gore row + note of the shown level (+ online note) + the confirm step for 最大. apply(v) commits a choice. */
function goreRows(ui, st, cur, apply) {
  const g = ui.game, net = g.net && !g.net.__null ? g.net : null;
  const items = [
    { type: 'segment', id: 'gore', label: S.gore, value: cur, options: GORE_LEVELS.map((lv) => ({ label: S[GORE_LEVEL_KEYS[lv][0]], value: lv })),
      onChange: (v) => { if (v === 'max' && cur !== 'max') { st.goreConfirm = true; return; } st.goreConfirm = false; apply(v); } },
  ];
  if (st.goreConfirm) {
    items.push({ type: 'label', box: true, text: S.goreConfirmMax, size: 25, align: 'center', color: '#ffd27a' });
    items.push({ type: 'row', items: [
      { type: 'button', id: 'goreMaxYes', label: S.yes, style: 'danger', size: 28, action: () => { st.goreConfirm = false; apply('max'); } },
      { type: 'button', id: 'goreMaxNo', label: S.goreCancel, size: 28, action: () => { st.goreConfirm = false; } },
    ] });
  } else items.push({ type: 'label', id: 'goreNote', text: S[GORE_LEVEL_KEYS[cur][1]], size: 23, align: 'center', color: 'rgba(244,236,220,0.6)' });
  if (net && net.inSession) items.push({ type: 'label', text: S.goreOnlineNote, size: 22, align: 'center', color: 'rgba(244,236,220,0.5)' });
  return items;
}
/** One-time notice before the first game (settings.goreSeen): the level is chosen before anything is cut. */
function goreFirstRun(ui, st) {
  const g = ui.game;
  st.goreSel = st.goreSel || levelOf(g);
  return {
    id: 'goreFirst', width: 1024, title: S.gore,
    items: [
      { type: 'label', box: true, text: S.goreFirstRun, size: 27, align: 'center' },
      ...goreRows(ui, st, st.goreSel, (v) => { st.goreSel = v; }),
      { type: 'button', id: 'goreDecide', label: S.goreDecide, style: 'accent', size: 32, action: () => {
        applyGore(g, st.goreSel);
        g.settings.goreSeen = true; g.saveSettings?.();
      } },
    ],
  };
}

export const SCREENS = {
  // ------------------------------------------------------------------ main menu
  main(ui, st = {}) {
    const g = ui.game;
    if (!g.settings.goreSeen && !g.testMode) return goreFirstRun(ui, st);
    const has = (id) => !!g.modes?.has?.(id);
    let tutorialDone = !!g.modes?.record?.('tutorial:done');
    try { tutorialDone = tutorialDone || !!localStorage.getItem('magia-tutorial-done'); } catch (e) { /* storage unavailable */ }
    const extra = EXTRA_MODES.filter((e) => has(e.id)).map((e) => ({
      type: 'button', id: e.id, label: S[e.id], sub: e.id === 'tutorial' ? (tutorialDone ? S.tutorialSubDone : S.tutorialSub) : S[`${e.id}Sub`],
      glyph: e.glyph, glyphColor: e.color, style: e.id === 'tutorial' && !tutorialDone ? 'accent' : 'primary', h: 88, size: 30, action: () => ui.startMode(e.id),
    }));
    const mode = (id) => ({
      type: 'button', id, label: S[id], sub: S[`${id}Sub`], glyph: MODE_GLYPHS[id][0], glyphColor: MODE_GLYPHS[id][1], style: 'primary', h: extra.length ? 92 : 100,
      action: () => (id === 'online' ? ui.open('lobby') : ui.startMode(id)),
    });
    return {
      id: 'main', width: 1024, hero: true, title: S.gameTitle, subtitle: S.gameSubtitle, tagline: S.tagline,
      items: [
        mode('sandbox'), mode('pve'), mode('duel'), mode('online'),
        ...(extra.length ? [{ type: 'row', items: extra }] : []),
        { type: 'gap', h: 2 },
        { type: 'row', items: [
          { type: 'button', id: 'arsenal', label: S.arsenal, size: 28, flex: 1.4, action: () => ui.open('arsenal', { hand: 'right' }) },
          ...(hasProgress(g) ? [{ type: 'button', id: 'records', label: S.records, size: 28, action: () => ui.open('records') }] : []),
          { type: 'button', id: 'settings', label: S.settings, size: 28, action: () => ui.open('settings') },
          { type: 'button', id: 'howto', label: S.howto, size: 28, action: () => ui.open('howto') },
        ] },
        { type: 'label', text: `v${g.version || ''}  ・  ${g.rig.isXR ? 'メニューを指してトリガーで決定' : 'クリックで決定'}`, size: 22, align: 'center', color: 'rgba(244,236,220,0.45)' },
      ],
    };
  },

  // ------------------------------------------------------------------ settings
  settings(ui, st) {
    const g = ui.game, s = g.settings;
    const set = (k, v) => { s[k] = v; if (ui.saveSettingsSoon) ui.saveSettingsSoon(); else g.saveSettings?.(); };   // deferred while dragging a slider
    st.tab = st.tab || 'play';
    const items = [{ type: 'tabs', value: st.tab, options: [{ label: S.tabPlay, value: 'play' }, { label: S.tabAV, value: 'av' }, { label: S.tabData, value: 'data' }], onChange: (v) => { st.tab = v; st.confirm = false; } }];
    if (st.tab === 'play') {
      items.push(
        { type: 'segment', label: S.turn, value: s.turnMode, options: [{ label: S.turnSnap, value: 'snap' }, { label: S.turnSmooth, value: 'smooth' }], onChange: (v) => set('turnMode', v) },
        { type: 'segment', label: S.snapAngle, value: s.snapDeg, options: [15, 30, 45].map((d) => ({ label: `${d}°`, value: d })), onChange: (v) => set('snapDeg', v) },
        { type: 'toggle', label: S.vignette, value: !!s.vignette, onChange: (v) => set('vignette', v) },
        { type: 'segment', label: S.dominant, value: s.dominant, options: [{ label: S.right, value: 'right' }, { label: S.left, value: 'left' }],
          onChange: (v) => {
            // swapping hands carries the equipped pair across, so the main spell stays in the dominant hand
            if (v !== s.dominant && ui.registry) {
              const reg = ui.registry, a = reg.equippedId('left'), b = reg.equippedId('right');
              if (a) reg.equip('right', a);
              if (b) reg.equip('left', b);
            }
            set('dominant', v);
          } },
        { type: 'toggle', label: S.seated, value: !!s.seated, onChange: (v) => set('seated', v) },
        ...goreRows(ui, st, levelOf(g), (v) => applyGore(g, v)),
      );
      // the local player's body (lethal-cut corpse, what online peers see) and online display name
      const presets = Array.isArray(g.avatars?.presets) ? g.avatars.presets : [];
      if (presets.length) {
        const cur = (s.avatar && typeof s.avatar === 'object' ? s.avatar.preset : s.avatar) || 'apprentice';
        items.push(
          { type: 'label', text: AVATAR_LABEL, size: 24, bold: true, color: '#f2c46d' },
          { type: 'chips', value: cur, options: presets.map((p) => ({ label: p.name || p.id, value: p.id })),
            onChange: (v) => { set('avatar', v); g.avatars?.preload?.([v]); } },
        );
      }
      items.push({ type: 'button', id: 'playerName', label: `${NAME_LABEL}: ${s.playerName || NAME_DEFAULT}`, size: 28, action: () => ui.open('name') });
    } else if (st.tab === 'av') {
      const qualityOpts = Object.keys(QUALITY_LABELS).map((k) => ({ label: QUALITY_LABELS[k], value: k }));
      const pending = (s.quality || 'auto') !== 'auto' ? s.quality !== g.qualityName : false;
      items.push(
        { type: 'slider', label: S.volume, value: s.volume ?? 0.8, onChange: (v) => { set('volume', Math.round(v * 100) / 100); g.audio?.setMasterVolume?.(s.volume); } },
        { type: 'slider', label: S.musicVolume, value: s.musicVolume ?? 0.6, onChange: (v) => set('musicVolume', Math.round(v * 100) / 100) },
        { type: 'segment', label: S.quality, value: s.quality || 'auto', options: qualityOpts, onChange: (v) => set('quality', v) },
        { type: 'label', box: true, size: 25, color: pending ? '#ffd27a' : undefined,
          text: `${S.qualityNow}: ${QUALITY_LABELS[g.qualityName] || g.qualityName}（${g.qualityName}）  ・  ${S.qualityNote}` },
        { type: 'button', id: 'reload', label: S.reloadNow, style: pending ? 'accent' : 'normal', action: () => ui.reload() },
      );
    } else {
      const pr = hasProgress(g) ? g.progress : null, sum = pr ? pr.summary() : null;
      items.push({ type: 'label', box: true, size: 26, align: 'center',
        text: sum ? `位階 ${sum.rank.level}「${sum.rank.title}」 ・ 実績 ${sum.achievements.done}/${sum.achievements.total} ・ 使用済み ${sum.tried.count}/${sum.tried.total}` : S.noSave });
      if (pr) {
        items.push({ type: 'button', id: 'records', label: S.records, action: () => ui.open('records') });
        items.push({ type: 'label', text: S.wipeNote, size: 23, align: 'center', color: 'rgba(244,236,220,0.6)' });
        items.push({ type: 'button', id: 'wipe', label: st.confirm ? S.wipeConfirm : S.wipe, style: 'danger', action: () => {
          if (!st.confirm) { st.confirm = true; return; }
          st.confirm = false;
          try { pr.reset?.(); ui.toast(S.wiped, 2); } catch (e) { g.reportError?.('progress.reset', e); }
        } });
        if (st.confirm) items.push({ type: 'button', id: 'wipeCancel', label: S.cancel, action: () => { st.confirm = false; } });
      }
    }
    return { id: 'settings', width: 1024, title: S.settings, items, footer: [{ type: 'button', id: 'back', label: S.back, action: () => ui.back() }] };
  },

  // ------------------------------------------------------------------ online display name entry
  name(ui, st) {
    const g = ui.game, s = g.settings;
    if (st.value == null) st.value = sanitizePlayerName(s.playerName || '');
    const v = st.value;
    const save = () => { s.playerName = sanitizePlayerName(st.value); g.saveSettings?.(); ui.back(); };
    return {
      id: 'name', width: 1024, title: NAME_LABEL,
      items: [
        { type: 'label', box: true, size: 44, bold: true, align: 'center', color: v ? '#fff1cf' : 'rgba(244,236,220,0.4)', text: v || NAME_DEFAULT },
        { type: 'label', text: NAME_CAPTION, size: 23, align: 'center', color: 'rgba(244,236,220,0.6)' },
        { type: 'keypad', chars: CODE_CHARS, value: v, canSubmit: true, free: true, maxLen: NAME_MAX, submitLabel: S.save || '決定', inputKey: 'playername',
          onKey: (ch) => { if (Array.from(st.value || '').length < NAME_MAX) st.value = (st.value || '') + ch; },
          onBack: () => { st.value = Array.from(st.value || '').slice(0, -1).join(''); },
          onClear: () => { st.value = ''; },
          onInput: (t) => { st.value = sanitizePlayerName(t, false); },
          onSubmit: save },
      ],
      footer: [{ type: 'button', id: 'back', label: S.back, action: () => ui.back() }],
    };
  },

  // ------------------------------------------------------------------ records / achievements / mastery 「記録・実績」
  records(ui, st) {
    const g = ui.game, pr = hasProgress(g) ? g.progress : null;
    const footer = [{ type: 'button', id: 'back', label: ui.stack.length > 1 ? S.back : S.close, action: () => ui.back() }];
    if (!pr) return { id: 'records', width: 1024, title: S.records, items: [{ type: 'label', text: S.noSave, size: 28, align: 'center' }], footer };
    st.tab = st.tab || 'ach';
    st.page = st.page || 0;
    const sum = pr.summary(), r = sum.rank;
    const items = [
      { type: 'label', box: true, size: 27, align: 'center', color: '#f2c46d',
        text: `位階 ${r.level}「${r.title}」  ${r.max ? 'MAX' : `${num(r.into)} / ${num(r.need)} XP`}  ・  実績 ${sum.achievements.done}/${sum.achievements.total}  ・  使用済み ${sum.tried.count}/${sum.tried.total}` },
      { type: 'tabs', value: st.tab, options: [{ label: S.tabAch, value: 'ach' }, { label: S.tabMastery, value: 'mastery' }, { label: S.tabRecords, value: 'rec' }], onChange: (v) => { st.tab = v; st.page = 0; } },
    ];
    let rows;
    if (st.tab === 'ach') {
      rows = pr.achievementList().sort((a, b) => (b.done ? 1 : 0) - (a.done ? 1 : 0)).map((a) => [
        `${a.done ? '✔ ' : '・ '}${a.name}`,
        a.done || !(a.goal > 1) ? a.desc : `${a.desc}（${num(Math.min(a.value || 0, a.goal))}/${num(a.goal)}）`,
      ]);
    } else if (st.tab === 'mastery') {
      rows = pr.masteryList().filter((m) => m.tried || m.uses + m.kills > 0).sort((a, b) => b.stars - a.stars || b.uses + b.kills * 5 - (a.uses + a.kills * 5))
        .map((m) => [m.name, `${'★'.repeat(m.stars)}${'☆'.repeat(Math.max(0, 5 - m.stars))}  使用 ${num(m.uses)} ・ 撃破 ${num(m.kills)} ・ 破壊 ${num(m.broken)}`]);
    } else {
      rows = Object.keys(pr.records || {}).sort().map((k) => recordRow(k, pr.records[k])).filter(Boolean);
    }
    const pages = Math.max(1, Math.ceil(rows.length / ACH_PER_PAGE));
    if (st.page >= pages) st.page = pages - 1;
    const view = rows.slice(st.page * ACH_PER_PAGE, (st.page + 1) * ACH_PER_PAGE);
    if (view.length) items.push({ type: 'table', rows: view, split: st.tab === 'ach' ? 0.36 : 0.44, rowH: 58 });
    else items.push({ type: 'label', text: st.tab === 'mastery' ? S.noMastery : S.noRecords, size: 27, align: 'center' });
    if (pages > 1) items.push({ type: 'pager', page: st.page, pages, onPrev: () => { st.page = Math.max(0, st.page - 1); }, onNext: () => { st.page = Math.min(pages - 1, st.page + 1); } });
    return { id: 'records', width: 1240, title: S.records, items, footer };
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
      ...(hasProgress(ui.game) ? [{ type: 'button', id: 'records', label: S.records, action: () => ui.open('records') }] : []),
    ] });
    if (id === 'tutorial') items.push({ type: 'button', id: 'skipStep', label: S.skipStep, action: () => { ui.hideMenu(); ui.game.modes?.current?.skipStep?.(); } });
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
    const reg = ui.registry, pr = hasProgress(ui.game) ? ui.game.progress : null;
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
        selected: d.id === st.sel, equippedL: d.id === eqL, equippedR: d.id === eqR, fav: favL.includes(d.id) || favR.includes(d.id),
        stars: pr ? pr.mastery(d.id).stars : 0, isNew: pr ? !!pr.isNew?.(d.id) : false });
    }
    const total = reg.size, kindN = reg.kindCount(st.kind), kindMax = Math.max(CAT_KIND_TOTAL[st.kind] || 0, kindN);
    const catTotal = Math.max(CATALOGUE.length, total);
    const first = list.length ? st.page * PER_PAGE + 1 : 0, last = Math.min(list.length, (st.page + 1) * PER_PAGE);
    const selM = pr && sel ? pr.mastery(sel.id) : null;
    const tags = sel ? `${reg.kindLabel(sel.kind || 'spell')} ・ ${reg.categoryLabel(sel.category)}${sel.twoHanded ? ' ・ 両手' : ''}${selM && selM.uses + selM.kills > 0 ? ` ・ ${'★'.repeat(selM.stars)}${'☆'.repeat(Math.max(0, 5 - selM.stars))} 使用${num(selM.uses)}` : ''}` : '';
    const favHandLabel = st.favHand === 'left' ? S.leftHand : S.rightHand;
    return {
      id: 'arsenal', width: 1440, title: S.arsenalTitle, badge: `${S.count} ${reg.kindLabel(st.kind)} ${kindN} / ${kindMax}  ・  ${S.all} ${total} / ${catTotal}${pr ? `  ・  ${S.tried} ${pr.triedCount?.() ?? 0}` : ''}`,
      badgeLeft: reg.isFallback ? '基本魔法のみ' : '',
      items: [
        { type: 'tabs', value: st.kind, options: KINDS.map((k) => ({ label: `${k.label}  ${reg.kindCount(k.id)}`, value: k.id })),
          onChange: (v) => { st.kind = v; st.cat = null; st.page = 0; } },
        { type: 'chips', value: st.cat || '*', options: [{ label: `${S.all} ${kindN}`, value: '*' }, ...cats.map((c) => ({ label: `${reg.categoryLabel(c)} ${reg.filtered(st.kind, c).length}`, value: c }))],
          onChange: (v) => { st.cat = v === '*' ? null : v; st.page = 0; } },
        { type: 'split', ratio: 0.6, gap: 30,
          left: [
            { type: 'cards', cols: CARDS_COLS, rows: CARDS_ROWS, cardH: cats.length + 1 > CHIPS_ONE_ROW ? 176 : 192, cards, empty: S.noEntries, onPick: (id) => { st.sel = id; } },
            { type: 'pager', page: st.page, pages, caption: S.pageRange(first, last, list.length), onPrev: () => { st.page = Math.max(0, st.page - 1); }, onNext: () => { st.page = Math.min(pages - 1, st.page + 1); } },
          ],
          right: [
            { type: 'detail', def: sel, tags, empty: S.selectCard, h: cats.length + 1 > CHIPS_ONE_ROW ? 306 : 352 }, // 2 chip rows: 3 description lines, panel stays < 1.15 m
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

/** Display name as stored in settings.playerName ('' = the default name). Net sanitizes again before sending. */
export function sanitizePlayerName(v, trim = true) {
  let t = String(v ?? '').replace(/[\p{C}<>&"'`\\]/gu, '').replace(/\s+/gu, ' ');
  if (trim) t = t.trim();
  return Array.from(t).slice(0, NAME_MAX).join('');
}

export function sanitizeCode(v) {
  let out = '';
  for (const ch of String(v || '').toUpperCase()) if (CODE_CHARS.includes(ch) && out.length < 6) out += ch;
  return out;
}

export { RARITY, PER_PAGE };
