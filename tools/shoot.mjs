// 開発用: dev サーバのページを撮影して見た目を確認する
import { chromium } from 'playwright';
import fs from 'node:fs';

const url = process.argv[2] || 'http://localhost:5173/';
const out = process.argv[3] || 'shots/shot.png';
const waitMs = Number(process.argv[4] || 2500);
const script = process.argv[5] || '';

const browser = await chromium.launch({
  executablePath: '/opt/pw-browsers/chromium-1194/chrome-linux/chrome',
  args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader',
         '--disable-dev-shm-usage', '--no-sandbox', '--ignore-gpu-blocklist'],
});
const page = await browser.newPage({ viewport: { width: Number(process.env.VW || 1280), height: Number(process.env.VH || 720) }, deviceScaleFactor: 1 });
const logs = [];
page.on('console', (m) => logs.push(`[${m.type()}] ${m.text()}`));
page.on('pageerror', (e) => logs.push(`[PAGEERROR] ${e.message}\n${e.stack ?? ''}`));
page.on('requestfailed', (r) => logs.push(`[REQFAIL] ${r.url()} ${r.failure()?.errorText}`));

await page.goto(url, { waitUntil: 'load', timeout: 60000 });
await page.waitForTimeout(waitMs);
if (script) { try { const r = await page.evaluate(script); logs.push('[EVAL] ' + JSON.stringify(r)); } catch (e) { logs.push('[EVALERR] ' + e.message); } }
await page.screenshot({ path: out });
fs.writeFileSync(out.replace(/\.png$/, '.log.txt'), logs.join('\n'));
console.log(logs.join('\n') || '(no console output)');
console.log('--> saved', out);
await browser.close();
