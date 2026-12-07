package amberware.mixin;

import amberware.screens.loading.LoadingCard;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin {
    @Shadow private float loadProgress;

    @Unique private long amberware$openedAt = -1L;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void amberware$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ci.cancel();
        if (amberware$openedAt < 0L) amberware$openedAt = Util.getMeasuringTimeMs();
        float p = loadProgress > 0.001f ? loadProgress : -1f;
        LoadingCard.screen("Loading world", null, p, amberware$openedAt);
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void amberware$background(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ci.cancel();
    }
}
