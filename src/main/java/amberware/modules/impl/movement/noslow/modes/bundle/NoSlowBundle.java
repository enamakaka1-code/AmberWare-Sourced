package amberware.modules.impl.movement.noslow.modes.bundle;

import amberware.lb.LbModule;
import amberware.modules.impl.movement.noslow.NoSlowUseActionHandler;

public class NoSlowBundle extends NoSlowUseActionHandler {
    public NoSlowBundle(LbModule module) {
        super(module, "Bundle", "No slowdown while using a bundle.");
    }
}
