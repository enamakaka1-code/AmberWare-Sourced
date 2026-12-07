package amberware.modules.impl.render.tooltips;

import amberware.modules.impl.render.Tooltips;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;

final class PreviewPainter {
    static final float TITLE = 5.2f;
    static final float LABEL = 5.4f;
    static final float TEXT = 5.8f;

    private PreviewPainter() {
    }

    static void card(float x, float y, float w, float h, float u, int tint, float tintAmount, int line) {
        ColorTheme theme = ColorTheme.getActive();
        float op = Tooltips.opacity();
        float r = Math.min(3.5f * u, Math.min(w, h) / 2f);
        int top = mix(theme.cardGlass.getRGB(), tint, tintAmount);
        int bottom = mix(theme.shellGlass.getRGB(), tint, tintAmount * 0.55f);

        Render2D.gradientRect(x, y, w, h, new int[]{argb(top, op), argb(top, op), argb(bottom, op), argb(bottom, op)}, r);
        Render2D.gradientRect(x, y, w, Math.min(h, 12f * u), new int[]{
                argb(0xFFFFFF, 0.06f), argb(0xFFFFFF, 0.06f), argb(0xFFFFFF, 0f), argb(0xFFFFFF, 0f)}, r, r, 0f, 0f);
        Render2D.outline(x, y, w, h, 0.5f, argb(mix(0xFFFFFF, tint, tintAmount), 0.14f), r);
        float inset = Math.max(r, u);
        Render2D.rect(x + inset, y, w - inset * 2f, u, argb(line, 0.95f), 0f);
    }

    static void segments(float x, float y, float w, float h, float u, int count, float fill, int color) {
        float gap = u;
        float seg = (w - gap * (count - 1)) / count;
        if (seg <= 0f) return;
        float r = Math.min(h / 2f, u);
        float filled = Math.max(0f, Math.min(1f, fill)) * count;
        for (int i = 0; i < count; i++) {
            float sx = x + i * (seg + gap);
            Render2D.rect(sx, y, seg, h, argb(0xFFFFFF, 0.08f), r);
            float part = Math.min(1f, filled - i);
            if (part > 0f) Render2D.rect(sx, y, seg * part, h, argb(color, 0.95f), Math.min(r, seg * part / 2f));
        }
    }

    static void text(String s, float x, float centerY, float size, int color) {
        Fonts.BOLD.draw(s, x, centerY - size * 0.48f, size, color);
    }

    static void textRight(String s, float right, float centerY, float size, int color) {
        text(s, right - width(s, size), centerY, size, color);
    }

    static float width(String s, float size) {
        return s.isEmpty() ? 0f : Fonts.BOLD.getWidth(s, size);
    }

    static String ellipsize(String s, float size, float max) {
        if (width(s, size) <= max) return s;
        String out = s;
        while (out.length() > 2 && width(out + "..", size) > max) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "..";
    }

    static int primary() {
        return ColorTheme.getActive().primaryText.getRGB();
    }

    static int muted() {
        return ColorTheme.getActive().secondaryText.getRGB();
    }

    static int faint() {
        return ColorTheme.getActive().disabledText.getRGB();
    }

    static int accent() {
        return ColorTheme.getActive().accent.getRGB() & 0xFFFFFF;
    }

    static int vivid(int rgb) {
        float lum = (0.299f * ((rgb >> 16) & 0xFF) + 0.587f * ((rgb >> 8) & 0xFF) + 0.114f * (rgb & 0xFF)) / 255f;
        return lum < 0.4f ? mix(rgb, 0xFFFFFF, 0.6f - lum) : rgb & 0xFFFFFF;
    }

    static int argb(int rgb, float a) {
        return (Math.max(0, Math.min(255, Math.round(a * 255f))) << 24) | (rgb & 0xFFFFFF);
    }

    static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }
}
