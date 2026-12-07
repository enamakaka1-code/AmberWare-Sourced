#version 330

layout(std140) uniform MotionBlurData {
    mat4 InvViewProj;
    mat4 PrevViewProj;
    vec4 Motion;
    vec4 Params;
};

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;

in vec2 texCoord;

out vec4 fragColor;

float ign(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec3 base = texture(SceneSampler, texCoord).rgb;

    float depth = texture(DepthSampler, texCoord).r;
    vec4 world = InvViewProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    if (abs(world.w) < 1e-6) {
        fragColor = vec4(base, 1.0);
        return;
    }
    world.xyz /= world.w;

    vec4 prev = PrevViewProj * vec4(world.xyz + Motion.xyz, 1.0);
    if (!(prev.w > 1e-4)) {
        fragColor = vec4(base, 1.0);
        return;
    }
    vec2 prevUv = prev.xy / prev.w * 0.5 + 0.5;
    vec2 velocity = (texCoord - prevUv) * Motion.w;
    if (any(isnan(velocity)) || any(isinf(velocity))) {
        fragColor = vec4(base, 1.0);
        return;
    }

    float len = length(velocity);
    if (len > Params.y) velocity *= Params.y / len;

    if (length(velocity / Params.zw) < 0.5) {
        fragColor = vec4(base, 1.0);
        return;
    }

    int samples = int(Params.x);
    float jitter = ign(gl_FragCoord.xy) - 0.5;
    vec2 lo = Params.zw * 0.5;
    vec2 hi = 1.0 - Params.zw * 0.5;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < samples; i++) {
        float t = (float(i) + 0.5 + jitter) / float(samples) - 0.5;
        sum += texture(SceneSampler, clamp(texCoord + velocity * t, lo, hi)).rgb;
    }
    vec3 result = sum / float(samples);
    fragColor = vec4(any(isnan(result)) ? base : result, 1.0);
}
