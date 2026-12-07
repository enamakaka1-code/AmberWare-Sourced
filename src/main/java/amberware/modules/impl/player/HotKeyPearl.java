package amberware.modules.impl.player;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BindSetting;

@Getter
public class HotKeyPearl extends ModuleStructure {
    private final BindSetting bindKey = new BindSetting("Hotkey", "Hotkey to trigger");

    public HotKeyPearl() {
        super("HotKeyPearl", "Hotkey to quickly throw ender pearl", ModuleCategory.PLAYER);
        settings(bindKey);
    }

    @Override
    public void activate() {
        if (mc.player != null) {
            for (int i = 0; i < 9; i++) {
                String name = mc.player.getInventory().getStack(i).getItem().toString().toLowerCase();
                if (name.contains("ender_pearl")) {
                    mc.player.getInventory().setSelectedSlot(i);
                    break;
                }
            }
            setState(false);
        }
    }
}
