package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.realisticskies.SkyRenderer;
import amberware.modules.impl.render.realisticskies.SkyTheme;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.string.chat.ChatMessage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Matrix4f;

public class RealisticSkies extends ModuleStructure {
    public static RealisticSkies getInstance() {
        return Instance.get(RealisticSkies.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Sky", "Look", "God rays");

    private final SelectSetting sky = new SelectSetting("Sky",
            "Clear Day follows the real sun and day/night. Vanilla keeps the normal sky and only adds god rays.")
            .value(SkyTheme.names()).selected("Clear Day").visible(() -> page.isSelected("Sky"));
    private final SliderSettings speed = new SliderSettings("Speed", "How fast clouds, lightning and effects move.")
            .range(0.1f, 3f).setValue(1f).visible(() -> page.isSelected("Sky"));
    private final SliderSettings clouds = new SliderSettings("Clouds", "Cloud cover for the daytime skies.")
            .range(0f, 1f).setValue(0.5f).visible(() -> page.isSelected("Sky"));
    private final SliderSettings stars = new SliderSettings("Stars", "How many stars show at night and in space.")
            .range(0f, 1f).setValue(0.8f).visible(() -> page.isSelected("Sky"));
    private final BooleanSetting hideClouds = new BooleanSetting("Hide vanilla clouds", "The blocky clouds don't fit custom skies.")
            .setValue(true).visible(() -> page.isSelected("Sky"));
    private final BooleanSetting overworldOnly = new BooleanSetting("Overworld only", "Keep the normal Nether and End skies.")
            .setValue(true).visible(() -> page.isSelected("Sky"));

    private final SelectSetting palette = new SelectSetting("Colours", "Natural uses each sky's own colours.")
            .value("Natural", "Custom").visible(() -> page.isSelected("Look"));
    private final ColorSetting color1 = new ColorSetting("Main colour", "Glow, cracks, lightning, sun... depending on the sky.")
            .value(0xFFB35CFF).visible(() -> page.isSelected("Look") && palette.isSelected("Custom"));
    private final ColorSetting color2 = new ColorSetting("Second colour", "Clouds, haze, secondary glow... depending on the sky.")
            .value(0xFF14001F).visible(() -> page.isSelected("Look") && palette.isSelected("Custom"));
    private final SliderSettings brightness = new SliderSettings("Brightness", "Overall brightness of the sky.")
            .range(0.3f, 2f).setValue(1f).visible(() -> page.isSelected("Look"));
    private final BooleanSetting horizonFog = new BooleanSetting("Matching fog", "Distant terrain fades into the sky's horizon colour.")
            .setValue(true).visible(() -> page.isSelected("Look"));
    private final BooleanSetting tintWorld = new BooleanSetting("Tint world light", "Daylight on blocks takes the sky's colour and brightness.")
            .setValue(false).visible(() -> page.isSelected("Look"));
    private final SelectSetting resolution = new SelectSetting("Resolution",
            "Resolution the sky is rendered at. Full is sharpest; Half and Quarter are faster and upscaled smoothly.")
            .value("Quarter", "Half", "Full").selected("Full").visible(() -> page.isSelected("Look"));
    private final SelectSetting quality = new SelectSetting("Quality", "Detail of clouds, gas and noise.")
            .value("Low", "Medium", "High").selected("High").visible(() -> page.isSelected("Look"));

    private final BooleanSetting rays = new BooleanSetting("God rays", "Shafts of light from the sky's light source, blocked by terrain and trees.")
            .setValue(true).visible(() -> page.isSelected("God rays"));
    private final SelectSetting raySource = new SelectSetting("Source",
            "Auto = the sky's own light (sun by day, moon by night on natural skies, the glow of space and tech skies).")
            .value("Auto", "Sun", "Moon").visible(() -> page.isSelected("God rays") && rays.isValue());
    private final SliderSettings rayIntensity = new SliderSettings("Intensity", "Brightness of the rays.")
            .range(0f, 2f).setValue(0.8f).visible(() -> page.isSelected("God rays") && rays.isValue());
    private final SliderSettings rayLength = new SliderSettings("Length", "How far the shafts reach across the screen.")
            .range(0.2f, 1.5f).setValue(0.85f).visible(() -> page.isSelected("God rays") && rays.isValue());
    private final SliderSettings rayDecay = new SliderSettings("Falloff", "Higher = rays stay strong further from the light.")
            .range(0.85f, 0.995f).setValue(0.965f).visible(() -> page.isSelected("God rays") && rays.isValue());
    private final SelectSetting rayColorMode = new SelectSetting("Ray colour", "Sky = the colour of the sky's light. Custom = pick one.")
            .value("Sky", "Custom").visible(() -> page.isSelected("God rays") && rays.isValue());
    private final ColorSetting rayColor = new ColorSetting("Custom ray colour", "Colour of the rays.")
            .value(0xFFFFE2B0).visible(() -> page.isSelected("God rays") && rays.isValue() && rayColorMode.isSelected("Custom"));
    private final SelectSetting rayQuality = new SelectSetting("Ray quality", "Samples per ray. Low is cheapest.")
            .value("Low", "Medium", "High").selected("Medium").visible(() -> page.isSelected("God rays") && rays.isValue());

    private final SkyRenderer renderer = new SkyRenderer();
    private final SkyRenderer.Frame frame = new SkyRenderer.Frame();
    private final Matrix4f view = new Matrix4f();
    private final long start = System.currentTimeMillis();
    private float time;
    private long lastNanos;
    private int horizon = 0x8FA8C8;
    private int zenith = 0x5A86C8;
    private boolean drewThisFrame;

    public RealisticSkies() {
        super("RealisticSkies", "Ultra-realistic animated skyboxes with god rays", ModuleCategory.RENDER);
        settings(page, sky, speed, clouds, stars, hideClouds, overworldOnly,
                palette, color1, color2, brightness, horizonFog, tintWorld, resolution, quality,
                rays, raySource, rayIntensity, rayLength, rayDecay, rayColorMode, rayColor, rayQuality);
    }

    @Override
    public void activate() {
        lastNanos = 0;
        boolean turnedOff = false;
        ShaderSky shaderSky = ShaderSky.getInstance();
        if (shaderSky != null && shaderSky.isState()) {
            shaderSky.setState(false);
            turnedOff = true;
        }
        Celestial celestial = Celestial.getInstance();
        if (celestial != null && celestial.isState()) {
            celestial.setState(false);
            turnedOff = true;
        }
        if (turnedOff) ChatMessage.brandmessage("Realistic Skies turned ShaderSky / Celestial off, they all replace the sky.");
    }

    @Override
    public void deactivate() {
        renderer.close();
        drewThisFrame = false;
    }

    @EventHandler(Priority.HIGHEST)
    public void onSky(WorldRenderEvent e) {
        drewThisFrame = false;
        if (!active()) return;
        prepare(e.getPartialTicks());
        view.set(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        renderer.renderSky(frame, view);
        drewThisFrame = true;
    }

    @EventHandler(Priority.LOWEST)
    public void onRays(WorldRenderEvent e) {
        if (drewThisFrame && rays.isValue()) renderer.renderRays(frame);
    }

    private boolean active() {
        if (!isState() || mc.world == null || mc.player == null) return false;
        return !overworldOnly.isValue() || mc.world.getRegistryKey() == World.OVERWORLD;
    }

    private int themeIndex() {
        return SkyTheme.indexOf(sky.getSelected());
    }

    public boolean replacesSky() {
        return active() && themeIndex() != SkyTheme.VANILLA;
    }

    public int horizonColour() {
        return horizon;
    }

    public int zenithColour() {
        return zenith;
    }

    public float[] glintLight() {
        float s = frame.lightY > -0.02f ? frame.lightStrength : 0f;
        return new float[]{frame.lightX, frame.lightY, frame.lightZ, s};
    }

    public static boolean hidesClouds() {
        RealisticSkies skies = getInstance();
        return skies != null && skies.replacesSky() && skies.hideClouds.isValue();
    }

    private void prepare(float pt) {
        int index = themeIndex();
        SkyTheme theme = SkyTheme.ALL[index];
        SkyRenderer.Frame f = frame;

        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        if (!mc.isPaused()) time = (time + dt * speed.getValue()) % 20000f;

        float angle = sunDegrees(pt) * MathHelper.RADIANS_PER_DEGREE;
        float sx = -MathHelper.sin(angle), sy = MathHelper.cos(angle), sz = 0.18f;
        float sl = MathHelper.sqrt(sx * sx + sy * sy + sz * sz);
        sx /= sl;
        sy /= sl;
        sz /= sl;
        float daylight = MathHelper.clamp(MathHelper.cos(angle) * 2f + 0.5f, 0f, 1f);

        float[] fixed = direction(theme.lightAz(), theme.lightEl());
        float lx, ly, lz, strength;
        boolean wantsSun = raySource.isSelected("Sun");
        boolean wantsMoon = raySource.isSelected("Moon");
        boolean auto = !wantsSun && !wantsMoon;
        if (auto && theme.light() == SkyTheme.Light.FIXED) {
            lx = fixed[0];
            ly = fixed[1];
            lz = fixed[2];
            strength = 1f;
        } else {
            boolean moon = wantsMoon || (auto && (theme.light() == SkyTheme.Light.MOON || sy < -0.04f));
            lx = moon ? -sx : sx;
            ly = moon ? -sy : sy;
            lz = moon ? -sz : sz;
            strength = smoothstep(-0.06f, 0.08f, ly) * (moon ? 0.35f : 1f);
        }
        if (index == 2 || index == 3) strength *= 0.5f;

        if (index == 1) {
            sx = fixed[0];
            sy = fixed[1];
            sz = fixed[2];
            daylight = 0.85f;
        }

        f.time = time;
        f.wallTime = ((System.currentTimeMillis() - start) % 1_000_000L) / 1000f;
        f.theme = Math.min(index, SkyTheme.VANILLA - 1);
        f.drawSky = index != SkyTheme.VANILLA;
        f.quality = quality.isSelected("Low") ? 0f : quality.isSelected("Medium") ? 1f : 2f;
        f.sunX = sx;
        f.sunY = sy;
        f.sunZ = sz;
        f.daylight = daylight;
        f.lightX = lx;
        f.lightY = ly;
        f.lightZ = lz;
        f.lightStrength = strength;
        boolean custom = palette.isSelected("Custom");
        f.accent1 = custom ? color1.getColor() : theme.accent1();
        f.accent2 = custom ? color2.getColor() : theme.accent2();
        f.starRotation = angle;
        f.brightness = brightness.getValue();
        f.clouds = clouds.getValue();
        f.stars = stars.getValue();

        Rain rain = Rain.getInstance();
        boolean raining = rain != null && rain.contributes();
        f.flash = raining ? rain.flash() : 0f;
        f.rain = raining ? 1f : 0f;

        f.rayIntensity = rays.isValue() ? rayIntensity.getValue() : 0f;
        f.rayLength = rayLength.getValue();
        f.rayDecay = rayDecay.getValue();
        f.raySamples = switch (rayQuality.getSelected()) {
            case "Low" -> 24;
            case "High" -> 64;
            default -> 40;
        };
        f.rayScale = rayQuality.isSelected("High") ? 0.5f : 0.25f;
        f.rayColor = rayColorMode.isSelected("Custom") ? rayColor.getColor() : theme.rayColor();
        f.raysFromSky = rayColorMode.isSelected("Sky");
        f.skyScale = switch (resolution.getSelected()) {
            case "Quarter" -> 0.25f;
            case "Full" -> 1f;
            default -> 0.5f;
        };

        horizon = computeHorizon(index, theme, sy, daylight);
        f.horizon = horizon;
        zenith = computeZenith(index, theme, sy);
    }

    private int computeZenith(int index, SkyTheme theme, float sunY) {
        if (index == 0 || index == SkyTheme.VANILLA) {
            return lerp(0x02050C, 0x3E6FC0, smoothstep(-0.1f, 0.3f, sunY));
        }
        if (index == 1) return 0x5A6FA8;
        if (index == 2 || index == 3) return scale(horizon, 0.82f);
        return scale(horizon, 0.45f);
    }

    private int computeHorizon(int index, SkyTheme theme, float sunY, float daylight) {
        if (theme.horizon() != 0) return theme.horizon() & 0xFFFFFF;
        if (index == 2) return scale(0x8C96A0, 0.12f + 0.88f * daylight);
        if (index == 3) return scale(0x3A4250, 0.15f + 0.85f * daylight);
        float day = smoothstep(-0.05f, 0.3f, sunY);
        float sunset = (float) Math.exp(-(sunY * sunY) / 0.02f);
        int base = lerp(0x0C1424, 0xB8D4F0, day);
        return lerp(base, 0xF0A070, sunset * 0.75f);
    }

    @SuppressWarnings("unchecked")
    public <T> T filter(EnvironmentAttribute<T> attribute, T value) {
        if (value == null || !replacesSky()) return value;
        if (horizonFog.isValue() && (attribute == EnvironmentAttributes.FOG_COLOR_VISUAL
                || attribute == EnvironmentAttributes.SKY_COLOR_VISUAL)) {
            return (T) Integer.valueOf(((Integer) value & 0xFF000000) | horizon);
        }
        if (tintWorld.isValue()) {
            SkyTheme theme = SkyTheme.ALL[themeIndex()];
            if (attribute == EnvironmentAttributes.SKY_LIGHT_COLOR_VISUAL && theme.worldTint() != 0) {
                return (T) Integer.valueOf(((Integer) value & 0xFF000000) | (theme.worldTint() & 0xFFFFFF));
            }
            if (attribute == EnvironmentAttributes.SKY_LIGHT_FACTOR_VISUAL && theme.worldLight() < 1f) {
                return (T) Float.valueOf((Float) value * theme.worldLight());
            }
        }
        return value;
    }

    private static float[] direction(float azDeg, float elDeg) {
        float az = azDeg * MathHelper.RADIANS_PER_DEGREE, el = elDeg * MathHelper.RADIANS_PER_DEGREE;
        return new float[]{MathHelper.cos(el) * MathHelper.cos(az), MathHelper.sin(el), MathHelper.cos(el) * MathHelper.sin(az)};
    }

    private static float sunDegrees(float pt) {
        try {
            Float value = mc.gameRenderer.getCamera().getEnvironmentAttributeInterpolator()
                    .get(EnvironmentAttributes.SUN_ANGLE_VISUAL, pt);
            if (value != null) return value;
        } catch (RuntimeException ignored) {
        }
        return 0f;
    }

    private static float smoothstep(float a, float b, float x) {
        float t = MathHelper.clamp((x - a) / (b - a), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static int lerp(int a, int b, float t) {
        t = MathHelper.clamp(t, 0f, 1f);
        int r = Math.round((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
        int g = Math.round((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return r << 16 | g << 8 | bl;
    }

    private static int scale(int rgb, float k) {
        return Math.min(255, Math.round((rgb >> 16 & 0xFF) * k)) << 16
                | Math.min(255, Math.round((rgb >> 8 & 0xFF) * k)) << 8
                | Math.min(255, Math.round((rgb & 0xFF) * k));
    }
}
