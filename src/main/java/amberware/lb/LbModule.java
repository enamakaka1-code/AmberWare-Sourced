package amberware.lb;

import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;

import java.util.ArrayList;
import java.util.List;

public abstract class LbModule extends ModuleStructure {
    final List<LbNode> nodes = new ArrayList<>();
    boolean wasRunning;

    protected LbModule(String name, String description, ModuleCategory category) {
        super(name, description, category);
        LbRuntime.track(this);
    }

    public boolean running() {
        return isState() && mc.player != null && mc.world != null;
    }

    public boolean isRunningNow() {
        return wasRunning;
    }

    public void onEnabled() {
    }

    public void onDisabled() {
    }

    @Override
    public final void activate() {
        LbRuntime.sync(this);
    }

    @Override
    public final void deactivate() {
        LbRuntime.sync(this);
    }

    public void chat(String message) {
        LbChat.chat(getName() + ": " + message);
    }
}
