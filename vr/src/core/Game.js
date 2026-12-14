// Central orchestrator: owns renderer/scene/rig, loads every system, runs the frame in a fixed
// order, exposes the debug/test API (window.__game). See docs/CONTRACTS.md for system APIs.
import * as THREE from 'three';
import { Events } from './Events.js';
import { PerfGuard } from './PerfGuard.js';
import { Rig } from './Rig.js';
import { makeRng } from './math.js';
import { QUALITY, detectQuality, DEFAULT_SETTINGS, VERSION, applyWorldProfile, DEFAULT_WORLD } from './config.js';
import { UploadMeter } from './uploadMeter.js';
import { Physics } from '../physics/Physics.js';
import { Terrain } from '../world/Terrain.js';
import { Player } from '../player/Player.js';
import { WorldFX } from '../magic/WorldFX.js';
import { SHARED } from '../world/skyShared.js';

/**
 * Systems loaded dynamically (fault tolerant: a broken module is reported and replaced by a no-op
 * so the rest of the game still runs). [property, module path, export name]
 * Order here = construction/init order.
 */
const SYSTEMS = [
  ['sky', '../world/Sky.js', 'Sky'],
  ['water', '../world/Water.js', 'Water'],
  ['grass', '../world/Grass.js', 'Grass'],
  ['particles', '../fx/Particles.js', 'Particles'],
  ['vfx', '../fx/VFX.js', 'VFX'],
  ['audio', '../fx/Audio.js', 'Audio'],
  ['pieces', '../destruct/Pieces.js', 'Pieces'],
  ['fire', '../world/Fire.js', 'Fire'],
  ['worldgen', '../world/WorldGen.js', 'WorldGen'],
  ['world', '../world/World.js', 'World'],
  ['far', '../world/Far.js', 'Far'],
  ['projectiles', '../magic/Projectiles.js', 'Projectiles'],
  ['spells', '../magic/Spells.js', 'Spells'],
  ['telekinesis', '../magic/Telekinesis.js', 'Telekinesis'],
  ['avatars', '../char/Avatars.js', 'Avatars'],
  ['arms', '../char/Arms.js', 'Arms'],
  ['sever', '../sever/Sever.js', 'Sever'],
  ['gore', '../gore/Gore.js', 'Gore'],
  ['actors', '../actors/Actors.js', 'Actors'],
  ['wilds', '../world/Wilds.js', 'Wilds'],
  ['sites', '../world/EncounterSites.js', 'EncounterSites'],
  ['arsenal', '../arsenal/index.js', 'Arsenal'],
  ['music', '../fx/Music.js', 'Music'],
  ['progress', '../meta/Progress.js', 'Progress'],
  ['net', '../net/Net.js', 'Net'],
  ['modes', '../modes/Modes.js', 'Modes'],
  ['sandbox', '../sandbox/Sandbox.js', 'Sandbox'],
  ['ui', '../ui/UI.js', 'UI'],
];
// Japanese loading-screen labels per system (the player never sees the internal ids)
const SYSTEM_LABELS = {
  sky: '空', water: '水', grass: '草木', particles: 'エフェクト', vfx: 'エフェクト', audio: 'サウンド', pieces: '破壊システム',
  fire: '炎', worldgen: '世界', projectiles: '魔法', spells: '魔法', telekinesis: '念動', avatars: '人物モデル', arms: '腕',
  sever: '切断システム', gore: '流血表現', actors: '敵', arsenal: '武具庫', music: '音楽', progress: '記録', net: '通信', modes: 'ゲームモード', ui: 'メニュー',
  world: '世界', far: '遠景', wilds: '野営地', sites: '遭遇地',
  sandbox: 'サンドボックス',
};
// Explicit import map so Vite can bundle every system (dynamic imports with variable paths are not bundled).
const LOADERS = {
  '../sever/Sever.js': () => import('../sever/Sever.js'),
  '../gore/Gore.js': () => import('../gore/Gore.js'),
  '../world/Sky.js': () => import('../world/Sky.js'),
  '../world/Water.js': () => import('../world/Water.js'),
  '../world/Grass.js': () => import('../world/Grass.js'),
  '../fx/Particles.js': () => import('../fx/Particles.js'),
  '../fx/VFX.js': () => import('../fx/VFX.js'),
  '../fx/Audio.js': () => import('../fx/Audio.js'),
  '../destruct/Pieces.js': () => import('../destruct/Pieces.js'),
  '../world/Fire.js': () => import('../world/Fire.js'),
  '../world/WorldGen.js': () => import('../world/WorldGen.js'),
  '../world/World.js': () => import('../world/World.js'),
  '../world/Far.js': () => import('../world/Far.js'),
  '../world/Wilds.js': () => import('../world/Wilds.js'),
  '../world/EncounterSites.js': () => import('../world/EncounterSites.js'),
  '../magic/Projectiles.js': () => import('../magic/Projectiles.js'),
  '../magic/Spells.js': () => import('../magic/Spells.js'),
  '../magic/Telekinesis.js': () => import('../magic/Telekinesis.js'),
  '../char/Avatars.js': () => import('../char/Avatars.js'),
  '../char/Arms.js': () => import('../char/Arms.js'),
  '../actors/Actors.js': () => import('../actors/Actors.js'),
  '../arsenal/index.js': () => import('../arsenal/index.js'),
  '../fx/Music.js': () => import('../fx/Music.js'),
  '../meta/Progress.js': () => import('../meta/Progress.js'),
  '../net/Net.js': () => import('../net/Net.js'),
  '../modes/Modes.js': () => import('../modes/Modes.js'),
  '../sandbox/Sandbox.js': () => import('../sandbox/Sandbox.js'),
  '../ui/UI.js': () => import('../ui/UI.js'),
};

/** Proxy that swallows any call/property access: stands in for a system that failed to load. */
function makeNullSystem(name) {
  const handler = {
    get(target, prop) {
      if (prop === '__null') return true;
      if (prop === 'name') return name;
      if (prop === Symbol.toPrimitive) return () => `[null ${name}]`;
      if (prop === 'then') return undefined;
      return proxy;
    },
    apply() { return undefined; },
  };
  const proxy = new Proxy(function () {}, handler);
  return proxy;
}

export class Game {
  constructor(params) {
    this.params = params;
    // world profile ('classic' | 'open') first: it mutates config WORLD before any system is constructed
    this.worldProfile = applyWorldProfile(params.get('world') || DEFAULT_WORLD);
    this.version = VERSION;
    this.errors = [];
    this._errCounts = new Map();   // reportError dedupe: message -> occurrences
    this.xrHidden = false;         // XR session not visible (system menu / headset off): simulation frozen
    // per-frame system runner, created once (Game.frame must not allocate closures every frame)
    this._runSys = (name, sys, method, a, b) => {
      try { sys[method](a, b); } catch (e) { this.reportError(name, e); }
    };
    this.settings = loadSettings();
    this.qualityName = detectQuality(params, this.settings);
    this.quality = QUALITY[this.qualityName];
    this.seed = params.has('seed') ? (+params.get('seed') >>> 0) : 20261204;
    this.rng = makeRng(this.seed);
    this.time = { now: 0, dt: 0, real: 0, frame: 0, scale: 1, paused: false };
    this.events = new Events(this);
    // VR frame-rate guard: only when the quality is left on 'auto' (see PerfGuard.js)
    this.perfGuard = new PerfGuard(this, !params.has('quality') && (!this.settings.quality || this.settings.quality === 'auto'));
    this.friendlyFire = false;
    this.testMode = params.has('test');
    this.manualStep = false;           // tests can drive frames with __game.step()
    this.systems = {};
    this.frameMs = 0;
    this._combatants = [];
    this._fpsAcc = 0; this._fpsFrames = 0; this.fps = 0;
    this._slow = { t: 0, dur: 0, scale: 1 };   // decisive-moment slow motion (see slowMo)
    this.uploadMeter = new UploadMeter();       // GPU bytes queued by streaming code per frame (__game.uploadBytes)
    this._freezeT = null;                       // __game.freezeTime: pinned shader time (null = live)
    // physics step timing (__game.stepExcess): this frame's step ms + a ring of the previous frames' step ms
    this._stepMs = 0;
    this._stepRing = new Float32Array(61);
    this._stepSorted = new Float32Array(60);
    this._stepN = 0;
  }

  /**
   * Decisive-moment slow motion: the simulation runs at `scale` for `seconds` (real time) and eases back to normal.
   * Head and hands stay real-time (only the simulation dt is scaled). Ignored in online matches.
   */
  slowMo(seconds = 1, scale = 0.25) {
    if (this.modes?.current?.id === 'online') return;
    const s = this._slow;
    if (s.t > 0 && s.scale <= scale) { s.t = Math.max(s.t, seconds); s.dur = Math.max(s.dur, seconds); return; }
    s.t = s.dur = seconds; s.scale = scale;
    try { this.music?.stinger?.('slowmo'); } catch (e) { /* ignore */ }
  }

  reportError(where, e) {
    const msg = `${where}: ${e && e.message ? e.message : e}`;
    // dedupe: a system that throws every frame logs its first occurrence and then every 600th (~8 s at 72 Hz)
    const n = (this._errCounts.get(msg) || 0) + 1;
    if (this._errCounts.size < 1000 || n > 1) this._errCounts.set(msg, n);
    if (n === 1 && this.errors.length < 200) this.errors.push(msg);
    if (n !== 1 && n % 600 !== 0) return;
    console.error('[MAGIA]', n > 1 ? `${msg} (x${n})` : msg, e && e.stack ? e.stack.split('\n').slice(0, 4).join('\n') : '');
  }

  async init(onProgress = () => {}) {
    // ---------------------------------------------------------------- renderer
    const r = this.renderer = new THREE.WebGLRenderer({ antialias: this.quality.msaa, powerPreference: 'high-performance', stencil: false });
    r.setPixelRatio(Math.min(devicePixelRatio, 2));
    r.setSize(innerWidth, innerHeight);
    r.xr.enabled = true;
    r.xr.setReferenceSpaceType('local-floor');
    r.xr.setFramebufferScaleFactor(this.quality.framebufferScale);
    r.toneMapping = THREE.NoToneMapping;
    document.body.appendChild(r.domElement);
    addEventListener('resize', () => {
      if (r.xr.isPresenting) return;
      r.setSize(innerWidth, innerHeight);
      this.camera.aspect = innerWidth / innerHeight; this.camera.updateProjectionMatrix();
    });
    this.scene = new THREE.Scene();
    this.scene.background = new THREE.Color(0x9cc7e8);
    this.scene.fog = new THREE.Fog(0x9cc7e8, 40, 150);
    this.rig = new Rig(this);
    this.camera = this.rig.camera;
    this.rig.init(this.scene);
    onProgress(0.1, '物理エンジン');
    // ---------------------------------------------------------------- core systems
    this.physics = new Physics(this);
    await this.physics.init();
    this.terrain = new Terrain(this);
    this.terrain.init(this.scene);
    this.player = new Player(this);
    this.worldFX = new WorldFX(this);
    // ---------------------------------------------------------------- pluggable systems
    let k = 0;
    for (const [prop, path, exportName] of SYSTEMS) {
      onProgress(0.15 + 0.55 * (k++ / SYSTEMS.length), SYSTEM_LABELS[prop] || 'システム');
      let sys;
      try {
        const mod = await LOADERS[path]();
        const Cls = mod[exportName];
        if (!Cls) throw new Error(`export ${exportName} missing`);
        sys = new Cls(this);
      } catch (e) {
        this.reportError(`load ${path}`, e);
        sys = makeNullSystem(prop);
      }
      this[prop] = sys;
      this.systems[prop] = sys;
    }
    // init in order (each init may rely on earlier systems existing)
    for (const [prop] of SYSTEMS) {
      const sys = this[prop];
      if (sys.__null || typeof sys.init !== 'function') continue;
      try { await sys.init(this.scene); } catch (e) { this.reportError(`init ${prop}`, e); this[prop] = makeNullSystem(prop); }
    }
    onProgress(0.75, '世界生成');
    // ---------------------------------------------------------------- world
    try {
      if (this.worldgen.__null) this.terrain.generate(this.terrain.defaultGenerator(this.seed));
      else await this.worldgen.build(this.seed);
    } catch (e) {
      this.reportError('worldgen.build', e);
      this.terrain.generate(this.terrain.defaultGenerator(this.seed));
    }
    this.terrain.update();
    this.player.init();
    onProgress(0.9, 'シェーダー準備');
    try { this.renderer.compile(this.scene, this.camera); } catch (e) { this.reportError('compile', e); }
    // first mode
    try { this.modes.start(this.params.get('mode') || 'title'); } catch (e) { this.reportError('modes.start', e); }
    onProgress(1, '');
    this._installDebug();
    this.timer = new THREE.Timer();
    this.renderer.setAnimationLoop((t, frame) => this._loop(t, frame));
  }

  wantsPointerLock() { return !this.ui?.isMenuOpen?.(); }

  _loop(t, frame) {
    if (this.manualStep) { this.render(); return; }
    this.timer.update(t);
    const dt = Math.min(this.timer.getDelta(), 1 / 25);
    this.frame(dt, frame);
  }

  /** One full game frame. dt = real seconds. noRender: simulate only (__game.step batches). */
  frame(dt, xrFrame, noRender = false) {
    const t0 = performance.now();
    this.uploadMeter.begin();
    const time = this.time;
    time.real += dt;
    let slow = 1;
    if (this._slow.t > 0) {
      const s = this._slow;
      s.t -= dt;
      // hold the slow scale, then ease back to 1 over the last 35 % of the duration
      const k = Math.max(0, s.t) / (s.dur || 1);
      slow = k > 0.35 ? s.scale : s.scale + (1 - s.scale) * (1 - k / 0.35);
    }
    time.slow = slow;
    const gdt = (time.paused || this.xrHidden) ? 0 : dt * time.scale * slow;
    time.dt = gdt;
    time.now += gdt;
    time.frame++;
    // no per-frame closures: _run(label, system, method, a, b) calls system[method](a, b) inside a try
    const R = this._runSys;
    R('rig', this.rig, 'update', dt, xrFrame);
    R('ui.update', this.ui, 'update', dt);
    R('sandbox', this.sandbox, 'update', dt);   // placer input right after the menu pointers, before gameplay reads the hands
    if (gdt > 0) {
      R('player', this.player, 'update', gdt);
      R('spells', this.spells, 'update', gdt);
      R('telekinesis', this.telekinesis, 'update', gdt);
      R('actors', this.actors, 'update', gdt);
      R('projectiles', this.projectiles, 'update', gdt);
      R('modes', this.modes, 'update', gdt);
      R('wilds', this.wilds, 'update', gdt);
      R('sites', this.sites, 'update', gdt);
      R('progress', this.progress, 'update', gdt);
      R('worldFX', this.worldFX, 'update', gdt);
      R('sever', this.sever, 'update', gdt);
      R('gore', this.gore, 'update', gdt);
    }
    R('net', this.net, 'update', dt);
    this._stepMs = 0;
    if (gdt > 0) {
      const ts = performance.now();
      this.physics.step(gdt);
      this._stepMs = performance.now() - ts;
      this._stepRing[this._stepN++ % 61] = this._stepMs;
      R('pieces.postStep', this.pieces, 'postStep', gdt);
      R('actors.postStep', this.actors, 'postStep', gdt);
      R('sever.postStep', this.sever, 'postStep', gdt);
      R('projectiles.postStep', this.projectiles, 'postStep', gdt);
    }
    R('terrain', this.terrain, 'update');
    R('world', this.world, 'update', dt);
    R('far', this.far, 'update', dt);
    R('fire', this.fire, 'update', gdt);
    R('grass', this.grass, 'update', dt);
    R('water', this.water, 'update', dt);
    const frozen = this._freezeT !== null;
    R('particles', this.particles, 'update', frozen ? 0 : gdt);
    R('vfx', this.vfx, 'update', frozen ? 0 : gdt, dt);
    R('sky', this.sky, 'update', dt);
    R('audio', this.audio, 'update', dt);
    R('music', this.music, 'update', dt);
    R('ui.lateUpdate', this.ui, 'lateUpdate', dt);
    R('avatars', this.avatars, 'update', dt, gdt);
    R('arms', this.arms, 'update', dt);
    R('perfGuard', this.perfGuard, 'update', dt);
    if (frozen) SHARED.uTime.value = this._freezeT;   // grass sway, water scroll, sky clouds, ripples pinned
    if (!noRender) this.render();
    else if (this.scene.matrixWorldAutoUpdate) this.scene.updateMatrixWorld();   // what render() would have done
    this.rig.endFrame();
    this.frameMs = performance.now() - t0;
    this._fpsAcc += dt; this._fpsFrames++;
    if (this._fpsAcc >= 1) { this.fps = this._fpsFrames / this._fpsAcc; this._fpsAcc = 0; this._fpsFrames = 0; }
  }

  render() {
    try { this.renderer.render(this.scene, this.camera); } catch (e) { this.reportError('render', e); }
  }

  /** All living combatants (player, actors, remote players). Reused array: do not keep. */
  combatants() {
    const out = this._combatants; out.length = 0;
    if (this.player && this.player.alive) out.push(this.player);
    const list = this.actors?.list;
    if (Array.isArray(list)) for (const a of list) if (a.alive) out.push(a);
    const remotes = this.net?.remotes;
    if (Array.isArray(remotes)) for (const r of remotes) if (r.alive) out.push(r);
    return out;
  }

  isHostile(a, b) {
    if (!a || !b || a === b) return false;
    if (this.friendlyFire) return true;
    return a.team !== b.team;
  }

  saveSettings() { try { localStorage.setItem('magia-settings', JSON.stringify(this.settings)); } catch (e) { /* ignore */ } }

  // ------------------------------------------------------------------ debug / test API
  _installDebug() {
    const g = this;
    window.__game = {
      game: g,
      THREE,
      errors: g.errors,
      get sandbox() { return g.sandbox; },
      /**
       * Run n frames synchronously with fixed dt (tests). Stops the realtime loop while active. render = false stubs
       * rendering for every frame but the last (fast game-time routes: the fly loops cost CPU time, not SwiftShader
       * time); the default renders every frame as before (render-time-clocked visuals such as the arms' smoothing
       * and the HUD fades only advance when a frame is rendered).
       */
      step(n = 1, dt = 1 / 72, render = true) {
        g.manualStep = true;
        for (let i = 0; i < n; i++) g.frame(dt, undefined, render === false && i < n - 1);
        return g.time.frame;
      },
      /**
       * Pin shader time (grass sway, water scroll, sky clouds, ripples) to t and stop particle / effect simulation;
       * null = live again. The simulation itself keeps running (pause it with game.time.paused for still shots).
       */
      freezeTime(t) {
        const pg = g.perfGuard, was = g._freezeT !== null;
        g._freezeT = t === null || t === undefined ? null : +t;
        if (g._freezeT !== null) {
          SHARED.uTime.value = g._freezeT;
          if (!was && pg) { g._pgEnabled = pg.enabled; pg.enabled = false; }   // no quality steps while frozen
        } else if (was && pg) pg.enabled = g._pgEnabled;
        return g._freezeT;
      },
      /**
       * Place the player at (x, y, z) with horizontal velocity (vx, vz) WITHOUT teleport semantics (no ground snap
       * when y is given, no yaw change, no veil / hand reset): streaming tests move the player continuously.
       * y null / undefined = on the ground.
       */
      move(x, y, z, vx = 0, vz = 0) {
        const p = g.player, rig = g.rig;
        const ny = y === null || y === undefined ? g.terrain.heightAt(x, z) + 0.05 : y;
        const dx = x - p.position.x, dy = ny - p.position.y, dz = z - p.position.z;
        p.position.set(x, ny, z);
        p.velocity.set(vx, p.velocity.y, vz);
        rig.dolly.position.x += dx; rig.dolly.position.y += dy; rig.dolly.position.z += dz;
        rig.dolly.updateMatrixWorld(true);
        if (typeof p._placeBody === 'function') p._placeBody(true);
        return p.position.toArray();
      },
      /** CPU ms of this frame's world streaming work (terrain, world, far, grass, shade; 0 where not implemented). */
      streamMs() {
        const v = (o) => (o && !o.__null && typeof o.lastMs === 'number' ? o.lastMs : 0);
        return v(g.terrain) + v(g.world) + v(g.far) + v(g.grass) + v(g.terrain?.shade);
      },
      /** This frame's physics step ms over the median of the previous 60 steps (>= 0; 0 on frames without a step). */
      stepExcess() {
        const n = Math.min(60, g._stepN - 1);
        if (g._stepMs <= 0 || n < 1) return 0;
        const R = g._stepRing, S = g._stepSorted.subarray(0, n), last = (g._stepN - 1) % 61;
        for (let k = 0; k < n; k++) S[k] = R[(last - 1 - k + 61) % 61];
        S.sort();
        const med = n & 1 ? S[n >> 1] : 0.5 * (S[(n >> 1) - 1] + S[n >> 1]);
        return Math.max(0, g._stepMs - med);
      },
      /** GPU bytes queued for upload by streaming code in the last frame (game.uploadMeter). */
      uploadBytes() { return g.uploadMeter.bytes; },
      resume() { g.manualStep = false; },
      state() {
        const p = g.player;
        return {
          frame: g.time.frame, now: g.time.now, fps: g.fps, frameMs: g.frameMs, errors: g.errors.length,
          mode: g.modes?.current?.id ?? null,
          player: { pos: p.position.toArray(), hp: p.hp, mana: p.mana, ult: p.ult, alive: p.alive, grounded: p.grounded },
          physics: g.physics.stats(),
          pieces: g.pieces?.stats?.() ?? null,
          actors: Array.isArray(g.actors?.list) ? g.actors.list.length : null,
          draw: { calls: g.renderer.info.render.calls, tris: g.renderer.info.render.triangles, programs: g.renderer.info.programs?.length },
          xr: g.renderer.xr.isPresenting,
        };
      },
      /** Point the (flat) camera: yaw/pitch radians. */
      look(yaw, pitch = 0) { g.rig.flat.yaw = yaw; g.rig.flat.pitch = pitch; },
      teleport(x, y, z, yaw) { g.player.teleport(new THREE.Vector3(x, y, z), yaw); },
      /** Simulate flat input: keys = Set codes, mouse = [l, m, r]. */
      press(code, down = true) { if (down) g.rig.flat.keys.add(code); else g.rig.flat.keys.delete(code); },
      mouse(button, down = true) { g.rig.flat.mouse[button] = down; },
      swing(dx, dy) { g.rig.flat.mdx += dx; g.rig.flat.mdy += dy; },
      /** Map switch for tests / tools (sandbox SB1): setLayout(id) rebuilds now on that layout and respawns the player. */
      worldgen: {
        setLayout(id) { return g.worldgen?.switchLayout ? g.worldgen.switchLayout(id) : false; },
        get layout() { return g.worldgen?.builtLayout ?? null; },
        reset(opts) { return g.worldgen?.resetWorld ? g.worldgen.resetWorld(opts) : null; },
      },
    };
  }
}

function loadSettings() {
  let s = {};
  try { s = JSON.parse(localStorage.getItem('magia-settings') || '{}'); } catch (e) { s = {}; }
  // gore level migration: old saves only have the legacy settings.dismember ('full' | 'magic' | 'off')
  if (s && s.gore === undefined && typeof s.dismember === 'string') s.gore = s.dismember === 'off' || s.dismember === 'magic' ? s.dismember : 'standard';
  return Object.assign({}, DEFAULT_SETTINGS, s);
}
