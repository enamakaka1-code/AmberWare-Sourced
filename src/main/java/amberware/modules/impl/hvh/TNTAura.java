package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;

public class TNTAura extends ModuleStructure {
    private final SliderSettings targetRange = new SliderSettings("Target Range", "How close an enemy has to be").range(2f, 8f).setValue(5f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(4.5f);
    private final BooleanSetting onlyTrapped = new BooleanSetting("Only Trapped", "Only goes off when the target's head is boxed in").setValue(true);
    private final BooleanSetting sides = new BooleanSetting("Sides", "Also tries free spots next to the target's head, not only above it").setValue(true);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait after lighting one before placing the next").range(0, 60).setValue(10f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before using it").setValue(true);

    private int cooldown;

    public TNTAura() {
        super("TNTAura", "Places and lights TNT on a trapped enemy", ModuleCategory.HVH);
        setSection("Kills");
        settings(targetRange, placeRange, onlyTrapped, sides, delay, switchBack, rotate);
    }

    @Override
    public void activate() {
        cooldown = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        PlayerEntity target = HvhUtil.nearestEnemy(targetRange.getValue());
        if (target == null) return;

        int tntSlot = HvhUtil.findHotbar(Items.TNT);
        int fireSlot = HvhUtil.findHotbar(Items.FLINT_AND_STEEL, Items.FIRE_CHARGE);
        if (fireSlot == -1) return;

        if (!mc.world.getEntitiesByClass(TntEntity.class, target.getBoundingBox().expand(3), Entity::isAlive).isEmpty()) return;

        BlockPos head = target.getBlockPos().up();
        boolean roofed = !mc.world.getBlockState(head.up()).isReplaceable();
        if (onlyTrapped.isValue() && !roofed && !HvhW2Util.ringSolid(head)) return;

        List<BlockPos> spots = new ArrayList<>();
        spots.add(head.up());
        if (sides.isValue()) {
            for (Direction d : Direction.Type.HORIZONTAL) spots.add(head.offset(d));
        }
        spots.add(head.up(2));

        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        try {
            for (BlockPos pos : spots) {
                if (mc.world.getBlockState(pos).isOf(Blocks.TNT) && HvhUtil.inReach(pos, placeRange.getValue())) {
                    HvhUtil.select(fireSlot);
                    switched = true;
                    if (HvhW2Util.clickFacingFace(pos, Hand.MAIN_HAND, rotate.isValue())) cooldown = delay.getInt();
                    return;
                }
            }

            if (tntSlot == -1) return;
            for (BlockPos pos : spots) {
                if (!HvhUtil.inReach(pos, placeRange.getValue()) || !HvhUtil.canPlace(pos) || HvhUtil.placeSide(pos) == null) continue;

                HvhUtil.select(tntSlot);
                switched = true;
                if (!HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue())) continue;

                HvhUtil.select(fireSlot);
                HvhW2Util.clickFacingFace(pos, Hand.MAIN_HAND, rotate.isValue());
                cooldown = delay.getInt();
                return;
            }
        } finally {
            if (switchBack.isValue() && switched) HvhUtil.select(previous);
        }
    }
}
