package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;

public class ElytraReplace extends ModuleStructure {
    private static final int CHEST_SCREEN_SLOT = 6;

    private final SliderSettings minDurability = new SliderSettings("Min Durability",
            "Swaps the elytra once it has this many uses left or fewer").range(1, 100).setValue(10);
    private final SliderSettings delay = new SliderSettings("Delay",
            "Ticks to wait between swaps").range(0, 40).setValue(5);

    private int cooldown;

    public ElytraReplace() {
        super("ElytraReplace", "Swaps in a fresh elytra when yours is about to break", ModuleCategory.HVH);
        setSection("Flight");
        settings(minDurability, delay);
    }

    @Override
    public void activate() {
        cooldown = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.interactionManager == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (player.currentScreenHandler != player.playerScreenHandler || !player.currentScreenHandler.getCursorStack().isEmpty()) return;

        ItemStack worn = player.getEquippedStack(EquipmentSlot.CHEST);
        if (!isElytra(worn) || usesLeft(worn) > minDurability.getInt()) return;

        int best = -1;
        int bestUses = minDurability.getInt();
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!isElytra(stack)) continue;
            int uses = usesLeft(stack);
            if (uses > bestUses) {
                bestUses = uses;
                best = i;
            }
        }
        if (best == -1) return;

        int screenSlot = best < 9 ? best + 36 : best;
        int syncId = player.playerScreenHandler.syncId;
        mc.interactionManager.clickSlot(syncId, screenSlot, 0, SlotActionType.PICKUP, player);
        mc.interactionManager.clickSlot(syncId, CHEST_SCREEN_SLOT, 0, SlotActionType.PICKUP, player);
        mc.interactionManager.clickSlot(syncId, screenSlot, 0, SlotActionType.PICKUP, player);
        cooldown = delay.getInt();
    }

    private static boolean isElytra(ItemStack stack) {
        return !stack.isEmpty() && stack.get(DataComponentTypes.GLIDER) != null;
    }

    private static int usesLeft(ItemStack stack) {
        return stack.isDamageable() ? stack.getMaxDamage() - stack.getDamage() : Integer.MAX_VALUE;
    }
}
