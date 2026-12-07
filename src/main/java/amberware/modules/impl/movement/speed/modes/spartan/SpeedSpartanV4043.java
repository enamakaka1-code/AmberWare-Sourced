package amberware.modules.impl.movement.speed.modes.spartan;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedMode;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;

public class SpeedSpartanV4043 extends SpeedMode {
    public SpeedSpartanV4043(ModeGroup group) {
        super(group, "Spartan-4.0.4.3");
    }

    @EventHandler
    public void onMove(LbPlayerMoveEvent event) {
        var player = mc.player;
        if (!player.input.playerInput.forward()) return;

        boolean wearingLeatherBoots = player.getEquippedStack(EquipmentSlot.FEET).isOf(Items.LEATHER_BOOTS);
        double horizontalMove = wearingLeatherBoots ? 1.8 : 1.3;

        if (player.isOnGround()) {
            Vec3d velocity = player.getVelocity();
            for (int i = 0; i < 4; i++) player.jump();
            event.setMovement(new Vec3d(velocity.x * horizontalMove, SpeedUtil.jumpPower(player), velocity.z * horizontalMove));
        }
    }
}
