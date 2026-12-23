#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec4 EdgeColor; // a = 縁が光を無視する割合

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec2 texCoord0;
in vec2 cell;
in float threshold;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float value(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.1) discard;
    // 絵と同じ画素の粒（1px に2テクセル）で欠けさせ、滲みの塊と細かい粒を混ぜる
    vec2 p = floor(cell * 2.0) / 2.0;
    float n = value(p * 0.32) * 0.55 + value(p * 0.9 + 17.0) * 0.30 + hash(p * 2.0 + 5.0) * 0.15;
    n = clamp((n - 0.16) / 0.68, 0.0, 0.999);
    if (n < threshold) discard;
    vec4 lit = color * vertexColor * lightMapColor;
    float edge = threshold <= 0.004 ? 0.0 : 1.0 - smoothstep(threshold + 0.03, threshold + 0.16, n);
    vec3 rim = EdgeColor.rgb * mix(vertexColor.rgb * lightMapColor.rgb, vec3(1.0), EdgeColor.a);
    float core = threshold <= 0.004 ? 0.0 : 1.0 - smoothstep(threshold, threshold + 0.05, n);
    rim = mix(rim, mix(rim, vec3(1.0), 0.55), core * EdgeColor.a);
    lit.rgb = mix(lit.rgb, rim, edge);
    fragColor = linear_fog(vec4(lit.rgb, 1.0) * ColorModulator, vertexDistance, FogStart, FogEnd, FogColor);
}
