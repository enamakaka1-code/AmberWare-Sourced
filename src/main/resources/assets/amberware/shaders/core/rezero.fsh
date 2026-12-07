#version 330

layout(std140) uniform ReZeroData {
    vec4 Timing;
    vec4 Anchor;
    vec4 Power;
    vec4 Miasma;
    vec4 Seal;
    vec4 Frost;
    mat4 InvView;
    vec4 Screen;
};

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;

in vec2 texCoord;
flat in mat4 InvProj;

out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;
const vec3 LUMA = vec3(0.299, 0.587, 0.114);

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yxz + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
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
        p = rot * p * 2.03 + 11.7;
        amp *= 0.5;
    }
    return sum / 0.96875;
}

float voronoiEdge(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    vec2 bestOffset = vec2(0.0);
    vec2 bestPoint = vec2(0.0);
    float best = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 o = vec2(float(x), float(y));
            vec2 point = o + hash22(cell + o);
            float d = dot(f - point, f - point);
            if (d < best) {
                best = d;
                bestOffset = o;
                bestPoint = point;
            }
        }
    }
    float edge = 8.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 o = bestOffset + vec2(float(x), float(y));
            vec2 point = o + hash22(cell + o);
            vec2 diff = point - bestPoint;
            if (dot(diff, diff) > 1e-5) {
                edge = min(edge, dot(0.5 * (bestPoint + point) - f, normalize(diff)));
            }
        }
    }
    return edge;
}

mat2 rot2(float a) {
    float c = cos(a);
    float s = sin(a);
    return mat2(c, -s, s, c);
}

float ring(float r, float radius, float width) {
    return 1.0 - smoothstep(0.0, width, abs(r - radius));
}

float triangleEdge(float r, float a, float R, float width) {
    float k = TAU / 3.0;
    float m = mod(a + k * 0.5, k) - k * 0.5;
    float edgeR = (R * 0.5) / max(cos(m), 0.15);
    float line = 1.0 - smoothstep(0.0, width, abs(r - edgeR));
    return line * (1.0 - smoothstep(R * 0.98, R * 1.02, r));
}

float magicSeal(vec2 p, float radius, float time, float spin) {
    float r = length(p) / max(radius, 0.01);
    if (r > 1.08) return 0.0;
    float a = atan(p.y, p.x);

    float w = 0.012;
    float seal = 0.0;

    seal += ring(r, 1.00, w * 1.6) * 1.0;
    seal += ring(r, 0.955, w) * 0.55;
    seal += ring(r, 0.74, w * 1.3) * 0.8;
    seal += ring(r, 0.30, w) * 0.6;

    float outerA = a + time * spin * 0.25;
    float dashes = step(0.45, fract(outerA / TAU * 54.0));
    seal += ring(r, 0.90, w * 2.2) * dashes * 0.9;

    float tickA = a - time * spin * 0.4;
    float ticks = step(0.82, fract(tickA / TAU * 32.0));
    seal += ticks * (1.0 - smoothstep(0.0, 0.015, abs(r - 0.845) - 0.038)) * 0.8;

    float glyphA = a + time * spin * 0.15;
    float slot = floor(glyphA / TAU * 24.0);
    float inSlot = step(0.3, fract(glyphA / TAU * 24.0)) * step(fract(glyphA / TAU * 24.0), 0.7);
    float glyphBand = 1.0 - smoothstep(0.0, 0.015, abs(r - 0.56) - 0.030);
    float glyphBits = step(0.45, hash12(vec2(slot, floor(r * 40.0))));
    seal += glyphBand * inSlot * glyphBits * 0.7;

    float starA = a - time * spin * 0.18;
    seal += triangleEdge(r, starA, 0.70, w * 1.2) * 0.95;
    seal += triangleEdge(r, starA + PI / 3.0, 0.70, w * 1.2) * 0.95;

    seal += (1.0 - smoothstep(0.0, 0.30, r)) * 0.12;

    return clamp(seal, 0.0, 1.6);
}

void main() {
    float time = Timing.x;
    float heart = Timing.y;
    float health = Timing.z;
    float death = Timing.w;
    float aspect = Anchor.w;

    vec2 uvC = texCoord - 0.5;
    uvC.x *= aspect;
    vec2 sc = (texCoord - 0.5) * 2.0;
    float edge = length(sc) * 0.70710678;

    float miasmaPower = Power.x;
    float frostPower = Power.y;
    float sealPower = Power.z;
    float gradePower = Power.w;

    float danger = clamp(1.0 - health, 0.0, 1.0);
    float pulse = 0.5 + 0.5 * sin(heart);
    float creep = max(danger, death);

    vec2 uv = texCoord;
    float frostEdge = smoothstep(0.70, 1.02, edge + (fbm(uvC * 4.0 + time * 0.02) - 0.5) * 0.26);
    float frostMask = frostEdge * frostPower;
    if (frostMask > 0.001) {
        vec2 facet = vec2(voronoiEdge(uvC * 26.0 + 3.1), voronoiEdge(uvC * 26.0 + 17.7));
        uv += (facet - 0.25) * 0.0025 * frostMask;
        uv = clamp(uv, Screen.xy, 1.0 - Screen.xy);
    }

    vec3 color = texture(SceneSampler, uv).rgb;

    float depth = texture(DepthSampler, uv).r;
    bool sky = depth >= 0.999999;
    vec4 viewPos = InvProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 rel = mat3(InvView) * (viewPos.xyz / viewPos.w);
    float dist = sky ? 1.0e6 : length(rel);

    if (sealPower > 0.001 && !sky) {
        vec3 fromFeet = rel - Anchor.xyz;
        float heightFade = 1.0 - smoothstep(0.25, 0.9, abs(fromFeet.y));
        if (heightFade > 0.001) {
            float radius = Miasma.a;
            float seal = magicSeal(fromFeet.xz, radius, time, Seal.a);
            if (seal > 0.001) {
                float breathe = 0.84 + 0.16 * sin(time * 1.6);
                float fade = 1.0 - smoothstep(radius * 0.85, radius * 1.08, length(fromFeet.xz));
                float far = 1.0 - smoothstep(26.0, 42.0, dist);
                float amount = clamp(seal, 0.0, 1.0) * heightFade * fade * far * sealPower * breathe;
                color = mix(color, Seal.rgb * 0.95, amount * 0.80);
                color += Seal.rgb * amount * 0.35 * (0.85 + 0.3 * pulse);
                color += Seal.rgb * 0.035 * heightFade * fade * far * sealPower
                       * (1.0 - smoothstep(0.0, radius, length(fromFeet.xz)));
            }
        }
    }

    if (miasmaPower > 0.001) {
        float inner = mix(0.86, 0.34, creep);
        float ang = atan(sc.y, sc.x);
        float tendril = fbm(vec2(ang * 1.8, edge * 2.6 - time * 0.35));
        float reach = smoothstep(inner, inner + 0.42, edge + (tendril - 0.5) * 0.30);
        float strand = fbm(vec2(ang * 4.5 + 11.0, edge * 3.2 - time * 0.6));
        float strands = smoothstep(inner - 0.10, inner + 0.50, edge + (strand - 0.5) * 0.46);

        float shadow = clamp(reach * 0.85 + strands * 0.45, 0.0, 1.0);
        shadow *= miasmaPower * (0.55 + 0.45 * creep) * (0.92 + 0.08 * pulse);

        color = mix(color, Miasma.rgb * (0.18 + 0.22 * pulse), shadow * 0.95);
        color += Miasma.rgb * pow(shadow, 4.0) * 0.45;
    }

    if (frostMask > 0.001) {
        float facets = voronoiEdge(uvC * 26.0 + 3.1);
        float lines = 1.0 - smoothstep(0.0, 0.035, facets);
        float sparkleNoise = hash12(floor(uvC * 200.0));
        float sparkle = step(0.9975, sparkleNoise) * (0.5 + 0.5 * sin(time * 5.0 + sparkleNoise * 60.0));

        vec3 ice = Frost.rgb;
        color = mix(color, mix(color, ice, 0.45) * 1.03, frostMask * 0.55);
        color += ice * lines * frostMask * 0.28;
        color += vec3(1.0) * sparkle * frostMask * 0.9;
    }

    if (death > 0.001) {
        float drain = smoothstep(0.0, 0.3, death);
        float grey = dot(color, LUMA);
        color = mix(color, vec3(grey) * vec3(1.0, 0.93, 0.98), drain * 0.92);

        float spread = smoothstep(0.05, 0.7, death) * 1.6;
        float crackField = voronoiEdge(uvC * 7.0);
        float crack = (1.0 - smoothstep(0.0, 0.035, crackField)) * step(edge, spread);
        color = mix(color, vec3(0.02, 0.0, 0.03), crack * 0.85);
        color += vec3(0.85, 0.15, 0.35) * crack * 0.5 * smoothstep(0.1, 0.5, death);

        float clockFade = smoothstep(0.1, 0.35, death) * (1.0 - smoothstep(0.7, 0.95, death));
        if (clockFade > 0.001) {
            float r = length(uvC);
            float a = atan(uvC.y, uvC.x);
            float dial = ring(r, 0.36, 0.004) * 0.8 + ring(r, 0.33, 0.002) * 0.4;
            float tick = step(0.85, fract(a / TAU * 12.0)) * (1.0 - smoothstep(0.0, 0.006, abs(r - 0.345) - 0.018));
            float back = -death * 14.0;
            vec2 hourDir = vec2(cos(back * 0.5 - PI * 0.5), sin(back * 0.5 - PI * 0.5));
            vec2 minDir = vec2(cos(back * 2.0 - PI * 0.5), sin(back * 2.0 - PI * 0.5));
            float hourHand = (1.0 - smoothstep(0.004, 0.011, abs(dot(uvC, vec2(-hourDir.y, hourDir.x)))))
                           * step(0.0, dot(uvC, hourDir)) * step(r, 0.20);
            float minHand = (1.0 - smoothstep(0.003, 0.008, abs(dot(uvC, vec2(-minDir.y, minDir.x)))))
                          * step(0.0, dot(uvC, minDir)) * step(r, 0.30);
            color += Seal.rgb * (dial + tick + hourHand + minHand) * clockFade * 0.85;
        }

        float close = smoothstep(0.15, 0.8, death);
        color = mix(color, Miasma.rgb * 0.06, smoothstep(1.0 - close * 0.95, 1.18 - close * 0.95, edge));
        float flash = smoothstep(0.80, 0.92, death) * (1.0 - smoothstep(0.92, 1.0, death));
        color = mix(color, vec3(1.0), flash);
    }

    if (gradePower > 0.001) {
        float grey = dot(color, LUMA);
        vec3 graded = mix(color, vec3(grey), 0.18);
        graded *= mix(vec3(1.0), vec3(1.04, 0.98, 1.10), 1.0);
        graded = mix(graded, graded * vec3(0.82, 0.80, 1.0) + Miasma.rgb * 0.05, smoothstep(0.45, 0.0, grey) * 0.55);
        graded += Frost.rgb * smoothstep(0.65, 1.0, grey) * 0.06;
        color = mix(color, graded, gradePower);

        float vig = smoothstep(0.42, 1.0, edge);
        color *= 1.0 - vig * 0.30 * gradePower;
    }

    color *= 1.0 - danger * danger * 0.18 * pulse * max(miasmaPower, gradePower);

    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
