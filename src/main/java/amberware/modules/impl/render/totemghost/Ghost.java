package amberware.modules.impl.render.totemghost;

import net.minecraft.util.math.Vec3d;

public final class Ghost {
    private static int counter;

    public final double x, y, z;
    public final GhostPose pose;
    public final long start = System.currentTimeMillis();
    public final int colourIndex = (counter++ * 47) % 360;
    public final boolean friend;
    public final String name;
    public final int pops;

    public float progress;
    public float alpha;

    public Ghost(Vec3d pos, GhostPose pose, boolean friend, String name, int pops) {
        this.x = pos.x;
        this.y = pos.y;
        this.z = pos.z;
        this.pose = pose;
        this.friend = friend;
        this.name = name;
        this.pops = pops;
    }
}
