#version 330 core
// 星の水鏡。どこまでも浅い、波ひとつない水。空と立つ者は別の紙（Mirror）に逆さに描いてあり、足音の輪だけがそれを崩す
in vec3 rel;
in vec2 w;
in vec4 c;
uniform sampler2D Mirror;
uniform vec2 ScreenSize;
uniform vec4 Toki;     // 時刻(秒), 映り 0..1, さざ波, 闇 0..1
uniform vec3 Ue;       // 空の色: 天頂・中・沖
uniform vec3 Naka;
uniform vec3 Oki;
uniform vec3 Fukasa;   // 水の底の色
uniform vec4 Hikari;   // 輪の光の色, 強さ
uniform vec4 Wa[32];   // 輪: 中心の東・南, 半径, 強さ
uniform int WaN;
layout(location = 0) out vec4 o;

float hash12(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1, 0)), f.x), mix(hash12(i + vec2(0, 1)), hash12(i + vec2(1, 1)), f.x), f.y);
}
vec3 sora(float e) {
    return e > 0.22 ? mix(Naka, Ue, smoothstep(0.22, 0.85, e)) : mix(Oki, Naka, smoothstep(-0.02, 0.22, e));
}

void main() {
    float dist = length(rel);
    vec3 view = rel / dist;
    float chikai = 1.0 / (1.0 + dist * 0.045);
    // 息のような、ゆるいうねり
    float t = Toki.x;
    vec2 n = (vec2(vnoise(w * 0.42 + t * 0.10), vnoise(w * 0.42 + 17.0 - t * 0.08)) - 0.5) * 0.020 + (vec2(vnoise(w * 1.7 - t * 0.21), vnoise(w * 1.7 + 9.0 + t * 0.17)) - 0.5) * 0.010;
    n *= Toki.z * chikai;
    // 足音の輪。前の一筋が明るく、後ろに細い二筋がつづく
    float crest = 0.0, kage = 0.0;
    for (int i = 0; i < WaN; i++) {
        vec2 d = w - Wa[i].xy;
        float r = length(d), u = (r - Wa[i].z) * 3.1;
        if (abs(u) > 6.0) continue;
        float g = exp(-u * u * (u > 0.0 ? 1.7 : 0.16)), s = Wa[i].w;
        n += d / max(r, 0.05) * cos(u * 2.3) * g * s * 0.22 * chikai;
        crest += max(0.0, cos(u * 2.3)) * g * s;
        kage += max(0.0, -cos(u * 2.3)) * g * s;
    }
    vec3 m0 = reflect(view, normalize(vec3(n.x, 1.0, n.y)));
    vec3 sky = sora(clamp(m0.y, 0.0, 1.0));
    // 映り。輪で砕け、遠いほど縦に伸びる
    vec2 uv = gl_FragCoord.xy / ScreenSize, k = vec2(n.x * 0.9 + n.y * 0.25, abs(n.y) * 0.35 + n.y * 0.9) * 0.55;
    vec4 m = vec4(0.0);
    for (int i = 0; i < 4; i++) {
        float s = (float(i) - 1.5) * 0.0011 * (0.4 + Toki.z);
        m += texture(Mirror, clamp(uv + k * (0.7 + 0.2 * float(i)) + vec2(0.0, s), 0.001, 0.999));
    }
    m *= 0.25;
    float a = clamp(m.a, 0.0, 1.0);
    vec3 up = sky * (1.0 - a) + m.rgb * Toki.y;
    // 真下ほど底が透け、沖ほど鏡になる
    float f = mix(0.60, 0.985, pow(1.0 - clamp(-view.y, 0.0, 1.0), 1.7));
    vec3 col = mix(Fukasa, up, max(f, a * 0.84));
    // 輪の光
    col += Hikari.rgb * Hikari.a * crest * mix(0.42, 1.0, Toki.w) * (0.35 + 0.65 * chikai);
    col *= 1.0 - 0.35 * clamp(kage, 0.0, 1.0) * (1.0 - Toki.w);
    // 沖は霞に消える
    col = mix(col, Oki, smoothstep(44.0, 128.0, dist) * (1.0 - 0.75 * Toki.w));
    // 満ちてくる縁。細い光の筋が先を走る
    float edge = c.a;
    float fuchi = smoothstep(0.0, 0.35, edge + (vnoise(w * 0.8) - 0.5) * 0.5);
    col += Hikari.rgb * (1.0 - smoothstep(0.35, 0.9, edge)) * 0.35;
    o = vec4(col, clamp(edge * 4.0, 0.0, 1.0) * fuchi);
}
