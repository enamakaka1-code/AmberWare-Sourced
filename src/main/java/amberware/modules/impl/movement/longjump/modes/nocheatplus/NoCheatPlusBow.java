package amberware.modules.impl.movement.longjump.modes.nocheatplus;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.LbRotations;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.longjump.LongJump;
import amberware.modules.impl.movement.longjump.event.LbKeybindIsPressedEvent;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.math.TaskPriority;
import net.minecraft.client.network.ClientPlayerEntity;

public class NoCheatPlusBow extends Mode {
    private final LongJump longJump;

    private volatile float arrowBoost = 0f;
    private volatile float shotArrows = 0f;

    private final BooleanSetting movementCorrection = setting(new BooleanSetting("Movement Correction",
            "Keeps your movement in line with the faked upward look.").setValue(true));
    private final SliderSettings charged = setting(new SliderSettings("Charged", "Ticks to draw the bow before each shot.")
            .range(3, 20).setValue(4));
    public final SliderSettings speed = setting(new SliderSettings("Speed", "Horizontal speed of the boosted jump.")
            .range(0f, 20f).setValue(2.5f));
    private final SliderSettings arrowsToShoot = setting(new SliderSettings("Arrows To Shoot",
            "Arrow hits to collect before jumping.").range(0, 20).setValue(8));
    public final SliderSettings fallDistance = setting(new SliderSettings("Fall Distance To Jump",
            "Fall distance after which it jumps again.").range(0f, 2f).setValue(0.42f));

    private volatile boolean stopMovement = false;
    private volatile boolean forceUseKey = false;

    public NoCheatPlusBow(LongJump longJump, ModeGroup group) {
        super(group, "NoCheatPlusBow");
        this.longJump = longJump;
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (stopMovement) {
            event.setDirectionalInput(DirectionalInput.NONE);
            stopMovement = false;
        }

        if (arrowBoost <= arrowsToShoot.getInt()) {
            return;
        }

        ClientPlayerEntity player = mc.player;
        if (player.fallDistance >= fallDistance.getValue()) {
            event.setJump(true);
            player.fallDistance = 0.0;
        }
    }

    @EventHandler
    public void onKeybindIsPressed(LbKeybindIsPressedEvent event) {
        if (event.getKeyBinding() == mc.options.useKey && forceUseKey) {
            event.setPressed(true);
        }
    }

    @Override
    public void enable() {
        LbSequence.start(this, s -> {
            while (true) {
                if (mc.player != null) tick(s);
                s.waitTicks(1);
            }
        });
    }

    private void tick(LbSequence s) {
        ClientPlayerEntity player = mc.player;

        if (arrowBoost <= arrowsToShoot.getInt()) {
            forceUseKey = true;
            LbRotations.aim(longJump, player.getYaw(), -90f, movementCorrection.isValue(), TaskPriority.HIGH_IMPORTANCE_2);

            stopMovement = true;

            if (player.getItemUseTime() >= charged.getInt()) {
                mc.interactionManager.stopUsingItem(player);
                shotArrows++;
            }
        } else {
            forceUseKey = false;
            if (player.isUsingItem()) {
                mc.interactionManager.stopUsingItem(player);
            }

            shotArrows = 0f;
            s.waitTicks(5);
            if (mc.player != null) {
                mc.player.jump();
                LbMove.strafe(speed.getValue());
            }
            s.waitTicks(5);
            arrowBoost = 0f;
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend()) return;

        if (LbNet.isLocalPlayerVelocity(event.getPacket()) && shotArrows > 0.0) {
            shotArrows--;
            arrowBoost++;
        }
    }

    @Override
    public void disable() {
        shotArrows = 0.0f;
        arrowBoost = 0.0f;
    }
}
