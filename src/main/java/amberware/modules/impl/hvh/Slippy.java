package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PlayerTravelEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class Slippy extends ModuleStructure {
    private final SliderSettings friction = new SliderSettings("Friction",
            "How slippery the ground feels (0.6 is normal, 0.98 is ice, higher slides further)").range(0.6f, 1f).setValue(0.98f);

    private Vec3d before;
    private boolean groundBefore;

    public Slippy() {
        super("Slippy", "Makes every block feel like ice", ModuleCategory.HVH);
        setSection("Movement");
        settings(friction);
    }

    @Override
    public void deactivate() {
        before = null;
    }

    @EventHandler
    public void onTravel(PlayerTravelEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return;

        if (event.isPre()) {
            before = player.getVelocity();
            groundBefore = player.isOnGround();
            return;
        }

        Vec3d start = before;
        before = null;
        if (start == null || !groundBefore || !player.isOnGround()) return;
        if (player.horizontalCollision || player.getAbilities().flying || player.isGliding() || player.hasVehicle()
                || player.isTouchingWater() || player.isInLava()) return;

        float blockSlip = mc.world.getBlockState(player.getVelocityAffectingPos()).getBlock().getSlipperiness();
        float wanted = friction.getValue();
        if (blockSlip >= wanted) return;

        double f0 = blockSlip * 0.91;
        double f1 = wanted * 0.91;
        double accelScale = (f0 * f0 * f0) / (f1 * f1 * f1);

        Vec3d after = player.getVelocity();
        double ax = after.x / f0 - start.x;
        double az = after.z / f0 - start.z;
        double x = (start.x + ax * accelScale) * f1;
        double z = (start.z + az * accelScale) * f1;
        player.setVelocity(x, after.y, z);
    }
}
