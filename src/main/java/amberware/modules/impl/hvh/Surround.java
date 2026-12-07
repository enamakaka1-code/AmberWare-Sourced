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
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class Surround extends ModuleStructure {
    private final SliderSettings blocksPerTick = new SliderSettings("Blocks Per Tick", "How many blocks it may place each tick").range(1, 8).setValue(4f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(4.5f);
    private final BooleanSetting breakCrystals = new BooleanSetting("Break Crystals", "Hits crystals that are in a spot it wants to fill").setValue(true);
    private final BooleanSetting floor = new BooleanSetting("Floor", "Also fills the block under your feet if it's missing").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    public Surround() {
        super("Surround", "Keeps obsidian around your feet", ModuleCategory.HVH);
        setSection("Crystal");
        settings(blocksPerTick, placeRange, breakCrystals, floor, switchBack, rotate);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (!mc.player.isOnGround()) return;

        int slot = HvhUtil.findHotbar(Items.OBSIDIAN, Items.CRYING_OBSIDIAN, Items.ENDER_CHEST);
        if (slot == -1) return;

        Set<BlockPos> feet = HvhUtil.feetBlocks(mc.player);
        List<BlockPos> wanted = new ArrayList<>();
        if (floor.isValue()) {
            for (BlockPos pos : feet) wanted.add(pos.down());
        }
        for (BlockPos pos : HvhUtil.ringAround(feet)) {
            if (!mc.world.getBlockState(pos).isReplaceable()) continue;
            if (HvhUtil.placeSide(pos) == null) wanted.add(pos.down());
            wanted.add(pos);
        }

        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        int placed = 0;
        for (BlockPos pos : wanted) {
            if (placed >= blocksPerTick.getInt()) break;
            if (!mc.world.getBlockState(pos).isReplaceable() || !HvhUtil.inReach(pos, placeRange.getValue())) continue;
            if (breakCrystals.isValue()) HvhUtil.breakCrystals(new Box(pos), rotate.isValue());
            if (!HvhUtil.canPlace(pos) || HvhUtil.placeSide(pos) == null) continue;

            HvhUtil.select(slot);
            switched = true;
            if (HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue())) placed++;
        }

        if (switchBack.isValue() && switched) HvhUtil.select(previous);
    }
}
