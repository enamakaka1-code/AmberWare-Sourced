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
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public class AnvilAura extends ModuleStructure {
    private final SliderSettings targetRange = new SliderSettings("Target Range", "How close an enemy has to be").range(2f, 8f).setValue(5f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(5f);
    private final SliderSettings height = new SliderSettings("Height", "How many blocks above their head the anvil goes (higher hits harder)").range(2, 4).setValue(3f);
    private final BooleanSetting onlyTrapped = new BooleanSetting("Only Trapped", "Only drops when blocks surround their head, so they can't step aside").setValue(true);
    private final BooleanSetting support = new BooleanSetting("Support", "Places an obsidian block to build the anvil against if needed").setValue(true);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait after dropping one").range(0, 40).setValue(10f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    private int cooldown;

    public AnvilAura() {
        super("AnvilAura", "Drops anvils on a trapped enemy's head", ModuleCategory.HVH);
        setSection("Kills");
        settings(targetRange, placeRange, height, onlyTrapped, support, delay, switchBack, rotate);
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

        BlockPos head = target.getBlockPos().up();
        if (onlyTrapped.isValue() && !HvhW2Util.ringSolid(head)) return;
        if (anvilAbove(target, head)) return;

        int anvilSlot = HvhUtil.findHotbar(Items.ANVIL, Items.CHIPPED_ANVIL, Items.DAMAGED_ANVIL);
        if (anvilSlot == -1) return;
        int supportSlot = support.isValue() ? HvhUtil.findHotbar(Items.OBSIDIAN, Items.CRYING_OBSIDIAN) : -1;

        int preferred = height.getInt();
        int[] order = {preferred, 4, 3, 2};
        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        try {
            for (int h : order) {
                if (h < 2 || h > 4) continue;
                BlockPos pos = head.up(h);
                if (!HvhUtil.inReach(pos, placeRange.getValue())) continue;
                if (!HvhW2Util.columnAir(head.up(), pos)) continue;
                if (!HvhUtil.canPlace(pos)) continue;

                switched = true;
                if (!HvhW2Util.ensureSupport(pos, supportSlot, placeRange.getValue(), rotate.isValue())) continue;
                if (HvhUtil.placeSide(pos) == null) continue;

                HvhUtil.select(anvilSlot);
                if (HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue())) {
                    cooldown = delay.getInt();
                    return;
                }
            }
        } finally {
            if (switchBack.isValue() && switched) HvhUtil.select(previous);
        }
    }

    private boolean anvilAbove(PlayerEntity target, BlockPos head) {
        for (int i = 1; i <= 5; i++) {
            if (mc.world.getBlockState(head.up(i)).getBlock() instanceof AnvilBlock) return true;
        }
        Box box = target.getBoundingBox();
        Box column = new Box(box.minX, box.maxY - 0.5, box.minZ, box.maxX, box.maxY + 6, box.maxZ);
        for (FallingBlockEntity falling : mc.world.getEntitiesByClass(FallingBlockEntity.class, column, Entity::isAlive)) {
            if (falling.getBlockState().getBlock() instanceof AnvilBlock) return true;
        }
        return false;
    }
}
