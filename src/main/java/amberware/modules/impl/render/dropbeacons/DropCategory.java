package amberware.modules.impl.render.dropbeacons;

import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;

public enum DropCategory {
    NETHERITE("Netherite", 0xFFA47CFF),
    DIAMOND("Diamond", 0xFF4FE3FF),
    TOTEM("Totems", 0xFFFFD23F),
    ELYTRA("Elytra", 0xFFB8C6FF),
    SHULKER("Shulkers", 0xFFD07DFF),
    GOLDEN_APPLE("Golden apples", 0xFFFFB13B),
    PEARL("Pearls", 0xFF2FD3A8),
    ENCHANTED("Enchanted", 0xFFFF6BE8),
    ORE("Ores & ingots", 0xFF5CFF8A),
    OTHER("Everything else", 0xFFFFFFFF);

    public final String label;
    public final int color;

    DropCategory(String label, int color) {
        this.label = label;
        this.color = color;
    }

    public static String[] labels() {
        DropCategory[] values = values();
        String[] out = new String[values.length];
        for (int i = 0; i < values.length; i++) out[i] = values[i].label;
        return out;
    }

    public static DropCategory of(ItemStack stack) {
        if (stack.isOf(Items.TOTEM_OF_UNDYING)) return TOTEM;
        if (stack.isOf(Items.ELYTRA)) return ELYTRA;
        if (stack.isOf(Items.GOLDEN_APPLE) || stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) return GOLDEN_APPLE;
        if (stack.isOf(Items.ENDER_PEARL)) return PEARL;
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        if (id.contains("netherite") || id.equals("ancient_debris")) return NETHERITE;
        if (id.contains("diamond")) return DIAMOND;
        if (id.endsWith("shulker_box")) return SHULKER;
        if (stack.hasGlint()) return ENCHANTED;
        if (id.contains("_ore") || id.contains("ingot") || id.contains("emerald") || id.startsWith("raw_")
                || id.equals("lapis_lazuli")) return ORE;
        return OTHER;
    }
}
