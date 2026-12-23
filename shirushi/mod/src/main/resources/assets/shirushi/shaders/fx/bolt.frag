// 稲妻。帯の中央が白熱した芯、外側が色つきの滲み。
#include <frag.glsl>
uniform vec3 uCore;
uniform vec3 uGlow;
uniform float uFade;
void main() {
    float d = abs(vUv.y - 0.5) * 2.0;
    float jag = texture(uNoise, vec2(vUv.x * 3.0 + vData.x, uTime * 2.0)).r;
    float core = smoothstep(0.20, 0.10, d * (0.8 + jag * 0.5));
    float glow = exp(-d * d * 9.0) * 0.55 + exp(-d * 3.2) * 0.18;
    glow *= smoothstep(1.0, 0.8, d);
    float ends = smoothstep(0.0, 0.02, vUv.x);
    vec3 c = uCore * core + uGlow * glow;
    fragColor = vec4(c * uFade * ends * vColor.a, core * uFade * 0.6 * ends);
}
