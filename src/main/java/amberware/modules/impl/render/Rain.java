package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.rain.RainField;
import amberware.modules.impl.render.rain.RainRenderer;
import amberware.modules.impl.render.rain.RainTextures;
import amberware.modules.impl.render.reflections.GroundFx;
import amberware.modules.impl.render.reflections.GroundFxRenderer;
import amberware.modules.impl.render.reflections.ShelterMap;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;

import java.util.Random;

public class Rain extends ModuleStructure {
    public static Rain getInstance() {
        return Instance.get(Rain.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Rain", "Ground", "Sky & sound");

    private final SliderSettings intensity = new SliderSettings("Intensity", "Drizzle at the low end, a downpour at the top.")
            .range(0.1f, 1f).setValue(0.7f).visible(() -> page.isSelected("Rain"));
    private final SliderSettings maxDrops = new SliderSettings("Max drops", "Drops at full intensity. Lower it for more FPS.")
            .range(1000, 16000).setValue(6000f).visible(() -> page.isSelected("Rain"));
    private final SliderSettings range = new SliderSettings("Range", "Radius around you that individual drops fill, in blocks.")
            .range(12f, 48f).setValue(26f).visible(() -> page.isSelected("Rain"));
    private final SliderSettings streak = new SliderSettings("Streak length", "Motion blur of each drop.")
            .range(0.4f, 2f).setValue(1f).visible(() -> page.isSelected("Rain"));
    private final SliderSettings wind = new SliderSettings("Wind", "How hard the rain is blown sideways.")
            .range(0f, 1f).setValue(0.2f).visible(() -> page.isSelected("Rain"));
    private final SliderSettings windDirection = new SliderSettings("Wind direction", "Compass direction the wind blows towards, in degrees.")
            .range(0f, 360f).setValue(35f).visible(() -> page.isSelected("Rain") && wind.getValue() > 0f);
    private final BooleanSetting gusts = new BooleanSetting("Gusts", "The wind rises and falls.")
            .setValue(true).visible(() -> page.isSelected("Rain") && wind.getValue() > 0f);
    private final ColorSetting color = new ColorSetting("Drop colour", "Colour of the drops (they are also lit by the sky).")
            .value(0xFFC4D2E0).visible(() -> page.isSelected("Rain"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "How visible each drop is.")
            .range(0.1f, 1f).setValue(0.5f).visible(() -> page.isSelected("Rain"));
    private final BooleanSetting sheets = new BooleanSetting("Distant rain", "Soft rain curtains beyond the individual drops.")
            .setValue(true).visible(() -> page.isSelected("Rain"));
    private final BooleanSetting splashes = new BooleanSetting("Splashes", "Rings and droplets where rain hits the ground and water.")
            .setValue(true).visible(() -> page.isSelected("Rain"));

    private final SliderSettings wetness = new SliderSettings("Wetness", "How soaked the ground gets: darker, glossier, reflective.")
            .range(0f, 1f).setValue(0.85f).visible(() -> page.isSelected("Ground"));
    private final SliderSettings puddles = new SliderSettings("Puddles", "How much of the ground is covered by mirror-like puddles.")
            .range(0f, 1f).setValue(0.45f).visible(() -> page.isSelected("Ground"));
    private final SliderSettings ripples = new SliderSettings("Ripples", "Rings from drops landing on wet ground and puddles.")
            .range(0f, 1f).setValue(0.8f).visible(() -> page.isSelected("Ground"));
    private final SliderSettings smear = new SliderSettings("Smear", "Streaks reflections vertically, like lights on a wet street.")
            .range(0f, 1f).setValue(0.3f).visible(() -> page.isSelected("Ground"));
    private final SliderSettings darken = new SliderSettings("Darkening", "Wet blocks get darker.")
            .range(0f, 1f).setValue(0.55f).visible(() -> page.isSelected("Ground"));
    private final SliderSettings haze = new SliderSettings("Haze", "Grey rain haze that thickens with distance.")
            .range(0f, 1f).setValue(0.35f).visible(() -> page.isSelected("Ground"));

    private final BooleanSetting overcast = new BooleanSetting("Overcast", "Greys and darkens the sky, fog and daylight while it rains.")
            .setValue(true).visible(() -> page.isSelected("Sky & sound"));
    private final BooleanSetting sound = new BooleanSetting("Sound", "Rain sounds around you (muffled under a roof).")
            .setValue(true).visible(() -> page.isSelected("Sky & sound"));
    private final SliderSettings volume = new SliderSettings("Volume", "Loudness of the rain.")
            .range(0f, 1f).setValue(0.7f).visible(() -> page.isSelected("Sky & sound") && sound.isValue());
    private final BooleanSetting thunder = new BooleanSetting("Thunder", "Now and then a lightning flash lights everything up, followed by thunder.")
            .setValue(false).visible(() -> page.isSelected("Sky & sound"));

    private final RainField field = new RainField();
    private final RainRenderer renderer = new RainRenderer();
    private final RainRenderer.Look look = new RainRenderer.Look();
    private final Linger linger = new Linger(2.5, 9.0);
    private final long start = System.currentTimeMillis();
    private boolean leaving;
    private long lastNanos;
    private double tickAccum;
    private int soundCooldown;
    private int thunderCooldown = 300;
    private int thunderDelay = -1;
    private float flash;
    private float skyAmount;

    public Rain() {
        super("Rain", "Extremely realistic rain with wet, reflective ground", ModuleCategory.RENDER);
        settings(page, intensity, maxDrops, range, streak, wind, windDirection, gusts, color, opacity, sheets, splashes,
                wetness, puddles, ripples, smear, darken, haze,
                overcast, sound, volume, thunder);
        GroundFxRenderer.registerPipelines();
        RainTextures.registerPipelines();
    }

    @Override
    public void activate() {
        leaving = false;
        lastNanos = 0;
        linger.enter();
    }

    @Override
    public void deactivate() {
        leaving = true;
        linger.leave(this::fadeFrame, () -> {
            leaving = false;
            skyAmount = 0f;
            flash = 0f;
            field.clear();
            GroundFx.releaseIfIdle();
        });
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        field.clear();
    }

    @EventHandler(Priority.HIGH)
    public void onGround(WorldRenderEvent e) {
        if (!reflectionsOn()) GroundFx.render(e);
    }

    @EventHandler(Priority.LOW)
    public void onWorldRender(WorldRenderEvent e) {
        frame(e);
    }

    private void fadeFrame(WorldRenderEvent e) {
        if (!reflectionsOn()) GroundFx.render(e);
        frame(e);
    }

    private static boolean reflectionsOn() {
        Reflections reflections = Reflections.getInstance();
        return reflections != null && reflections.contributes();
    }

    public boolean contributes() {
        return isState() || leaving;
    }

    private void frame(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        boolean mirror = GroundFx.mirroring();
        float k = linger.value();
        if (!mirror) {
            skyAmount = overcast.isValue() ? intensity.getValue() * k : 0f;
            step(k);
        }

        float time = ((System.currentTimeMillis() - start) % 3_600_000L) / 1000f;
        look.color = color.getColor() & 0xFFFFFF;
        look.opacity = opacity.getValue();
        look.brightness = skyBrightness();
        look.length = streak.getValue();
        look.radius = range.getValue();
        look.intensity = intensity.getValue() * k;
        look.sheets = sheets.isValue() ? 1f : 0f;
        look.drawSheets = sheets.isValue();
        look.drawSplashes = splashes.isValue();
        look.time = time;
        renderer.render(e.getStack(), field, (float) tickAccum, look, mirror);
    }

    private void step(float k) {
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.0 : Math.min(0.25, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (mc.isPaused()) return;
        tickAccum += dt * 20.0;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        float angle = windDirection.getValue() * MathHelper.RADIANS_PER_DEGREE;
        float strength = wind.getValue() * 0.32f;
        int target = Math.round(maxDrops.getValue() * intensity.getValue() * k);
        int steps = 0;
        while (tickAccum >= 1.0 && steps++ < 5) {
            tickAccum -= 1.0;
            field.tick(cam, target, range.getValue(), MathHelper.cos(angle) * strength, MathHelper.sin(angle) * strength,
                    gusts.isValue(), splashes.isValue(), 16f);
            tickSound(cam, k);
            flash *= 0.78f;
        }
        if (tickAccum >= 1.0) tickAccum %= 1.0;
    }

    private void tickSound(Vec3d cam, float k) {
        Random rng = field.random();
        if (thunder.isValue() && isState()) {
            if (--thunderCooldown <= 0) {
                flash = 1f;
                thunderDelay = 15 + rng.nextInt(70);
                thunderCooldown = 400 + rng.nextInt(1400);
            }
            if (thunderDelay > 0 && --thunderDelay == 0 && sound.isValue()) {
                double a = rng.nextDouble() * Math.PI * 2.0;
                mc.world.playSoundClient(cam.x + Math.cos(a) * 60.0, cam.y + 20.0, cam.z + Math.sin(a) * 60.0,
                        SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.WEATHER,
                        volume.getValue() * 2.5f, 0.75f + rng.nextFloat() * 0.25f, false);
            }
        }
        if (!sound.isValue() || mc.world.isRaining()) return;
        if (--soundCooldown > 0) return;
        soundCooldown = 2 + rng.nextInt(3);
        Vec3d hit = field.randomHit(cam, 10f);
        if (hit == null) return;
        float v = volume.getValue() * k * (0.45f + 0.55f * intensity.getValue());
        boolean above = hit.y > cam.y + 1.0
                && ShelterMap.get().top(MathHelper.floor(cam.x), MathHelper.floor(cam.z)) > MathHelper.floor(cam.y);
        SoundEvent event = above ? SoundEvents.WEATHER_RAIN_ABOVE : SoundEvents.WEATHER_RAIN;
        mc.world.playSoundClient(hit.x, hit.y, hit.z, event, SoundCategory.WEATHER,
                above ? 0.1f * v : 0.2f * v, above ? 0.5f : 1f, false);
    }

    private float skyBrightness() {
        float factor = 1f;
        try {
            Float f = mc.world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.SKY_LIGHT_FACTOR_VISUAL);
            if (f != null) factor = f;
        } catch (RuntimeException ignored) {
        }
        return MathHelper.clamp(0.2f + 0.8f * factor + flash * 0.8f, 0f, 1.6f);
    }

    public void fillGround(GroundFxRenderer.Frame f) {
        float k = linger.value();
        float i = intensity.getValue();
        f.wetness = wetness.getValue() * k;
        f.puddles = puddles.getValue();
        f.ripples = ripples.getValue() * Math.min(1f, 0.35f + i);
        f.rippleDensity = 0.25f + 0.7f * i;
        f.smear = smear.getValue();
        f.darken = darken.getValue();
        f.haze = haze.getValue() * i * k;
        f.glint *= 1f - 0.85f * i * k;
        if (flash > 0.01f) f.sky = overcastColour(f.sky, 0f, 1f);
    }

    public float flash() {
        return contributes() ? flash : 0f;
    }

    @SuppressWarnings("unchecked")
    public <T> T filter(EnvironmentAttribute<T> attribute, T value) {
        if (value == null || (skyAmount <= 0.001f && flash <= 0.01f)) return value;
        if (attribute == EnvironmentAttributes.SKY_COLOR_VISUAL || attribute == EnvironmentAttributes.FOG_COLOR_VISUAL) {
            int c = (Integer) value;
            return (T) Integer.valueOf(c & 0xFF000000 | overcastColour(c & 0xFFFFFF, skyAmount, 0.8f));
        }
        if (attribute == EnvironmentAttributes.CLOUD_COLOR_VISUAL) {
            int c = (Integer) value;
            return (T) Integer.valueOf(c & 0xFF000000 | overcastColour(c & 0xFFFFFF, skyAmount, 0.62f));
        }
        if (attribute == EnvironmentAttributes.SKY_LIGHT_FACTOR_VISUAL) {
            float v = (Float) value;
            return (T) Float.valueOf(MathHelper.clamp(v * (1f - 0.22f * skyAmount) + flash * 0.65f, 0f, 1f));
        }
        return value;
    }

    private int overcastColour(int rgb, float amount, float greyLevel) {
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float lum = 0.299f * r + 0.587f * g + 0.114f * b;
        float grey = lum * greyLevel;
        float t = 0.7f * amount;
        float dim = 1f - 0.25f * amount;
        r = (r + (grey - r) * t) * dim;
        g = (g + (grey - g) * t) * dim;
        b = (b + (grey * 1.04f - b) * t) * dim;
        float fl = flash * 0.55f;
        r += (0.85f - r) * fl;
        g += (0.88f - g) * fl;
        b += (1.0f - b) * fl;
        return MathHelper.clamp(Math.round(r * 255f), 0, 255) << 16
                | MathHelper.clamp(Math.round(g * 255f), 0, 255) << 8
                | MathHelper.clamp(Math.round(b * 255f), 0, 255);
    }
}
