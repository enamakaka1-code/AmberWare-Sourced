package amberware.util.render.fx;

public class FxAnimation {
    private long start;
    private double duration;
    private double fromValue;
    private double toValue;
    private double value;
    private double prevValue;
    private FxEasing easing = FxEasing.LINEAR;
    private Runnable finishAction;

    public FxAnimation run(double target, double seconds) {
        return run(target, seconds, FxEasing.LINEAR, false);
    }

    public FxAnimation run(double target, double seconds, FxEasing easing) {
        return run(target, seconds, easing, false);
    }

    public FxAnimation run(double target, double seconds, boolean safe) {
        return run(target, seconds, FxEasing.LINEAR, safe);
    }

    public FxAnimation run(double target, double seconds, FxEasing easing, boolean safe) {
        if (safe && isAlive() && (target == fromValue || target == toValue || target == value)) return this;
        this.easing = easing;
        this.duration = seconds * 1000.0;
        this.start = System.currentTimeMillis();
        this.fromValue = value;
        this.toValue = target;
        return this;
    }

    public boolean update() {
        prevValue = value;
        boolean alive = isAlive();
        if (alive) {
            value = fromValue + (toValue - fromValue) * easing.ease(progress());
        } else {
            start = 0L;
            value = toValue;
            if (finishAction != null) {
                Runnable action = finishAction;
                finishAction = null;
                action.run();
            }
        }
        return alive;
    }

    public boolean isAlive() {
        return !isFinished();
    }

    public boolean isFinished() {
        return progress() >= 1.0;
    }

    private double progress() {
        return duration <= 0 ? 1.0 : (System.currentTimeMillis() - start) / duration;
    }

    public FxAnimation onFinished(Runnable action) {
        this.finishAction = action;
        return this;
    }

    public FxAnimation setDuration(double millis) {
        this.duration = millis;
        return this;
    }

    public FxAnimation setEasing(FxEasing easing) {
        this.easing = easing;
        return this;
    }

    public float get() {
        return (float) value;
    }

    public double getValue() {
        return value;
    }

    public float getPrev() {
        return (float) prevValue;
    }

    public double getToValue() {
        return toValue;
    }

    public void set(double v) {
        start = 0L;
        duration = 0;
        fromValue = toValue = value = prevValue = v;
    }
}
