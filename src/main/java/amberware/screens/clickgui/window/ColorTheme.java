package amberware.screens.clickgui.window;

import net.minecraft.client.MinecraftClient;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ColorTheme {
    public static final String CUSTOM_NAME = "Custom";

    public final String name;
    public final Color backdropDim;
    public final Color shellGlass;
    public final Color cardGlass;
    public final Color cardHover;
    public final Color controlGlass;
    public final Color border;
    public final Color accent;
    public final Color secondaryAccent;
    public final Color primaryText;
    public final Color secondaryText;
    public final Color disabledText;
    public final Color danger = new Color(255, 91, 108);

    private ColorTheme(String name, int backdrop, int shell, int card, int cardHover, int control, int border,
                       int accent, int secondaryAccent, int primaryText, int secondaryText, int disabledText) {
        this.name = name;
        this.backdropDim = new Color(backdrop);
        this.shellGlass = new Color(shell);
        this.cardGlass = new Color(card);
        this.cardHover = new Color(cardHover);
        this.controlGlass = new Color(control);
        this.border = new Color(border);
        this.accent = new Color(accent);
        this.secondaryAccent = new Color(secondaryAccent);
        this.primaryText = new Color(primaryText);
        this.secondaryText = new Color(secondaryText);
        this.disabledText = new Color(disabledText);
    }

    public static ColorTheme fromAccent(String name, Color accent, float tint) {
        float[] hsb = Color.RGBtoHSB(accent.getRed(), accent.getGreen(), accent.getBlue(), null);
        float h = hsb[0];
        return new ColorTheme(name,
                hsb(h, 0.40f * tint, 0.025f), hsb(h, 0.30f * tint, 0.050f), hsb(h, 0.26f * tint, 0.075f),
                hsb(h, 0.26f * tint, 0.110f), hsb(h, 0.24f * tint, 0.135f), hsb(h, 0.32f * tint, 0.230f),
                accent.getRGB(), hsb((h + 0.07f) % 1f, Math.min(1f, hsb[1]), Math.min(1f, hsb[2] * 1.05f)),
                hsb(h, 0.03f * tint, 0.99f), hsb(h, 0.13f * tint, 0.84f), hsb(h, 0.18f * tint, 0.56f));
    }

    private static int hsb(float h, float s, float b) {
        return Color.HSBtoRGB(h, Math.max(0f, Math.min(1f, s)), Math.max(0f, Math.min(1f, b)));
    }

    public static final ColorTheme ROYAL_OBSIDIAN = new ColorTheme("Purple",
            0x06050A, 0x0C0B10, 0x121118, 0x1A1822, 0x1E1C27, 0x2E253E,
            0xA855F7, 0xD946EF, 0xFDF8FF, 0xCBC0DE, 0x7E7294);

    public static final ColorTheme VOID_ECLIPSE = new ColorTheme("Lilac",
            0x040407, 0x08080C, 0x0E0E14, 0x15141E, 0x1A1824, 0x282038,
            0xC084FC, 0xEC4899, 0xFAF5FF, 0xD4C4E8, 0x76688B);

    public static final ColorTheme CARBON_VIOLET = new ColorTheme("Grape",
            0x050508, 0x0A0A0E, 0x111116, 0x181820, 0x1D1C26, 0x2C263A,
            0x9333EA, 0xA855F7, 0xFDF4FF, 0xC8B8E0, 0x726488);

    public static final ColorTheme DARK_IRIS = new ColorTheme("Indigo",
            0x040407, 0x08080D, 0x0E0E15, 0x151520, 0x1A1926, 0x27243C,
            0x818CF8, 0xC084FC, 0xF5F6FF, 0xC4C7E8, 0x6E7398);

    public static final ColorTheme PLUM_NOIR = new ColorTheme("Magenta",
            0x060306, 0x0B070E, 0x120C16, 0x1A131F, 0x201827, 0x35213E,
            0xD946EF, 0x818CF8, 0xFFF5FD, 0xD8B8DC, 0x7E6482);

    public static final ColorTheme MIDNIGHT = new ColorTheme("Blue",
            0x030616, 0x080D1F, 0x0F162C, 0x172140, 0x22293D, 0x263F74,
            0x548EFF, 0x5BE1FF, 0xF0F5FF, 0xBACCE8, 0x6E7F9E);

    public static final ColorTheme NEON_CYBER = new ColorTheme("Mint",
            0x030405, 0x080B0C, 0x0F1416, 0x182024, 0x222729, 0x13644C,
            0x1CFFB4, 0xC058FF, 0xEDFFF9, 0xA8E5D2, 0x608A7C);

    public static final ColorTheme CRIMSON_VOID = new ColorTheme("Red",
            0x080304, 0x0E0709, 0x150B0E, 0x1E1014, 0x241419, 0x3D1B22,
            0xFF4958, 0xC084FC, 0xFFF1F2, 0xE5B8BC, 0x8A5E64);

    public static final ColorTheme RE_ZERO = new ColorTheme("Re:Zero",
            0x05030A, 0x0A0711, 0x100B1A, 0x181027, 0x1D152E, 0x3A2460,
            0xB389FF, 0x7FC4FF, 0xF7F2FF, 0xCFC0E8, 0x7A6C96);

    public static final ColorTheme AMBER = fromAccent("Amber", new Color(0xF59E0B), 1f);
    public static final ColorTheme EMERALD = fromAccent("Green", new Color(0x10B981), 1f);
    public static final ColorTheme GRAPHITE = fromAccent("Steel", new Color(0x60A5FA), 0f);

    private static final ColorTheme[] PRESETS = {
            ROYAL_OBSIDIAN, VOID_ECLIPSE, CARBON_VIOLET, DARK_IRIS, PLUM_NOIR, MIDNIGHT,
            NEON_CYBER, CRIMSON_VOID, RE_ZERO, AMBER, EMERALD, GRAPHITE
    };

    private static final String SAVE_FILE = "amberware_theme.txt";
    private static Color customAccent = new Color(0xA855F7);
    private static float customHue = 0.77f, customSat = 0.65f, customBri = 0.97f;
    private static ColorTheme custom = fromAccent(CUSTOM_NAME, customAccent, 1f);
    private static ColorTheme active = ROYAL_OBSIDIAN;
    private static boolean loaded = false;

    public static List<ColorTheme> all() {
        if (!loaded) load();
        List<ColorTheme> list = new ArrayList<>(List.of(PRESETS));
        list.add(custom);
        return list;
    }

    public static ColorTheme getActive() {
        if (!loaded) load();
        return active;
    }

    public static void setActive(ColorTheme theme) {
        if (theme == null) return;
        active = theme;
        save();
    }

    public static Color getCustomAccent() {
        if (!loaded) load();
        return customAccent;
    }

    public static float[] getCustomHsb() {
        if (!loaded) load();
        return new float[]{customHue, customSat, customBri, 1f};
    }

    public static void setCustomHsb(float hue, float saturation, float brightness) {
        customHue = clamp01(hue);
        customSat = clamp01(saturation);
        customBri = clamp01(brightness);
        customAccent = Color.getHSBColor(customHue, customSat, customBri);
        custom = fromAccent(CUSTOM_NAME, customAccent, 1f);
        active = custom;
    }

    public static void setCustomAccent(Color accent) {
        float[] hsb = Color.RGBtoHSB(accent.getRed(), accent.getGreen(), accent.getBlue(), null);
        setCustomHsb(hsb[0], hsb[1], hsb[2]);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(1f, v);
    }

    public static void save() {
        try {
            Files.writeString(saveFile(), active.name + "\n" + String.format("#%06X", customAccent.getRGB() & 0xFFFFFF));
        } catch (Exception ignored) {}
    }

    private static void load() {
        loaded = true;
        try {
            Path file = saveFile();
            if (!Files.exists(file)) return;
            List<String> lines = Files.readAllLines(file);
            if (lines.size() > 1 && lines.get(1).trim().startsWith("#")) {
                customAccent = new Color(Integer.parseInt(lines.get(1).trim().substring(1), 16));
                float[] hsb = Color.RGBtoHSB(customAccent.getRed(), customAccent.getGreen(), customAccent.getBlue(), null);
                customHue = hsb[0];
                customSat = hsb[1];
                customBri = hsb[2];
                custom = fromAccent(CUSTOM_NAME, customAccent, 1f);
            }
            String name = lines.isEmpty() ? "" : renamed(lines.get(0).trim());
            if (name.equalsIgnoreCase(CUSTOM_NAME)) active = custom;
            for (ColorTheme t : PRESETS) {
                if (t.name.equalsIgnoreCase(name)) active = t;
            }
        } catch (Exception ignored) {}
    }

    private static String renamed(String name) {
        return switch (name) {
            case "Royal Obsidian" -> "Purple";
            case "Void Eclipse" -> "Lilac";
            case "Carbon Violet" -> "Grape";
            case "Dark Iris" -> "Indigo";
            case "Plum Noir" -> "Magenta";
            case "Midnight" -> "Blue";
            case "Neon Cyber" -> "Mint";
            case "Crimson Void" -> "Red";
            case "Emerald" -> "Green";
            case "Graphite" -> "Steel";
            default -> name;
        };
    }

    private static Path saveFile() throws java.io.IOException {
        Path dir = MinecraftClient.getInstance().runDirectory.toPath().resolve("mods");
        Files.createDirectories(dir);
        return dir.resolve(SAVE_FILE);
    }

    public static int argb(Color c, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (c.getRGB() & 0x00FFFFFF);
    }

    public static Color mix(Color a, Color b, float t) {
        float f = Math.max(0f, Math.min(1f, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * f),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * f),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * f));
    }
}
