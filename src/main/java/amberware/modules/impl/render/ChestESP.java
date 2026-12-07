package amberware.modules.impl.render;

import lombok.Getter;
import net.minecraft.block.entity.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.util.render.Render3D;

import java.awt.*;
import java.util.Map;

@Getter
public class ChestESP extends ModuleStructure {
    private final SelectSetting mode = new SelectSetting("ESP Mode", "ESP Mode").value("Box", "Outline", "2D").selected("Box");
    private final BooleanSetting trapped = new BooleanSetting("Highlight Trapped Chests", "Highlight Trapped Chests").setValue(true);
    private final ColorSetting chestColor = new ColorSetting("Chest Color", "Color for normal chests").value(new Color(255, 215, 0, 255).getRGB());
    private final ColorSetting enderColor = new ColorSetting("Ender Chest Color", "Color for ender chests").value(new Color(160, 32, 240, 255).getRGB());
    private final ColorSetting shulkerColor = new ColorSetting("Shulker Color", "Color for shulker boxes").value(new Color(0, 255, 255, 255).getRGB());
    private final ColorSetting trappedColor = new ColorSetting("Trapped Chest Color", "Color for trapped chests").value(new Color(255, 50, 50, 255).getRGB()).visible(trapped::isValue);

    public ChestESP() {
        super("ChestESP", "Highlights chests through walls", ModuleCategory.RENDER);
        settings(mode, trapped, chestColor, enderColor, shulkerColor, trappedColor);
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        if (!state || mc.world == null || mc.player == null) return;

        BlockPos playerPos = mc.player.getBlockPos();
        int chunkRange = 4;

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

                    int color = 0;
                    if (entity instanceof EnderChestBlockEntity) {
                        color = enderColor.getColor();
                    } else if (entity instanceof TrappedChestBlockEntity && trapped.isValue()) {
                        color = trappedColor.getColor();
                    } else if (entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity) {
                        color = chestColor.getColor();
                    } else if (entity instanceof ShulkerBoxBlockEntity) {
                        color = shulkerColor.getColor();
                    }

                    if (color != 0) {
                        Box box = new Box(pos);
                        boolean outline = mode.isSelected("Outline") || mode.isSelected("Box");
                        boolean fill = mode.isSelected("Box");
                        Render3D.drawBox(box, color, 1.5f, outline, fill, false);
                    }
                }
            }
        }
    }
}
