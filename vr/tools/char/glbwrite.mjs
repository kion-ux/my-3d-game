// Minimal binary glTF 2.0 (GLB) writer: skinned meshes with several primitives, sparse morph targets, custom
// vertex attributes and extras. No materials / textures (the runtime creates materials from manifest.json).
const COMP = new Map([[Float32Array, 5126], [Uint32Array, 5125], [Uint16Array, 5123], [Uint8Array, 5121], [Int16Array, 5122], [Int8Array, 5120]]);
const NCOMP = { SCALAR: 1, VEC2: 2, VEC3: 3, VEC4: 4, MAT4: 16 };

export class GlbWriter {
  constructor() {
    this.json = { asset: { version: '2.0', generator: 'magia-fracta tools/build-characters.mjs' }, scene: 0, scenes: [{ nodes: [] }], nodes: [], meshes: [], skins: [], accessors: [], bufferViews: [], buffers: [{ byteLength: 0 }] };
    this.chunks = []; this.length = 0;
  }

  _view(typed, target) {
    const pad = (4 - (this.length % 4)) % 4;
    if (pad) { this.chunks.push(new Uint8Array(pad)); this.length += pad; }
    const bytes = new Uint8Array(typed.buffer, typed.byteOffset, typed.byteLength);
    const view = { buffer: 0, byteOffset: this.length, byteLength: bytes.length };
    if (target) view.target = target;
    this.chunks.push(bytes); this.length += bytes.length;
    this.json.bufferViews.push(view);
    return this.json.bufferViews.length - 1;
  }

  /** Add an accessor. opts: { normalized, minmax, target (34962 vertex | 34963 index) }. */
  accessor(typed, type, opts = {}) {
    const n = NCOMP[type], count = typed.length / n;
    const acc = { bufferView: this._view(typed, opts.target), componentType: COMP.get(typed.constructor), count, type };
    if (opts.normalized) acc.normalized = true;
    if (opts.minmax) {
      const mn = new Array(n).fill(Infinity), mx = new Array(n).fill(-Infinity);
      for (let i = 0; i < typed.length; i++) { const k = i % n, v = typed[i]; if (v < mn[k]) mn[k] = v; if (v > mx[k]) mx[k] = v; }
      acc.min = mn.map(Math.fround); acc.max = mx.map(Math.fround);
    }
    this.json.accessors.push(acc);
    return this.json.accessors.length - 1;
  }

  /** Sparse VEC3 float accessor (morph target deltas): only vertices that move are stored. */
  sparseVec3(dense, eps = 2e-5) {
    const count = dense.length / 3, idx = [], val = [];
    const mn = [0, 0, 0], mx = [0, 0, 0];
    for (let i = 0; i < count; i++) {
      const x = dense[i * 3], y = dense[i * 3 + 1], z = dense[i * 3 + 2];
      if (Math.abs(x) > eps || Math.abs(y) > eps || Math.abs(z) > eps) {
        idx.push(i); val.push(x, y, z);
        mn[0] = Math.min(mn[0], x); mn[1] = Math.min(mn[1], y); mn[2] = Math.min(mn[2], z);
        mx[0] = Math.max(mx[0], x); mx[1] = Math.max(mx[1], y); mx[2] = Math.max(mx[2], z);
      }
    }
    if (!idx.length) { idx.push(0); val.push(0, 0, 0); }
    const acc = { componentType: 5126, count, type: 'VEC3', min: mn.map(Math.fround), max: mx.map(Math.fround),
      sparse: { count: idx.length, indices: { bufferView: this._view(Uint32Array.from(idx)), componentType: 5125 }, values: { bufferView: this._view(Float32Array.from(val)) } } };
    this.json.accessors.push(acc);
    return this.json.accessors.length - 1;
  }

  node(def, parent = null) {
    this.json.nodes.push(def);
    const i = this.json.nodes.length - 1;
    if (parent === null) this.json.scenes[0].nodes.push(i);
    else { const p = this.json.nodes[parent]; (p.children ||= []).push(i); }
    return i;
  }

  /**
   * Add a mesh. prims: [{ attributes: {POSITION: Float32Array, NORMAL, TEXCOORD_0, JOINTS_0 (Uint8 x4), WEIGHTS_0 (Float32 x4),
   * _PART (Uint8) ...}, indices: Uint16Array|Uint32Array, targets: [{POSITION: Float32Array dense deltas}], extras }]
   */
  mesh(name, prims, targetNames = null) {
    const TYPE = { POSITION: 'VEC3', NORMAL: 'VEC3', TEXCOORD_0: 'VEC2', TEXCOORD_1: 'VEC2', JOINTS_0: 'VEC4', WEIGHTS_0: 'VEC4', COLOR_0: 'VEC3' };
    const primitives = prims.map((p) => {
      const attributes = {};
      for (const [k, arr] of Object.entries(p.attributes)) {
        const type = TYPE[k] || p.types?.[k] || 'SCALAR';
        const normalized = (k === 'WEIGHTS_0' || k === 'COLOR_0' || k.startsWith('TEXCOORD')) && !(arr instanceof Float32Array);
        attributes[k] = this.accessor(arr, type, { target: 34962, minmax: k === 'POSITION', normalized });
      }
      const out = { attributes, indices: this.accessor(p.indices, 'SCALAR', { target: 34963 }), mode: 4 };
      if (p.targets && p.targets.length) out.targets = p.targets.map((t) => ({ POSITION: this.sparseVec3(t.POSITION) }));
      if (p.extras) out.extras = p.extras;
      return out;
    });
    const m = { name, primitives };
    if (targetNames) { m.extras = { targetNames }; m.weights = targetNames.map(() => 0); }
    this.json.meshes.push(m);
    return this.json.meshes.length - 1;
  }

  skin(joints, inverseBind, skeleton) {
    this.json.skins.push({ joints, inverseBindMatrices: this.accessor(inverseBind, 'MAT4'), skeleton });
    return this.json.skins.length - 1;
  }

  toBuffer() {
    const json = this.json;
    json.buffers[0].byteLength = this.length;
    if (!json.skins.length) delete json.skins;
    let js = Buffer.from(JSON.stringify(json), 'utf8');
    const jpad = (4 - (js.length % 4)) % 4;
    if (jpad) js = Buffer.concat([js, Buffer.alloc(jpad, 0x20)]);
    const bpad = (4 - (this.length % 4)) % 4;
    const bin = Buffer.concat([...this.chunks.map((c) => Buffer.from(c.buffer, c.byteOffset, c.byteLength)), Buffer.alloc(bpad)]);
    const head = Buffer.alloc(12);
    head.writeUInt32LE(0x46546c67, 0); head.writeUInt32LE(2, 4); head.writeUInt32LE(12 + 8 + js.length + 8 + bin.length, 8);
    const jh = Buffer.alloc(8); jh.writeUInt32LE(js.length, 0); jh.writeUInt32LE(0x4e4f534a, 4);
    const bh = Buffer.alloc(8); bh.writeUInt32LE(bin.length, 0); bh.writeUInt32LE(0x004e4942, 4);
    return Buffer.concat([head, jh, js, bh, bin]);
  }
}
