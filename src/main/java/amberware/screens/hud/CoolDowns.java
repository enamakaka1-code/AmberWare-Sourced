package amberware.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import amberware.util.render.item.ItemRender;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CoolDowns extends ListElement {
    private static final float ITEM_SCALE = 0.55f;
    private static final Item[] EXAMPLES = {
            Items.ENDER_PEARL, Items.ENCHANTED_GOLDEN_APPLE, Items.CHORUS_FRUIT, Items.WIND_CHARGE, Items.SHIELD, Items.TRIDENT
    };

    private static final class Timer {
        final long start = System.currentTimeMillis();
        final float startProgress;
        long totalMs;

        Timer(float progress) {
            startProgress = progress;
        }

        void update(float progress) {
            if (totalMs > 0) return;
            long elapsed = System.currentTimeMillis() - start;
            float used = startProgress - progress;
            if (elapsed >= 200 && used > 0.01f) totalMs = (long) (elapsed / used);
        }

        int seconds(float progress) {
            if (progress <= 0f) return 0;
            if (totalMs <= 0) return -1;
            return (int) Math.ceil(progress * totalMs / 1000.0);
        }
    }

    private final Map<String, Item> items = new HashMap<>();
    private final Map<String, Timer> timers = new HashMap<>();
    private List<String> active = new ArrayList<>();
    private int example;
    private long exampleChanged;

    public CoolDowns() {
        super("CoolDowns", 10, 60);
    }

    @Override
    public void tick() {
        if (mc.player == null) {
            active = new ArrayList<>();
            timers.clear();
            stopAnimation();
            return;
        }
        Set<Item> seen = new HashSet<>();
        List<String> next = new ArrayList<>();
        var manager = mc.player.getItemCooldownManager();
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            check(mc.player.getInventory().getStack(i), seen, next, manager);
        }
        check(mc.player.getOffHandStack(), seen, next, manager);
        timers.keySet().retainAll(next);
        active = next;

        if (!active.isEmpty() || isChat(mc.currentScreen) || hasRows()) startAnimation();
        else stopAnimation();

        long now = System.currentTimeMillis();
        if (active.isEmpty() && now - exampleChanged > 1200) {
            example = (example + 1) % EXAMPLES.length;
            exampleChanged = now;
        }
    }

    private void check(ItemStack stack, Set<Item> seen, List<String> out, net.minecraft.entity.player.ItemCooldownManager manager) {
        if (stack.isEmpty() || !seen.add(stack.getItem())) return;
        if (!manager.isCoolingDown(stack)) return;
        String id = Registries.ITEM.getId(stack.getItem()).toString();
        float progress = manager.getCooldownProgress(stack, 0f);
        items.put(id, stack.getItem());
        timers.computeIfAbsent(id, k -> new Timer(progress)).update(progress);
        out.add(id);
    }

    @Override
    protected List<String> rows() {
        return active;
    }

    @Override
    protected String title() {
        return "Cooldowns";
    }

    private Item item(String id) {
        return id.equals(EXAMPLE) ? EXAMPLES[example] : items.getOrDefault(id, Items.BARRIER);
    }

    private float progress(String id) {
        if (id.equals(EXAMPLE)) return 0.45f;
        if (mc.player == null) return 0f;
        return mc.player.getItemCooldownManager().getCooldownProgress(item(id).getDefaultStack(), 0f);
    }

    private String timer(String id) {
        if (id.equals(EXAMPLE)) return "0:07";
        Timer t = timers.get(id);
        int s = t == null ? 0 : t.seconds(progress(id));
        if (s < 0) return "...";
        return String.format("%d:%02d", s / 60, s % 60);
    }

    @Override
    protected float rowWidth(String id) {
        return 12f + HudKit.width(item(id).getDefaultStack().getName().getString(), HudKit.TEXT) + 14f
                + HudKit.width("0:00", HudKit.SMALL);
    }

    @Override
    protected void drawRow(DrawContext context, String id, float x, float cy, float w, float a) {
        ItemStack stack = item(id).getDefaultStack();
        float size = 16f * ITEM_SCALE;
        float iy = cy - size / 2f;
        if (ItemRender.needsContextRender(stack)) ItemRender.drawItemWithContext(context, stack, x - 0.5f, iy, ITEM_SCALE, a);
        else ItemRender.drawItem(stack, x - 0.5f, iy, ITEM_SCALE, a);

        HudKit.draw(stack.getName().getString(), x + 12f, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(a));
        HudKit.drawRight(timer(id), x + w, HudKit.ty(cy, HudKit.SMALL), HudKit.SMALL, HudKit.muted(a));
        HudKit.progress(x + 12f, cy + HudKit.ROW / 2f - 1.5f, w - 12f, progress(id), a);
    }
}
