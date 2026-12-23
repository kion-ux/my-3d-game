// 頂点・画素の両方で使う共通の値と関数
uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProj;
uniform mat4 uInvViewProj;
uniform mat4 uInvModel;
uniform mat3 uNormalMat;
uniform vec3 uOrigin;
uniform vec3 uCamRight;
uniform vec3 uCamUp;
uniform vec3 uCamFwd;
uniform float uTime;
uniform vec2 uScreen;
uniform sampler2D uTex;
uniform sampler2D uSceneDepth;
uniform sampler2D uSceneColor;
uniform sampler2D uNoise;   // R=雲 G=細胞 B=筋 A=粒
uniform sampler2D uRamp;
uniform int uLightCount;
uniform vec4 uLightPos[8];
uniform vec3 uLightCol[8];

const float PI = 3.14159265;
const float TAU = 6.2831853;

float sat(float v) { return clamp(v, 0.0, 1.0); }
vec3 sat(vec3 v) { return clamp(v, 0.0, 1.0); }
float remap(float v, float a, float b) { return clamp((v - a) / (b - a), 0.0, 1.0); }
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
float hash1(float n) { return fract(sin(n * 127.1) * 43758.5453); }
float hash2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
mat2 rot2(float a) { float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }
