#version 330 core
in vec2 uv;
uniform sampler2D Src;
uniform vec2 Texel;
uniform float First;
layout(location = 0) out vec4 o;
vec3 s(vec2 d) { return texture(Src, uv + d * Texel).rgb; }
void main() {
    vec3 c = s(vec2(0)) * 4.0;
    vec3 a = s(vec2(-1, -1)), b = s(vec2(1, -1)), d = s(vec2(-1, 1)), e = s(vec2(1, 1));
    if (First > 0.5) { // 1段目だけ、点滅する1画素の輝きを抑える
        float wa = 1.0 / (1.0 + dot(a, vec3(0.4))), wb = 1.0 / (1.0 + dot(b, vec3(0.4))), wd = 1.0 / (1.0 + dot(d, vec3(0.4))), we = 1.0 / (1.0 + dot(e, vec3(0.4)));
        o = vec4((a * wa + b * wb + d * wd + e * we) / (wa + wb + wd + we), 1.0);
        return;
    }
    o = vec4((c + a + b + d + e) / 8.0, 1.0);
}
