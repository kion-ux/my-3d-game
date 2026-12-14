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
    await t.eval(async ([DT, DEBUG]) => {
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
      W.dlog = [];
      if (DEBUG) for (const fn of ['shatter', '_crumble', '_melt', '_destroy']) {
        const P = g.pieces, o = P[fn].bind(P);
        P[fn] = function (p, ...a) { if (p && p.tame) W.dlog.push(fn + ':' + (p.static ? 's' : 'd') + ':' + p.hp.toFixed(0) + ' ' + new Error().stack.split('\n').slice(2, 6).map((l) => l.trim().replace(/\(.*\//, '(')).join(' < ')); return o(p, ...a); };
      }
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
      W.swing = (P, m, { dist = 0.8, w = 7.5, a0 = 0.9, lead = 0.3, after = 0.5, from = null } = {}) => {
        // m: tip motion direction at the hit (world). The plane holds F (hand -> P) and m: n = F x (-m).
        const hand = (from || rig.head).clone(); hand.y = P.y;
        const F = P.clone().sub(hand); const mm = m.clone().normalize();
        F.addScaledVector(mm, -F.dot(mm)).normalize();
        const S = mm.clone().negate();
        const n = new T.Vector3().crossVectors(F, S).normalize();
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
        return n;
      };
      // tip motion for a named cut seen from the player (right hand), as [x, y] in the player's right / up
      W.M = { kesa: [-1, -1], gyaku: [1, -1], yokoR: [-1, 0], yokoL: [1, 0], kiriage: [-1, 1], karatake: [0.02, -1] };
      W.m = (k, deg = 45) => {
        const [x, y] = W.M[k];
        const a = deg * Math.PI / 180;
        // tilt of the plane from the horizontal = angle of the motion from the horizontal
        const v = k === 'karatake' ? new T.Vector3(0.02, -1, 0) : y === 0 ? new T.Vector3(x, 0, 0) : new T.Vector3(x * Math.cos(a), y * Math.sin(a), 0);
        return v.normalize();
      };
      W.place = (id, x, z, yaw = 0) => W.tame.spawn(id, new T.Vector3(x, g.terrain.heightAt(x, z), z), yaw);
      W.axisN = (tiltDeg, rollDeg = 0) => {
        // plane normal at tilt (deg) from the vertical body axis: tilt 0 = horizontal cut (n = up)
        const a = tiltDeg * Math.PI / 180, r = rollDeg * Math.PI / 180;
        return new T.Vector3(Math.sin(a) * Math.cos(r), Math.cos(a), Math.sin(a) * Math.sin(r)).normalize();
      };
    }, [DT, !!process.env.TAME_DEBUG]);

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

    // ------------------------------------------------------------------------------------------ sword cut (every target)
    const HEIGHT = { 'tame.rope': 1.75, 'tame.figure': 1.35, 'shoot.board': 1.68, 'tame.log': 0.9, 'tame.ice': 0.9, 'tame.stone': 0.9 };
    const CUTM = { 'tame.rope': 'yokoR' };
    if (want('cut')) {
      for (const id of PIECE_TARGETS) {
        const r = await t.eval(([id, h, mk]) => {
          const W = window.__tm, T = W.T;
          W.reset();
          W.equip('haze_ichimonji_katana');
          const tg = W.place(id, 0, 4.6, 0);
          W.step(10);
          const n0 = W.tagged(tg), loose0 = tg.structure.loose;
          const P = new T.Vector3(0, W.y0 + h, 4.6);
          const n = W.swing(P, W.m(mk, 40), id === 'tame.rope' ? { a0: 0.45 } : {});
          W.step(30);
          return { dlog: W.dlog.splice(0), n0, loose0, n1: W.tagged(tg), n: n.toArray(), cuts: W.cuts.filter((c) => c.id === id), judged: W.judged.map((j) => ({ name: j.name, tilt: j.tilt, score: j.score, rope: j.rope, disc: j.disc })), state: tg.state };
        }, [id, HEIGHT[id] ?? 1.0, CUTM[id] || 'gyaku']);
        if (process.env.TAME_DEBUG) console.log(r.dlog.join('\n'));
        const c = r.cuts[0];
        const dot = c ? Math.abs(c.n[0] * r.n[0] + c.n[1] * r.n[1] + c.n[2] * r.n[2]) : 0;
        console.log(`sword ${id}: pieces ${r.n0} -> ${r.n1}, cuts ${r.cuts.length}, plane dot ${dot.toFixed(4)}, judged ${JSON.stringify(r.judged[0] || null)}, loose ${r.loose0}`);
        H.assert(r.loose0 === 0, `${id}: built fully supported`);
        H.assert(c && c.a && c.b, `${id}: the sword splits the target in two`);
        H.assert(dot > 0.999, `${id}: cut exactly on the blade plane (${dot})`);
        if (id !== 'tame.ice') H.assert(r.n1 > r.n0, `${id}: more tagged pieces after the cut`);   // brittle ice: the halves may shatter when the blade runs on
        H.assert(r.judged.length >= 1, `${id}: the cut is judged`);
        if (id === 'tame.rope') H.assert(r.cuts.some((x) => x.role === 'rope') && !r.cuts.some((x) => x.role === 'disc') && r.judged[0].rope, 'rope cut, disc intact');
      }
      // the exact case of the acceptance: 2 pieces of the touched mat, nothing new on a neighbour 0.6 m away
      const r = await t.eval(() => {
        const W = window.__tm, T = W.T;
        W.reset(); W.equip('haze_ichimonji_katana');
        const tg = W.place('tame.mat', 0, 4.6, 0), nb = W.place('tame.mat', 0.6, 4.6, 0), nb2 = W.place('tame.mat', -0.6, 4.6, 0);
        W.step(10);
        W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m('kesa', 45));
        W.step(30);
        return { a: W.tagged(tg), b: W.tagged(nb), c: W.tagged(nb2), judged: W.judged.length };
      });
      console.log('neighbours', JSON.stringify(r));
      H.assert(r.a === 2, `the touched mat is in exactly 2 pieces (${r.a})`);
      H.assert(r.b === 1 && r.c === 1, `neighbours 0.6 m away are untouched (${r.b}, ${r.c})`);
      H.assert(r.judged === 1, `one judged cut (${r.judged})`);
    }

    // ------------------------------------------------------------------------------------------ judge
    if (want('judge')) {
      const cases = [['kesa', 45, 'kesa'], ['gyaku', 45, 'gyaku_kesa'], ['yokoR', 0, 'yoko_r'], ['yokoL', 0, 'yoko_l'], ['kiriage', 35, 'kiriage'], ['kesa', 25, 'kesa'], ['karatake', 89, 'karatake']];
      for (const [mk, deg, name] of cases) {
        for (const w of [7.5, 5]) {
          const r = await t.eval(([mk, deg, w]) => {
            const W = window.__tm, T = W.T;
            W.reset(); W.equip('haze_ichimonji_katana');
            W.place('tame.matwide', 0, 4.6, 0);
            W.step(10);
            W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m(mk, deg), { w });
            W.step(20);
            const j = W.judged[0];
            return j ? { name: j.name, tilt: j.tilt, speed: j.speed, hasuji: j.hasuji, follow: j.followLabel, score: j.score, rank: j.rank } : null;
          }, [mk, deg, w]);
          const tilt = mk === 'karatake' ? 90 : deg, speed = w * 1.1;
          console.log(`judge ${mk} ${deg} w ${w}: ${JSON.stringify(r)}`);
          H.assert(r && r.name === name, `${mk}: named ${name} (${r && r.name})`);
          H.assert(Math.abs(r.tilt - tilt) <= 3, `${mk}: tilt ${r.tilt} within 3 deg of ${tilt}`);
          H.assert(Math.abs(r.speed - speed) <= 0.1 * speed, `${mk}: speed ${r.speed} within 10 % of ${speed}`);
          H.assert(r.hasuji >= 90, `${mk}: a planar scripted swing has a clean edge line (${r.hasuji})`);
        }
      }
    }
  } finally {
    await t.close();
  }
});
