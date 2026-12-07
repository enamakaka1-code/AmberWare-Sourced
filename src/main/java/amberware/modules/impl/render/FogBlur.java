package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.fogblur.FogBlurPipeline;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;

public class FogBlur extends ModuleStructure {
    public static FogBlur getInstance() {
        return Instance.get(FogBlur.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("Blur", "Look", "Quality");

    private final SelectSetting mode = new SelectSetting("Mode",
            "Distance = far terrain blurs into haze. Focus = depth of field, sharp around what you look at. "
                    + "Tilt-shift = a sharp band across the screen, like a miniature photo.")
            .value("Distance", "Focus", "Tilt-shift")
            .visible(() -> page.isSelected("Blur"));
    private final SliderSettings start = new SliderSettings("Start",
            "Where the blur begins, in percent of your render distance.")
            .range(0.1f, 50f).setValue(5f)
            .visible(() -> page.isSelected("Blur") && mode.isSelected("Distance"));
    private final BooleanSetting autoFocus = new BooleanSetting("Auto focus", "Focus on whatever is under your crosshair.")
            .setValue(true)
            .visible(() -> page.isSelected("Blur") && mode.isSelected("Focus"));
    private final SliderSettings focusDistance = new SliderSettings("Focus distance", "Distance in blocks that stays sharp.")
            .range(1f, 128f).setValue(12f)
            .visible(() -> page.isSelected("Blur") && mode.isSelected("Focus") && !autoFocus.isValue());
    private final SliderSettings focusRange = new SliderSettings("Focus range", "How many blocks around the focus stay sharp.")
            .range(0.5f, 64f).setValue(6f)
            .visible(() -> page.isSelected("Blur") && mode.isSelected("Focus"));
    private final SliderSettings tiltCenter = new SliderSettings("Band position", "Height of the sharp band, 0 = bottom, 1 = top.")
            .range(0f, 1f).setValue(0.45f)
            .visible(() -> page.isSelected("Blur") && mode.isSelected("Tilt-shift"));
    private final SliderSettings tiltBand = new SliderSettings("Band size", "Height of the sharp band.")
            .range(0.05f, 0.8f).setValue(0.28f)
            .visible(() -> page.isSelected("Blur") && mode.isSelected("Tilt-shift"));
    private final SliderSettings fade = new SliderSettings("Fade width",
            "How gradually the blur fades in (percent of render distance, or of the screen for tilt-shift).")
            .range(1f, 40f).setValue(10f)
            .visible(() -> page.isSelected("Blur"));
    private final SliderSettings strength = new SliderSettings("Strength", "How much of the blurred image shows through.")
            .range(0.1f, 1f).setValue(1f)
            .visible(() -> page.isSelected("Blur"));

    private final SelectSetting look = new SelectSetting("Look",
            "Plain blur, a Tinted colour haze, icy Frost, or a glowing Dream bloom.")
            .value("Plain", "Tinted", "Frost", "Dream")
            .visible(() -> page.isSelected("Look"));
    private final FxColorMode color = new FxColorMode("Haze colour", "Gradient", 0xFF7C3AED, 0xFF22D3EE,
            () -> page.isSelected("Look") && look.isSelected("Tinted"));
    private final SliderSettings tintAmount = new SliderSettings("Tint amount", "How strongly the haze takes the colour.")
            .range(0.05f, 0.95f).setValue(0.5f)
            .visible(() -> page.isSelected("Look") && look.isSelected("Tinted"));
    private final SliderSettings frost = new SliderSettings("Frost", "How icy the blurred part gets.")
            .range(0.1f, 1f).setValue(0.7f)
            .visible(() -> page.isSelected("Look") && look.isSelected("Frost"));
    private final SliderSettings glow = new SliderSettings("Bloom", "How much bright areas glow in the Dream look.")
            .range(0.1f, 1.5f).setValue(0.7f)
            .visible(() -> page.isSelected("Look") && look.isSelected("Dream"));

    private final SliderSettings blurRadius = new SliderSettings("Blur radius", "Size of the blur.")
            .range(1f, 6f).setValue(2.5f)
            .visible(() -> page.isSelected("Quality"));
    private final SliderSettings quality = new SliderSettings("Passes", "Blur passes. More is smoother but heavier.")
            .range(1, 5).setValue(3f)
            .visible(() -> page.isSelected("Quality"));
    private final SliderSettings fadeIn = new SliderSettings("Fade in", "Seconds the blur takes to fade in when turned on.")
            .range(0f, 2f).setValue(0.5f)
            .visible(() -> page.isSelected("Quality"));

    private final FxAnimation appear = new FxAnimation();

    public FogBlur() {
        super("FogBlur", "Distance haze, depth of field or tilt-shift blur", ModuleCategory.RENDER);
        settings(page, mode, start, autoFocus, focusDistance, focusRange, tiltCenter, tiltBand, fade, strength,
                look, color.mode, color.first, color.second, tintAmount, frost, glow,
                blurRadius, quality, fadeIn);
    }

    @Override
    public void activate() {
        appear.set(0);
        appear.run(1, Math.max(0.001f, fadeIn.getValue()), FxEasing.SINE_OUT);
    }

    @Override
    public void deactivate() {
        FogBlurPipeline.release();
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        appear.update();
        float far = Math.max(16f, mc.options.getViewDistance().getValue() * 16f);
        boolean tilt = mode.isSelected("Tilt-shift");
        int modeIndex = mode.isSelected("Focus") ? 1 : tilt ? 2 : 0;
        int lookIndex = Math.max(0, look.getList().indexOf(look.getSelected()));
        FogBlurPipeline.draw(new FogBlurPipeline.Params(
                modeIndex, lookIndex,
                start.getValue() / 100f, fade.getValue() / 100f, strength.getValue() * appear.get(),
                quality.getInt(), blurRadius.getValue(), tintAmount.getValue(),
                color.get(0), color.get(0), color.get(270), color.get(270),
                autoFocus.isValue(), focusDistance.getValue() / far, focusRange.getValue() / far,
                tiltCenter.getValue(), tiltBand.getValue(), frost.getValue(), glow.getValue()));
    }
}
