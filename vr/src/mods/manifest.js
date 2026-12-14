// Mod manifest validation (design mods.md 2.2, package MD1). Pure: no DOM, no IndexedDB, no three.js; unit-tested in
// node (tests/unit/mods.test.mjs). Every input is treated as hostile (it comes from a file, a URL or pasted text):
// wrong types, huge numbers, very long strings and prototype keys ('__proto__', 'constructor') never throw and never
// reach an output object as keys; strings are trimmed, stripped of control characters and length-capped.
//
//   validateManifest(obj) -> { ok, manifest, errors: [ja], warnings: [string] }
//     manifest = { id, name, version, author, description, apiVersion, type: 'data'|'script', main, script, data,
//                  requires: { id: major }, loadAfter: [id], online: 'gameplay'|'cosmetic', icon: { glyph, color } }
//     (normalized, JSON-safe; unknown keys are ignored and listed in warnings)
//   ensureCompatible(manifest, api = MOD_API) -> null | ja reason
//   isModId(s), majorOf('1.2.3') -> 1, cleanText(v, max), MOD_API, MOD_API_MIN, LIMITS
import { MOD_ERRORS as E } from '../ui/strings.js';

export const MOD_API = 1;
export const MOD_API_MIN = 1;
export const MOD_ID_RE = /^[a-z][a-z0-9_]{2,11}$/;
/** Ids the game itself uses as namespaces (sandbox 'core', ...) or that are risky as object keys. */
export const RESERVED_IDS = new Set(['core', 'mod', 'mods', 'game', 'magia', 'test', 'constructor', 'prototype', 'tostring', 'valueof', 'hasownproperty']);
export const FILE_RE = /^[A-Za-z0-9_-][A-Za-z0-9_.-]{0,63}$/;
export const VERSION_RE = /^\d{1,4}(\.\d{1,4}){0,2}([-+][0-9A-Za-z.-]{1,20})?$/;
export const COLOR_RE = /^#[0-9a-fA-F]{6}$|^#[0-9a-fA-F]{3}$/;

export const LIMITS = Object.freeze({
  name: 40, author: 40, description: 120, requires: 16, loadAfter: 16,
  files: 8, bytes: 2 * 1024 * 1024, mods: 24,
});

const KNOWN = new Set(['id', 'name', 'version', 'author', 'description', 'apiVersion', 'type', 'main', 'script', 'data',
  'requires', 'loadAfter', 'online', 'icon']);
const has = (o, k) => Object.prototype.hasOwnProperty.call(o, k);
export const isPlainObject = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);

/** Is s a valid mod id ([a-z][a-z0-9_]{2,11}, not reserved)? */
export function isModId(s) { return typeof s === 'string' && MOD_ID_RE.test(s) && !RESERVED_IDS.has(s); }

// C0 / C1 control characters, bidi overrides and zero-width characters (never useful in names, can spoof text)
const CTRL_RE = /[\u0000-\u001f\u007f-\u009f​-‏‪-‮⁦-⁩﻿]/g;
/**
 * Clean player-visible text: strings only (numbers are stringified), control / bidi characters removed, whitespace
 * collapsed, trimmed, at most `max` code points (surrogate pairs are never split). Anything else -> ''.
 */
export function cleanText(v, max) {
  if (typeof v === 'number' && Number.isFinite(v)) v = String(v);
  if (typeof v !== 'string') return '';
  let s = v.length > max * 4 + 16 ? v.slice(0, max * 4 + 16) : v;      // bound the work on huge strings first
  s = s.replace(CTRL_RE, ' ').replace(/\s+/g, ' ').trim();
  const cps = Array.from(s);
  return cps.length > max ? cps.slice(0, max).join('').trim() : s;
}

/** Leading integer of a version / requirement ('1.2.3' -> 1, '^2' -> 2, 3 -> 3, '1.x' -> 1); NaN when none. */
export function majorOf(v) {
  if (typeof v === 'number') return Number.isInteger(v) && v >= 0 && v < 1e4 ? v : NaN;
  if (typeof v !== 'string' || v.length > 32) return NaN;
  const m = /^\s*[\^~=v]?\s*(\d{1,4})(?:\D|$)/.exec(v);
  return m ? Number(m[1]) : NaN;
}

/** Is name a safe relative file name inside a package (no path separators, no '..', no leading dot)? */
export function isFileName(name) { return typeof name === 'string' && FILE_RE.test(name) && !name.includes('..'); }

/** Validate and normalize a manifest object. Never throws. */
export function validateManifest(obj) {
  const errors = [], warnings = [];
  if (!isPlainObject(obj)) return { ok: false, manifest: null, errors: [E.notObject], warnings };
  const get = (k) => (has(obj, k) ? obj[k] : undefined);
  const m = {
    id: '', name: '', version: '1.0.0', author: '', description: '', apiVersion: MOD_API_MIN, type: 'data',
    main: null, script: null, data: null, requires: {}, loadAfter: [], online: 'gameplay', icon: { glyph: '', color: '#9fd0ff' },
  };
  // id
  const id = get('id');
  if (typeof id === 'string' && MOD_ID_RE.test(id)) {
    if (RESERVED_IDS.has(id)) errors.push(E.idReserved(id)); else m.id = id;
  } else errors.push(E.id);
  // texts
  m.name = cleanText(get('name'), LIMITS.name);
  if (!m.name) { if (m.id) { m.name = m.id; warnings.push('name missing: using the id'); } else errors.push(E.name); }
  m.author = cleanText(get('author'), LIMITS.author);
  m.description = cleanText(get('description'), LIMITS.description);
  // version
  const ver = get('version');
  if (ver !== undefined) {
    const v = typeof ver === 'number' && Number.isFinite(ver) ? String(ver) : ver;
    if (typeof v === 'string' && v.length <= 40 && VERSION_RE.test(v.trim())) m.version = v.trim();
    else errors.push(E.version);
  }
  // apiVersion
  const av = get('apiVersion');
  if (av !== undefined) {
    if (typeof av === 'number' && Number.isInteger(av) && av >= 1 && av <= 1e6) m.apiVersion = av;
    else errors.push(E.apiVersion);
  }
  // type / main / script / data
  const type = get('type');
  if (type === 'data' || type === 'script') m.type = type; else errors.push(E.type);
  const main = get('main'), script = get('script'), data = get('data');
  if (m.type === 'script') {
    if (typeof script === 'string' && script.length) {
      if (script.length > LIMITS.bytes) errors.push(E.tooBig); else m.script = script;
    } else if (main !== undefined) {
      if (isFileName(main) && /\.m?js$/.test(main)) m.main = main; else errors.push(E.mainName(cleanText(main, 64)));
    } else errors.push(E.main);
  } else if (main !== undefined || script !== undefined) warnings.push('main / script ignored in a data mod');
  if (data !== undefined && data !== null) {
    if (isPlainObject(data)) m.data = data;                                   // archetypes.normalizeData checks it
    else if (isFileName(data) && /\.json$/.test(data)) m.data = data;          // file name inside the package
    else errors.push(E.dataType);
  } else if (m.type === 'data') errors.push(E.dataMissing);
  // requires: { id: major }
  const req = get('requires');
  if (req !== undefined) {
    if (!isPlainObject(req)) errors.push(E.requires);
    else {
      const keys = Object.keys(req);
      if (keys.length > LIMITS.requires) errors.push(E.requires);
      else for (const k of keys) {
        const maj = majorOf(req[k]);
        if (!isModId(k) || !Number.isFinite(maj) || k === m.id) { errors.push(E.requires); break; }
        m.requires[k] = maj;
      }
    }
  }
  // loadAfter: [id]
  const la = get('loadAfter');
  if (la !== undefined) {
    if (!Array.isArray(la) || la.length > LIMITS.loadAfter) errors.push(E.loadAfter);
    else for (const k of la) {
      if (!isModId(k)) { errors.push(E.loadAfter); break; }
      if (k !== m.id && !m.loadAfter.includes(k)) m.loadAfter.push(k);
    }
  }
  // online
  const on = get('online');
  if (on !== undefined) { if (on === 'gameplay' || on === 'cosmetic') m.online = on; else errors.push(E.online); }
  if (m.online === 'cosmetic' && m.type === 'data' && isPlainObject(m.data)) {
    for (const k of Object.keys(m.data)) if (k !== 'texts' && k !== 'presets') { errors.push(E.cosmeticData); break; }
  }
  // icon
  const icon = get('icon');
  if (isPlainObject(icon)) {
    const g = has(icon, 'glyph') ? cleanText(icon.glyph, 1) : '';
    if (g) m.icon.glyph = g;
    if (has(icon, 'color') && typeof icon.color === 'string' && COLOR_RE.test(icon.color)) m.icon.color = icon.color.toLowerCase();
  }
  if (!m.icon.glyph) m.icon.glyph = Array.from(m.name || '?')[0] || '?';
  // unknown keys: ignored (listed so the author tools can show them)
  for (const k of Object.keys(obj)) if (!KNOWN.has(k)) warnings.push(`unknown key ignored: ${cleanText(k, 32)}`);
  return { ok: errors.length === 0, manifest: errors.length ? null : m, errors, warnings };
}

/** null when the manifest can run on this game's mod API, else the Japanese reason. */
export function ensureCompatible(manifest, api = MOD_API) {
  const v = manifest && manifest.apiVersion;
  if (!Number.isInteger(v)) return E.apiVersion;
  if (v > api) return E.tooNew;
  if (v < MOD_API_MIN) return E.tooOld;
  return null;
}
