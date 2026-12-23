// FX シェーダー共通部。深度の線形化・位置の復元・雑音・霧。
uniform vec2 ScreenSize;
uniform vec2 NearFar;

float linDepth(float z) {
    float n = NearFar.x, f = NearFar.y;
    float ndc = z * 2.0 - 1.0;
    return 2.0 * n * f / (f + n - ndc * (f - n));
}

vec3 rebuildPos(mat4 inv, vec2 uv, float z) {
    vec4 p = inv * vec4(vec3(uv, z) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1, 0)), f.x), mix(hash12(i + vec2(0, 1)), hash12(i + vec2(1, 1)), f.x), f.y);
}
