#version 330 core
// 後がけの灯り。深度から位置と法線を起こし、写っている色を素材の色とみなして照らす。
#moj_import <ninkai:fx_common.glsl>
flat in vec3 vCenter;
flat in mat3 vAxes;
flat in vec4 vRect; // x=半径
flat in vec4 vTint;
flat in vec4 vP0;
flat in uvec4 vP1;
flat in vec4 vLit;
uniform sampler2D SceneDepth;
uniform sampler2D SceneColor;
uniform mat4 InvViewProj;
uniform vec4 FogColor;
uniform vec2 FogRange;
layout(location = 0) out vec4 fragColor;

vec3 at(ivec2 p) {
    p = clamp(p, ivec2(0), ivec2(ScreenSize) - 1);
    return rebuildPos(InvViewProj, (vec2(p) + 0.5) / ScreenSize, texelFetch(SceneDepth, p, 0).r);
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    float z = texelFetch(SceneDepth, px, 0).r;
    if (z >= 1.0) discard;
    vec3 p = at(px);
    vec3 d = vCenter - p;
    float r2 = dot(d, d) / (vRect.x * vRect.x);
    if (r2 >= 1.0) discard;
    // 輪郭をまたがない側の差分から法線を作る
    vec3 l = p - at(px - ivec2(1, 0)), r = at(px + ivec2(1, 0)) - p;
    vec3 b = p - at(px - ivec2(0, 1)), u = at(px + ivec2(0, 1)) - p;
    vec3 n = normalize(cross(dot(l, l) < dot(r, r) ? l : r, dot(b, b) < dot(u, u) ? b : u));
    float nl = dot(n, normalize(d));
    float atten = (1.0 - r2) * (1.0 - r2) / (1.0 + 5.0 * r2);
    float k = atten * (0.22 + 0.78 * max(nl, 0.0)) * vTint.a * 4.0;
    vec3 c = texelFetch(SceneColor, px, 0).rgb;
    float m = max(max(c.r, c.g), max(c.b, 0.004));
    // 暗い夜の画面からでも素材の色味を取り出す
    vec3 albedo = c / m * pow(m, 0.42);
    float fog = clamp((length(p) - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    vec3 lit = albedo * vTint.rgb * k * (1.0 - fog);
    fragColor = vec4(lit * (1.0 - c * 0.75), 0.0);
}
