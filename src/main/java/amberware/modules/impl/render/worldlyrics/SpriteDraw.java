package amberware.modules.impl.render.worldlyrics;

import amberware.util.render.Render2D;

final class SpriteDraw {
    private SpriteDraw() {}

    static int argb(int rgb, float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    static float scale(WordSprites.Sprite s, float size) {
        return size / s.fontPx();
    }

    static void glow(WordSprites.Sprite s, float left, float centreY, float size, float spread, int colour, float alpha) {
        if (alpha <= 0.004f) return;
        float k = scale(s, size);
        float w = s.width() * k, h = s.height() * k;
        float cx = left - s.pad() * k + w / 2f;
        float gw = w * spread, gh = h * spread;
        float a = alpha;
        while (a > 0.004f) {
            float pass = Math.min(1f, a);
            Render2D.texture(s.glow(), cx - gw / 2f, centreY - gh / 2f, gw, gh, 0f, 0f, 1f, 1f, argb(colour, pass));
            a -= pass;
        }
    }

    static void text(WordSprites.Sprite s, float left, float centreY, float size, int colour, float alpha) {
        if (alpha <= 0.004f) return;
        float k = scale(s, size);
        Render2D.texture(s.text(), left - s.pad() * k, centreY - s.height() * k / 2f, s.width() * k, s.height() * k,
                0f, 0f, 1f, 1f, argb(colour, alpha));
    }

    static void textPart(WordSprites.Sprite s, float left, float centreY, float size, float fraction, int colour, float alpha) {
        if (alpha <= 0.004f || fraction <= 0f) return;
        if (fraction >= 1f) {
            text(s, left, centreY, size, colour, alpha);
            return;
        }
        float k = scale(s, size);
        float cut = s.pad() + s.textWidth() * fraction;
        float u = cut / s.width();
        float x = left - s.pad() * k, y = centreY - s.height() * k / 2f, h = s.height() * k;
        Render2D.texture(s.text(), x, y, cut * k, h, 0f, 0f, u, 1f, argb(colour, alpha));
    }

    static void letters(WordSprites.Sprite s, float left, float centreY, float size, int colour,
                        float[] alpha, float[] lift, float[] grow) {
        float k = scale(s, size);
        float x0 = left - s.pad() * k, h = s.height() * k, y0 = centreY - h / 2f;
        int n = s.letterStart().length;
        for (int i = 0; i < n && i < alpha.length; i++) {
            if (alpha[i] <= 0.004f) continue;
            float a = s.letterStart()[i], b = s.letterEnd()[i];
            float qx = x0 + a * k, qw = (b - a) * k;
            float g = grow == null ? 1f : grow[i];
            float dx = qw * (g - 1f) / 2f, dy = h * (g - 1f) / 2f;
            float up = lift == null ? 0f : lift[i];
            Render2D.texture(s.text(), qx - dx, y0 - dy - up, qw * g, h * g, a / s.width(), 0f, b / s.width(), 1f,
                    argb(colour, alpha[i]));
        }
    }
}
