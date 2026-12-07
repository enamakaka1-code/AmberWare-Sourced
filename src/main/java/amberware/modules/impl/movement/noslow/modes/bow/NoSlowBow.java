package amberware.modules.impl.movement.noslow.modes.bow;

import amberware.lb.LbModule;
import amberware.lb.ModeGroup;
import amberware.lb.NoneMode;
import amberware.modules.impl.movement.noslow.NoSlowUseActionHandler;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowNoBlockInteract;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2360;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2364MC18;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2371;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedInvalidHand;
import net.minecraft.item.consume.UseAction;

import java.util.EnumSet;
import java.util.Set;

public class NoSlowBow extends NoSlowUseActionHandler {
    private static final Set<UseAction> ANIMATIONS = EnumSet.of(UseAction.BOW, UseAction.CROSSBOW, UseAction.TRIDENT);

    public final ModeGroup modes = new ModeGroup(module, this, "Bow Mode",
            "Trick used to stop the server from slowing you while drawing a bow.", "None");

    private final NoSlowNoBlockInteract noBlockInteract;

    public NoSlowBow(LbModule module) {
        super(module, "Bow", "No slowdown while drawing bows and crossbows or charging tridents.");
        new NoneMode(modes);
        new NoSlowSharedGrim2360(modes, this::live);
        new NoSlowSharedGrim2364MC18(modes, this::live);
        new NoSlowSharedGrim2371(modes, this::live);
        new NoSlowSharedInvalidHand(modes, this::live);

        noBlockInteract = new NoSlowNoBlockInteract(module, this, "Bow No Block Interact", this::live, ANIMATIONS::contains);
    }

    @Override
    public boolean live() {
        if (mc.player == null) return false;

        return mc.player.isUsingItem() && ANIMATIONS.contains(mc.player.getActiveItem().getUseAction());
    }
}
