package amberware.modules.impl.render.crosshair;

import amberware.util.render.Render2D;
import amberware.util.render.fx.FxColor;
import net.minecraft.util.math.MathHelper;

public final class CrosshairPainter {
    private final float cx, cy;
    private final float cos, sin;
    private final boolean outline;
    private final float alpha;

    public CrosshairPainter(float cx, float cy, float rotationDeg, boolean outline, float alpha) {
        this.cx = cx;
        this.cy = cy;
        float r = (float) Math.toRadians(rotationDeg);
        this.cos = MathHelper.cos(r);
        this.sin = MathHelper.sin(r);
        this.outline = outline;
        this.alpha = alpha;
    }

    private int dark() {
        return FxColor.getColor(0, 0.8f * alpha);
    }

    public void bar(float x, float y, float w, float h, int fill) {
        if (outline) Render2D.rect(cx + x - 0.5f, cy + y - 0.5f, w + 1f, h + 1f, dark());
        Render2D.rect(cx + x, cy + y, w, h, fill);
    }

    public void dot(float size, int fill) {
        float half = size / 2f;
        if (outline) Render2D.rect(cx - half - 0.5f, cy - half - 0.5f, size + 1f, size + 1f, dark(), half + 0.5f);
        Render2D.rect(cx - half, cy - half, size, size, fill, half);
    }

    public void line(float x0, float y0, float x1, float y1, float thickness, int fill) {
        float ax = cx + x0 * cos - y0 * sin, ay = cy + x0 * sin + y0 * cos;
        float bx = cx + x1 * cos - y1 * sin, by = cy + x1 * sin + y1 * cos;
        float len = (float) Math.hypot(bx - ax, by - ay);
        int steps = Math.max(1, (int) Math.ceil(len / 0.5f));
        float t = thickness;
        if (outline) stamp(ax, ay, bx, by, steps, t + 1f, dark());
        stamp(ax, ay, bx, by, steps, t, fill);
    }

    private static void stamp(float ax, float ay, float bx, float by, int steps, float size, int color) {
        for (int i = 0; i <= steps; i++) {
            float f = i / (float) steps;
            float x = ax + (bx - ax) * f, y = ay + (by - ay) * f;
            Render2D.rect(x - size / 2f, y - size / 2f, size, size, color);
        }
    }

    public void ring(float radius, float thickness, float degrees, float rotation, int fill) {
        if (outline) Render2D.arc(cx - radius - 0.5f, cy - radius - 0.5f, radius * 2f + 1f, thickness + 1f, degrees, rotation, dark());
        Render2D.arc(cx - radius, cy - radius, radius * 2f, thickness, degrees, rotation, fill);
    }

    public void glow(float size, int color) {
        Render2D.softGlow(cx - size / 2f, cy - size / 2f, size, size, size / 2f, size * 0.6f, color);
    }
}
