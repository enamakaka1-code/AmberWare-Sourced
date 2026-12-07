#version 330

uniform sampler2D DepthSampler;
uniform sampler2D SkySampler;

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

in vec2 texCoord;
in vec3 worldRay;
flat in vec3 lightUV;

out vec4 fragColor;

vec4 catmullRom(vec2 uv, vec2 size) {
    vec2 pos = uv * size;
    vec2 p1 = floor(pos - 0.5) + 0.5;
    vec2 f = pos - p1;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w12 = w1 + w2;
    vec2 t0 = (p1 - 1.0) / size;
    vec2 t3 = (p1 + 2.0) / size;
    vec2 t12 = (p1 + w2 / w12) / size;
    vec4 r = vec4(0.0);
    r += texture(SkySampler, vec2(t0.x, t0.y)) * w0.x * w0.y;
    r += texture(SkySampler, vec2(t12.x, t0.y)) * w12.x * w0.y;
    r += texture(SkySampler, vec2(t3.x, t0.y)) * w3.x * w0.y;
    r += texture(SkySampler, vec2(t0.x, t12.y)) * w0.x * w12.y;
    r += texture(SkySampler, vec2(t12.x, t12.y)) * w12.x * w12.y;
    r += texture(SkySampler, vec2(t3.x, t12.y)) * w3.x * w12.y;
    r += texture(SkySampler, vec2(t0.x, t3.y)) * w0.x * w3.y;
    r += texture(SkySampler, vec2(t12.x, t3.y)) * w12.x * w3.y;
    r += texture(SkySampler, vec2(t3.x, t3.y)) * w3.x * w3.y;
    return max(r, vec4(0.0));
}

void main() {
    if (texture(DepthSampler, texCoord).r < 1.0) {
        fragColor = vec4(0.0);
        return;
    }
    vec2 skySize = vec2(textureSize(SkySampler, 0));
    vec2 fullSize = vec2(textureSize(DepthSampler, 0));
    vec4 s = texture(SkySampler, texCoord);
    if (skySize.x < fullSize.x - 0.5) {
        vec4 sharp = catmullRom(texCoord, skySize);
        if (sharp.a > 0.97) s = sharp;
    }
    vec3 sky = s.a > 0.01 ? s.rgb / s.a : Horizon.rgb;
    fragColor = vec4(sky, 1.0);
}
