package amberware.modules.impl.combat.backtrack;

import net.minecraft.entity.Entity;
import net.minecraft.entity.TrackedPosition;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityS2CPacket;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class TrackedEntityPosition {
    private final TrackedPosition codec = new TrackedPosition();

    public TrackedEntityPosition() {
        this(Vec3d.ZERO);
    }

    public TrackedEntityPosition(Vec3d initialPos) {
        codec.setPos(initialPos);
    }

    public TrackedEntityPosition(Entity entity) {
        this(entity.getTrackedPosition().getPos());
    }

    public Vec3d getBase() {
        return codec.getPos();
    }

    public void setBase(Vec3d value) {
        codec.setPos(value);
    }

    public void setBaseFrom(Entity entity) {
        codec.setPos(entity.getTrackedPosition().getPos());
    }

    public Vec3d handlePacket(Packet<?> packet, World world, Entity target) {
        Vec3d trackedPos;
        if (packet instanceof EntityS2CPacket move && world != null && move.getEntity(world) == target) {
            trackedPos = codec.withDelta(move.getDeltaX(), move.getDeltaY(), move.getDeltaZ());
        } else if (packet instanceof EntityPositionS2CPacket teleport && teleport.entityId() == target.getId()) {
            trackedPos = teleport.change().position();
        } else if (packet instanceof EntityPositionSyncS2CPacket sync && sync.id() == target.getId()) {
            trackedPos = sync.values().position();
        } else {
            return null;
        }

        setBase(trackedPos);
        return trackedPos;
    }
}
