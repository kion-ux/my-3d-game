// Body-shape parameters -> weights of the data set's shape targets.
// The macro rule (gender x age x muscle x weight x ethnicity blends of the "macrodetails" targets, plus height /
// proportions / breast variants) is MakeHuman's macro-modifier scheme as shipped with the CC0 data; detail modifiers
// are the catalog's sliders (id -> [decr target, incr target] pairs).

const tri = (v, lo, mid, hi) => (v < 0.5 ? [[lo, 1 - v * 2], [mid, v * 2]] : [[mid, 2 - v * 2], [hi, v * 2 - 1]]);
function ageBlend(a) {
  if (a < 0.5) {
    const young = Math.max(0, (a - 0.1875) * 3.2), child = Math.max(0, Math.min(1, 5.333 * a) - young);
    return [['baby', Math.max(0, 1 - a * 5.333)], ['child', child], ['young', young]];
  }
  const t = Math.max(0, a * 2 - 1);
  return [['young', 1 - t], ['old', t]];
}

/**
 * shape: { gender 0 (female)..1 (male), age 0..1 (0.5 = young adult, 1 = old), muscle 0..1, weight 0..1,
 *          height 0..1, proportions 0..1, african, asian, caucasian (mix), breastSize 0..1, breastFirmness 0..1,
 *          modifiers: { sliderId: -1..1 } }
 * Returns Map target name -> weight.
 */
export function shapeWeights(shape, catalog) {
  const p = { gender: 0.5, age: 0.5, muscle: 0.5, weight: 0.5, height: 0.5, proportions: 0.5, african: 0, asian: 0, caucasian: 1, breastSize: 0.5, breastFirmness: 0.5, modifiers: {}, ...shape };
  const out = new Map();
  const add = (name, w) => { if (Math.abs(w) > 1e-5) out.set(name, (out.get(name) || 0) + w); };
  const genders = [['female', 1 - p.gender], ['male', p.gender]];
  const ages = ageBlend(p.age);
  const muscles = tri(p.muscle, 'minmuscle', 'averagemuscle', 'maxmuscle');
  const weights = tri(p.weight, 'minweight', 'averageweight', 'maxweight');
  const eth = p.african + p.asian + p.caucasian;
  const ethnic = eth > 0 ? [['african', p.african / eth], ['asian', p.asian / eth], ['caucasian', p.caucasian / eth]] : [['african', 1 / 3], ['asian', 1 / 3], ['caucasian', 1 / 3]];
  const h = p.height * 2 - 1, pr = p.proportions * 2 - 1;
  const cups = tri(p.breastSize, 'mincup', 'averagecup', 'maxcup'), firm = tri(p.breastFirmness, 'minfirmness', 'averagefirmness', 'maxfirmness');
  for (const [g, gw] of genders) for (const [a, aw] of ages) {
    if (gw * aw < 1e-5) continue;
    for (const [e, ew] of ethnic) add(`macrodetails/${e}-${g}-${a}`, ew * gw * aw);
    for (const [m, mw] of muscles) for (const [w, ww] of weights) {
      const k = gw * aw * mw * ww;
      if (k < 1e-5) continue;
      add(`macrodetails/universal-${g}-${a}-${m}-${w}`, k);
      if (h) add(`macrodetails/height/${g}-${a}-${m}-${w}-${h < 0 ? 'minheight' : 'maxheight'}`, k * Math.abs(h));
      if (pr) add(`macrodetails/proportions/${g}-${a}-${m}-${w}-${pr < 0 ? 'uncommonproportions' : 'idealproportions'}`, k * Math.abs(pr));
      if (g === 'female') for (const [c, cw] of cups) for (const [f, fw] of firm) if (c !== 'averagecup' || f !== 'averagefirmness') add(`breast/${g}-${a}-${m}-${w}-${c}-${f}`, k * cw * fw);
    }
  }
  const sliders = new Map();
  for (const grp of catalog.sliders) for (const s of grp.sliders) sliders.set(s.id, s);
  for (const [id, v] of Object.entries(p.modifiers)) {
    const s = sliders.get(id);
    if (!s) throw new Error(`unknown shape slider "${id}"`);
    if (!v) continue;
    for (const [lo, hi] of s.targets) { if (v < 0 && lo) add(lo, -v); else if (v > 0 && hi) add(hi, v); }
  }
  return out;
}

/** Expression unit weights blended by ethnicity (the data has one unit set per ethnic group). */
export function expressionWeights(units, shape) {
  const p = { african: 0, asian: 0, caucasian: 1, ...shape };
  const eth = p.african + p.asian + p.caucasian || 1;
  const out = new Map();
  for (const [unit, w] of Object.entries(units)) for (const e of ['african', 'asian', 'caucasian']) {
    const k = p[e] / eth;
    if (k > 1e-4) out.set(`expression/units/${e}/${unit}`, w * k);
  }
  return out;
}
