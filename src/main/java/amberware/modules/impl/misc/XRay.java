package amberware.modules.impl.misc;

import lombok.Getter;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;

@Getter
public class XRay extends ModuleStructure {
    private final BooleanSetting diamond = new BooleanSetting("Diamond Ore", "Show diamond ore").setValue(true);
    private final BooleanSetting netherite = new BooleanSetting("Ancient Debris", "Show netherite ore").setValue(true);

    public XRay() {
        super("XRay", "Renders selected ores visible through walls", ModuleCategory.MISC);
        settings(diamond, netherite);
    }

    @Override
    public void activate() {
        if (mc.worldRenderer != null) mc.worldRenderer.reload();
    }

    @Override
    public void deactivate() {
        if (mc.worldRenderer != null) mc.worldRenderer.reload();
    }
}
