package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Set;

public class AntiBed extends ModuleStructure {
    private final SliderSettings enemyRange = new SliderSettings("Enemy Range", "How close an enemy has to be before it blocks").range(2f, 12f).setValue(8f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(4.5f);
    private final SliderSettings blocksPerTick = new SliderSettings("Blocks Per Tick", "How many blocks it may place each tick").range(1, 4).setValue(2f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    public AntiBed() {
        super("AntiBed", "Blocks the spots by your head where a bed could go", ModuleCategory.HVH);
        setSection("Defence");
        settings(enemyRange, placeRange, blocksPerTick, switchBack, rotate);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (mc.world.getRegistryKey() == World.OVERWORLD) return;
        if (HvhUtil.nearestEnemy(enemyRange.getValue()) == null) return;

        int slot = HvhUtil.findHotbar(Items.OBSIDIAN, Items.CRYING_OBSIDIAN);
        if (slot == -1) return;

        Set<BlockPos> feet = HvhUtil.feetBlocks(mc.player);
        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        int placed = 0;
        for (BlockPos side : HvhUtil.ringAround(feet)) {
            if (placed >= blocksPerTick.getInt()) break;
            BlockPos pos = side.up();
            if (!HvhUtil.inReach(pos, placeRange.getValue()) || !HvhUtil.canPlace(pos) || HvhUtil.placeSide(pos) == null) continue;

            HvhUtil.select(slot);
            switched = true;
            if (HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue())) placed++;
        }

        if (switchBack.isValue() && switched) HvhUtil.select(previous);
    }
}
