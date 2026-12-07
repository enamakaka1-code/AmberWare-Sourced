package amberware.modules.impl.combat.velocity;

import amberware.events.api.EventHandler;
import amberware.events.api.EventManager;
import amberware.events.api.types.Priority;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.lb.event.LbGameTickEvent;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.registry.tag.DamageTypeTags;

public final class FallDamageTracker {
    private static final int HURT_TICKS = 10;
    private static final FallDamageTracker INSTANCE = new FallDamageTracker();
    private static volatile int fallDamageTicks;

    static {
        EventManager.register(INSTANCE);
    }

    private FallDamageTracker() {
    }

    public static void init() {
    }

    public static boolean isCurrentFallDamage() {
        return fallDamageTicks > 0;
    }

    @EventHandler(Priority.LOWEST)
    public void onPacket(PacketEvent event) {
        if (event.isSend() || event.isCancelled() || Velocity.isRedispatched(event.getPacket())) return;
        if (VelocityUtil.isLocalPlayerDamage(event.getPacket())) {
            EntityDamageS2CPacket packet = (EntityDamageS2CPacket) event.getPacket();
            fallDamageTicks = packet.sourceType().isIn(DamageTypeTags.IS_FALL) ? HURT_TICKS : 0;
        }
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (fallDamageTicks > 0) fallDamageTicks--;
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        fallDamageTicks = 0;
    }
}
