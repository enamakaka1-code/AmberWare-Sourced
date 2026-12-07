package amberware.screens.hud;

import amberware.modules.impl.render.Hud;
import amberware.util.ColorUtil;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;

public final class HudKit {
    public static final float HEADER = 17f;
    public static final float ROW = 11.5f;
    public static final float PAD = 6f;
    public static final float TITLE = 5.4f;
    public static final float TEXT = 6f;
    public static final float SMALL = 5.4f;

    private HudKit() {
    }

    public static Hud hud() {
        return Hud.getInstance();
    }

    public static int clamp(float v) {
        return Math.max(0, Math.min(255, (int) v));
    }

    public static int text(float a) {
        return hud().textColor(a);
    }

    public static int muted(float a) {
        return hud().labelColor(a);
    }

    public static int faint(float a) {
        return hud().faintColor(a);
    }

    public static int primary(float a) {
        return hud().getPrimaryColor(clamp(255 * a));
    }

    public static int secondary(float a) {
        return hud().getSecondaryColor(clamp(255 * a));
    }

    public static float ty(float centerY, float size) {
        return centerY - size * 0.48f;
    }

    public static void draw(String s, float x, float y, float size, int color) {
        Hud hud = hud();
        if (hud != null && hud.shadowedText()) {
            int sa = (color >>> 24) & 0xFF;
            Fonts.BOLD.draw(s, x + 0.5f, y + 0.5f, size, ColorUtil.rgba(0, 0, 0, (int) (sa * 0.6f)));
        }
        Fonts.BOLD.draw(s, x, y, size, color);
    }

    public static void drawRight(String s, float right, float y, float size, int color) {
        draw(s, right - Fonts.BOLD.getWidth(s, size), y, size, color);
    }

    public static float width(String s, float size) {
        return Fonts.BOLD.getWidth(s, size);
    }

    public static void panel(float x, float y, float w, float h, float a) {
        Hud hud = hud();
        hud.renderCard(x, y, w, h, a, hud.panelRadius(h));
    }

    public static float listHeight(float rows) {
        return HEADER + Math.max(0f, rows) * ROW + 4f;
    }

    public static void header(float x, float y, float w, String title, String right, float a) {
        float cy = y + HEADER / 2f + 0.5f;
        draw(title.toUpperCase(), x + PAD, ty(cy, TITLE), TITLE, hud().titleColor(a));
        if (right != null && !right.isEmpty()) drawRight(right, x + w - PAD, ty(cy, TITLE), TITLE, faint(a));
        if (hud().headerRule()) {
            Render2D.rect(x + PAD, y + HEADER - 1f, w - PAD * 2f, 0.5f, ColorUtil.rgba(255, 255, 255, clamp(14 * a)), 0f);
        }
    }

    public static float rowY(float panelY, float offset) {
        return panelY + HEADER + 1f + offset;
    }

    public static void progress(float x, float y, float w, float p, float a) {
        float pp = Math.max(0f, Math.min(1f, p));
        Render2D.rect(x, y, w, 1f, ColorUtil.rgba(255, 255, 255, clamp(16 * a)), 0f);
        if (pp > 0f) Render2D.rect(x, y, w * pp, 1f, primary(0.9f * a), 0f);
    }

    public static String ellipsize(String text, float size, float max) {
        if (Fonts.BOLD.getWidth(text, size) <= max) return text;
        String s = text;
        while (s.length() > 2 && Fonts.BOLD.getWidth(s + "..", size) > max) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "..";
    }
}
