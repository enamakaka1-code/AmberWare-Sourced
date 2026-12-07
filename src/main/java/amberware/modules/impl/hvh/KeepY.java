package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

public class KeepY extends ModuleStructure {
    private static final double RANGE = 4.5;

    private final SliderSettings resetTicks = new SliderSettings("Reset Ticks",
            "Ticks on the ground without placing before it remembers a new height").range(5, 60).setValue(20f);
    private final SliderSettings blocksPerTick = new SliderSettings("Blocks Per Tick",
            "How many blocks it may place each tick (2 lets it fill a gap too)").range(1, 2).setValue(2f);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    private int baseY = Integer.MIN_VALUE;
    private int idleTicks;

    public KeepY() {
        super("KeepY", "Bridges at one fixed height, even while jumping", ModuleCategory.HVH);
        setSection("Bridging");
        settings(resetTicks, blocksPerTick, rotate);
    }

    @Override
    public void activate() {
        baseY = Integer.MIN_VALUE;
        idleTicks = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (player.getAbilities().flying || player.hasVehicle()) return;

        idleTicks++;
        if (player.isOnGround()) {
            int standingOn = MathHelper.floor(player.getY() + 0.01) - 1;
            if (baseY == Integer.MIN_VALUE || (standingOn != baseY && idleTicks > resetTicks.getInt())) {
                baseY = standingOn;
            }
        }
        if (baseY == Integer.MIN_VALUE || player.getY() < baseY + 1 - 0.5) return;

        BlockPos target = BlockPos.ofFloored(player.getX(), baseY, player.getZ());
        if (!mc.world.getBlockState(target).isReplaceable()) return;

        int slot = HvhBridgeUtil.findBlockSlot();
        if (slot == -1) return;
        if (HvhBridgeUtil.placeWithSupport(target, slot, RANGE, rotate.isValue(), 0, blocksPerTick.getInt()) > 0) {
            idleTicks = 0;
        }
    }
}
