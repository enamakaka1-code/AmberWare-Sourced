package amberware.modules.impl.combat;

import lombok.Getter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import amberware.events.api.EventHandler;
import amberware.events.impl.MouseRotationEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.repository.friend.FriendUtils;

@Getter
public class AimAssist extends ModuleStructure {
    private final BooleanSetting clickAim = new BooleanSetting("Click Aim", "Only aim while you are clicking").setValue(true);
    private final BooleanSetting weaponOnly = new BooleanSetting("Weapon Only", "Only aim while holding a sword, axe, mace or trident").setValue(true);
    private final SliderSettings speed = new SliderSettings("Speed", "How fast it pulls towards the target").range(1.0f, 10.0f).setValue(4.0f);
    private final SliderSettings fov = new SliderSettings("FOV", "Only targets this close to your crosshair (degrees)").range(10.0f, 180.0f).setValue(90.0f);
    private final SliderSettings distance = new SliderSettings("Distance", "Maximum target distance").range(1.0f, 8.0f).setValue(4.5f);
    private final SelectSetting aimPoint = new SelectSetting("Aim Point",
            "Closest = the nearest spot of their hitbox (smoothest), Head or Chest = always that spot")
            .value("Closest", "Head", "Chest").selected("Closest");
    private final SelectSetting priority = new SelectSetting("Priority", "Which player to pick when there are several")
            .value("Crosshair", "Distance").selected("Crosshair");
    private final BooleanSetting vertical = new BooleanSetting("Vertical", "Also helps up and down, not just sideways").setValue(true);
    private final BooleanSetting pauseOnTarget = new BooleanSetting("Pause On Target", "Stops pulling while your crosshair is already on them").setValue(true);
    private final BooleanSetting throughWalls = new BooleanSetting("Through Walls", "Also aims at players you can't see").setValue(false);
    private final SliderSettings tracking = new SliderSettings("Tracking",
            "Keeps up with you and them moving (jumps, strafes) instead of lagging behind. 0 = off").range(0.0f, 1.0f).setValue(0.9f);
    private final BooleanSetting sensitivityFix = new BooleanSetting("Sensitivity Fix",
            "Moves in steps your mouse sensitivity could make, so it looks like real mouse movement").setValue(true);

    private PlayerEntity target;
    private long lastFrameNanos;
    private long lastClickMillis;
    private float restYaw, restPitch;
    private PlayerEntity trackedTarget;
    private float lastTargetYaw, lastTargetPitch;

    public AimAssist() {
        super("AimAssist", "Smoothly helps your aim towards nearby players", ModuleCategory.COMBAT);
        settings(clickAim, weaponOnly, speed, fov, distance, aimPoint, priority, vertical, pauseOnTarget, throughWalls, tracking, sensitivityFix);
    }

    @Override
    public void deactivate() {
        target = null;
        trackedTarget = null;
        restYaw = restPitch = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
        target = findTarget();
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0 ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1.0E9f);
        lastFrameNanos = now;
        if (mc.player == null || mc.world == null || mc.currentScreen != null) return;
        if (amberware.modules.impl.combat.pvpbot.PvPBot.isPlaying() || amberware.modules.impl.combat.pvpbot.MaceBot.isPlaying()) {
            trackedTarget = null;
            return;
        }
        if (mc.options.attackKey.isPressed()) lastClickMillis = System.currentTimeMillis();
        if (clickAim.isValue() && System.currentTimeMillis() - lastClickMillis > 200) {
            trackedTarget = null;
            return;
        }
        if (weaponOnly.isValue() && !isWeapon(mc.player.getMainHandStack())) {
            trackedTarget = null;
            return;
        }

        PlayerEntity current = target;
        if (current == null || !current.isAlive() || current.isRemoved() || dt <= 0f) {
            restYaw = restPitch = 0;
            trackedTarget = null;
            return;
        }

        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        Vec3d eyes = mc.player.getCameraPosVec(tickDelta);
        Box box = lerpedBox(current, tickDelta);
        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();

        float[] direction = rotationTo(eyes, box.getCenter());
        float followYaw = 0f, followPitch = 0f;
        if (trackedTarget == current) {
            followYaw = MathHelper.clamp(MathHelper.wrapDegrees(direction[0] - lastTargetYaw), -25f, 25f) * tracking.getValue();
            followPitch = MathHelper.clamp(direction[1] - lastTargetPitch, -25f, 25f) * tracking.getValue();
        }
        trackedTarget = current;
        lastTargetYaw = direction[0];
        lastTargetPitch = direction[1];
        if (!vertical.isValue()) followPitch = 0f;

        float stepYaw, stepPitch;
        if (pauseOnTarget.isValue() && looksAt(eyes, yaw, pitch, box)) {
            stepYaw = followYaw;
            stepPitch = followPitch;
        } else {
            float[] rotation = rotationTo(eyes, aimAt(eyes, yaw, pitch, box));
            float yawDiff = MathHelper.wrapDegrees(rotation[0] - yaw);
            float pitchDiff = rotation[1] - pitch;
            if (Math.abs(yawDiff) > fov.getValue() / 2.0f) return;

            float strength = speed.getValue();
            float share = 1.0f - (float) Math.exp(-strength * 1.6f * dt);
            float maxStep = strength * 40.0f * dt;
            stepYaw = followYaw + MathHelper.clamp((yawDiff - followYaw) * share, -maxStep, maxStep);
            stepPitch = followPitch + (vertical.isValue() ? MathHelper.clamp((pitchDiff - followPitch) * share * 0.7f, -maxStep, maxStep) : 0f);
        }

        double perUnit = 0.15;
        if (sensitivityFix.isValue()) {
            double s = mc.options.getMouseSensitivity().getValue() * 0.6 + 0.2;
            double pixel = s * s * s * 8.0;
            double degreesPerPixel = pixel * perUnit;
            restYaw += stepYaw;
            restPitch += stepPitch;
            int pixelsX = (int) (restYaw / degreesPerPixel);
            int pixelsY = (int) (restPitch / degreesPerPixel);
            restYaw -= (float) (pixelsX * degreesPerPixel);
            restPitch -= (float) (pixelsY * degreesPerPixel);
            event.setCursorDeltaX((float) (event.getCursorDeltaX() + pixelsX * pixel));
            event.setCursorDeltaY((float) (event.getCursorDeltaY() + pixelsY * pixel));
        } else {
            event.setCursorDeltaX((float) (event.getCursorDeltaX() + stepYaw / perUnit));
            event.setCursorDeltaY((float) (event.getCursorDeltaY() + stepPitch / perUnit));
        }
    }

    private PlayerEntity findTarget() {
        PlayerEntity best = null;
        double bestScore = Double.MAX_VALUE;
        double maxDistance = distance.getValue();
        Vec3d eyes = mc.player.getEyePos();

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator() || FriendUtils.isFriend(player)) continue;
            double dist = mc.player.distanceTo(player);
            if (dist > maxDistance) continue;
            if (!throughWalls.isValue() && !mc.player.canSee(player)) continue;
            float[] rotation = rotationTo(eyes, player.getBoundingBox().getCenter());
            float angle = Math.abs(MathHelper.wrapDegrees(rotation[0] - mc.player.getYaw()));
            if (angle > fov.getValue() / 2.0f) continue;
            double score = priority.isSelected("Distance") ? dist : angle;
            if (score < bestScore) {
                bestScore = score;
                best = player;
            }
        }
        return best;
    }

    private Vec3d aimAt(Vec3d eyes, float yaw, float pitch, Box box) {
        Vec3d center = box.getCenter();
        if (aimPoint.isSelected("Head")) return new Vec3d(center.x, box.maxY - 0.2, center.z);
        if (aimPoint.isSelected("Chest")) return new Vec3d(center.x, box.minY + (box.maxY - box.minY) * 0.6, center.z);
        Vec3d look = Vec3d.fromPolar(pitch, yaw);
        Vec3d along = eyes.add(look.multiply(eyes.distanceTo(center)));
        Box inner = box.contract(0.1, 0.15, 0.1);
        return new Vec3d(
                MathHelper.clamp(along.x, inner.minX, inner.maxX),
                MathHelper.clamp(along.y, inner.minY, inner.maxY),
                MathHelper.clamp(along.z, inner.minZ, inner.maxZ));
    }

    private boolean looksAt(Vec3d eyes, float yaw, float pitch, Box box) {
        if (box.contains(eyes)) return true;
        Vec3d end = eyes.add(Vec3d.fromPolar(pitch, yaw).multiply(distance.getValue() + 1.0));
        return box.raycast(eyes, end).isPresent();
    }

    private static Box lerpedBox(PlayerEntity player, float tickDelta) {
        Vec3d lerped = player.getLerpedPos(tickDelta);
        Vec3d pos = player.getEntityPos();
        return player.getBoundingBox().offset(lerped.x - pos.x, lerped.y - pos.y, lerped.z - pos.z);
    }

    private static float[] rotationTo(Vec3d from, Vec3d to) {
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return new float[]{yaw, MathHelper.clamp(pitch, -90.0f, 90.0f)};
    }

    private static boolean isWeapon(ItemStack stack) {
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.isOf(Items.MACE) || stack.isOf(Items.TRIDENT);
    }
}
