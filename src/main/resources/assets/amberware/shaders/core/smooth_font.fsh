#version 150

in vec2 texCoord;
in vec4 charColor;

out vec4 fragColor;

uniform sampler2D Sampler0;

void main() {
    vec4 tex = texture(Sampler0, texCoord);
    float alpha = tex.a;

    if (alpha < 0.01) {
        discard;
    }

    fragColor = vec4(charColor.rgb, charColor.a * alpha);
}
