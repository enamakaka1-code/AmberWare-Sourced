package amberware.modules.impl.movement.noslow.modes.slowness;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.Identifier;

public class NoSlowSlowness extends ToggleGroup {
    private static final Identifier SLOWNESS_MODIFIER = Identifier.of("effect.slowness");

    private final SliderSettings multiplier = setting(new SliderSettings("Per Level Multiplier",
            "Speed lost per Slowness level (vanilla 0.15, 0 = no slowdown).").range(0f, 0.15f).setValue(0f));

    public NoSlowSlowness(LbModule module) {
        super(module, "Slowness", "Weakens the Slowness potion effect.", true);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        setSlownessMultiplier(multiplier.getValue());
    }

    private void setSlownessMultiplier(float multiplier) {
        if (mc.player == null) return;
        StatusEffectInstance slowness = mc.player.getStatusEffect(StatusEffects.SLOWNESS);
        if (slowness == null) return;
        EntityAttributeInstance speed = mc.player.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED);
        if (speed == null) return;

        speed.updateModifier(new EntityAttributeModifier(
                SLOWNESS_MODIFIER,
                -multiplier * (slowness.getAmplifier() + 1.0),
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        ));
    }

    @Override
    public void disable() {
        setSlownessMultiplier(0.15f);
    }
}
