// World generation: the island terrain (plaza, rolling hills rising into sea cliffs on the north / west, a beach
// on the south-east, a river from a tarn to the sea, paths, fields) and the destructible village built from the
// blueprints in ./blueprints. Fully deterministic from the seed (makeRng / hash noise only, never Math.random):
// online peers generate the identical world. Quality tiers change only the piece granularity of each structure
// and the number of small village props - the terrain, all major structures and the scattered vegetation / rocks
// (trees, pines, boulders, bushes: PvP cover) are the same on every tier. Each scatter pass has its own rng stream,
// tier-gated props still draw their randomness, reserve their space and consume their instance seed, so nothing a
// tier skips can shift anything placed after it.
// Public API: docs/CONTRACTS.md section 12 (+ additions listed at the bottom of this header).
//   build(seed)  spawnBlueprint(name, pos, yaw, opts)  reset()  rebuildNear(pos, r)
//   spawnPoints { player, duel[2], pveEnemy[], online[], title }  arenaCenter  titleView { pos, yaw }
// Additions: instances (stored blueprint instances), anchors { name: Vector3 }, info (river / bridge / fields),
//   stats { pieces, hulls, loose, buildMs, resetMs, byName }, blueprintNames, events 'world:built' / 'world:reset'.
// World layouts (sandbox design 2.1, docs/CONTRACTS.md "World layouts and reset"): build(seed) builds the layout named by
//   `layout` ('village' = the island village below, 'arena' = the colosseum of ./layouts/arena.js, mods: registerLayout);
//   setLayout(id) -> changed, switchLayout(id) (rebuild now + respawn the player), builtLayout, layoutDef, layoutInfo
//   { buildings, water, floorY, maxDig }, layoutPoints { player, duel, pveEnemy, online, gates, center, floorR, dojo }.
// Reset (sandbox design 2.6): resetWorld({ terrain, structures, debris, spawned, actors, center, r }) -> { ms, cells,
//   structures, pieces, actors }; resetTerrain(center, r), resetStructures(center, r); reset() / rebuildNear(pos, r)
//   keep their meaning (everything / local repair incl. spawned things).
import * as THREE from 'three';
import { clamp01, lerp, smoothstep, fbm2, makeRng, DEG, TAU } from '../core/math.js';
import { WORLD } from '../core/config.js';
import { SOIL } from './Terrain.js';
import { BLUEPRINTS, Builder, DETAIL } from './blueprints/index.js';
import { LAYOUTS, registerLayout } from './layouts/index.js';
import './layouts/arena.js';

const PLAZA_Y = 0.8;        // village level (m)
const BANK_Y = 0.6;         // river bank level
const BED_Y = -1.5;         // river bed (water 0.9 m deep: wading, never over the head)
const SEA_Y = -1.9;         // sea floor of the wadeable shelf around the island
const DEEP_Y = -3.5;        // sea floor at the map border (as dark as the open water outside the map)
const SUN_AZ = 38 * DEG;    // dusk sun azimuth (north-west), see Sky.js mood 'dusk'
/** Collidable scatter counts: identical on every quality tier (online peers must share the same cover). */
const SCATTER = { trees: 15, pines: 30, rocks: 14, bushes: 8 };
const now = () => (typeof performance !== 'undefined' ? performance.now() : Date.now());

/** yaw that turns a blueprint's front (+Z) from (x, z) toward (tx, tz). */
const facing = (x, z, tx = 0, tz = 0) => Math.atan2(tx - x, tz - z);
/** Compass position: azimuth in degrees clockwise from north (-Z), radius R. */
const compass = (deg, R) => [R * Math.sin(deg * DEG), -R * Math.cos(deg * DEG)];

export class WorldGen {
  constructor(game) {
    this.game = game;
    this.seed = 0;
    this.detail = 1;
    this.instances = [];                 // stored blueprint instances (rebuilt by reset)
    this.extras = [];                    // sandbox spawns (not rebuilt)
    this.anchors = {};
    this.info = {};
    this.stats = { pieces: 0, hulls: 0, loose: 0, buildMs: 0, resetMs: 0, byName: {} };
    this.blueprintNames = Object.keys(BLUEPRINTS);
    this.arenaCenter = new THREE.Vector3(0, PLAZA_Y, 0);
    this.titleView = { pos: new THREE.Vector3(18.5, PLAZA_Y, 23.6), yaw: SUN_AZ + 16 * DEG };
    this.spawnPoints = { player: point(3.5, PLAZA_Y, 9.5, 0), duel: [point(-10, PLAZA_Y, 0, -Math.PI / 2), point(10, PLAZA_Y, 0, Math.PI / 2)], pveEnemy: [], online: [], title: null };
    this._base = null;                   // pristine grass / soil / wet (terrain.restore only restores heights)
    this._spawnSeq = 0;
    this._villageTitle = this.titleView;
    // layout: 'village' unless the URL asks for another map for a non-title mode (debug / tests: ?map=arena&mode=sandbox)
    this.layout = 'village';
    this.builtLayout = null;
    this.layoutDef = null;
    this.layoutInfo = null;
    this.layoutPoints = null;
    const q = game?.params?.get?.('map'), m = game?.params?.get?.('mode');
    if (q && m && m !== 'title') this.setLayout(q);
  }

  init() {}

  // ================================================================== layouts
  /**
   * Select the layout the next build() makes. Unknown id -> 'village' (+ warning); layouts other than 'village' need the
   * classic world profile (the open world reaches its colosseum as a POI). Returns true when the selection changed.
   */
  setLayout(id) {
    let want = typeof id === 'string' && LAYOUTS.has(id) ? id : null;
    if (!want) { if (id && id !== 'village') console.warn(`[worldgen] unknown layout "${id}": village`); want = 'village'; }
    if (want !== 'village' && WORLD.profile !== 'classic') { console.warn(`[worldgen] layout "${want}" needs the classic world profile`); want = 'village'; }
    if (want === this.layout) return false;
    this.layout = want;
    return true;
  }

  /**
   * Switch the map now (offline; debug entry __game.worldgen.setLayout, mod tools): select, rebuild with the current
   * seed, clear actors / projectiles, respawn the player at the new map's spawn. Mode starts use modes.start(id, { map }).
   * Returns true when a different map was built.
   */
  switchLayout(id) {
    const g = this.game;
    this.setLayout(id);
    if (this.builtLayout === this.layout) return false;
    const safe = (fn) => { try { fn(); } catch (e) { g.reportError?.('worldgen.switchLayout', e); } };
    safe(() => g.actors?.clear?.());
    safe(() => g.projectiles?.clear?.());
    safe(() => g.worldFX?.clear?.());
    this._build(this.seed);
    const m = g.modes && !g.modes.__null ? g.modes : null;
    if (m) safe(() => { m.worldDirty = false; m._points = null; const sp = m.points().player; m.teleportPlayer(sp.pos, sp.yaw || 0, true); });
    return true;
  }

  /** A layout this world can build now (registered; other than the village only in the classic profile). */
  hasLayout(id) { return LAYOUTS.has(id) && (id === 'village' || WORLD.profile === 'classic'); }

  /** The registered definition of the selected layout. */
  _layoutDef() { return LAYOUTS.get(this.layout) || LAYOUTS.get('village'); }

  /** Village layout (registered below): plan, pads and paint of the island village. */
  _populateVillage(map) {
    const t = this.game.terrain;
    this.titleView = this._villageTitle;
    this._layout(map);
    // --- terrain pads under the structures, then soil / grass
    // pads of every planned instance, including props this tier skips: identical terrain on every tier
    for (const inst of this._plan) this._padMap(map, inst);
    paintMap(map, this._plan, this.info, t.waterLevel);
  }

  // ================================================================== build
  async build(seed) { return this._build(seed); }

  /** Synchronous body of build() (mode starts rebuild behind the veil in the same frame). */
  _build(seed) {
    const g = this.game, t = g.terrain, t0 = now();
    if (this._base) this._clear();                          // re-entrant: a second build replaces the world
    this.seed = seed >>> 0;
    this.detail = DETAIL[g.qualityName] ?? 1;
    const L = this._layoutDef();
    this.layout = L.id; this.layoutDef = L; this.layoutInfo = L.info;
    for (const k in this.info) delete this.info[k];
    const map = L.genMap(this.seed, t.N, t.half);
    L.populate(this, map);
    let i = 0;
    t.generate((x, z, out) => { out.h = map.H[i]; out.soil = map.S[i]; out.grass = map.G[i]; i++; });
    // smooth wetness ramp at the shores (the default hard threshold draws saw-teeth) and golden wheat
    const wl = t.waterLevel;
    for (let k = 0; k < t.h.length; k++) {
      t.wet[k] = clamp01((wl + 0.45 - t.h[k]) / 0.5);
      if (map.T[k] >= 0) t.tint[k] = map.T[k];
    }
    t.markDirty(0, 0, t.N - 1, t.N - 1, false);
    this._base = { grass: t.grass.slice(), soil: t.soil.slice(), wet: t.wet.slice() };
    this.map = map;
    this.builtLayout = L.id;
    // --- structures
    for (const inst of this.instances) if (inst.y === undefined) inst.y = t.heightAt(inst.x, inst.z);
    this._spawnAll();
    this._placePoints();
    this.stats.buildMs = now() - t0;
    g.events?.emit?.('world:built', { worldgen: this });
  }

  /** The village plan: every structure instance with its position, yaw and options (deterministic). */
  _layout(map) {
    const seed = this.seed, L = this.detail, r = makeRng((seed ^ 0xa11ce) >>> 0);
    // independent streams: tier-dependent draws (props) never shift the collidable scatter passes
    const stream = (k) => makeRng((seed ^ k) >>> 0);
    const rProp = stream(0x9e3779b1), rTree = stream(0x7f4a7c15), rPine = stream(0x85ebca6b), rRock = stream(0xc2b2ae35), rBush = stream(0x27d4eb2f);
    const list = this.instances = [];
    const all = this._plan = [];                            // instances + tier-skipped props (terrain pads only)
    const occ = [];                                         // occupied circles [x, z, radius]
    let n = 0;
    // on = false (a prop this tier skips): the instance seed is consumed and its space reserved all the same, so
    // every tier sees the same occupancy and the same instance seeds for everything that follows
    const add = (name, x, z, yaw = 0, opts = {}, rad = 0, on = true) => {
      const inst = { name, x, z, yaw, opts: { ...opts }, seed: (seed + 7919 * ++n) >>> 0, structure: null, y: undefined, pad: null };
      const bp = BLUEPRINTS[name];
      bp.prep?.(inst.opts, makeRng((inst.seed ^ 0x51ed) >>> 0));
      if (bp.pad) { inst.pad = bp.pad(inst.opts); rad = Math.max(rad, Math.hypot(inst.pad[0], inst.pad[1])); }
      if (rad > 0) occ.push([x, z, rad]);
      all.push(inst);
      if (on) list.push(inst);
      return inst;
    };
    const free = (x, z, rad) => { for (const o of occ) if (Math.hypot(x - o[0], z - o[1]) < rad + o[2]) return false; return true; };
    /** World position of a point given in a house's local frame. */
    const rel = (h, lx, lz) => [h.x + lx * Math.cos(h.yaw) + lz * Math.sin(h.yaw), h.z - lx * Math.sin(h.yaw) + lz * Math.cos(h.yaw)];
    const A = this.anchors = {};

    // --- bridge over the river east of the plaza (on the straight reach around z = 5)
    const rv = map.river;
    let bi = 0, bd = 1e9;
    for (let k = 2; k < rv.x.length - 2; k++) { const d = Math.hypot(rv.x[k] - 27.5, rv.z[k] - 5); if (d < bd) { bd = d; bi = k; } }
    let tx = rv.x[bi + 1] - rv.x[bi - 1], tz = rv.z[bi + 1] - rv.z[bi - 1];
    const tl = Math.hypot(tx, tz); tx /= tl; tz /= tl;
    const ax = tz, az = -tx;                                 // across the river, pointing east
    const blen = 2 * (rv.hw[bi] + 3.3), bx = rv.x[bi], bz = rv.z[bi];
    const bridge = add('bridge', bx, bz, Math.atan2(-az, ax), { len: blen });
    bridge.y = BANK_Y + 0.02;
    bridge.ends = [[bx - ax * (blen / 2 + 1.0), bz - az * (blen / 2 + 1.0)], [bx + ax * (blen / 2 + 1.0), bz + az * (blen / 2 + 1.0)]];
    occ.push([bx, bz, blen / 2 + 2]);
    const bw = [bx - ax * (blen / 2 + 1.6), bz - az * (blen / 2 + 1.6)], be = [bx + ax * (blen / 2 + 1.6), bz + az * (blen / 2 + 1.6)];
    A.bridge = new THREE.Vector3(bx, BANK_Y, bz);

    // --- paths (plaza is a bare disc of radius 10.5)
    const paths = this.info.paths = [
      [[9.5, 1.5], [17, 3.6], bw],
      [be, [38.5, 3], [42.5, -4.5], [45.3, -10.2]],
      [[-3, -9.5], [-5.8, -19], [-9.6, -25.4]],
      [[-7.5, -27.5], [-4.5, -35], [1.3, -40.4]],
      [[-9.5, 2], [-19, 4.2], [-28, 2.5], [-34.2, 1.6]],
      [[5.5, 8.5], [11, 15.5], [16.2, 21]],
      [[18.5, 26.5], [16, 35], [13, 45], [11.5, 52]],
    ];
    pathField(map, paths);

    // --- landmark buildings
    const tower = add('tower', -11, -29, facing(-11, -29));
    const mill = add('windmill', 2, -44, facing(2, -44, 0, -10));
    add('well', 0, -3, r.range(-0.4, 0.4));
    const ruins = add('ruins', 46, -16, facing(46, -16, 40, 0));
    A.tower = new THREE.Vector3(tower.x, 0, tower.z); A.windmill = new THREE.Vector3(mill.x, 0, mill.z);
    A.ruins = new THREE.Vector3(ruins.x, 0, ruins.z); A.well = new THREE.Vector3(0, 0, -3);

    // --- houses around the plaza (gap on the south-east: the title view looks up that path into the plaza)
    const plan = [
      { az: 8, R: 19.8, w: 7.8, d: 5.4, storeys: 2, roof: 'tile' },
      { az: 37, R: 21, w: 6.2, d: 4.8, storeys: 1, roof: 'thatch' },
      { az: 72, R: 19.6, w: 6.6, d: 5.0, storeys: 1, roof: 'tile' },
      { az: 195, R: 19, w: 6.8, d: 5.2, storeys: 2, roof: 'slate' },
      { az: 236, R: 21, w: 6.0, d: 4.8, storeys: 1, roof: 'thatch' },
      { az: 281, R: 19.6, w: 6.6, d: 5.0, storeys: 1, roof: 'tile' },
      { az: 318, R: 20.6, w: 6.2, d: 5.0, storeys: 1, roof: 'slate' },
    ];
    const houses = [];
    for (const p of plan) {
      const [x, z] = compass(p.az + r.range(-2.5, 2.5), p.R + r.range(-0.6, 0.6));
      houses.push(add('house', x, z, facing(x, z) + r.range(-0.1, 0.1), { w: p.w + r.range(-0.3, 0.3), d: p.d + r.range(-0.2, 0.2), storeys: p.storeys, roof: p.roof, chimney: r.sign() }));
    }
    const barn = add('house', -38.5, 1, facing(-38.5, 1, 0, 1), { style: 'barn', w: 7.2, d: 5.6, roof: 'thatch' });
    A.barn = new THREE.Vector3(barn.x, 0, barn.z);

    // --- plaza furniture: stalls, lamps, crates
    const stalls = [[60, 9.2, 0xb53a32], [28, 9.6, 0x2f6f7a], [300, 9.2, 0xc48a2c]];
    for (const [a, R, color] of stalls) { const [x, z] = compass(a, R); add('stall', x, z, facing(x, z), { color }); }
    for (const a of [20, 110, 165, 215, 262, 335]) { const [x, z] = compass(a, 11.6); add('lamp', x, z, facing(x, z), {}, 0.5, L > 0 || (a !== 165 && a !== 335)); }
    add('crates', 10.4, -7.2, r() * TAU, {}, 1.4);
    add('bench', -2.6, -0.4, facing(-2.6, -0.4, 4, 6), {}, 1.0);
    add('cart', 11.8, -9.6, rProp() * TAU, {}, 0, L > 0); add('sign', bw[0] - 1.5, bw[1] - 2.3, 0.4, {}, 0.5, L > 0);

    // --- props around the houses
    houses.forEach((h, i) => {
      const w = h.opts.w, d = h.opts.d, c = h.opts.chimney;
      { const [x, z] = rel(h, -c * (w / 2 + 0.56), -0.3); add('woodpile', x, z, h.yaw, {}, 0.8, i % 2 === 0 || L === 2); }
      if (i % 3 === 0) { const [x, z] = rel(h, 2.1, d / 2 + 0.5); add('bench', x, z, h.yaw, {}, 0.9, L > 0); }
      if (i % 3 === 1) { const [x, z] = rel(h, -c * (w / 2 - 0.4), d / 2 + 0.75); add('crates', x, z, h.yaw + rProp.range(-0.3, 0.3), { count: 3 }, 1.0, L > 0); }
      if (i % 2 === 1) { const [x, z] = rel(h, -2.3, d / 2 + 0.55); add('barrel', x, z, rProp() * TAU, {}, 0.5); }
      for (const s of [-1, 1]) { if (rProp() < 0.6) { const [x, z] = rel(h, s * (w / 2 + 1.0), -(d / 2 + 0.5)); const yaw = rProp() * TAU; if (map.PD[idx(map, x, z)] > 2.5) add('bush', x, z, yaw, {}, 0.9); } }   // cover: every tier
    });

    // --- fields west of the village: wheat (golden, with a scarecrow) and vegetable rows; fences; hay by the barn
    this.info.fields = [{ x: -32, z: 13, hx: 6, hz: 4.5, kind: 'wheat' }, { x: -30, z: -12, hx: 5, hz: 4, kind: 'veg' }];
    add('scarecrow', -32, 13, 1.9, {}, 0.6);
    add('fence', -38.5, 7.6, 0, { len: 13 });
    add('fence', -25.3, 8.2, -Math.PI / 2, { len: 10.5 }, 0, L > 0);
    add('fence', -35.5, -6.9, 0, { len: 11 }, 0, L > 1); add('fence', -24.2, -16.5, -Math.PI / 2, { len: 9 }, 0, L > 1);
    add('hay', -35.2, 5.4, 0.3, {}, 1.4);
    add('hay', -41.5, 6.2, 1.2, { stack: false }, 1.0, L > 0);
    // title viewpoint: a bench on the knoll
    const tv = this.titleView;
    add('bench', 18.7, 21.3, facing(18.7, 21.3, -8, -14), {}, 1.0);     // beside the viewer, facing the sunset
    occ.push([tv.pos.x, tv.pos.z, 3.5], [0, 0, 12.5], [3.5, 9.5, 2]);

    // --- vegetation: hand-placed trees near the village, random trees in the meadows, pines on the ridge slopes.
    // Collidable scatter (PvP cover): the same counts and positions on every tier (the 'quest' tier's counts).
    const H = map.H, ok = (x, z, rad, minE = 6.5) => {
      const i = idx(map, x, z);
      return i >= 0 && H[i] > 0.15 && map.E[i] > minE && map.PD[i] > 2.6 && map.SL[i] < 0.7 && free(x, z, rad);
    };
    const spots = [[120, 14.5], [165, 14], [218, 13.6], [300, 14], [20, 13.5]].map(([a, R]) => compass(a, R))
      .concat([[24, -14], [22, 14.5], [-26, -22], [-24, 21], [-2, 29], [8, 31], [40, 12], [47, 25], [50, 5], [39, 29], [-44, -10], [28, 40], [-14, 34], [22.5, 27.5]]);
    const nTrees = SCATTER.trees;
    let placed = 0;
    for (const [sx, sz] of spots) {
      if (placed >= nTrees) break;
      const x = sx + rTree.range(-1.2, 1.2), z = sz + rTree.range(-1.2, 1.2);
      if (!ok(x, z, 2.4, 5.5)) continue;
      add('tree', x, z, rTree() * TAU, {}, 2.4); placed++;
    }
    const nPines = SCATTER.pines;
    for (let k = 0, c = 0; k < 6000 && c < nPines; k++) {
      const x = rPine.range(-58, 58), z = rPine.range(-58, 58), i = idx(map, x, z);
      if (map.F[i] < 0.45 + rPine() * 0.4 || !ok(x, z, 1.9, 8)) continue;
      add('pine', x, z, rPine() * TAU, {}, 1.9); c++;
    }
    const nRocks = SCATTER.rocks;
    for (let k = 0, c = 0; k < 3000 && c < nRocks; k++) {
      const x = rRock.range(-56, 56), z = rRock.range(-56, 56), i = idx(map, x, z);
      const want = map.F[i] > 0.3 || H[i] < 0.35 || (map.E[i] > 3 && map.E[i] < 7) || Math.hypot(x - 46, z + 16) < 13;
      if (!want || H[i] < -0.35 || map.PD[i] < 2.2 || map.E[i] < 2.2 || !free(x, z, 1.6)) continue;
      add('boulder', x, z, rRock() * TAU, {}, 1.6); c++;
    }
    const nBush = SCATTER.bushes;
    for (let k = 0, c = 0; k < 2000 && c < nBush; k++) {
      const x = rBush.range(-50, 54), z = rBush.range(-50, 50);
      if (map.F[idx(map, x, z)] > 0.5 || !ok(x, z, 1.1, 5)) continue;
      add('bush', x, z, rBush() * TAU, {}, 1.1); c++;
    }
  }

  /** Flatten the generation height map under an instance's footprint (and dig the well shaft). */
  _padMap(map, inst) {
    const bp = BLUEPRINTS[inst.name];
    if (inst.name === 'bridge') {
      for (const [x, z] of inst.ends) flatten(map.H, map.N, map.half, x, z, 1.6, 1.9, inst.yaw, 3, inst.y);
      return;
    }
    if (!inst.pad) return;
    const [hx, hz, m] = inst.pad;
    inst.y = flatten(map.H, map.N, map.half, inst.x, inst.z, hx, hz, inst.yaw, m).y;
    if (bp.dig) map.H[idx(map, inst.x, inst.z)] = BED_Y;
  }

  _spawn(inst) {
    const g = this.game, bp = BLUEPRINTS[inst.name];
    const b = new Builder(g, inst.name, { x: inst.x, y: inst.y, z: inst.z }, inst.yaw, { seed: inst.seed, detail: this.detail });
    try { bp.build(b, inst.opts); } catch (e) { g.reportError?.(`worldgen blueprint ${inst.name}`, e); }
    const s = b.finish();
    s.wg = inst;
    inst.structure = s;
    return s;
  }

  _spawnAll() {
    const st = this.stats, P = this.game.pieces;
    st.pieces = st.hulls = st.loose = 0; st.byName = {};
    if (!P || P.__null || typeof P.spawnBox !== 'function') return;
    for (const inst of this.instances) {
      const s = this._spawn(inst);
      st.pieces += s.count; st.hulls += s.hulls; st.loose += s.loose;
      const bn = st.byName[inst.name] || (st.byName[inst.name] = { n: 0, pieces: 0 });
      bn.n++; bn.pieces += s.count;
      if (s.loose && !this._warned) { this._warned = true; console.warn(`[worldgen] ${inst.name}: ${s.loose} unsupported pieces`, JSON.stringify(s.looseTags)); }
    }
  }

  /** Spawn points on the final terrain. Every point is a Vector3 with an extra .yaw (radians). */
  _placePoints() {
    const g = this.game;
    if (this.layoutDef && this.layoutDef.id !== 'village') this._layoutPoints(this.layoutDef);
    else this._villagePoints();
    // default spawn until a mode says otherwise: the scenic title viewpoint, or the plaza when a mode is requested
    const sp = this.spawnPoints, p = g.player;
    if (p?.spawnPoint) {
      const mode = g.params?.get?.('mode') || 'title';
      const s = mode === 'title' ? sp.title : sp.player;
      // the yaw is left to the mode (it re-spawns the player in the same frame; Player.teleport would add both yaws)
      p.spawnPoint.copy(s); p.spawnYaw = g.modes && !g.modes.__null ? 0 : s.yaw;
    }
  }

  /** Spawn data of a registered layout (LayoutPoints, see ./layouts/index.js) into spawnPoints / arenaCenter / titleView. */
  _layoutPoints(L) {
    const t = this.game.terrain, sp = this.spawnPoints;
    const P = (x, z, yaw = 0) => point(x, t.heightAt(x, z), z, yaw);
    let lp = null;
    try { lp = L.points(this, P); } catch (e) { this.game.reportError?.(`worldgen layout ${L.id} points`, e); }
    lp = lp || {};
    const c = lp.center || P(0, 0);
    this.arenaCenter.set(c.x, t.heightAt(c.x, c.z), c.z);
    sp.player = lp.player || P(c.x, c.z + 8, 0);
    sp.duel = lp.duel && lp.duel.length >= 2 ? lp.duel : [P(c.x - 10, c.z, -Math.PI / 2), P(c.x + 10, c.z, Math.PI / 2)];
    sp.pveEnemy = lp.pveEnemy || [];
    sp.online = lp.online || [];
    sp.title = lp.title || point(sp.player.x, sp.player.y, sp.player.z, sp.player.yaw);
    this.titleView = { pos: new THREE.Vector3(sp.title.x, sp.title.y, sp.title.z), yaw: sp.title.yaw };
    for (const k in this.anchors) this.anchors[k].y = t.heightAt(this.anchors[k].x, this.anchors[k].z);
    this.layoutPoints = { ...lp, center: this.arenaCenter, floorR: lp.floorR ?? 24, gates: lp.gates || [], dojo: lp.dojo || null, player: sp.player, duel: sp.duel, pveEnemy: sp.pveEnemy, online: sp.online, title: sp.title };
  }

  /** Spawn data of the village. */
  _villagePoints() {
    const g = this.game, t = g.terrain, sp = this.spawnPoints;
    const P = (x, z, yaw) => point(x, t.heightAt(x, z), z, yaw ?? facing(x, z) + Math.PI);   // default: look at the plaza
    this.arenaCenter.set(0, t.heightAt(0, 0), 0);
    sp.player = P(3.5, 9.5, 0);
    sp.duel = [P(-10, 1, -Math.PI / 2), P(10, 1, Math.PI / 2)];
    sp.pveEnemy = [[-47, 5], [-40, -31], [-19, -47], [45, -29], [51, 14], [24, 49], [-28, 43], [-49, 27]].map(([x, z]) => this._safe(x, z)).map(([x, z]) => P(x, z));
    sp.online = [20, 65, 115, 160, 205, 250, 295, 340].map((a) => this._safe(...compass(a, a > 40 && a < 130 ? 23.5 : 27.5))).map(([x, z]) => P(x, z));
    const tv = this.titleView;
    tv.pos.y = t.heightAt(tv.pos.x, tv.pos.z);
    sp.title = point(tv.pos.x, tv.pos.y, tv.pos.z, tv.yaw);
    for (const k in this.anchors) this.anchors[k].y = t.heightAt(this.anchors[k].x, this.anchors[k].z);
    void g;
    this.layoutPoints = { player: sp.player, duel: sp.duel, pveEnemy: sp.pveEnemy, online: sp.online, gates: [], center: this.arenaCenter, floorR: 10.5, dojo: null, title: sp.title };
  }

  /** Nudge a point toward the plaza until it is dry, not steep and not inside a structure footprint. */
  _safe(x, z) {
    const m = this.map;
    for (let k = 0; k < 40; k++) {
      const i = idx(m, x, z);
      let ok = i >= 0 && m.H[i] > 0.1 && m.SL[i] < 0.85;
      if (ok) for (const inst of this.instances) if (inst.pad && Math.hypot(x - inst.x, z - inst.z) < Math.hypot(inst.pad[0], inst.pad[1]) + 1) { ok = false; break; }
      if (ok) break;
      const d = Math.hypot(x, z) || 1;
      x -= (x / d) * 1.5; z -= (z / d) * 1.5;
    }
    return [x, z];
  }

  // ================================================================== sandbox spawning
  /**
   * Spawn a blueprint at pos (snapped to the terrain, small flatten under buildings). Returns the structure or null.
   * opts: blueprint options + { seed, flatten: false to keep the ground }. Names: worldgen.blueprintNames.
   */
  spawnBlueprint(name, pos, yaw = 0, opts = {}) {
    const g = this.game, t = g.terrain, bp = BLUEPRINTS[name], P = g.pieces;
    if (!bp || !t || !P || P.__null || typeof P.spawnBox !== 'function') return null;
    const seed = (opts.seed ?? (this.seed + 2654435761 * ++this._spawnSeq)) >>> 0;
    const o = { ...opts };
    bp.prep?.(o, makeRng((seed ^ 0x51ed) >>> 0));
    let x = pos.x, z = pos.z, y;
    if (bp.dig) { x = Math.round(x); z = Math.round(z); }
    if (name === 'bridge') {
      const len = o.len ?? 12, c = Math.cos(yaw), s = Math.sin(yaw);
      y = Math.max(t.heightAt(x - (c * len) / 2, z + (s * len) / 2), t.heightAt(x + (c * len) / 2, z - (s * len) / 2)) + 0.02;
    } else if (bp.pad && opts.flatten !== false) {
      const [hx, hz, m] = bp.pad(o);
      const f = flatten(t.h, t.N, t.half, x, z, hx, hz, yaw, Math.min(m, 1.5));
      y = f.y;
      if (bp.dig) { const i = t.indexAt(x, z); if (i >= 0) t.h[i] = Math.min(t.h[i], y - 2.2); }
      t.markDirty(f.x0, f.z0, f.x1, f.z1, true);
    } else y = t.heightAt(x, z);
    const inst = { name, x, z, yaw, opts: o, seed, y, structure: null, pad: null, extra: true };
    const s = this._spawn(inst);
    this.extras.push(inst);
    return s;
  }

  // ================================================================== reset
  /** Drop every piece, flame and ice sheet (terrain untouched). */
  _clear() {
    const g = this.game;
    try { g.telekinesis?.releaseAll?.(); } catch (e) { /* optional system */ }
    try { g.water?.clear?.(); } catch (e) { g.reportError?.('worldgen.reset water', e); }
    try { g.fire?.clear?.(); } catch (e) { g.reportError?.('worldgen.reset fire', e); }
    try { g.pieces?.clearAll?.(); } catch (e) { g.reportError?.('worldgen.reset pieces', e); }
    this.extras.length = 0;
  }

  /**
   * Restore the world (sandbox design 2.6.1). opts: { terrain = true, structures = true, debris = true, spawned = false,
   * actors = false, center = null (Vector3: regional reset), r = 16 }.
   *   terrain     heights, grass / soil / wet, scorch, frozen (full: all cells; regional: disc r + 3)
   *   structures  rebuild the layout's stored instances (regional: anchor within r), dropping their old pieces
   *   debris      remove loose (dynamic) pieces (regional: within r + 2)
   *   spawned     also remove things placed in the sandbox (spawnBlueprint extras, game.sandbox objects / pick-ups)
   *   actors      also remove actors (game.sandbox.clear('actors'), else every actor)
   *   user        a reset the player asked for (the 「リセット」 screen): a scored mode's run becomes assisted (記録なし)
   * Kept always: pieces held by a hand, combatant bodies, the player's state (moved only when a rebuilt piece or the
   * restored ground would hold it), time of day, the mode. Static pieces that lose / gain their ground through a terrain
   * restore are released by Pieces' terrain listener. Emits 'world:reset' { worldgen, opts }.
   * Returns { ms, cells, structures, pieces, actors }.
   */
  resetWorld(opts = {}) {
    const o = Object.assign({ terrain: true, structures: true, debris: true, spawned: false, actors: false, center: null, r: 16 }, opts);
    const g = this.game, t = g.terrain, base = this._base, t0 = now();
    const res = { ms: 0, cells: 0, structures: 0, pieces: 0, actors: 0 };
    if (!t || !base) return res;
    const P = g.pieces && !g.pieces.__null && Array.isArray(g.pieces.list) ? g.pieces : null;
    const full = !o.center, c = o.center, r = Math.max(0, +o.r || 0), R = r + 3;
    const safe = (what, fn) => { try { fn(); } catch (e) { g.reportError?.(`worldgen.resetWorld ${what}`, e); } };
    const sbx = g.sandbox && !g.sandbox.__null ? g.sandbox : null;
    // everything at once (the old reset): the fast path that drops every piece
    if (full && o.terrain && o.structures && o.debris && o.spawned) {
      const before = P ? P.list.length : 0;
      this._clear();
      t.grass.set(base.grass); t.soil.set(base.soil); t.wet.set(base.wet);
      t.restore();                                          // heights, scorch, frozen + full refresh (grass rebuilds)
      t.editDepth?.fill?.(0);
      for (const inst of this.instances) inst.structure = null;
      this._spawnAll();
      res.cells = t.h.length; res.structures = this.instances.length; res.pieces = before;
    } else {
      const touchPieces = o.structures || o.debris || o.spawned;
      if (touchPieces) safe('telekinesis', () => g.telekinesis?.releaseAll?.());
      if (o.terrain || o.structures) {
        if (full) { safe('water', () => g.water?.clear?.()); safe('fire', () => g.fire?.clear?.()); }
        else safe('fire / ice', () => { g.fire?.extinguish?.(c, R); g.water?.melt?.(c, R); });
      }
      // --- terrain
      if (o.terrain) res.cells = this._restoreTerrain(c, R);
      // --- pieces: structures to rebuild, loose debris, spawned things
      if (P) {
        const redo = !o.structures ? [] : full ? this.instances.slice() : this.instances.filter((inst) => Math.hypot(inst.x - c.x, inst.z - c.z) <= r);
        const dead = new Set(), layoutS = new Set();
        for (const inst of redo) if (inst.structure) dead.add(inst.structure);
        for (const inst of this.instances) if (inst.structure) layoutS.add(inst.structure);
        const spawnedS = (s) => !!(s && ((s.wg && s.wg.extra) || (sbx && typeof sbx.ownsStructure === 'function' && sbx.ownsStructure(s.id))));
        const near = (p, d) => full || Math.hypot(p.position.x - c.x, p.position.z - c.z) <= d;
        const gone = new Set();
        const list = P.list.slice();
        for (const p of list) {
          if (!p.alive || p.combatant || p.heldBy) continue;
          const s = p.structure, mine = spawnedS(s);
          let kill = false;
          if (mine) kill = o.spawned && near(p, r + 2);
          else if (p.static && s && layoutS.has(s) && !p.rubble) kill = dead.has(s);
          else kill = o.debris && near(p, r + 2);           // dynamic debris, settled rubble
          if (kill) { if (mine && s) gone.add(s); P.remove(p); res.pieces++; }
        }
        for (const s of dead) P.structures?.delete?.(s);
        for (const s of gone) if (!s.pieces || s.pieces.size === 0) P.structures?.delete?.(s);
        if (gone.size) this.extras = this.extras.filter((inst) => !gone.has(inst.structure) || (inst.structure.pieces && inst.structure.pieces.size > 0));
        for (const inst of redo) this._spawn(inst);
        res.structures = redo.length;
        if (redo.length) safe('player', () => this._keepPlayerOut(redo));
      }
      if (o.terrain) safe('lift', () => this._liftAboveGround(c, R));
    }
    // --- sandbox things / actors (game.sandbox when it exists)
    if (o.spawned && sbx) safe('sandbox', () => { sbx.clear?.('objects', true); sbx.clear?.('pickups', true); });
    if (o.actors) {
      const A = g.actors && !g.actors.__null ? g.actors : null;
      const n0 = A && Array.isArray(A.list) ? A.list.length : 0;
      safe('actors', () => { if (sbx && typeof sbx.clear === 'function') sbx.clear('actors', true); else A?.clear?.(); });
      res.actors = Math.max(0, n0 - (A && Array.isArray(A.list) ? A.list.length : 0));
    }
    if (full && o.spawned) this.extras.length = 0;
    if (o.user) { const m = g.modes && !g.modes.__null ? g.modes.current : null; if (m && m.scored) m.assisted = true; }
    res.ms = now() - t0;
    this.stats.resetMs = res.ms;
    this.lastReset = res;
    g.events?.emit?.('world:reset', { worldgen: this, opts: o, result: res });
    return res;
  }

  /** Terrain only (heights, grass / soil / wet, scorch, frozen): everything, or the disc r + 3 around center. */
  resetTerrain(center = null, r = 16) { return this.resetWorld({ terrain: true, structures: false, debris: false, center, r }); }

  /** Structures only (rebuild + clear debris; the ground keeps its craters): everything, or the instances within r. */
  resetStructures(center = null, r = 16) { return this.resetWorld({ terrain: false, structures: true, debris: true, center, r }); }

  /** Restore the whole world: terrain, fire, ice, every stored structure, sandbox spawns. Returns the ms it took. */
  reset() { return this.resetWorld({ spawned: true }).ms; }

  /**
   * Local repair (duel round reset): restore the terrain within r of pos, remove debris there and rebuild every
   * stored structure whose anchor lies within r. Returns the number of rebuilt structures.
   */
  rebuildNear(pos, r) { return this.resetWorld({ center: pos, r, spawned: true }).structures; }

  /** Copy the pristine terrain back (null center = all cells, else the disc of radius R). Returns the cell count. */
  _restoreTerrain(c, R) {
    const t = this.game.terrain, base = this._base, ed = t.editDepth;
    if (!c) {
      t.grass.set(base.grass); t.soil.set(base.soil); t.wet.set(base.wet);
      t.restore();
      ed?.fill?.(0);
      return t.h.length;
    }
    const N = t.N, x0 = Math.max(0, Math.floor(t.ix(c.x - R))), x1 = Math.min(N - 1, Math.ceil(t.ix(c.x + R)));
    const z0 = Math.max(0, Math.floor(t.iz(c.z - R))), z1 = Math.min(N - 1, Math.ceil(t.iz(c.z + R)));
    let n = 0;
    for (let iz = z0; iz <= z1; iz++) for (let ix = x0; ix <= x1; ix++) {
      const dx = t.xOf(ix) - c.x, dz = t.zOf(iz) - c.z;
      if (dx * dx + dz * dz > R * R) continue;
      const i = iz * N + ix;
      t.h[i] = t.base[i]; t.grass[i] = base.grass[i]; t.soil[i] = base.soil[i]; t.wet[i] = base.wet[i];
      t.scorch[i] = 0; t.frozen[i] = 0;
      if (ed) ed[i] = 0;
      n++;
    }
    if (x1 >= x0 && z1 >= z0) t.markDirty(x0, z0, x1, z1, true);
    return n;
  }

  /** After a terrain restore: loose pieces, actors and the player below the restored ground come up onto it. */
  _liftAboveGround(c, R) {
    const g = this.game, t = g.terrain, P = g.pieces;
    const inside = (p) => !c || Math.hypot(p.x - c.x, p.z - c.z) <= R + 1;
    if (P && Array.isArray(P.dyn)) {
      for (const p of P.dyn) {
        if (!p.alive || p.heldBy || p.combatant || !p.body || !inside(p.position)) continue;
        const h = t.heightAt(p.position.x, p.position.z), half = (p.radius || 0.3) * 0.5;
        if (p.position.y - half < h) {
          const v = p.body.translation();
          p.body.setTranslation({ x: v.x, y: h + half + 0.05, z: v.z }, true);
        }
      }
    }
    const A = g.actors && !g.actors.__null ? g.actors.list : null;
    if (Array.isArray(A)) for (const a of A) {
      if (!a || !a.alive || !a.position || !inside(a.position)) continue;
      const h = t.heightAt(a.position.x, a.position.z);
      if (a.position.y < h - 0.02) { a.position.y = h + 0.05; a._placeBody?.(true); }
    }
    const pl = g.player;
    if (pl && pl.position && inside(pl.position)) {
      const h = t.heightAt(pl.position.x, pl.position.z);
      if (pl.position.y < h - 0.02) this._movePlayer(pl.position.x, h + 0.05, pl.position.z);
    }
  }

  /** Rule 6 of the reset: a player standing inside a rebuilt piece is moved to the nearest free spot (8 directions, 1 m steps, 12 m). */
  _keepPlayerOut(redo) {
    const g = this.game, pl = g.player, t = g.terrain, P = g.pieces;
    if (!pl || !pl.position || !P || typeof P.forEachInSphere !== 'function') return false;
    const rad = (pl.radius ?? 0.28) + 0.3, hgt = pl.height ?? 1.7;
    const rebuilt = new Set();
    for (const inst of redo) if (inst.structure) rebuilt.add(inst.structure);
    const blocked = (x, y, z, any) => {
      let hit = false;
      _rv.set(x, y + hgt * 0.5, z);
      P.forEachInSphere(_rv, hgt * 0.5 + rad + 1.5, (p) => {
        if (hit || !p.alive || !p.static || (!any && !rebuilt.has(p.structure))) return;
        const a = p.aabb;
        if (a[0] < x + rad && a[3] > x - rad && a[2] < z + rad && a[5] > z - rad && a[1] < y + hgt && a[4] > y + 0.15) hit = true;
      });
      return hit;
    };
    const p0 = pl.position;
    if (!blocked(p0.x, p0.y, p0.z, false)) return false;
    for (let d = 1; d <= 12; d++) {
      for (let k = 0; k < 8; k++) {
        const a = (k * Math.PI) / 4, x = p0.x + Math.sin(a) * d, z = p0.z + Math.cos(a) * d;
        if (!t.inside(x, z) || t.isWater(x, z)) continue;
        const y = t.heightAt(x, z);
        if (!blocked(x, y, z, true)) { this._movePlayer(x, y + 0.05, z); return true; }
      }
    }
    return false;
  }

  /** Move the player (and the rig with it) without teleport semantics: no yaw change, no veil. */
  _movePlayer(x, y, z) {
    const g = this.game, p = g.player, rig = g.rig;
    const dx = x - p.position.x, dy = y - p.position.y, dz = z - p.position.z;
    p.position.set(x, y, z);
    p.velocity?.set?.(0, 0, 0);
    if (rig?.dolly) { rig.dolly.position.x += dx; rig.dolly.position.y += dy; rig.dolly.position.z += dz; rig.dolly.updateMatrixWorld(true); }
    p._placeBody?.(true);
  }
}

const _rv = new THREE.Vector3();

// ====================================================================== helpers (pure functions on the grid)

function point(x, y, z, yaw = 0) { const p = new THREE.Vector3(x, y, z); p.yaw = yaw; return p; }

/** Nearest grid index of world (x, z) in the generation map (clamped). */
function idx(map, x, z) {
  const N = map.N, ix = Math.min(N - 1, Math.max(0, Math.round(x + map.half))), iz = Math.min(N - 1, Math.max(0, Math.round(z + map.half)));
  return iz * N + ix;
}

/**
 * Level a rotated rectangle (half extents hx, hz around cx, cz) to height y (default: its mean height), blending
 * back to the surroundings over `margin`. Works on any height array of the terrain grid. Returns { y, x0, z0, x1, z1 }.
 */
function flatten(H, N, half, cx, cz, hx, hz, yaw, margin, y) {
  const c = Math.cos(yaw), s = Math.sin(yaw), R = Math.hypot(hx, hz) + margin + 1;
  const x0 = Math.max(0, Math.floor(cx - R + half)), x1 = Math.min(N - 1, Math.ceil(cx + R + half));
  const z0 = Math.max(0, Math.floor(cz - R + half)), z1 = Math.min(N - 1, Math.ceil(cz + R + half));
  const dist = (ix, iz) => {
    const dx = ix - half - cx, dz = iz - half - cz, lx = dx * c - dz * s, lz = dx * s + dz * c;
    return Math.hypot(Math.max(Math.abs(lx) - hx, 0), Math.max(Math.abs(lz) - hz, 0));
  };
  if (y === undefined) {
    let sum = 0, n = 0;
    for (let iz = z0; iz <= z1; iz++) for (let ix = x0; ix <= x1; ix++) if (dist(ix, iz) === 0) { sum += H[iz * N + ix]; n++; }
    y = n ? sum / n : H[Math.min(N - 1, Math.max(0, Math.round(cz + half))) * N + Math.min(N - 1, Math.max(0, Math.round(cx + half)))];
  }
  for (let iz = z0; iz <= z1; iz++) for (let ix = x0; ix <= x1; ix++) {
    const d = dist(ix, iz);
    if (d < margin) { const i = iz * N + ix; H[i] = lerp(H[i], y, 1 - smoothstep(0, margin, d)); }
  }
  return { y, x0, z0, x1, z1 };
}

/**
 * Height map of the island + helper fields. Returns { N, half, H, E (distance from the river channel edge, m),
 * F (forest weight 0..1), SL (slope, filled later), PD (path distance, filled later), S, G, T, river }.
 */
function genMap(seed, N, half) {
  const n = N * N, H = new Float32Array(n), E = new Float32Array(n), F = new Float32Array(n);
  const sn = (k) => ((seed ^ Math.imul(k, 0x9e3779b1)) >>> 0) % 100003;       // integer noise seeds
  const r = makeRng((seed ^ 0x5eed) >>> 0);
  // --- river: tarn in the northern hills -> east of the village -> sea in the south-east (Catmull-Rom polyline)
  const cp = [[22, -43], [27, -35], [33.5, -25], [33, -13], [28, -2], [27, 8], [32.5, 21], [40, 34], [44, 47], [46.5, 59], [48, 72]];
  for (let i = 1; i < cp.length - 2; i++) { const j = i === 4 || i === 5 ? 0.6 : 1.8; cp[i][0] += r.range(-j, j); cp[i][1] += r.range(-j, j) * 0.6; }
  const rx = [], rz = [], hw = [];
  const SUB = 10, last = cp.length - 1;
  for (let i = 0; i < last; i++) {
    const p0 = cp[Math.max(i - 1, 0)], p1 = cp[i], p2 = cp[i + 1], p3 = cp[Math.min(i + 2, last)];
    for (let k = 0; k < SUB; k++) {
      const t = k / SUB, t2 = t * t, t3 = t2 * t;
      rx.push(0.5 * (2 * p1[0] + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2 + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3));
      rz.push(0.5 * (2 * p1[1] + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2 + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3));
    }
  }
  rx.push(cp[last][0]); rz.push(cp[last][1]);
  const ns = rx.length - 1;
  for (let k = 0; k <= ns; k++) hw.push(lerp(2.3, 4.3, smoothstep(0.1, 1, k / ns)));
  const pondX = cp[0][0], pondZ = cp[0][1];
  // --- feature hills: ruin headland, windmill knoll, tower rise, title viewpoint knoll
  const hills = [[46, -16, 14, 5.5, 0.28], [2, -44, 10, 3.0, 0.3], [-11, -29, 8, 1.0, 0.4], [18.5, 23.6, 10.5, 2.9, 0.22]];
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const i = iz * N + ix, x = ix - half, z = iz - half, rr = Math.hypot(x, z);
    const bd = Math.max(Math.abs(x), Math.abs(z)), seaY = lerp(SEA_Y, DEEP_Y, smoothstep(51, 62, bd));
    // rounded-square island: superellipse distance, warped by noise so the coast wanders
    const dw = Math.sqrt(Math.sqrt(x * x * x * x + z * z * z * z)) + fbm2(x * 0.045 + 7.3, z * 0.045 - 2.1, 3, sn(1)) * 3.2;
    const inv = 1 / Math.max(rr, 1e-3), ux = x * inv, uz = z * inv;
    const wL = smoothstep(0.42, 0.86, ux * 0.447 + uz * 0.894 + fbm2(x * 0.02, z * 0.02, 2, sn(2)) * 0.12);   // beach sector (SSE)
    const wH = 1 - wL;
    const wNW = smoothstep(-0.25, 0.6, -ux * 0.6 - uz * 0.8);                                               // high ridges N / W
    const crest = (3.6 + 7.5 * wNW) * (1 + 0.35 * fbm2(x * 0.022 + 31.7, z * 0.022 + 5.9, 2, sn(3)));
    let h = PLAZA_Y + (fbm2(x * 0.03, z * 0.03, 4, sn(4)) * 1.9 + fbm2(x * 0.085, z * 0.085, 2, sn(5)) * 0.3) * smoothstep(11, 27, rr) * (0.55 + 0.45 * wH);
    h += wH * Math.pow(smoothstep(30, 57, dw), 1.5) * crest + wH * smoothstep(38, 56, dw) * fbm2(x * 0.11, z * 0.11, 3, sn(6)) * 0.9;
    h -= wL * smoothstep(28, 50, dw) * 0.55;
    for (const [hx, hz, hr, hh, flat] of hills) { const t = Math.hypot(x - hx, z - hz) / hr; if (t < 1) h += hh * (1 - smoothstep(flat, 1, t)); }
    if (h < 0.05) h = 0.05;                                 // no accidental puddles inland
    // coast: gentle beach in the lowland sector, cliffs dropping into the sea elsewhere
    const sea = smoothstep(lerp(46.5, 57.2, wH), lerp(61.5, 60.8, wH), dw);
    h = lerp(h, seaY, sea);
    F[i] = wH * smoothstep(33, 43, dw) * (1 - smoothstep(0.05, 0.4, sea));
    // river: distance to the centre line -> smooth cross-section (valley pull, then channel)
    let best = 1e18, bk = 0;
    for (let k = 0; k < ns; k++) {
      const ax = rx[k], az = rz[k], dx = rx[k + 1] - ax, dz = rz[k + 1] - az;
      let t = ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz);
      t = t < 0 ? 0 : t > 1 ? 1 : t;
      const ex = x - ax - dx * t, ez = z - az - dz * t, d2 = ex * ex + ez * ez;
      if (d2 < best) { best = d2; bk = k + t; }
    }
    const k0 = Math.min(ns - 1, Math.floor(bk));
    let e = Math.sqrt(best) - lerp(hw[k0], hw[k0 + 1], bk - k0);
    e = Math.min(e, Math.hypot(x - pondX, z - pondZ) - 6.5);
    E[i] = e;
    if (e < 16) {
      if (h > BANK_Y) h = lerp(h, BANK_Y, (1 - smoothstep(4.5, 16, e)) * 0.92);
      if (h > BED_Y) h = lerp(h, BED_Y, 1 - smoothstep(-0.5, 5.5, e));
    }
    // the mesh border always ends under water
    H[i] = lerp(h, seaY, smoothstep(61.5, 63.6, bd));
  }
  const SL = new Float32Array(n);                           // slope (recomputed after the pads in paintMap)
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const sx = (H[iz * N + Math.min(N - 1, ix + 1)] - H[iz * N + Math.max(0, ix - 1)]) * 0.5;
    const sz = (H[Math.min(N - 1, iz + 1) * N + ix] - H[Math.max(0, iz - 1) * N + ix]) * 0.5;
    SL[iz * N + ix] = Math.hypot(sx, sz);
  }
  return { N, half, seed, sn, H, E, F, SL, PD: new Float32Array(n).fill(99), S: new Uint8Array(n), G: new Float32Array(n), T: new Float32Array(n).fill(-1), river: { x: rx, z: rz, hw } };
}

/** Distance of every vertex to the path network (plaza disc + polylines) into map.PD. */
function pathField(map, paths) {
  const { N, half, PD } = map;
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const x = ix - half, z = iz - half;
    let best = Math.max(0, Math.hypot(x, z) - 9.6) + 0.0;
    if (best > 0) best += 0.6;                               // plaza edge: bare to r = 10.5, soft fringe beyond
    for (const p of paths) for (let k = 0; k < p.length - 1; k++) {
      const ax = p[k][0], az = p[k][1], dx = p[k + 1][0] - ax, dz = p[k + 1][1] - az;
      let t = ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz);
      t = t < 0 ? 0 : t > 1 ? 1 : t;
      const d = Math.hypot(x - ax - dx * t, z - az - dz * t);
      if (d < best) best = d;
    }
    PD[iz * N + ix] = best;
  }
}

/** Soil, grass and tint from the final heights: sand at the shores, rock on steep slopes, bare paths, fields. */
function paintMap(map, instances, info, wl) {
  const { N, half, H, E, F, SL, PD, S, G, T, sn } = map;
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const i = iz * N + ix, x = ix - half, z = iz - half, h = H[i];
    const sx = (H[iz * N + Math.min(N - 1, ix + 1)] - H[iz * N + Math.max(0, ix - 1)]) * 0.5;
    const sz = (H[Math.min(N - 1, iz + 1) * N + ix] - H[Math.max(0, iz - 1) * N + ix]) * 0.5;
    const slope = SL[i] = Math.hypot(sx, sz);
    let soil = SOIL.GRASS, g = 0.8 + 0.2 * fbm2(x * 0.2, z * 0.2, 2, sn(7));
    g *= 1 - 0.3 * F[i];                                     // thinner under the pines
    if (h < wl - 0.3) { soil = SOIL.RIVERBED; g = 0; }
    else if (h < wl + 1.05) { soil = SOIL.SAND; g *= smoothstep(wl + 0.35, wl + 1.05, h); }   // one soil, smooth grass ramp
    if (h > wl) {
      if (slope > 0.8) { soil = SOIL.ROCK; g = 0; }
      else if (slope > 0.5) g *= 1 - smoothstep(0.5, 0.8, slope);
    }
    const pd = PD[i];
    if (pd < 2.4) { g *= smoothstep(1.0, 2.4, pd); if (soil === SOIL.GRASS) soil = SOIL.PATH; }
    S[i] = soil; G[i] = g;
  }
  // fields (grid aligned): wheat = golden tint with denser / thinner rows, vegetables = dirt with green rows
  for (const f of info.fields || []) {
    for (let z = Math.ceil(f.z - f.hz); z <= f.z + f.hz; z++) for (let x = Math.ceil(f.x - f.hx); x <= f.x + f.hx; x++) {
      const i = (z + half) * N + (x + half), row = (z & 1) === 0;
      const edge = x - (f.x - f.hx) < 1 || f.x + f.hx - x < 1 || z - (f.z - f.hz) < 1 || f.z + f.hz - z < 1;
      if (f.kind === 'wheat') { S[i] = SOIL.GRASS; G[i] = edge ? 0.5 : row ? 1 : 0.7; T[i] = 1; }
      else { S[i] = SOIL.DIRT; G[i] = edge || !row ? 0 : 0.95; T[i] = 0.05; }
    }
  }
  // bare ground under buildings
  for (const inst of instances) {
    if (!inst.pad || !BLUEPRINTS[inst.name].bare) continue;
    const [hx, hz] = inst.pad, c = Math.cos(inst.yaw), s = Math.sin(inst.yaw), R = Math.ceil(Math.hypot(hx, hz));
    for (let dz = -R; dz <= R; dz++) for (let dx = -R; dx <= R; dx++) {
      const x = Math.round(inst.x) + dx, z = Math.round(inst.z) + dz, ox = x - inst.x, oz = z - inst.z;
      if (Math.abs(ox * c - oz * s) > hx - 0.5 || Math.abs(ox * s + oz * c) > hz - 0.5) continue;
      const i = idx(map, x, z);
      G[i] = 0; if (S[i] === SOIL.GRASS) S[i] = SOIL.DIRT;
    }
  }
}

// ====================================================================== the village layout (the island above)
registerLayout({
  id: 'village',
  name: 'はじまりの村',
  glyph: '村',
  genMap,
  populate: (gen, map) => gen._populateVillage(map),
  points: (gen) => gen.layoutPoints,          // WorldGen._villagePoints fills the village's spawn data itself
  info: { buildings: true, water: true, floorY: PLAZA_Y, maxDig: 5 },   // bedrock 5 m below the original surface (SB9); the plaza stops at ~1.2 m by the dry-land clamp
});

/** Pure village height map (exported for the layout regression test). */
export { genMap as genVillageMap };
