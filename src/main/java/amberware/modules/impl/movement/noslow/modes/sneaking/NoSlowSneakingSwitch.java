package amberware.modules.impl.movement.noslow.modes.sneaking;

import amberware.events.api.EventHandler;
import amberware.lb.LbChat;
import amberware.lb.LbEventState;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.impl.movement.noslow.NoSlowUtil;
import amberware.modules.module.setting.implement.SelectSetting;

import java.util.function.BooleanSupplier;

public class NoSlowSneakingSwitch extends NoSlowMode {
    private final SelectSetting timingMode = setting(new SelectSetting("Sneak Switch Timing",
            "When to send the sneak start/stop around the movement packet.")
            .value("Pre And Post", "Pre", "Post").selected("Pre And Post"));

    public NoSlowSneakingSwitch(ModeGroup group, BooleanSupplier gate) {
        super(group, "Switch", gate);
    }

    @Override
    public void enable() {
        if (!NoSlowUtil.usesViaFabricPlus()) {
            LbChat.notify("Protocol Error", "This mode can only be used on server with version earlier than 1.21.6.");
        }
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live()) return;

        if (timingMode.isSelected("Pre")) {
            if (event.getState() == LbEventState.PRE) {
                NoSlowUtil.sendLegacySneak(true);
                NoSlowUtil.sendLegacySneak(false);
            }
        } else if (timingMode.isSelected("Post")) {
            if (event.getState() == LbEventState.POST) {
                NoSlowUtil.sendLegacySneak(true);
                NoSlowUtil.sendLegacySneak(false);
            }
        } else {
            NoSlowUtil.sendLegacySneak(event.getState() == LbEventState.PRE);
        }
    }
}
