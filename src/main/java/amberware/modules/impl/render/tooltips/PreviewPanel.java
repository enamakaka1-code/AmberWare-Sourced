package amberware.modules.impl.render.tooltips;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipComponent;

public interface PreviewPanel extends TooltipComponent {
    void drawBackground(float x, float y, int width, float unit);

    void drawForeground(DrawContext context, int width);

    @Override
    default void drawItems(TextRenderer textRenderer, int x, int y, int width, int height, DrawContext context) {
        PreviewOverlay.queue(this, context, x, y, width);
    }
}
