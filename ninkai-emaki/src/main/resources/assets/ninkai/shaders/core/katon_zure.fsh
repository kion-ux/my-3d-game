#version 330 core
// 陽炎斬り: 線をはさんで、世界が線の向きへ少しだけずれる。遠いほど元に戻り、線の端で消える
in vec2 uv;
uniform sampler2D Scene;
uniform vec4 Line;      // 線の両端（画面 0..1）
uniform vec4 Shift;     // ずれ（高さ比）, 効く幅（高さ比）, 線の熱 0..1, 縦横比
layout(location = 0) out vec4 o;
void main() {
    vec2 k = vec2(Shift.w, 1.0), a = Line.xy * k, b = Line.zw * k, p = uv * k, d = b - a;
    float len = max(length(d), 1e-4);
    d /= len;
    float t = dot(p - a, d) / len, s = dot(p - a, vec2(-d.y, d.x));
    float ends = smoothstep(0.0, 0.16, t) * smoothstep(1.0, 0.84, t), w = ends * smoothstep(Shift.y, Shift.y * 0.25, abs(s));
    if (w < 0.002) discard;
    vec2 q = (p - d * sign(s) * Shift.x * w) / k;
    vec3 c = texture(Scene, clamp(q, vec2(0.002), vec2(0.998))).rgb;
    // 切り口: 上の面は照り、下の面は沈む
    float cut = exp(-abs(s) * 90.0) * ends;
    c *= 1.0 + 0.35 * cut * sign(s);
    c = mix(c, vec3(1.0, 0.86, 0.55), Shift.z * exp(-abs(s) * 420.0) * ends);
    o = vec4(c, 1.0);
}
