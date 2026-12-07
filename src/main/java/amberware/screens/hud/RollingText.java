package amberware.screens.hud;

import amberware.util.ColorUtil;
import amberware.util.render.font.Fonts;

public final class RollingText {
    private static final long DURATION = 160L;
    private static final float TRAVEL = 3.5f;

    private String current = "";
    private String previous = "";
    private long changedAt;

    public void draw(String text, float x, float y, float size, int color) {
        long now = System.currentTimeMillis();
        if (!text.equals(current)) {
            previous = current;
            current = text;
            changedAt = now;
        }
        float t = Math.min(1f, (now - changedAt) / (float) DURATION);
        if (previous.isEmpty() || t >= 1f) {
            HudKit.draw(text, x, y, size, color);
            return;
        }

        float eased = 1f - (float) Math.pow(1f - t, 3);
        int len = Math.max(text.length(), previous.length());
        String now1 = pad(text, len);
        String old1 = pad(previous, len);
        float cx = x;
        for (int i = 0; i < len; i++) {
            char n = now1.charAt(i);
            char o = old1.charAt(i);
            if (n == ' ' && o == ' ') continue;
            if (n == o) {
                HudKit.draw(String.valueOf(n), cx, y, size, color);
            } else {
                if (o != ' ') {
                    HudKit.draw(String.valueOf(o), cx, y + eased * TRAVEL, size, ColorUtil.applyAlpha(color, 1f - eased));
                }
                if (n != ' ') {
                    HudKit.draw(String.valueOf(n), cx, y - (1f - eased) * TRAVEL, size, ColorUtil.applyAlpha(color, eased));
                }
            }
            if (n != ' ') cx += Fonts.BOLD.getWidth(String.valueOf(n), size);
        }
    }

    private static String pad(String s, int len) {
        if (s.length() >= len) return s;
        return " ".repeat(len - s.length()) + s;
    }
}
