package amberware.modules.impl.movement.speed.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbSequence;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PiercingWeaponComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Hand;

import java.util.concurrent.ThreadLocalRandom;

public class SpeedPiercingAttack extends SpeedBHopBase {
    private final SliderSettings minHoldTime = setting(new SliderSettings(n("Min Hold Time"), "Shortest time (ticks) to hold the spear before switching back.")
            .range(1, 20).setValue(1));
    private final SliderSettings maxHoldTime = setting(new SliderSettings(n("Max Hold Time"), "Longest time (ticks) to hold the spear before switching back.")
            .range(1, 20).setValue(1));
    private final BooleanSetting onGround = setting(new BooleanSetting(n("Lunge On Ground"), "Also lunges while standing on the ground.")
            .setValue(true));
    private final BooleanSetting ignoreHunger = setting(new BooleanSetting(n("Ignore Hunger"), "Lunges even when your hunger is too low for it.")
            .setValue(false));
    private final BooleanSetting waitForCooldown = setting(new BooleanSetting(n("Wait For Cooldown"), "Waits for the spear's attack cooldown between lunges.")
            .setValue(true));
    private final SliderSettings minimumDurability = setting(new SliderSettings(n("Minimum Durability"), "Skips spears with less durability than this.")
            .range(0, 20).setValue(1));

    private int previousSlot = -1;
    private int resetTicks;

    public SpeedPiercingAttack(ModeGroup group) {
        super(group, "PiercingAttack");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @Override
    public void enable() {
        LbSequence.start(this, s -> {
            while (true) {
                lunge(s);
                s.waitTicks(1);
            }
        });
    }

    @Override
    public void disable() {
        resetSlot();
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (resetTicks > 0 && --resetTicks == 0) resetSlot();
    }

    private void resetSlot() {
        if (previousSlot != -1 && mc.player != null) mc.player.getInventory().setSelectedSlot(previousSlot);
        previousSlot = -1;
        resetTicks = 0;
    }

    private void lunge(LbSequence s) {
        var player = mc.player;
        if (!onGround.isValue() && player.isOnGround() || player.isSpectator()
                || !ignoreHunger.isValue() && player.getHungerManager().getFoodLevel() < 6) {
            return;
        }

        RegistryEntry<Enchantment> lunge = mc.world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.LUNGE);

        int bestSlot = -1;
        int bestLunge = 0;
        double bestSpeed = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.get(DataComponentTypes.PIERCING_WEAPON) == null) continue;
            if (!stack.isItemEnabled(mc.world.getEnabledFeatures())) continue;
            if (player.isBelowMinimumAttackCharge(stack, 0)) continue;
            int lungeLevel = EnchantmentHelper.getLevel(lunge, stack);
            if (lungeLevel <= 0) continue;
            if (stack.getMaxDamage() - stack.getDamage() < minimumDurability.getInt()) continue;

            double attackSpeed = SpeedUtil.attackSpeed(stack);
            if (bestSlot == -1 || lungeLevel > bestLunge || lungeLevel == bestLunge && attackSpeed > bestSpeed) {
                bestSlot = slot;
                bestLunge = lungeLevel;
                bestSpeed = attackSpeed;
            }
        }
        if (bestSlot == -1) return;

        ItemStack stack = player.getInventory().getStack(bestSlot);
        PiercingWeaponComponent piercingWeapon = stack.get(DataComponentTypes.PIERCING_WEAPON);

        int min = minHoldTime.getInt();
        int max = Math.max(min, maxHoldTime.getInt());
        if (previousSlot == -1) previousSlot = player.getInventory().getSelectedSlot();
        resetTicks = ThreadLocalRandom.current().nextInt(min, max + 1) + 1;
        player.getInventory().setSelectedSlot(bestSlot);

        mc.interactionManager.attackWithPiercingWeapon(piercingWeapon);
        player.swingHand(Hand.MAIN_HAND);

        if (waitForCooldown.isValue()) {
            s.waitTicks((int) Math.round(20.0 / SpeedUtil.attackSpeed(stack)));
        }
    }
}
