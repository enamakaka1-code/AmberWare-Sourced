package amberware.modules.impl.combat.criticals.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbBlink;
import amberware.lb.LbTargets;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.combat.criticals.Criticals;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.SpectatorTeleportC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSignC2SPacket;

import java.util.concurrent.ThreadLocalRandom;

public class CriticalsBlink extends Mode {
    private final Criticals criticals;

    private final SliderSettings minDelay = setting(new SliderSettings("Blink Min Delay", "Shortest time movement is held back, in ms")
            .range(0, 1000).setValue(300));
    private final SliderSettings maxDelay = setting(new SliderSettings("Blink Max Delay", "Longest time movement is held back, in ms")
            .range(0, 1000).setValue(600));
    private final SliderSettings range = setting(new SliderSettings("Blink Range", "Only holds movement back while an enemy is this close")
            .range(0f, 10f).setValue(4f));
    private volatile int nextDelay = randomDelay();

    public volatile boolean isInState = false;
    private volatile boolean enemyInRange = false;

    public CriticalsBlink(Criticals module, ModeGroup group) {
        super(group, "Blink");
        this.criticals = module;
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        enemyInRange = LbTargets.findEnemy(range.getValue()) != null;
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (event.isOutgoing() && enemyInRange && mc.player != null && !criticals.wouldDoCriticalHit(true)) {
            if (LbBlink.isAboveTime(nextDelay)) {
                nextDelay = randomDelay();
                return;
            }

            Packet<?> packet = event.getPacket();
            if (packet instanceof PlayerInteractBlockC2SPacket
                    || packet instanceof PlayerActionC2SPacket
                    || packet instanceof UpdateSignC2SPacket
                    || packet instanceof PlayerInteractEntityC2SPacket
                    || packet instanceof SpectatorTeleportC2SPacket
                    || packet instanceof ResourcePackStatusC2SPacket) {
                event.setAction(LbBlink.Action.PASS);
            } else {
                event.setAction(LbBlink.Action.QUEUE);
            }
            isInState = true;
        } else {
            isInState = false;
        }
    }

    @Override
    public void disable() {
        isInState = false;
    }

    private int randomDelay() {
        int min = Math.min(minDelay.getInt(), maxDelay.getInt());
        int max = Math.max(minDelay.getInt(), maxDelay.getInt());
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }
}
