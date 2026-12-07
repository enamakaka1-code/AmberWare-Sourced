package amberware.mixin.lb;

import amberware.events.api.EventManager;
import amberware.lb.event.LbPlayerAfterJumpEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LbLivingEntityMixin extends Entity {
    @Unique
    private LbPlayerJumpEvent amberware$jump;

    public LbLivingEntityMixin(EntityType<?> type, World world) {
        super(type, world);
    }

    @Shadow
    protected abstract float getJumpVelocity();

    @Unique
    private boolean amberware$isLocalPlayer() {
        return (Object) this == MinecraftClient.getInstance().player;
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void amberware$lbJump(CallbackInfo ci) {
        if (!amberware$isLocalPlayer()) return;
        amberware$jump = new LbPlayerJumpEvent(getJumpVelocity(), getYaw());
        EventManager.callEvent(amberware$jump);
        if (amberware$jump.isCancelled()) {
            amberware$jump = null;
            ci.cancel();
        }
    }

    @ModifyExpressionValue(method = "jump", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getJumpVelocity()F"))
    private float amberware$lbJumpMotion(float original) {
        return amberware$jump != null && amberware$isLocalPlayer() ? amberware$jump.getMotion() : original;
    }

    @ModifyExpressionValue(method = "jump", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getYaw()F"))
    private float amberware$lbJumpYaw(float original) {
        return amberware$jump != null && amberware$isLocalPlayer() ? amberware$jump.getYaw() : original;
    }

    @Inject(method = "jump", at = @At("RETURN"))
    private void amberware$lbAfterJump(CallbackInfo ci) {
        amberware$jump = null;
        if (amberware$isLocalPlayer()) EventManager.callEvent(new LbPlayerAfterJumpEvent());
    }
}
