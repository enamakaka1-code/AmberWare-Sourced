#version 330

layout(std140) uniform SkyData {
    vec4 Time;
    vec4 Sun;
    vec4 Moon;
    vec4 SkyLo;
    vec4 SkyHi;
    vec4 Planet;
    vec4 PlanetTint;
    vec4 RingTint;
    vec4 Neb1;
    vec4 Neb2;
    vec4 Aurora;
    vec4 Opts;
    vec4 Screen;
    vec4 MoonTint;
    mat4 InvView;
};

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D SkySampler;

in vec2 texCoord;
flat in mat4 InvProj;

out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;

float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    return fract(p * (p + p));
}

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = vec3(dot(p, vec3(127.1, 311.7, 74.7)),
             dot(p, vec3(269.5, 183.3, 246.1)),
             dot(p, vec3(113.5, 271.9, 124.6)));
    return fract(sin(p) * 43758.5453);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), u.x),
               mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x), u.y);
}

float vnoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float n000 = hash13(i);
    float n100 = hash13(i + vec3(1, 0, 0));
    float n010 = hash13(i + vec3(0, 1, 0));
    float n110 = hash13(i + vec3(1, 1, 0));
    float n001 = hash13(i + vec3(0, 0, 1));
    float n101 = hash13(i + vec3(1, 0, 1));
    float n011 = hash13(i + vec3(0, 1, 1));
    float n111 = hash13(i + vec3(1, 1, 1));
    return mix(mix(mix(n000, n100, u.x), mix(n010, n110, u.x), u.y),
               mix(mix(n001, n101, u.x), mix(n011, n111, u.x), u.y), u.z);
}

float fbm3(vec3 p, int octaves) {
    float sum = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < 7; i++) {
        if (i >= octaves) break;
        sum += vnoise3(p) * amp;
        norm += amp;
        p = p * 2.07 + 13.1;
        amp *= 0.5;
    }
    return sum / max(norm, 1e-4);
}

float fbm2(vec2 p, int octaves) {
    float sum = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    mat2 rot = mat2(0.8, -0.6, 0.6, 0.8);
    for (int i = 0; i < 7; i++) {
        if (i >= octaves) break;
        sum += vnoise2(p) * amp;
        norm += amp;
        p = rot * p * 2.03 + 7.7;
        amp *= 0.5;
    }
    return sum / max(norm, 1e-4);
}

vec3 rotateAxis(vec3 v, vec3 axis, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    return v * c + cross(axis, v) * s + axis * dot(axis, v) * (1.0 - c);
}

vec3 atmosphere(vec3 dir, vec3 sunDir, float daylight) {
    float up = clamp(dir.y, -1.0, 1.0);
    float t = pow(clamp(up * 0.5 + 0.5, 0.0, 1.0), 0.55);
    vec3 col = mix(SkyLo.rgb, SkyHi.rgb, smoothstep(0.42, 0.95, t));

    float haze = pow(1.0 - clamp(abs(up), 0.0, 1.0), 6.0);
    col = mix(col, SkyLo.rgb * 1.08, haze * 0.55);

    float cosSun = max(dot(dir, sunDir), 0.0);
    float lowSun = 1.0 - smoothstep(0.0, 0.45, sunDir.y);
    vec3 glowTint = mix(vec3(1.0, 0.95, 0.85), vec3(1.0, 0.52, 0.22), lowSun);
    col += glowTint * pow(cosSun, 8.0) * 0.22 * daylight;
    col += glowTint * pow(cosSun, 180.0) * 0.5 * daylight;
    float horizonBand = pow(1.0 - clamp(abs(up), 0.0, 1.0), 3.0);
    col += glowTint * horizonBand * lowSun * daylight * 0.35
         * pow(max(dot(normalize(vec3(dir.x, 0.0, dir.z) + 1e-5), normalize(vec3(sunDir.x, 0.0, sunDir.z) + 1e-5)), 0.0), 2.0);
    return col;
}

vec3 stars(vec3 dir, float density) {
    if (density <= 0.0) return vec3(0.0);
    vec3 total = vec3(0.0);
    for (int layer = 0; layer < 2; layer++) {
        float scale = layer == 0 ? 180.0 : 340.0;
        vec3 p = dir * scale;
        vec3 cell = floor(p);
        vec3 f = p - cell - 0.5;
        for (int i = 0; i < 2; i++) {
            vec3 c = cell + vec3(0.0);
            vec3 rnd = hash33(c + float(layer) * 37.0);
            if (rnd.x > density * (layer == 0 ? 0.030 : 0.055)) break;
            vec3 offset = (rnd - 0.5) * 0.7;
            float d = length(f - offset);
            float mag = pow(hash13(c + 7.3 + float(layer)), 6.0);
            float core = smoothstep(0.26, 0.0, d);
            float halo = smoothstep(0.55, 0.0, d) * 0.22;
            float temp = hash13(c + 19.7);
            vec3 tint = temp < 0.18 ? vec3(0.72, 0.82, 1.0)
                      : (temp > 0.86 ? vec3(1.0, 0.78, 0.58) : vec3(1.0, 0.98, 0.95));
            float twinkle = 0.82 + 0.18 * sin(Time.x * (1.6 + rnd.y * 3.0) + rnd.z * 40.0);
            total += tint * (core + halo) * (0.18 + mag * 2.6) * twinkle;
            break;
        }
    }
    return total;
}

vec4 planetBody(vec3 dir, vec3 bodyDir, float radius, vec3 tint, vec3 sunDir, vec3 axis,
                float bands, float craters, float ambient, float ringShadow) {
    float cosA = dot(dir, bodyDir);
    if (cosA < cos(radius * 1.02)) return vec4(0.0);

    vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), bodyDir) + vec3(1e-5, 0.0, 0.0));
    vec3 up = normalize(cross(bodyDir, right));
    float theta = acos(clamp(cosA, -1.0, 1.0));
    vec3 tangent = normalize(dir - bodyDir * cosA + vec3(1e-6));
    float u = theta * dot(tangent, right) / radius;
    float v = theta * dot(tangent, up) / radius;
    float h2 = u * u + v * v;
    if (h2 > 1.0) return vec4(0.0);

    float z = sqrt(max(0.0, 1.0 - h2));
    vec3 n = normalize(u * right + v * up - z * bodyDir);

    vec3 col = tint;
    if (bands > 0.0) {
        float lat = asin(clamp(dot(n, axis), -1.0, 1.0));
        vec3 lon = normalize(n - axis * dot(n, axis));
        float lonA = atan(dot(lon, right), dot(lon, up));
        float band = fbm2(vec2(lonA * 0.6 + Time.x * 0.004, lat * 7.0), 5);
        float band2 = fbm2(vec2(lonA * 1.8 - Time.x * 0.006, lat * 15.0), 4);
        float stripe = 0.5 + 0.5 * sin(lat * 18.0 + band * 3.6);
        col *= 0.76 + 0.48 * mix(stripe, band2, 0.45);
        vec2 spot = vec2(lonA - 1.1, (lat + 0.33) * 2.1);
        float spotD = length(spot * vec2(0.55, 1.0));
        col = mix(col, vec3(0.92, 0.55, 0.38), (1.0 - smoothstep(0.10, 0.34, spotD)) * 0.75 * bands);
    }
    if (craters > 0.0) {
        float c = fbm3(n * 9.0, 4);
        float pits = smoothstep(0.52, 0.78, fbm3(n * 20.0 + 5.0, 3));
        col *= 0.72 + 0.5 * c;
        col *= 1.0 - pits * 0.35 * craters;
    }

    float ndl = dot(n, sunDir);
    float lit = smoothstep(-0.22, 0.34, ndl);

    if (ringShadow > 0.0) {
        float denom = dot(sunDir, axis);
        if (abs(denom) > 1e-3) {
            float t = -dot(n, axis) / denom;
            if (t > 0.0) {
                vec3 q = n + sunDir * t;
                float rr = length(q - axis * dot(q, axis));
                float band = smoothstep(1.16, 1.21, rr) * (1.0 - smoothstep(2.36, 2.44, rr));
                band *= 1.0 - (1.0 - smoothstep(0.0, 0.04, abs(rr - 1.72))) * 0.9;
                lit *= 1.0 - band * 0.82 * ringShadow;
            }
        }
    }

    float limb = pow(max(z, 0.0), 0.32);
    col *= (ambient + lit * 1.25) * limb;
    col += tint * pow(1.0 - clamp(z, 0.0, 1.0), 7.0) * lit * 0.6;

    float coverage = 1.0 - smoothstep(0.985, 1.0, sqrt(h2));
    return vec4(col, coverage);
}

vec4 planetRings(vec3 dir, vec3 bodyDir, float radius, float opening, vec3 tint, vec3 sunDir, out bool nearSide) {
    nearSide = false;
    vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), bodyDir) + vec3(1e-5, 0.0, 0.0));
    vec3 up = normalize(cross(bodyDir, right));
    float cosA = dot(dir, bodyDir);
    float theta = acos(clamp(cosA, -1.0, 1.0));
    if (theta > radius * 2.6) return vec4(0.0);
    vec3 tangent = normalize(dir - bodyDir * cosA + vec3(1e-6));
    float u = theta * dot(tangent, right) / radius;
    float v = theta * dot(tangent, up) / radius;

    float open = max(opening, 0.06);
    float rr = length(vec2(u, v / open));
    if (rr < 1.18 || rr > 2.42) return vec4(0.0);

    float t = (rr - 1.18) / (2.42 - 1.18);
    float fine = fbm2(vec2(rr * 42.0, 0.5), 4);
    float density = 0.55 + 0.45 * sin(rr * 46.0 + fine * 7.0);
    density *= 0.45 + 0.75 * fbm2(vec2(rr * 13.0, 3.3), 4);
    density *= 1.0 - (1.0 - smoothstep(0.0, 0.035, abs(rr - 1.72))) * 0.92;
    density *= 1.0 - (1.0 - smoothstep(0.0, 0.016, abs(rr - 2.03))) * 0.7;
    density *= 1.0 - (1.0 - smoothstep(0.0, 0.012, abs(rr - 1.33))) * 0.5;
    density *= smoothstep(0.0, 0.07, t) * (1.0 - smoothstep(0.86, 1.0, t));
    density = clamp(density, 0.0, 1.0);
    if (density <= 0.002) return vec4(0.0);

    nearSide = v < 0.0;

    vec2 ringPos = vec2(u, v / open);
    vec2 sunProj = vec2(dot(sunDir, right), dot(sunDir, up) / open);
    float sl = length(sunProj);
    if (sl > 1e-4) {
        sunProj /= sl;
        float along = dot(ringPos, sunProj);
        float across = length(ringPos - sunProj * along);
        float shadow = step(along, 0.0) * (1.0 - smoothstep(0.75, 1.15, across));
        density *= 1.0 - shadow * 0.9;
    }

    float brightness = mix(0.55, 1.0, opening);
    vec3 col = tint * brightness * (0.75 + 0.5 * fine);
    return vec4(col, clamp(density * mix(0.75, 1.0, opening), 0.0, 1.0));
}

vec3 auroraLayer(vec3 dir, float strength, float daylight) {
    if (strength <= 0.0 || dir.y < -0.05) return vec3(0.0);
    float azim = atan(dir.z, dir.x);
    float elev = clamp(dir.y, 0.0, 1.0);

    float baseShape = fbm2(vec2(azim * 1.6 + Time.x * 0.012, 0.7), 4);
    float curtain = fbm2(vec2(azim * 9.0 + Time.x * 0.06, elev * 2.4 - Time.x * 0.05), 4);
    float ribbon = fbm2(vec2(azim * 26.0 - Time.x * 0.11, elev * 5.0), 3);

    float top = 0.07 + baseShape * 0.45;
    float body = smoothstep(0.0, 0.05, elev) * (1.0 - smoothstep(top * 0.55, top, elev));
    float shape = body * smoothstep(0.42, 0.78, curtain) * (0.55 + 0.75 * ribbon);

    vec3 col = mix(Aurora.rgb, vec3(0.55, 0.35, 1.0), smoothstep(0.0, top, elev));
    col = mix(col, vec3(0.45, 1.0, 0.72), 0.25 * (1.0 - smoothstep(0.0, top * 0.5, elev)));
    float flicker = 0.78 + 0.22 * sin(Time.x * 1.7 + azim * 5.0);
    return col * shape * strength * flicker * (1.0 - daylight) * 1.6;
}

vec3 meteors(vec3 dir, float amount) {
    if (amount <= 0.0) return vec3(0.0);
    vec3 total = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        float period = 7.0 + float(i) * 3.3;
        float slot = floor(Time.x / period + float(i) * 11.0);
        float phase = fract(Time.x / period + float(i) * 11.0);
        if (hash11(slot + float(i) * 53.0) > amount * 0.55) continue;

        vec3 a = normalize(hash33(vec3(slot, i, 3.0)) - 0.5 + vec3(0.0, 0.55, 0.0));
        vec3 b = normalize(hash33(vec3(slot, i, 9.0)) - 0.5 + vec3(0.0, 0.25, 0.0));
        float travel = smoothstep(0.0, 1.0, phase);
        vec3 head = normalize(mix(a, b, travel));
        vec3 tailDir = normalize(b - a);

        float d = length(dir - head);
        float along = dot(dir - head, -tailDir);
        float across = length((dir - head) + tailDir * along);
        float tail = smoothstep(0.16, 0.0, across) * smoothstep(0.22, 0.0, abs(along - 0.06)) ;
        float core = smoothstep(0.012, 0.0, d);
        float fade = sin(phase * PI);
        total += (vec3(1.0, 0.96, 0.88) * core * 2.2 + vec3(0.75, 0.85, 1.0) * tail * 0.5) * fade;
    }
    return total;
}

vec3 cirrus(vec3 dir, float amount, vec3 sunDir, float daylight) {
    if (amount <= 0.0 || dir.y < 0.015) return vec3(0.0);
    vec2 p = dir.xz / max(dir.y, 0.02) * 0.45 + vec2(Time.x * 0.0035, Time.x * 0.0012);
    float n = fbm2(p * 0.8, 4);
    float wisp = fbm2(p * 2.6 + n * 1.5, 3);
    float density = smoothstep(0.52, 0.86, n * 0.65 + wisp * 0.5);
    density *= smoothstep(0.015, 0.16, dir.y);
    density *= amount;
    if (density <= 0.001) return vec3(0.0);

    float toSun = max(dot(dir, sunDir), 0.0);
    vec3 lit = mix(vec3(0.86, 0.88, 0.95), vec3(1.0, 0.86, 0.70), pow(toSun, 3.0));
    lit *= mix(0.25, 1.0, daylight);
    return lit * density;
}

void main() {
    vec3 scene = texture(SceneSampler, texCoord).rgb;
    float depth = texture(DepthSampler, texCoord).r;
    if (depth < 0.999999) {
        fragColor = vec4(scene, 1.0);
        return;
    }

    vec4 viewPos = InvProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 dir = normalize(mat3(InvView) * (viewPos.xyz / viewPos.w));

    float daylight = Time.y;
    float rain = Time.z;
    vec3 sunDir = normalize(Sun.xyz);

    vec3 spinAxis = normalize(vec3(0.26, 0.94, 0.22));
    vec3 starDir = rotateAxis(dir, spinAxis, Time.w);

    vec3 col = atmosphere(dir, sunDir, daylight);

    float night = pow(1.0 - daylight, 1.6) * (1.0 - rain * 0.85);
    if (night > 0.004) {
        vec2 skyUv = vec2(atan(starDir.z, starDir.x) / TAU + 0.5,
                          acos(clamp(starDir.y, -1.0, 1.0)) / PI);
        col += textureLod(SkySampler, skyUv, 0.0).rgb * 2.0 * night;
        col += stars(starDir, Neb2.a) * night;
        float band = exp(-pow((dir.y - 0.05) / 0.055, 2.0));
        col += vec3(0.10, 0.26, 0.21) * band * night * 0.45;
    }

    col += auroraLayer(dir, Aurora.a, daylight) * (1.0 - rain * 0.7);

    vec4 moon = vec4(0.0);
    float moonCover = 0.0;
    if (Moon.w > 0.0) {
        vec3 moonAxis = normalize(vec3(0.2, 0.9, 0.1));
        vec3 swing = normalize(cross(sunDir, moonAxis) + vec3(1e-5));
        vec3 phaseDir = normalize(mix(sunDir, swing, clamp(Screen.w, 0.0, 1.0)));
        moon = planetBody(dir, normalize(Moon.xyz), Moon.w, MoonTint.rgb,
                          phaseDir, moonAxis, 0.0, 1.0, 0.04, 0.0);
        moonCover = moon.a;
    }

    float sunVis = max(Screen.z, 0.0) * (1.0 - moonCover);
    float sunDisc = 1.0 - smoothstep(Sun.w * 0.82, Sun.w, acos(clamp(dot(dir, sunDir), -1.0, 1.0)));
    vec3 sunColour = mix(vec3(1.0, 0.55, 0.22), vec3(1.0, 0.97, 0.90), smoothstep(0.0, 0.35, sunDir.y));
    col = mix(col, sunColour * 3.0, sunDisc * min(sunVis, 1.0) * (1.0 - moonCover));
    float toSun = max(dot(dir, sunDir), 0.0);
    col += sunColour * pow(toSun, 2200.0) * sunVis * 2.0;
    col += sunColour * pow(toSun, 420.0) * sunVis * 0.55;

    if (Opts.y > 0.0) {
        vec3 second = normalize(rotateAxis(sunDir, spinAxis, 0.42) + vec3(0.0, -0.06, 0.0));
        float discB = 1.0 - smoothstep(Sun.w * 0.42, Sun.w * 0.55, acos(clamp(dot(dir, second), -1.0, 1.0)));
        vec3 colourB = vec3(1.0, 0.72, 0.42);
        col = mix(col, colourB * 2.6, discB * Opts.y * min(sunVis, 1.0));
        col += colourB * pow(max(dot(dir, second), 0.0), 3000.0) * Opts.y * sunVis;
    }

    if (Planet.w > 0.0) {
        vec3 planetDir = normalize(Planet.xyz);
        vec3 planetAxis = normalize(cross(normalize(cross(vec3(0.0, 1.0, 0.0), planetDir)), planetDir));
        bool nearSide = false;
        vec4 rings = PlanetTint.a > 0.0
                ? planetRings(dir, planetDir, Planet.w, RingTint.a, RingTint.rgb, sunDir, nearSide)
                : vec4(0.0);

        if (rings.a > 0.0 && !nearSide) {
            col = mix(col, rings.rgb, rings.a * PlanetTint.a);
        }
        vec4 body = planetBody(dir, planetDir, Planet.w, PlanetTint.rgb, sunDir, planetAxis, 1.0, 0.0, 0.17,
                               PlanetTint.a > 0.0 ? 1.0 : 0.0);
        col = mix(col, body.rgb, body.a);
        if (rings.a > 0.0 && nearSide) {
            col = mix(col, rings.rgb, rings.a * PlanetTint.a);
        }
    }

    if (moonCover > 0.0) {
        col = mix(col, moon.rgb * 1.5, moonCover * (0.35 + 0.65 * (1.0 - daylight)));
    }

    col += meteors(starDir, Opts.x) * (1.0 - daylight * 0.8) * (1.0 - rain);
    col += cirrus(dir, SkyHi.a, sunDir, daylight) * (1.0 - rain * 0.5);

    float grey = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(col, vec3(grey) * 0.85, rain * 0.55);

    col = mix(scene, col, clamp(Opts.w, 0.0, 1.0));
    fragColor = vec4(max(col, vec3(0.0)), 1.0);
}
