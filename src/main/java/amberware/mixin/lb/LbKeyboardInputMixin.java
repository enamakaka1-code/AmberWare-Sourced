package amberware.mixin.lb;

import amberware.events.api.EventManager;
import amberware.lb.DirectionalInput;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbSprintEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = KeyboardInput.class, priority = 900)
public abstract class LbKeyboardInputMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "NEW", target = "(ZZZZZZZ)Lnet/minecraft/util/PlayerInput;"))
    private PlayerInput amberware$lbMovementInput(PlayerInput original) {
        if (MinecraftClient.getInstance().player == null) return original;
        LbMovementInputEvent event = new LbMovementInputEvent(DirectionalInput.of(original), original.jump(), original.sneak());
        EventManager.callEvent(event);
        DirectionalInput input = event.getDirectionalInput();
        LbSprintEvent sprint = new LbSprintEvent(input, original.sprint(), LbSprintEvent.Source.INPUT);
        EventManager.callEvent(sprint);
        return new PlayerInput(input.forwards(), input.backwards(), input.left(), input.right(),
                event.isJump(), event.isSneak(), sprint.isSprint());
    }
}
