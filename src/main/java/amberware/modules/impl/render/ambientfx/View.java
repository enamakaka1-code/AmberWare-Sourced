package amberware.modules.impl.render.ambientfx;

import amberware.IMinecraft;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class View implements IMinecraft {
    public final Vec3d cam;
    public final Vector3f right;
    public final Vector3f up;
    public final Vector3f forward;

    private final float tanX, tanY;

    private View(Vec3d cam, Vector3f right, Vector3f up, Vector3f forward, float tanX, float tanY) {
        this.cam = cam;
        this.right = right;
        this.up = up;
        this.forward = forward;
        this.tanX = tanX;
        this.tanY = tanY;
    }

    public static View current() {
        Camera camera = mc.gameRenderer.getCamera();
        Quaternionf rot = camera.getRotation();
        float fov = mc.options.getFov().getValue();
        float tanY = (float) Math.tan(Math.toRadians(Math.min(170f, fov * 1.25f) * 0.5f));
        float aspect = mc.getWindow().getFramebufferHeight() > 0
                ? mc.getWindow().getFramebufferWidth() / (float) mc.getWindow().getFramebufferHeight() : 16f / 9f;
        return new View(camera.getCameraPos(),
                rot.transform(new Vector3f(1f, 0f, 0f)),
                rot.transform(new Vector3f(0f, 1f, 0f)),
                rot.transform(new Vector3f(0f, 0f, -1f)),
                tanY * aspect, tanY);
    }

    public boolean outside(double x, double y, double z, float margin) {
        float px = rx(x), py = ry(y), pz = rz(z);
        float depth = px * forward.x + py * forward.y + pz * forward.z;
        if (depth < -margin) return true;
        float side = Math.abs(px * right.x + py * right.y + pz * right.z);
        float vert = Math.abs(px * up.x + py * up.y + pz * up.z);
        float d = Math.max(depth, 0f);
        return side > d * tanX + margin || vert > d * tanY + margin;
    }

    public float rx(double x) {
        return (float) (x - cam.x);
    }

    public float ry(double y) {
        return (float) (y - cam.y);
    }

    public float rz(double z) {
        return (float) (z - cam.z);
    }

    public boolean behind(double x, double y, double z, float margin) {
        float px = rx(x), py = ry(y), pz = rz(z);
        return px * forward.x + py * forward.y + pz * forward.z < -margin;
    }

    public double distanceSq(double x, double y, double z) {
        double dx = x - cam.x, dy = y - cam.y, dz = z - cam.z;
        return dx * dx + dy * dy + dz * dz;
    }
}
