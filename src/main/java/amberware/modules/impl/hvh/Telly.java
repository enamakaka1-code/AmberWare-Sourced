package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.events.impl.TickEvent;
import amberware.lb.LbMove;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

public class Telly extends ModuleStructure {
    private static final double RANGE = 4.5;

    private final BooleanSetting autoJump = new BooleanSetting("Auto Jump", "Jumps for you every time you land while moving").setValue(true);
    private final BooleanSetting keepSprint = new BooleanSetting("Keep Sprint", "Keeps you sprinting while bridging").setValue(true);
    private final SliderSettings airDelay = new SliderSettings("Air Delay", "Ticks in the air before it starts placing").range(0, 6).setValue(1f);
    private final SliderSettings blocksPerTick = new SliderSettings("Blocks Per Tick", "How many blocks it may place each tick (2 lets it fill a gap behind you too)").range(1, 2).setValue(2f);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    private int groundY = Integer.MIN_VALUE;
    private int airTicks;

    public Telly() {
        super("Telly", "Sprint-jump bridging that places blocks under you mid-air", ModuleCategory.HVH);
        setSection("Bridging");
        settings(autoJump, keepSprint, airDelay, blocksPerTick, rotate);
    }

    @Override
    public void activate() {
        groundY = Integer.MIN_VALUE;
        airTicks = 0;
    }

    @EventHandler
    public void onInput(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        boolean moving = event.getInput().forward() || event.getInput().backward() || event.getInput().left() || event.getInput().right();
        if (!moving || event.getInput().sneak()) return;
        if (keepSprint.isValue()) event.setSprinting(true);
        if (autoJump.isValue() && player.isOnGround() && HvhBridgeUtil.findBlockSlot() != -1) event.setJumping(true);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (player.getAbilities().flying || player.hasVehicle()) return;

        if (player.isOnGround()) {
            groundY = MathHelper.floor(player.getY() + 0.01);
            airTicks = 0;
        } else {
            airTicks++;
        }
        if (groundY == Integer.MIN_VALUE || !LbMove.moving()) return;

        if (keepSprint.isValue() && !player.isSneaking() && player.getHungerManager().canSprint()) player.setSprinting(true);

        if (player.getY() < groundY - 0.5) return;

        BlockPos under = BlockPos.ofFloored(player.getX(), groundY - 1, player.getZ());
        if (!mc.world.getBlockState(under).isReplaceable()) return;
        if (!player.isOnGround() && airTicks < airDelay.getInt()) return;

        int slot = HvhBridgeUtil.findBlockSlot();
        if (slot == -1) return;
        HvhBridgeUtil.placeWithSupport(under, slot, RANGE, rotate.isValue(), 0, blocksPerTick.getInt());
    }
}
