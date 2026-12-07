package amberware.modules.impl.combat.pvpbot;

import amberware.lb.LbChat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public final class PacketGuard {
    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final Deque<String> RECENT = new ArrayDeque<>();
    private static final Map<String, Long> LAST_WARNED = new HashMap<>();
    private static final StringBuilder TRACE = new StringBuilder();
    private static volatile boolean enabled;
    private static String lastTrace = "";

    private static int attacks, interacts, places, uses, digStarts, moves;
    private static boolean moved, ended, swingPending, anyAction;

    private PacketGuard() {
    }

    static void setEnabled(boolean value) {
        enabled = value;
        if (!value) newTick();
    }

    static Deque<String> recent() {
        return RECENT;
    }

    static String lastTrace() {
        return lastTrace;
    }

    static void newTick() {
        if (TRACE.isEmpty()) return;
        if (enabled && swingPending) warn("swing", "attack without a swing");
        lastTrace = TRACE.toString();
        TRACE.setLength(0);
        attacks = interacts = places = uses = digStarts = moves = 0;
        moved = ended = swingPending = anyAction = false;
    }

    public static void onSend(Packet<?> packet) {
        if (!enabled || mc.player == null) return;
        if (!mc.isOnThread()) {
            if (isTickPacket(packet)) {
                String name = packet.getClass().getSimpleName();
                mc.execute(() -> warn("thread", name + " sent from another thread"));
            }
            return;
        }

        if (packet instanceof PlayerInteractEntityC2SPacket interact) {
            boolean[] attack = {false};
            interact.handle(new PlayerInteractEntityC2SPacket.Handler() {
                @Override
                public void interact(Hand hand) {
                }

                @Override
                public void interactAt(Hand hand, Vec3d pos) {
                }

                @Override
                public void attack() {
                    attack[0] = true;
                }
            });
            TRACE.append(attack[0] ? 'A' : 'I');
            if (attack[0]) {
                attacks++;
                swingPending = true;
                if (mc.player.isUsingItem()) warn("using", "attacked while using an item");
            } else {
                interacts++;
            }
            action();
        } else if (packet instanceof HandSwingC2SPacket) {
            TRACE.append('S');
            swingPending = false;
        } else if (packet instanceof PlayerInteractBlockC2SPacket) {
            TRACE.append('B');
            places++;
            action();
        } else if (packet instanceof PlayerInteractItemC2SPacket) {
            TRACE.append('U');
            uses++;
            action();
        } else if (packet instanceof PlayerActionC2SPacket action) {
            if (action.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) {
                TRACE.append('D');
                digStarts++;
                action();
            } else {
                TRACE.append('P');
            }
        } else if (packet instanceof UpdateSelectedSlotC2SPacket) {
            TRACE.append('H');
            if (anyAction) warn("slot", "hotbar slot change after an action in the same tick");
            if (moved && !ended) warn("post", "hotbar slot change after the movement packet");
        } else if (packet instanceof ClientCommandC2SPacket) {
            TRACE.append('C');
            if (swingPending) warn("sprint", "sprint/sneak packet between an attack and its swing");
        } else if (packet instanceof TeleportConfirmC2SPacket) {
            TRACE.append('T');
        } else if (packet instanceof PlayerMoveC2SPacket) {
            TRACE.append('M');
            if (!ended) {
                moves++;
                moved = true;
                if (moves > 1) warn("move", moves + " movement packets in one tick");
            }
        } else if (packet instanceof ClientTickEndC2SPacket) {
            TRACE.append('E');
            ended = true;
        }
    }

    private static boolean isTickPacket(Packet<?> packet) {
        return packet instanceof PlayerInteractEntityC2SPacket || packet instanceof HandSwingC2SPacket
                || packet instanceof PlayerInteractBlockC2SPacket || packet instanceof PlayerInteractItemC2SPacket
                || packet instanceof PlayerActionC2SPacket || packet instanceof UpdateSelectedSlotC2SPacket
                || packet instanceof ClientCommandC2SPacket || packet instanceof PlayerMoveC2SPacket;
    }

    private static void action() {
        anyAction = true;
        if (ended) warn("between", "action sent between two ticks");
        else if (moved) warn("post", "action sent after the movement packet");
        if (attacks > 1) warn("multi", attacks + " attacks in one tick");
        if (places > 2) warn("multi", places + " block clicks in one tick");
        if (digStarts > 0 && attacks > 0) warn("multi", "mining and attacking in the same tick");
    }

    private static void warn(String rule, String message) {
        long now = System.currentTimeMillis();
        Long last = LAST_WARNED.get(rule);
        if (last != null && now - last < 2000) return;
        LAST_WARNED.put(rule, now);
        String line = message + (PvPBot.isPlaying() || MaceBot.isPlaying() ? " (bot playing)" : "");
        RECENT.addLast(line);
        while (RECENT.size() > 4) RECENT.removeFirst();
        LbChat.chat("§cPvPBot watchdog:§r " + line + ". Something here can get you kicked.");
    }
}
