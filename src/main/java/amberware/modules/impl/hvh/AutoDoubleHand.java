package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;

public class AutoDoubleHand extends ModuleStructure {
    private final SliderSettings health = new SliderSettings("Health", "At this health and absorption or less it holds a totem").range(1f, 20f).setValue(6f);
    private final BooleanSetting crystalCheck = new BooleanSetting("Crystal Check", "Also holds a totem when a crystal is near and your health is below Crystal Health").setValue(true);
    private final SliderSettings crystalRange = new SliderSettings("Crystal Range", "How close a crystal has to be to count")
            .range(1f, 12f).setValue(6f).visible(crystalCheck::isValue);
    private final SliderSettings crystalHealth = new SliderSettings("Crystal Health", "Health and absorption at or below which a nearby crystal counts as deadly")
            .range(1f, 36f).setValue(12f).visible(crystalCheck::isValue);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had once you're safe again").setValue(true);

    private int previousSlot = -1;

    public AutoDoubleHand() {
        super("AutoDoubleHand", "Switches your main hand to a totem when you could die", ModuleCategory.HVH);
        setSection("Player");
        settings(health, crystalCheck, crystalRange, crystalHealth, switchBack);
    }

    @Override
    public void activate() {
        previousSlot = -1;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;

        if (inDanger()) {
            if (mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
            int slot = HvhUtil.findHotbar(Items.TOTEM_OF_UNDYING);
            if (slot == -1) return;
            if (previousSlot == -1) previousSlot = HvhUtil.selectedSlot();
            HvhUtil.select(slot);
        } else if (previousSlot != -1) {
            if (switchBack.isValue() && mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)) HvhUtil.select(previousSlot);
            previousSlot = -1;
        }
    }

    private boolean inDanger() {
        float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (hp <= health.getValue()) return true;
        if (!crystalCheck.isValue() || hp > crystalHealth.getValue()) return false;
        double range = crystalRange.getValue();
        return !mc.world.getEntitiesByClass(EndCrystalEntity.class, mc.player.getBoundingBox().expand(range),
                crystal -> crystal.isAlive() && crystal.squaredDistanceTo(mc.player) <= range * range).isEmpty();
    }
}
