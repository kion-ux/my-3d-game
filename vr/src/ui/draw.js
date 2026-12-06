// Canvas 2D drawing helpers shared by every UI canvas (menu panels, wrist HUD, spell wheel, banners).
// Style: dark translucent obsidian with a parchment grain, gold frame lines and ember accents.
// All functions draw in LOGICAL pixels; callers scale the context for the device-pixel ratio.

export const FONT_JP = '"Noto Sans JP","Hiragino Sans","Hiragino Kaku Gothic ProN","Yu Gothic","Meiryo",sans-serif';
export const FONT_SERIF = '"Cinzel","Trajan Pro","Cormorant Garamond",Georgia,"Times New Roman",serif';

export const C = {
  ink: '#f4ecdc',          // main text (ivory)
  inkDim: '#c9b99c',       // secondary text
  inkFaint: 'rgba(244,236,220,0.55)',
  gold: '#f2c46d',
  goldDeep: '#b8873f',
  ember: '#ff8a3d',
  emberDeep: '#d9581f',
  bgTop: 'rgba(27,20,36,0.95)',
  bgBottom: 'rgba(11,8,17,0.96)',
  line: 'rgba(242,196,109,0.42)',
  lineFaint: 'rgba(242,196,109,0.18)',
  hp: ['#ff5a4a', '#ffae5c'],
  mana: ['#3a8bff', '#7ae0ff'],
  ult: ['#e0a030', '#fff0a0'],
};

export const font = (size, weight = 'bold', family = FONT_JP) => `${weight} ${size}px ${family}`;

/** Rounded-rectangle path (does not fill/stroke). */
export function rr(ctx, x, y, w, h, r) {
  r = Math.max(0, Math.min(r, w / 2, h / 2));
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.lineTo(x + w - r, y);
  ctx.arcTo(x + w, y, x + w, y + r, r);
  ctx.lineTo(x + w, y + h - r);
  ctx.arcTo(x + w, y + h, x + w - r, y + h, r);
  ctx.lineTo(x + r, y + h);
  ctx.arcTo(x, y + h, x, y + h - r, r);
  ctx.lineTo(x, y + r);
  ctx.arcTo(x, y, x + r, y, r);
  ctx.closePath();
}

/** '#rrggbb' (or '#rgb') + alpha -> 'rgba(...)'. */
export function rgba(hex, a) {
  if (!hex || hex[0] !== '#') return hex || `rgba(255,255,255,${a})`;
  let h = hex.slice(1);
  if (h.length === 3) h = h[0] + h[0] + h[1] + h[1] + h[2] + h[2];
  const n = parseInt(h, 16);
  return `rgba(${(n >> 16) & 255},${(n >> 8) & 255},${n & 255},${a})`;
}

/** Mix a css hex colour toward white (t>0) or black (t<0). */
export function shade(hex, t) {
  let h = (hex || '#888888').slice(1);
  if (h.length === 3) h = h[0] + h[0] + h[1] + h[1] + h[2] + h[2];
  const n = parseInt(h, 16);
  let r = (n >> 16) & 255, g = (n >> 8) & 255, b = n & 255;
  const k = Math.abs(t), to = t > 0 ? 255 : 0;
  r = Math.round(r + (to - r) * k); g = Math.round(g + (to - g) * k); b = Math.round(b + (to - b) * k);
  return `rgb(${r},${g},${b})`;
}

/** Truncate text with an ellipsis to fit maxW (uses the current ctx.font). */
export function fit(ctx, text, maxW) {
  text = String(text ?? '');
  if (ctx.measureText(text).width <= maxW) return text;
  let lo = 0, hi = text.length;
  while (lo < hi) {
    const mid = (lo + hi + 1) >> 1;
    if (ctx.measureText(text.slice(0, mid) + '…').width <= maxW) lo = mid; else hi = mid - 1;
  }
  return text.slice(0, lo) + '…';
}

// Japanese line-breaking rules (kinsoku): characters that may not start a line, and opening brackets that may not end one.
const NO_START = new Set(Array.from('、。，．,.」』）)〕】〉》］]｝}！？!?・：；:;ーゝゞヽヾ々ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮヵヶ…‥％%'));
const NO_END = new Set(Array.from('「『（(〔【〈《［[｛{“‘'));
const WORD_CH = /[A-Za-z0-9]/;
const WORD_JOIN = '.,:/+-';      // kept inside a run of letters/digits when another letter/digit follows (3.5, 1:30, 2-4)
const WORD_TAIL = '%°';          // kept on the end of a run (100%, 30°)

/** Break units: runs of ASCII letters/digits stay whole (150, 3m, PvE, 0:23); every other character is its own unit. */
function wrapUnits(para) {
  const ch = Array.from(para), out = [];
  for (let i = 0; i < ch.length;) {
    if (!WORD_CH.test(ch[i])) { out.push(ch[i++]); continue; }
    let j = i + 1;
    while (j < ch.length && (WORD_CH.test(ch[j]) || WORD_TAIL.includes(ch[j]) || (WORD_JOIN.includes(ch[j]) && j + 1 < ch.length && WORD_CH.test(ch[j + 1])))) j++;
    out.push(ch.slice(i, j).join(''));
    i = j;
  }
  return out;
}

/**
 * Line wrap for Japanese + Latin text: breaks between characters, keeps Latin words / numbers whole, spaces are break
 * opportunities, and follows kinsoku (no closing mark / small kana at a line start, no opening bracket at a line end).
 * When text is left over after maxLines, the last line ends with '…' (never silently cut).
 */
export function wrap(ctx, text, maxW, maxLines = 99) {
  const out = [];
  let rest = false;
  const width = (units) => ctx.measureText(units.join('')).width;
  const paras = String(text ?? '').split('\n');
  for (let p = 0; p < paras.length && !rest; p++) {
    const units = wrapUnits(paras[p]);
    let line = [];
    for (let k = 0; k < units.length;) {
      const u = units[k];
      if (!line.length && u === ' ') { k++; continue; }                       // no leading spaces
      line.push(u);
      if (width(line) <= maxW) { k++; continue; }
      line.pop();
      if (!line.length) {                                                    // one unit wider than a line: split it
        const chars = Array.from(u);
        if (chars.length > 1) { units.splice(k, 1, ...chars); continue; }
        line.push(u); k++;                                                   // a single glyph: let it overflow
        continue;
      }
      // break before units[k]
      const carry = [];
      // push the last unit down with a closing mark (and any closing marks before it: 「…庫」。 never starts with 」)
      if (NO_START.has(Array.from(u)[0]) && line[line.length - 1] !== ' ') while (line.length > 1 && (!carry.length || NO_START.has(Array.from(carry[0])[0]))) carry.unshift(line.pop());
      while (line.length > 1 && line[line.length - 1] === ' ') line.pop();   // so an opening mark before a space is carried too
      while (line.length > 1 && NO_END.has(line[line.length - 1])) carry.unshift(line.pop());
      while (line.length && line[line.length - 1] === ' ') line.pop();
      out.push(line.join(''));
      if (out.length >= maxLines) { rest = true; break; }
      line = carry;
      if (u === ' ') k++;                                                    // the space itself is the break
    }
    if (rest) break;
    out.push(line.join(''));
    if (out.length >= maxLines && p < paras.length - 1) rest = true;
  }
  if (out.length > maxLines) { out.length = maxLines; rest = true; }
  dropSeparators(out);
  if (out.length === maxLines) out[maxLines - 1] = fit(ctx, out[maxLines - 1] + (rest ? '…' : ''), maxW);
  return out;
}

/** A spaced separator ('A ・ B') at a line break is dropped: 'A' / 'B', not 'A ・' / 'B'. */
function dropSeparators(lines) {
  for (let i = 0; i < lines.length; i++) {
    if (i < lines.length - 1) lines[i] = lines[i].replace(/\s+[・·｜|]$/u, '');
    if (i > 0) lines[i] = lines[i].replace(/^\s*[・·｜|]\s+/u, '');
  }
  return lines;
}

// a line may end nicely after these (phrase / clause boundaries)
const GOOD_END = new Set(Array.from('、。，．,.：:；;）)」』】〕！？!?…'));

/**
 * wrap() with lines of similar length (no lone word on the last line of a centred heading, toast or sign). Same
 * number of lines as wrap(ctx, text, maxW, maxLines); breaks are chosen by a small dynamic programme that balances
 * the line widths and prefers phrase boundaries (spaces, after 、。・ and closing brackets) while keeping kinsoku.
 * Falls back to wrap() for single lines, cut-off text and multi-paragraph text.
 */
export function wrapBalanced(ctx, text, maxW, maxLines = 99) {
  const lines = wrap(ctx, text, maxW, maxLines);
  const n = lines.length;
  const str = String(text ?? '');
  if (n < 2 || lines[n - 1].endsWith('…') || str.includes('\n')) return lines;
  const u = wrapUnits(str), m = u.length;
  const pre = [0];
  let acc = '';
  for (let i = 0; i < m; i++) { acc += u[i]; pre.push(ctx.measureText(acc).width); }
  const seg = (i, j) => { while (i < j && u[i] === ' ') i++; while (j > i && u[j - 1] === ' ') j--; return j > i ? pre[j] - pre[i] : 0; };
  // kinsoku on the trimmed line ends: the next line's first non-space unit, this line's last non-space unit
  const canBreak = (k) => {
    let a = k, b = k - 1;
    while (a < m && u[a] === ' ') a++;
    while (b > 0 && u[b] === ' ') b--;
    return a < m && b >= 0 && u[b] !== ' ' && !NO_START.has(Array.from(u[a])[0]) && !NO_END.has(u[b]);
  };
  const good = (k) => u[k - 1] === ' ' || u[k] === ' ' || GOOD_END.has(u[k - 1]) || NO_END.has(u[k]);
  const T = seg(0, m) / n;
  const cost = Array.from({ length: n + 1 }, () => new Float64Array(m + 1).fill(Infinity));
  const from = Array.from({ length: n + 1 }, () => new Int32Array(m + 1));
  cost[0][0] = 0;
  for (let l = 1; l <= n; l++) {
    for (let k = l; k <= m; k++) {
      if (l === n && k !== m) continue;
      if (k < m && !canBreak(k)) continue;
      for (let j = l - 1; j < k; j++) {
        if (cost[l - 1][j] === Infinity) continue;
        const w = seg(j, k);
        if (w <= 0 || w > maxW) continue;
        const d = (w - T) / maxW;
        const c = cost[l - 1][j] + d * d + (k < m && !good(k) ? 0.1 : 0);   // a mid-phrase break ~ 20 % imbalance
        if (c < cost[l][k]) { cost[l][k] = c; from[l][k] = j; }
      }
    }
  }
  if (cost[n][m] === Infinity) return lines;
  const out = [];
  for (let l = n, k = m; l > 0; l--) { const j = from[l][k]; out.unshift(u.slice(j, k).join('').trim()); k = j; }
  for (const ln of out) if (ctx.measureText(ln).width > maxW) return lines;   // kerning safety net
  return dropSeparators(out);
}

/** Letter-spaced text (canvas letterSpacing when available). align: 'left'|'center'|'right'. */
export function spacedText(ctx, text, x, y, spacing, align = 'center', stroke = false) {
  if ('letterSpacing' in ctx) {
    const prev = ctx.letterSpacing;
    ctx.letterSpacing = `${spacing}px`;
    // letterSpacing adds trailing space after the last glyph: compensate for centring
    const w = ctx.measureText(text).width - spacing;
    const x0 = align === 'center' ? x - w / 2 : align === 'right' ? x - w : x;
    const pa = ctx.textAlign; ctx.textAlign = 'left';
    if (stroke) ctx.strokeText(text, x0, y);
    ctx.fillText(text, x0, y);
    ctx.textAlign = pa; ctx.letterSpacing = prev;
    return;
  }
  let w = 0;
  for (const ch of text) w += ctx.measureText(ch).width + spacing;
  w -= spacing;
  let cx = align === 'center' ? x - w / 2 : align === 'right' ? x - w : x;
  const pa = ctx.textAlign; ctx.textAlign = 'left';
  for (const ch of text) { if (stroke) ctx.strokeText(ch, cx, y); ctx.fillText(ch, cx, y); cx += ctx.measureText(ch).width + spacing; }
  ctx.textAlign = pa;
}

// ------------------------------------------------------------------ parchment grain (cached pattern)
let _grain = null;
function grainCanvas() {
  if (_grain) return _grain;
  const c = document.createElement('canvas');
  c.width = c.height = 128;
  const g = c.getContext('2d');
  const img = g.createImageData(128, 128);
  let s = 1234567;
  for (let i = 0; i < img.data.length; i += 4) {
    s = (s * 1103515245 + 12345) & 0x7fffffff;
    const v = (s >> 8) & 255;
    img.data[i] = 255; img.data[i + 1] = 230; img.data[i + 2] = 190;
    img.data[i + 3] = v < 128 ? 0 : (v - 128) * 0.35;
  }
  g.putImageData(img, 0, 0);
  _grain = c;
  return c;
}

/**
 * Panel background: obsidian gradient, ember glow, grain, double gold frame and corner ornaments.
 * opts: { radius, glow (0..1), frame (bool), accent (css colour for the glow) }
 */
export function panelBg(ctx, x, y, w, h, opts = {}) {
  const r = opts.radius ?? 28;
  ctx.save();
  // soft drop glow
  ctx.shadowColor = 'rgba(0,0,0,0.55)';
  ctx.shadowBlur = opts.shadow ?? 18;
  rr(ctx, x, y, w, h, r);
  const g = ctx.createLinearGradient(0, y, 0, y + h);
  g.addColorStop(0, opts.top ?? C.bgTop);
  g.addColorStop(1, opts.bottom ?? C.bgBottom);
  ctx.fillStyle = g;
  ctx.fill();
  ctx.shadowBlur = 0; ctx.shadowColor = 'transparent';
  ctx.clip();
  // ember glow from the top centre
  const glow = opts.glow ?? 1;
  if (glow > 0) {
    const rg = ctx.createRadialGradient(x + w / 2, y - h * 0.1, 10, x + w / 2, y - h * 0.1, Math.max(w, h) * 0.75);
    rg.addColorStop(0, rgba(opts.accent ?? '#ff8a3d', 0.16 * glow));
    rg.addColorStop(1, 'rgba(255,138,61,0)');
    ctx.fillStyle = rg;
    ctx.fillRect(x, y, w, h);
    const bg = ctx.createRadialGradient(x + w * 0.85, y + h * 1.05, 10, x + w * 0.85, y + h * 1.05, Math.max(w, h) * 0.6);
    bg.addColorStop(0, 'rgba(120,80,200,0.10)');
    bg.addColorStop(1, 'rgba(120,80,200,0)');
    ctx.fillStyle = bg;
    ctx.fillRect(x, y, w, h);
  }
  // parchment grain
  ctx.globalAlpha = opts.grain ?? 0.5;
  ctx.fillStyle = ctx.createPattern(grainCanvas(), 'repeat');
  ctx.fillRect(x, y, w, h);
  ctx.globalAlpha = 1;
  ctx.restore();
  if (opts.frame === false) return;
  // frame: outer gold gradient line + inner faint line
  ctx.save();
  const lg = ctx.createLinearGradient(x, y, x + w, y + h);
  lg.addColorStop(0, 'rgba(184,135,63,0.75)');
  lg.addColorStop(0.5, 'rgba(242,196,109,0.95)');
  lg.addColorStop(1, 'rgba(184,135,63,0.75)');
  ctx.strokeStyle = lg;
  ctx.lineWidth = 2.5;
  rr(ctx, x + 1.5, y + 1.5, w - 3, h - 3, r - 1);
  ctx.stroke();
  ctx.strokeStyle = C.lineFaint;
  ctx.lineWidth = 1.2;
  rr(ctx, x + 9, y + 9, w - 18, h - 18, Math.max(4, r - 8));
  ctx.stroke();
  // corner ornaments
  if (opts.ornaments !== false) {
    const k = 22;
    for (const [cx, cy, sx, sy] of [[x + k, y + k, 1, 1], [x + w - k, y + k, -1, 1], [x + k, y + h - k, 1, -1], [x + w - k, y + h - k, -1, -1]]) {
      ctx.fillStyle = C.gold;
      ctx.shadowColor = 'rgba(255,160,70,0.8)'; ctx.shadowBlur = 8;
      diamond(ctx, cx, cy, 5);
      ctx.shadowBlur = 0;
      ctx.strokeStyle = 'rgba(242,196,109,0.6)'; ctx.lineWidth = 1.5;
      ctx.beginPath(); ctx.moveTo(cx + sx * 10, cy); ctx.lineTo(cx + sx * 46, cy); ctx.stroke();
      ctx.beginPath(); ctx.moveTo(cx, cy + sy * 10); ctx.lineTo(cx, cy + sy * 46); ctx.stroke();
    }
  }
  ctx.restore();
}

export function diamond(ctx, cx, cy, s) {
  ctx.beginPath();
  ctx.moveTo(cx, cy - s); ctx.lineTo(cx + s, cy); ctx.lineTo(cx, cy + s); ctx.lineTo(cx - s, cy);
  ctx.closePath(); ctx.fill();
}

/** Horizontal ornamental divider with a centre diamond. */
export function divider(ctx, x, y, w, alpha = 1) {
  ctx.save();
  const g = ctx.createLinearGradient(x, 0, x + w, 0);
  g.addColorStop(0, 'rgba(242,196,109,0)');
  g.addColorStop(0.5, `rgba(242,196,109,${0.7 * alpha})`);
  g.addColorStop(1, 'rgba(242,196,109,0)');
  ctx.strokeStyle = g; ctx.lineWidth = 1.5;
  ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x + w, y); ctx.stroke();
  ctx.fillStyle = `rgba(242,196,109,${alpha})`;
  ctx.shadowColor = 'rgba(255,150,60,0.9)'; ctx.shadowBlur = 10;
  diamond(ctx, x + w / 2, y, 6);
  ctx.restore();
}

/**
 * Glyph orb: dark disc tinted by the colour, thin coloured rim, glowing kanji.
 * opts: { dim (0..1 desaturate), ring (bool), fontScale, rim }
 */
export function glyphOrb(ctx, cx, cy, r, glyph, color = '#f2c46d', opts = {}) {
  ctx.save();
  const dim = opts.dim ?? 0;
  const rg = ctx.createRadialGradient(cx, cy - r * 0.35, r * 0.1, cx, cy, r);
  rg.addColorStop(0, rgba(shade(color, -0.35), 0.75 * (1 - dim * 0.5)));
  rg.addColorStop(1, 'rgba(10,7,14,0.92)');
  ctx.fillStyle = rg;
  ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.fill();
  if (opts.ring !== false) {
    ctx.strokeStyle = rgba(color, 0.85 * (1 - dim * 0.6));
    ctx.lineWidth = opts.rim ?? Math.max(1.5, r * 0.06);
    ctx.shadowColor = rgba(color, 0.9); ctx.shadowBlur = r * 0.35;
    ctx.beginPath(); ctx.arc(cx, cy, r - ctx.lineWidth * 0.5, 0, Math.PI * 2); ctx.stroke();
  }
  ctx.shadowColor = rgba(color, 1); ctx.shadowBlur = r * 0.45;
  ctx.fillStyle = dim > 0 ? shade(color, -0.45 * dim) : shade(color, 0.25);
  ctx.font = font(Math.round(r * (opts.fontScale ?? 1.12)), '900');
  ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
  ctx.fillText(glyph || '？', cx, cy + r * 0.05);
  ctx.shadowBlur = 0;
  ctx.restore();
}

/** Rarity stars. Returns the drawn width. */
export function stars(ctx, x, y, n, size, color, total = 5, align = 'left') {
  ctx.save();
  const step = size * 1.08;
  const w = step * total;
  let x0 = align === 'center' ? x - w / 2 : align === 'right' ? x - w : x;
  for (let i = 0; i < total; i++) {
    star(ctx, x0 + step * i + size / 2, y, size / 2, i < n ? color : 'rgba(255,255,255,0.14)', i < n);
  }
  ctx.restore();
  return w;
}

function star(ctx, cx, cy, r, color, glow) {
  ctx.beginPath();
  for (let i = 0; i < 10; i++) {
    const a = -Math.PI / 2 + i * Math.PI / 5;
    const rr2 = i % 2 === 0 ? r : r * 0.45;
    const px = cx + Math.cos(a) * rr2, py = cy + Math.sin(a) * rr2;
    if (i === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
  }
  ctx.closePath();
  ctx.fillStyle = color;
  if (glow) { ctx.shadowColor = color; ctx.shadowBlur = r * 0.8; }
  ctx.fill();
  ctx.shadowBlur = 0;
}

/** Horizontal resource bar with gradient fill, gloss and tick marks. */
export function bar(ctx, x, y, w, h, frac, colors, opts = {}) {
  frac = Math.max(0, Math.min(1, frac || 0));
  ctx.save();
  rr(ctx, x, y, w, h, h / 2);
  ctx.fillStyle = 'rgba(0,0,0,0.55)';
  ctx.fill();
  ctx.strokeStyle = 'rgba(242,196,109,0.35)'; ctx.lineWidth = 1.5;
  ctx.stroke();
  if (frac > 0.002) {
    const fw = Math.max(h, w * frac);
    ctx.save();
    rr(ctx, x + 2, y + 2, fw - 4, h - 4, (h - 4) / 2);
    ctx.clip();
    const g = ctx.createLinearGradient(x, 0, x + w, 0);
    g.addColorStop(0, colors[0]); g.addColorStop(1, colors[1]);
    ctx.fillStyle = g;
    ctx.fillRect(x, y, fw, h);
    const gl = ctx.createLinearGradient(0, y, 0, y + h);
    gl.addColorStop(0, 'rgba(255,255,255,0.45)'); gl.addColorStop(0.5, 'rgba(255,255,255,0.05)'); gl.addColorStop(1, 'rgba(0,0,0,0.2)');
    ctx.fillStyle = gl;
    ctx.fillRect(x, y, fw, h);
    ctx.restore();
    if (opts.glow) {
      ctx.shadowColor = colors[1]; ctx.shadowBlur = 14;
      ctx.strokeStyle = rgba(colors[1], 0.9); ctx.lineWidth = 2;
      rr(ctx, x + 1, y + 1, w - 2, h - 2, (h - 2) / 2); ctx.stroke();
      ctx.shadowBlur = 0;
    }
  }
  // ticks every 25 %
  ctx.strokeStyle = 'rgba(0,0,0,0.35)'; ctx.lineWidth = 1.5;
  for (let i = 1; i < 4; i++) { const tx = x + w * i / 4; ctx.beginPath(); ctx.moveTo(tx, y + 3); ctx.lineTo(tx, y + h - 3); ctx.stroke(); }
  ctx.restore();
}

/** Gold-gradient glowing title text. */
export function goldText(ctx, text, x, y, size, opts = {}) {
  ctx.save();
  ctx.font = font(size, opts.weight ?? '700', opts.family ?? FONT_SERIF);
  ctx.textAlign = opts.align ?? 'center';
  ctx.textBaseline = 'alphabetic';
  const g = ctx.createLinearGradient(0, y - size, 0, y + size * 0.15);
  g.addColorStop(0, '#fff3cf');
  g.addColorStop(0.45, '#f2c46d');
  g.addColorStop(1, '#b8752e');
  ctx.shadowColor = opts.glowColor ?? 'rgba(255,130,50,0.75)';
  ctx.shadowBlur = opts.glow ?? size * 0.35;
  ctx.fillStyle = g;
  if (opts.spacing) spacedText(ctx, text, x, y, opts.spacing, ctx.textAlign);
  else ctx.fillText(text, x, y);
  ctx.shadowBlur = 0;
  ctx.restore();
}
