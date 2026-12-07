package amberware.modules.impl.movement.fly.modes.fireball;

import amberware.lb.LbRotations;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.fly.FlyHotbar;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.impl.movement.fly.modes.fireball.techniques.FlyFireballCustomTechnique;
import amberware.modules.impl.movement.fly.modes.fireball.techniques.FlyFireballLegitTechnique;
import amberware.modules.impl.movement.fly.modes.fireball.trigger.FlyFireballInstantTrigger;
import amberware.modules.impl.movement.fly.modes.fireball.trigger.FlyFireballOnEdgeTrigger;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.item.Items;

public class FlyFireball extends Mode {
    public final ModeGroup technique = new ModeGroup(module, this, "Technique", "How the fireball is thrown.", "Legit");
    public final FlyFireballLegitTechnique legit = new FlyFireballLegitTechnique(technique, this);
    public final FlyFireballCustomTechnique custom = new FlyFireballCustomTechnique(technique, this);

    public final ModeGroup trigger = new ModeGroup(module, this, "Trigger", "When the fireball is thrown.", "Instant");
    public final FlyFireballInstantTrigger instant = new FlyFireballInstantTrigger(trigger, this);
    public final FlyFireballOnEdgeTrigger onEdge = new FlyFireballOnEdgeTrigger(trigger, this);

    private final SliderSettings minSlotResetDelay = setting(new SliderSettings("Min Slot Reset Delay",
            "Fewest ticks before switching back from the fire charge slot.").range(0, 40).setValue(4));
    private final SliderSettings maxSlotResetDelay = setting(new SliderSettings("Max Slot Reset Delay",
            "Most ticks before switching back from the fire charge slot.").range(0, 40).setValue(6));

    public volatile boolean wasTriggered = false;

    public FlyFireball(ModeGroup group) {
        super(group, "Fireball");
    }

    private int findFireballSlot() {
        return FlyHotbar.findSlot(Items.FIRE_CHARGE);
    }

    public void throwFireball() {
        int slot = findFireballSlot();
        if (slot == -1) return;
        int min = minSlotResetDelay.getInt();
        int max = Math.max(min, maxSlotResetDelay.getInt());
        FlyHotbar.useSlot(module, slot, FlyUtil.random(min, max), LbRotations.serverYaw(), LbRotations.serverPitch());
    }
}
