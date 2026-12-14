// Unit tests for the gore cut report (src/gore/report.js, package G7): classifyCut table (10 labels + other),
// parts crossed by a plane, element naming, the readout line on REAL anatomy (canned horizontal chest plane: spine +
// ribs + lung + heart), and Report.emit with a synthetic slice result (reused object, 'gore:cut' emitted once).
// Run: node tests/unit/gore-report.test.mjs
import { loadPreset, MANIFEST } from './charglb.mjs';
import { buildAnatomy } from '../../src/sever/anatomy.js';
import { classifyCut, partsCrossed, elementKey, fillElements, elementNames, readout, newReport, tiltOf, Report, CUT_LABELS } from '../../src/gore/report.js';

let pass = 0, fail = 0;
const ok = (c, msg) => { if (c) pass++; else { fail++; console.error('FAIL', msg); } };
const deg = (d) => d * Math.PI / 180;
// plane normal for a cut whose line across the body is tilted d degrees from horizontal (normal in the x / y plane)
const N = (d) => ({ x: Math.sin(deg(d)), y: Math.cos(deg(d)), z: 0 });

// ---- classifyCut: the 10 canned strokes
ok(classifyCut(N(40), true, [2, 3, 8]) === 'kesa', 'diagonal 40 deg entering high: kesa');
ok(classifyCut(N(40), false, [2, 3]) === 'gyaku_kesa', 'diagonal entering low: gyaku_kesa');
ok(classifyCut(N(5), true, [3, 5, 8]) === 'yoko', 'level cut through the abdomen: yoko');
ok(classifyCut(N(45), false, [3, 4], { lowStart: true }) === 'kiriage', 'diagonal from below the hip upward: kiriage');
ok(classifyCut(N(85), true, [0, 1, 2, 3, 4]) === 'karatake', 'vertical through head and torso: karatake');
ok(classifyCut(N(8), true, [1]) === 'kubi', 'level cut through the neck only: kubi');
ok(classifyCut(N(12), true, [0, 1]) === 'kubi', 'neck cut grazing the jaw: still kubi');
ok(classifyCut(N(30), true, [9]) === 'kote', 'forearm only: kote');
ok(classifyCut(N(30), true, [10]) === 'kote', 'hand only: kote');
ok(classifyCut(N(30), true, [5]) === 'ude', 'upper arm: ude');
ok(classifyCut(N(30), true, [5, 6]) === 'ude', 'upper arm + forearm: ude');
ok(classifyCut(N(10), true, [11, 12]) === 'ashi', 'leg chain: ashi');
ok(classifyCut(N(10), true, [12, 15]) === 'ashi', 'both shins: ashi');
ok(classifyCut(N(40), true, [2], { stab: true }) === 'tsuki', 'stab: tsuki');
ok(classifyCut(N(40), true, []) === 'other', 'nothing crossed: other');
ok(classifyCut(N(40), null, [2, 3]) === 'kesa', 'unknown swing direction: kesa');
ok(classifyCut(N(25), true, new Uint8Array([2, 3, 0, 0]), { n: 2 }) === 'kesa', 'typed array with count');
const labels = new Set([classifyCut(N(40), true, [2]), classifyCut(N(40), false, [2]), classifyCut(N(5), true, [2]), classifyCut(N(45), false, [3], { lowStart: true }),
  classifyCut(N(85), true, [2]), classifyCut(N(5), true, [1]), classifyCut(N(5), true, [6]), classifyCut(N(5), true, [5]), classifyCut(N(5), true, [11]), classifyCut(N(5), true, [2], { stab: true })]);
ok(labels.size === 10 && [...labels].every((l) => CUT_LABELS.includes(l)), `10 distinct labels (${[...labels]})`);
ok(Math.abs(tiltOf(Math.cos(deg(33))) - 33) < 1e-6 && tiltOf(-1) === 0, 'tilt from the normal');

// ---- partsCrossed
{
  // two boxes of points: part 2 spans y 1.0..1.4, part 11 spans y 0..0.8
  const P = [], parts = [];
  for (let i = 0; i <= 20; i++) { P.push(0, 1 + 0.02 * i, 0); parts.push(2); P.push(0, 0.04 * i, 0); parts.push(11); }
  const out = new Uint8Array(17);
  const n = partsCrossed(new Float32Array(P), new Uint8Array(parts), 0, 1, 0, -1.2, out, 1);
  ok(n === 1 && out[0] === 2, `level plane at 1.2 m crosses the chest only (${n})`);
  const n2 = partsCrossed(new Float32Array(P), new Uint8Array(parts), 0, 1, 0, -2, out, 1);
  ok(n2 === 0, 'plane above everything crosses nothing');
}

// ---- element names
ok(elementKey('thoracic4') === 'thoracic' && elementKey('rib3.L') === 'rib' && elementKey('ilium.R') === 'pelvis', 'bone keys');
ok(elementKey('metacarpal2.L') === 'hand' && elementKey('toes.R') === 'foot' && elementKey('cranium') === 'skull', 'hand / foot / skull keys');
ok(elementKey('lung.L') === 'lung' && elementKey('small_intestine') === 'intestine' && elementKey('aorta.thoracic') === 'aorta', 'organ keys');
ok(elementKey('cerebellum') === 'brain' && elementKey('unknown_thing') === null, 'brain / unknown');

// ---- real anatomy: canned planes
const asset = loadPreset(MANIFEST.presets[0].id);
const A = buildAnatomy(asset, 'A');
/** Element ids a world plane (bind space) runs through: vertices on both sides. */
function crossed(nx, ny, nz, d) {
  const out = [];
  for (const e of A.elements) {
    let lo = 0, hi = 0;
    for (let v = e.v0; v < e.v1; v++) {
      const s = nx * A.position[v * 3] + ny * A.position[v * 3 + 1] + nz * A.position[v * 3 + 2] + d;
      if (s < lo) lo = s; if (s > hi) hi = s;
    }
    if (lo < -1e-4 && hi > 1e-4) out.push(e.id);
  }
  return out;
}
const heart = A.elements.find((e) => e.name === 'heart');
{
  const r = newReport();
  fillElements(r, A, crossed(0, 1, 0, -heart.center[1]));
  const names = elementNames(r, A);
  const bones = []; for (let i = 0; i < r.nBones; i++) bones.push(A.elements[r.bones[i]].name);
  const organs = []; for (let i = 0; i < r.nOrgans; i++) organs.push(A.elements[r.organs[i]].name);
  ok(r.nBones >= 3, `chest cut: >= 3 bones (${bones})`);
  ok(bones.some((n) => /^thoracic/.test(n)) && bones.some((n) => /^rib/.test(n)), 'chest cut: spine and ribs');
  ok(organs.includes('heart') && organs.some((n) => /^lung/.test(n)), `chest cut: heart and lung (${organs})`);
  ok(names.includes('胸椎') && names.includes('心臓') && names.includes('肺') && names.some((n) => /^肋骨\d+本$/.test(n)), `names (${names})`);
  // largest first
  let sorted = true; for (let i = 1; i < r.nBones; i++) if (A.elements[r.bones[i]].volume > A.elements[r.bones[i - 1]].volume) sorted = false;
  ok(sorted, 'bones largest first');
  r.label = 'yoko';
  const line = readout(r, A, 12);
  ok(/^胴斬り — .*を両断$/.test(line) && line.includes('肺') && line.includes('心臓'), `readout line (${line})`);
}
{
  // a neck cut: a cervical vertebra and the trachea
  const c3 = A.elements.find((e) => e.name === 'cervical2');
  const r = newReport();
  fillElements(r, A, crossed(0, 1, 0, -c3.center[1]));
  r.label = 'kubi';
  const line = readout(r, A);
  ok(line.startsWith('首落とし') && line.includes('頸椎'), `neck readout (${line})`);
}
{
  // forearm: radius and ulna (two bones)
  const rad = A.elements.find((e) => e.name === 'radius.L'), ul = A.elements.find((e) => e.name === 'ulna.L');
  const mid = [(rad.center[0] + ul.center[0]) / 2, (rad.center[1] + ul.center[1]) / 2, (rad.center[2] + ul.center[2]) / 2];
  // plane across the forearm axis (x for a T / A pose arm): normal along the arm direction
  const ax = [rad.center[0] - A.elements.find((e) => e.name === 'humerus.L').center[0], rad.center[1] - A.elements.find((e) => e.name === 'humerus.L').center[1], 0];
  const l = Math.hypot(ax[0], ax[1]); ax[0] /= l; ax[1] /= l;
  const r = newReport();
  fillElements(r, A, crossed(ax[0], ax[1], 0, -(ax[0] * mid[0] + ax[1] * mid[1])));
  const names = elementNames(r, A);
  ok(names.includes('橈骨') && names.includes('尺骨'), `forearm cut: radius and ulna (${names})`);
}
{
  // no anatomy (gore level magic): the label alone
  const r = newReport(); r.label = 'kesa';
  ok(readout(r, null) === '袈裟斬り', 'without anatomy the readout is the label');
}

// ---- Report.emit: reused object, one event, inner caps -> elements, parts and label
{
  const events = [];
  const game = { time: { now: 3 }, events: { emit: (n, e) => events.push([n, e]) } };
  const gore = { level: 'standard', modules: { strike: { last: { t: 3, target: null, edge: 0.9, speed: 6, dir: { x: 0, y: -1, z: 0 }, point: { y: 1.4 }, outcome: 'cut' } } } };
  const rep = new Report(game, gore);
  const capIndex = 4;
  const lungId = A.elements.find((e) => e.name === 'lung.R').id, ribId = A.elements.find((e) => e.name === 'rib4.R').id, liver = A.elements.find((e) => e.name === 'liver').id;
  const res = {
    pos: [{ inner: true, elements: [lungId], groups: [{ start: 0, count: 30, materialIndex: capIndex }] }, { inner: false, groups: [{ start: 0, count: 300, materialIndex: 0 }] }],
    neg: [{ inner: true, elements: [ribId], groups: [{ start: 0, count: 12, materialIndex: capIndex }, { start: 12, count: 60, materialIndex: 6 }] },
      { inner: true, elements: [liver], groups: [{ start: 0, count: 60, materialIndex: 6 }] }],      // liver uncut (no cap)
  };
  const P = new Float32Array([0, 1.0, 0, 0, 1.5, 0, 0.3, 1.2, 0, 0.3, 1.25, 0]), parts = new Uint8Array([2, 2, 8, 8]);
  const n = N(40);
  const target = { position: { y: 0 } };
  gore.modules.strike.last.target = target;
  const r = rep.emit({ kind: 'body', target, owner: null, res, P, parts, nx: n.x, ny: n.y, nz: 0, d: -n.y * 1.2, upDot: n.y, capIndex, anat: A, pieces: 2, spilled: 0, ms: 4 });
  ok(events.length === 1 && events[0][0] === 'gore:cut' && events[0][1] === r, 'gore:cut emitted once with the report');
  ok(r.label === 'kesa' && Math.abs(r.tilt - 40) < 0.2, `label / tilt (${r.label} ${r.tilt})`);
  ok(r.edge === 0.9 && r.speed === 6, 'edge / speed from the strike of this frame');
  ok(r.nOrgans === 1 && r.organs[0] === lungId && r.nBones === 1 && r.bones[0] === ribId, 'only capped inner components are reported');
  ok(r.nParts >= 1 && r.parts[0] === 2, `parts crossed (${r.nParts})`);
  ok(rep.line().includes('肺') && rep.line().includes('肋骨1本'), `line (${rep.line()})`);
  const r2 = rep.emit({ kind: 'recut', target: null, res: { pos: [], neg: [] }, P, parts, nx: 0, ny: 1, nz: 0, d: -1.2, capIndex, anat: null, pieces: 2 });
  ok(r2 === r && r2.kind === 'recut' && r2.nBones === 0 && r2.count === 2, 'the same object is reused');
  game.time.now = 4;
  const r3 = rep.emit({ kind: 'body', target, res: { pos: [], neg: [] }, P, parts, nx: 0, ny: 1, nz: 0, d: -1.2, capIndex, anat: null, pieces: 2 });
  ok(r3.speed === -1 && r3.edge === -1, 'a stale strike is not used');
  const st = {}; rep.stats(st); ok(st.lastCut === r && st.cutReports === 3, 'stats');
}

console.log(`gore-report: ${pass} passed, ${fail} failed`);
if (fail) process.exit(1);
