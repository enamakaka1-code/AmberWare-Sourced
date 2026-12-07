#version 150

uniform sampler2D DepthTex;
uniform sampler2D MinecraftTex;
uniform sampler2D BlurTex;

layout(std140) uniform FogData {
    vec4 uParamsA;
    vec4 uParamsB;
    vec4 uColor1;
    vec4 uColor2;
    vec4 uColor3;
    vec4 uColor4;
    vec4 uParamsC;
    vec4 uParamsD;
};

in vec2 texCoord;
out vec4 fragColor;

#define NOISE (0.5 / 255.0)

float linearDepth(vec2 coord, float near, float far) {
    return 2.0 * near * far / (far + near - (2.0 * texture(DepthTex, coord).x - 1.0) * (far - near)) / far;
}

vec3 gradient(vec2 coords) {
    vec3 color = mix(mix(uColor1.rgb, uColor2.rgb, coords.y), mix(uColor3.rgb, uColor4.rgb, coords.y), coords.x);
    color += mix(NOISE, -NOISE, fract(sin(dot(coords.xy, vec2(12.9898, 78.233))) * 43758.5453));
    return color;
}

float blurAmount(float depth) {
    float mode = uParamsB.w;
    float fadeWidth = max(0.001, uParamsB.y);
    if (mode < 0.5) {
        return smoothstep(uParamsA.z, uParamsA.z + fadeWidth, depth);
    }
    if (mode < 1.5) {
        float focus = uParamsC.x > 0.5 ? linearDepth(vec2(0.5), uParamsA.x, uParamsA.y) : uParamsC.y;
        float range = max(0.0005, uParamsC.z);
        return smoothstep(range, range + fadeWidth, abs(depth - focus));
    }
    float band = max(0.02, uParamsD.x);
    float d = abs(texCoord.y - uParamsC.w);
    return smoothstep(band * 0.5, band * 0.5 + max(0.02, fadeWidth), d);
}

void main() {
    float depth = linearDepth(texCoord, uParamsA.x, uParamsA.y);
    float amount = blurAmount(depth) * clamp(uParamsB.z, 0.0, 1.0);

    vec3 scene = texture(MinecraftTex, texCoord).rgb;
    vec3 blurred = texture(BlurTex, texCoord).rgb;
    float look = uParamsB.x;

    if (look > 0.5 && look < 1.5) {
        blurred = mix(gradient(texCoord), blurred, uParamsA.w);
    } else if (look > 1.5 && look < 2.5) {
        float lum = dot(blurred, vec3(0.2126, 0.7152, 0.0722));
        vec3 frost = mix(vec3(lum), vec3(0.78, 0.9, 1.0) * (lum * 0.6 + 0.45), uParamsD.y);
        float sparkle = step(0.997, fract(sin(dot(floor(gl_FragCoord.xy * 0.5), vec2(12.9898, 78.233)) + uParamsD.w * 0.1) * 43758.5453));
        blurred = frost + sparkle * 0.35 * uParamsD.y;
    } else if (look > 2.5) {
        float lum = dot(blurred, vec3(0.2126, 0.7152, 0.0722));
        blurred = blurred + blurred * smoothstep(0.35, 1.0, lum) * uParamsD.z * 1.6;
        scene = mix(scene, scene + blurred * 0.25 * uParamsD.z, amount);
    }

    fragColor = vec4(mix(scene, blurred, amount), 1.0);
}
