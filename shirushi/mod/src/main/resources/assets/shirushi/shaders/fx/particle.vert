#include <common.glsl>
in vec3 aPos;
in vec2 aUv;
in vec4 aColor;
in vec4 aNormal;
in vec4 aData;
out vec2 vUv;
out vec4 vColor;
out vec3 vNormal;
out vec4 vData;
out vec3 vWorld;
void main() {
    vec4 w = uModel * vec4(aPos, 1.0);
    vWorld = w.xyz;
    vNormal = normalize(uNormalMat * aNormal.xyz + vec3(1e-6));
    vUv = aUv; vColor = aColor; vData = aData;
    gl_Position = uProj * uView * w;
}
