package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.lb.event.LbGameTickEvent;
import net.minecraft.client.network.ClientPlayerEntity;

public class VelocityHylex extends VelocityMode {
    public VelocityHylex(ModeGroup group) {
        super(group, "Hylex");
    }

    @EventHandler
    public void onAttack(LbAttackEntityEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (!LbMove.moving() || !player.isSprinting()) {
            return;
        }

        switch (player.hurtTime) {
            case 9 -> player.setVelocity(player.getVelocity().multiply(0.8, 1.0, 0.8));
            case 8 -> player.setVelocity(player.getVelocity().multiply(0.11, 1.0, 0.11));
            case 7 -> player.setVelocity(player.getVelocity().multiply(0.4, 1.0, 0.4));
            case 4 -> player.setVelocity(player.getVelocity().multiply(0.37, 1.0, 0.37));
            default -> {
            }
        }
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        boolean shouldJump = player.hurtTime > 5;
        boolean canJump = player.isOnGround();

        if (shouldJump && canJump) {
            player.jump();
        }
    }
}
