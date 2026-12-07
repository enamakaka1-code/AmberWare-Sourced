package amberware.modules.impl.movement.fly.modes.sentinel;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class FlySentinel10thMar extends Mode {
    private final SliderSettings jumpHeight = setting(new SliderSettings("Mar Height",
            "Upward speed of each boost.").range(0.1f, 1f).setValue(0.42f));
    private final SliderSettings jumpSpeed = setting(new SliderSettings("Mar Speed",
            "Horizontal speed of each boost.").range(0.1f, 1f).setValue(0.35f));
    private final SliderSettings ticks = setting(new SliderSettings("Mar Ticks",
            "Ticks between boosts.").range(1, 20).setValue(11));

    private boolean spoofOnGround = false;

    private LbSequence loop;

    public FlySentinel10thMar(ModeGroup group) {
        super(group, "Sentinel10thMar");
    }

    @Override
    public void enable() {
        loop = null;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
    }

    private void tick(LbSequence s) {
        FlyUtil.setVelocityY(jumpHeight.getValue());
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), jumpSpeed.getValue()));
        spoofOnGround = true;
        s.waitTicks(ticks.getInt());
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        event.setJump(false);
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket packet) {
            if (spoofOnGround) {
                FlyUtil.setOnGround(packet, true);
                spoofOnGround = false;
            }
        }
    }
}
