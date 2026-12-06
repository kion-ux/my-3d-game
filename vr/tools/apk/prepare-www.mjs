// Prepares the web build for the APK: writes the offline-cache service worker (sw.js), registers it from index.html,
// and writes the file index (path<TAB>bytes) that the in-app server uses as its whitelist.
// Usage: node prepare-www.mjs <wwwDir> <indexOut> <swTemplate>
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';

const [www, indexOut, swTemplate] = process.argv.slice(2);
if (!www || !indexOut || !swTemplate) { console.error('usage: prepare-www.mjs <wwwDir> <indexOut> <swTemplate>'); process.exit(2); }

const SKIP = new Set(['.nojekyll', 'sw.js']);
const list = [];
(function walk(dir, rel) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const r = rel ? `${rel}/${e.name}` : e.name;
    if (e.isDirectory()) walk(path.join(dir, e.name), r);
    else if (!SKIP.has(e.name)) list.push(r);
  }
})(www, '');
list.sort();

// registration snippet (APK build only; the GitHub Pages build stays untouched)
const indexPath = path.join(www, 'index.html');
let html = fs.readFileSync(indexPath, 'utf8');
const REG = `<script>if ('serviceWorker' in navigator) addEventListener('load', () => navigator.serviceWorker.register('./sw.js').catch(() => {}));</script>`;
if (!html.includes("register('./sw.js')")) html = html.replace('</body>', `${REG}\n</body>`);
fs.writeFileSync(indexPath, html);

// cache name changes with the content, so an updated APK replaces the old cache
const hash = crypto.createHash('sha256');
for (const f of list) { hash.update(f); hash.update(fs.readFileSync(path.join(www, f))); }
const cache = `magia-fracta-${hash.digest('hex').slice(0, 16)}`;
const precache = ['./', ...list.filter((f) => !/\.(md|txt)$/i.test(f)).map((f) => `./${f}`)];
const tpl = fs.readFileSync(swTemplate, 'utf8');
if (!tpl.includes("const CACHE = '__CACHE__';") || !tpl.includes('const FILES = __FILES__;')) throw new Error('sw template markers missing');
// function replacers: no $-pattern expansion in file names
const sw = tpl.replace("const CACHE = '__CACHE__';", () => `const CACHE = ${JSON.stringify(cache)};`)
  .replace('const FILES = __FILES__;', () => `const FILES = ${JSON.stringify(precache)};`);
fs.writeFileSync(path.join(www, 'sw.js'), sw);
list.push('sw.js');

const lines = list.map((f) => `${f}\t${fs.statSync(path.join(www, f)).size}`);
fs.writeFileSync(indexOut, lines.join('\n') + '\n');
const total = list.reduce((s, f) => s + fs.statSync(path.join(www, f)).size, 0);
console.log(`www: ${list.length} files, ${(total / 1048576).toFixed(1)} MB, cache ${cache}, precache ${precache.length}`);
