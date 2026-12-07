package amberware.modules.impl.render.trails;

import net.minecraft.entity.LivingEntity;

public final class TrailDash {
    public final int entityId;
    public final int color;
    public final TrailTextures.Sprite texture;
    public final float[] rotate = new float[2];
    public float alphaAnim;
    public float lifePC;

    private final long start = System.currentTimeMillis();
    private final int lifeMs;
    private final float yaw;
    private final float prevYaw;
    private float alphaTarget = 1f;
    private double motionX, motionY, motionZ;
    private double x, y, z, prevX, prevY, prevZ;

    public TrailDash(LivingEntity entity, float speed, float offsetPC, int lifeMs, int color, TrailTextures.Sprite texture, float cameraPitch) {
        this.entityId = entity.getId();
        this.lifeMs = Math.max(1, lifeMs);
        this.color = color;
        this.texture = texture;
        this.yaw = entity.getYaw();
        this.prevYaw = entity.lastYaw;
        double mx = entity.getX() - entity.lastRenderX;
        double my = entity.getY() - entity.lastRenderY;
        double mz = entity.getZ() - entity.lastRenderZ;
        float h = entity.getHeight();
        float swim = entity.isSubmergedInWater() ? 2.4f : 1f;
        x = entity.lastRenderX - mx * offsetPC + (-0.0875 + 0.175 * Math.random());
        y = entity.lastRenderY - my * offsetPC + (h / swim / 3.0 + h / swim / 4.0 * Math.random() * 2.7);
        z = entity.lastRenderZ - mz * offsetPC + (-0.0875 + 0.175 * Math.random());
        prevX = x;
        prevY = y;
        prevZ = z;
        motionX = mx * speed;
        motionY = my * speed;
        motionZ = mz * speed;
        recomputeRotation(cameraPitch);
    }

    public void tickAlpha(long now) {
        lifePC = Math.min(1f, (float) (now - start) / lifeMs);
        if (lifePC >= 1f) alphaTarget = 0f;
        alphaAnim += (alphaTarget - alphaAnim) * 0.08f;
    }

    public boolean isDead() {
        return lifePC >= 1f && alphaAnim < 0.02f;
    }

    public void move(TrailDash next, float cameraPitch) {
        prevX = x;
        prevY = y;
        prevZ = z;
        motionX = (next != null ? next.motionX : motionX) / 1.05;
        motionY = (next != null ? next.motionY : motionY) / 1.05;
        motionZ = (next != null ? next.motionZ : motionZ) / 1.05;
        x += 5.0 * motionX;
        y += 5.0 * motionY / (motionY < 0.0 ? 1.0 : 3.5);
        z += 5.0 * motionZ;
        recomputeRotation(cameraPitch);
    }

    private void recomputeRotation(float cameraPitch) {
        double speed = Math.sqrt(motionX * motionX + motionZ * motionZ);
        if (speed < 5.0E-4) {
            rotate[0] = (float) (360.0 * Math.random());
            rotate[1] = cameraPitch;
            return;
        }
        int motionYaw = (int) (Math.toDegrees(Math.atan2(motionZ, motionX)) - 90.0);
        if (motionYaw < 0) motionYaw += 360;
        rotate[0] = motionYaw - 60f - (prevYaw - yaw) * 3f;
        float diff = Math.abs(motionYaw + 26.3f - yaw) % 360f;
        if (diff > 180f) diff = 360f - diff;
        rotate[1] = diff >= 10f && diff <= 160f ? cameraPitch : -90f;
    }

    public double renderX(float pt) {
        return prevX + (x - prevX) * pt;
    }

    public double renderY(float pt) {
        return prevY + (y - prevY) * pt;
    }

    public double renderZ(float pt) {
        return prevZ + (z - prevZ) * pt;
    }
}
