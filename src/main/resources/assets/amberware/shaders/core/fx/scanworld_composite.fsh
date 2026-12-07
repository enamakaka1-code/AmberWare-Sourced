#version 330

uniform sampler2D DepthSampler;

layout(std140) uniform ScanData {
    mat4 invViewMat;
    vec4 cameraPos;
    vec4 centerRadius;
    vec4 innerColor;
    vec4 edgeColor;
    vec4 lineColor;
    vec4 screenData;
    vec4 styleData;
    vec4 shapeData;
};

in vec2 texCoord;
flat in mat4 InvProj;
out vec4 fragColor;

vec3 worldPosFromDepth(float depth) {
    vec4 viewPos = InvProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    viewPos /= max(viewPos.w, 0.0001);
    return cameraPos.xyz + (invViewMat * vec4(viewPos.xyz, 1.0)).xyz;
}

float cubeGrid(vec3 p, float size) {
    vec3 g = abs(fract(p / size) - 0.5);
    return 0.5 - max(g.x, max(g.y, g.z));
}

float hexEdge(vec2 p, float size) {
    p /= size;
    const vec2 s = vec2(1.0, 1.7320508);
    vec2 a = mod(p, s) - s * 0.5;
    vec2 b = mod(p + s * 0.5, s) - s * 0.5;
    vec2 h = dot(a, a) < dot(b, b) ? a : b;
    h = abs(h);
    float d = max(dot(h, normalize(s)), h.x);
    return 0.5 - d;
}

float thinLine(float x, float w) {
    float f = abs(fract(x) - 0.5);
    return smoothstep(w, 0.0, 0.5 - f);
}

void main() {
    float depth = texture(DepthSampler, texCoord).r;
    if (depth >= 1.0) {
        fragColor = vec4(0.0);
        return;
    }

    vec3 worldPos = worldPosFromDepth(depth);
    float radius = centerRadius.w;
    float bandWidth = max(screenData.z, 0.001);
    float dist = shapeData.x > 0.5
            ? distance(worldPos.xz, centerRadius.xz)
            : distance(worldPos, centerRadius.xyz);

    if (dist >= radius || dist <= radius - bandWidth) {
        fragColor = vec4(0.0);
        return;
    }

    float band = 1.0 - (radius - dist) / bandWidth;
    float style = styleData.y;
    float spacing = max(shapeData.y, 0.1);
    vec4 color = mix(innerColor, edgeColor, pow(band, styleData.w));

    if (style < 0.5) {
        color += (sin(gl_FragCoord.y + screenData.w * 10.0) * 0.5 + 0.5) * lineColor;
    } else if (style < 1.5) {
        color += lineColor * smoothstep(0.06, 0.0, cubeGrid(worldPos, max(styleData.z, 0.1))) * 2.0;
    } else if (style < 2.5) {
        color = mix(color, edgeColor, smoothstep(0.85, 1.0, band));
    } else if (style < 3.5) {
        float e = hexEdge(worldPos.xz, max(styleData.z, 0.25));
        color *= 0.55;
        color += lineColor * smoothstep(0.07, 0.0, e) * 2.4;
        color += edgeColor * smoothstep(0.92, 1.0, band) * 0.8;
    } else if (style < 4.5) {
        float echo = thinLine((radius - dist) / spacing, 0.09);
        color = innerColor * 0.25 + lineColor * echo * 2.2 * band;
        color += edgeColor * smoothstep(0.93, 1.0, band) * 1.4;
    } else {
        float contour = thinLine(worldPos.y / spacing, 0.07);
        color = innerColor * 0.3 + lineColor * contour * 2.5;
        color += edgeColor * smoothstep(0.9, 1.0, band);
    }

    fragColor = color * band * styleData.x;
}
