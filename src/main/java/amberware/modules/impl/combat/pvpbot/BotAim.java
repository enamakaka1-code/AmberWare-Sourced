package amberware.modules.impl.combat.pvpbot;

import amberware.events.impl.MouseRotationEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public final class BotAim {
    private static final double DEGREES_PER_UNIT = 0.15;
    private static final double HEIGHT_PULL = 0.4;
    private static final float EASE_RATE = 30f;
    private static final double BAND_LOW = 0.2, BAND_HIGH = 0.1;
    private static final double REACH_FROM = 2.88, REACH_SPAN = 0.1;
    private static final float FLICK_MIN = 2.5f;

    private long lastFrameNanos;
    private float restYaw, restPitch;

    private boolean flicking;
    private float flickTime, flickDuration, flickOvershoot, flickPitchGain, flickSkew = 0.82f;
    private float tremorVelYaw, tremorVelPitch;
    private boolean humanModel;
    private float calmFollow;
    private boolean natural;
    private boolean calmPitch;
    private double smoothEyeY = Double.NaN;

    private Object followKey;
    private float lastRefYaw, lastRefPitch;
    private float followVelYaw, followVelPitch, followGain;
    private float gainDrift, gainDriftVel;
    private long reactUntil, nextAdjust;
    private boolean fastNext, fastStretch;
    private float fastMin = 0.035f, fastMax = 0.05f, fastPitchGain = 0.9f;
    private float lazyThreshold = 18f, flickReach = 1f;
    private float tickCapYaw = 70f, tickCapPitch = 50f;
    private int capTick = Integer.MIN_VALUE;
    private float tickStartYaw, tickStartPitch;

    private float wanderYaw, wanderPitch, wanderVelYaw, wanderVelPitch;
    private float stutter = 1f;
    private long stutterUntil;

    public void fastFlick() {
        quick(0.035f, 0.05f, 0.9f, false);
    }

    public void quickFlick(float minSeconds, float maxSeconds) {
        quick(minSeconds, maxSeconds, 1f, true);
    }

    private void quick(float minSeconds, float maxSeconds, float pitchGain, boolean stretch) {
        fastNext = true;
        flicking = false;
        reactUntil = 0;
        fastMin = minSeconds;
        fastMax = maxSeconds;
        fastPitchGain = pitchGain;
        fastStretch = stretch;
    }

    public void setTickCap(float yaw, float pitch) {
        tickCapYaw = yaw;
        tickCapPitch = pitch;
    }

    public void setCalmFollow(float follow) {
        calmFollow = follow;
    }

    public void setNatural(boolean on) {
        natural = on;
    }

    public void setHumanModel(boolean on) {
        humanModel = on;
    }

    public void setCalmPitch(boolean on) {
        if (on != calmPitch) smoothEyeY = Double.NaN;
        calmPitch = on;
    }

    public void reset() {
        restYaw = restPitch = 0;
        flicking = false;
        followKey = null;
        followVelYaw = followVelPitch = 0;
        wanderYaw = wanderPitch = wanderVelYaw = wanderVelPitch = 0;
        tremorVelYaw = tremorVelPitch = 0;
        smoothEyeY = Double.NaN;
        lastFrameNanos = 0;
    }

    public void apply(MouseRotationEvent event, Vec3d eyes, Vec3d point, Vec3d ref, Object key,
               float speed, float humanize, boolean onTarget, float targetSize, float precision) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0 ? 0f : Math.min(0.05f, (now - lastFrameNanos) / 1.0E9f);
        lastFrameNanos = now;
        if (dt <= 0f) return;
        float[] step = step(dt, now, mc.player.getYaw(), mc.player.getPitch(), eyes, point, ref, key, speed, humanize,
                onTarget, targetSize, precision);
        float stepYaw = step[0], stepPitch = step[1];

        if (mc.player.age != capTick) {
            capTick = mc.player.age;
            tickStartYaw = mc.player.getYaw();
            tickStartPitch = mc.player.getPitch();
        }
        float usedYaw = mc.player.getYaw() + (float) (event.getCursorDeltaX() * DEGREES_PER_UNIT) + restYaw - tickStartYaw;
        float usedPitch = mc.player.getPitch() + (float) (event.getCursorDeltaY() * DEGREES_PER_UNIT) + restPitch - tickStartPitch;
        stepYaw = MathHelper.clamp(stepYaw, Math.min(0f, -tickCapYaw - usedYaw), Math.max(0f, tickCapYaw - usedYaw));
        stepPitch = MathHelper.clamp(stepPitch, Math.min(0f, -tickCapPitch - usedPitch), Math.max(0f, tickCapPitch - usedPitch));

        double s = mc.options.getMouseSensitivity().getValue() * 0.6 + 0.2;
        double pixel = s * s * s * 8.0;
        double degreesPerPixel = pixel * DEGREES_PER_UNIT;
        restYaw += stepYaw;
        restPitch += stepPitch;
        int pixelsX = (int) (restYaw / degreesPerPixel);
        int pixelsY = (int) (restPitch / degreesPerPixel);
        restYaw -= (float) (pixelsX * degreesPerPixel);
        restPitch -= (float) (pixelsY * degreesPerPixel);
        if (pixelsX != 0 || pixelsY != 0) {
            event.setCursorDeltaX((float) (event.getCursorDeltaX() + pixelsX * pixel));
            event.setCursorDeltaY((float) (event.getCursorDeltaY() + pixelsY * pixel));
        }
    }

    float[] step(float dt, long now, float yaw, float pitch, Vec3d eyes, Vec3d point, Vec3d ref, Object key,
                 float speed, float humanize, boolean onTarget, float targetSize, float precision) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float size = Math.max(1.0f, targetSize);

        float[] refRotation = rotationTo(eyes, ref);
        if (calmPitch) {
            smoothEyeY = Double.isNaN(smoothEyeY) ? eyes.y : smoothEyeY + (eyes.y - smoothEyeY) * Math.min(1f, dt * 2.5f);
            refRotation[1] = rotationTo(new Vec3d(eyes.x, smoothEyeY, eyes.z), ref)[1];
        }
        if (key != followKey) {
            followKey = key;
            followVelYaw = followVelPitch = 0;
            flicking = false;
            followGain = humanModel ? 0.55f + random.nextFloat() * 0.25f
                    : natural ? 0.75f + random.nextFloat() * 0.2f : 0.45f + random.nextFloat() * 0.25f;
            reactUntil = fastNext ? 0 : now + (long) ((120 + random.nextInt(140)) * humanize * 1_000_000L);
        } else {
            float refVelYaw = MathHelper.clamp(MathHelper.wrapDegrees(refRotation[0] - lastRefYaw) / dt, -400f, 400f);
            float refVelPitch = MathHelper.clamp((refRotation[1] - lastRefPitch) / dt, -300f, 300f);
            gainDriftVel += (float) ((random.nextGaussian() * 1.5 - gainDrift * 1.2) * dt);
            gainDrift = MathHelper.clamp(gainDrift + gainDriftVel * dt, -0.2f, 0.2f);
            float gain = humanModel ? MathHelper.clamp(followGain + gainDrift, 0.3f, 0.9f) * (0.55f + 0.45f * precision)
                    : natural ? MathHelper.clamp(followGain + gainDrift, 0.5f, 1.0f) * (0.75f + 0.25f * precision)
                    : MathHelper.clamp(followGain + gainDrift, 0.25f, 0.85f) * (precision < 0.3f ? calmFollow : precision);
            float pitchFollow = (humanModel ? 0.6f : natural ? 0.55f : 0.35f) * (calmPitch ? 0.5f : 1f);
            float blend = Math.min(1f, dt * 6f);
            followVelYaw += (refVelYaw * gain - followVelYaw) * blend;
            followVelPitch += (refVelPitch * gain * pitchFollow - followVelPitch) * blend;
        }
        lastRefYaw = refRotation[0];
        lastRefPitch = refRotation[1];

        float wanderRange = humanModel ? size * 0.32f * humanize + (1f - precision) * 3.5f
                : natural ? size * 0.45f * humanize + (1f - precision) * 7f
                : size * 0.22f * humanize + (1f - precision) * 2.5f;
        if (calmPitch) wanderRange = Math.max(wanderRange, size * 0.42f);
        double wanderSpeed = natural ? 1.0 + wanderRange / 4.0 : 1.0;
        wanderVelYaw += (float) ((random.nextGaussian() * 6.0 * wanderSpeed - wanderYaw * 3.0) * dt);
        wanderVelPitch += (float) ((random.nextGaussian() * 5.0 * wanderSpeed - wanderPitch * 3.0) * dt);
        wanderVelYaw *= 0.95f;
        wanderVelPitch *= 0.95f;
        float wanderPitchRange = wanderRange * (calmPitch ? 0.45f : 1.4f);
        wanderYaw = MathHelper.clamp(wanderYaw + wanderVelYaw * dt, -wanderRange, wanderRange);
        wanderPitch = MathHelper.clamp(wanderPitch + wanderVelPitch * dt, -wanderPitchRange, wanderPitchRange);

        float stepYaw, stepPitch;
        if (now < reactUntil) {
            stepYaw = followVelYaw * dt * 0.4f;
            stepPitch = 0f;
        } else {
            float[] wanted = rotationTo(eyes, point);
            float errYaw = MathHelper.wrapDegrees(wanted[0] + wanderYaw - yaw);
            float errPitch = wanted[1] + wanderPitch - pitch;
            if (calmPitch && Math.abs(errPitch) < 1.5f) errPitch = 0f;
            boolean easePitch = calmPitch && (Math.abs(errPitch) <= FLICK_MIN || precision < 0.5f);
            float flickErrPitch = easePitch ? 0f : errPitch;

            if (!flicking) {
                float distance = (float) Math.hypot(errYaw, flickErrPitch * 0.7f);
                float preciseThreshold = onTarget ? size * 0.55f : Math.max(1.0f, size * 0.28f);
                float threshold = lazyThreshold + (preciseThreshold - lazyThreshold) * precision;
                boolean needs = distance > threshold
                        || (!calmPitch && onTarget && precision > 0.6f && now > nextAdjust && distance > size * 0.18f);
                if (fastNext && distance > 0.5f) {
                    fastNext = false;
                    flicking = true;
                    flickTime = 0f;
                    flickDuration = fastMin + random.nextFloat() * (fastMax - fastMin);
                    flickSkew = humanModel || natural ? 0.75f + random.nextFloat() * 0.15f : 1f;
                    flickOvershoot = 0f;
                    flickPitchGain = fastPitchGain;
                    flickReach = 1f;
                    nextAdjust = now + 400_000_000L;
                    if (fastStretch) {
                        flickDuration = Math.max(flickDuration,
                                (humanModel ? 2.3f : 1.9f) * 0.05f * Math.max(Math.abs(errYaw) / tickCapYaw, Math.abs(errPitch) / tickCapPitch));
                    }
                } else if (needs) {
                    flicking = true;
                    flickTime = 0f;
                    double fitts = 0.07 + 0.085 * (Math.log(1.0 + distance / size) / Math.log(2.0));
                    flickDuration = (float) (fitts * (6.0 / Math.max(1.0f, speed)) * (0.8 + random.nextDouble() * 0.45));
                    if (calmPitch) {
                        flickDuration *= 0.6f;
                        float spot = size * (0.18f + random.nextFloat() * 0.22f);
                        wanderYaw = random.nextBoolean() ? spot : -spot;
                        wanderVelYaw = 0f;
                        errYaw = MathHelper.wrapDegrees(wanted[0] + wanderYaw - yaw);
                        distance = (float) Math.hypot(errYaw, flickErrPitch * 0.7f);
                    }
                    flickDuration = Math.max(0.05f, flickDuration);
                    flickSkew = humanModel || natural || calmPitch ? 0.75f + random.nextFloat() * 0.15f : 1f;
                    float overshootChance = distance > 5f ? 0.55f : 0.2f;
                    flickOvershoot = random.nextFloat() < overshootChance * humanize
                            ? (random.nextFloat() * 0.12f + 0.02f) * (random.nextBoolean() ? 1f : -0.4f) : 0f;
                    flickPitchGain = easePitch ? 0f : Math.abs(errPitch) < size * 0.35f ? 0.25f : 0.6f + random.nextFloat() * 0.35f;
                    if (precision < 0.5f && Math.abs(errPitch) < (calmPitch ? 20f : 10f)) {
                        flickPitchGain = humanModel ? flickPitchGain * 0.5f : natural ? flickPitchGain * 0.6f : 0f;
                    }
                    flickReach = precision >= 0.8f ? 1f : 0.7f + random.nextFloat() * 0.2f + precision * 0.1f;
                    lazyThreshold = 14f + random.nextFloat() * 12f;
                    nextAdjust = now + (long) ((300 + random.nextInt(900)) * 1_000_000L);
                    float turnYaw = Math.abs(errYaw) * (1f + Math.abs(flickOvershoot)) * flickReach;
                    float turnPitch = Math.abs(errPitch) * flickPitchGain;
                    flickDuration = Math.max(flickDuration,
                            (humanModel ? 2.3f : 1.9f) * 0.05f * Math.max(turnYaw / tickCapYaw, turnPitch / tickCapPitch));
                }
            }

            if (flicking) {
                float before = minimumJerk(skewed(flickTime / flickDuration));
                if (calmPitch) {
                    if (now >= stutterUntil) {
                        stutterUntil = now + 50_000_000L;
                        stutter = random.nextFloat() < 0.12f ? 0f : 0.35f + random.nextFloat() * 1.4f;
                    }
                    flickTime += dt * stutter;
                } else {
                    flickTime += dt;
                }
                float after = minimumJerk(skewed(Math.min(1f, flickTime / flickDuration)));
                float share = before >= 0.999f ? 1f : MathHelper.clamp((after - before) / (1f - before), 0f, 1f);
                stepYaw = errYaw * (1f + flickOvershoot) * flickReach * share;
                stepPitch = errPitch * flickPitchGain * share;
                if (flickTime >= flickDuration) flicking = false;
            } else if (!humanModel && !natural && precision < 0.3f && calmFollow <= 0f
                    || onTarget && Math.abs(followVelYaw) < 8f && Math.abs(followVelPitch) < 8f
                    || calmPitch && !natural && !humanModel) {
                stepYaw = 0f;
                stepPitch = 0f;
            } else {
                stepYaw = followVelYaw * dt;
                stepPitch = followVelPitch * dt;
            }

            if (easePitch && errPitch != 0f) {
                stepPitch += MathHelper.clamp(errPitch * 3f * dt, -EASE_RATE * dt, EASE_RATE * dt);
            }

            if (humanize > 0f && (flicking || Math.abs(followVelYaw) > 6f)) {
                stepYaw += (float) (random.nextGaussian() * 0.05 * humanize);
                stepPitch += (float) (random.nextGaussian() * 0.03 * humanize);
            }
        }

        if ((humanModel || natural) && humanize > 0f) {
            double root = Math.sqrt(dt);
            tremorVelYaw += (float) (-3.0 * tremorVelYaw * dt + 7.3 * root * random.nextGaussian());
            tremorVelPitch += (float) (-3.0 * tremorVelPitch * dt + 4.9 * root * random.nextGaussian());
            stepYaw += tremorVelYaw * dt * humanize;
            stepPitch += tremorVelPitch * dt * humanize;
        }
        return new float[]{stepYaw, stepPitch};
    }

    static double[] swordBand(Box box, double webTop) {
        double low = box.minY + BAND_LOW, high = box.maxY - BAND_HIGH;
        if (!Double.isNaN(webTop)) low = Math.max(low, Math.min(high - 0.05, webTop + 0.2));
        return new double[]{low, high};
    }

    static Vec3d swordPoint(Vec3d eyes, Vec3d look, Box box, double[] band, double height, double nearTop,
                            double reachDistance, boolean calm, double eyeLift, double boxLift) {
        if (calm && (eyeLift != 0 || boxLift != 0)) {
            Vec3d groundEyes = eyes.add(0, -eyeLift, 0);
            Box groundBox = box.offset(0, -boxLift, 0);
            double[] groundBand = {band[0] - boxLift, band[1] - boxLift};
            return swordPoint(groundEyes, look, groundBox, groundBand, height, nearTop - boxLift, reachDistance, true, 0, 0)
                    .add(0, eyeLift, 0);
        }
        Vec3d along = eyes.add(look.multiply(eyes.distanceTo(box.getCenter())));
        Box inner = box.contract(0.12, 0.25, 0.12);
        double preferredY = box.minY + (box.maxY - box.minY) * height;
        Vec3d nearest = new Vec3d(
                MathHelper.clamp(eyes.x, inner.minX, inner.maxX),
                MathHelper.clamp(eyes.y, calm ? band[0] : inner.minY, Math.min(nearTop, calm ? band[1] : inner.maxY)),
                MathHelper.clamp(eyes.z, inner.minZ, inner.maxZ));
        double reachBlend = MathHelper.clamp((reachDistance - 2.3) / 0.4, 0.0, 1.0);
        Vec3d closest = new Vec3d(
                MathHelper.clamp(along.x, inner.minX, inner.maxX),
                MathHelper.clamp(along.y, inner.minY, inner.maxY),
                MathHelper.clamp(along.z, inner.minZ, inner.maxZ));
        Vec3d chest = new Vec3d((box.minX + box.maxX) / 2, preferredY, (box.minZ + box.maxZ) / 2);
        Vec3d point = closest.lerp(chest, 0.65);
        if (calm) {
            double margin = Math.min(0.2, (band[1] - band[0]) * 0.25), y;
            if (along.y > band[1]) y = band[1] - margin;
            else if (along.y < band[0]) y = band[0] + margin;
            else y = along.y + (preferredY - along.y) * HEIGHT_PULL;
            point = new Vec3d(point.x, y, point.z);
            double entry = rayEntry(box, eyes, point.subtract(eyes).normalize(), 8.0);
            reachBlend = entry < 0 ? reachBlend : MathHelper.clamp((entry - REACH_FROM) / REACH_SPAN, 0.0, 1.0);
        }
        point = point.lerp(nearest, reachBlend);
        if (!calm && band[0] > box.minY + 0.3 && point.y < band[0]) point = new Vec3d(point.x, band[0], point.z);
        return point;
    }

    static boolean swordSettled(Vec3d eyes, Vec3d look, Box box, double[] band, double eyeLift, double boxLift) {
        if (eyeLift != 0 || boxLift != 0) {
            return swordSettled(eyes.add(0, -eyeLift, 0), look, box.offset(0, -boxLift, 0),
                    new double[]{band[0] - boxLift, band[1] - boxLift}, 0, 0);
        }
        Box core = new Box(box.minX + 0.2, band[0], box.minZ + 0.2, box.maxX - 0.2, band[1], box.maxZ - 0.2);
        double entry = rayEntry(core, eyes, look.normalize(), 8.0);
        return entry >= 0 && rayEntry(box, eyes, look.normalize(), 8.0) <= 2.95;
    }

    static double rayEntry(Box box, Vec3d from, Vec3d dir, double max) {
        double near = 0, far = max;
        double[] origin = {from.x, from.y, from.z}, d = {dir.x, dir.y, dir.z};
        double[] low = {box.minX, box.minY, box.minZ}, high = {box.maxX, box.maxY, box.maxZ};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1.0E-9) {
                if (origin[i] < low[i] || origin[i] > high[i]) return -1;
                continue;
            }
            double a = (low[i] - origin[i]) / d[i], b = (high[i] - origin[i]) / d[i];
            near = Math.max(near, Math.min(a, b));
            far = Math.min(far, Math.max(a, b));
            if (near > far) return -1;
        }
        return near;
    }

    private float skewed(float x) {
        return (float) Math.pow(MathHelper.clamp(x, 0f, 1f), flickSkew);
    }

    private static float minimumJerk(float x) {
        float t = MathHelper.clamp(x, 0f, 1f);
        return t * t * t * (10f + t * (-15f + 6f * t));
    }

    public static float angularSize(Vec3d eyes, net.minecraft.util.math.Box box) {
        double width = Math.max(box.maxX - box.minX, box.maxZ - box.minZ);
        double distance = Math.max(0.5, eyes.distanceTo(box.getCenter()));
        return (float) Math.toDegrees(2.0 * Math.atan(width / 2.0 / distance));
    }

    public static float[] rotationTo(Vec3d from, Vec3d to) {
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return new float[]{yaw, MathHelper.clamp(pitch, -90.0f, 90.0f)};
    }
}
