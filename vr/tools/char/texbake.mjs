// Texture step of the character pipeline: runs tools/char/texpaint.js in headless Chromium (Playwright, the same
// dev tool the tests use) because pure Node has no image codec. Source images are served from the CC0 data set.
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import { ASSETS } from './pack.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));

function loadPlaywright() {
  const require = createRequire(import.meta.url);
  for (const p of ['playwright', '/opt/node-tools/node_modules/playwright']) { try { return require(p); } catch (e) { /* next */ } }
  throw new Error('Playwright is required for the texture step (it is the dev tool the tests already use).');
}

/**
 * Run texture jobs. jobs: [{ kind, out (file name), type, quality, ...}] ; outDir: where files are written.
 * Jobs whose output exists with the same job hash are skipped unless force (dependencies of 'lod' jobs are re-run).
 */
export async function bakeTextures(jobs, outDir, { force = false, log = () => {}, cacheFile = path.join(outDir, '..', '.texcache.json') } = {}) {
  fs.mkdirSync(outDir, { recursive: true });
  fs.mkdirSync(path.dirname(cacheFile), { recursive: true });
  let cache = {};
  try { cache = JSON.parse(fs.readFileSync(cacheFile, 'utf8')); } catch (e) { cache = {}; }
  const painter = fs.readFileSync(path.join(HERE, 'texpaint.js'), 'utf8');
  const ver = crypto.createHash('sha1').update(painter).digest('hex').slice(0, 10);
  const hashOf = (j) => crypto.createHash('sha1').update(ver + JSON.stringify(j)).digest('hex');
  const stale = (j) => force || cache[j.out] !== hashOf(j) || !fs.existsSync(path.join(outDir, j.out));
  if (!jobs.some(stale)) { log('textures up to date'); return { ran: 0 }; }
  const { chromium } = loadPlaywright();
  const browser = await chromium.launch();
  let ran = 0;
  try {
    const page = await browser.newPage();
    await page.route('**/*', (route) => {
      const u = new URL(route.request().url());
      if (u.pathname.startsWith('/src/')) {
        const f = path.join(ASSETS, 'textures', decodeURIComponent(u.pathname.slice(5)));
        if (!fs.existsSync(f)) return route.fulfill({ status: 404, body: 'missing' });
        return route.fulfill({ status: 200, body: fs.readFileSync(f), contentType: f.endsWith('.png') ? 'image/png' : 'image/jpeg' });
      }
      return route.fulfill({ status: 200, contentType: 'text/html', body: '<!doctype html><html><body></body></html>' });
    });
    page.on('pageerror', (e) => log(`[texbake pageerror] ${e.message}`));
    await page.goto('http://assets.local/index.html');
    await page.addScriptTag({ content: painter });
    // group by `group` (preset): canvases of a group are kept for its lod job, then forgotten
    let group = null;
    for (const job of jobs) {
      if (job.group !== group) { await page.evaluate(() => window.TexPaint.forget()); group = job.group; }
      const groupStale = jobs.some((j) => j.group === job.group && stale(j));
      if (!groupStale) continue;
      const b64 = await page.evaluate((j) => window.TexPaint.run(j), job);
      fs.writeFileSync(path.join(outDir, job.out), Buffer.from(b64, 'base64'));
      cache[job.out] = hashOf(job);
      ran++;
    }
  } finally { await browser.close(); }
  fs.writeFileSync(cacheFile, JSON.stringify(cache));
  log(`textures: ${ran} written`);
  return { ran };
}
