#version 330

uniform sampler2D DepthSampler;

layout(std140) uniform SkiesData {
    mat4 ViewMat;
    mat4 InvViewMat;
    vec4 Time;
    vec4 SunDir;
    vec4 LightDir;
    vec4 Accent1;
    vec4 Accent2;
    vec4 Params;
    vec4 Rays;
    vec4 RayColor;
    vec4 Screen;
    vec4 Horizon;
};

in vec2 texCoord;
in vec3 worldRay;
flat in vec3 lightUV;

out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;

int OCT = 5;
float PX = 0.002;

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

float hash13(vec3 p3) {
    p3 = fract(p3 * 0.1031);
    p3 += dot(p3, p3.zyx + 31.32);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

vec3 hash33(vec3 p3) {
    p3 = fract(p3 * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yxz + 33.33);
    return fract((p3.xxy + p3.yxx) * p3.zyx);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), u.x),
               mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x), u.y);
}

float vnoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float a = hash13(i);
    float b = hash13(i + vec3(1.0, 0.0, 0.0));
    float c = hash13(i + vec3(0.0, 1.0, 0.0));
    float d = hash13(i + vec3(1.0, 1.0, 0.0));
    float e = hash13(i + vec3(0.0, 0.0, 1.0));
    float f1 = hash13(i + vec3(1.0, 0.0, 1.0));
    float g = hash13(i + vec3(0.0, 1.0, 1.0));
    float h = hash13(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(a, b, u.x), mix(c, d, u.x), u.y), mix(mix(e, f1, u.x), mix(g, h, u.x), u.y), u.z);
}

float fbm2(vec2 p, int oct) {
    float s = 0.0;
    float a = 0.5;
    mat2 m = mat2(1.6, 1.2, -1.2, 1.6);
    for (int i = 0; i < 8; i++) {
        if (i >= oct) break;
        s += a * vnoise2(p);
        p = m * p + vec2(3.1, 1.7);
        a *= 0.5;
    }
    return s;
}

float fbm3(vec3 p, int oct) {
    float s = 0.0;
    float a = 0.5;
    mat3 m = mat3(0.00, 0.80, 0.60, -0.80, 0.36, -0.48, -0.60, -0.48, 0.64);
    for (int i = 0; i < 8; i++) {
        if (i >= oct) break;
        s += a * vnoise3(p);
        p = m * p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return s;
}

vec3 rotZ(vec3 v, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec3(c * v.x - s * v.y, s * v.x + c * v.y, v.z);
}

vec2 rot2(vec2 v, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec2(c * v.x - s * v.y, s * v.x + c * v.y);
}

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

float planePx(vec3 d, float k, float scale) {
    float y = max(d.y + k, 0.02);
    return PX * scale * (1.0 + length(d.xz) / y) / y;
}

vec3 starLayer(vec3 d, float scale, float density, float t) {
    vec3 p = d * scale;
    vec3 cell = floor(p);
    float h = hash13(cell);
    if (h > density) return vec3(0.0);
    vec3 o = hash33(cell + 7.7) * 0.6 + 0.2;
    float dist = length(fract(p) - o) / scale;
    float big = pow(hash13(cell + 2.3), 8.0);
    float size = (0.03 + big * 0.11) / scale;
    float radius = max(size, PX * 0.85);
    float energy = min(1.0, (size * size) / (radius * radius) * 3.0);
    float core = smoothstep(radius, 0.0, dist) * energy;
    float glow = exp(-dist / max(PX * 2.5, size * 3.0)) * big * 0.35;
    float twinkle = 0.65 + 0.35 * sin(t * (1.3 + h * 37.0) + h * 91.0);
    vec3 col = mix(vec3(1.0, 0.74, 0.52), vec3(0.66, 0.78, 1.0), hash13(cell + 5.1));
    col = mix(col, vec3(1.0), 0.45);
    return col * (core * (0.7 + big * 4.0) + glow) * twinkle;
}

vec3 stars(vec3 d, float amount, float t) {
    if (amount <= 0.001) return vec3(0.0);
    return (starLayer(d, 150.0, 0.12 * amount, t) * 1.3 + starLayer(d, 340.0, 0.2 * amount, t * 1.3) * 0.55) * amount;
}

vec3 milkyWay(vec3 d, float amount) {
    if (amount <= 0.001) return vec3(0.0);
    vec3 n = normalize(vec3(0.35, 0.55, -0.76));
    float b = dot(d, n);
    float band = exp(-b * b * 16.0);
    if (band < 0.01) return vec3(0.0);
    float dust = fbm3(d * 5.0, OCT);
    float lanes = smoothstep(0.42, 0.72, fbm3(d * 9.0 + 4.0, max(OCT - 1, 3)));
    float grain = pow(fbm3(d * 26.0, 3), 3.0);
    vec3 col = mix(vec3(0.5, 0.58, 0.85), vec3(1.0, 0.82, 0.64), dust);
    return col * band * ((0.25 + 0.75 * dust) * (1.0 - lanes * 0.8) + grain * 1.5) * amount * 0.22;
}

float airMass(float cosZ) {
    float c = clamp(cosZ, 0.0, 1.0);
    float zDeg = degrees(acos(c));
    return 1.0 / (c + 0.50572 * pow(max(96.07995 - zDeg, 0.5), -1.6364));
}

vec3 atmosphere(vec3 d, vec3 sd, float haze, out vec3 sunTransmit) {
    vec3 kR = vec3(0.0596, 0.1324, 0.331);
    float kM = 0.021 * haze;
    vec3 ext = kR + kM;
    float mu = dot(d, sd);
    float mV = airMass(d.y);
    float mS = airMass(sd.y);
    float pR = 0.0596831 * (1.0 + mu * mu);
    const float G = 0.76;
    float pM = 0.0795775 * (1.0 - G * G) / pow(max(1.0 + G * G - 2.0 * G * mu, 1.0e-4), 1.5);
    float sunUp = smoothstep(-0.14, 0.04, sd.y);
    sunTransmit = exp(-ext * mS) * sunUp;
    vec3 scatter = (kR * pR + kM * pM) / ext;
    vec3 sky = 22.0 * scatter * (1.0 - exp(-ext * mV)) * exp(-ext * mS * 0.45) * sunUp;
    sky += vec3(0.0035, 0.0055, 0.012) * (1.0 - sunUp) * (0.4 + 0.6 * exp(-max(d.y, 0.0) * 3.0));
    return sky;
}

vec3 sunDisk(vec3 d, vec3 sd, vec3 transmit, float size) {
    float r = length(d - sd);
    float radius = max(size, PX * 1.5);
    float x = clamp(r / radius, 0.0, 1.0);
    float limb = 1.0 - 0.55 * (1.0 - sqrt(1.0 - x * x));
    float disk = smoothstep(radius, radius * 0.86, r) * limb;
    float glow = exp(-r * 55.0) * 0.5 + exp(-r * 11.0) * 0.06;
    return transmit * (disk * 55.0 + glow * 4.0);
}

vec3 moonDisk(vec3 d, vec3 md, float size) {
    vec3 dd = d - md;
    float r = length(dd);
    float radius = max(size, PX * 1.5);
    float disk = smoothstep(radius, radius * 0.9, r);
    float mare = fbm3(dd / radius * 2.2 + 11.0, 4);
    vec3 col = vec3(0.86, 0.87, 0.9) * (0.7 + 0.45 * smoothstep(0.35, 0.65, mare));
    return col * disk * 1.3 + vec3(0.28, 0.33, 0.45) * exp(-r * 28.0) * 0.12;
}

vec4 cumulus(vec3 d, vec3 sd, vec3 sunCol, vec3 ambient, float coverage, float t) {
    if (d.y <= 0.0 || coverage <= 0.001) return vec4(0.0);
    vec2 wind = vec2(t * 0.012, t * 0.004);
    vec2 p = d.xz / (d.y + 0.08) * 1.4 + wind;
    float th = mix(0.78, 0.3, coverage);
    float n = fbm2(p, OCT);
    float dens = smoothstep(th, th + 0.22, n);
    if (dens <= 0.001) return vec4(0.0);
    vec2 toSun = normalize(sd.xz + 1.0e-4) * 0.12;
    float n2 = fbm2(p + toSun, max(OCT - 1, 3));
    float shadow = smoothstep(th - 0.05, th + 0.35, n2);
    float light = exp(-shadow * 2.4);
    float mu = max(dot(d, sd), 0.0);
    vec3 col = ambient * (1.0 - dens * 0.45) + sunCol * light * 1.1;
    col += sunCol * pow(mu, 12.0) * (1.0 - dens) * 2.5;
    float fade = smoothstep(0.0, 0.12, d.y);
    return vec4(col, dens * fade);
}

vec4 cirrus(vec3 d, vec3 sunCol, vec3 ambient, float amount, float t) {
    if (d.y <= 0.0 || amount <= 0.001) return vec4(0.0);
    vec2 p = d.xz / (d.y + 0.25) * 0.9;
    p = rot2(p, 0.6) * vec2(0.35, 2.4) + vec2(t * 0.01, 0.0);
    float n = fbm2(p, OCT);
    float w = smoothstep(0.45, 0.85, n) * amount;
    return vec4(ambient * 0.8 + sunCol * 1.2, w * 0.7 * smoothstep(0.0, 0.2, d.y));
}

vec3 spaceBackground(vec3 d, float t) {
    vec3 col = vec3(0.0018, 0.0018, 0.005);
    col += stars(d, Params.y, t);
    vec3 n = normalize(vec3(0.2, 0.9, 0.38));
    float b = dot(d, n);
    float band = exp(-b * b * 10.0);
    float neb = fbm3(d * 3.0 + 2.0, OCT);
    col += mix(Accent2.rgb, Accent1.rgb, neb) * band * pow(neb, 2.0) * 0.18;
    col += vec3(0.8, 0.74, 0.68) * band * pow(fbm3(d * 13.0, 3), 3.0) * 0.3;
    return col;
}

vec3 themeClear(vec3 d, float t, float haze, float cirrusAmount) {
    vec3 sd = SunDir.xyz;
    vec3 trans;
    vec3 col = atmosphere(d, sd, haze, trans);
    float night = 1.0 - smoothstep(-0.18, 0.06, sd.y);
    vec3 sr = rotZ(d, -Accent1.w);
    float above = smoothstep(-0.02, 0.12, d.y);
    col += (stars(sr, Params.y, t) + milkyWay(sr, Params.y)) * night * above;
    col += moonDisk(d, -sd, 0.024) * night * above;
    col += sunDisk(d, sd, trans, 0.0125) * above;

    vec3 zenith;
    vec3 tz;
    zenith = atmosphere(vec3(0.0, 1.0, 0.0), sd, haze, tz);
    vec3 sunCol = trans * 3.2 * Accent1.rgb;
    vec3 ambient = zenith * 1.6 + vec3(0.012, 0.015, 0.025) * night;
    vec4 hi = cirrus(d, sunCol, ambient, cirrusAmount, t);
    col = mix(col, hi.rgb, hi.a);
    vec4 cl = cumulus(d, sd, sunCol, ambient, Params.x, t);
    col = mix(col, cl.rgb, cl.a);
    return col;
}

vec3 themeOvercast(vec3 d, float t) {
    vec3 sd = SunDir.xyz;
    float day = SunDir.w;
    float level = mix(0.03, 1.0, day);
    vec3 lightCol = Accent1.rgb * 0.75 * level;
    vec3 darkCol = Accent2.rgb * 0.38 * level;
    vec3 col = lightCol;
    if (d.y > -0.05) {
        vec2 p = d.xz / (max(d.y, 0.0) + 0.12) * 1.1 + vec2(t * 0.03, t * 0.012);
        float n = fbm2(p, OCT);
        float n2 = fbm2(p * 2.3 - vec2(t * 0.02, 0.0), max(OCT - 1, 3));
        float deck = smoothstep(0.25, 0.85, n * 0.7 + n2 * 0.4);
        col = mix(lightCol, darkCol, deck);
        col += lightCol * pow(max(dot(d, sd), 0.0), 5.0) * 0.7 * day * (1.0 - deck * 0.7);
    }
    float shaft = fbm3(vec3(d.x * 7.0, d.y * 1.6 + t * 0.55, d.z * 7.0), 3);
    float shaftMask = smoothstep(0.3, 0.0, d.y) * smoothstep(-0.06, 0.02, d.y);
    col = mix(col, darkCol * 0.85, smoothstep(0.45, 0.72, shaft) * shaftMask * 0.6);
    col = mix(col, lightCol * 0.9, exp(-max(d.y, 0.0) * 9.0) * 0.55);
    return col;
}

float bolt(float side, float v, float top, float seed) {
    if (v < -0.02 || v > top) return 0.0;
    float x = (fbm2(vec2(v * 14.0, seed), 4) - 0.5) * 0.11 + (vnoise2(vec2(v * 70.0, seed * 3.0)) - 0.5) * 0.018;
    float w = max(0.0016, PX * 0.8);
    float core = exp(-abs(side - x) / w);
    float halo = exp(-abs(side - x) / (w * 9.0)) * 0.25;
    return (core + halo) * smoothstep(top, top * 0.85, v);
}

vec3 themeStorm(vec3 d, float t) {
    float day = SunDir.w;
    float level = mix(0.02, 0.32, day);
    vec3 col = Accent2.rgb * 0.35 * level;
    float dens = 0.0;
    if (d.y > -0.05) {
        vec2 p = d.xz / (max(d.y, 0.0) + 0.1) * 0.9;
        vec2 w = vec2(fbm2(p + t * 0.04, 3), fbm2(p + vec2(5.2, 1.3) - t * 0.03, 3));
        float n = fbm2(p + w * 1.6 + vec2(t * 0.02, 0.0), OCT);
        dens = smoothstep(0.28, 0.8, n);
        col = mix(Accent2.rgb * 0.55, Accent2.rgb * 0.1, dens) * level * 2.0;
        float rim = smoothstep(0.35, 0.55, n) - smoothstep(0.55, 0.8, n);
        col += Accent2.rgb * rim * level * 0.6;
    }

    vec3 flashCol = Accent1.rgb;
    vec3 add = vec3(0.0);
    for (int k = 0; k < 2; k++) {
        float period = 4.1 + float(k) * 2.9;
        float slot = floor((t + float(k) * 1.37) / period);
        float local = (t + float(k) * 1.37) - slot * period - hash11(slot * 7.13 + float(k)) * period * 0.5;
        if (local < 0.0 || local > 0.7) continue;
        float strobe = exp(-local * 9.0) + 0.75 * exp(-abs(local - 0.13) * 40.0) + 0.5 * exp(-abs(local - 0.31) * 35.0);
        float az = hash11(slot * 3.71 + float(k) * 11.0) * TAU;
        vec2 dirH = vec2(cos(az), sin(az));
        float along = dot(d.xz, dirH);
        float glowAmount = 0.0;
        if (along > 0.05) {
            float side = (d.x * dirH.y - d.z * dirH.x) / along;
            float v = d.y / along;
            float top = 0.22 + hash11(slot * 1.9) * 0.18;
            float trunk = bolt(side, v, top, slot + float(k) * 50.0);
            float bv = top * 0.55;
            float branch = 0.0;
            if (v < bv && v > bv * 0.25) {
                float sgn = hash11(slot * 5.3) < 0.5 ? -1.0 : 1.0;
                branch = bolt(side - sgn * (bv - v) * 0.45, v, bv, slot * 2.0 + 9.0) * 0.6;
            }
            add += flashCol * (trunk + branch) * strobe * 7.0;
            glowAmount = exp(-abs(side) * 3.0) * exp(-abs(v - top * 0.85) * 4.0);
        }
        add += flashCol * strobe * (glowAmount * 2.5 + 0.12) * (0.35 + dens * 0.65);
    }
    col += add;
    float shaft = fbm3(vec3(d.x * 6.0, d.y * 1.4 + t * 0.7, d.z * 6.0), 3);
    col *= 1.0 - smoothstep(0.5, 0.75, shaft) * smoothstep(0.25, 0.0, d.y) * 0.35;
    col = mix(col, Accent2.rgb * 0.3 * level, exp(-max(d.y, 0.0) * 10.0) * 0.4);
    return col;
}

vec3 themeAurora(vec3 d, float t) {
    vec3 sr = rotZ(d, -Accent1.w * 0.2);
    float up = max(d.y, 0.0);
    vec3 col = mix(vec3(0.006, 0.012, 0.026), vec3(0.0015, 0.003, 0.009), smoothstep(0.0, 0.6, up));
    col += (stars(sr, Params.y, t) + milkyWay(sr, Params.y * 0.8)) * smoothstep(-0.02, 0.1, d.y);
    if (d.y > 0.0) {
        int steps = 10 + int(Time.w + 0.5) * 7;
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 24; i++) {
            if (i >= steps) break;
            float fi = float(i) / float(steps);
            float h = 1.0 + fi * 1.6;
            vec2 q = d.xz * (h / max(d.y, 0.035)) * 0.32;
            float drift = fbm2(q * 0.18 + vec2(t * 0.02, t * 0.013), 3) * 6.0;
            float ridge = 1.0 - abs(sin(q.x * 0.55 + q.y * 0.2 + drift));
            float curtain = pow(ridge, 14.0);
            float rays = 0.55 + 0.45 * vnoise2(vec2(q.x * 3.0 + q.y * 1.2, t * 0.4 + fi * 2.0));
            vec3 tint = mix(Accent1.rgb, Accent2.rgb, pow(fi, 1.4));
            acc += tint * curtain * rays * (1.0 - fi * 0.85);
        }
        float band = smoothstep(0.03, 0.18, d.y) * smoothstep(0.95, 0.45, d.y);
        col += acc * (2.8 / float(steps)) * band;
        col += Accent1.rgb * exp(-up * 5.0) * 0.012;
    }
    return col;
}

float embers(vec3 d, float t) {
    float e = 0.0;
    for (int layer = 0; layer < 2; layer++) {
        float fl = float(layer);
        float s = 36.0 + fl * 34.0;
        vec3 p = d * s + vec3(0.0, -t * (1.2 + fl * 0.9), 0.0);
        p.x += sin(p.y * 0.35 + t + fl) * 0.6;
        vec3 cell = floor(p);
        float h = hash13(cell + fl * 17.0);
        if (h < 0.06) {
            vec3 o = hash33(cell) * 0.6 + 0.2;
            float dist = length(fract(p) - o) / s;
            float radius = max(0.09 / s, PX);
            float flick = 0.5 + 0.5 * sin(t * 9.0 + h * 400.0);
            e += smoothstep(radius, 0.0, dist) * flick;
        }
    }
    return e * 2.2 * (1.0 - smoothstep(0.0, 0.75, d.y));
}

vec3 themeMagma(vec3 d, float t) {
    vec3 lava = Accent1.rgb;
    vec3 deep = Accent2.rgb;
    float up = max(d.y, 0.0);
    float pulse = 0.8 + 0.2 * sin(t * 0.8) * sin(t * 0.37 + 1.3);
    vec3 col = mix(deep * 0.3, vec3(0.012, 0.005, 0.004), smoothstep(0.0, 0.6, up));
    float horizon = exp(-abs(d.y) * 7.0);
    col += lava * horizon * 1.4 * pulse * (0.65 + 0.7 * fbm3(vec3(d.xz * 3.0, t * 0.1), 3));

    vec3 L = LightDir.xyz;
    float r = length(d - L);
    col += mix(lava, vec3(1.0, 0.82, 0.55), 0.5) * (smoothstep(0.032, 0.027, r) * 2.5 + exp(-r * 16.0) * 0.7);

    if (d.y > -0.03) {
        vec2 p = d.xz / (up + 0.18) * 0.8;
        vec2 w = vec2(fbm2(p * 0.7 + t * 0.03, 3), fbm2(p * 0.7 - t * 0.025 + 3.1, 3));
        float n = fbm2(p + w * 2.0 + vec2(t * 0.05, 0.0), OCT);
        float smoke = smoothstep(0.25, 0.75, n);
        float under = exp(-up * 4.0);
        vec3 lit = lava * (0.22 + 1.3 * under) * pulse;
        vec3 smokeCol = mix(vec3(0.03, 0.012, 0.009), lit, (1.0 - smoke) * 0.55 + under * 0.35);
        col = mix(col, smokeCol, smoke * 0.93);
        float veins = pow(1.0 - abs(fbm2(p * 2.4 + w + t * 0.04, 4) * 2.0 - 1.0), 14.0);
        col += lava * veins * 1.1 * (0.3 + under) * smoke;
    }
    col += embers(d, t) * mix(lava, vec3(1.0, 0.8, 0.4), 0.4);
    return col;
}

vec4 diskColor(vec3 p, float r, vec3 dir, float t) {
    float omega = 1.0 / pow(r, 1.5);
    vec2 q = rot2(p.xz, -t * omega * 2.5);
    float n = fbm2(q * 1.3 + vec2(r * 0.7), 4);
    float streaks = fbm2(vec2(r * 5.0, 1.0) + q * 0.25, 3);
    float temp = pow(2.6 / r, 0.9);
    vec3 c = mix(Accent1.rgb * vec3(1.0, 0.55, 0.3), mix(Accent1.rgb, vec3(1.0, 0.96, 0.92), 0.6), temp);
    vec3 vel = normalize(vec3(-p.z, 0.0, p.x)) * sqrt(0.5 / r);
    float beta = length(vel);
    float cosT = dot(vel / beta, -normalize(dir));
    float g = 1.0 / (sqrt(1.0 - beta * beta) * (1.0 - beta * cosT));
    c *= g * g * g;
    c = mix(c, c * vec3(0.8, 0.92, 1.25), clamp(g - 1.0, 0.0, 1.0));
    float edge = smoothstep(2.6, 3.3, r) * smoothstep(14.0, 8.5, r);
    float a = clamp(edge * (0.35 + 0.65 * n) * (0.6 + 0.4 * streaks), 0.0, 1.0);
    return vec4(c * (1.2 + 3.0 * temp) * (0.5 + n), a);
}

vec3 themeBlackHole(vec3 d, float t) {
    vec3 f = normalize(LightDir.xyz);
    vec3 r = normalize(cross(vec3(0.0, 1.0, 0.0), f));
    vec3 u = cross(f, r);
    float cosA = dot(d, f);
    const float D = 40.0;
    if (cosA < 0.62) {
        float ang = acos(clamp(cosA, -1.0, 1.0));
        float b = D * tan(min(ang, 1.45));
        float bend = 2.0 / max(b, 1.0);
        vec3 perp = f - d * cosA;
        float pl = length(perp);
        vec3 bent = pl > 1.0e-4 ? normalize(d * cos(bend) + perp / pl * sin(bend)) : d;
        return spaceBackground(bent, t);
    }

    vec3 dl = normalize(vec3(dot(d, r), dot(d, u), cosA));
    const float TILT = 0.18;
    float ct = cos(TILT);
    float st = sin(TILT);
    vec3 pos = vec3(0.0, D * st, -D * ct);
    vec3 dir = vec3(dl.x, ct * dl.y - st * dl.z, st * dl.y + ct * dl.z);
    vec3 hv = cross(pos, dir);
    float h2 = dot(hv, hv);

    vec3 acc = vec3(0.0);
    float alpha = 0.0;
    int maxSteps = 70 + int(Time.w + 0.5) * 35;
    for (int i = 0; i < 140; i++) {
        if (i >= maxSteps) break;
        float rr = length(pos);
        if (rr < 1.0) {
            alpha = 1.0;
            break;
        }
        float dt = clamp(0.07 * rr, 0.03, 2.5);
        vec3 prev = pos;
        dir += -1.5 * h2 * pos / pow(rr, 5.0) * dt;
        pos += dir * dt;
        if (prev.y * pos.y < 0.0) {
            float k = prev.y / (prev.y - pos.y);
            vec3 hit = mix(prev, pos, k);
            float hr = length(hit.xz);
            if (hr > 2.6 && hr < 14.0) {
                vec4 dc = diskColor(hit, hr, dir, t);
                acc += dc.rgb * dc.a * (1.0 - alpha);
                alpha += dc.a * (1.0 - alpha);
                if (alpha > 0.985) break;
            }
        }
        if (rr > D * 1.25 && dot(pos, dir) > 0.0) break;
    }
    vec3 o = normalize(dir);
    vec3 back = vec3(o.x, ct * o.y + st * o.z, -st * o.y + ct * o.z);
    vec3 world = normalize(back.x * r + back.y * u + back.z * f);
    return acc + spaceBackground(world, t) * (1.0 - alpha);
}

vec3 themeNebula(vec3 d, float t) {
    vec3 col = vec3(0.003, 0.002, 0.008);
    vec3 p = d * 2.2 + vec3(0.0, 0.0, t * 0.01);
    vec3 w = vec3(fbm3(p + 1.7, 3), fbm3(p + 9.2, 3), fbm3(p + 4.4, 3));
    float gas = fbm3(p + w * 1.8, OCT);
    float gas2 = fbm3(p * 1.9 - w + 5.0, OCT);
    float dust = smoothstep(0.45, 0.75, fbm3(p * 3.1 + w * 0.7 + 2.0, max(OCT - 1, 3)));
    vec3 emission = Accent1.rgb * pow(gas, 3.0) * 3.2 + Accent2.rgb * pow(gas2, 3.5) * 2.6;
    emission += vec3(1.0, 0.86, 0.72) * pow(gas * gas2, 4.0) * 6.0;
    col += emission * (1.0 - dust * 0.85);
    col += stars(d, Params.y * 1.2, t) * (1.0 - dust * 0.7);

    vec3 L = LightDir.xyz;
    vec3 dd = d - L;
    float r = length(dd);
    col += vec3(0.85, 0.9, 1.0) * (exp(-r / max(PX * 1.2, 0.006)) * 7.0 + exp(-r * 20.0) * 0.45);
    vec3 lr = normalize(cross(vec3(0.0, 1.0, 0.0), L));
    vec3 lu = cross(L, lr);
    vec2 q = vec2(dot(dd, lr), dot(dd, lu));
    float wSpike = max(PX * 0.8, 0.0015);
    float spikes = exp(-abs(q.x) / wSpike) * exp(-abs(q.y) * 16.0) + exp(-abs(q.y) / wSpike) * exp(-abs(q.x) * 16.0);
    col += vec3(0.8, 0.86, 1.0) * spikes * 1.4;
    return col;
}

vec3 themeEclipse(vec3 d, float t) {
    vec3 L = LightDir.xyz;
    float up = max(d.y, 0.0);
    vec3 col = mix(vec3(0.022, 0.026, 0.065), vec3(0.004, 0.005, 0.015), smoothstep(0.0, 0.7, up));
    col += Accent2.rgb * exp(-abs(d.y) * 10.0) * 0.55 + Accent1.rgb * exp(-abs(d.y) * 32.0) * 0.35;
    col += stars(d, Params.y * 0.5, t) * smoothstep(0.05, 0.3, up);

    vec3 dd = d - L;
    float r = length(dd);
    const float MOON = 0.034;
    vec3 lr = normalize(cross(vec3(0.0, 1.0, 0.0), L));
    vec3 lu = cross(L, lr);
    vec2 q = vec2(dot(dd, lr), dot(dd, lu));
    vec2 dirQ = q / max(r, 1.0e-5);
    float streak = fbm3(vec3(dirQ * 5.0, r * 6.0 - t * 0.05), 4);
    float outside = max(r - MOON, 0.0);
    float corona = (exp(-outside * 32.0) * (0.45 + 1.3 * streak) + exp(-outside * 8.0) * 0.22 * streak);
    col += Accent1.rgb * corona * 2.4;
    float ringW = max(PX * 0.8, 0.0012);
    float prom = smoothstep(0.55, 0.8, fbm3(vec3(dirQ * 9.0, t * 0.15), 3));
    col += vec3(1.0, 0.25, 0.35) * (exp(-abs(r - MOON) / ringW) * 1.4 + exp(-abs(r - MOON - 0.003) / ringW) * prom * 2.2);
    col *= smoothstep(MOON - 0.0015, MOON + 0.0012, r);

    vec2 bead = vec2(cos(0.7), sin(0.7)) * MOON;
    float bd = length(q - bead);
    float beadPulse = 0.5 + 0.5 * sin(t * 0.25);
    col += vec3(1.0, 0.97, 0.9) * (exp(-bd / max(PX, 0.002)) * 6.0 + exp(-bd * 40.0) * 0.4) * beadPulse;
    return col;
}

vec2 voronoi(vec3 p, out vec3 cellId) {
    vec3 b = floor(p);
    vec3 f = fract(p);
    float d1 = 8.0;
    float d2 = 8.0;
    cellId = b;
    for (int k = -1; k <= 1; k++) {
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                vec3 g = vec3(float(i), float(j), float(k));
                vec3 rr = g + hash33(b + g) - f;
                float dd = dot(rr, rr);
                if (dd < d1) {
                    d2 = d1;
                    d1 = dd;
                    cellId = b + g;
                } else if (dd < d2) {
                    d2 = dd;
                }
            }
        }
    }
    d1 = sqrt(d1);
    return vec2(d1, sqrt(d2) - d1);
}

vec3 glassVoid(vec3 d, float t) {
    float n = fbm3(d * 2.4 + vec3(0.0, t * 0.02, 0.0), OCT);
    vec3 col = mix(Accent2.rgb * 0.25, Accent1.rgb * 0.32, pow(n, 2.4));
    col += stars(d, Params.y, t) * 0.8;
    return col;
}

vec3 themeGlass(vec3 d, float t) {
    const float SCALE = 5.0;
    vec3 cid;
    vec2 v = voronoi(d * SCALE, cid);
    float edge = v.y;
    float h = hash13(cid);
    vec3 tiltN = normalize(hash33(cid + 3.7) - 0.5);
    float wob = sin(t * (0.3 + h * 0.5) + h * 20.0);
    vec3 bent = normalize(d + tiltN * (0.035 + 0.02 * wob));
    vec3 col = glassVoid(bent, t);
    col *= mix(vec3(1.0), Accent1.rgb * 1.4 + 0.15, 0.22 + 0.2 * h);

    float missing = step(h, 0.09);
    col = mix(col, Accent1.rgb * 0.5 * (0.5 + 0.5 * fbm3(d * 8.0 + t * 0.1, 3)), missing * 0.85);
    float sheen = pow(max(0.0, sin(dot(d, tiltN) * 14.0 - t * 0.6 + h * 6.0)), 18.0);
    col += vec3(0.9, 0.82, 1.0) * sheen * 0.22 * (1.0 - missing);

    vec3 L = LightDir.xyz;
    float px = PX * SCALE;
    float core = smoothstep(0.014 + px, 0.0, edge);
    float bloom = exp(-edge * 16.0);
    float fromImpact = acos(clamp(dot(d, L), -1.0, 1.0));
    float pulse = 0.6 + 0.4 * sin(t * 1.6 - fromImpact * 6.0);
    col += Accent1.rgb * (bloom * 0.8 + core * 2.6) * pulse;
    col += vec3(1.0, 0.9, 1.0) * core * 1.1 * pulse;
    col += vec3(0.25, -0.05, 0.35) * exp(-edge * 40.0) * 0.6;

    vec3 lr = normalize(cross(vec3(0.0, 0.0, 1.0), L));
    vec3 lu = cross(L, lr);
    float facing = max(dot(d, L), 0.05);
    vec2 q = vec2(dot(d, lr), dot(d, lu)) / facing;
    float rq = length(q);
    float aq = atan(q.y, q.x);
    float s = aq / TAU * 11.0 + vnoise2(vec2(rq * 4.0, 0.0)) * 0.6;
    float spokeDist = abs(fract(s) - 0.5) * TAU / 11.0 * rq;
    float lineW = PX / facing;
    float spokes = smoothstep(0.004 + lineW, 0.0, spokeDist) * smoothstep(1.3, 0.05, rq);
    float rr = rq / 0.13 + vnoise2(vec2(s * 2.0, 3.0)) * 0.3;
    float ringDist = abs(fract(rr) - 0.5) * 0.13;
    float segment = step(0.45, hash12(vec2(floor(rr), floor(s))));
    float rings = smoothstep(0.003 + lineW, 0.0, ringDist) * smoothstep(0.95, 0.1, rq) * segment;
    col += (Accent1.rgb * 1.6 + 0.3) * (spokes + rings) * pulse;
    col += Accent1.rgb * exp(-rq * 6.0) * 0.6 + vec3(1.0, 0.9, 1.0) * exp(-rq * 45.0) * 1.8;
    return col;
}

vec3 themeCyber(vec3 d, float t) {
    float up = d.y;
    vec3 col = mix(Accent2.rgb * 0.22, vec3(0.008, 0.004, 0.024), smoothstep(-0.05, 0.6, up));
    col += Accent2.rgb * exp(-abs(up) * 12.0) * 0.75;
    float az = atan(d.z, d.x) / TAU;
    float el = asin(clamp(d.y, -1.0, 1.0));
    float merid = abs(fract(az * 48.0) - 0.5) / 48.0 * TAU * cos(el);
    float par = abs(fract(el / 0.087 + t * 0.15) - 0.5) * 0.087;
    float grid = smoothstep(PX * 1.5, 0.0, merid) + smoothstep(PX * 1.5, 0.0, par);
    float gridGlow = exp(-merid * 260.0) + exp(-par * 260.0);
    float dome = smoothstep(0.0, 0.08, up) * (0.35 + 0.65 * smoothstep(0.95, 0.2, up));
    col += Accent1.rgb * (grid * 0.85 + gridGlow * 0.22) * dome;
    float sweep = fract(az - t * 0.05);
    col += Accent1.rgb * exp(-sweep * 40.0) * exp(-max(up, 0.0) * 3.0) * 0.55;
    float sweep2 = fract(-az - t * 0.031 + 0.4);
    col += Accent2.rgb * exp(-sweep2 * 60.0) * exp(-max(up, 0.0) * 4.0) * 0.4;

    vec3 L = LightDir.xyz;
    float r = length(d - L);
    const float SUN = 0.16;
    float rel = clamp((L.y - d.y) / SUN, 0.0, 1.0);
    float gap = step(fract((d.y - L.y) * 55.0 + t * 0.4), rel * 0.55);
    float sun = smoothstep(SUN, SUN - 0.004, r) * (1.0 - gap);
    vec3 sunCol = mix(Accent2.rgb, vec3(1.0, 0.85, 0.4), smoothstep(-SUN, SUN, d.y - L.y));
    col = mix(col, sunCol * 2.2, sun);
    col += sunCol * exp(-r * 6.0) * 0.35;
    return col;
}

vec3 hexGrid(vec2 p) {
    const vec2 s = vec2(1.0, 1.7320508);
    vec2 a = mod(p, s) - s * 0.5;
    vec2 b = mod(p - s * 0.5, s) - s * 0.5;
    vec2 g = dot(a, a) < dot(b, b) ? a : b;
    vec2 ag = abs(g);
    float edge = 0.5 - max(dot(ag, normalize(s)), ag.x);
    return vec3(edge, p - g);
}

vec3 themeHex(vec3 d, float t) {
    vec3 col = vec3(0.003, 0.006, 0.016) + stars(d, Params.y, t) * 0.7;
    col += Accent2.rgb * pow(fbm3(d * 2.0 + 3.0, 3), 3.0) * 0.12;
    if (d.y > 0.0) {
        const float SCALE = 6.0;
        vec2 p = d.xz / (d.y + 0.25) * SCALE;
        vec3 hx = hexGrid(p);
        float px = planePx(d, 0.25, SCALE);
        float line = smoothstep(0.05 + px, 0.0, hx.x);
        float glow = exp(-hx.x * 14.0);
        float h = hash12(hx.yz);
        float flicker = smoothstep(0.93, 1.0, sin(t * (0.5 + h * 2.0) + h * 50.0));
        float impact = 0.0;
        for (int k = 0; k < 3; k++) {
            float fk = float(k);
            float period = 4.0 + fk * 1.7;
            float tt = t + fk * 1.3;
            float slot = floor(tt / period);
            float local = tt - slot * period;
            vec2 c = (hash22(vec2(slot, fk)) - 0.5) * 30.0;
            float dist = length(p - c);
            impact += exp(-abs(dist - local * 9.0) * 2.0) * exp(-local * 1.2) + exp(-dist * 1.5) * exp(-local * 4.0) * 3.0;
        }
        float fade = smoothstep(0.0, 0.15, d.y);
        vec3 shield = Accent1.rgb * (line * 0.9 + glow * 0.28) + Accent2.rgb * 0.05 + Accent1.rgb * flicker * 0.45;
        shield *= 1.0 + impact * 2.0;
        col = col * (1.0 - 0.15 * fade) + shield * fade;
    }
    return col;
}

float glyph(vec2 uv, float seed) {
    vec2 g = floor(uv * vec2(5.0, 7.0));
    if (g.x < 0.0 || g.y < 0.0 || g.x > 4.0 || g.y > 6.0) return 0.0;
    return step(0.5, hash12(g + seed * 13.0));
}

vec3 themeData(vec3 d, float t) {
    vec3 col = vec3(0.0, 0.006, 0.004);
    float az = atan(d.z, d.x) / TAU + 0.5;
    float el = asin(clamp(d.y, -1.0, 1.0));
    const float COLS = 180.0;
    float colId = mod(floor(az * COLS), COLS);
    float ch = hash11(colId * 3.7 + 1.0);
    float speed = 3.0 + ch * 6.0;
    const float ROW = 0.022;
    float y = el / ROW + t * speed;
    float row = floor(y);
    vec2 cuv = vec2(fract(az * COLS), fract(y));
    float streamLen = 12.0 + ch * 25.0;
    float cycle = streamLen * 2.2;
    float phase = mod(row + floor(ch * 200.0), cycle);
    float level = phase < streamLen ? pow(1.0 - phase / streamLen, 2.0) : 0.0;
    float seed = hash12(vec2(colId, row)) + floor(t * (2.0 + ch * 4.0)) * 0.13;
    float g = glyph(cuv * vec2(1.25, 1.15) - vec2(0.12, 0.07), seed);
    float vis = smoothstep(-0.05, 0.08, d.y) * smoothstep(1.3, 0.95, el);
    col += mix(Accent1.rgb, Accent2.rgb, ch) * level * g * 1.6 * vis;
    col += vec3(0.85, 1.0, 0.92) * g * step(phase, 0.99) * 2.2 * vis;
    col += Accent1.rgb * level * 0.07 * vis;
    return col;
}

float segDist(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

vec3 themeCircuit(vec3 d, float t) {
    vec3 col = vec3(0.003, 0.011, 0.012) + stars(d, Params.y * 0.4, t) * 0.4;
    if (d.y > 0.0) {
        const float SCALE = 7.0;
        vec2 p = d.xz / (d.y + 0.2) * SCALE;
        float px = planePx(d, 0.2, SCALE);
        vec2 cell = floor(p);
        vec2 f = fract(p) - 0.5;
        float trace = 1.0e3;
        float pulse = 0.0;
        int links = 0;
        for (int k = 0; k < 4; k++) {
            vec2 e = k == 0 ? vec2(0.5, 0.0) : k == 1 ? vec2(0.0, 0.5) : k == 2 ? vec2(-0.5, 0.0) : vec2(0.0, -0.5);
            vec2 edgeKey = cell + e + 0.5;
            if (hash12(edgeKey * 1.37) > 0.47) continue;
            links++;
            float dk = segDist(f, vec2(0.0), e);
            trace = min(trace, dk);
            bool horizontal = (k == 0 || k == 2);
            float coord = horizontal ? p.x : p.y;
            float lane = horizontal ? cell.y : cell.x;
            float dirSign = hash12(vec2(lane, horizontal ? 1.0 : 2.0)) < 0.5 ? -1.0 : 1.0;
            float ph = fract(coord * 0.12 * dirSign - t * 0.35 + hash11(lane * 1.7));
            pulse = max(pulse, exp(-dk * 28.0) * pow(ph, 24.0));
        }
        float line = smoothstep(0.055 + px, 0.03, trace);
        float glow = exp(-trace * 9.0) * float(links > 0);
        float rc = length(f);
        float pad = (links == 1 || links >= 3) ? smoothstep(0.17 + px, 0.13, rc) * (1.0 - smoothstep(0.09, 0.06, rc) * 0.7) : 0.0;
        float fade = smoothstep(0.0, 0.15, d.y);
        col += (Accent1.rgb * (line * 0.38 + glow * 0.1) + Accent2.rgb * pad * 0.75 + mix(Accent1.rgb, vec3(1.0), 0.5) * pulse * 2.2) * fade;
    }
    return col;
}

void main() {
    vec3 d = normalize(worldRay);
    PX = max(length(fwidth(d)), 1.0e-4);

    vec2 o = vec2(Screen.y, Screen.z) * 1.5;
    float sky = max(max(texture(DepthSampler, texCoord + o).r, texture(DepthSampler, texCoord - o).r),
                    max(texture(DepthSampler, texCoord + vec2(o.x, -o.y)).r, texture(DepthSampler, texCoord + vec2(-o.x, o.y)).r));
    sky = max(sky, texture(DepthSampler, texCoord).r);
    if (sky < 1.0) {
        fragColor = vec4(0.0);
        return;
    }

    OCT = 3 + int(Time.w * 1.5 + 0.5);
    float t = Time.x;
    int theme = int(Time.z + 0.5);
    vec3 col;
    if (theme == 0) col = themeClear(d, t, 1.0, Params.x * 0.35);
    else if (theme == 1) col = themeClear(d, t, 2.6, 0.75);
    else if (theme == 2) col = themeOvercast(d, t);
    else if (theme == 3) col = themeStorm(d, t);
    else if (theme == 4) col = themeAurora(d, t);
    else if (theme == 5) col = themeMagma(d, t);
    else if (theme == 6) col = themeBlackHole(d, t);
    else if (theme == 7) col = themeNebula(d, t);
    else if (theme == 8) col = themeEclipse(d, t);
    else if (theme == 9) col = themeGlass(d, t);
    else if (theme == 10) col = themeCyber(d, t);
    else if (theme == 11) col = themeHex(d, t);
    else if (theme == 12) col = themeData(d, t);
    else col = themeCircuit(d, t);

    col *= Accent2.w;
    col += vec3(0.55, 0.62, 0.85) * Params.z * 0.35;
    col = pow(aces(max(col, 0.0)), vec3(1.0 / 2.2));
    col = mix(col, Horizon.rgb * 0.7, smoothstep(-0.01, -0.2, d.y));
    col += (hash12(gl_FragCoord.xy + fract(Time.y) * 91.0) - 0.5) / 255.0;
    fragColor = vec4(col, 1.0);
}
