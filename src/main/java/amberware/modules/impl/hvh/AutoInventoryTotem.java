package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

public class AutoInventoryTotem extends ModuleStructure {
    private static final int OFFHAND_BUTTON = 40;
    private static final int MAIN_INVENTORY_END = 36;

    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait after a swap before the next one").range(0, 10).setValue(1f);
    private final SliderSettings openDelay = new SliderSettings("Open Delay", "Ticks to wait after a screen opens before the first swap").range(0, 10).setValue(0f);

    private int cooldown;
    private int openTicks;
    private Screen lastScreen;

    public AutoInventoryTotem() {
        super("AutoInventoryTotem", "Puts a totem in your offhand while any inventory is open", ModuleCategory.HVH);
        setSection("Player");
        settings(delay, openDelay);
    }

    @Override
    public void activate() {
        cooldown = 0;
        openTicks = 0;
        lastScreen = null;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.interactionManager == null) return;
        if (cooldown > 0) cooldown--;

        Screen screen = mc.currentScreen;
        if (screen != lastScreen) {
            lastScreen = screen;
            openTicks = 0;
        } else {
            openTicks++;
        }

        if (!(screen instanceof HandledScreen<?>) || screen instanceof CreativeInventoryScreen) return;
        if (cooldown > 0 || openTicks < openDelay.getInt()) return;
        if (mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;

        ScreenHandler handler = mc.player.currentScreenHandler;
        if (handler == null || !handler.getCursorStack().isEmpty()) return;

        Slot totem = findTotem(handler);
        if (totem == null) return;

        mc.interactionManager.clickSlot(handler.syncId, totem.id, OFFHAND_BUTTON, SlotActionType.SWAP, mc.player);
        cooldown = delay.getInt();
    }

    private Slot findTotem(ScreenHandler handler) {
        Slot hotbar = null;
        for (Slot slot : handler.slots) {
            if (slot.inventory != mc.player.getInventory() || slot.getIndex() >= MAIN_INVENTORY_END) continue;
            if (!slot.getStack().isOf(Items.TOTEM_OF_UNDYING)) continue;
            if (slot.getIndex() >= 9) return slot;
            if (hotbar == null) hotbar = slot;
        }
        return hotbar;
    }
}
