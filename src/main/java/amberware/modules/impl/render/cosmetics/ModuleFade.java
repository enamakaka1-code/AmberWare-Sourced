package amberware.modules.impl.render.cosmetics;

import amberware.modules.module.ModuleStructure;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxEasing;

public final class ModuleFade {
    private final ModuleStructure module;
    private final FxAnimation anim = new FxAnimation();
    private final float seconds;

    public ModuleFade(ModuleStructure module, float seconds) {
        this.module = module;
        this.seconds = seconds;
        anim.set(0);
    }

    public float get() {
        double target = module.isState() ? 1 : 0;
        if (anim.getToValue() != target) anim.run(target, seconds, target > 0 ? FxEasing.SINE_OUT : FxEasing.QUAD_OUT);
        anim.update();
        return Math.max(0f, Math.min(1f, anim.get()));
    }

    public boolean visible() {
        return get() > 0.004f;
    }
}
