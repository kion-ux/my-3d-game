// 試し斬り suite (sandbox SB10 / SB11): practice targets, cut events, judge, readout board, respawn, dojo, challenge.
//   node tests/tameshigiri.cjs [--only cut,rift,trace,judge,multi,respawn,dojo,body,challenge] [--shots]
// Scripted swings: the right hand is driven in world space (fake XR for gameplay, as tests/weapon-archetypes.cjs) by a
// planar arc through the target: blade direction d(a) = cos a F + sin a S around a fixed hand point, so the cut plane
// (axis x swing) has the scripted normal n = F x S and the tilt to the target axis is known exactly.
const H = require('./lib/harness.cjs');
const path = require('node:path');
const fs = require('node:fs');

const args = process.argv.slice(2);
const oi = args.indexOf('--only');
const ONLY = oi >= 0 ? new Set(args[oi + 1].split(',')) : (process.env.TAME_ONLY ? new Set(process.env.TAME_ONLY.split(',')) : null);
const want = (k) => !ONLY || ONLY.has(k);
const SHOTS = args.includes('--shots') || !!process.env.TAME_SHOTS;
const SHOT_DIR = process.env.TAME_SHOT_DIR || null;
const DT = 1 / 60;
const PIECE_TARGETS = ['tame.mat', 'tame.mat3', 'tame.matwide', 'tame.bamboo', 'tame.bamboo5', 'tame.rope', 'tame.log', 'tame.ice', 'tame.stone', 'tame.figure', 'shoot.board'];

H.run('tameshigiri', async () => {
  const t = await H.start({ query: 'test&mode=sandbox&map=arena', echo: false, width: 960, height: 600 });
  const shot = async (name) => {
    if (!SHOTS) return;
    await t.eval(() => window.__tm.render());
    const p = await t.shot(`tame-${name}`);
    if (SHOT_DIR) { fs.mkdirSync(SHOT_DIR, { recursive: true }); fs.copyFileSync(p, path.join(SHOT_DIR, `tame-${name}.png`)); }
    console.log('shot', path.basename(p));
  };
  try {
    await t.step(30);
    await t.eval(async ([DT]) => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig;
      const W = window.__tm = { G, g, T, dt: DT, fakeXR: false, inRig: false, script: null, st: 0, judged: [], cuts: [], blades: [] };
      Object.defineProperty(rig, 'isXR', { configurable: true, get() { return W.fakeXR && !W.inRig; } });
      const ru = rig.update.bind(rig);
      rig.update = (dt, f) => { W.inRig = true; try { ru(dt, f); } finally { W.inRig = false; } };
      const uf = rig._updateFlat.bind(rig);
      const _m = new T.Matrix4();
      rig._updateFlat = (dt) => {
        W.st += dt;
        const s = W.script;
        if (s) rig.flat.mouse[0] = false;
        uf(dt);
        if (s) {
          const k = s(W.st), h = rig.hands.right;
          h.pos.copy(k.p); h.aimPos.copy(k.p);
          _m.makeBasis(k.x, k.y, k.z); h.quat.setFromRotationMatrix(_m); h.aimQuat.copy(h.quat);
          h.aimDir.copy(k.z).negate();
        }
      };
      g.events.on('tame:judged', (e) => W.judged.push(e.result));
      g.events.on('piece:cut', (e) => W.cuts.push({ id: e.tame.def.id, n: e.plane.normal.toArray(), a: !!e.a, b: !!e.b, role: e.piece.tameRole || null }));
      g.events.on('blade:cut', (e) => { if (e.kind === 'piece') W.blades.push({ speed: e.speed, n: e.normal.slice(), tame: !!(e.piece && e.piece.tame) }); });
      W.step = (n) => G.step(Math.max(1, n), DT, false);
      W.secs = (s) => W.step(Math.round(s / DT));
      W.render = () => G.step(1, DT, true);
      W.tame = g.sandbox.tame;
      W.y0 = g.terrain.heightAt(0, 0);
      W.reset = () => {
        W.script = null; W.fakeXR = false;
        W.tame.clear(); W.tame.course = null; W.tame.respawnDelay = 0;
        W.judged.length = 0; W.cuts.length = 0; W.blades.length = 0;
        const p = g.player; if (!p.alive) p.respawn?.();
        p.hp = p.maxHp; p.mana = p.maxMana;
        G.teleport(0, W.y0 + 0.05, 6, 0); G.look(0, -0.1);
        W.step(3);
      };
      W.equip = (id) => { g.spells.localCaster.setSpell('right', id); W.step(3); };
      W.tagged = (tg) => { let n = 0; for (const p of g.pieces.list) if (p.alive && p.tame === tg) n++; return n; };
      W.taggedAll = () => { let n = 0; for (const p of g.pieces.list) if (p.alive && p.tame) n++; return n; };
      /**
       * Planar swing through world point P: hand fixed at P - F * dist, blade sweeps angle +a0 .. -a0 in the plane
       * spanned by F and S (S = n x F), angular speed w (rad/s). n = wanted cut-plane normal (unit). dir sign: the tip
       * moves along -S at the hit.
       */
      W.swing = (P, n, { dist = 0.8, w = 7.5, a0 = 0.9, lead = 0.3, after = 0.5 } = {}) => {
        const hand = rig.head.clone(); hand.y = P.y;
        const F = P.clone().sub(hand); F.addScaledVector(n, -F.dot(n)); F.normalize();
        const S = new T.Vector3().crossVectors(n, F).normalize();
        const Hp = P.clone().addScaledVector(F, -dist);
        const d = new T.Vector3(), y = new T.Vector3(), x = new T.Vector3(), z = new T.Vector3();
        const dur = (2 * a0) / w;
        W.script = (tt) => {
          const k = Math.min(1, Math.max(0, (tt - lead) / dur)), a = a0 - 2 * a0 * k;
          d.copy(F).multiplyScalar(Math.cos(a)).addScaledVector(S, Math.sin(a));
          y.copy(F).multiplyScalar(Math.sin(a)).addScaledVector(S, -Math.cos(a));   // tip motion direction
          z.copy(d).negate(); x.crossVectors(y, z).normalize();
          return { p: Hp, x, y, z };
        };
        W.fakeXR = true; W.st = 0;
        W.secs(lead + dur + after);
        W.script = null; W.fakeXR = false;
        W.secs(0.3);
      };
      W.place = (id, x, z, yaw = 0) => W.tame.spawn(id, new T.Vector3(x, g.terrain.heightAt(x, z), z), yaw);
      W.axisN = (tiltDeg, rollDeg = 0) => {
        // plane normal at tilt (deg) from the vertical body axis: tilt 0 = horizontal cut (n = up)
        const a = tiltDeg * Math.PI / 180, r = rollDeg * Math.PI / 180;
        return new T.Vector3(Math.sin(a) * Math.cos(r), Math.cos(a), Math.sin(a) * Math.sin(r)).normalize();
      };
    }, [DT]);

    // ------------------------------------------------------------------------------------------ registry
    const reg = await t.eval(() => {
      const W = window.__tm, sb = W.g.sandbox;
      sb.sync();
      const ids = sb.registry.list('target').map((e) => e.id);
      return { ids, n: W.tame.list().length };
    });
    console.log('target entries', reg.ids.join(' '));
    for (const id of PIECE_TARGETS) H.assert(reg.ids.includes(`core:${id}`), `entry core:${id}`);
    H.assert(reg.ids.includes('core:tame.body'), 'practice body entry');

    // ------------------------------------------------------------------------------------------ sword cut
    if (want('cut')) {
      const r = await t.eval(() => {
        const W = window.__tm, T = W.T;
        W.reset();
        W.equip('haze_ichimonji_katana');
        const tg = W.place('tame.mat', 0, 4.6, 0), nb = W.place('tame.mat', 0.6, 4.6, 0);
        W.step(10);
        const n0 = W.tagged(tg), nb0 = W.tagged(nb);
        const P = new T.Vector3(0, W.y0 + 1.0, 4.6);
        W.swing(P, W.axisN(45, 0));
        return { n0, n1: W.tagged(tg), nb0, nb1: W.tagged(nb), judged: W.judged.slice(), cuts: W.cuts.slice(), blades: W.blades.slice() };
      });
      console.log('cut', JSON.stringify({ n0: r.n0, n1: r.n1, nb: [r.nb0, r.nb1], cuts: r.cuts, blades: r.blades.slice(0, 3) }));
      console.log('judged', JSON.stringify(r.judged.map((j) => ({ id: j.id, name: j.name, tilt: +j.tilt.toFixed(1), speed: j.speed && +j.speed.toFixed(2), hasuji: j.hasuji, follow: j.followLabel, clean: +j.clean.toFixed(2), score: j.score, rank: j.rank, pieces: j.pieces }))));
    }
  } finally {
    await t.close();
  }
});
