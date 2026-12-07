#version 150

uniform sampler2D SceneTex;

layout(std140) uniform GradeData {
    vec4 basic;
    vec4 tint;
    vec4 shadows;
    vec4 highlights;
    vec4 mono;
    vec4 looks;
    vec4 film;
    vec4 hurt;
    vec4 screen;
};

in vec2 texCoord;
out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

float grainHash(vec2 p) {
    p = fract(p * vec2(443.897, 441.423));
    p += dot(p, p.yx + 19.19);
    return fract((p.x + p.y) * p.x);
}

vec3 overlayTint(vec3 base, vec3 col) {
    return mix(2.0 * base * col, 1.0 - 2.0 * (1.0 - base) * (1.0 - col), step(0.5, base));
}

vec3 heatRamp(float t) {
    t = clamp(t, 0.0, 1.0);
    vec3 c = mix(vec3(0.02, 0.0, 0.12), vec3(0.2, 0.05, 0.7), smoothstep(0.0, 0.25, t));
    c = mix(c, vec3(0.85, 0.1, 0.6), smoothstep(0.2, 0.45, t));
    c = mix(c, vec3(1.0, 0.45, 0.05), smoothstep(0.45, 0.7, t));
    c = mix(c, vec3(1.0, 0.92, 0.3), smoothstep(0.7, 0.9, t));
    return mix(c, vec3(1.0), smoothstep(0.92, 1.0, t));
}

void main() {
    vec2 uv = texCoord;
    vec3 original = texture(SceneTex, uv).rgb;
    vec3 c = original;

    float ca = film.y;
    if (ca > 0.0001) {
        vec2 dir = (uv - 0.5) * ca;
        c.r = texture(SceneTex, uv + dir).r;
        c.b = texture(SceneTex, uv - dir).b;
    }

    c *= basic.x;
    c *= vec3(1.0 + basic.w * 0.12, 1.0 + basic.w * 0.02, 1.0 - basic.w * 0.12);
    c = (c - 0.5) * basic.y + 0.5;

    float lum = dot(clamp(c, 0.0, 1.0), LUMA);
    c = mix(vec3(lum), c, basic.z);

    float shadowW = 1.0 - smoothstep(0.0, 0.55, lum + highlights.a * 0.3);
    float highW = smoothstep(0.45, 1.0, lum - highlights.a * 0.3);
    c += (shadows.rgb - 0.5) * shadowW * shadows.a;
    c += (highlights.rgb - 0.5) * highW * shadows.a;

    c = mix(c, overlayTint(clamp(c, 0.0, 1.0), tint.rgb), tint.a);

    lum = dot(clamp(c, 0.0, 1.0), LUMA);
    c = mix(c, lum * mono.rgb * 1.15, mono.a);
    c = mix(c, heatRamp(lum), looks.x);

    if (looks.y > 1.5) {
        c = floor(clamp(c, 0.0, 1.0) * looks.y + 0.5) / looks.y;
    }

    float vig = looks.z;
    if (vig > 0.001) {
        vec2 d = (uv - 0.5) * vec2(screen.x / max(screen.y, 1.0), 1.0);
        float r = length(d) / 0.85;
        c *= 1.0 - vig * smoothstep(1.0 - looks.w, 1.0 + looks.w * 0.3, r);
    }

    if (film.x > 0.0001) {
        float n = grainHash(uv * screen.xy + film.z * 61.0) - 0.5;
        c += n * film.x;
    }

    c = mix(c, hurt.rgb, hurt.a);
    fragColor = vec4(mix(original, clamp(c, 0.0, 1.0), film.w), 1.0);
}
