// Rival mage test: ladder entries spawn, the rival casts at the player through the real spell code, wards an incoming
// projectile, beats a passive opponent, honours passive, screenshots of three rivals.
// Usage: node tests/rival.cjs [only=ladder|cast|ward|win|limbs|shots]
const H = require('./lib/harness.cjs');
const ONLY = (process.argv.find((a) => a.startsWith('only=')) || '').slice(5);
const want = (k) => !ONLY || ONLY === k;

H.run('rival', async () => {
  const t = await H.start({ query: 'test&mode=sandbox', width: 960, height: 540 });
  try {
    await t.step(30);
    const reg = await t.eval(async () => {
      const g = window.__game.game;
      if (!g.actors.types.has('rival')) { const m = await import('/src/actors/registerBosses.js'); m.default(g.actors); }
      const G = window.__game, T = G.THREE;
      window.R = {
        base: new T.Vector3(g.player.position.x, 0, g.player.position.z),
        at(dx, dz) { const p = new T.Vector3(this.base.x + dx, 0, this.base.z + dz); p.y = g.terrain.heightAt(p.x, p.z); return p; },
        clear() { g.actors.clear(); g.projectiles?.clear?.(); g.spells?.clear?.(); g.pieces?.clearAll?.(); },
        casts: [], wards: 0, parries: 0,
      };
      g.events.on('spell:cast', (e) => { if (e.owner && e.owner.type === 'rival') R.casts.push(e.spellId); });
      g.events.on('ward:block', (e) => { if (e.owner && e.owner.type === 'rival') R.wards++; });
      g.events.on('ward:parry', (e) => { if (e.owner && e.owner.type === 'rival') R.parries++; });
      return { types: [...g.actors.types.keys()], avatars: !!g.avatars?.create, spells: g.spells?.list?.length || 0 };
    });
    console.log('registered', JSON.stringify(reg));
    H.assert(reg.types.includes('rival'), 'rival type registered');
    const errs = async (where) => { const e = await t.errors(); if (e.length) console.log('errors', where, e.slice(0, 6)); H.assert(e.length === 0, `no runtime errors (${where})`); };

    if (want('ladder')) {
      const lad = await t.eval(async () => {
        const g = window.__game.game, m = await import('/src/actors/rivals.js'), out = [];
        for (let i = 0; i < m.RIVALS.length; i++) {
          R.clear();
          const e = m.RIVALS[i];
          const a = g.actors.spawn('rival', R.at(0, -15), { team: 'rival', rivalId: e.id, difficulty: e.difficulty, name: e.name });
          window.__game.step(20);
          out.push({ id: e.id, ok: !!a && a.alive, name: a?.name, hp: a?.maxHp, loadout: a?.loadout?.length, want: e.loadout.length, caster: !!a?.caster });
        }
        R.clear();
        return { out, modesLadder: g.modes?.rivals?.length, modesFirst: g.modes?.rivals?.[0]?.loadout ? 'rivals.js' : 'fallback' };
      });
      for (const r of lad.out) console.log('ladder', JSON.stringify(r));
      console.log('modes ladder', lad.modesLadder, lad.modesFirst);
      H.assert(lad.out.length === 8 && lad.out.every((r) => r.ok && r.caster && r.loadout === r.want), 'all 8 ladder rivals spawn with a full loadout');
      await errs('ladder');
    }

    if (want('cast')) {
      const r = await t.eval(() => {
        const g = window.__game.game, p = g.player;
        R.clear(); R.casts.length = 0;
        p.invulnerable = false; p.maxHp = p.hp = 100000;
        const a = window.RV = g.actors.spawn('rival', R.at(0, -16), { team: 'rival', rivalId: 'r8', difficulty: 1 });
        let dmg = 0; const off = g.events.on('damage', (e) => { if (e.target === p && e.source === a) dmg += e.amount; });
        window.__game.step(72 * 9);
        off();
        return { casts: R.casts.slice(), dmg, alive: a.alive, mana: a.mana, dist: a.position.distanceTo(p.position) };
      });
      const kinds = [...new Set(r.casts)];
      console.log('cast', r.casts.length, 'casts, kinds', kinds.join(','), 'damage to player', r.dmg.toFixed(0), 'dist', r.dist.toFixed(1));
      H.assert(r.casts.length >= 4, 'rival cast several spells');
      H.assert(kinds.length >= 3, 'rival used several different spells');
      H.assert(r.dmg > 0, 'rival damaged the player');
      // passive: no casts
      const pas = await t.eval(() => {
        const g = window.__game.game; R.casts.length = 0;
        RV.setPassive(true); window.__game.step(72 * 4);
        const n = R.casts.filter((x) => x !== 'ward').length; RV.setPassive(false); return n;
      });
      console.log('passive casts', pas);
      H.assert(pas === 0, 'passive rival does not attack');
      await errs('cast');
    }

    if (want('ward')) {
      const w = await t.eval(() => {
        const g = window.__game.game, p = g.player, T = window.__game.THREE;
        let tries = 0, warded = 0, hits = 0;
        for (let k = 0; k < 6; k++) {
          R.clear(); R.wards = 0; R.parries = 0;
          const a = g.actors.spawn('rival', R.at(0, -14), { team: 'rival', rivalId: 'r4', difficulty: 1 });
          a.nextCast = 1e9;                            // only defend
          window.__game.step(30);
          const from = p.position.clone(); from.y += 1.4;
          const dir = new T.Vector3().subVectors(a.center, from).normalize();
          const hp0 = a.hp;
          g.projectiles.spawn('fireball', from.clone().addScaledVector(dir, 1), dir.multiplyScalar(22), p, { power: 1 });
          tries++;
          let raised = false;
          for (let i = 0; i < 72; i++) { window.__game.step(1); if (g.spells.wards.some((x) => x.owner === a)) raised = true; }
          if (R.wards + R.parries > 0 || (raised && a.hp >= hp0 - 1)) warded++;
          if (a.hp < hp0 - 1) hits++;
        }
        return { tries, warded, hits };
      });
      console.log('ward', JSON.stringify(w));
      H.assert(w.warded >= 2, 'rival raised a ward against incoming projectiles');
      await errs('ward');
    }

    if (want('win')) {
      const r = await t.eval(() => {
        const g = window.__game.game;
        R.clear();
        const a = g.actors.spawn('rival', R.at(-8, -18), { team: 'rival', rivalId: 'r7', difficulty: 0.9 });
        const b = g.actors.spawn('rival', R.at(8, -18), { team: 'player', rivalId: 'r1', difficulty: 0.1 });
        b.setPassive(true); b.think = function () { this.stop(); };
        let t = 0;
        while (b.alive && t < 72 * 50) { window.__game.step(36); t += 36; }
        return { won: !b.alive, aAlive: a.alive, secs: t / 72, bHp: b.hp };
      });
      console.log('win vs passive', JSON.stringify(r));
      H.assert(r.won && r.aAlive, 'rival beat a passive opponent');
      // win taunt: Player._die emits {target, source, type} (no victim alias)
      const tw = await t.eval(() => {
        const g = window.__game.game; R.clear();
        const a = g.actors.spawn('rival', R.at(-8, -18), { team: 'rival', rivalId: 'r7', difficulty: 0.5 });
        window.__game.step(2);
        const fake = { kind: 'player', team: 'player', alive: true };
        a.target = fake; a.lastSay = -99;
        const said = []; const ft = g.vfx?.floatText; if (g.vfx) g.vfx.floatText = (p, txt) => { said.push(txt); };
        const win = a.entry?.taunts?.win || [];
        g.events.emit('kill', { target: fake, source: a, type: 'magic' });
        if (g.vfx) g.vfx.floatText = ft;
        a.target = null;
        return { said, hasWin: win.length > 0, matched: said.some((s) => win.includes(s)) };
      });
      console.log('win taunt', JSON.stringify(tw));
      if (tw.hasWin) H.assert(tw.matched, 'rival says its win line when the player dies (target-only kill payload)');
      await t.step(200);
      await errs('win');
    }

    if (want('limbs')) {
      // stand-in (no avatar) rival: the chunk limb names 'armR'/'armL' map to the avatar arm parts; shock stun immunity
      const r = await t.eval(() => {
        const g = window.__game.game, av = g.avatars, cr = av && av.create;
        R.clear();
        if (av) av.create = () => null;
        let a;
        try { a = g.actors.spawn('rival', R.at(0, -12), { team: 'rival', rivalId: 'r1', difficulty: 0.5 }); } finally { if (av) av.create = cr; }
        window.__game.step(5);
        const ph = !a.avatar && a.placeholder.length > 0;
        a.onLimbLost('armR');
        const right = a.armLost('right'), left = a.armLost('left');
        a.status.shock = 0.6; window.__game.step(60);            // stunned, then 1.5 s immune
        const stunEnded = !a.stunned;
        a.status.shock = 0.6; window.__game.step(2);
        const immune = !a.stunned;
        R.clear();
        return { ph, right, left, stunEnded, immune };
      });
      console.log('rival limbs/stun', JSON.stringify(r));
      H.assert(r.right && !r.left, 'stand-in rival: severed armR counts as the right arm');
      H.assert(r.stunEnded && r.immune, 'rival gets a short stun immunity after a shock stun');
      await errs('limbs');
    }

    if (want('shots')) {
      await t.eval(() => {
        const g = window.__game.game, G = window.__game;
        R.clear(); g.player.invulnerable = true;
        const ids = ['r2', 'r5', 'r7'];
        window.SH = ids.map((id, i) => g.actors.spawn('rival', R.at(-2.2 + i * 2.2, -5), { team: 'rival', rivalId: id, difficulty: 0.6 }));
        for (const a of SH) { a.setPassive(true); a.yaw = a.faceYaw = 0; }
        const p = R.at(0, 0); G.teleport(p.x, p.y, p.z, 0); G.look(0, -0.05);
      });
      await t.step(30);
      await t.eval(() => { const [a, b, c] = SH; a.setPassive(false); a._start('right', 'fireball', {}); b.setPassive(false); b._start('right', 'lightning', {}); c.setPassive(false); c._start('right', 'rift', {}); for (const x of SH) x.nextCast = 1e9; });
      await t.step(30);
      await t.shot('rival-trio');
      await errs('shots');
    }
  } finally { await t.close(); }
});
