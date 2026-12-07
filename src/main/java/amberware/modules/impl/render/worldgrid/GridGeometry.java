package amberware.modules.impl.render.worldgrid;

import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.View;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

public final class GridGeometry {
    private final View view;
    private final Matrix4f mat;
    private final GridPulse pulse;
    private final int color;

    public GridGeometry(View view, Matrix4f mat, GridPulse pulse, int color) {
        this.view = view;
        this.mat = mat;
        this.pulse = pulse;
        this.color = color;
    }

    public void lattice(VertexConsumer b, int ox, int oy, int oz, int cell, int range, int vRange, float alpha, int steps) {
        if (alpha < 1f) return;
        int xMin = ox - range * cell, xMax = ox + range * cell, zMin = oz - range * cell, zMax = oz + range * cell;
        int yMin = oy - (vRange - 1) * cell, yMax = oy + vRange * cell;
        for (int x = xMin; x <= xMax; x += cell) {
            for (int z = zMin; z <= zMax; z += cell) segmented(b, x, yMin, z, x, yMax, z, alpha, cell, steps);
        }
        for (int y = yMin; y <= yMax; y += cell) {
            for (int z = zMin; z <= zMax; z += cell) segmented(b, xMin, y, z, xMax, y, z, alpha, cell, steps);
            for (int x = xMin; x <= xMax; x += cell) segmented(b, x, y, zMin, x, y, zMax, alpha, cell, steps);
        }
    }

    public void points(VertexConsumer b, int ox, int oy, int oz, int cell, int range, int vRange, float alpha, float size, boolean twinkle) {
        if (alpha < 1f) return;
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000f;
        int xMin = ox - range * cell, xMax = ox + range * cell, zMin = oz - range * cell, zMax = oz + range * cell;
        int yMin = oy - (vRange - 1) * cell, yMax = oy + vRange * cell;
        for (int x = xMin; x <= xMax; x += cell) {
            for (int y = yMin; y <= yMax; y += cell) {
                for (int z = zMin; z <= zMax; z += cell) {
                    if (view.behind(x, y, z, size * 2f)) continue;
                    float k = pulse.at(x, y, z);
                    if (twinkle) {
                        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
                        k *= 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(time * (1.5f + (h & 7) * 0.4f) + (h >> 3 & 63)));
                    }
                    int a = Math.min(255, Math.round(alpha * k));
                    if (a > 0) AmbientDraw.sprite(b, mat, view.rx(x), view.ry(y), view.rz(z), view.right, view.up, size, AmbientDraw.alpha(color, a));
                }
            }
        }
    }

    public void floor(VertexConsumer b, double cx, double y, double cz, int spacing, double radius, float alpha) {
        if (alpha < 1f) return;
        int r = (int) Math.ceil(radius / spacing) * spacing;
        int ox = (int) Math.floor(cx / spacing) * spacing, oz = (int) Math.floor(cz / spacing) * spacing;
        for (int x = ox - r; x <= ox + r; x += spacing) segmented(b, x, y, oz - r, x, y, oz + r, alpha, spacing, 1);
        for (int z = oz - r; z <= oz + r; z += spacing) segmented(b, ox - r, y, z, ox + r, y, z, alpha, spacing, 1);
    }

    public void hex(VertexConsumer b, double cx, double y, double cz, double size, double radius, float alpha) {
        if (alpha < 1f) return;
        double w = Math.sqrt(3.0) * size, rowH = 1.5 * size;
        int rows = (int) Math.ceil(radius / rowH) + 1, cols = (int) Math.ceil(radius / w) + 1;
        int baseRow = (int) Math.floor(cz / rowH);
        int baseCol = (int) Math.floor(cx / w);
        for (int row = baseRow - rows; row <= baseRow + rows; row++) {
            double hz = row * rowH;
            double shift = (row & 1) == 0 ? 0.0 : w / 2.0;
            for (int col = baseCol - cols; col <= baseCol + cols; col++) {
                double hx = col * w + shift;
                double dx = hx - cx, dz = hz - cz;
                if (dx * dx + dz * dz > radius * radius) continue;
                for (int i = 0; i < 3; i++) {
                    double a0 = Math.toRadians(60 * i - 30), a1 = Math.toRadians(60 * (i + 1) - 30);
                    double x0 = hx + Math.cos(a0) * size, z0 = hz + Math.sin(a0) * size;
                    double x1 = hx + Math.cos(a1) * size, z1 = hz + Math.sin(a1) * size;
                    int c0 = Math.min(255, Math.round(alpha * pulse.at(x0, y, z0)));
                    int c1 = Math.min(255, Math.round(alpha * pulse.at(x1, y, z1)));
                    AmbientDraw.line(b, mat, view.rx(x0), view.ry(y), view.rz(z0), view.rx(x1), view.ry(y), view.rz(z1),
                            AmbientDraw.alpha(color, c0), AmbientDraw.alpha(color, c1));
                }
            }
        }
    }

    private void segmented(VertexConsumer b, double x1, double y1, double z1, double x2, double y2, double z2,
                           float alpha, int cell, int stepsPerCell) {
        double len = Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)));
        int steps = Math.max(1, (int) Math.ceil(len / cell) * stepsPerCell);
        for (int i = 0; i < steps; i++) {
            double t0 = (double) i / steps, t1 = (double) (i + 1) / steps;
            double ax = x1 + (x2 - x1) * t0, ay = y1 + (y2 - y1) * t0, az = z1 + (z2 - z1) * t0;
            double bx = x1 + (x2 - x1) * t1, by = y1 + (y2 - y1) * t1, bz = z1 + (z2 - z1) * t1;
            int a0 = Math.min(255, Math.round(alpha * pulse.at(ax, ay, az)));
            int a1 = Math.min(255, Math.round(alpha * pulse.at(bx, by, bz)));
            if (a0 <= 0 && a1 <= 0) continue;
            AmbientDraw.line(b, mat, view.rx(ax), view.ry(ay), view.rz(az), view.rx(bx), view.ry(by), view.rz(bz),
                    AmbientDraw.alpha(color, a0), AmbientDraw.alpha(color, a1));
        }
    }
}
