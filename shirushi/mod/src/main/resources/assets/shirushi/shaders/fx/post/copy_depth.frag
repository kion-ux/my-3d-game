uniform sampler2D uDepth;
in vec2 vUv;
out vec4 fragColor;
void main() { gl_FragDepth = texture(uDepth, vUv).r; fragColor = vec4(0.0); }
