package amberware.mixin.lb.a6;

import amberware.events.api.EventManager;
import amberware.modules.impl.movement.longjump.event.LbKeybindIsPressedEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyBinding.class)
public abstract class LbKeyBindingMixin {
    @ModifyReturnValue(method = "isPressed", at = @At("RETURN"))
    private boolean amberware$lbKeybindIsPressed(boolean original) {
        LbKeybindIsPressedEvent event = new LbKeybindIsPressedEvent((KeyBinding) (Object) this, original);
        EventManager.callEvent(event);
        return event.isPressed();
    }
}
