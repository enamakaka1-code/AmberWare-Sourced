package amberware.screens.hud;

public final class Spring {
    private static final float SPEED = 14f;

    private float value;
    private boolean started;

    public Spring() {
    }

    public Spring(float value) {
        snap(value);
    }

    public float update(float target, float dt) {
        if (!started) {
            snap(target);
            return value;
        }
        value += (target - value) * (float) (1.0 - Math.exp(-SPEED * dt));
        if (Math.abs(target - value) < 0.05f) value = target;
        return value;
    }

    public void snap(float v) {
        value = v;
        started = true;
    }

    public float get() {
        return value;
    }
}
