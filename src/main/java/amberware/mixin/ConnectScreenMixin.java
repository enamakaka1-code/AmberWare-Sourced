package amberware.mixin;

import amberware.screens.loading.LoadingCard;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
    @Shadow private Text status;

    @Unique private long amberware$openedAt = -1L;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void amberware$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ci.cancel();
        if (amberware$openedAt < 0L) amberware$openedAt = Util.getMeasuringTimeMs();
        String text = status == null ? "Connecting" : status.getString();
        LoadingCard.screen(text.isEmpty() ? "Connecting" : text, null, -1f, amberware$openedAt);
        for (Drawable drawable : ((IScreen) this).getDrawables()) {
            drawable.render(context, mouseX, mouseY, delta);
        }
    }
}
