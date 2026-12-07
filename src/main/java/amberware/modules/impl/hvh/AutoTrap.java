package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class AutoTrap extends ModuleStructure {
    private final SliderSettings targetRange = new SliderSettings("Target Range", "How close an enemy has to be").range(2f, 8f).setValue(5f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(4.5f);
    private final SliderSettings blocksPerTick = new SliderSettings("Blocks Per Tick", "How many blocks it may place each tick").range(1, 8).setValue(3f);
    private final BooleanSetting feet = new BooleanSetting("Feet", "Also blocks the sides of their feet, not only their head").setValue(true);
    private final BooleanSetting roof = new BooleanSetting("Roof", "Places a block above their head").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    public AutoTrap() {
        super("AutoTrap", "Traps the nearest enemy in obsidian", ModuleCategory.HVH);
        setSection("Crystal");
        settings(targetRange, placeRange, blocksPerTick, feet, roof, switchBack, rotate);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;

        PlayerEntity target = HvhUtil.nearestEnemy(targetRange.getValue());
        if (target == null) return;

        int slot = HvhUtil.findHotbar(Items.OBSIDIAN, Items.CRYING_OBSIDIAN);
        if (slot == -1) return;

        Set<BlockPos> body = HvhUtil.feetBlocks(target);
        List<BlockPos> wanted = new ArrayList<>();
        if (feet.isValue()) wanted.addAll(HvhUtil.ringAround(body));
        for (BlockPos pos : HvhUtil.ringAround(body)) wanted.add(pos.up());
        if (roof.isValue()) {
            for (BlockPos pos : body) wanted.add(pos.up(2));
        }

        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        int placed = 0;
        for (BlockPos pos : wanted) {
            if (placed >= blocksPerTick.getInt()) break;
            if (!HvhUtil.inReach(pos, placeRange.getValue()) || !HvhUtil.canPlace(pos) || HvhUtil.placeSide(pos) == null) continue;

            HvhUtil.select(slot);
            switched = true;
            if (HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue())) placed++;
        }

        if (switchBack.isValue() && switched) HvhUtil.select(previous);
    }
}
