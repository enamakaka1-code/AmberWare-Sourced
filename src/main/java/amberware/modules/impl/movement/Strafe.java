package amberware.modules.impl.movement;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.LbMove;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Vec3d;

public class Strafe extends LbModule {
    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Changes no movement (the module does nothing). Turning in the air beyond vanilla's air control is "
                    + "simulated and set back by Grim, and on the ground vanilla movement already turns quickly. "
                    + "Turn off to use the strengths below.").setValue(true);

    private final SliderSettings strengthInAir = new SliderSettings("Strength In Air", "How much of your air movement is turned towards your input")
            .range(0.0f, 1f).setValue(1f).visible(() -> !safe.isValue());
    private final SliderSettings strengthOnGround = new SliderSettings("Strength On Ground", "How much of your ground movement is turned towards your input")
            .range(0.0f, 1f).setValue(1f).visible(() -> !safe.isValue());

    private final BooleanSetting strictMovement = new BooleanSetting("Strict Movement", "Stops all horizontal movement when you press no movement key")
            .setValue(false).visible(() -> !safe.isValue());

    public Strafe() {
        super("Strafe", "Lets you change direction freely while moving (Safe: no change, Grim simulates air control)", ModuleCategory.MOVEMENT);
        settings(safe, strengthInAir, strengthOnGround, strictMovement);
    }

    @Override
    public boolean running() {
        return super.running() && !safe.isValue();
    }

    @EventHandler
    public void onMove(LbPlayerMoveEvent event) {
        if (!running()) return;

        if (event.getType() == MovementType.SELF) {
            float strength = mc.player.isOnGround() ? strengthOnGround.getValue() : strengthInAir.getValue();

            if (strength == 0f) {
                return;
            }

            Vec3d movement = event.getMovement();
            if (LbMove.moving()) {
                event.setMovement(LbMove.withStrafe(movement, movement.horizontalLength(), strength));
            } else if (strictMovement.isValue()) {
                event.setMovement(new Vec3d(0.0, movement.y, 0.0));
            }
        }
    }
}
