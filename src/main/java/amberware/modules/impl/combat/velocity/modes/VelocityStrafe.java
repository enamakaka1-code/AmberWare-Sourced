package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbRotations;
import amberware.lb.LbTargets;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;

public class VelocityStrafe extends VelocityMode {
    private final SliderSettings delay = setting(new SliderSettings("Strafe Delay", "Ticks after the hit before the knockback is redirected.").range(0, 10).setValue(2));
    private final SliderSettings strength = setting(new SliderSettings("Strafe Strength", "Speed multiplier for the redirected knockback.").range(0.1f, 2f).setValue(1f));

    public static class OnlyFacing extends ToggleGroup {
        final SliderSettings range = setting(new SliderSettings("Facing Range", "How far away the enemy you look at may be.").range(0.1f, 6f).setValue(3.5f));

        OnlyFacing(VelocityStrafe parent) {
            super(parent.getModule(), parent, "Only Facing", "Only redirect while you look at an enemy.", false);
        }
    }

    private final OnlyFacing onlyFacing = new OnlyFacing(this);
    private final BooleanSetting untilGround = setting(new BooleanSetting("Until Ground", "Keep redirecting your movement until you land.").setValue(false));

    private volatile boolean applyStrafe;
    private volatile boolean shouldStrafe;

    public VelocityStrafe(ModeGroup group) {
        super(group, "Strafe");
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (paused() || !onlyFacing.enabled()) return;
        float range = onlyFacing.range.getValue();
        LivingEntity target = LbTargets.findEnemy(range);
        if (target == null) return;

        shouldStrafe = VelocityUtil.isLookingAtEntity(target, range, LbRotations.serverYaw(), LbRotations.serverPitch()) != null;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;

        if (VelocityUtil.isLocalPlayerVelocity(event.getPacket())) {
            if (onlyFacing.enabled() && !shouldStrafe) {
                return;
            }

            later(Math.round(delay.getValue()), () -> {
                ClientPlayerEntity player = mc.player;
                if (player == null) return;

                player.setVelocity(LbMove.withStrafe(player.getVelocity(), LbMove.horizontalSpeed(player) * strength.getValue()));

                if (untilGround.isValue()) {
                    applyStrafe = true;
                }
            });
        }
    }

    @EventHandler
    public void onMove(LbPlayerMoveEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player.isOnGround()) {
            applyStrafe = false;
        } else if (applyStrafe) {
            event.setMovement(LbMove.withStrafe(event.getMovement(), LbMove.horizontalSpeed(player) * strength.getValue()));
        }
    }
}
