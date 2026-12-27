#version 330 core
// 葉の房。芽吹き・開き・移ろい・離れて舞う・地に落ちるまでを、房ごとの種で少しずつずらす。
#moj_import <ninkai:mokuton_mori.glsl>
layout(location = 0) in vec4 A;   // 付け根 xyz, 生まれ
layout(location = 1) in vec4 N;   // 樹冠の向き xyz, 大きさ
layout(location = 2) in vec4 Q;   // 角 xy, 種, しなり
layout(location = 3) in vec4 L;   // 落ちる所 xyz, 木の番号
uniform mat4 ViewProj;
out vec3 rel;
out vec3 nrm;
out vec2 uv;
flat out vec4 kind;   // 種類, 種, 色の偏り, 欠け
out float high;

void main() {
    int i = int(L.w + 0.5);
    vec4 t = Tree[i], f = Form[i], m = More[i];
    float s = Q.z, s2 = h11(s * 977.0 + 3.1), s3 = h11(s * 311.0 + 7.7), s4 = h11(s * 733.0 + 1.3);
    float time = Wind.w;
    vec3 base = A.xyz * f.x;
    base.y += m.x * smoothstep(0.0, 1.3, A.y);
    vec3 at = t.xyz + base;
    vec3 fromC = at - Center.xyz;
    float wave = dot(fromC.xz, Wind.xy) / max(Center.w, 1.0) * 0.5 + 0.5;

    // 移ろい: 波が森を渡る
    float when = clamp(mix(s, wave * 0.8 + s * 0.2, Fold.y), 0.0, 1.0);
    float turn = clamp((Leaf.z * 1.25 - when) / 0.25, 0.0, 1.0);
    float k = turn < 0.5 ? Leaf.x : Leaf.y;
    float dip = mix(1.0, 0.35 + 0.65 * abs(turn * 2.0 - 1.0), step(0.001, Leaf.z) * step(Leaf.z, 0.999));

    float born = smoothstep(0.0, 0.05, t.w - A.w);
    float op = clamp((Leaf.w * 1.45 - s2 * 0.45), 0.0, 1.0);
    op = 1.0 + 2.2 * pow(op - 1.0, 3.0) + 1.2 * pow(op - 1.0, 2.0);
    float size = N.w * born * max(op, 0.0) * dip * mix(0.72, 1.0, f.x);

    // 房の向き。樹冠の外へ少し傾く
    vec3 n = normalize(N.xyz + (vec3(s, s2, s3) - 0.5) * 1.9);
    vec3 e1 = normalize(cross(n, vec3(s3 - 0.5, 0.9, s4 - 0.5))), e2 = cross(n, e1);
    vec3 out1 = normalize(N.xyz);
    vec3 p = at + sway(fromC, Q.w, s);
    float gone = 0.0;

    if (Fly.x >= 0.0) {
        float leave = Fly.x + (wave * 0.55 + s2 * 0.45) * Fly.y;
        float td = time - leave;
        if (td > 0.0) {
            // 枝を離れ、森の中心を巡る嵐になる
            float a0 = atan(fromC.z, fromC.x), r0 = length(fromC.xz);
            float rr = mix(r0, 3.2 + s3 * s3 * Center.w * 0.80, smoothstep(0.0, 26.0, td)), sp = mix(0.045, 0.30, smoothstep(0.0, 16.0, td)) * (1.25 - 0.75 * s3);
            float a = a0 + td * sp;
            float yy = mix(fromC.y, 0.5 + s4 * s4 * 13.0 + 1.1 * sin(td * 0.31 + s * 20.0), smoothstep(0.0, 24.0, td));
            vec3 q = Center.xyz + vec3(cos(a) * rr, yy, sin(a) * rr);
            p = mix(p, q, smoothstep(0.0, 9.0, td));
            k = 3.0;
            size = N.w * mix(1.0, 0.62, smoothstep(0.0, 6.0, td)) * f.x;
            float sn = sin(td * (0.5 + s) + s * 9.0), cs = cos(td * (0.4 + s2) + s2 * 9.0);
            n = normalize(vec3(sn, cs, sn * cs + 0.3));
            // 進む向きへ流す
            e1 = normalize(vec3(-sin(a), 0.25 * sn, cos(a)));
            e2 = normalize(cross(n, e1));
            n = cross(e1, e2);
            out1 = n;
            gone = step(0.55, s3) * smoothstep(4.0, 12.0, td);
            if (Fly.z >= 0.0) {
                float tl = clamp((time - max(Fly.z + s4 * 14.0, leave + 12.0)) / 14.0, 0.0, 1.0);
                vec3 land = t.xyz + L.xyz * vec3(f.x, 1.0, f.x) + vec3(0.0, 0.05 + 0.03 * s2, 0.0);
                float sw = (1.0 - tl) * sin(tl * 15.0 + s * 6.0);
                p = mix(p, land, tl * tl * (3.0 - 2.0 * tl)) + vec3(e1.x, 0.0, e1.z) * sw * 0.8;
                n = normalize(mix(n, vec3(0.0, 1.0, 0.0), tl));
                e1 = normalize(mix(e1, vec3(cos(s * 6.28), 0.0, sin(s * 6.28)), tl));
                e2 = normalize(cross(n, e1));
                size *= mix(1.0, 0.85, tl);
                gone = max(gone, tl * step(1.0, tl) * smoothstep(s2 * 0.7, s2 * 0.7 + 0.3, Fly.w));
            }
        }
    }
    p.y -= f.w * f.w * 4.0;
    gone = max(gone, smoothstep(s2 * 0.6, s2 * 0.6 + 0.4, f.w));
    size *= smoothstep(0.8, 4.5, length(p));   // 目の前をかすめる葉は小さく（一枚で画面を塞がない）
    rel = p + (e1 * Q.x + e2 * Q.y) * size;
    nrm = normalize(out1 + n * 0.35);
    high = clamp((A.y * f.x) / 30.0, 0.0, 1.0);
    kind = vec4(k, s, m.y, gone);
    uv = Q.xy * 0.5 + 0.5;
    if (s4 > 0.5) uv.x = 1.0 - uv.x;
    uv = (uv + vec2(mod(k + 0.5, 4.0) - 0.5, floor((k + 0.5) / 4.0))) * vec2(0.25, 0.5);
    gl_Position = ViewProj * vec4(rel, 1.0);
    if (size < 0.01 || gone >= 1.0) gl_Position = vec4(0.0, 0.0, 2.0, 1.0);
}
