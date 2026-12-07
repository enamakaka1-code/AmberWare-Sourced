package amberware.modules.impl.movement.noslow.modes.blocking;

import amberware.lb.LbModule;
import amberware.lb.ModeGroup;
import amberware.lb.NoneMode;
import amberware.modules.impl.movement.noslow.NoSlowInteractionTracker;
import amberware.modules.impl.movement.noslow.NoSlowUseActionHandler;
import amberware.modules.impl.movement.noslow.NoSlowUtil;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2360;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2364MC18;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2371;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedInvalidHand;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.util.math.Vec2f;

public class NoSlowBlock extends NoSlowUseActionHandler {
    private final BooleanSetting onlySlowOnServerSide = setting(new BooleanSetting("Only Slow On Server Side",
            "Keeps the normal slowdown while the server knows you are blocking.").setValue(false));

    public final ModeGroup modes = new ModeGroup(module, this, "Blocking Mode",
            "Trick used to stop the server from slowing you while blocking.", "None");

    public NoSlowBlock(LbModule module) {
        super(module, "Blocking", "No slowdown while blocking with a shield or sword.");
        new NoneMode(modes);
        new NoSlowBlockingReuse(modes, this::live);
        new NoSlowBlockingSwitch(modes, this::live);
        new NoSlowBlockingBlink(modes, this::live);
        new NoSlowBlockingInteract(modes, this::live);
        new NoSlowSharedGrim2360(modes, this::live);
        new NoSlowSharedGrim2364MC18(modes, this::live);
        new NoSlowSharedGrim2371(modes, this::live);
        new NoSlowSharedInvalidHand(modes, this::live);
        new NoSlowBlockIntave14(modes, this::live);
    }

    @Override
    public Vec2f getMultiplier(float forward, float sideways) {
        if (onlySlowOnServerSide.isValue() && NoSlowInteractionTracker.isBlocking()) {
            return new Vec2f(forward, sideways);
        }

        return super.getMultiplier(forward, sideways);
    }

    @Override
    public boolean live() {
        if (mc.player == null) return false;

        return NoSlowUtil.isBlockingServerside(mc.player) || NoSlowInteractionTracker.isBlocking();
    }
}
