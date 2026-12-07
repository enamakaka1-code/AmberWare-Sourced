package amberware.mixin.lb;

import amberware.events.api.EventManager;
import amberware.lb.LbBlink;
import amberware.lb.LbRuntime;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbTickPacketProcessEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class LbMinecraftClientMixin {
    @Shadow
    public ClientPlayerEntity player;

    @Shadow
    public ClientWorld world;

    @Inject(method = "tick", at = @At("HEAD"))
    private void amberware$lbGameTick(CallbackInfo ci) {
        LbRuntime.tick();
        if (player != null && world != null) EventManager.callEvent(new LbGameTickEvent());
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketApplyBatcher;apply()V"))
    private void amberware$lbPacketProcess(boolean tick, CallbackInfo ci) {
        if (player == null) return;
        LbBlink.onTickPacketProcess();
        EventManager.callEvent(new LbTickPacketProcessEvent());
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void amberware$lbFrame(boolean tick, CallbackInfo ci) {
        if (player != null) LbBlink.onFrame();
    }
}
