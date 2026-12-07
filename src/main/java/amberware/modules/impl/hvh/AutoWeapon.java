package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.InteractEntityEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.ItemTags;

public class AutoWeapon extends ModuleStructure {
    private static final double BASE_DAMAGE = 1.0;
    private static final double BASE_SPEED = 4.0;

    private final SelectSetting mode = new SelectSetting("Mode", "Damage picks the hardest single hit, DPS also counts how fast the weapon recharges")
            .value("DPS", "Damage")
            .selected("DPS");
    private final BooleanSetting shieldAxe = new BooleanSetting("Axe vs Shield", "Picks an axe when the target is blocking with a shield").setValue(true);

    public AutoWeapon() {
        super("AutoWeapon", "Switches to your best hotbar weapon when you attack", ModuleCategory.HVH);
        setSection("Melee");
        settings(mode, shieldAxe);
    }

    @EventHandler(Priority.LOW)
    public void onAttack(InteractEntityEvent event) {
        if (mc.player == null || event.isCancelled()) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        if (mc.player.isUsingItem()) return;

        int slot = -1;
        if (shieldAxe.isValue() && target.isBlocking()) slot = bestSlot(true);
        if (slot == -1) slot = bestSlot(false);
        if (slot != -1 && slot != HvhUtil.selectedSlot()) HvhUtil.select(slot);
    }

    private int bestSlot(boolean axesOnly) {
        int best = -1;
        double bestScore = score(ItemStack.EMPTY);
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty() || (axesOnly && !stack.isIn(ItemTags.AXES))) continue;
            double s = score(stack);
            if (s > bestScore + 1.0E-4) {
                bestScore = s;
                best = i;
            }
        }
        int current = HvhUtil.selectedSlot();
        ItemStack held = mc.player.getInventory().getStack(current);
        if (best != -1 && !held.isEmpty() && (!axesOnly || held.isIn(ItemTags.AXES)) && score(held) >= bestScore - 1.0E-4) {
            return current;
        }
        return best;
    }

    private double score(ItemStack stack) {
        AttributeModifiersComponent modifiers = stack.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
        double damage = modifiers.applyOperations(EntityAttributes.ATTACK_DAMAGE, BASE_DAMAGE, EquipmentSlot.MAINHAND) + sharpnessBonus(stack);
        if (mode.isSelected("Damage")) return damage;
        double speed = modifiers.applyOperations(EntityAttributes.ATTACK_SPEED, BASE_SPEED, EquipmentSlot.MAINHAND);
        return damage * Math.max(speed, 0.1);
    }

    private static double sharpnessBonus(ItemStack stack) {
        for (RegistryEntry<Enchantment> entry : stack.getEnchantments().getEnchantments()) {
            if (entry.matchesKey(Enchantments.SHARPNESS)) {
                int level = stack.getEnchantments().getLevel(entry);
                return level > 0 ? 0.5 * level + 0.5 : 0;
            }
        }
        return 0;
    }
}
