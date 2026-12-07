#version 330

uniform sampler2D RaysSampler;

in vec2 texCoord;
in vec3 worldRay;
flat in vec3 lightUV;

out vec4 fragColor;

void main() {
    fragColor = vec4(texture(RaysSampler, texCoord).rgb, 0.0);
}
