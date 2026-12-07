package amberware.modules.impl.render.cosmetics;

import amberware.events.api.EventHandler;
import amberware.events.api.EventManager;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.WorldRenderEvent;

import java.util.function.Predicate;

public final class FadeOutDriver {
    private final World world;
    private final Draw draw;
    private boolean running;

    private FadeOutDriver(Predicate<WorldRenderEvent> worldRender, Predicate<DrawEvent> hudRender) {
        this.world = worldRender == null ? null : new World(worldRender);
        this.draw = hudRender == null ? null : new Draw(hudRender);
    }

    public static FadeOutDriver world(Predicate<WorldRenderEvent> render) {
        return new FadeOutDriver(render, null);
    }

    public static FadeOutDriver hud(Predicate<DrawEvent> render) {
        return new FadeOutDriver(null, render);
    }

    public void start() {
        if (running) return;
        running = true;
        if (world != null) EventManager.register(world);
        if (draw != null) EventManager.register(draw);
    }

    public void stop() {
        if (!running) return;
        running = false;
        if (world != null) EventManager.unregister(world);
        if (draw != null) EventManager.unregister(draw);
    }

    private final class World {
        private final Predicate<WorldRenderEvent> render;

        World(Predicate<WorldRenderEvent> render) {
            this.render = render;
        }

        @EventHandler
        public void onWorldRender(WorldRenderEvent e) {
            if (!render.test(e)) stop();
        }
    }

    private final class Draw {
        private final Predicate<DrawEvent> render;

        Draw(Predicate<DrawEvent> render) {
            this.render = render;
        }

        @EventHandler
        public void onDraw(DrawEvent e) {
            if (!render.test(e)) stop();
        }
    }
}
