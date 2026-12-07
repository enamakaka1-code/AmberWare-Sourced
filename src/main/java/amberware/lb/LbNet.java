package amberware.lb;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.OffThreadException;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;

public final class LbNet {
    private LbNet() {
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public static void send(Packet<?> packet) {
        ClientPlayNetworkHandler handler = mc().getNetworkHandler();
        if (handler != null) handler.sendPacket(packet);
    }

    public static void sendSilently(Packet<?> packet) {
        ClientPlayNetworkHandler handler = mc().getNetworkHandler();
        if (handler != null) handler.getConnection().send(packet, null);
    }

    @SuppressWarnings("unchecked")
    public static void handlePacket(Packet<?> packet) {
        MinecraftClient mc = mc();
        if (!mc.isOnThread()) {
            mc.execute(() -> handlePacket(packet));
            return;
        }
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (handler == null) return;
        try {
            ((Packet<ClientPlayPacketListener>) packet).apply(handler);
        } catch (OffThreadException ignored) {
        }
    }

    public static boolean isLocalPlayerVelocity(Packet<?> packet) {
        ClientPlayerEntity player = mc().player;
        return player != null && packet instanceof EntityVelocityUpdateS2CPacket velocity && velocity.getEntityId() == player.getId();
    }

    public static boolean isExplosionKnockback(Packet<?> packet) {
        return packet instanceof ExplosionS2CPacket explosion && explosion.playerKnockback().isPresent();
    }

    public enum MovePacketType {
        ON_GROUND_ONLY, POSITION_AND_ON_GROUND, LOOK_AND_ON_GROUND, FULL;

        public PlayerMoveC2SPacket generate(double x, double y, double z, float yaw, float pitch, boolean onGround) {
            ClientPlayerEntity p = MinecraftClient.getInstance().player;
            boolean collision = p != null && p.horizontalCollision;
            return switch (this) {
                case ON_GROUND_ONLY -> new PlayerMoveC2SPacket.OnGroundOnly(onGround, collision);
                case POSITION_AND_ON_GROUND -> new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, onGround, collision);
                case LOOK_AND_ON_GROUND -> new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, onGround, collision);
                case FULL -> new PlayerMoveC2SPacket.Full(x, y, z, yaw, pitch, onGround, collision);
            };
        }

        public PlayerMoveC2SPacket generate(boolean onGround) {
            ClientPlayerEntity p = MinecraftClient.getInstance().player;
            return generate(p.getX(), p.getY(), p.getZ(), p.getYaw(), p.getPitch(), onGround);
        }
    }
}
