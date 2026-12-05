// Progress browser test: real game boots with game.progress live; simulated events -> XP, rank-up, achievement,
// mastery; flush; persistence across a page reload (same browser context / localStorage).
// Run: timeout 300 nice -n 10 node tests/progress.cjs
const H = require('./lib/harness.cjs');

H.run('progress', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(10);
    const r = await t.eval(() => {
      const W = window.__game, g = W.game, p = g.progress;
      if (!p || p.__null || typeof p.addXp !== 'function') return { live: false };
      p.reset();
      const ev = { rank: 0, ach: 0 };
      g.events.on('progress:rankup', () => ev.rank++);
      g.events.on('progress:achievement', () => ev.ach++);
      g.events.emit('spell:cast', { spellId: 'fireball', owner: g.player, remote: false, origin: g.player.position, dir: g.player.position });
      g.events.emit('kill', { target: { type: 'golem', team: 'enemy', status: {} }, source: g.player, type: 'fire', actorType: 'golem' });
      p.addXp(200, 'test');
      W.step(30, 1 / 72);
      p.flush();
      return { live: true, level: p.rank.level, title: p.rank.title, ev, tried: p.tried('fireball'), uses: p.mastery('fireball').uses,
        first: !!p.save.achievements.first_blood, stored: !!localStorage.getItem('magia-save-v1'), errors: W.errors.slice() };
    });
    console.log('progress:', JSON.stringify(r));
    H.assert(r.live, 'progress system live');
    H.assert(r.level >= 2 && r.ev.rank >= 1, 'rank-up');
    H.assert(r.first && r.ev.ach >= 1, 'achievement unlocked');
    H.assert(r.tried && r.uses === 1, 'mastery use');
    H.assert(r.stored, 'saved to localStorage');
    H.assert(r.errors.length === 0, `no errors: ${r.errors.join('; ')}`);
    await t.page.reload();
    await t.page.waitForFunction(() => window.__game && window.__game.game.progress, null, { timeout: 90000 });
    const r2 = await t.eval(() => { const p = window.__game.game.progress; return { level: p.rank.level, status: p.loadStatus, first: !!p.save.achievements.first_blood, uses: p.mastery('fireball').uses }; });
    console.log('after reload:', JSON.stringify(r2));
    H.assert(r2.status === 'ok' && r2.level === r.level && r2.first && r2.uses === 1, 'persisted across reload');
    await t.eval(() => window.__game.game.progress.reset());
  } finally { await t.close(); }
});
