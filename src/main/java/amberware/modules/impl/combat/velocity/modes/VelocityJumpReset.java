package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.combat.velocity.FallDamageTracker;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;

public class VelocityJumpReset extends VelocityMode {
    private final SliderSettings chance = setting(new SliderSettings("Jump Reset Chance", "Chance (%) to jump when you get hit.").range(0f, 100f).setValue(100f));

    public static class JumpByReceivedHits extends ToggleGroup {
        final SliderSettings minHitsUntilJump = setting(new SliderSettings("Min Hits Until Jump", "Fewest hits to take before jumping again.").range(0, 10).setValue(2));
        final SliderSettings maxHitsUntilJump = setting(new SliderSettings("Max Hits Until Jump", "Most hits to take before jumping again.").range(0, 10).setValue(2));

        JumpByReceivedHits(VelocityJumpReset parent) {
            super(parent.getModule(), parent, "Jump By Received Hits", "Only jump after taking a number of hits.", false);
        }
    }

    public static class JumpByDelay extends ToggleGroup {
        final SliderSettings minTicksUntilJump = setting(new SliderSettings("Min Until Jump", "Fewest ticks to wait before jumping again.").range(0, 20).setValue(2));
        final SliderSettings maxTicksUntilJump = setting(new SliderSettings("Max Until Jump", "Most ticks to wait before jumping again.").range(0, 20).setValue(2));

        JumpByDelay(VelocityJumpReset parent) {
            super(parent.getModule(), parent, "Jump By Delay", "Only jump after some ticks have passed.", true);
        }
    }

    private final JumpByReceivedHits jumpByReceivedHits = new JumpByReceivedHits(this);
    private final JumpByDelay jumpByDelay = new JumpByDelay(this);

    private int limitUntilJump;
    private int hitsUntilJump;
    private int ticksUntilJump;

    public VelocityJumpReset(ModeGroup group) {
        super(group, "JumpReset");
        hitsUntilJump = VelocityUtil.randomInt(jumpByReceivedHits.minHitsUntilJump, jumpByReceivedHits.maxHitsUntilJump);
        ticksUntilJump = VelocityUtil.randomInt(jumpByDelay.minTicksUntilJump, jumpByDelay.maxTicksUntilJump);
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;

        if (player.hurtTime != 9 || !player.isOnGround() || !player.isSprinting()
                || FallDamageTracker.isCurrentFallDamage() || !isCooldownOver() || !VelocityUtil.chance(chance.getValue())) {
            updateLimit();
            return;
        }

        event.setJump(true);
        limitUntilJump = 0;

        hitsUntilJump = VelocityUtil.randomInt(jumpByReceivedHits.minHitsUntilJump, jumpByReceivedHits.maxHitsUntilJump);
        ticksUntilJump = VelocityUtil.randomInt(jumpByDelay.minTicksUntilJump, jumpByDelay.maxTicksUntilJump);
    }

    private boolean isCooldownOver() {
        if (jumpByReceivedHits.enabled()) return limitUntilJump >= hitsUntilJump;
        if (jumpByDelay.enabled()) return limitUntilJump >= ticksUntilJump;
        return true;
    }

    private void updateLimit() {
        if (jumpByReceivedHits.enabled()) {
            if (mc.player.hurtTime == 9) {
                limitUntilJump++;
            }
            return;
        }

        limitUntilJump++;
    }
}
