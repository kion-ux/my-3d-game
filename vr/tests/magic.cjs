// MAGIC subsystem browser test: every core spell + fusions + ward parry + telekinesis API + remote replay +
// AI caster, screenshots (fireball charge, lightning bolt, rift blade, meteor rune circle, hands) and perf.
// Run: timeout 300 nice -n 10 node tests/magic.cjs
const H = require('./lib/harness.cjs');

H.run('magic', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(20);
    const path = require('node:path'), fs = require('node:fs');
    const shot = async (name) => {
      await t.eval(() => { const W = window.__mt; W.game.render = W.render0; window.__game.step(1); });
      fs.mkdirSync(H.SHOTS, { recursive: true });
      await t.page.screenshot({ path: path.join(H.SHOTS, `${name}.png`), timeout: 120000 });
      await t.eval(() => { const W = window.__mt; W.game.render = () => {}; });
    };
    // ---------------------------------------------------------------- setup helpers in the page
    await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.player.infiniteMana = true;
      const W = window.__mt = {
        casts: [], fizzles: [], dmgLog: [],
        // damage taken by a combatant since `from` (index into dmgLog), optionally of one type / excluding types
        taken(c, from = 0, type = null) { let n = 0; for (let i = from; i < W.dmgLog.length; i++) { const e = W.dmgLog[i]; if (e.target === c && (!type || e.type === type)) n += e.amount; } return n; },
        dummies: [],
        run(n) { G.step(n); },
        dummy(x, z, team = 'enemy') {
          const y = g.terrain.heightAt(x, z);
          let d = g.actors?.spawn?.('dummy', new T.Vector3(x, y, z), { team }) || null;
          if (!d) {
            d = {
              kind: 'actor', id: `dummy${W.dummies.length}`, name: 'dummy', team, alive: true, hp: 5000, maxHp: 5000, radius: 0.4, height: 1.8, mass: 80,
              position: new T.Vector3(x, y, z), center: new T.Vector3(x, y + 1, z), status: { burn: 0, frozen: 0, shock: 0, wet: 0 },
              cuts: 0, hits: [], fake: true,
              damage(a, type) { this.hp -= a; this.hits.push(type); return a; },
              applyImpulse() {}, getAimPoint(out) { return out.copy(this.center); }, onCut() { this.cuts++; }, update() {}, updateDead() {}, postStep() {}, dispose() {},
            };
            g.actors.list.push(d);
          }
          W.dummies.push(d);
          return d;
        },
        clearDummies() { for (const d of W.dummies) { const i = g.actors.list.indexOf(d); if (i >= 0 && d.fake) g.actors.list.splice(i, 1); else d.alive = false; } W.dummies.length = 0; },
        hpOf(d) { return d.fake ? d.hp : d.hp; },
        equip(side, id) { return g.spells.localCaster.setSpell(side, id); },
        click(button, frames) { G.mouse(button, true); G.step(frames); G.mouse(button, false); G.step(1); },
      };
      // stepping renders every frame; SwiftShader queues all of it -> render only for screenshots / perf
      W.game = g; W.render0 = g.render; g.render = () => {};
      g.events.on('spell:cast', (p) => W.casts.push(p.spellId + (p.remote ? ':remote' : '')));
      g.events.on('spell:fizzle', (p) => W.fizzles.push(`${p.spellId}:${p.reason}`));
      g.events.on('damage', (e) => W.dmgLog.push({ target: e.target, amount: e.amount, type: e.type }));
      // stand still, look north (-Z)
      const p = g.player.position;
      G.teleport(p.x, g.terrain.heightAt(p.x, p.z) + 0.1, p.z, 0);
      G.look(0, -0.05);
    });
    await t.step(10);
    const errs0 = await t.errors();
    H.assert(errs0.length === 0, `boot errors: ${errs0.join(' | ')}`);

    // ---------------------------------------------------------------- registry
    const reg = await t.eval(() => {
      const sp = window.__game.game.spells;
      const ok = sp.register({
        id: 'test_blade', kind: 'weapon', category: 'blade', name: 'テスト剣', glyph: '剣', color: '#c0d0ff', cost: 0, cooldown: 0.1, rarity: 2,
        description: 'test', equips: 0,
        equip() { this.equips++; },
        update(ctx) { ctx.kit.meleeBlade(ctx, { length: 0.9, damage: 10 }); },
        model(THREE) { const m = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.03, 0.9), new THREE.MeshLambertMaterial({ color: 0xc0d0ff })); m.position.z = -0.5; const g = new THREE.Group(); g.add(m); return g; },
      });
      const r = {
        ids: sp.list.map((d) => d.id).slice(0, 10), spells: sp.byKind('spell').length, weapons: sp.byKind('weapon').map((d) => d.id),
        fire: sp.byCategory('fire').map((d) => d.id), fav: sp.favorites, registered: !!ok,
        equip: sp.localCaster.setSpell('left', 'test_blade'), equips: sp.defs.get('test_blade').equips,
      };
      window.__game.step(3);
      r.model = !!sp.handView.hands.left.model;
      sp.localCaster.setSpell('left', 'ward');
      window.__game.step(1);
      r.modelGone = !sp.handView.hands.left.model;
      return r;
    });
    console.log('registry', JSON.stringify(reg));
    H.assert(reg.ids.join(',') === 'fireball,lightning,frost,gust,rift,earth,gravity,ward,summon,meteor', 'wheel order');
    H.assert(reg.spells >= 10 && reg.weapons.includes('test_blade') && reg.fire.includes('fireball') && reg.fire.includes('meteor'), 'byKind/byCategory');
    H.assert(reg.fav && reg.fav.left.length === 8 && reg.fav.right.length === 8, 'favorites 8+8');
    H.assert(reg.equip && reg.equips === 1 && reg.model && reg.modelGone, 'custom def equip + model attach/detach');

    // ---------------------------------------------------------------- hands (idle) screenshot
    await t.step(30);
    await shot('magic-hands');

    // ---------------------------------------------------------------- fireball
    const fb = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      const d = W.dummy(g.player.position.x, g.player.position.z - 14);
      W.fb = d;
      W.equip('right', 'fireball');
      G.mouse(0, true); G.step(40);
      const charge = g.spells.localCaster.ctx.right.state.charge;
      return { charge, hp: d.hp };
    });
    await shot('magic-fireball-charge');
    const fb2 = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      G.mouse(0, false); G.step(2);
      const live = g.projectiles.list.filter((p) => p.alive && p.type === 'fireball').length;
      G.step(70);
      return { live, after: g.projectiles.list.filter((p) => p.alive && p.type === 'fireball').length, hp: W.fb.hp, casts: W.casts.slice() };
    });
    console.log('fireball', JSON.stringify(fb), JSON.stringify(fb2));
    H.assert(fb.charge > 0.9, 'fireball charges');
    H.assert(fb2.live === 1 && fb2.after === 0, 'fireball flew and exploded');
    H.assert(fb2.hp < fb.hp, 'fireball damaged the dummy');

    // ---------------------------------------------------------------- lightning
    const li = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.equip('right', 'lightning');
      const d = W.fb, mark = W.dmgLog.length;
      const d2 = W.dummy(g.player.position.x + 3, g.player.position.z - 15);
      G.mouse(0, true); G.step(2); G.mouse(0, false); G.step(1);
      const bolts = g.spells.effects.bolts.filter((b) => b.alive).length;
      // the training dummy refills to max before every hit, so damage is read from the event log
      return { hit: W.taken(d, mark, 'shock'), chain: W.taken(d2, mark, 'shock'), bolts };
    });
    await shot('magic-lightning');
    console.log('lightning', JSON.stringify(li));
    H.assert(li.hit > 0 && li.bolts >= 2, 'lightning hit + chained bolt visuals');
    await t.step(30);
    // hold = arc channel
    const arc = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      g.player.infiniteMana = false; g.player.mana = 100;
      const m0 = g.player.mana, n0 = W.casts.length;
      G.mouse(0, true); G.step(72); G.mouse(0, false); G.step(1);
      const r = { spent: m0 - g.player.mana, pulses: W.casts.length - n0 };
      g.player.infiniteMana = true; g.player.mana = 100;
      return r;
    });
    console.log('lightning arc', JSON.stringify(arc));
    H.assert(arc.pulses > 5 && arc.spent > 15, 'lightning arc channels and drains mana');

    // ---------------------------------------------------------------- frost: tap shard + hold cone
    const fr = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.equip('right', 'frost');
      G.mouse(0, true); G.step(3); G.mouse(0, false); G.step(1);
      const shard = g.projectiles.list.some((p) => p.alive && p.type === 'iceShard');
      G.step(40);
      const d = W.fb; const hp0 = d.hp;
      // move a dummy close for the cone
      const near = W.dummy(g.player.position.x, g.player.position.z - 5);
      G.mouse(0, true); G.step(60); G.mouse(0, false); G.step(1);
      return { shard, coneHit: 5000 - near.hp, frozen: near.status ? near.status.frozen : 0, shardHit: hp0 - d.hp };
    });
    console.log('frost', JSON.stringify(fr));
    H.assert(fr.shard, 'frost tap fires an ice shard');
    H.assert(fr.coneHit > 0 && fr.frozen > 0.5, 'frost cone damages + freezes');

    // ---------------------------------------------------------------- gust
    const gu = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.equip('right', 'gust');
      const n0 = W.casts.length;
      W.click(0, 3);
      const streaks = g.spells.effects.streaks.filter((s) => s.alive).length;
      G.step(30);
      return { cast: W.casts.length - n0, streaks };
    });
    console.log('gust', JSON.stringify(gu));
    H.assert(gu.cast === 1 && gu.streaks > 5, 'gust cast with wind streaks');

    // ---------------------------------------------------------------- rift (swing + blade) — signature
    const ri = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.clearDummies();
      const a = W.dummy(g.player.position.x - 1.5, g.player.position.z - 9);
      const b = W.dummy(g.player.position.x + 2, g.player.position.z - 16);
      W.ri = [a, b];
      W.equip('right', 'rift');
      G.mouse(0, true); G.step(8);
      for (let i = 0; i < 6; i++) { G.swing(-10, 4); G.step(1); }         // small diagonal mouse swing (hands lag the view)
      G.mouse(0, false); G.step(1);
      const blades = g.spells.effects.list.filter((e) => e.constructor.name === 'RiftBlade');
      G.step(7);
      return { blades: blades.length, n: blades[0] ? blades[0].n.toArray().map((v) => +v.toFixed(2)) : null, traveled: blades[0] ? blades[0].traveled : 0, casts: W.casts.slice(-2), fizzles: W.fizzles.slice(-2), errors: g.errors.slice(-3), eff: g.spells.effects.list.map((e) => e.constructor.name) };
    });
    await shot('magic-rift');
    const ri2 = await t.eval(() => {
      const G = window.__game, W = window.__mt;
      G.step(60);
      return { a: 5000 - W.ri[0].hp, b: 5000 - W.ri[1].hp, cuts: (W.ri[0].cuts || 0) + (W.ri[1].cuts || 0) };
    });
    console.log('rift', JSON.stringify(ri), JSON.stringify(ri2));
    H.assert(ri.blades === 1 && ri.traveled > 2, 'rift blade flies');
    H.assert(ri2.a > 0 || ri2.b > 0, 'rift blade cut a dummy');

    // ---------------------------------------------------------------- earth
    const ea = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.equip('right', 'earth');
      G.look(1.4, -0.45); G.step(2);                     // to the left: the stones stay (real pieces)
      const bodies0 = g.physics.world.bodies.len();
      W.click(0, 3);
      const pillars = g.spells.effects.list.filter((e) => e.constructor.name === 'EarthPillar').length;
      G.step(30);
      const r = { pillars, pieces: g.pieces.stats?.(), fizzles: W.fizzles.slice(-3) };
      return r;
    });
    console.log('earth', JSON.stringify(ea));
    await shot('magic-earth');
    H.assert(ea.pillars === 1, 'earth pillar erupts');

    // ---------------------------------------------------------------- gravity well
    const gr = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.equip('right', 'gravity');
      G.look(0, -0.15); G.step(1);
      G.mouse(0, true); G.step(30); G.mouse(0, false); G.step(1);
      const core = g.projectiles.list.some((p) => p.alive && p.type === 'voidCore');
      let wells = 0;
      for (let i = 0; i < 90 && !wells; i++) { G.step(1); wells = g.worldFX.wells.length; }
      G.step(20);
      const vis = g.spells.effects.list.filter((e) => e.constructor.name === 'VoidWell').length;
      return { core, wells, vis };
    });
    console.log('gravity', JSON.stringify(gr));
    await shot('magic-gravity');
    H.assert(gr.core && gr.wells === 1 && gr.vis === 1, 'void core -> gravity well');
    await t.eval(() => { const g = window.__game.game; g.spells.clear(); g.projectiles.clear(); g.worldFX.wells.length = 0; window.__game.step(5); });

    // ---------------------------------------------------------------- ward block + parry
    const wa = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt, T = G.THREE;
      g.spells.clear(); g.projectiles.clear(); g.worldFX.wells.length = 0;          // remove earth pillars etc. from the line of fire
      G.look(0, -0.05); G.step(2);
      W.equip('left', 'ward');
      const enemy = W.dummy(g.player.position.x, g.player.position.z - 20);
      const shoot = () => {
        const h = g.rig.hands.left;
        const from = h.pos.clone().addScaledVector(h.aimDir, 9);
        const vel = h.aimDir.clone().multiplyScalar(-30);
        return g.projectiles.spawn('enemyFireball', from, vel, enemy, {});
      };
      // block: ward up for a while first
      G.mouse(2, true); G.step(30);
      const wards = g.spells.wards.length;
      const blocked = []; g.events.on('ward:block', () => blocked.push(1));
      const parried = []; g.events.on('ward:parry', () => parried.push(1));
      const p1 = shoot(); G.step(40);
      const hp1 = g.player.hp;
      G.mouse(2, false); G.step(10);
      // parry: projectile in flight, raise the ward just before impact
      const p2 = shoot(); G.step(12);
      G.mouse(2, true); G.step(12);
      const reflected = p2.owner === g.player;
      G.mouse(2, false); G.step(30);
      return { wards, blocked: blocked.length, parried: parried.length, reflected, p1Alive: p1 && p1.alive, after: g.spells.wards.length, hp: hp1 };
    });
    console.log('ward', JSON.stringify(wa));
    H.assert(wa.wards === 1 && wa.after === 0, 'ward raised and lowered');
    H.assert(wa.blocked >= 1, 'ward blocks a projectile');
    H.assert(wa.parried >= 1 && wa.reflected, 'ward parry reflects');

    // ---------------------------------------------------------------- summon (actors may be a stub)
    const su = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.equip('right', 'summon');
      G.look(0, -0.4); G.step(2);
      const n0 = W.casts.length;
      W.click(0, 10);
      G.step(10);
      return { cast: W.casts.length - n0, summons: (g.spells.summons.get(g.player) || []).length, actorsStub: !g.actors.spawn || g.actors.spawn('dummy', g.player.position, {}) === null };
    });
    console.log('summon', JSON.stringify(su));
    H.assert(su.cast === 1, 'summon cast');

    // ---------------------------------------------------------------- meteor (ultimate)
    const me = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      W.equip('right', 'meteor');
      g.player.ult = 0;
      W.click(0, 3);
      const noUlt = W.fizzles.slice(-1)[0];
      g.player.ult = 1;
      G.look(0, -0.3); G.step(2);
      G.step(30);
      G.mouse(0, true); G.step(10); G.mouse(0, false); G.step(1);
      G.step(58);
      return { noUlt, ult: g.player.ult, strikes: g.spells.effects.list.filter((e) => e.constructor.name === 'MeteorStrike').length, mood: g.sky.mood };
    });
    await shot('magic-meteor');
    const me2 = await t.eval(() => {
      const G = window.__game, g = G.game;
      const meteor0 = g.projectiles.list.some((p) => p.alive && p.type === 'meteor');
      G.step(80);
      return { meteor0, meteor1: g.projectiles.list.some((p) => p.alive && p.type === 'meteor') };
    });
    await shot('magic-meteor-impact');
    console.log('meteor', JSON.stringify(me), JSON.stringify(me2));
    H.assert(me.noUlt === 'meteor:ult', 'meteor needs a full ult');
    H.assert(me.strikes === 1 && me.ult < 0.01, 'meteor consumes the ult');
    H.assert(me2.meteor0 && !me2.meteor1, 'meteor falls and impacts');
    await t.eval(() => { const g = window.__game.game; g.spells.clear(); g.projectiles.clear(); g.worldFX.wells.length = 0; window.__game.step(5); });

    // ---------------------------------------------------------------- fusions (flat: both buttons together)
    const fu = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      G.look(0, -0.1); G.step(2);
      const tryFusion = (r, l) => {
        W.equip('right', r); W.equip('left', l);
        const n0 = W.casts.length;
        G.mouse(0, true); G.mouse(2, true); G.step(30); G.mouse(0, false); G.mouse(2, false); G.step(2);
        const c = W.casts.slice(n0);
        G.step(40);
        return c.join(',');
      };
      return {
        firestorm: tryFusion('fireball', 'gust'),
        stormshards: tryFusion('lightning', 'frost'),
        boulder: tryFusion('gravity', 'earth'),
        crosscut: tryFusion('rift', 'rift'),
        amplify: tryFusion('fireball', 'lightning'),
      };
    });
    console.log('fusions', JSON.stringify(fu));
    await shot('magic-fusion');
    H.assert(fu.firestorm === 'firestorm' && fu.stormshards === 'stormshards' && fu.boulder === 'boulderhurl' && fu.crosscut === 'crosscut' && fu.amplify === 'amplify', 'fusions resolve');
    await t.eval(() => { const g = window.__game.game; g.spells.clear(); g.projectiles.clear(); g.worldFX.wells.length = 0; window.__game.step(5); });

    // ---------------------------------------------------------------- review fixes: fusion cooldown / blocked fusion /
    // two-handed takeover / remote ward cleanup / deterministic earth
    const rv = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt, sp = g.spells, c = sp.localCaster;
      const r = {};
      // fusions respect cooldowns: a second chord right after a firestorm must not fuse again
      W.equip('right', 'fireball'); W.equip('left', 'gust'); G.step(2);
      const chord = (hold) => { const n0 = W.casts.length; G.mouse(0, true); G.mouse(2, true); G.step(hold); G.mouse(0, false); G.mouse(2, false); G.step(2); return W.casts.slice(n0).join(','); };
      r.first = chord(6);
      r.second = chord(6);
      r.cdFizzle = W.fizzles.slice(-2).join(',');
      sp.clear(); G.step(2);
      // an armed fusion dies when an arm is severed (no cast on release)
      g.player.handDisabled = g.player.handDisabled || { left: 0, right: 0 };
      const n1 = W.casts.length;
      G.mouse(0, true); G.mouse(2, true); G.step(4);
      r.armed = !!c.fusion;
      g.player.handDisabled.right = 4; G.step(1);
      G.mouse(0, false); G.mouse(2, false); G.step(3);
      g.player.handDisabled.right = 0;
      r.severedCasts = W.casts.length - n1; r.fusionAfterSever = !!c.fusion;
      sp.clear(); G.step(2);
      // a two-handed item equipped on the other hand ends this hand's ward
      if (!sp.defs.get('test_bow2h')) sp.register({ id: 'test_bow2h', kind: 'weapon', category: 'bow', name: 'テスト弓', twoHanded: true, cost: 0, cooldown: 0.1, press() {} });
      W.equip('left', 'ward'); W.equip('right', 'fireball');
      G.mouse(2, true); G.step(10);
      r.wardUp = c.ctx.left.active && sp.wards.length;
      W.equip('right', 'test_bow2h'); G.step(5);
      r.leftActiveAfter2h = c.ctx.left.active; r.wardsAfter2h = sp.wards.filter((w) => !w.lowered).length;
      G.mouse(2, false); G.step(3);
      W.equip('right', 'fireball'); G.step(2);
      // remote ward: forgetOwner lowers it, and a disposed remote's ward lowers itself
      const mk = (id) => ({ kind: 'remote', id, team: id, alive: true, position: g.player.position.clone(), center: g.player.center.clone(), radius: 0.3, height: 1.7, mass: 80, status: {} });
      const ra = mk('peerA'), rb = mk('peerB');
      const o = g.player.center.clone().add(new G.THREE.Vector3(0, 0, -4));
      sp.remoteCast(ra, { spellId: 'ward', side: 'left', origin: o.toArray(), dir: [0, 0, 1], power: 1, extra: { state: 1 } });
      sp.remoteCast(rb, { spellId: 'ward', side: 'left', origin: o.toArray(), dir: [0, 0, 1], power: 1, extra: { state: 1 } });
      G.step(2);
      r.remoteWards = sp.wards.filter((w) => !w.lowered && (w.owner === ra || w.owner === rb)).length;
      sp.forgetOwner(ra); rb.disposed = true; G.step(20);
      r.remoteWardsAfter = sp.wards.filter((w) => w.owner === ra || w.owner === rb).length; r.remoteSlots = sp._remote.has(ra);
      // earth: identical payloads build identical pillars on every peer
      const before = sp.effects.list.length;
      const ep = { spellId: 'earth', side: 'right', origin: [g.player.position.x + 6, g.terrain.heightAt(g.player.position.x + 6, g.player.position.z - 6), g.player.position.z - 6], dir: [0, 1, 0], power: 1, extra: null };
      sp.remoteCast(mk('peerC'), ep);
      sp.remoteCast(mk('peerD'), ep);
      const [e1, e2] = sp.effects.list.slice(before);
      r.earthSame = !!(e1 && e2 && e1.yaw === e2.yaw && e1.blocks.every((b, i) => b.rot.equals(e2.blocks[i].rot) && b.color.equals(e2.blocks[i].color)));
      sp.clear(); G.step(3);
      W.casts = W.casts.filter((x) => !x.endsWith(':remote'));      // the remote-replay check below counts its own
      return r;
    });
    console.log('review-fixes', JSON.stringify(rv));
    H.assert(rv.first === 'firestorm' && rv.second === '', `fusion respects cooldowns (${rv.first} / ${rv.second})`);
    H.assert(rv.armed && rv.severedCasts === 0 && !rv.fusionAfterSever, 'armed fusion is cancelled by a severed arm');
    H.assert(rv.wardUp && rv.leftActiveAfter2h === false && rv.wardsAfter2h === 0, 'two-handed item ends the other hand cycle');
    H.assert(rv.remoteWards === 2 && rv.remoteWardsAfter === 0 && rv.remoteSlots === false, 'remote wards are cleaned up');
    H.assert(rv.earthSame, 'earth pillar execute is deterministic from the payload');

    // ---------------------------------------------------------------- remote replay authority + AI caster
    const net = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt, T = G.THREE;
      const remote = { kind: 'remote', id: 'peer1', team: 'peer1', alive: true, position: g.player.position.clone(), center: g.player.center.clone(), radius: 0.3, height: 1.7, mass: 80, status: {} };
      const d = W.dummy(g.player.position.x + 5, g.player.position.z - 8);
      const mark = W.dmgLog.length;
      const from = d.center.clone().add(new T.Vector3(0, 0, 6));
      g.spells.remoteCast(remote, { spellId: 'lightning', side: 'right', origin: from.toArray(), dir: [0, 0, -1], power: 1, extra: null });
      const p0 = g.projectiles.list.length;
      g.spells.remoteCast(remote, { spellId: 'fireball', side: 'right', origin: from.toArray(), dir: [0, 0, -1], power: 1, extra: { speed: 24 } });
      const p = g.projectiles.list[g.projectiles.list.length - 1];
      G.step(30);
      // AI caster with virtual hands
      const { VirtualHand } = g.spells.constructor.__mod || {};
      return { remoteDamageToOthers: W.taken(d, mark), remoteDamageTypes: W.dmgLog.slice(mark).filter((e) => e.target === d).map((e) => e.type + ':' + e.amount.toFixed(1)).slice(0, 8), fbAuthority: p ? p.authority : null, remoteCasts: W.casts.filter((c) => c.endsWith(':remote')).length };
    });
    console.log('remote', JSON.stringify(net));
    H.assert(net.remoteDamageToOthers === 0 && net.fbAuthority === false && net.remoteCasts === 2, 'remote replays never damage non-local combatants');
    const ai = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      const mod = await import('/src/magic/SpellCaster.js');
      const owner = { kind: 'actor', team: 'enemy', alive: true, mana: 100, spendMana(c) { if (this.mana < c) return false; this.mana -= c; return true; }, position: g.player.position.clone(), center: g.player.center.clone() };
      const R = new mod.VirtualHand('right'), L = new mod.VirtualHand('left');
      const c = g.spells.createCaster(owner, { hands: { right: R, left: L } });
      c.setSpell('right', 'fireball');
      const pos = g.player.center.clone().add(new T.Vector3(3, 0.3, -6));
      let casts = 0; const on = (p) => { if (p.caster === c) casts++; }; g.events.on('spell:cast', on);
      for (let i = 0; i < 40; i++) { R.setPose(pos, new T.Vector3(0, 0, -1)); R.press('trigger', i < 30); R.update(1 / 72); G.step(1); }
      g.spells.removeCaster(c);
      g.events.off('spell:cast', on);
      return { casts, mana: owner.mana };
    });
    console.log('ai', JSON.stringify(ai));
    H.assert(ai.casts === 1 && ai.mana < 100, 'AI caster with VirtualHand casts and pays mana');

    // ---------------------------------------------------------------- telekinesis (API; pieces may be a stub)
    const tk = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      const tkp = g.telekinesis;
      const hand = g.rig.hands.right;
      const moved = [];
      const fake = { kind: 'actor', team: 'enemy', alive: true, grabbable: true, mass: 30, radius: 0.3, center: hand.aimPos.clone().addScaledVector(hand.aimDir, 6), position: new T.Vector3(),
        getAimPoint(o) { return o.copy(this.center); }, tkGrab() { return true; }, tkMove(p, v, dt) { this.center.addScaledVector(v, dt); moved.push(1); }, tkRelease(v) { this.thrown = v ? v.length() : 0; }, applyImpulse() {},
        update() {}, updateDead() {}, postStep() {}, dispose() {} };
      g.actors.list.push(fake);
      const picked = tkp.pickTarget(hand);
      G.press('KeyE', true); G.step(2);                     // flat: E = right grip
      const h = tkp.holdOf(hand);
      G.step(40);
      const dist = fake.center.distanceTo(hand.aimPos);
      const holding = tkp.isHolding(hand);
      G.press('KeyE', false); G.step(2);                    // release after > 0.12 s = throw at the crosshair
      g.actors.list.splice(g.actors.list.indexOf(fake), 1);
      return { picked: !!picked && picked.target === fake, grabbed: !!h, holding, moved: moved.length, dist: +dist.toFixed(2), thrown: fake.thrown, after: tkp.holds.length, pieces: !!g.pieces.pick };
    });
    console.log('telekinesis', JSON.stringify(tk));
    H.assert(tk.picked && tk.grabbed && tk.holding && tk.moved > 10 && tk.dist < 3 && tk.thrown > 10 && tk.after === 0, 'telekinesis grab/hold/throw');

    // ---------------------------------------------------------------- mode change clears long-lived spell entities
    const mc = await t.eval(() => {
      const G = window.__game, g = G.game, sp = g.spells;
      const o = g.player.center.clone().add(new G.THREE.Vector3(0, 0, -4));
      sp.remoteCast({ kind: 'remote', id: 'peerM', team: 'peerM', alive: true, position: o.clone(), center: o.clone(), status: {} }, { spellId: 'ward', side: 'left', origin: o.toArray(), dir: [0, 0, 1], power: 1, extra: { state: 1 } });
      sp.localCaster.cooldowns.right = 3;
      const wards0 = sp.wards.length;
      if (!g.modes?.restart) return { skip: true };
      g.modes.restart(); G.step(5);
      return { wards0, wards: sp.wards.length, remote: sp._remote.size, cd: sp.localCaster.cooldowns.right };
    });
    console.log('mode-clear', JSON.stringify(mc));
    if (!mc.skip) H.assert(mc.wards0 > 0 && mc.wards === 0 && mc.remote === 0 && mc.cd === 0, 'mode change clears spells');
    await t.eval(() => { const G = window.__game, g = G.game, p = g.player.position; g.player.infiniteMana = true; G.teleport(p.x, g.terrain.heightAt(p.x, p.z) + 0.1, p.z, 0); G.look(0, -0.05); G.step(5); });

    // ---------------------------------------------------------------- perf
    const perf = await t.eval(() => {
      const G = window.__game, g = G.game, W = window.__mt;
      g.render = W.render0;
      W.equip('right', 'fireball'); W.equip('left', 'ward');
      G.look(0, -0.05);
      G.step(60);
      const idle = G.state().draw.calls;
      // busy: charge + ward + 3 fireballs flying + rift blade
      G.mouse(2, true); G.step(5);
      W.equip('right', 'rift'); W.click(0, 4);
      W.equip('right', 'fireball');
      for (let i = 0; i < 3; i++) W.click(0, 8);
      G.mouse(0, true); G.step(10);
      const busy = G.state().draw.calls;
      const t0 = performance.now(); G.step(30); const frame = (performance.now() - t0) / 30;
      const r = { idle, busy, spellsMs: g.spells.stats().ms, projMs: g.projectiles.stats.ms, tkMs: g.telekinesis.stats().ms, frameMs: frame, fx: g.spells.fx.stats() };
      G.mouse(0, false); G.mouse(2, false); G.step(5);
      return r;
    });
    console.log('perf', JSON.stringify(perf));

    const errs = await t.errors();
    if (errs.length) console.log('errors:', errs);
    const warn = t.logs.filter((l) => l.includes('unknown sound'));
    if (warn.length) console.log('sound warnings:', warn);
    H.assert(errs.length === 0, 'no runtime errors');
  } finally { await t.close(); }
});
