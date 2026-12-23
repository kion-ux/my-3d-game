#version 330 core
// 溜めた「ずれ」で画面を引く。わずかに色も分かれさせる
in vec2 uv;
uniform sampler2D SceneColor;
uniform sampler2D Offsets;
uniform float Power;
layout(location = 0) out vec4 o;
void main() {
    vec2 d = texture(Offsets, uv).rg;
    if (dot(d, d) < 1e-7) discard;
    d = clamp(d, vec2(-1.5), vec2(1.5)) * Power;
    vec2 a = clamp(uv + d, vec2(0.001), vec2(0.999));
    vec3 c;
    c.r = texture(SceneColor, clamp(uv + d * 1.12, vec2(0.001), vec2(0.999))).r;
    c.g = texture(SceneColor, a).g;
    c.b = texture(SceneColor, clamp(uv + d * 0.88, vec2(0.001), vec2(0.999))).b;
    o = vec4(c + min(length(d) * 1.2, 0.06), 1.0);
}
