package amberware.modules.impl.render;

import amberware.modules.impl.render.shadersky.ShaderSkyRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;
import amberware.util.string.chat.ChatMessage;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.attribute.EnvironmentAttributes;

public class ShaderSky extends ModuleStructure {
    public static ShaderSky getInstance() {
        return Instance.get(ShaderSky.class);
    }

    private static final String[] MODES = {"Aurora", "Night", "Snow", "Clouds", "Meteors", "Glow", "Nebula",
            "Synthwave", "Vortex", "Sunset"};

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("Sky", "Colour", "Time");

    private final SelectSetting mode = new SelectSetting("Sky",
            "Aurora = northern lights, Night = drifting star clouds, Snow = falling snow, Clouds = soft day clouds, "
                    + "Meteors = falling star streaks, Glow = flowing light waves, Nebula = glowing space clouds, "
                    + "Synthwave = neon sun and grid, Vortex = spiral of light overhead, Sunset = warm evening sky.")
            .value(MODES).selected("Aurora")
            .visible(() -> page.isSelected("Sky"));
    private final SliderSettings speed = new SliderSettings("Speed", "Animation speed.")
            .range(0.1f, 3f).setValue(1f)
            .visible(() -> page.isSelected("Sky"));
    private final SliderSettings scale = new SliderSettings("Scale", "Size of the patterns.")
            .range(0.45f, 3f).setValue(1.1f)
            .visible(() -> page.isSelected("Sky"));
    private final SliderSettings stars = new SliderSettings("Stars", "Amount of extra twinkling stars.")
            .range(0f, 1f).setValue(0.75f)
            .visible(() -> page.isSelected("Sky"));
    private final SelectSetting quality = new SelectSetting("Quality", "Detail of the noise. Low is cheapest.")
            .value("Low", "Medium", "High").selected("High")
            .visible(() -> page.isSelected("Sky"));

    private final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFF7C3AED, 0xFF2B1650, () -> page.isSelected("Colour"));
    private final SliderSettings intensity = new SliderSettings("Intensity", "Brightness of the effect.")
            .range(0.1f, 1.5f).setValue(1f)
            .visible(() -> page.isSelected("Colour"));
    private final SliderSettings horizonGlow = new SliderSettings("Horizon glow", "A band of light along the horizon in the main colour.")
            .range(0f, 1f).setValue(0.2f)
            .visible(() -> page.isSelected("Colour"));
    private final BooleanSetting vanillaBlend = new BooleanSetting("Blend with vanilla", "Let a bit of the normal sky show through.")
            .setValue(false)
            .visible(() -> page.isSelected("Colour"));

    private final SelectSetting timeFade = new SelectSetting("Show",
            "Always, only at night (fades in at sunset) or only during the day.")
            .value("Always", "Night only", "Day only")
            .visible(() -> page.isSelected("Time"));
    private final SliderSettings fadeTime = new SliderSettings("Fade time", "Seconds to fade in when enabled or when the sky changes.")
            .range(0.1f, 3f).setValue(0.8f)
            .visible(() -> page.isSelected("Time"));

    private final ShaderSkyRenderer renderer = new ShaderSkyRenderer();
    private final ShaderSkyRenderer.Frame frame = new ShaderSkyRenderer.Frame();
    private final FxAnimation appear = new FxAnimation();
    private final FxAnimation crossfade = new FxAnimation();
    private int shownMode = -1;
    private boolean switching;

    public ShaderSky() {
        super("ShaderSky", "Animated shader skies with themes", ModuleCategory.RENDER);
        settings(page, mode, speed, scale, stars, quality,
                color.mode, color.first, color.second, intensity, horizonGlow, vanillaBlend,
                timeFade, fadeTime);
    }

    @Override
    public void activate() {
        renderer.resetTime();
        shownMode = -1;
        switching = false;
        appear.set(0);
        appear.run(1, fadeTime.getValue(), FxEasing.SINE_OUT);
        crossfade.set(1);
        Celestial celestial = Celestial.getInstance();
        if (celestial != null && celestial.isState()) {
            celestial.setState(false);
            ChatMessage.brandmessage("ShaderSky turned Celestial off, they both replace the sky.");
        }
        RealisticSkies skies = RealisticSkies.getInstance();
        if (skies != null && skies.isState()) {
            skies.setState(false);
            ChatMessage.brandmessage("ShaderSky turned Realistic Skies off, they both replace the sky.");
        }
    }

    @Override
    public void deactivate() {
        renderer.close();
    }

    public static void renderSkyLayer() {
        ShaderSky sky = getInstance();
        if (sky == null || !sky.isState() || mc.world == null) return;
        Celestial celestial = Celestial.getInstance();
        if (celestial != null && celestial.isState()) return;
        sky.draw();
    }

    private void draw() {
        appear.update();
        int wanted = Math.max(0, mode.getList().indexOf(mode.getSelected()));
        updateCrossfade(wanted);

        float day = daylight();
        float timeK = switch (timeFade.getSelected()) {
            case "Night only" -> 1f - day;
            case "Day only" -> day;
            default -> 1f;
        };
        float fade = timeK * appear.get() * crossfade.get();
        if (fade <= 0.01f) return;

        ShaderSkyRenderer.Frame f = frame;
        f.mode = shownMode;
        f.primary = color.get(0);
        f.secondary = switch (color.mode.getSelected()) {
            case "Custom" -> color.second.getColor();
            case "Gradient" -> FxColor.theme2();
            case "Rainbow" -> color.get(140);
            default -> FxColor.multDark(FxColor.theme(), 0.25f);
        };
        f.accent = 0xFFFFFFFF;
        f.opacity = (vanillaBlend.isValue() ? 0.78f : 1f) * fade;
        f.speed = speed.getValue();
        f.scale = scale.getValue();
        f.intensity = intensity.getValue();
        f.stars = stars.getValue();
        f.quality = quality.isSelected("Low") ? 0f : quality.isSelected("Medium") ? 0.5f : 1f;
        f.horizonGlow = horizonGlow.getValue();
        f.vanillaBlend = vanillaBlend.isValue();
        renderer.render(f);
    }

    private void updateCrossfade(int wanted) {
        if (shownMode < 0) shownMode = wanted;
        if (wanted != shownMode && !switching) {
            switching = true;
            crossfade.run(0, Math.min(0.4f, fadeTime.getValue() * 0.5f), FxEasing.QUAD_IN);
        }
        crossfade.update();
        if (switching && crossfade.isFinished()) {
            shownMode = wanted;
            switching = false;
            crossfade.run(1, fadeTime.getValue(), FxEasing.SINE_OUT);
        }
    }

    private static float daylight() {
        float degrees = 0f;
        try {
            Float value = mc.gameRenderer.getCamera().getEnvironmentAttributeInterpolator()
                    .get(EnvironmentAttributes.SUN_ANGLE_VISUAL, mc.getRenderTickCounter().getTickProgress(false));
            if (value != null) degrees = value;
        } catch (RuntimeException ignored) {
        }
        return MathHelper.clamp(MathHelper.cos(degrees * MathHelper.RADIANS_PER_DEGREE) * 2f + 0.5f, 0f, 1f);
    }
}
