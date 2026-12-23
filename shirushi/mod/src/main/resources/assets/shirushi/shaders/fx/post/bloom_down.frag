uniform sampler2D uTex;
uniform vec2 uTexel;
uniform int uFirst;
in vec2 vUv;
out vec4 fragColor;
vec3 t(float x, float y) { return min(texture(uTex, vUv + vec2(x, y) * uTexel).rgb, vec3(24.0)); }
void main() {
    vec3 a = t(-2., 2.), b = t(0., 2.), c = t(2., 2.), d = t(-2., 0.), e = t(0., 0.), f = t(2., 0.),
         g = t(-2., -2.), h = t(0., -2.), i = t(2., -2.), j = t(-1., 1.), k = t(1., 1.), l = t(-1., -1.), m = t(1., -1.);
    vec3 s = e * 0.125 + (a + c + g + i) * 0.03125 + (b + d + f + h) * 0.0625 + (j + k + l + m) * 0.125;
    if (uFirst == 1) {
        float mx = max(max(s.r, s.g), s.b);
        s *= smoothstep(0.55, 1.5, mx);   // 1を超える光だけが滲む
        s = min(s, vec3(9.0));
    }
    fragColor = vec4(s, 1.0);
}
