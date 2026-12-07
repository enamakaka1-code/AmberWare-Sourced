package amberware.lb.event;

import amberware.events.api.events.Event;
import net.minecraft.block.Block;

public class LbBlockSlipperinessEvent implements Event {
    private final Block block;
    private float slipperiness;

    public LbBlockSlipperinessEvent(Block block, float slipperiness) {
        this.block = block;
        this.slipperiness = slipperiness;
    }

    public Block getBlock() {
        return block;
    }

    public float getSlipperiness() {
        return slipperiness;
    }

    public void setSlipperiness(float slipperiness) {
        this.slipperiness = slipperiness;
    }
}
