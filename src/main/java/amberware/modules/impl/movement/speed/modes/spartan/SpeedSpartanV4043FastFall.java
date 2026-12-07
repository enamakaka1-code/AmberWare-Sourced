package amberware.modules.impl.movement.speed.modes.spartan;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.speed.modes.SpeedMode;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;

public class SpeedSpartanV4043FastFall extends SpeedMode {
    public SpeedSpartanV4043FastFall(ModeGroup group) {
        super(group, "Spartan-4.0.4.3-FastFall");
    }

    @Override
    public void disable() {
        if (mc.player != null && turnedOff()) LbMove.stopXZVelocity();
    }

    @EventHandler
    public void onMove(LbPlayerMoveEvent event) {
        var player = mc.player;
        if (!player.input.playerInput.forward()) return;

        boolean wearingLeatherBoots = player.getEquippedStack(EquipmentSlot.FEET).isOf(Items.LEATHER_BOOTS);
        double horizontalMove = wearingLeatherBoots ? 1.2 : 1.05;
        int jumps = wearingLeatherBoots ? 7 : 3;

        if (player.isOnGround()) {
            Vec3d velocity = player.getVelocity();
            for (int i = 0; i < jumps; i++) player.jump();
            event.setMovement(new Vec3d(velocity.x * horizontalMove, 0.42, velocity.z * horizontalMove));
        } else if (LbMove.airTicks() == 1) {
            LbTimer.request(0.5f, LbPriority.NORMAL, module, 0);
            LbNet.send(LbNet.MovePacketType.FULL.generate(true));
            Vec3d movement = event.getMovement();
            event.setMovement(new Vec3d(movement.x, -0.0784, movement.z));
        }
    }
}
