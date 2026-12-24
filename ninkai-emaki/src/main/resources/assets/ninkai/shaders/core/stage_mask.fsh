#version 330 core
// 奥行きの差から「体が描かれた所」を取り出す。r=生き物 g=術の模型 b=地形
in vec2 uv;
uniform sampler2D Before;
uniform sampler2D After;
uniform float Pass; // 0=生き物 1=術の模型と地形
layout(location = 0) out vec4 o;
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    float a = texelFetch(Before, p, 0).r, b = texelFetch(After, p, 0).r;
    float body = b < a - 1e-7 ? 1.0 : 0.0;
    o = Pass < 0.5 ? vec4(body, 0.0, 0.0, 0.0) : vec4(0.0, body, b < 1.0 ? 1.0 : 0.0, 0.0);
}
