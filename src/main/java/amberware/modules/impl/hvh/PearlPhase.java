package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.lb.LbChat;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;

public class PearlPhase extends ModuleStructure {
    private final SliderSettings pitch = new SliderSettings("Pitch",
            "How steeply down the pearl is thrown (90 = straight down)").range(45, 90).setValue(80);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back",
            "Goes back to the slot you were holding after throwing").setValue(true);

    public PearlPhase() {
        super("PearlPhase", "Throws a pearl at your feet to clip into a block", ModuleCategory.HVH);
        setSection("Movement");
        settings(pitch, switchBack);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        throwPearl();
        setState(false);
    }

    private void throwPearl() {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;

        int slot = HvhUtil.findHotbar(Items.ENDER_PEARL);
        if (slot == -1) {
            LbChat.chat("PearlPhase: no ender pearl in your hotbar.");
            return;
        }
        if (player.getItemCooldownManager().isCoolingDown(player.getInventory().getStack(slot))) return;

        int previous = HvhUtil.selectedSlot();
        HvhUtil.select(slot);

        float oldPitch = player.getPitch();
        float throwPitch = pitch.getValue();
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                player.getYaw(), throwPitch, player.isOnGround(), player.horizontalCollision));
        player.setPitch(throwPitch);
        mc.interactionManager.interactItem(player, Hand.MAIN_HAND);
        player.setPitch(oldPitch);

        if (switchBack.isValue()) HvhUtil.select(previous);
    }
}
