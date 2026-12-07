package amberware.mixin;

import amberware.modules.impl.combat.AutoCrystal;
import amberware.modules.impl.combat.pvpbot.PvPBot;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class AutoCrystalClickMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;updateCrosshairTarget(F)V", shift = At.Shift.AFTER))
    private void amberware$autoCrystalClicks(CallbackInfo ci) {
        PvPBot pvpBot = PvPBot.getInstance();
        if (pvpBot != null && pvpBot.isState()) pvpBot.queueClicks();
        amberware.modules.impl.combat.pvpbot.MaceBot maceBot = amberware.modules.impl.combat.pvpbot.MaceBot.getInstance();
        if (maceBot != null && maceBot.isState() && !PvPBot.isPlaying()) maceBot.queueClicks();
        AutoCrystal autoCrystal = AutoCrystal.getInstance();
        if (autoCrystal != null && autoCrystal.isState()) autoCrystal.queueClicks();
        amberware.events.api.EventManager.callEvent(new amberware.lb.event.LbClickTickEvent());
    }
}
