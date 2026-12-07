package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.lb.DirectionalInput;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class InstantStop extends ModuleStructure {
    private final BooleanSetting onGroundOnly = new BooleanSetting("On Ground Only",
            "Only stops you while standing on the ground, not mid-air").setValue(true);

    public InstantStop() {
        super("InstantStop", "Stops you instantly when you let go of the movement keys", ModuleCategory.HVH);
        setSection("Movement");
        settings(onGroundOnly);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || player.getAbilities().flying || player.isGliding() || player.hasVehicle()) return;
        if (DirectionalInput.keys().isMoving()) return;
        if (onGroundOnly.isValue() && !player.isOnGround()) return;

        Vec3d velocity = player.getVelocity();
        if (velocity.x == 0 && velocity.z == 0) return;
        player.setVelocity(0, velocity.y, 0);
    }
}
