package amberware.modules.impl.render.combatfx;

import amberware.util.math.Projection;
import amberware.util.render.Render2D;
import amberware.util.render.Render3D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

public final class ScreenPoint {
    private ScreenPoint() {}

    public static float[] project(Vec3d world) {
        if (!Projection.isInFrontOfCamera(world)) return null;
        Vec3d gui = Projection.worldSpaceToScreenSpace(world);
        double k = MinecraftClient.getInstance().getWindow().getScaleFactor() / Render2D.getFixedGuiScale();
        return new float[]{(float) (gui.x * k), (float) (gui.y * k)};
    }

    public static float pixelsPerBlock(Vec3d world) {
        MinecraftClient mc = MinecraftClient.getInstance();
        double distance = Math.max(0.3, Render3D.lastCameraPos.distanceTo(world));
        double fov = Math.toRadians(mc.options.getFov().getValue());
        return (float) (Render2D.getFixedScaledHeight() / (2.0 * distance * Math.tan(fov / 2.0)));
    }
}
