package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.modules.module.setting.implement.TextSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public class AutoWasp extends ModuleStructure {
    private final TextSetting targetName = new TextSetting("Target Name",
            "Player to follow; leave empty to follow the nearest player").setText("").setMax(16);
    private final SliderSettings range = new SliderSettings("Range",
            "How far away a target can be, in blocks").range(8, 256).setValue(128);
    private final SliderSettings speed = new SliderSettings("Speed",
            "Flying speed towards the target, in blocks per tick").range(0.5f, 5f).setValue(1.8f);
    private final SliderSettings followDistance = new SliderSettings("Follow Distance",
            "Stops pushing once you are this close").range(0f, 10f).setValue(2f);
    private final SliderSettings heightOffset = new SliderSettings("Height Offset",
            "Aims this many blocks above the target").range(-5f, 10f).setValue(2f);
    private final BooleanSetting rotate = new BooleanSetting("Rotate",
            "Turns your camera to face the target").setValue(true);

    public AutoWasp() {
        super("AutoWasp", "Follows a player with your elytra", ModuleCategory.HVH);
        setSection("Flight");
        settings(targetName, range, speed, followDistance, heightOffset, rotate);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || !player.isGliding()) return;

        PlayerEntity target = findTarget();
        if (target == null) return;

        Vec3d goal = target.getEntityPos().add(0, heightOffset.getValue(), 0);
        Vec3d diff = goal.subtract(player.getEntityPos());
        double dist = diff.length();

        if (rotate.isValue()) {
            Vec3d look = target.getEyePos().subtract(player.getEyePos());
            double flat = Math.sqrt(look.x * look.x + look.z * look.z);
            player.setYaw((float) Math.toDegrees(Math.atan2(look.z, look.x)) - 90f);
            player.setPitch(MathHelper.clamp((float) -Math.toDegrees(Math.atan2(look.y, flat)), -90f, 90f));
        }

        if (dist <= followDistance.getValue()) {
            player.setVelocity(target.getVelocity());
            return;
        }
        double s = Math.min(speed.getValue(), dist);
        player.setVelocity(diff.normalize().multiply(s));
    }

    private PlayerEntity findTarget() {
        String name = targetName.getText();
        if (name == null || name.isBlank()) return HvhUtil.nearestEnemy(range.getValue());

        double maxSq = range.getValue() * range.getValue();
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || !p.isAlive()) continue;
            if (p.getName().getString().equalsIgnoreCase(name.trim()) && mc.player.squaredDistanceTo(p) <= maxSq) return p;
        }
        return null;
    }
}
