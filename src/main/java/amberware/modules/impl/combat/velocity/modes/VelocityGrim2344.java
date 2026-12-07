package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;

public class VelocityGrim2344 extends VelocityMode {
    private final BooleanSetting alternativeBypass = setting(new BooleanSetting("Alternative Bypass", "Send four position packets instead of one.").setValue(true));

    private volatile boolean canCancel;

    public VelocityGrim2344(ModeGroup group) {
        super(group, "Grim2344-117");
    }

    @Override
    public void enable() {
        canCancel = false;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        Packet<?> packet = event.getPacket();

        if (packet instanceof EntityDamageS2CPacket damage && damage.entityId() == player.getId()) {
            canCancel = true;
        }

        if (VelocityUtil.isLocalPlayerVelocity(packet) && canCancel) {
            event.cancel();
            later(1, () -> {
                ClientPlayerEntity p = mc.player;
                if (p == null) return;
                int repeat = alternativeBypass.isValue() ? 4 : 1;
                for (int i = 0; i < repeat; i++) {
                    LbNet.send(new PlayerMoveC2SPacket.Full(p.getX(), p.getY(), p.getZ(), p.getYaw(), p.getPitch(),
                            p.isOnGround(), p.horizontalCollision));
                }
                LbNet.send(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, p.getBlockPos(),
                        p.getHorizontalFacing().getOpposite()));
                canCancel = false;
            });
        }
    }
}
