#version 150 core
in vec3 aPos; in vec2 aUv; in vec4 aColor; in vec3 aNormal;
uniform mat4 uModel, uView, uProj;
uniform int uShade;
out vec2 vUv; out vec4 vColor; out float vDist;
void main() {
    vec4 w = uModel * vec4(aPos, 1.0);
    vUv = aUv;
    float k = 1.0;
    if (uShade == 1) {
        // 斜め上から二本の平行光。明るさ0.4の環境光に0.6を足す
        vec3 n = normalize(mat3(uModel) * aNormal);
        vec3 a = normalize(vec3(0.2, 1.0, -0.7)), b = normalize(vec3(-0.2, 1.0, 0.7));
        k = min(1.0, (max(0.0, dot(a, n)) + max(0.0, dot(b, n))) * 0.6 + 0.4);
    }
    vColor = vec4(aColor.rgb * k, aColor.a);
    vec4 v = uView * w;
    vDist = length(v.xyz);
    gl_Position = uProj * v;
}
