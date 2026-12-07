package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

public class AntiTrap extends ModuleStructure {
    private final SliderSettings enemyRange = new SliderSettings("Enemy Range", "How close an enemy has to be before it guards your head").range(1f, 8f).setValue(4f);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks between crystal placements").range(0, 20).setValue(4f);
    private final BooleanSetting onlyStill = new BooleanSetting("Only Standing", "Only works while you're on the ground").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had afterwards").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards the block before placing").setValue(true);

    private int cooldown;

    public AntiTrap() {
        super("AntiTrap", "Puts a crystal by your head so enemies can't roof you in", ModuleCategory.HVH);
        setSection("Defence");
        settings(enemyRange, delay, onlyStill, switchBack, rotate);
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
        if (onlyStill.isValue() && !mc.player.isOnGround()) return;
        if (HvhUtil.nearestEnemy(enemyRange.getValue()) == null) return;

        BlockPos head = mc.player.getBlockPos().up();
        BlockPos roof = head.up();
        if (!mc.world.getBlockState(roof).isReplaceable()) return;
        if (!mc.world.getEntitiesByClass(EndCrystalEntity.class, new Box(roof), Entity::isAlive).isEmpty()) return;

        Hand hand;
        int slot = -1;
        if (mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) {
            hand = Hand.OFF_HAND;
        } else {
            slot = HvhUtil.findHotbar(Items.END_CRYSTAL);
            if (slot == -1) return;
            hand = Hand.MAIN_HAND;
        }

        for (Direction d : Direction.Type.HORIZONTAL) {
            BlockPos base = head.offset(d);
            BlockState state = mc.world.getBlockState(base);
            if (!state.isOf(Blocks.OBSIDIAN) && !state.isOf(Blocks.BEDROCK)) continue;
            BlockPos above = base.up();
            if (!mc.world.getBlockState(above).isAir()) continue;
            if (!mc.world.getOtherEntities(null, new Box(above).stretch(0, 1, 0)).isEmpty()) continue;
            if (!HvhUtil.inReach(base, 5)) continue;

            int previous = HvhUtil.selectedSlot();
            if (slot != -1) HvhUtil.select(slot);
            boolean ok = HvhW2Util.clickFace(base, Direction.UP, hand, rotate.isValue());
            if (slot != -1 && switchBack.isValue()) HvhUtil.select(previous);
            if (ok) {
                cooldown = delay.getInt();
                return;
            }
        }
    }
}
