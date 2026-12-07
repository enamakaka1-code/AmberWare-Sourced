package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.network.packet.c2s.play.VehicleMoveC2SPacket;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;

public class BoatPhase extends ModuleStructure {
    private final SliderSettings speed = new SliderSettings("Speed",
            "Horizontal speed, in blocks per tick").range(0.1f, 3f).setValue(0.8f);
    private final SliderSettings verticalSpeed = new SliderSettings("Vertical Speed",
            "Up/down speed with jump and sneak, in blocks per tick").range(0.05f, 2f).setValue(0.4f);

    private AbstractBoatEntity boat;

    public BoatPhase() {
        super("BoatPhase", "Flies your boat through blocks", ModuleCategory.HVH);
        setSection("Movement");
        settings(speed, verticalSpeed);
    }

    @Override
    public void deactivate() {
        release();
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (currentBoat() == null) return;
        PlayerInput in = event.getInput();
        event.setInput(new PlayerInput(false, false, false, false, false, false, in.sprint()));
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        AbstractBoatEntity current = currentBoat();
        if (current != boat) release();
        if (player == null || current == null || mc.getNetworkHandler() == null) return;
        boat = current;

        boat.noClip = true;
        boat.setNoGravity(true);

        double forward = (mc.options.forwardKey.isPressed() ? 1 : 0) - (mc.options.backKey.isPressed() ? 1 : 0);
        double strafe = (mc.options.leftKey.isPressed() ? 1 : 0) - (mc.options.rightKey.isPressed() ? 1 : 0);
        double up = (mc.options.jumpKey.isPressed() ? 1 : 0) - (mc.options.sneakKey.isPressed() ? 1 : 0);

        double yaw = Math.toRadians(player.getYaw());
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        Vec3d dir = new Vec3d(-sin * forward + cos * strafe, 0, cos * forward + sin * strafe);
        if (dir.lengthSquared() > 1) dir = dir.normalize();

        Vec3d delta = dir.multiply(speed.getValue()).add(0, up * verticalSpeed.getValue(), 0);
        boat.setVelocity(Vec3d.ZERO);
        boat.setYaw(player.getYaw());
        if (delta.lengthSquared() > 0) {
            boat.setPosition(boat.getX() + delta.x, boat.getY() + delta.y, boat.getZ() + delta.z);
        }
        mc.getNetworkHandler().sendPacket(VehicleMoveC2SPacket.fromVehicle(boat));
    }

    private AbstractBoatEntity currentBoat() {
        if (mc.player == null) return null;
        Entity vehicle = mc.player.getVehicle();
        return vehicle instanceof AbstractBoatEntity b ? b : null;
    }

    private void release() {
        if (boat != null) {
            boat.noClip = false;
            boat.setNoGravity(false);
            boat = null;
        }
    }
}
