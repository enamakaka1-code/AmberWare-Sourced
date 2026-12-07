package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbBlink;
import amberware.lb.LbSequence;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbTickPacketProcessEvent;
import amberware.modules.impl.combat.velocity.FallDamageTracker;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.s2c.common.KeepAliveS2CPacket;

public class VelocityLag extends VelocityMode {
    private final SliderSettings minLagTime = setting(new SliderSettings("Min Lag Time", "Fewest ticks to hold back incoming packets after a hit.").range(1, 20).setValue(5));
    private final SliderSettings maxLagTime = setting(new SliderSettings("Max Lag Time", "Most ticks to hold back incoming packets after a hit.").range(1, 20).setValue(5));
    private final BooleanSetting jumpReset = setting(new BooleanSetting("Lag Jump Reset", "Jump when the held knockback is released.").setValue(false));
    private final BooleanSetting considerExplosion = setting(new BooleanSetting("Lag Explosions", "Also lag on knockback from explosions.").setValue(true));

    private volatile boolean shouldLag;
    private volatile int lagTicks;
    private volatile boolean shouldJump;

    public VelocityLag(ModeGroup group) {
        super(group, "Lag");
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;
        if (VelocityUtil.isLocalPlayerVelocity(event.getPacket(), considerExplosion.isValue())) {
            lagTicks = VelocityUtil.randomInt(minLagTime, maxLagTime);
            shouldLag = true;
        }
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (paused()) return;
        if (!shouldLag || event.isOutgoing() || event.getPacket() instanceof KeepAliveS2CPacket) {
            return;
        }

        event.setAction(LbBlink.Action.QUEUE);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (paused()) return;
        if (shouldLag) {
            lagTicks--;
        }
    }

    @EventHandler
    public void onTickPacketProcess(LbTickPacketProcessEvent event) {
        if (paused()) return;
        if (shouldLag && lagTicks <= 0) {
            shouldLag = false;
            lagTicks = 0;
            LbBlink.flush(false);
            shouldJump = true;
            LbSequence.start(this, s -> {
                s.waitTicks(2);
                shouldJump = false;
            });
        }
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (jumpReset.isValue() && shouldJump && player.isOnGround() && player.isSprinting()) {
            if (FallDamageTracker.isCurrentFallDamage()) {
                shouldJump = false;
                return;
            }

            event.setJump(true);
            shouldJump = false;
        }
    }

    @Override
    public void disable() {
        shouldLag = false;
        lagTicks = 0;
    }
}
