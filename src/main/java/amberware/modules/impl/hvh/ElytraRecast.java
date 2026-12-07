package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.util.inventory.InventoryUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;

public class ElytraRecast extends ModuleStructure {
    private final BooleanSetting requireJump = new BooleanSetting("Require Jump Key",
            "Only reopens the elytra while you hold the jump key").setValue(false);

    public ElytraRecast() {
        super("ElytraRecast", "Reopens your elytra instantly so gliding never stops", ModuleCategory.HVH);
        setSection("Flight");
        settings(requireJump);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.getNetworkHandler() == null) return;
        if (player.isOnGround() || player.isGliding() || player.hasVehicle() || player.getAbilities().flying) return;
        if (player.isTouchingWater() || player.isInLava() || player.isClimbing()) return;
        if (!InventoryUtils.hasElytra()) return;
        if (requireJump.isValue() && !mc.options.jumpKey.isPressed()) return;

        if (player.checkGliding()) {
            mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
        }
    }
}
