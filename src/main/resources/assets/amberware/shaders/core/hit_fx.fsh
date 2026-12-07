#version 330

in vec4 vColor;
in vec2 vUV;
flat in int vShape;
flat in vec3 vParam;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    return noise(p) * 0.55 + noise(p * 2.07 + 13.1) * 0.3 + noise(p * 4.13 + 7.7) * 0.15;
}

void main() {
    vec2 uv = vUV;
    vec3 col = vColor.rgb;
    float a = 0.0;
    float hot = 0.0;

    if (vShape == 0) {
        float d2 = dot(uv, uv);
        a = exp(-d2 * 4.5) * (1.0 - smoothstep(0.8, 1.0, sqrt(d2)));
        hot = exp(-d2 * 32.0);
    } else if (vShape == 1) {
        float across = exp(-uv.y * uv.y * 5.0) * (1.0 - smoothstep(0.7, 1.0, abs(uv.y)));
        float along = smoothstep(-1.0, 0.25, uv.x) * (1.0 - smoothstep(0.8, 1.0, uv.x));
        a = across * along;
        hot = exp(-uv.y * uv.y * 45.0) * smoothstep(-0.3, 0.9, uv.x) * along;
    } else if (vShape == 2) {
        float d = length(uv);
        float width = max(vParam.x, 0.01);
        float band = 1.0 - abs(d - (1.0 - width * 0.5)) / (width * 0.5);
        float angle = atan(uv.y, uv.x);
        float energy = fbm(vec2(angle * 5.0 + vParam.y * 2.0, d * 6.0 - vParam.y * 6.0));
        a = smoothstep(0.0, 1.0, band) * (0.45 + 0.9 * energy);
        float rim = exp(-pow((1.0 - d) / 0.03, 2.0));
        hot = rim;
        a = max(a, rim) * (1.0 - smoothstep(0.995, 1.0, d));
    } else if (vShape == 3) {
        float y = uv.y;
        float x = clamp(uv.x, 0.0, 1.0);
        float body = smoothstep(-1.0, 0.2, y) * (1.0 - smoothstep(0.86, 1.0, y));
        float edge = exp(-pow((y - 0.8) / 0.11, 2.0));
        float along = pow(x, 1.3) * (1.0 - smoothstep(0.93, 1.0, x));
        float lines = 0.7 + 0.3 * noise(vec2(x * 3.0, y * 9.0 + vParam.y * 17.0));
        float n = fbm(vec2(x * 9.0 + vParam.y * 11.0, y * 2.2 - vParam.x * 3.0));
        float threshold = vParam.x * 1.25 - 0.1;
        float keep = smoothstep(threshold, threshold + 0.12, n * 0.75 + x * 0.35);
        float burn = (1.0 - smoothstep(threshold + 0.02, threshold + 0.16, n * 0.75 + x * 0.35)) * step(0.01, vParam.x);
        a = (body * 0.55 * lines + edge) * along * keep;
        hot = (edge * smoothstep(0.25, 1.0, x) + burn * 0.6) * along * keep;
    } else if (vShape == 4) {
        vec2 q = abs(uv);
        float spikes = exp(-q.x * 26.0) * exp(-q.y * q.y * 2.2) + exp(-q.y * 26.0) * exp(-q.x * q.x * 2.2);
        float core = exp(-dot(uv, uv) * 16.0);
        a = (spikes + core) * (1.0 - smoothstep(0.85, 1.0, length(uv)));
        hot = core + spikes * 0.55;
    } else if (vShape == 5) {
        float across = abs(uv.y);
        a = exp(-across * across * 7.0);
        hot = exp(-across * across * 70.0);
    } else if (vShape == 6) {
        float d = length(uv);
        a = 1.0 - smoothstep(0.55, 1.0, d);
        float gloss = exp(-dot(uv - vec2(-0.25, 0.35), uv - vec2(-0.25, 0.35)) * 18.0);
        col = col * (0.75 + 0.35 * (1.0 - d)) + vec3(gloss * 0.25);
    } else if (vShape == 7) {
        float d = length(uv);
        float angle = atan(uv.y, uv.x);
        float rimNoise = 0.6 + 0.22 * fbm(vec2(angle * 1.6 + vParam.y * 9.0, vParam.y * 3.0))
                + 0.1 * noise(vec2(angle * 9.0, vParam.y * 5.0));
        float pool = 1.0 - smoothstep(rimNoise - 0.06, rimNoise, d);
        vec2 cell = floor(uv * 5.0 + vParam.y * 7.0);
        vec2 local = fract(uv * 5.0 + vParam.y * 7.0) - 0.5;
        float dropSize = 0.08 + 0.18 * hash(cell);
        float drops = (1.0 - smoothstep(dropSize - 0.05, dropSize, length(local)))
                * step(0.72, hash(cell + 3.1)) * smoothstep(1.0, 0.55, d);
        a = max(pool, drops);
        col *= mix(0.65, 1.0, smoothstep(rimNoise, rimNoise * 0.4, d));
    }

    vec3 outColor = mix(col, vec3(1.0), clamp(hot, 0.0, 1.0) * 0.85);
    float alpha = clamp(a, 0.0, 1.0) * vColor.a;
    if (alpha < 0.003) discard;
    fragColor = vec4(outColor, alpha);
}
