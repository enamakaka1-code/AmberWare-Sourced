package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.InteractEntityEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.ItemTags;

public class ShieldBreaker extends ModuleStructure {
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to your previous slot after the hit").setValue(true);

    private int previousSlot = -1;

    public ShieldBreaker() {
        super("ShieldBreaker", "Swaps to an axe for the hit when the target is shielding", ModuleCategory.HVH);
        setSection("Melee");
        settings(switchBack);
    }

    @Override
    public void activate() {
        previousSlot = -1;
    }

    @Override
    public void deactivate() {
        restore();
    }

    @EventHandler(Priority.LOWEST)
    public void onAttack(InteractEntityEvent event) {
        if (mc.player == null || event.isCancelled()) return;
        if (!(event.getEntity() instanceof LivingEntity target) || !target.isBlocking()) return;
        if (mc.player.getMainHandStack().isIn(ItemTags.AXES)) return;

        int axe = axeSlot();
        if (axe == -1) return;
        if (previousSlot == -1) previousSlot = HvhUtil.selectedSlot();
        HvhUtil.select(axe);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        restore();
    }

    private void restore() {
        if (previousSlot == -1) return;
        if (mc.player != null && switchBack.isValue()) HvhUtil.select(previousSlot);
        previousSlot = -1;
    }

    private int axeSlot() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isIn(ItemTags.AXES)) return i;
        }
        return -1;
    }
}
