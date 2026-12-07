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

in vec4 vColor;
in vec3 vNormal;
in vec3 vRelPos;
in vec3 vWorld;
in float vHeight;
in float vAcross;
in float vGust;
in float vFlat;
flat in float vMaterial;

out vec4 fragColor;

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

float fbm3(vec2 p) {
    return valueNoise(p) * 0.55 + valueNoise(p * 2.07 + 13.1) * 0.3 + valueNoise(p * 4.3 - 7.7) * 0.15;
}

vec3 groundAlbedo(vec2 p, vec3 tint, float detail, out float height) {
    float patches = fbm3(p * 0.3);
    float mid = valueNoise(p * 2.4);
    float fine = valueNoise(p * 9.0) * 0.6 + valueNoise(p * 23.0) * 0.4;
    fine = mix(0.5, fine, detail);

    vec3 mossDark = tint * 0.7;
    vec3 mossLight = tint * vec3(1.3, 1.4, 1.0) + vec3(0.03, 0.05, 0.0);
    vec3 moss = mix(mossDark, mossLight, fine);

    vec3 soil = vec3(0.16, 0.115, 0.07) * (0.75 + 0.5 * fine);
    vec3 straw = vec3(0.52, 0.46, 0.27) * (0.8 + 0.35 * mid);

    float bare = smoothstep(0.6, 0.76, patches) * (0.5 + 0.5 * mid);
    vec3 color = mix(moss, soil, bare * 0.85);

    float angle = floor(valueNoise(p * 1.3) * 4.0) * 0.785;
    mat2 rot = mat2(cos(angle), -sin(angle), sin(angle), cos(angle));
    vec2 q = rot * p;
    float streak = smoothstep(0.78, 0.95, valueNoise(vec2(q.x * 3.0, q.y * 28.0)));
    color = mix(color, straw, streak * 0.6 * detail);

    float sprout = smoothstep(0.8, 0.92, valueNoise(p * 15.0 + 7.0)) * detail;
    color = mix(color, mossLight * 1.15, sprout * 0.55);

    color *= mix(1.0, 0.62 + 0.38 * fine, detail);

    height = fine * 0.65 + mid * 0.35 - streak * 0.2 - bare * 0.3;
    return color;
}

void main() {
    vec3 albedo = vColor.rgb;
    vec3 view = normalize(-vRelPos);
    vec3 normal = normalize(vNormal);
    float dist = length(vRelPos);
    float detail = 1.0 - smoothstep(7.0, 18.0, dist);

    vec3 sunDir = normalize(Sun.xyz);
    float daylight = Sun.w;
    float rain = Field.w;

    float ao;
    float translucency;
    float specular = 0.1;

    if (vMaterial > 237.0) {
        float a = abs(vAcross);
        float rib = 1.0 - smoothstep(0.0, 0.22, a);
        albedo *= 1.0 + 0.12 * rib;
        albedo *= 0.96 + 0.04 * cos(a * 20.0);
        albedo = mix(albedo, albedo * 1.12 + vec3(0.015, 0.03, 0.0), smoothstep(0.7, 1.0, a) * 0.35);
        albedo *= 1.0 + vGust * 0.1 * vHeight;
        albedo = mix(albedo, albedo * vec3(1.32, 1.22, 0.78) + vec3(0.05, 0.04, 0.0), vFlat * 0.9);
        ao = mix(0.36, 1.0, pow(vHeight, 0.7));
        translucency = 0.6;
    } else if (vMaterial > 210.0) {
        float grain = valueNoise(vec2(vAcross * 3.0, vWorld.y * 90.0));
        albedo *= 0.8 + 0.4 * grain;
        ao = 1.0;
        translucency = 0.5;
    } else if (vMaterial > 175.0) {
        ao = mix(0.4, 1.0, vHeight);
        translucency = 0.35;
    } else if (vMaterial > 135.0) {
        albedo *= 0.93 + 0.07 * cos(vAcross * 3.14159 * 5.0);
        ao = 1.0;
        translucency = 0.75;
        specular = 0.06;
    } else if (vMaterial > 110.0) {
        albedo *= 0.94 + 0.08 * (1.0 - smoothstep(0.0, 0.3, abs(vAcross)));
        ao = 0.72;
        translucency = 0.45;
        specular = 0.16;
    } else if (vMaterial > 75.0) {
        albedo *= 0.75 + 0.35 * valueNoise(vWorld.xz * 260.0);
        ao = 0.95;
        translucency = 0.2;
    } else {
        bool side = vMaterial < 40.0;
        vec2 p = side ? vec2(vWorld.x + vWorld.z, vWorld.y * 1.3) : vWorld.xz;
        float h;
        albedo = groundAlbedo(p, vColor.rgb, detail, h);
        if (side) {
            albedo = mix(albedo, vec3(0.2, 0.15, 0.09) * (0.8 + 0.4 * h), 0.18) * 1.15;
        } else {
            float e = 0.03;
            float hx, hz;
            groundAlbedo(p + vec2(e, 0.0), vColor.rgb, detail, hx);
            groundAlbedo(p + vec2(0.0, e), vColor.rgb, detail, hz);
            normal = normalize(vec3(-(hx - h) / e * 0.025, 1.0, -(hz - h) / e * 0.025));
        }
        ao = side ? 0.75 : 0.44;
        translucency = 0.0;
        specular = 0.03;
    }

    if (dot(normal, view) < 0.0) normal = -normal;

    vec3 keyDir = daylight > 0.0 || sunDir.y > -0.05 ? sunDir : -sunDir;
    float ndl = dot(normal, keyDir);
    float diffuse = max(ndl, 0.0);
    float transmitted = max(-ndl, 0.0) * translucency;

    vec3 sunColor = mix(vec3(1.0, 0.62, 0.34), vec3(1.0, 0.94, 0.80), smoothstep(0.0, 0.4, sunDir.y));
    sunColor = mix(vec3(0.55, 0.65, 0.95), sunColor, daylight);
    float sunStrength = mix(0.2, 0.62, daylight) * (1.0 - rain * 0.65);
    vec3 skyAmbient = mix(vec3(0.17, 0.2, 0.31), vec3(0.60, 0.63, 0.60), daylight);
    skyAmbient *= 0.8 + 0.2 * normal.y;
    skyAmbient = mix(skyAmbient, skyAmbient * 0.8, rain);

    vec3 light = skyAmbient * ao + sunColor * sunStrength * (diffuse + transmitted) * mix(0.45, 1.0, ao);
    vec3 color = albedo * light * 1.35;

    float backlit = pow(max(dot(-view, sunDir), 0.0), 5.0) * daylight * (1.0 - rain);
    color += albedo * vec3(1.0, 0.98, 0.62) * backlit * translucency * 0.55 * max(vHeight, 0.25);

    vec3 halfway = normalize(sunDir + view);
    float spec = pow(max(dot(normal, halfway), 0.0), mix(28.0, 60.0, rain)) * specular * (1.0 + rain * 3.0)
               * daylight * max(vHeight, 0.3);
    color += sunColor * spec;

    if (vMaterial > 175.0) {
        float rim = pow(1.0 - abs(dot(normalize(vNormal), view)), 3.0);
        color += skyAmbient * rim * 0.22 * max(vHeight, 0.2);
    }

    color = vec3(1.0) - exp(-color * 1.25);

    fragColor = vec4(color, 1.0);
}
