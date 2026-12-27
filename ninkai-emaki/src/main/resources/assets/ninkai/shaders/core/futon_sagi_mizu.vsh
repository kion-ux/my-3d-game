#version 330 core
// 幻の水田。中心を原点にした円盤
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;    // 半径の割合, 角度, 地面との差, -
uniform mat4 ViewProj;
uniform vec3 Off;
out vec3 vPos;
out vec3 vLoc;
out vec4 vUv;

void main() {
    vLoc = Pos;
    vPos = Pos + Off;
    vUv = Uv;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
