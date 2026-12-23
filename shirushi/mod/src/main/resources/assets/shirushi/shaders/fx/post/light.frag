// 深度から地形の位置と向きを復元し、点光源で照らす。影パックがなくても炎が壁を照らす。
#include <common.glsl>
in vec2 vUv;
out vec4 fragColor;
uniform vec4 uLight;
uniform vec3 uColor;

vec3 pos(vec2 uv) {
    vec4 p = uInvViewProj * vec4(vec3(uv, texture(uSceneDepth, uv).r) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    vec3 p = pos(vUv);
    vec3 d = uLight.xyz - p;
    float l = length(d);
    if (l > uLight.w) discard;
    vec2 e = 1.0 / uScreen;
    // 段差をまたがない側の隣を選んで法線を作る
    vec3 r = pos(vUv + vec2(e.x, 0.0)) - p, q = p - pos(vUv - vec2(e.x, 0.0));
    vec3 u = pos(vUv + vec2(0.0, e.y)) - p, v = p - pos(vUv - vec2(0.0, e.y));
    vec3 dx = dot(r, r) < dot(q, q) ? r : q, dy = dot(u, u) < dot(v, v) ? u : v;
    vec3 n = normalize(cross(dx, dy) + vec3(1e-9));
    float k = 1.0 - l / uLight.w;
    float at = k * k * (1.0 + 2.0 * k);
    float wrap = 0.22 + 0.78 * sat(dot(n, d / max(l, 1e-3)) * 0.85 + 0.15);
    vec3 c = texture(uSceneColor, vUv).rgb;
    // 夜でも照らされた色が出るよう、暗い画素は色相だけ借りる
    float m = max(max(c.r, c.g), c.b);
    vec3 albedo = mix(c / (m + 0.05) * 0.5, c, smoothstep(0.02, 0.5, m));
    fragColor = vec4(uColor * at * wrap * albedo, 1.0);
}
