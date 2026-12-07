package amberware.mixin;

import amberware.screens.loading.LoadingCard;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.NarratedMultilineTextWidget;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MessageScreen.class)
public abstract class MessageScreenMixin {
    @Shadow private NarratedMultilineTextWidget textWidget;

    @Unique private long amberware$openedAt = -1L;

    @Inject(method = "init", at = @At("TAIL"))
    private void amberware$hideVanillaText(CallbackInfo ci) {
        if (textWidget != null) textWidget.visible = false;
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void amberware$background(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ci.cancel();
        if (amberware$openedAt < 0L) amberware$openedAt = Util.getMeasuringTimeMs();
        String title = ((Screen) (Object) this).getTitle().getString();
        LoadingCard.screen(title.isEmpty() ? "Please wait" : title, null, -1f, amberware$openedAt);
    }
}
