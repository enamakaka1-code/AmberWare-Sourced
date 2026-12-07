package amberware.screens.clickgui.window;

import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;

import java.awt.Color;

import static amberware.screens.clickgui.window.ColorTheme.argb;

public final class ColorPicker {
    public static final int NONE = -1, SV = 0, HUE = 1, ALPHA = 2;

    private static final float SV_H = 58f;
    private static final float BAR_H = 8f;
    private static final float GAP = 6f;
    private static final float PREVIEW_W = 54f;
    private static final float SWATCH = 11f;
    private static final float SWATCH_GAP = 4f;
    private static final float GRAB = 3f;

    private ColorPicker() {}

    public static float height(boolean withAlpha, int presetCount) {
        float h = SV_H + GAP + BAR_H;
        if (withAlpha) h += GAP + BAR_H;
        if (presetCount > 0) h += GAP + SWATCH;
        return h;
    }

    private static float svWidth(float w) {
        return w - PREVIEW_W - GAP;
    }

    private static float hueY(float y) {
        return y + SV_H + GAP;
    }

    private static float alphaY(float y) {
        return hueY(y) + BAR_H + GAP;
    }

    private static float presetsY(float y, boolean withAlpha) {
        return (withAlpha ? alphaY(y) : hueY(y)) + BAR_H + GAP;
    }

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static float clamp01(double v) {
        return (float) Math.max(0d, Math.min(1d, v));
    }

    public static void render(float x, float y, float w, float[] hsba, boolean withAlpha, int[] presets,
                       float fade, ColorTheme th, double mx, double my) {
        float hue = hsba[0], sat = hsba[1], bri = hsba[2];
        int rgb = Color.HSBtoRGB(hue, sat, bri) & 0xFFFFFF;
        int fadeA = Math.round(fade * 255f) << 24;

        float svW = svWidth(w);
        int[] grid = {
                fadeA | 0xFFFFFF,
                fadeA | (Color.HSBtoRGB(hue, 0.5f, 1f) & 0xFFFFFF),
                fadeA | (Color.HSBtoRGB(hue, 1f, 1f) & 0xFFFFFF),
                fadeA | 0x808080,
                fadeA | (Color.HSBtoRGB(hue, 0.5f, 0.5f) & 0xFFFFFF),
                fadeA | (Color.HSBtoRGB(hue, 1f, 0.5f) & 0xFFFFFF),
                fadeA, fadeA, fadeA,
        };
        Render2D.gradientRect9(x, y, svW, SV_H, grid, 5f);
        Render2D.outline(x, y, svW, SV_H, 0.5f, argb(th.border, 0.8f * fade), 5f);
        drawKnob(x + sat * svW, y + (1f - bri) * SV_H, 4.5f, fadeA | rgb, fade);

        float px = x + svW + GAP;
        Render2D.rect(px, y, PREVIEW_W, 32f, argb(th.controlGlass, fade), 5f);
        Render2D.rect(px + 1.5f, y + 1.5f, PREVIEW_W - 3f, 29f, fadeA | rgb, 4f);
        Render2D.outline(px, y, PREVIEW_W, 32f, 0.5f, argb(th.border, 0.8f * fade), 5f);
        Fonts.BOLD.drawCentered(hex(rgb), px + PREVIEW_W / 2f, y + 36f, 5.4f, argb(th.primaryText, fade));
        String triplet = ((rgb >> 16) & 0xFF) + " " + ((rgb >> 8) & 0xFF) + " " + (rgb & 0xFF);
        Fonts.REGULAR.drawCentered(triplet, px + PREVIEW_W / 2f, y + 45.5f, 4.8f, argb(th.disabledText, fade));

        float hy = hueY(y);
        drawHueBar(x, hy, w, fadeA);
        Render2D.outline(x, hy, w, BAR_H, 0.5f, argb(th.border, 0.6f * fade), BAR_H / 2f);
        drawBarKnob(x + hue * w, hy, fadeA | (Color.HSBtoRGB(hue, 1f, 1f) & 0xFFFFFF), fade);

        if (withAlpha) {
            float ay = alphaY(y);
            Render2D.rect(x, ay, w, BAR_H, argb(th.controlGlass, fade), BAR_H / 2f);
            Render2D.gradientRect(x, ay, w, BAR_H, new int[]{rgb, fadeA | rgb, fadeA | rgb, rgb}, BAR_H / 2f);
            Render2D.outline(x, ay, w, BAR_H, 0.5f, argb(th.border, 0.6f * fade), BAR_H / 2f);
            drawBarKnob(x + hsba[3] * w, ay, fadeA | rgb, fade);
        }

        if (presets != null && presets.length > 0) {
            float py = presetsY(y, withAlpha);
            for (int i = 0; i < presets.length; i++) {
                float sx = x + i * (SWATCH + SWATCH_GAP);
                if (sx + SWATCH > x + w) break;
                boolean hover = inside(mx, my, sx, py, SWATCH, SWATCH);
                boolean current = (presets[i] & 0xFFFFFF) == rgb;
                Render2D.rect(sx, py, SWATCH, SWATCH, fadeA | (presets[i] & 0xFFFFFF), 3f);
                Render2D.outline(sx, py, SWATCH, SWATCH, current ? 1f : 0.5f,
                        argb(current ? th.primaryText : (hover ? th.secondaryText : th.border),
                                (current || hover ? 0.95f : 0.6f) * fade), 3f);
            }
        }
    }

    public static String hex(int rgb) {
        return String.format("#%06X", rgb & 0xFFFFFF);
    }

    private static void drawHueBar(float x, float y, float w, int fadeA) {
        int segments = 6;
        float segW = w / segments;
        float r = BAR_H / 2f;
        for (int i = 0; i < segments; i++) {
            int c0 = fadeA | (Color.HSBtoRGB(i / (float) segments, 1f, 1f) & 0xFFFFFF);
            int c1 = fadeA | (Color.HSBtoRGB((i + 1) / (float) segments, 1f, 1f) & 0xFFFFFF);
            float r0 = i == 0 ? r : 0f, r1 = i == segments - 1 ? r : 0f;
            Render2D.gradientRect(x + i * segW, y, segW + 0.25f, BAR_H, new int[]{c0, c1, c1, c0}, r0, r1, r1, r0);
        }
    }

    private static void drawKnob(float cx, float cy, float r, int color, float fade) {
        Render2D.rect(cx - r - 0.75f, cy - r - 0.75f, (r + 0.75f) * 2f, (r + 0.75f) * 2f,
                argb(Color.BLACK, 0.35f * fade), r + 0.75f);
        Render2D.rect(cx - r, cy - r, r * 2f, r * 2f, argb(Color.WHITE, fade), r);
        float ir = r - 1.6f;
        Render2D.rect(cx - ir, cy - ir, ir * 2f, ir * 2f, color, ir);
    }

    private static void drawBarKnob(float cx, float y, int color, float fade) {
        float w = 5.5f, h = BAR_H + 4f;
        float top = y - 2f;
        Render2D.rect(cx - w / 2f - 0.75f, top - 0.75f, w + 1.5f, h + 1.5f, argb(Color.BLACK, 0.35f * fade), (w + 1.5f) / 2f);
        Render2D.rect(cx - w / 2f, top, w, h, argb(Color.WHITE, fade), w / 2f);
        Render2D.rect(cx - w / 2f + 1.4f, top + 1.4f, w - 2.8f, h - 2.8f, color, (w - 2.8f) / 2f);
    }

    public static int part(float x, float y, float w, boolean withAlpha, double mx, double my) {
        if (inside(mx, my, x, y, svWidth(w), SV_H)) return SV;
        if (inside(mx, my, x, hueY(y) - GRAB, w, BAR_H + GRAB * 2f)) return HUE;
        if (withAlpha && inside(mx, my, x, alphaY(y) - GRAB, w, BAR_H + GRAB * 2f)) return ALPHA;
        return NONE;
    }

    public static int presetIndex(float x, float y, float w, boolean withAlpha, int count, double mx, double my) {
        float py = presetsY(y, withAlpha);
        for (int i = 0; i < count; i++) {
            float sx = x + i * (SWATCH + SWATCH_GAP);
            if (sx + SWATCH > x + w) break;
            if (inside(mx, my, sx, py, SWATCH, SWATCH)) return i;
        }
        return -1;
    }

    public static void drag(float x, float y, float w, int part, double mx, double my, float[] hsba) {
        switch (part) {
            case SV -> {
                hsba[1] = clamp01((mx - x) / svWidth(w));
                hsba[2] = 1f - clamp01((my - y) / SV_H);
            }
            case HUE -> hsba[0] = clamp01((mx - x) / w);
            case ALPHA -> hsba[3] = clamp01((mx - x) / w);
            default -> {}
        }
    }
}
