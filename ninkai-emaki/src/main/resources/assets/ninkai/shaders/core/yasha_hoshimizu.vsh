#version 330 core
// 星の水鏡。バニラの頂点（位置・UV・色）をそのまま受ける。UV は場の真ん中からの東と南
layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
uniform mat4 ViewProj;
out vec3 rel;
out vec2 w;
out vec4 c;
void main() {
    rel = Position;
    w = UV0;
    c = Color;
    gl_Position = ViewProj * vec4(Position, 1.0);
}
