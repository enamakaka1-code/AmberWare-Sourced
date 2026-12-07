#version 330

layout(std140) uniform SceneData {
    vec4 Time;
    vec4 Look;
    vec4 TintA;
    vec4 TintB;
};

in vec2 texCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yxz + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1, 0)), u.x),
               mix(hash21(i + vec2(0, 1)), hash21(i + vec2(1, 1)), u.x), u.y);
}

float fbm(vec2 p) {
    float sum = 0.0, amp = 0.5, norm = 0.0;
    for (int i = 0; i < 4; i++) {
        sum += vnoise(p) * amp;
        norm += amp;
        p = p * 2.03 + 11.7;
        amp *= 0.5;
    }
    return sum / norm;
}

void main() {
    float time = Time.x;
    float aspect = Time.y;
    vec2 uv = texCoord;
    vec2 a = vec2(uv.x * aspect, uv.y);

    vec3 col = mix(vec3(0.013, 0.007, 0.026), vec3(0.034, 0.017, 0.062), smoothstep(1.0, 0.1, uv.y));

    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        vec2 rnd = hash22(vec2(fi * 3.17, 1.0));
        vec2 centre = vec2(0.15 + rnd.x * 0.75, 0.15 + rnd.y * 0.7) * vec2(aspect, 1.0);
        centre += vec2(sin(time * (0.045 + rnd.x * 0.03) + fi * 2.1),
                       cos(time * (0.035 + rnd.y * 0.025) + fi * 1.7)) * 0.11;
        float radius = 0.42 + rnd.y * 0.30;
        float d = length(a - centre) / radius;
        float glow = exp(-d * d * 2.4);
        glow *= 0.82 + 0.18 * sin(time * 0.22 + fi * 1.9);
        col += mix(TintA.rgb, TintB.rgb, rnd.x) * glow * 0.135 * Look.x;
    }

    float haze = fbm(vec2(a.x * 1.1 + time * 0.010, a.y * 1.3 - time * 0.006));
    col *= 0.86 + haze * 0.34 * Look.y;
    col += mix(TintA.rgb, TintB.rgb, 0.5) * (haze - 0.5) * 0.045 * Look.y;

    if (Look.z > 0.0) {
        vec2 g = a * vec2(9.0, 6.0);
        vec2 cell = floor(g);
        for (int y = -1; y <= 1; y++) {
            vec2 c = cell + vec2(0.0, float(y));
            vec2 rnd = hash22(c + 31.0);
            if (rnd.x > 0.16) continue;
            float rise = fract(time * (0.010 + rnd.y * 0.016) + rnd.x * 7.0);
            vec2 centre = c + vec2(0.2 + rnd.y * 0.6 + sin(time * 0.15 + rnd.x * 18.0) * 0.12, 1.0 - rise);
            float mote = smoothstep(0.055, 0.0, length(g - centre)) * sin(rise * 3.14159);
            col += mix(TintB.rgb, vec3(1.0), 0.45) * mote * 0.30 * Look.z;
        }
    }

    vec2 cc = (uv - 0.5) * vec2(aspect, 1.0);
    col *= 1.0 - smoothstep(0.38, 1.15, length(cc) * 1.15) * 0.62;
    col = vec3(1.0) - exp(-col * 1.45);

    col += (hash21(uv * vec2(1920.0, 1080.0) + fract(time) * 97.0) - 0.5) * 0.012;

    fragColor = vec4(max(col, vec3(0.0)) * Time.w, 1.0);
}
