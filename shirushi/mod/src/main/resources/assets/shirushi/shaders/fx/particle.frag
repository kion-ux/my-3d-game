// 粒子。aData = (コマ番号, 侵食, 熱, 種)
// シートの R=階調表の横位置 G=侵食の地図 B=光る芯 A=形
#include <frag.glsl>
uniform vec4 uSprite;
uniform vec3 uGrid;
uniform float uRampRow;
uniform float uAdditive;
uniform float uSoft;
uniform float uEdge;
uniform float uCameraFade;

vec4 cell(float f) {
    vec2 c = vec2(mod(f, uGrid.x), floor(f / uGrid.x + 0.001));
    return texture(uTex, uSprite.xy + (c + clamp(vUv, 0.006, 0.994)) / uGrid.xy * uSprite.zw);
}

void main() {
    float f0 = floor(vData.x);
    vec4 t = cell(f0);
    if (uGrid.z > 1.5) t = mix(t, cell(min(f0 + 1.0, uGrid.z - 1.0)), fract(vData.x));
    float a = t.a * erode(t.g, vData.y, uEdge) * vColor.a;
    if (a < 0.003) discard;
    a *= uSoft > 0.0 ? softFade(uSoft) : 1.0;
    a *= smoothstep(0.12, uCameraFade, length(vWorld));
    vec3 col = ramp(uRampRow, t.r * vData.z) * vColor.rgb * (1.0 + t.b * 1.6);
    fragColor = emit(col, a, uAdditive);
}
