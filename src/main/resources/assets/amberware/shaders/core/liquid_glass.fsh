#version 150

layout(std140) uniform GlassData {
    vec4 rect;
    vec4 screen;
    vec4 framebufferSize;
    vec4 radii;
    vec4 color;
    vec4 extra;
};

uniform sampler2D Sampler0;

in vec2 pixelCoord;

out vec4 fragColor;

float roundedBoxSDF(vec2 p, vec2 b, vec4 r) {
    r.xy = (p.x > 0.0) ? r.yz : r.xw;
    r.x = (p.y > 0.0) ? r.y : r.x;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

float shapeSDF(vec2 local) {
    vec2 halfSize = rect.zw * 0.5;
    vec4 r = min(radii, vec4(min(halfSize.x, halfSize.y)));
    return roundedBoxSDF(local - halfSize, halfSize, r);
}

vec2 toUV(vec2 gui) {
    vec2 fb = gui * screen.z;
    return vec2(fb.x / framebufferSize.x, 1.0 - fb.y / framebufferSize.y);
}

float noise(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

vec3 blurAt(vec2 uv, float radius, float turn) {
    if (radius < 0.5) return texture(Sampler0, uv).rgb;
    vec2 texel = 1.0 / framebufferSize.xy;
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 36; i++) {
        float f = float(i);
        float r = sqrt((f + 0.5) / 36.0);
        float a = f * 2.39996323 + turn;
        vec2 offset = vec2(cos(a), sin(a)) * r * radius * texel;
        float w = exp(-r * r * 2.0);
        sum += texture(Sampler0, clamp(uv + offset, vec2(0.001), vec2(0.999))).rgb * w;
        total += w;
    }
    return sum / total;
}

void main() {
    float d = shapeSDF(pixelCoord);
    float aa = max(fwidth(d), 0.5 / screen.z);
    float mask = 1.0 - smoothstep(-aa, aa, d);
    if (mask < 0.004) discard;

    float bevel = clamp(1.0 + d / max(extra.z, 0.001), 0.0, 1.0);
    float bend = bevel * bevel * (3.0 - 2.0 * bevel);

    vec2 e = vec2(0.5, 0.0);
    vec2 n = vec2(shapeSDF(pixelCoord + e.xy) - shapeSDF(pixelCoord - e.xy),
                  shapeSDF(pixelCoord + e.yx) - shapeSDF(pixelCoord - e.yx));
    n = length(n) > 0.0001 ? normalize(n) : vec2(0.0);

    vec2 gui = rect.xy + pixelCoord;
    vec2 pull = -n * bend * framebufferSize.z;
    float turn = noise(gl_FragCoord.xy) * 6.2831853;
    float radius = screen.w;

    vec3 col;
    float fringe = framebufferSize.w;
    if (fringe > 0.001 && bend > 0.02) {
        float k = 0.35 * fringe;
        col.r = blurAt(toUV(gui + pull * (1.0 + k)), radius, turn).r;
        col.g = blurAt(toUV(gui + pull), radius, turn).g;
        col.b = blurAt(toUV(gui + pull * (1.0 - k)), radius, turn).b;
    } else {
        col = blurAt(toUV(gui + pull), radius, turn);
    }

    float gray = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(gray), col, extra.x);
    col = mix(col, color.rgb, color.a);

    vec2 light = normalize(vec2(-0.55, -1.0));
    float facing = max(dot(n, light), 0.0);
    float line = pow(bevel, 9.0);
    float rim = line * (0.3 + 0.7 * facing) + pow(bevel, 3.0) * facing * 0.22 + line * max(dot(n, -light), 0.0) * 0.22;
    col += vec3(rim * extra.y);
    col += (1.0 - pixelCoord.y / max(rect.w, 1.0)) * 0.035 * extra.y;

    col += (noise(gl_FragCoord.xy + 23.0) - 0.5) / 255.0;
    fragColor = vec4(clamp(col, 0.0, 1.0), mask * extra.w);
}
