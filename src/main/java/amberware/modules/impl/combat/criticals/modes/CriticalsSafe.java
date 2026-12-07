package amberware.modules.impl.combat.criticals.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.lb.LbTargets;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.modules.impl.combat.criticals.Criticals;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public class CriticalsSafe extends Mode {
    private static final float CRIT_CHARGE = 0.92f;
    private static final double HIT_REACH = 3.2;

    private final Criticals criticals;

    private final SliderSettings range = setting(new SliderSettings("Crit Range",
            "Only jumps while an enemy you can see and are facing is this close").range(2f, 5f).setValue(3.6f));
    private final BooleanSetting dropSprint = setting(new BooleanSetting("Drop Sprint",
            "Lets go of W while you fall next to them with your hit charged, so the sprint stops and the hit crits (a "
                    + "sprinting hit never does). Off = your W stays, sprint hits stay sprint hits").setValue(true));
    private final BooleanSetting onlyInFights = setting(new BooleanSetting("Only In Fights",
            "Only acts while your crosshair is on them or you hit something in the last 3 seconds").setValue(true));

    private int tick, lastHurtTime, lastHurtTick = -1000, lastAttackTick = -1000, lastJumpTick = -1000;
    private int jumpAt = 7;
    private boolean skipJump, jumpedThisCharge;

    public CriticalsSafe(Criticals module, ModeGroup group) {
        super(group, "Safe");
        this.criticals = module;
    }

    @EventHandler
    public void onAttack(LbAttackEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity)) return;
        lastAttackTick = tick;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        jumpAt = 6 + random.nextInt(3);
        skipJump = random.nextFloat() < 0.1f;
        jumpedThisCharge = false;
    }

    @EventHandler
    public void onInput(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return;
        tick++;
        if (player.hurtTime > lastHurtTime) lastHurtTick = tick;
        lastHurtTime = player.hurtTime;
        if (SimInput.botPlaying() || mc.currentScreen != null || !criticals.allowsCriticalHit(true)) return;

        LivingEntity enemy = facedEnemy(player);
        if (enemy == null) return;
        boolean onIt = mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() == enemy;
        if (onlyInFights.isValue() && !onIt && tick - lastAttackTick > 60) return;

        PlayerInput input = event.getInput();
        int ticksToCharge = ticksToCharge(player);

        if (player.isOnGround()) {
            if (shouldJump(player, input, ticksToCharge, onIt)) {
                event.setJumping(true);
                jumpedThisCharge = true;
                lastJumpTick = tick;
            }
            return;
        }

        if (dropSprint.isValue() && input.forward() && (player.isSprinting() || input.sprint())
                && ticksToCharge <= 1 && player.getVelocity().y < 0.1
                && LbTargets.squaredBoxedDistance(enemy) <= HIT_REACH * HIT_REACH) {
            event.setDirectional(false, input.backward(), input.left(), input.right(), input.sneak(), false, input.jump());
        }
    }

    private boolean shouldJump(ClientPlayerEntity player, PlayerInput input, int ticksToCharge, boolean onIt) {
        if (input.jump() || input.sneak() || skipJump || player.isUsingItem() || blockedAbove(player)) return false;
        if (tick - lastHurtTick <= 6) return false;
        if (ticksToCharge >= 3) return !jumpedThisCharge && ticksToCharge <= jumpAt;
        return ticksToCharge == 0 && onIt && tick - lastJumpTick > 14 && tick - lastAttackTick > 20
                && ThreadLocalRandom.current().nextFloat() < 0.25f;
    }

    private static int ticksToCharge(ClientPlayerEntity player) {
        float fullCharge = Math.max(1f, player.getAttackCooldownProgressPerTick());
        float missing = Math.max(0f, CRIT_CHARGE - player.getAttackCooldownProgress(0.5f));
        return (int) Math.ceil(missing * fullCharge);
    }

    private boolean blockedAbove(ClientPlayerEntity player) {
        BlockPos above = player.getBlockPos().up(2);
        return !mc.world.getBlockState(above).getCollisionShape(mc.world, above).isEmpty();
    }

    private LivingEntity facedEnemy(ClientPlayerEntity player) {
        Vec3d eyes = player.getEyePos();
        Vec3d look = player.getRotationVector();
        double bestSq = range.getValue() * range.getValue();
        LivingEntity best = null;
        for (Entity entity : mc.world.getEntities()) {
            if (!LbTargets.shouldBeAttacked(entity)) continue;
            double sq = LbTargets.squaredBoxedDistance(entity);
            if (sq > bestSq || !player.canSee(entity)) continue;
            Vec3d to = entity.getBoundingBox().getCenter().subtract(eyes);
            double length = to.length();
            if (length > 1.0E-3 && look.dotProduct(to) / length < 0.5) continue;
            bestSq = sq;
            best = (LivingEntity) entity;
        }
        return best;
    }

    @Override
    public void disable() {
        skipJump = false;
        jumpedThisCharge = false;
    }
}
