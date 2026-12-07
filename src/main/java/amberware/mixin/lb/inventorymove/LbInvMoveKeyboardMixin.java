package amberware.mixin.lb.inventorymove;

import amberware.modules.impl.movement.inventorymove.InventoryMove;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Keyboard;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Keyboard.class)
public abstract class LbInvMoveKeyboardMixin {
    @ModifyExpressionValue(method = "onKey",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/MinecraftClient;currentScreen:Lnet/minecraft/client/gui/screen/Screen;",
                    opcode = Opcodes.GETFIELD, ordinal = 0),
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/util/InputUtil;fromKeyCode(Lnet/minecraft/client/input/KeyInput;)Lnet/minecraft/client/util/InputUtil$Key;",
                    ordinal = 1)))
    private Screen amberware$invMoveHandlesGameInput(Screen original, @Local(argsOnly = true) KeyInput input) {
        return original != null && InventoryMove.shouldHandleInputs(input) ? null : original;
    }
}
