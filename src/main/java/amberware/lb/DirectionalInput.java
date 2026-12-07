package amberware.lb;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.util.PlayerInput;

public record DirectionalInput(boolean forwards, boolean backwards, boolean left, boolean right) {
    public static final DirectionalInput NONE = new DirectionalInput(false, false, false, false);
    public static final DirectionalInput FORWARDS = new DirectionalInput(true, false, false, false);
    public static final DirectionalInput BACKWARDS = new DirectionalInput(false, true, false, false);
    public static final DirectionalInput LEFT = new DirectionalInput(false, false, true, false);
    public static final DirectionalInput RIGHT = new DirectionalInput(false, false, false, true);
    public static final DirectionalInput FORWARDS_LEFT = new DirectionalInput(true, false, true, false);
    public static final DirectionalInput FORWARDS_RIGHT = new DirectionalInput(true, false, false, true);
    public static final DirectionalInput BACKWARDS_LEFT = new DirectionalInput(false, true, true, false);
    public static final DirectionalInput BACKWARDS_RIGHT = new DirectionalInput(false, true, false, true);

    public static DirectionalInput of(PlayerInput input) {
        return new DirectionalInput(input.forward(), input.backward(), input.left(), input.right());
    }

    public static DirectionalInput of(Input input) {
        return of(input.playerInput);
    }

    public static DirectionalInput of(float movementForward, float movementSideways) {
        return new DirectionalInput(movementForward > 0, movementForward < 0, movementSideways > 0, movementSideways < 0);
    }

    public static DirectionalInput current() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? NONE : of(mc.player.input);
    }

    public static DirectionalInput keys() {
        var o = MinecraftClient.getInstance().options;
        return new DirectionalInput(o.forwardKey.isPressed(), o.backKey.isPressed(), o.leftKey.isPressed(), o.rightKey.isPressed());
    }

    public DirectionalInput invert() {
        return new DirectionalInput(backwards, forwards, right, left);
    }

    public boolean isMoving() {
        return forwards != backwards || left != right;
    }

    public PlayerInput apply(PlayerInput input) {
        return new PlayerInput(forwards, backwards, left, right, input.jump(), input.sneak(), input.sprint());
    }
}
