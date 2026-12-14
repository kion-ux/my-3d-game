// World-space canvas panels.
//  - CanvasPlane: a CanvasTexture on a unit plane, drawn in LOGICAL pixels (x devicePixelRatio for crispness),
//    with a "used area" crop (texture repeat/offset) so one fixed-size canvas can show screens of any size,
//    plus a pop/fade open-close animation. Redraw only when content changes (each redraw re-uploads the texture).
//  - Panel: CanvasPlane + a small declarative widget layer. A screen is described by a plain "spec" object
//    (see Menus.js); Panel lays it out, draws it and records hit regions (buttons, toggles, sliders, cards...).
//    Hover/press highlights are separate glow meshes (Pointer.js) so hovering never re-uploads the texture.
//    The same spec is rendered to DOM in flat mode by FlatUI.js.
import * as THREE from 'three';
import { C, font, rr, rgba, fit, wrap, wrapBalanced, panelBg, divider, glyphOrb, stars, goldText, spacedText, FONT_SERIF } from './draw.js';
import { RARITY } from './strings.js';

const PLANE = new THREE.PlaneGeometry(1, 1);
const clampN = (v, a, b) => (v < a ? a : v > b ? b : v);
const _inv = new THREE.Matrix4();
const _o = new THREE.Vector3();
const _d = new THREE.Vector3();

export class CanvasPlane {
  /**
   * @param {THREE.WebGLRenderer} renderer
   * @param {{w:number,h:number,mpp:number,dpr?:number,mipmaps?:boolean,renderOrder?:number,depthTest?:boolean,name?:string}} o
   *   w/h = logical canvas size (px), mpp = metres per logical px.
   */
  constructor(renderer, o) {
    this.W = o.w; this.H = o.h; this.mpp = o.mpp; this.dpr = o.dpr ?? 1;
    const c = this.canvas = document.createElement('canvas');
    c.width = Math.round(o.w * this.dpr); c.height = Math.round(o.h * this.dpr);
    this.ctx = c.getContext('2d');
    const tex = this.tex = new THREE.CanvasTexture(c);
    tex.colorSpace = THREE.SRGBColorSpace;
    tex.anisotropy = Math.min(8, renderer?.capabilities?.getMaxAnisotropy?.() || 1);
    if (o.mipmaps === false) { tex.generateMipmaps = false; tex.minFilter = THREE.LinearFilter; }
    this.material = new THREE.MeshBasicMaterial({ map: tex, transparent: true, toneMapped: false, fog: false, depthWrite: false, depthTest: o.depthTest ?? true });
    this.mesh = new THREE.Mesh(PLANE, this.material);
    this.mesh.renderOrder = o.renderOrder ?? 20;
    this.mesh.frustumCulled = false;
    this.group = new THREE.Group();
    this.group.name = o.name || 'ui-plane';
    this.group.add(this.mesh);
    this.usedW = o.w; this.usedH = o.h;
    this.opacity = 1;           // base opacity (multiplied by the open animation)
    this.anim = 1;              // 0 = closed .. 1 = open
    this.animTarget = 1;
    this.popScale = 0.9;
    this.version = 0;
  }

  /** Start drawing: clears the canvas and sets the logical-pixel transform. */
  begin(usedW = this.W, usedH = this.H) {
    this.usedW = Math.min(this.W, Math.ceil(usedW));
    this.usedH = Math.min(this.H, Math.ceil(usedH));
    const ctx = this.ctx;
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.clearRect(0, 0, this.canvas.width, this.canvas.height);
    ctx.setTransform(this.dpr, 0, 0, this.dpr, 0, 0);
    return ctx;
  }

  /** Finish drawing: upload and crop the texture to the used area, size the mesh. */
  end() {
    const t = this.tex;
    t.repeat.set(this.usedW / this.W, this.usedH / this.H);
    t.offset.set(0, 1 - this.usedH / this.H);
    t.needsUpdate = true;
    this.mesh.scale.set(this.usedW * this.mpp, this.usedH * this.mpp, 1);
    this.version++;
  }

  get widthM() { return this.usedW * this.mpp; }
  get heightM() { return this.usedH * this.mpp; }

  show(instant = false) { this.animTarget = 1; this.group.visible = true; if (instant) this.anim = 1; }
  hide(instant = false) { this.animTarget = 0; if (instant) { this.anim = 0; this.group.visible = false; } }
  get shown() { return this.animTarget > 0; }

  /** Advance the open/close animation (call every frame while visible). */
  tick(dt) {
    if (!this.group.visible) return;
    const speed = this.animTarget > this.anim ? 6.5 : 9;
    this.anim += Math.sign(this.animTarget - this.anim) * Math.min(Math.abs(this.animTarget - this.anim), dt * speed);
    const e = this.animTarget > 0 ? 1 - Math.pow(1 - this.anim, 3) : this.anim;   // ease-out on open
    this.material.opacity = this.opacity * e;
    const s = this.popScale + (1 - this.popScale) * e;
    this.group.scale.setScalar(s);
    if (this.anim <= 0 && this.animTarget <= 0) this.group.visible = false;
    if (this.raycastable) this.updatePlacement();   // scale changed: refresh the cached inverse for hit tests
  }

  /** Refresh the cached inverse world matrix (after moving the group). */
  updatePlacement() {
    this.group.updateMatrixWorld(true);
    this._invDirty = true;
  }

  /**
   * Ray vs panel plane. Returns false or fills out { distance, lx, ly (m, panel local), px, py (logical px), point }.
   * Zero allocations. Only the visible used area counts.
   */
  intersect(origin, dir, out) {
    if (!this.group.visible || this.animTarget <= 0) return false;
    if (this._invDirty !== false) { this._inv = this._inv || new THREE.Matrix4(); this._inv.copy(this.group.matrixWorld).invert(); this._invDirty = false; }
    _inv.copy(this._inv);
    _o.copy(origin).applyMatrix4(_inv);
    _d.copy(dir).transformDirection(_inv);
    // transformDirection normalises: rescale distance with the group scale
    if (Math.abs(_d.z) < 1e-5) return false;
    const t = -_o.z / _d.z;
    if (t <= 0) return false;
    const lx = _o.x + _d.x * t, ly = _o.y + _d.y * t;
    const hw = this.widthM / 2, hh = this.heightM / 2;
    if (lx < -hw || lx > hw || ly < -hh || ly > hh) return false;
    out.lx = lx; out.ly = ly;
    out.px = (lx + hw) / this.mpp; out.py = (hh - ly) / this.mpp;
    out.point = out.point || new THREE.Vector3();
    out.point.set(lx, ly, 0).applyMatrix4(this.group.matrixWorld);
    out.distance = out.point.distanceTo(origin);
    return true;
  }

  /** Logical px -> panel-local metres (centre of the used area = origin). */
  localX(px) { return (px - this.usedW / 2) * this.mpp; }
  localY(py) { return (this.usedH / 2 - py) * this.mpp; }
}

// =====================================================================================================
// Widget layer
// =====================================================================================================
const PAD = 44;          // outer padding (logical px)
const GAP = 16;          // vertical gap between items

export class Panel extends CanvasPlane {
  constructor(ui, o) {
    super(ui.game.renderer, o);
    this.ui = ui;
    this.regions = [];
    this.spec = null;
  }

  /** Lay out and draw a spec. Records hit regions. */
  render(spec) {
    this.spec = spec;
    const W = Math.min(this.W, spec.width || 1024);
    const ctx = this.ctx;
    this.regions.length = 0;
    // measure
    const inner = W - PAD * 2;
    let h = PAD;
    h += this._headerH(spec, inner);
    h += this._itemsH(spec.items || [], inner);
    if (spec.footer && spec.footer.length) h += 14 + 78;
    h += PAD - GAP + 8;
    const H = Math.min(this.H, Math.ceil(h));
    this.begin(W, H);
    panelBg(ctx, 2, 2, W - 4, H - 4, { radius: 30, accent: spec.accent });
    let y = PAD;
    y = this._drawHeader(spec, PAD, y, inner);
    y = this._drawItems(spec.items || [], PAD, y, inner);
    if (spec.footer && spec.footer.length) {
      y += 14 - GAP;
      this._drawItem({ type: 'row', items: spec.footer }, PAD, y, inner, 78);
    }
    this.end();
  }

  /** Topmost region at logical pixel (px, py), or null. */
  hit(px, py) {
    for (let i = this.regions.length - 1; i >= 0; i--) {
      const r = this.regions[i];
      if (px >= r.x && px <= r.x + r.w && py >= r.y && py <= r.y + r.h) return r.disabled ? null : r;
    }
    return null;
  }

  _region(x, y, w, h, r, onClick, extra) {
    const reg = { x, y, w, h, r, onClick, drag: false, disabled: false, key: '' };
    if (extra) Object.assign(reg, extra);
    this.regions.push(reg);
    return reg;
  }

  // ------------------------------------------------------------------ header
  _headerH(spec, w) {
    if (spec.hero) return 250;
    if (!spec.title) return 0;
    return spec.subtitle ? 128 : 96;
  }

  _drawHeader(spec, x, y, w) {
    const ctx = this.ctx;
    if (spec.hero) {
      goldText(ctx, spec.title, x + w / 2, y + 96, 92, { spacing: 12, family: FONT_SERIF });
      ctx.fillStyle = C.ink;
      ctx.font = font(36, '700');
      ctx.textAlign = 'center'; ctx.textBaseline = 'alphabetic';
      ctx.shadowColor = 'rgba(255,140,60,0.5)'; ctx.shadowBlur = 12;
      spacedText(ctx, spec.subtitle || '', x + w / 2, y + 152, 10);
      ctx.shadowBlur = 0;
      if (spec.tagline) { ctx.fillStyle = C.inkDim; ctx.font = font(24, '500'); spacedText(ctx, spec.tagline, x + w / 2, y + 192, 4); }
      divider(ctx, x + 40, y + 222, w - 80);
      return y + 250;
    }
    if (!spec.title) return y;
    ctx.textBaseline = 'alphabetic';
    goldText(ctx, spec.title, x + w / 2, y + 52, 46, { family: undefined, weight: '800', glow: 14, spacing: 4 });
    if (spec.badge) {
      // keep the badge clear of the centred title: shrink (down to 17 px), then cut with '…'
      ctx.font = font(46, '800');
      const room = w / 2 - (ctx.measureText(spec.title).width + spec.title.length * 4) / 2 - 24;
      let bs = 24; ctx.font = font(bs, '700');
      while (bs > 17 && ctx.measureText(spec.badge).width > room) { bs -= 1; ctx.font = font(bs, '700'); }
      ctx.textAlign = 'right'; ctx.fillStyle = C.inkDim;
      ctx.fillText(fit(ctx, spec.badge, room), x + w - 8, y + 46);
    }
    if (spec.badgeLeft) {
      ctx.font = font(24, '700'); ctx.textAlign = 'left'; ctx.fillStyle = C.inkDim;
      ctx.fillText(spec.badgeLeft, x + 8, y + 46);
    }
    if (spec.subtitle) {
      ctx.font = font(26, '500'); ctx.textAlign = 'center'; ctx.fillStyle = C.inkDim;
      ctx.fillText(fit(ctx, spec.subtitle, w - 40), x + w / 2, y + 92);
    }
    divider(ctx, x + 20, y + (spec.subtitle ? 114 : 80), w - 40, 0.8);
    return y + (spec.subtitle ? 128 : 96);
  }

  // ------------------------------------------------------------------ item stacks
  _itemsH(items, w) {
    let h = 0;
    for (const it of items) { if (!it) continue; h += this._itemH(it, w) + GAP; }
    return h;
  }

  _drawItems(items, x, y, w) {
    for (const it of items) {
      if (!it) continue;
      const h = this._itemH(it, w);
      this._drawItem(it, x, y, w, h);
      y += h + GAP;
    }
    return y;
  }

  _itemH(it, w) {
    switch (it.type) {
      case 'button': return it.h ?? (it.sub ? 104 : 78);
      case 'row': { let m = 0; for (const c of it.items) if (c) m = Math.max(m, this._itemH(c, w / it.items.length)); return it.h ?? m; }
      case 'grid': { const rows = Math.ceil(it.items.length / it.cols); return rows * (it.cellH ?? 78) + (rows - 1) * (it.gap ?? 14); }
      case 'toggle': case 'segment': return it.h ?? 72;
      case 'tabs': return 70;
      case 'slider': return 76;
      case 'label': {
        const size = it.size ?? 28;
        this.ctx.font = font(size, it.bold ? '700' : '500');
        const lines = wrap(this.ctx, it.text, w - (it.box ? 48 : 0), it.maxLines ?? 6);
        return Math.ceil(lines.length * size * 1.45 + (it.box ? 28 : 0));
      }
      case 'table': return it.rows.length * (it.rowH ?? 54);
      case 'code': return 150;
      case 'keypad': return 4 * 78 + 3 * 10 + 10 + 78;
      case 'chips': return this._chipsLayout(it, w, null);
      case 'cards': return it.rows * (it.cardH ?? 176) + (it.rows - 1) * 14;
      case 'pager': return 62;
      case 'detail': return it.h ?? 330;
      case 'slots': return 132;
      case 'spells': return it.list.length * 92;
      case 'split': {
        const lw = (w - (it.gap ?? 28)) * (it.ratio ?? 0.6), rw = w - (it.gap ?? 28) - lw;
        return Math.max(this._itemsH(it.left, lw) - GAP, this._itemsH(it.right, rw) - GAP);
      }
      case 'players': return Math.max(1, it.list.length) * 56;
      case 'gap': return it.h ?? 8;
      case 'divider': return 18;
      default: return 0;
    }
  }

  _drawItem(it, x, y, w, h) {
    const ctx = this.ctx;
    ctx.save();
    ctx.textBaseline = 'middle';
    switch (it.type) {
      case 'button': this._button(it, x, y, w, h); break;
      case 'row': {
        const n = it.items.length, gap = it.gap ?? 16;
        let total = 0; for (const c of it.items) total += (c && c.flex) || 1;
        let cx = x;
        for (const c of it.items) {
          const cw = (w - gap * (n - 1)) * (((c && c.flex) || 1) / total);
          if (c) this._drawItem(c, cx, y, cw, h);
          cx += cw + gap;
        }
        break;
      }
      case 'grid': {
        const cols = it.cols, gap = it.gap ?? 14, ch = it.cellH ?? 78;
        const cw = (w - gap * (cols - 1)) / cols;
        it.items.forEach((c, i) => { if (c) this._drawItem(c, x + (i % cols) * (cw + gap), y + Math.floor(i / cols) * (ch + gap), cw, ch); });
        break;
      }
      case 'toggle': this._toggle(it, x, y, w, h); break;
      case 'segment': this._segment(it, x, y, w, h); break;
      case 'tabs': this._tabs(it, x, y, w, h); break;
      case 'slider': this._slider(it, x, y, w, h); break;
      case 'label': this._label(it, x, y, w, h); break;
      case 'table': this._table(it, x, y, w); break;
      case 'code': this._code(it, x, y, w, h); break;
      case 'keypad': this._keypad(it, x, y, w); break;
      case 'chips': this._chipsLayout(it, w, { x, y }); break;
      case 'cards': this._cards(it, x, y, w); break;
      case 'pager': this._pager(it, x, y, w, h); break;
      case 'detail': this._detail(it, x, y, w, h); break;
      case 'slots': this._slots(it, x, y, w, h); break;
      case 'spells': this._spells(it, x, y, w); break;
      case 'split': {
        const gap = it.gap ?? 28;
        const lw = (w - gap) * (it.ratio ?? 0.6), rw = w - gap - lw;
        ctx.restore(); ctx.save();
        this._drawItems(it.left, x, y, lw);
        this._drawItems(it.right, x + lw + gap, y, rw);
        if (it.rule !== false) {
          const g = ctx.createLinearGradient(0, y, 0, y + h);
          g.addColorStop(0, 'rgba(242,196,109,0)'); g.addColorStop(0.5, 'rgba(242,196,109,0.35)'); g.addColorStop(1, 'rgba(242,196,109,0)');
          ctx.strokeStyle = g; ctx.lineWidth = 1.5;
          ctx.beginPath(); ctx.moveTo(x + lw + gap / 2, y); ctx.lineTo(x + lw + gap / 2, y + h); ctx.stroke();
        }
        break;
      }
      case 'players': this._players(it, x, y, w); break;
      case 'divider': divider(ctx, x + 30, y + 9, w - 60, 0.6); break;
      default: break;
    }
    ctx.restore();
  }

  // ------------------------------------------------------------------ widgets
  _button(it, x, y, w, h) {
    const ctx = this.ctx, r = it.radius ?? 16;
    const disabled = !!it.disabled;
    ctx.globalAlpha = disabled ? 0.4 : 1;
    const style = it.style || 'normal';
    rr(ctx, x, y, w, h, r);
    let g;
    if (style === 'primary') {
      g = ctx.createLinearGradient(x, 0, x + w, 0);
      g.addColorStop(0, 'rgba(255,138,61,0.30)'); g.addColorStop(0.55, 'rgba(255,138,61,0.08)'); g.addColorStop(1, 'rgba(255,255,255,0.03)');
    } else if (style === 'accent') {
      g = ctx.createLinearGradient(0, y, 0, y + h);
      g.addColorStop(0, '#ffb35a'); g.addColorStop(1, '#d9681f');
    } else if (style === 'danger') {
      g = ctx.createLinearGradient(0, y, 0, y + h);
      g.addColorStop(0, 'rgba(255,80,70,0.28)'); g.addColorStop(1, 'rgba(120,20,20,0.25)');
    } else if (style === 'ghost') {
      g = 'rgba(255,255,255,0.02)';
    } else {
      g = ctx.createLinearGradient(0, y, 0, y + h);
      g.addColorStop(0, 'rgba(255,255,255,0.085)'); g.addColorStop(1, 'rgba(255,255,255,0.025)');
    }
    ctx.fillStyle = g; ctx.fill();
    ctx.lineWidth = style === 'accent' ? 2 : 1.6;
    ctx.strokeStyle = style === 'accent' ? '#ffe2a6' : it.selected ? C.gold : style === 'primary' ? 'rgba(242,196,109,0.6)' : C.line;
    ctx.stroke();
    if (it.selected) { ctx.shadowColor = 'rgba(255,170,80,0.9)'; ctx.shadowBlur = 14; ctx.stroke(); ctx.shadowBlur = 0; }
    // inner top highlight
    ctx.strokeStyle = 'rgba(255,255,255,0.07)'; ctx.lineWidth = 1;
    ctx.beginPath(); ctx.moveTo(x + r, y + 2); ctx.lineTo(x + w - r, y + 2); ctx.stroke();
    let tx = x + w / 2, align = 'center';
    if (it.glyph) {
      const orbR = Math.min(h * 0.34, 36);
      glyphOrb(ctx, x + 22 + orbR, y + h / 2, orbR, it.glyph, it.glyphColor || C.gold, { fontScale: 1.0 });
      tx = x + 22 + orbR * 2 + 22; align = 'left';
    }
    if (it.align === 'left' && !it.glyph) { tx = x + 26; align = 'left'; }
    const maxW = align === 'left' ? x + w - tx - 20 : w - 28;
    ctx.textAlign = align;
    ctx.fillStyle = style === 'accent' ? '#24140a' : C.ink;
    const size = it.size ?? (it.sub ? 36 : 32);
    ctx.font = font(size, '700');
    if (it.sub) {
      ctx.fillText(fit(ctx, it.label, maxW), tx, y + h * 0.38);
      ctx.font = font(23, '500'); ctx.fillStyle = style === 'accent' ? '#3a2410' : C.inkDim;
      ctx.fillText(fit(ctx, it.sub, maxW), tx, y + h * 0.72);
    } else {
      ctx.fillText(fit(ctx, it.label, maxW), tx, y + h / 2 + 1);
    }
    if (it.hint) {
      ctx.textAlign = 'right'; ctx.font = font(22, '600'); ctx.fillStyle = C.inkFaint;
      ctx.fillText(it.hint, x + w - 18, y + h / 2);
    }
    ctx.globalAlpha = 1;
    if (!disabled && (it.action || it.onClick)) this._region(x, y, w, h, r, () => (it.action || it.onClick)(), { key: it.id || it.label });
  }

  _rowLabel(it, x, y, w, h) {
    const ctx = this.ctx;
    ctx.textAlign = 'left'; ctx.fillStyle = C.ink; ctx.font = font(30, '700');
    ctx.fillText(fit(ctx, it.label, w), x + 6, y + h / 2);
    if (it.note) { ctx.font = font(20, '500'); ctx.fillStyle = C.inkFaint; ctx.fillText(it.note, x + 6, y + h / 2 + 26); }
  }

  _toggle(it, x, y, w, h) {
    const ctx = this.ctx;
    this._rowLine(x, y, w, h);
    this._rowLabel(it, x, y, w * 0.6, h);
    const pw = 132, ph = 50, px = x + w - pw - 6, py = y + (h - ph) / 2;
    rr(ctx, px, py, pw, ph, ph / 2);
    if (it.value) {
      const g = ctx.createLinearGradient(px, 0, px + pw, 0);
      g.addColorStop(0, '#d9681f'); g.addColorStop(1, '#ffb35a');
      ctx.fillStyle = g; ctx.fill();
      ctx.shadowColor = 'rgba(255,150,60,0.8)'; ctx.shadowBlur = 12;
      ctx.strokeStyle = '#ffe2a6'; ctx.lineWidth = 1.5; ctx.stroke(); ctx.shadowBlur = 0;
    } else {
      ctx.fillStyle = 'rgba(0,0,0,0.45)'; ctx.fill();
      ctx.strokeStyle = C.line; ctx.lineWidth = 1.5; ctx.stroke();
    }
    const kx = it.value ? px + pw - ph / 2 : px + ph / 2;
    ctx.beginPath(); ctx.arc(kx, py + ph / 2, ph / 2 - 6, 0, Math.PI * 2);
    ctx.fillStyle = it.value ? '#fff6e0' : '#8c7f6a'; ctx.fill();
    ctx.font = font(22, '800'); ctx.textAlign = 'center';
    ctx.fillStyle = it.value ? '#2a1606' : C.inkDim;
    ctx.fillText(it.value ? 'ON' : 'OFF', it.value ? px + (pw - ph) / 2 + 4 : px + ph + (pw - ph) / 2 - 4, py + ph / 2 + 1);
    this._region(px - 8, y + 4, pw + 16, h - 8, ph / 2, () => it.onChange(!it.value), { key: it.label });
  }

  _rowLine(x, y, w, h) {
    const ctx = this.ctx;
    rr(ctx, x, y, w, h, 14);
    ctx.fillStyle = 'rgba(255,255,255,0.03)'; ctx.fill();
  }

  /** Natural width of each option label (selected weight, the widest case) plus padding. */
  _segNatural(it, tabs) {
    const ctx = this.ctx;
    return it.options.map((o) => { ctx.font = font(o.size ?? (tabs ? 30 : 27), '800'); return Math.ceil(ctx.measureText(o.label).width) + 36; });
  }

  /**
   * Option widths for a segment of total width w: equal when every label fits, otherwise long labels get the room
   * they need (short ones keep at least 96 px) so nothing is cut to '…' while space is available.
   */
  _segWidths(it, w, tabs) {
    const n = it.options.length, eq = w / n, nat = this._segNatural(it, tabs);
    if (nat.every((v) => v <= eq)) return nat.map(() => eq);
    const minW = Math.min(eq, 96);
    const base = nat.map((v) => Math.max(v, minW));
    const sum = base.reduce((a, b) => a + b, 0);
    if (sum <= w) { const extra = (w - sum) / n; return base.map((v) => v + extra); }
    return base.map((v) => v * (w / sum));
  }

  _segOptions(it, x, y, w, h, tabs) {
    const ctx = this.ctx;
    rr(ctx, x, y, w, h, tabs ? 14 : h / 2);
    ctx.fillStyle = 'rgba(0,0,0,0.42)'; ctx.fill();
    ctx.strokeStyle = C.line; ctx.lineWidth = 1.5; ctx.stroke();
    const widths = this._segWidths(it, w, tabs);
    let ox = x;
    it.options.forEach((o, i) => {
      const ow = widths[i], sel = o.value === it.value;
      if (i > 0) ox += widths[i - 1];
      if (sel) {
        rr(ctx, ox + 4, y + 4, ow - 8, h - 8, tabs ? 11 : (h - 8) / 2);
        const g = ctx.createLinearGradient(0, y, 0, y + h);
        g.addColorStop(0, '#ffc66e'); g.addColorStop(1, '#e07a2a');
        ctx.fillStyle = g;
        ctx.shadowColor = 'rgba(255,150,60,0.7)'; ctx.shadowBlur = 10;
        ctx.fill(); ctx.shadowBlur = 0;
      } else if (i > 0 && it.options[i - 1].value !== it.value) {
        ctx.strokeStyle = 'rgba(242,196,109,0.16)'; ctx.lineWidth = 1;
        ctx.beginPath(); ctx.moveTo(ox, y + 12); ctx.lineTo(ox, y + h - 12); ctx.stroke();
      }
      ctx.textAlign = 'center';
      ctx.font = font(o.size ?? (tabs ? 30 : 27), sel ? '800' : '600');
      ctx.fillStyle = sel ? '#24140a' : C.ink;
      ctx.fillText(fit(ctx, o.label, ow - 14), ox + ow / 2, y + h / 2 + 1);
      if (!sel || it.reclick) this._region(ox + 2, y + 2, ow - 4, h - 4, tabs ? 11 : (h - 4) / 2, () => it.onChange(o.value), { key: `${it.label || 'seg'}:${o.label}` });
    });
  }

  _segment(it, x, y, w, h) {
    if (it.label) {
      this._rowLine(x, y, w, h);
      // the row label keeps what it needs; the options may widen into the rest when a label is long
      const ctx = this.ctx;
      ctx.font = font(30, '700');
      const lw = Math.min(w * 0.4, ctx.measureText(it.label).width + 36);
      const need = this._segNatural(it, false).reduce((a, v) => a + Math.max(v, 96), 0);
      const sw = Math.min(w - lw - 12, Math.max(Math.min(w * 0.58, it.options.length * 150), need));
      this._rowLabel(it, x, y, w - sw - 24, h);
      this._segOptions(it, x + w - sw - 6, y + 8, sw, h - 16, false);
    } else this._segOptions(it, x, y, w, h, false);
  }

  _tabs(it, x, y, w, h) { this._segOptions(it, x, y, w, h, true); }

  _slider(it, x, y, w, h) {
    const ctx = this.ctx;
    this._rowLine(x, y, w, h);
    this._rowLabel(it, x, y, w * 0.35, h);
    const tx = x + w * 0.38, tw = w * 0.46, ty = y + h / 2;
    const v = Math.max(0, Math.min(1, it.value));
    rr(ctx, tx, ty - 6, tw, 12, 6);
    ctx.fillStyle = 'rgba(0,0,0,0.5)'; ctx.fill();
    ctx.strokeStyle = C.lineFaint; ctx.lineWidth = 1; ctx.stroke();
    rr(ctx, tx, ty - 6, Math.max(12, tw * v), 12, 6);
    const g = ctx.createLinearGradient(tx, 0, tx + tw, 0);
    g.addColorStop(0, '#d9581f'); g.addColorStop(1, '#ffd27a');
    ctx.fillStyle = g; ctx.fill();
    ctx.beginPath(); ctx.arc(tx + tw * v, ty, 17, 0, Math.PI * 2);
    ctx.fillStyle = '#fff3d6'; ctx.shadowColor = 'rgba(255,160,70,0.9)'; ctx.shadowBlur = 14; ctx.fill(); ctx.shadowBlur = 0;
    ctx.strokeStyle = C.goldDeep; ctx.lineWidth = 3; ctx.stroke();
    ctx.textAlign = 'right'; ctx.font = font(28, '700'); ctx.fillStyle = C.gold;
    ctx.fillText(it.format ? it.format(v) : `${Math.round(v * 100)}%`, x + w - 14, ty + 1);
    this._region(tx - 20, y + 4, tw + 40, h - 8, 12, (fx) => {
      const px = tx - 20 + fx * (tw + 40);
      it.onChange(Math.max(0, Math.min(1, (px - tx) / tw)));
    }, { drag: true, key: it.label });
  }

  _label(it, x, y, w, h) {
    const ctx = this.ctx, size = it.size ?? 28;
    if (it.box) {
      rr(ctx, x, y, w, h, 14);
      ctx.fillStyle = it.boxColor ?? 'rgba(255,255,255,0.04)'; ctx.fill();
      ctx.strokeStyle = C.lineFaint; ctx.lineWidth = 1; ctx.stroke();
    }
    ctx.font = font(size, it.bold ? '700' : '500');
    ctx.fillStyle = it.color ?? C.inkDim;
    ctx.textAlign = it.align ?? 'left';
    ctx.textBaseline = 'middle';
    const inset = it.box ? 24 : 0;
    // centred multi-line labels get lines of similar length (no lone word on the last line)
    const lines = (ctx.textAlign === 'center' ? wrapBalanced : wrap)(ctx, it.text, w - inset * 2, it.maxLines ?? 6);
    const ax = ctx.textAlign === 'center' ? x + w / 2 : ctx.textAlign === 'right' ? x + w - inset : x + inset;
    lines.forEach((ln, i) => ctx.fillText(ln, ax, y + (it.box ? 14 : 0) + size * 1.45 * (i + 0.5)));
  }

  _table(it, x, y, w) {
    const ctx = this.ctx, rh = it.rowH ?? 54, split = it.split ?? 0.42;
    it.rows.forEach((row, i) => {
      const ry = y + i * rh;
      if (i % 2 === 0) { rr(ctx, x, ry + 2, w, rh - 4, 10); ctx.fillStyle = 'rgba(255,255,255,0.035)'; ctx.fill(); }
      ctx.textAlign = 'left';
      ctx.font = font(26, '800'); ctx.fillStyle = C.gold;
      ctx.fillText(fit(ctx, row[0], w * split - 30), x + 18, ry + rh / 2);
      ctx.font = font(26, '500'); ctx.fillStyle = C.ink;
      ctx.fillText(fit(ctx, row[1], w * (1 - split) - 20), x + w * split, ry + rh / 2);
    });
  }

  _code(it, x, y, w, h) {
    const ctx = this.ctx;
    rr(ctx, x + w * 0.12, y, w * 0.76, h, 22);
    ctx.fillStyle = 'rgba(0,0,0,0.5)'; ctx.fill();
    ctx.strokeStyle = C.gold; ctx.lineWidth = 2; ctx.shadowColor = 'rgba(255,160,70,0.8)'; ctx.shadowBlur = 16; ctx.stroke(); ctx.shadowBlur = 0;
    // caption on top, then one cell per character with its own underline (the next empty cell is lit)
    const capH = it.caption ? 34 : 0;
    if (it.caption) { ctx.font = font(22, '600'); ctx.fillStyle = C.inkDim; ctx.textAlign = 'center'; ctx.fillText(it.caption, x + w / 2, y + 24); }
    const chars = Array.from(it.text || '------');
    const n = Math.max(6, chars.length), cw = Math.min(92, (w * 0.76 - 60) / n), x0 = x + w / 2 - (cw * n) / 2;
    const ty = y + capH + (h - capH - 22) / 2 + 2, uy = y + h - 24;
    const blank = (ch) => !ch || ch === '_' || ch === '-' || ch === '·';
    const next = chars.includes('·') ? -1 : it.placeholder ? 0 : chars.findIndex(blank);   // '······' = waiting for a code, not input
    ctx.font = font(84, '800', '"DejaVu Sans Mono","Menlo","Consolas",monospace');
    ctx.textAlign = 'center';
    for (let i = 0; i < n; i++) {
      const ch = chars[i], cx = x0 + cw * (i + 0.5), empty = it.placeholder || blank(ch);
      ctx.fillStyle = i === next ? C.gold : empty ? 'rgba(244,236,220,0.22)' : 'rgba(242,196,109,0.7)';
      if (i === next) { ctx.shadowColor = 'rgba(255,160,70,0.9)'; ctx.shadowBlur = 10; }
      rr(ctx, cx - cw * 0.34, uy, cw * 0.68, 4, 2); ctx.fill();
      ctx.shadowBlur = 0;
      if (empty) continue;
      ctx.fillStyle = '#fff1cf'; ctx.shadowColor = 'rgba(255,150,60,0.9)'; ctx.shadowBlur = 20;
      ctx.fillText(ch, cx, ty);
      ctx.shadowBlur = 0;
    }
  }

  _keypad(it, x, y, w) {
    const ctx = this.ctx, cols = 8, kh = 78, gap = 10;
    const kw = (w - gap * (cols - 1)) / cols;
    const chars = it.chars;
    for (let i = 0; i < chars.length; i++) {
      const kx = x + (i % cols) * (kw + gap), ky = y + Math.floor(i / cols) * (kh + gap);
      this._key(chars[i], kx, ky, kw, kh, () => it.onKey(chars[i]));
    }
    const by = y + 4 * (kh + gap) + 10 - gap;
    const bw = (w - gap * 2) / 3;
    this._drawItem({ type: 'button', label: '⌫ 一字消す', action: it.onBack, size: 28 }, x, by, bw, kh);
    this._drawItem({ type: 'button', label: '全消去', action: it.onClear, size: 28 }, x + bw + gap, by, bw, kh);
    this._drawItem({ type: 'button', label: it.submitLabel || '参加', action: it.onSubmit, style: 'accent', disabled: !it.canSubmit, size: 30 }, x + 2 * (bw + gap), by, bw, kh);
  }

  _key(label, x, y, w, h, fn) {
    const ctx = this.ctx;
    rr(ctx, x, y, w, h, 12);
    const g = ctx.createLinearGradient(0, y, 0, y + h);
    g.addColorStop(0, 'rgba(255,255,255,0.10)'); g.addColorStop(1, 'rgba(255,255,255,0.03)');
    ctx.fillStyle = g; ctx.fill();
    ctx.strokeStyle = C.line; ctx.lineWidth = 1.4; ctx.stroke();
    ctx.font = font(38, '800'); ctx.textAlign = 'center'; ctx.fillStyle = C.ink;
    ctx.fillText(label, x + w / 2, y + h / 2 + 2);
    this._region(x, y, w, h, 12, fn, { key: `key:${label}` });
  }

  /** Chips flow layout; measure-only when at == null. Returns height. */
  _chipsLayout(it, w, at) {
    const ctx = this.ctx, ch = 52, gx = 10, gy = 10;
    ctx.font = font(26, '700');
    let cx = 0, cy = 0;
    for (const o of it.options) {
      const cw = Math.ceil(ctx.measureText(o.label).width) + 40;
      if (cx > 0 && cx + cw > w) { cx = 0; cy += ch + gy; }
      if (at) {
        const sel = o.value === it.value, x = at.x + cx, y = at.y + cy;
        rr(ctx, x, y, cw, ch, ch / 2);
        if (sel) {
          const g = ctx.createLinearGradient(0, y, 0, y + ch);
          g.addColorStop(0, '#ffd27a'); g.addColorStop(1, '#e0882e');
          ctx.fillStyle = g; ctx.shadowColor = 'rgba(255,160,70,0.8)'; ctx.shadowBlur = 10; ctx.fill(); ctx.shadowBlur = 0;
        } else {
          ctx.fillStyle = 'rgba(255,255,255,0.05)'; ctx.fill();
          ctx.strokeStyle = o.color ? rgba(o.color, 0.6) : C.line; ctx.lineWidth = 1.4; ctx.stroke();
        }
        ctx.font = font(26, sel ? '800' : '700');
        ctx.fillStyle = sel ? '#24140a' : (o.color || C.ink);
        ctx.textAlign = 'center';
        ctx.fillText(o.label, x + cw / 2, y + ch / 2 + 1);
        if (!sel) this._region(x, y, cw, ch, ch / 2, () => it.onChange(o.value), { key: `chip:${o.label}` });
      }
      cx += cw + gx;
    }
    return cy + ch;
  }

  _cards(it, x, y, w) {
    const ctx = this.ctx, cols = it.cols, gap = 14, ch = it.cardH ?? 176;
    const cw = (w - gap * (cols - 1)) / cols;
    if (!it.cards.length) {
      ctx.font = font(30, '600'); ctx.fillStyle = C.inkFaint; ctx.textAlign = 'center';
      ctx.fillText(it.empty || '―', x + w / 2, y + 80);
      return;
    }
    it.cards.forEach((c, i) => {
      const cx = x + (i % cols) * (cw + gap), cy = y + Math.floor(i / cols) * (ch + gap);
      const rar = RARITY[c.rarity] || RARITY[1];
      rr(ctx, cx, cy, cw, ch, 16);
      const g = ctx.createLinearGradient(0, cy, 0, cy + ch);
      g.addColorStop(0, rgba(rar.color, c.selected ? 0.22 : 0.10));
      g.addColorStop(1, 'rgba(0,0,0,0.35)');
      ctx.fillStyle = g; ctx.fill();
      ctx.lineWidth = c.selected ? 3 : 1.5;
      ctx.strokeStyle = c.selected ? C.gold : rgba(rar.color, 0.55);
      if (c.selected) { ctx.shadowColor = 'rgba(255,170,80,0.9)'; ctx.shadowBlur = 16; }
      ctx.stroke(); ctx.shadowBlur = 0;
      // vertical rhythm (card height 176..192): NEW pill | orb | name | mastery pips | rarity stars + cost
      const k = Math.min(1.08, ch / 176), orbY = cy + 64 * k, orbR = Math.min(38, 36 * k + 2);
      const nameY = orbY + orbR + 22, statY = cy + ch - 20, pipY = (nameY + 13 + statY - 9) / 2;
      glyphOrb(ctx, cx + cw / 2, orbY, orbR, c.glyph, c.color);
      ctx.textAlign = 'center'; ctx.font = font(26, '800'); ctx.fillStyle = C.ink;
      ctx.fillText(fit(ctx, c.name, cw - 16), cx + cw / 2, nameY);
      if (!c.noStars) stars(ctx, cx + 14, statY, c.rarity || 1, 17, rar.color, 5, 'left');   // noStars / stat: spawn book cards
      ctx.textAlign = 'right'; ctx.font = font(22, '800');
      ctx.fillStyle = c.ult ? '#ffd27a' : '#8fd0ff';
      ctx.fillText(c.stat !== undefined ? c.stat : c.ult ? '奥義' : c.cost ? `魔${c.cost}` : '―', cx + cw - 12, statY);
      // equipped / favourite badges
      if (c.equippedR) this._badge(cx + cw - 30, cy + 10, '右', '#ffb35a');
      if (c.equippedL) this._badge(cx + 8, cy + 10, '左', '#7ae0ff');
      if (c.fav) { ctx.font = font(22, '900'); ctx.fillStyle = '#ffd27a'; ctx.textAlign = 'right'; ctx.fillText('♥', cx + cw - (c.equippedR ? 38 : 12), cy + 24); }
      // mastery pips (gold diamonds between the name and the stars) and a NEW pill above the orb for entries never used
      if (c.stars > 0) { ctx.font = font(14, '900'); ctx.fillStyle = '#ffd27a'; ctx.textAlign = 'center'; ctx.fillText('◆'.repeat(Math.min(5, c.stars)), cx + cw / 2, pipY); }
      if (c.isNew) { const ph = clampN(orbY - orbR - cy - 9, 14, 18); this._newPill(cx + cw / 2, orbY - orbR - 3 - ph, ph); }
      this._region(cx, cy, cw, ch, 16, () => it.onPick(c.id), { key: `card:${c.id}` });
    });
  }

  /** Small green 「NEW」 pill centred at cx, top at y, height h (above a card's orb, never over it). */
  _newPill(cx, y, h) {
    const ctx = this.ctx, w = 48;
    rr(ctx, cx - w / 2, y, w, h, h / 2);
    const g = ctx.createLinearGradient(0, y, 0, y + h);
    g.addColorStop(0, '#a8f5b4'); g.addColorStop(1, '#4cc36a');
    ctx.fillStyle = g; ctx.shadowColor = 'rgba(120,240,150,0.7)'; ctx.shadowBlur = 8; ctx.fill(); ctx.shadowBlur = 0;
    ctx.font = font(Math.min(14, h - 3), '900', '"DejaVu Sans","Noto Sans JP",sans-serif'); ctx.fillStyle = '#0c2a14'; ctx.textAlign = 'center';
    ctx.fillText('NEW', cx, y + h / 2 + 1);
  }

  _badge(x, y, text, color) {
    const ctx = this.ctx;
    rr(ctx, x, y, 24, 26, 7);
    ctx.fillStyle = color; ctx.fill();
    ctx.font = font(18, '900'); ctx.fillStyle = '#1b1008'; ctx.textAlign = 'center';
    ctx.fillText(text, x + 12, y + 14);
  }

  _pager(it, x, y, w, h) {
    const ctx = this.ctx, bw = 120;
    this._drawItem({ type: 'button', label: '◀', action: it.onPrev, disabled: it.page <= 0, size: 30 }, x, y, bw, h);
    this._drawItem({ type: 'button', label: '▶', action: it.onNext, disabled: it.page >= it.pages - 1, size: 30 }, x + w - bw, y, bw, h);
    ctx.textAlign = 'center'; ctx.font = font(28, '700'); ctx.fillStyle = C.inkDim;
    ctx.fillText(`${it.page + 1} / ${Math.max(1, it.pages)}`, x + w / 2, y + h / 2 + 1);
    if (it.caption) { ctx.font = font(20, '500'); ctx.fillStyle = C.inkFaint; ctx.fillText(it.caption, x + w / 2, y + h / 2 + 26); }
  }

  _detail(it, x, y, w, h) {
    const ctx = this.ctx, d = it.def;
    rr(ctx, x, y, w, h, 18);
    ctx.fillStyle = 'rgba(0,0,0,0.28)'; ctx.fill();
    ctx.strokeStyle = C.lineFaint; ctx.lineWidth = 1.2; ctx.stroke();
    if (!d) {
      ctx.font = font(26, '600'); ctx.fillStyle = C.inkFaint; ctx.textAlign = 'center';
      wrap(ctx, it.empty || '', w - 60, 3).forEach((ln, i) => ctx.fillText(ln, x + w / 2, y + h / 2 - 20 + i * 38));
      return;
    }
    const rar = RARITY[d.rarity] || RARITY[1];
    glyphOrb(ctx, x + 84, y + 84, 62, d.glyph, d.color, { fontScale: 1.1 });
    ctx.textAlign = 'left';
    ctx.font = font(40, '800'); ctx.fillStyle = C.ink;
    ctx.fillText(fit(ctx, d.name, w - 190), x + 168, y + 52);
    ctx.font = font(22, '700'); ctx.fillStyle = rar.color;
    ctx.fillText(`${rar.label}`, x + 168, y + 96);
    stars(ctx, x + 236, y + 96, d.rarity || 1, 20, rar.color);
    ctx.font = font(22, '600'); ctx.fillStyle = C.inkDim;
    ctx.fillText(fit(ctx, it.tags || '', w - 190), x + 168, y + 132);
    ctx.font = font(25, '500'); ctx.fillStyle = C.ink;
    // as many description lines as fit above the stats line (wrap() ends a cut-off last line with '…')
    const LH = 34, top = y + 178, maxL = Math.max(1, Math.floor((h - 26 - 30 - 178) / LH) + 1);
    const lines = wrap(ctx, d.description || '', w - 48, maxL);
    for (let i = 0; i < lines.length; i++) ctx.fillText(lines[i], x + 24, top + i * LH);
    // stats line
    ctx.font = font(24, '700');
    const sy = y + h - 26;
    ctx.fillStyle = '#8fd0ff';
    ctx.fillText(d.ult ? '奥義（充填 100% で使用）' : `消費 ${d.cost ?? 0}`, x + 24, sy);
    if (!d.ult) { ctx.fillStyle = '#ffd27a'; ctx.fillText(`再使用 ${(d.cooldown ?? 0).toFixed(1)}秒`, x + 24 + w * 0.42, sy); }
    if (d.twoHanded) { ctx.fillStyle = C.inkDim; ctx.textAlign = 'right'; ctx.fillText('両手', x + w - 24, sy); }
  }

  _slots(it, x, y, w, h) {
    const ctx = this.ctx;
    ctx.textAlign = 'left'; ctx.font = font(24, '700'); ctx.fillStyle = C.inkDim;
    ctx.fillText(it.label || '', x + 4, y + 16);
    const n = it.slots.length, gap = 8;
    const sw = (w - gap * (n - 1)) / n, sy = y + 36, sh = h - 40;
    it.slots.forEach((s, i) => {
      const sx = x + i * (sw + gap);
      rr(ctx, sx, sy, sw, sh, 12);
      ctx.fillStyle = i === it.highlight ? 'rgba(255,190,90,0.18)' : 'rgba(255,255,255,0.04)'; ctx.fill();
      ctx.strokeStyle = i === it.highlight ? C.gold : C.lineFaint; ctx.lineWidth = i === it.highlight ? 2 : 1.2; ctx.stroke();
      if (s && s.glyph) glyphOrb(ctx, sx + sw / 2, sy + sh / 2 - 6, Math.min(sw, sh) * 0.32, s.glyph, s.color, { fontScale: 1.0 });
      ctx.font = font(16, '700'); ctx.fillStyle = C.inkFaint; ctx.textAlign = 'center';
      ctx.fillText(String(i + 1), sx + sw / 2, sy + sh - 11);
      this._region(sx, sy, sw, sh, 12, () => it.onPick(i), { key: `slot:${i}` });
    });
  }

  _spells(it, x, y, w) {
    const ctx = this.ctx;
    it.list.forEach((d, i) => {
      const ry = y + i * 92;
      if (i % 2 === 0) { rr(ctx, x, ry + 3, w, 86, 14); ctx.fillStyle = 'rgba(255,255,255,0.035)'; ctx.fill(); }
      glyphOrb(ctx, x + 50, ry + 46, 34, d.glyph, d.color);
      ctx.textAlign = 'left'; ctx.font = font(30, '800'); ctx.fillStyle = C.ink;
      ctx.fillText(fit(ctx, d.name, 190), x + 100, ry + 30);
      ctx.font = font(22, '700'); ctx.fillStyle = d.ult ? '#ffd27a' : '#8fd0ff';
      ctx.fillText(d.ult ? '奥義' : `消費 ${d.cost}`, x + 100, ry + 64);
      ctx.font = font(24, '500'); ctx.fillStyle = C.inkDim;
      wrap(ctx, d.description || '', w - 326, 2).forEach((ln, k) => ctx.fillText(ln, x + 306, ry + 30 + k * 32));
    });
  }

  _players(it, x, y, w) {
    const ctx = this.ctx;
    if (!it.list.length) { ctx.font = font(26, '500'); ctx.fillStyle = C.inkFaint; ctx.textAlign = 'left'; ctx.fillText('―', x + 20, y + 28); return; }
    it.list.forEach((p, i) => {
      const ry = y + i * 56;
      rr(ctx, x, ry + 3, w, 50, 12); ctx.fillStyle = 'rgba(255,255,255,0.04)'; ctx.fill();
      ctx.beginPath(); ctx.arc(x + 30, ry + 28, 9, 0, Math.PI * 2); ctx.fillStyle = p.color || '#7fd38a'; ctx.fill();
      ctx.textAlign = 'left'; ctx.font = font(28, '700'); ctx.fillStyle = C.ink;
      ctx.fillText(fit(ctx, p.name, w - 220), x + 56, ry + 29);
      ctx.textAlign = 'right'; ctx.font = font(22, '700'); ctx.fillStyle = C.gold;
      ctx.fillText(p.tag || '', x + w - 18, ry + 29);
    });
  }
}
