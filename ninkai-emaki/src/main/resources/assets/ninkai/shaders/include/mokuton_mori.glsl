// 木立の共通部。木ごとの値・風・影の地図・靄。
uniform vec4 Tree[48];   // 根元 xyz(カメラ相対), 伸び
uniform vec4 Form[48];   // 大きさ, 太り, 別の形への移り, 崩れ
uniform vec4 More[48];   // 持ち上がり, 色の偏り
uniform vec4 Wind;       // 向き xz, 強さ, 時刻(tick)
uniform vec4 Center;     // 森の中心 xyz(カメラ相対), 半径
uniform vec4 Leaf;       // 葉の種類 今, 次, 移り, 開き
uniform vec4 Fly;        // 離れ始め, かかる長さ, 落ち始め, 埋もれ
uniform vec4 Fold;       // 閉じ, 波の強さ
uniform vec3 SunDir, SunCol, SkyCol, LandCol;
uniform vec4 FogCol;
uniform vec4 Cover;      // 苔, 雪, 光の筋
uniform sampler2D Skin;
uniform sampler2D Shade;
uniform mat4 LightProj;
uniform float ShadeOn, ShadeSize;

float h11(float p) { p = fract(p * 0.1031); p *= p + 33.33; p *= p + p; return fract(p); }
float h13(vec3 p) { p = fract(p * 0.1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
float n3(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(h13(i), h13(i + vec3(1, 0, 0)), f.x), mix(h13(i + vec3(0, 1, 0)), h13(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(h13(i + vec3(0, 0, 1)), h13(i + vec3(1, 0, 1)), f.x), mix(h13(i + vec3(0, 1, 1)), h13(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

// 風のしなり。うねりが風下へ渡っていく
vec3 sway(vec3 p, float flex, float seed) {
    float t = Wind.w * 0.05, g = Wind.z;
    float far = dot(p.xz, Wind.xy);
    float roll = sin(t * 2.1 - far * 0.10 + seed * 1.7) * 0.5 + sin(t * 3.7 - far * 0.23 + seed * 5.0) * 0.22;
    float f = flex * flex;
    return vec3(Wind.x, -0.22, Wind.y) * f * g * (1.9 + 1.7 * roll) + vec3(sin(t * 5.1 + seed * 40.0), sin(t * 4.3 + seed * 70.0), cos(t * 4.7 + seed * 55.0)) * f * (0.05 + 0.10 * g);
}

float sunlit(vec3 rel, vec3 n) {
    if (ShadeOn <= 0.0) return 1.0;
    vec4 q = LightProj * vec4(rel + n * 0.10, 1.0);
    vec3 s = q.xyz * 0.5 + 0.5;
    if (any(lessThan(s, vec3(0.0))) || any(greaterThan(s, vec3(1.0)))) return 1.0;
    float px = 1.0 / ShadeSize, z = s.z - 0.0012;
    float l = step(z, texture(Shade, s.xy).r) * 0.4;
    l += step(z, texture(Shade, s.xy + vec2(px, px * 0.4)).r) * 0.15 + step(z, texture(Shade, s.xy + vec2(-px, -px * 0.4)).r) * 0.15;
    l += step(z, texture(Shade, s.xy + vec2(-px * 0.4, px)).r) * 0.15 + step(z, texture(Shade, s.xy + vec2(px * 0.4, -px)).r) * 0.15;
    return mix(1.0, l, ShadeOn);
}

vec3 mist(vec3 c, vec3 rel) {
    float d = length(rel);
    return mix(c, FogCol.rgb, 1.0 - exp(-d * FogCol.a));
}
