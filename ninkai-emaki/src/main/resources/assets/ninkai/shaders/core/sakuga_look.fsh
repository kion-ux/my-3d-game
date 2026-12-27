#version 330 core
// 画面の描き方。0=原画（紙・鉛筆・斜線） 1=版画（太い墨の輪郭と4色の刷り分け）
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform sampler2D SceneColor;
uniform sampler2D Depth;
uniform sampler2DArray Tiles;
uniform vec4 Layers;
uniform vec4 Ink;    // 墨の色, 濃さ 0..1
uniform vec4 Light;  // 光の色, こまごとの種
uniform float Mode;
uniform sampler2D Hand;   // 一人称の手だけの奥行き
uniform float Held;
layout(location = 0) out vec4 o;

float fude(vec2 p) { return textureLod(Tiles, vec3(p, Layers.z), 0.0).r; }
float dep(ivec2 q) { return linDepth(texelFetch(Depth, clamp(q, ivec2(0), ivec2(ScreenSize) - 1), 0).r); }

// 奥行きの折れ目だけを線にする（平らな面の傾きでは出ない）
float edge(vec2 q, float w) {
    // 画素の真ん中どうしで比べる（端数があると、平らな地面にも線が出る）
    ivec2 i = ivec2(q * ScreenSize);
    int e = max(1, int(w + 0.5));
    float d = dep(i), c = 1.0 / d;
    float x = 1.0 / dep(i + ivec2(e, 0)) + 1.0 / dep(i - ivec2(e, 0)) - 2.0 * c;
    float y = 1.0 / dep(i + ivec2(0, e)) + 1.0 / dep(i - ivec2(0, e)) - 2.0 * c;
    return smoothstep(0.012, 0.050, (abs(x) + abs(y)) / c) * (1.0 - smoothstep(70.0, 150.0, d) * 0.8);
}

// 四方のうち、いちばん色のそろった区画の平均。細かい模様は面になり、輪郭は残る
vec3 flatten4(vec2 q, float r) {
    vec2 e = r / ScreenSize;
    vec3 best = vec3(0.0);
    float low = 1e9;
    for (int k = 0; k < 4; k++) {
        vec2 s = vec2(k < 2 ? -1.0 : 1.0, (k == 0 || k == 2) ? -1.0 : 1.0);
        vec3 m = vec3(0.0), v = vec3(0.0);
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) {
            vec3 c = texture(SceneColor, clamp(q + s * vec2(x, y) * e, 0.001, 0.999)).rgb;
            m += c;
            v += c * c;
        }
        m /= 9.0;
        v = abs(v / 9.0 - m * m);
        float t = v.r + v.g + v.b;
        if (t < low) { low = t; best = m; }
    }
    return best;
}

void main() {
    vec3 src = texture(SceneColor, uv).rgb;
    float k = ScreenSize.y / 720.0, w = Ink.a;
    vec2 q = uv * vec2(ScreenSize.x / ScreenSize.y, 1.0);
    // 線は、こまごとにわずかに揺れる
    vec2 wob = (vec2(vnoise(q * 9.0 + Light.a * 91.0), vnoise(q * 9.0 + 7.0 + Light.a * 53.0)) - 0.5) * 2.6 * k / ScreenSize;
    float arm = Held > 0.5 && texelFetch(Hand, ivec2(uv * ScreenSize), 0).r < 0.99999 ? 1.0 : 0.0;
    float grain = vnoise(uv * ScreenSize * 0.55) * 0.6 + vnoise(uv * ScreenSize * 0.21 + 9.0) * 0.4;
    // 近い地面ほど模様が大きく写るので、広く均す
    float near = clamp(9.0 / dep(ivec2(uv * ScreenSize)), 0.0, 1.0);
    vec3 c = flatten4(uv, (1.7 + 5.0 * near) * k);
    float l = dot(c, vec3(0.30, 0.56, 0.14));
    vec3 res;
    if (Mode < 0.5) {
        float ln = max(edge(uv + wob, 1.3 * k), edge(uv - wob * 1.4, 0.9 * k) * 0.7) * (1.0 - arm);
        vec3 paper = vec3(0.955, 0.935, 0.880) * (0.94 + 0.08 * grain);
        float h1 = fude(vec2(q.x * 1.1 + q.y * 1.1, (q.x - q.y) * 7.0)), h2 = fude(vec2(q.x * 1.0 - q.y * 1.3, (q.x + q.y) * 8.0) + 0.3);
        float tone = smoothstep(0.42, 0.20, l) * smoothstep(0.38, 0.62, h1) * 0.55 + smoothstep(0.20, 0.06, l) * smoothstep(0.35, 0.60, h2) * 0.6;
        res = mix(paper, Ink.rgb, clamp(ln * (0.72 + 0.4 * grain) + tone, 0.0, 0.95));
        // 光る所だけ色鉛筆
        float hot = smoothstep(0.60, 0.90, max(c.r, max(c.g, c.b))) * smoothstep(0.10, 0.45, max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b))) * smoothstep(0.86, 0.97, dot(normalize(c + 0.01), normalize(Light.rgb + 0.01)));
        res = mix(res, mix(Light.rgb, paper, 0.25 + 0.4 * h1), hot * 0.8);
    } else {
        float ln = max(edge(uv + wob * 0.5, 2.0 * k), edge(uv, 1.1 * k)) * (1.0 - arm);
        // 4段に刷り分ける。境は木目でわずかにかすれる
        float wood = fude(vec2(q.x * 0.35, q.y * 3.2)) - 0.5;
        float m = mix(l, l * 0.86, near) + wood * 0.07;
        vec3 dark = mix(Ink.rgb, Light.rgb, 0.16), mid = mix(Ink.rgb, Light.rgb, 0.50), hi = Light.rgb, top = mix(Light.rgb, vec3(1.0, 0.98, 0.92), 0.72);
        vec3 ramp = m < 0.17 ? dark : m < 0.38 ? mid : m < 0.68 ? hi : top;
        // 元の色みを残す: 彩度のある所ほど、その色の版で刷る
        float mx = max(c.r, max(c.g, c.b)), mn = min(c.r, min(c.g, c.b));
        float step4 = m < 0.17 ? 0.26 : m < 0.38 ? 0.55 : m < 0.68 ? 0.86 : 1.0;
        vec3 own = c / max(mx, 0.02) * step4;
        res = mix(ramp, own * mix(vec3(1.0), Light.rgb, 0.22), 0.30 + 0.40 * smoothstep(0.12, 0.5, mx - mn));
        res *= 0.93 + 0.12 * grain + wood * 0.08;
        res = mix(res, Ink.rgb * 0.55, clamp(ln * (0.86 + 0.25 * grain), 0.0, 1.0));
    }
    // 入りと戻りは、紙に絵の具がしみるように
    float n = vnoise(q * 5.0) * 0.55 + vnoise(q * 17.0) * 0.45;
    o = vec4(mix(src, res, smoothstep(0.0, 0.28, w * 1.28 - n)), 1.0);
}
