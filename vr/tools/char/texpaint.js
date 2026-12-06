// Browser-side texture work for tools/build-characters.mjs (runs in headless Chromium via tools/char/texbake.mjs).
// Classic script: defines window.TexPaint. Everything is deterministic (seeded noise) so builds are reproducible.
//  - resize / tint / atlas the CC0 MakeHuman textures (skin, eyes + teeth + tongue, hair + brows + lashes)
//  - paint the per-preset mage cloth texture (weave, folds, embroidered trims, leather, metal) and a shared normal map
//  - compose the per-preset LOD atlas
// Panels must match PANELS in tools/char/garments.mjs.
(() => {
  const PANELS = {
    robe: [0, 0, 1024, 512], sleeve: [0, 512, 512, 768], layer: [512, 512, 1024, 832],
    leather: [0, 768, 256, 1024], metal: [256, 768, 384, 896], accent: [384, 768, 512, 896],
    trouser: [256, 896, 512, 1024], strip: [512, 832, 1024, 896], cowl: [512, 896, 1024, 1024],
  };
  const rng = (seed) => () => { seed |= 0; seed = (seed + 0x6d2b79f5) | 0; let t = Math.imul(seed ^ (seed >>> 15), 1 | seed); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
  const hex = (c) => { const n = parseInt(c.slice(1), 16); return [(n >> 16) & 255, (n >> 8) & 255, n & 255]; };
  const rgb = (c, k = 1, a = 1) => { const [r, g, b] = typeof c === 'string' ? hex(c) : c; return `rgba(${Math.round(Math.min(255, r * k))},${Math.round(Math.min(255, g * k))},${Math.round(Math.min(255, b * k))},${a})`; };
  const mix = (a, b, t) => { const A = hex(a), B = hex(b); return [A[0] + (B[0] - A[0]) * t, A[1] + (B[1] - A[1]) * t, A[2] + (B[2] - A[2]) * t]; };
  const canvas = (w, h) => { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; };
  const images = new Map();
  async function img(name) {
    if (!images.has(name)) images.set(name, (async () => { const r = await fetch(`/src/${name}`); if (!r.ok) throw new Error(`missing ${name}`); return createImageBitmap(await r.blob()); })());
    return images.get(name);
  }
  async function encode(c, type, q) {
    const blob = await new Promise((res) => c.toBlob(res, type, q));
    const buf = new Uint8Array(await blob.arrayBuffer());
    let s = '';
    for (let i = 0; i < buf.length; i += 0x8000) s += String.fromCharCode.apply(null, buf.subarray(i, i + 0x8000));
    return btoa(s);
  }
  /** Draw a source image scaled into a rect, multiplied by a tint (alpha preserved). */
  function drawTinted(ctx, im, x, y, w, h, tint) {
    const t = canvas(w, h), tc = t.getContext('2d');
    tc.imageSmoothingQuality = 'high';
    tc.drawImage(im, 0, 0, w, h);
    if (tint) {
      tc.globalCompositeOperation = 'multiply'; tc.fillStyle = tint; tc.fillRect(0, 0, w, h);
      tc.globalCompositeOperation = 'destination-in'; tc.drawImage(im, 0, 0, w, h);
    }
    ctx.drawImage(t, x, y);
  }

  // ------------------------------------------------------------------------------------------ fabric primitives
  function noiseLayer(w, h, seed, scale, alpha, mono = true) {
    const sw = Math.max(2, Math.round(w / scale)), sh = Math.max(2, Math.round(h / scale));
    const c = canvas(sw, sh), x = c.getContext('2d'), id = x.createImageData(sw, sh), r = rng(seed);
    for (let i = 0; i < sw * sh; i++) { const v = Math.round(r() * 255); id.data[i * 4] = v; id.data[i * 4 + 1] = mono ? v : Math.round(r() * 255); id.data[i * 4 + 2] = mono ? v : Math.round(r() * 255); id.data[i * 4 + 3] = Math.round(alpha * 255); }
    x.putImageData(id, 0, 0);
    return c;
  }
  function fabric(ctx, R, color, seed, o = {}) {
    const [x0, y0, x1, y1] = R, w = x1 - x0, h = y1 - y0;
    ctx.save(); ctx.beginPath(); ctx.rect(x0, y0, w, h); ctx.clip();
    ctx.fillStyle = rgb(color); ctx.fillRect(x0, y0, w, h);
    // large soft mottling, medium slubs, fine grain
    ctx.globalCompositeOperation = 'soft-light';
    ctx.imageSmoothingEnabled = true; ctx.imageSmoothingQuality = 'high';
    ctx.drawImage(noiseLayer(w, h, seed, 48, 0.5), x0, y0, w, h);
    ctx.drawImage(noiseLayer(w, h, seed + 1, 12, 0.35), x0, y0, w, h);
    ctx.imageSmoothingEnabled = false;
    ctx.drawImage(noiseLayer(w, h, seed + 2, 1, o.grain ?? 0.22), x0, y0, w, h);
    // warp threads (vertical streaks) and weft (horizontal)
    ctx.imageSmoothingEnabled = true;
    ctx.drawImage(noiseLayer(w, 4, seed + 3, 1, o.streak ?? 0.28), x0, y0, w, h);
    ctx.drawImage(noiseLayer(4, h, seed + 4, 1, (o.streak ?? 0.28) * 0.6), x0, y0, w, h);
    ctx.restore();
  }
  /** Vertical fold shading: soft dark / light bands, stronger toward the bottom (t0..1 = where the folds start / are full). */
  function folds(ctx, R, n, phase, strength, top = 0.3) {
    const [x0, y0, x1, y1] = R, w = x1 - x0, h = y1 - y0;
    ctx.save(); ctx.beginPath(); ctx.rect(x0, y0, w, h); ctx.clip();
    const g = canvas(w, 1), gc = g.getContext('2d'), id = gc.createImageData(w, 1);
    for (let i = 0; i < w; i++) {
      const th = (i / w) * Math.PI * 2 - Math.PI;
      const v = 0.6 * Math.sin(n[0] * th + 0.6 + phase) + 0.4 * Math.sin(n[1] * th + 2.1 + phase);
      const s = v > 0 ? 255 : 0;
      id.data[i * 4] = s; id.data[i * 4 + 1] = s; id.data[i * 4 + 2] = s; id.data[i * 4 + 3] = Math.round(Math.abs(v) * strength * 255);
    }
    gc.putImageData(id, 0, 0);
    const m = canvas(w, h), mc = m.getContext('2d');
    mc.drawImage(g, 0, 0, w, h);
    const grad = mc.createLinearGradient(0, 0, 0, h);
    grad.addColorStop(0, 'rgba(0,0,0,0)'); grad.addColorStop(top, 'rgba(0,0,0,0)'); grad.addColorStop(Math.min(1, top + 0.35), 'rgba(0,0,0,1)'); grad.addColorStop(1, 'rgba(0,0,0,1)');
    mc.globalCompositeOperation = 'destination-in'; mc.fillStyle = grad; mc.fillRect(0, 0, w, h);
    ctx.globalCompositeOperation = 'soft-light'; ctx.drawImage(m, x0, y0);
    ctx.restore();
  }
  /** Embroidered band along a line of the texture. dir 'h' (runs along x) or 'v'. */
  function trimBand(ctx, x, y, len, thick, dir, P, motif, seed) {
    ctx.save();
    ctx.translate(x, y); if (dir === 'v') { ctx.rotate(Math.PI / 2); ctx.scale(1, -1); }
    ctx.beginPath(); ctx.rect(0, 0, len, thick); ctx.clip();
    ctx.fillStyle = rgb(P.trim); ctx.fillRect(0, 0, len, thick);
    ctx.globalCompositeOperation = 'soft-light'; ctx.drawImage(noiseLayer(len, thick, seed, 1, 0.3), 0, 0); ctx.globalCompositeOperation = 'source-over';
    // edge piping
    ctx.fillStyle = rgb(P.trim2); ctx.fillRect(0, 0, len, Math.max(2, thick * 0.1)); ctx.fillRect(0, thick - Math.max(2, thick * 0.1), len, Math.max(2, thick * 0.1));
    ctx.fillStyle = 'rgba(0,0,0,0.28)'; ctx.fillRect(0, Math.max(2, thick * 0.1), len, 1.2); ctx.fillRect(0, thick - Math.max(2, thick * 0.1) - 1.2, len, 1.2);
    const cy = thick / 2, a = thick * 0.28, step = thick * 1.15;
    ctx.strokeStyle = rgb(P.trim2); ctx.fillStyle = rgb(P.trim2); ctx.lineWidth = Math.max(1.4, thick * 0.07); ctx.lineJoin = 'round';
    for (let k = 0, px = step / 2; px < len + step; px += step, k++) {
      if (motif === 'diamond') {
        ctx.beginPath(); ctx.moveTo(px - a, cy); ctx.lineTo(px, cy - a); ctx.lineTo(px + a, cy); ctx.lineTo(px, cy + a); ctx.closePath(); ctx.stroke();
        ctx.beginPath(); ctx.arc(px, cy, thick * 0.07, 0, 7); ctx.fill();
        ctx.beginPath(); ctx.arc(px + step / 2, cy, thick * 0.05, 0, 7); ctx.fill();
      } else if (motif === 'wave') {
        ctx.beginPath(); ctx.moveTo(px - step / 2, cy); ctx.quadraticCurveTo(px - step / 4, cy - a * 1.3, px, cy); ctx.quadraticCurveTo(px + step / 4, cy + a * 1.3, px + step / 2, cy); ctx.stroke();
        ctx.beginPath(); ctx.arc(px - step / 4, cy + a * 0.7, thick * 0.05, 0, 7); ctx.arc(px + step / 4, cy - a * 0.7, thick * 0.05, 0, 7); ctx.fill();
      } else if (motif === 'zig') {
        ctx.beginPath(); ctx.moveTo(px - step / 2, cy + a); ctx.lineTo(px, cy - a); ctx.lineTo(px + step / 2, cy + a); ctx.stroke();
        ctx.beginPath(); ctx.moveTo(px - a * 0.5, cy + a); ctx.lineTo(px, cy + a * 0.2); ctx.lineTo(px + a * 0.5, cy + a); ctx.stroke();
      } else if (motif === 'leaf') {
        for (const s of [-1, 1]) { ctx.beginPath(); ctx.ellipse(px + s * a * 0.55, cy - s * a * 0.3, a * 0.6, a * 0.26, s * 0.6, 0, 7); ctx.stroke(); }
        ctx.beginPath(); ctx.moveTo(px - step / 2, cy); ctx.lineTo(px + step / 2, cy); ctx.stroke();
      } else if (motif === 'star') {
        ctx.beginPath(); for (let i = 0; i < 8; i++) { const r = i % 2 ? a * 0.4 : a, t = i * Math.PI / 4; ctx.lineTo(px + Math.cos(t) * r, cy + Math.sin(t) * r); } ctx.closePath(); ctx.stroke();
        ctx.beginPath(); ctx.arc(px + step / 2, cy, thick * 0.06, 0, 7); ctx.fill();
      } else {       // 'bar'
        ctx.fillRect(px - a * 0.9, cy - a * 0.5, a * 1.8, a); ctx.clearRect(0, 0, 0, 0);
        ctx.fillStyle = rgb(P.trim); ctx.fillRect(px - a * 0.55, cy - a * 0.22, a * 1.1, a * 0.44); ctx.fillStyle = rgb(P.trim2);
      }
    }
    // stitched look: tiny highlights
    ctx.globalCompositeOperation = 'soft-light'; ctx.drawImage(noiseLayer(len, 3, seed + 5, 1, 0.35), 0, 0, len, thick);
    ctx.restore();
  }
  function seam(ctx, x0, y0, x1, y1, color = 'rgba(0,0,0,0.35)') {
    ctx.save(); ctx.strokeStyle = color; ctx.lineWidth = 1.6; ctx.beginPath(); ctx.moveTo(x0, y0); ctx.lineTo(x1, y1); ctx.stroke();
    ctx.strokeStyle = 'rgba(255,255,255,0.14)'; ctx.setLineDash([3, 3]); ctx.lineWidth = 1; ctx.beginPath(); ctx.moveTo(x0 + 2.5, y0 + 2.5); ctx.lineTo(x1 + 2.5, y1 + 2.5); ctx.stroke(); ctx.restore();
  }
  function shadeV(ctx, R, stops) {
    const [x0, y0, x1, y1] = R, g = ctx.createLinearGradient(0, y0, 0, y1);
    for (const [t, c] of stops) g.addColorStop(t, c);
    ctx.save(); ctx.fillStyle = g; ctx.fillRect(x0, y0, x1 - x0, y1 - y0); ctx.restore();
  }

  // ------------------------------------------------------------------------------------------ cloth texture
  /** job: { palette: {robe, robe2, layer, trim, trim2, leather, metal, accent, trouser, lining, cowl}, motif, pleatFreq, seed, design: {coat, tabard, mantle, cape} } */
  function paintCloth(job) {
    const c = canvas(1024, 1024), ctx = c.getContext('2d'), P = job.palette, S = job.seed | 0, D = job.design || {};
    ctx.fillStyle = rgb(P.robe); ctx.fillRect(0, 0, 1024, 1024);
    // ---- robe panel: u = angle (0 = back seam, 0.5 = front), v = collar (top) -> hem (bottom)
    const R = PANELS.robe, rw = R[2] - R[0], rh = R[3] - R[1];
    fabric(ctx, R, P.robe, S + 10);
    // two-tone: lower skirt slightly darker, yoke lighter
    shadeV(ctx, R, [[0, 'rgba(255,255,255,0.07)'], [0.2, 'rgba(255,255,255,0)'], [0.72, 'rgba(0,0,0,0)'], [1, 'rgba(0,0,0,0.2)']]);
    folds(ctx, R, job.pleatFreq || [7, 12], 0, 0.5, 0.32);
    // side seams + shoulder yoke seam
    seam(ctx, R[0] + rw * 0.25, R[1] + rh * 0.16, R[0] + rw * 0.25, R[3]); seam(ctx, R[0] + rw * 0.75, R[1] + rh * 0.16, R[0] + rw * 0.75, R[3]);
    // belt shadow at the waist is added by the mesh; front closing band (centre front) + hem border
    const bandW = 30;
    if (D.frontBand !== false) trimBand(ctx, R[0] + rw * 0.5 - bandW / 2, R[1], rh, bandW, 'v', P, job.motif, S + 20);
    trimBand(ctx, R[0], R[3] - 46, rw, 34, 'h', P, job.motif, S + 21);
    ctx.fillStyle = rgb(P.lining, 0.75); ctx.fillRect(R[0], R[3] - 12, rw, 12);
    // collar rim
    ctx.fillStyle = rgb(P.trim, 0.9); ctx.fillRect(R[0], R[1], rw, 7);
    // ---- sleeve panel: v = shoulder (top) -> cuff
    const SL = PANELS.sleeve, sw = SL[2] - SL[0], sh = SL[3] - SL[1];
    fabric(ctx, SL, P.sleeve || P.robe, S + 30);
    folds(ctx, SL, [5, 9], 1.3, 0.4, 0.2);
    shadeV(ctx, SL, [[0, 'rgba(0,0,0,0.16)'], [0.12, 'rgba(0,0,0,0)'], [1, 'rgba(0,0,0,0)']]);
    trimBand(ctx, SL[0], SL[1] + sh * 0.8, sw, 24, 'h', P, job.motif, S + 31);
    ctx.fillStyle = rgb(P.lining, 0.8); ctx.fillRect(SL[0], SL[1] + sh * 0.925, sw, sh * 0.075);
    ctx.fillStyle = 'rgba(0,0,0,0.3)'; ctx.fillRect(SL[0], SL[1] + sh * 0.965, sw, sh * 0.035);
    // ---- layer panel (coat / tabard / mantle / cape)
    const LY = PANELS.layer, lw = LY[2] - LY[0], lh = LY[3] - LY[1];
    fabric(ctx, LY, P.layer, S + 40, { streak: 0.2 });
    folds(ctx, LY, [6, 10], 0.4, 0.35, 0.25);
    trimBand(ctx, LY[0], LY[3] - 30, lw, 24, 'h', P, job.motif, S + 41);
    if (D.tabard) {
      for (const u of [0.05, 0.55]) {
        trimBand(ctx, LY[0] + lw * u, LY[1], lh, 14, 'v', P, 'bar', S + 42);
        trimBand(ctx, LY[0] + lw * (u + 0.4) - 14, LY[1], lh, 14, 'v', P, 'bar', S + 43);
        emblem(ctx, LY[0] + lw * (u + 0.2), LY[1] + lh * 0.3, 34, P, job.emblem || 0);
      }
    } else {
      trimBand(ctx, LY[0], LY[1], lh, 20, 'v', P, job.motif, S + 42);
      trimBand(ctx, LY[2] - 20, LY[1], lh, 20, 'v', P, job.motif, S + 43);
    }
    ctx.fillStyle = rgb(P.trim, 0.9); ctx.fillRect(LY[0], LY[1], lw, 5);
    // ---- leather (boots: v = top of the shaft -> sole)
    const LE = PANELS.leather, ew = LE[2] - LE[0], eh = LE[3] - LE[1];
    fabric(ctx, LE, P.leather, S + 50, { grain: 0.4, streak: 0.08 });
    shadeV(ctx, LE, [[0, 'rgba(255,255,255,0.08)'], [0.5, 'rgba(0,0,0,0)'], [0.88, 'rgba(0,0,0,0.12)'], [0.93, 'rgba(0,0,0,0.55)'], [1, 'rgba(0,0,0,0.65)']]);
    for (const t of [0.1, 0.34]) { ctx.fillStyle = rgb(P.leather, 0.62); ctx.fillRect(LE[0], LE[1] + eh * t, ew, 9); ctx.fillStyle = 'rgba(0,0,0,0.3)'; ctx.fillRect(LE[0], LE[1] + eh * t + 9, ew, 2); ctx.fillStyle = rgb(P.metal); for (let x = 8; x < ew; x += 44) ctx.fillRect(LE[0] + x, LE[1] + eh * t + 2, 7, 5); }
    ctx.fillStyle = rgb(P.leather, 0.7); ctx.fillRect(LE[0], LE[1], ew, 7);
    // ---- metal (buckle)
    const ME = PANELS.metal;
    const mg = ctx.createLinearGradient(ME[0], ME[1], ME[2], ME[3]);
    mg.addColorStop(0, rgb(P.metal, 1.35)); mg.addColorStop(0.5, rgb(P.metal, 0.8)); mg.addColorStop(1, rgb(P.metal, 1.15));
    ctx.fillStyle = mg; ctx.fillRect(ME[0], ME[1], ME[2] - ME[0], ME[3] - ME[1]);
    ctx.strokeStyle = rgb(P.metal, 0.5); ctx.lineWidth = 6; ctx.strokeRect(ME[0] + 14, ME[1] + 14, ME[2] - ME[0] - 28, ME[3] - ME[1] - 28);
    ctx.fillStyle = rgb(P.accent); ctx.beginPath(); ctx.arc((ME[0] + ME[2]) / 2, (ME[1] + ME[3]) / 2, 20, 0, 7); ctx.fill();
    ctx.fillStyle = 'rgba(255,255,255,0.5)'; ctx.beginPath(); ctx.arc((ME[0] + ME[2]) / 2 - 6, (ME[1] + ME[3]) / 2 - 7, 6, 0, 7); ctx.fill();
    // ---- accent (sash)
    const AC = PANELS.accent;
    fabric(ctx, AC, P.accent, S + 60, { streak: 0.4 });
    for (let y = AC[1] + 10; y < AC[3]; y += 18) { ctx.fillStyle = 'rgba(0,0,0,0.13)'; ctx.fillRect(AC[0], y, AC[2] - AC[0], 3); ctx.fillStyle = 'rgba(255,255,255,0.1)'; ctx.fillRect(AC[0], y + 3, AC[2] - AC[0], 2); }
    ctx.fillStyle = rgb(P.trim2, 0.9); ctx.fillRect(AC[0], AC[3] - 9, AC[2] - AC[0], 4);
    // ---- trousers
    fabric(ctx, PANELS.trouser, P.trouser, S + 70);
    // ---- strip (belt / collar band)
    const ST = PANELS.strip, tw = ST[2] - ST[0], th = ST[3] - ST[1];
    fabric(ctx, ST, D.beltCloth ? P.trim : P.leather, S + 80, { grain: 0.35, streak: 0.1 });
    ctx.fillStyle = 'rgba(0,0,0,0.3)'; ctx.fillRect(ST[0], ST[1] + 7, tw, 2); ctx.fillRect(ST[0], ST[3] - 9, tw, 2);
    ctx.fillStyle = rgb(P.metal);
    for (let x = 16; x < tw; x += 40) { ctx.beginPath(); ctx.arc(ST[0] + x, ST[1] + th / 2, 4.5, 0, 7); ctx.fill(); }
    ctx.fillStyle = 'rgba(255,255,255,0.35)';
    for (let x = 16; x < tw; x += 40) { ctx.beginPath(); ctx.arc(ST[0] + x - 1.5, ST[1] + th / 2 - 1.5, 1.6, 0, 7); ctx.fill(); }
    // ---- cowl
    const CW = PANELS.cowl;
    fabric(ctx, CW, P.cowl || P.layer, S + 90);
    shadeV(ctx, CW, [[0, 'rgba(0,0,0,0.3)'], [0.3, 'rgba(0,0,0,0)'], [0.7, 'rgba(255,255,255,0.06)'], [1, 'rgba(0,0,0,0.28)']]);
    return c;
  }
  /** Small original emblems for tabards (abstract: no existing symbols). */
  function emblem(ctx, x, y, r, P, id) {
    ctx.save(); ctx.translate(x, y); ctx.strokeStyle = rgb(P.trim2); ctx.fillStyle = rgb(P.trim2); ctx.lineWidth = 3; ctx.lineJoin = 'round';
    if (id === 0) { for (let i = 0; i < 3; i++) { ctx.beginPath(); ctx.arc(0, 0, r * (0.35 + 0.3 * i), -0.5 + i * 0.9, 2.2 + i * 0.9); ctx.stroke(); } ctx.beginPath(); ctx.arc(0, 0, r * 0.12, 0, 7); ctx.fill(); }
    else if (id === 1) { ctx.beginPath(); for (let i = 0; i < 6; i++) { const t = i * Math.PI / 3 - Math.PI / 2; ctx.lineTo(Math.cos(t) * r, Math.sin(t) * r); } ctx.closePath(); ctx.stroke(); ctx.beginPath(); ctx.moveTo(0, -r * 0.6); ctx.lineTo(r * 0.5, r * 0.4); ctx.lineTo(-r * 0.5, r * 0.4); ctx.closePath(); ctx.stroke(); }
    else { ctx.beginPath(); ctx.moveTo(0, -r); ctx.quadraticCurveTo(r * 0.9, 0, 0, r); ctx.quadraticCurveTo(-r * 0.9, 0, 0, -r); ctx.stroke(); ctx.beginPath(); ctx.moveTo(-r * 0.7, 0); ctx.lineTo(r * 0.7, 0); ctx.stroke(); ctx.beginPath(); ctx.arc(0, 0, r * 0.18, 0, 7); ctx.fill(); }
    ctx.restore();
  }

  // ------------------------------------------------------------------------------------------ shared normal map
  function paintClothNormal() {
    const N = 1024, h = canvas(N, N), ctx = h.getContext('2d');
    ctx.fillStyle = '#808080'; ctx.fillRect(0, 0, N, N);
    const band = (x, y, w, hh, v) => { ctx.fillStyle = `rgb(${v},${v},${v})`; ctx.fillRect(x, y, w, hh); };
    // weave everywhere (fine), then folds, then raised trims
    ctx.globalCompositeOperation = 'soft-light';
    ctx.imageSmoothingEnabled = false;
    ctx.drawImage(noiseLayer(N, N, 7, 1, 0.5), 0, 0);
    ctx.imageSmoothingEnabled = true;
    ctx.drawImage(noiseLayer(N, 6, 8, 1, 0.5), 0, 0, N, N);
    ctx.globalCompositeOperation = 'source-over';
    const R = PANELS.robe, SL = PANELS.sleeve, LY = PANELS.layer, LE = PANELS.leather, ST = PANELS.strip;
    const foldsH = (Rr, n, phase, amp, top) => {
      const w = Rr[2] - Rr[0], hh = Rr[3] - Rr[1], id = ctx.getImageData(Rr[0], Rr[1], w, hh);
      for (let y = 0; y < hh; y++) {
        const k = Math.max(0, Math.min(1, (y / hh - top) / 0.35));
        for (let x = 0; x < w; x++) {
          const t = (x / w) * Math.PI * 2 - Math.PI, v = (0.6 * Math.sin(n[0] * t + 0.6 + phase) + 0.4 * Math.sin(n[1] * t + 2.1 + phase)) * amp * k;
          const o = (y * w + x) * 4; id.data[o] = id.data[o + 1] = id.data[o + 2] = Math.max(0, Math.min(255, id.data[o] + v));
        }
      }
      ctx.putImageData(id, Rr[0], Rr[1]);
    };
    foldsH(R, [7, 12], 0, 70, 0.32); foldsH(SL, [5, 9], 1.3, 50, 0.2); foldsH(LY, [6, 10], 0.4, 45, 0.25);
    band(R[0] + 512 - 15, R[1], 30, 512, 190); band(R[0], R[3] - 46, 1024, 34, 190); band(R[0], R[1], 1024, 7, 185);
    band(SL[0], SL[1] + 256 * 0.8, 512, 24, 190); band(LY[0], LY[3] - 30, 512, 24, 190); band(LY[0], LY[1], 20, 320, 180); band(LY[2] - 20, LY[1], 20, 320, 180);
    for (const t of [0.1, 0.34]) band(LE[0], LE[1] + 256 * t, 256, 9, 200);
    for (let x = 16; x < 512; x += 40) { ctx.fillStyle = '#e0e0e0'; ctx.beginPath(); ctx.arc(ST[0] + x, ST[1] + 32, 4.5, 0, 7); ctx.fill(); }
    // height -> normal (Sobel)
    const src = ctx.getImageData(0, 0, N, N), out = ctx.createImageData(N, N), H = (x, y) => src.data[(((y + N) % N) * N + ((x + N) % N)) * 4];
    for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
      const dx = (H(x + 1, y) - H(x - 1, y)) / 255, dy = (H(x, y + 1) - H(x, y - 1)) / 255;
      let nx = -dx * 2.2, ny = -dy * 2.2, nz = 1; const l = Math.hypot(nx, ny, nz); nx /= l; ny /= l; nz /= l;
      const o = (y * N + x) * 4; out.data[o] = Math.round((nx * 0.5 + 0.5) * 255); out.data[o + 1] = Math.round((-ny * 0.5 + 0.5) * 255); out.data[o + 2] = Math.round((nz * 0.5 + 0.5) * 255); out.data[o + 3] = 255;
    }
    ctx.putImageData(out, 0, 0);
    return h;
  }

  /** Flesh for cut surfaces (stump caps, shared with the sever system): muscle with a bone centre. */
  function paintFlesh(ctx, x, y, s) {
    const g = ctx.createRadialGradient(x + s / 2, y + s / 2, s * 0.04, x + s / 2, y + s / 2, s * 0.7);
    g.addColorStop(0, '#e9dcc0'); g.addColorStop(0.16, '#d8c7a6'); g.addColorStop(0.2, '#7a1512'); g.addColorStop(0.75, '#9b1f1a'); g.addColorStop(0.92, '#c9a08a'); g.addColorStop(1, '#d9b29a');
    ctx.fillStyle = g; ctx.fillRect(x, y, s, s);
    ctx.save(); ctx.beginPath(); ctx.rect(x, y, s, s); ctx.clip(); ctx.globalCompositeOperation = 'soft-light';
    ctx.drawImage(noiseLayer(s, s, 99, 6, 0.6), x, y, s, s); ctx.drawImage(noiseLayer(s, s, 98, 1, 0.3), x, y, s, s); ctx.restore();
  }

  // ------------------------------------------------------------------------------------------ jobs
  const JOBS = {
    /** Plain resize: { src, size, type, quality } */
    async resize(job) {
      const im = await img(job.src), c = canvas(job.size, job.size), ctx = c.getContext('2d');
      ctx.imageSmoothingQuality = 'high'; ctx.drawImage(im, 0, 0, job.size, job.size);
      if (job.grade) { ctx.globalCompositeOperation = 'soft-light'; ctx.fillStyle = job.grade; ctx.fillRect(0, 0, job.size, job.size); }
      return c;
    },
    /** Eyes + teeth + tongue + flesh atlas (1024 x 512): { eyes, teeth, tongue } */
    async face(job) {
      const c = canvas(1024, 512), ctx = c.getContext('2d');
      ctx.imageSmoothingQuality = 'high';
      ctx.fillStyle = '#b9b3ad'; ctx.fillRect(0, 0, 1024, 512);
      ctx.drawImage(await img(job.eyes), 0, 0, 512, 512);
      // the brown iris textures are very saturated and turn red under warm light: pull them toward a natural brown
      if (/brown/i.test(String(job.eyes))) {
        ctx.save(); ctx.beginPath(); ctx.rect(0, 0, 512, 512); ctx.clip();
        ctx.globalCompositeOperation = 'saturation'; ctx.globalAlpha = 0.5; ctx.fillStyle = '#808080'; ctx.fillRect(0, 0, 512, 512);
        ctx.globalCompositeOperation = 'multiply'; ctx.globalAlpha = 0.25; ctx.fillStyle = '#b9a98a'; ctx.fillRect(0, 0, 512, 512);
        ctx.restore();
      }
      ctx.fillStyle = '#d8d2c4'; ctx.fillRect(512, 0, 256, 256);
      ctx.drawImage(await img(job.teeth), 512, 0, 256, 256);
      ctx.drawImage(await img(job.tongue), 768, 0, 256, 256);
      paintFlesh(ctx, 512, 256, 256);
      ctx.fillStyle = '#3a0d0e'; ctx.fillRect(768, 256, 256, 256);      // mouth interior
      return c;
    },
    /** Hair + brows + lashes atlas (1024 x 1024, alpha): { hair, hairTint, brows, browTint, lashes } */
    async hair(job) {
      const c = canvas(1024, 1024), ctx = c.getContext('2d');
      if (job.hair) drawTinted(ctx, await img(job.hair), 0, 0, 1024, 768, job.hairTint);
      // brows: the source strokes are black, so they are re-coloured (not multiplied) and thickened a little:
      // the alpha is drawn several times with small offsets, then filled with the brow colour
      {
        const im = await img(job.brows), t = canvas(512, 256), tc = t.getContext('2d');
        tc.imageSmoothingQuality = 'high';
        for (const [ox, oy] of [[0, 0], [0.8, 0], [-0.8, 0], [0, 0.7]]) tc.drawImage(im, ox, oy, 512, 256);
        tc.globalCompositeOperation = 'source-in'; tc.fillStyle = job.browTint || '#3a332f'; tc.fillRect(0, 0, 512, 256);
        tc.globalCompositeOperation = 'source-atop'; tc.globalAlpha = 0.2; tc.drawImage(im, 0, 0, 512, 256);    // darker strand cores
        ctx.globalAlpha = 0.8; ctx.drawImage(t, 0, 768); ctx.globalAlpha = 1;                                   // hairs, not paint
      }
      drawTinted(ctx, await img(job.lashes), 512, 768, 512, 256, null);
      return c;
    },
    async cloth(job) { return paintCloth(job); },
    async clothNormal() { return paintClothNormal(); },
    /** LOD atlas (1024 x 1024, alpha): quadrants skin | cloth / face | hair, from already produced canvases. */
    async lod(job, made) {
      const c = canvas(1024, 1024), ctx = c.getContext('2d');
      ctx.imageSmoothingQuality = 'high';
      ctx.drawImage(made[job.skin], 0, 0, 512, 512);
      ctx.drawImage(made[job.cloth], 512, 0, 512, 512);
      ctx.drawImage(made[job.face], 0, 512, 512, 256);
      ctx.fillStyle = job.hairFill || '#222'; ctx.fillRect(0, 768, 512, 256);
      ctx.drawImage(made[job.hair], 512, 512, 512, 512);
      return c;
    },
  };
  const made = {};
  window.TexPaint = {
    /** Run one job; returns base64 of the encoded file. Canvases are kept by job.out for later jobs (lod). */
    async run(job) {
      const c = await JOBS[job.kind](job, made);
      made[job.out] = c;
      return encode(c, job.type || 'image/jpeg', job.quality ?? 0.88);
    },
    forget() { for (const k of Object.keys(made)) delete made[k]; },
  };
})();
