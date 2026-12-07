package amberware.modules.impl.movement.noweb.modes;

import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.noweb.NoWebMode;
import net.minecraft.util.math.BlockPos;

public class NoWebAir extends NoWebMode {
    public NoWebAir(ModeGroup group) {
        super(group, "Air");
    }

    @Override
    public boolean handleEntityCollision(BlockPos pos) {
        return true;
    }
}
