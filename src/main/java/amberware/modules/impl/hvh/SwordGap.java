package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;

public class SwordGap extends ModuleStructure {
    private final SliderSettings health = new SliderSettings("Health", "Only eats while your health plus absorption is below this")
            .range(1f, 40f).setValue(20f);
    private final BooleanSetting preferEnchanted = new BooleanSetting("Prefer Enchanted", "Eats enchanted golden apples before normal ones").setValue(false);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to your sword when you're done eating").setValue(true);

    private int previousSlot = -1;
    private int appleSlot = -1;

    public SwordGap() {
        super("SwordGap", "Eats a golden apple when you right click with a sword", ModuleCategory.HVH);
        setSection("Melee");
        settings(health, preferEnchanted, switchBack);
    }

    @Override
    public void activate() {
        previousSlot = -1;
        appleSlot = -1;
    }

    @Override
    public void deactivate() {
        finish();
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.interactionManager == null) return;
        boolean holdingUse = mc.options.useKey.isPressed() && mc.currentScreen == null;

        if (appleSlot != -1) {
            if (HvhUtil.selectedSlot() != appleSlot) {
                previousSlot = -1;
                appleSlot = -1;
                return;
            }
            if (mc.player.isUsingItem() && holdingUse) return;
            if (!holdingUse || !isApple(mc.player.getMainHandStack()) || !lowHealth()) finish();
            return;
        }

        if (!holdingUse || !lowHealth() || mc.player.isUsingItem()) return;
        if (!mc.player.getMainHandStack().isIn(ItemTags.SWORDS)) return;

        int slot = preferEnchanted.isValue()
                ? HvhUtil.findHotbar(Items.ENCHANTED_GOLDEN_APPLE, Items.GOLDEN_APPLE)
                : HvhUtil.findHotbar(Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE);
        if (slot == -1) return;

        previousSlot = HvhUtil.selectedSlot();
        appleSlot = slot;
        HvhUtil.select(slot);
    }

    private void finish() {
        if (appleSlot != -1 && previousSlot != -1 && switchBack.isValue() && mc.player != null
                && HvhUtil.selectedSlot() == appleSlot) {
            HvhUtil.select(previousSlot);
        }
        previousSlot = -1;
        appleSlot = -1;
    }

    private boolean lowHealth() {
        return mc.player.getHealth() + mc.player.getAbsorptionAmount() < health.getValue();
    }

    private static boolean isApple(ItemStack stack) {
        return stack.isOf(Items.GOLDEN_APPLE) || stack.isOf(Items.ENCHANTED_GOLDEN_APPLE);
    }
}
