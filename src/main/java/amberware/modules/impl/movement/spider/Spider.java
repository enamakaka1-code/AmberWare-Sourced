package amberware.modules.impl.movement.spider;

import amberware.lb.LbModule;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.spider.modes.SpiderPolar29thMarch2025;
import amberware.modules.impl.movement.spider.modes.SpiderSafe;
import amberware.modules.impl.movement.spider.modes.SpiderVanilla;
import amberware.modules.impl.movement.spider.modes.SpiderVulcan288;
import amberware.modules.module.category.ModuleCategory;

public class Spider extends LbModule {
    public final ModeGroup modes = new ModeGroup(this, "Mode", "How you climb walls.", "Safe");
    private final SpiderSafe safe = new SpiderSafe(modes);
    private final SpiderVanilla vanilla = new SpiderVanilla(modes);
    private final SpiderPolar29thMarch2025 polar = new SpiderPolar29thMarch2025(modes);
    private final SpiderVulcan288 vulcan = new SpiderVulcan288(modes);

    public Spider() {
        super("Spider", "Lets you climb up walls", ModuleCategory.MOVEMENT);
    }
}
