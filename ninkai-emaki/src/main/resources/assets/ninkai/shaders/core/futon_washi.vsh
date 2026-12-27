#version 330 core
// 千本風車。FIELD=野の風車（1本が1インスタンス） / PETAL=千切れた紙片（1枚が1インスタンス） / どちらでもない=その場で組んだ模型
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;   // u, v, 素材（層の番号。FIELD では 100=柄の紙 + 羽根は .5）, 陰
#if defined(FIELD) || defined(PETAL)
layout(location = 3) in vec4 I0;
layout(location = 4) in vec4 I1;
layout(location = 5) in vec4 I2;
#endif
uniform mat4 ViewProj;
uniform vec3 Off;      // 原点 - カメラ
uniform float Age;
uniform float Angle;   // すべての風車に共通の、これまでに回った角度
uniform float WindT;   // 風の時計。止まれば止まる
uniform vec4 Wind;     // xz=向き, z=強さ, w=うねり
uniform vec4 Shock;    // xy=中心, z=弾けてからの tick（負=まだ）, w=広がる速さ
uniform vec4 Spin;     // 紙片の渦: xy=軸, z=回る量, w=モード（1=風に巻かれて回る, 0=弾け飛ぶ）
uniform vec2 LightOne; // 模型の明るさ（ブロック, 空）

out vec3 vPos;
out vec3 vNrm;
out vec2 vUv;
out vec2 vLight;
out float vAo;
out float vSeed;
out float vGone;
flat out int vMat;

float back(float t) {
    t = clamp(t, 0.0, 1.0) - 1.0;
    return 1.0 + t * t * (2.9 * t + 1.9);
}
mat3 rotX(float a) { float c = cos(a), s = sin(a); return mat3(1, 0, 0, 0, c, s, 0, -s, c); }
mat3 rotY(float a) { float c = cos(a), s = sin(a); return mat3(c, 0, -s, 0, 1, 0, s, 0, c); }

void main() {
    vec3 p = Pos, n = Nrm;
    vUv = Uv.xy;
    vAo = Uv.w;
    vGone = 0.0;
#if defined(FIELD)
    vec3 root = I0.xyz;
    float size = I0.w, yaw = I1.x, h = I1.y, birth = I1.w, seed = I2.w;
    float t = Age - birth, g = back(t / 7.0), open = back((t - 3.0) / 6.0);
    vec2 from = root.xz - Shock.xy;
    float dist = length(from), hit = Shock.z - dist / Shock.w;
    bool wheel = fract(Uv.z) > 0.25;
    vMat = int(Uv.z) >= 100 ? int(I2.x) + int(Uv.z) - 100 : int(Uv.z);
    if (hit > 0.0) open *= hit < 1.6 ? 1.0 + 0.25 * hit : 0.0;
    float top = h * g;
    if (wheel) {
        float a = I1.z + Angle * I2.z, c = cos(a), s = sin(a);
        p.xy = mat2(c, s, -s, c) * p.xy;
        n.xy = mat2(c, s, -s, c) * n.xy;
        p *= size * open;
        mat3 tilt = rotX(-0.14 - 1.5 * Wind.z - 0.12 * sin(seed * 40.0));
        p = tilt * p;
        n = tilt * n;
        p.y += top;
    } else {
        p.xz *= size;
        p.y *= top;
    }
    float rise = p.y / max(h, 0.01), lie = clamp(rise, 0.0, 1.3);
    p = rotY(yaw) * p;
    n = rotY(yaw) * n;
    // 風の波が野を渡る
    float wave = sin(WindT * 0.21 - dot(root.xz, Wind.xy) * 0.42 + seed * 1.6);
    vec2 lean = Wind.xy * Wind.z * (0.55 + Wind.w * wave) + vec2(sin(WindT * 0.7 + seed * 30.0), cos(WindT * 0.63 + seed * 50.0)) * 0.025 * Wind.z;
    // 逆向きの突風で、軸だけが外へ伏せる
    if (hit > 0.0) lean = mix(lean, from / max(dist, 0.3) * (0.95 * exp(-hit * 0.045) + 0.10 * sin(hit * 0.8 + seed * 9.0) * exp(-hit * 0.07)), smoothstep(0.0, 2.5, hit));
    float bend = pow(lie, 1.6) * h;
    p.xz += lean * bend;
    p.y -= dot(lean, lean) * 0.42 * bend;
    n.y += 0.0;
    p += root;
    // 名残: 竹だけが土へ帰る
    p.y -= max(0.0, hit - 34.0 - seed * 20.0) * 0.06;
    // カメラの鼻先に立つ物は畳む
    p = mix(root - vec3(0.0, 0.5, 0.0), p, smoothstep(1.0, 2.0, length(root + Off + vec3(0.0, h * 0.6, 0.0))));
    vLight = vec2(floor(mod(I2.y, 16.0)), floor(I2.y / 16.0));
    vSeed = seed;
#elif defined(PETAL)
    float seed = I2.z, size = I0.w;
    vMat = int(I2.x);
    vLight = vec2(floor(mod(I2.y, 16.0)), floor(I2.y / 16.0));
    vec3 c = I0.xyz;
    float r1 = fract(seed * 91.7), r2 = fract(seed * 37.3), r3 = fract(seed * 173.1);
    float flat_ = 1.0, near = 1.0;
    mat3 R;
    vec3 stretch = vec3(0.0);
    if (Spin.w > 0.5) {
        // 渦: I0=(半径, 高さ, 始めの角度) I1=(回る速さ, 揺れ, 現れる時, -)
        float a = I0.z + WindT * I1.x, rr = I0.x * (1.0 + 0.12 * sin(WindT * 0.13 + seed * 20.0));
        float y = I0.y + I1.y * sin(WindT * 0.09 * (0.6 + r1) + seed * 40.0);
        c = vec3(Spin.x + cos(a) * rr, y, Spin.y + sin(a) * rr);
        size *= smoothstep(0.0, 12.0, Age - I1.z) * step(Shock.z, 0.0);
        R = rotY(-a + r1 * 6.28) * rotX(WindT * (0.25 + 0.5 * r2) + r3 * 6.28);
        stretch = vec3(-sin(a), 0.0, cos(a)) * size * 0.5;
    } else {
        float t = Shock.z - I1.w;
        if (t <= 0.0) { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); return; }
        float k = 0.085 + 0.05 * r1, e = (1.0 - exp(-k * t)) / k, fall = 0.050 + 0.055 * r2;
        vec3 v0 = I1.xyz;
        c += v0 * e;
        c.y -= fall * (t - e);
        // 逆回りの渦に乗って外へ
        vec2 q = c.xz - Shock.xy;
        float tw = -0.85 * (1.0 - exp(-t * 0.055)) * (0.5 + r3), cs = cos(tw), sn = sin(tw);
        c.xz = Shock.xy + mat2(cs, sn, -sn, cs) * q;
        float ground = I2.w + 0.03 + 0.05 * r1;
        near = smoothstep(0.0, 1.6, c.y - ground);
        float sway = 0.55 * (1.0 - exp(-t * 0.05)) * near;
        c.xz += sway * vec2(sin(t * (0.10 + 0.08 * r1) + seed * 60.0), cos(t * (0.09 + 0.08 * r2) + seed * 80.0));
        c.y = max(c.y, ground);
        float tum = (t * (0.5 + 0.7 * r1) * exp(-t * 0.012)) + r3 * 6.28;
        R = rotY(r2 * 6.28 + t * 0.07 * near + tw) * rotX(mix(0.0, mix(tum, 0.9 * sin(t * 0.17 + seed * 44.0), smoothstep(20.0, 50.0, t)), near) + 1.5708);
        stretch = v0 * exp(-k * t) * 0.55;
        vGone = smoothstep(95.0, 150.0, t + seed * 40.0);
    }
    p = vec3(Pos.x, Pos.y, 0.22 * Pos.x * Pos.x) * size;
    n = R * normalize(vec3(-0.44 * Pos.x, 0.0, 1.0));
    p = R * p + c + stretch * Pos.y;
    vSeed = seed;
#else
    vMat = int(Uv.z);
    vLight = LightOne;
    vSeed = 0.37;
#endif
    vPos = p + Off;
    vNrm = n;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
