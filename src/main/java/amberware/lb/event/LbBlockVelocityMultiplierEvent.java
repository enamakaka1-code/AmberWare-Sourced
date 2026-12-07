package amberware.lb.event;

import amberware.events.api.events.Event;
import net.minecraft.block.Block;

public class LbBlockVelocityMultiplierEvent implements Event {
    private final Block block;
    private float multiplier;

    public LbBlockVelocityMultiplierEvent(Block block, float multiplier) {
        this.block = block;
        this.multiplier = multiplier;
    }

    public Block getBlock() {
        return block;
    }

    public float getMultiplier() {
        return multiplier;
    }

    public void setMultiplier(float multiplier) {
        this.multiplier = multiplier;
    }
}
