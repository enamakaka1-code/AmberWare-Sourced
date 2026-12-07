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

public class SelfAnvil extends ModuleStructure {
    private final SliderSettings height = new SliderSettings("Height", "How many blocks above your head the anvil goes").range(1, 4).setValue(2f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(5f);
    private final BooleanSetting support = new BooleanSetting("Support", "Places an obsidian block to build the anvil against if needed").setValue(true);
    private final BooleanSetting autoDisable = new BooleanSetting("Auto Disable", "Turns itself off after dropping the anvil").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    public SelfAnvil() {
        super("SelfAnvil", "Drops an anvil on yourself to burrow into your feet block", ModuleCategory.HVH);
        setSection("Defence");
        settings(height, placeRange, support, autoDisable, switchBack, rotate);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (!mc.player.isOnGround()) return;

        BlockPos feet = mc.player.getBlockPos();
        if (!mc.world.getBlockState(feet).isReplaceable()) {
            if (autoDisable.isValue()) setState(false);
            return;
        }

        BlockPos head = feet.up();
        BlockPos pos = head.up(height.getInt());
        if (!HvhUtil.inReach(pos, placeRange.getValue())) return;
        if (!HvhW2Util.columnAir(head.up(), pos) || !HvhUtil.canPlace(pos)) return;

        int anvilSlot = HvhUtil.findHotbar(Items.ANVIL, Items.CHIPPED_ANVIL, Items.DAMAGED_ANVIL);
        if (anvilSlot == -1) return;
        int supportSlot = support.isValue() ? HvhUtil.findHotbar(Items.OBSIDIAN, Items.CRYING_OBSIDIAN) : -1;

        int previous = HvhUtil.selectedSlot();
        boolean placed = false;
        if (HvhW2Util.ensureSupport(pos, supportSlot, placeRange.getValue(), rotate.isValue()) && HvhUtil.placeSide(pos) != null) {
            HvhUtil.select(anvilSlot);
            placed = HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue());
        }
        if (switchBack.isValue()) HvhUtil.select(previous);
        if (placed && autoDisable.isValue()) setState(false);
    }
}
