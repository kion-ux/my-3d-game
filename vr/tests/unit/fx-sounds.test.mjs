// Node unit test for the procedural sound bank (no browser): every sound/variant renders, is finite,
// non-silent, not clipped; loops wrap seamlessly; aliases and contract names resolve.
// Run: timeout 120 node tests/unit/fx-sounds.test.mjs
import { SOUNDS, ALIASES, SOUND_NAMES, renderSound, SAMPLE_RATE } from '../../src/fx/sounds.js';
import { rms } from '../../src/fx/dsp.js';
import { Audio } from '../../src/fx/Audio.js';

let fails = 0;
const ok = (c, m) => { if (!c) { console.log(`FAIL ${m}`); fails++; } };

const CONTRACT = ['fireball_cast', 'fireball_fly', 'explosion_small', 'explosion_big', 'lightning', 'frost_loop', 'ice_crack', 'gust',
  'slash', 'rift_whoosh', 'earth_rumble', 'stone_hit', 'wood_hit', 'stone_break', 'wood_break', 'glass_break', 'fire_loop', 'splash',
  'ui_click', 'ui_hover', 'ui_open', 'hurt', 'death', 'spawn', 'whoosh', 'tk_grab', 'tk_throw', 'boss_roar', 'boss_stomp', 'golem_step',
  'wisp_hum', 'meteor_fall', 'gravity_hum', 'ward_block', 'parry', 'charge_loop', 'victory', 'defeat', 'wave_start', 'heartbeat',
  'footstep', 'jump', 'land', 'punch', 'summon',
  'sword_swing', 'sword_hit', 'bow_draw', 'bow_release', 'arrow_hit', 'hammer_hit', 'gun_shot', 'potion_drink', 'heal', 'pickup',
  'equip', 'build_place', 'teleport', 'magic_generic'];
for (const n of CONTRACT) ok(!!SOUNDS[n], `sound '${n}' defined`);
for (const [a, n] of Object.entries(ALIASES)) ok(!!SOUNDS[n] && !SOUNDS[a], `alias ${a} -> ${n}`);

let total = 0, renders = 0;
for (const name of SOUND_NAMES) {
  const def = SOUNDS[name];
  for (let v = 0; v < (def.variants ?? 1); v++) {
    const t0 = performance.now();
    const b = renderSound(name, v);
    total += performance.now() - t0; renders++;
    let finite = true, peak = 0;
    for (let i = 0; i < b.length; i++) { const x = b[i]; if (!Number.isFinite(x)) { finite = false; break; } const ax = Math.abs(x); if (ax > peak) peak = ax; }
    ok(finite, `${name}#${v} finite`);
    ok(rms(b) > 0.01, `${name}#${v} audible (rms ${rms(b).toFixed(4)})`);
    ok(peak <= 0.95, `${name}#${v} peak ${peak.toFixed(3)} <= 0.95`);
    ok(b.length / SAMPLE_RATE <= 6, `${name}#${v} short buffer`);
    if (def.loop) {
      // seam: the jump between last and first sample must look like an ordinary neighbouring-sample step
      let avg = 0; for (let i = 1; i < b.length; i++) avg += Math.abs(b[i] - b[i - 1]); avg /= b.length - 1;
      const seam = Math.abs(b[0] - b[b.length - 1]);
      ok(seam <= avg * 6 + 0.02, `${name} loop seam ${seam.toFixed(4)} (avg step ${avg.toFixed(4)})`);
    } else {
      ok(Math.abs(b[b.length - 1]) < 0.01, `${name}#${v} one-shot ends silent`);
    }
  }
}
ok(renderSound('no_such_sound') === null, 'unknown name renders null');
// background render loop works one VARIANT at a time (perf: no task renders a whole multi-variant sound), and a
// synchronous _ensureRaw after a partial background render reuses the variants already done
{
  const multi = SOUND_NAMES.find((n) => (SOUNDS[n].variants || 1) >= 2);
  const A = new Audio({});
  ok(A._renderVariantStep(multi) === false && A._partial.get(multi)?.length === 1 && !A.raw.has(multi), `${multi}: one variant per step`);
  const first = A._partial.get(multi)[0];
  const r = A._ensureRaw(multi);
  ok(r.length === (SOUNDS[multi].variants || 1) && r[0] === first && !A._partial.has(multi), `${multi}: _ensureRaw completes partial render`);
  ok(A._renderVariantStep(multi) === true && A._renderVariantStep('no_such_sound') === true, 'step on done/unknown sound returns true');
}
console.log(`${SOUND_NAMES.length} sounds, ${renders} renders in ${total.toFixed(0)} ms (${(total / renders).toFixed(1)} ms avg)`);
console.log(fails ? `FAILED (${fails})` : 'PASS fx-sounds');
process.exit(fails ? 1 : 0);
