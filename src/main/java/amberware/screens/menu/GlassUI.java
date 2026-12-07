package amberware.screens.menu;

import amberware.util.render.Render2D;
import amberware.util.render.font.Font;
import amberware.util.render.font.Fonts;
import net.minecraft.util.math.MathHelper;

public final class GlassUI {
    public static final float RADIUS = 10f;
    public static final float BUTTON_RADIUS = 7f;

    public static final int ACCENT = 0x9B6BFF;
    public static final int ACCENT_HI = 0xB892FF;
    public static final int DANGER = 0xFF6F7D;
    public static final int TEXT = 0xF2EFFA;
    public static final int TEXT_DIM = 0xB9B3CC;
    public static final int TEXT_FAINT = 0x7D7792;
    private static final int TINT = 0x120D1E;

    public static final Font TITLE = Fonts.BOLD;
    public static final Font BODY = Fonts.INTER;
    public static final Font ICONS = Fonts.MAINMENUSCREEN;

    public enum Kind { NORMAL, PRIMARY, DANGER, GHOST }

    private GlassUI() {
    }

    public static int argb(int rgb, float alpha) {
        return (MathHelper.clamp(Math.round(alpha * 255f), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    public static int mix(int a, int b, float t) {
        return MenuStyle.lerpColor(a, b, t);
    }

    public static float approach(float current, float target, float dt, float speed) {
        return MathHelper.lerp(1f - (float) Math.exp(-dt * speed), current, target);
    }

    public static float easeOut(float t) {
        t = MathHelper.clamp(t, 0f, 1f);
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    public static void vgrad(float x, float y, float w, float h, int top, int bottom, float radius) {
        Render2D.gradientRect(x, y, w, h, new int[]{top, top, bottom, bottom}, radius);
    }

    public static void hgrad(float x, float y, float w, float h, int left, int right, float radius) {
        Render2D.gradientRect(x, y, w, h, new int[]{left, right, right, left}, radius);
    }

    public static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    public static void panel(float x, float y, float w, float h, float alpha) {
        panel(x, y, w, h, RADIUS, alpha);
    }

    public static void panel(float x, float y, float w, float h, float radius, float alpha) {
        if (alpha <= 0.01f) return;
        Render2D.softGlow(x, y + 8f, w, h, radius, 22f, argb(0x000000, 0.42f * alpha));
        Render2D.blur(x, y, w, h, 16f, radius, argb(TINT, 0.62f * alpha));
        vgrad(x, y, w, h * 0.5f, argb(0xFFFFFF, 0.045f * alpha), argb(0xFFFFFF, 0f), radius);
        Render2D.outline(x, y, w, h, 0.6f, argb(0xFFFFFF, 0.10f * alpha), radius);
    }

    public static void divider(float x, float y, float w, float alpha) {
        Render2D.rect(x, y, w, 0.5f, argb(0xFFFFFF, 0.07f * alpha), 0f);
    }

    public static void button(float x, float y, float w, float h, String label, String icon, float hover, Kind kind,
                              boolean centered, float alpha) {
        if (alpha <= 0.01f) return;
        float r = Math.min(BUTTON_RADIUS, h / 2f);
        int textColor;
        switch (kind) {
            case PRIMARY -> {
                Render2D.softGlow(x, y, w, h, r, 10f, argb(ACCENT, (0.18f + 0.30f * hover) * alpha));
                vgrad(x, y, w, h, argb(mix(ACCENT, ACCENT_HI, hover), alpha),
                        argb(mix(0x7E4CF2, ACCENT, hover), alpha), r);
                textColor = argb(0xFFFFFF, alpha);
            }
            case DANGER -> {
                Render2D.rect(x, y, w, h, argb(DANGER, (0.06f + 0.16f * hover) * alpha), r);
                Render2D.outline(x, y, w, h, 0.6f, argb(DANGER, (0.18f + 0.35f * hover) * alpha), r);
                textColor = argb(mix(0xE8B4BB, 0xFFFFFF, hover), alpha);
            }
            case GHOST -> {
                if (hover > 0.01f) Render2D.rect(x, y, w, h, argb(0xFFFFFF, 0.06f * hover * alpha), r);
                textColor = argb(mix(TEXT_DIM, TEXT, hover), alpha);
            }
            default -> {
                Render2D.rect(x, y, w, h, argb(0xFFFFFF, (0.045f + 0.06f * hover) * alpha), r);
                Render2D.outline(x, y, w, h, 0.6f, argb(mix(0xFFFFFF, ACCENT_HI, hover), (0.08f + 0.22f * hover) * alpha), r);
                textColor = argb(mix(TEXT_DIM, TEXT, hover), alpha);
            }
        }

        float size = Math.max(6.2f, h * 0.30f);
        float textY = y + h / 2f - TITLE.getHeight(size) / 2f;
        float iconSize = h * 0.42f;
        if (centered) {
            float tw = TITLE.getWidth(label, size);
            float iw = icon != null ? iconSize + 6f : 0f;
            float start = x + w / 2f - (tw + iw) / 2f;
            if (icon != null) ICONS.drawIconCentered(icon, start + iconSize / 2f, y + h / 2f, iconSize, textColor);
            TITLE.draw(label, start + iw, textY, size, textColor);
        } else {
            float pad = h * 0.42f;
            float cursor = x + pad + hover * 2f;
            if (icon != null) {
                ICONS.drawIconCentered(icon, cursor + iconSize / 2f, y + h / 2f, iconSize, textColor);
                cursor += iconSize + h * 0.32f;
            }
            TITLE.draw(label, cursor, textY, size, textColor);
            float chevron = BODY.getWidth("›", size * 1.3f);
            BODY.draw("›", x + w - pad - chevron + hover * 2f, y + h / 2f - BODY.getHeight(size * 1.3f) / 2f,
                    size * 1.3f, argb(kind == Kind.PRIMARY ? 0xFFFFFF : ACCENT_HI, (0.25f + 0.75f * hover) * alpha));
        }
    }

    public static void avatar(float x, float y, float size, String name, float alpha) {
        String letter = name == null || name.isBlank() ? "?" : name.substring(0, 1).toUpperCase();
        vgrad(x, y, size, size, argb(ACCENT_HI, alpha), argb(0x6A3BD6, alpha), size / 2f);
        float ls = size * 0.5f;
        TITLE.drawCentered(letter, x + size / 2f, y + size / 2f - TITLE.getHeight(ls) / 2f, ls, argb(0xFFFFFF, alpha));
    }

    public static void progress(float x, float y, float w, float h, float progress, float time, float alpha) {
        Render2D.rect(x, y, w, h, argb(0xFFFFFF, 0.08f * alpha), h / 2f);
        if (progress >= 0f) {
            float fill = Math.max(h, w * MathHelper.clamp(progress, 0f, 1f));
            hgrad(x, y, fill, h, argb(0x7E4CF2, alpha), argb(ACCENT_HI, alpha), h / 2f);
            Render2D.softGlow(x + fill - 6f, y, 6f, h, h / 2f, 6f, argb(ACCENT_HI, 0.5f * alpha));
        } else {
            float seg = w * 0.28f;
            float t = (time * 0.7f) % 1f;
            float sx = x - seg + (w + seg) * t;
            float a = Math.max(x, sx), b = Math.min(x + w, sx + seg);
            if (b > a) Render2D.rect(a, y, b - a, h, argb(ACCENT_HI, alpha), h / 2f);
        }
    }

    public static float logo(float cx, float y, float width, float alpha) {
        float h = width * (MenuStyle.LOGO_H / MenuStyle.LOGO_W);
        MenuStyle.drawLogo(cx - width / 2f, y, width, alpha);
        return h;
    }
}
