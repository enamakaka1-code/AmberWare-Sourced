package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbBlink;
import amberware.lb.LbChat;
import amberware.lb.LbModules;
import amberware.lb.LbRotations;
import amberware.lb.LbTargets;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbTickPacketProcessEvent;
import amberware.modules.impl.combat.velocity.TrackedEntityPosition;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PiercingWeaponComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public class VelocityReduce extends VelocityMode {
    private static VelocityReduce instance;

    private final SliderSettings minAttackCount = setting(new SliderSettings("Min Attack Count", "Fewest attacks to make after a hit.").range(0, 20).setValue(3));
    private final SliderSettings maxAttackCount = setting(new SliderSettings("Max Attack Count", "Most attacks to make after a hit.").range(0, 20).setValue(3));
    private final SliderSettings minLagTargetRange = setting(new SliderSettings("Min Lag Target Range", "Reach at which an enemy counts as hittable while lagging.").range(0f, 20f).setValue(2f));
    private final SliderSettings maxLagTargetRange = setting(new SliderSettings("Max Lag Target Range", "Lag stops when you are this far from the enemy.").range(0f, 20f).setValue(6f));
    private final SliderSettings lagMaxDelay = setting(new SliderSettings("Lag Max Delay", "Most ticks to hold back incoming packets.").range(1, 1000).setValue(10));
    private final BooleanSetting lagRequireKillAura = setting(new BooleanSetting("Lag Require Aura", "Only lag while Aura is on.").setValue(false));
    private final SliderSettings horizontal = setting(new SliderSettings("Reduce Horizontal", "Sideways speed kept after each attack.").range(0f, 1f).setValue(0.6f));
    private final SliderSettings vertical = setting(new SliderSettings("Reduce Vertical", "Vertical speed kept after each attack.").range(0f, 1f).setValue(1.0f));

    public static class Debug extends ToggleGroup {
        final BooleanSetting chatMessage = setting(new BooleanSetting("Debug Chat Message", "Write what Reduce does into chat.").setValue(false));
        final BooleanSetting notification = setting(new BooleanSetting("Debug Notification", "Show what Reduce does as a notification (in chat).").setValue(false));

        Debug(VelocityReduce parent) {
            super(parent.getModule(), parent, "Reduce Debug", "Report what Reduce does.", false);
        }

        void notify(String message) {
            if (!enabled()) {
                return;
            }

            if (notification.isValue()) {
                LbChat.notify("Velocity", message);
            }

            if (chatMessage.isValue()) {
                LbChat.chat(message);
            }
        }
    }

    private final Debug debug = new Debug(this);

    private enum ReleaseReason {
        TARGET_REACHED(null),
        FLAG("flag"),
        SPECTATOR("spectator"),
        OUT_OF_RANGE("out of range"),
        MAX_DELAY("max delay");

        final String debugSuffix;

        ReleaseReason(String debugSuffix) {
            this.debugSuffix = debugSuffix;
        }
    }

    private volatile Entity target;
    private volatile Entity renderTarget;
    private volatile TrackedEntityPosition renderTargetPos;

    private volatile int remainingAttackCount;
    private long currentGameTick;
    private long forwardInputAttackGameTick = -1L;
    private volatile boolean receiveDamage;
    private volatile int lagTicks = -1;
    private volatile ReleaseReason releaseReason;

    public VelocityReduce(ModeGroup group) {
        super(group, "Reduce");
        instance = this;
    }

    public static boolean backtrackBlocked() {
        VelocityReduce reduce = instance;
        return reduce != null && (reduce.lagTicks >= 0 || reduce.remainingAttackCount > 0);
    }

    public static boolean ownsIncomingBlinkQueue() {
        VelocityReduce reduce = instance;
        return reduce != null && reduce.lagTicks >= 0;
    }

    public static int remainingAttackCount() {
        VelocityReduce reduce = instance;
        return reduce == null ? 0 : reduce.remainingAttackCount;
    }

    public static boolean isRunning() {
        VelocityReduce reduce = instance;
        return reduce != null && reduce.isActive() && !reduce.paused();
    }

    private boolean canLag() {
        return !lagRequireKillAura.isValue() || LbTargets.auraRunning();
    }

    private void resetRenderState() {
        renderTarget = null;
        renderTargetPos = null;
    }

    private void resetState() {
        target = null;
        resetRenderState();
        remainingAttackCount = 0;
        currentGameTick = 0L;
        forwardInputAttackGameTick = -1L;
        receiveDamage = false;
        lagTicks = -1;
        releaseReason = null;
    }

    @Override
    public void enable() {
        resetState();
    }

    @Override
    public void disable() {
        if (lagTicks >= 0) {
            LbBlink.flush(false);
        }
        resetState();
    }

    private static double sq(double value) {
        return value * value;
    }

    private void findTarget() {
        if (!canLag() && lagTicks >= 0) return;
        ClientPlayerEntity player = mc.player;
        float minRange = VelocityUtil.lower(minLagTargetRange, maxLagTargetRange);
        float maxRange = VelocityUtil.upper(minLagTargetRange, maxLagTargetRange);

        LivingEntity auraTarget = LbTargets.auraTarget();
        if (LbTargets.auraRunning() && auraTarget != null) {
            if (lagTicks == -1) {
                renderTarget = auraTarget;
            }
            if (!canLag() || LbTargets.squaredBoxedDistance(auraTarget) <= sq(minRange)) {
                target = auraTarget;
            }
            return;
        }

        double range = canLag() ? minRange : player.getEntityInteractionRange();
        EntityHitResult hit = VelocityUtil.findEntityInCrosshair(range, LbRotations.serverYaw(), LbRotations.serverPitch(),
                entity -> !entity.isRemoved() && LbTargets.shouldBeAttacked(entity));
        target = hit == null ? null : hit.getEntity();

        if (lagTicks == -1) {
            renderTarget = target;
        }

        if (target != null || lagTicks >= 0) return;

        Entity closest = null;
        double closestDistance = sq(maxRange);
        try {
            for (Entity entity : mc.world.getEntities()) {
                if (!(entity instanceof LivingEntity) || entity.isRemoved() || !LbTargets.shouldBeAttacked(entity)) continue;
                double distance = LbTargets.squaredBoxedDistance(entity);
                if (distance <= closestDistance) {
                    closestDistance = distance;
                    closest = entity;
                }
            }
        } catch (java.util.ConcurrentModificationException ignored) {
        }
        renderTarget = closest;
    }

    private boolean hasLostReduceTarget() {
        Entity reduceTarget = target;
        if (reduceTarget == null) return true;

        if (!LbTargets.auraRunning()) {
            return false;
        }

        LivingEntity auraTarget = LbTargets.auraTarget();
        if (auraTarget == null) return true;
        return auraTarget.getId() != reduceTarget.getId();
    }

    private void attackEntity(Entity entity) {
        ClientPlayerEntity player = mc.player;
        PiercingWeaponComponent piercingWeapon = player.getMainHandStack().get(DataComponentTypes.PIERCING_WEAPON);

        if (piercingWeapon != null && mc.interactionManager.getCurrentGameMode() != GameMode.SPECTATOR) {
            mc.interactionManager.attackWithPiercingWeapon(piercingWeapon);
            return;
        }

        mc.interactionManager.attackEntity(player, entity);
        player.swingHand(Hand.MAIN_HAND);
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused() || event.isSend()) return;
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return;

        Packet<?> packet = event.getPacket();

        if (lagTicks >= 0) {
            if (packet instanceof PlayerPositionLookS2CPacket) {
                releaseReason = ReleaseReason.FLAG;
            }

            TrackedEntityPosition trackedTargetPosition = renderTargetPos;
            Entity trackedTarget = renderTarget;
            if (trackedTargetPosition != null && trackedTarget != null) {
                trackedTargetPosition.handlePacket(packet, mc.world, trackedTarget);
            }

            return;
        }

        if (VelocityUtil.isLocalPlayerDamage(packet)) {
            receiveDamage = true;
        } else if (VelocityUtil.isLocalPlayerVelocity(packet) && receiveDamage) {
            receiveDamage = false;
            if (player.isUsingItem() || LbModules.scaffoldRunning()) return;

            findTarget();

            Entity renderTarget = this.renderTarget;
            if (renderTarget == null) return;

            if ((target == null && canLag()) || (target != null && !player.isSprinting())) {
                if (target != null) {
                    debug.notify("Lag... (not sprinting)");
                } else {
                    debug.notify("Lag...");
                }

                if (target == null) {
                    renderTargetPos = new TrackedEntityPosition(renderTarget);
                }
                lagTicks = Math.round(lagMaxDelay.getValue());
            } else if (target != null) {
                remainingAttackCount = VelocityUtil.randomInt(minAttackCount, maxAttackCount);
            }
        }
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (paused()) return;
        if (lagTicks >= 0 && !event.isOutgoing()) {
            event.setAction(LbBlink.Action.QUEUE);
        }
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (paused()) return;
        currentGameTick++;

        if (remainingAttackCount > 0) {
            Entity attackTarget = target;
            if (attackTarget == null || hasLostReduceTarget()) {
                remainingAttackCount = 0;
                target = null;
                return;
            }
            ClientPlayerEntity player = mc.player;
            player.setSprinting(false);
            attackEntity(attackTarget);
            forwardInputAttackGameTick = currentGameTick;
            Vec3d velocity = player.getVelocity();
            player.setVelocity(velocity.multiply(horizontal.getValue(), vertical.getValue(), horizontal.getValue()));
            remainingAttackCount--;
            if (remainingAttackCount == 0) {
                target = null;
            }
        }
    }

    @EventHandler
    public void onTickPacketProcess(LbTickPacketProcessEvent event) {
        if (paused()) return;
        ReleaseReason reason = releaseReason;
        if (reason != null) {
            LbBlink.flush(false);
            lagTicks = -1;
            resetRenderState();
            if (reason == ReleaseReason.TARGET_REACHED) {
                debug.notify("Finish lag");
                remainingAttackCount = VelocityUtil.randomInt(minAttackCount, maxAttackCount);
            } else {
                debug.notify("Finish lag (" + reason.debugSuffix + ")");
            }
            releaseReason = null;
        }
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;

        if (lagTicks > 0 && releaseReason == null) {
            lagTicks--;
            findTarget();

            TrackedEntityPosition trackedPos = renderTargetPos;
            float maxRange = VelocityUtil.upper(minLagTargetRange, maxLagTargetRange);
            if (player.getAbilities().flying) {
                releaseReason = ReleaseReason.SPECTATOR;
            } else if (target != null) {
                event.setDirectionalInput(DirectionalInput.FORWARDS);
                releaseReason = ReleaseReason.TARGET_REACHED;
            } else if (player.squaredDistanceTo(trackedPos != null ? trackedPos.getBase() : Vec3d.ZERO) > sq(maxRange)) {
                releaseReason = ReleaseReason.OUT_OF_RANGE;
            } else if (lagTicks == 0) {
                releaseReason = ReleaseReason.MAX_DELAY;
            }
        }

        if (currentGameTick == forwardInputAttackGameTick) {
            DirectionalInput input = event.getDirectionalInput();
            event.setDirectionalInput(new DirectionalInput(true, false, input.left(), input.right()));
        }
    }
}
