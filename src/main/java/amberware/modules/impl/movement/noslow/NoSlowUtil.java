package amberware.modules.impl.movement.noslow;

import amberware.lb.LbNet;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.SequencedPacketCreator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.consume.UseAction;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.PlayerInput;

public final class NoSlowUtil {
    private static final boolean VIA_FABRIC_PLUS = FabricLoader.getInstance().isModLoaded("viafabricplus");

    private NoSlowUtil() {
    }

    public static boolean usesViaFabricPlus() {
        return VIA_FABRIC_PLUS;
    }

    public static boolean isBlockAction(LivingEntity entity) {
        return entity.isUsingItem() && entity.getActiveItem().getUseAction() == UseAction.BLOCK;
    }

    public static boolean isBlockingServerside(LivingEntity entity) {
        if (entity.isBlocking()) return true;

        if (entity.isUsingItem() && VIA_FABRIC_PLUS) {
            ItemStack using = entity.getActiveItem();
            return entity.getMainHandStack() == using && using.isIn(ItemTags.SWORDS)
                    || entity.getOffHandStack() == using && using.getItem() instanceof ShieldItem;
        }

        return false;
    }

    public static void sendSequenced(SequencedPacketCreator creator) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.interactionManager == null || mc.world == null) return;
        mc.interactionManager.sendSequencedPacket(mc.world, creator);
    }

    public static void sendHeldItemChange(int slot) {
        LbNet.send(new UpdateSelectedSlotC2SPacket(slot));
    }

    public static void sendLegacySneak(boolean sneaking) {
        if (!VIA_FABRIC_PLUS) return;
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        PlayerInput input = player.input.playerInput;
        LbNet.send(new PlayerInputC2SPacket(new PlayerInput(input.forward(), input.backward(), input.left(),
                input.right(), input.jump(), sneaking, input.sprint())));
    }
}
