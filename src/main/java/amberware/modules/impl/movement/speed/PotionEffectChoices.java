package amberware.modules.impl.movement.speed;

import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;

public final class PotionEffectChoices {
    private PotionEffectChoices() {
    }

    private static int level(RegistryEntry<StatusEffect> effect) {
        var player = MinecraftClient.getInstance().player;
        if (player == null) return 0;
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance == null ? 0 : instance.getAmplifier() + 1;
    }

    public abstract static class PotionEffectMode extends Mode {
        protected PotionEffectMode(ModeGroup group, String name) {
            super(group, name);
        }

        public abstract boolean checkPotionEffects();
    }

    public static final class SpeedPotionEffectMode extends PotionEffectMode {
        private final SliderSettings minLevel = setting(new SliderSettings("Speed Min Level", "Lowest Speed effect level that counts.")
                .range(0, 4).setValue(1));
        private final SliderSettings maxLevel = setting(new SliderSettings("Speed Max Level", "Highest Speed effect level that counts.")
                .range(0, 4).setValue(2));

        public SpeedPotionEffectMode(ModeGroup group) {
            super(group, "Speed");
        }

        @Override
        public boolean checkPotionEffects() {
            int level = level(StatusEffects.SPEED);
            return level >= minLevel.getInt() && level <= maxLevel.getInt();
        }
    }

    public static final class SlownessPotionEffectMode extends PotionEffectMode {
        private final SliderSettings minLevel = setting(new SliderSettings("Slowness Min Level", "Lowest Slowness effect level that counts.")
                .range(0, 4).setValue(1));
        private final SliderSettings maxLevel = setting(new SliderSettings("Slowness Max Level", "Highest Slowness effect level that counts.")
                .range(0, 4).setValue(2));

        public SlownessPotionEffectMode(ModeGroup group) {
            super(group, "Slowness");
        }

        @Override
        public boolean checkPotionEffects() {
            int level = level(StatusEffects.SLOWNESS);
            return level >= minLevel.getInt() && level <= maxLevel.getInt();
        }
    }

    public static final class BothEffectsMode extends PotionEffectMode {
        private final SliderSettings minBoost = setting(new SliderSettings("Min Potion Boost", "Lowest combined speed multiplier of your effects that counts.")
                .range(0.25f, 2f).setValue(1.15f));
        private final SliderSettings maxBoost = setting(new SliderSettings("Max Potion Boost", "Highest combined speed multiplier of your effects that counts.")
                .range(0.25f, 2f).setValue(1.35f));

        public BothEffectsMode(ModeGroup group) {
            super(group, "Both");
        }

        private static float getMultiplier(int speedLevel, int slownessLevel) {
            float speedMultiplier = 1f + (0.2f * speedLevel);
            float slownessMultiplier = 1f - (0.15f * slownessLevel);
            return speedMultiplier * Math.max(slownessMultiplier, 0f);
        }

        @Override
        public boolean checkPotionEffects() {
            float multiplier = getMultiplier(level(StatusEffects.SPEED), level(StatusEffects.SLOWNESS));
            return multiplier >= minBoost.getValue() && multiplier <= maxBoost.getValue();
        }
    }
}
