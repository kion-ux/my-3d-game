// Challenges (試練) test: the hub lists the challenges; every challenge starts, scores, ends with a result panel and a
// record; the 禁術縛り puzzles lock their loadout and clear on their goal; leaving restores the world (no leaked
// bodies / actors / pieces). Run: nice -n 10 timeout 600 node tests/challenges.cjs
const H = require('./lib/harness.cjs');

H.run('challenges', async () => {
  const t = await H.start({ query: 'test' });
  const M = (fn, arg) => t.eval(fn, arg);
  const adv = (sec) => t.step(Math.max(1, Math.ceil(sec / 0.05)), 0.05);
  const noErr = async (w) => { const e = await t.errors(); H.assert(e.length === 0, `no errors after ${w}: ${e.slice(0, 3).join(' | ')}`); };
  const start = (id, opts) => M(([id, opts]) => { window.__game.game.modes.start(id, opts || {}); }, [id, opts || null]);
  const cur = () => M(() => {
    const g = window.__game.game, m = g.modes.current, st = g.ui.stack?.[0];
    return { id: m.id, state: m.state, ended: m.ended, score: m.score ?? null, outcome: m.result?.outcome ?? null, medal: m.result?.medal ?? null,
      top: st?.id || null, title: st?.st?.title || null, buttons: (st?.st?.buttons || []).map((b) => b.label), left: m.left ?? null,
      load: g.spells?.localCaster?.loadout ? [g.spells.localCaster.loadout.left, g.spells.localCaster.loadout.right] : null };
  });
  /** Let a timed challenge run out now. */
  const timeUp = () => M(() => { const m = window.__game.game.modes.current; m.limit = m.stateTime + 0.1; });
  const leak = () => M(() => { const g = window.__game.game, s = g.physics.stats(); return { bodies: s.bodies, pieces: g.pieces.stats().total, actors: g.actors.list.length, proj: g.projectiles.list.length }; });
  try {
    await adv(0.5);
    const base = await leak();
    const types = await M(() => [...(window.__game.game.actors.types?.keys?.() || [])]);
    console.log('base', JSON.stringify(base), 'types', types.join(','));

    // ------------------------------------------------------------------ hub
    await start('challenge'); await adv(0.3);
    let s = await cur();
    console.log('hub', JSON.stringify(s.buttons));
    H.assert(s.id === 'challenge' && s.top === 'result' && s.buttons.some((b) => b.includes('壊し屋')) && s.buttons.some((b) => b.includes('禁術縛り')), 'hub lists challenges');
    H.assert(s.buttons.some((b) => b.includes('巨像討伐')) === types.includes('colossus'), 'boss challenge shown only when its type exists');
    await t.shot('challenge-hub');

    // ------------------------------------------------------------------ 壊し屋
    await start('challenge', { id: 'wrecker' }); await adv(0.2);
    s = await cur(); H.assert(s.id === 'ch_wrecker', `hub forwards to ch_wrecker (${s.id})`);
    await adv(0.5);
    await M(() => { const g = window.__game.game, T = window.__game.THREE; for (const [x, z] of [[8, -19], [-10, -17], [19, -8]]) g.worldFX.explode(new T.Vector3(x, 2, z), { radius: 5, force: 30, damage: 50, owner: g.player, vfx: 'earth' }); });
    await adv(2);
    s = await cur(); console.log('wrecker score', s.score);
    H.assert(s.state === 'play' && s.score > 0, 'wrecker scores broken pieces');
    await t.shot('challenge-wrecker');
    await timeUp(); await adv(0.6);
    s = await cur(); console.log('wrecker end', JSON.stringify(s));
    H.assert(s.ended && s.top === 'result' && s.buttons.includes('試練一覧'), 'wrecker result panel');
    H.assert(await M(() => window.__game.game.modes.record('challenge:wrecker:score') > 0), 'wrecker record');
    await noErr('wrecker');

    // ------------------------------------------------------------------ 的当て
    await start('ch_targets'); await adv(3);
    let tg = await M(() => { const m = window.__game.game.modes.current; return { n: m.targets.length, spawned: m.spawned }; });
    H.assert(tg.spawned > 0, `targets spawn (${JSON.stringify(tg)})`);
    await t.shot('challenge-targets');
    await M(() => { const g = window.__game.game, m = g.modes.current; g.events.emit('spell:cast', { caster: g.spells.localCaster, spellId: 'fireball' }); for (const x of m.targets.slice(0, 2)) g.pieces.damagePiece(x.piece, 1000, 'impact', x.piece.position, g.player); });
    await adv(0.3);
    tg = await M(() => { const m = window.__game.game.modes.current; return { hits: m.hits, raw: m.raw, acc: m.accuracy }; });
    console.log('targets', JSON.stringify(tg));
    H.assert(tg.hits >= 1 && tg.raw > 0, 'target hits score');
    await M(() => { window.__game.game.modes.current._flyT = 0; }); await adv(1.5);
    const fly = await M(() => window.__game.game.modes.current.targets.some((x) => x.flying));
    console.log('flying target', fly);
    await timeUp(); await adv(0.6);
    s = await cur(); H.assert(s.ended && s.top === 'result', 'targets result');
    H.assert(await M(() => window.__game.game.modes.record('challenge:targets:score') > 0), 'targets record');
    await noErr('targets');

    // ------------------------------------------------------------------ 無限迎撃
    await start('challenge', { id: 'endless' }); await adv(4);
    s = await cur(); H.assert(s.id === 'ch_endless' && s.state === 'fight', `endless fighting (${s.id} ${s.state})`);
    for (let k = 0; k < 40; k++) {
      await adv(1);
      const w = await M(() => { const g = window.__game.game; for (let k = 0; k < 4; k++) for (const a of g.actors.list.slice()) if (a.alive && a.team === 'enemy') a.damage(1e7, 'impact', g.player); return g.modes.current.wave; });
      if (w >= 3) break;
    }
    const wave = await M(() => window.__game.game.modes.current.wave);
    console.log('endless wave', wave);
    H.assert(wave >= 3, 'endless advances waves');
    await M(() => { const g = window.__game.game, m = g.modes.current; m.lives = 1; g.player.invulnerable = false; g.player.damage(1e6, 'magic', null); });
    await adv(4);
    s = await cur(); console.log('endless end', JSON.stringify(s));
    H.assert(s.ended && s.outcome === 'defeat' && s.top === 'result', 'endless ends with a result');
    H.assert(await M(() => window.__game.game.modes.record('challenge:endless:score') >= 2), 'endless record = waves cleared');
    await noErr('endless');

    // ------------------------------------------------------------------ boss time attacks
    for (const boss of ['colossus', 'serpent']) {
      await start('ch_boss', { boss }); await adv(1);
      if (!types.includes(boss)) { s = await cur(); H.assert(s.id === 'challenge', `${boss}: missing type falls back to the hub`); console.log(`SKIP ${boss} (type not registered)`); continue; }
      await adv(7);
      const b = await M(() => { const m = window.__game.game.modes.current; return { has: !!m.boss, state: m.state }; });
      H.assert(b.has, `${boss} spawned (${JSON.stringify(b)})`);
      await M(() => { const g = window.__game.game, m = g.modes.current; m.boss.damage(1e7, 'magic', g.player); if (m.boss.alive && m.boss.die) m.boss.die(g.player); });
      await adv(5);
      s = await cur(); console.log(boss, JSON.stringify(s));
      H.assert(s.ended && s.outcome === 'victory', `${boss} time attack victory`);
      H.assert(await M((k) => window.__game.game.modes.record(`challenge:${k}:time`) > 0, boss), `${boss} time recorded`);
      await noErr(boss);
    }

    // ------------------------------------------------------------------ 禁術縛り
    const killAll = () => M(() => { const g = window.__game.game; for (let k = 0; k < 4; k++) for (const a of g.actors.list.slice()) if (a.alive && a.team === 'enemy') a.damage(1e7, 'impact', g.player); });
    const solve = {
      kaze: killAll, dankai: killAll, raisui: killAll,
      hyoukyou: () => M(() => { const g = window.__game.game, m = g.modes.current, at = m._targetAt; window.__game.teleport(at.x + 2, at.y, at.z, 0); g.pieces.damagePiece(m._targets[0].p, 1e4, 'impact', at, g.player); }),
      rensa: () => M(() => { const g = window.__game.game; for (const p of g.pieces.list) if (p.material?.flammable > 0 && p.structure && ['woodpile', 'hay'].includes(p.structure.name)) p.char = 1; }),
      juuryoku: () => M(() => { const g = window.__game.game, T = window.__game.THREE, m = g.modes.current; const a = m.at(11, 2.5); g.worldFX.explode(new T.Vector3(a.x, a.y + 0.5, a.z), { radius: 3, force: 40, damage: 80, owner: g.player, vfx: 'void' }); }),
    };
    const ids = await M(() => window.__game.game.modes.registry.get('ch_forbidden') && ['kaze', 'hyoukyou', 'dankai', 'rensa', 'juuryoku', 'raisui']);
    for (const id of ids) {
      await start('challenge', { id: 'forbidden', puzzle: id }); await adv(1.5);
      s = await cur();
      const allowed = await M(() => { const m = window.__game.game.modes.current; return m.allowed ? [m.allowed.left, m.allowed.right] : null; });
      H.assert(s.id === 'ch_forbidden' && JSON.stringify(s.load) === JSON.stringify(allowed), `${id}: loadout locked ${JSON.stringify(s.load)} vs ${JSON.stringify(allowed)}`);
      // equipping something else is reverted
      await M(() => { window.__game.game.spells.localCaster.setSpell('right', 'meteor'); }); await adv(0.2);
      s = await cur(); H.assert(JSON.stringify(s.load) === JSON.stringify(allowed), `${id}: foreign equip reverted`);
      if (id === 'hyoukyou') await t.shot('challenge-forbidden-river');
      await adv(2);
      await solve[id]();
      await adv(id === 'juuryoku' ? 4 : 1.5);
      s = await cur(); console.log(id, s.ended, s.outcome, s.medal);
      if (!s.ended && id === 'rensa') console.log('NOTE rensa: no flammable pieces found by the test');
      H.assert(s.ended && s.outcome === 'victory', `${id} cleared`);
      H.assert(s.buttons.some((b) => b.includes('禁術縛り一覧')), `${id}: result panel`);
      await noErr(id);
    }
    await t.shot('challenge-forbidden-result');
    // a failed puzzle (time out)
    await start('ch_forbidden', { puzzle: 'kaze' }); await adv(1); await timeUp(); await adv(0.6);
    s = await cur(); H.assert(s.ended && s.outcome === 'defeat', 'puzzle time-out fails');

    // ------------------------------------------------------------------ leaving restores the world
    await start('title'); await adv(1.5);
    const after = await leak();
    console.log('after', JSON.stringify(after));
    H.assert(after.actors === 0 && after.proj === 0, 'no leaked actors / projectiles');
    H.assert(Math.abs(after.pieces - base.pieces) <= 2 && Math.abs(after.bodies - base.bodies) <= 2, `world restored (${JSON.stringify(base)} -> ${JSON.stringify(after)})`);
    await noErr('leave');
  } finally { await t.close(); }
});
