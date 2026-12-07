package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PushEvent;
import amberware.events.impl.TickEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbMove;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

public class PhaseWalk extends ModuleStructure {
    private final SliderSettings distance = new SliderSettings("Distance",
            "How far you clip into the wall each tick, in blocks").range(0.01f, 0.5f).setValue(0.06f);
    private final BooleanSetting noPush = new BooleanSetting("No Push",
            "Stops the game pushing you back out of blocks").setValue(true);

    public PhaseWalk() {
        super("PhaseWalk", "Slowly clips you through walls you walk into", ModuleCategory.HVH);
        setSection("Movement");
        settings(distance, noPush);
    }

    @EventHandler
    public void onPush(PushEvent event) {
        if (noPush.isValue() && event.getType() == PushEvent.Type.BLOCK) event.cancel();
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.getNetworkHandler() == null || player.hasVehicle()) return;

        DirectionalInput input = DirectionalInput.keys();
        if (!input.isMoving() || !(player.horizontalCollision || insideBlock(player))) return;

        double yaw = Math.toRadians(LbMove.movementDirection(input));
        double d = distance.getValue();
        Vec3d pos = player.getEntityPos();
        Vec3d next = new Vec3d(pos.x - Math.sin(yaw) * d, pos.y, pos.z + Math.cos(yaw) * d);

        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(next, player.isOnGround(), true));
        player.setPosition(next);
    }

    private static boolean insideBlock(ClientPlayerEntity player) {
        return !mc.world.isSpaceEmpty(player, player.getBoundingBox().contract(1.0E-3));
    }
}
