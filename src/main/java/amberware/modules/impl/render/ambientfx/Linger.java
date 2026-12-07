package amberware.modules.impl.render.ambientfx;

import amberware.IMinecraft;
import amberware.events.api.EventHandler;
import amberware.events.api.EventManager;
import amberware.events.impl.WorldRenderEvent;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxEasing;

import java.util.function.Consumer;

public final class Linger implements IMinecraft {
    private final FxAnimation fade = new FxAnimation();
    private final double inSeconds;
    private final double outSeconds;
    private boolean leaving;
    private Object listener;
    private Runnable onDone;

    public Linger(double inSeconds, double outSeconds) {
        this.inSeconds = inSeconds;
        this.outSeconds = outSeconds;
    }

    public Linger() {
        this(0.45, 0.4);
    }

    public void enter() {
        stopListener(false);
        leaving = false;
    }

    public void leave(Consumer<WorldRenderEvent> render, Runnable done) {
        stopListener(false);
        leaving = true;
        onDone = done;
        if (fade.get() <= 0.01f || mc.world == null) {
            finish();
            return;
        }
        fade.run(0.0, outSeconds, FxEasing.QUAD_IN);
        Object l = new Object() {
            @EventHandler
            public void onRender(WorldRenderEvent e) {
                if (mc.world == null || mc.player == null || value() <= 0.005f) {
                    finish();
                    return;
                }
                render.accept(e);
            }
        };
        listener = l;
        EventManager.register(l);
    }

    public float value() {
        if (!leaving && fade.getToValue() < 1.0) fade.run(1.0, inSeconds, FxEasing.QUAD_OUT);
        fade.update();
        return fade.get();
    }

    private void finish() {
        stopListener(true);
        leaving = false;
        fade.set(0.0);
    }

    private void stopListener(boolean runDone) {
        if (listener != null) {
            EventManager.unregister(listener);
            listener = null;
        }
        if (runDone && onDone != null) {
            Runnable r = onDone;
            onDone = null;
            r.run();
        }
        if (!runDone) onDone = null;
    }
}
