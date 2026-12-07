package amberware.modules.impl.combat.pvpbot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;

final class FightRecorder {
    private static final String BUILD = buildTime();

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final StringBuilder csv = new StringBuilder();
    private final String prefix;
    private float lastYaw, lastPitch;
    private final ConcurrentLinkedQueue<String> notes = new ConcurrentLinkedQueue<>();

    private PlayerEntity opponent;
    private int ticks, idleTicks;
    private int lastOurHurt, lastTheirHurt;
    private int landed, taken, crits, clicks, whiffs;
    private int combo, longestCombo, theirCombo, theirLongestCombo;
    private String firstHit;
    private double hitDistanceSum;
    private int readyNotOnTarget, tooClose, notSprintingHits;
    private boolean clickedThisTick, critThisTick;
    private String clickLabel = "";
    private int measureLandedAt = -1, measureTakenAt = -1;
    private Vec3d landedStartPos, landedDir, takenStartPos, takenDir;
    private double kbGivenSum, kbTakenSum;
    private int kbGivenCount, kbTakenCount;
    private double theirMaxReach, theirReachSum;
    private int pingSum, pingCount, alerts;
    private String lastSaved;

    FightRecorder(String prefix) {
        this.prefix = prefix;
    }

    String lastSaved() {
        return lastSaved;
    }

    boolean active() {
        return opponent != null;
    }

    void click(String label, boolean crit) {
        clickedThisTick = true;
        critThisTick = crit;
        clickLabel = label;
        clicks++;
        if (label.equals("air click") || label.equals("miss")) whiffs++;
    }

    static boolean isAlert(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains(" failed ") || lower.contains(" flagged ") || lower.contains("mlsac") && lower.contains("%");
    }

    void note(String text) {
        if (opponent != null) notes.add(text.replace(',', ';').replace('\n', ' ').trim());
    }

    void tick(PlayerEntity target, double distance, float cooldown, boolean onTarget, String mode,
              boolean w, boolean a, boolean s, boolean d, boolean jump, boolean sprint, String holdReason, boolean critStyle) {
        if (target == null) {
            if (opponent != null && ++idleTicks > 40) finish("target gone");
            return;
        }
        if (opponent != target) {
            if (opponent != null) finish("switched target");
            start(target);
        }
        idleTicks = 0;
        ticks++;

        int ourHurt = mc.player.hurtTime;
        int theirHurt = target.hurtTime;
        boolean weGotHit = ourHurt > lastOurHurt;
        boolean weLanded = theirHurt > lastTheirHurt;
        lastOurHurt = ourHurt;
        lastTheirHurt = theirHurt;

        if (measureLandedAt >= 0 && ticks - measureLandedAt == 6) {
            kbGivenSum += along(target.getEntityPos().subtract(landedStartPos), landedDir);
            kbGivenCount++;
            measureLandedAt = -1;
        }
        if (measureTakenAt >= 0 && ticks - measureTakenAt == 6) {
            kbTakenSum += along(mc.player.getEntityPos().subtract(takenStartPos), takenDir);
            kbTakenCount++;
            measureTakenAt = -1;
        }
        var entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        if (entry != null) {
            pingSum += entry.getLatency();
            pingCount++;
        }
        if (weLanded) {
            measureLandedAt = ticks;
            landedStartPos = target.getEntityPos();
            landedDir = target.getEntityPos().subtract(mc.player.getEntityPos());
            landed++;
            combo++;
            longestCombo = Math.max(longestCombo, combo);
            theirCombo = 0;
            hitDistanceSum += distance;
            if (firstHit == null) firstHit = "you";
        }
        if (weGotHit) {
            measureTakenAt = ticks;
            takenStartPos = mc.player.getEntityPos();
            takenDir = mc.player.getEntityPos().subtract(target.getEntityPos());
            theirMaxReach = Math.max(theirMaxReach, distance);
            theirReachSum += distance;
            taken++;
            theirCombo++;
            theirLongestCombo = Math.max(theirLongestCombo, theirCombo);
            combo = 0;
            if (firstHit == null) firstHit = "them";
        }
        if (clickedThisTick && !clickLabel.equals("air click") && !clickLabel.equals("miss")) {
            if (critThisTick) crits++;
            if (!mc.player.isSprinting() && !critThisTick) notSprintingHits++;
        }
        if (cooldown >= 0.91f && !onTarget && distance <= 3.2) readyNotOnTarget++;
        if (distance < 2.0) tooClose++;
        StringBuilder alert = new StringBuilder();
        for (String note; (note = notes.poll()) != null; ) {
            if (!alert.isEmpty()) alert.append(" | ");
            alert.append(note);
            alerts++;
        }

        Vec3d eyes = mc.player.getEyePos();
        float yaw = mc.player.getYaw(), pitch = mc.player.getPitch();
        float[] toThem = BotAim.rotationTo(eyes, target.getBoundingBox().getCenter());
        float turnYaw = ticks == 1 ? 0f : yaw - lastYaw, turnPitch = ticks == 1 ? 0f : pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;

        csv.append(ticks).append(',').append(String.format("%.2f", distance)).append(',')
                .append(String.format("%.2f", cooldown)).append(',').append(onTarget ? 1 : 0).append(',')
                .append(mode).append(',')
                .append(w ? "W" : "").append(a ? "A" : "").append(s ? "S" : "").append(d ? "D" : "")
                .append(jump ? "J" : "").append(sprint ? "R" : "").append(',')
                .append(mc.player.isSprinting() ? 1 : 0).append(',').append(mc.player.isOnGround() ? 1 : 0).append(',')
                .append(clickedThisTick ? clickLabel : "").append(',')
                .append(weLanded ? "LANDED" : "").append(',').append(weGotHit ? "TAKEN" : "").append(',')
                .append(String.format("%.1f", mc.player.getHealth() + mc.player.getAbsorptionAmount())).append(',')
                .append(String.format("%.1f", target.getHealth() + target.getAbsorptionAmount())).append(',')
                .append(holdReason).append(',').append(critStyle ? "crit" : "kb").append(',')
                .append(target.isSprinting() ? 1 : 0).append(',').append(target.isOnGround() ? 1 : 0).append(',')
                .append(target.hurtTime).append(',').append(target.handSwinging ? 1 : 0).append(',')
                .append(String.format("%.2f", Math.hypot(target.getVelocity().x, target.getVelocity().z))).append(',')
                .append(String.format("%.2f", Math.hypot(mc.player.getVelocity().x, mc.player.getVelocity().z))).append(',')
                .append(PacketGuard.lastTrace()).append(',').append(alert).append(',')
                .append(String.format("%.2f,%.2f,%.2f,%.2f,%.1f", turnYaw, turnPitch, MathHelper.wrapDegrees(yaw - toThem[0]),
                        pitch - toThem[1], BotAim.angularSize(eyes, target.getBoundingBox()))).append('\n');
        clickedThisTick = false;
        critThisTick = false;
        clickLabel = "";

        if (!target.isAlive()) finish("they died");
        else if (!mc.player.isAlive()) finish("you died");
    }

    private static double along(Vec3d moved, Vec3d direction) {
        double length = Math.hypot(direction.x, direction.z);
        if (length < 1.0E-4) return Math.hypot(moved.x, moved.z);
        return (moved.x * direction.x + moved.z * direction.z) / length;
    }

    void stop() {
        if (opponent != null) finish("stopped");
    }

    private void start(PlayerEntity target) {
        opponent = target;
        ticks = idleTicks = 0;
        lastOurHurt = mc.player.hurtTime;
        lastTheirHurt = target.hurtTime;
        landed = taken = crits = clicks = whiffs = 0;
        combo = longestCombo = theirCombo = theirLongestCombo = 0;
        firstHit = null;
        hitDistanceSum = 0;
        readyNotOnTarget = tooClose = notSprintingHits = 0;
        measureLandedAt = measureTakenAt = -1;
        kbGivenSum = kbTakenSum = 0;
        kbGivenCount = kbTakenCount = 0;
        theirMaxReach = theirReachSum = 0;
        pingSum = pingCount = alerts = 0;
        notes.clear();
        csv.setLength(0);
        csv.append("tick,distance,cooldown,onTarget,mode,keys,sprinting,onGround,click,landed,taken,yourHp,theirHp,"
                + "whyNoHit,style,theySprint,theyOnGround,theirHurtTime,theySwing,theirSpeed,yourSpeed,packets,alert,"
                + "turnYaw,turnPitch,offYaw,offPitch,theirSize\n");
    }

    private void finish(String reason) {
        String name = opponent.getName().getString();
        opponent = null;
        if (ticks < 20) return;
        String summary = String.format("# Fight vs %s (%s, %.1fs, build %s)%n"
                        + "# landed %d, taken %d, first hit: %s%n"
                        + "# best combo: you %d, them %d%n"
                        + "# crits %d of %d clicks (%d of them swings at air), non-sprint non-crit hits %d%n"
                        + "# average distance when you landed: %.2f%n"
                        + "# ticks charged and in reach but not aiming at them: %d%n"
                        + "# ticks closer than 2 blocks: %d%n"
                        + "# knockback: your hits send them %.2f blocks, theirs send you %.2f (how far each really flew in 6 ticks)%n"
                        + "# their hits on you came from %.2f blocks on average, %.2f at most (vanilla reach is 3.0)%n"
                        + "# your ping: %d ms%n"
                        + "# anti-cheat alerts in chat: %d (alert column)%n"
                        + "# packets = what the tick before sent, in order: A attack, I entity interact, S swing, U use item, "
                        + "B block click, D dig, P other action, H hotbar slot, C sprint/sneak, M movement, E tick end, "
                        + "T teleport confirm%n",
                name, reason, ticks / 20f, BUILD, landed, taken, firstHit == null ? "-" : firstHit,
                longestCombo, theirLongestCombo, crits, clicks, whiffs, notSprintingHits,
                landed == 0 ? 0 : hitDistanceSum / landed, readyNotOnTarget, tooClose,
                kbGivenCount == 0 ? 0 : kbGivenSum / kbGivenCount, kbTakenCount == 0 ? 0 : kbTakenSum / kbTakenCount,
                taken == 0 ? 0 : theirReachSum / taken, theirMaxReach, pingCount == 0 ? 0 : pingSum / pingCount, alerts);
        csv.insert(0, summary);
        lastSaved = save();
    }

    private static String buildTime() {
        try {
            long time = 0;
            for (String name : new String[]{"FightRecorder", "PvPBot", "MaceBot", "BotAim", "PacketGuard", "Tactics",
                    "Enemies", "Ballistics", "TargetTracker", "HumanKeys"}) {
                java.net.URL url = FightRecorder.class.getResource(name + ".class");
                if (url != null) time = Math.max(time, url.openConnection().getLastModified());
            }
            if (time <= 0) return "?";
            return java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"));
        } catch (IOException e) {
            return "?";
        }
    }

    private String save() {
        try {
            java.nio.file.Path dir = mc.runDirectory.toPath().resolve("amberware").resolve("pvpbot");
            Files.createDirectories(dir);
            String file = prefix + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".log";
            Files.writeString(dir.resolve(file), csv.toString(), StandardCharsets.UTF_8);
            return file;
        } catch (IOException e) {
            return null;
        }
    }
}
