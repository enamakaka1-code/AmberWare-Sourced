package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class VelocityDexland extends VelocityMode {
    private final SliderSettings hReduce = setting(new SliderSettings("H Reduce", "Sideways speed kept on a working attack.").range(0f, 1f).setValue(0.3f));
    private final SliderSettings times = setting(new SliderSettings("Attacks To Work", "Every this many attacks the knockback is reduced.").range(1, 10).setValue(4));

    private long lastAttackTime;
    public int count;

    public VelocityDexland(ModeGroup group) {
        super(group, "Dexland");
    }

    @EventHandler
    public void onAttack(LbAttackEntityEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player.hurtTime > 0 && ++count % Math.max(1, Math.round(times.getValue())) == 0
                && System.currentTimeMillis() - lastAttackTime <= 8000) {
            Vec3d velocity = player.getVelocity();
            player.setVelocity(velocity.x * hReduce.getValue(), velocity.y, velocity.z * hReduce.getValue());
        }

        lastAttackTime = System.currentTimeMillis();
    }
}
