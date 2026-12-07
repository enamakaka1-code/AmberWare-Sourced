package amberware.modules.impl.movement.noslow.modes.consume;

import amberware.lb.LbModule;
import amberware.lb.ModeGroup;
import amberware.lb.NoneMode;
import amberware.modules.impl.movement.noslow.NoSlowUseActionHandler;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowNoBlockInteract;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2360;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2364MC18;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2371;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedInvalidHand;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.consume.UseAction;

public class NoSlowConsume extends NoSlowUseActionHandler {
    private final NoSlowNoBlockInteract noBlockInteract = new NoSlowNoBlockInteract(module, this,
            "Consume No Block Interact", this::live, action -> action == UseAction.EAT || action == UseAction.DRINK);

    public final ModeGroup modes = new ModeGroup(module, this, "Consume Mode",
            "Trick used to stop the server from slowing you while eating or drinking.", "None");

    public NoSlowConsume(LbModule module) {
        super(module, "Consume", "No slowdown while eating or drinking.");
        new NoneMode(modes);
        new NoSlowSharedGrim2360(modes, this::live);
        new NoSlowSharedGrim2364MC18(modes, this::live);
        new NoSlowSharedInvalidHand(modes, this::live);
        new NoSlowSharedGrim2371(modes, this::live);
        new NoSlowConsumeJump(modes, this::live);
        new NoSlowConsumeIntave14(modes, this::live);
        new NoSlowConsumeRelease(modes, this::live);
    }

    @Override
    public boolean live() {
        if (mc.player == null) return false;

        return mc.player.isUsingItem() && mc.player.getActiveItem().contains(DataComponentTypes.CONSUMABLE);
    }
}
