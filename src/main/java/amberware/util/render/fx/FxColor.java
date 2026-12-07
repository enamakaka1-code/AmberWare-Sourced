package amberware.util.render.fx;

import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.ColorUtil;

import java.awt.Color;

public final class FxColor {
    private FxColor() {}

    public static int red(int c) {
        return c >> 16 & 0xFF;
    }

    public static int green(int c) {
        return c >> 8 & 0xFF;
    }

    public static int blue(int c) {
        return c & 0xFF;
    }

    public static int alpha(int c) {
        return c >>> 24;
    }

    public static int getColor(int r, int g, int b, int a) {
        return (clamp(a) << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    public static int getColor(int r, int g, int b) {
        return getColor(r, g, b, 255);
    }

    public static int getColor(int r, int g, int b, float alpha) {
        return getColor(r, g, b, Math.round(alpha * 255f));
    }

    public static int getColor(float r, float g, float b, float a) {
        return getColor(Math.round(r * 255f), Math.round(g * 255f), Math.round(b * 255f), Math.round(a * 255f));
    }

    public static int getColor(int brightness) {
        return getColor(brightness, brightness, brightness, 255);
    }

    public static int getColor(int brightness, int alpha) {
        return getColor(brightness, brightness, brightness, alpha);
    }

    public static int getColor(int brightness, float alpha) {
        return getColor(brightness, brightness, brightness, Math.round(alpha * 255f));
    }

    public static float[] rgba(int c) {
        return new float[]{red(c) / 255f, green(c) / 255f, blue(c) / 255f, alpha(c) / 255f};
    }

    public static int replAlpha(int c, int alpha) {
        return getColor(red(c), green(c), blue(c), alpha);
    }

    public static int replAlpha(int c, float alpha) {
        return replAlpha(c, Math.round(alpha * 255f));
    }

    public static int swapAlpha(int c, float alpha) {
        return replAlpha(c, (int) alpha);
    }

    public static int multAlpha(int c, float factor) {
        return replAlpha(c, Math.round(alpha(c) * factor));
    }

    public static int multDark(int c, float factor) {
        return getColor(Math.round(red(c) * factor), Math.round(green(c) * factor), Math.round(blue(c) * factor), alpha(c));
    }

    public static int multBright(int c, float factor) {
        return getColor(Math.min(255, Math.round(red(c) / factor)), Math.min(255, Math.round(green(c) / factor)),
                Math.min(255, Math.round(blue(c) / factor)), alpha(c));
    }

    public static int overCol(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return getColor(Math.round(red(a) + (red(b) - red(a)) * t), Math.round(green(a) + (green(b) - green(a)) * t),
                Math.round(blue(a) + (blue(b) - blue(a)) * t), Math.round(alpha(a) + (alpha(b) - alpha(a)) * t));
    }

    public static int overCol(int a, int b) {
        return overCol(a, b, 0.5f);
    }

    public static int interpolateColor(int a, int b, float t) {
        return overCol(a, b, t);
    }

    public static int fade(int speed, int index, int first, int second) {
        int angle = (int) ((System.currentTimeMillis() / Math.max(1, speed) + index) % 360L);
        angle = angle >= 180 ? 360 - angle : angle;
        return overCol(first, second, angle / 180f);
    }

    public static int theme() {
        return 0xFF000000 | ColorTheme.getActive().accent.getRGB();
    }

    public static int theme2() {
        return 0xFF000000 | ColorTheme.getActive().secondaryAccent.getRGB();
    }

    public static int themeFade(int index) {
        return fade(10, index, theme(), theme2());
    }

    public static int getClientColor(int index) {
        return themeFade(index);
    }

    public static int client() {
        return theme();
    }

    public static int rainbow(int index, float saturation, float brightness) {
        return ColorUtil.astolfo(3000, index, saturation, brightness, 1f) | 0xFF000000;
    }

    public static int hsb(float h, float s, float b) {
        return 0xFF000000 | Color.HSBtoRGB(h, s, b);
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }
}
