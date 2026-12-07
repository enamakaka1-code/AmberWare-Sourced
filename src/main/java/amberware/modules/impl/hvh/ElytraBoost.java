package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class ElytraBoost extends ModuleStructure {
    private final SliderSettings acceleration = new SliderSettings("Speed",
            "Velocity added per tick along where you look, in blocks per tick").range(0.01f, 0.5f).setValue(0.05f);
    private final SliderSettings maxSpeed = new SliderSettings("Max Speed",
            "Stops boosting once you are this fast, in blocks per tick").range(0.5f, 5f).setValue(2f);

    public ElytraBoost() {
        super("ElytraBoost", "Speeds up your elytra flight without fireworks", ModuleCategory.HVH);
        setSection("Flight");
        settings(acceleration, maxSpeed);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || !player.isGliding() || !mc.options.forwardKey.isPressed()) return;

        Vec3d velocity = player.getVelocity();
        double cap = maxSpeed.getValue();
        if (velocity.length() >= cap) return;

        Vec3d boosted = velocity.add(player.getRotationVector().multiply(acceleration.getValue()));
        if (boosted.length() > cap) boosted = boosted.normalize().multiply(cap);
        player.setVelocity(boosted);
    }
}
