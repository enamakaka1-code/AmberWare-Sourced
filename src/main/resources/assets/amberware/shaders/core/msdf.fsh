#version 150

in vec2 texCoord;
in vec4 charColor;
in float outlineWidth;
in vec4 outColor;
in float pxRange;
in vec2 atlasSize;

out vec4 fragColor;

uniform sampler2D Sampler0;

float median(float r, float g, float b) {
    return max(min(r, g), min(max(r, g), b));
}

void main() {
    vec3 msd = texture(Sampler0, texCoord).rgb;
    float sigDist = median(msd.r, msd.g, msd.b) - 0.5;

    float pixelDist = length(vec2(dFdx(sigDist), dFdy(sigDist)));
    float afwidth = max(0.70710678 * pixelDist, 0.0001);

    float opacity = smoothstep(-afwidth, afwidth, sigDist);

    if (outlineWidth > 0.0) {
        float outlineOffset = outlineWidth * pixelDist;
        float outlineOpacity = smoothstep(-afwidth, afwidth, sigDist + outlineOffset);

        vec4 fill = vec4(charColor.rgb, charColor.a * opacity);
        vec4 outline = vec4(outColor.rgb, outColor.a * max(0.0, outlineOpacity - opacity));

        fragColor = fill + outline * (1.0 - fill.a);
    } else {
        fragColor = vec4(charColor.rgb, charColor.a * opacity);
    }

    if (fragColor.a < 0.004) {
        discard;
    }
}
