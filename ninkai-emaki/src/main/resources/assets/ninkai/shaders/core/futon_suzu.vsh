#version 330 core
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform float Reach;
out vec3 vPos;

void main() {
    vPos = Pos * 2.0 * Reach + Off;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
