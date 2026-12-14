// APK build check (no device needed): runs the APK's own static server (tools/apk/java AssetHttpServer) on a desktop JVM
// over the prepared web build in tools/apk/build/assets/www, then boots the game from it in headless Chromium:
// boot, MIME types, path safety, service-worker precache, and a reload with the server stopped (offline from the cache).
// Run `npm run build:apk` first.   node tests/apk.cjs
const { chromium } = require('playwright');
const { spawn, execFileSync } = require('node:child_process');
const path = require('node:path');
const fs = require('node:fs');
const os = require('node:os');

const ROOT = path.resolve(__dirname, '..');
const APKDIR = path.join(ROOT, 'tools', 'apk');
const WWW = path.join(APKDIR, 'build', 'assets', 'www');
const IDX = path.join(APKDIR, 'build', 'assets', 'www.idx');
const PORT = 47715;
const ARGS = ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'];

function assert(c, m) { if (!c) throw new Error(`assertion failed: ${m}`); console.log(`ok - ${m}`); }

(async () => {
  const t0 = Date.now();
  if (!fs.existsSync(IDX)) throw new Error('run `npm run build:apk` first (tools/apk/build missing)');
  const cls = fs.mkdtempSync(path.join(os.tmpdir(), 'mf-apk-'));
  execFileSync('javac', ['--release', '8', '-nowarn', '-Xlint:-options', '-d', cls,
    path.join(APKDIR, 'java', 'app', 'magiafracta', 'vr', 'AssetHttpServer.java'), path.join(APKDIR, 'test', 'DesktopServer.java')], { stdio: 'inherit' });
  let server = null, browser = null;
  const startServer = (www = WWW, idxFile = IDX) => new Promise((resolve, reject) => {
    server = spawn('java', ['-cp', cls, 'DesktopServer', www, idxFile, String(PORT)], { stdio: ['ignore', 'pipe', 'inherit'] });
    server.stdout.on('data', (d) => { const m = /READY (\d+)/.exec(String(d)); if (m) resolve(+m[1]); });
    server.on('exit', (c) => reject(new Error(`server exited ${c}`)));
  });
  try {
    const port = await startServer();
    assert(port === PORT, `server listening on 127.0.0.1:${port}`);
    const base = `http://127.0.0.1:${port}`;

    // ---- raw HTTP behaviour
    const idx = fs.readFileSync(IDX, 'utf8').trim().split('\n').map((l) => l.split('\t')[0]);
    const js = idx.find((f) => /^assets\/index-.*\.js$/.test(f));
    const glb = idx.find((f) => f.endsWith('.glb'));
    const r1 = await fetch(`${base}/${js}`);
    assert(r1.status === 200 && /^text\/javascript/.test(r1.headers.get('content-type')), `module script served as text/javascript (${r1.headers.get('content-type')})`);
    assert(+r1.headers.get('content-length') === fs.statSync(path.join(WWW, js)).size, 'content-length matches the file');
    const r2 = await fetch(`${base}/${glb}`);
    assert(r2.status === 200 && r2.headers.get('content-type') === 'model/gltf-binary', 'glb served as model/gltf-binary');
    const buf = Buffer.from(await r2.arrayBuffer());
    assert(buf.equals(fs.readFileSync(path.join(WWW, glb))), 'glb bytes identical');
    const r3 = await fetch(`${base}/?test`);
    assert(r3.status === 200 && /text\/html/.test(r3.headers.get('content-type')) && (await r3.text()).includes("register('./sw.js')"), '/ serves index.html with the service-worker registration');
    assert((await fetch(`${base}/nope.js`)).status === 404, 'unknown file -> 404');
    const raw = execFileSync('bash', ['-c', `exec 3<>/dev/tcp/127.0.0.1/${port}; printf 'GET /../../etc/passwd HTTP/1.1\\r\\nHost: x\\r\\n\\r\\n' >&3; head -c 40 <&3`]).toString();
    assert(/^HTTP\/1\.1 404/.test(raw), `path traversal refused (${raw.split('\r\n')[0]})`);
    assert((await fetch(`${base}/index.html`, { method: 'POST' })).status === 405, 'POST -> 405');

    // ---- boot the game from the in-app server
    browser = await chromium.launch({ args: ARGS });
    const ctx = await browser.newContext({ viewport: { width: 1280, height: 720 } });
    const page = await ctx.newPage();
    const errs = [];
    page.on('pageerror', (e) => errs.push(e.message));
    await page.goto(`${base}/?test`);
    await page.waitForFunction(() => window.__game || window.__bootError, null, { timeout: 120000 });
    assert(!(await page.evaluate(() => window.__bootError || null)), 'game booted from the in-app server');
    const st = await page.evaluate(() => { window.__game.step(30); const g = window.__game.game; return { mode: g.modes.current?.id, n: g.spells.list.length, nImpl: 10 + g.arsenal.implemented.length, avatars: !g.avatars?.__null, errors: window.__game.errors.length, secure: isSecureContext, xr: 'xr' in navigator }; });
    assert(st.mode === 'title' && st.n >= 156 && st.n === st.nImpl && st.avatars && st.errors === 0, `title, every implemented arsenal entry (156+) registered, avatars, no game errors (${JSON.stringify(st)})`);
    assert(st.secure, '127.0.0.1 is a secure context (WebXR allowed)');

    // ---- service worker precache
    const sw = await page.evaluate(async () => {
      const reg = await Promise.race([navigator.serviceWorker.ready, new Promise((r) => setTimeout(() => r(null), 60000))]);
      if (!reg) return { active: false, names: await caches.keys(), n: 0 };
      const names = await caches.keys();
      if (!names.length) return { active: !!reg.active, names, n: 0 };
      const c = await caches.open(names[0]);
      for (let i = 0; i < 120; i++) { if ((await c.keys()).length > 50) break; await new Promise((r) => setTimeout(r, 500)); }
      return { active: !!reg.active, names, n: (await c.keys()).length };
    });
    const precache = idx.filter((f) => f !== 'sw.js' && !/\.(md|txt)$/i.test(f)).length + 1;
    assert(sw.active && sw.names.length === 1 && sw.n >= precache, `service worker cached every file (${sw.n}/${precache})`);

    // ---- server stopped (process killed by the system): the game still loads from the cache
    server.kill('SIGKILL'); server = null;
    await new Promise((r) => setTimeout(r, 300));
    await page.goto(`${base}/?test`);
    await page.waitForFunction(() => window.__game || window.__bootError, null, { timeout: 120000 });
    const st2 = await page.evaluate(() => { window.__game.step(10); return { boot: window.__bootError || null, n: window.__game.game.spells.list.length }; });
    assert(!st2.boot && st2.n === st.n, 'game boots again with the server stopped (offline from the service-worker cache)');
    // lazy-loaded human models still load offline
    const av = await page.evaluate(async () => {
      const g = window.__game.game;
      try { await g.avatars.preload(['verna'], true); return 'ok'; } catch (e) { return String(e && e.message || e); }
    });
    assert(av === 'ok', `lazy avatar preset loads offline (${av})`);
    // ---- APK update: a new build on the same origin must show on the very first launch after the update
    const upd = fs.mkdtempSync(path.join(os.tmpdir(), 'mf-apk-upd-'));
    fs.cpSync(WWW, path.join(upd, 'www'), { recursive: true });
    const ih = path.join(upd, 'www', 'index.html');
    fs.writeFileSync(ih, fs.readFileSync(ih, 'utf8').replace('</head>', '<!-- update-check B -->\n</head>'));
    execFileSync('node', [path.join(APKDIR, 'prepare-www.mjs'), path.join(upd, 'www'), path.join(upd, 'www.idx'), path.join(APKDIR, 'sw.template.js')], { stdio: 'ignore' });
    await startServer(path.join(upd, 'www'), path.join(upd, 'www.idx'));
    await page.goto(`${base}/?test`);
    await page.waitForFunction(() => window.__game || window.__bootError, null, { timeout: 120000 });
    assert((await page.content()).includes('update-check B'), 'after an APK update the first launch already runs the new build (network-first page)');
    const caches2 = await page.evaluate(async () => {
      for (let i = 0; i < 120; i++) { const k = await caches.keys(); if (k.length === 1 && (await (await caches.open(k[0])).keys()).length > 50) return k; await new Promise((r) => setTimeout(r, 500)); }
      return caches.keys();
    });
    assert(caches2.length === 1, `old cache replaced by the new one (${caches2})`);
    fs.rmSync(upd, { recursive: true, force: true });
    assert(errs.length === 0, `no page errors (${errs.slice(0, 3)})`);
    console.log(`PASS apk (${((Date.now() - t0) / 1000).toFixed(1)}s)`);
  } catch (e) {
    console.log('FAIL apk:', e.stack || e);
    process.exitCode = 1;
  } finally {
    if (browser) await browser.close().catch(() => {});
    if (server) server.kill('SIGKILL');
  }
})();
