#version 330 core
// 光の粉。結晶の形のまま生まれ、ふわりと開いて、いつまでも漂う
layout(location = 0) in vec4 Moto;  // 結晶の座標 xy, 種, 大きさ
layout(location = 1) in vec4 Sei;   // 寿命, 上がり, 色, 遅れ
layout(location = 2) in vec2 Sumi;  // 四隅
uniform mat4 ViewProj;
uniform vec3 Shin, Hi, Migi, Ue;
uniform vec4 Mawari;
uniform vec4 Kona;                  // 粉になってから, 画面の高さ（投影の倍率つき）, 全体の濃さ, 下の限り（芯から）
out vec2 vSumi;
out vec4 vCol;

void main() {
    float t = Kona.x - Sei.w * 5.0;
    vSumi = Sumi;
    vCol = vec4(0.0);
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    if (t <= 0.0 || t > Sei.x) return;
    vec2 xz = vec2(Mawari.x * Moto.x - Mawari.y * Moto.y, Mawari.y * Moto.x + Mawari.x * Moto.y);
    float s = Moto.z * 6.2831853, open = 1.0 - exp(-t * 0.10);
    // 初めの一拍は形のまま浮き、それから大きくほどける
    vec3 p = vec3(xz.x, 0.0, xz.y) * Mawari.z + vec3(xz.x, 0.0, xz.y) * open * (1.2 + 2.2 * fract(Moto.z * 7.3));
    p.y += Sei.y * open * 3.4 - 0.016 * t * (0.5 + fract(Moto.z * 13.7));
    float sway = min(1.0, t / 30.0);
    p += sway * vec3(sin(t * 0.021 + s) + 0.5 * sin(t * 0.053 + s * 3.0), 0.45 * sin(t * 0.034 + s * 2.0), cos(t * 0.024 + s * 1.7)) * (0.4 + 0.02 * min(t, 120.0));
    // 長く漂う粒は、落ちきる前に上から生まれ直す
    float tall = 9.0, y = p.y - Kona.w, wrap = 1.0;
    if (y < 0.0) {
        float m = mod(y, tall);
        wrap = smoothstep(0.0, 1.0, m) * smoothstep(tall, tall - 1.5, m);
        p.y = Kona.w + m;
    }
    vec3 at = Shin + p;
    vec4 c = ViewProj * vec4(at, 1.0);
    if (c.w < 0.15) return;
    // きらめき: ひと粒ずつ、日を返す角度になった一瞬だけ光る
    float w = 0.10 + 0.16 * fract(Moto.z * 31.0), g = pow(max(0.0, sin(t * w + s * 5.0)), 22.0), early = exp(-t * 0.055);
    float fade = min(1.0, t * 0.8) * smoothstep(Sei.x, Sei.x * 0.7, t) * wrap;
    float a = (0.10 + 0.95 * g + 0.75 * early) * fade * Kona.z, size = Moto.w * (0.55 + 0.9 * g + 0.5 * early);
    float px = size * Kona.y / c.w;
    if (px < 1.3) {
        a *= max(px / 1.3, 0.25);
        size *= 1.3 / px;
    }
    a *= smoothstep(0.3, 1.6, c.w);
    vec3 hue = 0.5 + 0.5 * cos(6.2831853 * (Sei.z + 0.9 * dot(normalize(at), Hi) + vec3(0.0, 0.33, 0.67)));
    vCol = vec4(mix(vec3(0.86, 0.96, 1.0), hue, 0.25 + 0.45 * g) * a, 1.0);
    gl_Position = ViewProj * vec4(at + (Migi * Sumi.x + Ue * Sumi.y) * size * 2.2, 1.0);
}
