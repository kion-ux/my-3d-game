#version 330 core
// 斬られる入道雲の入れ物。箱を描き、中を光線で探る
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec3 Migi;   // 雲の右（ワールド）
uniform vec3 Oku;    // 雲の奥
uniform vec3 Hako;   // 箱の半分の大きさ
out vec3 vPos;

void main() {
    vec3 p = Pos * 2.0 * Hako;
    vPos = Off + Migi * p.x + vec3(0.0, p.y, 0.0) + Oku * p.z;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
