package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PlayerTravelEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class Glide extends ModuleStructure {
    private final SliderSettings fallSpeed = new SliderSettings("Fall Speed",
            "Fastest you can fall, in blocks per tick (closer to 0 is slower)").range(-0.5f, 0f).setValue(-0.05f);
    private final BooleanSetting sneakToFall = new BooleanSetting("Sneak To Fall",
            "Falls normally while you hold sneak").setValue(true);

    public Glide() {
        super("Glide", "Falls slowly, like a feather", ModuleCategory.HVH);
        setSection("Movement");
        settings(fallSpeed, sneakToFall);
    }

    @EventHandler
    public void onTravel(PlayerTravelEvent event) {
        if (event.isPre()) return;
        ClientPlayerEntity player = mc.player;
        if (player == null || player.isOnGround()) return;
        if (player.getAbilities().flying || player.isGliding() || player.hasVehicle() || player.isClimbing()
                || player.isTouchingWater() || player.isInLava()) return;
        if (sneakToFall.isValue() && mc.options.sneakKey.isPressed()) return;

        Vec3d velocity = player.getVelocity();
        double min = fallSpeed.getValue();
        if (velocity.y < min) player.setVelocity(velocity.x, min, velocity.z);
    }
}
