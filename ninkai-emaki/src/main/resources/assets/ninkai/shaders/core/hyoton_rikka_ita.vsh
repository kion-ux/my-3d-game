#version 330 core
// 六花の板。はじめから割れ口で分かれた七十二片でできていて、鳴った瞬間にほどけて浮く
layout(location = 0) in vec2 Pos;   // 結晶の座標
layout(location = 1) in vec4 Kake;  // 片の芯 xy, 種, 種
uniform mat4 ViewProj;
uniform vec3 Shin, Jx, Jy, Jz;      // 芯（目から）, 結晶の軸（横・上・縦）
uniform vec4 Mawari;
uniform float Hodoke;               // 鳴ってからの tick。0 で割れていない
out vec3 vPos;
out vec2 vP;
flat out vec3 nX;
flat out vec3 nY;
flat out vec3 nZ;
flat out float vTane;

vec3 mawasu(vec3 v, vec3 k, float a) {
    float c = cos(a), s = sin(a);
    return v * c + cross(k, v) * s + k * dot(k, v) * (1.0 - c);
}

void main() {
    vP = Pos;
    vTane = Kake.z;
    vec3 c = (Jx * Kake.x + Jz * Kake.y) * Mawari.z, p = (Jx * (Pos.x - Kake.x) + Jz * (Pos.y - Kake.y)) * Mawari.z;
    nX = Jx;
    nY = Jy;
    nZ = Jz;
    if (Hodoke > 0.0) {
        float w = Kake.w * 6.2831853, r = length(Kake.xy), t = max(0.0, Hodoke - r * 3.0), a = 1.0 - exp(-t * 0.13);
        vec3 k = normalize(Jx * cos(w) + Jz * sin(w));
        float turn = a * (0.18 + 0.75 * Kake.z) + t * 0.006 * (Kake.w - 0.3);
        p = mawasu(p, k, turn);
        nX = mawasu(nX, k, turn);
        nY = mawasu(nY, k, turn);
        nZ = mawasu(nZ, k, turn);
        c += normalize(c + vec3(1e-4)) * a * (0.6 + 1.8 * Kake.w) + Jy * (a * (0.5 + 3.4 * Kake.z) + t * 0.02);
    }
    vPos = Shin + c + p;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
