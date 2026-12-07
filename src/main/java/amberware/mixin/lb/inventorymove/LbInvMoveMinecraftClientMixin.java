package amberware.mixin.lb.inventorymove;

import amberware.modules.impl.movement.inventorymove.InventoryMove;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

@Mixin(MinecraftClient.class)
public abstract class LbInvMoveMinecraftClientMixin {
    @WrapWithCondition(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;unpressAll()V"))
    private boolean amberware$invMoveKeepKeys() {
        return !InventoryMove.isRunning();
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;init(II)V",
            shift = At.Shift.AFTER))
    private void amberware$invMoveReleaseOthers(Screen screen, CallbackInfo ci) {
        if (InventoryMove.isRunning()) {
            for (KeyBinding km : new ArrayList<>(LbInvMoveKeyBindingAccessor.amberware$getKeysById().values())) {
                if (InventoryMove.shouldHandleInputs(km, screen)) continue;

                ((LbInvMoveKeyBindingAccessor) (Object) km).amberware$reset();
            }
        }
    }
}
