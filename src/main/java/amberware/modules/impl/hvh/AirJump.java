package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;

public class AirJump extends ModuleStructure {
    private final SliderSettings maxJumps = new SliderSettings("Max Air Jumps",
            "How many times you can jump before landing (0 = unlimited)").range(0, 10).setValue(1);

    private boolean wasHeld;
    private int used;

    public AirJump() {
        super("AirJump", "Lets you jump again while in the air", ModuleCategory.HVH);
        setSection("Movement");
        settings(maxJumps);
    }

    @Override
    public void activate() {
        wasHeld = mc.options.jumpKey.isPressed();
        used = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;

        boolean held = mc.options.jumpKey.isPressed();
        boolean pressed = held && !wasHeld;
        wasHeld = held;

        if (player.isOnGround()) {
            used = 0;
            return;
        }
        if (!pressed || mc.currentScreen != null) return;
        if (player.getAbilities().flying || player.isGliding() || player.hasVehicle()
                || player.isTouchingWater() || player.isInLava() || player.isClimbing()) return;

        int max = maxJumps.getInt();
        if (max > 0 && used >= max) return;

        player.jump();
        used++;
    }
}
