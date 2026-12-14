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
      g.events.on('piece:cut', (e) => W.cuts.push({ id: e.tame.def.id, n: e.plane.normal.toArray(), a: !!e.a, b: !!e.b, da: e.a ? e.plane.distanceToPoint(e.a.position) : 0, pc: e.plane.constant, db: e.b ? e.plane.distanceToPoint(e.b.position) : 0, role: e.piece.tameRole || null }));
      g.events.on('blade:cut', (e) => { if (e.kind === 'piece') W.blades.push({ speed: e.speed, n: e.normal.slice(), tame: !!(e.piece && e.piece.tame) }); });
      W.step = (n) => G.step(Math.max(1, n), DT, false);
      W.dlog = [];
      if (DEBUG) for (const fn of ['shatter', '_crumble', '_melt', '_destroy', '_convert', '_knockLoose', 'makeDynamic']) {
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
        const p = g.player; if (!p.alive) p.respawn?.(); p.invulnerable = true; g.pieces.clearDebris?.(); g.worldgen.resetTerrain?.();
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

    // ------------------------------------------------------------------------------------------ rift + finger trace
    if (want('rift') || want('trace')) {
      await t.eval(() => {
        const W = window.__tm, G = W.G, g = W.g, T = W.T;
        W.lookAt = (p) => { const d = p.clone().sub(g.rig.head); const l = d.length(); G.look(Math.atan2(-d.x, -d.z), Math.asin(Math.max(-1, Math.min(1, d.y / l)))); };
        W.draw = (pts, N = 30) => {
          const E = g.rig.head.clone(), d = new T.Vector3(), a = new T.Vector3(), b = new T.Vector3();
          W.lookAt(pts[0]); G.step(2, 1 / 60);
          G.mouse(0, true); G.step(1, 1 / 60);
          for (let i = 1; i <= N; i++) {
            const k = i / N;
            a.copy(pts[0]).sub(E).normalize(); b.copy(pts[1]).sub(E).normalize();
            d.copy(a).lerp(b, k); W.lookAt(d.add(E)); G.step(1, 1 / 60);
          }
          G.mouse(0, false); G.step(2, 1 / 60);
        };
      });
      for (const how of ['rift', 'trace']) {
        if (!want(how)) continue;
        for (const id of PIECE_TARGETS) {
          const r = await t.eval(([id, h, how]) => {
            const W = window.__tm, G = W.G, g = W.g, T = W.T;
            W.reset();
            G.teleport(0, W.y0 + 0.05, 7.6, 0); W.step(20);
            const c = g.spells.localCaster;
            c.setSpell('right', 'rift'); c.cooldowns.right = 0; W.step(3);
            const tg = W.place(id, 0, 4.6, 0);
            W.step(10);
            const n0 = W.tagged(tg);
            const P = new T.Vector3(0, W.y0 + h, 4.6);
            if (how === 'rift') {
              W.lookAt(P); G.step(30, 1 / 60);
              G.mouse(0, true); G.step(1, 1 / 60); G.mouse(0, false);
              W.secs(1.2);
            } else {
              W.draw([P.clone().add(new T.Vector3(-0.45, 0.3, 0)), P.clone().add(new T.Vector3(0.45, -0.3, 0))]);
              G.mouse(2, true); G.step(1, 1 / 60); G.mouse(2, false);
              W.secs(1.5);
            }
            W.lookAt(P); W.step(2);
            return { head: g.rig.head.toArray().concat(g.rig.hands.right.pos.toArray()), n0, n1: W.tagged(tg), cuts: W.cuts.filter((x) => x.id === id), judged: W.judged.map((j) => ({ name: j.name, tilt: +j.tilt.toFixed(1), spell: j.spell, score: j.score })) };
          }, [id, how === 'rift' ? (id === 'tame.rope' ? 2.0 : (HEIGHT[id] ?? 1.0) + 0.25) : HEIGHT[id] ?? 1.0, how]);   // flat-mode rift: the blade plane runs from the hand, ~0.25 m below the aim
          const c = r.cuts.find((x) => x.a && x.b);
          if (process.env.TAME_DEBUG) console.log(JSON.stringify(r.cuts), JSON.stringify(r.head));
          console.log(`${how} ${id}: pieces ${r.n0} -> ${r.n1}, cuts ${r.cuts.length}, judged ${JSON.stringify(r.judged[0] || null)}`);
          H.assert(c, `${how} ${id}: splits the target in two`);
          H.assert(c.da > 0 && c.db < 0, `${how} ${id}: the halves lie on the two sides of the cut plane (${c.da.toFixed(3)}, ${c.db.toFixed(3)})`);
          H.assert(r.judged.length >= 1 && r.judged[0].spell, `${how} ${id}: judged as a spell cut`);
        }
      }
    }

    // ------------------------------------------------------------------------------------------ multi-target sweep
    if (want('multi')) {
      const r = await t.eval(() => {
        const W = window.__tm, T = W.T;
        W.reset(); W.equip('haze_ichimonji_katana');
        const tg = W.place('tame.bamboo5', 0, 4.6, 0);
        W.step(10);
        const n0 = W.tagged(tg);
        W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m('yokoR'), { dist: 0.5, a0: 1.3 });
        W.step(20);
        const bam = { n0, n1: W.tagged(tg), cuts: W.cuts.filter((c) => c.a && c.b).length, judged: W.judged.map((j) => ({ multi: j.multi, name: j.multiName, label: j.label })) };
        W.reset(); W.equip('haze_ichimonji_katana');
        const ms = [-0.6, 0, 0.6].map((x) => W.place('tame.mat', x, 4.6, 0));
        W.step(10);
        W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m('yokoR'), { dist: 0.5, a0: 1.3 });
        W.step(20);
        const mats = { skipped: W.tame.stats.skipped, pieces: ms.map((m) => W.tagged(m)), judged: W.judged.map((j) => ({ id: j.id, multi: j.multi, name: j.multiName })) };
        // mat3: one stroke through all three
        W.reset(); W.equip('haze_ichimonji_katana');
        W.place('tame.mat3', 0, 4.6, 0); W.step(10);
        W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m('kesa', 40));
        W.step(20);
        const m3 = W.judged.map((j) => ({ multi: j.multi, name: j.multiName }));
        return { bam, mats, m3 };
      });
      console.log('multi', JSON.stringify(r));
      H.assert(r.bam.cuts === 5 && r.bam.n1 === 10, `one sweep cuts the 5 bamboos (${r.bam.cuts} cuts, ${r.bam.n1} pieces)`);
      H.assert(r.bam.judged.length === 1 && r.bam.judged[0].multi === 5 && r.bam.judged[0].name === '五本抜き', 'judged once as 五本抜き');
      H.assert(r.mats.pieces.every((n) => n === 2), `three mats in one sweep: each in 2 pieces (${r.mats.pieces})`);
      H.assert(r.mats.judged.length === 3 && Math.max(...r.mats.judged.map((j) => j.multi)) === 3, 'three targets in one sweep: 三本抜き');
      H.assert(r.m3.length === 1 && r.m3[0].multi === 3, 'the 3-mat bundle in one stroke counts 3');
    }

    // ------------------------------------------------------------------------------------------ respawn + board + cost
    if (want('respawn')) {
      const r = await t.eval(() => {
        const W = window.__tm, G = W.G, g = W.g, T = W.T;
        const out = {};
        let respawnT = -1;
        g.events.on('tame:respawn', () => { respawnT = g.time.now; });
        for (const d of [1, 3]) {
          W.reset(); W.equip('haze_ichimonji_katana');
          W.tame.respawnDelay = null; g.settings.tameRespawn = d;
          const tg = W.place('tame.mat', 0, 4.6, 0); W.step(10);
          respawnT = -1;
          W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m('kesa'));
          const tCut = tg.tCut;
          W.secs(d + 1.5);
          out[d] = { dt: respawnT - tCut, state: tg.state, pieces: W.tagged(tg) };
        }
        // manual: nothing until respawnNow
        W.reset(); W.equip('haze_ichimonji_katana');
        W.tame.respawnDelay = null; g.settings.tameRespawn = 0;
        const tg = W.place('tame.mat', 0, 4.6, 0); W.step(10);
        W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m('kesa'));
        W.secs(6);
        out.manual = { state: tg.state, pieces: W.tagged(tg) };
        W.tame.respawnNow();
        W.step(2);
        out.manual.after = { state: tg.state, pieces: W.tagged(tg) };
        g.settings.tameRespawn = 3;
        // board: drawn once per judged cut, nothing uploaded on idle frames
        const b = W.tame.board;
        out.board = { exists: !!b, visible: b && b.group.visible, redraws: W.tame.stats.redraws };
        const r0 = W.tame.stats.redraws;
        W.reset();
        W.tame.course = null;
        const ups = [];
        for (let i = 0; i < 30; i++) { G.step(1, 1 / 60, true); ups.push(G.uploadBytes()); }
        out.board.idleRedraws = W.tame.stats.redraws - r0;
        out.board.idleUpload = Math.max(...ups);
        // 16 targets: 0 extra draw calls (they live in the piece batches)
        W.reset();
        if (W.tame.board) W.tame.board.hide(true);
        G.look(0, -0.05); G.step(3, 1 / 60, true);
        const d0 = G.state().draw.calls;
        const list = [];
        const ids = ['tame.mat', 'tame.mat3', 'tame.matwide', 'tame.bamboo', 'tame.bamboo5', 'tame.rope', 'tame.log', 'tame.ice', 'tame.stone', 'tame.figure', 'shoot.board', 'tame.mat', 'tame.mat', 'tame.bamboo', 'tame.log', 'tame.mat3'];
        ids.forEach((id, i) => list.push(W.place(id, -6 + (i % 8) * 1.6, 2 - Math.floor(i / 8) * 2.2, 0)));
        G.step(3, 1 / 60, true);
        const d1 = G.state().draw.calls;
        // untagged pieces: a cut emits no 'piece:cut'
        const n0 = W.cuts.length;
        const post = g.pieces.spawnBox({ size: new T.Vector3(0.2, 1.4, 0.2), pos: new T.Vector3(4, W.y0 + 0.7, 4), material: 'wood', static: true });
        g.pieces.slicePiece(post, new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.3, 1, 0).normalize(), new T.Vector3(4, W.y0 + 0.8, 4)), {});
        out.cost = { d0, d1, spawned: list.filter(Boolean).length, untaggedEvents: W.cuts.length - n0 };
        return out;
      });
      console.log('respawn', JSON.stringify(r));
      H.assert(Math.abs(r[1].dt - 1) <= 0.5 && r[1].state === 'fresh' && r[1].pieces === 1, `respawn after 1 s (${r[1].dt.toFixed(2)})`);
      H.assert(Math.abs(r[3].dt - 3) <= 0.5 && r[3].state === 'fresh', `respawn after 3 s (${r[3].dt.toFixed(2)})`);
      H.assert(r.manual.state === 'cut' && r.manual.pieces === 2, 'manual: no respawn by itself');
      H.assert(r.manual.after.state === 'fresh' && r.manual.after.pieces === 1, 'manual: 的を立て直す rebuilds it');
      H.assert(r.board.exists && r.board.redraws >= 3, `the board was drawn for the cuts (${r.board.redraws})`);
      H.assert(r.board.idleRedraws === 0 && r.board.idleUpload === 0, `no board redraw / upload on idle frames (${r.board.idleRedraws}, ${r.board.idleUpload} B)`);
      H.assert(r.cost.spawned === 16 && r.cost.d1 - r.cost.d0 <= 0, `16 targets add no draw call (${r.cost.d0} -> ${r.cost.d1})`);
      H.assert(r.cost.untaggedEvents === 0, 'untagged cuts emit no piece:cut');
    }

    // ------------------------------------------------------------------------------------------ dojo + body
    if (want('dojo')) {
      const r = await t.eval(() => {
        const W = window.__tm, G = W.G, g = W.g, T = W.T;
        W.reset();
        const lp = g.worldgen.layoutPoints;
        G.teleport(lp.dojo.x, lp.dojo.y, lp.dojo.z, Math.PI / 2); G.look(Math.PI / 2, -0.12);
        W.secs(1.5);                       // the dojo is built when the player comes near the deck (sandbox mode)
        const d = W.tame.dojo;
        const sockets = d ? d.sockets.map((s) => s.target ? s.target.def.id : null) : null;
        const body = d && d.sockets[5].target;
        return { has: !!d, sockets, body: body ? { kind: body.def.kind, actor: !!body.actor, team: body.actor?.team, paused: !!body.actor?.aiPaused, noTarget: !!body.actor?.noTarget } : null, rack: g.sandbox.things.some((x) => x.entry.id === 'core:rack.blade'), boardFixed: !!W.tame._boardFixed };
      });
      console.log('dojo', JSON.stringify(r));
      H.assert(r.has && r.sockets.length === 6 && r.sockets.every(Boolean), 'dojo: 6 sockets with targets');
      H.assert(r.sockets.slice(0, 5).join() === 'tame.mat,tame.mat,tame.mat3,tame.bamboo,tame.rope', 'dojo socket order');
      H.assert(r.body && (r.body.kind === 'body' ? r.body.actor && r.body.team === 'dummy' && r.body.paused && r.body.noTarget : r.sockets[5] === 'tame.figure'), 'socket 6: 稽古体 (frozen human on team dummy) or 藁人形');
      H.assert(r.rack, 'dojo: blade rack placed');
      if (SHOTS) {
        const pp = await t.eval(() => {
          const W = window.__tm, G = W.G, g = W.g, lp = g.worldgen.layoutPoints;
          W.secs(4);
          G.teleport(lp.dojo.x + 1.2, lp.dojo.y - 0.1, lp.dojo.z + 0.4, Math.PI / 2); W.step(5);
          G.look(Math.PI / 2 + 0.08, -0.2); W.step(5); G.step(2, 1 / 60, true);
          return [g.player.position.toArray().map((v) => +v.toFixed(2)), lp.dojo.toArray().map((v) => +v.toFixed(2))];
        });
        console.log('dojo view', JSON.stringify(pp));
        await shot('dojo');
      }
      // body: a blade cut through the practice body is read on the board (gore hook: the cut is the sever / gore pipeline's)
      if (r.body && r.body.kind === 'body') {
        // the practice body finishes building asynchronously (avatar parts): give the page real time, as a player walking up
        for (let i = 0; i < 8; i++) { await t.eval(() => window.__tm.G.step(15, 1 / 60, false)); await new Promise((res) => setTimeout(res, 250)); }
        const b = await t.eval(() => {
          const W = window.__tm, G = W.G, g = W.g, T = W.T;
          const s = W.tame.dojo.sockets[5], a = s.target.actor;
          W.equip('haze_ichimonji_katana');
          const P = a.position.clone(); P.y += 1.0;
          const from = P.clone().add(new T.Vector3(1.4, 0.6, 0));
          let limb = 0, dead = 0;
          g.events.on('tame:body', (e) => { if (e.what === 'limb') limb++; else dead++; });
          const lp = g.worldgen.layoutPoints;
          G.teleport(lp.dojo.x + 1.2, lp.dojo.y - 0.1, lp.dojo.z + 0.4, Math.PI / 2); G.look(Math.PI / 2 + 0.08, -0.2); G.step(2, 1 / 60, true);
          // a horizontal cut through the waist, then wait for the respawn (4 s after death)
          W.swing(P, new T.Vector3(0, 0, -1), { from });
          W.step(30);
          const after = { alive: a.alive, limb, dead, log: W.tame.log.filter((x) => x.body).map((x) => x.label) };
          W.secs(5);
          return { ...after, respawned: s.target.actor !== a && !!s.target.actor && s.target.actor.alive, gore: !!g.gore };
        });
        console.log('body', JSON.stringify(b));
        H.assert(b.log.length >= 1, `the practice body cut is read out (${b.log})`);
        if (!b.alive) H.assert(b.respawned, 'a fresh practice body stands again after the death cut');
      }
    }

    // ------------------------------------------------------------------------------------------ screenshots
    if (SHOTS && want('shots')) {
      await t.eval(() => {
        const W = window.__tm, G = W.G, g = W.g, T = W.T;
        W.reset(); W.equip('haze_ichimonji_katana');
        W.tame.respawnDelay = 0;
        W.secs(5);                                            // let the mode banner and toasts go
        W.place('tame.mat', 0, 4.6, 0); W.place('tame.bamboo', -0.9, 4.4, 0); W.place('tame.figure', 1.1, 4.2, 0); W.place('tame.mat3', -1.9, 4.0, 0); W.place('tame.rope', 2.4, 3.8, 0);
        G.teleport(0, W.y0 + 0.05, 7.2, 0); G.look(0, -0.08);
        W.step(20); G.step(2, 1 / 60, true);
      });
      await shot('before');
      await t.eval(() => {
        const W = window.__tm, G = W.G, T = W.T;
        W.swing(new T.Vector3(0, W.y0 + 1.0, 4.6), W.m('kesa', 40), { after: 0.2 });
        G.step(30, 1 / 60, false); G.step(1, 1 / 60, true);
        const m = W.tame.targets[0];
        const ps = []; for (const p of W.g.pieces.list) if (p.alive && p.tame === m) ps.push({ y: +p.position.y.toFixed(2), s: p.static, vis: p.vis, v: +p.volume.toFixed(4) });
        return ps.concat(W.dlog.splice(0).filter((l) => !l.startsWith('_destroy')));
      }).then((ps) => console.log('after-cut mat pieces', JSON.stringify(ps, null, 1)));
      await shot('after');
      await t.eval(() => {
        const W = window.__tm, G = W.G, g = W.g;
        const b = W.tame.board.group.position;
        const nrm = new W.T.Vector3(0, 0, 1).applyQuaternion(W.tame.board.group.quaternion);
        const d = b.clone().sub(g.rig.head);
        G.teleport(b.x + nrm.x * 0.75, W.y0 + 0.05, b.z + nrm.z * 0.75, 0);
        W.step(1);
        const e = b.clone().sub(g.rig.head);
        G.look(Math.atan2(-e.x, -e.z), Math.asin(e.y / e.length()));
        W.tame._boardT = 5;
        G.step(2, 1 / 60, true);
        return d.length();
      });
      await shot('board');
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
    // ------------------------------------------------------------------------------------------ challenge (SB11)
    if (want('challenge')) {
      // hub card
      const hub = await t.eval(() => {
        const g = window.__tm.g;
        g.modes.start('challenge'); window.__tm.step(10);
        const st = g.ui.stack?.[0];
        return (st?.st?.buttons || []).map((b) => b.label);
      });
      H.assert(hub.some((b) => b.includes('試し斬り')), `hub lists 試し斬り (${hub.length} buttons)`);
      // one scripted run: plan = per order a list of swings [motion, deg, height, opts, lateral]; sloppy = bad angles,
      // slow swings and skipped orders
      const PERFECT = [
        [['kesa', 45, 1.0]], [['gyaku', 45, 1.0]], [['yokoR', 0, 1.0]], [['kesa', 30, 1.0]],
        [['yokoR', 0, 1.25], ['yokoL', 0, 0.8]], [['yokoR', 0, 1.75, { a0: 0.45 }]],
        [['yokoR', 0, 1.0, { dist: 0.5, a0: 1.3 }]], [['yokoR', 0, 1.0, { dist: 0.5, a0: 1.3 }]], [['kiriage', 35, 1.0]],
        [['yokoR', 0, 1.62], ['karatake', 89, 1.42, {}, 0.5], ['karatake', 89, 1.42, {}, -0.5], ['yokoR', 0, 1.08]],
      ];
      const SLOPPY = [
        [['yokoR', 0, 1.0, { w: 4 }]], [], [['kesa', 60, 1.0, { w: 4 }]], [], [['kesa', 45, 1.0, { w: 4 }]], [['kesa', 45, 1.0, { w: 4 }]],
        [], [['kesa', 45, 1.0, { w: 4 }]], [], [],
      ];
      const run = async (plan, label) => {
        await t.eval(() => {
          const W = window.__tm, g = W.g;
          W.script = null; W.fakeXR = false; W.judged.length = 0;
          g.modes.start('ch_tameshigiri'); W.step(5);
          g.player.invulnerable = true;
        });
        const r = await t.eval(([plan]) => {
          const W = window.__tm, g = W.g, T = W.T, m = g.modes.current;
          const out = { id: m.id, orders: [], steps: 0 };
          // simulate frame by frame without rendering (a rendered frame per step queues SwiftShader work for minutes)
          const until = (fn, max) => { let n = 0; g.manualStep = true; while (!fn() && n < max) { g.frame(W.dt, undefined, true); n++; out.steps++; } return n < max; };
          until(() => m.state === 'play' && m.phase === 'order', 600);
          out.blade = g.spells.localCaster.loadout.right;
          out.front = m.target ? +Math.hypot(m.target.pos.x - g.player.position.x, m.target.pos.z - g.player.position.z).toFixed(2) : null;
          for (let i = 0; i < plan.length; i++) {
            until(() => (m.phase === 'order' && m.order === i) || m.ended, 900);
            if (m.ended) break;
            W.step(10);
            const tg = m.target, yaw = Math.atan2(tg.pos.x - g.rig.head.x, tg.pos.z - g.rig.head.z);
            for (const [k, deg, h, o, lat] of plan[i]) {
              const v = W.m(k, deg);
              // W.m is in the frame of a player facing -Z: turn it to the player's facing (toward the target)
              v.applyAxisAngle(new T.Vector3(0, 1, 0), yaw - Math.PI);
              const P = new T.Vector3(tg.pos.x, tg.pos.y + h, tg.pos.z), fx = tg.pos.x - g.rig.head.x, fz = tg.pos.z - g.rig.head.z, fl = Math.hypot(fx, fz);
              if (lat) { P.x += (-fz / fl) * lat; P.z += (fx / fl) * lat; }
              W.swing(P, v, Object.assign({ after: 0.2 }, o || {}));
              if (m.order !== i) break;
            }
            until(() => m.order !== i || m.ended, 900);
            out.orders.push({ i, score: m.orderScores[i], rank: m.orderRanks[i] });
          }
          until(() => m.ended, 1800);
          W.step(90);                                   // slow-mo + the panel delay
          const st = g.ui.stack?.[0];
          out.ended = m.ended; out.final = m.finalScore; out.sum = m.orderScores.reduce((a, b) => a + b, 0); out.streak = W.tame.streak.streak;
          out.medal = m.result?.medal ?? null; out.time = m.stateTime; out.lines = st?.st?.lines || [];
          out.rec = g.modes.record('challenge:tameshigiri:score'); out.recMedal = g.modes.record('challenge:tameshigiri:medal');
          out.judged = W.judged.map((j) => `${j.id}:${j.name}:${Math.round(j.tilt)}:${j.score}:x${j.multi}:${j.pieces}p:s${j.streak}`);
          return out;
        }, [plan]);
        console.log(`challenge ${label}: ${JSON.stringify(r)}`);
        return r;
      };
      const best = await run(PERFECT, 'perfect');
      await shot('challenge-result');
      H.assert(best.id === 'ch_tameshigiri' && best.blade, `challenge runs with a blade equipped (${best.blade})`);
      H.assert(best.front > 0.8 && best.front < 2, `targets stand in reach in front of the player (${best.front} m)`);
      H.assert(best.ended && best.orders.length === 10, `all 10 orders (${best.orders.length})`);
      H.assert(best.final >= 1650, `scripted perfect run reaches 極 1650 (${best.final})`);
      H.assert(best.medal === 3 && best.recMedal === 4 && best.rec === best.final, `record + 極 medal stored (${best.medal}, ${best.recMedal}, ${best.rec})`);
      H.assert(best.time <= 120, `a run takes <= 2 min (${best.time.toFixed(1)} s)`);
      H.assert(best.lines.length >= 3, 'result panel lines');
      const bad = await run(SLOPPY, 'sloppy');
      H.assert(bad.ended && bad.final < 900, `sloppy run stays under 銀 900 (${bad.final})`);
      H.assert(bad.time <= 120, `even a slow run ends within 2 min (${bad.time.toFixed(1)} s)`);
      H.assert(bad.rec === best.final, 'the best record is kept');
      const left = await t.eval(() => { const W = window.__tm, g = W.g; g.modes.start('challenge'); W.step(10); return { targets: W.tame.targets.length, course: W.tame.course }; });
      H.assert(left.targets === 0 && !left.course, `leaving clears targets and course (${JSON.stringify(left)})`);
      const errs = await t.errors();
      H.assert(errs.length === 0, `no errors (${errs.slice(0, 3).join(' | ')})`);
    }
  } finally {
    await t.close();
  }
});
