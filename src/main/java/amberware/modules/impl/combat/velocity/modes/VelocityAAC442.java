package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class VelocityAAC442 extends VelocityMode {
    private final SliderSettings reduce = setting(new SliderSettings("AAC Reduce", "Sideways speed kept each tick while hurt in the air.").range(0f, 1f).setValue(0.62f));

    public VelocityAAC442(ModeGroup group) {
        super(group, "AAC4.4.2");
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player.hurtTime > 0 && !player.isOnGround()) {
            Vec3d velocity = player.getVelocity();
            player.setVelocity(velocity.x * reduce.getValue(), velocity.y, velocity.z * reduce.getValue());
        }
    }
}
