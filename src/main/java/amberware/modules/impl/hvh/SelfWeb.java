package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

public class SelfWeb extends ModuleStructure {
    private final SliderSettings enemyRange = new SliderSettings("Enemy Range", "How close an enemy has to be before it webs you").range(1f, 8f).setValue(3f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards the block before placing it").setValue(true);

    public SelfWeb() {
        super("SelfWeb", "Places a cobweb at your feet when an enemy is close", ModuleCategory.HVH);
        setSection("Defence");
        settings(enemyRange, switchBack, rotate);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (HvhUtil.nearestEnemy(enemyRange.getValue()) == null) return;

        BlockPos feet = mc.player.getBlockPos();
        if (mc.world.getBlockState(feet).isOf(Blocks.COBWEB)) return;
        if (!mc.world.getBlockState(feet).isReplaceable() || HvhUtil.placeSide(feet) == null) return;

        int slot = HvhUtil.findHotbar(Items.COBWEB);
        if (slot == -1) return;

        int previous = HvhUtil.selectedSlot();
        HvhUtil.select(slot);
        HvhUtil.place(feet, Hand.MAIN_HAND, rotate.isValue());
        if (switchBack.isValue()) HvhUtil.select(previous);
    }
}
