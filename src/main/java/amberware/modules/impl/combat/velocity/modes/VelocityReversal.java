package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class VelocityReversal extends VelocityMode {
    private final SliderSettings delay = setting(new SliderSettings("Reversal Delay", "Ticks after the hit before your velocity is reversed.").range(1, 5).setValue(2));
    private final SliderSettings xModifier = setting(new SliderSettings("X Modifier", "How much of the X velocity is reversed.").range(0f, 1f).setValue(0.5f));
    private final SliderSettings zModifier = setting(new SliderSettings("Z Modifier", "How much of the Z velocity is reversed.").range(0f, 1f).setValue(0.5f));
    private final BooleanSetting onlyMoving = setting(new BooleanSetting("Reversal Only Moving", "Only reverse while you press movement keys.").setValue(false));

    private volatile boolean handlingVelocity;
    private int velocityTicks;

    public VelocityReversal(ModeGroup group) {
        super(group, "Reversal");
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;
        if (!VelocityUtil.isLocalPlayerVelocity(event.getPacket())) {
            return;
        }

        if (onlyMoving.isValue() && !LbMove.moving()) {
            return;
        }

        reset();
        handlingVelocity = true;
    }

    @EventHandler
    public void onPlayerTick(LbPlayerTickEvent event) {
        if (paused() || !handlingVelocity) return;
        ClientPlayerEntity player = mc.player;

        if (player.getVelocity().lengthSquared() == 0.0) {
            reset();
        } else if (velocityTicks++ >= Math.round(delay.getValue())) {
            Vec3d velocity = player.getVelocity();
            player.setVelocity(velocity.x * -xModifier.getValue(), velocity.y, velocity.z * -zModifier.getValue());
            reset();
        }
    }

    private void reset() {
        velocityTicks = 0;
        handlingVelocity = false;
    }
}
