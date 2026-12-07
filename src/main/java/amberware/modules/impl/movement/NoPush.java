package amberware.modules.impl.movement;

import amberware.events.api.EventHandler;
import amberware.events.impl.PushEvent;
import amberware.lb.LbModule;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class NoPush extends LbModule {
    public static final String ENTITIES = "Entities";
    public static final String BLOCKS = "Blocks";
    public static final String FISHING_ROD = "Fishing Rod";
    public static final String LIQUIDS = "Liquids";
    public static final String SINKING = "Sinking";

    private static NoPush instance;

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Cancels no push at all (the module does nothing). Grim simulates water and lava currents, being pushed "
                    + "out of blocks and entity pushing, so cancelling any of them gets you set back or kicked. "
                    + "Turn off to use Push By.").setValue(true);

    private final MultiSelectSetting noPushBy = new MultiSelectSetting("Push By", "What can no longer push you")
            .value(ENTITIES, BLOCKS, FISHING_ROD, LIQUIDS, SINKING)
            .selected(ENTITIES, LIQUIDS)
            .visible(() -> !safe.isValue());

    public NoPush() {
        super("NoPush", "Stops other entities, blocks, liquids and fishing rods from pushing you (Safe: cancels nothing, Grim simulates them all)",
                ModuleCategory.MOVEMENT);
        settings(safe, noPushBy);
        instance = this;
    }

    public static NoPush getInstance() {
        return instance;
    }

    @Override
    public boolean running() {
        return super.running() && !safe.isValue();
    }

    public static boolean canPush(String by) {
        NoPush noPush = instance;
        return noPush == null || !noPush.running() || !noPush.noPushBy.isSelected(by);
    }

    @EventHandler
    public void onPush(PushEvent event) {
        if (!running()) return;

        switch (event.getType()) {
            case BLOCK -> {
                if (!canPush(BLOCKS)) event.cancel();
            }
            case WATER -> {
                if (!canPush(LIQUIDS)) event.cancel();
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (!running()) return;

        if (!noPushBy.isSelected(SINKING)) {
            return;
        }

        if (mc.options.jumpKey.isPressed() || mc.options.sneakKey.isPressed()) {
            return;
        }

        ClientPlayerEntity player = mc.player;
        Vec3d velocity = player.getVelocity();
        if (player.isInFluid() && velocity.y < 0) {
            player.setVelocity(velocity.x, 0.0, velocity.z);
        }
    }
}
