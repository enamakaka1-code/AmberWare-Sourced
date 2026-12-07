package amberware.modules.impl.combat;

import antidaunleak.api.annotation.Native;
import lombok.Getter;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.Pair;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import amberware.Initialization;
import amberware.events.api.EventHandler;
import amberware.events.api.types.EventType;
import amberware.events.impl.InputEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.RotationUpdateEvent;
import amberware.events.impl.TickEvent;
import amberware.lb.event.LbClickTickEvent;
import amberware.modules.impl.combat.aura.Angle;
import amberware.modules.impl.combat.aura.AngleConnection;
import amberware.modules.impl.combat.aura.MathAngle;
import amberware.modules.impl.combat.aura.attack.StrikerConstructor;
import amberware.modules.impl.combat.aura.impl.LinearConstructor;
import amberware.modules.impl.combat.aura.impl.RotateConstructor;
import amberware.modules.impl.combat.aura.target.MultiPoint;
import amberware.modules.impl.combat.aura.target.TargetFinder;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.input.SimInput;
import amberware.util.string.PlayerInteractionHelper;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

public class TriggerBot extends ModuleStructure {
    private static final float RANGE_MARGIN = 0.253F;
    private final TargetFinder targetSelector = new TargetFinder();
    private final MultiPoint pointFinder = new MultiPoint();
    public LivingEntity target;

    @Getter
    public BooleanSetting safe = new BooleanSetting("Safe",
            "Left clicks for you like a person while your crosshair is on a target: a varied reaction after it lands, "
                    + "only with the hit charged, never aims and sends nothing itself, so anticheats only see normal "
                    + "clicks. Sprint Reset and Hit Through Walls don't apply. Off = the old mode (Grim flags it)")
            .setValue(true);

    public SliderSettings attackRange = new SliderSettings("Attack Range", "Attack range to target")
            .setValue(3).range(1F, 6F);

    MultiSelectSetting targetType = new MultiSelectSetting("Target Type", "Filters target list by type")
            .value("Players", "Mobs", "Animals", "Armor Stands")
            .selected("Players", "Mobs", "Animals");

    public MultiSelectSetting attackSetting = new MultiSelectSetting("Options", "Attack parameters")
            .value("Only Crits", "Crit Randomization", "Hit Through Walls")
            .selected("Only Crits");

    @Getter
    public SelectSetting sprintReset = new SelectSetting("Sprint Reset", "Sprint reset selection before attack")
            .value("Legit", "Intensive")
            .selected("Legit")
            .visible(() -> !safe.isValue());

    @Getter
    public BooleanSetting smartCrits = new BooleanSetting("Smart Crits", "Attack on ground when cooldown ready")
            .setValue(true)
            .visible(() -> attackSetting.isSelected("Only Crits"));

    private LivingEntity safeTarget;
    private int onTargetTicks, chargedTicks, fallingTicks;
    private int reactionTicks = 2, lateTicks = 1, critLateTicks = 1;
    private float hitThreshold = 0.93F;
    private boolean skipCritWait, dropSprint;

    public TriggerBot() {
        super("TriggerBot", "Trigger Bot", ModuleCategory.COMBAT);
        settings(safe, attackRange, targetType, attackSetting, sprintReset, smartCrits);
    }

    public static TriggerBot getInstance() {
        return Instance.get(TriggerBot.class);
    }

    @Override
    public void deactivate() {
        target = null;
        resetSafe();
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    private LivingEntity updateTarget() {
        TargetFinder.EntityFilter filter = new TargetFinder.EntityFilter(targetType.getSelected());
        float range = attackRange.getValue() + RANGE_MARGIN;
        targetSelector.searchTargets(mc.world.getEntities(), range, 360, attackSetting.isSelected("Hit Through Walls"));
        targetSelector.validateTarget(filter::isValid);
        return targetSelector.getCurrentTarget();
    }

    @EventHandler
    @Native(type = Native.Type.VMProtectBeginUltra)
    public void onRotationUpdate(RotationUpdateEvent e) {
        if (PlayerInteractionHelper.nullCheck()) return;
        if (safe.isValue()) return;

        switch (e.getType()) {
            case EventType.PRE -> target = updateTarget();
            case EventType.POST -> {
                if (target != null) {
                    Initialization.getInstance().getManager().getAttackPerpetrator().performTriggerAttack(getConfig(), this);
                }
            }
        }
    }

    @EventHandler
    public void onClickTick(LbClickTickEvent e) {
        dropSprint = false;
        if (!safe.isValue() || mc.player == null || mc.world == null || mc.interactionManager == null) return;
        ClientPlayerEntity player = mc.player;
        if (mc.currentScreen != null || SimInput.botPlaying() || player.isUsingItem() || player.isSpectator()) {
            resetSafe();
            return;
        }

        LivingEntity onIt = crosshairTarget();
        if (onIt == null || onIt != safeTarget) {
            onTargetTicks = 0;
            chargedTicks = 0;
            fallingTicks = 0;
        }
        safeTarget = onIt;
        target = onIt;
        if (onIt == null) return;
        onTargetTicks++;

        float cooldown = player.getAttackCooldownProgress(0.5F);
        chargedTicks = cooldown >= hitThreshold ? chargedTicks + 1 : 0;
        if (onTargetTicks <= reactionTicks || chargedTicks <= lateTicks) return;
        if (!critAllows(player)) return;
        if (!SimInput.attackReady()) return;
        if (SimInput.attack()) rollNextHit();
    }

    @EventHandler
    public void onInput(InputEvent e) {
        if (!dropSprint || !safe.isValue() || mc.player == null || SimInput.botPlaying()) return;
        PlayerInput input = e.getInput();
        e.setDirectional(false, input.backward(), input.left(), input.right(), input.sneak(), false, input.jump());
    }

    private LivingEntity crosshairTarget() {
        HitResult hit = mc.crosshairTarget;
        if (!(hit instanceof EntityHitResult entityHit) || hit.getType() != HitResult.Type.ENTITY) return null;
        if (!(entityHit.getEntity() instanceof LivingEntity living)) return null;
        if (!new TargetFinder.EntityFilter(targetType.getSelected()).isValid(living)) return null;
        if (mc.player.getEyePos().distanceTo(hit.getPos()) > attackRange.getValue()) return null;
        return living;
    }

    private boolean critAllows(ClientPlayerEntity player) {
        if (!isOnlyCrits() || skipCritWait) return true;
        if (player.isTouchingWater() || player.isInLava() || player.isClimbing() || player.hasVehicle()
                || player.getAbilities().flying || player.isGliding()
                || player.hasStatusEffect(StatusEffects.BLINDNESS) || player.hasStatusEffect(StatusEffects.LEVITATION)
                || player.hasStatusEffect(StatusEffects.SLOW_FALLING) || lowCeiling(player)) {
            return true;
        }
        if (player.isOnGround()) {
            fallingTicks = 0;
            return smartCrits.isValue() && !mc.options.jumpKey.isPressed();
        }
        if (player.getVelocity().y > 0.0 || player.fallDistance <= 0.0) {
            fallingTicks = 0;
            return false;
        }
        if (player.isSprinting()) {
            dropSprint = true;
            return false;
        }
        return ++fallingTicks > critLateTicks;
    }

    private boolean lowCeiling(ClientPlayerEntity player) {
        BlockPos feet = player.getBlockPos();
        for (int up = 2; up <= 3; up++) {
            BlockPos pos = feet.up(up);
            if (!mc.world.getBlockState(pos).getCollisionShape(mc.world, pos).isEmpty()) return true;
        }
        return false;
    }

    private void rollNextHit() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        hitThreshold = Math.min(1F, 0.905F + random.nextFloat() * 0.075F);
        float reaction = random.nextFloat();
        reactionTicks = reaction < 0.45F ? 1 : reaction < 0.8F ? 2 : reaction < 0.95F ? 3 : 4;
        float late = random.nextFloat();
        lateTicks = late < 0.3F ? 0 : late < 0.7F ? 1 : late < 0.9F ? 2 : 3;
        critLateTicks = random.nextFloat() < 0.6F ? 1 : 2;
        skipCritWait = isRandomizeCrit() && random.nextFloat() < 0.2F;
        chargedTicks = 0;
        fallingTicks = 0;
    }

    private void resetSafe() {
        safeTarget = null;
        onTargetTicks = 0;
        chargedTicks = 0;
        fallingTicks = 0;
        dropSprint = false;
    }

    @Native(type = Native.Type.VMProtectBeginUltra)
    public StrikerConstructor.AttackPerpetratorConfigurable getConfig() {
        float baseRange = attackRange.getValue() + RANGE_MARGIN;

        Pair<Vec3d, Box> pointData = pointFinder.computeVector(
                target,
                baseRange,
                AngleConnection.INSTANCE.getRotation(),
                getSmoothMode().randomValue(),
                attackSetting.isSelected("Hit Through Walls")
        );

        Vec3d computedPoint = pointData.getLeft();
        Box hitbox = pointData.getRight();

        Angle angle = MathAngle.fromVec3d(computedPoint.subtract(Objects.requireNonNull(mc.player).getEyePos()));

        return new StrikerConstructor.AttackPerpetratorConfigurable(
                target,
                angle,
                baseRange,
                attackSetting.getSelected(),
                null,
                hitbox
        );
    }

    public RotateConstructor getSmoothMode() {
        return new LinearConstructor();
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    public boolean isResetSprintLegit() {
        return sprintReset.isSelected("Legit");
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    public boolean isResetSprintPacket() {
        return sprintReset.isSelected("Intensive");
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    public boolean isOnlyCrits() {
        return attackSetting.isSelected("Only Crits");
    }

    @Native(type = Native.Type.VMProtectBeginMutation)
    public boolean isRandomizeCrit() {
        return attackSetting.isSelected("Crit Randomization");
    }

    @EventHandler
    public void tick(TickEvent e) {}

    @EventHandler
    public void onPacket(PacketEvent e) {}
}
