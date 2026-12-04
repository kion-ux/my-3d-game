// UI-side adapter over the arsenal registry (game.spells, CONTRACTS 10.1): normalises the entry list,
// caches per-kind / per-category filters (fast with 150+ entries), and owns the per-hand favourites
// (game.spells.favorites, persisted in game.settings.favorites). Falls back to the DESIGN.md spell table
// while the magic system is still a stub.
import { FALLBACK_SPELLS, KINDS, CATEGORY_ORDER, CATEGORY_LABELS } from './strings.js';

export const FAV_SLOTS = 8;
const SIDES = ['left', 'right'];

export class Registry {
  constructor(game) {
    this.game = game;
    this._key = '';
    this._list = [];
    this._byId = new Map();
    this._byKind = new Map();
    this._filterCache = new Map();
    this._stamp = 1;
  }

  /** Re-index when the underlying registry changed (cheap check). */
  _sync() {
    const sp = this.game.spells;
    const src = sp && !sp.__null && Array.isArray(sp.list) && sp.list.length ? sp.list : null;
    const key = src ? `r${src.length}:${sp.defs?.size ?? 0}` : 'fallback';
    if (key === this._key) return;
    this._key = key;
    const out = [];
    if (src) {
      for (const e of src) {
        const d = typeof e === 'string' ? sp.defs?.get?.(e) : e;
        if (d && d.id) out.push(d);
      }
    }
    this._list = out.length ? out : FALLBACK_SPELLS;
    this._byId.clear();
    this._byKind.clear();
    this._filterCache.clear();
    for (const d of this._list) {
      this._byId.set(d.id, d);
      const k = d.kind || 'spell';
      let arr = this._byKind.get(k);
      if (!arr) { arr = []; this._byKind.set(k, arr); }
      arr.push(d);
    }
  }

  /** All entries (ordered). */
  get list() { this._sync(); return this._list; }
  get size() { this._sync(); return this._list.length; }
  get isFallback() { this._sync(); return this._key === 'fallback'; }

  get(id) {
    if (!id) return null;
    if (typeof id === 'object') return id.id ? id : null;
    this._sync();
    return this._byId.get(id) || this.game.spells?.defs?.get?.(id) || null;
  }

  byKind(kind) { this._sync(); return this._byKind.get(kind) || EMPTY; }

  kindCount(kind) { return this.byKind(kind).length; }

  /** Kinds that have at least one entry (KINDS order). */
  kinds() { this._sync(); return KINDS.filter((k) => this._byKind.has(k.id)); }

  /** Categories present in a kind, canonical order. */
  categoriesOf(kind) {
    const key = `cats:${kind}`;
    let c = this._filterCache.get(key);
    if (!c) {
      const set = new Set();
      for (const d of this.byKind(kind)) if (d.category) set.add(d.category);
      c = [...set].sort((a, b) => idx(a) - idx(b));
      this._filterCache.set(key, c);
    }
    return c;
  }

  /** Entries of a kind filtered by category (null = all). Cached. */
  filtered(kind, cat) {
    const key = `f:${kind}:${cat || '*'}`;
    let arr = this._filterCache.get(key);
    if (!arr) {
      arr = this.byKind(kind).filter((d) => !cat || d.category === cat);
      this._filterCache.set(key, arr);
    }
    return arr;
  }

  categoryLabel(cat) { return CATEGORY_LABELS[cat] || cat || ''; }
  kindLabel(kind) { return KINDS.find((k) => k.id === kind)?.label || kind; }

  /** First entries of kind 'spell' (core spells) for the how-to list. */
  coreSpells(n = 10) { return this.byKind('spell').slice(0, n); }

  // ------------------------------------------------------------------ equip
  caster() { const c = this.game.spells?.localCaster; return c && !c.__null ? c : null; }

  /** Currently equipped def on a hand (or null). */
  equipped(side) {
    const lo = this.caster()?.loadout;
    const v = lo ? lo[side] : null;
    if (!v) return null;
    if (typeof v === 'string') return this.get(v);
    if (v.id) return this.get(v.id) || v;
    if (v.def) return v.def;
    return null;
  }

  equippedId(side) { return this.equipped(side)?.id ?? null; }

  /** Equip on a hand. Returns true if a caster accepted it. */
  equip(side, id) {
    const c = this.caster();
    if (!c || typeof c.setSpell !== 'function' || !id) return false;
    try { c.setSpell(side, id); } catch (e) { this.game.reportError('ui.equip', e); return false; }
    return true;
  }

  // ------------------------------------------------------------------ favourites
  _defaultFavs(side) {
    // prefer spells, then other kinds; the right hand starts from the first entries, the left hand offset
    const spells = this.byKind('spell');
    const pool = spells.length >= FAV_SLOTS ? spells : this.list;
    const ids = pool.slice(0, FAV_SLOTS).map((d) => d.id);
    if (side === 'left' && pool.length >= FAV_SLOTS * 2) return pool.slice(FAV_SLOTS, FAV_SLOTS * 2).map((d) => d.id);
    if (side === 'left') { const r = ids.slice(); if (r.length > 3) r.push(...r.splice(0, 3)); return r; }
    return ids;
  }

  _store() {
    const sp = this.game.spells;
    const s = this.game.settings || {};
    let fav = (sp && !sp.__null && sp.favorites) || null;
    if (!valid(fav) && valid(s.favorites)) fav = s.favorites;
    if (!valid(fav)) fav = { left: this._defaultFavs('left'), right: this._defaultFavs('right') };
    for (const side of SIDES) {
      const arr = fav[side];
      while (arr.length < FAV_SLOTS) arr.push(null);
      if (arr.length > FAV_SLOTS) arr.length = FAV_SLOTS;
    }
    if (sp && !sp.__null && sp.favorites !== fav) { try { sp.favorites = fav; } catch (e) { /* read-only */ } }
    return fav;
  }

  /** 8 favourite ids of a hand (null for empty / unknown slots). Returns a reused array: do not keep. */
  favorites(side) {
    const arr = this._store()[side];
    const out = side === 'left' ? this._outL || (this._outL = []) : this._outR || (this._outR = []);
    out.length = FAV_SLOTS;
    for (let i = 0; i < FAV_SLOTS; i++) out[i] = arr[i] && this.get(arr[i]) ? arr[i] : null;
    return out;
  }

  _save() {
    const fav = this._store();
    const g = this.game;
    if (g.settings) {
      g.settings.favorites = { left: fav.left.slice(), right: fav.right.slice() };
      g.settings.favoriteStamps = this._stamps();
    }
    g.saveSettings?.();
  }

  _stamps() {
    const s = this.game.settings || {};
    if (!s.favoriteStamps || !Array.isArray(s.favoriteStamps.left) || !Array.isArray(s.favoriteStamps.right)) {
      s.favoriteStamps = { left: [1, 2, 3, 4, 5, 6, 7, 8], right: [1, 2, 3, 4, 5, 6, 7, 8] };
    }
    for (const side of SIDES) for (const v of s.favoriteStamps[side]) if (v >= this._stamp) this._stamp = v + 1;
    return s.favoriteStamps;
  }

  setFavorite(side, slot, id) {
    if (slot < 0 || slot >= FAV_SLOTS) return false;
    const arr = this._store()[side];
    const prev = arr.indexOf(id);
    if (prev >= 0 && prev !== slot) arr[prev] = arr[slot];   // swap so an id appears once
    arr[slot] = id;
    const st = this._stamps();
    st[side][slot] = this._stamp++;
    this._save();
    return true;
  }

  /** Put id in the first empty slot, else replace the oldest. Returns slot index or -1 if already present. */
  addFavorite(side, id) {
    const arr = this.favorites(side);
    if (arr.includes(id)) return -1;
    let slot = arr.indexOf(null);
    if (slot < 0) {
      const st = this._stamps()[side];
      slot = 0;
      for (let i = 1; i < FAV_SLOTS; i++) if ((st[i] ?? 0) < (st[slot] ?? 0)) slot = i;
    }
    this.setFavorite(side, slot, id);
    return slot;
  }
}

const EMPTY = Object.freeze([]);
const idx = (c) => { const i = CATEGORY_ORDER.indexOf(c); return i < 0 ? 999 : i; };
const valid = (f) => !!(f && Array.isArray(f.left) && Array.isArray(f.right));
