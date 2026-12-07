package amberware.modules.impl.movement.speed;

import amberware.lb.DirectionalInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public final class SpeedPreventDeadlyJump {
    private SpeedPreventDeadlyJump() {
    }

    public static boolean wouldJumpToDeath() {
        return wouldJumpToDeath(10.0);
    }

    public static boolean wouldJumpToDeath(double maxFallDistance) {
        SpeedSimulatedPlayer simulatedPlayer = createSimulatedPlayer(MinecraftClient.getInstance().player);
        simulatedPlayer.jump();

        Vec3d groundPos = null;
        for (int i = 0; i <= 40; i++) {
            simulatedPlayer.tick();
            if (simulatedPlayer.onGround) {
                groundPos = simulatedPlayer.pos;
                break;
            }
        }
        if (groundPos == null) return true;

        simulatedPlayer.input = new SpeedSimulatedPlayer.Input(DirectionalInput.NONE, false, false, false);
        return wouldFallToDeath(simulatedPlayer, 5, maxFallDistance);
    }

    private static SpeedSimulatedPlayer createSimulatedPlayer(ClientPlayerEntity player) {
        SpeedSimulatedPlayer.Input input = new SpeedSimulatedPlayer.Input(DirectionalInput.of(player.input), false, true, false);
        return SpeedSimulatedPlayer.fromClientPlayer(input);
    }

    private static boolean wouldFallToDeath(SpeedSimulatedPlayer simulatedPlayer, int ticksToWaitForFall, double maxFallDistance) {
        Vec3d groundPos = null;
        for (int i = 0; i < ticksToWaitForFall; i++) simulatedPlayer.tick();

        for (int i = 0; i <= 40; i++) {
            simulatedPlayer.tick();
            if (simulatedPlayer.onGround) {
                groundPos = simulatedPlayer.pos;
                break;
            }
        }

        if (groundPos != null) {
            simulatedPlayer.input = new SpeedSimulatedPlayer.Input(DirectionalInput.NONE, false, false, false);
            for (int i = 0; i <= 40; i++) {
                simulatedPlayer.tick();
                groundPos = simulatedPlayer.onGround ? simulatedPlayer.pos : null;
            }
        }

        return groundPos == null || MinecraftClient.getInstance().player.getY() - groundPos.y > maxFallDistance;
    }
}
