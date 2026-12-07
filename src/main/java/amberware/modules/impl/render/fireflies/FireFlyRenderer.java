package amberware.modules.impl.render.fireflies;

import amberware.util.render.fx.FxBuffers;import amberware.IMinecraft;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.View;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.List;

public final class FireFlyRenderer implements IMinecraft {
    public record Look(String body, String trail, boolean sparks, boolean glow, boolean flicker, float size, float opacity) {}

    private final BufferAllocator allocator = new BufferAllocator(262144);

    public void render(MatrixStack matrices, float pt, List<FireFly> flies, Look look) {
        if (look.opacity() <= 0.005f) return;
        View view = View.current();
        Matrix4f m = matrices.peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        long now = System.currentTimeMillis();

        if (!look.trail().equals("Off")) {
            boolean smoke = look.trail().equals("Smoke");
            VertexConsumer buf = immediate.getBuffer(smoke ? AmbientDraw.blended() : AmbientDraw.color(false));
            for (FireFly f : flies) {
                if (f.trail.size() < 2 || view.behind(f.pos.x, f.pos.y, f.pos.z, 2f)) continue;
                trail(buf, m, view, f, look, smoke, alphaOf(f, look, now));
            }
        }

        if (look.sparks()) {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.color(false));
            for (FireFly f : flies) {
                if (f.sparks.isEmpty() || view.behind(f.pos.x, f.pos.y, f.pos.z, 2f)) continue;
                float a = alphaOf(f, look, now);
                for (FireFly.Spark s : f.sparks) {
                    Vec3d p = s.prev.lerp(s.pos, pt);
                    float k = 1f - s.life01();
                    int c = AmbientDraw.alpha(AmbientDraw.whiten(f.color, 0.5f * (1f - k)), 220f * a * k * k);
                    AmbientDraw.dot(buf, m, view.rx(p.x), view.ry(p.y), view.rz(p.z), view.right, view.up, 0.006f * look.size(), c);
                }
            }
        }

        switch (look.body()) {
            case "Star" -> bodies(immediate, m, view, flies, look, pt, now, AmbientDraw.STAR, 0.09f, true);
            case "Pixel" -> pixels(immediate, m, view, flies, look, pt, now);
            default -> bodies(immediate, m, view, flies, look, pt, now, AmbientDraw.CIRCLE, 0.045f, false);
        }
        if (look.glow()) {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW));
            for (FireFly f : flies) {
                if (view.behind(f.pos.x, f.pos.y, f.pos.z, 2f)) continue;
                Vec3d p = f.renderPos(pt);
                float a = alphaOf(f, look, now);
                AmbientDraw.sprite(buf, m, view.rx(p.x), view.ry(p.y), view.rz(p.z), view.right, view.up,
                        0.28f * look.size() * f.sizeJitter, AmbientDraw.alpha(f.color, 70f * a));
            }
        }
        immediate.draw();
    }

    private static float alphaOf(FireFly f, Look look, long now) {
        float a = f.opacity() * look.opacity();
        if (look.flicker()) {
            float t = (now % 100000L) / 1000f + f.phase;
            float n = MathHelper.sin(t * 3.1f) * 0.5f + MathHelper.sin(t * 7.7f + 1.3f) * 0.3f + MathHelper.sin(t * 13.9f) * 0.2f;
            a *= f.behaviour() == FireFly.Behaviour.EMBERS ? 0.55f + 0.45f * Math.abs(n) : 0.7f + 0.3f * n;
        }
        return MathHelper.clamp(a, 0f, 1f);
    }

    private static void bodies(VertexConsumerProvider.Immediate immediate, Matrix4f m, View view, List<FireFly> flies, Look look,
                               float pt, long now, net.minecraft.util.Identifier texture, float base, boolean spin) {
        VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(texture));
        for (FireFly f : flies) {
            if (view.behind(f.pos.x, f.pos.y, f.pos.z, 2f)) continue;
            Vec3d p = f.renderPos(pt);
            float a = alphaOf(f, look, now);
            float size = base * look.size() * f.sizeJitter;
            int core = AmbientDraw.alpha(AmbientDraw.whiten(f.color, 0.45f), 255f * a);
            float x = view.rx(p.x), y = view.ry(p.y), z = view.rz(p.z);
            if (spin) {
                float roll = ((now % 6000L) / 6000f) * MathHelper.TAU + f.phase;
                AmbientDraw.spriteRolled(buf, m, x, y, z, view.right, view.up, size, roll, core);
            } else {
                AmbientDraw.sprite(buf, m, x, y, z, view.right, view.up, size, core);
            }
        }
    }

    private static void pixels(VertexConsumerProvider.Immediate immediate, Matrix4f m, View view, List<FireFly> flies, Look look, float pt, long now) {
        VertexConsumer buf = immediate.getBuffer(AmbientDraw.color(false));
        for (FireFly f : flies) {
            if (view.behind(f.pos.x, f.pos.y, f.pos.z, 2f)) continue;
            Vec3d p = f.renderPos(pt);
            float a = alphaOf(f, look, now);
            float s = 0.03f * look.size() * f.sizeJitter;
            AmbientDraw.dot(buf, m, view.rx(p.x), view.ry(p.y), view.rz(p.z), view.right, view.up, s,
                    AmbientDraw.alpha(AmbientDraw.whiten(f.color, 0.3f), 255f * a));
        }
    }

    private static void trail(VertexConsumer buf, Matrix4f m, View view, FireFly f, Look look, boolean smoke, float a) {
        int n = f.trail.size();
        float width = 0.011f * look.size();
        Iterator<Vec3d> it = f.trail.iterator();
        Vec3d prev = it.next();
        for (int i = 1; it.hasNext(); i++) {
            Vec3d cur = it.next();
            float t0 = (float) (i - 1) / (n - 1), t1 = (float) i / (n - 1);
            int c0, c1;
            if (smoke) {
                c0 = AmbientDraw.alpha(0x2A2A30, 90f * a * t0);
                c1 = AmbientDraw.alpha(0x2A2A30, 90f * a * t1);
            } else {
                c0 = AmbientDraw.alpha(f.color, 150f * a * t0 * t0);
                c1 = AmbientDraw.alpha(f.color, 150f * a * t1 * t1);
            }
            AmbientDraw.ribbon(buf, m, view.rx(prev.x), view.ry(prev.y), view.rz(prev.z), view.rx(cur.x), view.ry(cur.y), view.rz(cur.z),
                    width * t0 * (smoke ? 2.5f : 1f), width * t1 * (smoke ? 2.5f : 1f), c0, c1);
            prev = cur;
        }
    }
}
