// Flat (desktop) mode UI in the DOM (#hud-root): HUD (vitals, both hands' equipment, crosshair, toast,
// banner, objective, key hints) and DOM renderings of the same menu specs the VR panels draw (Menus.js).
// Menus get pointer events; everything else is pointer-events: none. DOM writes happen only on change.
import { S, RARITY, KINDS } from './strings.js';
import { rgba, shade } from './draw.js';

const h = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text !== undefined) e.textContent = text; return e; };

/** Glyph orb element (same look as the canvas orb). */
export function orbEl(glyph, color = '#f2c46d', size = 56, extra = '') {
  const o = h('span', `mf-orb ${extra}`, glyph || '？');
  o.style.setProperty('--c', color);
  o.style.setProperty('--cd', rgba(shade(color, -0.35), 0.8));
  o.style.setProperty('--cl', shade(color, 0.25));
  o.style.width = o.style.height = `${size}px`;
  o.style.fontSize = `${Math.round(size * 0.56)}px`;
  return o;
}

function starsEl(n, color) {
  const s = h('span', 'mf-stars');
  for (let i = 0; i < 5; i++) { const st = h('i', i < n ? 'on' : '', '★'); if (i < n) st.style.color = color; s.appendChild(st); }
  return s;
}

export class FlatUI {
  constructor(ui) {
    this.ui = ui;
    this.inputFocused = false;
    this.menuOpen = false;
    this._last = {};
    this._toastT = 0; this._bannerT = 0;
    this._dragging = false;
    this._pendingSpec = null;
  }

  init() {
    let root = document.getElementById('hud-root');
    if (!root) { root = h('div'); root.id = 'hud-root'; document.body.appendChild(root); }
    this.root = root;
    const hud = this.hud = h('div', 'mf-hud');
    // crosshair
    this.cross = h('div', 'mf-crosshair'); hud.appendChild(this.cross);
    // objective
    this.obj = h('div', 'mf-objective'); this.objText = h('span'); this.obj.append(h('i', 'mf-diamond'), this.objText); hud.appendChild(this.obj);
    // banner
    this.banner = h('div', 'mf-banner'); this.bannerTitle = h('div', 'mf-banner-title'); this.bannerSub = h('div', 'mf-banner-sub');
    this.banner.append(this.bannerTitle, this.bannerSub); hud.appendChild(this.banner);
    // toast
    this.toastEl = h('div', 'mf-toast'); hud.appendChild(this.toastEl);
    // vitals
    const vit = this.vitals = h('div', 'mf-vitals');
    this.bars = {};
    for (const [key, label] of [['hp', S.hp], ['mana', S.mana], ['ult', S.ult]]) {
      const row = h('div', `mf-vrow mf-${key}`);
      const fill = h('div', 'mf-fill');
      const track = h('div', 'mf-track'); track.appendChild(fill);
      const val = h('span', 'mf-val', '0');
      row.append(h('span', 'mf-vlabel', label), track, val);
      vit.appendChild(row);
      this.bars[key] = { row, fill, val, last: -1 };
    }
    this.statusEl = h('div', 'mf-status'); vit.appendChild(this.statusEl);
    hud.appendChild(vit);
    // hands
    const hands = this.hands = h('div', 'mf-hands');
    this.slots = {};
    for (const [side, label, key] of [['left', S.leftHand, '右クリック'], ['right', S.rightHand, '左クリック']]) {
      const slot = h('div', `mf-slot mf-slot-${side}`);
      const orbWrap = h('div', 'mf-slot-orb');
      const txt = h('div', 'mf-slot-text');
      const name = h('div', 'mf-slot-name', S.none);
      txt.append(h('div', 'mf-slot-label', `${label}・${key}`), name);
      if (side === 'left') slot.append(orbWrap, txt); else slot.append(txt, orbWrap);
      hands.appendChild(slot);
      this.slots[side] = { slot, orbWrap, name, last: '' };
    }
    hud.appendChild(hands);
    // key hints
    this.hints = h('div', 'mf-hints');
    S.keyHints.split(' ・ ').forEach((part, i) => {
      if (i) this.hints.appendChild(document.createTextNode(' ・ '));
      this.hints.appendChild(h('span', 'mf-hint', part));
    });
    hud.appendChild(this.hints);
    root.appendChild(hud);
    // menu layer
    const layer = this.layer = h('div', 'mf-menu-layer');
    this.backdrop = h('div', 'mf-backdrop');
    this.panel = h('div', 'mf-panel');
    layer.append(this.backdrop, this.panel);
    root.appendChild(layer);
    // input focus tracking (typing in the room-code field must not move the player)
    layer.addEventListener('focusin', (e) => { this.inputFocused = e.target.tagName === 'INPUT' && e.target.type === 'text'; });
    layer.addEventListener('focusout', () => { this.inputFocused = false; });
    addEventListener('pointerup', () => { this.ui.endDrag?.(); if (this._dragging) { this._dragging = false; if (this._pendingSpec) { const s = this._pendingSpec; this._pendingSpec = null; this.renderMenu(s); } } });
  }

  /** XR on/off: the DOM is invisible in the headset; hide it to avoid work. */
  setXR(xr) { this.root.classList.toggle('mf-xr', !!xr); }

  // ------------------------------------------------------------------ menus
  hideMenu() {
    this.menuOpen = false;
    this.layer.classList.remove('open');
    this.inputFocused = false;
    if (document.activeElement && this.layer.contains(document.activeElement)) document.activeElement.blur();
  }

  /** Run a spec callback from a DOM event (user gesture), with click feedback. */
  _act(fn, ...args) {
    const ui = this.ui;
    ui.sound('ui_click', 0.8);
    ui._inGesture = true;
    try { fn(...args); } catch (e) { ui.game.reportError('ui.action', e); }
    ui.refresh();
    ui._inGesture = false;
  }

  _btn(cls, label, fn, disabled) {
    const b = h('button', cls);
    b.type = 'button'; b.tabIndex = -1;
    if (label !== undefined && label !== null) b.textContent = label;
    if (disabled) b.disabled = true;
    else if (fn) {
      b.addEventListener('click', (e) => { e.preventDefault(); b.blur(); this._act(fn); });
      b.addEventListener('mouseenter', () => this.ui.sound('ui_hover', 0.4));
    }
    return b;
  }

  renderMenu(spec) {
    if (this._dragging) { this._pendingSpec = spec; return; }
    // keep focus/caret of a text input across re-renders
    const act = document.activeElement;
    const focusKey = act && this.panel.contains(act) ? act.dataset.key : null;
    const caret = focusKey ? act.selectionStart : 0;
    const wasOpen = this.menuOpen;
    const p = this.panel;
    p.replaceChildren();
    p.className = `mf-panel mf-w${spec.width || 1024}`;
    p.dataset.screen = spec.id;
    if (spec.hero) {
      const hd = h('div', 'mf-hero');
      hd.append(h('div', 'mf-hero-title', spec.title), h('div', 'mf-hero-sub', spec.subtitle || ''));
      if (spec.tagline) hd.appendChild(h('div', 'mf-hero-tag', spec.tagline));
      hd.appendChild(h('div', 'mf-divider'));
      p.appendChild(hd);
    } else if (spec.title) {
      const hd = h('div', 'mf-head');
      if (spec.badgeLeft) hd.appendChild(h('span', 'mf-badge mf-badge-l', spec.badgeLeft));
      hd.appendChild(h('div', 'mf-title', spec.title));
      if (spec.badge) hd.appendChild(h('span', 'mf-badge', spec.badge));
      p.appendChild(hd);
      if (spec.subtitle) p.appendChild(h('div', 'mf-subtitle', spec.subtitle));
      p.appendChild(h('div', 'mf-divider'));
    }
    const body = h('div', 'mf-body');
    for (const it of spec.items || []) if (it) body.appendChild(this._item(it));
    p.appendChild(body);
    if (spec.footer && spec.footer.length) {
      const f = h('div', 'mf-footer');
      for (const it of spec.footer) f.appendChild(this._item(it));
      p.appendChild(f);
    }
    this.layer.classList.add('open');
    if (!wasOpen || this._lastScreen !== spec.id) {
      p.classList.remove('mf-anim'); void p.offsetWidth; p.classList.add('mf-anim');
    }
    this._lastScreen = spec.id;
    this.menuOpen = true;
    if (focusKey) {
      const el = p.querySelector(`[data-key="${focusKey}"]`);
      if (el) { el.focus(); try { el.setSelectionRange(caret, caret); } catch (e) { /* ignore */ } }
    }
  }

  _item(it) {
    switch (it.type) {
      case 'button': {
        const b = this._btn(`mf-btn mf-${it.style || 'normal'}${it.selected ? ' sel' : ''}${it.sub ? ' mf-tall' : ''}${it.glyph ? ' mf-has-orb' : ''}`, null, it.action || it.onClick, it.disabled);
        if (it.id) b.dataset.id = it.id;
        if (it.glyph) b.appendChild(orbEl(it.glyph, it.glyphColor, it.sub ? 58 : 46));
        const t = h('span', 'mf-btn-text');
        t.appendChild(h('span', 'mf-btn-label', it.label));
        if (it.sub) t.appendChild(h('span', 'mf-btn-sub', it.sub));
        b.appendChild(t);
        return b;
      }
      case 'row': {
        const r = h('div', 'mf-row');
        for (const c of it.items) if (c) { const e = this._item(c); e.style.flex = String(c.flex || 1); r.appendChild(e); }
        return r;
      }
      case 'grid': {
        const g = h('div', 'mf-grid'); g.style.gridTemplateColumns = `repeat(${it.cols}, 1fr)`;
        for (const c of it.items) if (c) g.appendChild(this._item(c));
        return g;
      }
      case 'toggle': {
        const f = h('div', 'mf-field');
        f.appendChild(h('span', 'mf-field-label', it.label));
        const b = this._btn(`mf-toggle${it.value ? ' on' : ''}`, null, () => it.onChange(!it.value));
        b.dataset.id = `toggle:${it.label}`;
        b.append(h('span', 'mf-knob'), h('span', 'mf-toggle-text', it.value ? 'ON' : 'OFF'));
        f.appendChild(b);
        return f;
      }
      case 'segment': case 'tabs': {
        const seg = h('div', it.type === 'tabs' ? 'mf-tabs' : 'mf-seg');
        for (const o of it.options) {
          const sel = o.value === it.value;
          const b = this._btn(sel ? 'sel' : '', o.label, sel && !it.reclick ? null : () => it.onChange(o.value));
          b.dataset.id = `${it.label || it.type}:${o.label}`;
          seg.appendChild(b);
        }
        if (!it.label) return seg;
        const f = h('div', 'mf-field');
        f.append(h('span', 'mf-field-label', it.label), seg);
        return f;
      }
      case 'slider': {
        const f = h('div', 'mf-field');
        f.appendChild(h('span', 'mf-field-label', it.label));
        const wrap = h('div', 'mf-slider');
        const inp = h('input'); inp.type = 'range'; inp.min = '0'; inp.max = '100'; inp.value = String(Math.round(it.value * 100));
        inp.tabIndex = -1;
        inp.style.setProperty('--v', `${Math.round(it.value * 100)}%`);
        const val = h('span', 'mf-slider-val', it.format ? it.format(it.value) : `${Math.round(it.value * 100)}%`);
        inp.addEventListener('pointerdown', () => { this._dragging = true; this.ui.dragging = true; });
        inp.addEventListener('input', () => {
          const v = +inp.value / 100;
          inp.style.setProperty('--v', `${inp.value}%`);
          val.textContent = it.format ? it.format(v) : `${inp.value}%`;
          try { it.onChange(v); } catch (e) { this.ui.game.reportError('ui.slider', e); }
        });
        inp.addEventListener('change', () => { this.ui.sound('ui_click', 0.6); inp.blur(); this.ui.refresh(); });
        wrap.append(inp, val);
        f.appendChild(wrap);
        return f;
      }
      case 'label': {
        const l = h('div', `mf-label${it.box ? ' mf-box' : ''}`, it.text);
        if (it.size) l.style.fontSize = `${Math.round(it.size * 0.62)}px`;
        if (it.color) l.style.color = it.color;
        if (it.align) l.style.textAlign = it.align;
        if (it.bold) l.style.fontWeight = '700';
        return l;
      }
      case 'table': {
        const t = h('div', 'mf-table');
        for (const [k, v] of it.rows) { const r = h('div', 'mf-tr'); r.append(h('span', 'mf-tk', k), h('span', 'mf-tv', v)); t.appendChild(r); }
        return t;
      }
      case 'code': {
        const c = h('div', `mf-code${it.placeholder ? ' ph' : ''}`);
        c.appendChild(h('div', 'mf-code-text', it.text));
        if (it.caption) c.appendChild(h('div', 'mf-code-cap', it.caption));
        return c;
      }
      case 'keypad': {
        // desktop: a text field instead of the VR keypad
        const f = h('div', 'mf-codein');
        if (it.free) {
          // free text (e.g. the online display name): any characters up to it.maxLen, always submittable
          const inp = h('input'); inp.type = 'text'; inp.maxLength = it.maxLen || 12; inp.value = it.value || '';
          inp.dataset.key = it.inputKey || 'freetext'; inp.autocomplete = 'off'; inp.spellcheck = false;
          const ok = this._btn('mf-btn mf-accent', it.submitLabel || S.join, () => it.onSubmit(), !it.canSubmit);
          ok.dataset.id = 'keypadSubmit';
          inp.addEventListener('input', () => it.onInput(inp.value));
          inp.addEventListener('keydown', (e) => { e.stopPropagation(); if (e.key === 'Enter' && it.canSubmit) this._act(() => it.onSubmit()); });
          inp.addEventListener('keyup', (e) => e.stopPropagation());
          f.append(inp, ok);
          return f;
        }
        const inp = h('input'); inp.type = 'text'; inp.maxLength = 6; inp.value = it.value || ''; inp.placeholder = 'ABC234';
        inp.dataset.key = 'roomcode'; inp.autocomplete = 'off'; inp.spellcheck = false;
        const join = this._btn('mf-btn mf-accent', it.submitLabel || S.join, () => it.onSubmit(), !it.canSubmit);
        join.dataset.id = 'joinSubmit';
        join._bound = !!it.canSubmit;   // _btn bound a click handler only if it started enabled
        inp.addEventListener('input', () => {
          it.onInput(inp.value);
          const c = inp.value.toUpperCase().replace(/[^ABCDEFGHJKLMNPQRSTUVWXYZ23456789]/g, '').slice(0, 6);
          if (c !== inp.value) { inp.value = c; }
          join.disabled = c.length !== 6;
          if (!join.disabled && !join._bound) { join._bound = true; join.addEventListener('click', () => { this._act(() => it.onSubmit()); }); }
        });
        inp.addEventListener('keydown', (e) => { e.stopPropagation(); if (e.key === 'Enter' && inp.value.length === 6) this._act(() => it.onSubmit()); });
        inp.addEventListener('keyup', (e) => e.stopPropagation());
        f.append(inp, join);
        return f;
      }
      case 'chips': {
        const c = h('div', 'mf-chips');
        for (const o of it.options) {
          const sel = o.value === it.value;
          const b = this._btn(`mf-chip${sel ? ' sel' : ''}`, o.label, sel ? null : () => it.onChange(o.value));
          b.dataset.id = `chip:${o.label}`;
          c.appendChild(b);
        }
        return c;
      }
      case 'cards': {
        const g = h('div', 'mf-cards'); g.style.gridTemplateColumns = `repeat(${it.cols}, 1fr)`;
        if (!it.cards.length) g.appendChild(h('div', 'mf-empty', it.empty || '―'));
        for (const c of it.cards) {
          const rar = RARITY[c.rarity] || RARITY[1];
          const b = this._btn(`mf-card${c.selected ? ' sel' : ''}`, null, () => it.onPick(c.id));
          b.dataset.id = `card:${c.id}`;
          b.style.setProperty('--r', rar.color);
          b.append(orbEl(c.glyph, c.color, 58), h('span', 'mf-card-name', c.name));
          const foot = h('span', 'mf-card-foot');
          foot.append(c.noStars ? h('span', '', '') : starsEl(c.rarity, rar.color), h('span', `mf-card-cost${c.ult ? ' ult' : ''}`, c.stat !== undefined ? c.stat : c.ult ? '奥義' : c.cost ? `魔${c.cost}` : '―'));
          b.appendChild(foot);
          if (c.equippedR) b.appendChild(h('span', 'mf-tag mf-tag-r', '右'));
          if (c.equippedL) b.appendChild(h('span', 'mf-tag mf-tag-l', '左'));
          if (c.fav) b.appendChild(h('span', 'mf-fav', '♥'));
          if (c.stars > 0) { const m = h('span', 'mf-mastery', '◆'.repeat(Math.min(5, c.stars))); m.style.cssText = 'position:absolute;left:0;right:0;bottom:30px;text-align:center;font-size:11px;color:#ffd27a;letter-spacing:2px;pointer-events:none'; b.appendChild(m); }
          if (c.isNew) { const m = h('span', 'mf-new', 'NEW'); m.style.cssText = 'position:absolute;left:0;right:0;top:4px;text-align:center;font-size:11px;font-weight:900;color:#9ef0a8;pointer-events:none'; b.appendChild(m); }
          g.appendChild(b);
        }
        return g;
      }
      case 'pager': {
        const p = h('div', 'mf-pager');
        const prev = this._btn('mf-btn', '◀', it.onPrev, it.page <= 0); prev.dataset.id = 'prev';
        const next = this._btn('mf-btn', '▶', it.onNext, it.page >= it.pages - 1); next.dataset.id = 'next';
        const pg = h('span', 'mf-page', `${it.page + 1} / ${Math.max(1, it.pages)}`);
        if (it.caption) pg.appendChild(h('small', 'mf-page-cap', it.caption));
        p.append(prev, pg, next);
        return p;
      }
      case 'detail': {
        const d = h('div', 'mf-detail');
        const def = it.def;
        if (!def) { d.appendChild(h('div', 'mf-empty', it.empty || '')); return d; }
        const rar = RARITY[def.rarity] || RARITY[1];
        const top = h('div', 'mf-detail-top');
        const info = h('div', 'mf-detail-info');
        const rr = h('div', 'mf-detail-rar'); rr.style.color = rar.color; rr.append(h('span', '', rar.label), starsEl(def.rarity || 1, rar.color));
        info.append(h('div', 'mf-detail-name', def.name), rr, h('div', 'mf-detail-tags', it.tags || ''));
        top.append(orbEl(def.glyph, def.color, 104, 'big'), info);
        d.append(top, h('div', 'mf-detail-desc', def.description || ''));
        const stats = h('div', 'mf-detail-stats');
        if (def.ult) stats.appendChild(h('span', 'c', '奥義（充填 100% で使用）'));
        else stats.append(h('span', 'c', `消費 ${def.cost ?? 0}`), h('span', 'cd', `再使用 ${(def.cooldown ?? 0).toFixed(1)}秒`));
        d.appendChild(stats);
        return d;
      }
      case 'slots': {
        const w = h('div', 'mf-slotsrow');
        w.appendChild(h('div', 'mf-slots-label', it.label || ''));
        const row = h('div', 'mf-slots');
        it.slots.forEach((s, i) => {
          const b = this._btn(`mf-favslot${i === it.highlight ? ' sel' : ''}`, null, () => it.onPick(i));
          b.dataset.id = `slot:${i}`;
          if (s) { b.appendChild(orbEl(s.glyph, s.color, 36)); b.title = s.name; } else b.appendChild(h('span', 'mf-favempty', '空'));
          b.appendChild(h('span', 'mf-favnum', String(i + 1)));
          row.appendChild(b);
        });
        w.appendChild(row);
        return w;
      }
      case 'spells': {
        const l = h('div', 'mf-spells');
        for (const d of it.list) {
          const r = h('div', 'mf-spell');
          const t = h('div', 'mf-spell-t');
          t.append(h('div', 'mf-spell-name', d.name), h('div', `mf-spell-cost${d.ult ? ' ult' : ''}`, d.ult ? '奥義' : `消費 ${d.cost}`));
          r.append(orbEl(d.glyph, d.color, 48), t, h('div', 'mf-spell-desc', d.description || ''));
          l.appendChild(r);
        }
        return l;
      }
      case 'split': {
        const s = h('div', 'mf-split');
        const a = h('div', 'mf-col'), b = h('div', 'mf-col');
        a.style.flex = String(it.ratio ?? 0.6); b.style.flex = String(1 - (it.ratio ?? 0.6));
        for (const c of it.left) if (c) a.appendChild(this._item(c));
        for (const c of it.right) if (c) b.appendChild(this._item(c));
        s.append(a, h('div', 'mf-vrule'), b);
        return s;
      }
      case 'players': {
        const l = h('div', 'mf-players');
        if (!it.list.length) l.appendChild(h('div', 'mf-empty', '―'));
        for (const p of it.list) { const r = h('div', 'mf-player'); const dot = h('i'); dot.style.background = p.color || '#7fd38a'; r.append(dot, h('span', '', p.name), h('b', '', p.tag || '')); l.appendChild(r); }
        return l;
      }
      case 'gap': { const g = h('div', 'mf-gap'); g.style.height = `${Math.round((it.h ?? 8) * 0.6)}px`; return g; }
      case 'divider': return h('div', 'mf-divider');
      default: return h('div');
    }
  }

  // ------------------------------------------------------------------ HUD
  toast(text, seconds) {
    const t = this.toastEl;
    t.textContent = text;
    t.classList.remove('show'); void t.offsetWidth; t.classList.add('show');
    this._toastT = seconds;
  }

  bannerShow(title, subtitle, seconds) {
    this.bannerTitle.textContent = title;
    this.bannerSub.textContent = subtitle || '';
    const b = this.banner;
    b.classList.remove('show', 'hide'); void b.offsetWidth; b.classList.add('show');
    this._bannerT = seconds;
  }

  setObjective(text) {
    this.objText.textContent = text || '';
    this.obj.classList.toggle('show', !!text);
  }

  flashSlot(side) {
    const s = this.slots[side]?.slot;
    if (!s) return;
    s.classList.remove('flash'); void s.offsetWidth; s.classList.add('flash');
  }

  lateUpdate(dt) {
    const ui = this.ui, g = ui.game, p = g.player;
    // timers
    if (this._toastT > 0) { this._toastT -= dt; if (this._toastT <= 0) this.toastEl.classList.remove('show'); }
    if (this._bannerT > 0) { this._bannerT -= dt; if (this._bannerT <= 0) { this.banner.classList.remove('show'); this.banner.classList.add('hide'); } }
    const menu = ui.isMenuOpen();
    const title = g.modes?.current?.id === 'title';
    const hudOn = !title || !menu;
    if (this._last.hudOn !== hudOn) { this._last.hudOn = hudOn; this.hud.classList.toggle('mf-dim', !hudOn); }
    if (this._last.menu !== menu) { this._last.menu = menu; this.cross.classList.toggle('hidden', menu); this.hints.classList.toggle('hidden', menu); }
    if (!p) return;
    // bars (write only on change)
    this._bar('hp', p.hp, p.maxHp || 100, `${Math.max(0, Math.ceil(p.hp))}`);
    this._bar('mana', p.mana, p.maxMana || 100, p.infiniteMana ? '∞' : `${Math.floor(p.mana)}`);
    this._bar('ult', p.ult || 0, 1, `${Math.floor((p.ult || 0) * 100)}%`);
    const low = p.alive && p.hp / (p.maxHp || 100) < 0.3;
    if (this._last.low !== low) { this._last.low = low; this.bars.hp.row.classList.toggle('low', low); }
    const full = (p.ult || 0) >= 1;
    if (this._last.full !== full) { this._last.full = full; this.bars.ult.row.classList.toggle('full', full); }
    // status
    const st = p.status || {};
    const ss = `${st.burn > 0 ? 'b' : ''}${st.frozen > 0 ? 'f' : ''}${st.wet > 0.2 ? 'w' : ''}${st.shock > 0 ? 's' : ''}${p.invulnerable ? 'i' : ''}${p.alive ? '' : 'd'}`;
    if (ss !== this._last.status) {
      this._last.status = ss;
      this.statusEl.replaceChildren();
      const add = (t, col, long) => { const e = h('span', 'mf-st', t); e.style.setProperty('--c', col); e.title = long; this.statusEl.appendChild(e); };
      if (st.burn > 0) add(S.status.burn, '#ff7a2a', S.statusLong.burn);
      if (st.frozen > 0) add(S.status.frozen, '#8fe3ff', S.statusLong.frozen);
      if (st.wet > 0.2) add(S.status.wet, '#5aa8ff', S.statusLong.wet);
      if (st.shock > 0) add(S.status.shock, '#d6c8ff', S.statusLong.shock);
      if (p.invulnerable) add('無', '#ffe9a8', S.invulnerable);
      if (!p.alive) add('倒', '#ff5a4a', '戦闘不能');
    }
    // equipped
    for (const side of ['left', 'right']) {
      const d = ui.registry.equipped(side);
      const key = d ? d.id : '';
      const s = this.slots[side];
      if (s.last === key) continue;
      s.last = key;
      s.orbWrap.replaceChildren(d ? orbEl(d.glyph, d.color, 54) : h('span', 'mf-orb-empty'));
      s.name.textContent = d ? d.name : S.none;
      s.slot.classList.toggle('empty', !d);
    }
  }

  _bar(key, v, max, text) {
    const b = this.bars[key];
    const q = Math.round((v / max) * 1000);
    if (q !== b.last) { b.last = q; b.fill.style.transform = `scaleX(${Math.max(0, Math.min(1, v / max))})`; }
    if (b.text !== text) { b.text = text; b.val.textContent = text; }
  }
}

export { KINDS };
