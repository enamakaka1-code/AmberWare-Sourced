#version 330

layout(std140) uniform GrassData {
    vec4 Offset;
    vec4 Wind;
    vec4 Sun;
    vec4 Field;
    vec4 Anchor;
    vec4 Horizon;
    vec4 Zenith;
    mat4 InvView;
    vec4 Effect;
    vec4 Visual;
    vec4 Grade;
    vec4 Realism;
    vec4 Screen;
};

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D HistorySampler;

in vec2 texCoord;
flat in mat4 InvProj;

out vec4 fragColor;

const vec3 LUMA = vec3(0.299, 0.587, 0.114);

const vec2 POISSON[12] = vec2[](
    vec2(-0.326, -0.406), vec2(-0.840, -0.074), vec2(-0.696, 0.457), vec2(-0.203, 0.621),
    vec2(0.962, -0.195), vec2(0.473, -0.480), vec2(0.519, 0.767), vec2(0.185, -0.893),
    vec2(0.507, 0.064), vec2(0.896, 0.412), vec2(-0.322, -0.933), vec2(-0.792, -0.598)
);

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), u.x),
               mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float sum = 0.0;
    float amp = 0.5;
    mat2 rot = mat2(0.8, -0.6, 0.6, 0.8);
    for (int i = 0; i < 5; i++) {
        sum += valueNoise(p) * amp;
        p = rot * p * 2.03 + 17.1;
        amp *= 0.5;
    }
    return sum / 0.96875;
}

vec3 hueRotate(vec3 c, float angle) {
    const vec3 k = vec3(0.57735);
    float ca = cos(angle);
    return c * ca + cross(k, c) * sin(angle) + k * dot(k, c) * (1.0 - ca);
}

vec3 ambient(vec3 color) {
    float grey = dot(color, LUMA);
    color = mix(color, vec3(grey) * 0.82, Field.w * 0.6);
    vec3 night = vec3(0.075, 0.09, 0.16);
    return mix(night + color * 0.18, color, Sun.w);
}

vec3 horizonColor(vec3 dir, vec3 sunDir) {
    float lowSun = (1.0 - smoothstep(0.0, 0.35, sunDir.y)) * smoothstep(-0.2, 0.05, sunDir.y);
    float towardSun = pow(max(dot(normalize(vec3(dir.x, 0.0, dir.z) + 1e-5), normalize(vec3(sunDir.x, 0.0, sunDir.z) + 1e-5)), 0.0), 2.0);
    return mix(Horizon.rgb, vec3(1.0, 0.66, 0.42), lowSun * (0.3 + 0.45 * towardSun));
}

vec3 skyColor(vec3 dir) {
    vec3 sunDir = normalize(Sun.xyz);
    vec3 horizon = horizonColor(dir, sunDir);
    vec3 zenith = Zenith.rgb;
    float elevation = dir.y;

    vec3 color = mix(horizon, zenith, smoothstep(0.02, 0.6, elevation));
    color = mix(color, min(horizon * 1.06, vec3(1.0)), (1.0 - smoothstep(0.0, 0.14, abs(elevation))) * 0.55);
    color = mix(color, horizon * 0.93, smoothstep(0.0, -0.4, elevation));

    float sunAmount = max(dot(dir, sunDir), 0.0);
    color += vec3(1.0, 0.88, 0.66) * (pow(sunAmount, 6.0) * 0.16 + pow(sunAmount, 90.0) * 0.32) * Sun.w * (1.0 - Field.w * 0.8);

    float cover = Anchor.z;
    if (elevation > 0.0 && cover > 0.001) {
        vec2 drift = Wind.xy * Offset.w * 0.006 * max(Wind.w, 0.15);
        vec2 uv = dir.xz / (elevation + 0.12) * 1.5 + drift;
        float n = fbm(uv);
        float density = smoothstep(1.0 - cover * 0.9 - 0.12, 1.0 - cover * 0.9 + 0.3, n);
        float shade = fbm(uv + sunDir.xz * 0.12 + 3.7);
        vec3 lit = mix(vec3(0.985, 0.975, 0.955), horizon, 0.12);
        vec3 dark = mix(zenith, vec3(0.56, 0.58, 0.63), 0.55);
        vec3 cloud = mix(lit, dark, clamp((n - shade) * 2.2 + 0.3, 0.0, 1.0));
        density *= smoothstep(0.01, 0.24, elevation);
        color = mix(color, cloud, density * 0.92);
    }
    return ambient(color);
}

vec3 hazeColor(vec3 dir) {
    vec3 sunDir = normalize(Sun.xyz);
    vec3 color = horizonColor(dir, sunDir);
    float scatter = max(dot(dir, sunDir), 0.0);
    color += vec3(1.0, 0.9, 0.72) * (pow(scatter, 4.0) * 0.16 + pow(scatter, 24.0) * 0.12) * Sun.w * (1.0 - Field.w);
    color *= mix(0.95, 1.03, smoothstep(-0.3, 0.4, dir.y));
    return ambient(min(color, vec3(1.0)));
}

vec3 atmosphere(vec3 dir) {
    float haze = max(1.0 - smoothstep(-0.02, 0.6, dir.y), 0.32);
    return mix(skyColor(dir), hazeColor(dir), haze);
}

vec3 sampleScene(vec2 uv) {
    float aberration = Screen.w;
    if (aberration <= 0.0) return texture(SceneSampler, uv).rgb;
    vec2 shift = (uv - 0.5) * aberration;
    return vec3(texture(SceneSampler, uv + shift).r,
                texture(SceneSampler, uv).g,
                texture(SceneSampler, uv - shift).b);
}

void main() {
    float time = Offset.w;
    float aspect = Effect.w;
    vec2 uv = texCoord;

    uv = 0.5 + (uv - 0.5) * (1.0 - 0.006 * Realism.x * sin(Realism.w));

    float warp = Visual.x * Visual.z;
    if (warp > 0.0) {
        vec2 wave = vec2(sin(uv.y * 9.0 + time * 1.3) + 0.5 * sin(uv.y * 23.0 - time * 0.7),
                         cos(uv.x * 7.0 + time * 1.1) + 0.5 * cos(uv.x * 19.0 + time * 0.9));
        float pulse = sin(time * 1.7);
        uv += wave * 0.0035 * warp + (uv - 0.5) * 0.008 * warp * pulse;
    }
    uv = clamp(uv, Screen.xy, 1.0 - Screen.xy);

    float depth = texture(DepthSampler, uv).r;
    vec4 viewPos = InvProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    viewPos.xyz /= viewPos.w;
    vec3 rel = mat3(InvView) * viewPos.xyz;
    bool sky = depth >= 0.999999;
    float dist = sky ? 1.0e6 : length(rel);
    vec3 dir = normalize(rel);

    float fog = 0.0;
    float blur = 0.0;
    if (Effect.y > 0.5) {
        float visibility = Effect.z;
        vec3 probe = dir * min(dist, visibility * 1.4);
        vec2 worldXZ = Anchor.xy - Offset.xz + probe.xz;
        vec2 flow = Wind.xy * time * 0.35;
        float n = valueNoise(worldXZ * 0.11 - flow) * 0.65 + valueNoise(worldXZ * 0.29 + flow * 1.7 + probe.y * 0.3) * 0.35;
        float density = 0.72 + 0.56 * n;

        float x = max(dist - 1.5, 0.0) / max(visibility - 1.5, 0.5) * density;
        fog = 1.0 - exp(-0.6931 * x * x);
        float fogEnd = Field.y - 5.0;
        fog = max(fog, smoothstep(fogEnd * 0.6, fogEnd, dist));
        fog *= Effect.x;

        blur = smoothstep(2.5, visibility * 1.7, dist) * 0.85 * Effect.x;
    }
    blur = max(blur, Realism.x * (smoothstep(5.0, 22.0, dist) * 0.5 + Realism.y * 0.9));

    vec3 scene = sampleScene(uv);
    if (blur > 0.01) {
        float radius = blur * 0.0058;
        vec2 scale = vec2(radius / aspect, radius);
        vec3 sum = scene;
        float weight = 1.0;
        for (int i = 0; i < 12; i++) {
            vec2 tapUv = clamp(uv + POISSON[i] * scale, 0.0, 1.0);
            float tapDepth = texture(DepthSampler, tapUv).r;
            vec4 tapView = InvProj * vec4(tapUv * 2.0 - 1.0, tapDepth * 2.0 - 1.0, 1.0);
            float tapDist = tapDepth >= 0.999999 ? 1.0e6 : length(tapView.xyz / tapView.w);
            float w = smoothstep(dist * 0.6, dist * 0.85, tapDist);
            sum += texture(SceneSampler, tapUv).rgb * w;
            weight += w;
        }
        scene = mix(scene, sum / weight, clamp(blur * 1.3, 0.0, 1.0));
    }

    if (Visual.x > 0.0 && Grade.w > 0.0) {
        vec2 scale = vec2(0.016 / aspect, 0.016);
        vec3 glow = vec3(0.0);
        for (int i = 0; i < 12; i++) {
            vec3 tap = texture(SceneSampler, clamp(uv + POISSON[i] * scale, 0.0, 1.0)).rgb;
            glow += max(tap - 0.55, 0.0);
        }
        scene += glow / 12.0 * Grade.w * Visual.x * 1.6;
    }

    if (!sky && Effect.y > 0.5 && Anchor.z > 0.0 && Realism.z > 0.5) {
        vec3 sunDir = normalize(Sun.xyz);
        vec2 worldXZ = Anchor.xy - Offset.xz + rel.xz;
        worldXZ -= sunDir.xz / max(sunDir.y, 0.25) * rel.y;
        vec2 drift = Wind.xy * time * 0.9 * max(Wind.w, 0.2);
        float n = valueNoise(worldXZ * 0.022 - drift * 0.022) * 0.65 + valueNoise(worldXZ * 0.061 + 4.1 - drift * 0.05) * 0.35;
        float shadow = smoothstep(0.48, 0.66, n) * Anchor.z * Sun.w * (1.0 - Field.w) * Effect.x;
        scene *= 1.0 - shadow * 0.32;
    }

    vec3 color = sky && Effect.y > 0.5 ? mix(scene, atmosphere(dir), Effect.x) : mix(scene, atmosphere(dir), fog);

    if (Visual.x > 0.0) {
        float s = Visual.x;
        float grey = dot(color, LUMA);
        color = mix(vec3(grey), color, mix(1.0, Visual.w, s));
        color *= mix(vec3(1.0), Grade.rgb, s);
        if (Screen.z != 0.0) color = hueRotate(color, Screen.z * s);
        color = mix(color, color * 0.9 + 0.06, 0.4 * s);
        color = clamp(color, 0.0, 1.0);

        if (Visual.y > 0.0) {
            vec3 history = texture(HistorySampler, texCoord).rgb;
            color = mix(color, history, Visual.y * s);
        }
    }

    if (Realism.x > 0.0) {
        vec2 c = texCoord - 0.5;
        c.x *= aspect;
        float vignette = smoothstep(0.35, 1.0, length(c) * 1.25);
        color *= 1.0 - vignette * 0.45 * Realism.x;

        float lid = Realism.y;
        if (lid > 0.001) {
            float edgeDist = abs(texCoord.y - 0.5) * 2.0;
            float curve = (texCoord.x - 0.5) * (texCoord.x - 0.5) * 1.4 * (1.0 - lid * 0.5);
            float open = 1.0 - lid;
            float shut = smoothstep(open - 0.32, open + 0.06, edgeDist + curve);
            vec3 lidColor = color * vec3(0.22, 0.1, 0.08) + vec3(0.05, 0.014, 0.01);
            color = mix(color, lidColor, shut * shut);
        }
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
