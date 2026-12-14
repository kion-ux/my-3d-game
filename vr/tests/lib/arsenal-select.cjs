// Pure helpers of tests/arsenal.cjs (no browser): option parsing, deterministic sharding, id filters and the
// per-batch behaviour script files (tests/arsenal-scripts/*.cjs). Unit-tested by tests/unit/arsenal-select.test.mjs.
//
// Options (tests/arsenal.cjs):
//   --only id1,id2     exactly these ids (must be registered)
//   --kind k[,k2]      only entries of these kinds (spell weapon item tool)
//   --cat c[,c2]       only entries of these categories (fire time axe ...)
//   --shard i/n        the i-th of n deterministic shards (1-based; by a hash of the id, so an id stays in its
//                      shard when other ids are added)
//   --strict           fail when catalogue ids have no content def yet (arsenal.missing); default: list them
//   --scripts-only     run only the behaviour scripts (EX table + script files), skip the gesture battery
//   --shots            contact sheets (tests/shots/arsenal-*.png)
const fs = require('node:fs');
const path = require('node:path');

function parseArgs(argv) {
  const val = (name) => { const i = argv.indexOf(name); return i >= 0 ? (argv[i + 1] || '') : null; };
  const list = (name) => { const v = val(name); return v === null ? null : v.split(',').map((s) => s.trim()).filter(Boolean); };
  const o = {
    only: list('--only'), kinds: list('--kind'), cats: list('--cat'), shard: null,
    strict: argv.includes('--strict'), shots: argv.includes('--shots'), scriptsOnly: argv.includes('--scripts-only'),
  };
  const sh = val('--shard');
  if (sh !== null) {
    const m = /^(\d+)\/(\d+)$/.exec(sh);
    if (!m || +m[1] < 1 || +m[1] > +m[2]) throw new Error(`--shard expects i/n with 1 <= i <= n, got '${sh}'`);
    o.shard = { i: +m[1], n: +m[2] };
  }
  return o;
}

/** FNV-1a 32-bit of a string (stable shard key). */
function hash(s) {
  let h = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 0x01000193) >>> 0; }
  return h >>> 0;
}

const shardOf = (id, n) => (hash(id) % n) + 1;

/**
 * ids to run. implemented: registered ids (catalogue order); meta: id -> { kind, category }.
 * --only wins over the implemented list (unknown ids are kept so the caller can report them); the kind / cat /
 * shard filters apply on top of either.
 */
function selectIds(implemented, meta, o) {
  let ids = o.only ? o.only.slice() : implemented.slice();
  if (o.kinds) ids = ids.filter((id) => meta[id] && o.kinds.includes(meta[id].kind));
  if (o.cats) ids = ids.filter((id) => meta[id] && o.cats.includes(meta[id].category));
  if (o.shard) ids = ids.filter((id) => shardOf(id, o.shard.n) === o.shard.i);
  return ids;
}

/**
 * Merge behaviour scripts: the in-file table first, then every tests/arsenal-scripts/*.cjs (sorted), each
 * `module.exports = { id: 'script string', ... }` (same form as the in-file EX table: the body of
 * new Function('W', 'g', 'G', 'ok', code)). An id defined twice is a conflict (reported, first one kept).
 */
function loadScripts(dir, base = {}) {
  const scripts = { ...base }, origin = {}, conflicts = [], files = [];
  for (const id of Object.keys(base)) origin[id] = 'tests/arsenal.cjs';
  let names = [];
  try { names = fs.readdirSync(dir).filter((f) => f.endsWith('.cjs')).sort(); } catch (e) { names = []; }
  for (const f of names) {
    const file = path.join(dir, f);
    const mod = require(file);
    files.push(f);
    if (!mod || typeof mod !== 'object') { conflicts.push(`${f}: module.exports is not an object`); continue; }
    for (const [id, code] of Object.entries(mod)) {
      if (typeof code !== 'string') { conflicts.push(`${f}: script for '${id}' is not a string`); continue; }
      if (scripts[id] !== undefined) { conflicts.push(`${f}: '${id}' already scripted in ${origin[id]}`); continue; }
      scripts[id] = code; origin[id] = `tests/arsenal-scripts/${f}`;
    }
  }
  return { scripts, origin, conflicts, files };
}

module.exports = { parseArgs, hash, shardOf, selectIds, loadScripts };
