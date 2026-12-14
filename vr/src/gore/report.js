// Cut report and 試し斬り support (package G7, design gore.md 2.11). Pure part (no three.js import, Node-testable):
//   classifyCut(nBody, entryHigh, parts, opts)    stroke label of a body cut ('kesa' .. 'tsuki' | 'other')
//   partsCrossed(P, parts, nx, ny, nz, d, out)    body parts (17, standin.js PARTS order) the plane runs through
//   elementKey(name)                               anatomy element name -> GORE_BONE_NAMES / GORE_ORGAN_NAMES key
//   fillElements(report, anat, ids)                bones / organs of a cut into the report (bones by size, deduped)
//   readout(report, anat)                          「袈裟斬り — 鎖骨・肋骨4本・肺を両断」 (strings: src/ui/strings.js)
// Game part: class Report = the gore module 'report' (game.gore.modules.report). Sever calls report.emit(...) once
// per body / limb / recut / corpse cut; it fills ONE reused object and emits 'gore:cut' with it (listeners read it
// synchronously and copy what they keep).
import { S, GORE_BONE_NAMES, GORE_ORGAN_NAMES } from '../ui/strings.js';

/** Stroke labels (ids shared with the sandbox judge). */
export const CUT_LABELS = ['kesa', 'gyaku_kesa', 'yoko', 'kiriage', 'karatake', 'kubi', 'kote', 'ude', 'ashi', 'tsuki', 'other'];
/** Label -> string key in S (src/ui/strings.js). */
export const LABEL_KEYS = { kesa: 'cutKesa', gyaku_kesa: 'cutGyakuKesa', yoko: 'cutYoko', kiriage: 'cutKiriage', karatake: 'cutKaratake',
  kubi: 'cutKubi', kote: 'cutKote', ude: 'cutUde', ashi: 'cutAshi', tsuki: 'cutTsuki', other: 'cutOther' };

// part ids (src/sever/standin.js PARTS): 0 head, 1 neck, 2 chest, 3 abdomen, 4 pelvis, 5-7 L arm, 8-10 R arm, 11-13 L leg, 14-16 R leg
const HEAD = 0, NECK = 1;
const TRUNK = (p) => p >= 2 && p <= 4;
const UPPER_ARM = (p) => p === 5 || p === 8;
const LOWER_ARM = (p) => p === 6 || p === 7 || p === 9 || p === 10;
const LEG = (p) => p >= 11;

/**
 * nBody: plane normal (any frame whose y is the body's up axis; only |y| is used), entryHigh: the blade entered high
 * (moving down; null = unknown -> treated as high), parts: crossed part ids (array-like; opts.n = count when typed).
 * opts: { stab, lowStart (the stroke started below the hip) }.
 */
export function classifyCut(nBody, entryHigh, parts, opts = {}) {
  if (opts.stab) return 'tsuki';
  const n = opts.n ?? (parts ? parts.length : 0);
  if (!n) return 'other';
  let head = false, neck = false, trunk = false, upper = false, lower = false, leg = false;
  for (let i = 0; i < n; i++) {
    const p = parts[i];
    if (p === HEAD) head = true; else if (p === NECK) neck = true; else if (TRUNK(p)) trunk = true;
    else if (UPPER_ARM(p)) upper = true; else if (LOWER_ARM(p)) lower = true; else if (LEG(p)) leg = true;
  }
  const ny = Math.abs(nBody ? nBody.y ?? nBody[1] ?? 1 : 1);
  const tilt = Math.acos(Math.min(1, ny)) * 180 / Math.PI;
  if (!trunk && !head && !neck) {
    if (leg && !upper && !lower) return 'ashi';
    if (upper) return leg ? 'other' : 'ude';
    if (lower) return leg ? 'other' : 'kote';
    return 'other';
  }
  // neck only (a head may be grazed by a level cut just under the jaw)
  if (neck && !trunk && (!head || tilt < 35)) return tilt > 70 ? 'karatake' : 'kubi';
  if (tilt < 20) return 'yoko';
  if (tilt > 70) return 'karatake';
  if (entryHigh === false) return opts.lowStart ? 'kiriage' : 'gyaku_kesa';
  return 'kesa';
}

/** Tilt in degrees from horizontal of a cut plane with normal y component ny (0 = straight across an upright body). */
export function tiltOf(ny) { return Math.acos(Math.min(1, Math.abs(ny))) * 180 / Math.PI; }

const _lo = new Float32Array(17), _hi = new Float32Array(17);
/**
 * Body parts a plane runs through: a part counts when it has vertices more than eps on BOTH sides.
 * P: positions (xyz), parts: part id per vertex (Uint8Array), plane n.x + d. Writes ids to out, returns the count.
 * stride: test every stride-th vertex (bodies have ~27k vertices; 3 is plenty).
 */
export function partsCrossed(P, parts, nx, ny, nz, d, out, stride = 3, eps = 0.006) {
  _lo.fill(0); _hi.fill(0);
  const nv = (P.length / 3) | 0;
  for (let v = 0; v < nv; v += stride) {
    const p = parts[v];
    if (p > 16) continue;
    const s = nx * P[v * 3] + ny * P[v * 3 + 1] + nz * P[v * 3 + 2] + d;
    if (s < _lo[p]) _lo[p] = s; else if (s > _hi[p]) _hi[p] = s;
  }
  let k = 0;
  for (let p = 0; p < 17; p++) if (_lo[p] < -eps && _hi[p] > eps && k < out.length) out[k++] = p;
  return k;
}

/** Anatomy element name (src/sever/anatomy.js) -> key of GORE_BONE_NAMES / GORE_ORGAN_NAMES, or null. */
export function elementKey(name) {
  if (!name) return null;
  const b = name.split('.')[0].replace(/[0-9]+$/, '');
  switch (b) {
    case 'cranium': return 'skull';
    case 'mandible': return 'mandible';
    case 'cervical': case 'thoracic': case 'lumbar': case 'rib': case 'sternum': case 'clavicle': case 'scapula':
    case 'humerus': case 'radius': case 'ulna': case 'femur': case 'tibia': case 'fibula': case 'patella': return b;
    case 'sacrum': case 'ilium': case 'pubis': return 'pelvis';
    case 'carpals': case 'metacarpal': case 'phalanx': return 'hand';
    case 'tarsals': case 'metatarsal': case 'hallux': case 'toes': return 'foot';
    case 'brain': case 'cerebellum': return 'brain';
    case 'eye': return 'eye';
    case 'trachea': return 'trachea';
    case 'esophagus': return 'esophagus';
    case 'heart': case 'lung': case 'liver': case 'stomach': case 'spleen': case 'kidney': case 'colon': case 'bladder': return b;
    case 'small_intestine': return 'intestine';
    case 'aorta': return 'aorta';
    case 'vena_cava': return 'vena_cava';
    default: return null;
  }
}

/** True when the element is bone tissue (TISSUE.BONE = 0). */
function isBone(el) { return el && el.tissue === 0; }

/**
 * Put the anatomy elements a cut went through into the report: bones (tissue bone) largest first, organs (everything
 * else that has a name: cartilage tubes, soft organs, large vessels) largest first. ids: iterable of element ids.
 */
export function fillElements(r, anat, ids) {
  r.nBones = 0; r.nOrgans = 0;
  if (!anat || !ids) return r;
  const els = anat.elements;
  const list = [];
  for (const id of ids) { const el = els[id]; if (el && elementKey(el.name) && !list.includes(id)) list.push(id); }
  list.sort((a, b) => (els[b].volume || 0) - (els[a].volume || 0));
  for (const id of list) {
    if (isBone(els[id])) { if (r.nBones < r.bones.length) r.bones[r.nBones++] = id; }
    else if (r.nOrgans < r.organs.length) r.organs[r.nOrgans++] = id;
  }
  return r;
}

/** Japanese names of the report's bones then organs (ribs counted, left / right merged). */
export function elementNames(r, anat) {
  const out = [];
  if (!anat) return out;
  const els = anat.elements;
  let ribs = 0;
  const seen = new Set();
  for (let i = 0; i < r.nBones; i++) {
    const k = elementKey(els[r.bones[i]]?.name);
    if (k === 'rib') { ribs++; if (ribs === 1) out.push('\u0000rib'); continue; }
    if (k && !seen.has(k)) { seen.add(k); out.push(GORE_BONE_NAMES[k] || k); }
  }
  for (let i = 0; i < r.nOrgans; i++) {
    const k = elementKey(els[r.organs[i]]?.name);
    if (k && !seen.has(k)) { seen.add(k); out.push(GORE_ORGAN_NAMES[k] || EXTRA_ORGANS[k] || k); }
  }
  const ri = out.indexOf('\u0000rib');
  if (ri >= 0) out[ri] = (GORE_BONE_NAMES.rib || '肋骨{n}本').replace('{n}', String(ribs));
  return out;
}
const EXTRA_ORGANS = { esophagus: '食道', vena_cava: '大静脈' };

/** Readout line: 「袈裟斬り — 鎖骨・肋骨4本・肺を両断」; without anatomy just the label. maxNames caps the list. */
export function readout(r, anat, maxNames = 6) {
  const label = S[LABEL_KEYS[r.label] || 'cutOther'] || r.label;
  const names = elementNames(r, anat);
  if (!names.length) return label;
  const list = names.slice(0, maxNames).join('・') + (names.length > maxNames ? 'ほか' : '');
  return (S.cutReadout || '{label} — {list}を両断').replace('{label}', label).replace('{list}', list);
}

/** A fresh report object (the Report module keeps one and reuses it). */
export function newReport() {
  return {
    target: null, owner: null, kind: 'limb', label: 'other', parts: new Uint8Array(17), nParts: 0,
    bones: new Uint16Array(16), nBones: 0, organs: new Uint16Array(8), nOrgans: 0, pieces: 0, spilled: 0,
    tilt: -1, edge: -1, speed: -1, through: 0, ms: 0, level: 'standard', anat: null, line: '', t: -1, count: 0,
  };
}

// ==================================================================== game module
const _ids = [];
export class Report {
  constructor(game, gore) {
    this.game = game; this.gore = gore;
    this.last = newReport();             // reused report object (read synchronously in 'gore:cut' listeners)
    this.count = 0;
  }
  init(gore) {}

  /**
   * Called by Sever after a cut. c: { kind 'limb'|'body'|'recut'|'corpse', target, owner, res (sliceMesh result),
   * P, parts (positions / part ids of the sliced mesh, same frame as the plane), nx, ny, nz, d (plane in that frame),
   * upDot (world-up component of the plane normal; default ny), capIndex, anat, pieces, spilled, ms }.
   */
  emit(c) {
    const r = this.last, g = this.game;
    r.target = c.target || null; r.owner = c.owner || null; r.kind = c.kind || 'body';
    r.pieces = c.pieces | 0; r.spilled = c.spilled | 0; r.ms = +(c.ms || 0).toFixed(2); r.level = this.gore.level;
    r.nParts = c.P && c.parts ? partsCrossed(c.P, c.parts, c.nx, c.ny, c.nz, c.d, r.parts, c.P.length > 9000 ? 3 : 1) : 0;
    // anatomy elements whose own (inner) cap this cut made
    _ids.length = 0;
    const res = c.res;
    if (res && c.anat) for (const list of [res.pos, res.neg]) for (const comp of list) {
      if (!comp.inner || !comp.elements) continue;
      let capped = false;
      for (const gr of comp.groups) if (gr.materialIndex === c.capIndex && gr.count > 0) { capped = true; break; }
      if (capped) for (const e of comp.elements) _ids.push(e);
    }
    fillElements(r, c.anat, _ids);
    r.anat = c.anat || null;
    // the blade that did it (gore.strike of this frame on this target), else unknown
    const st = this.gore.modules?.strike?.last, now = g.time?.now ?? 0;
    const fresh = st && st.t === now && (st.target === r.target || !r.target);
    r.edge = fresh ? st.edge : -1; r.speed = fresh ? st.speed : -1;
    const upd = c.upDot ?? c.ny;              // world-up component of the plane normal
    r.tilt = +tiltOf(upd).toFixed(1);
    let entryHigh = null, lowStart = false;
    if (fresh && st.dir) { entryHigh = st.dir.y <= 0.05; lowStart = !entryHigh && st.point && r.target?.position ? st.point.y - r.target.position.y < 0.9 : false; }
    const stab = !!(fresh && st.outcome === 'stab');
    r.label = classifyCut({ y: upd }, entryHigh, r.parts, { n: r.nParts, stab, lowStart });
    r.through = res && res.pos.length && res.neg.length ? 1 : 0;
    r.t = now; r.count = ++this.count;
    r.line = '';
    try { g.events?.emit?.('gore:cut', r); } catch (e) { g.reportError?.('gore:cut listener', e); }
    return r;
  }

  /** The readout line of the last report (built on demand: string work only when someone shows it). */
  line(r = this.last) { if (!r.line) r.line = readout(r, r.anat); return r.line; }

  stats(out) {
    out.lastCut = this.count ? this.last : out.lastCut; out.cutReports = this.count;
    const sv = this.game.sever;
    if (sv && !sv.__null && typeof sv.corpseCount === 'function') out.corpses = sv.corpseCount();
  }
}
