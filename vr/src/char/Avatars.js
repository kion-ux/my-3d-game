// game.avatars — realistic human avatars (CONTRACTS section 14): rival mages, remote players, NPCs.
//
// Assets come from tools/build-characters.mjs (npm run build:chars): CC0 MakeHuman-derived bodies with detailed
// faces (eyes, lids, brows, lashes, teeth, tongue, ears), hair, tailored mage outfits and real textures, rigged to a
// 57-bone skeleton, three LODs per preset (public/models/char/, see its LICENSE.md). Each preset lazy-loads only its
// own files; an avatar is usable at once (placeholder silhouette until loaded).
//
//   avatars.presets -> [{ id, name (ja), title, gender, age, build, height, colors }]   (8 duel rivals + apprentice)
//   avatars.preload(ids?) -> Promise          avatars.create({ preset | seed, height, colors, name, lod }) -> Avatar
//   avatars.update(dt, gdt)                   avatars.stats() -> { avatars, drawCalls, tris, ms, lod0, lod1, lod2 }
//   avatars.pose(avatar) -> bool              force one pose update now (hidden avatars are skipped per frame)
//   create({ ..., local: true })              the local player's own body: no LOD0 slot, detail textures preloaded
// Avatar API: see src/char/avatar/Avatar.js. LODs (with hysteresis): LOD0 (4 draw calls) within ~6 m for at most
// MAX_LOD0 avatars, LOD1 (1 draw call) to ~17 m, LOD2 (1 draw call) beyond; off-screen avatars are not posed.
import * as THREE from 'three';
import { installArms } from './avatar/armProvider.js';
import { MANIFEST, CharAsset } from './avatar/assets.js';
import { Avatar } from './avatar/Avatar.js';

const NEAR = 6, NEAR_OUT = 7.2, MID = 17, MID_OUT = 19.5;
const _frustum = new THREE.Frustum(), _pm = new THREE.Matrix4(), _sphere = new THREE.Sphere(), _cam = new THREE.Vector3();

export class Avatars {
  constructor(game) {
    this.game = game;
    this.list = [];
    this.presets = MANIFEST.presets.map((p) => ({ id: p.id, name: p.name, title: p.title, gender: p.gender, age: p.age, build: p.build, height: p.height, colors: p.colors }));
    this._byId = new Map(MANIFEST.presets.map((p) => [p.id, p]));
    this._assets = new Map();
    this._near = [];
    this._stats = { avatars: 0, drawCalls: 0, tris: 0, ms: 0, lod0: 0, lod1: 0, lod2: 0 };
    this.tier = 'quest'; this.a2c = false; this.maxLod0 = 4; this.lodScale = 1;
    this._frame = 0;
  }

  init(scene) {
    this.scene = scene;
    const q = this.game.qualityName;
    this.tier = q === 'high' || q === 'low' ? q : 'quest';
    this.maxLod0 = this.tier === 'low' ? 2 : 4;
    this.lodScale = this.tier === 'low' ? 0.7 : 1;
    try { this.a2c = !!this.game.renderer?.getContext?.().getContextAttributes?.().antialias; } catch (e) { this.a2c = false; }
    // the local player's own body (dismemberment on a lethal cut) must be ready before the first fight
    this._armsOff = this.game.settings?.realArms === false;
    try { if (/[?&]arms=builtin\b/.test(globalThis.location?.search || '')) this._armsOff = true; } catch (e) { /* no location */ }
    this._useOwn(this._preset(this.game.settings?.avatar));
  }

  /** Preload the local player's body preset and cut the first-person arms from it (built-in arms = fallback). */
  _useOwn(own) {
    if (!own || own.id === this._ownId) return;
    this._ownId = own.id;
    const a = this._asset(own);
    a.promise.then(() => a.requestLod0()).catch(() => {});
    if (!this._armsOff) this.armsReady = installArms(this.game, own.id);
  }

  _preset(ref, seed) {
    const P = MANIFEST.presets;
    if (ref && typeof ref === 'object') ref = ref.id ?? ref.preset;      // preset object or settings.avatar { preset, colors }
    if (typeof ref === 'string' && this._byId.has(ref)) return this._byId.get(ref);
    if (Number.isInteger(ref)) return P[((ref % P.length) + P.length) % P.length];
    if (seed !== undefined && seed !== null) {
      let h = 2166136261;
      for (const ch of String(seed)) { h ^= ch.charCodeAt(0); h = Math.imul(h, 16777619); }
      return P[(h >>> 0) % P.length];
    }
    return this._byId.get('apprentice') || P[0];
  }

  _asset(preset) {
    let a = this._assets.get(preset.id);
    if (!a || a.state === 'disposed') { a = new CharAsset(preset, this.tier); this._assets.set(preset.id, a); }
    return a;
  }

  /** Load presets ahead of time (all when ids is omitted). withLod0 also fetches the close-up textures. */
  preload(ids, withLod0 = false) {
    const list = (ids && ids.length ? ids : MANIFEST.presets.map((p) => p.id)).map((id) => this._preset(id)).filter(Boolean);
    return Promise.all(list.map((p) => { const a = this._asset(p); if (withLod0) a.requestLod0(); return a.promise; }));
  }

  /** opts: { preset (id | index | preset object) | seed, height (m), colors, name, lod (force 0..2) }. */
  create(opts = {}) {
    const preset = this._preset(opts.preset, opts.seed);
    if (!preset) return null;
    const asset = this._asset(preset);
    asset.refs++;
    const av = new Avatar(this, preset, asset, opts);
    this.list.push(av);
    (opts.parent || this.scene)?.add(av.root);
    // close-up avatars (forced LOD0, the local player's own body) fetch their detail textures right away
    if (av.lodForced === 0 || av.local) asset.promise.then(() => { if (!av._disposed) asset.requestLod0(); }).catch(() => {});
    return av;
  }

  /**
   * Force one pose update right now (hidden avatars are not updated per frame): after setTransform / setHead etc.
   * the bones, the LOD and bake() match the current state. Returns false while the model is still loading.
   */
  pose(av) {
    if (!av || !av.loaded || av._disposed) return false;
    const want = av.lodForced >= 0 ? av.lodForced : av.local ? 0 : av.lod;
    if (want !== av.lod || (want === 0 && !av.meshes.lod0)) av._applyLod(want);
    av._lastPos.copy(av.pos); av._hasLast = true;
    if (av._stale) av.vel.set(0, 0, 0);
    av._update(0, true);
    av._stale = false;
    av._ensureWorld();
    return true;
  }

  _removed(av) {
    const i = this.list.indexOf(av);
    if (i >= 0) this.list.splice(i, 1);
    const a = av.asset;
    if (a && --a.refs <= 0 && !(a._armRefs > 0) && a.id !== this._ownId && this.list.every((o) => o.asset !== a)) {
      // free the GPU resources of presets nobody uses any more (reloaded on demand)
      a.refs = 0;
      if (a.state === 'ready') { a.dispose(); this._assets.delete(a.id); }
    }
  }

  update(dt, gdt) {
    const t0 = performance.now();
    const step = gdt ?? dt;
    const list = this.list, cam = this.game.camera, st = this._stats;
    this._frame++;
    // the player picked another body in the settings: preload it and swap the first-person arms
    if ((this._frame & 63) === 0) { const own = this._preset(this.game.settings?.avatar); if (own && own.id !== this._ownId) this._useOwn(own); }
    let haveCam = false;
    if (cam) {
      _cam.setFromMatrixPosition(cam.matrixWorld);
      _pm.multiplyMatrices(cam.projectionMatrix, cam.matrixWorldInverse);
      _frustum.setFromProjectionMatrix(_pm);
      haveCam = true;
    }
    // distances, culling, LOD0 candidates (nearest first)
    const near = this._near; near.length = 0;
    const k = this.lodScale;
    for (let i = 0; i < list.length; i++) {
      const av = list[i];
      if (!av.visible) { av._want = av.lod; continue; }         // hidden avatars cost nothing (see pose())
      const h = av.preset.height * av.scale;
      _sphere.center.copy(av.pos); _sphere.center.y += h * 0.5; _sphere.radius = h * 0.95 + 0.4;
      av.dist = haveCam ? _sphere.center.distanceTo(_cam) : 0;
      const culled = haveCam && av.visible && !_frustum.intersectsSphere(_sphere);
      if (culled !== av.culled) { av.culled = culled; av._applyVisibility(); }
      let want = av.lodForced;
      if (want < 0) {
        const d = av.dist;
        want = av.lod === 0 ? (d < NEAR_OUT * k ? 0 : d < MID * k ? 1 : 2) : av.lod === 1 ? (d < NEAR * k ? 0 : d < MID_OUT * k ? 1 : 2) : (d < NEAR * k ? 0 : d < MID * k ? 1 : 2);
      }
      av._want = want;
      if (av.local) want = av._want = 0;                          // the player's own body: always close, no LOD0 slot
      else if (want === 0 && !culled && av.lodForced < 0) {
        let j = near.length; near.push(av);
        while (j > 0 && near[j - 1].dist > av.dist) { near[j] = near[j - 1]; j--; }
        near[j] = av;
      }
    }
    for (let i = this.maxLod0; i < near.length; i++) near[i]._want = 1;
    st.avatars = list.length; st.drawCalls = 0; st.tris = 0; st.lod0 = st.lod1 = st.lod2 = 0;
    for (let i = 0; i < list.length; i++) {
      const av = list[i];
      if (!av.visible) { av._stale = true; av._hasLast = false; continue; }
      av._stale = false;
      if (av.loaded && (av._want !== av.lod || (av._want === 0 && !av.meshes.lod0))) av._applyLod(av._want);
      // distant avatars are posed every other frame, off-screen ones not at all
      const shown = av.visible && !av.culled && av.fade > 0.001;
      const full = shown && (av.lod < 2 || ((this._frame + i) & 1) === 0);
      av._update(av.lod === 2 && full ? step * 2 : step, full);
      if (shown) {
        if (!av.loaded) { st.drawCalls++; st.tris += 364; continue; }
        const info = av.preset.lods[av.lod];
        st.drawCalls += av.lod === 0 ? 4 : 1; st.tris += info.tris;
        for (let c = 0; c < 5; c++) if (av._stumps[c]) st.drawCalls++;
        if (av.lod === 0) st.lod0++; else if (av.lod === 1) st.lod1++; else st.lod2++;
      }
    }
    st.ms += (performance.now() - t0 - st.ms) * 0.1;
  }

  stats() { return this._stats; }
}
