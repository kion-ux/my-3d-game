uniform sampler2D uTex;
uniform vec2 uTexel;
uniform float uWeight;
in vec2 vUv;
out vec4 fragColor;
vec3 t(float x, float y) { return texture(uTex, vUv + vec2(x, y) * uTexel).rgb; }
void main() {
    vec3 s = t(0., 0.) * 4.0 + (t(-1., 0.) + t(1., 0.) + t(0., -1.) + t(0., 1.)) * 2.0 + t(-1., -1.) + t(1., -1.) + t(-1., 1.) + t(1., 1.);
    fragColor = vec4(s / 16.0 * uWeight, 1.0);
}
