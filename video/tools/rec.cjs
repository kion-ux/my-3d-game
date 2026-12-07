// Records gameplay frames (deterministic stepping, one render per captured frame) -> frames/<scene>/NNNN.jpg
process.env.SHOTS_DIR = __dirname + '/shots';
const H = require(require('path').join(__dirname, '../../vr/tests/lib/harness.cjs'));
const fs = require('fs'), path = require('path');
const ONLY = (process.env.ONLY || '').split(',').filter(Boolean);
const PREVIEW = !!process.env.PREVIEW;          // a few frames per scene only
const FPS = 30, SUB = 2;                        // each video frame = 2 sim steps of 1/60 s (real time)
const W = +process.env.W || 1280, HH = +process.env.H || 720;

const SCENES = [
  { name: 'village', frames: 100 },
  { name: 'rival', frames: 170 },
  { name: 'fireball', frames: 120 },
  { name: 'rift', frames: 105 },
  { name: 'meteor', frames: 165 },
];

(async () => {
  const t = await H.start({ query: 'test&mode=sandbox&quality=high', echo: false, width: W, height: HH });
  try {
    await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      if (!g.actors.types.has('rival')) { const m = await import('/src/actors/registerBosses.js'); m.default(g.actors); }
      g.player.infiniteMana = true; g.player.invulnerable = true;
      const R = window.__rec = {};
      R.render0 = g.render.bind(g); g.render = () => {};
      R.yawTo = (px, pz, x, z) => Math.atan2(-(x - px), -(z - pz));
      R.stand = (x, z, yaw, pitch = -0.04) => { g.rig.dolly.rotation.y = 0; g.rig.dolly.updateMatrixWorld(true); G.teleport(x, g.terrain.heightAt(x, z) + 0.1, z); G.look(yaw, pitch); };
      R.equip = (side, id) => g.spells.localCaster.setSpell(side, id);
      R.reset = () => { g.spells.clear(); g.projectiles.clear(); G.mouse(0, false); G.mouse(2, false); };
      R.ease = (a, b, k) => a + (b - a) * (k * k * (3 - 2 * k));
      R.capture = () => { R.render0(); return g.renderer.domElement.toDataURL('image/jpeg', 0.93); };
      const S = R.scenes = {};
      // 1 village: slow pan across the village square
      S.village = {
        setup() { R.equip('right', 'fireball'); R.equip('left', 'ward'); R.stand(3.5, 9.5, 1.1, -0.03); },
        frame(i, n) { G.look(R.ease(1.1, -0.9, i / n), -0.03 + 0.03 * Math.sin(i / n * Math.PI)); },
      };
      // 2 fireball: charge, throw at a house
      S.fireball = {
        setup() { R.reset(); R.equip('right', 'fireball'); this.y = R.yawTo(1, -10.5, 3.6, -20); R.stand(1, -10.5, this.y, 0.04); },
        frame(i) {
          if (i === 4) G.mouse(0, true);
          if (i === 30) G.mouse(0, false);
          if (i > 30) G.look(this.y, 0.04 + 0.04 * Math.min(1, (i - 30) / 30));
        },
      };
      // 3 rift blade: a diagonal cut through a house
      S.rift = {
        setup() { R.reset(); R.equip('right', 'rift'); this.y = R.yawTo(7, -10.5, 12.7, -16.9); R.stand(7, -10.5, this.y, 0.04); },
        frame(i) {
          if (i === 6) G.mouse(0, true);
          if (i >= 10 && i < 16) G.swing(-10, 4);
          if (i === 16) G.mouse(0, false);
          if (i === 50) G.mouse(0, true);
          if (i >= 54 && i < 60) G.swing(10, 5);
          if (i === 60) G.mouse(0, false);
        },
      };
      // 4 meteor on the watchtower
      S.meteor = {
        setup() { R.reset(); R.equip('right', 'meteor'); g.player.ult = 1; this.y = 0.76; R.stand(-3, -9, this.y, -0.06); },
        frame(i) {
          if (i === 8) G.mouse(0, true);
          if (i === 16) G.mouse(0, false);
          if (i > 16) G.look(this.y, R.ease(-0.06, 0.12, Math.min(1, (i - 16) / 50)) - (i > 80 ? R.ease(0, 0.16, Math.min(1, (i - 80) / 25)) : 0));
        },
      };
      // 5 rival mage: a duel, then cut apart by rift blades
      S.rival = {
        setup() {
          R.reset(); R.equip('right', 'rift'); R.equip('left', 'ward');
          const px = -6.2, pz = 4.3, x = -3.5, z = 2; this.y = R.yawTo(px, pz, x, z); R.stand(px, pz, this.y, -0.08);
          this.a = g.actors.spawn('rival', new T.Vector3(x, g.terrain.heightAt(x, z), z), { team: 'rival', rivalId: 'r1', difficulty: 1, yaw: R.yawTo(x, z, px, pz) });
          this.a?.setPassive?.(true); if (this.a) this.a.hp = this.a.maxHp = 5000;
        },
        frame(i) {
          // rift blade swings, spread over video frames: press, swing, release
          for (const [c, dx, dy] of [[40, -16, 14], [80, 18, 12], [118, -24, 2]]) {
            if (i === c) G.mouse(0, true);
            if (i > c && i <= c + 3) G.swing(dx, dy);
            if (i === c + 4) G.mouse(0, false);
          }
          // as the blade reaches the rival: the matching cut (same calls as tests/dismember.cjs)
          const r = this.a, bl = g.spells.effects.list.filter((e) => e.constructor.name === 'RiftBlade').pop();
          const bn = bl && bl.n ? bl.n.clone().normalize() : new T.Vector3(0.3, 1, 0).normalize();
          if (r && (i === 47 || i === 87)) (window.__dbg ||= []).push({ i, alive: r.alive, hp: r.hp, av: !!r.avatar, parts: r.avatar?.PARTS?.slice?.(0, 30), yielded: r.yielded, state: r.state, inv: r.invulnerable, disposed: r.disposed });
          if (r && i === 47 && r.alive && r.avatar) {
            const av = r.avatar, names = av.PARTS, s1 = new T.Sphere(), s2 = new T.Sphere();
            const part = names.find((n) => /arm/i.test(n) && !/fore/i.test(n) && /(^|[^a-z])(l|left)|_l$|L$/i.test(n)) || names.find((n) => /arm/i.test(n));
            const child = names.find((n) => /forearm/i.test(n) && n.slice(-1) === part.slice(-1)) || names.find((n) => /forearm/i.test(n));
            if (av.partBounds(part, s1)) {
              const n = (child && av.partBounds(child, s2) ? s2.center.clone().sub(s1.center) : new T.Vector3(0, -1, 0)).normalize();
              r.onCut(new T.Plane().setFromNormalAndCoplanarPoint(n, s1.center), g.player, { center: s1.center.clone(), radius: 0.15 });
            }
          }
          if (r && i === 87 && r.alive) {
            r.hp = 36; r.damage(r.hp + 1, 'cut', g.player, r.center.clone());
            r.onCut(new T.Plane().setFromNormalAndCoplanarPoint(bn.clone().add(new T.Vector3(0.5, 0, 0.15)).normalize(), r.center.clone().setY(r.center.y + 0.1)), g.player, { center: r.center.clone(), radius: 1.2 });
            this.c = r.center.clone();
          }
          if (r && i === 88) window.__dbg.push({ after: true, alive: r.alive, sever: g.sever.stats() });
          if (i === 125 && this.c) g.sever.cutAt(new T.Plane().setFromNormalAndCoplanarPoint(bn, this.c.clone().setY(this.c.y - 0.5)), this.c, 1.6, { owner: g.player });
          // keep the rival in view (aim at its chest)
          const a = this.a, p = g.player.position;
          if (a && (a.alive || !this.c)) { const ty = R.yawTo(p.x, p.z, a.position.x, a.position.z); this.y += (ty - this.y) * 0.15; }
          G.look(this.y, -0.08);
        },
      };
    });
    await t.step(20, 1 / 60);
    for (const sc of SCENES) {
      if (ONLY.length && !ONLY.includes(sc.name)) continue;
      const dir = path.join(__dirname, 'frames', sc.name); fs.mkdirSync(dir, { recursive: true });
      await t.eval((n) => { window.__rec.scenes[n].setup(); }, sc.name);
      await t.step(30, 1 / 60);                       // settle (avatars load, camera eases)
      if (sc.name === 'rival') { await t.eval(async () => { const a = window.__rec.scenes.rival.a; if (a?.avatar?.ready) await a.avatar.ready; }); await t.step(20, 1 / 60); }
      const pick = PREVIEW ? (process.env.PICK ? JSON.parse(process.env.PICK) : [0, Math.floor(sc.frames / 3), Math.floor(sc.frames * 2 / 3), sc.frames - 1]) : null;
      const t0 = Date.now();
      for (let i = 0; i < sc.frames; i++) {
        const want = !pick || pick.includes(i);
        const url = await t.eval(([name, i, N, sub, want]) => {
          const R = window.__rec, G = window.__game;
          R.scenes[name].frame(i, N);
          G.step(sub, 1 / 60);
          return want ? R.capture() : null;
        }, [sc.name, i, sc.frames, SUB, want]);
        if (url) fs.writeFileSync(path.join(dir, String(i).padStart(4, '0') + '.jpg'), Buffer.from(url.split(',')[1], 'base64'));
      }
      console.log(JSON.stringify(await t.eval(() => window.__dbg || null)));
      console.log(sc.name, 'done', ((Date.now() - t0) / 1000).toFixed(0) + 's', 'errors', JSON.stringify((await t.errors()).slice(-3)));
    }
  } finally { await t.close(); await H.stopServer(); }
})();
