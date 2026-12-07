package amberware.modules.impl.movement;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbModule;
import amberware.lb.LbModules;
import amberware.lb.LbMove;
import amberware.lb.LbNode;
import amberware.lb.LbTargets;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.combat.pvpbot.BotAim;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import amberware.util.render.Render3D;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class TargetStrafe extends LbModule {
    private record StrafePlan(LivingEntity target, float orbitRadius, Vec3d strafeVec, Vec3d pointCoords, boolean pointValid) {
    }

    private LivingEntity renderTarget;
    private float renderOrbitRadius;
    private Vec3d renderNextPoint = Vec3d.ZERO;
    private boolean renderNextPointValid;

    private void resetRenderState() {
        renderTarget = null;
        renderOrbitRadius = 0F;
        renderNextPoint = Vec3d.ZERO;
        renderNextPointValid = false;
    }

    private int direction = 1;

    private DirectionalInput initialInput = DirectionalInput.NONE;
    private DirectionalInput untransformedInput = DirectionalInput.NONE;

    private final SafeMode safe = new SafeMode(this);
    private final ModesGate modesGate = new ModesGate(this, safe);
    public final ModeGroup modes = new ModeGroup(this, modesGate, "Mode",
            "Motion changes your movement, Input presses the keys for you (only while Safe is off)", "Motion");
    private final MotionMode motionMode = new MotionMode(modes, this);
    private final InputMode inputMode = new InputMode(modes, this);

    private final SliderSettings range = new SliderSettings("Range", "Distance to keep from the target while circling it")
            .range(0.0f, 8.0f).setValue(2.95f);
    private final SliderSettings followRange = new SliderSettings("Follow Range", "Only circles targets closer than this (never below Range)")
            .range(0.0f, 10.0f).setValue(4f);

    private final MultiSelectSetting requirements = new MultiSelectSetting("Requirements", "Only circles while all of these are true")
            .value("Space", "Speed", "Aura", "Ground").selected();

    private final Planner planner;
    private final Visuals visuals;

    public TargetStrafe() {
        super("TargetStrafe", "Circles around your target (Safe: only by pressing your movement keys)", ModuleCategory.MOVEMENT);
        settings(range, followRange, requirements);
        planner = new Planner(this);
        visuals = new Visuals(this);
    }

    private float followRange() {
        if (followRange.getValue() < range.getValue()) {
            followRange.setValue(range.getValue());
        }
        return followRange.getValue();
    }

    private LivingEntity firstTarget() {
        LivingEntity auraTarget = LbTargets.auraTarget();
        if (auraTarget != null) {
            return auraTarget;
        }

        List<LivingEntity> targets = targets();
        return targets.isEmpty() ? null : targets.get(0);
    }

    private List<LivingEntity> targets() {
        List<LivingEntity> entities = new ArrayList<>();
        double maxDistanceSq = (double) range.getValue() * range.getValue();

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living)) continue;
            if (living == mc.player || living.isRemoved() || living.hurtTime > 10) continue;
            if (LbTargets.squaredBoxedDistance(living) > maxDistanceSq) continue;
            if (!LbTargets.shouldBeAttacked(living)) continue;
            entities.add(living);
        }

        entities.sort(Comparator.<LivingEntity>comparingInt(TargetStrafe::typeWeight)
                .thenComparingDouble(LivingEntity::getHealth));
        return entities;
    }

    private static int typeWeight(LivingEntity entity) {
        if (entity instanceof PlayerEntity) return 0;
        if (entity instanceof Monster) return 1;
        return Integer.MAX_VALUE;
    }

    private boolean requirementsMet() {
        ClientPlayerEntity player = mc.player;
        if (requirements.isSelected("Space") && !mc.options.jumpKey.isPressed()) return false;
        if (requirements.isSelected("Speed") && !LbModules.isOn("Speed")) return false;
        if (requirements.isSelected("Aura") && !LbTargets.auraRunning()) return false;
        if (requirements.isSelected("Ground") && !player.isOnGround()) return false;
        return true;
    }

    @Override
    public void onDisabled() {
        resetRenderState();
    }

    @EventHandler(Priority.HIGHEST)
    public void onInputInitial(LbMovementInputEvent event) {
        initialInput = event.getDirectionalInput();
    }

    @EventHandler(Priority.LOWEST)
    public void onInputUntransformed(LbMovementInputEvent event) {
        untransformedInput = event.getDirectionalInput();
    }

    private static boolean anyHorizontal(DirectionalInput input) {
        return input.forwards() || input.backwards() || input.left() || input.right();
    }

    public static class Visuals extends ToggleGroup {
        private final TargetStrafe strafe;

        private final SliderSettings width = setting(new SliderSettings("Width", "Width of the circle around the target")
                .range(0.01f, 1.0f).setValue(0.12f));
        private final SliderSettings heightOffset = setting(new SliderSettings("Height Offset", "Height of the circle above the target's feet")
                .range(-1.0f, 1.0f).setValue(0.05f));

        private final ColorSetting outerColor = setting(new ColorSetting("Outer Color", "Color of the circle's outer edge").value(0x640080FF));
        private final ColorSetting innerColor = setting(new ColorSetting("Inner Color", "Color of the circle's inner edge").value(0x140080FF));
        private final ColorSetting outlineColor = setting(new ColorSetting("Outline Color", "Color of the circle's outline").value(0xB40080FF));

        private final BooleanSetting showNextPoint = setting(new BooleanSetting("Show Next Point", "Marks the point you are heading to").setValue(true));
        private final SliderSettings pointRadius = setting(new SliderSettings("Point Radius", "Size of the next point marker")
                .range(0.05f, 1.0f).setValue(0.18f).visible(showNextPoint::isValue));
        private final ColorSetting pointColor = setting(new ColorSetting("Point Color", "Color of a reachable next point")
                .value(0x5A0080FF).visible(showNextPoint::isValue));
        private final ColorSetting pointOutlineColor = setting(new ColorSetting("Point Outline Color", "Outline of a reachable next point")
                .value(0xB40080FF).visible(showNextPoint::isValue));
        private final ColorSetting invalidPointColor = setting(new ColorSetting("Invalid Point Color", "Color of an unsafe next point")
                .value(0x5AFF5A5A).visible(showNextPoint::isValue));
        private final ColorSetting invalidPointOutlineColor = setting(new ColorSetting("Invalid Point Outline Color", "Outline of an unsafe next point")
                .value(0xB4FF5A5A).visible(showNextPoint::isValue));

        Visuals(TargetStrafe strafe) {
            super(strafe, "Visuals", "Draws the circle and the next point", true);
            this.strafe = strafe;
        }

        @Override
        public void disable() {
            strafe.resetRenderState();
        }

        @EventHandler
        public void onWorldRender(WorldRenderEvent event) {
            LivingEntity target = strafe.renderTarget;
            if (target == null) {
                return;
            }
            if (target.isRemoved()) {
                strafe.resetRenderState();
                return;
            }

            float orbitRadius = strafe.renderOrbitRadius;
            float orbitOuterRadius = orbitRadius + width.getValue() / 2f;
            float orbitInnerRadius = Math.max(orbitRadius - width.getValue() / 2f, 0f);
            Vec3d orbitPosition = target.getLerpedPos(event.getPartialTicks()).add(0.0, heightOffset.getValue(), 0.0);

            drawGradientCircle(orbitPosition, orbitOuterRadius, orbitInnerRadius, outerColor.getColor(), innerColor.getColor(), 64);
            drawCircleOutline(orbitPosition, orbitOuterRadius, outlineColor.getColor(), 64);

            if (!showNextPoint.isValue()) {
                return;
            }

            boolean valid = strafe.renderNextPointValid;
            int markerColor = valid ? pointColor.getColor() : invalidPointColor.getColor();
            int markerOutlineColor = valid ? pointOutlineColor.getColor() : invalidPointOutlineColor.getColor();

            Vec3d point = strafe.renderNextPoint.add(0.0, heightOffset.getValue(), 0.0);
            drawGradientCircle(point, pointRadius.getValue(), 0f, markerColor, 0x00000000, 24);
            drawCircleOutline(point, pointRadius.getValue(), markerOutlineColor, 24);
        }

        private static void drawGradientCircle(Vec3d center, float outerRadius, float innerRadius, int outerColor, int innerColor, int segments) {
            if (outerRadius <= 0f || (outerColor >>> 24) == 0 && (innerColor >>> 24) == 0) {
                return;
            }

            for (int i = 0; i < segments; i++) {
                double a0 = Math.PI * 2.0 * i / segments;
                double a1 = Math.PI * 2.0 * (i + 1) / segments;
                Vec3d outer0 = center.add(Math.cos(a0) * outerRadius, 0.0, Math.sin(a0) * outerRadius);
                Vec3d outer1 = center.add(Math.cos(a1) * outerRadius, 0.0, Math.sin(a1) * outerRadius);
                Vec3d inner0 = center.add(Math.cos(a0) * innerRadius, 0.0, Math.sin(a0) * innerRadius);
                Vec3d inner1 = center.add(Math.cos(a1) * innerRadius, 0.0, Math.sin(a1) * innerRadius);

                Render3D.drawGradientQuad(outer0, inner0, inner1, outer1, outerColor, innerColor, innerColor, outerColor, false);
                Render3D.drawGradientQuad(outer1, inner1, inner0, outer0, outerColor, innerColor, innerColor, outerColor, false);
            }
        }

        private static void drawCircleOutline(Vec3d center, float radius, int color, int segments) {
            if (radius <= 0f || (color >>> 24) == 0) {
                return;
            }

            Vec3d previous = center.add(radius, 0.0, 0.0);
            for (int i = 1; i <= segments; i++) {
                double a = Math.PI * 2.0 * i / segments;
                Vec3d next = center.add(Math.cos(a) * radius, 0.0, Math.sin(a) * radius);
                Render3D.drawLine(previous, next, color, 2f, false);
                previous = next;
            }
        }
    }

    public static class Planner extends ToggleGroup {
        final BooleanSetting controlDirection = setting(new BooleanSetting("Control Direction", "Your left and right keys pick the circling direction")
                .setValue(true));

        final Validation validation;
        final AdaptiveRange adaptiveRange;

        Planner(TargetStrafe strafe) {
            super(strafe, "Planner", "Settings for planning the next point", true);
            validation = new Validation(strafe, this);
            adaptiveRange = new AdaptiveRange(strafe, this);
        }
    }

    public static class Validation extends ToggleGroup {
        final EdgeCheck edgeCheck;
        final VoidCheck voidCheck;

        Validation(TargetStrafe strafe, Planner planner) {
            super(strafe, planner, "Validation", "Only heads to points that are safe to stand on", true);
            edgeCheck = new EdgeCheck(strafe, this);
            voidCheck = new VoidCheck(strafe, this);
        }
    }

    public static class EdgeCheck extends ToggleGroup {
        final SliderSettings maxFallHeight = setting(new SliderSettings("Max Fall Height", "Highest drop a point may have below it")
                .range(0.1f, 4f).setValue(1.2f));

        EdgeCheck(TargetStrafe strafe, Validation validation) {
            super(strafe, validation, "Edge Check", "Avoids points next to a drop", true);
        }
    }

    public static class VoidCheck extends ToggleGroup {
        final SliderSettings safetyExpand = setting(new SliderSettings("Safety Expand", "How far around a point to look for ground above the void")
                .range(0.0f, 5f).setValue(0.1f));

        VoidCheck(TargetStrafe strafe, Validation validation) {
            super(strafe, validation, "Void Check", "Avoids points above the void", true);
        }
    }

    public static class AdaptiveRange extends ToggleGroup {
        final SliderSettings maxRange = setting(new SliderSettings("Max Range", "Largest circle tried when the normal one is unsafe")
                .range(1f, 5f).setValue(4f));
        final SliderSettings rangeStep = setting(new SliderSettings("Range Step", "How much the circle grows per try")
                .range(0.1f, 1.0f).setValue(0.5f));

        AdaptiveRange(TargetStrafe strafe, Planner planner) {
            super(strafe, planner, "Adaptive Range", "Tries other circle sizes before turning around", false);
        }
    }

    private static final class ModesGate extends LbNode {
        private final ToggleGroup safe;

        ModesGate(LbModule module, ToggleGroup safe) {
            super(module, null);
            this.safe = safe;
        }

        @Override
        protected boolean selected() {
            return !safe.enabled();
        }
    }

    public static class SafeMode extends ToggleGroup {
        private final TargetStrafe strafe;

        private final BooleanSetting faceTarget = setting(new BooleanSetting("Face Target",
                "Also turns your mouse towards the target like a hand (off: aim yourself or let your aim modules do it)")
                .setValue(false));

        private final BotAim aim = new BotAim();

        private DirectionalInput held;
        private int holdTicks;
        private int heldDirection;
        private LivingEntity lastTarget;
        private int reactTicks;
        private LivingEntity aimTarget;

        SafeMode(TargetStrafe strafe) {
            super(strafe, "Safe", "Circles only by pressing your movement keys (and moving the mouse with Face Target), "
                    + "never by changing your motion or rotation, so anti-cheats see normal key presses. "
                    + "Turn off to use Mode.", true);
            this.strafe = strafe;
            aim.setNatural(true);
            aim.setTickCap(45f, 30f);
        }

        @Override
        public void disable() {
            stop();
            lastTarget = null;
        }

        private void stop() {
            held = null;
            holdTicks = 0;
            if (aimTarget != null) aim.reset();
            aimTarget = null;
        }

        @EventHandler(Priority.LOW)
        public void onInput(InputEvent event) {
            if (mc.player == null || SimInput.botPlaying()) {
                stop();
                return;
            }

            PlayerInput input = event.getInput();
            DirectionalInput keys = DirectionalInput.of(input);
            if (!keys.isMoving()) {
                strafe.resetRenderState();
                stop();
                return;
            }

            StrafePlan plan = strafe.computeStrafePlan(LbMove.horizontalSpeed(), keys);
            if (plan == null || !plan.pointValid()) {
                stop();
                if (plan == null) lastTarget = null;
                return;
            }

            ThreadLocalRandom random = ThreadLocalRandom.current();
            if (plan.target() != lastTarget) {
                lastTarget = plan.target();
                reactTicks = 2 + random.nextInt(4);
            }
            if (faceTarget.isValue()) aimTarget = plan.target();
            if (reactTicks > 0) {
                reactTicks--;
                return;
            }

            float movementDegrees = getDegreesRelativeToView(plan.strafeVec(), mc.player.getYaw());
            DirectionalInput wanted = getDirectionalInputForDegrees(DirectionalInput.NONE, movementDegrees, 20.0F);
            if (held == null || strafe.direction != heldDirection || --holdTicks <= 0) {
                held = wanted;
                holdTicks = 2 + random.nextInt(3);
                heldDirection = strafe.direction;
            }

            event.setDirectional(held.forwards(), held.backwards(), held.left(), held.right(),
                    input.sneak(), input.sprint(), input.jump());
        }

        @EventHandler
        public void onMouseRotation(MouseRotationEvent event) {
            LivingEntity target = aimTarget;
            if (target == null || !faceTarget.isValue() || mc.player == null || target.isRemoved() || SimInput.botPlaying()) {
                return;
            }

            Vec3d eyes = mc.player.getEyePos();
            Box box = target.getBoundingBox();
            Vec3d point = box.getCenter();
            Vec3d look = mc.player.getRotationVector();
            boolean onTarget = box.raycast(eyes, eyes.add(look.multiply(8.0))).isPresent();
            aim.apply(event, eyes, point, point, target, 4.5f, 0.7f, onTarget, BotAim.angularSize(eyes, box), 0.4f);
        }
    }

    public static class MotionMode extends Mode {
        private final TargetStrafe strafe;

        private final BooleanSetting hypixel = setting(new BooleanSetting("Hypixel", "Hypixel friendly strafing while Speed is on")
                .setValue(false));

        MotionMode(ModeGroup group, TargetStrafe strafe) {
            super(group, "Motion");
            this.strafe = strafe;
        }

        @EventHandler(Priority.LOW)
        public void onMove(LbPlayerMoveEvent event) {
            if (event.getType() != MovementType.SELF) {
                return;
            }

            if (!anyHorizontal(strafe.initialInput)) {
                strafe.resetRenderState();
                return;
            }

            StrafePlan strafePlan = strafe.computeStrafePlan(LbMove.horizontalSpeed(), strafe.untransformedInput);
            if (strafePlan == null || !strafePlan.pointValid()) {
                return;
            }

            float yaw = yawOf(strafePlan.strafeVec());
            double horizontalSpeed = LbMove.horizontalSpeed();

            if (hypixel.isValue() && LbModules.isOn("Speed")) {
                double minSpeed = mc.player.isOnGround() ? 0.48 : 0.281;

                if (hypixelLowHopShouldStrafe()) {
                    event.setMovement(LbMove.withStrafe(event.getMovement(), Math.max(horizontalSpeed, minSpeed), 1.0, null, yaw));
                } else {
                    event.setMovement(LbMove.withStrafe(event.getMovement(), Math.max(horizontalSpeed, minSpeed), 0.02, null, yaw));
                }
            } else {
                event.setMovement(LbMove.withStrafe(event.getMovement(), horizontalSpeed, 1.0, null, yaw));
            }
        }
    }

    public static class InputMode extends Mode {
        private final TargetStrafe strafe;

        InputMode(ModeGroup group, TargetStrafe strafe) {
            super(group, "Input");
            this.strafe = strafe;
        }

        @EventHandler(Priority.LOW)
        public void onMovementInput(LbMovementInputEvent event) {
            if (!event.getDirectionalInput().isMoving()) {
                strafe.resetRenderState();
                return;
            }

            StrafePlan strafePlan = strafe.computeStrafePlan(LbMove.horizontalSpeed(), event.getDirectionalInput());
            if (strafePlan == null || !strafePlan.pointValid()) {
                return;
            }

            float movementDegrees = getDegreesRelativeToView(strafePlan.strafeVec(), mc.player.getYaw());
            event.setDirectionalInput(getDirectionalInputForDegrees(DirectionalInput.NONE, movementDegrees, 20.0F));
        }
    }

    private StrafePlan computeStrafePlan(double speed, DirectionalInput controlInput) {
        if (!requirementsMet()) {
            resetRenderState();
            return null;
        }

        LivingEntity target = firstTarget();
        if (target == null) {
            resetRenderState();
            return null;
        }

        ClientPlayerEntity player = mc.player;
        Vec3d playerPos = player.getEntityPos();
        Vec3d targetPos = target.getEntityPos();
        double distance = Math.sqrt(MathHelper.square(playerPos.x - targetPos.x) + MathHelper.square(playerPos.z - targetPos.z));

        if (distance > followRange()) {
            resetRenderState();
            return null;
        }

        if (player.horizontalCollision) {
            direction = -direction;
        }

        if (planner.controlDirection.isValue() && !(controlInput.left() && controlInput.right())) {
            if (controlInput.left()) {
                direction = -1;
            } else if (controlInput.right()) {
                direction = 1;
            }
        }

        double strafeYaw = Math.atan2(targetPos.z - playerPos.z, targetPos.x - playerPos.x);
        float maxRange = range.getValue();

        StrafePlan plan = createPlan(target, strafeYaw, distance, speed, maxRange, playerPos);

        if (!plan.pointValid()) {
            AdaptiveRange adaptive = planner.adaptiveRange;
            if (!adaptive.enabled()) {
                direction = -direction;
                plan = createPlan(target, strafeYaw, distance, speed, maxRange, playerPos);
            } else {
                float currentRange = adaptive.rangeStep.getValue();
                while (!plan.pointValid()) {
                    plan = createPlan(target, strafeYaw, distance, speed, currentRange, playerPos);
                    currentRange += adaptive.rangeStep.getValue();

                    if (currentRange > adaptive.maxRange.getValue()) {
                        direction = -direction;
                        plan = createPlan(target, strafeYaw, distance, speed, maxRange, playerPos);
                        break;
                    }
                }
            }
        }

        renderTarget = plan.target();
        renderOrbitRadius = plan.orbitRadius();
        renderNextPoint = plan.pointCoords();
        renderNextPointValid = plan.pointValid();

        return plan;
    }

    private StrafePlan createPlan(LivingEntity target, double strafeYaw, double distance, double speed, float range, Vec3d playerPos) {
        Vec3d strafeVec = computeDirectionVec(strafeYaw, distance, speed, range, direction);
        Vec3d pointCoords = playerPos.add(strafeVec);

        boolean pointValid;
        Validation validation = planner.validation;
        if (!validateCollision(pointCoords)) {
            pointValid = false;
        } else if (!validation.enabled()) {
            pointValid = true;
        } else {
            pointValid = true;
            if (validation.edgeCheck.enabled()) {
                pointCoords = new Vec3d(pointCoords.x, Math.floor(pointCoords.y), pointCoords.z);
                if (isCloseToFall(pointCoords, validation.edgeCheck.maxFallHeight.getValue())) {
                    pointValid = false;
                }
            }
            if (pointValid && validation.voidCheck.enabled()
                    && wouldFallIntoVoid(pointCoords, -64.0, validation.voidCheck.safetyExpand.getValue())) {
                pointValid = false;
            }
        }

        return new StrafePlan(target, range, strafeVec, pointCoords, pointValid);
    }

    private boolean validateCollision(Vec3d point) {
        ClientPlayerEntity player = mc.player;
        Box hitbox = player.getDimensions(player.getPose()).getBoxAt(point);
        return mc.world.isSpaceEmpty(player, hitbox);
    }

    private boolean isCloseToFall(Vec3d position, float maxFallHeight) {
        ClientPlayerEntity player = mc.player;
        Box hitbox = player.getDimensions(player.getPose())
                .getBoxAt(position)
                .expand(-0.05, 0.0, -0.05)
                .offset(0.0, -maxFallHeight, 0.0);
        return mc.world.isSpaceEmpty(player, hitbox);
    }

    private boolean wouldFallIntoVoid(Vec3d pos, double voidLevel, double safetyExpand) {
        ClientPlayerEntity player = mc.player;
        Box offsetBb = player.getBoundingBox().offset(pos.subtract(player.getEntityPos()));

        if (pos.y < voidLevel || offsetBb.minY < voidLevel) {
            return true;
        }

        Box boundingBox = offsetBb
                .withMinY(voidLevel)
                .expand(safetyExpand, 0.0, safetyExpand);
        for (VoxelShape shape : mc.world.getBlockCollisions(player, boundingBox)) {
            if (!shape.isEmpty()) return false;
        }
        return true;
    }

    private static Vec3d computeDirectionVec(double strafeYaw, double distance, double speed, float range, int direction) {
        double yaw = strafeYaw - MathHelper.HALF_PI;
        double encirclement = Math.max(-speed, distance - range);
        double encirclementX = -Math.sin(yaw) * encirclement;
        double encirclementZ = Math.cos(yaw) * encirclement;
        double strafeX = -Math.sin(strafeYaw) * speed * direction;
        double strafeZ = Math.cos(strafeYaw) * speed * direction;
        return new Vec3d(encirclementX + strafeX, 0.0, encirclementZ + strafeZ);
    }

    private static float yawOf(Vec3d vec) {
        return (float) Math.toDegrees(Math.atan2(-vec.x, vec.z));
    }

    private static float getDegreesRelativeToView(Vec3d positionRelativeToPlayer, float yaw) {
        float optimalYaw = yawOf(positionRelativeToPlayer);
        float currentYaw = MathHelper.wrapDegrees(yaw);
        return MathHelper.wrapDegrees(optimalYaw - currentYaw);
    }

    private static DirectionalInput getDirectionalInputForDegrees(DirectionalInput directionalInput, float dgs, float deadAngle) {
        boolean forwards = directionalInput.forwards();
        boolean backwards = directionalInput.backwards();
        boolean left = directionalInput.left();
        boolean right = directionalInput.right();

        if (dgs > -90.0F + deadAngle && dgs < 90.0F - deadAngle) {
            forwards = true;
        } else if (dgs < -90.0F - deadAngle || dgs > 90.0F + deadAngle) {
            backwards = true;
        }

        if (dgs > 0.0F + deadAngle && dgs < 180.0F - deadAngle) {
            right = true;
        } else if (dgs > -180.0F + deadAngle && dgs < 0.0F - deadAngle) {
            left = true;
        }

        return new DirectionalInput(forwards, backwards, left, right);
    }

    private static boolean hypixelLowHopShouldStrafe() {
        return amberware.modules.impl.movement.speed.modes.watchdog.SpeedHypixelLowHop.shouldStrafe;
    }
}
