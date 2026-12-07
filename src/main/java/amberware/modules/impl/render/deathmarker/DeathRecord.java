package amberware.modules.impl.render.deathmarker;

import net.minecraft.util.math.Vec3d;

public final class DeathRecord {
    public final Vec3d pos;
    public final String name;
    public final long time = System.currentTimeMillis();
    public final boolean self;
    public final boolean friend;
    public final int colourIndex;

    public float alpha;

    public DeathRecord(Vec3d pos, String name, boolean self, boolean friend, int colourIndex) {
        this.pos = pos;
        this.name = name;
        this.self = self;
        this.friend = friend;
        this.colourIndex = colourIndex;
    }

    public String ago() {
        long s = (System.currentTimeMillis() - time) / 1000L;
        if (s < 60) return s + "s ago";
        if (s < 3600) return (s / 60) + "m ago";
        return (s / 3600) + "h ago";
    }
}
