#version 330 core
// 印の小窓: 斜めに切った縦長のこまに、印を結ぶ手元を術者本人の姿で描く。後ろは系統の色の集中線。
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform sampler2D Face;
uniform sampler2DArray Tiles;
uniform vec4 Layers;
uniform vec4 Band;    // 中心 xy, 半分の幅(画面の高さ=1), 半分の高さ
uniform vec4 Move;    // 傾き, 濃さ, 秒, 顔の縮尺
uniform vec4 Main;
uniform vec4 Bright;  // a = 白い閃き
uniform vec4 Dark;    // a = こまごとの種
layout(location = 0) out vec4 o;

float fude(vec2 p) { return textureLod(Tiles, vec3(p, Layers.z), 0.0).r; }
float shape(vec2 q) { return texture(Face, clamp(q, 0.0, 1.0)).a; }

void main() {
    float asp = ScreenSize.x / ScreenSize.y;
    vec2 p = (uv - Band.xy) * vec2(asp, 1.0);
    vec2 q = vec2(p.x - p.y * Move.x, p.y);
    float rough = (fude(vec2(q.y * 0.9, q.x > 0.0 ? 0.17 + Dark.a : 0.63 + Dark.a)) - 0.5) * 0.016;
    float d = min(Band.z - abs(q.x) + rough, Band.w - abs(q.y) + (fude(vec2(q.x * 1.3, q.y > 0.0 ? 0.31 : 0.81)) - 0.5) * 0.010);
    float px = 1.4 / ScreenSize.y, inside = smoothstep(-px, px, d);
    if (d < -0.03) discard;

    // 集中線: 手元へ向かう
    vec2 c = p - vec2(0.0, -0.02);
    float an = atan(c.y, c.x) / 6.2831853, r = length(c);
    float ray = fude(vec2(r * 0.10 - Move.z * 0.35 + Dark.a, an * 9.0 + Dark.a));
    vec3 col = mix(Dark.rgb * 0.38, mix(Dark.rgb, Main.rgb, 0.70), smoothstep(-0.35, 0.40, c.y + 0.5 * r));
    col = mix(col, Bright.rgb, smoothstep(0.58, 0.74, ray) * smoothstep(0.05, 0.26, r) * 0.75);
    col = mix(col, Dark.rgb * 0.25, smoothstep(0.42, 0.28, ray) * smoothstep(0.08, 0.30, r) * 0.6);

    vec2 fuv = (uv - Band.xy) / Move.w + 0.5;
    vec4 f = texture(Face, clamp(fuv, 0.0, 1.0));
    float ring = 0.0;
    for (int i = 0; i < 8; i++) {
        float a = 0.7853982 * float(i);
        ring = max(ring, shape(fuv + vec2(cos(a) / asp, sin(a)) * 0.0046));
    }
    float l = dot(f.rgb, vec3(0.30, 0.56, 0.14));
    vec3 skin = f.rgb * (l < 0.16 ? 0.66 : l < 0.42 ? 0.92 : 1.16);
    skin = mix(skin, skin * (0.5 + Dark.rgb), 0.5 * smoothstep(0.40, 0.10, l));
    float rim = f.a * (1.0 - shape(fuv + vec2(0.010 / asp, 0.007)));
    skin = mix(skin, Bright.rgb, rim * 0.9);
    col = mix(col, vec3(0.03, 0.025, 0.045), ring);
    col = mix(col, skin, f.a);
    col = mix(col, vec3(1.0), clamp(Bright.a, 0.0, 1.0));

    float e = 1.0 - smoothstep(0.0055, 0.0075, d), e2 = (1.0 - smoothstep(0.0125, 0.0140, d)) * smoothstep(0.0095, 0.0105, d);
    col = mix(col, vec3(0.99, 0.97, 0.92), e);
    col = mix(col, Main.rgb, e2);
    // 紙の外側へ落ちる影
    float sh = (1.0 - inside) * smoothstep(-0.03, 0.0, d) * 0.45;
    float a = max(inside, sh) * Move.y;
    o = vec4(col * step(0.5, inside + 0.5 * step(0.001, inside)), a);
}
