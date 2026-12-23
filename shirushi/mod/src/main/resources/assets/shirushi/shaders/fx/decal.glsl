// 地形へ投影する模様。FxContext.decal() と組で使う。
#include <frag.glsl>
vec2 decalUv;       // -1..1（箱の水平方向）
float decalMask;    // 箱の外や急な壁で 0
void decalInit(float wallLimit) {
    vec3 p = scenePos(screenUv());
    vec3 l = (uInvModel * vec4(p, 1.0)).xyz;
    if (any(greaterThan(abs(l), vec3(0.5)))) discard;
    decalUv = l.xz * 2.0;
    vec3 n = normalize(cross(dFdx(p), dFdy(p)));
    decalMask = smoothstep(wallLimit, wallLimit + 0.25, abs(n.y)) * (1.0 - smoothstep(0.35, 0.5, abs(l.y)));
}
