// Mod surface of the sandbox (design sandbox.md 2.2.2 "What a MOD can add", package SB15). Loader-agnostic: the mod
// system (src/mods/, designed in mods.md: api.registerSpawn / registerKit / registerTarget / registerPreset /
// registerLayout, ids '<modId>:<name>', actor types '<modId>_<name>') calls makeSandboxApi(game, modId) once per mod
// and disableSandboxMod(game, modId) when the mod is disabled. Every call validates, namespaces the id and NEVER
// throws into the game: a rejected definition logs `[mod <id>] <what> <name>: <field> ...` with console.error, is
// kept in api.errors and returns null.
//
//   const api = makeSandboxApi(game, 'mymod');
//   api.registerActor(name, Class, { sandbox: { sub, glyph, desc } })  -> type '<mod>_<name>' (mirrored under 敵 as
//        'core:actor.<mod>_<name>' by the registry mirror; removed with the mod)
//   api.registerEntry(entry) (alias registerSpawn)  -> '<mod>:<name>'       SpawnEntry (registry.js); entry.id may be
//        the short name or '<mod>:<name>'; spawn(ctx, pos, yaw, opts) is called inside try / catch by the sandbox
//   api.registerKit(kit)        -> '<mod>:kit.<name>'    fighter kit { id|name, name (jp), glyph, desc, look, right,
//        left (arsenal id | { cat, n }), spells [], style 'rush'|'guard'|'skirmish'|'caster', skill 0..1, colors }
//   api.registerTarget(def)     -> '<mod>:tame.<name>'   cutting target { id|name, name (jp), glyph, desc, footprint,
//        build(B, T) (targets.js builder: B.box / B.hull / B.tag, T.cut(piece)), cutRadius?, cutLock? }
//   api.registerPreset(preset)  -> '<mod>:preset.<name>' preset JSON (presets.js), read-only for the player
//   api.registerCategory({ id, name, glyph, order }) -> '<mod>:<id>'   at most 8 categories in the book
//   api.registerSub(catId, { id, name, order })      -> sub id ('<mod>.<id>')   catId = a core id or one of the mod's
//   api.registerLayout(def)     -> '<mod>:<name>'        world layout (src/world/layouts/index.js, <= 24 chars)
//   api.ids()                   -> { entries, kits, targets, presets, categories, layouts, actors }
//   api.errors                  -> string[]
//   disableSandboxMod(game, modId) -> { entries, things, actors, presets, layouts }   removes everything the mod
//        registered (all namespaced ids, kits, targets, presets, layouts, actor types registered here) and every live
//        thing placed from those entries (incl. actors of the mod's types).
import { TARGET_DEFS } from './targets.js';
import { registerLayout as addLayout, unregisterLayout, getLayout } from '../world/layouts/index.js';

const MOD_RE = /^[a-z][a-z0-9_]{2,11}$/;
const NAME_RE = /^[a-z0-9_.-]{1,28}$/;
const live = (s) => (s && !s.__null ? s : null);
const APIS = new WeakMap();     // game -> Map(modId -> api)

function sbOf(game) { const s = live(game.sandbox); return s && s.registry ? s : null; }

/** The sandbox API object of a mod (one per game + mod id; cached). Returns null for an invalid mod id. */
export function makeSandboxApi(game, modId) {
  if (!MOD_RE.test(String(modId || ''))) { console.error(`[sandbox mods] invalid mod id '${modId}' (must match ${MOD_RE})`); return null; }
  let byMod = APIS.get(game);
  if (!byMod) { byMod = new Map(); APIS.set(game, byMod); }
  if (byMod.has(modId)) return byMod.get(modId);
  const own = { entries: new Set(), kits: new Set(), targets: new Set(), presets: new Set(), categories: new Set(), layouts: new Set(), actors: new Set() };
  const errors = [];
  const fail = (what, name, msg) => {
    const m = `[mod ${modId}] ${what} ${name ?? '?'}: ${msg}`;
    errors.push(m);
    try { console.error(m); } catch (e) { /* console optional */ }
    return null;
  };
  /** '<mod>:<prefix><name>' from a short name or an already namespaced id (another namespace is refused). */
  const idOf = (what, raw, prefix = '') => {
    if (typeof raw !== 'string' || !raw) return fail(what, raw, 'id (or name) missing');
    let name = raw;
    const c = raw.indexOf(':');
    if (c >= 0) {
      if (raw.slice(0, c) !== modId) return fail(what, raw, `id must be in the namespace '${modId}:'`);
      name = raw.slice(c + 1);
    }
    if (prefix && name.startsWith(prefix)) name = name.slice(prefix.length);
    if (!NAME_RE.test(name)) return fail(what, raw, `id must be 1-28 chars of [a-z0-9_.-]`);
    const id = `${modId}:${prefix}${name}`;
    if (id.length > 40) return fail(what, raw, 'id longer than 40 chars');
    return id;
  };
  const guard = (what, name, fn) => { try { return fn(); } catch (e) { return fail(what, name, `threw ${e && e.message}`); } };
  const needSb = (what, name) => { const sb = sbOf(game); if (!sb) fail(what, name, 'the sandbox system is not available'); return sb; };
  const wrapSpawn = (id, fn) => (ctx, pos, yaw, opts) => {
    try { return fn(ctx, pos, yaw, opts); } catch (e) { fail('spawn', id, `threw ${e && e.message}`); return null; }
  };

  const api = {
    modId,
    errors,

    registerActor(name, Class, opts = {}) {
      return guard('actor', name, () => {
        if (typeof name !== 'string' || !/^[a-z0-9_]{1,12}$/.test(name)) return fail('actor', name, 'name must be 1-12 chars of [a-z0-9_]');
        if (typeof Class !== 'function') return fail('actor', name, 'Class must be a class extending Actor');
        const A = live(game.actors);
        if (!A || typeof A.registerType !== 'function') return fail('actor', name, 'actors system not available');
        const type = `${modId}_${name}`;
        if (A.types.has(type) && !own.actors.has(type)) return fail('actor', name, `type '${type}' already exists`);
        if (!Class.def || typeof Class.def !== 'object') return fail('actor', name, 'Class.def missing (static def = { name, hp, radius, height, ... })');
        if (opts.sandbox && typeof opts.sandbox === 'object') Class.def.sandbox = Object.assign({}, Class.def.sandbox, opts.sandbox);
        A.registerType(type, Class);
        own.actors.add(type);
        sbOf(game)?.sync?.();
        return type;
      });
    },

    registerEntry(entry) {
      const what = 'entry';
      return guard(what, entry?.id ?? entry?.name, () => {
        const sb = needSb(what, entry?.id);
        if (!sb) return null;
        if (!entry || typeof entry !== 'object') return fail(what, '?', 'not an object');
        const id = idOf(what, entry.id ?? entry.name ?? '');
        if (!id) return null;
        if (typeof entry.spawn !== 'function') return fail(what, id, 'spawn must be a function (ctx, pos, yaw, opts) -> ref | ref[] | null');
        if (typeof entry.name !== 'string' || !entry.name || entry.name === entry.id) {
          if (typeof entry.jp !== 'string' || !entry.jp) return fail(what, id, 'name (Japanese display name) missing');
        }
        if (sb.registry.get(id) && !own.entries.has(id)) return fail(what, id, 'duplicate id');
        const cat = typeof entry.cat === 'string' && !sb.registry._cats.has(entry.cat) && sb.registry._cats.has(`${modId}:${entry.cat}`) ? `${modId}:${entry.cat}` : entry.cat;
        const sub = typeof entry.sub === 'string' && sb.registry._cats.get(cat)?.subs && !sb.registry._cats.get(cat).subs.has(entry.sub) && sb.registry._cats.get(cat).subs.has(`${modId}.${entry.sub}`) ? `${modId}.${entry.sub}` : entry.sub;
        const e = Object.assign({}, entry, { id, cat, sub, name: entry.jp || entry.name, source: 'custom', override: true, mod: modId, spawn: wrapSpawn(id, entry.spawn) });
        delete e.jp;
        const msg = sb.registry.validate(e);
        if (msg) return fail(what, id, msg.replace(/^entry \S+: /, ''));
        sb.registry.register(e);
        own.entries.add(id);
        return id;
      });
    },

    registerKit(kit) {
      const what = 'kit';
      return guard(what, kit?.id ?? kit?.name, () => {
        const sb = needSb(what, kit?.id);
        if (!sb || !sb.fighters) return sb ? fail(what, kit?.id, 'fighters not available') : null;
        if (!kit || typeof kit !== 'object') return fail(what, '?', 'not an object');
        const id = idOf(what, kit.id ?? '', 'kit.');
        if (!id) return null;
        if (typeof kit.name !== 'string' || !kit.name) return fail(what, id, 'name (Japanese display name) missing');
        const hand = (h, side) => h == null || typeof h === 'string' || (typeof h === 'object' && typeof h.cat === 'string') ? null : `${side} must be an arsenal id, { cat, n } or null`;
        const bad = hand(kit.right, 'right') || hand(kit.left, 'left');
        if (bad) return fail(what, id, bad);
        if (kit.spells !== undefined && !Array.isArray(kit.spells)) return fail(what, id, 'spells must be an array of arsenal ids');
        if (kit.style !== undefined && !['rush', 'guard', 'skirmish', 'caster'].includes(kit.style)) return fail(what, id, "style must be 'rush' | 'guard' | 'skirmish' | 'caster'");
        const k = Object.assign({}, kit, { id, mod: modId });
        if (!sb.fighters.registerKit(k)) return fail(what, id, 'rejected by the fighters system');
        own.kits.add(id); own.entries.add(id);
        return id;
      });
    },

    registerTarget(def) {
      const what = 'target';
      return guard(what, def?.id ?? def?.name, () => {
        const sb = needSb(what, def?.id);
        if (!sb || !sb.tame) return sb ? fail(what, def?.id, 'tameshigiri not available') : null;
        if (!def || typeof def !== 'object') return fail(what, '?', 'not an object');
        const id = idOf(what, def.id ?? '', 'tame.');
        if (!id) return null;
        if (typeof def.name !== 'string' || !def.name) return fail(what, id, 'name (Japanese display name) missing');
        if (typeof def.build !== 'function') return fail(what, id, 'build(B, T) must be a function');
        const f = def.footprint;
        if (!f || typeof f !== 'object' || !(f.h > 0)) return fail(what, id, 'footprint { shape, r | sx, sz, h } missing');
        if (TARGET_DEFS.has(id) && !own.targets.has(id)) return fail(what, id, 'duplicate id');
        const d = Object.assign({}, def, { id, kind: def.kind || 'mat', mod: modId });
        TARGET_DEFS.set(id, d);
        const tame = sb.tame;
        const e = {
          id, cat: 'target', sub: 'tame', name: d.name, glyph: d.glyph || d.name.charAt(0), desc: d.desc, source: 'custom', override: true, mod: modId,
          footprint: f, cost: { targets: 1, pieces: 12 }, place: { snap: 'ground', face: 'player', front: '+z', maxCount: 8 },
          uses: ['count', 'formation'], net: 'pieces',
          spawn: wrapSpawn(id, (ctx, pos, yaw) => tame.spawn(id, pos, yaw, { batch: ctx.batch })),
          remove: (ctx, ref) => tame.remove(ref),
        };
        const msg = sb.registry.validate(e);
        if (msg) { TARGET_DEFS.delete(id); return fail(what, id, msg.replace(/^entry \S+: /, '')); }
        sb.registry.register(e);
        own.targets.add(id); own.entries.add(id);
        return id;
      });
    },

    registerPreset(preset) {
      const what = 'preset';
      return guard(what, preset?.id ?? preset?.name, () => {
        const sb = needSb(what, preset?.id);
        if (!sb) return null;
        if (!preset || typeof preset !== 'object') return fail(what, '?', 'not an object');
        const id = idOf(what, preset.id ?? '', 'preset.');
        if (!id) return null;
        if (typeof preset.name !== 'string' || !preset.name) return fail(what, id, 'name missing');
        if (!Array.isArray(preset.items) || !preset.items.length) return fail(what, id, 'items must be a non-empty array');
        const badItem = preset.items.findIndex((it) => !it || typeof it.e !== 'string');
        if (badItem >= 0) return fail(what, id, `items[${badItem}].e (entry id) missing`);
        if (sb.presets.isBuiltin(id) && !own.presets.has(id)) return fail(what, id, 'duplicate id');
        const v = sb.presets.registerBuiltin(Object.assign({}, preset, { id }));
        if (!v) return fail(what, id, sb.presets.errors[sb.presets.errors.length - 1] || 'invalid');
        own.presets.add(id);
        sb._syncPresetEntries?.();
        return id;
      });
    },

    registerCategory(c) {
      const what = 'category';
      return guard(what, c?.id, () => {
        const sb = needSb(what, c?.id);
        if (!sb) return null;
        if (!c || typeof c.id !== 'string' || !/^[a-z0-9_]{1,16}$/.test(c.id)) return fail(what, c?.id, 'id must be 1-16 chars of [a-z0-9_]');
        if (typeof c.name !== 'string' || !c.name) return fail(what, c.id, 'name missing');
        const id = `${modId}:${c.id}`;
        const r = sb.registry.registerCategory({ id, name: c.name, glyph: c.glyph || c.name.charAt(0), order: Number.isFinite(c.order) ? c.order : 100 + own.categories.size, ns: modId });
        if (!r) return fail(what, id, sb.registry.errors[sb.registry.errors.length - 1] || 'refused');
        own.categories.add(id);
        return id;
      });
    },

    registerSub(catId, s) {
      const what = 'sub';
      return guard(what, s?.id, () => {
        const sb = needSb(what, s?.id);
        if (!sb) return null;
        const cat = sb.registry._cats.has(catId) ? catId : `${modId}:${catId}`;
        if (!sb.registry._cats.has(cat)) return fail(what, s?.id, `unknown category '${catId}'`);
        if (!s || typeof s.id !== 'string' || !/^[a-z0-9_]{1,16}$/.test(s.id)) return fail(what, s?.id, 'id must be 1-16 chars of [a-z0-9_]');
        if (typeof s.name !== 'string' || !s.name) return fail(what, s.id, 'name missing');
        const id = `${modId}.${s.id}`;
        const r = sb.registry.registerSub(cat, { id, name: s.name, order: Number.isFinite(s.order) ? s.order : 1000, ns: modId });
        if (!r) return fail(what, id, sb.registry.errors[sb.registry.errors.length - 1] || 'refused');
        return id;
      });
    },

    registerLayout(def) {
      const what = 'layout';
      return guard(what, def?.id ?? def?.name, () => {
        if (!def || typeof def !== 'object') return fail(what, '?', 'not an object');
        const raw = def.id ?? '';
        const id = typeof raw === 'string' && raw.startsWith(`${modId}:`) ? raw : `${modId}:${raw}`;
        if (!/^[a-z0-9_:.-]{1,24}$/.test(id)) return fail(what, raw, 'id must make <= 24 chars of [a-z0-9_:.-] with the mod prefix');
        for (const k of ['genMap', 'populate', 'points']) if (typeof def[k] !== 'function') return fail(what, id, `${k} must be a function`);
        if (typeof def.name !== 'string' || !def.name) return fail(what, id, 'name (Japanese display name) missing');
        if (getLayout(id) && !own.layouts.has(id)) return fail(what, id, 'duplicate id');
        const L = Object.assign({}, def, { id, mod: modId });
        // the layout functions run inside worldgen.build: a throwing mod layout must not break the world build
        for (const k of ['genMap', 'populate', 'points']) { const fn = def[k]; L[k] = (...a) => { try { return fn(...a); } catch (e) { fail('layout', id, `${k} threw ${e && e.message}`); throw e; } }; }
        if (!addLayout(L)) return fail(what, id, 'refused by the layout registry');
        own.layouts.add(id);
        return id;
      });
    },

    ids() { const o = {}; for (const k of Object.keys(own)) o[k] = [...own[k]]; return o; },
  };
  api.registerSpawn = api.registerEntry;      // mods.md naming
  api._own = own;
  Object.freeze(api);
  byMod.set(modId, api);
  return api;
}

/** Remove everything a mod registered in the sandbox and every live thing placed from it. Never throws. */
export function disableSandboxMod(game, modId) {
  const out = { entries: 0, things: 0, actors: 0, presets: 0, layouts: 0, kits: 0, targets: 0 };
  try {
    const byMod = APIS.get(game), api = byMod && byMod.get(modId), own = api ? api._own : null;
    const sb = sbOf(game), A = live(game.actors);
    const types = own ? own.actors : new Set();
    const isMine = (e) => e && (e.ns === modId || e.mod === modId || (e.type && (types.has(e.type) || String(e.type).startsWith(`${modId}_`))));
    if (sb) {
      // live things first (their entries' remove functions are still registered)
      for (const t of sb.things.slice()) {
        const actorOfMod = t.kind === 'actor' && t.ref && types.has(t.ref.type);
        if (isMine(t.entry) || actorOfMod) { if (sb._removeThing(t)) out.things++; }
      }
      for (const [id, b] of [...sb.batches]) if (isMine(b.entry)) sb.batches.delete(id);
      for (let i = sb._queue.length - 1; i >= 0; i--) if (isMine(sb._queue[i].entry)) sb._queue.splice(i, 1);
      for (const t of sb.tame?.targets?.slice?.() || []) if (t.def?.mod === modId) sb.tame.remove(t);
      if (own) for (const id of own.kits) { sb.fighters?.unregisterKit?.(id); out.kits++; }
      if (own) for (const id of own.targets) { TARGET_DEFS.delete(id); out.targets++; }
      out.presets = sb.presets.unregisterNamespace(modId);
      out.entries = sb.registry.unregisterNamespace(modId);
    }
    if (A) {
      for (const a of A.list.slice()) if (types.has(a.type) && A.remove(a)) out.actors++;
      for (const ty of types) A.types.delete(ty);
    }
    if (own) for (const id of own.layouts) { if (unregisterLayout(id)) out.layouts++; }
    if (sb) { sb._presetVer = -1; sb.sync(); }
    if (byMod) byMod.delete(modId);
  } catch (e) {
    try { console.error(`[sandbox mods] disable ${modId}: ${e && e.message}`); } catch (e2) { /* ignore */ }
  }
  return out;
}
