package amberware.modules.impl.combat;

import amberware.lb.LbModule;
import amberware.lb.LbTargets;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;

public class Hitbox extends LbModule {
    private static Hitbox instance;

    public final BooleanSetting safe = new BooleanSetting("Safe",
            "Keeps vanilla hitboxes (no expansion). Grim checks reach exactly against the real hitbox, so any extra size gets flagged; turn off to use Size (kick risk)")
            .setValue(true);

    public final SliderSettings size = new SliderSettings("Size", "How much bigger enemy hitboxes get, in blocks (only with Safe off)")
            .range(0f, 1f).setValue(0.1f);

    public final BooleanSetting applyToDebugHitbox = new BooleanSetting("Apply To Debug Hitbox",
            "Shows the bigger hitboxes in the F3+B hitbox view").setValue(true);

    public final BooleanSetting applyToComponent = new BooleanSetting("Apply To Component",
            "Also adds the size to the hit margin of weapons with an attack range, like spears").setValue(true);

    public Hitbox() {
        super("Hitbox", "Enlarges the hitbox of other entities", ModuleCategory.COMBAT);
        settings(safe, size, applyToDebugHitbox, applyToComponent);
        instance = this;
    }

    public static Hitbox getInstance() {
        return instance;
    }

    private static boolean active() {
        Hitbox module = instance;
        return module != null && module.running() && !module.safe.isValue();
    }

    public static float margin(Entity entity, float original) {
        if (!active() || !entity.getEntityWorld().isClient()) {
            return original;
        }
        return LbTargets.shouldBeAttacked(entity) ? instance.size.getValue() : original;
    }

    public static float componentMargin(Entity attacker, float original) {
        if (active() && attacker == MinecraftClient.getInstance().player && instance.applyToComponent.isValue()) {
            return instance.size.getValue() + original;
        }
        return original;
    }

    public static Box debugBox(Entity entity, Box original) {
        if (entity != null && active() && instance.applyToDebugHitbox.isValue() && LbTargets.shouldBeAttacked(entity)) {
            return original.expand(instance.size.getValue());
        }
        return original;
    }
}
