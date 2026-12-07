package amberware.modules.impl.movement.safewalk;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.InputEvent;
import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.util.input.SimInput;
import amberware.util.player.PlayerSimulation;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

public class SafeWalkSneak extends ToggleGroup {
    private static final int LOOKAHEAD_TICKS = 2;

    private boolean holding;
    private int minHoldTicks;
    private int safeTicks;
    private int releaseAfter;

    public SafeWalkSneak(LbModule module) {
        super(module, "Safe", "Presses your real sneak key when you are about to walk off an edge, so vanilla "
                + "sneaking stops you, and lets go when you turn away. Never stops you at an edge without sneaking "
                + "(that is what anti-cheats catch). Turn off to use Mode.", true);
    }

    @Override
    public void disable() {
        holding = false;
    }

    @EventHandler(Priority.LOW)
    public void onInput(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || SimInput.botPlaying() || event.getInput().sneak()) {
            holding = false;
            return;
        }

        PlayerInput input = event.getInput();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (wouldWalkOff(player, input)) {
            safeTicks = 0;
            if (!holding) {
                holding = true;
                minHoldTicks = 3 + random.nextInt(5);
                releaseAfter = 1 + random.nextInt(4);
            }
        } else if (holding) {
            safeTicks++;
        }

        if (holding && minHoldTicks > 0) minHoldTicks--;
        if (holding && minHoldTicks <= 0 && safeTicks >= releaseAfter) holding = false;

        if (holding) {
            event.setDirectional(input.forward(), input.backward(), input.left(), input.right(), true, input.sprint(), input.jump());
        }
    }

    private static boolean wouldWalkOff(ClientPlayerEntity player, PlayerInput input) {
        if (!player.isOnGround() || input.jump() || player.getAbilities().flying || player.hasVehicle()
                || player.isTouchingWater() || player.isInLava() || player.isClimbing() || player.isGliding()) {
            return false;
        }

        PlayerInput withoutSneak = new PlayerInput(input.forward(), input.backward(), input.left(), input.right(),
                false, false, input.sprint());
        PlayerSimulation simulation = PlayerSimulation.fromClientPlayer(
                PlayerSimulation.SimulatedPlayerInput.fromClientPlayer(withoutSneak));
        for (int tick = 0; tick < LOOKAHEAD_TICKS; tick++) {
            simulation.tick();
            if (SafeWalkEdge.wouldBeCloseToFallOff(simulation.pos)) return true;
        }
        return false;
    }
}
