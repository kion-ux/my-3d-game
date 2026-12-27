#version 150

#moj_import <fog.glsl>

in vec3 Position;   // カメラからの相対（向きは世界のまま）
in vec4 Color;      // rgb=染め a=焼け落ちの進み 0..1
in vec2 UV0;
in ivec2 UV1;       // x=種類 0:布 1:面 2:扇（+4=見ている本人の化身）  y=中の力の灯り 0..255
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

out float vertexDistance;
out vec4 tint;
out vec3 lightMap;
out vec2 uv;
out vec3 at;
out vec3 normal;
out float inner;
flat out int kind;
flat out int own;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = fog_distance(Position, FogShape);
    tint = Color;
    lightMap = texelFetch(Sampler2, UV2 / 16, 0).rgb;
    uv = UV0;
    at = Position;
    normal = Normal;
    kind = UV1.x & 3;
    own = UV1.x >> 2 & 1;
    inner = float(UV1.y) / 255.0;
}
