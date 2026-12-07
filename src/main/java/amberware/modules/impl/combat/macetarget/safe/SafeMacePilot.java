package amberware.modules.impl.combat.macetarget.safe;

import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.lb.LbChat;
import amberware.modules.impl.combat.macetarget.prediction.TargetPredictor;
import amberware.modules.impl.combat.macetarget.state.MaceState.Stage;
import amberware.modules.impl.combat.pvpbot.BotAim;
import amberware.util.input.SimInput;
import amberware.util.inventory.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

public final class SafeMacePilot {
    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final float AIM_SPEED = 6.5f, HUMANIZE = 0.6f, MIN_FALL = 2.0f;

    private enum Phase { EQUIP, TAKEOFF, CLIMB, DIVE, FALL }

    private final TargetPredictor predictor;
    private final BotAim aim = new BotAim();

    private LivingEntity target;
    private Phase phase = Phase.EQUIP;
    private float height = 30f;
    private boolean prediction, autoChest, reallyWorld;
    private boolean idle = true;
    private boolean missingElytra;

    private int tick, phaseTick, waitUntil, lastHurtTime, knockbackUntil = -1;
    private int nextRocketTick, lastRocketTick = -100, lastAttackTick = -100;
    private int airTicks, releaseTicks = 1;
    private boolean takeoffJump;
    private double airPeakY;
    private String warned = "";

    public SafeMacePilot(TargetPredictor predictor) {
        this.predictor = predictor;
        aim.setTickCap(45f, 35f);
        aim.setNatural(true);
    }

    public void configure(float height, boolean prediction, boolean autoChest, boolean reallyWorld) {
        this.height = height;
        this.prediction = prediction;
        this.autoChest = autoChest;
        this.reallyWorld = reallyWorld;
    }

    public void reset() {
        target = null;
        phase = Phase.EQUIP;
        idle = true;
        takeoffJump = false;
        knockbackUntil = -1;
        lastAttackTick = -100;
        lastRocketTick = -100;
        warned = "";
        aim.reset();
    }

    public boolean tick(LivingEntity newTarget) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return false;
        tick++;
        takeoffJump = false;
        boolean newHit = player.hurtTime > lastHurtTime;
        lastHurtTime = player.hurtTime;
        if (newHit) knockbackUntil = tick + 4 + ThreadLocalRandom.current().nextInt(3);
        trackFall(player);

        missingElytra = false;
        idle = SimInput.botPlaying() || mc.currentScreen != null || !player.isAlive();
        if (idle) return false;
        target = newTarget;
        if (target == null) {
            idle = true;
            noTarget(player);
            return false;
        }
        if (player.isUsingItem() || SimInput.busy()) return false;

        return switch (phase) {
            case EQUIP -> equip();
            case TAKEOFF -> takeoff(player);
            case CLIMB -> climb(player);
            case DIVE -> dive(player);
            case FALL -> fall(player);
        };
    }

    private boolean equip() {
        if (InventoryUtils.hasElytra()) {
            setPhase(Phase.TAKEOFF);
            react();
            return false;
        }
        int elytra = slot(s -> s.isOf(Items.ELYTRA));
        if (elytra < 0) {
            missingElytra = true;
            warn("put an elytra in your hotbar (Safe only uses hotbar items).");
            return false;
        }
        if (ready()) rightClick(elytra);
        return false;
    }

    private boolean takeoff(ClientPlayerEntity player) {
        if (!InventoryUtils.hasElytra()) {
            setPhase(Phase.EQUIP);
            return false;
        }
        if (player.isGliding()) {
            setPhase(Phase.CLIMB);
            nextRocketTick = tick + 1 + ThreadLocalRandom.current().nextInt(3);
            return false;
        }
        if (tick - phaseTick > 40) {
            setPhase(Phase.EQUIP);
            react();
            return false;
        }
        if (player.isOnGround()) {
            airTicks = 0;
            takeoffJump = ready() && tick >= knockbackUntil;
        } else {
            airTicks++;
            takeoffJump = airTicks > releaseTicks && !player.input.playerInput.jump() && tick >= knockbackUntil;
        }
        return false;
    }

    private boolean climb(ClientPlayerEntity player) {
        if (!player.isGliding()) {
            setPhase(InventoryUtils.hasElytra() ? Phase.TAKEOFF : Phase.EQUIP);
            return false;
        }
        if (player.getY() - target.getY() >= height) {
            setPhase(Phase.DIVE);
            react();
            return false;
        }
        int rockets = slot(s -> s.isOf(Items.FIREWORK_ROCKET));
        if (rockets < 0) {
            warn("put firework rockets in your hotbar.");
            setPhase(Phase.DIVE);
            return false;
        }
        if (!ready()) return false;
        if (!SimInput.select(rockets)) {
            gap();
            return false;
        }
        boolean slow = player.getVelocity().lengthSquared() < 0.16;
        boolean due = tick >= nextRocketTick || (slow && tick - lastRocketTick >= 8);
        if (due && useClear() && SimInput.use()) {
            lastRocketTick = tick;
            nextRocketTick = tick + 18 + ThreadLocalRandom.current().nextInt(13);
        }
        return false;
    }

    private boolean dive(ClientPlayerEntity player) {
        if (!player.isGliding()) {
            if (player.isOnGround()) {
                setPhase(Phase.EQUIP);
                react();
            } else {
                setPhase(Phase.FALL);
            }
            return false;
        }
        double dy = player.getY() - target.getY();
        double hd = horizontalDistance(player);
        if (dy < 2.0 && hd > 8.0 && slot(s -> s.isOf(Items.FIREWORK_ROCKET)) >= 0) {
            setPhase(Phase.CLIMB);
            nextRocketTick = tick + 1 + ThreadLocalRandom.current().nextInt(3);
            return false;
        }
        int chest = slot(SafeMacePilot::isChestplate);
        if (chest < 0) {
            warn("put a chestplate in your hotbar (right-clicking it takes the elytra off for the smash).");
            return false;
        }
        if (player.getInventory().getSelectedSlot() != chest) {
            if (ready()) SimInput.select(chest);
            return false;
        }
        boolean above = dy > 3.0 && (hd <= 3.5 || (player.distanceTo(target) < 12f && dy >= hd));
        if (above && useClear() && SimInput.use()) {
            setPhase(Phase.FALL);
        }
        return false;
    }

    private boolean fall(ClientPlayerEntity player) {
        if (player.isGliding()) {
            setPhase(Phase.DIVE);
            return false;
        }
        if (player.isOnGround()) {
            setPhase(Phase.EQUIP);
            react();
            return false;
        }
        int mace = slot(s -> s.isOf(Items.MACE));
        if (mace < 0) {
            warn("put a mace in your hotbar.");
            return false;
        }
        if (!SimInput.select(mace)) return false;
        if (player.getVelocity().y >= 0 || fallen() < MIN_FALL || tick - lastAttackTick < 10) return false;
        if (crosshairEntity() != target || !SimInput.attackReady()) return false;
        float cooldown = player.getAttackCooldownProgress(0.5f);
        if (cooldown < 0.9f && !(groundBelow(player) < 1.2 && cooldown >= 0.5f)) return false;
        if (!SimInput.attack()) return false;
        lastAttackTick = tick;
        airPeakY = player.getY();
        if (reallyWorld) return true;
        setPhase(Phase.EQUIP);
        react();
        return false;
    }

    private void noTarget(ClientPlayerEntity player) {
        if (!player.isOnGround()) return;
        setPhase(Phase.EQUIP);
        if (!autoChest || !InventoryUtils.hasElytra() || !ready()) return;
        if (player.isUsingItem() || SimInput.busy()) return;
        int chest = slot(SafeMacePilot::isChestplate);
        if (chest >= 0) rightClick(chest);
    }

    public void input(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (idle || player == null || target == null) return;
        if (phase != Phase.TAKEOFF && phase != Phase.FALL) return;
        if (tick < knockbackUntil) {
            event.setDirectional(false, false, false, false, false, false, false);
            return;
        }
        if (phase == Phase.TAKEOFF) {
            event.setDirectional(player.isOnGround(), false, false, false, false, false, takeoffJump);
            return;
        }
        float yaw = player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        double sin = MathHelper.sin(yaw), cos = MathHelper.cos(yaw);
        Vec3d them = target.getEntityPos().add(lead(Stage.ATTACKING));
        Vec3d drift = player.getVelocity();
        double tx = them.x - (player.getX() + drift.x * 3), tz = them.z - (player.getZ() + drift.z * 3);
        double ahead = -tx * sin + tz * cos, side = tx * cos + tz * sin;
        event.setDirectional(ahead > 0.3, ahead < -0.3, side > 0.3, side < -0.3, false, false, false);
    }

    public void mouse(MouseRotationEvent event) {
        ClientPlayerEntity player = mc.player;
        if (idle || missingElytra || player == null || target == null) {
            aim.reset();
            return;
        }
        Vec3d eyes = player.getEyePos();
        switch (phase) {
            case EQUIP, TAKEOFF, CLIMB -> {
                Box box = target.getBoundingBox().offset(lead(Stage.FLYING_UP));
                Vec3d center = box.getCenter();
                double top = target.getY() + height;
                Vec3d point = new Vec3d(center.x, top, center.z);
                if (Math.hypot(center.x - eyes.x, center.z - eyes.z) < 3.0) {
                    Vec3d ahead = Vec3d.fromPolar(0f, player.getYaw()).multiply(3.0);
                    point = new Vec3d(eyes.x + ahead.x, top, eyes.z + ahead.z);
                }
                aim.apply(event, eyes, point, point, "climb", AIM_SPEED, HUMANIZE, false, 10f, 0.8f);
            }
            case DIVE -> {
                Box box = target.getBoundingBox().offset(lead(Stage.TARGETTING));
                Vec3d center = box.getCenter();
                Vec3d point = horizontalDistance(player) < 1.5 ? nearestToLook(player, eyes, box) : center;
                aim.apply(event, eyes, point, center, target, AIM_SPEED, HUMANIZE, onBox(player, eyes, box),
                        BotAim.angularSize(eyes, box), 1f);
            }
            case FALL -> {
                Box box = target.getBoundingBox();
                Vec3d center = box.getCenter();
                Vec3d point = horizontalDistance(player) < 1.5 ? nearestToLook(player, eyes, box)
                        : new Vec3d(center.x, box.minY + (box.maxY - box.minY) * 0.6, center.z);
                aim.apply(event, eyes, point, center, target, AIM_SPEED, HUMANIZE, onBox(player, eyes, box),
                        BotAim.angularSize(eyes, box), 1f);
            }
        }
    }

    private void rightClick(int slot) {
        if (!SimInput.select(slot)) {
            gap();
            return;
        }
        if (useClear() && SimInput.use()) gap();
    }

    private boolean useClear() {
        if (!SimInput.useReady()) return false;
        HitResult hit = mc.crosshairTarget;
        if (hit == null || hit.getType() == HitResult.Type.MISS) return true;
        return hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof PlayerEntity;
    }

    private void setPhase(Phase next) {
        if (phase == next) return;
        phase = next;
        phaseTick = tick;
        if (next == Phase.TAKEOFF) {
            airTicks = 0;
            releaseTicks = 1 + ThreadLocalRandom.current().nextInt(2);
        }
    }

    private void react() {
        waitUntil = tick + 1 + ThreadLocalRandom.current().nextInt(4);
    }

    private void gap() {
        waitUntil = tick + 1 + ThreadLocalRandom.current().nextInt(2);
    }

    private boolean ready() {
        return tick >= waitUntil;
    }

    private void warn(String message) {
        if (message.equals(warned)) return;
        warned = message;
        LbChat.chat("MaceTarget (Safe): " + message);
    }

    private Vec3d lead(Stage stage) {
        if (!prediction || !predictor.isMoving()) return Vec3d.ZERO;
        return predictor.getPredictedPosition(target, stage).subtract(target.getEntityPos());
    }

    private void trackFall(ClientPlayerEntity player) {
        double y = player.getY();
        if (player.isOnGround()) {
            airPeakY = y;
        } else if (player.isGliding()) {
            airPeakY = player.getVelocity().y > -0.5 ? y + 1.0 : Math.max(airPeakY, y);
        } else {
            airPeakY = Math.max(airPeakY, y);
        }
    }

    private double fallen() {
        return Math.min(airPeakY - mc.player.getY(), mc.player.fallDistance);
    }

    private double horizontalDistance(ClientPlayerEntity player) {
        return Math.hypot(target.getX() - player.getX(), target.getZ() - player.getZ());
    }

    private double groundBelow(ClientPlayerEntity player) {
        double feet = player.getY();
        double headGap = feet - target.getBoundingBox().maxY;
        BlockPos pos = player.getBlockPos();
        for (int i = 0; i <= 6; i++) {
            BlockPos below = pos.down(i);
            if (!mc.world.getBlockState(below).getCollisionShape(mc.world, below).isEmpty()) {
                return Math.min(headGap < 0 ? 99 : headGap, feet - (below.getY() + 1));
            }
        }
        return headGap < 0 ? 99 : headGap;
    }

    private static boolean onBox(ClientPlayerEntity player, Vec3d eyes, Box box) {
        Vec3d look = Vec3d.fromPolar(player.getPitch(), player.getYaw());
        return box.contract(0.15, 0.4, 0.15).raycast(eyes, eyes.add(look.multiply(64.0))).isPresent();
    }

    private static Vec3d nearestToLook(ClientPlayerEntity player, Vec3d eyes, Box box) {
        Vec3d along = eyes.add(Vec3d.fromPolar(player.getPitch(), player.getYaw()).multiply(eyes.distanceTo(box.getCenter())));
        Box core = box.contract(0.12, 0.25, 0.12);
        return new Vec3d(MathHelper.clamp(along.x, core.minX, core.maxX), MathHelper.clamp(along.y, core.minY, core.maxY),
                MathHelper.clamp(along.z, core.minZ, core.maxZ));
    }

    private static Entity crosshairEntity() {
        return mc.crosshairTarget instanceof EntityHitResult hit ? hit.getEntity() : null;
    }

    private static boolean isChestplate(ItemStack stack) {
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        return equippable != null && equippable.slot() == EquipmentSlot.CHEST && !stack.isOf(Items.ELYTRA);
    }

    private static int slot(Predicate<ItemStack> test) {
        for (int i = 0; i < 9; i++) if (test.test(mc.player.getInventory().getStack(i))) return i;
        return -1;
    }
}
