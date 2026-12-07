package amberware.modules.impl.combat;

import amberware.events.api.EventHandler;
import amberware.lb.event.LbClickTickEvent;
import amberware.mixin.KeyBindingClickAccessor;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;

public class StunSlam extends ModuleStructure {
    private final SelectSetting mode = new SelectSetting("Mode",
            "Instant = axe and mace in the same tick (the real stun slam, two hits in one tick can get flagged). Safe = "
                    + "real number keys and clicks, axe this tick and mace the next (needs a slower fall)")
            .value("Safe", "Instant").selected("Safe");
    private final BooleanSetting auto = new BooleanSetting("Auto",
            "Slams the moment they're under your crosshair and in reach while you fall. Off = only when you click")
            .setValue(true);
    private final BooleanSetting onlyShield = new BooleanSetting("Only Shielded",
            "Only when they block with a shield. Off = also against open targets (the axe hit then adds nothing)")
            .setValue(true);
    private final SliderSettings minFall = new SliderSettings("Min Fall",
            "How far you must have fallen (a smash needs over 1.5 blocks)").range(1.6f, 10.0f).setValue(2.0f);

    private Entity smashTarget;
    private int smashTicks;
    private boolean slammedThisFall;

    public StunSlam() {
        super("StunSlam", "Axe hit then mace smash on a shield", ModuleCategory.COMBAT);
        settings(mode, auto, onlyShield, minFall);
    }

    @Override
    public void activate() {
        reset();
    }

    @Override
    public void deactivate() {
        reset();
    }

    private void reset() {
        smashTarget = null;
        smashTicks = 0;
        slammedThisFall = false;
    }

    @EventHandler
    public void onClickTick(LbClickTickEvent event) {
        if (!state || mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (mc.player.isOnGround()) slammedThisFall = false;
        if (SimInput.botPlaying()) {
            smashTarget = null;
            return;
        }
        int axe = hotbarAxe(), mace = hotbarMace();

        if (smashTarget != null) {
            Entity target = smashTarget;
            if (++smashTicks > 3 || mace < 0 || !canSmash()) {
                smashTarget = null;
                if (mace >= 0) SimInput.select(mace);
                return;
            }
            if (crosshairEntity() != target) return;
            press(mc.options.hotbarKeys[mace]);
            press(mc.options.attackKey);
            smashTarget = null;
            return;
        }

        if (slammedThisFall || axe < 0 || mace < 0 || !canSmash()) return;
        if (!(crosshairEntity() instanceof LivingEntity target) || !(target instanceof PlayerEntity) || !target.isAlive()) return;
        if (onlyShield.isValue() && !target.isBlocking()) return;
        if (!SimInput.attackReady()) return;
        boolean clicked = SimInput.pending(mc.options.attackKey) > 0;
        if (!auto.isValue() && !clicked) return;
        if (clicked) clear(mc.options.attackKey);
        else if (SimInput.busy()) return;

        slammedThisFall = true;
        if (mode.isSelected("Instant")) {
            hit(axe, target);
            hit(mace, target);
        } else {
            press(mc.options.hotbarKeys[axe]);
            press(mc.options.attackKey);
            smashTarget = target;
            smashTicks = 0;
        }
    }

    private void hit(int slot, Entity target) {
        mc.player.getInventory().setSelectedSlot(slot);
        mc.interactionManager.attackEntity(mc.player, target);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private boolean canSmash() {
        return !mc.player.isOnGround() && !mc.player.isGliding() && mc.player.getVelocity().y < 0
                && mc.player.fallDistance >= minFall.getValue() && !mc.player.isTouchingWater();
    }

    private Entity crosshairEntity() {
        return mc.crosshairTarget instanceof EntityHitResult hit ? hit.getEntity() : null;
    }

    private int hotbarAxe() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isIn(ItemTags.AXES)) return i;
        }
        return -1;
    }

    private int hotbarMace() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.MACE)) return i;
        }
        return -1;
    }

    private static void press(KeyBinding key) {
        KeyBindingClickAccessor accessor = (KeyBindingClickAccessor) key;
        accessor.amberware$setTimesPressed(accessor.amberware$getTimesPressed() + 1);
    }

    private static void clear(KeyBinding key) {
        ((KeyBindingClickAccessor) key).amberware$setTimesPressed(0);
    }
}
