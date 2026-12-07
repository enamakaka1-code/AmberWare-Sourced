package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.combat.velocity.FallDamageTracker;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public class VelocityIntave extends VelocityMode {
    public static class ReduceOnAttack extends ToggleGroup {
        private final VelocityIntave mode;
        private final SliderSettings reduceFactor = setting(new SliderSettings("Intave Reduce Factor", "Sideways speed kept when you attack while hurt.").range(0.6f, 1f).setValue(0.6f));
        private final SliderSettings minHurtTime = setting(new SliderSettings("Intave Min Hurt Time", "Lowest hurt time at which attacks reduce knockback.").range(1, 10).setValue(5));
        private final SliderSettings maxHurtTime = setting(new SliderSettings("Intave Max Hurt Time", "Highest hurt time at which attacks reduce knockback.").range(1, 10).setValue(7));
        private final SliderSettings lastAttackTimeToReduce = setting(new SliderSettings("Last Attack Time To Reduce", "Only reduce if your last attack was at most this many ms ago.").range(1, 10000).setValue(2000));
        long lastAttackTime;

        ReduceOnAttack(VelocityIntave parent) {
            super(parent.getModule(), parent, "Reduce On Attack", "Reduce knockback when you attack while hurt.", true);
            this.mode = parent;
        }

        @EventHandler
        public void onAttack(LbAttackEntityEvent event) {
            if (mode.paused()) return;
            ClientPlayerEntity player = mc.player;
            if (VelocityUtil.inRange(player.hurtTime, minHurtTime, maxHurtTime)
                    && System.currentTimeMillis() - lastAttackTime <= Math.round(lastAttackTimeToReduce.getValue())) {
                Vec3d velocity = player.getVelocity();
                player.setVelocity(velocity.x * reduceFactor.getValue(), velocity.y, velocity.z * reduceFactor.getValue());
            }
            lastAttackTime = System.currentTimeMillis();
        }
    }

    public static class JumpReset extends ToggleGroup {
        private final VelocityIntave mode;
        private final SliderSettings chance = setting(new SliderSettings("Intave Jump Chance", "Chance (%) to jump while hurt.").range(0f, 100f).setValue(50f));

        public static class Randomize extends ToggleGroup {
            final SliderSettings minDelayTicks = setting(new SliderSettings("Min Jump Delay Ticks", "Fewest ticks between jump checks.").range(0, 10).setValue(0));
            final SliderSettings maxDelayTicks = setting(new SliderSettings("Max Jump Delay Ticks", "Most ticks between jump checks.").range(0, 10).setValue(5));

            Randomize(JumpReset parent) {
                super(parent.getModule(), parent, "Randomize", "Only check for a jump every few ticks.", false);
            }
        }

        private final Randomize randomize;
        private int currentDelay;
        private int delayCounter;

        JumpReset(VelocityIntave parent) {
            super(parent.getModule(), parent, "Intave Jump Reset", "Jump when you get hit to cut knockback.", true);
            this.mode = parent;
            this.randomize = new Randomize(this);
        }

        @EventHandler
        public void onMovementInput(LbMovementInputEvent event) {
            if (mode.paused()) return;
            ClientPlayerEntity player = mc.player;
            boolean shouldJump = ThreadLocalRandom.current().nextInt(100) < chance.getValue()
                    && player.hurtTime > 5
                    && !FallDamageTracker.isCurrentFallDamage();
            boolean canJump = player.isOnGround() && !(mc.currentScreen instanceof InventoryScreen);
            boolean shouldFinallyJump = shouldJump && canJump;

            if (randomize.enabled()) {
                delayCounter++;

                if (delayCounter >= currentDelay) {
                    if (shouldFinallyJump) event.setJump(true);
                    delayCounter = 0;
                    currentDelay = VelocityUtil.randomInt(randomize.minDelayTicks, randomize.maxDelayTicks);
                }
            } else {
                if (shouldFinallyJump) event.setJump(true);
            }
        }
    }

    private final ReduceOnAttack reduceOnAttack = new ReduceOnAttack(this);
    private final JumpReset jumpReset = new JumpReset(this);

    public VelocityIntave(ModeGroup group) {
        super(group, "Intave");
    }
}
