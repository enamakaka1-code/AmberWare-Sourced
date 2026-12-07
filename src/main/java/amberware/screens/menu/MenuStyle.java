package amberware.screens.menu;

import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;

public final class MenuStyle {
    public static final Identifier LOGO = Identifier.of("amberware", "textures/menu/long_logo.png");
    public static final float LOGO_W = 1663f;
    public static final float LOGO_H = 936f;

    public static final float GUI_SCALE = 2.0f;

    public static final float TRACKING = 1.5f;
    public static final float ROW_H = 44f;
    public static final float LIST_X = 66f;

    public static final int TEXT_DIM = 0xC3C6D4;
    public static final int TEXT_FAINT = 0x7E8396;
    public static final int TEXT_SUB = 0xA2A8BC;
    public static final int TEXT_BRIGHT = 0xFFFFFF;
    public static final int ACCENT = 0x9B6BFF;
    public static final int ACCENT_SOFT = 0xD8BFFF;
    public static final int DANGER = 0xFF7A86;
    public static final int RULE = 0x332C48;

    private MenuStyle() {
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (MathHelper.clamp(alpha, 0, 255) << 24);
    }

    public static int lerpColor(int a, int b, float t) {
        float f = MathHelper.clamp(t, 0f, 1f);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(ar + (br - ar) * f) << 16)
                | (Math.round(ag + (bg - ag) * f) << 8)
                | Math.round(ab + (bb - ab) * f);
    }

    public static void drawTracked(String text, float x, float y, float size, int color, float tracking) {
        float cursor = x;
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            Fonts.BOLD.draw(ch, cursor, y, size, color);
            cursor += Fonts.BOLD.getWidth(ch, size) + tracking;
        }
    }

    public static float trackedWidth(String text, float size, float tracking) {
        float w = 0f;
        for (int i = 0; i < text.length(); i++) {
            w += Fonts.BOLD.getWidth(String.valueOf(text.charAt(i)), size) + tracking;
        }
        return Math.max(0f, w - tracking);
    }

    public static void drawLogo(float x, float y, float width, float alpha) {
        float h = width * (LOGO_H / LOGO_W);
        Render2D.texture(LOGO, x, y, width, h, withAlpha(0xFFFFFF, (int) (alpha * 255)));
    }

    public static void drawTitle(String title, String note, float x, float y, float alpha) {
        drawTracked(title, x, y, 13f, withAlpha(TEXT_BRIGHT, (int) (alpha * 255)), TRACKING);
        if (note != null && !note.isEmpty()) {
            float w = trackedWidth(title, 13f, TRACKING);
            Fonts.REGULAR.draw(note, x + w + 12f, y + 5f, 6.4f, withAlpha(TEXT_FAINT, (int) (alpha * 220)));
        }
    }

    public static void drawIndicator(float x, float centreY, float alpha) {
        if (alpha <= 0.01f) return;
        float h = 18f;
        Render2D.rect(x, centreY - h / 2f, 2.2f, h, withAlpha(ACCENT, (int) (alpha * 255)), 1.1f);
        Render2D.rect(x, centreY - h / 2f, 2.2f, h, withAlpha(ACCENT_SOFT, (int) (alpha * 90)), 1.1f);
    }

    public static void drawRule(float x, float y, float width, float alpha) {
        Render2D.rect(x, y, width, 0.8f, withAlpha(RULE, (int) (alpha * 170)), 0.4f);
    }

    public static float drawAction(String label, float x, float y, float hover, boolean danger, float alpha) {
        float size = 8.6f;
        int base = danger ? lerpColor(0x9A8090, DANGER, hover) : lerpColor(TEXT_DIM, TEXT_BRIGHT, hover);
        drawTracked(label, x, y, size, withAlpha(base, (int) (alpha * 255)), TRACKING);
        float w = trackedWidth(label, size, TRACKING);
        if (hover > 0.01f) {
            Render2D.rect(x, y + 11f, w * hover, 0.8f,
                    withAlpha(danger ? DANGER : ACCENT, (int) (alpha * hover * 200)), 0.4f);
        }
        return w;
    }

    public static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
