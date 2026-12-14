// =====================================================================================================
// MAGIA FRACTA — Arsenal loader (game.arsenal). Collects every content def, merges catalogue metadata,
// validates, registers into game.spells (catalogue order) and owns the shared arsenal runtime
// (buffs, entities, placement ghosts). Guide for content authors: docs/ARSENAL-IMPL.md.
//
// Content: src/arsenal/content/*.js, each `export default [def, ...]` (helpers: src/arsenal/lib/index.js).
// Merge: the catalogue (catalogue.js, generated from docs/arsenal.json) wins for id kind category name glyph
//   color cost cooldown rarity description ult twoHanded — unless the def lists the key in def.override {}.
//   All other def fields (hooks, costMode, model, modelOffset, usesGrip, ...) come from the def.
// Validation (console.warn once each, collected in arsenal.problems): unknown id, duplicate id, core id
//   (core spells live in src/magic/spells), no hooks. Problem defs are skipped.
//
// API   arsenal.count (registered arsenal defs)  arsenal.total (non-core catalogue entries, 291)
//       arsenal.implemented [ids]  arsenal.missing [ids not registered]  arsenal.problems [strings]
//       arsenal.buffs (Buffs)  arsenal.entities (Entities)  arsenal.ghosts (Ghosts)
//       arsenal.clear(reason)   ends every buff / entity / ghost (mode start/end, spells.clear, worldFX.clear)
//       arsenal.stats() -> { defs, buffs, entities, ms }
// Runtime tick: a persistent entity inside spells.effects (runs in spells.update after the casters, i.e. after
//   player.update, under game time) — Game does not call arsenal.update. It is re-added lazily if
//   spells.effects.clear() removed it.
// =====================================================================================================
import { CATALOGUE, CATALOGUE_BY_ID } from './catalogue.js';
import { Buffs } from './lib/buffs.js';
import { Entities } from './lib/entities.js';
import { Ghosts } from './lib/tools.js';
import { flexBindGame } from './lib/flex.js';

const MODULES = import.meta.glob('./content/*.js', { eager: true });
const META_KEYS = ['id', 'kind', 'category', 'name', 'glyph', 'color', 'cost', 'cooldown', 'rarity', 'description', 'ult', 'twoHanded'];
const HOOKS = ['equip', 'unequip', 'press', 'hold', 'release', 'cancel', 'update', 'execute'];

export class Arsenal {
  constructor(game) {
    this.game = game;
    flexBindGame(game);        // remote held chains (FlexView) step on the game clock and terrain
    this.count = 0;
    this.total = CATALOGUE.filter((c) => !c.core).length;
    this.implemented = [];
    this.missing = [];
    this.problems = [];
    this.defs = new Map();
    this.buffs = new Buffs(game);
    this.entities = new Entities(game);
    this.ghosts = new Ghosts();
    this._ticker = null;
    this._ms = 0;
    this._warned = new Set();
  }

  init(scene) {
    const g = this.game;
    this.ghosts.init(scene);
    // lazily (re)install the ticker whenever the runtime is used
    const wrap = (obj, name) => { const fn = obj[name].bind(obj); obj[name] = (...a) => { this._ensure(); return fn(...a); }; };
    wrap(this.buffs, 'add'); wrap(this.entities, 'spawn'); wrap(this.ghosts, 'box');

    const defs = this._collect();
    // register in catalogue order
    const order = new Map(CATALOGUE.map((c, i) => [c.id, i]));
    defs.sort((a, b) => order.get(a.id) - order.get(b.id));
    for (const def of defs) {
      try { if (g.spells.register(def)) { this.defs.set(def.id, def); this.implemented.push(def.id); } }
      catch (e) { this._problem(`${def.id}: register failed (${e.message})`); }
    }
    this.count = this.implemented.length;
    this.missing = CATALOGUE.filter((c) => !c.core && !this.defs.has(c.id)).map((c) => c.id);

    // epoch: bumped on every mode start so held things (shield wards) re-announce themselves to the new session
    this.epoch = this.epoch || 0;
    g.events?.on?.('mode:start', () => { this.epoch++; this.clear('mode'); });
    g.events?.on?.('mode:end', () => this.clear('mode'));
    g.events?.on?.('kill', (e) => { if (e?.target) this.buffs.clear(e.target, 'death'); });
    g.events?.on?.('player:respawn', () => this.buffs.clear(g.player, 'death'));
    // worldFX.clear() (world reset) also ends arsenal things living in the world
    const wfx = g.worldFX;
    if (wfx && typeof wfx.clear === 'function' && !wfx.__null) {
      const orig = wfx.clear.bind(wfx);
      wfx.clear = (...a) => { this.clear('world'); return orig(...a); };
    }
    if (this.problems.length) console.warn(`[arsenal] ${this.problems.length} problem(s):\n  ${this.problems.join('\n  ')}`);
  }

  _problem(msg) {
    this.problems.push(msg);
    if (!this._warned.has(msg)) { this._warned.add(msg); console.warn(`[arsenal] ${msg}`); }
  }

  _collect() {
    const out = [], seen = new Map();
    const files = Object.keys(MODULES).sort();
    for (const file of files) {
      const list = MODULES[file]?.default;
      if (!Array.isArray(list)) { this._problem(`${file}: default export is not an array`); continue; }
      for (const def of list) {
        if (!def || typeof def !== 'object' || typeof def.id !== 'string') { this._problem(`${file}: def without id`); continue; }
        const meta = CATALOGUE_BY_ID.get(def.id) || null;
        if (!meta) { this._problem(`${file}: unknown id '${def.id}' (not in catalogue)`); continue; }
        if (meta.core) { this._problem(`${file}: '${def.id}' is a core spell (src/magic/spells)`); continue; }
        if (seen.has(def.id)) { this._problem(`${file}: duplicate id '${def.id}' (first in ${seen.get(def.id)})`); continue; }
        if (!HOOKS.some((h) => typeof def[h] === 'function')) { this._problem(`${file}: '${def.id}' has no hooks`); continue; }
        seen.set(def.id, file);
        const ov = def.override || null;
        for (const k of META_KEYS) {
          if (ov && ov[k] !== undefined) def[k] = ov[k];
          else if (meta[k] !== undefined) def[k] = meta[k];
        }
        def.source = file;
        out.push(def);
      }
    }
    return out;
  }

  _ensure() {
    if (this._ticker && !this._ticker.gone) return;
    const fx = this.game.spells?.effects;
    if (!fx || typeof fx.add !== 'function') return;
    const self = this;
    this._ticker = fx.add({
      arsenal: true, gone: false,
      update(dt) {
        const t0 = performance.now();
        try { self.buffs.update(dt); } catch (e) { self.game.reportError('arsenal buffs', e); }
        try { self.entities.update(dt); } catch (e) { self.game.reportError('arsenal entities', e); }
        self.ghosts.flush();
        self._ms = performance.now() - t0;
        return true;
      },
      dispose() { this.gone = true; self._ticker = null; self.clear('effects'); },
    });
  }

  /** End every buff, entity and ghost (mode start / end, world reset, spells.clear). */
  clear(reason = 'clear') {
    try { this.entities.clear(); } catch (e) { this.game.reportError('arsenal clear entities', e); }
    try { this.buffs.clear(null, reason === 'death' ? 'death' : 'clear'); } catch (e) { this.game.reportError('arsenal clear buffs', e); }
    this.ghosts.reset();
  }

  stats() { return { defs: this.count, buffs: this.buffs.count, entities: this.entities.size, ms: this._ms }; }
}
