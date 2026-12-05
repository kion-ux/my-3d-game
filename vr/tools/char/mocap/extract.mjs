#!/usr/bin/env node
// One-time extraction of the locomotion clips used by the avatars (walk, run, strafe) into clips.json.
//
//   node tools/char/mocap/extract.mjs <path to the text file that embeds the clips>
//
// The clips are retargeting-friendly motion data derived from the CMU Graphics Lab Motion Capture Database
// (mocap.cs.cmu.edu; "The data used in this project was obtained from mocap.cs.cmu.edu. The database was created
// with funding from NSF EIA-0196217."), as distributed inside the MIT-licensed `ara3d` package. The package is NOT
// executed or imported: this script only reads its bundle as text and copies the data literals of the wanted clips.
// The result (clips.json) is committed, so the character pipeline does not need the package at all.
//
// Clip layout (kept as is): { duration (s), loop, travel [x,y,z] per loop in units of the hip height, frames,
//   bones [names], rot: base64 Int16 (frames x bones x 4, quaternion xyzw / 32767, WORLD rotation deltas),
//   hips: base64 Int16 (frames x 3, / 10000, in units of the hip height), dir {bone: reference direction},
//   bias {bone: quaternion} }.   Space: +Y up, +Z forward, +X = the character's left.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const WANT = ['walk', 'run', 'strafe_left', 'strafe_right'];
const src = process.argv[2];
if (!src) { console.error('usage: extract.mjs <file>'); process.exit(1); }
const text = fs.readFileSync(src, 'utf8');
const num = (s) => Number(s.startsWith('.') || s.startsWith('-.') ? s.replace('.', '0.') : s);
const vec = (s) => s.split(',').map(num);
const table = (s) => { const o = {}; for (const m of s.matchAll(/(\w+):\[([^\]]*)\]/g)) o[m[1]] = vec(m[2]); return o; };
const out = {};
for (const name of WANT) {
  const re = new RegExp('[{,]' + name + ':\\{duration:([\\d.]+),loop:(![01]),travel:\\[([^\\]]*)\\],frames:(\\d+),bones:\\[([^\\]]*)\\],rot:`([A-Za-z0-9+/=]*)`,hips:`([A-Za-z0-9+/=]*)`,dir:\\{([^}]*)\\},bias:\\{([^}]*)\\}');
  const m = re.exec(text);
  if (!m) throw new Error(`clip ${name} not found`);
  const bones = m[5].split(',').map((s) => s.replace(/[`'"]/g, ''));
  const clip = { duration: num(m[1]), loop: m[2] === '!0', travel: vec(m[3]), frames: +m[4], bones, rot: m[6], hips: m[7], dir: table(m[8]), bias: table(m[9]) };
  const rotLen = Buffer.from(clip.rot, 'base64').length, hipLen = Buffer.from(clip.hips, 'base64').length;
  if (rotLen !== clip.frames * bones.length * 8 || hipLen !== clip.frames * 6) throw new Error(`clip ${name}: unexpected data size`);
  out[name] = clip;
  console.log(name, clip.duration, 's', clip.frames, 'frames', bones.length, 'bones', 'travel', clip.travel.join(','));
}
const file = path.join(path.dirname(fileURLToPath(import.meta.url)), 'clips.json');
fs.writeFileSync(file, JSON.stringify({
  source: 'CMU Graphics Lab Motion Capture Database (mocap.cs.cmu.edu), retargeting-friendly clips as distributed in the MIT-licensed ara3d package',
  acknowledgement: 'The data used in this project was obtained from mocap.cs.cmu.edu. The database was created with funding from NSF EIA-0196217.',
  clips: out,
}));
console.log('wrote', file, fs.statSync(file).size, 'bytes');
