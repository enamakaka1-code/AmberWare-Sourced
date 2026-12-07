#version 330

#moj_import <minecraft:projection.glsl>

out vec2 texCoord;
flat out mat4 InvProj;

void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    texCoord = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
    InvProj = inverse(ProjMat);
}
