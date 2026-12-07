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

float ign(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
    float vis = lightUV.z;
    if (vis <= 0.001 || Rays.x <= 0.0) {
        fragColor = vec4(0.0);
        return;
    }
    int n = int(Rays.w);
    vec2 light = lightUV.xy;
    vec2 delta = (texCoord - light) * (Rays.y / float(n));
    vec2 uv = texCoord - delta * ign(gl_FragCoord.xy);
    vec2 aspect = vec2(Screen.x, 1.0);
    bool useSky = Horizon.w > 0.5 && RayColor.w > 0.5;
    float decay = 1.0;
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 128; i++) {
        if (i >= n) break;
        uv -= delta;
        if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
            decay *= Rays.z;
            continue;
        }
        if (textureLod(DepthSampler, uv, 0.0).r >= 1.0) {
            float r = length((uv - light) * aspect);
            vec3 s = RayColor.rgb * exp(-r * 7.0);
            if (useSky) {
                vec4 sky = textureLod(SkySampler, uv, 0.0);
                vec3 c = sky.a > 0.01 ? sky.rgb / sky.a : vec3(0.0);
                float lum = dot(c, vec3(0.299, 0.587, 0.114));
                s += c * smoothstep(0.42, 1.0, lum) * 0.8;
            }
            acc += s * decay;
        }
        decay *= Rays.z;
    }
    acc *= Rays.x * vis * (1.0 - Rays.z) * 0.9;
    fragColor = vec4(acc, 1.0);
}
