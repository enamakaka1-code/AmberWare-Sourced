package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.lb.LbMove;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.LinkedHashSet;
import java.util.Set;

public class Expand extends ModuleStructure {
    private final SliderSettings distance = new SliderSettings("Distance", "How many blocks ahead of you it places").range(1, 6).setValue(3f);
    private final SliderSettings blocksPerTick = new SliderSettings("Blocks Per Tick", "How many blocks it may place each tick").range(1, 6).setValue(2f);
    private final SliderSettings range = new SliderSettings("Range", "How far from your eyes it places").range(3f, 6f).setValue(4.5f);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    private int groundY = Integer.MIN_VALUE;

    public Expand() {
        super("Expand", "Bridges several blocks ahead in the way you walk", ModuleCategory.HVH);
        setSection("Bridging");
        settings(distance, blocksPerTick, range, rotate);
    }

    @Override
    public void activate() {
        groundY = Integer.MIN_VALUE;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (player.getAbilities().flying || player.hasVehicle()) return;

        if (player.isOnGround()) groundY = MathHelper.floor(player.getY() + 0.01);
        if (groundY == Integer.MIN_VALUE || player.getY() < groundY - 0.5 || !LbMove.moving()) return;

        int slot = HvhBridgeUtil.findBlockSlot();
        if (slot == -1) return;

        double yaw = Math.toRadians(LbMove.movementDirection());
        double dx = -Math.sin(yaw);
        double dz = Math.cos(yaw);
        int y = groundY - 1;

        Set<BlockPos> line = new LinkedHashSet<>();
        for (double step = 0; step <= distance.getInt(); step += 0.5) {
            line.add(BlockPos.ofFloored(player.getX() + dx * step, y, player.getZ() + dz * step));
        }

        int budget = blocksPerTick.getInt();
        for (BlockPos pos : line) {
            if (budget <= 0) break;
            if (!mc.world.getBlockState(pos).isReplaceable()) continue;
            int placed = HvhBridgeUtil.placeWithSupport(pos, slot, range.getValue(), rotate.isValue(), 0, budget);
            if (placed == 0) break;
            budget -= placed;
        }
    }
}
