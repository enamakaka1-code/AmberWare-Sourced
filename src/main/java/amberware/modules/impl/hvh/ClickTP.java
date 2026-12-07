package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BindSetting;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class ClickTP extends ModuleStructure {
    private final SliderSettings maxDistance = new SliderSettings("Max Distance",
            "Farthest block you can teleport to").range(5, 200).setValue(64);
    private final SliderSettings stepSize = new SliderSettings("Max Per Packet",
            "Longest distance sent in one position packet, in blocks").range(1f, 10f).setValue(8f);
    private final BooleanSetting middleClick = new BooleanSetting("Middle Click",
            "Teleports when you press the middle mouse button").setValue(true);
    private final BindSetting bind = new BindSetting("Bind",
            "Extra key or mouse button that teleports you");

    private boolean wasPressed;

    public ClickTP() {
        super("ClickTP", "Teleports you to the block you are looking at", ModuleCategory.HVH);
        setSection("Movement");
        settings(maxDistance, stepSize, middleClick, bind);
    }

    @Override
    public void activate() {
        wasPressed = true;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.getNetworkHandler() == null) return;

        boolean pressed = mc.currentScreen == null && triggerHeld();
        boolean fresh = pressed && !wasPressed;
        wasPressed = pressed;
        if (!fresh) return;

        HitResult hit = player.raycast(maxDistance.getValue(), 1f, false);
        if (hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit)) return;

        Vec3d dest = findStandingSpot(player, blockHit);
        if (dest == null) return;
        teleport(player, dest);
    }

    private Vec3d findStandingSpot(ClientPlayerEntity player, BlockHitResult hit) {
        BlockPos[] candidates = {hit.getBlockPos().offset(hit.getSide()), hit.getBlockPos().up()};
        for (BlockPos pos : candidates) {
            Vec3d spot = Vec3d.ofBottomCenter(pos);
            if (mc.world.isSpaceEmpty(player, player.getBoundingBox().offset(spot.subtract(player.getEntityPos())))) return spot;
        }
        return null;
    }

    private void teleport(ClientPlayerEntity player, Vec3d dest) {
        Vec3d from = player.getEntityPos();
        Vec3d diff = dest.subtract(from);
        double dist = diff.length();
        double step = stepSize.getValue();
        int steps = Math.max(1, (int) Math.ceil(dist / step));
        for (int i = 1; i <= steps; i++) {
            Vec3d p = from.add(diff.multiply((double) i / steps));
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(p, i == steps, false));
        }
        player.setPosition(dest);
        player.setVelocity(Vec3d.ZERO);
    }

    private boolean triggerHeld() {
        long handle = mc.getWindow().getHandle();
        if (middleClick.isValue() && GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS) return true;
        int key = bind.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN || key == -1) return false;
        if (bind.getType() == 0) return GLFW.glfwGetMouseButton(handle, key) == GLFW.GLFW_PRESS;
        if (key >= 1000) return GLFW.glfwGetMouseButton(handle, key - 1000) == GLFW.GLFW_PRESS;
        return GLFW.glfwGetKey(handle, key) == GLFW.GLFW_PRESS;
    }
}
