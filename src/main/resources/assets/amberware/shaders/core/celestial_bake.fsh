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

in vec2 texCoord;
out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;
const float STORE_SCALE = 0.5;

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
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

vec3 galaxy(vec3 dir, float strength) {
    if (strength <= 0.0) return vec3(0.0);
    vec3 axis = normalize(vec3(0.42, 0.52, -0.74));
    float band = dot(dir, axis);
    float core = exp(-band * band * 46.0);
    float wide = exp(-band * band * 9.0);

    float cloud = fbm3(dir * 7.0, 5);
    float fine = fbm3(dir * 22.0 + 4.0, 4);
    float dust = fbm3(dir * 11.0 + 31.0, 4);

    float centre = pow(max(dot(dir, normalize(axis + vec3(0.75, -0.1, 0.45))), 0.0), 3.0);

    float density = (wide * 0.45 + core * 0.9) * (0.35 + cloud * 0.95) * (0.6 + centre * 1.5);
    density *= 1.0 - smoothstep(0.42, 0.72, dust) * 0.85;
    density += core * fine * 0.35;

    vec3 warm = vec3(1.0, 0.88, 0.70);
    vec3 cool = vec3(0.62, 0.72, 1.0);
    vec3 col = mix(cool, warm, clamp(centre * 1.4 + cloud * 0.35, 0.0, 1.0));
    density = density / (1.0 + density * 1.35);
    return col * density * strength * 1.5;
}

vec3 nebula(vec3 dir, float strength) {
    if (strength <= 0.0) return vec3(0.0);
    float a = fbm3(dir * 2.6 + 11.0, 5);
    float b = fbm3(dir * 4.1 - 7.0, 5);
    float mask = smoothstep(0.42, 0.95, a);
    float veins = smoothstep(0.50, 0.90, b);

    vec3 col = mix(Neb1.rgb, Neb2.rgb, clamp(b * 1.3, 0.0, 1.0));
    float density = mask * (0.55 + veins * 0.9);
    density *= 1.0 - smoothstep(0.55, 0.85, fbm3(dir * 6.0 + 41.0, 4)) * 0.55;
    density = density / (1.0 + density * 0.75);
    return col * density * strength * 1.4;
}

void main() {
    float lon = (texCoord.x - 0.5) * TAU;
    float lat = texCoord.y * PI;
    float sinLat = sin(lat);
    vec3 dir = normalize(vec3(sinLat * cos(lon), cos(lat), sinLat * sin(lon)));

    vec3 col = galaxy(dir, Opts.z) + nebula(dir, Neb1.a);
    fragColor = vec4(col * STORE_SCALE, 1.0);
}
