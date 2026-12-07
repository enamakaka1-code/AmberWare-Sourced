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

public class NoSlowSneakingAAC5 extends NoSlowMode {
    private final SelectSetting timingMode = setting(new SelectSetting("AAC5 Timing",
            "When to send the sneak start around the movement packet.")
            .value("Pre And Post", "Pre", "Post").selected("Pre And Post"));

    public NoSlowSneakingAAC5(ModeGroup group, BooleanSupplier gate) {
        super(group, "AAC5", gate);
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

        if (timingMode.isSelected("Pre And Post")
                || event.getState() == LbEventState.PRE && timingMode.isSelected("Pre")
                || event.getState() == LbEventState.POST && timingMode.isSelected("Post")) {
            NoSlowUtil.sendLegacySneak(true);
        }
    }
}
