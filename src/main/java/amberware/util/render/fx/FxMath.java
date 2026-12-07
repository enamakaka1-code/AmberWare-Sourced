package amberware.util.render.fx;

import java.util.concurrent.ThreadLocalRandom;

public final class FxMath {
    private FxMath() {}

    public static float randomValue(float min, float max) {
        return min + ThreadLocalRandom.current().nextFloat() * (max - min);
    }

    public static double randomValue(double min, double max) {
        return min + ThreadLocalRandom.current().nextDouble() * (max - min);
    }

    public static double clamp(double min, double max, double value) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clamp(float min, float max, float value) {
        return Math.max(min, Math.min(max, value));
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    public static float smoothing(float speed, float deltaSeconds) {
        return (float) (1.0 - Math.exp(-speed * deltaSeconds));
    }
}
