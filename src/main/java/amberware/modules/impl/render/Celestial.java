package amberware.modules.impl.render;

import com.mojang.blaze3d.systems.RenderSystem;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Matrix4f;
import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.celestial.CelestialRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class Celestial extends ModuleStructure {
    public static Celestial getInstance() {
        return Instance.get(Celestial.class);
    }

    public SelectSetting preset = new SelectSetting("Preset",
            "The whole look of the sky. Titan = a ringed gas giant with its rings shadowing the planet. "
                    + "Deep Field = open space, a huge nebula and the full milky way. Polaris = polar night under "
                    + "curtains of aurora. Totality = the sun blacked out with its corona burning around it. "
                    + "Binary = two suns over a warm desert sky. Crimson = a huge red moon on a dark red sky. "
                    + "Ashfall = a dim red sun through volcanic dust. Veil = a pale, delicate nebula and bright stars.")
            .value("Titan", "Deep Field", "Polaris", "Totality", "Binary", "Crimson", "Ashfall", "Veil")
            .selected("Titan");

    public SliderSettings intensity = new SliderSettings("Intensity",
            "How much of the new sky is blended over the real one. 1 = fully replaced.")
            .range(0.0f, 1.0f)
            .setValue(1.0f);

    public SliderSettings darkness = new SliderSettings("Darkness",
            "Forces a night sky during the day. 0 = follows the real time of day, 1 = always full night, "
                    + "so stars and nebulae are visible at noon.")
            .range(0.0f, 1.0f)
            .setValue(0.0f);

    public SliderSettings stars = new SliderSettings("Stars",
            "Density of the star field. Bright stars stay rare however high you set it.")
            .range(0.0f, 3.0f)
            .setValue(1.0f);

    public SliderSettings galaxy = new SliderSettings("Milky way",
            "Brightness of the galaxy band, including its dark dust lanes.")
            .range(0.0f, 2.0f)
            .setValue(1.0f);

    public SliderSettings nebula = new SliderSettings("Nebula",
            "Brightness of the glowing gas clouds.")
            .range(0.0f, 2.0f)
            .setValue(0.6f);

    public SliderSettings aurora = new SliderSettings("Aurora",
            "Strength of the aurora curtains along the horizon. They only show at night.")
            .range(0.0f, 2.0f)
            .setValue(0.0f);

    public SliderSettings planetSize = new SliderSettings("Planet size",
            "Angular size of the gas giant in degrees. 0 removes it. 25 is roughly fifty times the size of the "
                    + "real moon, which is the point.")
            .range(0.0f, 30.0f)
            .setValue(12.0f);

    public SliderSettings planetHeight = new SliderSettings("Planet height",
            "How high above the horizon the planet sits, in degrees.")
            .range(-5.0f, 70.0f)
            .setValue(24.0f)
            .visible(() -> planetSize.getValue() > 0f);

    public SliderSettings ringOpening = new SliderSettings("Ring tilt",
            "How open the rings are. 0 is edge on and razor thin, 1 is fully face on.")
            .range(0.0f, 1.0f)
            .setValue(0.38f)
            .visible(() -> planetSize.getValue() > 0f);

    public SliderSettings meteors = new SliderSettings("Meteors",
            "How often shooting stars streak across the sky.")
            .range(0.0f, 1.0f)
            .setValue(0.35f);

    public SliderSettings clouds = new SliderSettings("Cirrus",
            "Thin high cloud wisps drawn into the sky, lit by the sun.")
            .range(0.0f, 1.0f)
            .setValue(0.35f);

    public SliderSettings sunGlow = new SliderSettings("Sun glow",
            "Size of the halo around the sun.")
            .range(0.0f, 3.0f)
            .setValue(1.0f);

    public BooleanSetting hideClouds = new BooleanSetting("Hide vanilla clouds",
            "Removes Minecraft's own flat clouds, which otherwise float in front of the new sky.")
            .setValue(true);

    final CelestialRenderer renderer = new CelestialRenderer();
    final CelestialRenderer.FrameData frame = new CelestialRenderer.FrameData();

    float time;
    long lastFrameNanos = -1;
    ClientWorld lastWorld;

    private static volatile boolean hidingClouds;

    public Celestial() {
        super("Celestial", "Procedural sky: ringed planets, nebulae, auroras and real star fields",
                ModuleCategory.RENDER);
        settings(preset, intensity, darkness, stars, galaxy, nebula, aurora, planetSize, planetHeight, ringOpening,
                meteors, clouds, sunGlow, hideClouds);
    }

    public static boolean hidesClouds() {
        return hidingClouds;
    }

    @Override
    public void activate() {
        lastFrameNanos = -1;
        RealisticSkies skies = RealisticSkies.getInstance();
        if (skies != null && skies.isState()) {
            skies.setState(false);
            amberware.util.string.chat.ChatMessage.brandmessage("Celestial turned Realistic Skies off, they both replace the sky.");
        }
    }

    @Override
    public void deactivate() {
        hidingClouds = false;
        lastFrameNanos = -1;
        lastWorld = null;
        renderer.close();
    }

    private record SkyPreset(int skyLo, int skyHi, int planet, int ring, int neb1, int neb2, int auroraColor,
                             int moonColor, float planetSize, float ringAmount, float nebula, float stars,
                             float galaxy, float aurora, float moonSize, float moonPhase, float darkness,
                             float sunGlow, float secondSun, boolean eclipse) {
    }

    private static final SkyPreset TITAN = new SkyPreset(
            0x9FC4E8, 0x2C5FA8, 0xE8CE93, 0xDCCFB4, 0x6A3FA0, 0x2F6FA8, 0x3BE08A, 0xD8D8D0,
            13f, 1f, 0.3f, 1.1f, 1.0f, 0f, 0.9f, 0.15f, 0f, 1f, 0f, false);

    private static final SkyPreset DEEP_FIELD = new SkyPreset(
            0x1B1035, 0x05030F, 0xB07FD8, 0xC8B8E0, 0xC2308C, 0x2C6BE0, 0x3BE08A, 0xC8C8D8,
            0f, 0f, 1.6f, 2.2f, 1.7f, 0f, 0.6f, 0.3f, 1f, 0.6f, 0f, false);

    private static final SkyPreset POLARIS = new SkyPreset(
            0x12223A, 0x04060F, 0x8FA8C8, 0xC8D8E8, 0x2C7FA0, 0x6A3FA0, 0x3BE08A, 0xDCE4F0,
            0f, 0f, 0.35f, 1.6f, 1.25f, 1.7f, 0.8f, 0.2f, 1f, 0.7f, 0f, false);

    private static final SkyPreset TOTALITY = new SkyPreset(
            0x3A2238, 0x0A0714, 0xC8A080, 0xD0C0A8, 0x8C2C50, 0x402C7A, 0x3BE08A, 0x140F14,
            0f, 0f, 0.5f, 1.3f, 0.95f, 0f, 1.35f, 0f, 0.78f, 2.8f, 0f, true);

    private static final SkyPreset BINARY = new SkyPreset(
            0xF2C492, 0x3F74BC, 0xD89060, 0xE0C8A0, 0xC2683C, 0x8C4FA0, 0x3BE08A, 0xE0D0B8,
            7f, 0f, 0.3f, 0.8f, 0.8f, 0f, 0f, 0f, 0f, 1.5f, 1.0f, false);

    private static final SkyPreset CRIMSON = new SkyPreset(
            0x4A1218, 0x0C0408, 0xB03028, 0xD0A090, 0x8C1828, 0x50204A, 0xE04040, 0xD4472E,
            0f, 0f, 0.85f, 1.7f, 1.0f, 0f, 8.5f, 0f, 0.94f, 0.5f, 0f, false);

    private static final SkyPreset ASHFALL = new SkyPreset(
            0x6E2A12, 0x1A0A08, 0xB4603A, 0xCCA183, 0xA83818, 0x5E2A12, 0xE07A30, 0xBF6A42,
            0f, 0f, 0.95f, 0.7f, 0.5f, 0f, 1.6f, 0.25f, 0.55f, 1.8f, 0f, false);

    private static final SkyPreset VEIL = new SkyPreset(
            0x14303A, 0x030A10, 0xA8D8E0, 0xD8ECF0, 0x3FD8C8, 0x7A6CE0, 0x6AE0C0, 0xE0ECF0,
            0f, 0f, 1.2f, 2.4f, 1.3f, 0f, 0.5f, 0.35f, 1f, 0.55f, 0f, false);

    private SkyPreset preset() {
        return switch (preset.getSelected()) {
            case "Deep Field" -> DEEP_FIELD;
            case "Polaris" -> POLARIS;
            case "Totality" -> TOTALITY;
            case "Binary" -> BINARY;
            case "Crimson" -> CRIMSON;
            case "Ashfall" -> ASHFALL;
            case "Veil" -> VEIL;
            default -> TITAN;
        };
    }

    private String appliedPreset = "";

    private void applyPresetDefaults(SkyPreset p) {
        planetSize.setValue(p.planetSize());
        nebula.setValue(p.nebula());
        stars.setValue(p.stars());
        galaxy.setValue(p.galaxy());
        aurora.setValue(p.aurora());
        darkness.setValue(p.darkness());
        sunGlow.setValue(p.sunGlow());
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        ClientWorld world = mc.world;
        if (world == null || mc.player == null) return;
        if (world != lastWorld) {
            lastWorld = world;
            lastFrameNanos = -1;
        }
        hidingClouds = hideClouds.isValue();

        SkyPreset p = preset();
        if (!appliedPreset.equals(preset.getSelected())) {
            if (!appliedPreset.isEmpty()) applyPresetDefaults(p);
            appliedPreset = preset.getSelected();
        }

        long now = System.nanoTime();
        float frameSeconds = lastFrameNanos < 0 ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1.0e9f);
        lastFrameNanos = now;
        if (!mc.isPaused()) time = (time + frameSeconds) % 100000f;

        float master = intensity.getValue();
        if (master <= 0.001f) return;

        CelestialRenderer.FrameData f = frame;
        float tickDelta = e.getPartialTicks();

        float sunDegrees = sunDegrees(tickDelta);
        float angle = sunDegrees * MathHelper.RADIANS_PER_DEGREE;
        float sx = -MathHelper.sin(angle), sy = MathHelper.cos(angle), sz = 0.3f;
        float sl = MathHelper.sqrt(sx * sx + sy * sy + sz * sz);
        f.sunX = sx / sl;
        f.sunY = sy / sl;
        f.sunZ = sz / sl;
        f.sunSize = 0.0135f;

        float realDaylight = MathHelper.clamp(MathHelper.cos(angle) * 2.0f + 0.5f, 0.0f, 1.0f);
        f.daylight = realDaylight * (1f - darkness.getValue());
        f.rain = world.getRainGradient(tickDelta);
        f.time = time;
        f.starRotation = angle;
        f.master = master;

        if (p.eclipse()) {
            f.moonX = f.sunX;
            f.moonY = f.sunY;
            f.moonZ = f.sunZ;
            f.moonSize = Math.max(p.moonSize() * MathHelper.RADIANS_PER_DEGREE, f.sunSize * 1.12f);
            f.moonPhase = 1f;
            f.sunGlow = sunGlow.getValue();
        } else {
            f.moonX = -f.sunX;
            f.moonY = -f.sunY;
            f.moonZ = -f.sunZ;
            f.moonSize = p.moonSize() * MathHelper.RADIANS_PER_DEGREE;
            f.moonPhase = p.moonPhase();
            f.sunGlow = sunGlow.getValue() * f.daylight;
        }

        setSky(p.skyLo(), p.skyHi());
        setColor(p.planet(), 0);
        setColor(p.ring(), 1);
        setColor(p.neb1(), 2);
        setColor(p.neb2(), 3);
        setColor(p.auroraColor(), 4);
        f.moonR = ((p.moonColor() >> 16) & 0xFF) / 255f;
        f.moonG = ((p.moonColor() >> 8) & 0xFF) / 255f;
        f.moonB = (p.moonColor() & 0xFF) / 255f;

        f.planetSize = planetSize.getValue() * MathHelper.RADIANS_PER_DEGREE;
        f.ringAmount = f.planetSize > 0f ? p.ringAmount() : 0f;
        f.ringOpening = ringOpening.getValue();
        float planetElev = planetHeight.getValue() * MathHelper.RADIANS_PER_DEGREE;
        float planetAzim = 2.3f;
        f.planetX = MathHelper.cos(planetElev) * MathHelper.cos(planetAzim);
        f.planetY = MathHelper.sin(planetElev);
        f.planetZ = MathHelper.cos(planetElev) * MathHelper.sin(planetAzim);

        f.nebulaStrength = nebula.getValue();
        f.starDensity = stars.getValue();
        f.galaxy = galaxy.getValue();
        f.auroraStrength = aurora.getValue();
        f.meteors = meteors.getValue();
        f.clouds = clouds.getValue();
        f.secondSun = p.secondSun();
        f.lookHash = java.util.Objects.hash(preset.getSelected(), Math.round(nebula.getValue() * 100f),
                Math.round(galaxy.getValue() * 100f));

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        renderer.render(f, modelView);
    }

    private float sunDegrees(float tickDelta) {
        try {
            Float value = mc.gameRenderer.getCamera().getEnvironmentAttributeInterpolator()
                    .get(EnvironmentAttributes.SUN_ANGLE_VISUAL, tickDelta);
            if (value != null) return value;
        } catch (RuntimeException ignored) {
        }
        Float value = mc.world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.SUN_ANGLE_VISUAL);
        return value != null ? value : 0f;
    }

    private void setSky(int lo, int hi) {
        frame.skyLoR = ((lo >> 16) & 0xFF) / 255f;
        frame.skyLoG = ((lo >> 8) & 0xFF) / 255f;
        frame.skyLoB = (lo & 0xFF) / 255f;
        frame.skyHiR = ((hi >> 16) & 0xFF) / 255f;
        frame.skyHiG = ((hi >> 8) & 0xFF) / 255f;
        frame.skyHiB = (hi & 0xFF) / 255f;
    }

    private void setColor(int rgb, int slot) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        switch (slot) {
            case 0 -> {
                frame.planetR = r;
                frame.planetG = g;
                frame.planetB = b;
            }
            case 1 -> {
                frame.ringR = r;
                frame.ringG = g;
                frame.ringB = b;
            }
            case 2 -> {
                frame.neb1R = r;
                frame.neb1G = g;
                frame.neb1B = b;
            }
            case 3 -> {
                frame.neb2R = r;
                frame.neb2G = g;
                frame.neb2B = b;
            }
            default -> {
                frame.auroraR = r;
                frame.auroraG = g;
                frame.auroraB = b;
            }
        }
    }
}
