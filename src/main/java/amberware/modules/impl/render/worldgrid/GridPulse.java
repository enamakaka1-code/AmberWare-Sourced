package amberware.modules.impl.render.worldgrid;

import net.minecraft.util.math.Vec3d;

public final class GridPulse {
    private final Vec3d center;
    private final double reach;
    private final boolean fadeEdges;
    private final String mode;
    private final double ringRadius;
    private final double scanY;
    private final float breath;

    public GridPulse(Vec3d center, double reach, boolean fadeEdges, String mode, float speed, double scanLow, double scanHigh) {
        this.center = center;
        this.reach = Math.max(1.0, reach);
        this.fadeEdges = fadeEdges;
        this.mode = mode;
        double seconds = (System.currentTimeMillis() % 10_000_000L) / 1000.0 * speed;
        this.ringRadius = (seconds * 6.0) % (this.reach * 1.2);
        double span = Math.max(1.0, scanHigh - scanLow);
        this.scanY = scanLow + (seconds * 3.0) % span;
        this.breath = (float) (0.55 + 0.45 * Math.sin(seconds * 2.2));
    }

    public float at(double x, double y, double z) {
        double dx = x - center.x, dy = y - center.y, dz = z - center.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float k = 1f;
        if (fadeEdges) k *= (float) Math.max(0.0, 1.0 - dist / (reach * 1.05));
        switch (mode) {
            case "Ring" -> {
                double ring = Math.abs(dist - ringRadius);
                k *= 1f + 1.8f * (float) Math.exp(-ring * ring * 0.35);
            }
            case "Breathe" -> k *= breath;
            case "Scan" -> {
                double d = Math.abs(y - scanY);
                k *= 0.45f + 2.2f * (float) Math.exp(-d * d * 0.5);
            }
            default -> {
            }
        }
        return k;
    }
}
