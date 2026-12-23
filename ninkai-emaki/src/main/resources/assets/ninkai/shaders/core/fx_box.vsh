#version 330 core
// 投影デカールと灯り。箱の裏面を描き、画素ごとに深度から位置を復元する。
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aCenter;
layout(location = 2) in vec3 aAx; // 箱の軸 / 長さ²（内積で -1..1 の局所座標になる）
layout(location = 3) in vec3 aAy;
layout(location = 4) in vec3 aAz;
layout(location = 5) in vec4 aRect;
layout(location = 6) in vec4 aTint;
layout(location = 7) in vec4 aP0;  // 侵食 / 熱÷4 / 加算 / ブルーム÷2
layout(location = 8) in uvec4 aP1; // モード+旗 / 色階段 / 層 / 予備
layout(location = 9) in vec4 aLit;
uniform mat4 ViewProj;
uniform vec3 Shift; // 溜めた時のカメラと今のカメラの差
flat out vec3 vCenter;
flat out mat3 vAxes;
flat out vec4 vRect;
flat out vec4 vTint;
flat out vec4 vP0;
flat out uvec4 vP1;
flat out vec4 vLit;
void main() {
    gl_Position = ViewProj * vec4(aPos + Shift, 1.0);
    vCenter = aCenter + Shift;
    vAxes = mat3(aAx, aAy, aAz);
    vRect = aRect;
    vTint = aTint;
    vP0 = aP0;
    vP1 = aP1;
    vLit = aLit;
}
