#version 330 core
// 見えずの力士の体。囲いの箱だけを描き、中身は fsh が光線で探す
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec3 Lo;
uniform vec3 Hi;
out vec3 vPos;

void main() {
    vPos = mix(Lo, Hi, Pos) + Off;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
