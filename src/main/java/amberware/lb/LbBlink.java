package amberware.lb;

import amberware.events.api.EventHandler;
import amberware.events.api.EventManager;
import amberware.events.api.types.Priority;
import amberware.events.impl.PacketEvent;
import amberware.lb.event.LbBlinkPacketEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.handshake.HandshakeC2SPacket;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.network.packet.c2s.play.CommandExecutionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.query.QueryPingC2SPacket;
import net.minecraft.network.packet.c2s.query.QueryRequestC2SPacket;
import net.minecraft.network.packet.s2c.common.DisconnectS2CPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.HealthUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.network.packet.s2c.play.ProfilelessChatMessageS2CPacket;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class LbBlink {
    public enum Action {
        FLUSH, PASS, QUEUE
    }

    public record Snapshot(Packet<?> packet, boolean outgoing, long timestamp) {
    }

    public static final ConcurrentLinkedQueue<Snapshot> QUEUE = new ConcurrentLinkedQueue<>();
    private static final LbBlink INSTANCE = new LbBlink();

    static {
        EventManager.register(INSTANCE);
    }

    private LbBlink() {
    }

    public static void init() {
    }

    public static List<Vec3d> positions() {
        List<Vec3d> list = new ArrayList<>();
        for (Snapshot snapshot : QUEUE) {
            if (snapshot.packet instanceof PlayerMoveC2SPacket move && move.changesPosition()) {
                list.add(new Vec3d(move.getX(0), move.getY(0), move.getZ(0)));
            }
        }
        return list;
    }

    public static boolean isLagging() {
        return !QUEUE.isEmpty();
    }

    @EventHandler(Priority.LOWEST)
    public void onPacket(PacketEvent event) {
        if (event.isCancelled()) return;
        Packet<?> packet = event.getPacket();
        boolean outgoing = event.isSend();
        Action action = fire(packet, outgoing);
        if (action == Action.FLUSH) {
            flush(outgoing);
            return;
        }
        if (action == Action.PASS) return;

        if (packet instanceof HandshakeC2SPacket || packet instanceof QueryRequestC2SPacket || packet instanceof QueryPingC2SPacket) return;
        if (packet instanceof ChatMessageC2SPacket || packet instanceof GameMessageS2CPacket
                || packet instanceof ProfilelessChatMessageS2CPacket || packet instanceof CommandExecutionC2SPacket) return;
        if (packet instanceof PlayerPositionLookS2CPacket || packet instanceof DisconnectS2CPacket
                || packet instanceof PlayerRespawnS2CPacket || packet instanceof GameJoinS2CPacket) {
            flush(outgoing);
            return;
        }
        if (packet instanceof PlaySoundS2CPacket sound && sound.getSound().value() == SoundEvents.ENTITY_PLAYER_HURT) return;
        if (packet instanceof HealthUpdateS2CPacket health && health.getHealth() <= 0) {
            flush(outgoing);
            return;
        }

        event.cancel();
        QUEUE.add(new Snapshot(packet, outgoing, System.currentTimeMillis()));
    }

    public static void onFrame() {
        if (!connected()) {
            QUEUE.clear();
            return;
        }
        if (fire(null, true) == Action.FLUSH) flush(true);
    }

    public static void onTickPacketProcess() {
        if (!connected()) {
            QUEUE.clear();
            return;
        }
        if (fire(null, false) == Action.FLUSH) flush(false);
    }

    private static boolean connected() {
        var handler = MinecraftClient.getInstance().getNetworkHandler();
        return handler != null && handler.getConnection().isOpen();
    }

    public static void flush(Predicate<Snapshot> when) {
        QUEUE.removeIf(snapshot -> {
            if (when.test(snapshot)) {
                send(snapshot);
                return true;
            }
            return false;
        });
    }

    public static void flush(boolean outgoing) {
        flush(snapshot -> snapshot.outgoing == outgoing);
    }

    public static void flush(int count) {
        int counter = 0;
        Iterator<Snapshot> iterator = QUEUE.iterator();
        while (iterator.hasNext()) {
            Snapshot snapshot = iterator.next();
            if (snapshot.packet instanceof PlayerMoveC2SPacket move && move.changesPosition()) counter++;
            send(snapshot);
            iterator.remove();
            if (counter >= count) break;
        }
    }

    public static void cancel() {
        List<Vec3d> positions = positions();
        var player = MinecraftClient.getInstance().player;
        if (!positions.isEmpty() && player != null) {
            Vec3d pos = positions.get(0);
            player.setPosition(pos.x, pos.y, pos.z);
        }
        for (Snapshot snapshot : QUEUE) {
            if (!(snapshot.packet instanceof PlayerMoveC2SPacket)) send(snapshot);
        }
        QUEUE.clear();
    }

    public static boolean isAboveTime(long delay) {
        Snapshot first = QUEUE.peek();
        return first != null && System.currentTimeMillis() - first.timestamp >= delay;
    }

    @SuppressWarnings("unchecked")
    public static <T> void rewrite(Class<T> type, Consumer<T> action) {
        for (Snapshot snapshot : QUEUE) if (type.isInstance(snapshot.packet)) action.accept((T) snapshot.packet);
    }

    private static void send(Snapshot snapshot) {
        if (snapshot.outgoing) LbNet.sendSilently(snapshot.packet);
        else LbNet.handlePacket(snapshot.packet);
    }

    private static Action fire(Packet<?> packet, boolean outgoing) {
        LbBlinkPacketEvent event = new LbBlinkPacketEvent(packet, outgoing);
        EventManager.callEvent(event);
        return event.getAction();
    }
}
