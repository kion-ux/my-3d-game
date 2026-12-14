// Mod hashing and online mod lists (design mods.md 2.6 / 4, D14). Pure JS, identical in node, desktop http (no
// crypto.subtle on insecure origins) and Quest Browser.
//
//   canonicalJSON(v)            JSON with sorted object keys (recursive), non-finite numbers -> null, functions /
//                               undefined dropped, depth <= 64 (deeper -> null)
//   cyrb64(str, seed) -> [h1, h2]  two 32-bit lanes (cyrb53 family, full 64 bits kept)
//   modHash(manifest, files)    12 hex chars over canonicalJSON(manifest) + '\n' + files sorted by name
//                               (CRLF normalized to LF, so a checkout with other line endings hashes the same)
//   netId(pkg) -> 'id@hash'     (matches net/protocol.js MOD_RE /^[A-Za-z0-9_.@-]{1,64}$/)
//   parseNetId(s) -> { id, hash } | null
//   diffMods(host, mine) -> { hostOnly: [id], mineOnly: [id], differ: [id] }   (lists of 'id@hash', sorted ids)

/** Canonical JSON text: stable across key order. */
export function canonicalJSON(v) { return canon(v, 0); }
function canon(v, depth) {
  if (depth > 64) return 'null';
  if (v === null) return 'null';
  switch (typeof v) {
    case 'number': return Number.isFinite(v) ? JSON.stringify(v) : 'null';
    case 'string': return JSON.stringify(v);
    case 'boolean': return v ? 'true' : 'false';
    case 'object': {
      if (Array.isArray(v)) {
        let s = '[';
        for (let i = 0; i < v.length; i++) { const x = v[i]; s += (i ? ',' : '') + (x === undefined || typeof x === 'function' ? 'null' : canon(x, depth + 1)); }
        return s + ']';
      }
      const keys = Object.keys(v).sort();
      let s = '{', first = true;
      for (const k of keys) {
        const x = v[k];
        if (x === undefined || typeof x === 'function' || typeof x === 'symbol') continue;
        s += (first ? '' : ',') + JSON.stringify(k) + ':' + canon(x, depth + 1);
        first = false;
      }
      return s + '}';
    }
    default: return 'null';         // undefined / function / symbol / bigint at the top level
  }
}

/** 64-bit string hash (two 32-bit lanes). */
export function cyrb64(str, seed = 0) {
  let h1 = 0xdeadbeef ^ seed, h2 = 0x41c6ce57 ^ seed;
  for (let i = 0; i < str.length; i++) {
    const ch = str.charCodeAt(i);
    h1 = Math.imul(h1 ^ ch, 2654435761);
    h2 = Math.imul(h2 ^ ch, 1597334677);
  }
  h1 = Math.imul(h1 ^ (h1 >>> 16), 2246822507);
  h1 ^= Math.imul(h2 ^ (h2 >>> 13), 3266489909);
  h2 = Math.imul(h2 ^ (h2 >>> 16), 2246822507);
  h2 ^= Math.imul(h1 ^ (h1 >>> 13), 3266489909);
  return [h1 >>> 0, h2 >>> 0];
}
const hex8 = (n) => (n >>> 0).toString(16).padStart(8, '0');

/** 12-hex hash of a string (two cyrb64 runs with different seeds -> 128 bits, first 48 kept). */
export function hashText(s) {
  const a = cyrb64(s, 0), b = cyrb64(s, 0x9e3779b9);
  return (hex8(a[0] ^ b[1]) + hex8(a[1] ^ b[0])).slice(0, 12);
}

/** Hash of a mod package: canonical manifest + every file (name order). files = { name: text }. */
export function modHash(manifest, files) {
  let s = canonicalJSON(manifest ?? null) + '\n';
  if (files && typeof files === 'object') {
    for (const name of Object.keys(files).sort()) {
      const t = files[name];
      s += name + '\u0000' + (typeof t === 'string' ? t.replace(/\r\n?/g, '\n') : '') + '\u0000';
    }
  }
  return hashText(s);
}

const NET_RE = /^([a-z][a-z0-9_]{2,11})@([0-9a-f]{12})$/;
/** 'id@hash' of a package ({ manifest, files, hash? }). */
export function netId(pkg) {
  const id = pkg?.manifest?.id;
  const h = typeof pkg?.hash === 'string' && /^[0-9a-f]{12}$/.test(pkg.hash) ? pkg.hash : modHash(pkg?.manifest, pkg?.files);
  return `${id}@${h}`;
}
/** { id, hash } of an 'id@hash' string, or null. */
export function parseNetId(s) {
  if (typeof s !== 'string' || s.length > 64) return null;
  const m = NET_RE.exec(s);
  return m ? { id: m[1], hash: m[2] } : null;
}

/** Which mods differ between the host's list and mine (entries that are not 'id@hash' are ignored). */
export function diffMods(host, mine) {
  const toMap = (list) => {
    const map = new Map();
    if (!Array.isArray(list)) return map;
    for (let i = 0; i < list.length && i < 96; i++) { const p = parseNetId(list[i]); if (p && !map.has(p.id)) map.set(p.id, p.hash); }
    return map;
  };
  const H = toMap(host), M = toMap(mine);
  const hostOnly = [], mineOnly = [], differ = [];
  for (const [id, h] of H) { if (!M.has(id)) hostOnly.push(id); else if (M.get(id) !== h) differ.push(id); }
  for (const id of M.keys()) if (!H.has(id)) mineOnly.push(id);
  return { hostOnly: hostOnly.sort(), mineOnly: mineOnly.sort(), differ: differ.sort() };
}
