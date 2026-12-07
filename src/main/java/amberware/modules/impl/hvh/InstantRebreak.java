package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class InstantRebreak extends ModuleStructure {
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks between rebreak attempts").range(0, 10).setValue(0f);
    private final SliderSettings range = new SliderSettings("Range", "Forgets the spot once it's further than this from your eyes").range(2f, 6f).setValue(5f);
    private final BooleanSetting pickaxe = new BooleanSetting("Switch Pickaxe", "Holds your best pickaxe for the rebreak, since the server checks the held item").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards the block before rebreaking").setValue(false);

    private BlockPos lastPos;
    private Direction lastSide;
    private ClientWorld lastWorld;
    private int cooldown;

    public InstantRebreak() {
        super("InstantRebreak", "Instantly breaks blocks placed back where you just mined", ModuleCategory.HVH);
        setSection("Crystal");
        settings(delay, range, pickaxe, rotate);
    }

    @Override
    public void activate() {
        lastPos = null;
        cooldown = 0;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() || !(event.getPacket() instanceof PlayerActionC2SPacket packet)) return;
        switch (packet.getAction()) {
            case START_DESTROY_BLOCK -> {
                if (lastPos != null && !packet.getPos().equals(lastPos)) lastPos = null;
            }
            case STOP_DESTROY_BLOCK -> {
                lastPos = packet.getPos().toImmutable();
                lastSide = packet.getDirection();
                lastWorld = mc.world;
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (lastPos == null) return;
        if (lastWorld != mc.world || !HvhUtil.inReach(lastPos, range.getValue())) {
            lastPos = null;
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        BlockState state = mc.world.getBlockState(lastPos);
        if (state.isAir() || state.isReplaceable() || state.getHardness(mc.world, lastPos) < 0f) return;

        int previous = HvhUtil.selectedSlot();
        int tool = pickaxe.isValue() ? HvhBlockMiner.bestTool(state) : -1;
        if (tool != -1 && tool != previous) {
            HvhUtil.select(tool);
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(tool));
        }
        if (rotate.isValue()) HvhUtil.lookAt(Vec3d.ofCenter(lastPos));

        BlockPos pos = lastPos;
        Direction side = lastSide;
        mc.interactionManager.sendSequencedPacket(mc.world,
                sequence -> new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, side, sequence));
        mc.player.swingHand(Hand.MAIN_HAND);

        if (tool != -1 && tool != previous) {
            HvhUtil.select(previous);
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(previous));
        }
        cooldown = delay.getInt();
    }
}
