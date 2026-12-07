package amberware.modules.impl.movement.speed;

import amberware.events.api.EventHandler;
import amberware.events.api.types.EventType;
import amberware.events.impl.RotationUpdateEvent;
import amberware.lb.LbRotations;
import amberware.lb.ToggleGroup;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.util.math.TaskPriority;

public final class SpeedYawOffset extends ToggleGroup {
    private final SelectSetting yawOffsetMode = setting(new SelectSetting("Yaw Offset Mode", "Ground: offset while on ground. Air: 45 degrees in the air. Constant: always.")
            .value("Ground", "Air", "Constant").selected("Air"));
    private final BooleanSetting moveFix = setting(new BooleanSetting("Yaw Offset Move Fix", "Keeps your movement going the way you look while the yaw is offset.")
            .setValue(true));

    private float yaw;

    SpeedYawOffset(Speed speed) {
        super(speed, "Yaw Offset", "Offsets your server-side yaw while speeding.", false);
    }

    @Override
    protected boolean selected() {
        return enabled() && ((Speed) module).mainModesActive();
    }

    @Override
    public boolean settingsVisible() {
        return enabled();
    }

    @EventHandler
    public void onRotationUpdate(RotationUpdateEvent event) {
        if (event.getType() != EventType.PRE || mc.player == null) return;

        switch (yawOffsetMode.getSelected()) {
            case "Ground" -> groundYawOffset();
            case "Constant" -> constantYawOffset();
            default -> airYawOffset();
        }

        LbRotations.aim(module, mc.player.getYaw() - yaw, mc.player.getPitch(), moveFix.isValue(), TaskPriority.LOW_PRIORITY);
    }

    private float keyYaw() {
        var o = mc.options;
        boolean up = o.forwardKey.isPressed(), down = o.backKey.isPressed(), left = o.leftKey.isPressed(), right = o.rightKey.isPressed();
        if (up && left) return 45f;
        if (up && right) return -45f;
        if (down && left) return 135f;
        if (down && right) return -135f;
        if (down) return 180f;
        if (left) return 90f;
        if (right) return -90f;
        return 0f;
    }

    private void groundYawOffset() {
        yaw = mc.player.isOnGround() ? keyYaw() : 0f;
    }

    private void constantYawOffset() {
        yaw = keyYaw();
    }

    private void airYawOffset() {
        var o = mc.options;
        yaw = !mc.player.isOnGround() && o.forwardKey.isPressed() && !o.leftKey.isPressed() && !o.rightKey.isPressed() ? -45f : 0f;
    }
}
