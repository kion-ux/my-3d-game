// Weapon grip archetypes in the running game (src/arsenal/lib/grips.js): one probe weapon per archetype, defined by
// this test and registered at runtime, driven by scripted "VR" hands (fake XR as in tests/arsenal.cjs) and by the
// desktop mouse:
//   edgeCut: the same horizontal swing through a wooden post with the edge leading (cut, blade:cut q >= 0.85) and
//            with the flat leading (no cut, blade:wedge, post intact); desktop swing = assist q 0.9
//   grip2:   the other hand grips the shaft (grip consumed: no telekinesis grab), leverage, blade direction from the
//            two hands, two-hand swing deals more than the one-hand (capped) swing
//   paired:  the off-hand model is shown, mirrored swings of both hands -> onMirror + hits from both hands; desktop
//            LMB + RMB together = mirror
//   stick:   a thrust into a block sticks (stays while held, drawn at the binding), pull-out releases it; a thrust
//            into a standing enemy pins it, drags it a little, and pulling out unpins it
// Run: timeout 900 nice -n 10 node tests/weapon-archetypes.cjs [--only edge,grip2,paired,stick] [--shots]
const path = require('node:path');
const SHOTDIR = process.env.WA_SHOTS || '/tmp/claude-0/s/896674506612/scratchpad/p1/work/wlib/shots';
if (!process.env.SHOTS_DIR) process.env.SHOTS_DIR = SHOTDIR;
const H = require('./lib/harness.cjs');

const args = process.argv.slice(2);
const oi = args.indexOf('--only');
const ONLY = oi >= 0 ? new Set(args[oi + 1].split(',')) : null;
const SHOTS = args.includes('--shots') || !!process.env.WA_SHOTS;
const want = (k) => !ONLY || ONLY.has(k);
const DT = 1 / 60;

H.run('weapon-archetypes', async () => {
  const t = await H.start({ query: 'test&mode=sandbox', echo: false });
  const shot = async (name) => { if (!SHOTS) return; await t.eval(() => window.__wa.render()); const p = await t.shot(`wa-${name}`); console.log('shot', path.basename(p)); };
  try {
    await t.step(30);
    // ------------------------------------------------------------------------------------------ page helpers
    await t.eval(async ([DT]) => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig;
      const L = await import('/src/arsenal/lib/index.js');
      const W = window.__wa = { G, g, T, L, dt: DT, fakeXR: false, inRig: false, scripts: { left: null, right: null }, st: 0, ev: [], dmg: [], log: {} };
      // fake XR (same as tests/arsenal.cjs): isXR true for gameplay, false inside rig.update (flat input keeps running)
      Object.defineProperty(rig, 'isXR', { configurable: true, get() { return W.fakeXR && !W.inRig; } });
      const ru = rig.update.bind(rig);
      rig.update = (dt, f) => { W.inRig = true; try { ru(dt, f); } finally { W.inRig = false; } };
      const uf = rig._updateFlat.bind(rig);
      const _o = new T.Vector3(), _d = new T.Vector3(), _m = new T.Matrix4(), _q = new T.Quaternion(), _up = new T.Vector3(0, 1, 0), _r = new T.Quaternion(), _z = new T.Vector3(0, 0, 1);
      rig._updateFlat = (dt) => {
        W.st += dt;
        for (const side of ['left', 'right']) {
          const s = W.scripts[side]; if (!s) continue;
          const k = s(W.st, W);
          rig.flat.mouse[side === 'right' ? 0 : 2] = !!k.trig;
          if (k.grip) rig.flat.keys.add(side === 'right' ? 'KeyE' : 'KeyQ'); else rig.flat.keys.delete(side === 'right' ? 'KeyE' : 'KeyQ');
          W['_k' + side] = k;
        }
        uf(dt);
        _q.setFromAxisAngle(_up, rig.flat.yaw);
        for (const side of ['left', 'right']) {
          const s = W.scripts[side]; if (!s) continue;
          const k = W['_k' + side], h = rig.hands[side];
          _o.fromArray(k.p).applyQuaternion(_q).add(rig.head);
          h.pos.copy(_o); h.aimPos.copy(_o);
          _d.fromArray(k.d).applyQuaternion(_q).normalize();
          h.aimDir.copy(_d);
          _m.lookAt(_o, _d.clone().add(_o), _up);
          h.quat.setFromRotationMatrix(_m);
          if (k.roll) h.quat.multiply(_r.setFromAxisAngle(_z, k.roll));
          h.aimQuat.copy(h.quat);
        }
      };
      g.events.on('blade:cut', (e) => W.ev.push({ n: 'cut', kind: e.kind, q: e.q, edge: e.edge, steady: e.steady, piece: !!e.piece, speed: e.speed, side: e.side }));
      g.events.on('blade:wedge', (e) => W.ev.push({ n: 'wedge', kind: e.kind, q: e.q, edge: e.edge }));
      g.events.on('damage', (e) => { if (e.source === g.player && e.target !== g.player) W.dmg.push(e.amount || 0); });
      W.step = (n) => G.step(Math.max(1, n), DT, false);
      W.secs = (s) => W.step(Math.round(s / DT));
      W.render = () => G.step(1, DT, true);
      W.home = g.player.position.clone();
      W.head = () => rig.head.clone();
      W.reset = () => {
        const p = g.player;
        if (!p.alive) p.respawn?.();
        G.teleport(W.home.x, g.terrain.heightAt(W.home.x, W.home.z) + 0.1, W.home.z, 0);
        G.look(0, -0.15);
        p.hp = p.maxHp; p.mana = p.maxMana;
        for (const s of ['left', 'right']) g.spells.localCaster.cooldowns[s] = 0;
        W.ev.length = 0; W.dmg.length = 0;
        W.step(2);
      };
      // world point in the player's head-yaw frame (x right, y up, -z forward), y relative to the head
      W.at = (x, y, z) => new T.Vector3(x, y, z).applyAxisAngle(_up, rig.flat.yaw).add(rig.head);
      W.clearNear = (c, r) => { const del = []; g.pieces.forEachInSphere(c, r, (p) => del.push(p)); for (const p of del) g.pieces.remove(p); };
      W.countNear = (c, r) => { let n = 0; g.pieces.forEachInSphere(c, r, (p) => { if (p.alive) n++; }); return n; };
      W.post = (c, sx = 0.14, sy = 1.7, sz = 0.14, material = 'wood') => {
        W.clearNear(c, 1.2);
        const gy = g.terrain.heightAt(c.x, c.z);
        const pos = new T.Vector3(c.x, sy > 1 ? gy + sy / 2 : c.y, c.z);
        return g.pieces.spawnBox({ size: new T.Vector3(sx, sy, sz), pos, material, static: true });
      };
      W.actor = (type, c) => {
        const a = g.actors.spawn(type, new T.Vector3(c.x, g.terrain.heightAt(c.x, c.z), c.z), { team: 'enemy', instant: true });
        if (a) a.aiPaused = true;
        return a;
      };
      W.kill = (a) => { if (!a) return; const i = g.actors.list.indexOf(a); if (i >= 0) { try { a.dispose(); } catch (e) { /* */ } g.actors.list.splice(i, 1); } };
      W.equip = (side, id) => { g.spells.localCaster.setSpell(side, id); W.step(3); };
      W.ctx = (side) => g.spells.localCaster.ctx[side];
      // ------------------------------------------------------------------ probe weapons (one per archetype)
      const blade = (len, w, grip = 0.2) => L.makeModel((b) => { b.color('#3a3038').grip({ length: grip }); b.color('#d8e0ea').shine(0.9).blade({ length: len, width: w, edge: '#ffffff', edgeGlow: 0.4 }); });
      const base = { kind: 'weapon', category: 'blade', cost: 0, cooldown: 0, rarity: 1, description: '', color: '#c8d8ff', glyph: '試' };
      W.log = { q: [], mirror: [], pairHits: [], rel: [], stick: [] };
      g.spells.register({ ...base, id: 'wa_probe_edge', name: '試験刀（刃筋）',
        ...L.melee({ base: 0.1, reach: 0.9, damage: 10, cut: { speed: 3, radius: 0.5, lockout: 0.3 }, edge: { onQuality(ctx, q) { W.log.q.push(q); } } }),
        model: blade(0.9, 0.035) });
      g.spells.register({ ...base, id: 'wa_probe_grip2', name: '試験大太刀（両手）', twoHanded: true,
        ...L.melee({ base: 0.1, reach: 1.2, damage: 10, kDiv: 3, kMax: 2, perTarget: 0.6, pieceDv: 0, grip2: { shaft: [0.12, -0.45], spacing: 0.45 } }),
        model: blade(1.2, 0.04, 0.5) });
      g.spells.register({ ...base, id: 'wa_probe_pair', name: '試験二刀', twoHanded: true,
        ...L.paired({ base: 0.1, reach: 0.65, damage: 8, pieceDv: 0, perTarget: 0.3,
          paired: { onMirror(ctx, score) { W.log.mirror.push(score); } },
          onHit(ctx) { W.log.pairHits.push(ctx.side); } }),
        model: blade(0.65, 0.03) });
      g.spells.register({ ...base, id: 'wa_probe_stick', name: '試験短剣（刺突）', category: 'dagger',
        ...L.melee({ base: 0.1, reach: 0.4, damage: 12, pieceDv: 0, thrust: { speed: 2, damageMul: 1 }, wound: 'stab', sharp: 0.6,
          stick: { on: 'thrust', maxTime: 3, onStick(ctx, s) { W.log.stick.push(s.kind); }, onRelease(ctx, s, r) { W.log.rel.push(r); } } }),
        model: blade(0.4, 0.03, 0.14) });
    }, [DT]);

    const arch = await t.eval(() => ['wa_probe_edge', 'wa_probe_grip2', 'wa_probe_pair', 'wa_probe_stick'].map((id) => window.__wa.g.spells.get(id)?.arch));
    console.log('arch', arch.join(' '));
    H.assert(arch.join() === 'melee,grip2,paired,stick', `def.arch stamps (${arch})`);

    // ------------------------------------------------------------------------------------------ edgeCut
    if (want('edge')) {
      const swing = (roll) => t.eval(([roll]) => {
        const W = window.__wa;
        W.reset();
        const c = W.at(0, 0, -1.35);
        W.post(c);
        W.equip('right', 'wa_probe_edge');
        W.fakeXR = true; W.st = 0; W.log.q.length = 0; W.ev.length = 0;
        const n0 = W.countNear(c, 1.2);
        // horizontal arc right -> left (as tests/arsenal.cjs 'swing'), blade rolled by `roll` about its axis
        const arc = (tt, t0, dur) => {
          const k = Math.min(1, Math.max(0, (tt - t0) / dur)), a = 0.9 - 1.8 * k;
          return { p: [Math.sin(a) * 0.6, -0.3, -0.15 - Math.cos(a) * 0.45], d: [Math.sin(a) * 0.7, -0.05, -Math.cos(a)], roll };
        };
        W.scripts.right = (tt) => (tt < 0.4 ? arc(0, 0, 1) : arc(tt, 0.4, 0.22));
        W.secs(1.0);
        W.scripts.right = null; W.fakeXR = false;
        W.secs(0.6);
        const n1 = W.countNear(c, 1.6);
        return { n0, n1, ev: W.ev.slice(), qmax: Math.max(0, ...W.log.q), qmin: Math.min(1, ...W.log.q), nq: W.log.q.length };
      }, [roll]);
      const good = await swing(Math.PI / 2);
      console.log('edge leading', JSON.stringify({ n0: good.n0, n1: good.n1, ev: good.ev.slice(0, 3), qmax: good.qmax }));
      await shot('edge-good');
      const bad = await swing(0);
      console.log('flat leading', JSON.stringify({ n0: bad.n0, n1: bad.n1, ev: bad.ev.slice(0, 3), qmin: bad.qmin, nq: bad.nq }));
      await shot('edge-bad');
      const gc = good.ev.find((e) => e.n === 'cut' && e.kind === 'piece');
      H.assert(gc && gc.q >= 0.85, `edge-leading swing cuts with q >= 0.85 (${gc && gc.q})`);
      H.assert(good.n1 >= good.n0 + 1, `the post is cut in two (${good.n0} -> ${good.n1})`);
      H.assert(!bad.ev.some((e) => e.n === 'cut'), 'flat-leading swing does not cut');
      H.assert(bad.ev.some((e) => e.n === 'wedge' && e.q < 0.3), 'flat-leading swing reports a wedge with q < 0.3');
      H.assert(bad.n1 === bad.n0, `the post stays whole (${bad.n0} -> ${bad.n1})`);
      // desktop: animated swing = assist q 0.9
      const desk = await t.eval(() => {
        const W = window.__wa, G = W.G;
        W.reset();
        W.equip('right', 'wa_probe_edge');
        W.log.q.length = 0;
        const c = W.at(0, 0, -1.0); W.post(c, 0.6, 1.7, 0.14);
        for (let i = 0; i < 40; i++) { G.mouse(0, i < 3); W.step(1); }
        G.mouse(0, false); W.secs(0.3);
        return { q: W.log.q.slice(0, 4), cuts: W.ev.filter((e) => e.n === 'cut').length };
      });
      console.log('desktop', JSON.stringify(desk));
      H.assert(desk.q.length > 0 && desk.q.every((q) => Math.abs(q - 0.9) < 1e-6), `desktop swing uses the 0.9 assist (${desk.q})`);
    }

    // ------------------------------------------------------------------------------------------ grip2
    if (want('grip2')) {
      const r = await t.eval(() => {
        const W = window.__wa, g = W.g, L = W.L, T = W.T;
        W.reset();
        W.equip('right', 'wa_probe_grip2');
        W.fakeXR = true; W.st = 0;
        const d = [0, 0.35, -1], dn = new T.Vector3(...d).normalize();
        const pR = [0.12, -0.35, -0.3];
        const onShaft = (p, dd, s) => [p[0] + dd.x * s, p[1] + dd.y * s, p[2] + dd.z * s];
        W.scripts.right = () => ({ p: pR, d });
        W.scripts.left = (tt) => ({ p: onShaft(pR, dn, 0.3), d, grip: tt > 0.1 });
        W.secs(0.5);
        const ctx = W.ctx('right'), g2 = ctx.state.g2;
        const tk = g.telekinesis.holdOf ? g.telekinesis.holdOf(g.rig.hands.left) : null;
        const bd = L.gripDir(ctx, 0, 0, -1, new T.Vector3());
        const hands = g.rig.hands.left.pos.clone().sub(g.rig.hands.right.pos).normalize();
        const out = { on: g2?.on, s: g2?.s, lever: g2?.lever, tk: !!tk, angHands: bd.angleTo(hands) * 57.3, claims: !!g.spells.get('wa_probe_grip2').claimsGrip(ctx) };
        W.render();
        return out;
      });
      console.log('grip2 hold', JSON.stringify(r));
      await shot('grip2-hold');
      H.assert(r.on === true, 'the other hand grips the shaft');
      H.assert(Math.abs(r.s + 0.3) < 0.03, `slide coordinate ~ -0.3 (${r.s})`);
      H.assert(r.lever > 1.1 && r.lever < 1.3, `leverage from the hand spacing (${r.lever})`);
      H.assert(!r.tk, 'the grip press did not start a telekinesis grab');
      H.assert(r.claims, 'def.claimsGrip while the shaft is held');
      H.assert(r.angHands < 12, `blade follows the two hands (${r.angHands.toFixed(1)} deg)`);
      // two-hand vs one-hand swing at a dummy
      const swing = (two) => t.eval(([two]) => {
        const W = window.__wa, T = W.T;
        W.reset();
        const dmy = W.actor('dummy', W.at(0, 0, -1.6));
        W.equip('right', 'wa_probe_grip2');
        W.fakeXR = true; W.st = 0; W.dmg.length = 0;
        const arc = (tt, t0, dur) => {
          const k = Math.min(1, Math.max(0, (tt - t0) / dur)), a = 0.9 - 1.8 * k;
          return { p: [Math.sin(a) * 0.45, -0.35, -0.2 - Math.cos(a) * 0.3], d: [Math.sin(a) * 0.7, -0.05, -Math.cos(a)] };
        };
        const R = (tt) => (tt < 0.4 ? arc(0, 0, 1) : arc(tt, 0.4, 0.25));
        W.scripts.right = R;
        W.scripts.left = (tt) => {
          const k = R(tt), dn = new T.Vector3(...k.d).normalize();
          return two ? { p: [k.p[0] + dn.x * 0.3, k.p[1] + dn.y * 0.3, k.p[2] + dn.z * 0.3], d: k.d, grip: tt > 0.1 } : { p: [-0.25, -0.4, -0.2], d: [0, 0, -1] };
        };
        let onMax = 0;
        for (let i = 0; i < 70; i++) { W.step(1); if (W.ctx('right').state.g2?.on) onMax++; }
        W.scripts.right = W.scripts.left = null; W.fakeXR = false; W.secs(0.3);
        const dmg = W.dmg.reduce((a, b) => a + b, 0);
        W.kill(dmy);
        return { dmg, hits: W.dmg.length, onFrames: onMax };
      }, [two]);
      const two = await swing(true), one = await swing(false);
      console.log('grip2 swing two-hand', JSON.stringify(two), 'one-hand', JSON.stringify(one));
      H.assert(two.hits > 0 && one.hits > 0, 'both swings hit the dummy');
      H.assert(two.onFrames > 40, `the grip holds through the two-hand swing (${two.onFrames} frames)`);
      H.assert(two.dmg > one.dmg * 1.5, `two hands hit harder than one (${two.dmg.toFixed(1)} vs ${one.dmg.toFixed(1)})`);
      // one hand: the heavy blade droops below the aim
      const droop = await t.eval(() => {
        const W = window.__wa, L = W.L, T = W.T;
        W.reset(); W.equip('right', 'wa_probe_grip2');
        W.fakeXR = true; W.st = 0;
        W.scripts.right = () => ({ p: [0.12, -0.35, -0.3], d: [0, 0, -1] });
        W.secs(0.4);
        const ctx = W.ctx('right'), bd = L.gripDir(ctx, 0, 0, -1, new T.Vector3()), raw = W.g.rig.hands.right.aimDir.clone();
        W.render();
        const out = { droopDeg: (Math.asin(raw.y) - Math.asin(bd.y)) * 57.3 };
        W.scripts.right = null; W.fakeXR = false;
        return out;
      });
      console.log('grip2 one-hand droop', JSON.stringify(droop));
      await shot('grip2-onehand');
      H.assert(droop.droopDeg > 10 && droop.droopDeg < 20, `one-hand droop ~15 deg (${droop.droopDeg.toFixed(1)})`);
      await t.eval(() => { const W = window.__wa; W.scripts.left = W.scripts.right = null; W.fakeXR = false; W.G.press('KeyQ', false); W.secs(0.2); });
    }

    // ------------------------------------------------------------------------------------------ paired
    if (want('paired')) {
      const r = await t.eval(() => {
        const W = window.__wa, g = W.g;
        W.reset();
        const dmy = W.actor('dummy', W.at(0, 0, -1.25));
        W.equip('right', 'wa_probe_pair');
        const hv = g.spells.handView?.hands;
        const models = { right: !!hv?.right?.model, left: !!hv?.left?.model && hv.left.shownId === 'wa_probe_pair' };
        W.fakeXR = true; W.st = 0; W.log.mirror.length = 0; W.log.pairHits.length = 0;
        const arc = (sx) => (tt) => {
          const k = Math.min(1, Math.max(0, (tt - 0.4) / 0.22)), a = (0.9 - 1.8 * k) * sx;
          const kk = tt < 0.4 ? 0 : k, aa = tt < 0.4 ? 0.9 * sx : a;
          return { p: [Math.sin(aa) * 0.5, -0.3, -0.15 - Math.cos(aa) * 0.4], d: [Math.sin(aa) * 0.7, -0.05, -Math.cos(aa)], kk };
        };
        W.scripts.right = arc(1); W.scripts.left = arc(-1);
        W.secs(0.55); W.render();
        const mid = { mirror: W.log.mirror.slice() };
        W.secs(0.6);
        W.scripts.right = W.scripts.left = null; W.fakeXR = false; W.secs(0.3);
        const out = { models, mirror: W.log.mirror.slice(), hits: W.log.pairHits.slice(), mid };
        W.kill(dmy);
        return out;
      });
      console.log('paired', JSON.stringify(r));
      await shot('paired');
      H.assert(r.models.right && r.models.left, 'both hands show the paired model');
      H.assert(r.mirror.length >= 1 && r.mirror[0] >= 0.7, `mirrored swing detected (${r.mirror})`);
      H.assert(r.hits.includes('right') && r.hits.includes('left'), `both hands hit (${r.hits})`);
      const d = await t.eval(() => {
        const W = window.__wa, G = W.G;
        W.reset(); W.equip('right', 'wa_probe_pair');
        W.log.mirror.length = 0;
        G.mouse(0, true); G.mouse(2, true); W.step(3); G.mouse(0, false); G.mouse(2, false);
        const sub = W.ctx('right').state._pairSub;
        const anim = { main: !!W.ctx('right').state.anim?.on, other: !!sub?.state?.anim?.on };
        W.secs(0.5);
        G.mouse(2, true); W.step(3); G.mouse(2, false);
        const solo = { other: !!sub?.state?.anim?.on, main: !!W.ctx('right').state.anim?.on };
        W.secs(0.5);
        return { mirror: W.log.mirror.slice(), anim, solo };
      });
      console.log('paired desktop', JSON.stringify(d));
      H.assert(d.anim.main && d.anim.other, 'desktop LMB + RMB swing both blades');
      H.assert(d.mirror.length === 1 && d.mirror[0] === 1, `desktop LMB + RMB together = mirror (${d.mirror})`);
      H.assert(d.solo.other && !d.solo.main, 'desktop RMB alone swings the off-hand blade');
    }

    // ------------------------------------------------------------------------------------------ stick
    if (want('stick')) {
      const thrustInto = (what) => t.eval(([what]) => {
        const W = window.__wa, g = W.g, T = W.T, L = W.L;
        W.reset();
        W.equip('right', 'wa_probe_stick');
        let target = null;
        const c = W.at(0.15, -0.25, -1.0);
        if (what === 'piece') target = W.post(c, 0.45, 0.45, 0.45, 'wood');
        else { W.clearNear(W.at(0.15, 0, -1.2), 1); target = W.actor('golem', W.at(0.15, 0, -1.35)); }
        W.fakeXR = true; W.st = 0; W.log.rel.length = 0; W.log.stick.length = 0;
        const P0 = [0.15, -0.25, -0.15], P1 = [0.15, -0.25, -0.62];
        const lerp = (a, b, k) => [a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k];
        const phase = { pull: 99, drift: 99 };
        W.scripts.right = (tt) => {
          let p = tt < 0.3 ? P0 : lerp(P0, P1, Math.min(1, (tt - 0.3) / 0.12));
          if (tt > phase.drift) p = lerp(P1, [0.15, -0.25, -0.32], Math.min(1, (tt - phase.drift) / 0.6));   // slow carry back (0.5 m/s)
          if (tt > phase.pull) p = lerp(phase.pullFrom, [0.15, -0.25, 0.0], Math.min(1, (tt - phase.pull) / 0.1));
          return { p, d: [0, 0, -1], trig: tt > 0.05 };
        };
        W.secs(0.8);
        const ctx = W.ctx('right'), s = ctx.state.stuck;
        const after = { stuck: s ? s.kind : null, depth: s ? s.depth : 0, log: W.log.stick.slice(), pinned: what === 'body' ? !!target?.pinned : null };
        // drawn weapon stays at the binding while the hand drifts a little
        const gp = L.gripPose(ctx, new T.Vector3(), new T.Quaternion()).clone();
        const hp = g.rig.hands.right.pos.clone();
        W.render();
        const pos0 = target?.position?.clone?.();
        phase.drift = W.st;
        W.secs(0.7);
        const carried = what === 'body' && pos0 ? pos0.distanceTo(target.position) : 0;
        const still = { stuck: ctx.state.stuck ? ctx.state.stuck.kind : null, drawnAtBinding: gp.distanceTo(hp) };
        phase.pullFrom = [0.15, -0.25, -0.32]; phase.pull = W.st;
        W.secs(0.5);
        const rel = { stuck: ctx.state.stuck ? ctx.state.stuck.kind : null, reasons: W.log.rel.slice(), pinned: what === 'body' ? !!target?.pinned : null };
        W.scripts.right = null; W.fakeXR = false; W.secs(0.3);
        const alive = target?.alive;
        if (what === 'body') W.kill(target); else W.clearNear(c, 1);
        return { after, still, rel, carried, alive };
      }, [what]);
      const p = await thrustInto('piece');
      console.log('stick piece', JSON.stringify(p));
      H.assert(p.after.stuck === 'piece', `a thrust into a block sticks (${p.after.stuck})`);
      H.assert(p.still.stuck === 'piece', 'the blade stays in while the trigger is held');
      H.assert(p.rel.stuck === null && p.rel.reasons.includes('pull'), `pulling back fast tears it out (${p.rel.reasons})`);
      const b = await thrustInto('body');
      console.log('stick body', JSON.stringify(b));
      H.assert(b.after.stuck === 'body' && b.after.pinned, `a thrust into an enemy sticks and pins it (${b.after.stuck}, pinned ${b.after.pinned})`);
      H.assert(b.carried > 0.1, `the pinned enemy is dragged with the blade (${b.carried.toFixed(2)} m)`);
      H.assert(b.rel.stuck === null && b.rel.reasons.length >= 1, `pulled out (${b.rel.reasons})`);
      H.assert(b.rel.pinned === false, 'released enemy is no longer pinned');
      if (SHOTS) {
        await t.eval(() => {
          const W = window.__wa;
          W.reset(); W.equip('right', 'wa_probe_stick');
          const c = W.at(0.15, -0.25, -1.0); W.post(c, 0.45, 0.45, 0.45, 'wood');
          W.fakeXR = true; W.st = 0;
          W.scripts.right = (tt) => ({ p: tt < 0.3 ? [0.15, -0.25, -0.15] : [0.15, -0.25 + Math.min(1, (tt - 0.3) / 0.12) * 0, -0.15 - 0.47 * Math.min(1, (tt - 0.3) / 0.12)], d: [0, 0, -1], trig: tt > 0.05 });
          W.secs(0.6);
          W.scripts.right = (tt) => ({ p: [0.22, -0.2, -0.5], d: [0, 0, -1], trig: true });     // hand drifts: blade stays in
          W.secs(0.1);
          W.G.look(0.5, -0.3);
          W.render();
        });
        await shot('stick-piece');
        await t.eval(() => { const W = window.__wa; W.scripts.right = null; W.fakeXR = false; W.secs(0.3); });
      }
    }

    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ').slice(0, 600)}`);
  } finally { await t.close(); }
});
