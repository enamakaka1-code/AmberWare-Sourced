package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.inventory.InventoryUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;

public class ElytraBounce extends ModuleStructure {
    private final BooleanSetting lockPitch = new BooleanSetting("Lock Pitch",
            "Holds your camera pitch at the value below while bouncing").setValue(true);
    private final SliderSettings pitch = new SliderSettings("Pitch",
            "Pitch to hold while bouncing (higher looks further down)").range(0, 90).setValue(85)
            .visible(lockPitch::isValue);
    private final BooleanSetting autoSprint = new BooleanSetting("Auto Sprint",
            "Keeps you sprinting while bouncing").setValue(true);
    private final BooleanSetting autoJump = new BooleanSetting("Auto Jump",
            "Jumps automatically whenever you land").setValue(true);

    public ElytraBounce() {
        super("ElytraBounce", "Bounces along flat ground with your elytra at high speed", ModuleCategory.HVH);
        setSection("Flight");
        settings(lockPitch, pitch, autoSprint, autoJump);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.getNetworkHandler() == null) return;
        if (!InventoryUtils.hasElytra() || !mc.options.forwardKey.isPressed()) return;
        if (player.hasVehicle() || player.getAbilities().flying || player.isTouchingWater() || player.isInLava()) return;

        if (autoSprint.isValue()) player.setSprinting(true);
        if (lockPitch.isValue()) player.setPitch(pitch.getValue());
        if (autoJump.isValue() && player.isOnGround()) player.jump();

        if (!player.isGliding()) {
            mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
            player.startGliding();
        }
    }
}
