package amberware.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import amberware.client.draggables.AbstractHudElement;
import amberware.modules.impl.render.Hud;
import amberware.util.ColorUtil;
import amberware.util.animations.Direction;
import amberware.util.render.Render2D;
import amberware.util.render.item.ItemRender;

import java.util.ArrayList;
import java.util.List;

public class Inventory extends AbstractHudElement {
    private static final float SLOT = 13f;
    private static final float SLOT_GAP = 1.5f;
    private static final int COLUMNS = 9;
    private static final int ROWS = 3;
    private static final float ITEM_SCALE = 0.55f;

    private int filled;

    public Inventory() {
        super("Inventory", 20, 80, 140, 60, true);
        stopAnimation();
    }

    @Override
    public float getRoundingRadius() {
        Hud hud = Hud.getInstance();
        return hud == null ? 3f : hud.panelRadius(getHeight());
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        if (mc.player == null) {
            filled = 0;
            stopAnimation();
            return;
        }
        filled = 0;
        for (int i = 9; i < 36; i++) {
            if (!mc.player.getInventory().getStack(i).isEmpty()) filled++;
        }
        if (filled > 0 || isChat(mc.currentScreen)) startAnimation();
        else stopAnimation();
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        Hud hud = Hud.getInstance();
        if (alpha <= 0 || mc.player == null || hud == null || !hud.isState()) return;

        float a = alpha / 255f;
        float x = getX();
        float y = getY();
        float gridW = COLUMNS * SLOT + (COLUMNS - 1) * SLOT_GAP;
        float gridH = ROWS * SLOT + (ROWS - 1) * SLOT_GAP;
        float w = gridW + HudKit.PAD * 2f;
        float h = HudKit.HEADER + 3f + gridH + HudKit.PAD;
        setWidth((int) Math.ceil(w));
        setHeight((int) Math.ceil(h));

        HudKit.panel(x, y, w, h, a);
        HudKit.header(x, y, w, "Inventory", filled + "/27", a);

        float radius = Math.min(2f, hud.pillRadius(SLOT));
        float gx = x + HudKit.PAD;
        float gy = y + HudKit.HEADER + 3f;
        List<float[]> labels = new ArrayList<>();
        List<String> counts = new ArrayList<>();

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                float sx = gx + col * (SLOT + SLOT_GAP);
                float sy = gy + row * (SLOT + SLOT_GAP);
                ItemStack stack = mc.player.getInventory().getStack(9 + row * COLUMNS + col);
                Render2D.rect(sx, sy, SLOT, SLOT, ColorUtil.rgba(255, 255, 255, (int) ((stack.isEmpty() ? 6 : 11) * a)), radius);
                if (stack.isEmpty()) continue;

                float size = 16f * ITEM_SCALE;
                float ix = sx + (SLOT - size) / 2f;
                float iy = sy + (SLOT - size) / 2f;
                if (ItemRender.needsContextRender(stack)) ItemRender.drawItemWithContext(context, stack, ix, iy, ITEM_SCALE, a);
                else ItemRender.drawItem(stack, ix, iy, ITEM_SCALE, a);
                if (stack.getCount() > 1) {
                    labels.add(new float[]{sx, sy});
                    counts.add(String.valueOf(stack.getCount()));
                }
            }
        }

        int textColor = ((int) (255 * a) << 24) | 0xFFFFFF;
        for (int i = 0; i < labels.size(); i++) {
            float[] p = labels.get(i);
            String text = counts.get(i);
            int tx = (int) (p[0] + SLOT - mc.textRenderer.getWidth(text));
            int ty = (int) (p[1] + SLOT - mc.textRenderer.fontHeight + 2);
            context.drawText(mc.textRenderer, text, tx, ty, textColor, true);
        }
    }
}
