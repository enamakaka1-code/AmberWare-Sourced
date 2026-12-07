package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.item.BowItem;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class ArrowDMG extends ModuleStructure {
    private final SliderSettings packets = new SliderSettings("Packets", "How many up/down position pairs to send on each shot").range(5, 100).setValue(20f);
    private final BooleanSetting fullCharge = new BooleanSetting("Full Charge Only", "Only boosts shots from a fully drawn bow").setValue(true);
    private final BooleanSetting restoreSprint = new BooleanSetting("Restore Sprint", "Tells the server you stopped sprinting again afterwards if you weren't").setValue(true);

    private boolean fakeSprint;

    public ArrowDMG() {
        super("ArrowDMG", "Tries to make bow shots hit harder with extra packets", ModuleCategory.HVH);
        setSection("Kills");
        settings(packets, fullCharge, restoreSprint);
    }

    @Override
    public void activate() {
        fakeSprint = false;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() || event.isCancelled()) return;
        if (!(event.getPacket() instanceof PlayerActionC2SPacket action)) return;
        if (action.getAction() != PlayerActionC2SPacket.Action.RELEASE_USE_ITEM) return;
        if (mc.player == null || mc.getNetworkHandler() == null) return;
        if (!mc.player.isUsingItem() || !mc.player.getActiveItem().isOf(Items.BOW)) return;
        if (fullCharge.isValue() && BowItem.getPullProgress(mc.player.getItemUseTime()) < 1f) return;

        if (!mc.player.isSprinting()) {
            mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_SPRINTING));
            fakeSprint = true;
        }

        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        for (int i = 0; i < packets.getInt(); i++) {
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y - 1.0E-10, z, true, false));
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + 1.0E-10, z, false, false));
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (!fakeSprint || mc.player == null || mc.getNetworkHandler() == null) return;
        fakeSprint = false;
        if (restoreSprint.isValue() && !mc.player.isSprinting()) {
            mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        }
    }
}
