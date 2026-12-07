package amberware.modules.impl.movement.noweb;

import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import net.minecraft.util.math.BlockPos;

public abstract class NoWebMode extends Mode {
    protected NoWebMode(ModeGroup group, String name) {
        super(group, name);
    }

    public abstract boolean handleEntityCollision(BlockPos pos);
}
