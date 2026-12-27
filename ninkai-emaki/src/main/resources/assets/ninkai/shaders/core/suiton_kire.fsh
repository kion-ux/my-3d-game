#version 330 core
// 白糸千条: 何本もの糸の線で世界を切り分け、切れた絵を線に沿ってずらす。線の際には濡れた白が一筋
in vec2 uv;
uniform sampler2D Scene;
uniform vec4 Lines[6];   // 線の両端（画面 0..1）
uniform vec4 Shifts[6];  // ずれ（高さ比）, 効く幅（高さ比）, 白さ, 未使用
uniform float Count;
uniform float Aspect;
layout(location = 0) out vec4 o;
void main() {
    vec2 k = vec2(Aspect, 1.0), p = uv * k;
    float white = 0.0, shade = 0.0;
    int n = int(Count + 0.5);
    for (int i = 0; i < n; i++) {
        vec2 a = Lines[i].xy * k, d = Lines[i].zw * k - a;
        float len = max(length(d), 1e-4);
        d /= len;
        float t = dot(p - a, d) / len, s = dot(p - a, vec2(-d.y, d.x));
        float ends = smoothstep(-0.05, 0.12, t) * smoothstep(1.05, 0.88, t), w = ends * smoothstep(Shifts[i].y, Shifts[i].y * 0.2, abs(s));
        white = max(white, Shifts[i].z * exp(-abs(s) * 620.0) * ends);
        shade += ends * exp(-abs(s) * 70.0) * sign(s) * min(1.0, abs(Shifts[i].x) * 60.0);
        p -= d * sign(s) * Shifts[i].x * w;
    }
    vec3 c = texture(Scene, clamp(p / k, vec2(0.002), vec2(0.998))).rgb;
    c *= 1.0 + 0.22 * clamp(shade, -1.0, 1.0);
    o = vec4(mix(c, vec3(0.93, 0.98, 1.0), clamp(white, 0.0, 1.0)), 1.0);
}
