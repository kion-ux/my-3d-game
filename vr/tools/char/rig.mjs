// Game skeleton for the avatars: 57 bones with conventional humanoid names, derived from the 163-bone MakeHuman
// rig of the data set (each game bone absorbs the skin weights of several source bones). Joint positions are the
// means of marker vertices of the MORPHED base mesh, so every preset gets a skeleton that fits its own body.
// All bones are exported with identity rest rotation (bind pose = MakeHuman A-pose, +Y up, facing +Z, +X = left).

const FINGERS = [['Thumb', 1], ['Index', 2], ['Middle', 3], ['Ring', 4], ['Pinky', 5]];

/** Body parts of CONTRACTS section 14 (index = part id stored per vertex). */
export const PARTS = ['head', 'neck', 'chest', 'abdomen', 'pelvis', 'upperArmL', 'forearmL', 'handL', 'upperArmR', 'forearmR', 'handR',
  'thighL', 'shinL', 'footL', 'thighR', 'shinR', 'footR'];

/** Bone definitions: { name, parent, head: joint name, tail: joint name, part } in parent-before-child order. */
export function boneDefs() {
  const d = [];
  const add = (name, parent, head, tail, part) => d.push({ name, parent, head: `${head}____head`.replace('____head____', '____'), tail, part });
  const H = (b) => `${b}____head`, T = (b) => `${b}____tail`;
  const def = (name, parent, headJoint, tailJoint, part) => d.push({ name, parent, head: headJoint, tail: tailJoint, part });
  def('Hips', null, H('root'), T('root'), 'pelvis');
  def('Spine', 'Hips', H('spine05'), H('spine03'), 'abdomen');
  def('Spine1', 'Spine', H('spine03'), H('spine02'), 'chest');
  def('Spine2', 'Spine1', H('spine02'), H('neck01'), 'chest');
  def('Neck', 'Spine2', H('neck01'), H('head'), 'neck');
  def('Head', 'Neck', H('head'), T('head'), 'head');
  def('Jaw', 'Head', H('jaw'), T('jaw'), 'head');
  def('LeftEye', 'Head', H('eye.L'), T('eye.L'), 'head');
  def('RightEye', 'Head', H('eye.R'), T('eye.R'), 'head');
  for (const [s, S, P] of [['L', 'Left', 'L'], ['R', 'Right', 'R']]) {
    def(`${S}Shoulder`, 'Spine2', H(`clavicle.${s}`), H(`upperarm01.${s}`), 'chest');
    def(`${S}Arm`, `${S}Shoulder`, H(`upperarm01.${s}`), H(`lowerarm01.${s}`), `upperArm${P}`);
    def(`${S}ForeArm`, `${S}Arm`, H(`lowerarm01.${s}`), H(`wrist.${s}`), `forearm${P}`);
    def(`${S}ForeArmTwist`, `${S}ForeArm`, H(`lowerarm02.${s}`), H(`wrist.${s}`), `forearm${P}`);
    def(`${S}Hand`, `${S}ForeArm`, H(`wrist.${s}`), H(`finger3-1.${s}`), `hand${P}`);
    for (const [fname, fi] of FINGERS) {
      let parent = `${S}Hand`;
      for (let k = 1; k <= 3; k++) {
        const b = `finger${fi}-${k}.${s}`;
        def(`${S}Hand${fname}${k}`, parent, H(b), T(b), `hand${P}`);
        parent = `${S}Hand${fname}${k}`;
      }
    }
  }
  for (const [s, S, P] of [['L', 'Left', 'L'], ['R', 'Right', 'R']]) {
    def(`${S}UpLeg`, 'Hips', H(`upperleg01.${s}`), H(`lowerleg01.${s}`), `thigh${P}`);
    def(`${S}Leg`, `${S}UpLeg`, H(`lowerleg01.${s}`), H(`foot.${s}`), `shin${P}`);
    def(`${S}Foot`, `${S}Leg`, H(`foot.${s}`), T(`foot.${s}`), `foot${P}`);
    def(`${S}ToeBase`, `${S}Foot`, T(`foot.${s}`), T(`toe3-3.${s}`), `foot${P}`);
  }
  return d;
}

/** MakeHuman bone name -> game bone name. */
export function mapMhBone(name, parentOf) {
  // anything below the jaw (lower lip, tongue) follows the jaw
  for (let p = name; p; p = parentOf.get(p)) if (p === 'jaw') return 'Jaw';
  let m;
  if (name === 'root' || /^pelvis\./.test(name)) return 'Hips';
  if (name === 'spine05' || name === 'spine04') return 'Spine';
  if (name === 'spine03') return 'Spine1';
  if (name === 'spine02' || name === 'spine01' || /^breast\./.test(name)) return 'Spine2';
  if (/^neck0[123]$/.test(name)) return 'Neck';
  const side = name.endsWith('.L') ? 'Left' : name.endsWith('.R') ? 'Right' : '';
  if (/^eye\./.test(name)) return `${side}Eye`;
  if (/^clavicle\./.test(name)) return `${side}Shoulder`;
  if (/^(shoulder01|upperarm0[12])\./.test(name)) return `${side}Arm`;
  if (/^lowerarm01\./.test(name)) return `${side}ForeArm`;
  if (/^lowerarm02\./.test(name)) return `${side}ForeArmTwist`;
  if (/^(wrist|metacarpal\d)\./.test(name)) return `${side}Hand`;
  if ((m = /^finger(\d)-(\d)\./.exec(name))) return `${side}Hand${FINGERS[+m[1] - 1][0]}${m[2]}`;
  if (/^upperleg0[12]\./.test(name)) return `${side}UpLeg`;
  if (/^lowerleg0[12]\./.test(name)) return `${side}Leg`;
  if (/^foot\./.test(name)) return `${side}Foot`;
  if (/^toe/.test(name)) return `${side}ToeBase`;
  return 'Head';     // head and every facial bone that is not below the jaw
}

/**
 * Build the skeleton for morphed positions (decimetres, MakeHuman space).
 * Returns { bones: [{name, parent (index), head [x,y,z] dm, tail [x,y,z] dm, part (index)}], index: Map name -> i }.
 */
export function buildSkeleton(baseMeta, pos) {
  const joint = (name) => {
    const ids = baseMeta.joints[name];
    if (!ids) throw new Error(`joint ${name} missing`);
    const c = [0, 0, 0];
    for (const v of ids) { c[0] += pos[v * 3]; c[1] += pos[v * 3 + 1]; c[2] += pos[v * 3 + 2]; }
    return c.map((x) => x / ids.length);
  };
  const defs = boneDefs(), index = new Map();
  const bones = defs.map((b, i) => { index.set(b.name, i); return { name: b.name, parent: b.parent === null ? -1 : index.get(b.parent), head: joint(b.head), tail: joint(b.tail), part: PARTS.indexOf(b.part) }; });
  return { bones, index };
}

/**
 * Per base-mesh vertex: top-4 influences on the game skeleton.
 * Returns { j: Uint8Array(4n), w: Float32Array(4n) }.
 */
export function baseSkin(base, skeleton) {
  const { wOff, wBone, wVal } = base.arrays, n = base.meta.vertexCount;
  const parentOf = new Map(base.meta.bones.map((b) => [b.name, b.parent]));
  const map = base.meta.bones.map((b) => skeleton.index.get(mapMhBone(b.name, parentOf)));
  const j = new Uint8Array(n * 4), w = new Float32Array(n * 4), acc = new Map();
  for (let v = 0; v < n; v++) {
    acc.clear();
    for (let e = wOff[v]; e < wOff[v + 1]; e++) { const g = map[wBone[e]]; acc.set(g, (acc.get(g) || 0) + wVal[e]); }
    writeTop4(acc, j, w, v * 4);
  }
  return { j, w };
}

/** Keep the 4 largest influences of `acc` (Map bone -> weight), normalised, at offset o. */
export function writeTop4(acc, j, w, o) {
  const e = [...acc.entries()].filter((x) => x[1] > 1e-5).sort((a, b) => b[1] - a[1]).slice(0, 4);
  let sum = 0;
  for (const x of e) sum += x[1];
  for (let k = 0; k < 4; k++) { j[o + k] = k < e.length ? e[k][0] : 0; w[o + k] = k < e.length && sum > 0 ? e[k][1] / sum : 0; }
  if (!e.length) { j[o] = 0; w[o] = 1; }
}

/** Skin of a fitted proxy: blend of its three reference vertices' influences. */
export function proxySkin(proxy, skin) {
  const { refs, weights } = proxy.arrays, n = proxy.meta.vertexCount;
  const j = new Uint8Array(n * 4), w = new Float32Array(n * 4), acc = new Map();
  for (let v = 0; v < n; v++) {
    acc.clear();
    for (let r = 0; r < 3; r++) {
      const b = refs[v * 3 + r], bw = Math.abs(weights[v * 3 + r]);
      if (!bw) continue;
      for (let k = 0; k < 4; k++) { const x = skin.w[b * 4 + k] * bw; if (x) acc.set(skin.j[b * 4 + k], (acc.get(skin.j[b * 4 + k]) || 0) + x); }
    }
    writeTop4(acc, j, w, v * 4);
  }
  return { j, w };
}
