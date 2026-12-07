package amberware.mixin;

import amberware.screens.loading.LoadingCard;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ProgressScreen.class)
public abstract class ProgressScreenMixin {
    @Shadow private Text title;
    @Shadow private Text task;
    @Shadow private int progress;
    @Shadow private boolean done;

    @Unique private long amberware$openedAt = -1L;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void amberware$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (done) return;
        ci.cancel();
        if (amberware$openedAt < 0L) amberware$openedAt = Util.getMeasuringTimeMs();
        String status = title == null ? "Working" : title.getString();
        String detail = task == null ? null : task.getString();
        float p = progress > 0 ? progress / 100f : -1f;
        LoadingCard.screen(status.isEmpty() ? "Working" : status, detail, p, amberware$openedAt);
    }
}
