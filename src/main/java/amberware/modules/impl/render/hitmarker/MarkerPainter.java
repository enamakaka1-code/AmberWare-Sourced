package amberware.modules.impl.render.hitmarker;

import amberware.modules.impl.render.combatfx.Hud2D;
import amberware.util.render.Render2D;
import amberware.util.render.fx.FxColor;

public final class MarkerPainter {
    private MarkerPainter() {}

    public static void cross(float cx, float cy, float gap, float length, float thickness, float rotation, int c) {
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(45.0 + i * 90.0 + rotation);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            Hud2D.line(cx + dx * gap, cy + dy * gap, cx + dx * (gap + length), cy + dy * (gap + length), thickness, c);
        }
    }

    public static void brackets(float cx, float cy, float gap, float length, float thickness, int c) {
        for (int i = 0; i < 4; i++) {
            float sx = i == 0 || i == 3 ? -1.0f : 1.0f;
            float sy = i < 2 ? -1.0f : 1.0f;
            float x = cx + sx * gap, y = cy + sy * gap;
            Render2D.rect(Math.min(x, x - sx * length), y - thickness / 2.0f, length, thickness, c);
            Render2D.rect(x - thickness / 2.0f, Math.min(y, y - sy * length), thickness, length, c);
        }
    }

    public static void ring(float cx, float cy, float radius, float thickness, int c) {
        float size = radius * 2.0f;
        Render2D.arc(cx - radius, cy - radius, size, thickness, 360.0f, 0.0f, c);
    }

    public static void pixel(float cx, float cy, float px, float gapPixels, int c, int outline) {
        int arm = 3;
        for (int pass = 0; pass < 2; pass++) {
            float grow = pass == 0 ? 1.0f : 0.0f;
            int colour = pass == 0 ? outline : c;
            if (FxColor.alpha(colour) == 0) continue;
            for (int k = 0; k < arm; k++) {
                float d = (gapPixels + k) * px;
                for (int q = 0; q < 4; q++) {
                    float sx = q == 0 || q == 3 ? -1.0f : 1.0f;
                    float sy = q < 2 ? -1.0f : 1.0f;
                    float x = cx + sx * d - px / 2.0f, y = cy + sy * d - px / 2.0f;
                    Render2D.rect(x - grow, y - grow, px + grow * 2.0f, px + grow * 2.0f, colour);
                }
            }
        }
    }
}
