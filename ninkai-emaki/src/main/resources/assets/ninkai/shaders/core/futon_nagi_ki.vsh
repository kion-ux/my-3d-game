#version 330 core
// 斬られた木。もとのブロックの形のまま、斬り口に沿ってずれ、倒れる
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;   // u, v, 素材（0=幹 1=葉 2=斬り口）, 陰
uniform mat4 ViewProj;
uniform vec3 Off;
uniform mat4 Mawari;
out vec3 vPos;
out vec3 vNrm;
out vec4 vUv;
out vec3 vLoc;

void main() {
    vec4 p = Mawari * vec4(Pos, 1.0);
    vPos = p.xyz + Off;
    vNrm = mat3(Mawari) * Nrm;
    vUv = Uv;
    vLoc = Pos;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
