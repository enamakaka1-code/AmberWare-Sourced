package amberware.modules.impl.render.capes;

import java.awt.Color;

public final class CapePalette {
    public static final String[] NAMES = {
            "Client", "Amber", "Inferno", "Ocean", "Toxic", "Sakura", "Frost", "Royal", "Blood",
            "Midnight", "Sunset", "Vaporwave", "Emerald", "Mono", "Custom"
    };

    final float[] bg = new float[3];
    final float[] a = new float[3];
    final float[] b = new float[3];
    final float[] c = new float[3];

    public void set(int bg, int a, int b, int c) {
        unpack(bg, this.bg);
        unpack(a, this.a);
        unpack(b, this.b);
        unpack(c, this.c);
    }

    public static boolean preset(String name, int[] out) {
        int[] p = switch (name) {
            case "Amber" -> new int[]{0x140B02, 0xF59E0B, 0xB45309, 0xFDE68A};
            case "Inferno" -> new int[]{0x0C0100, 0xFF4500, 0xB91C1C, 0xFFD54F};
            case "Ocean" -> new int[]{0x020B1A, 0x0EA5E9, 0x1E3A8A, 0x67E8F9};
            case "Toxic" -> new int[]{0x020A03, 0x22C55E, 0x166534, 0xD9F99D};
            case "Sakura" -> new int[]{0x1C0812, 0xF472B6, 0x9D174D, 0xFFE4F1};
            case "Frost" -> new int[]{0x06101C, 0x93C5FD, 0x2563EB, 0xF0F9FF};
            case "Royal" -> new int[]{0x0C0619, 0xA855F7, 0x5B21B6, 0xF5D0FE};
            case "Blood" -> new int[]{0x0A0000, 0xDC2626, 0x7F1D1D, 0xFCA5A5};
            case "Midnight" -> new int[]{0x02030B, 0x6366F1, 0x1E1B4B, 0xC7D2FE};
            case "Sunset" -> new int[]{0x1A0612, 0xFB923C, 0xDB2777, 0xFDE68A};
            case "Vaporwave" -> new int[]{0x0D0221, 0xFF71CE, 0x01CDFE, 0xFFFB96};
            case "Emerald" -> new int[]{0x02100A, 0x10B981, 0xCA8A04, 0xFEF08A};
            case "Mono" -> new int[]{0x0A0A0A, 0xE5E5E5, 0x525252, 0xFFFFFF};
            default -> null;
        };
        if (p == null) return false;
        System.arraycopy(p, 0, out, 0, 4);
        return true;
    }

    public static void fromAccent(Color accent, Color secondary, int[] out) {
        float[] hsb = Color.RGBtoHSB(accent.getRed(), accent.getGreen(), accent.getBlue(), null);
        out[0] = Color.HSBtoRGB(hsb[0], Math.min(1f, hsb[1] * 0.8f), 0.07f) & 0xFFFFFF;
        out[1] = accent.getRGB() & 0xFFFFFF;
        out[2] = secondary.getRGB() & 0xFFFFFF;
        out[3] = Color.HSBtoRGB(hsb[0], hsb[1] * 0.25f, 1f) & 0xFFFFFF;
    }

    public static int shiftHue(int rgb, float shift) {
        if (shift == 0) return rgb;
        float[] hsb = Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
        return Color.HSBtoRGB(hsb[0] + shift, hsb[1], hsb[2]) & 0xFFFFFF;
    }

    private static void unpack(int rgb, float[] out) {
        out[0] = ((rgb >> 16) & 0xFF) / 255f;
        out[1] = ((rgb >> 8) & 0xFF) / 255f;
        out[2] = (rgb & 0xFF) / 255f;
    }

    void ramp(float t, float[] o) {
        t = CapeNoise.clamp01(t);
        if (t < 0.4f) mix(bg, b, t / 0.4f, o);
        else if (t < 0.75f) mix(b, a, (t - 0.4f) / 0.35f, o);
        else mix(a, c, (t - 0.75f) / 0.25f, o);
    }

    void cycle(float t, float[] o) {
        t = CapeNoise.fract(t) * 3f;
        if (t < 1) mix(a, b, smoothT(t), o);
        else if (t < 2) mix(b, c, smoothT(t - 1), o);
        else mix(c, a, smoothT(t - 2), o);
    }

    private static float smoothT(float t) {
        return t * t * (3 - 2 * t);
    }

    static void mix(float[] x, float[] y, float t, float[] o) {
        o[0] = x[0] + (y[0] - x[0]) * t;
        o[1] = x[1] + (y[1] - x[1]) * t;
        o[2] = x[2] + (y[2] - x[2]) * t;
    }
}
