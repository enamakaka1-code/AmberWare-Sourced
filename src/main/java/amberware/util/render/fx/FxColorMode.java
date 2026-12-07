package amberware.util.render.fx;

import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;

import java.util.function.Supplier;

public final class FxColorMode {
    public static final String[] MODES = {"Theme", "Gradient", "Rainbow", "Custom"};

    public final SelectSetting mode;
    public final ColorSetting first;
    public final ColorSetting second;

    public FxColorMode(String label, String defaultMode, int firstColor, int secondColor, Supplier<Boolean> visible) {
        Supplier<Boolean> v = visible == null ? () -> true : visible;
        this.mode = new SelectSetting(label, "Theme follows your ClickGUI colours; Custom uses the colours below.")
                .value(MODES).selected(defaultMode).visible(v);
        this.first = new ColorSetting(label + " 1", "First custom colour.")
                .value(firstColor).visible(() -> v.get() && mode.isSelected("Custom"));
        this.second = new ColorSetting(label + " 2", "Second custom colour (fades with the first).")
                .value(secondColor).visible(() -> v.get() && mode.isSelected("Custom"));
    }

    public FxColorMode(String label) {
        this(label, "Theme", 0xFFF59E0B, 0xFF7C3AED, null);
    }

    public int get(int index) {
        return switch (mode.getSelected()) {
            case "Gradient" -> FxColor.themeFade(index);
            case "Rainbow" -> FxColor.rainbow(index, 0.65f, 1f);
            case "Custom" -> FxColor.fade(10, index, first.getColor(), second.getColor());
            default -> FxColor.theme();
        };
    }

    public int get() {
        return get(0);
    }
}
