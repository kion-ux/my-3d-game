#version 330 core
// 陽炎・衝撃波の「ずれ」を溜める。前後は深度を見て自分で判定する（半分の解像度なので）
#moj_import <ninkai:fx_common.glsl>
in vec2 vUv0;
in vec2 vUv1;
in vec4 vTint;
in vec4 vP0;
flat in uvec4 vP1;
in vec3 vNrm;
flat in float vWarp;
in vec4 vP2;
in vec2 vProf;
flat in vec3 vEdge;
in vec3 vLight;
in vec3 vPos;
uniform sampler2DArray Tiles;
uniform sampler2D SceneDepth;
layout(location = 0) out vec4 outOffset;

void main() {
    vec2 q = vProf * 2.0 - 1.0;
    float r = length(q), power = vP0.y * 4.0 * vTint.a;
    float dist = linDepth(gl_FragCoord.z);
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float sd = linDepth(texture(SceneDepth, uv).r);
    if (dist > sd) discard;
    power *= smoothstep(0.1, 0.7, dist) * clamp((sd - dist) * 4.0, 0.0, 1.0);
    vec2 off;
    int kind = int(vP1.z);
    if (kind == 0) { // 押し広げる輪
        float d = (r - vUv0.x) / max(vUv0.y, 1e-3);
        float k = d * exp(-d * d * 2.0) * 2.3;
        off = normalize(q + 1e-4) * k * smoothstep(1.0, 0.8, r);
        // 画面上の向きへ直す
        vec2 gx = dFdx(q), gy = dFdy(q);
        off = vec2(dot(off, gx), dot(off, gy)) / max(length(vec4(gx, gy)) * 0.7071, 1e-5);
    } else if (kind == 1) { // 陽炎
        vec2 a = texture(Tiles, vec3(vUv0, float(vP1.w))).rb, b = texture(Tiles, vec3(vUv1, float(vP1.w))).br;
        off = (a + b - 1.0) * smoothstep(1.0, 0.35, r);
    } else { // レンズ（中心へ吸い込む）
        float k = smoothstep(1.0, 0.0, r);
        vec2 gx = dFdx(q), gy = dFdy(q);
        off = -vec2(dot(q, gx), dot(q, gy)) / max(length(vec4(gx, gy)) * 0.7071, 1e-5) * k * (1.0 + 2.0 * k);
    }
    outOffset = vec4(off * power / max(dist * 0.25, 0.6), 0.0, 0.0);
}
