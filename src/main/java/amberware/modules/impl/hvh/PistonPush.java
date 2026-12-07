package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

import java.util.Set;

public class PistonPush extends ModuleStructure {
    private final SliderSettings targetRange = new SliderSettings("Target Range", "How close an enemy has to be").range(2f, 8f).setValue(5f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(4.5f);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait after a push before trying again").range(0, 40).setValue(10f);
    private final BooleanSetting onlyInHole = new BooleanSetting("Only In Hole", "Only pushes targets whose feet are surrounded by blocks").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);

    private int cooldown;

    public PistonPush() {
        super("PistonPush", "Pushes enemies out of their hole with a piston and redstone block", ModuleCategory.HVH);
        setSection("Crystal");
        settings(targetRange, placeRange, delay, onlyInHole, switchBack);
    }

    @Override
    public void activate() {
        cooldown = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        PlayerEntity target = HvhUtil.nearestEnemy(targetRange.getValue());
        if (target == null) return;

        Set<BlockPos> feetSet = HvhUtil.feetBlocks(target);
        if (feetSet.size() != 1) return;
        BlockPos feet = feetSet.iterator().next();
        if (onlyInHole.isValue() && !inHole(feet)) return;

        BlockPos head = feet.up();
        if (!mc.world.getBlockState(head).isReplaceable()) return;

        int pistonSlot = HvhUtil.findHotbar(Items.PISTON, Items.STICKY_PISTON);
        int redstoneSlot = HvhUtil.findHotbar(Items.REDSTONE_BLOCK);
        if (pistonSlot == -1 || redstoneSlot == -1) return;

        for (Direction side : Direction.Type.HORIZONTAL) {
            BlockPos piston = head.offset(side);
            if (!HvhUtil.inReach(piston, placeRange.getValue()) || !HvhUtil.canPlace(piston) || HvhUtil.placeSide(piston) == null) continue;
            BlockPos power = powerSpot(piston, side);
            if (power == null) continue;

            push(piston, power, side, pistonSlot, redstoneSlot);
            cooldown = delay.getInt();
            return;
        }
    }

    private BlockPos powerSpot(BlockPos piston, Direction side) {
        BlockPos[] options = {piston.offset(side), piston.up()};
        for (BlockPos pos : options) {
            if (!HvhUtil.inReach(pos, placeRange.getValue())) continue;
            BlockState state = mc.world.getBlockState(pos);
            if (!state.isReplaceable()) continue;
            if (!mc.world.getOtherEntities(null, new Box(pos)).isEmpty()) continue;
            if (HvhUtil.placeSide(pos) != null || pos.equals(piston.up()) || pos.equals(piston.offset(side))) return pos;
        }
        return null;
    }

    private void push(BlockPos piston, BlockPos power, Direction side, int pistonSlot, int redstoneSlot) {
        int previous = HvhUtil.selectedSlot();

        float yaw = side.getPositiveHorizontalDegrees();
        float oldYaw = mc.player.getYaw();
        float oldPitch = mc.player.getPitch();
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, 0f, mc.player.isOnGround(), mc.player.horizontalCollision));
        mc.player.setYaw(yaw);
        mc.player.setPitch(0f);
        HvhUtil.select(pistonSlot);
        boolean placed = HvhUtil.place(piston, Hand.MAIN_HAND, false);
        mc.player.setYaw(oldYaw);
        mc.player.setPitch(oldPitch);

        if (placed) {
            HvhUtil.select(redstoneSlot);
            HvhUtil.place(power, Hand.MAIN_HAND, true);
        }
        if (switchBack.isValue()) HvhUtil.select(previous);
    }

    private boolean inHole(BlockPos feet) {
        for (Direction d : Direction.Type.HORIZONTAL) {
            if (mc.world.getBlockState(feet.offset(d)).isReplaceable()) return false;
        }
        return true;
    }
}
