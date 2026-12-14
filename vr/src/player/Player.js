// Local player: kinematic capsule driven by a character controller under the head,
// locomotion (smooth move + snap/smooth turn + jump), health / mana / ultimate charge,
// knockback and status effects. Implements the Combatant interface (docs/CONTRACTS.md).
import * as THREE from 'three';
import { PLAYER, WORLD, COLLIDE, GROUP } from '../core/config.js';
import { clamp, damp } from '../core/math.js';
import { RAPIER } from '../physics/Physics.js';
import { levelOf } from '../gore/levels.js';
import * as morph from '../arsenal/lib/morph.js';

const _v = new THREE.Vector3();
const _head = new THREE.Vector3();
const _mv = { x: 0, y: 0, z: 0 };
const _next = { x: 0, y: 0, z: 0 };
const _out = { x: 0, y: 0, z: 0 };
const _hp = new THREE.Vector3();
const _zero = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0);
const _neck = new THREE.Plane();
const _sph = new THREE.Sphere();
const HAND_SIDES = ['left', 'right'];
const SEVER_HAND_TIME = 4;                  // s until a severed arm is conjured back

export class Player {
  constructor(game) {
    this.game = game;
    this.kind = 'player';
    this.id = 'local';
    this.name = 'あなた';
    this.team = 'player';
    this.isLocal = true;
    this.position = new THREE.Vector3();   // feet (capsule bottom)
    this.center = new THREE.Vector3();     // chest
    this.velocity = new THREE.Vector3();   // last applied world velocity (m/s)
    this.extVel = new THREE.Vector3();     // knockback velocity, decays
    this._locoVel = new THREE.Vector3();   // stick-locomotion part of the last movement (no head delta / knockback); air control
    this.vy = 0;
    this.grounded = false;
    this.radius = PLAYER.radius;
    this.height = PLAYER.height;
    this.mass = 80;
    this.maxHp = PLAYER.maxHp; this.hp = this.maxHp;
    this.maxMana = PLAYER.maxMana; this.mana = this.maxMana;
    this.ult = 0;                           // 0..1 ultimate charge
    this.alive = true;
    this.invulnerable = false;
    this.infiniteMana = false;
    this.status = { burn: 0, frozen: 0, wet: 0, shock: 0 };
    this.lastDamageTime = -99;
    this.lastManaSpend = -99;
    this.deathTime = 0;
    this.spawnPoint = new THREE.Vector3(0, 0, 8);
    this.spawnYaw = 0;
    this.moveSpeed = 0;                     // for comfort vignette
    this.vignette = 0;                      // 0..1 requested comfort vignette strength
    this.kills = 0; this.deaths = 0;
    // Per-frame movement modifiers for spells/tools (glide, levitation, haste, air jumps ...). Effects write the
    // fields EVERY FRAME while active (e.g. from a def's update/hold hook); Player consumes them in its next update and
    // resets them to the defaults, so nothing can leak when an effect ends or is cancelled.
    this.motion = { gravityScale: 1, maxFall: 40, speedScale: 1, jumpScale: 1, airControl: 1, airJumps: 0, noFallDamage: false };
    this.airJumpsUsed = 0;
    this.damageScale = 1;                   // multiplier on all incoming damage (buff systems write it; 1 = normal)
    this.damageTypeScale = null;            // optional { fire: 0.5, cut: 0, … } per damage type
    this.handDisabled = { left: 0, right: 0 };   // seconds a severed arm stays unusable (see onCut); read by SpellCaster / Telekinesis
    this._corpse = null;                    // hidden avatar used when the local body is cut apart on death
    this.noFallDamageUntil = -1;            // game time until which landing damage is ignored (set by movement effects)
    this.body = null; this.collider = null; this.cc = null;
    this.owner = this;                      // physics owner object
    this.morph = morph.createState();       // transformation state (src/arsenal/lib/morph.js); morph.def null = human
  }

  init() {
    const ph = this.game.physics;
    const halfH = (this.height - 2 * this.radius) / 2;
    this.capHalf = halfH;
    this.body = ph.createBody(RAPIER.RigidBodyDesc.kinematicPositionBased().setTranslation(0, 5, 0));
    this.collider = ph.createCollider(
      RAPIER.ColliderDesc.capsule(halfH, this.radius).setCollisionGroups(COLLIDE.player)
        .setActiveCollisionTypes(RAPIER.ActiveCollisionTypes.DEFAULT | RAPIER.ActiveCollisionTypes.KINEMATIC_FIXED),
      this.body, this);
    this.cc = ph.createCharacterController(0.02);
    // the controller should ignore small debris and held objects (it would otherwise climb on pebbles)
    this.ccGroups = (((GROUP.PLAYER) << 16) | (GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS | GROUP.ACTOR)) >>> 0;
    this.respawn(this.spawnPoint, this.spawnYaw);
  }

  /** Teleport feet to pos and face yaw (radians). Resets velocities. */
  teleport(pos, yaw) {
    const rig = this.game.rig;
    this.position.copy(pos);
    const y = this.game.terrain ? Math.max(pos.y, this.game.terrain.heightAt(pos.x, pos.z)) : pos.y;
    this.position.y = y + 0.05;
    this.vy = 0; this.extVel.set(0, 0, 0); this.velocity.set(0, 0, 0);
    this.noFallDamageUntil = Math.max(this.noFallDamageUntil, (this.game.time?.now ?? 0) + 0.5);
    if (yaw !== undefined) {
      // rotate dolly so the head faces yaw
      const cur = rig.headYaw - rig.dolly.rotation.y;
      rig.dolly.rotation.y = yaw - cur;
      rig.headYaw = yaw;                    // keep it fresh: two teleports in one frame must not double the yaw
    }
    rig.dolly.updateMatrixWorld(true);
    rig.headLocal(_head);
    _v.set(_head.x, 0, _head.z).applyQuaternion(rig.dolly.quaternion);
    rig.dolly.position.set(this.position.x - _v.x, this.position.y + (rig.eyeShift || 0), this.position.z - _v.z);
    rig.dolly.updateMatrixWorld(true);
    this._placeBody(true);
    rig.hands.left.resetHistory(); rig.hands.right.resetHistory();
  }

  respawn(pos = this.spawnPoint, yaw = this.spawnYaw) {
    this.hp = this.maxHp; this.mana = this.maxMana; this.alive = true;
    this.status.burn = this.status.frozen = this.status.wet = this.status.shock = 0;
    if (!this.teleportSafe(pos, yaw)) this.teleport(pos, yaw);   // avoid spawning inside debris on the spawn point
    this._restoreArm('left', false); this._restoreArm('right', false);
    this.game.events.emit('player:respawn', { player: this });
  }

  // ------------------------------------------------------------------ dismemberment (CONTRACTS §15)
  /**
   * Called by WorldFX.cut / blades AFTER the damage. Alive: the arm the blade region crossed is cut off (stump on
   * the first-person arm, the severed part becomes a physics piece) and that hand cannot cast until it is conjured
   * back. Dead (the cut was lethal): the whole body is sliced along the real plane into re-cuttable pieces.
   */
  onCut(plane, owner, hit) {
    const g = this.game;
    if (!plane) return null;
    // gore level 'off' only changes the presentation (no piece, light motes); losing the hand is the same at every
    // level (D10: a display setting must not make a player immune to disarming)
    const noPieces = levelOf(g) === 'off';
    if (!this.alive) return !noPieces && this._cutBody(plane, owner) ? 'body' : null;
    const arms = g.arms, rig = g.rig;
    if (!arms || arms.__null || typeof arms.sever !== 'function') return null;
    for (let i = 0; i < 2; i++) {
      const side = HAND_SIDES[i], hand = rig.hands[side];
      if (!hand || hand.connected === false || this.handDisabled[side] > 0 || arms.severed?.[side]) continue;
      // the forearm (a little up-arm of the grip) has to be inside the blade region, not just on the infinite plane
      _hp.copy(hand.pos).lerp(this.center, 0.25);
      if (hit && hit.center && hit.center.distanceTo(_hp) > (hit.radius || 0) + 0.45) continue;
      let baked = null;
      if (!noPieces) { try { baked = arms.bake?.(side) || null; } catch (e) { baked = null; } }
      if (!arms.sever(side, plane)) continue;
      this.handDisabled[side] = SEVER_HAND_TIME;
      try {
        if (baked && g.sever?.cutBaked) g.sever.cutBaked(baked, plane, { owner, vel: this.velocity, sides: plane.distanceToPoint(hand.pos) >= 0 ? 'pos' : 'neg', push: 0, noPlayer: true });
        else g.particles?.burst?.('magicSparkle', hand.pos, 0.8);
        g.telekinesis?.release?.(hand);
        hand.haptic?.(1, 220);
        g.audio?.play?.('slash', hand.pos, { volume: 0.9, pitch: 0.8 });
      } catch (e) { g.reportError?.('player.onCut', e); }
      g.events.emit('player:limb', { player: this, side, owner });
      return 'limb';
    }
    return null;
  }

  _restoreArm(side, fx) {
    const g = this.game, was = this.handDisabled[side] > 0 || !!g.arms?.severed?.[side];
    this.handDisabled[side] = 0;
    if (!was) return;
    try {
      g.arms?.restore?.(side);
      if (fx) { const h = g.rig.hands[side]; g.particles?.burst?.('magicSparkle', h.pos, 0.7); g.audio?.play?.('heal', h.pos, { volume: 0.5, pitch: 1.3 }); h.haptic?.(0.5, 120); }
    } catch (e) { g.reportError?.('player.restoreArm', e); }
  }

  /** Slice the local body (a hidden avatar posed where the player stands) into flesh pieces. */
  _cutBody(plane, owner) {
    const g = this.game, av = this._corpseAvatar();
    if (!av || !av.loaded || !g.sever?.cutAvatar) return false;
    try {
      av.respawn?.();
      av.setTransform(this.position, g.rig.headYaw ?? 0);
      av.setVisible?.(true);
      g.avatars?.pose?.(av);
      const vel = this.grounded ? _zero : this.velocity;
      // the camera sits inside this body's head: take the head off first (capped neck, the head is not spawned), then
      // cut what is left along the real blade plane, so the player watches their body fall apart below them
      let pieces = null;
      if (typeof av.partBounds === 'function' && av.partBounds('head', _sph) && typeof g.sever.cutAt === 'function') {
        const baked = av.bake();
        _hp.set(_sph.center.x, _sph.center.y - _sph.radius * 0.8, _sph.center.z);
        _neck.setFromNormalAndCoplanarPoint(_up, _hp);
        const body = g.sever.cutBaked(baked, _neck, { owner, vel, sides: 'neg', push: 0, fx: false, noPlayer: true, sourceAvatar: av });
        if (body.length) {
          g.sever.cutAt(plane, this.center, 1.4, { owner });
          pieces = body;
        }
      }
      if (!pieces) pieces = g.sever.cutAvatar(av, plane, { owner, vel, noPlayer: true });
      av.setVisible?.(false);
      return pieces.length > 0;
    } catch (e) { g.reportError?.('player.cutBody', e); try { av.setVisible?.(false); } catch (e2) { /* ignore */ } return false; }
  }

  /** The local player's body avatar (never shown in first person; only baked for dismemberment). */
  _corpseAvatar() {
    const g = this.game, avs = g.avatars;
    if (this._corpse || !avs || avs.__null || typeof avs.create !== 'function') return this._corpse;
    try {
      const av0 = g.settings?.avatar, obj = av0 && typeof av0 === 'object';
      this._corpse = avs.create({ preset: (obj ? av0.preset : av0) || 'apprentice', colors: obj ? av0.colors : undefined, name: '', lod: 0, local: true });
      this._corpse?.setVisible?.(false);
    } catch (e) { g.reportError?.('player.corpseAvatar', e); this._corpse = null; }
    return this._corpse;
  }

  _placeBody(teleport) {
    _next.x = this.position.x; _next.y = this.position.y + this.capHalf + this.radius + 0.02; _next.z = this.position.z;
    if (teleport) this.body.setTranslation(_next, true);
    else this.body.setNextKinematicTranslation(_next);
  }

  /** Locomotion; call BEFORE the physics step. */
  update(dt) {
    const g = this.game, rig = g.rig, s = g.settings;
    // regen
    const now = g.time.now;
    if (this.alive) {
      if (this.infiniteMana) this.mana = this.maxMana;
      else if (now - this.lastManaSpend > PLAYER.manaRegenDelay) this.mana = Math.min(this.maxMana, this.mana + PLAYER.manaRegen * dt);
      if (now - this.lastDamageTime > PLAYER.hpRegenDelay) this.hp = Math.min(this.maxHp, this.hp + PLAYER.hpRegen * dt);
      this._updateStatus(dt);
      for (let i = 0; i < 2; i++) {
        const side = HAND_SIDES[i];
        if (this.handDisabled[side] > 0 && (this.handDisabled[side] -= dt) <= 0) this._restoreArm(side, true);
      }
      // build the hidden body used by a lethal cut ahead of time (it loads asynchronously); follow the chosen body
      if ((this._corpseT = (this._corpseT || 0) - dt) <= 0) {
        this._corpseT = 2;
        const want = g.settings?.avatar || 'apprentice', key = typeof want === 'string' ? want : JSON.stringify(want);
        if (this._corpse && this._corpseKey !== key) { try { this._corpse.dispose?.(); } catch (e) { /* ignore */ } this._corpse = null; }
        if (!this._corpse) { this._corpseKey = key; this._corpseAvatar(); }
      }
    } else if (g.modes?.allowsAutoRespawn?.() !== false && now - this.deathTime > PLAYER.respawnTime) {
      this.respawn(g.modes?.spawnPointFor?.(this) || this.spawnPoint);
    }
    // transformation (morph.js): form timers, movement set, revert gesture, attack bindings, body glue; then the
    // timed effects on others (curses, scales, stone). Both are no-ops (no allocation) when nothing is active.
    if (this.morph.def || this.morph.pendingEnd) morph.update(this, dt);
    morph.tick(g, dt);
    // turning
    const smoothTurn = s.turnMode === 'smooth';
    if (!smoothTurn && rig.turnSnap) rig.turn(rig.turnSnap * (s.snapDeg || PLAYER.snapTurnDeg) * Math.PI / 180);
    else if (smoothTurn && rig.turnSmooth) rig.turn(rig.turnSmooth * (s.smoothTurnSpeed * Math.PI / 180) * dt, false);
    if (!rig.isXR) {
      // flat mode: the camera yaw lives in rig.flat.yaw; keep dolly unrotated
    }
    // desired horizontal velocity from the stick, relative to head yaw
    const slow = this.status.frozen > 0 ? 0.45 : 1;
    const mo = this.motion;
    const speed = (rig.sprint ? PLAYER.sprintSpeed : PLAYER.walkSpeed) * slow * mo.speedScale * (this.alive ? 1 : 0);
    const yaw = rig.headYaw;
    const fx = -Math.sin(yaw), fz = -Math.cos(yaw);       // forward
    const rx = Math.cos(yaw), rz = -Math.sin(yaw);        // right
    let vx = (fx * rig.move.y + rx * rig.move.x) * speed;
    let vz = (fz * rig.move.y + rz * rig.move.x) * speed;
    // air control damps from the previous LOCOMOTION velocity (not this.velocity, which includes the room-scale head
    // delta: feeding that back would turn head motion into runaway horizontal speed while airborne)
    if (!this.grounded) { const ac = 3 * PLAYER.airControl * mo.airControl; vx = damp(this._locoVel.x, vx, ac, dt); vz = damp(this._locoVel.z, vz, ac, dt); }
    const locoX = vx, locoZ = vz;
    // jump & gravity
    if (this.grounded && this.vy < 0) this.vy = -0.5;
    if (this.grounded) this.airJumpsUsed = 0;
    if (rig.jump.fresh && this.alive && !rig.inputBlocked) {
      if (this.grounded) { this.vy = PLAYER.jumpSpeed * mo.jumpScale; this.grounded = false; }
      else if (this.airJumpsUsed < mo.airJumps) {
        this.airJumpsUsed++; this.vy = PLAYER.jumpSpeed * mo.jumpScale;
        g.events.emit('player:airjump', { player: this, count: this.airJumpsUsed });
      }
    }
    this.vy += g.physics.world.gravity.y * mo.gravityScale * dt;
    if (this.vy < -mo.maxFall) this.vy = -mo.maxFall;
    // knockback
    vx += this.extVel.x; vz += this.extVel.z;
    if (this.extVel.y > 0) { this.vy = Math.max(this.vy, this.extVel.y); this.extVel.y = 0; }
    const kd = this.grounded ? 8 : 1.5;
    this.extVel.x = damp(this.extVel.x, 0, kd, dt); this.extVel.z = damp(this.extVel.z, 0, kd, dt);
    // follow the physical head (room-scale): move the capsule under the head
    rig.headLocal(_head);
    _v.set(_head.x, 0, _head.z).applyQuaternion(rig.dolly.quaternion);
    const headWX = rig.dolly.position.x + _v.x, headWZ = rig.dolly.position.z + _v.z;
    _mv.x = vx * dt + (headWX - this.position.x);
    _mv.y = this.vy * dt;
    _mv.z = vz * dt + (headWZ - this.position.z);
    // run the controller from the current capsule pose
    this.cc.computeColliderMovement(this.collider, _mv, RAPIER.QueryFilterFlags.EXCLUDE_SENSORS, this.ccGroups);
    const m = this.cc.computedMovement(_out);
    const wasGrounded = this.grounded;
    this.grounded = this.cc.computedGrounded();
    if (this.grounded && !wasGrounded && this.vy < -7) this._landingImpact(-this.vy);
    if (this.grounded && this.vy < 0) this.vy = 0;
    if (!this.grounded && m.y > _mv.y + 1e-4 && this.vy > 0) this.vy = 0;  // bonked head
    this.position.x += m.x; this.position.y += m.y; this.position.z += m.z;
    this.velocity.set(m.x / dt, m.y / dt, m.z / dt);
    // locomotion velocity actually achieved: the stick part, scaled down when the controller blocked the move
    const req = Math.hypot(_mv.x, _mv.z), got = Math.hypot(m.x, m.z);
    const kBlock = req > 1e-6 ? Math.min(1, got / req) : 1;
    this._locoVel.set(locoX * kBlock, 0, locoZ * kBlock);
    // terrain raised above the capsule in one step (terrain.raise / crater rim): the controller cannot depenetrate a
    // heightfield, so lift the player back onto the surface instead of letting them sink to killY
    const ter = g.terrain;
    if (ter && !ter.__null && typeof ter.heightAt === 'function' && ter.inside?.(this.position.x, this.position.z)) {
      const th = ter.heightAt(this.position.x, this.position.z);
      if (this.position.y < th - 0.3) {
        this.position.y = th + 0.05;
        if (this.vy < 0) this.vy = 0;
        this._placeBody(true);
      }
    }
    this.moveSpeed = Math.hypot(vx, vz);
    // comfort vignette follows artificial motion (stick, knockback, grapple pulls, fast vertical travel)
    const turnRate = smoothTurn ? Math.abs(rig.turnSmooth) * (s.smoothTurnSpeed || 0) / 60 : 0;   // 120 deg/s -> 2
    const artificial = Math.max(this.moveSpeed, turnRate * 2, Math.abs(this.vy) > 3 ? Math.abs(this.vy) * 0.6 : 0);
    this.vignette = s.vignette && rig.isXR ? clamp((artificial - 0.5) / 4, 0, 0.75) : 0;
    if (mo.noFallDamage) this.noFallDamageUntil = Math.max(this.noFallDamageUntil, now + 0.25);
    // consume the per-frame modifiers
    mo.gravityScale = 1; mo.maxFall = 40; mo.speedScale = 1; mo.jumpScale = 1; mo.airControl = 1; mo.airJumps = 0; mo.noFallDamage = false;
    // keep the dolly so that the head sits above the capsule (eyeShift: morph forms with a lower / higher eye)
    rig.dolly.position.set(this.position.x - _v.x, this.position.y + (rig.eyeShift || 0), this.position.z - _v.z);
    rig.dolly.updateMatrixWorld(true);
    this._placeBody(false);
    this.center.set(this.position.x, this.position.y + this.height * 0.62, this.position.z);
    if (this.position.y < WORLD.killY) this._die(null, 'fall');
  }

  _landingImpact(speed) {
    this.game.events.emit('player:land', { player: this, speed });
    if (speed > 13 && this.game.time.now > this.noFallDamageUntil) this.damage((speed - 13) * 6, 'fall', null);
  }

  // ------------------------------------------------------------------ movement API for spells / tools
  /** Add a velocity (m/s): horizontal part decays like knockback, vertical part adds to the fall/jump speed (any size). */
  addVelocity(v) {
    if (!this.alive) return;
    this.extVel.x += v.x; this.extVel.z += v.z;
    if (v.y) { this.vy += v.y; if (this.vy > 0.05) this.grounded = false; }
    const cap = 26, l = Math.hypot(this.extVel.x, this.extVel.z);
    if (l > cap) { this.extVel.x *= cap / l; this.extVel.z *= cap / l; }
    this.vy = clamp(this.vy, -40, 22);
  }

  /** Set the external velocity outright (launch pads, dashes). Pass null for a component to keep it. */
  setVelocity(x = null, y = null, z = null) {
    if (!this.alive) return;
    if (x !== null) this.extVel.x = x;
    if (z !== null) this.extVel.z = z;
    if (y !== null) { this.vy = clamp(y, -40, 22); if (y > 0.05) this.grounded = false; }
  }

  /** Steer toward a world point (grapples, tethers): accelerates the external velocity toward `speed` m/s along the line. */
  pullToward(point, speed, accel, dt) {
    if (!this.alive) return 0;
    _v.set(point.x - this.center.x, point.y - this.center.y, point.z - this.center.z);
    const d = _v.length(); if (d < 1e-3) return d;
    _v.multiplyScalar(1 / d);
    const k = Math.min(1, accel * dt / Math.max(speed, 1e-3));
    this.extVel.x += (_v.x * speed - this.extVel.x) * k;
    this.extVel.z += (_v.z * speed - this.extVel.z) * k;
    this.vy += (_v.y * speed - this.vy) * k;
    if (this.vy > 0.05) this.grounded = false;
    return d;
  }

  // ------------------------------------------------------------------ body size (morph forms, docs/CONTRACTS.md §Morph)
  /**
   * Rebuild the capsule with a new radius / height (metres; feet stay where they are). The character controller's
   * autostep / ground snap scale with the height. Returns true when something changed. Rare (form begin / end):
   * the collider allocation at that moment is fine.
   */
  setBody({ radius = PLAYER.radius, height = PLAYER.height } = {}) {
    const r = clamp(+radius || PLAYER.radius, 0.05, 2.5), h = Math.max(+height || PLAYER.height, 2 * r + 0.05);
    if (Math.abs(r - this.radius) < 1e-4 && Math.abs(h - this.height) < 1e-4 && this.collider) return false;
    this.radius = r; this.height = h;
    if (!this.body) return true;                 // before init(): init builds it with these values
    const ph = this.game.physics;
    if (this.collider) ph.removeCollider(this.collider, false);
    this.capHalf = (h - 2 * r) / 2;
    this.collider = ph.createCollider(
      RAPIER.ColliderDesc.capsule(this.capHalf, r).setCollisionGroups(COLLIDE.player)
        .setActiveCollisionTypes(RAPIER.ActiveCollisionTypes.DEFAULT | RAPIER.ActiveCollisionTypes.KINEMATIC_FIXED),
      this.body, this);
    const k = clamp(h / PLAYER.height, 0.25, 3.5);
    try { this.cc.enableAutostep(0.45 * k, 0.15 * k, false); this.cc.enableSnapToGround(0.3 * Math.max(1, k)); } catch (e) { /* older rapier */ }
    this._placeBody(true);
    this.center.set(this.position.x, this.position.y + h * 0.62, this.position.z);
    return true;
  }

  /** True when a capsule (r, h) fits with its feet at pos: terrain below and no static pieces (walls, roofs) inside. */
  bodyFits(pos, r, h) {
    const g = this.game, ph = g.physics, t = g.terrain;
    if (t && (!t.inside(pos.x, pos.z) || pos.y < t.heightAt(pos.x, pos.z) - 0.05)) return false;
    const groups = (((GROUP.PLAYER) << 16) | GROUP.STATIC) >>> 0;
    const rr = r * 0.95, span = Math.max(0, h - 2 * rr - 0.1), n = Math.max(2, Math.ceil(span / rr) + 1);
    for (let i = 0; i < n; i++) {
      _v.set(pos.x, pos.y + rr + 0.08 + i * span / (n - 1), pos.z);
      if (ph.overlapSphere(_v, rr, groups).length) return false;
    }
    return true;
  }

  /**
   * Nearest free spot for a capsule (r, h): here, then rings out to 2 radii (4 m when `wide`, used when a form ends),
   * same height (terrain lifts it). Writes and returns out ({x,y,z}) or null (e.g. under a roof).
   */
  findBodySpot(r, h, out, wide = false) {
    const p = this.position, t = this.game.terrain;
    const test = (dx, dz) => {
      _hp.set(p.x + dx, p.y, p.z + dz);
      if (t && t.inside?.(_hp.x, _hp.z)) _hp.y = Math.max(_hp.y, t.heightAt(_hp.x, _hp.z) + 0.02);
      if (!this.bodyFits(_hp, r, h)) return false;
      out.x = _hp.x; out.y = _hp.y; out.z = _hp.z;
      return true;
    };
    if (test(0, 0)) return out;
    const maxD = wide ? Math.max(4, 2 * r) : Math.max(0.6, 2 * r), rings = wide ? 6 : 3;
    for (let ring = 1; ring <= rings; ring++) {
      const d = maxD * ring / rings;
      for (let k = 0; k < 12; k++) {
        const a = k * Math.PI / 6;
        if (test(Math.cos(a) * d, Math.sin(a) * d)) return out;
      }
    }
    return null;
  }

  /** Move the feet to pos ({x,y,z}) keeping the view (dolly follows), velocities and history. */
  shiftTo(pos) {
    const rig = this.game.rig, dx = pos.x - this.position.x, dy = pos.y - this.position.y, dz = pos.z - this.position.z;
    this.position.set(pos.x, pos.y, pos.z);
    rig.dolly.position.x += dx; rig.dolly.position.y += dy; rig.dolly.position.z += dz;
    rig.dolly.updateMatrixWorld(true);
    if (this.body) this._placeBody(true);
  }

  /** True when the capsule fits with its feet at pos (no terrain / static pieces / debris inside). */
  canStandAt(pos) {
    const g = this.game, ph = g.physics, t = g.terrain;
    if (t && (!t.inside(pos.x, pos.z) || pos.y < t.heightAt(pos.x, pos.z) - 0.05)) return false;
    const groups = (((GROUP.PLAYER) << 16) | (GROUP.STATIC | GROUP.DEBRIS)) >>> 0;
    const r = this.radius * 0.95;
    for (let i = 0; i < 3; i++) {
      _v.set(pos.x, pos.y + r + 0.08 + i * (this.height - 2 * r - 0.1) / 2, pos.z);
      if (ph.overlapSphere(_v, r, groups).length) return false;
    }
    return true;
  }

  /** Teleport to the nearest free spot around pos (tries pos, then higher, then a ring). Returns false if none fits. */
  teleportSafe(pos, yaw) {
    const t = this.game.terrain;
    const base = _head.copy(pos);
    if (t) base.y = Math.max(base.y, t.heightAt(base.x, base.z));
    const tryAt = (dx, dy, dz) => {
      _next.x = base.x + dx; _next.z = base.z + dz;
      _next.y = Math.max(base.y + dy, t ? t.heightAt(_next.x, _next.z) : -1e9);
      if (!this.canStandAt(_next)) return false;
      this.teleport(new THREE.Vector3(_next.x, _next.y, _next.z), yaw);
      return true;
    };
    if (tryAt(0, 0, 0) || tryAt(0, 0.6, 0) || tryAt(0, 1.3, 0)) return true;
    for (let ring = 1; ring <= 2; ring++) {
      for (let k = 0; k < 8; k++) {
        const a = k * Math.PI / 4, d = ring * 0.8;
        if (tryAt(Math.cos(a) * d, 0, Math.sin(a) * d) || tryAt(Math.cos(a) * d, 0.8, Math.sin(a) * d)) return true;
      }
    }
    return false;
  }

  _updateStatus(dt) {
    const st = this.status, g = this.game;
    if (st.burn > 0) { st.burn = Math.max(0, st.burn - dt); this.damage(6 * dt, 'fire', st.burnSource || null, null, null, true); }
    if (st.frozen > 0) st.frozen = Math.max(0, st.frozen - dt);
    if (st.shock > 0) st.shock = Math.max(0, st.shock - dt);
    if (st.wet > 0) st.wet = Math.max(0, st.wet - dt * 0.1);
    const t = g.terrain;
    if (t && t.isWater(this.position.x, this.position.z) && this.position.y < t.waterLevel + 0.2) { st.wet = 1; st.burn = 0; }
  }

  // ------------------------------------------------------------------ Combatant interface
  getAimPoint(out) { return out.copy(this.game.rig.head).setY(this.game.rig.head.y - 0.25); }

  /** Apply damage. Returns the amount applied. quiet = no hit feedback (damage over time). */
  damage(amount, type = 'magic', source = null, point = null, dir = null, quiet = false) {
    if (!this.alive || this.invulnerable || amount <= 0) return 0;
    if (source && source.team && source.team === this.team && source !== this && !this.game.friendlyFire) return 0;
    const g = this.game;
    amount *= this.damageScale * (this.damageTypeScale?.[type] ?? 1);          // buffs (stoneskin, wards …)
    if (!(amount > 0)) return 0;
    if (this.morph.def) {                    // a form's HP pool absorbs first; the overflow passes x form.bleed
      amount = morph.absorb(this, amount, type);
      if (!(amount > 0)) { if (!quiet) { g.rig.hands.left.haptic(0.5, 50); g.rig.hands.right.haptic(0.5, 50); } return 0; }
    }
    this.hp -= amount;
    this.lastDamageTime = g.time.now;
    if (type === 'fire') { this.status.burn = Math.max(this.status.burn, quiet ? this.status.burn : 2.5); this.status.burnSource = source; }
    if (type === 'cold') this.status.frozen = Math.max(this.status.frozen, 1.5);
    if (type === 'shock') this.status.shock = Math.max(this.status.shock, 0.6);
    if (!quiet) {
      g.rig.hands.left.haptic(0.8, 80); g.rig.hands.right.haptic(0.8, 80);
      g.events.emit('damage', { target: this, amount, type, source, point });
    }
    if (this.hp <= 0) this._die(source, type);
    return amount;
  }

  heal(amount) { if (this.alive) this.hp = Math.min(this.maxHp, this.hp + amount); }

  /** Knockback impulse in kg*m/s (discrete hits). For sustained or precise motion use addVelocity / pullToward / motion.*. */
  applyImpulse(imp) {
    if (!this.alive) return;
    // VR comfort: knockback is motion the player did not cause, so in XR it is halved and capped much lower
    const xr = this.game.rig?.isXR;
    const inv = (xr ? 0.5 : 1) / this.mass;
    this.extVel.x += imp.x * inv; this.extVel.z += imp.z * inv;
    const up = imp.y * inv;
    if (up > 0.5) { this.extVel.y = Math.min(xr ? 6 : 12, Math.max(this.extVel.y, up)); this.grounded = false; }
    const cap = xr ? 8 : 18, l = Math.hypot(this.extVel.x, this.extVel.z);
    if (l > cap) { this.extVel.x *= cap / l; this.extVel.z *= cap / l; }
  }

  spendMana(cost) {
    if (this.infiniteMana) return true;
    if (this.mana < cost) return false;
    this.mana -= cost; this.lastManaSpend = this.game.time.now;
    return true;
  }

  addUlt(v) { this.ult = clamp(this.ult + v, 0, 1); }

  _die(source, type) {
    if (!this.alive) return;
    this.alive = false; this.hp = 0; this.deaths++;
    this.deathTime = this.game.time.now;
    const now = this.game.time.now, via = this._thrownVia && now - this._thrownViaT <= 0.2 && now >= this._thrownViaT ? this._thrownVia : null;
    this._thrownVia = null;
    this.game.events.emit('kill', { target: this, source, type, victim: this, killer: source, actorType: 'player', via });
    if (this.position.y < WORLD.killY) this.respawn(this.game.modes?.spawnPointFor?.(this) || this.spawnPoint);
  }
}
