package amberware.modules.impl.movement.noweb;

import amberware.lb.LbModule;
import amberware.lb.LbNode;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.noweb.modes.NoWebAir;
import amberware.modules.impl.movement.noweb.modes.NoWebGrimBreak;
import amberware.modules.impl.movement.noweb.modes.NoWebIntave14;
import amberware.modules.impl.movement.noweb.modes.NoWebPlaceWater;
import amberware.modules.impl.movement.noweb.modes.NoWebStrafe;
import amberware.modules.module.category.ModuleCategory;
import net.minecraft.util.math.BlockPos;

public class NoWeb extends LbModule {
    private static NoWeb instance;

    private final NoWebSafe safe = new NoWebSafe(this);
    private final ModesGate modesGate = new ModesGate(this, safe);

    public final ModeGroup modes = new ModeGroup(this, modesGate, "Mode", "How cobweb slowdown is avoided (only while Safe is off).", "Air");
    private final NoWebAir air = new NoWebAir(modes);
    private final NoWebGrimBreak grimBreak = new NoWebGrimBreak(modes);
    private final NoWebIntave14 intave14 = new NoWebIntave14(modes);
    private final NoWebPlaceWater placeWater = new NoWebPlaceWater(modes);
    private final NoWebStrafe strafe = new NoWebStrafe(modes);

    public NoWeb() {
        super("NoWeb", "Stops cobwebs from slowing you down (Safe: mines them with a sword or shears instead)", ModuleCategory.MOVEMENT);
        instance = this;
    }

    private static final class ModesGate extends LbNode {
        private final NoWebSafe safe;

        ModesGate(LbModule module, NoWebSafe safe) {
            super(module, null);
            this.safe = safe;
        }

        @Override
        protected boolean selected() {
            return !safe.enabled();
        }
    }

    public static boolean handleEntityCollision(BlockPos pos) {
        NoWeb module = instance;
        if (module == null || !module.running()) {
            return false;
        }

        if (module.safe.enabled()) {
            module.safe.touched(pos);
            return false;
        }

        Mode active = module.modes.getActiveMode();
        return active instanceof NoWebMode mode && mode.handleEntityCollision(pos);
    }
}
