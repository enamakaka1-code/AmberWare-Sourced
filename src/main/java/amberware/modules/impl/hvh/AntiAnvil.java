package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.AnvilBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public class AntiAnvil extends ModuleStructure {
    private final SliderSettings checkHeight = new SliderSettings("Check Height", "How many blocks above your head it looks for anvils").range(2, 12).setValue(6f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards the block before placing it").setValue(true);

    public AntiAnvil() {
        super("AntiAnvil", "Blocks anvils dropped on your head", ModuleCategory.HVH);
        setSection("Defence");
        settings(checkHeight, switchBack, rotate);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;

        BlockPos head = mc.player.getBlockPos().up();
        BlockPos guard = head.up();
        if (!mc.world.getBlockState(guard).isReplaceable()) return;
        if (!anvilAbove(head)) return;
        if (HvhUtil.placeSide(guard) == null) return;

        int slot = HvhUtil.findHotbar(Items.OBSIDIAN, Items.CRYING_OBSIDIAN, Items.ENDER_CHEST);
        if (slot == -1) return;

        int previous = HvhUtil.selectedSlot();
        HvhUtil.select(slot);
        HvhUtil.place(guard, Hand.MAIN_HAND, rotate.isValue());
        if (switchBack.isValue()) HvhUtil.select(previous);
    }

    private boolean anvilAbove(BlockPos head) {
        int height = checkHeight.getInt();
        for (int i = 2; i <= height; i++) {
            if (mc.world.getBlockState(head.up(i)).getBlock() instanceof AnvilBlock) return true;
        }
        Box player = mc.player.getBoundingBox();
        Box column = new Box(player.minX, player.maxY, player.minZ, player.maxX, player.maxY + height + 1, player.maxZ);
        for (FallingBlockEntity falling : mc.world.getEntitiesByClass(FallingBlockEntity.class, column, Entity::isAlive)) {
            if (falling.getBlockState().getBlock() instanceof AnvilBlock) return true;
        }
        return false;
    }
}
