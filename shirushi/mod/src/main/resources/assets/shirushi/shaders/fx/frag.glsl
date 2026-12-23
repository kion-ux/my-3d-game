// 画素シェーダの共通部。色は「アルファ乗算済み」で fragColor へ出す。
#include <common.glsl>
in vec2 vUv;
in vec4 vColor;
in vec3 vNormal;
in vec4 vData;
in vec3 vWorld;   // カメラ相対の世界座標
out vec4 fragColor;

vec2 screenUv() { return gl_FragCoord.xy / uScreen; }

// 画面上の uv にある地形の、カメラ相対の世界座標
vec3 scenePos(vec2 uv) {
    float d = texture(uSceneDepth, uv).r;
    vec4 p = uInvViewProj * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// 地形に近づくと 0 になる。交わりの線を溶かす。
float softFade(float dist) {
    vec3 s = scenePos(screenUv());
    return sat(dot(s - vWorld, uCamFwd) / max(dist, 1e-4));
}

// 地形と交わる際の細い帯（1=交線の上）。泡や焼け焦げの縁取りに。
float contact(float dist) {
    vec3 s = scenePos(screenUv());
    return 1.0 - sat(dot(s - vWorld, uCamFwd) / max(dist, 1e-4));
}

vec3 ramp(float row, float heat) { return texture(uRamp, vec2(clamp(heat, 0.003, 0.997), row)).rgb; }

// 視線に対して横を向いた面ほど 1
float fresnel(float power) { return pow(1.0 - abs(dot(normalize(vNormal), normalize(-vWorld))), power); }

// 縁から千切れる侵食。n=ノイズ0..1, e=侵食0..1, edge=縁の柔らかさ
float erode(float n, float e, float edge) { return smoothstep(0.0, edge, n + edge - e * (1.0 + edge)); }

// additive 0=上書き 1=加算
vec4 emit(vec3 rgb, float a, float additive) { return vec4(rgb * a, a * (1.0 - additive)); }

// 周囲の術の光。岩や氷など固い形に。
vec3 fxLights(vec3 p, vec3 n) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < uLightCount; i++) {
        vec3 d = uLightPos[i].xyz - p;
        float l = length(d), k = sat(1.0 - l / uLightPos[i].w);
        sum += uLightCol[i] * k * k * (0.35 + 0.65 * sat(dot(n, d / max(l, 1e-4))));
    }
    return sum;
}
