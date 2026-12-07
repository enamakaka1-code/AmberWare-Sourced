package amberware.mixin.lb.noslow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerInteractItemC2SPacket.class)
public abstract class LbNoSlowInteractItemPacketMixin {
    @WrapOperation(method = "write", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/PacketByteBuf;writeEnumConstant(Ljava/lang/Enum;)Lnet/minecraft/network/PacketByteBuf;"))
    private PacketByteBuf amberware$writeNullHand(PacketByteBuf buf, Enum<?> value, Operation<PacketByteBuf> original) {
        if (value == null) {
            return buf.writeVarInt(-1);
        }

        return original.call(buf, value);
    }
}
