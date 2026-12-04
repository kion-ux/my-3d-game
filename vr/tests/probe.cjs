const { chromium } = require('playwright');
const path = require('node:path');
(async () => {
  const root = path.resolve(__dirname, '..');
  const { createServer } = await import('vite');
  const server = await createServer({ root, logLevel: 'error', server: { port: 0, host: '127.0.0.1' } });
  await server.listen();
  const url = server.resolvedUrls.local[0];
  const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--enable-webgl'] });
  const page = await browser.newPage({ viewport: { width: 1280, height: 720 } });
  page.on('console', (m) => { const t = m.text(); if (!t.includes('GPU stall') && !t.includes('[vite]')) console.log('[console]', m.type(), t); });
  page.on('pageerror', (e) => console.log('[pageerror]', e.message));
  for (const q of ['', '?emu=1']) {
    const t0 = Date.now();
    await page.goto(url + q);
    await page.waitForFunction(() => window.__probe && (window.__probe.stage === 'error' || window.__probe.frames > 60), null, { timeout: 30000 }).catch((e) => console.log('wait fail', e.message));
    console.log(q || '(flat)', (Date.now() - t0) + 'ms', JSON.stringify(await page.evaluate(() => window.__probe)));
    await page.screenshot({ path: path.join(process.argv[2] || '/tmp', `probe${q ? '_emu' : ''}.png`) });
  }
  await browser.close(); await server.close(); process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
