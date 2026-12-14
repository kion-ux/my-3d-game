// 試し斬り SYSTEM (design sandbox.md 2.8): game.sandbox.tame. Targets (targets.js), the blade sample ring, the
// 'blade:cut' / 'piece:cut' listeners, judging (judge.js), the readout board 採点札, respawn and the dojo corner 稽古場.
// Works with every cut that goes through pieces.slice / slicePiece: arsenal blades with a `cut` config, kit.meleeBlade
// weapons, the rift blade and the traced cut 断弧.
//
//   tame.spawn(id, pos, yaw, { socket, respawn, batch }) -> Target | null    id 'tame.mat' ... 'shoot.board', 'tame.body'
//   tame.remove(t)   tame.clear()   tame.respawnNow(t?)   tame.targets   tame.list() -> TargetDef[]
//   tame.setupDojo() -> bool (arena layout: 6 sockets on the dojo deck, blade rack, board on the deck's post)
//   tame.course = { wanted: { name?, tilt? } } | null      (the challenge sets it; null = free practice)
//   tame.respawnDelay = null (settings.tameRespawn) | seconds | 0 manual
//   tame.streak { streak, best, total, cuts }     tame.log  last 32 judged cuts (plain objects, newest last)
//   tame.stats { judged, redraws, ring }          tame.board (CanvasPlane, created on the first readout)
// Events: 'tame:judged' { target, result }  (result = a plain copy, see judge.js CutResult + label / multiName / role)
//         'tame:body' { target, actor, what: 'limb' | 'death', limb }
// Settings: tameReadout 'board' | 'popup' | 'off', tameRespawn 1 | 3 | 0 (manual).
import * as THREE from 'three';
import { CanvasPlane } from '../ui/Panel.js';
import { TARGETS, TARGET_DEFS, Target, buildTarget } from './targets.js';
import { judgeCut, newResult, newRing, ringWrite, newStreak, updateStreak, missStreak, multiName, RANK_COLORS } from './judge.js';
import { TAME_TEXT as TT } from '../ui/strings.js';

const JUDGE_DELAY = 0.16;        // s after the last cut of a sweep: follow-through samples (+40 ms), 竹垣 bamboos ~0.1 s apart
const MULTI_WINDOW = 0.35;
const BOARD_LIFE = 5;
const REACH = 0.9;
export const TOUGH_HP = 300;          // hp of tagged pieces and their halves (a blade's push must not shatter them)
export const DOJO_SOCKETS = ['tame.mat', 'tame.mat', 'tame.mat3', 'tame.bamboo', 'tame.rope', 'tame.body'];

const BODY_DEF = {
  id: 'tame.body', name: TT.body, glyph: '体', kind: 'body', desc: '人体の稽古台。骨や臓器まで切り分けられる（流血表現の設定に従う）',
  footprint: { shape: 'disc', r: 0.4, h: 1.8 },
};
const BODY_LOOK = { id: 'tame_body', name: TT.body, right: null, left: null, spells: [], style: 'guard', skill: 0.3, look: 0, colors: { primary: '#e6e0d2', secondary: '#3a3a44', accent: '#b8b0a0' } };

const _v = new THREE.Vector3(), _f = new THREE.Vector3(), _fw = new THREE.Vector3(), _q = new THREE.Quaternion();
const _negZ = new THREE.Vector3(0, 0, -1);

/** Practice body (稽古体): a frozen human avatar on a plinth, cut by the gore / sever pipeline. */
class BodyTarget {
  constructor(pos, yaw, opts) {
    this.kind = 'tameTarget'; this.def = BODY_DEF;
    this.pos = new THREE.Vector3().copy(pos); this.yaw = yaw;
    this.socket = opts.socket ?? null; this.respawn = opts.respawn ?? true; this.batch = opts.batch ?? 0;
    this.actor = null; this.structure = null; this.removed = false;
    this.state = 'fresh'; this.cuts = 0; this.tCut = -1e9; this.tDeath = -1; this.tLimb = -1;
  }
  get alive() { return !this.removed; }
  ownsStructure(id) { return !!this.structure && this.structure.id === id; }
}

export class Tameshigiri {
  constructor(game, sandbox) {
    this.game = game; this.sb = sandbox;
    this.targets = [];
    this.rings = { left: newRing(), right: newRing() };
    this.streak = newStreak();
    this.log = [];
    this.course = null;
    this.respawnDelay = null;
    this.stats = { judged: 0, redraws: 0, ring: 0, missed: 0 };
    this.board = null; this._boardT = 0; this._boardFixed = null;
    this.dojo = null;                // { sockets: [{pos, yaw, def}], board: {pos, yaw} } once set up
    this.autoDojo = true;            // build the dojo when the player comes near the arena deck (sandbox mode)
    this._pending = [];              // cut records waiting for JUDGE_DELAY
    this._pool = [];
    this._blade = { left: null, right: null };
    this._bladeBuf = { left: this._newBlade(), right: this._newBlade() };
    this._res = newResult();
    this._cut = { normal: [0, 1, 0], axis: [0, 1, 0], point: [0, 0, 0], dir: [0, 0, -1], right: [1, 0, 0], t: 0, speed: null, thrust: false, hand: 'right', q: null, va: 0, vb: 0, pieces: 0, multi: 1, kind: 'mat', rope: 1 };
    this._near = { left: null, right: null };   // fresh target a fast swing passed close to (miss detection)
    this._chkT = 0; this._seed = 1;
    this.today = { best: 0, total: 0 };
  }

  init(scene) {
    this.scene = scene;
    const ev = this.game.events;
    if (!ev) return;
    ev.on('blade:cut', (e) => this._onBlade(e));
    ev.on('piece:cut', (e) => this._onPieceCut(e));
    ev.on('actor:limb', (e) => this._onLimb(e));
    ev.on('kill', (e) => this._onKill(e));
    ev.on('gore:cut', (e) => this._onGoreCut(e));          // gore G7: cut report of the practice body (bones / organs)
    // a world rebuild removed every piece: the targets are gone (the dojo is rebuilt lazily)
    ev.on('world:built', () => this.clear(true));
    ev.on('mode:end', () => { this.course = null; this.respawnDelay = null; });
  }

  _newBlade() { return { t: -1, side: 'right', speed: 0, dir: [0, 0, -1], axis: [0, 0, -1], point: [0, 0, 0], normal: [0, 1, 0], q: 1, thrust: false, piece: null }; }

  /** Target definitions (incl. the practice body). */
  list() { return [...TARGETS, BODY_DEF]; }

  /** Spawn-book entries 'core:<id>' in category 'target' (sub 'tame' / 'shoot'). Idempotent. */
  registerEntries(reg) {
    const self = this;
    for (const d of this.list()) {
      const id = `core:${d.id}`;
      if (reg.get(id)) continue;
      const body = d.kind === 'body';
      reg.register({
        id, cat: 'target', sub: d.sub || 'tame', name: d.name, glyph: d.glyph, desc: d.desc, source: 'custom', override: true,
        footprint: d.footprint, cost: body ? { actors: 1, fighters: 1, targets: 1 } : { targets: 1, pieces: 12 },
        place: { snap: 'ground', face: 'player', front: '+z', maxCount: body ? 2 : 8 },
        uses: ['count', 'formation'], net: body ? 'actor' : 'pieces',
        available: body ? (g) => g.settings?.dismember !== 'off' : undefined,
        spawn: (ctx, pos, yaw) => self.spawn(d.id, pos, yaw, { batch: ctx.batch }),
        remove: (ctx, ref) => self.remove(ref),
      });
    }
  }

  // ==================================================================== targets
  spawn(id, pos, yaw = 0, opts = {}) {
    const g = this.game;
    if (id === 'tame.body') return this._spawnBody(pos, yaw, opts);
    const def = TARGET_DEFS.get(id);
    if (!def || !g.pieces || g.pieces.__null) return null;
    const t = new Target(def, pos, yaw, opts);
    try { buildTarget(g, t, this._seed++); } catch (e) { g.reportError(`tame.build ${id}`, e); return null; }
    if (!t.structure || t.structure.pieces.size === 0) { if (t.structure) g.pieces.removeStructure(t.structure); return null; }
    this.targets.push(t);
    return t;
  }

  remove(t) {
    if (!t || t.removed) return false;
    t.removed = true;
    const i = this.targets.indexOf(t);
    if (i >= 0) this.targets.splice(i, 1);
    if (t.structure) this.game.pieces?.removeStructure?.(t.structure);
    if (t.actor) this._removeActor(t.actor);
    t.structure = null; t.actor = null;
    return true;
  }

  /** Remove every target (worldBuilt: the pieces are already gone). */
  clear(worldBuilt = false) {
    for (const t of this.targets.slice()) {
      if (worldBuilt) { t.structure = null; if (t.actor) this._removeActor(t.actor); t.actor = null; t.removed = true; }
      else this.remove(t);
    }
    this.targets.length = 0;
    this._pending.length = 0;
    this.dojo = null;
    this._boardFixed = null;
    if (this.board) this.board.hide(true);
  }

  /** Rebuild a target (or every cut one) now. */
  respawnNow(t = null) {
    if (t) { this._rebuild(t); return 1; }
    let n = 0;
    for (const x of this.targets) if (x.state !== 'fresh') { this._rebuild(x); n++; }
    return n;
  }

  _rebuild(t) {
    const g = this.game;
    if (t.removed) return;
    if (t.def.kind === 'body') { this._respawnBody(t); return; }
    if (t.structure) {
      g.particles?.burst?.('dustPuff', _v.copy(t.pos).setY(t.pos.y + 0.8), 0.6);
      g.pieces.removeStructure(t.structure);
      t.structure = null;
    }
    try { buildTarget(g, t, this._seed++); } catch (e) { g.reportError(`tame.rebuild ${t.def.id}`, e); }
    g.events?.emit?.('tame:respawn', { target: t });
  }

  // -------------------------------------------------------------- practice body (design 2.8.2)
  // HOOK (gore, D23): the body is a plain human avatar combatant; bones, organs, cross-sections and blood come from
  // the gore / sever pipeline (game.gore, game.sever) through the normal onCut path. The sandbox adds nothing visual.
  _spawnBody(pos, yaw, opts) {
    const g = this.game, A = g.actors;
    if (!A || A.__null || !A.types?.has?.('rival') || g.settings?.dismember === 'off') return null;
    const t = new BodyTarget(pos, yaw, opts);
    // low wooden plinth (one static piece in its own structure)
    try {
      const st = g.pieces.createStructure('tame:body');
      _q.setFromAxisAngle(_v.set(0, 1, 0), yaw);
      g.pieces.spawnBox({ pos: _f.set(pos.x, pos.y + 0.06, pos.z), quat: _q, size: _v.set(0.6, 0.12, 0.6), material: 'wood', structure: st, color: new THREE.Color(0x6a4a2e) });
      g.pieces.finalizeStructure(st);
      t.structure = st;
    } catch (e) { g.reportError('tame.body plinth', e); }
    this.targets.push(t);
    this._respawnBody(t);
    return t.actor ? t : (this.remove(t), null);
  }

  _respawnBody(t) {
    const g = this.game, A = g.actors;
    if (t.actor) { try { g.sever?.clear?.({ source: t.actor, dissolve: true }); } catch (e) { /* remains only */ } this._removeActor(t.actor); }
    t.actor = null; t.tGore = -1;
    const a = A.spawn('rival', _f.set(t.pos.x, t.pos.y + 0.12, t.pos.z), { team: 'dummy', yaw: t.yaw, name: TT.body, hpScale: 1, loadout: BODY_LOOK, life: 0 });
    if (!a) return;
    a.noTarget = true; a.aiPaused = true; a.invulnerable = false; a.tameBody = t; a.sbx = t.batch || a.sbx;
    a.practice = true;      // gore G7: every good blade pass cuts (no hp thresholds), the standing remains are pinned
    t.actor = a; t.state = 'fresh'; t.cuts = 0; t.tDeath = -1; t.tLimb = -1;
    g.events?.emit?.('tame:respawn', { target: t });
  }

  _removeActor(a) {
    const A = this.game.actors;
    try { if (A?.remove) A.remove(a); else if (a.alive) a.life = 0.01; } catch (e) { /* gone */ }
  }

  // ==================================================================== events
  _onBlade(e) {
    if (!e || e.local === false) return;
    this._anyBladeT = this.game.time.now;     // a blade cut of anything: spell-less cuts right after it are its by-products
    const body = e.kind === 'body' && e.target && e.target.tameBody;
    if (!(e.kind === 'piece' && e.piece && e.piece.tame) && !body) return;
    const b = this._bladeBuf[e.side === 'left' ? 'left' : 'right'];
    b.t = this.game.time.now; b.side = e.side; b.speed = e.speed; b.q = e.q; b.thrust = !!e.thrust; b.piece = e.piece;
    for (let i = 0; i < 3; i++) { b.dir[i] = e.dir[i]; b.axis[i] = e.axis[i]; b.point[i] = e.point[i]; b.normal[i] = e.normal[i]; }
    this._blade[b.side === 'left' ? 'left' : 'right'] = b;
    if (body) this._bodyCut(e.target.tameBody, b, null);
  }

  /** Fresh blade info of this frame (or 30 ms) for a target, or null (spell / trace cut). */
  _bladeFor(t) {
    const now = this.game.time.now;
    for (const s of ['right', 'left']) {
      const b = this._blade[s];
      if (!b || now - b.t > 0.03) continue;
      if (b.piece && b.piece.tame === t) return b;
      // the blade struck something right next to this target (its stand, a neighbour's falling half) and the small
      // practice cut reached it: still this blade's cut
      const dx = b.point[0] - t.pos.x, dz = b.point[2] - t.pos.z;
      if (dx * dx + dz * dz < 0.25) return b;
    }
    return null;
  }

  _onPieceCut(e) {
    const t = e.tame;
    if (!t || t.removed || !(t instanceof Target)) return;
    const now = this.game.time.now;
    // practice targets are cut, not smashed: the halves survive the blade that is still running through them
    if (e.a) e.a.hp = e.a.maxHp = Math.max(e.a.maxHp, TOUGH_HP);
    if (e.b) e.b.hp = e.b.maxHp = Math.max(e.b.maxHp, TOUGH_HP);
    if (e.a) e.a.tameHold = now + 0.5;      // the same swing does not cut the fresh halves again (Pieces.slice)
    if (e.b) e.b.tameHold = now + 0.5;
    let r = null;
    for (const x of this._pending) if (x.target === t && now - x.tLast < 0.02) { r = x; break; }
    if (!r) {
      // the same swing running on into the halves of a target it just cut: one cut, not judged again
      // a sweep through several bodies of one target (竹垣, 三本束) keeps its record open: one cut, n bodies
      for (const x of this._pending) if (x.target === t && now - x.tLast < 0.3) {
        if (this._bladeFor(t)) { x.tLast = now; if (e.a) x.va += e.a.volume || 0; if (e.b) x.vb += e.b.volume || 0; }
        x.n++; t.cuts++; t.tCut = now; return;
      }
      for (let i = this.log.length - 1; i >= 0 && i >= this.log.length - 4; i--) if (this.log[i].target === t && now - this.log[i].t < 0.3) { t.cuts++; t.tCut = now; return; }
      // a cut without blade info right after a blade cut (the blade ran on into the stand / a sliding half): not judged
      if (!this._bladeFor(t) && now - (this._anyBladeT ?? -9) < 0.4) { t.state = 'cut'; t.cuts++; t.tCut = now; this.stats.skipped = (this.stats.skipped || 0) + 1; return; }
      r = this._pool.pop() || { normal: new THREE.Vector3(), point: new THREE.Vector3(), axis: new THREE.Vector3(), blade: this._newBlade() };
      r.target = t; r.t0 = now; r.tLast = now; r.va = 0; r.vb = 0; r.rope = false; r.disc = false; r.hasBlade = false; r.n = 0;
      r.dyn = !!(e.piece && !e.piece.static);   // a loose fragment (a falling half) was cut
      r.normal.copy(e.plane.normal);
      r.axis.copy(e.piece.tameAx || t.axis);
      // cut point: the piece centre projected on the plane
      r.point.copy(e.piece.position).addScaledVector(e.plane.normal, -e.plane.distanceToPoint(e.piece.position));
      const b = this._bladeFor(t);
      if (b) {
        r.hasBlade = true;
        const rb = r.blade;
        rb.t = b.t; rb.side = b.side; rb.speed = b.speed; rb.q = b.q; rb.thrust = b.thrust;
        for (let i = 0; i < 3; i++) { rb.dir[i] = b.dir[i]; rb.axis[i] = b.axis[i]; rb.point[i] = b.point[i]; }
        r.point.fromArray(b.point);
      }
      this._pending.push(r);
    }
    r.n++;
    if (e.a) r.va += e.a.volume || 0;
    if (e.b) r.vb += e.b.volume || 0;
    if (e.piece.tameRole === 'rope') r.rope = true;
    if (e.piece.tameRole === 'disc') r.disc = true;
    t.state = 'cut'; t.cuts++; t.tCut = now;
  }

  _onLimb(e) {
    const t = e && e.actor && e.actor.tameBody;
    if (!t || t.removed) return;
    t.tLimb = this.game.time.now; t.state = 'cut'; t.cuts++;
    const name = TT.limb[e.limb] || e.limb;
    const gl = t.goreLine && this.game.time.now - (t.goreLineT ?? -9) < 0.1 ? t.goreLine : null;   // gore G7 report line
    t.goreLine = null;
    this._bodyCut(t, null, gl || TT.limbCut(name));
    this.game.events?.emit?.('tame:body', { target: t, actor: e.actor, what: 'limb', limb: e.limb });
  }

  _onKill(e) {
    const t = e && e.target && e.target.tameBody;
    if (!t || t.removed) return;
    t.tDeath = this.game.time.now; t.state = 'down';
    if (e.type === 'cut') this._bodyCut(t, null, TT.bodyCut);
    this.game.events?.emit?.('tame:body', { target: t, actor: e.target, what: 'death', limb: null });
  }

  /** gore G7 'gore:cut' on the practice body or its pinned remains: the readout names the bones / organs cut. */
  _onGoreCut(e) {
    const t = e && e.target && e.target.tameBody;
    if (!t || t.removed) return;
    const now = this.game.time.now;
    t.tGore = now;
    const rep = this.game.gore?.modules?.report;
    const line = rep && typeof rep.line === 'function' ? rep.line(e) : null;
    if (!line) return;
    if (e.kind === 'limb') { t.goreLine = line; t.goreLineT = now; return; }       // _onLimb (actor:limb follows) shows it
    const last = this.log[this.log.length - 1];
    if (last && last.body && last.target === t && last.label === TT.bodyCut && !last.gore) { last.label = line; last.gore = true; this._readout(t, last); return; }
    t.cuts++; t.state = 'cut';
    this._bodyCut(t, null, line);
    const l2 = this.log[this.log.length - 1];
    if (l2 && l2.target === t) l2.gore = true;
  }

  /** Readout for the practice body (no cleanness score; design 2.8.2). */
  _bodyCut(t, blade, line) {
    if (blade) { this._bodyBlade = { speed: blade.speed, normal: blade.normal.slice(), dir: blade.dir.slice() }; return; }
    const b = this._bodyBlade;
    let tilt = null;
    if (b) { const n = b.normal; tilt = Math.acos(Math.min(1, Math.abs(n[1]))) * 180 / Math.PI; }
    const res = { body: true, label: line, tilt, speed: b ? b.speed : null, score: 0, rank: '', name: '', hasuji: null, followLabel: '', clean: 0, pieces: 0, multi: 1, graze: false };
    this._pushLog(t, res);
    this._readout(t, res);
  }

  // ==================================================================== frame
  get active() { return this.targets.length > 0 || this._pending.length > 0 || !!this.course; }

  update(dt) {
    const g = this.game;
    if (this.board && this.board.group.visible) {
      this.board.tick(g.time.realDt ?? dt);
      if (this.board.shown && (this._boardT -= dt) <= 0 && !this._boardFixed) this.board.hide();
    }
    if (this.autoDojo && !this.dojo && this.sb.enabled) this._maybeDojo(dt);
    if (!this.active) return;
    const now = g.time.now;
    // blade sample ring (base = hand, tip = base + hand forward x reach)
    const hands = g.rig?.hands;
    if (hands) {
      for (const s of ['left', 'right']) {
        const h = hands[s];
        if (!h || !h.pos) continue;
        _fw.copy(_negZ).applyQuaternion(h.quat);
        ringWrite(this.rings[s], now, h.pos.x, h.pos.y, h.pos.z, h.pos.x + _fw.x * REACH, h.pos.y + _fw.y * REACH, h.pos.z + _fw.z * REACH);
      }
      this.stats.ring++;
    }
    // judge cuts once their follow-through samples are in
    for (let i = 0; i < this._pending.length; i++) {
      const r = this._pending[i];
      if (now - r.tLast < JUDGE_DELAY) continue;
      this._pending.splice(i--, 1);
      try { this._judge(r); } catch (e) { g.reportError('tame.judge', e); }
      this._pool.push(r);
    }
    this._missCheck(now);
    if ((this._chkT -= dt) <= 0) { this._chkT = 0.25; this._respawnCheck(now); }
  }

  _judge(r) {
    const g = this.game, t = r.target, c = this._cut;
    if (t.removed) return;
    r.normal.toArray(c.normal); r.axis.toArray(c.axis); r.point.toArray(c.point);
    // player right (horizontal) from the camera
    g.camera?.getWorldDirection?.(_f);
    const fl = Math.hypot(_f.x, _f.z) || 1;
    c.right[0] = -_f.z / fl; c.right[1] = 0; c.right[2] = _f.x / fl;
    const b = r.hasBlade ? r.blade : null;
    c.t = b ? b.t : r.t0; c.speed = b ? b.speed : null; c.thrust = b ? b.thrust : false; c.hand = b ? b.side : 'right'; c.q = b ? b.q : null;
    if (b) { c.dir = b.dir; } else c.dir = null;
    c.va = r.va; c.vb = r.vb;
    // alive tagged pieces of the target after the cut
    let n = 0;
    const P = g.pieces;
    for (const p of P.list) if (p.alive && p.tame === t) n++;
    c.pieces = n;
    c.kind = t.def.kind;
    c.rope = r.disc ? 0 : 1;
    if (r.rope && !t.discHit) t.ropeCut = true;
    if (r.disc) t.discHit = true;
    // multi: distinct targets cut by the same hand within 0.35 s
    const side = c.hand, now = g.time.now;
    let multi = 1;
    for (const x of this.log) if (x.side === side && x.t >= c.t - MULTI_WINDOW && x.target !== t && !x.body && x.blade === !!b) multi++;
    c.multi = Math.max(multi, r.n);   // bodies of one target cut in one sweep count too (竹垣 五本, 三本束)
    const res = judgeCut(c, b ? this.rings[side] : null, this.course, this._res);
    // grazing a loose fragment of an already cut target (the next swing nicks a falling half) is no attempt: not judged
    if (res.graze && r.dyn) { this.stats.skipped = (this.stats.skipped || 0) + 1; return; }
    const out = {
      target: t, id: t.def.id, t: c.t, side, blade: !!b, tilt: res.tilt, name: res.name, label: res.label, speed: res.speed, hasuji: res.hasuji,
      follow: res.follow, followLabel: res.followLabel, clean: res.clean, graze: res.graze, pieces: res.pieces, multi: res.multi,
      multiName: multiName(res.multi), score: res.score, rank: res.rank, angleScore: res.angleScore, wantedOk: res.wantedOk, spell: res.spell,
      rope: !!r.rope, disc: !!r.disc, n: r.n, judgedAt: now,
    };
    this.stats.judged++;
    updateStreak(this.streak, res, c.t);
    out.streak = this.streak.streak;
    this.today.best = Math.max(this.today.best, this.streak.streak); this.today.total = this.streak.total;
    // the multi count of the earlier cuts of this sweep rises with it (the board shows the best)
    for (const x of this.log) if (x.side === side && x.t >= c.t - MULTI_WINDOW && !x.body && x.blade === out.blade) x.multi = Math.max(x.multi, multi);
    this._pushLog(t, out);
    this._readout(t, out);
    this._feedback(out, b ? b.side : null, r.point);
    g.events?.emit?.('tame:judged', { target: t, result: out });
  }

  _pushLog(t, res) {
    res.target = t;
    this.log.push(res);
    if (this.log.length > 32) this.log.shift();
  }

  _feedback(res, side, point) {
    const g = this.game;
    const h = side ? g.rig?.hands?.[side] : null;
    if (res.graze) { g.audio?.play?.('wood_hit', point, { volume: 0.5 }); h?.haptic?.(0.3, 40); return; }
    h?.haptic?.(0.7, 80);
    if (res.rank === '極') g.audio?.play?.('ui_click', point, { volume: 0.6, pitch: 1.6 });
  }

  /** Miss: a fast swing (>= 3 m/s) whose tip passed within 0.6 m of a fresh target without cutting it. */
  _missCheck(now) {
    if (!this.targets.length) return;
    for (const s of ['left', 'right']) {
      const r = this.rings[s], o = ((r.w - 1) % 16) * 7, o0 = ((r.w - 2 + 16) % 16) * 7, buf = r.buf;
      if (r.w < 2) continue;
      const dt = buf[o] - buf[o0];
      if (!(dt > 1e-4)) continue;
      const sp = Math.hypot(buf[o + 4] - buf[o0 + 4], buf[o + 5] - buf[o0 + 5], buf[o + 6] - buf[o0 + 6]) / dt;
      const near = this._near[s];
      if (sp >= 3) {
        for (const t of this.targets) {
          if (t.state !== 'fresh' || t.def.kind === 'body' || t.def.kind === 'board') continue;
          const dx = buf[o + 4] - t.pos.x, dz = buf[o + 6] - t.pos.z, dy = buf[o + 5] - t.pos.y;
          if (dx * dx + dz * dz < 0.09 && dy > 0.3 && dy < 2.2) { this._near[s] = t; this._nearT = now; break; }
        }
      } else if (near && sp < 1.5) {
        this._near[s] = null;
        if (near.state === 'fresh' && !near.removed && now - near.tCut > 0.5) { missStreak(this.streak); this.stats.missed++; }
      }
    }
  }

  _respawnCheck(now) {
    const g = this.game;
    const delay = this.respawnDelay ?? g.settings?.tameRespawn ?? 3;
    for (const t of this.targets) {
      if (t.removed || !t.respawn) continue;
      if (t.def.kind === 'body') {
        if (!t.actor || t.actor.removed || (t.tDeath > 0 && now - Math.max(t.tDeath, t.tGore ?? -1) >= 4) || (t.tLimb > 0 && now - t.tLimb >= 8)) {
          if (delay > 0 || !t.actor || t.actor.removed) this._respawnBody(t);
        }
        continue;
      }
      if (t.state === 'fresh' && t.structure && this._downed(t)) { t.state = 'down'; t.tCut = now; }
      if (t.state !== 'fresh' && delay > 0 && now - t.tCut >= delay) this._rebuild(t);
    }
  }

  /** Knocked over without a cut: no tagged piece is static any more. */
  _downed(t) {
    for (const p of t.structure.pieces) if (p.alive && p.tame === t && p.static) return false;
    return true;
  }

  // ==================================================================== readout
  _readout(t, res) {
    const g = this.game, mode = g.settings?.tameReadout || 'board';
    if (mode === 'off') return;
    // popup: rank kanji (or the limb line) rising from the cut point
    _v.copy(t.pos); _v.y += t.def.kind === 'body' ? 1.9 : 1.6;
    try { g.vfx?.floatText?.(_v, res.body ? res.label : res.graze ? TT.graze : res.rank, res.body ? '#ff9a8a' : (RANK_COLORS[res.rank] || '#ffffff'), 0.32); } catch (e) { /* cosmetic */ }
    if (!g.rig?.isXR && g.ui?.toast) {
      const l = this._lines(res);
      try { g.ui.toast(`${l[0]}　${l[1]}`, 3); } catch (e) { /* ui optional */ }
    }
    if (mode !== 'board') return;
    this._drawBoard(t, res);
  }

  _lines(res) {
    if (res.body) return [res.label || TT.body, res.speed != null ? `${TT.speed} ${res.speed.toFixed(1)} m/s` : '', ''];
    const name = res.graze ? TT.graze : res.label;
    const l1 = `${name}  ${Math.round(res.tilt)}°`;
    const l2 = res.spell ? TT.spell : `${TT.hasuji} ${res.hasuji}   ${TT.speed} ${res.speed.toFixed(1)} m/s${res.followLabel ? `   ${TT.follow} ${res.followLabel}` : ''}`;
    const l3 = `${res.graze ? TT.graze : TT.clean}・${TT.pieces(res.pieces)}${res.multiName ? `・${res.multiName}` : ''}`;
    return [l1, l2, l3];
  }

  _ensureBoard() {
    if (this.board) return this.board;
    const g = this.game;
    const b = this.board = new CanvasPlane(g.renderer, { w: 512, h: 256, mpp: 0.5 / 512, name: 'tame-board', mipmaps: false });
    b.hide(true);
    (this.scene || g.scene)?.add?.(b.group);
    return b;
  }

  _drawBoard(t, res) {
    const g = this.game, b = this._ensureBoard(), ctx = b.begin(512, 256);
    const L = this._lines(res);
    // wooden board
    ctx.fillStyle = '#2a1c12'; ctx.fillRect(0, 0, 512, 256);
    ctx.fillStyle = '#4a3220'; ctx.fillRect(6, 6, 500, 244);
    ctx.strokeStyle = '#c8a870'; ctx.lineWidth = 3; ctx.strokeRect(10, 10, 492, 236);
    ctx.textBaseline = 'alphabetic';
    ctx.fillStyle = '#f4ecdc'; ctx.font = 'bold 44px serif'; ctx.fillText(L[0], 24, 62);
    ctx.font = '26px sans-serif'; ctx.fillStyle = '#e8dcc0'; ctx.fillText(L[1], 24, 112);
    ctx.fillText(L[2], 24, 156);
    // rank, streak, points
    if (!res.body) {
      ctx.font = 'bold 72px serif'; ctx.fillStyle = res.graze ? '#a09080' : (RANK_COLORS[res.rank] || '#fff');
      ctx.fillText(res.graze ? '—' : res.rank, 420, 82);
      ctx.font = '26px sans-serif'; ctx.fillStyle = '#ffd27a';
      ctx.fillText(`${TT.streak(this.streak.streak)}   +${res.score}`, 24, 200);
    }
    if (this._boardFixed) { ctx.font = '20px sans-serif'; ctx.fillStyle = '#c8b898'; ctx.fillText(TT.today(this.today.best, this.today.total), 24, 236); }
    // diagram: the target outline with the cut line at the measured tilt
    if (res.tilt != null) {
      const cx = 440, cy = 170;
      ctx.strokeStyle = '#c9ad68'; ctx.lineWidth = 3; ctx.strokeRect(cx - 14, cy - 46, 28, 92);
      const a = (res.tilt * Math.PI) / 180, dx = Math.cos(a) * 40, dy = Math.sin(a) * 40;
      ctx.strokeStyle = '#ff5a4a'; ctx.lineWidth = 3; ctx.beginPath(); ctx.moveTo(cx - dx, cy + dy); ctx.lineTo(cx + dx, cy - dy); ctx.stroke();
    }
    b.end();
    this.stats.redraws++;
    g.uploadMeter?.add?.(512 * 256 * 4);
    // place: fixed on the dojo post, else 0.9 m to the side of the target facing the head
    const grp = b.group;
    if (this._boardFixed) { grp.position.copy(this._boardFixed.pos); grp.rotation.set(0, this._boardFixed.yaw, 0); }
    else {
      const head = g.rig?.head || g.camera?.position;
      _f.copy(head).sub(t.pos); _f.y = 0;
      if (_f.lengthSq() < 1e-4) _f.set(0, 0, 1);
      _f.normalize();
      grp.position.set(t.pos.x - _f.z * 0.9, t.pos.y + 1.55, t.pos.z + _f.x * 0.9);
      grp.lookAt(head.x, t.pos.y + 1.55, head.z);
    }
    b.updatePlacement();
    b.show();
    this._boardT = BOARD_LIFE;
  }

  // ==================================================================== dojo (design 2.8.5)
  _maybeDojo(dt) {
    if ((this._dojoT = (this._dojoT || 0) - dt) > 0) return;
    this._dojoT = 0.5;
    const g = this.game, lp = g.worldgen?.layoutPoints;
    if (!lp || !lp.dojo || g.modes?.current?.id !== 'sandbox') return;
    const p = g.player?.position;
    if (!p) return;
    const dx = p.x - (lp.dojo.x - 3.5), dz = p.z - lp.dojo.z;
    if (dx * dx + dz * dz < 10 * 10) this.setupDojo();
  }

  /** Socket positions of the dojo deck (arena): 6 sockets across the deck facing +X (toward the arena). */
  dojoLayout() {
    const lp = this.game.worldgen?.layoutPoints;
    if (!lp || !lp.dojo) return null;
    const y = lp.dojo.y;                 // deck top
    const sockets = [-2.2, -1.32, -0.44, 0.44, 1.32, 2.2].map((z, i) => ({ pos: new THREE.Vector3(-17.4, y, z), yaw: Math.PI / 2, def: DOJO_SOCKETS[i] }));
    return { sockets, front: new THREE.Vector3(-14.8, y, 0), board: { pos: new THREE.Vector3(-19.4 + 0.06, y + 1.9, -2.0), yaw: Math.PI / 2 }, rack: new THREE.Vector3(-14.5, y - 0.12, 4.2) };
  }

  /** Build the dojo corner (once per world build). Returns false when the layout has no dojo deck. */
  setupDojo() {
    const g = this.game, L = this.dojoLayout();
    if (!L) return false;
    if (this.dojo) return true;
    this.dojo = L;
    this._boardFixed = L.board;
    L.sockets.forEach((s, i) => {
      let id = s.def;
      if (id === 'tame.body' && (g.settings?.dismember === 'off' || !g.actors?.types?.has?.('rival'))) id = 'tame.figure';
      s.target = this.spawn(id, s.pos, s.yaw, { socket: i }) || (id === 'tame.body' ? this.spawn('tame.figure', s.pos, s.yaw, { socket: i }) : null);
    });
    try { if (this.sb.registry.get('core:rack.blade')) this.sb.placeAt('core:rack.blade', L.rack, -Math.PI / 2, { quiet: true, now: true }); } catch (e) { g.reportError('tame.rack', e); }
    return true;
  }

  /** Replace the target of dojo socket i (0..5). */
  setSocket(i, id) {
    const s = this.dojo?.sockets?.[i];
    if (!s) return null;
    if (s.target) this.remove(s.target);
    s.def = id;
    s.target = this.spawn(id, s.pos, s.yaw, { socket: i });
    return s.target;
  }
}
