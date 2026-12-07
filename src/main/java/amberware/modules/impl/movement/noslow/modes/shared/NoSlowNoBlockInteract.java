package amberware.modules.impl.movement.noslow.modes.shared;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbModule;
import amberware.lb.LbNode;
import amberware.lb.ToggleGroup;
import net.minecraft.item.consume.UseAction;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.util.math.BlockPos;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public class NoSlowNoBlockInteract extends ToggleGroup {
    private final BooleanSupplier gate;
    private final Predicate<UseAction> actionFilter;

    public NoSlowNoBlockInteract(LbModule module, LbNode parent, String name, BooleanSupplier gate,
                                 Predicate<UseAction> actionFilter) {
        super(module, parent, name, "Cancels block clicks on air while using the item.", true);
        this.gate = gate;
        this.actionFilter = actionFilter;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() || mc.player == null || mc.world == null || !gate.getAsBoolean()) return;

        if (event.getPacket() instanceof PlayerInteractBlockC2SPacket packet) {
            UseAction useAction = mc.player.getStackInHand(packet.getHand()).getUseAction();
            BlockPos blockPos = packet.getBlockHitResult().getBlockPos();

            if (!mc.world.getBlockState(blockPos).isAir()) {
                return;
            }

            if (actionFilter.test(useAction)) {
                event.cancel();
            }
        }
    }
}
