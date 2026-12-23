#version 330 core
// 粒子・メッシュ共通。座標はカメラ相対(世界)または視点座標(手元)。
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv0;
layout(location = 2) in vec2 aUv1;
layout(location = 3) in vec4 aTint;
layout(location = 4) in vec4 aP0;   // 侵食 / 熱÷4 / 加算の寄せ / コマ混合
layout(location = 5) in uvec4 aP1;  // モード+旗 / 色階段 / 層A / 層B
layout(location = 6) in vec4 aNrm;  // 法線 / 流れの歪み
layout(location = 7) in vec4 aP2;   // 柔らかさ / ブルーム÷2 / 縁光の鋭さ / 縁光の量
layout(location = 8) in vec2 aProf; // 形の座標 0..1
layout(location = 9) in uvec4 aLgt; // ブロック光<<4|空光 / 陰影の量 / 縁幅U<<4|V / 予備

uniform mat4 ViewProj;
uniform sampler2D LightMap;
uniform int LightCount;
uniform vec4 LightPos[16];
uniform vec4 LightCol[16];

out vec2 vUv0;
out vec2 vUv1;
out vec4 vTint;
out vec4 vP0;
flat out uvec4 vP1;
out vec3 vNrm;
flat out float vWarp;
out vec4 vP2;
out vec2 vProf;
flat out vec3 vEdge;
out vec3 vLight;
out vec3 vPos;

void main() {
    gl_Position = ViewProj * vec4(aPos, 1.0);
    vPos = aPos;
    vUv0 = aUv0;
    vUv1 = aUv1;
    vTint = aTint;
    vP0 = aP0;
    vP1 = aP1;
    vNrm = aNrm.xyz;
    vWarp = max(aNrm.w, 0.0);
    vP2 = aP2;
    vProf = aProf;
    float lit = float(aLgt.y) / 255.0;
    vEdge = vec3(float(aLgt.z >> 4u) / 30.0, float(aLgt.z & 15u) / 30.0, float(aLgt.w) / 255.0);
    vLight = vec3(1.0);
    if (lit > 0.0) {
        vec3 l = texelFetch(LightMap, ivec2(int(aLgt.x >> 4u), int(aLgt.x & 15u)), 0).rgb;
        // 術の光は煙や塵も染める（粒ごとに計算するので安い）
        for (int i = 0; i < LightCount; i++) {
            vec3 d = LightPos[i].xyz - aPos;
            float a = clamp(1.0 - dot(d, d) / (LightPos[i].w * LightPos[i].w), 0.0, 1.0);
            l += LightCol[i].rgb * a * a * 0.8;
        }
        vLight = mix(vec3(1.0), min(l, vec3(1.35)), lit);
    }
}
