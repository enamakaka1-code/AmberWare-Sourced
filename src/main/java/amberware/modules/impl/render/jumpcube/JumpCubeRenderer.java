package amberware.modules.impl.render.jumpcube;

import amberware.util.render.fx.FxBuffers;import amberware.IMinecraft;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.View;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public final class JumpCubeRenderer implements IMinecraft {
    private static final Identifier GLOW_BIG = Identifier.of("amberware", "textures/fx/jumpcube/particles_1.png");
    private static final Identifier GLOW_SMALL = Identifier.of("amberware", "textures/fx/jumpcube/particles_2.png");

    public record Look(FxColorMode color, float size, boolean throughWalls, boolean glow, float ringRadius, float ringSpin, float fade) {}

    private record Placed(PixelCube cube, Matrix4f body, Vec3d at, float alpha) {}

    private final BufferAllocator allocator = new BufferAllocator(131072);
    private final List<Placed> placed = new ArrayList<>();

    public void render(MatrixStack pose, float pt, List<PixelCube> cubes, Look look) {
        View view = View.current();
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000f;
        placed.clear();
        for (PixelCube c : cubes) {
            float alpha = c.alpha() * look.fade();
            if (alpha < 0.01f) continue;
            Vec3d at = c.isRing() ? ringPosition(c, pt, cubes, look, time) : c.pos;
            if (at == null) continue;
            at = at.add(0, c.hopOffset(pt), 0);
            pose.push();
            pose.translate(at.x - view.cam.x, at.y - view.cam.y, at.z - view.cam.z);
            float phase = c.hopPhase(pt);
            if (phase > 0f) {
                pose.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(c.hopYaw));
                pose.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f * phase));
            }
            float s = alpha * look.size() * 0.5f;
            pose.scale(s, s, s);
            placed.add(new Placed(c, new Matrix4f(pose.peek().getPositionMatrix()), at, alpha));
            pose.pop();
        }
        if (placed.isEmpty()) return;

        boolean xray = look.throughWalls();
        Matrix4f base = pose.peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        VertexConsumer buf = immediate.getBuffer(AmbientDraw.color(xray));
        for (Placed p : placed) p.cube().shape.fill(buf, p.body(), 1f, AmbientDraw.alpha(look.color().get(p.cube().index), 50f * p.alpha()));
        buf = immediate.getBuffer(AmbientDraw.lines(xray));
        for (Placed p : placed) p.cube().shape.edges(buf, p.body(), 1f, AmbientDraw.alpha(look.color().get(p.cube().index), 255f * p.alpha()));
        if (look.glow()) {
            buf = immediate.getBuffer(AmbientDraw.tex(GLOW_BIG, xray));
            for (Placed p : placed) glow(buf, base, view, p, look, 35f, 5.5f);
            buf = immediate.getBuffer(AmbientDraw.tex(GLOW_SMALL, xray));
            for (Placed p : placed) glow(buf, base, view, p, look, 40f, 1.8f);
        }
        immediate.draw();
    }

    private static void glow(VertexConsumer buf, Matrix4f base, View view, Placed p, Look look, float alpha, float size) {
        AmbientDraw.sprite(buf, base, view.rx(p.at().x), view.ry(p.at().y), view.rz(p.at().z), view.right, view.up,
                look.size() * size * p.alpha(), AmbientDraw.alpha(look.color().get(p.cube().index), alpha * p.alpha()));
    }

    private static Vec3d ringPosition(PixelCube c, float pt, List<PixelCube> all, Look look, float time) {
        Entity owner = mc.world.getEntityById(c.ownerId);
        if (owner == null) return null;
        int total = 0, slot = 0;
        for (PixelCube o : all) {
            if (o.ownerId != c.ownerId || !o.isRing()) continue;
            if (o == c) slot = total;
            total++;
        }
        double angle = (double) slot / Math.max(1, total) * Math.PI * 2 + time * look.ringSpin() * 0.6;
        Vec3d feet = owner.getLerpedPos(pt);
        double r = look.ringRadius() * (0.9 + 0.1 * MathHelper.sin(time * 2f + slot));
        return feet.add(Math.cos(angle) * r, look.size() * 0.25, Math.sin(angle) * r);
    }
}
