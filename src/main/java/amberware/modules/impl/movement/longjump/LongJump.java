package amberware.modules.impl.movement.longjump;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.longjump.modes.Matrix7145FlagLongJump;
import amberware.modules.impl.movement.longjump.modes.SafeLongJump;
import amberware.modules.impl.movement.longjump.modes.VulcanLongJump;
import amberware.modules.impl.movement.longjump.modes.nocheatplus.NoCheatPlusBoost;
import amberware.modules.impl.movement.longjump.modes.nocheatplus.NoCheatPlusBow;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.client.network.ClientPlayerEntity;

public class LongJump extends LbModule {
    public final ModeGroup mode = new ModeGroup(this, "Mode", "Which anti-cheat bypass the long jump uses.", "Safe");
    private final SafeLongJump safe = new SafeLongJump(this, mode);
    private final NoCheatPlusBoost noCheatPlusBoost = new NoCheatPlusBoost(this, mode);
    private final NoCheatPlusBow noCheatPlusBow = new NoCheatPlusBow(this, mode);
    private final VulcanLongJump vulcan = new VulcanLongJump(this, mode);
    private final Matrix7145FlagLongJump matrix = new Matrix7145FlagLongJump(this, mode);

    private final BooleanSetting autoJump = new BooleanSetting("Auto Jump", "Jumps for you while you move on the ground.")
            .setValue(false);
    public final BooleanSetting autoDisable = new BooleanSetting("Disable After Finished", "Turns LongJump off after one long jump.")
            .setValue(false);

    public volatile boolean jumped = false;
    public volatile boolean canBoost = false;
    public volatile boolean boosted = false;

    public LongJump() {
        super("LongJump", "Jumps much further than normal", ModuleCategory.MOVEMENT);
        settings(autoJump, autoDisable);
    }

    public boolean autoJumpEnabled() {
        return autoJump.isValue();
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (!running()) return;
        ClientPlayerEntity player = mc.player;

        if (jumped) {
            if (player.isOnGround() || player.getAbilities().flying) {
                if (autoDisable.isValue() && boosted) {
                    setState(false);
                }

                jumped = false;
            }
        }

        if (autoJump.isValue() && player.isOnGround() && LbMove.moving() && mode.getActiveMode() != noCheatPlusBow
                && mode.getActiveMode() != safe) {
            player.jump();
            jumped = true;
        }
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        if (!running()) return;
        jumped = true;
        canBoost = true;
    }
}
