package amberware.modules.impl.render.rain;

import amberware.IMinecraft;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.View;
import amberware.modules.impl.render.reflections.ShelterMap;
import amberware.util.render.fx.FxBuffers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

public final class RainRenderer implements IMinecraft {
    private static final float DROP_WIDTH = 0.0055f;
    private static final float PIXEL_ANGLE = 0.0011f;
    private static final float GRAVITY = 0.045f;
    private static final float SPLASH_RANGE = 16f;
    private static final float SPLASH_DETAIL = 7f;

    private final BufferAllocator allocator = new BufferAllocator(1 << 20);

    public static final class Look {
        public int color = 0xC4D2E0;
        public float opacity = 0.5f, brightness = 1f, length = 1f, radius = 26f, intensity = 0.7f;
        public float sheets = 1f, time;
        public boolean drawSheets = true, drawSplashes = true;
    }

    public void render(MatrixStack stack, RainField field, float pt, Look look, boolean mirror) {
        View view = View.current();
        Matrix4f m = stack.peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        int rgb = shade(look.color, look.brightness);

        VertexConsumer streaks = immediate.getBuffer(AmbientDraw.blended());
        drawDrops(streaks, m, view, field, pt, look, rgb);
        if (!mirror && look.drawSplashes) drawSplashes(streaks, m, view, field, pt, rgb);
        if (!mirror && look.drawSheets && look.sheets > 0.01f) {
            drawSheets(immediate.getBuffer(RainTextures.sheet()), m, view, field, look, rgb);
        }
        immediate.draw();
    }

    private void drawDrops(VertexConsumer b, Matrix4f m, View view, RainField f, float pt, Look look, int rgb) {
        float radius = look.radius;
        float fadeStart = radius * 0.7f;
        for (int i = 0; i < f.count; i++) {
            float vx = f.windX * f.windK[i], vz = f.windZ * f.windK[i], vy = -f.fall[i];
            double hx = f.x[i] + vx * pt, hz = f.z[i] + vz * pt;
            double hy = Math.max(f.y[i] + vy * pt, f.ground[i]);
            if (view.outside(hx, hy, hz, 1.5f)) continue;
            float rx = view.rx(hx), ry = view.ry(hy), rz = view.rz(hz);
            float d2 = rx * rx + ry * ry + rz * rz;
            if (d2 < 0.36f) continue;
            float d = MathHelper.sqrt(d2);

            float len = 1.35f * look.length;
            float tx = rx - vx * len, ty = ry - vy * len, tz = rz - vz * len;

            float w = Math.max(DROP_WIDTH, d * PIXEL_ANGLE);
            float cover = MathHelper.clamp(DROP_WIDTH / w * 1.3f, 0.12f, 1f);
            float near = MathHelper.clamp((d - 0.6f) / 1.8f, 0f, 1f);
            float far = 1f - MathHelper.clamp((d - fadeStart) / (radius - fadeStart), 0f, 1f);
            float a = look.opacity * f.shade[i] * cover * near * near * far;
            if (a <= 0.004f) continue;
            AmbientDraw.ribbon(b, m, tx, ty, tz, rx, ry, rz, w * 0.55f, w,
                    AmbientDraw.alpha(rgb, 0f), AmbientDraw.alpha(rgb, a * 255f));
        }
    }

    private void drawSplashes(VertexConsumer b, Matrix4f m, View view, RainField f, float pt, int rgb) {
        int bright = AmbientDraw.whiten(rgb, 0.35f);
        for (int s = 0; s < f.splashCount; s++) {
            float age = f.sAge[s] + pt;
            float t = Math.min(0.999f, age / f.sLife[s]);
            double px = f.sx[s], py = f.sy[s], pz = f.sz[s];
            if (view.outside(px, py, pz, 1f)) continue;
            float rx = view.rx(px), ry = view.ry(py) + 0.012f, rz = view.rz(pz);
            float d2 = rx * rx + ry * ry + rz * rz;
            if (d2 > SPLASH_RANGE * SPLASH_RANGE) continue;
            boolean near = d2 < SPLASH_DETAIL * SPLASH_DETAIL;
            float fade = 1f - t;

            if (f.sWater[s]) {
                float radius = 0.05f + 0.34f * (float) Math.pow(t, 0.55);
                float a = 0.5f * fade * fade;
                AmbientDraw.ring(b, m, rx, ry, rz, radius, 0.035f + 0.02f * t, near ? 14 : 7,
                        AmbientDraw.alpha(bright, a * 90f), AmbientDraw.alpha(bright, a * 230f));
                if (near && t > 0.3f) {
                    float r2 = radius * 0.55f;
                    AmbientDraw.ring(b, m, rx, ry, rz, r2, 0.025f, 12,
                            AmbientDraw.alpha(bright, a * 50f), AmbientDraw.alpha(bright, a * 140f));
                }
            } else {
                float radius = 0.025f + 0.12f * (float) Math.sqrt(t);
                float a = 0.4f * fade * fade;
                AmbientDraw.ring(b, m, rx, ry, rz, radius, 0.03f, near ? 10 : 6,
                        AmbientDraw.alpha(bright, a * 60f), AmbientDraw.alpha(bright, a * 170f));
            }

            if (!near) continue;
            int droplets = f.sWater[s] ? 2 : 3;
            int seed = f.sSeed[s];
            for (int j = 0; j < droplets; j++) {
                seed = seed * 1103515245 + 12345;
                float ang = ((seed >>> 8) & 0xFFFF) / 65535f * MathHelper.TAU;
                seed = seed * 1103515245 + 12345;
                float out = 0.025f + ((seed >>> 8) & 0xFFFF) / 65535f * 0.045f;
                seed = seed * 1103515245 + 12345;
                float up = 0.06f + ((seed >>> 8) & 0xFFFF) / 65535f * 0.07f;
                float dyy = up * age - 0.5f * GRAVITY * age * age;
                if (dyy < 0f) continue;
                float cx = MathHelper.cos(ang) * out, cz = MathHelper.sin(ang) * out;
                float hx = rx + cx * age, hy = ry + dyy, hz = rz + cz * age;
                float vy = up - GRAVITY * age;
                float k = 0.7f;
                AmbientDraw.ribbon(b, m, hx - cx * k, hy - vy * k, hz - cz * k, hx, hy, hz, 0.003f, 0.006f,
                        AmbientDraw.alpha(bright, 0f), AmbientDraw.alpha(bright, 170f * fade));
            }
        }
    }

    private void drawSheets(VertexConsumer b, Matrix4f m, View view, RainField f, Look look, int rgb) {
        ShelterMap shelter = ShelterMap.get();
        double camX = view.cam.x, camY = view.cam.y, camZ = view.cam.z;
        float scroll = -(look.time % 1000f) * 9.5f / 16f;
        float[] radii = {look.radius * 1.05f, look.radius * 1.55f, look.radius * 2.3f};
        float[] strength = {0.2f, 0.28f, 0.36f};
        int segments = 28;
        float top = (float) (camY + 40.0);
        float leanX = f.windX * 26f, leanZ = f.windZ * 26f;
        for (int k = 0; k < radii.length; k++) {
            float radius = radii[k];
            float alpha = strength[k] * look.sheets * look.intensity * look.opacity * 2f;
            int bottomColor = AmbientDraw.alpha(rgb, Math.min(255f, alpha * 255f));
            int topColor = AmbientDraw.alpha(rgb, 0f);
            float offset = k * 0.37f;
            for (int i = 0; i < segments; i++) {
                float a0 = offset + MathHelper.TAU * i / segments, a1 = offset + MathHelper.TAU * (i + 1) / segments;
                float mid = (a0 + a1) * 0.5f;
                double cx = camX + MathHelper.cos(mid) * radius, cz = camZ + MathHelper.sin(mid) * radius;
                if (view.behind(cx, camY, cz, radius * 0.45f)) continue;
                int ground = shelter.top(MathHelper.floor(cx), MathHelper.floor(cz));
                if (ground > top - 3f) continue;
                float x0 = MathHelper.cos(a0) * radius, z0 = MathHelper.sin(a0) * radius;
                float x1 = MathHelper.cos(a1) * radius, z1 = MathHelper.sin(a1) * radius;
                float yb = (float) (ground - camY), yt = (float) (top - camY);
                float u0 = (float) i / segments * 9f, u1 = (float) (i + 1) / segments * 9f;
                float vb = -ground / 16f + scroll, vt = -top / 16f + scroll;
                sheetVertex(b, m, x0, yb, z0, u0, vb, bottomColor);
                sheetVertex(b, m, x1, yb, z1, u1, vb, bottomColor);
                sheetVertex(b, m, x1 - leanX, yt, z1 - leanZ, u1, vt, topColor);
                sheetVertex(b, m, x0 - leanX, yt, z0 - leanZ, u0, vt, topColor);
            }
        }
    }

    private static void sheetVertex(VertexConsumer b, Matrix4f m, float x, float y, float z, float u, float v, int c) {
        b.vertex(m, x, y, z).texture(u, v).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, c >>> 24);
    }

    private static int shade(int rgb, float k) {
        int r = Math.round((rgb >> 16 & 0xFF) * k), g = Math.round((rgb >> 8 & 0xFF) * k), bl = Math.round((rgb & 0xFF) * k);
        return Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, bl);
    }
}
