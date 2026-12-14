// Weapon pick-ups (design sandbox.md 2.3.4): pedestals and racks that hand out arsenal entries.
//   Pedestal  one static stone box 0.45 x 0.9 x 0.45 m in its own structure (cut / smashed like anything else; when
//             it dies the pick-up is gone).
//   Plate     the entry's glyph on a card above the pedestal: ONE InstancedMesh for every pick-up (CanvasTexture atlas
//             256 x 256, 16 cells of 64 px, per-instance cell offset), billboarded to the head on the CPU, bobbing.
//   Model     the nearest pick-up within 3 m also shows the real held model of the entry, slowly turning (at most one).
//   Grab      VR: a hand within 0.35 m of the grab point + grip pressed -> the entry goes into THAT hand (grip
//             consumed so telekinesis does not fire). Desktop: look at a pick-up within 3.5 m -> prompt
//             「V：右手に持つ ／ Shift+V：左手に持つ」. Stock is infinite (1 s cool-down per pick-up).
//   Rack      'core:rack.<sub>': 5 pedestals 0.7 m apart across the facing with the first 5 entries of that sub-tab.
// Draw calls: plates 1 (only while a pick-up exists) + the nearest model (1). No allocation per frame.
//
//   sandbox.pickups.add(arsenalId, pos, yaw, batch) -> Pickup | null      remove(pk)   clear()   list
//   sandbox.pickups.grab(pk, side) -> bool       sandbox.pickups.near (Pickup | null, desktop prompt target)
//   Pickup = { kind: 'pickup', id, arsenalId, pos (grab point), top (plate centre), piece, st, slot, cool, alive, removed }
import * as THREE from 'three';
import { S } from '../ui/strings.js';

const T = S.sbx;
const CELLS = 16, CELL_PX = 64, ATLAS = 256, MAX = 32;
const GRAB_R = 0.35, MODEL_R = 3, DESK_R = 3.5, RAY_R = 0.3, PLATE = 0.32;
const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _p = new THREE.Vector3(), _s = new THREE.Vector3(), _d = new THREE.Vector3();
const _Y = new THREE.Vector3(0, 1, 0), _ps = new THREE.Vector3(0.45, 0.9, 0.45), _pc = new THREE.Color(), _pc2 = new THREE.Color();
const ZERO = new THREE.Matrix4().makeScale(0, 0, 0);
const live = (s) => (s && !s.__null ? s : null);

export class Pickups {
  constructor(game, sandbox) {
    this.game = game;
    this.sb = sandbox;
    this.list = [];
    this.near = null;              // desktop: the pick-up the crosshair is on
    this.grabs = 0;                // successful grabs (tests)
    this._cells = new Array(CELLS).fill(null);    // cell -> arsenal id drawn there
    this._slots = [];              // free plate instance slots
    this._model = null; this._modelId = null; this._modelFor = null; this._models = new Map();
    this._keys = { v: false };
    this._prompt = '';
    this._t = 0;
    this.mesh = null;
  }

  init(scene) {
    const cv = this.canvas = typeof document !== 'undefined' ? document.createElement('canvas') : null;
    if (cv) { cv.width = cv.height = ATLAS; }
    const tex = this.tex = cv ? new THREE.CanvasTexture(cv) : null;
    if (tex) { tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = false; tex.minFilter = THREE.LinearFilter; }
    const geo = new THREE.PlaneGeometry(PLATE, PLATE);
    const cell = new THREE.InstancedBufferAttribute(new Float32Array(MAX * 2), 2);
    geo.setAttribute('aCell', cell);
    const mat = new THREE.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false, toneMapped: false, fog: false });   // FrontSide: billboarded (a transparent DoubleSide would be 2 draws)
    mat.onBeforeCompile = (sh) => {
      sh.vertexShader = sh.vertexShader
        .replace('#include <common>', '#include <common>\nattribute vec2 aCell;')
        .replace('#include <uv_vertex>', '#include <uv_vertex>\n#ifdef USE_MAP\n\tvMapUv = vMapUv * 0.25 + aCell;\n#endif');
    };
    mat.customProgramCacheKey = () => 'sbx-pickup-plate';
    const mesh = this.mesh = new THREE.InstancedMesh(geo, mat, MAX);
    mesh.name = 'sbx-pickup-plates';
    mesh.frustumCulled = false;
    mesh.renderOrder = 5;
    mesh.count = 0;
    mesh.visible = false;
    for (let i = MAX - 1; i >= 0; i--) { mesh.setMatrixAt(i, ZERO); this._slots.push(i); }
    this.cellAttr = cell;
    scene.add(mesh);
    const holder = this.holder = new THREE.Group();
    holder.name = 'sbx-pickup-model';
    holder.visible = false;
    scene.add(holder);
    const ev = this.game.events;
    for (const name of ['world:built', 'mode:end']) ev?.on?.(name, () => this._forgetDead());
  }

  // ------------------------------------------------------------------ atlas
  _cellFor(id) {
    let free = -1;
    for (let i = 0; i < CELLS; i++) { if (this._cells[i] === id) return i; if (free < 0 && !this._used(i)) free = i; }
    if (free < 0) free = 0;          // more than 16 different entries at once: reuse a cell (rare; caps 12 / 24)
    this._cells[free] = id;
    this._drawCell(free, id);
    return free;
  }

  _used(i) {
    const id = this._cells[i];
    if (!id) return false;
    for (const pk of this.list) if (pk.alive && pk.arsenalId === id) return true;
    return false;
  }

  _drawCell(i, id) {
    const cv = this.canvas;
    if (!cv) return;
    const c = cv.getContext('2d'), def = this.game.spells?.defs?.get?.(id);
    const x = (i % 4) * CELL_PX, y = Math.floor(i / 4) * CELL_PX, m = 3;
    c.clearRect(x, y, CELL_PX, CELL_PX);
    _pc.set(def?.color || '#9adfff');
    const col = `#${_pc.getHexString()}`;
    c.fillStyle = 'rgba(14,18,28,0.82)';
    c.strokeStyle = col; c.lineWidth = 4;
    c.beginPath();
    if (c.roundRect) c.roundRect(x + m, y + m, CELL_PX - 2 * m, CELL_PX - 2 * m, 12); else c.rect(x + m, y + m, CELL_PX - 2 * m, CELL_PX - 2 * m);
    c.fill(); c.stroke();
    c.fillStyle = '#f4f8ff';
    c.font = '700 38px system-ui, "Noto Sans JP", sans-serif';
    c.textAlign = 'center'; c.textBaseline = 'middle';
    c.fillText(def?.glyph || String(def?.name || id).charAt(0), x + CELL_PX / 2, y + CELL_PX / 2 + 2);
    this.tex.needsUpdate = true;
  }

  // ------------------------------------------------------------------ add / remove
  add(arsenalId, pos, yaw = 0, batch = 0) {
    const g = this.game, P = live(g.pieces);
    const def = g.spells?.defs?.get?.(arsenalId);
    if (!P || !def || !this._slots.length) return null;
    const st = P.createStructure(`sbx.pedestal.${arsenalId}`);
    _p.set(pos.x, pos.y + 0.43, pos.z);
    _q.setFromAxisAngle(_Y, yaw);
    _pc.set(0x8a8278); if (def.color) _pc.lerp(_pc2.set(def.color), 0.25);
    const piece = P.spawnBox({ pos: _p, quat: _q, size: _ps, material: 'stone', structure: st, color: _pc, pattern: 22 });
    if (!piece) { P.structures.delete(st); return null; }
    P.finalizeStructure(st);
    st.count = 1; st.sbx = batch;
    const slot = this._slots.pop();
    const pk = {
      kind: 'pickup', id: `pk${slot}`, arsenalId, name: def.name || arsenalId, batch, piece, st, slot, cool: 0, alive: true, removed: false,
      pos: new THREE.Vector3(pos.x, pos.y + 0.88 + 0.5, pos.z),        // grab point (centre of the turning model)
      top: new THREE.Vector3(pos.x, pos.y + 0.88 + 1.12, pos.z),       // glyph plate (above the model)
      phase: (slot * 1.37) % (Math.PI * 2),
    };
    piece.sbxPickup = pk;
    const cell = this._cellFor(arsenalId);
    this.cellAttr.setXY(slot, (cell % 4) * 0.25, 0.75 - Math.floor(cell / 4) * 0.25);
    this.cellAttr.needsUpdate = true;
    this.list.push(pk);
    this.mesh.count = MAX;
    this.mesh.visible = true;
    return pk;
  }

  remove(pk) {
    if (!pk || pk.removed) return;
    pk.removed = true; pk.alive = false;
    const P = live(this.game.pieces);
    if (P && P.structures.has(pk.st)) P.removeStructure(pk.st);
    this._free(pk);
  }

  _free(pk) {
    const i = this.list.indexOf(pk);
    if (i >= 0) { this.list[i] = this.list[this.list.length - 1]; this.list.pop(); }
    this.mesh.setMatrixAt(pk.slot, ZERO);
    this.mesh.instanceMatrix.needsUpdate = true;
    this._slots.push(pk.slot);
    if (this._modelFor === pk) this._showModel(null);
    if (this.near === pk) this.near = null;
    if (!this.list.length) { this.mesh.visible = false; this._setPrompt(''); }
  }

  clear() { for (const pk of this.list.slice()) this.remove(pk); }

  /** The world was rebuilt: every pedestal is gone. */
  _forgetDead() { for (const pk of this.list.slice()) if (!pk.piece.alive) { pk.alive = false; pk.removed = true; this._free(pk); } }

  // ------------------------------------------------------------------ grab
  grab(pk, side) {
    const g = this.game, ui = live(g.ui);
    if (!pk || !pk.alive || pk.cool > 0 || !ui?.registry) return false;
    const ok = ui.registry.equip(side, pk.arsenalId);
    if (!ok) return false;
    pk.cool = 1;
    this.grabs++;
    try { ui.notifyEquip?.(side, ui.registry.get?.(pk.arsenalId), false); } catch (e) { /* optional */ }
    ui.toast?.(T.pickedUp ? T.pickedUp(side === 'left' ? S.leftHand : S.rightHand, pk.name) : `${pk.name}`, 1.4);
    g.rig?.hands?.[side]?.haptic?.(0.6, 40);
    try { g.audio?.play?.('ui_click', pk.pos, { volume: 0.7 }); } catch (e) { /* optional */ }
    g.vfx?.ring?.(pk.pos, null, { color: 0x9adfff, radius: 0.5, life: 0.35 });
    g.events?.emit?.('sandbox:pickup', { pickup: pk, side, id: pk.arsenalId });
    return true;
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    const L = this.list;
    if (!L.length) { if (this.near) { this.near = null; this._setPrompt(''); } return; }
    const g = this.game, rig = g.rig, head = rig.head;
    this._t += dt;
    let best = null, bd = MODEL_R * MODEL_R;
    for (let i = L.length - 1; i >= 0; i--) {
      const pk = L[i];
      if (!pk.piece.alive || !pk.piece.static) { this.remove(pk); continue; }     // pedestal smashed / knocked over
      if (pk.cool > 0) pk.cool -= dt;
      // billboard plate: yaw to the head, bob
      const bob = Math.sin(this._t * 2.1 + pk.phase) * 0.03;
      _p.copy(pk.top); _p.y += bob;
      _q.setFromAxisAngle(_Y, Math.atan2(head.x - _p.x, head.z - _p.z));
      _m.compose(_p, _q, _s.set(1, 1, 1));
      this.mesh.setMatrixAt(pk.slot, _m);
      const d2 = pk.pos.distanceToSquared(head);
      if (d2 < bd) { bd = d2; best = pk; }
    }
    this.mesh.instanceMatrix.needsUpdate = true;
    this._showModel(best);
    if (this._model) {
      this.holder.position.copy(best.pos);
      this.holder.position.y += Math.sin(this._t * 2.1 + best.phase) * 0.02;
      this.holder.rotation.y += dt * 0.6;
    }
    if (rig.inputBlocked || g.ui?.isMenuOpen?.()) { this._setPrompt(''); return; }
    if (rig.isXR) this._xrGrab();
    else this._desktop();
  }

  _xrGrab() {
    const hands = this.game.rig.hands;
    for (const side of ['right', 'left']) {
      const h = hands[side];
      if (!h || !h.connected) continue;
      const gb = h.buttons.grip;
      if (!gb.fresh) continue;
      let pick = null, bd = GRAB_R * GRAB_R;
      for (const pk of this.list) { const d2 = pk.pos.distanceToSquared(h.pos); if (d2 < bd) { bd = d2; pick = pk; } }
      if (pick && this.grab(pick, side)) gb.consume();
    }
  }

  _desktop() {
    const rig = this.game.rig, o = rig.head, dir = rig.headForward;
    let pick = null, bt = DESK_R;
    for (const pk of this.list) {
      // ray / sphere (grab point, r 0.3) or the plate
      for (let k = 0; k < 2; k++) {
        const c = k ? pk.top : pk.pos;
        _d.subVectors(c, o);
        const t = _d.dot(dir);
        if (t < 0 || t > bt) continue;
        if (_d.lengthSq() - t * t <= RAY_R * RAY_R) { bt = t; pick = pk; }
      }
    }
    this.near = pick;
    const ui = this.game.ui;
    if (ui?.flat?.inputFocused) return;
    this._setPrompt(pick ? `「${pick.name}」 ${T.pickPrompt || 'V：右手に持つ ／ Shift+V：左手に持つ'}` : '');
    const k = rig.flat?.keys;
    const down = !!k && k.has('KeyV');
    const edge = down && !this._keys.v;
    this._keys.v = down;
    if (edge && pick) this.grab(pick, k.has('ShiftLeft') || k.has('ShiftRight') ? 'left' : 'right');
  }

  _setPrompt(text) {
    if (text === this._prompt) return;
    this._prompt = text;
    if (typeof document === 'undefined') return;
    let el = this._el;
    if (!el) {
      if (!text) return;
      el = this._el = document.createElement('div');
      el.className = 'mf-sbx-pickup';
      el.style.cssText = 'position:fixed;left:50%;top:calc(50% + 56px);transform:translateX(-50%);padding:4px 12px;border-radius:6px;'
        + 'background:rgba(10,14,22,.6);color:#fff6d8;font:600 14px/1.45 system-ui,sans-serif;pointer-events:none;z-index:21;white-space:nowrap';
      (this.game.ui?.flat?.hud || document.body).appendChild(el);
    }
    el.textContent = text;
    el.style.display = text ? 'block' : 'none';
  }

  _showModel(pk) {
    if (this._modelFor === pk) return;
    this._modelFor = pk;
    const h = this.holder;
    if (this._model) { h.remove(this._model); this._model = null; }
    h.visible = false;
    if (!pk) return;
    let m = this._models.get(pk.arsenalId);
    if (m === undefined) {
      try { m = this.game.spells?.modelInstance?.(pk.arsenalId) || null; } catch (e) { m = null; }
      if (m) {
        // stand it up (blades / shafts run along -Z of the grip space: point them up), centre it on the grab point
        // and fit it into ~0.85 m (a greatsword and a potion both read)
        const inner = new THREE.Group(), wrap = new THREE.Group();
        inner.rotation.x = Math.PI / 2;
        inner.add(m); wrap.add(inner);
        wrap.updateMatrixWorld(true);
        const box = new THREE.Box3().setFromObject(wrap), c = box.getCenter(new THREE.Vector3()), sz = box.getSize(new THREE.Vector3());
        const k = Math.min(1.4, 0.85 / Math.max(0.05, sz.x, sz.y, sz.z));
        inner.position.sub(c);
        const outer = new THREE.Group();
        outer.add(wrap); wrap.scale.setScalar(k);
        m = outer;
      }
      if (this._models.size > 12) this._models.clear();
      this._models.set(pk.arsenalId, m);
    }
    if (!m) return;
    this._model = m;
    h.add(m);
    h.visible = true;
  }
}

// ------------------------------------------------------------------------------------------------ racks
const RACK_STEP = 0.7;
/** Register 'core:rack.<sub>' for every weapon sub-tab that has entries (idempotent). */
export function registerRacks(reg) {
  const cat = reg.categories().find((c) => c.id === 'weapon');
  if (!cat) return 0;
  let n = 0;
  for (const sub of cat.subs) {
    const list = reg.list('weapon', sub.id).filter((e) => e.arsenalId);
    if (!list.length || reg.get(`core:rack.${sub.id}`)) continue;
    const id = `core:rack.${sub.id}`;
    if (id.length > 40) continue;
    reg.register({
      id, cat: 'weapon', sub: sub.id, name: `${sub.name}の武器棚`, glyph: '棚', desc: `${sub.name}の先頭5つを台座に並べる`,
      source: 'custom', rack: sub.id, override: true,
      footprint: { shape: 'box', sx: 3.4, sz: 0.6, h: 1.6 }, cost: { pieces: 5, pickups: 5 },
      place: { snap: 'ground', face: 'player', front: '+z', pad: 'nature', maxCount: 2 },
      uses: ['count'], net: 'pieces',
      spawn: (ctx, pos, yaw) => {
        const pk = ctx.sandbox?.pickups, t = ctx.game.terrain;
        if (!pk) return null;
        const ids = ctx.sandbox.registry.list('weapon', sub.id).filter((e) => e.arsenalId).slice(0, 5);
        const out = [], cx = Math.cos(yaw), sx = Math.sin(yaw);
        for (let i = 0; i < ids.length; i++) {
          const u = (i - (ids.length - 1) / 2) * RACK_STEP;
          const x = pos.x + cx * u, z = pos.z - sx * u;
          const y = t ? t.heightAt(x, z) : pos.y;
          const p = pk.add(ids[i].arsenalId, _p.set(x, y, z), yaw, ctx.batch);
          if (p) out.push(p);
        }
        return out.length ? out : null;
      },
    });
    n++;
  }
  return n;
}
