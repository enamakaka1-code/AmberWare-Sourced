package amberware.modules.impl.combat.backtrack;

import amberware.events.api.EventHandler;
import amberware.lb.LbBlink;
import amberware.lb.LbModule;
import amberware.lb.LbTargets;
import amberware.lb.ModeGroup;
import amberware.lb.NoneMode;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbTickPacketProcessEvent;
import amberware.modules.impl.combat.backtrack.modes.BacktrackEspBox;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.network.packet.c2s.play.CommandExecutionC2SPacket;
import net.minecraft.network.packet.s2c.common.DisconnectS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.HealthUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public class Backtrack extends LbModule {
    public static volatile BooleanSupplier velocityOwnsIncomingQueue = amberware.modules.impl.combat.velocity.modes.VelocityReduce::ownsIncomingBlinkQueue;
    public static volatile BooleanSupplier velocityBlocksBacktrack = amberware.modules.impl.combat.velocity.modes.VelocityReduce::backtrackBlocked;

    private static Backtrack instance;

    public record EspData(Entity entity, Vec3d pos) {
    }

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Holds no packets, so it does nothing: Backtrack can't be made safe (delaying the server's packets shows up as uneven ping to Grim's transactions and Matrix/Vulcan ping checks). Turn off to backtrack (kick risk)")
            .setValue(true);

    private final SliderSettings minRange = new SliderSettings("Min Range", "Closest distance an enemy is backtracked at")
            .range(0f, 10f).setValue(1f);
    private final SliderSettings maxRange = new SliderSettings("Max Range", "Farthest distance an enemy is backtracked at")
            .range(0f, 10f).setValue(3f);
    private final SliderSettings minDelay = new SliderSettings("Min Delay", "Shortest time packets are held back, in ms")
            .range(0, 1000).setValue(100);
    private final SliderSettings maxDelay = new SliderSettings("Max Delay", "Longest time packets are held back, in ms")
            .range(0, 1000).setValue(150);
    private final SliderSettings minNextBacktrackDelay = new SliderSettings("Min Next Backtrack Delay",
            "Shortest pause before backtracking again after a backtrack ends, in ms")
            .range(0, 2000).setValue(0);
    private final SliderSettings maxNextBacktrackDelay = new SliderSettings("Max Next Backtrack Delay",
            "Longest pause before backtracking again after a backtrack ends, in ms")
            .range(0, 2000).setValue(10);
    private final SliderSettings trackingBuffer = new SliderSettings("Tracking Buffer",
            "Keeps backtracking this long after the enemy left the range, in ms")
            .range(0, 2000).setValue(500);
    private final SliderSettings chance = new SliderSettings("Chance", "Chance in percent that an attack starts backtracking")
            .range(0f, 100f).setValue(50f);

    private final BooleanSetting pauseOnHurtTime = new BooleanSetting("Pause On Hurt Time",
            "Pauses while the enemy is still in its hurt animation").setValue(false);
    private final SliderSettings hurtTime = new SliderSettings("Hurt Time", "Pause while the enemy's hurt time is at least this")
            .range(0, 10).setValue(3).visible(pauseOnHurtTime::isValue);

    private final SelectSetting targetMode = new SelectSetting("Target Mode",
            "Attack backtracks the entity you hit, Range the closest enemy in range")
            .value("Attack", "Range").selected("Attack");
    private final SliderSettings lastAttackTimeToWork = new SliderSettings("Last Attack Time To Work",
            "Only works this long after your last attack, in ms")
            .range(0, 5000).setValue(1000);

    private final Chronometer chronometer = new Chronometer();
    private final Chronometer trackingBufferChronometer = new Chronometer();
    private final Chronometer attackChronometer = new Chronometer();

    private volatile boolean shouldPause = false;

    private volatile Entity target = null;
    private final TrackedEntityPosition position = new TrackedEntityPosition();

    private volatile boolean chancePassed;
    public volatile int currentDelay;

    private final ModeGroup espMode;

    public Backtrack() {
        super("Backtrack", "Delays enemy movement packets so you can hit where they were", ModuleCategory.COMBAT);
        settings(safe, minRange, maxRange, minDelay, maxDelay, minNextBacktrackDelay, maxNextBacktrackDelay, trackingBuffer,
                chance, pauseOnHurtTime, hurtTime, targetMode, lastAttackTimeToWork);
        espMode = new ModeGroup(this, "Esp", "How the enemy's real position is shown", "Box");
        new BacktrackEspBox(espMode, this::getEspData);
        new NoneMode(espMode);

        instance = this;
        chancePassed = rollChance();
        currentDelay = randomDelay();
    }

    public static Backtrack getInstance() {
        return instance;
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (!running() || event.isOutgoing() || safe.isValue()) {
            return;
        }

        if (velocityOwnsIncomingQueue.getAsBoolean()) {
            return;
        }

        Packet<?> packet = event.getPacket();
        boolean shouldCancel = shouldCancelPackets();
        boolean hasQueuedIncoming = hasQueuedIncoming();

        if (packet == null) {
            if (shouldCancel || hasQueuedIncoming) {
                event.setAction(LbBlink.Action.PASS);
            }
            return;
        }

        if (!hasQueuedIncoming && !shouldCancel) {
            return;
        }

        if (packet instanceof ChatMessageC2SPacket || packet instanceof GameMessageS2CPacket
                || packet instanceof CommandExecutionC2SPacket) {
            event.setAction(LbBlink.Action.PASS);
            return;
        }

        if (packet instanceof PlayerPositionLookS2CPacket || packet instanceof DisconnectS2CPacket) {
            clear(true, false, true);
            return;
        }

        if (packet instanceof PlaySoundS2CPacket sound && sound.getSound().value() == SoundEvents.ENTITY_PLAYER_HURT) {
            event.setAction(LbBlink.Action.PASS);
            return;
        }

        if (packet instanceof HealthUpdateS2CPacket health && health.getHealth() <= 0) {
            clear(true, false, true);
            return;
        }

        Entity currentTarget = target;
        if (currentTarget == null) {
            return;
        }
        Vec3d pos = position.handlePacket(packet, mc.world, currentTarget);
        if (pos != null && mc.player != null) {
            if (squaredBoxedDistanceAt(currentTarget, pos) < LbTargets.squaredBoxedDistance(currentTarget)) {
                event.setAction(LbBlink.Action.FLUSH);
                return;
            }
        }

        event.setAction(LbBlink.Action.QUEUE);
    }

    @EventHandler
    public void onTickPacketProcess(LbTickPacketProcessEvent event) {
        if (!running()) {
            return;
        }

        if (safe.isValue()) {
            if (target != null) {
                clear(false, false, true);
            }
            return;
        }

        if (velocityOwnsIncomingQueue.getAsBoolean()) {
            return;
        }

        boolean hadQueuedIncoming = hasQueuedIncoming();

        if (shouldCancelPackets()) {
            long now = System.currentTimeMillis();
            long delay = currentDelay;
            LbBlink.flush(snapshot -> !snapshot.outgoing() && snapshot.timestamp() <= now - delay);
        } else if (hadQueuedIncoming) {
            LbBlink.flush(false);
            clear(true, false, true);
        }

        if (!hasQueuedIncoming()) {
            currentDelay = randomDelay();
        }
    }

    @EventHandler
    public void onAttack(LbAttackEntityEvent event) {
        if (!running() || safe.isValue()) {
            return;
        }

        attackChronometer.reset();
        chancePassed = rollChance();

        if (!targetMode.isSelected("Attack")) {
            return;
        }

        processTarget(event.getEntity());
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (!running() || safe.isValue()) {
            return;
        }

        if (!targetMode.isSelected("Range")) {
            return;
        }

        Entity enemy = findEnemy(minRange.getValue(), maxRange.getValue());

        if (enemy == null) {
            clear(true, false, true);
            return;
        }

        processTarget(enemy);
    }

    private void processTarget(Entity enemy) {
        shouldPause = enemy instanceof LivingEntity living && living.hurtTime >= hurtTime.getInt();

        if (!shouldBacktrack(enemy)) {
            return;
        }

        if (enemy != target) {
            clear(true, false, false);

            position.setBaseFrom(enemy);
        }

        target = enemy;
    }

    @Override
    public void onEnabled() {
        clear(false, false, true);
    }

    @Override
    public void onDisabled() {
        if (mc.getNetworkHandler() == null) {
            clear(false, true, true);
        } else {
            clear(true, false, true);
        }
    }

    private void clear(boolean handlePackets, boolean clearOnly, boolean resetChronometer) {
        if (handlePackets && !clearOnly) {
            LbBlink.flush(false);
        } else if (clearOnly) {
            LbBlink.QUEUE.removeIf(snapshot -> !snapshot.outgoing());
        }

        if (target != null && resetChronometer) {
            chronometer.waitForAtLeast(randomBetween(minNextBacktrackDelay.getInt(), maxNextBacktrackDelay.getInt()));
        }

        target = null;
        position.setBase(Vec3d.ZERO);
    }

    private boolean shouldBacktrack(Entity target) {
        ClientPlayerEntity player = mc.player;
        if (player == null) {
            return false;
        }

        double distance = Math.sqrt(LbTargets.squaredBoxedDistance(target));
        boolean inRange = distance >= minRange.getValue() && distance <= maxRange.getValue();

        if (inRange) {
            trackingBufferChronometer.reset();
        }

        return (inRange || !trackingBufferChronometer.hasElapsed(trackingBuffer.getInt()))
                && LbTargets.shouldBeAttacked(target)
                && player.age > 10
                && chancePassed
                && chronometer.hasElapsed()
                && !shouldPause()
                && !attackChronometer.hasElapsed(lastAttackTimeToWork.getInt())
                && !velocityBlocksBacktrack.getAsBoolean();
    }

    public boolean isLagging() {
        return running() && !safe.isValue() && hasQueuedIncoming();
    }

    private boolean shouldPause() {
        return pauseOnHurtTime.isValue() && shouldPause;
    }

    public boolean shouldCancelPackets() {
        Entity currentTarget = target;
        return !safe.isValue() && currentTarget != null && currentTarget.isAlive() && shouldBacktrack(currentTarget);
    }

    private boolean hasQueuedIncoming() {
        for (LbBlink.Snapshot snapshot : LbBlink.QUEUE) {
            if (!snapshot.outgoing()) return true;
        }
        return false;
    }

    private EspData getEspData() {
        Entity entity = target;
        if (entity == null) {
            return null;
        }
        return new EspData(entity, position.getBase());
    }

    private double squaredBoxedDistanceAt(Entity entity, Vec3d pos) {
        return entity.getBoundingBox().offset(pos.subtract(entity.getEntityPos())).squaredMagnitude(mc.player.getEyePos());
    }

    private Entity findEnemy(float min, float max) {
        if (mc.world == null || mc.player == null) return null;
        double minSq = min * min, maxSq = max * max;
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : mc.world.getEntities()) {
            if (!LbTargets.shouldBeAttacked(entity)) continue;
            double distance = LbTargets.squaredBoxedDistance(entity);
            if (distance < minSq || distance > maxSq) continue;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entity;
            }
        }
        return best;
    }

    private boolean rollChance() {
        return ThreadLocalRandom.current().nextFloat() * 100f < chance.getValue();
    }

    private int randomDelay() {
        return randomBetween(minDelay.getInt(), maxDelay.getInt());
    }

    private static int randomBetween(int a, int b) {
        int min = Math.min(a, b), max = Math.max(a, b);
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }
}
