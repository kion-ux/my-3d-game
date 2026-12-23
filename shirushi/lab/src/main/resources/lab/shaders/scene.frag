#version 150 core
in vec2 vUv; in vec4 vColor; in float vDist;
uniform sampler2D uTex; uniform vec3 uLight; uniform vec4 uFog; uniform int uShade;
out vec4 fragColor;
void main() {
    vec4 c = texture(uTex, vUv) * vColor;
    if (c.a < 0.1) discard;
    if (uShade != 2) c.rgb *= uLight;
    c.rgb = mix(c.rgb, uFog.rgb, smoothstep(uFog.a * 0.55, uFog.a, vDist));
    fragColor = vec4(c.rgb, uShade == 2 ? c.a : 1.0);
}
