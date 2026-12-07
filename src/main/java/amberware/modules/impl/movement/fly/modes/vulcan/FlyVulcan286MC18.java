package amberware.modules.impl.movement.fly.modes.vulcan;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlockShapeEvent;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;

public class FlyVulcan286MC18 extends Mode {
    private final SliderSettings timer = setting(new SliderSettings("Vulcan Timer",
            "Game speed while desynced.").range(1f, 2.5f).setValue(2.5f));
    private final BooleanSetting autoDisable = setting(new BooleanSetting("Auto Disable",
            "Turns Fly off once the server moves your ghost position.").setValue(false));

    private volatile int flags = 0;
    private volatile Vec3d flagPos = null;

    public FlyVulcan286MC18(ModeGroup group) {
        super(group, "Vulcan286-18");
    }

    @Override
    public void enable() {
        flags = 0;
        flagPos = null;
        getModule().chat("Fly anywhere where you want to go. When you want to land, walk off a ledge or jump up and "
                + "walk in any direction. If AutoDisable is disabled, disable module.");
    }

    @EventHandler
    public void onPlayerTick(LbPlayerTickEvent event) {
        if (flags > 1) {
            LbTimer.request(timer.getValue(), LbPriority.NORMAL, module, 1);
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() && event.getPacket() instanceof PlayerPositionLookS2CPacket packet) {
            flags++;
            if (autoDisable.isValue()) {
                Vec3d pos = packet.change().position();
                if (flags == 2) {
                    flagPos = pos;
                } else if (flags > 2 && !pos.equals(flagPos)) {
                    ((Fly) module).disableFly();
                    return;
                }
            }
            event.cancel();
        }
    }

    @EventHandler
    public void onBlockShape(LbBlockShapeEvent event) {
        if (mc.player == null) return;
        if (event.getPos().equals(mc.player.getBlockPos().down()) && !mc.player.isSneaking()) {
            event.setShape(VoxelShapes.fullCube());
        } else {
            event.setShape(VoxelShapes.empty());
        }
    }
}
