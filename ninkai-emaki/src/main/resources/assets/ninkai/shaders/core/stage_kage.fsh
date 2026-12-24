#version 330 core
// 影絵の1こま: 濃い一色の地に、体だけを平らな影で抜く。Mode 1 は影MODを使っている時の、画面全体の色寄せ。
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform sampler2D SceneColor;
uniform sampler2D Mask;
uniform sampler2D HandDepth;
uniform sampler2DArray Tiles;
uniform vec4 Layers;
uniform vec4 Ground;  // 地の色, 濃さ
uniform vec4 Figure;  // 影の色, 種
uniform vec4 Light;   // 光の色, 筋の量
uniform vec4 Focus;   // 筋の中心 xy, 光の向き xy
uniform float Mode;
layout(location = 0) out vec4 o;

float body(vec2 q) {
    ivec2 p = ivec2(clamp(q, vec2(0.0), vec2(0.999)) * ScreenSize);
    vec2 m = texelFetch(Mask, p, 0).rg;
    return max(max(m.r, m.g), step(texelFetch(HandDepth, p, 0).r, 0.99999));
}

void main() {
    vec3 c = texture(SceneColor, uv).rgb;
    float l = dot(c, vec3(0.30, 0.55, 0.15));
    if (Mode > 0.5) {
        o = vec4(mix(c, mix(c, Ground.rgb * (0.25 + 0.95 * l), 0.6), Ground.a), 1.0);
        return;
    }
    vec2 asp = vec2(ScreenSize.x / ScreenSize.y, 1.0);
    vec2 px = 1.0 / ScreenSize;
    // 縁をぎざぎざにしない: 4点で均す
    float f = (body(uv + px * vec2(0.35, 0.15)) + body(uv + px * vec2(-0.15, 0.35)) + body(uv + px * vec2(-0.35, -0.15)) + body(uv + px * vec2(0.15, -0.35))) * 0.25;
    // 地: 中心へ走る太い筆の筋と、刷毛のかすれ
    vec2 d = (uv - Focus.xy) * asp;
    float r = length(d), an = atan(d.y, d.x) / 6.2831853;
    float s1 = textureLod(Tiles, vec3(r * 0.45 + Figure.a * 0.7, an * 3.0 + Figure.a, Layers.z), 0.0).r;
    float s2 = textureLod(Tiles, vec3(r * 0.8 + Figure.a * 1.7, an * 6.0 + Figure.a, Layers.z), 0.0).r;
    float brush = smoothstep(0.38, 0.72, s1 * 0.6 + s2 * 0.5) * smoothstep(0.10, 0.75, r);
    float land = texelFetch(Mask, ivec2(uv * ScreenSize), 0).b;
    vec3 g = Ground.rgb * (1.0 - 0.34 * land);
    g = mix(g, Light.rgb, brush * Light.a * (1.0 - land * 0.55));
    // 術の光は、地に白く抜ける
    float hot = smoothstep(0.80, 0.93, l);
    g = mix(g, Light.rgb, hot * (1.0 - land * 0.4));
    // 影の縁に入る一本の光
    float w = 2.6 * ScreenSize.y / 720.0;
    float rim = f * (1.0 - body(uv + normalize(Focus.zw + 1e-4) * px * w));
    vec3 fig = mix(Figure.rgb, Light.rgb, rim * 0.95);
    o = vec4(mix(c, mix(g, fig, f), Ground.a), 1.0);
}
