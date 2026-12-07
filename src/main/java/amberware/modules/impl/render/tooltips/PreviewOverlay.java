package amberware.modules.impl.render.tooltips;

import amberware.util.render.Render2D;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.item.tooltip.TooltipData;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

public final class PreviewOverlay {
    private static final int MAX_QUEUED = 4;
    private static final List<Queued> QUEUE = new ArrayList<>();

    private PreviewOverlay() {
    }

    public static TooltipComponent component(TooltipData data) {
        if (data instanceof ShulkerPreview.Data shulker) return new ShulkerPreview(shulker);
        if (data instanceof FoodPreview.Data food) return new FoodPreview(food);
        return null;
    }

    static void queue(PreviewPanel panel, DrawContext context, int x, int y, int width) {
        if (QUEUE.size() >= MAX_QUEUED) return;
        Matrix3x2f matrix = context.getMatrices();
        Vector2f origin = matrix.transformPosition(x, y, new Vector2f());
        float scale = (float) Math.hypot(matrix.m00(), matrix.m01());
        QUEUE.add(new Queued(panel, origin.x, origin.y, scale > 0.01f ? scale : 1f, width));
    }

    public static void render(MinecraftClient client, GuiRenderState state, GuiRenderer renderer, GpuBufferSlice fog) {
        if (QUEUE.isEmpty()) return;
        List<Queued> panels = new ArrayList<>(QUEUE);
        QUEUE.clear();

        float toFixed = client.getWindow().getScaleFactor() / Render2D.getFixedGuiScale();
        for (Queued q : panels) {
            q.panel().drawBackground(q.x() * toFixed, q.y() * toFixed, q.width(), q.scale() * toFixed);
        }

        state.clear();
        int mouseX = (int) client.mouse.getScaledX(client.getWindow());
        int mouseY = (int) client.mouse.getScaledY(client.getWindow());
        DrawContext context = new DrawContext(client, state, mouseX, mouseY);
        Matrix3x2fStack matrices = context.getMatrices();
        for (Queued q : panels) {
            matrices.pushMatrix();
            matrices.translate(q.x(), q.y());
            matrices.scale(q.scale());
            q.panel().drawForeground(context, q.width());
            matrices.popMatrix();
        }
        renderer.render(fog);
    }

    private record Queued(PreviewPanel panel, float x, float y, float scale, int width) {
    }
}
