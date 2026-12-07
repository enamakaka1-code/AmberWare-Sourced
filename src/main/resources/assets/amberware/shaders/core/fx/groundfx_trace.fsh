#version 330

#moj_import <minecraft:projection.glsl>

uniform sampler2D DepthSampler;
uniform sampler2D SceneSampler;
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
    return (InvViewMat * vec4(viewPosAt(uv, textureLod(DepthSampler, uv, 0.0).r), 1.0)).xyz;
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

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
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

float waterAt(vec3 rel) {
    bool inside;
    vec4 t = mapTexel(rel, inside);
    if (!inside || t.b < 0.5 / 255.0) return 0.0;
    float surface = topOf(t) - 1.0 + (t.b * 255.0 - 1.0) / 254.0;
    return 1.0 - smoothstep(0.05, 0.14, abs(rel.y + Camera.y - surface));
}

vec3 skyColour(vec3 d) {
    return mix(Sky.rgb, Zenith.rgb, pow(clamp(d.y, 0.0, 1.0), 0.6));
}

float ign(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

vec2 project(vec3 viewPos) {
    vec4 clip = ProjMat * vec4(viewPos, 1.0);
    return clip.xy / clip.w * 0.5 + 0.5;
}

void main() {
    float depth = textureLod(DepthSampler, texCoord, 0.0).r;
    if (depth >= 1.0) {
        fragColor = vec4(0.0);
        return;
    }

    vec3 vpos = viewPosAt(texCoord, depth);
    vec3 rel = (InvViewMat * vec4(vpos, 1.0)).xyz;
    vec3 n = surfaceNormal(texCoord, rel);
    if (n.y < Look.w - 0.06) {
        fragColor = vec4(0.0);
        return;
    }

    float water = Zenith.w > 0.5 ? waterAt(rel) : 0.0;
    if (Look.x < 0.001 && Rain.x < 0.001 && water < 0.01) {
        fragColor = vec4(0.0);
        return;
    }

    vec2 noiseXZ = rel.xz + Camera.xz;
    vec2 slope = vec2(0.0);
    if (water > 0.01) slope += waterWaves(noiseXZ, Camera.w) * water;
    float wet = Rain.x * exposure(rel);
    if (wet > 0.001 && Rain.y > 0.001) slope += ripples(noiseXZ * 3.0, Camera.w, Rain2.y) * Rain.y * wet * 0.22;
    n = normalize(n + vec3(-slope.x, 0.0, -slope.y));

    vec3 r = reflect(normalize(rel), n);
    mat3 toView = mat3(ViewMat);
    vec3 rv = normalize(toView * r);
    vec3 nv = toView * n;

    int steps = int(Trace.x);
    const float GROWTH = 1.06;
    float stepLen = Trace.y * (GROWTH - 1.0) / (pow(GROWTH, float(steps)) - 1.0);
    float dist = length(vpos);
    vec3 p = vpos + nv * (0.02 + dist * 0.0006);
    p += rv * stepLen * ign(gl_FragCoord.xy);

    vec3 prev = p;
    vec2 hitUV = vec2(-1.0);
    vec2 lastUV = texCoord;
    bool left = false;
    for (int i = 0; i < 128; i++) {
        if (i >= steps) break;
        prev = p;
        p += rv * stepLen;
        stepLen *= GROWTH;
        vec4 clip = ProjMat * vec4(p, 1.0);
        if (clip.w <= 0.0) {
            left = true;
            break;
        }
        vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
            left = true;
            break;
        }
        lastUV = uv;
        float sd = textureLod(DepthSampler, uv, 0.0).r;
        if (sd >= 1.0) continue;
        float sceneZ = viewPosAt(uv, sd).z;
        float behind = sceneZ - p.z;
        if (behind > 0.0 && behind < Trace.z * (1.0 + abs(sceneZ) * 0.02) + stepLen * 0.6) {
            vec3 a = prev;
            vec3 b = p;
            for (int k = 0; k < 7; k++) {
                vec3 m = (a + b) * 0.5;
                vec2 muv = project(m);
                float md = textureLod(DepthSampler, muv, 0.0).r;
                if (viewPosAt(muv, md).z - m.z > 0.0) b = m; else a = m;
            }
            hitUV = project(b);
            break;
        }
    }

    vec3 fallback = skyColour(r);
    if (textureLod(DepthSampler, lastUV, 0.0).r >= 1.0) {
        fallback = mix(textureLod(SceneSampler, lastUV, 0.0).rgb, fallback, left ? 0.35 : 0.0);
    } else if (!left) {
        fallback = mix(textureLod(SceneSampler, lastUV, 0.0).rgb, fallback, 0.4);
    }
    vec3 color = fallback;
    if (hitUV.x >= 0.0) {
        vec2 e = smoothstep(vec2(0.0), vec2(Trace.w), hitUV) * smoothstep(vec2(0.0), vec2(Trace.w), 1.0 - hitUV);
        color = mix(fallback, textureLod(SceneSampler, hitUV, 0.0).rgb, e.x * e.y);
    }
    fragColor = vec4(color, 1.0);
}
