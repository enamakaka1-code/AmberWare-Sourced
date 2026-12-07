package amberware.modules.impl.movement.fly;

import amberware.events.api.EventHandler;
import amberware.events.api.EventManager;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.lb.LbNet;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.util.Hand;

public final class FlyHotbar {
    public static final int OFFHAND = 40;

    private static final FlyHotbar LISTENER = new FlyHotbar();
    private static boolean registered;

    private static boolean active;
    private static Object requester;
    private static int ticksUntilReset;
    private static int ticksSinceUpdate;
    private static int lastSentSlot = -1;

    private FlyHotbar() {
    }

    public static void init() {
        if (registered) return;
        registered = true;
        EventManager.register(LISTENER);
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public static int findSlot(Item item) {
        var player = mc().player;
        if (player == null) return -1;
        if (player.getOffHandStack().isOf(item)) return OFFHAND;
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }

    public static Hand useHand(int slot) {
        return slot == OFFHAND ? Hand.OFF_HAND : Hand.MAIN_HAND;
    }

    public static void selectSlotSilently(Object requester, int slot, int ticksUntilReset) {
        if (slot < 0 || slot > 8 || mc().player == null) return;
        init();
        FlyHotbar.active = true;
        FlyHotbar.requester = requester;
        FlyHotbar.ticksUntilReset = ticksUntilReset;
        FlyHotbar.ticksSinceUpdate = 0;
        int serverSlot = lastSentSlot >= 0 ? lastSentSlot : mc().player.getInventory().getSelectedSlot();
        if (serverSlot != slot) LbNet.send(new UpdateSelectedSlotC2SPacket(slot));
    }

    public static void resetSlot(Object requester) {
        if (active && FlyHotbar.requester == requester) reset();
    }

    private static void reset() {
        active = false;
        requester = null;
        var player = mc().player;
        if (player == null || mc().getNetworkHandler() == null) return;
        int clientSlot = player.getInventory().getSelectedSlot();
        if (lastSentSlot != clientSlot) LbNet.send(new UpdateSelectedSlotC2SPacket(clientSlot));
    }

    public static void useItem(Hand hand, float yaw, float pitch) {
        MinecraftClient mc = mc();
        if (mc.world == null || mc.interactionManager == null || mc.player == null) return;
        mc.interactionManager.sendSequencedPacket(mc.world, sequence -> new PlayerInteractItemC2SPacket(hand, sequence, yaw, pitch));
    }

    public static void useSlot(Object requester, int slot, int ticksUntilReset, float yaw, float pitch) {
        selectSlotSilently(requester, slot, ticksUntilReset);
        useItem(useHand(slot), yaw, pitch);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (!active) return;
        if (++ticksSinceUpdate >= ticksUntilReset) reset();
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() && !event.isCancelled() && event.getPacket() instanceof UpdateSelectedSlotC2SPacket packet) {
            lastSentSlot = packet.getSelectedSlot();
        } else if (!event.isSend() && !event.isCancelled() && event.getPacket() instanceof UpdateSelectedSlotS2CPacket packet) {
            lastSentSlot = packet.slot();
        }
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        active = false;
        requester = null;
        lastSentSlot = -1;
    }
}
