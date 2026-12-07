package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.AbstractRailBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

public class CartAura extends ModuleStructure {
    private final SelectSetting mode = new SelectSetting("Mode", "Fire: mine the rail and light it. Activator: power an activator rail")
            .value("Fire", "Activator");
    private final SliderSettings targetRange = new SliderSettings("Target Range", "How close an enemy has to be").range(2f, 8f).setValue(5f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(4.5f);
    private final SliderSettings carts = new SliderSettings("Carts", "How many TNT carts to stack before setting them off").range(1, 6).setValue(2f);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait after setting them off before starting again").range(0, 80).setValue(10f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before using it").setValue(true);

    private int cooldown;
    private BlockPos mining;

    public CartAura() {
        super("CartAura", "Blows up enemies with TNT minecarts on a rail", ModuleCategory.HVH);
        setSection("Kills");
        settings(mode, targetRange, placeRange, carts, delay, switchBack, rotate);
    }

    @Override
    public void activate() {
        cooldown = 0;
        mining = null;
    }

    @Override
    public void deactivate() {
        if (mining != null && mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
        mining = null;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        PlayerEntity target = HvhUtil.nearestEnemy(targetRange.getValue());
        if (target == null) {
            stopMining();
            return;
        }

        BlockPos railPos = target.getBlockPos();
        BlockPos floor = railPos.down();
        if (!HvhUtil.inReach(railPos, placeRange.getValue())) {
            stopMining();
            return;
        }
        if (mining != null && !mining.equals(railPos)) stopMining();

        BlockState railState = mc.world.getBlockState(railPos);
        boolean hasRail = railState.getBlock() instanceof AbstractRailBlock;
        int cartCount = mc.world.getEntitiesByClass(TntMinecartEntity.class, new Box(railPos).expand(0.5), Entity::isAlive).size();

        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        try {
            if (cartCount < carts.getInt() && mining == null) {
                if (!hasRail) {
                    if (!railState.isReplaceable() || !mc.world.getBlockState(floor).isSideSolidFullSquare(mc.world, floor, Direction.UP)) return;
                    int railSlot = mode.isSelected("Activator")
                            ? HvhUtil.findHotbar(Items.ACTIVATOR_RAIL, Items.RAIL, Items.POWERED_RAIL, Items.DETECTOR_RAIL)
                            : HvhUtil.findHotbar(Items.RAIL, Items.POWERED_RAIL, Items.DETECTOR_RAIL, Items.ACTIVATOR_RAIL);
                    if (railSlot == -1) return;
                    HvhUtil.select(railSlot);
                    switched = true;
                    if (!HvhW2Util.clickFace(floor, Direction.UP, Hand.MAIN_HAND, rotate.isValue())) return;
                    if (!(mc.world.getBlockState(railPos).getBlock() instanceof AbstractRailBlock)) return;
                }
                int cartSlot = HvhUtil.findHotbar(Items.TNT_MINECART);
                if (cartSlot == -1) return;
                HvhUtil.select(cartSlot);
                switched = true;
                HvhW2Util.clickFace(railPos, Direction.UP, Hand.MAIN_HAND, rotate.isValue());
                return;
            }
            if (cartCount == 0) {
                stopMining();
                return;
            }

            if (hasRail && railState.isOf(Blocks.ACTIVATOR_RAIL) && mode.isSelected("Activator")) {
                switched = true;
                if (powerActivator(railPos)) cooldown = delay.getInt();
                return;
            }

            if (hasRail) {
                if (mining == null) {
                    mc.interactionManager.attackBlock(railPos, Direction.UP);
                    mining = railPos;
                } else {
                    mc.interactionManager.updateBlockBreakingProgress(railPos, Direction.UP);
                }
                mc.player.swingHand(Hand.MAIN_HAND);
                return;
            }
            mining = null;

            if (railState.isOf(Blocks.FIRE)) return;
            if (!railState.isReplaceable()) return;
            int fireSlot = HvhUtil.findHotbar(Items.FLINT_AND_STEEL, Items.FIRE_CHARGE);
            if (fireSlot == -1) return;
            HvhUtil.select(fireSlot);
            switched = true;
            if (HvhW2Util.clickFace(floor, Direction.UP, Hand.MAIN_HAND, rotate.isValue())) cooldown = delay.getInt();
        } finally {
            if (switchBack.isValue() && switched) HvhUtil.select(previous);
        }
    }

    private boolean powerActivator(BlockPos railPos) {
        for (Direction d : Direction.Type.HORIZONTAL) {
            if (mc.world.getBlockState(railPos.offset(d)).isOf(Blocks.REDSTONE_BLOCK)) return false;
        }
        int redstoneSlot = HvhUtil.findHotbar(Items.REDSTONE_BLOCK);
        if (redstoneSlot == -1) return false;
        for (Direction d : Direction.Type.HORIZONTAL) {
            BlockPos pos = railPos.offset(d);
            if (!HvhUtil.inReach(pos, placeRange.getValue()) || !HvhUtil.canPlace(pos) || HvhUtil.placeSide(pos) == null) continue;
            HvhUtil.select(redstoneSlot);
            if (HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue())) return true;
        }
        return false;
    }

    private void stopMining() {
        if (mining != null) mc.interactionManager.cancelBlockBreaking();
        mining = null;
    }
}
