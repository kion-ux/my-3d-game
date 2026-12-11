// Headless test harness: Vite dev server + Playwright Chromium (SwiftShader WebGL2) + optional IWER XR emulation.
// Usage (from a .cjs test):
//   const H = require('./lib/harness.cjs');
//   const t = await H.start({ query: 'test&mode=sandbox' });   // opens /?test&mode=sandbox
//   await t.step(60); const s = await t.state(); await t.shot('name'); await t.close();
// Always call t.close() (or use H.run(fn)) so no browser/server stays alive.
const { chromium } = require('playwright');
const path = require('node:path');
const fs = require('node:fs');

const ROOT = path.resolve(__dirname, '..', '..');
const SHOTS = process.env.SHOTS_DIR || path.join(ROOT, 'tests', 'shots');
const ARGS = ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--enable-webgl', '--autoplay-policy=no-user-gesture-required'];

let sharedServer = null;
async function server() {
  if (sharedServer) return sharedServer;
  const { createServer } = await import('vite');
  const s = await createServer({ root: ROOT, logLevel: 'error', server: { port: 0, host: '127.0.0.1', hmr: false } });
  await s.listen();
  sharedServer = { s, url: s.resolvedUrls.local[0] };
  return sharedServer;
}

async function start(opts = {}) {
  const { url } = await server();
  const browser = await chromium.launch({ args: ARGS });
  const page = await browser.newPage({ viewport: { width: opts.width || 1280, height: opts.height || 720 } });
  const logs = [];
  page.on('console', (m) => {
    const t = m.text();
    if (t.includes('GPU stall') || t.includes('[vite]') || t.includes('GL Driver')) return;
    logs.push(`[${m.type()}] ${t}`);
    if (opts.echo) console.log(`[page ${m.type()}] ${t}`);
  });
  page.on('pageerror', (e) => { logs.push(`[pageerror] ${e.message}`); if (opts.echo !== false) console.log('[pageerror]', e.message); });
  let q = opts.query ?? 'test';
  // world profile for every suite: WORLD=classic | open (forwarded unless the query already names one)
  if (process.env.WORLD && !/(^|&)world=/.test(q)) q += `&world=${process.env.WORLD}`;
  await page.goto(`${url}?${q}`);
  await page.waitForFunction(() => window.__game || window.__bootError, null, { timeout: opts.timeout || 90000 });
  const bootError = await page.evaluate(() => window.__bootError || null);
  if (bootError) throw new Error(`boot error: ${bootError.slice(0, 800)}`);
  const t = {
    page, browser, logs,
    /** Run n frames of fixed dt synchronously in the page. */
    step: (n = 1, dt = 1 / 72) => page.evaluate(([n, dt]) => window.__game.step(n, dt), [n, dt]),
    state: () => page.evaluate(() => window.__game.state()),
    errors: () => page.evaluate(() => window.__game.errors.slice()),
    eval: (fn, arg) => page.evaluate(fn, arg),
    async shot(name) {
      fs.mkdirSync(SHOTS, { recursive: true });
      const p = path.join(SHOTS, `${name}.png`);
      await page.screenshot({ path: p });
      return p;
    },
    async close() { await browser.close().catch(() => {}); },
  };
  return t;
}

async function stopServer() { if (sharedServer) { await sharedServer.s.close(); sharedServer = null; } }

/** Run an async test body with guaranteed cleanup and exit code. */
async function run(name, fn) {
  const t0 = Date.now();
  let ok = false;
  try { await fn(); ok = true; } catch (e) { console.error(`FAIL ${name}:`, e && e.stack ? e.stack.split('\n').slice(0, 6).join('\n') : e); }
  await stopServer();
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name} (${((Date.now() - t0) / 1000).toFixed(1)}s)`);
  process.exit(ok ? 0 : 1);
}

function assert(cond, msg) { if (!cond) throw new Error(`assertion failed: ${msg}`); }

module.exports = { start, run, assert, stopServer, ROOT, SHOTS };
