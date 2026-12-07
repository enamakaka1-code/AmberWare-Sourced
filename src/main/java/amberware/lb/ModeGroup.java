package amberware.lb;

import amberware.modules.module.setting.implement.SelectSetting;

import java.util.ArrayList;
import java.util.List;

public class ModeGroup extends LbNode {
    public final SelectSetting select;
    private final List<Mode> modes = new ArrayList<>();
    private final String defaultMode;

    public ModeGroup(LbModule module, LbNode parent, String name, String description, String defaultMode) {
        super(module, parent);
        this.defaultMode = defaultMode;
        this.select = new SelectSetting(name, description);
        select.setVisible(() -> parent == null || parent.settingsVisible());
        module.settings(select);
    }

    public ModeGroup(LbModule module, String name, String description, String defaultMode) {
        this(module, null, name, description, defaultMode);
    }

    void register(Mode mode) {
        String current = select.getSelected();
        modes.add(mode);
        select.value(modes.stream().map(Mode::getName).toArray(String[]::new));
        if (mode.getName().equals(defaultMode)) select.setSelected(defaultMode);
        else if (current != null && !current.isEmpty()) select.selected(current);
    }

    @Override
    protected boolean selected() {
        return true;
    }

    boolean isSelected(Mode mode) {
        return mode.getName().equals(selectedName());
    }

    private String selectedName() {
        String selected = select.getSelected();
        for (Mode m : modes) if (m.getName().equals(selected)) return selected;
        for (Mode m : modes) if (m.getName().equals(defaultMode)) return defaultMode;
        return modes.isEmpty() ? null : modes.get(0).getName();
    }

    public Mode getActiveMode() {
        for (Mode mode : modes) if (isSelected(mode)) return mode;
        return modes.isEmpty() ? null : modes.get(0);
    }

    public boolean is(String name) {
        return name.equals(selectedName());
    }

    public List<Mode> getModes() {
        return modes;
    }
}
