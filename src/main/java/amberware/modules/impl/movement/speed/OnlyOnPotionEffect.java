package amberware.modules.impl.movement.speed;

import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;

public final class OnlyOnPotionEffect extends ToggleGroup {
    public final ModeGroup potionEffects;
    public final SpeedModeGroup modes;

    OnlyOnPotionEffect(Speed speed) {
        super(speed, "Only On Potion Effect", "Uses a separate speed mode while you have certain potion effects.", false);
        potionEffects = new ModeGroup(speed, this, "Potion Effect", "Which effects switch to the potion speed mode.", "Speed");
        new PotionEffectChoices.SpeedPotionEffectMode(potionEffects);
        new PotionEffectChoices.SlownessPotionEffectMode(potionEffects);
        new PotionEffectChoices.BothEffectsMode(potionEffects);
        modes = new SpeedModeGroup(speed, this, "Potion ", "Speed mode used while the potion check passes.", () -> true);
        Speed.initializeSpeeds(modes);
    }

    public boolean checkPotionEffects() {
        return potionEffects.getActiveMode() instanceof PotionEffectChoices.PotionEffectMode mode && mode.checkPotionEffects();
    }

    @Override
    protected boolean selected() {
        return enabled() && checkPotionEffects();
    }

    @Override
    public boolean settingsVisible() {
        return enabled();
    }
}
