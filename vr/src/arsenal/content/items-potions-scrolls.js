// Potions + scrolls (see docs/ARSENAL-IMPL.md):
//   cloudstep_tonic    綿雲の薬   12 s of three air jumps with cloud puffs, fall damage refunded
//   wellspring_elixir  魔泉の秘薬 5 s of unlimited mana, then a crash to 0 and a mana vent
//   ember_liquor       灰還りの酒 20 s armed rebirth: dying once = hp 45 + a fire blast
//   stonehide_tonic    岩躯の薬   10 s of stone skin: smash walls while sprinting, crater on landing
//   lull_elixir        刻緩の霊薬 world slow motion (hands stay real-time); online: slows hostile projectiles
//   grove_scroll       蝕みの巻   glowing swarm eats wood / thatch / leaves only
//   bastion_scroll     円城の巻   ring of stone merlons around the caster, width = hand gap
//   tremor_scroll      地鳴りの巻 5 s quake around the caster, fissures, buildings shake apart
//   torrent_scroll     水底の巻   water dome that drags projectiles, rubble and enemies and conducts shock
//   skyfall_scroll     浮世の巻   gravity x0.25 for 8 s
import * as THREE from 'three';
import {
  potion, scroll, makeModel, kit, arsenalOf, forEachCombatant, hurt, shove, burst, handGap, terrainEdit,
  placeBox, buildStructure, groundAt,
} from '../lib/index.js';
import { WORLD } from '../../core/config.js';

const _p = new THREE.Vector3(), _v = new THREE.Vector3(), _w = new THREE.Vector3(), _d = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0), _q = new THREE.Quaternion(), _sz = new THREE.Vector3();
const TAU = Math.PI * 2;
const hash01 = (seed, n) => { const x = Math.sin(seed * 12.9898 + n * 78.233) * 43758.5453; return x - Math.floor(x); };
const authority = (ctx) => ctx.authority !== false;
const P_OPTS = (o) => ({ dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [0.5, 2], size: [0.1, 0.2], life: [0.3, 0.6], ...o });
const COL = (hex) => { const c = new THREE.Color(hex); return c; };
const _listened = new WeakMap();
/** Register a per-game event listener once. */
function listenOnce(g, name, fn) {
  let s = _listened.get(g); if (!s) { s = new Set(); _listened.set(g, s); }
  if (s.has(name) || !g.events?.on) return;
  s.add(name); g.events.on(name.split('#')[0], fn);
}
const entOf = (g, key) => arsenalOf(g)?.entities?.find(key) || null;

// ===================================================================================== cloudstep_tonic
// Deviations: uses Player.motion.airJumps (buff, 3 air jumps; each is the player's normal jump speed) instead of
// custom kicks; the puff is a burst of frost/mist particles + a pale ring. Fall damage is prevented (noFallDamage)
// and for 3 s after. Rubble below is shoved 5 m/s on every air jump (local player only has jump events).
const CLOUD_POOF = P_OPTS({ dir: new THREE.Vector3(0, 0.1, 0), spread: 1, speed: [0.3, 1.2], size: [0.25, 0.5], life: [0.5, 0.9], color: 0xf4faff });
function cloudListen(g) {
  listenOnce(g, 'player:airjump#cloud', (e) => {
    const pl = e?.player; if (!pl || !arsenalOf(g)?.buffs.has(pl, 'cloudstep_tonic')) return;
    _p.copy(pl.position); _p.y += 0.1;
    g.particles?.emit?.('frost', _p, 14, CLOUD_POOF);
    g.particles?.emit?.('mist', _p, 6, CLOUD_POOF);
    g.vfx?.ring?.(_p, null, { color: 0xdff0ff, radius: 1.6, life: 0.5, width: 0.25 });
    g.audio?.play?.('whoosh', _p, { volume: 0.5, pitch: 1.6 });
    g.pieces?.applyImpulseSphere?.(_p, 2.5, 5, { dir: _v.set(0, -1, 0), coneCos: -1, up: 0, breakStatic: false, owner: pl });
    g.rig?.hands?.right?.haptic?.(0.3, 40); g.rig?.hands?.left?.haptic?.(0.3, 40);
  });
}
const cloudstep = {
  id: 'cloudstep_tonic',
  costMode: 'cast',
  ...potion({
    onDrink(ctx, pl) {
      const g = ctx.game, o = ctx.owner;
      cloudListen(g);
      if (authority(ctx)) {
        arsenalOf(g)?.buffs.add(o, 'cloudstep_tonic', {
          duration: 12, motion: { airJumps: 3, noFallDamage: true }, color: '#cfe9ff',
          tick(b, dt) {
            if (Math.random() < dt * 8 && g.particles && o.position) { _w.set(o.position.x, o.position.y + 0.15, o.position.z); g.particles.emit('mist', _w, 1, CLOUD_POOF); }
          },
          onEnd() { if (o === g.player) o.noFallDamageUntil = Math.max(o.noFallDamageUntil ?? -1, g.time.now + 3); },
        });
      }
      burst(g, 'magicSparkle', _p.copy(pl.origin).setY(pl.origin.y + 0.8), 0.8, _up, '#cfe9ff');
      g.vfx?.ring?.(_p.copy(pl.origin).setY(pl.origin.y + 0.1), null, { color: 0xcfe9ff, radius: 2, life: 0.6 });
    },
  }),
  model: makeModel((b) => {
    b.flask({ r: 0.05, liquid: '#e8f4ff', liquidGlow: 0.5, cork: '#b8a080' });
    b.paint('#ffffff', 0.3, 0.1).sphere(0.025, [0.03, 0.06, 0.02]); b.sphere(0.02, [-0.03, 0.045, -0.02]);
  }),
};

// ===================================================================================== wellspring_elixir
// Deviations: hand-to-hand arcs use both hand positions (caster hands); the item cooldown (catalogue 45 s) starts
// at the drink, not at expiry. Crash: mana 0 + 2.5 m/s push (spec 250 / 100) on hostiles/debris in 5 m.
const WELL_IMP = { owner: null, affectPlayer: false, up: 0.3, damage: 0 };
const wellspring = {
  id: 'wellspring_elixir',
  costMode: 'cast',
  ...potion({
    onDrink(ctx, pl) {
      const g = ctx.game, o = ctx.owner, hand = ctx.hand, other = ctx.otherHand;
      if (!authority(ctx) && o !== g.player) return;
      const ars = arsenalOf(g); if (!ars) return;
      if (o.maxMana !== undefined) o.mana = o.maxMana;
      g.vfx?.ring?.(_p.copy(pl.origin).setY(pl.origin.y + 0.1), null, { color: 0x5aa8ff, radius: 2.5, life: 0.6 });
      g.audio?.play?.('manaHum' in {} ? 'manaHum' : 'magic_generic', pl.origin, { volume: 0.6, pitch: 1.3 });
      ars.buffs.add(o, 'wellspring_elixir', {
        duration: 5, color: '#5aa8ff', interval: 0.3,
        tick() { if (o.maxMana !== undefined) o.mana = o.maxMana; },
        onInterval() {
          if (hand?.pos && other?.pos) g.vfx?.beam?.(hand.pos, other.pos, { color: 0x9a7bff, width: 0.03, life: 0.25, jagged: true });
        },
        onEnd(b, reason) {
          if (o.mana !== undefined) o.mana = 0;
          if (reason !== 'expired' || !o.position) return;
          _p.set(o.position.x, o.position.y + 1, o.position.z); WELL_IMP.owner = o;
          g.worldFX?.impulse?.(_p, 5, 2.5, WELL_IMP);
          g.grass?.push?.(_p, 5, 1.5);
          g.vfx?.ring?.(_w.set(o.position.x, o.position.y + 0.1, o.position.z), null, { color: 0x5aa8ff, radius: 5, life: 0.6, width: 0.4 });
          burst(g, 'magicSparkle', _p, 1.2, null, '#5aa8ff');
          g.audio?.play?.('fizzle', _p, { volume: 0.8, pitch: 0.6 });
        },
      });
    },
  }),
  model: makeModel((b) => {
    b.flask({ r: 0.035, liquid: '#5aa8ff', liquidGlow: 1, cork: '#3a4a6a' });
    b.paint('#9ad0ff', 1, 0.2).torus(0.0385, 0.004, [0, 0.067, 0], [Math.PI / 2, 0, 0]);
  }),
};

// ===================================================================================== ember_liquor
// Deviations: rebirth trigger by the 'damage' event (hp <= 0) or update (hp <= 12). The ring of fire columns is
// 6 fixed 'emberShower' bursts 2-5.5 m out plus ground fire; no particles at the head. Fire damage refunded
// 3 s afterwards through a short buff (damageTypes fire 0). 45 s item cooldown starts at the drink.
function emberRise(g, o, ctx) {
  const ars = arsenalOf(g); const b = ars?.buffs.get(o, 'ember_liquor'); if (!b || !b.alive || b.data.done) return;
  b.data.done = true;
  o.hp = 45; if (o.status) o.status.burn = 0;
  _p.set(o.position.x, o.position.y + 0.2, o.position.z);
  kit.explode(ctx, _p, { radius: 6, damage: 35, force: 12, fire: true, selfDamage: false, selfKnock: false, vfx: 'none' });
  g.fire?.ignite?.(_p, 3, 0.8, o);
  ars.buffs.add(o, 'ember_liquor_ward', { duration: 3, damageTypes: { fire: 0 }, clear: ['burn'], color: null });
  g.vfx?.ring?.(_p, null, { color: 0xff8a3a, radius: 7, life: 0.8, width: 0.5 });
  for (let i = 0; i < 6; i++) {
    const a = i / 6 * TAU + 0.4, r = 2 + (i % 3) * 1.6;
    _w.set(o.position.x + Math.cos(a) * r, o.position.y, o.position.z + Math.sin(a) * r);
    burst(g, 'emberShower', _w, 1.2); burst(g, 'smokePlume', _w, 0.6, null, '#808080');
  }
  g.audio?.play?.('explosion_big', _p, { volume: 0.9, pitch: 0.7 });
  g.audio?.play?.('heal', _p, { volume: 0.7, pitch: 1.4 });
  b.end('removed');
}
const EMBER_SPECK = P_OPTS({ dir: new THREE.Vector3(0, 1, 0), spread: 0.3, speed: [0.2, 0.6], size: [0.03, 0.06], life: [0.4, 0.8], color: 0xff8a3a });
const ember = {
  id: 'ember_liquor',
  costMode: 'cast',
  ...potion({
    onDrink(ctx, pl) {
      const g = ctx.game, o = ctx.owner;
      listenOnce(g, 'damage#ember', (e) => {
        const t = e?.target; if (!t || !(t.hp <= 0)) return;
        const ars = arsenalOf(g); if (!ars?.buffs.has(t, 'ember_liquor')) return;
        emberRise(g, t, ars.buffs.get(t, 'ember_liquor').data.ctx);
      });
      if (!authority(ctx)) return;
      const fx = ctx;
      arsenalOf(g)?.buffs.add(o, 'ember_liquor', {
        duration: 20, data: { ctx: fx }, color: '#ff8a3a',
        tick(b, dt) {
          if (o.hp <= 12 && o.alive !== false) { emberRise(g, o, b.data.ctx); return; }
          if (g.particles && o.position && Math.random() < dt * 10) {
            const a = g.time.real * 2 + Math.random() * TAU;
            _w.set(o.position.x + Math.cos(a) * 0.5, o.position.y + 0.8, o.position.z + Math.sin(a) * 0.5);
            g.particles.emit('ember', _w, 1, EMBER_SPECK);
          }
        },
      });
      g.vfx?.ring?.(_p.copy(pl.origin).setY(pl.origin.y + 0.1), null, { color: 0xff8a3a, radius: 1.5, life: 0.5 });
    },
  }),
  model: makeModel((b) => {
    // NECK_HOLD (potion archetype): double gourd, the fist on its long waist, the small upper bulb above the thumb
    b.paint('#a85a1a', 0, 0.35).lathe([[0.001, 0], [0.045, 0.004], [0.063, 0.032], [0.058, 0.064], [0.036, 0.088], [0.017, 0.103], [0.0145, 0.13],
      [0.015, 0.17], [0.02, 0.19], [0.028, 0.207], [0.027, 0.228], [0.016, 0.243], [0.011, 0.248]], null, null, 16);
    b.paint('#ff8a3a', 0.8, 0.3).torus(0.0625, 0.005, [0, 0.045, 0], [Math.PI / 2, 0, 0], Math.PI * 2, 24, 5);     // ember band
    b.paint('#c8a070', 0, 0.1).torus(0.018, 0.004, [0, 0.098, 0], [Math.PI / 2, 0, 0], Math.PI * 2, 12, 4);      // waist cord
    b.paint('#4a3a2a', 0.1, 0.1).cyl(0.0125, 0.011, 0.022, [0, 0.256, 0], null, 8);
    b.paint('#ffb060', 1, 0.2).sphere(0.01, [0, 0.271, 0]);
  }),
};

// ===================================================================================== stonehide_tonic
// Deviations: speed from the position delta of the owner; wall-smash every 0.1 s (9 m/s shove, spec 900 / 100)
// and 8 impact damage to hostiles at most every 0.5 s each tick (not 0.1) to keep it fair; landing crater only when
// a fall of > 2 m ends (grounded flag). Damage taken is refunded 55 % via damageScale 0.45.
const STONE_IMP = { owner: null, damage: 8, up: 0.1 };
const stonehide = {
  id: 'stonehide_tonic',
  costMode: 'cast',
  ...potion({
    onDrink(ctx, pl) {
      const g = ctx.game, o = ctx.owner;
      if (!authority(ctx) && o !== g.player) return;
      const d = { px: o.position.x, pz: o.position.z, peak: o.position.y, was: true, tHit: 0, tDmg: 0, ctx };
      arsenalOf(g)?.buffs.add(o, 'stonehide_tonic', {
        duration: 10, damageScale: 0.45, clear: ['frozen', 'shock'], color: '#c9a36a', motion: { noFallDamage: true }, data: d,
        onEnd() { if (o === g.player) o.noFallDamageUntil = Math.max(o.noFallDamageUntil ?? -1, g.time.now + 1.5); },
        tick(b, dt) {
          const x = o.position.x, y = o.position.y, z = o.position.z;
          const vx = (x - d.px) / Math.max(dt, 1e-3), vz = (z - d.pz) / Math.max(dt, 1e-3);
          d.px = x; d.pz = z;
          const sp = Math.hypot(vx, vz);
          d.tHit -= dt; d.tDmg -= dt;
          if (sp > 3 && sp < 40 && d.tHit <= 0) {
            d.tHit = 0.1;
            _d.set(vx / sp, 0, vz / sp);
            _p.set(x + _d.x * 0.8, y + 0.9, z + _d.z * 0.8);
            const n = g.pieces?.applyImpulseSphere?.(_p, 1.3, 9, { dir: _d, owner: o, breakStatic: true, up: 0.1 }) || 0;
            if (n > 0) { burst(g, 'stoneChips', _p, 0.7, _d); burst(g, 'dustPuff', _p, 0.8); g.audio?.play?.('stone_break', _p, { volume: 0.7, pitch: 0.8 }); }
            if (d.tDmg <= 0) { d.tDmg = 0.5; STONE_IMP.owner = o; g.worldFX?.impulse?.(_p, 1.3, 3, STONE_IMP); }
          }
          const grounded = o.grounded !== false;
          if (!grounded) { if (d.was) d.peak = y; d.peak = Math.max(d.peak, y); }
          else if (!d.was && d.peak - y > 2) {
            _p.set(x, y + 0.1, z);
            kit.explode(d.ctx, _p, { radius: 3.5, damage: 22, force: 8, crater: 0.5, vfx: 'earth', selfDamage: false, selfKnock: false });
            burst(g, 'dustPuff', _p, 1.4); g.audio?.play?.('stone_hit', _p, { volume: 1, pitch: 0.6 });
          }
          d.was = grounded; if (grounded) d.peak = y;
        },
      });
      burst(g, 'stoneChips', _p.copy(pl.origin).setY(pl.origin.y + 0.9), 0.8);
      g.audio?.play?.('stone_hit', pl.origin, { volume: 0.6, pitch: 0.7 });
    },
  }),
  model: makeModel((b) => {
    // NECK_HOLD (potion archetype): squat stone jar below the fist, the fist on its long neck, stopper above the thumb
    b.paint('#8a857c', 0, 0.2).lathe([[0.001, 0], [0.058, 0.004], [0.071, 0.034], [0.067, 0.068], [0.04, 0.09], [0.018, 0.101], [0.0165, 0.14],
      [0.017, 0.184], [0.022, 0.19], [0.022, 0.2], [0.001, 0.2]], null, null, 16);
    b.paint('#3a3a3e', 0.1, 0.65).torus(0.0705, 0.006, [0, 0.03, 0], [Math.PI / 2, 0, 0]); b.torus(0.066, 0.006, [0, 0.07, 0], [Math.PI / 2, 0, 0]);
    b.paint('#c9a36a', 0.5, 0.2).box(0.03, 0.03, 0.008, [0, 0.05, -0.07]);
    b.paint('#5a4a3a', 0, 0.1).cyl(0.016, 0.014, 0.024, [0, 0.21, 0], null, 8);
  }),
};

// ===================================================================================== lull_elixir
// Deviations: online games (slowMo ignored) get the projectile slow x0.4 once for 5 s in 12 m; offline the
// slow-motion itself does the job. Hostile test: projectile owner differs from the drinker.
const lull = {
  id: 'lull_elixir',
  costMode: 'cast',
  ...potion({
    onDrink(ctx, pl) {
      const g = ctx.game, o = ctx.owner;
      const online = g.modes?.current?.id === 'online';
      if (o === g.player && !online) g.slowMo?.(5, 0.35);
      g.vfx?.ring?.(_p.copy(pl.origin).setY(pl.origin.y + 0.1), null, { color: 0xe8d48a, radius: 8, life: 1, width: 0.5 });
      g.audio?.play?.('gravity_hum', pl.origin, { volume: 0.7, pitch: 0.6 });
      if (!online || !authority(ctx)) return;
      // slowed projectiles of THIS buff: pooled slot -> its spawn seed (re-rolled on reuse), so a recycled slot
      // is a new projectile and nothing leaks onto the shared pool objects
      const lulled = new Map();
      arsenalOf(g)?.buffs.add(o, 'lull_elixir', {
        duration: 5, color: '#e8d48a',
        tick() {
          const L = g.projectiles?.list; if (!L || !o.position) return;
          for (let i = 0; i < L.length; i++) {
            const p = L[i];
            if (!p || p.owner === o || lulled.get(p) === p.seed || !p.pos || p.pos.distanceToSquared(o.position) > 144) continue;
            lulled.set(p, p.seed); p.vel.multiplyScalar(0.4);
          }
        },
      });
    },
  }),
  model: makeModel((b) => {
    // NECK_HOLD (potion archetype): long-waisted hourglass, the fist on the waist, the small upper bulb above the thumb
    b.paint('#e8d48a', 0.8, 0.8).lathe([[0.001, 0.004], [0.042, 0.01], [0.046, 0.045], [0.036, 0.08], [0.014, 0.098], [0.011, 0.12], [0.011, 0.17],
      [0.014, 0.19], [0.03, 0.205], [0.036, 0.23], [0.032, 0.258], [0.001, 0.265]], null, null, 16);
    b.paint('#8a6a2a', 0.1, 0.7).cyl(0.052, 0.052, 0.012, [0, 0.0, 0], null, 12); b.cyl(0.04, 0.04, 0.01, [0, 0.268, 0], null, 12);
    for (let i = 0; i < 3; i++) { const a = i * 2.094; b.rod([Math.cos(a) * 0.047, 0.005, Math.sin(a) * 0.047], [Math.cos(a) * 0.047, 0.09, Math.sin(a) * 0.047], 0.0035, 0.0035, 5); }
  }),
};

// ===================================================================================== grove_scroll
// Deviations: swarm does not drift with the wind; hostiles take 2 magic damage per 0.4 s tick (5 dps; 'magic' not
// 'cut' so the sever system is untouched); the swarm is drawn as 28 orbiting glow motes; eaten wood only (flammable
// >= 0.3), max 20 pieces per tick, only on the authority.
const GROVE_PUFF = P_OPTS({ dir: new THREE.Vector3(0, 0.5, 0), spread: 1, speed: [0.5, 1.5], size: [0.05, 0.1], life: [0.4, 0.8], color: 0xb8e060 });
const groveC = COL('#a8e048');
function groveCast(ctx, point) {
  const g = ctx.game;
  const e = arsenalOf(g)?.entities.spawn(ctx, {
    key: 'grove_scroll', cap: 1, life: 7, pos: point,
    data: { eaten: 0, tick: 0 },
    update(e, dt) {
      const c = e.pos, R = 8, fx = e.ctx.spells?.fx;
      if (fx) {
        const t = e.age;
        for (let i = 0; i < 28; i++) {
          const a = t * (0.8 + (i % 5) * 0.15) + i * 2.4, r = R * 0.9 * Math.sqrt(hash01(7, i));
          const h = 0.5 + 3.5 * hash01(3, i) + 0.4 * Math.sin(t * 3 + i);
          fx.glows.add(c.x + Math.cos(a) * r, c.y + h, c.z + Math.sin(a) * r, 0.07, groveC.r, groveC.g, groveC.b, 0.9, 0.6);
        }
      }
      e.data.tick -= dt; if (e.data.tick > 0) return true;
      e.data.tick = 0.4;
      if (g.fire?.intensityAt?.(c.x, c.z) > 0.3) {
        burst(g, 'emberShower', c, 1.5); g.audio?.play?.('fire_loop', c, { volume: 0.5 }); return false;
      }
      if (e.ctx.authority !== false) {
        let n = 0;
        g.pieces?.forEachInSphere?.(c, R, (p) => {
          if (n >= 20 || p.alive === false || !p.material || !(p.material.flammable >= 0.3)) return;
          n++;
          burst(g, 'woodSplinters', p.position, 0.5); burst(g, 'leafBurst', p.position, 0.4);
          g.pieces.damagePiece(p, 30, 'cut', p.position, e.owner);
        });
        forEachCombatant(e.ctx, c, R, (t, pt) => hurt(e.ctx, t, 2, 'magic', pt, _up));
      }
      g.particles?.emit?.('chip', _p.set(c.x, c.y + 1.5, c.z), 6, GROVE_PUFF);
      if (g.terrain && terrainEdit(e.ctx, 2)) { g.terrain.paint(c.x, c.z, R, 'grass', 0.3, 'min'); g.grass?.refresh?.(c, R); }
      g.audio?.play?.('wood_hit', c, { volume: 0.3, pitch: 1.7 });
      return true;
    },
  });
  if (e) burst(g, 'leafBurst', point, 1.2);
}
const grove = {
  id: 'grove_scroll',
  ...scroll({ unroll: 0.8, range: 30, radius: 8, surface: true, onCast(ctx, pt) { groveCast(ctx, pt); } }),
  model: makeModel((b) => { b.scroll({ w: 0.22, sheet: 0.16, paper: '#d8e0b0', knob: '#4a6a2a', ink: '#6fcf5a' }); }),
};

// ===================================================================================== bastion_scroll
// Deviations: ring radius 3-6 m from the hand gap (VR) or the hold time (desktop), passed to execute through
// pl.power; 16 blocks with one block missing behind the caster as the doorway (~1.2-2.4 m); popping in 1 per 0.04 s.
// Recast (or entity eviction) crumbles the old ring. The scroll marker still follows the aim (as every scroll).
function bastionBuild(ctx, pl) {
  const g = ctx.game, o = ctx.owner;
  const R = Math.max(3, Math.min(6, pl.power || 4));
  const cx = o.position.x, cz = o.position.z;
  const back = Math.atan2(-pl.dir.z, -pl.dir.x);
  const st = buildStructureFor(ctx);
  const N = 16;
  arsenalOf(g)?.entities.spawn(ctx, {
    key: 'bastion_scroll', cap: 1, life: 40, pos: o.position,
    data: { i: 0, acc: 0, pieces: [], st },
    update(e, dt) {
      const d = e.data;
      d.acc += dt;
      while (d.acc >= 0.04 && d.i < N) {
        d.acc -= 0.04;
        const i = d.i++;
        const a = back + (i + 0.5) / N * TAU;
        if (i === 0) continue;                                    // the doorway: first slot after the "behind" angle
        const h = i % 2 ? 2.8 : 2.2, w = TAU * R / N * 0.98;
        _p.set(cx + Math.cos(a) * R, 0, cz + Math.sin(a) * R);
        const gy = groundAt(g, _p, 3, 6);
        _p.y = gy + h / 2 - 0.1;
        _q.setFromAxisAngle(_up, Math.PI / 2 - a);
        _sz.set(w, h, 0.6);
        const piece = placeBox(e.ctx, { pos: _p, size: _sz, quat: _q, material: 'stone', structure: d.st, finalize: false });
        if (piece) {
          d.pieces.push(piece);
          burst(g, 'dustPuff', _p, 0.8); burst(g, 'stoneChips', _p, 0.6);
          g.audio?.play?.('stone_hit', _p, { volume: 0.5, pitch: 0.8 + 0.4 * hash01(1, i) });
        }
      }
      if (d.i >= N && !d.done) { d.done = true; g.pieces?.finalizeStructure?.(d.st); }
      return true;
    },
    end(e, reason) {
      const d = e.data;
      if (!d.done) { d.done = true; try { g.pieces?.finalizeStructure?.(d.st); } catch (err) { /* ignore */ } }
      if (reason === 'evicted') for (const p of d.pieces) if (p && p.alive !== false && p.static) g.pieces?.makeDynamic?.(p);
    },
  });
  _p.set(cx, o.position.y + 0.1, cz);
  g.vfx?.runeCircle?.(_p, null, R, 1.5, 0xe8c878);
  forEachCombatant(ctx, _p, R + 1.2, (c) => {
    const dx = c.position.x - cx, dz = c.position.z - cz, dist = Math.hypot(dx, dz);
    if (Math.abs(dist - R) > 1.2) return;
    _v.set(dx / (dist || 1), 0, dz / (dist || 1)); shove(ctx, c, _v, 5, 0.2);
  });
}
function buildStructureFor(ctx) { return buildStructure(ctx, 'bastion'); }
const bastionBase = scroll({ unroll: 0.8, range: 30, radius: 4, surface: false, onCast(ctx, pt, pl) { bastionBuild(ctx, pl); } });
const bastion = {
  id: 'bastion_scroll',
  ...bastionBase,
  hold(ctx, dt) {
    bastionBase.hold.call(this, ctx, dt);
    const st = ctx.state;
    st.bR = (ctx.game.rig?.isXR && ctx.local) ? 3 + 3 * Math.max(0, Math.min(1, (handGap(ctx) - 0.4) / 0.6)) : 3 + 3 * Math.max(0, Math.min(1, (ctx.t - 0.3) / 1.5));
  },
  release(ctx) {
    const base = ctx.cast, R = ctx.state.bR || 4;
    ctx.cast = function (o, d, p, x) { return base.call(this, o, d, R, x); };
    try { bastionBase.release.call(this, ctx); } finally { ctx.cast = base; }
  },
  model: makeModel((b) => { b.scroll({ w: 0.22, sheet: 0.16, paper: '#e0d0a8', knob: '#7a6a4a', ink: '#cdbb9a' }); }),
};

// ===================================================================================== tremor_scroll
// Deviations: centred on the caster (the scroll's ground marker follows the aim); 10 pulses of r 4 shocks at 6
// deterministic spots in r 14 (spec r20; 7 m/s up-biased, breakStatic), hostiles within 14 m take 5 impact and a 3 m/s
// hop; fissures: 4 trenches (12 m) laid one per pulse through the terrain throttle. Gesture: normal unroll hold
// (no slam detection).
const TREM_P = P_OPTS({ dir: new THREE.Vector3(0, 1, 0), spread: 0.8, speed: [1, 3], size: [0.2, 0.4], life: [0.5, 0.9], color: 0xb89a6a });
function tremorCast(ctx, pl) {
  const g = ctx.game, o = ctx.owner;
  const seed = Math.floor(pl.origin.x * 7 + pl.origin.z * 13) || 3;
  arsenalOf(g)?.entities.spawn(ctx, {
    key: 'tremor_scroll', cap: 1, life: 5, pos: o.position,
    data: { n: 0, acc: 0.5, tr: 0 },
    update(e, dt) {
      const d = e.data, c = e.pos;
      d.acc += dt;
      if (d.acc < 0.5 || d.n >= 10) return true;
      d.acc -= 0.5; const n = d.n++;
      g.vfx?.ring?.(_p.set(c.x, c.y + 0.1, c.z), null, { color: 0xc58b4a, radius: 14, life: 0.7, width: 0.5 });
      g.grass?.push?.(c, 14, 1);
      g.audio?.play?.('earth_rumble', c, { volume: 0.8, pitch: 0.8 });
      for (let k = 0; k < 6; k++) {
        const a = hash01(seed + n, k) * TAU, r = 3 + 11 * hash01(seed, n * 7 + k);
        _w.set(c.x + Math.cos(a) * r, c.y + 0.5, c.z + Math.sin(a) * r);
        if (e.ctx.authority !== false || true) g.pieces?.applyImpulseSphere?.(_w, 4, 7, { dir: _up, coneCos: -1, up: 0.8, breakStatic: true, owner: e.owner });
        g.particles?.emit?.('dust', _w, 4, TREM_P);
      }
      forEachCombatant(e.ctx, c, 14, (t, pt) => { if (t.grounded === false) return; hurt(e.ctx, t, 5, 'impact', pt, _up); shove(e.ctx, t, _up, 3, 1); });
      while (d.tr < 4 && d.tr <= n && g.terrain && terrainEdit(e.ctx, 4)) {
        const a = d.tr / 4 * TAU + 0.4 + hash01(seed, 99) * 0.5;
        g.terrain.trench(c.x + Math.cos(a) * 2, c.z + Math.sin(a) * 2, c.x + Math.cos(a) * 14, c.z + Math.sin(a) * 14, 0.8, 0.7);
        burst(g, 'dirtSpray', _w.set(c.x + Math.cos(a) * 8, c.y, c.z + Math.sin(a) * 8), 1.2);
        d.tr++; break;
      }
      return true;
    },
  });
  burst(g, 'dustPuff', _p.set(o.position.x, o.position.y, o.position.z), 1.5);
}
const tremor = {
  id: 'tremor_scroll',
  ...scroll({ unroll: 0.8, range: 30, radius: 6, surface: false, onCast(ctx, pt, pl) { tremorCast(ctx, pl); } }),
  model: makeModel((b) => { b.scroll({ w: 0.22, sheet: 0.16, paper: '#c8a070', knob: '#6a4a2a', ink: '#ff9a4a' }); }),
};

// ===================================================================================== torrent_scroll
// Deviations: the dome is a single additive hemisphere (no caustic scroll); shock conduction via the 'damage'
// event (type shock, once per 0.5 s); creatures are slowed by shoves each 0.2 s (position-delta velocity).
// Rubble tagged: damping 3, gravity 0.35 (max 60), restored on leaving / end.
const TOR = { R: 8, maxTag: 60 };
const TOR_BUBBLE = P_OPTS({ dir: new THREE.Vector3(0, 1, 0), spread: 0.2, speed: [0.5, 1.2], size: [0.04, 0.09], life: [0.8, 1.5], color: 0xbfe8ff });
const TOR_IMP = { owner: null };
function torrentListen(g) {
  listenOnce(g, 'damage#torrent', (ev) => {
    if (!ev || ev.type !== 'shock' || !(ev.amount > 0)) return;
    const e = entOf(g, 'torrent_scroll'); if (!e || e.data.busy || g.time.now < e.data.shockT) return;
    const t = ev.target; if (!t?.position || t.position.distanceToSquared(e.pos) > TOR.R * TOR.R) return;
    e.data.shockT = g.time.now + 0.5; e.data.busy = true;
    try { g.worldFX?.shock?.(e.pos, TOR.R, ev.amount * 0.5, ev.source || e.owner, { pieces: false, ignite: false }); } finally { e.data.busy = false; }
  });
}
function torrentRestore(d) {
  for (let i = 0; i < d.nTag; i++) {
    const b = d.bodies[i]; if (!b) continue;
    try { b.setLinearDamping(d.damp[i]); b.setGravityScale(d.grav[i], true); } catch (err) { /* body gone */ }
    d.bodies[i] = null;
  }
  d.nTag = 0;
}
function torrentCast(ctx, point) {
  const g = ctx.game; torrentListen(g);
  const d = { tick: 0, shockT: 0, busy: false, nTag: 0, bodies: new Array(TOR.maxTag).fill(null), pieces: new Array(TOR.maxTag).fill(null), damp: new Float32Array(TOR.maxTag), grav: new Float32Array(TOR.maxTag), mesh: null, prev: new Map() };
  const geo = new THREE.SphereGeometry(TOR.R, 24, 10, 0, TAU, 0, Math.PI / 2);
  const mat = new THREE.MeshBasicMaterial({ color: 0x4fb6e8, transparent: true, opacity: 0.16, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide });
  d.mesh = new THREE.Mesh(geo, mat); d.mesh.position.copy(point); d.mesh.scale.setScalar(0.1); d.mesh.frustumCulled = false;
  g.scene?.add(d.mesh);
  g.worldFX?.wet?.(point, TOR.R, ctx.owner); g.fire?.extinguish?.(point, TOR.R + 1); g.water?.splash?.(point, 3);
  g.vfx?.ring?.(_p.copy(point).setY(point.y + 0.1), null, { color: 0xdff6ff, radius: TOR.R, life: 1, width: 0.6 });
  arsenalOf(g)?.entities.spawn(ctx, {
    key: 'torrent_scroll', cap: 1, life: 8, pos: point, data: d,
    update(e, dt) {
      const c = e.pos, s = Math.min(1, e.age / 0.4); d.mesh.scale.setScalar(0.1 + 0.9 * s);
      d.mesh.material.opacity = 0.12 + 0.05 * Math.sin(e.age * 2);
      // projectiles
      const L = g.projectiles?.list;
      if (L) for (let i = 0; i < L.length; i++) {
        const p = L[i]; if (!p?.pos || !p.vel || p.pos.distanceToSquared(c) > TOR.R * TOR.R) continue;
        if (p.vel.lengthSq() > 64) {
          p.vel.multiplyScalar(Math.max(0, 1 - 4 * dt));
          if (Math.random() < dt * 20) g.particles?.emit?.('water', p.pos, 1, TOR_BUBBLE);
        }
      }
      d.tick -= dt; if (d.tick > 0) return true;
      d.tick = 0.2;
      g.fire?.extinguish?.(c, TOR.R + 1);
      g.particles?.emit?.('water', _p.set(c.x + (Math.random() - 0.5) * 10, c.y + 0.3, c.z + (Math.random() - 0.5) * 10), 3, TOR_BUBBLE);
      // untag pieces that left
      for (let i = 0; i < d.nTag; i++) {
        const p = d.pieces[i];
        if (!p || p.alive === false || !p.body || p.position.distanceToSquared(c) > TOR.R * TOR.R * 1.1) {
          try { d.bodies[i]?.setLinearDamping(d.damp[i]); d.bodies[i]?.setGravityScale(d.grav[i], true); } catch (err) { /* gone */ }
          d.nTag--; d.bodies[i] = d.bodies[d.nTag]; d.pieces[i] = d.pieces[d.nTag]; d.damp[i] = d.damp[d.nTag]; d.grav[i] = d.grav[d.nTag];
          d.bodies[d.nTag] = null; d.pieces[d.nTag] = null; i--;
        }
      }
      g.pieces?.forEachInSphere?.(c, TOR.R, (p) => {
        if (p.static || !p.body || d.nTag >= TOR.maxTag || p._torr === e) return;
        for (let i = 0; i < d.nTag; i++) if (d.pieces[i] === p) return;
        const b = p.body, i = d.nTag++;
        d.bodies[i] = b; d.pieces[i] = p; d.damp[i] = b.linearDamping?.() ?? 0; d.grav[i] = b.gravityScale?.() ?? 1;
        b.setLinearDamping(3); b.setGravityScale(0.35, true);
      });
      // creatures
      forEachCombatant(e.ctx, c, TOR.R, (t) => {
        if (t.status) { t.status.wet = 1; t.status.burn = 0; }
        let pv = d.prev.get(t); if (!pv) { pv = new THREE.Vector3().copy(t.position); d.prev.set(t, pv); }
        _v.subVectors(t.position, pv).multiplyScalar(1 / 0.2); pv.copy(t.position); _v.y = 0;
        const sp = _v.length();
        if (sp > 0.8) { _v.multiplyScalar(-1 / sp); shove(e.ctx, t, _v, sp * 0.5, 0); }
      });
      return true;
    },
    end(e) {
      torrentRestore(d);
      if (d.mesh) { g.scene?.remove(d.mesh); d.mesh.geometry.dispose(); d.mesh.material.dispose(); d.mesh = null; }
      g.particles?.burst && burst(g, 'splash', e.pos, 2);
      g.audio?.play?.('splash', e.pos, { volume: 0.7 });
      void TOR_IMP;
    },
  });
}
const torrent = {
  id: 'torrent_scroll',
  ...scroll({ unroll: 0.8, range: 25, radius: 8, surface: false, onCast(ctx, pt) { torrentCast(ctx, pt); } }),
  model: makeModel((b) => { b.scroll({ w: 0.22, sheet: 0.16, paper: '#cfe6ee', knob: '#2a5a7a', ink: '#4fb6e8' }); }),
};

// ===================================================================================== skyfall_scroll
// Deviations: refuses (fizzle) while gravity is not normal (sandbox toggle); gravity blends over 0.5 s both ways;
// every peer applies it in execute (so it is replicated); owner fall damage prevented while it lasts + 2 s.
const SKY_MOTE = P_OPTS({ dir: new THREE.Vector3(0, 1, 0), spread: 0.4, speed: [0.3, 1], size: [0.05, 0.1], life: [1, 2], color: 0xb89cff });
function skyfallCast(ctx, pl) {
  const g = ctx.game, o = ctx.owner, ph = g.physics;
  if (!ph?.setGravityScale || !ph.world?.gravity) return;
  const cur = ph.world.gravity.y / WORLD.gravity;
  if (Math.abs(cur - 1) > 0.01) { ctx.fizzle?.('gravity'); return; }
  if (entOf(g, 'skyfall_scroll')) { ctx.fizzle?.('active'); return; }
  const T = 8;
  _p.copy(o.position); _p.y += 0.8;
  g.worldFX?.impulse?.(_p, 14, 4, { up: 1, affectPlayer: false, breakStatic: false, owner: o });
  g.vfx?.ring?.(_w.set(o.position.x, o.position.y + 0.1, o.position.z), null, { color: 0x9a7bff, radius: 14, life: 1.5, width: 0.6 });
  g.audio?.play?.('gravity_hum', o.position, { volume: 0.7, pitch: 1.4 });
  if (o === g.player) arsenalOf(g)?.buffs.add(o, 'skyfall_scroll', { duration: T + 2, motion: { noFallDamage: true }, color: '#9a7bff' });
  arsenalOf(g)?.entities.spawn(ctx, {
    key: 'skyfall_scroll', cap: 1, life: T + 0.5, pos: o.position, data: { acc: 0 },
    update(e, dt) {
      const age = e.age, k = Math.min(1, age / 0.5, (T + 0.5 - age) / 0.5);
      ph.setGravityScale(1 - 0.75 * Math.max(0, k));
      e.pos.copy(o.position);
      e.data.acc += dt;
      if (e.data.acc > 0.15) {
        e.data.acc = 0;
        const a = Math.random() * TAU, r = 3 + Math.random() * 14;
        g.particles?.emit?.('magic', _w.set(e.pos.x + Math.cos(a) * r, e.pos.y + 0.3 + Math.random() * 2, e.pos.z + Math.sin(a) * r), 2, SKY_MOTE);
      }
      return true;
    },
    end(e) {
      ph.setGravityScale(1);
      if (o === g.player) o.noFallDamageUntil = Math.max(o.noFallDamageUntil ?? -1, g.time.now + 2);
      g.audio?.play?.('land', e.pos, { volume: 0.6, pitch: 0.7 });
    },
  });
  void pl;
}
const skyfall = {
  id: 'skyfall_scroll',
  ...scroll({ unroll: 0.8, range: 30, radius: 4, surface: false, onCast(ctx, pt, pl) { skyfallCast(ctx, pl); } }),
  model: makeModel((b) => { b.scroll({ w: 0.22, sheet: 0.16, paper: '#c8c0e8', knob: '#4a3a8a', ink: '#c8d8ff' }); }),
};

export default [cloudstep, wellspring, ember, stonehide, lull, grove, bastion, tremor, torrent, skyfall];
