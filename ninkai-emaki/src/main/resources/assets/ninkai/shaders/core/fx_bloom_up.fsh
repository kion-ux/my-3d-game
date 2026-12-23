#version 330 core
in vec2 uv;
uniform sampler2D Src;
uniform vec2 Texel;
uniform float Gain;
layout(location = 0) out vec4 o;
vec3 s(vec2 d) { return texture(Src, uv + d * Texel).rgb; }
void main() {
    vec3 c = s(vec2(0)) * 4.0 + (s(vec2(-1, 0)) + s(vec2(1, 0)) + s(vec2(0, -1)) + s(vec2(0, 1))) * 2.0
        + s(vec2(-1, -1)) + s(vec2(1, -1)) + s(vec2(-1, 1)) + s(vec2(1, 1));
    o = vec4(c / 16.0 * Gain, 1.0);
}
