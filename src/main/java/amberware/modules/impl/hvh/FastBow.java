package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.item.BowItem;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

public class FastBow extends ModuleStructure {
    private final SliderSettings chargeTicks = new SliderSettings("Charge Ticks", "How many ticks to draw before letting go").range(1, 20).setValue(3f);
    private final BooleanSetting fullCharge = new BooleanSetting("Full Charge", "Waits for a fully drawn bow instead of the tick count").setValue(false);
    private final BooleanSetting instantRedraw = new BooleanSetting("Instant Redraw", "Starts drawing the next arrow the same tick, skipping the use delay").setValue(true);

    public FastBow() {
        super("FastBow", "Fires your bow automatically while you hold right click", ModuleCategory.HVH);
        setSection("Kills");
        settings(chargeTicks, fullCharge, instantRedraw);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (!mc.options.useKey.isPressed()) return;
        if (!mc.player.isUsingItem() || !mc.player.getActiveItem().isOf(Items.BOW)) return;

        int used = mc.player.getItemUseTime();
        boolean ready = fullCharge.isValue() ? BowItem.getPullProgress(used) >= 1f : used >= chargeTicks.getInt();
        if (!ready) return;

        Hand hand = mc.player.getActiveHand();
        mc.interactionManager.stopUsingItem(mc.player);
        if (instantRedraw.isValue()) mc.interactionManager.interactItem(mc.player, hand);
    }
}
