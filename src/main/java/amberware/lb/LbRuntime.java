package amberware.lb;

import amberware.IMinecraft;
import amberware.events.api.EventManager;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class LbRuntime implements IMinecraft {
    private static final List<LbModule> MODULES = new CopyOnWriteArrayList<>();

    private LbRuntime() {
    }

    static void track(LbModule module) {
        MODULES.add(module);
        LbBlink.init();
    }

    public static void tick() {
        LbMove.tickCounters();
        LbTimer.tick();
        for (LbModule module : MODULES) sync(module);
        LbSequence.tickAll();
    }

    public static void sync(LbModule module) {
        boolean run = module.running();
        if (run && !module.wasRunning) {
            module.wasRunning = true;
            safe(module::onEnabled);
        }
        for (LbNode node : module.nodes) sync(node);
        if (!run && module.wasRunning) {
            module.wasRunning = false;
            safe(module::onDisabled);
            LbSequence.cancel(module);
            LbTimer.clear(module);
        }
    }

    private static void sync(LbNode node) {
        boolean should = node.shouldListen();
        if (should && !node.listening) {
            node.listening = true;
            EventManager.register(node);
            safe(node::enable);
        }
        for (LbNode child : node.children) sync(child);
        if (!should && node.listening) {
            node.listening = false;
            EventManager.unregister(node);
            safe(node::disable);
            LbSequence.cancel(node);
            LbTimer.clear(node);
        }
    }

    private static void safe(Runnable runnable) {
        try {
            runnable.run();
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
