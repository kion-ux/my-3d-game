// World map of the open-world plan for human review (PLAN WP3): regions, height shading, water, rivers, roads, bridges,
// POIs (numbered: the legend goes to stdout) with their footprints and stone puzzle fans, and the planned scatter.
// Writes tests/shots/worldmap.ppm (+ an optional PNG). Pure node, no browser.
//   node tools/worldmap.mjs [seed=20261204] [--scale 1] [--png out.png] [--no-scatter] [--extent 1024] [--view cx,cz,size]
import { mkdirSync, writeFileSync } from 'node:fs';
import { deflateSync } from 'node:zlib';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const { WORLD } = await import(ROOT + '/src/core/config.js');
const W = await import(ROOT + '/src/world/worldPlan.js');
const { REGIONS } = await import(ROOT + '/src/world/regions.js');
const TP = await import(ROOT + '/src/world/tilePlan.js');

const args = process.argv.slice(2);
const flag = (n, d) => { const i = args.indexOf(n); return i >= 0 ? args[i + 1] : d; };
const seed = +(args.find((a, i) => !a.startsWith('--') && (i === 0 || !args[i - 1].startsWith('--'))) ?? 20261204);
const scale = +flag('--scale', 1), extent = +flag('--extent', 1024), pngOut = flag('--png', null), scatter = !args.includes('--no-scatter');

const t0 = performance.now();
const plan = W.buildWorldPlan(seed, extent);
const tBuild = performance.now() - t0;
const half = extent / 2, view = (flag('--view', `0,0,${extent}`)).split(',').map(Number), VX = view[0] - view[2] / 2, VZ = view[1] - view[2] / 2;
const N = Math.round(view[2] * scale), water = WORLD.waterLevel ?? -0.6;
const img = new Uint8Array(N * N * 3), Hs = new Float32Array(N * N);
const surf = {};
const rgb = (hex) => [(hex >> 16) & 255, (hex >> 8) & 255, hex & 255];
const mixc = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t];
const REG = REGIONS.map((r) => rgb(r.color));
const SOILC = { 1: rgb(0x8a6c4a), 2: rgb(0x8c8a86), 3: rgb(0xe2d39c), 4: rgb(0xcdb38a) };

// --- terrain
const t1 = performance.now();
const soil = new Uint8Array(N * N), reg = new Uint8Array(N * N), froz = new Float32Array(N * N);
for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
  const x = VX + (i + 0.5) / scale, z = VZ + (j + 0.5) / scale;
  W.baseSurface(plan, x, z, surf);
  const k = j * N + i;
  Hs[k] = surf.h; soil[k] = surf.soil; reg[k] = surf.region; froz[k] = surf.frozen;
}
const tSurf = performance.now() - t1;
for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
  const k = j * N + i, h = Hs[k];
  let c;
  if (h < water) {
    const d = Math.min(1, (water - h) / 5);
    c = mixc([92, 168, 190], [24, 58, 104], Math.sqrt(d));
  } else {
    c = REG[reg[k]].slice();
    const s = soil[k];
    if (SOILC[s]) c = mixc(c, SOILC[s], s === 4 ? 0.85 : 0.55);
    if (froz[k] > 0) c = mixc(c, [240, 244, 248], Math.min(1, froz[k]));
    // hillshade (light from the north-west) + height tint
    const hl = i > 0 ? Hs[k - 1] : h, hu = j > 0 ? Hs[k - N] : h;
    const sh = Math.max(0.55, Math.min(1.35, 1 + ((hl - h) + (hu - h)) * 0.9 * scale));
    const ht = 0.9 + Math.min(0.25, h / 160);
    c = [c[0] * sh * ht, c[1] * sh * ht, c[2] * sh * ht];
  }
  img[k * 3] = Math.max(0, Math.min(255, c[0])); img[k * 3 + 1] = Math.max(0, Math.min(255, c[1])); img[k * 3 + 2] = Math.max(0, Math.min(255, c[2]));
}

// --- drawing helpers (world coordinates)
const px = (x) => Math.floor((x - VX) * scale), pz = (z) => Math.floor((z - VZ) * scale);
function dot(i, j, c, a = 1) {
  if (i < 0 || j < 0 || i >= N || j >= N) return;
  const k = (j * N + i) * 3;
  img[k] += (c[0] - img[k]) * a; img[k + 1] += (c[1] - img[k + 1]) * a; img[k + 2] += (c[2] - img[k + 2]) * a;
}
function line(x0, z0, x1, z1, c, w = 1, a = 1) {
  const l = Math.hypot(x1 - x0, z1 - z0) * scale, n = Math.max(1, Math.ceil(l * 2)), r = (w - 1) / 2;
  for (let s = 0; s <= n; s++) {
    const x = x0 + ((x1 - x0) * s) / n, z = z0 + ((z1 - z0) * s) / n, ci = px(x), cj = pz(z);
    for (let dj = -Math.floor(r); dj <= Math.ceil(r); dj++) for (let di = -Math.floor(r); di <= Math.ceil(r); di++) dot(ci + di, cj + dj, c, a);
  }
}
function circle(x, z, r, c, a = 1) {
  const n = Math.max(16, Math.ceil(r * scale * 6));
  for (let s = 0; s < n; s++) { const t = (s / n) * Math.PI * 2; dot(px(x + Math.cos(t) * r), pz(z + Math.sin(t) * r), c, a); }
}
function disc(x, z, r, c, a = 1) {
  const R = Math.max(0.5, r * scale), ci = px(x), cj = pz(z);
  for (let dj = -Math.ceil(R); dj <= Math.ceil(R); dj++) for (let di = -Math.ceil(R); di <= Math.ceil(R); di++) if (di * di + dj * dj <= R * R) dot(ci + di, cj + dj, c, a);
}
const FONT = { 0: '111101101101111', 1: '010110010010111', 2: '111001111100111', 3: '111001111001111', 4: '101101111001001', 5: '111100111001111', 6: '111100111101111', 7: '111001010010010', 8: '111101111101111', 9: '111101111001111' };
function text(x, z, s, c, k = 2) {
  let i0 = px(x), j0 = pz(z);
  for (const ch of String(s)) {
    const g = FONT[ch];
    if (g) for (let r = 0; r < 5; r++) for (let q = 0; q < 3; q++) if (g[r * 3 + q] === '1') for (let a = 0; a < k; a++) for (let b = 0; b < k; b++) dot(i0 + q * k + a, j0 + r * k + b, c);
    i0 += 4 * k;
  }
}

// grid every 128 m, hub square
for (let g = -half; g <= half; g += 128) { line(g, -half, g, half, [255, 255, 255], 1, 0.12); line(-half, g, half, g, [255, 255, 255], 1, 0.12); }
for (const [a, b, c, d] of [[-64, -64, 64, -64], [64, -64, 64, 64], [64, 64, -64, 64], [-64, 64, -64, -64]]) line(a, b, c, d, [255, 255, 255], 1, 0.35);

// rivers (centre lines), roads, bridges
for (const rv of plan.rivers) for (let i = 0; i < rv.x.length - 1; i++) line(rv.x[i], rv.z[i], rv.x[i + 1], rv.z[i + 1], [40, 110, 200], 1, 0.6);
for (const rd of plan.roads) for (let i = 0; i < rd.pts.length - 1; i++) line(rd.pts[i][0], rd.pts[i][1], rd.pts[i + 1][0], rd.pts[i + 1][1], rd.loop ? [150, 90, 40] : [110, 70, 35], 1, 0.75);
for (const b of plan.bridges) {
  const c = Math.cos(b.yaw), s = Math.sin(b.yaw), e = b.len / 2;
  line(b.x - c * e, b.z + s * e, b.x + c * e, b.z - s * e, [90, 50, 20], Math.max(2, 2.4 * scale));
}
for (const g of plan.gates) disc(g.x, g.z, 2.5, [220, 40, 40]);

// scatter
let counts = {};
if (scatter) {
  const t2 = performance.now(), all = TP.planAll(plan);
  counts.ms = Math.round(performance.now() - t2);
  const col = { tree: [30, 80, 30], pine: [16, 56, 44], bush: [90, 140, 60], boulder: [120, 120, 118], fence: [200, 180, 60], hay: [230, 200, 80], scarecrow: [230, 200, 80], bridge: [90, 50, 20] };
  for (const inst of all) {
    counts[inst.kind] = (counts[inst.kind] || 0) + 1;
    if (inst.kind === 'scatter' || inst.kind === 'prop') disc(inst.x, inst.z, Math.max(0.8, inst.r * 0.45), col[inst.name] || [255, 0, 255], 0.85);
    else if (inst.kind === 'poi') disc(inst.cx, inst.cz, Math.max(0.6, Math.min(inst.r, 3) * 0.5), [60, 30, 20], 0.9);
  }
}

// POIs: footprint, stone fans, numbers
const TYPE_C = { hub: [255, 255, 255], arena: [230, 60, 60], shrine: [250, 220, 90], lair: [190, 60, 190], waystone: [90, 230, 250], stone: [255, 150, 40], camp: [240, 140, 90], vista: [250, 250, 250], lighthouse: [255, 250, 200] };
for (const p of plan.pois) {
  const c = TYPE_C[p.type] || [255, 255, 255];
  circle(p.x, p.z, p.r, c, 0.95);
  if (p.pad) circle(p.x, p.z, p.r + p.pad[2], c, 0.35);
  disc(p.x, p.z, 1.6, c);
  // facing (local +Z = yaw)
  line(p.x, p.z, p.x + Math.sin(p.yaw) * (p.r + 4), p.z + Math.cos(p.yaw) * (p.r + 4), c, 1, 0.8);
  if (p.opts.fan) {
    const f = p.opts.fan, cs = Math.cos(p.yaw), sn = Math.sin(p.yaw), wp = (lx, lz) => [p.x + lx * cs + lz * sn, p.z - lx * sn + lz * cs];
    const P4 = [wp(f[0], f[2]), wp(f[1], f[2]), wp(f[1], f[3]), wp(f[0], f[3])];
    for (let i = 0; i < 4; i++) line(...P4[i], ...P4[(i + 1) % 4], [255, 150, 40], 1, 0.8);
  }
  text(p.x + p.r * 0.7 + 2, p.z - p.r * 0.7 - 10 / scale, p.index, [0, 0, 0], Math.max(2, Math.round(2 * scale)));
  text(p.x + p.r * 0.7 + 1, p.z - p.r * 0.7 - 11 / scale, p.index, [255, 255, 255], Math.max(2, Math.round(2 * scale)));
}

// --- write
const ppm = ROOT + '/tests/shots/worldmap.ppm';
mkdirSync(dirname(ppm), { recursive: true });
writeFileSync(ppm, Buffer.concat([Buffer.from(`P6\n${N} ${N}\n255\n`), Buffer.from(img)]));
if (pngOut) writeFileSync(pngOut, png(img, N, N));
console.log(`seed ${seed} extent ${extent}: plan ${tBuild.toFixed(0)} ms, surface ${tSurf.toFixed(0)} ms (${((tSurf * 1000) / (N * N)).toFixed(2)} us/px), ${N}x${N} -> ${ppm}${pngOut ? ' + ' + pngOut : ''}`);
console.log('instances', JSON.stringify(counts));
console.log('site fails', JSON.stringify(plan.siteFails), 'road fails', JSON.stringify(plan.stats.roadFails || []));
for (const p of plan.pois) console.log(String(p.index).padStart(2), p.id.padEnd(15), `(${p.x.toFixed(0)}, ${p.z.toFixed(0)})`.padEnd(13), 'moved', p.moved.toFixed(1).padStart(4), 'y', p.y.toFixed(2).padStart(6), 'rows', p.rows.length);
console.log('roads', plan.roads.map((r) => `${r.a}-${r.b}${r.loop ? '*' : ''}`).join(' '));
console.log('bridges', plan.bridges.map((b) => `${b.id}@(${b.x.toFixed(0)},${b.z.toFixed(0)}) len ${b.len}`).join(' '));

function png(rgbData, w, h) {
  const raw = Buffer.alloc((w * 3 + 1) * h);
  for (let y = 0; y < h; y++) { raw[y * (w * 3 + 1)] = 0; Buffer.from(rgbData.buffer, rgbData.byteOffset + y * w * 3, w * 3).copy(raw, y * (w * 3 + 1) + 1); }
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; table[n] = c >>> 0; }
  const crc = (buf) => { let c = 0xffffffff; for (const b of buf) c = table[(c ^ b) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
  const chunk = (type, data) => { const len = Buffer.alloc(4); len.writeUInt32BE(data.length); const td = Buffer.concat([Buffer.from(type), data]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([len, td, c]); };
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 2; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), chunk('IHDR', ihdr), chunk('IDAT', deflateSync(raw, { level: 6 })), chunk('IEND', Buffer.alloc(0))]);
}
