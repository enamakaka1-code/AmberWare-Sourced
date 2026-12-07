package amberware.lb;

import amberware.modules.module.setting.implement.BooleanSetting;

public class ToggleGroup extends LbNode {
    public final BooleanSetting toggle;

    public ToggleGroup(LbModule module, LbNode parent, String name, String description, boolean enabled) {
        super(module, parent);
        this.toggle = new BooleanSetting(name, description).setValue(enabled);
        toggle.setVisible(() -> parent == null || parent.settingsVisible());
        module.settings(toggle);
    }

    public ToggleGroup(LbModule module, String name, String description, boolean enabled) {
        this(module, null, name, description, enabled);
    }

    @Override
    protected boolean selected() {
        return toggle.isValue();
    }

    public boolean enabled() {
        return toggle.isValue();
    }
}
