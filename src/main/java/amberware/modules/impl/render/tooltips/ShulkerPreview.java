package amberware.modules.impl.render.tooltips;

import amberware.util.render.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipData;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static amberware.modules.impl.render.tooltips.PreviewPainter.*;

public class ShulkerPreview implements PreviewPanel {
    private static final int COLUMNS = 9;
    private static final int ROWS = 3;
    private static final int SLOTS = COLUMNS * ROWS;
    private static final int SLOT = 18;
    private static final int PAD = 4;
    private static final int BODY = 13;
    private static final int EMPTY_HEIGHT = 13;
    private static final int LIST_ROW = 12;
    private static final int MAX_LIST_ROWS = 12;
    private static final int MIN_LIST_WIDTH = 110;
    private static final int MAX_NAME_WIDTH = 130;
    private static final float ICON_SCALE = 0.75f;

    private static ContainerComponent cachedContainer;
    private static Contents cachedContents;

    private final Data data;
    private final Contents contents;
    private final int tint;
    private final float tintAmount;
    private final int line;

    public record Data(ContainerComponent container, @Nullable DyeColor color, boolean compact) implements TooltipData {
    }

    private record Entry(ItemStack stack, int count) {
    }

    private record Contents(List<ItemStack> slots, List<Entry> merged, int filled) {
    }

    public ShulkerPreview(Data data) {
        this.data = data;
        this.contents = contents(data.container());
        if (data.color() != null) {
            this.tint = data.color().getEntityColor() & 0xFFFFFF;
            this.tintAmount = 0.3f;
            this.line = vivid(tint);
        } else {
            this.tint = 0;
            this.tintAmount = 0f;
            this.line = accent();
        }
    }

    private static Contents contents(ContainerComponent container) {
        if (container == cachedContainer && cachedContents != null) return cachedContents;
        List<ItemStack> slots = new ArrayList<>(container.stream().limit(SLOTS).toList());
        while (slots.size() < SLOTS) slots.add(ItemStack.EMPTY);

        List<Entry> merged = new ArrayList<>();
        int filled = 0;
        for (ItemStack stack : slots) {
            if (stack.isEmpty()) continue;
            filled++;
            int index = -1;
            for (int i = 0; i < merged.size(); i++) {
                if (ItemStack.areItemsAndComponentsEqual(merged.get(i).stack(), stack)) {
                    index = i;
                    break;
                }
            }
            if (index >= 0) merged.set(index, new Entry(merged.get(index).stack(), merged.get(index).count() + stack.getCount()));
            else merged.add(new Entry(stack, stack.getCount()));
        }
        merged.sort(Comparator.comparingInt(Entry::count).reversed());

        cachedContainer = container;
        cachedContents = new Contents(slots, merged, filled);
        return cachedContents;
    }

    private boolean empty() {
        return contents.filled() == 0;
    }

    private int listRows() {
        int rows = Math.min(contents.merged().size(), MAX_LIST_ROWS);
        return contents.merged().size() > MAX_LIST_ROWS ? rows + 1 : rows;
    }

    private int panelHeight() {
        if (empty()) return EMPTY_HEIGHT;
        if (data.compact()) return BODY + listRows() * LIST_ROW + 3;
        return BODY + ROWS * SLOT + PAD - 1;
    }

    @Override
    public int getHeight(TextRenderer textRenderer) {
        return panelHeight() + 2;
    }

    @Override
    public int getWidth(TextRenderer textRenderer) {
        if (empty()) return 70;
        if (!data.compact()) return COLUMNS * SLOT + PAD * 2;
        float best = MIN_LIST_WIDTH;
        for (Entry entry : contents.merged()) {
            float name = Math.min(MAX_NAME_WIDTH, width(name(entry.stack()), TEXT));
            best = Math.max(best, PAD + 12 + 4 + width(countText(entry), TEXT) + 3 + name + PAD);
        }
        return (int) Math.ceil(best);
    }

    @Override
    public void drawBackground(float x, float y, int width, float u) {
        float w = width * u;
        card(x, y, w, panelHeight() * u, u, tint, tintAmount, line);

        String filled = contents.filled() + "/" + SLOTS;
        if (empty()) {
            float cy = y + EMPTY_HEIGHT / 2f * u;
            text("Empty", x + PAD * u, cy, TEXT * u, muted());
            textRight(filled, x + w - PAD * u, cy, TITLE * u, faint());
            return;
        }

        float headerY = y + 7f * u;
        text("CONTENTS", x + PAD * u, headerY, TITLE * u, muted());
        textRight(filled, x + w - PAD * u, headerY, TITLE * u, faint());

        if (data.compact()) drawList(x, y, width, u);
        else drawGrid(x, y, width, u);
    }

    private void drawGrid(float x, float y, int width, float u) {
        int gx = gridX(width);
        int cell = mix(0xFFFFFF, tint, tintAmount * 1.5f);
        for (int i = 0; i < SLOTS; i++) {
            float sx = x + (gx + (i % COLUMNS) * SLOT + 0.5f) * u;
            float sy = y + (BODY + (i / COLUMNS) * SLOT + 0.5f) * u;
            boolean filled = !contents.slots().get(i).isEmpty();
            Render2D.rect(sx, sy, 17f * u, 17f * u, argb(cell, filled ? 0.1f : 0.045f), 2.5f * u);
        }
    }

    private void drawList(float x, float y, int width, float u) {
        int countColor = mix(line, 0xFFFFFF, 0.25f);
        float maxName = width - PAD * 2 - 16 - 3;
        int rows = Math.min(contents.merged().size(), MAX_LIST_ROWS);
        for (int i = 0; i < rows; i++) {
            Entry entry = contents.merged().get(i);
            float cy = y + (BODY + i * LIST_ROW + LIST_ROW / 2f) * u;
            float tx = x + (PAD + 12 + 4) * u;
            String count = countText(entry);
            text(count, tx, cy, TEXT * u, argb(countColor, 1f));
            float countW = width(count, TEXT) + 3;
            text(ellipsize(name(entry.stack()), TEXT, maxName - countW), tx + countW * u, cy, TEXT * u, primary());
        }
        if (contents.merged().size() > MAX_LIST_ROWS) {
            float cy = y + (BODY + rows * LIST_ROW + LIST_ROW / 2f) * u;
            text("+" + (contents.merged().size() - MAX_LIST_ROWS) + " more", x + (PAD + 12 + 4) * u, cy, LABEL * u, faint());
        }
    }

    @Override
    public void drawForeground(DrawContext context, int width) {
        if (empty()) return;
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        if (data.compact()) {
            Matrix3x2fStack matrices = context.getMatrices();
            int rows = Math.min(contents.merged().size(), MAX_LIST_ROWS);
            for (int i = 0; i < rows; i++) {
                matrices.pushMatrix();
                matrices.translate(PAD, BODY + i * LIST_ROW);
                matrices.scale(ICON_SCALE);
                context.drawItem(contents.merged().get(i).stack(), 0, 0, i);
                matrices.popMatrix();
            }
            return;
        }

        int gx = gridX(width);
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = contents.slots().get(i);
            if (stack.isEmpty()) continue;
            int sx = gx + (i % COLUMNS) * SLOT + 1;
            int sy = BODY + (i / COLUMNS) * SLOT + 1;
            context.drawItem(stack, sx, sy, i);
            context.drawStackOverlay(textRenderer, stack, sx, sy);
        }
    }

    private static int gridX(int width) {
        return Math.max(PAD, (width - COLUMNS * SLOT) / 2);
    }

    private static String countText(Entry entry) {
        return entry.count() + "x";
    }

    private static String name(ItemStack stack) {
        String name = Formatting.strip(stack.getName().getString());
        return name == null ? "" : name;
    }
}
