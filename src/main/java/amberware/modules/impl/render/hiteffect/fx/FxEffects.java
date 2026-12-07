package amberware.modules.impl.render.hiteffect.fx;

import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class FxEffects {
    private FxEffects() {
    }

    public interface Palette {
        int rgb(float shift);
    }

    public abstract static class Effect {
        protected final float size;
        protected final Palette palette;

        protected Effect(float size, Palette palette) {
            this.size = size;
            this.palette = palette;
        }

        public abstract float duration();

        public abstract void emit(FxMesh glow, FxMesh solid, float age, float dt);
    }

    static int argb(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    static int mix(int a, int b, float t) {
        float f = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * f);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * f);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * f);
        return (r << 16) | (g << 8) | bl;
    }

    static float ease(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        return 1f - (1f - c) * (1f - c) * (1f - c);
    }

    static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(1f, v);
    }

    static float smoothstep(float a, float b, float x) {
        float t = clamp01((x - a) / (b - a));
        return t * t * (3f - 2f * t);
    }

    static void impactFlash(FxMesh glow, Vector3d at, float age, float size, int rgb, float rotation) {
        float f = (float) Math.exp(-age * 9.0);
        if (f < 0.01f) return;
        glow.billboard(at.x, at.y, at.z, 2.4f * size, 2.4f * size, 0f, argb(rgb, 0.85f * f), FxMesh.GLOW, 0, 0, 0);
        glow.billboard(at.x, at.y, at.z, 0.9f * size, 0.9f * size, 0f, argb(0xFFFFFF, 0.9f * (float) Math.exp(-age * 14.0)),
                FxMesh.GLOW, 0, 0, 0);
        float flare = (float) Math.exp(-age * 11.0);
        glow.billboard(at.x, at.y, at.z, 2.0f * size, 2.0f * size, rotation, argb(mix(rgb, 0xFFFFFF, 0.5f), flare),
                FxMesh.FLARE, 0, 0, 0);
    }

    static final class Spark {
        final Vector3d pos = new Vector3d();
        final Vector3d vel = new Vector3d();
        float life, shift, width;

        void step(float dt, double gravity, double drag, double ground) {
            vel.y -= gravity * dt;
            double k = Math.exp(-drag * dt);
            vel.x *= k;
            vel.z *= k;
            vel.y *= Math.exp(-drag * 0.3 * dt);
            pos.add(vel.x * dt, vel.y * dt, vel.z * dt);
            if (pos.y < ground && vel.y < 0) {
                pos.y = ground;
                vel.y = -vel.y * 0.35;
                vel.x *= 0.55;
                vel.z *= 0.55;
            }
        }

        void draw(FxMesh glow, float age, Palette palette, float stretch, float headGlow) {
            float t = age / life;
            if (t >= 1f) return;
            float alpha = 1f - t * t;
            int colour = mix(0xFFF4E0, palette.rgb(shift), Math.min(1f, t * 1.7f));
            double tx = pos.x - vel.x * stretch, ty = pos.y - vel.y * stretch, tz = pos.z - vel.z * stretch;
            glow.streak(tx, ty, tz, pos.x, pos.y, pos.z, width, argb(colour, alpha), FxMesh.STREAK, 0, 0, 0);
            if (headGlow > 0f) {
                float s = width * 5f;
                glow.billboard(pos.x, pos.y, pos.z, s, s, 0f, argb(colour, alpha * headGlow), FxMesh.GLOW, 0, 0, 0);
            }
        }
    }

    public static final class Slash extends Effect {
        private static final float THETA_START = (float) Math.toRadians(168);
        private static final float THETA_END = (float) Math.toRadians(12);
        private static final float SWEEP = 0.085f;

        private record Cut(Vector3d centre, Vector3f a, Vector3f b, float radius, float delay, float scale, float seed) {
        }

        private final Vector3d hit;
        private final float rotation;
        private final List<Cut> cuts = new ArrayList<>();
        private final List<Spark> sparks = new ArrayList<>();
        private final double ground;

        public Slash(Vector3d hit, double ground, Vector3fc right, Vector3fc up, Vector3fc forward,
                     float size, Palette palette, Random random) {
            super(size, palette);
            this.hit = new Vector3d(hit).sub(forward.x() * 0.35 * size, forward.y() * 0.35 * size, forward.z() * 0.35 * size);
            this.ground = ground;
            float phi = (float) Math.toRadians(-35 + random.nextFloat() * 70) + (random.nextBoolean() ? 0f : (float) Math.PI);
            this.rotation = (float) Math.toDegrees(phi) + 45f;
            float depth = random.nextBoolean() ? 1f : -1f;
            cuts.add(cut(phi, depth, 0f, 1f, right, up, forward, random));
            float cross = (float) Math.toRadians(60 + random.nextFloat() * 30) * (random.nextBoolean() ? 1f : -1f);
            cuts.add(cut(phi + cross, -depth, 0.075f, 0.8f, right, up, forward, random));

            Cut first = cuts.get(0);
            float mid = (THETA_START + THETA_END) * 0.5f;
            Vector3f tangent = new Vector3f(first.a()).mul((float) Math.sin(mid))
                    .sub(new Vector3f(first.b()).mul((float) Math.cos(mid))).normalize();
            for (int i = 0; i < 12; i++) {
                Spark s = new Spark();
                s.pos.set(hit);
                Vector3f dir = new Vector3f(tangent).add((random.nextFloat() - 0.5f) * 0.9f,
                        (random.nextFloat() - 0.3f) * 0.9f, (random.nextFloat() - 0.5f) * 0.9f).normalize();
                double v = (5 + random.nextDouble() * 6) * size;
                s.vel.set(dir.x * v, dir.y * v, dir.z * v);
                s.life = 0.22f + random.nextFloat() * 0.2f;
                s.shift = random.nextFloat();
                s.width = 0.035f * size;
                sparks.add(s);
            }
        }

        private Cut cut(float phi, float depth, float delay, float scale, Vector3fc right, Vector3fc up,
                        Vector3fc forward, Random random) {
            float c = (float) Math.cos(phi), s = (float) Math.sin(phi);
            Vector3f a = new Vector3f(right).mul(c).add(new Vector3f(up).mul(s)).normalize();
            Vector3f b = new Vector3f(right).mul(-s).add(new Vector3f(up).mul(c));
            b.mul(0.88f).add(new Vector3f(forward).mul(0.47f * depth)).normalize();
            float radius = 1.5f * size * scale;
            Vector3d centre = new Vector3d(this.hit).sub(b.x * radius * 0.92, b.y * radius * 0.92, b.z * radius * 0.92);
            return new Cut(centre, a, b, radius, delay, scale, random.nextFloat() * 10f);
        }

        @Override
        public float duration() {
            return 0.55f;
        }

        @Override
        public void emit(FxMesh glow, FxMesh solid, float age, float dt) {
            int colour = palette.rgb(0f);
            impactFlash(glow, hit, age, size, colour, rotation);

            for (Cut cut : cuts) drawCut(glow, solid, cut, age - cut.delay(), colour);

            for (Spark s : sparks) {
                s.step(dt, 14.0, 5.0, ground);
                s.draw(glow, age, palette, 0.035f, 0.4f);
            }
        }

        private void drawCut(FxMesh glow, FxMesh solid, Cut cut, float t, int colour) {
            if (t <= 0f) return;
            float head = ease(t / SWEEP);
            float tail = Math.max(head - 0.75f, smoothstep(0f, 1f, (t - SWEEP * 0.5f) / 0.2f));
            tail = Math.min(tail, head);
            if (head - tail < 0.004f) return;
            float dissolve = clamp01((t - SWEEP) / 0.24f);
            float fade = 1f - smoothstep(0.7f, 1f, t / 0.42f);
            if (fade <= 0f) return;

            int segments = 44;
            float maxWidth = 0.5f * size * cut.scale();
            emitRibbon(solid, cut, head, tail, segments, maxWidth, argb(colour, 0.6f * fade), dissolve);
            emitRibbon(glow, cut, head, tail, segments, maxWidth * 2.1f, argb(colour, 0.22f * fade), dissolve * 0.6f);
            emitRibbon(glow, cut, head, tail, segments, maxWidth, argb(colour, 0.95f * fade), dissolve);
        }

        private void emitRibbon(FxMesh mesh, Cut cut, float head, float tail, int segments, float maxWidth,
                                int argb, float dissolve) {
            double px0 = 0, py0 = 0, pz0 = 0, qx0 = 0, qy0 = 0, qz0 = 0;
            float u0 = 0f;
            for (int i = 0; i <= segments; i++) {
                float u = i / (float) segments;
                float s = tail + (head - tail) * u;
                float theta = THETA_START + (THETA_END - THETA_START) * s;
                float cos = (float) Math.cos(theta), sin = (float) Math.sin(theta);
                double dx = cut.a().x * cos + cut.b().x * sin;
                double dy = cut.a().y * cos + cut.b().y * sin;
                double dz = cut.a().z * cos + cut.b().z * sin;
                float width = maxWidth * (float) Math.pow(Math.sin(Math.PI * Math.min(1.0, u * 0.94 + 0.05)), 0.6);
                double outer = cut.radius(), inner = cut.radius() - width;
                double px = cut.centre().x + dx * outer, py = cut.centre().y + dy * outer, pz = cut.centre().z + dz * outer;
                double qx = cut.centre().x + dx * inner, qy = cut.centre().y + dy * inner, qz = cut.centre().z + dz * inner;
                if (i > 0) {
                    mesh.quadWorld(qx0, qy0, qz0, u0, -1f, px0, py0, pz0, u0, 1f, px, py, pz, u, 1f, qx, qy, qz, u, -1f,
                            argb, FxMesh.RIBBON, dissolve, cut.seed(), 0);
                }
                px0 = px; py0 = py; pz0 = pz;
                qx0 = qx; qy0 = qy; qz0 = qz;
                u0 = u;
            }
        }
    }

    public static final class Sparks extends Effect {
        private final Vector3d hit;
        private final double ground;
        private final List<Spark> sparks = new ArrayList<>();
        private final List<Spark> embers = new ArrayList<>();
        private final float rotation;

        public Sparks(Vector3d hit, double ground, float size, Palette palette, Random random) {
            super(size, palette);
            this.hit = new Vector3d(hit);
            this.ground = ground + 0.03;
            this.rotation = random.nextFloat() * 90f;
            int count = Math.round(26 * Math.max(0.6f, size));
            for (int i = 0; i < count; i++) {
                Spark s = new Spark();
                s.pos.set(hit);
                double yaw = random.nextDouble() * Math.PI * 2;
                double up = 0.1 + random.nextDouble() * 0.95;
                double v = (4.5 + random.nextDouble() * 6.5) * size;
                s.vel.set(Math.cos(yaw) * v * (1 - up * 0.55), up * v, Math.sin(yaw) * v * (1 - up * 0.55));
                s.life = 0.45f + random.nextFloat() * 0.55f;
                s.shift = random.nextFloat();
                s.width = (0.03f + random.nextFloat() * 0.025f) * size;
                sparks.add(s);
            }
            for (int i = 0; i < 9; i++) {
                Spark e = new Spark();
                e.pos.set(hit).add((random.nextDouble() - 0.5) * 0.5 * size, (random.nextDouble() - 0.5) * 0.4 * size,
                        (random.nextDouble() - 0.5) * 0.5 * size);
                e.vel.set((random.nextDouble() - 0.5) * 0.6, 0.4 + random.nextDouble() * 0.6, (random.nextDouble() - 0.5) * 0.6);
                e.life = 0.9f + random.nextFloat() * 0.6f;
                e.shift = random.nextFloat();
                e.width = (0.05f + random.nextFloat() * 0.05f) * size;
                embers.add(e);
            }
        }

        @Override
        public float duration() {
            return 1.5f;
        }

        @Override
        public void emit(FxMesh glow, FxMesh solid, float age, float dt) {
            int colour = palette.rgb(0f);
            impactFlash(glow, hit, age, size * 0.8f, colour, rotation);
            for (Spark s : sparks) {
                s.step(dt, 19.0, 1.4, ground);
                s.draw(glow, age, palette, 0.045f, 0.35f);
            }
            for (Spark e : embers) {
                e.pos.add(e.vel.x * dt, e.vel.y * dt, e.vel.z * dt);
                float t = age / e.life;
                if (t >= 1f) continue;
                float flicker = 0.6f + 0.4f * (float) Math.sin(age * 38f + e.shift * 20f);
                float alpha = (1f - t) * flicker * smoothstep(0f, 0.08f, age);
                int c = mix(0xFFE8C0, palette.rgb(e.shift), 0.6f);
                glow.billboard(e.pos.x, e.pos.y, e.pos.z, e.width * 4f, e.width * 4f, 0f, argb(c, alpha * 0.6f), FxMesh.GLOW, 0, 0, 0);
                glow.billboard(e.pos.x, e.pos.y, e.pos.z, e.width, e.width, 0f, argb(0xFFFFFF, alpha), FxMesh.GLOW, 0, 0, 0);
            }
        }
    }

    public static final class Shockwave extends Effect {
        private final Vector3d hit;
        private final double ground;
        private final List<Spark> debris = new ArrayList<>();

        public Shockwave(Vector3d hit, double ground, float size, Palette palette, Random random) {
            super(size, palette);
            this.hit = new Vector3d(hit);
            this.ground = ground;
            for (int i = 0; i < 18; i++) {
                Spark s = new Spark();
                double yaw = random.nextDouble() * Math.PI * 2;
                s.pos.set(hit.x + Math.cos(yaw) * 0.3, ground + 0.05, hit.z + Math.sin(yaw) * 0.3);
                double v = (3.5 + random.nextDouble() * 4.0) * size;
                s.vel.set(Math.cos(yaw) * v, (1.5 + random.nextDouble() * 3.0) * size, Math.sin(yaw) * v);
                s.life = 0.45f + random.nextFloat() * 0.35f;
                s.shift = random.nextFloat();
                s.width = 0.04f * size;
                debris.add(s);
            }
        }

        @Override
        public float duration() {
            return 0.9f;
        }

        @Override
        public void emit(FxMesh glow, FxMesh solid, float age, float dt) {
            int colour = palette.rgb(0f);
            double y = ground + 0.04;
            ring(glow, age / 0.55f, 3.4f * size, 0.34f, colour, age, 1f, y);
            ring(glow, (age - 0.1f) / 0.6f, 2.3f * size, 0.22f, mix(colour, 0xFFFFFF, 0.3f), age, 0.65f, y + 0.002);

            float f = (float) Math.exp(-age * 6.0);
            glow.ground(hit.x, y + 0.004, hit.z, 1.5f * size, 0f, argb(colour, 0.7f * f), FxMesh.GLOW, 0, 0, 0);
            glow.billboard(hit.x, hit.y, hit.z, 1.8f * size, 1.8f * size, 0f, argb(colour, 0.6f * (float) Math.exp(-age * 10.0)),
                    FxMesh.GLOW, 0, 0, 0);
            for (Spark s : debris) {
                s.step(dt, 16.0, 1.2, ground + 0.03);
                s.draw(glow, age, palette, 0.04f, 0.25f);
            }
        }

        private void ring(FxMesh glow, float t, float maxRadius, float band, int colour, float age, float strength, double y) {
            if (t <= 0f || t >= 1f) return;
            float radius = 0.25f + maxRadius * ease(t);
            float width = band * (1f - t * 0.6f);
            float alpha = (float) Math.pow(1f - t, 1.3) * strength;
            glow.ground(hit.x, y, hit.z, radius, 0f, argb(colour, alpha), FxMesh.RING, width, age, 0);
        }
    }

    public static final class Sparkle extends Effect {
        private record Mote(Vector3d velocity, float life, float shift, float scale, float rotation, float phase) {
        }

        private final Vector3d hit;
        private final List<Mote> motes = new ArrayList<>();

        public Sparkle(Vector3d hit, float size, Palette palette, Random random) {
            super(size, palette);
            this.hit = new Vector3d(hit);
            int count = Math.round(16 * Math.max(0.6f, size));
            for (int i = 0; i < count; i++) {
                double yaw = random.nextDouble() * Math.PI * 2;
                double pitch = Math.toRadians(-25 + random.nextDouble() * 85);
                double v = (2.2 + random.nextDouble() * 3.2) * size;
                Vector3d vel = new Vector3d(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch)).mul(v);
                motes.add(new Mote(vel, 0.7f + random.nextFloat() * 0.5f, random.nextFloat(),
                        0.35f + random.nextFloat() * 0.35f, random.nextBoolean() ? 0f : 45f, random.nextFloat() * 6f));
            }
        }

        @Override
        public float duration() {
            return 1.25f;
        }

        @Override
        public void emit(FxMesh glow, FxMesh solid, float age, float dt) {
            int colour = palette.rgb(0f);
            impactFlash(glow, hit, age, size, colour, 0f);
            for (Mote m : motes) {
                float t = age / m.life();
                if (t >= 1f) continue;
                float drag = 3.4f;
                double travel = (1 - Math.exp(-drag * age)) / drag;
                double x = hit.x + m.velocity().x * travel;
                double y = hit.y + m.velocity().y * travel - 0.9 * age * age;
                double z = hit.z + m.velocity().z * travel;
                float twinkle = 0.7f + 0.3f * (float) Math.sin(age * 26f + m.phase());
                float grow = t < 0.1f ? ease(t / 0.1f) : 1f - (t - 0.1f) * 0.5f;
                float s = m.scale() * size * twinkle * grow;
                float alpha = t < 0.65f ? 1f : 1f - (t - 0.65f) / 0.35f;
                int c = mix(palette.rgb(m.shift()), 0xFFFFFF, 0.25f);
                glow.billboard(x, y, z, s * 1.6f, s * 1.6f, 0f, argb(c, alpha * 0.35f), FxMesh.GLOW, 0, 0, 0);
                glow.billboard(x, y, z, s, s, m.rotation() + age * 40f, argb(c, alpha), FxMesh.FLARE, 0, 0, 0);
            }
        }
    }

    public static final class Lightning extends Effect {
        private final Vector3d hit;
        private final double ground;
        private final List<double[]> strike1;
        private final List<double[]> strike2;

        public Lightning(Vector3d hit, double ground, float size, Palette palette, Random random) {
            super(size, palette);
            this.hit = new Vector3d(hit);
            this.ground = ground;
            Vector3d sky = new Vector3d(hit).add((random.nextDouble() - 0.5) * 4, 18 + random.nextDouble() * 6,
                    (random.nextDouble() - 0.5) * 4);
            Vector3d feet = new Vector3d(hit.x, ground, hit.z);
            strike1 = bolt(sky, feet, random);
            strike2 = bolt(sky, feet, random);
        }

        private static List<double[]> bolt(Vector3d from, Vector3d to, Random random) {
            List<double[]> segments = new ArrayList<>();
            List<Vector3d> main = jag(from, to, 7, 0.32, random);
            for (int i = 1; i < main.size(); i++) segments.add(seg(main.get(i - 1), main.get(i), 1.0));
            for (int f = 0; f < 4; f++) {
                int at = 4 + random.nextInt(Math.max(1, main.size() - 12));
                Vector3d start = main.get(at);
                Vector3d end = new Vector3d(start).add((random.nextDouble() - 0.5) * 7, -(2 + random.nextDouble() * 5),
                        (random.nextDouble() - 0.5) * 7);
                List<Vector3d> fork = jag(start, end, 5, 0.35, random);
                for (int i = 1; i < fork.size(); i++) segments.add(seg(fork.get(i - 1), fork.get(i), 0.45 * (1.0 - i / (double) fork.size())));
            }
            return segments;
        }

        private static List<Vector3d> jag(Vector3d from, Vector3d to, int depth, double roughness, Random random) {
            List<Vector3d> points = new ArrayList<>();
            points.add(new Vector3d(from));
            points.add(new Vector3d(to));
            for (int d = 0; d < depth; d++) {
                List<Vector3d> next = new ArrayList<>();
                for (int i = 0; i < points.size() - 1; i++) {
                    Vector3d a = points.get(i), b = points.get(i + 1);
                    double len = a.distance(b);
                    Vector3d mid = new Vector3d(a).add(b).mul(0.5).add(
                            (random.nextDouble() - 0.5) * len * roughness, (random.nextDouble() - 0.5) * len * roughness * 0.4,
                            (random.nextDouble() - 0.5) * len * roughness);
                    next.add(a);
                    next.add(mid);
                }
                next.add(points.get(points.size() - 1));
                points = next;
            }
            return points;
        }

        private static double[] seg(Vector3d a, Vector3d b, double weight) {
            return new double[]{a.x, a.y, a.z, b.x, b.y, b.z, weight};
        }

        @Override
        public float duration() {
            return 0.55f;
        }

        @Override
        public void emit(FxMesh glow, FxMesh solid, float age, float dt) {
            float intensity;
            if (age < 0.07f) intensity = 1f;
            else if (age < 0.13f) intensity = 0.2f;
            else if (age < 0.21f) intensity = 1f;
            else intensity = Math.max(0f, 1f - (age - 0.21f) / 0.3f);
            if (intensity <= 0f) return;

            int tint = mix(palette.rgb(0f), 0xD8E8FF, 0.55f);
            List<double[]> bolt = age < 0.13f ? strike1 : strike2;
            for (double[] s : bolt) {
                float w = (float) s[6];
                glow.streak(s[0], s[1], s[2], s[3], s[4], s[5], 0.9f * size * w, argb(tint, 0.3f * intensity), FxMesh.BOLT, 0, 0, 0);
                glow.streak(s[0], s[1], s[2], s[3], s[4], s[5], 0.1f * size * Math.max(0.4f, w), argb(0xFFFFFF, intensity),
                        FxMesh.BOLT, 0, 0, 0);
            }
            glow.ground(hit.x, ground + 0.04, hit.z, 3.2f * size, 0f, argb(tint, 0.65f * intensity), FxMesh.GLOW, 0, 0, 0);
            glow.billboard(hit.x, hit.y, hit.z, 3.4f * size, 3.4f * size, 0f, argb(tint, 0.7f * intensity), FxMesh.GLOW, 0, 0, 0);
            glow.billboard(hit.x, hit.y, hit.z, 2.6f * size, 2.6f * size, 0f, argb(0xFFFFFF, 0.8f * intensity), FxMesh.FLARE, 0, 0, 0);
        }
    }

    public static final class Blood extends Effect {
        private static final class Drop {
            final Vector3d pos = new Vector3d();
            final Vector3d vel = new Vector3d();
            float radius;
            int colour;
            boolean landed;
        }

        private record Splat(double x, double y, double z, float radius, float rotation, float seed, int colour, float born) {
        }

        private final Vector3d hit;
        private final double ground;
        private final List<Drop> drops = new ArrayList<>();
        private final List<Splat> splats = new ArrayList<>();
        private final Random random;

        public Blood(Vector3d hit, double ground, float size, Random random) {
            super(size, shift -> 0x7A0710);
            this.hit = new Vector3d(hit);
            this.ground = ground;
            this.random = random;
            int count = Math.round(32 * Math.max(0.6f, size));
            for (int i = 0; i < count; i++) {
                Drop d = new Drop();
                d.pos.set(hit);
                double yaw = random.nextDouble() * Math.PI * 2;
                double v = (1.5 + random.nextDouble() * 4.5) * size;
                d.vel.set(Math.cos(yaw) * v * 0.8, (0.3 + random.nextDouble() * 0.9) * v, Math.sin(yaw) * v * 0.8);
                d.radius = (0.05f + random.nextFloat() * 0.06f) * size;
                d.colour = mix(0x5A040A, 0x9A101A, random.nextFloat());
                drops.add(d);
            }
            splats.add(new Splat(hit.x, ground + 0.012, hit.z, 0.38f * size, random.nextFloat() * 360f,
                    random.nextFloat() * 10f, 0x6A060E, 0.1f));
        }

        @Override
        public float duration() {
            return 5.0f;
        }

        @Override
        public void emit(FxMesh glow, FxMesh solid, float age, float dt) {
            float mist = age / 0.45f;
            if (mist < 1f) {
                float s = (0.4f + 0.7f * ease(mist)) * size;
                solid.billboard(hit.x, hit.y, hit.z, s, s, 0f, argb(0x7A0A12, 0.35f * (1f - mist)), FxMesh.DROP, 0, 0, 0);
            }

            for (Drop d : drops) {
                if (d.landed) continue;
                d.vel.y -= 15.0 * dt;
                d.vel.mul(Math.exp(-0.6 * dt));
                d.pos.add(d.vel.x * dt, d.vel.y * dt, d.vel.z * dt);
                if (d.pos.y <= ground + 0.01) {
                    d.landed = true;
                    splats.add(new Splat(d.pos.x, ground + 0.012 + splats.size() * 0.0004, d.pos.z,
                            d.radius * (1.6f + random.nextFloat() * 1.8f), random.nextFloat() * 360f,
                            random.nextFloat() * 10f, d.colour, age));
                    continue;
                }
                double speed = d.vel.length();
                double stretch = Math.min(0.12, speed * 0.012);
                solid.streak(d.pos.x - d.vel.x / speed * stretch, d.pos.y - d.vel.y / speed * stretch,
                        d.pos.z - d.vel.z / speed * stretch, d.pos.x, d.pos.y, d.pos.z, d.radius * 2f,
                        argb(d.colour, 0.95f), FxMesh.DROP, 0, 0, 0);
            }

            for (Splat s : splats) {
                if (age < s.born()) continue;
                float grow = ease((age - s.born()) / 0.12f);
                float fade = 1f - smoothstep(3.6f, 5.0f, age);
                solid.ground(s.x(), s.y(), s.z(), s.radius() * grow, s.rotation(), argb(s.colour(), 0.9f * fade),
                        FxMesh.SPLAT, 0, s.seed(), 0);
            }
        }
    }
}
