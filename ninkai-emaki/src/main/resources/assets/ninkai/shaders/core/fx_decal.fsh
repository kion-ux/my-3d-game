#version 330 core
#moj_import <ninkai:fx_common.glsl>
flat in vec3 vCenter;
flat in mat3 vAxes;
flat in vec4 vRect;
flat in vec4 vTint;
flat in vec4 vP0;
flat in uvec4 vP1;
flat in vec4 vLit;
uniform sampler2DArray Sprites;
uniform sampler2DArray Tiles;
uniform sampler2D Ramps;
uniform sampler2D SceneDepth;
uniform mat4 InvViewProj;
uniform float PageSize;
uniform vec4 FogColor;
uniform vec2 FogRange;
layout(location = 0) out vec4 fragColor;

vec3 rampAt(float h) {
    return texture(Ramps, vec2(clamp(h, 0.0, 1.0) * (255.0 / 256.0) + 0.5 / 256.0, (float(vP1.y) + 0.5) / 256.0)).rgb;
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    float z = texelFetch(SceneDepth, px, 0).r;
    if (z >= 1.0) discard;
    vec3 p = rebuildPos(InvViewProj, gl_FragCoord.xy / ScreenSize, z);
    vec3 l = (p - vCenter) * vAxes;
    if (any(greaterThan(abs(l), vec3(1.0)))) discard;
    // 投影方向に背を向けた面（段差の側面）は筋になるので消していく
    vec3 nrm = normalize(cross(dFdx(p), dFdy(p)));
    float face = abs(dot(nrm, normalize(vAxes[1])));
    float a0 = smoothstep(0.25, 0.6, face) * smoothstep(1.0, 0.6, abs(l.y));
    vec2 q = l.xz;
    vec2 suv = q * 0.5 + 0.5;
    int mode = int(vP1.x & 15u);
    vec4 t;
    float r = length(q);
    if (mode == 2) { // やわらかな円（影・光だまり）
        float g = max(0.0, 1.0 - r);
        t = vec4(g, 1.0, g, smoothstep(0.0, 0.7, g));
    } else if (mode == 6) { // 輪: rect.x=半径 rect.y=太さ rect.z=雑音の量 rect.w=回転
        float an = atan(q.y, q.x) / 6.2831853;
        float w = texture(Tiles, vec3(an * 4.0 + vRect.w, r * 0.7, float(vP1.z))).b - 0.5;
        float d = abs(r - vRect.x + w * vRect.z) / max(vRect.y, 1e-3);
        float g = max(0.0, 1.0 - d);
        t = vec4(g * g * 1.3, 1.0, clamp(g + w * 0.4, 0.0, 1.0), g) * smoothstep(1.0, 0.95, r);
    } else if (mode == 3) { // 敷き詰め模様を円で抜く（霜・沼・水たまり）: rect.xy=倍率 rect.zw=ずれ
        t = texture(Tiles, vec3(q * vRect.xy + vRect.zw, float(vP1.z)));
        if (vP1.w == 255u) {
            t.b = clamp(t.b * 0.45 + (1.0 - r) * 1.1, 0.0, 1.0);
        } else {
            // 2枚目の模様で縁を不揃いに欠けさせ、外へ向かって冷ます
            float nz = texture(Tiles, vec3(q * 0.42 + vRect.wz * 0.3 + 0.37, float(vP1.w))).b;
            t.b = clamp((1.0 - r) * 1.55 + (nz - 0.55) * 1.1, 0.0, 1.0);
            t.r *= mix(0.45, 1.0, smoothstep(0.0, 0.55, t.b - vP0.x));
        }
        t.a *= smoothstep(1.0, 0.98, r);
    } else {
        vec2 uv = mix(vRect.xy, vRect.zw, suv);
        if ((vP1.x & 16u) != 0u) {
            uv = (floor(uv * PageSize) + 0.5) / PageSize;
        }
        t = textureLod(Sprites, vec3(uv, float(vP1.z)), 0.0);
        t.rgb /= max(t.a, 1.0 / 255.0);
    }
    float e = vP0.x * 1.06;
    float keep = e <= 0.0 ? 1.0 : smoothstep(e - 0.12, e + 0.004, t.b);
    float alpha = t.a * keep * vTint.a * a0;
    if (alpha <= 0.003) discard;
    float heat = t.r * vP0.y * 4.0;
    vec3 rgb = mode == 1 ? t.rgb * vTint.rgb : rampAt(heat) * vTint.rgb;
    float add = vP0.z <= 0.5 ? t.g * vP0.z * 2.0 : mix(t.g, 1.0, (vP0.z - 0.5) * 2.0);
    if (mode == 1) add = 0.0;
    rgb *= mix(vLit.rgb, vec3(1.0), add);
    float cover = add * clamp(max(rgb.r, max(rgb.g, rgb.b)), 0.0, 1.0) * 0.66;
    vec4 o = vec4(rgb * alpha, alpha * (1.0 - add + cover));
    float fog = clamp((length(p) - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    o.rgb = mix(o.rgb, FogColor.rgb * o.a, fog);
    fragColor = o;
}
