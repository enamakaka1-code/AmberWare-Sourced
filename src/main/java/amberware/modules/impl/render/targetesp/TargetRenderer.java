package amberware.modules.impl.render.targetesp;

public final class TargetRenderer {
    private TargetRenderer() {}

    public record Settings(float speed, String ghostPath, float glowStrength, float glowSize, String image, float imageSize,
                           float dotSize, boolean healthArc, boolean scanRing, float arcHeight, int pulses) {}

    public static void draw(TargetFrame f, String style, Settings s) {
        switch (style) {
            case "Image" -> TargetStyles.image(f, s.image(), s.speed(), s.imageSize());
            case "Ring" -> TargetStyles.ring(f, s.speed());
            case "Donut" -> TargetStyles.donut(f, s.speed(), s.dotSize());
            case "Cubes" -> TargetStyles.cubes(f, s.speed());
            case "Reticle" -> TargetReticle.render(f, s.speed(), s.healthArc(), s.scanRing());
            case "Tether" -> TargetTether.render(f, s.speed(), s.arcHeight(), s.pulses());
            default -> TargetStyles.ghosts(f, s.ghostPath(), s.speed(), s.glowStrength(), s.glowSize());
        }
    }
}
