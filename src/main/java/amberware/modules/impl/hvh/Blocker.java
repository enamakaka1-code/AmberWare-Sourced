package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.BlockState;
import net.minecraft.block.PistonBlock;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.BlockBreakingProgressS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Blocker extends ModuleStructure {
    private final BooleanSetting antiCity = new BooleanSetting("Anti City", "Re-places surround blocks that enemies mine out").setValue(true);
    private final BooleanSetting extend = new BooleanSetting("Extend", "Also blocks the spot in front of a surround block being mined").setValue(false);
    private final BooleanSetting antiCev = new BooleanSetting("Anti Cev", "Protects the block above your head from CevBreaker").setValue(true);
    private final BooleanSetting antiPiston = new BooleanSetting("Anti Piston", "Blocks pistons that face you").setValue(true);
    private final SliderSettings pistonRange = new SliderSettings("Piston Range", "How far around you it looks for pistons").range(2, 5).setValue(3f).visible(antiPiston::isValue);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes it places").range(2f, 6f).setValue(4.5f);
    private final SliderSettings blocksPerTick = new SliderSettings("Blocks Per Tick", "How many blocks it may place each tick").range(1, 6).setValue(3f);
    private final BooleanSetting breakCrystals = new BooleanSetting("Break Crystals", "Hits crystals in the way (they can hurt you when they pop)").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each block before placing it").setValue(true);

    private final Map<BlockPos, Long> mined = new ConcurrentHashMap<>();

    public Blocker() {
        super("Blocker", "Stops city mining, CevBreaker and pistons", ModuleCategory.HVH);
        setSection("Defence");
        settings(antiCity, extend, antiCev, antiPiston, pistonRange, placeRange, blocksPerTick, breakCrystals, switchBack, rotate);
    }

    @Override
    public void activate() {
        mined.clear();
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() || !(event.getPacket() instanceof BlockBreakingProgressS2CPacket packet)) return;
        if (mc.player == null || packet.getEntityId() == mc.player.getId()) return;
        if (packet.getProgress() < 0 || packet.getProgress() > 9) {
            if (mined.containsKey(packet.getPos())) mined.put(packet.getPos().toImmutable(), System.currentTimeMillis() - 6500);
        } else {
            mined.put(packet.getPos().toImmutable(), System.currentTimeMillis());
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;

        long now = System.currentTimeMillis();
        mined.values().removeIf(time -> now - time > 8000);

        Set<BlockPos> feet = HvhUtil.feetBlocks(mc.player);
        Set<BlockPos> body = new LinkedHashSet<>(feet);
        Set<BlockPos> aboveHead = new LinkedHashSet<>();
        for (BlockPos pos : feet) {
            body.add(pos.up());
            aboveHead.add(pos.up(2));
        }

        Set<BlockPos> wanted = new LinkedHashSet<>();
        for (BlockPos pos : mined.keySet()) {
            if (antiCity.isValue()) {
                for (BlockPos f : feet) {
                    for (Direction d : Direction.Type.HORIZONTAL) {
                        if (!f.offset(d).equals(pos) || feet.contains(pos)) continue;
                        wanted.add(pos);
                        if (extend.isValue()) wanted.add(pos.offset(d));
                    }
                }
            }
            if (antiCev.isValue() && aboveHead.contains(pos)) {
                if (breakCrystals.isValue()) HvhUtil.breakCrystals(new Box(pos.up()), rotate.isValue());
                wanted.add(pos);
            }
        }

        if (antiPiston.isValue()) {
            BlockPos me = mc.player.getBlockPos();
            int r = pistonRange.getInt();
            for (BlockPos pos : BlockPos.iterate(me.add(-r, -1, -r), me.add(r, 2, r))) {
                BlockState state = mc.world.getBlockState(pos);
                if (!(state.getBlock() instanceof PistonBlock)) continue;
                Direction facing = state.get(PistonBlock.FACING);
                BlockPos front = pos.offset(facing);
                if (body.contains(front) || !body.contains(front.offset(facing))) continue;
                if (breakCrystals.isValue()) HvhUtil.breakCrystals(new Box(front), rotate.isValue());
                wanted.add(front.toImmutable());
            }
        }

        if (wanted.isEmpty()) return;
        int slot = HvhUtil.findHotbar(Items.OBSIDIAN, Items.CRYING_OBSIDIAN, Items.ENDER_CHEST);
        if (slot == -1) return;

        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        int placed = 0;
        for (BlockPos pos : wanted) {
            if (placed >= blocksPerTick.getInt()) break;
            if (body.contains(pos) || !mc.world.getBlockState(pos).isReplaceable() || !HvhUtil.inReach(pos, placeRange.getValue())) continue;
            if (breakCrystals.isValue()) HvhUtil.breakCrystals(new Box(pos), rotate.isValue());
            if (!HvhUtil.canPlace(pos) || HvhUtil.placeSide(pos) == null) continue;

            HvhUtil.select(slot);
            switched = true;
            if (HvhUtil.place(pos, Hand.MAIN_HAND, rotate.isValue())) placed++;
        }

        if (switchBack.isValue() && switched) HvhUtil.select(previous);
    }
}
