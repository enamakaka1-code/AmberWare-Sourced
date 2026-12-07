package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.HandledScreenEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.slot.Slot;

public class HoverTotem extends ModuleStructure {
    private static final int OFFHAND_BUTTON = 40;
    private static final int OFFHAND_SCREEN_SLOT = 45;

    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait after a swap before the next one").range(0, 10).setValue(2f);

    private int cooldown;

    public HoverTotem() {
        super("HoverTotem", "Hover a totem in your inventory to put it in your offhand", ModuleCategory.HVH);
        setSection("Player");
        settings(delay);
    }

    @Override
    public void activate() {
        cooldown = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (cooldown > 0) cooldown--;
    }

    @EventHandler
    public void onScreen(HandledScreenEvent event) {
        if (mc.player == null || mc.interactionManager == null || cooldown > 0) return;
        if (!(mc.currentScreen instanceof InventoryScreen)) return;
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler) return;
        if (!mc.player.playerScreenHandler.getCursorStack().isEmpty()) return;
        if (mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;

        Slot slot = event.getSlotHover();
        if (slot == null || slot.id == OFFHAND_SCREEN_SLOT || slot.inventory != mc.player.getInventory()) return;
        if (!slot.getStack().isOf(Items.TOTEM_OF_UNDYING)) return;

        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot.id, OFFHAND_BUTTON, SlotActionType.SWAP, mc.player);
        cooldown = delay.getInt();
    }
}
