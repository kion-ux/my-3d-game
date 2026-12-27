#version 330 core
// 夜の巨人の型紙。頂点はすべて CPU で動かし終えた、カメラ相対の位置。
layout(location = 0) in vec3 P;
uniform mat4 ViewProj;
out vec3 rel;
void main() {
    rel = P;
    gl_Position = ViewProj * vec4(P, 1.0);
}
