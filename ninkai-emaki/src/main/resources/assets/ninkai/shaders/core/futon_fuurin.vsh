#version 330 core
// 風鈴の硝子。底の開いた丸い殻
layout(location = 0) in vec3 Pos;   // 半径1の球の上
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform mat4 Muki;
out vec3 vPos;
out vec3 vNrm;
out vec3 vLoc;

void main() {
    vPos = (Muki * vec4(Pos, 1.0)).xyz + Off;
    vNrm = normalize(transpose(inverse(mat3(Muki))) * normalize(Pos));
    vLoc = Pos;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
