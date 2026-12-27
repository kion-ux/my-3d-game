#version 330 core
in vec3 vPos;
in vec3 vNrm;
in vec4 vUv;
in vec2 vLight;
in float vSeed;
in float vErode;
in vec3 vLoc;
uniform mat4 ViewProj;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform float NoiseLayer;
uniform vec3 SunDir;
uniform vec4 Kagami;
uniform float Kieru;    // 水の引き具合（引いた所には映らない）
uniform vec3 Kasumi;    // 朝霧の色
uniform float Time;
layout(location = 0) out vec4 o;

void main() {
    vec3 v = normalize(-vPos);
    float haze = 0.0;
    gl_FragDepth = gl_FragCoord.z;
#ifdef MIZU
    // 水面のどこに映っているか。水の外なら描かない
    if (Kagami.x > -0.02) discard;
    float t = Kagami.x / vPos.y;
    if (vPos.y > -0.001 || t > 1.0) discard;
    vec3 at = vPos * t;
    vec2 q = at.xz - Kagami.yz;
    float r = length(q) / Kagami.w, edge = texture(Tiles, vec3(q * 0.045, NoiseLayer)).b;
    if (r > 0.80 + 0.20 * edge) discard;
    if (Kieru > 0.0 && texture(Tiles, vec3(q * 0.07 + 0.3, NoiseLayer)).b < Kieru * 1.1 + 0.04 - 0.35 * (1.0 - r)) discard;
    // さざ波で、姿が横に千切れる
    float nami = texture(Tiles, vec3(q * vec2(0.10, 0.34) + Time * 0.0016, NoiseLayer)).b;
    if (nami > 0.80) discard;
    vec4 cp = ViewProj * vec4(at * (1.0 - 0.0012), 1.0);
    gl_FragDepth = cp.z / cp.w * 0.5 + 0.5 + 0.000002 * min(length(vPos), 90.0);
    haze = 0.34 + 0.30 * r;
#endif
    vec3 n = normalize(gl_FrontFacing ? vNrm : -vNrm);
    vec3 c;
    float up = n.y, lit = dot(n, SunDir), thru = pow(max(dot(-v, SunDir), 0.0), 2.0);
    if (vUv.z < 1.5) {
        float k = 0.46 + 0.24 * up + 0.28 * max(lit, 0.0) + 0.10 * vUv.w;
        if (vUv.z > 0.5) {
            k += 0.30 * thru - 0.10 * smoothstep(0.25, 0.0, vUv.x);
            float s = vUv.x, ch = vUv.y;
#ifdef OO
            // 雨覆い三段、風切羽。羽の一枚ずつに軸と陰
            float w = fwidth(s) + 0.0001;
            float row = ch < 0.16 ? 0.0 : ch < 0.30 ? 1.0 : ch < 0.44 ? 2.0 : 3.0;
            float n_ = row < 2.5 ? 34.0 - 4.0 * row : 26.0;
            float x = s * n_ + 0.5 * row - (row > 2.5 ? (ch - 0.44) * 2.2 * s : 0.0), f = fract(x) - 0.5, id = floor(x) + 31.0 * row;
            float v0 = row < 2.5 ? fract((ch - 0.02) / 0.14) : (ch - 0.44) / 0.56;
            // 羽先は丸く、隙間から下の段がのぞく
            float tip = row > 2.5 ? 1.0 - 1.5 * f * f * (1.0 + 2.0 * s) - 0.10 * fract(sin(id * 12.9) * 437.5) : 2.0;
            if (row > 2.5 && v0 > tip) discard;
            if (row > 2.5 && s > 0.62 && abs(f) > 0.5 - 0.34 * (s - 0.62) * v0 * 2.6) discard;
            k -= 0.16 * smoothstep(0.30, 0.5, abs(f)) + 0.10 * (1.0 - v0) * (row > 0.5 ? 1.0 : 0.0);
            k += 0.10 * smoothstep(0.07, 0.02, abs(f)) * (row > 2.5 ? 1.0 : 0.3) + 0.05 * (fract(sin(id * 7.7) * 91.7) - 0.5);
#else
            // 小さな鷺: 後ろの縁が指のように割れる
            if (ch > 0.99 - 0.30 * abs(fract(s * 6.0) - 0.5) * smoothstep(0.25, 0.9, s)) discard;
            k -= 0.10 * smoothstep(0.55, 1.0, ch);
#endif
        }
        k = clamp(k, 0.0, 1.0) * 3.0;
        vec3 c0 = vec3(0.36, 0.47, 0.56), c1 = vec3(0.66, 0.75, 0.79), c2 = vec3(0.92, 0.93, 0.90), c3 = vec3(1.0, 0.985, 0.94);
        c = k < 1.0 ? mix(c0, c1, k) : k < 2.0 ? mix(c1, c2, k - 1.0) : mix(c2, c3, k - 2.0);
#ifdef OO
        if (vUv.z < 0.5) {
            // 胸の蓑毛
            float a = atan(vLoc.x, vLoc.y) * 5.6, row = vLoc.z * 9.0, id = floor(row), f = abs(fract(a + 0.5 * id + 0.6 * fract(sin(id * 7.1) * 43.7)) - 0.5), g = fract(row + 1.3 * f * f);
            c *= 1.0 - (0.09 * smoothstep(0.30, 0.5, f) + 0.12 * smoothstep(0.30, 0.0, g)) * step(vLoc.z, 0.36);
        }
#endif
    } else if (vUv.z < 2.5) c = mix(vec3(0.30, 0.22, 0.10), vec3(0.95, 0.70, 0.22), 0.5 + 0.5 * up);
    else if (vUv.z < 3.5) c = vec3(0.27, 0.29, 0.27) * (1.0 + 0.6 * max(up, 0.0));
    else if (vUv.z < 4.5) c = vec3(0.05, 0.05, 0.07);
    else {
        float k = vUv.y;
        c = mix(vec3(0.10, 0.20, 0.14), mix(vec3(0.34, 0.54, 0.20), vec3(0.74, 0.84, 0.42), k), k) + vec3(0.30, 0.34, 0.10) * thru * k;
    }
    if (vErode > 0.0) {
        float e = texture(Tiles, vec3(vLoc.xz * 1.3 + vLoc.y * 0.7 + vSeed, NoiseLayer)).b;
        if (e < vErode * 1.04) discard;
        c = mix(c, vec3(1.0, 0.99, 0.95), smoothstep(0.12, 0.0, e - vErode * 1.04));
    }
    vec3 world = texture(LightMap, (vLight + 0.5) / 16.0).rgb;
    // 夜でも白鷺は白い。空の舞台の明るさを、羽が受ける
    c *= max(mix(world, vec3(max(world.r, max(world.g, world.b))), 0.35), vec3(0.76, 0.81, 0.88)) * 1.04 + 0.05;
    c = mix(c, Kasumi, haze);
    o = vec4(c, 1.0);
}
