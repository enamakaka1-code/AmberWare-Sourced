package amberware.lb;

import java.util.ArrayList;
import java.util.List;

public final class LbTimer {
    private record Request(Object owner, float speed, int priority, int ticksLeft) {
    }

    private static final List<Request> REQUESTS = new ArrayList<>();

    private LbTimer() {
    }

    public static synchronized void request(float speed, int priority, Object owner, int resetAfterTicks) {
        REQUESTS.removeIf(r -> r.owner == owner);
        REQUESTS.add(new Request(owner, speed, priority, resetAfterTicks + 1));
    }

    public static void request(float speed, int priority, Object owner) {
        request(speed, priority, owner, 1);
    }

    public static synchronized float speed() {
        Request best = null;
        for (Request r : REQUESTS) if (best == null || r.priority > best.priority) best = r;
        return best == null ? 1f : best.speed;
    }

    public static synchronized void clear(Object owner) {
        REQUESTS.removeIf(r -> r.owner == owner);
    }

    static synchronized void tick() {
        List<Request> next = new ArrayList<>();
        for (Request r : REQUESTS) if (r.ticksLeft > 1) next.add(new Request(r.owner, r.speed, r.priority, r.ticksLeft - 1));
        REQUESTS.clear();
        REQUESTS.addAll(next);
    }
}
