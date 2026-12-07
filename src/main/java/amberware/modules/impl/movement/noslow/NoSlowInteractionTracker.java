package amberware.modules.impl.movement.noslow;

import amberware.events.api.EventHandler;
import amberware.events.api.EventManager;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.WorldChangeEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.consume.UseAction;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;

public final class NoSlowInteractionTracker {
    public record Interaction(Hand hand, UseAction action) {
    }

    private static final NoSlowInteractionTracker INSTANCE = new NoSlowInteractionTracker();
    private static volatile Interaction currentInteraction;
    private static boolean doNotHandle;

    static {
        EventManager.register(INSTANCE);
    }

    private NoSlowInteractionTracker() {
    }

    public static void init() {
    }

    public static Interaction currentInteraction() {
        return currentInteraction;
    }

    public static boolean isBlocking() {
        Interaction interaction = currentInteraction;
        return interaction != null && interaction.action() == UseAction.BLOCK;
    }

    public static boolean isMainHand() {
        Interaction interaction = currentInteraction;
        return interaction != null && interaction.hand() == Hand.MAIN_HAND;
    }

    public static Hand blockingHand() {
        Interaction interaction = currentInteraction;
        return interaction != null && interaction.action() == UseAction.BLOCK ? interaction.hand() : null;
    }

    public static void untracked(Runnable block) {
        doNotHandle = true;
        try {
            block.run();
        } catch (Throwable t) {
            System.err.println("An error occurred while executing untracked block in NoSlow");
            t.printStackTrace();
        } finally {
            doNotHandle = false;
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (doNotHandle || !event.isSend()) return;
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;

        if (event.getPacket() instanceof PlayerActionC2SPacket packet) {
            if (packet.getAction() == PlayerActionC2SPacket.Action.RELEASE_USE_ITEM
                    || packet.getAction() == PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND) {
                currentInteraction = null;
            }
        } else if (event.getPacket() instanceof PlayerInteractItemC2SPacket packet) {
            if (packet.getHand() == null) return;
            UseAction action = player.getStackInHand(packet.getHand()).getUseAction();
            currentInteraction = action == UseAction.NONE ? null : new Interaction(packet.getHand(), action);
        } else if (event.getPacket() instanceof UpdateSelectedSlotC2SPacket) {
            Interaction interaction = currentInteraction;
            if (interaction != null && interaction.hand() == Hand.MAIN_HAND) {
                currentInteraction = null;
            }
        }
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        currentInteraction = null;
    }
}
