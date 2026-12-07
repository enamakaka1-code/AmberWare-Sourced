package amberware.lb;

import net.minecraft.client.MinecraftClient;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;

public final class LbSequence {
    private static final List<LbSequence> ACTIVE = new CopyOnWriteArrayList<>();
    private static final String THREAD_NAME = "amberware-sequence";

    @FunctionalInterface
    public interface Body {
        void run(LbSequence s) throws Exception;
    }

    private static final class Cancelled extends RuntimeException {
        Cancelled() {
            super(null, null, false, false);
        }
    }

    private final Object owner;
    private final Body body;
    private final Semaphore toSequence = new Semaphore(0);
    private final Semaphore toCaller = new Semaphore(0);
    private Thread thread;
    private int ticks;
    private volatile boolean cancelled, done;

    private LbSequence(Object owner, Body body) {
        this.owner = owner;
        this.body = body;
    }

    public static LbSequence start(Object owner, Body body) {
        LbSequence sequence = new LbSequence(owner, body);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.isOnThread() && !Thread.currentThread().getName().equals(THREAD_NAME)) {
            mc.execute(() -> sequence.begin());
            return sequence;
        }
        sequence.begin();
        return sequence;
    }

    private void begin() {
        LbSequence sequence = this;
        if (sequence.cancelled) {
            sequence.done = true;
            return;
        }
        ACTIVE.add(sequence);
        sequence.thread = Thread.ofVirtual().name(THREAD_NAME).unstarted(() -> {
            try {
                sequence.toSequence.acquireUninterruptibly();
                if (!sequence.cancelled) sequence.body.run(sequence);
            } catch (Cancelled ignored) {
            } catch (Throwable t) {
                t.printStackTrace();
            } finally {
                sequence.done = true;
                sequence.toCaller.release();
            }
        });
        sequence.thread.start();
        sequence.resume();
    }

    public void waitTicks(int ticks) {
        if (ticks <= 0) return;
        this.ticks = ticks;
        pause();
    }

    public int waitUntil(BooleanSupplier condition) {
        int waited = 0;
        while (!condition.getAsBoolean()) {
            waitTicks(1);
            waited++;
        }
        return waited;
    }

    public boolean waitUntil(BooleanSupplier condition, int maxTicks) {
        for (int i = 0; i < maxTicks; i++) {
            if (condition.getAsBoolean()) return true;
            waitTicks(1);
        }
        return condition.getAsBoolean();
    }

    public boolean isDone() {
        return done;
    }

    public void cancel() {
        if (done) return;
        cancelled = true;
        if (thread == null || Thread.currentThread() == thread) return;
        resume();
    }

    public static void cancel(Object owner) {
        for (LbSequence sequence : ACTIVE) if (sequence.owner == owner) sequence.cancel();
    }

    public static boolean isRunning(Object owner) {
        for (LbSequence sequence : ACTIVE) if (sequence.owner == owner && !sequence.done) return true;
        return false;
    }

    static void tickAll() {
        for (LbSequence sequence : ACTIVE) {
            if (sequence.done) {
                ACTIVE.remove(sequence);
                continue;
            }
            if (--sequence.ticks <= 0) sequence.resume();
        }
    }

    private void pause() {
        toCaller.release();
        toSequence.acquireUninterruptibly();
        if (cancelled) throw new Cancelled();
    }

    private void resume() {
        if (done) {
            ACTIVE.remove(this);
            return;
        }
        toSequence.release();
        toCaller.acquireUninterruptibly();
        if (done) ACTIVE.remove(this);
    }
}
