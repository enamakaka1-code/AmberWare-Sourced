package amberware.mixin;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.screen.slot.Slot;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import amberware.events.api.EventManager;
import amberware.events.impl.HandledScreenEvent;
import amberware.modules.impl.combat.AutoTotem;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    @Shadow
    public int backgroundWidth;
    @Shadow
    public int backgroundHeight;

    @Shadow
    @Nullable
    protected Slot focusedSlot;

    @Inject(method = "render", at = @At("RETURN"))
    public void render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        EventManager.callEvent(new HandledScreenEvent(context, focusedSlot, backgroundWidth, backgroundHeight));
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void amberware$autoTotemClick(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (AutoTotem.blocksScreenInput()) cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void amberware$autoTotemRelease(Click click, CallbackInfoReturnable<Boolean> cir) {
        if (AutoTotem.blocksScreenInput()) cir.setReturnValue(true);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void amberware$autoTotemDrag(Click click, double offsetX, double offsetY, CallbackInfoReturnable<Boolean> cir) {
        if (AutoTotem.blocksScreenInput()) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void amberware$autoTotemKey(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
        if (AutoTotem.blocksScreenInput()) cir.setReturnValue(true);
    }
}
