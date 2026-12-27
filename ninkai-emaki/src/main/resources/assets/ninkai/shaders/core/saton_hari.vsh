#version 330 core
// 玻璃の原。KUSA=硝子の草花と木（1株が1インスタンス）。YUKA=溶けた砂と硝子の床（箱の中で、地形の奥行きから場所を割り出す）
uniform mat4 ViewProj;
uniform vec3 Off;       // 原点 - カメラ
#ifdef YUKA
layout(location = 0) in vec3 Pos;
void main() {
    gl_Position = ViewProj * vec4(Pos * vec3(24.0, 9.0, 24.0) + Off, 1.0);
}
#else
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec3 Mid;
layout(location = 3) in vec4 Ex;    // 面の種, 色味, 根からの高さ, 厚み
layout(location = 4) in vec4 I0;    // 根, 大きさ
layout(location = 5) in vec4 I1;    // 向き, 生まれる時, 種, 光
layout(location = 6) in vec4 I2;    // 傾き xz, 色味のずれ, 折り取られる時（0=なし）
uniform float Age;
uniform float Nobi;     // 伸びきるまでの tick
uniform float Take;     // 形の高さ
uniform vec4 Oto;       // 一音: 中心 xz, 始まり, 速さ
uniform vec3 Wind;      // 向き xz, 強さ

out vec3 vPos;
out vec3 vNrm;
out vec2 vLight;
out float vHeat;
out float vFlash;
out float vBroken;
flat out vec2 vSeed;
out float vTint;
out float vThick;
out float vHigh;

float back(float t) { t = clamp(t, 0.0, 1.0) - 1.0; return 1.0 + t * t * (2.6 * t + 1.6); }

vec3 bend(vec3 p, float t, float cool, float seed) {
    float up = clamp(p.y / Take, 0.0, 1.0), k = clamp(t / Nobi, 0.0, 1.0);
    // 下から順に開く。冷めるまでは飴のように揺れる
    float open = smoothstep(up * 0.62, up * 0.62 + 0.38, k);
    p.xz *= mix(0.12, 1.0, open) * (1.0 + 0.10 * sin(open * 3.1416));
    p.y *= back(k * 1.05) * mix(0.35, 1.0, smoothstep(0.0, 0.5, k));
    float yaw = I1.x, c = cos(yaw), s = sin(yaw);
    p.xz = mat2(c, s, -s, c) * p.xz;
    float soft = (1.0 - cool) * 0.30;
    p.xz += up * up * Take * (I2.xy + soft * vec2(sin(t * 0.55 + seed * 30.0), cos(t * 0.47 + seed * 50.0)));
    float wave = sin(Age * 0.17 - dot(I0.xz, Wind.xy) * 0.35 + seed * 2.0);
    p.xz += up * up * Take * Wind.z * (Wind.xy * (0.035 + 0.05 * wave) + 0.012 * vec2(sin(Age * 1.9 + seed * 80.0), cos(Age * 1.7 + seed * 60.0)));
    return p * I0.w + I0.xyz;
}

vec3 turn(vec3 v, vec3 a, float w) { float c = cos(w), s = sin(w); return v * c + cross(a, v) * s + a * dot(a, v) * (1.0 - c); }

void main() {
    float seed = I1.z, t = Age - I1.y;
    if (t <= 0.0 || (I2.w > 0.0 && Age > I2.w)) { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); return; }
    float up = clamp(Ex.z / Take, 0.0, 1.0);
    float since = t - Nobi * (0.25 + 0.75 * up);
    float cool = 1.0 - exp(-max(since, 0.0) / 6.5);
    vec3 p = bend(Pos, t, cool, seed), n = Nrm;
    float yaw = I1.x, cy = cos(yaw), sy = sin(yaw);
    n.xz = mat2(cy, sy, -sy, cy) * n.xz;
    vec2 from = I0.xz - Oto.xy;
    float hit = Age - Oto.z - length(from) / Oto.w - up * Take * I0.w * 0.10 - seed * 0.8;
    vBroken = 0.0;
    vFlash = 0.0;
    if (hit > 0.0) {
        vec3 c = bend(Mid, t, cool, seed);
        float r1 = fract(Ex.x * 91.7 + seed * 13.1), r2 = fract(Ex.x * 37.3 + seed * 71.9), r3 = fract(Ex.x * 173.1 + seed * 5.7);
        vec3 axis = normalize(vec3(r1, r2, r3) - 0.5 + 1e-3);
        float w = hit * (0.22 + 0.55 * r2) * exp(-hit * 0.010) + 0.0;
        vec3 v0 = vec3(normalize(from + 1e-3) * (0.05 + 0.17 * r1), 0.05 + 0.27 * r3 * r3).xzy + (vec3(r2, r3, r1) - 0.5) * vec3(0.16, 0.05, 0.16);
        float e = (1.0 - exp(-hit * 0.045)) / 0.045;
        vec3 fly = c + v0 * e - vec3(0.0, 0.0060 * hit * hit * (0.6 + 0.8 * r2), 0.0);
        float floor_ = I0.y + 0.03 + 0.05 * r1, rest = step(fly.y, floor_);
        fly.y = max(fly.y, floor_);
        float grow = (0.86 - 0.18 * smoothstep(0.0, 6.0, hit)) * (1.0 - smoothstep(26.0, 50.0, hit + r3 * 14.0));
        p = fly + turn(p - c, axis, w) * grow * vec3(1.0, mix(1.0, 0.25, rest), 1.0);
        n = turn(n, axis, w);
        vFlash = exp(-hit * 0.55);
        vBroken = 1.0;
    }
    vPos = p + Off;
    vNrm = n;
    vHeat = exp(-max(since + Nobi * 0.12, 0.0) / 7.0);
    vLight = vec2(floor(mod(I1.w, 16.0)), floor(I1.w / 16.0));
    vSeed = vec2(Ex.x, seed);
    vTint = clamp(Ex.y + I2.z * step(0.3, Ex.y), 0.0, 1.0);
    vThick = Ex.w;
    vHigh = up;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
#endif
