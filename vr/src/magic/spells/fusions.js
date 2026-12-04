// Fusions: press both triggers with the hands together (flat: both mouse buttons together), pull the
// hands apart to release. Pairs are order-independent; any other pair of spells = 増幅 (amplify the
// right-hand spell, power 2). Fusion defs: { id, kind:'fusion', pair:[a,b], cost | costFor(R,L),
// available?(R,L), prepare?(ctx, extra), execute(ctx, payload) }.
import * as THREE from 'three';
import * as kit from '../kit.js';
import { RiftBlade, swingBasis } from './rift.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3();
const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _s = new THREE.Vector3(), _e = new THREE.Euler();
const _up = new THREE.Vector3(0, 1, 0), _c = new THREE.Color();
const _combat = [];

// ------------------------------------------------------------------------------------ 炎嵐 firestorm
class FireTornado {
  constructor(spells, owner, authority, origin, dir, local) {
    this.spells = spells; this.game = spells.game; this.owner = owner; this.authority = authority;
    this.pos = origin.clone(); this.dir = new THREE.Vector3(dir.x, 0, dir.z);
    if (this.dir.lengthSq() < 1e-4) this.dir.set(0, 0, -1);
    this.dir.normalize();
    this.pos.addScaledVector(this.dir, 3);
    this.age = 0; this.life = 5; this.tick = 0; this.light = 0; this.local = local;
    this.loop = this.game.audio?.play?.('fire_loop', this.pos, { loop: true, volume: 1, pitch: 0.8 }) || null;
    this.game.audio?.play?.('gust', this.pos, { volume: 1, pitch: 0.7 });
  }
  update(dt) {
    const g = this.game, ter = g.terrain;
    this.age += dt;
    if (this.age > this.life) return false;
    this.pos.addScaledVector(this.dir, 3.2 * dt);
    if (ter && ter.inside(this.pos.x, this.pos.z)) this.pos.y = ter.heightAt(this.pos.x, this.pos.z);
    this.loop?.setPosition?.(this.pos);
    const k = Math.min(1, this.age / 0.4) * Math.min(1, (this.life - this.age) / 0.6);
    // effects every 0.25 s
    this.tick -= dt;
    if (this.tick <= 0) {
      this.tick = 0.25;
      _p.copy(this.pos); _p.y += 1.2;
      if (this.authority) g.worldFX?.heat?.(_p, 2.8, 0.6, this.owner); else g.fire?.ignite?.(this.pos, 2, 0.6, this.owner);
      g.pieces?.pullSphere?.(_p, 5, 7, 0.25);
      const list = kit.combatantsCopy(g, _combat);
      for (const c of list) {
        if (c === this.owner || !c.alive || (this.owner && !g.isHostile(this.owner, c))) continue;
        kit.aimPointOf(c, _a);
        _d.subVectors(this.pos, _a); _d.y = 0;
        const dist = _d.length();
        if (dist > 4.5) continue;
        if (dist < 2.6) kit.hurtAs(g, this.owner, this.authority, c, 7, 'fire', _a, null);
        if (this.authority || c === g.player) {
          _d.normalize().multiplyScalar(2.2); _d.y = 3.2;
          _b.crossVectors(_up, _d).setLength(2.5); _d.add(_b);                  // swirl
          c.applyImpulse?.(_d.multiplyScalar((c.mass || 80) * 0.35));
        }
      }
    }
    // visuals: three helices of fire rising, a glowing base, embers
    const fx = this.spells.fx, rib = fx.ribbons, gl = fx.glows, t = this.age;
    for (let hlx = 0; hlx < 3; hlx++) {
      rib.start();
      for (let i = 0; i <= 14; i++) {
        const q = i / 14, h = q * 7, r = 0.5 + q * q * 2.4, ang = t * 7 + hlx * 2.094 + q * 6;
        const hot = 1 - q;
        rib.point(this.pos.x + Math.cos(ang) * r, this.pos.y + h, this.pos.z + Math.sin(ang) * r,
          0.12 + 0.35 * q, 1, 0.35 + 0.45 * hot, 0.08 + 0.2 * hot, 0.75 * k * (0.3 + 0.7 * Math.sin(Math.PI * q)), 0.35 * hot);
      }
      rib.end();
    }
    for (let i = 0; i < 6; i++) {
      const q = ((t * 0.9 + i / 6) % 1), ang = -t * 5 + i * 1.7, r = 0.4 + q * 2;
      gl.add(this.pos.x + Math.cos(ang) * r, this.pos.y + q * 6.5, this.pos.z + Math.sin(ang) * r, 0.5 + q * 0.9, 1, 0.45, 0.12, 0.45 * k * (1 - q), 0.3);
    }
    gl.add(this.pos.x, this.pos.y + 0.6, this.pos.z, 3.2, 1, 0.4, 0.1, 0.4 * k, 0.15);
    if (Math.random() < dt * 30) { _p.copy(this.pos); _p.x += (Math.random() - 0.5) * 2; _p.z += (Math.random() - 0.5) * 2; g.particles?.emit?.('fire', _p, 2, null); }
    if (Math.random() < dt * 20) { _p.copy(this.pos); _p.y += Math.random() * 5; g.particles?.emit?.('ember', _p, 2, null); }
    this.light -= dt;
    if (this.light <= 0) { this.light = 0.3; _p.copy(this.pos); _p.y += 2; g.vfx?.light?.(_p, 0xff7a2a, 40, 0.35); }
    return true;
  }
  dispose() { this.loop?.stop?.(0.4); this.loop = null; }
}

// ------------------------------------------------------------------------------------ 岩核 boulderhurl
class BoulderHurl {
  constructor(spells, owner, authority, origin, dir) {
    this.spells = spells; this.game = spells.game; this.owner = owner; this.authority = authority;
    this.origin = origin.clone(); this.dir = dir.clone(); this.age = 0;
    const g = this.game, ter = g.terrain;
    _d.set(dir.x, 0, dir.z); if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
    _b.crossVectors(_d, _up).normalize();
    this.rocks = [];
    for (let i = 0; i < 6; i++) {
      const u = (i - 2.5) / 2.5;
      const p = this.origin.clone().addScaledVector(_d, 2.2 - Math.abs(u) * 0.8).addScaledVector(_b, u * 2.2);
      if (ter && ter.inside(p.x, p.z)) p.y = ter.heightAt(p.x, p.z);
      const top = p.clone(); top.y = this.origin.y + 1.2 + Math.sin((i / 5) * Math.PI) * 0.8;
      this.rocks.push({
        from: p, to: top, size: 0.75 + Math.random() * 0.35, launched: false, delay: 0.45 + i * 0.06,
        rot: new THREE.Euler(Math.random() * 3, Math.random() * 3, Math.random() * 3),
        color: new THREE.Color().setHSL(0.08, 0.12, 0.33 + Math.random() * 0.08),
      });
      g.particles?.burst?.('dirtSpray', p, 0.6, _up);
    }
    g.audio?.play?.('earth_rumble', this.origin, { volume: 1 });
    g.terrain?.crater?.(this.origin.x + _d.x * 2.2, this.origin.z + _d.z * 2.2, 2.4, 0.3, { owner });
  }
  update(dt) {
    const g = this.game, fx = this.spells.fx;
    this.age += dt;
    let live = 0;
    for (const r of this.rocks) {
      if (r.launched) continue;
      live++;
      const k = Math.min(1, this.age / 0.45), e = 1 - (1 - k) * (1 - k);
      _p.lerpVectors(r.from, r.to, e);
      _p.y += Math.sin(this.age * 6 + r.size * 10) * 0.05 * k;
      r.rot.y += dt * 2; r.rot.x += dt;
      _q.setFromEuler(r.rot); _s.setScalar(r.size);
      _m.compose(_p, _q, _s);
      fx.blocks.add(_m, r.color, 0.25 + 0.5 * k);
      fx.glows.add(_p.x, _p.y, _p.z, r.size * 1.6, 0.55, 0.4, 1, 0.25 * k, 0);
      if (this.age >= r.delay) {
        r.launched = true;
        kit.assistDir(g, this.owner, _p, this.dir, 8, 60, _d);
        _d.multiplyScalar(26); _d.y += 1.5;
        const pr = g.projectiles?.spawn?.('boulder', _p, _d, this.owner, { size: r.size * 0.6, radius: r.size * 0.55 });
        if (pr) pr.authority = this.authority;
        g.audio?.play?.('whoosh', _p, { volume: 0.8, pitch: 0.6 });
      }
    }
    return live > 0;
  }
}

// ------------------------------------------------------------------------------------ defs
const SHARD = { onHit: null, color: '#b8ecff', power: 1 };

export const FUSIONS = [
  {
    id: 'firestorm', kind: 'fusion', pair: ['fireball', 'gust'], name: '炎嵐', glyph: '嵐', color: '#ff8a3a',
    cost: 35, cooldown: 1.2, rarity: 4,
    description: '火球＋突風：前進する炎の竜巻。敵を巻き上げ、草原を焼き払う。',
    execute(ctx, pl) { ctx.spells.effects.add(new FireTornado(ctx.spells, ctx.owner, ctx.authority !== false, pl.origin, pl.dir, ctx.local)); },
  },
  {
    id: 'stormshards', kind: 'fusion', pair: ['frost', 'lightning'], name: '雷氷', glyph: '氷', color: '#b8ecff',
    cost: 30, cooldown: 1, rarity: 4,
    description: '氷霜＋雷撃：帯電した氷の矢を扇状に七本放つ。命中すると雷が連鎖する。',
    execute(ctx, pl) {
      const g = ctx.game;
      const hitCtx = { game: g, owner: ctx.owner, spells: ctx.spells, authority: ctx.authority !== false, local: false, inExecute: true };
      SHARD.onHit = (p, hit) => { if (hit.target) kit.chain(hitCtx, hit.target, 2, 7, 8, _c.set('#c9b8ff'), 0.04, 'shock'); };
      _b.crossVectors(pl.dir, _up); if (_b.lengthSq() < 1e-4) _b.set(1, 0, 0); _b.normalize();
      for (let i = 0; i < 7; i++) {
        const a = (i - 3) * 6 * Math.PI / 180;
        _d.copy(pl.dir).applyAxisAngle(_up, a).normalize().multiplyScalar(38);
        _p.copy(pl.origin).addScaledVector(_b, (i - 3) * 0.06);
        const pr = g.projectiles?.spawn?.('iceShard', _p, _d, ctx.owner, SHARD);
        if (pr) pr.authority = ctx.authority !== false;
      }
      SHARD.onHit = null;
      g.audio?.play?.('lightning', pl.origin, { volume: 0.7, pitch: 1.4 });
      g.audio?.play?.('ice_crack', pl.origin, { volume: 0.8 });
      ctx.spells.effects.bolt(pl.origin, _p.copy(pl.origin).addScaledVector(pl.dir, 1.5), _c.set('#c9e8ff'), 0.05, 0.15, 2);
    },
  },
  {
    id: 'boulderhurl', kind: 'fusion', pair: ['earth', 'gravity'], name: '岩核', glyph: '核', color: '#b08cff',
    cost: 40, cooldown: 1.4, rarity: 4,
    description: '隆起＋重力核：大地から六つの岩塊を引き剥がして浮かせ、狙った先へ次々と撃ち出す。',
    execute(ctx, pl) { ctx.spells.effects.add(new BoulderHurl(ctx.spells, ctx.owner, ctx.authority !== false, pl.origin, pl.dir)); },
  },
  {
    id: 'crosscut', kind: 'fusion', pair: ['rift', 'rift'], name: '十字断', glyph: '十', color: '#ff2a40',
    cost: 45, cooldown: 1.5, rarity: 5,
    description: '断界＋断界：十字に交差する二枚の斬撃。前方の全てを四つに断つ。',
    execute(ctx, pl) {
      _a.crossVectors(pl.dir, _up); if (_a.lengthSq() < 1e-4) _a.set(1, 0, 0); _a.normalize();
      for (let k = 0; k < 2; k++) {
        _s.copy(_a).applyAxisAngle(pl.dir, Math.PI / 4 + k * Math.PI / 2);
        ctx.spells.effects.add(new RiftBlade(ctx.spells, ctx.owner, ctx.authority !== false, pl.origin, pl.dir, _s, { halfWidth: 4, damage: 50, color: this.color, local: ctx.local }));
      }
      ctx.game.audio?.play?.('rift_whoosh', pl.origin, { volume: 1, pitch: 0.8 });
      ctx.game.vfx?.flash?.(pl.origin, 0xff3050, 1.6, 0.15);
    },
  },
  {
    id: 'amplify', kind: 'fusion', pair: null, name: '増幅', glyph: '増', color: '#ffffff', cost: 0, cooldown: 1, rarity: 3,
    description: '同じ組み合わせ以外の二つの魔法を合わせると、右手の魔法が強化されて放たれる。',
    costFor(R) { return Math.max(20, (R.cost || 0) * 1.5); },
    available(R) { return !!R.execute && !R.ult && R.kind === 'spell'; },
    prepare(ctx, extra) {
      const d = ctx.spells.defs.get(extra.right);
      if (d && d.aimsGround) { const pt = kit.aimGround(ctx, 40, true); if (pt) extra.point = [pt.x, pt.y, pt.z]; }
      if (d && d.id === 'rift' && ctx.hand) { swingBasis(ctx.hand, ctx.hand.aimDir, _s, _a, 0.25); extra.s = [_s.x, _s.y, _s.z]; }
    },
    execute(ctx, pl) {
      const ex = pl.extra || {}, d = ctx.spells.defs.get(ex.right);
      if (!d || !d.execute) return;
      const prevDef = ctx.def;
      _p.copy(pl.origin);
      if (ex.point) pl.origin.fromArray(ex.point);
      else if (d.aimsGround) { pl.origin.addScaledVector(pl.dir, 6); const ter = ctx.game.terrain; if (ter && ter.inside(pl.origin.x, pl.origin.z)) pl.origin.y = ter.heightAt(pl.origin.x, pl.origin.z); }
      pl.power = 2;
      const saved = pl.extra; pl.extra = ex.s ? { s: ex.s } : null;
      ctx.def = d;
      try { d.execute(ctx, pl); } finally { ctx.def = prevDef; pl.extra = saved; pl.origin.copy(_p); }
      ctx.game.vfx?.ring?.(pl.origin, pl.dir, { color: 0xffffff, radius: 1.4, life: 0.3, width: 0.1 });
    },
  },
];
