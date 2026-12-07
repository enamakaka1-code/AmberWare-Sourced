package amberware.modules.impl.player;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BindSetting;

@Getter
public class HotKeyHealing extends ModuleStructure {
    private final BindSetting bindKey = new BindSetting("Hotkey", "Hotkey to trigger");

    public HotKeyHealing() {
        super("HotKeyHealing", "Hotkey to switch to healing item", ModuleCategory.PLAYER);
        settings(bindKey);
    }

    @Override
    public void activate() {
        if (mc.player != null) {
            for (int i = 0; i < 9; i++) {
                String name = mc.player.getInventory().getStack(i).getItem().toString().toLowerCase();
                if (name.contains("apple") || name.contains("stew") || name.contains("potion")) {
                    mc.player.getInventory().setSelectedSlot(i);
                    break;
                }
            }
            setState(false);
        }
    }
}
