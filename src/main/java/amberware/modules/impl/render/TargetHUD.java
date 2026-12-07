package amberware.modules.impl.render;

import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.combat.CombatTargets;
import lombok.Getter;
import net.minecraft.entity.LivingEntity;

@Getter
public class TargetHUD extends ModuleStructure {
    public static TargetHUD getInstance() {
        return Instance.get(TargetHUD.class);
    }

    private final BooleanSetting head = new BooleanSetting("Show Head Model", "Show the target's model in the panel").setValue(true);
    private final MultiSelectSetting sources = new MultiSelectSetting("Target", "What counts as your target, checked in this order")
            .value("Aura", "Last hit", "Looking at")
            .selected("Aura", "Last hit");
    private final SliderSettings hitMemory = new SliderSettings("Hit memory", "Seconds the last thing you hit stays in the panel")
            .range(1.0f, 15.0f).setValue(4.0f)
            .visible(() -> sources.isSelected("Last hit"));
    private final BooleanSetting selfInChat = new BooleanSetting("Preview in chat", "Shows yourself while chat is open, so you can drag the panel")
            .setValue(true);

    public TargetHUD() {
        super("TargetHUD", "Displays info panel of targeted entity", ModuleCategory.RENDER);
        settings(head, sources, hitMemory, selfInChat);
    }

    public LivingEntity pickTarget() {
        return CombatTargets.pick(sources.isSelected("Aura"), sources.isSelected("Last hit"),
                sources.isSelected("Looking at"), hitMemory.getValue());
    }
}
