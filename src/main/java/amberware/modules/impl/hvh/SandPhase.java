package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.lb.LbChat;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

public class SandPhase extends ModuleStructure {
    private final BooleanSetting rotate = new BooleanSetting("Rotate",
            "Looks at the spot while placing (server-side only)").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back",
            "Goes back to the slot you were holding after placing").setValue(true);

    public SandPhase() {
        super("SandPhase", "Drops sand on your head to clip you into a block", ModuleCategory.HVH);
        setSection("Movement");
        settings(rotate, switchBack);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        placeSand();
        setState(false);
    }

    private void placeSand() {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null) return;

        int slot = HvhUtil.findHotbar(Items.SAND, Items.RED_SAND, Items.GRAVEL,
                Items.WHITE_CONCRETE_POWDER, Items.ORANGE_CONCRETE_POWDER, Items.MAGENTA_CONCRETE_POWDER,
                Items.LIGHT_BLUE_CONCRETE_POWDER, Items.YELLOW_CONCRETE_POWDER, Items.LIME_CONCRETE_POWDER,
                Items.PINK_CONCRETE_POWDER, Items.GRAY_CONCRETE_POWDER, Items.LIGHT_GRAY_CONCRETE_POWDER,
                Items.CYAN_CONCRETE_POWDER, Items.PURPLE_CONCRETE_POWDER, Items.BLUE_CONCRETE_POWDER,
                Items.BROWN_CONCRETE_POWDER, Items.GREEN_CONCRETE_POWDER, Items.RED_CONCRETE_POWDER,
                Items.BLACK_CONCRETE_POWDER);
        if (slot == -1) {
            LbChat.chat("SandPhase: no sand, gravel or concrete powder in your hotbar.");
            return;
        }

        BlockPos above = player.getBlockPos().up(2);
        if (!HvhUtil.canPlace(above)) {
            LbChat.chat("SandPhase: the block above your head isn't free.");
            return;
        }
        if (HvhUtil.placeSide(above) == null) {
            LbChat.chat("SandPhase: nothing next to the block above your head to place against.");
            return;
        }

        int previous = HvhUtil.selectedSlot();
        HvhUtil.select(slot);
        HvhUtil.place(above, Hand.MAIN_HAND, rotate.isValue());
        if (switchBack.isValue()) HvhUtil.select(previous);
    }
}
