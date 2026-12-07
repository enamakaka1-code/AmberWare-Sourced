package amberware.modules.impl.movement.inventorymove.features;

import amberware.events.api.EventHandler;
import amberware.events.impl.SetScreenEvent;
import amberware.lb.LbBlink;
import amberware.lb.LbChat;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.inventorymove.InventoryMove;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.gui.screen.ingame.HandledScreen;

public class InventoryMoveBlinkFeature extends ToggleGroup {
    private final SliderSettings maximumTime = setting(new SliderSettings("Maximum Time",
            "Longest time in ms to hold movement back before the inventory is closed.").range(0, 30000).setValue(10000));

    private long chronometer;

    private final InventoryMove inventoryMove;

    public InventoryMoveBlinkFeature(InventoryMove module) {
        super(module, "Blink", "Holds back your movement packets while a container is open.", false);
        this.inventoryMove = module;
        toggle.setVisible(() -> !module.isSafe());
    }

    @Override
    protected boolean selected() {
        return super.selected() && !inventoryMove.isSafe();
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (mc.currentScreen instanceof HandledScreen<?> && event.isOutgoing()) {
            event.setAction(InventoryMove.isC2SContainerPacket(event.getPacket()) ? LbBlink.Action.PASS : LbBlink.Action.QUEUE);
        }
    }

    @EventHandler
    public void onScreen(SetScreenEvent event) {
        if (event.getScreen() instanceof HandledScreen<?>) {
            chronometer = System.currentTimeMillis();

            LbChat.notify("InventoryMove", "You are now lagging for " + formatAsTime(maximumTime.getInt()) + ".");
        }
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (mc.currentScreen instanceof HandledScreen<?> && System.currentTimeMillis() - chronometer >= maximumTime.getInt()) {
            mc.player.closeHandledScreen();
            LbChat.notify("InventoryMove", "You are no longer lagging and we closed your screen.");
        }
    }

    private static String formatAsTime(int ms) {
        if (ms % 1000 == 0) return (ms / 1000) + "s";
        return String.format(java.util.Locale.ROOT, "%.1fs", ms / 1000f);
    }
}
