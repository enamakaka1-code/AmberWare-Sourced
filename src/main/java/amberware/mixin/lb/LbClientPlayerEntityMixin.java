package amberware.mixin.lb;

import amberware.events.api.EventManager;
import amberware.lb.DirectionalInput;
import amberware.lb.LbEventState;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.lb.event.LbPlayerPostTickEvent;
import amberware.lb.event.LbPlayerSneakMultiplierEvent;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.lb.event.LbSprintEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public abstract class LbClientPlayerEntityMixin extends AbstractClientPlayerEntity {
    @Shadow
    public Input input;

    @Unique
    private LbNetworkMovementTickEvent amberware$motion;

    public LbClientPlayerEntityMixin(ClientWorld world, GameProfile profile) {
        super(world, profile);
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;tick()V"), cancellable = true)
    private void amberware$lbPlayerTick(CallbackInfo ci) {
        LbPlayerTickEvent event = new LbPlayerTickEvent();
        EventManager.callEvent(event);
        if (event.isCancelled()) ci.cancel();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void amberware$lbPlayerPostTick(CallbackInfo ci) {
        EventManager.callEvent(new LbPlayerPostTickEvent());
    }

    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3d amberware$lbMove(Vec3d movement, @Local(argsOnly = true) MovementType type) {
        LbPlayerMoveEvent event = new LbPlayerMoveEvent(type, movement);
        EventManager.callEvent(event);
        return event.getMovement();
    }

    @Inject(method = "sendMovementPackets", at = @At("HEAD"), cancellable = true)
    private void amberware$lbMotionPre(CallbackInfo ci) {
        amberware$motion = new LbNetworkMovementTickEvent(LbEventState.PRE, getX(), getY(), getZ(), isOnGround());
        EventManager.callEvent(amberware$motion);
        if (amberware$motion.isCancelled()) {
            amberware$motion = null;
            ci.cancel();
        }
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getX()D"))
    private double amberware$lbMotionX(double original) {
        return amberware$motion != null ? amberware$motion.getX() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getY()D"))
    private double amberware$lbMotionY(double original) {
        return amberware$motion != null ? amberware$motion.getY() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getZ()D"))
    private double amberware$lbMotionZ(double original) {
        return amberware$motion != null ? amberware$motion.getZ() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getEntityPos()Lnet/minecraft/util/math/Vec3d;"))
    private Vec3d amberware$lbMotionPos(Vec3d original) {
        return amberware$motion != null ? new Vec3d(amberware$motion.getX(), amberware$motion.getY(), amberware$motion.getZ()) : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isOnGround()Z"))
    private boolean amberware$lbMotionGround(boolean original) {
        return amberware$motion != null ? amberware$motion.isGround() : original;
    }

    @Inject(method = "sendMovementPackets", at = @At("RETURN"))
    private void amberware$lbMotionPost(CallbackInfo ci) {
        amberware$motion = null;
        EventManager.callEvent(new LbNetworkMovementTickEvent(LbEventState.POST, getX(), getY(), getZ(), isOnGround()));
    }

    @ModifyExpressionValue(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;canStartSprinting()Z"))
    private boolean amberware$lbCanStartSprinting(boolean original) {
        return amberware$sprint(original, LbSprintEvent.Source.MOVEMENT_TICK);
    }

    @ModifyExpressionValue(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/PlayerInput;sprint()Z"))
    private boolean amberware$lbSprintKey(boolean original) {
        return amberware$sprint(original, LbSprintEvent.Source.MOVEMENT_TICK);
    }

    @ModifyExpressionValue(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;shouldStopSprinting()Z"))
    private boolean amberware$lbShouldStopSprinting(boolean original) {
        return original || !amberware$sprint(true, LbSprintEvent.Source.MOVEMENT_TICK);
    }

    @ModifyExpressionValue(method = "sendSprintingPacket", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isSprinting()Z"))
    private boolean amberware$lbNetworkSprint(boolean original) {
        return amberware$sprint(original, LbSprintEvent.Source.NETWORK);
    }

    @ModifyExpressionValue(method = "applyMovementSpeedFactors", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getAttributeValue(Lnet/minecraft/registry/entry/RegistryEntry;)D"))
    private double amberware$lbSneakMultiplier(double original) {
        LbPlayerSneakMultiplierEvent event = new LbPlayerSneakMultiplierEvent(original);
        EventManager.callEvent(event);
        return event.getMultiplier();
    }

    @Unique
    private boolean amberware$sprint(boolean sprint, LbSprintEvent.Source source) {
        LbSprintEvent event = new LbSprintEvent(DirectionalInput.of(input), sprint, source);
        EventManager.callEvent(event);
        return event.isSprint();
    }
}
