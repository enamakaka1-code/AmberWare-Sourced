package amberware.modules.impl.combat.criticals;

import amberware.lb.LbModule;
import amberware.lb.LbModules;
import amberware.lb.ModeGroup;
import amberware.lb.NoneMode;
import amberware.modules.impl.combat.criticals.modes.CriticalsBlink;
import amberware.modules.impl.combat.criticals.modes.CriticalsJump;
import amberware.modules.impl.combat.criticals.modes.CriticalsNoGround;
import amberware.modules.impl.combat.criticals.modes.CriticalsPacket;
import amberware.modules.impl.combat.criticals.modes.CriticalsSafe;
import amberware.modules.impl.combat.criticals.modes.CriticalsTimer;
import amberware.modules.module.category.ModuleCategory;
import net.minecraft.block.CobwebBlock;
import net.minecraft.block.FluidBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;

public class Criticals extends LbModule {
    private static Criticals instance;

    public final ModeGroup modes = new ModeGroup(this, "Mode", "How the module makes your hits critical. Safe = only real jumps and W (the others get caught by Grim)", "Safe");
    public final CriticalsSafe safe = new CriticalsSafe(this, modes);
    public final NoneMode none = new NoneMode(modes);
    public final CriticalsPacket packet = new CriticalsPacket(this, modes);
    public final CriticalsNoGround noGround = new CriticalsNoGround(modes);
    public final CriticalsJump jump = new CriticalsJump(this, modes);
    public final CriticalsBlink blink = new CriticalsBlink(this, modes);
    public final CriticalsTimer timer = new CriticalsTimer(this, modes);

    public final CriticalsWhenSprinting whenSprinting = new CriticalsWhenSprinting(this);
    public final CriticalsVisuals visuals = new CriticalsVisuals(this);

    public Criticals() {
        super("Criticals", "Automatically crits every time you attack someone", ModuleCategory.COMBAT);
        instance = this;
    }

    public static Criticals getInstance() {
        return instance;
    }

    public boolean shouldWaitForCrit(boolean ignoreState) {
        if (blink.isActive() && blink.isInState) {
            return false;
        }
        return jump.shouldWaitForCrit(ignoreState);
    }

    public boolean shouldWaitForCrit() {
        return shouldWaitForCrit(false);
    }

    public boolean allowsCriticalHit(boolean ignoreOnGround) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) {
            return false;
        }

        boolean blocked =
                LbModules.isOn("Fly")
                        || (LbModules.isOn("LiquidWalk") && standingOnWater(player))
                        || player.isInFluid() || player.hasVehicle()
                        || intersectsCobweb(player.getBoundingBox())
                        || player.hasStatusEffect(StatusEffects.LEVITATION)
                        || player.hasStatusEffect(StatusEffects.BLINDNESS)
                        || player.hasStatusEffect(StatusEffects.SLOW_FALLING)
                        || player.isClimbing() || player.hasNoGravity() || player.isRiding()
                        || player.getAbilities().flying
                        || (player.isOnGround() && !ignoreOnGround);

        return !blocked;
    }

    public boolean allowsCriticalHit() {
        return allowsCriticalHit(false);
    }

    public boolean canDoCriticalHit(boolean ignoreOnGround, boolean ignoreSprint) {
        ClientPlayerEntity player = mc.player;
        return allowsCriticalHit(ignoreOnGround) && player.getAttackCooldownProgress(0.5f) > 0.9f
                && (!player.isSprinting() || ignoreSprint);
    }

    public boolean wouldDoCriticalHit(boolean ignoreSprint) {
        return canDoCriticalHit(false, ignoreSprint) && mc.player.fallDistance > 0.0;
    }

    public boolean wouldDoCriticalHit() {
        return wouldDoCriticalHit(false);
    }

    private boolean intersectsCobweb(Box box) {
        int minX = MathHelper.floor(box.minX), minY = MathHelper.floor(box.minY), minZ = MathHelper.floor(box.minZ);
        int maxX = MathHelper.floor(box.maxX), maxY = MathHelper.floor(box.maxY), maxZ = MathHelper.floor(box.maxZ);
        for (BlockPos pos : BlockPos.iterate(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (mc.world.getBlockState(pos).getBlock() instanceof CobwebBlock) {
                return true;
            }
        }
        return false;
    }

    private boolean standingOnWater(ClientPlayerEntity player) {
        Box box = player.getBoundingBox();
        Box detection = new Box(box.minX, box.minY - 0.01, box.minZ, box.maxX, box.minY, box.maxZ);
        int minX = MathHelper.floor(detection.minX), minY = MathHelper.floor(detection.minY), minZ = MathHelper.floor(detection.minZ);
        int maxX = MathHelper.floor(detection.maxX), maxY = MathHelper.floor(detection.maxY), maxZ = MathHelper.floor(detection.maxZ);
        for (BlockPos pos : BlockPos.iterate(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (mc.world.getBlockState(pos).getBlock() instanceof FluidBlock) {
                return true;
            }
        }
        return false;
    }
}
