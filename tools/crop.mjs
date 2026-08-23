import { chromium } from 'playwright';
const [ , , src, out, x, y, w, h ] = process.argv;
const b = await chromium.launch({ executablePath: '/opt/pw-browsers/chromium-1194/chrome-linux/chrome', args:['--no-sandbox'] });
const p = await b.newPage({ viewport: { width: +w, height: +h } });
const fs = await import('node:fs');
const data = fs.readFileSync(src).toString('base64');
await p.setContent(`<style>body{margin:0;overflow:hidden}</style><img src="data:image/png;base64,${data}" style="position:absolute;left:${-x}px;top:${-y}px">`);
await p.screenshot({ path: out });
await b.close();
