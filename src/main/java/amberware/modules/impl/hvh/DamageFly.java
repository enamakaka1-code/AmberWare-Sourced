package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.lb.LbNet;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class DamageFly extends ModuleStructure {
    private final SliderSettings speed = new SliderSettings("Speed",
            "Horizontal speed while boosting, in blocks per tick").range(0.1f, 3f).setValue(1f);
    private final SliderSettings duration = new SliderSettings("Ticks",
            "How many ticks the boost lasts after a hit").range(1, 40).setValue(8);
    private final BooleanSetting vertical = new BooleanSetting("Vertical",
            "Also pushes you up or down along your look pitch").setValue(false);

    private volatile boolean hitPending;
    private int boostTicks;

    public DamageFly() {
        super("DamageFly", "Boosts you where you look when you take damage or knockback", ModuleCategory.HVH);
        setSection("Flight");
        settings(speed, duration, vertical);
    }

    @Override
    public void activate() {
        hitPending = false;
        boostTicks = 0;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getType() == PacketEvent.Type.RECEIVE && LbNet.isLocalPlayerVelocity(event.getPacket())) {
            hitPending = true;
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;

        if (hitPending || player.hurtTime == 9) {
            hitPending = false;
            boostTicks = duration.getInt();
        }
        if (boostTicks <= 0) return;
        boostTicks--;

        double s = speed.getValue();
        Vec3d v = player.getVelocity();
        if (vertical.isValue()) {
            player.setVelocity(player.getRotationVector().multiply(s));
        } else {
            double yaw = Math.toRadians(player.getYaw());
            player.setVelocity(-Math.sin(yaw) * s, v.y, Math.cos(yaw) * s);
        }
    }
}
