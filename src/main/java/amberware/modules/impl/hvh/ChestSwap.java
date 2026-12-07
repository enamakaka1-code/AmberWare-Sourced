package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.lb.LbChat;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

import java.util.List;

public class ChestSwap extends ModuleStructure {
    private static final int CHEST_SCREEN_SLOT = 6;
    private static final List<Item> CHESTPLATES = List.of(Items.NETHERITE_CHESTPLATE, Items.DIAMOND_CHESTPLATE,
            Items.IRON_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE, Items.COPPER_CHESTPLATE, Items.GOLDEN_CHESTPLATE,
            Items.LEATHER_CHESTPLATE);

    public ChestSwap() {
        super("ChestSwap", "Swaps between your elytra and best chestplate, then turns off", ModuleCategory.HVH);
        setSection("Flight");
    }

    @EventHandler
    public void onTick(TickEvent event) {
        swap();
        setState(false);
    }

    private void swap() {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.interactionManager == null) return;
        if (player.currentScreenHandler != player.playerScreenHandler || !player.currentScreenHandler.getCursorStack().isEmpty()) {
            LbChat.chat("ChestSwap: close any open container first.");
            return;
        }

        boolean wearingElytra = isElytra(player.getEquippedStack(EquipmentSlot.CHEST));
        int slot = wearingElytra ? bestChestplate(player) : bestElytra(player);
        if (slot == -1) {
            LbChat.chat(wearingElytra ? "ChestSwap: no chestplate in your inventory." : "ChestSwap: no elytra in your inventory.");
            return;
        }

        int screenSlot = slot < 9 ? slot + 36 : slot;
        int syncId = player.playerScreenHandler.syncId;
        mc.interactionManager.clickSlot(syncId, screenSlot, 0, SlotActionType.PICKUP, player);
        mc.interactionManager.clickSlot(syncId, CHEST_SCREEN_SLOT, 0, SlotActionType.PICKUP, player);
        if (!player.currentScreenHandler.getCursorStack().isEmpty()) {
            mc.interactionManager.clickSlot(syncId, screenSlot, 0, SlotActionType.PICKUP, player);
        }
    }

    private static int bestChestplate(ClientPlayerEntity player) {
        int best = -1;
        int bestRank = Integer.MAX_VALUE;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isEmpty() || isElytra(stack)) continue;
            EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
            if (equippable == null || equippable.slot() != EquipmentSlot.CHEST) continue;
            int rank = CHESTPLATES.indexOf(stack.getItem());
            if (rank == -1) rank = CHESTPLATES.size();
            if (rank < bestRank) {
                bestRank = rank;
                best = i;
            }
        }
        return best;
    }

    private static int bestElytra(ClientPlayerEntity player) {
        int best = -1;
        int bestUses = 1;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!isElytra(stack)) continue;
            int uses = stack.isDamageable() ? stack.getMaxDamage() - stack.getDamage() : Integer.MAX_VALUE;
            if (uses > bestUses) {
                bestUses = uses;
                best = i;
            }
        }
        return best;
    }

    private static boolean isElytra(ItemStack stack) {
        return !stack.isEmpty() && stack.get(DataComponentTypes.GLIDER) != null;
    }
}
