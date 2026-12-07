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
import net.minecraft.util.math.Vec3d;

public class Godbridge extends ModuleStructure {
    private static final double RANGE = 4.5;

    private final BooleanSetting onlyBackwards = new BooleanSetting("Only Backwards", "Only bridges while you hold the walk-backwards key").setValue(true);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait between placements").range(0, 5).setValue(0f);
    private final SliderSettings jitter = new SliderSettings("Randomize", "How far the aim point may move from the face centre (blocks)").range(0f, 0.4f).setValue(0.15f);
    private final SliderSettings lookahead = new SliderSettings("Lookahead", "Ticks of movement to look ahead, so it places just before you step off").range(0, 4).setValue(2f);

    private int cooldown;
    private int groundY = Integer.MIN_VALUE;

    public Godbridge() {
        super("Godbridge", "Bridges backwards without sneaking, with real rotations", ModuleCategory.HVH);
        setSection("Bridging");
        settings(onlyBackwards, delay, jitter, lookahead);
    }

    @Override
    public void activate() {
        cooldown = 0;
        groundY = Integer.MIN_VALUE;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (player.getAbilities().flying || player.hasVehicle()) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (player.isOnGround()) groundY = MathHelper.floor(player.getY() + 0.01);
        if (groundY == Integer.MIN_VALUE || player.getY() < groundY - 0.5) return;
        if (onlyBackwards.isValue() && !mc.options.backKey.isPressed()) return;

        int slot = HvhBridgeUtil.findBlockSlot();
        if (slot == -1) return;

        Vec3d velocity = player.getVelocity();
        int ahead = lookahead.getInt();
        BlockPos under = BlockPos.ofFloored(player.getX(), groundY - 1, player.getZ());
        BlockPos next = BlockPos.ofFloored(player.getX() + velocity.x * ahead, groundY - 1, player.getZ() + velocity.z * ahead);

        BlockPos target = mc.world.getBlockState(under).isReplaceable() ? under
                : mc.world.getBlockState(next).isReplaceable() ? next : null;
        if (target == null) return;

        if (HvhBridgeUtil.placeWithSupport(target, slot, RANGE, true, jitter.getValue(), 1) > 0) {
            cooldown = delay.getInt();
        }
    }
}
