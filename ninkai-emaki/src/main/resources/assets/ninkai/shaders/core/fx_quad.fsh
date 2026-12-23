#version 330 core
// 1枚のシェーダーで全素材を描く。乗算済みアルファなので「光」と「煙」が同じ並び替えの中で共存できる。
#moj_import <ninkai:fx_common.glsl>

in vec2 vUv0;
in vec2 vUv1;
in vec4 vTint;
in vec4 vP0;
flat in uvec4 vP1;
in vec3 vNrm;
flat in float vWarp;
in vec4 vP2;
in vec2 vProf;
flat in vec3 vEdge;
in vec3 vLight;
in vec3 vPos;

uniform sampler2DArray Sprites;
uniform sampler2DArray Tiles;
uniform sampler2D Ramps;
uniform sampler2D SceneDepth;
uniform sampler2D SceneColor;
uniform sampler2D ExtTex;
uniform float PageSize;
uniform float NearFade;
uniform float DepthOnly; // 1=奥行きだけを書く段
uniform vec4 FogColor;
uniform vec2 FogRange;
uniform vec4 ViewRight; // xyz=右, w=時刻(秒)
uniform vec3 ViewUp;

layout(location = 0) out vec4 fragColor;
#ifdef BLOOM
layout(location = 1) out vec4 fragBloom;
#endif

const int M_SPRITE = 0, M_COLOR = 1, M_SHAPE = 2, M_TILE = 3, M_EXT = 4, M_GHOST = 5, M_STRIP = 6;

vec3 rampAt(float h) {
    return texture(Ramps, vec2(clamp(h, 0.0, 1.0) * (255.0 / 256.0) + 0.5 / 256.0, (float(vP1.y) + 0.5) / 256.0)).rgb;
}

vec4 page(vec2 uv, float layer, bool pixel) {
    if (pixel) {
        // 画素の粒を保ったまま、縁だけ1ピクセル分なめらかにする
        vec2 t = uv * PageSize, i = floor(t + 0.5);
        vec2 w = max(fwidth(t), vec2(1e-5));
        uv = (i + clamp((t - i) / w, -0.5, 0.5)) / PageSize;
    }
    vec4 c = texture(Sprites, vec3(uv, layer));
    c.rgb /= max(c.a, 1.0 / 255.0); // 読み込み時に濃さを掛けてあるので戻す
    return c;
}

float edgeMask(float p, float w) {
    return w <= 0.0 ? 1.0 : smoothstep(0.0, w, min(p, 1.0 - p));
}

// 手続きで描く形。x=熱 y=濃さ
vec2 shape(int id, vec2 q, vec2 a, vec2 b, float t) {
    float r = length(q);
    if (id == 0) { // やわらかな光
        float g = max(0.0, 1.0 - r);
        return vec2(g * g * 1.15, g * g * (3.0 - 2.0 * g));
    }
    if (id == 1) { // 縁のはっきりした円
        float w = max(fwidth(r), 0.002);
        float m = 1.0 - smoothstep(1.0 - w * 2.0, 1.0, r);
        return vec2(mix(1.0, 0.35, r * r), m);
    }
    if (id == 2) { // 輪: a.x=半径 a.y=太さ
        float d = abs(r - a.x) / max(a.y, 1e-3);
        float g = max(0.0, 1.0 - d);
        return vec2(g * g * 1.2, g) * smoothstep(1.0, 0.92, r);
    }
    if (id == 3) { // 放射の光条: a.x=本数 a.y=回転 b.x=中抜き b.y=長さのばらつき
        float an = atan(q.y, q.x) / 6.2831853 + 0.5;
        float k = an * a.x + a.y, c = floor(k), f = abs(fract(k) - 0.5) * 2.0;
        float h = hash12(vec2(mod(c, a.x), 7.0));
        float len = 1.0 - b.y * h;
        float width = (0.32 + 0.5 * h) * (1.0 - r / len);
        float s = smoothstep(width + 0.10, width - 0.12, f) * smoothstep(len, len * 0.45, r) * smoothstep(b.x * 0.6, b.x, r);
        return vec2(s * (1.25 - r), s);
    }
    if (id == 4) { // 火花の筋: 先が細い
        float along = q.y * 0.5 + 0.5;
        float w = mix(0.12, 0.95, along * along) * smoothstep(1.0, 0.86, along);
        float m = smoothstep(w, w * 0.25, abs(q.x)) * smoothstep(0.0, 0.25, along);
        return vec2(m * (0.35 + along), m);
    }
    if (id == 5) { // 十字のきらめき
        vec2 s = abs(q);
        float g = max(0.0, 1.0 - s.x) * max(0.0, 1.0 - s.y);
        float c = 0.022 / (s.x * s.y + 0.022) * g * g;
        return vec2(min(c, 1.0), min(c * 1.2, 1.0));
    }
    if (id == 6) { // 三日月
        float o = 1.0 - smoothstep(0.93, 1.0, r);
        float i = smoothstep(a.y - 0.08, a.y + 0.05, length(q - vec2(a.x, 0.0)));
        return vec2(0.4 + 0.8 * r * r, 1.0) * o * i;
    }
    // 筆の輪: a.x=半径 a.y=太さ b.x=描き進み 0..1 b.y=開始角
    float an = fract(atan(q.y, q.x) / 6.2831853 + 0.5 + b.y);
    float wob = vnoise(vec2(an * 9.0, 3.0)) - 0.5;
    float th = a.y * (0.55 + 0.75 * sin(an * 3.0 + 0.3)) * (1.0 + wob * 0.5);
    float d = abs(r - a.x - wob * 0.05) / max(th, 1e-3);
    float dry = vnoise(vec2(r * 46.0, an * 5.0));
    float m = smoothstep(1.0, 0.8, d) * step(an, b.x) * smoothstep(-0.05, 0.25, dry - smoothstep(0.55, 1.05, an) * 0.75);
    return vec2(m * (1.0 - an * 0.4), m);
}

void main() {
    int mode = int(vP1.x & 15u);
    bool pixel = (vP1.x & 16u) != 0u, refr = (vP1.x & 32u) != 0u, front = (vP1.x & 64u) != 0u;
    float erode = vP0.x, heatMul = vP0.y * 4.0, glow = vP0.z;
    vec4 t; // 書式どおり: 熱 / 加算 / 侵食順 / 濃さ
    vec3 rgb;
    vec3 n = normalize(gl_FrontFacing ? vNrm : -vNrm);
    float alpha, add, heat;

    if (mode == M_SPRITE || mode == M_COLOR) {
        t = page(vUv0, float(vP1.z), pixel);
        if (vP0.w > 0.003) {
            vec4 u = page(vUv1, float(vP1.w), pixel);
            float a = mix(t.a, u.a, vP0.w);
            t.rgb = mix(t.rgb * t.a, u.rgb * u.a, vP0.w) / max(a, 1e-3);
            t.a = a;
        }
    } else if (mode == M_SHAPE) {
        vec2 s = shape(int(vP1.z), vProf * 2.0 - 1.0, vUv0, vUv1, ViewRight.w);
        t = vec4(s.x, 1.0, 0.25 + 0.75 * s.y, s.y);
        if (vWarp > 0.0) t.b *= 0.4 + 0.9 * vnoise(vProf * 9.0 + vUv0);
    } else if (mode == M_TILE) {
        if (vP1.w == 255u) {
            t = texture(Tiles, vec3(vUv0, float(vP1.z)));
        } else {
            vec4 b = texture(Tiles, vec3(vUv1, float(vP1.w)));
            vec4 a = texture(Tiles, vec3(vUv0 + (b.rb - 0.5) * vWarp * 0.5, float(vP1.z)));
            t = vec4(clamp(a.r * (0.35 + 1.3 * b.r), 0.0, 1.0), max(a.g, b.g), clamp(a.b * 0.6 + b.b * 0.5, 0.0, 1.0), a.a * (0.4 + 0.6 * b.a));
        }
        // 模様を均して、頂点ごとの熱（形のグラデーション）を見せる
        t.r = mix(t.r, 0.62, vP0.w);
    } else if (mode == M_STRIP) {
        // 帯の断面: 中央が熱い芯、外へ向かって冷える
        float c = 1.0 - abs(vProf.y * 2.0 - 1.0);
        t = vec4(c * c * 1.1, 1.0, 0.35 + 0.65 * c, smoothstep(0.0, 0.55, c));
        if (vWarp > 0.0) t.b *= 0.35 + texture(Tiles, vec3(vUv1, float(vP1.w))).b * 1.2;
    } else if (mode == M_EXT) {
        t = texture(ExtTex, vUv0);
        if (t.a < 0.1) discard;
    } else {
        vec4 tex = texture(ExtTex, vUv0);
        float nz = texture(Tiles, vec3(vUv1, float(vP1.z))).b;
        if (tex.a < 0.1) discard;
        float lum = dot(tex.rgb, vec3(0.35, 0.5, 0.15));
        t = vec4(lum, smoothstep(0.72, 0.95, lum), nz, tex.a);
        // 流れる模様で明暗を揺らす（炎や水でできた生き物）。目や芯のように明るく描いた所は揺らさない
        if (vP1.w != 255u) {
            vec4 f = texture(Tiles, vec3(vUv1, float(vP1.w)));
            t.r *= mix(1.0, 0.35 + 1.25 * f.r, vP0.w * (1.0 - t.g));
            t.r *= mix(0.80 + 0.26 * n.y - 0.08 * abs(n.x), 1.0, t.g); // 面の向きの明暗。形が平らに潰れないように
            t.b = t.b * 0.55 + f.b * 0.45;
        }
    }

    // 縁はただ薄くせず「侵食」で欠けさせる。筆の掠れ・炎の舌の形になる
    float mask = edgeMask(vProf.x, vEdge.x) * edgeMask(vProf.y, vEdge.y);
    float e = max(erode, 1.0 - mask) * 1.06;
    float soft = mix(0.02, 0.5, vEdge.z);
    float keep = e <= 0.0 ? 1.0 : smoothstep(e - soft, e + 0.004, t.b + (mode == M_SPRITE && pixel ? 0.02 : 0.0));
    if (mask <= 0.0) keep = 0.0;

    // 縁光
    vec3 V = normalize(-vPos);
    float fres = pow(1.0 - min(abs(dot(n, V)), 1.0), mix(0.6, 6.0, vP2.z)) * step(0.004, vP2.w);
    alpha = t.a * keep * vTint.a * mix(1.0, fres, vP2.w);

    if (mode == M_COLOR || mode == M_EXT) {
        rgb = t.rgb * vTint.rgb;
        add = glow > 0.5 ? (glow - 0.5) * 2.0 : 0.0;
        heat = glow > 0.5 ? 0.6 : 0.0;
        if (mode == M_COLOR && t.a < 0.02) { rgb *= t.a; }
    } else {
        // 欠け際は少し熱い（燃え残りの縁）
        float rim = e > 0.0 ? smoothstep(0.22, 0.0, t.b - e) * keep * smoothstep(0.0, 0.15, erode) : 0.0;
        heat = t.r * heatMul + fres * vP2.w * 0.55 + rim * 0.18 * step(0.5, glow);
        rgb = rampAt(heat) * vTint.rgb;
        add = glow <= 0.5 ? t.g * glow * 2.0 : mix(t.g, 1.0, (glow - 0.5) * 2.0);
    }
    if (alpha <= 0.002) discard;

    float dist = linDepth(gl_FragCoord.z);
    float fade = 1.0;
#ifdef DEPTH
    if (vP2.x > 0.0) {
        float sd = linDepth(texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r);
        fade *= clamp((sd - dist) / (vP2.x * vP2.x * 4.0), 0.0, 1.0);
    }
#endif
    // 目の前を塞がない
    if (!front) fade *= smoothstep(NearFade * 0.25, NearFade, dist);
    alpha *= fade;

    rgb *= mix(vLight, vec3(1.0), add);
    // 光は足すだけだと昼の空の前で必ず白く飛ぶ。明るい所ほど背景を隠して、炎の赤や雷の紫を残す
    float cover = add * clamp(max(rgb.r, max(rgb.g, rgb.b)), 0.0, 1.0) * 0.66;
    vec4 o = vec4(rgb * alpha, alpha * (1.0 - add + cover));

#ifdef REFRACT
    if (refr) {
        // 水・氷: 背景を曲げて取り込み、不透明として置く
        vec2 sn = vec2(dot(n, ViewRight.xyz), dot(n, ViewUp));
        vec2 off = -sn * 0.055 + (vec2(t.r, t.b) - 0.5) * 0.05;
        vec2 suv = clamp(gl_FragCoord.xy / ScreenSize + off / max(dist * 0.28, 0.75), vec2(0.002), vec2(0.998));
        vec3 bg = texture(SceneColor, suv).rgb * mix(vec3(1.0), rampAt(0.62) * vTint.rgb * 1.08, 0.5);
        float solid = smoothstep(0.0, 0.12, keep * vTint.a * t.a * mask) * fade;
        o = vec4(bg * solid * (1.0 - o.a) + o.rgb, max(o.a, solid));
        o.a = solid + o.a * (1.0 - solid);
    }
#endif

    if (DepthOnly > 0.5 && (refr ? o.a : alpha) < 0.35) discard;

    float fog = clamp((length(vPos) - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    o.rgb = mix(o.rgb, FogColor.rgb * o.a, fog);
    fragColor = o;
#ifdef BLOOM
    float hot = vP2.y * 2.0 * (0.25 + 0.75 * smoothstep(0.35, 1.0, heat)) * (1.0 - fog);
    fragBloom = vec4(rgb * alpha * hot, o.a);
#endif
}
