#version 330 core
// 真空の大鈴。空気の無い球。向こうの景色を縁ほど強く曲げ、光を吸って暗く沈め、捩れて吸われる風の筋と、鈴の鳴り口だけが銀の線で浮く
#moj_import <ninkai:fx_common.glsl>
in vec3 vPos;
uniform mat4 ViewProj;
uniform vec3 Off;       // 芯（カメラから）
uniform sampler2D Scene;
uniform sampler2DArray Tiles;
uniform float NoiseLayer;
uniform float Time;
uniform float Radius;
uniform vec3 Up;        // 鈴の釣り手の向き
uniform vec3 Front;     // 鳴り口の溝が走る向き（Up に直角）
uniform vec4 Mood;      // 暗さ, 曲がり, 線の濃さ, 漏れる光
uniform vec4 Open;      // 現れ 0..1, 震え, 割れ 0..1, 昼夜の明るさ
layout(location = 0) out vec4 o;

vec3 look(vec2 uv) { return texture(Scene, clamp(uv, vec2(0.003), vec2(0.997))).rgb; }

// 鈴の表の線。x=銀の線 y=鳴り口の闇（光）
vec2 relief(vec3 n) {
    vec3 side = cross(Up, Front);
    float y = dot(n, Up), x = dot(n, Front), z = dot(n, side);
    // 吸われる風の筋。頂から鳴り口へ、捩れながら流れ落ちる筆の線
    float a = (atan(z, x) / 6.2831853 + 0.21 * y + 0.10 * y * y * y) * 9.0 - Time * 0.022, id = mod(floor(a + 0.5), 9.0), f = 0.5 - abs(fract(a) - 0.5);
    float h = fract(id * 0.618 + 0.17), aw = (0.030 + 0.075 * h * (0.55 + 0.45 * sin(y * 2.6 + id * 2.1))) / max(sqrt(1.0 - y * y), 0.16);
    float dry = texture(Tiles, vec3(id * 0.37 + a * 0.35, y * 0.55 + Time * 0.012 + h, NoiseLayer)).b;
    float ribs = smoothstep(aw, aw * 0.35, f) * smoothstep(0.30, 0.46, dry + 0.10 * h) * smoothstep(0.985, 0.86, abs(y));
    // 下半分: 鳴り口。まっすぐな溝と、両端の丸い穴
    float slot = y < -0.16 ? smoothstep(0.075, 0.055, abs(z)) * smoothstep(0.80, 0.77, abs(x)) : 0.0;
    float hole = y < 0.0 ? smoothstep(0.170, 0.150, length(vec2(abs(x) - 0.80, z))) : 0.0;
    float mouth = max(slot, hole);
    float lip = 0.0;
    if (y < -0.10) {
        float d = max(abs(z) - 0.065, abs(x) - 0.80);
        d = min(d, length(vec2(abs(x) - 0.80, z)) - 0.16);
        lip = smoothstep(0.045, 0.012, abs(d - 0.03));
    }
    return vec2(max(ribs * 0.85, lip), mouth);
}

void main() {
    vec3 rd = normalize(vPos);
    float b = dot(Off, rd), d2 = max(dot(Off, Off) - b * b, 0.0), R = Radius;
    float q = sqrt(d2) / R;
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec4 cc = ViewProj * vec4(Off, 1.0);
    vec2 mid = cc.w > 0.01 ? cc.xy / cc.w * 0.5 + 0.5 : uv;
    vec2 to = uv - mid;
    if (b < 0.0 || q > 1.42) discard;

    if (q > 1.0) {
        // 球の外の空気も、芯へ向かって引き伸ばされる
        float k = smoothstep(1.42, 1.0, q);
        float s = 1.0 + Mood.y * 0.55 * k * k;
        float an = 0.55 * Mood.y * k * k;
        to = mat2(cos(an), sin(an), -sin(an), cos(an)) * to;
        vec3 c = look(mid + to * s);
        float dark = Mood.x * k * k * 0.55;
        // 張りつめた縁の光
        c = mix(c, vec3(0.03, 0.04, 0.07), dark);
        c += vec3(0.86, 0.93, 1.0) * smoothstep(1.035, 1.0, q) * 0.55 * Mood.z * Open.w;
        vec4 cp = ViewProj * vec4(rd * b, 1.0);
        gl_FragDepth = clamp(cp.z / cp.w * 0.5 + 0.5, 0.0, 1.0);
        o = vec4(c, 1.0);
        return;
    }
    float th = sqrt(max(R * R - d2, 0.0)), t0 = b - th, t1 = b + th;
    bool inside = t0 < 0.05;
    vec3 n0 = (rd * t0 - Off) / R, n1 = (rd * t1 - Off) / R;
    // 縁ほど裏返る曲がり
    float q2 = q * q, bend = 1.0 - Mood.y * (0.10 + 1.75 * q2 * q2), an = Mood.y * (0.35 + 1.1 * q2 * q2);
    vec2 p = mat2(cos(an), -sin(an), sin(an), cos(an)) * to * bend;
    vec2 fringe = to * 0.045 * Mood.y * q2;
    vec3 bg = vec3(look(mid + p + fringe).r, look(mid + p).g, look(mid + p - fringe).b);
    float lum = dot(bg, vec3(0.3, 0.55, 0.15));
    // 色と明るさを吸う。人の形が読めるように、明暗を二段に締める
    vec3 cool = mix(vec3(0.020, 0.026, 0.050), vec3(0.42, 0.52, 0.66), smoothstep(0.10, 0.75, lum));
    vec3 c = mix(bg, cool, 0.35 + 0.60 * Mood.x);
    c *= 1.0 - Mood.x * (0.30 + 0.55 * smoothstep(0.25, 0.98, q));
    // 芯へ巻き込む、かすかな墨の筋
    float ang = atan(dot(n1, cross(Up, Front)), dot(n1, Front));
    float ink = texture(Tiles, vec3(ang / 6.2831853 * 2.0 + q * 1.1 - Time * 0.012, q * 0.9 + Time * 0.035, NoiseLayer)).b;
    c *= 1.0 - 0.45 * Mood.x * smoothstep(0.45, 0.75, ink) * (1.0 - q2 * 0.4);

    vec2 fr = inside ? vec2(0.0) : relief(n0), bk = relief(n1);
    vec3 silver = vec3(0.86, 0.93, 1.0) * Open.w;
    float edge = pow(1.0 - sqrt(max(1.0 - q2, 0.0)), 2.2);
    vec3 L = normalize(vec3(-0.35, 0.8, -0.3));
    float lit = 0.45 + 0.55 * smoothstep(-0.1, 0.5, dot(n0, L)), litb = 0.35 + 0.30 * smoothstep(-0.2, 0.5, dot(n1, -L));
    c += silver * bk.x * 0.22 * litb * Mood.z;
    c = mix(c, vec3(0.006, 0.008, 0.016), fr.y * 0.85 * Mood.x);
    c = mix(c, silver * (0.55 + 0.45 * lit), fr.x * 0.78 * Mood.z * (0.55 + 0.45 * lit));
    // 縁の輪郭（二段）と、塗りの照り
    c = mix(c, silver, smoothstep(0.50, 0.56, edge) * 0.55 * Mood.z);
    c += silver * smoothstep(0.80, 0.88, edge) * 0.55 * Mood.z;
    if (!inside) {
        // 照りは丸ではなく、縁に沿う三日月
        float moon = smoothstep(0.70, 0.76, q) * smoothstep(0.90, 0.85, q) * smoothstep(0.50, 0.62, dot(n0, L));
        c += silver * moon * 0.42 * Mood.z;
    }
    // 割れる前: 鳴り口と筋から白い光が漏れる
    float leak = Mood.w * (max(fr.y, bk.y * 0.6) + fr.x * 0.6 + 0.22 * edge);
    c += vec3(0.95, 0.98, 1.0) * leak * 1.6;
    c = mix(c, vec3(1.0), clamp(Open.z, 0.0, 1.0));
    float t = inside ? min(t1, 0.2) : t0;
    vec4 cp = ViewProj * vec4(rd * t, 1.0);
    gl_FragDepth = clamp(cp.z / cp.w * 0.5 + 0.5, 0.0, 1.0);
    o = vec4(c, 1.0);
}
