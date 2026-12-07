package amberware.modules.impl.movement.spider.modes;

import amberware.events.api.EventHandler;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;

public class SpiderSafe extends Mode {
    public SpiderSafe(ModeGroup group) {
        super(group, "Safe");
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        module.chat("climbing walls can't be done without getting flagged, so Safe mode does nothing. "
                + "Pick another mode to climb anyway.");
        module.setState(false);
    }
}
