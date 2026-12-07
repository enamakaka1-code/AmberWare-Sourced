package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import net.minecraft.network.packet.s2c.play.GameStateChangeS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.world.MoonPhase;
import net.minecraft.world.World;
import net.minecraft.world.attribute.AmbientParticle;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;

import java.awt.Color;
import java.time.LocalTime;
import java.util.List;

public class Ambience extends ModuleStructure {
    public static Ambience getInstance() {
        return Instance.get(Ambience.class);
    }

    private record Palette(int sky, int fog, int cloud, int sunset, int light) {
    }

    private static final Palette SUNSET = new Palette(0xFF9A5C, 0xFFB27A, 0xFFD0B0, 0xFF6A2A, 0xFFC08A);
    private static final Palette PURPLE_HAZE = new Palette(0x8A4FFF, 0xB07CFF, 0xE0CCFF, 0xFF6FD8, 0xD2B0FF);
    private static final Palette BLOOD_MOON = new Palette(0x6A0A0A, 0x5A0808, 0x8A2020, 0xFF2020, 0xFF6A5A);
    private static final Palette AURORA = new Palette(0x0E5A5A, 0x1A7A70, 0x7FE0C8, 0x5CFFB0, 0x9CF5DA);
    private static final Palette TOXIC = new Palette(0x6E9A1A, 0x8CC22A, 0xC8E86A, 0xD8FF40, 0xC8FF6A);
    private static final Palette FROZEN = new Palette(0x9FD4FF, 0xDDF0FF, 0xFFFFFF, 0xB0E0FF, 0xD8EEFF);
    private static final Palette PASTEL = new Palette(0xA8DCFF, 0xFFC6E6, 0xFFFFFF, 0xFFA8D8, 0xFFE8F4);
    private static final Palette VOID = new Palette(0x05030A, 0x0A0612, 0x2A2040, 0x4A2A80, 0x9A88C8);

    public SelectSetting preset = new SelectSetting("Preset",
            "A ready-made atmosphere for the sky, fog, clouds, sunsets and daylight. Custom = pick every colour "
                    + "yourself below.")
            .value("Custom", "Sunset", "Purple Haze", "Blood Moon", "Aurora", "Toxic", "Frozen", "Pastel", "Void")
            .selected("Custom");

    public BooleanSetting chroma = new BooleanSetting("Chroma",
            "Every atmosphere colour slowly cycles through the rainbow.")
            .setValue(false);

    public SliderSettings chromaSpeed = new SliderSettings("Chroma speed", "How fast the rainbow cycles.")
            .range(0.1f, 5f).setValue(1f)
            .visible(() -> chroma.isValue());

    public BooleanSetting followDaylight = new BooleanSetting("Follow daylight",
            "Custom sky and fog colours get darker at night like the normal sky does. Off = the same colour all day "
                    + "and night.")
            .setValue(true);

    public BooleanSetting customSky = new BooleanSetting("Custom sky", "Replace the colour of the sky.")
            .setValue(true).visible(this::isCustom);
    public ColorSetting skyColor = new ColorSetting("Sky colour", "Sky colour in the Overworld.")
            .value(0xFF7C4DFF).visible(() -> isCustom() && customSky.isValue());
    public ColorSetting netherSkyColor = new ColorSetting("Nether sky", "The haze colour that fills the Nether.")
            .value(0xFF5A0A1E).visible(() -> isCustom() && customSky.isValue());
    public ColorSetting endSkyColor = new ColorSetting("End sky", "Sky colour in the End.")
            .value(0xFF3A1E6A).visible(() -> isCustom() && customSky.isValue());

    public BooleanSetting customFogColor = new BooleanSetting("Custom fog colour",
            "Replace the colour of the fog. It's also the colour of the horizon.")
            .setValue(true).visible(this::isCustom);
    public ColorSetting fogColor = new ColorSetting("Fog colour", "Colour of the fog and the horizon.")
            .value(0xFFB07CFF).visible(() -> isCustom() && customFogColor.isValue());

    public BooleanSetting customClouds = new BooleanSetting("Custom clouds", "Replace the colour of the clouds.")
            .setValue(false).visible(this::isCustom);
    public ColorSetting cloudColor = new ColorSetting("Cloud colour", "Colour of the clouds.")
            .value(0xFFE0CCFF).visible(() -> isCustom() && customClouds.isValue());

    public BooleanSetting customSunset = new BooleanSetting("Custom sunset",
            "Replace the glow around the sun at sunrise and sunset.")
            .setValue(false).visible(this::isCustom);
    public ColorSetting sunsetColor = new ColorSetting("Sunset colour", "Colour of the sunrise and sunset glow.")
            .value(0xFFFF6FD8).visible(() -> isCustom() && customSunset.isValue());

    public BooleanSetting customDaylight = new BooleanSetting("Custom daylight",
            "Tint the light the sky casts on blocks, so the whole world takes on the colour.")
            .setValue(false).visible(this::isCustom);
    public ColorSetting daylightColor = new ColorSetting("Daylight colour", "Colour of daylight on blocks.")
            .value(0xFFD2B0FF).visible(() -> isCustom() && customDaylight.isValue());

    public BooleanSetting endSkyOverworld = new BooleanSetting("End sky",
            "Puts the swirling sky of the End over the Overworld.")
            .setValue(false);

    public SelectSetting fogMode = new SelectSetting("Fog",
            "Vanilla = normal fog. Custom = set where the fog starts and how far you can see. None = no fog at all.")
            .value("Vanilla", "Custom", "None")
            .selected("Custom");

    public SliderSettings fogStart = new SliderSettings("Fog start",
            "Blocks from you where the fog begins. 0 = right in front of you.")
            .range(0, 256).setValue(16)
            .visible(() -> fogMode.isSelected("Custom"));

    public SliderSettings fogEnd = new SliderSettings("Fog end",
            "Blocks from you where the fog becomes solid. Lower = thicker, moodier fog.")
            .range(8, 512).setValue(96)
            .visible(() -> fogMode.isSelected("Custom"));

    public BooleanSetting customWaterFog = new BooleanSetting("Underwater fog",
            "Custom colour and visibility for the fog under water.")
            .setValue(false);
    public ColorSetting waterFogColor = new ColorSetting("Underwater colour", "Colour of the fog under water.")
            .value(0xFF1A5AB0).visible(() -> customWaterFog.isValue());
    public SliderSettings waterFogDistance = new SliderSettings("Underwater visibility",
            "How far you can see under water, in blocks.")
            .range(4, 128).setValue(48)
            .visible(() -> customWaterFog.isValue());

    public SliderSettings cloudHeight = new SliderSettings("Cloud height",
            "Moves the clouds up or down, in blocks. 0 = normal height.")
            .range(-96, 160).setValue(0);

    public SliderSettings starBrightness = new SliderSettings("Stars", "How bright the stars are. 1 = normal.")
            .range(0f, 3f).setValue(1f);

    public BooleanSetting customLightning = new BooleanSetting("Custom lightning", "Replace the colour of lightning.")
            .setValue(false);
    public ColorSetting lightningColor = new ColorSetting("Lightning colour", "Colour of lightning bolts.")
            .value(0xFFB07CFF).visible(() -> customLightning.isValue());

    public BooleanSetting customGrass = new BooleanSetting("Custom grass",
            "Recolour grass in every biome. The world redraws once when you change it.")
            .setValue(false);
    public ColorSetting grassColor = new ColorSetting("Grass colour", "Colour of grass.")
            .value(0xFF9A6BFF).visible(() -> customGrass.isValue());

    public BooleanSetting customFoliage = new BooleanSetting("Custom foliage",
            "Recolour leaves and vines in every biome.")
            .setValue(false);
    public ColorSetting foliageColor = new ColorSetting("Foliage colour", "Colour of leaves and vines.")
            .value(0xFF7C4DFF).visible(() -> customFoliage.isValue());

    public BooleanSetting customWater = new BooleanSetting("Custom water", "Recolour water in every biome.")
            .setValue(false);
    public ColorSetting waterColor = new ColorSetting("Water colour", "Colour of water.")
            .value(0xFF3A6BFF).visible(() -> customWater.isValue());

    public SelectSetting timeMode = new SelectSetting("Time mode",
            "Server = the real time. Fixed = always the hour you pick. Day cycle = the day runs at your speed. "
                    + "Real time = matches your PC clock.")
            .value("Server", "Fixed", "Day cycle", "Real time")
            .selected("Server");
    public SliderSettings hour = new SliderSettings("Hour",
            "Time of day in hours. 6 = sunrise, 12 = noon, 18 = sunset, 0 / 24 = midnight.")
            .range(0f, 24f).setValue(19f)
            .visible(() -> timeMode.isSelected("Fixed"));
    public SliderSettings cycleSpeed = new SliderSettings("Cycle speed",
            "How fast the day runs. 1 = normal (20 minutes a day), 10 = a day in 2 minutes.")
            .range(0.1f, 60f).setValue(1f)
            .visible(() -> timeMode.isSelected("Day cycle"));
    public SliderSettings transition = new SliderSettings("Transition",
            "Seconds the sky takes to glide to a new time, always the short way round the clock. 0 = instant.")
            .range(0f, 5f).setValue(1.5f)
            .visible(() -> !timeMode.isSelected("Server"));

    public SelectSetting weather = new SelectSetting("Weather", "Only changes what you see. Server = the real weather.")
            .value("Server", "Clear", "Rain", "Thunderstorm")
            .selected("Server");
    public SliderSettings rainStrength = new SliderSettings("Rain strength", "How heavy the rain is.")
            .range(0.1f, 1f).setValue(1f)
            .visible(() -> weather.isSelected("Rain") || weather.isSelected("Thunderstorm"));

    public SelectSetting moonPhase = new SelectSetting("Moon", "Which moon is in the sky. Server = the normal phase.")
            .value("Server", "Full", "Waning gibbous", "Third quarter", "Waning crescent", "New", "Waxing crescent",
                    "First quarter", "Waxing gibbous")
            .selected("Server");

    public SelectSetting particles = new SelectSetting("Particles",
            "Something drifting through the air all around you. Server = whatever the biome normally has.")
            .value("Server", "Fireflies", "Cherry petals", "Snow", "Ash", "White ash", "Spores", "Pale leaves", "Magic")
            .selected("Server");
    public SliderSettings particleDensity = new SliderSettings("Particle amount", "How many particles. 1 = normal.")
            .range(0.1f, 3f).setValue(1f)
            .visible(() -> !particles.isSelected("Server"));

    private static final float TICK_SECONDS = 0.05f;

    private double shownTime = -1;
    private double cycleTime;
    private String lastTimeMode = "";
    private long serverTimeOfDay = 6000;
    private boolean serverTicksDay = true;
    private long serverTimeReceived = System.currentTimeMillis();

    private float rain, thunder, realRain, realThunder;
    private boolean weatherActive;

    private List<AmbientParticle> particleList;
    private String particleKey = "";

    private String blockColourKey = "";
    private long blockColourChangedAt;
    private boolean blockReloadPending;

    public Ambience() {
        super("Ambience", "Atmosphere changer: sky, fog, clouds, lighting and world colours", ModuleCategory.RENDER);
        settings(preset, chroma, chromaSpeed, followDaylight,
                customSky, skyColor, netherSkyColor, endSkyColor, customFogColor, fogColor, customClouds, cloudColor,
                customSunset, sunsetColor, customDaylight, daylightColor, endSkyOverworld,
                fogMode, fogStart, fogEnd, customWaterFog, waterFogColor, waterFogDistance,
                cloudHeight, starBrightness, customLightning, lightningColor,
                customGrass, grassColor, customFoliage, foliageColor, customWater, waterColor,
                timeMode, hour, cycleSpeed, transition, weather, rainStrength, moonPhase, particles, particleDensity);
    }

    private boolean isCustom() {
        return preset.isSelected("Custom");
    }

    @Override
    public void activate() {
        if (mc.world != null) {
            serverTimeOfDay = mc.world.getTimeOfDay();
            serverTimeReceived = System.currentTimeMillis();
        }
        shownTime = -1;
        weatherActive = false;
        blockColourKey = "";
    }

    @Override
    public void deactivate() {
        if (mc.world != null && weatherActive) {
            mc.world.setRainGradient(realRain);
            mc.world.setThunderGradient(realThunder);
        }
        weatherActive = false;
        if (usesBlockColours() && mc.worldRenderer != null) mc.worldRenderer.reload();
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.world == null) return;
        tickTime();
        tickWeather();
        tickBlockColours();
    }

    private Palette palette() {
        return switch (preset.getSelected()) {
            case "Sunset" -> SUNSET;
            case "Purple Haze" -> PURPLE_HAZE;
            case "Blood Moon" -> BLOOD_MOON;
            case "Aurora" -> AURORA;
            case "Toxic" -> TOXIC;
            case "Frozen" -> FROZEN;
            case "Pastel" -> PASTEL;
            case "Void" -> VOID;
            default -> null;
        };
    }

    private Integer atmosphereColour(String part) {
        Palette p = palette();
        Integer rgb;
        if (p != null) {
            rgb = switch (part) {
                case "sky" -> p.sky();
                case "fog" -> p.fog();
                case "cloud" -> p.cloud();
                case "sunset" -> p.sunset();
                default -> p.light();
            };
        } else {
            rgb = switch (part) {
                case "sky" -> customSky.isValue() ? skyFor(dimension()) : null;
                case "fog" -> customFogColor.isValue() ? fogColor.getColor() : null;
                case "cloud" -> customClouds.isValue() ? cloudColor.getColor() : null;
                case "sunset" -> customSunset.isValue() ? sunsetColor.getColor() : null;
                default -> customDaylight.isValue() ? daylightColor.getColor() : null;
            };
        }
        if (rgb == null) return null;
        float offset = switch (part) {
            case "sky" -> 0f;
            case "fog" -> 0.08f;
            case "cloud" -> 0.16f;
            case "sunset" -> 0.5f;
            default -> 0.04f;
        };
        return chromaShift(rgb & 0xFFFFFF, offset);
    }

    private int skyFor(String dimension) {
        return switch (dimension) {
            case "nether" -> netherSkyColor.getColor();
            case "end" -> endSkyColor.getColor();
            default -> skyColor.getColor();
        };
    }

    private String dimension() {
        if (mc.world == null) return "overworld";
        if (mc.world.getRegistryKey() == World.NETHER) return "nether";
        if (mc.world.getRegistryKey() == World.END) return "end";
        return "overworld";
    }

    private int chromaShift(int rgb, float offset) {
        if (!chroma.isValue()) return rgb;
        float[] hsb = Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
        float hue = (System.currentTimeMillis() % 100_000L) / 1000f * 0.08f * chromaSpeed.getValue() + offset;
        float saturation = Math.max(hsb[1], 0.55f);
        float brightness = Math.max(hsb[2], 0.35f);
        return Color.HSBtoRGB(hue - (float) Math.floor(hue), saturation, brightness) & 0xFFFFFF;
    }

    private float daylight() {
        if (!followDaylight.isValue() || !dimension().equals("overworld") || mc.world == null) return 1f;
        Float factor = mc.world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.SKY_LIGHT_FACTOR_VISUAL);
        float f = factor == null ? 1f : Math.max(0f, Math.min(1f, factor));
        return 0.07f + 0.93f * f;
    }

    private static int shade(int rgb, float k) {
        if (k >= 0.999f) return rgb;
        int r = Math.round(((rgb >> 16) & 0xFF) * k), g = Math.round(((rgb >> 8) & 0xFF) * k), b = Math.round((rgb & 0xFF) * k);
        return (r << 16) | (g << 8) | b;
    }

    @SuppressWarnings("unchecked")
    public <T> T filter(EnvironmentAttribute<T> attribute, T value) {
        if (!isState() || value == null) return value;

        if (attribute == EnvironmentAttributes.SKY_COLOR_VISUAL) {
            Integer c = atmosphereColour("sky");
            return c == null ? value : (T) Integer.valueOf(keepAlpha((Integer) value, shade(c, daylight())));
        }
        if (attribute == EnvironmentAttributes.FOG_COLOR_VISUAL) {
            Integer c = atmosphereColour("fog");
            if (c == null && dimension().equals("nether") && isCustom() && customSky.isValue()) {
                c = chromaShift(netherSkyColor.getColor() & 0xFFFFFF, 0f);
            }
            return c == null ? value : (T) Integer.valueOf(keepAlpha((Integer) value, shade(c, daylight())));
        }
        if (attribute == EnvironmentAttributes.CLOUD_COLOR_VISUAL) {
            Integer c = atmosphereColour("cloud");
            return c == null ? value : (T) Integer.valueOf(keepAlpha((Integer) value, shade(c, Math.max(0.25f, daylight()))));
        }
        if (attribute == EnvironmentAttributes.SUNRISE_SUNSET_COLOR_VISUAL) {
            Integer c = atmosphereColour("sunset");
            return c == null ? value : (T) Integer.valueOf(keepAlpha((Integer) value, c));
        }
        if (attribute == EnvironmentAttributes.SKY_LIGHT_COLOR_VISUAL) {
            Integer c = atmosphereColour("light");
            return c == null ? value : (T) Integer.valueOf(keepAlpha((Integer) value, c));
        }

        if (attribute == EnvironmentAttributes.FOG_START_DISTANCE_VISUAL) {
            if (fogMode.isSelected("Custom")) return (T) Float.valueOf(fogStart.getValue());
            if (fogMode.isSelected("None")) return (T) Float.valueOf(100_000f);
            return value;
        }
        if (attribute == EnvironmentAttributes.FOG_END_DISTANCE_VISUAL
                || attribute == EnvironmentAttributes.SKY_FOG_END_DISTANCE_VISUAL) {
            if (fogMode.isSelected("Custom")) return (T) Float.valueOf(Math.max(fogEnd.getValue(), fogStart.getValue() + 1f));
            if (fogMode.isSelected("None")) return (T) Float.valueOf(100_001f);
            return value;
        }
        if (attribute == EnvironmentAttributes.WATER_FOG_COLOR_VISUAL && customWaterFog.isValue()) {
            return (T) Integer.valueOf(keepAlpha((Integer) value, waterFogColor.getColor() & 0xFFFFFF));
        }
        if (attribute == EnvironmentAttributes.WATER_FOG_START_DISTANCE_VISUAL && customWaterFog.isValue()) {
            return (T) Float.valueOf(-8f);
        }
        if (attribute == EnvironmentAttributes.WATER_FOG_END_DISTANCE_VISUAL && customWaterFog.isValue()) {
            return (T) Float.valueOf(waterFogDistance.getValue());
        }

        if (attribute == EnvironmentAttributes.CLOUD_HEIGHT_VISUAL && cloudHeight.getValue() != 0f) {
            return (T) Float.valueOf((Float) value + cloudHeight.getValue());
        }
        if (attribute == EnvironmentAttributes.STAR_BRIGHTNESS_VISUAL && starBrightness.getValue() != 1f) {
            return (T) Float.valueOf((Float) value * starBrightness.getValue());
        }
        if (attribute == EnvironmentAttributes.MOON_PHASE_VISUAL) {
            MoonPhase phase = moon();
            return phase == null ? value : (T) phase;
        }
        if (attribute == EnvironmentAttributes.AMBIENT_PARTICLES_VISUAL) {
            List<AmbientParticle> custom = ambientParticles();
            return custom == null ? value : (T) custom;
        }
        return value;
    }

    private static int keepAlpha(int original, int rgb) {
        return (original & 0xFF000000) | (rgb & 0xFFFFFF);
    }

    public boolean wantsEndSky() {
        return isState() && endSkyOverworld.isValue() && dimension().equals("overworld");
    }

    public float[] lightningRgb() {
        if (!isState() || !customLightning.isValue()) return null;
        int c = chromaShift(lightningColor.getColor() & 0xFFFFFF, 0.3f);
        return new float[]{((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f};
    }

    public int grassColour() {
        return isState() && customGrass.isValue() ? grassColor.getColor() | 0xFF000000 : -1;
    }

    public int foliageColour() {
        return isState() && customFoliage.isValue() ? foliageColor.getColor() | 0xFF000000 : -1;
    }

    public int waterColour() {
        return isState() && customWater.isValue() ? waterColor.getColor() | 0xFF000000 : -1;
    }

    private boolean usesBlockColours() {
        return customGrass.isValue() || customFoliage.isValue() || customWater.isValue();
    }

    private void tickBlockColours() {
        String key = customGrass.isValue() + ":" + grassColor.getColor() + "|" + customFoliage.isValue() + ":"
                + foliageColor.getColor() + "|" + customWater.isValue() + ":" + waterColor.getColor();
        if (!key.equals(blockColourKey)) {
            boolean first = blockColourKey.isEmpty();
            blockColourKey = key;
            if (!first || usesBlockColours()) {
                blockColourChangedAt = System.currentTimeMillis();
                blockReloadPending = true;
            }
        }
        if (blockReloadPending && System.currentTimeMillis() - blockColourChangedAt > 400L && mc.worldRenderer != null) {
            blockReloadPending = false;
            mc.worldRenderer.reload();
        }
    }

    private void tickTime() {
        String mode = timeMode.getSelected();
        if (mode.equals("Server")) {
            shownTime = -1;
            lastTimeMode = mode;
            return;
        }
        if (shownTime < 0) shownTime = Math.floorMod(serverNow(), 24000L);
        if (mode.equals("Day cycle") && !lastTimeMode.equals("Day cycle")) cycleTime = shownTime;
        lastTimeMode = mode;

        double target = switch (mode) {
            case "Day cycle" -> cycleTime = (cycleTime + cycleSpeed.getValue()) % 24000.0;
            case "Real time" -> {
                LocalTime now = LocalTime.now();
                yield hoursToTicks(now.getHour() + now.getMinute() / 60.0 + now.getSecond() / 3600.0);
            }
            default -> hoursToTicks(hour.getValue());
        };

        float seconds = transition.getValue();
        if (seconds <= 0.01f || mode.equals("Day cycle")) {
            shownTime = target;
        } else {
            double delta = ((target - shownTime + 12000.0) % 24000.0 + 24000.0) % 24000.0 - 12000.0;
            double k = 1.0 - Math.exp(-TICK_SECONDS / (seconds / 3.0));
            shownTime = ((shownTime + delta * k) % 24000.0 + 24000.0) % 24000.0;
            if (Math.abs(delta) < 1.0) shownTime = target;
        }
    }

    private static double hoursToTicks(double hours) {
        return ((hours - 6.0) * 1000.0 % 24000.0 + 24000.0) % 24000.0;
    }

    private long serverNow() {
        long elapsed = serverTicksDay ? (System.currentTimeMillis() - serverTimeReceived) / 50L : 0L;
        return serverTimeOfDay + elapsed;
    }

    public boolean overridesTime() {
        return isState() && !timeMode.isSelected("Server") && shownTime >= 0;
    }

    public long getCustomTime() {
        return Math.floorDiv(serverNow(), 24000L) * 24000L + (long) shownTime;
    }

    private void tickWeather() {
        if (weather.isSelected("Server")) {
            if (weatherActive) {
                mc.world.setRainGradient(realRain);
                mc.world.setThunderGradient(realThunder);
                weatherActive = false;
            }
            return;
        }
        if (!weatherActive) {
            rain = realRain = mc.world.getRainGradient(1f);
            thunder = realThunder = mc.world.getThunderGradient(1f);
            weatherActive = true;
        }
        float strength = rainStrength.getValue();
        rain = approach(rain, weather.isSelected("Clear") ? 0f : strength, 0.02f);
        thunder = approach(thunder, weather.isSelected("Thunderstorm") ? strength : 0f, 0.02f);
        mc.world.setRainGradient(rain);
        mc.world.setThunderGradient(thunder);
    }

    private static float approach(float value, float target, float step) {
        return Math.abs(target - value) <= step ? target : value + Math.signum(target - value) * step;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof WorldTimeUpdateS2CPacket packet) {
            serverTimeOfDay = packet.timeOfDay();
            serverTicksDay = packet.tickDayTime();
            serverTimeReceived = System.currentTimeMillis();
            if (!timeMode.isSelected("Server")) event.cancel();
        } else if (event.getPacket() instanceof GameStateChangeS2CPacket packet && !weather.isSelected("Server")) {
            GameStateChangeS2CPacket.Reason reason = packet.getReason();
            if (reason == GameStateChangeS2CPacket.RAIN_GRADIENT_CHANGED) {
                realRain = packet.getValue();
                event.cancel();
            } else if (reason == GameStateChangeS2CPacket.THUNDER_GRADIENT_CHANGED) {
                realThunder = packet.getValue();
                event.cancel();
            } else if (reason == GameStateChangeS2CPacket.RAIN_STOPPED) {
                realRain = 0f;
                event.cancel();
            } else if (reason == GameStateChangeS2CPacket.RAIN_STARTED) {
                event.cancel();
            }
        }
    }

    private MoonPhase moon() {
        return switch (moonPhase.getSelected()) {
            case "Full" -> MoonPhase.FULL_MOON;
            case "Waning gibbous" -> MoonPhase.WANING_GIBBOUS;
            case "Third quarter" -> MoonPhase.THIRD_QUARTER;
            case "Waning crescent" -> MoonPhase.WANING_CRESCENT;
            case "New" -> MoonPhase.NEW_MOON;
            case "Waxing crescent" -> MoonPhase.WAXING_CRESCENT;
            case "First quarter" -> MoonPhase.FIRST_QUARTER;
            case "Waxing gibbous" -> MoonPhase.WAXING_GIBBOUS;
            default -> null;
        };
    }

    private List<AmbientParticle> ambientParticles() {
        String key = particles.getSelected() + particleDensity.getValue();
        if (!key.equals(particleKey)) {
            particleKey = key;
            float d = particleDensity.getValue();
            particleList = switch (particles.getSelected()) {
                case "Fireflies" -> AmbientParticle.of(ParticleTypes.FIREFLY, 0.004f * d);
                case "Cherry petals" -> AmbientParticle.of(ParticleTypes.CHERRY_LEAVES, 0.012f * d);
                case "Snow" -> AmbientParticle.of(ParticleTypes.SNOWFLAKE, 0.02f * d);
                case "Ash" -> AmbientParticle.of(ParticleTypes.ASH, 0.03f * d);
                case "White ash" -> AmbientParticle.of(ParticleTypes.WHITE_ASH, 0.04f * d);
                case "Spores" -> AmbientParticle.of(ParticleTypes.SPORE_BLOSSOM_AIR, 0.02f * d);
                case "Pale leaves" -> AmbientParticle.of(ParticleTypes.PALE_OAK_LEAVES, 0.01f * d);
                case "Magic" -> List.of(new AmbientParticle(ParticleTypes.END_ROD, 0.0025f * d),
                        new AmbientParticle(ParticleTypes.GLOW, 0.003f * d));
                default -> null;
            };
        }
        return particleList;
    }
}
