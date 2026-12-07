package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.PlayerInput;

public class VelocityBlocksMC extends VelocityMode {
    private static final boolean VIA_FABRIC_PLUS = FabricLoader.getInstance().isModLoaded("viafabricplus");

    public VelocityBlocksMC(ModeGroup group) {
        super(group, "BlocksMC");
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player == null) return;

        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket packet && packet.getEntityId() == player.getId()) {
            event.cancel();
            sendSneak(player, true);
            sendSneak(player, false);
        }
    }

    private static void sendSneak(ClientPlayerEntity player, boolean sneak) {
        if (!VIA_FABRIC_PLUS) return;
        PlayerInput input = player.input.playerInput;
        LbNet.send(new PlayerInputC2SPacket(new PlayerInput(input.forward(), input.backward(), input.left(), input.right(),
                input.jump(), sneak, input.sprint())));
    }
}
