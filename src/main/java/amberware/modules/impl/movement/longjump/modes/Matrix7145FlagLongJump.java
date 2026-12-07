package amberware.modules.impl.movement.longjump.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.longjump.LongJump;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;

public class Matrix7145FlagLongJump extends Mode {
    private static final int ACCEPTED_AIR_TIME = 5;

    private final LongJump longJump;

    private final SliderSettings boostSpeed = setting(new SliderSettings("Boost Speed", "Horizontal speed of the boost.")
            .range(0.1f, 5f).setValue(1.97f));
    private final SliderSettings motionY = setting(new SliderSettings("Motion Y", "Upward speed while boosting.")
            .range(0.0f, 5.0f).setValue(0.42f));
    private final SliderSettings delay = setting(new SliderSettings("Delay", "Ticks in the air before the boost starts.")
            .range(0, 3).setValue(0));

    private volatile int flagTicks = 0;

    public Matrix7145FlagLongJump(LongJump longJump, ModeGroup group) {
        super(group, "Matrix-7.14.5-Flag");
        this.longJump = longJump;
    }

    @Override
    public void enable() {
        LbSequence.start(this, s -> {
            try {
                while (true) {
                    if (mc.player != null) tick(s);
                    s.waitTicks(1);
                }
            } finally {
                flagTicks = 0;
            }
        });
    }

    private void tick(LbSequence s) {
        if (!mc.player.isOnGround()) {
            return;
        }

        s.waitUntil(() -> mc.player != null && !mc.player.isOnGround() && LbMove.airTicks() >= delay.getInt());

        float yaw = mc.player.getYaw();
        while (flagTicks < 2 && LbMove.airTicks() < ACCEPTED_AIR_TIME) {
            ClientPlayerEntity player = mc.player;
            Vec3d boosted = LbMove.withStrafe(player.getVelocity(), boostSpeed.getValue(), 1.0, null, yaw);
            player.setVelocity(boosted.x, motionY.getValue(), boosted.z);

            if (flagTicks == 1) {
                s.waitUntil(() -> mc.player == null || mc.player.isOnGround() || LbMove.airTicks() >= ACCEPTED_AIR_TIME);
            }
            s.waitTicks(1);
        }

        s.waitUntil(() -> mc.player == null || mc.player.isOnGround());
        flagTicks = 0;
        if (longJump.autoDisable.isValue()) {
            longJump.setState(false);
        }
    }

    @Override
    public void disable() {
        flagTicks = 0;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            flagTicks++;
        }
    }
}
