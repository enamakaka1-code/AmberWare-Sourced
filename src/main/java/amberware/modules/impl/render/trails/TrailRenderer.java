package amberware.modules.impl.render.trails;

import amberware.util.render.fx.FxBuffers;import amberware.IMinecraft;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.View;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class TrailRenderer implements IMinecraft {
    private final BufferAllocator allocator = new BufferAllocator(262144);

    public void dashes(MatrixStack matrices, float pt, List<TrailDash> dashes, boolean motion, float scale, boolean glow,
                       float fade, int hiddenId) {
        View view = View.current();
        long now = System.currentTimeMillis();
        float camYaw = mc.gameRenderer.getCamera().getYaw(), camPitch = mc.gameRenderer.getCamera().getPitch();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        for (TrailDash dash : dashes) {
            if (dash.entityId == hiddenId) continue;
            Identifier tex = dash.texture.frame(now);
            if (tex == null) continue;
            float a = dash.alphaAnim * fade;
            float ext = 0.127f * a * scale;
            matrices.push();
            matrices.translate(dash.renderX(pt) - view.cam.x, dash.renderY(pt) - view.cam.y, dash.renderZ(pt) - view.cam.z);
            if (motion) {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-dash.rotate[0]));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(dash.rotate[1]));
            } else {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camYaw));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camPitch));
            }
            Matrix4f mat = matrices.peek().getPositionMatrix();
            int c = FxColor.multDark(FxColor.overCol(dash.color, -1, 0.4f), a);
            AmbientDraw.sprite(immediate.getBuffer(TrailTextures.layer(tex)), mat, 0, 0, 0,
                    new org.joml.Vector3f(1, 0, 0), new org.joml.Vector3f(0, 1, 0), ext, c);
            matrices.pop();
        }
        VertexConsumer bloom = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW));
        Matrix4f base = matrices.peek().getPositionMatrix();
        for (TrailDash dash : dashes) {
            if (dash.entityId == hiddenId) continue;
            float a = dash.alphaAnim * fade;
            float ext = 0.127f * a * scale;
            int tint = FxColor.overCol(dash.color, -1, 0.18f);
            float x = (float) (dash.renderX(pt) - view.cam.x), y = (float) (dash.renderY(pt) - view.cam.y), z = (float) (dash.renderZ(pt) - view.cam.z);
            AmbientDraw.sprite(bloom, base, x, y, z, view.right, view.up, ext * 6f, AmbientDraw.alpha(tint, 15f * a));
            AmbientDraw.sprite(bloom, base, x, y, z, view.right, view.up, ext * 2.2f, AmbientDraw.alpha(tint, 70f * a));
            if (glow) {
                float burst = ext * (1f + 8f * (1f - dash.lifePC) * a);
                AmbientDraw.sprite(bloom, base, x, y, z, view.right, view.up, burst, AmbientDraw.alpha(FxColor.multDark(tint, a / 4f), 95f * a));
            }
        }
        immediate.draw();
    }

    public void ribbons(MatrixStack matrices, float pt, Map<Integer, TrailPath> paths, FxColorMode color, float width,
                        long maxAgeMs, boolean glow, float fade, int hiddenId) {
        View view = View.current();
        long now = System.currentTimeMillis();
        Matrix4f m = matrices.peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        VertexConsumer buf = immediate.getBuffer(AmbientDraw.color(false));
        for (Map.Entry<Integer, TrailPath> entry : paths.entrySet()) {
            if (entry.getKey() == hiddenId) continue;
            TrailPath path = entry.getValue();
            if (path.samples.size() < 2) continue;
            Entity owner = mc.world.getEntityById(entry.getKey());
            Vec3d head = owner == null ? null : owner.getLerpedPos(pt).add(0, owner.getHeight() * 0.45, 0);
            int n = path.samples.size() + (head != null ? 1 : 0);
            Iterator<TrailPath.Sample> it = path.samples.iterator();
            TrailPath.Sample first = it.next();
            Vec3d prev = first.pos();
            float prevAge = age(first.time(), now, maxAgeMs);
            for (int i = 1; i < n; i++) {
                Vec3d cur;
                float curAge;
                if (it.hasNext()) {
                    TrailPath.Sample s = it.next();
                    cur = s.pos();
                    curAge = age(s.time(), now, maxAgeMs);
                } else {
                    cur = head;
                    curAge = 0f;
                }
                float t0 = (float) (i - 1) / (n - 1), t1 = (float) i / (n - 1);
                float a0 = (1f - prevAge) * fade, a1 = (1f - curAge) * fade;
                int c0 = color.get((n - i) * 6), c1 = color.get((n - i - 1) * 6);
                float w0 = width * 0.07f * t0, w1 = width * 0.07f * t1;
                float ax = view.rx(prev.x), ay = view.ry(prev.y), az = view.rz(prev.z), bx = view.rx(cur.x), by = view.ry(cur.y), bz = view.rz(cur.z);
                AmbientDraw.ribbon(buf, m, ax, ay, az, bx, by, bz, w0 * 0.35f, w1 * 0.35f,
                        AmbientDraw.alpha(AmbientDraw.whiten(c0, 0.6f), 200f * a0), AmbientDraw.alpha(AmbientDraw.whiten(c1, 0.6f), 200f * a1));
                AmbientDraw.ribbon(buf, m, ax, ay, az, bx, by, bz, w0, w1, AmbientDraw.alpha(c0, 120f * a0), AmbientDraw.alpha(c1, 120f * a1));
                if (glow) AmbientDraw.ribbon(buf, m, ax, ay, az, bx, by, bz, w0 * 3f, w1 * 3f, AmbientDraw.alpha(c0, 28f * a0), AmbientDraw.alpha(c1, 28f * a1));
                prev = cur;
                prevAge = curAge;
            }
        }
        immediate.draw();
    }

    private static float age(long time, long now, long maxAgeMs) {
        return Math.min(1f, (float) (now - time) / Math.max(1L, maxAgeMs));
    }

    public void particles(MatrixStack matrices, float pt, List<TrailParticle> particles, boolean comet, float scale,
                          boolean glow, float fade, List<Entity> heads) {
        View view = View.current();
        Matrix4f m = matrices.peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        if (comet) {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.SPARKLE));
            for (TrailParticle p : particles) {
                Vec3d at = p.renderPos(pt);
                float life = p.life01(pt);
                float h = p.size * scale * (1f - life * 0.7f);
                AmbientDraw.spriteRolled(buf, m, view.rx(at.x), view.ry(at.y), view.rz(at.z), view.right, view.up, h,
                        p.roll + p.spin * life * 20f, AmbientDraw.alpha(AmbientDraw.whiten(p.color, 0.35f * (1f - life)), 255f * (1f - life) * fade));
            }
            VertexConsumer head = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW));
            for (Entity e : heads) {
                Vec3d at = e.getLerpedPos(pt).add(0, e.getHeight() * 0.45, 0);
                AmbientDraw.sprite(head, m, view.rx(at.x), view.ry(at.y), view.rz(at.z), view.right, view.up, 0.45f * scale,
                        AmbientDraw.alpha(particles.isEmpty() ? 0xFFFFFF : particles.get(particles.size() - 1).color, 90f * fade));
            }
        } else {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.color(false));
            for (TrailParticle p : particles) {
                Vec3d at = p.renderPos(pt);
                float life = p.life01(pt);
                AmbientDraw.dot(buf, m, view.rx(at.x), view.ry(at.y), view.rz(at.z), view.right, view.up, p.size * scale * (1f - life * 0.5f),
                        AmbientDraw.alpha(p.color, 235f * (1f - life * life) * fade));
            }
        }
        if (glow) {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW));
            for (TrailParticle p : particles) {
                Vec3d at = p.renderPos(pt);
                float life = p.life01(pt);
                AmbientDraw.sprite(buf, m, view.rx(at.x), view.ry(at.y), view.rz(at.z), view.right, view.up, p.size * scale * 4f,
                        AmbientDraw.alpha(p.color, 30f * (1f - life) * fade));
            }
        }
        immediate.draw();
    }
}
