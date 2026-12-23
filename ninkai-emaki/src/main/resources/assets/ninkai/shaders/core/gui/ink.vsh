#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 tint;
out vec2 uv;
flat out ivec2 par;
out vec2 aux;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    tint = Color;
    uv = UV0;
    par = UV1;
    aux = vec2(UV2) / 1000.0;
}
