package amberware.modules.impl.movement.spider.modes;

import amberware.events.api.EventHandler;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlockShapeEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

public class SpiderPolar29thMarch2025 extends Mode {
    private final SliderSettings jumpHeight = setting(new SliderSettings("Jump Height", "Jump strength used against walls.")
            .range(0.42f, 0.6f).setValue(0.55f));

    public SpiderPolar29thMarch2025(ModeGroup group) {
        super(group, "Polar-29.03.2025");
    }

    @EventHandler
    public void onBlockShape(LbBlockShapeEvent event) {
        if (event.getPos().getY() >= mc.player.getY() || mc.player.isSneaking() && mc.player.isOnGround()) {
            event.setShape(shrink(event.getShape(), 0.0001, 0.0, 0.0001));
        }
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        float highJump = jumpHeight.getValue();
        if (mc.player.horizontalCollision && highJump > 0.42f) {
            event.setMotion(highJump);
        }
    }

    private static VoxelShape shrink(VoxelShape shape, double x, double y, double z) {
        if (shape.isEmpty()) {
            return shape;
        }
        if (shape == VoxelShapes.fullCube()) {
            return VoxelShapes.cuboid(x, y, z, 1.0 - x, 1.0 - y, 1.0 - z);
        }

        VoxelShape[] result = {VoxelShapes.empty()};
        shape.forEachBox((minX, minY, minZ, maxX, maxY, maxZ) -> {
            boolean canShrinkX = x == 0.0 || maxX - minX > x * 2;
            boolean canShrinkY = y == 0.0 || maxY - minY > y * 2;
            boolean canShrinkZ = z == 0.0 || maxZ - minZ > z * 2;

            if (canShrinkX && canShrinkY && canShrinkZ) {
                VoxelShape shrunk = VoxelShapes.cuboid(
                        minX + (x > 0 ? x : 0.0),
                        minY + (y > 0 ? y : 0.0),
                        minZ + (z > 0 ? z : 0.0),
                        maxX - (x > 0 ? x : 0.0),
                        maxY - (y > 0 ? y : 0.0),
                        maxZ - (z > 0 ? z : 0.0)
                );
                result[0] = VoxelShapes.combine(shrunk, result[0], BooleanBiFunction.OR);
            }
        });
        return result[0];
    }
}
