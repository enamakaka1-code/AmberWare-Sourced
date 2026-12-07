#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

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

uniform sampler2D TrampleSampler;

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec4 vColor;
out vec3 vNormal;
out vec3 vRelPos;
out vec3 vWorld;
out float vHeight;
out float vAcross;
out float vGust;
out float vFlat;
flat out float vMaterial;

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

vec3 rotate(vec3 v, vec3 k, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    return v * c + cross(k, v) * s + k * dot(k, v) * (1.0 - c);
}

void discardVertex(float material) {
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    vColor = vec4(0.0);
    vNormal = vec3(0.0, 1.0, 0.0);
    vRelPos = vec3(0.0);
    vWorld = vec3(0.0);
    vHeight = 0.0;
    vAcross = 0.0;
    vGust = 0.0;
    vFlat = 0.0;
    vMaterial = material;
}

void main() {
    float material = floor(Color.a * 255.0 + 0.5);
    vec2 root = vec2(UV1) / 256.0;
    float bend = UV0.x;
    float rank = UV0.y;
    float time = Offset.w;
    float heightAbove = float(UV2.x) / 1024.0;

    vec2 rootRel = root + Offset.xz;
    float dist = length(rootRel);

    float front = Anchor.w * (Field.y + 7.0);
    if (material > 75.0) {
        float keep = mix(1.0, 0.33, smoothstep(Field.x, Field.y * 0.85, dist));
        keep *= 1.0 - smoothstep(Field.y - 4.0, Field.y + 0.5, dist);
        keep *= 1.0 - smoothstep(front - 6.0, front, dist);
        if (rank >= keep) {
            discardVertex(material);
            return;
        }
    } else if (dist > Field.y + 1.5 || dist > front - 6.0 * rank) {
        discardVertex(material);
        return;
    }

    vec2 world = Anchor.xy + root;
    vec3 pos = Position;
    vec3 normal = Normal;
    float gustOut = 0.0;
    float flatOut = 0.0;

    if (bend > 0.0) {
        vec2 windDir = Wind.xy;
        vec2 windSide = vec2(-windDir.y, windDir.x);
        float strength = Wind.z;
        float speed = Wind.w;

        float gust = valueNoise(world * 0.045 - windDir * time * speed * 0.9);
        float wave = sin(dot(world, windDir) * 0.32 - time * speed * 2.1);
        gust = clamp(gust * 1.3 + wave * 0.3 - 0.1, 0.0, 1.5);
        float stiffness = 0.75 + 0.5 * fract(rank * 7.31);
        float sway = sin(time * speed * 1.7 + rank * 6.2831 + dot(world, windDir) * 0.4);
        float flutter = sin(time * speed * 4.3 + rank * 37.0 + world.y * 1.7);
        vec2 windBend = windDir * (0.1 + 0.5 * gust) * (0.85 + 0.25 * sway)
                      + windSide * flutter * 0.07 * (0.4 + gust);
        windBend *= strength / stiffness;
        gustOut = gust * strength;

        vec4 trample = textureLod(TrampleSampler, world / 64.0, 0.0);
        vec2 trampleBend = (trample.rg * 2.0 - 1.0) * 2.0;
        trampleBend *= step(0.02, length(trampleBend));
        flatOut = trample.b;

        vec2 total = windBend + trampleBend;
        float amount = length(total);
        if (amount > 1e-4) {
            vec2 dir = total / amount;
            float angle = min(amount, 1.5) * bend;
            vec3 axis = vec3(dir.y, 0.0, -dir.x);
            vec3 rootPos = vec3(root.x, Position.y - heightAbove, root.y);
            pos = rootPos + rotate(Position - rootPos, axis, angle);
            normal = rotate(Normal, axis, angle);
        }
    }

    vec3 rel = pos + Offset.xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(rel, 1.0);

    vColor = Color;
    vNormal = normal;
    vRelPos = rel;
    vWorld = vec3(Anchor.x + pos.x, Field.z + pos.y, Anchor.y + pos.z);
    vHeight = bend;
    vAcross = float(UV2.y) / 1024.0;
    vGust = gustOut;
    vFlat = flatOut;
    vMaterial = material;
}
