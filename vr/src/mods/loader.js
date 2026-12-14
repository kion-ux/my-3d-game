// Mod package parsing and load order (design mods.md 2.1 / 2.6, package MD1). Pure apart from the injected fetch of
// fromUrl and File.text() of fromFiles: no DOM, no IndexedDB. Unit-tested in node (tests/unit/mods.test.mjs).
//
// The three package forms (2.1):
//   mod.json (+ files)  { files: { 'mod.json': text, 'main.js': text, 'data.json': text } }  main / data name files
//   single .json        manifest with inline `data` (data mod) or inline `script` string (bundle)
//   single .js          first comment  /*@mf-mod { ...manifest JSON... } */  then the ES module
//
//   parsePackage({ files: { name: text } }) | parsePackage(text) -> Package | { ok:false, errors }
//     Package = { ok: true, form: 'modjson'|'json'|'js', manifest, files: { name: text }, main: name|null,
//                 data: object|null, hash, netId, warnings }
//     (an inline script becomes files['main.js']; an inline data object stays in the manifest; a data file is parsed)
//   fromText(text) / fromFiles(list of File-like {name, size, text()}) / fromUrl(url, { fetch, timeoutMs })
//     -> Promise<Package | { ok:false, errors }>
//   orderMods(pkgs, { api }) -> { order: [id], blocked: { id: ja reason } }
//     pkgs = [{ manifest, order? }]: `requires` (hard: missing / wrong major / blocked -> blocked) and `loadAfter`
//     (soft: ignored when absent, dropped when it closes a cycle); ties by `order`, then id; hard cycles -> blocked.
import { MOD_ERRORS as E } from '../ui/strings.js';
import { validateManifest, ensureCompatible, majorOf, isFileName, isPlainObject, LIMITS, MOD_API } from './manifest.js';
import { modHash, netId } from './hash.js';

const fail = (...errors) => ({ ok: false, errors });

/** UTF-8 byte length (TextEncoder when present). */
export function byteLength(s) {
  if (typeof s !== 'string') return 0;
  if (typeof TextEncoder !== 'undefined') return new TextEncoder().encode(s).length;
  let n = 0; for (let i = 0; i < s.length; i++) { const c = s.charCodeAt(i); n += c < 0x80 ? 1 : c < 0x800 ? 2 : 3; } return n;
}

/** JSON.parse that reports the line of a syntax error: { ok, value } | { ok:false, error } (error in Japanese). */
export function parseJSON(text) {
  if (typeof text !== 'string') return { ok: false, error: E.json(1) };
  const t = text.charCodeAt(0) === 0xfeff ? text.slice(1) : text;
  try { return { ok: true, value: JSON.parse(t) }; } catch (e) {
    const msg = String(e && e.message || '');
    let line = 1;
    const lm = /line (\d+)/.exec(msg);
    const pm = /position (\d+)/.exec(msg);
    if (lm) line = Number(lm[1]);
    else if (pm) { const p = Math.min(Number(pm[1]), t.length); for (let i = 0; i < p; i++) if (t.charCodeAt(i) === 10) line++; }
    else if (/end of (JSON )?input/i.test(msg)) line = t.split('\n').length;
    else {
      // newer V8 messages carry no position: find the shortest prefix that fails for another reason than its end
      const bad = (k) => { try { JSON.parse(t.slice(0, k)); return false; } catch (e2) { const m2 = String(e2 && e2.message), p2 = /position (\d+)/.exec(m2); return p2 ? Number(p2[1]) < k : !/end of (JSON )?input/i.test(m2); } };
      let lo = 1, hi = t.length;
      while (lo < hi) { const mid = (lo + hi) >> 1; if (bad(mid)) hi = mid; else lo = mid + 1; }
      for (let i = 0; i < lo - 1; i++) if (t.charCodeAt(i) === 10) line++;
    }
    return { ok: false, error: E.json(line) };
  }
}

const HEADER_RE = /^\s*\/\*@mf-mod\s*([\s\S]*?)\*\//;
/** The manifest JSON of a single-.js mod header ({ ok, value } | { ok:false, error }). */
export function readHeader(js) {
  if (typeof js !== 'string') return { ok: false, error: E.header };
  const src = js.charCodeAt(0) === 0xfeff ? js.slice(1) : js;
  const m = HEADER_RE.exec(src.length > 70000 ? src.slice(0, 70000) : src);
  if (!m) return { ok: false, error: E.header };
  const r = parseJSON(m[1]);
  return r.ok ? r : { ok: false, error: r.error };
}

function checkFiles(files, allowEmpty = false) {
  if (!isPlainObject(files)) return [E.noPackage];
  const names = Object.keys(files);
  if (!names.length && !allowEmpty) return [E.noPackage];
  if (names.length > LIMITS.files) return [E.tooManyFiles];
  let bytes = 0;
  for (const n of names) {
    if (!isFileName(n) || !/\.(json|m?js)$/i.test(n)) return [E.fileType(String(n).slice(0, 64))];
    if (typeof files[n] !== 'string') return [E.noPackage];
    if (files[n].length > LIMITS.bytes) return [E.tooBig];
    bytes += byteLength(files[n]);
    if (bytes > LIMITS.bytes) return [E.tooBig];
  }
  return null;
}

/** Validate a manifest object against the files it names and build the Package. */
function finish(form, raw, files, warnings0 = []) {
  const v = validateManifest(raw);
  if (!v.ok) return fail(...v.errors);
  const manifest = v.manifest, out = {};
  for (const n of Object.keys(files)) out[n] = files[n];
  let main = null, data = null;
  if (manifest.type === 'script') {
    if (manifest.script != null) {                       // inline bundle -> a real file, so every form hashes alike
      if (out['main.js'] !== undefined && out['main.js'] !== manifest.script) return fail(E.mainName('main.js'));
      out['main.js'] = manifest.script; manifest.main = 'main.js'; manifest.script = null;
    }
    main = manifest.main;
    if (typeof out[main] !== 'string') return fail(E.mainMissing(main));
  }
  if (typeof manifest.data === 'string') {
    if (typeof out[manifest.data] !== 'string') return fail(E.mainMissing(manifest.data));
    const r = parseJSON(out[manifest.data]);
    if (!r.ok) return fail(r.error);
    if (!isPlainObject(r.value)) return fail(E.dataType);
    data = r.value;
  } else if (isPlainObject(manifest.data)) data = manifest.data;
  const sizeErr = checkFiles(out, true);
  if (sizeErr) return fail(...sizeErr);
  const pkg = { ok: true, form, manifest, files: out, main, data, warnings: warnings0.concat(v.warnings) };
  pkg.hash = modHash(manifest, out);
  pkg.netId = netId(pkg);
  return pkg;
}

/** Parse a package (text of one file, or { files: { name: text } }). Never throws. */
export function parsePackage(input) {
  try {
    if (typeof input === 'string') return fromTextSync(input);
    const files = input && input.files;
    const err = checkFiles(files);
    if (err) return fail(...err);
    const names = Object.keys(files);
    const modJson = names.find((n) => n.toLowerCase() === 'mod.json');
    if (modJson) {
      const r = parseJSON(files[modJson]);
      if (!r.ok) return fail(r.error);
      const rest = {};
      for (const n of names) if (n !== modJson) rest[n] = files[n];
      return finish(names.length === 1 ? 'json' : 'modjson', r.value, rest);
    }
    const json = names.filter((n) => /\.json$/i.test(n)), js = names.filter((n) => /\.m?js$/i.test(n));
    if (names.length === 1 && json.length === 1) {
      const r = parseJSON(files[json[0]]);
      if (!r.ok) return fail(r.error);
      return finish('json', r.value, {});
    }
    if (js.length === 1 && json.length === 0) {
      const h = readHeader(files[js[0]]);
      if (!h.ok) return fail(h.error);
      if (!isPlainObject(h.value)) return fail(E.notObject);
      if (h.value.type !== 'script') return fail(E.headerType);
      const raw = {};
      for (const k of Object.keys(h.value)) if (k !== 'main' && k !== 'script') raw[k] = h.value[k];
      raw.main = js[0];
      return finish('js', raw, { [js[0]]: files[js[0]] });
    }
    return fail(E.noPackage);
  } catch (e) {
    return fail(E.noPackage);
  }
}

function fromTextSync(text) {
  if (typeof text !== 'string' || !text.trim()) return fail(E.noPackage);
  if (text.length > LIMITS.bytes) return fail(E.tooBig);
  const t = text.replace(/^﻿/, '').trimStart();
  if (t.startsWith('{')) return parsePackage({ files: { 'mod.json': text } });
  if (HEADER_RE.test(t)) return parsePackage({ files: { 'main.js': text } });
  return fail(E.noPackage);
}

/** Pasted text: a manifest JSON (inline data / script) or a single .js with the header. */
export async function fromText(text) { return parsePackage(typeof text === 'string' ? text : ''); }

/** Picked files (FileList or array of {name, size, text()}). mod.json + its siblings, one .json, or one .js. */
export async function fromFiles(list) {
  try {
    const arr = list ? Array.from(list) : [];
    if (!arr.length) return fail(E.noPackage);
    if (arr.length > LIMITS.files) return fail(E.tooManyFiles);
    let size = 0;
    for (const f of arr) {
      if (!f || !isFileName(f.name) || !/\.(json|m?js)$/i.test(f.name)) return fail(E.fileType(String(f?.name ?? '').slice(0, 64)));
      size += Number(f.size) || 0;
      if (size > LIMITS.bytes) return fail(E.tooBig);
    }
    const files = {};
    for (const f of arr) files[f.name] = String(await f.text());
    const single = arr.length === 1 && !/^mod\.json$/i.test(arr[0].name) && /\.json$/i.test(arr[0].name);
    if (single) return parsePackage({ files: { 'mod.json': files[arr[0].name] } });   // one .json = inline form
    return parsePackage({ files });
  } catch (e) {
    return fail(E.noPackage);
  }
}

async function getText(fetchFn, url, timeoutMs) {
  let timer = null;
  const ctl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timeout = new Promise((_, rej) => { timer = setTimeout(() => { ctl?.abort(); rej(Object.assign(new Error('timeout'), { code: 'timeout' })); }, timeoutMs); });
  try {
    const res = await Promise.race([fetchFn(url, { cache: 'no-store', mode: 'cors', signal: ctl?.signal }), timeout]);
    if (!res || !res.ok) throw Object.assign(new Error('status'), { code: 'status', status: res ? res.status : 0 });
    const len = Number(res.headers?.get?.('content-length'));
    if (len > LIMITS.bytes) throw Object.assign(new Error('big'), { code: 'big' });
    const text = await Promise.race([res.text(), timeout]);
    if (text.length > LIMITS.bytes) throw Object.assign(new Error('big'), { code: 'big' });
    return text;
  } finally { clearTimeout(timer); }
}
function urlError(e) {
  if (e && e.code === 'timeout') return E.timeout;
  if (e && e.code === 'big') return E.tooBig;
  if (e && e.code === 'status') return E.fetch(`HTTP ${e.status}`);
  if (e && e.name === 'AbortError') return E.timeout;
  return E.cors;                                     // fetch() TypeError: network failure or CORS refusal
}

/**
 * Load a package from a URL: a mod.json (its main / data siblings are fetched relative to it), a single .json or a
 * single .js. opts.fetch (default globalThis.fetch), opts.timeoutMs (default 10000).
 */
export async function fromUrl(url, opts = {}) {
  const fetchFn = opts.fetch || (typeof fetch !== 'undefined' ? fetch.bind(globalThis) : null);
  const timeoutMs = opts.timeoutMs ?? 10000;
  let u;
  try { u = new URL(String(url)); } catch (e) { return fail(E.fetch('URL')); }
  if (u.protocol !== 'https:' && u.protocol !== 'http:') return fail(E.fetch('URL'));
  if (!fetchFn) return fail(E.cors);
  try {
    const text = await getText(fetchFn, u.href, timeoutMs);
    const base = u.pathname.split('/').pop() || 'mod.json';
    if (/\.m?js$/i.test(base)) {
      const r = parsePackage({ files: { [isFileName(base) ? base : 'main.js']: text } });
      if (r.ok) r.source = { type: 'url', url: u.href };
      return r;
    }
    const j = parseJSON(text);
    if (!j.ok) return fail(j.error);
    const raw = j.value, files = { 'mod.json': text };
    if (isPlainObject(raw)) {
      for (const key of ['main', 'data']) {
        const n = raw[key];
        if (typeof n === 'string' && isFileName(n) && !(key === 'main' && typeof raw.script === 'string')) {
          if (Object.keys(files).length >= LIMITS.files) return fail(E.tooManyFiles);
          files[n] = await getText(fetchFn, new URL(n, u).href, timeoutMs);
        }
      }
    }
    const r = parsePackage({ files });
    if (r.ok) r.source = { type: 'url', url: u.href };
    return r;
  } catch (e) {
    return fail(urlError(e));
  }
}

/** Dependency / soft order of the enabled packages. Never throws. */
export function orderMods(pkgs, { api = MOD_API } = {}) {
  const blocked = {}, byId = new Map();
  const list = Array.isArray(pkgs) ? pkgs : [];
  for (let i = 0; i < list.length; i++) {
    const p = list[i], m = p && p.manifest;
    if (!m || typeof m.id !== 'string') continue;
    if (byId.has(m.id)) { blocked[m.id] = E.duplicate(m.id); continue; }       // ambiguous: neither copy loads
    const ord = Number.isFinite(p.order) ? p.order : i;
    byId.set(m.id, { id: m.id, m, ord });
    if (byId.size > LIMITS.mods) { blocked[m.id] = E.tooManyMods; byId.delete(m.id); continue; }
    const why = ensureCompatible(m, api);
    if (why) blocked[m.id] = why;
  }
  const live = (id) => byId.has(id) && !blocked[id];
  // hard requirements: missing / wrong major / blocked dependency (propagated to a fixpoint)
  for (let changed = true; changed;) {
    changed = false;
    for (const n of byId.values()) {
      if (blocked[n.id]) continue;
      for (const dep of Object.keys(n.m.requires || {})) {
        const d = byId.get(dep);
        let why = null;
        if (!d) why = E.missingDep(dep);
        else if (majorOf(d.m.version) !== n.m.requires[dep]) why = E.depVersion(dep, n.m.requires[dep]);
        else if (blocked[dep]) why = E.depBlocked(dep);
        if (why) { blocked[n.id] = why; changed = true; break; }
      }
    }
  }
  // Kahn with soft edges; on a stall drop the soft edges among the rest, then block hard cycles
  const order = [], done = new Set();
  let dropSoft = false;
  const cmp = (a, b) => (a.ord - b.ord) || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0);
  const depsOf = (n, soft) => {
    const out = Object.keys(n.m.requires || {}).filter(live);
    if (soft) for (const d of n.m.loadAfter || []) if (live(d) && !out.includes(d)) out.push(d);
    return out;
  };
  for (let guard = 0; guard < 4 * LIMITS.mods + 8; guard++) {
    const rest = [...byId.values()].filter((n) => !blocked[n.id] && !done.has(n.id));
    if (!rest.length) break;
    const ready = rest.filter((n) => depsOf(n, !dropSoft).every((d) => done.has(d))).sort(cmp);
    if (ready.length) { done.add(ready[0].id); order.push(ready[0].id); dropSoft = false; continue; }
    if (!dropSoft) { dropSoft = true; continue; }
    // hard cycle among `rest`: block every node on a cycle, then their dependents (missing-dep reason)
    const restIds = new Set(rest.map((n) => n.id));
    const onCycle = rest.filter((n) => reaches(n.id, n.id, (id) => depsOf(byId.get(id), false).filter((d) => restIds.has(d))));
    for (const n of onCycle) blocked[n.id] = E.cycle;
    for (let changed = true; changed;) {
      changed = false;
      for (const n of rest) {
        if (blocked[n.id]) continue;
        const bad = Object.keys(n.m.requires || {}).find((d) => blocked[d]);
        if (bad) { blocked[n.id] = E.depBlocked(bad); changed = true; }
      }
    }
    dropSoft = false;
  }
  return { order, blocked };
}
/** Is `target` reachable from `from` in one or more steps along next()? */
function reaches(from, target, next) {
  const seen = new Set(), stack = [...next(from)];
  while (stack.length) {
    const id = stack.pop();
    if (id === target) return true;
    if (seen.has(id)) continue;
    seen.add(id);
    for (const d of next(id)) stack.push(d);
  }
  return false;
}
