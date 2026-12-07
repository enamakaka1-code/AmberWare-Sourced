package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.ModeGroup;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;

public class VelocityModify extends VelocityMode {
    private final SliderSettings horizontal = setting(new SliderSettings("Horizontal", "Multiplier for sideways knockback (0 = use Motion Horizontal).").range(-1f, 1f).setValue(0f));
    private final SliderSettings vertical = setting(new SliderSettings("Vertical", "Multiplier for upward knockback (0 = use Motion Vertical).").range(-1f, 1f).setValue(0f));
    private final SliderSettings motionHorizontal = setting(new SliderSettings("Motion Horizontal", "Share of your own sideways speed kept when Horizontal is 0.").range(0f, 1f).setValue(0f));
    private final SliderSettings motionVertical = setting(new SliderSettings("Motion Vertical", "Share of your own vertical speed kept when Vertical is 0.").range(0f, 1f).setValue(0f));
    private final SliderSettings chance = setting(new SliderSettings("Modify Chance", "Chance (%) that knockback gets changed.").range(0, 100).setValue(100));
    private final SelectSetting filter = setting(new SelectSetting("Filter", "When knockback gets changed.").value("Always", "On Ground", "In Air").selected("Always"));
    private final BooleanSetting onlyMove = setting(new BooleanSetting("Only Move", "Only change knockback while you press movement keys.").setValue(false));
    private final SliderSettings transactionBufferAmount = setting(new SliderSettings("Transaction Buffer", "Pong packets to hold back after each changed knockback.").range(0, 3).setValue(0));
    private final BooleanSetting considerExplosion = setting(new BooleanSetting("Modify Explosions", "Also change knockback from explosions.").setValue(true));

    private volatile int transactionBuffer;

    public VelocityModify(ModeGroup group) {
        super(group, "Modify");
    }

    @Override
    public void disable() {
        transactionBuffer = 0;
    }

    private boolean filterCondition(ClientPlayerEntity player) {
        if (filter.isSelected("On Ground")) return player.isOnGround();
        if (filter.isSelected("In Air")) return !player.isOnGround();
        return true;
    }

    private static boolean anyHorizontal(PlayerInput input) {
        return input.forward() || input.backward() || input.left() || input.right();
    }

    private boolean shouldModify(ClientPlayerEntity player) {
        if (!VelocityUtil.chance(chance.getValue())) return false;
        if (!filterCondition(player)) return false;
        return !onlyMove.isValue() || anyHorizontal(player.input.playerInput);
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        Packet<?> packet = event.getPacket();
        float horizontal = this.horizontal.getValue();
        float vertical = this.vertical.getValue();

        if (packet instanceof EntityVelocityUpdateS2CPacket velocityPacket && velocityPacket.getEntityId() == player.getId()) {
            if (!shouldModify(player)) return;

            if (horizontal == 0f && vertical == 0f) {
                event.cancel();
                return;
            }

            Vec3d currentVelocity = player.getVelocity();
            Vec3d movement = velocityPacket.getVelocity();
            double x, y, z;

            if (horizontal != 0f) {
                x = movement.x * horizontal;
                z = movement.z * horizontal;
            } else {
                x = currentVelocity.x * motionHorizontal.getValue();
                z = currentVelocity.z * motionHorizontal.getValue();
            }

            if (vertical != 0f) {
                y = movement.y * vertical;
            } else {
                y = currentVelocity.y * motionVertical.getValue();
            }

            VelocityUtil.setPacketVelocity(velocityPacket, x, y, z);
            transactionBuffer += Math.round(transactionBufferAmount.getValue());
        } else if (packet instanceof ExplosionS2CPacket explosion && explosion.playerKnockback().isPresent() && considerExplosion.isValue()) {
            if (!shouldModify(player)) return;

            Vec3d knockback = explosion.playerKnockback().get();
            knockback.x *= horizontal;
            knockback.y *= vertical;
            knockback.z *= horizontal;

            transactionBuffer += Math.round(transactionBufferAmount.getValue());
        } else if (packet instanceof CommonPongC2SPacket && transactionBuffer > 0) {
            event.cancel();
            transactionBuffer--;
        }
    }
}
