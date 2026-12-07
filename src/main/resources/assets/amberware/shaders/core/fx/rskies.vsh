#version 330

#moj_import <minecraft:projection.glsl>

layout(std140) uniform SkiesData {
    mat4 ViewMat;
    mat4 InvViewMat;
    vec4 Time;
    vec4 SunDir;
    vec4 LightDir;
    vec4 Accent1;
    vec4 Accent2;
    vec4 Params;
    vec4 Rays;
    vec4 RayColor;
    vec4 Screen;
    vec4 Horizon;
};

out vec2 texCoord;
out vec3 worldRay;
flat out vec3 lightUV;

void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    texCoord = p;
    vec2 ndc = p * 2.0 - 1.0;
    gl_Position = vec4(ndc, 0.0, 1.0);

    vec4 v = inverse(ProjMat) * vec4(ndc, 0.5, 1.0);
    worldRay = mat3(InvViewMat) * (v.xyz / v.w);

    vec4 c = ProjMat * (ViewMat * vec4(LightDir.xyz, 0.0));
    float vis = 0.0;
    vec2 uv = vec2(0.5);
    if (c.w > 1.0e-4) {
        uv = c.xy / c.w * 0.5 + 0.5;
        float off = max(abs(uv.x - 0.5), abs(uv.y - 0.5));
        vis = LightDir.w * (1.0 - smoothstep(0.55, 1.25, off));
    }
    lightUV = vec3(uv, vis);
}
