#version 330 core
// 型紙: 体のある所=1、そこまでの距離、奥行き
in vec3 rel;
layout(location = 0) out vec4 o;
void main() {
    float d = length(rel);
    o = vec4(1.0, d, gl_FragCoord.z, 1.0);
}
