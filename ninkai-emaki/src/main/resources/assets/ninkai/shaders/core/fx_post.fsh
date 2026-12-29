#version 330 core
// 画面全体の演出。使っていない項目は 0 で素通りする。GUI の前、手の後に1回だけ掛かる。
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform sampler2D SceneColor;
uniform sampler2DArray Tiles;
uniform float NoiseLayer;
uniform float Time;
uniform vec4 Flash;      // rgb, 量
uniform vec4 Vignette;   // rgb, 量
uniform vec4 GradeLow;   // 影の色, 彩度を残す割合
uniform vec4 GradeHigh;  // 光の色, 染める割合
uniform vec4 Grade;      // 明るさ, コントラスト, 反転, 和紙(墨絵)
uniform vec4 GradeRed;   // 赤を残す割合
uniform vec4 Impact;     // 量, 白黒反転, 種, 線
uniform vec4 Speed;      // 量, 中心xy, 密度
uniform vec4 SpeedColor;
uniform vec4 Blur;       // 放射ぼかし, 色ずれ, 中心xy
uniform vec4 Edge;       // 霜, 墨, 上下反転, うねり
layout(location = 0) out vec4 o;

vec3 tex(vec2 p) { return texture(SceneColor, clamp(p, vec2(0.001), vec2(0.999))).rgb; }
float lum(vec3 c) { return dot(c, vec3(0.30, 0.55, 0.15)); }
float tile(vec2 p) { return texture(Tiles, vec3(p, NoiseLayer)).b; }

float inkEdge(vec2 p) {
    vec2 px = 1.4 / ScreenSize;
    float a = lum(tex(p + vec2(-px.x, -px.y))), b = lum(tex(p + vec2(px.x, -px.y)));
    float c = lum(tex(p + vec2(-px.x, px.y))), d = lum(tex(p + vec2(px.x, px.y)));
    float m = (a + b + c + d) * 0.25;
    return (abs(a - d) + abs(b - c)) / (m + 0.06);
}

// 草や砂の細かい模様に負けないよう、周りをならした明るさ
float calm(vec2 p, vec2 r) {
    return 0.25 * (lum(tex(p + vec2(r.x * 0.4, r.y))) + lum(tex(p + vec2(-r.x, r.y * 0.4))) + lum(tex(p + vec2(-r.x * 0.4, -r.y))) + lum(tex(p + vec2(r.x, -r.y * 0.4))));
}

// 白と黒の分かれ目。画面の20か所を見て、その明るさの物が少ない所を選ぶ（草原や空がまだらに割れない）
float valley() {
    float s[20], best = 1e9, cut = 0.44;
    for (int i = 0; i < 20; i++) s[i] = lum(tex(vec2((float(i % 5) + 0.5) / 5.0, (float(i / 5) + 0.5) / 4.0))) * 1.15;
    for (int k = 0; k < 6; k++) {
        float c = 0.30 + 0.07 * float(k), n = abs(c - 0.44) * 5.0;
        for (int i = 0; i < 20; i++) n += max(0.0, 1.0 - abs(s[i] - c) / 0.11);
        if (n < best) { best = n; cut = c; }
    }
    return cut;
}

void main() {
    vec2 aspect = vec2(ScreenSize.x / ScreenSize.y, 1.0);
    vec2 p = uv;
    if (Edge.z > 0.0) { // 水鏡の反転
        float line = 0.5;
        float flip = step(uv.y, line + (1.0 - Edge.z) * 0.6) * step(0.001, Edge.z);
        p.y = mix(p.y, 1.0 - p.y, smoothstep(0.0, 1.0, Edge.z) > 0.5 ? 1.0 : 0.0);
        p.x += sin(p.y * 46.0 + Time * 5.0) * 0.006 * sin(Edge.z * 3.14159) * (1.0 + flip);
    }
    if (Edge.w > 0.0) {
        p += (vec2(vnoise(uv * 3.0 + Time * 0.5), vnoise(uv * 3.0 + 9.0 - Time * 0.45)) - 0.5) * 0.09 * Edge.w;
    }
    vec3 c;
    if (Blur.x > 0.001 || Blur.y > 0.001) {
        vec2 dir = p - Blur.zw;
        float len = length(dir * aspect);
        c = vec3(0.0);
        float jitter = hash12(gl_FragCoord.xy) * 0.125;
        for (int i = 0; i < 8; i++) {
            float k = 1.0 - Blur.x * 0.22 * (float(i) / 8.0 + jitter) * smoothstep(0.02, 0.7, len);
            float ca = Blur.y * 0.018 * len;
            c += vec3(tex(Blur.zw + dir * (k + ca)).r, tex(Blur.zw + dir * k).g, tex(Blur.zw + dir * (k - ca)).b);
        }
        c /= 8.0;
    } else {
        c = tex(p);
    }

    // 色調
    float l = lum(c);
    float aka = GradeRed.x * smoothstep(0.42, 0.66, (c.r - max(c.g, c.b)) / max(c.r, 0.08));
    if (GradeLow.a < 0.999 || GradeHigh.a > 0.001) {
        vec3 g = mix(vec3(l), c, GradeLow.a);
        vec3 duo = mix(GradeLow.rgb, GradeHigh.rgb, smoothstep(0.0, 0.85, l));
        vec3 dyed = mix(g, duo * (0.55 + 0.45 * l) + g * 0.12, GradeHigh.a);
        c = mix(dyed, c, aka);
    }
    c = (c - 0.5) * (1.0 + Grade.y) + 0.5 + Grade.x;
    c = mix(c, 1.0 - c, Grade.z);
    if (Grade.w > 0.001) { // 墨絵: 和紙の上に濃淡3段と輪郭線
        float paper = 0.90 + 0.10 * tile(uv * aspect * 3.0);
        float tone = l + (tile(uv * aspect * 1.3) - 0.5) * 0.22;
        float wash = 0.16 + 0.26 * smoothstep(0.10, 0.18, tone) + 0.28 * smoothstep(0.27, 0.42, tone) + 0.30 * smoothstep(0.50, 0.71, tone);
        float ink = smoothstep(0.35, 0.9, inkEdge(p));
        vec3 sumi = mix(vec3(0.075, 0.07, 0.09), vec3(0.93, 0.88, 0.77) * paper, wash * (1.0 - ink * 0.8));
        sumi = mix(sumi, vec3(0.84, 0.17, 0.09) * (0.50 + 0.55 * smoothstep(0.05, 0.42, l)) * paper, smoothstep(0.30, 0.80, aka) * (1.0 - ink * 0.5)); // 朱だけは残る
        c = mix(c, sumi, Grade.w);
    }

    // 縁
    float rad = length((uv - 0.5) * vec2(1.06, 1.0)) * 1.42;
    if (Vignette.a > 0.001) {
        c = mix(c, Vignette.rgb, clamp(smoothstep(0.45, 1.12, rad) * Vignette.a, 0.0, 1.0));
    }
    float side = max(abs(uv.x - 0.5), abs(uv.y - 0.5)) * 2.0;
    if (Edge.x > 0.001) { // 霜: 羽毛状に内側へ伸びる
        vec2 q = uv * aspect;
        float f = tile(q * 1.7) * 0.6 + tile(q * 4.3 + 0.37) * 0.4;
        float w = smoothstep(1.02 - Edge.x * 0.62, 1.05, rad * 0.55 + side * 0.5 + (f - 0.5) * 0.5);
        float vein = pow(1.0 - abs(f - 0.5) * 2.0, 9.0);
        c = mix(c, vec3(0.80, 0.93, 1.0) * (0.72 + 0.35 * f) + vein * 0.18, w * (0.60 + 0.4 * vein));
    }
    if (Edge.y > 0.001) { // 墨: 滲みながら垂れる
        vec2 q = uv * aspect;
        float f = tile(q * vec2(1.1, 0.7) + vec2(0.0, Time * 0.01)) * 0.65 + tile(q * 3.7) * 0.35;
        float k = rad * 0.6 + side * 0.45 + (f - 0.5) * 0.75;
        float w = smoothstep(1.05 - Edge.y * 0.7, 1.09 - Edge.y * 0.7, k);
        float wet = smoothstep(0.98 - Edge.y * 0.7, 1.09 - Edge.y * 0.7, k);
        c *= 1.0 - wet * 0.45;
        c = mix(c, vec3(0.055, 0.05, 0.07) + f * 0.035, w * 0.96);
    }

    // 集中線: 画面の外から中心へ向かう筆の払い
    if (Speed.x > 0.001) {
        vec2 d = (uv - Speed.yz) * aspect;
        float r = length(d), an = atan(d.y, d.x) / 6.2831853;
        float frame = floor(Time * 16.0);
        float line = 0.0;
        for (int i = 0; i < 2; i++) {
            float n = Speed.w * (i == 0 ? 1.0 : 1.9);
            float k = an * n, cell = floor(k), f = abs(fract(k) - 0.5) * 2.0;
            float h = hash12(vec2(mod(cell, n), frame + float(i) * 31.0));
            float h2 = hash12(vec2(mod(cell, n), frame + 77.0));
            float start = mix(0.50, 0.95, h2) - Speed.x * 0.16;
            float w = smoothstep(start, 1.15, r) * 0.85;
            line = max(line, step(0.52, h) * smoothstep(w, w * 0.35, f) * smoothstep(start, start + 0.10, r));
        }
        c = mix(c, SpeedColor.rgb, clamp(line * Speed.x, 0.0, 1.0) * SpeedColor.a);
    }

    // 白黒の一瞬: 墨と紙だけの2値＋放射の筆線
    if (Impact.x > 0.001) {
        vec2 d = (uv - 0.5) * aspect;
        float an = atan(d.y, d.x) / 6.2831853, n = 90.0;
        float cell = floor(an * n), h = hash12(vec2(mod(cell, n), Impact.z));
        float ray = step(0.6, h) * smoothstep(0.35 + 0.3 * hash12(vec2(cell, 3.0 + Impact.z)), 1.0, length(d)) * smoothstep(1.0, 0.2, abs(fract(an * n) - 0.5) * 2.0);
        float grain = tile(uv * aspect * 2.2 + Impact.z * 0.13) - 0.5;
        vec2 px = vec2(ScreenSize.y / 720.0) / ScreenSize, q = px * 3.0, r = px * 3.4;
        float ca = calm(p - q, r), cb = calm(p + vec2(q.x, -q.y), r), cc = calm(p + vec2(-q.x, q.y), r), cd = calm(p + q, r);
        float m = (ca + cb + cc + cd) * 0.25, line = (abs(ca - cd) + abs(cb - cc)) / (m + 0.08);
        float cut = valley(), v = smoothstep(cut - 0.035, cut + 0.035, mix(m, l, 0.15) * 1.15 + grain * 0.12 - ray * Impact.w);
        v = mix(v, 1.0 - v, smoothstep(0.30, 0.62, line) * 0.95); // 輪郭は地と反対の色。人も敵も地に溶けない
        v = mix(v, 1.0 - v, Impact.y);
        c = mix(c, mix(vec3(0.05, 0.045, 0.065), vec3(0.97, 0.94, 0.87), v), Impact.x);
    }
    c = mix(c, Flash.rgb, Flash.a);
    o = vec4(clamp(c, 0.0, 1.0), 1.0);
}
