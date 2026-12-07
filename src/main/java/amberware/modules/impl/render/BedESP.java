package amberware.modules.impl.render;

import lombok.Getter;
import net.minecraft.block.entity.BedBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.util.render.Render3D;

import java.awt.*;
import java.util.Map;

@Getter
public class BedESP extends ModuleStructure {
    private final BooleanSetting tracer = new BooleanSetting("Draw Tracer Line", "Draw Tracer Line").setValue(true);
    private final ColorSetting color = new ColorSetting("Bed Color", "Bed Color").value(new Color(255, 105, 180, 255).getRGB());

    public BedESP() {
        super("BedESP", "Draws outline / box around beds", ModuleCategory.RENDER);
        settings(tracer, color);
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        if (!state || mc.world == null || mc.player == null) return;

        BlockPos playerPos = mc.player.getBlockPos();
        int chunkRange = 4;
        Vec3d eyePos = mc.player.getEyePos();

        for (int x = -chunkRange; x <= chunkRange; x++) {
            for (int z = -chunkRange; z <= chunkRange; z++) {
                int chunkX = (playerPos.getX() >> 4) + x;
                int chunkZ = (playerPos.getZ() >> 4) + z;

                if (!mc.world.getChunkManager().isChunkLoaded(chunkX, chunkZ)) continue;
                var chunk = mc.world.getChunkManager().getWorldChunk(chunkX, chunkZ);
                if (chunk == null) continue;

                Map<BlockPos, BlockEntity> blockEntities = chunk.getBlockEntities();
                for (Map.Entry<BlockPos, BlockEntity> entry : blockEntities.entrySet()) {
                    BlockPos pos = entry.getKey();
                    BlockEntity entity = entry.getValue();

                    if (entity instanceof BedBlockEntity) {
                        int c = color.getColor();
                        Box box = new Box(pos);
                        Render3D.drawBox(box, c, 1.5f, true, true, false);

                        if (tracer.isValue()) {
                            Vec3d targetCenter = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                            Render3D.drawLine(eyePos, targetCenter, c, 1.5f, false);
                        }
                    }
                }
            }
        }
    }
}
