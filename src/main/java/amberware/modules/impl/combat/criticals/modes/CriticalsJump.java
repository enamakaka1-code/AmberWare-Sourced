package amberware.modules.impl.combat.criticals.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbModules;
import amberware.lb.LbTargets;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.mixin.lb.criticals.LbCritLivingEntityAccessor;
import amberware.modules.impl.combat.TriggerBot;
import amberware.modules.impl.combat.criticals.Criticals;
import amberware.modules.impl.combat.criticals.FallingPlayer;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;

public class CriticalsJump extends Mode {
    private static final float BASE_JUMP_POWER = 0.42f;
    private static final float DEFAULT_BASE_GRAVITY = 0.08f;

    private final Criticals criticals;

    private final SliderSettings height = setting(new SliderSettings("Jump Height", "Upwards speed of the automatic jumps (0.42 is a normal jump)")
            .range(0.1f, BASE_JUMP_POWER).setValue(BASE_JUMP_POWER));

    private final SliderSettings range = setting(new SliderSettings("Jump Range", "Only jumps while an enemy is this close")
            .range(1f, 6f).setValue(4f));

    private final BooleanSetting optimizeForCooldown = setting(new BooleanSetting("Optimize For Cooldown",
            "Skips a jump when your attack cooldown would not be ready before you land").setValue(true));

    private final BooleanSetting checkKillaura = setting(new BooleanSetting("Check Aura",
            "Only jumps while Aura is on").setValue(false));
    private final BooleanSetting checkAutoClicker = setting(new BooleanSetting("Check Auto Clicker",
            "Only jumps while an auto clicker (TriggerBot) is on").setValue(false));
    private final BooleanSetting canBeSeen = setting(new BooleanSetting("Can Be Seen",
            "Only jumps for enemies you have a line of sight to").setValue(true));

    private boolean adjustNextJump = false;

    public CriticalsJump(Criticals module, ModeGroup group) {
        super(group, "Jump");
        this.criticals = module;
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (!shouldOperate()) {
            return;
        }

        if (!criticals.allowsCriticalHit(true)) {
            return;
        }

        if (optimizeForCooldown.isValue() && shouldWaitForJump(BASE_JUMP_POWER)) {
            return;
        }

        ClientPlayerEntity player = mc.player;
        double maxSq = range.getValue() * range.getValue();
        boolean enemyFound = false;
        for (Entity entity : mc.world.getEntities()) {
            if (!LbTargets.shouldBeAttacked(entity) || LbTargets.squaredBoxedDistance(entity) > maxSq) continue;
            if (canBeSeen.isValue() && !player.canSee(entity)) continue;
            enemyFound = true;
            break;
        }

        if (enemyFound && player.isOnGround()) {
            event.setJump(true);
            adjustNextJump = true;
        }
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        boolean isJumpNormal = event.getMotion() == BASE_JUMP_POWER;

        if (isJumpNormal && adjustNextJump) {
            event.setMotion(height.getValue());
            adjustNextJump = false;
        }
    }

    @Override
    public void disable() {
        adjustNextJump = false;
    }

    public boolean shouldWaitForCrit(boolean ignoreState) {
        ClientPlayerEntity player = mc.player;
        if (player == null) {
            return false;
        }

        if (!shouldOperate() && !ignoreState) {
            return false;
        }

        if (player.isGliding()) {
            return false;
        }

        if (!criticals.allowsCriticalHit(true)) {
            return false;
        }

        boolean onGround = player.isOnGround();
        boolean isJumping = player.input.playerInput.jump() || adjustNextJump;

        if (onGround && !isJumping) {
            return false;
        }

        float nextPossibleCrit = calculateTicksUntilNextCrit();

        if (!onGround && player.getVelocity().y <= 0.0) {
            if (player.fallDistance > 0.0 && player.getAttackCooldownProgress(0.5f) > 0.9f) {
                return false;
            }

            Integer collision = FallingPlayer.fromPlayer(player).findCollision((int) (nextPossibleCrit + 1.0f));
            return collision == null || collision >= (int) nextPossibleCrit;
        }

        double initialMotionY = onGround ? height.getValue() : player.getVelocity().y;
        double gravity = 0.08;
        float ticksTillFall = (float) (initialMotionY / gravity);
        float ticksTillCrit = Math.max(nextPossibleCrit, ticksTillFall);

        FallingPlayer simulatedFallingPlayer;
        if (onGround) {
            simulatedFallingPlayer = new FallingPlayer(
                    player,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    player.getVelocity().x,
                    player.getVelocity().y + initialMotionY,
                    player.getVelocity().z,
                    player.getYaw()
            );
        } else {
            simulatedFallingPlayer = FallingPlayer.fromPlayer(player);
        }

        Integer collision = simulatedFallingPlayer.findCollision((int) (ticksTillCrit + 5.0f));
        if (collision != null && collision < (int) ticksTillFall) {
            return false;
        }

        return true;
    }

    private float calculateTicksUntilNextCrit() {
        ClientPlayerEntity player = mc.player;
        float durationToWait = player.getAttackCooldownProgressPerTick() * 0.9f - 0.5f;
        float waitedDuration = ((LbCritLivingEntityAccessor) player).amberware$critTicksSinceLastAttack();

        return Math.max(durationToWait - waitedDuration, 0.0f);
    }

    public boolean shouldWaitForJump(float initialMotion) {
        ClientPlayerEntity player = mc.player;
        if (player == null || !criticals.allowsCriticalHit(true) || !isActive()) {
            return false;
        }

        float ticksTillFall = initialMotion / DEFAULT_BASE_GRAVITY;
        float nextPossibleCrit = calculateTicksUntilNextCrit();

        Integer ticksTillNextOnGround = new FallingPlayer(
                player,
                player.getX(),
                player.getY(),
                player.getZ(),
                player.getVelocity().x,
                player.getVelocity().y + initialMotion,
                player.getVelocity().z,
                player.getYaw()
        ).findCollision((int) (ticksTillFall * 3.0f));

        if (ticksTillNextOnGround == null) {
            ticksTillNextOnGround = (int) ticksTillFall * 2;
        }

        if (ticksTillNextOnGround + ticksTillFall < nextPossibleCrit) {
            return false;
        }

        return ticksTillFall + 1.0f < nextPossibleCrit;
    }

    private boolean shouldOperate() {
        if (!criticals.running()) {
            return false;
        }

        if (!checkKillaura.isValue() && !checkAutoClicker.isValue()) {
            return true;
        }

        return (LbTargets.auraRunning() && checkKillaura.isValue())
                || ((LbModules.isOn("AutoClicker") || LbModules.isOn(TriggerBot.class)) && checkAutoClicker.isValue());
    }
}
