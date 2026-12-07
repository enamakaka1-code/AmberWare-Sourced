package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ButtonSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.modules.module.setting.implement.TextSetting;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public class AutoRegear extends ModuleStructure {
    private static final int KIT_SIZE = 36;

    private final ButtonSetting saveKit = new ButtonSetting("Save Kit", "Remembers the item in each inventory slot as your kit")
            .setButtonName("Save")
            .setRunnable(this::saveKit);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks between refill steps").range(0, 10).setValue(1f);
    private final SliderSettings movesPerTick = new SliderSettings("Moves Per Step", "How many slots it refills per step").range(1, 9).setValue(3f);
    private final BooleanSetting autoClose = new BooleanSetting("Auto Close", "Closes the shulker once nothing more can be refilled").setValue(false);
    private final TextSetting kitData = new TextSetting("Kit Data", "Saved kit (set with Save Kit)").visible(() -> false);

    private final Item[] kit = new Item[KIT_SIZE];
    private String parsedFrom;
    private int cooldown;

    public AutoRegear() {
        super("AutoRegear", "Refills your inventory from shulker boxes to a saved kit", ModuleCategory.HVH);
        setSection("Player");
        kitData.setText("");
        settings(saveKit, delay, movesPerTick, autoClose, kitData);
    }

    @Override
    public void activate() {
        cooldown = 0;
    }

    private void saveKit() {
        if (mc.player == null) return;
        StringBuilder out = new StringBuilder();
        int saved = 0;
        for (int i = 0; i < KIT_SIZE; i++) {
            if (i > 0) out.append(',');
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            out.append(Registries.ITEM.getId(stack.getItem()));
            saved++;
        }
        kitData.setText(out.toString());
        parsedFrom = null;
        mc.player.sendMessage(Text.literal("[AutoRegear] Saved kit with " + saved + " items."), false);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.interactionManager == null) return;
        if (!(mc.player.currentScreenHandler instanceof ShulkerBoxScreenHandler handler)) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (!handler.getCursorStack().isEmpty()) return;
        parseKit();

        PlayerInventory inventory = mc.player.getInventory();
        int moves = 0;
        boolean anythingLeft = false;
        for (int i = 0; i < KIT_SIZE; i++) {
            Item wanted = kit[i];
            if (wanted == null) continue;
            ItemStack current = inventory.getStack(i);
            if (!current.isEmpty() && (!current.isOf(wanted) || current.getCount() >= current.getMaxCount())) continue;

            Slot target = playerSlot(handler, i);
            Slot source = boxSlot(handler, wanted, current);
            if (target == null || source == null) continue;
            if (moves >= movesPerTick.getInt()) {
                anythingLeft = true;
                break;
            }

            click(handler, source);
            click(handler, target);
            if (!handler.getCursorStack().isEmpty()) click(handler, source);
            moves++;
        }

        if (moves > 0) {
            cooldown = delay.getInt();
        } else if (!anythingLeft && autoClose.isValue()) {
            mc.player.closeHandledScreen();
        }
    }

    private void click(ScreenHandler handler, Slot slot) {
        mc.interactionManager.clickSlot(handler.syncId, slot.id, 0, SlotActionType.PICKUP, mc.player);
    }

    private Slot playerSlot(ScreenHandler handler, int index) {
        for (Slot slot : handler.slots) {
            if (slot.inventory == mc.player.getInventory() && slot.getIndex() == index) return slot;
        }
        return null;
    }

    private Slot boxSlot(ScreenHandler handler, Item wanted, ItemStack current) {
        for (Slot slot : handler.slots) {
            if (slot.inventory == mc.player.getInventory() || !slot.hasStack()) continue;
            ItemStack stack = slot.getStack();
            if (!stack.isOf(wanted)) continue;
            if (!current.isEmpty() && !ItemStack.areItemsAndComponentsEqual(stack, current)) continue;
            return slot;
        }
        return null;
    }

    private void parseKit() {
        String text = kitData.getText() == null ? "" : kitData.getText();
        if (text.equals(parsedFrom)) return;
        parsedFrom = text;
        String[] parts = text.split(",", -1);
        for (int i = 0; i < KIT_SIZE; i++) {
            kit[i] = null;
            if (i >= parts.length || parts[i].isBlank()) continue;
            Identifier id = Identifier.tryParse(parts[i].trim());
            if (id == null) continue;
            Item item = Registries.ITEM.get(id);
            if (item != Items.AIR) kit[i] = item;
        }
    }
}
