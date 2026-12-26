#version 330 core
// 竜巻に巻かれる瓦礫（本物のブロックの絵を貼った箱）。軌道も、柱が崩れた後の落下も、時刻の式だけで決まる
#moj_import <ninkai:futon_tatsu.glsl>
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
layout(location = 3) in vec4 I0;    // 軌道の半径の倍率, 始めの高さ 0..1, 始めの角度, 回る速さ
layout(location = 4) in vec4 I1;    // 塊の中での位置, 大きさ
layout(location = 5) in vec4 I2;    // 絵の u, v, 1枚の幅, 種（同じ塊は同じ）
uniform mat4 ViewProj;
uniform vec3 Off;
uniform float Now;      // 触れてからの tick
uniform vec4 Kuzure;    // 崩れ始めてからの tick（負=まだ）, 上まで崩れる tick, 昇る速さ, 地面の高さの補正
uniform vec2 LightOne;

out vec3 vPos;
out vec3 vNrm;
out vec2 vUv;
out float vShade;

mat3 rot(vec3 ax, float a) {
    float c = cos(a), s = sin(a), t = 1.0 - c;
    return mat3(t * ax.x * ax.x + c, t * ax.x * ax.y + s * ax.z, t * ax.x * ax.z - s * ax.y, t * ax.x * ax.y - s * ax.z, t * ax.y * ax.y + c, t * ax.y * ax.z + s * ax.x, t * ax.x * ax.z + s * ax.y, t * ax.y * ax.z - s * ax.x, t * ax.z * ax.z + c);
}
vec3 orbit(float t, float h) {
    float r = mix(Katachi.z, Katachi.w, pow(h, 1.55)) * I0.x + 0.6;
    float a = I0.z + I0.w * t;
    vec2 s = sway(h);
    return vec3(cos(a) * r + s.x, h * Katachi.x, sin(a) * r + s.y);
}

void main() {
    float seed = I2.w, H = Katachi.x;
    float t = T, late = 12.0 * seed;
    // 足もとから巻き上げられ、昇り切ると外へ抜けて、また足もとから
    float climb = Kuzure.z * (0.7 + 0.6 * fract(seed * 7.3));
    float hh = fract(I0.y + climb * t);
    float born = smoothstep(late, late + 10.0, Now);
    float h = hh * 0.94;
    float size = born * smoothstep(0.0, 0.05, hh) * smoothstep(1.0, 0.93, hh);
    // 崩れ: 下から順に、支えを失って落ちる
    float drop = Kuzure.x - h * Kuzure.y;
    float spin = t * (0.05 + 0.13 * fract(seed * 3.7)) + seed * 40.0;
    vec3 c;
    float rest = 0.0;
    if (Kuzure.x > 0.0 && drop > 0.0) {
        float t0 = t - drop, h0 = fract(I0.y + climb * t0) * 0.94;
        vec3 p = orbit(t0, h0), v = (orbit(t0 + 0.5, h0) - orbit(t0 - 0.5, h0));
        v.xz *= 0.75;
        v.y = 0.12;
        float g = 0.062, land = (v.y + sqrt(max(0.0, v.y * v.y + 2.0 * g * max(p.y - 0.3, 0.0)))) / g;
        float f = min(drop, land);
        c = p + v * f - vec3(0.0, 0.5 * g * f * f, 0.0);
        // 一度だけ弾む
        float b = drop - land;
        if (b > 0.0) {
            c.y = 0.2 + max(0.0, 0.16 * b - 0.02 * b * b);
            c.xz += v.xz * 0.35 * min(b, 8.0);
            rest = b;
        }
        spin = t0 * (0.05 + 0.13 * fract(seed * 3.7)) + seed * 40.0 + 0.16 * (f + min(max(b, 0.0), 8.0) * 0.5);
        size = born * smoothstep(0.0, 0.05, h0 / 0.94) * smoothstep(1.0, 0.93, h0 / 0.94);
        // 塊はほどけながら落ちる
        size *= 1.0 - smoothstep(26.0 + 20.0 * fract(seed * 11.0), 52.0, rest);
    } else c = orbit(t, h);
    vec3 ax = normalize(vec3(fract(seed * 13.1) - 0.5, 0.6, fract(seed * 5.9) - 0.5));
    mat3 R = rot(ax, spin);
    // 塊はほどけながら落ちる。欠片ごとに別の向きへ
    float loose = Kuzure.x > 0.0 ? clamp(drop - rest, 0.0, 40.0) : 0.0, own = fract(dot(I1.xyz, vec3(12.99, 78.23, 37.72)) + seed * 9.0);
    vec3 away = (vec3(own, fract(own * 7.13), fract(own * 17.7)) - 0.5) * 0.11 * loose;
    mat3 Q = rot(normalize(away + vec3(0.01, 0.02, 0.0)), loose * 0.13 * (own - 0.3)) * R;
    vec3 p = c + R * I1.xyz * size + away * vec3(1.0, smoothstep(5.0, 0.0, rest), 1.0) + Q * Pos * I1.w * size;
    // カメラの鼻先をかすめる物は小さくする
    p = mix(c, p, smoothstep(2.2, 5.0, length(c + Off)));
    vNrm = Q * Nrm;
    vPos = p + Off;
    vUv = I2.xy + Uv.xy * I2.z;
    vShade = h;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
