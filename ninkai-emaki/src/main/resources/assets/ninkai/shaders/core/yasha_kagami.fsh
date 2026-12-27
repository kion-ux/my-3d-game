#version 330 core
// 雨鏡。浅く張った水に、空の明るみと、立つ者の姿が逆さに映る。輪は Flow で進み、止まり、逆さに縮む
in vec3 rel;
in vec2 w;
in vec4 c;
uniform sampler2D Mirror;
uniform vec2 ScreenSize;
uniform vec4 Flow;     // 雨の進み, 雨の勢い 0..1, 時間(秒), 映り 0..1
uniform float Calm;    // 0=波ひとつない鏡
uniform float Stars;   // 映る星
uniform vec3 Horizon;
uniform vec3 Zenith;
uniform vec4 Wave;     // 一刀の輪: 中心(w), 半径, 強さ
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

// 雨粒の輪。升ごとに一粒、寿命ごとに落ちる所を変える
vec3 rings(vec2 p, float size, float salt) {
    vec3 sum = vec3(0.0);
    vec2 q = p / size, base = floor(q);
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 k = base + vec2(x, y);
        float h = hash12(k + salt), t = Flow.x * 0.055 + h * 7.0, n = floor(t), a = t - n;
        if (hash12(k * 1.7 + n + salt) > 0.30 + 0.62 * Flow.y) continue;
        vec2 at = k + 0.2 + 0.6 * vec2(hash12(k + n * 3.1 + salt), hash12(k.yx + n * 5.7 + salt)), d = q - at;
        float r = length(d), front = a * 0.85, u = (r - front) * size * 26.0;
        float v = exp(-u * u * 0.55) * (1.0 - a) * (1.0 - a);
        sum.xy += d / max(r, 1e-3) * v * cos(u * 1.6);
        sum.z += v;
    }
    return sum;
}

void main() {
    float dist = length(rel);
    vec3 view = rel / dist;
    float fade = 1.0 / (1.0 + dist * 0.10);
    vec3 a = rings(w, 1.15, 3.0), b = rings(w + 0.37, 0.62, 19.0) * 0.6;
    vec2 n = (a.xy + b.xy) * 0.20 * fade;
    float crest = a.z + b.z;
    // ゆるいうねり
    n += (vec2(vnoise(w * 0.9 + Flow.z * 0.11), vnoise(w * 0.9 + 17.0 - Flow.z * 0.09)) - 0.5) * 0.030;
    n *= Calm;
    crest *= Calm;
    // 一刀が水面を走る
    vec2 wd = w - Wave.xy;
    float wr = length(wd), wu = (wr - Wave.z) * 2.4, wv = exp(-wu * wu) * Wave.w;
    n += wd / max(wr, 1e-3) * wv * 0.35;

    vec3 r = reflect(view, normalize(vec3(n.x, 1.0, n.y)));
    float e = clamp(r.y, 0.0, 1.0);
    vec2 cp = r.xz / (0.18 + r.y) * 1.3;
    float cloud = vnoise(cp * 1.4 + Flow.z * 0.02) * 0.6 + vnoise(cp * 3.7) * 0.4;
    vec3 sky = mix(Horizon, Zenith, smoothstep(0.0, 0.55, e)) * mix(0.62 + 0.76 * cloud, 1.0, Stars * 0.8);
    if (Stars > 0.01) {
        vec2 sp = r.xz / (0.35 + r.y) * 15.0, sc = floor(sp), sf = fract(sp) - 0.2 - 0.6 * vec2(hash12(sc + 3.0), hash12(sc.yx + 8.0));
        float sh = hash12(sc + 41.0), big = step(0.975, sh);
        sky += vec3(0.80, 0.92, 1.0) * step(0.90, sh) * smoothstep(0.09 + 0.09 * big, 0.0, length(sf)) * (0.55 + 0.9 * big) * (0.75 + 0.25 * sin(Flow.z * 2.0 + sh * 90.0)) * Stars * smoothstep(0.02, 0.2, r.y);
    }
    // 映り。遠いほど縦に揺らぐ
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec4 m = vec4(0.0);
    for (int i = 0; i < 4; i++) {
        float s = (float(i) - 1.5) * 0.0022 * Calm;
        m += texture(Mirror, clamp(uv + vec2(n.x * 0.10 + s * 0.4, n.y * 0.16 + s), 0.001, 0.999));
    }
    m *= 0.25 * Flow.w;
    vec3 up = mix(sky, m.rgb / max(m.a, 1e-3) * 0.82, clamp(m.a, 0.0, 1.0) * 0.92);
    float f = mix(0.30, 0.94, pow(1.0 - clamp(-view.y, 0.0, 1.0), 2.2));
    vec3 deep = vec3(0.020, 0.036, 0.052) + Zenith * 0.22;
    f = mix(f, max(f, 0.72), Stars);
    vec3 col = mix(deep, up, max(f, clamp(m.a, 0.0, 1.0) * 0.72));
    col += Horizon * (crest * 0.55 * fade + wv * 0.8);
    // 岸は、草の低い所へ舌のようにしみ込む
    float edge = c.a + (vnoise(w * 0.55) * 0.55 + vnoise(w * 1.9 + 5.0) * 0.30 + vnoise(w * 6.0) * 0.15 - 0.5) * 0.85;
    float k = smoothstep(0.30, 0.46, edge);
    // 水ぎわに細い照り
    col += Horizon * 0.35 * k * (1.0 - smoothstep(0.42, 0.56, edge));
    o = vec4(col, k * mix(0.70, 0.96, f) * c.r);
}
