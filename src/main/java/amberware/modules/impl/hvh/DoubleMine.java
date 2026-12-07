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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class DoubleMine extends ModuleStructure {
    private static final int BACKGROUND_TIMEOUT = 400;

    private final BooleanSetting holdPickaxe = new BooleanSetting("Hold Pickaxe", "Keeps your best pickaxe selected while the background block is breaking").setValue(true);
    private final SliderSettings range = new SliderSettings("Range", "Forgets the background block once it's further than this").range(2f, 7f).setValue(5.5f);

    private BlockPos current;
    private Direction currentSide;
    private BlockPos background;
    private int backgroundTicks;
    private ClientWorld trackedWorld;
    private boolean sending;

    public DoubleMine() {
        super("DoubleMine", "Mines a second block while the first keeps breaking", ModuleCategory.HVH);
        setSection("Crystal");
        settings(holdPickaxe, range);
    }

    @Override
    public void activate() {
        current = null;
        background = null;
        trackedWorld = null;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (sending || !event.isSend() || !(event.getPacket() instanceof PlayerActionC2SPacket packet)) return;
        if (mc.world == null || mc.getNetworkHandler() == null) return;
        BlockPos pos = packet.getPos();

        switch (packet.getAction()) {
            case START_DESTROY_BLOCK -> {
                if (current != null && !current.equals(pos) && background == null && stillThere(current)) {
                    sending = true;
                    try {
                        mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
                                PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, current, currentSide));
                    } finally {
                        sending = false;
                    }
                    background = current;
                    backgroundTicks = 0;
                }
                current = pos.toImmutable();
                currentSide = packet.getDirection();
            }
            case STOP_DESTROY_BLOCK -> {
                if (pos.equals(current)) current = null;
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (trackedWorld != mc.world) {
            trackedWorld = mc.world;
            current = null;
            background = null;
        }
        if (current != null && !stillThere(current)) current = null;
        if (background == null) return;

        backgroundTicks++;
        if (!stillThere(background) || backgroundTicks > BACKGROUND_TIMEOUT || !HvhUtil.inReach(background, range.getValue())) {
            background = null;
            return;
        }

        if (holdPickaxe.isValue()) {
            int tool = HvhBlockMiner.bestTool(mc.world.getBlockState(background));
            if (tool != -1 && tool != HvhUtil.selectedSlot()) {
                HvhUtil.select(tool);
                mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(tool));
            }
        }
    }

    private boolean stillThere(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return !state.isAir() && !state.isReplaceable();
    }
}
