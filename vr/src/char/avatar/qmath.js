// Small allocation-free quaternion / vector helpers on plain arrays (Float32Array pools), used by the avatar pose
// code: every function writes into `o` at offset `oo` and may alias its inputs unless noted.

/** o = a * b (Hamilton product, xyzw). Safe when o aliases a or b. */
export function qmul(o, oo, a, ao, b, bo) {
  const ax = a[ao], ay = a[ao + 1], az = a[ao + 2], aw = a[ao + 3];
  const bx = b[bo], by = b[bo + 1], bz = b[bo + 2], bw = b[bo + 3];
  o[oo] = aw * bx + ax * bw + ay * bz - az * by;
  o[oo + 1] = aw * by - ax * bz + ay * bw + az * bx;
  o[oo + 2] = aw * bz + ax * by - ay * bx + az * bw;
  o[oo + 3] = aw * bw - ax * bx - ay * by - az * bz;
}

/** o = conj(a) * b. */
export function qmulInvA(o, oo, a, ao, b, bo) {
  const ax = -a[ao], ay = -a[ao + 1], az = -a[ao + 2], aw = a[ao + 3];
  const bx = b[bo], by = b[bo + 1], bz = b[bo + 2], bw = b[bo + 3];
  o[oo] = aw * bx + ax * bw + ay * bz - az * by;
  o[oo + 1] = aw * by - ax * bz + ay * bw + az * bx;
  o[oo + 2] = aw * bz + ax * by - ay * bx + az * bw;
  o[oo + 3] = aw * bw - ax * bx - ay * by - az * bz;
}

/** o = a * conj(b). */
export function qmulInvB(o, oo, a, ao, b, bo) {
  const ax = a[ao], ay = a[ao + 1], az = a[ao + 2], aw = a[ao + 3];
  const bx = -b[bo], by = -b[bo + 1], bz = -b[bo + 2], bw = b[bo + 3];
  o[oo] = aw * bx + ax * bw + ay * bz - az * by;
  o[oo + 1] = aw * by - ax * bz + ay * bw + az * bx;
  o[oo + 2] = aw * bz + ax * by - ay * bx + az * bw;
  o[oo + 3] = aw * bw - ax * bx - ay * by - az * bz;
}

/** o = rotate vector v by quaternion q. Safe when o aliases v. */
export function qrot(o, oo, q, qo, v, vo) {
  const x = v[vo], y = v[vo + 1], z = v[vo + 2];
  const qx = q[qo], qy = q[qo + 1], qz = q[qo + 2], qw = q[qo + 3];
  const tx = 2 * (qy * z - qz * y), ty = 2 * (qz * x - qx * z), tz = 2 * (qx * y - qy * x);
  o[oo] = x + qw * tx + qy * tz - qz * ty;
  o[oo + 1] = y + qw * ty + qz * tx - qx * tz;
  o[oo + 2] = z + qw * tz + qx * ty - qy * tx;
}

/** o = rotate v by conj(q). */
export function qrotInv(o, oo, q, qo, v, vo) {
  const x = v[vo], y = v[vo + 1], z = v[vo + 2];
  const qx = -q[qo], qy = -q[qo + 1], qz = -q[qo + 2], qw = q[qo + 3];
  const tx = 2 * (qy * z - qz * y), ty = 2 * (qz * x - qx * z), tz = 2 * (qx * y - qy * x);
  o[oo] = x + qw * tx + qy * tz - qz * ty;
  o[oo + 1] = y + qw * ty + qz * tx - qx * tz;
  o[oo + 2] = z + qw * tz + qx * ty - qy * tx;
}

export function qset(o, oo, x, y, z, w) { o[oo] = x; o[oo + 1] = y; o[oo + 2] = z; o[oo + 3] = w; }
export function qcopy(o, oo, a, ao) { o[oo] = a[ao]; o[oo + 1] = a[ao + 1]; o[oo + 2] = a[ao + 2]; o[oo + 3] = a[ao + 3]; }
export function qident(o, oo) { o[oo] = 0; o[oo + 1] = 0; o[oo + 2] = 0; o[oo + 3] = 1; }

export function qnorm(o, oo) {
  const l = Math.hypot(o[oo], o[oo + 1], o[oo + 2], o[oo + 3]);
  if (l < 1e-12) { o[oo] = 0; o[oo + 1] = 0; o[oo + 2] = 0; o[oo + 3] = 1; return; }
  const k = 1 / l; o[oo] *= k; o[oo + 1] *= k; o[oo + 2] *= k; o[oo + 3] *= k;
}

/** o = normalised lerp from a to b by t (shortest way). Safe when o aliases a or b. */
export function qnlerp(o, oo, a, ao, b, bo, t) {
  let bx = b[bo], by = b[bo + 1], bz = b[bo + 2], bw = b[bo + 3];
  const ax = a[ao], ay = a[ao + 1], az = a[ao + 2], aw = a[ao + 3];
  if (ax * bx + ay * by + az * bz + aw * bw < 0) { bx = -bx; by = -by; bz = -bz; bw = -bw; }
  const s = 1 - t;
  o[oo] = ax * s + bx * t; o[oo + 1] = ay * s + by * t; o[oo + 2] = az * s + bz * t; o[oo + 3] = aw * s + bw * t;
  qnorm(o, oo);
}

/** o = axis-angle quaternion (axis must be unit). */
export function qaxis(o, oo, x, y, z, angle) {
  const h = angle * 0.5, s = Math.sin(h);
  o[oo] = x * s; o[oo + 1] = y * s; o[oo + 2] = z * s; o[oo + 3] = Math.cos(h);
}

/** o = shortest-arc rotation taking unit vector a to unit vector b. */
export function qarc(o, oo, ax, ay, az, bx, by, bz) {
  const d = ax * bx + ay * by + az * bz;
  if (d < -0.999999) {                       // opposite: any perpendicular axis
    let px = 0, py = -az, pz = ay;
    if (Math.abs(ax) > 0.9) { px = -az; py = 0; pz = ax; }
    const l = Math.hypot(px, py, pz) || 1;
    o[oo] = px / l; o[oo + 1] = py / l; o[oo + 2] = pz / l; o[oo + 3] = 0;
    return;
  }
  o[oo] = ay * bz - az * by; o[oo + 1] = az * bx - ax * bz; o[oo + 2] = ax * by - ay * bx; o[oo + 3] = 1 + d;
  qnorm(o, oo);
}

/**
 * o = quaternion of the orthonormal frame whose X axis is the unit vector x and whose Y axis is n made
 * perpendicular to x (Z = X x Y). Used to pose limbs with a controlled twist.
 */
export function qframe(o, oo, xx, xy, xz, nx, ny, nz) {
  const d = xx * nx + xy * ny + xz * nz;
  let yx = nx - xx * d, yy = ny - xy * d, yz = nz - xz * d;
  let l = Math.hypot(yx, yy, yz);
  if (l < 1e-6) {                             // n parallel to x: pick any perpendicular
    if (Math.abs(xx) < 0.9) { yx = 0; yy = -xz; yz = xy; } else { yx = -xz; yy = 0; yz = xx; }
    l = Math.hypot(yx, yy, yz);
  }
  yx /= l; yy /= l; yz /= l;
  const zx = xy * yz - xz * yy, zy = xz * yx - xx * yz, zz = xx * yy - xy * yx;
  // rotation matrix columns (x, y, z) -> quaternion
  const m00 = xx, m10 = xy, m20 = xz, m01 = yx, m11 = yy, m21 = yz, m02 = zx, m12 = zy, m22 = zz;
  const tr = m00 + m11 + m22;
  if (tr > 0) {
    const s = 0.5 / Math.sqrt(tr + 1);
    o[oo + 3] = 0.25 / s; o[oo] = (m21 - m12) * s; o[oo + 1] = (m02 - m20) * s; o[oo + 2] = (m10 - m01) * s;
  } else if (m00 > m11 && m00 > m22) {
    const s = 2 * Math.sqrt(1 + m00 - m11 - m22);
    o[oo + 3] = (m21 - m12) / s; o[oo] = 0.25 * s; o[oo + 1] = (m01 + m10) / s; o[oo + 2] = (m02 + m20) / s;
  } else if (m11 > m22) {
    const s = 2 * Math.sqrt(1 + m11 - m00 - m22);
    o[oo + 3] = (m02 - m20) / s; o[oo] = (m01 + m10) / s; o[oo + 1] = 0.25 * s; o[oo + 2] = (m12 + m21) / s;
  } else {
    const s = 2 * Math.sqrt(1 + m22 - m00 - m11);
    o[oo + 3] = (m10 - m01) / s; o[oo] = (m02 + m20) / s; o[oo + 1] = (m12 + m21) / s; o[oo + 2] = 0.25 * s;
  }
  qnorm(o, oo);
}

/** Twist part of quaternion q about the unit axis (swing-twist decomposition). */
export function qtwist(o, oo, q, qo, ax, ay, az) {
  const d = q[qo] * ax + q[qo + 1] * ay + q[qo + 2] * az;
  o[oo] = ax * d; o[oo + 1] = ay * d; o[oo + 2] = az * d; o[oo + 3] = q[qo + 3];
  qnorm(o, oo);
}

export const clamp = (x, a, b) => (x < a ? a : x > b ? b : x);
export const lerp = (a, b, t) => a + (b - a) * t;
export const smooth = (t) => { t = t < 0 ? 0 : t > 1 ? 1 : t; return t * t * (3 - 2 * t); };
/** Frame-rate independent exponential approach factor. */
export const dampK = (rate, dt) => 1 - Math.exp(-rate * dt);
/** Wrap an angle to (-PI, PI]. */
export const wrapPi = (a) => { a = (a + Math.PI) % (Math.PI * 2); if (a < 0) a += Math.PI * 2; return a - Math.PI; };
