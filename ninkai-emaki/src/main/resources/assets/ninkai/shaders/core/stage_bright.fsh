#version 330 core
// 明るい所だけを取り出す（にじみの元）
in vec2 uv;
uniform sampler2D Src;
uniform sampler2D Depth;
uniform vec4 Dye; // 色味, しきい値
layout(location = 0) out vec4 o;
void main() {
    vec3 c = texture(Src, uv).rgb;
    float m = max(c.r, max(c.g, c.b));
    float k = smoothstep(Dye.a, Dye.a + 0.30, m);
    o = vec4(mix(c, Dye.rgb * m, 0.45) * k * (texture(Depth, uv).r >= 1.0 ? 0.30 : 1.0), 1.0); // 昼の空そのものは溢れさせない
}
