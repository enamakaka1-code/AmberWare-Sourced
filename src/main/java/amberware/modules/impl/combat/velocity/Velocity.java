package amberware.modules.impl.combat.velocity;

import amberware.events.api.EventHandler;
import amberware.events.api.EventManager;
import amberware.events.api.types.Priority;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbModule;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.combat.velocity.modes.VelocityAAC442;
import amberware.modules.impl.combat.velocity.modes.VelocityBlocksMC;
import amberware.modules.impl.combat.velocity.modes.VelocityDexland;
import amberware.modules.impl.combat.velocity.modes.VelocityGrim2344;
import amberware.modules.impl.combat.velocity.modes.VelocityGrim2371;
import amberware.modules.impl.combat.velocity.modes.VelocityHylex;
import amberware.modules.impl.combat.velocity.modes.VelocityHypixel;
import amberware.modules.impl.combat.velocity.modes.VelocityIntave;
import amberware.modules.impl.combat.velocity.modes.VelocityJumpReset;
import amberware.modules.impl.combat.velocity.modes.VelocityLag;
import amberware.modules.impl.combat.velocity.modes.VelocityModify;
import amberware.modules.impl.combat.velocity.modes.VelocityReduce;
import amberware.modules.impl.combat.velocity.modes.VelocityReversal;
import amberware.modules.impl.combat.velocity.modes.VelocitySafe;
import amberware.modules.impl.combat.velocity.modes.VelocityStrafe;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;

import java.util.concurrent.ConcurrentLinkedQueue;

public class Velocity extends LbModule {
    private static Velocity instance;

    public final ModeGroup modes = new ModeGroup(this, "Mode",
            "How incoming knockback is handled. Safe takes all of it like vanilla (Grim, Matrix, Vulcan and Intave can't flag it); the others change it and get flagged there.",
            "Safe");

    public final VelocitySafe safe = new VelocitySafe(modes);

    public final VelocityModify modify = new VelocityModify(modes);
    public final VelocityReversal reversal = new VelocityReversal(modes);
    public final VelocityStrafe strafe = new VelocityStrafe(modes);
    public final VelocityJumpReset jumpReset = new VelocityJumpReset(modes);
    public final VelocityLag lag = new VelocityLag(modes);
    public final VelocityReduce reduce = new VelocityReduce(modes);

    public final VelocityHypixel hypixel = new VelocityHypixel(modes);
    public final VelocityDexland dexland = new VelocityDexland(modes);
    public final VelocityHylex hylex = new VelocityHylex(modes);
    public final VelocityBlocksMC blocksMC = new VelocityBlocksMC(modes);

    public final VelocityGrim2371 grim2371 = new VelocityGrim2371(modes);
    public final VelocityGrim2344 grim2344 = new VelocityGrim2344(modes);
    public final VelocityAAC442 aac442 = new VelocityAAC442(modes);
    public final VelocityIntave intave = new VelocityIntave(modes);

    private final SliderSettings minDelay = new SliderSettings("Min Delay", "Fewest ticks to hold back knockback before it is applied (0 = off, never in Safe mode).").range(0, 40).setValue(0);
    private final SliderSettings maxDelay = new SliderSettings("Max Delay", "Most ticks to hold back knockback before it is applied (0 = off, never in Safe mode).").range(0, 40).setValue(0);
    private final SliderSettings pauseOnFlag = new SliderSettings("Pause On Flag", "Ticks to stop working after the server sets you back.").range(0, 20).setValue(0);

    public volatile int pause;

    private record Delayed(Packet<?> packet, long releaseAt) {
    }

    private final ConcurrentLinkedQueue<Delayed> delayed = new ConcurrentLinkedQueue<>();
    private static volatile Packet<?> redispatched;

    public Velocity() {
        super("Velocity", "Modifies the amount of knockback you take.", ModuleCategory.COMBAT);
        instance = this;
        settings(minDelay, maxDelay, pauseOnFlag);
        FallDamageTracker.init();
    }

    public static Velocity getInstance() {
        return instance;
    }

    public static boolean isRedispatched(Packet<?> packet) {
        return packet != null && packet == redispatched;
    }

    @Override
    public void onDisabled() {
        delayed.clear();
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (!running()) return;
        if (pause > 0) pause--;

        long now = System.currentTimeMillis();
        boolean releaseAll = isSafe();
        for (Delayed entry : delayed) {
            if ((releaseAll || now >= entry.releaseAt()) && delayed.remove(entry)) redispatch(entry.packet());
        }
    }

    @EventHandler(Priority.HIGH)
    public void onPacket(PacketEvent event) {
        if (!running()) return;
        Packet<?> packet = event.getPacket();
        if (isRedispatched(packet) || pause > 0) return;

        if (VelocityUtil.isLocalPlayerVelocity(packet)) {
            if (!isSafe() && VelocityUtil.maxInt(minDelay, maxDelay) > 0) {
                event.cancel();
                int ticks = VelocityUtil.randomInt(minDelay, maxDelay);
                if (ticks > 0) {
                    delayed.add(new Delayed(packet, System.currentTimeMillis() + ticks * 50L));
                } else {
                    redispatch(packet);
                }
            }
        } else if (packet instanceof PlayerPositionLookS2CPacket) {
            pause = Math.round(pauseOnFlag.getValue());
        }
    }

    public boolean isSafe() {
        return modes.is("Safe");
    }

    private void redispatch(Packet<?> packet) {
        PacketEvent packetEvent = new PacketEvent(packet, PacketEvent.Type.RECEIVE);
        redispatched = packet;
        try {
            EventManager.callEvent(packetEvent);
        } finally {
            redispatched = null;
        }
        if (!packetEvent.isCancelled()) LbNet.handlePacket(packet);
    }
}
