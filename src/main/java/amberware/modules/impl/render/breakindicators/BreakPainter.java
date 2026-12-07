package amberware.modules.impl.render.breakindicators;

import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.BreakIndicators;
import amberware.modules.impl.render.combatfx.ScreenPoint;
import amberware.modules.impl.render.cosmetics.CosmeticLayers;
import amberware.modules.impl.render.cosmetics.Mesh;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.fx.FxBuffers;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

public final class BreakPainter {
    private static final float GROW = 0.003f;

    private final BreakIndicators module;
    private final BufferAllocator allocator = new BufferAllocator(32768);
    private int startColour;
    private int endColour;

    public BreakPainter(BreakIndicators module) {
        this.module = module;
    }

    public void paint(WorldRenderEvent e, List<BreakEntry> entries) {
        if (entries.isEmpty()) return;
        refreshColours();
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        Matrix4f matrix = e.getStack().peek().getPositionMatrix();
        float opacity = module.fillOpacity.getValue();
        boolean outline = module.outline.isValue();
        VertexConsumerProvider.Immediate immediate = null;
        Mesh mesh = null;
        for (int i = 0; i < entries.size(); i++) {
            BreakEntry b = entries.get(i);
            if (b.alpha <= 0.004f) continue;
            if (mesh == null) {
                immediate = FxBuffers.of(allocator);
                mesh = new Mesh(immediate.getBuffer(CosmeticLayers.soft(module.throughWalls.isValue())), matrix);
            }
            double ox = b.pos.getX() - cam.x, oy = b.pos.getY() - cam.y, oz = b.pos.getZ() - cam.z;
            float x0 = (float) (ox + b.minX) - GROW, y0 = (float) (oy + b.minY) - GROW, z0 = (float) (oz + b.minZ) - GROW;
            float x1 = (float) (ox + b.maxX) + GROW, y1 = (float) (oy + b.maxY) + GROW, z1 = (float) (oz + b.maxZ) + GROW;
            float p = MathHelper.clamp(b.shown, 0f, 1f);
            float top = y0 + (y1 - y0) * p;
            int c = colour(p);
            float fillA = opacity * b.alpha;
            if (p > 0.005f && fillA > 0.002f) {
                fill(mesh, x0, y0, z0, x1, top, z1, FxColor.replAlpha(c, fillA * 0.55f), FxColor.replAlpha(c, fillA),
                        FxColor.replAlpha(c, Math.min(1f, fillA * 1.5f)));
            }
            if (outline) {
                double cx = ox + 0.5, cy = oy + 0.5, cz = oz + 0.5;
                float w = Math.max(0.012f, (float) Math.sqrt(cx * cx + cy * cy + cz * cz) * 0.0022f);
                int edge = FxColor.replAlpha(c, 0.85f * b.alpha);
                ring(mesh, x0, y0, z0, x1, z1, w, edge);
                ring(mesh, x0, y1, z0, x1, z1, w, edge);
                mesh.beam(x0, y0, z0, x0, y1, z0, w, edge, edge);
                mesh.beam(x1, y0, z0, x1, y1, z0, w, edge, edge);
                mesh.beam(x1, y0, z1, x1, y1, z1, w, edge, edge);
                mesh.beam(x0, y0, z1, x0, y1, z1, w, edge, edge);
                if (p > 0.01f && p < 0.99f) ring(mesh, x0, top, z0, x1, z1, w, edge);
            }
        }
        if (immediate != null) immediate.draw();
    }

    public void labels(List<BreakEntry> entries) {
        boolean names = module.showNames.isValue();
        boolean percent = module.showPercentage.isValue();
        if (entries.isEmpty() || (!names && !percent)) return;
        refreshColours();
        for (int i = 0; i < entries.size(); i++) {
            BreakEntry b = entries.get(i);
            float a = b.alpha;
            if (a <= 0.02f) continue;
            Vec3d at = new Vec3d(b.pos.getX() + 0.5, b.pos.getY() + b.maxY + 0.25, b.pos.getZ() + 0.5);
            float[] screen = ScreenPoint.project(at);
            if (screen == null) continue;
            float p = MathHelper.clamp(b.shown, 0f, 1f);
            int c = colour(p);
            float size = MathHelper.clamp(ScreenPoint.pixelsPerBlock(at) * 0.14f, 5.5f, 8f);
            String pct = percent ? b.percentText() : "";
            float nw = names ? Fonts.BOLD.getWidth(b.name, size) : 0f;
            float pw = percent ? Fonts.BOLD.getWidth(pct, size) : 0f;
            float gap = names && percent ? size * 0.45f : 0f;
            float tw = nw + gap + pw, th = Fonts.BOLD.getHeight(size);
            float h = th + 5f;
            float x = screen[0] - tw / 2f;
            float y = screen[1] - th - 3f - stackIndex(entries, i) * (h + 2f);
            Render2D.rect(x - 4f, y - 2f, tw + 8f, h, FxColor.getColor(10, 10, 14, Math.round(170f * a)), 3f);
            if (names) Fonts.BOLD.draw(b.name, x, y, size, FxColor.replAlpha(0xFFFFFFFF, a));
            if (percent) Fonts.BOLD.draw(pct, x + nw + gap, y, size, FxColor.replAlpha(c, a));
            float barY = y + th + 1.2f;
            Render2D.rect(x - 2f, barY, tw + 4f, 0.8f, FxColor.getColor(255, 255, 255, Math.round(24f * a)), 0f);
            if (p > 0.001f) Render2D.rect(x - 2f, barY, (tw + 4f) * p, 0.8f, FxColor.replAlpha(c, a), 0f);
        }
    }

    private static int stackIndex(List<BreakEntry> entries, int index) {
        BreakEntry b = entries.get(index);
        int n = 0;
        for (int j = 0; j < index; j++) {
            BreakEntry o = entries.get(j);
            if (o.alpha > 0.02f && o.pos.equals(b.pos)) n++;
        }
        return n;
    }

    private void refreshColours() {
        if (module.colourMode.isSelected("Custom")) {
            startColour = module.startColour.getColor() | 0xFF000000;
            endColour = module.endColour.getColor() | 0xFF000000;
        } else {
            startColour = FxColor.theme();
            endColour = 0xFF000000 | ColorTheme.getActive().danger.getRGB();
        }
    }

    private int colour(float progress) {
        return FxColor.overCol(startColour, endColour, progress * progress * (3f - 2f * progress));
    }

    private static void fill(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, int low, int high, int cap) {
        m.quad(x0, y0, z0, low, x1, y0, z0, low, x1, y0, z1, low, x0, y0, z1, low);
        m.quad(x0, y1, z0, cap, x0, y1, z1, cap, x1, y1, z1, cap, x1, y1, z0, cap);
        m.quad(x0, y0, z0, low, x0, y1, z0, high, x1, y1, z0, high, x1, y0, z0, low);
        m.quad(x0, y0, z1, low, x1, y0, z1, low, x1, y1, z1, high, x0, y1, z1, high);
        m.quad(x0, y0, z0, low, x0, y0, z1, low, x0, y1, z1, high, x0, y1, z0, high);
        m.quad(x1, y0, z0, low, x1, y1, z0, high, x1, y1, z1, high, x1, y0, z1, low);
    }

    private static void ring(Mesh m, float x0, float y, float z0, float x1, float z1, float w, int c) {
        m.beam(x0, y, z0, x1, y, z0, w, c, c);
        m.beam(x1, y, z0, x1, y, z1, w, c, c);
        m.beam(x1, y, z1, x0, y, z1, w, c, c);
        m.beam(x0, y, z1, x0, y, z0, w, c, c);
    }
}
