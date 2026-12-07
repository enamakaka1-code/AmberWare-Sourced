package amberware.modules.impl.render.healthalert;

import amberware.modules.impl.render.combatfx.Hud2D;
import amberware.util.render.Render2D;
import amberware.util.render.fx.FxColor;

public final class AlertPainter {
    private AlertPainter() {}

    public static void vignette(float w, float h, int c) {
        Render2D.gradientRect(0, 0, w, h, new int[]{c, 0, 0, 0}, 0f);
        Render2D.gradientRect(0, 0, w, h, new int[]{0, c, 0, 0}, 0f);
        Render2D.gradientRect(0, 0, w, h, new int[]{0, 0, c, 0}, 0f);
        Render2D.gradientRect(0, 0, w, h, new int[]{0, 0, 0, c}, 0f);
    }

    public static void frame(float w, float h, int c, float thickness) {
        float depth = thickness * 10.0f;
        Render2D.gradientRect(0, 0, w, depth, new int[]{c, c, 0, 0}, 0f);
        Render2D.gradientRect(0, h - depth, w, depth, new int[]{0, 0, c, c}, 0f);
        Render2D.gradientRect(0, 0, depth, h, new int[]{c, 0, 0, c}, 0f);
        Render2D.gradientRect(w - depth, 0, depth, h, new int[]{0, c, c, 0}, 0f);
        float inset = thickness * 2.0f;
        Render2D.outline(inset, inset, w - inset * 2.0f, h - inset * 2.0f, thickness, FxColor.multAlpha(c, 0.9f), 12.0f);
    }

    public static void heartbeat(float w, float h, boolean bottom, float widthFraction, float beats, float danger, int c) {
        float traceW = w * widthFraction;
        float x0 = (w - traceW) / 2.0f;
        float baseY = bottom ? h - 46.0f : 46.0f;
        float amp = 16.0f + 14.0f * danger;
        int steps = 64;
        float span = 2.5f;
        float px = x0, py = baseY - wave(beats - span) * amp;
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            float x = x0 + traceW * t;
            float y = baseY - wave(beats - span + span * t) * amp;
            float fade = t * t;
            segment(px, py, x, y, 4.5f, FxColor.multAlpha(c, 0.25f * fade));
            segment(px, py, x, y, 1.6f, FxColor.multAlpha(c, fade));
            px = x;
            py = y;
        }
        Render2D.rect(px - 2.5f, py - 2.5f, 5.0f, 5.0f, c, 2.5f);
        Render2D.softGlow(px - 4.0f, py - 4.0f, 8.0f, 8.0f, 4.0f, 8.0f, FxColor.multAlpha(c, 0.6f));
    }

    private static float wave(float beats) {
        float p = beats - (float) Math.floor(beats);
        if (p < 0.1f) return 0.12f * (float) Math.sin(p / 0.1f * Math.PI);
        if (p < 0.16f) return 0.0f;
        if (p < 0.19f) return -0.25f * ((p - 0.16f) / 0.03f);
        if (p < 0.23f) return -0.25f + 1.25f * ((p - 0.19f) / 0.04f);
        if (p < 0.28f) return 1.0f - 1.45f * ((p - 0.23f) / 0.05f);
        if (p < 0.32f) return -0.45f + 0.45f * ((p - 0.28f) / 0.04f);
        if (p < 0.5f) return 0.0f;
        if (p < 0.66f) return 0.22f * (float) Math.sin((p - 0.5f) / 0.16f * Math.PI);
        return 0.0f;
    }

    public static void heart(float cx, float cy, float scale, int c) {
        String[] rows = {
                ".XX...XX.",
                "XXXX.XXXX",
                "XXXXXXXXX",
                "XXXXXXXXX",
                ".XXXXXXX.",
                "..XXXXX..",
                "...XXX...",
                "....X...."
        };
        float x0 = cx - rows[0].length() * scale / 2.0f, y0 = cy - rows.length * scale / 2.0f;
        Render2D.softGlow(x0, y0, rows[0].length() * scale, rows.length * scale, scale * 2.0f, scale * 3.0f, FxColor.multAlpha(c, 0.45f));
        for (int y = 0; y < rows.length; y++) {
            String row = rows[y];
            int start = -1;
            for (int x = 0; x <= row.length(); x++) {
                boolean on = x < row.length() && row.charAt(x) == 'X';
                if (on && start < 0) start = x;
                if (!on && start >= 0) {
                    Render2D.rect(x0 + start * scale, y0 + y * scale, (x - start) * scale, scale, c);
                    start = -1;
                }
            }
        }
    }

    private static void segment(float x0, float y0, float x1, float y1, float thickness, int c) {
        Hud2D.line(x0, y0, x1, y1, thickness, c);
    }
}
