#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;

out vec4 vColor;
out vec2 vUV;
flat out int vShape;
flat out vec3 vParam;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vColor = Color;
    vUV = UV0;
    vShape = UV1.x;
    vParam = vec3(float(UV1.y), float(UV2.x), float(UV2.y)) / 1000.0;
}
