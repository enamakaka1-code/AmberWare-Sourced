package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

public class Offhand extends ModuleStructure {
    private static final int OFFHAND_BUTTON = 40;

    private final SelectSetting mode = new SelectSetting("Item", "What to hold while your health is fine")
            .value("Totem", "Crystal", "Gapple")
            .selected("Totem");
    private final SliderSettings health = new SliderSettings("Totem Health", "At this health and absorption or less it always holds a totem")
            .range(1f, 36f).setValue(14f);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait after a swap before the next one").range(0, 10).setValue(1f);

    private int cooldown;

    public Offhand() {
        super("Offhand", "Keeps a totem, crystals or a gapple in your offhand instantly", ModuleCategory.HVH);
        setSection("Player");
        settings(mode, health, delay);
    }

    @Override
    public void activate() {
        cooldown = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.interactionManager == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (mc.currentScreen != null && !(mc.currentScreen instanceof InventoryScreen)) return;
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler) return;
        if (!mc.player.playerScreenHandler.getCursorStack().isEmpty()) return;

        Item wanted = wantedItem();
        if (mc.player.getOffHandStack().isOf(wanted)) return;

        int slot = inventorySlot(wanted);
        if (slot == -1 && wanted != Items.TOTEM_OF_UNDYING) {
            wanted = Items.TOTEM_OF_UNDYING;
            if (mc.player.getOffHandStack().isOf(wanted)) return;
            slot = inventorySlot(wanted);
        }
        if (slot == -1) return;

        int screenSlot = slot < 9 ? 36 + slot : slot;
        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, screenSlot, OFFHAND_BUTTON, SlotActionType.SWAP, mc.player);
        cooldown = delay.getInt();
    }

    private Item wantedItem() {
        float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (hp <= health.getValue() || mode.isSelected("Totem")) return Items.TOTEM_OF_UNDYING;
        if (mode.isSelected("Crystal")) return Items.END_CRYSTAL;
        return mc.player.getInventory().count(Items.ENCHANTED_GOLDEN_APPLE) > 0 ? Items.ENCHANTED_GOLDEN_APPLE : Items.GOLDEN_APPLE;
    }

    private int inventorySlot(Item item) {
        for (int i = 9; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }
}
