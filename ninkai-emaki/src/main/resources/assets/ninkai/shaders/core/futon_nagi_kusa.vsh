#version 330 core
// 凪の野の芒。1株が1インスタンス。風の時計が止まれば、靡いた形のまま止まる。UE=斬り口より上の部分（ずれて、落ちて、帰ってきた風に飛ぶ）
layout(location = 0) in vec3 Pos;   // x=幅の側(-1..1) y=根元からの割合 z=葉の番号
layout(location = 1) in vec3 Nrm;   // xz=葉の出る向き y=丈の割合
layout(location = 2) in vec4 Uv;    // u, v, 0=葉 1=穂, 根元の離れ
layout(location = 3) in vec4 I0;    // 根元, 丈
layout(location = 4) in vec4 I1;    // 向き, 種, 明るさ(ブロック+空*16), 穂があるか
layout(location = 5) in vec4 I2;    // 色, 芽吹きの遅れ
uniform mat4 ViewProj;
uniform vec3 Off;
uniform float WindT;
uniform vec4 Wind;    // xz=向き z=靡きの大きさ w=うねり
uniform vec4 Kiri;    // 斬り口の高さ, 落ち始めてからの tick(負=まだ), 風が帰ってからの tick(負=まだ), 枯れ 0..1
uniform float Birth;  // 芽吹いてからの tick
uniform float Yoke;   // カメラの鼻先で葉を畳む半径
out vec3 vPos;
out vec3 vNrm;
out vec2 vUv;
out vec2 vLight;
out vec3 vTint;
out float vH;
out float vKind;
out float vSeed;

vec3 blade(float v, float h, vec2 dir, float back) {
    vec2 root = I0.xz;
    float along = dot(root, Wind.xy), across = dot(root, vec2(-Wind.y, Wind.x));
    // 野を渡る大きな波と、葉ごとの細かい震え
    float gust = 0.5 + 0.5 * sin(WindT * 0.16 - along * 0.33 + 0.9 * sin(across * 0.17 + WindT * 0.03) + I1.y);
    float shiver = sin(WindT * 0.9 + I1.y * 50.0 + Pos.z * 2.1) * 0.05;
    vec2 lean = dir * (0.30 + 0.22 * back) + Wind.xy * Wind.z * (0.30 + Wind.w * gust + shiver);
    float b = v * v * (0.62 + 0.38 * v);
    vec3 p = vec3(0.0);
    p.xz = lean * b * h;
    p.y = v * h * (1.0 - 0.34 * min(dot(lean, lean), 1.4) * v);
    return p;
}

void main() {
    float g = clamp((Birth - I2.w) / 9.0, 0.0, 1.0) - 1.0;
    float grow = 1.0 + g * g * (2.3 * g + 1.3);
    float h = I0.w * Nrm.y * grow * (1.0 - smoothstep(0.0, 1.0, Kiri.w * 1.5 - 0.5 * I1.y));
    float cy = cos(I1.x), sy = sin(I1.x);
    vec2 dir = mat2(cy, sy, -sy, cy) * Nrm.xz;
    vec2 side = normalize(vec2(-dir.y, dir.x) + 0.0001);
    vKind = Uv.z;
    float r1 = fract(I1.y * 7.31 + Pos.z * 0.37), r2 = fract(I1.y * 13.7 + Pos.z * 0.61), r3 = fract(I1.y * 29.3 + Pos.z * 0.17);
    float ear = Uv.z > 0.5 ? 1.0 : 0.0;
    vec3 p = blade(Pos.y, h, dir, r1);
    vec3 tang = normalize(blade(min(Pos.y + 0.05, 1.12), h, dir, r1) - p + vec3(0.0, 0.0001, 0.0));
    float w = ear > 0.5 ? 0.085 : 0.034 * (1.0 - 0.86 * Pos.y * Pos.y);
    // 遠い草は細くなりすぎて消えるので、少し太らせる
    vec3 base = vec3(I0.x, I0.y, I0.z) + vec3(dir.x, 0.0, dir.y) * Uv.w;
    float far = length(base + Off);
    w *= 1.0 + 0.030 * max(far - 8.0, 0.0);
    // 面がカメラを向くように、幅の向きを少し寄せる
    vec3 toCam = normalize(-(base + Off + vec3(0.0, 0.8, 0.0)));
    vec3 wide = normalize(mix(vec3(side.x, 0.0, side.y), normalize(cross(tang, toCam)), 0.65));
    p += wide * Pos.x * w * (ear > 0.5 ? grow : 1.0);
    vH = p.y;
    vec3 n = normalize(cross(wide, tang));
    if (ear > 0.5 && I1.w < 0.5) { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); return; }
#ifdef UE
    float cut = Kiri.x;
    if (I0.w * Nrm.y < cut * 1.02) { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); return; }
    vec3 c = blade(min(cut / max(h * 0.93, 0.01), 1.0), h, dir, r1);
    vec3 q = p - c;
    float t = max(Kiri.y - 1.5 * r1, 0.0), k = max(Kiri.z - far * 0.045 - 2.0 * r3, 0.0);
    if (Kiri.z < 0.0) k = 0.0;
    // 一. 同じ高さで、すっとずれて落ちる
    vec3 slide = vec3(-Wind.y, 0.0, Wind.x) * (0.10 + 0.08 * r2) * min(t, 3.0) * 0.4;
    float drop = min(0.030 * t * t, cut - 0.06 - 0.10 * r2);
    vec3 axis = normalize(vec3(-dir.y, 0.0, dir.x) + 0.001);
    float an = 1.45 * smoothstep(0.0, 1.0, drop / cut) * (0.7 + 0.5 * r3);
    vec3 off = slide + vec3(0.0, -drop, 0.0);
    // 二. 帰ってきた風に、まとめてさらわれる
    float e = (1.0 - exp(-k * 0.045)) / 0.045, tum = k * (0.18 + 0.30 * r2);
    off += vec3(Wind.x, 0.0, Wind.y) * e * (0.62 + 0.55 * r1) + vec3(-Wind.y, 0.0, Wind.x) * sin(k * 0.13 + r2 * 6.28) * min(k * 0.10, 1.4);
    off.y += (1.0 - exp(-k * 0.06)) * (1.6 + 4.2 * r3) - 0.0022 * k * k * (0.5 + r2) + sin(k * 0.21 + r1 * 9.0) * min(k * 0.03, 0.5);
    an += tum;
    float s1 = sin(an), c1 = cos(an);
    q = q * c1 + cross(axis, q) * s1 + axis * dot(axis, q) * (1.0 - c1);
    n = n * c1 + cross(axis, n) * s1 + axis * dot(axis, n) * (1.0 - c1);
    q *= 1.0 - smoothstep(34.0, 62.0, k + 20.0 * r2);
    p = c + off + q;
    p.y = max(p.y, 0.03);
#endif
    vPos = base + p + Off;
    vNrm = n;
    vUv = Uv.xy;
    vTint = I2.rgb;
    vSeed = fract(I1.y * 3.7 + Pos.z * 0.29);
    float l = I1.z;
    vLight = vec2(floor(mod(l, 16.0)), floor(l / 16.0));
    // カメラの鼻先の葉は畳む（見通しを塞がない）
#ifdef UE
    vPos = mix(base + c + off + Off, vPos, smoothstep(1.4, 4.6, length(base + c + off + Off)));
#endif
    vPos = mix(base + Off, vPos, smoothstep(Yoke * 0.4, Yoke, length((base + Off).xz)) * (Yoke > 2.0 ? 0.8 : 1.0) + (Yoke > 2.0 ? 0.2 : 0.0));
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
