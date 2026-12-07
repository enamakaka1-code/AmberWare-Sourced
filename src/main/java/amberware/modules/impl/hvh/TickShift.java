package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;

public class TickShift extends ModuleStructure {
    private final SliderSettings maxTicks = new SliderSettings("Max Ticks",
            "Most ticks it can save up while standing still").range(1, 100).setValue(20);
    private final SliderSettings timerSpeed = new SliderSettings("Timer Speed",
            "How fast the game runs while spending saved ticks").range(1.1f, 10f).setValue(2f);
    private final BooleanSetting groundOnly = new BooleanSetting("Charge On Ground",
            "Only saves ticks while standing on the ground").setValue(true);

    private int stored;
    private boolean bursting;

    public TickShift() {
        super("TickShift", "Saves ticks while standing still and spends them as a speed burst", ModuleCategory.HVH);
        setSection("Movement");
        settings(maxTicks, timerSpeed, groundOnly);
    }

    @Override
    public void activate() {
        stored = 0;
        bursting = false;
    }

    @Override
    public void deactivate() {
        stored = 0;
        bursting = false;
        LbTimer.clear(this);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;

        boolean moving = DirectionalInput.keys().isMoving() || player.getVelocity().horizontalLengthSquared() > 1.0E-4;

        if (!moving) {
            bursting = false;
            LbTimer.clear(this);
            if (!groundOnly.isValue() || player.isOnGround()) stored = Math.min(stored + 1, maxTicks.getInt());
            return;
        }

        if (stored > 0) {
            bursting = true;
            LbTimer.request(timerSpeed.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, this);
            stored--;
        } else if (bursting) {
            bursting = false;
            LbTimer.clear(this);
        }
    }
}
