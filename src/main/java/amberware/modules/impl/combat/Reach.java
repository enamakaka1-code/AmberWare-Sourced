package amberware.modules.impl.combat;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;

@Getter
public class Reach extends ModuleStructure {
    public static Reach getInstance() {
        return Instance.get(Reach.class);
    }

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Keeps the vanilla 3.0 reach. Grim checks reach exactly, so anything above 3.0 gets flagged; turn off to use Attack Reach (kick risk)")
            .setValue(true);
    private final SliderSettings reach = new SliderSettings("Attack Reach", "Attack Reach (only with Safe off; Safe clamps it to 3.0)").range(3.0f, 6.0f).setValue(3.5f);
    private final BooleanSetting weaponOnly = new BooleanSetting("Weapon only", "Weapon only").setValue(false);

    public Reach() {
        super("Reach", "Extends player attack reach", ModuleCategory.COMBAT);
        settings(safe, reach, weaponOnly);
    }

    public float getReachDistance() {
        if (!state || mc.player == null || safe.isValue()) return 3.0f;
        if (weaponOnly.isValue()) {
            String name = mc.player.getMainHandStack().getItem().toString().toLowerCase();
            if (!name.contains("sword") && !name.contains("axe") && !name.contains("mace")) {
                return 3.0f;
            }
        }
        return reach.getValue();
    }

    @EventHandler
    public void onTick(TickEvent event) {
    }
}
