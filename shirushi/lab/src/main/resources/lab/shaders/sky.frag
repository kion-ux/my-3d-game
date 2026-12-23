#version 150 core
in vec2 vUv; out vec4 fragColor;
uniform mat4 uInv; uniform vec3 uTop, uHorizon; uniform float uNight;
float h(vec3 p) { return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453); }
void main() {
    vec4 a = uInv * vec4(vUv * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = normalize(a.xyz / a.w);
    vec3 c = mix(uHorizon, uTop, smoothstep(-0.02, 0.45, d.y));
    if (uNight > 0.5 && d.y > 0.0) { vec3 g = floor(d * 90.0); c += step(0.9965, h(g)) * 0.7 * smoothstep(0.0, 0.3, d.y); }
    fragColor = vec4(c, 1.0);
}
