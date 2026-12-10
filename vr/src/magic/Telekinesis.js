// Telekinesis (both grips, always available, 0 mana) — DESIGN.md "Telekinesis".
// Point at debris (or a grabbable small enemy) and squeeze the grip: it is pulled to float ~1.2 m in front
// of the hand and follows it through a velocity spring. Release while swinging = throw with hand velocity
// x 2.4 (+ aim assist); pull the trigger while holding = push-throw along the aim (flat mode: release the
// grip = throw at the crosshair). Static pieces < 600 kg are knocked loose; one grip lifts ~900 kg, two
// grips on the same object up to 2500 kg (heavier = it drags). Works for any HandLike (AI: grab/release).
//
// API: telekinesis.grab(hand, target, owner?) -> hold|null   telekinesis.release(hand, throwVel?)
//      telekinesis.releaseAll()  telekinesis.holds (array)  telekinesis.isHolding(hand)  telekinesis.holdOf(hand)
//      telekinesis.pickTarget(hand, owner?) -> {target, kind:'piece'|'actor', point, distance} | null
// Pieces: piece.heldBy = hold, piece.thrower = owner, collider groups -> COLLIDE.held while held.
// Actors (optional): actor.grabbable, actor.tkGrab(hold) -> false to refuse, actor.tkMove(targetPos, vel, dt),
//   actor.tkRelease(vel) (otherwise their applyImpulse is used).
// Entries can keep the grip for themselves with def.usesGrip = true (telekinesis then ignores that hand), or only for
// the moment with def.claimsGrip(ctx) -> bool (rift: while traced strokes wait for the grip release).
import * as THREE from 'three';
import * as kit from './kit.js';
import { COLLIDE } from '../core/config.js';

const RANGE = 25, HOLD_DIST = 1.2, LOOSEN_MAX = 600, HAND_CAP = 900, MAX_MASS = 2500;
const TK_COLOR = new THREE.Color('#9fd8ff');
const _p = new THREE.Vector3(), _t = new THREE.Vector3(), _v = new THREE.Vector3(), _d = new THREE.Vector3();
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3();
const _pick = { target: null, kind: null, point: new THREE.Vector3(), distance: 0 };
const _vec = { x: 0, y: 0, z: 0 };
const SPARK = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.3, 1.2], size: [0.05, 0.1], life: [0.3, 0.6], color: TK_COLOR };

const alive = (pc) => pc && !pc.removed && pc.body && (!pc.body.isValid || pc.body.isValid());

export class Telekinesis {
  constructor(game) {
    this.game = game;
    this.holds = [];
    this._aim = { left: null, right: null };
    this._ms = 0;
  }
  init() {}

  /** What a hand points at (dynamic/static piece or grabbable actor). Reused result. */
  pickTarget(hand, owner = this.game.player) {
    const g = this.game;
    _pick.target = null; _pick.kind = null; _pick.distance = RANGE;
    let piece = null, dist = RANGE;
    if (g.pieces?.pick) {
      piece = g.pieces.pick(hand.aimPos, hand.aimDir, RANGE) || null;
      if (piece && piece.position) dist = piece.position.distanceTo(hand.aimPos);
    } else {
      const hit = kit.raycast(g, hand.aimPos, hand.aimDir, RANGE, kit.Q.pieces, owner);
      if (hit && hit.owner && hit.owner.kind === 'piece') { piece = hit.owner; dist = hit.distance; _pick.point.copy(hit.point); }
    }
    if (piece && piece.heldBy && piece.heldBy.owner !== owner) piece = null;
    if (piece) { _pick.target = piece; _pick.kind = 'piece'; _pick.distance = dist; if (piece.position) _pick.point.copy(piece.position); }
    // grabbable actors (small enemies): closest one near the ray, nearer than the piece
    const list = g.actors?.list;
    if (Array.isArray(list)) {
      for (const a of list) {
        if (!a.alive || !a.grabbable || a === owner) continue;
        kit.aimPointOf(a, _a);
        _d.subVectors(_a, hand.aimPos);
        const along = _d.dot(hand.aimDir);
        if (along < 0.3 || along > _pick.distance) continue;
        const off = _d.addScaledVector(hand.aimDir, -along).length();
        if (off > (a.radius || 0.4) + 0.35 + along * 0.02) continue;
        _pick.target = a; _pick.kind = 'actor'; _pick.distance = along; _pick.point.copy(_a);
      }
    }
    return _pick.target ? _pick : null;
  }

  holdOf(hand) { for (const h of this.holds) if (h.hands.includes(hand)) return h; return null; }
  isHolding(hand) { return !!this.holdOf(hand); }

  /** Grab `target` (piece or actor; default: what the hand points at) with `hand` for `owner`. */
  grab(hand, target = null, owner = this.game.player) {
    const g = this.game;
    if (!hand || this.isHolding(hand)) return null;
    let kind = null;
    if (!target) { const p = this.pickTarget(hand, owner); if (!p) return null; target = p.target; kind = p.kind; }
    else kind = target.kind === 'piece' ? 'piece' : 'actor';
    // second hand joins an existing hold of the same object
    for (const h of this.holds) {
      if (h.target === target) {
        if (h.owner !== owner) return null;
        h.hands.push(hand); this._feedback(hand, h, true);
        return h;
      }
    }
    const mass = kind === 'piece' ? (target.mass || 50) : (target.mass || 60);
    if (mass > MAX_MASS) { hand.haptic?.(0.3, 60); return null; }
    if (kind === 'piece') {
      if (!alive(target)) return null;
      if (target.static) {
        if (mass > LOOSEN_MAX) { hand.haptic?.(0.4, 80); g.particles?.burst?.('stoneChips', target.position || hand.aimPos, 0.3); return null; }
        g.pieces?.makeDynamic?.(target);
      }
    } else if (typeof target.tkGrab === 'function' && target.tkGrab(null) === false) return null;
    const hold = {
      target, kind, owner, hands: [hand], mass, age: 0, dist: 0, prevGroups: null, collider: null,
      pending: kind === 'piece' && !!target.static, prevGravity: 1, color: TK_COLOR,
    };
    if (kind === 'piece') {
      target.heldBy = hold; target.thrower = owner;
      hold.collider = target.collider || null;
      if (!hold.pending) this._attachPiece(hold);
    } else if (typeof target.tkGrab === 'function') target.tkGrab(hold);
    const pos = this._targetPos(hold, _p);
    hold.dist = Math.max(HOLD_DIST, pos.distanceTo(hand.aimPos));
    this.holds.push(hold);
    this._feedback(hand, hold, false);
    return hold;
  }

  _attachPiece(hold) {
    const pc = hold.target, col = hold.collider;
    hold.pending = false;
    try {
      if (col && col.isValid?.() !== false) { hold.prevGroups = col.collisionGroups(); col.setCollisionGroups(COLLIDE.held); }
      if (alive(pc)) { hold.prevGravity = pc.body.gravityScale?.() ?? 1; pc.body.setGravityScale?.(0, true); pc.body.wakeUp?.(); }
    } catch (e) { this.game.reportError('telekinesis.attach', e); }
  }

  _feedback(hand, hold, join) {
    const g = this.game;
    hand.haptic?.(join ? 0.5 : 0.7, 50);
    g.audio?.play?.('tk_grab', this._targetPos(hold, _p), { volume: 0.8 });
    g.particles?.emit?.('magic', _p, 6, SPARK);
  }

  _targetPos(hold, out) {
    const t = hold.target;
    if (hold.kind === 'piece') return out.copy(t.position || _p);
    return kit.aimPointOf(t, out);
  }

  /** Release the hand's hold. throwVel: world m/s (null = drop with the current velocity). */
  release(hand, throwVel = null) {
    const h = this.holdOf(hand);
    if (!h) return false;
    h.hands.splice(h.hands.indexOf(hand), 1);
    if (h.hands.length && !throwVel) return true;               // the other hand keeps it
    this._end(h, throwVel, hand);
    return true;
  }

  _end(h, throwVel, hand) {
    const g = this.game, t = h.target;
    const i = this.holds.indexOf(h); if (i >= 0) this.holds.splice(i, 1);
    if (h.kind === 'piece') {
      if (t.heldBy === h) t.heldBy = null;
      if (alive(t)) {
        try {
          if (h.collider && h.prevGroups !== null && h.collider.isValid?.() !== false) h.collider.setCollisionGroups(h.prevGroups);
          if (!h.pending) t.body.setGravityScale?.(h.prevGravity ?? 1, true);
          if (throwVel) {
            _vec.x = throwVel.x; _vec.y = throwVel.y; _vec.z = throwVel.z;
            t.body.setLinvel(_vec, true);
            t.body.enableCcd?.(true);
            t.thrower = h.owner;
          }
        } catch (e) { g.reportError('telekinesis.release', e); }
      }
    } else if (t.alive !== false) {
      if (typeof t.tkRelease === 'function') t.tkRelease(throwVel || null, h);
      else if (throwVel && t.applyImpulse) { _v.copy(throwVel).multiplyScalar((t.mass || 60) * 0.9); t.applyImpulse(_v); }
      t.thrower = h.owner;
    }
    if (throwVel) {
      this._targetPos(h, _p);
      g.audio?.play?.('tk_throw', _p, { volume: 0.9 });
      g.particles?.burst?.('magicSparkle', _p, 0.6, null, { color: TK_COLOR });
      hand?.haptic?.(0.9, 60);
    }
    for (const hh of h.hands) hh.haptic?.(0.3, 30);
    h.hands.length = 0;
  }

  releaseAll() { while (this.holds.length) this._end(this.holds[this.holds.length - 1], null, null); }

  /** Throw velocity from a hand release (hand velocity x 2.4 + aim assist; flat mode: toward the crosshair). */
  throwVelocity(hand, owner, out, flat) {
    const g = this.game;
    if (flat) {
      kit.assistDir(g, owner, hand.aimPos, hand.aimDir, 6, 60, out);
      return out.multiplyScalar(22).addScaledVector(hand.vel, 1.2);
    }
    out.copy(hand.vel).multiplyScalar(2.4);
    const sp = out.length();
    if (sp > 4) {
      _d.copy(out).divideScalar(sp);
      kit.assistDir(g, owner, hand.aimPos, _d, 9, 60, _c);
      if (kit.lastAssistTarget()) out.copy(_d.lerp(_c, 0.6).normalize()).multiplyScalar(sp);
    }
    if (sp > 45) out.setLength(45);
    return out;
  }

  update(dt) {
    const t0 = performance.now(), g = this.game, rig = g.rig;
    // local player input
    if (rig && g.player) {
      const menu = !!g.ui?.isMenuOpen?.();
      const flat = !rig.isXR;
      for (const side of ['left', 'right']) {
        const hand = rig.hands[side];
        if (!hand || hand.connected === false) continue;
        if (g.player.handDisabled?.[side] > 0) { const h0 = this.holdOf(hand); if (h0) this.release(hand); continue; }   // severed arm
        const grip = hand.buttons.grip, trig = hand.buttons.trigger;
        const hctx = g.spells?.localCaster?.ctx?.[side], def = hctx?.def;
        // def.usesGrip: the entry always owns the grip; def.claimsGrip(ctx): only for now (e.g. rift with traced strokes)
        const claimed = !!def && (!!def.usesGrip || (typeof def.claimsGrip === 'function' && !!def.claimsGrip(hctx)));
        const held = this.holdOf(hand);
        if (held) {
          if (trig.fresh && !menu) {                         // push-throw
            trig.consume?.();
            _v.copy(hand.aimDir); kit.assistDir(g, g.player, hand.aimPos, hand.aimDir, 6, 60, _v);
            this._end(held, _v.multiplyScalar(24).addScaledVector(hand.vel, 0.6), hand);
          } else if (!grip.pressed || !g.player.alive) {
            const v = this.throwVelocity(hand, g.player, _t, flat);
            const throwIt = flat ? held.age > 0.12 : hand.speed > 1.5;
            this.release(hand, throwIt ? v : null);
          }
        } else if (grip.fresh && !menu && g.player.alive && !claimed) {
          this.grab(hand, null, g.player);
        } else if (!grip.pressed && !menu && rig.isXR && !claimed) {
          // XR: subtle highlight of what the hand would grab
          const p = this.pickTarget(hand, g.player);
          if (p && g.spells?.fx) { _a.copy(p.point); g.spells.fx.glows.add(_a.x, _a.y, _a.z, 0.25, TK_COLOR.r, TK_COLOR.g, TK_COLOR.b, 0.22, 0); }
        }
      }
    }
    // drive every hold (player and AI)
    for (let i = this.holds.length - 1; i >= 0; i--) {
      const h = this.holds[i];
      if (!this._drive(h, dt)) this._end(h, null, null);
    }
    this._draw();
    this._ms += (performance.now() - t0 - this._ms) * 0.1;
  }

  _drive(h, dt) {
    const g = this.game, t = h.target;
    if (!h.hands.length) return false;
    if (h.kind === 'piece') {
      if (!alive(t) || t.heldBy !== h) return false;
      if (h.pending) { if (t.static) return h.age < 1; this._attachPiece(h); }
    } else if (t.alive === false) return false;
    h.age += dt;
    // target point: average of the hands' aim points at the hold distance (pulled in toward 1.2 m)
    h.dist += (HOLD_DIST + (t.radius || 0.3) - h.dist) * (1 - Math.exp(-dt * 4));
    _t.set(0, 0, 0); _v.set(0, 0, 0);
    for (const hand of h.hands) { _t.addScaledVector(hand.aimDir, h.dist).add(hand.aimPos); _v.add(hand.vel); }
    _t.divideScalar(h.hands.length); _v.divideScalar(h.hands.length);
    const pos = this._targetPos(h, _p);
    if (pos.distanceTo(_t) > RANGE + 5) return false;
    const cap = Math.min(MAX_MASS, HAND_CAP * h.hands.length);
    const strength = h.mass <= cap ? 1 : Math.pow(cap / h.mass, 2);
    // desired velocity: spring toward the target + follow the hand motion
    _d.subVectors(_t, pos).multiplyScalar(11 * strength).addScaledVector(_v, 0.8 * strength);
    if (_d.lengthSq() > 30 * 30) _d.setLength(30);
    if (h.kind === 'piece') {
      const b = t.body;
      try {
        const lv = b.linvel();
        const k = 1 - Math.exp(-dt * 18 * strength);
        _vec.x = lv.x + (_d.x - lv.x) * k; _vec.y = lv.y + (_d.y - lv.y) * k - (strength < 1 ? 9.8 * (1 - strength) * dt : 0); _vec.z = lv.z + (_d.z - lv.z) * k;
        b.setLinvel(_vec, true);
        const av = b.angvel(), ad = Math.exp(-dt * 3);
        _vec.x = av.x * ad; _vec.y = av.y * ad; _vec.z = av.z * ad;
        b.setAngvel(_vec, true);
      } catch (e) { return false; }
    } else if (typeof t.tkMove === 'function') t.tkMove(_t, _d, dt, h);
    else if (t.applyImpulse) { _a.copy(_d).sub(t.velocity || _c.set(0, 0, 0)).multiplyScalar((t.mass || 60) * Math.min(1, dt * 10)); _a.y += 9.8 * dt * (t.mass || 60); t.applyImpulse(_a); }
    // strain haptics for heavy objects
    if (strength < 1 && Math.random() < dt * 10) for (const hand of h.hands) hand.haptic?.(0.35, 25);
    return true;
  }

  /** Tether ribbons + glows (spells.fx batches). */
  _draw() {
    const fx = this.game.spells?.fx;
    if (!fx || !this.holds.length) return;
    const t = this.game.time.real, rib = fx.ribbons, gl = fx.glows, c = TK_COLOR;
    for (const h of this.holds) {
      const pos = this._targetPos(h, _p);
      const r = Math.max(0.25, (h.target.radius || 0.3) * 1.2);
      gl.add(pos.x, pos.y, pos.z, r * 1.6, c.r, c.g, c.b, 0.22 + 0.06 * Math.sin(t * 9), 0);
      for (const hand of h.hands) {
        _a.copy(hand.pos).addScaledVector(hand.aimDir, 0.1);
        _b.copy(hand.aimPos).addScaledVector(hand.aimDir, h.dist * 0.55);         // bezier control
        for (let strand = 0; strand < 2; strand++) {
          rib.start();
          for (let i = 0; i <= 12; i++) {
            const q = i / 12, u = 1 - q;
            _c.set(u * u * _a.x + 2 * u * q * _b.x + q * q * pos.x, u * u * _a.y + 2 * u * q * _b.y + q * q * pos.y, u * u * _a.z + 2 * u * q * _b.z + q * q * pos.z);
            const w = Math.sin(q * Math.PI) * 0.025 * (strand ? 1 : -1);
            _c.x += Math.sin(t * 13 + q * 9 + strand * 2) * w; _c.y += Math.cos(t * 11 + q * 7 + strand) * w;
            rib.point(_c.x, _c.y, _c.z, strand ? 0.006 : 0.012, c.r, c.g, c.b, (strand ? 0.5 : 0.75) * (0.4 + 0.6 * Math.sin(q * Math.PI)), strand ? 0.2 : 0.5);
          }
          rib.end();
        }
        gl.add(_a.x, _a.y, _a.z, 0.06, c.r, c.g, c.b, 0.7, 0.6);
      }
      if (Math.random() < 0.25) this.game.particles?.emit?.('magic', pos, 1, SPARK);
    }
    fx.flush();
  }

  stats() { return { holds: this.holds.length, ms: this._ms }; }
}
