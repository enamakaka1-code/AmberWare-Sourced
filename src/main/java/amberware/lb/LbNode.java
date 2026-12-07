package amberware.lb;

import amberware.modules.module.setting.Setting;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public abstract class LbNode implements amberware.IMinecraft {
    protected final LbModule module;
    final LbNode parent;
    final List<LbNode> children = new ArrayList<>();
    boolean listening;

    protected LbNode(LbModule module, LbNode parent) {
        this.module = module;
        this.parent = parent;
        if (parent == null) module.nodes.add(this);
        else parent.children.add(this);
    }

    protected abstract boolean selected();

    public boolean settingsVisible() {
        return (parent == null || parent.settingsVisible()) && selected();
    }

    boolean shouldListen() {
        return module.running() && (parent == null || parent.shouldListen()) && selected();
    }

    public boolean isActive() {
        return listening;
    }

    protected <S extends Setting> S setting(S setting) {
        Supplier<Boolean> old = setting.getVisible();
        setting.setVisible(() -> settingsVisible() && (old == null || old.get()));
        module.settings(setting);
        return setting;
    }

    public LbModule getModule() {
        return module;
    }

    public void enable() {
    }

    public void disable() {
    }
}
