package amberware.modules.impl.render.glowcubes;

import amberware.util.render.fx.FxBuffers;import amberware.IMinecraft;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.Shapes;
import amberware.modules.impl.render.ambientfx.View;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class GlowCubeRenderer implements IMinecraft {
    private static final double CULL_DIST_SQ = 96.0 * 96.0;

    public record Look(FxColorMode color, float size, float bounce, float spin, boolean wireframe, boolean glow,
                       float faceOpacity, float fade) {}

    private final BufferAllocator allocator = new BufferAllocator(131072);
    private final List<GlowCube> visible = new ArrayList<>();
    private final List<Matrix4f> transforms = new ArrayList<>();
    private long lastFrame = System.nanoTime();

    public void step(List<GlowCube> cubes, float bounce) {
        long now = System.currentTimeMillis();
        long nano = System.nanoTime();
        float ticks = (float) Math.min((nano - lastFrame) / 1.0E9, 0.1) * 60f;
        lastFrame = nano;
        Iterator<GlowCube> it = cubes.iterator();
        while (it.hasNext()) {
            GlowCube c = it.next();
            c.update(now, ticks, bounce);
            if (c.dead()) it.remove();
        }
    }

    public void render(MatrixStack matrices, List<GlowCube> cubes, Look look) {
        View view = View.current();
        Matrix4f base = matrices.peek().getPositionMatrix();
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000f;

        visible.clear();
        transforms.clear();
        for (GlowCube c : cubes) {
            if (c.alpha() <= 0.01f || view.distanceSq(c.x, c.y, c.z) > CULL_DIST_SQ || view.behind(c.x, c.y, c.z, 2f)) continue;
            float grow = c.impacted ? 1f + c.impact01 * 0.9f : 1f;
            Matrix4f t = new Matrix4f(base).translate(view.rx(c.x), view.ry(c.y), view.rz(c.z))
                    .rotate(time * 1.6f * look.spin() + c.phase, c.spinAxis).scale(grow);
            visible.add(c);
            transforms.add(t);
        }
        if (visible.isEmpty()) return;

        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        VertexConsumer buf = immediate.getBuffer(AmbientDraw.color(false));
        for (int i = 0; i < visible.size(); i++) {
            GlowCube c = visible.get(i);
            int col = look.color().get(c.index);
            c.shape.fill(buf, transforms.get(i), look.size(), AmbientDraw.alpha(col, 255f * look.faceOpacity() * c.alpha() * look.fade()));
        }
        if (look.wireframe()) {
            buf = immediate.getBuffer(AmbientDraw.lines(false));
            for (int i = 0; i < visible.size(); i++) {
                GlowCube c = visible.get(i);
                int col = AmbientDraw.whiten(look.color().get(c.index), 0.25f);
                c.shape.edges(buf, transforms.get(i), look.size(), AmbientDraw.alpha(col, 255f * c.alpha() * look.fade()));
            }
        }

        if (look.glow()) {
            VertexConsumer glow = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW));
            for (GlowCube c : visible) {
                AmbientDraw.sprite(glow, base, view.rx(c.x), view.ry(c.y), view.rz(c.z), view.right, view.up,
                        look.size() * 6f, AmbientDraw.alpha(look.color().get(c.index), 80f * c.alpha() * look.fade()));
            }
        }
        VertexConsumer ring = immediate.getBuffer(AmbientDraw.color(false));
        for (GlowCube c : visible) {
            int col = look.color().get(c.index);
            if (c.impacted) {
                float k = c.impact01;
                float fa = (1f - k) * look.fade();
                AmbientDraw.ring(ring, base, view.rx(c.x), view.ry(c.y + 0.02), view.rz(c.z), 0.2f + k * 1.6f, 0.12f + k * 0.2f, 32,
                        AmbientDraw.alpha(col, 0f), AmbientDraw.alpha(col, 200f * fa));
                for (double[] s : c.shards) {
                    AmbientDraw.dot(ring, base, view.rx(s[0]), view.ry(s[1]), view.rz(s[2]), view.right, view.up, look.size() * 0.18f,
                            AmbientDraw.alpha(AmbientDraw.whiten(col, 0.3f), 230f * fa));
                }
            }
        }
        immediate.draw();
    }

    public static Shapes.Shape pick(String setting) {
        if (setting.equals("Mixed")) {
            String[] all = {"Cube", "Diamond", "Tetra", "Pyramid"};
            return Shapes.byName(all[(int) (Math.random() * all.length)]);
        }
        return Shapes.byName(setting);
    }
}
