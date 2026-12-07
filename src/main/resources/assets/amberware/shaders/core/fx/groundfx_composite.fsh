#version 330

#moj_import <minecraft:projection.glsl>

uniform sampler2D DepthSampler;
uniform sampler2D SceneSampler;
uniform sampler2D ReflectSampler;
uniform sampler2D MirrorSampler;
uniform sampler2D ShelterSampler;

layout(std140) uniform GroundData {
    mat4 ViewMat;
    mat4 InvViewMat;
    vec4 Camera;
    vec4 Screen;
    vec4 Trace;
    vec4 Look;
    vec4 Rain;
    vec4 Rain2;
    vec4 Plane;
    vec4 Sky;
    vec4 Zenith;
    vec4 Sun;
    vec4 Water;
    vec4 Water2;
};

in vec2 texCoord;
flat in mat4 InvProj;

out vec4 fragColor;

vec3 viewPosAt(vec2 uv, float depth) {
    vec4 v = InvProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return v.xyz / v.w;
}

vec3 relAt(vec2 uv) {
    return (InvViewMat * vec4(viewPosAt(uv, texture(DepthSampler, uv).r), 1.0)).xyz;
}

vec3 surfaceNormal(vec2 uv, vec3 c) {
    vec3 r = relAt(uv + vec2(Screen.x, 0.0));
    vec3 l = relAt(uv - vec2(Screen.x, 0.0));
    vec3 u = relAt(uv + vec2(0.0, Screen.y));
    vec3 d = relAt(uv - vec2(0.0, Screen.y));
    vec3 dx = dot(r - c, r - c) < dot(c - l, c - l) ? r - c : c - l;
    vec3 dy = dot(u - c, u - c) < dot(c - d, c - d) ? u - c : c - d;
    vec3 n = normalize(cross(dx, dy));
    return dot(n, c) > 0.0 ? -n : n;
}

float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), u.x),
               mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x), u.y);
}

vec2 ripples(vec2 p, float t, float density) {
    vec2 cell = floor(p);
    vec2 slope = vec2(0.0);
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 c = cell + vec2(float(i), float(j));
            vec2 h = hash22(c);
            if (h.y > density) continue;
            float life = fract(t * 1.25 + h.x * 7.31);
            vec2 v = p - (c + hash22(c + 17.31));
            float dist = length(v);
            float x = dist - life * 1.15;
            float env = smoothstep(-0.38, 0.0, x) * smoothstep(0.07, 0.0, x) * (1.0 - life) * (1.0 - life);
            slope += (v / max(dist, 1.0e-4)) * cos(x * 36.0) * env;
        }
    }
    return slope;
}

vec2 waterWaves(vec2 p, float t) {
    vec2 slope = vec2(0.0);
    float amp = 1.0;
    float total = 0.0;
    float k = 6.2831853 / (4.0 * max(Water.y, 0.1));
    for (int i = 0; i < 8; i++) {
        float fi = float(i);
        float a = Water2.w + (hash11(fi * 7.31 + 1.0) - 0.5) * 2.4;
        vec2 dir = vec2(cos(a), sin(a));
        float phase = dot(dir, p) * k + t * sqrt(9.81 * k) * Water.z * 0.55 + hash11(fi * 3.17) * 6.2831853;
        float crest = exp(sin(phase) - 1.0);
        slope += dir * (k * amp * crest * cos(phase));
        total += amp;
        amp *= 0.7;
        k *= 1.42;
    }
    return slope / total * Water.x * 0.35;
}

float puddleMask(vec2 xz, float coverage) {
    float n = vnoise(xz * 0.17) * 0.55 + vnoise(xz * 0.47 + 7.3) * 0.3 + vnoise(xz * 1.9 + 1.7) * 0.15;
    float t = 1.0 - coverage * 0.85;
    return smoothstep(t, t + 0.07, n);
}

vec4 mapTexel(vec3 rel, out bool inside) {
    vec2 cell = rel.xz - Plane.zw;
    inside = Rain2.z > 0.5 && cell.x >= 0.0 && cell.y >= 0.0 && cell.x < 128.0 && cell.y < 128.0;
    return inside ? texelFetch(ShelterSampler, ivec2(cell), 0) : vec4(0.0);
}

float topOf(vec4 t) {
    return floor(t.r * 255.0 + 0.5) * 256.0 + floor(t.g * 255.0 + 0.5) - 2048.0;
}

float exposure(vec3 rel) {
    bool inside;
    vec4 t = mapTexel(rel, inside);
    if (!inside) return 1.0;
    float top = topOf(t);
    return smoothstep(top - 0.62, top - 0.48, rel.y + Camera.y);
}

vec2 waterAt(vec3 rel) {
    bool inside;
    vec4 t = mapTexel(rel, inside);
    if (!inside || t.b < 0.5 / 255.0) return vec2(0.0);
    float surface = topOf(t) - 1.0 + (t.b * 255.0 - 1.0) / 254.0;
    return vec2(1.0 - smoothstep(0.05, 0.14, abs(rel.y + Camera.y - surface)), t.a * 16.0);
}

vec3 skyColour(vec3 d) {
    return mix(Sky.rgb, Zenith.rgb, pow(clamp(d.y, 0.0, 1.0), 0.6));
}

vec3 sampleReflection(vec2 uv, float blur, float smear, vec3 fallback) {
    vec4 acc = texture(ReflectSampler, uv) * 2.0;
    if (blur > 0.01) {
        vec2 o = Screen.xy * blur;
        acc += texture(ReflectSampler, uv + vec2(o.x, 0.0)) + texture(ReflectSampler, uv - vec2(o.x, 0.0));
        acc += texture(ReflectSampler, uv + vec2(0.0, o.y)) + texture(ReflectSampler, uv - vec2(0.0, o.y));
        acc += (texture(ReflectSampler, uv + o) + texture(ReflectSampler, uv - o)
                + texture(ReflectSampler, uv + vec2(o.x, -o.y)) + texture(ReflectSampler, uv + vec2(-o.x, o.y))) * 0.6;
    }
    if (smear > 0.01) {
        for (int i = 1; i <= 6; i++) {
            float w = 1.0 - float(i) / 7.0;
            vec2 o = vec2(0.0, Screen.y * smear * float(i));
            acc += (texture(ReflectSampler, uv + o) + texture(ReflectSampler, uv - o)) * w;
        }
    }
    return acc.a > 0.001 ? acc.rgb / acc.a : fallback;
}

void main() {
    vec4 scene = texture(SceneSampler, texCoord);
    float depth = texture(DepthSampler, texCoord).r;
    if (depth >= 1.0) {
        fragColor = scene;
        return;
    }

    vec3 vpos = viewPosAt(texCoord, depth);
    vec3 rel = (InvViewMat * vec4(vpos, 1.0)).xyz;
    vec3 n = surfaceNormal(texCoord, rel);
    vec3 v = normalize(rel);
    vec2 noiseXZ = rel.xz + Camera.xz;
    float flatness = smoothstep(Look.w - 0.06, Look.w + 0.02, n.y);
    float wet = Rain.x * exposure(rel);
    vec2 water = Zenith.w > 0.5 ? waterAt(rel) * vec2(flatness, 1.0) : vec2(0.0);
    vec3 color = scene.rgb;

    vec2 slope = vec2(0.0);
    if (wet > 0.001 && Rain.y > 0.001) slope += ripples(noiseXZ * 3.0, Camera.w, Rain2.y) * Rain.y * wet * 0.22;
    vec2 waves = water.x > 0.01 ? waterWaves(noiseXZ, Camera.w) * water.x : vec2(0.0);
    slope += waves;

    if (water.x > 0.01) {
        vec2 off = waves * Water2.x * 0.045 / (1.0 + length(rel) * 0.04);
        vec2 uv2 = texCoord + off;
        float d2 = texture(DepthSampler, uv2).r;
        if (d2 >= depth - 2.0e-5 && d2 < 1.0) color = mix(color, texture(SceneSampler, uv2).rgb, water.x);
        float deep = smoothstep(0.5, 9.0, water.y) * Water2.y;
        vec3 deepCol = color * vec3(0.32, 0.55, 0.62);
        color = mix(color, deepCol, deep * water.x * 0.75);
    }

    if (wet > 0.001) {
        float dk = Rain2.x * wet * (1.0 - water.x);
        float lum = dot(color, vec3(0.299, 0.587, 0.114));
        color = max(mix(vec3(lum), color, 1.0 + 0.25 * dk), 0.0) * (1.0 - 0.42 * dk);
    }

    float puddle = (Rain.z > 0.001 && wet > 0.001) ? puddleMask(noiseXZ, Rain.z) * wet * (1.0 - water.x) : 0.0;
    float strength = max(Look.x, wet * 0.3 + puddle * 0.95) * flatness;

    vec3 wn = normalize(n + vec3(-slope.x, 0.0, -slope.y));
    float cosT = clamp(dot(-v, wn), 0.0, 1.0);
    float f0 = mix(Look.z, max(Look.z, 0.55), puddle);
    float fresnel = f0 + (1.0 - f0) * pow(1.0 - cosT, 5.0);
    float waterFresnel = 0.02 + 0.98 * pow(1.0 - cosT, 5.0);
    float waterK = water.x * clamp(waterFresnel * (0.75 + Water2.z), 0.0, 1.0);

    vec3 r = reflect(v, wn);
    float k = clamp(strength * fresnel, 0.0, 1.0);
    k = max(k, waterK);
    if (k > 0.001) {
        float blur = Look.y * 6.0 * (1.0 - puddle * 0.8) * (1.0 - water.x * 0.7);
        float smear = Rain.w * wet * (2.5 - puddle) * (1.0 - water.x);
        vec3 refl = sampleReflection(texCoord + slope * 0.004, blur, smear, skyColour(r));
        color = mix(color, refl, k);
        color += Sky.rgb * min(length(slope), 1.5) * 0.06 * wet * flatness;
    }

    float shiny = max(water.x, puddle);
    if (shiny > 0.01 && Sun.w > 0.001) {
        float sd = max(dot(r, Sun.xyz), 0.0);
        float glint = pow(sd, 900.0) * 14.0 + pow(sd, 120.0) * 0.6 + pow(sd, 12.0) * 0.05;
        color += vec3(1.0, 0.93, 0.82) * glint * Sun.w * shiny;
    }

    if (water.x > 0.01 && Water.w > 0.001) {
        float shore = 1.0 - smoothstep(0.15, 1.1, water.y);
        float n1 = vnoise(noiseXZ * 2.2 + vec2(Camera.w * 0.35, Camera.w * 0.2));
        float n2 = vnoise(noiseXZ * 5.5 - vec2(Camera.w * 0.25, 0.0));
        float lap = 0.5 + 0.5 * sin(Camera.w * 1.3 + water.y * 6.0 + n1 * 3.0);
        float foam = smoothstep(0.45, 0.75, n1 * 0.6 + n2 * 0.4 + shore * 0.5 * lap) * shore * Water.w * water.x;
        color = mix(color, vec3(0.92, 0.95, 0.96) * max(dot(Sky.rgb, vec3(0.33)) * 1.4, 0.25), clamp(foam, 0.0, 0.85));
    }

    if (Rain2.w > 0.001) {
        float onPlane = 1.0 - smoothstep(Plane.y * 0.5, Plane.y, abs(rel.y - Plane.x));
        float km = Rain2.w * onPlane * flatness;
        if (km > 0.001) {
            vec3 mirrored = texture(MirrorSampler, texCoord + slope * 0.004).rgb;
            color += mirrored * km * (0.45 + 0.55 * max(fresnel, waterFresnel));
        }
    }

    if (Sky.w > 0.001) {
        float haze = (1.0 - exp(-length(rel) * 0.012 * Sky.w)) * Rain.x;
        color = mix(color, Sky.rgb * 0.85, clamp(haze, 0.0, 0.85));
    }

    fragColor = vec4(color, scene.a);
}
