// Unit tests for src/gore/levels.js (gore levels, caps, legacy alias) and the src/gore/Gore.js shell (level sync,
// module registration, clear / setLevel / stats). Run: timeout 60 node tests/unit/gore-levels.test.mjs
import { GORE, GORE_LEVELS, goreCaps, goreLevel, legacyDismember, dismemberToGore, levelOf } from '../../src/gore/levels.js';
import { Gore } from '../../src/gore/Gore.js';

let failed = 0, passed = 0;
function check(cond, msg) {
  if (cond) passed++;
  else { failed++; console.error('  FAIL:', msg); }
}
function section(name) { console.log(`- ${name}`); }

section('levels table');
check(GORE_LEVELS.join() === 'off,magic,standard,max', 'level order');
for (const lv of GORE_LEVELS) check(Object.isFrozen(GORE[lv]), `row ${lv} frozen`);
check(GORE.off.cut === 0 && GORE.off.blood === 0 && GORE.off.anat === 0 && GORE.off.wound === 0 && GORE.off.corpse === 0, 'off switches everything off');
check(GORE.magic.cut === 1 && GORE.magic.blood === 0 && GORE.magic.anat === 0, 'magic: cut, no blood / anatomy');
check(GORE.standard.blood && GORE.standard.anat && GORE.standard.spillMax === 2, 'standard');
check(GORE.max.spillMax === 6 && GORE.max.bloodMul === 1.6 && GORE.max.fleshMul === 1.3, 'max');

section('legacy alias');
check(legacyDismember('off') === 'off' && legacyDismember('magic') === 'magic', 'off / magic mirror');
check(legacyDismember('standard') === 'full' && legacyDismember('max') === 'full', 'standard / max -> full');
check(dismemberToGore('full') === 'standard' && dismemberToGore('magic') === 'magic' && dismemberToGore('off') === 'off', 'migration');
check(dismemberToGore('bogus') === 'standard', 'unknown legacy -> standard');
check(goreLevel({}) === 'standard', 'default standard');
check(goreLevel({ dismember: 'off' }) === 'off', 'old save off');
check(goreLevel({ dismember: 'magic' }) === 'magic', 'old save magic');
check(goreLevel({ dismember: 'full' }) === 'standard', 'old save full');
check(goreLevel({ gore: 'max', dismember: 'full' }) === 'max', 'gore wins');
check(goreLevel({ gore: 'nonsense' }) === 'standard', 'unknown gore -> standard');
check(goreLevel(null) === 'standard', 'null settings');
check(levelOf({ settings: { gore: 'magic' } }) === 'magic', 'levelOf without gore system');
check(levelOf({ gore: { __null: true }, settings: { dismember: 'off' } }) === 'off', 'levelOf with a null system');

section('caps (section 3.3)');
const exp = {
  low: { std: [20, 4, 2, 2, 90, 6, 24, 3, 4, 3], max: [24, 8, 2, 4, 120, 8, 32, 5, 4, 3] },
  quest: { std: [28, 8, 3, 2, 160, 10, 48, 6, 6, 6], max: [36, 12, 3, 6, 220, 12, 64, 10, 6, 6] },
  high: { std: [40, 12, 5, 2, 260, 12, 96, 10, 6, 8], max: [52, 20, 6, 6, 360, 12, 128, 14, 6, 8] },
};
const keys = ['fleshMax', 'organMax', 'corpses', 'spillMax', 'bloodParticles', 'emitters', 'decals', 'pools', 'wounds', 'rays'];
for (const tier of ['low', 'quest', 'high']) {
  for (const [lv, k] of [['standard', 'std'], ['max', 'max']]) {
    const c = goreCaps(lv, tier, 0);
    keys.forEach((key, i) => check(c[key] === exp[tier][k][i], `${tier}/${lv} ${key} = ${c[key]} (want ${exp[tier][k][i]})`));
    check(c.newPools === true && c.corpseDissolve === false, `${tier}/${lv} pools on, corpses stay`);
  }
}
check(goreCaps('standard', 'quest', 0).anatLod0 === 'A' && goreCaps('standard', 'quest', 0).anatLod1 === 'B', 'quest detail A / B');
check(goreCaps('standard', 'low', 0).anatLod0 === 'B', 'low detail B');
check(goreCaps('max', 'high', 0).anatLod1 === 'A', 'high detail A / A');
for (const tier of ['low', 'quest', 'high']) {
  const off = goreCaps('off', tier, 0);
  check(keys.every((k) => off[k] === 0) && off.anatLod0 === null && off.newPools === false && off.corpseDissolve === true, `${tier}: off is all zero`);
  const mg = goreCaps('magic', tier, 0);
  check(mg.fleshMax === 28 && keys.filter((k) => k !== 'fleshMax').every((k) => mg[k] === 0) && mg.anatLod0 === null, `${tier}: magic only flesh pieces`);
}
// perf guard level 2: x0.6 rounded down (min 1), spill 0, no new pools, corpses dissolve, detail B
{
  const c = goreCaps('max', 'quest', 2);
  check(c.fleshMax === 21 && c.bloodParticles === 132 && c.decals === 38 && c.pools === 6 && c.corpses === 1 && c.wounds === 3, `perf 2 scaling ${JSON.stringify(c)}`);
  check(c.spillMax === 0 && c.newPools === false && c.corpseDissolve === true && c.anatLod0 === 'B', 'perf 2 switches');
  check(goreCaps('max', 'quest', 1).fleshMax === 36, 'perf 1 unchanged');
  check(goreCaps('standard', 'low', 2).corpses === 1, 'min 1');
}
check(goreCaps('standard', 'weird', 0).fleshMax === 28, 'unknown tier -> quest');
{
  const out = {}; const r = goreCaps('max', 'high', 0, out);
  check(r === out && out.fleshMax === 52, 'fills the given object');
}

section('Gore shell');
function fakeGame(settings) {
  const handlers = {}, emitted = [];
  return {
    settings, qualityName: 'quest', perfGuard: { level: 0 }, saved: 0, cleared: 0, emitted,
    saveSettings() { this.saved++; },
    reportError(where, e) { throw e; },
    events: { on(t, f) { (handlers[t] = handlers[t] || []).push(f); }, emit(t, p) { emitted.push([t, p]); for (const f of handlers[t] || []) f(p); } },
    sever: { flesh: { list: [1, 2] }, lastMs: 3, clear() { this.n = (this.n || 0) + 1; } },
  };
}
{
  const g = fakeGame({ gore: 'standard', dismember: 'full' });
  const gore = new Gore(g, { modules: false }); g.gore = gore; gore.init();
  check(gore.level === 'standard' && gore.cfg === GORE.standard && gore.caps.fleshMax === 28, 'initial level / caps');
  // legacy direct write (old code, tests)
  g.settings.dismember = 'off';
  check(gore.level === 'off' && g.settings.gore === 'off' && gore.cfg.cut === 0, 'legacy write off followed');
  g.settings.dismember = 'full';
  check(gore.level === 'standard', 'legacy write full -> standard');
  g.settings.gore = 'max';
  check(gore.level === 'max' && g.settings.dismember === 'full', 'gore write mirrors dismember');
  g.settings.dismember = 'full'; g.settings.gore = 'max';
  check(gore.level === 'max', 'max kept');
  check(levelOf(g) === 'max', 'levelOf reads game.gore');
  // modules
  const calls = [];
  const blood = {
    init(gr) { calls.push(['init', gr === gore]); },
    update(dt) { calls.push(['update', dt]); },
    clear(w) { calls.push(['clear', w]); },
    setLevel(lv, prev) { calls.push(['level', lv, prev]); },
    stats(o) { o.blood += 5; o.pools += 1; },
    bleedAt(p, d, a, k) { calls.push(['bleed', a, k]); },
    bloodNear() { return 2.5; },
    consume(p, r, m) { return Math.min(m, 1); },
  };
  gore.register('blood', blood);
  check(calls[0][0] === 'init' && calls[0][1] === true, 'init on register after Gore.init');
  gore.bleedAt({}, {}, 2);
  check(calls.at(-1)[0] === 'bleed' && calls.at(-1)[1] === 2 && calls.at(-1)[2] === 'red', 'bleedAt delegated with defaults');
  check(gore.bloodNear({}, 1) === 2.5 && gore.consume({}, 1, 0.5) === 0.5, 'bloodNear / consume');
  gore.update(0.016);
  check(calls.at(-1)[0] === 'update', 'update reaches modules');
  const st = gore.stats();
  check(st.blood === 5 && st.pools === 1 && st.flesh === 2 && st.level === 'max' && st === gore.stats(), 'stats (reused object)');
  // lowering clears blood; off clears pieces too
  g.saved = 0; calls.length = 0;
  gore.setLevel('standard');
  check(calls.some((c) => c[0] === 'clear' && c[1] === 'blood') && calls.some((c) => c[0] === 'level' && c[1] === 'standard' && c[2] === 'max'), 'max -> standard clears blood');
  check(g.saved === 1 && g.settings.gore === 'standard' && g.settings.dismember === 'full', 'persisted');
  check(g.emitted.some(([t, p]) => t === 'gore:level' && p.level === 'standard'), 'gore:level event');
  calls.length = 0; const n0 = g.sever.n || 0;
  gore.setLevel('off');
  check(calls.some((c) => c[0] === 'clear' && c[1] === 'all') && (g.sever.n || 0) === n0 + 1, 'off clears all incl. flesh pieces');
  check(g.settings.dismember === 'off' && gore.caps.fleshMax === 0, 'off mirror + caps');
  // switches block delegation at off
  calls.length = 0; gore.bleedAt({}, {}, 1);
  check(calls.length === 0, 'no blood at off');
  check(gore.bleedFrom({}, {}, {}, {}) === -1 && gore.wound({}, 'slash', {}, {}) === false, 'no emitter / wound at off');
  gore.setLevel('max');
  check(gore.wound({}, 'slash', {}, {}) === false, 'wound without module = false');
  // raising does not clear
  calls.length = 0; gore.setLevel('max');
  check(!calls.some((c) => c[0] === 'clear'), 'same level: no clear');
  // strike: reused result, module fills it
  const r0 = gore.strike({}, {});
  check(r0.cut === false && r0.parts.length === 0, 'strike without module');
  gore.register('strike', { strike(t, o, out) { out.cut = true; out.parts.push(3); } });
  const r1 = gore.strike({}, {});
  check(r1 === r0 && r1.cut && r1.parts[0] === 3, 'strike module fills reused result');
  check(gore.strike({}, {}).parts.length === 1, 'parts reset per call');
  // bodyOf fallback
  check(gore.bodyOf({ avatar: {} }).bleed === 'red' && gore.bodyOf({}).bleed === null, 'bodyOf fallback');
  // hitFx fallback -> bloodless burst
  let burst = null; g.particles = { burst(n) { burst = n; } };
  gore.hitFx({}, { x: 0 }, null, 1);
  check(burst === 'bloodless', 'hitFx default');
  gore.register('creatures', { hitFx() { burst = 'custom'; } });
  gore.hitFx({}, { x: 0 }, null, 1);
  check(burst === 'custom', 'hitFx module');
  // perf guard event rescales caps
  g.perfGuard.level = 2; g.events.emit('perf:guard', { level: 2 });
  check(gore.caps.fleshMax === 21, 'perf:guard re-reads caps');
  // re-register replaces
  gore.register('blood', { bloodNear() { return 7; } });
  check(gore.bloodNear({}, 1) === 7 && gore._mods.length === 3, 're-register replaces');
}
{
  // the default modules (blood, wounds, strike, creatures, report) with empty inputs: nothing throws, the documented
  // empty values come back, and a body with no class keeps the plain light burst
  const g = fakeGame({ gore: 'max', dismember: 'full' });
  const gore = new Gore(g); g.gore = gore; gore.init();
  check(['blood', 'wounds', 'strike', 'creatures', 'report'].every((n) => gore.modules[n]), 'default modules registered');
  check(gore.bleedFrom({}, {}, {}, {}) === -1 && gore.bloodNear({}, 1) === 0 && gore.wound({ avatar: {} }, 'slash', {}, {}) === false, 'empty-input results');
  check(gore.strike({}, {}).cut === false, 'strike on a target with no position does not cut and does not throw');
  check(gore.bodyOf({ type: 'rival', avatar: {} }).bleed === 'red' && gore.bodyOf({ type: 'golem' }).bleed === null, 'bodyOf');
  check(gore.registerBodyClass('beast', 'flesh') === true && gore.bodyOf({ type: 'beast' }).bleed === 'red', 'registerBodyClass by key');
  check(gore.registerBodyClass('slime', { bleed: 'ichor', wounds: false }) === true && gore.bodyOf({ type: 'slime' }).bleed === 'ichor', 'registerBodyClass by row');
  let burst = null; g.particles = { burst(n) { burst = n; } };
  gore.hitFx({}, { x: 0 }, null, 1);
  check(burst === 'bloodless', 'hitFx on an unclassed body uses the plain light burst');
  gore.update(0.016); gore.clear('all');
  check(gore.stats().lastCut === null, 'stats after clear');
}
{
  // idle update cost (no modules): well under 0.01 ms per call
  const g = fakeGame({ gore: 'standard', dismember: 'full' });
  const gore = new Gore(g, { modules: false }); gore.init();
  for (let i = 0; i < 20000; i++) gore.update(0.016);
  const t0 = performance.now();
  for (let i = 0; i < 100000; i++) gore.update(0.016);
  const per = (performance.now() - t0) / 100000;
  check(per < 0.01, `idle update ${per.toFixed(5)} ms`);
  console.log(`  idle update ${(per * 1000).toFixed(3)} us`);
}

console.log(`${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
