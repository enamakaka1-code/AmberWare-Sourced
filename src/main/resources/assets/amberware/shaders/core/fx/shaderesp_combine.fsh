#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D maskTexture;
uniform sampler2D glowTexture;

layout(std140) uniform EspData {
    vec4 mainColor;
    vec4 friendColor;
    vec4 secondColor;
    vec4 params1;
    vec4 params2;
    vec4 params3;
    vec4 params4;
    vec4 params5;
    vec4 params6;
};

float maxChan(vec3 c) {
    return max(c.r, max(c.g, c.b));
}

bool isFriendTint(vec3 c) {
    return c.g > c.r * 1.5;
}

float edgeDistance(int w, bool inside) {
    vec2 ts = params1.xy;
    float best = 1e6;
    for (int y = -w; y <= w; y++) {
        for (int x = -w; x <= w; x++) {
            vec2 off = vec2(float(x), float(y));
            float m = maxChan(textureLod(maskTexture, texCoord + off * ts, 0.0).rgb);
            bool other = inside ? (m < 0.5) : (m >= 0.5);
            if (other) best = min(best, length(off));
        }
    }
    return best;
}

float fillPattern(float style, float scale, float time, float edge) {
    vec2 px = gl_FragCoord.xy;
    if (style < 2.5) return 1.0;
    if (style < 3.5) {
        float s = fract((px.x + px.y) / (14.0 * scale) - time * 0.6);
        return 0.2 + 0.8 * smoothstep(0.35, 0.5, s) * smoothstep(0.95, 0.8, s);
    }
    if (style < 4.5) {
        vec2 cell = px / (7.0 * scale);
        vec2 local = fract(cell) - 0.5;
        float radius = mix(0.18, 0.48, edge);
        return smoothstep(radius, radius - 0.08, length(local));
    }
    float band = fract(texCoord.y * 1.5 - time * 0.45);
    return 0.25 + 1.6 * exp(-pow((band - 0.5) * 9.0, 2.0));
}

void main() {
    vec3 maskS = texture(maskTexture, texCoord).rgb;
    vec3 glowS = texture(glowTexture, texCoord).rgb;

    float sharp = maxChan(maskS);
    float blur = clamp(maxChan(glowS), 0.0, 1.0);
    bool inside = sharp >= 0.5;

    if (!inside && blur < 0.0015) discard;

    vec3 tint = mainColor.rgb;
    if (params6.x > 0.5) {
        vec3 source = inside ? maskS : glowS;
        tint = source / max(maxChan(source), 0.0001);
    } else if (friendColor.a > 0.5 && isFriendTint(inside ? maskS : glowS)) {
        tint = friendColor.rgb;
    }
    float grey = dot(tint, vec3(0.2126, 0.7152, 0.0722));
    tint = clamp(mix(vec3(grey), tint, params5.z), 0.0, 1.0);

    float pulse = 1.0 + params5.x * sin(params5.y * 6.2831853);
    float style = params6.y;

    float halo = 0.0;
    if (params3.z > 0.5 && !inside) {
        halo = pow(blur, params2.y) * params2.x;
    }

    vec3 fillColor = tint;
    float fill = 0.0;
    if (params3.w > 0.5 && inside && style > 0.5) {
        float edge = clamp(1.0 - blur, 0.0, 1.0);
        fill = (params2.z + pow(edge, 1.5) * params2.w) * fillPattern(style, params6.z, params6.w, edge);
        if (style > 1.5 && style < 2.5) {
            float g = clamp(texCoord.y * 1.4 - 0.2 + sin(params6.w * 0.8) * 0.15, 0.0, 1.0);
            fillColor = mix(tint, secondColor.rgb, g);
        }
    }

    float rim = 0.0;
    int w = int(params1.z + 0.5);
    if (params5.w > 0.5 && w > 0) {
        int side = int(params1.w + 0.5);
        if (side == 2 || (side == 0 && !inside) || (side == 1 && inside)) {
            float d = edgeDistance(w, inside);
            if (d <= float(w)) rim = (1.0 - d / (float(w) + 1.0)) * params3.x;
        }
    }

    vec3 rgb = (tint * halo + fillColor * fill) * pulse;
    rgb += mix(tint, vec3(1.0), clamp(params3.y, 0.0, 1.0)) * rim * pulse;

    if (params4.y > 0.5) {
        float sweep = 1.0 - smoothstep(0.0, params4.z, abs(texCoord.y - params4.x));
        rgb += vec3(sweep * params4.w * max(halo + fill, rim));
    }

    rgb *= mainColor.a;
    if (maxChan(rgb) < 0.002) discard;
    fragColor = vec4(rgb, 1.0);
}
