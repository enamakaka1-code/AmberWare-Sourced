package amberware.modules.impl.combat.backtrack;

public class Chronometer {
    private volatile long lastUpdate;

    public Chronometer() {
        this(0L);
    }

    public Chronometer(long lastUpdate) {
        this.lastUpdate = lastUpdate;
    }

    public long getElapsed() {
        return System.currentTimeMillis() - lastUpdate;
    }

    public boolean hasElapsed(long ms) {
        return lastUpdate + ms < System.currentTimeMillis();
    }

    public boolean hasElapsed() {
        return hasElapsed(0L);
    }

    public boolean hasAtLeastElapsed(long ms) {
        return lastUpdate + ms <= System.currentTimeMillis();
    }

    public void reset() {
        this.lastUpdate = System.currentTimeMillis();
    }

    public void reset(long lastUpdate) {
        this.lastUpdate = lastUpdate;
    }

    public void waitForAtLeast(long ms) {
        this.lastUpdate = Math.max(this.lastUpdate, System.currentTimeMillis() + ms);
    }
}
