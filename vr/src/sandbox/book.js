// Spawn book 召喚書 and the sandbox / reset screens (design sandbox.md 2.5, 2.6.2; package SB4 + the UI of SB8).
// Screens are declarative specs like src/ui/Menus.js (rendered by Panel in VR and FlatUI on desktop) and are merged
// into SCREENS by Menus.js (registerScreens). Everything goes through the public APIs of game.sandbox (sbcore),
// game.worldgen.resetWorld (sbworld) and game.modes; nothing here runs per frame (builders run on UI refresh only).
//
//   sbx_book   categories (tabs) / subs (chips) / cards 12 per page / options (count, team, AI, hp, level, elite,
//              formation, entry params) / 指して置く (arm the placer) / 目の前に置く / battle row / footer
//   sbx_clear  clear groups (enemies, allies, objects, pick-ups, debris, all with a confirmation) + link to reset
//   sbx_world  the old world tab (mana, invulnerable, gravity, time scale, fire, sky) + 場所 (restart on a map)
//   sbx_reset  地形だけ / 建物だけ / すべて / 自分のまわり (8 / 16 / 32 m) + 置いたものも消す / 敵・味方も消す
//   sandbox    legacy id: forwards to sbx_book (tab enemy / build) or sbx_world (tab world)
import * as THREE from 'three';
import { S, MAP_NAMES, RESET_TEXT, SKY_MOODS } from '../ui/strings.js';
import { WORLD } from '../core/config.js';
import { SBX } from './tune.js';
import { layoutIds, getLayout } from '../world/layouts/index.js';
import { presetRows } from './presetPane.js';   // SB7 編成 pane

const T = S.sbx;
const COLS = 4, ROWS = 3, PER_PAGE = COLS * ROWS;
const CAT_COLORS = { enemy: '#ff8a6a', fighter: '#ffb35a', object: '#d0a060', weapon: '#f2c46d', target: '#e6d7a8', preset: '#c9b8ff' };
const TEAM_COLORS = { enemy: '#ff7a5a', player: '#7ad8ff', red: '#ff6a8a', blue: '#7a9dff', dummy: '#d8c8a0' };
const ELITE_IDS = ['burning', 'freezing', 'shocking', 'armored', 'splitting'];
const MAX_MAP_SEGMENTS = 4;
const live = (s) => (s && !s.__null ? s : null);

// ====================================================================================================== helpers
function sandboxOf(g) { const s = live(g.sandbox); return s && s.registry && typeof s.placeAt === 'function' ? s : null; }
function online(g) { const n = live(g.net); return g.modes?.current?.id === 'online' || !!(n && (n.active || n.inSession)); }

/** Per-session UI memory kept on the sandbox system (not persisted): last category / sub / page / selection / options. */
function memOf(sbx) {
  if (!sbx.ui) sbx.ui = { cat: null, sub: {}, page: {}, sel: {}, opts: {}, last: null };
  return sbx.ui;
}

/** 開戦まで待機: settings.sbxHold 'auto' = on in the arena; applied once per mode run (the footer toggle overrides it). */
export function holdDefault(g) {
  const s = g.settings?.sbxHold || 'auto';
  if (s === 'on') return true;
  if (s === 'off') return false;
  return live(g.worldgen)?.layout === 'arena';
}
function syncHold(g, sbx) {
  const m = g.modes?.current || null;
  if (sbx._holdMode !== m) { sbx._holdMode = m; sbx.holdUntilStart = holdDefault(g); }
}

/** Map choices for the 「場所」 rows: village, arena, then mod layouts (at most 4 segments). */
export function mapOptions(g) {
  const wg = live(g.worldgen);
  let ids = [];
  try { ids = layoutIds(); } catch (e) { ids = ['village']; }
  if (wg && typeof wg.hasLayout === 'function') ids = ids.filter((id) => wg.hasLayout(id));
  return ids.slice(0, MAX_MAP_SEGMENTS).map((id) => ({ label: mapName(id), value: id }));
}
export function mapName(id) {
  if (MAP_NAMES[id]) return id === 'village' ? '村' : MAP_NAMES[id];
  const L = getLayout(id);
  return (L && (L.name || L.label)) || id;
}

/** Current options of a category, clamped for the entry (exactly what placeAt / arm receive). */
function optsFor(sbx, entry, cat) {
  const mem = memOf(sbx), raw = mem.opts[cat] || (mem.opts[cat] = {});
  return sbx.registry.cleanOpts(entry, raw);
}
function setOpt(sbx, cat, key, v) {
  const mem = memOf(sbx), raw = mem.opts[cat] || (mem.opts[cat] = {});
  raw[key] = v;
}
function setPar(sbx, cat, key, v) {
  const mem = memOf(sbx), raw = mem.opts[cat] || (mem.opts[cat] = {});
  raw.par = Object.assign({}, raw.par, { [key]: v });
}

/** Arm the placer with an entry and close the menu (time resumes; the player points and places). */
function armEntry(ui, sbx, entry, opts) {
  const mem = memOf(sbx);
  mem.last = { id: entry.id, opts: Object.assign({}, opts, { par: Object.assign({}, opts.par) }) };
  ui.hideMenu();
  const ok = sbx.arm(entry.id, opts);
  if (!ok) ui.sound?.('ui_error', 0.6);
  return ok;
}

/** Immediate placement at the legacy point (about 8 m ahead), the book stays open. */
function placeFront(ui, sbx, entry, opts) {
  const g = ui.game, mem = memOf(sbx);
  const pos = typeof ui._spawnPoint === 'function' ? ui._spawnPoint(new THREE.Vector3()) : g.player.position.clone();
  const head = g.rig.head;
  const yaw = Math.atan2(-(head.x - pos.x), -(head.z - pos.z));     // face the player
  mem.last = { id: entry.id, opts: Object.assign({}, opts, { par: Object.assign({}, opts.par) }) };
  const id = sbx.placeAt(entry.id, pos, yaw, Object.assign({}, opts, { now: true }));
  if (id) ui.toast(T.placedFront(opts.count > 1 ? `${entry.name} ×${opts.count}` : entry.name), 1.4);
  return id;
}

/** Re-arm the last entry with its last options (もう一度). */
export function armAgain(ui) {
  const sbx = sandboxOf(ui.game);
  const last = sbx && memOf(sbx).last;
  const e = last && sbx.registry.get(last.id);
  if (!e) { ui.toast(T.nothingAgain, 1.4); return false; }
  return armEntry(ui, sbx, e, last.opts);
}

function cardColor(g, e) {
  if (e.arsenalId) { const d = g.spells?.defs?.get?.(e.arsenalId); if (d && d.color) return d.color; }
  return CAT_COLORS[e.cat] || '#f2c46d';
}

/** A stepper row: [−] label value [＋]. */
function stepper(id, label, value, min, max, onChange) {
  return { type: 'row', gap: 8, items: [
    { type: 'button', id: `${id}-`, label: '−', size: 30, h: 60, flex: 0.7, disabled: value <= min, action: () => onChange(Math.max(min, value - 1)) },
    { type: 'button', id: `${id}=`, label: `${label} ${value}`, size: 26, h: 60, flex: 1.5, style: 'ghost' },
    { type: 'button', id: `${id}+`, label: '＋', size: 30, h: 60, flex: 0.7, disabled: value >= max, action: () => onChange(Math.min(max, value + 1)) },
  ] };
}

// ====================================================================================================== sbx_book
function bookScreen(ui, st) {
  const g = ui.game, sbx = sandboxOf(g);
  const back = { type: 'button', id: 'back', label: ui.stack.length > 1 ? S.back : S.close, action: () => ui.back() };
  if (!sbx) return { id: 'sbx_book', width: 1024, title: T.book, items: [{ type: 'label', text: T.unavailable, size: 28, align: 'center' }], footer: [back] };
  if (!st.synced) { st.synced = true; sbx.sync(); syncHold(g, sbx); }
  const reg = sbx.registry, mem = memOf(sbx);
  const cats = reg.categories();
  if (!cats.length) return { id: 'sbx_book', width: 1024, title: T.book, items: [{ type: 'label', text: T.unavailable, size: 28, align: 'center' }], footer: [back] };
  if (!mem.cat || !cats.some((c) => c.id === mem.cat)) mem.cat = cats[0].id;
  const cat = cats.find((c) => c.id === mem.cat);
  // sub chips: only subs that have something to show
  const subs = cat.subs.map((s) => ({ s, n: reg.visible(cat.id, s.id, g).length })).filter((x) => x.n > 0);
  let sub = mem.sub[cat.id] ?? null;
  if (sub && !subs.some((x) => x.s.id === sub)) sub = mem.sub[cat.id] = null;
  const list = reg.visible(cat.id, sub, g);
  const pages = Math.max(1, Math.ceil(list.length / PER_PAGE));
  let page = Math.min(mem.page[`${cat.id}|${sub || ''}`] || 0, pages - 1);
  let selId = mem.sel[cat.id];
  if (!selId || !list.some((e) => e.id === selId)) selId = null;
  const sel = selId ? reg.get(selId) : null;
  const counts = sbx.counts();
  const cards = [];
  for (let i = page * PER_PAGE; i < Math.min(list.length, (page + 1) * PER_PAGE); i++) {
    const e = list[i];
    cards.push({ id: e.id, glyph: e.glyph, color: cardColor(g, e), name: e.name, selected: e.id === selId, noStars: true, stat: counts[e.id] ? T.alive(counts[e.id]) : '' });
  }
  const first = list.length ? page * PER_PAGE + 1 : 0, last = Math.min(list.length, (page + 1) * PER_PAGE);
  const setPage = (p) => { mem.page[`${cat.id}|${sub || ''}`] = p; };

  // ---- right pane: counter, entry head, options, place buttons
  const b = sbx.budget();
  const right = [];
  const ratio = b.actorsMax ? b.actors / b.actorsMax : 0;
  let counter = T.counter(b.actors, b.actorsMax);
  if (b.fighters) counter += `  ・  戦士 ${b.fighters} / ${b.fightersMax}`;
  if (b.staticsFree && b.staticsFree < 800) counter += `  ・  ${T.piecesFree(b.staticsFree)}`;
  right.push({ type: 'label', id: 'sbxCounter', text: counter, size: 24, bold: true, align: 'right', maxLines: 1, color: ratio >= 1 ? '#ff6a5a' : ratio >= 0.8 ? '#ffc04a' : 'rgba(244,236,220,0.7)' });
  if (!sel) {
    right.push({ type: 'label', box: true, text: list.length ? T.pickCard : T.noEntriesCat, size: 26, align: 'center', color: 'rgba(244,236,220,0.6)' });
  } else {
    const o = optsFor(sbx, sel, cat.id), uses = sel.uses || [];
    const sub2 = counts[sel.id] ? `置いた数 ${counts[sel.id]}` : '';
    right.push({ type: 'button', id: 'sbxHead', label: sel.name, sub: sub2 || undefined, glyph: sel.glyph, glyphColor: cardColor(g, sel), style: 'ghost', align: 'left', h: sub2 ? 92 : 72, size: sub2 ? 30 : 32 });
    if (sel.desc) right.push({ type: 'label', id: 'sbxDesc', text: sel.desc, size: 23, maxLines: 2, color: 'rgba(244,236,220,0.72)' });
    const maxCount = Math.min(SBX.maxCount, sel.place?.maxCount || SBX.maxCount);
    const steps = [];
    if (uses.includes('count')) steps.push(...stepper('sbxCount', T.count, o.count, 1, maxCount, (v) => setOpt(sbx, cat.id, 'count', v)).items);
    if (uses.includes('level')) steps.push(...stepper('sbxLevel', T.level, o.level, 1, SBX.maxLevel, (v) => setOpt(sbx, cat.id, 'level', v)).items);
    if (steps.length) right.push({ type: 'row', gap: 8, items: steps });
    if (uses.includes('team')) {
      right.push({ type: 'segment', id: 'sbxTeam', label: T.team, value: o.team, h: 60,
        options: SBX.teams.map((t) => ({ label: T.teams[t], value: t, color: TEAM_COLORS[t] })), onChange: (v) => setOpt(sbx, cat.id, 'team', v) });
    }
    if (uses.includes('ai')) {
      right.push({ type: 'segment', id: 'sbxAi', label: T.ai, value: o.ai ? 1 : 0, h: 60,
        options: [{ label: T.aiMove, value: 1 }, { label: T.aiStop, value: 0 }], onChange: (v) => setOpt(sbx, cat.id, 'ai', !!v) });
    }
    if (uses.includes('hp')) {
      right.push({ type: 'segment', id: 'sbxHp', label: T.hp, value: o.hp, h: 60,
        options: SBX.hpSteps.map((v) => ({ label: `×${v}`, value: v })), onChange: (v) => setOpt(sbx, cat.id, 'hp', v) });
    }
    if (uses.includes('elite')) {
      right.push({ type: 'segment', id: 'sbxElite', label: T.elite, value: o.elite || 'none', h: 60,
        options: ['none', ...ELITE_IDS].map((v) => ({ label: T.eliteNames[v], value: v })), onChange: (v) => setOpt(sbx, cat.id, 'elite', v === 'none' ? false : v) });
    }
    if (uses.includes('formation') && o.count > 1) {
      right.push({ type: 'segment', id: 'sbxFormation', label: T.formation, value: o.formation, h: 60,
        options: SBX.formations.map((f) => ({ label: T.formations[f], value: f })), onChange: (v) => setOpt(sbx, cat.id, 'formation', v) });
    }
    for (const p of sel.params || []) right.push(...paramRows(sbx, cat.id, p, o.par[p.key]));
    if (sel.arsenalId) {
      right.push({ type: 'row', gap: 10, items: [
        { type: 'button', id: 'sbxEquipR', label: S.equipRight, size: 26, h: 64, action: () => ui.equipFromArsenal?.('right', sel.arsenalId) },
        { type: 'button', id: 'sbxEquipL', label: S.equipLeft, size: 26, h: 64, action: () => ui.equipFromArsenal?.('left', sel.arsenalId) },
      ] });
    }
    right.push({ type: 'row', gap: 10, items: [
      { type: 'button', id: 'sbxArm', label: sel.arsenalId ? T.pedestal2 : T.armPlace, style: 'accent', size: 30, action: () => armEntry(ui, sbx, sel, optsFor(sbx, sel, cat.id)) },
      { type: 'button', id: 'sbxFront', label: T.placeFront, size: 28, action: () => placeFront(ui, sbx, sel, optsFor(sbx, sel, cat.id)) },
    ] });
  }

  if (cat.id === 'preset') right.splice(1, right.length - 1, ...presetRows(ui, st, sbx, sel));   // SB7: 編成 load / save pane

  // ---- left pane: cards + pager (+ the weapon rack of this sub when SB5 registered it)
  const left = [
    { type: 'cards', cols: COLS, rows: ROWS, cardH: 150, cards, empty: T.noEntriesCat, onPick: (id) => { mem.sel[cat.id] = id; } },
    { type: 'pager', page, pages, caption: S.pageRange(first, last, list.length), onPrev: () => setPage(Math.max(0, page - 1)), onNext: () => setPage(Math.min(pages - 1, page + 1)) },
  ];
  const rack = sub && reg.get(`core:rack.${sub}`);
  if (rack) left.push({ type: 'button', id: 'sbxRack', label: T.rack, size: 26, h: 60, action: () => armEntry(ui, sbx, rack, sbx.registry.cleanOpts(rack, {})) });

  // battle control under the cards (enemies / fighters can be frozen, started, watched) + the world screen
  const live2 = sbx.battle === 'live' || sbx.battle === 'countdown';
  left.push({ type: 'grid', cols: 2, cellH: 60, gap: 10, items: [
    { type: 'button', id: 'sbxBattle', label: live2 ? T.stopAi : T.start, style: live2 ? 'danger' : 'primary', size: 26,
      action: () => { if (live2) { sbx.freezeAll(true); sbx.battle = 'setup'; ui.toast(T.frozenAll, 1.4); } else { ui.hideMenu(); sbx.battle = 'setup'; sbx.startBattle(3); } } },   // startBattle wakes the AI at 「はじめ！」 (not before)
    { type: 'button', id: 'sbxSpectate', label: `${T.spectate}：${sbx.spectating ? T.on : T.off}`, size: 24, selected: !!sbx.spectating,
      action: () => { const on = sbx.spectate(!sbx.spectating); ui.toast(on ? T.spectateOn : T.spectateOff, 1.6); } },
    { type: 'button', id: 'sbxHold', label: `${T.hold}：${sbx.holdUntilStart ? T.on : T.off}`, size: 24, selected: !!sbx.holdUntilStart,
      action: () => { sbx.holdUntilStart = !sbx.holdUntilStart; sbx._holdMode = g.modes?.current || null; } },
    { type: 'button', id: 'sbxWorld', label: T.world, size: 24, action: () => ui.open('sbx_world') },
  ] });

  const items = [
    { type: 'tabs', value: cat.id, options: cats.map((c) => ({ label: c.name, value: c.id })), onChange: (v) => { mem.cat = v; } },
  ];
  if (subs.length > 1) {
    items.push({ type: 'chips', value: sub || '*', options: [{ label: `${T.all} ${reg.visible(cat.id, null, g).length}`, value: '*' }, ...subs.map((x) => ({ label: `${x.s.name} ${x.n}`, value: x.s.id }))],
      onChange: (v) => { mem.sub[cat.id] = v === '*' ? null : v; } });
  }
  items.push({ type: 'split', ratio: 0.54, gap: 30, left, right });
  return {
    id: 'sbx_book', width: 1440, title: T.book,
    items,
    footer: [
      { type: 'button', id: 'sbxUndo', label: T.undo, size: 28, action: () => { sbx.undo(); } },
      { type: 'button', id: 'sbxRemove', label: T.removePointed, size: 28, action: () => { ui.hideMenu(); sbx.armRemove(); } },
      { type: 'button', id: 'sbxClear', label: T.clearMenu, size: 28, action: () => ui.open('sbx_clear') },
      { type: 'button', id: 'sbxAgain', label: T.again, size: 28, disabled: !mem.last, action: () => armAgain(ui) },
      back,
    ],
  };
}

/** Rows for an entry's own params (segment / int / toggle; 'pick' shows its current value only). */
function paramRows(sbx, cat, p, v) {
  const label = p.label || p.key;
  if (p.type === 'segment' && Array.isArray(p.options)) {
    return [{ type: 'segment', id: `sbxPar:${p.key}`, label, value: v, h: 60,
      options: p.options.map((x) => (x && typeof x === 'object' ? { label: x.label ?? String(x.id), value: x.id } : { label: String(x), value: x })),
      onChange: (nv) => setPar(sbx, cat, p.key, nv) }];
  }
  if (p.type === 'int') return [stepper(`sbxPar:${p.key}`, label, v, p.min ?? 0, p.max ?? 99, (nv) => setPar(sbx, cat, p.key, nv))];
  if (p.type === 'toggle') return [{ type: 'toggle', id: `sbxPar:${p.key}`, label, value: !!v, h: 60, onChange: (nv) => setPar(sbx, cat, p.key, !!nv) }];
  return [{ type: 'label', text: `${label}：${v ?? '―'}`, size: 24, color: 'rgba(244,236,220,0.7)' }];
}

// ====================================================================================================== sbx_clear
function clearScreen(ui, st) {
  const g = ui.game, sbx = sandboxOf(g);
  const footer = [{ type: 'button', id: 'back', label: ui.stack.length > 1 ? S.back : S.close, action: () => ui.back() }];
  if (!sbx) return { id: 'sbx_clear', width: 1024, title: T.clearTitle, items: [{ type: 'label', text: T.unavailable, size: 28, align: 'center' }], footer };
  if (st.ask) {
    return { id: 'sbx_clear', width: 1024, title: T.clearTitle, footer, items: [
      { type: 'label', box: true, text: T.clearAsk, size: 30, align: 'center', color: '#ffd27a' },
      { type: 'row', items: [
        { type: 'button', id: 'sbxClearYes', label: S.yes, style: 'danger', size: 30, action: () => { st.ask = false; sbx.clear('all'); } },
        { type: 'button', id: 'sbxClearNo', label: T.no, size: 30, action: () => { st.ask = false; } },
      ] },
    ] };
  }
  const btn = (what, style) => ({ type: 'button', id: `sbxClear:${what}`, label: T.clearBtns[what], style: style || 'normal', size: 30, h: 84,
    action: () => { if (what === 'all') st.ask = true; else sbx.clear(what); } });
  const items = [
    { type: 'grid', cols: 2, cellH: 84, items: [btn('enemies'), btn('allies'), btn('objects'), btn('pickups'), btn('debris'), btn('all', 'danger')] },
  ];
  if (!online(g)) items.push({ type: 'button', id: 'sbxResetLink', label: T.resetLink, glyph: '戻', glyphColor: '#9ad07a', align: 'left', size: 30, action: () => ui.open('sbx_reset') });
  return { id: 'sbx_clear', width: 1024, title: T.clearTitle, items, footer };
}

// ====================================================================================================== sbx_world
function worldScreen(ui, st) {
  const g = ui.game, p = g.player;
  const items = [];
  const maps = online(g) ? [] : mapOptions(g);
  const cur = live(g.worldgen)?.layout || 'village';
  if (maps.length > 1 && g.modes?.current?.id === 'sandbox') {
    items.push({ type: 'segment', id: 'sbxMap', label: T.map, value: cur, options: maps, onChange: (v) => {
      if (v === cur) return;
      g.settings.sandboxMap = v; g.saveSettings?.();
      ui.hideMenu();
      try { g.modes.start('sandbox', { map: v }); } catch (e) { g.reportError?.('sbx.map', e); }
    } });
    items.push({ type: 'label', text: T.mapNote, size: 22, align: 'center', color: 'rgba(244,236,220,0.55)' });
  }
  const grav = g.physics?.world ? Math.round((g.physics.world.gravity.y / WORLD.gravity) * 10) / 10 : 1;
  items.push({ type: 'row', items: [
    { type: 'toggle', label: S.infiniteMana, value: !!p.infiniteMana, onChange: (v) => { p.infiniteMana = v; } },
    { type: 'toggle', label: S.invulnerable, value: !!p.invulnerable, onChange: (v) => { p.invulnerable = v; } },
  ] });
  items.push({ type: 'segment', label: S.gravity, value: grav, options: [1, 0.4, 0].map((v) => ({ label: `${v}`, value: v })), onChange: (v) => { g.physics?.setGravityScale?.(v); } });
  items.push({ type: 'segment', label: S.timeScale, value: g.time.scale, options: [1, 0.5, 0.2].map((v) => ({ label: `×${v}`, value: v })), onChange: (v) => { g.time.scale = v; } });
  items.push({ type: 'toggle', label: S.fireSpread, value: g.fire?.enabled !== false, onChange: (v) => { if (g.fire && !g.fire.__null) g.fire.enabled = v; } });
  items.push({ type: 'segment', label: S.sky, value: g.sky?.mood || 'day', options: SKY_MOODS.map((m) => ({ label: m.label, value: m.id, size: 24 })), onChange: (v) => { g.sky?.setMood?.(v, 2.5); if (g.sky && !g.sky.__null && !g.sky.setMood) g.sky.mood = v; }, h: 72 });
  const footer = [];
  if (!online(g)) footer.push({ type: 'button', id: 'sbxResetLink', label: T.resetLink, action: () => ui.open('sbx_reset') });
  footer.push({ type: 'button', id: 'back', label: ui.stack.length > 1 ? S.back : S.close, action: () => ui.back() });
  return { id: 'sbx_world', width: 1024, title: T.worldTitle, subtitle: T.mapNow(MAP_NAMES[cur] || mapName(cur)), items, footer };
}

// ====================================================================================================== sbx_reset
const RANGES = [8, 16, 32];

/** Run one reset action (menu closed first; the full rebuilds run behind the XR veil). Returns the result or null. */
export function runReset(ui, kind, o = {}) {
  const g = ui.game, wg = live(g.worldgen);
  if (!wg || typeof wg.resetWorld !== 'function' || online(g)) return null;
  const opts = kind === 'terrain' ? { terrain: true, structures: false, debris: false }
    : kind === 'structures' ? { terrain: false }
      : kind === 'near' ? { center: g.player.position.clone(), r: RANGES.includes(o.r) ? o.r : 16 } : {};
  opts.spawned = !!o.spawned; opts.actors = !!o.actors; opts.user = true;
  ui.hideMenu();
  if (kind === 'all' || kind === 'structures') { try { g.modes?.hud?.fadeIn?.(); } catch (e) { /* cosmetic */ } }
  let res = null;
  try { res = wg.resetWorld(opts); } catch (e) { g.reportError?.('sbx.reset', e); return null; }
  ui.toast(T.resetDone(res?.structures ?? 0, res?.cells ?? 0), 2.4);
  return res;
}

function resetScreen(ui, st) {
  const g = ui.game, R = RESET_TEXT, mode = g.modes?.current;
  const footer = [{ type: 'button', id: 'back', label: ui.stack.length > 1 ? S.back : S.close, action: () => ui.back() }];
  if (online(g)) return { id: 'sbx_reset', width: 1024, title: R.title, items: [{ type: 'label', text: T.resetOnline, size: 28, align: 'center' }], footer };
  if (!RANGES.includes(st.r)) st.r = 16;
  const warn = !!(mode && mode.scored && !mode.assisted);
  if (st.ask) {
    const q = st.ask === 'terrain' ? R.askTerrain : st.ask === 'structures' ? R.askStructures : st.ask === 'all' ? R.askAll : R.askNear.replace('{r}', String(st.r));
    const items = [{ type: 'label', box: true, text: q, size: 32, bold: true, align: 'center' }];
    if (warn) items.push({ type: 'label', id: 'sbxScoredWarn', text: R.scoredWarn, size: 26, align: 'center', color: '#ffc04a' });
    items.push({ type: 'row', items: [
      { type: 'button', id: 'sbxResetYes', label: S.yes, style: 'danger', size: 32, action: () => { const k = st.ask; st.ask = null; runReset(ui, k, st); } },
      { type: 'button', id: 'sbxResetNo', label: T.no, size: 32, action: () => { st.ask = null; } },
    ] });
    return { id: 'sbx_reset', width: 1024, title: R.title, items, footer };
  }
  const items = [];
  if (warn) items.push({ type: 'label', id: 'sbxScoredWarn', box: true, text: R.scoredWarn, size: 26, align: 'center', color: '#ffc04a' });
  const act = (kind, label, note, style) => ({ type: 'button', id: `sbxReset:${kind}`, label, sub: note, style: style || 'normal', align: 'left', size: 32, h: 100, action: () => { st.ask = kind; } });
  items.push(act('terrain', R.terrain, R.terrainNote), act('structures', R.structures, R.structuresNote), act('all', R.all, R.allNote, 'danger'));
  items.push({ type: 'row', gap: 12, items: [
    { type: 'button', id: 'sbxReset:near', label: R.near, sub: R.nearNote, style: 'primary', size: 30, h: 100, flex: 1.1, action: () => { st.ask = 'near'; } },
    { type: 'segment', id: 'sbxRange', value: st.r, h: 100, options: RANGES.map((r) => ({ label: `${r} m`, value: r })), onChange: (v) => { st.r = v; } },
  ] });
  items.push({ type: 'divider' });
  items.push({ type: 'toggle', id: 'sbxResetSpawned', label: R.spawned, value: !!st.spawned, h: 64, onChange: (v) => { st.spawned = !!v; } });
  items.push({ type: 'toggle', id: 'sbxResetActors', label: R.actors, value: !!st.actors, h: 64, onChange: (v) => { st.actors = !!v; } });
  items.push({ type: 'label', text: `${R.kept}${st.spawned ? '' : '・置いたもの'}`, size: 23, align: 'center', color: 'rgba(244,236,220,0.6)' });
  return { id: 'sbx_reset', width: 1024, title: R.title, subtitle: mode ? '' : '', items, footer };
}

// ====================================================================================================== legacy forward
/** Old 'sandbox' screen id: tab 'world' -> the world screen, anything else -> the spawn book (same state object). */
function legacyScreen(ui, st) {
  if (st.tab === 'world') return worldScreen(ui, st);
  const g = ui.game, sbx = sandboxOf(g);
  if (sbx && st.tab && !st._tabApplied) {
    st._tabApplied = true;
    const mem = memOf(sbx);
    mem.cat = st.tab === 'build' ? 'object' : 'enemy';
  }
  return bookScreen(ui, st);
}

// ====================================================================================================== pause rows / settings / main menu rows
/** Rows the pause menu adds (召喚書 while the sandbox tools are on; リセット in every offline mode). */
export function pauseRows(ui) {
  const g = ui.game, rows = [], sbx = sandboxOf(g);
  if (sbx && sbx.enabled) rows.push({ type: 'button', id: 'sbxBook', label: T.book, sub: T.bookSub, glyph: '召', glyphColor: '#9ad07a', align: 'left', h: 92, action: () => ui.open('sbx_book') });
  const id = g.modes?.current?.id;
  if (id && id !== 'title' && !online(g) && live(g.worldgen)?.resetWorld) rows.push({ type: 'button', id: 'sbxReset', label: RESET_TEXT.title, glyph: '戻', glyphColor: '#8fe3ff', align: 'left', action: () => ui.open('sbx_reset') });
  return rows;
}

/** 「場所」 row under the サンドボックス card of the main menu (settings.sandboxMap; modes.mapFor reads it). */
export function mainMapRow(ui) {
  const g = ui.game, maps = mapOptions(g);
  if (maps.length < 2) return null;
  const cur = maps.some((m) => m.value === g.settings?.sandboxMap) ? g.settings.sandboxMap : 'village';
  return { type: 'segment', id: 'sbxMainMap', label: `サンドボックスの${T.map}`, value: cur, h: 64, options: maps,
    onChange: (v) => { g.settings.sandboxMap = v; g.saveSettings?.(); } };
}

/** Settings tab サンドボックス (DEFAULT_SETTINGS sbxHold / terrainFx / tameReadout / tameRespawn). */
export function settingsRows(ui, set) {
  const s = ui.game.settings;
  return [
    { type: 'segment', id: 'setSbxHold', label: T.hold, value: s.sbxHold || 'auto', options: [{ label: T.auto, value: 'auto' }, { label: T.on, value: 'on' }, { label: T.off, value: 'off' }], onChange: (v) => set('sbxHold', v) },
    { type: 'label', text: T.holdNote, size: 22, color: 'rgba(244,236,220,0.55)' },
    { type: 'segment', id: 'setTerrainFx', label: T.terrainFx, value: s.terrainFx || 'full', options: [{ label: T.terrainFull, value: 'full' }, { label: T.terrainLite, value: 'lite' }], onChange: (v) => set('terrainFx', v) },
    { type: 'segment', id: 'setTameReadout', label: T.tameReadout, value: s.tameReadout || 'board', options: [{ label: T.tameBoard, value: 'board' }, { label: T.tamePopup, value: 'popup' }, { label: T.tameOff, value: 'off' }], onChange: (v) => set('tameReadout', v) },
    { type: 'segment', id: 'setTameRespawn', label: T.tameRespawn, value: s.tameRespawn ?? 3, options: [{ label: T.respawnFast, value: 1 }, { label: T.respawnNormal, value: 3 }, { label: T.respawnManual, value: 0 }], onChange: (v) => set('tameRespawn', v) },
  ];
}

export const SBX_SCREENS = {
  sbx_book: bookScreen,
  sbx_clear: clearScreen,
  sbx_world: worldScreen,
  sbx_reset: resetScreen,
  sandbox: legacyScreen,
};
